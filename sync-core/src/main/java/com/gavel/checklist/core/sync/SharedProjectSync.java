/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import com.gavel.checklist.core.storage.SeedData;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

/** Synchronizes shared Project descriptors, categories, and join/share metadata. */
final class SharedProjectSync {

  private static final int MAX_RENAME_SUFFIX = 99;
  private static final int SHORT_ID_PREFIX_LEN = 4;
  private static final int HTTP_FORBIDDEN = 403;
  private static final int HTTP_NOT_FOUND = 404;

  record SyncOutcome(int filesSynced, boolean convertedToPrivate) {}

  private final LocalRepository repository;
  private final DriveHttpClient driveClient;
  private final DriveIoSupport io;
  private final SharedCategorySync categorySync;
  private final SharedPartitionSync partitionSync;

  SharedProjectSync(LocalRepository repository, DriveHttpClient driveClient, DriveIoSupport io) {
    this.repository = repository;
    this.driveClient = driveClient;
    this.io = io;
    this.categorySync = new SharedCategorySync(repository, io);
    this.partitionSync = new SharedPartitionSync(repository, io);
  }

  ShareProjectResult prepareShare(String projectId, String collaboratorEmail, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    if (SeedData.GENERAL_PROJECT_ID.equals(projectId)) {
      throw new IllegalArgumentException("The default General project cannot be shared");
    }
    Project initialTarget =
        io.runLocked(
            () ->
                repository.loadProjects().stream()
                    .filter(p -> !p.deleted() && p.id().equals(projectId))
                    .findFirst()
                    .orElseThrow(
                        () -> new IllegalArgumentException("Project not found: " + projectId)));
    Project target = initialTarget;
    String folderId = target.sharedFolderId();
    if (folderId == null) {
      String createdFolderId =
          driveClient.createFolder(ChecklistConstants.SHARED_FOLDER_PREFIX + target.name());
      target =
          io.runLocked(
              () -> {
                List<Project> latest = repository.loadProjects();
                Project refreshed =
                    latest.stream()
                        .filter(p -> !p.deleted() && p.id().equals(projectId))
                        .findFirst()
                        .orElse(initialTarget);
                String activeId =
                    refreshed.sharedFolderId() != null
                        ? refreshed.sharedFolderId()
                        : createdFolderId;
                Project updated = refreshed.withSharedFolderId(activeId, now);
                repository.saveProjects(replaceProject(latest, updated), now);
                return updated;
              });
      folderId = target.sharedFolderId();
    }
    driveClient.grantFolderWriterPermission(folderId, collaboratorEmail);
    return new ShareProjectResult(
        target, folderId, "https://drive.google.com/drive/folders/" + folderId);
  }

  Project prepareJoin(String folderLinkOrId, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    String folderId = extractFolderId(folderLinkOrId);
    for (Project existing : io.loadProjects()) {
      if (!existing.deleted() && folderId.equals(existing.sharedFolderId())) {
        return existing;
      }
    }
    driveClient.getFileMetadata(folderId);
    Map<String, DriveHttpClient.RemoteFile> remoteFiles =
        new HashMap<>(driveClient.listFileEntries(folderId));
    List<Project> remoteProjects =
        io.downloadList(remoteFiles, ChecklistConstants.SHARED_PROJECT_FILE, Project.class);
    Project remote =
        remoteProjects.stream()
            .filter(p -> !p.deleted())
            .findFirst()
            .orElseThrow(
                () ->
                    new SyncException(
                        "Folder does not contain a Cascade Checklist shared project (missing "
                            + ChecklistConstants.SHARED_PROJECT_FILE
                            + ")"));
    if (SeedData.GENERAL_PROJECT_ID.equals(remote.id())) {
      throw new SyncException(
          "Cannot join a shared folder using the reserved default General project ID");
    }
    return io.runLocked(
        () -> {
          List<Project> latestLocal = repository.loadProjects();
          String uniqueName = resolveUniqueLocalName(remote.name(), remote.id(), latestLocal);
          Instant joinedAt = computeJoinTimestamp(now, remote, latestLocal);
          Project joined = new Project(remote.id(), uniqueName, folderId, joinedAt, false);
          repository.saveProjects(upsertProject(latestLocal, joined), now);
          return joined;
        });
  }

  private static Instant computeJoinTimestamp(
      Instant now, Project remote, List<Project> localProjects) {
    Instant latest = now.isAfter(remote.updatedAt()) ? now : remote.updatedAt();
    for (Project p : localProjects) {
      if (p.id().equals(remote.id()) && !p.updatedAt().isBefore(latest)) {
        latest = p.updatedAt().plusMillis(1);
      }
    }
    return latest;
  }

