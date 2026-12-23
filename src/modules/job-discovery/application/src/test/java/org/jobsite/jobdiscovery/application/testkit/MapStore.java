package org.jobsite.jobdiscovery.application.testkit;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Base of the in-memory repositories: a map that {@link JobDiscoveryHarness} snapshots and
 * restores.
 */
abstract class MapStore<K, V> implements Snapshottable {

  protected Map<K, V> rows = new LinkedHashMap<>();
  private int saves;

  /** Calls that persisted an aggregate (the A45 "one save per transaction" spy). */
  public int saveCount() {
    return saves;
  }

  protected void countSave() {
    saves++;
  }

  @Override
  public Object snapshot() {
    return new LinkedHashMap<>(rows);
  }

  @Override
  @SuppressWarnings("unchecked") // the snapshot is the map made by snapshot()
  public void restore(Object snapshot) {
    rows = new LinkedHashMap<>((Map<K, V>) snapshot);
  }
}
