package org.jobsite.jobseekerprofile.application.query;

/** Completeness (US-12): percent, next missing section ({@code null} at 100), nudges hidden. */
public record ProfileCompletenessDto(
    int percent, String nextMissingSection, boolean nudgesDismissed) {}
