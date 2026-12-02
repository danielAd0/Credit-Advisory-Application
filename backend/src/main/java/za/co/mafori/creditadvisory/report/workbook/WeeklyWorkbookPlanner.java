package za.co.mafori.creditadvisory.report.workbook;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import za.co.mafori.creditadvisory.imports.register.RegisterField;
import za.co.mafori.creditadvisory.report.workbook.WorkbookPlan.AutoFilter;
import za.co.mafori.creditadvisory.report.workbook.WorkbookPlan.Cell;
import za.co.mafori.creditadvisory.report.workbook.WorkbookPlan.Formula;
import za.co.mafori.creditadvisory.report.workbook.WorkbookPlan.StyleRef;

/**
 * Works out every cell of the weekly workbook export
 * (docs/weekly-workbook-export-design.md), without Excel.
 *
 * <ul>
 * <li>Day sheets: one row per sale, in each sheet's own column layout (read from
 * the template's heading row). A product with no column that day gets one at
 * the end.</li>
 * <li>Report and Breakdown: rebuilt with one row per consultant who sold that
 * week, in the template's look (each cell copies the style of the matching
 * template cell). Every total is a formula over the day sheets, so Excel
 * calculates it when the file is opened and a reader can see how it is made.</li>
 * <li>The Dashboard charts' ranges are moved to the new rows.</li>
 * </ul>
 *
 * The spreadsheet's own mistakes are not copied (wrong columns, a typed-in name
 * in a formula, half-summed totals): see the design document.
 */
public final class WeeklyWorkbookPlanner {

    /** The template's day sheets, Monday first. "Wednsday" is the business's spelling. */
    public static final List<String> DAY_SHEETS = List.of(
            "Monday", "Tuesday", "Wednsday", "Thursday", "Friday", "Saturday", "Sunday");

    static final String REPORT = "Report";
    static final String BREAKDOWN = "Breakdown";
    static final String NO_CONSULTANT = "NO CONSULTANT";

    private static final List<String> DAY_HEADINGS = List.of(
            "MONDAY", "TUESDAY", "WEDNSDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY");

    /** Breakdown blocks: heading, product code. CARD and ADVISORY as in the business's sheet. */
    private static final List<String[]> BREAKDOWN_BLOCKS = List.of(
            new String[] { "COMBO", "COMBO" },
            new String[] { "CARD", "IVC" },
            new String[] { "ADVISORY", "MAFORI_VOUCHER" },
            new String[] { "CREDIT RESCUE", "CREDIT_RESCUE" },
            new String[] { "CREDIT REPAIR", "CREDIT_REPAIR" },
            new String[] { "SPEED SERVICE", "SPEED_SERVICE" },
            new String[] { "GROCERIES", "GROCERY" },
            new String[] { "POLICY REPLACEMENT", "POLICY_REPLACEMENT" });

    /** The Breakdown summary (L2:M8) feeding two charts: label, block heading. */
    private static final List<String[]> BREAKDOWN_SUMMARY = List.of(
            new String[] { "COMB0", "COMBO" },
            new String[] { "CARD", "CARD" },
            new String[] { "ADVISORY", "ADVISORY" },
            new String[] { "CREDIT RESCUE", "CREDIT RESCUE" },
            new String[] { "CREDIT REPAIR", "CREDIT REPAIR" },
            new String[] { "GROCERIES", "GROCERIES" },
            new String[] { "POLICY REPLACEMENT", "POLICY REPLACEMENT" });

    private final WeekSales week;
    private final HeaderLookup lookup;
    private final WorkbookPlan plan = new WorkbookPlan();
    private final Map<Integer, DayLayout> days = new LinkedHashMap<>();
    private final List<String> consultants;

