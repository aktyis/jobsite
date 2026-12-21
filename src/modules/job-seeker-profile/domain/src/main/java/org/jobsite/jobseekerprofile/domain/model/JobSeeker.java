package org.jobsite.jobseekerprofile.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/**
 * The job seeker profile aggregate (package §5.1). Every command method validates completely
 * before it changes anything, so a failure leaves the aggregate untouched.
 */
public final class JobSeeker extends AggregateRoot<JobSeekerId> {

  /** Fields shown on the public page and to employers when the seeker never chose (INV-06). */
  public static final Set<PublicField> DEFAULT_PUBLIC_FIELDS =
      Set.copyOf(EnumSet.complementOf(EnumSet.of(PublicField.EMAIL, PublicField.MOBILE)));

  private long revision;
  private AccountStatus accountStatus;
  private PersonName name;
  private ContactInfo contact;
  private Gender gender;
  private Language preferredLanguage;
  private OnboardingLevel onboardingLevel;
  private final Instant registeredAt;
  private List<EducationEntry> educationEntries;
  private List<WorkExperienceEntry> experienceEntries;
  private List<SkillEntry> skillEntries;
  private List<TrainingEntry> trainingEntries;
  private Money recentSalary;
  private Address currentAddress;
  private Address permanentAddress;
  private List<SocialLink> socialLinks;
  private UserText bio;
  private UserText personalStatement;
  private JobPreference preferences;
  private ProfileVisibility visibility;
  private BehaviorConsent behaviorConsent;
  private PublicProfileLink publicProfileLink;
  private Set<PublicField> publicFields;
  private List<Resume> resumes;
  private List<ProfileSuggestion> pendingSuggestions;
  private List<ParseDecision> parseDecisions;
  private boolean parseFailed;
  private List<SupplementaryDocument> supplementaryDocuments;
  private DeactivationInfo deactivation;
  private Instant nudgesDismissedAt;
  private Instant deletedAt;

  private JobSeeker(Snapshot s, long version) {
    super(s.id(), version);
    this.revision = version;
    this.accountStatus = s.accountStatus();
    this.name = s.name();
    this.contact = s.contact();
    this.gender = s.gender();
    this.preferredLanguage = s.preferredLanguage();
    this.onboardingLevel = s.onboardingLevel();
    this.registeredAt = s.registeredAt();
    this.educationEntries = List.copyOf(s.educationEntries());
    this.experienceEntries = List.copyOf(s.experienceEntries());
    this.skillEntries = List.copyOf(s.skillEntries());
    this.trainingEntries = List.copyOf(s.trainingEntries());
    this.recentSalary = s.recentSalary();
    this.currentAddress = s.currentAddress();
    this.permanentAddress = s.permanentAddress();
    this.socialLinks = List.copyOf(s.socialLinks());
    this.bio = s.bio();
    this.personalStatement = s.personalStatement();
    this.preferences = s.preferences() == null ? JobPreference.empty() : s.preferences();
    this.visibility = s.visibility();
    this.behaviorConsent = s.behaviorConsent();
    this.publicProfileLink = s.publicProfileLink();
    this.publicFields = Set.copyOf(s.publicFields());
    this.resumes = List.copyOf(s.resumes());
    this.pendingSuggestions = List.copyOf(s.pendingSuggestions());
    this.parseDecisions = List.copyOf(s.parseDecisions());
    this.parseFailed = s.parseFailed();
    this.supplementaryDocuments = List.copyOf(s.supplementaryDocuments());
    this.deactivation = s.deactivation();
    this.nudgesDismissedAt = s.nudgesDismissedAt();
    this.deletedAt = s.deletedAt();
  }

