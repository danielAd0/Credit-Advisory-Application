package za.co.mafori.creditadvisory.report.workbook;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import za.co.mafori.creditadvisory.imports.register.ImportDictionary;
import za.co.mafori.creditadvisory.report.workbook.WorkbookPlan.Cell;
import za.co.mafori.creditadvisory.report.workbook.WorkbookPlan.Formula;

/**
 * The planner without Excel: which cell gets what. The headings are the
 * template's own (Monday, Thursday and Saturday differ), and the lookup is the
 * import's.
 */
class WeeklyWorkbookPlannerTest {

    private static final List<String> MONDAY = Arrays.asList("DATE", "NAME", "SURNAME", "ID NUMBER ", "QUOTATION",
            "COMBO", "IVC", "INSURANCE", "MAFORI CARD", "MAFORI VOUCHER", "CREDIT RESCUE", "CREDIT REPAIR",
            "CREDIT REPAIR DEBIT ORDER", "SPEED SERVICE", "CASH ADVANCE LITE", "GROCERY", "INSURANCE",
            "HOUSING ADMIN", "MAFORI WELLNESS", "VOLUTARY DISTRIBUTION", "AMOUNT TO CLIENT", null,
            "3RD PARTY SETTLEMENT", "BANKED", "PAYMENT TERM", "EMPLOYER", "STRUCTURE", "CONSULTANT",
            "PRIMARY STRUCTURE BUDGET LIST", "PRIMARY STRUCTURE LOAN AMOUNT", "SECONDARY STRUCTURE BUDGET LIST",
            "SECONDARY STRUCTURE LOAN AMOUNT ");
    private static final List<String> THURSDAY = Arrays.asList("DATE", "NAME", "SURNAME", "ID NUMBER ", "QUOTATION",
            "COMBO", "IVC", "INSURANCE", "MAFORI CARD", "MAFORI VOUCHER", "CREDIT RESCUE", "CREDIT REPAIR",
            "CREDIT REPAIR DEBIT ORDER", "SPEED SERVICE", "CASH ADVANCE LITE", "GROCERY", "MAFORI WELLNESS",
            "VOLUTARY DISTRIBUTION", "AMOUNT TO CLIENT", "3RD PARTY SETTLEMENT", "BANKED", "PAYMENT TERM",
            "EMPLOYER", "STRUCTURE", "CONSULTANT", "PRIMARY STRUCTURE BUDGET LIST", "PRIMARY STRUCTURE LOAN AMOUNT",
            "SECONDARY STRUCTURE BUDGET LIST", "SECONDARY STRUCTURE LOAN AMOUNT ");
    private static final List<String> SATURDAY = Arrays.asList("DATE", "NAME", "SURNAME", "ID NUMBER ", "QUOTATION",
            "COMBO", "IVC", "MAFORI VOUCHER", "CREDIT RESCUE", "CREDIT REPAIR", "CREDIT REPAIR DEBIT ORDER",
            "SPEED SERVICE", null, "GROECRY", "CASH ADVANCE LITE", "HOUSING ADMIN", "MAFORI WELLNESS",
            "AMOUNT TO CLIENT", "3RD PARTY SETTLEMENT", "BANKED", "PAYMENT TERM", "EMPLOYER", "STRUCTURE",
            "CONSULTANT", "PRIMARY STRUCTURE BUDGET LIST", "PRIMARY STRUCTURE LOAN AMOUNT",
            "SECONDARY STRUCTURE BUDGET LIST", "SECONDARY STRUCTURE LOAN AMOUNT ");

    /** The import's own aliases for the headings above (V13 and later). */
    private static final HeaderLookup LOOKUP = HeaderLookup.of(ImportDictionary.of(List.of(
            alias("DATE", "DATE", "FIELD"), alias("NAME", "NAME", "FIELD"), alias("SURNAME", "SURNAME", "FIELD"),
            alias("ID NUMBER", "ID_NUMBER", "FIELD"), alias("QUOTATION", "QUOTATION", "FIELD"),
            alias("BANKED", "BANKED", "FIELD"), alias("AMOUNT TO CLIENT", "AMOUNT_TO_CLIENT", "FIELD"),
            alias("3RD PARTY SETTLEMENT", "THIRD_PARTY_SETTLEMENT", "FIELD"),
            alias("PAYMENT TERM", "PAYMENT_TERM", "FIELD"), alias("EMPLOYER", "EMPLOYER", "FIELD"),
            alias("STRUCTURE", "STRUCTURE", "FIELD"), alias("CONSULTANT", "CONSULTANT", "FIELD"),
            alias("PRIMARY STRUCTURE BUDGET LIST", "PRIMARY_BUDGET_LIST", "FIELD"),
            alias("PRIMARY STRUCTURE LOAN AMOUNT", "PRIMARY_LOAN_AMOUNT", "FIELD"),
            alias("SECONDARY STRUCTURE BUDGET LIST", "SECONDARY_BUDGET_LIST", "FIELD"),
            alias("SECONDARY STRUCTURE LOAN AMOUNT", "SECONDARY_LOAN_AMOUNT", "FIELD"),
            alias("COMBO", "COMBO", "PRODUCT"), alias("IVC", "IVC", "PRODUCT"),
            alias("INSURANCE", "INSURANCE", "PRODUCT"), alias("MAFORI CARD", "MAFORI_CARD", "PRODUCT"),
            alias("MAFORI VOUCHER", "MAFORI_VOUCHER", "PRODUCT"), alias("GROCERY", "GROCERY", "PRODUCT"),
            alias("GROECRY", "GROCERY", "PRODUCT"), alias("HOUSING ADMIN", "HOUSING_ADMIN", "PRODUCT"),
            alias("CREDIT RESCUE", "CREDIT_RESCUE", "PRODUCT"), alias("CREDIT REPAIR", "CREDIT_REPAIR", "PRODUCT"),
            alias("SPEED SERVICE", "SPEED_SERVICE", "PRODUCT")), List.of()));