    private WeeklyWorkbookPlanner(WeekSales week, Map<String, List<String>> dayHeadings, HeaderLookup lookup) {
        this.week = week;
        this.lookup = lookup;
        for (int day = 1; day <= 7; day++) {
            String sheet = DAY_SHEETS.get(day - 1);
            days.put(day, DayLayout.of(sheet, dayHeadings.getOrDefault(sheet, List.of()), lookup));
        }
        TreeMap<String, String> names = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (WeekSales.Sale sale : week.sales()) {
            names.putIfAbsent(sale.consultant(), sale.consultant());
        }
        this.consultants = List.copyOf(names.values());
    }

    /**
     * @param dayHeadings each day sheet's name to its heading row in the template,
     *                    column A first (null for an empty heading)
     */
    public static WorkbookPlan plan(WeekSales week, Map<String, List<String>> dayHeadings, HeaderLookup lookup) {
        WeeklyWorkbookPlanner planner = new WeeklyWorkbookPlanner(week, dayHeadings, lookup);
        planner.daySheets();
        planner.report();
        planner.breakdown();
        return planner.plan;
    }

    // =====================================================================
    // Day sheets
    // =====================================================================

    /** One day sheet's columns: which column holds which field and product. */
    static final class DayLayout {
        final String sheet;
        final Map<RegisterField, Integer> fields = new LinkedHashMap<>();
        final Map<String, Integer> products = new LinkedHashMap<>();
        /** 0-based index of the last column with a heading in the template. */
        int lastTemplateColumn = -1;
        int lastColumn = -1;
        int lastRow = 1;

        private DayLayout(String sheet) {
            this.sheet = sheet;
        }

        static DayLayout of(String sheet, List<String> headings, HeaderLookup lookup) {
            DayLayout layout = new DayLayout(sheet);
            for (int c = 0; c < headings.size(); c++) {
                String heading = headings.get(c);
                if (heading == null || heading.isBlank()) {
                    continue;
                }
                layout.lastTemplateColumn = c;
                Optional<RegisterField> field = lookup.field(heading);
                if (field.isPresent()) {
                    layout.fields.putIfAbsent(field.get(), c);
                    continue;
                }
                // The first column wins: Monday's second INSURANCE stays empty.
                Optional<String> code = lookup.productCode(heading);
                if (code.isPresent()) {
                    layout.products.putIfAbsent(code.get(), c);
                }
            }
            layout.lastColumn = layout.lastTemplateColumn;
            return layout;
        }

        Optional<String> column(RegisterField field) {
            return Optional.ofNullable(fields.get(field)).map(WeeklyWorkbookPlanner::letter);
        }

        Optional<String> product(String code) {
            return Optional.ofNullable(products.get(code)).map(WeeklyWorkbookPlanner::letter);
        }
    }

    private void daySheets() {
        for (int day = 1; day <= 7; day++) {
            DayLayout layout = days.get(day);
            final int thisDay = day;
            List<WeekSales.Sale> sales = week.sales().stream().filter(s -> s.dayOfWeek() == thisDay).toList();
            addMissingProductColumns(layout, sales);

            int row = 2;
            for (WeekSales.Sale sale : sales) {
                writeSale(layout, sale, row);
                row++;
            }
            layout.lastRow = Math.max(1, row - 1);
            plan.autoFilter(layout.sheet, new AutoFilter(letter(layout.lastColumn), layout.lastRow));
        }
    }

    /** A product sold that day with no heading for it gets a column after the last one. */
    private void addMissingProductColumns(DayLayout layout, List<WeekSales.Sale> sales) {
        if (layout.lastTemplateColumn < 0) {
            return;
        }
        String headingStyle = letter(layout.lastTemplateColumn) + "1";
        for (WeekSales.Sale sale : sales) {
            for (String code : sale.products().keySet()) {
                if (!layout.products.containsKey(code)) {
                    int column = ++layout.lastColumn;
                    layout.products.put(code, column);
                    String heading = week.productNames().getOrDefault(code, code.replace('_', ' '));
                    plan.add(new Cell(layout.sheet, letter(column), 1, heading.toUpperCase(Locale.ROOT),
                            StyleRef.of(layout.sheet, headingStyle)));
                }
            }
        }
    }