  /** Every field of the aggregate, for persistence (rehydration and mapping). */
  public record Snapshot(
      JobSeekerId id,
      AccountStatus accountStatus,
      PersonName name,
      ContactInfo contact,
      Gender gender,
      Language preferredLanguage,
      OnboardingLevel onboardingLevel,
      Instant registeredAt,
      List<EducationEntry> educationEntries,
      List<WorkExperienceEntry> experienceEntries,
      List<SkillEntry> skillEntries,
      List<TrainingEntry> trainingEntries,
      Money recentSalary,
      Address currentAddress,
      Address permanentAddress,
      List<SocialLink> socialLinks,
      UserText bio,
      UserText personalStatement,
      JobPreference preferences,
      ProfileVisibility visibility,
      BehaviorConsent behaviorConsent,
      PublicProfileLink publicProfileLink,
      Set<PublicField> publicFields,
      List<Resume> resumes,
      List<ProfileSuggestion> pendingSuggestions,
      List<ParseDecision> parseDecisions,
      boolean parseFailed,
      List<SupplementaryDocument> supplementaryDocuments,
      DeactivationInfo deactivation,
      Instant nudgesDismissedAt,
      Instant deletedAt) {}

  /** A new seeker after IAM provisioning (US-05): PENDING_ACTIVATION, LEVEL_1, PUBLIC. */
  public static JobSeeker register(
      JobSeekerId id,
      PersonName name,
      ContactInfo contact,
      Gender gender,
      Language preferredLanguage,
      Instant now) {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(contact, "contact");
    return new JobSeeker(
        new Snapshot(
            id,
            AccountStatus.PENDING_ACTIVATION,
            name,
            contact,
            gender,
            preferredLanguage,
            OnboardingLevel.LEVEL_1,
            now,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            null,
            null,
            null,
            List.of(),
            null,
            null,
            JobPreference.empty(),
            ProfileVisibility.PUBLIC,
            BehaviorConsent.notGiven(),
            null,
            DEFAULT_PUBLIC_FIELDS,
            List.of(),
            List.of(),
            List.of(),
            false,
            List.of(),
            null,
            null,
            null),
        0L);
  }

  /** Rehydrates a stored seeker. */
  public static JobSeeker restore(Snapshot snapshot, long version) {
    return new JobSeeker(snapshot, version);
  }

  /** The current state as a snapshot. */
  public Snapshot snapshot() {
    return new Snapshot(
        id(),
        accountStatus,
        name,
        contact,
        gender,
        preferredLanguage,
        onboardingLevel,
        registeredAt,
        educationEntries,
        experienceEntries,
        skillEntries,
        trainingEntries,
        recentSalary,
        currentAddress,
        permanentAddress,
        socialLinks,
        bio,
        personalStatement,
        preferences,
        visibility,
        behaviorConsent,
        publicProfileLink,
        publicFields,
        resumes,
        pendingSuggestions,
        parseDecisions,
        parseFailed,
        supplementaryDocuments,
        deactivation,
        nudgesDismissedAt,
        deletedAt);
  }

  private void touch() {
    revision++;
  }

  // ---------------------------------------------------------------- state guards

  private static final Set<AccountStatus> GONE =
      EnumSet.of(AccountStatus.DELETION_REQUESTED, AccountStatus.DELETED);

  /** PENDING → _NOT_ACTIVATED; DELETION_REQUESTED/DELETED → _INVALID_TRANSITION. */
  private Optional<Error> editable() {
    if (accountStatus == AccountStatus.PENDING_ACTIVATION) {
      return Optional.of(JobSeekerProfileErrors.notActivated());
    }
    if (GONE.contains(accountStatus)) {
      return Optional.of(JobSeekerProfileErrors.invalidTransition());
    }
    return Optional.empty();
  }

  private Optional<Error> activeOnly() {
    if (accountStatus == AccountStatus.PENDING_ACTIVATION) {
      return Optional.of(JobSeekerProfileErrors.notActivated());
    }
    if (accountStatus != AccountStatus.ACTIVE) {
      return Optional.of(JobSeekerProfileErrors.invalidTransition());
    }
    return Optional.empty();
  }

  /** Whether profile content may be changed (ACTIVE or DEACTIVATED). */
  public Result<Void> checkEditable() {
    return editable().<Result<Void>>map(Result::failure).orElseGet(Result::success);
  }

  // ---------------------------------------------------------------- lifecycle

  /** #45 SEEKER: PENDING → ACTIVE; ACTIVE and later states are a no-op. Returns whether it changed. */
  public boolean activate() {
    if (accountStatus != AccountStatus.PENDING_ACTIVATION) {
      return false;
    }
    accountStatus = AccountStatus.ACTIVE;
    touch();
    return true;
  }

