package com.exciting.vvue.picture.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

@Configuration
public class AmazonS3Config {

  @Value("${cloud.aws.credentials.accessKey}")
  private String accessKey;

  @Value("${cloud.aws.credentials.secretKey}")
  private String secretKey;

  @Value("${cloud.aws.region.static}")
  private String region;

  @Value("${storage.endpoint:}")
  private String endpoint;

  @Bean
  public S3Client s3Client() {
    AwsBasicCredentials awsCreds = AwsBasicCredentials.create(
        accessKey,
        secretKey
    );

    var builder = S3Client.builder();
    if (!endpoint.isBlank()) {
      builder.endpointOverride(java.net.URI.create(endpoint)).forcePathStyle(true);
    }
    return builder
        .region(Region.of(region))
        .credentialsProvider(StaticCredentialsProvider.create(awsCreds))
        .build();
  }

}