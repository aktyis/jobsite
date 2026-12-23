package org.jobsite.notification.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.notification.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.notification.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.notification.acceptance.support.Codes;
import org.jobsite.notification.acceptance.support.NotificationHarness;
import org.jobsite.notification.application.command.DeleteNotification;
import org.jobsite.notification.application.command.MarkAllNotificationsRead;
import org.jobsite.notification.application.command.MarkNotificationRead;
import org.jobsite.notification.application.query.CountUnread;
import org.jobsite.notification.application.query.ListMyNotifications;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.InAppNotificationId;
import org.jobsite.notification.domain.model.InAppNotificationView;
import org.jobsite.notification.domain.model.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S6: the in-app notification center (list, unread count, read, read all, delete). */
class InAppAcceptanceTest {

  private NotificationHarness h;

  @BeforeEach
  void setUp() {
    h = new NotificationHarness();
  }

  private Page<InAppNotificationView> list(
      Actor actor, Boolean unreadOnly, int page, int size, Language language) {
    return assertSuccess(
        h.bus.ask(new ListMyNotifications(actor, unreadOnly, page, size, language)));
  }

  /** One onboarding nudge per minute: {@code count} in-app items, oldest first. */
  private List<InAppNotification> nudges(JobSeekerId s, int count) {
    // email off: only the in-app item is under test, and 25 emails would pass the daily limit
    h.preference(
        h.account(s), NotificationType.ONBOARDING_NUDGE, false, true, EmailFrequency.IMMEDIATE);
    for (int level = 1; level <= count; level++) {
      h.clock.advance(Duration.ofMinutes(1));
      h.receiveOk(new OnboardingLevelCompleted(s, level));
    }
    return h.inApp(h.account(s)).stream()
        .sorted(Comparator.comparing(InAppNotification::createdAt))
        .toList();
  }

  // ------------------------------------------------------------------ A17

  @Test
  @DisplayName(
      "T-BC15-A17 AC-BC15-10 AC-BC15-11 AC-BC15-12 25 items of which 5 are read and 2 deleted: page 0 of size 20 holds the 20 newest visible items, newest first, page 1 the other 3, the unread count is 18, every view carries type and category and the title in the requested language")
  void historyAndUnreadCount() {
    JobSeekerId s = h.seeker();
    JobSeekerId other = h.seeker();
    UserAccountId user = h.account(s);
    Actor actor = h.actorOf(user);
    List<InAppNotification> items = nudges(s, 25);
    nudges(other, 3);
    assertThat(items).hasSize(25);
    for (int i = 0; i < 5; i++) {
      assertSuccess(h.bus.send(new MarkNotificationRead(actor, items.get(i).id())));
    }
    for (int i = 5; i < 7; i++) {
      assertSuccess(h.bus.send(new DeleteNotification(actor, items.get(i).id())));
    }
    List<UUID> visibleNewestFirst =
        java.util.stream.IntStream.range(0, 25)
            .map(i -> 24 - i)
            .filter(i -> i != 5 && i != 6)
            .mapToObj(i -> items.get(i).id().value())
            .toList();

    Page<InAppNotificationView> first = list(actor, null, 0, 20, Language.EN);
    Page<InAppNotificationView> second = list(actor, null, 1, 20, Language.EN);

    assertThat(first.items().stream().map(InAppNotificationView::id).toList())
        .isEqualTo(visibleNewestFirst.subList(0, 20));
    assertThat(second.items().stream().map(InAppNotificationView::id).toList())
        .isEqualTo(visibleNewestFirst.subList(20, 23));
    assertThat(first.totalItems()).isEqualTo(23);
    assertThat(first.items())
        .allSatisfy(v -> {
          assertThat(v.type()).isEqualTo("ONBOARDING_NUDGE");
          assertThat(v.category()).isEqualTo("PROFILE");
          assertThat(v.title()).isEqualTo("[EN] subject:onboarding-next-level");
          assertThat(v.createdAt()).isNotNull();
        });
    assertThat(first.items().get(0).body()).isEqualTo("[EN] body onboarding-next-level 25");
    assertThat(first.items().get(0).readAt()).isNull();
    assertThat(second.items().get(2).readAt()).as("oldest item was marked read").isNotNull();
    assertThat(assertSuccess(h.bus.ask(new CountUnread(actor)))).isEqualTo(18L);

    Page<InAppNotificationView> unread = list(actor, true, 0, 20, Language.EN);
    assertThat(unread.totalItems()).isEqualTo(18);
    assertThat(unread.items()).hasSize(18).allMatch(v -> v.readAt() == null);

    assertThat(list(actor, null, 0, 20, Language.AR).items().get(0).title())
        .isEqualTo("[AR] subject:onboarding-next-level");
  }

