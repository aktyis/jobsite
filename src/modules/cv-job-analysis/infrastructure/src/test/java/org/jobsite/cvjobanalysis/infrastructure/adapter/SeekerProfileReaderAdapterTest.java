package org.jobsite.cvjobanalysis.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.EducationDto;
import org.jobsite.jobseekerprofile.contracts.api.ExperienceDto;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.contracts.api.PreferencesDto;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;
import org.jobsite.jobseekerprofile.contracts.api.SkillDto;
import org.jobsite.jobseekerprofile.contracts.api.TrainingDto;
import org.junit.jupiter.api.Test;

class SeekerProfileReaderAdapterTest {

  private final SeekerProfileReader upstream = mock(SeekerProfileReader.class);
  private final SeekerProfileReaderAdapter adapter =
      new SeekerProfileReaderAdapter(Beans.provider(SeekerProfileReader.class, upstream));
  private final JobSeekerId id = new JobSeekerId(UUID.randomUUID());

  @Test
  void mapsAConfirmedProfile() {
    var profile =
        new ConfirmedSeekerProfile(
            id,
            "ACTIVE",
            2,
            true,
            "PRIVATE",
            List.of(new EducationDto(UUID.randomUUID(), "BACHELOR", null, null, null, null)),
            List.of(
                new ExperienceDto(
                    UUID.randomUUID(), "Co", "O1", "Role", YearMonth.of(2020, 1), null)),
            List.of(new SkillDto("S1", "PRIMARY", "HARD", "MANUAL", false)),
            List.of(new TrainingDto(UUID.randomUUID(), null, "Course", null, null)),
            new LocationDto("GAZA", "CITY"),
            null,
            new PreferencesDto(
                List.of(),
                List.of(),
                List.of(new LocationDto("RAMALLAH", null)),
                BigDecimal.TEN,
                BigDecimal.TWO.multiply(BigDecimal.TEN),
                "ILS",
                List.of("ONLINE", "BOGUS")),
            7,
            null);
    when(upstream.findConfirmedProfile(id)).thenReturn(Optional.of(profile));
    var data = adapter.findConfirmedProfile(id).value().orElseThrow();
    assertThat(data.eligibleForMatching()).isTrue();
    assertThat(data.profileRevision()).isEqualTo(7);
    assertThat(data.skills())
        .singleElement()
        .satisfies(s -> {
          assertThat(s.code().value()).isEqualTo("S1");
          assertThat(s.importance()).isEqualTo(SkillImportance.PRIMARY);
        });
    assertThat(data.educationLevelCodes()).containsExactly("BACHELOR");
    assertThat(data.training()).singleElement().satisfies(t -> assertThat(t.code()).isNull());
    assertThat(data.experience()).hasSize(1);
    assertThat(data.currentLocation().governorateCode()).isEqualTo("GAZA");
    assertThat(data.preferences().arrangements()).containsExactly(WorkArrangement.ONLINE);
    assertThat(data.preferences().locations()).hasSize(1);
  }

  @Test
  void unknownProfileIsEmptySuccess() {
    when(upstream.findConfirmedProfile(id)).thenReturn(Optional.empty());
    assertThat(adapter.findConfirmedProfile(id).value()).isEmpty();
  }

  @Test
  void mapsDecisions() {
    UUID field = UUID.randomUUID();
    UUID resume = UUID.randomUUID();
    when(upstream.findParseDecisions(id, resume))
        .thenReturn(List.of(new ParseDecisionDto(field, "CORRECTED", "x")));
    var d = adapter.findParseDecisions(id, new ResumeId(resume)).value();
    assertThat(d)
        .singleElement()
        .satisfies(x -> {
          assertThat(x.fieldId()).isEqualTo(field);
          assertThat(x.correctedValue()).isEqualTo("x");
        });
  }

  @Test
  void aThrownErrorIsUnavailable() {
    when(upstream.findConfirmedProfile(id)).thenThrow(new IllegalStateException());
    assertThat(adapter.findConfirmedProfile(id).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE");
    when(upstream.findParseDecisions(id, UUID.fromString("00000000-0000-0000-0000-000000000001")))
        .thenThrow(new IllegalStateException());
    assertThat(
            adapter
                .findParseDecisions(
                    id, new ResumeId(UUID.fromString("00000000-0000-0000-0000-000000000001")))
                .isFailure())
        .isTrue();
  }
}
