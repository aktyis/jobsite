package org.jobsite.employer.application.command;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Signed URL of a document of the employer for the officer (BC-14 checks the role). */
public final class IssueVerificationDocumentUrlHandler
    implements CommandHandler<IssueVerificationDocumentUrlCommand, URI> {

  private static final System.Logger DEFAULT_LOG =
      System.getLogger(IssueVerificationDocumentUrlHandler.class.getName());

  private final EmployerRepository employers;
  private final DocumentStore documents;
  private final Duration ttl;
  private final System.Logger log;

  public IssueVerificationDocumentUrlHandler(
      EmployerRepository employers, DocumentStore documents, Duration ttl) {
    this(employers, documents, ttl, DEFAULT_LOG);
  }

  /** With an explicit logger (unit tests: the officer trace of Appendix C item 3). */
  IssueVerificationDocumentUrlHandler(
      EmployerRepository employers, DocumentStore documents, Duration ttl, System.Logger log) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.documents = Objects.requireNonNull(documents, "documents");
    this.ttl = Objects.requireNonNull(ttl, "ttl");
    this.log = Objects.requireNonNull(log, "log");
  }

  @Override
  public Class<IssueVerificationDocumentUrlCommand> commandType() {
    return IssueVerificationDocumentUrlCommand.class;
  }

  @Override
  public Result<URI> handle(IssueVerificationDocumentUrlCommand c) {
    Result<Employer> loaded = Employers.load(employers, c.employerId());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    Result<URI> url =
        IssueCompanyDocumentUrlHandler.signed(documents, ttl, loaded.value(), c.documentId());
    url.onSuccess(u ->
        log.log(
            System.Logger.Level.INFO,
            "officer {0} opened document {1} of employer {2}",
            c.officerId(),
            c.documentId(),
            c.employerId()));
    return url;
  }
}
