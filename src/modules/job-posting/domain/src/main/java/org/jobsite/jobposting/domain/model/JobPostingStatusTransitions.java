package org.jobsite.jobposting.domain.model;

import java.util.EnumSet;
import java.util.Set;

/** The transition table of package §5.2 (6 x 6 x actor). */
public final class JobPostingStatusTransitions {

  private JobPostingStatusTransitions() {}

  public static boolean isAllowed(
      JobPostingStatus from, JobPostingStatus to, StatusActorType actor) {
    return allowedActors(from, to).contains(actor);
  }

  private static Set<StatusActorType> allowedActors(JobPostingStatus from, JobPostingStatus to) {
    Set<StatusActorType> owner =
        EnumSet.of(StatusActorType.EMPLOYER, StatusActorType.PARTNER_IMPORT);
    Set<StatusActorType> none = EnumSet.noneOf(StatusActorType.class);
    return switch (from) {
      case DRAFT ->
          switch (to) {
            case ACTIVE, ARCHIVED -> owner;
            default -> none;
          };
      case ACTIVE ->
          switch (to) {
            case PAUSED ->
                EnumSet.of(
                    StatusActorType.EMPLOYER,
                    StatusActorType.PARTNER_IMPORT,
                    StatusActorType.SYSTEM);
            case EXPIRED -> EnumSet.of(StatusActorType.SYSTEM);
            case ARCHIVED -> owner;
            case SUSPENDED -> EnumSet.of(StatusActorType.ADMIN);
            default -> none;
          };
      case PAUSED ->
          switch (to) {
            case ACTIVE, ARCHIVED -> owner;
            case SUSPENDED -> EnumSet.of(StatusActorType.ADMIN);
            default -> none;
          };
      case EXPIRED ->
          switch (to) {
            case ACTIVE, ARCHIVED -> owner;
            default -> none;
          };
      case SUSPENDED ->
          switch (to) {
            case ACTIVE, ARCHIVED -> EnumSet.of(StatusActorType.ADMIN);
            default -> none;
          };
      case ARCHIVED -> none;
    };
  }
}
