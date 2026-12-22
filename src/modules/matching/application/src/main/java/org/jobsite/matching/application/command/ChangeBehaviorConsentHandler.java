package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.SeekerMatchingView;

/** #47: last writer wins; withdrawing the consent deletes the behavior profile (INV-BC11-27). */
public final class ChangeBehaviorConsentHandler
    implements CommandHandler<ChangeBehaviorConsent, Void> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public ChangeBehaviorConsentHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<ChangeBehaviorConsent> commandType() {
    return ChangeBehaviorConsent.class;
  }

  @Override
  public Result<Void> handle(ChangeBehaviorConsent c) {
    if (guard.blocks(c.id(), "ChangeBehaviorConsent")) {
      return Result.success();
    }
    Instant now = d.clock().instant();
    SeekerMatchingView view =
        d.seekerViews()
            .findById(c.id())
            .orElseGet(() -> SeekerMatchingView.initial(c.id(), d.defaultVisible(), now));
    if (!view.acceptsConsentAt(c.changedAt())) {
      return Result.success();
    }
    d.seekerViews().save(view.withBehaviorConsent(c.consentGiven(), c.changedAt(), now));
    if (!c.consentGiven()) {
      d.behavior().deleteBySeeker(c.id());
    }
    return Result.success();
  }
}
