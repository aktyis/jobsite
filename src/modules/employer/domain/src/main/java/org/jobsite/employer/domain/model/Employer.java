package org.jobsite.employer.domain.model;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.event.EmployerEvent;

/**
 * Aggregate {@code Employer} (package §5.1): company identity, contact, profile and media,
 * documents, members, account status (5.1.a) and verification status (5.1.b). The Verified badge is
 * derived, never stored (INV-02).
 */
public final class Employer extends AggregateRoot<EmployerId> {

  /** At most 10 company images (INV-14, G-XQ-21). */
  public static final int MAX_IMAGES = 10;

  /** Every persistent field, for the repository (load and store). */
  public record State(
      CompanyIdentity companyIdentity,
      ContactInfo contact,
      Language preferredLanguage,
      RegistrationStep registrationStep,
      EmployerStatus status,
      String statusReason,
      VerificationStatus verificationStatus,
      VerificationMethod verificationMethod,
      Instant verifiedAt,
      VerificationRequestId lastAppliedVerificationRequestId,
      CompanyProfile profile,
      DocumentId logo,
      List<DocumentId> images,
      List<CompanyDocument> documents,
      List<EmployerMembership> members,
      Instant registeredAt) {}

  private final CompanyIdentity companyIdentity;
  private final ContactInfo contact;
  private final Language preferredLanguage;
  private final Instant registeredAt;
  private final List<DocumentId> images;
  private final List<CompanyDocument> documents;
  private final List<EmployerMembership> members;
  private RegistrationStep registrationStep;
  private EmployerStatus status;
  private String statusReason;
  private VerificationStatus verificationStatus;
  private VerificationMethod verificationMethod;
  private Instant verifiedAt;
  private VerificationRequestId lastAppliedVerificationRequestId;
  private CompanyProfile profile;
  private DocumentId logo;

  private Employer(EmployerId id, long version, State s) {
    super(id, version);
    this.companyIdentity = Objects.requireNonNull(s.companyIdentity(), "companyIdentity");
    this.contact = Objects.requireNonNull(s.contact(), "contact");
    this.preferredLanguage = Objects.requireNonNull(s.preferredLanguage(), "preferredLanguage");
    this.registeredAt = Objects.requireNonNull(s.registeredAt(), "registeredAt");
    this.registrationStep = Objects.requireNonNull(s.registrationStep(), "registrationStep");
    this.status = Objects.requireNonNull(s.status(), "status");
    this.statusReason = s.statusReason();
    this.verificationStatus = Objects.requireNonNull(s.verificationStatus(), "verification");
    this.verificationMethod = s.verificationMethod();
    this.verifiedAt = s.verifiedAt();
    this.lastAppliedVerificationRequestId = s.lastAppliedVerificationRequestId();
    this.profile = Objects.requireNonNull(s.profile(), "profile");
    this.logo = s.logo();
    this.images = new ArrayList<>(s.images());
    this.documents = new ArrayList<>(s.documents());
    this.members = new ArrayList<>(s.members());
  }

  /**
   * Step 1 (package §7 {@code EmployerFactory}): {@code PENDING_ACTIVATION}, {@code STEP_1_DONE},
   * {@code UNVERIFIED}, the registering user as first OWNER (INV-05); records #19.
   */
  public static Employer register(
      EmployerId id,
      String companyName,
      ContactInfo contact,
      CompanyIdentity identity,
      Language preferredLanguage,
      UserAccountId owner,
      Instant now) {
    Employer e =
        new Employer(
            id,
            0L,
            new State(
                identity,
                contact,
                preferredLanguage,
                RegistrationStep.STEP_1_DONE,
                EmployerStatus.PENDING_ACTIVATION,
                null,
                VerificationStatus.UNVERIFIED,
                null,
                null,
                null,
                new CompanyProfile(companyName.trim(), null, null, null, null, null),
                null,
                List.of(),
                List.of(),
                List.of(new EmployerMembership(owner, MembershipRole.OWNER, now)),
                now));
    e.raise(new EmployerEvent.Registered(id, now));
    return e;
  }

