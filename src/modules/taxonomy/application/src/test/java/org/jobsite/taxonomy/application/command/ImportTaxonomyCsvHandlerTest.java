package org.jobsite.taxonomy.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.application.query.ImportRowError;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyWriteConflictException;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvParser;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** {@link ImportTaxonomyCsvHandler} branches and the row-error hand-over (code review S5, S7). */
@Tag("BC-02")
class ImportTaxonomyCsvHandlerTest extends HandlerTestSupport {

  private static final String HEADER =
      "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref\n";

  private ImportTaxonomyCsvCommand command(String csv, Actor actor) {
    return new ImportTaxonomyCsvCommand(
        TaxonomyItemType.SKILL,
        null,
        csv == null ? null : new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)),
        actor);
  }

  private ImportRejections.Outcome<Result<ImportReport>> run(String csv) {
    return ImportRejections.capture(() -> importHandler().handle(command(csv, admin())));
  }

  @Test
  void validFileOpensTheDraftAndRecordsEveryRow() {
    var outcome = run(HEADER + "S1,م,One,HARD,,,\nS2,م,Two,SOFT,,,\n");

    assertThat(outcome.result().value()).isEqualTo(new ImportReport(2));
    assertThat(outcome.rowErrors()).isEmpty();
    assertThat(changeSets.stored.pendingProposals()).hasSize(2);
    assertThat(changeSets.saves).isEqualTo(1);
  }

  @Test
  void validFileJoinsAnExistingDraft() {
    draftWithSkills("S0");

    var outcome = run(HEADER + "S1,م,One,HARD,,,\n");

    assertThat(outcome.result().value()).isEqualTo(new ImportReport(1));
    assertThat(changeSets.stored.pendingProposals()).hasSize(2);
  }

  @Test
  void fileWithNothingNewIsZeroAndOpensNoDraft() {
    var outcome = run(HEADER);

    assertThat(outcome.result().value()).isEqualTo(new ImportReport(0));
    assertThat(changeSets.stored).isNull();
    assertThat(changeSets.saves).isZero();
  }

  @Test
  void invalidRowsRejectEverythingAndReportTheRowErrors() {
    var outcome = run(HEADER + "S1,م,One,HARD,,,\nbad code!,م,Two,HARD,,,\nS3,,Three,HARD,,,\n");

    assertFailure(outcome.result(), TaxonomyErrors.CSV_INVALID);
    assertThat(outcome.rowErrors())
        .containsExactly(
            new ImportRowError(2, "bad code!", TaxonomyErrors.INVALID_CODE),
            new ImportRowError(3, "S3", TaxonomyErrors.LABEL_REQUIRED));
    assertThat(changeSets.stored).isNull();
  }

  @Test
  void badlyQuotedFileIsOneFileLevelRowError() {
    var outcome = run(HEADER + "S1,\"unterminated,One,HARD,,,\n");

    assertFailure(outcome.result(), TaxonomyErrors.CSV_INVALID);
    assertThat(outcome.rowErrors())
        .containsExactly(new ImportRowError(0, "", TaxonomyErrors.CSV_INVALID));
  }

  @Test
  void missingFileIsOneFileLevelRowError() {
    var outcome = ImportRejections.capture(() -> importHandler().handle(command(null, admin())));

    assertFailure(outcome.result(), TaxonomyErrors.CSV_INVALID);
    assertThat(outcome.rowErrors())
        .containsExactly(new ImportRowError(0, "", TaxonomyErrors.CSV_INVALID));
  }

  @Test
  void tooManyRowsIsTooLargeWithoutRowErrors() {
    StringBuilder csv = new StringBuilder(HEADER);
    for (int i = 0; i <= TaxonomyCsvParser.MAX_ROWS; i++) {
      csv.append("S").append(i).append(",م,S,HARD,,,\n");
    }

    var outcome = run(csv.toString());

    assertFailure(outcome.result(), TaxonomyErrors.CSV_TOO_LARGE);
    assertThat(outcome.rowErrors()).isEmpty();
  }

  @Test
  void nonAdminIsForbidden() {
    var result = importHandler().handle(command(HEADER + "S1,م,One,HARD,,,\n", jobSeeker()));

    assertFailure(result, TaxonomyErrors.FORBIDDEN);
    assertThat(changeSets.stored).isNull();
  }

  @Test
  void lostRaceOnSaveIsChangeConflict() {
    changeSets.onSave = new TaxonomyWriteConflictException("ux_change_set_open", null);

    var outcome = run(HEADER + "S1,م,One,HARD,,,\n");

    assertFailure(outcome.result(), TaxonomyErrors.CHANGE_CONFLICT);
  }

  @Test
  void rowErrorsWithoutACaptureAreDropped() {
    var result = importHandler().handle(command(HEADER + "bad code!,م,X,HARD,,,\n", admin()));

    assertFailure(result, TaxonomyErrors.CSV_INVALID);
    assertThat(result.error().message()).contains("1 invalid row");
  }

  @Test
  void nestedCapturesKeepTheirOwnErrors() {
    var outer =
        ImportRejections.capture(() -> {
          var inner = run(HEADER + "bad code!,م,X,HARD,,,\n");
          assertThat(inner.rowErrors()).hasSize(1);
          return importHandler().handle(command(HEADER + "S1,,X,HARD,,,\n", admin()));
        });
    assertThat(outer.rowErrors())
        .containsExactly(new ImportRowError(1, "S1", TaxonomyErrors.LABEL_REQUIRED));
  }
}
