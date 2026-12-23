package org.jobsite.backoffice.domain.model;

/** A code and how many published postings carry it. */
public record GroupCount(String code, long count) {}
