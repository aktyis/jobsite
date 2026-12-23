package org.jobsite.cvjobanalysis.domain.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.cvjobanalysis.domain.model.ConfidenceScore;
import org.jobsite.cvjobanalysis.domain.model.MatchKind;
import org.jobsite.cvjobanalysis.domain.model.NormalizationResult;
import org.jobsite.cvjobanalysis.domain.model.SkillMention;
import org.jobsite.cvjobanalysis.domain.port.CodeStatus;
import org.jobsite.cvjobanalysis.domain.port.SkillInfo;
import org.jobsite.cvjobanalysis.domain.port.TaxonomyReader;

/**
 * Maps a skill mention to an active taxonomy code with a confidence band: exact label 100, synonym
 * 90, other-language 80, fuzzy at most 79 (INV-BC09-22, deterministic).
 */
public final class SkillNormalizer {

  public static final int EXACT_LABEL = 100;
  public static final int SYNONYM = 90;
  public static final int CROSS_LANGUAGE = 80;
  public static final int FUZZY_CAP = 79;
  public static final int FUZZY_MIN = 50;
  public static final int CANDIDATE_LIMIT = 10;

  private final TaxonomyReader taxonomy;
  private final TextSimilarity similarity;

  public SkillNormalizer(TaxonomyReader taxonomy, TextSimilarity similarity) {
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.similarity = Objects.requireNonNull(similarity, "similarity");
  }

  public Optional<NormalizationResult> normalize(SkillMention mention) {
    String text = mention.rawText().strip();
    Language lang = mention.language();
    Language other = lang == Language.AR ? Language.EN : Language.AR;

    NormalizationResult best = null;
    for (SkillInfo skill : active(taxonomy.findSkillsByExactTerm(text, lang))) {
      boolean label =
          TextSimilarity.canonical(skill.label().in(lang)).equals(TextSimilarity.canonical(text));
      NormalizationResult r =
          result(
              skill.code(),
              label ? EXACT_LABEL : SYNONYM,
              label ? MatchKind.EXACT_LABEL : MatchKind.SYNONYM);
      best = better(best, r);
    }
    if (best != null) {
      return Optional.of(best);
    }
    for (SkillInfo skill : active(taxonomy.findSkillsByExactTerm(text, other))) {
      best = better(best, result(skill.code(), CROSS_LANGUAGE, MatchKind.CROSS_LANGUAGE));
    }
    if (best != null) {
      return Optional.of(best);
    }
    for (SkillInfo skill : taxonomy.searchSkillCandidates(text, lang, CANDIDATE_LIMIT)) {
      if (skill.status() != CodeStatus.ACTIVE) {
        continue;
      }
      int sim = bestSimilarity(text, skill, lang);
      if (sim >= FUZZY_MIN) {
        best = better(best, result(skill.code(), Math.min(FUZZY_CAP, sim), MatchKind.FUZZY));
      }
    }
    return Optional.ofNullable(best);
  }

  public List<NormalizationResult> normalizeAll(List<SkillMention> mentions) {
    List<NormalizationResult> out = new ArrayList<>();
    for (SkillMention m : mentions) {
      normalize(m).ifPresent(out::add);
    }
    return out;
  }

  private int bestSimilarity(String text, SkillInfo skill, Language lang) {
    int best = similarity.similarity(text, skill.label().in(lang));
    for (String syn : skill.synonyms().getOrDefault(lang, List.of())) {
      best = Math.max(best, similarity.similarity(text, syn));
    }
    return best;
  }

  private List<SkillInfo> active(List<SkillCode> codes) {
    return codes.stream()
        .map(taxonomy::skill)
        .flatMap(Optional::stream)
        .filter(s -> s.status() == CodeStatus.ACTIVE)
        .sorted(Comparator.comparing(s -> s.code().value()))
        .toList();
  }

  private static NormalizationResult result(SkillCode code, int confidence, MatchKind kind) {
    return new NormalizationResult(code, new ConfidenceScore(confidence), kind);
  }

  /** Higher confidence wins; on a tie the smaller code wins. */
  private static NormalizationResult better(NormalizationResult a, NormalizationResult b) {
    if (a == null) {
      return b;
    }
    int ca = a.confidence().value();
    int cb = b.confidence().value();
    if (cb != ca) {
      return cb > ca ? b : a;
    }
    return b.code().value().compareTo(a.code().value()) < 0 ? b : a;
  }
}
