package com.practice.goodmeet.modules.identity.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.identity.domain.Permission;
import com.practice.goodmeet.modules.identity.domain.PermissionRepository;
import com.practice.goodmeet.modules.identity.domain.RbacAuditLog;
import com.practice.goodmeet.modules.identity.domain.RbacAuditLogRepository;
import com.practice.goodmeet.modules.identity.domain.Role;
import com.practice.goodmeet.modules.identity.domain.RoleRepository;
import com.practice.goodmeet.modules.identity.domain.User;
import com.practice.goodmeet.modules.identity.domain.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

class RbacServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  private final RoleRepository roleRepository = mock(RoleRepository.class);
  private final PermissionRepository permissionRepository = mock(PermissionRepository.class);
  private final UserRepository userRepository = mock(UserRepository.class);
  private final RbacAuditLogRepository auditLogRepository = mock(RbacAuditLogRepository.class);
  private final RbacService service =
      new RbacService(
          roleRepository,
          permissionRepository,
          userRepository,
          auditLogRepository,
          Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void createRoleNormalizesNameAndRecordsAuditLog() {
    UUID actorId = UUID.randomUUID();
    when(roleRepository.findByName("MODERATOR")).thenReturn(Optional.empty());
    when(roleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    RbacService.RoleView created = service.createRole(actorId, " moderator ", "Mod");

    assertThat(created.name()).isEqualTo("MODERATOR");
    ArgumentCaptor<RbacAuditLog> logCaptor = ArgumentCaptor.forClass(RbacAuditLog.class);
    verify(auditLogRepository).save(logCaptor.capture());
    assertThat(logCaptor.getValue().action()).isEqualTo("ROLE_CREATED");
    assertThat(logCaptor.getValue().actorUserId()).isEqualTo(actorId);
  }

  @Test
  void assignAndRevokeRoleToUserUpdatesRolesAndWritesAuditLog() {
    UUID actorId = UUID.randomUUID();
    User target = User.register("user@example.com", "secret", "User", NOW);
    Role adminRole = Role.create("ADMIN", "Admin", NOW);

    when(userRepository.findById(target.id())).thenReturn(Optional.of(target));
    when(roleRepository.findByName("ADMIN")).thenReturn(Optional.of(adminRole));
    when(roleRepository.findRolesByUserId(target.id())).thenReturn(List.of(adminRole));
    when(roleRepository.findPermissionCodesByUserId(target.id()))
        .thenReturn(Set.of("users.manage"));

    RbacService.UserPermissionsView assigned =
        service.assignRoleToUser(actorId, target.id(), "admin");
    assertThat(assigned.roles()).containsExactly("ADMIN");
    verify(roleRepository).assignRoleToUser(target.id(), adminRole.id(), actorId, NOW);

    service.revokeRoleFromUser(actorId, target.id(), "ADMIN");
    verify(roleRepository).revokeRoleFromUser(target.id(), adminRole.id());
  }

  @Test
  void assignPermissionToRoleRejectsUnknownPermission() {
    UUID actorId = UUID.randomUUID();
    Role member = Role.create("MEMBER", "Member", NOW);
    when(roleRepository.findByName("MEMBER")).thenReturn(Optional.of(member));
    when(permissionRepository.findByCode("unknown.perm")).thenReturn(Optional.empty());

    assertStatus(
        () -> service.assignPermissionToRole(actorId, "MEMBER", "unknown.perm"),
        HttpStatus.NOT_FOUND);
  }

  @Test
  void assignPermissionToRoleSucceeds() {
    UUID actorId = UUID.randomUUID();
    Role member = Role.create("MEMBER", "Member", NOW);
    Permission perm = Permission.create("meetings.create", "Create meeting");
    when(roleRepository.findByName("MEMBER")).thenReturn(Optional.of(member));
    when(permissionRepository.findByCode("meetings.create")).thenReturn(Optional.of(perm));

    service.assignPermissionToRole(actorId, "MEMBER", "meetings.create");

    verify(roleRepository).assignPermissionToRole(member.id(), perm.id());
  }
}
