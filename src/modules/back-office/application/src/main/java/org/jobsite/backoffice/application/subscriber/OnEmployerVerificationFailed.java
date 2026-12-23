package org.jobsite.backoffice.application.subscriber;

import java.util.Optional;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.model.VerificationCase;
import org.jobsite.backoffice.domain.model.VerificationQueueEntry;
import org.jobsite.backoffice.domain.port.VerificationOfficerPort;
import org.jobsite.backoffice.domain.repository.VerificationQueueRepository;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerVerificationFailed;

/**
 * #21b: the employer joins the verification queue. BC-05 is asked for the open case first (A47): a
 * stale event, whose case was decided meanwhile, queues nothing. When BC-05 cannot be asked the
 * delivery fails so the inbox retries.
 */
public final class OnEmployerVerificationFailed
    implements IntegrationEventHandler<EmployerVerificationFailed> {

  public static final String NAME = "back-office.OnEmployerVerificationFailed";

  private final VerificationQueueRepository queue;
  private final VerificationOfficerPort verification;

  public OnEmployerVerificationFailed(
      VerificationQueueRepository queue, VerificationOfficerPort verification) {
    this.queue = queue;
    this.verification = verification;
  }

  @Override
  public Class<EmployerVerificationFailed> eventType() {
    return EmployerVerificationFailed.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerVerificationFailed> envelope) {
    EmployerVerificationFailed event = envelope.payload();
    Result<Optional<VerificationCase>> open = verification.findOpenCase(event.employerId());
    if (open.isFailure()) {
      return Result.failure(BackOfficeErrors.upstreamUnavailable());
    }
    if (open.value().isEmpty()) {
      return Result.success();
    }
    if (queue.find(event.employerId()).isEmpty()) {
      queue.save(
          VerificationQueueEntry.pending(
              event.employerId(), event.reason(), envelope.occurredAt()));
    }
    return Result.success();
  }
}
