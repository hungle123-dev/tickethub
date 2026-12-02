# G4.06 — Transaction và isolation level

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3) |
| **Thời lượng** | Đọc 90–120 phút · Luyện tập 2 giờ (hai cửa sổ `psql` chạy song song) |
| **Cần biết trước** | [G4.04 SQL nâng cao](04-sql.md) (schema mẫu, phụ lục) · [G0.15 Concurrency](../gd0-nen-tang/15-concurrency.md) (race condition, check-then-act) · [G0.17 Lý thuyết CSDL](../gd0-nen-tang/17-ly-thuyet-csdl.md) (ACID nhập môn) |
| **Dùng cho** | **M3**: chống bán trùng ghế bằng database · **M4**: test 100 người mua cùng 1 ghế · M8: Saga, Outbox |
| **Roadmap** | GĐ4 — Database: "Transaction, isolation level, các hiện tượng dirty/non-repeatable/phantom read" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** bốn chữ ACID bằng ví dụ xác nhận booking của TicketHub, và PostgreSQL thực hiện từng chữ bằng cơ chế gì.
2. **Viết** một transaction xác nhận booking nhiều bước, và **dự đoán** trạng thái dữ liệu khi một bước giữa chừng thất bại.
3. **Mô tả** MVCC (nhiều phiên bản dòng, snapshot) đủ để tự suy ra một transaction "nhìn thấy" gì.
4. **Dựng timeline hai phiên** cho năm hiện tượng: dirty read, non-repeatable read, phantom read, lost update, write skew; và nói chính xác mức isolation nào của PostgreSQL cho phép hiện tượng nào.
5. **Chọn** cách chống bán trùng ghế ở mức mặc định Read Committed: cập nhật có điều kiện, khóa dòng, ràng buộc, hoặc Serializable + retry, kèm cái giá của mỗi cách.
6. **Thiết kế** ranh giới transaction ở tầng ứng dụng: ngắn, không gọi dịch vụ ngoài, retry đúng lỗi.

## Bản đồ bài học

```
 1. Bài toán ──► 2. ACID ──► 3. Transaction trong SQL ──► 4. Bên trong: MVCC, snapshot
                                                                │
   7. Chống bán trùng ở Read Committed ◄── 6. RC thật sự cho phép gì ◄── 5. Isolation + 5 hiện tượng
        │
        ▼
   8. Serializable + retry ──► 9. Transaction ở ứng dụng ──► 10. Luyện tập ──► 11. Áp dụng M3/M4
                                                                                    │
                                    14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄──┘
```

---

## 1. Bài toán: xác nhận booking là bốn việc, không phải một

### 1.1. Tình huống

Khách u5 đang giữ ghế A3 của Rock Night (hold 5, xem dữ liệu mẫu ở [G4.04](04-sql.md)). u5 bấm "Thanh toán". Ở M3, use case `ConfirmBooking` phải làm **bốn** việc trên database:

```
 1. UPDATE seats    : A3  HELD → BOOKED
 2. UPDATE holds    : hold 5  ACTIVE → CONFIRMED
 3. INSERT bookings : booking mới cho u5
 4. INSERT tickets  : một vé cho A3
```

Hai câu hỏi:

**Câu hỏi 1: nếu server sập sau bước 2?** Ghế A3 đã `BOOKED`, hold đã `CONFIRMED`, nhưng **không có booking, không có vé**. Khách bị trừ tiền mà không có vé; ghế không bán được cho ai nữa. Dữ liệu ở trạng thái "nửa vời" mà không luật nghiệp vụ nào cho phép.

**Câu hỏi 2: nếu hai người làm cùng lúc?** Lúc 20:00:00.000 hai khách u6 và u7 cùng bấm giữ ghế A4. Cả hai request đọc thấy A4 `AVAILABLE`, cả hai ghi `HELD`. Ai giữ ghế?

### 1.2. Cách ngây thơ và vì sao hỏng

| Cách ngây thơ | Vì sao hỏng |
|---|---|
| Gửi 4 câu SQL lần lượt, câu nào lỗi thì viết code "hoàn tác" các câu trước | Code hoàn tác cũng có thể lỗi, hoặc server sập trước khi kịp hoàn tác |
| `synchronized` / `ReentrantLock` trong Java như CONC-02 | Chỉ khóa **trong một JVM**. Ở M8 có nhiều instance server chạy song song, mỗi instance một khóa riêng. Chưa kể script quản trị, job chạy nền cũng ghi vào cùng bảng |
| "Đọc trạng thái trước, thấy `AVAILABLE` thì mới ghi" | Đây là **check-then-act** ([G0.15](../gd0-nen-tang/15-concurrency.md)): giữa lúc đọc và lúc ghi, người khác đã kịp ghi |

Cần một cơ chế nằm **ở chỗ dữ liệu**, đảm bảo cho mọi client: đó là **transaction**.

### 1.3. Ví dụ đời thường

Chuyển khoản 1 triệu từ tài khoản A sang B là hai việc: trừ A, cộng B. Ngân hàng không bao giờ được để xảy ra "đã trừ A mà chưa cộng B" (tiền bốc hơi), dù mất điện giữa chừng. Và nếu hai lệnh rút tiền cùng lúc từ một tài khoản còn 1 triệu, không được để cả hai cùng thành công. Transaction giải quyết đúng hai nỗi lo đó: **tất cả hoặc không** và **chạy đồng thời mà không giẫm chân nhau**.

---

## 2. ACID: bốn lời hứa của transaction

**Transaction** là một nhóm thao tác được database đối xử như **một đơn vị**. [G0.17](../gd0-nen-tang/17-ly-thuyet-csdl.md) đã giới thiệu ACID; ở đây ta gắn từng chữ với TicketHub và với cơ chế thật của PostgreSQL.

| Chữ | Lời hứa | Ở TicketHub | PostgreSQL làm bằng gì |
|---|---|---|---|
| **A**tomicity (nguyên tử) | Tất cả thành công, hoặc như chưa từng chạy | 4 bước xác nhận booking cùng có hoặc cùng không | Mỗi phiên bản dòng ghi ra mang mã transaction; transaction bị hủy thì mọi phiên bản nó tạo ra coi như vô hình (mục 4) |
| **C**onsistency (nhất quán) | Sau transaction, mọi ràng buộc vẫn đúng | Không có vé trỏ tới ghế không tồn tại; một ghế không có hai vé hợp lệ | `NOT NULL`, `CHECK`, `FOREIGN KEY`, `UNIQUE`, kiểm tra lúc ghi. Luật nghiệp vụ phức tạp hơn là trách nhiệm của code bạn |
| **I**solation (cô lập) | Transaction chạy đồng thời không làm hỏng nhau (mức độ tùy chọn) | u6 và u7 không cùng giữ được A4 | MVCC + khóa dòng + (ở mức Serializable) SSI. **Trọng tâm của bài** |
| **D**urability (bền vững) | Đã báo `COMMIT` thành công thì mất điện cũng không mất | Khách đã thấy "Đặt vé thành công" thì vé phải còn | Ghi nhật ký **WAL** (write-ahead log) và đẩy xuống đĩa trước khi báo commit thành công (với cấu hình mặc định `synchronous_commit = on`) |

Một lưu ý về chữ C: database chỉ bảo vệ được những gì **bạn khai báo** cho nó. Luật "mỗi khách giữ tối đa 4 ghế mỗi sự kiện" không có `CHECK` nào diễn đạt được; nếu chỉ kiểm tra bằng code, chữ I (mục 5.6) sẽ quyết định luật đó có bị phá hay không.

---

## 3. Transaction trong SQL

### 3.1. BEGIN, COMMIT, ROLLBACK

```sql
BEGIN;                 -- mở transaction
  ... các lệnh ...
COMMIT;                -- chốt: mọi thay đổi thành vĩnh viễn và người khác nhìn thấy
-- hoặc
ROLLBACK;              -- hủy: như chưa từng chạy
```

Nếu không viết `BEGIN`, PostgreSQL chạy **mỗi câu lệnh như một transaction riêng** (chế độ **autocommit**). Một câu `UPDATE` sửa 3 dòng vẫn là nguyên tử: hoặc cả 3 dòng, hoặc không dòng nào. Nhưng **hai câu** liên tiếp thì không: câu thứ nhất đã commit trước khi câu thứ hai chạy.

### 3.2. Xác nhận booking trên dữ liệu mẫu

Trạng thái trước (chỉ các dòng liên quan):

| Bảng | Dòng | Trạng thái |
|---|---|---|
| `seats` | id 3 (A3, Rock Night) | `HELD`, `hold_id = 5` |
| `holds` | id 5 (u5) | `ACTIVE`, hết hạn 21:10 |
| `bookings` | (chưa có booking 6) | |
| `tickets` | (chưa có vé 7) | |

