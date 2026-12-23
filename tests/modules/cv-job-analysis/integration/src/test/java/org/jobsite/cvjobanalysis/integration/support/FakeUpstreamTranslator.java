package org.jobsite.cvjobanalysis.integration.support;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.documentlanguage.contracts.api.TranslatedTextView;
import org.jobsite.documentlanguage.contracts.api.Translator;

/**
 * Fake of the BC-03 {@link Translator} contract. Like the Phase 1 stub it returns the source text;
 * {@link #delay(Duration)} makes every call slow (T-BC09-A33).
 */
public final class FakeUpstreamTranslator implements Translator {

  private final AtomicReference<Duration> delay = new AtomicReference<>(Duration.ZERO);

  public void delay(Duration value) {
    delay.set(value);
  }

  @Override
  public Result<TranslatedTextView> translate(String text, Language source, Language target) {
    try {
      Thread.sleep(delay.get().toMillis());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    return Result.success(new TranslatedTextView(text, source, target, false));
  }
}
