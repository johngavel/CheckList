/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

class ModuleBoundaryTest {

  @Test
  void syncCore_mustNotDependOnSwingOrAndroid() {
    JavaClasses coreClasses =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.gavel.checklist.core");

    noClasses()
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("javax.swing..", "java.awt..", "javafx..", "android..", "androidx..")
        .check(coreClasses);
  }
}
