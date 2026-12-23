package org.jobsite.applicationtracking.application.query;

import java.net.URI;
import java.util.List;
import org.jobsite.applicationtracking.contracts.api.ApplicationSummaryView;
import org.jobsite.applicationtracking.domain.model.Application;

/** Aggregate to view mapping shared by the queries and OpenApplication. */
public final class ApplicationViews {

  private ApplicationViews() {}

  public static SeekerApplicationView seekerView(Application a) {
    return new SeekerApplicationView(
        a.id().value(),
        a.jobPostingId().value(),
        a.jobSummary().title(),
        a.jobSummary().titleLanguage().name(),
        a.jobSummary().employerName(),
        a.submittedAt(),
        a.status().name(),
        a.lastStatusChangeAt());
  }

  public static EmployerApplicationView employerView(Application a) {
    return new EmployerApplicationView(
        a.id().value(),
        a.jobPostingId().value(),
        a.jobSummary().title(),
        a.jobSeekerId() == null ? null : a.jobSeekerId().value(),
        a.submittedAt(),
        a.status().name(),
        a.lastStatusChangeAt());
  }

  public static EmployerApplicationDetail employerDetail(
      Application a, String profileSnapshotJson, URI resumeUrl) {
    return new EmployerApplicationDetail(
        a.id().value(),
        a.jobPostingId().value(),
        a.jobSummary().title(),
        a.jobSeekerId() == null ? null : a.jobSeekerId().value(),
        a.status().name(),
        a.submittedAt(),
        profileSnapshotJson,
        resumeUrl,
        history(a));
  }

  public static List<StatusChangeView> history(Application a) {
    return a.statusHistory().stream().map(StatusChangeView::of).toList();
  }

  public static ApplicationSummaryView summary(Application a) {
    return new ApplicationSummaryView(
        a.id().value(),
        a.jobSeekerId(),
        a.jobPostingId(),
        a.employerId(),
        a.status().name(),
        a.submittedAt(),
        a.lastStatusChangeAt());
  }
}
