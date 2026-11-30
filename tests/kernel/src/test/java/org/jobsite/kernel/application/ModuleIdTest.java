package org.jobsite.kernel.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.jobsite.buildingblocks.application.ModuleId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Foundations §5.5: ModuleId (K-46). */
@Tag("KERNEL")
class ModuleIdTest {

  @ParameterizedTest(name = "{0} -> {1}")
  @CsvSource({
    "job-posting, job_posting",
    "taxonomy, taxonomy",
    "cv-job-analysis, cv_job_analysis",
    "identity-access, identity_access"
  })
  @DisplayName("T-KRN-112 K-46 schema() replaces dashes by underscores")
  void schema(String folder, String schema) {
    assertThat(new ModuleId(folder).schema()).isEqualTo(schema);
    assertThat(new ModuleId(folder).folder()).isEqualTo(folder);
  }

  @ParameterizedTest(name = "rejects \"{0}\"")
  @ValueSource(
      strings = {
        "",
        "Job-Posting",
        "job_posting",
        "-job",
        "job-",
        "job--posting",
        "job posting",
        "job1"
      })
  @DisplayName("T-KRN-113 K-46 the folder must match ^[a-z]+(-[a-z]+)*$")
  void rejectsMalformedFolder(String folder) {
    assertThatThrownBy(() -> new ModuleId(folder)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-KRN-114 K-46 a null folder is rejected")
  void rejectsNullFolder() {
    assertThatThrownBy(() -> new ModuleId(null))
        .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-KRN-115 K-46 ModuleId is value-equal")
  void valueEquality() {
    assertThat(new ModuleId("job-posting")).isEqualTo(new ModuleId("job-posting"));
    assertThat(new ModuleId("job-posting")).isNotEqualTo(new ModuleId("taxonomy"));
  }
}
