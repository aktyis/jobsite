package org.jobsite.kernel.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Foundations §5.3: Result (K-21 … K-25). */
@Tag("KERNEL")
class ResultTest {

  private static final Error E1 = Error.validation("JOB_POSTING_FIRST", "First problem.");
  private static final Error E2 = Error.conflict("JOB_POSTING_SECOND", "Second problem.");
  private static final Error E3 = Error.notFound("JOB_POSTING_THIRD", "Third problem.");

  @Test
  @DisplayName("T-KRN-28 K-21 success(v).value() returns v and the result is a success")
  void successHoldsValue() {
    Object value = new Object();
    Result<Object> result = Result.success(value);

    assertThat(result.value()).isSameAs(value);
    assertThat(result.isSuccess()).isTrue();
    assertThat(result.isFailure()).isFalse();
    assertThat(result).isInstanceOf(Result.Success.class);
  }

  @Test
  @DisplayName("T-KRN-29 K-21 success() is a Result<Void> success with a null value")
  void voidSuccess() {
    Result<Void> result = Result.success();

    assertThat(result.isSuccess()).isTrue();
    assertThat(result.value()).isNull();
  }

  @Test
  @DisplayName("T-KRN-30 K-21 failure(e).error() returns e and the result is a failure")
  void failureHoldsError() {
    Result<String> result = Result.failure(E1);

    assertThat(result.error()).isSameAs(E1);
    assertThat(result.isFailure()).isTrue();
    assertThat(result.isSuccess()).isFalse();
    assertThat(result).isInstanceOf(Result.Failure.class);
  }

