package com.practice.goodmeet.modules.summary.application;

public class MinutesGenerationException extends RuntimeException {

  public MinutesGenerationException(String message) {
    super(message);
  }

  public MinutesGenerationException(String message, Throwable cause) {
    super(message, cause);
  }
}
