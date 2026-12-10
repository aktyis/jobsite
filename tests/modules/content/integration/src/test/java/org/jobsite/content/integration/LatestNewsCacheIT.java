package org.jobsite.content.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jobsite.content.integration.support.CmsStubs;
import org.jobsite.content.integration.support.ContentIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * T-BC06-I05 — {@code GET /api/v1/news-articles/latest} served from the warm cache while the CMS
 * answers in 2 s (AC-08, US-04 AC3). Timing per Q-BC06-PL-18: warm once, median of 5 calls < 300
 * ms. Also the endpoint contract of slice S1: Cache-Control, 400 for limit / lang, 503 cold + CMS
 * down.
 */
class LatestNewsCacheIT extends ContentIntegrationTest {

  private MockHttpServletResponse latest() throws Exception {
    return mvc.perform(get("/api/v1/news-articles/latest").param("lang", "en").param("limit", "5"))
        .andReturn()
        .getResponse();
  }

  @Test
  @DisplayName(
      "T-BC06-I05 AC-BC06-08 with a warm cache and CMS latency 2 s the median of 5 responses is < 300 ms")
  void servedFromCache() throws Exception {
    cms.delayed(CmsStubs.NEWS, "cms/news-articles.json", 2000);
    MockHttpServletResponse warm = latest();
    assertStatus(warm, 200);
    String warmBody = warm.getContentAsString();

    List<Long> millis = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      long start = System.nanoTime();
      MockHttpServletResponse r = latest();
      millis.add((System.nanoTime() - start) / 1_000_000);
      assertStatus(r, 200);
      assertThat(r.getContentAsString()).isEqualTo(warmBody);
    }
    Collections.sort(millis);

    assertThat(millis.get(2)).as("median of %s ms", millis).isLessThan(300);
    assertThat(slugs(body(warm))).first().isEqualTo("vocational-training-week");
  }

  @Test
  @DisplayName("AC-BC06-08 public reads set Cache-Control: public, max-age=60")
  void cacheControl() throws Exception {
    MockHttpServletResponse r = latest();

    assertStatus(r, 200);
    assertThat(r.getHeader("Cache-Control")).contains("public").contains("max-age=60");
  }

  @Test
  @DisplayName(
      "slice plan S1: limit outside 1–20 or an unsupported lang → 400 CONTENT_INVALID_QUERY")
  void invalidParameters() throws Exception {
    assertProblem(
        mvc.perform(get("/api/v1/news-articles/latest").param("limit", "21").param("lang", "en"))
            .andReturn()
            .getResponse(),
        400,
        "CONTENT_INVALID_QUERY");
    assertProblem(
        mvc.perform(get("/api/v1/news-articles/latest").param("lang", "xx"))
            .andReturn()
            .getResponse(),
        400,
        "CONTENT_INVALID_QUERY");
  }

  @Test
  @DisplayName("AC-BC06-09 CMS down with a cold cache → 503 CONTENT_SOURCE_UNAVAILABLE")
  void cmsDownCold() throws Exception {
    cms.down(CmsStubs.NEWS);

    assertProblem(latest(), 503, "CONTENT_SOURCE_UNAVAILABLE");
  }

  @Test
  @DisplayName("AC-BC06-09 CMS down after warm-up: the cached latest news are still served (200)")
  void cmsDownWarm() throws Exception {
    MockHttpServletResponse warm = latest();
    assertStatus(warm, 200);

    cms.down(CmsStubs.NEWS);
    MockHttpServletResponse again = latest();

    assertStatus(again, 200);
    assertThat(again.getContentAsString()).isEqualTo(warm.getContentAsString());
  }
}
