package com.practice.goodmeet.modules.identity.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface RoleRepository {

  Role save(Role role);

  Optional<Role> findById(UUID id);

  Optional<Role> findByName(String name);

  List<Role> findAll();

  void deleteById(UUID id);

  List<Role> findRolesByUserId(UUID userId);

  void assignRoleToUser(UUID userId, UUID roleId, UUID assignedBy, Instant assignedAt);

  void revokeRoleFromUser(UUID userId, UUID roleId);

  void assignPermissionToRole(UUID roleId, UUID permissionId);

  void revokePermissionFromRole(UUID roleId, UUID permissionId);

  boolean userHasPermission(UUID userId, String permissionCode);

  boolean roleHasPermission(String roleName, String permissionCode);

  Set<String> findPermissionCodesByUserId(UUID userId);

  Set<String> findPermissionCodesByRoleId(UUID roleId);
}
