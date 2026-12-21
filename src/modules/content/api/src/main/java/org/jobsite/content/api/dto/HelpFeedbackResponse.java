package org.jobsite.content.api.dto;

import java.util.UUID;

/**
 * 201 body of the feedback POST.
 *
 * @param feedbackId new feedback id
 */
public record HelpFeedbackResponse(UUID feedbackId) {}
