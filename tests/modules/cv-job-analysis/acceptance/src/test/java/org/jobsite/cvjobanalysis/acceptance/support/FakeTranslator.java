package org.jobsite.cvjobanalysis.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.port.Translator;

/**
 * Port fake. By default it behaves like the Phase 1 BC-03 stub and returns the source text
 * (Foundations §7.3); {@link #translate(String, String)} programs a real answer, {@link
 * #unavailable()} a failure.
 */
public final class FakeTranslator implements Translator {

  private final Map<String, String> answers = new HashMap<>();
  private boolean unavailable;
  private int calls;

  public FakeTranslator translate(String text, String translation) {
    answers.put(text, translation);
    return this;
  }

  public FakeTranslator unavailable() {
    unavailable = true;
    return this;
  }

  public int calls() {
    return calls;
  }

  @Override
  public Result<String> translate(String text, Language from, Language to) {
    calls++;
    if (unavailable) {
      return Result.failure(Error.unavailable("DOCUMENT_LANGUAGE_TRANSLATOR_UNAVAILABLE", "down"));
    }
    return Result.success(answers.getOrDefault(text, text));
  }
}
