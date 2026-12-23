package org.jobsite.backoffice.application.command;

import java.net.URI;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.policy.AdminAccessPolicy;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/**
 * A short-lived document URL for the officer (BC14-Q03). A command so that it runs in a transaction
 * on the command bus, but it audits nothing, publishes nothing and never stores or logs the URL.
 * Only queued employers are reachable; this is checked before the owner is called.
 */
public final class GetVerificationDocumentUrlHandler
    implements CommandHandler<GetVerificationDocumentUrl, URI> {

  private final AdminCommandSupport support;

  public GetVerificationDocumentUrlHandler(AdminCommandSupport support) {
    this.support = support;
  }

  @Override
  public Class<GetVerificationDocumentUrl> commandType() {
    return GetVerificationDocumentUrl.class;
  }

  @Override
  public Result<URI> handle(GetVerificationDocumentUrl c) {
    var d = support.deps();
    Result<Void> access = AdminAccessPolicy.check(c.actor(), AdminArea.VERIFICATION);
    if (access.isFailure()) {
      return Result.failure(access.error());
    }
    if (d.verificationQueue().find(c.employerId()).isEmpty()) {
      return Result.failure(BackOfficeErrors.notInQueue());
    }
    Result<URI> url =
        d.verification().documentUrl(c.employerId(), c.documentId(), c.actor().userAccountId());
    if (url.isFailure()) {
      return Result.failure(url.error());
    }
    return url;
  }
}
