package org.jobsite.buildingblocks.application;

/** Access to the {@link MessageContext} of the message being handled (Foundations §5.5). */
public interface MessageContextHolder {

  /** The context of the current command, query or event handling. */
  MessageContext current();
}
