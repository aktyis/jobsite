package org.jobsite.jobposting.application.query;

import java.util.Comparator;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.jobposting.contracts.api.JobPostingAdminSummary;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.LanguageRequirementView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;
import org.jobsite.jobposting.domain.model.EmployerSource;
import org.jobsite.jobposting.domain.model.JobPosting;
import org.jobsite.jobposting.domain.model.JobPostingContent;
import org.jobsite.jobposting.domain.model.PartnerSource;
import org.jobsite.jobposting.domain.model.StatusHistoryEntry;

/** Maps the aggregate to the read models. */
final class Views {

  private Views() {}

  static JobPostingView view(JobPosting p) {
    JobPostingContent c = p.content();
    EmployerId employer = p.source() instanceof EmployerSource s ? s.employerId() : null;
    PartnerSource partner = p.source() instanceof PartnerSource s ? s : null;
    return new JobPostingView(
        p.id(),
        p.status().name(),
        p.source().type().name(),
        employer,
        partner == null ? null : partner.partnerId(),
        partner == null ? null : partner.externalJobRef().value(),
        partner == null ? null : partner.attribution().sourceName(),
        partner == null ? null : partner.attribution().backlinkUrl(),
        c.title(),
        name(c.titleLanguage()),
        c.summary(),
        name(c.summaryLanguage()),
        c.occupation() == null ? null : c.occupation().value(),
        skills(c),
        c.contractType() == null ? null : c.contractType().name(),
        c.educationLevel() == null ? null : c.educationLevel().code(),
        c.experienceRange() == null ? null : c.experienceRange().minYears(),
        c.experienceRange() == null ? null : c.experienceRange().maxYears(),
        c.workFormat().arrangement().name(),
        c.workFormat().location() == null ? null : c.workFormat().location().governorateCode(),
        c.workFormat().location() == null ? null : c.workFormat().location().localityCode(),
        c.genderRequirement().type().name(),
        c.headcount(),
        languages(c),
        c.salaryRange() == null ? null : c.salaryRange().min(),
        c.salaryRange() == null ? null : c.salaryRange().max(),
        c.salaryRange() == null ? null : c.salaryRange().currency().getCurrencyCode(),
        c.deadline().date(),
        c.deadline().autoClose(),
        c.visibility().type().name(),
        c.visibility().audience(),
        c.externalLink(),
        p.publishedAt(),
        p.isSearchable());
  }

  static JobPostingDetailsView details(JobPosting p) {
    JobPostingView v = view(p);
    return new JobPostingDetailsView(
        v.jobPostingId(),
        v.status(),
        v.sourceType(),
        v.employerId(),
        v.partnerId(),
        v.externalJobRef(),
        v.sourceName(),
        v.backlinkUrl(),
        v.title(),
        v.titleLanguage(),
        v.summary(),
        v.summaryLanguage(),
        v.occupationCode(),
        v.requiredSkills(),
        v.contractType(),
        v.educationLevel(),
        v.experienceMin(),
        v.experienceMax(),
        v.workArrangement(),
        v.governorate(),
        v.locality(),
        v.genderRequirement(),
        p.content().genderRequirement().legalJustification(),
        v.headcount(),
        v.languageRequirements(),
        v.salaryMin(),
        v.salaryMax(),
        v.salaryCurrency(),
        v.deadline(),
        v.autoClose(),
        v.visibility(),
        v.visibilityAudience(),
        v.externalLink(),
        v.publishedAt(),
        p.version(),
        flags(p));
  }

  static List<FlaggedCodeView> flags(JobPosting p) {
    return p.flaggedCodes().stream()
        .map(f -> new FlaggedCodeView(f.type().name(), f.code(), f.retiredIn().value()))
        .sorted(
            Comparator.comparing(FlaggedCodeView::codeType).thenComparing(FlaggedCodeView::code))
        .toList();
  }

  static JobPostingSummaryView summary(JobPosting p) {
    return new JobPostingSummaryView(
        p.id().value(),
        p.title(),
        p.status().name(),
        p.source().type().name(),
        p.deadline().date(),
        p.publishedAt(),
        !p.flaggedCodes().isEmpty());
  }

  static JobPostingAdminSummary adminSummary(JobPosting p) {
    PartnerSource partner = p.source() instanceof PartnerSource s ? s : null;
    return new JobPostingAdminSummary(
        p.id(),
        p.title(),
        p.status().name(),
        p.source().type().name(),
        p.source() instanceof EmployerSource s ? s.employerId() : null,
        partner == null ? null : partner.partnerId(),
        partner == null ? null : partner.attribution().sourceName(),
        p.deadline().date(),
        p.publishedAt(),
        !p.flaggedCodes().isEmpty());
  }

  /** Shown to the owner instead of the administrator's free text on a removal (P3-BC07-C28). */
  static final String REMOVED_BY_ADMIN = "REMOVED_BY_ADMIN";

  static StatusHistoryEntryView historyEntry(StatusHistoryEntry e, boolean withNote) {
    boolean hideFreeText =
        !withNote
            && e.actor() == org.jobsite.jobposting.domain.model.StatusActorType.ADMIN
            && e.to() == org.jobsite.jobposting.domain.model.JobPostingStatus.ARCHIVED;
    return new StatusHistoryEntryView(
        e.sequence(),
        e.from() == null ? null : e.from().name(),
        e.to().name(),
        e.at(),
        e.actor().name(),
        e.actorId(),
        hideFreeText ? REMOVED_BY_ADMIN : e.reason(),
        withNote ? e.moderatorNote() : null);
  }

  static JobPostingStatusChangeView change(StatusHistoryEntry e) {
    return new JobPostingStatusChangeView(
        e.sequence(),
        e.from() == null ? null : e.from().name(),
        e.to().name(),
        e.at(),
        e.actor().name(),
        e.actorId(),
        e.reason());
  }

  private static List<RequiredSkillView> skills(JobPostingContent c) {
    return c.requiredSkills().stream()
        .map(s -> new RequiredSkillView(s.code().value(), s.importance().name()))
        .sorted(Comparator.comparing(RequiredSkillView::skillCode))
        .toList();
  }

  private static List<LanguageRequirementView> languages(JobPostingContent c) {
    return c.languageRequirements().stream()
        .map(l -> new LanguageRequirementView(l.language().name(), l.levelCode()))
        .sorted(Comparator.comparing(LanguageRequirementView::language))
        .toList();
  }

  private static String name(Enum<?> e) {
    return e == null ? null : e.name();
  }
}
