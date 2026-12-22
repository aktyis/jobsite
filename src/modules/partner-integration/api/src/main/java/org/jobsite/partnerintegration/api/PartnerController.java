package org.jobsite.partnerintegration.api;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.api.dto.DataMappingVersionResponse;
import org.jobsite.partnerintegration.api.dto.DataMappingsRequest;
import org.jobsite.partnerintegration.api.dto.FieldMappingRequest;
import org.jobsite.partnerintegration.api.dto.FieldMappingResponse;
import org.jobsite.partnerintegration.api.dto.ImportRunResponse;
import org.jobsite.partnerintegration.api.dto.ImportRunSummaryResponse;
import org.jobsite.partnerintegration.api.dto.PartnerPageResponse;
import org.jobsite.partnerintegration.api.dto.PartnerResponse;
import org.jobsite.partnerintegration.api.dto.PartnerSummaryResponse;
import org.jobsite.partnerintegration.api.dto.RegisterPartnerRequest;
import org.jobsite.partnerintegration.api.dto.RegisterPartnerResponse;
import org.jobsite.partnerintegration.api.dto.RowErrorResponse;
import org.jobsite.partnerintegration.api.dto.StandardFieldResponse;
import org.jobsite.partnerintegration.api.dto.StandardJobSchemaResponse;
import org.jobsite.partnerintegration.api.dto.TransformRequest;
import org.jobsite.partnerintegration.application.command.ActivateDataMappingCommand;
import org.jobsite.partnerintegration.application.command.ImportPartnerFileCommand;
import org.jobsite.partnerintegration.application.command.ImportRunSummary;
import org.jobsite.partnerintegration.application.command.RegisterPartnerCommand;
import org.jobsite.partnerintegration.application.command.SaveDataMappingCommand;
import org.jobsite.partnerintegration.application.query.DataMappingVersionView;
import org.jobsite.partnerintegration.application.query.GetDataMappingsQuery;
import org.jobsite.partnerintegration.application.query.GetImportRunQuery;
import org.jobsite.partnerintegration.application.query.GetPartnerQuery;
import org.jobsite.partnerintegration.application.query.GetStandardJobSchemaQuery;
import org.jobsite.partnerintegration.application.query.ImportRunView;
import org.jobsite.partnerintegration.application.query.ListPartnersQuery;
import org.jobsite.partnerintegration.application.query.PartnerDetailsView;
import org.jobsite.partnerintegration.application.query.StandardJobSchemaView;
import org.jobsite.partnerintegration.contracts.api.PartnerSummaryView;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerStatus;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * BC-08 REST API (package §12). Ownership of the partner in the path is checked by the handlers
 * (INV-BC08-11); the role gate here only keeps other account types out.
 */
@RestController
@RequestMapping("/api/v1/partners")
public class PartnerController {

  private static final String PARTNER = "hasRole('PARTNER')";
  private static final String PARTNER_OR_ADMIN = "hasAnyRole('PARTNER','ADMIN')";
  private static final String ADMIN = "hasRole('ADMIN')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public PartnerController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  // ------------------------------------------------------------------ registration, read

  @PostMapping
  @PreAuthorize(PARTNER)
  public ResponseEntity<?> register(@RequestBody RegisterPartnerRequest r) {
    Result<PartnerId> registered =
        commands.send(
            new RegisterPartnerCommand(
                actor(),
                r.organizationName(),
                uri(r.website()),
                r.contactName(),
                r.contactEmail(),
                r.contactPhone()));
    return ResultResponses.created(
        registered,
        id -> URI.create("/api/v1/partners/" + id.value()),
        id -> new RegisterPartnerResponse(id.value(), "REGISTERED"));
  }

  @GetMapping("/{id}")
  @PreAuthorize(PARTNER_OR_ADMIN)
  public ResponseEntity<?> get(@PathVariable UUID id) {
    Result<PartnerDetailsView> r = queries.ask(new GetPartnerQuery(actor(), new PartnerId(id)));
    return ResultResponses.ok(r, PartnerController::toResponse);
  }

  @GetMapping
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> list(
      @RequestParam(name = "status", required = false) List<String> status,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size) {
    if (page < 0 || size < 1 || size > 100) {
      throw invalid("page must be >= 0 and size 1 to 100");
    }
    Set<PartnerStatus> statuses = EnumSet.noneOf(PartnerStatus.class);
    for (String s : status == null ? List.<String>of() : status) {
      try {
        statuses.add(PartnerStatus.valueOf(s));
      } catch (IllegalArgumentException e) {
        throw invalid("status must be REGISTERED, APPROVED or SUSPENDED");
      }
    }
    Result<Page<PartnerSummaryView>> r = queries.ask(new ListPartnersQuery(statuses, page, size));
    return ResultResponses.ok(
        r,
        p ->
            new PartnerPageResponse(
                p.items().stream().map(PartnerController::toResponse).toList(),
                p.page(),
                p.size(),
                p.totalItems()));
  }

