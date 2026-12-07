package org.jobsite.identityaccess.application.command.support;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Opaque single-use tokens {@code "<id>.<secret>"} for MFA challenges, first-login enrollment and
 * email verification links. Only a hash of the secret is stored; the id finds the row.
 */
public final class SecretTokens {

  /** A parsed token. */
  public record Token(UUID id, String secret) {

    @Override
    public String toString() {
      return "Token[" + id + ", ***]";
    }
  }

  /** A freshly issued token and its parts. */
  public record Issued(UUID id, String secret, String token) {

    @Override
    public String toString() {
      return "Issued[" + id + ", ***]";
    }
  }

  private static final int SECRET_BYTES = 32;

  private final SecureRandom random;

  public SecretTokens() {
    this(new SecureRandom());
  }

  public SecretTokens(SecureRandom random) {
    this.random = Objects.requireNonNull(random, "random");
  }

  /** A new token for the row {@code id}. */
  public Issued issue(UUID id) {
    byte[] bytes = new byte[SECRET_BYTES];
    random.nextBytes(bytes);
    String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    return new Issued(id, secret, id + "." + secret);
  }

  /** The parts of {@code token}, or empty if it is malformed. */
  public static Optional<Token> parse(String token) {
    if (token == null) {
      return Optional.empty();
    }
    int dot = token.indexOf('.');
    if (dot <= 0 || dot == token.length() - 1) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          new Token(UUID.fromString(token.substring(0, dot)), token.substring(dot + 1)));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
