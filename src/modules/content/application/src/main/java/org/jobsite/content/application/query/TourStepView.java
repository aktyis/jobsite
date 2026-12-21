package org.jobsite.content.application.query;

/**
 * One tour step.
 *
 * @param order position
 * @param targetKey UI element
 * @param title title
 * @param body body
 */
public record TourStepView(int order, String targetKey, String title, String body) {}
