package org.jobsite.employer.infrastructure.adapter;

import java.util.Objects;
import org.jobsite.employer.domain.model.ReferenceList;
import org.jobsite.employer.domain.port.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;

/** {@link TaxonomyReader} over the BC-02 reference lists (XR-47): active codes only. */
public final class TaxonomyReaderAdapter implements TaxonomyReader {

  private final org.jobsite.taxonomy.contracts.api.TaxonomyReader taxonomy;

  public TaxonomyReaderAdapter(org.jobsite.taxonomy.contracts.api.TaxonomyReader taxonomy) {
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
  }

  @Override
  public boolean referenceValueExists(ReferenceList list, String code) {
    ReferenceListKey key =
        list == ReferenceList.INDUSTRY ? ReferenceListKey.INDUSTRY : ReferenceListKey.COMPANY_SIZE;
    return taxonomy
        .referenceList(key, false)
        .map(l ->
            l.items().stream()
                .anyMatch(i -> i.code().equals(code) && i.status() == TaxonomyItemStatus.ACTIVE))
        .orElse(false);
  }
}
