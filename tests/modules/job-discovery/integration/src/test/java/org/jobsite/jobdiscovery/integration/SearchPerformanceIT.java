package org.jobsite.jobdiscovery.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.integration.support.JobDiscoveryIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * T-BC12-I07 (SHOULD, reported, not gating; AC-BC12-10 and AC-BC12-11 are report-only, as BC-11's
 * performance test): keyword search with three filters over 10 000 documents. The documents are
 * copies of one really projected listing, bulk loaded through the HTTP bulk API.
 */
class SearchPerformanceIT extends JobDiscoveryIntegrationTest {

  private static final Logger LOG = LoggerFactory.getLogger(SearchPerformanceIT.class);

  @Test
  @DisplayName(
      "T-BC12-I07 / AC-BC12-11 (report-only) keyword search with 3 filters over 10 000 listings answers 200 with a full page in each of 50"
          + " runs; the p95 is reported in the log (no time bound)")
  void keywordPlusFiltersOnTenThousandDocuments() throws Exception {
    JobPostingId seed =
        publish(
            posting(newJob())
                .title("Accountant")
                .skills("S1")
                .governorate("PS-RBH")
                .contractType("FULL_TIME"));
    ObjectNode source = (ObjectNode) osDocument("job_listings", seed.value().toString());
    StringBuilder bulk = new StringBuilder();
    for (int i = 0; i < 10_000; i++) {
      String id = UUID.randomUUID().toString();
      if (source.has("jobPostingId")) {
        source.put("jobPostingId", id);
      }
      bulk.append("{\"index\":{\"_index\":\"job_listings\",\"_id\":\"").append(id).append("\"}}\n");
      bulk.append(objectMapper.writeValueAsString(source)).append('\n');
    }
    HttpResponse<String> response =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(URI.create(openSearchUrl + "/_bulk?refresh=true"))
                    .header("Content-Type", "application/x-ndjson")
                    .POST(HttpRequest.BodyPublishers.ofString(bulk.toString()))
                    .build(),
                HttpResponse.BodyHandlers.ofString());
    assertThat(objectMapper.readTree(response.body()).path("errors").asBoolean()).isFalse();

    List<Long> millis = new ArrayList<>();
    for (int run = 0; run < 50; run++) {
      long start = System.nanoTime();
      MockHttpServletResponse r =
          call(
              get(API + "/job-listings")
                  .param("keywords", "accountant")
                  .param("governorates", "PS-RBH")
                  .param("contractTypes", "FULL_TIME")
                  .param("skills", "S1")
                  .param("size", "20"),
              null);
      millis.add((System.nanoTime() - start) / 1_000_000);
      assertThat(r.getStatus()).isEqualTo(200);
      assertThat(body(r).path("items")).hasSize(20);
    }

    Collections.sort(millis);
    LOG.info(
        "T-BC12-I07 keyword + 3 filters over 10 000 docs p95 = {} ms over 50 runs (SHOULD < 2000)",
        millis.get(47));
  }

  @Test
  @DisplayName(
      "AC-BC12-10 (report-only) the homepage endpoint answers 200 in each of 50 runs over 200 listings; the p95 is"
          + " reported in the log (SHOULD < 300 ms, no time bound)")
  void homepageLatencyIsReported() throws Exception {
    for (int i = 0; i < 200; i++) {
      publish(posting(newJob()).title("Job " + i));
    }

    List<Long> millis = new ArrayList<>();
    for (int run = 0; run < 50; run++) {
      long start = System.nanoTime();
      MockHttpServletResponse r = call(get(API + "/homepage-jobs"), null);
      millis.add((System.nanoTime() - start) / 1_000_000);
      assertThat(r.getStatus()).isEqualTo(200);
      assertThat(body(r).path("latest")).isNotEmpty();
    }

    Collections.sort(millis);
    LOG.info("AC-BC12-10 homepage p95 = {} ms over 50 runs (SHOULD < 300)", millis.get(47));
  }
}
