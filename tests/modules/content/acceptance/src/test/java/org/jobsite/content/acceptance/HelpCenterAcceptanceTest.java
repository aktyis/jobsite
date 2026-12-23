package org.jobsite.content.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_APPLY;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_DRAFT;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_DRAFT_REF;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_EN_ONLY;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_FIXED_TERM;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_OTP;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_OTP_REF;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_OTP_UPDATED;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_PARTNER_API;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_PARTNER_GUIDE;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_POSTING;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_POSTING_FAQ;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_RETIRED;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_RETIRED_REF;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_WORKING_HOURS;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.acceptance.support.ContentFixtures;
import org.jobsite.content.acceptance.support.ContentHarness;
import org.jobsite.content.application.query.ContextHelpView;
import org.jobsite.content.application.query.GetContextHelp;
import org.jobsite.content.application.query.GetHelpArticle;
import org.jobsite.content.application.query.GetPolicyPage;
import org.jobsite.content.application.query.HelpArticleView;
import org.jobsite.content.application.query.HelpSummaryView;
import org.jobsite.content.application.query.PolicyPageView;
import org.jobsite.content.application.query.SearchHelp;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S4 — SearchHelp, GetHelpArticle, GetContextHelp, GetPolicyPage (US-75, US-76 AC1, US-77,
 * US-03 AC3; INV-01, INV-02, INV-09). The fake CMS returns retired and draft help items, so their
 * absence shows the application's visibility re-check.
 */
@Tag("BC-06")
class HelpCenterAcceptanceTest {

  private final ContentHarness content = new ContentHarness();

  private List<String> searchSlugs(
      String q, String topic, AudienceRole role, HelpKind kind, Language lang) {
    Page<HelpSummaryView> page =
        assertSuccess(content.bus.ask(new SearchHelp(q, topic, role, kind, lang, 0, 50)));
    return page.items().stream().map(HelpSummaryView::slug).toList();
  }

  // ------------------------------------------------------------------ AC-10 kinds

  @Test
  @DisplayName(
      "T-BC06-A08 AC-BC06-10 SearchHelp(kind=LAW_REGULATION) lists the laws and regulations; retired excluded")
  void laws() {
    assertThat(searchSlugs(null, null, null, HelpKind.LAW_REGULATION, Language.EN))
        .containsExactly(H_WORKING_HOURS)
        .doesNotContain(H_RETIRED);
  }

  @Test
  @DisplayName(
      "T-BC06-A08 AC-BC06-10 SearchHelp(kind=CONTRACT_TYPE) lists the contract-type regulations; draft excluded")
  void contractTypes() {
    assertThat(searchSlugs(null, null, null, HelpKind.CONTRACT_TYPE, Language.EN))
        .containsExactly(H_FIXED_TERM)
        .doesNotContain(H_DRAFT);
  }

  @Test
  @DisplayName("AC-BC06-10 SearchHelp(kind=FAQ) lists the FAQs")
  void faqs() {
    assertThat(searchSlugs(null, null, null, HelpKind.FAQ, Language.EN))
        .containsExactlyInAnyOrder(H_OTP, H_POSTING_FAQ);
  }

  @Test
  @DisplayName("AC-BC06-10 help summaries carry ref, slug and kind")
  void summaryFields() {
    Page<HelpSummaryView> page =
        assertSuccess(
            content.bus.ask(
                new SearchHelp(null, null, null, HelpKind.LAW_REGULATION, Language.EN, 0, 10)));

    assertThat(page.items())
        .singleElement()
        .satisfies(h -> {
          assertThat(h.ref()).isEqualTo("h-202");
          assertThat(h.slug()).isEqualTo(H_WORKING_HOURS);
          assertThat(h.kind()).isEqualTo(HelpKind.LAW_REGULATION);
          assertThat(h.title()).isEqualTo("Working hours under the Labour Law");
        });
  }

  // ------------------------------------------------------------------ AC-11 topic + role

  @Test
  @DisplayName(
      "T-BC06-A09 AC-BC06-11 SearchHelp(topic job-posting, role EMPLOYER) returns only employer or ALL audience items")
  void topicAndEmployerRole() {
    assertThat(searchSlugs(null, "job-posting", AudienceRole.EMPLOYER, null, Language.EN))
        .containsExactlyInAnyOrder(H_POSTING, H_POSTING_FAQ)
        .doesNotContain(H_APPLY, H_PARTNER_API);
  }

  @Test
  @DisplayName("AC-BC06-11 role JOB_SEEKER and role PARTNER filter the same topic")
  void seekerAndPartnerRoles() {
    assertThat(searchSlugs(null, "job-posting", AudienceRole.JOB_SEEKER, null, Language.EN))
        .containsExactlyInAnyOrder(H_APPLY, H_POSTING_FAQ);
    assertThat(searchSlugs(null, "job-posting", AudienceRole.PARTNER, null, Language.EN))
        .containsExactlyInAnyOrder(H_PARTNER_API, H_POSTING_FAQ);
  }

  // ------------------------------------------------------------------ AC-12 keyword AR / EN

