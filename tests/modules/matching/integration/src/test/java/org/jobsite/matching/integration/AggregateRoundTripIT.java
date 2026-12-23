package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.application.command.AddCandidateToTalentPool;
import org.jobsite.matching.application.command.AddToShortlist;
import org.jobsite.matching.application.command.DismissRecommendation;
import org.jobsite.matching.application.command.MarkRecommendationViewed;
import org.jobsite.matching.application.command.RemoveFromShortlist;
import org.jobsite.matching.application.command.SetJobQualificationRequirement;
import org.jobsite.matching.domain.model.EntryOrigin;
import org.jobsite.matching.domain.model.Recommendation;
import org.jobsite.matching.domain.model.RecommendationChannel;
import org.jobsite.matching.domain.model.RecommendationState;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.model.ShortlistEntry;
import org.jobsite.matching.domain.model.TalentPool;
import org.jobsite.matching.domain.model.TalentPoolMember;
import org.jobsite.matching.domain.repository.JobQualificationRequirementRepository;
import org.jobsite.matching.domain.repository.RecommendationRepository;
import org.jobsite.matching.domain.repository.ShortlistRepository;
import org.jobsite.matching.domain.repository.TalentPoolRepository;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * T-BC11-I02 for the aggregates the other round-trip tests do not reach: Shortlist (generated,
 * manual, manually removed), TalentPool, Recommendation and JobQualificationRequirement. Each test
 * drives commands and events, reloads through the repository (the seam names no equality on the
 * aggregates, so the reloaded state is compared field by field with what was written and with the
 * raw columns).
 */
class AggregateRoundTripIT extends MatchingIntegrationTest {

  @Autowired ShortlistRepository shortlists;
  @Autowired TalentPoolRepository pools;
  @Autowired RecommendationRepository recommendations;
  @Autowired JobQualificationRequirementRepository requirements;
  @Autowired org.jobsite.matching.application.process.WeeklyRecommendationRunner weekly;

  private static Instant instant(Object column) {
    if (column instanceof java.sql.Timestamp t) {
      return t.toInstant();
    }
    return ((OffsetDateTime) column).toInstant();
  }

  private static Instant micros(Instant i) {
    return i.truncatedTo(ChronoUnit.MICROS);
  }

  private List<Map<String, Object>> entryRows(JobPostingId job) {
    return jdbc.sql(
            "SELECT job_seeker_id, origin, rank_at_generation, added_at, added_by FROM"
                + " matching.shortlist_entry WHERE job_posting_id = ?")
        .param(1, job.value())
        .query()
        .listOfRows();
  }

  private Set<UUID> removedRows(JobPostingId job) {
    return jdbc
        .sql("SELECT job_seeker_id FROM matching.shortlist_removed_seeker WHERE job_posting_id = ?")
        .param(1, job.value())
        .query(UUID.class)
        .list()
        .stream()
        .collect(Collectors.toSet());
  }

  private void assertShortlistMatchesRows(JobPostingId job, Shortlist reloaded) {
    List<Map<String, Object>> rows = entryRows(job);
    assertThat(reloaded.entries()).as("entries").hasSize(rows.size());
    Map<UUID, Map<String, Object>> byId = new HashMap<>();
    rows.forEach(r -> byId.put((UUID) r.get("job_seeker_id"), r));
    for (ShortlistEntry e : reloaded.entries()) {
      Map<String, Object> row = byId.get(e.jobSeekerId().value());
      assertThat(row).as("row of %s", e.jobSeekerId()).isNotNull();
      assertThat(row.get("origin")).isEqualTo(e.origin().name());
      if (e.rankAtGeneration() == null) {
        assertThat(row.get("rank_at_generation")).isNull();
      } else {
        assertThat(((Number) row.get("rank_at_generation")).intValue())
            .isEqualTo(e.rankAtGeneration());
      }
      assertThat(instant(row.get("added_at"))).isEqualTo(micros(e.addedAt()));
      if (e.addedBy() == null) {
        assertThat(row.get("added_by")).isNull();
      } else {
        assertThat(row.get("added_by")).isEqualTo(e.addedBy().value());
      }
    }
    assertThat(
            reloaded.manuallyRemoved().stream().map(JobSeekerId::value).collect(Collectors.toSet()))
        .as("manually removed")
        .isEqualTo(removedRows(job));
  }

