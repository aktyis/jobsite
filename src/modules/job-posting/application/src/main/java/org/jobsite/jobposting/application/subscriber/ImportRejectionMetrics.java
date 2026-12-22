package org.jobsite.jobposting.application.subscriber;

/**
 * {@code jobposting_partner_import_rejected_total{code}} (G-XQ-41): the application interface, a
 * Micrometer counter in infrastructure.
 */
public interface ImportRejectionMetrics {
  void recordRejected(String code);
}
