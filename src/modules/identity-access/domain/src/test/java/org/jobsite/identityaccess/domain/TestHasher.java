package org.jobsite.identityaccess.domain;

import org.jobsite.identityaccess.domain.port.SecretHasher;

/** Reversible-free toy hasher for unit tests. */
public final class TestHasher implements SecretHasher {

  @Override
  public String hash(String secret) {
    return "h:" + new StringBuilder(secret).reverse();
  }

  @Override
  public boolean matches(String secret, String hash) {
    return hash(secret).equals(hash);
  }
}