    private void writeSale(DayLayout layout, WeekSales.Sale sale, int row) {
        put(layout, RegisterField.DATE, row, sale.date());
        put(layout, RegisterField.NAME, row, sale.firstName());
        put(layout, RegisterField.SURNAME, row, sale.lastName());
        put(layout, RegisterField.ID_NUMBER, row, sale.idNumber());
        put(layout, RegisterField.QUOTATION, row, sale.quotation());
        put(layout, RegisterField.BANKED, row, sale.banked());
        put(layout, RegisterField.AMOUNT_TO_CLIENT, row, sale.amountToClient());
        put(layout, RegisterField.THIRD_PARTY_SETTLEMENT, row, sale.thirdPartySettlement());
        put(layout, RegisterField.PAYMENT_TERM, row, sale.paymentTerm());
        put(layout, RegisterField.EMPLOYER, row, sale.employer());
        put(layout, RegisterField.STRUCTURE, row, sale.structure());
        put(layout, RegisterField.CONSULTANT, row, sale.consultant());
        put(layout, RegisterField.PRIMARY_BUDGET_LIST, row, sale.primaryBudgetList());
        put(layout, RegisterField.PRIMARY_LOAN_AMOUNT, row, sale.primaryLoanAmount());
        put(layout, RegisterField.SECONDARY_BUDGET_LIST, row, sale.secondaryBudgetList());
        put(layout, RegisterField.SECONDARY_LOAN_AMOUNT, row, sale.secondaryLoanAmount());

        Integer moneyColumn = layout.fields.get(RegisterField.QUOTATION);
        for (Map.Entry<String, BigDecimal> product : sale.products().entrySet()) {
            int column = layout.products.get(product.getKey());
            // A column of its own takes a money style from the QUOTATION column.
            int styleColumn = column <= layout.lastTemplateColumn || moneyColumn == null ? column : moneyColumn;
            plan.add(new Cell(layout.sheet, letter(column), row, product.getValue(),
                    StyleRef.of(layout.sheet, letter(styleColumn) + "2")));
        }
    }

    private void put(DayLayout layout, RegisterField field, int row, Object value) {
        Integer column = layout.fields.get(field);
        if (column == null || value == null) {
            return;
        }
        String styleCell = letter(column) + "2";
        StyleRef style = field == RegisterField.DATE
                ? StyleRef.dateOf(layout.sheet, styleCell)
                : StyleRef.of(layout.sheet, styleCell);
        plan.add(new Cell(layout.sheet, letter(column), row, value, style));
    }

    // =====================================================================
    // Formulas over the day sheets
    // =====================================================================

    private static String sheetRef(String sheet) {
        return sheet.matches("[A-Za-z][A-Za-z0-9_]*") ? sheet : "'" + sheet.replace("'", "''") + "'";
    }

    private static String column(DayLayout layout, String letter) {
        return sheetRef(layout.sheet) + "!" + letter + ":" + letter;
    }

    /** That consultant's total of one product on one day, or 0 when the day has no such column. */
    private String productByConsultant(int day, String productCode, String nameCell) {
        DayLayout layout = days.get(day);
        Optional<String> consultant = layout.column(RegisterField.CONSULTANT);
        Optional<String> product = layout.product(productCode);
        if (consultant.isEmpty() || product.isEmpty()) {
            return "0";
        }
        return "SUMIF(" + column(layout, consultant.get()) + "," + nameCell + "," + column(layout, product.get())
                + ")";
    }

    private String fieldByConsultant(int day, RegisterField field, String nameCell) {
        DayLayout layout = days.get(day);
        Optional<String> consultant = layout.column(RegisterField.CONSULTANT);
        Optional<String> values = layout.column(field);
        if (consultant.isEmpty() || values.isEmpty()) {
            return "0";
        }
        return "SUMIF(" + column(layout, consultant.get()) + "," + nameCell + "," + column(layout, values.get())
                + ")";
    }

