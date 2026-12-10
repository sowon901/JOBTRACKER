package com.jobtracker.dart.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.jobtracker.dart.dto.DartCorpCode;
import com.jobtracker.dart.exception.DartCorpCodeAmbiguousException;
import com.jobtracker.dart.exception.DartCorpCodeNotFoundException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/** OpenDART 고유번호 ZIP 파싱 동작을 검증한다. */
class DartCorpCodeServiceTest {

    @Test
    void parsesCorpCodeStockCodeAndCompanyNameFromZip() throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<result><list><corp_code>00126380</corp_code><corp_name>삼성전자</corp_name>"
                + "<stock_code>005930</stock_code></list><list><corp_code>99999999</corp_code>"
                + "<corp_name>비상장회사</corp_name><stock_code> </stock_code></list></result>";

        var corps = DartCorpCodeService.parseZip(zip(xml));

        assertEquals(2, corps.size());
        assertEquals(new DartCorpCode("00126380", "삼성전자", "005930"), corps.get(0));
        assertEquals("", corps.get(1).stockCode());
    }

    @Test
    void rejectsZipWithoutXml() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("readme.txt"));
            zip.write("no xml".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        org.junit.jupiter.api.Assertions.assertThrows(
                com.jobtracker.dart.exception.DartApiException.class,
                () -> DartCorpCodeService.parseZip(bytes.toByteArray()));
    }

    @Test
    void distinguishesMissingAndAmbiguousNames() {
        var corps = java.util.List.of(
                new DartCorpCode("00000001", "중복회사", ""),
                new DartCorpCode("00000002", "중복회사", ""));

        assertThrows(DartCorpCodeNotFoundException.class,
                () -> DartCorpCodeService.findByCompanyName(corps, "없는회사"));
        assertThrows(DartCorpCodeAmbiguousException.class,
                () -> DartCorpCodeService.findByCompanyName(corps, "중복회사"));
        assertEquals("00000001", DartCorpCodeService.findByCompanyName(
                java.util.List.of(corps.get(0)), " 중복회사 ").corpCode());
    }

    private static byte[] zip(String xml) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("CORPCODE.xml"));
            zip.write(xml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }
}
