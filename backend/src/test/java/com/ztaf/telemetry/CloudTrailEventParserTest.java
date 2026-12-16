package com.ztaf.telemetry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ztaf.telemetry.TelemetryModels.ParsedTelemetryEvent;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CloudTrailEventParserTest {

    private final CloudTrailEventParser parser = new CloudTrailEventParser(new ObjectMapper());

    @Test
    void parsesEventBridgeWrappedCloudTrailEvent() {
        String payload = """
                {
                  "version": "0",
                  "source": "aws.iam",
                  "detail-type": "AWS API Call via CloudTrail",
                  "detail": {
                    "eventSource": "iam.amazonaws.com",
                    "eventName": "AttachUserPolicy",
                    "sourceIPAddress": "198.51.100.42",
                    "userIdentity": {
                      "arn": "arn:aws:iam::123456789012:user/dev-operator"
                    },
                    "requestParameters": {
                      "userName": "ztaf-demo-user",
                      "policyArn": "arn:aws:iam::aws:policy/AdministratorAccess"
                    }
                  }
                }
                """;

        ParsedTelemetryEvent event = parser.parse(payload);

        assertThat(event.eventSource()).isEqualTo("iam.amazonaws.com");
        assertThat(event.eventName()).isEqualTo("AttachUserPolicy");
        assertThat(event.actorArn()).isEqualTo("arn:aws:iam::123456789012:user/dev-operator");
        assertThat(event.targetArn()).isEqualTo("ztaf-demo-user");
        assertThat(event.sourceIp()).isEqualTo("198.51.100.42");
    }

    @Test
    void throwsOnInvalidJson() {
        assertThatThrownBy(() -> parser.parse("{not-json"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
