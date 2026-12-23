package org.jobsite.jobseekerprofile.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Input of {@code EditProfileSection}: one record per {@link ProfileSection} (package §10). */
public sealed interface SectionData
    permits SectionData.Personal,
        SectionData.Education,
        SectionData.Experience,
        SectionData.Skills,
        SectionData.Training,
        SectionData.RecentSalary,
        SectionData.Addresses,
        SectionData.SocialAndBio {

  /** The section this data replaces. */
  ProfileSection section();

  /** PERSONAL: name, gender, preferred language. */
  record Personal(String firstName, String lastName, Gender gender, Language preferredLanguage)
      implements SectionData {
    @Override
    public ProfileSection section() {
      return ProfileSection.PERSONAL;
    }
  }

  /** EDUCATION entries. */
  record Education(List<EducationInput> entries) implements SectionData {
    public Education {
      entries = entries == null ? List.of() : List.copyOf(entries);
    }

    @Override
    public ProfileSection section() {
      return ProfileSection.EDUCATION;
    }
  }

  /** One education entry. */
  record EducationInput(
      String educationLevel,
      String fieldOfStudy,
      String institution,
      LocalDate startDate,
      LocalDate endDate) {}

  /** EXPERIENCE entries. */
  record Experience(List<ExperienceInput> entries) implements SectionData {
    public Experience {
      entries = entries == null ? List.of() : List.copyOf(entries);
    }

    @Override
    public ProfileSection section() {
      return ProfileSection.EXPERIENCE;
    }
  }

  /** One experience entry. */
  record ExperienceInput(
      String company, String occupationCode, String roleTitle, YearMonth from, YearMonth to) {}

  /** SKILLS entries. */
  record Skills(List<SkillInput> entries) implements SectionData {
    public Skills {
      entries = entries == null ? List.of() : List.copyOf(entries);
    }

    @Override
    public ProfileSection section() {
      return ProfileSection.SKILLS;
    }
  }

  /** One skill entry. */
  record SkillInput(String skillCode, SkillImportance importance, SkillType skillType) {}

  /** TRAINING entries. */
  record Training(List<TrainingInput> entries) implements SectionData {
    public Training {
      entries = entries == null ? List.of() : List.copyOf(entries);
    }

    @Override
    public ProfileSection section() {
      return ProfileSection.TRAINING;
    }
  }

  /** One training entry. */
  record TrainingInput(String trainingProgramCode, String title, String issuer, LocalDate date) {}

  /** RECENT_SALARY ({@code amount == null} clears it). */
  record RecentSalary(BigDecimal amount, String currency) implements SectionData {
    @Override
    public ProfileSection section() {
      return ProfileSection.RECENT_SALARY;
    }
  }

  /** ADDRESSES: current and permanent (each nullable). */
  record Addresses(AddressInput current, AddressInput permanent) implements SectionData {
    @Override
    public ProfileSection section() {
      return ProfileSection.ADDRESSES;
    }
  }

  /** One address. */
  record AddressInput(String governorate, String locality, String line) {}

  /** SOCIAL_AND_BIO: links, bio, personal statement. */
  record SocialAndBio(
      List<SocialLinkInput> links, String bio, String personalStatement, Language language)
      implements SectionData {
    public SocialAndBio {
      links = links == null ? List.of() : List.copyOf(links);
    }

    @Override
    public ProfileSection section() {
      return ProfileSection.SOCIAL_AND_BIO;
    }
  }

  /** One social link. */
  record SocialLinkInput(String label, String url) {}
}
