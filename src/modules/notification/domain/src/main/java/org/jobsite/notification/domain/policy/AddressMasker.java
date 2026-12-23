package org.jobsite.notification.domain.policy;

import org.jobsite.notification.domain.model.Channel;

/** The only form of an address that is stored or logged. */
public final class AddressMasker {

  private AddressMasker() {}

  /**
   * Email: first character, {@code ***@}, first character of the domain, {@code ***}, the last
   * label with its dot. Mobile: country code and two digits, {@code *****}, the last two digits.
   */
  public static String mask(Channel channel, String address) {
    if (address == null || address.isBlank()) {
      return null;
    }
    return channel == Channel.SMS ? maskMobile(address) : maskEmail(address);
  }

  private static String maskEmail(String address) {
    int at = address.indexOf('@');
    if (at < 1 || at == address.length() - 1) {
      return "***";
    }
    String domain = address.substring(at + 1);
    int dot = domain.lastIndexOf('.');
    String tld = dot > 0 ? domain.substring(dot) : "";
    return address.charAt(0) + "***@" + domain.charAt(0) + "***" + tld;
  }

  private static String maskMobile(String address) {
    if (address.length() < 9) {
      return "*****";
    }
    return address.substring(0, 6) + "*****" + address.substring(address.length() - 2);
  }
}