```sql
BEGIN;

UPDATE seats SET status = 'BOOKED', hold_id = NULL, version = version + 1
WHERE hold_id = 5 AND status = 'HELD';                       -- UPDATE 1

UPDATE holds SET status = 'CONFIRMED'
WHERE id = 5 AND status = 'ACTIVE';                          -- UPDATE 1

INSERT INTO bookings VALUES
  (6, 1, 'u5', 5, 'CONFIRMED', 1500000, '2027-02-01 21:05+07');   -- INSERT 0 1

INSERT INTO tickets VALUES
  (7, 6, 3, 'T-0007', 1500000, 'VALID');                     -- INSERT 0 1

COMMIT;
```

Trạng thái sau `COMMIT`:

| Bảng | Dòng | Trạng thái |
|---|---|---|
| `seats` | id 3 | `BOOKED`, `hold_id = NULL`, `version = 1` |
| `holds` | id 5 | `CONFIRMED` |
| `bookings` | id 6 | u5, `CONFIRMED`, 1.500.000 |
| `tickets` | id 7 | T-0007, ghế 3, `VALID` |

Trong lúc transaction **chưa commit**, một phiên khác chạy `SELECT status FROM seats WHERE id = 3` vẫn thấy `HELD`. Không ai thấy trạng thái nửa vời.

### 3.3. Khi một bước thất bại giữa chừng

Làm lại từ dữ liệu ban đầu, nhưng lần này lỡ dùng mã vé trùng `T-0001` (đã có, cột `code` là `UNIQUE`):

```sql
BEGIN;
UPDATE seats SET status = 'BOOKED', hold_id = NULL WHERE hold_id = 5 AND status = 'HELD';  -- UPDATE 1
UPDATE holds SET status = 'CONFIRMED' WHERE id = 5 AND status = 'ACTIVE';                  -- UPDATE 1
INSERT INTO bookings VALUES (6, 1, 'u5', 5, 'CONFIRMED', 1500000, '2027-02-01 21:05+07'); -- INSERT 0 1
INSERT INTO tickets VALUES (7, 6, 3, 'T-0001', 1500000, 'VALID');
-- ERROR:  duplicate key value violates unique constraint "tickets_code_key"
SELECT status FROM seats WHERE id = 3;
-- ERROR:  current transaction is aborted, commands ignored until end of transaction block
COMMIT;
-- ROLLBACK      ← để ý: gõ COMMIT nhưng PostgreSQL trả lời ROLLBACK
```

Ba điều quan trọng:

1. Sau **một lỗi bất kỳ**, PostgreSQL đánh dấu transaction là **hỏng** (aborted). Mọi lệnh tiếp theo bị từ chối cho tới khi kết thúc transaction. (Khác với một số database khác vốn chỉ hủy câu lệnh lỗi.)
2. `COMMIT` một transaction hỏng thực chất là `ROLLBACK`. Ba bước đầu **biến mất**: A3 vẫn `HELD`, hold 5 vẫn `ACTIVE`, không có booking 6.
3. Đây chính là chữ A. Bạn không phải viết dòng code hoàn tác nào.

Muốn "thử một bước, lỗi thì bỏ bước đó nhưng giữ phần trước", dùng **savepoint**:

```sql
BEGIN;
UPDATE ...;                       -- bước 1
SAVEPOINT truoc_khi_ghi_ve;
INSERT INTO tickets ...;          -- lỗi
ROLLBACK TO SAVEPOINT truoc_khi_ghi_ve;   -- chỉ hủy phần sau savepoint, transaction "sống" lại
INSERT INTO tickets ...;          -- thử lại với mã khác
COMMIT;
```

Ở TicketHub hiếm khi cần savepoint: với xác nhận booking, hỏng một bước thì hỏng cả, `ROLLBACK` toàn bộ là đúng nghiệp vụ.

---

## 4. Bên trong: MVCC và snapshot

Để hiểu isolation, bạn cần biết PostgreSQL **giữ nhiều phiên bản** của một dòng.

### 4.1. Mỗi UPDATE tạo một phiên bản mới

PostgreSQL dùng **MVCC** (Multi-Version Concurrency Control). Mỗi transaction ghi dữ liệu có một mã số tăng dần (transaction ID, xem bằng `SELECT pg_current_xact_id();`). Mỗi phiên bản dòng có hai cột hệ thống ẩn:

- `xmin`: transaction đã **tạo ra** phiên bản này.
- `xmax`: transaction đã **xóa/thay thế** phiên bản này (0 nếu chưa ai).

`UPDATE` **không sửa tại chỗ**. Nó đánh dấu phiên bản cũ bằng `xmax`, và ghi **một phiên bản mới** với `xmin` là mình. Minh họa với ghế A4 (số transaction và vị trí chỉ là ví dụ; bạn xem được số thật bằng `SELECT ctid, xmin, xmax, status FROM seats WHERE id = 4;`):

```
Ban đầu (dữ liệu nạp bởi transaction 750):
  ctid    xmin   xmax   status
  (0,4)   750    0      AVAILABLE            ← phiên bản duy nhất

Transaction 1001 chạy: UPDATE seats SET status = 'HELD' WHERE id = 4;   (chưa commit)
  (0,4)   750    1001   AVAILABLE            ← phiên bản cũ, bị 1001 "đánh dấu xóa"
  (0,15)  1001   0      HELD                 ← phiên bản mới do 1001 tạo
```

Cả hai phiên bản **cùng tồn tại** trong bảng. Ai thấy phiên bản nào là do **snapshot**.

### 4.2. Snapshot: "ảnh chụp" những transaction đã commit

Một **snapshot** ghi lại: tại thời điểm chụp, những transaction nào **đã commit**. Luật nhìn thấy (đơn giản hóa):

> Một phiên bản dòng **nhìn thấy được** với bạn nếu transaction tạo ra nó (`xmin`) **đã commit trước khi bạn chụp snapshot** (hoặc chính là bạn), và transaction xóa nó (`xmax`) **chưa** commit trước khi bạn chụp snapshot.

Áp dụng cho ví dụ trên, khi 1001 **chưa commit**:

| Ai đọc | Thấy phiên bản | Vì sao |
|---|---|---|
| Transaction 1001 | `HELD` (0,15) | Chính nó tạo ra |
| Transaction khác | `AVAILABLE` (0,4) | 1001 chưa commit: phiên bản mới vô hình, việc "xóa" phiên bản cũ cũng chưa tính |

Khi 1001 **commit**: snapshot chụp **sau** thời điểm đó sẽ thấy `HELD`. Khi 1001 **rollback**: phiên bản (0,15) vĩnh viễn vô hình, (0,4) vẫn là bản đúng. Đó là cách PostgreSQL làm chữ **A** mà không cần "chép lại dữ liệu cũ".

Hệ quả:
- **Đọc không chặn ghi, ghi không chặn đọc.** Người đang xem sơ đồ ghế không phải chờ người đang giữ ghế, và ngược lại.
- **Ghi vẫn chặn ghi** trên cùng một dòng: hai transaction cùng `UPDATE` ghế A4 thì người sau phải **chờ** người trước commit hoặc rollback (mục 5.5).
- Phiên bản cũ không ai còn cần tới sẽ được **VACUUM** dọn (bạn đã gặp ở [G4.05](05-index.md)). Một transaction mở quá lâu khiến VACUUM không dọn được các phiên bản cũ mà nó có thể còn cần, bảng phình dần.

### 4.3. Khi nào chụp snapshot? Đây là chỗ các mức isolation khác nhau

| Mức | Snapshot được chụp | Hệ quả |
|---|---|---|
| **Read Committed** (mặc định) | Đầu **mỗi câu lệnh** | Mỗi câu thấy dữ liệu mới nhất đã commit; hai câu trong cùng transaction có thể thấy hai thế giới khác nhau |
| **Repeatable Read** | Một lần, ở **câu lệnh đầu tiên** của transaction (không phải lúc `BEGIN`) | Cả transaction thấy một thế giới đóng băng |
| **Serializable** | Như Repeatable Read, cộng thêm theo dõi phụ thuộc đọc–ghi để phát hiện bất thường (mục 8) | |

Chi tiết "câu lệnh đầu tiên chứ không phải `BEGIN`" đã được kiểm chứng trên PostgreSQL 18: mở `BEGIN ISOLATION LEVEL REPEATABLE READ`, để phiên khác commit một thay đổi giá, rồi mới `SELECT`: transaction vẫn thấy giá **mới**, vì snapshot chỉ được chụp ở câu `SELECT` đó.

---

## 5. Bốn mức isolation và năm hiện tượng

