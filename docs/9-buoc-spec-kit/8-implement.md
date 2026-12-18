# Bước 8. Implement: code và test

**Để làm gì:** Làm code theo spec, có test chứng minh đạt tiêu chí nghiệm thu.

**Lời nói mẫu:**

> "Mỗi luật ở bước 2 có đoạn code thực hiện và có test kiểm. Riêng luật quét QR, test rớt trên code cũ và qua trên code mới."

## Kết quả chung

| Phần | Kết quả ngày 2026-12-18 |
|---|---|
| Backend | **333/333** test qua |
| admin-fe | **134/134** test qua |
| customer-fe | lint và build qua |

Chạy thử tại chỗ, không cần MongoDB (28 test):

```powershell
.\mvnw.cmd test "-Dtest=OrderRulesTest,AuthServiceTest"
```

## WF1 Tài khoản

### BR1-8: Nhập sai mật khẩu 5 lần thì khoá 15 phút

Mỗi lần sai tăng bộ đếm ngay trong DB. Đủ 5 lần thì đặt `lockedUntil`.

**Code:**

```java
private ApiException wrongPassword(String userId) {
    User updated = mongo.findAndModify(query(where("id").is(userId)), new Update().inc("failedLoginAttempts", 1),
            FindAndModifyOptions.options().returnNew(true), User.class);
    int failed = updated == null ? 0 : updated.getFailedLoginAttempts();
    if (failed >= MAX_FAILED_LOGINS) {
        Instant until = Instant.now().plus(LOCK_DURATION);
        mongo.updateFirst(query(where("id").is(userId)),
                Update.update("lockedUntil", until).set("failedLoginAttempts", 0), User.class);
        return locked(until);
    }
    return ApiException.unauthorized("INVALID_CREDENTIALS", "Email hoac mat khau khong dung. Con "
            + (MAX_FAILED_LOGINS - failed) + " lan thu truoc khi tai khoan bi khoa tam.");
}
```

**Chạy với số liệu trong test:**

| Tình huống | Kết quả |
|---|---|
| Sai lần 1 | 401 `INVALID_CREDENTIALS`, "Con 4 lan thu" |
| Sai lần 4 | 401, "Con 1 lan thu" |
| Sai lần 5 | 429 `ACCOUNT_TEMPORARILY_LOCKED`, khoá 15 phút |
| Nhập đúng ngay sau đó | Vẫn 429 |

<details>
<summary>Code của test</summary>

```java
void fifthWrongPasswordLocksTheAccountForFifteenMinutes() {
    // AC1-2
    fakeUserCollection();

    for (int remaining = 4; remaining >= 1; remaining--) {
        int left = remaining;
        assertThatThrownBy(() -> service.login(EMAIL, "Wrong-pass1"))
                .satisfies(t -> assertApi(t, HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS"))
                .hasMessageContaining("Con " + left + " lan");
    }
    Instant before = Instant.now();
    assertThatThrownBy(() -> service.login(EMAIL, "Wrong-pass1"))
            .satisfies(t -> assertApi(t, HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_TEMPORARILY_LOCKED"));

    assertThat(user.getLockedUntil()).isBetween(before.plus(Duration.ofMinutes(15)).minusSeconds(5),
            Instant.now().plus(Duration.ofMinutes(15)).plusSeconds(5));
    assertThat(user.getFailedLoginAttempts()).isZero();

    // Trong 15 phut, dung mat khau van bi tu choi va khong cap token.
    assertThatThrownBy(() -> service.login(EMAIL, PASSWORD))
            .satisfies(t -> assertApi(t, HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_TEMPORARILY_LOCKED"));
}
```

</details>

- Code: [AuthService.java](../../src/main/java/com/dineaura/auth/AuthService.java)
- Test: [AuthServiceTest.java](../../src/test/java/com/dineaura/auth/AuthServiceTest.java), hàm `fifthWrongPasswordLocksTheAccountForFifteenMinutes`

## WF2 Nhà hàng, bàn

### BR2-10: Nhiều khách quét một QR chỉ mở một phiên

Đoạn này nằm trong hàm `openGuestSessionForTable` và chạy trong khoá của nhà hàng. `openIfAbsent` chỉ mở phiên khi bàn chưa có, rồi giữ bàn bằng `isAvailable = false`.

**Code:**

```java
lease.checkpoint();
TableSessions.OpenResult opened = sessions.openIfAbsent(table);
boolean availabilityUpdated = !Boolean.FALSE.equals(table.getIsAvailable());
Table persisted = table;
if (availabilityUpdated) {
    lease.checkpoint();
    persisted = tables.update(table, Update.update("isAvailable", false));
}
```

