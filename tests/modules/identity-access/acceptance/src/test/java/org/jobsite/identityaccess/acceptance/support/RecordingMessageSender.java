package org.jobsite.identityaccess.acceptance.support;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.port.IdentityMessageSender;

/**
 * Test double of {@link IdentityMessageSender} (package §13.2 {@code RecordingMessageSender}):
 * records every SMS and email the module sends, with the plain code or link, so a test can read the
 * code the user would receive.
 */
public final class RecordingMessageSender implements IdentityMessageSender {

  /** Channel and purpose of one message. */
  public enum Kind {
    ACTIVATION_SMS,
    PASSWORD_RESET_SMS,
    EMAIL_VERIFICATION_LINK
  }

  /**
   * One sent message.
   *
   * @param kind channel and purpose
   * @param to mobile number (SMS) or email address (email)
   * @param code the plain code (SMS), {@code null} for the email link
   * @param link the verification link (email), {@code null} for SMS
   * @param language language of the text
   */
  public record Sent(Kind kind, String to, String code, URI link, Language language) {

    /** SMS channel? */
    public boolean isSms() {
      return kind != Kind.EMAIL_VERIFICATION_LINK;
    }
  }

  private final List<Sent> sent = new ArrayList<>();

  @Override
  public synchronized Result<Void> sendActivationCode(
      MobileNumber to, OtpCode code, Language language) {
    sent.add(new Sent(Kind.ACTIVATION_SMS, to.value(), code.value(), null, language));
    return Result.success();
  }

  @Override
  public synchronized Result<Void> sendPasswordResetCode(
      MobileNumber to, OtpCode code, Language language) {
    sent.add(new Sent(Kind.PASSWORD_RESET_SMS, to.value(), code.value(), null, language));
    return Result.success();
  }

  @Override
  public synchronized Result<Void> sendEmailVerificationLink(
      EmailAddress to, URI link, Language language) {
    sent.add(new Sent(Kind.EMAIL_VERIFICATION_LINK, to.value(), null, link, language));
    return Result.success();
  }

  /** Everything sent, in order. */
  public synchronized List<Sent> all() {
    return List.copyOf(sent);
  }

  /** Messages of one kind, in order. */
  public synchronized List<Sent> ofKind(Kind kind) {
    return sent.stream().filter(s -> s.kind() == kind).toList();
  }

  /** Messages of one kind to one recipient, in order. */
  public synchronized List<Sent> ofKindTo(Kind kind, String to) {
    return sent.stream().filter(s -> s.kind() == kind && s.to().equals(to)).toList();
  }

  /** The last message of one kind to one recipient. */
  public synchronized Sent last(Kind kind, String to) {
    List<Sent> matching = ofKindTo(kind, to);
    if (matching.isEmpty()) {
      throw new AssertionError("no " + kind + " was sent to " + to + "; sent: " + sent);
    }
    return matching.get(matching.size() - 1);
  }

  public synchronized void clear() {
    sent.clear();
  }

  /**
   * The token carried by an email verification link: the {@code token} query parameter if present,
   * else the last path segment.
   */
  public static String tokenOf(URI link) {
    String query = link.getRawQuery();
    if (query != null) {
      for (String pair : query.split("&")) {
        int eq = pair.indexOf('=');
        if (eq > 0 && pair.substring(0, eq).equals("token")) {
          return java.net.URLDecoder.decode(
              pair.substring(eq + 1), java.nio.charset.StandardCharsets.UTF_8);
        }
      }
    }
    String path = link.getPath();
    return path.substring(path.lastIndexOf('/') + 1);
  }
}
