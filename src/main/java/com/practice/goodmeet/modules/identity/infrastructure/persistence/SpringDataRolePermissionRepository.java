package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataRolePermissionRepository
    extends JpaRepository<RolePermissionEntity, RolePermissionEntity.RolePermissionId> {

  @Query(
      """
      SELECT CASE WHEN COUNT(p) > 0 THEN true ELSE false END
      FROM RoleEntity r
      JOIN RolePermissionEntity rp ON rp.roleId = r.id
      JOIN PermissionEntity p ON p.id = rp.permissionId
      WHERE upper(r.name) = upper(:roleName) AND lower(p.code) = lower(:permissionCode)
      """)
  boolean roleHasPermission(
      @Param("roleName") String roleName, @Param("permissionCode") String permissionCode);

  @Query(
      """
      SELECT p.code
      FROM RolePermissionEntity rp
      JOIN PermissionEntity p ON p.id = rp.permissionId
      WHERE rp.roleId = :roleId
      """)
  Set<String> findPermissionCodesByRoleId(@Param("roleId") UUID roleId);
}
