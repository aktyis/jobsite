package org.jobsite.kernel.integration.support;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-only controller for Foundations §9 (K-70 … K-73). Failures go through the kernel's {@code
 * ResultResponses} helper (§5.8), exceptions and Bean Validation through {@code
 * ProblemDetailsAdvice}.
 */
@RestController
@RequestMapping("/api/v1/kernel-problems")
public class KernelProblemController {

  /** Code returned for kind {@code kind}: {@code KERNEL_FIXTURE_<KIND>}. */
  public static String codeOf(ErrorKind kind) {
    return "KERNEL_FIXTURE_" + kind.name();
  }

  public static final String LOCALIZED_CODE = "KERNEL_FIXTURE_LOCALIZED";
  public static final String FALLBACK_MESSAGE = "Fixture fallback message.";
  public static final String SECRET = "secret-internal-detail-7f3a";

  /** Request DTO for K-72. */
  public record SampleRequest(@NotBlank String label, @Min(1) int count) {}

  @GetMapping("/kinds/{kind}")
  @PublicEndpoint
  public ResponseEntity<?> failWith(@PathVariable("kind") String kind) {
    ErrorKind errorKind = ErrorKind.valueOf(kind);
    Result<String> result =
        Result.failure(
            new Error(codeOf(errorKind), "Fixture failure of kind " + kind + ".", errorKind));
    return ResultResponses.ok(result, v -> v);
  }

  @GetMapping("/localized")
  @PublicEndpoint
  public ResponseEntity<?> localized() {
    Result<String> result = Result.failure(Error.conflict(LOCALIZED_CODE, FALLBACK_MESSAGE));
    return ResultResponses.ok(result, v -> v);
  }

  @GetMapping("/bug")
  @PublicEndpoint
  public ResponseEntity<String> bug() {
    throw new IllegalStateException(SECRET);
  }

  @PostMapping("/validated")
  @PublicEndpoint
  public ResponseEntity<String> validated(@Valid @RequestBody SampleRequest request) {
    return ResponseEntity.ok(request.label());
  }
}
