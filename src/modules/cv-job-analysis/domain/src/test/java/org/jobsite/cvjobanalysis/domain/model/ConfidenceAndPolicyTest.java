package org.jobsite.cvjobanalysis.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;
import org.junit.jupiter.api.Test;

class ConfidenceAndPolicyTest {

  @Test
  void u01ConfidenceBoundaries() {
    assertThat(ConfidenceScore.of(-1).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_INVALID_CONFIDENCE");
    assertThat(ConfidenceScore.of(101).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_INVALID_CONFIDENCE");
    assertThat(ConfidenceScore.of(0).isSuccess()).isTrue();
    assertThat(ConfidenceScore.of(100).value()).isEqualTo(new ConfidenceScore(100));
    assertThat(new ConfidenceScore(50)).isEqualTo(new ConfidenceScore(50));
    assertThatThrownBy(() -> new ConfidenceScore(101)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ConfidenceScore(-1)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void u02PolicyIsLowBothSides() {
    ConfidencePolicy p = new ConfidencePolicy(70);
    assertThat(p.isLow(69)).isTrue();
    assertThat(p.isLow(70)).isFalse();
    assertThat(p.isLow(0)).isTrue();
    assertThat(p.isLow(100)).isFalse();
    assertThat(p.isLow(new ConfidenceScore(69))).isTrue();
    assertThat(p.isLow(new ConfidenceScore(70))).isFalse();
  }

  @Test
  void u03PolicyBoundaries() {
    Result<ConfidencePolicy> low = ConfidencePolicy.of(-1);
    assertThat(low.error().code()).isEqualTo("CV_JOB_ANALYSIS_INVALID_THRESHOLD");
    assertThat(low.error().message()).doesNotContain("-1");
    assertThat(ConfidencePolicy.of(101).isFailure()).isTrue();
    assertThat(ConfidencePolicy.of(0).value().lowConfidenceThreshold()).isZero();
    assertThat(ConfidencePolicy.of(100).value().lowConfidenceThreshold()).isEqualTo(100);
    assertThat(ConfidencePolicy.defaultPolicy().lowConfidenceThreshold()).isEqualTo(70);
    assertThatThrownBy(() -> new ConfidencePolicy(101))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ConfidencePolicy(-1)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void importanceSides() {
    assertThat(SkillImportance.PRIMARY.isSeekerSide()).isTrue();
    assertThat(SkillImportance.SECONDARY.isSeekerSide()).isTrue();
    assertThat(SkillImportance.REQUIRED.isSeekerSide()).isFalse();
    assertThat(SkillImportance.PREFERRED.isSeekerSide()).isFalse();
  }
}
