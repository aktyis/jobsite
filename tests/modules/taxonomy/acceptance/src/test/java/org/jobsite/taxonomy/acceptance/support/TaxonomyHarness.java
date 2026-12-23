package org.jobsite.taxonomy.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.RecordingEventPublisher;
import org.jobsite.buildingblocks.testing.SequentialIdGenerator;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.taxonomy.application.TaxonomyApplicationModule;
import org.jobsite.taxonomy.application.TaxonomyDependencies;
import org.jobsite.taxonomy.application.command.ImportReport;
import org.jobsite.taxonomy.application.command.ImportTaxonomyCsvCommand;
import org.jobsite.taxonomy.application.command.ProposeAddOccupationCommand;
import org.jobsite.taxonomy.application.command.ProposeAddReferenceItemCommand;
import org.jobsite.taxonomy.application.command.ProposeAddSkillCommand;
import org.jobsite.taxonomy.application.command.ProposeAddTrainingProgramCommand;
import org.jobsite.taxonomy.application.command.PublishTaxonomyReleaseCommand;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.api.TaxonomyAdministration;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/**
 * BC-02 assembled for acceptance tests exactly as Foundations §5.6 / §10.3 prescribe: {@code
 * TaxonomyApplicationModule.handlers(new TaxonomyDependencies(...))} on an {@link InMemoryBus},
 * repositories replaced by the in-memory fakes of this package, {@link MutableClock}, {@link
 * SequentialIdGenerator} and {@link RecordingEventPublisher}. Reads go through the module's own
 * {@link TaxonomyReader} and {@link TaxonomyAdministration} built over the same dependencies.
 *
 * <p>Every helper only sends public commands; no aggregate is constructed by a test.
 */
public final class TaxonomyHarness {

  /** Fixed start instant of the clock. */
  public static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");

  /** The administrator used by default (ADMIN, MFA verified). */
  public static final Actor ADMIN = TestActors.admin(true);

  /** A second administrator account. */
  public static final UserAccountId OTHER_ADMIN_ACCOUNT =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-00000000ad02"));

  /** A job seeker (not allowed to curate). */
  public static final Actor JOB_SEEKER =
      TestActors.jobSeeker(
          new UserAccountId(UUID.fromString("00000000-0000-4000-a000-000000005e01")));

  public final MutableClock clock = new MutableClock(T0);
  public final SequentialIdGenerator ids = new SequentialIdGenerator();
  public final RecordingEventPublisher events = new RecordingEventPublisher();

  public final InMemorySkillRepository skills = new InMemorySkillRepository();
  public final InMemoryOccupationRepository occupations = new InMemoryOccupationRepository();
  public final InMemoryTrainingProgramRepository trainingPrograms =
      new InMemoryTrainingProgramRepository();
  public final InMemoryReferenceListRepository referenceLists =
      new InMemoryReferenceListRepository();
  public final InMemoryTaxonomyChangeSetRepository changeSets =
      new InMemoryTaxonomyChangeSetRepository();
  public final InMemoryTaxonomyReleaseRepository releases = new InMemoryTaxonomyReleaseRepository();

  public final TaxonomyDependencies deps =
      new TaxonomyDependencies(
          skills,
          occupations,
          trainingPrograms,
          referenceLists,
          changeSets,
          releases,
          clock,
          ids,
          events);

  public final InMemoryBus bus = InMemoryBus.of(TaxonomyApplicationModule.handlers(deps));
  public final TaxonomyReader reader = TaxonomyApplicationModule.reader(deps);
  public final TaxonomyAdministration administration =
      TaxonomyApplicationModule.administration(bus, bus);

  // ------------------------------------------------------------------ propose helpers

  public Result<ProposedChangeId> proposeSkill(
      String code, String labelAr, String labelEn, TermView... synonyms) {
    return bus.send(
        new ProposeAddSkillCommand(
            code, labelAr, labelEn, SkillType.HARD, List.of(synonyms), null, ADMIN));
  }

  public Result<ProposedChangeId> proposeOccupation(
      String code, String labelAr, String labelEn, String parentCode) {
    return bus.send(
        new ProposeAddOccupationCommand(code, labelAr, labelEn, parentCode, null, ADMIN));
  }

  public Result<ProposedChangeId> proposeTrainingProgram(
      String code, String labelAr, String labelEn, String provider) {
    return bus.send(new ProposeAddTrainingProgramCommand(code, labelAr, labelEn, provider, ADMIN));
  }

  public Result<ProposedChangeId> proposeReferenceItem(
      ReferenceListKey key,
      String code,
      String labelAr,
      String labelEn,
      int order,
      Map<String, String> attributes) {
    return bus.send(
        new ProposeAddReferenceItemCommand(key, code, labelAr, labelEn, order, attributes, ADMIN));
  }

  public Result<ImportReport> importCsv(
      TaxonomyItemType type, ReferenceListKey key, String csv, Actor actor) {
    return bus.send(
        new ImportTaxonomyCsvCommand(
            type, key, new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), actor));
  }

  public Result<TaxonomyVersion> publish() {
    return bus.send(new PublishTaxonomyReleaseCommand(ADMIN));
  }

  // ------------------------------------------------------------------ seeding through commands

  /** Proposes a skill and asserts success (seed step). */
  public ProposedChangeId givenProposedSkill(
      String code, String labelAr, String labelEn, TermView... synonyms) {
    Result<ProposedChangeId> r = proposeSkill(code, labelAr, labelEn, synonyms);
    assertThat(r.isSuccess()).as("seed: propose skill %s -> %s", code, describe(r)).isTrue();
    return r.value();
  }

  /** Publishes the open change set and asserts success (seed step). */
  public TaxonomyVersion givenPublished() {
    Result<TaxonomyVersion> r = publish();
    assertThat(r.isSuccess()).as("seed: publish -> %s", describe(r)).isTrue();
    return r.value();
  }

  /** Publishes one release adding one throw-away skill; returns its version (seed step). */
  public TaxonomyVersion givenReleaseWithSkill(String code) {
    givenProposedSkill(code, "مهارة " + code, "Skill " + code);
    return givenPublished();
  }

  /** Publishes releases until the current version is {@code version} (seed step). */
  public void givenCurrentVersion(long version) {
    long current = releases.latestVersion().map(TaxonomyVersion::value).orElse(0L);
    for (long v = current + 1; v <= version; v++) {
      assertThat(givenReleaseWithSkill("seed-" + v).value()).isEqualTo(v);
    }
  }

  // ------------------------------------------------------------------ small helpers

  public static TermView ar(String term) {
    return new TermView(Language.AR, term);
  }

  public static TermView en(String term) {
    return new TermView(Language.EN, term);
  }

  public static SkillCode skill(String code) {
    return new SkillCode(code);
  }

  /** "Success(value)" or "Failure(CODE)" for assertion messages. */
  public static String describe(Result<?> result) {
    return result.isSuccess()
        ? "Success(" + result.value() + ")"
        : "Failure(" + result.error().code() + ": " + result.error().message() + ")";
  }
}
