package org.jobsite.employer.application.query;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.CompanyDocumentView;
import org.jobsite.employer.contracts.api.DecisionView;
import org.jobsite.employer.contracts.api.EmployerAccountSummary;
import org.jobsite.employer.contracts.api.EmployerMembershipView;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.VerificationCaseView;
import org.jobsite.employer.domain.model.CompanyDocument;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.CompanyIdentity;
import org.jobsite.employer.domain.model.CompanyProfile;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.EmployerMembership;
import org.jobsite.employer.domain.model.EmployerSearchPage;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.jobsite.employer.domain.policy.EmployerAccess;
import org.jobsite.employer.domain.policy.UploadRules;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;
import org.jobsite.employer.domain.repository.VerificationRequestRepository;
import org.jobsite.employer.domain.service.UploadChecks;

/** The read side of BC-05 (package §9.3, §10); read only, no sends, no events (K-42). */
public final class EmployerQueries {

  private final EmployerRepository employers;
  private final VerificationRequestRepository requests;
  private final DocumentStore documents;

  public EmployerQueries(
      EmployerRepository employers,
      VerificationRequestRepository requests,
      DocumentStore documents) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.documents = Objects.requireNonNull(documents, "documents");
  }

  /** One handler per query of this module. */
  public List<QueryHandler<?, ?>> handlers() {
    return List.of(
        new EmployerQueryHandler<>(GetMyEmployerQuery.class, q -> myEmployer(q.actor())),
        new EmployerQueryHandler<>(GetCompanyProfileQuery.class, q -> companyProfile(q.id())),
        new EmployerQueryHandler<>(
            GetVerificationStatusQuery.class, q -> verificationStatus(q.id(), q.actor())),
        new EmployerQueryHandler<>(GetUploadRulesQuery.class, q -> uploadRules()),
        new EmployerQueryHandler<>(
            ListCompanyDocumentsQuery.class, q -> documents(q.id(), q.actor())),
        new EmployerQueryHandler<>(
            FindPublicProfileQuery.class,
            q -> Result.success(employers.findById(q.id()).map(EmployerQueries::publicProfile))),
        new EmployerQueryHandler<>(
            FindMembershipQuery.class, q -> Result.success(membership(q.userAccountId()))),
        new EmployerQueryHandler<>(
            MemberUserAccountIdsQuery.class,
            q ->
                Result.success(
                    employers
                        .findById(q.id())
                        .map(e ->
                            e.members().stream().map(EmployerMembership::userAccountId).toList())
                        .orElse(List.of()))),
        new EmployerQueryHandler<>(
            FindOpenVerificationCaseQuery.class, q -> Result.success(openCase(q.id()))),
        new EmployerQueryHandler<>(SearchEmployersQuery.class, this::search),
        new EmployerQueryHandler<>(
            FindMisalignedEmployersQuery.class,
            q -> Result.success(requests.findMisalignedEmployerIds(q.limit()))));
  }

  private Result<MyEmployerDto> myEmployer(Actor actor) {
    Optional<Employer> found =
        actor.userAccountId() == null
            ? Optional.empty()
            : employers.findByMemberUserAccountId(actor.userAccountId());
    if (found.isEmpty()) {
      return Result.failure(EmployerErrors.notMember(false));
    }
    Employer e = found.get();
    boolean owner =
        e.membershipOf(actor.userAccountId()).orElseThrow().role() == MembershipRole.OWNER;
    return Result.success(
        new MyEmployerDto(
            e.id(),
            e.profile().name(),
            e.status().name(),
            e.verificationStatus().name(),
            e.hasVerifiedBadge(),
            e.registrationStep().name(),
            e.members().stream()
                .map(m -> new MemberDto(m.userAccountId(), m.role().name(), m.addedAt()))
                .toList(),
            owner ? documentViews(e) : List.of()));
  }

  private Result<CompanyProfileDto> companyProfile(EmployerId id) {
    Employer e = employers.findById(id).orElse(null);
    if (e == null || e.status() != EmployerStatus.ACTIVE) {
      return Result.failure(EmployerErrors.notFound());
    }
    List<URI> images = new ArrayList<>();
    for (DocumentId image : e.images()) {
      documents.publicUrl(image).onSuccess(images::add);
    }
    URI logo = e.logo() == null ? null : documents.publicUrl(e.logo()).fold(u -> u, err -> null);
    return Result.success(new CompanyProfileDto(publicProfile(e), logo, images));
  }

  private Result<VerificationStatusDto> verificationStatus(EmployerId id, Actor actor) {
    Employer e = employers.findById(id).orElse(null);
    if (e == null) {
      return Result.failure(EmployerErrors.notMember(true));
    }
    return EmployerAccess.requireMember(e, actor)
        .map(m -> {
          VerificationState state =
              requests.findLatestByEmployer(id).map(VerificationRequest::state).orElse(null);
          return new VerificationStatusDto(
              e.verificationStatus().name(),
              state == null ? null : state.name(),
              nextStep(e.verificationStatus(), state));
        });
  }

  /**
   * Q-BC05-P16 message keys. The employer's status decides first (review S6): a REVOKED or VERIFIED
   * employer is told so whatever the last request was; otherwise the latest request's state guides
   * the next step.
   */
  static String nextStep(VerificationStatus status, VerificationState state) {
    if (status == VerificationStatus.REVOKED) {
      return "verification.revoked";
    }
    if (status == VerificationStatus.VERIFIED) {
      return "verification.verified";
    }
    if (state == null) {
      return "verification.request-again";
    }
    return switch (state) {
      case AUTO_CHECK_PENDING -> "verification.auto-check";
      case MANUAL_REVIEW -> "verification.manual-review";
      case CONTACTED -> "verification.contacted";
      case REJECTED -> "verification.rejected";
      case VERIFIED ->
          status == VerificationStatus.PENDING
              ? "verification.verified"
              : "verification.request-again";
    };
  }

  private Result<UploadRulesDto> uploadRules() {
    Result<UploadRules> logo = UploadChecks.rules(documents, CompanyFilePurpose.LOGO);
    Result<UploadRules> image = UploadChecks.rules(documents, CompanyFilePurpose.IMAGE);
    Result<UploadRules> document = UploadChecks.rules(documents, CompanyFilePurpose.DOCUMENT);
    Result<Void> failed = Result.firstFailure(logo, image, document);
    if (failed.isFailure()) {
      return Result.failure(failed.error());
    }
    return Result.success(
        new UploadRulesDto(
            rule(logo.value()), rule(image.value()), rule(document.value()), Employer.MAX_IMAGES));
  }

  private static UploadRulesDto.Rule rule(UploadRules r) {
    return new UploadRulesDto.Rule(r.allowedContentTypes(), r.maxBytes());
  }

  private Result<List<CompanyDocumentView>> documents(EmployerId id, Actor actor) {
    Employer e = employers.findById(id).orElse(null);
    if (e == null) {
      return Result.failure(EmployerErrors.notFound());
    }
    return EmployerAccess.requireDocumentReader(e, actor).map(v -> documentViews(e));
  }

  private Optional<EmployerMembershipView> membership(UserAccountId user) {
    return employers
        .findByMemberUserAccountId(user)
        .flatMap(e ->
            e.membershipOf(user)
                .map(m ->
                    new EmployerMembershipView(e.id(), user, m.role().name(), e.status().name())));
  }

  private Optional<VerificationCaseView> openCase(EmployerId id) {
    Optional<VerificationRequest> open = requests.findOpenByEmployer(id);
    Optional<Employer> employer = open.flatMap(r -> employers.findById(id));
    if (employer.isEmpty()) {
      return Optional.empty();
    }
    VerificationRequest r = open.get();
    Employer e = employer.get();
    CompanyIdentity identity = e.companyIdentity();
    return Optional.of(
        new VerificationCaseView(
            r.id().value(),
            e.id(),
            r.state().name(),
            e.profile().name(),
            identity.companyId().value(),
            identity.registrationNumber() == null ? null : identity.registrationNumber().value(),
            identity.vatNumber() == null ? null : identity.vatNumber().value(),
            e.contact().email().value(),
            e.contact().mobile().value(),
            checks(r.autoCheckResult()),
            documentViews(e),
            r.decisions().stream()
                .map(d -> new DecisionView(d.officerId(), d.decision().name(), d.reason(), d.at()))
                .toList(),
            r.openedAt()));
  }

  /** Q-BC05-P16 keys; empty before the check. */
  private static Map<String, String> checks(RegistryCheckResult r) {
    Map<String, String> map = new LinkedHashMap<>();
    if (r != null) {
      map.put("registrationNumber", r.registrationNumber().name());
      map.put("vatNumber", r.vatNumber().name());
      map.put("mobile", r.mobile().name());
      map.put("checkedAt", r.checkedAt().toString());
    }
    return map;
  }

  private Result<Page<EmployerAccountSummary>> search(SearchEmployersQuery q) {
    EmployerStatus status = q.status() == null ? null : EmployerStatus.valueOf(q.status());
    EmployerSearchPage found = employers.search(status, q.page(), q.size());
    return Result.success(
        new Page<>(
            found.items().stream()
                .map(e ->
                    new EmployerAccountSummary(
                        e.id(),
                        e.profile().name(),
                        e.companyIdentity().companyId().value(),
                        e.status().name(),
                        e.verificationStatus().name(),
                        e.members().size(),
                        e.registeredAt()))
                .toList(),
            q.page(),
            q.size(),
            found.totalItems()));
  }

  private static List<CompanyDocumentView> documentViews(Employer e) {
    return e.documents().stream().map(EmployerQueries::view).toList();
  }

  private static CompanyDocumentView view(CompanyDocument d) {
    return new CompanyDocumentView(
        d.documentId(), d.type().name(), d.displayName(), d.uploadedAt());
  }

  /** The public profile: no contact data, derived badge (INV-02). */
  static EmployerPublicProfile publicProfile(Employer e) {
    CompanyProfile p = e.profile();
    return new EmployerPublicProfile(
        e.id(),
        p.name(),
        p.description() == null ? null : p.description().text(),
        p.description() == null
            ? null
            : p.description().language().name().toLowerCase(java.util.Locale.ROOT),
        p.industryCode(),
        p.companySizeCode(),
        p.address() == null ? null : p.address().governorate(),
        p.address() == null ? null : p.address().locality(),
        p.website() == null ? null : p.website().toString(),
        e.logo(),
        e.images(),
        e.hasVerifiedBadge(),
        e.status().name());
  }
}
