package org.jobsite.jobdiscovery.domain.service;

import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.jobdiscovery.domain.model.GuestViewer;
import org.jobsite.jobdiscovery.domain.model.OtherUserViewer;
import org.jobsite.jobdiscovery.domain.model.SeekerViewer;
import org.jobsite.jobdiscovery.domain.model.Viewer;

/** Derives the viewer from the kernel actor and the guest header (package 7). */
public final class ViewerResolver {

  /** A guest (header parsed, malformed or missing = null), a seeker, or another user. */
  public Viewer resolve(Actor actor, String guestSessionHeader) {
    if (actor.type() == ActorType.USER) {
      if (actor.hasRole(Role.JOB_SEEKER)) {
        return new SeekerViewer(JobSeekerId.forUserAccount(actor.userAccountId()));
      }
      return new OtherUserViewer(actor.userAccountId());
    }
    return new GuestViewer(parse(guestSessionHeader));
  }

  /** The guest session id of the header, or null when missing or malformed. */
  public UUID parse(String header) {
    if (header == null || header.isBlank()) {
      return null;
    }
    try {
      return UUID.fromString(header.strip());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
