package org.jobsite.jobposting.contracts.api;

import java.util.List;

/**
 * Outcome of {@link JobPostingSchemaCompliance#check} (package §9.3).
 *
 * @param compliant {@code true} when there are no violations
 * @param violations the violated rules
 */
public record ComplianceResultView(boolean compliant, List<ComplianceViolationView> violations) {}