  /** Self or admin deactivation (US-16 AC1, package §5.1.a). */
  public Result<Void> deactivate(String reason, boolean byAdmin, boolean confirmed, Instant now) {
    if (!confirmed) {
      return Result.failure(JobSeekerProfileErrors.notConfirmed());
    }
    if (byAdmin && (reason == null || reason.isBlank())) {
      return Result.failure(JobSeekerProfileErrors.reasonRequired());
    }
    if (reason != null && reason.length() > 500) {
      return Result.failure(JobSeekerProfileErrors.fieldInvalid());
    }
    if (accountStatus != AccountStatus.ACTIVE) {
      return Result.failure(JobSeekerProfileErrors.invalidTransition());
    }
    accountStatus = AccountStatus.DEACTIVATED;
    deactivation = new DeactivationInfo(reason == null ? null : reason.strip(), byAdmin, now);
    touch();
    return Result.success();
  }

  /** Self or admin reactivation; a self reactivation of an admin deactivation is refused. */
  public Result<Void> reactivate(boolean byAdmin) {
    if (accountStatus != AccountStatus.DEACTIVATED) {
      return Result.failure(JobSeekerProfileErrors.invalidTransition());
    }
    if (!byAdmin && deactivation != null && deactivation.byAdmin()) {
      return Result.failure(JobSeekerProfileErrors.adminDeactivated());
    }
    accountStatus = AccountStatus.ACTIVE;
    deactivation = null;
    touch();
    return Result.success();
  }

  /** US-52: ACTIVE or DEACTIVATED → DELETION_REQUESTED; the public link goes away. */
  public Result<Void> requestDeletion(boolean confirmed) {
    if (!confirmed) {
      return Result.failure(JobSeekerProfileErrors.notConfirmed());
    }
    if (accountStatus != AccountStatus.ACTIVE && accountStatus != AccountStatus.DEACTIVATED) {
      return Result.failure(JobSeekerProfileErrors.invalidTransition());
    }
    accountStatus = AccountStatus.DELETION_REQUESTED;
    publicProfileLink = null;
    touch();
    return Result.success();
  }

  /**
   * INV-15: removes every piece of personal data and sets DELETED. Idempotent: already DELETED is
   * a no-op returning {@code false}; any state other than DELETION_REQUESTED is refused.
   */
  public Result<Boolean> markDeleted(Instant now) {
    if (accountStatus == AccountStatus.DELETED) {
      return Result.success(false);
    }
    if (accountStatus != AccountStatus.DELETION_REQUESTED) {
      return Result.failure(JobSeekerProfileErrors.invalidTransition());
    }
    accountStatus = AccountStatus.DELETED;
    name = null;
    contact = null;
    gender = null;
    preferredLanguage = null;
    educationEntries = List.of();
    experienceEntries = List.of();
    skillEntries = List.of();
    trainingEntries = List.of();
    recentSalary = null;
    currentAddress = null;
    permanentAddress = null;
    socialLinks = List.of();
    bio = null;
    personalStatement = null;
    preferences = JobPreference.empty();
    behaviorConsent = BehaviorConsent.notGiven();
    publicProfileLink = null;
    publicFields = Set.of();
    resumes = List.of();
    pendingSuggestions = List.of();
    parseDecisions = List.of();
    parseFailed = false;
    supplementaryDocuments = List.of();
    deactivation = null;
    nudgesDismissedAt = null;
    deletedAt = now;
    touch();
    return Result.success(true);
  }

  /** Data export is allowed until the data is gone (US-16 AC4). */
  public Result<Void> checkExportable() {
    return switch (accountStatus) {
      case ACTIVE, DEACTIVATED, DELETION_REQUESTED -> Result.success();
      case PENDING_ACTIVATION, DELETED -> Result.failure(JobSeekerProfileErrors.invalidTransition());
    };
  }

  // ---------------------------------------------------------------- sections