### 5.1. Tổng quan

Chuẩn SQL định nghĩa bốn mức isolation theo các hiện tượng bất thường mà mỗi mức **cho phép**. PostgreSQL chặt hơn chuẩn ở vài chỗ. Bảng dưới là hành vi **của PostgreSQL** (theo tài liệu mục "Transaction Isolation"):

| Mức | Dirty read | Non-repeatable read | Phantom read | Lost update (đọc rồi ghi ở 2 câu) | Write skew |
|---|---|---|---|---|---|
| Read Uncommitted | **Không** (PostgreSQL xử lý như Read Committed) | Có thể | Có thể | Có thể | Có thể |
| **Read Committed** (mặc định) | Không | **Có thể** | **Có thể** | **Có thể** | **Có thể** |
| Repeatable Read | Không | Không | **Không** (chuẩn SQL cho phép, PostgreSQL thì không) | Không: bên sau bị **lỗi** 40001 | **Có thể** |
| Serializable | Không | Không | Không | Không | Không: một bên bị **lỗi** 40001 |

Đặt mức cho một transaction:

```sql
BEGIN ISOLATION LEVEL REPEATABLE READ;
-- hoặc: BEGIN; SET TRANSACTION ISOLATION LEVEL REPEATABLE READ;  (phải đứng trước mọi câu truy vấn)
SHOW transaction_isolation;      -- repeatable read
```

Đổi mặc định cho cả database/phiên: tham số `default_transaction_isolation`.

Các timeline dưới đây dùng dữ liệu mẫu của G4.04. **Đọc theo hàng từ trên xuống**: mỗi hàng là một thời điểm; cột A và cột B là hai phiên `psql` khác nhau. Các timeline 5.2, 5.3, 5.4 đã được chạy thật trên PostgreSQL 18; 5.5 và 5.6 mô tả đúng hành vi được ghi trong tài liệu PostgreSQL, bạn sẽ tự chạy chúng ở mục 10.

### 5.2. Dirty read: đọc dữ liệu chưa commit

**Định nghĩa:** A đọc được thay đổi mà B **chưa commit**. Nếu sau đó B rollback, A đã ra quyết định dựa trên dữ liệu chưa từng tồn tại.

| t | Phiên A (u6 xem sơ đồ) | Phiên B (u5 giữ A4) |
|---|---|---|
| 1 | | `BEGIN;` |
| 2 | | `UPDATE seats SET status = 'HELD', hold_id = 5 WHERE id = 4;` |
| 3 | `BEGIN ISOLATION LEVEL READ UNCOMMITTED;` | |
| 4 | `SELECT status FROM seats WHERE id = 4;` → **`AVAILABLE`** | |
| 5 | | `ROLLBACK;` |

Nếu dirty read xảy ra, ở t4 A sẽ thấy `HELD` và báo u6 "ghế đã có người giữ", trong khi ghế thực ra vẫn trống. **PostgreSQL không bao giờ cho dirty read**, kể cả khi bạn xin `READ UNCOMMITTED` (`SHOW transaction_isolation` vẫn in `read uncommitted`, nhưng hành vi là Read Committed): nhờ MVCC, phiên bản chưa commit luôn vô hình với người khác (mục 4.2).

### 5.3. Non-repeatable read: đọc lại một dòng, giá trị đổi

**Định nghĩa:** trong cùng một transaction, A đọc **cùng một dòng** hai lần và thấy hai giá trị khác nhau, vì B đã sửa và commit ở giữa.

Tình huống: A tính tiền cho khách: đọc giá khu VIP để hiển thị, rồi đọc lại để ghi vào booking. Giữa hai lần, ban tổ chức tăng giá.

| t | Phiên A (tính tiền, Read Committed) | Phiên B (ban tổ chức) |
|---|---|---|
| 1 | `BEGIN;` | |
| 2 | `SELECT base_price FROM zones WHERE id = 1;` → **1500000** | |
| 3 | | `UPDATE zones SET base_price = 1800000 WHERE id = 1;` (autocommit) |
| 4 | `SELECT base_price FROM zones WHERE id = 1;` → **1800000** | |
| 5 | `COMMIT;` | |

Khách thấy 1.500.000 trên màn hình nhưng bị ghi 1.800.000. Ở Read Committed, câu ở t4 chụp snapshot mới nên thấy thay đổi đã commit của B.

Cùng timeline với `BEGIN ISOLATION LEVEL REPEATABLE READ;` ở t1: t4 trả về **1500000**. Snapshot chụp ở t2 được dùng cho cả transaction.

> 💡 Repeatable Read chỉ giúp **trong một transaction**. Màn hình hiển thị giá và lệnh thanh toán thường là **hai request**, hai transaction khác nhau, nên không mức isolation nào cứu được. Cách đúng ở tầng nghiệp vụ: **chốt giá vào hold lúc giữ ghế**, thanh toán dùng giá đã chốt.

### 5.4. Phantom read: chạy lại một truy vấn, tập dòng đổi

**Định nghĩa:** A chạy **cùng một điều kiện** hai lần và thấy **tập dòng khác nhau**, vì B đã chèn (hoặc xóa) dòng thỏa điều kiện và commit ở giữa. Khác non-repeatable read ở chỗ: không phải một dòng đổi giá trị, mà có dòng "ma" (phantom) xuất hiện.

| t | Phiên A (báo cáo, Read Committed) | Phiên B (khách u6 giữ ghế) |
|---|---|---|
| 1 | `BEGIN;` | |
| 2 | `SELECT count(*) FROM holds WHERE event_id = 1 AND status = 'ACTIVE';` → **1** | |
| 3 | | `INSERT INTO holds VALUES (7, 1, 'u6', 2, 'ACTIVE', '2027-02-01 21:12+07');` |
| 4 | `SELECT count(*) FROM holds WHERE event_id = 1 AND status = 'ACTIVE';` → **2** | |
| 5 | `COMMIT;` | |

Một báo cáo gồm nhiều câu (tổng số hold, rồi chi tiết từng hold) sẽ tự mâu thuẫn: tổng ghi 1, chi tiết liệt kê 2.

Ở **Repeatable Read**, t4 vẫn trả về **1**: PostgreSQL chặn phantom ở mức này (chuẩn SQL không bắt buộc). Vì vậy báo cáo nhiều câu nên chạy trong một transaction `REPEATABLE READ` (thêm `READ ONLY` cho rõ ý định).

### 5.5. Lost update: hai người cùng đọc rồi cùng ghi, một bản ghi bị đè

**Định nghĩa:** A và B cùng **đọc** một dòng, cùng quyết định dựa trên giá trị đọc được, rồi cùng **ghi**. Bản ghi sau đè lên bản ghi trước; thay đổi của bên trước bị mất mà không ai báo lỗi.

Đây chính là bán trùng ghế. Giả sử u6 có hold 7, u7 có hold 8 (đã tạo trước). Code ứng dụng làm "đọc trạng thái, nếu trống thì ghi":

| t | Phiên A (u6, Read Committed) | Phiên B (u7, Read Committed) |
|---|---|---|
| 1 | `BEGIN;` | `BEGIN;` |
| 2 | `SELECT status FROM seats WHERE id = 4;` → `AVAILABLE` | |
| 3 | | `SELECT status FROM seats WHERE id = 4;` → `AVAILABLE` |
| 4 | Java thấy trống → `UPDATE seats SET status = 'HELD', hold_id = 7 WHERE id = 4;` → `UPDATE 1` | |
| 5 | | Java thấy trống → `UPDATE seats SET status = 'HELD', hold_id = 8 WHERE id = 4;` → **đứng chờ** (A đang giữ khóa dòng) |
| 6 | `COMMIT;` → u6 được báo "giữ ghế thành công" | |
| 7 | | Hết chờ → `UPDATE 1` |
| 8 | | `COMMIT;` → u7 được báo "giữ ghế thành công" |

Kết quả: `seats.hold_id = 8`. Hold của u6 bị **đè mất**: u6 tin mình đang giữ A4, nhưng ghế đã thuộc về u7. Ở bước xác nhận, một trong hai người sẽ gặp lỗi khó hiểu; tệ hơn, nếu code xác nhận không kiểm tra kỹ, cả hai cùng có vé.

Để ý t5: B **phải chờ**. Hai lệnh ghi cùng một dòng không bao giờ chạy song song; nhưng chờ xong thì B vẫn ghi, vì câu `UPDATE` của B không hề nói "chỉ khi còn trống".

**Cùng timeline ở Repeatable Read:** t7 không thành công mà báo

```
ERROR:  could not serialize access due to concurrent update
```

