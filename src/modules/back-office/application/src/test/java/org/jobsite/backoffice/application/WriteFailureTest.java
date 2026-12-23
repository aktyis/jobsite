package org.jobsite.backoffice.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.jobsite.backoffice.application.command.ModerateJobPosting;
import org.jobsite.backoffice.application.command.UpdateSystemSetting;
import org.jobsite.backoffice.application.query.ListPurgeRuns;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.model.ModerationDecision;
import org.jobsite.backoffice.domain.model.SettingConstraints;
import org.jobsite.backoffice.domain.model.SettingKey;
import org.jobsite.backoffice.domain.model.SettingValueType;
import org.jobsite.backoffice.domain.model.SystemSetting;
import org.jobsite.backoffice.domain.port.ActivityReportPort;
import org.jobsite.backoffice.domain.port.JobPostingModerationPort;
import org.jobsite.backoffice.domain.repository.AdminAuditEntryRepository;
import org.jobsite.backoffice.domain.repository.ModerationCaseRepository;
import org.jobsite.backoffice.domain.repository.SystemSettingRepository;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.TestActors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WriteFailureTest {

  private static final SettingKey KEY =
      SettingKey.of("identity-access.session-timeout-minutes").value();

  private final RecordingEventPublisher events = new RecordingEventPublisher();
  private final AtomicInteger auditSaves = new AtomicInteger();

  private AdminAuditEntryRepository audit() {
    return Stubs.stub(
        AdminAuditEntryRepository.class,
        Map.of(
            "save",
            a -> {
              auditSaves.incrementAndGet();
              return null;
            }));
  }

  private HandlerSet handlers(
      SystemSettingRepository settings,
      ModerationCaseRepository cases,
      ActivityReportPort reports) {
    JobPostingModerationPort postings =
        Stubs.stub(JobPostingModerationPort.class, Map.of("reinstate", a -> Result.success()));
    return BackOfficeApplicationModule.handlers(
        Stubs.deps(
            audit(),
            settings != null ? settings : Stubs.stub(SystemSettingRepository.class, Map.of()),
            cases != null ? cases : Stubs.stub(ModerationCaseRepository.class, Map.of()),
            postings,
            reports != null ? reports : Stubs.stub(ActivityReportPort.class, Map.of()),
            events));
  }

  private static SystemSettingRepository settings(RuntimeException onSave) {
    SystemSetting setting =
        SystemSetting.define(
            KEY,
            SettingValueType.INTEGER,
            "70",
            new SettingConstraints(BigDecimal.ZERO, new BigDecimal("100"), null),
            new LocalizedText("ar", "en"),
            Stubs.NOW);
    return Stubs.stub(
        SystemSettingRepository.class,
        Map.of(
            "findByKey",
            a -> Optional.of(setting),
            "save",
            a -> {
              if (onSave != null) {
                throw onSave;
              }
              return null;
            }));
  }

  private Result<?> update(SystemSettingRepository settings) {
    return Stubs.command(handlers(settings, null, null), UpdateSystemSetting.class)
        .handle(new UpdateSystemSetting(KEY, "85", null, TestActors.admin(true)));
  }

  @Test
  @DisplayName(
      "a setting update that hits an optimistic-lock conflict is a 409 conflict, not an audit failure")
  void settingConflict() {
    Result<?> r = update(settings(new OptimisticLockingFailureException()));

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(BackOfficeErrors.CONCURRENT_MODIFICATION);
    assertThat(r.error().kind()).isEqualTo(ErrorKind.CONFLICT);
    assertThat(events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "a setting update whose write fails otherwise is BACK_OFFICE_AUDIT_FAILED, unavailable")
  void settingAuditFailure() {
    Result<?> r = update(settings(new IllegalStateException("db down")));

    assertThat(r.error().code()).isEqualTo(BackOfficeErrors.AUDIT_FAILED);
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
  }

  @Test
  @DisplayName("a setting update that is stored succeeds with one audited step")
  void settingSuccess() {
    Result<?> r = update(settings(null));

    assertThat(r.isFailure()).isFalse();
    assertThat(auditSaves.get()).isOne();
  }

  private Result<?> moderate(RuntimeException onSave) {
    ModerationCaseRepository cases =
        Stubs.stub(
            ModerationCaseRepository.class,
            Map.of(
                "save",
                a -> {
                  if (onSave != null) {
                    throw onSave;
                  }
                  return null;
                }));
    return Stubs.command(handlers(null, cases, null), ModerateJobPosting.class)
        .handle(
            new ModerateJobPosting(
                new JobPostingId(UUID.randomUUID()),
                ModerationDecision.REINSTATE,
                null,
                "appeal accepted",
                TestActors.admin(true)));
  }

  @Test
  @DisplayName(
      "a moderation case save that fails is BACK_OFFICE_AUDIT_FAILED (guarded like the other writes)")
  void moderationSaveFailure() {
    Result<?> r = moderate(new IllegalStateException("db down"));

    assertThat(r.error().code()).isEqualTo(BackOfficeErrors.AUDIT_FAILED);
    assertThat(r.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
  }

  @Test
  @DisplayName("a moderation case save that conflicts is a 409 conflict")
  void moderationSaveConflict() {
    Result<?> r = moderate(new OptimisticLockingFailureException());

    assertThat(r.error().code()).isEqualTo(BackOfficeErrors.CONCURRENT_MODIFICATION);
    assertThat(r.error().kind()).isEqualTo(ErrorKind.CONFLICT);
  }

  @Test
  @DisplayName("a moderation case that is stored succeeds")
  void moderationSuccess() {
    assertThat(moderate(null).isFailure()).isFalse();
  }

  private Result<?> purge(int limit, AtomicInteger seen) {
    ActivityReportPort reports =
        Stubs.stub(
            ActivityReportPort.class,
            Map.<String, Function<Object[], Object>>of(
                "recentPurgeRuns",
                a -> {
                  seen.set((Integer) a[0]);
                  return Result.success(List.of());
                }));
    return Stubs.query(handlers(null, null, reports), ListPurgeRuns.class)
        .handle(new ListPurgeRuns(limit, TestActors.admin(true)));
  }

  @Test
  @DisplayName(
      "purge-runs limit is 1 to 100; outside it BACK_OFFICE_INVALID_PAGE and BC-10 is not called")
  void purgeLimitBounds() {
    AtomicInteger seen = new AtomicInteger();

    assertThat(purge(0, seen).error().code()).isEqualTo(BackOfficeErrors.INVALID_PAGE);
    assertThat(purge(101, seen).error().code()).isEqualTo(BackOfficeErrors.INVALID_PAGE);
    assertThat(purge(-5, seen).error().code()).isEqualTo(BackOfficeErrors.INVALID_PAGE);
    assertThat(seen.get()).isZero();
    assertThat(purge(1, seen).isFailure()).isFalse();
    assertThat(seen.get()).isEqualTo(1);
    assertThat(purge(100, seen).isFailure()).isFalse();
    assertThat(seen.get()).isEqualTo(100);
  }
}
