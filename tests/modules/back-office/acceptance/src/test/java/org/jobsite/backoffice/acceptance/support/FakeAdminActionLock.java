package org.jobsite.backoffice.acceptance.support;

import org.jobsite.backoffice.domain.port.AdminActionLock;

/**
 * The advisory lock of rule 11a; the fake only records the order of the lock against owner calls.
 */
public final class FakeAdminActionLock implements AdminActionLock {

  private final CallLog log;

  FakeAdminActionLock(CallLog log) {
    this.log = log;
  }

  @Override
  public void lockMatchingPolicy() {
    log.record("locks", "lockMatchingPolicy");
  }
}
