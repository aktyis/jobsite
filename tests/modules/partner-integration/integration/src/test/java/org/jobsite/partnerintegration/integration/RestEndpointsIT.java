package org.jobsite.partnerintegration.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.integration.support.FakeContentQueries;
import org.jobsite.partnerintegration.integration.support.PartnerIntegrationIntegrationTest;
import org.jobsite.partnerintegration.integration.support.StubJobSchemaCompliance;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/**
 * Package §12 REST endpoints with the real filter chain (stub security, Foundations §8.2; plan
 * rules 6 and 7). JSON names follow the package DTOs; transform JSON per Q-BC08-P17; extensions
 * {@code missingFields} (422, Q-BC08-P08) and {@code maxBytes}/{@code maxRows} (413,
 * P3-HTTP-STATUS).
 */
class RestEndpointsIT extends PartnerIntegrationIntegrationTest {

  private static final String BASE = "/api/v1/partners";

  /** {@code mappings} JSON of the standard fixture mapping, optionally without some fields. */
  private static String mappingsJson(StandardField... skip) {
    Set<StandardField> s = Set.of(skip);
    List<String> m = new ArrayList<>();
    if (!s.contains(StandardField.IDENTIFIER)) {
      m.add("{\"partnerField\":\"job_id\",\"standardField\":\"IDENTIFIER\"}");
    }
    m.add("{\"partnerField\":\"title\",\"standardField\":\"TITLE\"}");
    m.add("{\"partnerField\":\"details\",\"standardField\":\"DESCRIPTION\"}");
    m.add(
        "{\"partnerField\":\"posted\",\"standardField\":\"DATE_POSTED\","
            + "\"transform\":{\"type\":\"DATE_FORMAT\",\"pattern\":\"dd/MM/yyyy\"}}");
    if (!s.contains(StandardField.VALID_THROUGH)) {
      m.add(
          "{\"partnerField\":\"deadline\",\"standardField\":\"VALID_THROUGH\","
              + "\"transform\":{\"type\":\"DATE_FORMAT\",\"pattern\":\"dd/MM/yyyy\"}}");
    }
    m.add(
        "{\"partnerField\":\"type\",\"standardField\":\"EMPLOYMENT_TYPE\","
            + "\"transform\":{\"type\":\"ENUM_LOOKUP\",\"table\":{\"Full time\":\"FULL_TIME\",\"تدريب\":\"INTERN\"}}}");
    m.add("{\"partnerField\":\"city\",\"standardField\":\"JOB_LOCATION_GOVERNORATE\"}");
    if (!s.contains(StandardField.URL)) {
      m.add("{\"partnerField\":\"link\",\"standardField\":\"URL\"}");
    }
    m.add(
        "{\"partnerField\":\"skills\",\"standardField\":\"SKILLS\","
            + "\"transform\":{\"type\":\"SPLIT_LIST\",\"separator\":\"|\"}}");
    return "{\"mappings\":[" + String.join(",", m) + "]}";
  }

  private static String registrationJson(String website, String organizationName) {
    return "{"
        + (organizationName == null ? "" : "\"organizationName\":\"" + organizationName + "\",")
        + "\"website\":\""
        + website
        + "\",\"contactName\":\""
        + CONTACT_NAME
        + "\",\"contactEmail\":\""
        + CONTACT_EMAIL
        + "\",\"contactPhone\":\""
        + CONTACT_PHONE
        + "\"}";
  }

  private static List<String> texts(JsonNode array) {
    List<String> out = new ArrayList<>();
    array.forEach(n -> out.add(n.asText()));
    return out;
  }

  private MockHttpServletResponse call(RequestBuilder request) throws Exception {
    return mvc.perform(request).andReturn().getResponse();
  }

  private MockHttpServletResponse upload(Partner p, String stub, byte[] content, Boolean ignore)
      throws Exception {
    MockMultipartHttpServletRequestBuilder b =
        multipart(BASE + "/" + p.id().value() + "/imports")
            .file(new MockMultipartFile("file", "jobs.csv", "text/csv", content));
    if (ignore != null) {
      b.param("ignoreUnchangedHash", ignore.toString());
    }
    return call(b.header(STUB_HEADER, stub));
  }

