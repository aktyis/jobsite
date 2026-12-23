package org.jobsite.jobdiscovery.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.domain.Fx.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobdiscovery.domain.model.*;
import org.junit.jupiter.api.Test;

class SmallServicesTest {

  @Test
  void u10SuggestSimilarTermsAndRemoveFilters() {
    SearchCriteria c =
        new SearchCriteria(
            "accountant",
            Set.of(new Location("RAMALLAH", null)),
            null,
            Set.of(ContractType.FULL_TIME),
            null,
            null,
            null,
            null,
            null,
            null,
            null);
    ExpandedQuery q =
        new ExpandedQuery(
            List.of(
                new QueryTerm("accountant", Language.EN, TermOrigin.EXACT, 1.0),
                new QueryTerm("bookkeeper", Language.EN, TermOrigin.SYNONYM, 0.7),
                new QueryTerm("bookkeeper", Language.EN, TermOrigin.SYNONYM, 0.7)),
            Set.of(),
            Set.of(),
            false);
    assertThat(new NoResultSuggester().suggest(c, q))
        .containsExactly(
            new SearchSuggestion(SuggestionType.SIMILAR_TERM, "bookkeeper"),
            new SearchSuggestion(SuggestionType.REMOVE_FILTER, "locations"),
            new SearchSuggestion(SuggestionType.REMOVE_FILTER, "contractTypes"));
  }

  @Test
  void suggestEveryFilterKindInOrder() {
    SearchCriteria c =
        new SearchCriteria(
            null,
            Set.of(new Location("G", null)),
            new SalaryRange(BigDecimal.ONE, null, null),
            Set.of(ContractType.FULL_TIME),
            PostedWithin.LAST_7_DAYS,
            java.time.LocalDate.now(),
            Set.of(new SkillCode("S")),
            new EducationLevel("B", 1),
            Set.of(new TrainingProgramCode("T")),
            new ExperienceRange(1, 2),
            Set.of("FIN"));
    assertThat(new NoResultSuggester().suggest(c, null))
        .extracting(SearchSuggestion::value)
        .containsExactly(
            "locations",
            "salaryRange",
            "contractTypes",
            "postedWithin",
            "deadlineBefore",
            "skills",
            "educationLevel",
            "trainings",
            "experienceRange",
            "sectors");
    assertThat(new NoResultSuggester().suggest(empty(), null)).isEmpty();
  }

  @Test
  void u13SeoTitleDescriptionPath() {
    JobListingDocument d = listing(1, T0);
    SeoData seo = new SeoDataFactory().of(d);
    assertThat(seo.title()).isEqualTo("Accountant \u2013 ACME");
    assertThat(seo.canonicalPath()).isEqualTo("/jobs/" + d.jobPostingId().value());
    assertThat(seo.description()).isEqualTo("Books");
  }

  @Test
  void seoDescriptionBoundary160And161() {
    JobListingDocument d = listing(1, T0);
    String s160 = "x".repeat(160);
    String s161 = "x".repeat(161);
    var f = new SeoDataFactory();
    assertThat(f.of(withSummary(d, s160)).description()).isEqualTo(s160);
    assertThat(f.of(withSummary(d, s161)).description()).isEqualTo(s160);
    assertThat(f.of(withSummary(d, null)).description()).isEmpty();
    assertThat(SeoDataFactory.DESCRIPTION_LENGTH).isEqualTo(160);
  }

  @Test
  void seoTitleWithoutCompany() {
    JobListingDocument d = listing(1, T0);
    JobListingDocument noCompany =
        new JobListingDocument(
            d.jobPostingId(),
            d.status(),
            d.visibility(),
            d.searchable(),
            d.title(),
            d.titleLanguage(),
            d.summary(),
            d.employerId(),
            null,
            null,
            false,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            T0);
    assertThat(new SeoDataFactory().of(noCompany).title()).isEqualTo("Accountant");
  }

