package org.jobsite.notification.domain.model;

import org.jobsite.buildingblocks.domain.Error;

/** The module's error codes and factories (prefix NOTIFICATION_). */
public final class NotificationErrors {

  public static final String MANDATORY_NOT_OPTIONAL = "NOTIFICATION_MANDATORY_NOT_OPTIONAL";
  public static final String UNKNOWN_NOTIFICATION_TYPE = "NOTIFICATION_UNKNOWN_NOTIFICATION_TYPE";
  public static final String CHANNEL_NOT_ALLOWED = "NOTIFICATION_CHANNEL_NOT_ALLOWED";
  public static final String MOBILE_NOT_CONFIRMED = "NOTIFICATION_MOBILE_NOT_CONFIRMED";
  public static final String RECIPIENT_LOOKUP_UNAVAILABLE =
      "NOTIFICATION_RECIPIENT_LOOKUP_UNAVAILABLE";
  public static final String INVALID_UNSUBSCRIBE_TOKEN = "NOTIFICATION_INVALID_UNSUBSCRIBE_TOKEN";
  public static final String NOT_FOUND = "NOTIFICATION_NOT_FOUND";
  public static final String TEMPLATE_NOT_FOUND = "NOTIFICATION_TEMPLATE_NOT_FOUND";
  public static final String TEMPLATE_INVALID_PLACEHOLDER =
      "NOTIFICATION_TEMPLATE_INVALID_PLACEHOLDER";
  public static final String TEMPLATE_BODY_REQUIRED = "NOTIFICATION_TEMPLATE_BODY_REQUIRED";
  public static final String TEMPLATE_SUBJECT_REQUIRED = "NOTIFICATION_TEMPLATE_SUBJECT_REQUIRED";
  public static final String TEMPLATE_TOO_LONG = "NOTIFICATION_TEMPLATE_TOO_LONG";
  public static final String TEMPLATE_PARAM_MISSING = "NOTIFICATION_TEMPLATE_PARAM_MISSING";
  public static final String INVALID_DATE_RANGE = "NOTIFICATION_INVALID_DATE_RANGE";
  public static final String CHANNEL_POLICY_INVALID = "NOTIFICATION_CHANNEL_POLICY_INVALID";

  // delivery outcome codes (stored on the row, never returned)
  public static final String NO_CONTACT = "NOTIFICATION_NO_CONTACT";
  public static final String EMAIL_NOT_VERIFIED = "NOTIFICATION_EMAIL_NOT_VERIFIED";
  public static final String MOBILE_NOT_VERIFIED = "NOTIFICATION_MOBILE_NOT_VERIFIED";
  public static final String GATEWAY_UNAVAILABLE = "NOTIFICATION_GATEWAY_UNAVAILABLE";
  public static final String PROCESSING_ERROR = "NOTIFICATION_PROCESSING_ERROR";
  public static final String ADDRESS_REJECTED = "NOTIFICATION_ADDRESS_REJECTED";
  public static final String RECIPIENT_PURGED = "NOTIFICATION_RECIPIENT_PURGED";

  private NotificationErrors() {}

  public static Error mandatoryNotOptional(NotificationType type) {
    return Error.validation(
        MANDATORY_NOT_OPTIONAL, type + " is mandatory and cannot be turned off");
  }

  public static Error unknownType(String name) {
    return Error.validation(UNKNOWN_NOTIFICATION_TYPE, "unknown notification type");
  }

  public static Error channelNotAllowed(NotificationType type, Channel channel) {
    return Error.validation(
        CHANNEL_NOT_ALLOWED, channel + " is not allowed for " + type + " by the channel policy");
  }

  public static Error mobileNotConfirmed() {
    return Error.invalidState(MOBILE_NOT_CONFIRMED, "the mobile number is not confirmed");
  }

  public static Error lookupUnavailable() {
    return Error.unavailable(RECIPIENT_LOOKUP_UNAVAILABLE, "the recipient lookup is unavailable");
  }

  public static Error invalidToken() {
    return Error.validation(INVALID_UNSUBSCRIBE_TOKEN, "the unsubscribe token is not valid");
  }

  public static Error notFound() {
    return Error.notFound(NOT_FOUND, "notification not found");
  }

  public static Error templateNotFound() {
    return Error.notFound(TEMPLATE_NOT_FOUND, "template not found");
  }

  public static Error invalidPlaceholder(String name) {
    return Error.validation(
        TEMPLATE_INVALID_PLACEHOLDER,
        "placeholder {{" + name + "}} is not allowed for this template");
  }

  public static Error bodyRequired() {
    return Error.validation(TEMPLATE_BODY_REQUIRED, "the template body is required");
  }

  public static Error subjectRequired() {
    return Error.validation(TEMPLATE_SUBJECT_REQUIRED, "the template subject is required");
  }

  public static Error tooLong(String what, int max) {
    return Error.validation(
        TEMPLATE_TOO_LONG, "the template " + what + " exceeds " + max + " characters");
  }

  public static Error paramMissing(String name) {
    return Error.validation(
        TEMPLATE_PARAM_MISSING, "the template parameter " + name + " is missing");
  }

  public static Error invalidDateRange() {
    return Error.validation(INVALID_DATE_RANGE, "from must not be after to");
  }
}
