package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.employer.domain.model.ReferenceList;
import org.jobsite.employer.infrastructure.adapter.TaxonomyReaderAdapter;
import org.jobsite.employer.integration.support.FakeUpstreamTaxonomyReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Contract mapping of {@code TaxonomyReaderAdapter} onto BC-02 reference lists (XR-47). */
@Tag("BC-05")
class TaxonomyReaderAdapterTest {

  private final TaxonomyReaderAdapter adapter =
      new TaxonomyReaderAdapter(new FakeUpstreamTaxonomyReader());

  @Test
  @DisplayName(
      "T-BC05-A14 XR-47 INDUSTRY / COMPANY_SIZE map to ReferenceListKey.INDUSTRY / COMPANY_SIZE; active codes exist, unknown and retired codes do not")
  void referenceValueExists() {
    assertThat(
            adapter.referenceValueExists(
                ReferenceList.INDUSTRY, FakeUpstreamTaxonomyReader.INDUSTRY))
        .isTrue();
    assertThat(
            adapter.referenceValueExists(
                ReferenceList.COMPANY_SIZE, FakeUpstreamTaxonomyReader.SIZE))
        .isTrue();
    assertThat(
            adapter.referenceValueExists(ReferenceList.INDUSTRY, FakeUpstreamTaxonomyReader.SIZE))
        .isFalse();
    assertThat(adapter.referenceValueExists(ReferenceList.INDUSTRY, "X")).isFalse();
    assertThat(
            adapter.referenceValueExists(
                ReferenceList.INDUSTRY, FakeUpstreamTaxonomyReader.RETIRED_INDUSTRY))
        .isFalse();
  }
}
