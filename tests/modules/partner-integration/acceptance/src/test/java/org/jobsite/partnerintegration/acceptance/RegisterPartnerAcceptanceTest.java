package org.jobsite.partnerintegration.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ADMIN_ACTOR;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.CONTACT_EMAIL;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.CONTACT_NAME;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.CONTACT_PHONE;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.ORGANIZATION;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.T0;
import static org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.WEBSITE;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.partnerintegration.acceptance.support.ResultAssertions.assertSuccess;

import java.net.URI;
import java.util.UUID;
import java.util.stream.Stream;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.partnerintegration.acceptance.support.Codes;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness;
import org.jobsite.partnerintegration.acceptance.support.PartnerIntegrationHarness.Partner;
import org.jobsite.partnerintegration.application.command.RegisterPartnerCommand;
import org.jobsite.partnerintegration.application.query.GetPartnerQuery;
import org.jobsite.partnerintegration.application.query.PartnerDetailsView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Slice S1 — RegisterPartner and GetPartner (package §10, §14.2 AC-01, AC-15; G-XQ-13). */
@Tag("BC-08")
class RegisterPartnerAcceptanceTest {

  private final PartnerIntegrationHarness h = new PartnerIntegrationHarness();

  private static RegisterPartnerCommand command(
      UserAccountId user,
      String organizationName,
      URI website,
      String contactName,
      String contactEmail,
      String contactPhone) {
    return new RegisterPartnerCommand(
        TestActors.partner(user),
        organizationName,
        website,
        contactName,
        contactEmail,
        contactPhone);
  }

