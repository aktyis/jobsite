package org.jobsite.applicationtracking.application.command;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.application.query.ApplicationViews;
import org.jobsite.applicationtracking.application.query.EmployerApplicationDetail;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.model.ProfileSnapshotBody;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * An employer member opens an application: access checks, SUBMITTED to VIEWED (#41 only if it
 * changed), then the detail with the frozen snapshot and the CV link. The link port signs any
 * document without an ownership check, so it is called last, after every check and the save.
 */
public final class OpenApplicationHandler
    implements CommandHandler<OpenApplication, EmployerApplicationDetail> {

  private static final System.Logger LOG = System.getLogger(OpenApplicationHandler.class.getName());

  private final CommandDependencies d;
  private final EmployerAccess access;
  private final Duration resumeLinkTtl;

  public OpenApplicationHandler(CommandDependencies deps, Duration resumeLinkTtl) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.resumeLinkTtl = Objects.requireNonNull(resumeLinkTtl, "resumeLinkTtl");
    this.access = new EmployerAccess(deps.memberships(), deps.visibility());
  }

  @Override
  public Class<OpenApplication> commandType() {
    return OpenApplication.class;
  }

  @Override
  public Result<EmployerApplicationDetail> handle(OpenApplication command) {
    Optional<Application> found = d.applications().findById(command.applicationId());
    if (found.isEmpty()) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    Application application = found.get();
    Result<EmployerId> employer = access.authorize(command.actor(), application);
    if (employer.isFailure()) {
      return Result.failure(employer.error());
    }
    Result<Void> opened =
        application.open(employer.value(), command.actor().userAccountId(), d.clock().instant());
    if (opened.isFailure()) {
      return Result.failure(opened.error());
    }
    if (!application.domainEvents().isEmpty()) {
      d.applications().save(application);
      ApplicationEvents.publish(d.events(), application);
    }
    Optional<ProfileSnapshotBody> body = d.snapshots().findByApplication(application.id());
    if (body.isEmpty()) {
      // purged between the read and here: the application is gone for the employer
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    return Result.success(
        ApplicationViews.employerDetail(
            application, body.get().profileJson(), resumeUrl(application)));
  }

  /** The signed CV link, or null: no CV, CV deleted later, store down or any failure. */
  private URI resumeUrl(Application application) {
    DocumentId resume = application.submittedProfile().resumeDocumentId();
    if (resume == null) {
      return null;
    }
    try {
      return d.resumeLinks().signedUrl(resume, resumeLinkTtl).orElse(null);
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "resume link unavailable: applicationId="
              + application.id()
              + " error="
              + e.getClass().getSimpleName());
      return null;
    }
  }
}
