package org.jobsite.partnerintegration.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.partnerintegration.domain.event.PartnerEvent;

/**
 * Aggregate root of BC-08 (package §5.1): a partner job site with its status and its data mapping
 * versions. Every method validates before it changes anything (the in-memory test repository hands
 * out the stored instance).
 */
public final class PartnerJobSite extends AggregateRoot<PartnerId> {

  private final OrganizationName organizationName;
  private final WebsiteUrl website;
  private final TechnicalContact technicalContact;
  private final UserAccountId contactUserAccountId;
  private final Instant registeredAt;
  private final List<DataMappingVersion> mappings;
  private boolean molRecommended;
  private PartnerStatus status;
  private String suspensionReason;
  private Instant approvedAt;

  private PartnerJobSite(
      PartnerId id,
      OrganizationName organizationName,
      WebsiteUrl website,
      TechnicalContact technicalContact,
      UserAccountId contactUserAccountId,
      boolean molRecommended,
      PartnerStatus status,
      String suspensionReason,
      List<DataMappingVersion> mappings,
      Instant registeredAt,
      Instant approvedAt,
      long version) {
    super(id, version);
    this.organizationName = Objects.requireNonNull(organizationName, "organizationName");
    this.website = Objects.requireNonNull(website, "website");
    this.technicalContact = Objects.requireNonNull(technicalContact, "technicalContact");
    this.contactUserAccountId = Objects.requireNonNull(contactUserAccountId, "contactUser");
    this.molRecommended = molRecommended;
    this.status = Objects.requireNonNull(status, "status");
    this.suspensionReason = suspensionReason;
    this.mappings = new ArrayList<>(mappings);
    this.registeredAt = Objects.requireNonNull(registeredAt, "registeredAt");
    this.approvedAt = approvedAt;
  }

  /** A new REGISTERED partner without mappings (INV-BC08-01). Use {@code PartnerJobSiteFactory}. */
  public static PartnerJobSite create(
      PartnerId id,
      OrganizationName organizationName,
      WebsiteUrl website,
      TechnicalContact technicalContact,
      UserAccountId contactUserAccountId,
      Instant now) {
    return new PartnerJobSite(
        id,
        organizationName,
        website,
        technicalContact,
        contactUserAccountId,
        false,
        PartnerStatus.REGISTERED,
        null,
        List.of(),
        now,
        null,
        0L);
  }

  /** Rehydration from persistence. */
  public static PartnerJobSite restore(
      PartnerId id,
      OrganizationName organizationName,
      WebsiteUrl website,
      TechnicalContact technicalContact,
      UserAccountId contactUserAccountId,
      boolean molRecommended,
      PartnerStatus status,
      String suspensionReason,
      List<DataMappingVersion> mappings,
      Instant registeredAt,
      Instant approvedAt,
      long version) {
    return new PartnerJobSite(
        id,
        organizationName,
        website,
        technicalContact,
        contactUserAccountId,
        molRecommended,
        status,
        suspensionReason,
        mappings,
        registeredAt,
        approvedAt,
        version);
  }

  // ------------------------------------------------------------------ status

  /** FR-97: the Ministry recommendation flag, any status. */
  public Result<Void> setMoLRecommended(boolean value, AdminId admin) {
    Objects.requireNonNull(admin, "admin");
    this.molRecommended = value;
    return Result.success();
  }

  /** REGISTERED to APPROVED, only when MoL-recommended (INV-BC08-02); records #34. */
  public Result<Void> approve(AdminId admin, Instant now) {
    Objects.requireNonNull(admin, "admin");
    if (status != PartnerStatus.REGISTERED) {
      return Result.failure(
          PartnerIntegrationErrors.invalidTransition("Only a registered partner can be approved."));
    }
    if (!molRecommended) {
      return Result.failure(PartnerIntegrationErrors.notMolRecommended());
    }
    this.status = PartnerStatus.APPROVED;
    this.approvedAt = now;
    raise(new PartnerEvent.Onboarded(id(), organizationName.value(), now));
    return Result.success();
  }

  /** APPROVED to SUSPENDED with a reason. */
  public Result<Void> suspend(AdminId admin, String reason, Instant now) {
    Objects.requireNonNull(admin, "admin");
    if (status != PartnerStatus.APPROVED) {
      return Result.failure(
          PartnerIntegrationErrors.invalidTransition("Only an approved partner can be suspended."));
    }
    if (reason == null || reason.isBlank()) {
      return Result.failure(PartnerIntegrationErrors.reasonRequired());
    }
    this.status = PartnerStatus.SUSPENDED;
    this.suspensionReason = reason.strip();
    return Result.success();
  }

  /** SUSPENDED to APPROVED. */
  public Result<Void> reinstate(AdminId admin, Instant now) {
    Objects.requireNonNull(admin, "admin");
    if (status != PartnerStatus.SUSPENDED) {
      return Result.failure(
          PartnerIntegrationErrors.invalidTransition(
              "Only a suspended partner can be reinstated."));
    }
    this.status = PartnerStatus.APPROVED;
    this.suspensionReason = null;
    return Result.success();
  }

