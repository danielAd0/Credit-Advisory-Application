package za.co.mafori.creditadvisory.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import za.co.mafori.creditadvisory.imports.support.FakeWeeklyRegisterWorkbook;
import za.co.mafori.creditadvisory.support.ApiClient;
import za.co.mafori.creditadvisory.support.ApiTestBase;
import za.co.mafori.creditadvisory.user.RoleName;

/**
 * The week as an Excel workbook in the business's layout
 * (docs/weekly-workbook-export-design.md): the fake week is imported, then
 * downloaded, opened and checked. Fake data only.
 */
class WeeklyWorkbookExportApiTest extends ApiTestBase {

    private static final String FILE_NAME = "Credit Advisory Online Dashboard (14 - 18 Sept 2026).xlsx";
    private static final String WORKBOOK = "/api/reports/weeks/2026-09-14/workbook.xlsx";

    private ApiClient admin;

    @BeforeEach
    void importTheFakeWeek() {
        createConsultant("C001", "Test Consultant One");
        createConsultant("C002", "TEST CONSULTANT TWO");
        createConsultant("C003", "TEST CONSULTANT THREE");
        createConsultant("C004", "TEST CONSULTANT FOUR");
        createConsultant("C005", "TESTLABEL");
        admin = signIn(ADMIN_EMAIL);

        ApiClient.Response preview = admin.upload("/api/imports/weekly-register/preview", FILE_NAME,
                FakeWeeklyRegisterWorkbook.build());
        assertThat(preview.status()).as(preview.body()).isEqualTo(201);
        long id = preview.number("$.id");
        assertThat(confirmConsultants(admin, id).status()).isEqualTo(200);
        ApiClient.Response confirm = admin.post("/api/imports/" + id + "/confirm",
                "{\"fileDigest\":\"%s\"}".formatted(admin.get("/api/imports/" + id).text("$.fileDigest")));
        assertThat(confirm.status()).as(confirm.body()).isEqualTo(200);
    }

    private long exports() {
        return jdbc.queryForObject(
                "select count(*) from audit_logs where action = 'WEEKLY_WORKBOOK_EXPORTED'", Long.class);
    }

