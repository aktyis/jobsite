package org.jobsite.content.domain.model;

import java.time.LocalDate;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * News archive search (package §10).
 *
 * @param q keyword (trimmed, nullable)
 * @param category category (nullable)
 * @param tag tag (nullable)
 * @param from first day, inclusive (nullable)
 * @param to last day, inclusive (nullable)
 * @param kind kind (nullable)
 * @param lang language
 * @param page zero-based page
 * @param size page size
 */
public record NewsSearchCriteria(
    String q,
    String category,
    String tag,
    LocalDate from,
    LocalDate to,
    ArticleKind kind,
    Language lang,
    int page,
    int size) {}
