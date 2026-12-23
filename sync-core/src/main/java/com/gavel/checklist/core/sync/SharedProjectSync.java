/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.service.WaterfallValidator;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Synchronizes shared Project descriptors, categories, and join/share metadata. */
final class SharedProjectSync {

  private static final int MAX_RENAME_SUFFIX = 99;
  private static final int SHORT_ID_PREFIX_LEN = 4;

  private final LocalRepository repository;
  private final DriveHttpClient driveClient;
  private final DriveIoSupport io;
  private final SharedPartitionSync partitionSync;

  SharedProjectSync(LocalRepository repository, DriveHttpClient driveClient, DriveIoSupport io) {
    this.repository = repository;
    this.driveClient = driveClient;
    this.io = io;
    this.partitionSync = new SharedPartitionSync(repository, io);
  }

  ShareProjectResult prepareShare(String projectId, String collaboratorEmail, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Project> all = io.loadProjects();
    Project target =
        all.stream()
            .filter(p -> !p.deleted() && p.id().equals(projectId))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Project not found: " + projectId));
    String folderId = target.sharedFolderId();
    if (folderId == null) {
      folderId = driveClient.createFolder(ChecklistConstants.SHARED_FOLDER_PREFIX + target.name());
      Project updated = target.withSharedFolderId(folderId, now);
      io.saveProjects(replaceProject(all, updated), now);
      target = updated;
    }
    driveClient.grantFolderWriterPermission(folderId, collaboratorEmail);
    return new ShareProjectResult(
        target, folderId, "https://drive.google.com/drive/folders/" + folderId);
  }

  Project prepareJoin(String folderLinkOrId, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    String folderId = extractFolderId(folderLinkOrId);
    List<Project> localProjects = io.loadProjects();
    for (Project existing : localProjects) {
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
    String uniqueName = resolveUniqueLocalName(remote.name(), remote.id(), localProjects);
    Project joined = new Project(remote.id(), uniqueName, folderId, remote.updatedAt(), false);
    io.saveProjects(upsertProject(localProjects, joined), now);
    return joined;
  }

  int syncSharedProject(Project sharedProject, Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    String folderId = sharedProject.sharedFolderId();
    if (folderId == null) {
      return 0;
    }
    Map<String, DriveHttpClient.RemoteFile> remoteFiles =
        new HashMap<>(driveClient.listFileEntries(folderId));
    Project syncedProject = syncProjectDescriptor(folderId, remoteFiles, sharedProject, now);
    if (syncedProject.deleted()) {
      return 1;
    }
    Map<String, String> catRemap = syncSharedCategories(folderId, remoteFiles, syncedProject, now);
    int files = 2;
    files +=
        partitionSync.syncAll(
            new SharedPartitionSync.SharedTarget(
                folderId, remoteFiles, syncedProject.id(), catRemap, now));
    return files;
  }

  static String extractFolderId(String linkOrId) {
    if (linkOrId == null || linkOrId.isBlank()) {
      throw new IllegalArgumentException("Shared Drive folder link or ID must not be blank");
    }
    String trimmed = linkOrId.trim();
    String extracted = parseFolderUrlToken(trimmed);
    if (extracted.isBlank() || extracted.contains("/") || extracted.contains(" ")) {
      throw new IllegalArgumentException("Invalid Google Drive folder link or ID: " + trimmed);
    }
    return extracted;
  }

  private static String parseFolderUrlToken(String trimmed) {
    int foldersIdx = trimmed.indexOf("/folders/");
    if (foldersIdx >= 0) {
      return stripQueryAndSlash(trimmed.substring(foldersIdx + "/folders/".length()));
    }
    int idParamIdx = trimmed.indexOf("id=");
    if (idParamIdx >= 0) {
      String rest = trimmed.substring(idParamIdx + "id=".length());
      int amp = rest.indexOf('&');
      return stripQueryAndSlash(amp >= 0 ? rest.substring(0, amp) : rest);
    }
    return trimmed;
  }

  private static String stripQueryAndSlash(String raw) {
    int qIdx = raw.indexOf('?');
    String clean = qIdx >= 0 ? raw.substring(0, qIdx) : raw;
    int slashIdx = clean.indexOf('/');
    return slashIdx >= 0 ? clean.substring(0, slashIdx) : clean;
  }

  private Project syncProjectDescriptor(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Project localProject,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Project> remote =
        io.downloadList(remoteFiles, ChecklistConstants.SHARED_PROJECT_FILE, Project.class);
    List<Project> merged =
        SyncMerger.mergeById(
            List.of(localProject), remote, Project::id, Project::updatedAt, Project::deleted);
    Project winner =
        merged.stream()
            .filter(p -> p.id().equals(localProject.id()))
            .findFirst()
            .orElse(localProject);
    Project normalized = winner.withSharedFolderId(folderId, winner.updatedAt());
    List<Project> localAll = io.loadProjects();
    String uniqueName = resolveUniqueLocalName(normalized.name(), normalized.id(), localAll);
    Project localCopy =
        new Project(
            normalized.id(), uniqueName, folderId, normalized.updatedAt(), normalized.deleted());
    io.saveProjects(upsertProject(localAll, localCopy), now);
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
    return localCopy;
  }

  private Map<String, String> syncSharedCategories(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Project project,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Category> remoteCats =
        io.downloadList(remoteFiles, ChecklistConstants.CATEGORIES_FILE, Category.class);
    List<Category> localCats = io.loadCategories();
    Map<String, String> remap = new HashMap<>();
    List<Category> updatedLocal = reconcileCategories(localCats, remoteCats, remap, now);
    if (!updatedLocal.equals(localCats)) {
      io.saveCategories(updatedLocal, now);
    }
    List<Category> snapshot = collectProjectCategories(project.id(), updatedLocal);
    SyncCollections.UploadSpec<Category> upload =
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.CATEGORIES_FILE,
            Category.class,
            snapshot,
            latestRemote ->
                SyncMerger.mergeById(
                    snapshot, latestRemote, Category::id, Category::updatedAt, Category::deleted));
    io.uploadJsonWithRetry(upload);
    return Map.copyOf(remap);
  }

