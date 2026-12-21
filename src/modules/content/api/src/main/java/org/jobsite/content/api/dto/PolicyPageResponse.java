package org.jobsite.content.api.dto;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * {@code GET /policy-pages/{key}}.
 *
 * @param key PRIVACY_POLICY or COOKIE_POLICY
 * @param language language
 * @param title title (plain text)
 * @param bodyHtml sanitized HTML
 * @param lastUpdatedAt last change
 */
public record PolicyPageResponse(
    String key, Language language, String title, String bodyHtml, Instant lastUpdatedAt) {}
