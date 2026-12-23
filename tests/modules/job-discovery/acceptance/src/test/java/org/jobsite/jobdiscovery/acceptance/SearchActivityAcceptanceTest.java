package org.jobsite.jobdiscovery.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.crit;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.none;
import static org.jobsite.jobdiscovery.acceptance.support.Fixtures.posting;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.guest;
import static org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness.seekerViewer;
import static org.jobsite.jobdiscovery.acceptance.support.ResultAssertions.assertSuccess;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.jobdiscovery.acceptance.support.Fixtures;
import org.jobsite.jobdiscovery.acceptance.support.JobDiscoveryHarness;
import org.jobsite.jobdiscovery.application.command.RecordJobSearched;
import org.jobsite.jobdiscovery.application.command.RecordJobViewed;
import org.jobsite.jobdiscovery.application.query.GetJobDetail;
import org.jobsite.jobdiscovery.contracts.events.CriteriaLocationPayload;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobdiscovery.contracts.events.SearchCriteriaPayload;
import org.jobsite.jobdiscovery.domain.model.OtherUserViewer;
import org.jobsite.jobdiscovery.domain.model.PageRequest;
import org.jobsite.jobdiscovery.domain.model.PostedWithin;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.SortOrder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * K-42: a query handler cannot publish, so JobSearched / JobViewed are written by the commands
 * RecordJobSearched / RecordJobViewed that the API layer sends after the response is computed.
 */
@Tag("BC-12")
@DisplayName("BC-12 behaviour events #29 / #30 (slices S3, S5; K-42)")
class SearchActivityAcceptanceTest {

  private static final UUID SESSION = UUID.fromString("00000000-0000-4000-b000-000000000001");

  private JobDiscoveryHarness h;

  @BeforeEach
  void setUp() {
    h = new JobDiscoveryHarness();
  }

  @Test
  @DisplayName("K-42 / T-BC12-A08: neither SearchJobs nor GetJobDetail publishes anything")
  void queriesPublishNothing() {
    JobPostingId job = h.publish(posting(h.newJob()));

    assertSuccess(h.search(guest(SESSION), none()));
    assertSuccess(h.bus.ask(new GetJobDetail(job, guest(SESSION), Language.EN)));

    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC12-A08 / AC-BC12-38: a guest search records exactly one JobSearched with the criteria,"
          + " the result count and the guest session id")
  void guestSearchIsRecorded() {
    h.publish(posting(h.newJob()).governorate("PS-RBH"));
    h.publish(posting(h.newJob()).governorate("PS-RBH"));
    h.publish(posting(h.newJob()).governorate("PS-NBS"));

    assertSuccess(
        h.searchAndRecord(
            guest(SESSION),
            crit().governorate("PS-RBH").build(),
            SortOrder.RELEVANCE_OR_MATCH,
            new PageRequest(0, 1)));

    List<JobSearched> recorded = h.published(JobSearched.class);
    assertThat(recorded).hasSize(1);
    JobSearched e = recorded.get(0);
    assertThat(e.searcherId()).isNull();
    assertThat(e.guestSessionId()).isEqualTo(SESSION);
    assertThat(e.resultCount()).isEqualTo(2);
    assertThat(e.criteria().locations())
        .containsExactly(new CriteriaLocationPayload("PS-RBH", null));
    assertThat(e.aggregateId()).isEqualTo(SESSION.toString());
  }

  @Test
  @DisplayName("T-BC12-A08: a seeker search carries the typed searcher id and no guest session")
  void seekerSearchIsRecorded() {
    JobSeekerId seeker = h.newSeeker();
    h.publish(posting(h.newJob()));

    assertSuccess(
        h.searchAndRecord(
            seekerViewer(seeker), none(), SortOrder.RELEVANCE_OR_MATCH, new PageRequest(0, 20)));

    JobSearched e = h.published(JobSearched.class).get(0);
    assertThat(e.searcherId()).isEqualTo(seeker);
    assertThat(e.guestSessionId()).isNull();
    assertThat(e.resultCount()).isEqualTo(1);
    assertThat(e.aggregateId()).isEqualTo(seeker.toString());
  }

  @Test
  @DisplayName(
      "T-BC12-A28 / AC-BC12-38: a guest search without X-Guest-Session-Id records searcherId=null,"
          + " guestSessionId=null and the partition key \"anonymous\"; zero results are recorded too")
  void anonymousSearchIsRecorded() {
    assertSuccess(
        h.searchAndRecord(guest(), none(), SortOrder.RELEVANCE_OR_MATCH, new PageRequest(0, 20)));

    JobSearched e = h.published(JobSearched.class).get(0);
    assertThat(e.searcherId()).isNull();
    assertThat(e.guestSessionId()).isNull();
    assertThat(e.resultCount()).isZero();
    assertThat(e.aggregateId()).isEqualTo("anonymous");
  }

  @Test
  @DisplayName(
      "T-BC12-A30: a logged-in employer's search records searcherId=null; BC-11 is not called")
  void employerSearchIsRecordedWithoutSearcher() {
    OtherUserViewer employer = new OtherUserViewer(h.newUser());
    h.publish(posting(h.newJob()));

    var r =
        h.searchAndRecord(employer, none(), SortOrder.RELEVANCE_OR_MATCH, new PageRequest(0, 20));

    assertThat(r.value().items().get(0).matchPercentage()).isNull();
    assertThat(h.matching.calls()).isZero();
    JobSearched e = h.published(JobSearched.class).get(0);
    assertThat(e.searcherId()).isNull();
    assertThat(e.aggregateId()).isEqualTo("anonymous");
  }

