package org.jobsite.jobposting.contracts.api;

import java.util.List;

/**
 * The standard job schema (package §9.3).
 *
 * @param fields one entry per {@code CanonicalJobPosting} component
 */
public record StandardJobSchemaView(List<StandardFieldView> fields) {}
