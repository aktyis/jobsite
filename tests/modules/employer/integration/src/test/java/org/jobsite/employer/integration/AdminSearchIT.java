package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.employer.contracts.api.EmployerAccountSummary;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Slice S9 — EmployerAdminReader.search on 250 rows (AC-BC05-30, CX-05). */
class AdminSearchIT extends EmployerIntegrationTest {

  @Autowired TransactionTemplate tx;

  private static final String PREFIX = "SRCH-";

  private void seed(int n, Instant base) {
    for (int i = 0; i < n; i++) {
      String status = i % 5 == 0 ? "BANNED" : "ACTIVE";
      jdbc.sql(
              "INSERT INTO employer.employer (id, company_id, email, mobile, registration_step, status,"
                  + " verification_status, name, preferred_language, registered_at, version)"
                  + " VALUES (:id, :c, :email, :mobile, 'STEP_1_DONE', :s, 'UNVERIFIED', :name, 'en', :at, 0)")
          .param("id", UUID.randomUUID())
          .param("c", PREFIX + String.format("%04d", i))
          .param("email", "s" + i + "@search.test")
          .param("mobile", String.format("+97059%07d", i))
          .param("s", status)
          .param("name", "Search " + i)
          .param("at", Timestamp.from(base.plusSeconds(i)))
          .update();
    }
  }

  @Test
  @DisplayName(
      "T-BC05-I10 AC-BC05-30 search against 250 rows: status filter, totalItems, registeredAt desc across pages; the query shape can use ix_employer_status")
  void pagingAndIndex() {
    jdbc.sql("DELETE FROM employer.verification_decision").update();
    jdbc.sql("DELETE FROM employer.verification_request").update();
    jdbc.sql("DELETE FROM employer.company_image").update();
    jdbc.sql("DELETE FROM employer.company_document").update();
    jdbc.sql("DELETE FROM employer.membership_change").update();
    jdbc.sql("DELETE FROM employer.employer_membership").update();
    jdbc.sql("DELETE FROM employer.employer").update();
    Instant base = Instant.parse("2026-01-01T00:00:00Z");
    seed(250, base);

    Page<EmployerAccountSummary> first = adminReader.search("ACTIVE", 0, 100);
    Page<EmployerAccountSummary> third = adminReader.search("ACTIVE", 2, 100);
    Page<EmployerAccountSummary> banned = adminReader.search("BANNED", 0, 20);
    Page<EmployerAccountSummary> all = adminReader.search(null, 1, 100);

    assertThat(first.totalItems()).isEqualTo(200);
    assertThat(first.items()).hasSize(100);
    assertThat(first.items().get(0).companyId()).isEqualTo(PREFIX + "0249");
    assertThat(first.items())
        .extracting(EmployerAccountSummary::registeredAt)
        .isSortedAccordingTo((a, b) -> b.compareTo(a));
    assertThat(third.items()).isEmpty();
    assertThat(adminReader.search("ACTIVE", 1, 100).items()).hasSize(100);
    assertThat(banned.totalItems()).isEqualTo(50);
    assertThat(banned.items()).allSatisfy(s -> assertThat(s.status()).isEqualTo("BANNED"));
    assertThat(all.totalItems()).isEqualTo(250);
    assertThat(all.items().get(0).companyId()).isEqualTo(PREFIX + "0149");
    assertThat(first.items().get(0).memberCount()).isZero();

    jdbc.sql("ANALYZE employer.employer").update();
    // 250 rows fit in a few pages, so the planner may still prefer a seq scan; with seq scans off
    // for this transaction the plan shows whether ix_employer_status serves filter + order.
    List<String> plan =
        tx.execute(status -> {
          jdbc.sql("SET LOCAL enable_seqscan = off").update();
          return jdbc.sql(
                  "EXPLAIN SELECT * FROM employer.employer WHERE status = 'BANNED'"
                      + " ORDER BY registered_at DESC LIMIT 20")
              .query(String.class)
              .list();
        });
    assertThat(String.join("\n", plan)).contains("ix_employer_status");
  }
}
