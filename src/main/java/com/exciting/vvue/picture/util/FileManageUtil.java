package com.exciting.vvue.picture.util;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Slf4j
@Component
@RequiredArgsConstructor
public class FileManageUtil {

  @Value("${storage.endpoint:}")
  private String endpoint;

  private final S3Client s3Client;
  private final com.exciting.vvue.picture.service.PhotoObjectCleanup cleanup;

  @Value("${cloud.aws.s3.bucket}")
  private String bucketName;
  @Value("${cloud.aws.cloudfront.domain}")
  private String CLOUDFRONT_DOMAIN;

  /**
   * S3로 파일 업로드
   */
  public String uploadFile(MultipartFile multipartFile, String uploadFilePath)
 {
    String keyName = uploadFilePath + "/" + UUID.randomUUID() + ".webp";
    String pictureUrl = endpoint.isBlank() ? CLOUDFRONT_DOMAIN + "/" + keyName : keyName;
    long started = System.nanoTime();
    try (SanitizedImage image = SanitizedImage.from(multipartFile)) {
      long converted = System.nanoTime();
      cleanup.reserve(keyName, pictureUrl);
      PutObjectRequest request = PutObjectRequest.builder().bucket(bucketName).key(keyName)
          .contentType("image/webp").build();
      long writeStarted = System.nanoTime();
      s3Client.putObject(request, RequestBody.fromFile(image.path()));
      log.info("photo_upload convert_ms={} prepare_write_ms={} object_write_ms={}",
          TimeUnit.NANOSECONDS.toMillis(converted - started),
          TimeUnit.NANOSECONDS.toMillis(writeStarted - converted),
          TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - writeStarted));
    } catch (IOException e) {
      throw new VvueException(ErrorCode.FILE_UPLOAD_FAILED);
    }

    return pictureUrl;
  }

  /**
   * S3에 업로드된 파일 삭제
   */
  public String deleteFile(String keyName) {
    String result = "success";
    try {
      // S3 버킷에 해당 파일이 존재하는지 확인
      s3Client.headObject(HeadObjectRequest.builder().bucket(bucketName).key(keyName).build());
      // 존재하면 삭제
      s3Client.deleteObject(builder -> builder.bucket(bucketName).key(keyName).build());
    } catch (NoSuchKeyException e) {
      log.debug("File not found: {}", keyName);
      result = "file not found";
    } catch (Exception e) {
      log.error("Delete File failed", e);
      result = "error";
    }

    return result;
  }

}