**Chạy với số liệu trong test:**

| Tình huống | Kết quả |
|---|---|
| Trước khi quét | Bàn `AVAILABLE`, 0 phiên |
| 6 khách gửi cùng lúc | 6 phản hồi 201, cùng một mã phiên |
| Trong DB | 1 phiên mở, `isAvailable = false`, `hasOrder = false` |
| Token của khách | Dùng được 12 giờ |

<details>
<summary>Code của test</summary>

```java
void guestsScanningTheSameTableTogetherShareOneSessionAndHoldTheTable() throws Exception {
    List<CompletableFuture<HttpResponse<String>>> scans = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
        scans.add(HTTP.sendAsync(request("POST", authPath(table), null, Map.of("name", "Khách " + i)),
                HttpResponse.BodyHandlers.ofString()));
    }
    List<String> sessions = new ArrayList<>();
    String token = null;
    for (var scan : scans) {
        JsonNode body = ok(scan.join(), 201);
        sessions.add(body.path("session").path("_id").asText());
        token = body.path("guestToken").asText();
    }

    assertThat(sessions).hasSize(6).containsOnly(sessions.get(0));
    assertThat(sessions.get(0)).isNotBlank();
    assertThat(openSessions(table)).isEqualTo(1);
    assertThat(mongo.findById(table.getId(), Table.class).getIsAvailable()).isFalse();
    assertThat(mongo.findById(sessions.get(0), GuestSession.class).getHasOrder()).isFalse();
    assertThat(app.getBean(GuestTokenService.class).expiresAt(token))
            .isCloseTo(Instant.now().plus(Duration.ofHours(12)), within(1, java.time.temporal.ChronoUnit.MINUTES));
    assertThat(ok(send("GET", "/api/customer/cart", token, null), 200).path("sessionId").asText())
            .isEqualTo(sessions.get(0));
}
```

</details>

- Code: [TableStatusService.java](../../src/main/java/com/dineaura/table/TableStatusService.java)
- Test: [GuestFlowIntegrationTest.java](../../src/test/java/com/dineaura/customer/GuestFlowIntegrationTest.java), hàm `guestsScanningTheSameTableTogetherShareOneSessionAndHoldTheTable`

## WF3 Thực đơn, thanh toán

### BR3-21: Một phiên bàn chỉ trả tiền một lần

Đã có thanh toán thì trả lại kết quả cũ, không tạo cái thứ hai. Hàm chạy trong khoá theo phiên, DB còn có index duy nhất chặn lần nữa.

**Code:**

```java
private Payment settleCash(GuestSession session, String staffId, long received, long expectedTotal) {
    Payment existing = paidForSession(session.getId());
    if (existing != null) return validateCashRetry(existing, staffId, received, expectedTotal);
```

**Chạy với số liệu trong test:**

| Tình huống | Kết quả |
|---|---|
| Đã thu 99.000đ, khách đưa 120.000đ | Có một payment |
| Gửi lại đúng yêu cầu đó | Trả lại payment cũ |
| Gửi lại nhưng ghi khách đưa 130.000đ | `SESSION_ALREADY_PAID` |
| Tạo QR chuyển khoản cho phiên này | `SESSION_ALREADY_PAID` |

<details>
<summary>Code của test</summary>

```java
void keepsAnExistingSettlementOnRetry() {
    Payment previous = new Payment();
    previous.setPaymentSuccess(true);
    previous.setMethod(Payment.METHOD_CASH);
    previous.setStaffId("staff");
    previous.setAmount(99_000d);
    previous.setCashReceived(120_000L);
    when(payments.findFirstBySessionIdAndPaymentSuccessTrueOrderByPaidAtDesc("session"))
            .thenReturn(Optional.of(previous));

    assertThat(service.payCash(session, "staff", 120_000, 99_000)).isSameAs(previous);
    assertThatExceptionOfType(ApiException.class)
            .isThrownBy(() -> service.payCash(session, "staff", 130_000, 99_000))
            .extracting(ApiException::getErrorCode).isEqualTo("SESSION_ALREADY_PAID");
    assertThatExceptionOfType(ApiException.class)
            .isThrownBy(() -> service.orderCheckout(session))
            .extracting(ApiException::getErrorCode).isEqualTo("SESSION_ALREADY_PAID");
    verifyNoInteractions(bills, events);
}
```

</details>

- Code: [PaymentLifecycleService.java](../../src/main/java/com/dineaura/payment/PaymentLifecycleService.java)
- Test: [PaymentLifecycleServiceTest.java](../../src/test/java/com/dineaura/payment/PaymentLifecycleServiceTest.java), hàm `keepsAnExistingSettlementOnRetry`

