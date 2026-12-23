package org.jobsite.partnerintegration.application.command;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/**
 * One back-office action on a partner (package §10; BC-14 checks the role, Q-BC08-P21): load, apply
 * the aggregate method, save, publish the events the method raised in the same transaction.
 */
public final class PartnerAdminHandler<C extends Command<Void>> implements CommandHandler<C, Void> {

  /** The aggregate method of one action. */
  @FunctionalInterface
  public interface Action<C> {
    Result<Void> apply(PartnerJobSite partner, C command, Instant now);
  }

  private final Class<C> type;
  private final Function<C, PartnerId> partnerOf;
  private final Action<C> action;
  private final PartnerJobSiteRepository partners;
  private final EventPublisher events;
  private final Clock clock;

  public PartnerAdminHandler(
      Class<C> type,
      Function<C, PartnerId> partnerOf,
      Action<C> action,
      PartnerJobSiteRepository partners,
      EventPublisher events,
      Clock clock) {
    this.type = Objects.requireNonNull(type, "type");
    this.partnerOf = Objects.requireNonNull(partnerOf, "partnerOf");
    this.action = Objects.requireNonNull(action, "action");
    this.partners = Objects.requireNonNull(partners, "partners");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<C> commandType() {
    return type;
  }

  @Override
  public Result<Void> handle(C c) {
    Result<PartnerJobSite> loaded = PartnerAccess.load(partners, partnerOf.apply(c));
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    PartnerJobSite partner = loaded.value();
    Result<Void> applied = action.apply(partner, c, clock.instant());
    if (applied.isFailure()) {
      return applied;
    }
    Result<Void> saved = partners.save(partner);
    if (saved.isFailure()) {
      return saved;
    }
    for (DomainEvent e : partner.pullEvents()) {
      DomainEvents.map(e).ifPresent(events::publish);
    }
    return Result.success();
  }
}
