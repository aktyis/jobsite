package org.jobsite.partnerintegration.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ADMIN;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ORGANIZATION;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.T0;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.WEBSITE;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertSuccess;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.acceptance.support.Codes;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.Partner;
import org.jobsite.partnerintegration.contracts.api.PartnerSummaryView;
import org.jobsite.partnerintegration.contracts.events.PartnerOnboarded;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S2 — PartnerAdministrationApi (approve, MoL flag, suspend, reinstate) and
 * PartnerDirectoryReader (package §9.3, §10, AC-02; BC-14 replaced by calling the facades).
 */
@Tag("BC-08")
class PartnerAdministrationAcceptanceTest {

  private static final PartnerId UNKNOWN =
      new PartnerId(UUID.fromString("00000000-0000-4000-a000-0000000dead8"));

  private final PartnerIntegrationHarness h = new PartnerIntegrationHarness();

  @Test
  @DisplayName(
      "T-BC08-A02 AC-BC08-02 approve a MoL-recommended partner: Success, APPROVED with approvedAt = now, exactly one PartnerOnboarded(partnerId, organizationName) with aggregateId = partnerId")
  void approveRecommended() {
    Partner p = h.givenRegistered(WEBSITE);
    assertSuccess(h.admin.setMoLRecommended(p.id(), ADMIN, true));
    h.clock.advance(Duration.ofHours(2));

    assertSuccess(h.admin.approve(p.id(), ADMIN));

    var d = h.details(p.id());
    assertThat(String.valueOf(d.status())).isEqualTo("APPROVED");
    assertThat(d.molRecommended()).isTrue();
    assertThat(d.approvedAt()).isEqualTo(T0.plus(Duration.ofHours(2)));
    assertThat(h.eventsFor(p.id())).containsExactly(new PartnerOnboarded(p.id(), ORGANIZATION));
    assertThat(h.events.events().get(0).aggregateId()).isEqualTo(p.id().value().toString());
  }

