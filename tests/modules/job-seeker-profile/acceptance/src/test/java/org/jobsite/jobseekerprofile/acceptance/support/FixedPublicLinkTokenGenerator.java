package org.jobsite.jobseekerprofile.acceptance.support;

import org.jobsite.jobseekerprofile.domain.port.PublicLinkTokenGenerator;

/** Deterministic tokens {@code token-1}, {@code token-2}, … (plan S3 "fixed generator"). */
public final class FixedPublicLinkTokenGenerator implements PublicLinkTokenGenerator {

  private int next = 1;

  @Override
  public synchronized String newToken() {
    return "token-" + next++;
  }
}
