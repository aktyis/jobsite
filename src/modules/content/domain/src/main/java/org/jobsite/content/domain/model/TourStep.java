package org.jobsite.content.domain.model;

/**
 * One step of a guided tour (package §5.2).
 *
 * @param order position
 * @param targetKey UI element key
 * @param title title
 * @param body body
 */
public record TourStep(int order, String targetKey, String title, String body) {}
