package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEntry;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEvent;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertSteps;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.acceptance.support.FakeMatchingPolicyPort;
import org.jobsite.backoffice.application.command.AdjustMatchingPolicy;
import org.jobsite.backoffice.application.command.ApprovePartner;
import org.jobsite.backoffice.application.command.PublishTaxonomyRelease;
import org.jobsite.backoffice.application.command.ReinstatePartner;
import org.jobsite.backoffice.application.command.RollbackMatchingPolicy;
import org.jobsite.backoffice.application.command.SetPartnerRecommended;
import org.jobsite.backoffice.application.command.SuspendPartner;
import org.jobsite.backoffice.application.query.GetMatchingPolicy;
import org.jobsite.backoffice.application.query.ListOnboardedPartners;
import org.jobsite.backoffice.application.query.MatchingPolicyOverview;
import org.jobsite.backoffice.contracts.events.ModerationActionRecorded;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AuditSource;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.MatchingFactor;
import org.jobsite.backoffice.domain.model.OnboardedPartnerEntry;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S7: matching policy, taxonomy release, partners (US-59, TD 13.1): T-BC14-A18, A19, A20,
 * A21, A24, A25. A21, A24 and A25 have no AC row in the package (Q-BC14-P11); they trace to TD 13.1
 * and are kept under AC-BC14-24 / 25's slice. The #18 race on PostgreSQL is I13 (integration).
 */
class PolicyTaxonomyPartnerAcceptanceTest {

  private static final String LOCK = "locks.lockMatchingPolicy";

