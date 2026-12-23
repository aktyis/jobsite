package org.jobsite.identityaccess.domain.model;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;

/** Parses IP literals only (never a DNS lookup). */
public final class IpAddresses {

  private static final Pattern IPV4 =
      Pattern.compile(
          "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
  private static final Pattern IPV6 = Pattern.compile("^[0-9A-Fa-f:.]*:[0-9A-Fa-f:.]*$");

  private IpAddresses() {}

  /** The address of an IPv4 or IPv6 literal; {@code null} for anything else. */
  public static InetAddress parse(String text) {
    if (text == null) {
      return null;
    }
    String trimmed = text.trim();
    if (!IPV4.matcher(trimmed).matches() && !IPV6.matcher(trimmed).matches()) {
      return null;
    }
    try {
      return InetAddress.getByName(trimmed);
    } catch (UnknownHostException e) {
      return null;
    }
  }
}
