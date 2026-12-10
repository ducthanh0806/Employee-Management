import { requestBlob, requestJson, type BlobDownloadResult } from './employeeApi';

export type ImportEntityType =
  | 'employees'
  | 'departments'
  | 'positions'
  | 'holidays'
  | 'attendance'
  | 'payroll';

export interface ExcelImportError {
  rowNumber: number;
  identifier: string;
  message: string;
}

export interface ExcelImportResult {
  success: boolean;
  totalRows: number;
  createdCount: number;
  updatedCount: number;
  errorCount: number;
  errors: ExcelImportError[];
}

export async function downloadImportTemplate(type: ImportEntityType): Promise<BlobDownloadResult> {
  return requestBlob(
    `/import/${type}/template`,
    { method: 'GET' },
    { defaultFilename: `template-${type}.xlsx` },
  );
}

export async function importExcelFile(
  type: ImportEntityType,
  file: File,
): Promise<ExcelImportResult> {
  const formData = new FormData();
  formData.append('file', file);
  return requestJson<ExcelImportResult>(`/import/${type}`, {
    method: 'POST',
    body: formData,
  });
}
