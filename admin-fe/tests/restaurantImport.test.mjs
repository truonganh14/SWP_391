import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";
import { byFileName, srcUrl } from "./srcFiles.mjs";

async function load() {
  const context = createContext({
    AbortSignal,
    DataView,
    DecompressionStream,
    File,
    FormData,
    TextDecoder,
    Uint8Array,
    ArrayBuffer,
    Map,
    Set,
    Promise,
    Array,
    Object,
    String,
    Number,
    Boolean,
    Math,
    Error,
    URL,
    URLSearchParams,
    encodeURIComponent,
    decodeURIComponent,
    fetch: globalThis.fetch,
  });

  const modules = new Map();
  for (const name of [
    "xlsxParser",
    "restaurantImport",
    "branch",
    "restaurant",
    "roomTable",
    "menuService",
    "menuValidation",
    "cloudinaryService",
    "auth",
  ]) {
    const source = await readFile(srcUrl(name), "utf8");
    const { outputText } = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    });
    modules.set(`./${name}`, new SourceTextModule(outputText, {
      context,
      initializeImportMeta(meta) { meta.env = { VITE_API_BASE_URL: "http://test.example" }; },
    }));
  }

  for (const name of ["xlsxParser", "restaurantImport"]) {
    const mod = modules.get(`./${name}`);
    await mod.link(byFileName(modules));
    await mod.evaluate();
  }
  return {
    ...modules.get("./xlsxParser").namespace,
    ...modules.get("./restaurantImport").namespace,
  };
}

test("parses the bundled dineaura-restaurant-seed-template.xlsx cleanly with zero errors", async () => {
  const { parseXlsxBuffer, parseRestaurantWorkbook } = await load();
  const templateUrl = new URL("../public/templates/dineaura-restaurant-seed-template.xlsx", import.meta.url);
  const raw = await readFile(templateUrl);
  const workbook = await parseXlsxBuffer(new Uint8Array(raw.buffer, raw.byteOffset, raw.byteLength));

  assert.deepEqual([...workbook.sheetNames], ["Chi_Nhanh", "Phong_Ban", "Thuc_Don", "Dinh_Muc_Suat", "Huong_Dan"]);

  const seed = parseRestaurantWorkbook(workbook);
  assert.equal(seed.totalErrors, 0);
  assert.equal(seed.warnings.length, 0);
  assert.equal(seed.branches.length, 2);
  assert.equal(seed.roomsTables.length, 14);
  assert.equal(seed.menuItems.length, 15);
  assert.equal(seed.quotas.length, 24);
  assert.equal(seed.categories.length, 5);
  assert.equal(seed.quotas[0].dailyQuota, 40);
  assert.equal(seed.quotas[0].weeklyQuota, 240);
  assert.equal(seed.quotas[0].monthlyQuota, 900);

  const pho = seed.menuItems[0];
  assert.equal(pho.categoryName, "Món chính");
  assert.equal(pho.name, "Phở bò tái chín đặc biệt");
  assert.equal(pho.basePrice, 75000);
  assert.equal(pho.isVegetarian, false);
  assert.equal(pho.customTaxRate, 10);
  assert.equal(pho.imageUrl, "");
  assert.equal(pho.ingredients.length >= 3, true);
  assert.equal(pho.tags.includes("best-seller"), true);

  const vegDish = seed.menuItems.find((m) => m.name.includes("chay"));
  assert.ok(vegDish);
  assert.equal(vegDish.isVegetarian, true);
});

