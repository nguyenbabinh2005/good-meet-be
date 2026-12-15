package com.practice.goodmeet.modules.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.identity.domain.User;
import com.practice.goodmeet.modules.identity.domain.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserDirectoryServiceTest {

  private final UserRepository userRepository = mock(UserRepository.class);
  private final UserDirectoryService service = new UserDirectoryService(userRepository);

  @Test
  void findEmailReturnsEmailOfUser() {
    User user = User.register("an@example.com", "secret1", "An", Instant.EPOCH);
    when(userRepository.findById(user.id())).thenReturn(Optional.of(user));

    assertThat(service.findEmail(user.id())).contains("an@example.com");
  }

  @Test
  void findEmailIsEmptyForUnknownUser() {
    assertThat(service.findEmail(UUID.randomUUID())).isEmpty();
  }
}
