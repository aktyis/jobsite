package org.jobsite.applicationtracking.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.applicationtracking.domain.model.PostingSource;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.junit.jupiter.api.Test;

class JobPostingPortAdapterTest {

  private final JobPostingReader reader = mock(JobPostingReader.class);
  private final JobPostingPortAdapter adapter =
      new JobPostingPortAdapter(Beans.provider(JobPostingReader.class, reader));
  private final JobPostingId id = new JobPostingId(UUID.randomUUID());
  private final EmployerId employer = new EmployerId(UUID.randomUUID());

  private static JobPostingView view(
      JobPostingId id,
      String status,
      String source,
      EmployerId employer,
      URI backlink,
      String language) {
    return new JobPostingView(
        id,
        status,
        source,
        employer,
        null,
        null,
        null,
        backlink,
        "Engineer",
        language,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        1,
        null,
        null,
        null,
        null,
        null,
        false,
        null,
        null,
        null,
        null,
        false);
  }

  @Test
  void anEmployerJobIsMapped() {
    when(reader.findById(id))
        .thenReturn(Optional.of(view(id, "ACTIVE", "EMPLOYER", employer, null, "EN")));

    Result<JobSnapshot> r = adapter.findJob(id);

    assertThat(r.isSuccess()).isTrue();
    JobSnapshot s = r.value();
    assertThat(s.id()).isEqualTo(id);
    assertThat(s.status()).isEqualTo("ACTIVE");
    assertThat(s.source()).isEqualTo(PostingSource.EMPLOYER);
    assertThat(s.employerId()).isEqualTo(employer);
    assertThat(s.title()).isEqualTo("Engineer");
    assertThat(s.titleLanguage()).isEqualTo(Language.EN);
    assertThat(s.isActive()).isTrue();
  }

  @Test
  void aPartnerJobKeepsItsBacklink() {
    URI link = URI.create("https://partner.example/1");
    when(reader.findById(id))
        .thenReturn(Optional.of(view(id, "ACTIVE", "PARTNER", null, link, "ar")));

    JobSnapshot s = adapter.findJob(id).value();

    assertThat(s.source()).isEqualTo(PostingSource.PARTNER);
    assertThat(s.backlinkUrl()).isEqualTo(link);
    assertThat(s.titleLanguage()).isEqualTo(Language.AR);
  }

  @Test
  void anUnknownJobIsJobNotFound() {
    when(reader.findById(id)).thenReturn(Optional.empty());

    assertThat(adapter.findJob(id).error().code())
        .isEqualTo(ApplicationTrackingErrors.JOB_NOT_FOUND);
  }

  @Test
  void anUnknownSourceTypeIsNeverOpen() {
    when(reader.findById(id))
        .thenReturn(Optional.of(view(id, "ACTIVE", "MARKETPLACE", employer, null, "EN")));

    JobSnapshot s = adapter.findJob(id).value();

    assertThat(s.isActive()).isFalse();
  }

  @Test
  void aMissingSourceTypeIsNeverOpen() {
    when(reader.findById(id))
        .thenReturn(Optional.of(view(id, "ACTIVE", null, employer, null, "EN")));

    assertThat(adapter.findJob(id).value().isActive()).isFalse();
  }

  @Test
  void aMissingStatusIsNeverOpen() {
    when(reader.findById(id))
        .thenReturn(Optional.of(view(id, null, "EMPLOYER", employer, null, "EN")));

    assertThat(adapter.findJob(id).value().isActive()).isFalse();
  }

  @Test
  void anUnparsableLanguageIsAnOutage() {
    when(reader.findById(id))
        .thenReturn(Optional.of(view(id, "ACTIVE", "EMPLOYER", employer, null, "XX")));

    assertThat(adapter.findJob(id).error().code())
        .isEqualTo(ApplicationTrackingErrors.UPSTREAM_UNAVAILABLE);
  }

  @Test
  void aThrowingProviderIsAnOutage() {
    when(reader.findById(id)).thenThrow(new IllegalStateException("down"));

    assertThat(adapter.findJob(id).error().code())
        .isEqualTo(ApplicationTrackingErrors.UPSTREAM_UNAVAILABLE);
  }
}
