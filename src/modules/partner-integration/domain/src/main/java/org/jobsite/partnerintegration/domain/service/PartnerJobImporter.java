package org.jobsite.partnerintegration.domain.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.partnerintegration.domain.model.Attempt;
import org.jobsite.partnerintegration.domain.model.ComplianceIssue;
import org.jobsite.partnerintegration.domain.model.ComplianceOutcome;
import org.jobsite.partnerintegration.domain.model.DataMappingVersion;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.model.TaggedJob;
import org.jobsite.partnerintegration.domain.port.JobSchemaCompliancePort;

/**
 * {@code importJob} of the package (§7): INV-BC08-05, translate, tag, compliance check, then the
 * partner records #35 (INV-BC08-06: on any refusal no event). Lives in a domain service because the
 * aggregate must not depend on the translator, the tagger or the port (no package cycle, R13).
 * Changes no partner state.
 */
public final class PartnerJobImporter {

  private final PartnerJobTranslator translator;
  private final SourceTagger tagger;
  private final JobSchemaCompliancePort compliance;

  public PartnerJobImporter(
      PartnerJobTranslator translator, SourceTagger tagger, JobSchemaCompliancePort compliance) {
    this.translator = Objects.requireNonNull(translator, "translator");
    this.tagger = Objects.requireNonNull(tagger, "tagger");
    this.compliance = Objects.requireNonNull(compliance, "compliance");
  }

  public Attempt<TaggedJob> importJob(PartnerJobSite partner, RawPartnerJob raw, Instant now) {
    Result<DataMappingVersion> mapping = partner.importableMapping();
    if (mapping.isFailure()) {
      return Attempt.rejected(mapping.error().code(), null, mapping.error().message());
    }
    Attempt<CanonicalJobPosting> translated = translator.translate(raw, mapping.value());
    if (!translated.isOk()) {
      return Attempt.rejected(
          translated.rejection().code(),
          translated.rejection().field(),
          translated.rejection().message());
    }
    Attempt<TaggedJob> tagged = tagger.tag(partner, translated.value());
    if (!tagged.isOk()) {
      return tagged;
    }
    ComplianceOutcome outcome = compliance.check(tagged.value().job());
    if (!outcome.compliant()) {
      return Attempt.rejected(
          PartnerIntegrationErrors.SCHEMA_ORG_NONCOMPLIANT,
          singleField(outcome.issues()),
          describe(outcome.issues()));
    }
    partner.recordImported(tagged.value(), now);
    return tagged;
  }

  private static String singleField(List<ComplianceIssue> issues) {
    return issues.size() == 1 ? issues.get(0).field() : null;
  }

  /** {@code field:rule} pairs joined by {@code "; "}; never a raw value (Q-BC08-P16). */
  private static String describe(List<ComplianceIssue> issues) {
    if (issues.isEmpty()) {
      return "the job does not comply with the standard schema";
    }
    return issues.stream()
        .map(i -> (i.field() == null ? "" : i.field() + ":") + i.rule())
        .collect(Collectors.joining("; "));
  }
}
