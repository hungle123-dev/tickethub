# G3.09 — Domain-Driven Design (DDD)

> Mức: 🟢 · Đọc trong: 50 phút · Học trước: SEAT-01 · Roadmap: GĐ3 "DDD: bounded context, aggregate, entity, value object, ubiquitous language"

## Vì sao cần?

Phần khó nhất của phần mềm nghiệp vụ không phải công nghệ, mà là **hiểu đúng và diễn đạt đúng nghiệp vụ** trong code. DDD là bộ công cụ cho việc đó. Bạn **đã dùng DDD** trong Sprint 1–2 mà có thể chưa biết tên: glossary, value object, aggregate root `Event`.

## 1. Ubiquitous language: ngôn ngữ chung

Kỹ sư, chuyên gia nghiệp vụ, tài liệu, và **code** dùng **cùng một bộ từ**, cùng nghĩa.

`docs/glossary.md` của TicketHub là ví dụ:
- **Hold** (giữ ghế): quyền tạm thời trên ghế, có hạn. Không gọi là "reservation", "lock", "cart".
- **Booking** (đặt vé): đã xác nhận. Không gọi là "order".

Vì sao quan trọng? Khi chuyên gia nói "khách hủy hold" và code có `cancelReservation()`, `unlockSeats()`, `removeCartItem()`... thì mỗi lần trao đổi phải "dịch", và lỗi sinh ra trong lúc dịch.

👉 Thấy từ mới trong cuộc trò chuyện → cập nhật glossary → dùng đúng tên đó trong code.

## 2. Các khối xây dựng (tactical DDD)

### Entity
Có **danh tính**, thay đổi theo thời gian: `Seat`, `Hold`, `Booking`, `Event` ([G0.03](../gd0-nen-tang/03-value-object-entity.md)).

### Value object
Bằng nhau theo giá trị, **bất biến**: `Money`, `SeatCode`, `EventId`. Ưu tiên value object bất cứ khi nào có thể.

### Aggregate và aggregate root
**Aggregate** = một cụm entity và value object được coi là **một đơn vị nhất quán**. **Aggregate root** là **cửa duy nhất** để thay đổi cụm đó.

Hình dung: **một chiếc ô tô**. Bạn lái xe qua vô lăng, bàn đạp (root). Bạn không trực tiếp quay bánh xe hay bơm xăng vào xi-lanh.

```
Event (root) ─┬─ SeatMap ── Seat × N
              ├─ Hold × N
              └─ Waitlist
```

Luật của aggregate:
1. **Bên ngoài chỉ giữ tham chiếu tới root**, không giữ tham chiếu tới `Seat` bên trong.
2. **Mọi thay đổi đi qua root**: `event.hold(...)`, không `seat.hold()` từ bên ngoài.
3. Root **bảo vệ bất biến** (invariant) của cả cụm: "không ghế nào bị bán hai lần", "giữ nhiều ghế là all-or-nothing".
4. **Một transaction thay đổi một aggregate** (lý tưởng).
5. Aggregate khác tham chiếu tới nhau **bằng ID**: `Booking` giữ `EventId`, không giữ đối tượng `Event`.

Vì sao `Booking` là aggregate riêng? Xem quyết định 3.3 trong `docs/architecture/class-diagram-m0.md`: vòng đời riêng, không muốn mỗi thao tác booking phải khóa cả sự kiện.

### Kích thước aggregate: cân bằng
| Quá lớn | Quá nhỏ |
|---|---|
| Khóa nhiều, tranh chấp cao, tải chậm | Không bảo vệ được bất biến chung |
| `Event` chứa cả mọi `Booking` lịch sử | Mỗi `Seat` là một aggregate → không làm được "giữ 4 ghế all-or-nothing" |

### Domain service
Logic nghiệp vụ **không thuộc tự nhiên về entity nào**, ví dụ "gợi ý N ghế liền nhau tốt nhất" (SEAT-05) cần nhìn cả sơ đồ với một hàm chấm điểm. Đặt trong một class domain không trạng thái: `SeatSuggester`.

### Repository
Ảo giác về một **collection trong bộ nhớ** chứa các aggregate: `findById`, `save`. **Mỗi aggregate root một repository** (`EventRepository`, `BookingRepository`), không có `SeatRepository`.

### Domain event
Điều **đã xảy ra** có ý nghĩa nghiệp vụ: `SeatsHeld`, `BookingConfirmed`, `HoldExpired`. Dùng để phản ứng ở aggregate/module khác ([G3.05](05-pattern-behavioral.md), [G3.08](08-monolith-microservices.md)).

### Factory
Tạo aggregate phức tạp, bảo đảm hợp lệ từ đầu: `Event.create(name, startsAt, rows, cols)` ([G3.03](03-pattern-creational.md)).

## 3. Rich domain model và anemic domain model

```java
// ❌ Anemic: entity chỉ có dữ liệu, luật nằm trong "service"
class Seat { SeatStatus status; getStatus(); setStatus(); }
class SeatService {
  void hold(Seat s) { if (s.getStatus() != AVAILABLE) throw ...; s.setStatus(HELD); }
}

// ✅ Rich: luật nằm trong chính entity
class Seat { void hold() { if (status != AVAILABLE) throw ...; status = HELD; } }
```
Anemic model làm luật rải rác ở nhiều service và ai cũng `setStatus` được. TicketHub dùng **rich model**.