(SQLSTATE `40001`). B đọc A4 từ snapshot cũ và định ghi lên một dòng mà A đã sửa và commit sau snapshot đó; PostgreSQL từ chối thay vì để B ghi đè. Ứng dụng phải **retry cả transaction** của B (mục 8), và lần chạy lại sẽ đọc thấy `HELD`.

**Cách sửa ở Read Committed (dùng trong TicketHub):** gộp "kiểm tra" vào chính câu ghi.

| t | Phiên A (u6) | Phiên B (u7) |
|---|---|---|
| 1 | `BEGIN;` | `BEGIN;` |
| 2 | `UPDATE seats SET status = 'HELD', hold_id = 7 WHERE id = 4 AND status = 'AVAILABLE';` → `UPDATE 1` | |
| 3 | | `UPDATE seats SET status = 'HELD', hold_id = 8 WHERE id = 4 AND status = 'AVAILABLE';` → **đứng chờ** |
| 4 | `COMMIT;` | |
| 5 | | Hết chờ, PostgreSQL **kiểm tra lại `WHERE` trên phiên bản mới nhất** của dòng: `status = 'HELD'` → không khớp → **`UPDATE 0`** |
| 6 | | Java thấy 0 dòng → `ROLLBACK`, báo u7 "ghế không còn trống" |

Bước kiểm tra lại ở t5 là hành vi được tài liệu PostgreSQL mô tả cho Read Committed: lệnh `UPDATE`/`DELETE`/`SELECT ... FOR UPDATE` gặp dòng đang bị transaction khác sửa thì chờ; nếu bên kia commit, nó **đánh giá lại điều kiện** trên phiên bản đã cập nhật rồi mới quyết định. Đây là nền tảng của cách chống bán trùng ở mục 7.

### 5.6. Write skew: mỗi người ghi một dòng khác nhau, cùng nhau phá luật

**Định nghĩa:** A và B cùng **đọc một tập dữ liệu chung**, mỗi bên kiểm tra một luật dựa trên tập đó, rồi mỗi bên ghi vào **một dòng khác nhau**. Từng bên đều đúng luật; **gộp lại** thì sai. Vì không ai ghi đè dòng của ai, khóa dòng không giúp gì.

Luật nghiệp vụ (giả định cho M3): **mỗi khách giữ tối đa 4 ghế đang hiệu lực cho mỗi sự kiện**. Hiện u5 có hold 5 với 1 ghế. u5 mở hai tab, mỗi tab giữ thêm 2 ghế:

| t | Phiên A (tab 1, Repeatable Read) | Phiên B (tab 2, Repeatable Read) |
|---|---|---|
| 1 | `BEGIN ISOLATION LEVEL REPEATABLE READ;` | `BEGIN ISOLATION LEVEL REPEATABLE READ;` |
| 2 | `SELECT COALESCE(SUM(seat_count), 0) FROM holds WHERE event_id = 1 AND customer_id = 'u5' AND status = 'ACTIVE';` → **1** | |
| 3 | | Cùng câu → **1** |
| 4 | Java: 1 + 2 = 3 ≤ 4, hợp lệ → `INSERT INTO holds VALUES (7, 1, 'u5', 2, 'ACTIVE', '2027-02-01 21:12+07');` | |
| 5 | | Java: 1 + 2 = 3 ≤ 4, hợp lệ → `INSERT INTO holds VALUES (8, 1, 'u5', 2, 'ACTIVE', '2027-02-01 21:12+07');` |
| 6 | `COMMIT;` ✅ | |
| 7 | | `COMMIT;` ✅ |

Kết quả: u5 giữ 1 + 2 + 2 = **5 ghế**, vượt luật. Không có lỗi nào, vì hai phiên chèn hai dòng **khác nhau**, không ai chờ ai. Repeatable Read (snapshot isolation) **không chặn write skew**; Read Committed càng không.

**Cùng timeline ở Serializable:** một trong hai phiên (ở lệnh `INSERT` hoặc ở `COMMIT`, tùy thời điểm PostgreSQL phát hiện) bị:

```
ERROR:  could not serialize access due to read/write dependencies among transactions
```

(SQLSTATE `40001`). PostgreSQL thấy: A đọc tập mà B ghi vào, B đọc tập mà A ghi vào, nên không có thứ tự chạy lần lượt nào cho ra kết quả này. Bên bị hủy retry, lần sau đọc thấy tổng 3, và 3 + 2 = 5 > 4 nên từ chối đúng luật.

Các cách chặn write skew khác (không cần Serializable) ở mục 7.4.

### 5.7. Bảng tóm tắt năm hiện tượng

| Hiện tượng | Một câu mô tả | Ví dụ TicketHub | PostgreSQL chặn từ mức |
|---|---|---|---|
| Dirty read | Thấy dữ liệu chưa commit | Thấy A4 `HELD` của một transaction rồi bị rollback | Mọi mức |
| Non-repeatable read | Đọc lại một dòng, giá trị khác | Giá VIP đổi giữa hai lần đọc | Repeatable Read |
| Phantom read | Chạy lại điều kiện, tập dòng khác | Số hold `ACTIVE` từ 1 thành 2 | Repeatable Read |
| Lost update | Đọc–sửa–ghi chồng nhau, một bên mất | u6 và u7 cùng "giữ được" A4 | Repeatable Read (báo lỗi, phải retry); hoặc viết câu ghi có điều kiện ở mọi mức |
| Write skew | Mỗi bên ghi dòng khác, cùng phá luật | u5 giữ 5 ghế dù luật là tối đa 4 | Serializable (báo lỗi, phải retry); hoặc khóa/ràng buộc |

> ✅ **Tự kiểm tra 5:** gọi tên hiện tượng. (a) Job dọn hold đếm 10 hold hết hạn, rồi xóa bằng cùng điều kiện, nhưng xóa được 12. (b) Hai admin cùng mở form sửa tên sự kiện "Rock Night"; một người sửa thành "Rock Night 2027", người kia thêm dấu chấm than; bản lưu cuối chỉ có dấu chấm than. (c) Luật "mỗi sự kiện phải còn ít nhất 1 ghế xe lăn chưa bán"; hai khách cùng mua hai ghế xe lăn cuối cùng, mỗi người một ghế.
> <details><summary>Đáp án</summary>(a) Phantom read (giữa hai câu, có thêm hold hết hạn thỏa điều kiện). (b) Lost update (đọc–sửa–ghi cùng một dòng). (c) Write skew (cùng đọc tập "ghế xe lăn còn trống", mỗi bên ghi một ghế khác).</details>

---

## 6. Read Committed thật sự cho phép gì?

Vì đây là mức **mặc định** của PostgreSQL và là mức bạn sẽ dùng nhiều nhất ở M3, hãy nắm chính xác.

**Read Committed đảm bảo:**
1. Không bao giờ thấy dữ liệu chưa commit của người khác.
2. **Mỗi câu lệnh** thấy một snapshot nhất quán, chụp lúc câu lệnh bắt đầu. Một câu `SELECT` dài không thấy nửa thay đổi của ai.
3. Hai lệnh ghi cùng một dòng thì lệnh sau **chờ**. Khi bên trước commit, lệnh sau **đánh giá lại `WHERE`** trên phiên bản mới nhất (mục 5.5). Vì vậy một câu `UPDATE ... WHERE <điều kiện trạng thái>` là **nguyên tử đối với dòng đó**: không bao giờ có hai người cùng chuyển một ghế từ `AVAILABLE` sang `HELD`.
4. Thay đổi của chính transaction mình luôn nhìn thấy được với các câu sau trong cùng transaction.

**Read Committed KHÔNG đảm bảo:**
1. Hai câu lệnh trong cùng transaction thấy cùng dữ liệu (non-repeatable read, phantom).
2. Logic "đọc ở câu này, ghi ở câu kia" an toàn (lost update): bất cứ khi nào Java đọc một giá trị rồi dùng nó để quyết định câu ghi sau, giữa hai câu là một khe hở.
3. Luật trải trên nhiều dòng (write skew), ví dụ giới hạn số ghế mỗi khách, hay "kiểm tra không trùng rồi mới chèn".

Một chi tiết tinh tế được tài liệu PostgreSQL nhắc đến: bước "đánh giá lại" ở điểm 3 chỉ xét **dòng đang bị tranh chấp**, nên một câu `UPDATE` có điều kiện phức tạp (ví dụ dựa trên subquery đọc bảng khác) có thể thấy một "thế giới trộn": dòng bị tranh chấp ở phiên bản mới, phần còn lại ở snapshot cũ. Giữ điều kiện của câu ghi **đơn giản và nằm trên chính dòng được ghi** (như `status = 'AVAILABLE'`) thì không gặp vấn đề này.

---

## 7. Chống bán trùng ở Read Committed

