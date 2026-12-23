package org.jobsite.applicationtracking.acceptance.support;

/**
 * An in-memory store that can emulate a database rollback: {@link
 * org.jobsite.buildingblocks.testing.InMemoryBus} does not roll fakes back, so {@link
 * ApplicationTrackingHarness#deliver} snapshots every store before a delivery and restores them
 * when the handler fails or throws (the production inbox transaction rolls back).
 */
interface Snapshottable {

  Object snapshot();

  void restore(Object snapshot);
}
