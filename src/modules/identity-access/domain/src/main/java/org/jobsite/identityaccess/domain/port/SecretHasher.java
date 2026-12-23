package org.jobsite.identityaccess.domain.port;

/** One-way hash of codes and tokens; the plain value is never stored (package §5.2). */
public interface SecretHasher {

  String hash(String secret);

  boolean matches(String secret, String hash);
}
