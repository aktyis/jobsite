package org.jobsite.activitytracking.acceptance.support;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.events.EmployerRegistered;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobdiscovery.contracts.events.SearchCriteriaPayload;
import org.jobsite.jobdiscovery.contracts.events.SearchSaved;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;

/**
 * One envelope for each of the 19 events BC-10 maps to an activity (package §5.4), in the order of
 * the mapping table. With a consenting seeker {@code s}, exactly seven of them produce a signal
 * (#17, #29, #30, #31, #40, #41 SHORTLISTED, #42) and #14, #48, #52 never do (AC-BC10-04).
 */
public final class EverySourceEvent {

  /**
   * Signal sources among {@link #all}: SEARCHED, VIEWED, SAVED, ADDED_TO_POOL, APPLIED,
   * SHORTLISTED, HIRED.
   */
  public static final List<String> SIGNALS =
      List.of("SEARCHED", "VIEWED", "SAVED", "ADDED_TO_POOL", "APPLIED", "SHORTLISTED", "HIRED");

  private EverySourceEvent() {}

  public static List<EventEnvelope<?>> all(
      ActivityTrackingHarness h,
      JobSeekerId s,
      EmployerId e,
      JobPostingId j,
      UserAccountId recruiter,
      String organizationName) {
    SearchCriteriaPayload criteria =
        new SearchCriteriaPayload(
            "nurse", null, null, null, null, null, null, null, null, null, null, null, null, null);
    List<IntegrationEvent> events =
        List.of(
            new JobSeekerRegistered(s, Language.EN, h.clock.instant()),
            new OnboardingLevelCompleted(s, 2),
            new JobSeekerReactivated(s, false, h.clock.instant()),
            new EmployerRegistered(e, h.clock.instant()),
            new JobPublished(
                j, e, PostingSourceType.EMPLOYER, h.clock.instant(), LocalDate.parse("2027-12-31")),
            new JobSearched(s, null, criteria, 3),
            new JobViewed(s, null, j),
            new JobSaved(s, j),
            new SearchSaved(s, h.newId()),
            new MatchGenerated("match-" + s, s, j, 77),
            new ShortlistGenerated(h.newId(), j, e, 4),
            new CandidateAddedToTalentPool(h.newId(), e, s),
            new CandidateSearchPerformed(e, recruiter, j, List.of("S1", "S2"), 9),
            new PartnerOnboarded(new PartnerId(h.newId()), organizationName),
            new JobApplied(h.newId(), s, j, e),
            new ApplicationStatusChanged(h.newId(), "SUBMITTED", "SHORTLISTED", s, j, e),
            new CandidateHired(h.newId(), s, j, h.clock.instant()),
            new AccountLocked(h.newAccount(), h.clock.instant()),
            new UserAccountActivated(h.newAccount(), AccountType.SEEKER, h.clock.instant()));
    return events.stream().<EventEnvelope<?>>map(h::envelope).toList();
  }

  /** Kept for readers: the set of signal names above as a set. */
  public static Set<String> signalNames() {
    return Set.copyOf(SIGNALS);
  }
}