## WF4 Gọi món, bếp

### BR4-7: Trạng thái món không được nhảy cóc

Mỗi trạng thái chỉ có một bước kế tiếp. Yêu cầu khác bước đó thì bị từ chối.

**Code:**

```java
private static final Map<String, String> NEXT = Map.of(
        PENDING, CONFIRMED,
        CONFIRMED, COOKING,
        COOKING, READY,
        READY, SERVED);

/** Chi cho phep chuyen sang dung buoc ke tiep (khong nhay coc, khong quay lui). */
public static boolean canMove(String from, String to) {
    return to != null && to.equals(NEXT.get(from));
}
```

**Chạy với số liệu trong test:**

| Tình huống | Kết quả |
|---|---|
| `pending` → `cooking` | Từ chối, món chưa duyệt |
| `confirmed` → `ready` | Từ chối, bỏ qua bước nấu |
| `ready` → `cooking` | Từ chối, đi lùi |
| `cancelled` → `confirmed` | Từ chối, món đã huỷ |

<details>
<summary>Code của test</summary>

```java
void itemCannotSkipStepsOrGoBack() {
    assertThat(OrderItemStatus.canMove("pending", "cooking")).as("bep khong nau mon chua duyet").isFalse();
    assertThat(OrderItemStatus.canMove("confirmed", "ready")).isFalse();
    assertThat(OrderItemStatus.canMove("ready", "cooking")).isFalse();
    assertThat(OrderItemStatus.canMove("served", "ready")).isFalse();
    assertThat(OrderItemStatus.canMove("cancelled", "confirmed")).isFalse();
}
```

</details>

- Code: [OrderItemStatus.java](../../src/main/java/com/dineaura/order/OrderItemStatus.java)
- Test: [OrderRulesTest.java](../../src/test/java/com/dineaura/order/OrderRulesTest.java), hàm `itemCannotSkipStepsOrGoBack`

## WF5 Kho

### BR5-10: Mỗi món chỉ trừ kho một lần

Có hai lớp chặn. Lớp 1: món đã có dòng `CONSUME` trong sổ thì dừng. Lớp 2: mã dòng sổ ghép từ loại, món và nguyên liệu, nên ghi trùng bị DB từ chối.

**Code:**

```java
if (db.exists(query(where("type").is("CONSUME").and("refId").is(item.getId())
        .and("branchId").is(branch.getId())), Movement.class)) return;

// StockLedger.movement
private Movement movement(Balance stock, String type, String ref, BigDecimal delta, String reason) {
    Movement entry = new Movement();
    entry.id = type + ":" + ref + ":" + stock.ingredientId;
```

**Chạy với số liệu trong test:**

| Tình huống | Kết quả |
|---|---|
| Tồn đầu kỳ 1.000, nhập thêm 1.000 | Tồn 2.000, giá vốn từ 10đ thành 15đ |
| Nấu 2 phần, mỗi phần 100 | Trừ 200, tồn 1.800 |
| Gửi lệnh trừ lần hai | Không trừ thêm, vẫn 1.800 |
| Số phần còn nấu được | 1.800 ÷ 100 = 18 |
| Cộng mọi dòng sổ kho | Đúng bằng tồn: 1.800 |

<details>
<summary>Code của test</summary>

```java
// ... phần chuẩn bị kho được lược bớt
OrderItem order = new OrderItem();
order.setId(new ObjectId().toHexString());
order.setMenuItemId("dish");
order.setQuantity(2);
InventoryService service = new InventoryService(db, ledger, tenant, mock(BranchMenuItemService.class),
        mock(TaskNotifService.class));
service.consumeFor(branch, order);
service.consumeFor(branch, order);
assertThat(service.servings(branch, recipe)).isEqualTo(18);
BigDecimal sum = BigDecimal.ZERO;
for (Movement movement : db.findAll(Movement.class)) {
    if (id.equals(movement.branchId)) sum = sum.add(movement.quantity);
}
assertThat(sum).isEqualByComparingTo("1800");
assertThat(ledger.balance(branch, item.id).quantity).isEqualByComparingTo(sum);
```

</details>

- Code: [StockLedger.java](../../src/main/java/com/dineaura/inventory/StockLedger.java), [InventoryService.java](../../src/main/java/com/dineaura/inventory/InventoryService.java)
- Test: [InventoryIntegrationTest.java](../../src/test/java/com/dineaura/inventory/InventoryIntegrationTest.java), hàm `openingImportAndCookingReconcile`

Bảng nối mọi luật với test: mục Truy vết trong `SPEC.md` của từng WF.

---

[← Bước 7](7-analyze.md) | [Mục lục](README.md) | [Bước 9 →](9-converge.md)
