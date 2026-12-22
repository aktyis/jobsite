package org.jobsite.matching.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** A saved candidate. */
public record TalentPoolMember(JobSeekerId jobSeekerId, Instant addedAt, UserAccountId addedBy) {}
