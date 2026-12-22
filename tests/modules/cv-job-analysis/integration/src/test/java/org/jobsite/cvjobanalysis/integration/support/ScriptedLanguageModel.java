package org.jobsite.cvjobanalysis.integration.support;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.port.EntityMention;
import org.jobsite.cvjobanalysis.domain.port.LanguageAnalysis;
import org.jobsite.cvjobanalysis.domain.port.LanguageModel;

/**
 * Deterministic {@link LanguageModel} for the integration context: every token {@code
 * [SECTION|confidence|text]} in the analysed text is one mention (test-designer fact TS-LM: each
 * mention becomes one candidate field). The dominant language is Arabic when the text holds an
 * Arabic letter, none (null: unsupported) when it holds {@code [LANG=FR]}, else English.
 */
public final class ScriptedLanguageModel implements LanguageModel {

  private static final Pattern TOKEN = Pattern.compile("\\[([A-Z]+)\\|(\\d{1,3})\\|([^\\]]+)]");

  /** A scripted mention token for embedding into a CV or posting text. */
  public static String token(FieldSection section, int confidence, String text) {
    return "[" + section + "|" + confidence + "|" + text + "]";
  }

  @Override
  public Result<LanguageAnalysis> analyze(String text, Language hint) {
    List<EntityMention> mentions = new ArrayList<>();
    Matcher m = TOKEN.matcher(text);
    while (m.find()) {
      mentions.add(
          new EntityMention(
              FieldSection.valueOf(m.group(1)),
              m.group(3),
              m.start(3),
              Integer.parseInt(m.group(2))));
    }
    Language dominant;
    if (text.contains("[LANG=FR]")) {
      dominant = null;
    } else if (text.codePoints().anyMatch(c -> c >= 0x0600 && c <= 0x06FF)) {
      dominant = Language.AR;
    } else {
      dominant = Language.EN;
    }
    return Result.success(new LanguageAnalysis(dominant, List.of(), mentions));
  }
}
