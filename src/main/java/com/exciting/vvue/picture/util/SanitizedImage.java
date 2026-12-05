package com.exciting.vvue.picture.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.web.multipart.MultipartFile;

record SanitizedImage(Path path) implements AutoCloseable {
  private static final Semaphore slots = new Semaphore(1);

  static SanitizedImage from(MultipartFile upload) throws IOException {
    if (!slots.tryAcquire()) throw new IOException("Image processor busy");
    try {
      Path input = Files.createTempFile("vvue-upload-", ".input");
      try {
        upload.transferTo(input);
        Path output = Files.createTempFile("vvue-photo-", ".webp");
        try {
          Process child = new ProcessBuilder("python3", "/opt/vvue/sanitize.py", input.toString(), output.toString())
              .redirectError(ProcessBuilder.Redirect.DISCARD).start();
          try {
            if (!child.waitFor(45, TimeUnit.SECONDS) || child.exitValue() != 0 || Files.size(output) == 0)
              throw new IOException("Unsupported or invalid photo");
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Image processing interrupted", e);
          } finally {
            if (child.isAlive()) child.destroyForcibly();
          }
          return new SanitizedImage(output);
        } catch (IOException | RuntimeException failure) {
          Files.deleteIfExists(output);
          throw failure;
        }
      } finally {
        Files.deleteIfExists(input);
      }
    } finally {
      slots.release();
    }
  }

  public void close() throws IOException { Files.deleteIfExists(path); }
}
