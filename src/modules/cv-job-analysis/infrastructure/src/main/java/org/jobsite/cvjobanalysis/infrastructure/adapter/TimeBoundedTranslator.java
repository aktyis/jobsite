package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.port.Translator;

/**
 * Gives the {@link Translator} a time slice (G-XQ-31): a slower call is cancelled and becomes an
 * UNAVAILABLE failure, which the query expansion turns into {@code degraded = true}.
 */
public final class TimeBoundedTranslator implements Translator, AutoCloseable {

  /** Upper bound of translator calls in flight; more are refused at once (the query degrades). */
  static final int MAX_THREADS = 16;

  /** The one default of the time slice (G-XQ-31); the properties class reuses it. */
  public static final Duration DEFAULT_SLICE = Duration.ofMillis(200);

  private final Translator delegate;
  private final Duration slice;
  private final ExecutorService executor;

  public TimeBoundedTranslator(Translator delegate, Duration slice) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
    this.slice = Objects.requireNonNull(slice, "slice");
    AtomicInteger n = new AtomicInteger();
    this.executor =
        new ThreadPoolExecutor(
            0,
            MAX_THREADS,
            30,
            TimeUnit.SECONDS,
            new SynchronousQueue<>(),
            r -> {
              Thread t = new Thread(r, "cv-job-analysis-translator-" + n.incrementAndGet());
              t.setDaemon(true);
              return t;
            });
  }

  @Override
  public Result<String> translate(String text, Language from, Language to) {
    Future<Result<String>> call;
    try {
      call = executor.submit(() -> delegate.translate(text, from, to));
    } catch (RejectedExecutionException e) {
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    }
    try {
      return call.get(slice.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      call.cancel(true);
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    } catch (InterruptedException e) {
      call.cancel(true);
      Thread.currentThread().interrupt();
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    } catch (ExecutionException e) {
      return Result.failure(CvJobAnalysisErrors.upstreamUnavailable());
    }
  }

  @Override
  public void close() {
    executor.shutdownNow();
  }
}