  @Test
  @DisplayName(
      "AC-BC08-02 INV-BC08-02 approve without the MoL flag -> PARTNER_INTEGRATION_NOT_MOL_RECOMMENDED (INVALID_STATE, 409); stays REGISTERED, no event")
  void approveNotRecommended() {
    Partner p = h.givenRegistered(WEBSITE);

    assertFailure(
        h.admin.approve(p.id(), ADMIN), Codes.NOT_MOL_RECOMMENDED, ErrorKind.INVALID_STATE);

    assertThat(String.valueOf(h.details(p.id()).status())).isEqualTo("REGISTERED");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC08-02 approve twice -> PARTNER_INTEGRATION_INVALID_TRANSITION (INVALID_STATE); still exactly one PartnerOnboarded")
  void approveTwice() {
    Partner p = h.givenApproved(WEBSITE);

    assertFailure(
        h.admin.approve(p.id(), ADMIN), Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);

    assertThat(h.events.eventsOfType(PartnerOnboarded.class)).hasSize(1);
  }

  @Test
  @DisplayName(
      "FR-97 the MoL flag can be cleared again; approve after clearing -> NOT_MOL_RECOMMENDED")
  void clearMoLFlag() {
    Partner p = h.givenRegistered(WEBSITE);
    assertSuccess(h.admin.setMoLRecommended(p.id(), ADMIN, true));
    assertSuccess(h.admin.setMoLRecommended(p.id(), ADMIN, false));

    assertThat(h.details(p.id()).molRecommended()).isFalse();
    assertFailure(h.admin.approve(p.id(), ADMIN), Codes.NOT_MOL_RECOMMENDED);
  }

  @Test
  @DisplayName(
      "§5.2 suspend (reason) -> SUSPENDED; reinstate -> APPROVED; neither publishes an event (local changes, §8.1)")
  void suspendAndReinstate() {
    Partner p = h.givenApproved(WEBSITE);
    h.events.clear();

    assertSuccess(h.admin.suspend(p.id(), ADMIN, "abuse"));
    assertThat(String.valueOf(h.details(p.id()).status())).isEqualTo("SUSPENDED");

    assertSuccess(h.admin.reinstate(p.id(), ADMIN));
    assertThat(String.valueOf(h.details(p.id()).status())).isEqualTo("APPROVED");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "§10 suspend with a blank reason -> PARTNER_INTEGRATION_REASON_REQUIRED (VALIDATION); stays APPROVED")
  void suspendNeedsReason() {
    Partner p = h.givenApproved(WEBSITE);

    assertFailure(h.admin.suspend(p.id(), ADMIN, " "), Codes.REASON_REQUIRED, ErrorKind.VALIDATION);
    assertFailure(h.admin.suspend(p.id(), ADMIN, null), Codes.REASON_REQUIRED);

    assertThat(String.valueOf(h.details(p.id()).status())).isEqualTo("APPROVED");
  }

  @Test
  @DisplayName(
      "§5.2 invalid transitions -> PARTNER_INTEGRATION_INVALID_TRANSITION: suspend a REGISTERED partner, reinstate an APPROVED one, approve a SUSPENDED one")
  void invalidTransitions() {
    Partner registered = h.givenRegistered(WEBSITE);
    Partner approved = h.givenApproved("https://other-jobs.ps");
    Partner suspended = h.givenApproved("https://third-jobs.ps");
    assertSuccess(h.admin.suspend(suspended.id(), ADMIN, "abuse"));

    assertFailure(h.admin.suspend(registered.id(), ADMIN, "abuse"), Codes.INVALID_TRANSITION);
    assertFailure(h.admin.reinstate(approved.id(), ADMIN), Codes.INVALID_TRANSITION);
    assertFailure(h.admin.approve(suspended.id(), ADMIN), Codes.INVALID_TRANSITION);
  }

  @Test
  @DisplayName(
      "§10 every admin command on an unknown partner -> PARTNER_INTEGRATION_NOT_FOUND (NOT_FOUND)")
  void unknownPartner() {
    assertFailure(
        h.admin.setMoLRecommended(UNKNOWN, ADMIN, true), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(h.admin.approve(UNKNOWN, ADMIN), Codes.NOT_FOUND);
    assertFailure(h.admin.suspend(UNKNOWN, ADMIN, "abuse"), Codes.NOT_FOUND);
    assertFailure(h.admin.reinstate(UNKNOWN, ADMIN), Codes.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "T-BC08-A13 PartnerDirectoryReader.list({APPROVED}, 0, 10) with 3 approved of 5 -> kernel Page(items=3, page=0, size=10, totalItems=3), newest registration first; empty statuses = all")
  void listApproved() {
    Partner a1 = h.givenApproved("https://a1.ps");
    h.clock.advance(Duration.ofMinutes(1));
    h.givenRegistered("https://r1.ps");
    h.clock.advance(Duration.ofMinutes(1));
    Partner a2 = h.givenApproved("https://a2.ps");
    h.clock.advance(Duration.ofMinutes(1));
    h.givenRegistered("https://r2.ps");
    h.clock.advance(Duration.ofMinutes(1));
    Partner a3 = h.givenApproved("https://a3.ps");

    Page<PartnerSummaryView> page = h.directory.list(Set.of("APPROVED"), 0, 10);

    assertThat(page.page()).isZero();
    assertThat(page.size()).isEqualTo(10);
    assertThat(page.totalItems()).isEqualTo(3);
    assertThat(page.items())
        .extracting(PartnerSummaryView::partnerId)
        .containsExactly(a3.id(), a2.id(), a1.id());
    assertThat(page.items()).allSatisfy(v -> assertThat(v.status()).isEqualTo("APPROVED"));

    Page<PartnerSummaryView> all = h.directory.list(Set.of(), 0, 2);
    assertThat(all.totalItems()).isEqualTo(5);
    assertThat(all.items()).hasSize(2);
    assertThat(h.directory.list(Set.of(), 2, 2).items()).hasSize(1);
  }

  @Test
  @DisplayName(
      "S2 PartnerDirectoryReader.findById: summary with kernel PartnerId, website, status, MoL flag, activeMappingVersion (null, then 1), registeredAt, approvedAt; unknown -> empty")
  void findSummary() {
    Partner p = h.givenApproved(WEBSITE);
    Instant approvedAt = h.clock.instant();

    PartnerSummaryView before = h.directory.findById(p.id()).orElseThrow();
    assertThat(before)
        .isEqualTo(
            new PartnerSummaryView(
                p.id(), ORGANIZATION, URI.create(WEBSITE), "APPROVED", true, null, T0, approvedAt));

    h.givenActiveMapping(p, PartnerIntegrationHarness.standardMappings());
    assertThat(h.directory.findById(p.id()).orElseThrow().activeMappingVersion()).isEqualTo(1);
    assertThat(h.directory.findById(UNKNOWN)).isEmpty();
  }

  @Test
  @DisplayName(
      "CX-05 Q-BC08-P20 list preconditions: page < 0, size 0 or 101, or an unknown status name -> IllegalArgumentException")
  void listPreconditions() {
    h.givenRegistered(WEBSITE);

    assertThatThrownBy(() -> h.directory.list(Set.of(), -1, 10))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.directory.list(Set.of(), 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.directory.list(Set.of(), 0, 101))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.directory.list(Set.of("ACTIVE"), 0, 10))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(h.directory.list(Set.of("REGISTERED", "SUSPENDED"), 0, 100).items()).hasSize(1);
    assertThat(h.directory.list(Set.of(), 0, 1).size()).isEqualTo(1);
  }
}
