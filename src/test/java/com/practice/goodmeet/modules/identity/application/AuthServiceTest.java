package com.practice.goodmeet.modules.identity.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.identity.domain.Role;
import com.practice.goodmeet.modules.identity.domain.RoleRepository;
import com.practice.goodmeet.modules.identity.domain.User;
import com.practice.goodmeet.modules.identity.domain.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

class AuthServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  private final UserRepository userRepository = mock(UserRepository.class);
  private final RoleRepository roleRepository = mock(RoleRepository.class);
  private final AuthService service =
      new AuthService(userRepository, roleRepository, Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void registerSavesUserWithNormalizedEmailAndStrippedName() {
    Role memberRole = Role.create(Role.MEMBER, "Default member", NOW);
    when(roleRepository.findByName(Role.MEMBER)).thenReturn(Optional.of(memberRole));
    when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    service.register("  An@Example.COM ", "secret1", "  An ");

    ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
    verify(userRepository).save(saved.capture());
    assertThat(saved.getValue().email()).isEqualTo("an@example.com");
    assertThat(saved.getValue().displayName()).isEqualTo("An");
    assertThat(saved.getValue().password()).isEqualTo("secret1");
    assertThat(saved.getValue().createdAt()).isEqualTo(NOW);
    verify(roleRepository).assignRoleToUser(saved.getValue().id(), memberRole.id(), null, NOW);
  }

  @Test
  void registerChecksDuplicateUsingNormalizedEmail() {
    when(userRepository.existsByEmail("an@example.com")).thenReturn(true);

    assertStatus(
        () -> service.register(" AN@example.com ", "secret1", "An"), HttpStatus.CONFLICT);

    verify(userRepository, never()).save(any());
  }

  @Test
  void loginReturnsUserIdWhenPasswordMatches() {
    User user = User.register("an@example.com", "secret1", "An", NOW);
    when(userRepository.findByEmail("an@example.com")).thenReturn(Optional.of(user));

    assertThat(service.login("  AN@Example.com ", "secret1")).isEqualTo(user.id());
  }

  @Test
  void loginRejectsWrongPassword() {
    User user = User.register("an@example.com", "secret1", "An", NOW);
    when(userRepository.findByEmail("an@example.com")).thenReturn(Optional.of(user));

    assertStatus(() -> service.login("an@example.com", "wrong"), HttpStatus.UNAUTHORIZED);
  }

  @Test
  void loginRejectsUnknownEmail() {
    assertStatus(() -> service.login("nobody@example.com", "secret1"), HttpStatus.UNAUTHORIZED);
  }
}
