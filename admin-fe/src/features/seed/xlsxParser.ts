// Zero-dependency OOXML (.xlsx) workbook parser using ZIP Central Directory + DecompressionStream('deflate-raw').
// Supports cell values AND embedded images (both classic xl/drawings anchors and Excel 365 / Google Sheets "Place in Cell" xl/richData).

const textDecoder = new TextDecoder("utf-8");

export class XlsxParseError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "XlsxParseError";
  }
}

export interface EmbeddedSheetImage {
  rowNumber: number; // 1-based Excel row number
  colIndex: number;  // 0-based column index
  fileName: string;
  mimeType: string;
  bytes: Uint8Array;
}

export interface ParsedWorkbook {
  sheetNames: string[];
  sheets: Record<string, string[][]>;
  /** 1-based Excel row number for each row index in sheets[name] */
  sheetRowNumbers?: Record<string, number[]>;
  /** Images embedded inside each sheet (via Insert Picture -> Place in Cell or Place over Cells) */
  sheetImages?: Record<string, EmbeddedSheetImage[]>;
}

interface ZipEntry {
  name: string;
  compressionMethod: number;
  compressedSize: number;
  localHeaderOffset: number;
}

function findEndOfCentralDirectory(bytes: Uint8Array): number {
  const minOffset = Math.max(0, bytes.length - 65_557);
  for (let i = bytes.length - 22; i >= minOffset; i--) {
    if (
      bytes[i] === 0x50
      && bytes[i + 1] === 0x4b
      && bytes[i + 2] === 0x05
      && bytes[i + 3] === 0x06
    ) {
      return i;
    }
  }
  return -1;
}

function readZipEntries(bytes: Uint8Array): Map<string, ZipEntry> {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  const eocdOffset = findEndOfCentralDirectory(bytes);
  if (eocdOffset < 0) {
    throw new XlsxParseError("File không đúng định dạng Excel (.xlsx). Vui lòng tải và dùng file mẫu .xlsx.");
  }

  const totalEntries = view.getUint16(eocdOffset + 10, true);
  const centralDirOffset = view.getUint32(eocdOffset + 16, true);
  const entries = new Map<string, ZipEntry>();

  let offset = centralDirOffset;
  for (let i = 0; i < totalEntries; i++) {
    if (offset + 46 > bytes.length || view.getUint32(offset, true) !== 0x02014b50) {
      throw new XlsxParseError("Cấu trúc nén của file Excel bị hỏng.");
    }
    const compressionMethod = view.getUint16(offset + 10, true);
    const compressedSize = view.getUint32(offset + 20, true);
    const fileNameLen = view.getUint16(offset + 28, true);
    const extraLen = view.getUint16(offset + 30, true);
    const commentLen = view.getUint16(offset + 32, true);
    const localHeaderOffset = view.getUint32(offset + 42, true);
    const name = textDecoder.decode(bytes.subarray(offset + 46, offset + 46 + fileNameLen)).replace(/\\/g, "/");

    entries.set(name, { name, compressionMethod, compressedSize, localHeaderOffset });
    offset += 46 + fileNameLen + extraLen + commentLen;
  }

  return entries;
}

function getEntryCI(entries: ReadonlyMap<string, ZipEntry>, targetPath: string): ZipEntry | undefined {
  const direct = entries.get(targetPath);
  if (direct) return direct;
  const lower = targetPath.toLowerCase();
  for (const [key, entry] of entries.entries()) {
    if (key.toLowerCase() === lower) return entry;
  }
  return undefined;
}

async function inflateRaw(compressed: Uint8Array): Promise<Uint8Array> {
  if (typeof DecompressionStream === "undefined") {
    throw new XlsxParseError("Trình duyệt hiện tại không hỗ trợ giải nén file .xlsx (thiếu DecompressionStream).");
  }
  const stream = new DecompressionStream("deflate-raw");
  const writer = stream.writable.getWriter();
  const payload = new Uint8Array(compressed.byteLength);
  payload.set(compressed);
  void writer.write(payload);
  void writer.close();

  const reader = stream.readable.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    chunks.push(value);
    total += value.byteLength;
  }
  const merged = new Uint8Array(total);
  let pos = 0;
  for (const chunk of chunks) {
    merged.set(chunk, pos);
    pos += chunk.byteLength;
  }
  return merged;
}

