package org.jobsite.backoffice.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Base of the ten port fakes (package section 13.2: "configurable to return success or a given
 * owner Error, recording call order"). A failure is scripted per method and key (the primary
 * subject of the call, compared by its string form) or for every key of a method.
 */
abstract class FakePort {

  private static final String ANY = "*";

  private final String name;
  protected final CallLog log;
  private final Map<String, Error> failures = new HashMap<>();

  FakePort(String name, CallLog log) {
    this.name = name;
    this.log = log;
  }

  /** Every call of {@code method} on {@code key} returns {@code error} until healed. */
  public void failing(String method, Object key, Error error) {
    failures.put(method + "|" + key, error);
  }

  /** Every call of {@code method} returns {@code error} until healed. */
  public void failing(String method, Error error) {
    failures.put(method + "|" + ANY, error);
  }

  /** Removes every scripted failure. */
  public void heal() {
    failures.clear();
  }

  public void heal(String method, Object key) {
    failures.remove(method + "|" + key);
  }

  public void heal(String method) {
    failures.remove(method + "|" + ANY);
  }

  protected Optional<Error> scriptedFailure(String method, Object key) {
    Error byKey = failures.get(method + "|" + key);
    return Optional.ofNullable(byKey != null ? byKey : failures.get(method + "|" + ANY));
  }

  /** Records the call; returns the scripted failure or {@code ok}. */
  protected <T> Result<T> call(String method, Object key, Supplier<T> ok, Object... args) {
    log.record(name, method, args);
    return scriptedFailure(method, key)
        .<Result<T>>map(Result::failure)
        .orElseGet(() -> Result.success(ok.get()));
  }

  protected Result<Void> call(String method, Object key, Object... args) {
    return call(method, key, () -> null, args);
  }
}
