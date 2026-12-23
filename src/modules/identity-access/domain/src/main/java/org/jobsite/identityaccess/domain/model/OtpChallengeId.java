package org.jobsite.identityaccess.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/**
 * Identity of a {@code OtpChallenge}.
 *
 * @param value the UUID
 */
public record OtpChallengeId(UUID value) implements TypedId {

  public OtpChallengeId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
