# G0.17 — Lý thuyết cơ sở dữ liệu: mô hình quan hệ, chuẩn hóa, ACID

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3), ý tưởng ACID dùng được ngay ở DOC-03 |
| **Thời lượng** | Đọc 90–120 phút · Luyện tập 2–3 giờ (cần Docker để chạy PostgreSQL; không có Docker thì làm phần trên giấy) |
| **Cần biết trước** | [G0.03 Value object, entity](03-value-object-entity.md) · [G0.15 Concurrency](15-concurrency.md) (race condition, check-then-act) |
| **Dùng cho** | **M3** lược đồ PostgreSQL, migration · DOC-03 lưu file JSON an toàn · CONC-03 cột `version` · M2 vẽ ERD |
| **Roadmap** | GĐ0 — Lý thuyết CSDL: mô hình quan hệ, chuẩn hóa (1NF–3NF), ACID |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** mô hình quan hệ (bảng, hàng, cột, khóa) và ánh xạ được domain M0 (`Event`, `Seat`, `Hold`, `Booking`, `Money`, `SeatCode`) sang bảng và cột.
2. **Chọn** khóa chính (tự nhiên hay nhân tạo, số hay UUID) và khóa ngoại cho từng bảng của TicketHub, kèm lý do.
3. **Chuẩn hóa** một bảng "kiểu Excel" lộn xộn lên 3NF từng bước, bằng cách tìm phụ thuộc hàm, và chỉ ra bất thường nào biến mất sau mỗi bước.
4. **Viết** lược đồ PostgreSQL có ràng buộc (`NOT NULL`, `UNIQUE`, `CHECK`, khóa ngoại) để database **tự chặn** dữ liệu sai.
5. **Minh họa** từng chữ A, C, I, D bằng một kịch bản đặt vé hỏng, và **tự tái hiện** chúng trên PostgreSQL.
6. **Nhận diện** năm hiện tượng bất thường khi các transaction chạy đồng thời (dirty read, non-repeatable read, phantom, lost update, write skew), làm nền cho [G4.06](../gd4-backend/06-transaction.md).

## Bản đồ bài học

```
 1. Bài toán ──► 2. Mô hình quan hệ ──► 3. Khóa ──► 4. Quan hệ giữa các bảng
                                                           │
 7. ACID ◄── 6. Lược đồ TicketHub ◄── 5. Chuẩn hóa 1NF → 2NF → 3NF
   │
   ▼
 8. Xem trước: bất thường khi đồng thời ──► 9. Bên trong PostgreSQL ──► 10. Luyện tập
                                                                            │
          14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄── 11. Áp dụng vào TicketHub
```

---

## 1. Bài toán: dữ liệu phải sống lâu hơn chương trình

### 1.1. Tình huống

Ở M0, mọi thứ nằm trong RAM: `Event` giữ `SeatMap`, các `Hold` nằm trong một `PriorityQueue`. Tắt CLI là mất hết. Với một bài tập DSA thì không sao. Với một hệ thống bán vé thì không chấp nhận được: Lan đã trả 1.000.000 VND cho hai ghế A1, A2 của Rock Night, và tấm vé đó phải còn **cả sau khi server khởi động lại**.

### 1.2. Cách ngây thơ: ghi tất cả ra một file JSON

DOC-03 (P1) làm đúng điều này cho CLI: `save data.json` và `load data.json`. Với một người dùng CLI thì ổn. Nhưng đem cách đó lên server M3, nơi hàng nghìn người cùng đặt vé, nó hỏng theo bốn cách:

| Vấn đề | Kịch bản cụ thể |
|---|---|
| **Ghi dở dang** | Đang ghi file thì mất điện. File chỉ có nửa đầu, JSON hỏng, **mọi** sự kiện đều mất, không chỉ thay đổi cuối. |
| **Ghi đè lẫn nhau** | Hai request cùng đọc file, mỗi bên sửa một ghế, cùng ghi lại. Bên ghi sau xóa mất thay đổi của bên ghi trước. |
| **Tốn kém** | Rock Night 2.000 ghế, 10 sự kiện đang bán. Mỗi lần một ghế đổi trạng thái lại phải ghi lại **toàn bộ** file. |
| **Khó hỏi** | "Khách `u1` đã đặt những vé nào, ở mọi sự kiện?" Phải đọc cả file vào bộ nhớ rồi tự duyệt. |

Một **hệ quản trị cơ sở dữ liệu** (DBMS, ví dụ PostgreSQL) giải quyết cả bốn: ghi theo kiểu tất cả hoặc không (transaction), điều phối nhiều người ghi cùng lúc, chỉ ghi phần thay đổi, và có ngôn ngữ truy vấn (SQL) cùng index để hỏi nhanh.

Nhưng database chỉ tốt khi **bạn thiết kế bảng đúng** và **dùng transaction đúng**. Thiết kế sai thì dữ liệu tự mâu thuẫn (một khách có hai tên). Dùng transaction sai thì vẫn bán trùng ghế, dù đã có database.

> 💬 **Nói thật:** M0 không cần database, và DOC-03 lưu JSON là đủ cho CLI. Ta học bây giờ vì (1) M3 bắt đầu bằng việc thiết kế bảng, sai từ đầu thì migration về sau rất đau, (2) ý tưởng ACID áp dụng được ngay cho DOC-03 (mục 11.1), và (3) đây là kiến thức nền của gần như mọi buổi phỏng vấn backend.

---

## 2. Mô hình quan hệ

### 2.1. Ví dụ đời thường: sổ sách có luật

Hình dung ban tổ chức Rock Night quản lý bằng một bộ sổ: một quyển ghi các **sự kiện**, một quyển ghi các **ghế**, một quyển ghi các **vé đã bán**. Mỗi quyển kẻ cột sẵn, mỗi dòng một mục. Khi ghi một vé, họ không chép lại tên sự kiện và giờ diễn, mà chỉ ghi **mã sự kiện**; ai cần thì tra sang quyển sự kiện.

Năm 1970, Edgar F. Codd (IBM) chính thức hóa cách tổ chức này thành **mô hình quan hệ** (relational model). Gần như mọi database bạn sẽ dùng (PostgreSQL, MySQL, SQL Server, Oracle) đều dựa trên nó.

### 2.2. Định nghĩa

| Thuật ngữ lý thuyết | Thuật ngữ SQL | Nghĩa | Ví dụ |
|---|---|---|---|
| Relation (quan hệ) | Table (bảng) | Một tập các bản ghi cùng cấu trúc | `seats` |
| Tuple | Row (hàng) | Một bản ghi | ghế A1 của Rock Night |
| Attribute (thuộc tính) | Column (cột) | Một thông tin, có tên và kiểu | `status` |
| Domain (miền giá trị) | Kiểu dữ liệu + ràng buộc | Tập giá trị hợp lệ của cột | `'AVAILABLE'`, `'HELD'`, `'BOOKED'` |
| Schema (lược đồ) | `CREATE TABLE ...` | Tên bảng, các cột và kiểu, các ràng buộc | |

**Chú ý chữ "quan hệ":** trong lý thuyết, "relation" là **chính cái bảng** (theo nghĩa toán học: một tập các bộ giá trị), không phải "mối quan hệ giữa hai bảng". Nhiều người nhầm điều này.

```
events
┌────┬──────────┬────────────┬────────────────────────┐
│ id │ venue_id │ name       │ starts_at              │
├────┼──────────┼────────────┼────────────────────────┤
│ 1  │ 1        │ Rock Night │ 2027-03-01 20:00 +07   │
│ 2  │ 1        │ Jazz Day   │ 2027-04-12 19:00 +07   │
└────┴──────────┴────────────┴────────────────────────┘

seats
┌────┬──────────┬──────┬───────────┐
│ id │ event_id │ code │ status    │
├────┼──────────┼──────┼───────────┤
│ 1  │ 1        │ A1   │ BOOKED    │   ← event_id = 1: ghế này thuộc Rock Night
│ 2  │ 1        │ A2   │ BOOKED    │
│ 3  │ 1        │ A3   │ AVAILABLE │
└────┴──────────┴──────┴───────────┘
```

Ba tính chất của một bảng quan hệ mà người mới hay vi phạm:

1. **Không có thứ tự hàng.** Không có "hàng thứ 3". Muốn thứ tự thì phải `ORDER BY`. Không có `ORDER BY` thì database được phép trả về theo bất kỳ thứ tự nào.
2. **Mỗi hàng phân biệt được với mọi hàng khác**, nhờ khóa (mục 3).
3. **Mỗi ô một giá trị nguyên tử** (không lưu danh sách trong một ô; đây là 1NF ở mục 5).

### 2.3. Khác gì với object trong Java?

Trong Java, `Event` **chứa** `SeatMap`, `SeatMap` **chứa** danh sách `Seat`: quan hệ bằng **tham chiếu** (con trỏ trong bộ nhớ). Trong database, không có con trỏ. Ghế "thuộc" sự kiện vì cột `seats.event_id` **chứa giá trị** bằng `events.id`. Quan hệ bằng **giá trị**.

Hệ quả: chiều của mũi tên bị **lật ngược**. Trong Java, sự kiện trỏ tới các ghế của nó. Trong database, mỗi ghế trỏ ngược về sự kiện của nó. Một cột không chứa được "danh sách các ghế", nhưng chứa được "một mã sự kiện".

Quy tắc ánh xạ từ domain M0 ([G0.03](03-value-object-entity.md)):

| Trong domain | Thành gì trong database | TicketHub |
|---|---|---|
| **Entity** (có danh tính) | Một **bảng**, có khóa chính | `Event` → `events`, `Seat` → `seats`, `Hold` → `holds`, `Booking` → `bookings`, `Ticket` → `tickets` |
| **Value object** đơn giản | Một hoặc vài **cột** trong bảng của entity chứa nó | `SeatCode` → cột `seats.code`; `Money` → hai cột `total_amount` + `currency` |
| **Tập hợp** con bên trong entity | Bảng con có **khóa ngoại** trỏ về cha | `SeatMap` (danh sách `Seat`) → các hàng `seats` có `event_id` |
| **Enum** | Cột văn bản kèm ràng buộc `CHECK` | `SeatStatus` → `seats.status` |
| ID là value object (`HoldId`, `BookingId`) | Kiểu của cột khóa | `holds.id UUID` |

---

## 3. Khóa

### 3.1. Vì sao cần khóa

Ví dụ đời thường: trong một lớp có hai bạn cùng tên "Nguyễn Văn An". Gọi "An lên bảng" thì không biết ai lên. Nhà trường cấp **mã số sinh viên** để phân biệt. Khóa là "mã số sinh viên" của mỗi hàng.

### 3.2. Các loại khóa

| Loại | Định nghĩa | Ví dụ trong `seats` |
|---|---|---|
| **Siêu khóa** (superkey) | Tập cột mà không có hai hàng nào trùng nhau | `(id)`, `(id, code)`, `(event_id, code)`, `(event_id, code, status)` |
| **Khóa ứng viên** (candidate key) | Siêu khóa **tối thiểu**: bỏ bớt cột nào là hết duy nhất | `(id)` và `(event_id, code)` |
| **Khóa chính** (primary key) | Khóa ứng viên được chọn làm định danh chính; `NOT NULL` + duy nhất | `id` |
| **Khóa thay thế** | Khóa ứng viên còn lại, khai báo bằng `UNIQUE` | `UNIQUE (event_id, code)` |
| **Khóa ngoại** (foreign key) | Cột trỏ tới khóa của bảng khác | `seats.event_id → events.id` |

Vì sao `(event_id, code, status)` là siêu khóa mà không phải khóa ứng viên? Vì bỏ `status` đi thì `(event_id, code)` **vẫn** duy nhất. Khóa ứng viên không được chứa cột thừa.

Vì sao `code` một mình không phải khóa? Vì ghế A1 của Rock Night và ghế A1 của Jazz Day là **hai ghế khác nhau** (glossary, mục "Ghế"). Đây là lý do `SeatCode` là value object, còn `Seat` là entity.

### 3.3. Khóa tự nhiên hay khóa nhân tạo?

- **Khóa tự nhiên** (natural key): có sẵn ý nghĩa nghiệp vụ. Ví dụ `(event_id, code)` cho ghế, `email` cho khách hàng.
- **Khóa nhân tạo** (surrogate key): một số hoặc UUID không mang nghĩa gì, chỉ để định danh. Ví dụ `seats.id`.

| | Khóa tự nhiên | Khóa nhân tạo |
|---|---|---|
| Có sẵn, không thêm cột | ✅ | ❌ thêm một cột |
| Khóa ngoại trỏ tới nó | Phải mang **đủ mọi cột** của khóa (`tickets` phải có cả `event_id` lẫn `seat_code`) | Một cột |
| Khi giá trị nghiệp vụ **đổi** | Phải sửa ở **mọi bảng** trỏ tới nó | Không ảnh hưởng gì |
| Tự chặn dữ liệu trùng | ✅ | ❌, phải thêm `UNIQUE` cho khóa tự nhiên |

Ví dụ khóa tự nhiên gây đau: lấy `email` làm khóa chính của `customers`. Lan đổi email từ `lan@example.com` sang `lan.nguyen@example.com`. Mọi booking, mọi hold, mọi vé của Lan đều đang trỏ bằng email cũ, nên phải sửa hết, trong một transaction, trên những bảng có thể hàng triệu dòng.

