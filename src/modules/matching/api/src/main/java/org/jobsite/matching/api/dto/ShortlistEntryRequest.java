package org.jobsite.matching.api.dto;

import java.util.UUID;

/** Adds a seeker to a shortlist. */
public record ShortlistEntryRequest(UUID jobSeekerId) {}
