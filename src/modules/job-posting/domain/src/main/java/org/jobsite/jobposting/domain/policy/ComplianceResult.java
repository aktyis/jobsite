package org.jobsite.jobposting.domain.policy;

import java.util.List;

public record ComplianceResult(boolean compliant, List<ComplianceViolation> violations) {
  public ComplianceResult {
    violations = List.copyOf(violations);
  }

  public static ComplianceResult of(List<ComplianceViolation> violations) {
    return new ComplianceResult(violations.isEmpty(), violations);
  }

  public List<String> fields() {
    return violations.stream().map(ComplianceViolation::field).distinct().toList();
  }
}
