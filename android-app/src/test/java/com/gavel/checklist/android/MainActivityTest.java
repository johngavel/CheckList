/*
 * Copyright (c) 2026 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.gavel.checklist.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {

  @Test
  public void mainActivity_launchesWithCascadeChecklistTitle() {
    MainActivity activity = Robolectric.buildActivity(MainActivity.class).create().start().get();
    assertNotNull(activity);
    assertEquals("Cascade Checklist", activity.getString(R.string.app_name));
  }
}
