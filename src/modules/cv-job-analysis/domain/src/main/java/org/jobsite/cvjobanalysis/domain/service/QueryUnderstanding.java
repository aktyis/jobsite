package org.jobsite.cvjobanalysis.domain.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;
import org.jobsite.cvjobanalysis.domain.model.ExpandedQuery;
import org.jobsite.cvjobanalysis.domain.model.MatchKind;
import org.jobsite.cvjobanalysis.domain.model.NormalizationResult;
import org.jobsite.cvjobanalysis.domain.model.QueryTerm;
import org.jobsite.cvjobanalysis.domain.model.SkillMention;
import org.jobsite.cvjobanalysis.domain.model.TermOrigin;
import org.jobsite.cvjobanalysis.domain.port.CodeStatus;
import org.jobsite.cvjobanalysis.domain.port.OccupationInfo;
import org.jobsite.cvjobanalysis.domain.port.SkillInfo;
import org.jobsite.cvjobanalysis.domain.port.TaxonomyReader;
import org.jobsite.cvjobanalysis.domain.port.Translator;

/** Semantic query expansion (read-only, never fails because of a slow dependency, INV-BC09-21). */
public final class QueryUnderstanding {

  public static final int MAX_LENGTH = 200;
  public static final int MAX_TERMS = 20;
  public static final int TAXONOMY_MIN_CONFIDENCE = 80;
  public static final double EXACT_WEIGHT = 1.0;
  public static final double RELATED_WEIGHT = 0.7;

  private final SkillNormalizer normalizer;
  private final TaxonomyReader taxonomy;
  private final Translator translator;
  private final TextSimilarity similarity;

  public QueryUnderstanding(
      SkillNormalizer normalizer,
      TaxonomyReader taxonomy,
      Translator translator,
      TextSimilarity similarity) {
    this.normalizer = Objects.requireNonNull(normalizer, "normalizer");
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.translator = Objects.requireNonNull(translator, "translator");
    this.similarity = Objects.requireNonNull(similarity, "similarity");
  }

  public Result<ExpandedQuery> expand(String text, Language language) {
    String query = text == null ? "" : text.strip();
    if (query.isEmpty() || query.length() > MAX_LENGTH) {
      return Result.failure(CvJobAnalysisErrors.queryInvalid());
    }
    Language other = language == Language.AR ? Language.EN : Language.AR;
    List<QueryTerm> terms = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    add(terms, seen, new QueryTerm(query, language, TermOrigin.EXACT, EXACT_WEIGHT));

    Set<SkillCode> skillCodes = new LinkedHashSet<>();
    Optional<NormalizationResult> skill =
        normalizer
            .normalize(new SkillMention(query, language, 0))
            .filter(r ->
                r.kind() != MatchKind.FUZZY && r.confidence().value() >= TAXONOMY_MIN_CONFIDENCE);
    if (skill.isPresent()) {
      skillCodes.add(skill.get().code());
      taxonomy
          .skill(skill.get().code())
          .filter(s -> s.status() == CodeStatus.ACTIVE)
          .ifPresent(s -> related(terms, seen, language, other, s));
    }

    Set<OccupationCode> occupationCodes = new LinkedHashSet<>();
    for (OccupationInfo o : taxonomy.searchOccupationCandidates(query, language, 10)) {
      if (o.status() == CodeStatus.ACTIVE
          && occupationScore(query, o, language) >= TAXONOMY_MIN_CONFIDENCE) {
        occupationCodes.add(o.code());
        add(
            terms,
            seen,
            new QueryTerm(o.label().in(language), language, TermOrigin.SYNONYM, RELATED_WEIGHT));
        o.synonyms()
            .getOrDefault(language, List.of())
            .forEach(s ->
                add(terms, seen, new QueryTerm(s, language, TermOrigin.SYNONYM, RELATED_WEIGHT)));
        add(
            terms,
            seen,
            new QueryTerm(o.label().in(other), other, TermOrigin.TRANSLATION, RELATED_WEIGHT));
        o.synonyms()
            .getOrDefault(other, List.of())
            .forEach(s ->
                add(terms, seen, new QueryTerm(s, other, TermOrigin.TRANSLATION, RELATED_WEIGHT)));
      }
    }

    boolean degraded = false;
    Result<String> translated = translator.translate(query, language, other);
    if (translated.isFailure()) {
      degraded = true;
    } else {
      String t = translated.value();
      if (t != null
          && !t.isBlank()
          && !TextSimilarity.canonical(t).equals(TextSimilarity.canonical(query))) {
        add(terms, seen, new QueryTerm(t.strip(), other, TermOrigin.TRANSLATION, RELATED_WEIGHT));
      }
    }
    return Result.success(
        new ExpandedQuery(
            query,
            language,
            terms.size() > MAX_TERMS ? terms.subList(0, MAX_TERMS) : terms,
            skillCodes,
            occupationCodes,
            taxonomy.currentVersion(),
            degraded));
  }

  private void related(
      List<QueryTerm> terms, Set<String> seen, Language language, Language other, SkillInfo s) {
    add(
        terms,
        seen,
        new QueryTerm(s.label().in(language), language, TermOrigin.SYNONYM, RELATED_WEIGHT));
    s.synonyms()
        .getOrDefault(language, List.of())
        .forEach(
            x -> add(terms, seen, new QueryTerm(x, language, TermOrigin.SYNONYM, RELATED_WEIGHT)));
    add(
        terms,
        seen,
        new QueryTerm(s.label().in(other), other, TermOrigin.TRANSLATION, RELATED_WEIGHT));
    s.synonyms()
        .getOrDefault(other, List.of())
        .forEach(
            x -> add(terms, seen, new QueryTerm(x, other, TermOrigin.TRANSLATION, RELATED_WEIGHT)));
  }

  private int occupationScore(String query, OccupationInfo o, Language language) {
    int best = similarity.similarity(query, o.label().in(language));
    for (String s : o.synonyms().getOrDefault(language, List.of())) {
      best = Math.max(best, similarity.similarity(query, s));
    }
    return best;
  }

  private static void add(List<QueryTerm> terms, Set<String> seen, QueryTerm t) {
    if (t.text() == null || t.text().isBlank()) {
      return;
    }
    if (seen.add(t.text().strip().toLowerCase(java.util.Locale.ROOT) + "|" + t.language())) {
      terms.add(t);
    }
  }
}
