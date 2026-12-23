package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.crit;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.posting;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertUnavailable;

import java.time.Duration;
import java.util.List;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.application.command.DeleteSavedSearch;
import org.jobsite.jobdiscovery.application.command.MatchSavedSearches;
import org.jobsite.jobdiscovery.application.command.PurgeSeekerData;
import org.jobsite.jobdiscovery.application.command.UpdateSavedSearch;
import org.jobsite.jobdiscovery.application.query.GetInterestedList;
import org.jobsite.jobdiscovery.application.query.ListSavedSearches;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.contracts.events.SavedSearchMatched;
import org.jobsite.jobdiscovery.contracts.events.SearchSaved;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-12")
@DisplayName("BC-12 seeker purge #8 -> #46(JD) and the purge guard (slice S8, SAGA-AD-7)")
class SeekerPurgeAcceptanceTest {

  private JobDiscoveryHarness h;
  private JobSeekerId seeker;
  private JobSeekerId bystander;
  private SearchCriteria criteria;
  private SavedSearchId mySearch;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
    seeker = h.newSeeker();
    bystander = h.newSeeker();
    criteria = crit().governorate("PS-RBH").contractTypes(ContractType.FULL_TIME).build();
  }

  /** Interested list, two saved searches, one match and an alert state for both seekers. */
  private void seedBothSeekers() {
    JobPostingId saved = h.publish(posting(h.newJob()));
    for (JobSeekerId s : List.of(seeker, bystander)) {
      assertSuccess(h.toggle(s, saved));
      SavedSearchId id = h.saveSearchOk(s, "First", criteria, true);
      h.saveSearchOk(s, "Second", crit().governorate("PS-NBS").build(), false);
      if (s.equals(seeker)) {
        mySearch = id;
      }
      assertSuccess(h.deactivate(s));
      h.clock.advance(Duration.ofSeconds(1));
      assertSuccess(h.reactivate(s));
    }
    h.clock.advance(Duration.ofMinutes(1));
    h.publish(posting(h.newJob()).governorate("PS-RBH").contractType("FULL_TIME"));
    assertThat(h.matches.countFor(seeker)).isEqualTo(1);
    assertThat(h.alertStates.has(seeker)).isTrue();
    h.events.clear();
    h.percolator.note("seeded");
  }

  private boolean holdsNothingOf(JobSeekerId s) {
    return !h.interestedLists.has(s)
        && h.savedSearches.findByOwner(s).isEmpty()
        && h.matches.countFor(s) == 0
        && !h.alertStates.has(s)
        && h.percolator.all().stream().noneMatch(d -> d.ownerId().equals(s));
  }

  @Test
  @DisplayName(
      "T-BC12-A19 / AC-BC12-32 / INV-BC12-12: #8 deletes the list, saved searches, matches, alert state and"
          + " percolator documents of the seeker, writes the tombstone and publishes one #46(JD)")
  void accountDeletionPurgesEverything() {
    seedBothSeekers();
    var request = h.deletionRequested(seeker);

    assertSuccess(h.deliver(JobDiscoveryHarness.ON_DELETION, request));

    assertThat(holdsNothingOf(seeker)).isTrue();
    assertThat(h.purged.isPurged(seeker)).isTrue();
    assertThat(h.seekerLock.timesLocked(seeker)).isGreaterThanOrEqualTo(1);
    List<SeekerDataPurged> acks = h.published(SeekerDataPurged.class);
    assertThat(acks).hasSize(1);
    assertThat(acks.get(0).jobSeekerId()).isEqualTo(seeker);
    assertThat(acks.get(0).context()).isEqualTo(PurgeContext.JD);
    assertThat(acks.get(0).purgedAt()).isEqualTo(h.clock.instant());
    assertThat(acks.get(0).aggregateId()).isEqualTo(seeker.value().toString());
    assertThat(h.events.published().get(0).context().causationId()).isEqualTo(request.eventId());
    assertThat(h.events.events()).hasSize(1);
    // the bystander is untouched
    assertThat(h.interestedLists.has(bystander)).isTrue();
    assertThat(h.savedSearches.findByOwner(bystander)).hasSize(2);
    assertThat(h.matches.countFor(bystander)).isEqualTo(1);
    assertThat(h.alertStates.has(bystander)).isTrue();
    assertThat(h.percolator.all()).hasSize(2);
    assertThat(h.purged.isPurged(bystander)).isFalse();
  }

  @Test
  @DisplayName(
      "INV-BC12-12: the percolator documents are deleted before SeekerDataPurged is published")
  void percolatorDocumentsGoBeforeTheAck() {
    seedBothSeekers();

    assertSuccess(h.purge(seeker));

    List<String> calls = h.percolator.calls();
    int seeded = calls.indexOf("seeded");
    assertThat(calls.subList(seeded + 1, calls.size()))
        .containsSubsequence("deleteByOwner", "publish:SeekerDataPurged");
  }

  @Test
  @DisplayName(
      "T-BC12-A32 / T-SAGA-AccountDeletion-15 / AC-BC12-40: an unknown seeker, and an already purged one with a"
          + " new eventId, are acknowledged again: Success and exactly one new #46 each, nothing else changes")
  void repeatedAndUnknownDeletionIsAcknowledged() {
    JobSeekerId unknown = h.newSeeker();

    assertSuccess(h.purge(unknown));
    assertThat(h.published(SeekerDataPurged.class)).hasSize(1);
    assertThat(h.purged.isPurged(unknown)).isTrue();

    assertSuccess(h.purge(unknown));
    assertThat(h.published(SeekerDataPurged.class)).hasSize(2);
    assertThat(h.published(SeekerDataPurged.class))
        .allMatch(e -> e.jobSeekerId().equals(unknown) && e.context() == PurgeContext.JD);
    assertThat(h.purged.size()).isEqualTo(1);
    assertThat(h.events.events()).hasSize(2);
    assertThat(h.interestedLists.size()).isZero();
    assertThat(h.savedSearches.size()).isZero();
    assertThat(h.alertStates.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC12-A19 / R10: the PurgeSeekerData command itself publishes nothing and can be repeated")
  void purgeCommandPublishesNothingAndRepeats() {
    seedBothSeekers();

    assertSuccess(h.bus.send(new PurgeSeekerData(seeker)));
    assertSuccess(h.bus.send(new PurgeSeekerData(seeker)));

    assertThat(h.events.events()).isEmpty();
    assertThat(holdsNothingOf(seeker)).isTrue();
    assertThat(h.purged.isPurged(seeker)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC12-A31 / T-SAGA-AccountDeletion-22 / AC-BC12-40: after the purge the seeker's commands fail with"
          + " JOB_DISCOVERY_NOT_FOUND and store nothing; a job matching the former saved search alerts nobody")
  void commandsAfterThePurgeAreNotFound() {
    seedBothSeekers();
    var formerDoc = h.percolator.doc(mySearch);
    assertSuccess(h.purge(seeker));
    JobPostingId job = h.publish(posting(h.newJob()).governorate("PS-NBS"));
    h.events.clear();

    assertFailure(h.toggle(seeker, job), "JOB_DISCOVERY_NOT_FOUND", ErrorKind.NOT_FOUND);
    assertFailure(
        h.saveSearch(seeker, "New", criteria, true),
        "JOB_DISCOVERY_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(
            new UpdateSavedSearch(
                seeker, mySearch, "x", criteria, true, AlertDelivery.IMMEDIATE, 0)),
        "JOB_DISCOVERY_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new DeleteSavedSearch(seeker, mySearch)),
        "JOB_DISCOVERY_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertThat(holdsNothingOf(seeker)).isTrue();
    assertThat(h.events.events()).isEmpty();

    h.percolator.inject(formerDoc);
    h.publish(posting(h.newJob()).governorate("PS-RBH").contractType("FULL_TIME"));
    assertThat(h.published(SavedSearchMatched.class))
        .extracting(SavedSearchMatched::jobSeekerId)
        .containsExactly(bystander);
  }

  @Test
  @DisplayName(
      "T-BC12-A33 / INV-BC12-15: late #9, #48 and #7 for a purged seeker are Success and re-create no alert state")
  void lateEventsChangeNothing() {
    assertSuccess(h.purge(seeker));
    h.events.clear();

    assertSuccess(h.deactivate(seeker));
    assertSuccess(h.reactivate(seeker));
    assertSuccess(h.visibility(seeker, "PRIVATE"));

    assertThat(h.alertStates.has(seeker)).isFalse();
    assertThat(h.alertStates.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC12-15 guard completeness: with the tombstone present and rows still around, no seeker command, no"
          + " seeker event and no match writes anything")
  void tombstoneBlocksEveryWriter() {
    seedBothSeekers();
    h.purged.markPurged(seeker, h.clock.instant());
    JobPostingId job =
        h.publish(posting(h.newJob()).governorate("PS-RBH").contractType("FULL_TIME"));
    assertThat(h.published(SavedSearchMatched.class))
        .extracting(SavedSearchMatched::jobSeekerId)
        .containsExactly(bystander);
    int searches = h.savedSearches.findByOwner(seeker).size();
    long matchesBefore = h.matches.countFor(seeker);
    h.events.clear();

    assertFailure(h.toggle(seeker, job), "JOB_DISCOVERY_NOT_FOUND", ErrorKind.NOT_FOUND);
    assertFailure(
        h.saveSearch(seeker, "Another", criteria, true),
        "JOB_DISCOVERY_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(
            new UpdateSavedSearch(
                seeker, mySearch, "x", criteria, true, AlertDelivery.IMMEDIATE, 0)),
        "JOB_DISCOVERY_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new DeleteSavedSearch(seeker, mySearch)),
        "JOB_DISCOVERY_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertSuccess(h.deactivate(seeker));
    assertSuccess(h.reactivate(seeker));
    assertSuccess(h.visibility(seeker, "PUBLIC"));
    h.alertStates.deleteBySeeker(seeker);
    assertSuccess(h.deactivate(seeker));
    assertThat(h.alertStates.has(seeker)).isFalse();
    assertThat(assertSuccess(h.bus.send(new MatchSavedSearches(job)))).isZero();

    assertThat(h.published(SavedSearchMatched.class)).isEmpty();
    assertThat(h.matches.countFor(seeker)).isEqualTo(matchesBefore);
    assertThat(h.savedSearches.findByOwner(seeker)).hasSize(searches);
    assertThat(h.published(JobSaved.class)).isEmpty();
    assertThat(h.published(SearchSaved.class)).isEmpty();
  }

  @Test
  @DisplayName("INV-BC12-15: a purged seeker's list and saved searches read as empty")
  void readsOfAPurgedSeekerAreEmpty() {
    seedBothSeekers();
    assertSuccess(h.purge(seeker));

    assertThat(assertSuccess(h.bus.ask(new GetInterestedList(seeker)))).isEmpty();
    assertThat(assertSuccess(h.bus.ask(new ListSavedSearches(seeker)))).isEmpty();
  }

  @Test
  @DisplayName(
      "R-SAGA-2 / K-47: when the #46 publisher fails the whole purge rolls back (rows, percolator, tombstone)"
          + " and a redelivery then succeeds")
  void publisherFailureRollsBackThePurge() {
    seedBothSeekers();
    h.publisher.failOn(SeekerDataPurged.class);

    assertThatThrownBy(() -> h.purge(seeker)).isInstanceOf(IllegalStateException.class);

    assertThat(h.purged.isPurged(seeker)).isFalse();
    assertThat(h.interestedLists.has(seeker)).isTrue();
    assertThat(h.savedSearches.findByOwner(seeker)).hasSize(2);
    assertThat(h.percolator.all().stream().filter(d -> d.ownerId().equals(seeker))).hasSize(2);
    assertThat(h.published(SeekerDataPurged.class)).isEmpty();

    h.publisher.heal();
    assertSuccess(h.purge(seeker));
    assertThat(holdsNothingOf(seeker)).isTrue();
    assertThat(h.published(SeekerDataPurged.class)).hasSize(1);
  }

  @Test
  @DisplayName(
      "Q-BC12-P07: when deleting the percolator documents fails the purge is UNAVAILABLE (inbox retry): nothing"
          + " is deleted, no tombstone, no #46")
  void percolatorFailureRollsBackThePurge() {
    seedBothSeekers();
    h.percolator.failDeleteByOwner(true);

    assertUnavailable(h.purge(seeker));

    assertThat(h.purged.isPurged(seeker)).isFalse();
    assertThat(h.savedSearches.findByOwner(seeker)).hasSize(2);
    assertThat(h.interestedLists.has(seeker)).isTrue();
    assertThat(h.matches.countFor(seeker)).isEqualTo(1);
    assertThat(h.published(SeekerDataPurged.class)).isEmpty();

    h.percolator.failDeleteByOwner(false);
    assertSuccess(h.purge(seeker));
    assertThat(holdsNothingOf(seeker)).isTrue();
  }
}
