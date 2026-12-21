package org.jobsite.jobseekerprofile.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.api.dto.ParseSuggestionsResponse;
import org.jobsite.jobseekerprofile.api.dto.RenameDocumentRequest;
import org.jobsite.jobseekerprofile.api.dto.ResumeResponse;
import org.jobsite.jobseekerprofile.api.dto.SignedUrlResponse;
import org.jobsite.jobseekerprofile.api.dto.SuggestionDecisionsRequest;
import org.jobsite.jobseekerprofile.api.dto.SupplementaryDocumentResponse;
import org.jobsite.jobseekerprofile.api.dto.UploadRulesResponse;
import org.jobsite.jobseekerprofile.application.command.AddSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.ApplyParseSuggestionsCommand;
import org.jobsite.jobseekerprofile.application.command.CorrectedField;
import org.jobsite.jobseekerprofile.application.command.DeleteSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.IssueSupplementaryDocumentUrlCommand;
import org.jobsite.jobseekerprofile.application.command.RenameSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.UploadResumeCommand;
import org.jobsite.jobseekerprofile.application.query.GetMyProfileQuery;
import org.jobsite.jobseekerprofile.application.query.GetUploadRulesQuery;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.jobsite.jobseekerprofile.application.query.UploadRulesDto;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.policy.UploadRules;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** CV, CV suggestions, supplementary documents and upload rules (package §12, US-05..07). */
@RestController
@RequestMapping("/api/v1/job-seekers")
public class SeekerDocumentController {

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;
  private final ObjectMapper json;
  private final Clock clock;

  public SeekerDocumentController(
      CommandBus commands,
      QueryBus queries,
      CurrentUser currentUser,
      ObjectMapper json,
      Clock clock) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
    this.json = Objects.requireNonNull(json, "json");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  private JobSeekerId me() {
    return Outcomes.me(currentUser);
  }

  private MyProfileDto profile(JobSeekerId id) {
    return Outcomes.value(queries.ask(new GetMyProfileQuery(id)));
  }

  private UploadRulesDto rules() {
    return Outcomes.value(queries.ask(new GetUploadRulesQuery()));
  }

  /** 415 / 413 with {@code allowedTypes} and {@code maxBytes} (Q-BC04-PL-09). */
  private <T> T uploaded(Result<T> r, boolean resume) {
    if (r.isFailure()) {
      Error e = r.error();
      HttpStatus status =
          switch (e.code()) {
            case JobSeekerProfileErrors.UNSUPPORTED_FILE_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            case JobSeekerProfileErrors.FILE_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            default -> null;
          };
      if (status != null) {
        UploadRulesDto all = rules();
        UploadRules rule = resume ? all.resume() : all.supplementary();
        throw Outcomes.problem(
            status,
            e,
            Map.of("allowedTypes", rule.allowedContentTypes(), "maxBytes", rule.maxBytes()));
      }
    }
    return Outcomes.value(r);
  }

