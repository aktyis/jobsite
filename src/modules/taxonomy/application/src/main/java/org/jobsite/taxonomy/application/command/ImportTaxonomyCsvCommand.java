package org.jobsite.taxonomy.application.command;

import java.io.InputStream;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;

/** Import a CSV into the draft change set, all-or-nothing (BC-02 §10 ImportTaxonomyCsv). */
public record ImportTaxonomyCsvCommand(
    TaxonomyItemType type, ReferenceListKey key, InputStream csv, Actor actor)
    implements Command<ImportReport> {}