test("flags invalid prices, duplicate menu items, invalid image URLs, and invalid table capacities", async () => {
  const { parseRestaurantWorkbook } = await load();
  const seed = parseRestaurantWorkbook({
    sheetNames: ["Chi_Nhanh", "Phong_Ban", "Thuc_Don", "Dinh_Muc_Suat"],
    sheets: {
      Chi_Nhanh: [
        ["ten_chi_nhanh", "dia_chi", "so_dien_thoai", "gio_mo_cua", "gio_dong_cua"],
        ["Cơ sở 1", "Hà Nội", "0901", "08:00", "22:00"],
      ],
      Phong_Ban: [
        ["ten_chi_nhanh", "ten_phong", "ten_ban", "suc_chua"],
        ["Cơ sở 1", "Tầng 1", "Bàn 1", "0"],
      ],
      Thuc_Don: [
        ["danh_muc", "ten_mon", "gia_goc", "mo_ta", "nguyen_lieu", "tags", "mon_chay", "thue_suat", "anh_mon_an"],
        ["Món chính", "Phở bò", "-1000", "Mô tả", "", "", "Không", "10", "not-a-url"],
        ["Món chính", "Phở bò", "50000", "Trùng tên", "", "", "Không", "120", "https://example.com/pho.jpg"],
      ],
      Dinh_Muc_Suat: [
        ["ten_chi_nhanh", "ten_mon", "suat_ngay", "suat_tuan", "suat_thang", "gia_chi_nhanh"],
        ["Cơ sở 1", "Phở bò", "50", "20", "100", "75000"],
      ],
    },
  });

  assert.equal(seed.roomsTables[0].errors.length, 1);
  assert.equal(seed.menuItems[0].errors.length, 2); // price <= 0 & invalid url
  assert.equal(seed.menuItems[1].errors.length, 2); // duplicate name & tax > 100
  assert.equal(seed.quotas[0].errors.length, 1); // daily > weekly
  assert.equal(seed.totalErrors, 6);
});

function buildStoredZip(files) {
  const encoder = new TextEncoder();
  const entries = files.map(({ name, data }) => ({
    nameBytes: encoder.encode(name),
    dataBytes: typeof data === "string" ? encoder.encode(data) : data,
  }));

  const parts = [];
  const central = [];
  let offset = 0;

  for (const { nameBytes, dataBytes } of entries) {
    const lh = new Uint8Array(30 + nameBytes.length);
    const lhv = new DataView(lh.buffer);
    lhv.setUint32(0, 0x04034b50, true);
    lhv.setUint16(4, 20, true);
    lhv.setUint16(8, 0, true); // stored (no compression)
    lhv.setUint32(18, dataBytes.length, true);
    lhv.setUint32(22, dataBytes.length, true);
    lhv.setUint16(26, nameBytes.length, true);
    lh.set(nameBytes, 30);
    parts.push(lh, dataBytes);

    const cd = new Uint8Array(46 + nameBytes.length);
    const cdv = new DataView(cd.buffer);
    cdv.setUint32(0, 0x02014b50, true);
    cdv.setUint16(4, 20, true);
    cdv.setUint16(6, 20, true);
    cdv.setUint16(10, 0, true);
    cdv.setUint32(20, dataBytes.length, true);
    cdv.setUint32(24, dataBytes.length, true);
    cdv.setUint16(28, nameBytes.length, true);
    cdv.setUint32(42, offset, true);
    cd.set(nameBytes, 46);
    central.push(cd);

    offset += lh.length + dataBytes.length;
  }

  const cdOffset = offset;
  const cdSize = central.reduce((sum, buf) => sum + buf.length, 0);
  const eocd = new Uint8Array(22);
  const ev = new DataView(eocd.buffer);
  ev.setUint32(0, 0x06054b50, true);
  ev.setUint16(8, entries.length, true);
  ev.setUint16(10, entries.length, true);
  ev.setUint32(12, cdSize, true);
  ev.setUint32(16, cdOffset, true);

  const total = cdOffset + cdSize + eocd.length;
  const out = new Uint8Array(total);
  let pos = 0;
  for (const chunk of [...parts, ...central, eocd]) {
    out.set(chunk, pos);
    pos += chunk.length;
  }
  return out;
}

