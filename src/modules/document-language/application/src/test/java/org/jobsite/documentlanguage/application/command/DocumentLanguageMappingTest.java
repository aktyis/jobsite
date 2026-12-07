package org.jobsite.documentlanguage.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.model.ExtractionMethod;
import org.jobsite.documentlanguage.domain.model.OwnerType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Arch review N-4: contract and domain enums are mapped by name, so they must not drift. */
@Tag("BC-03")
class DocumentLanguageMappingTest {

  private static String[] names(Enum<?>[] values) {
    return Arrays.stream(values).map(Enum::name).toArray(String[]::new);
  }

  @Test
  @DisplayName("domain and contract enums have the same constants")
  void parity() {
    assertThat(names(DocumentPurpose.values()))
        .containsExactly(
            names(org.jobsite.documentlanguage.contracts.api.DocumentPurpose.values()));
    assertThat(names(OwnerType.values()))
        .containsExactly(names(org.jobsite.documentlanguage.contracts.api.OwnerType.values()));
    assertThat(names(ExtractionMethod.values()))
        .containsExactly(
            names(org.jobsite.documentlanguage.contracts.api.ExtractionMethod.values()));
  }

  @Test
  @DisplayName("every purpose and owner type round-trips")
  void roundTrip() {
    for (var p : org.jobsite.documentlanguage.contracts.api.DocumentPurpose.values()) {
      assertThat(DocumentLanguageMapping.toContract(DocumentLanguageMapping.toDomain(p)))
          .isEqualTo(p);
    }
    for (var t : org.jobsite.documentlanguage.contracts.api.OwnerType.values()) {
      assertThat(DocumentLanguageMapping.toDomain(t).name()).isEqualTo(t.name());
    }
  }
}
