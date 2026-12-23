package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.crit;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.posting;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.acceptance.support.Fixtures.Posting;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.application.JobDiscoverySettings;
import org.jobsite.jobdiscovery.application.command.MatchSavedSearches;
import org.jobsite.jobdiscovery.application.command.ResumeAlertsForSeeker;
import org.jobsite.jobdiscovery.application.command.SaveSearch;
import org.jobsite.jobdiscovery.application.command.SuspendAlertsForSeeker;
import org.jobsite.jobdiscovery.application.query.ListSavedSearches;
import org.jobsite.jobdiscovery.contracts.events.SavedSearchMatched;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.PostedWithin;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;
import org.jobsite.jobdiscovery.domain.model.SavedSearchView;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-12")
@DisplayName("BC-12 new-job alerts #22 -> #33, suspension #9 / #48, #7 no-op (slice S7)")
class SavedSearchAlertsAcceptanceTest {

  private JobDiscoveryHarness h;
  private JobSeekerId seeker;
  private SearchCriteria ramallahFullTime;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
    seeker = h.newSeeker();
    ramallahFullTime = crit().governorate("PS-RBH").contractTypes(ContractType.FULL_TIME).build();
  }

  private Posting rbhFullTime() {
    return posting(h.newJob()).governorate("PS-RBH").contractType("FULL_TIME");
  }

  private List<SavedSearchView> views(JobSeekerId owner) {
    return assertSuccess(h.bus.ask(new ListSavedSearches(owner)));
  }

  @Test
  @DisplayName(
      "T-BC12-A14 / AC-BC12-28 / AC-BC12-38: a matching searchable job produces one SavedSearchMatched for"
          + " the saved search with alerts on, carrying delivery; none for alerts off or other jobs")
  void matchingJobEmitsOneAlert() {
    SavedSearchId on = h.saveSearchOk(seeker, "On", ramallahFullTime, true);
    h.saveSearchOk(seeker, "Off", ramallahFullTime, false);
    JobSeekerId other = h.newSeeker();
    SavedSearchId digest =
        assertSuccess(
            h.bus.send(
                new SaveSearch(other, "Digest", ramallahFullTime, true, AlertDelivery.DIGEST)));

    JobPostingId job = h.publish(rbhFullTime());
    h.publish(posting(h.newJob()).governorate("PS-NBS").contractType("FULL_TIME"));
    h.publish(rbhFullTime().visibility("PRIVATE"));

    List<SavedSearchMatched> alerts = h.published(SavedSearchMatched.class);
    assertThat(alerts)
        .containsExactlyInAnyOrder(
            new SavedSearchMatched(seeker, on.value(), job, "IMMEDIATE"),
            new SavedSearchMatched(other, digest.value(), job, "DIGEST"));
    assertThat(alerts.stream().map(SavedSearchMatched::aggregateId))
        .containsExactlyInAnyOrder(seeker.toString(), other.toString());
    assertThat(h.matches.size()).isEqualTo(2);
    assertThat(h.matches.has(on, job)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC12-A15 / INV-BC12-10: the same job published again (resume, new eventId) is upserted but never"
          + " alerts the same saved search twice")
  void exactlyOneAlertPerPair() {
    h.saveSearchOk(seeker, "On", ramallahFullTime, true);
    JobPostingId job = h.publish(rbhFullTime());

    assertSuccess(h.published(job));
    assertSuccess(h.published(job));

    assertThat(h.published(SavedSearchMatched.class)).hasSize(1);
    assertThat(h.matches.size()).isEqualTo(1);
    assertThat(h.index.findById(job)).isPresent();
  }

  @Test
  @DisplayName(
      "Q-BC12-P08 / package 7: the percolator only pre-filters; PostgreSQL decides: a stale document for a"
          + " search whose alerts are off, or one that no longer exists, emits nothing")
  void postgresIsAuthoritative() {
    SavedSearchId off = h.saveSearchOk(seeker, "Off", ramallahFullTime, false);
    SavedSearchQueryDocument offDoc = h.percolator.doc(off);
    h.percolator.inject(new SavedSearchQueryDocument(off, seeker, true, false, offDoc.query()));
    h.percolator.inject(
        new SavedSearchQueryDocument(
            new SavedSearchId(h.newJob().value()), seeker, true, false, offDoc.query()));

    h.publish(rbhFullTime());

    assertThat(h.published(SavedSearchMatched.class)).isEmpty();
    assertThat(h.matches.size()).isZero();
  }

  @Test
  @DisplayName(
      "Q-BC12-P11 / BC12-Q08: alerts match keywords literally without asking BC-09, and ignore postedWithin")
  void literalKeywordsAndNoPostedWithin() {
    SearchCriteria c =
        crit().keywords("accountant").postedWithin(PostedWithin.LAST_24_HOURS).build();
    h.saveSearchOk(seeker, "Literal", c, true);

    h.publish(posting(h.newJob()).title("Chef"));
    JobPostingId old =
        h.publish(
            posting(h.newJob())
                .title("Senior Accountant")
                .publishedAt(JobDiscoveryHarness.T0.minus(Duration.ofDays(5))));

    assertThat(h.published(SavedSearchMatched.class))
        .extracting(SavedSearchMatched::jobPostingId)
        .containsExactly(old);
    assertThat(h.understanding.asked()).isEmpty();
  }

  @Test
  @DisplayName(
      "Q-BC12-P11: at most alerts.max-per-job alerts are emitted for one job; MatchSavedSearches returns the count")
  void alertsPerJobAreCapped() {
    JobDiscoveryHarness capped =
        new JobDiscoveryHarness(new JobDiscoverySettings(200, 50, Duration.ofMinutes(15), 2));
    JobPostingId job =
        capped.publish(posting(capped.newJob()).governorate("PS-RBH").contractType("FULL_TIME"));
    for (int i = 0; i < 3; i++) {
      capped.saveSearchOk(capped.newSeeker(), "S" + i, ramallahFullTime, true);
    }
    capped.events.clear();

    Integer emitted = assertSuccess(capped.bus.send(new MatchSavedSearches(job)));

    assertThat(emitted).isEqualTo(2);
    assertThat(capped.published(SavedSearchMatched.class)).hasSize(2);
  }

  @Test
  @DisplayName("T-BC12-A14: MatchSavedSearches for a non-searchable or unknown job emits nothing")
  void nothingForNonSearchableJobs() {
    h.saveSearchOk(seeker, "On", ramallahFullTime, true);
    JobPostingId paused = h.publish(rbhFullTime());
    h.paused(paused);
    h.events.clear();

    assertThat(assertSuccess(h.bus.send(new MatchSavedSearches(paused)))).isZero();
    assertThat(assertSuccess(h.bus.send(new MatchSavedSearches(h.newJob())))).isZero();
    assertThat(h.published(SavedSearchMatched.class)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC12-A20 / AC-BC12-35 / INV-BC12-14: after #9 no alert is emitted for the seeker; the state, the"
          + " saved searches and the percolator documents are suspended")
  void deactivationSuspendsAlerts() {
    SavedSearchId id = h.saveSearchOk(seeker, "On", ramallahFullTime, true);

    assertSuccess(h.deactivate(seeker));
    h.publish(rbhFullTime());

    assertThat(h.published(SavedSearchMatched.class)).isEmpty();
    assertThat(h.alertStates.isSuspended(seeker)).isTrue();
    assertThat(views(seeker).get(0).alertsSuspended()).isTrue();
    assertThat(h.percolator.doc(id).alertsSuspended()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC12-A23 / AC-BC12-34 / INV-BC12-14: after #48 alerts resume for jobs published afterwards; a job"
          + " published while suspended is not back-filled")
  void reactivationResumesWithoutBackFill() {
    SavedSearchId id = h.saveSearchOk(seeker, "On", ramallahFullTime, true);
    assertSuccess(h.deactivate(seeker));
    JobPostingId whileSuspended = h.publish(rbhFullTime());
    h.clock.advance(Duration.ofHours(1));

    assertSuccess(h.reactivate(seeker));
    assertThat(h.published(SavedSearchMatched.class)).isEmpty();
    JobPostingId after = h.publish(rbhFullTime());

    assertThat(h.published(SavedSearchMatched.class))
        .containsExactly(new SavedSearchMatched(seeker, id.value(), after, "IMMEDIATE"));
    assertThat(h.matches.has(id, whileSuspended)).isFalse();
    assertThat(views(seeker).get(0).alertsSuspended()).isFalse();
    assertThat(h.percolator.doc(id).alertsSuspended()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC12-A24: a saved search made while the seeker is deactivated is stored suspended, and resumed by"
          + " #48")
  void savedWhileDeactivatedIsSuspended() {
    assertSuccess(h.deactivate(seeker));

    SavedSearchId id = h.saveSearchOk(seeker, "Late", ramallahFullTime, true);

    assertThat(views(seeker).get(0).alertsSuspended()).isTrue();
    assertThat(h.percolator.doc(id).alertsSuspended()).isTrue();

    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.reactivate(seeker));

    assertThat(views(seeker).get(0).alertsSuspended()).isFalse();
    assertThat(h.percolator.doc(id).alertsSuspended()).isFalse();
  }

  @Test
  @DisplayName("INV-BC12-14 / U16 level A: a #48 older than the last applied event is ignored")
  void olderStateEventIsIgnored() {
    h.saveSearchOk(seeker, "On", ramallahFullTime, true);
    h.clock.set(JobDiscoveryHarness.T0.plus(Duration.ofHours(2)));
    assertSuccess(h.deactivate(seeker));

    h.clock.set(JobDiscoveryHarness.T0.plus(Duration.ofHours(1)));
    assertSuccess(h.reactivate(seeker));
    assertThat(h.alertStates.isSuspended(seeker)).isTrue();
    assertThat(views(seeker).get(0).alertsSuspended()).isTrue();
    assertThat(h.alertStates.findById(seeker).orElseThrow().changedAt())
        .isEqualTo(JobDiscoveryHarness.T0.plus(Duration.ofHours(2)));

    h.clock.set(JobDiscoveryHarness.T0.plus(Duration.ofHours(3)));
    assertSuccess(h.reactivate(seeker));
    assertThat(h.alertStates.isSuspended(seeker)).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC12-I11 level A / package 5.4: suspending updates the state and all of the seeker's saved searches"
          + " together and returns how many; a repeat changes none")
  void suspendAndResumeCounts() {
    for (int i = 0; i < 3; i++) {
      h.saveSearchOk(seeker, "S" + i, ramallahFullTime, true);
    }
    JobSeekerId other = h.newSeeker();
    h.saveSearchOk(other, "Not mine", ramallahFullTime, true);

    assertThat(assertSuccess(h.bus.send(new SuspendAlertsForSeeker(seeker, h.clock.instant()))))
        .isEqualTo(3);
    assertThat(views(seeker)).allMatch(SavedSearchView::alertsSuspended);
    assertThat(views(other)).noneMatch(SavedSearchView::alertsSuspended);
    assertThat(h.alertStates.isSuspended(seeker)).isTrue();

    assertThat(
            assertSuccess(
                h.bus.send(new SuspendAlertsForSeeker(seeker, h.clock.instant().plusSeconds(60)))))
        .isZero();
    assertThat(
            assertSuccess(
                h.bus.send(new ResumeAlertsForSeeker(seeker, h.clock.instant().plusSeconds(120)))))
        .isEqualTo(3);
    assertThat(views(seeker)).noneMatch(SavedSearchView::alertsSuspended);
    assertThat(h.seekerLock.timesLocked(seeker)).isGreaterThanOrEqualTo(6);
  }

  @Test
  @DisplayName("T-BC12-A26 / AC-BC12-35: #7 changes nothing in BC-12 and is a Success")
  void visibilityChangeIsANoOp() {
    h.saveSearchOk(seeker, "On", ramallahFullTime, true);
    h.events.clear();
    int docs = h.percolator.size();

    assertSuccess(h.visibility(seeker, "PRIVATE"));

    assertThat(h.alertStates.size()).isZero();
    assertThat(views(seeker).get(0).alertsSuspended()).isFalse();
    assertThat(h.percolator.size()).isEqualTo(docs);
    assertThat(h.events.events()).isEmpty();
    assertThat(h.index.size()).isZero();
  }
}
