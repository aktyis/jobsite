package org.jobsite.jobdiscovery.domain.model;

/** Matches when the title or the summary contains the text; scored with {@code boost}. */
public record TextClause(String text, double boost) implements ShouldClause {}
