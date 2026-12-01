# G3.01 — Nguyên lý thiết kế: SOLID, coupling, cohesion, Law of Demeter

> Mức: 🟢 · Đọc trong: 50 phút · Học trước: DOM-05 · Roadmap: GĐ3 "SOLID, DRY, KISS, YAGNI, Law of Demeter, coupling/cohesion"

## Vì sao cần?

Pattern và kiến trúc thay đổi theo thời gian; **nguyên lý** thì không. Chúng giúp trả lời câu hỏi mỗi ngày: "đặt đoạn code này vào đâu?", "class này có làm quá nhiều không?", "vì sao sửa một chỗ mà vỡ ba chỗ?".

## 1. Coupling và cohesion: hai thước đo gốc

Hình dung: **tủ quần áo**.
- **Cohesion cao** (gắn kết): mỗi ngăn chứa những thứ **cùng loại** (ngăn áo, ngăn tất). Tìm gì là biết ngay ở đâu.
- **Coupling thấp** (phụ thuộc): các ngăn **độc lập**; rút ngăn tất không làm đổ ngăn áo.

| | Mục tiêu | Dấu hiệu xấu |
|---|---|---|
| **Cohesion** | Cao: mọi thứ trong module phục vụ **một mục đích** | Class `Utils` chứa đủ thứ không liên quan |
| **Coupling** | Thấp: module biết **càng ít** về module khác càng tốt | Sửa `Seat` làm vỡ CLI, báo cáo, test của module khác |

Hầu hết nguyên lý bên dưới là cách cụ thể để đạt **cohesion cao, coupling thấp**.

## 2. SOLID

### S — Single Responsibility Principle
> Một module chỉ nên có **một lý do để thay đổi** (chịu trách nhiệm trước **một** nhóm người).

```java
// ❌ Đổi luật giữ ghế, đổi cách in, đổi định dạng file đều phải sửa class này
class SeatService {
  void hold(...) { ... }          // nghiệp vụ
  void printMap(...) { ... }      // giao diện
  void saveToJson(...) { ... }    // lưu trữ
}
```
✅ TicketHub tách: domain (`Event`, `Seat`), CLI (in ấn), infrastructure (lưu trữ). Đây chính là DOM-05.

### O — Open/Closed Principle
> **Mở** để mở rộng, **đóng** để sửa đổi: thêm hành vi mới bằng code **mới**, không sửa code cũ đã chạy ổn.

DOM-04: thêm chính sách giá mới = thêm class cài đặt `PricingPolicy`, không sửa `if/else` ở đâu cả ([G0.02](../gd0-nen-tang/02-oop.md), đa hình).

### L — Liskov Substitution Principle
> Class con phải **thay thế được** class cha mà không làm sai chương trình.

```java
// ❌ Vi phạm: "là một" PricingPolicy nhưng ném lỗi ở chỗ cha hứa trả giá
class FreeEventPricing implements PricingPolicy {
  public Money priceOf(Seat s, Instant at) { throw new UnsupportedOperationException(); }
}
// ✅ Trả Money.zero(VND): giữ đúng hợp đồng
```
Ví dụ kinh điển: `Square extends Rectangle` sai vì `setWidth` của hình vuông làm đổi cả chiều cao, phá kỳ vọng của code dùng `Rectangle`.

### I — Interface Segregation Principle
> Đừng bắt client phụ thuộc vào method mà nó **không dùng**. Nhiều interface nhỏ tốt hơn một interface "béo".

```java
// ❌ Use case chỉ cần đọc mà vẫn thấy cả save/delete
interface EventRepository { findById; findAll; save; delete; exportCsv; ... }

// ✅ Tách theo nhu cầu
interface EventReader { Optional<Event> findById(EventId id); }
interface EventWriter { void save(Event event); }
```

### D — Dependency Inversion Principle
> Module cấp cao (nghiệp vụ) **không phụ thuộc** module cấp thấp (database, file). Cả hai phụ thuộc vào **abstraction**, và abstraction do **phía nghiệp vụ** định nghĩa.

```
❌  HoldSeats ──► JsonFileEventStore          (nghiệp vụ phụ thuộc chi tiết)

✅  HoldSeats ──► EventRepository (interface, trong application.port)
                        ▲
     JsonFileEventStore ┘ implements          (chi tiết phụ thuộc ngược vào nghiệp vụ)
```
Mũi tên phụ thuộc bị **đảo ngược**: đây là gốc của Clean/Hexagonal Architecture ([G3.07](07-kien-truc-phan-tang.md)). Cách "lắp" cài đặt vào: dependency injection ([G3.02](02-dependency-injection.md)).

## 3. Law of Demeter: "chỉ nói chuyện với bạn thân"

Một method chỉ nên gọi method của: chính nó, tham số, đối tượng nó tạo ra, trường của nó. **Không** đi xuyên qua nhiều tầng đối tượng.

```java
// ❌ "Train wreck": biết quá nhiều về cấu trúc bên trong của Event
event.seatMap().seat(code).hold();

// ✅ Bảo Event làm, Event tự lo bên trong
event.hold(customer, codes, now, ttl);
```

