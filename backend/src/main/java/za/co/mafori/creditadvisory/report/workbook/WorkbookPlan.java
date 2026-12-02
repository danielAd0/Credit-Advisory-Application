package za.co.mafori.creditadvisory.report.workbook;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every cell the export writes, worked out by WeeklyWorkbookPlanner without
 * Excel. WeeklyWorkbookWriter only applies it to the template.
 *
 * <p>
 * Rows are 1-based and columns are letters, as in Excel ("C", 14 is C14), so a
 * plan reads like the sheet it describes.
 */
public final class WorkbookPlan {

    /** An Excel formula, without the leading "=". */
    public record Formula(String text) {
    }

    /**
     * Where a cell takes its look from: a cell of the template, captured before
     * anything is changed. {@code date} makes sure the style shows a date.
     */
    public record StyleRef(String sheet, String cell, boolean date) {

        public static StyleRef of(String sheet, String cell) {
            return new StyleRef(sheet, cell, false);
        }

        public static StyleRef dateOf(String sheet, String cell) {
            return new StyleRef(sheet, cell, true);
        }
    }

    /**
     * One cell. {@code value} is a String, a java.math.BigDecimal, a Long, a
     * java.time.LocalDate, a Formula, or null (an empty cell that only takes the
     * style).
     */
    public record Cell(String sheet, String column, int row, Object value, StyleRef style) {

        public String ref() {
            return column + row;
        }
    }

    /** An auto-filter over the heading row and every data row of a sheet. */
    public record AutoFilter(String lastColumn, int lastRow) {
    }

    private final List<Cell> cells = new ArrayList<>();
    private final Map<String, String> chartRanges = new LinkedHashMap<>();
    private final Map<String, AutoFilter> autoFilters = new LinkedHashMap<>();
    private final List<String> rebuiltSheets = new ArrayList<>();

    void add(Cell cell) {
        cells.add(cell);
    }

    void chartRange(String templateRange, String newRange) {
        chartRanges.put(templateRange, newRange);
    }

    void autoFilter(String sheet, AutoFilter filter) {
        autoFilters.put(sheet, filter);
    }

    void rebuilt(String sheet) {
        rebuiltSheets.add(sheet);
    }

    /** In the order they were planned; a later cell at the same place wins. */
    public List<Cell> cells() {
        return Collections.unmodifiableList(cells);
    }

    /**
     * A chart range as the template writes it ("Report!$G$112:$G$122") to where
     * it now is. Ranges not listed stay as they are.
     */
    public Map<String, String> chartRanges() {
        return Collections.unmodifiableMap(chartRanges);
    }

    public Map<String, AutoFilter> autoFilters() {
        return Collections.unmodifiableMap(autoFilters);
    }

    /** Sheets whose template content is removed before the plan is written. */
    public List<String> rebuiltSheets() {
        return Collections.unmodifiableList(rebuiltSheets);
    }
}