  private static List<Category> reconcileCategories(
      List<Category> localCats, List<Category> remoteCats, Map<String, String> remap, Instant now) {
    Map<String, Category> byId = new LinkedHashMap<>();
    Map<String, Category> activeByName = new HashMap<>();
    int maxSort = 0;
    for (Category cat : localCats) {
      byId.put(cat.id(), cat);
      if (!cat.deleted()) {
        activeByName.put(cat.name().toLowerCase(Locale.ROOT), cat);
        maxSort = Math.max(maxSort, cat.sortOrder());
      }
    }
    List<Category> added =
        importMissingCategories(
            remoteCats, byId, activeByName, new CategoryImportState(remap, maxSort, now));
    if (added.isEmpty()) {
      return localCats;
    }
    List<Category> result = new ArrayList<>(byId.values());
    WaterfallValidator.validate(result);
    return result;
  }

  private record CategoryImportState(Map<String, String> remap, int startSort, Instant now) {}

  private static List<Category> importMissingCategories(
      List<Category> remoteCats,
      Map<String, Category> byId,
      Map<String, Category> activeByName,
      CategoryImportState state) {
    int maxSort = state.startSort();
    List<Category> added = new ArrayList<>();
    for (Category remote : remoteCats) {
      if (remote.deleted() || byId.containsKey(remote.id())) {
        continue;
      }
      Category byName = activeByName.get(remote.name().toLowerCase(Locale.ROOT));
      if (byName != null) {
        state.remap().put(remote.id(), byName.id());
        continue;
      }
      maxSort++;
      Category imported =
          new Category(remote.id(), remote.name(), maxSort, null, state.now(), false);
      byId.put(imported.id(), imported);
      activeByName.put(imported.name().toLowerCase(Locale.ROOT), imported);
      added.add(imported);
    }
    return added;
  }

  private List<Category> collectProjectCategories(String projectId, List<Category> localCats)
      throws SyncException {
    Set<String> neededIds = collectReferencedCategoryIds(projectId);
    Map<String, Category> byId = new HashMap<>();
    for (Category cat : localCats) {
      if (!cat.deleted()) {
        byId.put(cat.id(), cat);
      }
    }
    Set<String> expanded = new HashSet<>(neededIds);
    for (String id : neededIds) {
      String cursor = id;
      while (cursor != null && byId.containsKey(cursor)) {
        String next = byId.get(cursor).nextCategoryId();
        if (next == null || !expanded.add(next)) {
          break;
        }
        cursor = next;
      }
    }
    return localCats.stream().filter(c -> !c.deleted() && expanded.contains(c.id())).toList();
  }

  private Set<String> collectReferencedCategoryIds(String projectId) throws SyncException {
    Set<String> ids = new HashSet<>();
    try {
      repository.loadTasks().stream()
          .filter(t -> projectId.equals(t.projectId()))
          .map(Task::categoryId)
          .forEach(ids::add);
      repository.loadRecurringTasks().stream()
          .filter(rt -> projectId.equals(rt.projectId()))
          .map(RecurringTask::categoryId)
          .forEach(ids::add);
      repository.loadNotes().stream()
          .filter(n -> projectId.equals(n.projectId()) && n.categoryId() != null)
          .map(Note::categoryId)
          .forEach(ids::add);
      repository.loadTemplates().stream()
          .flatMap(tpl -> tpl.items().stream())
          .filter(i -> projectId.equals(i.projectId()))
          .forEach(i -> ids.add(i.categoryId()));
    } catch (IOException ex) {
      throw new SyncException("Failed to inspect categories for shared project", ex);
    }
    return ids;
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
    String candidate = baseName + " (Shared)";
    if (!taken.contains(candidate.toLowerCase(Locale.ROOT))) {
      return candidate;
    }
    for (int i = 2; i <= MAX_RENAME_SUFFIX; i++) {
      String numbered = baseName + " (Shared " + i + ")";
      if (!taken.contains(numbered.toLowerCase(Locale.ROOT))) {
        return numbered;
      }
    }
    return baseName + " (" + targetId.substring(0, SHORT_ID_PREFIX_LEN) + ")";
  }

  private static List<Project> replaceProject(List<Project> all, Project updated) {
    return all.stream().map(p -> p.id().equals(updated.id()) ? updated : p).toList();
  }

  private static List<Project> upsertProject(List<Project> all, Project item) {
    boolean found = false;
    List<Project> next = new ArrayList<>(all.size() + 1);
    for (Project p : all) {
      if (p.id().equals(item.id())) {
        next.add(item);
        found = true;
      } else {
        next.add(p);
      }
    }
    if (!found) {
      next.add(item);
    }
    return next;
  }
}
