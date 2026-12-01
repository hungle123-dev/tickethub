# G3.06 — Mô hình hóa: UML, C4, ERD

> Mức: 🟢 · Đọc trong: 40 phút · Học trước: đọc lại DOM-01 · Roadmap: GĐ3 "UML (class, sequence, state, use case), C4 model, ERD"

## Vì sao cần?

"Một bức hình bằng nghìn lời nói." Giải thích kiến trúc bằng 3 trang văn bản thì không ai đọc; một sơ đồ tốt cho người khác hiểu trong 2 phút. Sơ đồ còn giúp **chính bạn** phát hiện thiết kế sai trước khi viết code: DOM-01 phát hiện "trạng thái ghế không thể thuộc về Venue" nhờ vẽ class diagram.

## 1. Nguyên tắc chung

- Mỗi sơ đồ trả lời **một câu hỏi** cho **một nhóm người đọc**.
- Vừa đủ chi tiết; không vẽ mọi class, mọi trường.
- Có **chú thích** ký hiệu và tiêu đề.
- **Sơ đồ dưới dạng code** (Mermaid, PlantUML, Structurizr) lưu trong repo → review được trong PR, không bị lỗi thời âm thầm như file ảnh. GitHub hiển thị Mermaid trực tiếp.

## 2. UML: bốn loại hay dùng nhất

### Class diagram: cấu trúc tĩnh
Ai có gì, quan hệ ra sao. Xem `docs/architecture/class-diagram-m0.md`.

| Ký hiệu Mermaid | Quan hệ | Ví dụ TicketHub |
|---|---|---|
| `A *-- B` | Composition: B sống/chết cùng A | `Event *-- SeatMap` |
| `A o-- B` | Aggregation: A chứa B nhưng B tồn tại độc lập | |
| `A --> B` | Association: A tham chiếu B | `Seat --> Zone` |
| `A ..> B` | Dependency: A dùng B lỏng lẻo | `Booking ..> Event` (chỉ giữ ID) |
| `A ..|> B` | Cài đặt interface | `FixedZonePricing ..|> PricingPolicy` |
| `A --|> B` | Kế thừa | |
| `"1" "*"` | Bội số | `Event "*" --> "1" Venue` |

### Sequence diagram: ai gọi ai, theo thứ tự nào
Rất hữu ích để mô tả **một luồng** cụ thể:

```mermaid
sequenceDiagram
    actor Khách
    participant CLI
    participant HoldSeats as HoldSeats (use case)
    participant Repo as EventRepository
    participant Event
    Khách->>CLI: seat hold e1 A1 A2 --ttl 600
    CLI->>HoldSeats: execute(request)
    HoldSeats->>Repo: findById(e1)
    Repo-->>HoldSeats: Event
    HoldSeats->>Event: hold(customer, {A1,A2}, now, ttl)
    alt có ghế không trống
        Event-->>HoldSeats: SeatNotAvailableException
        HoldSeats-->>CLI: lỗi
    else tất cả trống
        Event-->>HoldSeats: Hold
        HoldSeats->>Repo: save(event)
        HoldSeats-->>CLI: Hold h-123
    end
    CLI-->>Khách: "Đã giữ A1, A2 tới 19:10"
```

### State diagram: vòng đời
Ba sơ đồ trạng thái của Seat, Hold, Booking trong `class-diagram-m0.md`. Mỗi mũi tên → một test trong `SeatTransitionTest`.

### Use case diagram
Tác nhân và chức năng ở mức cao. Ít dùng trong Agile; user story thường thay thế.

## 3. C4 model: kiến trúc theo 4 mức thu phóng

Hình dung: **Google Maps**: quốc gia → thành phố → khu phố → tòa nhà. Mỗi mức cho một nhóm người đọc khác nhau.

| Mức | Trả lời | Người đọc |
|---|---|---|
| **1. Context** | Hệ thống của ta và thế giới xung quanh (người dùng, hệ thống ngoài) | Tất cả, kể cả người không kỹ thuật |
| **2. Container** | Các khối **chạy được/triển khai được**: API, database, cache, queue | Kỹ sư, vận hành |
| **3. Component** | Các thành phần lớn bên trong một container | Kỹ sư làm trong container đó |
| **4. Code** | Class | Hiếm khi cần vẽ tay (IDE sinh được) |

"Container" trong C4 **không phải** Docker container, mà là "một thứ chạy riêng": web app, database, mobile app.

