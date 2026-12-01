package org.jobsite.buildingblocks.infrastructure.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Wire format of identities (Foundations §3.6, G-XQ-44). */
class KernelJacksonModuleTest {

  record Payload(JobSeekerId jobSeekerId, SkillCode skill) {}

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
}
