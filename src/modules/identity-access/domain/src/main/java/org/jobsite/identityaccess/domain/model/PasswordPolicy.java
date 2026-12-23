package org.jobsite.identityaccess.domain.model;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Password rules from the security settings (package §5.3, INV-BC01-02).
 *
 * @param minLength minimum length, at least 8
 * @param requireUpper an upper-case letter is required
 * @param requireLower a lower-case letter is required
 * @param requireDigit a digit is required
 * @param requireSymbol a character that is neither letter nor digit is required
 */
public record PasswordPolicy(
    int minLength,
    boolean requireUpper,
    boolean requireLower,
    boolean requireDigit,
    boolean requireSymbol) {

  /** Longest accepted password in characters. */
  public static final int MAX_CHARS = 64;

  /** Longest accepted password in UTF-8 bytes (bcrypt reads at most 72). */
  public static final int MAX_UTF8_BYTES = 72;

  public PasswordPolicy {
    if (minLength < 8) {
      throw new IllegalArgumentException("minLength must be >= 8, was " + minLength);
    }
  }

  /** The rules the password fails, in rule order (empty when it satisfies the policy). */
  public List<PasswordRule> failedRules(RawPassword password) {
    char[] chars = password == null || password.value() == null ? new char[0] : password.value();
    boolean upper = false;
    boolean lower = false;
    boolean digit = false;
    boolean symbol = false;
    for (char c : chars) {
      if (Character.isUpperCase(c)) {
        upper = true;
      } else if (Character.isLowerCase(c)) {
        lower = true;
      } else if (Character.isDigit(c)) {
        digit = true;
      } else if (!Character.isLetter(c)) {
        symbol = true;
      }
    }
    List<PasswordRule> failed = new ArrayList<>();
    if (chars.length < minLength) {
      failed.add(PasswordRule.MIN_LENGTH);
    }
    if (requireUpper && !upper) {
      failed.add(PasswordRule.UPPER);
    }
    if (requireLower && !lower) {
      failed.add(PasswordRule.LOWER);
    }
    if (requireDigit && !digit) {
      failed.add(PasswordRule.DIGIT);
    }
    if (requireSymbol && !symbol) {
      failed.add(PasswordRule.SYMBOL);
    }
    if (chars.length > MAX_CHARS
        || new String(chars).getBytes(java.nio.charset.StandardCharsets.UTF_8).length
            > MAX_UTF8_BYTES) {
      failed.add(PasswordRule.MAX_LENGTH);
    }
    return List.copyOf(failed);
  }

  /** {@code IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION} listing every failed rule, or success. */
  public Result<Void> check(RawPassword password) {
    List<PasswordRule> failed = failedRules(password);
    return failed.isEmpty()
        ? Result.success()
        : Result.failure(IdentityAccessErrors.passwordPolicyViolation(failed));
  }
}
