package org.jobsite.kernel.integration.support;

/** How a fixture command handler ends after it has written its row and published its event. */
public enum Mode {
  SUCCEED,
  FAIL,
  THROW
}