    private String salesByConsultant(int day, String nameCell) {
        DayLayout layout = days.get(day);
        return layout.column(RegisterField.CONSULTANT)
                .map(c -> "COUNTIF(" + column(layout, c) + "," + nameCell + ")")
                .orElse("0");
    }

    private String dayTotal(int day, RegisterField field) {
        DayLayout layout = days.get(day);
        return layout.column(field).map(c -> "SUM(" + column(layout, c) + ")").orElse("0");
    }

    /** Rows on that day: every filled ID cell below the heading. */
    private String dayRows(int day) {
        DayLayout layout = days.get(day);
        return layout.column(RegisterField.ID_NUMBER).map(c -> "COUNTA(" + column(layout, c) + ")-1").orElse("0");
    }

    /** A structure's loan amounts on one day, primary plus secondary budget lists. */
    private String budgetByStructure(int day, String structureCell) {
        DayLayout layout = days.get(day);
        List<String> parts = new ArrayList<>();
        budgetPart(layout, RegisterField.PRIMARY_BUDGET_LIST, RegisterField.PRIMARY_LOAN_AMOUNT, structureCell)
                .ifPresent(parts::add);
        budgetPart(layout, RegisterField.SECONDARY_BUDGET_LIST, RegisterField.SECONDARY_LOAN_AMOUNT,
                structureCell).ifPresent(parts::add);
        return parts.isEmpty() ? "0" : String.join("+", parts);
    }

