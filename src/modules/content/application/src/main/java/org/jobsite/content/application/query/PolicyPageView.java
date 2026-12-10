package org.jobsite.content.application.query;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.PolicyPageKey;

/**
 * A served policy page.
 *
 * @param key key
 * @param language language
 * @param title title
 * @param bodyHtml sanitized body
 * @param lastUpdatedAt last change
 */
public record PolicyPageView(
    PolicyPageKey key, Language language, String title, String bodyHtml, Instant lastUpdatedAt) {}
