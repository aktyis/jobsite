package org.jobsite.activitytracking.domain.policy;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.AccountKind;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.MappedActivity;
import org.jobsite.activitytracking.domain.model.SearchFilter;
import org.jobsite.activitytracking.domain.model.SignalCandidate;
import org.jobsite.activitytracking.domain.model.SignalType;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.activitytracking.domain.model.TargetRef;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * The event to activity table of package §5.4, pure. Returns empty where an event is not an
 * activity (a STAFF account activation, Q-BC10-P04).
 */
public final class ActivityMapping {

  private ActivityMapping() {}

  public static Optional<MappedActivity> map(SourceActivity source) {
    Objects.requireNonNull(source, "source");
    return switch (source) {
      case SourceActivity.SeekerRegistered e ->
          some(seeker(e.seeker(), ActivityType.SEEKER_REGISTERED, null, Map.of(), null));
      case SourceActivity.OnboardingLevelCompleted e ->
          some(
              seeker(
                  e.seeker(),
                  ActivityType.ONBOARDING_LEVEL_COMPLETED,
                  new TargetRef(TargetType.ONBOARDING_LEVEL, String.valueOf(e.level())),
                  Map.of("level", String.valueOf(e.level())),
                  null));
      case SourceActivity.SeekerReactivated e -> some(reactivated(e));
      case SourceActivity.EmployerRegistered e ->
          some(
              new MappedActivity(
                  ActivityActorType.EMPLOYER,
                  e.employer().value(),
                  null,
                  null,
                  ActivityType.EMPLOYER_REGISTERED,
                  null,
                  Map.of(),
                  null));
      case SourceActivity.JobPublished e -> some(published(e));
      case SourceActivity.JobSearched e -> some(searched(e));
      case SourceActivity.JobViewed e -> some(viewed(e));
      case SourceActivity.JobSaved e ->
          some(
              seeker(
                  e.seeker(),
                  ActivityType.JOB_SAVED,
                  job(e.job()),
                  Map.of(),
                  new SignalCandidate(e.seeker(), SignalType.SAVED, e.job())));
      case SourceActivity.SearchSaved e ->
          some(
              seeker(
                  e.seeker(),
                  ActivityType.SEARCH_SAVED,
                  new TargetRef(TargetType.SAVED_SEARCH, e.savedSearchId().toString()),
                  Map.of(),
                  null));
      case SourceActivity.MatchGenerated e ->
          some(
              new MappedActivity(
                  ActivityActorType.SYSTEM,
                  null,
                  null,
                  e.seeker().value(),
                  ActivityType.MATCH_GENERATED,
                  job(e.job()),
                  Map.of(),
                  null));
      case SourceActivity.ShortlistGenerated e ->
          some(
              new MappedActivity(
                  ActivityActorType.EMPLOYER,
                  e.employer().value(),
                  null,
                  null,
                  ActivityType.SHORTLIST_GENERATED,
                  job(e.job()),
                  Map.of(),
                  null));
      case SourceActivity.CandidateAddedToTalentPool e ->
          some(
              new MappedActivity(
                  ActivityActorType.EMPLOYER,
                  e.employer().value(),
                  null,
                  e.seeker().value(),
                  ActivityType.CANDIDATE_ADDED_TO_TALENT_POOL,
                  new TargetRef(TargetType.JOB_SEEKER, e.seeker().value().toString()),
                  Map.of(),
                  new SignalCandidate(e.seeker(), SignalType.ADDED_TO_POOL, null)));
      case SourceActivity.CandidateSearchPerformed e -> some(candidateSearched(e));
      case SourceActivity.PartnerOnboarded e ->
          some(
              new MappedActivity(
                  ActivityActorType.SYSTEM,
                  null,
                  null,
                  null,
                  ActivityType.PARTNER_ONBOARDED,
                  new TargetRef(TargetType.PARTNER, e.partner().value().toString()),
                  Map.of(),
                  null));
      case SourceActivity.JobApplied e ->
          some(
              seeker(
                  e.seeker(),
                  ActivityType.JOB_APPLIED,
                  job(e.job()),
                  Map.of(),
                  new SignalCandidate(e.seeker(), SignalType.APPLIED, e.job())));
      case SourceActivity.ApplicationStatusChanged e -> some(statusChanged(e));
      case SourceActivity.CandidateHired e ->
          some(
              new MappedActivity(
                  ActivityActorType.EMPLOYER,
                  null,
                  null,
                  e.seeker().value(),
                  ActivityType.CANDIDATE_HIRED,
                  job(e.job()),
                  Map.of(),
                  new SignalCandidate(e.seeker(), SignalType.HIRED, e.job())));
      case SourceActivity.AccountLocked e ->
          some(
              account(
                  e.userAccountId(),
                  e.actorType() == null ? ActivityActorType.SEEKER : e.actorType(),
                  ActivityType.ACCOUNT_LOCKED));
      case SourceActivity.UserAccountActivated e ->
          e.kind() == AccountKind.STAFF
              ? Optional.empty()
              : some(
                  account(
                      e.userAccountId(),
                      e.kind() == AccountKind.EMPLOYER
                          ? ActivityActorType.EMPLOYER
                          : ActivityActorType.SEEKER,
                      ActivityType.USER_ACCOUNT_ACTIVATED));
    };
  }

