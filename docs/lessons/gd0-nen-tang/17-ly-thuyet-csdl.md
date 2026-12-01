# G0.17 — Lý thuyết cơ sở dữ liệu: mô hình quan hệ, chuẩn hóa, ACID

> Mức: 🟡 · Đọc trong: 45 phút · Học trước: M3 · Roadmap: GĐ0 "Cơ sở dữ liệu: mô hình quan hệ, chuẩn hóa, ACID"

## Vì sao cần?

Hiện TicketHub lưu mọi thứ trong bộ nhớ: tắt chương trình là mất hết. Từ M3, dữ liệu nằm trong **PostgreSQL**. Thiết kế bảng sai thì dữ liệu mâu thuẫn (một khách có hai địa chỉ email khác nhau ở hai chỗ), và hiểu sai giao dịch thì vẫn bán trùng ghế dù đã có database.

## 1. Mô hình quan hệ

Dữ liệu được tổ chức thành **bảng** (relation):
- **Hàng** (row / tuple) = một bản ghi: một sự kiện, một ghế.
- **Cột** (column / attribute) = một thuộc tính, có **kiểu dữ liệu** cố định.

```
events
┌────┬──────────────┬────────────┐
│ id │ name         │ starts_at  │
├────┼──────────────┼────────────┤
│ 1  │ Rock Night   │ 2027-03-01 │
│ 2  │ Jazz Day     │ 2027-04-12 │
└────┴──────────────┴────────────┘
```

## 2. Khóa

| Loại | Ý nghĩa | Ví dụ |
|---|---|---|
| **Khóa chính (primary key)** | Định danh duy nhất mỗi hàng, không null | `events.id` |
| **Khóa ngoại (foreign key)** | Trỏ tới khóa chính của bảng khác | `seats.event_id → events.id` |
| **Khóa tự nhiên** | Có sẵn ý nghĩa nghiệp vụ | (`event_id`, `seat_code`) |
| **Khóa nhân tạo (surrogate)** | Số/UUID không mang nghĩa | `id BIGSERIAL` |

Khóa ngoại giúp database **chặn** dữ liệu mồ côi: không thể có ghế thuộc một sự kiện không tồn tại.

## 3. Quan hệ giữa các bảng

| Quan hệ | Ví dụ | Cách lưu |
|---|---|---|
| 1–1 | Người dùng – hồ sơ | Khóa ngoại + `UNIQUE` |
| 1–nhiều | Sự kiện – ghế | Khóa ngoại ở bên "nhiều" (`seats.event_id`) |
| Nhiều–nhiều | Booking – ghế (một booking nhiều ghế; một ghế qua nhiều booking theo thời gian, khi bị hủy rồi bán lại) | **Bảng trung gian** `booking_seats(booking_id, seat_id)` |

Vẽ bằng sơ đồ ERD ở [G3.06](../gd3-thiet-ke/06-uml-c4-erd.md).

## 4. Chuẩn hóa: mỗi sự thật chỉ ghi ở một chỗ

**Vấn đề** khi lưu tất cả vào một bảng:

| booking_id | customer_email | customer_name | event_name | seat |
|---|---|---|---|---|
| b1 | lan@x.vn | Lan | Rock Night | A1 |
| b1 | lan@x.vn | Lan | Rock Night | A2 |
| b2 | lan@x.vn | **Lan Nguyễn** | Rock Night | B5 |

- **Dư thừa**: tên Lan lặp lại nhiều lần.
- **Bất thường khi cập nhật**: sửa tên ở hàng này, quên hàng kia → mâu thuẫn (Lan hay Lan Nguyễn?).
- **Bất thường khi xóa**: xóa booking cuối của Lan là mất luôn thông tin khách.

**Các dạng chuẩn** (nhớ ý chính):
- **1NF**: mỗi ô chỉ **một giá trị** (không lưu `"A1,A2,A3"` trong một ô).
- **2NF**: mọi cột phụ thuộc vào **toàn bộ** khóa chính (không chỉ một phần khóa ghép).
- **3NF**: cột không khóa chỉ phụ thuộc vào **khóa**, không phụ thuộc vào cột không khóa khác (`customer_name` phụ thuộc `customer_email` → tách bảng `customers`).

Câu dễ nhớ: *"Phụ thuộc vào khóa, toàn bộ khóa, và không gì khác ngoài khóa."*

Sau chuẩn hóa: `customers`, `events`, `seats`, `bookings`, `booking_seats`.

### Phi chuẩn hóa (denormalization)
Đôi khi **cố ý** lặp dữ liệu để đọc nhanh hơn (ví dụ lưu sẵn `total_amount` trong `bookings` thay vì cộng lại mỗi lần). Đây là **đánh đổi** có chủ đích, phải ghi rõ lý do.

## 5. Giao dịch (transaction) và ACID

**Giao dịch** = một nhóm thao tác phải **thành công cùng nhau hoặc thất bại cùng nhau**.

Đặt vé gồm: đánh dấu 2 ghế BOOKED + tạo booking + ghi thanh toán. Nếu ghi xong ghế mà lỗi trước khi tạo booking → ghế bị "kẹt" mãi.