**Lựa chọn phổ biến (và cho TicketHub):** dùng **khóa nhân tạo** làm khóa chính, và **vẫn khai báo `UNIQUE`** trên khóa tự nhiên để database chặn trùng. Có cả hai lợi ích, đổi lại thêm một cột và một index.

### 3.4. Số tự tăng hay UUID?

| | `BIGINT GENERATED ALWAYS AS IDENTITY` | `UUID` |
|---|---|---|
| Kích thước | 8 byte | 16 byte |
| Ai sinh ra | Database, lúc `INSERT` | Ứng dụng tự sinh, **trước** khi ghi |
| Đoán được ID của người khác | Dễ: có `/bookings/1001` thì thử `/bookings/1002` | Gần như không |
| Thứ tự trong index | Tăng dần, chèn vào cuối index | UUID ngẫu nhiên (v4) chèn rải rác; UUID v7 có tiền tố thời gian nên gần như tăng dần (PostgreSQL 18 có hàm `uuidv7()`) |

Gợi ý cho TicketHub:
- `events`, `seats`: số tự tăng. Chúng do người tổ chức tạo, không lộ ra theo cách dễ dò.
- `holds`, `bookings`: UUID. Domain M0 đã có `HoldId`, `BookingId` dạng value object do ứng dụng tạo ra (class diagram, mục 3.5), và ID booking sẽ xuất hiện trong URL M3, không nên đoán được.

Một chi tiết hay làm người mới ngạc nhiên: số tự tăng **có lỗ hổng**. Một `INSERT` thất bại (vi phạm ràng buộc) hoặc bị rollback vẫn **tiêu mất** số nó đã lấy. Khi thử trên PostgreSQL với bảng 12 ghế (id 1–12), sau vài lần chèn ghế bị lỗi, thông báo lỗi của lần chèn thứ tư đã ghi `Failing row contains (15, 1, a5, AVAILABLE)`: số 13, 14, 15 bị tiêu mà không có ghế nào. Sau lần giết PostgreSQL ở mục 7.5, ghế hợp lệ chèn tiếp theo còn nhận `id = 34`, vì PostgreSQL ghi nhật ký cho bộ đếm theo lô và bỏ phần chưa dùng khi phục hồi. Đừng bao giờ dùng ID tự tăng để đếm số bản ghi hay làm số hóa đơn liên tục.

### 3.5. Khóa ngoại: database tự chặn dữ liệu mồ côi

Chạy thật trên PostgreSQL 17 (lược đồ đầy đủ ở mục 6):

```
tickethub=# INSERT INTO seats (event_id, code) VALUES (99, 'A1');
ERROR:  insert or update on table "seats" violates foreign key constraint "seats_event_id_fkey"
DETAIL:  Key (event_id)=(99) is not present in table "events".

tickethub=# DELETE FROM events WHERE id = 1;
ERROR:  update or delete on table "events" violates foreign key constraint "seats_event_id_fkey" on table "seats"
DETAIL:  Key (id)=(1) is still referenced from table "seats".
```

Không thể có ghế thuộc một sự kiện không tồn tại, và không thể xóa một sự kiện còn ghế. Mặc định là **từ chối** (`NO ACTION`). Có thể khai báo `ON DELETE CASCADE` (xóa cha thì xóa luôn con), nhưng **đừng dùng cho dữ liệu tiền bạc**: một lệnh xóa sự kiện nhầm sẽ cuốn theo mọi booking và vé. Với booking, dùng trạng thái `CANCELLED` thay vì xóa.

> ✅ **Tự kiểm tra 3:** Bảng `tickets(code, booking_id, seat_id, price_amount)`, trong đó mỗi vé có mã duy nhất, và một booking không chứa hai vé cho cùng một ghế. (a) Liệt kê các khóa ứng viên. (b) `(code, seat_id)` là gì?
> <details><summary>Đáp án</summary>(a) <code>(code)</code> và <code>(booking_id, seat_id)</code>. (b) Là siêu khóa nhưng không phải khóa ứng viên, vì bỏ <code>seat_id</code> đi thì <code>code</code> vẫn duy nhất.</details>

---

## 4. Quan hệ giữa các bảng

| Kiểu | Ví dụ TicketHub | Cách lưu |
|---|---|---|
| **Một – nhiều** | Một sự kiện có nhiều ghế; một booking có nhiều vé | Khóa ngoại đặt ở bên **"nhiều"**: `seats.event_id`, `tickets.booking_id` |
| **Nhiều – một** | Nhiều sự kiện diễn ra ở một địa điểm | Như trên, nhìn từ phía kia: `events.venue_id` |
| **Nhiều – nhiều** | Một lượt giữ có nhiều ghế; một ghế qua nhiều lượt giữ theo thời gian (lượt trước hết hạn, người sau giữ lại) | **Bảng trung gian** `hold_seats(hold_id, seat_id)` |
| **Một – một** | Một lượt giữ sinh ra **tối đa một** booking | Khóa ngoại kèm `UNIQUE`: `bookings.hold_id UNIQUE` |

Vì sao nhiều–nhiều cần bảng trung gian? Thử cách ngây thơ: thêm cột `hold_id` vào `seats`. Một ghế chỉ ghi được **một** lượt giữ, nên mất lịch sử "ghế A1 từng được u1 giữ rồi hết hạn, sau đó u2 giữ". Thử ngược lại: thêm cột `seat_ids` vào `holds`, ta lại lưu danh sách trong một ô (vi phạm 1NF, mục 5). Bảng trung gian là cách duy nhất giữ đúng cả hai chiều.

Sơ đồ quan hệ thực thể (ERD) cho phần cốt lõi (cách vẽ chuẩn ở [G3.06](../gd3-thiet-ke/06-uml-c4-erd.md)):

```
venues    1 ──── *    events                              (events.venue_id)
events    1 ──── *    seats                               (seats.event_id)
events    1 ──── *    holds                               (holds.event_id)
holds     1 ──── *    hold_seats   * ──── 1   seats       (nhiều–nhiều: holds ↔ seats)
holds     1 ──── 0..1 bookings                            (bookings.hold_id UNIQUE)
bookings  1 ──── *    tickets      * ──── 1   seats       (tickets.booking_id, tickets.seat_id)
customers 1 ──── *    holds, bookings                     (customer_id)
```

Đọc dòng thứ tư: một lượt giữ có nhiều dòng trong `hold_seats`, mỗi dòng trỏ tới đúng một ghế; một ghế xuất hiện trong nhiều dòng `hold_seats` (của các lượt giữ khác nhau theo thời gian).

---

## 5. Chuẩn hóa: mỗi sự thật chỉ ghi ở một chỗ

### 5.1. Bảng lộn xộn

Trước khi có TicketHub, ban tổ chức theo dõi đặt vé bằng một sheet Excel:

| booking_id | customer_email | customer_name | event_id | event_name | starts_at | seats | price_per_seat |
|---|---|---|---|---|---|---|---|
| B1 | lan@example.com | Lan | E1 | Rock Night | 2027-03-01 20:00 | A1, A2 | 500000 |
| B2 | minh@example.com | Minh | E1 | Rock Night | 2027-03-01 20:00 | C5 | 300000 |
| B3 | lan@example.com | **Lan Nguyễn** | E2 | Jazz Day | 2027-04-12 19:00 | A1 | 400000 |

Nhìn có vẻ gọn. Giờ thử dùng nó:

**Hỏi "ai đã đặt ghế A1 của Rock Night?"** Câu `SELECT booking_id FROM sheet WHERE seats LIKE '%A1%'` chạy thật trả về **B1 và B3**. B3 là ghế A1 của *Jazz Day*. Và nếu có ai đặt A10, A11 thì cũng lọt vào. Database không thể đặt index hay ràng buộc lên "một phần của một chuỗi".

**Ba bất thường** (anomaly) kinh điển:

| Bất thường | Kịch bản | Hậu quả |
|---|---|---|
| **Khi cập nhật** | Lan đổi tên thành "Lan Nguyễn". Người nhập sửa ở dòng B3, quên dòng B1 | Bây giờ Lan có hai tên. Gửi email xác nhận vé thì dùng tên nào? |
| **Khi chèn** | Ban tổ chức muốn tạo sự kiện "Pop Fest" để mở bán tuần sau | Không chèn được: mỗi dòng là một booking, chưa có booking nào thì không có chỗ ghi sự kiện |
| **Khi xóa** | Minh hủy B2 nên xóa dòng B2 | Mất luôn thông tin "Minh, minh@example.com" |

Gốc rễ chung: **một sự thật được ghi ở nhiều chỗ** (tên Lan ghi 2 lần, thông tin Rock Night ghi 2 lần), và **nhiều sự thật khác nhau bị buộc vào một dòng** (sự kiện chỉ tồn tại khi có booking). Chuẩn hóa là quy trình gỡ hai thứ này ra, có phương pháp.

### 5.2. Công cụ: phụ thuộc hàm

**Ví dụ đời thường:** biết số căn cước công dân thì biết chắc họ tên, ngày sinh. Ngược lại, biết họ tên "Nguyễn Văn An" thì **không** biết chắc số căn cước (có hàng nghìn người trùng tên).

**Định nghĩa:** `X → Y` (đọc là "X xác định Y", hay Y **phụ thuộc hàm** vào X) nghĩa là: hai hàng bất kỳ có cùng giá trị X thì **bắt buộc** có cùng giá trị Y.

Phụ thuộc hàm đến từ **luật nghiệp vụ**, không phải từ việc nhìn dữ liệu mẫu. Ba dòng ở trên tình cờ có mỗi `price_per_seat` khác nhau, nhưng không có luật nào nói giá xác định booking.

Phụ thuộc hàm của sheet (giả sử mỗi khách có một email duy nhất, và giá được chốt cho từng ghế lúc đặt):

```
booking_id            → customer_email, event_id     (một booking của một khách, cho một sự kiện)
customer_email        → customer_name                (một email là một khách)
event_id              → event_name, starts_at        (một mã sự kiện là một buổi diễn)
(booking_id, seat)    → price                        (giá chốt cho từng ghế trong booking)
```

### 5.3. 1NF: mỗi ô một giá trị

**Luật:** mọi ô chứa **một giá trị nguyên tử**; không có danh sách, không có nhóm lặp lại (kiểu cột `seat1`, `seat2`, `seat3`).

Sheet vi phạm ở cột `seats` (`"A1, A2"`). Sửa: **mỗi ghế một dòng**. Khóa chính bây giờ là `(booking_id, seat_code)`, vì một booking có nhiều dòng.

| **booking_id** | **seat_code** | customer_email | customer_name | event_id | event_name | starts_at | price |
|---|---|---|---|---|---|---|---|
| B1 | A1 | lan@example.com | Lan | E1 | Rock Night | 2027-03-01 20:00 | 500000 |
| B1 | A2 | lan@example.com | Lan | E1 | Rock Night | 2027-03-01 20:00 | 500000 |
| B2 | C5 | minh@example.com | Minh | E1 | Rock Night | 2027-03-01 20:00 | 300000 |
| B3 | A1 | lan@example.com | Lan Nguyễn | E2 | Jazz Day | 2027-04-12 19:00 | 400000 |

(Bảng này được tạo thật trên PostgreSQL bằng `unnest(string_to_array(seats, ','))`, xem bài tập 10.3.)

**Được gì:** tìm "ai đặt A1" bây giờ là `WHERE seat_code = 'A1'`, đúng tuyệt đối, đặt index được.
**Còn gì:** dư thừa tệ hơn! Thông tin của Lan và Rock Night giờ lặp ở nhiều dòng hơn trước.

### 5.4. 2NF: phụ thuộc vào **toàn bộ** khóa

**Luật:** đã đạt 1NF, và mọi cột không thuộc khóa phải phụ thuộc vào **toàn bộ** khóa chính, không phải chỉ **một phần** của nó. (Luật này chỉ có thể bị vi phạm khi khóa chính có từ hai cột trở lên.)

Khóa là `(booking_id, seat_code)`. Đi qua từng cột không thuộc khóa:

| Cột | Phụ thuộc vào | Toàn bộ khóa? |
|---|---|---|
| `price` | `(booking_id, seat_code)` | ✅ |
| `customer_email` | chỉ `booking_id` | ❌ một phần |
| `customer_name` | chỉ `booking_id` (qua email) | ❌ một phần |
| `event_id`, `event_name`, `starts_at` | chỉ `booking_id` | ❌ một phần |

Biết `booking_id` là đủ biết khách và sự kiện, không cần `seat_code`. Đó là lý do chúng bị **chép lại** ở mỗi dòng ghế của cùng booking. Sửa: tách những cột chỉ phụ thuộc `booking_id` ra một bảng có khóa là `booking_id`.

Bảng `bookings` (khóa `booking_id`):

| **booking_id** | customer_email | customer_name | event_id | event_name | starts_at |
|---|---|---|---|---|---|
| B1 | lan@example.com | Lan | E1 | Rock Night | 2027-03-01 20:00 |
| B2 | minh@example.com | Minh | E1 | Rock Night | 2027-03-01 20:00 |
| B3 | lan@example.com | Lan Nguyễn | E2 | Jazz Day | 2027-04-12 19:00 |

