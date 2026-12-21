package org.jobsite.jobseekerprofile.application.query;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobseekerprofile.contracts.api.EducationDto;
import org.jobsite.jobseekerprofile.contracts.api.ExperienceDto;
import org.jobsite.jobseekerprofile.contracts.api.PreferencesDto;
import org.jobsite.jobseekerprofile.contracts.api.TrainingDto;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.model.SkillImportance;
import org.jobsite.jobseekerprofile.domain.model.SkillSource;
import org.jobsite.jobseekerprofile.domain.model.SkillType;

/** The owner's view of the profile (GetMyProfile). */
public record MyProfileDto(
    JobSeekerId jobSeekerId,
    AccountStatus accountStatus,
    OnboardingLevel onboardingLevel,
    ProfileVisibility visibility,
    String firstName,
    String lastName,
    String email,
    String mobile,
    Gender gender,
    Language preferredLanguage,
    Instant registeredAt,
    boolean behaviorConsentGiven,
    Instant behaviorConsentChangedAt,
    boolean eligibleForMatching,
    boolean publicLinkActive,
    String publicLinkToken,
    Set<PublicField> publicFields,
    List<EducationDto> education,
    List<ExperienceDto> experience,
    List<Skill> skills,
    List<TrainingDto> training,
    Salary recentSalary,
    AddressView currentAddress,
    AddressView permanentAddress,
    List<Link> socialLinks,
    String bio,
    String personalStatement,
    PreferencesDto preferences,
    CurrentResume currentResume,
    List<Suggestion> pendingSuggestions,
    boolean parseFailed,
    List<SupplementaryDocumentView> supplementaryDocuments) {

  /** A held skill. */
  public record Skill(
      String skillCode,
      SkillImportance importance,
      SkillType skillType,
      SkillSource source,
      boolean retired) {}

  /** Recent salary. */
  public record Salary(BigDecimal amount, String currency) {}

  /** An address. */
  public record AddressView(String governorate, String locality, String line) {}

  /** A social link. */
  public record Link(String label, String url) {}

  /** The current CV. */
  public record CurrentResume(
      ResumeId resumeId, DocumentId documentId, String fileType, Instant uploadedAt) {}

  /** A pending parse suggestion. */
  public record Suggestion(
      UUID fieldId,
      UUID parsedResumeId,
      String section,
      String rawValue,
      String normalizedValue,
      int confidence,
      boolean needsReview) {}

  /** A supplementary document. */
  public record SupplementaryDocumentView(
      DocumentId documentId, String displayName, Instant uploadedAt) {}
}
