package org.jobsite.identityaccess.infrastructure.adapter;

import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * RFC 6238 TOTP (HMAC-SHA1, 6 digits, 30 s step, one step of tolerance) with AES-GCM encryption of
 * the stored secret; shared by the IdP adapters.
 */
public final class TotpSupport {

  private static final String ISSUER = "JobSite";
  private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

  private final Clock clock;
  private final SecretKey key;
  private final SecureRandom random = new SecureRandom();

  /** {@code secret} is the module secret the AES key is derived from. */
  public TotpSupport(Clock clock, String secret) {
    this.clock = Objects.requireNonNull(clock, "clock");
    this.key = new SecretKeySpec(derive(secret, "totp-aes-gcm"), "AES");
  }

  /** A new random base32 secret (160 bits). */
  public String newSecret() {
    byte[] bytes = new byte[20];
    random.nextBytes(bytes);
    return base32(bytes);
  }

  /** The {@code otpauth://} URI for authenticator apps. */
  public static String uri(UserAccountId id, String secret) {
    String label = URLEncoder.encode(ISSUER + ":" + id.value(), StandardCharsets.UTF_8);
    return "otpauth://totp/"
        + label
        + "?secret="
        + secret
        + "&issuer="
        + ISSUER
        + "&algorithm=SHA1&digits=6&period=30";
  }

  /** Whether {@code code} is the code of {@code secret} now (one step of tolerance). */
  public boolean matches(String secret, String code) {
    return matchingStep(secret, code) >= 0;
  }

  /**
   * The time step {@code code} matches now (one step of tolerance), or {@code -1}; the comparison
   * is constant-time (N1). Callers store the step to refuse a replay (S5).
   */
  public long matchingStep(String secret, String code) {
    if (secret == null || code == null || !code.matches("\\d{6}")) {
      return -1;
    }
    long step = clock.instant().getEpochSecond() / 30;
    byte[] bytes = unbase32(secret);
    byte[] given = code.getBytes(StandardCharsets.US_ASCII);
    long found = -1;
    for (long s = step - 1; s <= step + 1; s++) {
      if (MessageDigest.isEqual(code(bytes, s).getBytes(StandardCharsets.US_ASCII), given)
          && found < 0) {
        found = s;
      }
    }
    return found;
  }

  static String code(byte[] key, long counter) {
    try {
      Mac mac = Mac.getInstance("HmacSHA1");
      mac.init(new SecretKeySpec(key, "HmacSHA1"));
      byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array());
      int offset = hash[hash.length - 1] & 0x0f;
      int binary =
          ((hash[offset] & 0x7f) << 24)
              | ((hash[offset + 1] & 0xff) << 16)
              | ((hash[offset + 2] & 0xff) << 8)
              | (hash[offset + 3] & 0xff);
      return String.format(Locale.ROOT, "%06d", binary % 1_000_000);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HmacSHA1 unavailable", e);
    }
  }

  static String base32(byte[] data) {
    StringBuilder out = new StringBuilder();
    int buffer = 0;
    int bits = 0;
    for (byte b : data) {
      buffer = (buffer << 8) | (b & 0xff);
      bits += 8;
      while (bits >= 5) {
        out.append(BASE32.charAt((buffer >> (bits - 5)) & 0x1f));
        bits -= 5;
      }
    }
    if (bits > 0) {
      out.append(BASE32.charAt((buffer << (5 - bits)) & 0x1f));
    }
    return out.toString();
  }

  static byte[] unbase32(String text) {
    List<Byte> out = new ArrayList<>();
    int buffer = 0;
    int bits = 0;
    for (char c : text.toUpperCase(Locale.ROOT).toCharArray()) {
      int v = BASE32.indexOf(c);
      if (v < 0) {
        continue;
      }
      buffer = (buffer << 5) | v;
      bits += 5;
      if (bits >= 8) {
        out.add((byte) ((buffer >> (bits - 8)) & 0xff));
        bits -= 8;
      }
    }
    byte[] bytes = new byte[out.size()];
    for (int i = 0; i < bytes.length; i++) {
      bytes[i] = out.get(i);
    }
    return bytes;
  }

  public String encrypt(String plain) {
    try {
      byte[] iv = new byte[12];
      random.nextBytes(iv);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
      byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.US_ASCII));
      return Base64.getEncoder()
          .encodeToString(
              ByteBuffer.allocate(12 + encrypted.length).put(iv).put(encrypted).array());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("TOTP secret encryption failed", e);
    }
  }

  public String decrypt(String stored) {
    try {
      byte[] all = Base64.getDecoder().decode(stored);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, all, 0, 12));
      return new String(cipher.doFinal(all, 12, all.length - 12), StandardCharsets.US_ASCII);
    } catch (GeneralSecurityException | IllegalArgumentException e) {
      throw new IllegalStateException("TOTP secret decryption failed", e);
    }
  }

  static byte[] derive(String secret, String label) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return mac.doFinal(label.getBytes(StandardCharsets.UTF_8));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HmacSHA256 unavailable", e);
    }
  }
}