Bảng `booking_lines` (khóa `(booking_id, seat_code)`; ở lược đồ thật, đây sẽ là bảng `tickets`):

| **booking_id** | **seat_code** | price |
|---|---|---|
| B1 | A1 | 500000 |
| B1 | A2 | 500000 |
| B2 | C5 | 300000 |
| B3 | A1 | 400000 |

**Được gì:** thông tin của một booking chỉ còn một dòng. Thêm ghế vào booking không chép lại tên khách.
**Còn gì:** tên Lan vẫn ghi ở 2 dòng (B1, B3), thông tin Rock Night vẫn ghi ở 2 dòng (B1, B2). Bất thường khi cập nhật, chèn, xóa vẫn còn nguyên.

### 5.5. 3NF: không phụ thuộc qua trung gian

**Luật:** đã đạt 2NF, và không cột không-khóa nào phụ thuộc vào **một cột không-khóa khác**. Phụ thuộc kiểu `A → B → C` (C phụ thuộc A chỉ vì đi qua B) gọi là **phụ thuộc bắc cầu** (transitive dependency).

Trong `bookings`:

```
booking_id → customer_email → customer_name          (tên phụ thuộc email, không phụ thuộc trực tiếp booking)
booking_id → event_id       → event_name, starts_at  (tên và giờ diễn phụ thuộc sự kiện)
```

Sửa: mỗi "sự thật trung gian" có bảng riêng, bảng cũ chỉ giữ lại **khóa ngoại**.

`customers` (khóa `email`):

| **email** | name |
|---|---|
| lan@example.com | **??** |
| minh@example.com | Minh |

`events` (khóa `event_id`):

| **event_id** | event_name | starts_at |
|---|---|---|
| E1 | Rock Night | 2027-03-01 20:00 |
| E2 | Jazz Day | 2027-04-12 19:00 |

`bookings` (khóa `booking_id`; hai cột còn lại là khóa ngoại):

| **booking_id** | customer_email | event_id |
|---|---|---|
| B1 | lan@example.com | E1 |
| B2 | minh@example.com | E1 |
| B3 | lan@example.com | E2 |

`booking_lines`: giữ nguyên như mục 5.4.

Để ý ô `??`. Khi tạo bảng `customers` với `email` là khóa chính và chép dữ liệu sang, PostgreSQL từ chối:

```
ERROR:  duplicate key value violates unique constraint "customers_pkey"
DETAIL:  Key (email)=(lan@example.com) already exists.
```

Đây không phải lỗi của chuẩn hóa. Đây là chuẩn hóa **bắt quả tang** một mâu thuẫn đã nằm sẵn trong sheet: cùng một khách mà có hai tên. Bảng cũ cho phép mâu thuẫn tồn tại âm thầm; bảng mới buộc bạn phải **quyết định** tên đúng là gì (hỏi Lan) rồi mới đi tiếp. Đây là giá trị lớn nhất của một lược đồ tốt.

### 5.6. Kiểm tra lại: bất thường đã biến mất chưa?

| Bất thường | Trước | Sau 3NF |
|---|---|---|
| Cập nhật tên Lan | Sửa nhiều dòng, dễ sót | Sửa **một** dòng trong `customers` |
| Tạo sự kiện chưa có ai đặt | Không có chỗ ghi | Chèn một dòng vào `events` |
| Xóa booking cuối của Minh | Mất thông tin Minh | Xóa ở `bookings`/`booking_lines`; `customers` còn nguyên |
| Tìm ai đặt A1 của Rock Night | `LIKE '%A1%'`, sai | `booking_lines JOIN bookings ... WHERE seat_code = 'A1' AND event_id = 'E1'`, chạy thật trả đúng **B1** |

**Có mất thông tin không?** Không. Ghép lại bằng `JOIN` cho ra đúng sheet ban đầu (đã thử):

```sql
SELECT b.booking_id, c.email, c.name, e.event_name,
       string_agg(l.seat_code, ', ' ORDER BY l.seat_code) AS seats
FROM bookings b
JOIN customers c     ON c.email = b.customer_email
JOIN events e        ON e.event_id = b.event_id
JOIN booking_lines l ON l.booking_id = b.booking_id
GROUP BY b.booking_id, c.email, c.name, e.event_name
ORDER BY b.booking_id;
```

Một phép tách mà ghép lại được đúng như cũ gọi là **tách không mất mát** (lossless decomposition). Điều kiện đủ: cột dùng để ghép (`email`, `event_id`, `booking_id`) là **khóa** của ít nhất một trong hai bảng được ghép.

### 5.7. Câu thần chú, và các dạng chuẩn cao hơn

Câu dễ nhớ (dịch từ tiếng Anh, khá nổi tiếng): mọi cột không-khóa phải phụ thuộc vào **khóa** (1NF), **toàn bộ khóa** (2NF), và **không gì khác ngoài khóa** (3NF).

Còn các dạng chuẩn cao hơn: **BCNF** (Boyce–Codd) chặt hơn 3NF một chút, yêu cầu **mọi** phụ thuộc hàm `X → Y` có X là siêu khóa, kể cả khi Y là một phần của khóa. 4NF, 5NF xử lý những trường hợp hiếm hơn. Với hầu hết lược đồ ứng dụng, đạt 3NF (và thường tự động đạt luôn BCNF) là đủ.

### 5.8. Phi chuẩn hóa: cố ý lặp lại, có lý do

Chuẩn hóa tối ưu cho **ghi đúng**. Đôi khi bạn cố ý lặp dữ liệu để **đọc nhanh** hoặc để **ghi lại lịch sử**. Đó là phi chuẩn hóa (denormalization). Hai ví dụ ngay trong TicketHub:

**Ví dụ 1: `bookings.total_amount`.** Tổng tiền tính được bằng `SUM(tickets.price_amount)`, nên lưu nó là lặp lại. Vẫn nên lưu, vì:
- Nó là **số tiền thực sự đã thu** lúc xác nhận (glossary: "tính tại thời điểm xác nhận"). Đó là một sự thật có giá trị pháp lý, không nên phụ thuộc vào việc cộng lại.
- Trang "Vé của tôi" đọc nó liên tục.

Giá phải trả: `total_amount` và các `tickets` phải được ghi **trong cùng một transaction**, và cần một test kiểm tra chúng khớp nhau. Database không tự bảo đảm điều này.

**Ví dụ 2: `seats.status`.** Về lý thuyết, trạng thái ghế **suy ra được**: ghế là `BOOKED` nếu có vé hợp lệ trỏ tới nó, là `HELD` nếu nằm trong một lượt giữ `ACTIVE` chưa hết hạn, còn lại là `AVAILABLE`. Lưu thêm cột `status` là lặp lại. Vẫn nên lưu, vì:
- Vẽ sơ đồ 2.000 ghế chỉ cần đọc một bảng, không phải ghép ba bảng.
- Quan trọng hơn: nó cho một **hàng duy nhất để tranh giành**. Câu `UPDATE seats SET status = 'HELD' WHERE id = ? AND status = 'AVAILABLE'` là cách chống bán trùng gọn nhất (mục 7.4).

Giá phải trả: mọi thao tác đổi trạng thái ghế phải sửa `seats.status` **cùng lúc** với `holds`/`bookings`. Quên một chỗ là dữ liệu tự mâu thuẫn. Đây chính là chỗ chữ **A** trong ACID phải ra tay.

**Quy tắc:** chuẩn hóa trước, phi chuẩn hóa sau **khi có lý do đo được hoặc nêu được**, và ghi lý do đó vào ADR hoặc comment cạnh cột.

> ✅ **Tự kiểm tra 5:** Bảng `hold_seats_v2(hold_id, seat_id, customer_id, expires_at)` có khóa `(hold_id, seat_id)`. Nó đạt dạng chuẩn nào? Sửa thế nào?
> <details><summary>Đáp án</summary>Đạt 1NF nhưng không đạt 2NF: <code>customer_id</code> và <code>expires_at</code> chỉ phụ thuộc <code>hold_id</code> (một phần của khóa). Một lượt giữ 3 ghế sẽ chép <code>expires_at</code> 3 lần, và có thể bị sửa lệch nhau. Sửa: tách thành <code>holds(id, customer_id, expires_at, ...)</code> và <code>hold_seats(hold_id, seat_id)</code>, đúng như lược đồ ở mục 6.</details>

---

## 6. Lược đồ TicketHub (bản nháp cho M3)

### 6.1. Lược đồ

Toàn bộ lược đồ dưới đây đã được tạo và thử trên PostgreSQL 17. Nó dùng để học; bản chính thức sẽ được viết dưới dạng migration ở M3 ([G4.08](../gd4-backend/08-migration.md)).

```sql
CREATE TABLE venues (
  id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name           TEXT NOT NULL,
  rows           INT  NOT NULL CHECK (rows BETWEEN 1 AND 26),
  seats_per_row  INT  NOT NULL CHECK (seats_per_row BETWEEN 1 AND 99)
);

CREATE TABLE events (
  id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  venue_id   BIGINT      NOT NULL REFERENCES venues (id),
  name       TEXT        NOT NULL,
  starts_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE seats (
  id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id  BIGINT     NOT NULL REFERENCES events (id),
  code      VARCHAR(3) NOT NULL CHECK (code ~ '^[A-Z][1-9][0-9]?$'),
  status    TEXT       NOT NULL DEFAULT 'AVAILABLE'
                       CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
  UNIQUE (event_id, code)
);

CREATE TABLE customers (
  id     TEXT PRIMARY KEY,
  email  TEXT UNIQUE,
  name   TEXT
);

CREATE TABLE holds (
  id           UUID        PRIMARY KEY,
  event_id     BIGINT      NOT NULL REFERENCES events (id),
  customer_id  TEXT        NOT NULL REFERENCES customers (id),
  expires_at   TIMESTAMPTZ NOT NULL,
  status       TEXT        NOT NULL DEFAULT 'ACTIVE'
                           CHECK (status IN ('ACTIVE', 'CONFIRMED', 'EXPIRED'))
);

CREATE TABLE hold_seats (
  hold_id  UUID   NOT NULL REFERENCES holds (id),
  seat_id  BIGINT NOT NULL REFERENCES seats (id),
  PRIMARY KEY (hold_id, seat_id)
);

CREATE TABLE bookings (
  id            UUID          PRIMARY KEY,
  event_id      BIGINT        NOT NULL REFERENCES events (id),
  customer_id   TEXT          NOT NULL REFERENCES customers (id),
  hold_id       UUID          NOT NULL UNIQUE REFERENCES holds (id),
  total_amount  NUMERIC(14,2) NOT NULL CHECK (total_amount >= 0),
  currency      CHAR(3)       NOT NULL,
  status        TEXT          NOT NULL DEFAULT 'CONFIRMED'
                              CHECK (status IN ('CONFIRMED', 'CANCELLED')),
  confirmed_at  TIMESTAMPTZ   NOT NULL
);

CREATE TABLE tickets (
  code          TEXT          PRIMARY KEY,
  booking_id    UUID          NOT NULL REFERENCES bookings (id),
  seat_id       BIGINT        NOT NULL REFERENCES seats (id),
  price_amount  NUMERIC(14,2) NOT NULL CHECK (price_amount >= 0),
  UNIQUE (booking_id, seat_id)
);
```

Dữ liệu mẫu dùng trong cả bài (Rock Night, lưới 3 hàng × 4 ghế, hai khách `u1`, `u2`):

```sql
INSERT INTO venues (name, rows, seats_per_row) VALUES ('Nhà hát Hòa Bình', 3, 4);
INSERT INTO events (venue_id, name, starts_at) VALUES (1, 'Rock Night', '2027-03-01 20:00+07');
INSERT INTO seats (event_id, code)
SELECT 1, r || n FROM unnest(ARRAY['A', 'B', 'C']) AS r, generate_series(1, 4) AS n;
INSERT INTO customers (id, email, name)
VALUES ('u1', 'lan@example.com', 'Lan'), ('u2', 'minh@example.com', 'Minh');
```

### 6.2. Luật nghiệp vụ nào được database bảo vệ?

| Luật (glossary, backlog) | Ràng buộc | Lỗi thật khi vi phạm |
|---|---|---|
| Ghế thuộc một sự kiện có thật | `seats.event_id REFERENCES events` | `violates foreign key constraint "seats_event_id_fkey"` |
| Một sự kiện không có hai ghế A1 | `UNIQUE (event_id, code)` | `duplicate key value violates unique constraint "seats_event_id_code_key"` |
| Trạng thái ghế chỉ là 3 giá trị | `CHECK (status IN (...))` | `violates check constraint "seats_status_check"` |
| Mã ghế là `A`–`Z` và `1`–`99` (`SeatCode`) | `CHECK (code ~ '^[A-Z][1-9][0-9]?$')` | `violates check constraint "seats_code_check"` (thử với `'a5'`) |
| Tiền không âm (`Money`) | `CHECK (total_amount >= 0)` | `violates check constraint "bookings_total_amount_check"` |
| **SEAT-04: xác nhận hai lần không tạo hai booking** | `bookings.hold_id UNIQUE` | `duplicate key value violates unique constraint "bookings_hold_id_key"` |

