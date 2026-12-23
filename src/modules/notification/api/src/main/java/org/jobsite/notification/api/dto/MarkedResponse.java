package org.jobsite.notification.api.dto;

/** POST /notifications/read-all: how many items were marked. */
public record MarkedResponse(int count) {}
