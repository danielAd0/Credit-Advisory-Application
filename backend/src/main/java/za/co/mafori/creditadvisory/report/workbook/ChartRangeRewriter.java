package za.co.mafori.creditadvisory.report.workbook;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Moves the Dashboard charts' cell ranges after the Report has been rebuilt with
 * one row per consultant: in every chart part of the finished .xlsx, a range
 * listed in the plan ("Report!$G$112:$G$122") is replaced by where that data
 * now is. Any cached values next to a range are dropped, so Excel draws the
 * chart from the cells when the file is opened.
 *
 * <p>
 * Works on the file's bytes with java.util.zip, after Apache POI has written
 * it, so it does not depend on POI's chart classes.
 */
public final class ChartRangeRewriter {

    private static final Pattern CHART_PART = Pattern.compile("xl/charts/chart\\d+\\.xml");
    /** {@code <c:f>Report!$G$112:$G$122</c:f>}, with any namespace prefix. */
    private static final Pattern RANGE = Pattern.compile("<(\\w+:)?f>([^<]*)</(\\w+:)?f>");
    /** Cached chart values, with any prefix; dropped so nothing stale is shown. */
    private static final Pattern CACHE = Pattern.compile(
            "<(\\w+:)?(numCache|strCache)>.*?</(\\w+:)?(numCache|strCache)>", Pattern.DOTALL);

    private ChartRangeRewriter() {
    }

    public static byte[] rewrite(byte[] xlsx, Map<String, String> ranges) {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(xlsx));
                ByteArrayOutputStream bytes = new ByteArrayOutputStream(xlsx.length + 1024);
                ZipOutputStream out = new ZipOutputStream(bytes)) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                byte[] content = in.readAllBytes();
                if (CHART_PART.matcher(entry.getName()).matches()) {
                    content = rewriteChart(new String(content, StandardCharsets.UTF_8), ranges)
                            .getBytes(StandardCharsets.UTF_8);
                }
                out.putNextEntry(new ZipEntry(entry.getName()));
                out.write(content);
                out.closeEntry();
            }
            out.finish();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("The workbook could not be finished", e);
        }
    }

    static String rewriteChart(String xml, Map<String, String> ranges) {
        Matcher m = RANGE.matcher(xml);
        StringBuilder out = new StringBuilder(xml.length());
        while (m.find()) {
            String prefix = m.group(1) == null ? "" : m.group(1);
            String range = ranges.getOrDefault(m.group(2), m.group(2));
            m.appendReplacement(out, Matcher.quoteReplacement("<" + prefix + "f>" + range + "</" + prefix + "f>"));
        }
        m.appendTail(out);
        return CACHE.matcher(out.toString()).replaceAll("");
    }
}
