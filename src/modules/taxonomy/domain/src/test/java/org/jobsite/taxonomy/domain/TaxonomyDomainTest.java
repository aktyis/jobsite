package org.jobsite.taxonomy.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.ChangeSetStatus;
import org.jobsite.taxonomy.domain.model.ChangeType;
import org.jobsite.taxonomy.domain.model.Labels;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.ReferenceCode;
import org.jobsite.taxonomy.domain.model.ReferenceItemRef;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.ReleaseChange;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.policy.CuratorPolicy;
import org.jobsite.taxonomy.domain.policy.ReleaseVersionPolicy;
import org.jobsite.taxonomy.domain.port.OccupationGraph;
import org.jobsite.taxonomy.domain.service.ChangeProposer;
import org.jobsite.taxonomy.domain.service.CsvDocument;
import org.jobsite.taxonomy.domain.service.CsvImportPlan;
import org.jobsite.taxonomy.domain.service.CsvImportPlanner;
import org.jobsite.taxonomy.domain.service.OccupationHierarchySpecification;
import org.jobsite.taxonomy.domain.service.ReleaseApplier;
import org.jobsite.taxonomy.domain.service.ReleasePlan;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvParser;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvWriter;
import org.jobsite.taxonomy.domain.service.TaxonomyReleaseFactory;
import org.jobsite.taxonomy.domain.service.TermNormalizer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BC-02 §13.1 domain unit tests (builder TDD). */
@Tag("BC-02")
class TaxonomyDomainTest {

  private static final TaxonomyVersion V1 = new TaxonomyVersion(1);
  private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
  private static final UserAccountId ADMIN =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-000000000001"));

  private final Fakes.Skills skills = new Fakes.Skills();
  private final Fakes.Occupations occupations = new Fakes.Occupations();
  private final Fakes.Programs programs = new Fakes.Programs();
  private final Fakes.Lists lists = new Fakes.Lists();
  private final ChangeProposer proposer = new ChangeProposer(skills, occupations, programs, lists);

  private static LocalizedText label(String ar, String en) {
    return new LocalizedText(ar, en);
  }

  private static LocalizedTerm en(String term) {
    return new LocalizedTerm(Language.EN, term);
  }

  private Skill publishedSkill(String code, LocalizedTerm... synonyms) {
    Skill s =
        Skill.add(
            new SkillCode(code), label("م", "S"), SkillType.HARD, List.of(synonyms), null, V1);
    skills.save(s);
    return s;
  }

  private static void failsWith(Result<?> r, String code) {
    assertThat(r.isFailure()).as("expected %s", code).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }

  @Test
  @DisplayName("T-BC02-U01 a blank label fails TAXONOMY_LABEL_REQUIRED; over 200 chars too")
  void u01() {
    failsWith(Labels.of("", "Welding"), TaxonomyErrors.LABEL_REQUIRED);
    failsWith(Labels.of("ل", "x".repeat(201)), TaxonomyErrors.LABEL_REQUIRED);
    assertThat(Labels.of(" لحام ", "Welding").value()).isEqualTo(label("لحام", "Welding"));
  }

  @Test
  @DisplayName("T-BC02-U02 K-11 codes: invalid ×3, valid ×3")
  void u02() {
    for (String bad : List.of("bad code!", "-x", "a".repeat(65))) {
      failsWith(
          proposer.addSkill(bad, "ل", "W", SkillType.HARD, List.of(), null, List.of()),
          TaxonomyErrors.INVALID_CODE);
      failsWith(ReferenceCode.of(bad), TaxonomyErrors.INVALID_CODE);
    }
    for (String ok : List.of("esco/S1.2.3", "isco:7212", "A-1_b")) {
      assertThat(
              proposer
                  .addSkill(ok, "ل", "W", SkillType.HARD, List.of(), null, List.of())
                  .isSuccess())
          .isTrue();
    }
  }

