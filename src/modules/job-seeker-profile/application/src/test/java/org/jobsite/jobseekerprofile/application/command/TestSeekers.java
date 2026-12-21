package org.jobsite.jobseekerprofile.application.command;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobseekerprofile.domain.model.Address;
import org.jobsite.jobseekerprofile.domain.model.ContactInfo;
import org.jobsite.jobseekerprofile.domain.model.EducationEntry;
import org.jobsite.jobseekerprofile.domain.model.EducationEntryId;
import org.jobsite.jobseekerprofile.domain.model.EmailAddress;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.MobileNumber;
import org.jobsite.jobseekerprofile.domain.model.PersonName;
import org.jobsite.jobseekerprofile.domain.model.SkillEntry;
import org.jobsite.jobseekerprofile.domain.model.SkillEntryId;
import org.jobsite.jobseekerprofile.domain.model.SkillImportance;
import org.jobsite.jobseekerprofile.domain.model.SkillSource;
import org.jobsite.jobseekerprofile.domain.model.SkillType;

/** JobSeeker fixtures for application tests. */
public final class TestSeekers {

  public static final Instant T0 = Instant.parse("2026-03-01T10:00:00Z");

  private TestSeekers() {}

  public static JobSeeker active() {
    JobSeeker s =
        JobSeeker.register(
            new JobSeekerId(UUID.randomUUID()),
            new PersonName("Lina", "Haddad"),
            new ContactInfo(new EmailAddress("lina@example.ps"), new MobileNumber("+970591234567")),
            Gender.FEMALE,
            Language.AR,
            T0);
    s.activate();
    return s;
  }

  public static void withLevel2Sections(JobSeeker s) {
    s.replaceEducation(
        List.of(
            new EducationEntry(
                new EducationEntryId(UUID.randomUUID()),
                "BACHELOR",
                "CS",
                "Birzeit",
                LocalDate.of(2018, 9, 1),
                LocalDate.of(2022, 6, 1))));
    s.replaceSkills(
        List.of(
            new SkillEntry(
                new SkillEntryId(UUID.randomUUID()),
                new SkillCode("JAVA"),
                SkillImportance.PRIMARY,
                SkillType.HARD,
                SkillSource.MANUAL,
                false)));
    s.changeAddresses(new Address(new Location("RAMALLAH", null), "Main street"), null);
  }
}
