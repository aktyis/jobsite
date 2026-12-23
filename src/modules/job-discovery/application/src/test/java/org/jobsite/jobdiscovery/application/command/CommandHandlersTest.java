package org.jobsite.jobdiscovery.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.crit;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.keywords;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.none;
import static org.jobsite.jobdiscovery.application.testkit.Fixtures.posting;
import static org.jobsite.jobdiscovery.application.testkit.ResultAssertions.assertFailure;
import static org.jobsite.jobdiscovery.application.testkit.ResultAssertions.assertSuccess;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.application.testkit.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobdiscovery.contracts.events.SavedSearchMatched;
import org.jobsite.jobdiscovery.contracts.events.SearchSaved;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.ToggleResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CommandHandlersTest {

  private JobDiscoveryHarness h;
  private JobSeekerId seeker;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
    seeker = h.newSeeker();
  }

  private SearchCriteria crit1() {
    return crit().keywords("accountant").build();
  }

  // ---------------------------------------------------------------- toggle

  @Test
  void toggleUnknownOrHiddenJobIsNotAvailable() {
    assertFailure(h.toggle(seeker, h.newJob()), "JOB_DISCOVERY_JOB_NOT_AVAILABLE");
    JobPostingId paused = h.publish(posting(h.newJob()));
    h.paused(paused);
    assertFailure(h.toggle(seeker, paused), "JOB_DISCOVERY_JOB_NOT_AVAILABLE");
    assertThat(h.interestedLists.findById(seeker)).isEmpty();
  }

  @Test
  void toggleRemoveWorksEvenWhenJobIsGone() {
    JobPostingId job = h.publish(posting(h.newJob()));
    assertThat(assertSuccess(h.toggle(seeker, job))).isEqualTo(ToggleResult.ADDED);
    h.paused(job);
    assertThat(assertSuccess(h.toggle(seeker, job))).isEqualTo(ToggleResult.REMOVED);
    assertThat(h.published(JobSaved.class)).hasSize(1);
    assertThat(h.published(JobSaved.class).get(0)).isEqualTo(new JobSaved(seeker, job));
  }

  @Test
  void toggleIndexOutageIsSearchUnavailable() {
    JobPostingId job = h.publish(posting(h.newJob()));
    h.index.down(true);
    var r = h.toggle(seeker, job);
    assertFailure(r, "JOB_DISCOVERY_SEARCH_UNAVAILABLE");
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
  }

  @Test
  void toggleLocksSeekerAndRejectsPurged() {
    JobPostingId job = h.publish(posting(h.newJob()));
    assertSuccess(h.toggle(seeker, job));
    assertThat(h.seekerLock.timesLocked(seeker)).isEqualTo(1);
    h.purged.markPurged(seeker, JobDiscoveryHarness.T0);
    assertFailure(h.toggle(seeker, job), "JOB_DISCOVERY_NOT_FOUND");
  }

  // ---------------------------------------------------------------- save

  @Test
  void saveSearchStoresPublishesAndIndexes() {
    SavedSearchId id = h.saveSearchOk(seeker, "  My search  ", crit1(), true);
    SavedSearch s = h.savedSearches.findById(id).orElseThrow();
    assertThat(s.name().value()).isEqualTo("My search".strip());
    assertThat(s.alert().enabled()).isTrue();
    assertThat(s.alert().delivery()).isEqualTo(AlertDelivery.IMMEDIATE);
    assertThat(s.ownerId()).isEqualTo(seeker);
    assertThat(s.createdAt()).isEqualTo(JobDiscoveryHarness.T0);
    assertThat(h.published(SearchSaved.class)).containsExactly(new SearchSaved(seeker, id.value()));
    assertThat(h.percolator.doc(id)).isNotNull();
    assertThat(h.percolator.doc(id).alertEnabled()).isTrue();
    assertThat(h.percolator.doc(id).alertsSuspended()).isFalse();
  }

  @Test
  void saveSearchRejectsBadNameEmptyCriteriaAndDuplicates() {
    assertFailure(h.saveSearch(seeker, "  ", crit1(), true), "JOB_DISCOVERY_INVALID_NAME");
    assertFailure(
        h.saveSearch(seeker, "a".repeat(101), crit1(), true), "JOB_DISCOVERY_INVALID_NAME");
    assertSuccess(h.saveSearch(seeker, "a".repeat(100), crit1(), true));
    assertFailure(h.saveSearch(seeker, "ok", none(), true), "JOB_DISCOVERY_EMPTY_CRITERIA");
    assertSuccess(h.saveSearch(seeker, "Dup", crit1(), true));
    var r = h.saveSearch(seeker, " dup ", crit1(), true);
    assertFailure(r, "JOB_DISCOVERY_SAVED_SEARCH_NAME_TAKEN");
    assertThat(r.error().kind()).isEqualTo(ErrorKind.CONFLICT);
    assertSuccess(h.saveSearch(h.newSeeker(), "Dup", crit1(), true));
  }

  @Test
  void saveSearchValidatesCriteriaAndPurgedSeeker() {
    assertFailure(
        h.saveSearch(seeker, "x", keywords("a".repeat(201)), true),
        "JOB_DISCOVERY_INVALID_CRITERIA");
    assertSuccess(h.saveSearch(seeker, "x", keywords("a".repeat(200)), true));
    h.purged.markPurged(seeker, JobDiscoveryHarness.T0);
    assertFailure(h.saveSearch(seeker, "y", crit1(), true), "JOB_DISCOVERY_NOT_FOUND");
  }

  @Test
  void saveSearchSurvivesPercolatorWriteFailure() {
    h.percolator.failWrites(true);
    SavedSearchId id = h.saveSearchOk(seeker, "x", crit1(), true);
    assertThat(h.savedSearches.findById(id)).isPresent();
    assertThat(h.percolator.doc(id)).isNull();
  }

  @Test
  void saveSearchTakesSuspensionFromSeekerState() {
    h.deactivate(seeker);
    SavedSearchId id = h.saveSearchOk(seeker, "x", crit1(), true);
    assertThat(h.savedSearches.findById(id).orElseThrow().alertsSuspended()).isTrue();
    assertThat(h.percolator.doc(id).alertsSuspended()).isTrue();
  }

  // ---------------------------------------------------------------- update / delete

  private Result<Void> update(JobSeekerId owner, SavedSearchId id, String name, long version) {
    return h.bus.send(
        new UpdateSavedSearch(
            owner, id, name, keywords("bookkeeper"), false, AlertDelivery.DIGEST, version));
  }

  @Test
  void updateChangesFieldsBumpsVersionAndIndexes() {
    SavedSearchId id = h.saveSearchOk(seeker, "old", crit1(), true);
    h.clock.advance(java.time.Duration.ofMinutes(5));
    assertSuccess(update(seeker, id, "new", 0));
    SavedSearch s = h.savedSearches.findById(id).orElseThrow();
    assertThat(s.version()).isEqualTo(1);
    assertThat(s.name().value()).isEqualTo("new");
    assertThat(s.criteria().keywords()).isEqualTo("bookkeeper");
    assertThat(s.alert().enabled()).isFalse();
    assertThat(s.alert().delivery()).isEqualTo(AlertDelivery.DIGEST);
    assertThat(s.updatedAt())
        .isEqualTo(JobDiscoveryHarness.T0.plus(java.time.Duration.ofMinutes(5)));
    assertThat(h.percolator.doc(id).alertEnabled()).isFalse();
  }

  @Test
  void updateRejectsStaleVersionWrongOwnerUnknownAndBadInput() {
    SavedSearchId id = h.saveSearchOk(seeker, "old", crit1(), true);
    assertFailure(update(seeker, id, "new", 1), "JOB_DISCOVERY_CONCURRENT_MODIFICATION");
    assertFailure(update(seeker, id, "new", -1), "JOB_DISCOVERY_CONCURRENT_MODIFICATION");
    assertFailure(update(h.newSeeker(), id, "new", 0), "JOB_DISCOVERY_NOT_OWNER");
    assertFailure(
        update(seeker, new SavedSearchId(UUID.randomUUID()), "new", 0),
        "JOB_DISCOVERY_SAVED_SEARCH_NOT_FOUND");
    assertFailure(update(seeker, id, " ", 0), "JOB_DISCOVERY_INVALID_NAME");
    assertFailure(
        h.bus.send(
            new UpdateSavedSearch(seeker, id, "n", none(), true, AlertDelivery.IMMEDIATE, 0)),
        "JOB_DISCOVERY_EMPTY_CRITERIA");
    assertFailure(
        h.bus.send(
            new UpdateSavedSearch(
                seeker, id, "n", keywords("a".repeat(201)), true, AlertDelivery.IMMEDIATE, 0)),
        "JOB_DISCOVERY_INVALID_CRITERIA");
    assertThat(h.savedSearches.findById(id).orElseThrow().version()).isZero();
  }

  @Test
  void updateNameClashIsConflictButOwnNameIsFine() {
    SavedSearchId a = h.saveSearchOk(seeker, "A", crit1(), true);
    h.saveSearchOk(seeker, "B", crit1(), true);
    assertFailure(update(seeker, a, "b", 0), "JOB_DISCOVERY_SAVED_SEARCH_NAME_TAKEN");
    assertSuccess(update(seeker, a, "a", 0));
  }

  @Test
  void updateOfPurgedSeekerIsNotFound() {
    SavedSearchId id = h.saveSearchOk(seeker, "A", crit1(), true);
    h.purged.markPurged(seeker, JobDiscoveryHarness.T0);
    assertFailure(update(seeker, id, "n", 0), "JOB_DISCOVERY_NOT_FOUND");
  }

  @Test
  void deleteRemovesFromStoreAndIndex() {
    SavedSearchId id = h.saveSearchOk(seeker, "A", crit1(), true);
    assertFailure(h.bus.send(new DeleteSavedSearch(h.newSeeker(), id)), "JOB_DISCOVERY_NOT_OWNER");
    assertThat(h.savedSearches.findById(id)).isPresent();
    assertSuccess(h.bus.send(new DeleteSavedSearch(seeker, id)));
    assertThat(h.savedSearches.findById(id)).isEmpty();
    assertThat(h.percolator.doc(id)).isNull();
    assertFailure(
        h.bus.send(new DeleteSavedSearch(seeker, id)), "JOB_DISCOVERY_SAVED_SEARCH_NOT_FOUND");
    h.purged.markPurged(seeker, JobDiscoveryHarness.T0);
    assertFailure(h.bus.send(new DeleteSavedSearch(seeker, id)), "JOB_DISCOVERY_NOT_FOUND");
  }

  @Test
  void deleteSurvivesPercolatorFailure() {
    SavedSearchId id = h.saveSearchOk(seeker, "A", crit1(), true);
    h.percolator.failWrites(true);
    assertSuccess(h.bus.send(new DeleteSavedSearch(seeker, id)));
    assertThat(h.savedSearches.findById(id)).isEmpty();
  }

  // ---------------------------------------------------------------- record

  @Test
  void recordSearchedPublishesWithSeekerOrGuest() {
    UUID session = UUID.randomUUID();
    assertSuccess(
        h.bus.send(new RecordJobSearched(JobDiscoveryHarness.seekerViewer(seeker), crit1(), 7)));
    assertSuccess(
        h.bus.send(new RecordJobSearched(JobDiscoveryHarness.guest(session), crit1(), 0)));
    var events = h.published(JobSearched.class);
    assertThat(events).hasSize(2);
    assertThat(events.get(0).searcherId()).isEqualTo(seeker);
    assertThat(events.get(0).guestSessionId()).isNull();
    assertThat(events.get(0).resultCount()).isEqualTo(7);
    assertThat(events.get(0).criteria().keywords()).isEqualTo("accountant");
    assertThat(events.get(1).searcherId()).isNull();
    assertThat(events.get(1).guestSessionId()).isEqualTo(session);
  }

  @Test
  void recordViewedPublishesWithSeekerOrGuest() {
    JobPostingId job = h.newJob();
    UUID session = UUID.randomUUID();
    assertSuccess(h.bus.send(new RecordJobViewed(JobDiscoveryHarness.seekerViewer(seeker), job)));
    assertSuccess(h.bus.send(new RecordJobViewed(JobDiscoveryHarness.guest(session), job)));
    assertThat(h.published(JobViewed.class))
        .containsExactly(new JobViewed(seeker, null, job), new JobViewed(null, session, job));
  }

  @Test
  void criteriaPayloadCarriesEveryField() {
    var c =
        crit()
            .keywords("k")
            .governorate("G1")
            .location("G2", "L2")
            .salary(100, 200)
            .contractTypes(org.jobsite.buildingblocks.sharedkernel.ContractType.FULL_TIME)
            .postedWithin(org.jobsite.jobdiscovery.domain.model.PostedWithin.LAST_7_DAYS)
            .deadlineBefore(java.time.LocalDate.parse("2027-01-01"))
            .skills("S1")
            .education("BACHELOR", 3)
            .trainings("T1")
            .experience(1, 4)
            .sectors("FIN")
            .build();
    assertSuccess(h.bus.send(new RecordJobSearched(JobDiscoveryHarness.guest(), c, 1)));
    var p = h.published(JobSearched.class).get(0).criteria();
    assertThat(p.keywords()).isEqualTo("k");
    assertThat(p.locations())
        .extracting(l -> l.governorate() + ":" + l.locality())
        .containsExactly("G1:null", "G2:L2");
    assertThat(p.salaryMin()).isEqualByComparingTo("100");
    assertThat(p.salaryMax()).isEqualByComparingTo("200");
    assertThat(p.contractTypes()).containsExactly("FULL_TIME");
    assertThat(p.postedWithin()).isEqualTo("LAST_7_DAYS");
    assertThat(p.deadlineBefore()).isEqualTo(java.time.LocalDate.parse("2027-01-01"));
    assertThat(p.skills()).containsExactly("S1");
    assertThat(p.educationLevel()).isEqualTo("BACHELOR");
    assertThat(p.trainings()).containsExactly("T1");
    assertThat(p.experienceMinYears()).isEqualTo(1);
    assertThat(p.experienceMaxYears()).isEqualTo(4);
    assertThat(p.sectors()).containsExactly("FIN");
  }

  // ---------------------------------------------------------------- match

  @Test
  void matchEmitsOncePerSearchAndNeverTwice() {
    SavedSearchId id = h.saveSearchOk(seeker, "A", keywords("accountant"), true);
    JobPostingId job = h.publish(posting(h.newJob()).title("Accountant"));
    assertThat(h.published(SavedSearchMatched.class))
        .containsExactly(new SavedSearchMatched(seeker, id.value(), job, "IMMEDIATE"));
    assertThat(assertSuccess(h.bus.send(new MatchSavedSearches(job)))).isZero();
    assertThat(h.published(SavedSearchMatched.class)).hasSize(1);
  }

  @Test
  void matchSkipsDisabledSuspendedPurgedAndHiddenListings() {
    h.saveSearchOk(seeker, "off", keywords("accountant"), false);
    JobSeekerId other = h.newSeeker();
    h.saveSearchOk(other, "susp", keywords("accountant"), true);
    h.deactivate(other);
    JobSeekerId gone = h.newSeeker();
    h.saveSearchOk(gone, "gone", keywords("accountant"), true);
    h.purged.markPurged(gone, JobDiscoveryHarness.T0);
    h.publish(posting(h.newJob()).title("Accountant"));
    assertThat(h.published(SavedSearchMatched.class)).isEmpty();
    JobPostingId hidden = h.publish(posting(h.newJob()).title("Accountant").visibility("PRIVATE"));
    assertThat(assertSuccess(h.bus.send(new MatchSavedSearches(hidden)))).isZero();
    assertThat(assertSuccess(h.bus.send(new MatchSavedSearches(h.newJob())))).isZero();
  }

  @Test
  void matchCapsAlertsPerJob() {
    var small =
        new JobDiscoveryHarness(
            new org.jobsite.jobdiscovery.application.JobDiscoverySettings(
                200, 50, java.time.Duration.ofMinutes(15), 2));
    for (int i = 0; i < 3; i++) {
      small.saveSearchOk(small.newSeeker(), "s", keywords("accountant"), true);
    }
    small.publish(posting(small.newJob()).title("Accountant"));
    assertThat(small.published(SavedSearchMatched.class)).hasSize(2);
  }

  @Test
  void matchIndexOutageIsUnavailable() {
    JobPostingId job = h.publish(posting(h.newJob()));
    h.index.down(true);
    var r = h.bus.send(new MatchSavedSearches(job));
    assertFailure(r, "JOB_DISCOVERY_INDEX_UNAVAILABLE");
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
  }

  // ---------------------------------------------------------------- purge / alert state

  @Test
  void purgeRemovesEverythingAndMarksPurged() {
    JobPostingId job = h.publish(posting(h.newJob()));
    assertSuccess(h.toggle(seeker, job));
    SavedSearchId id = h.saveSearchOk(seeker, "A", crit1(), true);
    h.deactivate(seeker);
    assertSuccess(h.bus.send(new PurgeSeekerData(seeker)));
    assertThat(h.interestedLists.findById(seeker)).isEmpty();
    assertThat(h.savedSearches.findById(id)).isEmpty();
    assertThat(h.percolator.doc(id)).isNull();
    assertThat(h.alertStates.findById(seeker)).isEmpty();
    assertThat(h.purged.isPurged(seeker)).isTrue();
    assertThat(h.seekerLock.timesLocked(seeker)).isPositive();
    assertSuccess(h.bus.send(new PurgeSeekerData(seeker)));
  }

  @Test
  void purgeIndexOutageForSeekerWithSavedSearchesIsUnavailableAndRolledBack() {
    JobPostingId job = h.publish(posting(h.newJob()));
    assertSuccess(h.toggle(seeker, job));
    h.saveSearchOk(seeker, "A", crit1(), true);
    h.percolator.failDeleteByOwner(true);
    var r = h.purge(seeker);
    assertFailure(r, "JOB_DISCOVERY_INDEX_UNAVAILABLE");
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(h.interestedLists.findById(seeker)).isPresent();
    assertThat(h.savedSearches.findByOwner(seeker)).hasSize(1);
    assertThat(h.purged.isPurged(seeker)).isFalse();
  }

  @Test
  void purgeNeverTouchesTheIndexForSeekersWithoutSavedSearchesOrTombstoned() {
    JobPostingId job = h.publish(posting(h.newJob()));
    assertSuccess(h.toggle(seeker, job));
    h.percolator.failDeleteByOwner(true);
    assertSuccess(h.bus.send(new PurgeSeekerData(seeker)));
    assertThat(h.purged.isPurged(seeker)).isTrue();
    assertThat(h.interestedLists.findById(seeker)).isEmpty();
    assertSuccess(h.bus.send(new PurgeSeekerData(seeker)));
    assertSuccess(h.bus.send(new PurgeSeekerData(h.newSeeker())));
    assertThat(h.percolator.calls()).doesNotContain("deleteByOwner");
  }

  @Test
  void purgeDeletesTheIndexLastAndSweepsAgainAfterCommit() {
    SavedSearchId id = h.saveSearchOk(seeker, "A", crit1(), true);
    java.util.List<String> order = new java.util.ArrayList<>();
    var real = h.percolator;
    var index =
        (org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex)
            java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex.class},
                (proxy, m, args) -> {
                  if (m.getName().startsWith("deleteByOwner")) {
                    order.add(
                        m.getName()
                            + (h.purged.isPurged(seeker) ? ":tombstoned" : ":open")
                            + (h.savedSearches.existsByOwner(seeker) ? ":rows" : ":norows"));
                  }
                  try {
                    return m.invoke(real, args);
                  } catch (java.lang.reflect.InvocationTargetException e) {
                    throw e.getCause();
                  }
                });
    var handler =
        new PurgeSeekerDataHandler(
            h.interestedLists,
            h.savedSearches,
            h.matches,
            h.alertStates,
            h.purged,
            index,
            h.seekerLock,
            h.clock);
    assertSuccess(handler.handle(new PurgeSeekerData(seeker)));
    assertThat(order)
        .containsExactly(
            "deleteByOwner:tombstoned:norows", "deleteByOwnerAfterCommit:tombstoned:norows");
    assertThat(h.percolator.doc(id)).isNull();
  }

  @Test
  void suspendAndResumeFollowTheEventClock() {
    SavedSearchId id = h.saveSearchOk(seeker, "A", crit1(), true);
    var t1 = JobDiscoveryHarness.T0.plusSeconds(10);
    var t2 = JobDiscoveryHarness.T0.plusSeconds(20);
    assertThat(assertSuccess(h.bus.send(new SuspendAlertsForSeeker(seeker, t2)))).isEqualTo(1);
    assertThat(h.savedSearches.findById(id).orElseThrow().alertsSuspended()).isTrue();
    assertThat(h.percolator.doc(id).alertsSuspended()).isTrue();
    assertThat(assertSuccess(h.bus.send(new ResumeAlertsForSeeker(seeker, t1)))).isZero();
    assertThat(h.savedSearches.findById(id).orElseThrow().alertsSuspended()).isTrue();
    assertThat(assertSuccess(h.bus.send(new SuspendAlertsForSeeker(seeker, t2.plusSeconds(1)))))
        .isZero();
    assertThat(assertSuccess(h.bus.send(new ResumeAlertsForSeeker(seeker, t2.plusSeconds(2)))))
        .isEqualTo(1);
    assertThat(h.savedSearches.findById(id).orElseThrow().alertsSuspended()).isFalse();
    assertThat(h.percolator.doc(id).alertsSuspended()).isFalse();
    h.purged.markPurged(seeker, t2);
    assertThat(assertSuccess(h.bus.send(new SuspendAlertsForSeeker(seeker, t2.plusSeconds(9)))))
        .isZero();
  }

  @Test
  void suspendSurvivesPercolatorFailure() {
    SavedSearchId id = h.saveSearchOk(seeker, "A", crit1(), true);
    h.percolator.failWrites(true);
    assertThat(
            assertSuccess(
                h.bus.send(
                    new SuspendAlertsForSeeker(seeker, JobDiscoveryHarness.T0.plusSeconds(1)))))
        .isEqualTo(1);
    assertThat(h.savedSearches.findById(id).orElseThrow().alertsSuspended()).isTrue();
  }
}
