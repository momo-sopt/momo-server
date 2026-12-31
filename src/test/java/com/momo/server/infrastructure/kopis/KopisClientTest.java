package com.momo.server.infrastructure.kopis;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KopisClientTest {

    private static final YearMonth JANUARY = YearMonth.of(2027, 1);
    private final HttpClient http = mock(HttpClient.class);
    private final KopisClient client = new KopisClient(http, "example");

    @Test
    void fetchesAllPagesAndRequestsEachDomesticConcertOnce() {
        String item = "<db><mt20id>PF123</mt20id><area>서울특별시</area></db>";
        when(http.<byte[]>sendAsync(any(), any()))
                .thenAnswer(call -> xml("<dbs>" + item.repeat(99) + "<db><mt20id>PF456</mt20id></db></dbs>"))
                .thenAnswer(call -> xml("<dbs><db><mt20id>PF123</mt20id></db><db><mt20id>PF456</mt20id></db></dbs>"))
                .thenAnswer(call -> xml("""
                        <dbs><db>
                          <mt20id>PF123</mt20id><prfnm>A &amp; B</prfnm><fcltynm>공연장</fcltynm>
                          <prfpdfrom>2027.01.01</prfpdfrom><prfpdto>2027.01.01</prfpdto>
                          <dtguidance>금요일(19:00)</dtguidance><prfruntime>1시간 30분</prfruntime>
                        </db></dbs>
                        """));

        var result = client.fetchMonth(JANUARY);

        assertThat(result.excludedByReason()).hasSize(1).containsEntry("지역 누락", 1);
        assertThat(result.concerts()).singleElement().satisfies(concert -> {
            assertThat(concert.title()).isEqualTo("A & B");
            assertThat(concert.posterUrl()).isNull();
            assertThat(concert.starts()).containsExactly(Instant.parse("2027-01-01T10:00:00Z"));
            assertThat(concert.runtime()).isEqualTo(Duration.ofMinutes(90));
        });
        var requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(3)).sendAsync(requests.capture(), any());
        var calls = requests.getAllValues();
        assertThat(calls.getFirst().uri().toString())
                .startsWith("https://kopis.or.kr/openApi/restful/pblprfr?")
                .contains("service=example", "stdate=20270101", "eddate=20270131", "shcate=CCCD", "rows=100", "cpage=1");
        assertThat(calls.get(1).uri().getQuery()).contains("cpage=2");
        assertThat(calls.getLast().uri().getPath()).endsWith("/PF123");
    }

    @ParameterizedTest
    @ValueSource(strings = {"<dbs/>", "<dbs><db><returncode>04</returncode></db></dbs>"})
    void handlesEmptyResponses(String body) {
        when(http.<byte[]>sendAsync(any(), any())).thenAnswer(call -> xml(body));
        var result = client.fetchMonth(JANUARY);
        assertThat(result.concerts()).isEmpty();
        assertThat(result.excludedCount()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<dbs><db><returncode>02</returncode><errmsg>example</errmsg></db></dbs>",
            "<html/>", "<dbs>", "<!DOCTYPE dbs [<!ENTITY value 'example'>]><dbs>&value;</dbs>"
    })
    void rejectsProviderErrorsAndInvalidXml(String body) {
        when(http.<byte[]>sendAsync(any(), any())).thenAnswer(call -> xml(body));
        assertThatThrownBy(() -> client.fetchMonth(JANUARY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("example").hasNoCause();
        verify(http).sendAsync(any(), any());
    }

    @Test
    void retriesOnlyTheTimedOutDetailRequest() {
        when(http.<byte[]>sendAsync(any(), any()))
                .thenAnswer(call -> xml("<dbs><db><mt20id>PF1</mt20id><area>서울</area></db></dbs>"))
                .thenReturn(CompletableFuture.failedFuture(new HttpTimeoutException("service=example")))
                .thenAnswer(call -> xml("<dbs/>"));

        var result = client.fetchMonth(JANUARY);

        assertThat(result.excludedByReason()).containsEntry("상세 정보 없음", 1);
        var requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(3)).sendAsync(requests.capture(), any());
        var calls = requests.getAllValues();
        assertThat(calls.get(1).uri().getPath()).endsWith("/PF1");
        assertThat(calls.getLast().uri()).isEqualTo(calls.get(1).uri());
    }

    @Test
    void removesRequestSecretsFromTransportErrors() {
        when(http.sendAsync(any(), any())).thenReturn(CompletableFuture.failedFuture(new IOException("service=example")));
        assertThatThrownBy(() -> client.fetchMonth(JANUARY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("example").hasNoCause();
        verify(http, times(2)).sendAsync(any(), any());
    }

    @Test
    void rejectsMismatchedDetailsAsAMonthlyDataError() {
        when(http.<byte[]>sendAsync(any(), any()))
                .thenAnswer(call -> xml("<dbs><db><mt20id>PF1</mt20id><area>서울</area></db></dbs>"))
                .thenAnswer(call -> xml("<dbs><db><mt20id>PF2</mt20id></db></dbs>"));

        assertThatThrownBy(() -> client.fetchMonth(JANUARY))
                .isInstanceOf(KopisDataException.class).hasMessageContaining("ID 불일치");
    }

    @Test
    void rejectsMoreRowsThanRequested() {
        String item = "<db><mt20id>PF1</mt20id><area>서울</area></db>";
        when(http.<byte[]>sendAsync(any(), any())).thenAnswer(call -> xml("<dbs>" + item.repeat(101) + "</dbs>"));

        assertThatThrownBy(() -> client.fetchMonth(JANUARY))
                .isInstanceOf(KopisDataException.class).hasMessageContaining("응답 건수 초과");
    }

    @Test
    void rejectsOversizedFieldsBeforeAccumulatingConcerts() {
        String area = "가".repeat(2049);
        when(http.<byte[]>sendAsync(any(), any()))
                .thenAnswer(call -> xml("<dbs><db><mt20id>PF1</mt20id><area>" + area + "</area></db></dbs>"));

        assertThatThrownBy(() -> client.fetchMonth(JANUARY))
                .isInstanceOf(KopisDataException.class).hasMessageContaining("필드 길이 초과");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void logsSkippedHolidayConcertWithoutRawGuidance(CapturedOutput output) {
        when(http.<byte[]>sendAsync(any(), any()))
                .thenAnswer(call -> xml("<dbs><db><mt20id>PF1</mt20id><area>서울</area></db></dbs>"))
                .thenAnswer(call -> xml("""
                        <dbs><db><mt20id>PF1</mt20id><prfnm>공연</prfnm><fcltynm>공연장</fcltynm>
                          <prfpdfrom>2027.01.01</prfpdfrom><prfpdto>2027.01.01</prfpdto>
                          <dtguidance>금요일(19:00), HOL(example)</dtguidance></db></dbs>
                        """));

        var result = client.fetchMonth(JANUARY);
        assertThat(result.concerts()).isEmpty();
        assertThat(result.excludedByReason()).containsEntry("공휴일(HOL) 일정", 1);
        assertThat(output.getAll()).contains("2027-01", "PF1", "HOL").doesNotContain("example");
    }

    @Test
    void countsOneReasonPerExcludedConcertAndResetsForNextMonth() {
        String items = "<db><mt20id>PF1</mt20id><area>서울</area></db>";
        when(http.<byte[]>sendAsync(any(), any()))
                .thenAnswer(call -> xml("<dbs>" + items + items.replace("PF1", "PF2")
                        + items.replace("PF1", "PF3") + items.replace("PF1", "PF4")
                        + items.replace("PF1", "PF5") + "</dbs>"))
                .thenAnswer(call -> xml("<dbs/>"))
                .thenAnswer(call -> xml("<dbs/>"))
                .thenAnswer(call -> xml("<dbs><db><mt20id>PF3</mt20id></db></dbs>"))
                .thenAnswer(call -> xml("<dbs><db><mt20id>PF4</mt20id><prfnm>공연</prfnm></db></dbs>"))
                .thenAnswer(call -> xml("""
                        <dbs><db><mt20id>PF5</mt20id><prfnm>공연</prfnm><fcltynm>공연장</fcltynm></db></dbs>
                        """))
                .thenAnswer(call -> xml("<dbs/>"));

        var result = client.fetchMonth(JANUARY);

        assertThat(result.excludedCount()).isEqualTo(5);
        assertThat(result.excludedByReason()).containsEntry("상세 정보 없음", 2)
                .containsEntry("공연명 누락", 1).containsEntry("공연장 누락", 1)
                .containsEntry("해당 월에 해석 가능한 회차 없음", 1);
        assertThat(client.fetchMonth(JANUARY.plusMonths(1)).excludedByReason()).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private CompletableFuture<HttpResponse<byte[]>> xml(String xml) {
        HttpResponse<byte[]> response = mock(HttpResponse.class);
        when(response.body()).thenReturn(xml.getBytes(StandardCharsets.UTF_8));
        return CompletableFuture.completedFuture(response);
    }
}
