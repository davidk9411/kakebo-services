package io.github.davidk9411.paystub.common.aws;

import org.springframework.boot.context.properties.ConfigurationProperties;


/**
 * @param region     AWS region, e.g. us-east-1
 * @param endpoint   optional endpoint override (LocalStack: http://localhost:4566). Leave empty on AWS.
 * @param bucket     S3 bucket that holds uploaded PDFs
 * @param queueUrl   SQS queue URL for parse jobs
 * @param kmsKeyId   optional KMS key for SSE-KMS; when empty, SSE-S3 (AES256) is used
 */
@ConfigurationProperties(prefix = "app.aws")
public record AwsProperties(String region, String endpoint, String bucket, String queueUrl, String kmsKeyId) {
}
