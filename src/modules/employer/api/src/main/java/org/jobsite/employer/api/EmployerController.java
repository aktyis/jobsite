package org.jobsite.employer.api;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.api.dto.AddMemberRequest;
import org.jobsite.employer.api.dto.AddressRequest;
import org.jobsite.employer.api.dto.CompanyDocumentResponse;
import org.jobsite.employer.api.dto.CompanyProfileResponse;
import org.jobsite.employer.api.dto.DocumentIdResponse;
import org.jobsite.employer.api.dto.MyEmployerResponse;
import org.jobsite.employer.api.dto.RegisterEmployerRequest;
import org.jobsite.employer.api.dto.RegisterEmployerResponse;
import org.jobsite.employer.api.dto.RegistrationStep2Request;
import org.jobsite.employer.api.dto.SignedUrlResponse;
import org.jobsite.employer.api.dto.TextRequest;
import org.jobsite.employer.api.dto.UpdateCompanyProfileRequest;
import org.jobsite.employer.api.dto.UploadRulesResponse;
import org.jobsite.employer.api.dto.VerificationStatusResponse;
import org.jobsite.employer.application.command.AddCompanyImageCommand;
import org.jobsite.employer.application.command.AddMemberCommand;
import org.jobsite.employer.application.command.CompleteRegistrationStep2Command;
import org.jobsite.employer.application.command.DeleteCompanyDocumentCommand;
import org.jobsite.employer.application.command.IssueCompanyDocumentUrlCommand;
import org.jobsite.employer.application.command.RegisterEmployerCommand;
import org.jobsite.employer.application.command.RemoveCompanyImageCommand;
import org.jobsite.employer.application.command.RemoveMemberCommand;
import org.jobsite.employer.application.command.ReplaceCompanyDocumentCommand;
import org.jobsite.employer.application.command.SetLogoCommand;
import org.jobsite.employer.application.command.UpdateCompanyProfileCommand;
import org.jobsite.employer.application.command.UploadCompanyDocumentCommand;
import org.jobsite.employer.application.process.EmployerVerificationProcess;
import org.jobsite.employer.application.query.CompanyProfileDto;
import org.jobsite.employer.application.query.GetCompanyProfileQuery;
import org.jobsite.employer.application.query.GetMyEmployerQuery;
import org.jobsite.employer.application.query.GetUploadRulesQuery;
import org.jobsite.employer.application.query.GetVerificationStatusQuery;
import org.jobsite.employer.application.query.ListCompanyDocumentsQuery;
import org.jobsite.employer.application.query.MyEmployerDto;
import org.jobsite.employer.application.query.UploadRulesDto;
import org.jobsite.employer.application.query.VerificationStatusDto;
import org.jobsite.employer.contracts.api.CompanyDocumentView;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.domain.model.Address;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.UserText;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * BC-05 REST API (package §12). Membership of the employer in the path is checked by the handlers
 * (INV-17); the role gate here only keeps other account types out.
 */
@RestController
@RequestMapping("/api/v1/employers")
public class EmployerController {

  private static final String MEMBER = "hasAnyRole('EMPLOYER_OWNER','EMPLOYER_RECRUITER')";
  private static final String DOCUMENT_READER =
      "hasAnyRole('EMPLOYER_OWNER','EMPLOYER_RECRUITER','ADMIN','VERIFICATION_OFFICER')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;
  private final EmployerVerificationProcess verification;
  private final Clock clock;
  private final Duration signedUrlTtl;

