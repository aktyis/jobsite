package org.jobsite.taxonomy.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ProposalData;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.ReferenceCode;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.TrainingProgram;
import org.jobsite.taxonomy.domain.service.ChangeProposer;
import org.jobsite.taxonomy.domain.service.CsvImportPlan;
import org.jobsite.taxonomy.domain.service.CsvImportPlanner;
import org.jobsite.taxonomy.domain.service.ReleaseApplier;
import org.jobsite.taxonomy.domain.service.ReplacementSpecification;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** T-BC02-U21, T-BC02-U22 (G-W1; INV-BC02-04, AC-BC02-20, AC-BC02-21), builder TDD. */
@Tag("BC-02")
class RetiredItemDomainTest {

  private static final TaxonomyVersion V1 = new TaxonomyVersion(1);
  private static final TaxonomyVersion V2 = new TaxonomyVersion(2);
  private static final ReferenceListKey EDU = ReferenceListKey.EDUCATION_LEVEL;
  private static final ReferenceListKey GOV = ReferenceListKey.GOVERNORATE;
  private static final String SKILL_HEADER =
      "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref\n";

  private final Fakes.Skills skills = new Fakes.Skills();
  private final Fakes.Occupations occupations = new Fakes.Occupations();
  private final Fakes.Programs programs = new Fakes.Programs();
  private final Fakes.Lists lists = new Fakes.Lists();
  private final ChangeProposer proposer = new ChangeProposer(skills, occupations, programs, lists);

  private static LocalizedText label(String en) {
    return new LocalizedText("م", en);
  }

  private static LocalizedTerm en(String term) {
    return new LocalizedTerm(Language.EN, term);
  }

  private static void failsWith(Result<?> r, String code) {
    assertThat(r.isFailure()).as("expected %s", code).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }

  private static void succeeds(Result<?> r) {
    assertThat(r.isSuccess()).as("expected success, got %s", r).isTrue();
  }

  private Skill retiredSkill(String code) {
    Skill s =
        Skill.add(new SkillCode(code), label(code), SkillType.HARD, List.of(en("weld")), null, V1);
    succeeds(s.retire(null, V1));
    skills.save(s);
    return s;
  }

  private Skill activeSkill(String code) {
    Skill s = Skill.add(new SkillCode(code), label(code), SkillType.HARD, List.of(), null, V1);
    skills.save(s);
    return s;
  }

  /** EDUCATION_LEVEL: DIPLOMA (RETIRED, order 1), BACHELOR (2), MASTER (3). */
  private ReferenceList educationLevels() {
    ReferenceList edu = ReferenceList.empty(EDU);
    succeeds(edu.addItem(new ReferenceCode("DIPLOMA"), label("Diploma"), 1, Map.of(), V1));
    succeeds(edu.addItem(new ReferenceCode("BACHELOR"), label("Bachelor"), 2, Map.of(), V1));
    succeeds(edu.addItem(new ReferenceCode("MASTER"), label("Master"), 3, Map.of(), V1));
    succeeds(edu.retireItem(new ReferenceCode("DIPLOMA"), V1));
    lists.save(edu);
    return edu;
  }

  /** GOVERNORATE: PS-GZA (RETIRED, region GAZA). */
  private ReferenceList governorates() {
    ReferenceList gov = ReferenceList.empty(GOV);
    succeeds(
        gov.addItem(new ReferenceCode("PS-GZA"), label("Gaza"), 13, Map.of("region", "GAZA"), V1));
    succeeds(gov.retireItem(new ReferenceCode("PS-GZA"), V1));
    lists.save(gov);
    return gov;
  }

  private CsvImportPlan plan(TaxonomyItemType type, ReferenceListKey key, String csv) {
    return new CsvImportPlanner(proposer, skills, occupations, programs, lists)
        .plan(type, key, new TaxonomyCsvParser().parse(new StringReader(csv)).value(), List.of());
  }

  // ------------------------------------------------------------------ U21: aggregates

