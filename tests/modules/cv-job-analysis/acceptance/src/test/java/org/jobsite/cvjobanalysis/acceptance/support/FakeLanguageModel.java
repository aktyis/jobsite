package org.jobsite.cvjobanalysis.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.port.EntityMention;
import org.jobsite.cvjobanalysis.domain.port.LanguageAnalysis;
import org.jobsite.cvjobanalysis.domain.port.LanguageModel;

/**
 * Port fake of the NLP primitives. Answers are scripted by a needle that the analysed text must
 * contain (first matching rule wins); without a match the model returns an English text with no
 * mentions. Test-designer facts (see the trace, TS-LM): every {@code EntityMention} becomes one
 * candidate field; a {@code null} dominant language means "neither Arabic nor English".
 */
public final class FakeLanguageModel implements LanguageModel {

  private record Rule(String needle, Result<LanguageAnalysis> answer) {}

  private final List<Rule> rules = new ArrayList<>();
  private int calls;

  public static EntityMention mention(FieldSection section, String text, int confidence) {
    return new EntityMention(section, text, 0, confidence);
  }

  public static LanguageAnalysis analysis(Language dominant, EntityMention... mentions) {
    return new LanguageAnalysis(dominant, List.of(), List.of(mentions));
  }

  public FakeLanguageModel whenContains(String needle, LanguageAnalysis answer) {
    rules.add(new Rule(needle, Result.success(answer)));
    return this;
  }

  public FakeLanguageModel unavailableWhenContains(String needle) {
    // a failure override takes precedence over earlier success rules (first match wins)
    rules.add(
        0,
        new Rule(needle, Result.failure(Error.unavailable("LANGUAGE_MODEL_UNAVAILABLE", "down"))));
    return this;
  }

  public int calls() {
    return calls;
  }

  @Override
  public Result<LanguageAnalysis> analyze(String text, Language hint) {
    calls++;
    for (Rule r : rules) {
      if (text.contains(r.needle())) {
        return r.answer();
      }
    }
    return Result.success(analysis(Language.EN));
  }
}
