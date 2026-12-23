package org.jobsite.backoffice.infrastructure.adapter;

import java.util.function.Supplier;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Shared helpers of the ten adapters: an owner that throws (or is not there) is an outage and
 * becomes {@code Failure(UNAVAILABLE, BACK_OFFICE_UPSTREAM_UNAVAILABLE)} (no message of the
 * exception is logged: it may carry personal data). A Failure of the owner is returned unchanged.
 */
final class Upstream {

  private static final System.Logger LOG = System.getLogger(Upstream.class.getName());

  private Upstream() {}

  /** Runs a call that returns a Result; an exception is an outage. */
  static <T> Result<T> call(String owner, Supplier<Result<T>> call) {
    try {
      return call.get();
    } catch (RuntimeException e) {
      return outage(owner, e);
    }
  }

  /** Runs a read that returns a plain value; an exception is an outage. */
  static <T> Result<T> read(String owner, Supplier<T> read) {
    try {
      return Result.success(read.get());
    } catch (RuntimeException e) {
      return outage(owner, e);
    }
  }

  static <T> T get(ObjectProvider<T> provider) {
    return provider.getObject();
  }

  static <T> PagedItems<T> paged(Page<T> page) {
    return new PagedItems<>(page.items(), page.totalItems());
  }

  private static <T> Result<T> outage(String owner, RuntimeException e) {
    LOG.log(
        System.Logger.Level.WARNING,
        "UPSTREAM_UNAVAILABLE owner=" + owner + " error=" + e.getClass().getSimpleName());
    return Result.failure(BackOfficeErrors.upstreamUnavailable());
  }
}
