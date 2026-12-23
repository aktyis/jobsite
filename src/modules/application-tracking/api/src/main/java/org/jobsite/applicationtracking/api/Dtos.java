package org.jobsite.applicationtracking.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.jobsite.applicationtracking.api.dto.EmployerApplicationDetailResponse;
import org.jobsite.applicationtracking.api.dto.EmployerApplicationResponse;
import org.jobsite.applicationtracking.api.dto.PageResponse;
import org.jobsite.applicationtracking.api.dto.SeekerApplicationDetailResponse;
import org.jobsite.applicationtracking.api.dto.SeekerApplicationResponse;
import org.jobsite.applicationtracking.api.dto.StatusChangeResponse;
import org.jobsite.applicationtracking.application.query.EmployerApplicationDetail;
import org.jobsite.applicationtracking.application.query.EmployerApplicationView;
import org.jobsite.applicationtracking.application.query.SeekerApplicationDetail;
import org.jobsite.applicationtracking.application.query.SeekerApplicationView;
import org.jobsite.applicationtracking.application.query.StatusChangeView;
import org.jobsite.buildingblocks.contracts.Page;

/** View to response mapping of the BC-13 controllers. */
final class Dtos {

  private Dtos() {}

  static StatusChangeResponse change(StatusChangeView v) {
    return new StatusChangeResponse(v.from(), v.to(), v.actorType(), v.at(), v.closureReason());
  }

  static SeekerApplicationResponse seeker(SeekerApplicationView v) {
    return new SeekerApplicationResponse(
        v.applicationId(),
        v.jobPostingId(),
        v.jobTitle(),
        v.jobTitleLanguage(),
        v.employerName(),
        v.submittedAt(),
        v.status(),
        v.lastStatusChangeAt());
  }

  static PageResponse<SeekerApplicationResponse> seekerPage(Page<SeekerApplicationView> page) {
    return new PageResponse<>(
        page.items().stream().map(Dtos::seeker).toList(),
        page.page(),
        page.size(),
        page.totalItems());
  }

  static SeekerApplicationDetailResponse seekerDetail(SeekerApplicationDetail d) {
    SeekerApplicationView v = d.view();
    return new SeekerApplicationDetailResponse(
        v.applicationId(),
        v.jobPostingId(),
        v.jobTitle(),
        v.jobTitleLanguage(),
        v.employerName(),
        v.submittedAt(),
        v.status(),
        v.lastStatusChangeAt(),
        d.history().stream().map(Dtos::change).toList());
  }

  static EmployerApplicationResponse employer(EmployerApplicationView v) {
    return new EmployerApplicationResponse(
        v.applicationId(),
        v.jobPostingId(),
        v.jobTitle(),
        v.jobSeekerId(),
        v.submittedAt(),
        v.status(),
        v.lastStatusChangeAt());
  }

  static PageResponse<EmployerApplicationResponse> employerPage(
      Page<EmployerApplicationView> page) {
    return new PageResponse<>(
        page.items().stream().map(Dtos::employer).toList(),
        page.page(),
        page.size(),
        page.totalItems());
  }

  static EmployerApplicationDetailResponse employerDetail(
      EmployerApplicationDetail d, ObjectMapper mapper) {
    List<StatusChangeResponse> history = d.history().stream().map(Dtos::change).toList();
    return new EmployerApplicationDetailResponse(
        d.applicationId(),
        d.jobPostingId(),
        d.jobTitle(),
        d.jobSeekerId(),
        d.status(),
        d.submittedAt(),
        json(d.profileSnapshotJson(), mapper),
        d.resumeUrl() == null ? null : d.resumeUrl().toString(),
        history);
  }

  private static JsonNode json(String text, ObjectMapper mapper) {
    if (text == null) {
      return null;
    }
    try {
      return mapper.readTree(text);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("stored profile snapshot is not valid JSON", e);
    }
  }
}
