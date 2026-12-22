package org.jobsite.jobseekerprofile.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.policy.UploadRules;
import org.junit.jupiter.api.Test;

/** T6: display-name bound, size limit and allow-list of supplementary uploads. */
class UploadLimitsTest {

  private final InMemorySeekers repository = new InMemorySeekers();
  private final Fakes.Documents documents = new Fakes.Documents();
  private final AddSupplementaryDocumentHandler add =
      new AddSupplementaryDocumentHandler(new Seekers(repository), documents, Clock.systemUTC());
  private final JobSeeker seeker = TestSeekers.active();

  UploadLimitsTest() {
    repository.add(seeker);
  }

  private Result<DocumentId> upload(String name, String type, long size) {
    return add.handle(
        new AddSupplementaryDocumentCommand(
            seeker.id(), name, type, size, new ByteArrayInputStream(new byte[0])));
  }

  @Test
  void displayNameMustBePresentAndAtMost200Characters() {
    for (String bad : new String[] {null, " ", "a".repeat(201)}) {
      Result<DocumentId> r = upload(bad, "application/pdf", 10);
      assertThat(r).isNotNull();
      assertThat(r.error().code()).isEqualTo(JobSeekerProfileErrors.FIELD_INVALID);
    }
    assertThat(documents.stored).isEmpty();
    assertThat(upload("a".repeat(200), "application/pdf", 10).isSuccess()).isTrue();
    assertThat(seeker.supplementaryDocuments().get(0).displayName()).hasSize(200);
  }

  @Test
  void sizeAndTypeLimits() {
    Result<DocumentId> big = upload("cv", "application/pdf", Fakes.Documents.MAX + 1);
    assertThat(big).isNotNull();
    assertThat(big.error().code()).isEqualTo(JobSeekerProfileErrors.FILE_TOO_LARGE);
    assertThat(upload("cv", "image/png", 10).error().code())
        .isEqualTo(JobSeekerProfileErrors.UNSUPPORTED_FILE_TYPE);
    assertThat(documents.stored).isEmpty();
    assertThat(upload("cv", "application/pdf", Fakes.Documents.MAX).isSuccess()).isTrue();
  }

  @Test
  void uploadRulesBoundaries() {
    UploadRules rules = new UploadRules(List.of("application/pdf"), 100);
    assertThat(rules.allows(null)).isFalse();
    assertThat(rules.allows("Application/PDF; charset=binary")).isTrue();
    assertThat(rules.allows("image/png")).isFalse();
    assertThat(rules.fits(0)).isTrue();
    assertThat(rules.fits(100)).isTrue();
    assertThat(rules.fits(101)).isFalse();
    assertThat(rules.fits(-1)).isFalse();
  }
}