    private static String[] alias(String alias, String canonical, String kind) {
        return new String[] { alias, canonical, kind };
    }

    private static WeekSales.Sale sale(int day, String consultant, Map<String, BigDecimal> products,
            String budgetList) {
        BigDecimal total = products.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return new WeekSales.Sale(day, LocalDate.of(2026, 9, 13 + day), "FAKE", "PERSON" + day, "0501015000081",
                products, total, total, null, null, "ONCE OFF PAYMENT", "FAKE EMPLOYER", "TEST STRUCTURE", consultant,
                budgetList, budgetList == null ? null : new BigDecimal("500"), null, null);
    }

    /** Twelve consultants: one more than the business's sheet has room for. */
    private static WeekSales week() {
        List<WeekSales.Sale> sales = new ArrayList<>();
        for (int i = 12; i >= 1; i--) {
            sales.add(sale(1, "CONSULTANT %02d".formatted(i), Map.of("GROCERY", new BigDecimal("300")), null));
        }
        sales.add(sale(4, "CONSULTANT 01", Map.of("COMBO", new BigDecimal("1500")), "Mafori Housing"));
        sales.add(sale(6, "CONSULTANT 02", new LinkedHashMap<>(Map.of("MAFORI_CARD", new BigDecimal("175"))), null));
        return new WeekSales(LocalDate.of(2026, 9, 14), sales, Map.of(1, new BigDecimal("15000.00")),
                new BigDecimal("600000.00"), Map.of("MAFORI_CARD", "Mafori Card"), List.of("Advisory Referr"));
    }

    private static WorkbookPlan plan() {
        return WeeklyWorkbookPlanner.plan(week(),
                Map.of("Monday", MONDAY, "Thursday", THURSDAY, "Saturday", SATURDAY), LOOKUP);
    }

    private static Map<String, Object> sheet(WorkbookPlan plan, String sheet) {
        return plan.cells().stream().filter(c -> c.sheet().equals(sheet))
                .collect(Collectors.toMap(Cell::ref, c -> Optional.ofNullable(c.value()).orElse(""), (a, b) -> b,
                        LinkedHashMap::new));
    }

    private static String formula(Map<String, Object> sheet, String ref) {
        Object value = sheet.get(ref);
        assertThat(value).as(ref).isInstanceOf(Formula.class);
        return ((Formula) value).text();
    }

    @Test
    void everySaleIsARowInItsDaysOwnLayout() {
        Map<String, Object> monday = sheet(plan(), "Monday");
        assertThat(monday).containsEntry("A2", LocalDate.of(2026, 9, 14))
                .containsEntry("D2", "0501015000081") // text: the leading zero stays
                .containsEntry("P2", new BigDecimal("300")) // GROCERY is column P on Monday
                .containsEntry("AB2", "CONSULTANT 12"); // sorted as entered, not by name
        assertThat(monday.keySet()).anyMatch(ref -> ref.equals("A13")).noneMatch(ref -> ref.equals("A14"));
    }

    @Test
    void aProductWithNoColumnThatDayGetsOneAtTheEnd() {
        Map<String, Object> saturday = sheet(plan(), "Saturday");
        // Saturday's last heading is AB; MAFORI CARD becomes AC.
        assertThat(saturday).containsEntry("AC1", "MAFORI CARD").containsEntry("AC2", new BigDecimal("175"));
        assertThat(plan().autoFilters().get("Saturday")).isEqualTo(new WorkbookPlan.AutoFilter("AC", 2));
    }

