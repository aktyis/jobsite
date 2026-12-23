package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;

/**
 * Local projection of a seeker (package 5.0). Immutable: every change returns a copy. A profile is
 * replaced only by a higher version; preferences by a newer {@code occurredAt}.
 */
public record SeekerMatchingView(
    JobSeekerId jobSeekerId,
    SeekerMatchingProfile profile,
    int profileVersion,
    JobPreference preference,
    int preferenceRevision,
    Instant preferenceChangedAt,
    boolean visibleToEmployers,
    boolean active,
    boolean behaviorConsent,
    Instant consentChangedAt,
    Instant updatedAt) {

  public SeekerMatchingView {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(updatedAt, "updatedAt");
  }

  /** A seeker seen for the first time (no profile, no preferences, no consent, active). */
  public static SeekerMatchingView initial(JobSeekerId id, boolean defaultVisible, Instant now) {
    return new SeekerMatchingView(
        id, null, 0, null, 0, null, defaultVisible, true, false, null, now);
  }

  /**
   * The profile with the preference overlay (G-XQ-30): once a #6 was applied, salary and work
   * arrangements come from the preference and locations are profile and preference locations.
   */
  public ScoringInput seekerInput() {
    if (profile == null) {
      throw new IllegalStateException("no profile yet");
    }
    if (preferenceRevision <= 0 || preference == null) {
      return new ScoringInput(profile, profileVersion, preferenceRevision);
    }
    Set<Location> locations = new HashSet<>(profile.locations());
    locations.addAll(preference.locations());
    SeekerMatchingProfile overlaid =
        new SeekerMatchingProfile(
            profile.skills(),
            profile.educationLevel(),
            profile.trainingPrograms(),
            profile.experience(),
            locations,
            preference.salaryRange(),
            preference.workArrangements());
    return new ScoringInput(overlaid, profileVersion, preferenceRevision);
  }

  /** True when a new profile of {@code version} would replace the stored one. */
  public boolean isNewerProfile(int version) {
    return version > profileVersion;
  }

  public SeekerMatchingView withProfile(SeekerMatchingProfile p, int version, Instant now) {
    return new SeekerMatchingView(
        jobSeekerId,
        p,
        version,
        preference,
        preferenceRevision,
        preferenceChangedAt,
        visibleToEmployers,
        true,
        behaviorConsent,
        consentChangedAt,
        now);
  }

  /** True when a #6 occurring at {@code occurredAt} is newer than the last applied one. */
  public boolean acceptsPreferenceAt(Instant occurredAt) {
    return preferenceChangedAt == null || occurredAt.isAfter(preferenceChangedAt);
  }

  public SeekerMatchingView withPreference(JobPreference p, Instant occurredAt, Instant now) {
    return new SeekerMatchingView(
        jobSeekerId,
        profile,
        profileVersion,
        p,
        preferenceRevision + 1,
        occurredAt,
        visibleToEmployers,
        active,
        behaviorConsent,
        consentChangedAt,
        now);
  }

  public SeekerMatchingView withVisible(boolean visible, Instant now) {
    return new SeekerMatchingView(
        jobSeekerId,
        profile,
        profileVersion,
        preference,
        preferenceRevision,
        preferenceChangedAt,
        visible,
        active,
        behaviorConsent,
        consentChangedAt,
        now);
  }

  public SeekerMatchingView withActive(boolean isActive, Instant now) {
    return new SeekerMatchingView(
        jobSeekerId,
        profile,
        profileVersion,
        preference,
        preferenceRevision,
        preferenceChangedAt,
        visibleToEmployers,
        isActive,
        behaviorConsent,
        consentChangedAt,
        now);
  }

  /** True when a #47 changed at {@code changedAt} is newer than the last applied one. */
  public boolean acceptsConsentAt(Instant changedAt) {
    return consentChangedAt == null || changedAt.isAfter(consentChangedAt);
  }

  public SeekerMatchingView withBehaviorConsent(boolean consent, Instant changedAt, Instant now) {
    return new SeekerMatchingView(
        jobSeekerId,
        profile,
        profileVersion,
        preference,
        preferenceRevision,
        preferenceChangedAt,
        visibleToEmployers,
        active,
        consent,
        changedAt,
        now);
  }
}
