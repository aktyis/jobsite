package org.jobsite.taxonomy.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * A term (synonym) in one language.
 *
 * @param language language of the term
 * @param term the term
 */
public record TermView(Language language, String term) {}
