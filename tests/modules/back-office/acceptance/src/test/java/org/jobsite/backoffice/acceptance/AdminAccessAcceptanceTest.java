package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.acceptance.support.FakeMatchingPolicyPort;
import org.jobsite.backoffice.application.command.AdjustMatchingPolicy;
import org.jobsite.backoffice.application.command.ApproveEmployerVerification;
import org.jobsite.backoffice.application.command.ApprovePartner;
import org.jobsite.backoffice.application.command.BanEmployer;
import org.jobsite.backoffice.application.command.DeactivateEmployer;
import org.jobsite.backoffice.application.command.DeactivateJobSeeker;
import org.jobsite.backoffice.application.command.GenerateAdminReport;
import org.jobsite.backoffice.application.command.GetVerificationDocumentUrl;
import org.jobsite.backoffice.application.command.MarkEmployerContacted;
import org.jobsite.backoffice.application.command.ModerateJobPosting;
import org.jobsite.backoffice.application.command.PublishTaxonomyRelease;
import org.jobsite.backoffice.application.command.ReactivateJobSeeker;
import org.jobsite.backoffice.application.command.ReinstateEmployer;
import org.jobsite.backoffice.application.command.ReinstatePartner;
import org.jobsite.backoffice.application.command.RejectEmployerVerification;
import org.jobsite.backoffice.application.command.ReturnToManualReview;
import org.jobsite.backoffice.application.command.RevokeEmployerVerification;
import org.jobsite.backoffice.application.command.RollbackMatchingPolicy;
import org.jobsite.backoffice.application.command.SetPartnerRecommended;
import org.jobsite.backoffice.application.command.SuspendPartner;
import org.jobsite.backoffice.application.command.TriggerPasswordReset;
import org.jobsite.backoffice.application.command.UnlockAccount;
import org.jobsite.backoffice.application.command.UpdateSystemSetting;
import org.jobsite.backoffice.application.query.GetAccessHistory;
import org.jobsite.backoffice.application.query.GetMatchingPolicy;
import org.jobsite.backoffice.application.query.GetPostingModerationHistory;
import org.jobsite.backoffice.application.query.GetSystemSetting;
import org.jobsite.backoffice.application.query.GetVerificationCase;
import org.jobsite.backoffice.application.query.ListAdminFollowUps;
import org.jobsite.backoffice.application.query.ListOnboardedPartners;
import org.jobsite.backoffice.application.query.ListPostingsForModeration;
import org.jobsite.backoffice.application.query.ListPurgeRuns;
import org.jobsite.backoffice.application.query.ListSystemSettings;
import org.jobsite.backoffice.application.query.ListVerificationQueue;
import org.jobsite.backoffice.application.query.SearchAuditEntries;
import org.jobsite.backoffice.application.query.SearchEmployers;
import org.jobsite.backoffice.application.query.SearchJobSeekers;
import org.jobsite.backoffice.domain.model.AdminReportType;
import org.jobsite.backoffice.domain.model.AuditFilter;
import org.jobsite.backoffice.domain.model.ModerationDecision;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S8 cross-cutting: T-BC14-A23 (AC-BC14-23, AC-BC14-26, INV-BC14-08; NFR-22) over EVERY
 * routed command and query of the module (the sweep lists them all; a command added later without a
 * row here fails {@link #theSweepCoversEveryCommandAndQuery}). Allowed roles are the table of
 * package section 10. The wire-level twin is T-BC14-I06.
 */
class AdminAccessAcceptanceTest {

  private static final Set<Role> OFFICER_OR_ADMIN = Set.of(Role.VERIFICATION_OFFICER, Role.ADMIN);
  private static final Set<Role> POLICY_OR_ADMIN = Set.of(Role.MATCHING_POLICY_OWNER, Role.ADMIN);
  private static final Set<Role> ADMIN_ONLY = Set.of(Role.ADMIN);

  private record Case(String name, Set<Role> allowed, Function<Actor, Result<?>> invoke) {}

  private BackOfficeHarness h;
  private List<Case> cases;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    cases = cases(h);
  }

  private static List<Case> cases(BackOfficeHarness h) {
    var employer = h.newEmployer();
    var seeker = h.newSeeker();
    var job = h.newJob();
    var user = h.newUser();
    var partner = h.newPartner();
    var document = h.newDocument();
    var weights = FakeMatchingPolicyPort.weights("0.30", "0.20", "0.10", "0.10", "0.20", "0.10");
    Instant from = Instant.parse("2026-11-01T00:00:00Z");
    Instant to = Instant.parse("2026-12-01T00:00:00Z");
    var key = h.key("identity-access.session-timeout-minutes");
    List<Case> list = new ArrayList<>();
    // verification: VERIFICATION_OFFICER, ADMIN
    list.add(
        new Case(
            "ApproveEmployerVerification",
            OFFICER_OR_ADMIN,
            a -> h.bus.send(new ApproveEmployerVerification(employer, a))));
    list.add(
        new Case(
            "RejectEmployerVerification",
            OFFICER_OR_ADMIN,
            a -> h.bus.send(new RejectEmployerVerification(employer, "r", a))));
    list.add(
        new Case(
            "MarkEmployerContacted",
            OFFICER_OR_ADMIN,
            a -> h.bus.send(new MarkEmployerContacted(employer, "n", a))));
    list.add(
        new Case(
            "ReturnToManualReview",
            OFFICER_OR_ADMIN,
            a -> h.bus.send(new ReturnToManualReview(employer, a))));
    list.add(
        new Case(
            "RevokeEmployerVerification",
            OFFICER_OR_ADMIN,
            a -> h.bus.send(new RevokeEmployerVerification(employer, "r", a))));
    list.add(
        new Case(
            "GetVerificationDocumentUrl",
            OFFICER_OR_ADMIN,
            a -> h.bus.send(new GetVerificationDocumentUrl(employer, document, a))));
    list.add(
        new Case(
            "ListVerificationQueue",
            OFFICER_OR_ADMIN,
            a -> h.bus.ask(new ListVerificationQueue(null, 0, 20, a))));
    list.add(
        new Case(
            "GetVerificationCase",
            OFFICER_OR_ADMIN,
            a -> h.bus.ask(new GetVerificationCase(employer, a))));
    // accounts: ADMIN
    list.add(
        new Case(
            "DeactivateJobSeeker",
            ADMIN_ONLY,
            a -> h.bus.send(new DeactivateJobSeeker(seeker, "r", a))));
    list.add(
        new Case(
            "ReactivateJobSeeker",
            ADMIN_ONLY,
            a -> h.bus.send(new ReactivateJobSeeker(seeker, a))));
    list.add(
        new Case(
            "DeactivateEmployer",
            ADMIN_ONLY,
            a -> h.bus.send(new DeactivateEmployer(employer, "r", a))));
    list.add(
        new Case("BanEmployer", ADMIN_ONLY, a -> h.bus.send(new BanEmployer(employer, "r", a))));
    list.add(
        new Case(
            "ReinstateEmployer", ADMIN_ONLY, a -> h.bus.send(new ReinstateEmployer(employer, a))));
    list.add(
        new Case(
            "TriggerPasswordReset",
            ADMIN_ONLY,
            a -> h.bus.send(new TriggerPasswordReset(user, a))));
    list.add(new Case("UnlockAccount", ADMIN_ONLY, a -> h.bus.send(new UnlockAccount(user, a))));
    list.add(
        new Case(
            "GetAccessHistory", ADMIN_ONLY, a -> h.bus.ask(new GetAccessHistory(user, 10, a))));
    list.add(
        new Case(
            "SearchJobSeekers", ADMIN_ONLY, a -> h.bus.ask(new SearchJobSeekers(null, 0, 20, a))));
    list.add(
        new Case(
            "SearchEmployers", ADMIN_ONLY, a -> h.bus.ask(new SearchEmployers(null, 0, 20, a))));
    list.add(
        new Case(
            "ListAdminFollowUps",
            ADMIN_ONLY,
            a -> h.bus.ask(new ListAdminFollowUps(null, 0, 20, a))));
    // moderation: ADMIN
    list.add(
        new Case(
            "ModerateJobPosting",
            ADMIN_ONLY,
            a ->
                h.bus.send(
                    new ModerateJobPosting(
                        job,
                        ModerationDecision.SUSPEND,
                        ModerationReasonCode.MISLEADING_OR_FRAUDULENT,
                        "r",
                        a))));
    list.add(
        new Case(
            "ListPostingsForModeration",
            ADMIN_ONLY,
            a -> h.bus.ask(new ListPostingsForModeration(Set.of(), 0, 20, a))));
    list.add(
        new Case(
            "GetPostingModerationHistory",
            ADMIN_ONLY,
            a -> h.bus.ask(new GetPostingModerationHistory(job, a))));
    // settings and audit: ADMIN
    list.add(
        new Case(
            "UpdateSystemSetting",
            ADMIN_ONLY,
            a -> h.bus.send(new UpdateSystemSetting(key, "1", "r", a))));
    list.add(new Case("ListSystemSettings", ADMIN_ONLY, a -> h.bus.ask(new ListSystemSettings(a))));
    list.add(
        new Case("GetSystemSetting", ADMIN_ONLY, a -> h.bus.ask(new GetSystemSetting(key, a))));
    list.add(
        new Case(
            "SearchAuditEntries",
            ADMIN_ONLY,
            a ->
                h.bus.ask(
                    new SearchAuditEntries(
                        new AuditFilter(null, null, null, null, null, null), 0, 20, a))));
    // policy: MATCHING_POLICY_OWNER, ADMIN
    list.add(
        new Case(
            "AdjustMatchingPolicy",
            POLICY_OR_ADMIN,
            a -> h.bus.send(new AdjustMatchingPolicy(60, weights, "r", a))));
    list.add(
        new Case(
            "RollbackMatchingPolicy",
            POLICY_OR_ADMIN,
            a -> h.bus.send(new RollbackMatchingPolicy(5, "r", a))));
    list.add(
        new Case("GetMatchingPolicy", POLICY_OR_ADMIN, a -> h.bus.ask(new GetMatchingPolicy(a))));
    // taxonomy, partners, reports, compliance: ADMIN
    list.add(
        new Case(
            "PublishTaxonomyRelease", ADMIN_ONLY, a -> h.bus.send(new PublishTaxonomyRelease(a))));
    list.add(
        new Case("ApprovePartner", ADMIN_ONLY, a -> h.bus.send(new ApprovePartner(partner, a))));
    list.add(
        new Case(
            "SetPartnerRecommended",
            ADMIN_ONLY,
            a -> h.bus.send(new SetPartnerRecommended(partner, true, a))));
    list.add(
        new Case(
            "SuspendPartner", ADMIN_ONLY, a -> h.bus.send(new SuspendPartner(partner, "r", a))));
    list.add(
        new Case(
            "ReinstatePartner", ADMIN_ONLY, a -> h.bus.send(new ReinstatePartner(partner, a))));
    list.add(
        new Case(
            "ListOnboardedPartners",
            ADMIN_ONLY,
            a -> h.bus.ask(new ListOnboardedPartners(0, 20, a))));
    list.add(
        new Case(
            "GenerateAdminReport",
            ADMIN_ONLY,
            a -> h.bus.send(new GenerateAdminReport(AdminReportType.REGISTRATIONS, from, to, a))));
    list.add(new Case("ListPurgeRuns", ADMIN_ONLY, a -> h.bus.ask(new ListPurgeRuns(10, a))));
    return list;
  }

  private Actor staffWith(boolean mfa, Role role) {
    return TestActors.user(new UserAccountId(h.newUser().value()), mfa, role);
  }

  private static String code(Result<?> r) {
    return r instanceof Result.Failure<?> f ? f.error().code() : null;
  }

  private void assertNothingHappened(String what) {
    assertThat(h.calls.size()).as("%s: no owner and no lock call", what).isZero();
    assertThat(h.audit.size()).as("%s: no audit entry", what).isZero();
    assertThat(h.cases.size()).as("%s: no moderation case", what).isZero();
    assertThat(h.followUps.all()).as("%s: no follow-up", what).isEmpty();
    assertThat(h.events.events()).as("%s: no event", what).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A23 AC-BC14-26 every routed command and query with an actor whose MFA is not verified, whatever the role (ADMIN, the role the action allows), is COMMON_MFA_REQUIRED; no owner is called, nothing is audited")
  void everyActionNeedsMfa() {
    for (Case c : cases) {
      for (Role role : c.allowed()) {
        Result<?> result = c.invoke().apply(staffWith(false, role));

        assertThat(code(result))
            .as("%s with %s without MFA", c.name(), role)
            .isEqualTo(Codes.MFA_REQUIRED);
      }
    }
    assertNothingHappened("without MFA");
  }

  @Test
  @DisplayName(
      "T-BC14-A23 AC-BC14-26 INV-BC14-08 the check order is MFA first: an actor without MFA whose role is also not allowed gets COMMON_MFA_REQUIRED, not COMMON_FORBIDDEN")
  void mfaIsCheckedBeforeTheRole() {
    for (Case c : cases) {
      Result<?> result = c.invoke().apply(staffWith(false, Role.CONTENT_EDITOR));

      assertThat(code(result)).as(c.name()).isEqualTo(Codes.MFA_REQUIRED);
    }
    assertNothingHappened("MFA before role");
  }

  @Test
  @DisplayName(
      "T-BC14-A23 AC-BC14-23 AC-BC14-26 INV-BC14-08 every routed command and query with MFA but a role the action does not allow (CONTENT_EDITOR, and for each action every administrative role outside its list) is COMMON_FORBIDDEN; no owner is called, nothing is audited")
  void everyActionChecksTheRole() {
    Set<Role> staff =
        Set.of(
            Role.ADMIN, Role.VERIFICATION_OFFICER, Role.CONTENT_EDITOR, Role.MATCHING_POLICY_OWNER);
    for (Case c : cases) {
      for (Role role : staff) {
        if (c.allowed().contains(role)) {
          continue;
        }
        Result<?> result = c.invoke().apply(staffWith(true, role));

        assertThat(code(result)).as("%s with %s", c.name(), role).isEqualTo(Codes.FORBIDDEN);
      }
    }
    assertNothingHappened("wrong role");
  }

  @Test
  @DisplayName(
      "T-BC14-A23 AC-BC14-26 a signed-in user without any administrative role (a job seeker, an employer owner) is COMMON_FORBIDDEN for every action")
  void nonStaffAreForbidden() {
    for (Case c : cases) {
      assertThat(
              code(
                  c.invoke()
                      .apply(
                          TestActors.user(
                              new UserAccountId(h.newUser().value()), true, Role.JOB_SEEKER))))
          .as("%s as a job seeker", c.name())
          .isEqualTo(Codes.FORBIDDEN);
      assertThat(
              code(
                  c.invoke()
                      .apply(
                          TestActors.user(
                              new UserAccountId(h.newUser().value()), true, Role.EMPLOYER_OWNER))))
          .as("%s as an employer owner", c.name())
          .isEqualTo(Codes.FORBIDDEN);
    }
    assertNothingHappened("non staff");
  }

  @Test
  @DisplayName(
      "T-BC14-A23 INV-BC14-08 every allowed role with MFA is not turned away by the access policy: the outcome is a Success or a failure of another code than COMMON_MFA_REQUIRED / COMMON_FORBIDDEN")
  void allowedRolesPass() {
    for (Case c : cases) {
      for (Role role : c.allowed()) {
        Result<?> result = c.invoke().apply(staffWith(true, role));

        assertThat(code(result))
            .as("%s with %s and MFA", c.name(), role)
            .isNotIn(Codes.MFA_REQUIRED, Codes.FORBIDDEN);
      }
    }
  }

  /**
   * Names of the records of {@code application.command} and {@code application.query} that carry an
   * {@link Actor}.
   */
  private static Set<String> actorCarryingMessages() throws Exception {
    Set<String> names = new java.util.TreeSet<>();
    for (String sub : new String[] {"command", "query"}) {
      String pkg = "org.jobsite.backoffice.application." + sub;
      var urls = Thread.currentThread().getContextClassLoader().getResources(pkg.replace('.', '/'));
      while (urls.hasMoreElements()) {
        java.net.URL url = urls.nextElement();
        List<String> classNames = new ArrayList<>();
        if (url.getProtocol().equals("file")) {
          for (java.io.File f :
              java.util.Objects.requireNonNull(new java.io.File(url.toURI()).listFiles())) {
            if (f.getName().endsWith(".class")) {
              classNames.add(f.getName().substring(0, f.getName().length() - 6));
            }
          }
        } else {
          java.net.JarURLConnection connection = (java.net.JarURLConnection) url.openConnection();
          try (java.util.jar.JarFile jar = connection.getJarFile()) {
            jar.stream()
                .map(java.util.zip.ZipEntry::getName)
                .filter(n ->
                    n.startsWith(pkg.replace('.', '/') + "/")
                        && n.endsWith(".class")
                        && n.indexOf('/', pkg.length() + 1) < 0)
                .forEach(n -> classNames.add(n.substring(pkg.length() + 1, n.length() - 6)));
          }
        }
        for (String simple : classNames) {
          Class<?> type = Class.forName(pkg + "." + simple);
          if (type.isRecord()
              && java.util.Arrays.stream(type.getRecordComponents())
                  .anyMatch(c -> c.getType() == Actor.class)) {
            names.add(type.getSimpleName());
          }
        }
      }
    }
    return names;
  }

  @Test
  @DisplayName(
      "T-BC14-A23 the sweep lists every command and query record of the seam that carries an Actor (found by reflection over application.command and application.query, so a record added later without a row here fails); FindSystemSetting and FindSettingsByPrefix carry no actor and are the SystemSettingReader facade")
  void theSweepCoversEveryCommandAndQuery() throws Exception {
    Set<String> swept = new java.util.TreeSet<>();
    cases.forEach(c -> swept.add(c.name()));

    assertThat(swept).isEqualTo(actorCarryingMessages());
  }
}
