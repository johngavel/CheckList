/*
 * Copyright (c) 2026-2027 John J. Gavel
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Reconciles and synchronizes project-scoped categories inside a shared Drive folder. */
final class SharedCategorySync {

  private final LocalRepository repository;
  private final DriveIoSupport io;

  SharedCategorySync(LocalRepository repository, DriveIoSupport io) {
    this.repository = repository;
    this.io = io;
  }

  record CategoryRemaps(Map<String, String> downloadRemap, Map<String, String> uploadRemap) {}

  CategoryRemaps syncSharedCategories(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      Project project,
      Instant now)
      throws AuthException, SyncException, SchemaVersionException {
    List<Category> remoteCats =
        io.downloadList(remoteFiles, ChecklistConstants.CATEGORIES_FILE, Category.class);
    Map<String, String> remap = new HashMap<>();
    List<Category> snapshot =
        io.runLocked(
            () -> {
              List<Category> localCats = repository.loadCategories();
              List<Category> updatedLocal = reconcileCategories(localCats, remoteCats, remap, now);
              if (!updatedLocal.equals(localCats)) {
                repository.saveCategories(updatedLocal, now);
              }
              return collectProjectCategories(project.id(), updatedLocal);
            });
    Map<String, String> uploadRemap = invertRemap(remap);
    List<Category> uploadCandidates = filterDuplicateRemoteNames(snapshot, remoteCats, uploadRemap);
    List<Category> mergedRemote =
        canonicalOrder(
            SyncMerger.mergeById(
                uploadCandidates,
                remoteCats,
                Category::id,
                Category::updatedAt,
                Category::deleted));
    if (!remoteFiles.containsKey(ChecklistConstants.CATEGORIES_FILE)
        || !mergedRemote.equals(remoteCats)) {
      io.uploadJsonWithRetry(
          buildUploadSpec(folderId, remoteFiles, uploadCandidates, mergedRemote));
    }
    return new CategoryRemaps(Map.copyOf(remap), uploadRemap);
  }

  private static List<Category> canonicalOrder(List<Category> categories) {
    return categories.stream().sorted(Comparator.comparing(Category::id)).toList();
  }

  private static SyncCollections.UploadSpec<Category> buildUploadSpec(
      String folderId,
      Map<String, DriveHttpClient.RemoteFile> remoteFiles,
      List<Category> uploadCandidates,
      List<Category> mergedRemote) {
    return new SyncCollections.UploadSpec<>(
        folderId,
        remoteFiles,
        ChecklistConstants.CATEGORIES_FILE,
        Category.class,
        mergedRemote,
        latestRemote ->
            canonicalOrder(
                SyncMerger.mergeById(
                    uploadCandidates,
                    latestRemote,
                    Category::id,
                    Category::updatedAt,
                    Category::deleted)));
  }

  private static Map<String, String> invertRemap(Map<String, String> downloadRemap) {
    Map<String, String> uploadRemap = new HashMap<>();
    for (Map.Entry<String, String> entry : downloadRemap.entrySet()) {
      uploadRemap.putIfAbsent(entry.getValue(), entry.getKey());
    }
    return Map.copyOf(uploadRemap);
  }

  private static List<Category> filterDuplicateRemoteNames(
      List<Category> snapshot, List<Category> remoteCats, Map<String, String> uploadRemap) {
    Set<String> remoteIds = new HashSet<>();
    Set<String> remoteNames = new HashSet<>();
    Set<String> validTargetIds = new HashSet<>();
    for (Category remote : remoteCats) {
      remoteIds.add(remote.id());
      if (!remote.deleted()) {
        remoteNames.add(remote.name().toLowerCase(Locale.ROOT));
        validTargetIds.add(remote.id());
      }
    }
    List<Category> kept =
        snapshot.stream()
            .filter(
                c ->
                    remoteIds.contains(c.id())
                        || !remoteNames.contains(c.name().toLowerCase(Locale.ROOT)))
            .toList();
    for (Category c : kept) {
      if (!c.deleted()) {
        validTargetIds.add(c.id());
      }
    }
    return kept.stream().map(c -> remapUploadedNextLink(c, uploadRemap, validTargetIds)).toList();
  }

  private static Category remapUploadedNextLink(
      Category c, Map<String, String> uploadRemap, Set<String> validTargetIds) {
    String rawNext = c.nextCategoryId();
    if (rawNext == null) {
      return c;
    }
    String mapped = uploadRemap.getOrDefault(rawNext, rawNext);
    String sanitized = validTargetIds.contains(mapped) && !mapped.equals(c.id()) ? mapped : null;
    if (Objects.equals(sanitized, rawNext)) {
      return c;
    }
    return new Category(c.id(), c.name(), c.sortOrder(), sanitized, c.updatedAt(), c.deleted());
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
    ImportContext ctx =
        new ImportContext(
            byId, activeByName, state.remap(), state.now(), state.startSort(), new ArrayList<>());
    for (Category remote : remoteCats) {
      if (!remote.deleted()) {
        importSingleCategory(remote, ctx);
      }
    }
    return ctx.added;
  }

  private static final class ImportContext {
    private final Map<String, Category> byId;
    private final Map<String, Category> activeByName;
    private final Map<String, String> remap;
    private final Instant now;
    private int maxSort;
    private final List<Category> added;

    private ImportContext(
        Map<String, Category> byId,
        Map<String, Category> activeByName,
        Map<String, String> remap,
        Instant now,
        int maxSort,
        List<Category> added) {
      this.byId = byId;
      this.activeByName = activeByName;
      this.remap = remap;
      this.now = now;
      this.maxSort = maxSort;
      this.added = added;
    }
  }

  private static void importSingleCategory(Category remote, ImportContext ctx) {
    Category existingLocal = ctx.byId.get(remote.id());
    if (existingLocal != null) {
      if (existingLocal.deleted()) {
        addOrRemapCategory(remote, ctx);
      }
      return;
    }
    addOrRemapCategory(remote, ctx);
  }

  private static void addOrRemapCategory(Category remote, ImportContext ctx) {
    Category byName = ctx.activeByName.get(remote.name().toLowerCase(Locale.ROOT));
    if (byName != null) {
      ctx.remap.put(remote.id(), byName.id());
      return;
    }
    ctx.maxSort++;
    Category imported = new Category(remote.id(), remote.name(), ctx.maxSort, null, ctx.now, false);
    ctx.byId.put(imported.id(), imported);
    ctx.activeByName.put(imported.name().toLowerCase(Locale.ROOT), imported);
    ctx.added.add(imported);
  }

  private List<Category> collectProjectCategories(String projectId, List<Category> localCats)
      throws IOException {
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

  private Set<String> collectReferencedCategoryIds(String projectId) throws IOException {
    Set<String> ids = new HashSet<>();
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
    return ids;
  }
}
