package com.exciting.vvue.picture.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Stored object: VVUEENC1 | nonce | AES-GCM ciphertext | tag. The exact storage key is AAD. */
@Component
public class PhotoCipher {
  private enum Mode { OFF, READ, WRITE, STRICT }
  private static final byte[] MAGIC = "VVUEENC1".getBytes(StandardCharsets.US_ASCII);
  private static final int NONCE = 12;
  private static final int HEADER = MAGIC.length + NONCE;
  private static final int TAG = 16;
  static final int OVERHEAD = HEADER + TAG;
  private final SecureRandom random = new SecureRandom();
  private final Mode mode;
  private final SecretKeySpec key;

  public PhotoCipher(@Value("${vvue.photo.mode:off}") String configuredMode,
                     @Value("${vvue.photo.key:}") String configuredKey,
                     @Value("${storage.endpoint:}") String endpoint) {
    mode = Mode.valueOf(configuredMode.toUpperCase(Locale.ROOT));
    if (mode != Mode.OFF && endpoint.isBlank())
      throw new IllegalArgumentException("Photo encryption requires API-mediated storage");
    if (mode == Mode.OFF && configuredKey.isEmpty()) {
      key = null;
      return;
    }
    byte[] decoded = Base64.getDecoder().decode(configuredKey);
    try {
      if (decoded.length != 32) throw new IllegalArgumentException("Expected 32-byte photo key");
      key = new SecretKeySpec(decoded, "AES");
    } finally {
      Arrays.fill(decoded, (byte) 0);
    }
  }

  boolean encryptWrites() {
    return mode == Mode.WRITE || mode == Mode.STRICT;
  }

  private Cipher cipher(int operation, byte[] nonce, String objectKey) throws GeneralSecurityException {
    var cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(operation, key, new GCMParameterSpec(TAG * 8, nonce));
    cipher.updateAAD(objectKey.getBytes(StandardCharsets.UTF_8));
    return cipher;
  }

  byte[] encrypt(String objectKey, byte[] photo) throws IOException {
    if (!encryptWrites()) throw new IllegalStateException("Encrypted writes disabled");
    byte[] nonce = new byte[NONCE];
    random.nextBytes(nonce);
    byte[] stored = new byte[photo.length + OVERHEAD];
    System.arraycopy(MAGIC, 0, stored, 0, MAGIC.length);
    System.arraycopy(nonce, 0, stored, MAGIC.length, NONCE);
    try {
      cipher(Cipher.ENCRYPT_MODE, nonce, objectKey).doFinal(photo, 0, photo.length, stored, HEADER);
      return stored;
    } catch (GeneralSecurityException e) {
      throw new IOException("Photo encryption failed", e);
    }
  }

  byte[] decode(String objectKey, byte[] stored) throws IOException {
    boolean encrypted = stored.length >= MAGIC.length
        && Arrays.equals(stored, 0, MAGIC.length, MAGIC, 0, MAGIC.length);
    if (!encrypted) {
      if (mode == Mode.STRICT || (mode != Mode.OFF && !legacyImage(stored)))
        throw new IOException("Unrecognized photo format");
      return stored;
    }
    if (mode == Mode.OFF || stored.length <= OVERHEAD)
      throw new IOException("Cannot read encrypted photo");
    try {
      // No output is exposed until the complete authentication tag has been checked.
      byte[] nonce = Arrays.copyOfRange(stored, MAGIC.length, HEADER);
      return cipher(Cipher.DECRYPT_MODE, nonce, objectKey).doFinal(stored, HEADER, stored.length - HEADER);
    } catch (GeneralSecurityException e) {
      throw new IOException("Photo authentication failed", e);
    }
  }

  // During migration, a corrupted envelope must not silently become a plaintext image.
  private static boolean legacyImage(byte[] bytes) {
    if (bytes.length < 12) return false;
    String header = new String(bytes, 0, 12, StandardCharsets.ISO_8859_1);
    return header.startsWith("\u00ff\u00d8\u00ff") || header.startsWith("\u0089PNG\r\n\032\n")
        || header.startsWith("GIF87a") || header.startsWith("GIF89a")
        || (header.startsWith("RIFF") && header.endsWith("WEBP"))
        || header.endsWith("ftypavif") || header.endsWith("ftypavis");
  }
}