  /** Loads a stored employer (repository only). */
  public static Employer rehydrate(EmployerId id, long version, State state) {
    return new Employer(id, version, state);
  }

  /** The persistent state (repository only). */
  public State state() {
    return new State(
        companyIdentity,
        contact,
        preferredLanguage,
        registrationStep,
        status,
        statusReason,
        verificationStatus,
        verificationMethod,
        verifiedAt,
        lastAppliedVerificationRequestId,
        profile,
        logo,
        List.copyOf(images),
        List.copyOf(documents),
        List.copyOf(members),
        registeredAt);
  }

  // ------------------------------------------------------------------ account status (5.1.a)

  /**
   * #45: {@code PENDING_ACTIVATION} → {@code ACTIVE}, verification {@code PENDING}, records #20.
   * Already {@code ACTIVE} is a no-op; {@code DEACTIVATED}/{@code BANNED} → INVALID_TRANSITION.
   */
  public Result<Void> activate(Instant now) {
    if (status == EmployerStatus.ACTIVE) {
      return Result.success();
    }
    if (status != EmployerStatus.PENDING_ACTIVATION) {
      return Result.failure(EmployerErrors.invalidTransition());
    }
    status = EmployerStatus.ACTIVE;
    verificationStatus = VerificationStatus.PENDING;
    raise(new EmployerEvent.Activated(id(), now));
    return Result.success();
  }

  /** {@code ACTIVE} → {@code DEACTIVATED}, records #21d with the reason. */
  public Result<Void> deactivate(String reason, Instant now) {
    return endActivity(EmployerStatus.DEACTIVATED, reason, now);
  }

  /** {@code ACTIVE} → {@code BANNED}, records #21d with the reason. */
  public Result<Void> ban(String reason, Instant now) {
    return endActivity(EmployerStatus.BANNED, reason, now);
  }

  private Result<Void> endActivity(EmployerStatus target, String reason, Instant now) {
    if (reason == null || reason.isBlank()) {
      return Result.failure(EmployerErrors.reasonRequired());
    }
    Result<Void> length = FieldLimits.check("reason", reason, FieldLimits.STATUS_REASON);
    if (length.isFailure()) {
      return length;
    }
    if (status != EmployerStatus.ACTIVE) {
      return Result.failure(EmployerErrors.invalidTransition());
    }
    status = target;
    statusReason = reason.trim();
    raise(new EmployerEvent.Deactivated(id(), statusReason, now));
    return Result.success();
  }

  /** {@code DEACTIVATED}/{@code BANNED} → {@code ACTIVE}; verification unchanged (INV-16), #51. */
  public Result<Void> reinstate(Instant now) {
    if (status != EmployerStatus.DEACTIVATED && status != EmployerStatus.BANNED) {
      return Result.failure(EmployerErrors.invalidTransition());
    }
    status = EmployerStatus.ACTIVE;
    statusReason = null;
    raise(new EmployerEvent.Reinstated(id(), now));
    return Result.success();
  }

  // ------------------------------------------------------------------ verification (5.1.b)

  /**
   * A request is open: verification {@code PENDING} (no event). Not an applied outcome, so {@code
   * lastAppliedVerificationRequestId} is unchanged (review B1). A {@code VERIFIED} employer is
   * never downgraded by an open request (5.1.b).
   */
  public Result<Void> markPending() {
    if (verificationStatus == VerificationStatus.VERIFIED) {
      return Result.failure(EmployerErrors.invalidTransition());
    }
    verificationStatus = VerificationStatus.PENDING;
    return Result.success();
  }

  /** INV-03: only an {@code ACTIVE} employer becomes {@code VERIFIED}; records #21a. */
  public Result<Void> markVerified(
      VerificationMethod method, VerificationRequestId requestId, Instant now) {
    if (status != EmployerStatus.ACTIVE) {
      return Result.failure(EmployerErrors.notActive());
    }
    verificationStatus = VerificationStatus.VERIFIED;
    verificationMethod = method;
    verifiedAt = now;
    lastAppliedVerificationRequestId = requestId;
    raise(new EmployerEvent.Verified(id(), method, now));
    return Result.success();
  }

