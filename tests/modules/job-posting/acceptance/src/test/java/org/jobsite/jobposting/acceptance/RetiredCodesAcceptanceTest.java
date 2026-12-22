package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker.DEVELOPER;
import static org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker.EXCEL;
import static org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker.JAVA;
import static org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker.SQL;
import static org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker.WELDER;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.Set;
import org.assertj.core.groups.Tuple;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.acceptance.support.Canonical;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.application.query.FlaggedCodeView;
import org.jobsite.jobposting.application.query.JobPostingDetailsView;
import org.jobsite.jobposting.application.query.JobPostingSummaryView;
import org.jobsite.jobposting.application.query.ListJobPostingsQuery;
import org.jobsite.jobposting.contracts.api.JobPostingAdminSummary;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S10 — #36 TaxonomyUpdated: retired SKILL/OCCUPATION codes are flagged, never removed. */
@Tag("BC-07")
class RetiredCodesAcceptanceTest {

  private final JobPostingHarness h = new JobPostingHarness();

  private List<FlaggedCodeView> flags(Emp e, JobPostingId id) {
    JobPostingDetailsView v = assertSuccess(h.getAs(e.actor(), id));
    return v.flaggedCodes();
  }

  private List<FlaggedCodeView> flagsAsAdmin(JobPostingId id) {
    return assertSuccess(h.getAs(JobPostingHarness.admin(), id)).flaggedCodes();
  }

  private EventEnvelope<TaxonomyUpdated> release(long version) {
    return h.taxonomyUpdated(
        version,
        List.of(
            new TaxonomyChange(TaxonomyItemType.SKILL, JAVA, ChangeType.RETIRED),
            new TaxonomyChange(TaxonomyItemType.SKILL, SQL, ChangeType.RENAMED),
            new TaxonomyChange(TaxonomyItemType.REFERENCE_ITEM, "BACHELOR", ChangeType.RETIRED),
            new TaxonomyChange(TaxonomyItemType.OCCUPATION, WELDER, ChangeType.RETIRED)));
  }

  @Test
  @DisplayName(
      "T-BC07-A13 AC-BC07-28 INV-BC07-08 #36 {SKILL S RETIRED, SKILL T RENAMED, REFERENCE_ITEM X RETIRED, OCCUPATION O RETIRED}: the handler records tasks for postings using S or O (any status but ARCHIVED); the worker flags them (code kept), T and X ignored, no events; flags visible in GetJobPosting, ListJobPostings and the admin list")
  void retiredCodesAreFlagged() {
    Emp e = h.givenEmployer();
    JobPostingId active = h.givenActive(e);
    JobPostingId draft = h.givenDraft(e);
    JobPostingId paused = h.givenPaused(e);
    JobPostingId archived = h.givenArchived(e);
    JobPostingId unaffected = h.givenActive(e, h.details().skills(SQL, EXCEL));
    JobPostingId welder = h.givenActive(e, h.details().occupation(WELDER).skills(EXCEL));
    assertSuccess(
        h.importJob(
            "R-1",
            Canonical.compliant("R-1", h.today()).structured(DEVELOPER, null, JAVA).build()));
    JobPostingId partner = h.partnerPosting(JobPostingHarness.PARTNER, "R-1");
    h.events.clear();

    assertSuccess(h.deliverTaxonomyUpdated(release(7)));

    assertThat(h.flagTasks.size()).isEqualTo(5);
    assertThat(flags(e, active)).as("the handler flags nothing itself").isEmpty();

    h.flagWorker.runOnce();

    assertThat(h.flagTasks.size()).isZero();
    for (JobPostingId id : List.of(active, draft, paused)) {
      assertThat(flags(e, id))
          .extracting(
              FlaggedCodeView::codeType, FlaggedCodeView::code, FlaggedCodeView::retiredInVersion)
          .containsExactly(Tuple.tuple("SKILL", JAVA, 7L));
      assertThat(h.view(id).requiredSkills())
          .extracting(RequiredSkillView::skillCode)
          .contains(JAVA);
    }
    assertThat(flags(e, welder))
        .extracting(FlaggedCodeView::codeType, FlaggedCodeView::code)
        .containsExactly(Tuple.tuple("OCCUPATION", WELDER));
    assertThat(h.view(welder).occupationCode()).isEqualTo(WELDER);
    assertThat(flagsAsAdmin(partner)).extracting(FlaggedCodeView::code).containsExactly(JAVA);
    assertThat(flags(e, archived)).isEmpty();
    assertThat(flags(e, unaffected)).isEmpty();
    assertThat(h.view(active).status()).isEqualTo("ACTIVE");
    assertThat(h.events.events()).isEmpty();

    List<JobPostingSummaryView> mine =
        assertSuccess(h.bus.ask(new ListJobPostingsQuery(e.actor(), Set.of(), null, 0, 50)))
            .items();
    assertThat(mine)
        .filteredOn(JobPostingSummaryView::hasFlaggedCodes)
        .extracting(JobPostingSummaryView::id)
        .containsExactlyInAnyOrder(active.value(), draft.value(), paused.value(), welder.value());
    assertThat(h.adminReader.list(Set.of(), 0, 50).items())
        .filteredOn(JobPostingAdminSummary::hasFlaggedCodes)
        .extracting(JobPostingAdminSummary::jobPostingId)
        .containsExactlyInAnyOrder(active, draft, paused, welder, partner);
  }

  @Test
  @DisplayName(
      "AC-BC07-29 Q-BC07-P24 the same #36 envelope delivered twice -> one task set; flags unchanged after the worker; a later release retiring a further code adds a flag")
  void duplicateRelease() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenActive(e);
    EventEnvelope<TaxonomyUpdated> envelope = release(7);

    assertSuccess(h.deliverTaxonomyUpdated(envelope));
    assertSuccess(h.deliverTaxonomyUpdated(envelope));
    assertThat(h.flagTasks.size()).isOne();
    h.flagWorker.runOnce();
    assertSuccess(h.deliverTaxonomyUpdated(envelope));
    h.flagWorker.runOnce();

    assertThat(flags(e, id)).hasSize(1);

    assertSuccess(
        h.deliverTaxonomyUpdated(
            h.taxonomyUpdated(
                8, List.of(new TaxonomyChange(TaxonomyItemType.SKILL, SQL, ChangeType.RETIRED)))));
    h.flagWorker.runOnce();

    assertThat(flags(e, id))
        .extracting(FlaggedCodeView::code, FlaggedCodeView::retiredInVersion)
        .containsExactlyInAnyOrder(Tuple.tuple(JAVA, 7L), Tuple.tuple(SQL, 8L));
    assertThat(h.events.eventsOfType(org.jobsite.jobposting.contracts.events.JobUpdated.class))
        .isEmpty();
  }

  @Test
  @DisplayName("AC-BC07-28 a release without retired SKILL/OCCUPATION codes records no task")
  void nothingRetired() {
    Emp e = h.givenEmployer();
    h.givenActive(e);

    assertSuccess(
        h.deliverTaxonomyUpdated(
            h.taxonomyUpdated(
                3,
                List.of(
                    new TaxonomyChange(TaxonomyItemType.SKILL, JAVA, ChangeType.SYNONYM_CHANGED),
                    new TaxonomyChange(
                        TaxonomyItemType.TRAINING_PROGRAM, "TP-1", ChangeType.RETIRED),
                    new TaxonomyChange(TaxonomyItemType.SKILL, EXCEL, ChangeType.ADDED)))));

    assertThat(h.flagTasks.size()).isZero();
  }
}