async function extractEntryBytes(bytes: Uint8Array, entry: ZipEntry): Promise<Uint8Array> {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  const lh = entry.localHeaderOffset;
  if (lh + 30 > bytes.length || view.getUint32(lh, true) !== 0x04034b50) {
    throw new XlsxParseError(`Không thể đọc dữ liệu bên trong file Excel (${entry.name}).`);
  }
  const nameLen = view.getUint16(lh + 26, true);
  const extraLen = view.getUint16(lh + 28, true);
  const dataStart = lh + 30 + nameLen + extraLen;
  const raw = bytes.subarray(dataStart, dataStart + entry.compressedSize);

  if (entry.compressionMethod === 0) {
    return new Uint8Array(raw);
  }
  if (entry.compressionMethod === 8) {
    return inflateRaw(raw);
  }
  throw new XlsxParseError(`Phương thức nén không được hỗ trợ trong file Excel (${entry.compressionMethod}).`);
}

async function extractEntryText(bytes: Uint8Array, entry: ZipEntry): Promise<string> {
  return textDecoder.decode(await extractEntryBytes(bytes, entry));
}

function unescapeXml(value: string): string {
  return value
    .replace(/&#x([0-9a-fA-F]+);/g, (_, hex) => String.fromCodePoint(parseInt(hex, 16)))
    .replace(/&#(\d+);/g, (_, dec) => String.fromCodePoint(parseInt(dec, 10)))
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, "\"")
    .replace(/&apos;/g, "'")
    .replace(/&amp;/g, "&");
}

function parseAttributes(tag: string): Record<string, string> {
  const attrs: Record<string, string> = {};
  const regex = /([a-zA-Z0-9_:-]+)\s*=\s*"([^"]*)"/g;
  let match: RegExpExecArray | null;
  while ((match = regex.exec(tag)) !== null) {
    attrs[match[1]] = unescapeXml(match[2]);
  }
  return attrs;
}

function extractTextTags(xmlFragment: string): string {
  const parts: string[] = [];
  const regex = /<t(?:\s[^>]*)?>([\s\S]*?)<\/t>/g;
  let match: RegExpExecArray | null;
  while ((match = regex.exec(xmlFragment)) !== null) {
    parts.push(unescapeXml(match[1]));
  }
  return parts.join("");
}

function parseSharedStrings(xml: string): string[] {
  const strings: string[] = [];
  const siRegex = /<si(?:\s[^>]*)?>([\s\S]*?)<\/si>/g;
  let match: RegExpExecArray | null;
  while ((match = siRegex.exec(xml)) !== null) {
    strings.push(extractTextTags(match[1]));
  }
  return strings;
}

function colRefToIndex(ref: string): number {
  const letters = ref.replace(/[^A-Z]/gi, "").toUpperCase();
  let index = 0;
  for (let i = 0; i < letters.length; i++) {
    index = index * 26 + (letters.charCodeAt(i) - 64);
  }
  return Math.max(0, index - 1);
}

function resolveRelativePath(baseFilePath: string, target: string): string {
  const cleaned = target.replace(/\\/g, "/");
  if (cleaned.startsWith("/")) return cleaned.replace(/^\/+/, "");
  const baseParts = baseFilePath.split("/");
  baseParts.pop(); // remove filename
  for (const seg of cleaned.split("/")) {
    if (!seg || seg === ".") continue;
    if (seg === "..") baseParts.pop();
    else baseParts.push(seg);
  }
  return baseParts.join("/");
}

function relsPathFor(filePath: string): string {
  const idx = filePath.lastIndexOf("/");
  if (idx < 0) return `_rels/${filePath}.rels`;
  return `${filePath.slice(0, idx)}/_rels/${filePath.slice(idx + 1)}.rels`;
}

function parseRelationships(xml: string, ownerFilePath: string): Map<string, string> {
  const map = new Map<string, string>();
  const regex = /<Relationship\b([^>]*?)\/?>/g;
  let match: RegExpExecArray | null;
  while ((match = regex.exec(xml)) !== null) {
    const attrs = parseAttributes(match[1]);
    if (attrs.Id && attrs.Target) {
      map.set(attrs.Id, resolveRelativePath(ownerFilePath, attrs.Target));
    }
  }
  return map;
}

function mimeTypeFromFileName(path: string): string | null {
  const lower = path.toLowerCase();
  if (lower.endsWith(".png")) return "image/png";
  if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
  if (lower.endsWith(".webp")) return "image/webp";
  if (lower.endsWith(".gif")) return "image/gif";
  return null;
}

interface RichDataContext {
  /** Maps 1-based cell vm attribute -> media zip path (e.g. "xl/media/image1.png") */
  vmToMediaPath: Map<number, string>;
}

