import { strToU8, zipSync } from "fflate";

export type Cell = string | number | null | undefined;
export type Table = { headers: string[]; rows: Cell[][] };
const ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
const rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
const pkg = "http://schemas.openxmlformats.org/package/2006/relationships";
const mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.";

// Loại bỏ ký tự điều khiển và mã hóa các ký tự đặc biệt trong XML
function xml(value: string) {
  return value.replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/g, "")
    .replaceAll("&", "&amp;").replaceAll("<", "&lt;").replaceAll(">", "&gt;");
}

// Chuyển chỉ số cột bắt đầu từ 0 thành tên cột Excel (A, B, ..., AA)
function column(index: number) {
  let label = "";
  for (let n = index + 1; n; n = Math.floor((n - 1) / 26)) label = String.fromCharCode(65 + (n - 1) % 26) + label;
  return label;
}

// Tạo chuỗi XML cho một ô dữ liệu trong trang tính Excel
function cell(value: Cell, index: number, row: number) {
  const ref = column(index) + row;
  if (typeof value === "number" && Number.isFinite(value)) return '<c r="' + ref + '"><v>' + value + '</v></c>';
  if (value == null) return "";
  if (String(value).length > 32767) throw new Error("Ô " + ref + " vượt quá giới hạn ký tự Excel.");
  return '<c r="' + ref + '" s="' + (row === 1 ? 1 : 0) + '" t="inlineStr"><is><t xml:space="preserve">'
    + xml(String(value)) + '</t></is></c>';
}

// Tạo nội dung XML cho sheet dữ liệu kèm độ rộng cột và bộ lọc tự động
function worksheet({ headers, rows }: Table) {
  if (rows.length >= 1048576 || headers.length > 16384) throw new Error("Dữ liệu vượt giới hạn Excel. Hãy thu hẹp bộ lọc.");
  const widths = headers.map((header, i) => {
    const width = rows.reduce((n, row) => Math.max(n, String(row[i] ?? "").length), header.length + 3);
    return '<col min="' + (i + 1) + '" max="' + (i + 1) + '" width="' + Math.max(16, Math.min(52, width + 5)) + '" customWidth="1"/>';
  });
  const lines = [headers, ...rows].map((row, i) => '<row r="' + (i + 1) + '" ht="21" customHeight="1">'
    + row.map((v, j) => cell(v, j, i + 1)).join("") + '</row>');
  return '<worksheet xmlns="' + ns + '"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" state="frozen"/>'
    + '</sheetView></sheetViews><cols>' + widths.join("") + '</cols><sheetData>' + lines.join("") + '</sheetData>'
    + '<autoFilter ref="A1:' + column(headers.length - 1) + (rows.length + 1) + '"/></worksheet>';
}

// Nén các tệp XML cấu trúc thành dữ liệu nhị phân của tệp Excel .xlsx
export function workbook(table: Table) {
  const types = "application/vnd.openxmlformats-officedocument.spreadsheetml.";
  return zipSync({
    "[Content_Types].xml": strToU8(`<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
      <Default Extension="xml" ContentType="application/xml"/>
      <Override PartName="/xl/workbook.xml" ContentType="${types}sheet.main+xml"/>
      <Override PartName="/xl/styles.xml" ContentType="${types}styles+xml"/>
      <Override PartName="/xl/worksheets/sheet1.xml" ContentType="${types}worksheet+xml"/></Types>`),
    "_rels/.rels": strToU8(`<Relationships xmlns="${pkg}"><Relationship Id="rId1" Type="${rel}/officeDocument" Target="xl/workbook.xml"/></Relationships>`),
    "xl/workbook.xml": strToU8(`<workbook xmlns="${ns}" xmlns:r="${rel}"><sheets><sheet name="Dữ liệu" sheetId="1" r:id="rId1"/></sheets></workbook>`),
    "xl/_rels/workbook.xml.rels": strToU8(`<Relationships xmlns="${pkg}">
      <Relationship Id="rId1" Type="${rel}/worksheet" Target="worksheets/sheet1.xml"/>
      <Relationship Id="rId2" Type="${rel}/styles" Target="styles.xml"/></Relationships>`),
    "xl/styles.xml": strToU8(`<styleSheet xmlns="${ns}">
      <fonts count="2"><font><sz val="11"/><name val="Arial"/></font><font><b/><color rgb="FFFFFFFF"/><sz val="11"/><name val="Arial"/></font></fonts>
      <fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>
      <fill><patternFill patternType="solid"><fgColor rgb="FF175C45"/><bgColor indexed="64"/></patternFill></fill></fills>
      <borders count="1"><border/></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
      <cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
      <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/></cellXfs>
      <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>`),
    "xl/worksheets/sheet1.xml": strToU8(worksheet(table)),
  });
}

// Tạo Blob tệp .xlsx và kích hoạt tải xuống trên trình duyệt
export function download(table: Table, name: string) {
  const blob = new Blob([new Uint8Array(workbook(table))], { type: mime + "sheet" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = name.replace(/[^\p{L}\p{N}._-]+/gu, "-") + ".xlsx";
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 30000);
}
