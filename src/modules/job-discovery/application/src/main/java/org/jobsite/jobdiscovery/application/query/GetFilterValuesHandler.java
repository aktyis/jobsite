package org.jobsite.jobdiscovery.application.query;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.jobdiscovery.domain.model.FilterValue;
import org.jobsite.jobdiscovery.domain.model.FilterValues;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;

/**
 * The values of the search filters: BC-02 lists (cached), the kernel contract types, the skills
 * that are actually in use (top 200 of the index, labelled by BC-02); trainings stay empty.
 */
public final class GetFilterValuesHandler implements QueryHandler<GetFilterValues, FilterValues> {

  /** How many skills the filter offers. */
  public static final int SKILL_LIMIT = 200;

  private final FilterValueCache cache;
  private final JobListingIndex listings;
  private final TaxonomyPort taxonomy;

  public GetFilterValuesHandler(
      FilterValueCache cache, JobListingIndex listings, TaxonomyPort taxonomy) {
    this.cache = Objects.requireNonNull(cache, "cache");
    this.listings = Objects.requireNonNull(listings, "listings");
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
  }

  @Override
  public Class<GetFilterValues> queryType() {
    return GetFilterValues.class;
  }

  @Override
  public Result<FilterValues> handle(GetFilterValues q) {
    FilterValueCache.Lists lists;
    List<FilterValue> skills;
    try {
      lists = cache.get(q.lang());
      skills = taxonomy.skillLabels(listings.topSkillCodes(SKILL_LIMIT), q.lang());
    } catch (RuntimeException e) {
      return Result.failure(JobDiscoveryErrors.searchUnavailable());
    }
    List<FilterValue> contractTypes =
        Arrays.stream(ContractType.values()).map(t -> new FilterValue(t.name(), t.name())).toList();
    return Result.success(
        new FilterValues(
            lists.governorates(),
            lists.sectors(),
            skills,
            lists.educationLevels(),
            contractTypes,
            List.of()));
  }
}
