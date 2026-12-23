package org.jobsite.applicationtracking.integration.support;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.EducationDto;
import org.jobsite.jobseekerprofile.contracts.api.ExperienceDto;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.contracts.api.PreferencesDto;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;
import org.jobsite.jobseekerprofile.contracts.api.SkillDto;
import org.jobsite.jobseekerprofile.contracts.api.TrainingDto;

/** Fake of the BC-04 {@link SeekerProfileReader} contract; static state, see the BC-07 fake. */
public final class FakeUpstreamSeekerProfileReader implements SeekerProfileReader {

  /** A value of the fake profile that must show up in the stored snapshot body. */
  public static final String SKILL_MARKER = "JAVA-IT-MARKER";

  public static final String FIELD_MARKER = "field-of-study-IT-MARKER";

  private static final Map<JobSeekerId, ConfirmedSeekerProfile> PROFILES =
      new ConcurrentHashMap<>();
  private static final AtomicBoolean DOWN = new AtomicBoolean();

  public static void reset() {
    PROFILES.clear();
    DOWN.set(false);
  }

  public void put(ConfirmedSeekerProfile profile) {
    PROFILES.put(profile.jobSeekerId(), profile);
  }

  /** While true the reader throws, as the BC-04 facade does when its query fails (plan G1). */
  public void outage(boolean value) {
    DOWN.set(value);
  }

  /**
   * A confirmed profile with one entry in every section, the given account status, revision and CV
   * (null = none).
   */
  public static ConfirmedSeekerProfile profile(
      JobSeekerId seeker, String accountStatus, long revision, DocumentId resume) {
    return new ConfirmedSeekerProfile(
        seeker,
        accountStatus,
        3,
        true,
        "PUBLIC",
        List.of(
            new EducationDto(
                UUID.randomUUID(),
                "BACHELOR",
                FIELD_MARKER,
                "Some University",
                LocalDate.of(2015, 9, 1),
                LocalDate.of(2019, 6, 30))),
        List.of(
            new ExperienceDto(
                UUID.randomUUID(),
                "Some Company",
                "2512",
                "Developer",
                YearMonth.of(2019, 7),
                YearMonth.of(2024, 7))),
        List.of(new SkillDto(SKILL_MARKER, "REQUIRED", "TECHNICAL", "USER", false)),
        List.of(
            new TrainingDto(
                UUID.randomUUID(), "TRAIN-1", "A course", "An issuer", LocalDate.of(2020, 1, 1))),
        new LocationDto("RAMALLAH", "Al-Bireh"),
        new LocationDto("RAMALLAH", null),
        new PreferencesDto(
            List.of("FULL_TIME"),
            List.of("IT"),
            List.of(new LocationDto("NABLUS", null)),
            new BigDecimal("4000"),
            new BigDecimal("6000"),
            "ILS",
            List.of("ONSITE")),
        revision,
        resume);
  }

  @Override
  public Optional<ConfirmedSeekerProfile> findConfirmedProfile(JobSeekerId jobSeekerId) {
    if (DOWN.get()) {
      throw new IllegalStateException("BC-04 is down (test)");
    }
    return Optional.ofNullable(PROFILES.get(jobSeekerId));
  }

  @Override
  public List<ParseDecisionDto> findParseDecisions(JobSeekerId jobSeekerId, UUID resumeId) {
    return List.of();
  }
}
