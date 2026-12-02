# Weekly workbook export: design

Status: built. Stage 1: the template. Stage 2: the export, the endpoint and the Reports page button.
Decided 1 December 2026 with Sifiso.

The admin can download any week as an Excel workbook that looks like the business's own weekly register
(`Credit Advisory Online Dashboard (dd - dd Mon yyyy).xlsx`): the same sheets, columns, headings, colours,
column widths and Dashboard charts. It is rebuilt from the database.

## Decisions

| Question | Decision |
| --- | --- |
| How faithful? | **Same look, correct maths.** The layout is copied from the business's workbook of 09 - 13 November 2026. Every total is a new, correct formula. Report and Breakdown get one row per consultant, however many there are (the original only has room for 11) |
| ID numbers | **Full**, as in the spreadsheet. **Admin only.** Each download is audited (`WEEKLY_WORKBOOK_EXPORTED`: week, rows, never an ID number) |
| Data source | The week's `client_transactions` (imported and typed-in, not the replaced typed-in ones), with their lines, employer, structure, payment term and consultant |
| Totals | Excel formulas, written by the export and calculated when the file is opened (`setForceFormulaRecalculation(true)`), so a reader can click a cell and see how it is made, as in the original |

## The template

`backend/src/main/resources/export/weekly-register-template.xlsx` (80 KB) is the business's workbook with
**every data row, name, ID number, phone number, figure, formula, cached value, data validation, printer
setting, SharePoint field and author name removed.** Kept: all 20 sheets in their order and visibility (10
empty hidden sheets included), styles, colours, fonts, borders, column widths, row heights, freeze panes,
auto-filters, merged cells, every heading, and the 12 Dashboard charts (their cell ranges, without cached
values).

How it was checked (1 December 2026): every name, surname, ID number, phone number, employer and consultant
in the real file (1,081 strings, 506 numbers) was searched for in every part of the template. No ID or phone
number, consultant name or figure is left. Two words match by coincidence: a font name in the standard Office
theme, and one word of a budget structure's name (a product label, not a person).

Never replace the template with a real workbook. To change the layout, edit the template in Excel, then run
the same check.

## Day sheets

One sheet per day of the reporting week. The names are kept exactly as in the original, including
**"Wednsday"** and **"GROECRY"**: people and the charts know them by those names.

Row 1 is the heading row (styled, filtered). Row 2 in the template is an empty styled row: its cell styles
are the styles for every data row. Data starts in row 2, one row per transaction, sorted by consultant then
client surname.

| Column header | Filled from |
| --- | --- |
| DATE | `transaction_date`, as a real date, format `dd/mm/yyyy` |
| NAME, SURNAME | the client |
| ID NUMBER | the client's full ID number, as text (keeps the leading zero) |
| a product heading (COMBO, IVC, INSURANCE, ...) | that product's line amount. The column is the one whose heading matches the product's import heading (`import_header_aliases`) |
| QUOTATION | formula: the sum of that row's product columns whose product **counts toward quotation** |
| BANKED | formula: the sum of that row's product columns whose product **counts toward banked** |
| AMOUNT TO CLIENT, 3RD PARTY SETTLEMENT | `amount_to_client`, `third_party_settlement` |
| PAYMENT TERM, EMPLOYER, STRUCTURE, CONSULTANT | names from the catalogue and consultant records |
| PRIMARY / SECONDARY STRUCTURE BUDGET LIST, ... LOAN AMOUNT | the four structure columns, as values |
| an unnamed column (V on Mon/Tue, M on Sat/Sun) | left empty, as in the original |

Columns per day (from the template):

