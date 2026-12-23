package org.jobsite.notification.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.notification.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.notification.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.notification.acceptance.support.Codes;
import org.jobsite.notification.acceptance.support.Fixtures;
import org.jobsite.notification.acceptance.support.NotificationHarness;
import org.jobsite.notification.application.command.UpdateTemplate;
import org.jobsite.notification.application.query.GetTemplate;
import org.jobsite.notification.application.query.ListTemplates;
import org.jobsite.notification.application.query.PreviewTemplate;
import org.jobsite.notification.application.query.SearchDeliveryLog;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.DeliveryFilter;
import org.jobsite.notification.domain.model.DeliveryLogView;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.RenderedMessage;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.model.TemplateView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S7: the admin side, templates (edit, preview) and the delivery log search. */
class AdminAcceptanceTest {

  private static final TemplateKey NEW_MATCH = new TemplateKey("new-match");
  private static final Set<String> PERSONAL_NAME_PARAMS =
      Set.of("name", "firstName", "lastName", "fullName");

  private NotificationHarness h;
  private Actor admin;

  @BeforeEach
  void setUp() {
    h = new NotificationHarness();
    admin = h.adminActor();
  }

  private org.jobsite.buildingblocks.domain.Result<TemplateView> update(
      TemplateKey key, Channel channel, Language language, String subject, String body) {
    return h.bus.send(new UpdateTemplate(admin, key, channel, language, subject, body));
  }

  // ------------------------------------------------------------------ A19

  @Test
  @DisplayName(
      "T-BC15-A19 AC-BC15-05 UpdateTemplate(new-match EMAIL EN, body with {{jobTitle}}) stores subject and body for that version only and records the admin; the AR version is still there; PreviewTemplate renders sample params")
  void updateAndPreview() {
    Language en = Language.EN;
    String arBefore = h.templates.find(NEW_MATCH, Channel.EMAIL, Language.AR).orElseThrow().body();

    TemplateView view =
        assertSuccess(
            update(
                NEW_MATCH,
                Channel.EMAIL,
                en,
                "New match",
                "Found {{jobTitle}} for you ({{matchScore}}%)"));

    assertThat(view.key()).isEqualTo(NEW_MATCH);
    assertThat(view.channel()).isEqualTo(Channel.EMAIL);
    assertThat(view.language()).isEqualTo(en);
    assertThat(view.subject()).isEqualTo("New match");
    assertThat(view.body()).isEqualTo("Found {{jobTitle}} for you ({{matchScore}}%)");
    assertThat(view.updatedBy()).isEqualTo(TestActors.ADMIN_ACCOUNT);
    assertThat(h.templates.find(NEW_MATCH, Channel.EMAIL, en).orElseThrow().body())
        .isEqualTo("Found {{jobTitle}} for you ({{matchScore}}%)");
    assertThat(h.templates.find(NEW_MATCH, Channel.EMAIL, Language.AR).orElseThrow().body())
        .as("the AR version is untouched and still present")
        .isEqualTo(arBefore);

    RenderedMessage preview =
        assertSuccess(
            h.bus.ask(
                new PreviewTemplate(
                    admin,
                    NEW_MATCH,
                    Channel.EMAIL,
                    en,
                    Map.of("jobTitle", "Welder", "matchScore", "90"))));
    assertThat(preview.subject()).isEqualTo("New match");
    assertThat(preview.body()).isEqualTo("Found Welder for you (90%)");
  }

  @Test
  @DisplayName(
      "T-BC15-A19 U13 PreviewTemplate with a missing sample param is NOTIFICATION_TEMPLATE_PARAM_MISSING (validation); markup in a sample param is escaped in an email preview")
  void previewErrorsAndEscaping() {
    assertSuccess(
        update(
            NEW_MATCH,
            Channel.EMAIL,
            Language.EN,
            "New match",
            "Found {{jobTitle}} ({{matchScore}})"));

    assertFailure(
        h.bus.ask(
            new PreviewTemplate(
                admin, NEW_MATCH, Channel.EMAIL, Language.EN, Map.of("jobTitle", "Welder"))),
        Codes.TEMPLATE_PARAM_MISSING,
        ErrorKind.VALIDATION);

    RenderedMessage escaped =
        assertSuccess(
            h.bus.ask(
                new PreviewTemplate(
                    admin,
                    NEW_MATCH,
                    Channel.EMAIL,
                    Language.EN,
                    Map.of("jobTitle", "<i>x</i>", "matchScore", "1"))));
    assertThat(escaped.body()).doesNotContain("<i>");
  }

