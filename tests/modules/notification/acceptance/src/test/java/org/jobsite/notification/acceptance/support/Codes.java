package org.jobsite.notification.acceptance.support;

/**
 * Error and outcome codes of package §10 / §13 as the tests assert them (no production constant).
 */
public final class Codes {

  public static final String MANDATORY_NOT_OPTIONAL = "NOTIFICATION_MANDATORY_NOT_OPTIONAL";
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

  // delivery outcome codes (stored on the row, package §13.2)
  public static final String NO_CONTACT = "NOTIFICATION_NO_CONTACT";
  public static final String EMAIL_NOT_VERIFIED = "NOTIFICATION_EMAIL_NOT_VERIFIED";
  public static final String MOBILE_NOT_VERIFIED = "NOTIFICATION_MOBILE_NOT_VERIFIED";
  public static final String GATEWAY_UNAVAILABLE = "NOTIFICATION_GATEWAY_UNAVAILABLE";
  public static final String ADDRESS_REJECTED = "NOTIFICATION_ADDRESS_REJECTED";

  private Codes() {}
}