  SyncOutcome syncSharedProject(Project sharedProject, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    String folderId = sharedProject.sharedFolderId();
    if (folderId == null) {
      return new SyncOutcome(0, false);
    }
    try {
      Map<String, DriveHttpClient.RemoteFile> remoteFiles =
          new HashMap<>(driveClient.listFileEntries(folderId));
      if (isFolderInaccessible(folderId, remoteFiles)) {
        SharedProjectRecovery.convertToPrivate(repository, sharedProject.id(), now);
        return new SyncOutcome(1, true);
      }
      return syncAccessibleSharedProject(folderId, remoteFiles, sharedProject, now);
    } catch (SyncException ex) {
      if (isRevokedStatus(ex) && !driveClient.inspectFolder(folderId).accessible()) {
        SharedProjectRecovery.convertToPrivate(repository, sharedProject.id(), now);
        return new SyncOutcome(1, true);
      }
      throw ex;
    }
  }

  private boolean isFolderInaccessible(
      String folderId, Map<String, DriveHttpClient.RemoteFile> remoteFiles)
      throws AuthException, SyncException {
    return (remoteFiles.isEmpty()
            || !remoteFiles.containsKey(ChecklistConstants.SHARED_PROJECT_FILE))
        && !driveClient.inspectFolder(folderId).accessible();
  }

  private static boolean isRevokedStatus(SyncException ex) {
    return ex.httpStatus() == HTTP_FORBIDDEN || ex.httpStatus() == HTTP_NOT_FOUND;
  }

  private SyncOutcome syncAccessibleSharedProject(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Project sharedProject,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    DescriptorResolution resolution =
        syncProjectDescriptor(folderId, remoteFiles, sharedProject, now);
    if (resolution.remoteDeleted()) {
      SharedProjectRecovery.convertToPrivate(repository, sharedProject.id(), now);
      return new SyncOutcome(1, true);
    }
    if (resolution.localCopy().deleted()) {
      return new SyncOutcome(0, false);
    }
    SharedCategorySync.CategoryRemaps catRemaps =
        categorySync.syncSharedCategories(folderId, remoteFiles, resolution.localCopy(), now);
    int files =
        2
            + partitionSync.syncAll(
                new SharedPartitionSync.SharedTarget(
                    folderId, remoteFiles, resolution.localCopy().id(), catRemaps, now));
    return new SyncOutcome(files, false);
  }

  static String extractFolderId(String linkOrId) {
    return DriveTransportSupport.extractFolderId(linkOrId);
  }

  private DescriptorResolution syncProjectDescriptor(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Project localProject,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Project> remote =
        io.downloadList(remoteFiles, ChecklistConstants.SHARED_PROJECT_FILE, Project.class);
    Project remoteCanonical = remote.isEmpty() ? null : remote.get(0);
    DescriptorResolution resolution =
        io.runLocked(() -> resolveDescriptor(folderId, localProject, remote, remoteCanonical, now));
    if (!resolution.remoteDeleted()
        && !resolution.localCopy().deleted()
        && (!remoteFiles.containsKey(ChecklistConstants.SHARED_PROJECT_FILE)
            || !resolution.normalized().equals(remoteCanonical))) {
      uploadDescriptor(folderId, remoteFiles, resolution.normalized());
    }
    return resolution;
  }

  private record DescriptorResolution(
      Project normalized, Project localCopy, boolean remoteDeleted) {}

  private DescriptorResolution resolveDescriptor(
      String folderId,
      Project staleLocal,
      List<Project> remote,
      Project remoteCanonical,
      Instant now)
      throws IOException {
    List<Project> localAll = repository.loadProjects();
    Project latestLocal =
        localAll.stream()
            .filter(p -> p.id().equals(staleLocal.id()))
            .findFirst()
            .orElse(staleLocal);
    if (latestLocal.deleted()) {
      return new DescriptorResolution(latestLocal, latestLocal, false);
    }
    Project candidate = canonicalizeDescriptorName(latestLocal, remoteCanonical);
    List<Project> merged =
        SyncMerger.mergeById(
            List.of(candidate), remote, Project::id, Project::updatedAt, Project::deleted);
    Project winner =
        merged.stream().filter(p -> p.id().equals(latestLocal.id())).findFirst().orElse(candidate);
    Project normalized = winner.withSharedFolderId(folderId, winner.updatedAt());
    if (normalized.deleted()) {
      return new DescriptorResolution(normalized, latestLocal, true);
    }
    String uniqueName = resolveUniqueLocalName(normalized.name(), normalized.id(), localAll);
    Instant localStamp = computeLocalStamp(latestLocal, normalized, uniqueName);
    Project copy = new Project(normalized.id(), uniqueName, folderId, localStamp, false);
    if (!copy.equals(latestLocal)) {
      repository.saveProjects(upsertProject(localAll, copy), now);
    }
    return new DescriptorResolution(normalized, copy, false);
  }

