package org.jobsite.identityaccess.domain.model;

/** One rule of the password policy (U01 names). */
public enum PasswordRule {
  MIN_LENGTH,
  UPPER,
  LOWER,
  DIGIT,
  SYMBOL
}