  /** Replaces the PERSONAL section. */
  public Result<Void> changePersonal(PersonName newName, Gender newGender, Language language) {
    Optional<Error> e = editable();
    if (e.isPresent()) {
      return Result.failure(e.get());
    }
    name = Objects.requireNonNull(newName, "newName");
    if (newGender != null) {
      gender = newGender;
    }
    if (language != null) {
      preferredLanguage = language;
    }
    touch();
    return Result.success();
  }

  /** Replaces the EDUCATION entries. */
  public Result<Void> replaceEducation(List<EducationEntry> entries) {
    return edit(() -> educationEntries = List.copyOf(entries));
  }

  /** Replaces the EXPERIENCE entries. */
  public Result<Void> replaceExperience(List<WorkExperienceEntry> entries) {
    return edit(() -> experienceEntries = List.copyOf(entries));
  }

  /** Replaces the SKILLS entries (codes must be unique). */
  public Result<Void> replaceSkills(List<SkillEntry> entries) {
    Set<SkillCode> codes = new HashSet<>();
    for (SkillEntry s : entries) {
      if (!codes.add(s.skillCode())) {
        return Result.failure(JobSeekerProfileErrors.fieldInvalid());
      }
    }
    return edit(() -> skillEntries = List.copyOf(entries));
  }

  /** Replaces the TRAINING entries. */
  public Result<Void> replaceTraining(List<TrainingEntry> entries) {
    return edit(() -> trainingEntries = List.copyOf(entries));
  }

  /** Sets or clears the recent salary. */
  public Result<Void> changeRecentSalary(Money salary) {
    return edit(() -> recentSalary = salary);
  }

  /** Sets both addresses. */
  public Result<Void> changeAddresses(Address current, Address permanent) {
    return edit(
        () -> {
          currentAddress = current;
          permanentAddress = permanent;
        });
  }

  /** Replaces links, bio and personal statement. */
  public Result<Void> changeSocialAndBio(
      List<SocialLink> links, UserText newBio, UserText newStatement) {
    return edit(
        () -> {
          socialLinks = List.copyOf(links);
          bio = newBio;
          personalStatement = newStatement;
        });
  }

  private Result<Void> edit(Runnable change) {
    Optional<Error> e = editable();
    if (e.isPresent()) {
      return Result.failure(e.get());
    }
    change.run();
    touch();
    return Result.success();
  }

  /** Replaces the job preferences (US-14). */
  public Result<Void> setPreferences(JobPreference value) {
    Objects.requireNonNull(value, "value");
    if (value.salaryRange() != null && !value.salaryRange().isValid()) {
      return Result.failure(JobSeekerProfileErrors.invalidSalary());
    }
    return edit(() -> preferences = value);
  }

  /** The sections Level 2 still needs: EDUCATION, SKILLS, ADDRESSES (INV-02). */
  public List<ProfileSection> missingForLevel2() {
    List<ProfileSection> missing = new ArrayList<>();
    if (educationEntries.isEmpty()) {
      missing.add(ProfileSection.EDUCATION);
    }
    if (skillEntries.isEmpty()) {
      missing.add(ProfileSection.SKILLS);
    }
    if (currentAddress == null) {
      missing.add(ProfileSection.ADDRESSES);
    }
    return missing;
  }

  /** Completes the next onboarding level (INV-01, INV-02, INV-09). */
  public Result<Void> completeLevel(OnboardingLevel level) {
    Objects.requireNonNull(level, "level");
    Optional<Error> e = activeOnly();
    if (e.isPresent()) {
      return Result.failure(e.get());
    }
    if (level.number() != onboardingLevel.number() + 1) {
      return Result.failure(JobSeekerProfileErrors.levelOrder());
    }
    if (level == OnboardingLevel.LEVEL_2 && !missingForLevel2().isEmpty()) {
      return Result.failure(JobSeekerProfileErrors.level2Incomplete());
    }
    onboardingLevel = level;
    touch();
    return Result.success();
  }

  /** Level 2 reached and ACTIVE (INV-02). */
  public boolean eligibleForMatching() {
    return accountStatus == AccountStatus.ACTIVE
        && onboardingLevel.number() >= OnboardingLevel.LEVEL_2.number();
  }