  private static Instant computeLocalStamp(
      Project latestLocal, Project normalized, String uniqueName) {
    if (isCollisionDisambiguation(uniqueName, normalized.name(), normalized.id())
        && !latestLocal.updatedAt().isBefore(normalized.updatedAt())) {
      return latestLocal.updatedAt();
    }
    return normalized.updatedAt();
  }

  static void uploadProjectDescriptor(
      DriveIoSupport io,
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Project normalized)
      throws AuthException, SyncException, SchemaVersionException {
    SyncCollections.UploadSpec<Project> upload =
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.SHARED_PROJECT_FILE,
            Project.class,
            List.of(normalized),
            latestRemote ->
                SyncMerger.mergeById(
                        List.of(normalized),
                        latestRemote,
                        Project::id,
                        Project::updatedAt,
                        Project::deleted)
                    .stream()
                    .map(p -> p.withSharedFolderId(folderId, p.updatedAt()))
                    .toList());
    io.uploadJsonWithRetry(upload);
  }

  private void uploadDescriptor(
      String folderId, Map<String, DriveHttpClient.RemoteFile> remoteFiles, Project normalized)
      throws AuthException, SyncException, SchemaVersionException {
    uploadProjectDescriptor(io, folderId, remoteFiles, normalized);
  }

  private static Project canonicalizeDescriptorName(Project localProject, Project remoteCanonical) {
    if (remoteCanonical == null
        || !isCollisionDisambiguation(
            localProject.name(), remoteCanonical.name(), localProject.id())) {
      return localProject;
    }
    return new Project(
        localProject.id(),
        remoteCanonical.name(),
        localProject.sharedFolderId(),
        remoteCanonical.updatedAt(),
        localProject.deleted());
  }

  private static boolean isCollisionDisambiguation(String localName, String remoteName, String id) {
    String shortPrefix = id.substring(0, Math.min(SHORT_ID_PREFIX_LEN, id.length()));
    return !localName.equals(remoteName)
        && (withBoundedSuffix(remoteName, " (Shared)").equals(localName)
            || withBoundedSuffix(remoteName, " (" + shortPrefix + ")").equals(localName)
            || IntStream.rangeClosed(2, MAX_RENAME_SUFFIX)
                .anyMatch(
                    i -> withBoundedSuffix(remoteName, " (Shared " + i + ")").equals(localName)));
  }

  static List<Project> disambiguateActiveProjectNames(List<Project> projects) {
    List<Project> settled = new ArrayList<>(projects.size());
    for (Project p : projects) {
      if (p.deleted() || !p.isShared()) {
        settled.add(p);
      }
    }
    List<Project> result = new ArrayList<>(projects.size());
    for (Project p : projects) {
      if (p.deleted() || !p.isShared()) {
        result.add(p);
        continue;
      }
      String resolved = resolveUniqueLocalName(p.name(), p.id(), settled);
      Project updated =
          resolved.equals(p.name())
              ? p
              : new Project(p.id(), resolved, p.sharedFolderId(), p.updatedAt(), false);
      settled.add(updated);
      result.add(updated);
    }
    return result;
  }

  private static String resolveUniqueLocalName(
      String baseName, String targetId, List<Project> existing) {
    Set<String> taken = new HashSet<>();
    for (Project p : existing) {
      if (!p.deleted() && !p.id().equals(targetId)) {
        taken.add(p.name().toLowerCase(Locale.ROOT));
      }
    }
    if (!taken.contains(baseName.toLowerCase(Locale.ROOT))) {
      return baseName;
    }
    String candidate = withBoundedSuffix(baseName, " (Shared)");
    if (!taken.contains(candidate.toLowerCase(Locale.ROOT))) {
      return candidate;
    }
    for (int i = 2; i <= MAX_RENAME_SUFFIX; i++) {
      String numbered = withBoundedSuffix(baseName, " (Shared " + i + ")");
      if (!taken.contains(numbered.toLowerCase(Locale.ROOT))) {
        return numbered;
      }
    }
    String shortPrefix = targetId.substring(0, Math.min(SHORT_ID_PREFIX_LEN, targetId.length()));
    return withBoundedSuffix(baseName, " (" + shortPrefix + ")");
  }

  private static String withBoundedSuffix(String baseName, String suffix) {
    int maxBase = ChecklistConstants.MAX_TITLE_LENGTH - suffix.length();
    String trimmed = baseName.length() > maxBase ? baseName.substring(0, maxBase).trim() : baseName;
    return trimmed + suffix;
  }

  private static List<Project> replaceProject(List<Project> all, Project updated) {
    return all.stream().map(p -> p.id().equals(updated.id()) ? updated : p).toList();
  }

  private static List<Project> upsertProject(List<Project> all, Project item) {
    List<Project> next = new ArrayList<>(all.size() + 1);
    boolean found = false;
    for (Project p : all) {
      boolean match = p.id().equals(item.id());
      next.add(match ? item : p);
      found |= match;
    }
    if (!found) {
      next.add(item);
    }
    return next;
  }
}