Dòng cuối đáng chú ý: tính idempotent của SEAT-04 được bảo vệ **ở hai lớp**. Code kiểm tra `hold.status`, và database chặn bằng `UNIQUE`. Nếu code có bug, hoặc hai request xác nhận chạy song song đều vượt qua bước kiểm tra trong code, database vẫn chỉ cho **một** booking. (Muốn lần gọi thứ hai không báo lỗi mà lặng lẽ bỏ qua, PostgreSQL có `INSERT ... ON CONFLICT (hold_id) DO NOTHING`.)

**Nguyên tắc: kiểm tra ở code VÀ ràng buộc ở database.** Code cho thông báo lỗi thân thiện ("Ghế A1 không còn trống"). Ràng buộc là **lớp bảo vệ cuối cùng**, đúng cả khi code có bug, khi có hai bản app cùng ghi, khi ai đó sửa tay bằng SQL.

### 6.3. Những luật database **không** bảo vệ (với lược đồ này)

Nói thật về giới hạn:

| Luật | Vì sao lược đồ chưa chặn | Ai bảo vệ |
|---|---|---|
| Giữ nhiều ghế là **tất cả hoặc không** | Là luật về **một nhóm thao tác**, không phải về một hàng | Transaction (mục 7.2) |
| Chỉ xác nhận lượt giữ **còn hạn** | Phụ thuộc thời điểm hiện tại, `CHECK` không được dùng `now()` | Code, trong transaction |
| Một ghế không nằm trong hai lượt giữ `ACTIVE` cùng lúc | `hold_seats` không có cột trạng thái | `UPDATE ... WHERE status = 'AVAILABLE'` (mục 7.4) |
| Vé phải trỏ tới ghế **cùng sự kiện** với booking | Khóa ngoại thường chỉ kiểm tra từng cột riêng | Code; hoặc kỹ thuật khóa ngoại nhiều cột (bên dưới) |

Kỹ thuật nâng cao cho dòng cuối (đã thử, chạy đúng): cho `tickets` mang thêm `event_id`, rồi khai báo **khóa ngoại nhiều cột** `FOREIGN KEY (booking_id, event_id) REFERENCES bookings (id, event_id)` (cần `UNIQUE (id, event_id)` trên `bookings`) và `FOREIGN KEY (event_id, seat_code) REFERENCES seats (event_id, code)`. Khi đó vé của booking Rock Night trỏ sang ghế Jazz Day sẽ bị từ chối. Đổi lại lược đồ phức tạp hơn. Ở M3, đây là một lựa chọn để cân nhắc, không bắt buộc.

### 6.4. Kiểu dữ liệu: ba chỗ hay chọn sai

- **Tiền: `NUMERIC`, không bao giờ `FLOAT`/`DOUBLE`.** Trong Java, `0.1 + 0.2` in ra `0.30000000000000004` (đã chạy). Lý do là số thực nhị phân không biểu diễn chính xác được 0,1. `NUMERIC(14,2)` lưu số thập phân chính xác, tương ứng `BigDecimal` của `Money`. Chọn 2 chữ số thập phân để chứa được cả USD; với VND, `Money` tự chuẩn hóa lại khi đọc (`500000.00` về `500000`, đã thử với `setScale(0, RoundingMode.UNNECESSARY)`).
- **Thời điểm: `TIMESTAMPTZ`**, tương ứng `Instant`. PostgreSQL lưu nó dưới dạng UTC. Kiểu `TIMESTAMP` (không có `TZ`) không biết múi giờ, nên "20:00" là 20:00 ở đâu thì không ai biết.
- **Trạng thái: `TEXT` + `CHECK`** (hoặc kiểu `ENUM` của PostgreSQL). Không lưu số `0, 1, 2`: đọc dữ liệu trong database sẽ không ai hiểu, và thêm trạng thái mới vào giữa là lệch hết.

---

## 7. Transaction và ACID

### 7.1. Vấn đề: một nghiệp vụ, nhiều câu lệnh

Xác nhận lượt giữ của Lan (A1, A2) gồm **bốn** lần ghi:

```sql
UPDATE seats    SET status = 'BOOKED'   WHERE ... ghế của lượt giữ ... AND status = 'HELD';   -- ①
INSERT INTO bookings (...) VALUES (...);                                                    -- ②
INSERT INTO tickets  (...) VALUES (...), (...);                                             -- ③
UPDATE holds    SET status = 'CONFIRMED' WHERE id = ... AND status = 'ACTIVE';              -- ④
```

Ví dụ đời thường: mua vé ở quầy. Bạn đưa tiền, nhân viên đưa vé. Hai việc đó phải **cùng xảy ra**. Bạn đưa tiền xong mà nhân viên bị gọi đi mất, bạn không có vé; nhân viên đưa vé mà bạn chưa trả tiền, rạp mất tiền.

**Transaction** (giao dịch) là một nhóm thao tác mà database đối xử như **một đơn vị**:

```sql
BEGIN;
  ... ① ② ③ ④ ...
COMMIT;     -- chốt tất cả
-- hoặc ROLLBACK; để hủy tất cả
```

Bốn tính chất database bảo đảm cho transaction được gọi tắt là **ACID**. Mỗi chữ chống lại một kiểu hỏng khác nhau. Ta đi từng chữ, mỗi chữ bằng một kịch bản đặt vé hỏng.

### 7.2. A — Atomicity (nguyên tử): tất cả hoặc không gì cả

**Kịch bản hỏng:** câu ① chạy xong (A1, A2 thành `BOOKED`), rồi câu ② lỗi. Có thể do bug tính tổng tiền ra số âm, có thể do server sập. Kết quả: hai ghế **đã bán** nhưng **không có booking nào**. Không ai vào được hai ghế đó, cũng không ai được hoàn tiền. "Ghế ma".

Chạy thật trên PostgreSQL. **Không có transaction** (mỗi câu lệnh tự commit ngay):

```
tickethub=# UPDATE seats SET status = 'BOOKED' WHERE id IN (...) AND status = 'HELD';
UPDATE 2
tickethub=# INSERT INTO bookings (..., total_amount, ...) VALUES (..., -1000000, ...);
ERROR:  new row for relation "bookings" violates check constraint "bookings_total_amount_check"
tickethub=# SELECT code, status FROM seats WHERE code IN ('A1', 'A2');
 code | status
------+--------
 A1   | BOOKED      ← ghế ma: đã BOOKED
 A2   | BOOKED
tickethub=# SELECT count(*) FROM bookings;
 count
-------
     0              ← nhưng không có booking
```

**Có transaction:**

```
tickethub=# BEGIN;
tickethub=*# UPDATE seats SET status = 'BOOKED' WHERE id IN (...) AND status = 'HELD';
UPDATE 2
tickethub=*# INSERT INTO bookings (..., total_amount, ...) VALUES (..., -1000000, ...);
ERROR:  new row for relation "bookings" violates check constraint "bookings_total_amount_check"
tickethub=!# UPDATE holds SET status = 'CONFIRMED' WHERE id = ...;
ERROR:  current transaction is aborted, commands ignored until end of transaction block
tickethub=!# COMMIT;
ROLLBACK                       ← COMMIT một transaction đã hỏng thì PostgreSQL rollback
tickethub=# SELECT code, status FROM seats WHERE code IN ('A1', 'A2');
 code | status
------+--------
 A1   | HELD        ← như chưa có gì xảy ra
 A2   | HELD
```

Ba điều đáng thấy:
1. Sau lỗi đầu tiên, PostgreSQL **khóa cứng** transaction (dấu nhắc đổi thành `=!#`): mọi lệnh tiếp theo bị từ chối cho tới khi kết thúc. Nó không cho bạn "lỡ tay" commit một nửa.
2. `COMMIT` trên một transaction đã hỏng trả về `ROLLBACK`.
3. Câu ① đã chạy thật (`UPDATE 2`), nhưng không ai khác nhìn thấy kết quả của nó, và nó bị hủy hoàn toàn.

Trong Java, với JDBC thuần (ở M3, Spring làm hộ bằng `@Transactional`, [G4.03](../gd4-backend/03-spring-boot.md)):

```java
conn.setAutoCommit(false);       // tắt chế độ "mỗi câu tự commit"
try {
  // ① ② ③ ④
  conn.commit();
} catch (SQLException e) {
  conn.rollback();               // hủy MỌI thay đổi từ đầu transaction
  throw e;
}
```

(Trích đoạn; chương trình chạy được đầy đủ ở bài tập 10.5.)

**Chú ý:** "nguyên tử" ở đây **không** có nghĩa là "không ai chen vào giữa" như `AtomicInteger` ở [G0.15](15-concurrency.md). Nghĩa của nó là **không chia nhỏ được khi hỏng**: hoặc tất cả có hiệu lực, hoặc không gì cả. Chuyện chen ngang là của chữ I.

### 7.3. C — Consistency (nhất quán): đi từ trạng thái đúng sang trạng thái đúng

**Kịch bản hỏng:** bug trong `PricingPolicy` tính tổng tiền ra `-1.000.000`. Hoặc code xác nhận một lượt giữ hai lần, tạo hai booking cho cùng hai ghế. Hoặc ai đó xóa một sự kiện còn vé.

**Ý nghĩa:** trước transaction, dữ liệu thỏa mọi **bất biến** (invariant); sau transaction cũng vậy. Transaction nào làm vỡ bất biến thì bị từ chối cả cụm (nhờ chữ A).

Database chỉ bảo vệ được những bất biến **bạn khai báo** cho nó: khóa ngoại, `UNIQUE`, `CHECK`, `NOT NULL` (bảng ở mục 6.2). Những bất biến chỉ nằm trong đầu bạn, ví dụ "tổng tiền booking bằng tổng giá các vé" hay "mỗi khách giữ tối đa 4 ghế mỗi sự kiện", thì database không biết.

Vì vậy nhiều người (ví dụ Martin Kleppmann trong *Designing Data-Intensive Applications*) nhận xét rằng chữ C hơi khác ba chữ còn lại: A, I, D là việc của **database**, còn C là việc của **ứng dụng**, database chỉ cung cấp công cụ (A, I, D và ràng buộc) để bạn giữ nó.

### 7.4. I — Isolation (cô lập): chạy cùng lúc mà như chạy lần lượt

**Kịch bản hỏng:** 20:00:00, Lan và Minh cùng bấm giữ ghế B1. Code của mỗi request làm theo kiểu "kiểm tra rồi hành động" (check-then-act, đúng mẫu lỗi ở [G0.15](15-concurrency.md)): đọc trạng thái, thấy `AVAILABLE`, thì giữ.

Chạy thật với hai kết nối tới PostgreSQL, mức cô lập mặc định (Read Committed):

| Thời điểm | Phiên của Lan | Phiên của Minh |
|---|---|---|
| t1 | `BEGIN;` `SELECT status ... B1` → `AVAILABLE` | |
| t2 | | `BEGIN;` `SELECT status ... B1` → `AVAILABLE` |
| t3 | `UPDATE seats SET status='HELD' WHERE code='B1'`; tạo hold cho Lan; `COMMIT` | |
| t4 | | `UPDATE seats SET status='HELD' WHERE code='B1'`; tạo hold cho Minh; `COMMIT` |
| Kết quả | **Hai lượt giữ `ACTIVE` cùng trỏ tới B1.** Cả hai đều nghĩ mình giữ được ghế. | |

Mỗi transaction đều "đúng" nếu chạy một mình. Ghép lại thì sai. **Isolation** là tính chất: các transaction chạy đồng thời phải cho kết quả như thể chúng chạy **lần lượt** (gọi là **serializable**, khả tuần tự).

Mức cô lập lý tưởng đó tốn hiệu năng, nên database cho chọn các **mức yếu hơn**, và **mặc định thường là mức yếu**: `SHOW default_transaction_isolation` trên PostgreSQL trả về `read committed`. Ở mức này, kịch bản trên **xảy ra thật**.

Cách sửa gọn nhất cho trường hợp này: **gộp kiểm tra và hành động vào một câu lệnh**:

```sql
UPDATE seats SET status = 'HELD'
WHERE event_id = 1 AND code = 'B2' AND status = 'AVAILABLE';
```

Chạy thật, hai phiên cùng gửi câu này:

| Thời điểm | Phiên của Lan | Phiên của Minh |
|---|---|---|
| t1 | `UPDATE ... AND status='AVAILABLE'` → `UPDATE 1` (giữ khóa hàng B2) | |
| t2 | | `UPDATE ... AND status='AVAILABLE'` → **đứng chờ** (sau 1 giây vẫn chưa xong) |
| t3 | `COMMIT` | |
| t4 | | được chạy tiếp, **đọc lại** hàng B2 (giờ là `HELD`), điều kiện sai → `UPDATE 0` |

Ứng dụng nhìn số hàng bị ảnh hưởng: `1` là giữ được, `0` là ném `SeatNotAvailableException`. Database đã làm thay bạn phần "khóa" mà ở M0 bạn phải tự làm bằng `ReentrantLock` (CONC-02). Các cách khác (khóa bi quan `SELECT ... FOR UPDATE`, khóa lạc quan bằng cột `version` như CONC-03) học ở [G4.07](../gd4-backend/07-locking-db.md).

