package org.jobsite.backoffice.application.query;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.jobsite.backoffice.contracts.api.SystemSettingView;
import org.jobsite.backoffice.domain.model.AccessHistoryItem;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminFollowUp;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.model.ModerationCase;
import org.jobsite.backoffice.domain.model.OnboardedPartnerEntry;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.PostingSummary;
import org.jobsite.backoffice.domain.model.PurgeRunRow;
import org.jobsite.backoffice.domain.model.SettingChange;
import org.jobsite.backoffice.domain.model.SystemSetting;
import org.jobsite.backoffice.domain.model.VerificationCase;
import org.jobsite.backoffice.domain.model.VerificationQueueEntry;
import org.jobsite.backoffice.domain.policy.AdminAccessPolicy;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Slices S1 to S8: every read of BC-14. Access is checked first, paging before any port call. */
public final class AdminQueries {

  private AdminQueries() {}

  public static List<QueryHandler<?, ?>> handlers(QueryDependencies d) {
    return List.of(
        new AdminQueryHandler<>(
            GetAccessHistory.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () -> {
                      if (q.limit() < 1 || q.limit() > 100) {
                        return Result.failure(BackOfficeErrors.invalidPage());
                      }
                      Result<List<AccessHistoryItem>> history =
                          d.identity().recentAccessHistory(q.userAccountId(), q.limit());
                      return history.isSuccess() ? history : Upstream.failure(history);
                    })),
        new AdminQueryHandler<>(
            SearchAuditEntries.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () -> {
                      var f = q.filter();
                      if (f.from() != null && f.to() != null && f.from().isAfter(f.to())) {
                        return Result.failure(BackOfficeErrors.invalidDateRange());
                      }
                      return paged(
                          q.page(),
                          q.size(),
                          () ->
                              Result.success(
                                  d.auditEntries().search(q.filter(), q.page(), q.size())),
                          AdminQueries::view);
                    })),
        new AdminQueryHandler<>(
            ListSystemSettings.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () ->
                        Result.success(
                            d.settings().findAll().stream()
                                .map(AdminQueries::view)
                                .sorted(java.util.Comparator.comparing(SettingView::settingKey))
                                .toList()))),
        new AdminQueryHandler<>(
            GetSystemSetting.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () -> {
                      Optional<SystemSetting> found = d.settings().findByKey(q.key());
                      if (found.isEmpty()) {
                        return Result.failure(BackOfficeErrors.settingNotFound());
                      }
                      List<SettingChange> newestFirst = found.get().history().reversed();
                      return Result.success(new SettingDetailView(view(found.get()), newestFirst));
                    })),
        new AdminQueryHandler<>(
            FindSystemSetting.class,
            q ->
                org.jobsite.backoffice.domain.model.SettingKey.of(q.key()).isFailure()
                    ? Result.success(Optional.<SystemSettingView>empty())
                    : Result.success(
                        d.settings()
                            .findByKey(new org.jobsite.backoffice.domain.model.SettingKey(q.key()))
                            .map(AdminQueries::reader))),
        new AdminQueryHandler<>(
            FindSettingsByPrefix.class,
            q ->
                Result.success(
                    d.settings().findByPrefix(q.prefix()).stream()
                        .map(AdminQueries::reader)
                        .toList())),
        new AdminQueryHandler<>(
            ListVerificationQueue.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.VERIFICATION,
                    () ->
                        paged(
                            q.page(),
                            q.size(),
                            () ->
                                Result.success(
                                    d.verificationQueue().page(q.state(), q.page(), q.size())),
                            AdminQueries::view))),
        new AdminQueryHandler<>(
            GetVerificationCase.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.VERIFICATION,
                    () -> {
                      if (d.verificationQueue().find(q.employerId()).isEmpty()) {
                        return Result.failure(BackOfficeErrors.notInQueue());
                      }
                      Result<Optional<VerificationCase>> open =
                          d.verification().findOpenCase(q.employerId());
                      if (open.isFailure()) {
                        return Upstream.failure(open);
                      }
                      if (open.value().isEmpty()) {
                        return Result.failure(BackOfficeErrors.notInQueue());
                      }
                      return Result.success(open.value().get());
                    })),
        new AdminQueryHandler<>(
            SearchJobSeekers.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () ->
                        ported(
                            q.page(),
                            q.size(),
                            () ->
                                d.jobSeekers().searchJobSeekers(q.status(), q.page(), q.size())))),
        new AdminQueryHandler<>(
            SearchEmployers.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () ->
                        ported(
                            q.page(),
                            q.size(),
                            () -> d.employers().searchEmployers(q.status(), q.page(), q.size())))),
        new AdminQueryHandler<>(
            ListAdminFollowUps.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () ->
                        paged(
                            q.page(),
                            q.size(),
                            () ->
                                Result.success(d.followUps().page(q.status(), q.page(), q.size())),
                            AdminQueries::view))),
        new AdminQueryHandler<>(
            ListPostingsForModeration.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () ->
                        ported(
                            q.page(),
                            q.size(),
                            () -> d.jobPostings().listPostings(q.statuses(), q.page(), q.size())))),
        new AdminQueryHandler<>(
            GetPostingModerationHistory.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () -> {
                      Result<Optional<PostingSummary>> found =
                          d.jobPostings().findPosting(q.jobPostingId());
                      if (found.isFailure()) {
                        return Upstream.failure(found);
                      }
                      if (found.value().isEmpty()) {
                        return Result.failure(BackOfficeErrors.postingNotFound());
                      }
                      var history = d.jobPostings().statusHistory(q.jobPostingId());
                      if (history.isFailure()) {
                        return Upstream.failure(history);
                      }
                      return Result.success(
                          new PostingModerationView(
                              q.jobPostingId(),
                              history.value(),
                              d.moderationCases().findByJobPosting(q.jobPostingId()).stream()
                                  .map(AdminQueries::view)
                                  .toList()));
                    })),
        new AdminQueryHandler<>(
            GetMatchingPolicy.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.MATCHING_POLICY,
                    () -> {
                      var active = d.matchingPolicy().activePolicy();
                      if (active.isFailure()) {
                        return Upstream.failure(active);
                      }
                      var history = d.matchingPolicy().history();
                      if (history.isFailure()) {
                        return Upstream.failure(history);
                      }
                      return Result.success(
                          new MatchingPolicyOverview(active.value(), history.value()));
                    })),
        new AdminQueryHandler<>(
            ListOnboardedPartners.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () ->
                        paged(
                            q.page(),
                            q.size(),
                            () -> Result.success(d.partners().page(q.page(), q.size())),
                            Function.<OnboardedPartnerEntry>identity()))),
        new AdminQueryHandler<>(
            ListPurgeRuns.class,
            q ->
                guarded(
                    q.actor(),
                    AdminArea.ADMIN_ONLY,
                    () -> {
                      if (q.limit() < 1 || q.limit() > 100) {
                        return Result.failure(BackOfficeErrors.invalidPage());
                      }
                      Result<List<PurgeRunRow>> runs =
                          d.activityReports().recentPurgeRuns(q.limit());
                      return runs.isSuccess() ? runs : Upstream.failure(runs);
                    })));
  }

  private static <R> Result<R> guarded(
      Actor actor, AdminArea area, java.util.function.Supplier<Result<R>> body) {
    Result<Void> access = AdminAccessPolicy.check(actor, area);
    if (access.isFailure()) {
      return Result.failure(access.error());
    }
    return body.get();
  }

  private static Result<Void> pagingOk(int page, int size) {
    if (page < 0 || size < 1 || size > 100) {
      return Result.failure(BackOfficeErrors.invalidPage());
    }
    return Result.success();
  }

  /** Validates paging, reads a page of domain items and maps them into a kernel page. */
  private static <S, T> Result<Page<T>> paged(
      int page,
      int size,
      java.util.function.Supplier<Result<PagedItems<S>>> read,
      Function<S, T> map) {
    Result<Void> ok = pagingOk(page, size);
    if (ok.isFailure()) {
      return Result.failure(ok.error());
    }
    Result<PagedItems<S>> items = read.get();
    if (items.isFailure()) {
      return Upstream.failure(items);
    }
    return Result.success(
        new Page<>(
            items.value().items().stream().map(map).toList(),
            page,
            size,
            items.value().totalItems()));
  }

  private static <T> Result<Page<T>> ported(
      int page, int size, java.util.function.Supplier<Result<PagedItems<T>>> read) {
    return paged(page, size, read, Function.identity());
  }

  private static AuditEntryView view(AdminAuditEntry e) {
    return new AuditEntryView(
        e.id().value(),
        e.adminId(),
        e.action().name(),
        e.targetType().name(),
        e.targetId(),
        e.reason(),
        e.before(),
        e.after(),
        e.outcome().name(),
        e.ownerErrorCode(),
        e.source().name(),
        e.correlationId(),
        e.at());
  }

  private static SettingView view(SystemSetting s) {
    return new SettingView(
        s.key().value(),
        s.valueType().name(),
        s.value(),
        s.constraints().min(),
        s.constraints().max(),
        s.constraints().allowedValues() == null ? Set.of() : s.constraints().allowedValues(),
        s.description().ar(),
        s.description().en(),
        s.updatedAt());
  }

  private static SystemSettingView reader(SystemSetting s) {
    return new SystemSettingView(s.key().value(), s.valueType().name(), s.value(), s.updatedAt());
  }

  private static VerificationQueueItem view(VerificationQueueEntry e) {
    return new VerificationQueueItem(
        e.employerId(), e.reason(), e.state(), e.enqueuedAt(), e.lastOfficerId(), e.lastActionAt());
  }

  private static AdminFollowUpView view(AdminFollowUp f) {
    return new AdminFollowUpView(
        f.id(),
        f.correlationId(),
        f.action().name(),
        f.targetUserAccountId().value(),
        f.adminId().value(),
        f.status().name(),
        f.attempts(),
        f.nextAttemptAt(),
        f.lastError(),
        f.createdAt());
  }

  private static ModerationCaseView view(ModerationCase c) {
    return new ModerationCaseView(
        c.id(),
        c.decision(),
        c.reasonCode(),
        c.reason(),
        c.outcome(),
        c.ownerErrorCode(),
        c.decidedAt(),
        c.auditEntryId());
  }
}
