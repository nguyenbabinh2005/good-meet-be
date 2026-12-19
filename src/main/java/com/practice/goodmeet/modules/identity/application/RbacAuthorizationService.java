package com.practice.goodmeet.modules.identity.application;

import com.practice.goodmeet.modules.identity.contract.RbacAuthorizer;
import com.practice.goodmeet.modules.identity.domain.Permission;
import com.practice.goodmeet.modules.identity.domain.Role;
import com.practice.goodmeet.modules.identity.domain.RoleRepository;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RbacAuthorizationService implements RbacAuthorizer {

  private final RoleRepository roleRepository;

  RbacAuthorizationService(RoleRepository roleRepository) {
    this.roleRepository = roleRepository;
  }
  
  @Override
  @Transactional(readOnly = true)
  public boolean hasPermission(UUID userId, String permissionCode) {
    if (userId == null || permissionCode == null || permissionCode.isBlank()) {
      return false;
    }
    return roleRepository.userHasPermission(userId, Permission.normalizeCode(permissionCode));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean roleHasPermission(String roleName, String permissionCode) {
    if (roleName == null
        || roleName.isBlank()
        || permissionCode == null
        || permissionCode.isBlank()) {
      return false;
    }
    return roleRepository.roleHasPermission(
        Role.normalizeName(roleName), Permission.normalizeCode(permissionCode));
  }

  @Override
  @Transactional(readOnly = true)
  public void requirePermission(UUID userId, String permissionCode) {
    if (!hasPermission(userId, permissionCode)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Missing required permission: " + permissionCode);
    }
  }

  @Override
  @Transactional(readOnly = true)
  public Set<String> getUserRoles(UUID userId) {
    return roleRepository.findRolesByUserId(userId).stream()
        .map(Role::name)
        .collect(Collectors.toUnmodifiableSet());
  }

  @Override
  @Transactional(readOnly = true)
  public Set<String> getUserPermissions(UUID userId) {
    return roleRepository.findPermissionCodesByUserId(userId);
  }
}