  public EmployerController(
      CommandBus commands,
      QueryBus queries,
      CurrentUser currentUser,
      EmployerVerificationProcess verification,
      Clock clock,
      @Value("${jobsite.employer.signed-url-ttl:PT5M}") Duration signedUrlTtl) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
    this.verification = Objects.requireNonNull(verification, "verification");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.signedUrlTtl = Objects.requireNonNull(signedUrlTtl, "signedUrlTtl");
  }

  // ------------------------------------------------------------------ registration, profile

  @PostMapping
  @PublicEndpoint
  public ResponseEntity<?> register(@RequestBody RegisterEmployerRequest r) {
    Language language = orFail(Language.of(r.preferredLanguage()));
    char[] password = r.password() == null ? new char[0] : r.password().toCharArray();
    Result<EmployerId> registered =
        commands.send(
            new RegisterEmployerCommand(
                r.companyName(),
                r.email(),
                r.mobile(),
                r.companyId(),
                r.registrationNumber(),
                r.vatNumber(),
                password,
                language));
    return ResultResponses.created(
        registered,
        id -> URI.create("/api/v1/employers/" + id.value() + "/profile"),
        id -> new RegisterEmployerResponse(id.value(), "PENDING_ACTIVATION", "STEP_1_DONE"));
  }

  @PutMapping("/{id}/registration/step-2")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> step2(@PathVariable UUID id, @RequestBody RegistrationStep2Request r) {
    return ResultResponses.ok(
        commands.send(
            new CompleteRegistrationStep2Command(
                new EmployerId(id),
                uri(r.website()),
                r.industryCode(),
                r.companySizeCode(),
                address(r.address()),
                text(r.description()),
                actor())),
        v -> Map.of());
  }

  @PutMapping("/{id}/profile")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> updateProfile(
      @PathVariable UUID id, @RequestBody UpdateCompanyProfileRequest r) {
    return ResultResponses.ok(
        commands.send(
            new UpdateCompanyProfileCommand(
                new EmployerId(id),
                r.name(),
                text(r.description()),
                r.industryCode(),
                r.companySizeCode(),
                address(r.address()),
                uri(r.website()),
                actor())),
        v -> Map.of());
  }

  @GetMapping("/{id}/profile")
  @PublicEndpoint
  public ResponseEntity<?> profile(@PathVariable UUID id) {
    return ResultResponses.ok(
        queries.ask(new GetCompanyProfileQuery(new EmployerId(id))), EmployerController::profile);
  }

  @GetMapping("/me")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> me() {
    return ResultResponses.ok(
        queries.ask(new GetMyEmployerQuery(actor())), EmployerController::myEmployer);
  }

  @GetMapping("/upload-rules")
  @PublicEndpoint
  public ResponseEntity<?> uploadRules() {
    return ResultResponses.ok(queries.ask(new GetUploadRulesQuery()), EmployerController::rules);
  }

  // ------------------------------------------------------------------ verification

  @GetMapping("/{id}/verification")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> verification(@PathVariable UUID id) {
    return ResultResponses.ok(
        queries.ask(new GetVerificationStatusQuery(new EmployerId(id), actor())),
        EmployerController::status);
  }

  @PostMapping("/{id}/verification-requests")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> requestVerification(@PathVariable UUID id) {
    Actor actor = actor();
    orFail(verification.requestReverification(new EmployerId(id), actor));
    VerificationStatusDto status =
        orFail(queries.ask(new GetVerificationStatusQuery(new EmployerId(id), actor)));
    return ResponseEntity.status(HttpStatus.ACCEPTED).body(status(status));
  }

  // ------------------------------------------------------------------ logo, images

  @PutMapping("/{id}/logo")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> setLogo(
      @PathVariable UUID id, @RequestParam("file") MultipartFile file) {
    Result<DocumentId> r =
        upload(
            file,
            in ->
                commands.send(
                    new SetLogoCommand(
                        new EmployerId(id),
                        file.getOriginalFilename(),
                        file.getContentType(),
                        file.getSize(),
                        in,
                        actor())));
    return ResultResponses.ok(rulesOnFailure(r, "logo"), d -> new DocumentIdResponse(d.value()));
  }

  @PostMapping("/{id}/images")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> addImage(
      @PathVariable UUID id, @RequestParam("file") MultipartFile file) {
    Result<DocumentId> r =
        upload(
            file,
            in ->
                commands.send(
                    new AddCompanyImageCommand(
                        new EmployerId(id),
                        file.getOriginalFilename(),
                        file.getContentType(),
                        file.getSize(),
                        in,
                        actor())));
    return ResultResponses.created(
        rulesOnFailure(r, "image"),
        d -> URI.create("/api/v1/employers/" + id + "/images/" + d.value()),
        d -> new DocumentIdResponse(d.value()));
  }

  @DeleteMapping("/{id}/images/{documentId}")
  @PreAuthorize(MEMBER)
  public ResponseEntity<Void> removeImage(@PathVariable UUID id, @PathVariable UUID documentId) {
    return ResultResponses.noContent(
        commands.send(
            new RemoveCompanyImageCommand(
                new EmployerId(id), new DocumentId(documentId), actor())));
  }

  // ------------------------------------------------------------------ documents

  @GetMapping("/{id}/documents")
  @PreAuthorize(DOCUMENT_READER)
  public ResponseEntity<?> documents(@PathVariable UUID id) {
    return ResultResponses.ok(
        queries.ask(new ListCompanyDocumentsQuery(new EmployerId(id), actor())),
        list -> list.stream().map(EmployerController::document).toList());
  }

  @PostMapping("/{id}/documents")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> uploadDocument(
      @PathVariable UUID id,
      @RequestParam("file") MultipartFile file,
      @RequestParam(name = "type", required = false) String type,
      @RequestParam(name = "displayName", required = false) String displayName) {
    Actor actor = actor();
    EmployerId employer = new EmployerId(id);
    CompanyDocumentType documentType = documentType(type);
    Result<DocumentId> r =
        upload(
            file,
            in ->
                commands.send(
                    new UploadCompanyDocumentCommand(
                        employer,
                        documentType,
                        displayName,
                        file.getContentType(),
                        file.getSize(),
                        in,
                        actor)));
    DocumentId stored = orFail(rulesOnFailure(r, "document"));
    CompanyDocumentResponse body = documentOf(employer, stored, actor);
    return ResponseEntity.created(
            URI.create("/api/v1/employers/" + id + "/documents/" + stored.value()))
        .body(body);
  }

  @PutMapping("/{id}/documents/{documentId}")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> replaceDocument(
      @PathVariable UUID id,
      @PathVariable UUID documentId,
      @RequestParam("file") MultipartFile file) {
    Actor actor = actor();
    EmployerId employer = new EmployerId(id);
    Result<DocumentId> r =
        upload(
            file,
            in ->
                commands.send(
                    new ReplaceCompanyDocumentCommand(
                        employer,
                        new DocumentId(documentId),
                        file.getOriginalFilename(),
                        file.getContentType(),
                        file.getSize(),
                        in,
                        actor)));
    DocumentId stored = orFail(rulesOnFailure(r, "document"));
    return ResponseEntity.ok(documentOf(employer, stored, actor));
  }

  @DeleteMapping("/{id}/documents/{documentId}")
  @PreAuthorize(MEMBER)
  public ResponseEntity<Void> deleteDocument(@PathVariable UUID id, @PathVariable UUID documentId) {
    return ResultResponses.noContent(
        commands.send(
            new DeleteCompanyDocumentCommand(
                new EmployerId(id), new DocumentId(documentId), actor())));
  }

  @GetMapping("/{id}/documents/{documentId}/url")
  @PreAuthorize(DOCUMENT_READER)
  public ResponseEntity<?> documentUrl(@PathVariable UUID id, @PathVariable UUID documentId) {
    return ResultResponses.ok(
        commands.send(
            new IssueCompanyDocumentUrlCommand(
                new EmployerId(id), new DocumentId(documentId), actor())),
        url -> new SignedUrlResponse(url.toString(), clock.instant().plus(signedUrlTtl)));
  }

  // ------------------------------------------------------------------ members

  @PostMapping("/{id}/members")
  @PreAuthorize(MEMBER)
  public ResponseEntity<?> addMember(@PathVariable UUID id, @RequestBody AddMemberRequest r) {
    if (r.userAccountId() == null) {
      throw new ResultFailureException(EmployerErrors.fieldInvalid("userAccountId"));
    }
    MembershipRole role = memberRole(r.role());
    return ResultResponses.created(
        commands.send(
            new AddMemberCommand(
                new EmployerId(id), new UserAccountId(r.userAccountId()), role, actor())),
        v -> URI.create("/api/v1/employers/" + id + "/members/" + r.userAccountId()),
        v -> Map.of("userAccountId", r.userAccountId(), "role", role.name()));
  }

  @DeleteMapping("/{id}/members/{userAccountId}")
  @PreAuthorize(MEMBER)
  public ResponseEntity<Void> removeMember(
      @PathVariable UUID id, @PathVariable UUID userAccountId) {
    return ResultResponses.noContent(
        commands.send(
            new RemoveMemberCommand(
                new EmployerId(id), new UserAccountId(userAccountId), actor())));
  }

  // ------------------------------------------------------------------ helpers

  private Actor actor() {
    return currentUser.actor();
  }

  /** Functional upload with the part's stream. */
  @FunctionalInterface
  private interface Upload {
    Result<DocumentId> send(InputStream content);
  }

  private static Result<DocumentId> upload(MultipartFile file, Upload upload) {
    try (InputStream in = file.getInputStream()) {
      return upload.send(in);
    } catch (IOException ex) {
      throw new ResultFailureException(EmployerErrors.documentStoreUnavailable());
    }
  }

  /** 415/413 with the BC-03 rules of the purpose (AC-BC05-19). */
  private Result<DocumentId> rulesOnFailure(Result<DocumentId> r, String purpose) {
    if (r.isSuccess()) {
      return r;
    }
    String code = r.error().code();
    HttpStatus status =
        switch (code) {
          case "EMPLOYER_UNSUPPORTED_FILE_TYPE" -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
          case "EMPLOYER_FILE_TOO_LARGE" -> HttpStatus.PAYLOAD_TOO_LARGE;
          default -> null;
        };
    if (status == null) {
      return r;
    }
    Result<UploadRulesDto> rules = queries.ask(new GetUploadRulesQuery());
    if (rules.isFailure()) {
      throw new EmployerProblemException(status, r.error(), Map.of());
    }
    UploadRulesDto.Rule rule =
        switch (purpose) {
          case "logo" -> rules.value().logo();
          case "image" -> rules.value().image();
          default -> rules.value().document();
        };
    throw new EmployerProblemException(
        status,
        r.error(),
        Map.of("allowedTypes", rule.allowedTypes(), "maxBytes", rule.maxBytes()));
  }

  private CompanyDocumentResponse documentOf(EmployerId employer, DocumentId id, Actor actor) {
    List<CompanyDocumentView> all =
        orFail(queries.ask(new ListCompanyDocumentsQuery(employer, actor)));
    return all.stream()
        .filter(d -> d.documentId().equals(id))
        .findFirst()
        .map(EmployerController::document)
        .orElse(new CompanyDocumentResponse(id.value(), null, null, null));
  }

  private static <T> T orFail(Result<T> r) {
    if (r.isFailure()) {
      throw new ResultFailureException(r.error());
    }
    return r.value();
  }

  private static URI uri(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return new URI(raw.trim());
    } catch (URISyntaxException ex) {
      throw new ResultFailureException(EmployerErrors.invalidUrl());
    }
  }

  private static Address address(AddressRequest a) {
    return a == null ? null : new Address(a.governorate(), a.locality(), a.line());
  }

  private static UserText text(TextRequest t) {
    if (t == null || t.text() == null) {
      return null;
    }
    return new UserText(t.text(), orFail(Language.of(t.language())));
  }

  private static CompanyDocumentType documentType(String raw) {
    try {
      return CompanyDocumentType.valueOf(raw);
    } catch (RuntimeException ex) {
      throw new ResultFailureException(EmployerErrors.fieldInvalid("type"));
    }
  }

  private static MembershipRole memberRole(String raw) {
    try {
      return MembershipRole.valueOf(raw);
    } catch (RuntimeException ex) {
      throw new ResultFailureException(EmployerErrors.fieldInvalid("role"));
    }
  }

  private static CompanyDocumentResponse document(CompanyDocumentView d) {
    return new CompanyDocumentResponse(
        d.documentId().value(), d.type(), d.displayName(), d.uploadedAt());
  }

  private static VerificationStatusResponse status(VerificationStatusDto s) {
    return new VerificationStatusResponse(
        s.verificationStatus(), s.requestState(), s.nextStepMessageKey());
  }

  private static CompanyProfileResponse profile(CompanyProfileDto dto) {
    EmployerPublicProfile p = dto.profile();
    return new CompanyProfileResponse(
        p.employerId().value(),
        p.name(),
        p.description(),
        p.descriptionLanguage(),
        p.industryCode(),
        p.companySizeCode(),
        p.governorate(),
        p.locality(),
        p.website(),
        dto.logoUrl() == null ? null : dto.logoUrl().toString(),
        dto.imageUrls().stream().map(URI::toString).toList(),
        p.verifiedBadge());
  }

  private static MyEmployerResponse myEmployer(MyEmployerDto e) {
    return new MyEmployerResponse(
        e.employerId().value(),
        e.companyName(),
        e.status(),
        e.verificationStatus(),
        e.verifiedBadge(),
        e.registrationStep(),
        e.members().stream()
            .map(m ->
                new MyEmployerResponse.Member(m.userAccountId().value(), m.role(), m.addedAt()))
            .toList(),
        e.documents().stream().map(EmployerController::document).toList());
  }

  private static UploadRulesResponse rules(UploadRulesDto r) {
    return new UploadRulesResponse(
        new UploadRulesResponse.Rule(r.logo().allowedTypes(), r.logo().maxBytes()),
        new UploadRulesResponse.ImageRule(
            r.image().allowedTypes(), r.image().maxBytes(), r.maxImages()),
        new UploadRulesResponse.Rule(r.document().allowedTypes(), r.document().maxBytes()));
  }
}
