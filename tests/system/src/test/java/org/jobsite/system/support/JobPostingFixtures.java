package org.jobsite.system.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * Wave 3 helpers shared by the BC-07 and BC-08 system tests: an employer and its owner registered
 * and activated over REST (real BC-05 and IAM), a posting taxonomy published through BC-02's admin
 * API (occupation, skills, education level, locality), and the BC-07 request body.
 */
public abstract class JobPostingFixtures extends SystemTest {

  /** EDUCATION_LEVEL is ranked: every release needs a rank no earlier test took. */
  private static final java.util.concurrent.atomic.AtomicInteger EDUCATION_ORDER =
      new java.util.concurrent.atomic.AtomicInteger(1000);

  private static final String CHANGE_SET = "/api/v1/taxonomy-change-sets/current";

  /** An ACTIVE employer and its OWNER. */
  public record Employer(UUID employerId, UUID owner) {
    public String stub() {
      return owner + ";roles=EMPLOYER_OWNER;mfa=false";
    }
  }

  /** Codes published in one BC-02 release. */
  public record Codes(
      String occupation, String skillA, String skillB, String education, String locality) {}

  protected Employer givenActiveEmployer() throws IOException {
    String companyId =
        "SY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    String mobile = nextMobile();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyName", "Acme " + companyId);
    body.put("email", companyId.toLowerCase(Locale.ROOT) + "@acme.test");
    body.put("mobile", mobile);
    body.put("companyId", companyId);
    body.put("registrationNumber", "R" + companyId);
    body.put("vatNumber", "V" + companyId);
    body.put("password", PASSWORD);
    body.put("preferredLanguage", "en");
    ResponseEntity<String> registered = postJson("/api/v1/employers", body, null);
    assertThat(registered.getStatusCode().value()).as(registered.getBody()).isEqualTo(201);
    UUID employerId = UUID.fromString(body(registered).path("employerId").asText());
    UUID owner =
        jdbc.sql(
                "SELECT user_account_id FROM employer.employer_membership"
                    + " WHERE employer_id = :e AND role = 'OWNER'")
            .param("e", employerId)
            .query(UUID.class)
            .single();
    ResponseEntity<String> activated =
        postJson("/api/v1/account-activations", Map.of("mobile", mobile, "code", "123456"), null);
    assertThat(activated.getStatusCode().value()).as(activated.getBody()).isEqualTo(204);
    await(Duration.ofSeconds(20))
        .until(() ->
            "ACTIVE"
                .equals(
                    jdbc.sql("SELECT status FROM employer.employer WHERE id = :e")
                        .param("e", employerId)
                        .query(String.class)
                        .single()));
    return new Employer(employerId, owner);
  }

  /** Publishes a BC-02 release with fresh active codes and returns them. */
  protected Codes givenPublishedTaxonomy() throws IOException {
    String admin = adminHeader();
    String t = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    Codes codes = new Codes("OCC-" + t, "SK-" + t + "-A", "SK-" + t + "-B", "EDU-" + t, "LOC-" + t);
    propose(
        admin,
        "/occupations",
        Map.of("code", codes.occupation(), "labelAr", "مهنة " + t, "labelEn", "Occupation " + t));
    for (String skill : List.of(codes.skillA(), codes.skillB())) {
      propose(
          admin,
          "/skills",
          Map.of(
              "code",
              skill,
              "labelAr",
              "مهارة " + skill,
              "labelEn",
              "Skill " + skill,
              "skillType",
              "HARD",
              "synonyms",
              List.of()));
    }
    propose(
        admin,
        "/reference-lists/EDUCATION_LEVEL/items",
        Map.of(
            "code",
            codes.education(),
            "labelAr",
            "تعليم " + t,
            "labelEn",
            "Education " + t,
            "order",
            EDUCATION_ORDER.getAndIncrement(),
            "attributes",
            Map.of()));
    propose(
        admin,
        "/reference-lists/LOCALITY/items",
        Map.of(
            "code",
            codes.locality(),
            "labelAr",
            "بلدة " + t,
            "labelEn",
            "Locality " + t,
            "order",
            1,
            "attributes",
            Map.of()));
    publishRelease(admin);
    return codes;
  }

  private void propose(String admin, String path, Map<String, Object> body) {
    ResponseEntity<String> r = postJson(CHANGE_SET + path, body, admin);
    assertThat(r.getStatusCode().value()).as("%s %s", path, r.getBody()).isEqualTo(201);
  }

  /** Publishes the current change set; returns the #36 event id (found by the correlationId). */
  protected UUID publishRelease(String admin) {
    UUID correlation = UUID.randomUUID();
    ResponseEntity<String> published =
        sendJson(HttpMethod.POST, "/api/v1/taxonomy-releases", null, admin, correlation);
    assertThat(published.getStatusCode().value()).as(published.getBody()).isEqualTo(201);
    List<UUID> events =
        jdbc.sql(
                "SELECT event_id FROM taxonomy.outbox"
                    + " WHERE event_type = 'TaxonomyUpdated' AND correlation_id = :c")
            .param("c", correlation)
            .query(UUID.class)
            .list();
    assertThat(events).as("one #36 per release").hasSize(1);
    return events.get(0);
  }

  /** A valid BC-07 request body over the given codes. */
  protected Map<String, Object> postingBody(Codes codes, String title, String... skills) {
    Map<String, Object> b = new LinkedHashMap<>();
    b.put("title", title);
    b.put("titleLanguage", "EN");
    b.put("summary", "Build and run services for the job site.");
    b.put("summaryLanguage", "EN");
    b.put("occupationCode", codes.occupation());
    b.put(
        "requiredSkills",
        java.util.Arrays.stream(skills)
            .map(s -> Map.of("skillCode", s, "importance", "REQUIRED"))
            .toList());
    b.put("contractType", "FULL_TIME");
    b.put("educationLevel", codes.education());
    b.put("workArrangement", "PHYSICAL");
    b.put("governorate", "PS-RBH");
    b.put("locality", codes.locality());
    b.put("headcount", 1);
    b.put("languageRequirements", List.of(Map.of("language", "EN", "levelCode", "INTERMEDIATE")));
    b.put("salaryMin", 3500);
    b.put("salaryMax", 5500);
    b.put("salaryCurrency", "ILS");
    b.put(
        "deadline",
        LocalDate.ofInstant(clock.instant(), java.time.ZoneId.of("Asia/Hebron"))
            .plusDays(30)
            .toString());
    b.put("autoClose", true);
    b.put("visibility", "PUBLIC");
    return b;
  }

  /** Creates a posting over REST as {@code employer}; returns its id. */
  protected UUID givenDraft(Employer employer, Map<String, Object> body) throws IOException {
    ResponseEntity<String> created = postJson("/api/v1/job-postings", body, employer.stub());
    assertThat(created.getStatusCode().value()).as(created.getBody()).isEqualTo(201);
    JsonNode n = body(created);
    assertThat(n.path("status").asText()).isEqualTo("DRAFT");
    return UUID.fromString(n.path("id").asText());
  }

  protected UUID givenActivePosting(Employer employer, Map<String, Object> body)
      throws IOException {
    UUID id = givenDraft(employer, body);
    ResponseEntity<String> published =
        postJson("/api/v1/job-postings/" + id + "/publish", null, employer.stub());
    assertThat(published.getStatusCode().value()).as(published.getBody()).isEqualTo(200);
    assertThat(body(published).path("status").asText()).isEqualTo("ACTIVE");
    return id;
  }

  /** PUT with an {@code If-Match} version. */
  protected ResponseEntity<String> putWithVersion(
      String path, Object body, String stubUser, long version) {
    org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
    headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
    headers.set(STUB_HEADER, stubUser);
    headers.set(org.springframework.http.HttpHeaders.IF_MATCH, "\"" + version + "\"");
    return http.exchange(
        path,
        HttpMethod.PUT,
        new org.springframework.http.HttpEntity<>(body, headers),
        String.class);
  }

  protected String postingStatus(UUID id) {
    return jdbc.sql("SELECT status FROM job_posting.job_posting WHERE id = :i")
        .param("i", id)
        .query(String.class)
        .single();
  }

  protected List<UUID> outboxEvents(String schema, String type, Object aggregateId) {
    return jdbc.sql(
            "SELECT event_id FROM "
                + schema
                + ".outbox WHERE event_type = :t AND aggregate_id = :a"
                + " ORDER BY position")
        .param("t", type)
        .param("a", aggregateId.toString())
        .query(UUID.class)
        .list();
  }
}
