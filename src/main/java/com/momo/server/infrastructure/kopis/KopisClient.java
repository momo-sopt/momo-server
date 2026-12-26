package com.momo.server.infrastructure.kopis;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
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
    private final HttpClient http;
    private final String key;

    @Autowired
    public KopisClient(@Value("${KOPIS_API_KEY}") String apiKey) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                URLEncoder.encode(apiKey.strip(), StandardCharsets.UTF_8));
    }

    public List<KopisConcert> fetchMonth(YearMonth month) {
        List<KopisConcert> concerts = new ArrayList<>();
        for (String id : concertIds(month)) {
            List<Element> rows = request("/" + id, "");
            if (rows.isEmpty()) {
                continue;
            }
            Element row = rows.getFirst();
            if (!id.equals(text(row, "mt20id"))) {
                throw new IllegalStateException("KOPIS 상세 공연 ID 불일치");
            }
            String title = text(row, "prfnm");
            String venue = text(row, "fcltynm");
            var starts = KopisSchedule.starts(month, text(row, "prfpdfrom"), text(row, "prfpdto"),
                    text(row, "dtguidance"));
            if (title.isEmpty() || venue.isEmpty() || starts.isEmpty()) {
                log.debug("KOPIS 공연 정보 또는 회차 확인 필요 {}", id);
                continue;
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
                if (!id.matches("PF[0-9]+")) {
                    throw new IllegalStateException("KOPIS 공연 ID 형식 오류");
                }
                if (!text(row, "area").isEmpty()) {
                    ids.add(id);
                }
            }
            if (rows.size() < PAGE_SIZE) {
                return ids;
            }
        }
        throw new IllegalStateException("KOPIS 페이지 범위 초과");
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
            var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("KOPIS HTTP " + response.statusCode());
            }
            return parse(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("KOPIS 동기화 중단");
        } catch (IOException | SAXException | ParserConfigurationException e) {
            // 요청 주소와 원문에는 인증키가 포함될 수 있다.
            throw new IllegalStateException("KOPIS 응답 처리 실패 (" + e.getClass().getSimpleName() + ")");
        }
    }

    private static List<Element> parse(byte[] body) throws ParserConfigurationException, IOException, SAXException {
        var factory = DocumentBuilderFactory.newDefaultInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        var builder = factory.newDocumentBuilder();
        builder.setErrorHandler(new DefaultHandler());
        Element root = builder.parse(new ByteArrayInputStream(body)).getDocumentElement();
        if (!root.getTagName().equals("dbs")) {
            throw new IllegalStateException("KOPIS XML 형식 오류");
        }
        String code = text(root, "returncode");
        if (code.equals("04")) {
            return List.of();
        }
        if (!code.isEmpty() && !code.equals("00")) {
            throw new IllegalStateException(code.equals("02") ? "KOPIS 인증키 오류" : "KOPIS 요청 오류");
        }
        NodeList nodes = root.getElementsByTagName("db");
        List<Element> rows = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            rows.add((Element) nodes.item(i));
        }
        return rows;
    }

    private static String text(Element element, String name) {
        var node = element.getElementsByTagName(name).item(0);
        return node == null ? "" : node.getTextContent().strip();
    }

    @Override
    public void close() {
        http.close();
    }
}
