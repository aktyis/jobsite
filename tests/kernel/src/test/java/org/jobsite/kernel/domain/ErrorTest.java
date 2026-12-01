package org.jobsite.kernel.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.function.BiFunction;
import java.util.stream.Stream;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Foundations §5.3: Error (K-20, K-25). */
@Tag("KERNEL")
class ErrorTest {

  @ParameterizedTest(name = "rejects code \"{0}\"")
  @ValueSource(
      strings = {"bad", "job_posting_x", "JOBPOSTING", "", " ", "_JOB_POSTING", "JOB_", "JOB__X"})
  @DisplayName("T-KRN-18 K-20 Error rejects malformed codes with IllegalArgumentException")
  void rejectsMalformedCodes(String code) {
    assertThatThrownBy(() -> new Error(code, "message", ErrorKind.VALIDATION))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-KRN-19 K-20 Error rejects a null code with IllegalArgumentException")
  void rejectsNullCode() {
    assertThatThrownBy(() -> new Error(null, "message", ErrorKind.VALIDATION))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest(name = "accepts code \"{0}\"")
  @ValueSource(
      strings = {
        "JOB_POSTING_INVALID_TRANSITION",
        "COMMON_INVALID_ID",
        "A1_B2",
        "CV_JOB_ANALYSIS_RESUME_NOT_FOUND"
      })
  @DisplayName("T-KRN-20 K-20 Error accepts well-formed codes and keeps its three fields")
  void acceptsWellFormedCodes(String code) {
    Error error = new Error(code, "Something went wrong.", ErrorKind.CONFLICT);

    assertThat(error.code()).isEqualTo(code);
    assertThat(error.message()).isEqualTo("Something went wrong.");
    assertThat(error.kind()).isEqualTo(ErrorKind.CONFLICT);
  }

  @ParameterizedTest(name = "rejects message \"{0}\"")
  @ValueSource(strings = {"", " ", "\t\n"})
  @DisplayName("T-KRN-21 K-20 Error rejects blank messages with IllegalArgumentException")
  void rejectsBlankMessages(String message) {
    assertThatThrownBy(() -> new Error("COMMON_NOT_FOUND", message, ErrorKind.NOT_FOUND))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-KRN-22 K-20 Error rejects a null message with IllegalArgumentException")
  void rejectsNullMessage() {
    assertThatThrownBy(() -> new Error("COMMON_NOT_FOUND", null, ErrorKind.NOT_FOUND))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-KRN-23 K-20 Error rejects a null kind with IllegalArgumentException")
  void rejectsNullKind() {
    assertThatThrownBy(() -> new Error("COMMON_NOT_FOUND", "message", null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  static Stream<Arguments> factories() {
    return Stream.of(
        Arguments.of(
            "validation",
            (BiFunction<String, String, Error>) Error::validation,
            ErrorKind.VALIDATION),
        Arguments.of(
            "notFound", (BiFunction<String, String, Error>) Error::notFound, ErrorKind.NOT_FOUND),
        Arguments.of(
            "forbidden", (BiFunction<String, String, Error>) Error::forbidden, ErrorKind.FORBIDDEN),
        Arguments.of(
            "unauthenticated",
            (BiFunction<String, String, Error>) Error::unauthenticated,
            ErrorKind.UNAUTHENTICATED),
        Arguments.of(
            "conflict", (BiFunction<String, String, Error>) Error::conflict, ErrorKind.CONFLICT),
        Arguments.of(
            "invalidState",
            (BiFunction<String, String, Error>) Error::invalidState,
            ErrorKind.INVALID_STATE),
        Arguments.of(
            "rateLimited",
            (BiFunction<String, String, Error>) Error::rateLimited,
            ErrorKind.RATE_LIMITED),
        Arguments.of(
            "unavailable",
            (BiFunction<String, String, Error>) Error::unavailable,
            ErrorKind.UNAVAILABLE));
  }

  @ParameterizedTest(name = "Error.{0} -> {2}")
  @MethodSource("factories")
  @DisplayName(
      "T-KRN-24 K-20 each Error factory sets the matching ErrorKind and keeps code and message")
  void factoriesSetKind(String name, BiFunction<String, String, Error> factory, ErrorKind kind) {
    Error error = factory.apply("JOB_POSTING_SOMETHING", "Human readable.");

    assertThat(error).isEqualTo(new Error("JOB_POSTING_SOMETHING", "Human readable.", kind));
  }

  @Test
  @DisplayName("T-KRN-25 K-20 Error factories apply the same validation as the constructor")
  void factoriesValidate() {
    assertThatThrownBy(() -> Error.validation("bad", "message"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Error.conflict("JOB_POSTING_X", " "))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-KRN-26 K-20 ErrorKind is exactly the eight kinds of Foundations §5.3")
  void errorKinds() {
    assertThat(ErrorKind.values())
        .containsExactlyInAnyOrder(
            ErrorKind.VALIDATION,
            ErrorKind.NOT_FOUND,
            ErrorKind.FORBIDDEN,
            ErrorKind.UNAUTHENTICATED,
            ErrorKind.CONFLICT,
            ErrorKind.INVALID_STATE,
            ErrorKind.RATE_LIMITED,
            ErrorKind.UNAVAILABLE);
  }

  @Test
  @DisplayName("T-KRN-27 K-25 Error is value-equal (record semantics)")
  void errorValueEquality() {
    Error a = new Error("COMMON_NOT_FOUND", "Not found.", ErrorKind.NOT_FOUND);
    Error b = new Error("COMMON_NOT_FOUND", "Not found.", ErrorKind.NOT_FOUND);

    assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
    assertThat(a).isNotEqualTo(new Error("COMMON_NOT_FOUND", "Not found.", ErrorKind.VALIDATION));
    assertThat(a).isNotEqualTo(new Error("COMMON_NOT_FOUND", "Other text.", ErrorKind.NOT_FOUND));
  }
}
