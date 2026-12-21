package org.jobsite.content.application.query;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.HelpKind;

/**
 * A help search hit.
 *
 * @param ref ref
 * @param slug slug
 * @param kind kind
 * @param title title
 * @param topic topic
 * @param language language
 * @param lastUpdatedAt last change
 */
public record HelpSummaryView(
    String ref,
    String slug,
    HelpKind kind,
    String title,
    String topic,
    Language language,
    Instant lastUpdatedAt) {}
