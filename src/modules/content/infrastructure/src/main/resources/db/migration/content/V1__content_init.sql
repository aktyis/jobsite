-- BC-06 Content (package §11): help feedback only; content lives in the external CMS (G-XQ-22).
-- No user identifier column (INV-11). outbox/inbox come from db/kernel/V0_1.
CREATE TABLE help_feedback (
  feedback_id       uuid          NOT NULL,
  help_article_ref  varchar(128)  NOT NULL,
  helpful           boolean       NOT NULL,
  comment           varchar(500)  NULL,
  comment_language  char(2)       NULL,
  submitted_at      timestamptz   NOT NULL,
  CONSTRAINT pk_help_feedback PRIMARY KEY (feedback_id)
);

CREATE INDEX ix_feedback_article_time ON help_feedback (help_article_ref, submitted_at DESC);
