package com.practice.goodmeet.modules.identity.domain;

import java.time.Instant;
import java.util.UUID;

public record RbacAuditLog(
    UUID id,
    UUID actorUserId,
    String action,
    UUID targetUserId,
    String roleName,
    String permissionCode,
    String detail,
    Instant createdAt) {

  public static RbacAuditLog record(
      UUID actorUserId,
      String action,
      UUID targetUserId,
      String roleName,
      String permissionCode,
      String detail,
      Instant now) {
    return new RbacAuditLog(
        UUID.randomUUID(), actorUserId, action, targetUserId, roleName, permissionCode, detail, now);
  }
}
