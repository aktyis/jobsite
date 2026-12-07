package org.jobsite.identityaccess.domain.port;

import org.jobsite.identityaccess.domain.model.OtpCode;

/** Generates the 6-digit one-time codes (package §5.1). */
@FunctionalInterface
public interface OtpCodeGenerator {

  OtpCode generate();
}
