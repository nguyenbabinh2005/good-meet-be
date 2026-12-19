package com.practice.goodmeet.modules.identity.api;

import com.practice.goodmeet.modules.identity.application.RbacService;
import com.practice.goodmeet.shared.ApiHeaders;
import com.practice.goodmeet.shared.security.RequirePermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/rbac")
class RbacController {

  record CreateRoleRequest(
      @NotBlank @Size(max = 50) String name, @Size(max = 200) String description) {}

  record CreatePermissionRequest(
      @NotBlank @Size(max = 100) String code, @Size(max = 200) String description) {}

  record AssignPermissionRequest(@NotBlank @Size(max = 100) String permissionCode) {}

  record AssignRoleRequest(@NotBlank @Size(max = 50) String roleName) {}

  private final RbacService rbacService;

  RbacController(RbacService rbacService) {
    this.rbacService = rbacService;
  }

  @GetMapping("/me/permissions")
  RbacService.UserPermissionsView myPermissions(
      @RequestHeader(ApiHeaders.USER_ID) UUID userId) {
    return rbacService.getUserPermissions(userId);
  }

  @RequirePermission("roles.manage")
  @GetMapping("/roles")
  List<RbacService.RoleView> listRoles() {
    return rbacService.listRoles();
  }

  @RequirePermission("roles.manage")
  @PostMapping("/roles")
  @ResponseStatus(HttpStatus.CREATED)
  RbacService.RoleView createRole(
      @RequestHeader(ApiHeaders.USER_ID) UUID actorUserId,
      @Valid @RequestBody CreateRoleRequest request) {
    return rbacService.createRole(actorUserId, request.name(), request.description());
  }

  @RequirePermission("roles.manage")
  @GetMapping("/permissions")
  List<RbacService.PermissionView> listPermissions() {
    return rbacService.listPermissions();
  }

  @RequirePermission("roles.manage")
  @PostMapping("/permissions")
  @ResponseStatus(HttpStatus.CREATED)
  RbacService.PermissionView createPermission(
      @RequestHeader(ApiHeaders.USER_ID) UUID actorUserId,
      @Valid @RequestBody CreatePermissionRequest request) {
    return rbacService.createPermission(actorUserId, request.code(), request.description());
  }

  @RequirePermission("roles.manage")
  @PostMapping("/roles/{roleName}/permissions")
  RbacService.RoleView assignPermission(
      @PathVariable String roleName,
      @RequestHeader(ApiHeaders.USER_ID) UUID actorUserId,
      @Valid @RequestBody AssignPermissionRequest request) {
    return rbacService.assignPermissionToRole(actorUserId, roleName, request.permissionCode());
  }

  @RequirePermission("roles.manage")
  @DeleteMapping("/roles/{roleName}/permissions/{permissionCode}")
  RbacService.RoleView revokePermission(
      @PathVariable String roleName,
      @PathVariable String permissionCode,
      @RequestHeader(ApiHeaders.USER_ID) UUID actorUserId) {
    return rbacService.revokePermissionFromRole(actorUserId, roleName, permissionCode);
  }

  @RequirePermission("users.manage")
  @GetMapping("/users/{userId}/roles")
  RbacService.UserPermissionsView getUserRoles(@PathVariable UUID userId) {
    return rbacService.getUserPermissions(userId);
  }

  @RequirePermission("users.manage")
  @PostMapping("/users/{userId}/roles")
  RbacService.UserPermissionsView assignRole(
      @PathVariable UUID userId,
      @RequestHeader(ApiHeaders.USER_ID) UUID actorUserId,
      @Valid @RequestBody AssignRoleRequest request) {
    return rbacService.assignRoleToUser(actorUserId, userId, request.roleName());
  }

  @RequirePermission("users.manage")
  @DeleteMapping("/users/{userId}/roles/{roleName}")
  RbacService.UserPermissionsView revokeRole(
      @PathVariable UUID userId,
      @PathVariable String roleName,
      @RequestHeader(ApiHeaders.USER_ID) UUID actorUserId) {
    return rbacService.revokeRoleFromUser(actorUserId, userId, roleName);
  }

  @RequirePermission("audit.view")
  @GetMapping("/audit-logs")
  List<RbacService.AuditLogView> auditLogs() {
    return rbacService.listAuditLogs();
  }
}
