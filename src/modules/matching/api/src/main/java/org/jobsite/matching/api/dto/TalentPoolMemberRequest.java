package org.jobsite.matching.api.dto;

import java.util.UUID;

/** Adds a seeker to the talent pool. */
public record TalentPoolMemberRequest(UUID jobSeekerId) {}