    private Optional<String> budgetPart(DayLayout layout, RegisterField list, RegisterField amount, String cell) {
        Optional<String> l = layout.column(list);
        Optional<String> a = layout.column(amount);
        if (l.isEmpty() || a.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of("SUMIF(" + column(layout, l.get()) + "," + cell + "," + column(layout, a.get()) + ")");
    }

    // =====================================================================
    // Report
    // =====================================================================

    private void report() {
        plan.rebuilt(REPORT);
        weeklySummary();
        int next = productBlock(12, "Groceries", "GROCERY", "TOTAL GROCERIES", true);
        next = productBlock(next, "Mafori Voucher", "MAFORI_VOUCHER", "TOTAL Mafori Voucher", false);
        int[] clients = clientsAndQuotations(next + 1);
        next = productBlock(clients[0], "Housing", "HOUSING_ADMIN", "TOTAL Housing", false);
        finance(next, clients[1]);
        budget(next + 9);
    }

    private void text(String sheet, String column, int row, String value, String styleCell) {
        plan.add(new Cell(sheet, column, row, value, StyleRef.of(sheet, styleCell)));
    }

    private void formula(String sheet, String column, int row, String formula, String styleCell) {
        plan.add(new Cell(sheet, column, row, new Formula(formula), StyleRef.of(sheet, styleCell)));
    }

    private void blank(String sheet, String column, int row, String styleCell) {
        plan.add(new Cell(sheet, column, row, null, StyleRef.of(sheet, styleCell)));
    }

    /** Rows 2-10: BANKED, QUOTATION, DAILY TARGET and NUMBER OF CLIENTS per day. */
    private void weeklySummary() {
        String[][] headings = { { "B", "WEEKLY REPORT" }, { "C", "BANKED" }, { "D", "WEEKLY REPORT" },
                { "E", "QUOTATION" }, { "G", "WEEKLY REPORT" }, { "H", "DAILY TARGET" }, { "I", "WEEKLY REPORT" },
                { "J", "NUMBER OF CLIENTS" } };
        for (String[] h : headings) {
            text(REPORT, h[0], 2, h[1], h[0] + "2");
        }
        for (int day = 1; day <= 7; day++) {
            int row = day + 2;
            String name = DAY_SHEETS.get(day - 1);
            for (String c : List.of("B", "D", "G", "I")) {
                text(REPORT, c, row, name, c + "3");
            }
            formula(REPORT, "C", row, dayTotal(day, RegisterField.BANKED), "C3");
            formula(REPORT, "E", row, dayTotal(day, RegisterField.QUOTATION), "E3");
            target(row, "E" + row, week.dailyTargets().get(day), "Target Reached", "Target Not Reached", "H3");
            formula(REPORT, "J", row, dayRows(day), "J3");
        }
        for (String c : List.of("B", "D", "G", "I")) {
            text(REPORT, c, 10, "TOTAL", c + "10");
        }
        formula(REPORT, "C", 10, "SUM(C3:C9)", "C10");
        formula(REPORT, "E", 10, "SUM(E3:E9)", "E10");
        target(10, "E10", week.weeklyTarget(), "Weekly Target Reached", "Weekly Target Not Reached", "H10");
        formula(REPORT, "J", 10, "SUM(J3:J9)", "J10");
    }

    /** The app's own target, not a number typed into the formula once. */
    private void target(int row, String quotationCell, BigDecimal target, String met, String notMet,
            String style) {
        if (target == null) {
            text(REPORT, "H", row, "No target set", style);
            return;
        }
        formula(REPORT, "H", row, "IF(" + quotationCell + ">=" + target.toPlainString() + ",\"" + met + "\",\""
                + notMet + "\")", style);
    }

    /**
     * Groceries / Mafori Voucher / Housing: Monday-Wednesday and Thursday-Saturday
     * side by side, then Sunday and the consultant's week total, then the TOTAL.
     * Styles come from the template's Groceries block (rows 12-38).
     *
     * @param charts whether the Dashboard's Groceries charts point at this block
     * @return the first row of the next block
     */
    private int productBlock(int top, String title, String productCode, String totalHeading, boolean charts) {
        int n = consultants.size();
        for (String c : List.of("B", "C", "D", "E")) {
            if (c.equals("B")) {
                text(REPORT, c, top, title, "B12");
            } else {
                blank(REPORT, c, top, "C12");
            }
        }
        for (String c : List.of("G", "H", "I", "J")) {
            if (c.equals("G")) {
                text(REPORT, c, top, title, "B12");
            } else {
                blank(REPORT, c, top, "C12");
            }
        }
        int heading = top + 1;
        text(REPORT, "B", heading, "Consultant", "B13");
        text(REPORT, "G", heading, "Consultant", "B13");
        String[] left = { "C", "D", "E" };
        String[] right = { "H", "I", "J" };
        for (int i = 0; i < 3; i++) {
            text(REPORT, left[i], heading, DAY_HEADINGS.get(i), "C13");
            text(REPORT, right[i], heading, DAY_HEADINGS.get(i + 3), "C13");
        }
        int first = heading + 1;
        for (int k = 0; k < n; k++) {
            int row = first + k;
            String name = consultants.get(k);
            text(REPORT, "B", row, name, "B14");
            text(REPORT, "G", row, name, "G14");
            for (int i = 0; i < 3; i++) {
                formula(REPORT, left[i], row, productByConsultant(i + 1, productCode, "$B" + row), "C14");
                formula(REPORT, right[i], row, productByConsultant(i + 4, productCode, "$G" + row), "H14");
            }
        }
        int sundayHeading = first + n + 1;
        text(REPORT, "B", sundayHeading, "Consultant", "B26");
        text(REPORT, "C", sundayHeading, "SUNDAY", "C26");
        text(REPORT, "G", sundayHeading, "Consultant", "G26");
        text(REPORT, "H", sundayHeading, totalHeading, "H26");
        int sundayFirst = sundayHeading + 1;
        for (int k = 0; k < n; k++) {
            int row = sundayFirst + k;
            int days = first + k;
            String name = consultants.get(k);
            text(REPORT, "B", row, name, "B27");
            formula(REPORT, "C", row, productByConsultant(7, productCode, "$B" + row), "C27");
            text(REPORT, "G", row, name, "G27");
            formula(REPORT, "H", row, "C" + days + "+D" + days + "+E" + days + "+H" + days + "+I" + days + "+J"
                    + days + "+C" + row, "H27");
        }
        int total = sundayFirst + n;
        text(REPORT, "G", total, "TOTAL", "G38");
        formula(REPORT, "H", total, n == 0 ? "0" : "SUM(H" + sundayFirst + ":H" + (total - 1) + ")", "H38");

        if (charts) {
            int last = Math.max(sundayFirst, total - 1);
            plan.chartRange("Report!$H$26", "Report!$H$" + sundayHeading);
            for (String templateEnd : List.of("32", "37")) {
                plan.chartRange("Report!$G$27:$G$" + templateEnd, "Report!$G$" + sundayFirst + ":$G$" + last);
                plan.chartRange("Report!$H$27:$H$" + templateEnd, "Report!$H$" + sundayFirst + ":$H$" + last);
            }
        }
        return total + 2;
    }

    /**
     * WEEKLY REPORT (NUMBER OF CLIENTS) and (QUOTATIONS): sales counted and
     * quotations per consultant per day, then the week. Styles from rows 69-123.
     *
     * @return the first row of the next block, and the row of the week's TOTAL
     */
    private int[] clientsAndQuotations(int top) {
        int n = consultants.size();
        text(REPORT, "B", top, "WEEKLY REPORT (NUMBER OF CLIENTS)", "B69");
        text(REPORT, "G", top, "WEEKLY REPORT (QUOTATIONS)", "B69");

        int[][] groups = { { 1, 2, 3 }, { 4, 5, 6 }, { 7 } };
        String[] cols = { "C", "D", "E" };
        String[] qcols = { "H", "I", "J" };
        int heading = top + 1;
        List<Integer> firstRows = new ArrayList<>();
        for (int[] group : groups) {
            text(REPORT, "B", heading, "CONSULTANTS", "B70");
            text(REPORT, "G", heading, "CONSULTANTS", "B70");
            for (int i = 0; i < group.length; i++) {
                text(REPORT, cols[i], heading, DAY_HEADINGS.get(group[i] - 1), "C70");
                text(REPORT, qcols[i], heading, DAY_HEADINGS.get(group[i] - 1), "C70");
            }
            int first = heading + 1;
            firstRows.add(first);
            for (int k = 0; k < n; k++) {
                int row = first + k;
                String name = consultants.get(k);
                text(REPORT, "B", row, name, "B71");
                text(REPORT, "G", row, name, "B71");
                for (int i = 0; i < group.length; i++) {
                    formula(REPORT, cols[i], row, salesByConsultant(group[i], "$B" + row), "C71");
                    formula(REPORT, qcols[i], row, fieldByConsultant(group[i], RegisterField.QUOTATION, "$G" + row),
                            "H71");
                }
            }
            heading = first + n + 1;
        }

        int weekHeading = heading + 2; // three empty rows, as in the template
        text(REPORT, "B", weekHeading, "Consulant", "B111");
        text(REPORT, "C", weekHeading, "Number Of Clients", "C111");
        text(REPORT, "G", weekHeading, "Consulant", "B111");
        text(REPORT, "H", weekHeading, "Quoation", "C111");
        int first = weekHeading + 1;
        for (int k = 0; k < n; k++) {
            int row = first + k;
            String name = consultants.get(k);
            text(REPORT, "B", row, name, "B112");
            text(REPORT, "G", row, name, "B112");
            StringBuilder count = new StringBuilder();
            StringBuilder quote = new StringBuilder();
            for (int g = 0; g < groups.length; g++) {
                int r = firstRows.get(g) + k;
                for (int i = 0; i < groups[g].length; i++) {
                    count.append(count.length() == 0 ? "" : "+").append(cols[i]).append(r);
                    quote.append(quote.length() == 0 ? "" : "+").append(qcols[i]).append(r);
                }
            }
            formula(REPORT, "C", row, count.toString(), "C112");
            formula(REPORT, "H", row, quote.toString(), "H71");
        }
        int total = first + n;
        text(REPORT, "B", total, "TOTAL", "B123");
        formula(REPORT, "C", total, n == 0 ? "0" : "SUM(C" + first + ":C" + (total - 1) + ")", "C123");
        text(REPORT, "G", total, "TOTAL", "G123");
        formula(REPORT, "H", total, n == 0 ? "0" : "SUM(H" + first + ":H" + (total - 1) + ")", "H123");

        int last = Math.max(first, total - 1);
        for (String c : List.of("B", "C", "G", "H")) {
            plan.chartRange("Report!$" + c + "$112:$" + c + "$122",
                    "Report!$" + c + "$" + first + ":$" + c + "$" + last);
        }
        plan.chartRange("Report!$C$111", "Report!$C$" + weekHeading);
        plan.chartRange("Report!$H$111", "Report!$H$" + weekHeading);
        return new int[] { total + 3, total };
    }

    /** FINANCE (quotations with and without VAT) and the Difference check. */
    private void finance(int top, int clientsTotalRow) {
        text(REPORT, "B", top, "FINANCE", "B154");
        for (String c : List.of("C", "D", "E")) {
            blank(REPORT, c, top, "B154");
        }
        text(REPORT, "B", top + 1, "Quotations With VAT", "B155");
        text(REPORT, "C", top + 1, "VAT ", "C155");
        text(REPORT, "D", top + 1, "EXCL VAT", "C155");
        text(REPORT, "E", top + 1, "IN 15%", "C155");
        int values = top + 2;
        formula(REPORT, "B", values, "E10", "B156");
        formula(REPORT, "C", values, "B" + values + "-D" + values, "C156");
        formula(REPORT, "D", values, "B" + values + "/1.15", "D156");
        formula(REPORT, "E", values, "D" + values + "*0.15", "D156");

        int difference = top + 5;
        text(REPORT, "B", difference, "Difference ", "B159");
        text(REPORT, "B", difference + 1, "Quotation", "B160");
        text(REPORT, "C", difference + 1, "Number Of Clients", "B160");
        // Per consultant minus the day totals: 0 when every sale has a consultant row.
        formula(REPORT, "B", difference + 2, "H" + clientsTotalRow + "-E10", "B161");
        formula(REPORT, "C", difference + 2, "C" + clientsTotalRow + "-J10", "C112");
    }

    /** Budget by structure: loan amounts per structure per day, then the week. */
    private void budget(int top) {
        List<String> structures = structures();
        int s = structures.size();
        text(REPORT, "B", top, "Budget", "B163");
        text(REPORT, "G", top, "Budget", "B163");
        for (String c : List.of("C", "D", "E", "H", "I", "J")) {
            blank(REPORT, c, top, "B163");
        }
        int heading = top + 1;
        text(REPORT, "B", heading, "Structures", "B164");
        text(REPORT, "G", heading, "Structures", "B164");
        String[] left = { "C", "D", "E" };
        String[] right = { "H", "I", "J" };
        for (int i = 0; i < 3; i++) {
            text(REPORT, left[i], heading, DAY_HEADINGS.get(i), "C164");
            text(REPORT, right[i], heading, DAY_HEADINGS.get(i + 3), "C164");
        }
        int first = heading + 1;
        for (int k = 0; k < s; k++) {
            int row = first + k;
            text(REPORT, "B", row, structures.get(k), "B165");
            text(REPORT, "G", row, structures.get(k), "B165");
            for (int i = 0; i < 3; i++) {
                formula(REPORT, left[i], row, budgetByStructure(i + 1, "$B" + row), "C165");
                formula(REPORT, right[i], row, budgetByStructure(i + 4, "$G" + row), "C165");
            }
        }
        int sundayHeading = first + s + 1;
        text(REPORT, "B", sundayHeading, "Structures", "B164");
        text(REPORT, "C", sundayHeading, "SUNDAY", "C164");
        text(REPORT, "G", sundayHeading, "Structures", "G186");
        text(REPORT, "H", sundayHeading, "TOTAL Budget Per Week", "H186");
        int sundayFirst = sundayHeading + 1;
        for (int k = 0; k < s; k++) {
            int row = sundayFirst + k;
            int days = first + k;
            text(REPORT, "B", row, structures.get(k), "B165");
            formula(REPORT, "C", row, budgetByStructure(7, "$B" + row), "C165");
            text(REPORT, "G", row, structures.get(k), "G187");
            formula(REPORT, "H", row, "C" + days + "+D" + days + "+E" + days + "+H" + days + "+I" + days + "+J"
                    + days + "+C" + row, "H187");
        }
        int total = sundayFirst + s;
        text(REPORT, "G", total, "TOTAL", "G207");
        formula(REPORT, "H", total, s == 0 ? "0" : "SUM(H" + sundayFirst + ":H" + (total - 1) + ")", "H207");
    }

    /** The catalogue's structures plus every budget list named that week, without repeats. */
    private List<String> structures() {
        TreeMap<String, String> names = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : week.structures()) {
            addName(names, name);
        }
        for (WeekSales.Sale sale : week.sales()) {
            addName(names, sale.primaryBudgetList());
            addName(names, sale.secondaryBudgetList());
        }
        return List.copyOf(names.values());
    }

