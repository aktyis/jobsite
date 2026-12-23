package org.jobsite.notification.acceptance.support;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.RecipientContact;
import org.jobsite.notification.domain.port.ContactLookupPort;

/** Port fake (BC-01 contact lookup): contact / empty / UNAVAILABLE; records every call. */
public final class FakeContactLookupPort implements ContactLookupPort {

  private final Map<UserAccountId, RecipientContact> contacts = new HashMap<>();
  private final List<UserAccountId> calls = new ArrayList<>();
  private boolean unavailable;

  @Override
  public Result<Optional<RecipientContact>> find(UserAccountId id) {
    calls.add(id);
    if (unavailable) {
      return Result.failure(
          Error.unavailable(Codes.RECIPIENT_LOOKUP_UNAVAILABLE, "contact lookup down (test)"));
    }
    return Result.success(Optional.ofNullable(contacts.get(id)));
  }

  /** Reads the contact without recording a call (test setup and assertions only). */
  public Optional<RecipientContact> peek(UserAccountId id) {
    return Optional.ofNullable(contacts.get(id));
  }

  public void put(
      UserAccountId id,
      String email,
      boolean emailVerified,
      String mobile,
      boolean mobileVerified,
      Language language) {
    contacts.put(
        id, new RecipientContact(id, email, emailVerified, mobile, mobileVerified, language));
  }

  /** IAM erased the contact (or never had one): the lookup answers empty. */
  public void erase(UserAccountId id) {
    contacts.remove(id);
  }

  public void unavailable(boolean value) {
    this.unavailable = value;
  }

  public long callsFor(UserAccountId id) {
    return calls.stream().filter(id::equals).count();
  }

  public int totalCalls() {
    return calls.size();
  }
}
