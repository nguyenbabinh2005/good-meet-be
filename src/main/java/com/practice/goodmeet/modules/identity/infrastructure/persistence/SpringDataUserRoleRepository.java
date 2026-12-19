package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataUserRoleRepository
    extends JpaRepository<UserRoleEntity, UserRoleEntity.UserRoleId> {

  @Query(
      """
      SELECT r FROM RoleEntity r
      JOIN UserRoleEntity ur ON ur.roleId = r.id
      WHERE ur.userId = :userId
      """)
  List<RoleEntity> findRolesByUserId(@Param("userId") UUID userId);

  @Query(
      """
      SELECT CASE WHEN COUNT(p) > 0 THEN true ELSE false END
      FROM UserRoleEntity ur
      JOIN RolePermissionEntity rp ON rp.roleId = ur.roleId
      JOIN PermissionEntity p ON p.id = rp.permissionId
      WHERE ur.userId = :userId AND lower(p.code) = lower(:permissionCode)
      """)
  boolean userHasPermission(
      @Param("userId") UUID userId, @Param("permissionCode") String permissionCode);

  @Query(
      """
      SELECT DISTINCT p.code
      FROM UserRoleEntity ur
      JOIN RolePermissionEntity rp ON rp.roleId = ur.roleId
      JOIN PermissionEntity p ON p.id = rp.permissionId
      WHERE ur.userId = :userId
      """)
  Set<String> findPermissionCodesByUserId(@Param("userId") UUID userId);
}
