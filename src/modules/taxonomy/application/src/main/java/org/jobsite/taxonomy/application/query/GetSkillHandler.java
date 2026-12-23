package org.jobsite.taxonomy.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.domain.model.ItemCodes;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;

/** {@link GetSkill}; unknown or malformed code → {@code TAXONOMY_ITEM_NOT_FOUND}. */
public final class GetSkillHandler implements QueryHandler<GetSkill, SkillView> {

  private final TaxonomyReaderService reader;

  public GetSkillHandler(TaxonomyReaderService reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<GetSkill> queryType() {
    return GetSkill.class;
  }

  @Override
  public Result<SkillView> handle(GetSkill query) {
    var code = ItemCodes.skill(query.code());
    return code.isSuccess()
        ? reader
            .findSkill(code.value())
            .map(Result::success)
            .orElseGet(() -> Result.failure(TaxonomyErrors.itemNotFound()))
        : Result.failure(TaxonomyErrors.itemNotFound());
  }
}
