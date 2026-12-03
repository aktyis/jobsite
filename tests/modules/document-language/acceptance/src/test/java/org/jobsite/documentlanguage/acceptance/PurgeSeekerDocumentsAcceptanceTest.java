package org.jobsite.documentlanguage.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.documentlanguage.acceptance.support.Codes.STORAGE_UNAVAILABLE;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.EMPLOYER;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.OTHER_SEEKER;
import static org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness.SEEKER;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.documentlanguage.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.documentlanguage.acceptance.support.DocumentLanguageHarness;
import org.jobsite.documentlanguage.acceptance.support.Fixtures;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 — #8 AccountDeletionRequested → PurgeSeekerDocuments → #46 SeekerDataPurged(DLS)
 * (package §14.1 worked slice; INV-07; AC-07; Saga Catalog §2.2 step 3f,
 * T-SAGA-AccountDeletion-18). The envelope fields set by the outbox (aggregateType, causationId)
 * are asserted in T-BC03-I05.
 */
@Tag("BC-03")
class PurgeSeekerDocumentsAcceptanceTest {

  private final DocumentLanguageHarness dls = new DocumentLanguageHarness();

  private List<DocumentId> givenThreeSeekerDocsAndOneEmployerDoc() {
    DocumentId cv = dls.givenSeekerCv("cv-ahmad.pdf", Fixtures.pdf("cv"));
    DocumentId supp1 =
        dls.givenStored(
            OwnerType.JOB_SEEKER,
            SEEKER,
            DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
            "certificate.pdf",
            Fixtures.pdf("certificate"));
    DocumentId supp2 =
        dls.givenStored(
            OwnerType.JOB_SEEKER,
            SEEKER,
            DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
            "diploma.png",
            Fixtures.png("diploma"));
    DocumentId employerDoc =
        dls.givenStored(
            OwnerType.EMPLOYER,
            EMPLOYER,
            DocumentPurpose.COMPANY_DOCUMENT,
            "registration.pdf",
            Fixtures.pdf("registration"));
    return List.of(cv, supp1, supp2, employerDoc);
  }

  @Test
  @DisplayName(
      "T-BC03-A12 AC-BC03-07 INV-BC03-07 #8 with 3 seeker docs + 1 employer doc: 3 blobs deleted, filenames null, deletedAt set, employer doc untouched, one SeekerDataPurged(JobSeekerId, DLS, now)")
  void purge() {
    List<DocumentId> docs = givenThreeSeekerDocsAndOneEmployerDoc();
    List<DocumentId> seekerDocs = docs.subList(0, 3);
    DocumentId employerDoc = docs.get(3);
    dls.clock.advance(Duration.ofHours(1));
    Instant now = dls.clock.instant();

    assertSuccess(dls.deliver(dls.accountDeletionRequested(SEEKER)));

    for (DocumentId id : seekerDocs) {
      StoredDocument row = dls.row(id);
      assertThat(row.deletedAt()).as("deletedAt of %s", id).isEqualTo(now);
      assertThat(row.originalFilename()).as("filename of %s", id).isNull();
      assertThat(dls.blobs.contains(row.storageKey())).as("blob of %s", id).isFalse();
      assertThat(dls.store.find(id)).isEmpty();
    }
    StoredDocument employer = dls.row(employerDoc);
    assertThat(employer.deletedAt()).isNull();
    assertThat(employer.originalFilename()).isEqualTo("registration.pdf");
    assertThat(dls.blobs.contains(employer.storageKey())).isTrue();
    assertThat(dls.store.find(employerDoc)).isPresent();

    assertThat(dls.events.events())
        .singleElement()
        .isEqualTo(new SeekerDataPurged(new JobSeekerId(SEEKER), PurgeContext.DLS, now));
  }

