package org.jobsite.employer.acceptance.support;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import org.jobsite.employer.domain.model.ReferenceList;
import org.jobsite.employer.domain.port.TaxonomyReader;

/** Double of the BC-05 {@code TaxonomyReader} port: fixed known codes per reference list. */
public final class FakeTaxonomyReader implements TaxonomyReader {

  public static final String INDUSTRY = "INFORMATION_TECHNOLOGY";
  public static final String OTHER_INDUSTRY = "CONSTRUCTION";
  public static final String SIZE = "SIZE_11_50";
  public static final String OTHER_SIZE = "SIZE_1_10";

  private final Map<ReferenceList, Set<String>> codes = new EnumMap<>(ReferenceList.class);

  public FakeTaxonomyReader() {
    codes.put(ReferenceList.INDUSTRY, Set.of(INDUSTRY, OTHER_INDUSTRY));
    codes.put(ReferenceList.COMPANY_SIZE, Set.of(SIZE, OTHER_SIZE));
  }

  @Override
  public boolean referenceValueExists(ReferenceList list, String code) {
    return code != null && codes.getOrDefault(list, Set.of()).contains(code);
  }
}
