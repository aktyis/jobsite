package org.jobsite.cvjobanalysis.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.port.PostingSource;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.LanguageRequirementView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;
import org.junit.jupiter.api.Test;

class JobPostingReaderAdapterTest {

  private final JobPostingReader upstream = mock(JobPostingReader.class);
  private final JobPostingReaderAdapter adapter =
      new JobPostingReaderAdapter(Beans.provider(JobPostingReader.class, upstream));
  private final JobPostingId id = new JobPostingId(UUID.randomUUID());

  private JobPostingView view(String source) {
    return new JobPostingView(
        id,
        "PUBLISHED",
        source,
        new EmployerId(UUID.randomUUID()),
        null,
        null,
        null,
        null,
        "Accountant",
        "EN",
        "Needs Excel",
        "ar",
        "O1",
        List.of(new RequiredSkillView("S1", "REQUIRED")),
        null,
        null,
        2,
        null,
        "HYBRID",
        "GAZA",
        "CITY",
        "FEMALE",
        1,
        List.of(new LanguageRequirementView("EN", "B2")),
        BigDecimal.TEN,
        null,
        "ILS",
        null,
        false,
        null,
        null,
        null,
        null,
        true);
  }

  @Test
  void mapsAPostingAndItsSource() {
    when(upstream.findById(id)).thenReturn(Optional.of(view("PARTNER")));
    var d = adapter.findById(id).value().orElseThrow();
    assertThat(d.source()).isEqualTo(PostingSource.PARTNER);
    assertThat(d.title()).isEqualTo("Accountant");
    assertThat(d.summaryLanguage()).isEqualTo(Language.AR);
    assertThat(d.occupation().value()).isEqualTo("O1");
    assertThat(d.requiredSkills()).hasSize(1);
    assertThat(d.experience().minYears()).isEqualTo(2);
    assertThat(d.experience().maxYears()).isNull();
    assertThat(d.arrangement()).isEqualTo(WorkArrangement.HYBRID);
    assertThat(d.location().governorateCode()).isEqualTo("GAZA");
    assertThat(d.salary().min()).isEqualByComparingTo("10");
    assertThat(d.languages()).hasSize(1);
    assertThat(d.genderRequirement()).isEqualTo("FEMALE");
  }

  @Test
  void employerSourceIsTheDefault() {
    when(upstream.findById(id)).thenReturn(Optional.of(view("EMPLOYER")));
    assertThat(adapter.findById(id).value().orElseThrow().source())
        .isEqualTo(PostingSource.EMPLOYER);
  }

  @Test
  void unknownPostingIsEmptySuccessAndErrorsAreUnavailable() {
    when(upstream.findById(id)).thenReturn(Optional.empty());
    assertThat(adapter.findById(id).value()).isEmpty();
    when(upstream.findById(id)).thenThrow(new IllegalStateException());
    assertThat(adapter.findById(id).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE");
  }
}
