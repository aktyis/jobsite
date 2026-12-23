package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Publishes a taxonomy release. */
public record PublishTaxonomyRelease(Actor actor) implements Command<CompositeAdminActionResult> {}