async function parseRichDataImages(bytes: Uint8Array, entries: ReadonlyMap<string, ZipEntry>): Promise<RichDataContext> {
  const vmToMediaPath = new Map<number, string>();

  const metaEntry = getEntryCI(entries, "xl/metadata.xml");
  const rvEntry = getEntryCI(entries, "xl/richData/rdrichvalue.xml");
  const rvRelEntry = getEntryCI(entries, "xl/richData/richValueRel.xml");
  if (!metaEntry || !rvEntry || !rvRelEntry) {
    return { vmToMediaPath };
  }

  const rvRelRelsEntry = getEntryCI(entries, relsPathFor(rvRelEntry.name));
  if (!rvRelRelsEntry) return { vmToMediaPath };

  const [metaXml, rvXml, rvRelXml, rvRelRelsXml] = await Promise.all([
    extractEntryText(bytes, metaEntry),
    extractEntryText(bytes, rvEntry),
    extractEntryText(bytes, rvRelEntry),
    extractEntryText(bytes, rvRelRelsEntry),
  ]);

  // 1. richValueRel.xml.rels: rId -> xl/media/imageX.png
  const rIdToMedia = parseRelationships(rvRelRelsXml, rvRelEntry.name);

  // 2. richValueRel.xml: ordered list of <rel r:id="rId1"/>
  const relMediaByIndex: string[] = [];
  const relTagRegex = /<rel\b([^>]*?)\/?>/g;
  let relTag: RegExpExecArray | null;
  while ((relTag = relTagRegex.exec(rvRelXml)) !== null) {
    const attrs = parseAttributes(relTag[1]);
    const rId = attrs["r:id"] ?? attrs.id ?? "";
    relMediaByIndex.push(rIdToMedia.get(rId) ?? "");
  }

  // 3. rdrichvalue.xml: each <rv> contains <v> elements; first integer <v> indexes into relMediaByIndex
  const rvToMedia: string[] = [];
  const rvRegex = /<rv\b[^>]*>([\s\S]*?)<\/rv>/g;
  let rvMatch: RegExpExecArray | null;
  while ((rvMatch = rvRegex.exec(rvXml)) !== null) {
    const firstV = /<v[^>]*>(\d+)<\/v>/.exec(rvMatch[1]);
    const relIdx = firstV ? Number(firstV[1]) : -1;
    rvToMedia.push(relIdx >= 0 && relIdx < relMediaByIndex.length ? relMediaByIndex[relIdx] : "");
  }

  // 4. metadata.xml: <valueMetadata> -> each <bk><rc t="..." v="..."/></bk>, 1-based index matches cell vm="..."
  const vmSection = /<valueMetadata\b[^>]*>([\s\S]*?)<\/valueMetadata>/.exec(metaXml);
  if (vmSection) {
    const bkRegex = /<bk\b[^>]*>([\s\S]*?)<\/bk>/g;
    let bkMatch: RegExpExecArray | null;
    let vmIndex = 1;
    while ((bkMatch = bkRegex.exec(vmSection[1])) !== null) {
      const rcMatch = /<rc\b([^>]*?)\/?>/.exec(bkMatch[1]);
      if (rcMatch) {
        const attrs = parseAttributes(rcMatch[1]);
        const rvIdx = Number(attrs.v);
        if (Number.isInteger(rvIdx) && rvIdx >= 0 && rvIdx < rvToMedia.length && rvToMedia[rvIdx]) {
          vmToMediaPath.set(vmIndex, rvToMedia[rvIdx]);
        }
      }
      vmIndex++;
    }
  }

  return { vmToMediaPath };
}

