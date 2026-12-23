package org.jobsite.content.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code content.help_feedback} (package §11); no user column (INV-11). */
@Entity(name = "ContentHelpFeedback")
@Table(schema = "content", name = "help_feedback")
public class HelpFeedbackJpaEntity {

  @Id
  @Column(name = "feedback_id")
  private UUID feedbackId;

  @Column(name = "help_article_ref", nullable = false, length = 128)
  private String helpArticleRef;

  @Column(name = "helpful", nullable = false)
  private boolean helpful;

  @Column(name = "comment", length = 500)
  private String comment;

  @Column(name = "comment_language", length = 2, columnDefinition = "char(2)")
  private String commentLanguage;

  @Column(name = "submitted_at", nullable = false)
  private Instant submittedAt;

  protected HelpFeedbackJpaEntity() {}

  HelpFeedbackJpaEntity(
      UUID feedbackId,
      String helpArticleRef,
      boolean helpful,
      String comment,
      String commentLanguage,
      Instant submittedAt) {
    this.feedbackId = feedbackId;
    this.helpArticleRef = helpArticleRef;
    this.helpful = helpful;
    this.comment = comment;
    this.commentLanguage = commentLanguage;
    this.submittedAt = submittedAt;
  }

  UUID getFeedbackId() {
    return feedbackId;
  }

  String getHelpArticleRef() {
    return helpArticleRef;
  }

  boolean isHelpful() {
    return helpful;
  }

  String getComment() {
    return comment;
  }

  String getCommentLanguage() {
    return commentLanguage;
  }

  Instant getSubmittedAt() {
    return submittedAt;
  }
}
