package org.jobsite.identityaccess.infrastructure.adapter;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.LoginIdentity;
import org.jobsite.identityaccess.domain.model.MfaEnrollment;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Phase 1 {@link ExternalIdentityProvider} ({@code jobsite.adapters.identity-provider=stub};
 * package §5.1, Q-BC01-P03): bcrypt passwords and an AES-GCM encrypted TOTP secret (RFC 6238,
 * SHA-1, 6 digits, 30 s, one step of tolerance) in {@code local_credential}; HS256 access and id
 * tokens signed with a module key and accepted by {@link #jwtDecoder()}. Time comes from the
 * injected {@link Clock}.
 */
public class LocalExternalIdentityProvider implements ExternalIdentityProvider {

  /** Lifetime of issued tokens; the idle timeout is enforced per request on the session. */
  public static final Duration TOKEN_TTL = Duration.ofHours(1);

  static final String AUDIENCE = "jobsite";

  private final JdbcClient jdbc;
  private final Clock clock;
  private final IdGenerator ids;
  private final String issuer;
  private final SecretKey signingKey;
  private final TotpSupport totp;
  private final JwtEncoder encoder;
  private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(10);
  private final String dummyHash;

  public LocalExternalIdentityProvider(
      JdbcClient jdbc, Clock clock, IdGenerator ids, String issuer, String secret) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.issuer = Objects.requireNonNull(issuer, "issuer");
    Objects.requireNonNull(secret, "secret");
    this.signingKey = new SecretKeySpec(TotpSupport.derive(secret, "jwt-hs256"), "HmacSHA256");
    this.totp = new TotpSupport(clock, secret);
    this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(signingKey));
    this.dummyHash = passwords.encode("not-a-password");
  }

  /** The decoder for the tokens this adapter issues (kernel resource server, OIDC mode). */
  public JwtDecoder jwtDecoder() {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(signingKey).macAlgorithm(MacAlgorithm.HS256).build();
    JwtTimestampValidator timestamps = new JwtTimestampValidator();
    timestamps.setClock(clock);
    // N5: only access tokens of this audience; an ID token is not a bearer token
    JwtClaimValidator<List<String>> audience =
        new JwtClaimValidator<>("aud", aud -> aud != null && aud.contains(AUDIENCE));
    JwtClaimValidator<String> bearer = new JwtClaimValidator<>("typ", "Bearer"::equals);
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            timestamps, new JwtIssuerValidator(issuer), audience, bearer));
    return decoder;
  }

  // ---------------------------------------------------------------- passwords

  @Override
  public Result<Void> createUser(UserAccountId id, LoginIdentity identity, RawPassword password) {
    upsertPassword(id, password == null ? null : passwords.encode(new String(password.value())));
    return Result.success();
  }

  @Override
  public Result<Void> setPassword(UserAccountId id, RawPassword password) {
    upsertPassword(id, passwords.encode(new String(password.value())));
    return Result.success();
  }

  private void upsertPassword(UserAccountId id, String hash) {
    jdbc.sql(
            "INSERT INTO identity_access.local_credential (user_account_id, password_hash,"
                + " updated_at) VALUES (:id, :hash, :at) ON CONFLICT (user_account_id)"
                + " DO UPDATE SET password_hash = EXCLUDED.password_hash,"
                + " updated_at = EXCLUDED.updated_at")
        .param("id", id.value())
        .param("hash", hash, java.sql.Types.VARCHAR)
        .param("at", Timestamp.from(clock.instant()))
        .update();
  }

  @Override
  public Result<Void> verifyPassword(UserAccountId id, RawPassword password) {
    Optional<String> hash =
        jdbc.sql(
                "SELECT password_hash FROM identity_access.local_credential"
                    + " WHERE user_account_id = :id")
            .param("id", id.value())
            .query((rs, n) -> Optional.ofNullable(rs.getString(1)))
            .optional()
            .flatMap(h -> h);
    String raw = password == null ? "" : new String(password.value());
    boolean ok = passwords.matches(raw, hash.orElse(dummyHash)) && hash.isPresent();
    return ok ? Result.success() : Result.failure(IdentityAccessErrors.invalidCredentials());
  }

  // ---------------------------------------------------------------- tokens

  @Override
  public Result<IssuedTokens> issueTokens(
      UserAccountId id, SessionId sessionId, Set<Role> roles, boolean mfaVerified) {
    Instant now = clock.instant();
    Instant expiresAt = now.plus(TOKEN_TTL);
    List<String> roleNames = roles.stream().map(Role::name).sorted().toList();
    List<String> amr = mfaVerified ? List.of("pwd", "mfa") : List.of("pwd");
    JwtClaimsSet access =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .subject(id.value().toString())
            .audience(List.of(AUDIENCE))
            .issuedAt(now)
            .expiresAt(expiresAt)
            .id(ids.newUuid().toString())
            .claim("sid", sessionId.value().toString())
            .claim("realm_access", Map.of("roles", roleNames))
            .claim("amr", amr)
            .claim("typ", "Bearer")
            .build();
    JwtClaimsSet idToken =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .subject(id.value().toString())
            .audience(List.of(AUDIENCE))
            .issuedAt(now)
            .expiresAt(expiresAt)
            .id(ids.newUuid().toString())
            .claim("sid", sessionId.value().toString())
            .claim("amr", amr)
            .claim("typ", "ID")
            .build();
    return Result.success(new IssuedTokens(encode(access), encode(idToken), expiresAt));
  }

  private String encode(JwtClaimsSet claims) {
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
  }

  // ---------------------------------------------------------------- TOTP

  /**
   * Stores a new secret as pending; a confirmed secret stays active until the new one is confirmed
   * (S5).
   */
  @Override
  public Result<MfaEnrollment> beginTotpEnrollment(UserAccountId id) {
    String secret = totp.newSecret();
    jdbc.sql(
            "INSERT INTO identity_access.local_credential (user_account_id, totp_pending_enc,"
                + " totp_confirmed, updated_at) VALUES (:id, :enc, false, :at)"
                + " ON CONFLICT (user_account_id) DO UPDATE SET"
                + " totp_pending_enc = EXCLUDED.totp_pending_enc,"
                + " updated_at = EXCLUDED.updated_at")
        .param("id", id.value())
        .param("enc", totp.encrypt(secret))
        .param("at", Timestamp.from(clock.instant()))
        .update();
    return Result.success(new MfaEnrollment(TotpSupport.uri(id, secret), secret));
  }

  /** Confirms the pending secret with its first code; it then replaces the active one. */
  @Override
  public Result<Void> confirmTotpEnrollment(UserAccountId id, String code) {
    Optional<String> pending =
        jdbc.sql(
                "SELECT totp_pending_enc FROM identity_access.local_credential"
                    + " WHERE user_account_id = :id AND totp_pending_enc IS NOT NULL")
            .param("id", id.value())
            .query(String.class)
            .optional();
    long step = pending.map(enc -> totp.matchingStep(totp.decrypt(enc), code)).orElse(-1L);
    if (step < 0) {
      return Result.failure(IdentityAccessErrors.mfaCodeInvalid());
    }
    int switched =
        jdbc.sql(
                "UPDATE identity_access.local_credential SET totp_secret_enc = totp_pending_enc,"
                    + " totp_pending_enc = NULL, totp_confirmed = true, totp_last_step = :step,"
                    + " updated_at = :at WHERE user_account_id = :id"
                    + " AND totp_pending_enc = :checked") // R3: only the secret checked
            .param("id", id.value())
            .param("checked", pending.get())
            .param("step", step)
            .param("at", Timestamp.from(clock.instant()))
            .update();
    return switched == 1 ? Result.success() : Result.failure(IdentityAccessErrors.mfaCodeInvalid());
  }

  /** The active, confirmed secret; a time step already accepted is refused (replay, S5). */
  @Override
  public Result<Void> verifyTotp(UserAccountId id, String code) {
    Optional<String> active =
        jdbc.sql(
                "SELECT totp_secret_enc FROM identity_access.local_credential"
                    + " WHERE user_account_id = :id AND totp_secret_enc IS NOT NULL"
                    + " AND totp_confirmed")
            .param("id", id.value())
            .query((rs, n) -> totp.decrypt(rs.getString(1)))
            .optional();
    long step = active.map(secret -> totp.matchingStep(secret, code)).orElse(-1L);
    if (step < 0) {
      return Result.failure(IdentityAccessErrors.mfaCodeInvalid());
    }
    int accepted =
        jdbc.sql(
                "UPDATE identity_access.local_credential SET totp_last_step = :step"
                    + " WHERE user_account_id = :id"
                    + " AND (totp_last_step IS NULL OR totp_last_step < :step)")
            .param("id", id.value())
            .param("step", step)
            .update();
    return accepted == 1 ? Result.success() : Result.failure(IdentityAccessErrors.mfaCodeInvalid());
  }

  // ---------------------------------------------------------------- lifecycle

  /** Account state is enforced by {@code UserAccount}; nothing to do locally. */
  @Override
  public Result<Void> enableUser(UserAccountId id) {
    return Result.success();
  }

  /** Account state is enforced by {@code UserAccount}; nothing to do locally. */
  @Override
  public Result<Void> disableUser(UserAccountId id) {
    return Result.success();
  }

  @Override
  public Result<Void> deleteUser(UserAccountId id) {
    jdbc.sql("DELETE FROM identity_access.local_credential WHERE user_account_id = :id")
        .param("id", id.value())
        .update();
    return Result.success();
  }

  /** Sessions live in {@code user_session}; the per-request check refuses ended ones. */
  @Override
  public Result<Void> revokeSessions(UserAccountId id) {
    return Result.success();
  }
}
