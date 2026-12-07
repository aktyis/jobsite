package org.jobsite.documentlanguage.infrastructure.adapter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.ExtractedText;
import org.jobsite.documentlanguage.domain.port.TextExtractionEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hard wall-clock budget per {@code extract} (P3-BC03-B1, code review B1). Extraction runs inside
 * the bus transaction, so the delegate runs on a small bounded pool and the caller waits at most
 * {@code budget}; on timeout the task is cancelled (interrupted) and the call returns {@code
 * EXTRACTION_FAILED}. A full pool also returns {@code EXTRACTION_FAILED} instead of queueing
 * unbounded work. The content is read on the caller thread, so the caller's stream is never touched
 * after this method returns.
 */
public final class BoundedExtractionEngine implements TextExtractionEngine, AutoCloseable {

  private static final Logger LOG = LoggerFactory.getLogger(BoundedExtractionEngine.class);

  private final TextExtractionEngine delegate;
  private final Duration budget;
  private final ThreadPoolExecutor executor;

  public BoundedExtractionEngine(
      TextExtractionEngine delegate, Duration budget, int threads, int queueCapacity) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
    this.budget = Objects.requireNonNull(budget, "budget");
    if (budget.isZero() || budget.isNegative()) {
      throw new IllegalArgumentException("budget must be positive");
    }
    if (threads < 1 || queueCapacity < 1) {
      throw new IllegalArgumentException("threads and queueCapacity must be positive");
    }
    this.executor =
        new ThreadPoolExecutor(
            threads,
            threads,
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(queueCapacity),
            daemonThreads(),
            new ThreadPoolExecutor.AbortPolicy());
  }

  @Override
  public Result<ExtractedText> extract(InputStream content, String contentType) {
    byte[] bytes;
    try (content) {
      bytes = content.readAllBytes();
    } catch (IOException e) {
      return Result.failure(DocumentLanguageErrors.extractionFailed());
    }
    Future<Result<ExtractedText>> task;
    try {
      task = executor.submit(() -> delegate.extract(new ByteArrayInputStream(bytes), contentType));
    } catch (RejectedExecutionException e) {
      LOG.warn("text extraction rejected: pool and queue are full");
      return Result.failure(DocumentLanguageErrors.extractionFailed());
    }
    try {
      return task.get(budget.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      task.cancel(true);
      LOG.warn("text extraction exceeded its budget of {} ms; cancelled", budget.toMillis());
      return Result.failure(DocumentLanguageErrors.extractionFailed());
    } catch (ExecutionException e) {
      return Result.failure(DocumentLanguageErrors.extractionFailed());
    } catch (InterruptedException e) {
      task.cancel(true);
      Thread.currentThread().interrupt();
      return Result.failure(DocumentLanguageErrors.extractionFailed());
    }
  }

  @Override
  public void close() {
    executor.shutdownNow();
  }

  private static ThreadFactory daemonThreads() {
    AtomicInteger n = new AtomicInteger();
    return r -> {
      Thread t = new Thread(r, "dls-extract-" + n.incrementAndGet());
      t.setDaemon(true);
      return t;
    };
  }
}
