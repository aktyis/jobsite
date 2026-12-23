package org.jobsite.jobdiscovery.application.testkit;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;

/** Readable assertions on kernel {@link Result}s. */
public final class ResultAssertions {

  private ResultAssertions() {}

  public static String describe(Result<?> r) {
    return r.isSuccess()
        ? "Success(" + r.value() + ")"
        : "Failure(" + r.error().code() + " " + r.error().kind() + ": " + r.error().message() + ")";
  }

  public static <T> T assertSuccess(Result<T> r) {
    assertThat(r.isSuccess()).as("expected Success but was %s", describe(r)).isTrue();
    return r.value();
  }

  public static void assertFailure(Result<?> r, String code) {
    assertThat(r.isFailure()).as("expected Failure(%s) but was %s", code, describe(r)).isTrue();
    assertThat(r.error().code()).as(describe(r)).isEqualTo(code);
  }

  public static void assertFailure(Result<?> r, String code, ErrorKind kind) {
    assertFailure(r, code);
    assertThat(r.error().kind()).as(describe(r)).isEqualTo(kind);
  }

  public static void assertUnavailable(Result<?> r) {
    assertThat(r.isFailure())
        .as("expected an UNAVAILABLE failure but was %s", describe(r))
        .isTrue();
    assertThat(r.error().kind()).as(describe(r)).isEqualTo(ErrorKind.UNAVAILABLE);
  }
}
