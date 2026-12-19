package com.practice.goodmeet.modules.identity.application;

import com.practice.goodmeet.modules.identity.domain.Permission;
import com.practice.goodmeet.modules.identity.domain.PermissionRepository;
import com.practice.goodmeet.modules.identity.domain.RbacAuditLog;
import com.practice.goodmeet.modules.identity.domain.RbacAuditLogRepository;
import com.practice.goodmeet.modules.identity.domain.Role;
import com.practice.goodmeet.modules.identity.domain.RoleRepository;
import com.practice.goodmeet.modules.identity.domain.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RbacService {

  public record RoleView(
      UUID id, String name, String description, Set<String> permissions, Instant createdAt) {}

  public record PermissionView(UUID id, String code, String description) {}

  public record UserPermissionsView(UUID userId, Set<String> roles, Set<String> permissions) {}

  public record AuditLogView(
      UUID id,
      UUID actorUserId,
      String action,
      UUID targetUserId,
      String roleName,
      String permissionCode,
      String detail,
      Instant createdAt) {}

  private final RoleRepository roleRepository;
  private final PermissionRepository permissionRepository;
  private final UserRepository userRepository;
  private final RbacAuditLogRepository auditLogRepository;
  private final Clock clock;

  RbacService(
      RoleRepository roleRepository,
      PermissionRepository permissionRepository,
      UserRepository userRepository,
      RbacAuditLogRepository auditLogRepository,
      Clock clock) {
    this.roleRepository = roleRepository;
    this.permissionRepository = permissionRepository;
    this.userRepository = userRepository;
    this.auditLogRepository = auditLogRepository;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<RoleView> listRoles() {
    return roleRepository.findAll().stream().map(this::toRoleView).toList();
  }

  @Transactional
  public RoleView createRole(UUID actorUserId, String name, String description) {
    String normalized = Role.normalizeName(name);
    if (roleRepository.findByName(normalized).isPresent()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Role already exists: " + normalized);
    }
    Role role = roleRepository.save(Role.create(normalized, description, clock.instant()));
    auditLogRepository.save(
        RbacAuditLog.record(
            actorUserId,
            "ROLE_CREATED",
            null,
            role.name(),
            null,
            "Created role " + role.name(),
            clock.instant()));
    return toRoleView(role);
  }

  @Transactional(readOnly = true)
  public List<PermissionView> listPermissions() {
    return permissionRepository.findAll().stream()
        .map(p -> new PermissionView(p.id(), p.code(), p.description()))
        .toList();
  }

  @Transactional
  public PermissionView createPermission(UUID actorUserId, String code, String description) {
    String normalized = Permission.normalizeCode(code);
    if (permissionRepository.findByCode(normalized).isPresent()) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Permission already exists: " + normalized);
    }
    Permission permission = permissionRepository.save(Permission.create(normalized, description));
    auditLogRepository.save(
        RbacAuditLog.record(
            actorUserId,
            "PERMISSION_CREATED",
            null,
            null,
            permission.code(),
            "Created permission " + permission.code(),
            clock.instant()));
    return new PermissionView(permission.id(), permission.code(), permission.description());
  }

  @Transactional
  public RoleView assignPermissionToRole(UUID actorUserId, String roleName, String permissionCode) {
    Role role = requireRole(roleName);
    Permission permission = requirePermissionEntity(permissionCode);
    roleRepository.assignPermissionToRole(role.id(), permission.id());
    auditLogRepository.save(
        RbacAuditLog.record(
            actorUserId,
            "PERMISSION_ASSIGNED",
            null,
            role.name(),
            permission.code(),
            "Assigned permission " + permission.code() + " to role " + role.name(),
            clock.instant()));
    return toRoleView(role);
  }

  @Transactional
  public RoleView revokePermissionFromRole(
      UUID actorUserId, String roleName, String permissionCode) {
    Role role = requireRole(roleName);
    Permission permission = requirePermissionEntity(permissionCode);
    roleRepository.revokePermissionFromRole(role.id(), permission.id());
    auditLogRepository.save(
        RbacAuditLog.record(
            actorUserId,
            "PERMISSION_REVOKED",
            null,
            role.name(),
            permission.code(),
            "Revoked permission " + permission.code() + " from role " + role.name(),
            clock.instant()));
    return toRoleView(role);
  }

  @Transactional
  public UserPermissionsView assignRoleToUser(
      UUID actorUserId, UUID targetUserId, String roleName) {
    if (userRepository.findById(targetUserId).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + targetUserId);
    }
    Role role = requireRole(roleName);
    roleRepository.assignRoleToUser(targetUserId, role.id(), actorUserId, clock.instant());
    auditLogRepository.save(
        RbacAuditLog.record(
            actorUserId,
            "ROLE_ASSIGNED",
            targetUserId,
            role.name(),
            null,
            "Assigned role " + role.name() + " to user " + targetUserId,
            clock.instant()));
    return getUserPermissions(targetUserId);
  }

  @Transactional
  public UserPermissionsView revokeRoleFromUser(
      UUID actorUserId, UUID targetUserId, String roleName) {
    Role role = requireRole(roleName);
    roleRepository.revokeRoleFromUser(targetUserId, role.id());
    auditLogRepository.save(
        RbacAuditLog.record(
            actorUserId,
            "ROLE_REVOKED",
            targetUserId,
            role.name(),
            null,
            "Revoked role " + role.name() + " from user " + targetUserId,
            clock.instant()));
    return getUserPermissions(targetUserId);
  }

  @Transactional(readOnly = true)
  public UserPermissionsView getUserPermissions(UUID userId) {
    Set<String> roles =
        roleRepository.findRolesByUserId(userId).stream()
            .map(Role::name)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    Set<String> permissions = roleRepository.findPermissionCodesByUserId(userId);
    return new UserPermissionsView(userId, roles, permissions);
  }

  @Transactional(readOnly = true)
  public List<AuditLogView> listAuditLogs() {
    return auditLogRepository.findAllOrderByCreatedAtDesc().stream()
        .map(
            l ->
                new AuditLogView(
                    l.id(),
                    l.actorUserId(),
                    l.action(),
                    l.targetUserId(),
                    l.roleName(),
                    l.permissionCode(),
                    l.detail(),
                    l.createdAt()))
        .toList();
  }

  private Role requireRole(String roleName) {
    return roleRepository
        .findByName(Role.normalizeName(roleName))
        .orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Role not found: " + roleName));
  }

  private Permission requirePermissionEntity(String code) {
    return permissionRepository
        .findByCode(Permission.normalizeCode(code))
        .orElseThrow(
            () ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Permission not found: " + code));
  }

  private RoleView toRoleView(Role role) {
    return new RoleView(
        role.id(),
        role.name(),
        role.description(),
        roleRepository.findPermissionCodesByRoleId(role.id()),
        role.createdAt());
  }
}
