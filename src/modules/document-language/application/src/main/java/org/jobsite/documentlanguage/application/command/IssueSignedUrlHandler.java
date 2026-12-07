package org.jobsite.documentlanguage.application.command;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.SignedUrl;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.policy.SignedUrlPolicy;
import org.jobsite.documentlanguage.domain.port.SignedUrlIssuer;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/** IssueSignedUrl (plan S4; INV-BC03-04, -05): readable documents only, TTL at most 15 min. */
public final class IssueSignedUrlHandler implements CommandHandler<IssueSignedUrl, SignedUrlView> {

  private final StoredDocumentRepository documents;
  private final SignedUrlIssuer signedUrlIssuer;
  private final Clock clock;

  public IssueSignedUrlHandler(
      StoredDocumentRepository documents, SignedUrlIssuer signedUrlIssuer, Clock clock) {
    this.documents = Objects.requireNonNull(documents, "documents");
    this.signedUrlIssuer = Objects.requireNonNull(signedUrlIssuer, "signedUrlIssuer");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<IssueSignedUrl> commandType() {
    return IssueSignedUrl.class;
  }

  @Override
  public Result<SignedUrlView> handle(IssueSignedUrl command) {
    Duration ttl = SignedUrlPolicy.effectiveTtl(command.ttl());
    return documents
        .findById(command.documentId())
        .map(StoredDocument::ensureReadable)
        .orElseGet(() -> Result.failure(DocumentLanguageErrors.notFound()))
        .map(document -> sign(document, ttl));
  }

  private SignedUrlView sign(StoredDocument document, Duration ttl) {
    Instant now = clock.instant();
    SignedUrl url = signedUrlIssuer.issue(document.storageKey(), document.id(), ttl, now);
    return new SignedUrlView(url.url(), url.expiresAt());
  }
}
