package org.jobsite.buildingblocks.infrastructure.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Wire format of identities (Foundations §3.6, G-XQ-44). */
class KernelJacksonModuleTest {

  record Payload(JobSeekerId jobSeekerId, SkillCode skill) {}

  record VersionPayload(TaxonomyVersion taxonomyVersion) {}

  /** A single-component value object that is not a long: keeps the default object shape. */
  record Label(String value) implements ValueObject {}

  record LabelPayload(Label label) {}

  private final ObjectMapper json =
      JsonMapper.builder().addModule(new KernelJacksonModule()).build();
  private final UUID id = UUID.fromString("3f2b8c1e-5d4a-4e7b-9c0d-1a2b3c4d5e6f");

  @Test
  @DisplayName("typed IDs and codes are plain strings and round-trip")
  void roundTrip() throws Exception {
    String text = json.writeValueAsString(new Payload(new JobSeekerId(id), new SkillCode("S1")));

    assertThat(text).isEqualTo("{\"jobSeekerId\":\"" + id + "\",\"skill\":\"S1\"}");
    assertThat(json.readValue(text, Payload.class))
        .isEqualTo(new Payload(new JobSeekerId(id), new SkillCode("S1")));
  }

  @Test
  @DisplayName("invalid values are rejected through the canonical constructor")
  void invalid() {
    assertThatThrownBy(() -> json.readValue("{\"skill\":\"ab cd\"}", Payload.class))
        .isInstanceOf(InvalidFormatException.class);
    assertThatThrownBy(() -> json.readValue("{\"jobSeekerId\":\"nope\"}", Payload.class))
        .isInstanceOf(InvalidFormatException.class);
  }

  @Test
  @DisplayName("CX-02 TaxonomyVersion is a plain JSON number and round-trips")
  void taxonomyVersionRoundTrip() throws Exception {
    String text = json.writeValueAsString(new VersionPayload(new TaxonomyVersion(5)));

    assertThat(text).isEqualTo("{\"taxonomyVersion\":5}");
    assertThat(json.writeValueAsString(new TaxonomyVersion(Long.MAX_VALUE)))
        .isEqualTo(String.valueOf(Long.MAX_VALUE));
    assertThat(json.readValue(text, VersionPayload.class))
        .isEqualTo(new VersionPayload(new TaxonomyVersion(5)));
    assertThat(json.readValue("{\"taxonomyVersion\":null}", VersionPayload.class))
        .isEqualTo(new VersionPayload(null));
  }

  @Test
  @DisplayName("CX-02 TaxonomyVersion is validated by its canonical constructor and needs a number")
  void taxonomyVersionInvalid() {
    assertThatThrownBy(() -> json.readValue("{\"taxonomyVersion\":0}", VersionPayload.class))
        .isInstanceOf(InvalidFormatException.class)
        .hasMessageContaining(">= 1");
    assertThatThrownBy(() -> json.readValue("{\"taxonomyVersion\":\"5\"}", VersionPayload.class))
        .isInstanceOf(MismatchedInputException.class);
    assertThatThrownBy(
            () -> json.readValue("{\"taxonomyVersion\":{\"value\":5}}", VersionPayload.class))
        .isInstanceOf(MismatchedInputException.class);
  }

  @Test
  @DisplayName("value objects with a non-long single component keep the default shape")
  void otherValueObjectsUnchanged() throws Exception {
    assertThat(json.writeValueAsString(new LabelPayload(new Label("x"))))
        .isEqualTo("{\"label\":{\"value\":\"x\"}}");
    assertThat(KernelJacksonModule.valueComponent(Label.class)).isNull();
    assertThat(KernelJacksonModule.valueComponent(String.class)).isNull();
    assertThat(KernelJacksonModule.valueComponent(TaxonomyVersion.class)).isNotNull();
  }
}
