# G3.06 — Mô hình hóa: UML, C4, ERD

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (đọc lại DOM-01; dùng nhiều ở M2) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 1,5–2 giờ |
| **Cần biết trước** | [G0.02 OOP](../gd0-nen-tang/02-oop.md) (kế thừa, interface, composition) · [G0.03 Value object, entity](../gd0-nen-tang/03-value-object-entity.md) · nên đọc lướt [G3.09 DDD](09-ddd.md) (aggregate) và [G0.17 Lý thuyết CSDL](../gd0-nen-tang/17-ly-thuyet-csdl.md) (khóa chính, khóa ngoại) |
| **Dùng cho** | **DOM-01** (đọc lại `class-diagram-m0.md`) · SEAT-03, SEAT-04 (luồng giữ ghế, xác nhận) · **M2** (C4, ERD, sequence diagram, 3–5 ADR) · M3 (database thật) |
| **Roadmap** | GĐ3 — UML (class, sequence, state, use case), C4 model, ERD |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Đọc** từng ký hiệu trong [class-diagram-m0.md](../../architecture/class-diagram-m0.md) (dấu `+ - $ * ~`, stereotype, bội số, sáu loại mũi tên) và nói được mỗi ký hiệu tương ứng với code Java nào.
2. **Phân biệt** association, aggregation, composition, dependency, kế thừa, cài đặt interface bằng một câu hỏi kiểm tra cho mỗi loại.
3. **Vẽ** sequence diagram cho luồng giữ ghế → xác nhận đặt vé, có nhánh lỗi, vòng lặp, và **chỉ ra** được bug thiết kế từ sơ đồ.
4. **Vẽ** sơ đồ C4 mức Context và Container cho TicketHub ở M3, đúng quy ước của C4.
5. **Thiết kế** ERD cho database M3, đọc đúng ký hiệu crow's foot, và giải thích vì sao ERD **khác** class diagram.
6. **Giữ sơ đồ sống**: viết bằng Mermaid trong repo, tự kiểm cú pháp, cập nhật cùng PR với code.

## Bản đồ bài học

```
 1. Vì sao vẽ: DOM-01 bắt bug nhờ một sơ đồ
        │
        ▼
 2. Class diagram ──► 3. State diagram ──► 4. Sequence diagram ──► 5. Use case (ngắn)
   (cấu trúc)           (vòng đời)           (ai gọi ai, thứ tự)
        │
        ▼
 6. C4: Context → Container → Component → Code ──► 7. ERD cho M3
        │
        ▼
 8. Sơ đồ dạng code ──► 9. Luyện tập ──► 10. Áp dụng M2 ──► 11. Sai lầm ──► 12. Phỏng vấn ──► 13. Ôn tập
```

---

## 1. Vì sao vẽ: một sơ đồ đã bắt được bug trước khi có dòng code nào

### 1.1. Tình huống thật trong repo này

Backlog DOM-01 ban đầu có phác thảo sau (trích nguyên văn từ [backlog](../../TicketHub-M0-Backlog.md)):

```mermaid
classDiagram
    Venue "1" --> "*" Zone
    Zone "1" --> "*" Seat
    Event "*" --> "1" Venue
    Event "1" --> "*" Booking
    Booking "1" --> "1..*" Seat
    Seat : +String code
    Seat : +SeatStatus status
    Zone : +String name
    Zone : +Money price
```

Đọc theo mũi tên: `Seat` (có `status`) thuộc `Zone`, `Zone` thuộc `Venue`. Và **nhiều** `Event` dùng **một** `Venue`. Vậy hãy chạy thử trong đầu:

```
 Nhà hát Hòa Bình (Venue) ── Zone VIP ── Seat A1 (status = AVAILABLE)
        ▲                 ▲
        │                 │
   Rock Night (01/03)   Jazz Day (05/03)
```

Bán ghế A1 cho Rock Night: `A1.status = BOOKED`. Mở Jazz Day ra xem: **A1 cũng đã bán**, vì hai sự kiện trỏ vào **cùng một đối tượng** ghế. Bug này nằm sẵn trong sơ đồ. Nếu code theo sơ đồ đó, bạn chỉ phát hiện khi tạo sự kiện thứ hai, và lúc đó phải đập lại cả domain.

Mô hình thật ([class-diagram-m0.md](../../architecture/class-diagram-m0.md), mục 3.1) sửa bằng cách tách hai khái niệm: `Venue` + `Zone` là **bố cục vật lý** (không có trạng thái bán), còn `Event → SeatMap → Seat` là **ghế của một sự kiện** (có trạng thái). Mất 5 phút vẽ lại, không mất dòng code nào.

### 1.2. Sơ đồ để làm gì

| Dùng để | Ví dụ |
|---|---|
| **Suy nghĩ**: thấy lỗi thiết kế trước khi code | Bug Venue/Seat ở trên |
| **Giao tiếp**: người khác hiểu trong 2 phút thay vì đọc 2.000 dòng | Người review PR M2 nhìn sơ đồ C4 là biết có bao nhiêu thứ phải deploy |
| **Ra quyết định**: so hai phương án trên giấy | Lưu lần giữ trong Redis hay trong PostgreSQL (mục 7.5) |

**Nguyên tắc chung cho mọi loại sơ đồ:**
- Mỗi sơ đồ trả lời **một câu hỏi** cho **một nhóm người đọc**. Sơ đồ cố trả lời mọi câu hỏi sẽ không trả lời được câu nào.
- **Vừa đủ chi tiết.** Không vẽ mọi class, mọi trường, mọi getter.
- Có **tiêu đề** và **chú thích ký hiệu** nếu dùng ký hiệu không chuẩn.
- **Sơ đồ là code**: viết bằng Mermaid trong file `.md` của repo, review trong PR (mục 8).

Ngôn ngữ chung cho phần lớn sơ đồ trong bài là **UML** (Unified Modeling Language): một bộ ký hiệu chuẩn hóa từ cuối những năm 1990, có hơn chục loại sơ đồ. Trong thực tế bạn chỉ cần thành thạo bốn loại: **class, state, sequence, use case**.

---

## 2. Class diagram: đọc từng ký hiệu của `class-diagram-m0.md`

Class diagram trả lời câu hỏi: **có những khái niệm nào, mỗi khái niệm có gì, và chúng liên quan với nhau ra sao.** Đây là sơ đồ **tĩnh**: không nói gì về thứ tự xảy ra.

Mở [class-diagram-m0.md](../../architecture/class-diagram-m0.md) song song với bài này. Mình đi từ trên xuống.

### 2.1. Khai báo và hướng vẽ

```
classDiagram
    direction TB
```

- `classDiagram`: báo cho Mermaid đây là class diagram.
- `direction TB`: vẽ từ trên xuống (Top → Bottom). Các lựa chọn khác: `BT`, `LR` (trái sang phải), `RL`. Chỉ ảnh hưởng bố cục, không đổi ý nghĩa.

### 2.2. Một hộp class: tên, thuộc tính, method

```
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
```

Mermaid vẽ thành một hộp ba ngăn: **tên**, **thuộc tính** (dòng không có ngoặc), **method** (dòng có ngoặc).

| Ký hiệu | Nghĩa | Tương ứng Java |
|---|---|---|
| `+EventId id` | Thuộc tính `id` kiểu `EventId`, **public** | Ở M0: trường `private final` + accessor `id()` (xem ghi chú dưới) |
| `+hold(...) Hold` | Method public, kiểu trả về ghi **sau** dấu ngoặc | `public Hold hold(...)` |
| `+cancel(Booking booking)` | Không ghi kiểu trả về | `void` |
| `Set~SeatCode~` | **Generic**: dấu `~` thay cho `< >` (vì Mermaid dùng `<` `>` cho việc khác) | `Set<SeatCode>` |
| `<<AggregateRoot>>` | **Stereotype**: nhãn phân loại đặt trong `<< >>` | Không có từ khóa Java tương ứng; là ghi chú thiết kế |

**Dấu phạm vi truy cập (visibility):**

| Dấu | UML | Java | Gặp trong sơ đồ M0 |
|---|---|---|---|
| `+` | public | `public` | Hầu hết các trường và method |
| `-` | private | `private` | `SeatMap.-List~Seat~ seats`, `Waitlist.-Queue~WaitlistEntry~ queue` |
| `#` | protected | `protected` | (không có; xem [G3.05](05-pattern-behavioral.md) mục 6.4) |
| `~` | package | không ghi gì (package-private) | (không có) |

**Ghi chú quan trọng về dấu `+` trên thuộc tính.** Trong code thật, `Seat.code` là `private final`, có accessor `code()`. Sơ đồ vẫn ghi `+SeatCode code` vì đây là **mô hình khái niệm**: `+` nghĩa là "bên ngoài đọc được thông tin này", không có nghĩa "trường public". Đầu file đã ghi rõ "tên method là dự kiến". Khi đọc sơ đồ người khác, luôn hỏi: đây là sơ đồ **khái niệm** (mô tả nghiệp vụ) hay sơ đồ **cài đặt** (mô tả đúng code)? Hai loại dùng cùng ký hiệu nhưng đọc khác nhau.

**Các dấu sau tên method:**

| Ví dụ | Nghĩa | Java |
|---|---|---|
| `+parse(String text)$ SeatCode` (trong `SeatCode`) | `$` = **static** | `public static SeatCode parse(String text)` |
| `#doRun(Event event, Instant now) R*` | `*` = **abstract** (Mermaid vẽ chữ nghiêng) | `protected abstract R doRun(...)` |

### 2.3. Stereotype: các nhãn `<< >>` trong sơ đồ M0

| Nhãn | Ở đâu | Nghĩa |
|---|---|---|
| `<<interface>>` | `PricingPolicy` | Interface Java. Đây là từ khóa chuẩn của UML |
| `<<enumeration>>` | `SeatStatus` | Enum; các dòng bên trong (`AVAILABLE`, `HELD`, `BOOKED`) là các hằng |
| `<<AggregateRoot>>` | `Event`, `Booking` | Khái niệm DDD ([G3.09](09-ddd.md)): cửa duy nhất để đổi trạng thái của cả cụm đối tượng bên trong |
| `<<Entity>>` | `Seat`, `Hold`, `Ticket` | Có danh tính; hai đối tượng cùng dữ liệu vẫn là hai thứ khác nhau ([G0.03](../gd0-nen-tang/03-value-object-entity.md)) |
| `<<ValueObject>>` | `SeatCode`, `Money` | So bằng giá trị, bất biến; trong code là `record` |

