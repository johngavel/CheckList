/*
 * Copyright (c) 2026-2027 John J. Gavel
 * SPDX-License-Identifier: MIT
 */

package com.gavel.checklist.core.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import java.time.Instant;
import java.time.LocalDate;

/** Factory providing the shared pretty-printed {@link Gson} configuration for {@code sync-core}. */
public final class GsonFactory {

  private static final Gson SHARED_GSON = buildGson();

  private GsonFactory() {}

  /**
   * Returns the shared thread-safe {@link Gson} instance configured for {@link Instant} and {@link
   * LocalDate}.
   *
   * @return configured Gson instance
   */
  public static Gson getGson() {
    return SHARED_GSON;
  }

  private static Gson buildGson() {
    JsonSerializer<Instant> instantSerializer =
        (src, typeOfSrc, context) -> new JsonPrimitive(src.toString());
    JsonDeserializer<Instant> instantDeserializer =
        (json, typeOfT, context) -> Instant.parse(json.getAsString());
    JsonSerializer<LocalDate> dateSerializer =
        (src, typeOfSrc, context) -> new JsonPrimitive(src.toString());
    JsonDeserializer<LocalDate> dateDeserializer =
        (json, typeOfT, context) -> LocalDate.parse(json.getAsString());

    return new GsonBuilder()
        .setPrettyPrinting()
        .registerTypeAdapter(Instant.class, instantSerializer)
        .registerTypeAdapter(Instant.class, instantDeserializer)
        .registerTypeAdapter(LocalDate.class, dateSerializer)
        .registerTypeAdapter(LocalDate.class, dateDeserializer)
        .create();
  }
}