  /** Hides completeness nudges. */
  public Result<Void> dismissNudges(Instant now) {
    return edit(() -> nudgesDismissedAt = now);
  }

  // ---------------------------------------------------------------- privacy

  /** PUBLIC/PRIVATE; PRIVATE removes the link (INV-05). Returns whether it changed. */
  public Result<Boolean> changeVisibility(ProfileVisibility value) {
    Objects.requireNonNull(value, "value");
    if (accountStatus != AccountStatus.ACTIVE) {
      return Result.failure(JobSeekerProfileErrors.invalidTransition());
    }
    if (visibility == value) {
      return Result.success(false);
    }
    visibility = value;
    if (value == ProfileVisibility.PRIVATE) {
      publicProfileLink = null;
    }
    touch();
    return Result.success(true);
  }

  /** Creates a new link token with the chosen fields (US-15). */
  public Result<PublicProfileLink> enablePublicLink(
      String token, Set<PublicField> fields, Instant now) {
    Optional<Error> e = activeOnly();
    if (e.isPresent()) {
      return Result.failure(e.get());
    }
    if (visibility != ProfileVisibility.PUBLIC) {
      return Result.failure(JobSeekerProfileErrors.publicLinkRequiresPublic());
    }
    publicProfileLink = new PublicProfileLink(token, now);
    publicFields = fields == null ? Set.of() : Set.copyOf(fields);
    touch();
    return Result.success(publicProfileLink);
  }

  /** Removes the link; idempotent. */
  public Result<Void> disablePublicLink() {
    if (GONE.contains(accountStatus)) {
      return Result.failure(JobSeekerProfileErrors.invalidTransition());
    }
    if (publicProfileLink != null) {
      publicProfileLink = null;
      touch();
    }
    return Result.success();
  }

  /** Whether the public page for this seeker may be shown. */
  public boolean publicPageVisible() {
    return accountStatus == AccountStatus.ACTIVE
        && visibility == ProfileVisibility.PUBLIC
        && publicProfileLink != null;
  }

  /** Whether employers can see the profile (INV-07). */
  public boolean visibleToEmployers() {
    return accountStatus == AccountStatus.ACTIVE && visibility == ProfileVisibility.PUBLIC;
  }

  /** Behaviour-tracking consent (INV-16). Returns whether it changed. */
  public Result<Boolean> changeBehaviorConsent(boolean given, Instant now) {
    if (GONE.contains(accountStatus)) {
      return Result.failure(JobSeekerProfileErrors.invalidTransition());
    }
    if (behaviorConsent.given() == given) {
      return Result.success(false);
    }
    behaviorConsent = new BehaviorConsent(given, now);
    touch();
    return Result.success(true);
  }

  // ---------------------------------------------------------------- resume

  /** Whether a CV or document may be uploaded now. */
  public Result<Void> checkCanUpload() {
    return checkEditable();
  }

  /** The new CV becomes current; suggestions and decisions of the old one go (INV-12). */
  public Result<Void> replaceResume(Resume resume) {
    Objects.requireNonNull(resume, "resume");
    return edit(
        () -> {
          List<Resume> next = new ArrayList<>();
          for (Resume r : resumes) {
            next.add(r.current() ? r.replaced() : r);
          }
          next.add(
              new Resume(
                  resume.id(), resume.documentId(), resume.fileType(), resume.uploadedAt(), true));
          resumes = List.copyOf(next);
          pendingSuggestions = List.of();
          parseDecisions = List.of();
          parseFailed = false;
        });
  }

  /** Whether parse results for this resume still apply (current resume, data not purged). */
  public boolean acceptsParseResultFor(ResumeId resumeId) {
    Resume current = currentResume();
    return !GONE.contains(accountStatus) && current != null && current.id().equals(resumeId);
  }

  /** Replaces the pending suggestions with a new parse of the current resume. */
  public boolean receiveSuggestions(ResumeId resumeId, List<ProfileSuggestion> suggestions) {
    if (!acceptsParseResultFor(resumeId)) {
      return false;
    }
    pendingSuggestions = List.copyOf(suggestions);
    parseFailed = false;
    touch();
    return true;
  }

