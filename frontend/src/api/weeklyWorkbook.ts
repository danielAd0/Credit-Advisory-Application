import { apiFileNamed } from './http';
import { saveFile } from './download';

/**
 * GET /api/reports/weeks/{weekStarting}/workbook.xlsx (ADMIN only): the week in
 * the business's own workbook layout, with full ID numbers. The server refuses it
 * (403 auth:reauthentication-required) unless the admin re-entered their password
 * in the last few minutes (idReveal.confirmPassword). Returns the saved file name.
 */
export async function downloadWeekWorkbook(weekStarting: string): Promise<string> {
  const { blob, fileName } = await apiFileNamed(`/api/reports/weeks/${weekStarting}/workbook.xlsx`);
  const name = fileName ?? `weekly-workbook-${weekStarting}.xlsx`;
  saveFile(blob, name);
  return name;
}
