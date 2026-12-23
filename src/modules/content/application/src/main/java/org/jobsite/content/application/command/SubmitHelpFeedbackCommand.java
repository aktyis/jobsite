package org.jobsite.content.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.HelpFeedbackId;

/**
 * Guest "was this helpful?" feedback (US-78 AC1, package §14.1).
 *
 * @param helpArticleRef help article ref
 * @param helpful yes / no
 * @param comment optional comment
 * @param commentLanguage comment language
 */
public record SubmitHelpFeedbackCommand(
    String helpArticleRef, boolean helpful, String comment, Language commentLanguage)
    implements Command<HelpFeedbackId> {}
