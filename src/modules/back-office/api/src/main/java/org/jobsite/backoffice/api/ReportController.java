package org.jobsite.backoffice.api;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.backoffice.application.command.GenerateAdminReport;
import org.jobsite.backoffice.domain.model.AdminReportType;
import org.jobsite.backoffice.domain.model.ReportTable;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administrative reports as CSV or JSON (package 12, AC-BC14-21, AC-BC14-22). */
@RestController
@RequestMapping("/api/v1/admin")
public class ReportController {

  private static final java.time.format.DateTimeFormatter FILE_STAMP =
      java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
          .withZone(java.time.ZoneOffset.UTC);
  private static final MediaType CSV = MediaType.parseMediaType("text/csv");

  private final CommandBus commands;
  private final CurrentUser currentUser;

  public ReportController(CommandBus commands, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/reports/{reportType}")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> report(
      @PathVariable String reportType,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String accept) {
    AdminReportType type = type(reportType);
    boolean csv = wantsCsv(accept);
    Result<ReportTable> result =
        commands.send(new GenerateAdminReport(type, from, to, currentUser.actor()));
    if (result.isFailure()) {
      throw new ResultFailureException(result.error());
    }
    ReportTable table = result.value();
    if (csv) {
      return ResponseEntity.ok()
          .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
          .header(
              HttpHeaders.CONTENT_DISPOSITION,
              "attachment; filename=\""
                  + type.name()
                  + "-"
                  + FILE_STAMP.format(from)
                  + "-"
                  + FILE_STAMP.format(to)
                  + ".csv\"")
          .body(CsvReport.render(table));
    }
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(Dtos.report(table));
  }

  private static AdminReportType type(String raw) {
    try {
      return AdminReportType.valueOf(raw);
    } catch (IllegalArgumentException e) {
      throw new ResultFailureException(
          Error.validation(CommonCodes.VALIDATION_FAILED, "reportType: unknown value"));
    }
  }

  /** CSV when asked for, JSON by default; any other Accept is 406. */
  private static boolean wantsCsv(String accept) {
    if (accept == null || accept.isBlank()) {
      return false;
    }
    boolean csv = false;
    boolean json = false;
    for (MediaType media : MediaType.parseMediaTypes(accept)) {
      if (media.isCompatibleWith(CSV) && !media.isWildcardType()) {
        csv = true;
      } else if (media.isCompatibleWith(MediaType.APPLICATION_JSON)) {
        json = true;
      }
    }
    if (!csv && !json) {
      throw new BackOfficeProblemException(
          HttpStatus.NOT_ACCEPTABLE,
          Error.validation(
              CommonCodes.VALIDATION_FAILED, "Accept must be text/csv or application/json."));
    }
    return csv && (!json || accept.indexOf("csv") < accept.indexOf("json"));
  }
}
