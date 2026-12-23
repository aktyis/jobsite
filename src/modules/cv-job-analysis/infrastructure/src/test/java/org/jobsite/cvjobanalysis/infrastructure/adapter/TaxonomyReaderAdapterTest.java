package org.jobsite.cvjobanalysis.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.port.CodeStatus;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.junit.jupiter.api.Test;

class TaxonomyReaderAdapterTest {

  private final TaxonomyReader upstream = mock(TaxonomyReader.class);
  private final TaxonomyReaderAdapter adapter =
      new TaxonomyReaderAdapter(Beans.provider(TaxonomyReader.class, upstream));
  private final SkillCode s1 = new SkillCode("S1");

  private SkillView skill(TaxonomyItemStatus status) {
    return new SkillView(
        s1,
        "اكسل",
        "Excel",
        org.jobsite.taxonomy.contracts.api.SkillType.HARD,
        status,
        null,
        List.of(new TermView(Language.EN, "Spreadsheet"), new TermView(Language.AR, "جداول")),
        new TaxonomyVersion(1));
  }

  @Test
  void mapsSkillLabelsAndSynonymsByLanguage() {
    when(upstream.currentVersion()).thenReturn(new TaxonomyVersion(2));
    when(upstream.findSkill(s1)).thenReturn(Optional.of(skill(TaxonomyItemStatus.ACTIVE)));
    var info = adapter.skill(s1).orElseThrow();
    assertThat(info.status()).isEqualTo(CodeStatus.ACTIVE);
    assertThat(info.label().en()).isEqualTo("Excel");
    assertThat(info.label().ar()).isEqualTo("اكسل");
    assertThat(info.synonyms().get(Language.EN)).containsExactly("Spreadsheet");
    assertThat(info.synonyms().get(Language.AR)).containsExactly("جداول");
  }

  @Test
  void retiredIsMapped() {
    when(upstream.currentVersion()).thenReturn(new TaxonomyVersion(2));
    when(upstream.findSkill(s1)).thenReturn(Optional.of(skill(TaxonomyItemStatus.RETIRED)));
    assertThat(adapter.skill(s1).orElseThrow().status()).isEqualTo(CodeStatus.RETIRED);
  }

  @Test
  void cachesPerVersionAndReloadsOnANewOne() {
    when(upstream.currentVersion()).thenReturn(new TaxonomyVersion(2));
    when(upstream.findSkill(s1)).thenReturn(Optional.of(skill(TaxonomyItemStatus.ACTIVE)));
    adapter.skill(s1);
    adapter.skill(s1);
    verify(upstream, times(1)).findSkill(s1);
    when(upstream.currentVersion()).thenReturn(new TaxonomyVersion(3));
    adapter.skill(s1);
    verify(upstream, times(2)).findSkill(s1);
  }

  @Test
  void educationRankIsTheReferenceOrder() {
    when(upstream.currentVersion()).thenReturn(new TaxonomyVersion(2));
    when(upstream.referenceList(ReferenceListKey.EDUCATION_LEVEL, false))
        .thenReturn(
            Optional.of(
                new ReferenceListView(
                    ReferenceListKey.EDUCATION_LEVEL,
                    true,
                    List.of(
                        new ReferenceItemView(
                            "DIPLOMA", "د", "Diploma", 2, Map.of(), TaxonomyItemStatus.ACTIVE),
                        new ReferenceItemView(
                            "BACHELOR",
                            "ب",
                            "Bachelor",
                            3,
                            Map.of(),
                            TaxonomyItemStatus.ACTIVE)))));
    assertThat(adapter.educationLevel("BACHELOR").orElseThrow().rank()).isEqualTo(3);
    assertThat(adapter.educationLevel("DIPLOMA").orElseThrow().rank()).isEqualTo(2);
    assertThat(adapter.educationLevel("NOPE")).isEmpty();
    assertThat(adapter.educationLevel(null)).isEmpty();
  }

  @Test
  void unknownOccupationAndTrainingAreEmpty() {
    when(upstream.findOccupation(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.empty());
    assertThat(
            adapter.occupationStatus(
                new org.jobsite.buildingblocks.sharedkernel.OccupationCode("O1")))
        .isEmpty();
  }
}