### 7.5. D — Durability (bền vững): đã commit thì không mất

**Kịch bản hỏng:** app báo cho Lan "Đặt vé thành công, mã vé T-A1", Lan chụp màn hình. Một giây sau, server mất điện. Khởi động lại, booking của Lan **không còn**. Đến ngày diễn, Lan cầm ảnh chụp màn hình mà không có vé trong hệ thống.

**Ý nghĩa:** khi `COMMIT` đã trả về thành công, dữ liệu phải **sống sót** qua sự cố phần mềm và mất điện.

**PostgreSQL làm thế nào: ghi nhật ký trước (WAL, write-ahead log).** Ví dụ đời thường: thủ kho ghi vào **sổ nhật ký** "14:05 xuất 2 thùng cho cửa hàng X" **trước**, rồi mới đi sắp xếp lại kho. Nếu đang sắp xếp mà bị gọi đi, quay lại chỉ cần đọc sổ là biết phải làm tiếp những gì.

1. Mọi thay đổi được ghi vào **WAL** (một file chỉ ghi nối vào cuối, rất nhanh).
2. Lúc `COMMIT`, PostgreSQL buộc WAL **xuống đĩa thật** (`fsync`), rồi mới trả lời "thành công".
3. Các trang dữ liệu thật thì được ghi xuống đĩa **sau**, thong thả.
4. Sập máy: khi khởi động lại, PostgreSQL **đọc lại WAL** từ điểm kiểm tra gần nhất và làm lại (redo) mọi thay đổi đã commit.

Chạy thật: commit booking của Lan, rồi **giết thẳng** tiến trình PostgreSQL (`docker kill`, không cho tắt êm), rồi khởi động lại. Log khởi động:

```
LOG:  database system was interrupted; last known up at 2026-12-02 02:09:29 UTC
LOG:  database system was not properly shut down; automatic recovery in progress
LOG:  redo starts at 0/1942CA0
LOG:  redo done at 0/19E6718 ...
LOG:  database system is ready to accept connections
```

Và booking của Lan vẫn còn. Dòng `redo starts ... redo done` chính là bước 4.

> 💬 **Nói thật:** `docker kill` chỉ giết **tiến trình**; hệ điều hành vẫn sống nên dữ liệu trong bộ đệm của nó không mất. Thí nghiệm này cho bạn **thấy** cơ chế phục hồi, nhưng chưa chứng minh được độ bền khi **mất điện thật**. Thứ bảo vệ bạn khi mất điện là bước 2 (`fsync` lúc commit). Hai cấu hình liên quan đều bật sẵn (`SHOW fsync` → `on`, `SHOW synchronous_commit` → `on`). Tắt `synchronous_commit` cho nhanh hơn thì chấp nhận mất vài transaction vừa commit khi sập (dữ liệu không hỏng, chỉ mất phần cuối). Tắt `fsync` thì có thể **hỏng cả database**. Còn nếu **ổ đĩa** hỏng hẳn thì WAL cũng không cứu được: cần bản sao ở máy khác và backup ([G9.02](../gd9-system-design/02-replication-sharding.md)).

### 7.6. Tóm lại bằng một bảng

| Chữ | Chống lại | Kịch bản TicketHub | Cơ chế chính trong PostgreSQL |
|---|---|---|---|
| **A** | Hỏng giữa chừng | Ghế `BOOKED` mà không có booking | Thay đổi của transaction chỉ có hiệu lực khi commit; lỗi thì hủy cả cụm |
| **C** | Dữ liệu vi phạm luật | Tổng tiền âm; hai booking cho một hold | Ràng buộc bạn khai báo + A, I, D |
| **I** | Chạy đồng thời giẫm lên nhau | Hai người cùng giữ được B1 | Mức cô lập, khóa hàng, snapshot (mục 9) |
| **D** | Mất dữ liệu đã xác nhận | Báo "thành công" rồi mất booking | WAL + `fsync` lúc commit |

> ✅ **Tự kiểm tra 7:** Với mỗi tình huống, thiếu chữ nào trong ACID? (a) Khách nhận email xác nhận vé, sáng hôm sau vé biến mất khỏi hệ thống sau một lần server khởi động lại. (b) Hold đã `CONFIRMED` nhưng ghế vẫn `HELD`. (c) Hai khách cùng có vé cho ghế A1 của cùng một sự kiện. (d) Một booking trỏ tới `customer_id = 'u999'` không tồn tại.
> <details><summary>Đáp án</summary>(a) D. (b) A: hai câu cập nhật lẽ ra phải cùng thành công hoặc cùng hủy. (c) I (hai transaction chen nhau), và cũng là C vì luật "một ghế một vé hợp lệ" chưa được khai báo thành ràng buộc. (d) C: thiếu khóa ngoại <code>customer_id REFERENCES customers</code>.</details>

---

## 8. Xem trước: năm bất thường khi chạy đồng thời

Mục 7.4 mới chạm vào một bất thường. Thực tế có năm loại hay được nhắc tới. Phần này chỉ để bạn **nhận mặt**; cơ chế và cách chọn mức cô lập ở [G4.06 Transaction và isolation level](../gd4-backend/06-transaction.md), cách khóa ở [G4.07](../gd4-backend/07-locking-db.md).

**1. Dirty read (đọc dữ liệu bẩn):** đọc được thay đổi **chưa commit** của người khác, mà sau đó họ lại rollback.
*TicketHub:* trang sơ đồ ghế hiện C2 là `BOOKED` vì đọc giữa chừng một transaction xác nhận, rồi transaction đó lỗi và rollback. Khách thấy ghế đã bán nên bỏ đi.
*Chạy thật:* phiên A `UPDATE` C2 thành `BOOKED` nhưng chưa commit; phiên B, kể cả khi đặt mức `READ UNCOMMITTED`, vẫn đọc ra `AVAILABLE`. PostgreSQL **không bao giờ** cho dirty read.

**2. Non-repeatable read (đọc lại ra khác):** trong cùng một transaction, đọc một dữ liệu hai lần ra hai kết quả, vì giữa hai lần có người khác commit.
*TicketHub:* báo cáo cuối ngày đếm số ghế trống ở đầu và cuối transaction để đối soát, hai con số lệch nhau.
*Chạy thật:* đếm ghế trống, phiên khác giữ C1 và commit, đếm lại: Read Committed ra `10` rồi `9`; Repeatable Read ra `10` rồi `10`.

**3. Phantom read (dòng ma):** chạy lại cùng một câu truy vấn có điều kiện, thấy **xuất hiện thêm dòng mới** do người khác vừa chèn.
*TicketHub:* đếm số lượt giữ `ACTIVE` của khách `u2`, trong lúc đó `u2` mở tab khác giữ thêm.

**4. Lost update (mất cập nhật):** hai transaction cùng đọc, cùng sửa dựa trên giá trị đã đọc, bên ghi sau đè mất bên ghi trước.
*TicketHub:* chính là kịch bản Lan và Minh ở mục 7.4.
*Chạy thật:* Read Committed cho cả hai cùng thành công (hai lượt giữ trên B1). Repeatable Read thì phiên thứ hai bị từ chối: `ERROR: could not serialize access due to concurrent update` (mã lỗi `40001`); ứng dụng phải thử lại cả transaction.

**5. Write skew (lệch khi ghi):** hai transaction cùng đọc một điều kiện, mỗi bên ghi vào **những hàng khác nhau**, mỗi bên đều đúng luật, nhưng gộp lại thì vi phạm luật.
*TicketHub:* giả sử có luật "mỗi khách giữ tối đa 4 ghế mỗi sự kiện". Minh đang giữ 2 ghế, mở hai tab, mỗi tab giữ thêm 2 ghế khác nhau. Mỗi tab đếm thấy 2, cộng 2 là 4, hợp lệ.
*Chạy thật:* Repeatable Read cho cả hai commit, Minh giữ **6** ghế. Serializable thì một bên bị hủy: `ERROR: could not serialize access due to read/write dependencies among transactions`, Minh giữ đúng 4 ghế.

Tổng hợp (cột "PostgreSQL" là kết quả chạy thật hoặc theo tài liệu PostgreSQL; chuẩn SQL cho phép database khác yếu hơn):

| Bất thường | Read Committed (mặc định) | Repeatable Read | Serializable |
|---|---|---|---|
| Dirty read | Không xảy ra | Không | Không |
| Non-repeatable read | **Có** | Không | Không |
| Phantom read | **Có** | Không (riêng PostgreSQL; chuẩn SQL cho phép) | Không |
| Lost update | **Có** (nếu đọc rồi ghi kiểu ngây thơ) | Bị phát hiện, báo lỗi `40001` | Không |
| Write skew | **Có** | **Có** | Không (báo lỗi `40001`) |

Đọc bảng theo chiều ngang: mức càng cao càng chặn được nhiều, nhưng càng hay **từ chối transaction** (lỗi `40001`) và ứng dụng phải sẵn sàng **thử lại**. Không có mức nào "miễn phí".

---

## 9. Bên trong PostgreSQL: vì sao người đọc không phải chờ người ghi

Để ý ở mục 8: phiên B đọc C2 trong khi phiên A đang sửa C2 mà **không phải chờ**, và đọc ra giá trị cũ. Làm sao được?

PostgreSQL dùng **MVCC** (multi-version concurrency control, điều khiển đồng thời bằng nhiều phiên bản). Mỗi `UPDATE` **không sửa tại chỗ**, mà tạo một **phiên bản mới** của hàng, đánh dấu bằng số hiệu transaction đã tạo nó (cột ẩn `xmin`; bạn xem được bằng `SELECT xmin, code, status FROM seats`).

```
Hàng C2 trong bảng seats, khi phiên A (transaction 801) đang sửa:

  phiên bản 1:  code=C2  status=AVAILABLE   tạo bởi tx 755   bị thay bởi tx 801
  phiên bản 2:  code=C2  status=BOOKED      tạo bởi tx 801   (801 chưa commit)

Phiên B đọc: "tx 801 chưa commit, phiên bản 2 không tồn tại với tôi" → thấy AVAILABLE
Phiên A đọc: "phiên bản 2 do chính tôi tạo"                          → thấy BOOKED
A commit   : từ nay mọi transaction mới thấy phiên bản 2
A rollback : phiên bản 2 bị bỏ qua mãi mãi (và sau này được dọn bởi VACUUM)
```

Hệ quả, và nối lại các mục trước:
- **Người đọc không chặn người ghi, người ghi không chặn người đọc.** Chỉ hai người cùng **ghi một hàng** mới phải chờ nhau (phiên của Minh đứng chờ ở mục 7.4).
- **Atomicity** gần như "miễn phí": rollback chỉ là không bao giờ công nhận các phiên bản do transaction đó tạo.
- **Mỗi mức cô lập** khác nhau ở chỗ **khi nào chụp ảnh** (snapshot) để quyết định phiên bản nào nhìn thấy được: Read Committed chụp lại **ở mỗi câu lệnh** (nên đếm hai lần ra hai số khác nhau), Repeatable Read chụp **một lần** cho cả transaction.
- Giá phải trả: phiên bản cũ chiếm chỗ cho tới khi được dọn. Bảng bị cập nhật liên tục (như `seats` lúc mở bán) phình ra nếu tiến trình dọn dẹp (autovacuum) không theo kịp. Đây là chuyện vận hành ở M8.

---

## 10. Luyện tập

**Quy tắc tự học:** kẹt quá 20 phút thì mở gợi ý; vẫn kẹt mới mở lời giải. Đã mở lời giải thì làm lại sau 10 phút.

### 10.1. Trên giấy: chuẩn hóa bảng đơn hàng (15 phút)

Bảng `orders(id, customer_email, customer_phone, items)` với `items = "A1:500000,A2:500000"`. Mỗi email là một khách, mỗi khách một số điện thoại. Bảng vi phạm những dạng chuẩn nào? Thiết kế lại tới 3NF.

<details>
<summary>🔑 Lời giải</summary>

- **1NF:** `items` chứa danh sách (và mỗi phần tử lại gộp hai giá trị: mã ghế và giá).
- **3NF:** `id → customer_email → customer_phone` là phụ thuộc bắc cầu.
- (2NF không bị vi phạm vì khóa `id` chỉ có một cột. Nhưng ngay khi tách `items` thành nhiều dòng với khóa `(order_id, seat_code)`, nếu không tách bảng thì `customer_email`, `customer_phone` sẽ vi phạm 2NF.)

Thiết kế lại:

```
customers(id PK, email UNIQUE, phone)
orders(id PK, customer_id FK → customers)
order_items(order_id FK → orders, seat_code, price, PRIMARY KEY (order_id, seat_code))
```

Dùng `customers.id` nhân tạo thay vì `email` làm khóa, vì email có thể đổi (mục 3.3).

</details>

### 10.2. Trên giấy: bảng ghế của người tổ chức (20 phút)

Bảng `event_seats(event_id, event_name, venue_id, venue_name, seat_code, status)`, khóa `(event_id, seat_code)`. Luật: mỗi sự kiện diễn ra ở một địa điểm; mỗi địa điểm có một tên. Liệt kê các phụ thuộc hàm, rồi đưa lên 3NF **từng bước**, ghi rõ bước nào sửa vi phạm gì.

