package org.jobsite.backoffice.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.backoffice.application.query.FindSettingsByPrefix;
import org.jobsite.backoffice.application.query.FindSystemSetting;
import org.jobsite.backoffice.contracts.api.SystemSettingReader;
import org.jobsite.backoffice.contracts.api.SystemSettingView;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;

/**
 * {@link SystemSettingReader} over the query bus (K-47 provider, G-XQ-15). A failed query is an
 * unchecked {@link IllegalStateException}. The bus is used at call time only.
 */
public final class SystemSettingReaderFacade implements SystemSettingReader {

  private final QueryBus queries;

  public SystemSettingReaderFacade(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public Optional<SystemSettingView> find(String settingKey) {
    Objects.requireNonNull(settingKey, "settingKey");
    return value(queries.ask(new FindSystemSetting(settingKey)));
  }

  @Override
  public List<SystemSettingView> findByPrefix(String keyPrefix) {
    Objects.requireNonNull(keyPrefix, "keyPrefix");
    return value(queries.ask(new FindSettingsByPrefix(keyPrefix)));
  }

  private static <T> T value(Result<T> result) {
    if (result.isFailure()) {
      throw new IllegalStateException("system setting query failed: " + result.error().code());
    }
    return result.value();
  }
}
