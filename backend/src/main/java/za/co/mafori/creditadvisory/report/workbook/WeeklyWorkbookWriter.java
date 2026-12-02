package za.co.mafori.creditadvisory.report.workbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import za.co.mafori.creditadvisory.report.workbook.WorkbookPlan.Formula;
import za.co.mafori.creditadvisory.report.workbook.WorkbookPlan.StyleRef;

/**
 * Applies a WorkbookPlan to the blank template
 * (resources/export/weekly-register-template.xlsx) and returns the finished
 * .xlsx. All the thinking is in WeeklyWorkbookPlanner; this class only uses
 * Apache POI's basic cell, style and formula calls.
 */
public final class WeeklyWorkbookWriter {

    private static final String DATE_FORMAT = "dd/mm/yyyy";

    private WeeklyWorkbookWriter() {
    }

    public static byte[] write(InputStream template, WeekSales week, HeaderLookup lookup) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(template)) {
            WorkbookPlan plan = WeeklyWorkbookPlanner.plan(week, headings(workbook), lookup);

            // Styles first: Report and Breakdown are cleared below, and day rows overwrite row 2.
            Map<StyleRef, CellStyle> styles = styles(workbook, plan);
            for (String sheet : plan.rebuiltSheets()) {
                clear(workbook.getSheet(sheet));
            }
            for (WorkbookPlan.Cell cell : plan.cells()) {
                write(workbook, cell, styles.get(cell.style()));
            }
            plan.autoFilters().forEach((sheet, filter) -> workbook.getSheet(sheet).setAutoFilter(
                    new CellRangeAddress(0, filter.lastRow() - 1, 0,
                            CellReference.convertColStringToIndex(filter.lastColumn()))));

            // No cached results are written: Excel calculates every formula on opening.
            workbook.setForceFormulaRecalculation(true);
            ByteArrayOutputStream out = new ByteArrayOutputStream(256 * 1024);
            workbook.write(out);
            return ChartRangeRewriter.rewrite(out.toByteArray(), plan.chartRanges());
        }
    }

    /** Each day sheet's heading row, column A first. */
    private static Map<String, List<String>> headings(XSSFWorkbook workbook) {
        Map<String, List<String>> headings = new LinkedHashMap<>();
        for (String name : WeeklyWorkbookPlanner.DAY_SHEETS) {
            XSSFSheet sheet = workbook.getSheet(name);
            List<String> row = new ArrayList<>();
            Row first = sheet == null ? null : sheet.getRow(0);
            if (first != null) {
                for (int c = 0; c < first.getLastCellNum(); c++) {
                    Cell cell = first.getCell(c);
                    row.add(cell != null && cell.getCellType() == CellType.STRING ? cell.getStringCellValue() : null);
                }
            }
            headings.put(name, row);
        }
        return headings;
    }

    /** The template style each StyleRef points at, read before anything changes. */
    private static Map<StyleRef, CellStyle> styles(XSSFWorkbook workbook, WorkbookPlan plan) {
        Map<StyleRef, CellStyle> styles = new HashMap<>();
        Map<CellStyle, CellStyle> dated = new HashMap<>();
        for (WorkbookPlan.Cell cell : plan.cells()) {
            StyleRef ref = cell.style();
            if (ref == null || styles.containsKey(ref)) {
                continue;
            }
            CellStyle style = templateStyle(workbook, ref);
            if (ref.date()) {
                style = asDate(workbook, style, dated);
            }
            styles.put(ref, style);
        }
        return styles;
    }

    private static CellStyle templateStyle(XSSFWorkbook workbook, StyleRef ref) {
        XSSFSheet sheet = workbook.getSheet(ref.sheet());
        if (sheet == null) {
            return null;
        }
        CellReference at = new CellReference(ref.cell());
        Row row = sheet.getRow(at.getRow());
        Cell cell = row == null ? null : row.getCell(at.getCol());
        return cell == null ? null : cell.getCellStyle();
    }

    /** The same look, shown as a date (Saturday's template row has no date format). */
    private static CellStyle asDate(XSSFWorkbook workbook, CellStyle style, Map<CellStyle, CellStyle> dated) {
        if (style != null && DateUtil.isADateFormat(style.getDataFormat(), style.getDataFormatString())) {
            return style;
        }
        return dated.computeIfAbsent(style, s -> {
            CellStyle copy = workbook.createCellStyle();
            if (s != null) {
                copy.cloneStyleFrom(s);
            }
            copy.setDataFormat(workbook.createDataFormat().getFormat(DATE_FORMAT));
            return copy;
        });
    }

    /** Removes every row and merged cell; column widths stay. */
    private static void clear(XSSFSheet sheet) {
        for (int i = sheet.getNumMergedRegions() - 1; i >= 0; i--) {
            sheet.removeMergedRegion(i);
        }
        List<Row> rows = new ArrayList<>();
        sheet.forEach(rows::add);
        rows.forEach(sheet::removeRow);
    }

    private static void write(XSSFWorkbook workbook, WorkbookPlan.Cell planned, CellStyle style) {
        XSSFSheet sheet = workbook.getSheet(planned.sheet());
        int rowIndex = planned.row() - 1;
        int column = CellReference.convertColStringToIndex(planned.column());
        Row row = sheet.getRow(rowIndex);
        if (row == null) {
            row = sheet.createRow(rowIndex);
        }
        Cell cell = row.getCell(column);
        if (cell == null) {
            cell = row.createCell(column);
        }
        Object value = planned.value();
        if (value instanceof String text) {
            cell.setCellValue(text);
        } else if (value instanceof BigDecimal number) {
            cell.setCellValue(number.doubleValue());
        } else if (value instanceof Long number) {
            cell.setCellValue(number.doubleValue());
        } else if (value instanceof LocalDate date) {
            cell.setCellValue(date);
        } else if (value instanceof Formula formula) {
            cell.setCellFormula(formula.text());
        } else {
            cell.setBlank();
        }
        if (style != null) {
            cell.setCellStyle(style);
        }
    }
}
