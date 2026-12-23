package org.jobsite.buildingblocks.contracts;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Envelope metadata of an {@link IntegrationEvent} record (Foundations §5.4, §6.1, §6.5). */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface IntegrationEventType {

  /** Event Map name, past tense, e.g. {@code "JobPublished"}; equal to the record name (R16). */
  String name();

  /** Schema version, starting at 1; incremented by each additive change (§6.5). */
  int version() default 1;

  /** Tactical Design aggregate root, e.g. {@code "JobPosting"}. */
  String aggregateType();
}
