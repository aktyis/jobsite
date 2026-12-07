package org.jobsite.taxonomy.api.dto;

/** POST /taxonomy-change-sets/current/renames. */
public record RenameRequest(String itemType, String code, String labelAr, String labelEn) {}
