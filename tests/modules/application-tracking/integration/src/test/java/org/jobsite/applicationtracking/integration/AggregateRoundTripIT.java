package org.jobsite.applicationtracking.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.applicationtracking.domain.model.JobSummary;
import org.jobsite.applicationtracking.domain.model.ProfileSnapshotRef;
import org.jobsite.applicationtracking.domain.model.StatusActorType;
import org.jobsite.applicationtracking.domain.model.StatusChange;
import org.jobsite.applicationtracking.integration.support.ApplicationTrackingIntegrationTest;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T-BC13-I02: the repositories on the real database (package §11). Instants are whole seconds so
 * that {@code timestamptz} (microseconds) returns exactly what was written.
 */
class AggregateRoundTripIT extends ApplicationTrackingIntegrationTest {

  private final Instant t0 = Instant.parse("2026-12-23T09:00:00Z");
  private final JobSeekerId seeker = newSeeker();
  private final JobPostingId job = newJob();
  private final EmployerId employer = newEmployer();
  private final UserAccountId seekerUser = new UserAccountId(seeker.value());
  private final UserAccountId member = new UserAccountId(UUID.randomUUID());
  private final DocumentId cv = newDocument();
  private final UUID snapshotId = UUID.randomUUID();
  private final ApplicationId id = new ApplicationId(UUID.randomUUID());

  private Application submitted() {
    return Application.submit(
        id,
        seeker,
        job,
        employer,
        new ProfileSnapshotRef(snapshotId, cv, t0),
        new JobSummary("Round trip title", Language.EN, "Round trip employer"),
        seekerUser,
        t0);
  }

  private static void assertSameHistory(List<StatusChange> actual, List<StatusChange> expected) {
    assertThat(actual).hasSameSizeAs(expected);
    for (int i = 0; i < expected.size(); i++) {
      StatusChange a = actual.get(i);
      StatusChange e = expected.get(i);
      assertThat(a.sequence()).as("sequence %d", i).isEqualTo(e.sequence());
      assertThat(a.from()).as("from %d", i).isEqualTo(e.from());
      assertThat(a.to()).as("to %d", i).isEqualTo(e.to());
      assertThat(a.actorType()).as("actorType %d", i).isEqualTo(e.actorType());
      assertThat(a.actorUserAccountId()).as("actor %d", i).isEqualTo(e.actorUserAccountId());
      assertThat(a.closureReason()).as("closureReason %d", i).isEqualTo(e.closureReason());
      assertThat(a.at()).as("at %d", i).isEqualTo(e.at());
    }
  }

  @Test
  @DisplayName(
      "T-BC13-I02 an Application with 4 history entries (submitted, viewed, shortlisted, hired) and its snapshot body survive a save and a reload field by field")
  void roundTripWithFourHistoryEntries() {
    Application a = submitted();
    a.open(employer, member, t0.plus(Duration.ofMinutes(1)));
    a.moveTo(ApplicationStatus.SHORTLISTED, employer, member, t0.plus(Duration.ofMinutes(2)));
    a.moveTo(ApplicationStatus.HIRED, employer, member, t0.plus(Duration.ofMinutes(3)));
    tx.executeWithoutResult(s -> applicationRepository.save(a));
    tx.executeWithoutResult(
        s -> snapshotRepository.insert(snapshotId, id, "{\"schema\":1,\"k\":\"v\"}", 9L, t0));

    Application loaded = applicationRepository.findById(id).orElseThrow();

    assertThat(loaded.id()).isEqualTo(id);
    assertThat(loaded.jobSeekerId()).isEqualTo(seeker);
    assertThat(loaded.jobPostingId()).isEqualTo(job);
    assertThat(loaded.employerId()).isEqualTo(employer);
    assertThat(loaded.status()).isEqualTo(ApplicationStatus.HIRED);
    assertThat(loaded.submittedAt()).isEqualTo(t0);
    assertThat(loaded.purged()).isFalse();
    assertThat(loaded.submittedProfile().snapshotId()).isEqualTo(snapshotId);
    assertThat(loaded.submittedProfile().resumeDocumentId()).isEqualTo(cv);
    assertThat(loaded.submittedProfile().capturedAt()).isEqualTo(t0);
    assertThat(loaded.jobSummary().title()).isEqualTo("Round trip title");
    assertThat(loaded.jobSummary().titleLanguage()).isEqualTo(Language.EN);
    assertThat(loaded.jobSummary().employerName()).isEqualTo("Round trip employer");
    assertThat(loaded.statusHistory()).hasSize(4);
    assertSameHistory(loaded.statusHistory(), a.statusHistory());
    var body = snapshotRepository.findByApplication(id).orElseThrow();
    assertThat(body.id()).isEqualTo(snapshotId);
    assertThat(body.profileRevision()).isEqualTo(9L);
    assertThat(body.capturedAt()).isEqualTo(t0);
    assertThat(objectMapperTree(body.profileJson()).path("k").asText()).isEqualTo("v");
  }