Ví dụ đời thường: trả tiền ở quầy, bạn **đưa tiền cho thu ngân**, không **thò tay vào ví thu ngân** để tự thối tiền.

Đây cũng là lý do `Event` là **aggregate root** và mọi thay đổi ghế đi qua `Event` ([G3.09](09-ddd.md); quyết định 3.2 trong `class-diagram-m0.md`).

**Tell, don't ask**: bảo đối tượng **làm việc**, thay vì hỏi dữ liệu của nó rồi tự quyết định thay nó.

## 4. DRY, KISS, YAGNI

Đã giới thiệu ở [G1.08](../gd1-cong-cu/08-clean-code.md). Nhắc lại trong bối cảnh thiết kế:
- **DRY**: một **luật nghiệp vụ** chỉ ở một chỗ (luật chuyển trạng thái ghế chỉ ở `Seat.transition`).
- **KISS**: M0 dùng lưu trữ trong bộ nhớ, chưa cần database.
- **YAGNI**: chưa tạo interface cho mọi class "phòng khi sau này". Chỉ tạo khi có ít nhất hai cài đặt hoặc cần ranh giới (repository, clock).

## 5. Các nguyên lý cân bằng nhau

Nguyên lý **không phải luật tuyệt đối**. Áp quá mức cũng tệ:
- SRP quá đà → 50 class mỗi class một dòng, khó theo dõi.
- OCP quá đà → interface khắp nơi "phòng khi", vi phạm YAGNI.
- DRY quá đà → gộp hai thứ giống nhau ngẫu nhiên, coupling tăng.

Câu hỏi đúng: **"Thay đổi nào có khả năng xảy ra, và thiết kế này làm thay đổi đó dễ hay khó?"**

## Trong TicketHub

| Nguyên lý | Chỗ áp dụng |
|---|---|
| SRP | DOM-05: tách `domain` / `application` / `cli` / `infrastructure` |
| OCP | DOM-04: `PricingPolicy` |
| LSP | Mọi `PricingPolicy` đều trả `Money` hợp lệ, không ném lỗi bất ngờ |
| ISP | Port nhỏ trong `application.port` |
| DIP | `application` định nghĩa `EventRepository`, `infrastructure` cài đặt |
| Demeter | Gọi `event.hold(...)`, không gọi `seat.hold()` từ ngoài |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Class `Manager`/`Helper`/`Utils` làm mọi thứ | Tách theo lý do thay đổi |
| Domain import class của database/CLI | Đảo phụ thuộc bằng interface |
| `a.b().c().d()` khắp nơi | Thêm method ở `a` |
| Interface cho mọi class | Chỉ khi cần ranh giới hoặc nhiều cài đặt |

## Tóm tắt

- Mục tiêu gốc: **cohesion cao, coupling thấp**.
- SOLID: một lý do thay đổi; mở rộng không sửa; con thay được cha; interface nhỏ; phụ thuộc vào abstraction do nghiệp vụ định nghĩa.
- Law of Demeter: chỉ nói chuyện với bạn thân; tell, don't ask.
- Nguyên lý là công cụ cân nhắc, không phải luật cứng.

## Bài tập

1. Class `BookingService` có các method: `confirm`, `cancel`, `sendEmail`, `generatePdfTicket`, `saveToDatabase`. Vi phạm nguyên lý nào? Đề xuất tách.
2. `customer.wallet().balance().subtract(price)` vi phạm gì? Viết lại.
3. Vì sao interface `EventRepository` nên nằm ở `application.port` mà không ở `infrastructure`?
4. Cho một ví dụ áp dụng OCP **quá mức** trong TicketHub M0.

<details>
<summary>Xem đáp án</summary>

1. **SRP** (nhiều lý do thay đổi: luật nghiệp vụ, kênh thông báo, định dạng vé, lưu trữ). Tách: `Booking` (domain: `confirm`, `cancel`), `Notifier` (gửi email), `TicketRenderer` (PDF), `BookingRepository` (lưu trữ), use case `ConfirmBooking` phối hợp.
2. **Law of Demeter**. Viết lại: `customer.pay(price)`; `Customer` tự lo ví và số dư.
3. Theo **DIP**: nghiệp vụ định nghĩa nó cần gì; chi tiết (JSON, PostgreSQL) phụ thuộc vào nghiệp vụ. Nếu interface nằm ở `infrastructure`, `application` sẽ phụ thuộc vào `infrastructure`, mũi tên đi sai chiều.
4. Ví dụ: tạo `SeatCodeParser` interface với một cài đặt duy nhất "phòng khi sau này có định dạng mã ghế khác". Chưa có nhu cầu → YAGNI; `SeatCode.parse` là đủ.

</details>

## Đọc thêm

- *Clean Architecture* (Robert C. Martin), phần III (SOLID)
- *Agile Software Development, Principles, Patterns, and Practices* (Robert C. Martin)
- Martin Fowler: "TellDontAsk"
