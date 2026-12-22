package org.jobsite.partnerintegration.acceptance.support;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.partnerintegration.domain.model.ComplianceIssue;
import org.jobsite.partnerintegration.domain.model.ComplianceOutcome;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.model.StandardFieldSpec;
import org.jobsite.partnerintegration.domain.model.StandardSchema;
import org.jobsite.partnerintegration.domain.port.JobSchemaCompliancePort;

/**
 * Fake of the BC-08 port {@link JobSchemaCompliancePort} (slice plan S0 {@code
 * FakeJobSchemaCompliancePort}; BC-07 is not built). No BC-07 type is used.
 *
 * <p>{@link #standardSchema()}: one spec per {@link StandardField} (21), with the G-XQ-38 partner
 * required set as BC-07 flags it ({@link #PARTNER_REQUIRED}: {@code HIRING_ORGANIZATION_NAME} is
 * flagged although INV-BC08-03 exempts it; the location group is flagged on {@code
 * JOB_LOCATION_GOVERNORATE}, Q-BC08-P03). Descriptions and rules are generated per field so a test
 * can compare them exactly.
 *
 * <p>{@link #check}: compliant by default; programmable per {@code identifier}: non-compliant with
 * given issues ({@link #rejectIdentifier}) or throwing ({@link #failIdentifier}, a BC-07 fault).
 */
public final class FakeJobSchemaCompliancePort implements JobSchemaCompliancePort {

  /** G-XQ-38 partner set as flagged by BC-07 {@code requiredForPartner}. */
  public static final Set<StandardField> PARTNER_REQUIRED =
      EnumSet.of(
          StandardField.TITLE,
          StandardField.DESCRIPTION,
          StandardField.DATE_POSTED,
          StandardField.VALID_THROUGH,
          StandardField.EMPLOYMENT_TYPE,
          StandardField.HIRING_ORGANIZATION_NAME,
          StandardField.JOB_LOCATION_GOVERNORATE,
          StandardField.URL,
          StandardField.IDENTIFIER);

  private final Map<String, List<ComplianceIssue>> rejected = new LinkedHashMap<>();
  private final Set<String> failing = new HashSet<>();

  public static String descriptionEn(StandardField f) {
    return "Description of " + f.name();
  }

  public static String descriptionAr(StandardField f) {
    return "وصف الحقل " + f.name();
  }

  public static String schemaOrgProperty(StandardField f) {
    return "schema:" + f.name();
  }

  public static String validationRule(StandardField f) {
    return "rule:" + f.name();
  }

  @Override
  public synchronized ComplianceOutcome check(CanonicalJobPosting job) {
    String id = job.identifier();
    if (id != null && failing.contains(id)) {
      throw new IllegalStateException("simulated: compliance service fault");
    }
    List<ComplianceIssue> issues = id == null ? null : rejected.get(id);
    return issues == null
        ? new ComplianceOutcome(true, List.of())
        : new ComplianceOutcome(false, issues);
  }

  @Override
  public StandardSchema standardSchema() {
    return new StandardSchema(
        Arrays.stream(StandardField.values())
            .map(f ->
                new StandardFieldSpec(
                    f,
                    schemaOrgProperty(f),
                    descriptionEn(f),
                    descriptionAr(f),
                    PARTNER_REQUIRED.contains(f),
                    validationRule(f)))
            .toList());
  }

  /** Rows whose canonical {@code identifier} equals {@code identifier} are non-compliant. */
  public synchronized void rejectIdentifier(String identifier, ComplianceIssue... issues) {
    rejected.put(identifier, List.of(issues));
  }

  /** Checking the row with this {@code identifier} throws (Q-BC08-P10: BC-07 call that throws). */
  public synchronized void failIdentifier(String identifier) {
    failing.add(identifier);
  }
}