  @Test
  @DisplayName("T-KRN-31 K-21 value() on a failure throws IllegalStateException")
  void valueOnFailureThrows() {
    Result<String> result = Result.failure(E1);

    assertThatThrownBy(result::value).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("T-KRN-32 K-21 error() on a success throws IllegalStateException")
  void errorOnSuccessThrows() {
    assertThatThrownBy(() -> Result.success("v").error()).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> Result.success().error()).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("T-KRN-33 K-21 failure(null) throws NullPointerException")
  void failureNullThrows() {
    assertThatThrownBy(() -> Result.failure(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("T-KRN-34 K-22 map applies the function on success")
  void mapOnSuccess() {
    assertThat(Result.success(20).map(v -> v + 1)).isEqualTo(Result.success(21));
  }

  @Test
  @DisplayName(
      "T-KRN-35 K-22 map on a failure passes the failure through and does not invoke the function")
  void mapOnFailure() {
    AtomicInteger calls = new AtomicInteger();
    Result<Integer> failure = Result.failure(E1);

    Result<Integer> mapped =
        failure.map(v -> {
          calls.incrementAndGet();
          return v + 1;
        });

    assertThat(calls).hasValue(0);
    assertThat(mapped.isFailure()).isTrue();
    assertThat(mapped.error()).isSameAs(E1);
  }

  @Test
  @DisplayName("T-KRN-36 K-22 flatMap applies the function on success (success or failure result)")
  void flatMapOnSuccess() {
    assertThat(Result.success(2).flatMap(v -> Result.success("n=" + v)))
        .isEqualTo(Result.success("n=2"));

    Result<String> toFailure = Result.success(2).flatMap(v -> Result.failure(E2));
    assertThat(toFailure.isFailure()).isTrue();
    assertThat(toFailure.error()).isSameAs(E2);
  }

  @Test
  @DisplayName(
      "T-KRN-37 K-22 flatMap on a failure passes the failure through and does not invoke the function")
  void flatMapOnFailure() {
    AtomicInteger calls = new AtomicInteger();
    Result<Integer> failure = Result.failure(E1);

    Result<String> mapped =
        failure.flatMap(v -> {
          calls.incrementAndGet();
          return Result.success("never");
        });

    assertThat(calls).hasValue(0);
    assertThat(mapped.isFailure()).isTrue();
    assertThat(mapped.error()).isSameAs(E1);
  }

  @Test
  @DisplayName("T-KRN-38 K-22 ensure keeps a success whose condition holds")
  void ensureHolds() {
    assertThat(Result.success(5).ensure(v -> v > 0, E2)).isEqualTo(Result.success(5));
  }

  @Test
  @DisplayName("T-KRN-39 K-22 ensure turns a success whose condition fails into failure(ifFalse)")
  void ensureFails() {
    Result<Integer> ensured = Result.success(-1).ensure(v -> v > 0, E2);

    assertThat(ensured.isFailure()).isTrue();
    assertThat(ensured.error()).isSameAs(E2);
  }

  @Test
  @DisplayName(
      "T-KRN-40 K-22 ensure on a failure passes it through and does not evaluate the condition")
  void ensureOnFailure() {
    AtomicInteger calls = new AtomicInteger();
    Result<Integer> failure = Result.failure(E1);

    Result<Integer> ensured =
        failure.ensure(
            v -> {
              calls.incrementAndGet();
              return false;
            },
            E2);

    assertThat(calls).hasValue(0);
    assertThat(ensured.error()).isSameAs(E1);
  }

  @Test
  @DisplayName("T-KRN-41 K-23 fold invokes only the success branch on success")
  void foldSuccess() {
    AtomicInteger failureCalls = new AtomicInteger();

    String folded =
        Result.success(3)
            .fold(
                v -> "value " + v,
                e -> {
                  failureCalls.incrementAndGet();
                  return "error";
                });

    assertThat(folded).isEqualTo("value 3");
    assertThat(failureCalls).hasValue(0);
  }

  @Test
  @DisplayName("T-KRN-42 K-23 fold invokes only the failure branch on failure, with the error")
  void foldFailure() {
    AtomicInteger successCalls = new AtomicInteger();
    Result<Integer> failure = Result.failure(E1);

    String folded =
        failure.fold(
            v -> {
              successCalls.incrementAndGet();
              return "value";
            },
            Error::code);

    assertThat(folded).isEqualTo("JOB_POSTING_FIRST");
    assertThat(successCalls).hasValue(0);
  }

  @Test
  @DisplayName("T-KRN-43 K-23 onSuccess/onFailure invoke exactly the matching action on success")
  void sideEffectsOnSuccess() {
    List<String> seen = new ArrayList<>();

    Result.success("v")
        .onSuccess(v -> seen.add("success:" + v))
        .onFailure(e -> seen.add("failure"));

    assertThat(seen).containsExactly("success:v");
  }

  @Test
  @DisplayName("T-KRN-44 K-23 onSuccess/onFailure invoke exactly the matching action on failure")
  void sideEffectsOnFailure() {
    List<String> seen = new ArrayList<>();
    Result<String> failure = Result.failure(E1);

    failure.onSuccess(v -> seen.add("success")).onFailure(e -> seen.add("failure:" + e.code()));

    assertThat(seen).containsExactly("failure:JOB_POSTING_FIRST");
  }

  @Test
  @DisplayName("T-KRN-45 K-24 firstFailure returns the first failure in argument order")
  void firstFailureInOrder() {
    Result<Void> first =
        Result.firstFailure(
            Result.success(1), Result.failure(E2), Result.success("x"), Result.failure(E3));

    assertThat(first.isFailure()).isTrue();
    assertThat(first.error()).isSameAs(E2);
  }

  @Test
  @DisplayName(
      "T-KRN-46 K-24 firstFailure returns success() when no argument failed (also for no arguments)")
  void firstFailureNone() {
    assertThat(Result.firstFailure(Result.success(1), Result.success()))
        .isEqualTo(Result.success());
    assertThat(Result.firstFailure()).isEqualTo(Result.success());
  }

  @Test
  @DisplayName("T-KRN-47 K-25 Result is value-equal (records)")
  void resultValueEquality() {
    assertThat(Result.success("a"))
        .isEqualTo(Result.success("a"))
        .hasSameHashCodeAs(Result.success("a"));
    assertThat(Result.success("a")).isNotEqualTo(Result.success("b"));
    Result<String> f1 = Result.failure(new Error("JOB_POSTING_FIRST", "First problem.", E1.kind()));
    Result<String> f2 = Result.failure(E1);
    assertThat(f1).isEqualTo(f2).hasSameHashCodeAs(f2);
    assertThat(f1).isNotEqualTo(Result.failure(E2));
    assertThat(new Result.Success<>("a")).isEqualTo(Result.success("a"));
    assertThat(new Result.Failure<String>(E1)).isEqualTo(Result.failure(E1));
  }
}
