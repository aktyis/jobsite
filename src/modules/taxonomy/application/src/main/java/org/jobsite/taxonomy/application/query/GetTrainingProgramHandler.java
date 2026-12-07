package org.jobsite.taxonomy.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;
import org.jobsite.taxonomy.domain.model.ItemCodes;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;

/** {@link GetTrainingProgram}; unknown or malformed code → {@code TAXONOMY_ITEM_NOT_FOUND}. */
public final class GetTrainingProgramHandler
    implements QueryHandler<GetTrainingProgram, TrainingProgramView> {

  private final TaxonomyReaderService reader;

  public GetTrainingProgramHandler(TaxonomyReaderService reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<GetTrainingProgram> queryType() {
    return GetTrainingProgram.class;
  }

  @Override
  public Result<TrainingProgramView> handle(GetTrainingProgram query) {
    var code = ItemCodes.trainingProgram(query.code());
    return code.isSuccess()
        ? reader
            .findTrainingProgram(code.value())
            .map(Result::success)
            .orElseGet(() -> Result.failure(TaxonomyErrors.itemNotFound()))
        : Result.failure(TaxonomyErrors.itemNotFound());
  }
}
