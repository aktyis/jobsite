package org.jobsite.jobseekerprofile.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobseekerprofile.application.command.TestSeekers;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.PreferencesDto;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.SalaryRange;
import org.junit.jupiter.api.Test;

/** T9: preferences as the owner and CVA see them. */
class PreferencesViewTest {

  @Test
  void preferencesAreMappedWithSortedLocationsAndCurrency() {
    JobSeeker s = TestSeekers.active();
    Set<Location> locations = new LinkedHashSet<>();
    locations.add(new Location("RAMALLAH", "AL_BIREH"));
    locations.add(new Location("NABLUS", null));
    s.setPreferences(
        new JobPreference(
            Set.of(ContractType.FULL_TIME),
            Set.of("IT"),
            locations,
            new SalaryRange(BigDecimal.ONE, BigDecimal.TEN, Currency.getInstance("ILS")),
            Set.of(WorkArrangement.ONLINE)));

    PreferencesDto expected =
        new PreferencesDto(
            List.of("FULL_TIME"),
            List.of("IT"),
            List.of(new LocationDto("NABLUS", null), new LocationDto("RAMALLAH", "AL_BIREH")),
            BigDecimal.ONE,
            BigDecimal.TEN,
            "ILS",
            List.of("ONLINE"));
    assertThat(ProfileViews.mine(s).preferences()).isEqualTo(expected);
    assertThat(ProfileViews.confirmed(s).preferences()).isEqualTo(expected);
  }

  @Test
  void noSalaryRangeMeansNoCurrency() {
    JobSeeker s = TestSeekers.active();
    s.setPreferences(
        new JobPreference(
            Set.of(ContractType.FULL_TIME),
            Set.of(),
            Set.of(),
            new SalaryRange(null, null, null),
            Set.of()));
    PreferencesDto p = ProfileViews.preferences(s.preferences());
    assertThat(p.currency()).isNull();
    assertThat(p.salaryMin()).isNull();
    assertThat(ProfileViews.preferences(JobPreference.empty()).currency()).isNull();
  }
}