  /** #11 for the current resume. */
  public boolean markParseFailed(ResumeId resumeId) {
    if (!acceptsParseResultFor(resumeId)) {
      return false;
    }
    parseFailed = true;
    touch();
    return true;
  }

  /**
   * Applies the seeker's decisions (US-11). {@code skillCodes} maps every accepted or corrected
   * SKILL suggestion to its validated code; other sections are only recorded.
   */
  public Result<Void> applySuggestionDecisions(
      Collection<UUID> accepted,
      Map<UUID, String> corrected,
      Collection<UUID> rejected,
      Function<String, Result<SkillCode>> skillValidator,
      IdGenerator ids,
      Instant now) {
    Optional<Error> e = editable();
    if (e.isPresent()) {
      return Result.failure(e.get());
    }
    Resume current = currentResume();
    Set<UUID> all = new LinkedHashSet<>(accepted);
    all.addAll(corrected.keySet());
    all.addAll(rejected);
    for (UUID id : all) {
      if (findSuggestion(id).isEmpty()) {
        return Result.failure(JobSeekerProfileErrors.suggestionNotFound());
      }
    }
    List<SkillEntry> newSkills = new ArrayList<>(skillEntries);
    Set<SkillCode> held = new HashSet<>();
    skillEntries.forEach(s -> held.add(s.skillCode()));
    List<ParseDecision> decisions = new ArrayList<>(parseDecisions);
    for (UUID id : all) {
      ProfileSuggestion s = findSuggestion(id).orElseThrow();
      ParseDecisionType type;
      String value = null;
      if (corrected.containsKey(id)) {
        type = ParseDecisionType.CORRECTED;
        value = corrected.get(id);
      } else if (accepted.contains(id)) {
        type = ParseDecisionType.ACCEPTED;
      } else {
        type = ParseDecisionType.REJECTED;
      }
      if (type != ParseDecisionType.REJECTED && "SKILL".equals(s.section())) {
        String raw = type == ParseDecisionType.CORRECTED ? value : s.normalizedValue();
        Result<SkillCode> code = skillValidator.apply(raw);
        if (!code.isSuccess()) {
          return Result.failure(code.error());
        }
        SkillCode c = code.value();
        if (held.add(c)) {
          newSkills.add(
              new SkillEntry(
                  SkillEntryId.newId(ids), c, SkillImportance.SECONDARY, SkillType.HARD, SkillSource.FROM_CV, false));
        }
      }
      decisions.removeIf(d -> d.fieldId().equals(id));
      decisions.add(new ParseDecision(id, current.id(), type, value, now));
    }
    skillEntries = List.copyOf(newSkills);
    parseDecisions = List.copyOf(decisions);
    pendingSuggestions =
        pendingSuggestions.stream().filter(s -> !all.contains(s.fieldId())).toList();
    touch();
    return Result.success();
  }

  private Optional<ProfileSuggestion> findSuggestion(UUID fieldId) {
    return pendingSuggestions.stream().filter(s -> s.fieldId().equals(fieldId)).findFirst();
  }

  // ---------------------------------------------------------------- documents

  /** Adds a supplementary document (US-18). */
  public Result<Void> addSupplementaryDocument(SupplementaryDocument document) {
    Objects.requireNonNull(document, "document");
    return edit(
        () -> {
          List<SupplementaryDocument> next = new ArrayList<>(supplementaryDocuments);
          next.add(document);
          supplementaryDocuments = List.copyOf(next);
        });
  }

  /** Renames a document; blank → _FIELD_INVALID, unknown → _DOCUMENT_NOT_FOUND. */
  public Result<Void> renameSupplementaryDocument(DocumentId documentId, String displayName) {
    if (displayName == null || displayName.isBlank() || displayName.strip().length() > 200) {
      return Result.failure(JobSeekerProfileErrors.fieldInvalid());
    }
    if (findDocument(documentId).isEmpty()) {
      return Result.failure(JobSeekerProfileErrors.documentNotFound());
    }
    return edit(
        () ->
            supplementaryDocuments =
                supplementaryDocuments.stream()
                    .map(
                        d ->
                            d.documentId().equals(documentId)
                                ? new SupplementaryDocument(
                                    d.documentId(), displayName.strip(), d.uploadedAt())
                                : d)
                    .toList());
  }

