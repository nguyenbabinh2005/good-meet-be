package com.practice.goodmeet.modules.identity.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.identity.domain.RoleRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class RbacAuthorizationServiceTest {

  private final RoleRepository roleRepository = mock(RoleRepository.class);
  private final RbacAuthorizationService service = new RbacAuthorizationService(roleRepository);

  @Test
  void hasPermissionNormalizesCodeAndQueriesRepository() {
    UUID userId = UUID.randomUUID();
    when(roleRepository.userHasPermission(userId, "meetings.create")).thenReturn(true);

    assertThat(service.hasPermission(userId, "  Meetings.Create ")).isTrue();
    assertThat(service.hasPermission(userId, "users.manage")).isFalse();
    assertThat(service.hasPermission(null, "meetings.create")).isFalse();
  }

  @Test
  void requirePermissionThrowsForbiddenWhenMissing() {
    UUID userId = UUID.randomUUID();
    when(roleRepository.userHasPermission(userId, "roles.manage")).thenReturn(false);

    assertStatus(() -> service.requirePermission(userId, "roles.manage"), HttpStatus.FORBIDDEN);
  }

  @Test
  void requirePermissionPassesWhenGranted() {
    UUID userId = UUID.randomUUID();
    when(roleRepository.userHasPermission(userId, "meetings.create")).thenReturn(true);

    assertThatCode(() -> service.requirePermission(userId, "meetings.create"))
        .doesNotThrowAnyException();
  }
}