  @GetMapping("/standard-job-schema")
  @PreAuthorize(PARTNER_OR_ADMIN)
  public ResponseEntity<?> standardJobSchema(
      @RequestParam(name = "lang", required = false) String lang) {
    Language language = lang == null ? Language.AR : orFail(Language.of(lang));
    Result<StandardJobSchemaView> r = queries.ask(new GetStandardJobSchemaQuery(language));
    return ResultResponses.ok(
        r,
        v ->
            new StandardJobSchemaResponse(
                v.fields().stream()
                    .map(f ->
                        new StandardFieldResponse(
                            f.field().name(),
                            f.schemaOrgProperty(),
                            f.description(),
                            f.required(),
                            f.validationRule()))
                    .toList(),
                v.onboardingGuideUrl()));
  }

  // ------------------------------------------------------------------ data mappings

  @GetMapping("/{id}/data-mappings")
  @PreAuthorize(PARTNER_OR_ADMIN)
  public ResponseEntity<?> mappings(@PathVariable UUID id) {
    Result<List<DataMappingVersionView>> r =
        queries.ask(new GetDataMappingsQuery(actor(), new PartnerId(id)));
    return ResultResponses.ok(r, l -> l.stream().map(PartnerController::toResponse).toList());
  }

  @PutMapping("/{id}/data-mappings/draft")
  @PreAuthorize(PARTNER_OR_ADMIN)
  public ResponseEntity<?> saveDraft(@PathVariable UUID id, @RequestBody DataMappingsRequest body) {
    PartnerId partner = new PartnerId(id);
    Set<FieldMapping> parsed = parse(body);
    int version = orFail(commands.send(new SaveDataMappingCommand(actor(), partner, parsed)));
    return ResponseEntity.ok(toResponse(version(partner, version)));
  }

  @PostMapping("/{id}/data-mappings/{version}/activate")
  @PreAuthorize(PARTNER_OR_ADMIN)
  public ResponseEntity<?> activate(@PathVariable UUID id, @PathVariable int version) {
    PartnerId partner = new PartnerId(id);
    Result<Void> r = commands.send(new ActivateDataMappingCommand(actor(), partner, version));
    if (r.isFailure()) {
      if (PartnerIntegrationErrors.REQUIRED_FIELDS_UNMAPPED.equals(r.error().code())) {
        List<String> missing =
            version(partner, version).unmappedRequiredFields().stream()
                .map(StandardField::name)
                .toList();
        throw new PartnerProblemException(
            HttpStatus.UNPROCESSABLE_ENTITY, r.error(), Map.of("missingFields", missing));
      }
      throw new ResultFailureException(r.error());
    }
    return ResponseEntity.ok(toResponse(version(partner, version)));
  }

  private DataMappingVersionView version(PartnerId partner, int version) {
    List<DataMappingVersionView> all =
        orFail(queries.ask(new GetDataMappingsQuery(actor(), partner)));
    return all.stream()
        .filter(v -> v.version() == version)
        .findFirst()
        .orElseThrow(
            () -> new ResultFailureException(PartnerIntegrationErrors.mappingNotFound(version)));
  }

  // ------------------------------------------------------------------ imports

  @PostMapping("/{id}/imports")
  @PreAuthorize(PARTNER_OR_ADMIN)
  public ResponseEntity<?> importFile(
      @PathVariable UUID id,
      @RequestParam("file") MultipartFile file,
      @RequestParam(name = "ignoreUnchangedHash", defaultValue = "false")
          boolean ignoreUnchangedHash) {
    byte[] content;
    try {
      content = file.getBytes();
    } catch (IOException e) {
      throw new ResultFailureException(PartnerIntegrationErrors.fileUnreadable("not readable"));
    }
    Result<ImportRunSummary> r =
        commands.send(
            new ImportPartnerFileCommand(
                actor(),
                new PartnerId(id),
                file.getOriginalFilename(),
                file.getContentType(),
                content,
                ignoreUnchangedHash));
    if (r.isFailure()) {
      throw new ResultFailureException(r.error());
    }
    ImportRunSummary s = r.value();
    return ResponseEntity.accepted()
        .location(URI.create("/api/v1/partners/" + id + "/imports/" + s.importRunId()))
        .body(
            new ImportRunSummaryResponse(
                s.importRunId(),
                s.status(),
                s.ignoreUnchangedHash(),
                s.totalRows(),
                s.accepted(),
                s.rejected(),
                s.unchanged()));
  }

