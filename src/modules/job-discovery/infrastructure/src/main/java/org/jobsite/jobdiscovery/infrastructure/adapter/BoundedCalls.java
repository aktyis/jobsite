package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.infrastructure.messaging.ExecutionScope;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;

/**
 * Runs the synchronous calls to BC-09 and BC-11 on a small bounded pool so a slow upstream cannot
 * hold the request past its budget (INV-BC12-11: 800 ms / 500 ms). The security context travels
 * with the task; a full pool rejects at once (the search then degrades without waiting).
 */
public final class BoundedCalls implements AutoCloseable {

  /** The call exceeded its budget, was rejected, or failed. The cause carries the details. */
  public static final class BudgetException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public BudgetException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  private final ExecutorService executor;
  private final ExecutionScope scope;

  public BoundedCalls(int maxThreads, String name) {
    this(maxThreads, name, null);
  }

  /**
   * @param scope the kernel execution scope; the frame of the calling thread (correlation,
   *     causation, actor) travels to the executor thread. Null in unit tests.
   */
  public BoundedCalls(int maxThreads, String name, ExecutionScope scope) {
    this.scope = scope;
    AtomicInteger n = new AtomicInteger();
    ThreadFactory factory =
        r -> {
          Thread t = new Thread(r, name + "-" + n.incrementAndGet());
          t.setDaemon(true);
          return t;
        };
    this.executor =
        new DelegatingSecurityContextExecutorService(
            new ThreadPoolExecutor(
                0, maxThreads, 30, TimeUnit.SECONDS, new SynchronousQueue<>(), factory));
  }

  /** The value of the call, or a {@link BudgetException}. */
  public <T> T call(Duration budget, Callable<T> task) {
    Future<T> future;
    try {
      future = executor.submit(withFrame(task));
    } catch (RejectedExecutionException e) {
      throw new BudgetException("no free thread for the call", e);
    }
    try {
      return future.get(budget.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      future.cancel(true);
      throw new BudgetException("the call exceeded its budget", e);
    } catch (ExecutionException e) {
      throw new BudgetException("the call failed", e.getCause());
    } catch (InterruptedException e) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new BudgetException("the call was interrupted", e);
    }
  }

  private <T> Callable<T> withFrame(Callable<T> task) {
    ExecutionScope.Frame frame = scope == null ? null : scope.current();
    if (frame == null) {
      return task;
    }
    return () -> {
      try {
        return scope.call(
            frame,
            () -> {
              try {
                return task.call();
              } catch (Exception e) {
                throw new FrameFailure(e);
              }
            });
      } catch (FrameFailure f) {
        throw f.original();
      }
    };
  }

  /** Carries a checked exception of the task through {@code ExecutionScope.call}. */
  private static final class FrameFailure extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient Exception original;

    FrameFailure(Exception original) {
      super(original);
      this.original = original;
    }

    Exception original() {
      return original;
    }
  }

  @Override
  public void close() {
    executor.shutdownNow();
  }
}
