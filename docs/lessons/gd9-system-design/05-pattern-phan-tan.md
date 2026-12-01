# G9.05 — Saga, Outbox, CQRS, Event Sourcing

> Mức: 🔴 · Đọc trong: 45 phút · Học trước: G4.06, G4.11, M8 · Roadmap: GĐ9 "Saga, Outbox, CQRS, Event Sourcing"

## Vì sao cần?

Trong một database, giao dịch ACID lo mọi thứ: "giữ ghế + tạo booking + ghi thanh toán" hoặc thành công hết, hoặc không gì cả ([G4.06](../gd4-backend/06-transaction.md)). Khi luồng nghiệp vụ trải qua **nhiều hệ thống** (DB của bạn, cổng thanh toán, message queue, dịch vụ email), không còn một giao dịch chung. Các pattern này giải quyết: **làm sao giữ dữ liệu nhất quán khi không có giao dịch phân tán?**

## 1. Vấn đề "ghi hai nơi" (dual write)

```java
@Transactional
void confirm(Booking b) {
  bookings.save(b);                        // 1. ghi DB
  broker.publish(new BookingConfirmed(b)); // 2. gửi message
}
```
- DB commit, gửi message lỗi → booking có nhưng không ai gửi email.
- Gửi message trước, DB rollback → email "đã xác nhận" cho booking không tồn tại.

Không có thứ tự nào an toàn. Giao dịch phân tán (2PC/XA) giữa DB và broker thì chậm, phức tạp, ít được hỗ trợ.

## 2. Transactional Outbox

Ghi message vào **bảng outbox trong cùng giao dịch DB**; một tiến trình riêng đọc outbox và gửi lên broker.

```
┌─────────── một giao dịch DB ──────────┐
│ INSERT INTO bookings ...              │
│ INSERT INTO outbox (type, payload) ...│
└───────────────────────────────────────┘
           │
   [Relay] đọc outbox chưa gửi → publish lên RabbitMQ → đánh dấu đã gửi
```

- Booking và "ý định gửi message" **cùng commit hoặc cùng rollback**.
- Relay: polling (`SELECT ... WHERE sent_at IS NULL ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED`) hoặc **CDC** (Debezium đọc WAL của PostgreSQL).
- Đảm bảo **at-least-once**: relay có thể gửi trùng (gửi xong nhưng chưa kịp đánh dấu) → consumer phải **idempotent** (lưu ID message đã xử lý — **Inbox pattern**) ([G4.12](../gd4-backend/12-idempotency-retry.md)).

Outbox là pattern quan trọng nhất trong bài này; TicketHub dùng nó ở M6.

## 3. Saga

Một giao dịch nghiệp vụ dài = chuỗi **giao dịch cục bộ**; mỗi bước có **hành động bù trừ** (compensation) nếu bước sau thất bại.

Luồng mua vé:
```
1. Giữ ghế (DB TicketHub)            ⟲ bù: nhả ghế
2. Trừ tiền (cổng thanh toán)        ⟲ bù: hoàn tiền
3. Xác nhận booking (DB TicketHub)   (bước cuối; sau bước này không bù nữa)
4. Gửi email                         (không cần bù; retry tới khi thành công)

Bước 2 thất bại → chạy bù bước 1 (nhả ghế).
Bước 3 thất bại sau khi đã trừ tiền → bù bước 2 (hoàn tiền), rồi bù bước 1.
```

### Hai kiểu điều phối
| | **Choreography** (vũ đạo) | **Orchestration** (nhạc trưởng) |
|---|---|---|
| Cách | Mỗi bên nghe sự kiện và tự làm bước tiếp | Một bộ điều phối gọi từng bước, quản lý trạng thái saga |
| ✅ | Không có trung tâm; ít phụ thuộc | Luồng nhìn thấy rõ ở một chỗ; dễ theo dõi, dễ xử lý lỗi |
| ❌ | Khó thấy toàn cảnh; dễ thành "mì sợi sự kiện" | Bộ điều phối là thành phần thêm |
| Hợp | 2–3 bước đơn giản | Luồng nhiều bước, nhiều nhánh lỗi |

Với TicketHub, orchestration trong use case `PurchaseTickets` (một máy trạng thái lưu trong DB: `SEATS_HELD → PAYMENT_PENDING → PAID → CONFIRMED` / `→ COMPENSATING → CANCELLED`) dễ hiểu và dễ test hơn. Công cụ chuyên dụng: Temporal, Camunda.

Lưu ý saga:
- **Không có isolation**: giữa các bước, dữ liệu trung gian nhìn thấy được (ghế đang HELD). Thiết kế trạng thái trung gian có nghĩa nghiệp vụ.
- Hành động bù phải **idempotent** và **luôn thành công được** (retry tới khi xong).
- Một số việc **không bù được** (email đã gửi) → đặt cuối chuỗi, hoặc gửi email "xin lỗi" như một dạng bù.

## 4. CQRS (Command Query Responsibility Segregation)

Tách **mô hình ghi** (command: giữ ghế, xác nhận — cần bất biến, giao dịch, domain phong phú) khỏi **mô hình đọc** (query: sơ đồ ghế để hiển thị, báo cáo — cần nhanh, định hình theo màn hình).

```
Command ──► [Domain model: Event, Seat, Booking] ──► DB ghi
                                     │ sự kiện (outbox)
                                     ▼
Query  ◄── [Read model: seat_map_view, sales_report] ◄── cập nhật bất đồng bộ
```

- Mức nhẹ (rất phổ biến): cùng DB, nhưng truy vấn đọc dùng SQL/DTO riêng tối ưu cho màn hình, không đi qua aggregate.
- Mức đầy đủ: read model ở kho riêng (Redis, Elasticsearch), cập nhật từ sự kiện → **eventual consistency** cho phía đọc ([G9.03](03-cap-consistency.md)).
- ✅ Tối ưu đọc và ghi độc lập; scale độc lập. ❌ Phức tạp; dữ liệu đọc có độ trễ.

