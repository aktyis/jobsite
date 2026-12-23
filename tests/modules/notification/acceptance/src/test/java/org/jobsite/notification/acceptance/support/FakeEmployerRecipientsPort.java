package org.jobsite.notification.acceptance.support;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.port.EmployerRecipientsPort;

/** Port fake (BC-05 membership): the members of an employer, OWNER first; empty / UNAVAILABLE. */
public final class FakeEmployerRecipientsPort implements EmployerRecipientsPort {

  private final Map<EmployerId, List<UserAccountId>> members = new HashMap<>();
  private boolean unavailable;
  private int calls;

  @Override
  public Result<List<UserAccountId>> memberAccounts(EmployerId employerId) {
    calls++;
    if (unavailable) {
      return Result.failure(
          Error.unavailable(Codes.RECIPIENT_LOOKUP_UNAVAILABLE, "membership down (test)"));
    }
    return Result.success(members.getOrDefault(employerId, List.of()));
  }

  public void members(EmployerId employer, List<UserAccountId> accounts) {
    members.put(employer, List.copyOf(accounts));
  }

  public void unavailable(boolean value) {
    this.unavailable = value;
  }

  public int calls() {
    return calls;
  }
}
