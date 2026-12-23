package org.jobsite.jobseekerprofile.integration.support;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.SectionData;
import org.jobsite.jobseekerprofile.domain.model.SkillImportance;
import org.jobsite.jobseekerprofile.domain.model.SkillType;

/** Ready-made {@link SectionData} values (one record per {@code ProfileSection}, package §10). */
public final class ItSections {

  private ItSections() {}

  public static SectionData.Personal personal(String first, String last) {
    return new SectionData.Personal(first, last, Gender.FEMALE, Language.AR);
  }

  public static SectionData.Education education(String institution) {
    return new SectionData.Education(
        List.of(
            new SectionData.EducationInput(
                StubTaxonomyReader.BACHELOR,
                "Computer Science",
                institution,
                LocalDate.of(2015, 9, 1),
                LocalDate.of(2019, 6, 30))));
  }

  public static SectionData.Education educationWithLevel(String levelCode) {
    return new SectionData.Education(
        List.of(
            new SectionData.EducationInput(
                levelCode, "Physics", "Birzeit University", LocalDate.of(2015, 9, 1), null)));
  }

  public static SectionData.Education educationEndingBeforeStart() {
    return new SectionData.Education(
        List.of(
            new SectionData.EducationInput(
                StubTaxonomyReader.BACHELOR,
                "Physics",
                "Birzeit University",
                LocalDate.of(2019, 9, 1),
                LocalDate.of(2018, 6, 30))));
  }

  public static SectionData.Experience experience(String company, String occupationCode) {
    return new SectionData.Experience(
        List.of(
            new SectionData.ExperienceInput(
                company, occupationCode, "Backend developer", YearMonth.of(2020, 1), null)));
  }

  public static SectionData.Skills skills(String... codes) {
    return new SectionData.Skills(
        java.util.Arrays.stream(codes)
            .map(c -> new SectionData.SkillInput(c, SkillImportance.PRIMARY, SkillType.HARD))
            .toList());
  }

  public static SectionData.Skills primaryHardAndSecondarySoft(String hard, String soft) {
    return new SectionData.Skills(
        List.of(
            new SectionData.SkillInput(hard, SkillImportance.PRIMARY, SkillType.HARD),
            new SectionData.SkillInput(soft, SkillImportance.SECONDARY, SkillType.SOFT)));
  }

  public static SectionData.Training training(String programCode, String title) {
    return new SectionData.Training(
        List.of(
            new SectionData.TrainingInput(
                programCode, title, "Vocational Training Centre", LocalDate.of(2021, 3, 1))));
  }

  public static SectionData.RecentSalary salary(String amount) {
    return new SectionData.RecentSalary(new BigDecimal(amount), "ILS");
  }

  public static SectionData.Addresses addresses(String currentGovernorate) {
    return new SectionData.Addresses(
        new SectionData.AddressInput(currentGovernorate, "AL_BIREH", "Main street 1"),
        new SectionData.AddressInput("NABLUS", null, null));
  }

  public static SectionData.SocialAndBio socialAndBio(String url) {
    return new SectionData.SocialAndBio(
        List.of(new SectionData.SocialLinkInput("LinkedIn", url)),
        "Backend developer from Ramallah.",
        "I build reliable systems.",
        Language.EN);
  }

  public static SectionData.SocialAndBio emptySocialAndBio() {
    return new SectionData.SocialAndBio(List.of(), null, null, Language.EN);
  }
}
