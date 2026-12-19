package com.practice.goodmeet.modules.identity.domain;

import java.util.Locale;
import java.util.UUID;

public record Permission(UUID id, String code, String description) {

  public static Permission create(String code, String description) {
    return new Permission(
        UUID.randomUUID(),
        normalizeCode(code),
        description == null ? null : description.strip());
  }

  public static String normalizeCode(String code) {
    return code.strip().toLowerCase(Locale.ROOT);
  }
}
