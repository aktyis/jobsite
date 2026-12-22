package org.jobsite.partnerintegration.infrastructure.adapter;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.contracts.api.ComplianceResultView;
import org.jobsite.jobposting.contracts.api.JobPostingSchemaCompliance;
import org.jobsite.jobposting.contracts.api.StandardFieldView;
import org.jobsite.partnerintegration.domain.model.ComplianceIssue;
import org.jobsite.partnerintegration.domain.model.ComplianceOutcome;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.model.StandardFieldSpec;
import org.jobsite.partnerintegration.domain.model.StandardSchema;
import org.jobsite.partnerintegration.domain.port.JobSchemaCompliancePort;

/**
 * {@link JobSchemaCompliancePort} over the BC-07 {@code JobPostingSchemaCompliance} (XR-46). The
 * only class of BC-08 that sees a BC-07 type. A BC-07 property maps to the {@link StandardField} of
 * the same name; {@code jobLocation} becomes {@code JOB_LOCATION_GOVERNORATE} plus a derived,
 * optional {@code JOB_LOCATION_LOCALITY} (Q-BC08-P03). A property with no {@link StandardField}
 * fails fast.
 */
public final class JobSchemaComplianceAdapter implements JobSchemaCompliancePort {

  private static final String JOB_LOCATION = "jobLocation";

  private final JobPostingSchemaCompliance bc07;

  public JobSchemaComplianceAdapter(JobPostingSchemaCompliance bc07) {
    this.bc07 = Objects.requireNonNull(bc07, "bc07");
    standardSchema();
  }

  @Override
  public ComplianceOutcome check(CanonicalJobPosting job) {
    ComplianceResultView result = bc07.check(job);
    return new ComplianceOutcome(
        result.compliant(),
        result.violations().stream()
            .map(v -> new ComplianceIssue(v.field(), v.rule(), v.message()))
            .toList());
  }

  @Override
  public StandardSchema standardSchema() {
    List<StandardFieldSpec> specs = new ArrayList<>();
    Set<StandardField> seen = EnumSet.noneOf(StandardField.class);
    for (StandardFieldView v : bc07.standardSchema().fields()) {
      if (JOB_LOCATION.equals(v.property())) {
        specs.add(
            new StandardFieldSpec(
                StandardField.JOB_LOCATION_GOVERNORATE,
                "jobLocation.address.addressRegion",
                v.descriptionEn(),
                v.descriptionAr(),
                v.requiredForPartner(),
                v.validationRule()));
        specs.add(
            new StandardFieldSpec(
                StandardField.JOB_LOCATION_LOCALITY,
                "jobLocation.address.addressLocality",
                "The locality (city or town) of the job location.",
                "المنطقة (المدينة أو البلدة) التي تقع فيها الوظيفة.",
                false,
                null));
        seen.add(StandardField.JOB_LOCATION_GOVERNORATE);
        seen.add(StandardField.JOB_LOCATION_LOCALITY);
        continue;
      }
      StandardField field = fieldOf(v.property());
      if (!seen.add(field)) {
        throw new IllegalStateException("BC-07 lists the property twice: " + v.property());
      }
      specs.add(
          new StandardFieldSpec(
              field,
              v.schemaOrgProperty(),
              v.descriptionEn(),
              v.descriptionAr(),
              v.requiredForPartner(),
              v.validationRule()));
    }
    return new StandardSchema(specs);
  }

  private static StandardField fieldOf(String property) {
    String name = property.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT);
    try {
      return StandardField.valueOf(name);
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
          "BC-07 property '" + property + "' has no BC-08 StandardField", e);
    }
  }
}
