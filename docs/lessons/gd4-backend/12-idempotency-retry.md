# G4.12 — Idempotency, retry, timeout

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: SEAT-04 · Roadmap: GĐ4 "Idempotency, retry, timeout"

## Vì sao cần?

Khách bấm "Thanh toán", mạng chập chờn, màn hình quay mãi. Khách bấm lại. **Bị trừ tiền hai lần?** Đặt hai booking?

Trong hệ thống phân tán, **mọi lời gọi qua mạng đều có thể**: thành công, thất bại, hoặc **không biết** (timeout: có thể bên kia đã làm xong, chỉ là phản hồi bị mất). Cách an toàn duy nhất để xử lý "không biết" là **thử lại**. Và thử lại chỉ an toàn khi thao tác **idempotent**.

## 1. Idempotent là gì?

> Thực hiện **một lần hay nhiều lần** đều cho **cùng kết quả** (trạng thái hệ thống như nhau).

Ví dụ đời thường: bấm nút gọi thang máy 5 lần → thang vẫn chỉ đến một lần (idempotent). Chuyển khoản 5 lần → mất tiền 5 lần (không idempotent).

| Thao tác | Idempotent? |
|---|---|
| `status = BOOKED` (đặt giá trị) | ✅ |
| `balance = balance - 100` (thay đổi tương đối) | ❌ |
| Xóa booking b-9 | ✅ (lần 2 không còn gì để xóa) |
| Tạo booking mới | ❌ (mỗi lần một booking) |
| `GET`, `PUT`, `DELETE` | ✅ theo định nghĩa HTTP |
| `POST` | ❌ → cần thiết kế thêm |

## 2. SEAT-04: confirm hai lần không tạo hai booking

Acceptance criteria SEAT-04: *"Confirm hai lần cùng một hold không tạo hai booking (idempotent)."*

```java
public Booking confirm(HoldId holdId, Instant now) {
  Hold hold = findHold(holdId);
  if (hold.status() == CONFIRMED) {
    return bookingOf(hold);                 // đã xác nhận rồi → trả lại kết quả cũ, không tạo mới
  }
  if (hold.isExpired(now)) throw new HoldExpiredException(holdId);
  ...
  hold.markConfirmed(booking.id());         // ghi nhớ booking đã tạo từ hold này
  return booking;
}
```

Mấu chốt: **hold chính là "khóa idempotency" tự nhiên**: mỗi hold chỉ sinh tối đa một booking. Ở database: `UNIQUE (hold_id)` trên `bookings` làm lớp bảo vệ cuối.

## 3. Idempotency key cho API

Với `POST` không có khóa tự nhiên, client sinh một **ID duy nhất** cho mỗi ý định và gửi kèm:

```http
POST /bookings
Idempotency-Key: 6f1c2a9e-8f3b-4b6a-9c1e-2d7a5e4b3c10
{ "holdId": "h-123" }
```

Server:
1. Tìm key trong bảng `idempotency_keys`.
2. **Chưa có** → xử lý, lưu `(key, hash của request, response)` trong **cùng transaction** với kết quả.
3. **Đã có, xong rồi** → trả lại **đúng response đã lưu**.
4. **Đã có, đang xử lý** → `409` (đang xử lý, thử lại sau).
5. Cùng key nhưng **body khác** → `422` (dùng sai key).

Key hết hạn sau một khoảng (ví dụ 24 giờ). Stripe, nhiều cổng thanh toán dùng đúng cơ chế này.

## 4. Timeout: luôn luôn có

Không có timeout, một dịch vụ treo sẽ **giữ thread** của bạn mãi → hết thread → **cả app treo** theo.

```java
HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).build();
```
- Mọi lời gọi mạng (HTTP, DB, Redis, broker) phải có timeout **kết nối** và timeout **đọc**.
- Đặt theo số đo thực tế (p99 của dịch vụ kia + biên an toàn), không đặt bừa 60 giây.
- **Deadline lan truyền**: request có 2 giây tổng; gọi tiếp dịch vụ khác thì chỉ còn phần thời gian **còn lại**.

## 5. Retry đúng cách

```
Lần 1 thất bại → chờ 100ms → lần 2 → chờ 200ms → lần 3 → chờ 400ms → bỏ cuộc
                      (exponential backoff)    + ngẫu nhiên ± (jitter)
```

