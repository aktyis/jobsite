package org.jobsite.notification.domain.model;

import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** What the contact lookup knows about a recipient, read at send time and never stored. */
public record RecipientContact(
    UserAccountId id,
    String email,
    boolean emailVerified,
    String mobile,
    boolean mobileVerified,
    Language preferredLanguage) {}
