package org.jobsite.content.api.dto;

/**
 * Body of {@code POST /help-articles/{ref}/feedback}.
 *
 * @param helpful required yes / no
 * @param comment optional comment (max 500)
 * @param commentLanguage ar or en (required with a comment)
 */
public record HelpFeedbackRequest(Boolean helpful, String comment, String commentLanguage) {}
