package org.jobsite.activitytracking.contracts.api;

import java.util.List;
import org.jobsite.buildingblocks.contracts.StaffOnly;

/** Retention purge runs for BC-14 compliance evidence (US-81 AC3, XR-44). */
@StaffOnly
public interface PurgeRunReader {

  /**
   * The most recent purge runs, newest first.
   *
   * @param limit maximum number of runs
   */
  List<PurgeRunView> recentRuns(int limit);
}