  /** Removes a document from the profile; unknown → _DOCUMENT_NOT_FOUND. */
  public Result<Void> removeSupplementaryDocument(DocumentId documentId) {
    if (findDocument(documentId).isEmpty()) {
      return Result.failure(JobSeekerProfileErrors.documentNotFound());
    }
    return edit(
        () ->
            supplementaryDocuments =
                supplementaryDocuments.stream()
                    .filter(d -> !d.documentId().equals(documentId))
                    .toList());
  }

  /** The document, if the seeker has it. */
  public Optional<SupplementaryDocument> findDocument(DocumentId documentId) {
    return supplementaryDocuments.stream()
        .filter(d -> d.documentId().equals(documentId))
        .findFirst();
  }

  // ---------------------------------------------------------------- taxonomy

  /** Flags held skills BC-02 retired (INV-03). Returns whether anything changed. */
  public boolean flagRetiredSkills(Set<SkillCode> retired) {
    if (accountStatus == AccountStatus.DELETED) {
      return false;
    }
    boolean changed = false;
    List<SkillEntry> next = new ArrayList<>();
    for (SkillEntry s : skillEntries) {
      if (!s.retiredFlag() && retired.contains(s.skillCode())) {
        next.add(s.retired());
        changed = true;
      } else {
        next.add(s);
      }
    }
    if (changed) {
      skillEntries = List.copyOf(next);
      touch();
    }
    return changed;
  }

  // ---------------------------------------------------------------- accessors

  /** Changes with every successful mutation; equals the stored version right after a load. */
  public long revision() {
    return revision;
  }

  public AccountStatus accountStatus() {
    return accountStatus;
  }

  public PersonName name() {
    return name;
  }

  public ContactInfo contact() {
    return contact;
  }

  public Gender gender() {
    return gender;
  }

  public Language preferredLanguage() {
    return preferredLanguage;
  }

  public OnboardingLevel onboardingLevel() {
    return onboardingLevel;
  }

  public Instant registeredAt() {
    return registeredAt;
  }

  public List<EducationEntry> educationEntries() {
    return educationEntries;
  }

  public List<WorkExperienceEntry> experienceEntries() {
    return experienceEntries;
  }

  public List<SkillEntry> skillEntries() {
    return skillEntries;
  }

  public List<TrainingEntry> trainingEntries() {
    return trainingEntries;
  }

  public Money recentSalary() {
    return recentSalary;
  }

  public Address currentAddress() {
    return currentAddress;
  }

  public Address permanentAddress() {
    return permanentAddress;
  }

  public List<SocialLink> socialLinks() {
    return socialLinks;
  }

  public UserText bio() {
    return bio;
  }

  public UserText personalStatement() {
    return personalStatement;
  }

  public JobPreference preferences() {
    return preferences;
  }

  public ProfileVisibility visibility() {
    return visibility;
  }

  public BehaviorConsent behaviorConsent() {
    return behaviorConsent;
  }

  public PublicProfileLink publicProfileLink() {
    return publicProfileLink;
  }

  public Set<PublicField> publicFields() {
    return publicFields;
  }

  public List<Resume> resumes() {
    return resumes;
  }

  /** The current CV, or {@code null}. */
  public Resume currentResume() {
    return resumes.stream().filter(Resume::current).findFirst().orElse(null);
  }

  public List<ProfileSuggestion> pendingSuggestions() {
    return pendingSuggestions;
  }

  public List<ParseDecision> parseDecisions() {
    return parseDecisions;
  }

  public boolean parseFailed() {
    return parseFailed;
  }

  public List<SupplementaryDocument> supplementaryDocuments() {
    return supplementaryDocuments;
  }

  public DeactivationInfo deactivation() {
    return deactivation;
  }

  public Instant nudgesDismissedAt() {
    return nudgesDismissedAt;
  }

  public Instant deletedAt() {
    return deletedAt;
  }
}
