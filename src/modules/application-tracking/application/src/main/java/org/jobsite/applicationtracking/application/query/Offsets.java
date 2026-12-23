package org.jobsite.applicationtracking.application.query;

/** Page to row offset without int overflow. */
final class Offsets {

  private Offsets() {}

  static int of(int page, int size) {
    return (int) Math.min((long) page * size, Integer.MAX_VALUE);
  }
}
