package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.JOB_SEEKER;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ar;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.en;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.skill;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ImportReport;
import org.jobsite.taxonomy.application.command.ProposeAddSkillCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.application.query.ExportTaxonomyCsv;
import org.jobsite.taxonomy.contracts.api.ProposedChangeView;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S8 — CSV import and export (ImportTaxonomyCsv, ExportTaxonomyCsv; format BC02-Q04; INV-12;
 * AC-08, 09, 10, 17).
 */
@Tag("BC-02")
class CsvImportExportAcceptanceTest {

  private static final String SKILL_HEADER =
      "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref";
  private static final String REFERENCE_HEADER = "code,label_ar,label_en,order";

  private final TaxonomyHarness tax = new TaxonomyHarness();

  private static String skillRows(int count) {
    return IntStream.rangeClosed(1, count)
        .mapToObj(i -> String.format("S-%03d,مهارة %d,Skill %d,HARD,,,", i, i, i))
        .collect(Collectors.joining("\n", SKILL_HEADER + "\n", "\n"));
  }

  private List<ProposedChangeView> proposals() {
    return assertSuccess(tax.administration.currentChangeSet()).proposals();
  }

  private static List<String> lines(String csv) {
    String text = csv.startsWith("﻿") ? csv.substring(1) : csv;
    return text.lines().filter(l -> !l.isBlank()).toList();
  }

  @Test
  @DisplayName(
      "T-BC02-A06 AC-BC02-08 ImportTaxonomyCsv with 100 valid skill rows proposes 100 ADDED changes into the draft")
  void importHundredRows() {
    ImportReport report =
        assertSuccess(tax.importCsv(TaxonomyItemType.SKILL, null, skillRows(100), ADMIN));

    assertThat(report.proposed()).isEqualTo(100);
    assertThat(proposals())
        .hasSize(100)
        .allSatisfy(p -> {
          assertThat(p.itemType()).isEqualTo(TaxonomyItemType.SKILL);
          assertThat(p.changeType()).isEqualTo(ChangeType.ADDED);
          assertThat(p.proposedBy()).isEqualTo(ADMIN.userAccountId());
        });
    assertThat(tax.reader.findSkill(skill("S-050"))).as("not visible before publish").isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC02-A07 AC-BC02-08 INV-BC02-12 an import with an invalid row fails TAXONOMY_CSV_INVALID and proposes nothing")
  void importWithInvalidRow() {
    String csv =
        SKILL_HEADER
            + "\nS-1,مهارة 1,Skill 1,HARD,,,"
            + "\nS-2,,Skill 2,HARD,,,"
            + "\nS-3,مهارة 3,Skill 3,HARD,,,\n";

    assertFailure(tax.importCsv(TaxonomyItemType.SKILL, null, csv, ADMIN), "TAXONOMY_CSV_INVALID");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }

  @Test
  @DisplayName(
      "T-BC02-A07 AC-BC02-08 INV-BC02-12 an invalid import leaves an existing draft untouched (all-or-nothing)")
  void invalidImportKeepsDraft() {
    tax.givenProposedSkill("S-KEEP", "مهارة", "Kept skill");
    String csv =
        SKILL_HEADER
            + "\nS-1,مهارة 1,Skill 1,HARD,,,"
            + "\nbad code!,مهارة 2,Skill 2,HARD,,,"
            + "\nS-3,مهارة 3,,HARD,,,\n";

    assertFailure(tax.importCsv(TaxonomyItemType.SKILL, null, csv, ADMIN), "TAXONOMY_CSV_INVALID");
    assertThat(proposals()).extracting(ProposedChangeView::code).containsExactly("S-KEEP");
  }

  @Test
  @DisplayName(
      "AC-BC02-08 an import with more than 10,000 rows fails TAXONOMY_CSV_TOO_LARGE and proposes nothing")
  void importTooManyRows() {
    assertFailure(
        tax.importCsv(TaxonomyItemType.SKILL, null, skillRows(10_001), ADMIN),
        "TAXONOMY_CSV_TOO_LARGE");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }

  @Test
  @DisplayName("AC-BC02-08 an import larger than 5 MB fails TAXONOMY_CSV_TOO_LARGE")
  void importTooManyBytes() {
    String ref = "https://data.europa.eu/esco/skill/" + "x".repeat(450);
    String label = "y".repeat(190);
    String csv =
        IntStream.rangeClosed(1, 6_500)
            .mapToObj(i -> "S-" + i + ",ا" + label + ",E" + label + ",HARD,,," + ref)
            .collect(Collectors.joining("\n", SKILL_HEADER + "\n", "\n"));
    assertThat(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8).length)
        .isGreaterThan(5 * 1024 * 1024);

    assertFailure(
        tax.importCsv(TaxonomyItemType.SKILL, null, csv, ADMIN), "TAXONOMY_CSV_TOO_LARGE");
  }

