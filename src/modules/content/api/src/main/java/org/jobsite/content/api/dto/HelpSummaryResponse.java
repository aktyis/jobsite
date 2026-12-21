package org.jobsite.content.api.dto;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * One help search hit.
 *
 * @param ref ref
 * @param slug slug
 * @param kind FAQ, HELP, LAW_REGULATION or CONTRACT_TYPE
 * @param title title (plain text)
 * @param topic topic
 * @param language language
 * @param lastUpdatedAt last change
 */
public record HelpSummaryResponse(
    String ref,
    String slug,
    String kind,
    String title,
    String topic,
    Language language,
    Instant lastUpdatedAt) {}
