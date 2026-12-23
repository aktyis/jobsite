package org.jobsite.taxonomy.infratest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.awaitility.Awaitility;
import org.jobsite.buildingblocks.testing.TestActors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Code review BC-02 S2: two administrators open the draft at the same moment. The second insert
 * into {@code taxonomy_change_set} hits {@code ux_change_set_open}; the client gets 409 {@code
 * TAXONOMY_CHANGE_CONFLICT}, not 500.
 */
@SpringBootTest(
    classes = InfraTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "jobsite.security.mode=stub"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class ConcurrentDraftIT {

  private static final String ADMIN_HEADER =
      TestActors.ADMIN_ACCOUNT.value() + ";roles=ADMIN;mfa=true";

  @Autowired JdbcClient jdbc;
  @Autowired MockMvc mvc;
  @Autowired DataSource dataSource;
  @Autowired PlatformTransactionManager transactions;

  @BeforeEach
  void noDraft() {
    new TransactionTemplate(transactions)
        .executeWithoutResult(s -> {
          for (String sql :
              List.of(
                  "DELETE FROM taxonomy.proposed_change",
                  "DELETE FROM taxonomy.taxonomy_change_set WHERE status = 'OPEN'")) {
            jdbc.sql(sql).update();
          }
        });
  }

  @Test
  void secondConcurrentFirstProposalAnswers409() throws Exception {
    ResultActions first;
    CompletableFuture<ResultActions> second;
    try (Connection other = dataSource.getConnection()) {
      other.setAutoCommit(false);
      // The "other administrator": opens the draft, not yet committed.
      try (PreparedStatement ps =
          other.prepareStatement(
              "INSERT INTO taxonomy.taxonomy_change_set (change_set_id, status, opened_at, version)"
                  + " VALUES (?, 'OPEN', now(), 0)")) {
        ps.setObject(1, UUID.randomUUID());
        ps.executeUpdate();
      }
      // This administrator sees no draft, opens one, and blocks on ux_change_set_open.
      second = CompletableFuture.supplyAsync(() -> proposeSkill("S2-RACE"));
      Awaitility.await()
          .atMost(Duration.ofSeconds(30))
          .until(() ->
              jdbc.sql(
                          "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                              + " AND query LIKE '%taxonomy_change_set%'")
                      .query(Long.class)
                      .single()
                  > 0);
      other.commit();
    }
    second
        .get(30, TimeUnit.SECONDS)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("TAXONOMY_CHANGE_CONFLICT"));

    // The committed draft is usable: the next proposal joins it.
    first = proposeSkill("S2-NEXT");
    first.andExpect(status().isCreated());
    assertThat(
            jdbc.sql("SELECT count(*) FROM taxonomy.taxonomy_change_set WHERE status = 'OPEN'")
                .query(Long.class)
                .single())
        .isEqualTo(1L);
  }

  private ResultActions proposeSkill(String code) {
    try {
      return mvc.perform(
          post("/api/v1/taxonomy-change-sets/current/skills")
              .header("X-Stub-User", ADMIN_HEADER)
              .contentType(MediaType.APPLICATION_JSON)
              .content(
                  "{\"code\":\""
                      + code
                      + "\",\"labelAr\":\"مهارة\",\"labelEn\":\"Skill "
                      + code
                      + "\",\"skillType\":\"HARD\",\"synonyms\":[]}"));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
