package org.jobsite.content.application.query;

import java.util.List;
import org.jobsite.content.contracts.api.NewsSummaryView;

/**
 * Dashboard news (INV-04).
 *
 * @param items articles
 * @param fallbackUsed {@code true} when general news replaced audience matches
 */
public record DashboardNewsView(List<NewsSummaryView> items, boolean fallbackUsed) {}
