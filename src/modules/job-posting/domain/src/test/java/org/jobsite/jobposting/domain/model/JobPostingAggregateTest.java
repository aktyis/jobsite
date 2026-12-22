package org.jobsite.jobposting.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobposting.domain.event.JobPostingEvent;
import org.jobsite.jobposting.domain.policy.EmploymentTypeMapping;
import org.jobsite.jobposting.domain.policy.SchemaOrgCompliance;
import org.jobsite.jobposting.domain.port.ReferenceKind;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;
import org.jobsite.jobposting.domain.service.JobPostingFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** T-BC07-U02 to U19, U23, U26 to U28, U30, U31, U34 on the aggregate (package §13.1). */
@Tag("BC-07")
class JobPostingAggregateTest {

  private static final Instant NOW = Instant.parse("2026-05-01T08:00:00Z");
  private static final LocalDate TODAY = LocalDate.of(2026, 5, 1);
  private static final SchemaOrgCompliance SPEC = new SchemaOrgCompliance();
  private static final EmployerId OWNER = new EmployerId(UUID.randomUUID());
  private static final StatusActor EMPLOYER =
      StatusActor.employer(new UserAccountId(UUID.randomUUID()));
  private static final AdminId ADMIN = new AdminId(UUID.randomUUID());

  private final Set<String> retired = new java.util.HashSet<>();

  private final TaxonomyCodeChecker checker =
      new TaxonomyCodeChecker() {
        @Override
        public Set<String> inactiveSkillCodes(Set<SkillCode> codes) {
          Set<String> out = new java.util.HashSet<>();
          codes.forEach(c -> {
            if (retired.contains(c.value())) {
              out.add(c.value());
            }
          });
          return out;
        }

        @Override
        public boolean isActiveOccupation(OccupationCode code) {
          return true;
        }

        @Override
        public boolean isValidReferenceCode(ReferenceKind kind, String code) {
          return true;
        }

        @Override
        public Optional<Integer> referenceRank(ReferenceKind kind, String code) {
          return Optional.of(1);
        }

        @Override
        public Optional<String> regionOf(String governorateCode) {
          return Optional.of("WEST_BANK");
        }
      };

  private static JobPostingDetails details(
      String title, ContractType contract, LocalDate deadline, String locality) {
    return new JobPostingDetails(
        title,
        Language.EN,
        "Keep the books of a growing company.",
        Language.EN,
        "OCC-1",
        List.of(new JobPostingDetails.SkillInput("S-1", SkillImportance.REQUIRED)),
        contract,
        "BACHELOR",
        1,
        4,
        WorkArrangement.PHYSICAL,
        "RAMALLAH",
        locality,
        GenderRequirementType.ANY,
        null,
        2,
        List.of(),
        null,
        null,
        null,
        deadline,
        true,
        VisibilityType.PUBLIC,
        null,
        null);
  }

  private JobPosting draft(JobPostingDetails d) {
    Result<JobPosting> r =
        new JobPostingFactory()
            .createDraft(JobPostingId.newId(UUID::randomUUID), OWNER, d, EMPLOYER, NOW, checker);
    assertThat(r.isSuccess()).as("draft: %s", r).isTrue();
    return r.value();
  }

  private JobPosting draft() {
    return draft(details("Accountant", ContractType.FULL_TIME, TODAY.plusDays(30), "AL_BIREH"));
  }

  private JobPosting active() {
    JobPosting p = draft();
    assertThat(p.publish(EMPLOYER, NOW, TODAY, SPEC, checker).isSuccess()).isTrue();
    p.pullDomainEvents();
    return p;
  }

  private static String code(Result<?> r) {
    assertThat(r.isFailure()).as("expected failure").isTrue();
    return r.error().code();
  }

