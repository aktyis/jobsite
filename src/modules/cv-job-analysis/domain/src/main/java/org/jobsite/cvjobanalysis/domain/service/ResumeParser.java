package org.jobsite.cvjobanalysis.domain.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.domain.model.ConfidenceScore;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.ExtractedField;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.SkillMention;
import org.jobsite.cvjobanalysis.domain.port.EntityMention;
import org.jobsite.cvjobanalysis.domain.port.ExtractedText;
import org.jobsite.cvjobanalysis.domain.port.LanguageAnalysis;
import org.jobsite.cvjobanalysis.domain.port.LanguageModel;

/** Turns the language-model analysis of a CV into candidate fields (never invents a field). */
public final class ResumeParser {

  private final LanguageModel languageModel;

  public ResumeParser(LanguageModel languageModel) {
    this.languageModel = Objects.requireNonNull(languageModel, "languageModel");
  }

  public Result<ParseOutcome> parse(ExtractedText text) {
    Result<LanguageAnalysis> analysed = languageModel.analyze(text.text(), text.languageHint());
    if (analysed.isFailure()) {
      return Result.failure(
          analysed.error().kind() == ErrorKind.UNAVAILABLE
              ? CvJobAnalysisErrors.upstreamUnavailable()
              : CvJobAnalysisErrors.parserError());
    }
    LanguageAnalysis a = analysed.value();
    if (a.dominantLanguage() == null) {
      return Result.success(new ParseOutcome(null, List.of()));
    }
    List<CandidateField> fields = new ArrayList<>();
    for (EntityMention m : a.mentions()) {
      String value = m.text().strip();
      if (value.isEmpty() || value.length() > ExtractedField.MAX_VALUE_LENGTH) {
        continue;
      }
      ConfidenceScore confidence = new ConfidenceScore(Math.max(0, Math.min(100, m.confidence())));
      SkillMention mention = null;
      if (m.section() == FieldSection.SKILL && SkillMention.isValidText(value)) {
        mention = new SkillMention(value, a.dominantLanguage(), Math.max(0, m.position()));
      }
      fields.add(new CandidateField(m.section(), value, confidence, mention));
    }
    return Result.success(new ParseOutcome(a.dominantLanguage(), fields));
  }
}
