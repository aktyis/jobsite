package org.jobsite.taxonomy.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.service.ChangeProposer;
import org.jobsite.taxonomy.domain.service.CsvImportPlanner;
import org.jobsite.taxonomy.domain.service.ReleaseApplier;

/** Wiring of the BC-02 command handlers over {@link AppFakes}. */
abstract class HandlerTestSupport {

  static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
  static final UserAccountId ADMIN_ID =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-0000000000a1"));

  final AppFakes.Skills skills = new AppFakes.Skills();
  final AppFakes.Occupations occupations = new AppFakes.Occupations();
  final AppFakes.Programs programs = new AppFakes.Programs();
  final AppFakes.Lists lists = new AppFakes.Lists();
  final AppFakes.ChangeSets changeSets = new AppFakes.ChangeSets();
  final AppFakes.Releases releases = new AppFakes.Releases();
  final AppFakes.Events events = new AppFakes.Events();
  final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  final AtomicLong sequence = new AtomicLong(1);
  final IdGenerator ids = () -> new UUID(0x1000L, sequence.getAndIncrement());

  final Drafting drafting = new Drafting(changeSets, clock, ids);
  final ChangeProposer proposer = new ChangeProposer(skills, occupations, programs, lists);

  static Actor admin() {
    return Actor.user(ADMIN_ID, java.util.Set.of(Role.ADMIN), true);
  }

  static Actor jobSeeker() {
    return Actor.user(ADMIN_ID, java.util.Set.of(Role.JOB_SEEKER), true);
  }

  PublishTaxonomyReleaseHandler publishHandler() {
    return new PublishTaxonomyReleaseHandler(
        drafting,
        skills,
        occupations,
        programs,
        lists,
        changeSets,
        releases,
        new ReleaseApplier(skills, occupations, programs, lists),
        clock,
        events);
  }

  ImportTaxonomyCsvHandler importHandler() {
    return new ImportTaxonomyCsvHandler(
        drafting,
        changeSets,
        new CsvImportPlanner(proposer, skills, occupations, programs, lists),
        clock,
        ids);
  }

  WithdrawProposalHandler withdrawHandler() {
    return new WithdrawProposalHandler(drafting, changeSets);
  }

  ProposeAddSkillHandler addSkillHandler() {
    return new ProposeAddSkillHandler(drafting, proposer);
  }

  /** An OPEN change set holding one "add skill" proposal per code, stored in the fake. */
  TaxonomyChangeSet draftWithSkills(String... codes) {
    TaxonomyChangeSet cs = TaxonomyChangeSet.open(ChangeSetId.newId(ids), NOW);
    for (String code : codes) {
      var proposal =
          proposer
              .addSkill(code, "م", "Skill " + code, SkillType.HARD, List.of(), null, List.of())
              .value();
      assertThat(cs.propose(ProposedChangeId.newId(ids), proposal, ADMIN_ID, NOW).isSuccess())
          .isTrue();
    }
    changeSets.stored = cs;
    return cs;
  }

  static void assertFailure(Result<?> r, String code) {
    assertThat(r.isFailure()).as("expected failure %s", code).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }
}
