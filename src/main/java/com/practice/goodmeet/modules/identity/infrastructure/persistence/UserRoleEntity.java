package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_roles")
@IdClass(UserRoleEntity.UserRoleId.class)
class UserRoleEntity {

  static class UserRoleId implements Serializable {
    private UUID userId;
    private UUID roleId;

    UserRoleId() {}

    UserRoleId(UUID userId, UUID roleId) {
      this.userId = userId;
      this.roleId = roleId;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) return true;
      if (!(o instanceof UserRoleId that)) return false;
      return java.util.Objects.equals(userId, that.userId)
          && java.util.Objects.equals(roleId, that.roleId);
    }

    @Override
    public int hashCode() {
      return java.util.Objects.hash(userId, roleId);
    }
  }

  @Id
  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Id
  @Column(name = "role_id", nullable = false)
  private UUID roleId;

  @Column(name = "assigned_at", nullable = false)
  private Instant assignedAt;

  @Column(name = "assigned_by")
  private UUID assignedBy;

  protected UserRoleEntity() {}

  UserRoleEntity(UUID userId, UUID roleId, Instant assignedAt, UUID assignedBy) {
    this.userId = userId;
    this.roleId = roleId;
    this.assignedAt = assignedAt;
    this.assignedBy = assignedBy;
  }

  UUID getUserId() {
    return userId;
  }

  UUID getRoleId() {
    return roleId;
  }

  Instant getAssignedAt() {
    return assignedAt;
  }

  UUID getAssignedBy() {
    return assignedBy;
  }
}