  @Test
  @DisplayName(
      "T-BC12-A34 / AC-BC12-41: the recorded criteria are the flat payload: governorate strings,"
          + " plain salary and experience numbers, no kernel value object")
  void criteriaPayloadIsFlat() {
    SearchCriteria criteria =
        crit()
            .keywords("accountant")
            .location("PS-RBH", "RBH-CITY")
            .governorate("PS-NBS")
            .salary(1000, 2000)
            .experience(2, 5)
            .contractTypes(ContractType.FULL_TIME)
            .postedWithin(PostedWithin.LAST_7_DAYS)
            .deadlineBefore(LocalDate.of(2027, 2, 1))
            .skills("S1")
            .education("BACHELOR", 3)
            .trainings("TP1")
            .sectors("FINANCE")
            .build();

    assertSuccess(h.bus.send(new RecordJobSearched(guest(SESSION), criteria, 7)));

    SearchCriteriaPayload p = h.published(JobSearched.class).get(0).criteria();
    assertThat(p.keywords()).isEqualTo("accountant");
    assertThat(p.locations())
        .containsExactlyInAnyOrder(
            new CriteriaLocationPayload("PS-RBH", "RBH-CITY"),
            new CriteriaLocationPayload("PS-NBS", null));
    assertThat(p.salaryMin()).isEqualByComparingTo("1000");
    assertThat(p.salaryMax()).isEqualByComparingTo("2000");
    assertThat(p.salaryCurrency()).isEqualTo("ILS");
    assertThat(p.experienceMinYears()).isEqualTo(2);
    assertThat(p.experienceMaxYears()).isEqualTo(5);
    assertThat(p.contractTypes()).containsExactly("FULL_TIME");
    assertThat(p.postedWithin()).isEqualTo("LAST_7_DAYS");
    assertThat(p.deadlineBefore()).isEqualTo(LocalDate.of(2027, 2, 1));
    assertThat(p.skills()).containsExactly("S1");
    assertThat(p.educationLevel()).isEqualTo("BACHELOR");
    assertThat(p.trainings()).containsExactly("TP1");
    assertThat(p.sectors()).containsExactly("FINANCE");
    assertThat(h.published(JobSearched.class).get(0).resultCount()).isEqualTo(7);
  }

  @Test
  @DisplayName(
      "T-BC12-A34: salary currency is the given one, and null (never defaulted) when no salary and"
          + " no experience were searched")
  void salaryCurrencyIsNeverDefaulted() {
    SearchCriteria usd =
        new SearchCriteria(
            null,
            null,
            new SalaryRange(
                BigDecimal.valueOf(10), BigDecimal.valueOf(20), Currency.getInstance("USD")),
            null,
            null,
            null,
            null,
            null,
            null,
            new ExperienceRange(1, null),
            null);

    assertSuccess(h.bus.send(new RecordJobSearched(guest(), usd, 0)));
    assertSuccess(h.bus.send(new RecordJobSearched(guest(), Fixtures.keywords("x"), 0)));

    SearchCriteriaPayload withSalary = h.published(JobSearched.class).get(0).criteria();
    SearchCriteriaPayload without = h.published(JobSearched.class).get(1).criteria();
    assertThat(withSalary.salaryCurrency()).isEqualTo("USD");
    assertThat(withSalary.experienceMinYears()).isEqualTo(1);
    assertThat(withSalary.experienceMaxYears()).isNull();
    assertThat(without.salaryMin()).isNull();
    assertThat(without.salaryMax()).isNull();
    assertThat(without.salaryCurrency()).isNull();
    assertThat(without.experienceMinYears()).isNull();
    assertThat(without.locations()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC12-A09 / AC-BC12-38: RecordJobViewed writes one JobViewed keyed by seeker, else guest"
          + " session, else the job")
  void viewsAreRecorded() {
    JobPostingId job = h.newJob();
    JobSeekerId seeker = h.newSeeker();

    assertSuccess(h.bus.send(new RecordJobViewed(seekerViewer(seeker), job)));
    assertSuccess(h.bus.send(new RecordJobViewed(guest(SESSION), job)));
    assertSuccess(h.bus.send(new RecordJobViewed(guest(), job)));

    List<JobViewed> views = h.published(JobViewed.class);
    assertThat(views).hasSize(3);
    assertThat(views.get(0).viewerId()).isEqualTo(seeker);
    assertThat(views.get(0).guestSessionId()).isNull();
    assertThat(views.get(0).aggregateId()).isEqualTo(seeker.toString());
    assertThat(views.get(1).viewerId()).isNull();
    assertThat(views.get(1).guestSessionId()).isEqualTo(SESSION);
    assertThat(views.get(1).aggregateId()).isEqualTo(SESSION.toString());
    assertThat(views.get(2).viewerId()).isNull();
    assertThat(views.get(2).guestSessionId()).isNull();
    assertThat(views.get(2).aggregateId()).isEqualTo(job.toString());
    assertThat(views).allMatch(v -> v.jobPostingId().equals(job));
  }
}