  @Test
  @DisplayName(
      "T-BC15-A17 AC-BC15-13 the view's actionPath is the catalog path with {jobPostingId} and {applicationId} filled from the item's params; a type without a path has none")
  void actionPaths() {
    JobSeekerId s = h.seeker();
    NotificationHarness.Employer employer = h.employer(1);
    UserAccountId member = employer.members().get(0);
    JobPostingId job = h.employerJob(employer, "Welder");
    UUID application = UUID.randomUUID();
    AdminId admin = new AdminId(UUID.randomUUID());

    h.receiveOk(new MatchGenerated("m", s, job, 80));
    h.receiveOk(new JobApplied(application, s, job, employer.id()));
    h.receiveOk(new ShortlistGenerated(UUID.randomUUID(), job, employer.id(), 3));
    h.receiveOk(new JobSuspended(job, JobSuspensionReason.POLICY_VIOLATION, admin));
    h.receiveOk(new OnboardingLevelCompleted(s, 1));
    h.receiveOk(new JobSeekerDeactivated(s, "x", false));

    List<InAppNotificationView> seeker =
        list(h.actorOf(h.account(s)), null, 0, 50, Language.EN).items();
    List<InAppNotificationView> employerItems =
        list(h.actorOf(member), null, 0, 50, Language.EN).items();
    assertThat(pathOf(seeker, "NEW_MATCH")).isEqualTo("/jobs/" + job.value());
    assertThat(pathOf(seeker, "APPLICATION_CONFIRMATION"))
        .isEqualTo("/applications/" + application);
    assertThat(pathOf(seeker, "ONBOARDING_NUDGE")).isEqualTo("/profile");
    assertThat(pathOf(seeker, "SEEKER_DEACTIVATED")).isNull();
    assertThat(pathOf(employerItems, "NEW_APPLICATION"))
        .isEqualTo("/employer/applications/" + application);
    assertThat(pathOf(employerItems, "SHORTLIST_READY"))
        .isEqualTo("/employer/jobs/" + job.value() + "/shortlist");
    assertThat(pathOf(employerItems, "JOB_SUSPENDED")).isEqualTo("/employer/jobs/" + job.value());
  }

  private static String pathOf(List<InAppNotificationView> views, String type) {
    List<InAppNotificationView> hits = views.stream().filter(v -> v.type().equals(type)).toList();
    assertThat(hits)
        .as(
            "views of "
                + type
                + " in "
                + views.stream().map(InAppNotificationView::type).collect(Collectors.toList()))
        .hasSize(1);
    return hits.get(0).actionPath();
  }

  // ------------------------------------------------------------------ A18

  @Test
  @DisplayName(
      "T-BC15-A18 AC-BC15-13 U15 MarkNotificationRead sets readAt once (a second call is a success and keeps the first time), DeleteNotification is a soft delete that hides the item, MarkAllNotificationsRead returns the number of items it marked")
  void markReadDeleteAndMarkAll() {
    JobSeekerId s = h.seeker();
    UserAccountId user = h.account(s);
    Actor actor = h.actorOf(user);
    List<InAppNotification> items = nudges(s, 3);

    assertSuccess(h.bus.send(new MarkNotificationRead(actor, items.get(0).id())));
    var firstRead = h.inApps.findById(items.get(0).id()).orElseThrow().readAt();
    assertThat(firstRead).isEqualTo(h.clock.instant());
    h.clock.advance(Duration.ofMinutes(5));
    assertSuccess(h.bus.send(new MarkNotificationRead(actor, items.get(0).id())));
    assertThat(h.inApps.findById(items.get(0).id()).orElseThrow().readAt()).isEqualTo(firstRead);
    assertThat(assertSuccess(h.bus.ask(new CountUnread(actor)))).isEqualTo(2L);

    assertSuccess(h.bus.send(new DeleteNotification(actor, items.get(1).id())));
    assertThat(h.inApps.findById(items.get(1).id()).orElseThrow().deletedAt())
        .isEqualTo(h.clock.instant());
    assertThat(
            list(actor, null, 0, 20, Language.EN).items().stream().map(InAppNotificationView::id))
        .doesNotContain(items.get(1).id().value());
    assertThat(assertSuccess(h.bus.ask(new CountUnread(actor)))).isEqualTo(1L);

    assertThat(assertSuccess(h.bus.send(new MarkAllNotificationsRead(actor)))).isEqualTo(1);
    assertThat(h.inApps.findById(items.get(2).id()).orElseThrow().readAt())
        .isEqualTo(h.clock.instant());
    assertThat(assertSuccess(h.bus.ask(new CountUnread(actor)))).isZero();
    assertThat(assertSuccess(h.bus.send(new MarkAllNotificationsRead(actor)))).isZero();
  }

  @Test
  @DisplayName(
      "T-BC15-A18 INV-BC15-12 U15 another user can neither mark nor delete A's item: NOTIFICATION_NOT_FOUND (404, not 403) and the item is unchanged; an unknown id is NOT_FOUND too")
  void foreignItemsAreNotFound() {
    JobSeekerId a = h.seeker();
    JobSeekerId b = h.seeker();
    List<InAppNotification> items = nudges(a, 1);
    InAppNotificationId id = items.get(0).id();
    Actor intruder = h.actorOf(h.account(b));

    assertFailure(
        h.bus.send(new MarkNotificationRead(intruder, id)), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new DeleteNotification(intruder, id)), Codes.NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new MarkNotificationRead(intruder, new InAppNotificationId(UUID.randomUUID()))),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);

    InAppNotification stored = h.inApps.findById(id).orElseThrow();
    assertThat(stored.readAt()).isNull();
    assertThat(stored.deletedAt()).isNull();
    assertThat(assertSuccess(h.bus.send(new MarkAllNotificationsRead(intruder)))).isZero();
    assertThat(h.inApps.findById(id).orElseThrow().readAt()).isNull();
    assertThat(list(intruder, null, 0, 20, Language.EN).items()).isEmpty();
    assertThat(h.inApp(h.account(a), NotificationType.ONBOARDING_NUDGE)).hasSize(1);
  }
}