<details>
<summary>💡 Gợi ý</summary>

Bắt đầu bằng câu hỏi cho từng cột không-khóa: "biết **chỉ** `event_id` thì đã biết chắc cột này chưa?". Cột nào trả lời "có" là vi phạm 2NF. Sau khi tách, hỏi tiếp trong bảng mới: "cột này phụ thuộc thẳng vào khóa, hay đi qua một cột khác?".

</details>

<details>
<summary>🔑 Lời giải</summary>

Phụ thuộc hàm:
```
event_id            → event_name, venue_id
venue_id            → venue_name
(event_id, seat_code) → status
```

- **Đạt 1NF** (mọi ô một giá trị).
- **2NF:** `event_name`, `venue_id`, `venue_name` chỉ phụ thuộc `event_id` (một phần khóa). Tách:
  `events_tmp(event_id PK, event_name, venue_id, venue_name)` và `seats(event_id, seat_code, status)`.
- **3NF:** trong `events_tmp`, `event_id → venue_id → venue_name` là bắc cầu. Tách:
  `venues(venue_id PK, venue_name)` và `events(event_id PK, event_name, venue_id FK)`.

Kết quả: `venues`, `events`, `seats`, đúng hình dạng của lược đồ mục 6. Bất thường đã sửa: đổi tên địa điểm chỉ sửa một dòng; tạo địa điểm mới chưa có sự kiện nào được; xóa sự kiện cuối ở một địa điểm không làm mất địa điểm.

</details>

### 10.3. Dựng PostgreSQL và thử ràng buộc (30 phút)

Cần Docker (sẽ học kỹ ở [G6.01](../gd6-devops/01-docker.md); ở đây chỉ cần chép lệnh).

```bash
docker run --name th-pg -e POSTGRES_PASSWORD=lesson -e POSTGRES_DB=tickethub -p 5432:5432 -d postgres:17
docker exec -it th-pg psql -U postgres -d tickethub
```

(Nếu máy đã có PostgreSQL chiếm port 5432, đổi thành `-p 55432:5432`.) Trong `psql`, dán lược đồ và dữ liệu mẫu ở mục 6.1. Rồi lần lượt chạy:

```sql
INSERT INTO seats (event_id, code) VALUES (99, 'A1');
INSERT INTO seats (event_id, code) VALUES (1, 'A1');
UPDATE seats SET status = 'SOLD' WHERE id = 1;
INSERT INTO seats (event_id, code) VALUES (1, 'A10x');
INSERT INTO seats (event_id, code) VALUES (1, 'a5');
DELETE FROM events WHERE id = 1;
```

**Kết quả mong đợi** (đã chạy thật), theo đúng thứ tự:

```
ERROR:  insert or update on table "seats" violates foreign key constraint "seats_event_id_fkey"
ERROR:  duplicate key value violates unique constraint "seats_event_id_code_key"
ERROR:  new row for relation "seats" violates check constraint "seats_status_check"
ERROR:  value too long for type character varying(3)
ERROR:  new row for relation "seats" violates check constraint "seats_code_check"
ERROR:  update or delete on table "events" violates foreign key constraint "seats_event_id_fkey" on table "seats"
```

Sau đó thử: `INSERT INTO seats (event_id, code) VALUES (1, 'A5') RETURNING id;`. Bảng đang có 12 ghế (id 1–12). Vì sao `id` trả về không phải 13? (Xem lại mục 3.4. Con số chính xác tùy những lần chèn lỗi nào đã lấy số; trong lần thử khi viết bài, `'A10x'` bị từ chối từ lúc đọc giá trị nên không lấy số, còn ba lần lỗi kia thì có.)

**Thêm (tùy chọn):** tái hiện chuẩn hóa ở mục 5. Tạo bảng `sheet` với 3 dòng ở mục 5.1 (cột `seats` kiểu `TEXT`), rồi tạo bảng 1NF bằng:

```sql
CREATE TABLE nf1 AS
SELECT booking_id, trim(s) AS seat_code, customer_email, customer_name,
       event_id, event_name, starts_at, price_per_seat AS price
FROM sheet, unnest(string_to_array(seats, ',')) AS s;
```

Kết quả mong đợi: 4 dòng, giống bảng ở mục 5.3.

### 10.4. Tái hiện Atomicity bằng psql (15 phút)

Trong `psql`, tạo một lượt giữ A1, A2 cho `u1`:

```sql
BEGIN;
UPDATE seats SET status = 'HELD'
WHERE event_id = 1 AND code IN ('A1', 'A2') AND status = 'AVAILABLE';
INSERT INTO holds (id, event_id, customer_id, expires_at)
VALUES ('11111111-1111-1111-1111-111111111111', 1, 'u1', now() + interval '10 minutes');
INSERT INTO hold_seats
SELECT '11111111-1111-1111-1111-111111111111', id FROM seats
WHERE event_id = 1 AND code IN ('A1', 'A2');
COMMIT;
```

Rồi chạy kịch bản "xác nhận có bug tổng tiền âm" ở mục 7.2, **một lần không có** `BEGIN`, một lần **có** `BEGIN ... COMMIT`. Giữa hai lần, đặt lại bằng `UPDATE seats SET status = 'HELD' WHERE code IN ('A1', 'A2');`. Câu xác nhận:

```sql
UPDATE seats SET status = 'BOOKED'
WHERE status = 'HELD'
  AND id IN (SELECT seat_id FROM hold_seats WHERE hold_id = '11111111-1111-1111-1111-111111111111');
INSERT INTO bookings (id, event_id, customer_id, hold_id, total_amount, currency, confirmed_at)
VALUES (gen_random_uuid(), 1, 'u1', '11111111-1111-1111-1111-111111111111', -1000000, 'VND', now());
```

**Kết quả mong đợi:** như hai đoạn output ở mục 7.2. Không có transaction: A1, A2 là `BOOKED`, 0 booking. Có transaction: A1, A2 vẫn `HELD`, `COMMIT` in ra `ROLLBACK`.

Cuối cùng, chạy kịch bản **đúng** (tổng tiền `1000000`) trong transaction, rồi chạy lại câu `INSERT INTO bookings` lần nữa với cùng `hold_id`. Mong đợi: `duplicate key value violates unique constraint "bookings_hold_id_key"`. Đây là SEAT-04 được database bảo vệ.

### 10.5. Atomicity bằng Java JDBC (30 phút, tùy chọn)

Tải file jar driver PostgreSQL JDBC (`postgresql-42.7.x.jar`, từ trang jdbc.postgresql.org hoặc Maven Central) vào thư mục nháp. Viết chương trình làm đúng việc của 10.4 bằng JDBC, chạy bằng:

```bash
java -cp postgresql-42.7.14.jar AtomicityDemo.java
```

**Kết quả mong đợi:**

```
  lỗi: ERROR: new row for relation "bookings" violates check constraint "bookings_total_amount_check"
Không có transaction: B1=BOOKED, B2=BOOKED | booking của lượt giữ: 0
  lỗi: ERROR: new row for relation "bookings" violates check constraint "bookings_total_amount_check"
Có transaction:       B1=HELD, B2=HELD | booking của lượt giữ: 0
```

(Nếu tiếng Việt hiện thành dấu hỏi trên console Windows, thêm `-Dstdout.encoding=UTF-8` sau `java`.)

<details>
<summary>🔑 Lời giải (đã chạy với PostgreSQL 17 và driver 42.7.14)</summary>

```java
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * Xác nhận một lượt giữ ghế với một "bug" cố ý (tổng tiền âm), chạy hai lần: không có transaction
 * và có transaction. So sánh trạng thái ghế sau mỗi lần.
 */
public class AtomicityDemo {
  private static final String URL = "jdbc:postgresql://localhost:5432/tickethub";

  public static void main(String[] args) throws SQLException {
    try (Connection conn = DriverManager.getConnection(URL, "postgres", "lesson")) {
      UUID holdId = holdSeats(conn, "B1", "B2");
      conn.setAutoCommit(true); // mỗi câu lệnh tự là một transaction
      tryConfirm(conn, holdId);
      System.out.println("Không có transaction: " + statuses(conn, holdId));

      resetToHeld(conn, holdId);
      conn.setAutoCommit(false); // từ đây phải tự commit hoặc rollback
      try {
        tryConfirm(conn, holdId);
        conn.commit();
      } catch (SQLException e) {
        conn.rollback(); // hủy MỌI thay đổi từ đầu transaction
      }
      conn.setAutoCommit(true);
      System.out.println("Có transaction:       " + statuses(conn, holdId));
    }
  }

  private static void tryConfirm(Connection conn, UUID holdId) throws SQLException {
    try {
      update(
          conn,
          "UPDATE seats SET status = 'BOOKED' WHERE status = 'HELD' AND id IN "
              + "(SELECT seat_id FROM hold_seats WHERE hold_id = ?)",
          holdId);
      update(
          conn,
          "INSERT INTO bookings (id, event_id, customer_id, hold_id, total_amount, currency,"
              + " confirmed_at) VALUES (gen_random_uuid(), 1, 'u1', ?, -1000000, 'VND', now())",
          holdId); // bug: tổng tiền âm, vi phạm CHECK
      update(conn, "UPDATE holds SET status = 'CONFIRMED' WHERE id = ?", holdId);
    } catch (SQLException e) {
      System.out.println("  lỗi: " + e.getMessage().lines().findFirst().orElse(""));
      if (!conn.getAutoCommit()) {
        throw e;
      }
    }
  }

  private static UUID holdSeats(Connection conn, String... codes) throws SQLException {
    UUID holdId = UUID.randomUUID();
    update(
        conn,
        "INSERT INTO holds (id, event_id, customer_id, expires_at)"
            + " VALUES (?, 1, 'u1', now() + interval '10 minutes')",
        holdId);
    for (String code : codes) {
      try (PreparedStatement ps =
          conn.prepareStatement(
              "UPDATE seats SET status = 'HELD' WHERE event_id = 1 AND code = ?")) {
        ps.setString(1, code);
        ps.executeUpdate();
      }
      try (PreparedStatement ps =
          conn.prepareStatement(
              "INSERT INTO hold_seats SELECT ?, id FROM seats WHERE event_id = 1 AND code = ?")) {
        ps.setObject(1, holdId);
        ps.setString(2, code);
        ps.executeUpdate();
      }
    }
    return holdId;
  }

  private static void resetToHeld(Connection conn, UUID holdId) throws SQLException {
    update(
        conn,
        "UPDATE seats SET status = 'HELD' WHERE id IN"
            + " (SELECT seat_id FROM hold_seats WHERE hold_id = ?)",
        holdId);
  }

  private static String statuses(Connection conn, UUID holdId) throws SQLException {
    try (PreparedStatement ps =
        conn.prepareStatement(
            "SELECT string_agg(s.code || '=' || s.status, ', ' ORDER BY s.code)"
                + " || ' | booking của lượt giữ: '"
                + " || (SELECT count(*) FROM bookings WHERE hold_id = ?)"
                + " FROM seats s JOIN hold_seats hs ON hs.seat_id = s.id WHERE hs.hold_id = ?")) {
      ps.setObject(1, holdId);
      ps.setObject(2, holdId);
      try (ResultSet rs = ps.executeQuery()) {
        rs.next();
        return rs.getString(1);
      }
    }
  }

  private static void update(Connection conn, String sql, UUID id) throws SQLException {
    try (PreparedStatement ps = conn.prepareStatement(sql)) {
      ps.setObject(1, id);
      ps.executeUpdate();
    }
  }
}
```

**Giải thích:**
- `setAutoCommit(true)` là mặc định của JDBC: mỗi câu lệnh tự là một transaction và tự commit ngay. Vì vậy lần 1, câu `UPDATE seats` đã được chốt trước khi câu `INSERT` lỗi.
- `setAutoCommit(false)` mở một transaction kéo dài tới `commit()`/`rollback()`. Lần 2, `rollback()` hủy cả câu `UPDATE seats` đã chạy thành công trước đó.
- Dùng `PreparedStatement` với `?` thay vì cộng chuỗi SQL: an toàn trước SQL injection ([G8.01](../gd8-bao-mat/01-owasp.md)) và database tái sử dụng được kế hoạch thực thi.
- `ps.setObject(1, uuid)` là cách driver PostgreSQL nhận `java.util.UUID` cho cột kiểu `UUID`.

</details>

### 10.6. Hai cửa sổ psql: lost update (20 phút)

Mở **hai** cửa sổ terminal, mỗi cửa sổ chạy `docker exec -it th-pg psql -U postgres -d tickethub`. Gọi là A và B. Thêm khách `u3`: `INSERT INTO customers (id) VALUES ('u3');`. Câu "giữ B3" dùng ở dưới (đổi `'u2'` thành `'u3'` cho cửa sổ B):

```sql
UPDATE seats SET status = 'HELD' WHERE event_id = 1 AND code = 'B3';
WITH h AS (
  INSERT INTO holds (id, event_id, customer_id, expires_at)
  VALUES (gen_random_uuid(), 1, 'u2', now() + interval '10 minutes')
  RETURNING id
)
INSERT INTO hold_seats SELECT h.id, s.id FROM h, seats s WHERE s.event_id = 1 AND s.code = 'B3';
```