| Tính chất | Ý nghĩa | Ví dụ |
|---|---|---|
| **A**tomicity (nguyên tử) | Tất cả hoặc không gì cả | Lỗi giữa chừng → mọi thay đổi bị hủy (rollback) |
| **C**onsistency (nhất quán) | Sau giao dịch, mọi ràng buộc vẫn đúng | Khóa ngoại, `UNIQUE`, `CHECK` không bị vi phạm |
| **I**solation (cô lập) | Các giao dịch đồng thời không làm hỏng nhau | Hai người cùng đặt A1 → chỉ một thành công |
| **D**urability (bền vững) | Đã commit thì không mất, kể cả khi mất điện | Ghi vào log trên đĩa trước khi báo thành công |

```sql
BEGIN;
UPDATE seats SET status = 'BOOKED' WHERE event_id = 1 AND code IN ('A1', 'A2') AND status = 'HELD';
INSERT INTO bookings (id, customer_id, event_id) VALUES ('b1', 7, 1);
INSERT INTO booking_seats VALUES ('b1', 101), ('b1', 102);
COMMIT;   -- hoặc ROLLBACK nếu có lỗi
```

**Isolation** có nhiều mức (Read Committed, Repeatable Read, Serializable), mỗi mức chặn được một số hiện tượng bất thường. Chi tiết và cách chọn ở [G4.06](../gd4-backend/06-transaction.md). Đây là cầu nối trực tiếp với [G0.15 Concurrency](15-concurrency.md): database cũng có race condition.

## 6. Ràng buộc: để database bảo vệ dữ liệu

```sql
CREATE TABLE seats (
  id        BIGSERIAL PRIMARY KEY,
  event_id  BIGINT NOT NULL REFERENCES events(id),
  code      VARCHAR(3) NOT NULL,
  status    VARCHAR(10) NOT NULL CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
  version   INT NOT NULL DEFAULT 0,
  UNIQUE (event_id, code)            -- một sự kiện không có hai ghế A1
);
```

Nguyên tắc: **kiểm tra ở code VÀ ràng buộc ở database**. Code có thể có bug, có thể có nhiều app cùng ghi vào DB; ràng buộc là lớp bảo vệ cuối cùng.

## Trong TicketHub

| Domain M0 | Bảng M3 |
|---|---|
| `Event` | `events` |
| `Seat` (thuộc `Event`) | `seats` (khóa ngoại `event_id`, `UNIQUE(event_id, code)`) |
| `Hold` | `holds`, `hold_seats` |
| `Booking` | `bookings`, `booking_seats` |
| `Money` | Hai cột `amount NUMERIC(12,0)` + `currency CHAR(3)` |
| `SeatCode` (value object) | Cột `code`, không phải bảng riêng |

Value object thường thành **cột**; entity thường thành **bảng** có khóa chính ([G0.03](03-value-object-entity.md)).

## Lỗi hay gặp

| Lỗi | Hậu quả |
|---|---|
| Lưu danh sách trong một ô (`"A1,A2"`) | Không truy vấn, không ràng buộc được |
| Dùng `FLOAT` cho tiền | Sai số làm tròn; dùng `NUMERIC` |
| Không có khóa ngoại "cho nhanh" | Dữ liệu mồ côi |
| Chỉ kiểm tra ở code, không có ràng buộc DB | Bug hoặc ghi đồng thời làm hỏng dữ liệu |
| Nhiều thao tác liên quan nhưng không trong giao dịch | Dữ liệu dở dang khi lỗi |

## Tóm tắt

- Mô hình quan hệ: bảng, hàng, cột; khóa chính, khóa ngoại.
- Chuẩn hóa (tới 3NF): mỗi sự thật một chỗ; phi chuẩn hóa là đánh đổi có chủ đích.
- Giao dịch ACID: nguyên tử, nhất quán, cô lập, bền vững.
- Ràng buộc DB là lớp bảo vệ cuối cùng.

## Bài tập

1. Bảng `orders(id, customer_email, customer_phone, items)` với `items = "A1:500000,A2:500000"` vi phạm những dạng chuẩn nào? Thiết kế lại.
2. Quan hệ giữa `events` và `venues` (địa điểm) là gì? Lưu thế nào?
3. Với mỗi chữ trong ACID, nêu điều gì có thể sai trong TicketHub nếu thiếu nó.
4. Viết ràng buộc để một booking không thể có tổng tiền âm.

<details>
<summary>Xem đáp án</summary>

1. Vi phạm **1NF** (`items` chứa nhiều giá trị) và **3NF** (`customer_phone` phụ thuộc `customer_email`, không phụ thuộc khóa `id`). Thiết kế lại: `customers(id, email UNIQUE, phone)`, `orders(id, customer_id FK)`, `order_items(order_id FK, seat_code, price)`.
2. **Nhiều–một**: nhiều sự kiện diễn ra ở một địa điểm. Lưu `events.venue_id → venues.id`.
3. A: ghế đã BOOKED nhưng không có booking. C: booking trỏ tới khách không tồn tại. I: hai người cùng đặt được A1. D: khách đã nhận vé nhưng mất điện làm booking biến mất.
4. `total_amount NUMERIC(12,0) NOT NULL CHECK (total_amount >= 0)`.

</details>

## Đọc thêm

- *Database System Concepts* (Silberschatz), chương 1–2, 7, 17
- *Designing Data-Intensive Applications* (Martin Kleppmann), chương 2 và 7
- PostgreSQL docs: "Constraints", "Transactions"