async function extractDrawingImages(
  bytes: Uint8Array,
  entries: ReadonlyMap<string, ZipEntry>,
  sheetPath: string,
  sheetXml: string,
): Promise<EmbeddedSheetImage[]> {
  const images: EmbeddedSheetImage[] = [];
  const sheetRelsEntry = getEntryCI(entries, relsPathFor(sheetPath));
  if (!sheetRelsEntry) return images;

  const sheetRels = parseRelationships(await extractEntryText(bytes, sheetRelsEntry), sheetPath);
  const drawingRegex = /<drawing\b([^>]*?)\/?>/g;
  let dMatch: RegExpExecArray | null;

  while ((dMatch = drawingRegex.exec(sheetXml)) !== null) {
    const attrs = parseAttributes(dMatch[1]);
    const rId = attrs["r:id"] ?? attrs.id;
    if (!rId) continue;

    const drawingPath = sheetRels.get(rId);
    if (!drawingPath) continue;
    const drawingEntry = getEntryCI(entries, drawingPath);
    const drawingRelsEntry = getEntryCI(entries, relsPathFor(drawingPath));
    if (!drawingEntry || !drawingRelsEntry) continue;

    const [drawingXml, drawingRelsXml] = await Promise.all([
      extractEntryText(bytes, drawingEntry),
      extractEntryText(bytes, drawingRelsEntry),
    ]);
    const drawingRels = parseRelationships(drawingRelsXml, drawingEntry.name);

    const anchorRegex = /<(?:[a-zA-Z0-9_]+:)?(?:twoCellAnchor|oneCellAnchor)\b[^>]*>([\s\S]*?)<\/(?:[a-zA-Z0-9_]+:)?(?:twoCellAnchor|oneCellAnchor)>/g;
    let aMatch: RegExpExecArray | null;
    while ((aMatch = anchorRegex.exec(drawingXml)) !== null) {
      const body = aMatch[1];
      const fromMatch = /<(?:[a-zA-Z0-9_]+:)?from>([\s\S]*?)<\/(?:[a-zA-Z0-9_]+:)?from>/.exec(body);
      const blipMatch = /<(?:[a-zA-Z0-9_]+:)?blip\b([^>]*?)\/?>/.exec(body);
      if (!fromMatch || !blipMatch) continue;

      const colMatch = /<(?:[a-zA-Z0-9_]+:)?col>(\d+)<\/(?:[a-zA-Z0-9_]+:)?col>/.exec(fromMatch[1]);
      const rowMatch = /<(?:[a-zA-Z0-9_]+:)?row>(\d+)<\/(?:[a-zA-Z0-9_]+:)?row>/.exec(fromMatch[1]);
      const blipAttrs = parseAttributes(blipMatch[1]);
      const embedId = blipAttrs["r:embed"] ?? blipAttrs.embed;
      if (!colMatch || !rowMatch || !embedId) continue;

      const mediaPath = drawingRels.get(embedId);
      if (!mediaPath) continue;
      const mediaEntry = getEntryCI(entries, mediaPath);
      if (!mediaEntry) continue;
      const mimeType = mimeTypeFromFileName(mediaEntry.name);
      if (!mimeType) continue;

      const imgBytes = await extractEntryBytes(bytes, mediaEntry);
      const fileName = mediaEntry.name.split("/").pop() || "dish-image.png";
      images.push({
        rowNumber: Number(rowMatch[1]) + 1,
        colIndex: Number(colMatch[1]),
        fileName,
        mimeType,
        bytes: imgBytes,
      });
    }
  }

  return images;
}

interface ParsedWorksheet {
  rows: string[][];
  rowNumbers: number[];
  vmImages: Array<{ rowNumber: number; colIndex: number; mediaPath: string }>;
}

function parseWorksheet(
  xml: string,
  sharedStrings: readonly string[],
  richData: RichDataContext,
): ParsedWorksheet {
  const rows: string[][] = [];
  const rowNumbers: number[] = [];
  const vmImages: Array<{ rowNumber: number; colIndex: number; mediaPath: string }> = [];
  const rowRegex = /<row\b([^>]*)>([\s\S]*?)<\/row>/g;
  let rowMatch: RegExpExecArray | null;
  let fallbackRowNum = 1;

  while ((rowMatch = rowRegex.exec(xml)) !== null) {
    const rowAttrs = parseAttributes(rowMatch[1]);
    const rowNumber = rowAttrs.r && Number.isInteger(Number(rowAttrs.r)) ? Number(rowAttrs.r) : fallbackRowNum;
    fallbackRowNum = rowNumber + 1;

    const rowBody = rowMatch[2];
    const rowCells: string[] = [];
    const cellRegex = /<c\b([^>]*?)(?:\/>|>([\s\S]*?)<\/c>)/g;
    let cellMatch: RegExpExecArray | null;
    let fallbackCol = 0;

    while ((cellMatch = cellRegex.exec(rowBody)) !== null) {
      const attrs = parseAttributes(cellMatch[1]);
      const inner = cellMatch[2] ?? "";
      const colIndex = attrs.r ? colRefToIndex(attrs.r) : fallbackCol;
      fallbackCol = colIndex + 1;

      while (rowCells.length <= colIndex) rowCells.push("");

      // Check for Excel 365 / Google Sheets "Place in Cell" image via vm attribute
      const vmVal = attrs.vm ? Number(attrs.vm) : Number.NaN;
      const vmMediaPath = Number.isInteger(vmVal) ? richData.vmToMediaPath.get(vmVal) : undefined;
      if (vmMediaPath) {
        vmImages.push({ rowNumber, colIndex, mediaPath: vmMediaPath });
      }

      const type = attrs.t ?? "";
      let value = "";
      if (type === "inlineStr") {
        value = extractTextTags(inner);
      } else {
        const vMatch = /<v(?:\s[^>]*)?>([\s\S]*?)<\/v>/.exec(inner);
        const rawVal = vMatch ? unescapeXml(vMatch[1]) : "";
        if (type === "s") {
          const idx = Number(rawVal);
          value = Number.isInteger(idx) && idx >= 0 && idx < sharedStrings.length ? sharedStrings[idx] : "";
        } else if (type === "b") {
          value = rawVal === "1" ? "TRUE" : "FALSE";
        } else if (type === "e" && vmMediaPath) {
          // Excel stores #VALUE! as cached fallback in Place-in-Cell image cells; clear it so URL validation won't fail.
          value = "";
        } else {
          value = rawVal;
        }
      }
      rowCells[colIndex] = value;
    }

    if (rowCells.some((cell) => cell.trim() !== "")) {
      rows.push(rowCells);
      rowNumbers.push(rowNumber);
    }
  }
  return { rows, rowNumbers, vmImages };
}

