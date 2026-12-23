package org.jobsite.backoffice.domain.port;

/** Serialises read-modify-write sequences across nodes (package 8). */
public interface AdminActionLock {

  /**
   * Takes the transaction-scoped matching policy lock; blocks until free, released at the end of
   * the surrounding transaction.
   */
  void lockMatchingPolicy();
}