Ba nhãn cuối **không phải** từ khóa của UML. UML cho phép tự đặt stereotype, và nhóm DDD hay dùng ba nhãn này. Hộp `class FixedZonePricing` không có ngăn nào: sơ đồ chỉ muốn nói "có lớp này", chi tiết không quan trọng ở mức này.

### 2.4. Sáu loại quan hệ

Đây là phần người mới hay nhầm nhất. Ví dụ dưới đây gom đủ các loại mũi tên Mermaid hỗ trợ, gắn với TicketHub:

```mermaid
classDiagram
    direction LR
    class Event
    class SeatMap
    class Venue
    class Zone
    class Booking
    class Waitlist
    class CustomerId
    class PricingPolicy {
        <<interface>>
    }
    class FixedZonePricing
    class DomainException
    class SeatNotAvailableException
    Event *-- SeatMap : composition
    Event --> Venue : association
    Waitlist o-- CustomerId : aggregation
    Booking ..> Event : dependency
    FixedZonePricing ..|> PricingPolicy : realization
    SeatNotAvailableException --|> DomainException : inheritance
```

| Mermaid | Tên | Hình vẽ | Câu hỏi kiểm tra | Ví dụ TicketHub | Java |
|---|---|---|---|---|---|
| `A --> B` | **Association** (liên kết) | Đường liền, mũi tên mở | A **có tham chiếu lâu dài** tới B? | `Event --> Venue`: sự kiện biết diễn ra ở đâu | Trường `private final Venue venue` |
| `A *-- B` | **Composition** (hợp thành) | Hình thoi **đặc** ở phía A | B **sống và chết cùng** A, và **chỉ thuộc một** A? | `Event *-- SeatMap`: sơ đồ ghế của Rock Night không tồn tại khi không có Rock Night | A tạo B bên trong, không chia sẻ B ra ngoài |
| `A o-- B` | **Aggregation** (kết tập) | Hình thoi **rỗng** ở phía A | A **chứa** B, nhưng B **tồn tại độc lập**? | (không có trong sơ đồ M0) `Waitlist` chứa các `CustomerId`, khách vẫn tồn tại khi hàng chờ bị xóa | Danh sách tham chiếu, B được truyền từ ngoài vào |
| `A ..> B` | **Dependency** (phụ thuộc) | Đường **đứt**, mũi tên mở | A **dùng** B nhưng không giữ lâu dài? | `Booking ..> Event`: booking chỉ giữ `EventId` | Tham số method, biến cục bộ, hoặc chỉ giữ ID |
| `A ..\|> B` | **Realization** (cài đặt) | Đường đứt, mũi tên **tam giác rỗng** | A `implements` B? | `FixedZonePricing ..\|> PricingPolicy` | `implements` |
| `A --\|> B` | **Inheritance** (kế thừa, generalization) | Đường liền, tam giác rỗng | A `extends` B? | `SeatNotAvailableException --\|> DomainException` (code thật trong `domain/error`) | `extends` |

Mermaid còn có `--` (đường liền không mũi tên) và `..` (đường đứt không mũi tên) cho liên kết không chỉ hướng.

**Composition hay aggregation? Ví dụ cụ thể.** Xóa sự kiện Rock Night:
- `SeatMap`, các `Seat`, các `Hold` của nó **biến mất theo**: composition (`*--`). Đúng như sơ đồ M0.
- `Venue` (nhà hát) **vẫn còn** cho Jazz Day: nên `Event --> Venue` là association, **không** phải composition.
- `Booking` **vẫn còn** (khách cần xem lịch sử, được hoàn tiền): nên `Booking ..> Event`, không phải `Event *-- Booking` như phác thảo ban đầu ở mục 1.1.

**Nói thật về aggregation:** ranh giới giữa aggregation (`o--`) và association (`-->`) rất mờ, chính UML cũng định nghĩa nó lỏng lẻo. Martin Fowler (*UML Distilled*) khuyên gần như không dùng aggregation. Sơ đồ M0 không dùng, và bạn cũng không cần dùng. Composition thì **có** ý nghĩa rõ ràng (vòng đời và quyền sở hữu), nên hãy dùng đúng.

> ⚠️ Đừng nhầm "aggregation" của UML với "**aggregate**" của DDD. Aggregate trong DDD (`<<AggregateRoot>>`) là một cụm đối tượng thay đổi cùng nhau, gần với **composition** của UML hơn.

### 2.5. Bội số (multiplicity) và nhãn

```
Event "*" --> "1" Venue : diễn ra tại
```

Bội số đặt **sát class mà nó mô tả**, và đọc bằng câu "**một** cái ở đầu bên kia thì có **bao nhiêu** cái ở đầu này":

- `"1"` sát `Venue`: mỗi `Event` diễn ra tại **đúng 1** `Venue`.
- `"*"` sát `Event`: mỗi `Venue` có **0 hoặc nhiều** `Event`.
- `: diễn ra tại` là **nhãn** của quan hệ, đọc theo chiều mũi tên: "Event diễn ra tại Venue".

| Bội số | Nghĩa | Trong sơ đồ M0 |
|---|---|---|
| `1` | Đúng một | `Event *-- "1" SeatMap` |
| `0..1` | Không hoặc một | (không có) |
| `*` hoặc `0..*` | Không hoặc nhiều | `Event *-- "0..*" Hold : đang giữ` |
| `1..*` | Ít nhất một | `Venue *-- "1..*" Zone`, `Booking *-- "1..*" Ticket` |

Để ý `Booking *-- "1..*" Ticket`: một booking **phải có** ít nhất một vé. Booking không vé là trạng thái sai, và constructor của `Booking` nên chặn nó (DOM-02: "Constructor không cho tạo đối tượng ở trạng thái sai"). Bội số trên sơ đồ **là một luật nghiệp vụ** và nên có test.

### 2.6. Đọc kỹ: những điểm đáng bàn trong chính sơ đồ M0

Một kỹ sư tốt đọc sơ đồ với con mắt phản biện. Ba điểm trong `class-diagram-m0.md`:

1. **Vừa thuộc tính vừa mũi tên.** `Seat` có thuộc tính `+SeatCode code` **và** quan hệ `Seat --> SeatCode`. Trong UML, một thuộc tính và một đầu mũi tên association là **hai cách vẽ cùng một thứ**. Vẽ cả hai không sai về nghĩa nhưng thừa. Sơ đồ M0 vẽ cả hai cho người mới dễ thấy; sơ đồ của bạn nên chọn một: kiểu đơn giản như `SeatCode`, `Money` thì để thuộc tính, quan hệ quan trọng (`Event --> Venue`) thì vẽ mũi tên.
2. **Sơ đồ đi trước code.** Sơ đồ ghi `Seat` có `+Zone zone`, nhưng `Seat.java` hiện tại chưa có trường đó; DOM-04 mới thêm. Đây không phải lỗi: sơ đồ khái niệm mô tả **đích đến**. Nhưng khi code đã có mà sơ đồ nói khác, đó là lỗi; cập nhật trong cùng PR.
3. **`..>` để nói "tham chiếu bằng ID".** `Booking ..> Event : tham chiếu bằng EventId`. UML không có ký hiệu riêng cho "giữ ID thay vì giữ đối tượng"; sơ đồ M0 mượn dependency và **ghi nhãn rõ**. Khi dùng một ký hiệu theo nghĩa riêng, luôn ghi nhãn hoặc chú thích, như dòng "Đọc ký hiệu" ngay dưới sơ đồ M0.

> ✅ **Tự kiểm tra 2:** Chỉ nhìn sơ đồ M0, trả lời: (a) Một `Venue` có thể không có `Zone` nào không? (b) `Waitlist` có bị xóa khi `Event` bị xóa không? (c) `SeatCode.parse` gọi thế nào trong Java? (d) Vì sao `Booking` không có hình thoi nối với `Event`?
> <details><summary>Đáp án</summary>(a) Không: <code>Venue *-- "1..*" Zone</code>, ít nhất một khu. (b) Có: <code>Event *-- "1" Waitlist</code> là composition. (c) <code>SeatCode.parse("A1")</code>, vì <code>$</code> nghĩa là static. (d) Vì booking là aggregate riêng (mục 3.3 của tài liệu), sống tiếp sau khi sự kiện kết thúc; nó chỉ giữ <code>EventId</code> nên dùng <code>..&gt;</code>.</details>

---

## 3. State diagram: vòng đời của một đối tượng

State diagram trả lời: **một đối tượng có những trạng thái nào, và sự kiện nào đưa nó từ trạng thái này sang trạng thái khác.** `class-diagram-m0.md` mục 2 có ba sơ đồ: `SeatStatus`, `HoldStatus`, `BookingStatus`.

### 3.1. Ký hiệu

Lấy sơ đồ của lần giữ:

```
stateDiagram-v2
    [*] --> ACTIVE : hold()
    ACTIVE --> CONFIRMED : confirm() trước expiresAt
    ACTIVE --> EXPIRED : expireHolds(now) sau expiresAt
    CONFIRMED --> [*]
    EXPIRED --> [*]
```

| Ký hiệu | Nghĩa |
|---|---|
| `stateDiagram-v2` | State diagram (bản cú pháp thứ 2 của Mermaid) |
| `[*] --> ACTIVE` | `[*]` ở **bên trái** mũi tên: **trạng thái bắt đầu** (chấm đen). Lần giữ sinh ra là `ACTIVE` ngay |
| `CONFIRMED --> [*]` | `[*]` ở **bên phải**: **trạng thái kết thúc**. Sau `CONFIRMED` không còn chuyển nào nữa |
| `A --> B : nhãn` | Chuyển trạng thái, nhãn ghi **cái gì gây ra** chuyển đó |

UML có cú pháp nhãn đầy đủ là **`sự kiện [điều kiện] / hành động`**:
- **sự kiện** (trigger): thứ kích hoạt, ví dụ `expireHolds(now)`;
- **[điều kiện]** (guard): chỉ chuyển nếu điều kiện đúng, ví dụ `[now >= expiresAt]`;
- **/ hành động** (effect): việc làm kèm theo khi chuyển, ví dụ `/ nhả các ghế`.