export async function parseXlsxBuffer(buffer: ArrayBuffer | Uint8Array): Promise<ParsedWorkbook> {
  const bytes = buffer instanceof Uint8Array ? buffer : new Uint8Array(buffer);
  const entries = readZipEntries(bytes);

  const wbEntry = getEntryCI(entries, "xl/workbook.xml");
  const relsEntry = getEntryCI(entries, "xl/_rels/workbook.xml.rels");
  if (!wbEntry || !relsEntry) {
    throw new XlsxParseError("File .xlsx thiếu cấu trúc workbook hợp lệ.");
  }

  const [wbXml, relsXml, richData] = await Promise.all([
    extractEntryText(bytes, wbEntry),
    extractEntryText(bytes, relsEntry),
    parseRichDataImages(bytes, entries),
  ]);

  const sharedEntry = getEntryCI(entries, "xl/sharedStrings.xml");
  const sharedStrings = sharedEntry ? parseSharedStrings(await extractEntryText(bytes, sharedEntry)) : [];
  const relTargets = parseRelationships(relsXml, wbEntry.name);

  const sheetNames: string[] = [];
  const sheets: Record<string, string[][]> = {};
  const sheetRowNumbers: Record<string, number[]> = {};
  const sheetImages: Record<string, EmbeddedSheetImage[]> = {};

  const sheetRegex = /<sheet\b([^>]*?)\/?>/g;
  let sheetMatch: RegExpExecArray | null;

  while ((sheetMatch = sheetRegex.exec(wbXml)) !== null) {
    const attrs = parseAttributes(sheetMatch[1]);
    const name = attrs.name;
    const relId = attrs["r:id"] ?? attrs.id;
    if (!name || !relId) continue;

    const targetPath = relTargets.get(relId);
    if (!targetPath) continue;
    const sheetEntry = getEntryCI(entries, targetPath);
    if (!sheetEntry) continue;

    const sheetXml = await extractEntryText(bytes, sheetEntry);
    const parsed = parseWorksheet(sheetXml, sharedStrings, richData);

    // Collect embedded images from both classic drawings AND Place-in-Cell richData
    const images = await extractDrawingImages(bytes, entries, sheetEntry.name, sheetXml);
    for (const vmImg of parsed.vmImages) {
      const mediaEntry = getEntryCI(entries, vmImg.mediaPath);
      if (!mediaEntry) continue;
      const mimeType = mimeTypeFromFileName(mediaEntry.name);
      if (!mimeType) continue;
      const imgBytes = await extractEntryBytes(bytes, mediaEntry);
      images.push({
        rowNumber: vmImg.rowNumber,
        colIndex: vmImg.colIndex,
        fileName: mediaEntry.name.split("/").pop() || "dish-image.png",
        mimeType,
        bytes: imgBytes,
      });
    }

    sheetNames.push(name);
    sheets[name] = parsed.rows;
    sheetRowNumbers[name] = parsed.rowNumbers;
    sheetImages[name] = images;
  }

  if (sheetNames.length === 0) {
    throw new XlsxParseError("File Excel không chứa sheet dữ liệu nào.");
  }

  return { sheetNames, sheets, sheetRowNumbers, sheetImages };
}
