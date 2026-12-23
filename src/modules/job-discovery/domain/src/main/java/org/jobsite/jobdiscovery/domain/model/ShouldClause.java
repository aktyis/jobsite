package org.jobsite.jobdiscovery.domain.model;

/** A boosted optional clause of a query. */
public sealed interface ShouldClause permits TextClause, CodeClause {}
