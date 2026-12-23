package org.jobsite.jobseekerprofile.infrastructure.adapter;

import java.security.SecureRandom;
import java.util.Base64;
import org.jobsite.jobseekerprofile.domain.port.PublicLinkTokenGenerator;

/** 256-bit URL-safe random tokens (INV-BC04-05). */
public final class SecureRandomTokenGenerator implements PublicLinkTokenGenerator {

  private final SecureRandom random = new SecureRandom();

  @Override
  public String newToken() {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