Viết lại sơ đồ lần giữ theo cú pháp đầy đủ:

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : hold() / ghế chuyển HELD
    ACTIVE --> CONFIRMED : confirm(now) [now trước expiresAt] / ghế chuyển BOOKED
    ACTIVE --> EXPIRED : expireHolds(now) [now từ expiresAt trở đi] / nhả các ghế
    CONFIRMED --> [*]
    EXPIRED --> [*]
```

Bản đầy đủ nói rõ hơn ở hai chỗ: **biên** "từ `expiresAt` trở đi" (đúng thời điểm `expiresAt` là đã hết hạn, khớp `isExpired` trong [G0.09](../gd0-nen-tang/09-heap.md)), và **hệ quả** lên ghế.

### 3.2. Mỗi mũi tên là một test

Sơ đồ trạng thái ghế có **4 mũi tên** = 4 chuyển hợp lệ. Mọi cặp (trạng thái, hành động) **không có mũi tên** là chuyển không hợp lệ. Với 3 trạng thái × 4 hành động = 12 ô, có 8 ô phải ném lỗi. `src/test/java/io/tickethub/domain/SeatTransitionTest.java` kiểm **đủ 12 ô**, và còn có một test bảo đảm ma trận không thiếu ô nào. Khi bạn thêm một mũi tên vào sơ đồ (ví dụ trạng thái `BLOCKED`), test đó sẽ đỏ cho tới khi bạn khai báo thêm các ô mới: **sơ đồ và test giữ nhau đúng**.

---

## 4. Sequence diagram: ai gọi ai, theo thứ tự nào

Class diagram cho biết **ai có quan hệ với ai**, nhưng không cho biết **khi khách gõ một lệnh thì chuyện gì xảy ra lần lượt**. Sequence diagram trả lời đúng câu đó, cho **một luồng cụ thể**.

### 4.1. Ký hiệu

| Mermaid | Nghĩa |
|---|---|
| `actor K as Khách` | Một **người** (vẽ hình người), đặt tên ngắn `K` để viết cho gọn |
| `participant UC as HoldSeats` | Một **đối tượng/thành phần** (hộp chữ nhật). Mỗi participant có một **đường đời** (lifeline) dóng xuống |
| `A->>B: msg` | **Lời gọi đồng bộ**: A gọi B và **chờ** (mũi tên đặc) |
| `B-->>A: kết quả` | **Trả về** (đường đứt) |
| `A-)B: msg` | **Gửi bất đồng bộ**: A không chờ (mũi tên mở) |
| `A->>A: msg` | Tự gọi chính mình |
| `A->>+B` và `B-->>-A` | `+` **kích hoạt** B (thanh dọc: B đang bận), `-` kết thúc kích hoạt |
| `autonumber` | Đánh số thứ tự các thông điệp |
| `alt ... else ... end` | **Rẽ nhánh**: chỉ một nhánh xảy ra (như `if/else`) |
| `opt ... end` | **Tùy chọn**: xảy ra hoặc không (như `if` không có `else`) |
| `loop ... end` | **Lặp** |
| `Note over A,B: ...` | Ghi chú |

Thời gian chạy **từ trên xuống**. Đó là toàn bộ "ngữ pháp" bạn cần.

### 4.2. Luồng 1: giữ ghế (SEAT-03)

Lệnh `seat hold e1 A1 A2 --ttl 600` của khách `u1` lúc 20:00. Đây là **phác thảo** dựa trên class diagram và quyết định thiết kế ở [G0.09](../gd0-nen-tang/09-heap.md); chi tiết thật bạn chốt khi làm SEAT-03.

```mermaid
sequenceDiagram
    autonumber
    actor K as Khách u1
    participant CLI as SeatHoldCommand (cli)
    participant UC as HoldSeats (application)
    participant CL as Clock
    participant R as EventRepository
    participant E as Event
    participant S as Seat
    K->>CLI: seat hold e1 A1 A2 --ttl 600
    CLI->>CLI: SeatCode.parse("A1"), SeatCode.parse("A2")
    CLI->>UC: execute(e1, u1, {A1, A2}, 10 phút)
    UC->>CL: instant()
    CL-->>UC: now = 20:00
    UC->>+R: findById(e1)
    R-->>-UC: Event e1
    UC->>E: expireHolds(now)
    E-->>UC: danh sách rỗng
    UC->>E: hold(u1, {A1, A2}, now, 10 phút)
    loop mỗi ghế trong yêu cầu (chỉ KIỂM TRA, chưa đổi gì)
        E->>S: isAvailable()
        S-->>E: true hoặc false
    end
    alt có ghế không trống
        E-->>UC: SeatNotAvailableException
        UC-->>CLI: lỗi nghiệp vụ
        CLI-->>K: Ghế A2 không còn trống
    else tất cả đều trống
        loop mỗi ghế
            E->>S: hold()
        end
        E->>E: tạo Hold h-7 hết hạn 20:10, đưa vào heap
        E-->>UC: Hold h-7
        UC->>R: save(e1)
        UC-->>CLI: Hold h-7
        CLI-->>K: Đã giữ A1, A2 (h-7) tới 20:10
    end
```

**Đọc sơ đồ, thấy được thiết kế:**

- **Hai vòng `loop` tách biệt** là cách sơ đồ thể hiện "tất cả hoặc không": kiểm tra **hết** rồi mới đổi. Nếu vẽ một vòng duy nhất "kiểm tra rồi giữ từng ghế", bạn sẽ thấy ngay vấn đề: A1 đã chuyển `HELD` rồi mới phát hiện A2 không trống, phải quay lại nhả A1.
- **Bước 4–5 (`Clock`)** chỉ xuất hiện ở tầng `application`. `Event` nhận `now` qua tham số, không tự gọi đồng hồ (class diagram mục 3.4).
- **Bước 8 (`expireHolds`)** đứng trước `hold`: đúng quyết định "hết hạn khi truy cập" ở G0.09.
- **CLI không bao giờ nói chuyện với `Event` hay `Seat`**. Mọi mũi tên từ CLI đi vào use case. Nếu sơ đồ của bạn có mũi tên `CLI ->> Seat`, đó là dấu hiệu phá vỡ phân tầng (DOM-05).

### 4.3. Luồng 2: xác nhận đặt vé (SEAT-04)

Lệnh `booking confirm h-7`. Hai yêu cầu đặc biệt của SEAT-04: lần giữ hết hạn thì báo `HoldExpired`; xác nhận hai lần **không** tạo hai booking.

```mermaid
sequenceDiagram
    autonumber
    actor K as Khách u1
    participant CLI as BookingConfirmCommand (cli)
    participant UC as ConfirmBooking (application)
    participant BR as BookingRepository
    participant ER as EventRepository
    participant E as Event
    participant P as PricingPolicy
    K->>CLI: booking confirm h-7
    CLI->>UC: execute(h-7)
    UC->>BR: findByHold(h-7)
    alt đã có booking cho h-7 (xác nhận lần hai)
        BR-->>UC: Booking b-3
        UC-->>CLI: Booking b-3 (kết quả cũ, không tạo mới)
    else chưa có
        BR-->>UC: rỗng
        UC->>ER: findByHold(h-7)
        ER-->>UC: Event e1
        UC->>E: expireHolds(now)
        UC->>E: confirm(h-7, now)
        alt lần giữ đã hết hạn
            E-->>UC: HoldExpiredException
            UC-->>CLI: lỗi nghiệp vụ
            CLI-->>K: Lần giữ h-7 đã hết hạn
        else còn hạn
            loop mỗi ghế của h-7
                E->>P: priceOf(seat, now)
                P-->>E: Money
            end
            E->>E: ghế HELD sang BOOKED, h-7 ACTIVE sang CONFIRMED
            E-->>UC: Booking b-3, tổng 2.000.000 VND
            Note over UC,BR: Hai aggregate đổi cùng lúc. Ở M3 phải nằm trong MỘT transaction
            UC->>ER: save(e1)
            UC->>BR: save(b-3)
            UC-->>CLI: Booking b-3
            CLI-->>K: Đặt vé thành công b-3, 2.000.000 VND
        end
    end
```

**Sơ đồ này làm lộ ra ba câu hỏi thiết kế** mà nếu chỉ code bạn dễ bỏ qua:

1. **Lệnh chỉ có `h-7`, làm sao biết lần giữ thuộc sự kiện nào?** Sơ đồ phải vẽ `ER: findByHold(h-7)`, tức `EventRepository` cần thêm một cách tra từ `HoldId` ra `Event` (hoặc mã lần giữ chứa luôn mã sự kiện). Đây là quyết định của SEAT-04.
2. **Idempotent nằm ở đâu?** Sơ đồ đặt kiểm tra "đã có booking cho h-7 chưa" **trước** mọi thứ khác. Ở M3, cột `bookings.hold_id` có ràng buộc `UNIQUE` (mục 7) là lưới an toàn cuối cùng.
3. **Hai lần `save` liên tiếp.** `Event` và `Booking` là hai aggregate (class diagram mục 3.3). Nếu `save(e1)` thành công mà `save(b-3)` lỗi, ghế đã `BOOKED` nhưng không có booking. Ở M0 trong bộ nhớ thì gần như không xảy ra; ở M3 phải bọc cả hai trong một transaction ([G4.06](../gd4-backend/06-transaction.md)). Ghi chú `Note over` trên sơ đồ là để người review không quên điều này.

> ✅ **Tự kiểm tra 4:** Trong luồng 2, vì sao `expireHolds(now)` được gọi **trước** `confirm`, mà `confirm` vẫn phải tự kiểm tra hết hạn?
> <details><summary>Đáp án</summary><code>expireHolds</code> trước để trạng thái sự kiện được dọn sạch, giống mọi lệnh khác. Nhưng <code>confirm</code> không được giả định ai đó đã gọi <code>expireHolds</code>: một use case khác, hoặc một test, có thể gọi thẳng <code>confirm</code>. Vì vậy luật "hết hạn thì không xác nhận được" phải nằm trong <code>Event.confirm</code>/<code>Hold.isExpired</code>, không phụ thuộc thứ tự gọi bên ngoài (test case 8 của SEAT-03 trong G0.09).</details>

---

## 5. Use case diagram (ngắn)

Use case diagram cho thấy **ai** (tác nhân) dùng hệ thống để làm **gì** (use case), ở mức rất cao. Trong các nhóm làm Agile, user story ([G2.03](../gd2-quy-trinh/03-yeu-cau.md)) thường thay thế nó, nên bạn chỉ cần đọc được. Mermaid **không có** loại use case diagram riêng; có thể mô phỏng bằng `flowchart`:

```mermaid
flowchart LR
    K((Khách hàng))
    O((Người tổ chức))
    subgraph TH["TicketHub CLI (M0)"]
        U1([Xem sơ đồ ghế])
        U2([Giữ ghế])
        U3([Xác nhận đặt vé])
        U4([Hủy vé])
        U5([Vào hàng chờ])
        U6([Tạo sự kiện])
    end
    K --- U1 & U2 & U3 & U4 & U5
    O --- U6