**Lần 1, Read Committed.** Chạy theo đúng thứ tự:

| Bước | Cửa sổ A | Cửa sổ B |
|---|---|---|
| 1 | `BEGIN;` `SELECT status FROM seats WHERE code = 'B3';` | |
| 2 | | `BEGIN;` `SELECT status FROM seats WHERE code = 'B3';` |
| 3 | câu "giữ B3" với `u2`; `COMMIT;` | |
| 4 | | câu "giữ B3" với `u3`; `COMMIT;` |

Rồi đếm:

```sql
SELECT count(*) FROM hold_seats hs
JOIN holds h ON h.id = hs.hold_id
JOIN seats s ON s.id = hs.seat_id
WHERE s.code = 'B3' AND h.status = 'ACTIVE';
```

**Mong đợi:** cả hai `SELECT` ở bước 1, 2 đều ra `AVAILABLE`; cả hai `COMMIT` đều thành công; câu đếm ra **2**.

**Lần 2, Repeatable Read.** Đặt lại: `DELETE FROM hold_seats WHERE seat_id = (SELECT id FROM seats WHERE code = 'B3'); UPDATE seats SET status = 'AVAILABLE' WHERE code = 'B3';` (các hàng `holds` cũ cứ để đó). Lặp lại bảng trên nhưng thay `BEGIN;` bằng `BEGIN ISOLATION LEVEL REPEATABLE READ;`.

**Mong đợi:** ở bước 4, câu `UPDATE` của B báo `ERROR:  could not serialize access due to concurrent update`, các câu sau báo `current transaction is aborted`, `COMMIT` in ra `ROLLBACK`. Đếm ra **1**.

**Lần 3, sửa bằng câu điều kiện.** Đặt lại như lần 2. Dùng Read Committed, nhưng câu đầu của "giữ B3" thêm `AND status = 'AVAILABLE'`, và **không** commit A trước khi B chạy:

| Bước | Cửa sổ A | Cửa sổ B |
|---|---|---|
| 1 | `BEGIN;` `UPDATE ... AND status = 'AVAILABLE';` | |
| 2 | | `BEGIN;` `UPDATE ... AND status = 'AVAILABLE';` |
| 3 | `COMMIT;` | |

**Mong đợi:** A in `UPDATE 1`. B **đứng im** ở bước 2 (không có dấu nhắc mới) cho tới khi A commit, rồi in `UPDATE 0`. Ứng dụng thấy `0` thì biết ghế đã bị người khác lấy.

<details>
<summary>🔑 Giải thích</summary>

- Lần 1: Read Committed chụp ảnh dữ liệu **ở mỗi câu lệnh**. Ở bước 4, `UPDATE` của B thấy B3 đã là `HELD` nhưng câu lệnh không hề hỏi trạng thái, nên cứ thế ghi đè. Giá trị `AVAILABLE` mà B đọc ở bước 2 đã cũ, nhưng code "tin" nó. Đây là check-then-act của [G0.15](15-concurrency.md), chuyển từ biến trong RAM sang hàng trong database.
- Lần 2: Repeatable Read giữ **một ảnh** cho cả transaction của B (chụp ở câu `SELECT` đầu tiên). Khi B định sửa một hàng mà ai đó đã sửa và commit **sau** thời điểm chụp ảnh, PostgreSQL không cho ghi đè mù, mà hủy transaction của B. Ứng dụng phải bắt lỗi `40001` và thử lại từ đầu; lần thử lại sẽ đọc thấy `HELD` và báo "ghế không còn trống".
- Lần 3: không cần mức cô lập cao. Câu `UPDATE` khóa hàng nó sửa. B phải chờ khóa; khi A commit, PostgreSQL **đánh giá lại điều kiện** `WHERE` trên phiên bản mới nhất của hàng, thấy `status = 'HELD'`, nên không sửa gì.

</details>

### 10.7. Hai cửa sổ psql: write skew (20 phút)

Đặt lại dữ liệu cho `u2` đang giữ đúng 2 ghế B1, B2:

```sql
DELETE FROM hold_seats; DELETE FROM holds WHERE status = 'ACTIVE';
UPDATE seats SET status = 'AVAILABLE' WHERE code NOT IN ('A1', 'A2');
```

rồi dùng câu "giữ" của 10.6 (đổi `'B3'` và khách là `'u2'`) để `u2` giữ B1 và B2 (tự commit). Câu đếm:

```sql
SELECT count(*) FROM hold_seats hs JOIN holds h ON h.id = hs.hold_id
WHERE h.customer_id = 'u2' AND h.event_id = 1 AND h.status = 'ACTIVE';
```

| Bước | Cửa sổ A | Cửa sổ B |
|---|---|---|
| 1 | `BEGIN ISOLATION LEVEL REPEATABLE READ;` câu đếm → 2 | |
| 2 | | `BEGIN ISOLATION LEVEL REPEATABLE READ;` câu đếm → 2 |
| 3 | "2 + 2 ≤ 4, được": giữ B3, B4 | |
| 4 | | "2 + 2 ≤ 4, được": giữ C3, C4 |
| 5 | `COMMIT;` | |
| 6 | | `COMMIT;` |

**Mong đợi:** cả hai commit thành công; câu đếm sau cùng ra **6**. Làm lại với `SERIALIZABLE`: một trong hai bị `ERROR:  could not serialize access due to read/write dependencies among transactions` (thường ở lúc `COMMIT`), đếm ra **4**.

<details>
<summary>🔑 Giải thích</summary>

Hai transaction sửa **những hàng khác nhau** (B3, B4 và C3, C4), nên không có khóa hàng nào va nhau, và Repeatable Read không phát hiện được gì. Lỗi nằm ở chỗ mỗi bên đưa ra quyết định dựa trên một điều kiện (`count = 2`) mà **bên kia đã làm sai đi**. Serializable của PostgreSQL theo dõi các cặp "tôi đọc cái bạn sắp ghi" giữa các transaction; khi thấy một vòng phụ thuộc không thể xếp thành thứ tự lần lượt, nó hủy một bên. Cách sửa khác (không cần Serializable): khóa một hàng đại diện cho "hạn mức của khách trong sự kiện" bằng `SELECT ... FOR UPDATE` trước khi đếm, để hai transaction phải xếp hàng; học ở [G4.07](../gd4-backend/07-locking-db.md).

</details>

### 10.8. Durability: giết PostgreSQL (10 phút)

Commit một booking hợp lệ (cuối bài 10.4). Rồi:

```bash
docker kill th-pg
docker start th-pg
docker logs th-pg
```

**Mong đợi:** trong log có `database system was not properly shut down; automatic recovery in progress`, `redo starts at ...`, `redo done at ...`, `database system is ready to accept connections`. Booking vẫn còn. So sánh với `docker stop th-pg` rồi `docker start`: log chỉ ghi `database system was shut down at ...` và **không** có dòng recovery, vì `stop` cho PostgreSQL tắt êm và ghi xong mọi thứ trước.

### 10.9. Thiết kế: bảng hàng chờ (20 phút)

SEAT-07 (M0) có hàng chờ khi hết vé. Thiết kế bảng `waitlist_entries` cho M3 thỏa glossary:
- Mỗi khách tối đa **một** vị trí trong hàng chờ của một sự kiện.
- Phục vụ theo thứ tự **đến trước, phục vụ trước**.
- Mỗi mục ghi số ghế muốn mua (≥ 1).

Viết `CREATE TABLE`, rồi viết câu truy vấn lấy người đứng đầu hàng chờ của sự kiện 1.

<details>
<summary>🔑 Lời giải</summary>

```sql
CREATE TABLE waitlist_entries (
  id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id         BIGINT      NOT NULL REFERENCES events (id),
  customer_id      TEXT        NOT NULL REFERENCES customers (id),
  requested_count  INT         NOT NULL CHECK (requested_count >= 1),
  joined_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (event_id, customer_id)
);

SELECT * FROM waitlist_entries
WHERE event_id = 1
ORDER BY joined_at, id
LIMIT 1;
```

**Quyết định và lý do:**
- `UNIQUE (event_id, customer_id)` bảo vệ luật "một khách một vị trí" ở tầng database, giống `Set<CustomerId> members` của `Waitlist` trong class diagram.
- Thứ tự dựa vào `joined_at`, và **thêm `id`** để phá hòa khi hai người vào cùng một thời điểm (giống tiêu chí phụ trong comparator ở [G0.09](09-heap.md)). Không có tiêu chí phụ, hai lần chạy có thể trả hai người khác nhau.
- Không lưu cột `position` (1, 2, 3...): mỗi khi người đầu rời hàng, phải sửa vị trí của **mọi** người phía sau. Vị trí **suy ra được** từ thứ tự `joined_at`, nên lưu nó là phi chuẩn hóa không có lý do.
- Ở M3 cần thêm index `(event_id, joined_at, id)` để câu lấy người đầu hàng không phải quét cả bảng ([G4.05](../gd4-backend/05-index.md)).

</details>

### 10.10. Dọn dẹp

```bash
docker rm -f th-pg
```

---

## 11. Áp dụng vào TicketHub

### 11.1. Ngay ở M0: DOC-03 lưu file JSON (P1)

DOC-03 yêu cầu `save data.json`, `load data.json`, và "file hỏng thì báo lỗi rõ ràng". Không có database, nhưng **cả bốn chữ ACID** vẫn là câu hỏi đúng để thiết kế. Đây là các **quyết định**, không phải lời giải; code là việc của bạn.

**Quyết định 1 (A): không ghi đè trực tiếp lên `data.json`.** Nếu đang ghi mà chương trình bị tắt, file cũ đã bị cắt cụt, file mới chưa ghi xong: mất cả hai. Phương án: ghi toàn bộ ra một file tạm cạnh nó, xong xuôi mới **đổi tên** file tạm thành `data.json` bằng `Files.move(..., StandardCopyOption.ATOMIC_MOVE)`. Đổi tên trong cùng thư mục là thao tác nguyên tử của hệ điều hành: người đọc chỉ thấy file cũ hoặc file mới, không bao giờ thấy file dở. (Javadoc ghi rằng khi file đích đã tồn tại, việc ghi đè là tùy hiện thực của hệ điều hành; trên Windows với JDK 21, khi viết bài đã thử và nó ghi đè được. Ghi điều này vào PR.)

**Quyết định 2 (D): khi nào được báo "Đã lưu"?** Ghi xong file chưa có nghĩa dữ liệu đã nằm trên đĩa; nó có thể còn trong bộ đệm của hệ điều hành. Phương án chặt: gọi `FileChannel.force(true)` trên file tạm trước khi đổi tên. Phương án lỏng: bỏ qua, chấp nhận mất lần lưu cuối nếu mất điện. Với CLI học tập, lỏng là chấp nhận được, miễn là **ghi rõ lựa chọn** trong PR.

**Quyết định 3 (C): `load` phải kiểm tra bất biến**, không chỉ kiểm tra cú pháp JSON. Ví dụ: một hold `ACTIVE` trỏ tới ghế đang `AVAILABLE` là dữ liệu mâu thuẫn, phải từ chối với thông báo rõ ràng. Đi qua các constructor và factory của domain (`SeatCode.parse`, `Money.of`...) để tận dụng phần kiểm tra đã có, thay vì gán thẳng vào field.

**Quyết định 4 (I): hai CLI cùng chạy trên một file?** Bên lưu sau đè mất bên lưu trước (lost update). Ở M0, chấp nhận và ghi vào README là "chỉ chạy một phiên". Đây là ví dụ tốt của "nói thật về giới hạn" thay vì giả vờ đã giải quyết.

**Test case cho DOC-03:**

| # | Given | When | Then |
|---|---|---|---|
| 1 | Có `data.json` hợp lệ | `save` bị ném lỗi giữa chừng (giả lập bằng một writer lỗi) | `data.json` cũ còn nguyên, đọc được |
| 2 | File chỉ có nửa đầu của JSON | `load` | Báo lỗi rõ ràng, trạng thái trong bộ nhớ không đổi |
| 3 | JSON hợp lệ nhưng có mã ghế `Z100` | `load` | Báo lỗi nhắc tới `Z100` (qua `InvalidInputException`) |
| 4 | Hold `ACTIVE` trỏ tới ghế `AVAILABLE` | `load` | Báo lỗi dữ liệu mâu thuẫn |
| 5 | Lưu rồi tải lại | So sánh | Mọi sự kiện, ghế, hold, booking giống hệt trước khi lưu |

### 11.2. CONC-03: cột `version` là bước đệm cho M3

CONC-03 thêm trường `version` cho `Seat` và cập nhật bằng compare-and-swap. Ở M3, đúng ý tưởng đó thành một câu SQL:

```sql
UPDATE seats SET status = 'HELD', version = version + 1
WHERE id = ? AND version = ?;
```

`0` hàng bị ảnh hưởng nghĩa là ai đó đã sửa trước bạn: đọc lại và thử lại. Khi làm CONC-03, viết trong PR một câu so sánh với cách này; đến [G4.07](../gd4-backend/07-locking-db.md) bạn sẽ thấy mình đã hiểu sẵn một nửa.

### 11.3. M2–M3: lược đồ và ADR

