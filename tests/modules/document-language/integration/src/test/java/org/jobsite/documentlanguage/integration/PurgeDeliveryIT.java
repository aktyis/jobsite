package org.jobsite.documentlanguage.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.awaitility.Awaitility;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.testing.EnvelopeFactory;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.integration.support.DocumentLanguageIntegrationTest;
import org.jobsite.documentlanguage.integration.support.RealFiles;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Slice S7 — #8 through the kernel inbox → purge → #46 SeekerDataPurged(DLS) in the DLS outbox
 * (package §14.1; Foundations §6.3; INV-07; AC-07).
 */
class PurgeDeliveryIT extends DocumentLanguageIntegrationTest {

  private static final ModuleId JSP = new ModuleId("job-seeker-profile");
  private static final String HANDLER = "document-language.AccountDeletionRequestedSubscriber";
  private static final AtomicLong POSITION = new AtomicLong(System.currentTimeMillis());

  @Autowired MessageTransport transport;

  private final EnvelopeFactory envelopes = new EnvelopeFactory();

  private void deliver(EventEnvelope<AccountDeletionRequested> envelope) {
    transport.deliver(JSP, new OutboxRecord(POSITION.incrementAndGet(), envelope, 0));
  }

  private List<Map<String, Object>> acks(UUID seeker) {
    return jdbc.sql(
            "SELECT event_type, aggregate_type, aggregate_id, correlation_id, causation_id,"
                + " payload ->> 'context' AS context,"
                + " payload #>> '{jobSeekerId}' AS job_seeker_id"
                + " FROM document_language.outbox"
                + " WHERE event_type = 'SeekerDataPurged' AND aggregate_id = :a")
        .param("a", seeker.toString())
        .query()
        .listOfRows();
  }

  @Test
  @DisplayName(
      "T-BC03-I05 AC-BC03-07 #8 delivered twice with the same eventId: one purge, one SeekerDataPurged(DLS) outbox row (aggregateType JobSeeker, causationId = #8 eventId) committed with the row updates")
  void deliveredTwiceOnePurge() {
    UUID seeker = newOwner();
    UUID employer = newOwner();
    List<DocumentId> seekerDocs =
        List.of(
            givenStored(
                OwnerType.JOB_SEEKER,
                seeker,
                DocumentPurpose.CV,
                "cv.pdf",
                RealFiles.textPdf("cv")),
            givenStored(
                OwnerType.JOB_SEEKER,
                seeker,
                DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
                "cert.png",
                RealFiles.pngLogo()),
            givenStored(
                OwnerType.JOB_SEEKER,
                seeker,
                DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
                "diploma.pdf",
                RealFiles.textPdf("diploma")));
    DocumentId employerDoc =
        givenStored(
            OwnerType.EMPLOYER,
            employer,
            DocumentPurpose.COMPANY_DOCUMENT,
            "registration.pdf",
            RealFiles.textPdf("registration"));
    EventEnvelope<AccountDeletionRequested> envelope =
        envelopes.envelope(new AccountDeletionRequested(new JobSeekerId(seeker), Instant.now()));

    deliver(envelope);
    deliver(envelope);

    await(Duration.ofSeconds(20)).until(() -> acks(seeker).size() == 1);
    Awaitility.await()
        .during(Duration.ofMillis(1500))
        .atMost(Duration.ofSeconds(5))
        .until(() -> acks(seeker).size() == 1);

    Map<String, Object> ack = acks(seeker).get(0);
    assertThat(ack.get("aggregate_type")).isEqualTo("JobSeeker");
    assertThat(ack.get("causation_id")).isEqualTo(envelope.eventId());
    assertThat(ack.get("correlation_id")).isEqualTo(envelope.correlationId());
    assertThat(ack.get("context")).isEqualTo("DLS");
    assertThat(ack.get("job_seeker_id")).isEqualTo(seeker.toString());

    for (DocumentId id : seekerDocs) {
      Map<String, Object> row =
          jdbc.sql(
                  "SELECT original_filename, deleted_at FROM document_language.document"
                      + " WHERE document_id = :id")
              .param("id", id.value())
              .query()
              .singleRow();
      assertThat(row.get("deleted_at")).as("deleted_at of %s", id).isNotNull();
      assertThat(row.get("original_filename")).as("filename of %s", id).isNull();
      assertThat(documentStore.find(id)).isEmpty();
    }
    assertThat(documentStore.find(employerDoc)).isPresent();
    assertThat(
            count(
                "SELECT count(*) FROM document_language.inbox"
                    + " WHERE event_id = ? AND handler_name = ? AND status = 'PROCESSED'",
                envelope.eventId(),
                HANDLER))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM document_language.inbox WHERE event_id = ?",
                envelope.eventId()))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-18 AC-BC03-07 a seeker without documents + #8 still gets exactly one SeekerDataPurged(DLS) in the outbox")
  void seekerWithoutDocuments() {
    UUID seeker = newOwner();
    EventEnvelope<AccountDeletionRequested> envelope =
        envelopes.envelope(new AccountDeletionRequested(new JobSeekerId(seeker), Instant.now()));

    deliver(envelope);

    await(Duration.ofSeconds(20)).until(() -> acks(seeker).size() == 1);
    assertThat(acks(seeker).get(0).get("causation_id")).isEqualTo(envelope.eventId());
  }
}
