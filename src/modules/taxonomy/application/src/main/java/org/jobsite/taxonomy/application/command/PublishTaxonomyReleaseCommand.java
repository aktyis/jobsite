package org.jobsite.taxonomy.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** Publish the open change set as the next release, emitting #36 (BC-02 §10, §14.1). */
public record PublishTaxonomyReleaseCommand(Actor actor) implements Command<TaxonomyVersion> {}
