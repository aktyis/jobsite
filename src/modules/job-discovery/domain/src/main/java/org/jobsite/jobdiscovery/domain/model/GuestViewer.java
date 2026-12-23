package org.jobsite.jobdiscovery.domain.model;

import java.util.UUID;

/** A visitor who is not logged in; the guest session id may be {@code null}. */
public record GuestViewer(UUID guestSessionId) implements Viewer {}
