package org.jobsite.cvjobanalysis.domain.service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.NormalizationResult;
import org.jobsite.cvjobanalysis.domain.model.SkillMention;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;
import org.jobsite.cvjobanalysis.domain.port.CodeStatus;
import org.jobsite.cvjobanalysis.domain.port.EntityMention;
import org.jobsite.cvjobanalysis.domain.port.LanguageAnalysis;
import org.jobsite.cvjobanalysis.domain.port.LanguageModel;
import org.jobsite.cvjobanalysis.domain.port.OccupationInfo;
import org.jobsite.cvjobanalysis.domain.port.TaxonomyReader;

/** Keyword and semantic analysis of a posting text; nothing is guessed (G-XQ-39). */
public final class JobPostingAnalyzer {

  public static final int OCCUPATION_MIN_SIMILARITY = 90;

  private static final String UNITS = "(?:years?|yrs?|سنوات|سنه|سنة|أعوام|اعوام|عاما|عام)";
  private static final String DASH = "(?:-|–|—|to|الى|إلى)";
  private static final Pattern RANGE =
      Pattern.compile(
          "(\\d{1,2})\\s*" + DASH + "\\s*(\\d{1,2})\\s*\\+?\\s*" + UNITS,
          Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
  private static final Pattern SINGLE =
      Pattern.compile(
          "(\\d{1,2})\\s*\\+?\\s*" + UNITS, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

  private final LanguageModel languageModel;
  private final SkillNormalizer normalizer;
  private final TaxonomyReader taxonomy;
  private final TextSimilarity similarity;

  public JobPostingAnalyzer(
      LanguageModel languageModel,
      SkillNormalizer normalizer,
      TaxonomyReader taxonomy,
      TextSimilarity similarity) {
    this.languageModel = Objects.requireNonNull(languageModel, "languageModel");
    this.normalizer = Objects.requireNonNull(normalizer, "normalizer");
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.similarity = Objects.requireNonNull(similarity, "similarity");
  }

  public Result<JobDescriptionAnalysis> analyze(
      String title,
      Language titleLanguage,
      String summary,
      Language summaryLanguage,
      ConfidencePolicy policy) {
    Map<String, NormalizationResult> skills = new LinkedHashMap<>();
    if (summary != null && !summary.isBlank()) {
      Language lang = summaryLanguage == null ? Language.EN : summaryLanguage;
      Result<LanguageAnalysis> analysed = languageModel.analyze(summary, lang);
      if (analysed.isFailure()) {
        return Result.failure(
            analysed.error().kind() == ErrorKind.UNAVAILABLE
                ? CvJobAnalysisErrors.upstreamUnavailable()
                : CvJobAnalysisErrors.parserError());
      }
      Language mentionLanguage =
          analysed.value().dominantLanguage() == null ? lang : analysed.value().dominantLanguage();
      for (EntityMention m : analysed.value().mentions()) {
        String text = m.text().strip();
        if (m.section() != FieldSection.SKILL || !SkillMention.isValidText(text)) {
          continue;
        }
        normalizer
            .normalize(new SkillMention(text, mentionLanguage, Math.max(0, m.position())))
            .filter(r -> !policy.isLow(r.confidence()))
            .ifPresent(r -> skills.merge(r.code().value(), r, JobPostingAnalyzer::stronger));
      }
    }
    Optional<OccupationCode> occupation =
        title == null || title.isBlank()
            ? Optional.empty()
            : explicitOccupation(title, titleLanguage == null ? Language.EN : titleLanguage);
    Optional<ExperienceRange> experience =
        explicitExperience(summary).or(() -> explicitExperience(title));
    return Result.success(
        new JobDescriptionAnalysis(new LinkedHashSet<>(skills.values()), occupation, experience));
  }

  private static NormalizationResult stronger(NormalizationResult a, NormalizationResult b) {
    return b.confidence().value() > a.confidence().value() ? b : a;
  }

  private Optional<OccupationCode> explicitOccupation(String title, Language language) {
    OccupationCode best = null;
    int bestScore = OCCUPATION_MIN_SIMILARITY - 1;
    List<OccupationInfo> candidates = taxonomy.searchOccupationCandidates(title, language, 10);
    for (OccupationInfo o : candidates) {
      if (o.status() != CodeStatus.ACTIVE) {
        continue;
      }
      int score = 0;
      for (Language l : Language.values()) {
        score = Math.max(score, similarity.similarity(title, o.label().in(l)));
        for (String syn : o.synonyms().getOrDefault(l, List.of())) {
          score = Math.max(score, similarity.similarity(title, syn));
        }
      }
      if (score > bestScore
          || (score == bestScore && best != null && o.code().value().compareTo(best.value()) < 0)) {
        best = o.code();
        bestScore = score;
      }
    }
    return Optional.ofNullable(best);
  }

  /** "3-5 years" or "3 years" (also Arabic-Indic digits and Arabic units); null-safe. */
  Optional<ExperienceRange> explicitExperience(String text) {
    if (text == null || text.isBlank()) {
      return Optional.empty();
    }
    String t = westernDigits(text);
    Matcher range = RANGE.matcher(t);
    if (range.find()) {
      int min = Integer.parseInt(range.group(1));
      int max = Integer.parseInt(range.group(2));
      if (min <= max) {
        return Optional.of(new ExperienceRange(min, max));
      }
    }
    Matcher single = SINGLE.matcher(t);
    if (single.find()) {
      return Optional.of(new ExperienceRange(Integer.parseInt(single.group(1)), null));
    }
    return Optional.empty();
  }

  private static String westernDigits(String s) {
    StringBuilder b = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c >= '\u0660' && c <= '\u0669') {
        b.append((char) ('0' + (c - '\u0660')));
      } else if (c >= '\u06F0' && c <= '\u06F9') {
        b.append((char) ('0' + (c - '\u06F0')));
      } else {
        b.append(c);
      }
    }
    return b.toString();
  }
}
