package org.jobsite.archfixture.kernel.domain;

public sealed interface Result<T> permits Result.Success, Result.Failure {
  record Success<T>(T value) implements Result<T> {}

  record Failure<T>(Error error) implements Result<T> {}

  static <T> Result<T> success(T value) {
    return new Success<>(value);
  }
}
