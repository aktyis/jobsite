package org.jobsite.jobseekerprofile.contracts.api;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * A seeker account as shown in the back office (package §9.3).
 *
 * @param jobSeekerId the seeker
 * @param firstName first name
 * @param lastName last name
 * @param accountStatus account status name
 * @param onboardingLevel completed onboarding level
 * @param registeredAt registration time
 */
public record JobSeekerAccountSummary(
    JobSeekerId jobSeekerId,
    String firstName,
    String lastName,
    String accountStatus,
    int onboardingLevel,
    Instant registeredAt) {}
