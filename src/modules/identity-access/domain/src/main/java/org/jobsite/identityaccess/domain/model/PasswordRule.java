package org.jobsite.identityaccess.domain.model;

/** One rule of the password policy (U01 names). */
public enum PasswordRule {
  MIN_LENGTH,
  UPPER,
  LOWER,
  DIGIT,
  SYMBOL,
  /** At most 64 characters and 72 UTF-8 bytes (bcrypt input limit). */
  MAX_LENGTH
}
