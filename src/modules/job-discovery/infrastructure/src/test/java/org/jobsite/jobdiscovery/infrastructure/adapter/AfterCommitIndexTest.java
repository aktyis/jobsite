package org.jobsite.jobdiscovery.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.IndexQuerySpec;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;
import org.jobsite.jobdiscovery.domain.port.SavedSearchQueryIndex;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class AfterCommitIndexTest {

  private final List<String> log = new ArrayList<>();
  private boolean rowExists = true;

  private final SavedSearchQueryIndex raw =
      new SavedSearchQueryIndex() {
        @Override
        public void upsert(SavedSearchQueryDocument doc) {
          log.add("upsert");
        }

        @Override
        public void delete(SavedSearchId id) {
          log.add("delete");
        }

        @Override
        public int deleteByOwner(JobSeekerId owner) {
          log.add("deleteByOwner");
          return 1;
        }

        @Override
        public void setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended) {
          log.add("suspend");
        }

        @Override
        public List<SavedSearchId> percolate(JobListingDocument listing) {
          return List.of();
        }
      };

  private final SavedSearchRepository rows =
      new SavedSearchRepository() {
        @Override
        public Optional<SavedSearch> findById(SavedSearchId id) {
          return rowExists
              ? Optional.of(org.mockito.Mockito.mock(SavedSearch.class))
              : Optional.empty();
        }

        @Override
        public List<SavedSearch> findByOwner(JobSeekerId owner) {
          return List.of();
        }

        @Override
        public boolean nameTaken(JobSeekerId o, String n, SavedSearchId e) {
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
      };

  private final AfterCommitSavedSearchQueryIndex index =
      new AfterCommitSavedSearchQueryIndex(raw, rows);
  private final SavedSearchQueryDocument doc =
      new SavedSearchQueryDocument(
          new SavedSearchId(UUID.randomUUID()),
          new JobSeekerId(UUID.randomUUID()),
          true,
          false,
          new IndexQuerySpec(List.of(), List.of()));

  @AfterEach
  void clear() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  private void commit() {
    for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
      s.afterCommit();
    }
  }

  @Test
  void outsideATransactionEverythingRunsAtOnce() {
    index.upsert(doc);
    index.delete(doc.savedSearchId());
    index.setAlertsSuspendedByOwner(doc.ownerId(), true);
    index.deleteByOwnerAfterCommit(doc.ownerId());
    assertThat(log).containsExactly("upsert", "delete", "suspend", "deleteByOwner");
  }

  @Test
  void insideATransactionWritesWaitForTheCommitButDeleteByOwnerDoesNot() {
    TransactionSynchronizationManager.initSynchronization();
    index.upsert(doc);
    index.delete(doc.savedSearchId());
    index.setAlertsSuspendedByOwner(doc.ownerId(), false);
    assertThat(index.deleteByOwner(doc.ownerId())).isEqualTo(1);
    index.deleteByOwnerAfterCommit(doc.ownerId());
    assertThat(log).containsExactly("deleteByOwner");
    commit();
    assertThat(log)
        .containsExactly("deleteByOwner", "upsert", "delete", "suspend", "deleteByOwner");
  }

  @Test
  void aDeferredUpsertForAVanishedRowIsDropped() {
    TransactionSynchronizationManager.initSynchronization();
    index.upsert(doc);
    rowExists = false;
    commit();
    assertThat(log).isEmpty();
  }

  @Test
  void aFailingDeferredWriteNeverFailsTheCommit() {
    var failing =
        new AfterCommitSavedSearchQueryIndex(
            new SavedSearchQueryIndex() {
              @Override
              public void upsert(SavedSearchQueryDocument d) {
                throw new IllegalStateException("down");
              }

              @Override
              public void delete(SavedSearchId id) {}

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
            },
            rows);
    TransactionSynchronizationManager.initSynchronization();
    failing.upsert(doc);
    commit();
    assertThat(Instant.now()).isNotNull();
  }
}
