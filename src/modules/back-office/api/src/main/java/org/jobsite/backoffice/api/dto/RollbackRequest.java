package org.jobsite.backoffice.api.dto;

/** Version to roll back to. */
public record RollbackRequest(Integer toVersion, String reason) {}
