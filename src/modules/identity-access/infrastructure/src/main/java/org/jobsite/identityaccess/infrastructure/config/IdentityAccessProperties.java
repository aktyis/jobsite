package org.jobsite.identityaccess.infrastructure.config;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code jobsite.identity-access.*} (package §11 application properties).
 *
 * @param publicBaseUrl base of the email verification link
 * @param bootstrapAdmin the first ADMIN created at startup (G-XQ-13)
 * @param keycloak Keycloak admin API settings ({@code identity-provider=keycloak})
 * @param localIdp settings of the local IdP ({@code identity-provider=stub})
 * @param mfaSecret secret the TOTP encryption key is derived from (Keycloak adapter)
 */
@ConfigurationProperties("jobsite.identity-access")
public record IdentityAccessProperties(
    URI publicBaseUrl,
    BootstrapAdmin bootstrapAdmin,
    Keycloak keycloak,
    LocalIdp localIdp,
    String mfaSecret) {

  public IdentityAccessProperties {
    publicBaseUrl = publicBaseUrl == null ? URI.create("http://localhost:8080") : publicBaseUrl;
    bootstrapAdmin = bootstrapAdmin == null ? new BootstrapAdmin(null, null) : bootstrapAdmin;
    keycloak = keycloak == null ? new Keycloak(null, null, null, null) : keycloak;
    localIdp = localIdp == null ? new LocalIdp(null, null) : localIdp;
  }

  /**
   * The bootstrap ADMIN.
   *
   * @param email login email of the bootstrap ADMIN; blank skips the bootstrap
   * @param mobile mobile of the bootstrap ADMIN (receives the set-password code)
   */
  public record BootstrapAdmin(String email, String mobile) {

    /** Whether both values are set. */
    public boolean configured() {
      return email != null && !email.isBlank() && mobile != null && !mobile.isBlank();
    }
  }

  /**
   * Keycloak admin API settings.
   *
   * @param baseUrl e.g. {@code http://keycloak:8080}
   * @param realm the realm
   * @param clientId confidential client with realm-management user rights
   * @param clientSecret its secret
   */
  public record Keycloak(String baseUrl, String realm, String clientId, String clientSecret) {}

  /**
   * Local IdP settings.
   *
   * @param issuer {@code iss} of issued tokens (default {@code jobsite-local-idp})
   * @param secret module secret the HS256 and TOTP keys are derived from (dev default)
   */
  public record LocalIdp(String issuer, String secret) {

    public LocalIdp {
      issuer = issuer == null || issuer.isBlank() ? "jobsite-local-idp" : issuer;
      secret = secret == null || secret.isBlank() ? "local-idp-dev-only-secret-change-me" : secret;
    }
  }
}
