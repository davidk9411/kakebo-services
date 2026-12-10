package io.github.davidk9411.paystub.worker;

import io.github.davidk9411.paystub.common.aws.AwsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;

import java.util.UUID;

/**
 * Long-polls SQS on a virtual thread. A message that is not deleted becomes visible again after the
 * visibility timeout and is retried; configure a dead-letter queue (redrive policy) on the queue so
 * poison messages stop after a few attempts.
 */
@Component
public class SqsParseJobListener implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(SqsParseJobListener.class);

    private final SqsClient sqs;
    private final AwsProperties aws;
    private final WorkerProperties props;
    private final ParseJobProcessor processor;

    private volatile boolean running;
    private Thread thread;

    public SqsParseJobListener(SqsClient sqs, AwsProperties aws, WorkerProperties props, ParseJobProcessor processor) {
        this.sqs = sqs;
        this.aws = aws;
        this.props = props;
        this.processor = processor;
    }

    @Override
    public void start() {
        running = true;
        thread = Thread.ofVirtual().name("sqs-parse-jobs").start(this::loop);
        log.info("Listening for parse jobs on {}", aws.queueUrl());
    }

    @Override
    public void stop() {
        running = false;
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(5_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void loop() {
        while (running) {
            try {
                var response = sqs.receiveMessage(b -> b
                        .queueUrl(aws.queueUrl())
                        .maxNumberOfMessages(props.maxMessages())
                        .waitTimeSeconds(props.waitTimeSeconds())
                        .visibilityTimeout(props.visibilityTimeoutSeconds()));
                for (Message message : response.messages()) {
                    handle(message);
                }
            } catch (RuntimeException e) {
                if (!running) {
                    return;
                }
                log.warn("SQS receive failed, backing off", e);
                sleep(5_000);
            }
        }
    }

    private void handle(Message message) {
        UUID uploadId;
        try {
            uploadId = UUID.fromString(message.body().trim());
        } catch (IllegalArgumentException e) {
            log.warn("Dropping malformed message {}", message.messageId());
            delete(message);
            return;
        }
        boolean done;
        try {
            done = processor.process(uploadId);
        } catch (RuntimeException e) {
            log.error("Unexpected error for upload {}, will retry", uploadId, e);
            done = false;
        }
        if (done) {
            delete(message);
        }
    }

    private void delete(Message message) {
        sqs.deleteMessage(b -> b.queueUrl(aws.queueUrl()).receiptHandle(message.receiptHandle()));
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
