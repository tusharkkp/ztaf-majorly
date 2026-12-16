package com.ztaf.federation;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import software.amazon.awssdk.services.sts.model.Credentials;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AwsFederationUrlBuilderTest {

    @Test
    void exchangesStsCredentialsForSigninTokenAndBuildsConsoleUrl() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(startsWith("https://signin.aws.amazon.com/federation?Action=getSigninToken&SessionDuration=900&Session=")))
                .andRespond(withSuccess("{\"SigninToken\":\"tok-abc-123\"}", MediaType.APPLICATION_JSON));

        AwsFederationUrlBuilder urlBuilder = new AwsFederationUrlBuilder(
                builder,
                new ObjectMapper(),
                "https://signin.aws.amazon.com/federation",
                "https://console.aws.amazon.com/",
                "ztaf-zero-trust-broker"
        );

        Credentials creds = Credentials.builder()
                .accessKeyId("ASIAEXAMPLE")
                .secretAccessKey("secret-key")
                .sessionToken("session-token")
                .expiration(Instant.now().plusSeconds(900))
                .build();

        String loginUrl = urlBuilder.buildConsoleUrl(creds, 900);

        server.verify();
        assertThat(loginUrl)
                .startsWith("https://signin.aws.amazon.com/federation?Action=login")
                .contains("Issuer=ztaf-zero-trust-broker")
                .contains("Destination=https%3A%2F%2Fconsole.aws.amazon.com%2F")
                .contains("SigninToken=tok-abc-123");
    }
}