    private static XSSFWorkbook open(byte[] content) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(content));
    }

    private static String part(byte[] xlsx, String name) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (entry.getName().equals(name)) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        return null;
    }

    @Test
    void theAdminDownloadsTheWeekInTheBusinessLayout() throws IOException {
        confirmPassword(admin);
        ApiClient.Download file = admin.download(WORKBOOK);

        assertThat(file.status()).isEqualTo(200);
        assertThat(file.header("Content-Type"))
                .startsWith("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        assertThat(URLDecoder.decode(file.header("Content-Disposition"), StandardCharsets.UTF_8))
                .startsWith("attachment").contains("Credit Advisory Online Dashboard (14 - 18 Sep 2026).xlsx");
        assertThat(file.header("Cache-Control")).contains("no-store");

        try (XSSFWorkbook workbook = open(file.body())) {
            List<String> sheets = new ArrayList<>();
            workbook.forEach(sheet -> sheets.add(sheet.getSheetName()));
            assertThat(sheets).containsSubsequence("Monday", "Tuesday", "Wednsday", "Thursday", "Friday",
                    "Report", "Breakdown", "Dashboard").contains("Saturday", "Sunday").hasSize(20);

            // One row per sale under the template's own headings.
            XSSFSheet monday = workbook.getSheet("Monday");
            assertThat(monday.getRow(0).getCell(0).getStringCellValue()).isEqualTo("DATE");
            assertThat(monday.getLastRowNum()).isEqualTo(FakeWeeklyRegisterWorkbook.ROWS[0]);
            assertThat(workbook.getSheet("Tuesday").getLastRowNum()).isEqualTo(FakeWeeklyRegisterWorkbook.ROWS[1]);

            // The full ID number, as text, so a leading zero is kept.
            List<String> ids = new ArrayList<>();
            for (int r = 1; r <= monday.getLastRowNum(); r++) {
                assertThat(monday.getRow(r).getCell(3).getCellType()).isEqualTo(CellType.STRING);
                ids.add(monday.getRow(r).getCell(3).getStringCellValue());
            }
            assertThat(ids).contains(FakeWeeklyRegisterWorkbook.row(0, 0).idNumber())
                    .allMatch(id -> id.matches("\\d{13}"));

            // Report and Breakdown: rebuilt with formulas over the day sheets.
            XSSFSheet report = workbook.getSheet("Report");
            assertThat(report.getRow(1).getCell(2).getStringCellValue()).isEqualTo("BANKED");
            assertThat(report.getRow(11).getCell(1).getStringCellValue()).isEqualTo("Groceries");
            assertThat(report.getRow(13).getCell(2).getCellFormula()).startsWith("SUMIF(Monday!AB:AB,$B14,");
            assertThat(workbook.getSheet("Breakdown").getRow(0).getCell(0).getStringCellValue()).isEqualTo("COMBO");

            // Excel calculates on opening; POI can too. The week's quotation total must
            // be the Reports page's own figure.
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            double quotation = evaluator.evaluate(report.getRow(9).getCell(4)).getNumberValue();
            BigDecimal screen = new BigDecimal(
                    String.valueOf(admin.get("/api/reports/weeks/2026-09-14/summary").value("$.week.quotationTotal")));
            assertThat(quotation).isCloseTo(screen.doubleValue(), org.assertj.core.data.Offset.offset(0.005));
        }

        // The Dashboard's consultant charts point at the rebuilt rows, without stale cached values.
        String chart = part(file.body(), "xl/charts/chart1.xml");
        assertThat(chart).contains("Report!$G$").doesNotContain("numCache").doesNotContain("strCache");
    }

    @Test
    void eachDownloadIsAuditedWithoutIdNumbersOrNames() {
        confirmPassword(admin);
        assertThat(admin.download(WORKBOOK).status()).isEqualTo(200);

        List<String> entries = jdbc.queryForList(
                "select metadata::text from audit_logs where action = 'WEEKLY_WORKBOOK_EXPORTED'", String.class);
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0))
                .doesNotContain(FakeWeeklyRegisterWorkbook.row(0, 0).idNumber())
                .doesNotContain(FakeWeeklyRegisterWorkbook.row(0, 0).surname().strip());

        String week = jdbc.queryForObject("select metadata ->> 'weekStarting' from audit_logs"
                + " where action = 'WEEKLY_WORKBOOK_EXPORTED'", String.class);
        Long rows = jdbc.queryForObject("select (metadata ->> 'rows')::bigint from audit_logs"
                + " where action = 'WEEKLY_WORKBOOK_EXPORTED'", Long.class);
        Long consultants = jdbc.queryForObject("select (metadata ->> 'consultants')::bigint from audit_logs"
                + " where action = 'WEEKLY_WORKBOOK_EXPORTED'", Long.class);
        assertThat(week).isEqualTo("2026-09-14");
        // The same rows the Reports page counts for that week.
        assertThat(rows).isEqualTo(admin.get("/api/reports/weeks/2026-09-14/summary").number("$.week.transactionCount"));
        assertThat(consultants).isPositive();
    }

    @Test
    void onlyAnAdminMayDownloadIt() {
        createUser("manager@test.local", null, RoleName.MANAGER);
        long consultantId = createConsultant("C900", "Test Consultant Nine");
        createUser("nine@test.local", consultantId, RoleName.CONSULTANT);

        assertThat(signIn("manager@test.local").download(WORKBOOK).status()).isEqualTo(403);
        assertThat(signIn("nine@test.local").download(WORKBOOK).status()).isEqualTo(403);
        assertThat(exports()).isZero();
    }

    @Test
    void theAdminMustEnterTheirPasswordFirst() {
        ApiClient.Download refused = admin.download(WORKBOOK);
        assertThat(refused.status()).isEqualTo(403);
        assertThat(new String(refused.body(), StandardCharsets.UTF_8))
                .contains("urn:credit-advisory:auth:reauthentication-required");
        assertThat(exports()).as("a refused download is not an export").isZero();

        ApiClient.Response wrong = admin.post("/api/auth/reauthenticate", "{\"password\":\"not-the-password\"}");
        assertThat(wrong.status()).isNotEqualTo(200);
        assertThat(admin.download(WORKBOOK).status()).isEqualTo(403);

        confirmPassword(admin);
        assertThat(admin.download(WORKBOOK).status()).isEqualTo(200);
        assertThat(exports()).isOne();
    }

    @Test
    void aWeekWithoutSalesOrNotAMondayIsRefused() {
        confirmPassword(admin);
        assertThat(admin.download("/api/reports/weeks/2026-01-05/workbook.xlsx").status()).isEqualTo(404);
        assertThat(admin.download("/api/reports/weeks/2026-09-15/workbook.xlsx").status()).isEqualTo(400);
    }
}
