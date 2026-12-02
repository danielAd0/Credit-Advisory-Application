package za.co.mafori.creditadvisory.report.workbook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

class ChartRangeRewriterTest {

    private static final String CHART = "<c:chartSpace xmlns:c=\"x\"><c:ser><c:cat><c:strRef>"
            + "<c:f>Report!$G$112:$G$122</c:f><c:strCache><c:pt><c:v>OLD NAME</c:v></c:pt></c:strCache>"
            + "</c:strRef></c:cat><c:val><c:numRef><c:f>Report!$D$3:$D$9</c:f>"
            + "<c:numCache><c:pt><c:v>1</c:v></c:pt></c:numCache></c:numRef></c:val></c:ser></c:chartSpace>";

    private static byte[] zip(Map<String, String> parts) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> part : parts.entrySet()) {
                out.putNextEntry(new ZipEntry(part.getKey()));
                out.write(part.getValue().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static Map<String, String> unzip(byte[] content) throws IOException {
        Map<String, String> parts = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                parts.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return parts;
    }

    @Test
    void aListedRangeMovesAndItsCachedValuesGo() throws IOException {
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("[Content_Types].xml", "<Types/>");
        parts.put("xl/charts/chart1.xml", CHART);
        parts.put("xl/worksheets/sheet1.xml", "<c:f>Report!$G$112:$G$122</c:f>");

        Map<String, String> out = unzip(ChartRangeRewriter.rewrite(zip(parts),
                Map.of("Report!$G$112:$G$122", "Report!$G$126:$G$138")));

        String chart = out.get("xl/charts/chart1.xml");
        assertThat(chart.contains("<c:f>Report!$G$126:$G$138</c:f>")).isEqualTo(true);
        assertThat(chart.contains("<c:f>Report!$D$3:$D$9</c:f>")).as("not listed: unchanged").isEqualTo(true);
        assertThat(chart.contains("OLD NAME") || chart.contains("Cache")).as("no cached values").isEqualTo(false);
        // Only chart parts are touched, and nothing is lost or reordered.
        assertThat(out.get("xl/worksheets/sheet1.xml")).isEqualTo("<c:f>Report!$G$112:$G$122</c:f>");
        assertThat(String.join(",", out.keySet()))
                .isEqualTo("[Content_Types].xml,xl/charts/chart1.xml,xl/worksheets/sheet1.xml");
    }

    @Test
    void anyNamespacePrefixWorks() {
        String xml = "<f>Report!$H$111</f><cx:f>Report!$H$111</cx:f>";
        assertThat(ChartRangeRewriter.rewriteChart(xml, Map.of("Report!$H$111", "Report!$H$125")))
                .isEqualTo("<f>Report!$H$125</f><cx:f>Report!$H$125</cx:f>");
    }
}
