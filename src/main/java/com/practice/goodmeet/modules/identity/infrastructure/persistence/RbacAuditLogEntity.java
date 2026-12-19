package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rbac_audit_logs")
class RbacAuditLogEntity {

  @Id private UUID id;

  @Column(name = "actor_user_id")
  private UUID actorUserId;

  @Column(name = "action", nullable = false, length = 50)
  private String action;

  @Column(name = "target_user_id")
  private UUID targetUserId;

  @Column(name = "role_name", length = 50)
  private String roleName;

  @Column(name = "permission_code", length = 100)
  private String permissionCode;

  @Column(name = "detail", length = 500)
  private String detail;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected RbacAuditLogEntity() {}

  RbacAuditLogEntity(
      UUID id,
      UUID actorUserId,
      String action,
      UUID targetUserId,
      String roleName,
      String permissionCode,
      String detail,
      Instant createdAt) {
    this.id = id;
    this.actorUserId = actorUserId;
    this.action = action;
    this.targetUserId = targetUserId;
    this.roleName = roleName;
    this.permissionCode = permissionCode;
    this.detail = detail;
    this.createdAt = createdAt;
  }

  UUID getId() {
    return id;
  }

  UUID getActorUserId() {
    return actorUserId;
  }

  String getAction() {
    return action;
  }

  UUID getTargetUserId() {
    return targetUserId;
  }

  String getRoleName() {
    return roleName;
  }

  String getPermissionCode() {
    return permissionCode;
  }

  String getDetail() {
    return detail;
  }

  Instant getCreatedAt() {
    return createdAt;
  }
}
