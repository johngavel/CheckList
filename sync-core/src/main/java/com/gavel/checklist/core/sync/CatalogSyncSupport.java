/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** Syncs personal {@code projects.json} and {@code categories.json} with optimistic retries. */
final class CatalogSyncSupport {

  private CatalogSyncSupport() {}

  static SyncMerger.DedupResult<Project> syncProjects(
      LocalRepository repository,
      DriveIoSupport io,
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Project> remote =
        io.downloadList(remoteFiles, ChecklistConstants.PROJECTS_FILE, Project.class);
    AtomicReference<SyncMerger.DedupResult<Project>> ref =
        new AtomicReference<>(
            io.runLocked(
                () -> mergeAndSaveProjects(repository, repository.loadProjects(), remote, now)));
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.PROJECTS_FILE,
            Project.class,
            ref.get().items(),
            r -> reconcileProjectsOnConflict(repository, io, ref, r, now)));
    return ref.get();
  }

  static SyncMerger.DedupResult<Category> syncCategories(
      LocalRepository repository,
      DriveIoSupport io,
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Category> remote =
        io.downloadList(remoteFiles, ChecklistConstants.CATEGORIES_FILE, Category.class);
    AtomicReference<SyncMerger.DedupResult<Category>> ref =
        new AtomicReference<>(
            io.runLocked(
                () ->
                    mergeAndSaveCategories(repository, repository.loadCategories(), remote, now)));
    io.uploadJsonWithRetry(
        new SyncCollections.UploadSpec<>(
            folderId,
            remoteFiles,
            ChecklistConstants.CATEGORIES_FILE,
            Category.class,
            ref.get().items(),
            r -> reconcileCategoriesOnConflict(repository, io, ref, r, now)));
    return ref.get();
  }

  static void rethrowIfFailed(Throwable failure)
      throws AuthException, SyncException, SchemaVersionException {
    if (failure instanceof AuthException authEx) {
      throw authEx;
    } else if (failure instanceof SchemaVersionException schemaEx) {
      throw schemaEx;
    } else if (failure instanceof SyncException syncEx) {
      throw syncEx;
    } else if (failure != null) {
      throw new SyncException("Active sync failed", failure);
    }
  }

  private static SyncMerger.DedupResult<Project> mergeAndSaveProjects(
      LocalRepository repository, List<Project> local, List<Project> remote, Instant now)
      throws IOException {
    List<Project> merged =
        SyncMerger.mergeById(local, remote, Project::id, Project::updatedAt, Project::deleted);
    SyncMerger.DedupResult<Project> deduped = SyncMerger.deduplicateProjects(merged, now);
    repository.saveProjects(deduped.items(), now);
    return deduped;
  }

  private static List<Project> reconcileProjectsOnConflict(
      LocalRepository repository,
      DriveIoSupport io,
      AtomicReference<SyncMerger.DedupResult<Project>> ref,
      List<Project> remote,
      Instant now)
      throws SyncException {
    try {
      SyncMerger.DedupResult<Project> next =
          io.runLocked(
              () -> mergeAndSaveProjects(repository, repository.loadProjects(), remote, now));
      ref.set(next);
      return next.items();
    } catch (SchemaVersionException ex) {
      throw new SyncException("Incompatible local schema version", ex);
    }
  }

  private static SyncMerger.DedupResult<Category> mergeAndSaveCategories(
      LocalRepository repository, List<Category> local, List<Category> remote, Instant now)
      throws IOException {
    List<Category> merged =
        SyncMerger.mergeById(local, remote, Category::id, Category::updatedAt, Category::deleted);
    SyncMerger.DedupResult<Category> deduped = SyncMerger.deduplicateCategories(merged, now);
    repository.saveCategories(deduped.items(), now);
    return deduped;
  }

  private static List<Category> reconcileCategoriesOnConflict(
      LocalRepository repository,
      DriveIoSupport io,
      AtomicReference<SyncMerger.DedupResult<Category>> ref,
      List<Category> remote,
      Instant now)
      throws SyncException {
    try {
      SyncMerger.DedupResult<Category> next =
          io.runLocked(
              () -> mergeAndSaveCategories(repository, repository.loadCategories(), remote, now));
      ref.set(next);
      return next.items();
    } catch (SchemaVersionException ex) {
      throw new SyncException("Incompatible local schema version", ex);
    }
  }
}
