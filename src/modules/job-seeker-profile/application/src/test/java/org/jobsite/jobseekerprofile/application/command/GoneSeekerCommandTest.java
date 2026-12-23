package org.jobsite.jobseekerprofile.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.junit.jupiter.api.Test;

/** T3 (application): no BC-03 call for a seeker whose deletion is underway. */
class GoneSeekerCommandTest {

  private final InMemorySeekers repository = new InMemorySeekers();
  private final Fakes.Documents documents = new Fakes.Documents();
  private final DeleteSupplementaryDocumentHandler delete =
      new DeleteSupplementaryDocumentHandler(new Seekers(repository), documents);

  private JobSeeker withDocument() {
    JobSeeker s = TestSeekers.active();
    repository.add(s);
    new AddSupplementaryDocumentHandler(
            new Seekers(repository), documents, java.time.Clock.systemUTC())
        .handle(
            new AddSupplementaryDocumentCommand(
                s.id(),
                "Certificate",
                "application/pdf",
                3,
                new ByteArrayInputStream(new byte[3])));
    return s;
  }

  @Test
  void deletingADocumentOfARequestedDeletionIsRefused() {
    JobSeeker s = withDocument();
    DocumentId doc = s.supplementaryDocuments().get(0).documentId();
    s.requestDeletion(true);
    int saves = repository.saves;

    Result<Void> r = delete.handle(new DeleteSupplementaryDocumentCommand(s.id(), doc));

    assertThat(r).isNotNull();
    assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.INVALID_TRANSITION);
    assertThat(documents.deleted).isEmpty();
    assertThat(repository.saves).isEqualTo(saves);
  }

  @Test
  void activeSeekerDeletesItsDocumentAndSavesOnce() {
    JobSeeker s = withDocument();
    DocumentId doc = s.supplementaryDocuments().get(0).documentId();
    int saves = repository.saves;

    assertThat(delete.handle(new DeleteSupplementaryDocumentCommand(s.id(), doc)).isSuccess())
        .isTrue();
    assertThat(documents.deleted).containsExactly(doc);
    assertThat(s.supplementaryDocuments()).isEmpty();
    assertThat(repository.saves).isEqualTo(saves + 1);
    assertThat(
            delete
                .handle(
                    new DeleteSupplementaryDocumentCommand(
                        s.id(), new DocumentId(UUID.randomUUID())))
                .error()
                .code())
        .isEqualTo(JobSeekerProfileErrors.DOCUMENT_NOT_FOUND);
  }
}