  private BackOfficeHarness h;
  private Map<MatchingFactor, BigDecimal> weights;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    weights = FakeMatchingPolicyPort.weights("0.30", "0.20", "0.10", "0.10", "0.20", "0.10");
  }

  // ------------------------------------------------------------------ A18

  @Test
  @DisplayName(
      "T-BC14-A18 AC-BC14-24 AC-BC14-25 AdjustMatchingPolicy(60, weights, \"season\") by the policy owner: the lock is taken before BC-11 is called; BC-11 adjust(weights, 60, \"season\", admin); audit ADJUST_MATCHING_POLICY with targetId \"7\" and before/after summaries; one #38")
  void adjustIsRoutedAndAudited() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new AdjustMatchingPolicy(60, weights, "season", h.policyOwner)));

    List<String> sequence = h.calls.sequence();
    assertThat(sequence.getFirst()).as("rule 11a: the lock comes first").isEqualTo(LOCK);
    assertThat(sequence).contains("matchingPolicy.adjust");
    assertThat(sequence.indexOf(LOCK)).isLessThan(sequence.indexOf("matchingPolicy.adjust"));
    assertThat(h.calls.of("matchingPolicy.adjust")).hasSize(1);
    assertThat(h.calls.of("matchingPolicy.adjust").get(0).args())
        .containsExactly(weights, 60, "season", BackOfficeHarness.adminOf(h.policyOwner));
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.policyOwner,
        AdminAction.ADJUST_MATCHING_POLICY,
        AuditTargetType.MATCHING_POLICY,
        "7",
        ActionOutcome.ACCEPTED);
    assertThat(entry.reason()).isEqualTo("season");
    assertThat(entry.before()).as("summary of the policy before").isNotBlank();
    assertThat(entry.after()).as("summary of the policy after").isNotBlank();
    assertSteps(result, entry);
    assertThat(h.recorded()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A18 AC-BC14-25 INV-BC14-11 then #18 (version 7, changed by the admin) arrives: the entry exists already, so no second audit entry and no second #38 are written")
  void ownEventIsNotAuditedTwice() {
    assertSuccess(h.bus.send(new AdjustMatchingPolicy(60, weights, "season", h.policyOwner)));
    h.events.clear();
    int before = h.audit.size();

    assertThat(
            h.weightsChanged(
                    FakeMatchingPolicyPort.ADJUST_VERSION,
                    BackOfficeHarness.adminOf(h.policyOwner),
                    "season")
                .isSuccess())
        .isTrue();

    assertThat(h.audit.size()).isEqualTo(before);
    assertThat(h.audit.byAction(AdminAction.MATCHING_WEIGHTS_CHANGED)).isEmpty();
    assertThat(h.recorded()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A18 AC-BC14-24 the owner rejects the weights (MATCHING_POLICY_WEIGHTS_INVALID, VALIDATION): audited REJECTED with the code, the command is a Success, BC-14 does not validate the weights itself")
  void ownerRejectionIsAudited() {
    h.matchingPolicy.failing(
        "adjust",
        "*",
        Error.validation("MATCHING_POLICY_WEIGHTS_INVALID", "Weights must sum to 1."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new AdjustMatchingPolicy(60, weights, "season", h.policyOwner)));

    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.action()).isEqualTo(AdminAction.ADJUST_MATCHING_POLICY);
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo("MATCHING_POLICY_WEIGHTS_INVALID");
    assertSteps(result, entry);
  }

  @Test
  @DisplayName(
      "T-BC14-A18 INV-BC14-07 a blank reason is BACK_OFFICE_REASON_REQUIRED and BC-11 is not called; an ADMIN may adjust too")
  void adjustNeedsAReason() {
    assertFailure(
        h.bus.send(new AdjustMatchingPolicy(60, weights, " ", h.policyOwner)),
        Codes.REASON_REQUIRED,
        ErrorKind.VALIDATION);
    assertThat(h.calls.count("matchingPolicy.adjust")).isZero();
    assertThat(h.audit.size()).isZero();

    assertSuccess(h.bus.send(new AdjustMatchingPolicy(60, weights, "season", h.admin)));
    assertThat(h.audit.byAction(AdminAction.ADJUST_MATCHING_POLICY)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A18 AC-BC14-24 GetMatchingPolicy returns the active policy and the history of BC-11; a BC-11 outage is BACK_OFFICE_UPSTREAM_UNAVAILABLE; reading audits nothing and does not take the lock")
  void readPolicy() {
    MatchingPolicyOverview overview =
        assertSuccess(h.bus.ask(new GetMatchingPolicy(h.policyOwner)));

    assertThat(overview.active()).isEqualTo(h.matchingPolicy.active());
    assertThat(overview.history()).containsExactly(h.matchingPolicy.active());
    assertThat(h.audit.size()).isZero();
    assertThat(h.calls.count(LOCK)).isZero();

    h.matchingPolicy.failing(
        "activePolicy", "*", Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));
    assertFailure(
        h.bus.ask(new GetMatchingPolicy(h.policyOwner)),
        Codes.UPSTREAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);
  }

  // ------------------------------------------------------------------ A19

  @Test
  @DisplayName(
      "T-BC14-A19 AC-BC14-25 INV-BC14-11 #18 for version 8, not caused by BO: exactly one OWNER_EVENT audit entry MATCHING_WEIGHTS_CHANGED (target MATCHING_POLICY, \"8\", changedBy and reason from the event, time of the event) and one #38; the same envelope delivered again writes nothing")
  void foreignWeightsChangeIsAudited() {
    AdminId changedBy = new AdminId(h.newUser().value());
    Instant occurred = h.clock.instant().minus(Duration.ofMinutes(20));
    var envelope =
        h.envelopeAt(
            occurred,
            new org.jobsite.matching.contracts.events.MatchingWeightsChanged(
                8, 60, changedBy, Map.of("SKILLS", new BigDecimal("0.30")), "emergency fix", null));

    assertThat(h.deliver(BackOfficeHarness.ON_WEIGHTS_CHANGED, envelope).isSuccess()).isTrue();

    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.source()).isEqualTo(AuditSource.OWNER_EVENT);
    assertThat(entry.action()).isEqualTo(AdminAction.MATCHING_WEIGHTS_CHANGED);
    assertThat(entry.targetType()).isEqualTo(AuditTargetType.MATCHING_POLICY);
    assertThat(entry.targetId()).isEqualTo("8");
    assertThat(entry.adminId()).isEqualTo(changedBy);
    assertThat(entry.reason()).isEqualTo("emergency fix");
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertThat(entry.at()).isEqualTo(occurred);
    ModerationActionRecorded event = assertEvent(h, entry);
    assertThat(event.action()).isEqualTo("MATCHING_WEIGHTS_CHANGED");
    assertThat(h.recorded()).hasSize(1);
    assertThat(h.calls.count(LOCK)).as("the handler takes the same lock as the commands").isOne();

    h.events.clear();
    assertThat(h.deliver(BackOfficeHarness.ON_WEIGHTS_CHANGED, envelope).isSuccess()).isTrue();

    assertThat(h.audit.size()).isOne();
    assertThat(h.recorded()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A19 INV-BC14-11 a second #18 (another event id) for the same version 8 is not audited again; another version is")
  void sameVersionIsAuditedOnce() {
    AdminId changedBy = new AdminId(h.newUser().value());

    h.weightsChanged(8, changedBy, "first");
    h.clock.advance(Duration.ofMinutes(1));
    h.weightsChanged(8, changedBy, "second delivery of the same version");
    h.clock.advance(Duration.ofMinutes(1));
    h.weightsChanged(9, changedBy, "next version");

    assertThat(h.audit.byAction(AdminAction.MATCHING_WEIGHTS_CHANGED))
        .extracting(AdminAuditEntry::targetId)
        .containsExactlyInAnyOrder("8", "9");
    assertThat(h.audit.byTarget("8")).hasSize(1);
    assertThat(h.audit.byTarget("8").get(0).reason()).isEqualTo("first");
  }

  // ------------------------------------------------------------------ A20

  @Test
  @DisplayName(
      "T-BC14-A20 AC-BC14-25 RollbackMatchingPolicy(5, \"revert\"): the lock first, then BC-11 rollBack(5, \"revert\", admin); audited ROLLBACK_MATCHING_POLICY with targetId \"9\" (the new version); the #18 BC-11 then publishes for version 9 is not audited again")
  void rollbackIsRoutedAndAudited() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new RollbackMatchingPolicy(5, "revert", h.policyOwner)));

    assertThat(h.calls.sequence().getFirst()).isEqualTo(LOCK);
    assertThat(h.calls.of("matchingPolicy.rollBack").get(0).args())
        .containsExactly(5, "revert", BackOfficeHarness.adminOf(h.policyOwner));
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.policyOwner,
        AdminAction.ROLLBACK_MATCHING_POLICY,
        AuditTargetType.MATCHING_POLICY,
        "9",
        ActionOutcome.ACCEPTED);
    assertThat(entry.reason()).isEqualTo("revert");
    assertSteps(result, entry);

    h.events.clear();
    h.weightsChanged(
        FakeMatchingPolicyPort.ROLLBACK_VERSION,
        BackOfficeHarness.adminOf(h.policyOwner),
        "revert");

    assertThat(h.audit.size()).isOne();
    assertThat(h.recorded()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A20 INV-BC14-07 a blank reason is BACK_OFFICE_REASON_REQUIRED and BC-11 is not called")
  void rollbackNeedsAReason() {
    assertFailure(
        h.bus.send(new RollbackMatchingPolicy(5, "", h.policyOwner)),
        Codes.REASON_REQUIRED,
        ErrorKind.VALIDATION);

    assertThat(h.calls.count("matchingPolicy.rollBack")).isZero();
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A20 AC-BC14-25 BC-11 answers MATCHING_POLICY_VERSION_NOT_FOUND (NOT_FOUND) or MATCHING_ROLLBACK_TARGET_ACTIVE (INVALID_STATE): audited REJECTED with the code, nothing else is written, the command is a Success")
  void rollbackRejectedByTheOwner() {
    h.matchingPolicy.failing(
        "rollBack", 5, Error.notFound("MATCHING_POLICY_VERSION_NOT_FOUND", "No such version."));
    h.matchingPolicy.failing(
        "rollBack", 6, Error.invalidState("MATCHING_ROLLBACK_TARGET_ACTIVE", "Already active."));

    CompositeAdminActionResult missing =
        assertSuccess(h.bus.send(new RollbackMatchingPolicy(5, "revert", h.policyOwner)));
    CompositeAdminActionResult active =
        assertSuccess(h.bus.send(new RollbackMatchingPolicy(6, "revert", h.policyOwner)));

    assertThat(missing.steps().get(0).ownerErrorCode())
        .isEqualTo("MATCHING_POLICY_VERSION_NOT_FOUND");
    assertThat(missing.steps().get(0).ownerErrorKind()).isEqualTo(ErrorKind.NOT_FOUND);
    assertThat(active.steps().get(0).ownerErrorCode()).isEqualTo("MATCHING_ROLLBACK_TARGET_ACTIVE");
    assertThat(active.steps().get(0).ownerErrorKind()).isEqualTo(ErrorKind.INVALID_STATE);
    assertThat(h.audit.byOutcome(ActionOutcome.REJECTED)).hasSize(2);
    assertThat(h.audit.byOutcome(ActionOutcome.ACCEPTED)).isEmpty();
  }

  // ------------------------------------------------------------------ A21

  @Test
  @DisplayName(
      "T-BC14-A21 PublishTaxonomyRelease by an administrator: BC-02 publishRelease(admin); audited PUBLISH_TAXONOMY_RELEASE (target TAXONOMY) with targetId \"4\"; one #38")
  void publishTaxonomy() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new PublishTaxonomyRelease(h.admin)));

    assertThat(h.calls.of("taxonomy.publishRelease").get(0).args())
        .containsExactly(BackOfficeHarness.adminOf(h.admin));
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.PUBLISH_TAXONOMY_RELEASE,
        AuditTargetType.TAXONOMY,
        "4",
        ActionOutcome.ACCEPTED);
    assertThat(entry.reason()).isNull();
    assertSteps(result, entry);
  }

  @Test
  @DisplayName(
      "T-BC14-A21 BC-02 answers TAXONOMY_CHANGE_SET_EMPTY (INVALID_STATE): audited REJECTED with the code, the command is a Success")
  void emptyChangeSetIsRejected() {
    h.taxonomy.failing(
        "publishRelease", "*", Error.invalidState(Codes.TAXONOMY_EMPTY, "Nothing to publish."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new PublishTaxonomyRelease(h.admin)));

    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.TAXONOMY_EMPTY);
    assertSteps(result, entry);
  }

  // ------------------------------------------------------------------ A24

  @Test
  @DisplayName(
      "T-BC14-A24 #34 PartnerOnboarded(P, \"Org\"): ListOnboardedPartners shows P with organizationName \"Org\" and the time of the event; the same envelope delivered again leaves one entry; nothing is audited")
  void onboardedPartnerIsListed() {
    PartnerId partner = h.newPartner();
    Instant at = h.clock.instant().minus(Duration.ofHours(3));
    var envelope =
        h.envelopeAt(
            at,
            new org.jobsite.partnerintegration.contracts.events.PartnerOnboarded(partner, "Org"));

    assertThat(h.deliver(BackOfficeHarness.ON_PARTNER_ONBOARDED, envelope).isSuccess()).isTrue();
    assertThat(h.deliver(BackOfficeHarness.ON_PARTNER_ONBOARDED, envelope).isSuccess()).isTrue();

    Page<OnboardedPartnerEntry> page =
        assertSuccess(h.bus.ask(new ListOnboardedPartners(0, 20, h.admin)));
    assertThat(page.items()).hasSize(1);
    assertThat(page.items().get(0).partnerId()).isEqualTo(partner);
    assertThat(page.items().get(0).organizationName()).isEqualTo("Org");
    assertThat(page.items().get(0).onboardedAt()).isEqualTo(at);
    assertThat(page.totalItems()).isOne();
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A24 two partners are two entries, and the list validates its paging (page -1, size 0, size 101 are BACK_OFFICE_INVALID_PAGE)")
  void partnerListPaging() {
    h.partnerOnboarded(h.newPartner(), "One", h.clock.instant().minusSeconds(60));
    h.partnerOnboarded(h.newPartner(), "Two", h.clock.instant());

    Page<OnboardedPartnerEntry> page =
        assertSuccess(h.bus.ask(new ListOnboardedPartners(0, 20, h.admin)));

    assertThat(page.items())
        .extracting(OnboardedPartnerEntry::organizationName)
        .containsExactlyInAnyOrder("One", "Two");
    assertFailure(
        h.bus.ask(new ListOnboardedPartners(-1, 20, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.ask(new ListOnboardedPartners(0, 0, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.ask(new ListOnboardedPartners(0, 101, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
  }

  // ------------------------------------------------------------------ A25

  @Test
  @DisplayName(
      "T-BC14-A25 ApprovePartner: BC-08 approve(P, admin) accepted, audited APPROVE_PARTNER (target PARTNER, P), one #38")
  void approvePartner() {
    PartnerId partner = h.newPartner();

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new ApprovePartner(partner, h.admin)));

    assertThat(h.calls.of("partnersAdmin.approve").get(0).args())
        .containsExactly(partner, BackOfficeHarness.adminOf(h.admin));
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.APPROVE_PARTNER,
        AuditTargetType.PARTNER,
        partner.value().toString(),
        ActionOutcome.ACCEPTED);
    assertSteps(result, entry);
  }

  @Test
  @DisplayName(
      "T-BC14-A25 SetPartnerRecommended, SuspendPartner (reason) and ReinstatePartner are routed with their arguments and audited under their own action")
  void otherPartnerActions() {
    PartnerId partner = h.newPartner();
    AdminId admin = BackOfficeHarness.adminOf(h.admin);

    assertSuccess(h.bus.send(new SetPartnerRecommended(partner, true, h.admin)));
    assertSuccess(h.bus.send(new SuspendPartner(partner, "contract breach", h.admin)));
    assertSuccess(h.bus.send(new ReinstatePartner(partner, h.admin)));

    assertThat(h.calls.of("partnersAdmin.setMoLRecommended").get(0).args())
        .containsExactly(partner, admin, true);
    assertThat(h.calls.of("partnersAdmin.suspend").get(0).args())
        .containsExactly(partner, admin, "contract breach");
    assertThat(h.calls.of("partnersAdmin.reinstate").get(0).args()).containsExactly(partner, admin);
    assertThat(h.audit.byAction(AdminAction.SET_PARTNER_RECOMMENDED)).hasSize(1);
    assertThat(h.audit.byAction(AdminAction.SUSPEND_PARTNER)).hasSize(1);
    assertThat(h.audit.byAction(AdminAction.SUSPEND_PARTNER).get(0).reason())
        .isEqualTo("contract breach");
    assertThat(h.audit.byAction(AdminAction.REINSTATE_PARTNER)).hasSize(1);
    assertThat(h.audit.all())
        .allMatch(e ->
            e.targetType() == AuditTargetType.PARTNER
                && e.targetId().equals(partner.value().toString()));
  }

  @Test
  @DisplayName(
      "T-BC14-A25 INV-BC14-07 suspending a partner needs a reason: blank is BACK_OFFICE_REASON_REQUIRED and BC-08 is not called")
  void suspendNeedsAReason() {
    assertFailure(
        h.bus.send(new SuspendPartner(h.newPartner(), "  ", h.admin)),
        Codes.REASON_REQUIRED,
        ErrorKind.VALIDATION);

    assertThat(h.calls.size()).isZero();
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A25 INV-BC14-04 BC-08 rejects the approval (PARTNER_INVALID_TRANSITION): audited REJECTED with the code")
  void partnerRejectionIsAudited() {
    PartnerId partner = h.newPartner();
    h.partnersAdmin.failing(
        "approve", partner, Error.invalidState("PARTNER_INVALID_TRANSITION", "Not pending."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new ApprovePartner(partner, h.admin)));

    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo("PARTNER_INVALID_TRANSITION");
    assertSteps(result, entry);
  }
}
