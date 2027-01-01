/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.storage;

import com.gavel.checklist.core.model.ChecklistConstants;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * UTF-8 JSON serializer/deserializer with {@code schemaVersion} validation, {@code .bak} backups,
 * and atomic file replacement.
 */
public final class JsonStore {

  private static final Logger LOGGER = Logger.getLogger(JsonStore.class.getName());
  private static final String SCHEMA_VERSION_FIELD = "schemaVersion";
  private static final String TMP_SUFFIX = ".tmp";
  private static final String BAK_SUFFIX = ".bak";

  private final Gson gson;

  /** Creates a new {@link JsonStore} using the shared {@link GsonFactory}. */
  public JsonStore() {
    this.gson = GsonFactory.getGson();
  }

  /**
   * Reads a versioned list from {@code path}, returning an empty list if the file does not exist.
   *
   * @param path target JSON file
   * @param itemClass element class inside the envelope
   * @param <T> element type
   * @return immutable list of deserialized items
   * @throws IOException on read, parse, or unsupported {@code schemaVersion} errors
   */
  public <T> List<T> readList(Path path, Class<T> itemClass) throws IOException {
    Objects.requireNonNull(path, "path must not be null");
    Objects.requireNonNull(itemClass, "itemClass must not be null");
    if (!Files.exists(path)) {
      return List.of();
    }
    try {
      String json = Files.readString(path, StandardCharsets.UTF_8);
      if (json.isBlank() && Files.exists(backupPath(path))) {
        throw new IOException("Blank primary JSON file: " + path.getFileName());
      }
      return parseListJson(json, itemClass);
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException primaryEx) {
      return recoverListFromBackup(path, itemClass, primaryEx);
    }
  }

  private <T> List<T> recoverListFromBackup(Path path, Class<T> itemClass, IOException primaryEx)
      throws IOException {
    Path backup = backupPath(path);
    if (!Files.exists(backup)) {
      throw primaryEx;
    }
    try {
      String json = Files.readString(backup, StandardCharsets.UTF_8);
      List<T> recovered = parseListJson(json, itemClass);
      LOGGER.log(Level.WARNING, "Recovered " + path.getFileName() + " from .bak backup", primaryEx);
      return recovered;
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (IOException backupEx) {
      primaryEx.addSuppressed(backupEx);
      throw primaryEx;
    }
  }

  /**
   * Serializes {@code items} inside a {@link SchemaEnvelope} and writes atomically to {@code path}.
   *
   * @param path target JSON file
   * @param items items to persist
   * @param itemClass element class
   * @param <T> element type
   * @throws IOException on write errors
   */
  public <T> void writeList(Path path, List<T> items, Class<T> itemClass) throws IOException {
    Objects.requireNonNull(path, "path must not be null");
    Objects.requireNonNull(itemClass, "itemClass must not be null");
    String json = toListJson(items, itemClass);
    writeAtomic(path, json);
  }

  /**
   * Parses a {@link SchemaEnvelope} JSON string into an immutable list while enforcing {@link
   * ChecklistConstants#SCHEMA_VERSION}.
   *
   * @param json JSON string to parse
   * @param itemClass element class
   * @param <T> element type
   * @return immutable list of parsed items
   * @throws IOException if JSON is invalid or {@code schemaVersion} exceeds supported version
   */
  public <T> List<T> parseListJson(String json, Class<T> itemClass) throws IOException {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      JsonObject root = parseValidatedRoot(json);
      Type envelopeType = TypeToken.getParameterized(SchemaEnvelope.class, itemClass).getType();
      SchemaEnvelope<T> envelope = gson.fromJson(root, envelopeType);
      return validateEnvelopeItems(envelope, itemClass);
    } catch (SchemaVersionException ex) {
      throw ex;
    } catch (RuntimeException ex) {
      if (isJsonPayloadFailure(ex)) {
        throw new IOException("Invalid JSON list payload for " + itemClass.getSimpleName(), ex);
      }
      throw ex;
    }
  }

  private static boolean isJsonPayloadFailure(Throwable ex) {
    Throwable cause = ex.getCause();
    return ex instanceof com.google.gson.JsonParseException
        || ex instanceof IllegalStateException
        || ex instanceof IllegalArgumentException
        || ex instanceof UnsupportedOperationException
        || ex instanceof java.time.DateTimeException
        || cause instanceof IllegalArgumentException
        || cause instanceof NullPointerException
        || cause instanceof java.time.DateTimeException;
  }

  private static <T> List<T> validateEnvelopeItems(SchemaEnvelope<T> envelope, Class<T> itemClass)
      throws IOException {
    if (envelope == null || envelope.items() == null) {
      return List.of();
    }
    if (envelope.items().stream().anyMatch(Objects::isNull)) {
      throw new IOException("Null item inside JSON list for " + itemClass.getSimpleName());
    }
    return List.copyOf(envelope.items());
  }

