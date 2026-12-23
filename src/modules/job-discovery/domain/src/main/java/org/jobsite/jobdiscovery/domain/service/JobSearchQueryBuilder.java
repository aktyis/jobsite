package org.jobsite.jobdiscovery.domain.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobdiscovery.domain.model.AnyOfFilter;
import org.jobsite.jobdiscovery.domain.model.CodeClause;
import org.jobsite.jobdiscovery.domain.model.ExpandedQuery;
import org.jobsite.jobdiscovery.domain.model.IndexFilter;
import org.jobsite.jobdiscovery.domain.model.IndexQuerySpec;
import org.jobsite.jobdiscovery.domain.model.IndexSearchSpec;
import org.jobsite.jobdiscovery.domain.model.IndexSort;
import org.jobsite.jobdiscovery.domain.model.QueryTerm;
import org.jobsite.jobdiscovery.domain.model.RangeFilter;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.ShouldClause;
import org.jobsite.jobdiscovery.domain.model.SortOrder;
import org.jobsite.jobdiscovery.domain.model.TermsFilter;
import org.jobsite.jobdiscovery.domain.model.TextClause;

/**
 * Turns criteria into a neutral index query (package 7, trace TS-10): always {@code
 * searchable=true}, one filter per criterion (AND), boosted should-clauses for the expanded terms
 * and the related skills and occupations (INV-BC12-08). {@code trainings} adds nothing (G-XQ-28).
 */
public final class JobSearchQueryBuilder {

  /** Boost of related skill and occupation codes. */
  public static final double RELATED_BOOST = 0.7;

  private final Clock clock;

  public JobSearchQueryBuilder(Clock clock) {
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** The search request for a page; {@code expanded} is {@code null} without keywords. */
  public IndexSearchSpec build(
      SearchCriteria c, ExpandedQuery expanded, SortOrder sort, int from, int size) {
    List<IndexFilter> filters = new ArrayList<>();
    filters.add(new TermsFilter("searchable", List.of("true")));
    filters.addAll(criteriaFilters(c, true));
    return new IndexSearchSpec(
        new IndexQuerySpec(filters, shoulds(expanded)), sortOf(sort), from, size);
  }

  /**
   * The stored query of a saved search: the same filters without {@code searchable} and {@code
   * postedWithin} (a new job always satisfies it, Q-BC12-P11), keywords matched literally.
   */
  public IndexQuerySpec alertQuery(SearchCriteria c) {
    List<ShouldClause> should = new ArrayList<>();
    if (c.keywords() != null) {
      should.add(new TextClause(c.keywords(), 1.0));
    }
    return new IndexQuerySpec(criteriaFilters(c, false), should);
  }

  private List<IndexFilter> criteriaFilters(SearchCriteria c, boolean withPostedWithin) {
    List<IndexFilter> f = new ArrayList<>();
    if (!c.locations().isEmpty()) {
      f.add(new AnyOfFilter(locationFilters(c.locations())));
    }
    SalaryRange salary = c.salaryRange();
    if (salary != null) {
      if (salary.min() != null) {
        f.add(new RangeFilter("salaryMax", salary.min(), null));
      }
      if (salary.max() != null) {
        f.add(new RangeFilter("salaryMin", null, salary.max()));
      }
    }
    if (!c.contractTypes().isEmpty()) {
      f.add(
          new TermsFilter(
              "contractType",
              c.contractTypes().stream().map(ContractType::name).sorted().toList()));
    }
    if (withPostedWithin && c.postedWithin() != null) {
      f.add(new RangeFilter("publishedAt", clock.instant().minus(c.postedWithin().period()), null));
    }
    if (c.deadlineBefore() != null) {
      f.add(new RangeFilter("deadline", null, c.deadlineBefore()));
    }
    if (!c.skills().isEmpty()) {
      f.add(
          new TermsFilter(
              "skillCodes", c.skills().stream().map(SkillCode::value).sorted().toList()));
    }
    if (c.educationLevel() != null) {
      f.add(new RangeFilter("educationRank", null, c.educationLevel().rank()));
    }
    if (c.experienceRange() != null) {
      if (c.experienceRange().minYears() != null) {
        f.add(new RangeFilter("experienceMax", c.experienceRange().minYears(), null));
      }
      if (c.experienceRange().maxYears() != null) {
        f.add(new RangeFilter("experienceMin", null, c.experienceRange().maxYears()));
      }
    }
    if (!c.sectors().isEmpty()) {
      f.add(new TermsFilter("sectorCode", c.sectors().stream().sorted().toList()));
    }
    return f;
  }

  private static List<IndexFilter> locationFilters(Set<Location> locations) {
    return locations.stream()
        .sorted(
            Comparator.comparing(Location::governorateCode)
                .thenComparing(l -> l.localityCode() == null ? "" : l.localityCode()))
        .<IndexFilter>map(l ->
            l.localityCode() == null
                ? new TermsFilter("governorate", List.of(l.governorateCode()))
                : new TermsFilter("locality", List.of(l.localityCode())))
        .toList();
  }

  private static List<ShouldClause> shoulds(ExpandedQuery q) {
    List<ShouldClause> should = new ArrayList<>();
    if (q == null) {
      return should;
    }
    for (QueryTerm t : q.terms()) {
      should.add(new TextClause(t.text(), t.weight()));
    }
    if (!q.relatedSkills().isEmpty()) {
      should.add(
          new CodeClause(
              "skillCodes",
              q.relatedSkills().stream().map(SkillCode::value).sorted().toList(),
              RELATED_BOOST));
    }
    if (!q.relatedOccupations().isEmpty()) {
      should.add(
          new CodeClause(
              "occupationCode",
              q.relatedOccupations().stream().map(OccupationCode::value).sorted().toList(),
              RELATED_BOOST));
    }
    return should;
  }

  private static IndexSort sortOf(SortOrder sort) {
    return switch (sort) {
      case DEADLINE -> new IndexSort("deadline", true);
      case DATE_POSTED -> new IndexSort("publishedAt", false);
      case RELEVANCE_OR_MATCH -> null;
    };
  }
}
