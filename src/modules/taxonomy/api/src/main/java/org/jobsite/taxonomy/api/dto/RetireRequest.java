package org.jobsite.taxonomy.api.dto;

/** POST /taxonomy-change-sets/current/retirements. */
public record RetireRequest(String itemType, String code, String replacedBy) {}
