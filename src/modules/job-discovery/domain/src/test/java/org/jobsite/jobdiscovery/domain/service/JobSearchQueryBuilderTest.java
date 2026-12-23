package org.jobsite.jobdiscovery.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.domain.Fx.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.domain.model.*;
import org.junit.jupiter.api.Test;

class JobSearchQueryBuilderTest {

  private final JobSearchQueryBuilder builder =
      new JobSearchQueryBuilder(Clock.fixed(T0, ZoneOffset.UTC));

  private static SearchCriteria all() {
    return new SearchCriteria(
        "accountant",
        Set.of(new Location("RAMALLAH", null)),
        new SalaryRange(BigDecimal.valueOf(1000), BigDecimal.valueOf(3000), null),
        Set.of(ContractType.FULL_TIME),
        PostedWithin.LAST_7_DAYS,
        LocalDate.parse("2027-02-01"),
        Set.of(new SkillCode("S1")),
        new EducationLevel("BACHELOR", 3),
        Set.of(new TrainingProgramCode("T1")),
        new ExperienceRange(2, 6),
        Set.of("FIN"));
  }

  @Test
  void u08OneShouldPerTermWithBoostsAndSearchableAlways() {
    ExpandedQuery q =
        new ExpandedQuery(
            List.of(
                new QueryTerm("accountant", Language.EN, TermOrigin.EXACT, 1.0),
                new QueryTerm("bookkeeper", Language.EN, TermOrigin.SYNONYM, 0.7),
                new QueryTerm(
                    "\u0645\u062d\u0627\u0633\u0628", Language.AR, TermOrigin.TRANSLATION, 0.7)),
            Set.of(),
            Set.of(),
            false);
    IndexSearchSpec s =
        builder.build(keywords("accountant"), q, SortOrder.RELEVANCE_OR_MATCH, 0, 20);
    assertThat(s.query().should())
        .containsExactly(
            new TextClause("accountant", 1.0),
            new TextClause("bookkeeper", 0.7),
            new TextClause("\u0645\u062d\u0627\u0633\u0628", 0.7));
    assertThat(s.query().filters()).containsExactly(new TermsFilter("searchable", List.of("true")));
    assertThat(s.sort()).isNull();
    assertThat(s.from()).isZero();
    assertThat(s.size()).isEqualTo(20);
  }

  @Test
  void relatedCodesAreBoostedAtPointSeven() {
    ExpandedQuery q =
        new ExpandedQuery(
            List.of(),
            Set.of(new SkillCode("S2"), new SkillCode("S1")),
            Set.of(new OccupationCode("O1")),
            false);
    IndexSearchSpec s = builder.build(keywords("x"), q, SortOrder.RELEVANCE_OR_MATCH, 5, 7);
    assertThat(s.query().should())
        .containsExactly(
            new CodeClause("skillCodes", List.of("S1", "S2"), 0.7),
            new CodeClause("occupationCode", List.of("O1"), 0.7));
    assertThat(s.from()).isEqualTo(5);
    assertThat(s.size()).isEqualTo(7);
    assertThat(JobSearchQueryBuilder.RELATED_BOOST).isEqualTo(0.7);
  }

  @Test
  void noKeywordsMeansNoShould() {
    assertThat(
            builder
                .build(all().withKeywords(null), null, SortOrder.DEADLINE, 0, 1)
                .query()
                .should())
        .isEmpty();
  }

  @Test
  void u09OneFilterPerFieldTrainingsAddNothing() {
    IndexSearchSpec s = builder.build(all(), null, SortOrder.RELEVANCE_OR_MATCH, 0, 20);
    assertThat(s.query().filters())
        .containsExactly(
            new TermsFilter("searchable", List.of("true")),
            new AnyOfFilter(List.of(new TermsFilter("governorate", List.of("RAMALLAH")))),
            new RangeFilter("salaryMax", BigDecimal.valueOf(1000), null),
            new RangeFilter("salaryMin", null, BigDecimal.valueOf(3000)),
            new TermsFilter("contractType", List.of("FULL_TIME")),
            new RangeFilter("publishedAt", T0.minus(java.time.Duration.ofDays(7)), null),
            new RangeFilter("deadline", null, LocalDate.parse("2027-02-01")),
            new TermsFilter("skillCodes", List.of("S1")),
            new RangeFilter("educationRank", null, 3),
            new RangeFilter("experienceMax", 2, null),
            new RangeFilter("experienceMin", null, 6),
            new TermsFilter("sectorCode", List.of("FIN")));
  }

  @Test
  void openEndedRangesProduceOneSidedFilters() {
    SearchCriteria c =
        new SearchCriteria(
            null,
            Set.of(new Location("RAMALLAH", "BIREH"), new Location("GAZA", null)),
            new SalaryRange(null, BigDecimal.TEN, null),
            null,
            null,
            null,
            null,
            null,
            null,
            new ExperienceRange(null, 4),
            null);
    assertThat(builder.build(c, null, SortOrder.DEADLINE, 0, 1).query().filters())
        .containsExactly(
            new TermsFilter("searchable", List.of("true")),
            new AnyOfFilter(
                List.of(
                    new TermsFilter("governorate", List.of("GAZA")),
                    new TermsFilter("locality", List.of("BIREH")))),
            new RangeFilter("salaryMin", null, BigDecimal.TEN),
            new RangeFilter("experienceMin", null, 4));
    SearchCriteria d =
        new SearchCriteria(
            null,
            null,
            new SalaryRange(BigDecimal.ONE, null, null),
            null,
            null,
            null,
            null,
            null,
            null,
            new ExperienceRange(1, null),
            null);
    assertThat(builder.build(d, null, SortOrder.DEADLINE, 0, 1).query().filters())
        .containsExactly(
            new TermsFilter("searchable", List.of("true")),
            new RangeFilter("salaryMax", BigDecimal.ONE, null),
            new RangeFilter("experienceMax", 1, null));
  }

  @Test
  void u14SortMapping() {
    assertThat(builder.build(keywords("a"), null, SortOrder.DEADLINE, 0, 1).sort())
        .isEqualTo(new IndexSort("deadline", true));
    assertThat(builder.build(keywords("a"), null, SortOrder.DATE_POSTED, 0, 1).sort())
        .isEqualTo(new IndexSort("publishedAt", false));
    assertThat(builder.build(keywords("a"), null, SortOrder.RELEVANCE_OR_MATCH, 0, 1).sort())
        .isNull();
  }

  @Test
  void alertQueryDropsSearchableAndPostedWithinAndMatchesKeywordsLiterally() {
    IndexQuerySpec q = builder.alertQuery(all());
    assertThat(q.should()).containsExactly(new TextClause("accountant", 1.0));
    assertThat(q.filters()).doesNotContain(new TermsFilter("searchable", List.of("true")));
    assertThat(q.filters())
        .noneMatch(f -> f instanceof RangeFilter r && r.field().equals("publishedAt"));
    assertThat(q.filters()).hasSize(10);
    assertThat(builder.alertQuery(all().withKeywords(null)).should()).isEmpty();
  }
}
