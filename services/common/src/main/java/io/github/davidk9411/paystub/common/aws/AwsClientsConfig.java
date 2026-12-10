package io.github.davidk9411.paystub.common.aws;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;

import java.net.URI;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.sqs.SqsClient;

/**
 * Credentials come from the SDK default chain: env vars locally, EKS Pod Identity / IRSA in the
 * cluster. Never put access keys in application.yml.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AwsProperties.class)
public class AwsClientsConfig {

    @Bean(destroyMethod = "close")
    S3Client s3Client(AwsProperties props) {
        var builder = S3Client.builder().region(Region.of(props.region()));
        if (hasEndpoint(props)) {
            builder.endpointOverride(URI.create(props.endpoint())).forcePathStyle(true);
        }
        return builder.build();
    }

    @Bean(destroyMethod = "close")
    SqsClient sqsClient(AwsProperties props) {
        var builder = SqsClient.builder().region(Region.of(props.region()));
        if (hasEndpoint(props)) {
            builder.endpointOverride(URI.create(props.endpoint()));
        }
        return builder.build();
    }

    private static boolean hasEndpoint(AwsProperties props) {
        return props.endpoint() != null && !props.endpoint().isBlank();
    }
}
