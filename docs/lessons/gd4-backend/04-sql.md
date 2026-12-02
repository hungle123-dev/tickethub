# G4.04 — SQL nâng cao: JOIN, subquery, window function, CTE

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3) |
| **Thời lượng** | Đọc 90–120 phút · Luyện tập 2–3 giờ (có PostgreSQL chạy bằng Docker) |
| **Cần biết trước** | [G0.17 Lý thuyết CSDL](../gd0-nen-tang/17-ly-thuyet-csdl.md) (bảng, khóa chính, khóa ngoại) · `SELECT ... FROM ... WHERE` cơ bản · [G0.13](../gd0-nen-tang/13-ky-thuat-giai-thuat.md) (sliding window, để so sánh) |
| **Dùng cho** | **M3**: API sơ đồ ghế, báo cáo doanh thu, tìm ghế liền nhau · M4: dữ liệu test · M8: báo cáo khi tải lớn |
| **Roadmap** | GĐ4 — Database: "SQL nâng cao: JOIN, subquery, window function, CTE" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** thứ tự database thực sự xử lý một câu `SELECT`, và dùng nó để tự sửa các lỗi "column does not exist", "must appear in the GROUP BY clause".
2. **Dự đoán chính xác** kết quả của `INNER`, `LEFT`, `FULL`, `CROSS JOIN` và self-join trên một bộ dữ liệu nhỏ, kể cả số dòng.
3. **Phát hiện và sửa** hai lỗi JOIN âm thầm: lọc bảng phải của `LEFT JOIN` trong `WHERE`, và nhân dòng (fan-out) làm `SUM` bị đếm trùng.
4. **Chọn** giữa subquery, `EXISTS`, `IN`, JOIN và CTE cho cùng một câu hỏi, và giải thích vì sao `NOT IN` có thể trả về rỗng.
5. **Viết** window function: xếp hạng ghế (`ROW_NUMBER`, `RANK`, `DENSE_RANK`), doanh thu cộng dồn, top-N mỗi nhóm, và kỹ thuật "gaps and islands" tìm ghế trống liền nhau.
6. **Tránh** các bẫy của `NULL`: logic ba giá trị, `= NULL`, `<>` bỏ sót dòng, `COUNT(cột)`, `SUM` của tập rỗng.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Dữ liệu mẫu ──► 3. Thứ tự xử lý logic
                                          │
   6. GROUP BY/HAVING ◄── 5. Subquery ◄── 4. JOIN (+ 2 bẫy)
          │
          ▼
   7. Window function ──► 8. CTE ──► 9. NULL ──► 10. Hiệu năng, an toàn
                                                       │
 15. Ôn tập ◄── 14. Phỏng vấn ◄── 13. Sai lầm ◄── 12. Áp dụng M3 ◄── 11. Luyện tập
```

---

## 1. Bài toán: tải hết về Java rồi lặp, hay để database làm?

### 1.1. Tình huống

M3, TicketHub có REST API và PostgreSQL. Ban tổ chức **Rock Night** gọi điện lúc 22:00:

> "Cho tôi doanh thu theo từng khu (VIP, Standard), số vé đã bán, và ghế trống tốt nhất còn lại của mỗi sự kiện."

Bạn vừa làm xong M0, nơi mọi dữ liệu nằm trong `HashMap` và `List`. Phản xạ tự nhiên là:

```java
// Cách ngây thơ: tải hết về Java (mã giả)
List<Booking> all = bookingRepo.findAll();              // 1 truy vấn, kéo về MỌI booking
for (Booking b : all) {
  Event e = eventRepo.findById(b.eventId());            // thêm 1 truy vấn MỖI booking
  List<Ticket> ts = ticketRepo.findByBooking(b.id());   // thêm 1 truy vấn nữa
  // ... tự cộng dồn vào Map<String, Money>
}
```

### 1.2. Vì sao cách này hỏng?

Ở M8 (flash sale) giả sử có 200.000 booking:

| | Tải về Java | Một câu SQL |
|---|---|---|
| Số truy vấn | 1 + 200.000 + 200.000 = **400.001** | **1** |
| Số dòng chuyển qua mạng | ~200.000 booking + vé + sự kiện | **vài dòng** kết quả |
| Nếu mỗi lượt đi về mất 0,5 ms | **~200 giây** chỉ tính thời gian chờ mạng | thường dưới 1 giây khi có index phù hợp |

Lỗi "1 truy vấn lấy danh sách, rồi N truy vấn cho từng phần tử" có tên riêng: **N+1 query**. Nó là một trong những nguyên nhân phổ biến nhất khiến API chậm dần khi dữ liệu lớn lên.

Database được thiết kế để làm đúng việc này: lọc, nối, gom nhóm, xếp hạng **ngay cạnh dữ liệu**, rồi chỉ gửi về kết quả. Việc của bạn là nói cho nó biết **muốn gì** bằng SQL.

> 💬 **Nói thật:** ở M0 không có database, nên bài này chưa dùng ngay. Nhưng đến M3 bạn sẽ viết những truy vấn này hằng ngày. Học trước giúp bạn thiết kế bảng (M2) đúng ngay từ đầu, thay vì sửa schema khi đã có dữ liệu.

### 1.3. SQL là ngôn ngữ **khai báo**

Trong Java bạn viết **cách làm** (vòng lặp nào, map nào). Trong SQL bạn viết **muốn kết quả gì**; database tự chọn cách làm (đọc index nào, nối bảng bằng thuật toán nào). Cách nó chọn gọi là **query plan**, bài [G4.05](05-index.md) sẽ dạy đọc plan. Bài này tập trung vào việc **diễn đạt đúng** câu hỏi.

---

## 2. Dữ liệu mẫu dùng chung cho G4.04 → G4.06

Cả ba bài SQL, index, transaction dùng **cùng một schema** dưới đây. Mọi kết quả trong bài này được chạy thật trên PostgreSQL 17 và 18 với đúng dữ liệu này. Script tạo bảng và nạp dữ liệu nằm ở **Phụ lục** cuối bài, bạn dán vào `psql` là chạy được.

### 2.1. Sơ đồ bảng

```
 venues 1───* zones                  (khu thuộc địa điểm: VIP, Standard, có giá gốc)
   │
   1
   │
   *
 events 1───* seats *───1 zones      (ghế thuộc MỘT sự kiện, nằm trong một khu)
   │            │ hold_id (NULL khi không bị giữ)
   │            *───1 holds
   1
   │
   *
 bookings 1───* tickets *───1 seats  (một vé = một ghế trong một booking)
   │ hold_id (NULL với vé mời)
   *───1 holds
```

Đúng như [class diagram M0](../../architecture/class-diagram-m0.md): ghế thuộc **sự kiện**, không thuộc địa điểm (quyết định 3.1 trong tài liệu đó), và `Booking` tham chiếu sự kiện bằng ID. Khách hàng ở M0 chỉ là một mã (`u1`, `u2`...), nên chưa có bảng `customers`.

### 2.2. Dữ liệu (đọc kỹ, mọi ví dụ đều dựa vào các bảng này)

**`venues`** (địa điểm)

| id | name | city |
|---|---|---|
| 1 | Nhà hát Hòa Bình | TP.HCM |
| 2 | Cung Văn hóa | Hà Nội |
| 3 | Sân khấu Lan Anh | `NULL` |

**`zones`** (khu, giá tính bằng VND)

| id | venue_id | name | base_price |
|---|---|---|---|
| 1 | 1 | VIP | 1500000 |
| 2 | 1 | Standard | 800000 |
| 3 | 2 | Standard | 600000 |

**`events`** (giờ Việt Nam; bài này bỏ `+07` khi hiển thị cho gọn)

| id | venue_id | name | starts_at |
|---|---|---|---|
| 1 | 1 | Rock Night | 2027-03-01 20:00 |
| 2 | 1 | Jazz Day | 2027-03-08 19:30 |
| 3 | 2 | Pop Gala | 2027-04-10 20:00 |

**`holds`** (lượt giữ ghế, TTL 10 phút)

| id | event_id | customer_id | seat_count | status | expires_at |
|---|---|---|---|---|---|
| 1 | 1 | u1 | 2 | CONFIRMED | 2027-02-01 20:12 |
| 2 | 1 | u3 | 1 | CONFIRMED | 2027-02-01 20:13 |
| 3 | 1 | u2 | 1 | CONFIRMED | 2027-02-01 20:14 |
| 4 | 2 | u1 | 1 | CONFIRMED | 2027-02-02 09:18 |
| 5 | 1 | u5 | 1 | ACTIVE | 2027-02-01 21:10 |
| 6 | 1 | u4 | 2 | EXPIRED | 2027-02-01 20:20 |

**`seats`** (`code` là cột sinh tự động = `row_letter || seat_no`; cột `version` bằng 0 ở mọi dòng, lược đi cho gọn; ô trống là `NULL`)

| id | event_id | zone_id | row_letter | seat_no | code | status | hold_id |
|---|---|---|---|---|---|---|---|
| 1 | 1 | 1 | A | 1 | A1 | BOOKED | |
| 2 | 1 | 1 | A | 2 | A2 | BOOKED | |
| 3 | 1 | 1 | A | 3 | A3 | HELD | 5 |
| 4 | 1 | 1 | A | 4 | A4 | AVAILABLE | |
| 5 | 1 | 2 | B | 1 | B1 | AVAILABLE | |
| 6 | 1 | 2 | B | 2 | B2 | BOOKED | |
| 7 | 1 | 2 | B | 3 | B3 | BOOKED | |
| 8 | 1 | 2 | B | 4 | B4 | AVAILABLE | |
| 9 | 2 | 1 | A | 1 | A1 | BOOKED | |
| 10 | 2 | 1 | A | 2 | A2 | AVAILABLE | |
| 11 | 2 | 2 | B | 1 | B1 | AVAILABLE | |
| 12 | 2 | 2 | B | 2 | B2 | AVAILABLE | |
| 13 | 3 | 3 | A | 1 | A1 | AVAILABLE | |
| 14 | 3 | 3 | A | 2 | A2 | AVAILABLE | |

**`bookings`** (`hold_id` trống = vé mời, không đi qua giữ ghế)

| id | event_id | customer_id | hold_id | status | total_amount | created_at |
|---|---|---|---|---|---|---|
| 1 | 1 | u1 | 1 | CONFIRMED | 3000000 | 2027-02-01 20:04 |
| 2 | 1 | u2 | 3 | CONFIRMED | 800000 | 2027-02-01 20:06 |
| 3 | 2 | u1 | 4 | CONFIRMED | 1500000 | 2027-02-02 09:10 |
| 4 | 1 | u3 | 2 | CANCELLED | 800000 | 2027-02-01 20:05 |
| 5 | 1 | g1 | | CONFIRMED | 0 | 2027-02-01 21:00 |

**`tickets`** (vé của booking đã hủy chuyển sang `VOID`, đúng [glossary](../../glossary.md): "vé của booking đã hủy không còn hiệu lực")

| id | booking_id | seat_id | code | price | status |
|---|---|---|---|---|---|
| 1 | 1 | 1 | T-0001 | 1500000 | VALID |
| 2 | 1 | 2 | T-0002 | 1500000 | VALID |
| 3 | 2 | 7 | T-0003 | 800000 | VALID |
| 4 | 3 | 9 | T-0004 | 1500000 | VALID |
| 5 | 4 | 5 | T-0005 | 800000 | VOID |
| 6 | 5 | 6 | T-0006 | 0 | VALID |

Câu chuyện đằng sau dữ liệu: u1 mua A1, A2 của Rock Night (booking 1). u3 mua B1 rồi hủy (booking 4), nên B1 trống lại. u2 mua B3. Ban tổ chức tặng B2 cho khách mời g1 (booking 5, không qua hold). u5 đang giữ A3. Pop Gala chưa bán được vé nào. Sân khấu Lan Anh chưa có sự kiện nào và chưa nhập thành phố.

> ✅ **Tự kiểm tra 2:** chỉ nhìn bảng, trả lời: (a) Rock Night có mấy ghế trống? (b) Doanh thu `CONFIRMED` của Rock Night là bao nhiêu? (c) Vì sao ghế B1 của Rock Night có vé (ticket 5) mà vẫn `AVAILABLE`?
> <details><summary>Đáp án</summary>(a) 3 ghế: A4, B1, B4. (b) 3.000.000 + 800.000 + 0 = 3.800.000 (booking 4 đã hủy nên không tính). (c) Vé 5 thuộc booking 4 đã hủy, vé đã `VOID`, ghế được trả lại.</details>

---

## 3. Database xử lý một câu SELECT theo thứ tự nào?

### 3.1. Thứ tự viết khác thứ tự xử lý

Bạn **viết** theo thứ tự tiếng Anh: `SELECT ... FROM ... WHERE ... GROUP BY ... HAVING ... ORDER BY ... LIMIT`. Nhưng về mặt logic, database **xử lý** như sau:

```
 1. FROM / JOIN    lấy các bảng, nối lại thành một bảng tạm lớn
 2. WHERE          lọc từng DÒNG
 3. GROUP BY       gom các dòng thành NHÓM
 4. HAVING         lọc từng NHÓM
 5. Window function (OVER ...) tính trên các dòng còn lại
 6. SELECT         tính các cột kết quả, đặt alias
 7. DISTINCT       bỏ dòng trùng
 8. ORDER BY       sắp xếp
 9. LIMIT/OFFSET   cắt