  @Test
  @DisplayName(
      "T-BC11-I02 INV-BC11-15 a Shortlist with generated entries, a manual entry and a manually removed seeker reloads with the same entries (origin, rank at generation, added by, added at), the same removed marks and the same generation stamp as the rows; a regeneration after a new candidate crossed the threshold keeps the removed seeker out although its match is still above the threshold, and keeps the manual entry")
  void shortlistRoundTripAndRegeneration() {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    JobPostingId strictJob = newJob();
    JobSeekerId a = newSeeker();
    JobSeekerId b = newSeeker();
    JobSeekerId c = newSeeker();
    JobSeekerId e = newSeeker();
    UserAccountId owner = member(employer, "OWNER");
    seedJob(job, employer, 1);
    seedJob(strictJob, employer, 1000);
    seedSeeker(a, 100);
    seedSeeker(b, 100);
    seedSeeker(c, 100);
    settle();

    assertSuccess(commands.send(new RemoveFromShortlist(ownerActor(owner), job, b)));
    assertSuccess(commands.send(new AddToShortlist(ownerActor(owner), strictJob, a)));

    Shortlist generated = shortlists.findById(job).orElseThrow();
    assertThat(generated.id()).isEqualTo(job);
    assertThat(generated.employerId()).isEqualTo(employer);
    assertThat(generated.activeView()).isTrue();
    assertThat(generated.entries())
        .extracting(ShortlistEntry::jobSeekerId)
        .containsExactlyInAnyOrder(a, c);
    assertThat(generated.entries())
        .allSatisfy(en -> {
          assertThat(en.origin()).isEqualTo(EntryOrigin.GENERATED);
          assertThat(en.rankAtGeneration()).isNotNull();
          assertThat(en.addedBy()).isNull();
        });
    assertThat(generated.entries().stream().map(ShortlistEntry::rankAtGeneration).distinct())
        .hasSize(2);
    assertThat(generated.manuallyRemoved()).containsExactly(b);
    assertThat(generated.generatedWith()).isNotNull();
    assertThat(
            count(
                "SELECT generated_policy_version FROM matching.shortlist WHERE job_posting_id = ?",
                job.value()))
        .isEqualTo(
            count("SELECT number FROM matching.matching_policy_version WHERE status = 'ACTIVE'"));
    assertShortlistMatchesRows(job, generated);

    Shortlist manual = shortlists.findById(strictJob).orElseThrow();
    assertThat(manual.entries()).hasSize(1);
    assertThat(manual.entries().get(0).jobSeekerId()).isEqualTo(a);
    assertThat(manual.entries().get(0).origin()).isEqualTo(EntryOrigin.MANUAL);
    assertThat(manual.entries().get(0).rankAtGeneration()).isNull();
    assertThat(manual.entries().get(0).addedBy()).isEqualTo(owner);
    assertShortlistMatchesRows(strictJob, manual);

    seedSeeker(e, 100);
    settle();

    Shortlist regenerated = shortlists.findById(job).orElseThrow();
    assertThat(regenerated.entries())
        .extracting(ShortlistEntry::jobSeekerId)
        .containsExactlyInAnyOrder(a, c, e);
    assertThat(regenerated.manuallyRemoved()).containsExactly(b);
    assertThat(removedRows(job)).containsExactly(b.value());
    assertThat(
            jdbc.sql(
                    "SELECT state FROM matching.match WHERE job_seeker_id = ? AND job_posting_id"
                        + " = ?")
                .param(1, b.value())
                .param(2, job.value())
                .query(String.class)
                .single())
        .as("the removed seeker still scores above the threshold; only the mark keeps it out")
        .isEqualTo("ABOVE_THRESHOLD");
    assertShortlistMatchesRows(job, regenerated);
    assertThat(shortlists.findById(strictJob).orElseThrow().entries())
        .extracting(ShortlistEntry::jobSeekerId)
        .containsExactly(a);
  }

