package org.jobsite.documentlanguage.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.application.command.PurgeSeekerDocumentsCommand;
import org.jobsite.documentlanguage.application.command.PurgeSeekerDocumentsHandler;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;

/**
 * #8 AccountDeletionRequested → PurgeSeekerDocuments → #46 SeekerDataPurged(DLS) (package §14.1,
 * §9.1 {@code AccountDeletionRequestedSubscriber}; Saga 1 step 3f). One inbox transaction; the ack
 * is published even when no document remains (R-SAGA-2). Failures are always kind UNAVAILABLE
 * (retried, never REJECTED). The envelope gets aggregateType {@code JobSeeker}, causationId = the
 * #8 eventId and its correlationId from the kernel (K-44).
 */
public final class OnAccountDeletionRequested
    implements IntegrationEventHandler<AccountDeletionRequested> {

  public static final String NAME = "document-language.AccountDeletionRequestedSubscriber";

  private final PurgeSeekerDocumentsHandler purge;
  private final DocumentLanguageDependencies deps;

  public OnAccountDeletionRequested(
      PurgeSeekerDocumentsHandler purge, DocumentLanguageDependencies deps) {
    this.purge = Objects.requireNonNull(purge, "purge");
    this.deps = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<AccountDeletionRequested> eventType() {
    return AccountDeletionRequested.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<AccountDeletionRequested> envelope) {
    AccountDeletionRequested event = envelope.payload();
    Result<Integer> purged =
        purge.handle(new PurgeSeekerDocumentsCommand(event.jobSeekerId(), envelope.eventId()));
    if (purged.isFailure()) {
      return Result.failure(purged.error());
    }
    deps.events()
        .publish(
            new SeekerDataPurged(event.jobSeekerId(), PurgeContext.DLS, deps.clock().instant()));
    return Result.success();
  }
}