  private com.fasterxml.jackson.databind.JsonNode objectMapperTree(String json) {
    try {
      return objectMapper.readTree(json);
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }

  @Test
  @DisplayName(
      "T-BC13-I02 the version of a reloaded aggregate is greater after every successful save")
  void versionGrowsWithEverySave() {
    Application a = submitted();
    tx.executeWithoutResult(s -> applicationRepository.save(a));
    long v1 = applicationRepository.findById(id).orElseThrow().version();
    Application b = applicationRepository.findById(id).orElseThrow();
    b.open(employer, member, t0.plusSeconds(60));
    tx.executeWithoutResult(s -> applicationRepository.save(b));
    long v2 = applicationRepository.findById(id).orElseThrow().version();
    Application c = applicationRepository.findById(id).orElseThrow();
    c.close(ClosureReason.JOB_EXPIRED, t0.plusSeconds(120));
    tx.executeWithoutResult(s -> applicationRepository.save(c));
    long v3 = applicationRepository.findById(id).orElseThrow().version();

    assertThat(v2).isGreaterThan(v1);
    assertThat(v3).isGreaterThan(v2);
    Application reloaded = applicationRepository.findById(id).orElseThrow();
    assertThat(reloaded.status()).isEqualTo(ApplicationStatus.CLOSED);
    StatusChange last = reloaded.statusHistory().get(reloaded.statusHistory().size() - 1);
    assertThat(last.actorType()).isEqualTo(StatusActorType.SYSTEM);
    assertThat(last.actorUserAccountId()).isNull();
    assertThat(last.closureReason()).isEqualTo(ClosureReason.JOB_EXPIRED);
  }

  @Test
  @DisplayName(
      "T-BC13-I02 a purged aggregate round-trips with no seeker, no CV and snapshot reference and no APPLICANT user id (the employer member's entry stays); the row has job_seeker_id NULL; deleteByApplications removes the snapshot body; findBySeeker and existsBySeekerAndJob see the live ones only")
  void purgedAggregateRoundTrip() {
    Application a = submitted();
    a.open(employer, member, t0.plusSeconds(60));
    tx.executeWithoutResult(s -> applicationRepository.save(a));
    tx.executeWithoutResult(s -> snapshotRepository.insert(snapshotId, id, "{}", 1L, t0));
    assertThat(applicationRepository.existsBySeekerAndJob(seeker, job)).isTrue();
    assertThat(applicationRepository.findBySeeker(seeker))
        .extracting(Application::id)
        .containsExactly(id);

    Application loaded = applicationRepository.findById(id).orElseThrow();
    loaded.purgeApplicantData(t0.plusSeconds(120));
    tx.executeWithoutResult(s -> applicationRepository.save(loaded));
    tx.executeWithoutResult(s -> snapshotRepository.deleteByApplications(List.of(id)));

    Application purged = applicationRepository.findById(id).orElseThrow();
    assertThat(purged.jobSeekerId()).isNull();
    assertThat(purged.purged()).isTrue();
    assertThat(purged.submittedProfile().resumeDocumentId()).isNull();
    assertThat(purged.submittedProfile().snapshotId()).isNull();
    assertThat(purged.status()).isEqualTo(ApplicationStatus.VIEWED);
    assertThat(purged.statusHistory())
        .filteredOn(c -> c.actorType() == StatusActorType.APPLICANT)
        .allSatisfy(c -> assertThat(c.actorUserAccountId()).isNull());
    assertThat(purged.statusHistory())
        .filteredOn(c -> c.actorType() == StatusActorType.EMPLOYER_MEMBER)
        .extracting(StatusChange::actorUserAccountId)
        .containsExactly(member);
    assertThat(
            count(
                "SELECT count(*) FROM application_tracking.application WHERE id = ? AND"
                    + " job_seeker_id IS NULL AND resume_document_id IS NULL AND snapshot_id IS NULL"
                    + " AND purged",
                id.value()))
        .isOne();
    assertThat(snapshotRepository.findByApplication(id)).isEmpty();
    assertThat(applicationRepository.existsBySeekerAndJob(seeker, job)).isFalse();
    assertThat(applicationRepository.findBySeeker(seeker)).isEmpty();
  }
}
