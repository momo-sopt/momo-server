package com.momo.server.infrastructure.kopis;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodySubscribers;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

@Slf4j
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class KopisClient implements AutoCloseable {

    private static final String URL = "https://kopis.or.kr/openApi/restful/pblprfr";
    private static final int PAGE_SIZE = 100;
    static final int MAX_RESPONSE_BYTES = 1024 * 1024;
    private static final int MAX_FIELD_LENGTH = 2048;
    private static final int MAX_MONTHLY_CONCERTS = 5_000;
    private static final int MAX_MONTHLY_SHOWTIMES = 100_000;
    private final HttpClient http;
    private final String key;

    @Autowired
    public KopisClient(@Value("${KOPIS_API_KEY}") String apiKey) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                URLEncoder.encode(apiKey.strip(), StandardCharsets.UTF_8));
    }

    public List<KopisConcert> fetchMonth(YearMonth month) {
        List<KopisConcert> concerts = new ArrayList<>();
        int showtimes = 0;
        for (String id : concertIds(month)) {
            List<Element> rows = request("/" + id, "");
            if (rows.isEmpty()) {
                log.info("KOPIS {} 공연 {} 제외, 상세 정보 없음", month, id);
                continue;
            }
            Element row = rows.getFirst();
            if (!id.equals(text(row, "mt20id"))) {
                throw new KopisDataException("KOPIS 상세 공연 ID 불일치");
            }
            String title = text(row, "prfnm");
            String venue = text(row, "fcltynm");
            if (title.isEmpty() || venue.isEmpty()) {
                log.info("KOPIS {} 공연 {} 제외, {} 누락", month, id, title.isEmpty() ? "공연명" : "공연장");
                continue;
            }
            String guidance = text(row, "dtguidance");
            var starts = KopisSchedule.starts(month, text(row, "prfpdfrom"), text(row, "prfpdto"), guidance);
            if (starts.isEmpty()) {
                log.info("KOPIS {} 공연 {} 제외, {}", month, id,
                        guidance.contains("HOL") ? "공휴일(HOL) 일정" : "해당 월에 해석 가능한 회차 없음");
                continue;
            }
            showtimes += starts.size();
            if (showtimes > MAX_MONTHLY_SHOWTIMES) {
                throw new KopisDataException("KOPIS 월별 회차 수 초과");
            }
            String poster = text(row, "poster");
            concerts.add(new KopisConcert(id, title, venue, poster.isEmpty() ? null : poster,
                    starts, KopisSchedule.runtime(text(row, "prfruntime"))));
        }
        return concerts;
    }

    private Set<String> concertIds(YearMonth month) {
        String period = "&stdate=" + month.atDay(1).format(DateTimeFormatter.BASIC_ISO_DATE)
                + "&eddate=" + month.atEndOfMonth().format(DateTimeFormatter.BASIC_ISO_DATE);
        Set<String> ids = new LinkedHashSet<>();
        for (int page = 1; page <= 999; page++) {
            List<Element> rows = request("", period + "&shcate=CCCD&rows=" + PAGE_SIZE + "&cpage=" + page);
            for (Element row : rows) {
                String id = text(row, "mt20id");
                // source_key의 200자에는 KOPIS: 접두사와 PF가 포함된다.
                if (!id.matches("PF[0-9]{1,192}")) {
                    throw new KopisDataException("KOPIS 공연 ID 형식 오류");
                }
                if (text(row, "area").isEmpty()) {
                    log.info("KOPIS {} 공연 {} 제외, 지역 누락", month, id);
                    continue;
                }
                ids.add(id);
                if (ids.size() > MAX_MONTHLY_CONCERTS) {
                    throw new KopisDataException("KOPIS 월별 공연 수 초과");
                }
            }
            if (rows.size() < PAGE_SIZE) {
                return ids;
            }
        }
        throw new KopisDataException("KOPIS 페이지 범위 초과");
    }

    private List<Element> request(String path, String query) {
        if (key.isBlank()) {
            throw new IllegalStateException("KOPIS 인증키 누락");
        }
        try {
            // 동일 IP에서 초당 20회 호출 시 차단되므로 목록과 상세 모두 간격을 둔다.
            Thread.sleep(100);
            HttpRequest request = HttpRequest.newBuilder(URI.create(URL + path + "?service=" + key + query))
                    .timeout(Duration.ofSeconds(10)).GET().build();
            return parse(receive(request), path.isEmpty() ? PAGE_SIZE : 1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("KOPIS 동기화 중단");
        } catch (IOException | SAXException e) {
            throw new KopisDataException("KOPIS XML 해석 실패");
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("KOPIS XML 파서 설정 오류");
        }
    }

    byte[] receive(HttpRequest request) throws InterruptedException {
        var pending = http.sendAsync(request, info -> limitedBody());
        try {
            // Java 21의 요청 타임아웃은 헤더 이후 본문 수신을 보장하지 않는다.
            var response = pending.get(request.timeout().orElseThrow().toMillis(), TimeUnit.MILLISECONDS);
            if (response.statusCode() != 200) {
                throw new IllegalStateException("KOPIS HTTP " + response.statusCode());
            }
            return response.body();
        } catch (InterruptedException e) {
            pending.cancel(true);
            throw e;
        } catch (TimeoutException e) {
            pending.cancel(true);
            throw new IllegalStateException("KOPIS 응답 시간 초과");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof KopisDataException invalid) {
                throw invalid;
            }
            // 요청 주소와 원문에는 인증키가 포함될 수 있다.
            throw new IllegalStateException(e.getCause() instanceof HttpTimeoutException
                    ? "KOPIS 응답 시간 초과" : "KOPIS 통신 실패");
        }
    }

    private static HttpResponse.BodySubscriber<byte[]> limitedBody() {
        var body = new ByteArrayOutputStream();
        var chunks = BodySubscribers.ofByteArrayConsumer(chunk -> chunk.ifPresent(bytes -> {
            if (bytes.length > MAX_RESPONSE_BYTES - body.size()) {
                throw new KopisDataException("KOPIS 응답 크기 초과");
            }
            body.writeBytes(bytes);
        }));
        return BodySubscribers.mapping(chunks, ignored -> body.toByteArray());
    }

    private static List<Element> parse(byte[] body, int maxRows)
            throws ParserConfigurationException, IOException, SAXException {
        var factory = DocumentBuilderFactory.newDefaultInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        var builder = factory.newDocumentBuilder();
        builder.setErrorHandler(new DefaultHandler());
        Element root = builder.parse(new ByteArrayInputStream(body)).getDocumentElement();
        if (!root.getTagName().equals("dbs")) {
            throw new KopisDataException("KOPIS XML 형식 오류");
        }
        String code = text(root, "returncode");
        if (code.equals("04")) {
            return List.of();
        }
        if (!code.isEmpty() && !code.equals("00")) {
            throw new IllegalStateException(code.equals("02") ? "KOPIS 인증키 오류" : "KOPIS 요청 오류");
        }
        NodeList nodes = root.getElementsByTagName("db");
        if (nodes.getLength() > maxRows) {
            throw new KopisDataException("KOPIS 응답 건수 초과");
        }
        List<Element> rows = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            rows.add((Element) nodes.item(i));
        }
        return rows;
    }

    private static String text(Element element, String name) {
        var node = element.getElementsByTagName(name).item(0);
        String value = node == null ? "" : node.getTextContent().strip();
        if (value.length() > MAX_FIELD_LENGTH) {
            throw new KopisDataException("KOPIS 필드 길이 초과 (" + name + ")");
        }
        return value;
    }

    @Override
    public void close() {
        http.close();
    }
}
