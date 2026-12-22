package org.jobsite.matching.application.subscriber;

import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobseekerprofile.contracts.events.LocationPayload;
import org.jobsite.jobseekerprofile.contracts.events.PreferencesPayload;
import org.jobsite.jobseekerprofile.contracts.events.SalaryRangePayload;
import org.jobsite.matching.domain.model.JobPreference;

/** Maps the #6 payload to the preference of the projection; unusable parts are left out. */
final class PreferenceMapper {

  private PreferenceMapper() {}

  static JobPreference map(PreferencesPayload p) {
    if (p == null) {
      return new JobPreference(Set.of(), Set.of(), Set.of(), null, Set.of());
    }
    Set<ContractType> types = new HashSet<>();
    for (String t : orEmpty(p.jobTypes())) {
      enumOf(ContractType.class, t, types);
    }
    Set<WorkArrangement> arrangements = new HashSet<>();
    for (String a : orEmpty(p.workArrangements())) {
      enumOf(WorkArrangement.class, a, arrangements);
    }
    Set<Location> locations = new HashSet<>();
    for (LocationPayload l : orEmpty(p.locations())) {
      if (l != null && l.governorate() != null && !l.governorate().isBlank()) {
        locations.add(new Location(l.governorate(), l.locality()));
      }
    }
    return new JobPreference(
        types,
        new HashSet<>(orEmpty(p.industryCodes())),
        locations,
        salary(p.salaryRange()),
        arrangements);
  }

  private static SalaryRange salary(SalaryRangePayload s) {
    if (s == null) {
      return null;
    }
    try {
      Currency currency = s.currency() == null ? null : Currency.getInstance(s.currency());
      return SalaryRange.of(s.min(), s.max(), currency).fold(v -> v, e -> null);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static <E extends Enum<E>> void enumOf(Class<E> type, String name, Set<E> into) {
    try {
      into.add(Enum.valueOf(type, name));
    } catch (IllegalArgumentException | NullPointerException e) {
      // an unknown value is not a preference we can use
    }
  }

  private static <T> List<T> orEmpty(List<T> list) {
    return list == null ? List.of() : list;
  }
}
