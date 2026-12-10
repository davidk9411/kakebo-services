#!/bin/bash
# Runs inside LocalStack when it is ready. Mirrors what Terraform should create on AWS.
set -euo pipefail

awslocal s3 mb s3://paystub-uploads
awslocal s3api put-public-access-block --bucket paystub-uploads \
  --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true

DLQ_URL=$(awslocal sqs create-queue --queue-name paystub-parse-jobs-dlq --query QueueUrl --output text)
DLQ_ARN=$(awslocal sqs get-queue-attributes --queue-url "$DLQ_URL" --attribute-names QueueArn --query Attributes.QueueArn --output text)
awslocal sqs create-queue --queue-name paystub-parse-jobs \
  --attributes "{\"VisibilityTimeout\":\"60\",\"RedrivePolicy\":\"{\\\"deadLetterTargetArn\\\":\\\"$DLQ_ARN\\\",\\\"maxReceiveCount\\\":\\\"3\\\"}\"}"

echo "paystub: S3 bucket and SQS queues ready"