```

Hình tròn là tác nhân, hình viên thuốc là use case, khung là ranh giới hệ thống. Ở M0 chưa có đăng nhập (glossary: `Organizer` chưa có class riêng), nên trong thực tế cùng một người gõ mọi lệnh; sơ đồ vẫn tách hai vai để chuẩn bị cho M7 (phân quyền).

---

## 6. C4 model: kiến trúc theo bốn mức thu phóng

### 6.1. Vì sao cần C4

UML rất tốt để vẽ class và luồng gọi, nhưng **không** có câu trả lời rõ cho câu hỏi kiến trúc: "Hệ thống gồm **những thứ gì chạy riêng**, chúng nói chuyện với nhau bằng gì, và người dùng chạm vào đâu?". Mỗi nhóm tự vẽ "hộp và mũi tên" theo kiểu riêng, nên hộp này là một class, hộp kia là một server, mũi tên này là "gọi", mũi tên kia là "phụ thuộc".

**C4 model** (Simon Brown) chuẩn hóa việc đó bằng **bốn mức thu phóng**, giống Google Maps: quốc gia → thành phố → khu phố → tòa nhà.

| Mức | Trả lời | Người đọc | TicketHub |
|---|---|---|---|
| **1. System Context** | Hệ thống của ta, người dùng nó, và các hệ thống ngoài nó nói chuyện cùng | Mọi người, kể cả người không làm kỹ thuật | Mục 6.3 |
| **2. Container** | Các khối **chạy/triển khai riêng**: ứng dụng, database, cache, queue; và chúng nói chuyện bằng giao thức gì | Kỹ sư, vận hành | Mục 6.4 |
| **3. Component** | Các thành phần lớn **bên trong một container** | Kỹ sư làm trong container đó | Mục 6.5 |
| **4. Code** | Class | Hiếm khi vẽ tay; dùng class diagram hoặc IDE | `class-diagram-m0.md` |

> ⚠️ "**Container**" trong C4 **không phải** Docker container. Nó nghĩa là "một thứ cần chạy riêng để hệ thống hoạt động": một ứng dụng web, một database, một ứng dụng mobile, một hàng đợi. (Việc bạn có đóng gói nó bằng Docker ở M5 hay không là chuyện khác.)

### 6.2. Quy ước của C4

C4 không bắt buộc hình vẽ cụ thể, nhưng có quy ước về **nội dung**:

1. **Mỗi phần tử có:** tên, **loại** (Người dùng, Hệ thống phần mềm, Container...), **công nghệ** (với container), và **một câu mô tả** trách nhiệm.
2. **Mỗi mũi tên một chiều, có nhãn:** động từ nói **việc gì** ("Đọc/ghi dữ liệu", không phải "dùng"), và **công nghệ/giao thức** trong ngoặc vuông (`[HTTPS/JSON]`, `[JDBC/SQL]`).
3. **Có tiêu đề và chú thích** (key/legend) cho màu và hình dạng.
4. Màu hay dùng: người dùng xanh đậm, hệ thống của ta xanh dương, hệ thống ngoài màu xám. Màu chỉ là quy ước, chú thích mới là bắt buộc.

### 6.3. Mức 1, System Context của TicketHub ở M3

```mermaid
flowchart TB
    customer["Khách hàng<br/>[Người dùng]<br/>Xem sự kiện, giữ ghế, đặt và hủy vé"]
    organizer["Người tổ chức<br/>[Người dùng]<br/>Tạo sự kiện, khai báo sơ đồ ghế và giá"]
    tickethub["TicketHub<br/>[Hệ thống phần mềm]<br/>Bán vé sự kiện: sơ đồ ghế, giữ ghế có hạn, đặt và hủy vé, hàng chờ"]
    payment["Cổng thanh toán<br/>[Hệ thống bên ngoài]<br/>Thu tiền thẻ, hoàn tiền"]
    email["Dịch vụ email<br/>[Hệ thống bên ngoài, từ M6]<br/>Gửi xác nhận và thông báo hàng chờ"]
    customer -- "Giữ ghế, đặt vé<br/>[HTTPS]" --> tickethub
    organizer -- "Tạo sự kiện, xem doanh thu<br/>[HTTPS]" --> tickethub
    tickethub -- "Thu tiền, hoàn tiền<br/>[HTTPS/JSON]" --> payment
    payment -. "Báo kết quả thanh toán, webhook từ M7<br/>[HTTPS]" .-> tickethub
    tickethub -. "Gửi email<br/>[API của nhà cung cấp]" .-> email
    email -. "Gửi thư tới" .-> customer
    classDef person fill:#08427b,color:#ffffff,stroke:#052e56
    classDef system fill:#1168bd,color:#ffffff,stroke:#0b4884
    classDef external fill:#999999,color:#ffffff,stroke:#6b6b6b
    class customer,organizer person
    class tickethub system
    class payment,email external
```

Chú thích: xanh đậm = người dùng; xanh dương = hệ thống ta xây; xám = hệ thống bên ngoài; mũi tên liền = có từ M3; mũi tên đứt = thêm ở mốc sau (ghi trong nhãn).

**Để ý những gì KHÔNG có:** không có database, không có Redis, không có tên class. Ở mức Context, TicketHub là **một hộp**. Người quản lý dự án đọc sơ đồ này để biết: ta phụ thuộc vào hai bên ngoài (thanh toán, email), và có hai nhóm người dùng.

Mermaid cũng có cú pháp C4 riêng (`C4Context`, `C4Container`...), hiện vẫn được đánh dấu **thử nghiệm** trong tài liệu Mermaid, cú pháp và bố cục có thể đổi. Ví dụ (đã kiểm tra hiển thị được bằng mermaid-cli):

```mermaid
C4Context
    title Sơ đồ ngữ cảnh TicketHub (M3)
    Person(customer, "Khách hàng", "Mua vé qua web")
    Person(organizer, "Người tổ chức", "Tạo sự kiện")
    System(tickethub, "TicketHub", "Bán vé, giữ ghế, đặt vé")
    System_Ext(payment, "Cổng thanh toán", "Thu tiền thẻ")
    Rel(customer, tickethub, "Xem sơ đồ, giữ ghế, đặt vé", "HTTPS")
    Rel(organizer, tickethub, "Tạo sự kiện, xem doanh thu", "HTTPS")
    Rel(tickethub, payment, "Thu tiền, hoàn tiền", "HTTPS/JSON")
```

Dùng cách nào cũng được; `flowchart` ổn định hơn và chỉnh bố cục dễ hơn. Nếu muốn công cụ chuyên cho C4, Simon Brown có **Structurizr** (viết mô hình một lần bằng DSL, sinh ra cả bốn mức).

### 6.4. Mức 2, Container của TicketHub ở M3

Theo [SWE Roadmap](../../SWE-Roadmap.md): M2 thiết kế **modular monolith** gồm các module Event, Booking, Payment, User, Notification; M3 có REST API, giữ ghế 10 phút bằng **Redis TTL**, chống bán trùng bằng locking. Đây là một phương án hợp lý (bạn sẽ chốt ở M2):

```mermaid
flowchart TB
    customer["Khách hàng<br/>[Người dùng]"]
    organizer["Người tổ chức<br/>[Người dùng]"]
    payment["Cổng thanh toán<br/>[Hệ thống bên ngoài]"]
    subgraph tickethub["TicketHub [Hệ thống phần mềm]"]
        web["Web app<br/>[Container: SPA chạy trong trình duyệt]<br/>Xem sơ đồ ghế, giữ ghế, đặt vé"]
        api["API application<br/>[Container: Java 25, Spring Boot]<br/>REST API, modular monolith: Event, Booking, Payment, User, Notification"]
        db[("Database<br/>[Container: PostgreSQL]<br/>Sự kiện, ghế, lần giữ, booking, vé")]
        cache[("Cache<br/>[Container: Redis]<br/>Lần giữ ghế có TTL 10 phút")]
    end
    customer -- "Dùng<br/>[HTTPS]" --> web
    organizer -- "Dùng<br/>[HTTPS]" --> web
    web -- "Gọi API<br/>[HTTPS/JSON]" --> api
    api -- "Đọc và ghi<br/>[JDBC/SQL]" --> db
    api -- "Đặt và xóa key có TTL<br/>[RESP]" --> cache
    api -- "Thu tiền, hoàn tiền<br/>[HTTPS/JSON]" --> payment
    classDef person fill:#08427b,color:#ffffff,stroke:#052e56
    classDef container fill:#438dd5,color:#ffffff,stroke:#2e6295
    classDef external fill:#999999,color:#ffffff,stroke:#6b6b6b
    class customer,organizer person
    class web,api,db,cache container
    class payment external