| Day | Columns |
| --- | --- |
| Monday, Tuesday | A DATE, B NAME, C SURNAME, D ID NUMBER, E QUOTATION, F COMBO, G IVC, H INSURANCE, I MAFORI CARD, J MAFORI VOUCHER, K CREDIT RESCUE, L CREDIT REPAIR, M CREDIT REPAIR DEBIT ORDER, N SPEED SERVICE, O CASH ADVANCE LITE, P GROCERY, Q INSURANCE, R HOUSING ADMIN, S MAFORI WELLNESS, T VOLUTARY DISTRIBUTION, U AMOUNT TO CLIENT, V (blank), W 3RD PARTY SETTLEMENT, X BANKED, Y PAYMENT TERM, Z EMPLOYER, AA STRUCTURE, AB CONSULTANT, AC-AF structure lists and amounts |
| Wednsday, Friday | as Monday without the second INSURANCE and the blank column: ... P GROCERY, Q HOUSING ADMIN, R MAFORI WELLNESS, S VOLUTARY DISTRIBUTION, T AMOUNT TO CLIENT, U 3RD PARTY SETTLEMENT, V BANKED, W PAYMENT TERM, X EMPLOYER, Y STRUCTURE, Z CONSULTANT, AA-AD |
| Thursday | as Wednsday without HOUSING ADMIN: ... Q MAFORI WELLNESS, R VOLUTARY DISTRIBUTION, S AMOUNT TO CLIENT, T 3RD PARTY SETTLEMENT, U BANKED, V PAYMENT TERM, W EMPLOYER, X STRUCTURE, Y CONSULTANT, Z-AC |
| Saturday | A-E as Monday, F COMBO, G IVC, H MAFORI VOUCHER, I CREDIT RESCUE, J CREDIT REPAIR, K CREDIT REPAIR DEBIT ORDER, L SPEED SERVICE, M (blank), N GROECRY, O CASH ADVANCE LITE, P HOUSING ADMIN, Q MAFORI WELLNESS, R AMOUNT TO CLIENT, S 3RD PARTY SETTLEMENT, T BANKED, U PAYMENT TERM, V EMPLOYER, W STRUCTURE, X CONSULTANT, Y-AB |
| Sunday | as Saturday, but O HOUSING ADMIN, P POLICY REPLACEMENT, Q AMOUNT TO CLIENT, R 3RD PARTY SETTLEMENT, S BANKED, T PAYMENT TERM, U EMPLOYER, V STRUCTURE, W CONSULTANT, X-AA |

Rules:

- Monday and Tuesday have **two INSURANCE columns** (H and Q). An insurance amount goes in **H**; Q stays
  empty.
- **A product with no column on that day** (for example MAFORI CARD on a Saturday) gets a new column after the
  last one, headed with the product's name in the heading style, so no amount is ever lost. QUOTATION and
  BANKED include it.
- The auto-filter covers the heading row and all data rows.

## Report sheet

Rebuilt from the template's styles, with the same blocks in the same order. In each block, the template's
11 name rows become **one row per consultant who sold that week** (sorted by name), followed by the TOTAL
row. Every block below moves down accordingly. Formulas use the day sheets' own CONSULTANT column (`<Day>!<col>`)
and the consultant's name in column B or G.

