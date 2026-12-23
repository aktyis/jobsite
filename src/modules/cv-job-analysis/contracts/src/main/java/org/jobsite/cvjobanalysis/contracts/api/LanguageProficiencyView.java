package org.jobsite.cvjobanalysis.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * A language with its level.
 *
 * @param language the language
 * @param levelCode reference-data level code
 */
public record LanguageProficiencyView(Language language, String levelCode) {}
