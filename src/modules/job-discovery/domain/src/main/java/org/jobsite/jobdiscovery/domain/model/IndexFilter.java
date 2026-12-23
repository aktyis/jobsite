package org.jobsite.jobdiscovery.domain.model;

/** A neutral index filter (trace TS-9); the infrastructure translates it one to one. */
public sealed interface IndexFilter permits TermsFilter, RangeFilter, AnyOfFilter {}
