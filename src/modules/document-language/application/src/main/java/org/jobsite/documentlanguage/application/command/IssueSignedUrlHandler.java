package org.jobsite.documentlanguage.application.command;

import java.time.Duration;
import java.time.Instant;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.SignedUrl;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.policy.SignedUrlPolicy;

/** IssueSignedUrl (plan S4; INV-BC03-04, -05): readable documents only, TTL at most 15 min. */
public final class IssueSignedUrlHandler implements CommandHandler<IssueSignedUrl, SignedUrlView> {

  private final DocumentLanguageDependencies deps;

  public IssueSignedUrlHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<IssueSignedUrl> commandType() {
    return IssueSignedUrl.class;
  }

  @Override
  public Result<SignedUrlView> handle(IssueSignedUrl command) {
    Duration ttl = SignedUrlPolicy.effectiveTtl(command.ttl());
    return deps.documents()
        .findById(command.documentId())
        .map(StoredDocument::ensureReadable)
        .orElseGet(() -> Result.failure(DocumentLanguageErrors.notFound()))
        .map(document -> sign(document, ttl));
  }

  private SignedUrlView sign(StoredDocument document, Duration ttl) {
    Instant now = deps.clock().instant();
    SignedUrl url = deps.signedUrlIssuer().issue(document.storageKey(), document.id(), ttl, now);
    return new SignedUrlView(url.url(), url.expiresAt());
  }
}
