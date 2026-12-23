package org.jobsite.jobseekerprofile.application.query;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.EducationDto;
import org.jobsite.jobseekerprofile.contracts.api.ExperienceDto;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAccountSummary;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.PreferencesDto;
import org.jobsite.jobseekerprofile.contracts.api.SkillDto;
import org.jobsite.jobseekerprofile.contracts.api.TrainingDto;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.domain.model.Address;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.jobseekerprofile.domain.model.Resume;
import org.jobsite.jobseekerprofile.domain.model.UserText;
import org.jobsite.jobseekerprofile.domain.model.deletion.DeletionContext;

/** Maps the aggregate to the read models. */
public final class ProfileViews {

  private ProfileViews() {}

  static List<EducationDto> education(JobSeeker s) {
    return s.educationEntries().stream()
        .map(e ->
            new EducationDto(
                e.id().value(),
                e.educationLevel(),
                e.fieldOfStudy(),
                e.institution(),
                e.startDate(),
                e.endDate()))
        .toList();
  }

  static List<ExperienceDto> experience(JobSeeker s) {
    return s.experienceEntries().stream()
        .map(e ->
            new ExperienceDto(
                e.id().value(),
                e.company(),
                e.occupation() == null ? null : e.occupation().value(),
                e.roleTitle(),
                e.from(),
                e.to()))
        .toList();
  }

  static List<SkillDto> skills(JobSeeker s) {
    return s.skillEntries().stream()
        .map(e ->
            new SkillDto(
                e.skillCode().value(),
                e.importance().name(),
                e.skillType().name(),
                e.source().name(),
                e.retiredFlag()))
        .toList();
  }

  static List<TrainingDto> training(JobSeeker s) {
    return s.trainingEntries().stream()
        .map(t ->
            new TrainingDto(
                t.id().value(),
                t.program() == null ? null : t.program().value(),
                t.title(),
                t.issuer(),
                t.date()))
        .toList();
  }

  static LocationDto location(Address a) {
    return a == null
        ? null
        : new LocationDto(a.location().governorateCode(), a.location().localityCode());
  }

  static MyProfileDto.AddressView address(Address a) {
    return a == null
        ? null
        : new MyProfileDto.AddressView(
            a.location().governorateCode(), a.location().localityCode(), a.line());
  }

  static List<MyProfileDto.Link> links(JobSeeker s) {
    return s.socialLinks().stream()
        .map(l -> new MyProfileDto.Link(l.label(), l.url().toString()))
        .toList();
  }

  static String text(UserText t) {
    return t == null ? null : t.text();
  }

  static PreferencesDto preferences(JobPreference p) {
    return new PreferencesDto(
        p.jobTypes().stream().map(Enum::name).sorted().toList(),
        p.industryCodes().stream().sorted().toList(),
        p.locations().stream()
            .map(l -> new LocationDto(l.governorateCode(), l.localityCode()))
            .sorted(Comparator.comparing(LocationDto::governorate))
            .toList(),
        p.salaryRange() == null ? null : p.salaryRange().min(),
        p.salaryRange() == null ? null : p.salaryRange().max(),
        p.salaryRange() == null || p.salaryRange().currency() == null
            ? null
            : p.salaryRange().currency().getCurrencyCode(),
        p.workArrangements().stream().map(Enum::name).sorted().toList());
  }