  @Test
  @DisplayName("T-BC02-U21 a RETIRED skill refuses rename and synonym change; state unchanged")
  void retiredSkillAggregateIsFinal() {
    Skill s = retiredSkill("S9");

    failsWith(s.canChange(), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(s.rename(label("New"), V2), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(s.changeSynonyms(List.of(en("other")), V2), TaxonomyErrors.ITEM_ALREADY_RETIRED);

    assertThat(s.label()).isEqualTo(label("S9"));
    assertThat(s.synonyms()).containsExactly(en("weld"));
    assertThat(s.lastChangedInVersion()).isEqualTo(V1);
  }

  @Test
  @DisplayName("T-BC02-U21 an ACTIVE skill can still be renamed and change synonyms")
  void activeSkillAggregateChanges() {
    Skill s = activeSkill("S1");

    succeeds(s.canChange());
    succeeds(s.rename(label("New"), V2));
    succeeds(s.changeSynonyms(List.of(en("other")), V2));

    assertThat(s.label()).isEqualTo(label("New"));
    assertThat(s.synonyms()).containsExactly(en("other"));
    assertThat(s.lastChangedInVersion()).isEqualTo(V2);
  }

  @Test
  @DisplayName("T-BC02-U21 a RETIRED occupation or training program refuses rename")
  void retiredOccupationAndProgramAreFinal() {
    Occupation o = Occupation.add(new OccupationCode("O9"), label("O9"), null, null, V1);
    succeeds(o.retire(null, V1));
    TrainingProgram t = TrainingProgram.add(new TrainingProgramCode("T9"), label("T9"), null, V1);
    succeeds(t.retire(null, V1));

    failsWith(o.rename(label("New"), V2), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(t.rename(label("New"), V2), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    assertThat(o.label()).isEqualTo(label("O9"));
    assertThat(t.label()).isEqualTo(label("T9"));
  }

  @Test
  @DisplayName(
      "T-BC02-U21 a RETIRED reference item refuses rename, reorder and attribute change; state unchanged")
  void retiredReferenceItemAggregateIsFinal() {
    ReferenceList edu = educationLevels();
    ReferenceList gov = governorates();
    ReferenceCode diploma = new ReferenceCode("DIPLOMA");
    ReferenceCode gaza = new ReferenceCode("PS-GZA");

    failsWith(edu.renameItem(diploma, label("Other")), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(edu.canChange(diploma, 9, null), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(edu.changeItem(diploma, 9, null), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(
        gov.changeItem(gaza, null, Map.of("region", "WEST_BANK")),
        TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(edu.canRename(diploma), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(edu.canRename(new ReferenceCode("NOPE")), TaxonomyErrors.ITEM_NOT_FOUND);

    var d = edu.item(diploma).orElseThrow();
    assertThat(d.order()).isEqualTo(1);
    assertThat(d.label()).isEqualTo(label("Diploma"));
    assertThat(gov.item(gaza).orElseThrow().attributes()).containsEntry("region", "GAZA");

    succeeds(edu.canRename(new ReferenceCode("BACHELOR")));
    succeeds(edu.renameItem(new ReferenceCode("BACHELOR"), label("BSc")));
    succeeds(edu.changeItem(new ReferenceCode("MASTER"), 7, null));
  }

  // ------------------------------------------------------------------ U21: proposer and CSV

  @Test
  @DisplayName(
      "T-BC02-U21 proposing rename / synonym change / reorder / attribute change of a RETIRED item fails TAXONOMY_ITEM_ALREADY_RETIRED")
  void proposerRejectsRetired() {
    retiredSkill("S9");
    Occupation o = Occupation.add(new OccupationCode("O9"), label("O9"), null, null, V1);
    succeeds(o.retire(null, V1));
    occupations.save(o);
    TrainingProgram t = TrainingProgram.add(new TrainingProgramCode("T9"), label("T9"), null, V1);
    succeeds(t.retire(null, V1));
    programs.save(t);
    educationLevels();
    governorates();

    failsWith(
        proposer.rename(TaxonomyItemType.SKILL, "S9", "ج", "New", List.of()),
        TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(
        proposer.rename(TaxonomyItemType.OCCUPATION, "O9", "ج", "New", List.of()),
        TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(
        proposer.rename(TaxonomyItemType.TRAINING_PROGRAM, "T9", "ج", "New", List.of()),
        TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(
        proposer.rename(
            TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:DIPLOMA", "ج", "New", List.of()),
        TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(
        proposer.changeSynonyms(new SkillCode("S9"), List.of(en("welding work")), List.of()),
        TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(
        proposer.changeReferenceItem(EDU, "DIPLOMA", 9, null, List.of()),
        TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(
        proposer.changeReferenceItem(GOV, "PS-GZA", null, Map.of("region", "WEST_BANK"), List.of()),
        TaxonomyErrors.ITEM_ALREADY_RETIRED);

    failsWith(
        proposer.rename(TaxonomyItemType.SKILL, "nope", "ج", "New", List.of()),
        TaxonomyErrors.ITEM_NOT_FOUND);
    failsWith(
        proposer.rename(
            TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:NOPE", "ج", "N", List.of()),
        TaxonomyErrors.ITEM_NOT_FOUND);
    succeeds(
        proposer.rename(
            TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:BACHELOR", "ج", "B", List.of()));
    succeeds(proposer.changeReferenceItem(EDU, "MASTER", 9, null, List.of()));
  }

  @Test
  @DisplayName(
      "T-BC02-U21 a CSV row renaming or changing synonyms of a RETIRED skill is a row error TAXONOMY_ITEM_ALREADY_RETIRED; nothing proposed; an unchanged row is fine")
  void csvSkillRowOnRetired() {
    retiredSkill("S9");
    activeSkill("S10");

    CsvImportPlan rename =
        plan(
            TaxonomyItemType.SKILL,
            null,
            SKILL_HEADER + "S10,م,Renamed,HARD,,,\nS9,م,New,HARD,,weld,\n");
    assertThat(rename.proposals()).isEmpty();
    assertThat(rename.errors())
        .singleElement()
        .satisfies(e -> {
          assertThat(e.row()).isEqualTo(2);
          assertThat(e.code()).isEqualTo("S9");
          assertThat(e.errorCode()).isEqualTo(TaxonomyErrors.ITEM_ALREADY_RETIRED);
        });

    CsvImportPlan both =
        plan(TaxonomyItemType.SKILL, null, SKILL_HEADER + "S9,م,New,HARD,,other,\n");
    assertThat(both.errors())
        .singleElement()
        .satisfies(e -> assertThat(e.errorCode()).isEqualTo(TaxonomyErrors.ITEM_ALREADY_RETIRED));

    CsvImportPlan synonyms =
        plan(TaxonomyItemType.SKILL, null, SKILL_HEADER + "S9,م,S9,HARD,,other,\n");
    assertThat(synonyms.errors())
        .singleElement()
        .satisfies(e -> assertThat(e.errorCode()).isEqualTo(TaxonomyErrors.ITEM_ALREADY_RETIRED));

    CsvImportPlan unchanged =
        plan(TaxonomyItemType.SKILL, null, SKILL_HEADER + "S9,م,S9,HARD,,weld,\n");
    assertThat(unchanged.errors()).isEmpty();
    assertThat(unchanged.proposals()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC02-U21 a reference CSV row renaming, reordering or changing attributes of a RETIRED item is a row error; an unchanged row is fine")
  void csvReferenceRowOnRetired() {
    educationLevels();
    governorates();
    String header = "code,label_ar,label_en,order\n";

    for (String row :
        List.of("DIPLOMA,م,Other,1\n", "DIPLOMA,م,Diploma,9\n", "DIPLOMA,م,Other,9\n")) {
      CsvImportPlan p = plan(TaxonomyItemType.REFERENCE_ITEM, EDU, header + row);
      assertThat(p.proposals()).isEmpty();
      assertThat(p.errors())
          .singleElement()
          .satisfies(e -> {
            assertThat(e.code()).isEqualTo("DIPLOMA");
            assertThat(e.errorCode()).isEqualTo(TaxonomyErrors.ITEM_ALREADY_RETIRED);
          });
    }
    CsvImportPlan region =
        plan(
            TaxonomyItemType.REFERENCE_ITEM,
            GOV,
            "code,label_ar,label_en,order,region\nPS-GZA,م,Gaza,13,WEST_BANK\n");
    assertThat(region.errors())
        .singleElement()
        .satisfies(e -> assertThat(e.errorCode()).isEqualTo(TaxonomyErrors.ITEM_ALREADY_RETIRED));

    CsvImportPlan unchanged =
        plan(TaxonomyItemType.REFERENCE_ITEM, EDU, header + "DIPLOMA,م,Diploma,1\n");
    assertThat(unchanged.errors()).isEmpty();
    assertThat(unchanged.proposals()).isEmpty();

    CsvImportPlan active =
        plan(TaxonomyItemType.REFERENCE_ITEM, EDU, header + "MASTER,م,Master,1\n");
    assertThat(active.errors()).isEmpty();
    assertThat(active.proposals()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC02-U21 ReleaseApplier re-checks at publish: a rename / synonym change / reorder of an item RETIRED since proposal fails TAXONOMY_ITEM_ALREADY_RETIRED")
  void applierRejectsRetired() {
    retiredSkill("S9");
    educationLevels();
    ReleaseApplier applier = new ReleaseApplier(skills, occupations, programs, lists);

    List<Proposal> cases =
        List.of(
            new Proposal(TaxonomyItemType.SKILL, "S9", new ProposalData.RenameItem(label("New"))),
            new Proposal(
                TaxonomyItemType.SKILL,
                "S9",
                new ProposalData.ChangeSynonyms(java.util.Set.of(en("x")))),
            new Proposal(
                TaxonomyItemType.REFERENCE_ITEM,
                "EDUCATION_LEVEL:DIPLOMA",
                new ProposalData.RenameItem(label("New"))),
            new Proposal(
                TaxonomyItemType.REFERENCE_ITEM,
                "EDUCATION_LEVEL:DIPLOMA",
                new ProposalData.ChangeReferenceItem(9, null)));
    for (Proposal p : cases) {
      failsWith(applier.apply(changeSet(p), V2), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    }
  }

  private static TaxonomyChangeSet changeSet(Proposal p) {
    java.time.Instant now = java.time.Instant.parse("2026-12-10T10:00:00Z");
    UserAccountId admin =
        new UserAccountId(UUID.fromString("00000000-0000-4000-a000-000000000001"));
    TaxonomyChangeSet cs = TaxonomyChangeSet.open(new ChangeSetId(UUID.randomUUID()), now);
    succeeds(cs.propose(new ProposedChangeId(UUID.randomUUID()), p, admin, now));
    return cs;
  }

  // ------------------------------------------------------------------ U22

  @Test
  @DisplayName(
      "T-BC02-U22 retiring a reference item with any non-blank replacedBy fails TAXONOMY_REPLACEMENT_INVALID; null / blank succeeds")
  void referenceRetireRejectsReplacedBy() {
    educationLevels();

    for (String replacedBy : List.of("MASTER", "EDUCATION_LEVEL:MASTER", "UNKNOWN", "BACHELOR")) {
      failsWith(
          proposer.retire(
              TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:BACHELOR", replacedBy, List.of()),
          TaxonomyErrors.REPLACEMENT_INVALID);
    }
    for (String none : new String[] {null, "", "  "}) {
      Result<Proposal> ok =
          proposer.retire(
              TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:BACHELOR", none, List.of());
      succeeds(ok);
      assertThat(((ProposalData.RetireItem) ok.value().data()).replacedBy()).isNull();
    }
  }

  @Test
  @DisplayName(
      "T-BC02-U22 ReplacementSpecification: REFERENCE_ITEM with a replacement fails even when it is ACTIVE; other types unchanged")
  void replacementSpecificationForReferenceItems() {
    educationLevels();
    activeSkill("S1");
    activeSkill("S2");
    ReplacementSpecification spec = new ReplacementSpecification();
    var lookup =
        (org.jobsite.taxonomy.domain.port.ItemLookup)
            (type, code) ->
                java.util.Optional.of(org.jobsite.taxonomy.domain.model.TaxonomyItemStatus.ACTIVE);

    failsWith(
        spec.isSatisfiedBy(
            TaxonomyItemType.REFERENCE_ITEM,
            "EDUCATION_LEVEL:BACHELOR",
            "EDUCATION_LEVEL:MASTER",
            lookup),
        TaxonomyErrors.REPLACEMENT_INVALID);
    succeeds(
        spec.isSatisfiedBy(
            TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:BACHELOR", null, lookup));
    succeeds(spec.isSatisfiedBy(TaxonomyItemType.SKILL, "S1", "S2", lookup));
  }
}
