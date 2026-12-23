package org.jobsite.jobposting.contracts.events;

/** Source of a posting in {@link JobPublished} (Event Map #22). */
public enum PostingSourceType {
  /** Created by an employer member. */
  EMPLOYER,
  /** Imported from a partner (#35). */
  PARTNER
}