    @Test
    void theReportHasARowForEveryConsultantWithCorrectFormulas() {
        Map<String, Object> report = sheet(plan(), "Report");
        // Weekly summary: the day sheets' own BANKED and QUOTATION columns.
        assertThat(formula(report, "C3")).isEqualTo("SUM(Monday!X:X)");
        assertThat(formula(report, "E6")).isEqualTo("SUM(Thursday!E:E)");
        assertThat(formula(report, "J3")).isEqualTo("COUNTA(Monday!D:D)-1");
        assertThat(formula(report, "H3")).isEqualTo("IF(E3>=15000.00,\"Target Reached\",\"Target Not Reached\")");
        assertThat(report).containsEntry("H4", "No target set");

        // Groceries: 12 consultant rows (14-25), not the template's 11.
        assertThat(report).containsEntry("B12", "Groceries").containsEntry("B14", "CONSULTANT 01")
                .containsEntry("B25", "CONSULTANT 12");
        assertThat(formula(report, "C14")).isEqualTo("SUMIF(Monday!AB:AB,$B14,Monday!P:P)");
        assertThat(formula(report, "J14")).isEqualTo("SUMIF(Saturday!X:X,$G14,Saturday!N:N)"); // GROECRY
        assertThat(report).containsEntry("G40", "TOTAL"); // 12 + 12 rows later
        assertThat(formula(report, "H40")).isEqualTo("SUM(H28:H39)");
        assertThat(formula(report, "H28")).isEqualTo("C14+D14+E14+H14+I14+J14+C28");
    }

    @Test
    void aDayWithoutTheProductsColumnCountsZero() {
        Map<String, Object> report = sheet(plan(), "Report");
        int housing = report.entrySet().stream().filter(e -> "Housing".equals(e.getValue()))
                .map(e -> Integer.parseInt(e.getKey().substring(1))).findFirst().orElseThrow();
        // Thursday has no HOUSING ADMIN column.
        assertThat(formula(report, "H" + (housing + 2))).isEqualTo("0");
        assertThat(formula(report, "C" + (housing + 2))).isEqualTo("SUMIF(Monday!AB:AB,$B" + (housing + 2)
                + ",Monday!R:R)");
    }

    @Test
    void theBreakdownBlocksUseTheRightProducts() {
        Map<String, Object> breakdown = sheet(plan(), "Breakdown");
        assertThat(breakdown).containsEntry("A1", "COMBO").containsEntry("A3", "CONSULTANT 01");
        assertThat(formula(breakdown, "E3")).isEqualTo("SUMIF(Thursday!Y:Y,$A3,Thursday!F:F)");
        assertThat(formula(breakdown, "I3")).isEqualTo("SUM(B3:H3)");
        // COMBO: heading row 2, 12 consultants (3-14), TOTAL row 15; CARD (IVC) starts on row 17.
        assertThat(breakdown).containsEntry("A15", "TOTAL").containsEntry("A17", "CARD");
        assertThat(formula(breakdown, "B19")).isEqualTo("SUMIF(Monday!AB:AB,$A19,Monday!G:G)");
        assertThat(breakdown).containsEntry("L2", "COMB0");
        assertThat(formula(breakdown, "M2")).isEqualTo("I15");
    }

    @Test
    void theBudgetTableAddsPrimaryAndSecondaryLists() {
        Map<String, Object> report = sheet(plan(), "Report");
        int budget = report.entrySet().stream().filter(e -> "Budget".equals(e.getValue()))
                .map(e -> Integer.parseInt(e.getKey().substring(1))).findFirst().orElseThrow();
        // The catalogue's structure plus the one named that week, sorted.
        assertThat(report).containsEntry("B" + (budget + 2), "Advisory Referr")
                .containsEntry("B" + (budget + 3), "Mafori Housing");
        assertThat(formula(report, "H" + (budget + 3))).isEqualTo(
                "SUMIF(Thursday!Z:Z,$G" + (budget + 3) + ",Thursday!AA:AA)+SUMIF(Thursday!AB:AB,$G" + (budget + 3)
                        + ",Thursday!AC:AC)");
    }

    @Test
    void theChartsFollowTheConsultantRows() {
        Map<String, String> charts = plan().chartRanges();
        // Groceries' Sunday/total part: heading on 27, consultants 28-39.
        assertThat(charts).containsEntry("Report!$H$26", "Report!$H$27")
                .containsEntry("Report!$G$27:$G$37", "Report!$G$28:$G$39")
                .containsEntry("Report!$H$27:$H$32", "Report!$H$28:$H$39");
        assertThat(charts.get("Report!$B$112:$B$122")).matches("Report!\\$B\\$\\d+:\\$B\\$\\d+");
        assertThat(charts).doesNotContainKey("Report!$D$3:$D$9"); // the weekly summary never moves
    }
}
