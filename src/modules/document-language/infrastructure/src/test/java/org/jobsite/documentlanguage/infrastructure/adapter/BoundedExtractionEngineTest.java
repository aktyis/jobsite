package org.jobsite.documentlanguage.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.ExtractedText;
import org.jobsite.documentlanguage.domain.model.ExtractionMethod;
import org.jobsite.documentlanguage.domain.port.TextExtractionEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Tag("BC-03")
class BoundedExtractionEngineTest {

  private static InputStream text(String s) {
    return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  @DisplayName("passes content and result through within the budget")
  void passThrough() {
    AtomicReference<String> seen = new AtomicReference<>();
    TextExtractionEngine echo =
        (content, type) -> {
          try {
            seen.set(new String(content.readAllBytes(), StandardCharsets.UTF_8) + "|" + type);
          } catch (IOException e) {
            throw new IllegalStateException(e);
          }
          return Result.success(new ExtractedText("ok", ExtractionMethod.NATIVE));
        };
    try (BoundedExtractionEngine engine =
        new BoundedExtractionEngine(echo, Duration.ofSeconds(5), 1, 1)) {
      Result<ExtractedText> r = engine.extract(text("cv"), "text/plain");

      assertThat(r.value().text()).isEqualTo("ok");
      assertThat(seen.get()).isEqualTo("cv|text/plain");
    }
  }

  @Test
  @DisplayName("B1: a slow engine is cancelled after the budget and gives EXTRACTION_FAILED")
  @Timeout(10)
  void timeout() throws InterruptedException {
    CountDownLatch interrupted = new CountDownLatch(1);
    TextExtractionEngine slow =
        (content, type) -> {
          try {
            Thread.sleep(60_000);
          } catch (InterruptedException e) {
            interrupted.countDown();
            Thread.currentThread().interrupt();
          }
          return Result.success(new ExtractedText("late", ExtractionMethod.OCR));
        };
    try (BoundedExtractionEngine engine =
        new BoundedExtractionEngine(slow, Duration.ofMillis(200), 1, 1)) {
      long start = System.nanoTime();
      Result<ExtractedText> r = engine.extract(text("x"), "application/pdf");
      long tookMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

      assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.EXTRACTION_FAILED);
      assertThat(tookMs).isLessThan(5_000);
      assertThat(interrupted.await(5, TimeUnit.SECONDS)).as("task cancelled").isTrue();
    }
  }

  @Test
  @DisplayName("an engine that throws gives EXTRACTION_FAILED")
  void engineThrows() {
    TextExtractionEngine boom =
        (content, type) -> {
          throw new IllegalStateException("boom");
        };
    try (BoundedExtractionEngine engine =
        new BoundedExtractionEngine(boom, Duration.ofSeconds(5), 1, 1)) {
      assertThat(engine.extract(text("x"), "text/plain").error().code())
          .isEqualTo(DocumentLanguageErrors.EXTRACTION_FAILED);
    }
  }

  @Test
  @DisplayName("a full pool and queue reject the call with EXTRACTION_FAILED")
  @Timeout(10)
  void rejected() throws InterruptedException {
    CountDownLatch release = new CountDownLatch(1);
    CountDownLatch started = new CountDownLatch(1);
    TextExtractionEngine blocking =
        (content, type) -> {
          started.countDown();
          try {
            release.await();
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          return Result.success(new ExtractedText("x", ExtractionMethod.NATIVE));
        };
    try (BoundedExtractionEngine engine =
        new BoundedExtractionEngine(blocking, Duration.ofSeconds(5), 1, 1)) {
      Thread first = new Thread(() -> engine.extract(text("a"), "text/plain"));
      Thread second = new Thread(() -> engine.extract(text("b"), "text/plain"));
      first.start();
      assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
      second.start();
      // wait until the second task sits in the queue
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
      boolean queued = false;
      while (System.nanoTime() < deadline && !queued) {
        queued = second.getState() == Thread.State.TIMED_WAITING;
        Thread.onSpinWait();
      }

      Result<ExtractedText> r = engine.extract(text("c"), "text/plain");

      assertThat(r.error().code()).isEqualTo(DocumentLanguageErrors.EXTRACTION_FAILED);
      release.countDown();
      first.join(5_000);
      second.join(5_000);
    }
  }

  @Test
  @DisplayName("a broken caller stream gives EXTRACTION_FAILED")
  void brokenStream() {
    InputStream broken =
        new InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("boom");
          }
        };
    try (BoundedExtractionEngine engine =
        new BoundedExtractionEngine(
            (c, t) -> Result.success(new ExtractedText("x", ExtractionMethod.NATIVE)),
            Duration.ofSeconds(1),
            1,
            1)) {
      assertThat(engine.extract(broken, "text/plain").error().code())
          .isEqualTo(DocumentLanguageErrors.EXTRACTION_FAILED);
    }
  }

  @Test
  @DisplayName("invalid limits are refused")
  void limits() {
    TextExtractionEngine e = (c, t) -> Result.failure(DocumentLanguageErrors.extractionFailed());
    assertThatThrownBy(() -> new BoundedExtractionEngine(e, Duration.ZERO, 1, 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new BoundedExtractionEngine(e, Duration.ofSeconds(1), 0, 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new BoundedExtractionEngine(e, Duration.ofSeconds(1), 1, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
