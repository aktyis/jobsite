package org.jobsite.buildingblocks.infrastructure;

import java.net.URI;
import java.util.Objects;
import java.util.function.Function;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.springframework.http.ResponseEntity;

/**
 * Controller helper (Foundations §5.8, §3.6; builder contract §K P1-KRN-A24): a success becomes 200
 * / 201 + {@code Location} / 204; a failure becomes problem+json with the status of its {@code
 * ErrorKind} (§9.1) and its code, through {@code ProblemDetailsAdvice}.
 */
public final class ResultResponses {

  private ResultResponses() {}

  /** 200 with the mapped body, or the failure as problem+json. */
  public static <T> ResponseEntity<?> ok(Result<T> result, Function<T, ?> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    return ResponseEntity.ok(mapper.apply(successValue(result)));
  }

  /** 201 with {@code Location}, or the failure as problem+json. */
  public static <T> ResponseEntity<?> created(Result<T> result, Function<T, URI> location) {
    Objects.requireNonNull(location, "location");
    return ResponseEntity.created(location.apply(successValue(result))).build();
  }

  /** 201 with {@code Location} and the mapped body, or the failure as problem+json. */
  public static <T> ResponseEntity<?> created(
      Result<T> result, Function<T, URI> location, Function<T, ?> mapper) {
    Objects.requireNonNull(location, "location");
    Objects.requireNonNull(mapper, "mapper");
    T value = successValue(result);
    return ResponseEntity.created(location.apply(value)).body(mapper.apply(value));
  }

  /** 204, or the failure as problem+json. */
  public static ResponseEntity<Void> noContent(Result<Void> result) {
    successValue(result);
    return ResponseEntity.noContent().build();
  }

  private static <T> T successValue(Result<T> result) {
    Objects.requireNonNull(result, "result");
    if (result.isFailure()) {
      throw new ResultFailureException(result.error());
    }
    return result.value();
  }
}
