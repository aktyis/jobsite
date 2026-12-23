package org.jobsite.jobdiscovery.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.domain.model.PostedWithin;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.junit.jupiter.api.Test;

class CriteriaJsonTest {

  private final CriteriaJson json = new CriteriaJson(new ObjectMapper().findAndRegisterModules());

  @Test
  void everyFieldRoundTrips() {
    SearchCriteria c =
        new SearchCriteria(
            "accountant",
            Set.of(new Location("PS-RBH", null), new Location("PS-NBS", "NBS-1")),
            new SalaryRange(new BigDecimal("1000.50"), new BigDecimal("3000"), null),
            Set.of(ContractType.FULL_TIME, ContractType.PART_TIME),
            PostedWithin.LAST_30_DAYS,
            LocalDate.parse("2027-05-06"),
            Set.of(new SkillCode("S1"), new SkillCode("S2")),
            new EducationLevel("BACHELOR", 3),
            Set.of(new TrainingProgramCode("T1")),
            new ExperienceRange(1, 9),
            Set.of("FIN"));
    String s = json.write(c);
    assertThat(s).contains("\"schema\":1");
    assertThat(json.read(s)).isEqualTo(c);
  }

  @Test
  void minimalAndOpenEndedRangesRoundTrip() {
    SearchCriteria k =
        new SearchCriteria("k", null, null, null, null, null, null, null, null, null, null);
    assertThat(json.read(json.write(k))).isEqualTo(k);
    SearchCriteria open =
        new SearchCriteria(
            null,
            null,
            new SalaryRange(null, BigDecimal.TEN, null),
            null,
            null,
            null,
            null,
            null,
            null,
            new ExperienceRange(null, 4),
            Set.of("X"));
    assertThat(json.read(json.write(open))).isEqualTo(open);
    SearchCriteria open2 =
        new SearchCriteria(
            null,
            null,
            new SalaryRange(BigDecimal.ONE, null, null),
            null,
            null,
            null,
            null,
            null,
            null,
            new ExperienceRange(2, null),
            null);
    assertThat(json.read(json.write(open2))).isEqualTo(open2);
  }
}