test("extracts both classic drawing-anchored images and Excel 365 Place-in-Cell richData images", async () => {
  const { parseXlsxBuffer, parseRestaurantWorkbook } = await load();
  const fakePng = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
  const fakeJpg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10]);

  const xlsx = buildStoredZip([
    {
      name: "xl/workbook.xml",
      data: '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Thuc_Don" sheetId="1" r:id="rId1"/></sheets></workbook>',
    },
    {
      name: "xl/_rels/workbook.xml.rels",
      data: '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>',
    },
    {
      name: "xl/worksheets/sheet1.xml",
      data: [
        '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheetData>',
        '<row r="1"><c r="A1" t="inlineStr"><is><t>danh_muc</t></is></c><c r="B1" t="inlineStr"><is><t>ten_mon</t></is></c><c r="C1" t="inlineStr"><is><t>gia_goc</t></is></c><c r="D1" t="inlineStr"><is><t>anh_mon_an</t></is></c></row>',
        '<row r="2"><c r="A2" t="inlineStr"><is><t>Món chính</t></is></c><c r="B2" t="inlineStr"><is><t>Phở bò</t></is></c><c r="C2"><v>75000</v></c></row>',
        '<row r="3"><c r="A3" t="inlineStr"><is><t>Đồ uống</t></is></c><c r="B3" t="inlineStr"><is><t>Cà phê sữa</t></is></c><c r="C3"><v>35000</v></c><c r="D3" t="e" vm="1"><v>#VALUE!</v></c></row>',
        '</sheetData><drawing r:id="rId1"/></worksheet>',
      ].join(""),
    },
    {
      name: "xl/worksheets/_rels/sheet1.xml.rels",
      data: '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="../drawings/drawing1.xml"/></Relationships>',
    },
    {
      name: "xl/drawings/drawing1.xml",
      data: '<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><xdr:twoCellAnchor><xdr:from><xdr:col>3</xdr:col><xdr:row>1</xdr:row></xdr:from><xdr:pic><xdr:blipFill><a:blip r:embed="rId1"/></xdr:blipFill></xdr:pic></xdr:twoCellAnchor></xdr:wsDr>',
    },
    {
      name: "xl/drawings/_rels/drawing1.xml.rels",
      data: '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="../media/image1.png"/></Relationships>',
    },
    {
      name: "xl/metadata.xml",
      data: '<metadata xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><valueMetadata count="1"><bk><rc t="1" v="0"/></bk></valueMetadata></metadata>',
    },
    {
      name: "xl/richData/rdrichvalue.xml",
      data: '<rvData><rv s="0"><v>0</v><v>5</v></rv></rvData>',
    },
    {
      name: "xl/richData/richValueRel.xml",
      data: '<richValueRels xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><rel r:id="rId1"/></richValueRels>',
    },
    {
      name: "xl/richData/_rels/richValueRel.xml.rels",
      data: '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="../media/image2.jpg"/></Relationships>',
    },
    { name: "xl/media/image1.png", data: fakePng },
    { name: "xl/media/image2.jpg", data: fakeJpg },
  ]);

  const workbook = await parseXlsxBuffer(xlsx);
  const seed = parseRestaurantWorkbook(workbook);

  assert.equal(seed.totalErrors, 0);
  assert.equal(seed.embeddedImagesCount, 2);
  assert.equal(seed.menuItems[0].embeddedImage.fileName, "image1.png");
  assert.equal(seed.menuItems[0].embeddedImage.mimeType, "image/png");
  assert.deepEqual([...seed.menuItems[0].embeddedImage.bytes], [...fakePng]);

  assert.equal(seed.menuItems[1].embeddedImage.fileName, "image2.jpg");
  assert.equal(seed.menuItems[1].embeddedImage.mimeType, "image/jpeg");
  assert.deepEqual([...seed.menuItems[1].embeddedImage.bytes], [...fakeJpg]);
  assert.equal(seed.menuItems[1].imageUrl, "");
});
