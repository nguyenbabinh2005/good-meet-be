package com.practice.goodmeet.modules.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class UserTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  @Test
  void registerNormalizesEmail() {
    User user = User.register("  An.Nguyen@Example.COM  ", "secret1", "An", NOW);

    assertThat(user.email()).isEqualTo("an.nguyen@example.com");
  }

  @Test
  void registerStripsDisplayName() {
    User user = User.register("a@x.com", "secret1", "  Nguyễn An  ", NOW);

    assertThat(user.displayName()).isEqualTo("Nguyễn An");
  }

  @Test
  void registerKeepsPasswordAndCreatedAt() {
    User user = User.register("a@x.com", " secret1 ", "An", NOW);

    assertThat(user.password()).isEqualTo(" secret1 ");
    assertThat(user.createdAt()).isEqualTo(NOW);
  }

  @Test
  void registerGeneratesDistinctIds() {
    User first = User.register("a@x.com", "secret1", "An", NOW);
    User second = User.register("a@x.com", "secret1", "An", NOW);

    assertThat(first.id()).isNotNull();
    assertThat(first.id()).isNotEqualTo(second.id());
  }

  @Test
  void normalizeEmailStripsAndLowercases() {
    assertThat(User.normalizeEmail("\tTITLE@Mail.COM \n")).isEqualTo("title@mail.com");
  }
}
