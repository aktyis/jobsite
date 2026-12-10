package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.DOCX;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.PDF;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.PNG;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.application.command.AddSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeProfileVisibilityCommand;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.DeleteSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.application.command.IssueSupplementaryDocumentUrlCommand;
import org.jobsite.jobseekerprofile.application.command.RenameSupplementaryDocumentCommand;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;
import org.jobsite.jobseekerprofile.domain.model.SeekerDocumentPurpose;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — supplementary documents (US-18; INV-BC04-07, -17). The signed-URL read is a command
 * without state change ({@code IssueSupplementaryDocumentUrlCommand}, package query {@code
 * GetSupplementaryDocumentUrl}), because BC-03 {@code signedUrl} is a command and a query handler
 * cannot send (K-42; same decision as Q-BC05-P05).
 */
@Tag("BC-04")
class SupplementaryDocumentsAcceptanceTest {

  private static final Actor RECRUITER =
      TestActors.employerRecruiter(
          new UserAccountId(UUID.fromString("00000000-0000-4000-a000-0000000e0e01")));

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  private Result<DocumentId> add(JobSeekerId id, String name, String type, long size) {
    return jsp.bus.send(
        new AddSupplementaryDocumentCommand(
            id, name, type, size, new ByteArrayInputStream(JobSeekerProfileHarness.bytes(name))));
  }

  private Result<URI> url(JobSeekerId owner, DocumentId doc, Actor requester) {
    return jsp.bus.send(new IssueSupplementaryDocumentUrlCommand(owner, doc, requester));
  }

  private JobSeekerId seekerWithCertificate() {
    JobSeekerId id = jsp.givenActiveSeeker();
    assertSuccess(add(id, "Forklift certificate", PDF, 200_000));
    return id;
  }

  private DocumentId onlyDocument(JobSeekerId id) {
    return jsp.profile(id).supplementaryDocuments().get(0).documentId();
  }

  @Test
  @DisplayName(
      "AC-BC04-40 the owner uploads a certificate: stored with purpose SUPPLEMENTARY and listed with its display name")
  void upload() {
    JobSeekerId id = jsp.givenActiveSeeker();

    DocumentId doc = assertSuccess(add(id, "Forklift certificate", PNG, 300_000));

    assertThat(jsp.documents.stored())
        .singleElement()
        .satisfies(s -> {
          assertThat(s.purpose()).isEqualTo(SeekerDocumentPurpose.SUPPLEMENTARY);
          assertThat(s.owner()).isEqualTo(id);
          assertThat(s.documentId()).isEqualTo(doc);
        });
    assertThat(jsp.profile(id).supplementaryDocuments())
        .extracting(d -> d.documentId(), d -> d.displayName())
        .containsExactly(org.assertj.core.groups.Tuple.tuple(doc, "Forklift certificate"));
  }

  @Test
  @DisplayName(
      "AC-BC04-40 INV-BC04-17 the SUPPLEMENTARY policy comes from BC-03: a DOCX → _UNSUPPORTED_FILE_TYPE; store unavailable → _DOCUMENT_STORE_UNAVAILABLE")
  void uploadRejected() {
    JobSeekerId id = jsp.givenActiveSeeker();

    assertFailure(add(id, "letter", DOCX, 1000), Codes.UNSUPPORTED_FILE_TYPE);
    jsp.documents.setUnavailable(true);
    assertFailure(
        add(id, "letter", PDF, 1000), Codes.DOCUMENT_STORE_UNAVAILABLE, ErrorKind.UNAVAILABLE);

    assertThat(jsp.profile(id).supplementaryDocuments()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-40 rename changes the display name; a blank name → _FIELD_INVALID; an unknown document → _DOCUMENT_NOT_FOUND")
  void rename() {
    JobSeekerId id = seekerWithCertificate();
    DocumentId doc = onlyDocument(id);

    assertSuccess(jsp.bus.send(new RenameSupplementaryDocumentCommand(id, doc, "Safety cert")));
    assertFailure(
        jsp.bus.send(new RenameSupplementaryDocumentCommand(id, doc, " ")), Codes.FIELD_INVALID);
    assertFailure(
        jsp.bus.send(
            new RenameSupplementaryDocumentCommand(
                id, new DocumentId(UUID.fromString("00000000-0000-4000-a000-0000000d0c99")), "x")),
        Codes.DOCUMENT_NOT_FOUND,
        ErrorKind.NOT_FOUND);

    assertThat(jsp.profile(id).supplementaryDocuments())
        .extracting(d -> d.displayName())
        .containsExactly("Safety cert");
  }

  @Test
  @DisplayName(
      "AC-BC04-40 delete calls DocumentStore.delete and removes the entry; deleting it again → _DOCUMENT_NOT_FOUND")
  void delete() {
    JobSeekerId id = seekerWithCertificate();
    DocumentId doc = onlyDocument(id);

    assertSuccess(jsp.bus.send(new DeleteSupplementaryDocumentCommand(id, doc)));

    assertThat(jsp.documents.deleted()).containsExactly(doc);
    assertThat(jsp.profile(id).supplementaryDocuments()).isEmpty();
    assertFailure(
        jsp.bus.send(new DeleteSupplementaryDocumentCommand(id, doc)), Codes.DOCUMENT_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "T-BC04-A16 AC-BC04-42 a PRIVATE seeker: EMPLOYER_RECRUITER → _NOT_VISIBLE (FORBIDDEN); the owner gets a signed URL with a 5 min TTL")
  void privateSeeker() {
    JobSeekerId id = seekerWithCertificate();
    DocumentId doc = onlyDocument(id);
    assertSuccess(jsp.bus.send(new ChangeProfileVisibilityCommand(id, ProfileVisibility.PRIVATE)));

    assertFailure(url(id, doc, RECRUITER), Codes.NOT_VISIBLE, ErrorKind.FORBIDDEN);
    URI owner = assertSuccess(url(id, doc, JobSeekerProfileHarness.seekerActor(id)));

    assertThat(owner.toString()).isEqualTo("https://files.test/" + doc.value() + "?ttl=300");
  }

  @Test
  @DisplayName(
      "AC-BC04-42 a PUBLIC + ACTIVE seeker: the employer gets a signed URL; ADMIN always does")
  void publicSeeker() {
    JobSeekerId id = seekerWithCertificate();
    DocumentId doc = onlyDocument(id);

    assertSuccess(url(id, doc, RECRUITER));
    assertSuccess(jsp.bus.send(new ChangeProfileVisibilityCommand(id, ProfileVisibility.PRIVATE)));
    assertSuccess(url(id, doc, TestActors.admin(true)));
  }

  @Test
  @DisplayName(
      "AC-BC04-42 INV-BC04-07 a DEACTIVATED seeker's documents are not served to employers (_NOT_VISIBLE); an unknown document → _DOCUMENT_NOT_FOUND")
  void deactivatedOrUnknown() {
    JobSeekerId id = seekerWithCertificate();
    DocumentId doc = onlyDocument(id);
    assertSuccess(jsp.bus.send(new DeactivateJobSeekerCommand(id, "break", false, true)));

    assertFailure(url(id, doc, RECRUITER), Codes.NOT_VISIBLE);
    assertFailure(
        url(
            id,
            new DocumentId(UUID.fromString("00000000-0000-4000-a000-0000000d0c98")),
            JobSeekerProfileHarness.seekerActor(id)),
        Codes.DOCUMENT_NOT_FOUND);
  }
}