  @Test
  @DisplayName("T-BC02-U03 Arabic variants and spaces normalize to the same term")
  void u03() {
    TermNormalizer n = new TermNormalizer();
    assertThat(n.normalize("إدارة  المشاريع", Language.AR))
        .isEqualTo(n.normalize("اداره المشاريع", Language.AR));
    assertThat(n.normalize("  Excel  Sheet ", Language.EN)).isEqualTo("excel sheet");
    assertThat(n.normalize("مُدَرِّســـى", Language.AR)).isEqualTo("مدرسي");
    assertThat(n.normalize(null, Language.AR)).isNull();
  }

  @Test
  @DisplayName("T-BC02-U04/U05 a synonym of an ACTIVE skill conflicts; of a RETIRED one not")
  void u04u05() {
    Skill a = publishedSkill("A", en("excel"));
    failsWith(
        proposer.addSkill("B", "ب", "B", SkillType.HARD, List.of(en("Excel ")), null, List.of()),
        TaxonomyErrors.SYNONYM_CONFLICT);
    a.retire(null, new TaxonomyVersion(2));
    assertThat(
            proposer
                .addSkill("B", "ب", "B", SkillType.HARD, List.of(en("excel")), null, List.of())
                .isSuccess())
        .isTrue();
  }

  @Test
  @DisplayName(
      "INV-03 a draft that replaces or retires the owner frees the synonym; a draft claim conflicts")
  void synonymsAndDraft() {
    publishedSkill("A", en("excel"));
    Proposal retireA = proposer.retire(TaxonomyItemType.SKILL, "A", null, List.of()).value();
    assertThat(
            proposer
                .addSkill("B", "ب", "B", null, List.of(en("excel")), null, List.of(retireA))
                .isSuccess())
        .isTrue();
    Proposal addC =
        proposer.addSkill("C", "ج", "C", null, List.of(en("word")), null, List.of()).value();
    failsWith(
        proposer.addSkill("D", "د", "D", null, List.of(en("WORD")), null, List.of(addC)),
        TaxonomyErrors.SYNONYM_CONFLICT);
  }