  private static Optional<MappedActivity> some(MappedActivity m) {
    return Optional.of(m);
  }

  private static TargetRef job(JobPostingId job) {
    return new TargetRef(TargetType.JOB_POSTING, job.value().toString());
  }

  private static MappedActivity seeker(
      JobSeekerId seeker,
      ActivityType type,
      TargetRef target,
      Map<String, String> details,
      SignalCandidate signal) {
    return new MappedActivity(
        ActivityActorType.SEEKER, seeker.value(), null, null, type, target, details, signal);
  }

  private static MappedActivity account(UUID id, ActivityActorType actor, ActivityType type) {
    return new MappedActivity(
        actor,
        id,
        null,
        null,
        type,
        new TargetRef(TargetType.USER_ACCOUNT, id.toString()),
        Map.of(),
        null);
  }

  private static MappedActivity reactivated(SourceActivity.SeekerReactivated e) {
    Map<String, String> details = Map.of("byAdmin", String.valueOf(e.byAdmin()));
    if (e.byAdmin()) {
      return new MappedActivity(
          ActivityActorType.SYSTEM,
          null,
          null,
          e.seeker().value(),
          ActivityType.SEEKER_REACTIVATED,
          null,
          details,
          null);
    }
    return seeker(e.seeker(), ActivityType.SEEKER_REACTIVATED, null, details, null);
  }

  private static MappedActivity published(SourceActivity.JobPublished e) {
    boolean system = e.employer() == null || e.fromPartner();
    return new MappedActivity(
        system ? ActivityActorType.SYSTEM : ActivityActorType.EMPLOYER,
        system ? null : e.employer().value(),
        null,
        null,
        ActivityType.JOB_PUBLISHED,
        job(e.job()),
        Map.of(),
        null);
  }

  private static MappedActivity searched(SourceActivity.JobSearched e) {
    Map<String, String> details = new TreeMap<>();
    details.put("resultCount", String.valueOf(e.resultCount()));
    SearchFilter f = e.filter();
    if (f != null) {
      String keywords = KeywordNormalizer.normalize(f.keywords());
      if (!keywords.isEmpty()) {
        details.put("keywords", keywords);
      }
      putCodes(details, "contractTypes", f.contractTypes());
      putCodes(details, "skills", f.skills());
      putCodes(details, "sectors", f.sectors());
      putCodes(details, "governorates", f.governorates());
      putCodes(details, "localities", f.localities());
      putCode(details, "educationLevel", f.educationLevel());
      putCode(details, "postedWithin", f.postedWithin());
    }
    SignalCandidate signal =
        e.searcher() == null ? null : new SignalCandidate(e.searcher(), SignalType.SEARCHED, null);
    return actorOf(
        e.searcher(), e.guestSessionId(), ActivityType.JOB_SEARCHED, null, details, signal);
  }

  private static MappedActivity viewed(SourceActivity.JobViewed e) {
    SignalCandidate signal =
        e.viewer() == null ? null : new SignalCandidate(e.viewer(), SignalType.VIEWED, e.job());
    return actorOf(
        e.viewer(), e.guestSessionId(), ActivityType.JOB_VIEWED, job(e.job()), Map.of(), signal);
  }

  private static MappedActivity actorOf(
      JobSeekerId seeker,
      String guestSessionId,
      ActivityType type,
      TargetRef target,
      Map<String, String> details,
      SignalCandidate signal) {
    if (seeker != null) {
      return seeker(seeker, type, target, details, signal);
    }
    return new MappedActivity(
        ActivityActorType.GUEST, null, guestSessionId, null, type, target, details, null);
  }

  private static MappedActivity candidateSearched(SourceActivity.CandidateSearchPerformed e) {
    Map<String, String> details = new TreeMap<>();
    details.put("resultCount", String.valueOf(e.resultCount()));
    putCodes(details, "skillCodes", e.skillCodes());
    return new MappedActivity(
        ActivityActorType.EMPLOYER,
        e.employer().value(),
        null,
        null,
        ActivityType.CANDIDATE_SEARCHED,
        e.job() == null ? null : job(e.job()),
        details,
        null);
  }

  private static MappedActivity statusChanged(SourceActivity.ApplicationStatusChanged e) {
    boolean shortlisted = "SHORTLISTED".equals(e.newStatus()) && e.seeker() != null;
    return new MappedActivity(
        ActivityActorType.EMPLOYER,
        e.employer().value(),
        null,
        e.seeker() == null ? null : e.seeker().value(),
        ActivityType.APPLICATION_STATUS_CHANGED,
        new TargetRef(TargetType.APPLICATION, e.applicationId().toString()),
        Map.of("newStatus", e.newStatus()),
        shortlisted ? new SignalCandidate(e.seeker(), SignalType.SHORTLISTED, e.job()) : null);
  }

  private static void putCode(Map<String, String> details, String key, String value) {
    if (value != null && !value.isBlank()) {
      details.put(key, value);
    }
  }

  private static void putCodes(Map<String, String> details, String key, Collection<String> values) {
    TreeSet<String> sorted = new TreeSet<>();
    for (String v : values) {
      if (v != null && !v.isBlank()) {
        sorted.add(v);
      }
    }
    if (!sorted.isEmpty()) {
      details.put(key, String.join(",", sorted));
    }
  }
}
