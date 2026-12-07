package org.jobsite.identityaccess.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.buildingblocks.domain.Result;

/** Assertions on the {@link Result} of a command or query (Foundations §5.3). */
public final class ResultAssertions {

  private ResultAssertions() {}

  /** Asserts a Success and returns its value. */
  public static <T> T assertSuccess(Result<T> result) {
    assertThat(result.isSuccess())
        .as("expected Success but was %s", IdentityHarness.describe(result))
        .isTrue();
    return result.value();
  }

  /** Asserts a Failure with exactly this error code. */
  public static void assertFailure(Result<?> result, String code) {
    assertThat(result.isFailure())
        .as("expected Failure(%s) but was %s", code, IdentityHarness.describe(result))
        .isTrue();
    assertThat(result.error().code()).isEqualTo(code);
  }
}
