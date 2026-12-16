package com.ztaf.telemetry;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SqsTelemetryPollerServiceTest {

    @Mock
    private SqsClient sqsClient;

    @Mock
    private TelemetryIngestionService ingestionService;

    @Test
    void skipsPollingWhenQueueUrlIsBlank() {
        SqsTelemetryPollerService poller = new SqsTelemetryPollerService(sqsClient, ingestionService, "");
        poller.pollOnce();

        verify(sqsClient, never()).receiveMessage(any(ReceiveMessageRequest.class));
    }

    @Test
    void ingestsAndDeletesSqsMessage() {
        String queueUrl = "https://sqs.us-east-1.amazonaws.com/123456789012/ztaf-iam-events";
        SqsTelemetryPollerService poller = new SqsTelemetryPollerService(sqsClient, ingestionService, queueUrl);

        Message msg = Message.builder()
                .messageId("m-1")
                .receiptHandle("rh-1")
                .body("{\"detail\":{\"eventName\":\"CreateAccessKey\"}}")
                .build();

        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(msg).build());

        poller.pollOnce();

        verify(ingestionService).ingestRawJson(msg.body());
        verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
    }
}
