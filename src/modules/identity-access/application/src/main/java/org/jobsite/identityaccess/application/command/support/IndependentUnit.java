package org.jobsite.identityaccess.application.command.support;

import java.util.function.Supplier;

/**
 * Runs work in its own unit of work that commits even when the calling command ends in a Failure
 * (package §14.1 step 2: failed OTP attempts, failed logins, the lockout and its {@code
 * AccountLocked} event, access-log rows of failures). Production: a {@code REQUIRES_NEW}
 * transaction; acceptance default: {@link SeparateThreadUnit}.
 */
@FunctionalInterface
public interface IndependentUnit {

  /** Runs {@code work} independently of the caller's unit of work and returns its value. */
  <T> T run(Supplier<T> work);

  /** Runs {@code work} independently of the caller's unit of work. */
  default void run(Runnable work) {
    run(() -> {
      work.run();
      return null;
    });
  }
}
