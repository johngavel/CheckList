/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.android.sync;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.gavel.checklist.android.app.ChecklistApp;

/** Periodic 15-minute {@link Worker} running background Google Drive sync when connected. */
public final class DriveSyncWorker extends Worker {

  public DriveSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
    super(context, params);
  }

  @NonNull
  @Override
  public Result doWork() {
    return execute(ChecklistApp.from(getApplicationContext()));
  }

  static Result execute(ChecklistApp app) {
    if (app == null || app.syncController() == null) {
      return Result.success();
    }
    return app.syncController().runBlockingSyncForWorker() ? Result.success() : Result.retry();
  }
}
