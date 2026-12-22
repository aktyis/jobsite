package org.jobsite.matching.api;

import java.util.List;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.matching.api.dto.CandidateCardResponse;
import org.jobsite.matching.api.dto.CandidatePageResponse;
import org.jobsite.matching.api.dto.InsightItemResponse;
import org.jobsite.matching.api.dto.JobMatchSummaryResponse;
import org.jobsite.matching.api.dto.QualificationRequirementResponse;
import org.jobsite.matching.api.dto.RecommendedJobPageResponse;
import org.jobsite.matching.api.dto.RecommendedJobResponse;
import org.jobsite.matching.api.dto.ShortlistEntryResponse;
import org.jobsite.matching.api.dto.ShortlistResponse;
import org.jobsite.matching.application.query.CandidateCardView;
import org.jobsite.matching.application.query.JobMatchSummary;
import org.jobsite.matching.application.query.QualificationRequirementView;
import org.jobsite.matching.application.query.RecommendedJobItem;
import org.jobsite.matching.application.query.ShortlistView;
import org.jobsite.matching.domain.model.InsightItem;

/** View to response mapping of the BC-11 controllers. */
final class Dtos {

  private Dtos() {}

  static InsightItemResponse insight(InsightItem item) {
    return new InsightItemResponse(
        item.criterion().name(),
        item.skillCode() == null ? null : item.skillCode().value(),
        item.trainingProgram() == null ? null : item.trainingProgram().value());
  }

  static List<InsightItemResponse> insights(List<InsightItem> items) {
    return items == null ? List.of() : items.stream().map(Dtos::insight).toList();
  }

  static CandidateCardResponse card(CandidateCardView v) {
    return new CandidateCardResponse(
        v.jobSeekerId().value(),
        v.matchPercentage(),
        v.fit() == null ? null : v.fit().name(),
        insights(v.strengths()),
        insights(v.gaps()),
        v.skillCodes(),
        v.educationLevelCode(),
        v.totalExperienceYears(),
        v.locations(),
        v.salaryExpectation(),
        v.availability());
  }

  static CandidatePageResponse cards(Page<CandidateCardView> page) {
    return new CandidatePageResponse(
        page.items().stream().map(Dtos::card).toList(),
        page.page(),
        page.size(),
        page.totalItems());
  }

  static RecommendedJobResponse recommended(RecommendedJobItem v) {
    return new RecommendedJobResponse(
        v.id().value(),
        v.matchPercentage(),
        v.fit().name(),
        v.reason().type().name(),
        v.reason().topCriteria().stream().map(Enum::name).toList(),
        insights(v.strengths()),
        insights(v.gaps()));
  }

  static RecommendedJobPageResponse recommended(Page<RecommendedJobItem> page) {
    return new RecommendedJobPageResponse(
        page.items().stream().map(Dtos::recommended).toList(),
        page.page(),
        page.size(),
        page.totalItems());
  }

  static ShortlistResponse shortlist(ShortlistView v) {
    return new ShortlistResponse(
        v.jobPostingId().value(),
        v.generatedAt(),
        v.policyVersion(),
        v.activeView(),
        v.entries().stream()
            .map(e ->
                new ShortlistEntryResponse(
                    e.jobSeekerId().value(),
                    e.origin().name(),
                    e.rankAtGeneration(),
                    e.addedAt(),
                    e.card() == null ? null : card(e.card())))
            .toList());
  }

  static QualificationRequirementResponse qualification(QualificationRequirementView v) {
    return new QualificationRequirementResponse(
        v.minEducationLevel(),
        v.minYearsExperience(),
        v.mandatorySkillCodes().stream().sorted().toList(),
        v.updatedAt());
  }

  static JobMatchSummaryResponse summary(JobMatchSummary v) {
    return new JobMatchSummaryResponse(
        v.id().value(), v.matchedCandidates(), v.shortlisted(), v.recommendable(), v.activeView());
  }
}