```

Đây là thứ tự **logic** (kết quả phải giống như khi làm theo thứ tự này). Thứ tự **vật lý** mà database thật sự chạy có thể khác (ví dụ đẩy bộ lọc xuống trước khi JOIN), miễn là kết quả không đổi.

Ví dụ đời thường: bạn làm thống kê điểm thi. Đầu tiên gom hết bài thi các lớp lại (FROM), loại bài bỏ trắng (WHERE), chia theo lớp (GROUP BY), chỉ giữ lớp có từ 30 bài trở lên (HAVING), tính điểm trung bình mỗi lớp (SELECT), xếp lớp theo điểm (ORDER BY), lấy 3 lớp đầu (LIMIT).

### 3.2. Chạy tay từng bước

Câu hỏi: "Doanh thu và số booking đã xác nhận của các sự kiện có doanh thu từ 2 triệu trở lên".

```sql
SELECT e.name, COUNT(*) AS so_booking, SUM(b.total_amount) AS doanh_thu
FROM bookings b
JOIN events e ON e.id = b.event_id
WHERE b.status = 'CONFIRMED'
GROUP BY e.id, e.name
HAVING SUM(b.total_amount) >= 2000000
ORDER BY doanh_thu DESC;
```

**Bước 1, FROM/JOIN:** mỗi booking được ghép với sự kiện của nó, ra 5 dòng.

| b.id | b.status | b.total_amount | e.id | e.name |
|---|---|---|---|---|
| 1 | CONFIRMED | 3000000 | 1 | Rock Night |
| 2 | CONFIRMED | 800000 | 1 | Rock Night |
| 3 | CONFIRMED | 1500000 | 2 | Jazz Day |
| 4 | CANCELLED | 800000 | 1 | Rock Night |
| 5 | CONFIRMED | 0 | 1 | Rock Night |

**Bước 2, WHERE `status = 'CONFIRMED'`:** dòng booking 4 bị loại. Còn 4 dòng.

**Bước 3, GROUP BY `e.id, e.name`:** 4 dòng thành 2 nhóm.

```
 Nhóm (1, Rock Night): booking 1, 2, 5   → total_amount: 3000000, 800000, 0
 Nhóm (2, Jazz Day):   booking 3         → total_amount: 1500000
```

**Bước 4, HAVING `SUM >= 2000000`:** Rock Night có SUM = 3.800.000 (giữ), Jazz Day có 1.500.000 (loại).

**Bước 6, SELECT:** mỗi nhóm còn lại thành một dòng.

| name | so_booking | doanh_thu |
|---|---|---|
| Rock Night | 3 | 3800000 |

**Bước 8, ORDER BY:** chỉ còn một dòng, không đổi. (Bỏ dòng `HAVING` đi thì kết quả có thêm `Jazz Day | 1 | 1500000` ở dưới.)

### 3.3. Hệ quả: giải thích được ba lỗi kinh điển

**Lỗi 1: dùng alias của SELECT trong WHERE**

```sql
SELECT total_amount / 1000 AS nghin FROM bookings WHERE nghin > 1000;
-- ERROR:  column "nghin" does not exist
```

WHERE chạy ở bước 2, alias `nghin` mới sinh ra ở bước 6. Sửa: lặp lại biểu thức (`WHERE total_amount / 1000 > 1000`) hoặc bọc trong subquery/CTE. Ngược lại, ORDER BY chạy ở bước 8 nên **dùng được** alias (`ORDER BY doanh_thu DESC` ở trên). PostgreSQL còn cho dùng alias trong GROUP BY, nhưng đó là phần mở rộng riêng của PostgreSQL, không phải chuẩn SQL.

**Lỗi 2: chọn cột không nằm trong GROUP BY**

```sql
SELECT e.name, b.customer_id, COUNT(*)
FROM bookings b JOIN events e ON e.id = b.event_id
GROUP BY e.name;
-- ERROR:  column "b.customer_id" must appear in the GROUP BY clause
--         or be used in an aggregate function
```

Sau bước 3, nhóm Rock Night có bốn `customer_id` khác nhau (u1, u2, u3, g1). Database không biết in ra cái nào, nên từ chối. Mỗi cột trong SELECT phải là **cột gom nhóm**, hoặc nằm trong **hàm tổng hợp** (`COUNT`, `SUM`, `MIN`, `MAX`, `AVG`, `string_agg`...).

(Ngoại lệ hợp lệ: nếu GROUP BY có **khóa chính** của một bảng, PostgreSQL cho phép chọn các cột khác của bảng đó, vì chúng chắc chắn chỉ có một giá trị trong nhóm. Vì vậy `GROUP BY e.id` là đủ để chọn `e.name`. Bài này vẫn viết `GROUP BY e.id, e.name` cho rõ.)

**Lỗi 3: dùng window function trong WHERE.** Window function chạy ở bước 5, sau WHERE. Muốn lọc theo nó (ví dụ "chỉ lấy hạng 1"), phải bọc trong subquery. Bạn sẽ gặp lại ở mục 7.

---

## 4. JOIN: ghép hai bảng thành một

### 4.1. Trực giác

Hình dung hai chồng phiếu: chồng **phiếu booking** và chồng **phiếu sự kiện**. JOIN là việc ghim mỗi phiếu booking với phiếu sự kiện có cùng mã. Điều kiện ghim nằm trong `ON`. Các loại JOIN khác nhau ở chỗ: **phiếu không tìm được bạn ghép thì xử lý sao?**

| Loại | Phiếu bên trái không có bạn | Phiếu bên phải không có bạn |
|---|---|---|
| `INNER JOIN` (hay `JOIN`) | Bỏ | Bỏ |
| `LEFT JOIN` | **Giữ**, phần bên phải điền `NULL` | Bỏ |
| `RIGHT JOIN` | Bỏ | **Giữ** (ít dùng; đảo hai bảng rồi viết thành LEFT cho dễ đọc) |
| `FULL JOIN` | Giữ | Giữ |
| `CROSS JOIN` | Không có điều kiện ghép: **mọi** tổ hợp | |

### 4.2. INNER JOIN

```sql
SELECT b.id, b.customer_id, e.name AS event, b.status, b.total_amount
FROM bookings b
JOIN events e ON e.id = b.event_id
ORDER BY b.id;
```

| id | customer_id | event | status | total_amount |
|---|---|---|---|---|
| 1 | u1 | Rock Night | CONFIRMED | 3000000 |
| 2 | u2 | Rock Night | CONFIRMED | 800000 |
| 3 | u1 | Jazz Day | CONFIRMED | 1500000 |
| 4 | u3 | Rock Night | CANCELLED | 800000 |
| 5 | g1 | Rock Night | CONFIRMED | 0 |

Pop Gala **không xuất hiện**: không có booking nào ghép với nó.

JOIN nhiều bảng chỉ là ghép lần lượt. "Ai đang ngồi ghế nào?":

```sql
SELECT e.name AS event, s.code, t.code AS ticket, b.customer_id
FROM tickets t
JOIN seats s    ON s.id = t.seat_id
JOIN bookings b ON b.id = t.booking_id
JOIN events e   ON e.id = s.event_id
WHERE t.status = 'VALID'
ORDER BY e.id, s.code;
```

| event | code | ticket | customer_id |
|---|---|---|---|
| Rock Night | A1 | T-0001 | u1 |
| Rock Night | A2 | T-0002 | u1 |
| Rock Night | B2 | T-0006 | g1 |
| Rock Night | B3 | T-0003 | u2 |
| Jazz Day | A1 | T-0004 | u1 |

### 4.3. LEFT JOIN

"Liệt kê mọi sự kiện kèm booking (nếu có)":

```sql
SELECT e.name, b.id AS booking_id, b.status
FROM events e
LEFT JOIN bookings b ON b.event_id = e.id
ORDER BY e.id, b.id;
```

| name | booking_id | status |
|---|---|---|
| Rock Night | 1 | CONFIRMED |
| Rock Night | 2 | CONFIRMED |
| Rock Night | 4 | CANCELLED |
| Rock Night | 5 | CONFIRMED |
| Jazz Day | 3 | CONFIRMED |
| Pop Gala | `NULL` | `NULL` |

Pop Gala được giữ lại, các cột của `bookings` là `NULL`.

**Đếm cho đúng sau LEFT JOIN:** `COUNT(*)` đếm **dòng**, kể cả dòng toàn `NULL` do LEFT JOIN sinh ra. `COUNT(b.id)` chỉ đếm giá trị khác `NULL`.

```sql
SELECT e.name, COUNT(*) AS sai, COUNT(b.id) AS dung
FROM events e LEFT JOIN bookings b ON b.event_id = e.id
GROUP BY e.id, e.name ORDER BY e.id;
```

| name | sai | dung |
|---|---|---|
| Rock Night | 4 | 4 |
| Jazz Day | 1 | 1 |
| Pop Gala | **1** | **0** |

**Anti-join: "cái gì KHÔNG có bạn ghép"**

```sql
SELECT e.name
FROM events e
LEFT JOIN bookings b ON b.event_id = e.id
WHERE b.id IS NULL;          -- chỉ giữ dòng mà phía phải trống
```

Kết quả: `Pop Gala`. (Cách viết tương đương và thường rõ nghĩa hơn là `NOT EXISTS`, mục 5.)

**Ứng dụng thật: sơ đồ ghế kèm chủ ghế.** Ghế trống không có vé, nên phải LEFT JOIN, nếu không sẽ mất ghế trống:

```sql
SELECT s.code, s.status, b.customer_id
FROM seats s
LEFT JOIN tickets t  ON t.seat_id = s.id AND t.status = 'VALID'
LEFT JOIN bookings b ON b.id = t.booking_id
WHERE s.event_id = 1
ORDER BY s.row_letter, s.seat_no;
```

| code | status | customer_id |
|---|---|---|
| A1 | BOOKED | u1 |
| A2 | BOOKED | u1 |
| A3 | HELD | |
| A4 | AVAILABLE | |
| B1 | AVAILABLE | |
| B2 | BOOKED | g1 |
| B3 | BOOKED | u2 |
| B4 | AVAILABLE | |

Để ý ghế B1: nó có vé T-0005 nhưng vé đó `VOID`. Điều kiện `t.status = 'VALID'` nằm trong `ON`, nên vé VOID không ghép được, B1 vẫn được giữ lại với chủ ghế trống. Đặt điều kiện này ở đâu là **bẫy số 1** dưới đây.

### 4.4. Bẫy 1: lọc bảng bên phải của LEFT JOIN trong WHERE

Câu hỏi: "Mỗi sự kiện có bao nhiêu booking `CONFIRMED`? Sự kiện chưa có thì ghi 0."

```sql
-- ❌ Sai
SELECT e.name, COUNT(b.id) AS confirmed
FROM events e
LEFT JOIN bookings b ON b.event_id = e.id
WHERE b.status = 'CONFIRMED'
GROUP BY e.id, e.name ORDER BY e.id;
```

| name | confirmed |
|---|---|
| Rock Night | 3 |
| Jazz Day | 1 |

**Pop Gala biến mất.** Theo thứ tự ở mục 3: LEFT JOIN (bước 1) giữ Pop Gala với `b.status = NULL`. Rồi WHERE (bước 2) kiểm tra `NULL = 'CONFIRMED'`, kết quả là "không biết" (mục 9), nên dòng bị loại. LEFT JOIN đã âm thầm biến thành INNER JOIN.

```sql
-- ✅ Đúng: điều kiện của bảng bên phải đặt trong ON
SELECT e.name, COUNT(b.id) AS confirmed
FROM events e
LEFT JOIN bookings b ON b.event_id = e.id AND b.status = 'CONFIRMED'
GROUP BY e.id, e.name ORDER BY e.id;
```

| name | confirmed |
|---|---|
| Rock Night | 3 |
| Jazz Day | 1 |
| Pop Gala | 0 |

Quy tắc nhớ: với LEFT JOIN, `ON` quyết định **ghép với ai**, `WHERE` quyết định **giữ dòng nào trong kết quả cuối**. Với INNER JOIN, đặt điều kiện ở đâu cũng cho cùng kết quả.

### 4.5. Bẫy 2: nhân dòng (fan-out) làm SUM đếm trùng

Câu hỏi: "Doanh thu và số vé của Rock Night".

```sql
-- ❌ Sai
SELECT SUM(b.total_amount) AS doanh_thu, COUNT(t.id) AS so_ve
FROM bookings b
JOIN tickets t ON t.booking_id = b.id
WHERE b.event_id = 1 AND b.status = 'CONFIRMED';
```

| doanh_thu | so_ve |
|---|---|
| **6800000** | 4 |

Doanh thu đúng là 3.800.000. Xem bảng sau bước JOIN để hiểu vì sao:

| b.id | b.total_amount | t.code |
|---|---|---|
| 1 | **3000000** | T-0001 |
| 1 | **3000000** | T-0002 |
| 2 | 800000 | T-0003 |
| 5 | 0 | T-0006 |

Booking 1 có 2 vé, nên sau JOIN nó xuất hiện **2 lần**, và `total_amount` của nó bị cộng 2 lần: 3.000.000 × 2 + 800.000 + 0 = 6.800.000.

Quy luật: JOIN theo quan hệ **một–nhiều** nhân bản phía "một" theo số dòng phía "nhiều". Cộng một cột của phía "một" sau khi JOIN gần như luôn sai. Lỗi này nguy hiểm vì **không báo lỗi gì**, chỉ ra số sai, và với dữ liệu test mỗi booking 1 vé thì còn ra đúng.

**Cách sửa: gom nhóm phía "nhiều" trước, rồi mới JOIN** (sau khi gom, quan hệ thành một–một):

```sql
SELECT SUM(b.total_amount) AS doanh_thu, SUM(t.so_ve) AS so_ve
FROM bookings b
JOIN (SELECT booking_id, COUNT(*) AS so_ve
      FROM tickets WHERE status = 'VALID'
      GROUP BY booking_id) t ON t.booking_id = b.id
