package com.dineaura.restaurant;

import com.dineaura.common.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BankAccountLookupTest {
    private final HttpClient http = mock(HttpClient.class);
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void returnsNameAndReusesCassoToken() {
        respond("https://openapi.casso.vn/oauth/token", "{\"access_token\":\"fixture\",\"expires_in\":900}");
        respond("https://openapi.casso.vn/paykit/v1/lookup", "{\"code\":\"00\",\"data\":{\"accountName\":\"NGUYEN VAN A\"}}");
        var service = new BankAccountLookup(http, json, "test-app", "test-credential");

        assertThat(service.lookup("970436", "00123456")).isEqualTo("NGUYEN VAN A");
        assertThat(service.lookup("970436", "00123457")).isEqualTo("NGUYEN VAN A");

        var requests = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(3)).sendAsync(requests.capture(), anyHandler());
        assertThat(requests.getAllValues().stream().map(request -> request.uri().getPath()))
                .containsExactly("/oauth/token", "/paykit/v1/lookup", "/paykit/v1/lookup");
        assertThat(requests.getAllValues().get(1).headers().firstValue("Authorization")).contains("Bearer fixture");
    }

    @Test
    void handlesMissingCredentialsAndUnknownAccount() {
        var disabled = new BankAccountLookup(http, json, "", "");
        assertThatThrownBy(() -> disabled.lookup("970436", "00123456"))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getErrorCode())
                        .isEqualTo("BANK_LOOKUP_NOT_CONFIGURED"));
        verifyNoInteractions(http);

        respond("https://openapi.casso.vn/oauth/token", "{\"access_token\":\"fixture\"}");
        respond("https://openapi.casso.vn/paykit/v1/lookup", "{\"code\":\"42\",\"data\":null}");
        var service = new BankAccountLookup(http, json, "test-app", "test-credential");
        assertThatThrownBy(() -> service.lookup("970436", "00123456"))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getErrorCode())
                        .isEqualTo("BANK_ACCOUNT_NOT_FOUND"));
    }

    @SuppressWarnings("unchecked")
    private void respond(String url, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(body);
        when(http.sendAsync(org.mockito.ArgumentMatchers.argThat(request -> request != null
                && request.uri().toString().equals(url)), anyHandler())).thenReturn(CompletableFuture.completedFuture(response));
    }

    private static HttpResponse.BodyHandler<String> anyHandler() {
        return any();
    }
}
