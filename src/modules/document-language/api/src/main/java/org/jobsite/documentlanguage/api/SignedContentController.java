package org.jobsite.documentlanguage.api;

import jakarta.servlet.http.HttpServletRequest;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.documentlanguage.application.query.ReadSignedContent;
import org.jobsite.documentlanguage.application.query.StreamedContent;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Signed content download of the local HMAC adapter (package §12): the token is the credential.
 * {@code SIGNED_URL_EXPIRED} is answered with 410 here (Q-BC03-PL-02, P3-HTTP-STATUS); every other
 * failure follows Foundations §9.1.
 */
@RestController
@RequestMapping("/api/v1/document-contents")
public class SignedContentController {

  private final QueryBus queries;
  private final ProblemFactory problems;

  public SignedContentController(QueryBus queries, ProblemFactory problems) {
    this.queries = queries;
    this.problems = problems;
  }

  @GetMapping("/{token}")
  @PublicEndpoint
  public ResponseEntity<?> content(
      @PathVariable("token") String token, HttpServletRequest request) {
    Result<StreamedContent> result = queries.ask(new ReadSignedContent(token));
    if (result.isFailure()) {
      Error error = result.error();
      if (DocumentLanguageErrors.SIGNED_URL_EXPIRED.equals(error.code())) {
        return problems.response(HttpStatus.GONE, error.code(), error.message(), request, null);
      }
      throw new ResultFailureException(error);
    }
    StreamedContent content = result.value();
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.parseMediaType(content.contentType()));
    headers.setContentLength(content.sizeBytes());
    headers.setContentDisposition(ContentDisposition.attachment().build());
    headers.setCacheControl("private, no-store");
    return new ResponseEntity<>(new InputStreamResource(content.content()), headers, HttpStatus.OK);
  }
}
