package org.jobsite.activitytracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.jobsite.activitytracking.acceptance.support.RecordAssertions.assertRecord;
import static org.jobsite.activitytracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.activitytracking.acceptance.support.ActivityTrackingHarness;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobdiscovery.contracts.events.SearchCriteriaPayload;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 (SAGA) — {@code AccountDeletionRequested} (#8) -> seeker purge -> BC-04's {@code
 * SeekerDataPurged(ACT)} (#46): INV-BC10-03 (delete non-business, anonymise business, delete
 * consent, tombstone, ack), INV-BC10-10 (late activity dropped), INV-BC10-12, Q-BC10-P07.
 */
@Tag("BC-10")
class SeekerPurgeAcceptanceTest {

  private final ActivityTrackingHarness h = new ActivityTrackingHarness();

  private final JobSeekerId s = h.newSeeker();
  private final JobSeekerId other = h.newSeeker();
  private final EmployerId e = h.newEmployer();
  private final JobPostingId j = h.newJob();

  private static SearchCriteriaPayload nurse() {
    return new SearchCriteriaPayload(
        "nurse", null, null, null, null, null, null, null, null, null, null, null, null, null);
  }

  private EventEnvelope<AccountDeletionRequested> deletionRequested(JobSeekerId seeker) {
    return h.envelope(new AccountDeletionRequested(seeker, h.clock.instant()));
  }

  private List<ActivityRecord> involving(JobSeekerId seeker) {
    return h.all().stream()
        .filter(
            r -> seeker.value().equals(r.actorId()) || seeker.value().equals(r.subjectSeekerId()))
        .toList();
  }

  /** The package's A06 data: 3 views, 1 application, 1 pool addition, 1 match, consent. */
  private void seedSeekerActivity() {
    h.consent(s, true);
    for (int i = 0; i < 3; i++) {
      assertSuccess(h.deliver(new JobViewed(s, null, h.newJob())));
    }
    assertSuccess(h.deliver(new JobApplied(h.newId(), s, j, e)));
    assertSuccess(h.deliver(new CandidateAddedToTalentPool(h.newId(), e, s)));
    assertSuccess(h.deliver(new MatchGenerated("match-" + s, s, j, 90)));
  }

