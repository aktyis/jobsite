package org.jobsite.employer.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** INV-14 boundaries: exactly the maximum size is allowed (mutation audit T9). */
class UploadRulesTest {

  private final UploadRules rules = new UploadRules(List.of("image/png"), 2_097_152);

  @Test
  void aFileOfExactlyTheMaximumSizeIsAccepted() {
    assertThat(rules.check("image/png", 2_097_152).isSuccess()).isTrue();
    assertThat(rules.check("IMAGE/PNG", 1).isSuccess()).isTrue();
  }

  @Test
  void oneByteOverIsTooLargeAndOtherTypesAreUnsupported() {
    assertThat(rules.check("image/png", 2_097_153).error().code())
        .isEqualTo("EMPLOYER_FILE_TOO_LARGE");
    assertThat(rules.check("image/gif", 1).error().code())
        .isEqualTo("EMPLOYER_UNSUPPORTED_FILE_TYPE");
    assertThat(rules.check(null, 1).error().code()).isEqualTo("EMPLOYER_UNSUPPORTED_FILE_TYPE");
  }
}
