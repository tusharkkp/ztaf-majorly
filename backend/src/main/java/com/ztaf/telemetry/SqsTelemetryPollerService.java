package com.ztaf.telemetry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;

import java.util.List;

/**
 * Polls the Terraform-provisioned SQS queue for EventBridge CloudTrail IAM/STS events.
 */
@Service
public class SqsTelemetryPollerService {

    private static final Logger log = LoggerFactory.getLogger(SqsTelemetryPollerService.class);

    private final SqsClient sqsClient;
    private final TelemetryIngestionService ingestionService;
    private final String queueUrl;

    public SqsTelemetryPollerService(
            SqsClient sqsClient,
            TelemetryIngestionService ingestionService,
            @Value("${ztaf.aws.sqs-queue-url:}") String queueUrl) {
        this.sqsClient = sqsClient;
        this.ingestionService = ingestionService;
        this.queueUrl = queueUrl;
    }

    @Scheduled(fixedDelayString = "${ztaf.aws.sqs-poll-interval-ms:10000}")
    public void pollOnce() {
        if (queueUrl == null || queueUrl.isBlank()) {
            return;
        }
        try {
            List<Message> messages = sqsClient.receiveMessage(
                    ReceiveMessageRequest.builder()
                            .queueUrl(queueUrl)
                            .maxNumberOfMessages(10)
                            .waitTimeSeconds(5)
                            .build()
            ).messages();

            for (Message message : messages) {
                try {
                    ingestionService.ingestRawJson(message.body());
                    sqsClient.deleteMessage(DeleteMessageRequest.builder()
                            .queueUrl(queueUrl)
                            .receiptHandle(message.receiptHandle())
                            .build());
                } catch (Exception ex) {
                    log.warn("Failed to process SQS telemetry message {}: {}", message.messageId(), ex.getMessage());
                }
            }
        } catch (Exception ex) {
            log.warn("SQS telemetry polling error: {}", ex.getMessage());
        }
    }
}
