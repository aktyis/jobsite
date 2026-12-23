package org.jobsite.backoffice.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.backoffice.application.command.BanEmployer;
import org.jobsite.backoffice.application.command.ReinstateEmployer;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminActionResult;
import org.jobsite.backoffice.domain.model.AdminFollowUp;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.port.EmployerAdminPort;
import org.jobsite.backoffice.domain.port.IdentityAdminPort;
import org.jobsite.backoffice.domain.repository.AdminAuditEntryRepository;
import org.jobsite.backoffice.domain.repository.AdminFollowUpRepository;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.TestActors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Phase 5 B1: the members of an employer are handled independently of each other. */
class EmployerMemberLoopTest {

  private static final Result<Void> OK = Result.success();

  private static Result<Void> unavailable() {
    return Result.failure(Error.unavailable("IAM_DOWN", "down"));
  }

  private static Result<Void> notFound() {
    return Result.failure(Error.notFound("IAM_NOT_FOUND", "gone"));
  }

  private static Result<Void> invalid() {
    return Result.failure(Error.invalidState("IAM_INVALID", "state"));
  }

  private final EmployerId employer = new EmployerId(UUID.randomUUID());
  private final List<String> calls = new ArrayList<>();
  private final List<AdminFollowUp> stored = new ArrayList<>();
  private final List<Object> audits = new ArrayList<>();
  private final RecordingEventPublisher events = new RecordingEventPublisher();

  private CompositeAdminActionResult run(
      boolean ban, Result<Void> ownerAnswer, List<Result<Void>> perMember) {
    List<UserAccountId> members = new ArrayList<>();
    Map<UserAccountId, Result<Void>> answers = new java.util.HashMap<>();
    for (Result<Void> r : perMember) {
      UserAccountId m = new UserAccountId(UUID.randomUUID());
      members.add(m);
      answers.put(m, r);
    }
    EmployerAdminPort employers =
        Stubs.stub(
            EmployerAdminPort.class,
            Map.<String, Function<Object[], Object>>of(
                "ban",
                a -> {
                  calls.add("owner");
                  return ownerAnswer;
                },
                "reinstate",
                a -> {
                  calls.add("owner");
                  return ownerAnswer;
                },
                "memberAccounts",
                a -> {
                  calls.add("lookup");
                  return Result.success(members);
                }));
    IdentityAdminPort identity =
        Stubs.stub(
            IdentityAdminPort.class,
            Map.<String, Function<Object[], Object>>of(
                "disableUserAccount",
                a -> {
                  calls.add("disable " + members.indexOf(a[0]));
                  return answers.get(a[0]);
                },
                "enableUserAccount",
                a -> {
                  calls.add("enable " + members.indexOf(a[0]));
                  return answers.get(a[0]);
                }));
    AdminAuditEntryRepository audit =
        Stubs.stub(
            AdminAuditEntryRepository.class,
            Map.<String, Function<Object[], Object>>of(
                "save",
                a -> {
                  audits.add(a[0]);
                  return null;
                }));
    AdminFollowUpRepository followUps =
        Stubs.stub(
            AdminFollowUpRepository.class,
            Map.<String, Function<Object[], Object>>of(
                "insertIfAbsent",
                a -> {
                  stored.add((AdminFollowUp) a[0]);
                  return true;
                }));
    var handlers =
        BackOfficeApplicationModule.handlers(
            Stubs.depsForMembers(audit, followUps, employers, identity, events));
    Result<CompositeAdminActionResult> result =
        ban
            ? Stubs.command(handlers, BanEmployer.class)
                .handle(new BanEmployer(employer, "fraud", TestActors.admin(true)))
            : Stubs.command(handlers, ReinstateEmployer.class)
                .handle(new ReinstateEmployer(employer, TestActors.admin(true)));
    assertThat(result.isFailure()).as("the command stays a success").isFalse();
    return result.value();
  }

  private static List<ActionOutcome> outcomes(CompositeAdminActionResult r) {
    return r.steps().stream().map(AdminActionResult::outcome).toList();
  }

  private static final ActionOutcome A = ActionOutcome.ACCEPTED;
  private static final ActionOutcome R = ActionOutcome.REJECTED;

