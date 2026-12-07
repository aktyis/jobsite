package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.taxonomy.application.query.GetCurrentChangeSet;
import org.jobsite.taxonomy.contracts.api.ChangeSetView;
import org.jobsite.taxonomy.contracts.api.TaxonomyAdministration;

/**
 * BC-14 entry (BC-02 §9.3): the calling back-office admin publishes as itself ({@code publishedBy =
 * UserAccountId(adminId.value)}, G-XQ-12) through the same handler as the REST endpoint.
 */
public final class TaxonomyAdministrationService implements TaxonomyAdministration {

  private final CommandBus commands;
  private final QueryBus queries;

  public TaxonomyAdministrationService(CommandBus commands, QueryBus queries) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public Result<TaxonomyVersion> publishRelease(AdminId actingAdmin) {
    Objects.requireNonNull(actingAdmin, "actingAdmin");
    Actor admin = Actor.user(new UserAccountId(actingAdmin.value()), Set.of(Role.ADMIN), true);
    return commands.send(new PublishTaxonomyReleaseCommand(admin));
  }

  @Override
  public Result<ChangeSetView> currentChangeSet() {
    return queries.ask(new GetCurrentChangeSet());
  }
}
