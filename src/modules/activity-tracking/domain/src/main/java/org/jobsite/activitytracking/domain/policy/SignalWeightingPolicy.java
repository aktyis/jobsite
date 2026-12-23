package org.jobsite.activitytracking.domain.policy;

import java.util.EnumMap;
import java.util.Map;
import org.jobsite.activitytracking.domain.model.SignalType;

/**
 * Weight of each signal type (package §7, BC10-Q01). The ordering {@code VIEWED < SAVED < APPLIED <
 * HIRED} is validated when the policy is built.
 */
public record SignalWeightingPolicy(Map<SignalType, Double> weights) {

  public SignalWeightingPolicy {
    EnumMap<SignalType, Double> copy = new EnumMap<>(SignalType.class);
    copy.putAll(weights);
    for (SignalType type : SignalType.values()) {
      Double w = copy.get(type);
      if (w == null || !Double.isFinite(w)) {
        throw new IllegalArgumentException("a finite weight is required for " + type);
      }
    }
    if (!(copy.get(SignalType.VIEWED) < copy.get(SignalType.SAVED)
        && copy.get(SignalType.SAVED) < copy.get(SignalType.APPLIED)
        && copy.get(SignalType.APPLIED) < copy.get(SignalType.HIRED))) {
      throw new IllegalArgumentException("weights must satisfy VIEWED < SAVED < APPLIED < HIRED");
    }
    weights = Map.copyOf(copy);
  }

  /** The package defaults. */
  public static SignalWeightingPolicy defaults() {
    return new SignalWeightingPolicy(defaultWeights());
  }

  /** The default weights as a mutable map, to be overridden and passed to {@link #of(Map)}. */
  public static Map<SignalType, Double> defaultWeights() {
    Map<SignalType, Double> m = new EnumMap<>(SignalType.class);
    m.put(SignalType.VIEWED, 1.0);
    m.put(SignalType.SEARCHED, 0.5);
    m.put(SignalType.SAVED, 3.0);
    m.put(SignalType.ADDED_TO_POOL, 4.0);
    m.put(SignalType.SHORTLISTED, 4.0);
    m.put(SignalType.APPLIED, 5.0);
    m.put(SignalType.HIRED, 8.0);
    m.put(SignalType.DISMISSED, -2.0);
    return m;
  }

  /** A policy from a weight for every signal type. */
  public static SignalWeightingPolicy of(Map<SignalType, Double> weights) {
    return new SignalWeightingPolicy(weights);
  }

  public double weightOf(SignalType type) {
    return weights.get(type);
  }
}
