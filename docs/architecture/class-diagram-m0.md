# Mô hình nghiệp vụ M0

> Story: DOM-01 (#10) · Thuật ngữ: [../glossary.md](../glossary.md)
> Sơ đồ dùng Mermaid, GitHub hiển thị trực tiếp.

Đây là **mô hình khái niệm** cho M0: những gì có trong nghiệp vụ và quan hệ giữa chúng. Tên method là dự kiến, sẽ chốt khi viết code ở DOM-02, DOM-03 và các story SEAT.

## 1. Sơ đồ lớp

```mermaid
classDiagram
    direction TB

    class Venue {
        +String name
        +int rows
        +int seatsPerRow
        +zoneOf(SeatCode code) Zone
    }
    class Zone {
        +String name
        +char firstRow
        +char lastRow
        +Money basePrice
        +contains(SeatCode code) boolean
    }
    class Event {
        <<AggregateRoot>>
        +EventId id
        +String name
        +Instant startsAt
        +hold(CustomerId customer, Set~SeatCode~ codes, Instant now, Duration ttl) Hold
        +confirm(HoldId hold, Instant now) Booking
        +cancel(Booking booking)
        +expireHolds(Instant now) List~Hold~
    }
    class SeatMap {
        -List~Seat~ seats
        +seat(SeatCode code) Seat
        +availableCount() int
    }
    class Seat {
        <<Entity>>
        +SeatCode code
        +Zone zone
        +SeatStatus status
        +hold()
        +confirm()
        +release()
        +cancel()
    }
    class SeatCode {
        <<ValueObject>>
        +char row
        +int number
        +parse(String text)$ SeatCode
    }
    class SeatStatus {
        <<enumeration>>
        AVAILABLE
        HELD
        BOOKED
    }
    class Hold {
        <<Entity>>
        +HoldId id
        +CustomerId customer
        +Set~SeatCode~ seats
        +Instant expiresAt
        +HoldStatus status
        +isExpired(Instant now) boolean
    }
    class Booking {
        <<AggregateRoot>>
        +BookingId id
        +EventId eventId
        +CustomerId customer
        +Money total
        +BookingStatus status
        +cancel()
    }
    class Ticket {
        <<Entity>>
        +TicketCode code
        +SeatCode seat
    }
    class Waitlist {
        -Queue~WaitlistEntry~ queue
        -Set~CustomerId~ members
        +join(CustomerId customer, int count)
        +next() Optional~WaitlistEntry~
    }
    class Money {
        <<ValueObject>>
        +BigDecimal amount
        +Currency currency
        +plus(Money other) Money
    }
    class PricingPolicy {
        <<interface>>
        +priceOf(Seat seat, Instant at) Money
    }
    class FixedZonePricing
    class EarlyBirdPricing

    Event "*" --> "1" Venue : diễn ra tại
    Venue *-- "1..*" Zone
    Event *-- "1" SeatMap
    SeatMap *-- "1..*" Seat
    Seat --> "1" Zone
    Seat --> SeatCode
    Seat --> SeatStatus
    Event *-- "0..*" Hold : đang giữ
    Event *-- "1" Waitlist
    Event --> "1" PricingPolicy
    Booking ..> Event : tham chiếu bằng EventId
    Booking *-- "1..*" Ticket
    Ticket --> SeatCode
    Zone --> Money
    Booking --> Money
    FixedZonePricing ..|> PricingPolicy
    EarlyBirdPricing ..|> PricingPolicy
```

**Đọc ký hiệu:** `*--` là quan hệ sở hữu (thành phần sống và chết cùng đối tượng chứa nó), `-->` là tham chiếu, `..>` là phụ thuộc lỏng (chỉ giữ ID), `..|>` là cài đặt interface.

## 2. Sơ đồ trạng thái

### Ghế (`SeatStatus`)

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> HELD : hold()
    HELD --> BOOKED : confirm() khi lần giữ còn hạn
    HELD --> AVAILABLE : release() khi hết hạn hoặc bị hủy
    BOOKED --> AVAILABLE : cancel()
```

### Lần giữ ghế (`HoldStatus`)

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : hold()
    ACTIVE --> CONFIRMED : confirm() trước expiresAt
    ACTIVE --> EXPIRED : expireHolds(now) sau expiresAt
    CONFIRMED --> [*]
    EXPIRED --> [*]
```

### Đặt vé (`BookingStatus`)

```mermaid
stateDiagram-v2
    [*] --> CONFIRMED : tạo từ Hold
    CONFIRMED --> CANCELLED : cancel()
    CANCELLED --> [*]
```

## 3. Các quyết định thiết kế

### 3.1. Trạng thái ghế thuộc về **sự kiện**, không thuộc về địa điểm

Phác thảo ban đầu trong backlog để `Seat` (có trạng thái) nằm dưới `Venue → Zone`. Cách đó sai: nếu cùng một địa điểm có hai sự kiện, bán ghế `A1` cho sự kiện này sẽ làm ghế `A1` của sự kiện kia cũng thành "đã bán".

Vì vậy tách hai khái niệm:
- **`Venue` + `Zone`**: bố cục vật lý, dùng chung, không có trạng thái bán.
- **`Event` → `SeatMap` → `Seat`**: ghế của *một* sự kiện, có trạng thái riêng.

### 3.2. `Event` là aggregate root cho ghế, lần giữ và hàng chờ

Các luật quan trọng nhất đều liên quan đến **nhiều ghế cùng lúc** trong một sự kiện:
- giữ nhiều ghế theo kiểu tất cả hoặc không,
- không bao giờ bán một ghế hai lần,
- ghế trả lại thì chuyển cho người đầu hàng chờ.

Đặt `SeatMap`, `Hold` và `Waitlist` bên trong `Event` để mọi thay đổi trạng thái ghế **đi qua một cửa duy nhất** là các method của `Event`. Code bên ngoài không gọi thẳng `seat.hold()`. Lợi ích thêm cho CONC-02: chỉ cần khóa theo từng `Event` là bảo vệ được toàn bộ các luật trên.

### 3.3. `Booking` là aggregate riêng, tham chiếu `Event` bằng ID

Booking có vòng đời riêng (xem lại, hủy, sinh vé) kéo dài sau khi sự kiện bán xong. Nếu để trong `Event`, mỗi thao tác với một booking sẽ phải tải và khóa cả sự kiện.

Hệ quả: khi **xác nhận** hoặc **hủy**, cả `Event` (đổi trạng thái ghế) và `Booking` đều thay đổi. Việc phối hợp hai aggregate là trách nhiệm của **use case** ở tầng `application` (`ConfirmBooking`, `CancelBooking`), không phải của domain.

### 3.4. Thời gian được truyền vào, không tự lấy

Các method phụ thuộc thời gian nhận tham số `Instant now` thay vì gọi `Instant.now()` bên trong. Domain vì thế chạy giống nhau mọi lúc, test được mà không phải chờ thật. Ở tầng `application`, giá trị `now` lấy từ `java.time.Clock` được inject (SEAT-03).

### 3.5. ID là value object

`EventId`, `HoldId`, `BookingId`, `CustomerId`, `TicketCode` là các `record` riêng thay vì `String`. Trình biên dịch sẽ chặn lỗi truyền nhầm, ví dụ đưa `holdId` vào chỗ cần `bookingId`.

### 3.6. Đơn giản hóa cho M0

| Trong mô hình | Ở M0 làm thế nào |
|---|---|
| `Venue` có nhiều `Zone` | Lệnh `event create --rows --cols` tự tạo một địa điểm với **một khu** mặc định. Nhiều khu làm ở DOM-04 |
| `Ticket` có mã để check-in | Mã vé sinh ngẫu nhiên, chưa có QR và check-in |
| `Waitlist` | Làm ở SEAT-07 (P1) |
| `PricingPolicy` | Mặc định `FixedZonePricing`; `EarlyBirdPricing` ở DOM-04 (P1) |

## 4. Ánh xạ sang package

| Package | Chứa |
|---|---|
| `io.tickethub.domain` | `Event`, `SeatMap`, `Seat`, `SeatCode`, `SeatStatus`, `Hold`, `Booking`, `Ticket`, `Waitlist`, `Venue`, `Zone`, `Money`, các ID |
| `io.tickethub.domain.pricing` | `PricingPolicy`, `FixedZonePricing`, `EarlyBirdPricing` |
| `io.tickethub.domain.error` | Các exception nghiệp vụ trong bảng thuật ngữ |
| `io.tickethub.application` | Use case phối hợp `Event` và `Booking`: `HoldSeats`, `ConfirmBooking`, `CancelBooking`… |
| `io.tickethub.application.port.driven` | Interface use case cần từ bên ngoài: `EventRepository` (ADR-0002) |
| `io.tickethub.infrastructure` | Cài đặt driven port: `InMemoryEventRepository` |