  @Test
  @DisplayName(
      "AC-BC02-08 importing an existing code with a different label proposes RENAMED, with different synonyms SYNONYM_CHANGED, unchanged rows nothing")
  void importExistingCodes() {
    tax.givenProposedSkill("S-1", "مهارة 1", "Skill 1");
    tax.givenProposedSkill("S-2", "مهارة 2", "Skill 2");
    tax.givenProposedSkill("S-3", "مهارة 3", "Skill 3");
    tax.givenPublished();
    String csv =
        SKILL_HEADER
            + "\nS-1,مهارة 1,Skill one,HARD,,,"
            + "\nS-2,مهارة 2,Skill 2,HARD,مهارة ثانية,second skill,"
            + "\nS-3,مهارة 3,Skill 3,HARD,,,"
            + "\nS-4,مهارة 4,Skill 4,SOFT,,,\n";

    ImportReport report = assertSuccess(tax.importCsv(TaxonomyItemType.SKILL, null, csv, ADMIN));

    assertThat(report.proposed()).isEqualTo(3);
    assertThat(proposals())
        .extracting(p -> p.code() + ":" + p.changeType())
        .containsExactlyInAnyOrder("S-1:RENAMED", "S-2:SYNONYM_CHANGED", "S-4:ADDED");
  }

