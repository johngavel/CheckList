/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.sync;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.SyncState;
import com.gavel.checklist.core.storage.JsonStore;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SchemaVersionException;
import java.io.IOException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared repository I/O and optimistic-concurrency Drive upload helpers. */
final class DriveIoSupport {

  private static final int MAX_UPLOAD_ATTEMPTS = 3;

  private final LocalRepository repository;
  private final DriveHttpClient driveClient;
  private final JsonStore jsonStore = new JsonStore();

  DriveIoSupport(LocalRepository repository, DriveHttpClient driveClient) {
    this.repository = repository;
    this.driveClient = driveClient;
  }

  <T> List<T> downloadList(
      Map<String, DriveHttpClient.RemoteFile> remoteFiles, String filename, Class<T> itemClass)
      throws AuthException, SyncException, SchemaVersionException {
    DriveHttpClient.RemoteFile ref = remoteFiles.get(filename);
    if (ref == null) {
      return List.of();
    }
    String raw = driveClient.downloadFileContent(ref.id());
    try {
      return jsonStore.parseListJson(raw, itemClass);
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new SyncException("Failed to parse remote file " + filename, ex);
    }
  }

  <T> void uploadJsonWithRetry(SyncCollections.UploadSpec<T> spec)
      throws AuthException, SyncException, SchemaVersionException {
    List<T> currentItems = spec.items();
    for (int attempt = 0; attempt < MAX_UPLOAD_ATTEMPTS; attempt++) {
      String json = jsonStore.toListJson(currentItems, spec.itemClass());
      DriveHttpClient.RemoteFile remote = spec.remoteFiles().get(spec.filename());
      if (remote == null) {
        DriveHttpClient.RemoteFile created =
            driveClient.createJsonFileWithMeta(spec.folderId(), spec.filename(), json);
        spec.remoteFiles().put(spec.filename(), created);
        return;
      }
      try {
        DriveHttpClient.RemoteFile updated = driveClient.updateJsonFileChecked(remote, json);
        spec.remoteFiles().put(spec.filename(), updated);
        return;
      } catch (DriveHttpClient.RemoteConflictException conflict) {
        if (attempt + 1 >= MAX_UPLOAD_ATTEMPTS) {
          throw new SyncException(conflict.getMessage(), conflict);
        }
        spec.remoteFiles().put(spec.filename(), driveClient.getFileMetadata(remote.id()));
        List<T> latestRemote = downloadList(spec.remoteFiles(), spec.filename(), spec.itemClass());
        currentItems = spec.onConflict().reconcile(latestRemote);
      }
    }
  }

  Set<Integer> collectAllLogYears(Map<String, DriveHttpClient.RemoteFile> remoteFiles)
      throws SyncException {
    Set<Integer> years = new HashSet<>();
    try {
      years.addAll(repository.listCompletedLogYears());
    } catch (IOException ex) {
      throw new SyncException("Failed to scan local completed log years", ex);
    }
    for (String name : remoteFiles.keySet()) {
      Integer year = LocalRepository.parseCompletedLogYear(name);
      if (year != null) {
        years.add(year);
      }
    }
    return years;
  }

  SyncState loadSyncState() throws SyncException {
    try {
      return repository.loadSyncState();
    } catch (IOException ex) {
      throw new SyncException("Failed to load local sync state", ex);
    }
  }

  void saveSyncState(SyncState state) throws SyncException {
    try {
      repository.saveSyncState(state);
    } catch (IOException ex) {
      throw new SyncException("Failed to save local sync state", ex);
    }
  }

  void ensureInitialized(Instant now) throws SyncException {
    try {
      repository.ensureInitialized(now);
    } catch (IOException ex) {
      throw new SyncException("Failed to initialize local repository", ex);
    }
  }

  List<Project> loadProjects() throws SyncException, SchemaVersionException {
    try {
      return repository.loadProjects();
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new SyncException("Failed to load local projects", ex);
    }
  }

  void saveProjects(List<Project> items, Instant now) throws SyncException {
    try {
      repository.saveProjects(items, now);
    } catch (IOException ex) {
      throw new SyncException("Failed to save local projects", ex);
    }
  }

  List<Category> loadCategories() throws SyncException, SchemaVersionException {
    try {
      return repository.loadCategories();
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new SyncException("Failed to load local categories", ex);
    }
  }

  void saveCategories(List<Category> items, Instant now) throws SyncException {
    try {
      repository.saveCategories(items, now);
    } catch (IOException ex) {
      throw new SyncException("Failed to save local categories", ex);
    }
  }

  <T> List<T> loadItems(SyncCollections.IoSupplier<List<T>> loader, String filename)
      throws SyncException, SchemaVersionException {
    try {
      return loader.load();
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException ex) {
      throw new SyncException("Failed to load local file " + filename, ex);
    }
  }

  <T> void saveItems(SyncCollections.IoConsumer<List<T>> saver, List<T> items, String filename)
      throws SyncException {
    try {
      saver.accept(items);
    } catch (IOException ex) {
      throw new SyncException("Failed to save local file " + filename, ex);
    }
  }
}
