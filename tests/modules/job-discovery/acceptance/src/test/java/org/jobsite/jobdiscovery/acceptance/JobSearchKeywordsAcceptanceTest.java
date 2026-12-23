package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.acceptance.support.FakeQueryUnderstandingPort.synonym;
import static org.jobsite.jobdiscovery.acceptance.support.FakeQueryUnderstandingPort.translation;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.crit;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.keywords;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.none;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.posting;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.guest;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.acceptance.support.LogCapture;
import org.jobsite.jobdiscovery.application.query.GetFilterValues;
import org.jobsite.jobdiscovery.domain.model.CodeClause;
import org.jobsite.jobdiscovery.domain.model.FilterValue;
import org.jobsite.jobdiscovery.domain.model.FilterValues;
import org.jobsite.jobdiscovery.domain.model.JobSearchResult;
import org.jobsite.jobdiscovery.domain.model.ReferenceKind;
import org.jobsite.jobdiscovery.domain.model.SearchSuggestion;
import org.jobsite.jobdiscovery.domain.model.SuggestionType;
import org.jobsite.jobdiscovery.domain.model.TextClause;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-12")
@DisplayName("BC-12 keyword and semantic search, suggestions and filter values (slice S3)")
class JobSearchKeywordsAcceptanceTest {

  private JobDiscoveryHarness h;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
  }

  private JobPostingId job(String title) {
    return h.publish(posting(h.newJob()).title(title));
  }

  @Test
  @DisplayName(
      "T-BC12-A04 / AC-BC12-17 / AC-BC12-19 / INV-BC12-08: a synonym finds the equivalent title; an"
          + " exact match ranks above it, boosts 1.0 against 0.7")
  void synonymExpansionAndExactMatchRanking() {
    h.understanding.expand("bookkeeper", synonym("accountant"));
    JobPostingId accountant = job("Accountant");
    JobPostingId bookkeeper = job("Bookkeeper");
    job("Chef");

    Result<JobSearchResult> r = h.search(guest(), keywords("bookkeeper"));

    assertThat(JobDiscoveryHarness.ids(r)).containsExactly(bookkeeper, accountant);
    assertThat(h.understanding.asked()).containsExactly("bookkeeper");
    assertThat(h.understanding.languages()).containsExactly(Language.EN);
    assertThat(h.index.lastSpec().query().should())
        .containsExactlyInAnyOrder(
            new TextClause("bookkeeper", 1.0), new TextClause("accountant", 0.7));
    assertThat(r.value().expansionDegraded()).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC12-A05 / AC-BC12-18: an Arabic keyword finds the English-titled job (TRANSLATION 0.7) and the reverse")
  void crossLanguageExpansion() {
    h.understanding.expand("محاسب", translation("accountant", Language.EN));
    h.understanding.expand("accountant", translation("محاسب", Language.AR));
    JobPostingId english = job("Senior accountant");
    JobPostingId arabic = job("محاسب مالي");
    job("Chef");

    assertThat(h.searchIds(guest(), keywords("محاسب"))).containsExactlyInAnyOrder(english, arabic);
    assertThat(h.index.lastSpec().query().should())
        .contains(new TextClause("accountant", 0.7), new TextClause("محاسب", 1.0));
    assertThat(h.searchIds(guest(), keywords("accountant")))
        .containsExactlyInAnyOrder(english, arabic);
  }

  @Test
  @DisplayName(
      "T-BC12-A04 / INV-BC12-08: related skills and occupations add code clauses with boost 0.7")
  void relatedCodesAreBoosted() {
    h.understanding.expand("bookkeeper", Set.of(new SkillCode("S1")), Set.of(), false);
    JobPostingId bySkill = h.publish(posting(h.newJob()).title("Clerk").skills("S1"));
    job("Chef");

    assertThat(h.searchIds(guest(), keywords("bookkeeper"))).containsExactly(bySkill);
    assertThat(h.index.lastSpec().query().should())
        .contains(new CodeClause("skillCodes", List.of("S1"), 0.7));
  }

  @Test
  @DisplayName("T-BC12-A04: without keywords BC-09 is not asked and the query has no should-clause")
  void noKeywordsNoExpansion() {
    job("Chef");

    assertSuccess(h.search(guest(), none()));

    assertThat(h.understanding.asked()).isEmpty();
    assertThat(h.index.lastSpec().query().should()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC12-A06 / AC-BC12-37 / INV-BC12-11: when BC-09 fails the search falls back to the literal"
          + " keyword, still succeeds, expansionDegraded=true")
  void expansionFailureDegrades() {
    JobPostingId bookkeeper = job("Bookkeeper");
    job("Accountant");

    h.understanding.failWithUnavailable();
    Result<JobSearchResult> failed = h.search(guest(), keywords("bookkeeper"));
    assertThat(JobDiscoveryHarness.ids(failed)).containsExactly(bookkeeper);
    assertThat(failed.value().expansionDegraded()).isTrue();
    assertThat(h.index.lastSpec().query().should())
        .containsExactly(new TextClause("bookkeeper", 1.0));
  }

  @Test
  @DisplayName(
      "T-BC12-A06 / AC-BC12-37: the degraded flag of BC-09 sets expansionDegraded; its terms are still used")
  void degradedFlagFromBcNine() {
    h.understanding.expand("bookkeeper", Set.of(), Set.of(), true, synonym("accountant"));
    JobPostingId accountant = job("Accountant");

    Result<JobSearchResult> r = h.search(guest(), keywords("bookkeeper"));

    assertThat(JobDiscoveryHarness.ids(r)).containsExactly(accountant);
    assertThat(r.value().expansionDegraded()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC12-13: zero results return suggestions: similar terms from the expansion and one"
          + " remove-filter hint per active filter; hits return none")
  void suggestionsForZeroResults() {
    h.understanding.expand("bookkeeper", synonym("accountant"));

    Result<JobSearchResult> empty =
        h.search(
            guest(),
            crit()
                .keywords("bookkeeper")
                .governorate("PS-RBH")
                .contractTypes(ContractType.FULL_TIME)
                .build());

    assertThat(empty.value().items()).isEmpty();
    assertThat(empty.value().suggestions())
        .containsExactlyInAnyOrder(
            new SearchSuggestion(SuggestionType.SIMILAR_TERM, "accountant"),
            new SearchSuggestion(SuggestionType.REMOVE_FILTER, "locations"),
            new SearchSuggestion(SuggestionType.REMOVE_FILTER, "contractTypes"));

    job("Accountant");
    assertThat(h.search(guest(), keywords("bookkeeper")).value().suggestions()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC12-16 / AC-BC12-39 / G1: filter values come from BC-02 lists (sectors, governorates,"
          + " education), kernel contract types and the indexed active skills; trainings are empty")
  void filterValues() {
    h.publish(posting(h.newJob()).skills("S1", "S2"));
    h.publish(posting(h.newJob()).skills("S1", "S9"));

    FilterValues v = assertSuccess(h.bus.ask(new GetFilterValues(Language.EN)));

    assertThat(v.governorates())
        .extracting(FilterValue::code)
        .containsExactly("PS-RBH", "PS-NBS", "PS-HBN");
    assertThat(v.sectors()).extracting(FilterValue::code).containsExactly("IT", "FINANCE");
    assertThat(v.educationLevels()).extracting(FilterValue::code).contains("BACHELOR", "MASTER");
    assertThat(v.contractTypes())
        .extracting(FilterValue::code)
        .containsExactlyInAnyOrder("FULL_TIME", "PART_TIME", "TRAINING", "PROJECT_BASED");
    assertThat(v.skills()).extracting(FilterValue::code).containsExactlyInAnyOrder("S1", "S2");
    assertThat(v.trainings()).isEmpty();
  }

  @Test
  @DisplayName("T-BC12-A29 / package 9.1: filter values are cached and #36 evicts the cache")
  void filterValueCacheIsEvictedByTaxonomyUpdates() {
    assertSuccess(h.bus.ask(new GetFilterValues(Language.EN)));
    int readsAfterFirst = h.taxonomy.filterValueReads();
    assertSuccess(h.bus.ask(new GetFilterValues(Language.EN)));
    assertThat(h.taxonomy.filterValueReads()).isEqualTo(readsAfterFirst);

    h.taxonomy.setValues(ReferenceKind.GOVERNORATE, new FilterValue("PS-GZA", "Gaza"));
    assertThat(assertSuccess(h.bus.ask(new GetFilterValues(Language.EN))).governorates())
        .extracting(FilterValue::code)
        .containsExactly("PS-RBH", "PS-NBS", "PS-HBN");
    assertSuccess(h.taxonomyUpdated());

    assertThat(assertSuccess(h.bus.ask(new GetFilterValues(Language.EN))).governorates())
        .extracting(FilterValue::code)
        .containsExactly("PS-GZA");
  }

  @Test
  @DisplayName("NFR-39 / rule 12: logs never carry the keywords of a search, also when BC-09 fails")
  void keywordsAreNotLogged() {
    job("Accountant");
    h.understanding.failWithUnavailable();
    try (LogCapture logs = new LogCapture()) {
      assertSuccess(h.search(guest(), keywords("zebra-secret-keyword")));
      assertSuccess(h.search(guest(), keywords("zebra-secret-keyword")));

      assertThat(logs.texts()).noneMatch(t -> t.contains("zebra-secret-keyword"));
    }
  }
}