  @Test
  @DisplayName(
      "T-BC11-I02 a TalentPool with two members reloads with the same employer, members, added by and added at as the talent_pool and talent_pool_member rows")
  void talentPoolRoundTrip() {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    JobSeekerId a = newSeeker();
    JobSeekerId c = newSeeker();
    UserAccountId owner = member(employer, "OWNER");
    seedJob(job, employer, 1);
    seedSeeker(a, 100);
    seedSeeker(c, 100);
    settle();

    assertSuccess(commands.send(new AddCandidateToTalentPool(ownerActor(owner), a)));
    assertSuccess(commands.send(new AddCandidateToTalentPool(ownerActor(owner), c)));

    TalentPool pool = pools.findById(employer);
    assertThat(pool.id()).isEqualTo(employer);
    assertThat(pool.members())
        .extracting(TalentPoolMember::jobSeekerId)
        .containsExactlyInAnyOrder(a, c);
    List<Map<String, Object>> rows =
        jdbc.sql(
                "SELECT job_seeker_id, added_at, added_by FROM matching.talent_pool_member WHERE"
                    + " employer_id = ?")
            .param(1, employer.value())
            .query()
            .listOfRows();
    assertThat(rows).hasSize(2);
    for (TalentPoolMember m : pool.members()) {
      Map<String, Object> row =
          rows.stream()
              .filter(r -> m.jobSeekerId().value().equals(r.get("job_seeker_id")))
              .findFirst()
              .orElseThrow();
      assertThat(m.addedBy()).isEqualTo(owner);
      assertThat(row.get("added_by")).isEqualTo(owner.value());
      assertThat(instant(row.get("added_at"))).isEqualTo(micros(m.addedAt()));
    }
    assertThat(
            count(
                "SELECT count(*) FROM matching.talent_pool WHERE employer_id = ?",
                employer.value()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC11-I02 an IN_APP Recommendation created by MarkRecommendationViewed (ISSUED, then VIEWED) reloads equal to its row when viewed and when dismissed (state, channel, reason, top criteria, score at issue, issued at, state changed at); open by pair and dismissed set follow the state")
  void recommendationRoundTrip() throws Exception {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    JobSeekerId seeker = newSeeker();
    seedJob(job, employer, 1);
    seedSeeker(seeker, 100);
    settle();
    assertThat(recommendations.findOpenByPair(seeker, job))
        .as("package 10.1: the IN_APP recommendation is created by the first view")
        .isEmpty();

    assertSuccess(commands.send(new MarkRecommendationViewed(seekerActor(seeker), job)));

    List<Recommendation> viewed = recommendations.findOpenByPair(seeker, job);
    assertThat(viewed).hasSize(1);
    assertThat(viewed.get(0).state()).isEqualTo(RecommendationState.VIEWED);
    assertThat(viewed.get(0).channel()).isEqualTo(RecommendationChannel.IN_APP);
    assertThat(viewed.get(0).matchScoreAtIssue()).isEqualTo(100);
    assertThat(viewed.get(0).stateChangedAt()).isAfterOrEqualTo(viewed.get(0).issuedAt());
    assertRecommendationMatchesRow(viewed.get(0));
    assertThat(recommendations.findDismissed(seeker)).isEmpty();

    assertSuccess(commands.send(new DismissRecommendation(seekerActor(seeker), job)));

    assertThat(recommendations.findOpenByPair(seeker, job)).isEmpty();
    assertThat(recommendations.findDismissed(seeker)).containsExactly(job);
    assertThat(
            jdbc.sql(
                    "SELECT id, state FROM matching.recommendation WHERE job_seeker_id = ? AND"
                        + " job_posting_id = ?")
                .param(1, seeker.value())
                .param(2, job.value())
                .query()
                .listOfRows())
        .hasSize(1)
        .allSatisfy(row -> {
          assertThat(row.get("state")).isEqualTo("DISMISSED");
          assertThat(row.get("id")).isEqualTo(viewed.get(0).id().value());
        });
  }

  @Test
  @DisplayName(
      "T-BC11-I02 a WEEKLY_DIGEST Recommendation issued by the weekly batch reloads equal to its row in the ISSUED state (batch week, channel, reason, top criteria, score at issue, issued at)")
  void weeklyRecommendationRoundTrip() throws Exception {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    JobSeekerId seeker = newSeeker();
    seedJob(job, employer, 1);
    seedSeeker(seeker, 100);
    settle();
    java.time.LocalDate week = java.time.LocalDate.of(2026, 3, 2);

    weekly.run(week);

    List<Recommendation> issued = recommendations.findOpenByPair(seeker, job);
    assertThat(issued).hasSize(1);
    assertThat(issued.get(0).state()).isEqualTo(RecommendationState.ISSUED);
    assertThat(issued.get(0).channel()).isEqualTo(RecommendationChannel.WEEKLY_DIGEST);
    assertThat(issued.get(0).batchWeek()).isEqualTo(week);
    assertThat(issued.get(0).matchScoreAtIssue()).isEqualTo(100);
    assertRecommendationMatchesRow(issued.get(0));
  }

  private void assertRecommendationMatchesRow(Recommendation r) throws Exception {
    Map<String, Object> row =
        jdbc.sql(
                "SELECT job_seeker_id, job_posting_id, reason_type, top_criteria::text AS top,"
                    + " channel, state, match_score_at_issue, batch_week, issued_at,"
                    + " state_changed_at FROM matching.recommendation WHERE id = ?")
            .param(1, r.id().value())
            .query()
            .singleRow();
    assertThat(row.get("job_seeker_id")).isEqualTo(r.jobSeekerId().value());
    assertThat(row.get("job_posting_id")).isEqualTo(r.jobPostingId().value());
    assertThat(row.get("reason_type")).isEqualTo(r.reason().type().name());
    JsonNode top = objectMapper.readTree((String) row.get("top"));
    List<String> topNames = new ArrayList<>();
    top.forEach(n -> topNames.add(n.asText()));
    assertThat(topNames)
        .isEqualTo(r.reason().topCriteria().stream().map(Enum::name).collect(Collectors.toList()));
    assertThat(row.get("channel")).isEqualTo(r.channel().name());
    assertThat(row.get("state")).isEqualTo(r.state().name());
    assertThat(((Number) row.get("match_score_at_issue")).intValue())
        .isEqualTo(r.matchScoreAtIssue());
    if (r.batchWeek() == null) {
      assertThat(row.get("batch_week")).isNull();
    } else {
      assertThat(((java.sql.Date) row.get("batch_week")).toLocalDate()).isEqualTo(r.batchWeek());
    }
    assertThat(instant(row.get("issued_at"))).isEqualTo(micros(r.issuedAt()));
    assertThat(instant(row.get("state_changed_at"))).isEqualTo(micros(r.stateChangedAt()));
  }

  @Test
  @DisplayName(
      "T-BC11-I02 a JobQualificationRequirement set through the command reloads by job id and is stored with the education code and rank, the years, the author and the mandatory skills")
  void qualificationRequirementRoundTrip() {
    EmployerId employer = newEmployer();
    JobPostingId job = newJob();
    UserAccountId owner = member(employer, "OWNER");
    seedJob(job, employer, 1);
    settle();

    assertSuccess(
        commands.send(
            new SetJobQualificationRequirement(
                ownerActor(owner), job, "BACHELOR", 3, Set.of("S1", "S2"))));

    assertThat(requirements.findById(job).orElseThrow().id()).isEqualTo(job);
    Map<String, Object> row =
        jdbc.sql(
                "SELECT employer_id, min_education_code, min_education_rank,"
                    + " min_years_experience, updated_by FROM"
                    + " matching.job_qualification_requirement WHERE job_posting_id = ?")
            .param(1, job.value())
            .query()
            .singleRow();
    assertThat(row.get("employer_id")).isEqualTo(employer.value());
    assertThat(row.get("min_education_code")).isEqualTo("BACHELOR");
    assertThat(((Number) row.get("min_education_rank")).intValue()).isEqualTo(3);
    assertThat(((Number) row.get("min_years_experience")).intValue()).isEqualTo(3);
    assertThat(row.get("updated_by")).isEqualTo(owner.value());
    assertThat(
            jdbc.sql("SELECT skill_code FROM matching.jqr_mandatory_skill WHERE job_posting_id = ?")
                .param(1, job.value())
                .query(String.class)
                .list())
        .containsExactlyInAnyOrder("S1", "S2");
    settle();
  }
}
