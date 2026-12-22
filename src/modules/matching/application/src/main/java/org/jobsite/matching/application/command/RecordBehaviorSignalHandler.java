package org.jobsite.matching.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.BehaviorProfile;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.policy.BehaviorConsentPolicy;

/** #37: stored only while the seeker's consent is given (INV-BC11-27). */
public final class RecordBehaviorSignalHandler
    implements CommandHandler<RecordBehaviorSignal, Boolean> {

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public RecordBehaviorSignalHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<RecordBehaviorSignal> commandType() {
    return RecordBehaviorSignal.class;
  }

  @Override
  public Result<Boolean> handle(RecordBehaviorSignal c) {
    if (guard.blocks(c.seeker(), "RecordBehaviorSignal")) {
      return Result.success(false);
    }
    if (Double.isNaN(c.weight()) || Double.isInfinite(c.weight()) || c.weight() < 0) {
      return Result.failure(MatchingErrors.invalidSignal());
    }
    if (c.job() == null) {
      return Result.success(false);
    }
    Optional<SeekerMatchingView> view = d.seekerViews().findById(c.seeker());
    if (view.isEmpty() || !BehaviorConsentPolicy.mayUseBehavior(view.get())) {
      return Result.success(false);
    }
    BehaviorProfile profile =
        d.behavior().findBySeeker(c.seeker()).orElseGet(() -> BehaviorProfile.empty(c.seeker()));
    d.behavior()
        .save(profile.withSignal(c.job(), BehaviorProfile.toStoredWeight(c.weight()), c.at()));
    return Result.success(true);
  }
}
