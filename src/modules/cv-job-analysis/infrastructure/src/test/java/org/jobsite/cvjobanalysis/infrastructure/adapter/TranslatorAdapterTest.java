package org.jobsite.cvjobanalysis.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.port.Translator;
import org.jobsite.documentlanguage.contracts.api.TranslatedTextView;
import org.junit.jupiter.api.Test;

class TranslatorAdapterTest {

  private final org.jobsite.documentlanguage.contracts.api.Translator upstream =
      mock(org.jobsite.documentlanguage.contracts.api.Translator.class);
  private final TranslatorAdapter adapter =
      new TranslatorAdapter(
          Beans.provider(org.jobsite.documentlanguage.contracts.api.Translator.class, upstream));

  @Test
  void mapsTheTranslatedText() {
    when(upstream.translate("hello", Language.EN, Language.AR))
        .thenReturn(
            Result.success(new TranslatedTextView("مرحبا", Language.AR, Language.AR, true)));
    assertThat(adapter.translate("hello", Language.EN, Language.AR).value()).isEqualTo("مرحبا");
  }

  @Test
  void aThrownErrorIsUnavailable() {
    when(upstream.translate("x", Language.EN, Language.AR)).thenThrow(new IllegalStateException());
    assertThat(adapter.translate("x", Language.EN, Language.AR).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE");
  }

  @Test
  void aSlowTranslationBecomesUnavailable() {
    Translator slow =
        (t, f, to) -> {
          try {
            Thread.sleep(2_000);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          return Result.success("late");
        };
    try (TimeBoundedTranslator bounded = new TimeBoundedTranslator(slow, Duration.ofMillis(50))) {
      long start = System.nanoTime();
      var r = bounded.translate("x", Language.EN, Language.AR);
      assertThat(r.isFailure()).isTrue();
      assertThat(r.error().code()).isEqualTo("CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE");
      assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1500));
    }
  }

  @Test
  void aFastTranslationPassesThrough() {
    try (TimeBoundedTranslator bounded =
        new TimeBoundedTranslator((t, f, to) -> Result.success("ok"), Duration.ofSeconds(1))) {
      assertThat(bounded.translate("x", Language.EN, Language.AR).value()).isEqualTo("ok");
    }
  }
}