  @Test
  @DisplayName(
      "T-BC15-U11 U12 AC-BC15-05 UpdateTemplate refuses: a placeholder outside the key's allowed set or a personal-name placeholder (INVALID_PLACEHOLDER), a blank body (BODY_REQUIRED), an EMAIL or IN_APP template without subject (SUBJECT_REQUIRED); the stored template stays as it was")
  void updateValidation() {
    String before = h.templates.find(NEW_MATCH, Channel.EMAIL, Language.EN).orElseThrow().body();

    assertFailure(
        update(NEW_MATCH, Channel.EMAIL, Language.EN, "s", "Hello {{unknown}}"),
        Codes.TEMPLATE_INVALID_PLACEHOLDER,
        ErrorKind.VALIDATION);
    assertFailure(
        update(NEW_MATCH, Channel.EMAIL, Language.EN, "s", "Hello {{name}}"),
        Codes.TEMPLATE_INVALID_PLACEHOLDER,
        ErrorKind.VALIDATION);
    assertFailure(
        update(NEW_MATCH, Channel.EMAIL, Language.EN, "s", "   "),
        Codes.TEMPLATE_BODY_REQUIRED,
        ErrorKind.VALIDATION);
    assertFailure(
        update(NEW_MATCH, Channel.EMAIL, Language.EN, null, "Hello"),
        Codes.TEMPLATE_SUBJECT_REQUIRED,
        ErrorKind.VALIDATION);
    assertFailure(
        update(NEW_MATCH, Channel.IN_APP, Language.EN, " ", "Hello"),
        Codes.TEMPLATE_SUBJECT_REQUIRED,
        ErrorKind.VALIDATION);

    assertThat(h.templates.find(NEW_MATCH, Channel.EMAIL, Language.EN).orElseThrow().body())
        .isEqualTo(before);
  }

  @Test
  @DisplayName(
      "T-BC15-A19 package §3 body limits: an EMAIL body of 10 000 characters is accepted and 10 001 is NOTIFICATION_TEMPLATE_TOO_LONG; an SMS body of 480 is accepted and 481 is too long")
  void lengthLimits() {
    TemplateKey locked = new TemplateKey("account-locked");

    assertSuccess(update(NEW_MATCH, Channel.EMAIL, Language.EN, "s", "a".repeat(10_000)));
    assertFailure(
        update(NEW_MATCH, Channel.EMAIL, Language.EN, "s", "a".repeat(10_001)),
        Codes.TEMPLATE_TOO_LONG,
        ErrorKind.VALIDATION);
    assertSuccess(update(locked, Channel.SMS, Language.EN, null, "b".repeat(480)));
    assertFailure(
        update(locked, Channel.SMS, Language.EN, null, "b".repeat(481)),
        Codes.TEMPLATE_TOO_LONG,
        ErrorKind.VALIDATION);
  }

