package org.jobsite.backoffice.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.backoffice.application.command.BanEmployer;
import org.jobsite.backoffice.application.command.DeactivateEmployer;
import org.jobsite.backoffice.application.command.DeactivateJobSeeker;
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
  private final List<String> reasonCodes = new ArrayList<>();
  private boolean followUpAlreadyThere;
  private int auditFailsAt = -1;

  private CompositeAdminActionResult run(
      boolean ban, Result<Void> ownerAnswer, List<Result<Void>> perMember) {
    Result<CompositeAdminActionResult> result =
        runVariant(ban ? "ban" : "reinstate", ownerAnswer, perMember);
    assertThat(result.isFailure()).as("the command stays a success").isFalse();
    return result.value();
  }

  private Result<CompositeAdminActionResult> runVariant(
      String variant, Result<Void> ownerAnswer, List<Result<Void>> perMember) {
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
                "deactivate",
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
                  reasonCodes.add((String) a[2]);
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
                  if (audits.size() + 1 == auditFailsAt) {
                    throw new IllegalStateException("db down");
                  }
                  audits.add(a[0]);
                  return null;
                }));
    AdminFollowUpRepository followUps =
        Stubs.stub(
            AdminFollowUpRepository.class,
            Map.<String, Function<Object[], Object>>of(
                "insertIfAbsent",
                a -> {
                  if (followUpAlreadyThere) {
                    return false;
                  }
                  stored.add((AdminFollowUp) a[0]);
                  return true;
                }));
    var handlers =
        BackOfficeApplicationModule.handlers(
            Stubs.depsForMembers(audit, followUps, employers, identity, events));
    return switch (variant) {
      case "ban" ->
          Stubs.command(handlers, BanEmployer.class)
              .handle(new BanEmployer(employer, "fraud", TestActors.admin(true)));
      case "deactivate" ->
          Stubs.command(handlers, DeactivateEmployer.class)
              .handle(new DeactivateEmployer(employer, "closed", TestActors.admin(true)));
      default ->
          Stubs.command(handlers, ReinstateEmployer.class)
              .handle(new ReinstateEmployer(employer, TestActors.admin(true)));
    };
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
    assertThat(reasonCodes).containsExactly("BANNED", "BANNED", "BANNED");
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

  @Test
  @DisplayName("deactivate employer: members are disabled with DEACTIVATED_BY_ADMIN, independently")
  void deactivate() {
    Result<CompositeAdminActionResult> r =
        runVariant("deactivate", OK, List.of(notFound(), unavailable(), OK));

    assertThat(outcomes(r.value())).containsExactly(A, R, R, A);
    assertThat(reasonCodes)
        .containsExactly("DEACTIVATED_BY_ADMIN", "DEACTIVATED_BY_ADMIN", "DEACTIVATED_BY_ADMIN");
    assertThat(stored).hasSize(1);
    assertThat(stored.get(0).reasonCode()).isEqualTo("DEACTIVATED_BY_ADMIN");
    assertThat(r.value().steps().get(0).action()).isEqualTo(AdminAction.DEACTIVATE_EMPLOYER);
  }

  @Test
  @DisplayName("a follow-up that is already stored is not stored twice; the step is still reported")
  void followUpAlreadyPresent() {
    followUpAlreadyThere = true;

    var r = run(true, OK, List.of(unavailable(), OK));

    assertThat(outcomes(r)).containsExactly(A, R, A);
    assertThat(stored).isEmpty();
  }

  @Test
  @DisplayName(
      "an audit write that fails in the middle of the loop fails the command (503 audit failed): "
          + "later members are not called; IAM calls already made are not undone here, and the "
          + "transaction of the host rolls the earlier audit rows back")
  void auditFailureInTheMiddle() {
    auditFailsAt = 3; // owner = 1, member 0 = 2, member 1 = 3

    Result<CompositeAdminActionResult> r = runVariant("ban", OK, List.of(OK, OK, OK));

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("BACK_OFFICE_AUDIT_FAILED");
    assertThat(calls).containsExactly("owner", "lookup", "disable 0", "disable 1");
  }

  @Test
  @DisplayName("seeker deactivation keeps the stop rule: a rejected owner step calls no IAM step")
  void seekerChainStops() {
    List<String> seen = new ArrayList<>();
    var handlers =
        BackOfficeApplicationModule.handlers(
            Stubs.depsForSeeker(
                Stubs.stub(
                    org.jobsite.backoffice.domain.port.JobSeekerAdminPort.class,
                    Map.<String, Function<Object[], Object>>of(
                        "deactivate",
                        a -> Result.failure(Error.invalidState("SEEKER_INVALID", "no")))),
                Stubs.stub(
                    IdentityAdminPort.class,
                    Map.<String, Function<Object[], Object>>of(
                        "disableUserAccount",
                        a -> {
                          seen.add("disable");
                          return OK;
                        })),
                Stubs.stub(
                    AdminAuditEntryRepository.class,
                    Map.<String, Function<Object[], Object>>of("save", a -> null)),
                events));

    var r =
        Stubs.command(handlers, DeactivateJobSeeker.class)
            .handle(
                new DeactivateJobSeeker(
                    new org.jobsite.buildingblocks.sharedkernel.JobSeekerId(UUID.randomUUID()),
                    "abuse",
                    TestActors.admin(true)));

    assertThat(r.isFailure()).isFalse();
    assertThat(outcomes(r.value())).containsExactly(R);
    assertThat(seen).isEmpty();
  }
}