### Context TicketHub (mục tiêu M9)
```mermaid
flowchart LR
    K[Khách mua vé] --> TH[TicketHub]
    O[Ban tổ chức] --> TH
    TH --> PG[Cổng thanh toán]
    TH --> EM[Dịch vụ email]
```

### Container TicketHub (M3+)
```mermaid
flowchart LR
    U[Trình duyệt] -->|HTTPS/JSON| API[TicketHub API<br/>Spring Boot]
    API -->|SQL| DB[(PostgreSQL)]
    API -->|giữ ghế TTL| R[(Redis)]
    API -->|sự kiện| Q[[Message queue]]
    Q --> W[Worker gửi email]
```

M2 yêu cầu vẽ C4 mức 1–3 cho TicketHub.

## 4. ERD: sơ đồ quan hệ thực thể

Mô tả **bảng database** và quan hệ ([G0.17](../gd0-nen-tang/17-ly-thuyet-csdl.md)):

```mermaid
erDiagram
    EVENTS ||--o{ SEATS : "có"
    EVENTS ||--o{ BOOKINGS : "có"
    CUSTOMERS ||--o{ BOOKINGS : "đặt"
    BOOKINGS ||--|{ BOOKING_SEATS : "gồm"
    SEATS ||--o{ BOOKING_SEATS : "xuất hiện trong"
    EVENTS { bigint id PK
             varchar name
             timestamptz starts_at }
    SEATS  { bigint id PK
             bigint event_id FK
             varchar code
             varchar status
             int version }
```

Ký hiệu crow's foot: `||` đúng một, `o{` không hoặc nhiều, `|{` một hoặc nhiều.

**Lưu ý:** mô hình domain (class diagram) và mô hình dữ liệu (ERD) **không nhất thiết giống nhau**. `Money` là một class nhưng thành hai cột; `SeatMap` là class nhưng không có bảng riêng.

## Trong TicketHub

| Sơ đồ | Ở đâu | Mốc |
|---|---|---|
| Class + state | `docs/architecture/class-diagram-m0.md` | M0 (đã có) |
| Sequence cho luồng giữ ghế, đặt vé | `docs/architecture/` | M2 |
| C4 Context, Container, Component | `docs/architecture/c4.md` | M2 |
| ERD | `docs/architecture/erd.md` | M3 |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Một sơ đồ cố nhồi mọi thứ | Tách theo câu hỏi/mức C4 |
| Sơ đồ ảnh PNG, code đổi mà sơ đồ không đổi | Sơ đồ dạng code trong repo, cập nhật trong cùng PR |
| Mũi tên không có nhãn | Ghi nhãn: "gọi HTTP", "đọc/ghi SQL" |
| ERD = class diagram | Mô hình domain và dữ liệu phục vụ mục đích khác nhau |

## Tóm tắt

- Mỗi sơ đồ: một câu hỏi, một nhóm người đọc, vừa đủ chi tiết, lưu dạng code.
- UML hay dùng: class (cấu trúc), sequence (luồng), state (vòng đời).
- C4: Context → Container → Component → Code.
- ERD cho database; khác với mô hình domain.

## Bài tập

1. Vẽ sequence diagram (Mermaid) cho `booking confirm <holdId>` gồm cả trường hợp hold hết hạn.
2. Vẽ C4 Context cho TicketHub, thêm tác nhân "Nhân viên soát vé".
3. Từ class diagram M0, liệt kê 3 điểm mà ERD sẽ khác với class diagram.

<details>
<summary>Xem đáp án</summary>

1. Các participant: Khách, CLI, `ConfirmBooking`, `EventRepository`, `Event`, `BookingRepository`. Có khối `alt` cho "hold hết hạn → HoldExpiredException" và "còn hạn → Event.confirm → tạo Booking → save cả hai".
2. Thêm `S[Nhân viên soát vé] -->|quét mã vé| TH`.
3. Ví dụ: `Money` thành hai cột `amount` + `currency`; `SeatMap` không có bảng riêng (ghế lưu trong `seats` với `event_id`); quan hệ Booking–Seat cần bảng trung gian `booking_seats`; `Waitlist` có thể thành bảng `waitlist_entries` có cột thứ tự.

</details>

## Đọc thêm

- c4model.com (Simon Brown)
- mermaid.js.org: Class, Sequence, State, ER diagrams
- *UML Distilled* (Martin Fowler): ngắn, thực dụng
