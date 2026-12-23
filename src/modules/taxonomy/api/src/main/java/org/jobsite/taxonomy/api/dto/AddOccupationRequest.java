package org.jobsite.taxonomy.api.dto;

import java.net.URI;

/** POST /taxonomy-change-sets/current/occupations. */
public record AddOccupationRequest(
    String code, String labelAr, String labelEn, String parentCode, URI externalRef) {}
