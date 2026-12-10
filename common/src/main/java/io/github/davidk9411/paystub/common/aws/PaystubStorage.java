package io.github.davidk9411.paystub.common.aws;

import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

/** Stores original PDFs in S3, always encrypted at rest. */
@Component
public class PaystubStorage {

    private final S3Client s3;
    private final AwsProperties props;

    public PaystubStorage(S3Client s3, AwsProperties props) {
        this.s3 = s3;
        this.props = props;
    }

    public void put(String key, byte[] pdf) {
        var request = PutObjectRequest.builder()
                .bucket(props.bucket())
                .key(key)
                .contentType("application/pdf");
        if (props.kmsKeyId() != null && !props.kmsKeyId().isBlank()) {
            request.serverSideEncryption(ServerSideEncryption.AWS_KMS).ssekmsKeyId(props.kmsKeyId());
        } else {
            request.serverSideEncryption(ServerSideEncryption.AES256);
        }
        s3.putObject(request.build(), RequestBody.fromBytes(pdf));
    }

    public byte[] get(String key) {
        return s3.getObjectAsBytes(b -> b.bucket(props.bucket()).key(key)).asByteArray();
    }

    public void delete(String key) {
        s3.deleteObject(b -> b.bucket(props.bucket()).key(key));
    }
}
