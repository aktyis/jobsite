package org.jobsite.matching.application.command;

import java.util.UUID;
import org.jobsite.matching.domain.model.RecalculationSummary;

/** The result of one chunk; {@code next} is the cursor of the following one. */
public record RecalculationChunk(RecalculationSummary summary, UUID next, boolean more) {}
