package org.jobsite.identityaccess.application.query;

import org.jobsite.buildingblocks.application.Query;

/** The current password rules (AC-BC01-14). */
public record GetPasswordPolicy() implements Query<PasswordPolicyView> {}