### 7.1. Cách 1: cập nhật có điều kiện + kiểm tra số dòng (chọn cho TicketHub)

Giữ nhiều ghế theo kiểu **tất cả hoặc không** (luật trong [glossary](../../glossary.md)):

```sql
BEGIN;
UPDATE seats
SET status = 'HELD', hold_id = :holdId, version = version + 1
WHERE event_id = :eventId
  AND code IN ('B1', 'B4')          -- danh sách ghế khách chọn
  AND status = 'AVAILABLE'
RETURNING code;
-- Java đếm số dòng trả về:
--   = số ghế yêu cầu  → COMMIT
--   < số ghế yêu cầu  → ROLLBACK, ném SeatNotAvailableException
```

(Dòng `holds` tương ứng được `INSERT` trong cùng transaction, trước câu này, vì `hold_id` là khóa ngoại.)

Trên dữ liệu mẫu, Rock Night: B1 và B4 đang trống, nên trả về 2 dòng, hợp lệ. Nếu khách chọn B1, B2 (B2 đã bán) thì chỉ trả về B1: Java thấy 1 < 2, `ROLLBACK`, B1 trở lại `AVAILABLE` như chưa từng bị đụng tới.

| Ưu | Nhược |
|---|---|
| Một câu, một lượt đi về; không cần khóa thủ công | Chỉ dùng được khi điều kiện nằm trên **chính dòng được ghi** |
| Đúng ở mức mặc định, không cần retry | Muốn báo ghế **nào** bị mất thì phải so `RETURNING` với danh sách yêu cầu |

### 7.2. Cách 2: khóa dòng trước khi quyết định (`SELECT ... FOR UPDATE`)

Khi quyết định cần logic phức tạp ở Java (tính giá, kiểm tra nhiều điều kiện), khóa các dòng trước:

```sql
BEGIN;
SELECT id, status FROM seats
WHERE event_id = :eventId AND code IN ('B1', 'B4')
ORDER BY id                         -- khóa theo thứ tự cố định để tránh deadlock
FOR UPDATE;                         -- người khác muốn ghi/khóa các dòng này phải chờ
-- ... Java kiểm tra, tính toán ...
UPDATE seats SET ... WHERE id IN (...);
COMMIT;                             -- khóa được nhả khi commit/rollback
```

**Deadlock:** A khóa B1 rồi muốn B4; B khóa B4 rồi muốn B1. Hai bên chờ nhau mãi. PostgreSQL phát hiện (kiểm tra sau `deadlock_timeout`, mặc định 1 giây), hủy một bên với lỗi `deadlock detected` (SQLSTATE `40P01`). Phòng tránh: **mọi transaction khóa theo cùng một thứ tự** (`ORDER BY id`). Chi tiết khóa bi quan, khóa lạc quan với cột `version`, `NOWAIT`, `SKIP LOCKED` ở [G4.07](07-locking-db.md).

### 7.3. Cách 3: ràng buộc database là lớp bảo vệ cuối

Dù code có lỗi, database vẫn không cho phép trạng thái sai nếu bạn khai báo ràng buộc:

```sql
-- Một ghế chỉ có tối đa một vé đang hiệu lực
CREATE UNIQUE INDEX uq_ticket_valid_seat ON tickets (seat_id) WHERE status = 'VALID';
```

Hai transaction cùng chèn vé `VALID` cho cùng một ghế: bên sau **chờ** bên trước (vì cùng chèn một khóa vào unique index); bên trước commit thì bên sau nhận `duplicate key value violates unique constraint` (SQLSTATE `23505`); bên trước rollback thì bên sau chèn được. Không cần mức isolation đặc biệt, không có khe hở check-then-act. Ràng buộc là cách **duy nhất** đảm bảo bất biến kể cả khi có người sửa dữ liệu bằng tay hoặc một service khác ghi vào.

### 7.4. Chặn write skew (luật "tối đa 4 ghế mỗi khách")

| Cách | Làm gì | Giá |
|---|---|---|
| **Serializable + retry** cho riêng use case giữ ghế | Database phát hiện và hủy một bên | Phải viết retry; có thể hủy nhầm (false positive) khi tải cao |
| **Khóa một dòng "đại diện"** | Mọi request của (sự kiện, khách) đều `SELECT ... FOR UPDATE` cùng một dòng trước khi đếm, ví dụ dòng của sự kiện trong `events`, hoặc một bảng `customer_event_quota` | Khóa dòng sự kiện làm **mọi** khách của sự kiện xếp hàng (tệ lúc flash sale); bảng quota riêng thì hẹp hơn nhưng thêm bảng |
| **Advisory lock** | `SELECT pg_advisory_xact_lock(hashtext('u5:1'));` khóa theo một khóa tự đặt, tự nhả khi transaction kết thúc | Không gắn với dòng nào, dễ quên ở một chỗ gọi; hai chuỗi khác nhau có thể trùng hash (chỉ làm khóa chặt hơn cần thiết, không sai) |
| **Biến thành cập nhật có điều kiện trên một dòng** | Cột `held_seats` trong bảng quota: `UPDATE ... SET held_seats = held_seats + 2 WHERE ... AND held_seats + 2 <= 4` | Lại là cách 7.1; phải giữ cột đồng bộ khi hold hết hạn hoặc được xác nhận |

Không có đáp án "đúng nhất"; ghi lựa chọn và lý do vào ADR.

---

## 8. Serializable và retry

### 8.1. Serializable trong PostgreSQL

Từ bản 9.1, PostgreSQL cài Serializable bằng **SSI** (Serializable Snapshot Isolation): chạy như Repeatable Read, đồng thời ghi nhận ai đọc gì và ai ghi gì (predicate lock, **không chặn** ai). Khi thấy một mẫu phụ thuộc nguy hiểm có thể dẫn tới kết quả không tương đương với bất kỳ thứ tự chạy lần lượt nào, nó hủy một transaction với lỗi `40001`.

Lời hứa: **nếu mọi transaction đều chạy ở Serializable**, kết quả luôn giống như chúng chạy lần lượt từng cái một. Bạn viết code như thể không có ai chạy song song, đổi lại phải **retry** khi bị hủy.

| Ưu | Nhược |
|---|---|
| Không phải nghĩ tới từng hiện tượng; chặn cả write skew | Tải cao + tranh chấp nhiều → nhiều transaction bị hủy, tốn công chạy lại |
| Không chặn đọc (vẫn MVCC) | Có thể hủy cả khi thực ra không có xung đột (false positive) |
| | Bắt buộc có cơ chế retry ở ứng dụng |

### 8.2. Lỗi nào thì retry?

| SQLSTATE | Lỗi | Retry? |
|---|---|---|
| `40001` | `could not serialize access ...` | **Có**: chạy lại **cả transaction** từ đầu, kể cả các câu `SELECT` |
| `40P01` | `deadlock detected` | **Có**, nhưng nên sửa thứ tự khóa để nó hiếm |
| `23505` | Vi phạm unique | **Không**: đây là câu trả lời nghiệp vụ (ghế đã bán) |
| `23514` | Vi phạm `CHECK` | Không: dữ liệu sai |

Retry phải chạy lại **từ `BEGIN`**, đọc lại dữ liệu, ra quyết định lại. Chỉ chạy lại câu `COMMIT` hay câu bị lỗi là sai: dữ liệu đã đọc trước đó đã cũ.

Khung retry ở tầng application (trích đoạn, không biên dịch độc lập):

```java
// Trích đoạn: chạy lại cả transaction khi gặp lỗi tạm thời (40001, 40P01)
for (int attempt = 1; ; attempt++) {
  try {
    return transactionTemplate.execute(status -> holdSeats.execute(command));
  } catch (ConcurrencyFailureException e) {        // Spring thường dịch 40001/40P01 về nhánh này
    if (attempt == 3) {
      throw e;
    }
    sleep(backoffWithJitter(attempt));            // ví dụ ~20 ms, ~40 ms (+ ngẫu nhiên)
  }
}
```

Chi tiết về backoff, jitter, idempotency khi retry ở [G4.12](12-idempotency-retry.md).

---

## 9. Transaction ở tầng ứng dụng

### 9.1. JDBC và Spring

JDBC mặc định ở chế độ autocommit. Muốn nhiều câu trong một transaction: `connection.setAutoCommit(false)`, rồi `commit()`/`rollback()`. Spring ([G4.03](03-spring-boot.md)) làm hộ việc này:

```java
// Trích đoạn (M3, Spring)
@Service
public class ConfirmBooking {
  @Transactional                    // mở transaction trước method, commit sau, rollback khi có RuntimeException
  public Booking execute(HoldId holdId) {
    Event event = events.findByHold(holdId).orElseThrow();
    Booking booking = event.confirm(holdId, clock.instant());
    events.save(event);             // UPDATE seats, UPDATE holds
    bookings.save(booking);         // INSERT bookings, INSERT tickets
    return booking;                 // cùng commit hoặc cùng rollback
  }
}
```

