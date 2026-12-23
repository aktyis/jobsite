package org.jobsite.identityaccess.acceptance.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.jobsite.identityaccess.domain.port.SecretHasher;

/**
 * Fast deterministic {@link SecretHasher} for acceptance tests (production: bcrypt). The hash never
 * contains the plain secret, so a leak of a stored hash is not mistaken for a leak of the code.
 */
public final class Sha256SecretHasher implements SecretHasher {

  @Override
  public String hash(String secret) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
      return "sha256:" + HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  @Override
  public boolean matches(String secret, String hash) {
    return secret != null && hash != null && hash(secret).equals(hash);
  }
}