WHERE b.event_id = 1 AND b.status = 'CONFIRMED';
```

| doanh_thu | so_ve |
|---|---|
| 3800000 | 4 |

### 4.6. Self-join, CROSS JOIN, FULL JOIN

**Self-join: JOIN một bảng với chính nó.** "Cặp hai ghế trống liền nhau trong cùng hàng":

```sql
SELECT s1.code AS ghe_trai, s2.code AS ghe_phai
FROM seats s1
JOIN seats s2
  ON  s2.event_id   = s1.event_id
  AND s2.row_letter = s1.row_letter
  AND s2.seat_no    = s1.seat_no + 1          -- ghế ngay bên phải
WHERE s1.event_id = 2
  AND s1.status = 'AVAILABLE' AND s2.status = 'AVAILABLE';
```

| ghe_trai | ghe_phai |
|---|---|
| B1 | B2 |

Với `event_id = 1` kết quả **rỗng**: Rock Night có 3 ghế trống A4, B1, B4 nhưng không có hai ghế nào kề nhau. Self-join chỉ hợp cho "2 ghế"; muốn "k ghế liền nhau" bất kỳ thì dùng window function (mục 7.5).

**CROSS JOIN: mọi tổ hợp.** Khi tạo sự kiện, TicketHub sinh ghế từ bố cục hàng × số:

```sql
SELECT r.row_letter, n.seat_no, r.row_letter || n.seat_no AS code
FROM (VALUES ('A'), ('B')) AS r(row_letter)
CROSS JOIN generate_series(1, 3) AS n(seat_no)
ORDER BY 1, 2;
```

| row_letter | seat_no | code |
|---|---|---|
| A | 1 | A1 |
| A | 2 | A2 |
| A | 3 | A3 |
| B | 1 | B1 |
| B | 2 | B2 |
| B | 3 | B3 |

2 hàng × 3 số = 6 dòng. (`generate_series` là hàm riêng của PostgreSQL, sinh dãy số.) CROSS JOIN vô tình (quên điều kiện nối) là cách nhanh nhất để sinh ra hàng tỉ dòng: 100.000 × 100.000 = 10 tỉ.

**FULL JOIN** giữ cả hai phía. Hiếm dùng trong ứng dụng, hay dùng khi **đối soát** hai nguồn dữ liệu, ví dụ đối chiếu danh sách giao dịch của TicketHub với sao kê của cổng thanh toán ở M8: dòng chỉ có bên trái là "mình có, ngân hàng không có", dòng chỉ có bên phải là ngược lại.

### 4.7. Bên trong: database nối bảng thế nào?

Bạn chỉ viết `JOIN ... ON`, còn database chọn một trong ba thuật toán. Biết chúng giúp bạn đọc query plan ở [G4.05](05-index.md):

| Thuật toán | Cách làm | Tốt khi |
|---|---|---|
| **Nested Loop** | Với mỗi dòng bên ngoài, tìm các dòng khớp bên trong (lý tưởng là bằng index) | Bên ngoài ít dòng, bên trong có index trên cột nối |
| **Hash Join** | Dựng bảng băm từ bảng nhỏ hơn theo cột nối, rồi quét bảng kia và tra bảng băm ([G0.07](../gd0-nen-tang/07-hash-map-set.md)) | Hai bảng lớn, điều kiện là `=` |
| **Merge Join** | Sắp hai bên theo cột nối (hoặc đọc theo index đã sắp), rồi đi song song như trộn hai dãy đã sắp | Hai bên đã có thứ tự sẵn |

Không có thuật toán nào "luôn nhanh nhất". Planner chọn dựa trên ước lượng số dòng. Ước lượng sai (thống kê cũ) là nguyên nhân phổ biến của plan tệ.

> ✅ **Tự kiểm tra 4:** (a) `SELECT COUNT(*) FROM venues v LEFT JOIN events e ON e.venue_id = v.id` trả về bao nhiêu? (b) Đổi thành `JOIN` thì sao? (c) `SELECT COUNT(*) FROM events CROSS JOIN zones`?
> <details><summary>Đáp án</summary>(a) 4: Hòa Bình ghép 2 sự kiện (2 dòng), Cung Văn hóa ghép 1, Lan Anh không ghép được nhưng được giữ (1 dòng với các cột của events là NULL). (b) 3, Lan Anh bị bỏ. (c) 3 × 3 = 9.</details>

---

## 5. Subquery: câu hỏi lồng trong câu hỏi

Subquery là một `SELECT` nằm trong câu khác. Có bốn chỗ hay đặt nó.

### 5.1. Subquery vô hướng (scalar): trả về đúng 1 giá trị

"Booking nào có giá trị lớn hơn trung bình?"

```sql
SELECT id, customer_id, total_amount
FROM bookings
WHERE status = 'CONFIRMED'
  AND total_amount > (SELECT AVG(total_amount) FROM bookings WHERE status = 'CONFIRMED');
```

Subquery tính trung bình: (3.000.000 + 800.000 + 1.500.000 + 0) / 4 = 1.325.000. Kết quả:

| id | customer_id | total_amount |
|---|---|---|
| 1 | u1 | 3000000 |
| 3 | u1 | 1500000 |

Nếu subquery vô hướng trả về **hơn một dòng**, PostgreSQL báo lỗi `more than one row returned by a subquery used as an expression`. Trả về **0 dòng** thì giá trị là `NULL`.

### 5.2. `IN (subquery)`: thuộc một tập

"Khách nào đã mua vé ở sự kiện tại Nhà hát Hòa Bình?"

```sql
SELECT DISTINCT customer_id
FROM bookings
WHERE status = 'CONFIRMED'
  AND event_id IN (SELECT id FROM events WHERE venue_id = 1)
ORDER BY 1;
```

Kết quả: `g1`, `u1`, `u2`.

### 5.3. `EXISTS`: có ít nhất một dòng hay không

"Sự kiện nào còn ghế VIP trống?"

```sql
SELECT e.name
FROM events e
WHERE EXISTS (
  SELECT 1
  FROM seats s JOIN zones z ON z.id = s.zone_id
  WHERE s.event_id = e.id              -- ← nhắc tới e của câu ngoài
    AND z.name = 'VIP' AND s.status = 'AVAILABLE'
);
```

Kết quả: `Rock Night` (còn A4), `Jazz Day` (còn A2). Pop Gala không có khu VIP.

Subquery này nhắc tới `e.id` của câu bên ngoài, nên gọi là **subquery tương quan** (correlated). Về logic, nó được tính lại cho **mỗi** dòng `e`. `SELECT 1` chỉ là quy ước: `EXISTS` chỉ quan tâm có dòng hay không, không quan tâm dòng chứa gì, và có thể dừng ngay khi tìm thấy dòng đầu tiên.

Subquery tương quan cũng đặt được trong `SELECT`:

```sql
SELECT e.name,
       (SELECT COUNT(*) FROM seats s
        WHERE s.event_id = e.id AND s.status = 'AVAILABLE') AS con_trong
FROM events e ORDER BY e.id;
```

| name | con_trong |
|---|---|
| Rock Night | 3 |
| Jazz Day | 3 |
| Pop Gala | 2 |

### 5.4. Subquery trong FROM (derived table)

Coi kết quả của một câu như một bảng tạm:

```sql
SELECT customer_id, spent
FROM (
  SELECT customer_id, SUM(total_amount) AS spent
  FROM bookings WHERE status = 'CONFIRMED'
  GROUP BY customer_id
) t
WHERE spent >= 1000000;
```

Kết quả: `u1 | 4500000`. (Câu này cũng viết được bằng `HAVING SUM(total_amount) >= 1000000`. Derived table hữu ích khi phải lọc theo thứ không lọc được ở HAVING, như window function.)

### 5.5. Bẫy `NOT IN` với `NULL`

Câu hỏi: "Lượt giữ nào **chưa** thành booking?" Nhìn bảng, câu trả lời là hold 5 (u5, đang giữ) và hold 6 (u4, đã hết hạn).

```sql
-- ❌ Trông đúng, nhưng...
SELECT id, customer_id, status
FROM holds
WHERE id NOT IN (SELECT hold_id FROM bookings);
```

Kết quả: **0 dòng**.

Vì sao? Subquery trả về `{1, 3, 4, 2, NULL}` (booking 5 là vé mời, `hold_id` trống). Với hold 5, database phải tính:

```
5 NOT IN (1, 3, 4, 2, NULL)
= 5 <> 1 AND 5 <> 3 AND 5 <> 4 AND 5 <> 2 AND 5 <> NULL
= TRUE   AND TRUE   AND TRUE   AND TRUE   AND UNKNOWN
= UNKNOWN
```

`5 <> NULL` không phải TRUE mà là **UNKNOWN** ("không biết", vì không biết NULL là số mấy). `WHERE` chỉ giữ dòng có kết quả TRUE, nên loại hết. Chỉ cần **một** `NULL` trong subquery là `NOT IN` không bao giờ trả về dòng nào.

```sql
-- ✅ Đúng
SELECT h.id, h.customer_id, h.status
FROM holds h
WHERE NOT EXISTS (SELECT 1 FROM bookings b WHERE b.hold_id = h.id);
```

| id | customer_id | status |
|---|---|---|
| 5 | u5 | ACTIVE |
| 6 | u4 | EXPIRED |

`NOT EXISTS` hỏi "có dòng nào khớp không"; dòng có `hold_id` NULL không khớp với ai nên không gây hại. Quy tắc: **dùng `NOT EXISTS`, đừng dùng `NOT IN` với subquery**. (`IN` thì an toàn hơn: `1 IN (1, 3, NULL)` vẫn là TRUE; còn `5 IN (1, 3, NULL)` là UNKNOWN, cũng bị loại như FALSE nên kết quả không sai.)

Bẫy này đặc biệt hiểm vì nó **xuất hiện muộn**: lúc viết code chưa có vé mời nào, truy vấn chạy đúng; vài tháng sau có một booking `hold_id` NULL, báo cáo đột nhiên trống trơn.

### 5.6. Chọn cách nào?

| Câu hỏi | Nên dùng |
|---|---|
| "Có hay không?" | `EXISTS` / `NOT EXISTS` |
| "Thuộc một danh sách nhỏ, không có NULL" | `IN` |
| "Cần cột từ bảng kia trong kết quả" | `JOIN` |
| "Cần kết quả trung gian có tên, dùng lại nhiều lần" | CTE (mục 8) |

Về hiệu năng: planner của PostgreSQL thường biến `IN`/`EXISTS` thành **semi-join** và `NOT EXISTS` thành **anti-join** (bạn sẽ thấy chữ `Semi Join`, `Anti Join` trong plan). Vì vậy đừng chọn theo tin đồn "EXISTS luôn nhanh hơn IN"; hãy chọn theo **nghĩa** cho rõ, rồi đo bằng `EXPLAIN ANALYZE` nếu nghi ngờ.

---

## 6. GROUP BY, HAVING và hàm tổng hợp

### 6.1. Bảng trạng thái ghế

```sql
SELECT event_id, status, COUNT(*)
FROM seats
GROUP BY event_id, status
ORDER BY event_id, status;
```

| event_id | status | count |
|---|---|---|
| 1 | AVAILABLE | 3 |
| 1 | BOOKED | 4 |
| 1 | HELD | 1 |
| 2 | AVAILABLE | 3 |
| 2 | BOOKED | 1 |
| 3 | AVAILABLE | 2 |

Kết quả "dọc": mỗi cặp (sự kiện, trạng thái) một dòng. API sơ đồ ghế thường muốn "ngang": mỗi sự kiện một dòng. Dùng **`FILTER`**:

```sql
SELECT event_id,
       COUNT(*)                                      AS tong,
       COUNT(*) FILTER (WHERE status = 'AVAILABLE')  AS trong,
       COUNT(*) FILTER (WHERE status = 'BOOKED')     AS da_ban,
       ROUND(100.0 * COUNT(*) FILTER (WHERE status = 'BOOKED') / COUNT(*), 1) AS pct_ban
