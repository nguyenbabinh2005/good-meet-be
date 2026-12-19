package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import com.practice.goodmeet.modules.identity.domain.Role;
import com.practice.goodmeet.modules.identity.domain.RoleRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaRoleRepository implements RoleRepository {

  private final SpringDataRoleRepository roleRepository;
  private final SpringDataUserRoleRepository userRoleRepository;
  private final SpringDataRolePermissionRepository rolePermissionRepository;

  JpaRoleRepository(
      SpringDataRoleRepository roleRepository,
      SpringDataUserRoleRepository userRoleRepository,
      SpringDataRolePermissionRepository rolePermissionRepository) {
    this.roleRepository = roleRepository;
    this.userRoleRepository = userRoleRepository;
    this.rolePermissionRepository = rolePermissionRepository;
  }

  @Override
  public Role save(Role role) {
    return toDomain(
        roleRepository.save(
            new RoleEntity(role.id(), role.name(), role.description(), role.createdAt())));
  }

  @Override
  public Optional<Role> findById(UUID id) {
    return roleRepository.findById(id).map(JpaRoleRepository::toDomain);
  }

  @Override
  public Optional<Role> findByName(String name) {
    return roleRepository.findByName(name).map(JpaRoleRepository::toDomain);
  }

  @Override
  public List<Role> findAll() {
    return roleRepository.findAll().stream().map(JpaRoleRepository::toDomain).toList();
  }

  @Override
  public void deleteById(UUID id) {
    roleRepository.deleteById(id);
  }

  @Override
  public List<Role> findRolesByUserId(UUID userId) {
    return userRoleRepository.findRolesByUserId(userId).stream()
        .map(JpaRoleRepository::toDomain)
        .toList();
  }

  @Override
  public void assignRoleToUser(UUID userId, UUID roleId, UUID assignedBy, Instant assignedAt) {
    var id = new UserRoleEntity.UserRoleId(userId, roleId);
    if (!userRoleRepository.existsById(id)) {
      userRoleRepository.save(new UserRoleEntity(userId, roleId, assignedAt, assignedBy));
    }
  }

  @Override
  public void revokeRoleFromUser(UUID userId, UUID roleId) {
    userRoleRepository.deleteById(new UserRoleEntity.UserRoleId(userId, roleId));
  }

  @Override
  public void assignPermissionToRole(UUID roleId, UUID permissionId) {
    var id = new RolePermissionEntity.RolePermissionId(roleId, permissionId);
    if (!rolePermissionRepository.existsById(id)) {
      rolePermissionRepository.save(new RolePermissionEntity(roleId, permissionId));
    }
  }

  @Override
  public void revokePermissionFromRole(UUID roleId, UUID permissionId) {
    rolePermissionRepository.deleteById(new RolePermissionEntity.RolePermissionId(roleId, permissionId));
  }

  @Override
  public boolean userHasPermission(UUID userId, String permissionCode) {
    return userRoleRepository.userHasPermission(userId, permissionCode);
  }

  @Override
  public boolean roleHasPermission(String roleName, String permissionCode) {
    return rolePermissionRepository.roleHasPermission(roleName, permissionCode);
  }

  @Override
  public Set<String> findPermissionCodesByUserId(UUID userId) {
    return userRoleRepository.findPermissionCodesByUserId(userId);
  }

  @Override
  public Set<String> findPermissionCodesByRoleId(UUID roleId) {
    return rolePermissionRepository.findPermissionCodesByRoleId(roleId);
  }

  private static Role toDomain(RoleEntity entity) {
    return new Role(entity.getId(), entity.getName(), entity.getDescription(), entity.getCreatedAt());
  }
}
