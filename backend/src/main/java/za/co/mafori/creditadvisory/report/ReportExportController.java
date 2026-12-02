package za.co.mafori.creditadvisory.report;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import za.co.mafori.creditadvisory.auth.AppUserPrincipal;
import za.co.mafori.creditadvisory.auth.RecentPasswordConfirmation;

/**
 * Report exports as CSV downloads (FR-22, docs/api-reports.md section 7). The
 * same reports, scoping and errors as ReportController; only the format
 * differs. Errors are still JSON ProblemDetail.
 */
@RestController
@RequestMapping("/api/reports/weeks")
public class ReportExportController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);
    private static final MediaType XLSX = MediaType
            .parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportExportService exports;
    private final WeeklyWorkbookExportService workbooks;
    private final RecentPasswordConfirmation passwordConfirmation;

    public ReportExportController(ReportExportService exports, WeeklyWorkbookExportService workbooks,
            RecentPasswordConfirmation passwordConfirmation) {
        this.exports = exports;
        this.workbooks = workbooks;
        this.passwordConfirmation = passwordConfirmation;
    }

    /**
     * The week as an Excel workbook in the business's own layout, with clients'
     * full ID numbers: ADMIN only, after the admin re-entered their password
     * (POST /api/auth/reauthenticate, within the confirmation window), audited, never
     * cached by the browser. Without a recent password: 403 auth:reauthentication-required.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{weekStarting}/workbook.xlsx")
    public ResponseEntity<byte[]> workbook(@PathVariable String weekStarting, HttpServletRequest request) {
        passwordConfirmation.require(request, "Enter your password again to download the week's Excel workbook.");
        WeeklyWorkbookExportService.WorkbookFile file = workbooks.export(weekStarting);
        return ResponseEntity.ok()
                .contentType(XLSX)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName(), StandardCharsets.UTF_8).build()
                                .toString())
                .body(file.content());
    }

    @GetMapping("/{weekStarting}/summary.csv")
    public ResponseEntity<byte[]> summary(@AuthenticationPrincipal AppUserPrincipal caller,
            @PathVariable String weekStarting) {
        return download(exports.summary(caller, weekStarting));
    }

    @GetMapping("/{weekStarting}/consultants.csv")
    public ResponseEntity<byte[]> consultants(@AuthenticationPrincipal AppUserPrincipal caller,
            @PathVariable String weekStarting) {
        return download(exports.consultants(caller, weekStarting));
    }

    @GetMapping("/{weekStarting}/products.csv")
    public ResponseEntity<byte[]> products(@AuthenticationPrincipal AppUserPrincipal caller,
            @PathVariable String weekStarting,
            @RequestParam(required = false) Long consultantId) {
        return download(exports.products(caller, weekStarting, consultantId));
    }

    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    @GetMapping("/{weekStarting}/budget-structures.csv")
    public ResponseEntity<byte[]> budgetStructures(@PathVariable String weekStarting) {
        return download(exports.budgetStructures(weekStarting));
    }

    /** attachment: the browser saves the file instead of showing it. */
    private static ResponseEntity<byte[]> download(ReportExportService.CsvFile file) {
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .body(file.content().getBytes(StandardCharsets.UTF_8));
    }
}
