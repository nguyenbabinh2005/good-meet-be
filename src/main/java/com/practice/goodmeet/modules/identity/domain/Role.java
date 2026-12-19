package com.practice.goodmeet.modules.identity.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

public record Role(UUID id, String name, String description, Instant createdAt) {

  public static final String ADMIN = "ADMIN";
  public static final String MEMBER = "MEMBER";
  public static final String GUEST = "GUEST";

  public static Role create(String name, String description, Instant now) {
    return new Role(
        UUID.randomUUID(),
        normalizeName(name),
        description == null ? null : description.strip(),
        now);
  }

  public static String normalizeName(String name) {
    return name.strip().toUpperCase(Locale.ROOT);
  }
}