| Block (template rows) | What each cell is |
| --- | --- |
| Weekly summary (2-10): BANKED, QUOTATION, DAILY TARGET, NUMBER OF CLIENTS | BANKED = `SUM(<Day>!<BANKED col>)`; QUOTATION = `SUM(<Day>!<QUOTATION col>)`; NUMBER OF CLIENTS = `COUNTA(<Day>!<ID col>)-1` (counts text IDs too: the original's `COUNT` missed them); DAILY TARGET = "Target Reached" / "Target Not Reached" against **the week's daily target from the app** (`sales_targets`), not a typed 120 000 / 600 000 |
| Groceries (12-38) | per consultant per day: `SUMIF(<Day>!CONSULTANT, name, <Day>!GROCERY/GROECRY)`; TOTAL column and TOTAL row |
| Mafori Voucher (40-66) | the same with MAFORI VOUCHER |
| Number of clients / Quotations (69-123) | per consultant per day: `COUNTIF(<Day>!CONSULTANT, name)` and `SUMIF(..., QUOTATION)`; week totals per consultant and a TOTAL row. (The original counted one fixed person on every row.) |
| Housing (126-152) | the same with HOUSING ADMIN. (The original read GROCERY on Monday.) |
| Finance (154-156) | Quotations with VAT = the week's QUOTATION total; EXCL VAT = /1.15; VAT = the difference |
| Difference (159-161) | Quotation and Number of clients: the weekly summary minus the per-consultant totals (should be 0) |
| Budget by structure (163-207) | one row per structure in the app's catalogue (not the 20 typed in the template); per day `SUMIF(<Day>!PRIMARY BUDGET LIST, structure, PRIMARY LOAN AMOUNT) + SUMIF(<Day>!SECONDARY BUDGET LIST, structure, SECONDARY LOAN AMOUNT)`; weekly total ("TOTAL Budget Per Week") and a TOTAL row. The original's typed "TOTAL Budget <day>" tables are dropped: they only repeated these figures. (The original subtracted typed numbers and summed only half the rows.) |

## Breakdown sheet

Eight blocks: COMBO, CARD, ADVISORY, CREDIT RESCUE, CREDIT REPAIR, SPEED SERVICE, GROCERIES, POLICY
REPLACEMENT. Each: heading row, one row per consultant, then a TOTAL row (new: the original had none). Each cell is
`SUMIF(<Day>!CONSULTANT, $A<row>, <Day>!<product col>)` for Monday to Sunday, and `SUM` across. (The original
looked up the wrong row in several places, e.g. `A14` and `A26`.) Where a day has no column for that
product, the cell is 0.

The L:M summary (COMB0 ... POLICY REPLACEMENT with their weekly totals) feeds the two Breakdown charts: each
total is the TOTAL cell of its block.

## Dashboard charts

The 12 charts keep their type, look and position. Their ranges are rewritten to the new rows:

| Chart | Now points at | Becomes |
| --- | --- | --- |
| 2, 3, 7, 8 | Report weekly summary (rows 3-9) | unchanged (always 7 days) |
| 1, 4, 5, 6 | Report "Number of clients / Quotations" weekly rows 112-122 | the consultant rows of that block |
| 9, 10 | Report Groceries TOTAL rows 27-32 / 27-37 | the consultant rows of the Groceries total block |
| 11, 12 | Breakdown L2:M8 | unchanged |

Implementation: `ChartRangeRewriter` edits the saved file's `xl/charts/chartN.xml` parts directly: each
listed range in a `<c:f>` is replaced, and the cached values (`numCache`, `strCache`) are removed so Excel
rebuilds them on open. Everything else in the file is copied unchanged.

## Security

- `GET /api/reports/weeks/{weekStarting}/workbook.xlsx`: **ADMIN only** (`400` not a Monday, `404` no sales that week).
- Audit `WEEKLY_WORKBOOK_EXPORTED` with `weekStarting`, `rows`, `consultants`. Never an ID number or name.
- `Content-Disposition: attachment; filename="Credit Advisory Online Dashboard (dd - dd Mon yyyy).xlsx"`,
  `Cache-Control: no-store`.
- The admin enters their password before every download (the button always asks); the server also refuses the
  file unless the password was re-entered in the last 5 minutes (`RecentPasswordConfirmation`, the same check
  as revealing a full ID number).
- The file holds full ID numbers: the README team rules say it never goes into email or shared folders.
- Text from the register (names, employers, structures) is written as text cells, never as formulas.
- Formulas are recalculated when the file is opened (`setForceFormulaRecalculation`).

## Code

`report/workbook/`: `WeekSales` (the week's data), `WeeklyWorkbookPlanner` (pure Java: decides every cell,
formula, auto-filter and chart range as a `WorkbookPlan`), `WeeklyWorkbookWriter` (applies the plan to the
template with POI), `ChartRangeRewriter`. `report/WeeklyWorkbookExportService` loads the week and audits;
`ReportExportController` serves it.

## Tests (stage 2)

- `WeeklyWorkbookPlannerTest`, `ChartRangeRewriterTest` (unit) and `WeeklyWorkbookExportApiTest` (end to end).

- Uses the **fake** workbook generator's data only: import a fake week, export it, open the result with
  POI and check sheets, headings, a row's values, the ID kept as text with its leading zero, QUOTATION and
  BANKED formulas, one Report and one Breakdown formula per block, 12 consultants (more than the template's
  11), and the chart ranges.
- 403 for managers and consultants; one audit entry without ID numbers.
