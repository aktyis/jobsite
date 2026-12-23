package org.jobsite.jobdiscovery.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.application.command.PercolatorSync;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.AlertSetting;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchName;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.jobsite.jobdiscovery.domain.service.JobSearchQueryBuilder;
import org.junit.jupiter.api.Test;

class SavedSearchIndexReconcilerTest {

  private static final Instant T0 = Instant.parse("2026-12-23T09:00:00Z");

  /** Rows by id; a row can vanish between the page read and the re-read (a purge). */
  private static class Rows implements SavedSearchRepository {
    final Map<SavedSearchId, SavedSearch> rows = new HashMap<>();
    final List<SavedSearchId> vanishOnReread = new ArrayList<>();

    @Override
    public Optional<SavedSearch> findById(SavedSearchId id) {
      if (vanishOnReread.contains(id)) {
        rows.remove(id);
      }
      return Optional.ofNullable(rows.get(id));
    }

    @Override
    public List<SavedSearch> findByOwner(JobSeekerId owner) {
      return List.of();
    }

    @Override
    public boolean nameTaken(JobSeekerId owner, String normalizedName, SavedSearchId except) {
      return false;
    }

    @Override
    public void save(SavedSearch search) {}

    @Override
    public void delete(SavedSearchId id) {}

    @Override
    public int deleteByOwner(JobSeekerId owner) {
      return 0;
    }

    @Override
    public int setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended) {
      return 0;
    }

    @Override
    public List<SavedSearch> findPage(int offset, int limit) {
      List<SavedSearch> all =
          rows.values().stream().sorted(Comparator.comparing(s -> s.id().value())).toList();
      return all.subList(Math.min(offset, all.size()), Math.min(all.size(), offset + limit));
    }
  }

  private static final class Index implements SavedSearchQueryIndex {
    final Map<SavedSearchId, SavedSearchQueryDocument> docs = new HashMap<>();
    final Map<SavedSearchId, String> fingerprints = new HashMap<>();
    int upserts;
    int deletes;

    @Override
    public void upsert(SavedSearchQueryDocument doc) {
      upserts++;
      docs.put(doc.savedSearchId(), doc);
      fingerprints.put(doc.savedSearchId(), doc.fingerprint());
    }

    @Override
    public void delete(SavedSearchId id) {
      deletes++;
      docs.remove(id);
      fingerprints.remove(id);
    }

    @Override
    public int deleteByOwner(JobSeekerId owner) {
      return 0;
    }

    @Override
    public void setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended) {}

    @Override
    public List<SavedSearchId> percolate(JobListingDocument listing) {
      return List.of();
    }

    @Override
    public List<Stored> listAfter(SavedSearchId after, int limit) {
      return fingerprints.entrySet().stream()
          .filter(e -> after == null || e.getKey().value().compareTo(after.value()) > 0)
          .sorted(Comparator.comparing(e -> e.getKey().value()))
          .limit(limit)
          .map(e -> new Stored(e.getKey(), e.getValue()))
          .toList();
    }
  }

  private final Rows rows = new Rows();
  private final Index index = new Index();
  private final PercolatorSync sync =
      new PercolatorSync(index, new JobSearchQueryBuilder(Clock.fixed(T0, ZoneOffset.UTC)));
  private final SavedSearchIndexReconciler reconciler =
      new SavedSearchIndexReconciler(rows, index, sync, Duration.ofHours(1));

  private static SearchCriteria kw(String k) {
    return new SearchCriteria(k, null, null, null, null, null, null, null, null, null, null);
  }

  private SavedSearch search(int n, String keywords) {
    var s =
        SavedSearch.create(
                new SavedSearchId(new UUID(7L, n)),
                new JobSeekerId(new UUID(8L, n)),
                new SavedSearchName("s" + n),
                kw(keywords),
                new AlertSetting(true, AlertDelivery.IMMEDIATE),
                false,
                T0)
            .value();
    rows.rows.put(s.id(), s);
    return s;
  }

  @Test
  void writesMissingDocumentsOnceAndNothingWhenInSync() {
    search(1, "a");
    search(2, "b");
    reconciler.reconcile();
    assertThat(index.upserts).isEqualTo(2);
    reconciler.reconcile();
    assertThat(index.upserts).isEqualTo(2);
    assertThat(index.deletes).isZero();
  }

  @Test
  void rewritesOnlyTheDocumentThatDiffers() {
    SavedSearch a = search(1, "a");
    search(2, "b");
    reconciler.reconcile();
    var changed = a.update(a.name(), kw("z"), a.alert(), T0).value();
    rows.rows.put(changed.id(), changed);
    reconciler.reconcile();
    assertThat(index.upserts).isEqualTo(3);
  }

  @Test
  void deletesOrphans() {
    SavedSearch a = search(1, "a");
    reconciler.reconcile();
    rows.rows.remove(a.id());
    reconciler.reconcile();
    assertThat(index.docs).isEmpty();
    assertThat(index.deletes).isEqualTo(1);
  }

  @Test
  void aRowPurgedBetweenPageAndWriteIsNotWrittenBack() {
    SavedSearch a = search(1, "a");
    rows.vanishOnReread.add(a.id());
    reconciler.reconcile();
    assertThat(index.upserts).isZero();
    assertThat(index.docs).isEmpty();
  }

  @Test
  void pagesPastTheFirstPageOfTheIndexListing() {
    for (int i = 1; i <= 1100; i++) {
      search(i, "k" + i);
    }
    reconciler.reconcile();
    assertThat(index.upserts).isEqualTo(1100);
    reconciler.reconcile();
    assertThat(index.upserts).isEqualTo(1100);
    rows.rows.clear();
    reconciler.reconcile();
    assertThat(index.docs).isEmpty();
  }

  @Test
  void runOnceSwallowsFailuresAndLifecycleStartsAndStops() {
    var broken =
        new SavedSearchIndexReconciler(
            new Rows() {
              @Override
              public List<SavedSearch> findPage(int offset, int limit) {
                throw new IllegalStateException("db");
              }
            },
            index,
            sync,
            Duration.ofHours(1));
    broken.runOnce();
    assertThat(broken.isRunning()).isFalse();
    broken.start();
    broken.start();
    assertThat(broken.isRunning()).isTrue();
    broken.stop();
    assertThat(broken.isRunning()).isFalse();
  }
}
