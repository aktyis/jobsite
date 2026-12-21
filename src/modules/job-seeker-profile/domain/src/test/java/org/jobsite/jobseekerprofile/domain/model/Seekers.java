package org.jobsite.jobseekerprofile.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** Test fixtures of the JobSeeker aggregate. */
final class Seekers {

  static final Instant T0 = Instant.parse("2026-03-01T10:00:00Z");

  private Seekers() {}

  static JobSeeker registered() {
    return JobSeeker.register(
        new JobSeekerId(UUID.randomUUID()),
        new PersonName("Lina", "Haddad"),
        new ContactInfo(new EmailAddress("lina@example.ps"), new MobileNumber("+970591234567")),
        Gender.FEMALE,
        Language.EN,
        T0);
  }

  static JobSeeker active() {
    JobSeeker s = registered();
    s.activate();
    return s;
  }

  static List<EducationEntry> education() {
    return List.of(
        new EducationEntry(
            new EducationEntryId(UUID.randomUUID()),
            "BACHELOR",
            "Computer Science",
            "Birzeit University",
            LocalDate.of(2018, 9, 1),
            LocalDate.of(2022, 6, 30)));
  }

  static List<SkillEntry> skills() {
    return List.of(
        new SkillEntry(
            new SkillEntryId(UUID.randomUUID()),
            new SkillCode("JAVA"),
            SkillImportance.PRIMARY,
            SkillType.HARD,
            SkillSource.MANUAL,
            false));
  }

  static Address address() {
    return new Address(new Location("RAMALLAH", null), "Main street 1");
  }

  /** An ACTIVE seeker with every section and privacy setting filled. */
  static JobSeeker full() {
    JobSeeker s = active();
    s.replaceEducation(education());
    s.replaceSkills(skills());
    s.changeAddresses(address(), address());
    s.changeRecentSalary(new Money(java.math.BigDecimal.TEN, Currency.getInstance("ILS")));
    s.changeSocialAndBio(
        List.of(new SocialLink("Blog", java.net.URI.create("https://example.ps/lina"))),
        new UserText("Bio", Language.EN),
        new UserText("Statement", Language.EN));
    s.setPreferences(
        new JobPreference(Set.of(ContractType.FULL_TIME), Set.of("IT"), Set.of(), null, Set.of()));
    s.changeBehaviorConsent(true, T0);
    s.enablePublicLink("token-1", Set.of(PublicField.NAME), T0);
    s.addSupplementaryDocument(
        new SupplementaryDocument(new DocumentId(UUID.randomUUID()), "Certificate", T0));
    return s;
  }
}
