package org.jobsite.jobseekerprofile.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;

/** Assertions on the {@link Result} of a BC-04 call (Foundations §5.3). */
public final class ResultAssertions {

  private ResultAssertions() {}

  /** "Success(value)" or "Failure(CODE kind: message)" for assertion messages. */
  public static String describe(Result<?> result) {
    return result.isSuccess()
        ? "Success(" + result.value() + ")"
        : "Failure("
            + result.error().code()
            + " "
            + result.error().kind()
            + ": "
            + result.error().message()
            + ")";
  }

  /** Asserts a Success and returns its value. */
  public static <T> T assertSuccess(Result<T> result) {
    assertThat(result.isSuccess()).as("expected Success but was %s", describe(result)).isTrue();
    return result.value();
  }

  /** Asserts a Failure with exactly this code and returns the error. */
  public static Error assertFailure(Result<?> result, String code) {
    assertThat(result.isFailure())
        .as("expected Failure(%s) but was %s", code, describe(result))
        .isTrue();
    assertThat(result.error().code()).as(describe(result)).isEqualTo(code);
    return result.error();
  }

  /** Asserts a Failure with exactly this code and kind (Q-BC04-PL-01) and returns the error. */
  public static Error assertFailure(Result<?> result, String code, ErrorKind kind) {
    Error error = assertFailure(result, code);
    assertThat(error.kind()).as("kind of %s", code).isEqualTo(kind);
    return error;
  }
}