  @Test
  @DisplayName("first member unavailable: the others are still disabled, one follow-up")
  void firstUnavailable() {
    var r = run(true, OK, List.of(unavailable(), OK, OK));

    assertThat(outcomes(r)).containsExactly(A, R, A, A);
    assertThat(calls).containsExactly("owner", "lookup", "disable 0", "disable 1", "disable 2");
    assertThat(stored).hasSize(1);
    assertThat(audits).hasSize(4);
  }

  @Test
  @DisplayName("middle member invalid state: no follow-up, the last member is still disabled")
  void middleRejected() {
    var r = run(true, OK, List.of(OK, invalid(), OK));

    assertThat(outcomes(r)).containsExactly(A, A, R, A);
    assertThat(stored).isEmpty();
    assertThat(calls).endsWith("disable 2");
  }

  @Test
  @DisplayName("last member not found: no follow-up")
  void lastRejected() {
    var r = run(true, OK, List.of(OK, OK, notFound()));

    assertThat(outcomes(r)).containsExactly(A, A, A, R);
    assertThat(stored).isEmpty();
  }

  @Test
  @DisplayName("every member rejected (not unavailable): all tried, audited, no follow-up")
  void allRejected() {
    var r = run(true, OK, List.of(notFound(), invalid()));

    assertThat(outcomes(r)).containsExactly(A, R, R);
    assertThat(stored).isEmpty();
    assertThat(calls).containsExactly("owner", "lookup", "disable 0", "disable 1");
  }

  @Test
  @DisplayName("every member unavailable: one follow-up each, the ban stays accepted")
  void allUnavailable() {
    var r = run(true, OK, List.of(unavailable(), unavailable(), unavailable()));

    assertThat(outcomes(r)).containsExactly(A, R, R, R);
    assertThat(stored).hasSize(3);
    assertThat(stored.stream().map(AdminFollowUp::targetUserAccountId).distinct()).hasSize(3);
  }

  @Test
  @DisplayName("mixed outcomes: only the unavailable member is stored")
  void mixed() {
    var r = run(true, OK, List.of(notFound(), unavailable(), OK));

    assertThat(outcomes(r)).containsExactly(A, R, R, A);
    assertThat(stored).hasSize(1);
    assertThat(r.steps().get(2).ownerErrorCode()).isEqualTo("IAM_DOWN");
  }

  @Test
  @DisplayName("a single member and zero members")
  void singleAndNone() {
    assertThat(outcomes(run(true, OK, List.of(unavailable())))).containsExactly(A, R);
    assertThat(stored).hasSize(1);
    calls.clear();
    stored.clear();

    assertThat(outcomes(run(true, OK, List.of()))).containsExactly(A);
    assertThat(calls).containsExactly("owner", "lookup");
    assertThat(stored).isEmpty();
  }

  @Test
  @DisplayName("a rejected owner step stops the chain: no lookup, no member call")
  void ownerRejectionStops() {
    var r = run(true, notFound(), List.of(OK, OK));

    assertThat(outcomes(r)).containsExactly(R);
    assertThat(calls).containsExactly("owner");
    assertThat(stored).isEmpty();
  }

  @Test
  @DisplayName("reinstate uses the same loop on the enable path")
  void reinstate() {
    var r = run(false, OK, List.of(notFound(), unavailable(), OK));

    assertThat(outcomes(r)).containsExactly(A, R, R, A);
    assertThat(calls).containsExactly("owner", "lookup", "enable 0", "enable 1", "enable 2");
    assertThat(stored).hasSize(1);
    assertThat(stored.get(0).action()).isEqualTo(AdminAction.ENABLE_USER_ACCOUNT);
    assertThat(r.steps().get(1).action()).isEqualTo(AdminAction.ENABLE_USER_ACCOUNT);
  }

  @Test
  @DisplayName("all steps share one correlation id")
  void oneCorrelation() {
    var r = run(true, OK, List.of(unavailable(), OK));

    assertThat(r.correlationId()).isNotNull();
    assertThat(stored).allMatch(f -> f.correlationId().equals(r.correlationId()));
  }
}
