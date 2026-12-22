package org.jobsite.jobposting.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.jobposting.application.subscriber.ImportRejectionMetrics;

/**
 * Records {@code jobposting_partner_import_rejected_total{code}} increments (G-XQ-41; plan S8: the
 * application interface {@link ImportRejectionMetrics}, Micrometer in infrastructure).
 */
public final class RecordingImportRejectionMetrics implements ImportRejectionMetrics {

  private final List<String> codes = new ArrayList<>();

  @Override
  public synchronized void recordRejected(String code) {
    codes.add(code);
  }

  /** The {@code code} label of every increment, in order. */
  public synchronized List<String> rejectedCodes() {
    return List.copyOf(codes);
  }
}
