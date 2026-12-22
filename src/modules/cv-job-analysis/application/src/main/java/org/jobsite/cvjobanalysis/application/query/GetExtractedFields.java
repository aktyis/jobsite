package org.jobsite.cvjobanalysis.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;

/**
 * The stored fields of a PARSED resume; empty for an unknown, FAILED or purged one (INV-BC09-25).
 */
public record GetExtractedFields(ParsedResumeId parsedResumeId)
    implements Query<List<ExtractedFieldView>> {}
