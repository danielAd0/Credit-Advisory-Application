package za.co.mafori.creditadvisory.report;

import static za.co.mafori.creditadvisory.audit.AuditLogWriter.meta;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.mafori.creditadvisory.audit.AuditLogWriter;
import za.co.mafori.creditadvisory.common.idnumber.IdNumberProtector;
import za.co.mafori.creditadvisory.imports.register.ImportDictionaryLoader;
import za.co.mafori.creditadvisory.report.workbook.HeaderLookup;
import za.co.mafori.creditadvisory.report.workbook.WeekSales;
import za.co.mafori.creditadvisory.report.workbook.WeeklyWorkbookWriter;

/**
 * The week as an Excel workbook in the business's own layout
 * (docs/weekly-workbook-export-design.md). ADMIN only (checked in the
 * controller): the day sheets hold clients' full ID numbers.
 *
 * <p>
 * The rows are the same ones the Reports page counts: every transaction of the
 * week that an import has not replaced, with the same quotation and banked
 * figures (v_transaction_totals). Every export is audited
 * (WEEKLY_WORKBOOK_EXPORTED), never with an ID number or a name.
 */
@Service
public class WeeklyWorkbookExportService {

    public static final String AUDIT_ACTION = "WEEKLY_WORKBOOK_EXPORTED";
    static final String TEMPLATE = "export/weekly-register-template.xlsx";

    /** The finished file and the name the browser should save it as. */
    public record WorkbookFile(String fileName, byte[] content) {
    }

    private final JdbcTemplate jdbc;
    private final ReportService reports;
    private final IdNumberProtector protector;
    private final ImportDictionaryLoader dictionary;
    private final AuditLogWriter audit;

    public WeeklyWorkbookExportService(JdbcTemplate jdbc, ReportService reports, IdNumberProtector protector,
            ImportDictionaryLoader dictionary, AuditLogWriter audit) {
        this.jdbc = jdbc;
        this.reports = reports;
        this.protector = protector;
        this.dictionary = dictionary;
        this.audit = audit;
    }

    @Transactional
    public WorkbookFile export(String rawWeekStarting) {
        LocalDate monday = ReportService.parseWeekStarting(rawWeekStarting);
        long weekId = reports.findWeekWithSales(monday);

        WeekSales week = load(weekId, monday);
        byte[] content;
        try (InputStream template = new ClassPathResource(TEMPLATE).getInputStream()) {
            content = WeeklyWorkbookWriter.write(template, week, HeaderLookup.of(dictionary.load()));
        } catch (IOException e) {
            throw new UncheckedIOException("The workbook template could not be read", e);
        }

        long consultants = week.sales().stream().map(WeekSales.Sale::consultant).distinct().count();
        audit.record(AUDIT_ACTION, null, null,
                meta("weekStarting", monday.toString(), "rows", week.sales().size(), "consultants", consultants));
        return new WorkbookFile(fileName(monday), content);
    }

    /** "Credit Advisory Online Dashboard (14 - 18 Sep 2026).xlsx", Monday to Friday as the business names it. */
    static String fileName(LocalDate monday) {
        LocalDate friday = monday.plusDays(4);
        DateTimeFormatter day = DateTimeFormatter.ofPattern("dd", Locale.ROOT);
        DateTimeFormatter full = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
        String from = monday.getMonth() == friday.getMonth()
                ? monday.format(day)
                : monday.format(DateTimeFormatter.ofPattern(
                        monday.getYear() == friday.getYear() ? "dd MMM" : "dd MMM yyyy", Locale.ENGLISH));
        return "Credit Advisory Online Dashboard (" + from + " - " + friday.format(full) + ").xlsx";
    }

    private WeekSales load(long weekId, LocalDate monday) {
        Map<Long, Map<String, BigDecimal>> products = new HashMap<>();
        jdbc.query("""
                select l.transaction_id, p.code, sum(l.amount) as amount
                from client_transaction_lines l
                         join products p on p.id = l.product_id
                         join client_transactions t on t.id = l.transaction_id
                where t.reporting_week_id = ? and t.superseded_by_import_job_id is null
                group by l.transaction_id, p.code
                order by l.transaction_id, min(l.id)
                """, rs -> {
            products.computeIfAbsent(rs.getLong(1), id -> new LinkedHashMap<>())
                    .put(rs.getString(2), rs.getBigDecimal(3));
        }, weekId);

        List<WeekSales.Sale> sales = jdbc.query("""
                select t.id, t.day_of_week, t.transaction_date, c.first_name, c.last_name, c.id_number_encrypted,
                       tt.quotation_total, tt.banked_total, t.amount_to_client, t.third_party_settlement,
                       pt.name as payment_term, e.name as employer, s.name as structure,
                       coalesce(k.full_name, nullif(trim(t.source_consultant_name), ''), 'NO CONSULTANT') as consultant,
                       t.primary_structure_budget_list, t.primary_structure_loan_amount,
                       t.secondary_structure_budget_list, t.secondary_structure_loan_amount
                from client_transactions t
                         join v_transaction_totals tt on tt.transaction_id = t.id
                         join clients c on c.id = t.client_id
                         left join consultants k on k.id = t.consultant_id
                         left join payment_terms pt on pt.id = t.payment_term_id
                         left join employers e on e.id = t.employer_id
                         left join structures s on s.id = t.structure_id
                where t.reporting_week_id = ? and t.superseded_by_import_job_id is null
                order by t.day_of_week, t.source_row_number nulls last, t.id
                """, (rs, n) -> new WeekSales.Sale(
                rs.getInt("day_of_week"),
                rs.getObject("transaction_date", LocalDate.class),
                rs.getString("first_name"),
                rs.getString("last_name"),
                protector.decrypt(rs.getBytes("id_number_encrypted")).value(),
                products.getOrDefault(rs.getLong("id"), Map.of()),
                rs.getBigDecimal("quotation_total"),
                rs.getBigDecimal("banked_total"),
                rs.getBigDecimal("amount_to_client"),
                rs.getBigDecimal("third_party_settlement"),
                rs.getString("payment_term"),
                rs.getString("employer"),
                rs.getString("structure"),
                rs.getString("consultant"),
                rs.getString("primary_structure_budget_list"),
                rs.getBigDecimal("primary_structure_loan_amount"),
                rs.getString("secondary_structure_budget_list"),
                rs.getBigDecimal("secondary_structure_loan_amount")), weekId);

        Map<Integer, BigDecimal> dailyTargets = new HashMap<>();
        jdbc.query("""
                select day_of_week, daily_quotation_target from v_week_daily_summary
                where reporting_week_id = ? and daily_quotation_target is not null
                """, rs -> {
            dailyTargets.put(rs.getInt(1), rs.getBigDecimal(2));
        }, weekId);
        List<BigDecimal> weekly = jdbc.queryForList(
                "select weekly_quotation_target from v_week_totals where reporting_week_id = ?", BigDecimal.class,
                weekId);

        Map<String, String> productNames = new HashMap<>();
        jdbc.query("select code, name from products", rs -> {
            productNames.put(rs.getString(1), rs.getString(2));
        });
        List<String> structures = jdbc.queryForList(
                "select name from structures where active order by name", String.class);

        return new WeekSales(monday, sales, dailyTargets, weekly.isEmpty() ? null : weekly.get(0), productNames,
                structures);
    }
}
