/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.desktop.app;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Exclusive file lock preventing multiple desktop instances from writing to one directory. */
public final class SingleInstanceLock implements AutoCloseable {

  private static final Logger LOGGER = Logger.getLogger(SingleInstanceLock.class.getName());

  private final FileChannel channel;
  private final FileLock lock;

  private SingleInstanceLock(FileChannel channel, FileLock lock) {
    this.channel = channel;
    this.lock = lock;
  }

  /** Attempts to acquire {@code dataDir/.lock}; returns {@code null} if already held. */
  public static SingleInstanceLock tryAcquire(Path dataDir) throws IOException {
    Objects.requireNonNull(dataDir, "dataDir must not be null");
    Files.createDirectories(dataDir);
    Path lockPath = AppPaths.lockFile(dataDir);
    FileChannel channel =
        FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
    try {
      FileLock lock = channel.tryLock();
      if (lock == null) {
        channel.close();
        return null;
      }
      return new SingleInstanceLock(channel, lock);
    } catch (OverlappingFileLockException ex) {
      channel.close();
      return null;
    } catch (IOException ex) {
      channel.close();
      throw ex;
    }
  }

  @Override
  public void close() {
    try {
      if (lock.isValid()) {
        lock.release();
      }
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Failed to release lock cleanly", ex);
    }
    try {
      channel.close();
    } catch (IOException ex) {
      LOGGER.log(Level.WARNING, "Failed to close lock channel cleanly", ex);
    }
  }
}