  private static InputStream content(MultipartFile file) {
    try {
      return file.getInputStream();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @PostMapping("/me/resume")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ResponseEntity<ResumeResponse> uploadResume(@RequestParam("file") MultipartFile file) {
    JobSeekerId id = me();
    ResumeId resumeId =
        uploaded(
            commands.send(
                new UploadResumeCommand(
                    id,
                    file.getOriginalFilename(),
                    file.getContentType(),
                    file.getSize(),
                    content(file))),
            true);
    MyProfileDto.CurrentResume current = profile(id).currentResume();
    return ResponseEntity.created(URI.create("/api/v1/job-seekers/me/resume"))
        .body(
            new ResumeResponse(
                resumeId.value(),
                current == null ? null : current.fileType(),
                current == null ? null : current.uploadedAt()));
  }

  @GetMapping("/me/upload-rules")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public UploadRulesResponse uploadRules() {
    UploadRulesDto r = rules();
    return new UploadRulesResponse(rule(r.resume()), rule(r.supplementary()));
  }

  private static UploadRulesResponse.Rule rule(UploadRules r) {
    return new UploadRulesResponse.Rule(r.allowedContentTypes(), r.maxBytes());
  }

  @GetMapping("/me/parse-suggestions")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ParseSuggestionsResponse parseSuggestions() {
    MyProfileDto p = profile(me());
    return new ParseSuggestionsResponse(
        p.currentResume() == null ? null : p.currentResume().resumeId().value(),
        p.parseFailed(),
        p.pendingSuggestions().stream()
            .map(s ->
                new ParseSuggestionsResponse.Field(
                    s.fieldId(),
                    s.section(),
                    s.rawValue(),
                    s.normalizedValue(),
                    s.confidence(),
                    s.needsReview()))
            .toList());
  }

  @PostMapping("/me/parse-suggestions/decisions")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public JsonNode decideSuggestions(@RequestBody SuggestionDecisionsRequest body, Locale locale) {
    JobSeekerId id = me();
    List<CorrectedField> corrected =
        body.corrected() == null
            ? List.of()
            : body.corrected().stream()
                .map(c -> new CorrectedField(c.fieldId(), c.value()))
                .toList();
    Outcomes.value(
        commands.send(
            new ApplyParseSuggestionsCommand(
                id,
                body.accepted() == null ? List.of() : body.accepted(),
                corrected,
                body.rejected() == null ? List.of() : body.rejected())));
    return Outcomes.myProfile(json, profile(id), locale);
  }

  @PostMapping("/me/supplementary-documents")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ResponseEntity<SupplementaryDocumentResponse> addDocument(
      @RequestParam("file") MultipartFile file,
      @RequestParam(value = "displayName", required = false) String displayName) {
    JobSeekerId id = me();
    String name = displayName == null ? file.getOriginalFilename() : displayName;
    DocumentId documentId =
        uploaded(
            commands.send(
                new AddSupplementaryDocumentCommand(
                    id, name, file.getContentType(), file.getSize(), content(file))),
            false);
    return ResponseEntity.created(
            URI.create("/api/v1/job-seekers/me/supplementary-documents/" + documentId.value()))
        .body(document(id, documentId));
  }

  private SupplementaryDocumentResponse document(JobSeekerId id, DocumentId documentId) {
    return profile(id).supplementaryDocuments().stream()
        .filter(d -> d.documentId().equals(documentId))
        .findFirst()
        .map(d ->
            new SupplementaryDocumentResponse(
                d.documentId().value(), d.displayName(), d.uploadedAt()))
        .orElse(new SupplementaryDocumentResponse(documentId.value(), null, null));
  }

  @PatchMapping("/me/supplementary-documents/{documentId}")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public SupplementaryDocumentResponse renameDocument(
      @PathVariable UUID documentId, @RequestBody RenameDocumentRequest body) {
    JobSeekerId id = me();
    DocumentId doc = new DocumentId(documentId);
    Outcomes.value(
        commands.send(new RenameSupplementaryDocumentCommand(id, doc, body.displayName())));
    return document(id, doc);
  }

  @DeleteMapping("/me/supplementary-documents/{documentId}")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ResponseEntity<Void> deleteDocument(@PathVariable UUID documentId) {
    Outcomes.value(
        commands.send(new DeleteSupplementaryDocumentCommand(me(), new DocumentId(documentId))));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/{jobSeekerId}/supplementary-documents/{documentId}/url")
  @PreAuthorize("hasAnyRole('JOB_SEEKER', 'EMPLOYER_OWNER', 'EMPLOYER_RECRUITER', 'ADMIN')")
  public SignedUrlResponse documentUrl(
      @PathVariable UUID jobSeekerId, @PathVariable UUID documentId) {
    Instant issuedAt = clock.instant();
    URI url =
        Outcomes.value(
            commands.send(
                new IssueSupplementaryDocumentUrlCommand(
                    new JobSeekerId(jobSeekerId),
                    new DocumentId(documentId),
                    currentUser.actor())));
    return new SignedUrlResponse(
        url.toString(), issuedAt.plus(IssueSupplementaryDocumentUrlCommand.TTL));
  }
}
