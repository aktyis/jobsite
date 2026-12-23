package org.jobsite.jobdiscovery.application.command;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.contracts.events.CriteriaLocationPayload;
import org.jobsite.jobdiscovery.contracts.events.SearchCriteriaPayload;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;

/** Flattens the criteria for #29 (R14: events carry plain values, no kernel value objects). */
final class CriteriaPayloads {

  private CriteriaPayloads() {}

  static SearchCriteriaPayload of(SearchCriteria c) {
    List<CriteriaLocationPayload> locations =
        c.locations().stream()
            .sorted(
                Comparator.comparing(Location::governorateCode)
                    .thenComparing(l -> l.localityCode() == null ? "" : l.localityCode()))
            .map(l -> new CriteriaLocationPayload(l.governorateCode(), l.localityCode()))
            .toList();
    var salary = c.salaryRange();
    var experience = c.experienceRange();
    return new SearchCriteriaPayload(
        c.keywords(),
        locations,
        salary == null ? null : salary.min(),
        salary == null ? null : salary.max(),
        salary == null || salary.currency() == null ? null : salary.currency().getCurrencyCode(),
        names(c.contractTypes().stream().map(ContractType::name).collect(Collectors.toSet())),
        c.postedWithin() == null ? null : c.postedWithin().name(),
        c.deadlineBefore(),
        c.skills().stream().map(SkillCode::value).collect(Collectors.toSet()),
        c.educationLevel() == null ? null : c.educationLevel().code(),
        c.trainings().stream().map(TrainingProgramCode::value).collect(Collectors.toSet()),
        experience == null ? null : experience.minYears(),
        experience == null ? null : experience.maxYears(),
        c.sectors());
  }

  private static Set<String> names(Set<String> s) {
    return s;
  }
}
