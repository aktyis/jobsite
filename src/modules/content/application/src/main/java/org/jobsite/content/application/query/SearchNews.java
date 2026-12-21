package org.jobsite.content.application.query;

import java.time.LocalDate;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.ArticleKind;
import org.jobsite.content.contracts.api.NewsSummaryView;

/**
 * News archive search (UC1, package §10).
 *
 * @param q keyword
 * @param category category
 * @param tag tag
 * @param from first day
 * @param to last day
 * @param kind kind
 * @param lang language
 * @param page page
 * @param size size
 */
public record SearchNews(
    String q,
    String category,
    String tag,
    LocalDate from,
    LocalDate to,
    ArticleKind kind,
    Language lang,
    int page,
    int size)
    implements Query<Page<NewsSummaryView>> {}