FROM seats
GROUP BY event_id
ORDER BY event_id;
```

| event_id | tong | trong | da_ban | pct_ban |
|---|---|---|---|---|
| 1 | 8 | 3 | 4 | 50.0 |
| 2 | 4 | 3 | 1 | 25.0 |
| 3 | 2 | 2 | 0 | 0.0 |

Hai chi tiết:
- `FILTER (WHERE ...)` là cú pháp chuẩn SQL mà PostgreSQL hỗ trợ. Ở database không có `FILTER`, viết `SUM(CASE WHEN status = 'BOOKED' THEN 1 ELSE 0 END)`.
- `100.0 * ...` thay vì `100 * ...`: chia hai số nguyên trong PostgreSQL là **chia nguyên** (`1 / 4 = 0`). Nhân với `100.0` (kiểu `numeric`) trước để có phần thập phân.

### 6.2. WHERE hay HAVING?

```sql
SELECT customer_id, COUNT(*) AS so_booking
FROM bookings
GROUP BY customer_id
HAVING COUNT(*) > 1;
```

Kết quả: `u1 | 2`.

| | WHERE | HAVING |
|---|---|---|
| Lọc | Từng dòng, **trước** khi gom | Từng nhóm, **sau** khi gom |
| Dùng được hàm tổng hợp? | Không | Có |
| Ví dụ | `status = 'CONFIRMED'` | `SUM(total_amount) >= 2000000` |

Điều kiện nào lọc được ở WHERE thì **đặt ở WHERE**: loại dòng sớm thì bước gom nhóm phải làm ít việc hơn.

### 6.3. Các hàm tổng hợp và NULL

| Hàm | Ý nghĩa | Với NULL |
|---|---|---|
| `COUNT(*)` | Số dòng | Đếm cả dòng có NULL |
| `COUNT(cot)` | Số giá trị khác NULL | Bỏ qua NULL |
| `COUNT(DISTINCT cot)` | Số giá trị khác nhau | Bỏ qua NULL |
| `SUM`, `AVG`, `MIN`, `MAX` | Như tên | Bỏ qua NULL; tập rỗng (hoặc toàn NULL) cho ra **NULL**, không phải 0 |
| `string_agg(cot, ', ')` | Nối chuỗi | Bỏ qua NULL |

```sql
SELECT COUNT(*) AS count_sao, COUNT(hold_id) AS count_hold_id,
       COUNT(DISTINCT customer_id) AS khach
FROM bookings;
```

| count_sao | count_hold_id | khach |
|---|---|---|
| 5 | 4 | 4 |

---

## 7. Window function: tính toán trên "hàng xóm" mà không gộp dòng

### 7.1. Vấn đề mà GROUP BY không giải được

Ban tổ chức muốn danh sách booking của Rock Night, **mỗi booking một dòng**, kèm cột "doanh thu cộng dồn đến thời điểm này". GROUP BY không làm được: nó **gộp** các dòng lại, mất chi tiết từng booking.

**Window function** giữ nguyên mọi dòng, và thêm một cột tính từ một "cửa sổ" (window) các dòng liên quan.

Ví dụ đời thường: bảng điểm của lớp. GROUP BY giống như chỉ báo "điểm trung bình lớp: 7,2". Window function giống như bảng điểm vẫn đủ từng học sinh, mỗi em có thêm cột "hạng trong lớp" và "chênh lệch so với trung bình lớp".

Cú pháp:

```sql
ham() OVER (PARTITION BY ... ORDER BY ... khung)
```

- `PARTITION BY`: chia dòng thành các nhóm độc lập (như GROUP BY nhưng không gộp). Bỏ đi thì cả bảng là một nhóm.
- `ORDER BY`: thứ tự các dòng **trong** mỗi nhóm.
- Khung (frame): với hàm như `SUM`, những dòng nào trong nhóm được tính (mục 7.4).

### 7.2. Xếp hạng ghế: ROW_NUMBER, RANK, DENSE_RANK

Xếp ghế của Jazz Day theo giá giảm dần:

```sql
SELECT s.code, z.base_price,
       ROW_NUMBER() OVER (ORDER BY z.base_price DESC, s.code) AS row_number,
       RANK()       OVER (ORDER BY z.base_price DESC)         AS rank,
       DENSE_RANK() OVER (ORDER BY z.base_price DESC)         AS dense_rank
FROM seats s JOIN zones z ON z.id = s.zone_id
WHERE s.event_id = 2
ORDER BY row_number;
```

| code | base_price | row_number | rank | dense_rank |
|---|---|---|---|---|
| A1 | 1500000 | 1 | 1 | 1 |
| A2 | 1500000 | 2 | 1 | 1 |
| B1 | 800000 | 3 | **3** | **2** |
| B2 | 800000 | 4 | 3 | 2 |

Khác nhau ở cách xử lý **đồng hạng** (cùng giá):

| Hàm | Đồng hạng thì | Hạng tiếp theo | Giống |
|---|---|---|---|
| `ROW_NUMBER` | Vẫn đánh số khác nhau | Liên tục 1, 2, 3, 4 | Số thứ tự trong danh sách |
| `RANK` | Cùng hạng | **Nhảy cóc**: 1, 1, 3 | Xếp hạng thi đấu: hai người đồng nhất thì không có hạng nhì |
| `DENSE_RANK` | Cùng hạng | Không nhảy: 1, 1, 2 | "Mức giá thứ mấy" |

**Cẩn thận với `ROW_NUMBER` khi đồng hạng:** nếu chỉ `ORDER BY z.base_price DESC`, thứ tự giữa A1 và A2 là **không xác định**; hôm nay A1 số 1, mai có thể A2 số 1. Luôn thêm cột phá hòa (tiebreaker) duy nhất như `s.code` hoặc `id` khi cần kết quả ổn định (test, phân trang).

### 7.3. Top-N mỗi nhóm: "ghế trống tốt nhất của mỗi sự kiện"

"Tốt nhất" ở đây: giá cao nhất (khu tốt nhất), rồi hàng gần sân khấu nhất, rồi số ghế nhỏ nhất.

```sql
SELECT event_id, code, base_price
FROM (
  SELECT s.event_id, s.code, z.base_price,
         ROW_NUMBER() OVER (
           PARTITION BY s.event_id
           ORDER BY z.base_price DESC, s.row_letter, s.seat_no
         ) AS rn
  FROM seats s JOIN zones z ON z.id = s.zone_id
  WHERE s.status = 'AVAILABLE'
) t
WHERE rn = 1
ORDER BY event_id;
```

Bên trong subquery, trước khi lọc:

| event_id | code | base_price | rn |
|---|---|---|---|
| 1 | A4 | 1500000 | 1 |
| 1 | B1 | 800000 | 2 |
| 1 | B4 | 800000 | 3 |
| 2 | A2 | 1500000 | 1 |
| 2 | B1 | 800000 | 2 |
| 2 | B2 | 800000 | 3 |
| 3 | A1 | 600000 | 1 |
| 3 | A2 | 600000 | 2 |

`PARTITION BY s.event_id` làm số đếm **bắt đầu lại từ 1** ở mỗi sự kiện. Sau `WHERE rn = 1`:

| event_id | code | base_price |
|---|---|---|
| 1 | A4 | 1500000 |
| 2 | A2 | 1500000 |
| 3 | A1 | 600000 |

Vì sao phải bọc subquery? Vì window function chạy **sau** WHERE (mục 3), nên `WHERE ROW_NUMBER() OVER (...) = 1` là lỗi. Muốn top-3 mỗi sự kiện thì đổi thành `rn <= 3`.

PostgreSQL còn có cú pháp riêng `DISTINCT ON` cho trường hợp top-1, ngắn hơn nhưng không chuẩn SQL:

```sql
SELECT DISTINCT ON (s.event_id) s.event_id, s.code, z.base_price
FROM seats s JOIN zones z ON z.id = s.zone_id
WHERE s.status = 'AVAILABLE'
ORDER BY s.event_id, z.base_price DESC, s.row_letter, s.seat_no;
```

Cho ra đúng bảng trên: với mỗi `event_id`, giữ dòng **đầu tiên** theo `ORDER BY`.

### 7.4. Doanh thu cộng dồn (running total) và khung cửa sổ

```sql
SELECT b.id, b.created_at::time AS gio, b.total_amount,
       SUM(b.total_amount) OVER (ORDER BY b.created_at) AS cong_don
FROM bookings b
WHERE b.event_id = 1 AND b.status = 'CONFIRMED'
ORDER BY b.created_at;
```

| id | gio | total_amount | cong_don |
|---|---|---|---|
| 1 | 20:04:00 | 3000000 | 3000000 |
| 2 | 20:06:00 | 800000 | 3800000 |
| 5 | 21:00:00 | 0 | 3800000 |

Thêm `ORDER BY` vào `OVER` biến `SUM` thành tổng **từ đầu đến dòng hiện tại**. Bỏ `ORDER BY` thì mỗi dòng nhận tổng của cả nhóm. Kết hợp cả hai để tính tỉ lệ đóng góp:

```sql
SELECT b.event_id, b.id, b.total_amount,
       SUM(b.total_amount) OVER (PARTITION BY b.event_id ORDER BY b.created_at) AS cong_don,
       SUM(b.total_amount) OVER (PARTITION BY b.event_id) AS tong_su_kien,
       ROUND(100.0 * b.total_amount
             / SUM(b.total_amount) OVER (PARTITION BY b.event_id), 1) AS pct
FROM bookings b
WHERE b.status = 'CONFIRMED'
ORDER BY b.event_id, b.created_at;
```

| event_id | id | total_amount | cong_don | tong_su_kien | pct |
|---|---|---|---|---|---|
| 1 | 1 | 3000000 | 3000000 | 3800000 | 78.9 |
| 1 | 2 | 800000 | 3800000 | 3800000 | 21.1 |
| 1 | 5 | 0 | 3800000 | 3800000 | 0.0 |
| 2 | 3 | 1500000 | 1500000 | 1500000 | 100.0 |

**Bẫy khung mặc định: RANGE và các dòng "ngang hàng".** Khi có `ORDER BY`, khung mặc định là `RANGE BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW`. Chữ **RANGE** nghĩa là "mọi dòng có giá trị `ORDER BY` **nhỏ hơn hoặc bằng** dòng hiện tại", tức các dòng **đồng giá trị** (peer) được cộng **cùng lúc**. Thử cộng dồn theo **ngày**:

```sql
SELECT b.id, b.created_at::date AS ngay, b.total_amount,
       SUM(b.total_amount) OVER (ORDER BY b.created_at::date) AS range_mac_dinh,
       SUM(b.total_amount) OVER (ORDER BY b.created_at::date, b.id
            ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)   AS rows_frame