Bốn điều cần nhớ:
- Mặc định Spring chỉ rollback khi gặp **unchecked exception** (`RuntimeException`, `Error`). `DomainException` của TicketHub là `RuntimeException` (xem `src/main/java/io/tickethub/domain/error/`), nên ném `SeatNotAvailableException` là rollback đúng. Checked exception thì **commit** trừ khi khai `rollbackFor`.
- `@Transactional` hoạt động qua **proxy** ([G3.04](../gd3-thiet-ke/04-pattern-structural.md)): gọi method từ **chính class đó** (`this.execute(...)`) thì không đi qua proxy, không có transaction.
- Bắt exception rồi nuốt bên trong method `@Transactional` → method kết thúc bình thường → Spring **commit** phần đã làm.
- Đổi mức isolation cho một use case: `@Transactional(isolation = Isolation.SERIALIZABLE)`. Truy vấn chỉ đọc: `@Transactional(readOnly = true)`.

### 9.2. Giữ transaction ngắn

Transaction mở càng lâu: giữ khóa dòng càng lâu (người khác chờ), giữ connection trong pool càng lâu (pool cạn), và VACUUM càng khó dọn phiên bản cũ.

❌ **Không gọi dịch vụ bên ngoài bên trong transaction:**

```java
@Transactional
void confirm(...) {
  ...
  paymentGateway.charge(...);   // ❌ chờ mạng 3 giây, khóa ghế giữ suốt 3 giây
  mailer.send(...);             // ❌ email đã gửi, nhưng transaction rollback sau đó thì sao?
}
```

Hai lỗi khác nhau: (1) **hiệu năng**: khóa giữ trong lúc chờ mạng; (2) **đúng sai**: tác dụng bên ngoài (tiền đã trừ, email đã gửi) **không rollback được** cùng database.

✅ Transaction ngắn chỉ để ghi trạng thái. Việc bên ngoài làm trước (thanh toán xong mới mở transaction xác nhận), hoặc sau commit qua **outbox** + message queue ([G4.11](11-message-queue.md), [G9.05](../gd9-system-design/05-pattern-phan-tan.md)).

### 9.3. Lưới an toàn: timeout

| Tham số PostgreSQL | Tác dụng |
|---|---|
| `statement_timeout` | Hủy câu lệnh chạy quá lâu |
| `lock_timeout` | Hủy khi chờ khóa quá lâu (thay vì chờ vô hạn) |
| `idle_in_transaction_session_timeout` | Đóng phiên mở transaction rồi bỏ đó không làm gì (lỗi kinh điển: quên commit) |

Đặt ở mức hợp lý cho ứng dụng (ví dụ `lock_timeout` vài giây cho API giữ ghế): người dùng nhận lỗi nhanh, thay vì cả hệ thống xếp hàng sau một transaction treo.

---

## 10. Luyện tập: hai cửa sổ psql

### 10.1. Chuẩn bị

Dữ liệu mẫu như [G4.04](04-sql.md) (database `th`). Mở **hai** terminal, mỗi cái chạy `docker exec -it th-pg psql -U postgres -d th`. Gọi là cửa sổ A và B. Làm từng bước theo đúng thứ tự hàng trong bảng timeline. Sau mỗi bài, khôi phục dữ liệu: từ database `postgres` chạy `DROP DATABASE th WITH (FORCE); CREATE DATABASE th;`, rồi `\c th` và dán lại phụ lục G4.04.

### 10.2. Các bài

| Bài | Việc | Kết quả mong đợi |
|---|---|---|
| 1 | Chạy timeline 5.3 ở Read Committed, rồi ở Repeatable Read | RC: lần đọc thứ hai ra 1800000. RR: vẫn 1500000 |
| 2 | Chạy timeline 5.4 (phantom) ở cả hai mức | RC: 1 rồi 2. RR: 1 rồi 1 |
| 3 | Tạo trước hold 7 (u6) và 8 (u7), chạy timeline 5.5 phiên bản "đọc rồi ghi" ở RC. Rồi lặp lại ở RR | RC: cả hai `UPDATE 1`, cuối cùng `hold_id = 8`. RR: B nhận lỗi `could not serialize access due to concurrent update` |
| 4 | Timeline 5.5 phiên bản "cập nhật có điều kiện" ở RC | B đứng chờ tới khi A commit, rồi `UPDATE 0` |
| 5 | Timeline 5.6 (write skew) ở RR, rồi ở Serializable | RR: cả hai commit, tổng 5 ghế. Serializable: một bên nhận lỗi `could not serialize access due to read/write dependencies among transactions` |
| 6 | Trong một transaction: `UPDATE` một ghế, rồi cố tình chạy một câu lỗi cú pháp, rồi `SELECT`, rồi `COMMIT`. Kiểm tra ghế | `SELECT` bị từ chối ("current transaction is aborted..."), `COMMIT` in ra `ROLLBACK`, ghế không đổi |
| 7 | Viết câu giữ ghế A4, B1 của Rock Night theo kiểu tất cả hoặc không (mục 7.1). Chạy ở hai cửa sổ gần như cùng lúc (`BEGIN` ở cả hai trước) | Bên trước: 2 dòng; bên sau: chờ rồi 0 dòng → `ROLLBACK` |
| 8 | Tạo `uq_ticket_valid_seat` (mục 7.3). Ở hai cửa sổ, cùng `BEGIN` và chèn vé `VALID` cho ghế 4 (booking 1, mã vé khác nhau); A commit | B chờ ở câu `INSERT`, rồi nhận `duplicate key ... uq_ticket_valid_seat` |

<details>
<summary>💡 Gợi ý</summary>

- Mỗi khi một cửa sổ "đứng im" sau một lệnh, đó là nó đang **chờ khóa**. Chuyển sang cửa sổ kia làm bước tiếp theo.
- Muốn xem ai đang chờ ai, mở cửa sổ thứ ba: `SELECT pid, state, wait_event_type, query FROM pg_stat_activity WHERE datname = 'th';`
- Bài 5: câu `SUM` phải chạy **trước** câu `INSERT` ở **cả hai** cửa sổ.

</details>

<details>
<summary>🔑 Lời giải và giải thích</summary>

**Bài 1–2:** ở Read Committed mỗi câu chụp snapshot mới, nên thấy thay đổi đã commit của B. Ở Repeatable Read snapshot chụp ở câu đầu tiên, giữ cho cả transaction.

**Bài 3:**

```sql
-- chuẩn bị (một cửa sổ, autocommit)
INSERT INTO holds VALUES (7, 1, 'u6', 1, 'ACTIVE', '2027-02-01 21:15+07'),
                         (8, 1, 'u7', 1, 'ACTIVE', '2027-02-01 21:15+07');
```

Ở RC, B chờ A ở câu `UPDATE` (cùng dòng), A commit thì B ghi đè: lost update. Ở RR, snapshot của B được chụp ở câu `SELECT` (trước khi A commit), nên khi ghi lên dòng A đã sửa sau snapshot, PostgreSQL báo lỗi 40001. Gõ `ROLLBACK;` ở B, rồi chạy lại cả transaction: `SELECT` giờ thấy `HELD`.

**Bài 4:** `WHERE ... AND status = 'AVAILABLE'` được đánh giá lại trên phiên bản mới (đã `HELD`), nên không dòng nào khớp. Java phải kiểm tra số dòng bị ảnh hưởng: đây là cách TicketHub chống bán trùng.

**Bài 5:** ở RR không có dòng nào bị hai bên cùng ghi, nên không có xung đột ghi nào để phát hiện; snapshot isolation cho phép write skew. Ở Serializable, PostgreSQL ghi nhận mỗi bên đọc tập dữ liệu mà bên kia ghi vào, và hủy một bên. Lỗi có thể xuất hiện ở câu `INSERT` hoặc ở `COMMIT` tùy thời điểm.

**Bài 6:** sau lỗi, transaction ở trạng thái aborted; mọi lệnh bị từ chối tới khi kết thúc; `COMMIT` thành `ROLLBACK`. Trong Java, điều này nghĩa là: bắt exception SQL rồi "chạy tiếp câu khác trong cùng transaction" sẽ không được.

**Bài 7:**

```sql
BEGIN;
UPDATE seats SET status = 'HELD', hold_id = 5, version = version + 1
WHERE event_id = 1 AND code IN ('A4', 'B1') AND status = 'AVAILABLE'
RETURNING code;
-- 2 dòng → COMMIT; ít hơn 2 → ROLLBACK
```

