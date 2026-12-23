package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jobsite.backoffice.domain.event.SystemSettingChangedDomain;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;

/** A system setting (package 5.2): a typed value that always satisfies its constraints. */
public final class SystemSetting extends AggregateRoot<SettingKey> {

  private final SettingValueType valueType;
  private final SettingConstraints constraints;
  private final LocalizedText description;
  private final List<SettingChange> history;
  private final List<SettingChange> pending = new ArrayList<>();
  private String value;
  private Instant updatedAt;
  private AdminId updatedBy;

  private SystemSetting(
      SettingKey key,
      SettingValueType valueType,
      String value,
      SettingConstraints constraints,
      LocalizedText description,
      Instant updatedAt,
      AdminId updatedBy,
      List<SettingChange> history,
      long version) {
    super(key, version);
    this.valueType = Objects.requireNonNull(valueType, "valueType");
    this.value = Objects.requireNonNull(value, "value");
    this.constraints = constraints == null ? SettingConstraints.none() : constraints;
    this.description = Objects.requireNonNull(description, "description");
    this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    this.updatedBy = updatedBy;
    this.history = new ArrayList<>(history);
  }

  /** A new setting (seeding and tests); the value is taken as canonical. */
  public static SystemSetting define(
      SettingKey key,
      SettingValueType type,
      String value,
      SettingConstraints constraints,
      LocalizedText description,
      Instant now) {
    return new SystemSetting(key, type, value, constraints, description, now, null, List.of(), 0L);
  }

  /** Rebuilds a stored setting (repositories only); no event, no pending change. */
  public static SystemSetting rehydrate(
      SettingKey key,
      SettingValueType type,
      String value,
      SettingConstraints constraints,
      LocalizedText description,
      Instant updatedAt,
      AdminId updatedBy,
      List<SettingChange> history,
      long version) {
    return new SystemSetting(
        key, type, value, constraints, description, updatedAt, updatedBy, history, version);
  }

  /**
   * Changes the value: parse per type, check the constraints; the same value is a success that
   * changes nothing. Returns whether the value changed.
   */
  public Result<Boolean> change(String newValue, AdminId by, String reason, Instant now) {
    Result<String> canonical = SettingValueParser.canonicalize(valueType, newValue);
    if (canonical.isFailure()) {
      return Result.failure(canonical.error());
    }
    Result<Void> allowed = constraints.check(valueType, canonical.value());
    if (allowed.isFailure()) {
      return Result.failure(allowed.error());
    }
    if (canonical.value().equals(value)) {
      return Result.success(false);
    }
    SettingChange change = new SettingChange(value, canonical.value(), by, reason, now);
    history.add(change);
    pending.add(change);
    value = canonical.value();
    updatedAt = now;
    updatedBy = by;
    raise(new SystemSettingChangedDomain(id().value(), change.oldValue(), value, by, now));
    return Result.success(true);
  }

  public SettingValueType valueType() {
    return valueType;
  }

  public SettingConstraints constraints() {
    return constraints;
  }

  public LocalizedText description() {
    return description;
  }

  public String value() {
    return value;
  }

  public Instant updatedAt() {
    return updatedAt;
  }

  public AdminId updatedBy() {
    return updatedBy;
  }

  /** The full history, oldest first. */
  public List<SettingChange> history() {
    return Collections.unmodifiableList(history);
  }

  /** The changes made since the setting was loaded (to be stored by the repository). */
  public List<SettingChange> pendingChanges() {
    return Collections.unmodifiableList(pending);
  }

  public SettingKey key() {
    return id();
  }
}
