package org.jobsite.employer.contracts.api;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * An officer decision in a {@link VerificationCaseView} (package §9.3).
 *
 * @param officerId the acting staff user account
 * @param decision decision name
 * @param reason reason or note, may be {@code null}
 * @param at decision time
 */
public record DecisionView(UserAccountId officerId, String decision, String reason, Instant at) {}