(Dùng `hold_id = 5` cho cả hai cửa sổ chỉ để đơn giản hóa bài tập; thực tế mỗi bên có hold riêng.)

**Bài 8:** unique index hoạt động như "khóa theo giá trị khóa": bên sau phải chờ biết bên trước commit hay rollback mới biết có trùng không. Bên trước commit → bên sau lỗi 23505; bên trước rollback → bên sau chèn được.

</details>

### 10.3. Làm xong thì tự hỏi lại

1. Ở bài 3 bản RC, nếu A **rollback** thay vì commit ở t6, B nhận được gì?
2. Vì sao bài 4 không cần Repeatable Read mà vẫn an toàn?
3. Nếu mọi transaction của TicketHub đều chạy Serializable, còn cần `uq_ticket_valid_seat` không?

<details>
<summary>Đáp án</summary>

1. B hết chờ, dòng vẫn là phiên bản cũ (`AVAILABLE`, vì phiên bản của A vô hình vĩnh viễn), B ghi `HELD`, `UPDATE 1`. Đúng, và không ai mất gì.
2. Vì kiểm tra và ghi nằm trong **một câu lệnh** trên **một dòng**; Read Committed đảm bảo lệnh ghi chờ và đánh giá lại điều kiện trên phiên bản mới nhất. Không có khe hở giữa "đọc" và "ghi".
3. Vẫn nên có. Serializable chỉ bảo vệ khi **mọi** transaction ghi vào bảng đều chạy ở Serializable; một script sửa tay, một service khác, hay một use case quên khai báo sẽ lọt qua. Ràng buộc bảo vệ dữ liệu bất kể ai ghi.

</details>

---

## 11. Áp dụng vào TicketHub (M3, M4)

Ở M0, CONC-01/CONC-02 chống race condition bằng khóa trong JVM ([G0.15](../gd0-nen-tang/15-concurrency.md)). Ở M3, dữ liệu chuyển vào PostgreSQL và có thể có nhiều instance server, nên trách nhiệm chuyển sang database. Phần này đi qua các quyết định; code hoàn chỉnh là việc của bạn ở M3.

### 11.1. Quyết định 1: mức isolation mặc định

| Phương án | Ưu | Nhược | Kết luận |
|---|---|---|---|
| **Read Committed + câu ghi có điều kiện + ràng buộc** | Mặc định, không cần retry cho đường giữ ghế; hiệu năng tốt nhất | Phải kỷ luật: mọi chuyển trạng thái ghế là `UPDATE ... WHERE status = ...` và kiểm tra số dòng | **Chọn** cho M3 |
| Serializable cho mọi thứ | Không phải nghĩ về từng hiện tượng | Phải retry mọi nơi; lúc flash sale tỉ lệ hủy cao | Dự phòng cho từng use case cần (luật nhiều dòng) |
| Repeatable Read cho mọi thứ | Không lost update âm thầm | Vẫn phải retry 40001; vẫn có write skew | Dùng cho báo cáo chỉ đọc nhiều câu |

### 11.2. Quyết định 2: ranh giới transaction

Một use case ở tầng `application` = **một transaction**. `HoldSeats`, `ConfirmBooking`, `CancelBooking` mỗi cái một transaction ngắn. Domain (`Event`, `Seat`) không biết gì về transaction; nó vẫn là Java thuần như M0. Điều này khớp với [class diagram M0](../../architecture/class-diagram-m0.md) (quyết định 3.3): việc phối hợp hai aggregate `Event` và `Booking` thuộc về use case, cũng là chỗ đặt transaction.

Lưu ý một điểm khớp nối: ở M0, domain kiểm tra "ghế còn trống" trong bộ nhớ. Ở M3, nếu repository tải `Event` lên, domain kiểm tra, rồi repository ghi lại **không có điều kiện**, bạn đã tái tạo đúng lost update của mục 5.5. Repository phải ghi bằng câu có điều kiện (`WHERE status = 'AVAILABLE'` hoặc `WHERE version = :versionDaDoc`, xem [G4.07](07-locking-db.md)) và báo lỗi khi số dòng không khớp.

### 11.3. Quyết định 3: các lớp bảo vệ

| Lớp | Bảo vệ gì |
|---|---|
| Domain (Java) | Luật chuyển trạng thái, tất cả hoặc không, thông báo lỗi dễ hiểu |
| Câu ghi có điều kiện + kiểm tra số dòng | Không hai người cùng giữ một ghế |
| Partial unique index `tickets (seat_id) WHERE status = 'VALID'` | Không hai vé hợp lệ cho một ghế, kể cả khi code có lỗi |
| Luật nhiều dòng (giới hạn ghế mỗi khách) | Một trong các cách ở mục 7.4, ghi vào ADR |

### 11.4. Test cần viết (M4, Testcontainers, [G5.03](../gd5-kiem-thu/03-integration-test.md))

| # | Given | When | Then |
|---|---|---|---|
| 1 | Ghế A4 trống | 100 luồng cùng giữ A4 | Đúng **1** thành công, 99 nhận `SeatNotAvailableException`; DB có đúng 1 hold `ACTIVE` chứa A4 |
| 2 | B1, B4 trống, B2 đã bán | Giữ (B1, B2) | Thất bại; B1 vẫn `AVAILABLE` (tất cả hoặc không) |
| 3 | Hold hợp lệ | `ConfirmBooking`, giả lập lỗi khi chèn vé | Không có booking, ghế vẫn `HELD`, hold vẫn `ACTIVE` (atomicity) |
| 4 | Hai luồng xác nhận **cùng một** hold | Chạy song song | Đúng 1 booking (hold chỉ xác nhận một lần) |
| 5 | Luật tối đa 4 ghế, khách đang giữ 1 ghế | 2 luồng mỗi luồng giữ thêm 2 ghế | Tổng ghế đang giữ ≤ 4 (bắt write skew) |
| 6 | Chèn thẳng hai vé `VALID` cho cùng một ghế bằng SQL | | Lỗi 23505 (ràng buộc hoạt động) |

Test đồng thời phải dùng **PostgreSQL thật**, không phải H2 hay mock: hành vi khóa và isolation khác nhau giữa các database. Để test 1 thật sự "cùng lúc", cho các luồng chờ ở một `CountDownLatch` rồi thả đồng loạt ([G0.15](../gd0-nen-tang/15-concurrency.md)).

### 11.5. Ghi chú cho PR/ADR

```markdown
### Transaction và đồng thời
- Mức isolation: Read Committed (mặc định PostgreSQL).
- Giữ ghế: một câu UPDATE ... WHERE status = 'AVAILABLE' RETURNING; số dòng ≠ số ghế → rollback.
- Lớp cuối: partial unique index tickets(seat_id) WHERE status = 'VALID'.
- Luật "tối đa 4 ghế/khách/sự kiện": <cách đã chọn ở mục 7.4> vì <lý do>.
- Không gọi dịch vụ ngoài trong transaction; email qua outbox (M6).
- Retry: 40001/40P01 tối đa 3 lần với backoff; 23505 không retry.
- Test: 100 luồng giữ cùng ghế trên PostgreSQL thật (Testcontainers).
```

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| `SELECT` trạng thái rồi `UPDATE` không điều kiện, ở Read Committed | Lost update (mục 5.5) | Câu ghi có điều kiện + kiểm tra số dòng, hoặc `FOR UPDATE` |
| Nghĩ Repeatable Read chặn mọi thứ | Không chặn write skew (mục 5.6) | Serializable, khóa dòng đại diện, hoặc ràng buộc |
| Dùng Serializable/Repeatable Read mà không retry | Người dùng nhận lỗi 40001 ngẫu nhiên | Retry cả transaction, có giới hạn và backoff |
| Retry chỉ câu lệnh bị lỗi | Dữ liệu đọc trước đó đã cũ | Chạy lại từ `BEGIN` |
| Retry lỗi 23505 | Vi phạm unique là câu trả lời nghiệp vụ | Chuyển thành lỗi nghiệp vụ (`SeatNotAvailableException`) |
| Bắt `SQLException` rồi chạy tiếp câu khác trong cùng transaction | Transaction đã aborted, mọi lệnh bị từ chối | Rollback (hoặc dùng savepoint có chủ đích) |
| Gọi API thanh toán, gửi email trong transaction | Giữ khóa lâu; tác dụng ngoài không rollback được | Tách ra; outbox |
| Bắt exception và nuốt trong method `@Transactional` | Spring commit dữ liệu dở dang | Ném lại, hoặc đánh dấu rollback-only |
| Gọi method `@Transactional` từ cùng class | Không qua proxy, không có transaction | Gọi qua bean khác |
| Khóa nhiều dòng không theo thứ tự cố định | Deadlock 40P01 | `ORDER BY id FOR UPDATE` |
| Test đồng thời trên H2 / mock | Hành vi khóa khác PostgreSQL | Testcontainers với PostgreSQL thật |
| Transaction mở lâu (quên commit, chờ người dùng) | Khóa treo, pool cạn, VACUUM khó dọn | Transaction ngắn; `idle_in_transaction_session_timeout` |

