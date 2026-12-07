package org.jobsite.taxonomy.api;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.taxonomy.api.dto.ImportReportResponse;
import org.jobsite.taxonomy.application.command.ImportReport;
import org.jobsite.taxonomy.application.command.ImportTaxonomyCsvCommand;
import org.jobsite.taxonomy.application.query.CheckTaxonomyCsv;
import org.jobsite.taxonomy.application.query.ExportTaxonomyCsv;
import org.jobsite.taxonomy.application.query.ImportRowError;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * CSV import into the draft and export of the published state (BC-02 §12, BC02-Q04). ADMIN with
 * MFA. A rejected import answers 400 {@code TAXONOMY_CSV_INVALID} with {@code rowErrors[]}
 * (Q-BC02-T01); an oversize file 413 {@code TAXONOMY_CSV_TOO_LARGE} (P3-HTTP-STATUS).
 */
@RestController
@RequestMapping("/api/v1/")
public class TaxonomyCsvController {

  private static final MediaType TEXT_CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public TaxonomyCsvController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @PostMapping(path = "/taxonomy-imports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> importCsv(
      @RequestParam("file") MultipartFile file,
      @RequestParam("itemType") String itemType,
      @RequestParam(name = "listKey", required = false) String listKey) {
    Optional<TaxonomyItemType> type = TaxonomyAdminController.itemType(itemType);
    ReferenceListKey key = null;
    if (listKey != null && !listKey.isBlank()) {
      Optional<ReferenceListKey> parsed = TaxonomyReadController.listKey(listKey);
      if (parsed.isEmpty()) {
        return ResultResponses.ok(Result.failure(TaxonomyErrors.referenceListNotFound()), x -> x);
      }
      key = parsed.get();
    }
    if (type.isEmpty()) {
      return ResultResponses.ok(Result.failure(TaxonomyErrors.csvInvalid(1)), x -> x);
    }
    Result<ImportReport> result;
    try {
      result =
          commands.send(
              new ImportTaxonomyCsvCommand(
                  type.get(), key, file.getInputStream(), currentUser.actor()));
      if (result.isFailure() && TaxonomyErrors.CSV_TOO_LARGE.equals(result.error().code())) {
        throw new TaxonomyProblemException(HttpStatus.PAYLOAD_TOO_LARGE, result.error(), null);
      }
      if (result.isFailure() && TaxonomyErrors.CSV_INVALID.equals(result.error().code())) {
        List<ImportRowError> rows =
            queries
                .ask(new CheckTaxonomyCsv(type.get(), key, file.getInputStream()))
                .fold(v -> v, e -> List.of());
        throw new TaxonomyProblemException(
            HttpStatus.BAD_REQUEST,
            result.error(),
            rows.stream()
                .map(r -> new TaxonomyProblemException.RowError(r.row(), r.code(), r.errorCode()))
                .toList());
      }
    } catch (IOException e) {
      throw new UncheckedIOException("cannot read the uploaded CSV", e);
    }
    return ResultResponses.created(
        result,
        r -> URI.create("/api/v1/taxonomy-change-sets/current"),
        r -> new ImportReportResponse(r.proposed()));
  }

  @GetMapping("/taxonomy-exports")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> exportCsv(
      @RequestParam("itemType") String itemType,
      @RequestParam(name = "listKey", required = false) String listKey,
      @RequestParam(name = "includeRetired", defaultValue = "false") boolean includeRetired) {
    Optional<TaxonomyItemType> type = TaxonomyAdminController.itemType(itemType);
    if (type.isEmpty()) {
      return ResultResponses.ok(Result.failure(TaxonomyErrors.invalidQuery()), x -> x);
    }
    ReferenceListKey key =
        listKey == null ? null : TaxonomyReadController.listKey(listKey).orElse(null);
    Result<String> csv = queries.ask(new ExportTaxonomyCsv(type.get(), key, includeRetired));
    if (csv.isFailure()) {
      return ResultResponses.ok(csv, x -> x);
    }
    return ResponseEntity.ok()
        .contentType(TEXT_CSV)
        .body(csv.value().getBytes(StandardCharsets.UTF_8));
  }
}
