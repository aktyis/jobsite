package org.jobsite.system.support;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.EventPublisherFactory;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Stand-ins for the wave-1 upstream publishers that are not built yet: BC-04 job-seeker-profile
 * (publishes #8 {@code AccountDeletionRequested}, consumes #46 {@code SeekerDataPurged}) and BC-14
 * back-office (publishes #39 {@code SystemSettingChanged}). Each is wired exactly like a real
 * module (Foundations §5.6, §5.8): its own {@link ModuleDescriptor} (schema with the kernel
 * outbox/inbox), a command handler that publishes the frozen {@code contracts.events} record
 * through the module's real outbox {@link EventPublisher} inside the {@code
 * TransactionalCommandBus} transaction, so the events travel through the REAL {@code OutboxRelay},
 * {@code InProcessMessageTransport} and the subscribers' {@code InboxProcessor}.
 *
 * <p>These are not module stubs: they hold no business logic. When BC-04 / BC-14 join the host
 * (later waves), the duplicate {@code ModuleDescriptor} fails startup on purpose; replace the
 * stand-in by the real module's commands then.
 */
@Configuration(proxyBeanMethods = false)
public class UpstreamStandIns {

  public static final ModuleId JOB_SEEKER_PROFILE = new ModuleId("job-seeker-profile");
  public static final ModuleId BACK_OFFICE = new ModuleId("back-office");
  public static final String ACK_RECORDER = "job-seeker-profile.SystemTestPurgeAckRecorder";

  /** Publishes {@code event} from the BC-04 outbox (as {@code RequestAccountDeletion} would). */
  public record PublishAsJobSeekerProfile(IntegrationEvent event) implements Command<Void> {}

  /** Publishes {@code event} from the BC-14 outbox (as {@code UpdateSystemSetting} would). */
  public record PublishAsBackOffice(IntegrationEvent event) implements Command<Void> {}

  @Bean
  ModuleDescriptor jobSeekerProfileStandInModule() {
    return ModuleDescriptor.of(JOB_SEEKER_PROFILE);
  }

  @Bean
  ModuleDescriptor backOfficeStandInModule() {
    return ModuleDescriptor.of(BACK_OFFICE);
  }

  @Bean
  HandlerSet jobSeekerProfileStandInHandlers(EventPublisherFactory publishers, JdbcClient jdbc) {
    EventPublisher outbox = publishers.forModule(JOB_SEEKER_PROFILE);
    return new HandlerSet(
        JOB_SEEKER_PROFILE,
        List.of(
            new Publish<>(
                PublishAsJobSeekerProfile.class, outbox, PublishAsJobSeekerProfile::event)),
        List.of(),
        List.of(new PurgeAckRecorder(jdbc)));
  }

  @Bean
  HandlerSet backOfficeStandInHandlers(EventPublisherFactory publishers) {
    EventPublisher outbox = publishers.forModule(BACK_OFFICE);
    return new HandlerSet(
        BACK_OFFICE,
        List.of(new Publish<>(PublishAsBackOffice.class, outbox, PublishAsBackOffice::event)),
        List.of(),
        List.of());
  }

  /** Appends the command's event to the stand-in module's outbox in the command transaction. */
  static final class Publish<C extends Command<Void>> implements CommandHandler<C, Void> {

    private final Class<C> type;
    private final EventPublisher outbox;
    private final java.util.function.Function<C, IntegrationEvent> event;

    Publish(
        Class<C> type,
        EventPublisher outbox,
        java.util.function.Function<C, IntegrationEvent> event) {
      this.type = Objects.requireNonNull(type);
      this.outbox = Objects.requireNonNull(outbox);
      this.event = Objects.requireNonNull(event);
    }

    @Override
    public Class<C> commandType() {
      return type;
    }

    @Override
    public Result<Void> handle(C command) {
      outbox.publish(event.apply(command));
      return Result.success();
    }
  }

  /**
   * BC-04's side of step 4 (Saga_Catalog AccountDeletion): records every #46 that reaches the BC-04
   * inbox, so the tests see the acks arrive end to end. Idempotent by event id.
   */
  static final class PurgeAckRecorder implements IntegrationEventHandler<SeekerDataPurged> {

    private final JdbcClient jdbc;

    PurgeAckRecorder(JdbcClient jdbc) {
      this.jdbc = jdbc;
    }

    @Override
    public Class<SeekerDataPurged> eventType() {
      return SeekerDataPurged.class;
    }

    @Override
    public String name() {
      return ACK_RECORDER;
    }

    @Override
    public Result<Void> handle(EventEnvelope<SeekerDataPurged> envelope) {
      jdbc.sql(
              "INSERT INTO job_seeker_profile.purge_ack"
                  + " (event_id, job_seeker_id, purge_context, correlation_id, causation_id)"
                  + " VALUES (:e, :s, :c, :corr, :cause) ON CONFLICT (event_id) DO NOTHING")
          .param("e", envelope.eventId())
          .param("s", envelope.payload().jobSeekerId().value())
          .param("c", envelope.payload().context().name())
          .param("corr", envelope.correlationId())
          .param("cause", envelope.causationId())
          .update();
      return Result.success();
    }
  }
}