  @Test
  @DisplayName(
      "T-BC08-A01 AC-BC08-01 RegisterPartner by PARTNER user U: stored REGISTERED with contactUserAccountId = U, not MoL-recommended, no mapping, registeredAt = now; no event")
  void registers() {
    UserAccountId u = h.newUser();

    PartnerId id = assertSuccess(h.register(PartnerIntegrationHarness.registration(u, WEBSITE)));

    assertThat(h.partners.get(id).contactUserAccountId()).isEqualTo(u);
    PartnerDetailsView d = h.details(id);
    assertThat(d.partnerId()).isEqualTo(id);
    assertThat(String.valueOf(d.status())).isEqualTo("REGISTERED");
    assertThat(d.organizationName()).isEqualTo(ORGANIZATION);
    assertThat(d.website()).isEqualTo(URI.create(WEBSITE));
    assertThat(d.molRecommended()).isFalse();
    assertThat(d.activeMappingVersion()).isNull();
    assertThat(d.registeredAt()).isEqualTo(T0);
    assertThat(d.approvedAt()).isNull();
    assertThat(d.contactName()).isEqualTo(CONTACT_NAME);
    assertThat(d.contactEmail()).isEqualTo(CONTACT_EMAIL);
    assertThat(d.contactPhone()).isEqualTo(CONTACT_PHONE);
    assertThat(d.contactUserAccountId()).isEqualTo(u);
    assertThat(h.mappings(id)).isEmpty();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName("AC-BC08-01 the technical contact phone is optional")
  void phoneOptional() {
    PartnerId id =
        assertSuccess(
            h.register(
                command(
                    h.newUser(),
                    ORGANIZATION,
                    URI.create(WEBSITE),
                    CONTACT_NAME,
                    CONTACT_EMAIL,
                    null)));

    assertThat(h.details(id).contactPhone()).isNull();
  }

  static Stream<Arguments> invalidRegistrations() {
    URI site = URI.create("https://valid-site.ps");
    return Stream.of(
        Arguments.of("blank organization name", "  ", site, CONTACT_NAME, CONTACT_EMAIL),
        Arguments.of("missing organization name", null, site, CONTACT_NAME, CONTACT_EMAIL),
        Arguments.of(
            "organization name over 200", "x".repeat(201), site, CONTACT_NAME, CONTACT_EMAIL),
        Arguments.of("missing website", ORGANIZATION, null, CONTACT_NAME, CONTACT_EMAIL),
        Arguments.of(
            "relative website",
            ORGANIZATION,
            URI.create("samplejobsite.ps"),
            CONTACT_NAME,
            CONTACT_EMAIL),
        Arguments.of(
            "non-http website",
            ORGANIZATION,
            URI.create("ftp://samplejobsite.ps"),
            CONTACT_NAME,
            CONTACT_EMAIL),
        Arguments.of("blank contact name", ORGANIZATION, site, " ", CONTACT_EMAIL),
        Arguments.of("missing contact email", ORGANIZATION, site, CONTACT_NAME, null),
        Arguments.of("blank contact email", ORGANIZATION, site, CONTACT_NAME, " "));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidRegistrations")
  @DisplayName(
      "AC-BC08-01 INV-BC08-01 missing or invalid registration fields -> PARTNER_INTEGRATION_VALIDATION_FAILED (VALIDATION, HTTP 400); nothing stored")
  void invalidRegistration(
      String label, String organizationName, URI website, String contactName, String contactEmail) {
    assertFailure(
        h.register(
            command(h.newUser(), organizationName, website, contactName, contactEmail, null)),
        Codes.VALIDATION_FAILED,
        ErrorKind.VALIDATION);

    assertThat(h.partners.count()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC08-A10 AC-BC08-15 a user who is already a partner contact registers again (other website) -> PARTNER_INTEGRATION_USER_ALREADY_PARTNER (CONFLICT, HTTP 409); still one partner")
  void userAlreadyPartner() {
    Partner first = h.givenRegistered(WEBSITE);

    assertFailure(
        h.register(PartnerIntegrationHarness.registration(first.user(), "https://second-site.ps")),
        Codes.USER_ALREADY_PARTNER,
        ErrorKind.CONFLICT);

    assertThat(h.partners.count()).isOne();
  }

  @Test
  @DisplayName(
      "AC-BC08-15 Q-BC08-P01 the user check comes before the website check: same user and same website -> USER_ALREADY_PARTNER")
  void userCheckFirst() {
    Partner first = h.givenRegistered(WEBSITE);

    assertFailure(
        h.register(PartnerIntegrationHarness.registration(first.user(), WEBSITE)),
        Codes.USER_ALREADY_PARTNER);
  }

  @Test
  @DisplayName(
      "BC08-Q10 Q-BC08-P23 website unique case-insensitively, a bare trailing '/' ignored -> PARTNER_INTEGRATION_DUPLICATE_WEBSITE (CONFLICT); the stored website keeps its original spelling")
  void duplicateWebsite() {
    PartnerId first = h.givenRegistered("https://Other-Jobs.ps").id();

    assertFailure(
        h.register(PartnerIntegrationHarness.registration(h.newUser(), "https://other-jobs.ps/")),
        Codes.DUPLICATE_WEBSITE,
        ErrorKind.CONFLICT);
    assertFailure(
        h.register(PartnerIntegrationHarness.registration(h.newUser(), "https://OTHER-JOBS.PS")),
        Codes.DUPLICATE_WEBSITE);

    assertThat(h.partners.count()).isOne();
    assertThat(h.details(first).website()).isEqualTo(URI.create("https://Other-Jobs.ps"));
  }

  @Test
  @DisplayName(
      "S1 GetPartner: the contact user and an ADMIN read the partner; another partner's user -> PARTNER_INTEGRATION_NOT_PARTNER_USER (FORBIDDEN); unknown id -> PARTNER_INTEGRATION_NOT_FOUND (NOT_FOUND)")
  void getPartnerAccess() {
    Partner p = h.givenRegistered(WEBSITE);
    Partner other = h.givenRegistered("https://other-jobs.ps");

    assertThat(assertSuccess(h.bus.ask(new GetPartnerQuery(p.actor(), p.id()))).partnerId())
        .isEqualTo(p.id());
    assertThat(assertSuccess(h.bus.ask(new GetPartnerQuery(ADMIN_ACTOR, p.id()))).partnerId())
        .isEqualTo(p.id());
    assertFailure(
        h.bus.ask(new GetPartnerQuery(other.actor(), p.id())),
        Codes.NOT_PARTNER_USER,
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.ask(new GetPartnerQuery(ADMIN_ACTOR, new PartnerId(UUID.randomUUID()))),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }
}
