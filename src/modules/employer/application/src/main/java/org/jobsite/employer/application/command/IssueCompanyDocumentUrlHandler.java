package org.jobsite.employer.application.command;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.SignedUrl;
import org.jobsite.employer.domain.policy.EmployerAccess;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;

/**
 * Signed URL of a company document (package query {@code GetCompanyDocumentUrl}, Q-BC05-P05): the
 * OWNER of the employer, ADMIN or VERIFICATION_OFFICER only (INV-04), document of that employer.
 */
public final class IssueCompanyDocumentUrlHandler
    implements CommandHandler<IssueCompanyDocumentUrlCommand, URI> {

  private final EmployerRepository employers;
  private final DocumentStore documents;
  private final Duration ttl;

  public IssueCompanyDocumentUrlHandler(
      EmployerRepository employers, DocumentStore documents, Duration ttl) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.documents = Objects.requireNonNull(documents, "documents");
    this.ttl = Objects.requireNonNull(ttl, "ttl");
  }

  @Override
  public Class<IssueCompanyDocumentUrlCommand> commandType() {
    return IssueCompanyDocumentUrlCommand.class;
  }

  @Override
  public Result<URI> handle(IssueCompanyDocumentUrlCommand c) {
    Result<Employer> loaded = Employers.load(employers, c.id());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    Employer e = loaded.value();
    return EmployerAccess.requireDocumentReader(e, c.actor())
        .flatMap(v -> signed(documents, ttl, e, c.documentId()));
  }

  static Result<URI> signed(
      DocumentStore documents,
      Duration ttl,
      Employer e,
      org.jobsite.buildingblocks.sharedkernel.DocumentId id) {
    if (e.document(id).isEmpty()) {
      return Result.failure(EmployerErrors.documentNotFound());
    }
    return documents.signedUrl(id, ttl).map(SignedUrl::url);
  }
}
