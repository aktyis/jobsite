package org.jobsite.documentlanguage.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Code review S2: a put whose transaction does not commit is deleted after completion. */
@Tag("BC-03")
class RollbackCompensatingBlobStorageTest {

  private static final StorageKey KEY = new StorageKey("JOB_SEEKER/a/b");

  @TempDir Path root;

  @AfterEach
  void clear() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  private void put(RollbackCompensatingBlobStorage store) {
    assertThat(store.put(KEY, new ByteArrayInputStream(new byte[] {1, 2}), 2, "x/y").isSuccess())
        .isTrue();
  }

  private static void complete(int status) {
    for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
      s.afterCompletion(status);
    }
  }

  @Test
  @DisplayName("rollback after a put deletes the blob")
  void rollback() {
    FileSystemBlobStorage files = new FileSystemBlobStorage(root);
    RollbackCompensatingBlobStorage store = new RollbackCompensatingBlobStorage(files);
    TransactionSynchronizationManager.initSynchronization();

    put(store);
    assertThat(store.get(KEY).isSuccess()).isTrue();
    complete(TransactionSynchronization.STATUS_ROLLED_BACK);

    assertThat(store.get(KEY).isFailure()).isTrue();
  }

  @Test
  @DisplayName("unknown completion status (commit failure) also deletes the blob")
  void unknown() {
    RollbackCompensatingBlobStorage store =
        new RollbackCompensatingBlobStorage(new FileSystemBlobStorage(root));
    TransactionSynchronizationManager.initSynchronization();

    put(store);
    complete(TransactionSynchronization.STATUS_UNKNOWN);

    assertThat(store.get(KEY).isFailure()).isTrue();
  }

  @Test
  @DisplayName("commit keeps the blob")
  void commit() {
    RollbackCompensatingBlobStorage store =
        new RollbackCompensatingBlobStorage(new FileSystemBlobStorage(root));
    TransactionSynchronizationManager.initSynchronization();

    put(store);
    complete(TransactionSynchronization.STATUS_COMMITTED);

    assertThat(store.get(KEY).isSuccess()).isTrue();
  }

  @Test
  @DisplayName("outside a transaction no hook is registered and the put passes through")
  void noTransaction() {
    RollbackCompensatingBlobStorage store =
        new RollbackCompensatingBlobStorage(new FileSystemBlobStorage(root));

    put(store);

    assertThat(TransactionSynchronizationManager.isSynchronizationActive()).isFalse();
    assertThat(store.get(KEY).isSuccess()).isTrue();
    assertThat(store.delete(KEY).isSuccess()).isTrue();
  }

  @Test
  @DisplayName("a failing compensation delete is swallowed (logged as orphan)")
  void deleteFails() {
    RollbackCompensatingBlobStorage store =
        new RollbackCompensatingBlobStorage(
            new FileSystemBlobStorage(root) {
              @Override
              public org.jobsite.buildingblocks.domain.Result<Void> delete(StorageKey key) {
                throw new IllegalStateException("down (test)");
              }
            });
    TransactionSynchronizationManager.initSynchronization();

    put(store);
    complete(TransactionSynchronization.STATUS_ROLLED_BACK);

    assertThat(store.get(KEY).isSuccess()).isTrue();
  }
}