Khi tới M2 (vẽ ERD) và M3 (viết migration), các quyết định cần ghi vào ADR, mỗi cái có phương án thay thế:

| Quyết định | Đề xuất trong bài | Phương án thay thế | Cân nhắc |
|---|---|---|---|
| Khóa chính | Nhân tạo + `UNIQUE` trên khóa tự nhiên | Khóa tự nhiên `(event_id, code)` | Mục 3.3 |
| Kiểu ID của hold, booking | UUID do ứng dụng sinh | `BIGINT` tự tăng | Mục 3.4; có lộ ra URL không |
| Lưu `seats.status` | Có (phi chuẩn hóa có chủ đích) | Suy ra từ holds/tickets | Mục 5.8 |
| Lượt giữ ghế lưu ở đâu | Bảng `holds` trong PostgreSQL | Redis với TTL (roadmap M3) | Redis tự hết hạn, nhưng mất tính nguyên tử chung với `seats` trong một transaction PostgreSQL |
| Idempotency của xác nhận | `bookings.hold_id UNIQUE` | Bảng `idempotency_keys` riêng | [G4.12](../gd4-backend/12-idempotency-retry.md) |
| Chống bán trùng | `UPDATE ... WHERE status = 'AVAILABLE'` | `SELECT ... FOR UPDATE`; cột `version`; mức Serializable | [G4.07](../gd4-backend/07-locking-db.md) |

**Test case cho M3/M4** (integration test với PostgreSQL thật qua Testcontainers, [G5.03](../gd5-kiem-thu/03-integration-test.md)):
1. Xác nhận lỗi giữa chừng thì không còn ghế `BOOKED` nào thiếu booking (A).
2. Xác nhận hai lần cùng một hold, kể cả song song, chỉ có **một** booking (C, I).
3. 100 luồng cùng giữ B1: đúng **một** thành công (I; đây là M4 "test 100 người mua cùng 1 ghế").
4. Mọi `CHECK` và khóa ngoại ở mục 6.2 đều có một test chứng minh nó chặn được dữ liệu sai.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Lưu danh sách trong một ô (`"A1,A2"`) | Không truy vấn đúng, không index, không ràng buộc được (`LIKE '%A1%'` khớp nhầm A10) | Bảng con, mỗi giá trị một dòng (1NF) |
| Dùng `FLOAT`/`DOUBLE` cho tiền | `0.1 + 0.2 = 0.30000000000000004` | `NUMERIC` ↔ `BigDecimal` |
| Dùng email làm khóa chính | Email đổi thì phải sửa mọi bảng trỏ tới | Khóa nhân tạo + `UNIQUE (email)` |
| Bỏ khóa ngoại "cho nhanh" | Dữ liệu mồ côi, phát hiện khi đã quá muộn | Luôn khai báo khóa ngoại |
| Chỉ kiểm tra ở code | Bug, nhiều bản app, sửa tay bằng SQL đều lọt | Code để báo lỗi đẹp, ràng buộc DB để chặn chắc |
| Nhiều câu ghi liên quan nhưng không trong transaction | Dữ liệu dở dang khi lỗi (ghế ma) | `BEGIN ... COMMIT`; `@Transactional` ở M3 |
| Đọc rồi mới ghi (check-then-act) ở mức Read Committed | Lost update: hai người cùng giữ được một ghế | Gộp điều kiện vào `UPDATE ... WHERE`; hoặc khóa |
| Nghĩ "đã có transaction thì không có race condition" | Mức mặc định chỉ chặn dirty read | Biết mức cô lập đang dùng chặn được gì (mục 8) |
| Bắt lỗi `40001` rồi bỏ qua | Transaction đã bị hủy, thao tác không xảy ra | Thử lại cả transaction từ đầu |
| `ON DELETE CASCADE` cho booking, vé | Xóa nhầm một sự kiện cuốn theo dữ liệu tiền bạc | Không xóa; dùng trạng thái `CANCELLED` |
| Dùng ID tự tăng làm số thứ tự liên tục | ID có lỗ hổng sau insert lỗi hoặc rollback | Sinh số thứ tự riêng nếu nghiệp vụ cần |
| Chuẩn hóa máy móc mọi thứ | Câu đọc nóng phải ghép 5 bảng | Phi chuẩn hóa có chủ đích, có lý do, có test giữ đồng bộ |

---

## 13. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Giải thích ACID bằng một ví dụ.</summary>

Dùng ví dụ xác nhận đặt vé (đánh dấu ghế đã bán, tạo booking, tạo vé, đổi trạng thái hold). **A**: lỗi ở bước tạo booking thì việc đánh dấu ghế cũng bị hủy, không có "ghế ma". **C**: tổng tiền âm hay hai booking cho một hold bị ràng buộc từ chối; C phụ thuộc vào bất biến bạn khai báo. **I**: hai khách cùng xác nhận một ghế thì kết quả như chạy lần lượt, chỉ một người thành công; lưu ý mức mặc định thường yếu hơn. **D**: đã báo thành công thì mất điện vẫn còn, nhờ WAL được `fsync` lúc commit.

</details>

<details>
<summary><b>Q2.</b> 3NF là gì? Khi nào bạn phi chuẩn hóa?</summary>

1NF: mỗi ô một giá trị. 2NF: cột không-khóa phụ thuộc toàn bộ khóa. 3NF: không phụ thuộc bắc cầu qua cột không-khóa. Mục đích: mỗi sự thật ghi một chỗ, tránh bất thường khi cập nhật, chèn, xóa. Phi chuẩn hóa khi có lý do cụ thể: đọc rất nhiều mà ghép bảng tốn kém (đo được), hoặc cần chụp lại giá trị tại một thời điểm (tổng tiền lúc thanh toán). Luôn kèm cơ chế giữ đồng bộ (cùng transaction, test) và ghi lý do.

</details>

<details>
<summary><b>Q3.</b> Khóa tự nhiên hay khóa nhân tạo?</summary>

Khóa nhân tạo ổn định (không đổi theo nghiệp vụ), gọn khi làm khóa ngoại, nhưng không tự chặn trùng nghiệp vụ. Khóa tự nhiên có nghĩa và chặn trùng sẵn, nhưng có thể đổi (email) và làm khóa ngoại phình to. Cách phổ biến: khóa chính nhân tạo, cộng `UNIQUE` trên khóa tự nhiên. Nói thêm về số tự tăng và UUID (đoán được hay không, kích thước, thứ tự trong index, UUID v7) là điểm cộng.

</details>

<details>
<summary><b>Q4.</b> Hai người cùng đặt một ghế. Database giúp bạn chống bán trùng thế nào?</summary>

Nêu nhiều lớp: (1) gộp kiểm tra vào câu ghi `UPDATE seats SET status = 'HELD' WHERE id = ? AND status = 'AVAILABLE'` và kiểm tra số hàng bị ảnh hưởng; (2) ràng buộc `UNIQUE` (ví dụ chỉ một vé hợp lệ cho mỗi ghế, bằng partial unique index); (3) khóa bi quan `SELECT ... FOR UPDATE` hoặc khóa lạc quan bằng cột `version`; (4) mức Serializable kèm thử lại. Giải thích vì sao "đọc rồi ghi" ở Read Committed thì hỏng (lost update).

</details>

<details>
<summary><b>Q5.</b> Database bảo đảm durability thế nào? Có khi nào commit rồi vẫn mất?</summary>

Write-ahead log: ghi thay đổi vào log, `fsync` log xuống đĩa lúc commit, rồi mới báo thành công; trang dữ liệu ghi sau; sập thì đọc lại log để làm lại. Vẫn có thể mất nếu: tắt `synchronous_commit` (mất vài transaction cuối), tắt `fsync` hoặc ổ đĩa nói dối về việc đã ghi (có thể hỏng dữ liệu), ổ đĩa hỏng hẳn mà không có bản sao (cần replication và backup).

</details>

<details>
<summary><b>Q6.</b> Read Committed và Repeatable Read khác nhau thế nào trong PostgreSQL?</summary>

Read Committed chụp ảnh dữ liệu ở **mỗi câu lệnh**, nên trong một transaction đọc lại có thể ra khác (non-repeatable read, phantom) và cho phép lost update nếu đọc rồi ghi. Repeatable Read chụp **một lần** cho cả transaction; nếu định sửa một hàng mà người khác đã sửa sau thời điểm chụp thì bị lỗi `40001` và phải thử lại; vẫn cho phép write skew. Cả hai đều không cho dirty read. Chặn được write skew cần Serializable hoặc khóa tường minh.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- Mô hình quan hệ: dữ liệu là các **bảng**; hàng không có thứ tự; quan hệ giữa các bảng bằng **giá trị** (khóa ngoại), không bằng con trỏ. Entity thành bảng, value object thành cột.
- Khóa: khóa ứng viên là tập cột tối thiểu duy nhất; chọn khóa chính **nhân tạo** + `UNIQUE` trên khóa tự nhiên. Khóa ngoại chặn dữ liệu mồ côi.
- Nhiều–nhiều cần **bảng trung gian** (`hold_seats`).
- Chuẩn hóa bằng **phụ thuộc hàm**: 1NF (mỗi ô một giá trị) → 2NF (phụ thuộc toàn bộ khóa) → 3NF (không bắc cầu). Mục đích: mỗi sự thật một chỗ. Phi chuẩn hóa chỉ khi có lý do.
- **Kiểm tra ở code VÀ ràng buộc ở database.** `bookings.hold_id UNIQUE` bảo vệ SEAT-04 ngay cả khi code có bug.
- ACID: **A** tất cả hoặc không; **C** giữ bất biến đã khai báo; **I** chạy đồng thời như lần lượt (mặc định thường yếu hơn!); **D** commit rồi thì không mất (WAL + `fsync`).
- PostgreSQL mặc định **Read Committed**: chặn dirty read, nhưng vẫn để lọt non-repeatable read, phantom, lost update, write skew.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| "Relation" trong mô hình quan hệ là gì? | Chính cái bảng, không phải mối liên hệ giữa hai bảng |
| Siêu khóa khác khóa ứng viên thế nào? | Khóa ứng viên là siêu khóa tối thiểu (không có cột thừa) |
| `X → Y` nghĩa là gì? | Hai hàng cùng X thì bắt buộc cùng Y |
| Vi phạm 2NF là gì? | Cột không-khóa phụ thuộc một phần của khóa ghép |
| Vi phạm 3NF là gì? | Cột không-khóa phụ thuộc qua một cột không-khóa khác |
| Ba bất thường khi chưa chuẩn hóa? | Khi cập nhật, khi chèn, khi xóa |
| Lưu quan hệ nhiều–nhiều thế nào? | Bảng trung gian chứa hai khóa ngoại |
| Vì sao không dùng `FLOAT` cho tiền? | Sai số nhị phân; dùng `NUMERIC` / `BigDecimal` |
| Chữ A trong ACID chống lại gì? | Hỏng giữa chừng (dữ liệu dở dang) |
| Chữ D được hiện thực thế nào? | WAL, `fsync` lúc commit, redo khi khởi động lại |
| Mức cô lập mặc định của PostgreSQL? | Read Committed |
| Lỗi `40001` nghĩa là gì, xử lý sao? | Không thể tuần tự hóa; thử lại cả transaction |
| Write skew là gì? | Hai transaction đọc cùng điều kiện, ghi vào hàng khác nhau, gộp lại vi phạm luật |
| MVCC là gì? | Mỗi lần sửa tạo phiên bản mới; người đọc thấy phiên bản theo ảnh chụp, không phải chờ người ghi |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao hệ thống bán vé không bao giờ để một ghế đã bán mà không có vé, kể cả khi máy chủ sập đúng lúc khách bấm thanh toán?"** Nếu bạn nói được ý "đưa tiền và nhận vé phải cùng xảy ra" và "thủ kho ghi sổ nhật ký trước khi sắp kho", là bạn đã hiểu bài.

### 14.4. Luyện thêm

- LeetCode, mục Database (SQL, dễ đến trung bình): 175 Combine Two Tables, 181 Employees Earning More Than Their Managers, 196 Delete Duplicate Emails. Bài 196 là bài tập tốt về vì sao cần `UNIQUE` ngay từ đầu.
- Đọc phần "Transaction Isolation" trong tài liệu PostgreSQL, rồi chạy lại bài 10.6 và 10.7 với các mức còn lại để tự điền bảng ở mục 8.

## Đọc thêm

- E. F. Codd, *A Relational Model of Data for Large Shared Data Banks*, Communications of the ACM, 1970: bài báo khai sinh mô hình quan hệ, đọc phần đầu là đủ.
- *Database System Concepts* (Silberschatz, Korth, Sudarshan), bản 7: chương 2 (mô hình quan hệ), chương 7 (thiết kế CSDL quan hệ, chuẩn hóa), chương 17 (transaction).
- *Designing Data-Intensive Applications* (Martin Kleppmann), bản in lần 1: chương 2 (mô hình dữ liệu), chương 7 (transaction, các mức cô lập, write skew; ví dụ hệ thống đặt phòng họp trong phần write skew rất giống bài toán giữ ghế).
- Tài liệu PostgreSQL: các mục "Constraints", "Transaction Isolation", "Explicit Locking", "Reliability and the Write-Ahead Log".