FROM bookings b
WHERE b.status = 'CONFIRMED'
ORDER BY b.created_at::date, b.id;
```

| id | ngay | total_amount | range_mac_dinh | rows_frame |
|---|---|---|---|---|
| 1 | 2027-02-01 | 3000000 | **3800000** | 3000000 |
| 2 | 2027-02-01 | 800000 | 3800000 | 3800000 |
| 5 | 2027-02-01 | 0 | 3800000 | 3800000 |
| 3 | 2027-02-02 | 1500000 | 5300000 | 5300000 |

Ba booking ngày 01/02 là peer của nhau, nên với RANGE cả ba nhận ngay tổng của cả ngày. Muốn cộng dồn **từng dòng**, khai báo `ROWS` và thêm cột phá hòa vào `ORDER BY`. Kết quả nào đúng tùy câu hỏi: "doanh thu tích lũy **đến hết ngày**" thì RANGE đúng; "sau mỗi booking" thì ROWS đúng.

### 7.5. "Gaps and islands": tìm đoạn ghế trống liền nhau

Đây là bài toán SEAT-05 ở M0 (bạn làm bằng sliding window trong Java, [G0.13](../gd0-nen-tang/13-ky-thuat-giai-thuat.md)), giờ làm ngay trong database.

Lấy một hàng C giả định, 8 ghế:

```
 Số ghế:      1  2  3  4  5  6  7  8
 Trạng thái:  .  .  .  X  .  .  H  .        (. trống, X đã bán, H đang giữ)
```

**Mẹo:** chỉ lấy ghế trống, đánh số thứ tự liên tục `rn`. Trong một đoạn liền nhau, `seat_no` và `rn` **cùng tăng 1**, nên hiệu `seat_no − rn` **không đổi**. Gặp chỗ đứt (ghế bị bán), `seat_no` nhảy cóc còn `rn` thì không, nên hiệu tăng lên.

```sql
WITH hang_c(seat_no, status) AS (
  VALUES (1,'AVAILABLE'),(2,'AVAILABLE'),(3,'AVAILABLE'),(4,'BOOKED'),
         (5,'AVAILABLE'),(6,'AVAILABLE'),(7,'HELD'),(8,'AVAILABLE')
), free AS (
  SELECT seat_no,
         ROW_NUMBER() OVER (ORDER BY seat_no)           AS rn,
         seat_no - ROW_NUMBER() OVER (ORDER BY seat_no) AS grp
  FROM hang_c
  WHERE status = 'AVAILABLE'
)
SELECT * FROM free;
```

| seat_no | rn | grp |
|---|---|---|
| 1 | 1 | 0 |
| 2 | 2 | 0 |
| 3 | 3 | 0 |
| 5 | 4 | **1** |
| 6 | 5 | 1 |
| 8 | 6 | **2** |

Mỗi giá trị `grp` là một "hòn đảo" ghế trống liền nhau. Gom theo `grp`:

```sql
-- (cùng hai CTE hang_c, free như trên)
SELECT MIN(seat_no) AS tu, MAX(seat_no) AS den, COUNT(*) AS so_ghe
FROM free GROUP BY grp ORDER BY tu;
```

| tu | den | so_ghe |
|---|---|---|
| 1 | 3 | 3 |
| 5 | 6 | 2 |
| 8 | 8 | 1 |

Trên dữ liệu thật, thêm `PARTITION BY event_id, row_letter` để mỗi hàng của mỗi sự kiện đếm riêng, và `HAVING COUNT(*) >= k` để chỉ lấy đoạn đủ dài:

```sql
WITH free AS (
  SELECT event_id, row_letter, seat_no,
         seat_no - ROW_NUMBER() OVER (PARTITION BY event_id, row_letter
                                      ORDER BY seat_no) AS grp
  FROM seats
  WHERE status = 'AVAILABLE'
)
SELECT event_id, row_letter, MIN(seat_no) AS tu, MAX(seat_no) AS den, COUNT(*) AS so_ghe
FROM free
GROUP BY event_id, row_letter, grp
HAVING COUNT(*) >= 2
ORDER BY event_id, row_letter, tu;
```

| event_id | row_letter | tu | den | so_ghe |
|---|---|---|---|---|
| 2 | B | 1 | 2 | 2 |
| 3 | A | 1 | 2 | 2 |

Rock Night không có đoạn nào từ 2 ghế, khớp với kết quả self-join ở mục 4.6.

### 7.6. LAG/LEAD và bảng tổng hợp

```sql
SELECT id, created_at::time AS gio,
       created_at - LAG(created_at) OVER (ORDER BY created_at) AS cach_nhau
FROM bookings WHERE event_id = 1 ORDER BY created_at;
```

| id | gio | cach_nhau |
|---|---|---|
| 1 | 20:04:00 | `NULL` |
| 4 | 20:05:00 | 00:01:00 |
| 2 | 20:06:00 | 00:01:00 |
| 5 | 21:00:00 | 00:54:00 |

`LAG` lấy giá trị dòng **trước**, `LEAD` lấy dòng **sau**. Dòng đầu không có dòng trước nên ra `NULL`. Ứng dụng ở M8: phát hiện bot (một khách tạo booking cách nhau vài mili giây).

| Hàm | Dùng cho |
|---|---|
| `ROW_NUMBER()` | Đánh số; top-N mỗi nhóm; loại bản trùng (giữ `rn = 1`) |
| `RANK()`, `DENSE_RANK()` | Xếp hạng có đồng hạng |
| `LAG()`, `LEAD()` | So với dòng trước/sau |
| `SUM/AVG/COUNT(...) OVER` | Cộng dồn, trung bình trượt, tỉ lệ trên tổng |
| `FIRST_VALUE`, `LAST_VALUE` | Giá trị đầu/cuối cửa sổ (cẩn thận khung mặc định với `LAST_VALUE`: nó chỉ tới dòng hiện tại) |

> ✅ **Tự kiểm tra 7:** (a) Với dãy giá 1500000, 1500000, 800000, 800000, 600000 (giảm dần), `RANK` và `DENSE_RANK` của dòng cuối là bao nhiêu? (b) Vì sao không viết được `WHERE RANK() OVER (...) = 1`?
> <details><summary>Đáp án</summary>(a) RANK = 5 (có 4 dòng đứng trước), DENSE_RANK = 3 (mức giá thứ ba). (b) Window function được tính sau bước WHERE; phải tính trong subquery/CTE rồi lọc ở câu ngoài.</details>

---

## 8. CTE (`WITH`): đặt tên cho từng bước

### 8.1. Vấn đề: subquery lồng nhau khó đọc

Báo cáo "mỗi sự kiện: tổng ghế, đã bán, doanh thu" nếu viết bằng subquery lồng sẽ phải đọc từ trong ra ngoài. CTE (Common Table Expression) cho bạn viết **từ trên xuống**, mỗi bước có tên, giống khai báo biến trung gian trong Java:

```sql
WITH revenue AS (                    -- bước 1: doanh thu mỗi sự kiện
  SELECT event_id, SUM(total_amount) AS doanh_thu
  FROM bookings WHERE status = 'CONFIRMED'
  GROUP BY event_id
),
capacity AS (                        -- bước 2: sức chứa mỗi sự kiện
  SELECT event_id, COUNT(*) AS tong_ghe,
         COUNT(*) FILTER (WHERE status = 'BOOKED') AS da_ban
  FROM seats GROUP BY event_id
)
SELECT e.name, c.tong_ghe, c.da_ban, COALESCE(r.doanh_thu, 0) AS doanh_thu
FROM events e
JOIN capacity c     ON c.event_id = e.id
LEFT JOIN revenue r ON r.event_id = e.id     -- Pop Gala không có doanh thu
ORDER BY e.id;
```

| name | tong_ghe | da_ban | doanh_thu |
|---|---|---|---|
| Rock Night | 8 | 4 | 3800000 |
| Jazz Day | 4 | 1 | 1500000 |
| Pop Gala | 2 | 0 | 0 |

Để ý cách này **tránh luôn bẫy fan-out** (mục 4.5): mỗi CTE gom nhóm riêng về một dòng mỗi sự kiện, rồi mới JOIN.

### 8.2. Bên trong: CTE có làm chậm không?

Trước PostgreSQL 12, CTE luôn được tính riêng và lưu kết quả tạm (hay gọi là "optimization fence", hàng rào tối ưu): planner không đẩy được điều kiện lọc từ ngoài vào trong CTE. Từ **PostgreSQL 12**, CTE **không đệ quy, không có tác dụng phụ, và chỉ được tham chiếu một lần** sẽ được "gộp" (inline) vào câu chính, tối ưu như subquery bình thường. Bạn có thể ép hành vi bằng `WITH x AS MATERIALIZED (...)` hoặc `AS NOT MATERIALIZED (...)`. Nếu đọc bài viết cũ nói "CTE trong PostgreSQL chậm", hãy xem bài đó viết cho phiên bản nào.

### 8.3. CTE đệ quy

`WITH RECURSIVE` gồm phần **khởi đầu** và phần **lặp**, nối bằng `UNION ALL`. Phần lặp tham chiếu chính CTE, chạy tới khi không sinh thêm dòng nào:

```sql
WITH RECURSIVE n(seat_no) AS (
  SELECT 1                                       -- khởi đầu
  UNION ALL
  SELECT seat_no + 1 FROM n WHERE seat_no < 5    -- lặp
)
SELECT seat_no FROM n;      -- 1, 2, 3, 4, 5
```

Dãy số thì `generate_series` gọn hơn. CTE đệ quy thật sự cần khi dữ liệu có dạng **cây hoặc đồ thị** lưu trong bảng: danh mục cha–con, khu con trong khu lớn (nếu M2 thiết kế zone lồng nhau), quan hệ giới thiệu bạn bè. Luôn có điều kiện dừng; quên nó là vòng lặp vô hạn.

### 8.4. CTE ghi dữ liệu: hết hạn hold và nhả ghế trong một câu

PostgreSQL cho phép `INSERT/UPDATE/DELETE ... RETURNING` trong CTE. Đây là phiên bản SQL của `expireHolds` (SEAT-03):

```sql
WITH expired AS (
  UPDATE holds SET status = 'EXPIRED'
  WHERE status = 'ACTIVE' AND expires_at <= '2027-02-01 21:10+07'
  RETURNING id
)
UPDATE seats
SET status = 'AVAILABLE', hold_id = NULL, version = version + 1
WHERE hold_id IN (SELECT id FROM expired)
RETURNING event_id, code;
```

Kết quả: `1 | A3` (hold 5 của u5 hết hạn đúng 21:10, ghế A3 được nhả). Cả hai `UPDATE` nằm trong **một câu lệnh**, nên hoặc cùng thành công hoặc cùng thất bại. Vì sao điều đó quan trọng khi nhiều người chạy cùng lúc là chủ đề của [G4.06](06-transaction.md). (Muốn thử mà không làm hỏng dữ liệu mẫu: bọc trong `BEGIN; ... ROLLBACK;`.)

---

## 9. NULL: "không biết", không phải "rỗng"

### 9.1. Logic ba giá trị

`NULL` nghĩa là **giá trị không biết** (hoặc không áp dụng). Sân khấu Lan Anh có `city = NULL`: không phải "thành phố rỗng", mà là "chưa biết ở thành phố nào".

Hệ quả: so sánh với một thứ không biết thì kết quả cũng **không biết**. SQL có ba giá trị logic: `TRUE`, `FALSE`, `UNKNOWN`.

| Biểu thức | Kết quả | Lý do |
|---|---|---|
| `NULL = NULL` | UNKNOWN | Hai thứ không biết có bằng nhau không? Không biết |
| `NULL <> 1` | UNKNOWN | |
| `NULL + 1` | NULL | |
| `'x' \|\| NULL` | NULL | Nối chuỗi với NULL ra NULL (`concat('x', NULL)` thì ra `'x'`) |
| `NULL AND FALSE` | **FALSE** | Dù NULL là gì, AND với FALSE vẫn FALSE |
| `NULL OR TRUE` | **TRUE** | Dù NULL là gì, OR với TRUE vẫn TRUE |
| `NULL AND TRUE` | UNKNOWN | |

`WHERE` và `ON` chỉ giữ dòng có điều kiện là **TRUE**. UNKNOWN bị loại như FALSE. (`CHECK` constraint thì ngược lại: chỉ từ chối khi FALSE, UNKNOWN vẫn cho qua. Vì vậy `CHECK (x > 0)` không chặn được `x = NULL`; muốn chặn phải thêm `NOT NULL`.)

### 9.2. Năm bẫy NULL thường gặp

**Bẫy 1: `= NULL`**

```sql
SELECT name FROM venues WHERE city = NULL;    -- 0 dòng, LUÔN LUÔN
SELECT name FROM venues WHERE city IS NULL;   -- Sân khấu Lan Anh
```

**Bẫy 2: `<>` bỏ sót dòng NULL**

"Địa điểm không ở Hà Nội":

```sql
SELECT name, city FROM venues WHERE city <> 'Hà Nội';
```

Chỉ ra `Nhà hát Hòa Bình`. Sân khấu Lan Anh bị loại vì `NULL <> 'Hà Nội'` là UNKNOWN. Nếu ý bạn là "không biết thì cũng tính là không phải Hà Nội":

```sql
SELECT name, city FROM venues WHERE city IS DISTINCT FROM 'Hà Nội';
-- Nhà hát Hòa Bình | TP.HCM
-- Sân khấu Lan Anh | NULL
```

`IS DISTINCT FROM` coi NULL như một giá trị bình thường: `NULL IS DISTINCT FROM NULL` là FALSE, `NULL IS DISTINCT FROM 'Hà Nội'` là TRUE.

**Bẫy 3: `NOT IN` với NULL** (mục 5.5).

**Bẫy 4: SUM của tập rỗng là NULL, không phải 0**

```sql
SELECT SUM(total_amount) AS tong, COALESCE(SUM(total_amount), 0) AS tong_an_toan
FROM bookings WHERE event_id = 3;
```

| tong | tong_an_toan |
|---|---|
| `NULL` | 0 |

Pop Gala không có booking. Nếu Java đọc `tong` vào `BigDecimal` rồi gọi `.add(...)`, bạn nhận `NullPointerException`. `COALESCE(a, b)` trả về giá trị khác NULL đầu tiên.

**Bẫy 5: thứ tự sắp xếp của NULL.** Trong PostgreSQL, NULL được coi là **lớn hơn** mọi giá trị: `ORDER BY hold_id` đưa booking 5 (hold_id NULL) xuống **cuối**, `ORDER BY hold_id DESC` đưa nó lên **đầu**. Muốn khác thì ghi rõ `NULLS FIRST` / `NULLS LAST`. (Mỗi database làm khác nhau; MySQL coi NULL nhỏ nhất.)

### 9.3. NULL và ràng buộc UNIQUE

Mặc định, `UNIQUE` **cho phép nhiều dòng NULL** (vì NULL không bằng NULL). Ví dụ, nếu đặt `UNIQUE (hold_id)` trên `bookings`, nhiều vé mời với `hold_id` NULL vẫn được; đó thường là điều ta muốn. Từ PostgreSQL 15, `UNIQUE NULLS NOT DISTINCT` đổi hành vi này nếu cần.

### 9.4. Thiết kế để ít NULL

Cách tốt nhất tránh bẫy NULL là **ít NULL**: cột nào bắt buộc thì khai `NOT NULL` ngay từ đầu (schema mẫu làm vậy với gần hết các cột). Chỉ để NULL khi "không biết / không áp dụng" là một trạng thái **có nghĩa nghiệp vụ**, như `bookings.hold_id` (vé mời) hay `seats.hold_id` (ghế không bị giữ). Ở phía Java, cột NULL được ánh xạ thành `Optional` hoặc kiểu có thể null; đừng để nó lan vào domain.

---

## 10. Hiệu năng và an toàn khi gọi SQL từ ứng dụng

### 10.1. Tham số hóa: chống SQL injection

```java
// ❌ Nối chuỗi người dùng nhập vào SQL (trích đoạn)
String sql = "SELECT * FROM events WHERE name = '" + input + "'";
// input = "x' OR '1'='1"  →  WHERE name = 'x' OR '1'='1'  → trả về MỌI sự kiện
```

```java
// ✅ Tham số hóa (trích đoạn, Spring JdbcClient ở M3)
List<String> names = jdbc.sql("SELECT name FROM events WHERE name ILIKE :q")
    .param("q", query + "%")
    .query(String.class)
    .list();
