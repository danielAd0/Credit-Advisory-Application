package za.co.mafori.creditadvisory.report.workbook;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Everything the weekly workbook export writes, read from the database by
 * WeeklyWorkbookExportService. No Excel here.
 *
 * @param monday        the reporting week's Monday
 * @param sales         the week's transactions that count (not replaced by an
 *                      import), in the order the export writes them: day, then
 *                      the row they had in the imported sheet, then entry order
 * @param dailyTargets  day of week (1 = Monday) to the daily quotation target in
 *                      force that day; a day without a target is absent
 * @param weeklyTarget  the weekly quotation target, or null
 * @param productNames  product code to its name, for a product that needs a
 *                      column of its own (no heading for it on that day)
 * @param structures    the catalogue's active structure names, for the budget
 *                      table (the week's own budget lists are added to them)
 */
public record WeekSales(LocalDate monday, List<Sale> sales, Map<Integer, BigDecimal> dailyTargets,
        BigDecimal weeklyTarget, Map<String, String> productNames, List<String> structures) {

    /**
     * One transaction, as one row of a day sheet.
     *
     * @param dayOfWeek  1 = Monday ... 7 = Sunday
     * @param idNumber   the full 13-digit ID number, as text
     * @param products   product code to the amount sold
     * @param quotation  the row's quotation, exactly as the app's reports count it
     * @param banked     the row's banked amount, exactly as the app's reports count it
     * @param consultant the consultant's name, the name typed in the sheet when
     *                   nobody was matched, or "NO CONSULTANT"
     */
    public record Sale(int dayOfWeek, LocalDate date, String firstName, String lastName, String idNumber,
            Map<String, BigDecimal> products, BigDecimal quotation, BigDecimal banked, BigDecimal amountToClient,
            BigDecimal thirdPartySettlement, String paymentTerm, String employer, String structure,
            String consultant, String primaryBudgetList, BigDecimal primaryLoanAmount, String secondaryBudgetList,
            BigDecimal secondaryLoanAmount) {
    }
}
