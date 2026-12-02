package za.co.mafori.creditadvisory.report.workbook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * The blank template the export fills in
 * (resources/export/weekly-register-template.xlsx) is really there: not empty,
 * opens as a workbook, and has the sheets the planner writes to. Without this
 * an empty or damaged file only shows up as a 500 on download.
 */
class WeeklyWorkbookTemplateTest {

    @Test
    void theTemplateOpensWithEverySheetTheExportFills() throws IOException {
        byte[] bytes;
        try (InputStream in = new ClassPathResource("export/weekly-register-template.xlsx").getInputStream()) {
            bytes = in.readAllBytes();
        }
        assertThat(bytes.length).as("template size in bytes (an empty file means it was not copied in)")
                .isGreaterThan(10_000);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            // Sheets and rows are Iterable, which makes assertThat(sheet) ambiguous: check for null instead.
            for (String sheet : WeeklyWorkbookPlanner.DAY_SHEETS) {
                assertThat(workbook.getSheet(sheet) != null).as(sheet + " sheet").isTrue();
                assertThat(workbook.getSheet(sheet).getRow(0) != null).as(sheet + " heading row").isTrue();
            }
            for (String sheet : new String[] { "Report", "Breakdown", "Dashboard" }) {
                assertThat(workbook.getSheet(sheet) != null).as(sheet + " sheet").isTrue();
            }
        }
    }
}
