import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";
import { srcUrl } from "./srcFiles.mjs";

// T202 - BR2-13, BR2-16: kiem tra file nhap khu vuc / ban truoc khi gui (phan xem truoc tren man hinh van ✋).
const plain = (value) => JSON.parse(JSON.stringify(value));
const source = await readFile(srcUrl("roomExcelImport"), "utf8");
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
});
const links = [];
let blob;
const context = createContext({
  Blob,
  URL: { createObjectURL: (value) => { blob = value; return "blob:test"; }, revokeObjectURL: () => {} },
  document: { createElement: () => { const link = { click() {} }; links.push(link); return link; } },
});
const module = new SourceTextModule(outputText, { context });
await module.link(() => { throw new Error("Unexpected static import"); });
await module.evaluate();
const { parseRoomExcelFile, parseTableExcelFile, downloadRoomImportTemplate, downloadTableImportTemplate } = module.namespace;

const csv = (text, name = "ban.csv") => new File([text], name);
const areas = async (text) => plain(await parseRoomExcelFile(csv(text)));
const tables = async (text) => plain(await parseTableExcelFile(csv(text)));

test("downloaded templates can be imported without errors", async () => {
  downloadRoomImportTemplate();
  const rooms = await areas(await blob.text());
  assert.deepEqual(rooms.errors, []);
  assert.deepEqual(rooms.areas.map(({ name, tables: list }) => [name, list.length]), [["Khu vực trong nhà", 2], ["Sân vườn", 1]]);
  downloadTableImportTemplate();
  assert.deepEqual(await tables(await blob.text()), {
    tables: [{ name: "Bàn 01", capacity: 4 }, { name: "Bàn 02", capacity: 2 }], errors: [],
  });
  assert.deepEqual(links.map((link) => link.download), ["mau-nhap-khu-vuc-ban.csv", "mau-nhap-ban.csv"]);
});

test("room import reports the exact row of each mistake", async () => {
  const { areas: valid, errors } = await areas([
    "Tên khu vực;Tên bàn;Số người", "Sảnh;B1;4", ";b1;2", ";;3", ";B3;0", ";B4;2,5", "Vườn;B1;6",
  ].join("\r\n"));
  assert.deepEqual(valid.map(({ name, tables: list }) => [name, list.map((item) => item.name)]), [["Sảnh", ["B1"]], ["Vườn", ["B1"]]]);
  assert.equal(errors.length, 4);
  for (const [index, row] of [3, 4, 5, 6].entries()) assert.match(errors[index], new RegExp(`^Dòng ${row}:`));
});

test("names that differ only by Vietnamese accents stay separate", async () => {
  const rooms = await areas("Tên khu vực,Tên bàn,Số người\nSân,Bàn 1,4\nSàn,Bàn 1,4\nSÂN,Bán 1,2");
  assert.deepEqual(rooms.errors, []);
  assert.deepEqual(rooms.areas.map(({ name, tables: list }) => [name, list.map((item) => item.name)]),
    [["Sân", ["Bàn 1", "Bán 1"]], ["Sàn", ["Bàn 1"]]]);
  assert.deepEqual((await tables("Tên bàn,Số người\nBàn 1,4\nBán 1,2")).errors, []);
});

test("room import enforces 50 areas, 500 tables and 100 tables per area", async () => {
  const file = (areaCount, tableCount) => ["Tên khu vực,Tên bàn,Số người",
    ...Array.from({ length: areaCount }, (_, area) =>
      Array.from({ length: tableCount }, (_, table) => `Khu ${area},B${table},4`)).flat()].join("\n");
  assert.deepEqual((await areas(file(5, 100))).errors, []);
  assert.match((await areas(file(51, 1))).errors.join(), /tối đa 50 khu vực/);
  assert.match((await areas(file(6, 90))).errors.join(), /tối đa 500 bàn/);
  assert.match((await areas(file(1, 101))).errors.join(), /vượt quá 100 bàn/);
});

test("table import validates columns, duplicates, capacity and the 100-table limit", async () => {
  assert.match((await tables("Tên bàn\nB1")).errors[0], /Cần có đủ cột/);
  const { tables: valid, errors } = await tables("Tên bàn,Số người\nB1,4\n b1 ,2\n,3\nB4,-1");
  assert.deepEqual(valid, [{ name: "B1", capacity: 4 }]);
  assert.equal(errors.length, 3);
  const many = ["Tên bàn,Số người", ...Array.from({ length: 101 }, (_, index) => `B${index},4`)].join("\n");
  assert.match((await tables(many)).errors.join(), /tối đa 100 bàn/);
});

test("rejects unsupported and oversized files before reading them", async () => {
  for (const parse of [parseRoomExcelFile, parseTableExcelFile]) {
    assert.match((await parse(csv("x", "ban.pdf"))).errors[0], /\.xlsx hoặc \.csv/);
    assert.match((await parse({ name: "ban.csv", size: 5 * 1024 * 1024 + 1 })).errors[0], /5 MB/);
  }
});