  @Test
  @DisplayName(
      "T-BC15-A19 UpdateTemplate of an unknown key, or of a channel the key has no template for (new-match has no SMS), is NOTIFICATION_TEMPLATE_NOT_FOUND (not found)")
  void unknownTemplate() {
    assertFailure(
        update(new TemplateKey("no-such-key"), Channel.EMAIL, Language.EN, "s", "b"),
        Codes.TEMPLATE_NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertFailure(
        update(NEW_MATCH, Channel.SMS, Language.EN, null, "b"),
        Codes.TEMPLATE_NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "T-BC15-A19 AC-BC15-05 GetTemplate(new-match) answers every channel x language version with the allowed params of the key; no template of any key allows a personal-name param (U20); ListTemplates covers every catalog key and the digest")
  void readTemplates() {
    List<TemplateView> versions = assertSuccess(h.bus.ask(new GetTemplate(admin, NEW_MATCH)));

    assertThat(
            versions.stream()
                .map(v -> v.channel() + "/" + v.language())
                .collect(Collectors.toSet()))
        .isEqualTo(Set.of("EMAIL/AR", "EMAIL/EN", "IN_APP/AR", "IN_APP/EN"));
    assertThat(versions)
        .allSatisfy(v -> assertThat(v.allowedParams()).contains("jobTitle", "matchScore"));

    List<TemplateView> all = assertSuccess(h.bus.ask(new ListTemplates(admin)));
    Set<String> keys = all.stream().map(v -> v.key().value()).collect(Collectors.toSet());
    Set<String> expected = new HashSet<>(Fixtures.paramsByKey().keySet());
    expected.add("digest");
    assertThat(keys).containsAll(expected);
    assertThat(all)
        .allSatisfy(
            v -> assertThat(v.allowedParams()).doesNotContainAnyElementsOf(PERSONAL_NAME_PARAMS));

    assertFailure(
        h.bus.ask(new GetTemplate(admin, new TemplateKey("no-such-key"))),
        Codes.TEMPLATE_NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  // ------------------------------------------------------------------ A20

  /**
   * Six EMAIL deliveries over six hours: U1 delivered, delivered, failed; U2 skipped, delivered,
   * delivered.
   */
  private record Log(UserAccountId u1, UserAccountId u2, List<Instant> at) {}

  private Log sixDeliveries() {
    JobSeekerId a = h.seeker();
    JobSeekerId b = h.seeker();
    Log log = new Log(h.account(a), h.account(b), new java.util.ArrayList<>());
    // t0: U1 welcome, delivered
    step(log, new JobSeekerRegistered(a, Language.AR, h.clock.instant()));
    // t1: U1 nudge, delivered
    step(log, new OnboardingLevelCompleted(a, 1));
    // t2: U2 welcome, skipped (no contact any more)
    h.contacts.erase(log.u2());
    step(log, new JobSeekerRegistered(b, Language.AR, h.clock.instant()));
    h.contact(log.u2(), "u2@example.ps", true, NotificationHarness.MOBILE, true, Language.AR);
    // t3: U2 nudge, delivered
    step(log, new OnboardingLevelCompleted(b, 1));
    // t4: U1 nudge, failed (address rejected)
    h.gateway.rejecting();
    step(log, new OnboardingLevelCompleted(a, 2));
    h.gateway.healthy();
    // t5: U2 nudge, delivered
    step(log, new OnboardingLevelCompleted(b, 2));
    return log;
  }

  private void step(Log log, org.jobsite.buildingblocks.contracts.IntegrationEvent event) {
    log.at().add(h.clock.instant());
    h.receiveOk(event);
    h.runWorker();
    h.clock.advance(Duration.ofHours(1));
  }

  private Page<DeliveryLogView> search(DeliveryFilter filter, int page, int size) {
    return assertSuccess(h.bus.ask(new SearchDeliveryLog(admin, filter, page, size)));
  }

  private static DeliveryFilter filter(
      UserAccountId recipient,
      NotificationType type,
      Channel channel,
      DeliveryStatus status,
      Instant from,
      Instant to) {
    return new DeliveryFilter(recipient, type, channel, status, from, to);
  }

  @Test
  @DisplayName(
      "T-BC15-A20 AC-BC15-18 SearchDeliveryLog over six deliveries of two users: by user, type, channel and status the result is exactly the matching subset, newest first; a date range keeps the deliveries created inside it; the view shows the masked address, never the address")
  void searchByUserTypeStatusAndDate() {
    Log log = sixDeliveries();

    Page<DeliveryLogView> all = search(filter(null, null, null, null, null, null), 0, 50);
    assertThat(all.totalItems()).isEqualTo(6);
    assertThat(all.items().stream().map(DeliveryLogView::createdAt).toList())
        .isSortedAccordingTo(java.util.Comparator.reverseOrder());

    Page<DeliveryLogView> u1 = search(filter(log.u1(), null, null, null, null, null), 0, 50);
    assertThat(u1.totalItems()).isEqualTo(3);
    assertThat(u1.items()).allMatch(v -> v.recipientId().equals(log.u1().value()));

    assertThat(
            search(filter(null, NotificationType.ONBOARDING_NUDGE, null, null, null, null), 0, 50)
                .totalItems())
        .isEqualTo(4);
    assertThat(search(filter(null, null, Channel.EMAIL, null, null, null), 0, 50).totalItems())
        .isEqualTo(6);
    assertThat(search(filter(null, null, Channel.SMS, null, null, null), 0, 50).totalItems())
        .isZero();
    assertThat(
            search(filter(null, null, null, DeliveryStatus.DELIVERED, null, null), 0, 50)
                .totalItems())
        .isEqualTo(4);
    Page<DeliveryLogView> failed =
        search(filter(null, null, null, DeliveryStatus.FAILED, null, null), 0, 50);
    assertThat(failed.totalItems()).isEqualTo(1);
    assertThat(failed.items().get(0).lastErrorCode()).isEqualTo(Codes.ADDRESS_REJECTED);
    assertThat(failed.items().get(0).status()).isEqualTo("FAILED");
    assertThat(failed.items().get(0).channel()).isEqualTo("EMAIL");
    assertThat(failed.items().get(0).type()).isEqualTo("ONBOARDING_NUDGE");
    assertThat(
            search(filter(log.u2(), null, null, DeliveryStatus.DELIVERED, null, null), 0, 50)
                .totalItems())
        .isEqualTo(2);
    assertThat(
            search(filter(null, null, null, DeliveryStatus.SKIPPED, null, null), 0, 50)
                .totalItems())
        .isEqualTo(1);

    Instant from = log.at().get(2).minus(Duration.ofMinutes(30));
    Instant to = log.at().get(4).minus(Duration.ofMinutes(30));
    Page<DeliveryLogView> inRange = search(filter(null, null, null, null, from, to), 0, 50);
    assertThat(inRange.totalItems()).isEqualTo(2);
    assertThat(inRange.items())
        .allMatch(v -> !v.createdAt().isBefore(from) && !v.createdAt().isAfter(to));

    assertThat(all.items())
        .allSatisfy(v -> {
          if (v.maskedAddress() != null) {
            assertThat(v.maskedAddress()).contains("***").doesNotContain("example.ps");
          }
        });
    assertThat(all.items().stream().filter(v -> v.status().equals("DELIVERED")))
        .hasSize(4)
        .allSatisfy(v ->
            assertThat(v.maskedAddress())
                .isEqualTo(
                    v.recipientId().equals(log.u1().value())
                        ? NotificationHarness.MASKED_EMAIL
                        : "u***@e***.ps"));
  }

  @Test
  @DisplayName(
      "T-BC15-A20 AC-BC15-18 paging: with a page size of 2 the three deliveries of one user are two pages, newest first")
  void searchPaging() {
    Log log = sixDeliveries();

    Page<DeliveryLogView> first = search(filter(log.u1(), null, null, null, null, null), 0, 2);
    Page<DeliveryLogView> second = search(filter(log.u1(), null, null, null, null, null), 1, 2);

    assertThat(first.totalItems()).isEqualTo(3);
    assertThat(first.items()).hasSize(2);
    assertThat(second.items()).hasSize(1);
    assertThat(second.items().get(0).createdAt()).isBefore(first.items().get(1).createdAt());
  }

  @Test
  @DisplayName(
      "T-BC15-A20 package §10 a date range whose from is after its to is NOTIFICATION_INVALID_DATE_RANGE (validation)")
  void invalidDateRange() {
    Instant now = h.clock.instant();

    assertFailure(
        h.bus.ask(
            new SearchDeliveryLog(
                admin,
                filter(null, null, null, null, now, now.minus(Duration.ofSeconds(1))),
                0,
                20)),
        Codes.INVALID_DATE_RANGE,
        ErrorKind.VALIDATION);
  }
}