| Nguyên tắc | Vì sao |
|---|---|
| **Chỉ retry thao tác idempotent** | Nếu không, retry tạo ra hậu quả lặp |
| **Chỉ retry lỗi tạm thời** | Timeout, 503, 429, lỗi mạng, deadlock DB: retry. 400, 404, 409 nghiệp vụ: **không** |
| **Exponential backoff** | Cho bên kia thời gian hồi phục |
| **Jitter** | Tránh hàng nghìn client retry **cùng lúc** (thundering herd) |
| **Giới hạn số lần** và **tổng thời gian** | Không retry vô hạn |
| **Retry ở một tầng** | Mỗi tầng retry 3 lần, 4 tầng = 3⁴ = 81 lần gọi xuống đáy ("retry storm") |
| Tôn trọng `Retry-After` | Server bảo đợi bao lâu |

Thư viện: **Resilience4j** (Retry, CircuitBreaker, TimeLimiter, Bulkhead), Spring Retry. Kết hợp với circuit breaker ở [G9.04](../gd9-system-design/04-rate-limiting-resilience.md).

## 6. Bức tranh tổng hợp: một luồng thanh toán an toàn

1. Client sinh `Idempotency-Key`, gọi `POST /bookings`.
2. Server kiểm tra key; tạo booking `PENDING_PAYMENT` (idempotent theo `holdId`).
3. Gọi cổng thanh toán **với timeout**, truyền **idempotency key của chính nó** cho cổng (để retry không trừ tiền hai lần).
4. Timeout → **không biết** đã trừ tiền chưa → truy vấn trạng thái giao dịch, hoặc chờ **webhook** ([G4.02](02-openapi-grpc-graphql.md)).
5. Webhook đến (có thể trùng, có thể đến trễ) → xử lý idempotent theo ID giao dịch.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Retry `POST` không có idempotency key | Thêm key, hoặc khóa tự nhiên + `UNIQUE` |
| Không có timeout | Mọi lời gọi mạng đều có timeout |
| Retry lỗi 400/409 | Chỉ retry lỗi tạm thời |
| Retry ngay lập tức, không jitter | Backoff + jitter |
| Retry ở mọi tầng | Retry ở một tầng (thường gần client nhất) |
| Coi timeout = thất bại chắc chắn | Timeout = **không biết**; kiểm tra lại trạng thái |

## Tóm tắt

- Mạng có ba kết quả: thành công, thất bại, **không biết**. Xử lý "không biết" bằng retry, và retry chỉ an toàn khi idempotent.
- Idempotent bằng khóa tự nhiên (`holdId`) hoặc `Idempotency-Key`, có `UNIQUE` ở DB.
- Mọi lời gọi mạng có timeout; retry lỗi tạm thời với backoff + jitter, có giới hạn, ở một tầng.

## Bài tập

1. Thao tác nào idempotent: (a) `seat.status = HELD`; (b) `waitlist.add(user)` (list cho phép trùng); (c) `waitlist.add(user)` (set); (d) gửi email?
2. Viết test cho SEAT-04: confirm cùng một hold hai lần trả về **cùng** `BookingId` và chỉ có một booking.
3. Dịch vụ email p99 = 800ms. Đặt timeout và chính sách retry thế nào?

<details>
<summary>Xem đáp án</summary>

1. (a) ✅; (b) ❌ (thêm hai lần thành hai mục); (c) ✅; (d) ❌ (khách nhận hai email). Cần khóa idempotency.
2. ```java
   @Test
   void confirmingTwiceReturnsSameBooking() {
     Hold hold = event.hold(customer, Set.of(A1), now, Duration.ofMinutes(10));
     Booking first = event.confirm(hold.id(), now);
     Booking second = event.confirm(hold.id(), now);
     assertThat(second.id()).isEqualTo(first.id());
     assertThat(bookings.findAll()).hasSize(1);
   }
   ```
3. Timeout khoảng 1,5–2 giây; retry tối đa 3 lần với backoff 200ms, 400ms, 800ms + jitter, chỉ với timeout/5xx/429; gửi kèm idempotency key nếu nhà cung cấp hỗ trợ. Hoặc tốt hơn: gửi qua hàng đợi, worker lo retry ([G4.11](11-message-queue.md)).

</details>

## Đọc thêm

- Stripe docs: "Idempotent requests"; Stripe blog: "Designing robust and predictable APIs with idempotency"
- AWS Builders' Library: "Timeouts, retries, and backoff with jitter"
- resilience4j.readme.io
