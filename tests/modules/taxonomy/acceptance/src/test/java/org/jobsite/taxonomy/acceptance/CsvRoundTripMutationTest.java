package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;

import java.net.URI;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ImportReport;
import org.jobsite.taxonomy.application.command.ProposeAddOccupationCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.application.query.ExportTaxonomyCsv;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.ProposedChangeView;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill test T3 (build/reviews/BC-02.mutation.md): CSV export and import of OCCUPATION and
 * TRAINING_PROGRAM (BC02-Q04 columns, AC-08, AC-09), including RFC 4180 quoting of a field that
 * starts with {@code "} or {@code ,}.
 */
@Tag("BC-02")
class CsvRoundTripMutationTest {

  private static final String OCCUPATION_HEADER =
      "code,label_ar,label_en,parent_code,external_ref,status,replaced_by";
  private static final String TRAINING_HEADER =
      "code,label_ar,label_en,provider,status,replaced_by";
  private static final URI ISCO_72 = URI.create("http://data.europa.eu/esco/isco/C72");
  private static final String QUOTED_LABEL = "\"Arc\" welders";
  private static final String COMMA_PROVIDER = ",VTC Nablus";

  private final TaxonomyHarness tax = new TaxonomyHarness();

  private static OccupationCode occ(String code) {
    return new OccupationCode(code);
  }

  private static TrainingProgramCode tp(String code) {
    return new TrainingProgramCode(code);
  }

  private static String export(TaxonomyHarness h, TaxonomyItemType type, boolean includeRetired) {
    return assertSuccess(h.bus.ask(new ExportTaxonomyCsv(type, null, includeRetired)));
  }

  private static List<String> lines(String csv) {
    String text = csv.startsWith("﻿") ? csv.substring(1) : csv;
    return text.lines().filter(l -> !l.isBlank()).toList();
  }

  private List<String> proposals() {
    return assertSuccess(tax.administration.currentChangeSet()).proposals().stream()
        .map((ProposedChangeView p) -> p.code() + ":" + p.changeType())
        .toList();
  }

  /** isco:72 (externalRef), isco:7212 (parent, quoted label), isco:7213 retired → isco:7212. */
  private void givenOccupationsPublished() {
    assertSuccess(
        tax.bus.send(
            new ProposeAddOccupationCommand(
                "isco:72", "عمال المعادن", "Metal workers", null, ISCO_72, ADMIN)));
    assertSuccess(tax.proposeOccupation("isco:7212", "عمال اللحام", QUOTED_LABEL, "isco:72"));
    assertSuccess(tax.proposeOccupation("isco:7213", "عمال الصفائح", "Sheet-metal", "isco:72"));
    tax.givenPublished();
    assertSuccess(
        tax.bus.send(
            new ProposeRetireCommand(
                TaxonomyItemType.OCCUPATION, "isco:7213", "isco:7212", ADMIN)));
    tax.givenPublished();
  }

  /** TP-1 (provider starting with a comma), TP-2 (no provider), TP-3 retired → TP-1. */
  private void givenTrainingProgramsPublished() {
    assertSuccess(
        tax.proposeTrainingProgram("TP-1", "دورة لحام", "Welding course", COMMA_PROVIDER));
    assertSuccess(tax.proposeTrainingProgram("TP-2", "دورة نجارة", "Carpentry course", null));
    assertSuccess(tax.proposeTrainingProgram("TP-3", "دورة قديمة", "Old course", "VTC Gaza"));
    tax.givenPublished();
    assertSuccess(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.TRAINING_PROGRAM, "TP-3", "TP-1", ADMIN)));
    tax.givenPublished();
  }

  @Test
  @DisplayName(
      "T3 AC-BC02-09 the OCCUPATION export has the BC02-Q04 columns plus status,replaced_by and lists a retired occupation only with includeRetired")
  void occupationExportFormat() {
    givenOccupationsPublished();

    List<String> active = lines(export(tax, TaxonomyItemType.OCCUPATION, false));
    List<String> all = lines(export(tax, TaxonomyItemType.OCCUPATION, true));

    assertThat(active.get(0)).isEqualTo(OCCUPATION_HEADER);
    assertThat(active).hasSize(3);
    assertThat(active).noneSatisfy(l -> assertThat(l).startsWith("isco:7213,"));
    assertThat(active)
        .anySatisfy(l ->
            assertThat(l).isEqualTo("isco:72,عمال المعادن,Metal workers,," + ISCO_72 + ",ACTIVE,"));
    assertThat(all).hasSize(4);
    assertThat(all)
        .anySatisfy(l -> assertThat(l).startsWith("isco:7213,").endsWith(",RETIRED,isco:7212"));
  }

  @Test
  @DisplayName(
      "T3 AC-BC02-08 AC-BC02-09 an OCCUPATION export re-imported into a fresh module yields the identical published state (labels, parent, externalRef)")
  void occupationRoundTrip() {
    givenOccupationsPublished();
    String csv = export(tax, TaxonomyItemType.OCCUPATION, false);

    TaxonomyHarness fresh = new TaxonomyHarness();
    ImportReport report =
        assertSuccess(fresh.importCsv(TaxonomyItemType.OCCUPATION, null, csv, ADMIN));
    fresh.givenPublished();

    assertThat(report.proposed()).isEqualTo(2);
    OccupationView welders = fresh.reader.findOccupation(occ("isco:7212")).orElseThrow();
    assertThat(welders.labelEn()).isEqualTo(QUOTED_LABEL);
    assertThat(welders.labelAr()).isEqualTo("عمال اللحام");
    assertThat(welders.parent()).isEqualTo(occ("isco:72"));
    assertThat(fresh.occupations.findByCode(occ("isco:72")).orElseThrow().externalRef())
        .isEqualTo(ISCO_72);
    assertThat(export(fresh, TaxonomyItemType.OCCUPATION, false)).isEqualTo(csv);
  }

  @Test
  @DisplayName(
      "T3 AC-BC02-08 re-importing occupations with one changed label proposes exactly that RENAMED; publishing applies it")
  void occupationReimportRename() {
    givenOccupationsPublished();
    String csv =
        OCCUPATION_HEADER
            + "\nisco:72,عمال المعادن,Metal workers,,"
            + ISCO_72
            + ",ACTIVE,"
            + "\nisco:7212,عمال اللحام,Welders and flame cutters,isco:72,,ACTIVE,\n";

    ImportReport report =
        assertSuccess(tax.importCsv(TaxonomyItemType.OCCUPATION, null, csv, ADMIN));

    assertThat(report.proposed()).isEqualTo(1);
    assertThat(proposals()).containsExactly("isco:7212:RENAMED");
    tax.givenPublished();
    assertThat(tax.reader.findOccupation(occ("isco:7212")).orElseThrow().labelEn())
        .isEqualTo("Welders and flame cutters");
  }

  @Test
  @DisplayName(
      "T3 AC-BC02-09 the TRAINING_PROGRAM export has the BC02-Q04 columns plus status,replaced_by and lists a retired program only with includeRetired")
  void trainingExportFormat() {
    givenTrainingProgramsPublished();

    List<String> active = lines(export(tax, TaxonomyItemType.TRAINING_PROGRAM, false));
    List<String> all = lines(export(tax, TaxonomyItemType.TRAINING_PROGRAM, true));

    assertThat(active.get(0)).isEqualTo(TRAINING_HEADER);
    assertThat(active).hasSize(3);
    assertThat(active).noneSatisfy(l -> assertThat(l).startsWith("TP-3,"));
    assertThat(active)
        .contains("TP-1,دورة لحام,Welding course,\",VTC Nablus\",ACTIVE,")
        .contains("TP-2,دورة نجارة,Carpentry course,,ACTIVE,");
    assertThat(all).hasSize(4);
    assertThat(all).contains("TP-3,دورة قديمة,Old course,VTC Gaza,RETIRED,TP-1");
  }

  @Test
  @DisplayName(
      "T3 AC-BC02-08 AC-BC02-09 a TRAINING_PROGRAM export re-imported into a fresh module yields the identical published state (labels, provider)")
  void trainingRoundTrip() {
    givenTrainingProgramsPublished();
    String csv = export(tax, TaxonomyItemType.TRAINING_PROGRAM, false);

    TaxonomyHarness fresh = new TaxonomyHarness();
    ImportReport report =
        assertSuccess(fresh.importCsv(TaxonomyItemType.TRAINING_PROGRAM, null, csv, ADMIN));
    fresh.givenPublished();

    assertThat(report.proposed()).isEqualTo(2);
    TrainingProgramView welding = fresh.reader.findTrainingProgram(tp("TP-1")).orElseThrow();
    assertThat(welding.provider()).isEqualTo(COMMA_PROVIDER);
    assertThat(welding.labelAr()).isEqualTo("دورة لحام");
    assertThat(welding.labelEn()).isEqualTo("Welding course");
    assertThat(fresh.reader.findTrainingProgram(tp("TP-2")).orElseThrow().provider()).isNull();
    assertThat(export(fresh, TaxonomyItemType.TRAINING_PROGRAM, false)).isEqualTo(csv);
  }

  @Test
  @DisplayName(
      "T3 AC-BC02-08 re-importing training programs with one changed label proposes exactly that RENAMED; publishing applies it")
  void trainingReimportRename() {
    givenTrainingProgramsPublished();
    String csv =
        TRAINING_HEADER
            + "\nTP-1,دورة لحام,Welding course,\",VTC Nablus\",ACTIVE,"
            + "\nTP-2,دورة نجارة,Advanced carpentry course,,ACTIVE,\n";

    ImportReport report =
        assertSuccess(tax.importCsv(TaxonomyItemType.TRAINING_PROGRAM, null, csv, ADMIN));

    assertThat(report.proposed()).isEqualTo(1);
    assertThat(proposals()).containsExactly("TP-2:RENAMED");
    tax.givenPublished();
    assertThat(tax.reader.findTrainingProgram(tp("TP-2")).orElseThrow().labelEn())
        .isEqualTo("Advanced carpentry course");
  }
}
