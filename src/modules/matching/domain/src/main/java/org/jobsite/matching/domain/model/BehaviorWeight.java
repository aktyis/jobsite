package org.jobsite.matching.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Accumulated weight of the signals of one seeker on one job. */
public record BehaviorWeight(BigDecimal totalWeight, int count, Instant lastSignalAt)
    implements ValueObject {

  public static final int SCALE = 3;

  public BehaviorWeight {
    Objects.requireNonNull(totalWeight, "totalWeight");
    Objects.requireNonNull(lastSignalAt, "lastSignalAt");
    totalWeight = totalWeight.setScale(SCALE, RoundingMode.HALF_UP);
  }

  /** Adds one signal (additive); the last signal time never moves backwards. */
  public BehaviorWeight plus(BigDecimal weight, Instant at) {
    return new BehaviorWeight(
        totalWeight.add(weight), count + 1, at.isAfter(lastSignalAt) ? at : lastSignalAt);
  }
}
