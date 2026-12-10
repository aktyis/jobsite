package org.jobsite.content.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * A static legal page (package §5.2).
 *
 * @param key page key
 * @param language language
 * @param title title
 * @param bodyHtml raw rich text
 * @param lastUpdatedAt last change
 */
public record PolicyPage(
    PolicyPageKey key, Language language, String title, String bodyHtml, Instant lastUpdatedAt) {}
