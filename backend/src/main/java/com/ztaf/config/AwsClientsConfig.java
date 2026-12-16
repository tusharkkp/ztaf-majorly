package com.ztaf.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.iam.IamClient;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sts.StsClient;

/**
 * Configures AWS SDK v2 clients for IAM posture scanning, STS federation, and SQS telemetry.
 */
@Configuration
public class AwsClientsConfig {

    @Bean
    public AwsCredentialsProvider awsCredentialsProvider(
            @Value("${AWS_ACCESS_KEY_ID:}") String accessKeyId,
            @Value("${AWS_SECRET_ACCESS_KEY:}") String secretAccessKey) {
        if (isValidCredential(accessKeyId, "your_aws_access_key_id")
                && isValidCredential(secretAccessKey, "your_aws_secret_access_key")) {
            return StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(accessKeyId.trim(), secretAccessKey.trim())
            );
        }
        return DefaultCredentialsProvider.create();
    }

    @Bean
    public IamClient iamClient(AwsCredentialsProvider credentialsProvider) {
        return IamClient.builder()
                .region(Region.AWS_GLOBAL)
                .credentialsProvider(credentialsProvider)
                .build();
    }

    @Bean
    public StsClient stsClient(
            AwsCredentialsProvider credentialsProvider,
            @Value("${ztaf.aws.region:us-east-1}") String region) {
        return StsClient.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider)
                .build();
    }

    @Bean
    public SqsClient sqsClient(
            AwsCredentialsProvider credentialsProvider,
            @Value("${ztaf.aws.region:us-east-1}") String region) {
        return SqsClient.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider)
                .build();
    }

    private boolean isValidCredential(String value, String placeholder) {
        return value != null && !value.isBlank() && !placeholder.equals(value.trim());
    }
}
