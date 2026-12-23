package org.jobsite.jobdiscovery.application.testkit;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import org.jobsite.jobdiscovery.domain.model.AnyOfFilter;
import org.jobsite.jobdiscovery.domain.model.CodeClause;
import org.jobsite.jobdiscovery.domain.model.IndexFilter;
import org.jobsite.jobdiscovery.domain.model.IndexQuerySpec;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.RangeFilter;
import org.jobsite.jobdiscovery.domain.model.ShouldClause;
import org.jobsite.jobdiscovery.domain.model.TermsFilter;
import org.jobsite.jobdiscovery.domain.model.TextClause;

/**
 * The evaluation rule of the neutral index spec that the fakes apply (trace BC-12, TS-9): all
 * filters match and, when there are should-clauses, at least one matches; the score is the sum of
 * the boosts of the matching should-clauses.
 */
final class SpecEvaluator {

  private SpecEvaluator() {}

  static boolean matches(JobListingDocument d, IndexQuerySpec q) {
    for (IndexFilter f : q.filters()) {
      if (!matches(d, f)) {
        return false;
      }
    }
    return q.should().isEmpty() || q.should().stream().anyMatch(s -> matches(d, s));
  }

  static double score(JobListingDocument d, IndexQuerySpec q) {
    return q.should().stream().filter(s -> matches(d, s)).mapToDouble(SpecEvaluator::boost).sum();
  }

  private static double boost(ShouldClause s) {
    return switch (s) {
      case TextClause t -> t.boost();
      case CodeClause c -> c.boost();
    };
  }

  private static boolean matches(JobListingDocument d, ShouldClause s) {
    return switch (s) {
      case TextClause t -> {
        String needle = t.text().toLowerCase(java.util.Locale.ROOT);
        yield contains(d.title(), needle) || contains(d.summary(), needle);
      }
      case CodeClause c -> {
        Object v = valueOf(d, c.field());
        yield v != null && c.codes().stream().anyMatch(code -> hasValue(v, code));
      }
    };
  }

  private static boolean contains(String text, String needle) {
    return text != null && text.toLowerCase(java.util.Locale.ROOT).contains(needle);
  }

  private static boolean matches(JobListingDocument d, IndexFilter f) {
    return switch (f) {
      case TermsFilter t -> {
        Object v = valueOf(d, t.field());
        yield v != null && t.values().stream().anyMatch(x -> hasValue(v, x));
      }
      case RangeFilter r -> {
        Object v = valueOf(d, r.field());
        yield v != null
            && (r.gte() == null || compare(v, r.gte()) >= 0)
            && (r.lte() == null || compare(v, r.lte()) <= 0);
      }
      case AnyOfFilter a -> a.any().stream().anyMatch(x -> matches(d, x));
    };
  }

  private static boolean hasValue(Object v, String wanted) {
    if (v instanceof Collection<?> c) {
      return c.stream().anyMatch(x -> String.valueOf(x).equals(wanted));
    }
    return String.valueOf(v).equals(wanted);
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  static int compare(Object a, Object b) {
    if (a instanceof Number || b instanceof Number) {
      return new BigDecimal(a.toString()).compareTo(new BigDecimal(b.toString()));
    }
    if (a instanceof Instant && b instanceof Instant
        || a instanceof LocalDate && b instanceof LocalDate) {
      return ((Comparable) a).compareTo(b);
    }
    throw new AssertionError(
        "spec compares " + a.getClass().getSimpleName() + " with " + b.getClass().getSimpleName());
  }

  /** Value of the §5.1 field called {@code field}, {@code null} when the document has none. */
  static Object valueOf(JobListingDocument d, String field) {
    return switch (field) {
      case "searchable" -> d.searchable();
      case "status" -> d.status();
      case "governorate" -> d.governorate();
      case "locality" -> d.locality();
      case "contractType" -> d.contractType();
      case "workArrangement" -> d.workArrangement();
      case "sectorCode" -> d.sectorCode();
      case "skillCodes" -> d.skillCodes();
      case "occupationCode" -> d.occupationCode();
      case "educationLevel" -> d.educationLevel();
      case "educationRank" -> d.educationRank();
      case "salaryMin" -> d.salaryMin();
      case "salaryMax" -> d.salaryMax();
      case "experienceMin" -> d.experienceMin();
      case "experienceMax" -> d.experienceMax();
      case "deadline" -> d.deadline();
      case "publishedAt" -> d.publishedAt();
      case "employerId" -> d.employerId();
      case "postingSourceType" -> d.postingSourceType();
      default -> throw new AssertionError("unknown index field in a spec: " + field);
    };
  }
}
