package org.jobsite.jobseekerprofile.domain.model;

/** Highest onboarding level completed (package §5.1.b). */
public enum OnboardingLevel {
  LEVEL_1(1),
  LEVEL_2(2),
  LEVEL_3(3);

  private final int number;

  OnboardingLevel(int number) {
    this.number = number;
  }

  public int number() {
    return number;
  }

  /** The level with this number, or {@code null}. */
  public static OnboardingLevel ofNumber(int number) {
    for (OnboardingLevel l : values()) {
      if (l.number == number) {
        return l;
      }
    }
    return null;
  }
}
