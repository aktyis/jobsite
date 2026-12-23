package org.jobsite.matching.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.contracts.events.CandidateAddedToTalentPool;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.matching.contracts.events.WeeklyRecommendationsIssued;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ContractShapeTest {

  private static List<String> names(Class<?> record) {
    return Arrays.stream(record.getRecordComponents()).map(RecordComponent::getName).toList();
  }

  @Test
  @DisplayName(
      "T-BC11-U55 the frozen events carry what the package says and nothing that identifies a seeker in #52")
  void eventShapes() {
    assertThat(names(MatchingWeightsChanged.class))
        .containsExactly(
            "weightsVersion",
            "threshold",
            "changedBy",
            "weights",
            "reason",
            "rolledBackFromVersion");
    assertThat(MatchingWeightsChanged.class.getRecordComponents()[3].getGenericType().getTypeName())
        .isEqualTo(Map.class.getName() + "<java.lang.String, " + BigDecimal.class.getName() + ">");
    assertThat(names(CandidateSearchPerformed.class))
        .containsExactly("employerId", "searchedBy", "jobPostingId", "skillCodes", "resultCount");
    for (RecordComponent c : CandidateSearchPerformed.class.getRecordComponents()) {
      assertThat(c.getType()).isNotEqualTo(JobSeekerId.class);
      assertThat(c.getName().toLowerCase()).doesNotContain("seeker");
    }
    for (Class<?> event :
        List.of(
            MatchGenerated.class,
            ShortlistGenerated.class,
            WeeklyRecommendationsIssued.class,
            CandidateAddedToTalentPool.class,
            MatchingWeightsChanged.class,
            CandidateSearchPerformed.class)) {
      assertThat(event.isRecord()).isTrue();
      for (RecordComponent c : event.getRecordComponents()) {
        String n = c.getName().toLowerCase();
        assertThat(n).as(event.getSimpleName()).doesNotContain("name", "email", "phone", "gender");
      }
    }
    assertThat(AdminId.class).isNotNull();
  }

  @Test
  @DisplayName("T-BC11-U50 an insight item carries only a criterion and codes")
  void insightItemsAreCodesOnly() {
    assertThat(names(InsightItem.class))
        .containsExactly("criterion", "skillCode", "trainingProgram");
    assertThat(InsightItem.class.getRecordComponents()[0].getType())
        .isEqualTo(MatchingCriterion.class);
  }

  @Test
  void noSeekerPurgeTypeIsCopiedIntoTheModule() {
    for (String name : List.of("SeekerDataPurged", "PurgeContext")) {
      org.assertj.core.api.Assertions.assertThatThrownBy(
              () -> Class.forName("org.jobsite.matching.domain.model." + name))
          .isInstanceOf(ClassNotFoundException.class);
    }
  }
}
