package org.jobsite.content.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.content.integration.support.CmsStubs;
import org.jobsite.content.integration.support.ContentIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * T-BC06-I06 — CMS webhook {@code POST /api/v1/content-cache-evictions} (package §12; header {@code
 * X-Content-Webhook-Secret} vs {@code jobsite.content.cms.webhook-secret}, whole cache evicted,
 * Q-BC06-PL-08): fresh content at once after a valid call (AC-09, AC-22); 401
 * CONTENT_WEBHOOK_UNAUTHORIZED otherwise, cache kept.
 */
class CacheEvictionWebhookIT extends ContentIntegrationTest {

  private static final String SECRET_HEADER = "X-Content-Webhook-Secret";
  private static final JobPostingId JA = id("00000000-0000-4000-b000-00000000000a");
  private static final JobPostingId JB = id("00000000-0000-4000-b000-00000000000b");
  private static final JobPostingId JF = id("00000000-0000-4000-b000-00000000000f");

  private static JobPostingId id(String uuid) {
    return new JobPostingId(UUID.fromString(uuid));
  }

  private MockHttpServletRequestBuilder webhook() {
    return post("/api/v1/content-cache-evictions")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"model\":\"featured-job-posting\",\"ref\":\"511\"}");
  }

  private List<String> latestSlugs() throws Exception {
    MockHttpServletResponse r =
        mvc.perform(get("/api/v1/news-articles/latest").param("lang", "en").param("limit", "5"))
            .andReturn()
            .getResponse();
    assertStatus(r, 200);
    return slugs(body(r));
  }

  /** Warms the cache, then changes the CMS data (new news article, new featured selection). */
  private void warmThenChangeCms() throws Exception {
    assertThat(contentQueries.featuredJobPostingIds()).containsExactly(JB, JA);
    assertThat(latestSlugs()).first().isEqualTo("vocational-training-week");
    cms.localized(CmsStubs.NEWS, "cms/news-articles-changed.json");
    cms.plain(CmsStubs.FEATURED, "cms/featured-job-postings-changed.json");
    assertThat(contentQueries.featuredJobPostingIds()).as("still cached").containsExactly(JB, JA);
  }

  @Test
  @DisplayName(
      "T-BC06-I06 AC-BC06-09 AC-BC06-22 valid secret → 202; the changed featured pick and the new article are served at once")
  void validSecretEvicts() throws Exception {
    warmThenChangeCms();

    MockHttpServletResponse r =
        mvc.perform(webhook().header(SECRET_HEADER, WEBHOOK_SECRET)).andReturn().getResponse();

    assertStatus(r, 202);
    assertThat(contentQueries.featuredJobPostingIds()).containsExactly(JF);
    assertThat(latestSlugs()).first().isEqualTo("cms-fresh-article");
  }

  @Test
  @DisplayName(
      "T-BC06-I06 invalid secret → 401 CONTENT_WEBHOOK_UNAUTHORIZED; the cache is not evicted")
  void invalidSecret() throws Exception {
    warmThenChangeCms();

    assertProblem(
        mvc.perform(webhook().header(SECRET_HEADER, "wrong-secret")).andReturn().getResponse(),
        401,
        "CONTENT_WEBHOOK_UNAUTHORIZED");
    assertThat(contentQueries.featuredJobPostingIds()).containsExactly(JB, JA);
  }

  @Test
  @DisplayName("T-BC06-I06 missing secret header → 401 CONTENT_WEBHOOK_UNAUTHORIZED")
  void missingSecret() throws Exception {
    assertProblem(
        mvc.perform(webhook()).andReturn().getResponse(), 401, "CONTENT_WEBHOOK_UNAUTHORIZED");
  }
}
