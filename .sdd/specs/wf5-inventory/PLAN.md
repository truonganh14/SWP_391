# Kế hoạch thực hiện (Implementation Plan): WF5 Quản lý kho nguyên liệu

**Ngày (Date)**: 2026-12-18 | **Đặc tả (Spec)**: [SPEC.md](./SPEC.md) v0.3.0

> Kế hoạch này lập ngày 2026-12-18, khi phần lớn code đã có trên `main` `8ecd22e`. Nó ghi lại thiết kế đang chạy để đối chiếu với spec và lên việc còn lại, không phải bản kế hoạch viết trước khi code.

## Tóm tắt (Summary)

Nguyên liệu, nhà cung cấp, định lượng, sổ kho, phiếu nhập, kiểm kê, chuyển kho, tự trừ kho khi nấu, tự báo hết món, giá vốn. Cách làm: sổ kho `stock_movements` là nguồn sự thật, tồn là bản tính sẵn, ghi cả hai trong một giao dịch MongoDB.

## Bối cảnh kỹ thuật (Technical Context)

- **Ngôn ngữ (Language/Version)**: Java 17 (backend), TypeScript (frontend)
- **Thư viện chính (Primary Dependencies)**: Spring Boot 3.3, Spring Data MongoDB, Spring Security; React + Vite; Socket.IO, STOMP
- **Lưu trữ (Storage)**: MongoDB. Collection: `ingredients`, `suppliers`, `recipes`, `branch_stocks`, `stock_movements`, `stock_receipts`, `stock_counts`, `stock_transfers`. Trường và ràng buộc ở [system-arch mục 8](../../global/system-arch.md)
- **Kiểm thử (Testing)**: JUnit 5, Mockito, `mongod` tạm trên máy; `node --test` cho admin-fe
- **Mục tiêu hiệu năng (Performance Goals)**: Trừ kho không làm chậm bếp quá 200 ms (p95); báo cáo 30 ngày ≤ 2 giây (SPEC mục 6, chưa đo)
- **Ràng buộc (Constraints)**: MongoDB phải là replica set hoặc Atlas vì dùng giao dịch
- **Quy mô (Scale/Scope)**: 8 collection; màn kho gồm nguyên liệu, tồn, phiếu nhập, hủy hàng, kiểm kê, chuyển kho, báo cáo

## Kiểm tra constitution (Constitution Check)

Luật gốc: [`constitution.md`](../../global/constitution.md). AI đối chiếu ngày 2026-12-18, người soát PR xác nhận lại.

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | STAFF, KDS không nhận giá vốn từ API tồn kho |
| DATA, PAY-01 | Đạt |  |
| ARCH-01 → ARCH-07 | Đạt | Báo hết món qua service của WF3, không ghi thẳng collection |
| ENG-01 → ENG-06 | Một phần | Chưa đo hiệu năng mục 6 (T512); BR5-18 chưa có test (T513) |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

## Quyết định kỹ thuật (Research)

| Quyết định | Lý do |
|---|---|
| Sổ kho chỉ thêm, tồn là bản tính sẵn | Đối soát được, sai thì ghi dòng điều chỉnh (INV5-1, INV5-3). [ADR-006](../../rfcs/ADR-006-inventory.md) |
| `_id` dòng sổ là `type:refId:ingredientId` | DB chặn trừ kho hai lần (INV5-2) |
| Giá vốn bình quân gia quyền | Đủ cho đồ án, không cần quản lý theo lô (SPEC mục 2) |
| Trừ kho sau khi đổi trạng thái món, lỗi thì thử lại | Kho hỏng không làm dừng bếp (BR4-25) |

## Thay đổi hợp đồng

Không đổi API, trường dữ liệu hay tên sự kiện. Hợp đồng hiện hành: bảng API trong [SPEC.md](./SPEC.md).

## Cấu trúc mã nguồn (Project Structure)

```text
src/main/java/com/dineaura/inventory/
src/main/java/com/dineaura/order/OrderStockService.java   # điểm móc WF4
src/test/java/com/dineaura/inventory/
admin-fe/src/features/inventory/
admin-fe/tests/inventory*.test.mjs
```

## Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| MongoDB chạy một node thường thì ghi kho lỗi | Dùng Atlas hoặc replica set, xem `docs/WF6-kho.md` |
| Nhà hàng khác múi giờ xem sai ngày trong báo cáo | Chốt T511 |

## Chạy thử nhanh (Quickstart)

Test tự động (cần biến `DINEAURA_TEST_MONGOD`, xem [README](../../../README.md)):

```powershell
.\mvnw.cmd test "-Dtest=InventoryIntegrationTest,OrderStockServiceTest"
```

Chạy tay:

1. Theo kịch bản ở `docs/WF6-kho.md`
2. Nhập kho, nấu một món: tồn giảm đúng định lượng
3. Nấu tới khi hết nguyên liệu: món báo hết; nhập thêm thì mở lại
