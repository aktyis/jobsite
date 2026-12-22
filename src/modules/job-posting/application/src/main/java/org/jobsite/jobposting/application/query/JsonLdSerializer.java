package org.jobsite.jobposting.application.query;

import java.util.Map;

/**
 * Serializes the Schema.org JSON-LD document tree (Q-BC07-P11); Jackson lives in infrastructure.
 */
public interface JsonLdSerializer {
  String serialize(Map<String, Object> document);
}