---

## 13. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Kể các mức isolation và hiện tượng mỗi mức cho phép. Mặc định của PostgreSQL là gì?</summary>

Chuẩn SQL: Read Uncommitted (cho dirty read), Read Committed (cho non-repeatable read, phantom), Repeatable Read (cho phantom), Serializable (không cho hiện tượng nào). PostgreSQL mặc định **Read Committed**; Read Uncommitted hoạt động như Read Committed (không bao giờ dirty read); Repeatable Read của PostgreSQL cũng chặn phantom và báo lỗi 40001 thay vì để lost update, nhưng vẫn cho write skew; Serializable dùng SSI, chặn cả write skew bằng cách hủy một transaction.

</details>

<details>
<summary><b>Q2.</b> MVCC là gì? Vì sao "đọc không chặn ghi"?</summary>

Mỗi UPDATE tạo phiên bản dòng mới thay vì sửa tại chỗ; mỗi phiên bản ghi transaction tạo ra (`xmin`) và transaction xóa nó (`xmax`). Mỗi câu lệnh/transaction đọc theo một snapshot: chỉ thấy phiên bản do transaction đã commit trước thời điểm chụp tạo ra. Người đọc chỉ cần chọn phiên bản phù hợp, không cần khóa dòng, nên không chặn người ghi và ngược lại. Giá phải trả: phiên bản cũ tích tụ, cần VACUUM dọn; ghi cùng dòng vẫn phải chờ nhau.

</details>

<details>
<summary><b>Q3.</b> Hai người cùng mua chiếc ghế cuối cùng. Bạn chống bán trùng thế nào ở Read Committed?</summary>

Gộp kiểm tra vào câu ghi: `UPDATE seats SET status = 'HELD' ... WHERE id = ? AND status = 'AVAILABLE'`, rồi kiểm tra số dòng bị ảnh hưởng. Ở Read Committed, lệnh ghi thứ hai chờ lệnh thứ nhất, sau đó đánh giá lại điều kiện trên phiên bản mới nhất nên được 0 dòng. Thêm partial unique index trên vé hợp lệ làm lớp bảo vệ cuối. Các phương án khác: `SELECT ... FOR UPDATE` khi cần logic phức tạp; khóa lạc quan với cột `version`; Serializable + retry. Không dùng khóa trong JVM vì có nhiều instance.

</details>

<details>
<summary><b>Q4.</b> Write skew là gì? Cho ví dụ và cách chặn.</summary>

Hai transaction đọc chung một tập dữ liệu, mỗi bên kiểm tra luật rồi ghi vào **dòng khác nhau**; từng bên hợp lệ nhưng gộp lại vi phạm luật. Ví dụ: luật tối đa 4 ghế mỗi khách, hai request song song mỗi cái thấy khách đang giữ 1 ghế và giữ thêm 2 → tổng 5. Snapshot isolation (Repeatable Read) không chặn được vì không có xung đột ghi cùng dòng. Chặn bằng: Serializable + retry; khóa một dòng đại diện chung (`FOR UPDATE`); advisory lock; hoặc biến luật thành cập nhật có điều kiện trên một dòng duy nhất (bảng quota).

</details>

<details>
<summary><b>Q5.</b> Vì sao không nên gọi cổng thanh toán bên trong transaction?</summary>

(1) Transaction giữ khóa dòng và connection trong suốt thời gian chờ mạng, làm request khác xếp hàng và pool cạn. (2) Tác dụng bên ngoài không rollback được: tiền đã trừ nhưng transaction rollback (hoặc commit thất bại sau khi đã trừ tiền). Cách làm: gọi thanh toán ngoài transaction với idempotency key, ghi kết quả trong transaction ngắn; các tác dụng sau commit (email, sự kiện) đi qua outbox.

</details>

<details>
<summary><b>Q6.</b> Gặp lỗi <code>could not serialize access</code> thì xử lý thế nào?</summary>

Đó là SQLSTATE 40001, lỗi tạm thời do xung đột đồng thời ở Repeatable Read/Serializable. Rollback và chạy lại **toàn bộ transaction** từ đầu (đọc lại dữ liệu, quyết định lại), giới hạn số lần (ví dụ 3), có backoff ngẫu nhiên. Phải đảm bảo phần chạy lại không lặp tác dụng ngoài (idempotent). Nếu tỉ lệ lỗi cao, xem lại thiết kế: giảm tranh chấp, thu hẹp transaction, hoặc dùng cập nhật có điều kiện ở Read Committed.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt

- Transaction = một nhóm thao tác là một đơn vị. ACID: A (phiên bản của transaction hủy thì vô hình), C (ràng buộc bạn khai báo), I (MVCC, khóa, SSI), D (WAL đẩy xuống đĩa khi commit).
- Lỗi trong transaction làm nó aborted; `COMMIT` thành `ROLLBACK`.
- MVCC: UPDATE tạo phiên bản mới; snapshot quyết định thấy gì. Read Committed chụp mỗi câu; Repeatable Read chụp một lần ở câu đầu tiên.
- Năm hiện tượng: dirty (PG không bao giờ), non-repeatable và phantom (có ở RC, chặn từ RR), lost update (RC âm thầm; RR báo lỗi), write skew (chỉ Serializable chặn).
- Read Committed: lệnh ghi cùng dòng chờ nhau và đánh giá lại `WHERE` → câu ghi có điều kiện là nguyên tử. Đọc ở câu này, ghi ở câu kia thì không an toàn.
- Chống bán trùng: `UPDATE ... WHERE status = 'AVAILABLE'` + đếm dòng; `FOR UPDATE` theo thứ tự; partial unique index; Serializable + retry cho luật nhiều dòng.
- Ứng dụng: một use case một transaction ngắn; không gọi dịch vụ ngoài bên trong; retry 40001/40P01 cả transaction; không retry 23505.

### 14.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Mức isolation mặc định của PostgreSQL? | Read Committed |
| PostgreSQL có dirty read không? | Không, ở mọi mức |
| Read Committed chụp snapshot khi nào? | Đầu mỗi câu lệnh |
| Repeatable Read chụp snapshot khi nào? | Ở câu lệnh đầu tiên của transaction (không phải `BEGIN`) |
| Lost update ở RR của PostgreSQL thành gì? | Lỗi 40001 "could not serialize access due to concurrent update" |
| Mức nào chặn write skew? | Serializable |
| `UPDATE ... WHERE status = 'AVAILABLE'` an toàn ở RC vì sao? | Lệnh ghi sau chờ, rồi đánh giá lại `WHERE` trên phiên bản mới nhất |
| Sau một lỗi trong transaction, `COMMIT` cho ra gì? | `ROLLBACK` |
| SQLSTATE nào nên retry? | 40001, 40P01 |
| Vì sao không gửi email trong transaction? | Giữ khóa lâu; email không rollback được |

### 14.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bán vé ở quầy: **"Vì sao hai quầy bán vé cùng lúc mà không bao giờ bán trùng một ghế, và vì sao luật 'mỗi người tối đa 4 vé' lại khó giữ hơn luật 'mỗi ghế một người'?"** Nếu bạn giải thích được vì sao luật thứ hai liên quan tới **nhiều dòng**, bạn đã hiểu write skew.

### 14.4. Luyện thêm

- Làm lại toàn bộ mục 10 trên PostgreSQL 17 và 18; hành vi isolation phải giống nhau.
- Đọc ví dụ trong trang wiki PostgreSQL "SSI" (Serializable Snapshot Isolation) và dựng lại một ví dụ tương tự trên bảng `holds`.

## Đọc thêm

- Tài liệu PostgreSQL: chương "Concurrency Control", đặc biệt mục "Transaction Isolation" (bảng hiện tượng theo mức, mô tả Read Committed đánh giá lại `WHERE`, ví dụ Serializable) và "Explicit Locking".
- Martin Kleppmann, *Designing Data-Intensive Applications*, chương 7 "Transactions": giải thích rõ nhất về lost update, write skew, snapshot isolation và SSI.
- Dan Ports, Kevin Grittner, "Serializable Snapshot Isolation in PostgreSQL" (VLDB 2012): bài báo mô tả cách PostgreSQL cài Serializable.
- Tài liệu Spring Framework: mục "Transaction Management" (`@Transactional`, quy tắc rollback, proxy).
