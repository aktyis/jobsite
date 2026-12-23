package org.jobsite.content.domain.model;

import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Help center search (package §10).
 *
 * @param q keyword (trimmed, nullable)
 * @param topic topic (nullable)
 * @param role audience role; items for that role or ALL (nullable)
 * @param kind kind (nullable)
 * @param lang language
 * @param page zero-based page
 * @param size page size
 */
public record HelpSearchCriteria(
    String q, String topic, AudienceRole role, HelpKind kind, Language lang, int page, int size) {}