  @Test
  @DisplayName("AC-BC02-10 ImportTaxonomyCsv by a JOB_SEEKER fails TAXONOMY_FORBIDDEN")
  void importForbidden() {
    assertFailure(
        tax.importCsv(TaxonomyItemType.SKILL, null, skillRows(3), JOB_SEEKER),
        "TAXONOMY_FORBIDDEN");
    assertThat(tax.changeSets.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC02-A08 AC-BC02-09 ExportTaxonomyCsv(SKILL) re-imported into a fresh module yields the identical published state")
  void exportReimportRoundTrip() {
    tax.givenProposedSkill("S-WELD", "لحام", "Welding", en("arc welding"), ar("لحام كهربائي"));
    assertSuccess(
        tax.bus.send(
            new ProposeAddSkillCommand(
                "S-TEAM",
                "العمل الجماعي",
                "Teamwork",
                SkillType.SOFT,
                List.of(en("collaboration"), en("team player")),
                java.net.URI.create("http://data.europa.eu/esco/skill/team"),
                ADMIN)));
    tax.givenProposedSkill("S-XL", "إكسل", "Excel");
    tax.givenPublished();

    String csv =
        assertSuccess(tax.bus.ask(new ExportTaxonomyCsv(TaxonomyItemType.SKILL, null, false)));
    TaxonomyHarness fresh = new TaxonomyHarness();
    ImportReport report = assertSuccess(fresh.importCsv(TaxonomyItemType.SKILL, null, csv, ADMIN));
    fresh.givenPublished();

    assertThat(report.proposed()).isEqualTo(3);
    assertThat(published(tax)).hasSize(3);
    assertThat(published(fresh)).isEqualTo(published(tax));
  }

  /** The published skills without the release-dependent field; synonyms as a set. */
  private static List<List<Object>> published(TaxonomyHarness h) {
    return h.reader.findSkills(List.of(skill("S-WELD"), skill("S-TEAM"), skill("S-XL"))).stream()
        .sorted(java.util.Comparator.comparing(s -> s.code().value()))
        .map(s ->
            List.<Object>of(
                s.code(),
                s.labelAr(),
                s.labelEn(),
                s.skillType(),
                s.status(),
                String.valueOf(s.replacedBy()),
                new HashSet<>(s.synonyms())))
        .toList();
  }

  @Test
  @DisplayName(
      "AC-BC02-09 the export uses the import columns plus status,replaced_by and lists retired items only with includeRetired")
  void exportFormat() {
    tax.givenProposedSkill("S-OLD", "قديم", "Old skill");
    tax.givenProposedSkill("S-NEW", "جديد", "New skill");
    tax.givenPublished();
    assertSuccess(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-OLD", "S-NEW", ADMIN)));
    tax.givenPublished();

    List<String> active =
        lines(
            assertSuccess(tax.bus.ask(new ExportTaxonomyCsv(TaxonomyItemType.SKILL, null, false))));
    List<String> all =
        lines(
            assertSuccess(tax.bus.ask(new ExportTaxonomyCsv(TaxonomyItemType.SKILL, null, true))));

    assertThat(active.get(0)).isEqualTo(SKILL_HEADER + ",status,replaced_by");
    assertThat(active).hasSize(2);
    assertThat(active.get(1)).startsWith("S-NEW,جديد,New skill,HARD,");
    assertThat(all).hasSize(3);
    assertThat(all).anySatisfy(l -> assertThat(l).startsWith("S-OLD,").endsWith(",RETIRED,S-NEW"));
  }

  @Test
  @DisplayName("AC-BC02-09 AC-BC02-16 exporting the GOVERNORATE list adds the region column")
  void exportGovernorates() {
    assertSuccess(
        tax.proposeReferenceItem(
            ReferenceListKey.GOVERNORATE, "PS-GZA", "غزة", "Gaza", 13, Map.of("region", "GAZA")));
    tax.givenPublished();

    List<String> rows =
        lines(
            assertSuccess(
                tax.bus.ask(
                    new ExportTaxonomyCsv(
                        TaxonomyItemType.REFERENCE_ITEM, ReferenceListKey.GOVERNORATE, false))));

    assertThat(rows.get(0)).startsWith(REFERENCE_HEADER + ",region");
    assertThat(rows.get(1)).startsWith("PS-GZA,غزة,Gaza,13,GAZA");
  }

  @Test
  @DisplayName(
      "T-BC02-A12 AC-BC02-17 importing 3 LOCALITY rows and publishing gives 3 ACTIVE flat localities and 3 REFERENCE_ITEM ADDED entries LOCALITY:<code>")
  void importLocalities() {
    String csv =
        REFERENCE_HEADER
            + "\nLOC-NBS-01,نابلس القديمة,Old City Nablus,1"
            + "\nLOC-NBS-02,رفيديا,Rafidia,2"
            + "\nLOC-GZA-01,الرمال,Al-Rimal,3\n";
    ImportReport report =
        assertSuccess(
            tax.importCsv(TaxonomyItemType.REFERENCE_ITEM, ReferenceListKey.LOCALITY, csv, ADMIN));
    assertThat(report.proposed()).isEqualTo(3);

    tax.givenPublished();

    List<ReferenceItemView> items =
        tax.reader.referenceList(ReferenceListKey.LOCALITY, false).orElseThrow().items();
    assertThat(items)
        .extracting(ReferenceItemView::code)
        .containsExactlyInAnyOrder("LOC-NBS-01", "LOC-NBS-02", "LOC-GZA-01");
    assertThat(items)
        .allSatisfy(i -> {
          assertThat(i.status()).isEqualTo(TaxonomyItemStatus.ACTIVE);
          assertThat(i.attributes()).isEmpty();
        });
    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class))
        .singleElement()
        .satisfies(e ->
            assertThat(e.changes())
                .containsExactlyInAnyOrder(
                    new TaxonomyChange(
                        TaxonomyItemType.REFERENCE_ITEM, "LOCALITY:LOC-NBS-01", ChangeType.ADDED),
                    new TaxonomyChange(
                        TaxonomyItemType.REFERENCE_ITEM, "LOCALITY:LOC-NBS-02", ChangeType.ADDED),
                    new TaxonomyChange(
                        TaxonomyItemType.REFERENCE_ITEM, "LOCALITY:LOC-GZA-01", ChangeType.ADDED)));
  }

  @Test
  @DisplayName(
      "AC-BC02-16 AC-BC02-08 a GOVERNORATE import row without a valid region is a row error (TAXONOMY_CSV_INVALID)")
  void importGovernorateWithoutRegion() {
    String csv =
        REFERENCE_HEADER
            + ",region"
            + "\nPS-NBS,نابلس,Nablus,4,WEST_BANK"
            + "\nPS-XXX,مكان,Somewhere,30,SINAI\n";

    assertFailure(
        tax.importCsv(TaxonomyItemType.REFERENCE_ITEM, ReferenceListKey.GOVERNORATE, csv, ADMIN),
        "TAXONOMY_CSV_INVALID");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }
}
