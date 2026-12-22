package org.jobsite.partnerintegration.domain.model;

import java.util.List;

/** BC-07 compliance verdict as BC-08 sees it. */
public record ComplianceOutcome(boolean compliant, List<ComplianceIssue> issues) {
  public ComplianceOutcome {
    issues = issues == null ? List.of() : List.copyOf(issues);
  }
}
