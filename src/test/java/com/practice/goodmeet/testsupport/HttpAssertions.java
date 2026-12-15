package com.practice.goodmeet.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class HttpAssertions {

  private HttpAssertions() {}

  public static void assertStatus(ThrowingCallable callable, HttpStatus expected) {
    assertThatThrownBy(callable)
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> assertThat(exception.getStatusCode()).isEqualTo(expected));
  }
}