  @Test
  @DisplayName(
      "T-BC10-A06 AC-BC10-09 INV-BC10-03 records for S (3 JOB_VIEWED as actor, 1 JOB_APPLIED as actor, 1 CANDIDATE_ADDED_TO_TALENT_POOL and 1 MATCH_GENERATED as subject) + consent row; #8 for S: the 4 non-business records are deleted, the 2 business records anonymised (seeker ids removed, type, job target and time kept); consent deleted; tombstone written; one BC-04 SeekerDataPurged{S, ACT, purgedAt} published with causation = the #8 eventId")
  void purgeDeletesAndAnonymises() {
    seedSeekerActivity();
    Instant applied = h.only(ActivityType.JOB_APPLIED).occurredAt();
    h.clock.advance(Duration.ofHours(3));
    h.events.clear();
    EventEnvelope<AccountDeletionRequested> request = deletionRequested(s);

    assertSuccess(h.deliver(request));

    assertThat(h.records.ofType(ActivityType.JOB_VIEWED)).isEmpty();
    assertThat(h.records.ofType(ActivityType.CANDIDATE_ADDED_TO_TALENT_POOL)).isEmpty();
    ActivityRecord a = h.only(ActivityType.JOB_APPLIED);
    ActivityRecord m = h.only(ActivityType.MATCH_GENERATED);
    assertRecord(
        a,
        ActivityType.JOB_APPLIED,
        ActivityActorType.SEEKER,
        null,
        TargetType.JOB_POSTING,
        j.value().toString(),
        null);
    assertThat(a.anonymized()).isTrue();
    assertThat(a.occurredAt()).isEqualTo(applied);
    assertRecord(
        m,
        ActivityType.MATCH_GENERATED,
        ActivityActorType.SYSTEM,
        null,
        TargetType.JOB_POSTING,
        j.value().toString(),
        null);
    assertThat(m.anonymized()).isTrue();
    assertThat(involving(s)).isEmpty();
    assertThat(h.records.size()).isEqualTo(2);

    assertThat(h.consents.find(s)).isEmpty();
    assertThat(h.purged.find(s)).isPresent();
    assertThat(h.purged.find(s).get().purgedAt()).isEqualTo(h.clock.instant());
    assertThat(h.events.events())
        .containsExactly(new SeekerDataPurged(s, PurgeContext.ACT, h.clock.instant()));
    assertThat(h.events.published().get(0).context().causationId()).isEqualTo(request.eventId());
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC10-03 the purge touches only the seeker: another seeker's records and consent, an employer's EMPLOYER_REGISTERED and CANDIDATE_SEARCHED (INV-BC10-12) and the other seeker's signals stay as they were")
  void purgeLeavesOthersAlone() {
    seedSeekerActivity();
    h.consent(other, true);
    assertSuccess(h.deliver(new JobViewed(other, null, j)));
    assertSuccess(h.deliver(new JobApplied(h.newId(), other, j, e)));
    assertSuccess(h.deliver(new CandidateSearchPerformed(e, h.newAccount(), j, List.of("S1"), 5)));
    List<ActivityRecord> before =
        h.all().stream().filter(r -> involving(s).stream().noneMatch(x -> x.equals(r))).toList();
    h.events.clear();

    assertSuccess(h.deliver(deletionRequested(s)));

    assertThat(h.all()).hasSize(before.size() + 2);
    assertThat(h.all()).usingRecursiveFieldByFieldElementComparator().containsAll(before);
    assertThat(h.consents.find(other)).isPresent();
    assertThat(h.purged.find(other)).isEmpty();
    ActivityRecord search = h.only(ActivityType.CANDIDATE_SEARCHED);
    assertThat(search.anonymized()).isFalse();
    assertThat(search.actorId()).isEqualTo(e.value());
  }

  @Test
  @DisplayName(
      "AC-BC10-09 INV-BC10-03 G-XQ-12 JobSeekerId = UserAccountId: the seeker's own USER_ACCOUNT_ACTIVATED and ACCOUNT_LOCKED records (actorId = the account id, non-business) are deleted by the purge too")
  void accountRecordsAreMatchedThroughActorId() {
    UserAccountId account = new UserAccountId(s.value());
    assertSuccess(
        h.deliver(new UserAccountActivated(account, AccountType.SEEKER, h.clock.instant())));
    assertSuccess(h.deliver(new AccountLocked(account, h.clock.instant())));
    assertThat(h.records.size()).isEqualTo(2);

    assertSuccess(h.deliver(deletionRequested(s)));

    assertThat(h.records.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC10-A07 T-SAGA-AccountDeletion-16 AC-BC10-09 R-SAGA-2 S already purged; #8 again with a new eventId (BC-04 STALLED re-publish): Success, no record changed, no new tombstone, one more SeekerDataPurged(S, ACT); the same for a seeker this module has never seen")
  void repeatedDeletionRequestReAcks() {
    seedSeekerActivity();
    assertSuccess(h.deliver(deletionRequested(s)));
    List<ActivityRecord> afterFirst = h.all();
    int tombstones = h.purged.size();
    h.events.clear();
    h.clock.advance(Duration.ofMinutes(30));

    assertSuccess(h.deliver(deletionRequested(s)));

    assertThat(h.all())
        .usingRecursiveFieldByFieldElementComparator()
        .containsExactlyElementsOf(afterFirst);
    assertThat(h.purged.size()).isEqualTo(tombstones);
    assertThat(h.events.eventsOfType(SeekerDataPurged.class))
        .hasSize(1)
        .allSatisfy(p -> {
          assertThat(p.jobSeekerId()).isEqualTo(s);
          assertThat(p.context()).isEqualTo(PurgeContext.ACT);
        });
    assertThat(h.events.events()).hasSize(1);

    JobSeekerId unknown = h.newSeeker();
    h.events.clear();
    assertSuccess(h.deliver(deletionRequested(unknown)));

    assertThat(h.events.eventsOfType(SeekerDataPurged.class))
        .extracting(SeekerDataPurged::jobSeekerId, SeekerDataPurged::context)
        .containsExactly(tuple(unknown, PurgeContext.ACT));
    assertThat(h.purged.find(unknown)).isPresent();
  }

  @Test
  @DisplayName(
      "T-BC10-A08 INV-BC10-10 S purged; late JobViewed, JobSaved, JobSearched, JobApplied of S (and a #47 true): all Success, no record, no #37, the consent row is not recreated (Q-BC10-P08)")
  void lateEventsOfAPurgedSeekerAreDropped() {
    seedSeekerActivity();
    assertSuccess(h.deliver(deletionRequested(s)));
    int records = h.records.size();
    h.events.clear();

    assertSuccess(h.deliver(new JobViewed(s, null, j)));
    assertSuccess(h.deliver(new JobSaved(s, j)));
    assertSuccess(h.deliver(new JobSearched(s, null, nurse(), 3)));
    assertSuccess(h.deliver(new JobApplied(h.newId(), s, j, e)));
    assertSuccess(
        h.deliver(new BehaviorConsentChanged(s, true, h.clock.instant().plusSeconds(60))));

    assertThat(h.records.size()).isEqualTo(records);
    assertThat(involving(s)).isEmpty();
    assertThat(h.consents.find(s)).isEmpty();
    assertThat(h.signals()).isEmpty();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "Q-BC10-P07 an employer-side event about a purged seeker (subject): #17, #14, #41 and #42 for S after the purge are recorded in anonymised form (no subject, no seeker target, anonymized = true, employer actor and job target kept) and publish no #37")
  void subjectPurgedRecordsAnonymised() {
    seedSeekerActivity();
    assertSuccess(h.deliver(deletionRequested(s)));
    h.events.clear();
    UUID application = h.newId();

    assertSuccess(h.deliver(new CandidateAddedToTalentPool(h.newId(), e, s)));
    assertSuccess(h.deliver(new MatchGenerated("match-late-" + s, s, j, 50)));
    assertSuccess(
        h.deliver(new ApplicationStatusChanged(application, "SUBMITTED", "SHORTLISTED", s, j, e)));
    assertSuccess(h.deliver(new CandidateHired(application, s, j, h.clock.instant())));

    ActivityRecord pool = h.only(ActivityType.CANDIDATE_ADDED_TO_TALENT_POOL);
    assertRecord(
        pool,
        ActivityType.CANDIDATE_ADDED_TO_TALENT_POOL,
        ActivityActorType.EMPLOYER,
        e.value(),
        null,
        null,
        null);
    assertThat(pool.anonymized()).isTrue();
    ActivityRecord status = h.only(ActivityType.APPLICATION_STATUS_CHANGED);
    assertRecord(
        status,
        ActivityType.APPLICATION_STATUS_CHANGED,
        ActivityActorType.EMPLOYER,
        e.value(),
        TargetType.APPLICATION,
        application.toString(),
        null);
    ActivityRecord hired = h.only(ActivityType.CANDIDATE_HIRED);
    assertRecord(
        hired,
        ActivityType.CANDIDATE_HIRED,
        ActivityActorType.EMPLOYER,
        null,
        TargetType.JOB_POSTING,
        j.value().toString(),
        null);
    assertThat(involving(s)).isEmpty();
    assertThat(h.records.ofType(ActivityType.MATCH_GENERATED)).hasSize(2);
    assertThat(h.signals()).isEmpty();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-A12 AC-BC10-11 INV-BC10-12 one CANDIDATE_SEARCHED record, then #8 for any seeker: the search record is untouched (no seeker data, never matched by a purge), no #37")
  void candidateSearchSurvivesAnyPurge() {
    assertSuccess(
        h.deliver(new CandidateSearchPerformed(e, h.newAccount(), null, List.of("S1"), 5)));
    ActivityRecord before = h.only(ActivityType.CANDIDATE_SEARCHED);
    h.events.clear();

    assertSuccess(h.deliver(deletionRequested(s)));

    assertThat(h.records.ofType(ActivityType.CANDIDATE_SEARCHED)).hasSize(1);
    assertThat(h.only(ActivityType.CANDIDATE_SEARCHED))
        .usingRecursiveComparison()
        .isEqualTo(before);
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-A06 AC-BC10-10 the same #8 envelope delivered twice: the second delivery changes nothing and acknowledges again (the purge is idempotent per seeker)")
  void sameEnvelopeTwice() {
    seedSeekerActivity();
    EventEnvelope<AccountDeletionRequested> request = deletionRequested(s);

    assertSuccess(h.deliver(request));
    List<ActivityRecord> afterFirst = h.all();
    assertSuccess(h.deliver(request));

    assertThat(h.all())
        .usingRecursiveFieldByFieldElementComparator()
        .containsExactlyElementsOf(afterFirst);
    assertThat(h.purged.size()).isOne();
    assertThat(h.events.eventsOfType(SeekerDataPurged.class))
        .as("each delivery acknowledges (package 8.2: always re-acks)")
        .hasSize(2)
        .allSatisfy(p -> assertThat(p.jobSeekerId()).isEqualTo(s));
  }
}
