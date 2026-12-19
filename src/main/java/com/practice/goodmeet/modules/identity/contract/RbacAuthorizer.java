package com.practice.goodmeet.modules.identity.contract;

import java.util.Set;
import java.util.UUID;

public interface RbacAuthorizer {

  boolean hasPermission(UUID userId, String permissionCode);

  boolean roleHasPermission(String roleName, String permissionCode);

  void requirePermission(UUID userId, String permissionCode);

  Set<String> getUserRoles(UUID userId);

  Set<String> getUserPermissions(UUID userId);
}
