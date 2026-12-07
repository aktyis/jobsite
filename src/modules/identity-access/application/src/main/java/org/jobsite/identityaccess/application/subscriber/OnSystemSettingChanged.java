package org.jobsite.identityaccess.application.subscriber;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.backoffice.contracts.events.SystemSettingChanged;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.SecuritySettingKey;
import org.jobsite.identityaccess.domain.repository.SecuritySettingRepository;

/**
 * #39 SystemSettingChanged → {@code security_setting} (package §8.2, AC-BC01-40): keys of other
 * modules are ignored; an unknown {@code identity-access.*} key is logged and ignored; an invalid
 * value logs {@code IDENTITY_ACCESS_SETTING_INVALID} and keeps the old value. Always Success.
 */
public final class OnSystemSettingChanged implements IntegrationEventHandler<SystemSettingChanged> {

  public static final String NAME = "identity-access.SystemSettingChangedSubscriber";

  private static final System.Logger LOG = System.getLogger(OnSystemSettingChanged.class.getName());

  private final SecuritySettingRepository settings;
  private final Clock clock;

  public OnSystemSettingChanged(SecuritySettingRepository settings, Clock clock) {
    this.settings = Objects.requireNonNull(settings, "settings");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<SystemSettingChanged> eventType() {
    return SystemSettingChanged.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<SystemSettingChanged> envelope) {
    String key = envelope.payload().settingKey();
    if (key == null || !key.startsWith(SecuritySettingKey.PREFIX)) {
      return Result.success();
    }
    Optional<SecuritySettingKey> known = SecuritySettingKey.byKey(key);
    if (known.isEmpty()) {
      LOG.log(System.Logger.Level.INFO, "ignored unknown security setting {0}", key);
      return Result.success();
    }
    Result<String> valid = known.get().validate(envelope.payload().newValue());
    if (valid.isFailure()) {
      LOG.log(
          System.Logger.Level.WARNING,
          "{0}: rejected value for {1}, previous value kept",
          IdentityAccessErrors.SETTING_INVALID,
          key);
      return Result.success();
    }
    settings.upsert(key, valid.value(), clock.instant(), envelope.eventId());
    return Result.success();
  }
}
