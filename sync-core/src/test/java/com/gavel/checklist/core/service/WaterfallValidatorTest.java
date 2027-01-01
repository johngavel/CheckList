/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gavel.checklist.core.model.Category;
import com.gavel.checklist.core.storage.SeedData;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class WaterfallValidatorTest {

  private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");

  private static final int ORDER_LOW = 10;
  private static final int ORDER_HIGH = 20;

  @Test
  void validate_rejectsSelfLinkMissingTargetSharedTargetAndInvalidOrder() {
    Category badSelf = new Category("c1", "One", ORDER_LOW, "c1", NOW, false);
    assertThrows(
        IllegalArgumentException.class, () -> WaterfallValidator.validate(List.of(badSelf)));

    Category badOrderA = new Category("c1", "A", ORDER_HIGH, "c2", NOW, false);
    Category badOrderB = new Category("c2", "B", ORDER_HIGH, null, NOW, false);
    assertThrows(
        IllegalArgumentException.class,
        () -> WaterfallValidator.validate(List.of(badOrderA, badOrderB)));

    Category fanInA = new Category("c1", "A", 1, "c3", NOW, false);
    Category fanInB = new Category("c2", "B", 2, "c3", NOW, false);
    Category fanInC = new Category("c3", "C", ORDER_LOW, null, NOW, false);
    assertThrows(
        IllegalArgumentException.class,
        () -> WaterfallValidator.validate(List.of(fanInA, fanInB, fanInC)));
  }

  @Test
  void insertBeforeAndAfter_shiftTightIntegersAndBridgeCorrectly() {
    Category first = new Category("a", "First", 10, "b", NOW, false);
    Category second = new Category("b", "Second", 11, null, NOW, false);
    Category inserted = new Category("mid", "Middle", 0, null, NOW, false);

    List<Category> afterInsert =
        WaterfallValidator.insertBefore(List.of(first, second), "b", inserted, NOW);
    Category a = findById(afterInsert, "a");
    Category mid = findById(afterInsert, "mid");
    Category b = findById(afterInsert, "b");
    assertEquals("mid", a.nextCategoryId());
    assertEquals("b", mid.nextCategoryId());
    assertTrue(a.sortOrder() < mid.sortOrder());
    assertTrue(mid.sortOrder() < b.sortOrder());

    Category tail = new Category("tail", "Tail", 0, null, NOW, false);
    List<Category> withTail = WaterfallValidator.insertAfter(afterInsert, "b", tail, NOW);
    assertEquals("tail", findById(withTail, "b").nextCategoryId());
    assertTrue(findById(withTail, "b").sortOrder() < findById(withTail, "tail").sortOrder());
  }

  @Test
  void moveEarlierLaterDetachAndDelete_maintainChainConsistency() {
    List<Category> base =
        List.of(
            new Category(
                SeedData.HIGH_PRIORITY_ID, "High", 1, SeedData.MEDIUM_PRIORITY_ID, NOW, false),
            new Category(
                SeedData.MEDIUM_PRIORITY_ID, "Medium", 2, SeedData.LOW_PRIORITY_ID, NOW, false),
            new Category(SeedData.LOW_PRIORITY_ID, "Low", 3, null, NOW, false));
    List<Category> swapped = WaterfallValidator.moveEarlier(base, SeedData.MEDIUM_PRIORITY_ID, NOW);
    assertEquals(
        SeedData.HIGH_PRIORITY_ID, findById(swapped, SeedData.MEDIUM_PRIORITY_ID).nextCategoryId());
    assertEquals(
        SeedData.LOW_PRIORITY_ID, findById(swapped, SeedData.HIGH_PRIORITY_ID).nextCategoryId());

    List<Category> detached =
        WaterfallValidator.detachCategory(base, SeedData.MEDIUM_PRIORITY_ID, NOW);
    assertEquals(
        SeedData.LOW_PRIORITY_ID, findById(detached, SeedData.HIGH_PRIORITY_ID).nextCategoryId());
    assertNull(findById(detached, SeedData.MEDIUM_PRIORITY_ID).nextCategoryId());
    assertTrue(!findById(detached, SeedData.MEDIUM_PRIORITY_ID).deleted());

    List<Category> deleted =
        WaterfallValidator.bridgeOnDelete(base, SeedData.MEDIUM_PRIORITY_ID, NOW);
    assertEquals(
        SeedData.LOW_PRIORITY_ID, findById(deleted, SeedData.HIGH_PRIORITY_ID).nextCategoryId());
    assertTrue(findById(deleted, SeedData.MEDIUM_PRIORITY_ID).deleted());

    List<List<Category>> chains = WaterfallValidator.buildChains(detached);
    assertEquals(2, chains.size());
    assertEquals(
        List.of(SeedData.HIGH_PRIORITY_ID, SeedData.LOW_PRIORITY_ID),
        chains.get(0).stream().map(Category::id).toList());
    assertEquals(
        List.of(SeedData.MEDIUM_PRIORITY_ID), chains.get(1).stream().map(Category::id).toList());
  }

  @Test
  void boundaryMovesAndCycle_throwDescriptiveErrors() {
    List<Category> chain =
        List.of(
            new Category("a", "A", 1, "b", NOW, false),
            new Category("b", "B", 2, null, NOW, false));
    assertThrows(
        IllegalArgumentException.class, () -> WaterfallValidator.moveEarlier(chain, "a", NOW));
    assertThrows(
        IllegalArgumentException.class, () -> WaterfallValidator.moveLater(chain, "b", NOW));

    List<Category> missingLink = List.of(new Category("a", "A", 1, "missing", NOW, false));
    assertThrows(IllegalArgumentException.class, () -> WaterfallValidator.validate(missingLink));

    List<Category> cycle =
        List.of(
            new Category("a", "A", 1, "b", NOW, false), new Category("b", "B", 2, "a", NOW, false));
    assertThrows(IllegalArgumentException.class, () -> WaterfallValidator.validate(cycle));
  }

  private static Category findById(List<Category> list, String id) {
    return list.stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
  }
}