```

(`RESP` là giao thức mà client Redis dùng để nói chuyện với server Redis.)

**Đọc sơ đồ này, người làm vận hành biết ngay:** phải deploy **một** ứng dụng Java, chạy **một** PostgreSQL và **một** Redis; ứng dụng cần mở kết nối ra ngoài tới cổng thanh toán. **Người review thiết kế hỏi ngay:** Redis chết thì sao? Lần giữ đang nằm trong Redis có mất không? Đó là những câu hỏi đúng, và chúng chỉ xuất hiện khi có sơ đồ.

**Modular monolith vẫn là MỘT container.** Năm module Event, Booking, Payment... nằm **bên trong** hộp API, vì chúng được build và deploy cùng nhau. Đến M8 tách Payment thành service riêng thì sơ đồ Container mới có thêm một hộp ([G3.08](08-monolith-microservices.md)).

### 6.5. Mức 3, Component (phác thảo)

Phóng to hộp "API application", mỗi module là một component. Ở mức này, mũi tên giữa các module là thứ đáng bàn nhất: module nào được gọi module nào. Một quy tắc hay gặp: `Booking` gọi `Event` (để xác nhận ghế) và `Payment` (để thu tiền), nhưng `Event` **không** gọi ngược `Booking`. Bạn sẽ vẽ sơ đồ này ở M2, cùng ADR về ranh giới module ([G3.10](10-adr-design-doc.md)).

---

## 7. ERD: sơ đồ database cho M3

### 7.1. ERD là gì, và vì sao nó khác class diagram

**ERD** (Entity-Relationship Diagram) mô tả **bảng**, **cột**, **khóa** và **quan hệ giữa các bảng** trong database quan hệ ([G0.17](../gd0-nen-tang/17-ly-thuyet-csdl.md)). Nó trông giống class diagram, nhưng phục vụ một mục đích khác:

| | Class diagram (mô hình domain) | ERD (mô hình dữ liệu) |
|---|---|---|
| Tối ưu cho | Hành vi và luật nghiệp vụ | Lưu trữ, truy vấn, toàn vẹn dữ liệu |
| Đơn vị | Class (có method) | Bảng (chỉ có cột) |
| Quan hệ | Tham chiếu đối tượng, có hướng | Khóa ngoại, không có hướng gọi |
| Nhiều-nhiều | `Set<SeatCode>` trong `Hold` | Phải có **bảng trung gian** |
| Kế thừa / interface | Có | Không có sẵn; phải chọn cách ánh xạ |

### 7.2. Ký hiệu crow's foot

Mỗi đầu đường nối có **hai ký tự**: ký tự ở **ngoài** là **tối đa**, ký tự **sát đường** là **tối thiểu**.

| Mermaid (phía trái) | Mermaid (phía phải) | Nghĩa |
|---|---|---|
| `\|o` | `o\|` | Không hoặc một (0..1) |
| `\|\|` | `\|\|` | Đúng một (1) |
| `}o` | `o{` | Không hoặc nhiều (0..*) |
| `}\|` | `\|{` | Một hoặc nhiều (1..*) |

`{` hay `}` là "chân chim" (nhiều), `o` là vòng tròn (không), `|` là vạch (một).

Đường nối cũng có hai loại:
- `--` (liền): quan hệ **xác định** (identifying): khóa chính của bảng con **chứa** khóa của bảng cha. Ví dụ `hold_seats` có khóa chính `(hold_id, seat_id)`: một dòng `hold_seats` không thể tồn tại nếu không biết nó thuộc lần giữ nào.
- `..` (đứt): quan hệ **không xác định** (non-identifying): bảng con có khóa chính riêng (`id`), chỉ **trỏ** tới cha bằng khóa ngoại. Ví dụ `bookings.event_id`.

Đọc thử `holds ||..o| bookings : "trở thành"`: một lần giữ có **không hoặc một** booking (chưa xác nhận thì không có); một booking đến từ **đúng một** lần giữ. Đường đứt vì `bookings` có `id` riêng.

### 7.3. ERD cho M3

Đây là một phương án cho database PostgreSQL của M3, suy ra từ class diagram M0 và các yêu cầu SEAT/CONC. Bạn sẽ tự thiết kế và bảo vệ phương án của mình ở M2.

```mermaid
erDiagram
    venues ||..|{ zones : "chia thành"
    venues ||..o{ events : "tổ chức"
    events ||..|{ seats : "có"
    zones ||..o{ seats : "xếp vào"
    events ||..o{ holds : "có"
    customers ||..o{ holds : "giữ"
    holds ||--|{ hold_seats : "gồm"
    seats ||--o{ hold_seats : "nằm trong"
    holds ||..o| bookings : "trở thành"
    customers ||..o{ bookings : "đặt"
    events ||..o{ bookings : "thuộc"
    bookings ||..|{ tickets : "sinh ra"
    seats ||..o{ tickets : "ghi trên"
    bookings ||..o{ payments : "trả bằng"
    events ||..o{ waitlist_entries : "có"
    customers ||..o{ waitlist_entries : "đứng trong"

    venues {
        bigint id PK
        varchar name
    }
    zones {
        bigint id PK
        bigint venue_id FK
        varchar name "UNIQUE cùng venue_id"
        char first_row
        char last_row
        numeric base_price_amount
        char base_price_currency
    }
    events {
        bigint id PK
        bigint venue_id FK
        varchar name
        timestamptz starts_at
        varchar pricing_policy "FIXED_ZONE hoặc EARLY_BIRD"
        smallint early_bird_percent "chỉ khi EARLY_BIRD"
        timestamptz early_bird_until "chỉ khi EARLY_BIRD"
    }
    seats {
        bigint id PK
        bigint event_id FK "UNIQUE cùng row_letter, seat_number"
        bigint zone_id FK
        char row_letter
        smallint seat_number
        varchar status "AVAILABLE, HELD, BOOKED"
        int version "optimistic locking"
    }
    customers {
        bigint id PK
        varchar email UK
        varchar name
    }
    holds {
        bigint id PK
        bigint event_id FK
        bigint customer_id FK
        timestamptz expires_at
        varchar status "ACTIVE, CONFIRMED, EXPIRED"
    }
    hold_seats {
        bigint hold_id PK, FK
        bigint seat_id PK, FK
    }
    bookings {
        bigint id PK
        bigint event_id FK
        bigint customer_id FK
        bigint hold_id FK, UK "xác nhận hai lần vẫn một booking"
        numeric total_amount
        char total_currency
        varchar status "CONFIRMED, CANCELLED"
        timestamptz created_at
    }
    tickets {
        varchar code PK
        bigint booking_id FK
        bigint seat_id FK
    }
    payments {
        bigint id PK
        bigint booking_id FK
        varchar provider
        varchar provider_ref
        varchar idempotency_key UK
        numeric amount
        char currency
        varchar status
    }
    waitlist_entries {
        bigint id PK
        bigint event_id FK "UNIQUE cùng customer_id"
        bigint customer_id FK
        smallint requested_count
        timestamptz joined_at "thứ tự FIFO"
    }
```

Ký hiệu cột: `PK` khóa chính, `FK` khóa ngoại, `UK` duy nhất; chuỗi trong ngoặc kép là ghi chú.

### 7.4. Từ class diagram sang ERD: chín chỗ khác nhau

| # | Trong domain (class diagram) | Trong database (ERD) | Vì sao |
|---|---|---|---|
| 1 | `Money` là một value object | **Hai cột**: `total_amount numeric`, `total_currency char(3)` | Bảng không có kiểu "đối tượng"; value object được "trải phẳng" thành cột |
| 2 | `SeatMap` là một class | **Không có bảng** | `SeatMap` chỉ là cách sắp ghế trong bộ nhớ; ghế đã có `event_id` và `(row_letter, seat_number)` |
| 3 | `SeatCode` (`A1`) | Hai cột `row_letter`, `seat_number` + `UNIQUE (event_id, row_letter, seat_number)` | Ràng buộc "không có hai ghế A1 trong một sự kiện" được database canh |
| 4 | `Hold` có `Set<SeatCode> seats` | **Bảng trung gian** `hold_seats` | Quan hệ nhiều-nhiều (một lần giữ nhiều ghế; một ghế qua nhiều lần giữ theo thời gian) |
| 5 | `Waitlist` có `Queue` + `Set` | Bảng `waitlist_entries`: `joined_at` thay cho thứ tự của queue, `UNIQUE (event_id, customer_id)` thay cho set | Bảng không có thứ tự; thứ tự lấy ra bằng `ORDER BY joined_at` |
| 6 | `PricingPolicy` là interface, hai lớp cài đặt (Strategy) | Một cột phân loại `pricing_policy` + các cột tham số có thể `NULL` + `CHECK` | Database không có đa hình; đây là cách "một bảng cho cả cây kế thừa" (single table) |
| 7 | Luật "không bán một ghế hai lần" nằm trong `Seat.hold()` | Thêm cột `version` để **optimistic locking**: `UPDATE ... WHERE id = ? AND version = ?` | Ở M3 nhiều request cùng lúc trên nhiều máy; khóa trong bộ nhớ (CONC-02) không còn đủ ([G4.07](../gd4-backend/07-locking-db.md)) |
| 8 | Xác nhận hai lần không tạo hai booking (SEAT-04) | `bookings.hold_id UNIQUE` | Lưới an toàn cuối cùng: dù code có bug, database từ chối booking thứ hai |
| 9 | `Booking ..> Event` (chỉ giữ ID) | `bookings.event_id` là khóa ngoại thật | Ở database, tham chiếu bằng ID **là** cách duy nhất, và khóa ngoại còn bảo đảm ID tồn tại |

Các ràng buộc ở dòng 3, 5, 6, 8 không phải đoán: bản DDL ở cuối mục (trong `<details>`) đã được chạy thật trên PostgreSQL 17, và thử chèn dữ liệu vi phạm thì database **từ chối đúng như mong đợi**.

### 7.5. Một quyết định ERD buộc bạn phải đưa ra: lần giữ nằm ở đâu?

Roadmap M3 ghi "giữ ghế 10 phút bằng Redis TTL". Vậy bảng `holds` và `hold_seats` có cần không?

| Phương án | Ưu | Nhược |
|---|---|---|
| **A.** Lần giữ chỉ nằm trong Redis (key có TTL), bỏ `holds`/`hold_seats` khỏi ERD | Hết hạn tự động, nhanh | Redis mất dữ liệu thì mất lần giữ; `bookings.hold_id` không còn khóa ngoại để trỏ tới |
| **B.** Lần giữ nằm trong PostgreSQL (như ERD trên); Redis chỉ để tăng tốc hoặc hẹn giờ | Một nguồn sự thật, có khóa ngoại, có lịch sử | Phải tự dọn lần giữ hết hạn (index `expires_at WHERE status = 'ACTIVE'`) |

Không có đáp án đúng tuyệt đối. Đây đúng là loại quyết định cần một **ADR** ở M2 ([G3.10](10-adr-design-doc.md)): ghi bối cảnh, hai phương án, lựa chọn và hệ quả. ERD là công cụ làm lộ ra câu hỏi; ADR là nơi ghi câu trả lời.

<details>
<summary>📄 DDL PostgreSQL tương ứng với ERD (đã chạy trên PostgreSQL 17)</summary>

```sql
CREATE TABLE venues (
  id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name varchar(200) NOT NULL
);

CREATE TABLE zones (
  id                  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  venue_id            bigint NOT NULL REFERENCES venues (id),
  name                varchar(50) NOT NULL,
  first_row           char(1) NOT NULL,
  last_row            char(1) NOT NULL,
  base_price_amount   numeric(14, 2) NOT NULL CHECK (base_price_amount >= 0),
  base_price_currency char(3) NOT NULL,
  UNIQUE (venue_id, name),
  CHECK (first_row <= last_row)
);

CREATE TABLE customers (
  id    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  email varchar(320) NOT NULL UNIQUE,
  name  varchar(200) NOT NULL
);

CREATE TABLE events (
  id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  venue_id           bigint NOT NULL REFERENCES venues (id),
  name               varchar(200) NOT NULL,
  starts_at          timestamptz NOT NULL,
  pricing_policy     varchar(20) NOT NULL CHECK (pricing_policy IN ('FIXED_ZONE', 'EARLY_BIRD')),
  early_bird_percent smallint CHECK (early_bird_percent BETWEEN 1 AND 99),
  early_bird_until   timestamptz,
  CHECK (pricing_policy <> 'EARLY_BIRD'
         OR (early_bird_percent IS NOT NULL AND early_bird_until IS NOT NULL))
);

CREATE TABLE seats (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id    bigint NOT NULL REFERENCES events (id),
  zone_id     bigint NOT NULL REFERENCES zones (id),
  row_letter  char(1) NOT NULL CHECK (row_letter BETWEEN 'A' AND 'Z'),
  seat_number smallint NOT NULL CHECK (seat_number BETWEEN 1 AND 99),
  status      varchar(10) NOT NULL CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
  version     int NOT NULL DEFAULT 0,
  UNIQUE (event_id, row_letter, seat_number)
);

CREATE TABLE holds (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id    bigint NOT NULL REFERENCES events (id),
  customer_id bigint NOT NULL REFERENCES customers (id),
  expires_at  timestamptz NOT NULL,
  status      varchar(10) NOT NULL CHECK (status IN ('ACTIVE', 'CONFIRMED', 'EXPIRED'))
);
CREATE INDEX holds_active_by_expiry ON holds (expires_at) WHERE status = 'ACTIVE';

CREATE TABLE hold_seats (
  hold_id bigint NOT NULL REFERENCES holds (id),
  seat_id bigint NOT NULL REFERENCES seats (id),
  PRIMARY KEY (hold_id, seat_id)
);

CREATE TABLE bookings (
  id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id       bigint NOT NULL REFERENCES events (id),
  customer_id    bigint NOT NULL REFERENCES customers (id),
  hold_id        bigint NOT NULL UNIQUE REFERENCES holds (id),
  total_amount   numeric(14, 2) NOT NULL CHECK (total_amount >= 0),
  total_currency char(3) NOT NULL,
  status         varchar(10) NOT NULL CHECK (status IN ('CONFIRMED', 'CANCELLED')),
  created_at     timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE tickets (
  code       varchar(20) PRIMARY KEY,
  booking_id bigint NOT NULL REFERENCES bookings (id),
  seat_id    bigint NOT NULL REFERENCES seats (id)
);

CREATE TABLE payments (
  id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  booking_id      bigint NOT NULL REFERENCES bookings (id),
  provider        varchar(30) NOT NULL,
  provider_ref    varchar(100),
  idempotency_key varchar(100) NOT NULL UNIQUE,
  amount          numeric(14, 2) NOT NULL CHECK (amount >= 0),
  currency        char(3) NOT NULL,
  status          varchar(15) NOT NULL CHECK (status IN ('CHARGED', 'DECLINED', 'REFUNDED'))
);

CREATE TABLE waitlist_entries (
  id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id        bigint NOT NULL REFERENCES events (id),
  customer_id     bigint NOT NULL REFERENCES customers (id),
  requested_count smallint NOT NULL CHECK (requested_count > 0),
  joined_at       timestamptz NOT NULL DEFAULT now(),
  UNIQUE (event_id, customer_id)
);
```

Kết quả thử ràng buộc (đã chạy):

```
-- events: pricing_policy = 'EARLY_BIRD' mà thiếu tham số
ERROR:  new row for relation "events" violates check constraint "events_check"
-- seats: chèn A1 lần hai cho cùng sự kiện
ERROR:  duplicate key value violates unique constraint "seats_event_id_row_letter_seat_number_key"
-- bookings: xác nhận cùng hold lần hai
ERROR:  duplicate key value violates unique constraint "bookings_hold_id_key"
-- waitlist_entries: cùng khách vào hàng chờ lần hai
ERROR:  duplicate key value violates unique constraint "waitlist_entries_event_id_customer_id_key"
-- optimistic lock: hai lần UPDATE ... WHERE id = 1 AND version = 0
UPDATE 1
UPDATE 0     ← lần thứ hai không cập nhật được dòng nào: ai đó đã đổi version
```

`tickets.seat_id` cố ý **không** `UNIQUE`: booking bị hủy vẫn giữ vé cũ (vé hết hiệu lực), và ghế đó có thể được bán lại cho booking khác. Luật "một ghế chỉ bán một lần tại một thời điểm" do `seats.status` + `version` canh, không phải do bảng `tickets`.

</details>

---

## 8. Sơ đồ dạng code: giữ sơ đồ luôn sống

### 8.1. Vì sao không dùng ảnh PNG

Sơ đồ vẽ bằng công cụ kéo-thả rồi xuất PNG có một vấn đề chết người: **code đổi, ảnh không đổi**, và không ai biết. Sau ba tháng, sơ đồ nói một đằng, code làm một nẻo, và người mới tin sơ đồ.

Sơ đồ **dạng văn bản** (Mermaid, PlantUML, Structurizr DSL) nằm trong repo cạnh code:
- **Review được trong PR**: diff cho thấy `- Event *-- Booking` / `+ Booking ..> Event`, ai cũng thấy quyết định đã đổi.
- **GitHub hiển thị Mermaid trực tiếp** trong file `.md` (khối ` ```mermaid `), không cần công cụ gì.
- **Cập nhật cùng PR với code.** Thêm vào Definition of Done: "đổi mô hình thì đổi sơ đồ".

| Công cụ | Mạnh ở | Ghi chú |
|---|---|---|
| **Mermaid** | Nhúng thẳng vào Markdown, GitHub hiển thị | Repo này dùng Mermaid |
| **PlantUML** | Đủ loại sơ đồ UML, bố cục tốt cho sơ đồ lớn | Cần công cụ render (Java + Graphviz cho một số loại) |
| **Structurizr DSL** | Chuyên cho C4: một mô hình, nhiều góc nhìn | Do tác giả C4 làm |

### 8.2. Tự kiểm cú pháp Mermaid trước khi đẩy lên

Mermaid sai cú pháp thì GitHub hiện ô lỗi thay vì sơ đồ. Hai cách kiểm:

1. Dán vào **mermaid.live** (trình soạn thảo trực tuyến chính thức) xem có vẽ ra không.
2. Chạy **mermaid-cli** trên máy (cần Node.js; lần đầu sẽ tải về một trình duyệt Chromium để render):
   ```bash
   npx -p @mermaid-js/mermaid-cli mmdc -i so-do.mmd -o so-do.svg
   ```
   Sai cú pháp thì lệnh báo `Parse error on line ...` và trả mã thoát khác 0, nên đưa được vào CI.

Mọi sơ đồ Mermaid trong bài này đã được kiểm bằng mermaid-cli.

### 8.3. Vài bẫy cú pháp Mermaid hay gặp

| Bẫy | Hậu quả | Cách tránh |
|---|---|---|
| Dùng `<` `>` cho generic trong class diagram | Lỗi hoặc hiển thị sai | Dùng `~`: `List~Hold~` |
| Nhãn có ký tự đặc biệt (`;`, `#`, ngoặc) trong flowchart | Lỗi phân tích cú pháp | Bọc nhãn trong ngoặc kép: `A["Đọc/ghi (SQL)"]` |
| Một node tên `end` trong flowchart | Mermaid hiểu nhầm là từ khóa | Đặt tên khác hoặc viết hoa khác (`End`) |
| `alt` mở mà quên `end` trong sequence diagram | Lỗi | Thụt lề để thấy cặp mở/đóng |

---

## 9. Luyện tập

### Bài 1 (đọc sơ đồ): mười câu về `class-diagram-m0.md`

Mở [class-diagram-m0.md](../../architecture/class-diagram-m0.md), không nhìn đáp án, trả lời:

1. Có bao nhiêu class được đánh dấu là value object? Kể tên.
2. `SeatMap.seats` là public hay private?
3. Method nào của `Event` trả về danh sách? Kiểu Java chính xác là gì?
4. Xóa một `Booking` thì các `Ticket` của nó ra sao? Dựa vào ký hiệu nào?
5. Một `Seat` thuộc bao nhiêu `Zone`?
6. Một `Event` có thể không có lần giữ nào không?
7. `PricingPolicy` có bao nhiêu cài đặt trên sơ đồ? Ký hiệu nối là gì?
8. `Waitlist` dùng những cấu trúc dữ liệu gì? Vì sao cần cả hai (gợi ý: SEAT-07)?
9. Trong sơ đồ trạng thái của booking, có mũi tên nào đi từ `CANCELLED` sang `CONFIRMED` không? Hệ quả cho code?
10. Theo mục 4 (ánh xạ package) của tài liệu, `EarlyBirdPricing` nằm ở package nào?

<details>
<summary>Đáp án Bài 1</summary>

1. Hai: `SeatCode`, `Money` (nhãn `<<ValueObject>>`). Các ID (`EventId`...) cũng là value object theo mục 3.5 của tài liệu, nhưng không vẽ thành hộp.
2. Private (dấu `-`).
3. `expireHolds(Instant now) List~Hold~`, tức `List<Hold>`.
4. Mất theo: `Booking *-- "1..*" Ticket` là composition.
5. Đúng một: `Seat --> "1" Zone`.
6. Có: `Event *-- "0..*" Hold`.
7. Hai: `FixedZonePricing`, `EarlyBirdPricing`, nối bằng `..|>` (cài đặt interface).
8. `Queue~WaitlistEntry~` (thứ tự đến trước phục vụ trước) và `Set~CustomerId~` (kiểm tra "đã vào hàng chờ chưa" trong O(1), vì một khách chỉ vào một lần).
9. Không. `CANCELLED --> [*]`: booking đã hủy không quay lại được. Code: `cancel()` trên booking đã hủy phải ném lỗi, và không có method "khôi phục".
10. `io.tickethub.domain.pricing`.

</details>

### Bài 2 (vẽ): sequence diagram cho `booking cancel`

Vẽ bằng Mermaid luồng `booking cancel b-3` theo glossary: hủy booking thì ghế về `AVAILABLE`, và nếu có hàng chờ thì người đứng đầu **được tự động giữ ghế**. Yêu cầu: có `alt` cho trường hợp booking đã hủy rồi, có `opt` cho trường hợp có người trong hàng chờ, có ghi chú về hai aggregate. Kiểm cú pháp bằng mermaid.live hoặc mermaid-cli.

<details>
<summary>Một lời giải (đã kiểm cú pháp)</summary>

```mermaid
sequenceDiagram
    autonumber
    actor K as Khách u1
    participant CLI as BookingCancelCommand (cli)
    participant UC as CancelBooking (application)
    participant BR as BookingRepository
    participant ER as EventRepository
    participant B as Booking
    participant E as Event
    participant W as Waitlist
    K->>CLI: booking cancel b-3
    CLI->>UC: execute(b-3)
    UC->>BR: findById(b-3)
    BR-->>UC: Booking b-3
    UC->>B: cancel()
    alt booking đã hủy trước đó
        B-->>UC: lỗi: booking đã hủy
        UC-->>CLI: lỗi nghiệp vụ
        CLI-->>K: Booking b-3 đã hủy rồi
    else đang CONFIRMED
        B-->>UC: đã chuyển sang CANCELLED
        UC->>ER: findById(e1)
        ER-->>UC: Event e1
        UC->>E: cancel(b-3)
        E->>E: ghế B3, B4 từ BOOKED về AVAILABLE
        E->>W: next()
        opt có người trong hàng chờ
            W-->>E: u7 cần 2 ghế
            E->>E: tự giữ B3, B4 cho u7, tạo Hold h-9
        end
        Note over UC,E: Booking và Event là hai aggregate, ở M3 lưu trong cùng một transaction
        UC->>BR: save(b-3)
        UC->>ER: save(e1)
        UC-->>CLI: đã hủy b-3
        CLI-->>K: Đã hủy b-3, ghế đã trả lại
    end
```

Câu hỏi mở rộng: sơ đồ cho thấy `CancelBooking` gọi `B.cancel()` **trước** `E.cancel(b-3)`. Nếu `E.cancel` lỗi thì booking đã là `CANCELLED` mà ghế vẫn `BOOKED`. Ở M0 (trong bộ nhớ) bạn xử lý thế nào? (Gợi ý: kiểm tra mọi điều kiện trước, đổi sau; giống "tất cả hoặc không" của luồng giữ ghế.)

</details>

### Bài 3 (bắt lỗi): sơ đồ sai ở đâu?

Một bạn mới vẽ sơ đồ sau. Cú pháp hợp lệ, nhưng **nghĩa** có ít nhất năm chỗ sai. Tìm và sửa.

```mermaid
classDiagram
    Venue *-- Seat
    Seat : +SeatStatus status
    Event --> Venue
    Event *-- Booking
    Booking --> "1" Seat
    Money <|-- Zone
    Seat ..|> SeatStatus
```

<details>
<summary>Đáp án Bài 3</summary>

1. **`Venue *-- Seat` với `Seat` có `status`**: đúng bug của mục 1.1. Ghế có trạng thái phải thuộc `Event` (qua `SeatMap`), `Venue` chỉ có `Zone`.
2. **`Event *-- Booking`**: composition nghĩa là xóa sự kiện thì mất booking, và mọi thao tác booking phải khóa cả sự kiện. Booking là aggregate riêng: `Booking ..> Event` (giữ `EventId`).
3. **`Booking --> "1" Seat`**: một booking có **một hoặc nhiều** ghế, qua `Ticket`: `Booking *-- "1..*" Ticket`, `Ticket --> SeatCode`.
4. **`Money <|-- Zone`**: nghĩa là `Zone extends Money` ("khu **là** một số tiền"), vô nghĩa. Khu **có** một giá: `Zone --> Money` hoặc thuộc tính `+Money basePrice`. Kiểm tra kế thừa bằng câu "A là một loại B?".
5. **`Seat ..|> SeatStatus`**: `..|>` là cài đặt interface, mà `SeatStatus` là enum. Ghế **có** một trạng thái: `Seat --> SeatStatus`.
6. **`Event --> Venue` thiếu bội số**: nên là `Event "*" --> "1" Venue`. Không sai hẳn, nhưng thiếu thông tin quan trọng.

</details>

### Bài 4 (ERD): thêm người tổ chức

Ở M7 có đăng nhập. Thêm vào ERD bảng `organizers` (id, email duy nhất, tên) và quan hệ: mỗi sự kiện do **đúng một** người tổ chức tạo, một người tổ chức tạo **không hoặc nhiều** sự kiện. Viết dòng quan hệ Mermaid và cột cần thêm vào `events`. Đường liền hay đứt?

<details>
<summary>Đáp án Bài 4</summary>

```
organizers ||..o{ events : "tạo"
```

Thêm cột `bigint organizer_id FK` vào `events` (`NOT NULL` trong DDL). Đường **đứt** (`..`) vì `events` có khóa chính riêng `id`, chỉ trỏ tới `organizers` bằng khóa ngoại: quan hệ không xác định. Câu hỏi đáng nghĩ thêm: `customers` và `organizers` có nên gộp thành một bảng `users` với cột vai trò không? (Gợi ý: một người vừa mua vé vừa tổ chức sự kiện thì sao? Đây là chủ đề RBAC ở [G8.03](../gd8-bao-mat/03-authorization.md).)

</details>

### Bài 5 (C4): thêm hàng đợi ở M6

Ở M6, email được gửi qua message queue. Sửa sơ đồ Container mục 6.4: thêm container "Message queue" và container "Notification worker" (một ứng dụng Java riêng đọc queue và gọi dịch vụ email), cùng hệ thống ngoài "Dịch vụ email". Ghi nhãn đủ động từ và giao thức.

<details>
<summary>Gợi ý đáp án</summary>

Thêm ba phần tử và bốn mũi tên:

- `queue[("Message queue<br/>[Container: ví dụ RabbitMQ]<br/>Sự kiện cần thông báo")]`
- `worker["Notification worker<br/>[Container: Java]<br/>Gửi email xác nhận, thông báo hàng chờ"]`
- `emailsvc["Dịch vụ email<br/>[Hệ thống bên ngoài]"]`
- `api -- "Đẩy sự kiện BookingConfirmed, WaitlistSeatsHeld<br/>[AMQP]" --> queue`
- `worker -- "Đọc sự kiện<br/>[AMQP]" --> queue`
- `worker -- "Gửi email<br/>[HTTPS/JSON]" --> emailsvc`
- `emailsvc -- "Gửi thư tới" --> customer`

Để ý chiều mũi tên `worker --> queue`: worker là bên **chủ động** kết nối tới queue để đọc, nên mũi tên đi từ worker. Trong C4, mũi tên chỉ chiều **phụ thuộc/khởi xướng**, không phải chiều dữ liệu chảy. Viết nhãn rõ ("Đọc sự kiện") để không ai hiểu nhầm.

</details>

---

## 10. Áp dụng vào TicketHub

### 10.1. Ngay bây giờ: đọc lại DOM-01

README của bộ bài ghi bài này học khi "đọc lại DOM-01". Làm ba việc:

1. Làm Bài 1 ở trên với `class-diagram-m0.md`.
2. So sơ đồ với code hiện có (`Seat.java`, `SeatCode.java`, `Money.java`, `SeatStatus.java`). Ghi lại mọi chỗ **khác nhau** (ví dụ `Seat` chưa có `zone`). Chỗ nào là "sơ đồ đi trước, code sẽ theo" thì để nguyên; chỗ nào code đã chốt khác sơ đồ thì mở PR nhỏ sửa sơ đồ.
3. Mỗi story sau (SEAT-03, SEAT-04, SEAT-07, SEAT-08) có đổi mô hình (thêm `HoldStatus.RELEASED`, thêm `Event.releaseHold`, thêm `Zone` vào `Seat`...) thì **sửa sơ đồ trong cùng PR**. Thêm dòng này vào checklist tự review của PR.

### 10.2. Ở M2: bộ tài liệu thiết kế

Roadmap ghi đầu ra M2: **sơ đồ C4, ERD, sequence diagram, 3–5 ADR**. Gợi ý tổ chức:

| File | Nội dung | Người đọc chính |
|---|---|---|
| `docs/architecture/c4.md` | Context, Container, Component (của API) | Mọi người / kỹ sư |
| `docs/architecture/erd.md` | ERD + bảng "class diagram khác ERD ở đâu" (như mục 7.4) | Kỹ sư, người viết migration |
| `docs/architecture/sequence-hold-confirm.md` | Hai luồng ở mục 4 phiên bản web (thêm REST controller, transaction, Redis) | Kỹ sư |
| `docs/adr/000x-...md` | Mỗi quyết định lộ ra từ sơ đồ: lần giữ ở Redis hay PostgreSQL; ranh giới module; optimistic hay pessimistic locking | Người review, chính bạn sau 6 tháng |

**Quyết định cần đưa ra khi vẽ (và lý do):**
- **Mỗi sơ đồ một câu hỏi.** Đừng nhét Redis vào sơ đồ Context, đừng nhét tên bảng vào sơ đồ Container.
- **Vẽ luồng nào?** Chỉ vẽ sequence cho luồng **khó** hoặc **quan trọng** (giữ ghế, xác nhận, hủy có hàng chờ). Luồng "xem danh sách sự kiện" không đáng một sơ đồ.
- **Bao nhiêu chi tiết trong ERD?** Đủ để viết migration ([G4.08](../gd4-backend/08-migration.md)): kiểu cột, khóa, ràng buộc `UNIQUE`/`CHECK` quan trọng. Không cần mọi index.

**Checklist tự review cho PR có sơ đồ:**
- [ ] Mỗi sơ đồ có tiêu đề hoặc một câu nói nó trả lời câu hỏi gì.
- [ ] Mọi mũi tên C4 có động từ và giao thức.
- [ ] Bội số có ở các quan hệ quan trọng.
- [ ] Sơ đồ hiển thị được (đã kiểm bằng mermaid.live hoặc mermaid-cli).
- [ ] Tên trong sơ đồ đúng glossary (hold, booking, seat, customer; không dùng "order", "reserve").
- [ ] Chỗ dùng ký hiệu theo nghĩa riêng có chú thích.

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Một sơ đồ nhồi mọi thứ (class + bảng + server) | Không trả lời được câu hỏi nào rõ ràng | Tách theo câu hỏi, theo mức C4 |
| Vẽ composition (`*--`) cho mọi quan hệ "có" | Ngụ ý sai vòng đời (xóa sự kiện mất luôn booking) | Hỏi "B có sống được khi không có A không?" |
| Dùng kế thừa cho quan hệ "có" (`Money <\|-- Zone`) | "Khu là một số tiền" vô nghĩa | Hỏi "A là một loại B?"; không thì dùng association/thuộc tính |
| Nhầm `..\|>` (cài interface) với `-->` (tham chiếu) | Đọc sai thiết kế | Bảng mục 2.4 |
| Thiếu bội số | Mất luật nghiệp vụ (booking phải có ≥ 1 vé) | Ghi bội số cho mọi quan hệ quan trọng |
| Mũi tên C4 không nhãn hoặc nhãn "dùng" | Không biết gọi gì, bằng giao thức gì | Động từ + `[giao thức]` |
| Gọi Docker container là "container" trong C4 | Hai khái niệm khác nhau | Container C4 = thứ chạy riêng |
| Coi ERD = class diagram | Bỏ sót bảng trung gian, trải phẳng value object, ràng buộc DB | Bảng mục 7.4 |
| Sequence diagram có mũi tên CLI gọi thẳng `Seat` | Phá phân tầng | Mọi lời gọi từ CLI đi qua use case |
| Sơ đồ là ảnh PNG, không ai cập nhật | Sơ đồ nói dối người mới | Mermaid trong repo, sửa cùng PR |
| Không kiểm cú pháp Mermaid | GitHub hiện ô lỗi thay vì sơ đồ | mermaid.live hoặc `mmdc` |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Composition và aggregation khác nhau thế nào? Cho ví dụ.</summary>

Cả hai đều là quan hệ "toàn thể – thành phần". **Composition** (thoi đặc): thành phần **chỉ thuộc một** toàn thể và **sống chết cùng** nó; ví dụ sơ đồ ghế của một sự kiện bị xóa cùng sự kiện. **Aggregation** (thoi rỗng): toàn thể chứa thành phần nhưng thành phần **tồn tại độc lập** và có thể thuộc nhiều nơi; ví dụ một hàng chờ chứa các khách hàng, xóa hàng chờ khách vẫn còn. Trong thực tế aggregation rất mờ so với association thường, nhiều người (kể cả Martin Fowler) khuyên ít dùng; composition thì có ý nghĩa rõ về vòng đời nên đáng dùng đúng.

</details>

<details>
<summary><b>Q2.</b> C4 model là gì? Vì sao không vẽ một sơ đồ kiến trúc duy nhất?</summary>

C4 mô tả kiến trúc ở bốn mức thu phóng: Context (hệ thống và thế giới xung quanh), Container (các thứ chạy riêng và giao thức giữa chúng), Component (thành phần trong một container), Code. Mỗi mức cho một nhóm người đọc. Một sơ đồ duy nhất hoặc quá chi tiết với người không kỹ thuật, hoặc quá sơ sài với kỹ sư. C4 còn chuẩn hóa nội dung: mỗi phần tử có loại, công nghệ, mô tả; mỗi mũi tên có động từ và giao thức.

</details>

<details>
<summary><b>Q3.</b> Mô hình domain và mô hình dữ liệu có nên giống nhau không?</summary>

Không nhất thiết, và thường là không. Domain tối ưu cho hành vi (value object, đa hình, aggregate), database tối ưu cho lưu trữ và toàn vẹn (bảng trung gian cho nhiều-nhiều, value object trải phẳng thành cột, kế thừa ánh xạ bằng cột phân loại, ràng buộc `UNIQUE`/`CHECK`). Ví dụ TicketHub: `Money` thành hai cột; `SeatMap` không có bảng; `Hold.seats` thành bảng `hold_seats`; luật "xác nhận hai lần một booking" thành `UNIQUE (hold_id)`. Ép hai mô hình giống hệt nhau thường làm hỏng một trong hai.

</details>

<details>
<summary><b>Q4.</b> Sequence diagram giúp gì khi thiết kế, ngoài việc tài liệu hóa?</summary>

Nó làm lộ ra **thứ tự** và **trách nhiệm**: ai gọi ai, ai giữ dữ liệu gì, chỗ nào hai aggregate đổi cùng lúc (cần transaction), chỗ nào gọi ra ngoài có thể chậm hoặc lỗi, chỗ nào thiếu dữ liệu (lệnh chỉ có `holdId` thì tìm sự kiện bằng gì). Nó cũng làm lộ vi phạm phân tầng (giao diện gọi thẳng domain) và vòng lặp gọi qua lại giữa các module.

</details>

<details>
<summary><b>Q5.</b> Làm sao giữ sơ đồ không bị lỗi thời?</summary>

Viết sơ đồ dạng văn bản (Mermaid, PlantUML, Structurizr) trong repo cạnh code; cập nhật trong cùng PR với thay đổi code (đưa vào Definition of Done và checklist review); kiểm cú pháp tự động trong CI; chỉ vẽ ở mức trừu tượng ổn định (Context, Container ít đổi; không vẽ tay class diagram cho mọi class vì nó đổi liên tục). Sơ đồ nào không ai cập nhật nữa thì xóa, vì sơ đồ sai nguy hiểm hơn không có sơ đồ.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt

- Sơ đồ là công cụ **suy nghĩ** trước khi là tài liệu: phác thảo DOM-01 cho thấy bug "bán A1 của Rock Night làm A1 của Jazz Day đã bán".
- **Class diagram:** `+ - # ~` là phạm vi truy cập, `$` static, `*` abstract, `~T~` generic, `<< >>` stereotype. Sáu quan hệ: `-->` association, `*--` composition, `o--` aggregation, `..>` dependency, `..|>` cài interface, `--|>` kế thừa. Bội số đặt sát class nó mô tả.
- **State diagram:** `[*]` bắt đầu/kết thúc; nhãn đầy đủ là `sự kiện [điều kiện] / hành động`; mỗi mũi tên là một test.
- **Sequence diagram:** thời gian chạy từ trên xuống; `->>` gọi, `-->>` trả về, `alt/opt/loop`. Làm lộ thứ tự, trách nhiệm, transaction, vi phạm phân tầng.
- **C4:** Context → Container → Component → Code; container là "thứ chạy riêng", không phải Docker; mũi tên có động từ và giao thức.
- **ERD:** crow's foot (ký tự ngoài = tối đa, ký tự trong = tối thiểu); đường liền là quan hệ xác định, đứt là không xác định; ERD khác class diagram ở ít nhất chín chỗ.
- Sơ đồ dạng code trong repo, kiểm cú pháp, sửa cùng PR.

### 13.2. Flashcard

| Hỏi | Đáp |
|---|---|
| `Set~SeatCode~` nghĩa là? | `Set<SeatCode>` (generic trong Mermaid) |
| `$` sau method? | Static |
| `*--` vs `o--`? | Composition (sống chết cùng) vs aggregation (tồn tại độc lập) |
| `..>` trong sơ đồ M0 dùng để nói gì? | Booking chỉ giữ `EventId` của Event |
| `..\|>` vs `--\|>`? | Cài interface vs kế thừa lớp |
| Đọc `Event "*" --> "1" Venue`? | Mỗi sự kiện ở đúng 1 địa điểm; mỗi địa điểm có 0..n sự kiện |
| `[*]` trong state diagram? | Trạng thái bắt đầu (bên trái mũi tên) hoặc kết thúc (bên phải) |
| `->>` vs `-->>` trong sequence? | Gọi đồng bộ vs trả về |
| Bốn mức C4? | Context, Container, Component, Code |
| `}o` / `o{` trong ERD? | Không hoặc nhiều |
| Vì sao `hold_seats` dùng đường liền? | Khóa chính của nó chứa `hold_id`: quan hệ xác định |
| Vì sao `SeatMap` không có bảng? | Chỉ là cách sắp ghế trong bộ nhớ; ghế đã có `event_id` |

### 13.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người không làm phần mềm: **"Vì sao ghế A1 không thể 'thuộc về' nhà hát mà phải 'thuộc về' từng buổi diễn?"**, chỉ bằng cách vẽ hộp và mũi tên trên giấy. Rồi giải thích tiếp: **"Vì sao bản vẽ cho kỹ sư làm database lại khác bản vẽ cho kỹ sư viết code?"**

### 13.4. Luyện thêm

- Vẽ lại sơ đồ Container mục 6.4 bằng cú pháp `C4Container` của Mermaid, kiểm bằng mermaid-cli.
- Đọc phần ví dụ trên c4model.com (có sơ đồ mẫu cho một hệ thống ngân hàng), so cách họ ghi nhãn mũi tên với sơ đồ của bạn.
- Chuyển ERD mục 7.3 thành migration đầu tiên khi tới [G4.08](../gd4-backend/08-migration.md).

## Đọc thêm

- Martin Fowler, *UML Distilled* (3rd ed.): mỏng, thực dụng. Chương 3 và 5 (class diagram), chương 4 (sequence diagram), chương 10 (state machine diagram).
- Simon Brown, trang **c4model.com**: định nghĩa bốn mức, quy ước ký hiệu, ví dụ đầy đủ.
- Tài liệu Mermaid (**mermaid.js.org**), các trang Class Diagram, Sequence Diagram, State Diagram, Entity Relationship Diagram, C4 Diagram.
- Tài liệu PostgreSQL, chương "Data Definition" (phần Constraints): `PRIMARY KEY`, `UNIQUE`, `CHECK`, `FOREIGN KEY` dùng ở mục 7.
- Eric Evans, *Domain-Driven Design* (2003): nguồn gốc các nhãn Entity, Value Object, Aggregate dùng trong sơ đồ M0.
