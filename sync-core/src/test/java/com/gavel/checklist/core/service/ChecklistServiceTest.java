/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.model.ChecklistConstants;
import com.gavel.checklist.core.model.CompletedLogEntry;
import com.gavel.checklist.core.model.Note;
import com.gavel.checklist.core.model.Project;
import com.gavel.checklist.core.model.RecurrenceFrequency;
import com.gavel.checklist.core.model.RecurringTask;
import com.gavel.checklist.core.model.Task;
import com.gavel.checklist.core.model.TaskTemplate;
import com.gavel.checklist.core.model.TemplateItem;
import com.gavel.checklist.core.storage.LocalRepository;
import com.gavel.checklist.core.storage.SeedData;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChecklistServiceTest {

  private static final int SORT_INITIAL = 10;
  private static final int SORT_UPDATED = 15;
  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-12-21T15:00:00Z"), ZoneOffset.UTC);

  @TempDir Path tempDir;

  private ChecklistService service;

  @BeforeEach
  void setUp() throws IOException {
    service = new ChecklistService(new LocalRepository(tempDir), FIXED_CLOCK);
    service.initialize();
  }

  @Test
  void completeAndUndo_advancesWaterfallFinishesAndMaintainsMax50Stack() throws IOException {
    service.updateCategoryWaterfall(SeedData.HIGH_PRIORITY_ID, 1, SeedData.MEDIUM_PRIORITY_ID);
    service.updateCategoryWaterfall(SeedData.MEDIUM_PRIORITY_ID, 2, SeedData.LOW_PRIORITY_ID);

    Task t =
        service.createTask(
            "Ship v1",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.HIGH_PRIORITY_ID,
            LocalDate.of(2026, 12, 22));

    service.completeTask(t.id());
    assertEquals(SeedData.MEDIUM_PRIORITY_ID, service.listTasks().get(0).categoryId());

    service.completeTask(t.id());
    assertEquals(SeedData.LOW_PRIORITY_ID, service.listTasks().get(0).categoryId());

    service.completeTask(t.id());
    assertTrue(service.listTasks().isEmpty());
    List<CompletedLogEntry> logs = service.listCompletedLogs(2026);
    assertEquals(3, logs.size());

    Task restored = service.undoLastCompletion();
    assertEquals(SeedData.LOW_PRIORITY_ID, restored.categoryId());
    assertEquals(1, service.listTasks().size());
    assertEquals(2, service.listCompletedLogs(2026).size());

    Task extra =
        service.createTask("Repeat", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);
    for (int i = 0; i < ChecklistConstants.MAX_UNDO_STACK + 5; i++) {
      service.completeTask(extra.id());
      service.updateTask(
          extra.id(), "Repeat", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);
    }
    assertEquals(ChecklistConstants.MAX_UNDO_STACK, service.undoStackSize());
  }

  @Test
  void taskSortingAndUpcomingFilter_followDesignRules() throws IOException {
    Project alpha = service.createProject("Alpha");
    LocalDate today = LocalDate.now(FIXED_CLOCK);
    service.createTask("Zebra", SeedData.GENERAL_PROJECT_ID, SeedData.LOW_PRIORITY_ID, null);
    service.createTask("No due", alpha.id(), SeedData.HIGH_PRIORITY_ID, null);
    service.createTask("Due soon", alpha.id(), SeedData.HIGH_PRIORITY_ID, today.plusDays(2));
    service.createTask("Due later", alpha.id(), SeedData.HIGH_PRIORITY_ID, today.plusDays(15));

    List<Task> all = service.listTasks();
    assertEquals(
        List.of("Due soon", "Due later", "No due", "Zebra"),
        all.stream().map(Task::title).toList());

    List<Task> upcoming = service.listTasksFiltered(new TaskFilter(null, null, true));
    assertEquals(
        List.of("Due soon", "No due", "Zebra"), upcoming.stream().map(Task::title).toList());
  }

  @Test
  void templatesNotesAndReferentialGuards_enforceConstraints() throws IOException {
    Project work = service.createProject("Work");
    TaskTemplate tpl =
        service.createTemplate(
            "Release",
            List.of(new TemplateItem("Tag build", work.id(), SeedData.HIGH_PRIORITY_ID, 3)));
    List<Task> generated = service.applyTemplate(tpl.id());
    assertEquals(1, generated.size());
    assertEquals(LocalDate.of(2026, 12, 24), generated.get(0).dueDate());

    List<Task> overridden = service.applyTemplate(tpl.id(), SeedData.GENERAL_PROJECT_ID);
    assertEquals(SeedData.GENERAL_PROJECT_ID, overridden.get(0).projectId());
    service.deleteTask(overridden.get(0).id());

    Note standalone = service.createNote("Global idea", null, null);
    Note projOnly = service.createNote("Work memo", work.id(), null);
    Note scoped = service.createNote("Urgent memo", work.id(), SeedData.HIGH_PRIORITY_ID);
    List<Note> notes = service.listNotes();
    assertEquals(
        List.of(scoped.id(), projOnly.id(), standalone.id()),
        notes.stream().map(Note::id).toList());

    assertThrows(IllegalStateException.class, () -> service.deleteProject(work.id()));
    assertThrows(
        IllegalStateException.class, () -> service.deleteCategory(SeedData.HIGH_PRIORITY_ID));

    service.deleteTask(generated.get(0).id());
    service.deleteTemplate(tpl.id());
    service.deleteNote(projOnly.id());
    service.deleteNote(scoped.id());
    service.deleteProject(work.id());
    assertFalse(service.listProjects().stream().anyMatch(p -> p.id().equals(work.id())));

    service.createRecurringTask(
        new RecurringTaskInput(
            "Weekly review",
            SeedData.GENERAL_PROJECT_ID,
            SeedData.MEDIUM_PRIORITY_ID,
            LocalDate.of(2026, 12, 21),
            RecurrenceFrequency.WEEKLY,
            null));
    assertEquals(1, service.generateDueRecurringTasks());
  }

  @Test
  void deleteCategory_unusedMiddleStage_bridgesWaterfallLink() throws IOException {
    Category stageA = service.createCategory("Stage A", 10, null);
    Category stageC = service.createCategory("Stage C", 30, null);
    service.updateCategoryWaterfall(stageA.id(), stageA.sortOrder(), stageC.id());
    Category stageB = service.insertCategoryAfter(stageA.id(), "Stage B");
    service.deleteCategory(stageB.id());
    Category bridgedA =
        service.listCategories().stream()
            .filter(c -> c.id().equals(stageA.id()))
            .findFirst()
            .orElseThrow();
    assertEquals(stageC.id(), bridgedA.nextCategoryId());
  }

  @Test
  void leaveSharedProject_removesOnlySharedProjectAndItsItems() throws IOException {
    Project priv = service.createProject("Private");
    service.createTask("Keep task", priv.id(), SeedData.HIGH_PRIORITY_ID, null);
    assertThrows(IllegalStateException.class, () -> service.leaveSharedProject(priv.id()));

    Project shared =
        new Project("shared-1", "Shared", "folder-xyz", Instant.now(FIXED_CLOCK), false);
    LocalRepository repo = new LocalRepository(tempDir);
    List<Project> updated = new java.util.ArrayList<>(repo.loadProjects());
    updated.add(shared);
    repo.saveProjects(updated, Instant.now(FIXED_CLOCK));
    service.createTask("Shared task", shared.id(), SeedData.HIGH_PRIORITY_ID, null);
    service.createNote("Shared note", shared.id(), null);

    service.leaveSharedProject(shared.id());
    assertFalse(service.listProjects().stream().anyMatch(p -> p.id().equals(shared.id())));
    assertFalse(service.listTasks().stream().anyMatch(t -> "Shared task".equals(t.title())));
    assertTrue(service.listTasks().stream().anyMatch(t -> "Keep task".equals(t.title())));
  }

  @Test
  void allEntityTypes_supportCreateEditAndDelete() throws IOException {
    Project p = service.createProject("Alpha");
    Project pRenamed = service.renameProject(p.id(), "Alpha 2");
    assertEquals("Alpha 2", pRenamed.name());

    Category c = service.createCategory("Stage", SORT_INITIAL, null);
    Category cRenamed = service.renameCategory(c.id(), "Stage 2");
    assertEquals("Stage 2", cRenamed.name());
    assertEquals(
        SORT_UPDATED, service.updateCategoryWaterfall(c.id(), SORT_UPDATED, null).sortOrder());

    Task task = service.createTask("Draft", p.id(), c.id(), null);
    assertEquals("Edited", service.updateTask(task.id(), "Edited", p.id(), c.id(), null).title());
    service.deleteTask(task.id());
    verifyRecurringTemplateAndNoteCrud(p.id(), c.id());
    service.deleteCategory(c.id());
    service.deleteProject(p.id());
  }

  private void verifyRecurringTemplateAndNoteCrud(String projectId, String categoryId)
      throws IOException {
    RecurringTask rt =
        service.createRecurringTask(
            new RecurringTaskInput(
                "Ping",
                projectId,
                categoryId,
                LocalDate.of(2026, 12, 22),
                RecurrenceFrequency.WEEKLY,
                null));
    RecurringTask rtUpd =
        service.updateRecurringTask(
            rt.id(),
            new RecurringTaskInput(
                "Pong",
                projectId,
                categoryId,
                LocalDate.of(2026, 12, 23),
                RecurrenceFrequency.DAILY,
                null));
    assertEquals("Pong", rtUpd.title());
    service.deleteRecurringTask(rt.id());

    TaskTemplate tpl =
        service.createTemplate(
            "Tpl", List.of(new TemplateItem("One", projectId, categoryId, null)));
    TaskTemplate tplUpd =
        service.updateTemplate(
            tpl.id(), "Tpl 2", List.of(new TemplateItem("One edited", projectId, categoryId, 2)));
    assertEquals("One edited", tplUpd.items().get(0).title());
    service.deleteTemplate(tpl.id());

    Note note = service.createNote("Memo", projectId, categoryId);
    assertEquals("Memo 2", service.updateNote(note.id(), "Memo 2", projectId, null).content());
    service.deleteNote(note.id());
  }

  @Test
  void validation_rejectsWhitespaceDuplicatesNegativeOffsetsAndKeepsCategoryRenameAtomic()
      throws IOException {
    assertThrows(IllegalArgumentException.class, () -> service.createProject("  General  "));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.createCategory("  High Priority  ", SORT_INITIAL, null));
    service.createTemplate(
        "Morning",
        List.of(
            new TemplateItem("Step 1", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, 0)));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.createTemplate(
                "  Morning  ",
                List.of(
                    new TemplateItem(
                        "Step 2", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, 0))));
    assertThrows(
        IllegalArgumentException.class,
        () -> new TemplateItem("Bad", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, -1));

    Category c = service.createCategory("AlphaStage", 0, SeedData.HIGH_PRIORITY_ID);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.updateCategory(c.id(), "RenamedBad", SORT_INITIAL, SeedData.HIGH_PRIORITY_ID));
    assertTrue(service.listCategories().stream().anyMatch(cat -> "AlphaStage".equals(cat.name())));
    assertFalse(service.listCategories().stream().anyMatch(cat -> "RenamedBad".equals(cat.name())));
  }

  @Test
  void consecutiveUndoLastCompletion_popsReceiptsInLifoOrderAndPreservesOnInvalidLeave()
      throws IOException {
    Task t1 =
        service.createTask("First", SeedData.GENERAL_PROJECT_ID, SeedData.LOW_PRIORITY_ID, null);
    Task t2 =
        service.createTask("Second", SeedData.GENERAL_PROJECT_ID, SeedData.LOW_PRIORITY_ID, null);
    service.completeTask(t1.id());
    service.completeTask(t2.id());
    assertEquals(2, service.undoStackSize());

    assertThrows(
        IllegalStateException.class, () -> service.leaveSharedProject(SeedData.GENERAL_PROJECT_ID));
    assertEquals(2, service.undoStackSize());

    assertEquals(t2.id(), service.undoLastCompletion().id());
    assertEquals(1, service.undoStackSize());
    assertEquals(t1.id(), service.undoLastCompletion().id());
    assertEquals(0, service.undoStackSize());
    assertFalse(service.listTasks().stream().anyMatch(Task::deleted));
  }

  @Test
  void resolveNewTaskDefaults_prefersActiveFilterThenSessionDefaultAndClearsOnDelete()
      throws IOException {
    Project work = service.createProject("Work");
    Category custom = service.createCategory("Backlog", 99, null);
    List<Project> projects = service.listProjects();
    List<Category> categories = service.listCategories();

    assertEquals(work.id(), service.resolveNewTaskProjectId(work.id(), projects));
    assertEquals(custom.id(), service.resolveNewTaskCategoryId(custom.id(), categories));
    assertEquals(null, service.resolveNewTaskProjectId("missing-proj", projects));
    assertEquals(null, service.resolveNewTaskProjectId(null, null));

    Task first = service.createTask("First", work.id(), custom.id(), null);
    assertEquals(work.id(), service.lastCreatedProjectId());
    assertEquals(custom.id(), service.lastCreatedCategoryId());
    assertEquals(
        SeedData.GENERAL_PROJECT_ID,
        service.resolveNewTaskProjectId(SeedData.GENERAL_PROJECT_ID, projects));
    assertEquals(
        SeedData.HIGH_PRIORITY_ID,
        service.resolveNewTaskCategoryId(SeedData.HIGH_PRIORITY_ID, categories));
    assertEquals(work.id(), service.resolveNewTaskProjectId(null, projects));
    assertEquals(custom.id(), service.resolveNewTaskCategoryId(null, categories));

    service.updateTask(
        first.id(), "First Edited", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, null);
    var tpl =
        service.createTemplate(
            "Tpl",
            List.of(
                new com.gavel.checklist.core.model.TemplateItem(
                    "From Tpl", SeedData.GENERAL_PROJECT_ID, SeedData.HIGH_PRIORITY_ID, 0)));
    service.applyTemplate(tpl.id());
    service.deleteTask(first.id());
    assertEquals(work.id(), service.lastCreatedProjectId());
    assertEquals(custom.id(), service.lastCreatedCategoryId());

    service.deleteProject(work.id());
    assertEquals(null, service.lastCreatedProjectId());
    assertEquals(custom.id(), service.lastCreatedCategoryId());
    assertEquals(
        null,
        service.resolveNewTaskProjectId(
            null, projects.stream().filter(p -> !p.id().equals(work.id())).toList()));
  }

  @Test
  void unshareSharedProjectToPrivate_convertsToPrivateAndClearsRememberedProject()
      throws Exception {
    LocalRepository repo = new LocalRepository(tempDir.resolve("unshare-private"));
    Instant t0 = FIXED_CLOCK.instant();
    ChecklistService svc = new ChecklistService(repo, FIXED_CLOCK);
    svc.initialize();
    Project shared = svc.createProject("Shared Collab");
    repo.saveProjects(
        repo.loadProjects().stream()
            .map(
                p ->
                    p.id().equals(shared.id())
                        ? new Project(p.id(), p.name(), "folder-unshare", t0, false)
                        : p)
            .toList(),
        t0);
    Category high = svc.listCategories().get(0);
    svc.createTask("Task A", shared.id(), high.id(), null);
    assertEquals(shared.id(), svc.lastCreatedProjectId());

    Project privateCopy = svc.unshareSharedProjectToPrivate(shared.id());
    assertFalse(privateCopy.isShared());
    assertEquals("Shared Collab", privateCopy.name());
    assertEquals(null, svc.lastCreatedProjectId());
    assertEquals(1, svc.listTasks().size());
    assertEquals(privateCopy.id(), svc.listTasks().get(0).projectId());
  }
}
