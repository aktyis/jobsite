package org.jobsite.identityaccess.infrastructure.adapter;

import org.jobsite.identityaccess.domain.port.SecretHasher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** {@link SecretHasher} for OTP codes and token secrets: bcrypt (fits {@code varchar(100)}). */
public class BCryptSecretHasher implements SecretHasher {

  private final BCryptPasswordEncoder encoder;

  public BCryptSecretHasher() {
    this(10);
  }

  public BCryptSecretHasher(int strength) {
    this.encoder = new BCryptPasswordEncoder(strength);
  }

  @Override
  public String hash(String secret) {
    return encoder.encode(secret);
  }

  @Override
  public boolean matches(String secret, String hash) {
    if (secret == null || hash == null) {
      return false;
    }
    try {
      return encoder.matches(secret, hash);
    } catch (IllegalArgumentException e) {
      return false;
    }
  }
}
