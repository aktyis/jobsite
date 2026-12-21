package org.jobsite.jobseekerprofile.domain.port;

/** Unguessable tokens for public profile links (INV-05). */
public interface PublicLinkTokenGenerator {

  String newToken();
}