  private static JsonObject parseValidatedRoot(String json) throws SchemaVersionException {
    JsonObject root = JsonParser.parseString(json).getAsJsonObject();
    JsonElement versionEl = root.get(SCHEMA_VERSION_FIELD);
    int version =
        versionEl == null || versionEl.isJsonNull()
            ? ChecklistConstants.SCHEMA_VERSION
            : versionEl.getAsInt();
    if (version > ChecklistConstants.SCHEMA_VERSION) {
      throw new SchemaVersionException(version, ChecklistConstants.SCHEMA_VERSION);
    }
    if (versionEl != null && versionEl.isJsonNull()) {
      root.addProperty(SCHEMA_VERSION_FIELD, version);
    }
    return root;
  }

  /**
   * Formats {@code items} inside a {@link SchemaEnvelope} JSON string.
   *
   * @param items items to serialize
   * @param itemClass element class
   * @param <T> element type
   * @return pretty-printed JSON string
   */
  public <T> String toListJson(List<T> items, Class<T> itemClass) {
    SchemaEnvelope<T> envelope = new SchemaEnvelope<>(ChecklistConstants.SCHEMA_VERSION, items);
    Type envelopeType = TypeToken.getParameterized(SchemaEnvelope.class, itemClass).getType();
    return gson.toJson(envelope, envelopeType) + System.lineSeparator();
  }

  /**
   * Reads a single JSON object of {@code type} from {@code path}, returning {@code defaultValue} if
   * the file does not exist.
   *
   * @param path target JSON file
   * @param type object class
   * @param defaultValue fallback when missing
   * @param <T> object type
   * @return deserialized object or {@code defaultValue}
   * @throws IOException on I/O errors
   */
  public <T> T readObject(Path path, Class<T> type, T defaultValue) throws IOException {
    Objects.requireNonNull(path, "path must not be null");
    Objects.requireNonNull(type, "type must not be null");
    if (!Files.exists(path)) {
      return defaultValue;
    }
    try {
      return parseObjectFile(path, type, defaultValue);
    } catch (IOException primaryEx) {
      return recoverObjectFromBackup(path, type, defaultValue, primaryEx);
    }
  }

  private <T> T parseObjectFile(Path path, Class<T> type, T defaultValue) throws IOException {
    String json = Files.readString(path, StandardCharsets.UTF_8);
    if (json.isBlank() && Files.exists(backupPath(path))) {
      throw new IOException("Blank primary JSON file: " + path.getFileName());
    }
    try {
      T parsed = gson.fromJson(json, type);
      return parsed == null ? defaultValue : parsed;
    } catch (RuntimeException ex) {
      if (isJsonPayloadFailure(ex)) {
        throw new IOException("Invalid JSON object in " + path.getFileName(), ex);
      }
      throw ex;
    }
  }

  private <T> T recoverObjectFromBackup(
      Path path, Class<T> type, T defaultValue, IOException primaryEx) throws IOException {
    Path backup = backupPath(path);
    if (!Files.exists(backup)) {
      throw primaryEx;
    }
    try {
      T recovered = parseObjectFile(backup, type, defaultValue);
      LOGGER.log(Level.WARNING, "Recovered " + path.getFileName() + " from .bak backup", primaryEx);
      return recovered;
    } catch (IOException backupEx) {
      primaryEx.addSuppressed(backupEx);
      throw primaryEx;
    }
  }

  private static Path backupPath(Path target) {
    return target.resolveSibling(target.getFileName() + BAK_SUFFIX);
  }

  /**
   * Serializes a single object as pretty JSON and writes atomically to {@code path}.
   *
   * @param path target JSON file
   * @param value object to serialize
   * @param <T> object type
   * @throws IOException on write errors
   */
  public <T> void writeObject(Path path, T value) throws IOException {
    Objects.requireNonNull(path, "path must not be null");
    Objects.requireNonNull(value, "value must not be null");
    writeAtomic(path, gson.toJson(value) + System.lineSeparator());
  }

  /**
   * Writes UTF-8 text using a {@code .bak} backup copy, {@code .tmp} staging file, and atomic move.
   *
   * @param target destination file path
   * @param content UTF-8 file contents
   * @throws IOException on write or move failure
   */
  public void writeAtomic(Path target, String content) throws IOException {
    Path parent = target.getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    Path absTarget = target.toAbsolutePath();
    Path tempParent =
        Objects.requireNonNull(
            parent != null ? parent : absTarget.getParent(), "Target directory must not be null");
    Path temp = Files.createTempFile(tempParent, absTarget.getFileName() + ".", TMP_SUFFIX);
    try {
      Files.writeString(temp, content, StandardCharsets.UTF_8);
      backupTargetIfSafe(target);
      try {
        Files.move(
            temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException ex) {
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
      }
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  private static void backupTargetIfSafe(Path target) throws IOException {
    if (!Files.exists(target)) {
      return;
    }
    Path backup = backupPath(target);
    if (Files.size(target) == 0L && Files.exists(backup)) {
      return;
    }
    Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
  }
}
