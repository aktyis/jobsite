package org.jobsite.jobseekerprofile.contracts.api;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * The confirmed profile of a seeker (package §9.3). Languages are not part of the model (G-XQ-28).
 *
 * @param jobSeekerId the seeker
 * @param accountStatus account status name
 * @param onboardingLevel completed onboarding level
 * @param eligibleForMatching Level 2 reached and ACTIVE
 * @param visibility {@code PUBLIC} or {@code PRIVATE}
 * @param education education entries
 * @param experience experience entries
 * @param skills skills
 * @param training training entries
 * @param currentLocation current location, may be {@code null}
 * @param permanentLocation permanent location, may be {@code null}
 * @param preferences job preferences, may be {@code null}
 * @param profileRevision aggregate version, used to detect stale reads
 * @param currentResumeDocumentId document of the current resume, may be {@code null} (XR-15)
 */
public record ConfirmedSeekerProfile(
    JobSeekerId jobSeekerId,
    String accountStatus,
    int onboardingLevel,
    boolean eligibleForMatching,
    String visibility,
    List<EducationDto> education,
    List<ExperienceDto> experience,
    List<SkillDto> skills,
    List<TrainingDto> training,
    LocationDto currentLocation,
    LocationDto permanentLocation,
    PreferencesDto preferences,
    long profileRevision,
    DocumentId currentResumeDocumentId) {}
