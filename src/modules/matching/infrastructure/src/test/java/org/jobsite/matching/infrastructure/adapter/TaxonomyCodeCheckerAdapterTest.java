package org.jobsite.matching.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.junit.jupiter.api.Test;

class TaxonomyCodeCheckerAdapterTest {

  private final TaxonomyReader reader = mock(TaxonomyReader.class);
  private final TaxonomyCodeCheckerAdapter adapter =
      new TaxonomyCodeCheckerAdapter(Beans.provider(TaxonomyReader.class, reader));

  private static SkillView skill(String code, TaxonomyItemStatus status) {
    return new SkillView(
        new SkillCode(code),
        "ar",
        "en",
        SkillType.HARD,
        status,
        null,
        List.of(),
        new TaxonomyVersion(1));
  }

  private static ReferenceItemView item(String code, int order, TaxonomyItemStatus status) {
    return new ReferenceItemView(code, "ar", "en", order, Map.of(), status);
  }

  @Test
  void onlyActiveSkillsAreReturned() {
    Set<SkillCode> asked = Set.of(new SkillCode("S1"), new SkillCode("S9"));
    when(reader.findSkills(any()))
        .thenReturn(
            List.of(
                skill("S1", TaxonomyItemStatus.ACTIVE), skill("S9", TaxonomyItemStatus.RETIRED)));
    assertThat(adapter.activeSkillCodes(asked).value()).containsExactly(new SkillCode("S1"));
  }

  @Test
  void noCodesDoNotCallUpstream() {
    assertThat(adapter.activeSkillCodes(Set.of()).value()).isEmpty();
  }

  @Test
  void educationLevelUsesTheListOrderAsRankAndSkipsRetiredItems() {
    when(reader.referenceList(ReferenceListKey.EDUCATION_LEVEL, false))
        .thenReturn(
            Optional.of(
                new ReferenceListView(
                    ReferenceListKey.EDUCATION_LEVEL,
                    true,
                    List.of(
                        item("DIPLOMA", 2, TaxonomyItemStatus.ACTIVE),
                        item("BACHELOR", 3, TaxonomyItemStatus.ACTIVE),
                        item("OLD", 4, TaxonomyItemStatus.RETIRED)))));
    assertThat(adapter.educationLevel("BACHELOR").value())
        .contains(new EducationLevel("BACHELOR", 3));
    assertThat(adapter.educationLevel("OLD").value()).isEmpty();
    assertThat(adapter.educationLevel("NOPE").value()).isEmpty();
  }

  @Test
  void anUpstreamFailureIsUnavailable() {
    when(reader.findSkills(any())).thenThrow(new IllegalStateException("down"));
    when(reader.referenceList(any(), org.mockito.ArgumentMatchers.anyBoolean()))
        .thenThrow(new IllegalStateException("down"));
    assertThat(adapter.activeSkillCodes(Set.of(new SkillCode("S1"))).error().code())
        .isEqualTo(MatchingErrors.UPSTREAM_UNAVAILABLE);
    assertThat(adapter.educationLevel("BACHELOR").error().code())
        .isEqualTo(MatchingErrors.UPSTREAM_UNAVAILABLE);
  }

  @Test
  void aMissingReferenceListIsAnUnknownLevel() {
    when(reader.referenceList(ReferenceListKey.EDUCATION_LEVEL, false))
        .thenReturn(Optional.empty());
    assertThat(adapter.educationLevel("BACHELOR").value()).isEmpty();
  }
}
