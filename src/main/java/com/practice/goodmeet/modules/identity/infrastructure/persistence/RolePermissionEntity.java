package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "role_permissions")
@IdClass(RolePermissionEntity.RolePermissionId.class)
class RolePermissionEntity {

  static class RolePermissionId implements Serializable {
    private UUID roleId;
    private UUID permissionId;

    RolePermissionId() {}

    RolePermissionId(UUID roleId, UUID permissionId) {
      this.roleId = roleId;
      this.permissionId = permissionId;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) return true;
      if (!(o instanceof RolePermissionId that)) return false;
      return java.util.Objects.equals(roleId, that.roleId)
          && java.util.Objects.equals(permissionId, that.permissionId);
    }

    @Override
    public int hashCode() {
      return java.util.Objects.hash(roleId, permissionId);
    }
  }

  @Id
  @Column(name = "role_id", nullable = false)
  private UUID roleId;

  @Id
  @Column(name = "permission_id", nullable = false)
  private UUID permissionId;

  protected RolePermissionEntity() {}

  RolePermissionEntity(UUID roleId, UUID permissionId) {
    this.roleId = roleId;
    this.permissionId = permissionId;
  }

  UUID getRoleId() {
    return roleId;
  }

  UUID getPermissionId() {
    return permissionId;
  }
}
