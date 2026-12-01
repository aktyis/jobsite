package org.jobsite.cvjobanalysis.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * One term of an {@link ExpandedQueryView}.
 *
 * @param text the term
 * @param language the term language
 * @param origin EXACT, SYNONYM or TRANSLATION
 * @param weight EXACT 1.0, SYNONYM 0.7, TRANSLATION 0.7 (G-XQ-31)
 */
public record QueryTermView(String text, Language language, String origin, double weight) {}