  /** The owner's full view. */
  public static MyProfileDto mine(JobSeeker s) {
    Resume r = s.currentResume();
    return new MyProfileDto(
        s.id(),
        s.accountStatus(),
        s.onboardingLevel(),
        s.visibility(),
        s.name() == null ? null : s.name().firstName(),
        s.name() == null ? null : s.name().lastName(),
        s.contact() == null ? null : s.contact().email().value(),
        s.contact() == null ? null : s.contact().mobile().e164(),
        s.gender(),
        s.preferredLanguage(),
        s.registeredAt(),
        s.behaviorConsent().given(),
        s.behaviorConsent().changedAt(),
        s.eligibleForMatching(),
        s.publicProfileLink() != null,
        s.publicProfileLink() == null ? null : s.publicProfileLink().token(),
        s.publicFields(),
        education(s),
        experience(s),
        s.skillEntries().stream()
            .map(e ->
                new MyProfileDto.Skill(
                    e.skillCode().value(),
                    e.importance(),
                    e.skillType(),
                    e.source(),
                    e.retiredFlag()))
            .toList(),
        training(s),
        s.recentSalary() == null
            ? null
            : new MyProfileDto.Salary(
                s.recentSalary().amount(), s.recentSalary().currency().getCurrencyCode()),
        address(s.currentAddress()),
        address(s.permanentAddress()),
        links(s),
        text(s.bio()),
        text(s.personalStatement()),
        preferences(s.preferences()),
        r == null
            ? null
            : new MyProfileDto.CurrentResume(
                r.id(), r.documentId(), r.fileType().name(), r.uploadedAt()),
        s.pendingSuggestions().stream()
            .map(p ->
                new MyProfileDto.Suggestion(
                    p.fieldId(),
                    p.parsedResumeId(),
                    p.section(),
                    p.rawValue(),
                    p.normalizedValue(),
                    p.confidence(),
                    p.needsReview()))
            .toList(),
        s.parseFailed(),
        s.supplementaryDocuments().stream()
            .map(d ->
                new MyProfileDto.SupplementaryDocumentView(
                    d.documentId(), d.displayName(), d.uploadedAt()))
            .toList());
  }

  private static <T> T shown(Set<PublicField> fields, PublicField f, T value) {
    return fields.contains(f) ? value : null;
  }

  private static <T> List<T> shownList(Set<PublicField> fields, PublicField f, List<T> value) {
    return fields.contains(f) ? value : List.of();
  }

  /** The public page with the chosen fields. */
  public static PublicProfileDto publicView(JobSeeker s) {
    Set<PublicField> f = s.publicFields();
    return new PublicProfileDto(
        shown(f, PublicField.NAME, s.name().firstName()),
        shown(f, PublicField.NAME, s.name().lastName()),
        shown(f, PublicField.EMAIL, s.contact().email().value()),
        shown(f, PublicField.MOBILE, s.contact().mobile().e164()),
        shownList(f, PublicField.EDUCATION, education(s)),
        shownList(f, PublicField.EXPERIENCE, experience(s)),
        shownList(f, PublicField.SKILLS, skills(s)),
        shownList(f, PublicField.TRAINING, training(s)),
        shown(f, PublicField.BIO, text(s.bio())),
        shown(f, PublicField.PERSONAL_STATEMENT, text(s.personalStatement())),
        shownList(f, PublicField.SOCIAL_LINKS, links(s)),
        shown(f, PublicField.LOCATION, location(s.currentAddress())));
  }

  /** The employer view with the same field visibility. */
  public static EmployerFacingProfileDto employerView(JobSeeker s) {
    PublicProfileDto p = publicView(s);
    return new EmployerFacingProfileDto(
        s.id(),
        p.firstName(),
        p.lastName(),
        p.email(),
        p.mobile(),
        p.education(),
        p.experience(),
        p.skills(),
        p.training(),
        p.bio(),
        p.personalStatement(),
        p.socialLinks(),
        p.location());
  }

  /** Confirmed data only, for BC-09 / BC-13 (package §9.3). */
  public static ConfirmedSeekerProfile confirmed(JobSeeker s) {
    Resume r = s.currentResume();
    return new ConfirmedSeekerProfile(
        s.id(),
        s.accountStatus().name(),
        s.onboardingLevel().number(),
        s.eligibleForMatching(),
        s.visibility().name(),
        education(s),
        experience(s),
        skills(s),
        training(s),
        location(s.currentAddress()),
        location(s.permanentAddress()),
        preferences(s.preferences()),
        s.revision(),
        r == null ? null : r.documentId());
  }

  /** Back-office summary. */
  public static JobSeekerAccountSummary summary(JobSeeker s) {
    return new JobSeekerAccountSummary(
        s.id(),
        s.name() == null ? null : s.name().firstName(),
        s.name() == null ? null : s.name().lastName(),
        s.accountStatus().name(),
        s.onboardingLevel().number(),
        s.registeredAt());
  }

  /** Domain contexts as contract contexts, in enum order. */
  public static Set<PurgeContext> contexts(Set<DeletionContext> contexts) {
    Set<PurgeContext> out = EnumSet.noneOf(PurgeContext.class);
    contexts.forEach(c -> out.add(PurgeContext.valueOf(c.name())));
    return out;
  }
}
