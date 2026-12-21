package org.jobsite.jobseekerprofile.application.command;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.SignedUrl;
import org.jobsite.jobseekerprofile.domain.port.DocumentStore;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Handles {@link IssueSupplementaryDocumentUrlCommand}. */
public final class IssueSupplementaryDocumentUrlHandler
    implements CommandHandler<IssueSupplementaryDocumentUrlCommand, URI> {

  /** TTL of a supplementary document URL (US-18). */
  public static final Duration TTL = IssueSupplementaryDocumentUrlCommand.TTL;

  private final JobSeekerRepository seekers;
  private final DocumentStore documents;

  public IssueSupplementaryDocumentUrlHandler(
      JobSeekerRepository seekers, DocumentStore documents) {
    this.seekers = seekers;
    this.documents = documents;
  }

  @Override
  public Class<IssueSupplementaryDocumentUrlCommand> commandType() {
    return IssueSupplementaryDocumentUrlCommand.class;
  }

  @Override
  public Result<URI> handle(IssueSupplementaryDocumentUrlCommand c) {
    Optional<JobSeeker> seeker = seekers.findById(c.owner());
    if (seeker.isEmpty()) {
      return Result.failure(JobSeekerProfileErrors.documentNotFound());
    }
    JobSeeker s = seeker.get();
    Actor r = c.requester() == null ? Actor.guest() : c.requester();
    boolean owner =
        r.userAccountId() != null && r.userAccountId().value().equals(c.owner().value());
    boolean admin = r.hasRole(Role.ADMIN);
    boolean employer = r.hasAnyRole(Role.EMPLOYER_OWNER, Role.EMPLOYER_RECRUITER);
    if (!owner && !admin && !(employer && s.visibleToEmployers())) {
      return Result.failure(JobSeekerProfileErrors.notVisible());
    }
    if (s.findDocument(c.documentId()).isEmpty()) {
      return Result.failure(JobSeekerProfileErrors.documentNotFound());
    }
    return documents.signedUrl(c.documentId(), TTL).map(SignedUrl::url);
  }
}
