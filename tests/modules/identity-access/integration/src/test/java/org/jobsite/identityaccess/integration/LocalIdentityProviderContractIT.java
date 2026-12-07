package org.jobsite.identityaccess.integration;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;
import org.jobsite.identityaccess.integration.support.ExternalIdentityProviderContract;
import org.jobsite.identityaccess.integration.support.IdentityAccessIntegrationTest;
import org.junit.jupiter.api.Nested;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * T-BC01-I11 (default run): the port contract against the {@code LocalExternalIdentityProvider}
 * (bcrypt, module-signed JWT, local TOTP, table {@code local_credential}), the Phase 1 adapter
 * selected by {@code jobsite.adapters.identity-provider=stub}.
 */
class LocalIdentityProviderContractIT extends IdentityAccessIntegrationTest {

  @Autowired ExternalIdentityProvider adapter;
  @Autowired MutableClock adapterClock;

  @Nested
  class Contract extends ExternalIdentityProviderContract {

    @Override
    protected ExternalIdentityProvider provider() {
      return adapter;
    }

    @Override
    protected Instant now() {
      return adapterClock.instant();
    }

    @Override
    protected void nextTotpStep() {
      adapterClock.advance(java.time.Duration.ofSeconds(30));
    }

    @Override
    protected void prepareAccount(UserAccountId id, String email, String mobile) {
      jdbc.sql(
              "INSERT INTO identity_access.user_account (user_account_id, account_type, email, mobile,"
                  + " preferred_language, status, created_at, version)"
                  + " VALUES (:id, 'SEEKER', :email, :mobile, 'ar', 'PENDING_ACTIVATION', now(), 0)")
          .param("id", id.value())
          .param("email", email)
          .param("mobile", mobile)
          .update();
    }
  }
}
