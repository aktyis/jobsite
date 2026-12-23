package org.jobsite.content.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.jobsite.content.application.ContentCache;
import org.jobsite.content.contracts.api.ContentQueries;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base of the BC-06 integration tests (Foundations §10.5): profile {@code it}, stub security,
 * Flyway per schema on the singleton PostgreSQL container, MockMvc with the real security filter
 * chain, and {@code jobsite.adapters.content-reader=cms}: the real {@code HeadlessCmsContentReader}
 * against a WireMock CMS in the Strapi v4 shape ({@link CmsStubs}, Q-BC06-PL-16). Before each test
 * the WireMock data set is reset and the content cache emptied ({@link ContentCache#evictAll()}).
 */
@SpringBootTest(
    classes = ContentTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "jobsite.security.mode=stub",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms",
      "jobsite.adapters.content-reader=cms",
      "jobsite.content.public-base-url=" + ContentIntegrationTest.PUBLIC_BASE_URL,
      "jobsite.content.cache-ttl=PT60S",
      "jobsite.content.cache-max-stale=PT24H",
      "jobsite.content.featured-jobs.max=20",
      "jobsite.content.embed-allowed-hosts=www.youtube.com,www.youtube-nocookie.com",
      "jobsite.content.cms.api-token=" + ContentIntegrationTest.CMS_TOKEN,
      "jobsite.content.cms.webhook-secret=" + ContentIntegrationTest.WEBHOOK_SECRET,
      "jobsite.content.cms.connect-timeout=PT2S",
      "jobsite.content.cms.read-timeout=PT3S"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-06")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class ContentIntegrationTest {

  public static final String PUBLIC_BASE_URL = "https://jobsite.example";
  public static final String CMS_TOKEN = "it-cms-token";
  public static final String WEBHOOK_SECRET = "it-webhook-secret-0123456789";
  public static final String STUB_USER = "X-Stub-User";
  public static final String JOB_SEEKER = "00000000-0000-4000-a000-000000005e01;roles=JOB_SEEKER";
  public static final String EMPLOYER_OWNER =
      "00000000-0000-4000-a000-00000000e001;roles=EMPLOYER_OWNER";
  public static final String EMPLOYER_RECRUITER =
      "00000000-0000-4000-a000-00000000e002;roles=EMPLOYER_RECRUITER";
  public static final String ADMIN_MFA =
      "00000000-0000-4000-a000-00000000ad01;roles=ADMIN;mfa=true";
  public static final String EDITOR_MFA =
      "00000000-0000-4000-a000-00000000ad02;roles=CONTENT_EDITOR;mfa=true";
  public static final String EDITOR_NO_MFA =
      "00000000-0000-4000-a000-00000000ad02;roles=CONTENT_EDITOR;mfa=false";

  protected static final WireMockServer CMS =
      new WireMockServer(WireMockConfiguration.options().dynamicPort());

  static {
    CMS.start();
  }

  @DynamicPropertySource
  static void cmsBaseUrl(DynamicPropertyRegistry registry) {
    registry.add("jobsite.content.cms.base-url", CMS::baseUrl);
  }

  protected final CmsStubs cms = new CmsStubs(CMS);

  @Autowired protected JdbcClient jdbc;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper objectMapper;
  @Autowired protected ContentQueries contentQueries;
  @Autowired protected ContentCache contentCache;

  @BeforeEach
  void freshCmsAndCache() {
    cms.defaults();
    contentCache.evictAll();
  }

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  protected JsonNode body(MockHttpServletResponse response) throws Exception {
    return objectMapper.readTree(response.getContentAsByteArray());
  }

  protected void assertStatus(MockHttpServletResponse response, int status) throws Exception {
    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
  }

  protected void assertProblem(MockHttpServletResponse response, int status, String code)
      throws Exception {
    assertStatus(response, status);
    assertThat(response.getContentType()).startsWith("application/problem+json");
    assertThat(body(response).path("code").asText()).isEqualTo(code);
  }

  /** The {@code slug} of every element of a JSON array. */
  protected static List<String> slugs(JsonNode array) {
    List<String> slugs = new ArrayList<>();
    array.forEach(n -> slugs.add(n.path("slug").asText()));
    return slugs;
  }
}