```

Với tham số, câu SQL và dữ liệu được gửi **tách rời** tới database. Dữ liệu không bao giờ được hiểu là mã SQL, nên không thể "phá" câu lệnh. Chi tiết ở [G8.01](../gd8-bao-mat/01-owasp.md).

### 10.2. N+1 query

Mục 1.2 đã thấy: 1 truy vấn lấy danh sách + N truy vấn cho từng phần tử. Cách sửa: một câu JOIN, hoặc một câu `WHERE id = ANY(:ids)` lấy hết phần phụ một lần. ORM (JPA/Hibernate) rất dễ sinh N+1 âm thầm khi bạn truy cập quan hệ "lazy" trong vòng lặp; bật log SQL khi phát triển để thấy nó.

### 10.3. Vài thói quen tốt

- Chỉ `SELECT` cột cần dùng. `SELECT *` kéo thêm dữ liệu thừa qua mạng, và ngăn database dùng "index-only scan" ([G4.05](05-index.md)).
- Phân trang sâu: `OFFSET 100000` vẫn phải đọc rồi bỏ 100.000 dòng. Dùng **keyset pagination**: `WHERE created_at < :last_seen ORDER BY created_at DESC LIMIT 20`.
- **Connection pool** (HikariCP, mặc định trong Spring Boot): mở một kết nối PostgreSQL tốn kém (mỗi kết nối là một process riêng phía server), pool giữ sẵn kết nối để dùng lại.
- Muốn biết câu SQL chạy thế nào: `EXPLAIN ANALYZE` ([G4.05](05-index.md)).

---

## 11. Luyện tập

### 11.1. Chuẩn bị

Cần Docker ([G6.01](../gd6-devops/01-docker.md)). Chạy PostgreSQL tạm thời:

```bash
docker run --name th-pg -e POSTGRES_PASSWORD=dev -d postgres:17
docker exec -it th-pg psql -U postgres
```

Trong `psql`: `CREATE DATABASE th;`, rồi `\c th`, rồi dán toàn bộ script ở **Phụ lục**. Gõ `\dt` thấy 7 bảng là xong. Học xong thì `docker rm -f th-pg`.

Tự viết truy vấn trước, chạy, **đối chiếu với kết quả mong đợi**. Chỉ mở lời giải khi kết quả không khớp mà bạn không tìm ra lý do sau 20 phút.

### 11.2. Các bài

| Bài | Đề | Kết quả mong đợi |
|---|---|---|
| 1 | Số vé `VALID` và doanh thu (cộng `tickets.price`) theo **khu** của Rock Night, doanh thu giảm dần | `VIP | 2 | 3000000`, `Standard | 2 | 800000` |
| 2 | Khách nào có booking `CONFIRMED` ở **cả** Rock Night và Jazz Day? | `u1` |
| 3 | Địa điểm nào chưa có sự kiện nào? Viết **hai** cách: LEFT JOIN và NOT EXISTS | `Sân khấu Lan Anh` |
| 4 | Booking mới nhất của mỗi khách (mọi trạng thái), kết quả xác định kể cả khi trùng giờ | `g1→5`, `u1→3`, `u2→2`, `u3→4` |
| 5 | Mỗi booking `CONFIRMED`: id, `total_amount`, số vé `VALID` (không được đếm trùng tiền) | `1|3000000|2`, `2|800000|1`, `3|1500000|1`, `5|0|1` |
| 6 | Số ghế **trống** theo từng khu của từng sự kiện, kể cả khu có 0 ghế trống (khu thuộc địa điểm, ghế thuộc sự kiện) | Xem lời giải |
| 7 | Một bạn viết `SELECT name FROM venues WHERE city NOT IN ('Hà Nội', NULL)`. Kết quả là gì và vì sao? | 0 dòng |

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** đi từ `tickets` → `seats` (lấy `zone_id`, `event_id`) → `zones` (lấy tên khu). Lọc `t.status = 'VALID'`.
- **Bài 2:** gom theo `customer_id`, đếm **số sự kiện khác nhau**.
- **Bài 4:** `ROW_NUMBER() OVER (PARTITION BY customer_id ORDER BY created_at DESC, ...)`. Cột phá hòa là gì?
- **Bài 5:** gom `tickets` trước (derived table hoặc CTE) rồi mới JOIN.
- **Bài 6:** sinh mọi cặp (sự kiện, khu của địa điểm tổ chức sự kiện) trước, rồi LEFT JOIN sang ghế trống. Điều kiện `status = 'AVAILABLE'` đặt ở đâu?

</details>

<details>
<summary>🔑 Lời giải Bài 1–4</summary>

```sql
-- Bài 1
SELECT z.name AS zone, COUNT(*) AS so_ve, SUM(t.price) AS doanh_thu
FROM tickets t
JOIN seats s ON s.id = t.seat_id
JOIN zones z ON z.id = s.zone_id
WHERE s.event_id = 1 AND t.status = 'VALID'
GROUP BY z.id, z.name
ORDER BY doanh_thu DESC;
```

Standard có 2 vé (B3 giá 800.000 và B2 vé mời giá 0) nên doanh thu 800.000. Cộng `tickets.price` ở đây không bị fan-out vì mỗi vé xuất hiện đúng một lần.

```sql
-- Bài 2
SELECT customer_id
FROM bookings
WHERE status = 'CONFIRMED' AND event_id IN (1, 2)
GROUP BY customer_id
HAVING COUNT(DISTINCT event_id) = 2;
```

`COUNT(*) = 2` sẽ sai nếu một khách có 2 booking ở cùng Rock Night. Phải là `COUNT(DISTINCT event_id)`.

```sql
-- Bài 3, cách 1
SELECT v.name FROM venues v
LEFT JOIN events e ON e.venue_id = v.id
WHERE e.id IS NULL;

-- Bài 3, cách 2
SELECT v.name FROM venues v
WHERE NOT EXISTS (SELECT 1 FROM events e WHERE e.venue_id = v.id);
```

```sql
-- Bài 4
SELECT customer_id, id, created_at
FROM (
  SELECT b.*, ROW_NUMBER() OVER (PARTITION BY customer_id
                                 ORDER BY created_at DESC, id DESC) AS rn
  FROM bookings b
) t
WHERE rn = 1
ORDER BY customer_id;
```

`id DESC` là cột phá hòa: nếu hai booking của cùng một khách trùng `created_at`, kết quả vẫn xác định. Cách ngắn hơn trong PostgreSQL: `SELECT DISTINCT ON (customer_id) customer_id, id, created_at FROM bookings ORDER BY customer_id, created_at DESC, id DESC`.

</details>

<details>
<summary>🔑 Lời giải Bài 5–7</summary>

```sql
-- Bài 5
SELECT b.id, b.total_amount, COALESCE(t.so_ve, 0) AS so_ve
FROM bookings b
LEFT JOIN (
  SELECT booking_id, COUNT(*) AS so_ve
  FROM tickets WHERE status = 'VALID'
  GROUP BY booking_id
) t ON t.booking_id = b.id
WHERE b.status = 'CONFIRMED'
ORDER BY b.id;
```

LEFT JOIN và `COALESCE` để booking không có vé hợp lệ (nếu có) vẫn hiện với 0 vé.

```sql
-- Bài 6
SELECT e.name AS event, z.name AS zone,
       COUNT(s.id) AS ghe_trong
FROM events e
JOIN zones z ON z.venue_id = e.venue_id                -- mọi khu của địa điểm
LEFT JOIN seats s ON s.event_id = e.id
                 AND s.zone_id = z.id
                 AND s.status = 'AVAILABLE'             -- trong ON, không phải WHERE
