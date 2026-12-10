package io.github.davidk9411.paystub.worker;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param deleteOriginalAfterParse delete the PDF from S3 once it is parsed successfully
 * @param maxMessages              messages fetched per SQS receive call (1-10)
 * @param waitTimeSeconds          SQS long-poll wait (0-20)
 * @param visibilityTimeoutSeconds how long a message stays hidden while being processed
 */
@ConfigurationProperties(prefix = "app.worker")
public record WorkerProperties(boolean deleteOriginalAfterParse, int maxMessages, int waitTimeSeconds,
                               int visibilityTimeoutSeconds) {
}