  // ------------------------------------------------------------------ S1 registration, read

  @Test
  @DisplayName(
      "AC-BC08-01 AC-BC08-15 POST /partners as PARTNER: 201 {partnerId, status REGISTERED} + Location; same user again -> 409 PARTNER_INTEGRATION_USER_ALREADY_PARTNER; same website (other case) by another user -> 409 PARTNER_INTEGRATION_DUPLICATE_WEBSITE; missing organizationName -> 400")
  void registerEndpoint() throws Exception {
    UserAccountId user = newUser();
    String website = newWebsite();

    MockHttpServletResponse created =
        call(
            post(BASE)
                .header(STUB_HEADER, stubUser(user, "PARTNER", false))
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(website, "Rest Partner")));

    assertThat(created.getStatus()).as(created.getContentAsString()).isEqualTo(201);
    JsonNode body = body(created);
    String id = body.path("partnerId").asText();
    assertThat(UUID.fromString(id)).isNotNull();
    assertThat(body.path("status").asText()).isEqualTo("REGISTERED");
    assertThat(created.getHeader("Location")).endsWith(BASE + "/" + id);

    assertProblem(
        call(
            post(BASE)
                .header(STUB_HEADER, stubUser(user, "PARTNER", false))
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(newWebsite(), "Second"))),
        409,
        "PARTNER_INTEGRATION_USER_ALREADY_PARTNER");
    assertProblem(
        call(
            post(BASE)
                .header(STUB_HEADER, stubUser(newUser(), "PARTNER", false))
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(website.replace("https://it-", "https://IT-"), "Copy"))),
        409,
        "PARTNER_INTEGRATION_DUPLICATE_WEBSITE");

    MockHttpServletResponse missing =
        call(
            post(BASE)
                .header(STUB_HEADER, stubUser(newUser(), "PARTNER", false))
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(newWebsite(), null)));
    assertThat(missing.getStatus()).as(missing.getContentAsString()).isEqualTo(400);
    // Foundations K-72: a bean-validation failure on the request DTO maps to
    // COMMON_VALIDATION_FAILED;
    // a check in the handler gives the module code. Both are correct, so do not tighten this.
    assertThat(body(missing).path("code").asText())
        .isIn("PARTNER_INTEGRATION_VALIDATION_FAILED", "COMMON_VALIDATION_FAILED");
  }

  @Test
  @DisplayName(
      "R17 POST /partners: no user -> 401 COMMON_UNAUTHENTICATED; a JOB_SEEKER -> 403; nothing stored")
  void registerSecurity() throws Exception {
    String website = newWebsite();

    assertProblem(
        call(
            post(BASE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(website, "No User"))),
        401,
        "COMMON_UNAUTHENTICATED");
    MockHttpServletResponse seeker =
        call(
            post(BASE)
                .header(STUB_HEADER, stubUser(newUser(), "JOB_SEEKER", false))
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson(website, "Seeker")));
    assertThat(seeker.getStatus()).isEqualTo(403);
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.partner_job_site WHERE website = ?",
                website))
        .isZero();
  }

  @Test
  @DisplayName(
      "S1 GET /partners/{id}: owner and ADMIN 200; another partner's user -> 403 PARTNER_INTEGRATION_NOT_PARTNER_USER; unknown id -> 404 PARTNER_INTEGRATION_NOT_FOUND")
  void getPartner() throws Exception {
    Partner p = registerPartner();
    Partner other = registerPartner();

    MockHttpServletResponse own =
        call(get(BASE + "/" + p.id().value()).header(STUB_HEADER, p.stub()));
    assertThat(own.getStatus()).as(own.getContentAsString()).isEqualTo(200);
    assertThat(body(own).path("partnerId").asText()).isEqualTo(p.id().value().toString());
    assertThat(body(own).path("status").asText()).isEqualTo("REGISTERED");
    assertThat(call(get(BASE + "/" + p.id().value()).header(STUB_HEADER, adminStub())).getStatus())
        .isEqualTo(200);
    assertProblem(
        call(get(BASE + "/" + p.id().value()).header(STUB_HEADER, other.stub())),
        403,
        "PARTNER_INTEGRATION_NOT_PARTNER_USER");
    assertProblem(
        call(get(BASE + "/" + UUID.randomUUID()).header(STUB_HEADER, adminStub())),
        404,
        "PARTNER_INTEGRATION_NOT_FOUND");
  }

  // ------------------------------------------------------------------ S2 directory

  @Test
  @DisplayName(
      "S2 GET /partners?status=APPROVED&page=0&size=100 as ADMIN: 200 kernel page {items, page, size, totalItems} containing the approved partner only; PARTNER -> 403; size=101 -> 400 COMMON_VALIDATION_FAILED")
  void listPartners() throws Exception {
    Partner approved = registerPartner();
    approve(approved);
    Partner registered = registerPartner();

    MockHttpServletResponse r =
        call(
            get(BASE)
                .param("status", "APPROVED")
                .param("page", "0")
                .param("size", "100")
                .header(STUB_HEADER, adminStub()));

    assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    JsonNode page = body(r);
    assertThat(page.path("page").asInt()).isZero();
    assertThat(page.path("size").asInt()).isEqualTo(100);
    assertThat(page.path("totalItems").asLong()).isPositive();
    List<String> ids = new ArrayList<>();
    page.path("items").forEach(i -> ids.add(i.path("partnerId").asText()));
    page.path("items").forEach(i -> assertThat(i.path("status").asText()).isEqualTo("APPROVED"));
    assertThat(ids).doesNotContain(registered.id().value().toString());
    assertThat(r.getContentAsString())
        .as("plan rule 8: no contact data in the directory")
        .doesNotContain(CONTACT_EMAIL, CONTACT_PHONE, CONTACT_NAME);
    if (page.path("totalItems").asLong() <= 100) {
      assertThat(ids).contains(approved.id().value().toString());
    }

    assertThat(call(get(BASE).header(STUB_HEADER, approved.stub())).getStatus()).isEqualTo(403);
    assertProblem(
        call(get(BASE).param("size", "101").header(STUB_HEADER, adminStub())),
        400,
        "COMMON_VALIDATION_FAILED");
  }

  // ------------------------------------------------------------------ S3 schema

  @Test
  @DisplayName(
      "AC-BC08-03 AC-BC08-04 GET /partners/standard-job-schema?lang=en|ar as PARTNER: 200 with all 21 standard fields {field, schemaOrgProperty, description, required, validationRule} in the requested language (BC-07 stub) and the BC-06 onboardingGuideUrl")
  void standardSchema() throws Exception {
    Partner p = registerPartner();

    for (Language lang : Language.values()) {
      MockHttpServletResponse r =
          call(
              get(BASE + "/standard-job-schema")
                  .param("lang", lang.name().toLowerCase(Locale.ROOT))
                  .header(STUB_HEADER, p.stub()));

      assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
      JsonNode json = body(r);
      Set<String> fields = new HashSet<>();
      for (JsonNode f : json.path("fields")) {
        fields.add(f.path("field").asText());
        assertThat(f.path("schemaOrgProperty").asText()).isNotBlank();
        assertThat(f.path("description").asText()).isNotBlank();
        assertThat(f.has("required")).isTrue();
        assertThat(f.has("validationRule")).isTrue();
        if (f.path("field").asText().equals("TITLE")) {
          assertThat(f.path("description").asText())
              .isEqualTo(
                  lang == Language.AR
                      ? StubJobSchemaCompliance.descriptionAr("title")
                      : StubJobSchemaCompliance.descriptionEn("title"));
          assertThat(f.path("required").asBoolean()).isTrue();
          assertThat(f.path("validationRule").asText())
              .isEqualTo(StubJobSchemaCompliance.validationRule("title"));
        }
      }
      assertThat(json.path("fields")).hasSize(21);
      assertThat(fields).hasSize(21);
      assertThat(json.path("onboardingGuideUrl").asText())
          .isEqualTo(FakeContentQueries.guideUrl(lang).toString());
    }
  }

  @Test
  @DisplayName(
      "Q-BC08-P19 standard-job-schema: ADMIN 200; missing lang -> Arabic; unknown lang -> 400 COMMON_UNSUPPORTED_LANGUAGE; guide not visible -> onboardingGuideUrl null")
  void standardSchemaVariants() throws Exception {
    MockHttpServletResponse admin =
        call(get(BASE + "/standard-job-schema").header(STUB_HEADER, adminStub()));
    assertThat(admin.getStatus()).as(admin.getContentAsString()).isEqualTo(200);
    for (JsonNode f : body(admin).path("fields")) {
      if (f.path("field").asText().equals("TITLE")) {
        assertThat(f.path("description").asText())
            .isEqualTo(StubJobSchemaCompliance.descriptionAr("title"));
      }
    }
    assertProblem(
        call(
            get(BASE + "/standard-job-schema")
                .param("lang", "fr")
                .header(STUB_HEADER, adminStub())),
        400,
        "COMMON_UNSUPPORTED_LANGUAGE");

    content.setVisible(false);
    MockHttpServletResponse hidden =
        call(
            get(BASE + "/standard-job-schema")
                .param("lang", "en")
                .header(STUB_HEADER, adminStub()));
    assertThat(hidden.getStatus()).isEqualTo(200);
    assertThat(
            body(hidden).path("onboardingGuideUrl").isNull()
                || body(hidden).path("onboardingGuideUrl").isMissingNode())
        .isTrue();
  }

  // ------------------------------------------------------------------ S4 mappings

  @Test
  @DisplayName(
      "AC-BC08-05 AC-BC08-06 PUT draft with the three transform kinds: 200 {version 1, state DRAFT, unmappedRequiredFields [VALID_THROUGH, URL]} as a warning; POST activate -> 422 PARTNER_INTEGRATION_REQUIRED_FIELDS_UNMAPPED with missingFields exactly [VALID_THROUGH, URL]")
  void draftWarningsAnd422() throws Exception {
    Partner p = registerPartner();
    String draftPath = BASE + "/" + p.id().value() + "/data-mappings/draft";

    MockHttpServletResponse saved =
        call(
            put(draftPath)
                .header(STUB_HEADER, p.stub())
                .contentType(MediaType.APPLICATION_JSON)
                .content(mappingsJson(StandardField.VALID_THROUGH, StandardField.URL)));

    assertThat(saved.getStatus()).as(saved.getContentAsString()).isEqualTo(200);
    JsonNode draft = body(saved);
    assertThat(draft.path("version").asInt()).isEqualTo(1);
    assertThat(draft.path("state").asText()).isEqualTo("DRAFT");
    assertThat(texts(draft.path("unmappedRequiredFields")))
        .containsExactlyInAnyOrder("VALID_THROUGH", "URL");

    MockHttpServletResponse activate =
        call(
            post(BASE + "/" + p.id().value() + "/data-mappings/1/activate")
                .header(STUB_HEADER, p.stub()));
    assertProblem(activate, 422, "PARTNER_INTEGRATION_REQUIRED_FIELDS_UNMAPPED");
    assertThat(texts(body(activate).path("missingFields")))
        .containsExactlyInAnyOrder("VALID_THROUGH", "URL");
  }

  @Test
  @DisplayName(
      "AC-BC08-05 AC-BC08-12 Q-BC08-P17 complete draft -> unmappedRequiredFields []; activate -> 200 ACTIVE; draft v2 + activate -> GET data-mappings [v2 ACTIVE, v1 RETIRED] with the mappings and transforms as sent; re-activating v1 -> 409 PARTNER_INTEGRATION_INVALID_TRANSITION; v99 -> 404 PARTNER_INTEGRATION_MAPPING_NOT_FOUND")
  void activateAndList() throws Exception {
    Partner p = registerPartner();
    String base = BASE + "/" + p.id().value() + "/data-mappings";

    JsonNode v1 =
        body(
            call(
                put(base + "/draft")
                    .header(STUB_HEADER, p.stub())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(mappingsJson())));
    assertThat(v1.path("unmappedRequiredFields").size()).isZero();
    MockHttpServletResponse a1 = call(post(base + "/1/activate").header(STUB_HEADER, p.stub()));
    assertThat(a1.getStatus()).as(a1.getContentAsString()).isEqualTo(200);
    assertThat(body(a1).path("state").asText()).isEqualTo("ACTIVE");
    call(
        put(base + "/draft")
            .header(STUB_HEADER, p.stub())
            .contentType(MediaType.APPLICATION_JSON)
            .content(mappingsJson()));
    assertThat(call(post(base + "/2/activate").header(STUB_HEADER, p.stub())).getStatus())
        .isEqualTo(200);

    MockHttpServletResponse list = call(get(base).header(STUB_HEADER, p.stub()));
    assertThat(list.getStatus()).as(list.getContentAsString()).isEqualTo(200);
    JsonNode versions = body(list);
    assertThat(versions).hasSize(2);
    assertThat(versions.get(0).path("version").asInt()).isEqualTo(2);
    assertThat(versions.get(0).path("state").asText()).isEqualTo("ACTIVE");
    assertThat(versions.get(1).path("version").asInt()).isEqualTo(1);
    assertThat(versions.get(1).path("state").asText()).isEqualTo("RETIRED");
    JsonNode skills = null;
    for (JsonNode m : versions.get(1).path("mappings")) {
      if (m.path("standardField").asText().equals("SKILLS")) {
        skills = m;
      }
    }
    assertThat(skills).as("SKILLS mapping listed").isNotNull();
    assertThat(skills.path("partnerField").asText()).isEqualTo("skills");
    assertThat(skills.path("transform").path("type").asText()).isEqualTo("SPLIT_LIST");
    assertThat(skills.path("transform").path("separator").asText()).isEqualTo("|");
    assertThat(versions.get(1).path("mappings")).hasSize(9);

    assertProblem(
        call(post(base + "/1/activate").header(STUB_HEADER, p.stub())),
        409,
        "PARTNER_INTEGRATION_INVALID_TRANSITION");
    assertProblem(
        call(post(base + "/99/activate").header(STUB_HEADER, p.stub())),
        404,
        "PARTNER_INTEGRATION_MAPPING_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "INV-BC08-08 Q-BC08-P17 PUT draft: a standard field twice -> 400 PARTNER_INTEGRATION_DUPLICATE_STANDARD_FIELD; an unknown transform type -> 400 PARTNER_INTEGRATION_VALIDATION_FAILED; another partner's user -> 403 PARTNER_INTEGRATION_NOT_PARTNER_USER; unknown partner -> 404")
  void draftErrors() throws Exception {
    Partner p = registerPartner();
    Partner other = registerPartner();
    String draftPath = BASE + "/" + p.id().value() + "/data-mappings/draft";

    assertProblem(
        call(
            put(draftPath)
                .header(STUB_HEADER, p.stub())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"mappings\":[{\"partnerField\":\"a\",\"standardField\":\"TITLE\"},"
                        + "{\"partnerField\":\"b\",\"standardField\":\"TITLE\"}]}")),
        400,
        "PARTNER_INTEGRATION_DUPLICATE_STANDARD_FIELD");
    assertProblem(
        call(
            put(draftPath)
                .header(STUB_HEADER, p.stub())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"mappings\":[{\"partnerField\":\"a\",\"standardField\":\"TITLE\","
                        + "\"transform\":{\"type\":\"UPPERCASE\"}}]}")),
        400,
        "PARTNER_INTEGRATION_VALIDATION_FAILED");
    assertProblem(
        call(
            put(draftPath)
                .header(STUB_HEADER, other.stub())
                .contentType(MediaType.APPLICATION_JSON)
                .content(mappingsJson())),
        403,
        "PARTNER_INTEGRATION_NOT_PARTNER_USER");
    MockHttpServletResponse unknown =
        call(
            put(BASE + "/" + UUID.randomUUID() + "/data-mappings/draft")
                .header(STUB_HEADER, adminStub())
                .contentType(MediaType.APPLICATION_JSON)
                .content(mappingsJson()));
    assertProblem(unknown, 404, "PARTNER_INTEGRATION_NOT_FOUND");
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.data_mapping_version WHERE partner_id = ?",
                p.id().value()))
        .isZero();
  }

  // ------------------------------------------------------------------ S5/S6 imports

  @Test
  @DisplayName(
      "T-BC08-I07 AC-BC08-14 G-XQ-41 POST /partners/{id}/imports multipart: owner -> 202 {importRunId, status QUEUED} + Location …/imports/{runId}; another partner's user -> 403; ADMIN -> 202")
  void importAccess() throws Exception {
    Partner p = importReady();
    Partner other = registerPartner();
    byte[] file = csv(row("IT-" + tag(), "Accountant"));

    MockHttpServletResponse owner = upload(p, p.stub(), file, null);
    assertThat(owner.getStatus()).as(owner.getContentAsString()).isEqualTo(202);
    JsonNode summary = body(owner);
    String runId = summary.path("importRunId").asText();
    assertThat(UUID.fromString(runId)).isNotNull();
    assertThat(summary.path("status").asText()).isEqualTo("QUEUED");
    assertThat(summary.path("ignoreUnchangedHash").asBoolean()).isFalse();
    assertThat(owner.getHeader("Location"))
        .endsWith(BASE + "/" + p.id().value() + "/imports/" + runId);

    assertThat(upload(p, other.stub(), file, null).getStatus()).isEqualTo(403);

    MockHttpServletResponse admin = upload(p, adminStub(), file, null);
    assertThat(admin.getStatus()).as(admin.getContentAsString()).isEqualTo(202);
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.import_run WHERE partner_id = ?",
                p.id().value()))
        .isEqualTo(2);
  }

  @Test
  @DisplayName(
      "AC-BC08-17 Q-SAGA-06 ignoreUnchangedHash=true: by the partner user -> 403 COMMON_FORBIDDEN, no run; by an ADMIN -> 202 with ignoreUnchangedHash true")
  void ignoreUnchangedHashFlag() throws Exception {
    Partner p = importReady();
    byte[] file = csv(row("IT-" + tag(), "Accountant"));

    assertProblem(upload(p, p.stub(), file, true), 403, "COMMON_FORBIDDEN");
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.import_run WHERE partner_id = ?",
                p.id().value()))
        .isZero();

    MockHttpServletResponse admin = upload(p, adminStub(), file, true);
    assertThat(admin.getStatus()).as(admin.getContentAsString()).isEqualTo(202);
    assertThat(body(admin).path("ignoreUnchangedHash").asBoolean()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC08-11 imports refused: REGISTERED partner -> 409 PARTNER_INTEGRATION_PARTNER_NOT_APPROVED; APPROVED without ACTIVE mapping -> 409 PARTNER_INTEGRATION_NO_ACTIVE_MAPPING; SUSPENDED -> 409 PARTNER_NOT_APPROVED; unknown partner -> 404")
  void importRefusedByState() throws Exception {
    Partner registered = registerPartner();
    Partner noMapping = registerPartner();
    approve(noMapping);
    Partner suspended = importReady();
    assertSuccess(adminApi.suspend(suspended.id(), ADMIN, "abuse"));
    byte[] file = csv(row("IT-" + tag(), "Accountant"));

    assertProblem(
        upload(registered, registered.stub(), file, null),
        409,
        "PARTNER_INTEGRATION_PARTNER_NOT_APPROVED");
    assertProblem(
        upload(noMapping, noMapping.stub(), file, null),
        409,
        "PARTNER_INTEGRATION_NO_ACTIVE_MAPPING");
    assertProblem(
        upload(suspended, suspended.stub(), file, null),
        409,
        "PARTNER_INTEGRATION_PARTNER_NOT_APPROVED");
    MockHttpServletResponse unknown =
        call(
            multipart(BASE + "/" + UUID.randomUUID() + "/imports")
                .file(new MockMultipartFile("file", "jobs.csv", "text/csv", file))
                .header(STUB_HEADER, adminStub()));
    assertProblem(unknown, 404, "PARTNER_INTEGRATION_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "BC08-Q12 Q-BC08-P12 file checks: not UTF-8 -> 400 PARTNER_INTEGRATION_FILE_UNREADABLE; over max-bytes -> 413 PARTNER_INTEGRATION_FILE_TOO_LARGE with maxBytes; over max-rows -> 413 with maxRows; no run created")
  void fileChecks() throws Exception {
    Partner p = importReady();

    assertProblem(
        upload(
            p,
            p.stub(),
            (HEADER + "\r\n" + row("IT-1", "Café")).getBytes(StandardCharsets.ISO_8859_1),
            null),
        400,
        "PARTNER_INTEGRATION_FILE_UNREADABLE");

    byte[] big = new byte[MAX_BYTES + 1];
    byte[] head = csv(row("IT-1", "Accountant"));
    System.arraycopy(head, 0, big, 0, head.length);
    for (int i = head.length; i < big.length; i++) {
      big[i] = '\n';
    }
    MockHttpServletResponse tooBig = upload(p, p.stub(), big, null);
    assertProblem(tooBig, 413, "PARTNER_INTEGRATION_FILE_TOO_LARGE");
    assertThat(body(tooBig).path("maxBytes").asLong()).isEqualTo(MAX_BYTES);

    String[] rows =
        IntStream.rangeClosed(1, MAX_ROWS + 1)
            .mapToObj(i -> row("IT-" + i, "Job " + i))
            .toArray(String[]::new);
    MockHttpServletResponse tooMany = upload(p, p.stub(), csv(rows), null);
    assertProblem(tooMany, 413, "PARTNER_INTEGRATION_FILE_TOO_LARGE");
    assertThat(body(tooMany).path("maxRows").asInt()).isEqualTo(MAX_ROWS);

    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.import_run WHERE partner_id = ?",
                p.id().value()))
        .isZero();
  }

  @Test
  @DisplayName(
      "AC-BC08-14 GET /partners/{id}/imports/{runId} after the worker: 200 {status COMPLETED, totalRows, accepted, rejected, unchanged, rowErrors[{rowNumber, code, field, message}]}; another partner's user -> 403; unknown run -> 404 PARTNER_INTEGRATION_IMPORT_RUN_NOT_FOUND")
  void importReport() throws Exception {
    Partner p = importReady();
    Partner other = registerPartner();
    String good = "IT-" + tag();
    String bad = "IT-" + tag();
    String badRow =
        String.join(
            ",",
            bad,
            "Driver",
            "Details",
            "01/12/2026",
            "2026-31-12",
            "Full time",
            "Hebron",
            "https://jobs.example.ps/j/" + bad);
    MockHttpServletResponse queued =
        upload(p, p.stub(), csv(row(good, "Accountant"), badRow), null);
    String runId = body(queued).path("importRunId").asText();
    processUntilDone(UUID.fromString(runId));

    MockHttpServletResponse r =
        call(get(BASE + "/" + p.id().value() + "/imports/" + runId).header(STUB_HEADER, p.stub()));

    assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    JsonNode report = body(r);
    assertThat(report.path("status").asText()).isEqualTo("COMPLETED");
    assertThat(report.path("totalRows").asInt()).isEqualTo(2);
    assertThat(report.path("accepted").asInt()).isEqualTo(1);
    assertThat(report.path("rejected").asInt()).isEqualTo(1);
    assertThat(report.path("unchanged").asInt()).isZero();
    assertThat(report.path("rowErrors")).hasSize(1);
    JsonNode error = report.path("rowErrors").get(0);
    assertThat(error.path("rowNumber").asInt()).isEqualTo(2);
    assertThat(error.path("code").asText()).isEqualTo("PARTNER_INTEGRATION_TRANSFORM_FAILED");
    assertThat(error.path("field").asText()).isEqualTo("VALID_THROUGH");
    assertThat(error.path("message").asText()).isNotBlank().doesNotContain("2026-31-12");

    assertThat(
            call(get(BASE + "/" + p.id().value() + "/imports/" + runId)
                    .header(STUB_HEADER, other.stub()))
                .getStatus())
        .isEqualTo(403);
    assertProblem(
        call(
            get(BASE + "/" + p.id().value() + "/imports/" + UUID.randomUUID())
                .header(STUB_HEADER, p.stub())),
        404,
        "PARTNER_INTEGRATION_IMPORT_RUN_NOT_FOUND");
  }
}
