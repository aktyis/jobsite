package org.jobsite.system.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jobsite.applicationtracking.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;

/**
 * Test-only fault injection around the REAL BC-13 handler of #8 (P14, wave 6). The real handler
 * never returns a business Failure and never throws, but the AccountDeletion compensation tests
 * (T-SYS-12/13) need APP to reject or fail on demand. This post-processor replaces the {@link
 * HandlerSet} bean of the {@code application-tracking} module by one whose {@code
 * application-tracking.OnAccountDeletionRequested} handler is wrapped: same event type, same inbox
 * handler name, and, unless {@link PurgeFaults} armed a fault for the seeker, the real handler runs
 * (the real purge and the real #46(APP) ack). It wraps, never duplicates: the registry rejects two
 * handlers of one name. No production code changes.
 */
public final class PurgeFaultInjector implements BeanPostProcessor {

  private final ObjectProvider<PurgeFaults> faults;

  public PurgeFaultInjector(ObjectProvider<PurgeFaults> faults) {
    this.faults = Objects.requireNonNull(faults);
  }

  @Override
  public Object postProcessAfterInitialization(Object bean, String beanName) {
    if (!(bean instanceof HandlerSet set)
        || !UpstreamStandIns.APPLICATION_TRACKING.equals(set.module())
        || set.eventHandlers().stream()
            .noneMatch(h -> OnAccountDeletionRequested.NAME.equals(h.name()))) {
      return bean;
    }
    List<IntegrationEventHandler<?>> wrapped = new ArrayList<>();
    for (IntegrationEventHandler<?> h : set.eventHandlers()) {
      wrapped.add(OnAccountDeletionRequested.NAME.equals(h.name()) ? faulty(h) : h);
    }
    return new HandlerSet(set.module(), set.commandHandlers(), set.queryHandlers(), wrapped);
  }

  @SuppressWarnings("unchecked")
  private IntegrationEventHandler<?> faulty(IntegrationEventHandler<?> real) {
    return new Faulty((IntegrationEventHandler<AccountDeletionRequested>) real, faults);
  }

  /** The real handler behind a per-seeker fault switch. */
  private static final class Faulty implements IntegrationEventHandler<AccountDeletionRequested> {

    private final IntegrationEventHandler<AccountDeletionRequested> real;
    private final ObjectProvider<PurgeFaults> faults;

    Faulty(
        IntegrationEventHandler<AccountDeletionRequested> real,
        ObjectProvider<PurgeFaults> faults) {
      this.real = real;
      this.faults = faults;
    }

    @Override
    public Class<AccountDeletionRequested> eventType() {
      return real.eventType();
    }

    @Override
    public String name() {
      return real.name();
    }

    @Override
    public Result<Void> handle(EventEnvelope<AccountDeletionRequested> envelope) {
      switch (faults.getObject().next(PurgeContext.APP, envelope.payload().jobSeekerId().value())) {
        case REJECT -> {
          return Result.failure(
              Error.validation(
                  "SYSTEM_TEST_PURGE_REJECTED", "injected business failure of the stand-in"));
        }
        case THROW -> throw new IllegalStateException("injected purge failure of the stand-in");
        case ACK -> {
          return real.handle(envelope);
        }
        default -> throw new IllegalStateException("unknown fault");
      }
    }
  }
}
