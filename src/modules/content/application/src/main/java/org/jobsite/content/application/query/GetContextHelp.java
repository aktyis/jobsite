package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Field-level help, else page-level help (US-76, AC-BC06-13).
 *
 * @param pageKey page
 * @param fieldKey field (nullable)
 * @param lang language
 */
public record GetContextHelp(String pageKey, String fieldKey, Language lang)
    implements Query<ContextHelpView> {}
