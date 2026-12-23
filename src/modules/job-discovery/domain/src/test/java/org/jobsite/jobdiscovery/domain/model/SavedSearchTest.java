package org.jobsite.jobdiscovery.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.jobdiscovery.domain.Fx.*;

import java.util.UUID;
import org.jobsite.jobdiscovery.domain.event.SearchSavedRecorded;
import org.junit.jupiter.api.Test;

class SavedSearchTest {

  private static final SavedSearchId ID = new SavedSearchId(new UUID(9L, 1L));
  private static final AlertSetting ALERT = new AlertSetting(true, AlertDelivery.IMMEDIATE);

  private static SavedSearch saved() {
    return SavedSearch.create(
            ID,
            seeker(1),
            new SavedSearchName("Accounting Ramallah"),
            keywords("accountant"),
            ALERT,
            false,
            T0)
        .value();
  }

  @Test
  void u04EmptyCriteriaIsRejected() {
    assertThat(empty().isEmpty()).isTrue();
    var r = SavedSearch.create(ID, seeker(1), new SavedSearchName("x"), empty(), ALERT, false, T0);
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("JOB_DISCOVERY_EMPTY_CRITERIA");
  }

  @Test
  void everySingleCriterionMakesCriteriaNonEmpty() {
    var base = empty();
    assertThat(keywords("a").isEmpty()).isFalse();
    assertThat(
            new SearchCriteria(
                    null, set0(), null, null, null, null, null, null, null, null, set("X"))
                .isEmpty())
        .isFalse();
    assertThat(
            new SearchCriteria(
                    null,
                    null,
                    null,
                    null,
                    PostedWithin.LAST_7_DAYS,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null)
                .isEmpty())
        .isFalse();
    assertThat(
            new SearchCriteria(
                    null,
                    null,
                    null,
                    null,
                    null,
                    java.time.LocalDate.now(),
                    null,
                    null,
                    null,
                    null,
                    null)
                .isEmpty())
        .isFalse();
    assertThat(base.isEmpty()).isTrue();
  }

  private static java.util.Set<org.jobsite.buildingblocks.sharedkernel.Location> set0() {
    return java.util.Set.of();
  }

  @Test
  void u05CreateRecordsEventAndStartsAtVersionZero() {
    SavedSearch s = saved();
    assertThat(s.version()).isZero();
    assertThat(s.name().value()).isEqualTo("Accounting Ramallah");
    assertThat(s.ownerId()).isEqualTo(seeker(1));
    assertThat(s.alert()).isEqualTo(ALERT);
    assertThat(s.alertsSuspended()).isFalse();
    assertThat(s.createdAt()).isEqualTo(T0);
    assertThat(s.updatedAt()).isEqualTo(T0);
    assertThat(s.criteria().keywords()).isEqualTo("accountant");
    assertThat(s.pullDomainEvents()).containsExactly(new SearchSavedRecorded(seeker(1), ID, T0));
  }

  @Test
  void createKeepsSuspendedFlag() {
    var s =
        SavedSearch.create(ID, seeker(1), new SavedSearchName("x"), keywords("a"), ALERT, true, T0)
            .value();
    assertThat(s.alertsSuspended()).isTrue();
  }

  @Test
  void u06AssertOwner() {
    SavedSearch s = saved();
    assertThat(s.assertOwner(seeker(1)).isSuccess()).isTrue();
    var r = s.assertOwner(seeker(2));
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("JOB_DISCOVERY_NOT_OWNER");
  }

  @Test
  void updateReturnsNewAggregateWithBumpedVersionAndKeepsOwnerAndSuspension() {
    SavedSearch s = saved();
    s.suspendAlerts();
    SavedSearch u =
        s.update(
                new SavedSearchName("New"),
                keywords("b"),
                new AlertSetting(false, AlertDelivery.DIGEST),
                T1)
            .value();
    assertThat(u.version()).isEqualTo(1L);
    assertThat(u.id()).isEqualTo(ID);
    assertThat(u.ownerId()).isEqualTo(seeker(1));
    assertThat(u.name().value()).isEqualTo("New");
    assertThat(u.criteria().keywords()).isEqualTo("b");
    assertThat(u.alert().enabled()).isFalse();
    assertThat(u.alertsSuspended()).isTrue();
    assertThat(u.createdAt()).isEqualTo(T0);
    assertThat(u.updatedAt()).isEqualTo(T1);
    assertThat(s.version()).isZero();
  }

  @Test
  void updateWithEmptyCriteriaFails() {
    var r = saved().update(new SavedSearchName("x"), empty(), ALERT, T1);
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("JOB_DISCOVERY_EMPTY_CRITERIA");
  }

  @Test
  void suspendAndResume() {
    SavedSearch s = saved();
    s.suspendAlerts();
    assertThat(s.alertsSuspended()).isTrue();
    s.resumeAlerts();
    assertThat(s.alertsSuspended()).isFalse();
  }

  @Test
  void rehydrateKeepsEverything() {
    SavedSearch s =
        SavedSearch.rehydrate(
            ID, 7L, seeker(1), new SavedSearchName("n"), keywords("k"), ALERT, true, T0, T1);
    assertThat(s.version()).isEqualTo(7L);
    assertThat(s.alertsSuspended()).isTrue();
    assertThat(s.updatedAt()).isEqualTo(T1);
    assertThat(s.pullDomainEvents()).isEmpty();
  }

  @Test
  void u07NameBoundaries() {
    assertThat(SavedSearchName.of("  ").isFailure()).isTrue();
    assertThat(SavedSearchName.of(null).isFailure()).isTrue();
    assertThat(SavedSearchName.of("a".repeat(100)).isSuccess()).isTrue();
    var r = SavedSearchName.of("a".repeat(101));
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("JOB_DISCOVERY_INVALID_NAME");
    assertThat(SavedSearchName.of("  pad  ").value().normalized()).isEqualTo("pad");
    assertThatThrownBy(() -> new SavedSearchName("  "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SavedSearchName("a".repeat(101)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new SavedSearchName("a".repeat(100)).value()).hasSize(100);
    assertThat(SavedSearchName.of(" " + "a".repeat(100) + " ").isSuccess()).isTrue();
  }

  @Test
  void nameNormalizedIsCaseInsensitive() {
    assertThat(new SavedSearchName("Acc").normalized())
        .isEqualTo(new SavedSearchName("acc").normalized());
  }
}
