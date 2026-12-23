/** Saves a blob through a temporary link (CSV exports). */
export function downloadBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

/** RFC 4180 CSV text; every cell quoted. */
export function toCsv(header: readonly string[], rows: readonly (readonly (string | number | null | undefined)[])[]): string {
  const cell = (v: string | number | null | undefined) => `"${String(v ?? '').replaceAll('"', '""')}"`;
  return [header, ...rows].map((r) => r.map(cell).join(',')).join('\r\n');
}