    private static void addName(TreeMap<String, String> names, String name) {
        if (name != null && !name.isBlank()) {
            names.putIfAbsent(name.strip(), name.strip());
        }
    }

    // =====================================================================
    // Breakdown
    // =====================================================================

    private void breakdown() {
        plan.rebuilt(BREAKDOWN);
        int n = consultants.size();
        String[] days = { "B", "C", "D", "E", "F", "G", "H" };
        Map<String, Integer> totals = new LinkedHashMap<>();
        int top = 1;
        for (String[] block : BREAKDOWN_BLOCKS) {
            text(BREAKDOWN, "A", top, block[0], "A1");
            int heading = top + 1;
            text(BREAKDOWN, "A", heading, "CONSULTANTS", "A2");
            for (int d = 0; d < 7; d++) {
                text(BREAKDOWN, days[d], heading, DAY_HEADINGS.get(d), "B2");
            }
            text(BREAKDOWN, "I", heading, "TOTAL", "I2");
            int first = heading + 1;
            for (int k = 0; k < n; k++) {
                int row = first + k;
                text(BREAKDOWN, "A", row, consultants.get(k), "A3");
                for (int d = 0; d < 7; d++) {
                    formula(BREAKDOWN, days[d], row, productByConsultant(d + 1, block[1], "$A" + row), "B3");
                }
                formula(BREAKDOWN, "I", row, "SUM(B" + row + ":H" + row + ")", "I3");
            }
            int total = first + n;
            text(BREAKDOWN, "A", total, "TOTAL", "A2");
            for (int d = 0; d < 7; d++) {
                formula(BREAKDOWN, days[d], total,
                        n == 0 ? "0" : "SUM(" + days[d] + first + ":" + days[d] + (total - 1) + ")", "I14");
            }
            formula(BREAKDOWN, "I", total, "SUM(B" + total + ":H" + total + ")", "I14");
            totals.put(block[0], total);
            top = total + 2;
        }

        text(BREAKDOWN, "L", 1, "WEEKLY REPORT", "L1");
        text(BREAKDOWN, "M", 1, "BREAKDOWN", "M1");
        int row = 2;
        for (String[] line : BREAKDOWN_SUMMARY) {
            text(BREAKDOWN, "L", row, line[0], "L2");
            formula(BREAKDOWN, "M", row, "I" + totals.get(line[1]), "M2");
            row++;
        }
    }

    // =====================================================================

    /** 0 -> "A", 27 -> "AB". */
    static String letter(int column) {
        StringBuilder s = new StringBuilder();
        int c = column + 1;
        while (c > 0) {
            int rem = (c - 1) % 26;
            s.insert(0, (char) ('A' + rem));
            c = (c - 1) / 26;
        }
        return s.toString();
    }

}
