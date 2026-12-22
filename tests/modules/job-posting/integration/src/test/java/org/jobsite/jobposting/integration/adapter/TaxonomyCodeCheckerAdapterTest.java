package org.jobsite.jobposting.integration.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader.BACHELOR;
import static org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader.DEVELOPER;
import static org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader.GAZA;
import static org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader.JAVA;
import static org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader.RAMALLAH;
import static org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader.RETIRED_GOVERNORATE;
import static org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader.RETIRED_OCCUPATION;
import static org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader.RETIRED_SKILL;
import static org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader.SQL;

import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobposting.domain.port.ReferenceKind;
import org.jobsite.jobposting.infrastructure.adapter.TaxonomyCodeCheckerAdapter;
import org.jobsite.jobposting.integration.support.FakeUpstreamTaxonomyReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** §9.2 TaxonomyCodeChecker adapter against a fake of the frozen BC-02 TaxonomyReader. */
@Tag("BC-07")
class TaxonomyCodeCheckerAdapterTest {

  private final TaxonomyCodeCheckerAdapter adapter =
      new TaxonomyCodeCheckerAdapter(new FakeUpstreamTaxonomyReader());

  @Test
  @DisplayName(
      "INV-BC07-08 Q-BC07-P10 inactiveSkillCodes: RETIRED and unknown codes are inactive, ACTIVE ones are not; isActiveOccupation: ACTIVE true, RETIRED and unknown false")
  void skillsAndOccupations() {
    assertThat(
            adapter.inactiveSkillCodes(
                Set.of(
                    new SkillCode(JAVA),
                    new SkillCode(SQL),
                    new SkillCode(RETIRED_SKILL),
                    new SkillCode("S-UNKNOWN"))))
        .containsExactlyInAnyOrder(RETIRED_SKILL, "S-UNKNOWN");
    assertThat(adapter.inactiveSkillCodes(Set.of())).isEmpty();
    assertThat(adapter.isActiveOccupation(new OccupationCode(DEVELOPER))).isTrue();
    assertThat(adapter.isActiveOccupation(new OccupationCode(RETIRED_OCCUPATION))).isFalse();
    assertThat(adapter.isActiveOccupation(new OccupationCode("OCC-9999"))).isFalse();
  }

  @Test
  @DisplayName(
      "XR-47 CX-04 isValidReferenceCode for EDUCATION_LEVEL, GOVERNORATE, LOCALITY, LANGUAGE_LEVEL: active codes valid, retired and unknown codes invalid")
  void referenceCodes() {
    assertThat(adapter.isValidReferenceCode(ReferenceKind.EDUCATION_LEVEL, BACHELOR)).isTrue();
    assertThat(adapter.isValidReferenceCode(ReferenceKind.EDUCATION_LEVEL, "PHD-X")).isFalse();
    assertThat(adapter.isValidReferenceCode(ReferenceKind.GOVERNORATE, RAMALLAH)).isTrue();
    assertThat(adapter.isValidReferenceCode(ReferenceKind.GOVERNORATE, RETIRED_GOVERNORATE))
        .isFalse();
    assertThat(
            adapter.isValidReferenceCode(ReferenceKind.LOCALITY, FakeUpstreamTaxonomyReader.DURA))
        .isTrue();
    assertThat(adapter.isValidReferenceCode(ReferenceKind.LANGUAGE_LEVEL, "FLUENT")).isTrue();
    assertThat(adapter.isValidReferenceCode(ReferenceKind.LANGUAGE_LEVEL, "OBSOLETE")).isFalse();
    assertThat(adapter.isValidReferenceCode(ReferenceKind.LANGUAGE_LEVEL, "C2")).isFalse();
  }

  @Test
  @DisplayName(
      "Q-BC07-P09 Q-BC07-P10 G-XQ-24 referenceRank = the BC-02 item order (BACHELOR 4); regionOf = the governorate item attribute region (RAMALLAH WEST_BANK, GAZA GAZA); unknown -> empty")
  void rankAndRegion() {
    assertThat(adapter.referenceRank(ReferenceKind.EDUCATION_LEVEL, BACHELOR)).contains(4);
    assertThat(adapter.referenceRank(ReferenceKind.EDUCATION_LEVEL, "NOPE")).isEmpty();
    assertThat(adapter.regionOf(RAMALLAH)).contains("WEST_BANK");
    assertThat(adapter.regionOf(GAZA)).contains("GAZA");
    assertThat(adapter.regionOf("NOWHERE")).isEmpty();
  }
}
