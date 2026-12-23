package org.jobsite.backoffice.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UpstreamTest {

  @Test
  @DisplayName("an owner failure passes unchanged, an exception is an outage")
  void call() {
    Result<Void> failure = Result.failure(Error.invalidState("OWNER_CODE", "no"));

    assertThat(Upstream.call("o", () -> failure).error().code()).isEqualTo("OWNER_CODE");
    assertThat(Upstream.call("o", () -> Result.success()).isFailure()).isFalse();
    assertThat(
            Upstream.<Void>call(
                    "o",
                    () -> {
                      throw new IllegalStateException("down");
                    })
                .error()
                .code())
        .isEqualTo(BackOfficeErrors.UPSTREAM_UNAVAILABLE);
  }

  @Test
  @DisplayName("a read returns the value, an exception is an outage")
  void read() {
    assertThat(Upstream.read("o", () -> 5).value()).isEqualTo(5);
    assertThat(
            Upstream.read(
                    "o",
                    () -> {
                      throw new IllegalStateException("down");
                    })
                .error()
                .code())
        .isEqualTo(BackOfficeErrors.UPSTREAM_UNAVAILABLE);
  }
}