  @Test
  @DisplayName("T-BC02-U06/U07/U08 replacement self / RETIRED invalid; retire twice fails")
  void u06u07u08() {
    publishedSkill("S1");
    Skill s2 = publishedSkill("S2");
    failsWith(
        proposer.retire(TaxonomyItemType.SKILL, "S1", "S1", List.of()),
        TaxonomyErrors.REPLACEMENT_INVALID);
    s2.retire(null, V1);
    failsWith(
        proposer.retire(TaxonomyItemType.SKILL, "S1", "S2", List.of()),
        TaxonomyErrors.REPLACEMENT_INVALID);
    failsWith(
        proposer.retire(TaxonomyItemType.SKILL, "S2", null, List.of()),
        TaxonomyErrors.ITEM_ALREADY_RETIRED);
    failsWith(s2.retire(null, V1), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    Skill s3 = publishedSkill("S3");
    failsWith(s3.retire(s3.code(), V1), TaxonomyErrors.REPLACEMENT_INVALID);
    failsWith(
        proposer.retire(TaxonomyItemType.SKILL, "nope", null, List.of()),
        TaxonomyErrors.ITEM_NOT_FOUND);
  }

  @Test
  @DisplayName("T-BC02-U09/U10 hierarchy: cycle, missing parent, parent in draft")
  void u09u10() {
    OccupationCode a = new OccupationCode("A");
    OccupationCode b = new OccupationCode("B");
    OccupationGraph graph =
        new OccupationGraph() {
          @Override
          public boolean exists(OccupationCode code) {
            return code.equals(a) || code.equals(b);
          }

          @Override
          public Optional<OccupationCode> parentOf(OccupationCode code) {
            return code.equals(b) ? Optional.of(a) : Optional.empty();
          }
        };
    OccupationHierarchySpecification spec = new OccupationHierarchySpecification();
    failsWith(spec.isSatisfiedBy(a, b, graph), TaxonomyErrors.HIERARCHY_CYCLE);
    failsWith(spec.isSatisfiedBy(a, a, graph), TaxonomyErrors.HIERARCHY_CYCLE);
    assertThat(spec.isSatisfiedBy(new OccupationCode("C"), b, graph).isSuccess()).isTrue();
    assertThat(spec.isSatisfiedBy(a, null, graph).isSuccess()).isTrue();

    failsWith(
        proposer.addOccupation("C", "ج", "C", "P", null, List.of()),
        TaxonomyErrors.PARENT_NOT_FOUND);
    Proposal p = proposer.addOccupation("P", "ب", "P", null, null, List.of()).value();
    assertThat(proposer.addOccupation("C", "ج", "C", "P", null, List.of(p)).isSuccess()).isTrue();
    failsWith(
        proposer.addOccupation("C", "ج", "C", "bad code!", null, List.of()),
        TaxonomyErrors.INVALID_CODE);
  }

  @Test
  @DisplayName("T-BC02-U11/U12/U20 ordered list orders, duplicate codes, undeclared attributes")
  void u11u12u20() {
    ReferenceList levels = ReferenceList.empty(ReferenceListKey.LANGUAGE_LEVEL);
    String[] codes = {"BASIC", "INTERMEDIATE", "ADVANCED", "FLUENT", "NATIVE"};
    for (int i = 0; i < codes.length; i++) {
      assertThat(
              levels
                  .addItem(new ReferenceCode(codes[i]), label("م", codes[i]), i + 1, Map.of(), V1)
                  .isSuccess())
          .isTrue();
    }
    failsWith(levels.canAdd(new ReferenceCode("C2"), 3, Map.of()), TaxonomyErrors.ORDER_INVALID);
    failsWith(
        levels.canAdd(new ReferenceCode("FLUENT"), 9, Map.of()),
        TaxonomyErrors.CODE_ALREADY_EXISTS);
    failsWith(
        levels.canAdd(new ReferenceCode("C3"), 9, Map.of("region", "GAZA")),
        TaxonomyErrors.ATTRIBUTE_INVALID);
    failsWith(levels.canAdd(new ReferenceCode("C4"), -1, Map.of()), TaxonomyErrors.ORDER_INVALID);
    failsWith(
        levels.changeItem(new ReferenceCode("NATIVE"), 1, null), TaxonomyErrors.ORDER_INVALID);
    assertThat(levels.retireItem(new ReferenceCode("BASIC"), V1).isSuccess()).isTrue();
    failsWith(
        levels.retireItem(new ReferenceCode("BASIC"), V1), TaxonomyErrors.ITEM_ALREADY_RETIRED);
    assertThat(levels.canAdd(new ReferenceCode("A0"), 1, Map.of()).isSuccess())
        .as("retired order is free")
        .isTrue();
    failsWith(
        levels.renameItem(new ReferenceCode("XX"), label("ا", "b")), TaxonomyErrors.ITEM_NOT_FOUND);
    failsWith(levels.canChange(new ReferenceCode("XX"), 1, null), TaxonomyErrors.ITEM_NOT_FOUND);

    ReferenceList industry = ReferenceList.empty(ReferenceListKey.INDUSTRY);
    industry.addItem(new ReferenceCode("I1"), label("ا", "A"), 1, Map.of(), V1);
    failsWith(
        industry.canAdd(new ReferenceCode("I1"), 2, Map.of()), TaxonomyErrors.CODE_ALREADY_EXISTS);
    assertThat(industry.canAdd(new ReferenceCode("I2"), 1, Map.of()).isSuccess()).isTrue();
    assertThat(industry.ordered()).isFalse();
  }

  @Test
  @DisplayName("T-BC02-U18 GOVERNORATE region rules; INDUSTRY declares no attributes")
  void u18() {
    ReferenceListKey g = ReferenceListKey.GOVERNORATE;
    failsWith(g.checkAttributes(Map.of()), TaxonomyErrors.ATTRIBUTE_INVALID);
    failsWith(g.checkAttributes(Map.of("region", "SINAI")), TaxonomyErrors.ATTRIBUTE_INVALID);
    assertThat(g.checkAttributes(Map.of("region", "GAZA")).isSuccess()).isTrue();
    failsWith(
        ReferenceListKey.INDUSTRY.checkAttributes(Map.of("region", "GAZA")),
        TaxonomyErrors.ATTRIBUTE_INVALID);
    assertThat(ReferenceListKey.INDUSTRY.checkAttributes(null).isSuccess()).isTrue();
    assertThat(ReferenceListKey.parse("NOPE")).isEmpty();
    assertThat(ReferenceListKey.parse(null)).isEmpty();
  }

  @Test
  @DisplayName("T-BC02-U13 ReleaseVersionPolicy: none → 1, 5 → 6")
  void u13() {
    ReleaseVersionPolicy p = new ReleaseVersionPolicy();
    assertThat(p.next(Optional.empty())).isEqualTo(V1);
    assertThat(p.next(Optional.of(new TaxonomyVersion(5)))).isEqualTo(new TaxonomyVersion(6));
  }

  @Test
  @DisplayName("T-BC02-U14 a second proposal for the same item fails TAXONOMY_CHANGE_CONFLICT")
  void u14() {
    publishedSkill("S1");
    TaxonomyChangeSet cs = TaxonomyChangeSet.open(new ChangeSetId(UUID.randomUUID()), NOW);
    Proposal add = proposer.addSkill("S2", "ب", "B", null, List.of(), null, List.of()).value();
    assertThat(cs.propose(new ProposedChangeId(UUID.randomUUID()), add, ADMIN, NOW).isSuccess())
        .isTrue();
    failsWith(
        cs.propose(new ProposedChangeId(UUID.randomUUID()), add, ADMIN, NOW),
        TaxonomyErrors.CHANGE_CONFLICT);
    Proposal rename =
        proposer.rename(TaxonomyItemType.SKILL, "S1", "ا", "A", cs.pendingProposals()).value();
    cs.propose(new ProposedChangeId(UUID.randomUUID()), rename, ADMIN, NOW);
    failsWith(
        proposer.rename(TaxonomyItemType.SKILL, "S1", "ا", "B", cs.pendingProposals()),
        TaxonomyErrors.CHANGE_CONFLICT);
    failsWith(
        cs.withdraw(new ProposedChangeId(UUID.randomUUID())), TaxonomyErrors.PROPOSAL_NOT_FOUND);
  }

  @Test
  @DisplayName("T-BC02-U15 TaxonomyReleaseFactory rejects empty changes; change set publish rules")
  void u15() {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    failsWith(
        new TaxonomyReleaseFactory().create(V1, List.of(), ADMIN, null, clock),
        TaxonomyErrors.CHANGE_SET_EMPTY);
    var r =
        new TaxonomyReleaseFactory()
            .create(
                V1,
                List.of(new ReleaseChange(TaxonomyItemType.SKILL, "S", ChangeType.ADDED)),
                ADMIN,
                new ChangeSetId(UUID.randomUUID()),
                clock)
            .value();
    assertThat(r.version()).isEqualTo(V1);
    assertThat(r.publishedAt()).isEqualTo(NOW);
    TaxonomyChangeSet cs = TaxonomyChangeSet.open(new ChangeSetId(UUID.randomUUID()), NOW);
    failsWith(cs.markPublished(V1, NOW), TaxonomyErrors.CHANGE_SET_EMPTY);
  }

  @Test
  @DisplayName(
      "T-BC02-U16 ReleaseApplier: add, rename, retire, synonyms → changes in order, version stamped")
  void u16() {
    publishedSkill("S2");
    publishedSkill("S3");
    publishedSkill("S4", en("old"));
    TaxonomyChangeSet cs = TaxonomyChangeSet.open(new ChangeSetId(UUID.randomUUID()), NOW);
    List<Proposal> ps =
        List.of(
            proposer
                .addSkill(
                    "S1",
                    "ا",
                    "A",
                    null,
                    List.of(en("old")),
                    null,
                    List.of(
                        proposer
                            .changeSynonyms(new SkillCode("S4"), List.of(en("new")), List.of())
                            .value()))
                .value(),
            proposer.rename(TaxonomyItemType.SKILL, "S2", "ب", "B", List.of()).value(),
            proposer.retire(TaxonomyItemType.SKILL, "S3", "S2", List.of()).value(),
            proposer.changeSynonyms(new SkillCode("S4"), List.of(en("new")), List.of()).value());
    ps.forEach(p -> cs.propose(new ProposedChangeId(UUID.randomUUID()), p, ADMIN, NOW));
    TaxonomyVersion v7 = new TaxonomyVersion(7);

    ReleasePlan plan =
        new ReleaseApplier(skills, occupations, programs, lists).apply(cs, v7).value();

    assertThat(plan.changes())
        .extracting(c -> c.code() + ":" + c.changeType())
        .containsExactly("S1:ADDED", "S2:RENAMED", "S3:RETIRED", "S4:SYNONYM_CHANGED");
    assertThat(plan.skills()).allSatisfy(s -> assertThat(s.lastChangedInVersion()).isEqualTo(v7));
    assertThat(plan.skills())
        .extracting(s -> s.code().value())
        .as("freeing skills first, each group in proposal order")
        .containsExactly("S3", "S4", "S1", "S2");
    assertThat(skills.byCode.get("S2").label().en())
        .as("repository instances untouched")
        .isEqualTo("S");
  }

  @Test
  @DisplayName(
      "ReleaseApplier re-check: a synonym owned elsewhere after proposing fails at publish")
  void applierSynonymRecheck() {
    TaxonomyChangeSet cs = TaxonomyChangeSet.open(new ChangeSetId(UUID.randomUUID()), NOW);
    cs.propose(
        new ProposedChangeId(UUID.randomUUID()),
        proposer.addSkill("B", "ب", "B", null, List.of(en("excel")), null, List.of()).value(),
        ADMIN,
        NOW);
    publishedSkill("A", en("excel"));
    failsWith(
        new ReleaseApplier(skills, occupations, programs, lists).apply(cs, V1),
        TaxonomyErrors.SYNONYM_CONFLICT);
  }

  @Test
  @DisplayName(
      "ReleaseApplier applies occupations, programs and reference items; rejects a published code")
  void applierOtherTypes() {
    TaxonomyChangeSet cs = TaxonomyChangeSet.open(new ChangeSetId(UUID.randomUUID()), NOW);
    List<Proposal> draft = new java.util.ArrayList<>();
    for (var p :
        List.of(
            proposer.addOccupation("O1", "ا", "O", null, null, draft),
            proposer.addTrainingProgram("T1", "ت", "T", "PEF", draft),
            proposer.addReferenceItem(
                ReferenceListKey.GOVERNORATE,
                "PS-GZA",
                "غزة",
                "Gaza",
                13,
                Map.of("region", "GAZA"),
                draft))) {
      draft.add(p.value());
      cs.propose(new ProposedChangeId(UUID.randomUUID()), p.value(), ADMIN, NOW);
    }
    ReleasePlan plan =
        new ReleaseApplier(skills, occupations, programs, lists).apply(cs, V1).value();
    assertThat(plan.occupations()).hasSize(1);
    assertThat(plan.trainingPrograms())
        .singleElement()
        .satisfies(t -> assertThat(t.provider()).isEqualTo("PEF"));
    assertThat(plan.referenceLists())
        .singleElement()
        .satisfies(l -> assertThat(l.items()).hasSize(1));
    assertThat(plan.changes()).extracting(ReleaseChange::code).contains("GOVERNORATE:PS-GZA");

    occupations.save(plan.occupations().get(0));
    failsWith(
        new ReleaseApplier(skills, occupations, programs, lists).apply(cs, new TaxonomyVersion(2)),
        TaxonomyErrors.CODE_ALREADY_EXISTS);
  }

  @Test
  @DisplayName("T-BC02-U17 CSV with an invalid row: all row errors, nothing proposed")
  void u17() {
    String csv =
        "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref\n"
            + "S-1,م1,Skill 1,HARD,,,\nS-2,,Skill 2,HARD,,,\nS-3,م3,Skill 3,HARD,,,\n";
    CsvDocument doc =
        new TaxonomyCsvParser()
            .parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)))
            .value();
    CsvImportPlan plan =
        new CsvImportPlanner(proposer, skills, occupations, programs, lists)
            .plan(TaxonomyItemType.SKILL, null, doc, List.of());
    assertThat(plan.valid()).isFalse();
    assertThat(plan.proposals()).isEmpty();
    assertThat(plan.errors())
        .singleElement()
        .satisfies(e -> {
          assertThat(e.row()).isEqualTo(2);
          assertThat(e.code()).isEqualTo("S-2");
          assertThat(e.errorCode()).isEqualTo(TaxonomyErrors.LABEL_REQUIRED);
        });
  }

  @Test
  @DisplayName("CSV parser: BOM, quotes, CRLF, blank lines, unterminated quote, missing column")
  void csvParser() {
    String csv =
        "﻿code,label_ar,label_en,skill_type\r\n\"S,1\",\"a \"\"b\"\"\",E,HARD\r\n\r\nS2,ب,F\n";
    CsvDocument doc = new TaxonomyCsvParser().parse(new java.io.StringReader(csv)).value();
    assertThat(doc.header()).containsExactly("code", "label_ar", "label_en", "skill_type");
    assertThat(doc.records()).hasSize(2);
    assertThat(doc.records().get(0).get("code")).isEqualTo("S,1");
    assertThat(doc.records().get(0).get("label_ar")).isEqualTo("a \"b\"");
    assertThat(doc.records().get(1).get("skill_type")).isEmpty();
    failsWith(
        new TaxonomyCsvParser().parse(new java.io.StringReader("code\n\"open")),
        TaxonomyErrors.CSV_INVALID);
    failsWith(
        new TaxonomyCsvParser().parse(new java.io.StringReader("")), TaxonomyErrors.CSV_INVALID);
    failsWith(
        new TaxonomyCsvParser().parse(new ByteArrayInputStream(new byte[] {(byte) 0xC3})),
        TaxonomyErrors.CSV_INVALID);
    var plan =
        new CsvImportPlanner(proposer, skills, occupations, programs, lists)
            .plan(
                TaxonomyItemType.SKILL,
                null,
                new TaxonomyCsvParser()
                    .parse(new java.io.StringReader("code,label_ar\nS,a"))
                    .value(),
                List.of());
    assertThat(plan.errors()).singleElement().satisfies(e -> assertThat(e.row()).isZero());
  }

  @Test
  @DisplayName("CSV writer: header + status,replaced_by, quoting, region column")
  void csvWriter() {
    Skill s =
        Skill.add(
            new SkillCode("S1"),
            label("أ,ب", "A"),
            SkillType.SOFT,
            List.of(en("x"), new LocalizedTerm(Language.AR, "ي")),
            java.net.URI.create("http://e/1"),
            V1);
    StringWriter out = new StringWriter();
    new TaxonomyCsvWriter().writeSkills(List.of(s), out);
    assertThat(out.toString())
        .isEqualTo(
            "\uFEFFcode,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref,status,replaced_by\r\n"
                + "S1,\"أ,ب\",A,SOFT,ي,x,http://e/1,ACTIVE,\r\n");
    ReferenceList g = ReferenceList.empty(ReferenceListKey.GOVERNORATE);
    g.addItem(new ReferenceCode("PS-GZA"), label("غزة", "Gaza"), 13, Map.of("region", "GAZA"), V1);
    StringWriter out2 = new StringWriter();
    new TaxonomyCsvWriter().writeReferenceItems(ReferenceListKey.GOVERNORATE, g.items(), out2);
    assertThat(out2.toString())
        .startsWith(
            "\uFEFFcode,label_ar,label_en,order,region,status,replaced_by\r\nPS-GZA,غزة,Gaza,13,GAZA,ACTIVE,");
  }

  @Test
  @DisplayName(
      "CSV import plan: existing codes → RENAMED / SYNONYM_CHANGED / nothing; duplicate row conflicts")
  void csvExisting() {
    publishedSkill("S1");
    publishedSkill("S2");
    String csv =
        "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref\n"
            + "S1,م,Renamed,HARD,,,\nS2,م,S,HARD,,syn,\nS3,م,S3,SOFT,,,\nS3,م,S3,SOFT,,,\n";
    CsvDocument doc = new TaxonomyCsvParser().parse(new java.io.StringReader(csv)).value();
    CsvImportPlan plan =
        new CsvImportPlanner(proposer, skills, occupations, programs, lists)
            .plan(TaxonomyItemType.SKILL, null, doc, List.of());
    assertThat(plan.errors())
        .singleElement()
        .satisfies(e -> assertThat(e.errorCode()).isEqualTo(TaxonomyErrors.CHANGE_CONFLICT));
    String ok =
        "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref\n"
            + "S1,م,Renamed,HARD,,,\nS2,م,S,HARD,,syn,\nS3,م,S3,SOFT,,,\nS4,م,S,HARD,,,\n";
    plan =
        new CsvImportPlanner(proposer, skills, occupations, programs, lists)
            .plan(
                TaxonomyItemType.SKILL,
                null,
                new TaxonomyCsvParser().parse(new java.io.StringReader(ok)).value(),
                List.of());
    assertThat(plan.proposals())
        .extracting(p -> p.code() + ":" + p.changeType())
        .containsExactly("S1:RENAMED", "S2:SYNONYM_CHANGED", "S3:ADDED", "S4:ADDED");
  }

  @Test
  @DisplayName("Value objects and policy: terms, codes, curator, refs")
  void valueObjects() {
    failsWith(LocalizedTerm.of(Language.EN, " "), TaxonomyErrors.LABEL_REQUIRED);
    failsWith(LocalizedTerm.of(null, "x"), TaxonomyErrors.LABEL_REQUIRED);
    assertThatThrownBy(() -> new LocalizedTerm(Language.EN, ""))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(LocalizedTerm.distinct(List.of(en("Excel"), en("excel ")))).hasSize(1);
    assertThat(LocalizedTerm.sameTerms(List.of(en("A")), List.of(en("a")))).isTrue();
    assertThatThrownBy(() -> new ReferenceCode("bad code"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(ReferenceItemRef.parse("GOVERNORATE:PS-NBS"))
        .hasValueSatisfying(r -> assertThat(r.changeCode()).isEqualTo("GOVERNORATE:PS-NBS"));
    assertThat(ReferenceItemRef.parse("NOPE:X")).isEmpty();
    assertThat(ReferenceItemRef.parse("GOVERNORATE")).isEmpty();
    CuratorPolicy curators = new CuratorPolicy();
    assertThat(curators.authorize(Actor.user(ADMIN, Set.of(Role.ADMIN), true)).isSuccess())
        .isTrue();
    failsWith(curators.authorize(Actor.guest()), TaxonomyErrors.FORBIDDEN);
    failsWith(curators.authorize(null), TaxonomyErrors.FORBIDDEN);
    assertThat(ChangeSetId.of("not-a-uuid").isFailure()).isTrue();
    assertThat(ProposedChangeId.of(UUID.randomUUID().toString()).isSuccess()).isTrue();
    Occupation o = Occupation.add(new OccupationCode("O"), label("ا", "O"), null, null, V1);
    assertThat(o.copy().status()).isEqualTo(TaxonomyItemStatus.ACTIVE);
    assertThat(TaxonomyChangeSet.open(new ChangeSetId(UUID.randomUUID()), NOW).status())
        .isEqualTo(ChangeSetStatus.OPEN);
  }
}