Dùng khi đọc và ghi **khác nhau rõ rệt** về hình dạng hoặc tải (TicketHub: sơ đồ ghế bị đọc hàng nghìn lần/giây, ghi ít hơn nhiều).

## 5. Event Sourcing

Không lưu **trạng thái hiện tại**; lưu **chuỗi sự kiện** đã xảy ra. Trạng thái = **phát lại** các sự kiện.

```
SeatHeld(A1, hold-7, 10:00:01)
HoldConfirmed(hold-7, booking-3, 10:03:12)
BookingCancelled(booking-3, 12:00:00)
SeatReleased(A1, 12:00:00)
→ trạng thái hiện tại của A1: AVAILABLE
```

- ✅ Lịch sử đầy đủ (audit miễn phí); "du hành thời gian" (trạng thái lúc 10:05 là gì?); dựng read model mới từ lịch sử; hợp tự nhiên với CQRS.
- ❌ Phức tạp: tiến hóa schema của sự kiện, snapshot khi chuỗi dài, truy vấn trạng thái cần read model, khó "xóa" dữ liệu cá nhân.
- **Không** cần event sourcing để có audit log hay để dùng sự kiện tích hợp (outbox là đủ).

Với TicketHub: **không dùng** event sourcing cho hệ thống chính. Bài tập thú vị: so sánh nó với **lịch sử undo** của SEAT-08 (stack lệnh Command pattern) — hai ý tưởng có họ hàng.

## 6. Domain event và integration event

- **Domain event**: sự kiện trong một bounded context (`SeatHeld`), dùng nội bộ ([G3.09](../gd3-thiet-ke/09-ddd.md)).
- **Integration event**: hợp đồng công khai giữa các hệ thống (`BookingConfirmed` v1), phải giữ ổn định, có phiên bản → như một API ([G5.04](../gd5-kiem-thu/04-e2e-contract-load.md)).

## Trong TicketHub

| Mốc | Việc |
|---|---|
| M6 | **Outbox** cho `BookingConfirmed` → RabbitMQ → worker email (inbox idempotent) |
| M6–M7 | **Saga orchestration** cho mua vé với cổng thanh toán; bù trừ: hoàn tiền, nhả ghế; test mọi nhánh lỗi bằng WireMock |
| M8 | CQRS nhẹ: read model sơ đồ ghế trong Redis cập nhật từ sự kiện; ghi vẫn qua domain + PostgreSQL |
| — | ADR: "Vì sao không dùng event sourcing" |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Ghi DB rồi publish message trực tiếp | Outbox |
| Consumer không idempotent với at-least-once | Inbox / kiểm tra ID đã xử lý |
| Saga thiếu hành động bù cho một nhánh lỗi | Liệt kê mọi bước × mọi điểm lỗi; test từng nhánh |
| Áp dụng CQRS + event sourcing cho CRUD đơn giản | Chỉ dùng khi lợi ích rõ ràng |
| Integration event thay đổi tùy tiện | Coi như API: phiên bản, tương thích ngược |

## Tóm tắt

- Dual write không an toàn; **Outbox** ghi message cùng giao dịch DB, relay gửi đi; consumer idempotent.
- **Saga**: chuỗi giao dịch cục bộ + bù trừ; choreography vs orchestration.
- **CQRS**: tách mô hình ghi và đọc; đọc thường eventual.
- **Event sourcing**: lưu sự kiện thay trạng thái; mạnh nhưng phức tạp — dùng có chủ đích.

## Bài tập

1. Vẽ máy trạng thái của saga mua vé, gồm mọi nhánh lỗi và bù trừ.
2. Relay outbox gửi message thành công nhưng crash trước khi đánh dấu `sent_at`. Chuyện gì xảy ra? Hệ thống có sai không?
3. Thiết kế bảng `outbox` (các cột) cho PostgreSQL.

<details>
<summary>Xem đáp án</summary>

1. `STARTED → SEATS_HELD → PAYMENT_PENDING → PAID → CONFIRMED`. Lỗi giữ ghế → `FAILED` (không cần bù). Lỗi/timeout thanh toán → hỏi lại trạng thái giao dịch ở cổng (idempotency key) → thật sự thất bại → `COMPENSATING` (nhả ghế) → `CANCELLED`. Lỗi xác nhận sau khi đã trả tiền (hold hết hạn đúng lúc) → `COMPENSATING` (hoàn tiền, nhả ghế) → `CANCELLED` + thông báo khách.
2. Lần chạy sau, relay gửi **lại** message đó → consumer nhận trùng. Hệ thống không sai **nếu** consumer idempotent (kiểm tra `message_id` đã xử lý, ví dụ bảng `processed_messages` với khóa chính `message_id`). Đây là at-least-once.
3. ```sql
   CREATE TABLE outbox (
     id            BIGSERIAL PRIMARY KEY,
     message_id    UUID        NOT NULL UNIQUE,
     aggregate_id  TEXT        NOT NULL,      -- giữ thứ tự theo aggregate nếu cần
     type          TEXT        NOT NULL,      -- 'BookingConfirmed.v1'
     payload       JSONB       NOT NULL,
     created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
     sent_at       TIMESTAMPTZ
   );
   CREATE INDEX outbox_unsent ON outbox (id) WHERE sent_at IS NULL;
   ```

</details>

## Đọc thêm

- *Microservices Patterns* (Chris Richardson), chương 3–4, 6; microservices.io/patterns
- martinfowler.com: "CQRS", "Event Sourcing"
- debezium.io (CDC, outbox event router)
