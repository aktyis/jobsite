package org.jobsite.applicationtracking.domain.model;

/** The application state machine (package section 5.2, exact table). */
public enum ApplicationStatus {
  SUBMITTED,
  VIEWED,
  SHORTLISTED,
  HIRED,
  REJECTED,
  WITHDRAWN,
  CLOSED;

  /** HIRED, REJECTED, WITHDRAWN and CLOSED are final. */
  public boolean isTerminal() {
    return switch (this) {
      case HIRED, REJECTED, WITHDRAWN, CLOSED -> true;
      case SUBMITTED, VIEWED, SHORTLISTED -> false;
    };
  }

  /** SUBMITTED and VIEWED: the states a withdrawal or a system closure may leave. */
  public boolean isOpen() {
    return this == SUBMITTED || this == VIEWED;
  }

  /** Whether the actor may move an application from this status to {@code to}. */
  public boolean canMoveTo(ApplicationStatus to, StatusActorType actor) {
    return switch (this) {
      case SUBMITTED ->
          switch (to) {
            case VIEWED, REJECTED -> actor == StatusActorType.EMPLOYER_MEMBER;
            case WITHDRAWN -> actor == StatusActorType.APPLICANT;
            case CLOSED -> actor == StatusActorType.SYSTEM;
            default -> false;
          };
      case VIEWED ->
          switch (to) {
            case SHORTLISTED, REJECTED -> actor == StatusActorType.EMPLOYER_MEMBER;
            case WITHDRAWN -> actor == StatusActorType.APPLICANT;
            case CLOSED -> actor == StatusActorType.SYSTEM;
            default -> false;
          };
      case SHORTLISTED ->
          (to == HIRED || to == REJECTED) && actor == StatusActorType.EMPLOYER_MEMBER;
      case HIRED, REJECTED, WITHDRAWN, CLOSED -> false;
    };
  }

  /** Whether any actor may make the move. */
  public boolean canMoveTo(ApplicationStatus to) {
    for (StatusActorType actor : StatusActorType.values()) {
      if (canMoveTo(to, actor)) {
        return true;
      }
    }
    return false;
  }

  /** The statuses an employer member may name as target of a status change. */
  public boolean isEmployerTarget() {
    return this == VIEWED || this == SHORTLISTED || this == HIRED || this == REJECTED;
  }
}
