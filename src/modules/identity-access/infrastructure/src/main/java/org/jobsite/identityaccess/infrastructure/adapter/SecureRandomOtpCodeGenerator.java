package org.jobsite.identityaccess.infrastructure.adapter;

import java.security.SecureRandom;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.port.OtpCodeGenerator;

/** Six random digits from a {@link SecureRandom}. */
public class SecureRandomOtpCodeGenerator implements OtpCodeGenerator {

  private final SecureRandom random = new SecureRandom();

  @Override
  public OtpCode generate() {
    return new OtpCode(String.format("%06d", random.nextInt(1_000_000)));
  }
}