  /**
   * The request {@code requestId} was rejected: back to {@code UNVERIFIED} (#49 is the request's).
   */
  public Result<Void> markVerificationRejected(VerificationRequestId requestId) {
    if (verificationStatus == VerificationStatus.VERIFIED) {
      return Result.failure(EmployerErrors.invalidTransition());
    }
    verificationStatus = VerificationStatus.UNVERIFIED;
    lastAppliedVerificationRequestId = requestId;
    return Result.success();
  }

  /** INV-15: {@code VERIFIED} → {@code REVOKED} with a reason; records #50. */
  public Result<Void> revokeVerification(String reason, Instant now) {
    if (verificationStatus != VerificationStatus.VERIFIED) {
      return Result.failure(EmployerErrors.invalidTransition());
    }
    if (reason == null || reason.isBlank()) {
      return Result.failure(EmployerErrors.reasonRequired());
    }
    Result<Void> length = FieldLimits.check("reason", reason, FieldLimits.STATUS_REASON);
    if (length.isFailure()) {
      return length;
    }
    verificationStatus = VerificationStatus.REVOKED;
    statusReason = reason.trim();
    raise(new EmployerEvent.VerificationRevoked(id(), statusReason, now));
    return Result.success();
  }

  /** INV-02: the badge is shown iff {@code VERIFIED} and {@code ACTIVE}. */
  public boolean hasVerifiedBadge() {
    return verificationStatus == VerificationStatus.VERIFIED && status == EmployerStatus.ACTIVE;
  }

  // ------------------------------------------------------------------ profile and media

  /** Step 2 (INV-11): sets the Step 2 fields, {@code STEP_2_DONE}, #21c with the changes. */
  public void completeStep2(
      URI website,
      String industryCode,
      String companySizeCode,
      Address address,
      UserText text,
      Instant now) {
    registrationStep = RegistrationStep.STEP_2_DONE;
    changeProfile(
        new CompanyProfile(profile.name(), text, industryCode, companySizeCode, address, website),
        now);
  }

  /** Replaces the profile; #21c only when something changed. */
  public void updateProfile(CompanyProfile updated, Instant now) {
    changeProfile(updated, now);
  }

  private void changeProfile(CompanyProfile updated, Instant now) {
    List<String> changed = updated.changedFields(profile);
    profile = updated;
    if (!changed.isEmpty()) {
      raise(new EmployerEvent.ProfileChanged(id(), changed, now));
    }
  }

  /** Sets the logo, records #21c {@code ["logo"]}; returns the replaced logo, if any. */
  public Optional<DocumentId> setLogo(DocumentId documentId, Instant now) {
    DocumentId old = logo;
    logo = Objects.requireNonNull(documentId, "documentId");
    raise(new EmployerEvent.ProfileChanged(id(), List.of("logo"), now));
    return Optional.ofNullable(old);
  }

  /** Adds an image (at most {@link #MAX_IMAGES}, INV-14), records #21c {@code ["images"]}. */
  public Result<Void> addImage(DocumentId documentId, Instant now) {
    if (images.size() >= MAX_IMAGES) {
      return Result.failure(EmployerErrors.imageLimit());
    }
    images.add(Objects.requireNonNull(documentId, "documentId"));
    raise(new EmployerEvent.ProfileChanged(id(), List.of("images"), now));
    return Result.success();
  }

  /** Removes an image, records #21c {@code ["images"]}. */
  public Result<Void> removeImage(DocumentId documentId, Instant now) {
    if (!images.remove(documentId)) {
      return Result.failure(EmployerErrors.documentNotFound());
    }
    raise(new EmployerEvent.ProfileChanged(id(), List.of("images"), now));
    return Result.success();
  }