  @Test
  @DisplayName(
      "T-BC06-A10 AC-BC06-12 SearchHelp(q=\"عقد\", AR) finds the contract-type article; retired and draft excluded")
  void arabicKeyword() {
    assertThat(searchSlugs("عقد", null, null, null, Language.AR))
        .containsExactly(H_FIXED_TERM)
        .doesNotContain(H_RETIRED, H_DRAFT);
  }

  @Test
  @DisplayName(
      "T-BC06-A10 AC-BC06-12 SearchHelp(q=\"contract\", EN) finds the contract-type article")
  void englishKeyword() {
    assertThat(searchSlugs("contract", null, null, null, Language.EN))
        .containsExactly(H_FIXED_TERM);
  }

  @Test
  @DisplayName(
      "SearchHelp with a keyword blank after trim or longer than 100 fails CONTENT_INVALID_QUERY")
  void invalidKeyword() {
    assertFailure(
        content.bus.ask(new SearchHelp("  ", null, null, null, Language.EN, 0, 20)),
        "CONTENT_INVALID_QUERY");
    assertFailure(
        content.bus.ask(new SearchHelp("a".repeat(101), null, null, null, Language.EN, 0, 20)),
        "CONTENT_INVALID_QUERY");
    assertFailure(
        content.bus.ask(new SearchHelp("contract", null, null, null, Language.EN, 0, 101)),
        "CONTENT_INVALID_QUERY");
  }

  // ------------------------------------------------------------------ AC-13 context help

  @Test
  @DisplayName(
      "T-BC06-A11 AC-BC06-13 GetContextHelp(job-posting-form, salaryRange) returns the field-level help")
  void fieldHelp() {
    ContextHelpView view =
        assertSuccess(
            content.bus.ask(new GetContextHelp("job-posting-form", "salaryRange", Language.EN)));

    assertThat(view.pageKey()).isEqualTo("job-posting-form");
    assertThat(view.fieldKey()).isEqualTo("salaryRange");
    assertThat(view.title()).isEqualTo("Salary range");
    assertThat(view.language()).isEqualTo(Language.EN);
  }

  @Test
  @DisplayName(
      "T-BC06-A11 AC-BC06-13 an unknown field of a known page falls back to the page-level help")
  void pageFallback() {
    ContextHelpView view =
        assertSuccess(
            content.bus.ask(new GetContextHelp("job-posting-form", "benefits", Language.AR)));

    assertThat(view.fieldKey()).isNull();
    assertThat(view.title()).isEqualTo("نشر وظيفة");
  }

  @Test
  @DisplayName("AC-BC06-13 no field key returns the page-level help")
  void pageLevel() {
    ContextHelpView view =
        assertSuccess(content.bus.ask(new GetContextHelp("job-posting-form", null, Language.EN)));

    assertThat(view.fieldKey()).isNull();
    assertThat(view.title()).isEqualTo("Posting a job");
  }

  @Test
  @DisplayName("T-BC06-A11 AC-BC06-13 an unknown page fails CONTENT_NOT_FOUND")
  void unknownPage() {
    assertFailure(
        content.bus.ask(new GetContextHelp("no-such-page", "salaryRange", Language.EN)),
        "CONTENT_NOT_FOUND");
  }

  // ------------------------------------------------------------------ AC-14 / AC-15

  @Test
  @DisplayName("T-BC06-A12 AC-BC06-14 GetHelpArticle by slug carries lastUpdatedAt, slug and ref")
  void lastUpdatedBySlug() {
    HelpArticleView view = assertSuccess(content.bus.ask(new GetHelpArticle(H_OTP, Language.EN)));

    assertThat(view.lastUpdatedAt()).isEqualTo(H_OTP_UPDATED);
    assertThat(view.slug()).isEqualTo(H_OTP);
    assertThat(view.ref()).isEqualTo(H_OTP_REF);
    assertThat(view.kind()).isEqualTo(HelpKind.FAQ);
    assertThat(view.title()).isEqualTo("I did not receive the OTP code");
  }

  @Test
  @DisplayName("T-BC06-A12 AC-BC06-14 GetHelpArticle by ref (AR) carries lastUpdatedAt")
  void lastUpdatedByRef() {
    HelpArticleView view =
        assertSuccess(content.bus.ask(new GetHelpArticle(H_OTP_REF, Language.AR)));

    assertThat(view.slug()).isEqualTo(H_OTP);
    assertThat(view.language()).isEqualTo(Language.AR);
    assertThat(view.lastUpdatedAt()).isEqualTo(H_OTP_UPDATED);
  }