  // ------------------------------------------------------------------ mappings

  /**
   * Saves the DRAFT mapping: replaces the fields of the single draft, or creates version max + 1
   * (never reused, INV-BC08-09). INV-BC08-08 and the transform rules are checked first.
   */
  public Result<Integer> saveDraftMapping(Set<FieldMapping> fieldMappings, Instant now) {
    Objects.requireNonNull(fieldMappings, "fieldMappings");
    Set<StandardField> seen = EnumSet.noneOf(StandardField.class);
    for (FieldMapping m : fieldMappings) {
      Optional<Error> invalid = TransformApplicability.check(m);
      if (invalid.isPresent()) {
        return Result.failure(invalid.get());
      }
    }
    for (FieldMapping m : fieldMappings) {
      if (!seen.add(m.standardField())) {
        return Result.failure(PartnerIntegrationErrors.duplicateStandardField(m.standardField()));
      }
    }
    Optional<DataMappingVersion> draft = find(MappingState.DRAFT);
    if (draft.isPresent()) {
      draft.get().replace(fieldMappings, now);
      return Result.success(draft.get().version());
    }
    int next = mappings.stream().mapToInt(DataMappingVersion::version).max().orElse(0) + 1;
    mappings.add(DataMappingVersion.draft(next, fieldMappings, now));
    return Result.success(next);
  }

  /** DRAFT to ACTIVE; the previous ACTIVE becomes RETIRED (INV-BC08-03, INV-BC08-04). */
  public Result<Void> activateMapping(int version, StandardSchema schema, Instant now) {
    Optional<DataMappingVersion> target = byVersion(version);
    if (target.isEmpty()) {
      return Result.failure(PartnerIntegrationErrors.mappingNotFound(version));
    }
    if (target.get().state() != MappingState.DRAFT) {
      return Result.failure(
          PartnerIntegrationErrors.invalidTransition("Only a draft mapping can be activated."));
    }
    List<StandardField> missing = RequiredFieldsPolicy.missing(target.get().mappedFields(), schema);
    if (!missing.isEmpty()) {
      return Result.failure(PartnerIntegrationErrors.requiredFieldsUnmapped(missing));
    }
    find(MappingState.ACTIVE).ifPresent(previous -> previous.retire(now));
    target.get().activate(now);
    return Result.success();
  }

  /** Required fields a mapping version does not cover (the warning of AC-BC08-06). */
  public List<StandardField> unmappedRequiredFields(int version, StandardSchema schema) {
    return byVersion(version)
        .map(v -> RequiredFieldsPolicy.missing(v.mappedFields(), schema))
        .orElse(List.of());
  }

  // ------------------------------------------------------------------ import

  /** INV-BC08-05: the ACTIVE mapping of an APPROVED partner, or why imports are refused. */
  public Result<DataMappingVersion> importableMapping() {
    if (status != PartnerStatus.APPROVED) {
      return Result.failure(PartnerIntegrationErrors.partnerNotApproved());
    }
    return find(MappingState.ACTIVE)
        .map(Result::success)
        .orElseGet(() -> Result.failure(PartnerIntegrationErrors.noActiveMapping()));
  }

  /**
   * Records #35 for a translated, tagged and compliant row (INV-BC08-06: only then). Re-checks
   * INV-BC08-05, so no caller can raise the event for a partner that may not import.
   */
  public Result<Void> recordImported(TaggedJob tagged, Instant now) {
    Result<DataMappingVersion> importable = importableMapping();
    if (importable.isFailure()) {
      return Result.failure(importable.error());
    }
    raise(
        new PartnerEvent.JobImported(
            id(),
            tagged.ref().value(),
            tagged.job(),
            tagged.attribution().backlinkUrl(),
            tagged.attribution().sourceName(),
            now));
    return Result.success();
  }

  /** Domain events raised since the last pull (the handler maps them to contracts). */
  public List<DomainEvent> pullEvents() {
    return pullDomainEvents();
  }

  // ------------------------------------------------------------------ reads

  public OrganizationName organizationName() {
    return organizationName;
  }

  public WebsiteUrl website() {
    return website;
  }

  public TechnicalContact technicalContact() {
    return technicalContact;
  }

  public UserAccountId contactUserAccountId() {
    return contactUserAccountId;
  }

  public boolean isMoLRecommended() {
    return molRecommended;
  }

  public PartnerStatus status() {
    return status;
  }

  public String suspensionReason() {
    return suspensionReason;
  }

  public Instant registeredAt() {
    return registeredAt;
  }

  public Instant approvedAt() {
    return approvedAt;
  }

  public List<DataMappingVersion> mappings() {
    return List.copyOf(mappings);
  }

  public Optional<DataMappingVersion> activeMapping() {
    return find(MappingState.ACTIVE);
  }

  private Optional<DataMappingVersion> find(MappingState state) {
    return mappings.stream().filter(m -> m.state() == state).findFirst();
  }

  private Optional<DataMappingVersion> byVersion(int version) {
    return mappings.stream().filter(m -> m.version() == version).findFirst();
  }
}
