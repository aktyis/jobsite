package org.jobsite.applicationtracking.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.model.SeekerProfileSnapshot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.EducationDto;
import org.jobsite.jobseekerprofile.contracts.api.ExperienceDto;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.PreferencesDto;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;
import org.jobsite.jobseekerprofile.contracts.api.SkillDto;
import org.jobsite.jobseekerprofile.contracts.api.TrainingDto;
import org.junit.jupiter.api.Test;

class SeekerProfileSnapshotPortAdapterTest {

  private static final Set<String> FORBIDDEN = Set.of("name", "email", "mobile", "phone", "gender");

  private final SeekerProfileReader reader = mock(SeekerProfileReader.class);
  private final ObjectMapper mapper = new ObjectMapper();
  private final SeekerProfileSnapshotPortAdapter adapter =
      new SeekerProfileSnapshotPortAdapter(
          Beans.provider(SeekerProfileReader.class, reader), mapper);
  private final JobSeekerId seeker = new JobSeekerId(UUID.randomUUID());
  private final DocumentId cv = new DocumentId(UUID.randomUUID());

  private ConfirmedSeekerProfile full() {
    return new ConfirmedSeekerProfile(
        seeker,
        "ACTIVE",
        2,
        true,
        "PUBLIC",
        List.of(
            new EducationDto(
                UUID.randomUUID(),
                "BACHELOR",
                "field-of-study-IT-MARKER",
                "Dhaka University",
                LocalDate.of(2015, 1, 1),
                LocalDate.of(2019, 1, 1))),
        List.of(
            new ExperienceDto(
                UUID.randomUUID(),
                "Acme",
                "2512",
                "Developer",
                YearMonth.of(2019, 2),
                YearMonth.of(2022, 3))),
        List.of(new SkillDto("JAVA-IT-MARKER", "HIGH", "TECHNICAL", "USER", false)),
        List.of(
            new TrainingDto(
                UUID.randomUUID(), "TP1", "Cloud course", "Academy", LocalDate.of(2020, 5, 5))),
        new LocationDto("DHAKA", "MIRPUR"),
        new LocationDto("CHATTOGRAM", null),
        new PreferencesDto(
            List.of("FULL_TIME"),
            List.of("IT"),
            List.of(new LocationDto("DHAKA", null)),
            new BigDecimal("1000"),
            new BigDecimal("2000"),
            "BDT",
            List.of("REMOTE")),
        7L,
        cv);
  }

  @Test
  void theSnapshotCarriesTheSixSectionsAndTheRevision() throws Exception {
    when(reader.findConfirmedProfile(seeker)).thenReturn(Optional.of(full()));

    Result<SeekerProfileSnapshot> r = adapter.snapshot(seeker);

    assertThat(r.isSuccess()).isTrue();
    SeekerProfileSnapshot s = r.value();
    assertThat(s.accountStatus()).isEqualTo("ACTIVE");
    assertThat(s.profileRevision()).isEqualTo(7L);
    assertThat(s.resumeDocumentId()).isEqualTo(cv);
    JsonNode body = mapper.readTree(s.profileJson());
    assertThat(body.get("schema").asInt()).isEqualTo(1);
    assertThat(body.properties().stream().map(java.util.Map.Entry::getKey))
        .containsExactlyInAnyOrder(
            "schema", "education", "experience", "skills", "training", "locations", "preferences");
    assertThat(body.get("skills").get(0).get("skillCode").asText()).isEqualTo("JAVA-IT-MARKER");
    assertThat(body.get("education").get(0).get("fieldOfStudy").asText())
        .isEqualTo("field-of-study-IT-MARKER");
    assertThat(body.get("education").get(0).get("startDate").asText()).isEqualTo("2015-01-01");
    assertThat(body.get("experience").get(0).get("from").asText()).isEqualTo("2019-02");
    assertThat(body.get("locations").get("current").get("locality").asText()).isEqualTo("MIRPUR");
    assertThat(body.get("preferences").get("workArrangements").get(0).asText()).isEqualTo("REMOTE");
    assertThat(body.get("preferences").get("salaryMin").decimalValue())
        .isEqualByComparingTo("1000");
  }

  @Test
  void noKeyIsAPersonalDataKey() throws Exception {
    when(reader.findConfirmedProfile(seeker)).thenReturn(Optional.of(full()));

    JsonNode body = mapper.readTree(adapter.snapshot(seeker).value().profileJson());

    List<String> keys = new ArrayList<>();
    collect(body, keys);
    assertThat(keys).isNotEmpty();
    assertThat(keys).doesNotContainAnyElementsOf(FORBIDDEN);
  }

  private static void collect(JsonNode node, List<String> keys) {
    if (node.isObject()) {
      node.properties()
          .forEach(e -> {
            keys.add(e.getKey().toLowerCase(java.util.Locale.ROOT));
            collect(e.getValue(), keys);
          });
    } else if (node.isArray()) {
      node.forEach(n -> collect(n, keys));
    }
  }

  @Test
  void aSparseProfileStillHasAllSections() throws Exception {
    ConfirmedSeekerProfile sparse =
        new ConfirmedSeekerProfile(
            seeker, "ACTIVE", 1, false, "PRIVATE", null, null, null, null, null, null, null, 1L,
            null);
    when(reader.findConfirmedProfile(seeker)).thenReturn(Optional.of(sparse));

    JsonNode body = mapper.readTree(adapter.snapshot(seeker).value().profileJson());

    assertThat(body.get("education")).isEmpty();
    assertThat(body.get("skills")).isEmpty();
    assertThat(body.get("locations").get("current").get("governorate").isNull()).isTrue();
    assertThat(body.get("preferences")).isNotNull();
    assertThat(adapter.snapshot(seeker).value().resumeDocumentId()).isNull();
  }

  @Test
  void noConfirmedProfileIsProfileNotFound() {
    when(reader.findConfirmedProfile(seeker)).thenReturn(Optional.empty());

    assertThat(adapter.snapshot(seeker).error().code())
        .isEqualTo(ApplicationTrackingErrors.PROFILE_NOT_FOUND);
  }

  @Test
  void aThrowingProviderIsAnOutage() {
    when(reader.findConfirmedProfile(seeker)).thenThrow(new IllegalStateException("down"));

    assertThat(adapter.snapshot(seeker).error().code())
        .isEqualTo(ApplicationTrackingErrors.UPSTREAM_UNAVAILABLE);
  }
}