## 4. Strategic DDD: bounded context

Cùng một từ có thể mang **nghĩa khác nhau** ở các phần khác nhau của doanh nghiệp.

"**Event**":
- trong **catalog**: tên, mô tả, ảnh, nghệ sĩ, ngày giờ;
- trong **inventory**: sơ đồ ghế, trạng thái từng ghế;
- trong **analytics**: số vé bán, doanh thu.

Cố tạo **một** class `Event` phục vụ cả ba → class khổng lồ, ai cũng sửa. **Bounded context** = ranh giới trong đó một mô hình và một ngôn ngữ có nghĩa nhất quán. Mỗi context có mô hình riêng; context giao tiếp qua ID và hợp đồng rõ ràng.

**Context map**: sơ đồ các context và quan hệ (ai phụ thuộc ai, ai dịch mô hình của ai: "anti-corruption layer" khi tích hợp hệ thống cũ/bên ngoài).

Bounded context là ứng viên tự nhiên cho **module** trong modular monolith, hoặc **service** trong microservices ([G3.08](08-monolith-microservices.md)).

## 5. Khám phá nghiệp vụ

- **Event Storming**: workshop dán giấy note màu: sự kiện nghiệp vụ (cam), lệnh (xanh), aggregate (vàng), chính sách... dọc theo dòng thời gian. Rất nhanh để hiểu một nghiệp vụ mới.
- Hỏi chuyên gia về **trường hợp đặc biệt**: "Nếu hai người cùng bấm một lúc?", "Nếu sự kiện bị hoãn?".

## Trong TicketHub

| Khái niệm DDD | TicketHub |
|---|---|
| Ubiquitous language | `docs/glossary.md` |
| Value object | `SeatCode`, `Money`, các ID |
| Entity | `Seat`, `Hold`, `Ticket` |
| Aggregate root | `Event` (ghế, hold, hàng chờ), `Booking` |
| Domain service | `SeatSuggester` (SEAT-05) |
| Repository | `EventRepository`, `BookingRepository` |
| Use case phối hợp 2 aggregate | `ConfirmBooking`, `CancelBooking` |
| Bounded context (M2) | catalog, inventory, booking, notification |

**SEAT-01** là lúc dựng aggregate `Event` thật: `Event.create(...)` dựng `SeatMap`, và `EventRepository` lưu `Event`.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Code dùng từ khác glossary | Đổi tên cho khớp |
| Gọi thẳng `seat.hold()` từ use case | Đi qua `event.hold(...)` |
| Repository cho mọi entity | Chỉ cho aggregate root |
| Aggregate giữ tham chiếu đối tượng tới aggregate khác | Giữ ID |
| Áp DDD đầy đủ cho CRUD đơn giản | DDD đáng giá khi nghiệp vụ phức tạp |

## Tóm tắt

- Ngôn ngữ chung giữa nghiệp vụ và code (glossary).
- Entity, value object; aggregate root là cửa duy nhất, bảo vệ bất biến; aggregate khác tham chiếu bằng ID.
- Rich model: luật nằm trong entity.
- Bounded context: mỗi phần nghiệp vụ một mô hình nhất quán.

## Bài tập

1. Liệt kê 3 bất biến (invariant) mà aggregate `Event` phải bảo vệ.
2. Vì sao không có `SeatRepository`?
3. Một use case cần: giữ ghế (Event) **và** trừ điểm thưởng của khách (Customer). Nên làm trong một transaction hay hai? Gợi ý cách làm.
4. Viết 3 domain event mà TicketHub nên có, đặt tên đúng thì quá khứ.

<details>
<summary>Xem đáp án</summary>

1. (a) Không ghế nào ở trạng thái BOOKED trong hai booking hợp lệ. (b) Giữ nhiều ghế là all-or-nothing. (c) Một hold chỉ chứa ghế của chính sự kiện đó và không vượt số ghế tối đa mỗi lần giữ. (Cũng có thể: hold hết hạn thì ghế được trả lại.)
2. `Seat` nằm trong aggregate `Event`. Lưu/tải ghế riêng lẻ sẽ cho phép thay đổi ghế mà không qua `Event`, phá vỡ bất biến. Lưu `Event` là lưu cả ghế của nó.
3. Lý tưởng là hai transaction (hai aggregate). Giữ ghế trước; phát `SeatsHeld`; một handler trừ điểm. Nếu trừ điểm thất bại → hành động bù (nhả hold). Nếu nghiệp vụ bắt buộc nhất quán tức thì và cả hai cùng một database, có thể chấp nhận một transaction như một ngoại lệ có ghi chú lý do.
4. `SeatsHeld`, `HoldExpired`, `BookingConfirmed`, `BookingCancelled`.

</details>

## Đọc thêm

- *Domain-Driven Design Distilled* (Vaughn Vernon): ngắn, nên đọc đầu tiên
- *Implementing Domain-Driven Design* (Vaughn Vernon), chương về Aggregates
- *Domain-Driven Design* (Eric Evans): "Blue Book" gốc
- eventstorming.com