  @Test
  @DisplayName("AC-BC03-07 documents of another seeker are untouched by the purge")
  void otherSeekerUntouched() {
    DocumentId other =
        dls.givenStored(
            OwnerType.JOB_SEEKER, OTHER_SEEKER, DocumentPurpose.CV, "other.pdf", Fixtures.pdf("o"));
    dls.givenSeekerCv("cv.pdf", Fixtures.pdf("cv"));

    assertSuccess(dls.deliver(dls.accountDeletionRequested(SEEKER)));

    assertThat(dls.store.find(other)).isPresent();
    assertThat(dls.row(other).originalFilename()).isEqualTo("other.pdf");
  }

  @Test
  @DisplayName(
      "T-BC03-A13 AC-BC03-07 when a blob delete fails, the subscriber fails with STORAGE_UNAVAILABLE kind UNAVAILABLE (inbox FAILED, retried, never REJECTED) and no ack is published")
  void blobDeleteFails() {
    givenThreeSeekerDocsAndOneEmployerDoc();
    dls.blobs.failDeletesAfter(1);

    assertFailure(
        dls.deliver(dls.accountDeletionRequested(SEEKER)),
        STORAGE_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);

    assertThat(dls.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC03-A13 AC-BC03-07 the retry of the same envelope after the storage is back purges everything and publishes exactly one ack")
  void retryAfterFailure() {
    List<DocumentId> docs = givenThreeSeekerDocsAndOneEmployerDoc();
    EventEnvelope<AccountDeletionRequested> envelope = dls.accountDeletionRequested(SEEKER);
    dls.blobs.failDeletesAfter(1);
    assertFailure(dls.deliver(envelope), STORAGE_UNAVAILABLE);
    dls.blobs.failDeletesAfter(-1);

    assertSuccess(dls.deliver(envelope));

    for (DocumentId id : docs.subList(0, 3)) {
      assertThat(dls.row(id).deletedAt()).isNotNull();
      assertThat(dls.row(id).originalFilename()).isNull();
      assertThat(dls.blobs.contains(dls.row(id).storageKey())).isFalse();
    }
    assertThat(dls.events.eventsOfType(SeekerDataPurged.class)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-18 AC-BC03-07 R-SAGA-2 an already purged seeker + #8 with a new eventId (STALLED re-publish) succeeds and publishes exactly one more #46(DLS)")
  void republishAfterPurge() {
    dls.givenSeekerCv("cv.pdf", Fixtures.pdf("cv"));
    assertSuccess(dls.deliver(dls.accountDeletionRequested(SEEKER)));
    dls.events.clear();
    dls.clock.advance(Duration.ofDays(3));

    assertSuccess(dls.deliver(dls.accountDeletionRequested(SEEKER)));

    assertThat(dls.events.events())
        .singleElement()
        .isEqualTo(
            new SeekerDataPurged(new JobSeekerId(SEEKER), PurgeContext.DLS, dls.clock.instant()));
  }

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-18 AC-BC03-07 R-SAGA-2 an unknown seeker (no documents) + #8 succeeds and publishes exactly one #46(DLS)")
  void unknownSeeker() {
    assertSuccess(dls.deliver(dls.accountDeletionRequested(OTHER_SEEKER)));

    assertThat(dls.events.events())
        .singleElement()
        .isEqualTo(
            new SeekerDataPurged(
                new JobSeekerId(OTHER_SEEKER), PurgeContext.DLS, dls.clock.instant()));
  }

  @Test
  @DisplayName(
      "T-SAGA-AccountDeletion-18 R-SAGA-2 variant: storage unavailable → Failure kind UNAVAILABLE, no ack, never a business rejection")
  void storageUnavailableVariant() {
    dls.givenSeekerCv("cv.pdf", Fixtures.pdf("cv"));
    dls.blobs.failDeletesAfter(0);

    assertFailure(
        dls.deliver(dls.accountDeletionRequested(SEEKER)),
        STORAGE_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);

    assertThat(dls.events.events()).isEmpty();
  }
}
