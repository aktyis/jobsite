package org.jobsite.documentlanguage.api;

import java.io.IOException;
import java.time.Duration;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.application.query.ReadPublicContent;
import org.jobsite.documentlanguage.application.query.StreamedContent;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public company logos and images for guests (package §12; INV-BC03-05, AC-BC03-13). Unknown,
 * deleted and private documents all give 404 {@code DOCUMENT_LANGUAGE_NOT_FOUND}.
 */
@RestController
@RequestMapping("/api/v1/public-documents")
public class PublicDocumentController {

  private static final java.util.Set<String> INLINE_TYPES =
      java.util.Set.of("image/png", "image/jpeg");

  private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofDays(1)).cachePublic();

  private final QueryBus queries;

  public PublicDocumentController(QueryBus queries) {
    this.queries = queries;
  }

  @GetMapping("/{documentId}")
  @PublicEndpoint
  public ResponseEntity<?> content(
      @PathVariable("documentId") String documentId,
      @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch)
      throws IOException {
    Result<DocumentId> id = DocumentId.of(documentId);
    if (id.isFailure()) {
      throw new ResultFailureException(DocumentLanguageErrors.notFound());
    }
    Result<StreamedContent> result = queries.ask(new ReadPublicContent(id.value()));
    if (result.isFailure()) {
      throw new ResultFailureException(result.error());
    }
    StreamedContent content = result.value();
    String etag = "\"" + content.sha256() + "\"";
    if (matches(ifNoneMatch, content.sha256())) {
      content.content().close();
      return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(CACHE).build();
    }
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.parseMediaType(content.contentType()));
    headers.setContentLength(content.sizeBytes());
    // Defence in depth (code review S3): only raster images are ever rendered inline.
    headers.setContentDisposition(
        INLINE_TYPES.contains(content.contentType())
            ? ContentDisposition.inline().build()
            : ContentDisposition.attachment().build());
    headers.setCacheControl(CACHE);
    headers.setETag(etag);
    return new ResponseEntity<>(new InputStreamResource(content.content()), headers, HttpStatus.OK);
  }

  static boolean matches(String ifNoneMatch, String sha256) {
    if (ifNoneMatch == null) {
      return false;
    }
    for (String tag : ifNoneMatch.split(",", -1)) {
      String t = tag.trim();
      if (t.equals("*") || t.replace("W/", "").replace("\"", "").equals(sha256)) {
        return true;
      }
    }
    return false;
  }
}
