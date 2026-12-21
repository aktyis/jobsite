package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.domain.model.HelpKind;

/**
 * Help center search (UC2).
 *
 * @param q keyword
 * @param topic topic
 * @param role audience role
 * @param kind kind
 * @param lang language
 * @param page page
 * @param size size
 */
public record SearchHelp(
    String q, String topic, AudienceRole role, HelpKind kind, Language lang, int page, int size)
    implements Query<Page<HelpSummaryView>> {}
