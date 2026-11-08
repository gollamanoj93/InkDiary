/**
 * A minimal PDF writer: one JPEG image per page, embedded as-is (DCTDecode), so nothing is
 * re-encoded. Pages are sized like A4 paper on their longer side, keeping each image's shape.
 */

export interface PdfImagePage {
  jpeg: Uint8Array<ArrayBuffer>;
  /** Pixel size of the JPEG. */
  width: number;
  height: number;
}

/** A4's longer side in PDF points (1/72 inch). */
const A4_LONG_SIDE = 841.89;

export function buildPdf(pages: PdfImagePage[], title: string): Blob {
  if (!pages.length) throw new Error('A PDF needs at least one page.');
  const encoder = new TextEncoder();
  const parts: Uint8Array<ArrayBuffer>[] = [];
  const offsets: number[] = [];
  let length = 0;

  const write = (data: string | Uint8Array<ArrayBuffer>) => {
    const bytes = typeof data === 'string' ? encoder.encode(data) : data;
    parts.push(bytes);
    length += bytes.length;
  };
  const object = (id: number, body: string) => {
    offsets[id] = length;
    write(`${id} 0 obj\n${body}\nendobj\n`);
  };

  // Header, plus a comment of high bytes so tools treat the file as binary.
  write('%PDF-1.4\n');
  write(new Uint8Array([0x25, 0xe2, 0xe3, 0xcf, 0xd3, 0x0a]));

  const pageIds = pages.map((_, i) => 4 + i * 3);
  object(1, '<< /Type /Catalog /Pages 2 0 R >>');
  object(2, `<< /Type /Pages /Count ${pages.length} /Kids [${pageIds.map((id) => `${id} 0 R`).join(' ')}] >>`);
  object(3, `<< /Title ${pdfText(title)} /Producer (Inkfold DocScanner) /CreationDate (${pdfDate(new Date())}) >>`);

  pages.forEach((page, i) => {
    const [pageId, contentId, imageId] = [pageIds[i], pageIds[i] + 1, pageIds[i] + 2];
    const scale = A4_LONG_SIDE / Math.max(page.width, page.height);
    const w = (page.width * scale).toFixed(2);
    const h = (page.height * scale).toFixed(2);
    object(pageId,
      `<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${w} ${h}] ` +
      `/Resources << /XObject << /Im0 ${imageId} 0 R >> /ProcSet [/PDF /ImageC] >> /Contents ${contentId} 0 R >>`);
    const drawing = `q ${w} 0 0 ${h} 0 0 cm /Im0 Do Q`;
    object(contentId, `<< /Length ${drawing.length} >>\nstream\n${drawing}\nendstream`);

    offsets[imageId] = length;
    write(`${imageId} 0 obj\n<< /Type /XObject /Subtype /Image /Width ${page.width} /Height ${page.height} ` +
      `/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${page.jpeg.length} >>\nstream\n`);
    write(page.jpeg);
    write('\nendstream\nendobj\n');
  });

  const count = 4 + pages.length * 3;
  const xrefOffset = length;
  let xref = `xref\n0 ${count}\n0000000000 65535 f \n`;
  for (let id = 1; id < count; id++) xref += `${String(offsets[id]).padStart(10, '0')} 00000 n \n`;
  write(xref);
  write(`trailer\n<< /Size ${count} /Root 1 0 R /Info 3 0 R >>\nstartxref\n${xrefOffset}\n%%EOF\n`);

  return new Blob(parts, { type: 'application/pdf' });
}

/** Any text (including non-Latin) as a UTF-16BE hex string, which needs no escaping. */
function pdfText(text: string): string {
  let hex = 'FEFF';
  for (let i = 0; i < text.length; i++) hex += text.charCodeAt(i).toString(16).padStart(4, '0').toUpperCase();
  return `<${hex}>`;
}

function pdfDate(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `D:${d.getFullYear()}${p(d.getMonth() + 1)}${p(d.getDate())}${p(d.getHours())}${p(d.getMinutes())}${p(d.getSeconds())}`;
}
