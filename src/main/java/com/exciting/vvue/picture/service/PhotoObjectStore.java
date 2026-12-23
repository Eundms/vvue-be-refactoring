package com.exciting.vvue.picture.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Component
@RequiredArgsConstructor
public class PhotoObjectStore {
  private static final int MAX_PHOTO = 50 << 20; // tools/images/sanitize.py
  // Shared across uploads and downloads. Reserve both input and output through delivery.
  private final Semaphore budget = new Semaphore(112 << 20, true);
  private final S3Client storage;
  private final PhotoCipher cipher;
  @Value("${cloud.aws.s3.bucket}") private String bucket;

  public void putWebp(String key, Path photo) throws IOException {
    var request = PutObjectRequest.builder().bucket(bucket).key(key).contentType("image/webp").build();
    if (!cipher.encryptWrites()) {
      storage.putObject(request, RequestBody.fromFile(photo));
      return;
    }
    int reserved = reserve(Files.size(photo), MAX_PHOTO);
    try {
      byte[] stored = cipher.encrypt(key, Files.readAllBytes(photo));
      storage.putObject(request, RequestBody.fromContentProvider(
          () -> new ByteArrayInputStream(stored), stored.length, request.contentType()));
    } finally {
      budget.release(reserved);
    }
  }

  @FunctionalInterface
  public interface PhotoOutput {
    void write(String contentType, byte[] photo) throws IOException;
  }

  public void read(String key, PhotoOutput output) throws IOException {
    try (var image = storage.getObject(r -> r.bucket(bucket).key(key))) {
      Long length = image.response().contentLength();
      int reserved = reserve(length, MAX_PHOTO + PhotoCipher.OVERHEAD);
      try {
        byte[] stored = new byte[length.intValue()];
        if (image.readNBytes(stored, 0, stored.length) != stored.length || image.read() != -1)
          throw new IOException("Incorrect photo length");
        byte[] photo = cipher.decode(key, stored);
        if (photo.length > MAX_PHOTO) throw new IOException("Oversized photo");
        output.write(image.response().contentType(), photo);
      } finally {
        budget.release(reserved);
      }
    }
  }

  private int reserve(Long length, int limit) throws IOException {
    if (length == null || length < 1 || length > limit) throw new IOException("Invalid photo size");
    int permits = length.intValue() * 2 + PhotoCipher.OVERHEAD;
    try {
      if (!budget.tryAcquire(permits, 5, TimeUnit.SECONDS)) throw new IOException("Photo store busy");
      return permits;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("Photo operation interrupted", e);
    }
  }
}
