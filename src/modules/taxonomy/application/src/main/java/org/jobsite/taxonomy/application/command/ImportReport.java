package org.jobsite.taxonomy.application.command;

/**
 * Result of a successful import (BC-02 §10).
 *
 * @param proposed the number of proposals added to the draft
 */
public record ImportReport(int proposed) {}
