package org.jobsite.jobposting.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.application.command.PartnerImportService;
import org.jobsite.partnerintegration.contracts.events.JobImportedFromPartner;

/**
 * #35 JobImportedFromPartner (Saga §6 step 3). A business failure is returned, so the kernel inbox
 * records the event REJECTED (KF-2) with {@code "CODE: message"}; this class also counts it
 * (G-XQ-41) and logs one WARN with ids and the code only, never advert text or the source name.
 */
public final class JobImportedFromPartnerSubscriber
    implements IntegrationEventHandler<JobImportedFromPartner> {

  public static final String NAME = "job-posting.JobImportedFromPartnerSubscriber";
  private static final System.Logger LOG =
      System.getLogger(JobImportedFromPartnerSubscriber.class.getName());

  private final PartnerImportService importer;
  private final ImportRejectionMetrics metrics;

  public JobImportedFromPartnerSubscriber(
      PartnerImportService importer, ImportRejectionMetrics metrics) {
    this.importer = Objects.requireNonNull(importer, "importer");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  public Class<JobImportedFromPartner> eventType() {
    return JobImportedFromPartner.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobImportedFromPartner> envelope) {
    JobImportedFromPartner e = envelope.payload();
    Result<Void> result =
        importer.importJob(
            e.partnerId(), e.externalJobRef(), e.canonicalJob(), e.sourceUrl(), e.sourceName());
    if (result.isFailure() && result.error().kind() != ErrorKind.UNAVAILABLE) {
      metrics.recordRejected(result.error().code());
      LOG.log(
          System.Logger.Level.WARNING,
          "partner import rejected: eventId={0} partnerId={1} externalJobRef={2} code={3}",
          envelope.eventId(),
          e.partnerId().value(),
          e.externalJobRef(),
          result.error().code());
    }
    return result;
  }
}
