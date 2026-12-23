package org.jobsite.backoffice.api;

import java.util.List;
import org.jobsite.backoffice.api.dto.*;
import org.jobsite.backoffice.application.query.AdminFollowUpView;
import org.jobsite.backoffice.application.query.AuditEntryView;
import org.jobsite.backoffice.application.query.MatchingPolicyOverview;
import org.jobsite.backoffice.application.query.ModerationCaseView;
import org.jobsite.backoffice.application.query.PostingModerationView;
import org.jobsite.backoffice.application.query.SettingDetailView;
import org.jobsite.backoffice.application.query.SettingView;
import org.jobsite.backoffice.application.query.VerificationQueueItem;
import org.jobsite.backoffice.domain.model.AccessHistoryItem;
import org.jobsite.backoffice.domain.model.AccountSummary;
import org.jobsite.backoffice.domain.model.AdminActionResult;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.MatchingPolicySummary;
import org.jobsite.backoffice.domain.model.OnboardedPartnerEntry;
import org.jobsite.backoffice.domain.model.PostingStatusChange;
import org.jobsite.backoffice.domain.model.PostingSummary;
import org.jobsite.backoffice.domain.model.PurgeRunRow;
import org.jobsite.backoffice.domain.model.ReportTable;
import org.jobsite.backoffice.domain.model.VerificationCase;
import org.jobsite.buildingblocks.contracts.Page;

/** Mapping of application results to the response records of {@code api.dto}. */
final class Dtos {

  private Dtos() {}

  static AdminStepResponse step(AdminActionResult<?> s) {
    return new AdminStepResponse(
        s.action().name(),
        s.targetId(),
        s.auditEntryId().value(),
        s.outcome().name(),
        s.ownerErrorCode());
  }

  static List<AdminStepResponse> steps(CompositeAdminActionResult c) {
    return c.steps().stream().map(Dtos::step).toList();
  }

  static AdminActionResponse action(CompositeAdminActionResult c) {
    AdminActionResult<?> first = c.steps().isEmpty() ? null : c.steps().get(0);
    return new AdminActionResponse(
        first == null ? null : first.auditEntryId().value(),
        first == null ? "ACCEPTED" : first.outcome().name(),
        steps(c));
  }

  static <S, T> PageResponse<T> page(Page<S> page, java.util.function.Function<S, T> map) {
    return new PageResponse<>(
        page.items().stream().map(map).toList(), page.page(), page.size(), page.totalItems());
  }

  static AuditEntryResponse audit(AuditEntryView v) {
    return new AuditEntryResponse(
        v.id(),
        v.adminId().value(),
        v.action(),
        v.targetType(),
        v.targetId(),
        v.reason(),
        v.before(),
        v.after(),
        v.outcome(),
        v.ownerErrorCode(),
        v.source(),
        v.correlationId(),
        v.at());
  }

  static VerificationQueueItemResponse queueItem(VerificationQueueItem i) {
    return new VerificationQueueItemResponse(
        i.employerId().value(),
        i.reason(),
        i.state().name(),
        i.enqueuedAt(),
        i.lastOfficerId() == null ? null : i.lastOfficerId().value(),
        i.lastActionAt());
  }

  static VerificationCaseResponse verificationCase(VerificationCase c) {
    return new VerificationCaseResponse(
        c.employerId().value(),
        c.status(),
        c.companyName(),
        c.companyId(),
        c.registrationNumber(),
        c.vatNumber(),
        c.email(),
        c.mobile(),
        c.documents().stream()
            .map(d ->
                new VerificationDocumentResponse(
                    d.documentId().value(), d.type(), d.fileName(), d.uploadedAt()))
            .toList(),
        c.openedAt());
  }

  static AccountSummaryResponse account(AccountSummary a) {
    return new AccountSummaryResponse(
        a.id(),
        a.displayName(),
        a.status(),
        a.verificationStatus(),
        a.memberCount(),
        a.registeredAt());
  }

  static AccessHistoryItemResponse access(AccessHistoryItem a) {
    return new AccessHistoryItemResponse(a.id(), a.at(), a.eventType(), a.outcome(), a.detail());
  }

  static SettingResponse setting(SettingView s) {
    return new SettingResponse(
        s.settingKey(),
        s.valueType(),
        s.value(),
        s.min(),
        s.max(),
        s.allowedValues(),
        s.descriptionAr(),
        s.descriptionEn(),
        s.updatedAt());
  }

  static SettingDetailResponse settingDetail(SettingDetailView d) {
    return new SettingDetailResponse(
        setting(d.setting()),
        d.history().stream()
            .map(c ->
                new SettingChangeResponse(
                    c.oldValue(), c.newValue(), c.changedBy().value(), c.reason(), c.at()))
            .toList());
  }

  static AdminFollowUpResponse followUp(AdminFollowUpView v) {
    return new AdminFollowUpResponse(
        v.id(),
        v.correlationId(),
        v.action(),
        v.targetUserAccountId(),
        v.adminId(),
        v.status(),
        v.attempts(),
        v.nextAttemptAt(),
        v.lastErrorCode(),
        v.createdAt());
  }

  static PostingSummaryResponse posting(PostingSummary p) {
    return new PostingSummaryResponse(
        p.jobPostingId().value(),
        p.title(),
        p.status(),
        p.employerId() == null ? null : p.employerId().value(),
        p.publishedAt());
  }

  static PostingModerationResponse postingModeration(PostingModerationView v) {
    return new PostingModerationResponse(
        v.jobPostingId().value(),
        v.statusHistory().stream().map(Dtos::statusChange).toList(),
        v.cases().stream().map(Dtos::caseDetail).toList());
  }

  private static PostingStatusChangeResponse statusChange(PostingStatusChange c) {
    return new PostingStatusChangeResponse(
        c.sequence(), c.fromStatus(), c.toStatus(), c.at(), c.actorType(), c.actorId());
  }

  private static ModerationCaseDetailResponse caseDetail(ModerationCaseView c) {
    return new ModerationCaseDetailResponse(
        c.id().value(),
        c.decision().name(),
        c.reasonCode() == null ? null : c.reasonCode().name(),
        c.reason(),
        c.outcome() == null ? null : c.outcome().name(),
        c.ownerErrorCode(),
        c.decidedAt());
  }

  static MatchingPolicyResponse policy(MatchingPolicyOverview o) {
    return new MatchingPolicyResponse(
        version(o.active()), o.history().stream().map(Dtos::version).toList());
  }

  private static MatchingPolicyVersionResponse version(MatchingPolicySummary p) {
    java.util.Map<String, java.math.BigDecimal> weights = new java.util.LinkedHashMap<>();
    p.weights().entrySet().stream()
        .sorted(java.util.Map.Entry.comparingByKey())
        .forEach(e -> weights.put(e.getKey().name(), e.getValue()));
    return new MatchingPolicyVersionResponse(
        p.version(), p.status(), weights, p.threshold(), p.reason(), p.at());
  }

  static OnboardedPartnerResponse partner(OnboardedPartnerEntry e) {
    return new OnboardedPartnerResponse(
        e.partnerId().value(), e.organizationName(), e.onboardedAt());
  }

  static PurgeRunResponse purgeRun(PurgeRunRow r) {
    return new PurgeRunResponse(r.runId(), r.startedAt(), r.finishedAt(), r.status(), r.count());
  }

  static ReportTableResponse report(ReportTable t) {
    return new ReportTableResponse(t.columns(), t.rows());
  }
}
