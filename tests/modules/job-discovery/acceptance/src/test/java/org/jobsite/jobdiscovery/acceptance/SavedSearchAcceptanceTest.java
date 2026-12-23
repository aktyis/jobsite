package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.crit;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.none;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.application.command.DeleteSavedSearch;
import org.jobsite.jobdiscovery.application.command.SaveSearch;
import org.jobsite.jobdiscovery.application.command.UpdateSavedSearch;
import org.jobsite.jobdiscovery.application.query.ListSavedSearches;
import org.jobsite.jobdiscovery.contracts.events.SearchSaved;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;
import org.jobsite.jobdiscovery.domain.model.SavedSearchView;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-12")
@DisplayName("BC-12 saved searches: save, list, edit, delete (slice S6)")
class SavedSearchAcceptanceTest {

  private JobDiscoveryHarness h;
  private JobSeekerId seeker;
  private SearchCriteria ramallahFullTime;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
    seeker = h.newSeeker();
    ramallahFullTime = crit().governorate("PS-RBH").contractTypes(ContractType.FULL_TIME).build();
  }

  private List<SavedSearchView> list(JobSeekerId owner) {
    return assertSuccess(h.bus.ask(new ListSavedSearches(owner)));
  }

  private Result<Void> update(
      JobSeekerId owner,
      SavedSearchId id,
      String name,
      SearchCriteria c,
      boolean alert,
      long version) {
    return h.bus.send(
        new UpdateSavedSearch(owner, id, name, c, alert, AlertDelivery.DIGEST, version));
  }

  @Test
  @DisplayName(
      "T-BC12-A13 / AC-BC12-26: a seeker saves the current search under a name; SearchSaved is"
          + " published once, the row and the percolator document are written")
  void saveSearch() {
    SavedSearchId id = h.saveSearchOk(seeker, "Accounting Ramallah", ramallahFullTime, true);

    List<SavedSearchView> views = list(seeker);
    assertThat(views).hasSize(1);
    SavedSearchView v = views.get(0);
    assertThat(v.id()).isEqualTo(id.value());
    assertThat(v.name()).isEqualTo("Accounting Ramallah");
    assertThat(v.criteria()).isEqualTo(ramallahFullTime);
    assertThat(v.alertEnabled()).isTrue();
    assertThat(v.alertDelivery()).isEqualTo(AlertDelivery.IMMEDIATE);
    assertThat(v.alertsSuspended()).isFalse();
    assertThat(v.createdAt()).isEqualTo(JobDiscoveryHarness.T0);
    assertThat(v.updatedAt()).isEqualTo(JobDiscoveryHarness.T0);
    assertThat(h.published(SearchSaved.class)).containsExactly(new SearchSaved(seeker, id.value()));
    assertThat(h.published(SearchSaved.class).get(0).aggregateId()).isEqualTo(seeker.toString());
    SavedSearchQueryDocument doc = h.percolator.doc(id);
    assertThat(doc.ownerId()).isEqualTo(seeker);
    assertThat(doc.alertEnabled()).isTrue();
    assertThat(doc.alertsSuspended()).isFalse();
    assertThat(h.seekerLock.timesLocked(seeker)).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T-BC12-A13 / INV-BC12-06: the name is unique per owner, case-insensitive and trimmed; another"
          + " owner may use it")
  void nameIsUniquePerOwner() {
    h.saveSearchOk(seeker, "Accounting Ramallah", ramallahFullTime, true);

    Result<SavedSearchId> same =
        h.saveSearch(seeker, "  accounting RAMALLAH ", ramallahFullTime, true);

    assertFailure(same, "JOB_DISCOVERY_SAVED_SEARCH_NAME_TAKEN", ErrorKind.CONFLICT);
    assertThat(list(seeker)).hasSize(1);
    assertThat(h.published(SearchSaved.class)).hasSize(1);
    assertThat(h.percolator.size()).isEqualTo(1);

    JobSeekerId other = h.newSeeker();
    assertSuccess(h.saveSearch(other, "Accounting Ramallah", ramallahFullTime, true));
    assertThat(list(other)).hasSize(1);
  }

  @Test
  @DisplayName(
      "INV-BC12-06 / INV-BC12-07: empty criteria, an unknown code and an invalid name are rejected and"
          + " store nothing")
  void validation() {
    assertFailure(
        h.saveSearch(seeker, "Empty", none(), true),
        "JOB_DISCOVERY_EMPTY_CRITERIA",
        ErrorKind.VALIDATION);
    assertFailure(
        h.saveSearch(seeker, "Unknown", crit().skills("NOPE").build(), true),
        "JOB_DISCOVERY_UNKNOWN_TAXONOMY_CODE",
        ErrorKind.VALIDATION);
    assertFailure(
        h.saveSearch(seeker, "Long", crit().keywords("a".repeat(201)).build(), true),
        "JOB_DISCOVERY_INVALID_CRITERIA",
        ErrorKind.VALIDATION);
    assertThat(h.saveSearch(seeker, "   ", ramallahFullTime, true).error().kind())
        .isEqualTo(ErrorKind.VALIDATION);
    assertThat(h.saveSearch(seeker, "n".repeat(101), ramallahFullTime, true).error().kind())
        .isEqualTo(ErrorKind.VALIDATION);

    assertThat(list(seeker)).isEmpty();
    assertThat(h.published(SearchSaved.class)).isEmpty();
    assertSuccess(h.saveSearch(seeker, "n".repeat(100), ramallahFullTime, true));
  }

  @Test
  @DisplayName(
      "AC-BC12-27: alerts can be on or off with IMMEDIATE or DIGEST delivery, per saved search")
  void alertSettings() {
    assertSuccess(
        h.bus.send(new SaveSearch(seeker, "Off", ramallahFullTime, false, AlertDelivery.DIGEST)));
    SavedSearchId on =
        assertSuccess(
            h.bus.send(new SaveSearch(seeker, "On", ramallahFullTime, true, AlertDelivery.DIGEST)));

    SavedSearchView off =
        list(seeker).stream().filter(v -> v.name().equals("Off")).findFirst().orElseThrow();
    SavedSearchView onView =
        list(seeker).stream().filter(v -> v.name().equals("On")).findFirst().orElseThrow();
    assertThat(off.alertEnabled()).isFalse();
    assertThat(off.alertDelivery()).isEqualTo(AlertDelivery.DIGEST);
    assertThat(onView.alertEnabled()).isTrue();
    assertThat(onView.alertDelivery()).isEqualTo(AlertDelivery.DIGEST);
    assertThat(h.percolator.doc(on).alertEnabled()).isTrue();

    assertSuccess(
        h.bus.send(
            new UpdateSavedSearch(
                seeker,
                on,
                "On",
                ramallahFullTime,
                false,
                AlertDelivery.IMMEDIATE,
                onView.version())));

    SavedSearchView after =
        list(seeker).stream().filter(v -> v.name().equals("On")).findFirst().orElseThrow();
    assertThat(after.alertEnabled()).isFalse();
    assertThat(after.alertDelivery()).isEqualTo(AlertDelivery.IMMEDIATE);
    assertThat(h.percolator.doc(on).alertEnabled()).isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC12-29: the owner edits a saved search with the current version; the version grows by one,"
          + " the percolator document is replaced and no SearchSaved is published")
  void ownerEdits() {
    SavedSearchId id = h.saveSearchOk(seeker, "Old name", ramallahFullTime, true);
    long version = list(seeker).get(0).version();
    h.clock.advance(Duration.ofMinutes(10));
    SearchCriteria changed = crit().governorate("PS-NBS").build();

    assertSuccess(update(seeker, id, "New name", changed, false, version));

    SavedSearchView v = list(seeker).get(0);
    assertThat(v.name()).isEqualTo("New name");
    assertThat(v.criteria()).isEqualTo(changed);
    assertThat(v.version()).isEqualTo(version + 1);
    assertThat(v.createdAt()).isEqualTo(JobDiscoveryHarness.T0);
    assertThat(v.updatedAt()).isEqualTo(h.clock.instant());
    assertThat(h.percolator.size()).isEqualTo(1);
    assertThat(h.percolator.doc(id).alertEnabled()).isFalse();
    assertThat(h.published(SearchSaved.class)).hasSize(1);
    assertSuccess(update(seeker, id, "New name", changed, false, version + 1));
  }

  @Test
  @DisplayName(
      "AC-BC12-29 / T-BC12-A13: an edit is rejected for another seeker (NOT_OWNER 403), an unknown id"
          + " (404), a stale version (409), a name already used by the owner (409), empty criteria")
  void editErrors() {
    SavedSearchId id = h.saveSearchOk(seeker, "Mine", ramallahFullTime, true);
    h.saveSearchOk(seeker, "Other of mine", crit().governorate("PS-NBS").build(), true);
    long version =
        list(seeker).stream()
            .filter(v -> v.id().equals(id.value()))
            .findFirst()
            .orElseThrow()
            .version();
    JobSeekerId stranger = h.newSeeker();

    assertFailure(
        update(stranger, id, "Mine", ramallahFullTime, true, version),
        "JOB_DISCOVERY_NOT_OWNER",
        ErrorKind.FORBIDDEN);
    assertFailure(
        update(seeker, new SavedSearchId(h.newJob().value()), "x", ramallahFullTime, true, 0),
        "JOB_DISCOVERY_SAVED_SEARCH_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        update(seeker, id, "Mine", ramallahFullTime, true, version + 5),
        "JOB_DISCOVERY_CONCURRENT_MODIFICATION",
        ErrorKind.CONFLICT);
    assertFailure(
        update(seeker, id, " OTHER of mine", ramallahFullTime, true, version),
        "JOB_DISCOVERY_SAVED_SEARCH_NAME_TAKEN",
        ErrorKind.CONFLICT);
    assertFailure(
        update(seeker, id, "Mine", none(), true, version),
        "JOB_DISCOVERY_EMPTY_CRITERIA",
        ErrorKind.VALIDATION);

    SavedSearchView unchanged =
        list(seeker).stream().filter(v -> v.id().equals(id.value())).findFirst().orElseThrow();
    assertThat(unchanged.name()).isEqualTo("Mine");
    assertThat(unchanged.version()).isEqualTo(version);
    assertSuccess(update(seeker, id, "mine", ramallahFullTime, true, version));
  }

  @Test
  @DisplayName(
      "AC-BC12-29: the owner deletes a saved search (row and percolator document go); another seeker"
          + " gets NOT_OWNER, an unknown id NOT_FOUND")
  void deleting() {
    SavedSearchId id = h.saveSearchOk(seeker, "Mine", ramallahFullTime, true);

    assertFailure(
        h.bus.send(new DeleteSavedSearch(h.newSeeker(), id)),
        "JOB_DISCOVERY_NOT_OWNER",
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.send(new DeleteSavedSearch(seeker, new SavedSearchId(h.newJob().value()))),
        "JOB_DISCOVERY_SAVED_SEARCH_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertThat(list(seeker)).hasSize(1);
    assertThat(h.percolator.size()).isEqualTo(1);

    assertSuccess(h.bus.send(new DeleteSavedSearch(seeker, id)));

    assertThat(list(seeker)).isEmpty();
    assertThat(h.percolator.size()).isZero();
  }

  @Test
  @DisplayName("INV-BC12-06: a seeker lists only their own saved searches")
  void listIsPerOwner() {
    h.saveSearchOk(seeker, "A", ramallahFullTime, true);
    JobSeekerId other = h.newSeeker();
    h.saveSearchOk(other, "B", ramallahFullTime, true);

    assertThat(list(seeker)).extracting(SavedSearchView::name).containsExactly("A");
    assertThat(list(other)).extracting(SavedSearchView::name).containsExactly("B");
    assertThat(list(h.newSeeker())).isEmpty();
  }

  @Test
  @DisplayName(
      "Q-BC12-P08: the percolator write is best effort; PostgreSQL stays the source of truth when the"
          + " index is down")
  void percolatorFailureDoesNotFailTheCommand() {
    h.percolator.failWrites(true);

    SavedSearchId id = h.saveSearchOk(seeker, "Mine", ramallahFullTime, true);
    long version = list(seeker).get(0).version();
    assertSuccess(update(seeker, id, "Renamed", ramallahFullTime, true, version));
    assertSuccess(h.bus.send(new DeleteSavedSearch(seeker, id)));

    assertThat(list(seeker)).isEmpty();
    assertThat(h.published(SearchSaved.class)).hasSize(1);
  }

  @Test
  @DisplayName("rule 8: update and delete take the seeker lock")
  void updateAndDeleteTakeTheLock() {
    SavedSearchId id = h.saveSearchOk(seeker, "Mine", ramallahFullTime, true);
    long version = list(seeker).get(0).version();

    assertSuccess(update(seeker, id, "Renamed", ramallahFullTime, true, version));
    assertSuccess(h.bus.send(new DeleteSavedSearch(seeker, id)));

    assertThat(h.seekerLock.timesLocked(seeker)).isEqualTo(3);
  }
}
