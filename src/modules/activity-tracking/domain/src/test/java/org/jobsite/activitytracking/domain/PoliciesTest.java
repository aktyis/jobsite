package org.jobsite.activitytracking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.activitytracking.domain.Fixtures.SEEKER;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.SeekerConsent;
import org.jobsite.activitytracking.domain.model.SignalCandidate;
import org.jobsite.activitytracking.domain.model.SignalType;
import org.jobsite.activitytracking.domain.policy.ConsentPolicy;
import org.jobsite.activitytracking.domain.policy.KeywordNormalizer;
import org.jobsite.activitytracking.domain.policy.RetentionPolicy;
import org.jobsite.activitytracking.domain.policy.SignalWeightingPolicy;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.activitytracking.domain.service.BehaviorSignalFactory;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PoliciesTest {

  private static final Instant T = Instant.parse("2027-12-01T10:00:00Z");

  private static final class MapConsents implements SeekerConsentRepository {
    final Map<JobSeekerId, SeekerConsent> rows = new HashMap<>();

    @Override
    public Optional<SeekerConsent> find(JobSeekerId id) {
      return Optional.ofNullable(rows.get(id));
    }

    @Override
    public void save(SeekerConsent consent) {
      rows.put(consent.jobSeekerId(), consent);
    }

    @Override
    public void delete(JobSeekerId id) {
      rows.remove(id);
    }
  }

  private static SeekerConsent consent(boolean given, Instant at) {
    return new SeekerConsent(SEEKER, given, at, UUID.randomUUID());
  }

  @Test
  @DisplayName(
      "T-BC10-U08 default weights: VIEWED 1.0 < SAVED 3.0 < APPLIED 5.0 < HIRED 8.0, and the rest as in package §7")
  void defaultWeights() {
    SignalWeightingPolicy p = SignalWeightingPolicy.defaults();
    assertThat(p.weightOf(SignalType.VIEWED)).isEqualTo(1.0);
    assertThat(p.weightOf(SignalType.SEARCHED)).isEqualTo(0.5);
    assertThat(p.weightOf(SignalType.SAVED)).isEqualTo(3.0);
    assertThat(p.weightOf(SignalType.ADDED_TO_POOL)).isEqualTo(4.0);
    assertThat(p.weightOf(SignalType.SHORTLISTED)).isEqualTo(4.0);
    assertThat(p.weightOf(SignalType.APPLIED)).isEqualTo(5.0);
    assertThat(p.weightOf(SignalType.HIRED)).isEqualTo(8.0);
    assertThat(p.weightOf(SignalType.DISMISSED)).isEqualTo(-2.0);
  }

  @Test
  @DisplayName(
      "T-BC10-U09 SAVED 0.5 below VIEWED 1.0, equal weights, a missing type and a non-finite weight all fail validation")
  void weightValidation() {
    Map<SignalType, Double> saved = SignalWeightingPolicy.defaultWeights();
    saved.put(SignalType.SAVED, 0.5);
    assertThatThrownBy(() -> SignalWeightingPolicy.of(saved))
        .isInstanceOf(IllegalArgumentException.class);
    Map<SignalType, Double> equal = SignalWeightingPolicy.defaultWeights();
    equal.put(SignalType.SAVED, 1.0);
    assertThatThrownBy(() -> SignalWeightingPolicy.of(equal))
        .isInstanceOf(IllegalArgumentException.class);
    Map<SignalType, Double> applied = SignalWeightingPolicy.defaultWeights();
    applied.put(SignalType.APPLIED, 3.0);
    assertThatThrownBy(() -> SignalWeightingPolicy.of(applied))
        .isInstanceOf(IllegalArgumentException.class);
    Map<SignalType, Double> hired = SignalWeightingPolicy.defaultWeights();
    hired.put(SignalType.HIRED, 5.0);
    assertThatThrownBy(() -> SignalWeightingPolicy.of(hired))
        .isInstanceOf(IllegalArgumentException.class);
    Map<SignalType, Double> missing = SignalWeightingPolicy.defaultWeights();
    missing.remove(SignalType.DISMISSED);
    assertThatThrownBy(() -> SignalWeightingPolicy.of(missing))
        .isInstanceOf(IllegalArgumentException.class);
    Map<SignalType, Double> nan = SignalWeightingPolicy.defaultWeights();
    nan.put(SignalType.SEARCHED, Double.NaN);
    assertThatThrownBy(() -> SignalWeightingPolicy.of(nan))
        .isInstanceOf(IllegalArgumentException.class);
    Map<SignalType, Double> custom = SignalWeightingPolicy.defaultWeights();
    custom.put(SignalType.SAVED, 3.5);
    assertThat(SignalWeightingPolicy.of(custom).weightOf(SignalType.SAVED)).isEqualTo(3.5);
  }

  @Test
  @DisplayName(
      "T-BC10-U10 no consent row: ConsentPolicy.allows is false; a true row allows, a false row does not (INV-BC10-02)")
  void consentPolicy() {
    MapConsents consents = new MapConsents();
    ConsentPolicy policy = new ConsentPolicy(consents);
    assertThat(policy.allows(SEEKER)).isFalse();
    consents.save(consent(true, T));
    assertThat(policy.allows(SEEKER)).isTrue();
    consents.save(consent(false, T.plusSeconds(1)));
    assertThat(policy.allows(SEEKER)).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC10-U11 a #47 applies only if strictly newer: older and equal are ignored, newer replaces (INV-BC10-09)")
  void consentOrdering() {
    SeekerConsent current = consent(true, T);
    assertThat(SeekerConsent.accept(Optional.of(current), consent(false, T.minusSeconds(1))))
        .isEmpty();
    assertThat(SeekerConsent.accept(Optional.of(current), consent(false, T))).isEmpty();
    SeekerConsent newer = consent(false, T.plusSeconds(1));
    assertThat(SeekerConsent.accept(Optional.of(current), newer)).contains(newer);
    assertThat(SeekerConsent.accept(Optional.empty(), newer)).contains(newer);
  }

  @Test
  @DisplayName(
      "T-BC10-U12 retention: 365 days default for JOB_VIEWED and CANDIDATE_SEARCHED, none for business types")
  void defaultRetention() {
    RetentionPolicy p = RetentionPolicy.defaults();
    assertThat(p.retentionOf(ActivityType.JOB_VIEWED)).contains(Duration.ofDays(365));
    assertThat(p.retentionOf(ActivityType.CANDIDATE_SEARCHED)).contains(Duration.ofDays(365));
    for (ActivityType type : ActivityType.values()) {
      assertThat(p.retentionOf(type).isEmpty()).isEqualTo(type.business());
      assertThat(p.isBusiness(type)).isEqualTo(type.business());
    }
    assertThat(p.retentionOf(ActivityType.JOB_APPLIED)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-U13 per-type override P90D applies; a type left without retention, a non-positive duration or a business override fails construction (INV-BC10-06)")
  void retentionOverridesAndCompleteness() {
    RetentionPolicy p =
        RetentionPolicy.of(
            Duration.ofDays(365), Map.of(ActivityType.JOB_VIEWED, Duration.parse("P90D")));
    assertThat(p.retentionOf(ActivityType.JOB_VIEWED)).contains(Duration.ofDays(90));
    assertThat(p.retentionOf(ActivityType.JOB_SAVED)).contains(Duration.ofDays(365));
    assertThatThrownBy(
            () -> RetentionPolicy.of(null, Map.of(ActivityType.JOB_VIEWED, Duration.ofDays(1))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> RetentionPolicy.of(Duration.ZERO, Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> RetentionPolicy.of(Duration.ofDays(-1), Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            RetentionPolicy.of(
                Duration.ofDays(1), Map.of(ActivityType.JOB_APPLIED, Duration.ofDays(1))))
        .isInstanceOf(IllegalArgumentException.class);
    Map<ActivityType, Duration> gap = new EnumMap<>(ActivityType.class);
    for (ActivityType type : ActivityType.values()) {
      if (!type.business() && type != ActivityType.ACCOUNT_LOCKED) {
        gap.put(type, Duration.ofDays(1));
      }
    }
    assertThatThrownBy(() -> new RetentionPolicy(gap)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName(
      "INV-BC10-04 keywords: trimmed, lower-cased, whitespace collapsed, cut at 100; null and blank give an empty text")
  void keywords() {
    assertThat(KeywordNormalizer.normalize("  Senior \t NURSE\n ")).isEqualTo("senior nurse");
    assertThat(KeywordNormalizer.normalize(null)).isEmpty();
    assertThat(KeywordNormalizer.normalize("   ")).isEmpty();
    assertThat(KeywordNormalizer.normalize("a".repeat(100))).hasSize(100);
    assertThat(KeywordNormalizer.normalize("a".repeat(101))).hasSize(100);
  }

  @Test
  @DisplayName("keywords: Unicode whitespace collapses; the cut never splits a surrogate pair")
  void keywordsUnicode() {
    assertThat(KeywordNormalizer.normalize("\u00a0nurse\u00a0\u00a0 day\u2003"))
        .isEqualTo("nurse day");
    String cutInPair = "a".repeat(99) + "\uD83D\uDE00"; // emoji starts at index 99
    assertThat(KeywordNormalizer.normalize(cutInPair)).isEqualTo("a".repeat(99));
    assertThat(KeywordNormalizer.normalize("a".repeat(99) + " b")).isEqualTo("a".repeat(99));
  }

  @Test
  @DisplayName("BehaviorSignalFactory weights the candidate and keeps the source's time and id")
  void signalFactory() {
    UUID source = UUID.randomUUID();
    var signal =
        new BehaviorSignalFactory()
            .create(
                new SignalCandidate(SEEKER, SignalType.SAVED, Fixtures.JOB),
                SignalWeightingPolicy.defaults(),
                T,
                source);
    assertThat(signal.weight()).isEqualTo(3.0);
    assertThat(signal.signalType()).isEqualTo(SignalType.SAVED);
    assertThat(signal.jobSeekerId()).isEqualTo(SEEKER);
    assertThat(signal.jobPostingId()).isEqualTo(Fixtures.JOB);
    assertThat(signal.occurredAt()).isEqualTo(T);
    assertThat(signal.sourceEventId()).isEqualTo(source);
  }
}