  @Test
  @DisplayName("AC-BC06-14 INV-02 an EN-only help article requested in AR is returned in EN")
  void helpLanguageFallback() {
    HelpArticleView view =
        assertSuccess(content.bus.ask(new GetHelpArticle(H_EN_ONLY, Language.AR)));

    assertThat(view.language()).isEqualTo(Language.EN);
    assertThat(view.availableLanguages()).containsExactly(Language.EN);
    assertThat(view.lastUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName(
      "T-BC06-A12 AC-BC06-15 a retired help article fails CONTENT_NOT_FOUND by slug and by ref")
  void retiredNotFound() {
    assertFailure(content.bus.ask(new GetHelpArticle(H_RETIRED, Language.EN)), "CONTENT_NOT_FOUND");
    assertFailure(
        content.bus.ask(new GetHelpArticle(H_RETIRED_REF, Language.AR)), "CONTENT_NOT_FOUND");
  }

  @Test
  @DisplayName("AC-BC06-15 a draft or unknown help article fails CONTENT_NOT_FOUND")
  void draftAndUnknownNotFound() {
    assertFailure(content.bus.ask(new GetHelpArticle(H_DRAFT, Language.EN)), "CONTENT_NOT_FOUND");
    assertFailure(
        content.bus.ask(new GetHelpArticle(H_DRAFT_REF, Language.EN)), "CONTENT_NOT_FOUND");
    assertFailure(
        content.bus.ask(new GetHelpArticle("no-such-help", Language.EN)), "CONTENT_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "AC-BC06-15 a help article retired in the CMS after it was served disappears from search and lookup once the cache refreshes")
  void retiredLater() {
    assertSuccess(content.bus.ask(new GetHelpArticle(H_PARTNER_GUIDE, Language.EN)));
    content.cms.replaceHelp(
        new ContentRef("h-209"),
        ContentFixtures.help(
            "h-209",
            H_PARTNER_GUIDE,
            HelpKind.HELP,
            "partners",
            Set.of(org.jobsite.content.domain.model.AudienceRole.PARTNER),
            Language.EN,
            Set.of(Language.EN),
            "Partner onboarding guide",
            "<p>Steps for partners.</p>",
            List.of(),
            PublicationStatus.PUBLISHED,
            true,
            ContentFixtures.T0));
    content.clock.advance(ContentHarness.TTL.plusSeconds(1));

    assertFailure(
        content.bus.ask(new GetHelpArticle(H_PARTNER_GUIDE, Language.EN)), "CONTENT_NOT_FOUND");
    assertThat(searchSlugs(null, "partners", null, null, Language.EN))
        .doesNotContain(H_PARTNER_GUIDE);
  }

  // ------------------------------------------------------------------ AC-21 policy pages

  @Test
  @DisplayName(
      "T-BC06-A17 AC-BC06-21 GetPolicyPage(PRIVACY_POLICY, AR) returns title, body and lastUpdatedAt")
  void privacyArabic() {
    PolicyPageView view =
        assertSuccess(
            content.bus.ask(new GetPolicyPage(PolicyPageKey.PRIVACY_POLICY, Language.AR)));

    assertThat(view.key()).isEqualTo(PolicyPageKey.PRIVACY_POLICY);
    assertThat(view.language()).isEqualTo(Language.AR);
    assertThat(view.title()).isEqualTo("سياسة الخصوصية");
    assertThat(view.bodyHtml()).contains("نجمع بياناتك");
    assertThat(view.lastUpdatedAt()).isEqualTo(ContentFixtures.days(30));
  }

  @Test
  @DisplayName(
      "AC-BC06-21 INV-06 GetPolicyPage(PRIVACY_POLICY, EN) returns the sanitized English version")
  void privacyEnglish() {
    PolicyPageView view =
        assertSuccess(
            content.bus.ask(new GetPolicyPage(PolicyPageKey.PRIVACY_POLICY, Language.EN)));

    assertThat(view.language()).isEqualTo(Language.EN);
    assertThat(view.title()).isEqualTo("Privacy policy");
    assertThat(view.bodyHtml()).contains("keep it for two years");
    assertThat(view.bodyHtml())
        .as("S-4 plan rule 4: policy bodies are sanitized too")
        .doesNotContainIgnoringCase("<script")
        .doesNotContainIgnoringCase("onclick")
        .doesNotContain("track()")
        .contains("Contact the data officer.");
    assertThat(view.lastUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("AC-BC06-21 GetPolicyPage(COOKIE_POLICY) is served in Arabic and English")
  void cookiePolicy() {
    PolicyPageView en =
        assertSuccess(content.bus.ask(new GetPolicyPage(PolicyPageKey.COOKIE_POLICY, Language.EN)));
    PolicyPageView ar =
        assertSuccess(content.bus.ask(new GetPolicyPage(PolicyPageKey.COOKIE_POLICY, Language.AR)));

    assertThat(en.title()).isEqualTo("Cookie policy");
    assertThat(ar.title()).isEqualTo("سياسة ملفات الارتباط");
    assertThat(en.lastUpdatedAt()).isEqualTo(ContentFixtures.days(25));
  }

  @Test
  @DisplayName("GetPolicyPage for a page missing in the CMS fails CONTENT_NOT_FOUND")
  void policyMissing() {
    ContentHarness empty = new ContentHarness(false);
    assertFailure(
        empty.bus.ask(new GetPolicyPage(PolicyPageKey.PRIVACY_POLICY, Language.EN)),
        "CONTENT_NOT_FOUND");
  }
}
