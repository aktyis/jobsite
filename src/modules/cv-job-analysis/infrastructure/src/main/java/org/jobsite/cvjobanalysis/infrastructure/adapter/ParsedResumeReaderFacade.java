package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.query.GetExtractedFields;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.contracts.api.ParsedResumeReader;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;

/**
 * {@link ParsedResumeReader} over the query bus. An unknown, purged or FAILED id gives an empty
 * list; any other failure is an unchecked {@link IllegalStateException} (callers are inbox
 * handlers, a throw means retry). Field values are returned without an owner check: the caller
 * (BC-04) must only pass ids it received for its own seeker.
 */
public final class ParsedResumeReaderFacade implements ParsedResumeReader {

  private final QueryBus queries;

  public ParsedResumeReaderFacade(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public List<ExtractedFieldView> findExtractedFields(UUID parsedResumeId) {
    Result<List<ExtractedFieldView>> r =
        queries.ask(new GetExtractedFields(new ParsedResumeId(parsedResumeId)));
    if (r.isFailure()) {
      throw new IllegalStateException("field read failed: " + r.error().code());
    }
    return r.value();
  }
}
