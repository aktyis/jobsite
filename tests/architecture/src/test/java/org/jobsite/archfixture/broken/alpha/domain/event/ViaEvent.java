package org.jobsite.archfixture.broken.alpha.domain.event;

import org.jobsite.archfixture.broken.alpha.domain.repository.ViaRepository;

/** R13: event -> repository -> model -> event is a cycle beyond model <-> event (still banned). */
public final class ViaEvent {
  ViaRepository repository;
}
