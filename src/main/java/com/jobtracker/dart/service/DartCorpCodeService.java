package com.jobtracker.dart.service;

import com.jobtracker.dart.dto.DartCorpCode;
import com.jobtracker.dart.exception.DartApiException;
import com.jobtracker.dart.exception.DartCorpCodeAmbiguousException;
import com.jobtracker.dart.exception.DartCorpCodeNotFoundException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** OpenDART 고유번호 ZIP 파일을 조회하고 기업명으로 기업 코드를 검색한다. */
@Service
public class DartCorpCodeService {

    private static final Logger logger = LoggerFactory.getLogger(DartCorpCodeService.class);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);
    private static final Duration CORP_CODE_CACHE_TTL = Duration.ofHours(24);

    private final String apiKey;
    private final String baseUrl;
    private final HttpClient httpClient;
    private final DartCorpCodeCache corpCodeCache;

    /** OpenDART 설정과 HTTP 클라이언트를 초기화한다.
     * @param apiKey OpenDART 인증키
     * @param baseUrl OpenDART API 기본 URL
     */
    public DartCorpCodeService(
            @Value("${dart.api.key}") String apiKey,
            @Value("${dart.api.base-url}") String baseUrl) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("DART_API_KEY 환경변수를 설정해야 합니다.");
        }
        this.apiKey = apiKey;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(REQUEST_TIMEOUT)
                .build();
        this.corpCodeCache = new DartCorpCodeCache(
                this::downloadCorpCodes, Clock.systemUTC(), CORP_CODE_CACHE_TTL);
    }

    /** ZIP 응답에서 기업 목록을 읽고, 기업명과 정확히 일치하는 기업을 반환한다.
     * @param companyName 검색할 기업명
     * @return 기업 고유번호, 기업명, 종목코드
     * @throws DartCorpCodeNotFoundException 검색 결과가 없는 경우
     * @throws DartCorpCodeAmbiguousException 같은 이름이 여러 개인 경우
     */
    public DartCorpCode findByCompanyName(String companyName) {
        return findByCompanyName(corpCodeCache.get(), companyName);
    }

    static DartCorpCode findByCompanyName(List<DartCorpCode> corps, String companyName) {
        String normalizedName = normalizeName(companyName);
        if (normalizedName.isEmpty()) {
            throw new IllegalArgumentException("기업명은 비어 있을 수 없습니다.");
        }
        List<DartCorpCode> matches = corps.stream()
                .filter(corp -> normalizeName(corp.corpName()).equalsIgnoreCase(normalizedName))
                .toList();
        if (matches.isEmpty()) {
            throw new DartCorpCodeNotFoundException(companyName);
        }
        if (matches.size() > 1) {
            throw new DartCorpCodeAmbiguousException(companyName);
        }
        return matches.get(0);
    }

    /** OpenDART 고유번호 ZIP 파일 전체를 내려받아 파싱한다.
     * @return ZIP 안 XML의 기업 목록
     */
    List<DartCorpCode> downloadCorpCodes() {
        String uri = baseUrl + "/corpCode.xml?crtfc_key="
                + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(uri))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new DartApiException("OpenDART 고유번호 요청이 실패했습니다. HTTP " + response.statusCode());
            }
            List<DartCorpCode> corps = parseZip(response.body());
            if (corps.isEmpty()) {
                throw new DartApiException("OpenDART 고유번호 응답에 기업 정보가 없습니다.");
            }
            return corps;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new DartApiException("OpenDART 고유번호 요청이 중단되었습니다.", exception);
        } catch (IOException exception) {
            logger.warn("OpenDART 고유번호 파일을 가져오지 못했습니다: {}", exception.getMessage());
            throw new DartApiException("OpenDART 고유번호 파일을 가져오지 못했습니다.", exception);
        }
    }

    /** ZIP 내부 XML을 안전한 설정의 DOM 파서로 변환한다.
     * @param zipBytes ZIP 바이너리 응답
     * @return 파싱된 기업 목록
     */
    static List<DartCorpCode> parseZip(byte[] zipBytes) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".xml")) {
                    ByteArrayOutputStream xmlBytes = new ByteArrayOutputStream();
                    zip.transferTo(xmlBytes);
                    return parseXml(xmlBytes.toByteArray());
                }
            }
            throw new DartApiException("OpenDART ZIP 응답에 XML 파일이 없습니다.");
        } catch (IOException exception) {
            throw new DartApiException("OpenDART ZIP 응답을 읽을 수 없습니다.", exception);
        }
    }

    private static List<DartCorpCode> parseXml(byte[] xmlBytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
            NodeList elements = document.getElementsByTagName("list");
            List<DartCorpCode> corps = new ArrayList<>(elements.getLength());
            for (int index = 0; index < elements.getLength(); index++) {
                Element element = (Element) elements.item(index);
                String corpCode = text(element, "corp_code");
                String corpName = text(element, "corp_name");
                String stockCode = text(element, "stock_code");
                if (!corpCode.isBlank() && !corpName.isBlank()) {
                    corps.add(new DartCorpCode(corpCode, corpName, stockCode));
                }
            }
            return List.copyOf(corps);
        } catch (Exception exception) {
            throw new DartApiException("OpenDART XML 응답을 파싱할 수 없습니다.", exception);
        }
    }

    private static String text(Element element, String tagName) {
        NodeList nodes = element.getElementsByTagName(tagName);
        return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent().trim();
    }

    private static String normalizeName(String name) {
        return name == null ? "" : name.replaceAll("\\s+", " ").trim();
    }
}