  private static JobListingDocument withSummary(JobListingDocument d, String summary) {
    return new JobListingDocument(
        d.jobPostingId(),
        d.status(),
        d.visibility(),
        d.searchable(),
        d.title(),
        d.titleLanguage(),
        summary,
        d.employerId(),
        d.companyName(),
        d.logoUrl(),
        d.hasVerifiedBadge(),
        d.badgeEventAt(),
        d.sectorCode(),
        d.governorate(),
        d.locality(),
        d.workArrangement(),
        d.contractType(),
        d.salaryMin(),
        d.salaryMax(),
        d.salaryCurrency(),
        d.occupationCode(),
        d.skillCodes(),
        d.educationLevel(),
        d.educationRank(),
        d.experienceMin(),
        d.experienceMax(),
        d.deadline(),
        d.publishedAt(),
        d.postingSourceType(),
        d.sourceName(),
        d.backlinkUrl(),
        d.schemaOrgJsonLd(),
        d.lastEventAt());
  }

  @Test
  void u15ViewerResolution() {
    var r = new ViewerResolver();
    UUID g = UUID.randomUUID();
    assertThat(r.resolve(Actor.guest(), g.toString())).isEqualTo(new GuestViewer(g));
    assertThat(r.resolve(Actor.guest(), " " + g + " ")).isEqualTo(new GuestViewer(g));
    assertThat(r.resolve(Actor.guest(), "not-a-uuid")).isEqualTo(new GuestViewer(null));
    assertThat(r.resolve(Actor.guest(), null)).isEqualTo(new GuestViewer(null));
    assertThat(r.resolve(Actor.guest(), "  ")).isEqualTo(new GuestViewer(null));
    assertThat(r.resolve(Actor.system(), null)).isEqualTo(new GuestViewer(null));
    UserAccountId u = new UserAccountId(UUID.randomUUID());
    assertThat(r.resolve(Actor.user(u, Set.of(Role.JOB_SEEKER), false), null))
        .isEqualTo(new SeekerViewer(JobSeekerId.forUserAccount(u)));
    UserAccountId e = new UserAccountId(UUID.randomUUID());
    assertThat(r.resolve(Actor.user(e, Set.of(Role.EMPLOYER_OWNER), false), g.toString()))
        .isEqualTo(new OtherUserViewer(e));
    assertThat(r.parse(g.toString())).isEqualTo(g);
  }

  @Test
  void u17RankOrdersByPercentageThenRelevance() {
    var hits =
        List.of(1, 2, 3, 4, 5).stream().map(n -> new IndexHit(listing(n, T0), 10 - n)).toList();
    Map<org.jobsite.buildingblocks.sharedkernel.JobPostingId, Integer> pct =
        Map.of(job(3), 90, job(1), 45, job(5), 70);
    assertThat(new MatchRanker().rank(hits, pct))
        .extracting(h -> h.document().jobPostingId())
        .containsExactly(job(3), job(5), job(1), job(2), job(4));
  }

  @Test
  void rankTiesKeepRelevanceOrderAndEmptyStaysEmpty() {
    var hits = List.of(new IndexHit(listing(1, T0), 3), new IndexHit(listing(2, T0), 2));
    assertThat(new MatchRanker().rank(hits, Map.of(job(1), 50, job(2), 50)))
        .extracting(h -> h.document().jobPostingId())
        .containsExactly(job(1), job(2));
    assertThat(new MatchRanker().rank(List.of(), Map.of())).isEmpty();
  }

  @Test
  void matcherNeedsEveryConditionToHold() {
    var m = new SavedSearchMatcher();
    SavedSearch on =
        SavedSearch.create(
                new SavedSearchId(UUID.randomUUID()),
                seeker(1),
                new SavedSearchName("n"),
                keywords("a"),
                new AlertSetting(true, AlertDelivery.IMMEDIATE),
                false,
                T0)
            .value();
    assertThat(m.shouldEmit(on, false, true, false)).isTrue();
    assertThat(m.shouldEmit(on, true, true, false)).isFalse();
    assertThat(m.shouldEmit(on, false, false, false)).isFalse();
    assertThat(m.shouldEmit(on, false, true, true)).isFalse();
    on.suspendAlerts();
    assertThat(m.shouldEmit(on, false, true, false)).isFalse();
    SavedSearch off =
        SavedSearch.create(
                new SavedSearchId(UUID.randomUUID()),
                seeker(1),
                new SavedSearchName("n"),
                keywords("a"),
                new AlertSetting(false, AlertDelivery.IMMEDIATE),
                false,
                T0)
            .value();
    assertThat(m.shouldEmit(off, false, true, false)).isFalse();
  }
}
