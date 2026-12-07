package org.jobsite.documentlanguage.infrastructure.adapter;

import java.io.InputStream;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Q-BC03-PL-05 compensation for a failed <em>transaction</em>, not only a failed flush (code review
 * S2): after a successful put inside an active transaction, an after-completion hook deletes the
 * blob when that transaction rolls back (commit failure, later write failure, rollback-only). The
 * outcome is logged by storage key only. Outside a transaction the put is passed through; the
 * handler's own compensation covers a failed row write there.
 */
public final class RollbackCompensatingBlobStorage implements BlobStorage {

  private static final Logger LOG = LoggerFactory.getLogger(RollbackCompensatingBlobStorage.class);

  private final BlobStorage delegate;

  public RollbackCompensatingBlobStorage(BlobStorage delegate) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
  }

  @Override
  public Result<StorageKey> put(
      StorageKey key, InputStream content, long sizeBytes, String contentType) {
    Result<StorageKey> put = delegate.put(key, content, sizeBytes, contentType);
    if (put.isSuccess() && TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new DeleteOnRollback(key));
    }
    return put;
  }

  @Override
  public Result<InputStream> get(StorageKey key) {
    return delegate.get(key);
  }

  @Override
  public Result<Void> delete(StorageKey key) {
    return delegate.delete(key);
  }

  private final class DeleteOnRollback implements TransactionSynchronization {

    private final StorageKey key;

    DeleteOnRollback(StorageKey key) {
      this.key = key;
    }

    @Override
    public void afterCompletion(int status) {
      if (status == STATUS_COMMITTED) {
        return;
      }
      boolean removed;
      try {
        removed = delegate.delete(key).isSuccess();
      } catch (RuntimeException e) {
        removed = false;
      }
      if (removed) {
        LOG.warn("transaction did not commit; blob {} removed", key.value());
      } else {
        LOG.warn("transaction did not commit; blob delete failed, orphan blob {}", key.value());
      }
    }
  }
}