  @GetMapping("/{id}/imports/{runId}")
  @PreAuthorize(PARTNER_OR_ADMIN)
  public ResponseEntity<?> importRun(@PathVariable UUID id, @PathVariable UUID runId) {
    Result<ImportRunView> r = queries.ask(new GetImportRunQuery(actor(), new PartnerId(id), runId));
    return ResultResponses.ok(r, PartnerController::toResponse);
  }

  // ------------------------------------------------------------------ mapping

  private Actor actor() {
    return currentUser.actor();
  }

  private static <T> T orFail(Result<T> r) {
    if (r.isFailure()) {
      throw new ResultFailureException(r.error());
    }
    return r.value();
  }

  private static PartnerProblemException invalid(String message) {
    return new PartnerProblemException(
        HttpStatus.BAD_REQUEST, Error.validation(CommonCodes.VALIDATION_FAILED, message), Map.of());
  }

  private static URI uri(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return new URI(raw.strip());
    } catch (URISyntaxException e) {
      throw new ResultFailureException(
          PartnerIntegrationErrors.validationFailed("website", "is not a valid URL"));
    }
  }

  private static Set<FieldMapping> parse(DataMappingsRequest body) {
    if (body == null || body.mappings() == null) {
      throw new ResultFailureException(
          PartnerIntegrationErrors.validationFailed("mappings", "is required"));
    }
    Set<FieldMapping> out = new java.util.LinkedHashSet<>();
    for (FieldMappingRequest m : body.mappings()) {
      out.add(new FieldMapping(m.partnerField(), standardField(m.standardField()), transform(m)));
    }
    return out;
  }

  private static StandardField standardField(String name) {
    try {
      return StandardField.valueOf(name);
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new ResultFailureException(
          PartnerIntegrationErrors.validationFailed("standardField", "is not a standard field"));
    }
  }

  private static FieldTransform transform(FieldMappingRequest m) {
    TransformRequest t = m.transform();
    if (t == null) {
      return null;
    }
    String type = t.type() == null ? "" : t.type();
    return switch (type) {
      case "DATE_FORMAT" -> new FieldTransform.DateFormat(t.pattern());
      case "ENUM_LOOKUP" -> new FieldTransform.EnumLookup(t.table() == null ? Map.of() : t.table());
      case "SPLIT_LIST" -> new FieldTransform.SplitList(t.separator());
      default ->
          throw new ResultFailureException(
              PartnerIntegrationErrors.validationFailed("transform", "has an unknown type"));
    };
  }

  private static TransformRequest toWire(FieldTransform t) {
    if (t == null) {
      return null;
    }
    return switch (t) {
      case FieldTransform.DateFormat d ->
          new TransformRequest("DATE_FORMAT", d.pattern(), null, null);
      case FieldTransform.EnumLookup e ->
          new TransformRequest("ENUM_LOOKUP", null, new LinkedHashMap<>(e.table()), null);
      case FieldTransform.SplitList s ->
          new TransformRequest("SPLIT_LIST", null, null, s.separator());
    };
  }

  private static PartnerResponse toResponse(PartnerDetailsView v) {
    return new PartnerResponse(
        v.partnerId().value(),
        v.status(),
        v.organizationName(),
        v.website(),
        v.molRecommended(),
        v.activeMappingVersion(),
        v.registeredAt(),
        v.approvedAt(),
        v.contactName(),
        v.contactEmail(),
        v.contactPhone(),
        v.suspensionReason());
  }

  private static PartnerSummaryResponse toResponse(PartnerSummaryView v) {
    return new PartnerSummaryResponse(
        v.partnerId().value(),
        v.organizationName(),
        v.website(),
        v.status(),
        v.molRecommended(),
        v.activeMappingVersion(),
        v.registeredAt(),
        v.approvedAt());
  }

  private static DataMappingVersionResponse toResponse(DataMappingVersionView v) {
    List<FieldMappingResponse> mappings = new ArrayList<>();
    v.fieldMappings().stream()
        .sorted(java.util.Comparator.comparing(FieldMapping::standardField))
        .forEach(m ->
            mappings.add(
                new FieldMappingResponse(
                    m.partnerField(), m.standardField().name(), toWire(m.transform()))));
    return new DataMappingVersionResponse(
        v.version(),
        v.state(),
        mappings,
        v.unmappedRequiredFields().stream().map(StandardField::name).toList(),
        v.savedAt(),
        v.activatedAt(),
        v.retiredAt());
  }

  private static ImportRunResponse toResponse(ImportRunView v) {
    return new ImportRunResponse(
        v.importRunId(),
        v.status(),
        v.ignoreUnchangedHash(),
        v.totalRows(),
        v.accepted(),
        v.rejected(),
        v.unchanged(),
        v.queuedAt(),
        v.startedAt(),
        v.finishedAt(),
        v.rowErrors().stream()
            .map(e -> new RowErrorResponse(e.rowNumber(), e.code(), e.field(), e.message()))
            .toList());
  }
}
