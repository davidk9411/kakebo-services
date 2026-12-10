package io.github.davidk9411.paystub.common.aws;

import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.util.UUID;

/** The message body is just the upload id. The worker loads everything else from the DB. */
@Component
public class ParseJobQueue {

    private final SqsClient sqs;
    private final AwsProperties props;

    public ParseJobQueue(SqsClient sqs, AwsProperties props) {
        this.sqs = sqs;
        this.props = props;
    }

    public void enqueue(UUID uploadId) {
        sqs.sendMessage(b -> b.queueUrl(props.queueUrl()).messageBody(uploadId.toString()));
    }
}
