package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.identityaccess.contracts.api.IdentityAdministration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Phase 5 change B1 on the wire (P3-PH5-B): the ban of an employer whose members have mixed
 * outcomes is HTTP 200 with one step per member, every member step has an audit row of one
 * correlation id, and exactly the members whose IAM step was UNAVAILABLE have a row in {@code
 * admin_follow_up}. T-BC14-B1-IT01. Every test uses its own random admin, employer and member ids
 * (the tables are never emptied).
 */
class EmployerMemberLoopIT extends BackOfficeIntegrationTest {

  private UUID admin;
  private UUID employer;
  private UUID unavailable;
  private UUID missing;
  private UUID healthy;

  @BeforeEach
  void seedMembers() {
    admin = UUID.randomUUID();
    employer = UUID.randomUUID();
    unavailable = UUID.randomUUID();
    missing = UUID.randomUUID();
    healthy = UUID.randomUUID();
    owners.on(
        EmployerMembershipReader.class,
        "memberUserAccountIds",
        a ->
            List.of(
                new UserAccountId(unavailable),
                new UserAccountId(missing),
                new UserAccountId(healthy)));
    owners.on(
        IdentityAdministration.class,
        "disableUserAccount",
        a -> {
          UUID target = ((UserAccountId) a[0]).value();
          if (target.equals(unavailable)) {
            return Result.failure(
                Error.unavailable("IDENTITY_ACCESS_PROVIDER_UNAVAILABLE", "IAM down."));
          }
          if (target.equals(missing)) {
            return Result.failure(
                Error.notFound("IDENTITY_ACCESS_ACCOUNT_NOT_FOUND", "No such account."));
          }
          return Result.success();
        });
  }

  @Test
  @DisplayName(
      "T-BC14-B1-IT01 AC-BC14-07 INV-BC14-12 INV-BC14-14 POST /admin/employers/{id}/ban with members [unavailable, not found, healthy]: 200, steps = ban ACCEPTED, REJECTED (IAM unavailable), REJECTED (not found), ACCEPTED, in member order; the healthy member (third) is disabled although the first failed; four audit rows of the one correlation id; exactly one admin_follow_up row (the unavailable member, PENDING, DISABLE_USER_ACCOUNT, reason BANNED, the calling admin, the correlation id); four #38 rows")
  void mixedOutcomeOfABan() throws Exception {
    MockHttpServletResponse response =
        mvc.perform(
                post("/api/v1/admin/employers/" + employer + "/ban")
                    .header(STUB_HEADER, admin(admin))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reason\":\"fraud\"}"))
            .andReturn()
            .getResponse();

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    JsonNode steps = body(response).path("steps");
    assertThat(steps).hasSize(4);
    assertThat(steps.get(0).path("action").asText()).isEqualTo("BAN_EMPLOYER");
    assertThat(steps.get(0).path("outcome").asText()).isEqualTo("ACCEPTED");
    assertThat(steps.get(1).path("targetId").asText()).isEqualTo(unavailable.toString());
    assertThat(steps.get(1).path("outcome").asText()).isEqualTo("REJECTED");
    assertThat(steps.get(1).path("ownerErrorCode").asText())
        .isEqualTo("IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
    assertThat(steps.get(2).path("targetId").asText()).isEqualTo(missing.toString());
    assertThat(steps.get(2).path("outcome").asText()).isEqualTo("REJECTED");
    assertThat(steps.get(2).path("ownerErrorCode").asText())
        .isEqualTo("IDENTITY_ACCESS_ACCOUNT_NOT_FOUND");
    assertThat(steps.get(3).path("targetId").asText()).isEqualTo(healthy.toString());
    assertThat(steps.get(3).path("outcome").asText()).isEqualTo("ACCEPTED");

    assertThat(
            owners.calls(IdentityAdministration.class, "disableUserAccount").stream()
                .map(c -> ((UserAccountId) c.args().get(0)).value())
                .toList())
        .containsExactly(unavailable, missing, healthy);

    List<Map<String, Object>> audit =
        jdbc.sql(
                "SELECT id, action, target_id, outcome, correlation_id FROM"
                    + " back_office.admin_audit_entry WHERE admin_id = ?")
            .param(1, admin)
            .query()
            .listOfRows();
    assertThat(audit).hasSize(4);
    assertThat(audit.stream().map(r -> r.get("correlation_id")).distinct().toList()).hasSize(1);
    UUID correlation = (UUID) audit.get(0).get("correlation_id");
    for (Map<String, Object> r : audit) {
      assertThat(outboxCount("ModerationActionRecorded", r.get("id").toString())).isOne();
    }

    List<Map<String, Object>> followUps =
        jdbc.sql(
                "SELECT correlation_id, action, target_user_account_id, reason_code, admin_id,"
                    + " status, attempts FROM back_office.admin_follow_up WHERE correlation_id = ?")
            .param(1, correlation)
            .query()
            .listOfRows();
    assertThat(followUps).hasSize(1);
    Map<String, Object> followUp = followUps.get(0);
    assertThat(followUp.get("target_user_account_id")).isEqualTo(unavailable);
    assertThat(followUp.get("action")).isEqualTo("DISABLE_USER_ACCOUNT");
    assertThat(followUp.get("reason_code")).isEqualTo("BANNED");
    assertThat(followUp.get("admin_id")).isEqualTo(admin);
    assertThat(followUp.get("status")).isEqualTo("PENDING");
    assertThat(((Number) followUp.get("attempts")).intValue()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-B1-IT02 INV-BC14-14 the IAM is down for every member of the banned employer: 200 with four steps (ban ACCEPTED, three REJECTED), three admin_follow_up rows (one per member, the unique key (correlation, action, target) holds), and the member rows of the table belong to this correlation id only")
  void identityDownGivesOneFollowUpPerMember() throws Exception {
    owners.on(
        IdentityAdministration.class,
        "disableUserAccount",
        a ->
            Result.failure(Error.unavailable("IDENTITY_ACCESS_PROVIDER_UNAVAILABLE", "IAM down.")));

    MockHttpServletResponse response =
        mvc.perform(
                post("/api/v1/admin/employers/" + employer + "/ban")
                    .header(STUB_HEADER, admin(admin))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reason\":\"fraud\"}"))
            .andReturn()
            .getResponse();

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    JsonNode steps = body(response).path("steps");
    assertThat(steps).hasSize(4);
    assertThat(steps.get(0).path("outcome").asText()).isEqualTo("ACCEPTED");
    for (int i = 1; i < 4; i++) {
      assertThat(steps.get(i).path("outcome").asText()).isEqualTo("REJECTED");
    }
    UUID correlation =
        jdbc.sql(
                "SELECT DISTINCT correlation_id FROM back_office.admin_audit_entry WHERE admin_id = ?")
            .param(1, admin)
            .query(UUID.class)
            .single();
    List<UUID> targets =
        jdbc.sql(
                "SELECT target_user_account_id FROM back_office.admin_follow_up WHERE"
                    + " correlation_id = ?")
            .param(1, correlation)
            .query(UUID.class)
            .list();
    assertThat(targets).containsExactlyInAnyOrder(unavailable, missing, healthy);
  }
}