GROUP BY e.id, e.name, z.id, z.name
ORDER BY e.id, z.id;
```

Kết quả mong đợi:

| event | zone | ghe_trong |
|---|---|---|
| Rock Night | VIP | 1 |
| Rock Night | Standard | 2 |
| Jazz Day | VIP | 1 |
| Jazz Day | Standard | 2 |
| Pop Gala | Standard | 2 |

Với dữ liệu mẫu, mọi khu đều còn ít nhất một ghế trống, nên đặt `s.status = 'AVAILABLE'` ở WHERE **cũng ra cùng kết quả**, và bạn không phát hiện được lỗi. Hãy thử: `BEGIN; UPDATE seats SET status = 'BOOKED' WHERE id = 4;` (bán nốt A4, ghế VIP trống cuối cùng của Rock Night), chạy lại cả hai cách, rồi `ROLLBACK;`. Cách đặt trong `ON` cho `Rock Night | VIP | 0`; cách đặt trong WHERE làm dòng `Rock Night | VIP` **biến mất** (bẫy 1 ở mục 4.4). Bài học phụ: dữ liệu test phải có cả trường hợp "0".

**Bài 7:** 0 dòng. `city NOT IN ('Hà Nội', NULL)` = `city <> 'Hà Nội' AND city <> NULL`. Vế sau luôn UNKNOWN, nên cả biểu thức không bao giờ là TRUE. Lan Anh (city NULL) càng bị loại vì vế trước cũng UNKNOWN.

</details>

### 11.3. Làm xong thì tự hỏi lại

1. Ở bài 6, vì sao `JOIN zones z ON z.venue_id = e.venue_id` mà không phải JOIN qua `seats`?
2. Truy vấn ở mục 7.3 có dùng được `RANK()` thay `ROW_NUMBER()` không? Khi nào kết quả khác?
3. Một đồng nghiệp nói: "CTE luôn chậm hơn subquery trong PostgreSQL". Bạn trả lời thế nào?

<details>
<summary>Đáp án</summary>

1. Vì muốn có **mọi** khu, kể cả khu không có ghế trống nào. Đi từ `seats` thì khu không còn ghế trống sẽ không bao giờ xuất hiện. Đây là kỹ thuật "dựng khung trước, đổ dữ liệu sau" (cùng ý tưởng với CROSS JOIN ở mục 4.6).
2. Với `ORDER BY base_price DESC, row_letter, seat_no` thì không có hai ghế nào đồng hạng (hàng + số là duy nhất trong sự kiện), nên `RANK` cho cùng kết quả. Nếu chỉ `ORDER BY base_price DESC`, `RANK() = 1` trả về **mọi** ghế trống cùng giá cao nhất (có thể nhiều ghế mỗi sự kiện), còn `ROW_NUMBER() = 1` trả đúng một ghế nhưng là ghế nào thì không xác định.
3. Đúng với PostgreSQL 11 trở về trước. Từ PostgreSQL 12, CTE không đệ quy, không có tác dụng phụ, tham chiếu một lần được inline như subquery. Nếu nghi ngờ, so plan bằng `EXPLAIN ANALYZE` thay vì tin quy tắc chung.

</details>

---

## 12. Áp dụng vào TicketHub (M3)

Ở M3, TicketHub có REST API và PostgreSQL ([roadmap, mục các mốc](../../SWE-Roadmap.md)). Phần này không viết sẵn code; nó đi qua các **quyết định** bạn sẽ phải đưa ra.

### 12.1. Quyết định 1: tính ở database hay ở Java?

| Việc | Ở đâu | Lý do |
|---|---|---|
| Lọc, nối, gom nhóm, xếp hạng trên nhiều dòng (báo cáo, sơ đồ ghế) | **SQL** | Chỉ trả về kết quả; tránh N+1 và kéo dữ liệu thừa |
| Luật nghiệp vụ trên **một aggregate** (giữ ghế tất cả hoặc không, chuyển trạng thái hợp lệ) | **Java (domain)** | Test được không cần DB; là nơi duy nhất định nghĩa luật ([G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)) |
| Bất biến tuyệt đối (một ghế không có hai vé hợp lệ) | **Cả hai**: domain kiểm tra, DB có ràng buộc làm lớp bảo vệ cuối | [G4.06](06-transaction.md) |

Domain M0 (`Seat`, `SeatStatus`, `SeatCode`) giữ nguyên ở M3. SQL nằm ở tầng `infrastructure` (adapter), phía sau một **port** ở `application/port`. Truy vấn báo cáo chỉ đọc có thể trả thẳng record DTO, không cần đi qua domain.

### 12.2. Quyết định 2: các truy vấn M3 cần có

| API (dự kiến) | Kỹ thuật trong bài |
|---|---|
| `GET /events/{id}/seats`: sơ đồ ghế | JOIN `seats`–`zones`, mục 4.3 |
| `GET /events/{id}/seats/suggest?count=k`: k ghế liền nhau tốt nhất | Gaps and islands + `HAVING COUNT(*) >= k` + sắp theo "độ tốt", mục 7.3 và 7.5 |
| `GET /reports/events/{id}/revenue`: doanh thu theo khu, cộng dồn theo giờ | GROUP BY + window function, mục 6 và 7.4 |
| Job hết hạn hold | CTE ghi dữ liệu, mục 8.4 (hoặc Redis TTL theo roadmap, [G4.10](10-caching-redis.md)) |

### 12.3. Quyết định 3: mã ghế lưu thế nào?

Domain có `SeatCode` (hàng + số). Ở DB có ba phương án:

| Phương án | Ưu | Nhược |
|---|---|---|
| Chỉ lưu `code` dạng text `'A12'` | Đơn giản | Sắp xếp sai (`'A10' < 'A2'` theo chuỗi); tìm ghế liền nhau phải tách chuỗi |
| Chỉ lưu `row_letter`, `seat_no` | Sắp xếp, tính liền kề dễ | Mọi câu truy vấn phải tự ghép mã để hiển thị |
| **Cả hai, `code` là cột sinh** (`GENERATED ALWAYS AS (...) STORED`) | Có cả hai, không thể lệch nhau | Tốn thêm chút dung lượng |

Schema mẫu chọn phương án 3. Ghi lý do vào migration ([G4.08](08-migration.md)).

### 12.4. Test cần viết (M4, với Testcontainers, [G5.03](../gd5-kiem-thu/03-integration-test.md))

| # | Given (dữ liệu) | When | Then |
|---|---|---|---|
| 1 | Dữ liệu mẫu bài này | Lấy sơ đồ ghế Rock Night | 8 ghế, đúng trạng thái, ghế trống vẫn có mặt |
| 2 | Booking 1 có 2 vé | Báo cáo doanh thu Rock Night | 3.800.000, **không phải** 6.800.000 (bắt fan-out) |
| 3 | Pop Gala chưa có booking | Báo cáo doanh thu | Pop Gala hiện với 0, không phải `null`, không biến mất |
| 4 | Có booking vé mời `hold_id` NULL | Truy vấn "hold chưa thành booking" | Vẫn ra hold 5, 6 (bắt bẫy NOT IN) |
| 5 | Hàng C như mục 7.5 | Gợi ý 2 ghế liền nhau | Một đoạn nằm trong C1–C3 hoặc C5–C6 theo luật bạn chọn; không bao giờ chứa C4 hay C7 |
| 6 | Một khu bán hết ghế | Thống kê ghế trống theo khu | Khu đó hiện với 0 (bắt bẫy LEFT JOIN + WHERE) |
| 7 | Tên sự kiện chứa dấu `'` | Tìm kiếm theo tên | Không lỗi cú pháp (tham số hóa) |

### 12.5. Lời giải tham khảo

<details>
<summary>🔑 Truy vấn gợi ý k ghế liền nhau tốt nhất (chỉ mở sau khi tự làm)</summary>

```sql
WITH free AS (
  SELECT s.row_letter, s.seat_no, z.base_price,
         s.seat_no - ROW_NUMBER() OVER (PARTITION BY s.row_letter
                                        ORDER BY s.seat_no) AS grp
  FROM seats s
  JOIN zones z ON z.id = s.zone_id
  WHERE s.event_id = :eventId AND s.status = 'AVAILABLE'
),
islands AS (
  SELECT row_letter, MIN(seat_no) AS tu, COUNT(*) AS so_ghe, MIN(base_price) AS gia
  FROM free
  GROUP BY row_letter, grp
  HAVING COUNT(*) >= :k
)
SELECT row_letter, tu, tu + :k - 1 AS den
FROM islands
ORDER BY gia DESC, row_letter, tu      -- "tốt nhất": khu đắt nhất, hàng gần nhất, bên trái nhất
LIMIT 1;
```

Với Jazz Day (`eventId = 2`) và `k = 2`, kết quả là `B | 1 | 2`.

Lưu ý: ở mô hình M0 một hàng nằm trọn trong một khu (khu là dải hàng liên tiếp, xem glossary), nên `MIN(base_price)` trong một đảo chính là giá của khu đó. Nếu M2 cho phép một hàng thuộc nhiều khu, phải thêm `zone_id` vào `PARTITION BY` và `GROUP BY`.

</details>

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Nối chuỗi input vào SQL | SQL injection | Tham số hóa |
| Lọc bảng phải của LEFT JOIN trong WHERE | Dòng NULL bị loại, LEFT thành INNER (mục 4.4) | Đặt điều kiện vào `ON` |
| `SUM` cột của bảng "một" sau khi JOIN sang bảng "nhiều" | Fan-out, cộng trùng (mục 4.5) | Gom phía "nhiều" trước rồi JOIN, hoặc CTE riêng |
| `COUNT(*)` sau LEFT JOIN để đếm số con | Dòng NULL cũng được đếm thành 1 | `COUNT(cot_ben_phai)` |
| `NOT IN (subquery)` | Một NULL làm kết quả rỗng (mục 5.5) | `NOT EXISTS` |
| `= NULL`, `<> NULL` | Luôn UNKNOWN | `IS NULL`, `IS DISTINCT FROM` |
| Quên `COALESCE` cho `SUM` | Tập rỗng ra NULL, Java NPE | `COALESCE(SUM(x), 0)` |
| `ROW_NUMBER` không có cột phá hòa | Kết quả đổi giữa các lần chạy | Thêm `id` vào `ORDER BY` |
| Cộng dồn với khung mặc định khi có giá trị trùng | RANGE gộp các dòng ngang hàng (mục 7.4) | Khai báo `ROWS BETWEEN ...` |
| Chia số nguyên cho số nguyên để tính % | `1/4 = 0` | `100.0 * a / b` |
| N+1 query | Hàng nghìn lượt đi về | JOIN hoặc `= ANY(:ids)` |
| Tải hết về Java rồi lọc/đếm | Tốn mạng, bộ nhớ | Để database làm |

---

## 14. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> WHERE và HAVING khác nhau thế nào? Vì sao không dùng alias của SELECT trong WHERE được?</summary>

WHERE lọc từng dòng **trước** khi gom nhóm, không dùng được hàm tổng hợp. HAVING lọc từng nhóm **sau** khi gom nhóm. Thứ tự xử lý logic là FROM → WHERE → GROUP BY → HAVING → (window) → SELECT → ORDER BY → LIMIT; alias sinh ra ở SELECT, sau WHERE, nên WHERE chưa "thấy" nó. ORDER BY chạy sau SELECT nên dùng được alias.

</details>

<details>
<summary><b>Q2.</b> Một báo cáo doanh thu bỗng ra số gấp đôi sau khi ai đó thêm JOIN sang bảng vé. Chuyện gì xảy ra?</summary>

Fan-out: JOIN một–nhiều nhân bản dòng booking theo số vé, nên `SUM(total_amount)` cộng mỗi booking nhiều lần. Sửa bằng cách gom bảng vé theo `booking_id` trước (derived table/CTE) rồi mới JOIN, hoặc tính hai chỉ số trong hai CTE riêng rồi nối theo khóa chung. Cách phát hiện: so `COUNT(*)` trước và sau JOIN.

</details>

<details>
<summary><b>Q3.</b> Vì sao <code>NOT IN</code> có thể trả về rỗng? Viết lại thế nào?</summary>

`x NOT IN (a, b, NULL)` tương đương `x <> a AND x <> b AND x <> NULL`. Vế cuối là UNKNOWN, nên cả biểu thức không bao giờ TRUE, WHERE loại mọi dòng. Viết lại bằng `NOT EXISTS (SELECT 1 FROM ... WHERE ... = x)`, vốn không bị ảnh hưởng bởi NULL. Hoặc thêm `WHERE cot IS NOT NULL` vào subquery, nhưng cách này dễ quên.

</details>