  @Test
  @DisplayName(
      "T-BC07-U02 publish of a compliant draft: ACTIVE, publishedAt, history, JobPublished")
  void publish() {
    JobPosting p = draft();
    assertThat(p.publish(EMPLOYER, NOW, TODAY, SPEC, checker).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(JobPostingStatus.ACTIVE);
    assertThat(p.publishedAt()).isEqualTo(NOW);
    assertThat(p.statusHistory()).hasSize(2);
    assertThat(p.pullDomainEvents())
        .hasSize(1)
        .first()
        .isInstanceOf(JobPostingEvent.Published.class);
  }

  @Test
  @DisplayName("T-BC07-U04 U05 deadline today and a retired skill block publish")
  void publishBlocked() {
    JobPosting today = draft(details("A", ContractType.FULL_TIME, TODAY, "AL_BIREH"));
    assertThat(code(today.publish(EMPLOYER, NOW, TODAY, SPEC, checker)))
        .isEqualTo(JobPostingErrors.DEADLINE_NOT_IN_FUTURE);
    JobPosting p = draft();
    retired.add("S-1");
    assertThat(code(p.publish(EMPLOYER, NOW, TODAY, SPEC, checker)))
        .isEqualTo(JobPostingErrors.INACTIVE_TAXONOMY_CODE);
    assertThat(p.status()).isEqualTo(JobPostingStatus.DRAFT);
    assertThat(p.pullDomainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC07-U07 U08 extendDeadline accepts only a later date")
  void extend() {
    JobPosting p = active();
    LocalDate current = p.deadline().date();
    assertThat(code(p.extendDeadline(current, EMPLOYER, NOW)))
        .isEqualTo(JobPostingErrors.DEADLINE_NOT_LATER);
    assertThat(code(p.extendDeadline(current.minusDays(1), EMPLOYER, NOW)))
        .isEqualTo(JobPostingErrors.DEADLINE_NOT_LATER);
    assertThat(p.extendDeadline(current.plusDays(3), EMPLOYER, NOW).isSuccess()).isTrue();
    assertThat(p.deadline().date()).isEqualTo(current.plusDays(3));
    assertThat(p.pullDomainEvents()).first().isInstanceOf(JobPostingEvent.DeadlineExtended.class);
  }

  @Test
  @DisplayName(
      "T-BC07-U09 TARGETED visibility needs an audience; PRIVATE is a JobUpdated(visibility)")
  void visibility() {
    JobPosting p = active();
    assertThat(code(p.changeVisibility(VisibilityType.TARGETED, "", EMPLOYER, NOW)))
        .isEqualTo(JobPostingErrors.VALIDATION_FAILED);
    assertThat(p.changeVisibility(VisibilityType.PRIVATE, null, EMPLOYER, NOW).isSuccess())
        .isTrue();
    var event = (JobPostingEvent.Updated) p.pullDomainEvents().get(0);
    assertThat(event.changedFields()).containsExactly("visibility");
  }

  @Test
  @DisplayName("T-BC07-U10 U11 expire needs a passed deadline")
  void expire() {
    JobPosting p = active();
    assertThat(code(p.expire(NOW, TODAY))).isEqualTo(JobPostingErrors.DEADLINE_NOT_PASSED);
    LocalDate later = p.deadline().date().plusDays(1);
    assertThat(p.expire(NOW, later).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(JobPostingStatus.EXPIRED);
    assertThat(p.statusHistory().get(p.statusHistory().size() - 1).actor())
        .isEqualTo(StatusActorType.SYSTEM);
    assertThat(p.pullDomainEvents()).first().isInstanceOf(JobPostingEvent.Expired.class);
  }

  @Test
  @DisplayName("T-BC07-U12 renew of an EXPIRED posting needs a future deadline")
  void renew() {
    JobPosting p = active();
    p.expire(NOW, p.deadline().date().plusDays(1));
    p.pullDomainEvents();
    assertThat(code(p.renew(TODAY, true, EMPLOYER, NOW, TODAY, SPEC, checker)))
        .isEqualTo(JobPostingErrors.DEADLINE_NOT_IN_FUTURE);
    assertThat(p.renew(TODAY.plusDays(60), true, EMPLOYER, NOW, TODAY, SPEC, checker).isSuccess())
        .isTrue();
    assertThat(p.status()).isEqualTo(JobPostingStatus.ACTIVE);
    assertThat(p.pullDomainEvents()).first().isInstanceOf(JobPostingEvent.Published.class);
  }

  @Test
  @DisplayName("T-BC07-U13 U14 suspend needs a reason code and records the moderator")
  void suspend() {
    JobPosting p = active();
    assertThat(code(p.suspend(ADMIN, " ", null, NOW))).isEqualTo(JobPostingErrors.REASON_REQUIRED);
    assertThat(p.suspend(ADMIN, "POLICY_VIOLATION", "note", NOW).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(JobPostingStatus.SUSPENDED);
    StatusHistoryEntry last = p.statusHistory().get(p.statusHistory().size() - 1);
    assertThat(last.actor()).isEqualTo(StatusActorType.ADMIN);
    assertThat(last.actorId()).isEqualTo(ADMIN.value());
    assertThat(last.moderatorNote()).isEqualTo("note");
    var event = (JobPostingEvent.Suspended) p.pullDomainEvents().get(0);
    assertThat(event.reasonCode()).isEqualTo("POLICY_VIOLATION");
    assertThat(event.moderatorId()).isEqualTo(ADMIN);
  }

  @Test
  @DisplayName(
      "T-BC07-U15 U16 U17 a SUSPENDED posting is locked for the owner; admin reinstates or removes")
  void suspendedLock() {
    JobPosting p = active();
    p.suspend(ADMIN, "POLICY_VIOLATION", null, NOW);
    p.pullDomainEvents();
    assertThat(code(p.resume(EMPLOYER, NOW, TODAY, SPEC)))
        .isEqualTo(JobPostingErrors.SUSPENDED_LOCKED);
    assertThat(code(p.archive(EMPLOYER, NOW))).isEqualTo(JobPostingErrors.SUSPENDED_LOCKED);
    assertThat(code(p.extendDeadline(TODAY.plusDays(90), EMPLOYER, NOW)))
        .isEqualTo(JobPostingErrors.SUSPENDED_LOCKED);
    assertThat(
            code(
                p.edit(
                    details("New", ContractType.FULL_TIME, TODAY.plusDays(30), "AL_BIREH"),
                    EMPLOYER,
                    NOW,
                    SPEC,
                    checker)))
        .isEqualTo(JobPostingErrors.SUSPENDED_LOCKED);
    assertThat(p.status()).isEqualTo(JobPostingStatus.SUSPENDED);

    assertThat(p.reinstate(ADMIN, NOW).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(JobPostingStatus.ACTIVE);
    assertThat(p.pullDomainEvents()).first().isInstanceOf(JobPostingEvent.Published.class);

    assertThat(code(p.remove(ADMIN, "spam", NOW))).isEqualTo(JobPostingErrors.INVALID_TRANSITION);
    p.suspend(ADMIN, "POLICY_VIOLATION", null, NOW);
    p.pullDomainEvents();
    assertThat(p.remove(ADMIN, "spam", NOW).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(JobPostingStatus.ARCHIVED);
    assertThat(p.pullDomainEvents()).first().isInstanceOf(JobPostingEvent.Archived.class);
  }

  @Test
  @DisplayName(
      "T-BC07-U18 U19 ARCHIVED accepts nothing; the history only grows with contiguous sequences")
  void archivedAndHistory() {
    JobPosting p = active();
    p.pause(EMPLOYER, NOW);
    p.resume(EMPLOYER, NOW, TODAY, SPEC);
    p.pause(EMPLOYER, NOW);
    p.archive(EMPLOYER, NOW);
    List<StatusHistoryEntry> history = p.statusHistory();
    assertThat(history).hasSize(6);
    for (int i = 0; i < history.size(); i++) {
      assertThat(history.get(i).sequence()).isEqualTo(i + 1);
    }
    assertThat(code(p.publish(EMPLOYER, NOW, TODAY, SPEC, checker)))
        .isEqualTo(JobPostingErrors.INVALID_TRANSITION);
    assertThat(code(p.pause(EMPLOYER, NOW))).isEqualTo(JobPostingErrors.INVALID_TRANSITION);
    assertThat(code(p.resume(EMPLOYER, NOW, TODAY, SPEC)))
        .isEqualTo(JobPostingErrors.INVALID_TRANSITION);
    assertThat(p.statusHistory()).hasSize(6);
  }

  @Test
  @DisplayName("T-BC07-U23 a missing contract type is a validation failure naming the field")
  void createValidation() {
    Result<JobPosting> r =
        new JobPostingFactory()
            .createDraft(
                JobPostingId.newId(UUID::randomUUID),
                OWNER,
                details("A", null, TODAY.plusDays(30), "AL_BIREH"),
                EMPLOYER,
                NOW,
                checker);
    assertThat(code(r)).isEqualTo(JobPostingErrors.VALIDATION_FAILED);
    assertThat(r.error().message()).startsWith("contractType");
  }

  @Test
  @DisplayName("T-BC07-U26 an employer other than the owner does not own the posting")
  void ownership() {
    JobPosting p = draft();
    assertThat(p.isOwnedBy(OWNER)).isTrue();
    assertThat(p.isOwnedBy(new EmployerId(UUID.randomUUID()))).isFalse();
  }

  @Test
  @DisplayName("T-BC07-U27 pauseBySystem pauses ACTIVE once and is a no-op on PAUSED")
  void pauseBySystem() {
    JobPosting p = active();
    assertThat(p.pauseBySystem("EMPLOYER_DEACTIVATED", NOW).isSuccess()).isTrue();
    assertThat(p.status()).isEqualTo(JobPostingStatus.PAUSED);
    assertThat(p.pullDomainEvents()).hasSize(1).first().isInstanceOf(JobPostingEvent.Paused.class);
    int history = p.statusHistory().size();
    assertThat(p.pauseBySystem("EMPLOYER_DEACTIVATED", NOW).isSuccess()).isTrue();
    assertThat(p.statusHistory()).hasSize(history);
    assertThat(p.pullDomainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC07-U28 flagging the same retired code twice keeps it once and keeps the skill")
  void flagRetired() {
    JobPosting p = active();
    Set<RetiredCodeFlag> flag =
        Set.of(
            new RetiredCodeFlag(
                CodeType.SKILL,
                "S-1",
                new org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion(7)));
    assertThat(p.flagRetiredCodes(flag)).isTrue();
    assertThat(p.flagRetiredCodes(flag)).isFalse();
    assertThat(p.flaggedCodes()).hasSize(1);
    assertThat(p.skillCodes()).extracting(SkillCode::value).contains("S-1");
  }

  @Test
  @DisplayName("T-BC07-U30 an edit that leaves an ACTIVE posting non-compliant is refused")
  void editNonCompliant() {
    JobPosting p = active();
    Result<List<String>> r =
        p.edit(
            details("Accountant", ContractType.FULL_TIME, TODAY, "AL_BIREH"),
            EMPLOYER,
            NOW,
            SPEC,
            checker);
    assertThat(code(r)).isEqualTo(JobPostingErrors.SCHEMA_ORG_NONCOMPLIANT);
  }

  @Test
  @DisplayName("T-BC07-U31 the contract type and Schema.org employment type mapping")
  void employmentTypes() {
    assertThat(EmploymentTypeMapping.toSchemaOrg(ContractType.TRAINING)).isEqualTo("INTERN");
    assertThat(EmploymentTypeMapping.toSchemaOrg(ContractType.PROJECT_BASED))
        .isEqualTo("CONTRACTOR");
    assertThat(EmploymentTypeMapping.fromSchemaOrg("INTERN")).contains(ContractType.TRAINING);
    assertThat(EmploymentTypeMapping.fromSchemaOrg("CONTRACTOR"))
        .contains(ContractType.PROJECT_BASED);
    assertThat(EmploymentTypeMapping.fromSchemaOrg("TEMPORARY")).isEmpty();
  }

  @Test
  @DisplayName("T-BC07-U34 editing only the locality reports the changed field location")
  void changedFields() {
    JobPosting p = active();
    Result<List<String>> r =
        p.edit(
            details("Accountant", ContractType.FULL_TIME, p.deadline().date(), "DURA"),
            EMPLOYER,
            NOW,
            SPEC,
            checker);
    assertThat(r.isSuccess()).as("edit: %s", r).isTrue();
    assertThat(r.value()).containsExactly("location");
    var event = (JobPostingEvent.Updated) p.pullDomainEvents().get(0);
    assertThat(event.changedFields()).containsExactly("location");
  }
}