  // ------------------------------------------------------------------ documents

  public Optional<CompanyDocument> document(DocumentId documentId) {
    return documents.stream().filter(d -> d.documentId().equals(documentId)).findFirst();
  }

  public void addDocument(CompanyDocument document) {
    documents.add(Objects.requireNonNull(document, "document"));
  }

  /** Replaces the document {@code old} by {@code replacement}. */
  public Result<Void> replaceDocument(DocumentId old, CompanyDocument replacement) {
    Result<Void> removed = removeDocument(old);
    if (removed.isSuccess()) {
      documents.add(replacement);
    }
    return removed;
  }

  public Result<Void> removeDocument(DocumentId documentId) {
    return documents.removeIf(d -> d.documentId().equals(documentId))
        ? Result.success()
        : Result.failure(EmployerErrors.documentNotFound());
  }

  // ------------------------------------------------------------------ members

  public Optional<EmployerMembership> membershipOf(UserAccountId userAccountId) {
    return members.stream().filter(m -> m.userAccountId().equals(userAccountId)).findFirst();
  }

  /** Adds a member (INV-06 is guarded across employers by the repository). */
  public Result<Void> addMember(
      UserAccountId userAccountId, MembershipRole role, UserAccountId actingUser, Instant now) {
    if (membershipOf(userAccountId).isPresent()) {
      return Result.failure(EmployerErrors.userAlreadyMember());
    }
    members.add(new EmployerMembership(userAccountId, role, now));
    raise(new EmployerEvent.MemberAdded(id(), userAccountId, role, actingUser, now));
    return Result.success();
  }

  /** The membership that may be removed: {@code NOT_MEMBER}, {@code LAST_OWNER} (INV-05). */
  public Result<EmployerMembership> removableMember(UserAccountId userAccountId) {
    Optional<EmployerMembership> m = membershipOf(userAccountId);
    if (m.isEmpty()) {
      return Result.failure(EmployerErrors.notMember(false));
    }
    long owners = members.stream().filter(x -> x.role() == MembershipRole.OWNER).count();
    if (m.get().role() == MembershipRole.OWNER && owners == 1) {
      return Result.failure(EmployerErrors.lastOwner());
    }
    return Result.success(m.get());
  }

  public Result<Void> removeMember(
      UserAccountId userAccountId, UserAccountId actingUser, Instant now) {
    return removableMember(userAccountId)
        .map(m -> {
          members.remove(m);
          raise(new EmployerEvent.MemberRemoved(id(), userAccountId, m.role(), actingUser, now));
          return null;
        });
  }

  // ------------------------------------------------------------------ read access

  public CompanyIdentity companyIdentity() {
    return companyIdentity;
  }

  public ContactInfo contact() {
    return contact;
  }

  public Language preferredLanguage() {
    return preferredLanguage;
  }

  public RegistrationStep registrationStep() {
    return registrationStep;
  }

  public EmployerStatus status() {
    return status;
  }

  public VerificationStatus verificationStatus() {
    return verificationStatus;
  }

  public VerificationMethod verificationMethod() {
    return verificationMethod;
  }

  public Instant verifiedAt() {
    return verifiedAt;
  }

  public VerificationRequestId lastAppliedVerificationRequestId() {
    return lastAppliedVerificationRequestId;
  }

  public CompanyProfile profile() {
    return profile;
  }

  public DocumentId logo() {
    return logo;
  }

  public List<DocumentId> images() {
    return List.copyOf(images);
  }

  public List<CompanyDocument> documents() {
    return List.copyOf(documents);
  }

  /** Members, OWNERs first, then by {@code addedAt} (AC-29). */
  public List<EmployerMembership> members() {
    return members.stream()
        .sorted(
            Comparator.comparing((EmployerMembership m) -> m.role() != MembershipRole.OWNER)
                .thenComparing(EmployerMembership::addedAt))
        .toList();
  }

  public Instant registeredAt() {
    return registeredAt;
  }
}