<details>
<summary><b>Q4.</b> ROW_NUMBER, RANK, DENSE_RANK khác nhau thế nào? Lấy top-3 mỗi nhóm ra sao?</summary>

Với giá trị 100, 100, 90 (giảm dần): ROW_NUMBER cho 1, 2, 3 (không quan tâm đồng hạng); RANK cho 1, 1, 3 (nhảy cóc); DENSE_RANK cho 1, 1, 2. Top-3 mỗi nhóm: tính `ROW_NUMBER() OVER (PARTITION BY nhom ORDER BY ...)` trong subquery/CTE rồi lọc `rn <= 3` ở câu ngoài, vì window function không dùng được trong WHERE. Nếu muốn "top-3 kể cả đồng hạng" thì dùng RANK hoặc DENSE_RANK tùy định nghĩa.

</details>

<details>
<summary><b>Q5.</b> Tìm các đoạn số liên tiếp (ghế trống liền nhau, ngày đăng nhập liên tiếp) bằng SQL.</summary>

Gaps and islands: lọc các phần tử thuộc tập, tính `gia_tri - ROW_NUMBER() OVER (ORDER BY gia_tri)`. Trong một đoạn liên tiếp hiệu này không đổi, nên `GROUP BY` theo hiệu ra từng đoạn với `MIN`, `MAX`, `COUNT`. Với kiểu `date` trong PostgreSQL thì trừ số ngày: `ngay - (ROW_NUMBER() OVER (ORDER BY ngay))::int`.

</details>

<details>
<summary><b>Q6.</b> N+1 query là gì, phát hiện và sửa thế nào?</summary>

Lấy danh sách N phần tử bằng 1 truy vấn, rồi với mỗi phần tử chạy thêm 1 truy vấn lấy dữ liệu liên quan: tổng N+1 lượt đi về. Thường do ORM tải quan hệ "lazy" trong vòng lặp. Phát hiện: bật log SQL, đếm số truy vấn mỗi request, hoặc thấy cùng một câu có số lần gọi rất lớn trong `pg_stat_statements`. Sửa: JOIN (hoặc `JOIN FETCH`/entity graph trong JPA), hoặc gom thành một câu `WHERE id = ANY(:ids)`.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt

- Thứ tự logic: FROM/JOIN → WHERE → GROUP BY → HAVING → window → SELECT → DISTINCT → ORDER BY → LIMIT. Nhờ nó giải thích được lỗi alias và lỗi GROUP BY.
- LEFT JOIN: điều kiện của bảng phải đặt trong `ON`; đếm bằng `COUNT(cot)`. JOIN một–nhiều gây fan-out: gom trước rồi JOIN.
- Subquery: vô hướng, `IN`, `EXISTS` (tương quan), derived table. **Không dùng `NOT IN` với subquery.**
- `FILTER (WHERE ...)` cho bảng "ngang"; WHERE lọc dòng, HAVING lọc nhóm.
- Window function giữ nguyên dòng: `ROW_NUMBER/RANK/DENSE_RANK`, cộng dồn (cẩn thận RANGE và ROWS), top-N, gaps and islands.
- CTE đặt tên từng bước; từ PG 12 được inline; ghi dữ liệu được với `RETURNING`.
- NULL = không biết; ba giá trị logic; `IS NULL`, `IS DISTINCT FROM`, `COALESCE`.

### 15.2. Flashcard

| Hỏi | Đáp |
|---|---|
| WHERE chạy trước hay sau GROUP BY? | Trước |
| Vì sao `COUNT(*)` sau LEFT JOIN đếm sai? | Dòng toàn NULL vẫn là một dòng |
| Fan-out là gì? | JOIN một–nhiều nhân bản dòng phía "một" |
| `5 NOT IN (1, NULL)` bằng gì? | UNKNOWN (nên bị WHERE loại) |
| `SUM` của 0 dòng? | NULL |
| RANK của 100, 100, 90 (giảm dần)? | 1, 1, 3 |
| Khung mặc định khi có `ORDER BY` trong `OVER`? | `RANGE BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW` |
| Hiệu nào không đổi trong một đoạn số liên tiếp? | `gia_tri − ROW_NUMBER()` |
| NULL đứng đâu khi `ORDER BY ... ASC` trong PostgreSQL? | Cuối |

### 15.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bán vé (không biết lập trình): **"Vì sao báo cáo doanh thu tối qua ra gấp đôi, và anh đã sửa thế nào?"** Nếu bạn nói được bằng hình ảnh "phiếu booking bị photo thêm một bản cho mỗi vé", bạn đã hiểu fan-out.

### 15.4. Luyện thêm

| Nguồn | Phần nên làm |
|---|---|
| pgexercises.com | Các mục "Joins and Subqueries", "Aggregation" (có window function) |
| LeetCode Database | 176 Second Highest Salary (NULL khi không có), 184 Department Highest Salary (top-1 mỗi nhóm), 180 Consecutive Numbers (dãy liên tiếp), 185 Department Top Three Salaries (DENSE_RANK) |

---

## Phụ lục: script dữ liệu mẫu

Dán vào `psql` trên một database trống (PostgreSQL 12 trở lên, vì dùng cột sinh). Bài [G4.05](05-index.md) và [G4.06](06-transaction.md) dùng lại script này.

```sql
SET timezone = 'Asia/Ho_Chi_Minh';

CREATE TABLE venues (
  id   bigint PRIMARY KEY,
  name text   NOT NULL,
  city text                                  -- được phép NULL: chưa nhập thành phố
);

CREATE TABLE zones (
  id         bigint  PRIMARY KEY,
  venue_id   bigint  NOT NULL REFERENCES venues (id),
  name       text    NOT NULL,
  base_price numeric(12, 0) NOT NULL CHECK (base_price >= 0)   -- VND
);

CREATE TABLE events (
  id        bigint      PRIMARY KEY,
  venue_id  bigint      NOT NULL REFERENCES venues (id),
  name      text        NOT NULL,
  starts_at timestamptz NOT NULL
);

CREATE TABLE holds (
  id          bigint      PRIMARY KEY,
  event_id    bigint      NOT NULL REFERENCES events (id),
  customer_id text        NOT NULL,
  seat_count  int         NOT NULL CHECK (seat_count > 0),
  status      text        NOT NULL CHECK (status IN ('ACTIVE', 'CONFIRMED', 'EXPIRED')),
  expires_at  timestamptz NOT NULL
);

CREATE TABLE seats (
  id         bigint  PRIMARY KEY,
  event_id   bigint  NOT NULL REFERENCES events (id),
  zone_id    bigint  NOT NULL REFERENCES zones (id),
  row_letter char(1) NOT NULL,
  seat_no    int     NOT NULL,
  code       text    GENERATED ALWAYS AS (row_letter || seat_no) STORED,
  status     text    NOT NULL CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
  hold_id    bigint  REFERENCES holds (id),    -- chỉ có giá trị khi status = 'HELD'
  version    int     NOT NULL DEFAULT 0,
  UNIQUE (event_id, row_letter, seat_no)
);

CREATE TABLE bookings (
  id           bigint      PRIMARY KEY,
  event_id     bigint      NOT NULL REFERENCES events (id),
  customer_id  text        NOT NULL,
  hold_id      bigint      REFERENCES holds (id),   -- NULL: vé mời, không qua giữ ghế
  status       text        NOT NULL CHECK (status IN ('CONFIRMED', 'CANCELLED')),
  total_amount numeric(12, 0) NOT NULL,
  created_at   timestamptz NOT NULL
);

CREATE TABLE tickets (
  id         bigint PRIMARY KEY,
  booking_id bigint NOT NULL REFERENCES bookings (id),
  seat_id    bigint NOT NULL REFERENCES seats (id),
  code       text   NOT NULL UNIQUE,
  price      numeric(12, 0) NOT NULL,
  status     text   NOT NULL CHECK (status IN ('VALID', 'VOID'))
);

INSERT INTO venues VALUES
  (1, 'Nhà hát Hòa Bình', 'TP.HCM'),
  (2, 'Cung Văn hóa', 'Hà Nội'),
  (3, 'Sân khấu Lan Anh', NULL);

INSERT INTO zones VALUES
  (1, 1, 'VIP', 1500000),
  (2, 1, 'Standard', 800000),
  (3, 2, 'Standard', 600000);

INSERT INTO events VALUES
  (1, 1, 'Rock Night', '2027-03-01 20:00+07'),
  (2, 1, 'Jazz Day',   '2027-03-08 19:30+07'),
  (3, 2, 'Pop Gala',   '2027-04-10 20:00+07');

INSERT INTO holds VALUES
  (1, 1, 'u1', 2, 'CONFIRMED', '2027-02-01 20:12+07'),
  (2, 1, 'u3', 1, 'CONFIRMED', '2027-02-01 20:13+07'),
  (3, 1, 'u2', 1, 'CONFIRMED', '2027-02-01 20:14+07'),
  (4, 2, 'u1', 1, 'CONFIRMED', '2027-02-02 09:18+07'),
  (5, 1, 'u5', 1, 'ACTIVE',    '2027-02-01 21:10+07'),
  (6, 1, 'u4', 2, 'EXPIRED',   '2027-02-01 20:20+07');

INSERT INTO seats (id, event_id, zone_id, row_letter, seat_no, status, hold_id) VALUES
  (1,  1, 1, 'A', 1, 'BOOKED',    NULL),
  (2,  1, 1, 'A', 2, 'BOOKED',    NULL),
  (3,  1, 1, 'A', 3, 'HELD',      5),
  (4,  1, 1, 'A', 4, 'AVAILABLE', NULL),
  (5,  1, 2, 'B', 1, 'AVAILABLE', NULL),
  (6,  1, 2, 'B', 2, 'BOOKED',    NULL),
  (7,  1, 2, 'B', 3, 'BOOKED',    NULL),
  (8,  1, 2, 'B', 4, 'AVAILABLE', NULL),
  (9,  2, 1, 'A', 1, 'BOOKED',    NULL),
  (10, 2, 1, 'A', 2, 'AVAILABLE', NULL),
  (11, 2, 2, 'B', 1, 'AVAILABLE', NULL),
  (12, 2, 2, 'B', 2, 'AVAILABLE', NULL),
  (13, 3, 3, 'A', 1, 'AVAILABLE', NULL),
  (14, 3, 3, 'A', 2, 'AVAILABLE', NULL);

INSERT INTO bookings VALUES
  (1, 1, 'u1', 1,    'CONFIRMED', 3000000, '2027-02-01 20:04+07'),
  (2, 1, 'u2', 3,    'CONFIRMED',  800000, '2027-02-01 20:06+07'),
  (3, 2, 'u1', 4,    'CONFIRMED', 1500000, '2027-02-02 09:10+07'),
  (4, 1, 'u3', 2,    'CANCELLED',  800000, '2027-02-01 20:05+07'),
  (5, 1, 'g1', NULL, 'CONFIRMED',        0, '2027-02-01 21:00+07');

INSERT INTO tickets VALUES
  (1, 1, 1, 'T-0001', 1500000, 'VALID'),
  (2, 1, 2, 'T-0002', 1500000, 'VALID'),
  (3, 2, 7, 'T-0003',  800000, 'VALID'),
  (4, 3, 9, 'T-0004', 1500000, 'VALID'),
  (5, 4, 5, 'T-0005',  800000, 'VOID'),
  (6, 5, 6, 'T-0006',        0, 'VALID');
```

Ghi chú thiết kế: `status` dùng `text` + `CHECK` cho dễ đọc và dễ thêm giá trị bằng migration; PostgreSQL cũng có kiểu `ENUM` riêng, nhưng đổi tập giá trị của nó phiền hơn. Tiền dùng `numeric`, không dùng `float`, cùng lý do `Money` dùng `BigDecimal`.

## Đọc thêm

- Tài liệu PostgreSQL: chương "Queries" (các mục "Table Expressions", "WITH Queries"), mục "Window Functions" trong phần Tutorial, và "Window Function Calls" trong chương "SQL Syntax" (khung RANGE/ROWS).
- Markus Winand, *SQL Performance Explained* và trang use-the-index-luke.com (miễn phí); trang modern-sql.com của cùng tác giả về `FILTER`, window function, CTE.
- pgexercises.com: bài tập SQL trên PostgreSQL, có lời giải.
- Martin Kleppmann, *Designing Data-Intensive Applications*, chương 2 (mô hình dữ liệu và ngôn ngữ truy vấn): vì sao SQL là ngôn ngữ khai báo.
