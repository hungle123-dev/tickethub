# G4.07 — Locking trong database: pessimistic và optimistic

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3) |
| **Thời lượng** | Đọc 80–100 phút · Luyện tập 2–3 giờ (cần Docker để chạy PostgreSQL) · Áp dụng M3: 1–2 buổi |
| **Cần biết trước** | [G0.15 Concurrency](../gd0-nen-tang/15-concurrency.md) (race condition, mutex, deadlock, CAS) · [G4.06 Transaction](06-transaction.md) (BEGIN/COMMIT, isolation level) · [G4.04 SQL](04-sql.md) · CONC-01 → CONC-03 trong [backlog M0](../../TicketHub-M0-Backlog.md) |
| **Dùng cho** | **M3**: API giữ ghế và xác nhận đặt vé không bán trùng · M4: test "100 người mua cùng một ghế" với PostgreSQL thật · M8: hàng đợi job bằng `SKIP LOCKED` |
| **Roadmap** | GĐ4 — Database: Locking (optimistic vs pessimistic, `SELECT ... FOR UPDATE`) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Vẽ timeline hai phiên** (hai transaction chạy song song) cho kiểu "đọc kiểm tra rồi mới ghi", và chỉ ra đúng thời điểm ghế bị bán hai lần.
2. **Viết ba cách chống bán trùng** trong PostgreSQL: `SELECT ... FOR UPDATE`, `UPDATE ... WHERE status = 'AVAILABLE'` có kiểm tra số dòng, và optimistic locking bằng cột `version`. Với mỗi cách, **dự đoán chính xác** phiên thứ hai sẽ chờ hay không, và nhận về kết quả gì.
3. **Giải thích bên trong**: khóa dòng của PostgreSQL nằm ở đâu, phiên bị chặn đang chờ cái gì, và vì sao `UPDATE` sau khi chờ lại "nhìn thấy" dữ liệu mới.
4. **Phòng và xử lý deadlock**: khóa theo thứ tự cố định, nhận ra lỗi `40P01`, thử lại cả transaction.
5. **Chọn đúng công cụ** cho từng tình huống: `NOWAIT`, `lock_timeout`, `SKIP LOCKED`, advisory lock.
6. **Đặt lớp phòng thủ cuối** bằng unique index (kể cả partial unique index), và ánh xạ được từng giải pháp về bản trong bộ nhớ ở CONC-02, CONC-03.

## Bản đồ bài học

```
 1. Bài toán: khóa Java hết tác dụng ──► 2. Cách ngây thơ: check rồi update
                                                   │
       ┌───────────────────────────────────────────┘
       ▼
 3. Pessimistic: FOR UPDATE ──► 4. UPDATE có điều kiện ──► 5. Optimistic: version
                                                                   │
 8. Không muốn chờ: NOWAIT, SKIP LOCKED ◄── 7. Deadlock ◄── 6. Unique constraint
       │
       ▼
 9. Advisory lock ──► 10. Chọn cách nào ──► 11. Từ CONC sang M3 ──► 12. JPA/Spring
                                                                        │
  17. Ôn tập ◄── 16. Phỏng vấn ◄── 15. Sai lầm ◄── 14. Áp dụng M3 ◄── 13. Luyện tập
```

---

## 1. Bài toán: khóa trong Java hết tác dụng

### 1.1. Nhắc lại M0

Ở CONC-01 bạn đã thấy 100 thread cùng giữ ghế `A1` thì có **nhiều hơn một** thread thành công. Thủ phạm là đoạn *check-then-act* (kiểm tra rồi hành động):

```java
if (seat.isAvailable()) {   // (1) kiểm tra
  seat.hold();              // (2) hành động
}
```

Giữa (1) và (2) có một khe hở. Thread khác chen vào khe đó, cũng thấy ghế trống, cũng giữ. Ở CONC-02 bạn bịt khe bằng `synchronized` hoặc `ReentrantLock`. Ở CONC-03 bạn bịt bằng compare-and-swap trên một trường `version`.

Cả hai cách đều dựa trên một giả định ngầm: **mọi thread cùng nằm trong một JVM**, cùng nhìn thấy một đối tượng khóa.

### 1.2. M3 phá vỡ giả định đó

Từ M3, TicketHub là REST API. Khi mở bán Rock Night, bạn chạy 3 bản (instance) của app sau một load balancer, cùng ghi vào **một** PostgreSQL:

```
           khách An                     khách Bình
               │                             │
               ▼                             ▼
        ┌──────────────── load balancer ──────────────┐
        ▼                       ▼                     ▼
  ┌───────────┐          ┌───────────┐         ┌───────────┐
  │ app #1    │          │ app #2    │         │ app #3    │
  │ JVM riêng │          │ JVM riêng │         │ JVM riêng │
  │ lock riêng│          │ lock riêng│         │ lock riêng│
  └─────┬─────┘          └─────┬─────┘         └─────┬─────┘
        └──────────────┬───────┴─────────────────────┘
                       ▼
               ┌───────────────┐
               │  PostgreSQL   │   ← nơi DUY NHẤT cả ba cùng nhìn thấy
               │  bảng seats   │
               └───────────────┘
```

Request của An vào app #1, request của Bình vào app #2. `ReentrantLock` của app #1 và app #2 là **hai đối tượng khác nhau trong hai vùng nhớ khác nhau**. An khóa cái của mình, Bình khóa cái của mình, không ai chặn ai. Lỗi CONC-01 quay trở lại nguyên vẹn.

### 1.3. Ví dụ đời thường

Một rạp có hai quầy bán vé ở hai cửa khác nhau. Mỗi quầy có một ổ khóa riêng cho ngăn kéo tiền. Ổ khóa ở quầy 1 chẳng ngăn được nhân viên quầy 2 bán ghế A1. Muốn không bán trùng, **thứ quyết định "A1 đã có chủ chưa" phải là thứ cả hai quầy dùng chung**: tấm bảng sơ đồ ghế treo giữa sảnh, và luật "muốn bán ghế nào thì phải đánh dấu lên bảng, ai đánh dấu trước thì được".

Trong M3, tấm bảng đó là **bảng `seats` trong PostgreSQL**. Bài này học cách bắt PostgreSQL thực thi luật "ai trước được trước".

### 1.4. Bảng dùng trong bài

Để timeline dễ đọc, bài này dùng một bảng đơn giản hóa (bản đầy đủ có bảng `holds` riêng và id kiểu UUID, xem [G4.08](08-migration.md)):

```sql
CREATE TABLE seats (
  id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id        BIGINT NOT NULL REFERENCES events (id),
  code            VARCHAR(3) NOT NULL,              -- 'A1', 'B12'
  status          VARCHAR(10) NOT NULL DEFAULT 'AVAILABLE'
                  CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
  hold_id         TEXT,                             -- ai đang giữ, ví dụ 'h-an'
  hold_expires_at TIMESTAMPTZ,
  version         INT NOT NULL DEFAULT 0,
  UNIQUE (event_id, code)
);
```

Sự kiện Rock Night có `id = 1`, ghế `A1` có `id = 1`. Hai khách là **An** (`h-an`) và **Bình** (`h-binh`). Ba trạng thái `AVAILABLE`, `HELD`, `BOOKED` khớp với `SeatStatus` trong code và [glossary](../../glossary.md).

> 💬 **Về các kết quả trong bài:** mọi timeline dưới đây được chạy thật trên PostgreSQL 16 ở mức isolation mặc định `READ COMMITTED`, hai phiên `psql` chạy song song. Các dòng `UPDATE 1`, `UPDATE 0`, thông báo lỗi... là chép nguyên từ màn hình. Phần Luyện tập hướng dẫn bạn tự chạy lại.

---

## 2. Cách ngây thơ: đọc kiểm tra rồi mới ghi

### 2.1. Đoạn code "trông có vẻ đúng"

Bản dịch thẳng từ code M0 sang SQL:

```sql
BEGIN;
SELECT status FROM seats WHERE event_id = 1 AND code = 'A1';
-- Java: nếu status == AVAILABLE thì...
UPDATE seats SET status = 'HELD', hold_id = 'h-an' WHERE event_id = 1 AND code = 'A1';
COMMIT;
```

Có `BEGIN`/`COMMIT` hẳn hoi. Nhiều người nghĩ "đã có transaction thì an toàn". Hãy xem chuyện gì xảy ra.

### 2.2. Timeline hai phiên

| Thời điểm | Phiên A (An) | Phiên B (Bình) | Bảng `seats`, dòng A1 |
|---|---|---|---|
| t1 | `BEGIN;` | | AVAILABLE, hold_id = null |
| t2 | `SELECT status ...` → **AVAILABLE** | | |
| t3 | | `BEGIN;` | |
| t4 | | `SELECT status ...` → **AVAILABLE** | (A chưa ghi gì) |
| t5 | `UPDATE ... hold_id = 'h-an'` → `UPDATE 1` | | A đã ghi nhưng **chưa commit**; A đang giữ khóa dòng |
| t6 | | `UPDATE ... hold_id = 'h-binh'` → **đứng chờ** | B muốn ghi dòng mà A đang khóa |
| t7 | `COMMIT;` | | HELD, h-an (đã commit) |
| t8 | | (hết chờ) → `UPDATE 1` | B ghi đè: HELD, **h-binh** |
| t9 | | `COMMIT;` | HELD, **h-binh** |

Kết quả cuối cùng:

```
 code | status | hold_id
------+--------+---------
 A1   | HELD   | h-binh
```

Cả An lẫn Bình đều nhận "giữ ghế thành công". Nhưng trong database, ghế chỉ ghi tên Bình. Lượt giữ của An **biến mất không một tiếng động**. Hiện tượng này có tên là **lost update** (mất cập nhật): một lần ghi bị lần ghi sau đè lên mà không ai biết.

Đến lúc An bấm "xác nhận", hệ thống sẽ báo lỗi khó hiểu, hoặc tệ hơn, nếu code xác nhận không kiểm tra `hold_id`, sẽ bán A1 cho cả hai người.

### 2.3. Vì sao transaction không cứu?

Transaction đảm bảo **tất cả hoặc không** (atomicity) và cho mỗi câu lệnh một **ảnh chụp** dữ liệu nhất quán (isolation). Nó **không** tự biến đoạn "đọc rồi ghi" của bạn thành một khối không ai chen vào được.

Cụ thể, ở `READ COMMITTED` (mặc định của PostgreSQL):

- **Mỗi câu lệnh** nhìn thấy ảnh chụp các dữ liệu đã commit **tại lúc câu lệnh đó bắt đầu**. Ở t4, A chưa commit, nên B thấy `AVAILABLE`. Hoàn toàn đúng luật.
- `SELECT` thường **không khóa gì**. Nhờ vậy người xem sơ đồ ghế không bao giờ làm chậm người mua, nhưng cũng có nghĩa là kết quả bạn đọc được **có thể đã cũ** ngay khi bạn nhận được nó.
- Ở t6, `UPDATE` của B gặp dòng mà A đang sửa dở, nên phải chờ. Khi A commit, PostgreSQL kiểm tra lại điều kiện `WHERE` của B trên **phiên bản mới nhất** của dòng. Điều kiện chỉ là `event_id = 1 AND code = 'A1'`, vẫn đúng, nên B ghi đè.

Câu hỏi "ghế còn trống không?" được trả lời ở t4, còn việc ghi xảy ra ở t8. Giữa hai thời điểm đó thế giới đã thay đổi, và câu `UPDATE` **không hề hỏi lại**.

### 2.4. Con số: 50 khách cùng bấm "giữ A1"

Mình viết một chương trình Java nhỏ (ở phần Luyện tập): 50 virtual thread, mỗi thread một kết nối riêng, cùng chờ một `CountDownLatch` rồi đồng loạt chạy đoạn SQL trên. Chạy 3 vòng với PostgreSQL 16 trong Docker:

```
naive        -> 50 người nghĩ mình đã giữ được A1
naive        -> 50 người nghĩ mình đã giữ được A1
naive        -> 37 người nghĩ mình đã giữ được A1
```

Không phải "thỉnh thoảng mới lỗi". Khi tải dồn vào cùng một khoảnh khắc (đúng kiểu mở bán), gần như **ai cũng thắng**.

> 💬 **Nói thật về REPEATABLE READ:** nếu B chạy ở `REPEATABLE READ`, PostgreSQL phát hiện được lost update này. Thay vì ghi đè, câu `UPDATE` của B báo lỗi `could not serialize access due to concurrent update` (SQLSTATE `40001`), và B phải thử lại cả transaction. Mình đã chạy thử, đúng như vậy. Đó cũng là một cách sửa. Nhưng nó dựa vào hành vi riêng của PostgreSQL (MySQL/InnoDB ở `REPEATABLE READ` không phát hiện kiểu này, theo *Designing Data-Intensive Applications* chương 7), và bắt mọi chỗ gọi phải biết retry. Các cách ở mục 3–5 rõ ràng hơn và chạy được ở `READ COMMITTED`.

> ✅ **Tự kiểm tra 2:** Nếu ở t7 phiên A `ROLLBACK` thay vì `COMMIT`, kết quả cuối cùng là gì? Có còn ai bị "mất" không?
> <details><summary>Đáp án</summary>B hết chờ, kiểm tra lại WHERE trên dòng gốc (A1 vẫn AVAILABLE vì A đã hủy), ghi thành công: HELD, h-binh. Lần này không ai bị mất: An không được ghế, nhưng app của An cũng biết là đã rollback nên không báo thành công. Lỗi chỉ xảy ra khi **cả hai** đều tin mình thắng.</details>

---

## 3. Pessimistic locking: `SELECT ... FOR UPDATE`

### 3.1. Ý tưởng

**Pessimistic** (bi quan) nghĩa là: "tôi tin chắc sẽ có người tranh, nên tôi **khóa trước** rồi mới đọc và quyết định". Ví dụ đời thường: thay vì đứng nhìn tấm bảng sơ đồ ghế, nhân viên **gỡ thẻ ghế A1 khỏi bảng cầm trong tay**. Quầy khác muốn bán A1 phải đứng chờ đến khi thẻ được treo lại, và lúc đó sẽ thấy thẻ đã đóng dấu "đã giữ".

Trong SQL, "gỡ thẻ cầm trong tay" là thêm `FOR UPDATE` vào câu `SELECT`:

```sql
BEGIN;
SELECT id, status FROM seats WHERE event_id = 1 AND code = 'A1' FOR UPDATE;
-- Java kiểm tra status
UPDATE seats SET status = 'HELD', hold_id = 'h-an' WHERE id = 1;
COMMIT;   -- khóa được nhả ở đây (hoặc ở ROLLBACK)
```

### 3.2. Timeline

| Thời điểm | Phiên A (An) | Phiên B (Bình) | Ghi chú |
|---|---|---|---|
| t1 | `BEGIN;` | | |
| t2 | `SELECT ... FOR UPDATE` → `AVAILABLE` | | A **khóa dòng A1** |
| t3 | | `BEGIN;` | |
| t4 | | `SELECT ... FOR UPDATE` → **đứng chờ** | Dòng đang bị A khóa |
| t5 | Java thấy AVAILABLE → `UPDATE ...` → `UPDATE 1` | (vẫn chờ) | |
| t6 | `COMMIT;` | | Khóa được nhả |
| t7 | | (hết chờ) → trả về `HELD` | B đọc được **phiên bản mới nhất** |
| t8 | | Java thấy HELD → ném `SeatNotAvailableException` → `ROLLBACK` | API trả 409 cho Bình |

Khe hở giữa "kiểm tra" và "ghi" vẫn còn, nhưng **không ai chen vào được**, vì muốn đọc kiểu `FOR UPDATE` thì phải xếp hàng. Chạy chương trình 50 thread với cách này: `forUpdate -> 1 người nghĩ mình đã giữ được A1`, cả 3 vòng.

### 3.3. Ba luật phải nhớ

1. **Khóa chỉ sống trong transaction.** Khóa dòng được giữ đến `COMMIT` hoặc `ROLLBACK`. Nếu kết nối đang ở chế độ autocommit (mỗi câu lệnh tự là một transaction), khóa được nhả ngay khi câu `SELECT ... FOR UPDATE` kết thúc, tức là **vô dụng**. Trong JDBC phải `setAutoCommit(false)`; trong Spring phải nằm trong `@Transactional`.
2. **`SELECT` thường không bị chặn.** Người đang xem sơ đồ ghế (`SELECT` không có `FOR UPDATE`) vẫn đọc bình thường, thấy phiên bản đã commit gần nhất. PostgreSQL dùng **MVCC** (multi-version concurrency control: mỗi dòng có thể có nhiều phiên bản, người đọc xem phiên bản phù hợp với ảnh chụp của mình), nên **người đọc không chặn người ghi, người ghi không chặn người đọc**. Chỉ những ai cũng muốn khóa hoặc sửa dòng đó mới phải chờ.
3. **Khóa càng lâu, hàng chờ càng dài.** Giữa `FOR UPDATE` và `COMMIT` tuyệt đối không gọi dịch vụ ngoài (cổng thanh toán, gửi email). Cổng thanh toán mất 3 giây thì mọi người tranh ghế đó đứng chờ 3 giây, mỗi người chiếm một kết nối trong pool suốt 3 giây đó.

### 3.4. Bên trong: khóa dòng nằm ở đâu, và B đang chờ cái gì?

Lúc phiên B đang đứng chờ ở t4, mình mở phiên thứ ba để quan sát:

```sql
SELECT xmax, status FROM seats WHERE id = 1;
```
```
 xmax |  status
------+-----------
  808 | AVAILABLE
```

```sql
SELECT locktype, mode, granted, transactionid, pid FROM pg_locks
WHERE locktype IN ('tuple', 'transactionid') ORDER BY pid;
```
```
   locktype    |        mode         | granted | transactionid | pid
---------------+---------------------+---------+---------------+-----
 transactionid | ExclusiveLock       | t       |           808 | 240   ← A giữ khóa trên chính transaction của mình
 tuple         | AccessExclusiveLock | t       |               | 248   ← B đứng đầu hàng chờ cho dòng này
 transactionid | ShareLock           | f       |           808 | 248   ← B chờ transaction 808 kết thúc
```

(Số `808`, `240`, `248` trên máy bạn sẽ khác.) Đọc ra được ba điều:

- **Khóa dòng được ghi thẳng vào dòng.** Cột ẩn `xmax` của dòng A1 chứa số hiệu transaction của A (`808`) cùng vài bit cờ cho biết "đang bị khóa kiểu FOR UPDATE". PostgreSQL **không** giữ một bảng khóa dòng trong RAM, nên khóa một triệu dòng cũng không làm tràn bộ nhớ khóa. Cái giá: khóa một dòng là **sửa header của dòng đó**, tức là một thao tác ghi (trang dữ liệu bị đánh dấu "bẩn" và có ghi WAL). `FOR UPDATE` không miễn phí như `SELECT` thường.
- **B không chờ "dòng", B chờ "transaction 808".** Mỗi transaction tự giữ một khóa độc quyền trên số hiệu của chính nó cho đến khi kết thúc. Ai muốn đợi A xong thì xin `ShareLock` trên số `808`, và chỉ được cấp khi A commit hoặc rollback. Vì thế cột `granted` của B là `f`.
- `pg_stat_activity` cho phiên B: `wait_event_type = Lock`, `wait_event = transactionid`. Khi production chậm bất thường, đây là truy vấn đầu tiên nên chạy để biết ai đang chờ ai.

### 3.5. Bốn mức khóa dòng

`FOR UPDATE` là mức mạnh nhất. PostgreSQL có bốn mức:

| Mệnh đề | Dùng khi | Xung đột với |
|---|---|---|
| `FOR UPDATE` | Sẽ xóa dòng hoặc sửa cột khóa (khóa chính, cột có unique index được khóa ngoại dùng) | Cả bốn mức |
| `FOR NO KEY UPDATE` | Sẽ sửa các cột **không phải** khóa (như `status`) | `FOR UPDATE`, `FOR NO KEY UPDATE`, `FOR SHARE` |
| `FOR SHARE` | Muốn chắc dòng không bị ai sửa trong lúc mình làm, nhưng mình không sửa | `FOR UPDATE`, `FOR NO KEY UPDATE` |
| `FOR KEY SHARE` | Chỉ cần dòng không bị xóa / đổi khóa | `FOR UPDATE` |

Hai chi tiết liên quan trực tiếp đến TicketHub:

- Một câu `UPDATE seats SET status = ...` không đụng cột khóa sẽ **tự lấy** khóa mức `FOR NO KEY UPDATE` trên các dòng nó sửa.
- Khi bạn `INSERT` một dòng vào bảng con có khóa ngoại trỏ tới `seats` (ví dụ `tickets.seat_id`), PostgreSQL lấy `FOR KEY SHARE` trên dòng ghế được trỏ tới, để ghế đó không bị xóa giữa chừng. `FOR KEY SHARE` **xung đột với `FOR UPDATE`** nhưng **không** xung đột với `FOR NO KEY UPDATE`.

Hệ quả: nếu bạn chỉ định đổi `status`, dùng `FOR NO KEY UPDATE` là vừa đủ chặn những người tranh ghế, lại không chặn các câu `INSERT` vé ở bảng con. Ở M3 lưu lượng nhỏ, `FOR UPDATE` vẫn đúng; đây là chi tiết để bạn hiểu khi đọc log khóa sau này.

### 3.6. Giữ nhiều ghế: tất cả hoặc không

Khách giữ A1 và A2. Khóa cả hai, kiểm tra cả hai, rồi mới ghi:

```sql
BEGIN;
SELECT id, code, status FROM seats
 WHERE event_id = 1 AND code IN ('A1', 'A2')
 ORDER BY id                 -- thứ tự khóa cố định, lý do ở mục 7
 FOR UPDATE;
-- Java: đủ 2 dòng và cả 2 AVAILABLE? Không thì ROLLBACK, trả 409.
UPDATE seats SET status = 'HELD', hold_id = 'h-an' WHERE id IN (1, 2);
COMMIT;
```

### 3.7. Đánh đổi

| Được | Mất |
|---|---|
| Dễ hiểu: y hệt `lock(); try { ... } finally { unlock(); }` của CONC-02 | Hai vòng gọi DB trở lên (SELECT, rồi UPDATE) trong khi đang giữ khóa |
| Logic kiểm tra phức tạp viết được trong Java (đọc nhiều cột, gọi `Seat.hold()` của domain) | Giữ khóa lâu nếu code Java chậm; dễ deadlock nếu thứ tự khóa không cố định |
| Người thua biết ngay là ghế đã có chủ, không phải thử lại | Mỗi lần khóa là một lần ghi header dòng |

---

## 4. Cập nhật có điều kiện: kiểm tra và ghi trong một câu lệnh

### 4.1. Ý tưởng

Vấn đề của cách ngây thơ là "kiểm tra" và "ghi" nằm ở **hai câu lệnh**. Cách triệt để nhất là **gộp chúng làm một**: đưa điều kiện kiểm tra vào `WHERE` của chính câu `UPDATE`.

```sql
UPDATE seats
   SET status = 'HELD', hold_id = 'h-an'
 WHERE event_id = 1 AND code = 'A1'
   AND status = 'AVAILABLE';          -- ← điều kiện "còn trống" nằm ngay đây
```

Ví dụ đời thường: thay vì hỏi "A1 còn không?" rồi mới nói "bán cho tôi", bạn nói luôn một câu: **"Bán A1 cho tôi nếu nó còn trống."** Nhân viên kiểm tra và đóng dấu trong cùng một động tác, không có khe hở để người khác chen vào.

Kết quả trả về là **số dòng bị ảnh hưởng**: `UPDATE 1` nghĩa là bạn thắng, `UPDATE 0` nghĩa là ghế không còn trống (hoặc không tồn tại). Đây chính là **compare-and-swap** của CONC-03, chỉ khác là "giá trị mong đợi" ở đây là `status = 'AVAILABLE'`.

### 4.2. Timeline

| Thời điểm | Phiên A (An) | Phiên B (Bình) | Ghi chú |
|---|---|---|---|
| t1 | `BEGIN;` | | |
| t2 | `UPDATE ... AND status = 'AVAILABLE'` → `UPDATE 1` | | A khóa dòng, đổi sang HELD (chưa commit) |
| t3 | | `BEGIN;` | |
| t4 | | `UPDATE ... AND status = 'AVAILABLE'` → **đứng chờ** | |
| t5 | `COMMIT;` | | |
| t6 | | (hết chờ) → **`UPDATE 0`** | PostgreSQL kiểm tra lại WHERE trên phiên bản mới: status là HELD, không khớp |
| t7 | | `COMMIT;` | Bình nhận 409 |

```
 code | status | hold_id
------+--------+---------
 A1   | HELD   | h-an
```

Chạy 50 thread: `conditional -> 1 người nghĩ mình đã giữ được A1`, cả 3 vòng.

### 4.3. Bên trong: vì sao B thấy được dữ liệu mới?

Đây là chỗ hay gây thắc mắc. Ở mục 2.3 ta nói mỗi câu lệnh ở `READ COMMITTED` nhìn một ảnh chụp lúc câu lệnh **bắt đầu**. Lúc câu `UPDATE` của B bắt đầu (t4), A chưa commit, ảnh chụp ghi A1 là `AVAILABLE`. Vậy sao B lại ra `UPDATE 0`?

Vì `UPDATE`, `DELETE` và `SELECT ... FOR UPDATE` có một luật riêng. Tài liệu PostgreSQL (mục *Transaction Isolation → Read Committed*) mô tả, đại ý:

1. Câu lệnh tìm các dòng khớp `WHERE` theo ảnh chụp lúc bắt đầu. A1 khớp.
2. Định ghi vào A1 thì thấy A1 đang bị transaction khác sửa dở. **Chờ** transaction đó kết thúc.
3. Nếu transaction kia **rollback**: coi như không có gì, ghi vào phiên bản gốc.
4. Nếu transaction kia **commit**: lấy **phiên bản mới nhất** của dòng, **tính lại điều kiện `WHERE`** trên phiên bản đó. Còn khớp thì ghi, không khớp thì **bỏ qua dòng này**.

Bước 4 là chìa khóa. Ở cách ngây thơ, WHERE chỉ có `code = 'A1'`, phiên bản mới vẫn khớp, nên B ghi đè. Ở cách có điều kiện, WHERE có `status = 'AVAILABLE'`, phiên bản mới là `HELD`, không khớp, nên B bỏ qua và trả `UPDATE 0`. **Cùng một cơ chế, khác nhau chỉ ở việc bạn có đưa điều kiện vào WHERE hay không.**

Mình cũng chạy thử biến thể A `ROLLBACK` ở t5: B hết chờ và ra `UPDATE 1`, đúng như bước 3.

### 4.4. Luật sống còn: luôn kiểm tra số dòng

Câu `UPDATE 0` **không phải là lỗi**. Database không ném exception gì cả. Nếu code của bạn bỏ qua giá trị trả về, bạn vẫn báo "thành công" cho Bình. Thư viện nào cũng trả về số dòng:

| Thư viện | Lấy số dòng |
|---|---|
| JDBC | `int n = preparedStatement.executeUpdate();` |
| Spring `JdbcTemplate` | `int n = jdbcTemplate.update(sql, args...);` |
| Spring Data JPA | method `@Modifying @Query("update ...")` khai báo kiểu trả về `int` |

```java
int updated = ps.executeUpdate();
if (updated == 0) {
  throw new SeatNotAvailableException(code, SeatStatus.HELD);   // API dịch thành 409 Conflict
}
```

### 4.5. Nhiều ghế trong một câu

```sql
UPDATE seats
   SET status = 'HELD', hold_id = 'h-chi'
 WHERE event_id = 1
   AND code = ANY (ARRAY['A1', 'A3', 'A4'])
   AND status = 'AVAILABLE';
```

Nếu A1 đã bị giữ, câu này trả `UPDATE 2` (chỉ A3, A4 khớp). Yêu cầu là tất cả hoặc không, nên code so `2 != 3` và **`ROLLBACK`**, trả A3, A4 về như cũ. Transaction làm đúng việc của nó ở đây: hoàn tác phần đã làm.

> ⚠️ **Thứ tự khóa trong một câu UPDATE nhiều dòng.** PostgreSQL khóa các dòng theo thứ tự nó quét tới, và **không hứa** thứ tự đó. Thường thì hai câu giống nhau đi theo cùng một kế hoạch thực thi nên cùng thứ tự, nhưng đừng đặt tính đúng đắn lên chữ "thường thì". Hai cách an toàn: (a) khóa trước bằng `SELECT ... ORDER BY id FOR UPDATE` như mục 3.6, hoặc (b) chấp nhận deadlock hiếm hoi và **thử lại** khi gặp lỗi `40P01` (mục 7). Ở M3, (b) đơn giản và đủ dùng.

### 4.6. Nhả lượt giữ hết hạn ngay trong câu UPDATE

SEAT-03 dùng kỹ thuật "hết hạn khi truy cập": trước mỗi lệnh thì nhả các lượt giữ quá hạn. Với SQL, bạn có thể gộp luôn vào điều kiện:

```sql
UPDATE seats
   SET status = 'HELD', hold_id = :holdId, hold_expires_at = :expiresAt
 WHERE event_id = :eventId
   AND code = ANY (:codes)
   AND (status = 'AVAILABLE'
        OR (status = 'HELD' AND hold_expires_at <= :now));   -- lượt giữ cũ đã hết hạn
```

Ghế đang bị giữ nhưng đã quá hạn được coi như trống. Chú ý dùng `<=` cho khớp với định nghĩa "đúng thời điểm `expiresAt` là đã hết hạn" ở SEAT-03 (`!now.isBefore(expiresAt)`). Và truyền `:now` từ `Clock` của app vào, đừng dùng `now()` của database, để test điều khiển được thời gian.

### 4.7. Đánh đổi

| Được | Mất |
|---|---|
| Một vòng gọi DB; không có khoảng "giữa đọc và ghi" | Điều kiện phải viết được bằng SQL; luật nghiệp vụ phức tạp bị "rò" từ domain xuống SQL |
| Không có khe hở nào | Phải nhớ kiểm tra số dòng |
| Chạy tốt ở `READ COMMITTED`, người thua không cần retry | `UPDATE 0` không cho biết **vì sao** (đã giữ? đã bán? không tồn tại?). Cần thêm một `SELECT` nếu muốn báo lỗi chi tiết |

---

## 5. Optimistic locking: cột `version`

### 5.1. Khi nào khóa trước là không thể?

Ban tổ chức mở form sửa sự kiện Rock Night lúc 9:00, đọc giá vé VIP là 1.500.000 đ, đi pha cà phê, 9:05 mới bấm "Lưu" giá mới 1.800.000 đ. Trong 5 phút đó, đồng nghiệp đã sửa tên sự kiện và giá Standard.

- Giữ `FOR UPDATE` suốt 5 phút? Không thể. Giữa hai request HTTP không có transaction nào sống sót, và không ai giữ kết nối mở trong lúc người dùng đi pha cà phê.
- Cập nhật có điều kiện kiểu `WHERE status = ...`? Không có "trạng thái" nào để so cả. Cái cần biết là: **dòng này có bị ai sửa kể từ lúc tôi đọc không?**

**Optimistic** (lạc quan) nghĩa là: "tôi tin là hiếm khi có người tranh, nên **không khóa gì cả**, đến lúc ghi mới kiểm tra xem có ai chen vào không". Ví dụ đời thường: sửa trang wiki. Bạn bấm "Sửa", hệ thống ghi nhớ bạn đang sửa bản số 41. Lúc bạn lưu, nếu trang đã sang bản 42 (có người lưu trước), wiki báo "xung đột chỉnh sửa" và bắt bạn xem lại.

### 5.2. Cơ chế

Mỗi dòng có một cột `version`, tăng mỗi lần ghi. Đọc thì nhớ version; ghi thì **chỉ ghi nếu version chưa đổi**, và tăng version lên trong cùng câu lệnh:

```sql
-- Đọc (không khóa gì)
SELECT id, status, version FROM seats WHERE event_id = 1 AND code = 'A1';   -- version = 0

-- Ghi
UPDATE seats
   SET status = 'HELD', hold_id = 'h-an', version = version + 1
 WHERE id = 1 AND version = 0;
-- UPDATE 1 → thành công, version giờ là 1
-- UPDATE 0 → có người sửa trước → đọc lại rồi quyết định
```

### 5.3. Timeline

| Thời điểm | Phiên A (An) | Phiên B (Bình) | version |
|---|---|---|---|
| t1 | `SELECT ...` → AVAILABLE, version 0 | | 0 |
| t2 | | `SELECT ...` → AVAILABLE, version 0 | 0 |
| t3 | `UPDATE ... WHERE id = 1 AND version = 0` → `UPDATE 1` | | 1 |
| t4 | | `UPDATE ... WHERE id = 1 AND version = 0` → **`UPDATE 0`** | 1 |

Hai bên không chờ nhau (trừ khi hai câu UPDATE chạy trùng đúng lúc, khi đó cơ chế ở mục 4.3 vẫn áp dụng). Bên đến sau thua và **biết mình thua**. Chạy 50 thread: `optimistic -> 1 người nghĩ mình đã giữ được A1`.

### 5.4. Thua rồi thì sao? Ba kiểu xử lý

| Tình huống | Xử lý khi `UPDATE 0` | Lý do |
|---|---|---|
| Giữ ghế | Báo 409 ngay, **không** thử lại | Thử lại cũng sẽ thấy ghế HELD. Thua là thua thật |
| Ban tổ chức sửa sự kiện | Báo "dữ liệu đã bị người khác thay đổi, hãy tải lại" | Con người phải xem bản mới rồi quyết định, máy không tự gộp được |
| Tăng một bộ đếm (ví dụ số vé đã bán) | Đọc lại, thử lại vài lần | Thao tác cộng dồn luôn áp dụng lại được. Nhưng tốt hơn nữa là `SET sold = sold + 1`: một câu lệnh, khỏi cần version |

Nhắc lại từ CONC-03: khi tranh chấp cao, optimistic kèm retry có thể **thử lại liên tục** mà ít ai tiến lên được, hoặc một người thua mãi (starvation). Với ghế hot, người thua thua vĩnh viễn nên không có retry, vấn đề này không xảy ra. Với bộ đếm hot, nó xảy ra thật.

### 5.5. Khi nào chỉ cần điều kiện trên `status`, khi nào cần `version`?

Mục 4 và mục 5 gần như giống nhau: đều là "UPDATE ... WHERE <giá trị mong đợi>" rồi đếm số dòng. Khác nhau ở **cái bạn so**:

- **So `status`:** đủ khi quyết định của bạn **chỉ phụ thuộc vào status**. Giữ ghế chỉ cần biết "còn trống không".
- **So `version`:** cần khi quyết định phụ thuộc **nhiều cột bạn đã đọc trước đó**. Ban tổ chức quyết định giá VIP mới **dựa trên** giá cũ, tên, ngày... Bất kỳ cột nào đổi cũng có thể làm quyết định sai.

`version` còn tránh được **vấn đề ABA**: ghế đi `AVAILABLE → HELD → AVAILABLE` (lượt giữ hết hạn). Nhìn `status` thì như chưa có gì xảy ra, nhìn `version` (0 → 1 → 2) thì biết đã có hai lần thay đổi. Với giữ ghế, ABA vô hại (ghế trống thật). Với dữ liệu mà lịch sử thay đổi có ý nghĩa, ABA có thể là bug.

### 5.6. Optimistic xuyên tới client: `ETag` và `If-Match`

Ở M3, ý tưởng version đi ra tận API ([G4.01](01-rest-api.md)):

```
GET /events/1                       →  200 OK, ETag: "7", body {... giá VIP 1.500.000 ...}
PUT /events/1   If-Match: "7"       →  200 OK, ETag: "8"         (không ai sửa xen giữa)
PUT /events/1   If-Match: "7"       →  412 Precondition Failed   (ai đó đã đưa nó lên "8")
```

Server dịch `If-Match: "7"` thành `UPDATE events ... WHERE id = 1 AND version = 7`. `UPDATE 0` thì trả `412`.

### 5.7. Đánh đổi

| Được | Mất |
|---|---|
| Không giữ khóa giữa đọc và ghi, chịu được "thời gian suy nghĩ" dài của người dùng | Thêm một cột, phải nhớ tăng nó **trong cùng câu UPDATE** |
| Không có deadlock giữa đọc và ghi | Tranh chấp cao thì tốn công làm rồi bỏ (retry) |
| Đi xuyên được qua HTTP (`ETag`) | Mọi đường ghi đều phải tôn trọng version. Một câu `UPDATE` bên ngoài quên tăng version là phá cơ chế |

> ✅ **Tự kiểm tra 5:** Một admin chạy tay `UPDATE seats SET status = 'AVAILABLE' WHERE id = 1;` để "sửa dữ liệu". Cơ chế version còn bảo vệ được ai không?
> <details><summary>Đáp án</summary>Không. Câu đó không tăng `version`, nên một transaction đã đọc version cũ vẫn ghi được, như thể không có gì thay đổi. Optimistic locking là **quy ước**: chỉ hiệu quả khi mọi đường ghi đều tăng version. Đây là lý do cần thêm lớp phòng thủ mà database tự thực thi, bất kể ai ghi: ràng buộc (mục 6).</details>

---

## 6. Unique constraint: lớp phòng thủ cuối cùng

### 6.1. Vì sao cần thêm một lớp?

Mục 3–5 đều là **quy ước trong code**: đúng khi mọi đường ghi đều làm đúng. Nhưng sớm muộn sẽ có: một API mới do người khác viết quên điều kiện `status`; một script sửa dữ liệu chạy tay; một job đồng bộ từ hệ thống cũ. Chỉ cần một đường như vậy là ghế bị bán hai lần.

Ràng buộc trong database (constraint) thì khác: **database tự kiểm tra ở mọi lần ghi, bất kể ai ghi, bằng cách nào**. Ví dụ đời thường: tấm biển "mỗi ghế chỉ một người" dán trên tường (quy ước) so với **chiếc ghế vật lý** (ràng buộc): dù hai người cầm hai vé A1, chiếc ghế cũng chỉ ngồi được một người.

### 6.2. "Mỗi ghế chỉ có một vé còn hiệu lực"

Luật nghiệp vụ trong [glossary](../../glossary.md): một vé cho đúng một ghế, và vé của booking đã hủy thì hết hiệu lực. Ghế đã hủy có thể bán lại. Vì vậy **không thể** đặt `UNIQUE (seat_id)` trên bảng `tickets`: sau khi hủy rồi bán lại, ghế sẽ có hai vé (một vé hết hiệu lực, một vé còn hiệu lực).

PostgreSQL có **partial unique index**: chỉ ràng buộc trên những dòng thỏa một điều kiện.

```sql
CREATE TABLE tickets (
  id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  seat_id BIGINT NOT NULL REFERENCES seats (id),
  status  VARCHAR(5) NOT NULL DEFAULT 'VALID' CHECK (status IN ('VALID', 'VOID'))
);

CREATE UNIQUE INDEX one_valid_ticket_per_seat
    ON tickets (seat_id) WHERE status = 'VALID';
```

Chạy thử:

```sql
INSERT INTO tickets (seat_id) VALUES (1);       -- INSERT 0 1
INSERT INTO tickets (seat_id) VALUES (1);
-- ERROR:  23505: duplicate key value violates unique constraint "one_valid_ticket_per_seat"
-- DETAIL:  Key (seat_id)=(1) already exists.
UPDATE tickets SET status = 'VOID' WHERE seat_id = 1;   -- hủy vé
INSERT INTO tickets (seat_id) VALUES (1);       -- INSERT 0 1: bán lại được
SELECT * FROM tickets;
```
```
 id | seat_id | status
----+---------+--------
  1 |       1 | VOID
  3 |       1 | VALID
```

Để ý `id = 2` đã biến mất: câu `INSERT` bị lỗi vẫn kịp lấy số 2 từ sequence, và **sequence không bao giờ bị rollback** (để các transaction không phải chờ nhau lấy số). Id có lỗ hổng là bình thường; đừng bao giờ dùng id để đếm số vé.

### 6.3. Khi hai transaction cùng chèn

Nếu A chèn vé cho ghế 5 nhưng chưa commit, rồi B cũng chèn vé cho ghế 5, thì B **chờ** (database chưa biết A sẽ commit hay rollback). A commit thì B nhận lỗi `23505`; A rollback thì B chèn được. Mình đã chạy thử nhánh "A commit" và thấy đúng như vậy. Nghĩa là unique index cũng là một cơ chế khóa, chỉ là nó khóa trên **giá trị khóa của index** chứ không phải trên một dòng có sẵn.

### 6.4. Xử lý lỗi `23505` trong app

- Spring dịch lỗi này thành `DuplicateKeyException` (một loại `DataIntegrityViolationException`).
- Ở TicketHub, gặp nó khi xác nhận nghĩa là **có bug ở lớp trên** (lẽ ra `UPDATE ... WHERE status = 'HELD' AND hold_id = ?` đã chặn). Trả 409 cho khách, nhưng **ghi log mức ERROR** để bạn đi tìm bug. Ràng buộc đã cứu bạn, đừng im lặng bỏ qua.

### 6.5. Các lớp phòng thủ của TicketHub

| Lớp | Cơ chế | Bắt được |
|---|---|---|
| 1. Domain | `Seat.hold()` kiểm tra trạng thái (code M0) | Lỗi logic trong một request |
| 2. Câu lệnh | `UPDATE ... WHERE status = 'AVAILABLE'` + kiểm tra số dòng | Race giữa nhiều request, nhiều instance |
| 3. Ràng buộc | `CHECK (status IN ...)`, khóa ngoại, partial unique index | Mọi đường ghi, kể cả code sai và script chạy tay |
| 4. Test | M4: 100 luồng mua cùng ghế với PostgreSQL thật (Testcontainers) | Lỗi hồi quy khi ai đó sửa code |

---

## 7. Deadlock trong database

### 7.1. Tình huống

An giữ A1 rồi A2. Bình, trong cùng khoảnh khắc, giữ A2 rồi A1 (ví dụ frontend của Bình gửi danh sách ghế theo thứ tự khách bấm).

| Thời điểm | Phiên A (An) | Phiên B (Bình) |
|---|---|---|
| t1 | `BEGIN;` `UPDATE ... code = 'A1' AND status = 'AVAILABLE'` → `UPDATE 1` (khóa A1) | |
| t2 | | `BEGIN;` `UPDATE ... code = 'A2' AND status = 'AVAILABLE'` → `UPDATE 1` (khóa A2) |
| t3 | `UPDATE ... code = 'A2' ...` → chờ B | |
| t4 | | `UPDATE ... code = 'A1' ...` → chờ A. **Vòng tròn khép kín** |
| t5 (~1 giây sau) | | `ERROR: 40P01: deadlock detected` |
| t6 | hết chờ → `UPDATE 1`, `COMMIT` | `COMMIT;` → PostgreSQL trả **`ROLLBACK`** |

Thông báo lỗi thật:

```
ERROR:  40P01: deadlock detected
DETAIL:  Process 299 waits for ShareLock on transaction 827; blocked by process 298.
Process 298 waits for ShareLock on transaction 828; blocked by process 299.
HINT:  See server log for query details.
CONTEXT:  while updating tuple (0,1) in relation "seats"
```

Đọc `DETAIL`: mỗi tiến trình chờ `ShareLock` trên transaction của tiến trình kia, đúng cơ chế "chờ transaction" ở mục 3.4. Kết quả cuối: A1 và A2 đều thuộc An.

Ví dụ đời thường: hai xe đối đầu trên cây cầu một làn, mỗi xe đã lên được nửa cầu. Không xe nào lùi thì kẹt mãi.

### 7.2. PostgreSQL xử lý thế nào?

- Khi một phiên đã chờ khóa lâu hơn `deadlock_timeout` (mặc định **1 giây**), nó chạy thuật toán tìm vòng tròn chờ. Việc kiểm tra tốn công, nên PostgreSQL không kiểm tra ngay mỗi lần chờ mà đợi trước một khoảng.
- Tìm thấy vòng tròn thì **hủy một transaction** trong vòng (lỗi `40P01`). Transaction còn lại chạy tiếp.
- Transaction bị hủy rơi vào trạng thái "aborted": mọi câu lệnh sau đó đều bị từ chối (`current transaction is aborted, commands ignored until end of transaction block`), và `COMMIT` lúc này thực chất là `ROLLBACK`. Bạn thấy điều đó ở t6.

Nghĩa là database **không bao giờ kẹt mãi** vì deadlock, nhưng một khách sẽ nhận lỗi sau khoảng 1 giây chờ vô ích. Ở giờ mở bán, deadlock thường xuyên đồng nghĩa với nhiều khách nhận lỗi và nhiều kết nối bị chiếm.

### 7.3. Phòng: khóa theo thứ tự cố định

Nhớ lại 4 điều kiện Coffman ([G0.15](../gd0-nen-tang/15-concurrency.md)): độc quyền, giữ và chờ, không tước đoạt, **chờ vòng tròn**. Phá được một điều kiện là hết deadlock. Dễ phá nhất là chờ vòng tròn: **mọi transaction khóa theo cùng một thứ tự**. Nếu cả An và Bình đều khóa A1 trước A2, Bình sẽ chờ ngay ở A1 và không bao giờ giữ A2 trong lúc chờ.

Đây đúng là luật "khóa theo thứ tự cố định" của CONC-02 cách 2. Trong SQL:

```sql
SELECT id FROM seats WHERE event_id = 1 AND code = ANY (:codes) ORDER BY id FOR UPDATE;
```

**Cái bẫy về thứ tự:** thứ tự nào cũng được, miễn là **mọi nơi dùng cùng một thứ tự**. Cẩn thận với ba thứ tự "trông giống nhau" mà khác nhau:

| Thứ tự | A1, A2, A10 xếp thành | Ghi chú |
|---|---|---|
| `SeatCode` trong Java (hàng rồi số) | A1, A2, A10 | Thứ tự tự nhiên của record `SeatCode` |
| `ORDER BY code` trong SQL (chuỗi) | A1, **A10**, A2 | So chuỗi từng ký tự; chạy thử ra `A1, A10, A11, A12, A2, ...` |
| `ORDER BY id` | Theo thứ tự lúc tạo sơ đồ | Nếu id được cấp theo hàng rồi số thì trùng với `SeatCode` |

Nếu một đường code sắp xếp bằng `SeatCode` trong Java rồi `UPDATE` từng ghế, còn đường khác dùng `ORDER BY code FOR UPDATE`, hai đường **khóa theo hai thứ tự khác nhau** với những tập ghế như {A2, A10}. Deadlock quay lại. Chọn **một** quy ước (khuyên dùng `ORDER BY id`) và dùng ở mọi nơi.

### 7.4. Chữa: thử lại cả transaction

Dù phòng kỹ, deadlock vẫn có thể xảy ra (câu UPDATE nhiều dòng như mục 4.5, khóa ngoại, index...). Cách xử lý chuẩn: bắt lỗi `40P01` (và `40001` nếu dùng `REPEATABLE READ`/`SERIALIZABLE`), **thử lại toàn bộ transaction** từ đầu, có giới hạn số lần và có chờ ngẫu nhiên:

```java
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import javax.sql.DataSource;

/** Chạy một transaction; thử lại CẢ transaction khi PostgreSQL hủy nó vì deadlock hoặc xung đột. */
final class TxRetry {

  /** 40P01 = deadlock_detected, 40001 = serialization_failure. */
  private static final Set<String> RETRYABLE = Set.of("40P01", "40001");

  private static final int MAX_ATTEMPTS = 3;

  @FunctionalInterface
  interface SqlWork<T> {
    T run(Connection c) throws SQLException;
  }

  static <T> T inTransaction(DataSource ds, SqlWork<T> work) throws SQLException {
    for (int attempt = 1; ; attempt++) {
      try (Connection c = ds.getConnection()) {
        c.setAutoCommit(false);
        try {
          T result = work.run(c);
          c.commit();
          return result;
        } catch (SQLException e) {
          c.rollback();
          if (!RETRYABLE.contains(e.getSQLState()) || attempt == MAX_ATTEMPTS) {
            throw e;
          }
        }
      }
      backoff(attempt);
    }
  }

  /** Chờ 20–40 ms, 40–80 ms... có ngẫu nhiên (jitter) để hai bên không đụng nhau lần nữa. */
  private static void backoff(int attempt) {
    long base = 20L << (attempt - 1);
    try {
      Thread.sleep(base + ThreadLocalRandom.current().nextLong(base));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Bị ngắt khi đang chờ thử lại", e);
    }
  }

  private TxRetry() {}
}
```

(Đoạn này biên dịch được với JDK thuần. Trong Spring, bạn sẽ dùng `@Transactional` kết hợp một cơ chế retry thay vì tự viết, nhưng logic bên trong vẫn là thế này.)

Ba điểm hay sai:

- **Thử lại cả transaction, không phải câu lệnh lỗi.** Sau `40P01`, transaction đã bị hủy; mọi thứ nó làm trước đó cũng mất.
- **Phần việc trong `work` phải chạy lại được an toàn.** Không gửi email, không gọi thanh toán bên trong. Những việc đó làm sau khi commit, kèm idempotency key ([G4.12](12-idempotency-retry.md)).
- **Có giới hạn.** Thử lại vô hạn khi database đang quá tải là tự tấn công chính mình ([G9.04](../gd9-system-design/04-rate-limiting-resilience.md)).

---

## 8. Không muốn chờ: `NOWAIT`, `lock_timeout`, `SKIP LOCKED`

Mặc định, gặp dòng bị khóa thì chờ, chờ bao lâu cũng được. Có ba cách thay đổi điều đó.

### 8.1. `NOWAIT`: báo lỗi ngay

```sql
SELECT code FROM seats WHERE event_id = 1 AND code = 'B1' FOR UPDATE NOWAIT;
-- ERROR:  55P03: could not obtain lock on row in relation "seats"
```

Dùng khi bạn muốn trả lời người dùng **ngay**: "ghế đang có người thao tác, thử ghế khác". Lỗi `55P03` (`lock_not_available`) dịch thành 409.

### 8.2. `lock_timeout`: chờ có giới hạn

```sql
BEGIN;
SET LOCAL lock_timeout = '500ms';          -- chỉ áp dụng trong transaction này
SELECT code FROM seats WHERE event_id = 1 AND code = 'B2' FOR UPDATE;
-- (sau 0,5 giây) ERROR:  55P03: canceling statement due to lock timeout
```

Mềm hơn `NOWAIT`: chấp nhận chờ một chút. Có thể đặt cho cả kết nối (trong cấu hình pool) để không request nào treo vô thời hạn. Đừng nhầm với hai cấu hình khác:

| Cấu hình | Giới hạn cái gì |
|---|---|
| `lock_timeout` | Thời gian **chờ khóa** của một câu lệnh |
| `statement_timeout` | Tổng thời gian chạy của một câu lệnh (cả chờ khóa lẫn tính toán) |
| `idle_in_transaction_session_timeout` | Thời gian một phiên được phép **mở transaction mà không làm gì** (ví dụ app quên commit). Hết giờ thì phiên bị đóng, khóa được nhả |

### 8.3. `SKIP LOCKED`: bỏ qua dòng đang bị khóa

Tính năng "Cho tôi 4 ghế bất kỳ ở hàng B". Nếu 100 người cùng bấm và ai cũng `FOR UPDATE` các ghế B đầu tiên, tất cả xếp hàng chờ **cùng 4 ghế**, rồi gần hết thua. Với `SKIP LOCKED`, mỗi người lấy được 4 ghế **khác nhau**:

```sql
-- Phiên A đang khóa B1, B2. Phiên B chạy:
SELECT code FROM seats
 WHERE event_id = 1 AND code LIKE 'B%' AND status = 'AVAILABLE'
 ORDER BY id
 LIMIT 4
 FOR UPDATE SKIP LOCKED;
```
```
 code
------
 B3
 B4
 B5
 B6
```

Hai chỗ dùng chuẩn của `SKIP LOCKED`:

1. **Phân phối tài nguyên "bất kỳ"**: ghế bất kỳ trong khu, mã giảm giá bất kỳ trong kho.
2. **Hàng đợi job trong database**: nhiều worker cùng chạy `SELECT ... FROM jobs WHERE status = 'PENDING' ORDER BY id LIMIT 10 FOR UPDATE SKIP LOCKED`, không ai lấy trùng job, không ai chờ ai. Bạn sẽ gặp lại ở Transactional Outbox ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)) và background job ([G4.11](11-message-queue.md)).

**Không** dùng `SKIP LOCKED` để trả lời câu hỏi "ghế A1 có trống không?": dòng A1 đang bị khóa sẽ bị bỏ qua, và bạn kết luận sai là "không tìm thấy". Tài liệu PostgreSQL nói rõ `SKIP LOCKED` cho một cái nhìn **không nhất quán** về dữ liệu, chỉ hợp với kiểu "lấy bất kỳ cái nào còn rảnh".

---

## 9. Advisory lock: khóa theo một con số do app quy ước

Đôi khi thứ bạn muốn khóa **không phải một dòng**: "chỉ một tiến trình được chạy job nhả ghế hết hạn của sự kiện 1 tại một thời điểm", hay "khóa cả sự kiện khi ban tổ chức đổi sơ đồ". PostgreSQL có **advisory lock** (khóa tư vấn): khóa trên một số `bigint` bất kỳ. Database không gắn nó với dòng nào, chỉ đảm bảo hai người không cùng giữ một số.

```sql
BEGIN;
SELECT pg_advisory_xact_lock(1);          -- 1 = event_id; chờ nếu ai đó đang giữ
-- ... làm việc với sự kiện 1 ...
COMMIT;                                    -- tự nhả

-- Phiên khác, không muốn chờ:
SELECT pg_try_advisory_xact_lock(1);       -- f nếu đang bị giữ, t nếu lấy được
```

Đây là bản database của **CONC-02 cách 1** (một mutex cho cả sự kiện).

Chú ý:

- Có hai loại: **theo transaction** (`pg_advisory_xact_lock`, tự nhả khi commit/rollback) và **theo phiên** (`pg_advisory_lock`, giữ đến khi gọi `pg_advisory_unlock` hoặc đóng kết nối). Với connection pool, kết nối không bao giờ thật sự đóng, nên khóa theo phiên mà quên unlock sẽ **rò** sang request khác dùng lại kết nối đó. Ưu tiên loại theo transaction.
- Không gian số là chung cho cả database. Nếu `1` vừa là "event 1" vừa là "job 1" thì hai thứ khóa lẫn nhau. Dùng dạng hai tham số `pg_advisory_xact_lock(int, int)`, ví dụ `(loại, id)`, để tách không gian.

### Còn Redis thì sao?

Khi trạng thái giữ ghế chuyển sang Redis (roadmap M3, chi tiết ở [G4.10](10-caching-redis.md)), "cập nhật có điều kiện" có bản tương đương là `SET hold:1:A1 h-an NX EX 600`: chỉ đặt key **nếu chưa tồn tại** (`NX`), tự hết hạn sau 600 giây (`EX`). Còn **khóa phân tán** tổng quát bằng Redis (để bảo vệ một đoạn code chạy trên nhiều máy) khó làm đúng hơn nhiều so với vẻ ngoài: khóa hết hạn khi tiến trình đang chạy dở, tiến trình bị dừng lâu vì GC, mất mạng... ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)). Nếu dữ liệu cần bảo vệ nằm trong PostgreSQL, hãy khóa trong PostgreSQL.

---

## 10. Chọn cách nào?

### 10.1. Bảng so sánh

| | Ngây thơ | `FOR UPDATE` | `UPDATE ... WHERE status` | `version` | Unique index |
|---|---|---|---|---|---|
| Đúng khi nhiều instance? | ❌ | ✅ | ✅ | ✅ | ✅ (cho đúng luật nó mô tả) |
| Người đến sau | Ghi đè người trước | Chờ, rồi thấy dữ liệu mới | Chờ (nếu trùng lúc), rồi `UPDATE 0` | `UPDATE 0`, thường không chờ | Chờ (nếu trùng lúc), rồi lỗi `23505` |
| Số vòng gọi DB | 2 | 2+ | **1** | 2 | Đi kèm INSERT |
| Giữ khóa giữa đọc và ghi | Không | **Có** | Không có "giữa" | Không | Không |
| Deadlock | Có thể | Có thể, nếu sai thứ tự | Hiếm, có thể với nhiều dòng | Không giữa đọc và ghi | Có thể, hiếm |
| Hợp với | Không gì cả | Logic kiểm tra phức tạp, phải đọc trước rồi mới quyết | Chuyển trạng thái đơn giản: giữ ghế, xác nhận | Người dùng sửa form, "thời gian suy nghĩ" dài | Luật bất biến của dữ liệu |
| Ở TicketHub | | Phương án dự phòng | **Giữ ghế, xác nhận** | Sửa sự kiện, sửa giá | Một vé VALID mỗi ghế |

### 10.2. Cây quyết định nhanh

```
Thao tác là "đổi trạng thái nếu đang ở trạng thái X"?
 ├─ Có → UPDATE ... WHERE status = X, kiểm tra số dòng.
 └─ Không. Quyết định cần đọc dữ liệu rồi xử lý trong app trước.
      ├─ Giữa đọc và ghi có người dùng suy nghĩ / nhiều request HTTP?
      │     └─ Có → optimistic (version, ETag/If-Match).
      └─ Tất cả trong một request, ngắn → FOR UPDATE (theo thứ tự cố định).
Cần "lấy bất kỳ cái nào còn rảnh"? → FOR UPDATE SKIP LOCKED.
Có luật "không bao giờ được trùng"? → thêm unique (partial) index, BẤT KỂ đã chọn gì ở trên.
```

---

## 11. Từ CONC (bộ nhớ) sang M3 (database)

| M0: trong một JVM | M3: nhiều instance, một PostgreSQL | Cùng ý tưởng |
|---|---|---|
| CONC-01: `if (seat.isAvailable()) seat.hold();` không khóa | `SELECT` rồi `UPDATE` không điều kiện | Check-then-act có khe hở |
| CONC-02 cách 1: một `ReentrantLock` cho cả sự kiện | `pg_advisory_xact_lock(event_id)` | Khóa thô |
| CONC-02 cách 2: lock theo từng ghế, khóa theo thứ tự cố định | `SELECT ... ORDER BY id FOR UPDATE` | Khóa mịn, chống deadlock bằng thứ tự |
| `tryLock()` | `FOR UPDATE NOWAIT`, `pg_try_advisory_xact_lock` | Không chờ |
| `tryLock(500, MILLISECONDS)` | `SET LOCAL lock_timeout = '500ms'` | Chờ có giới hạn |
| CONC-03: `AtomicReference.compareAndSet(expected, new)` | `UPDATE ... WHERE status = 'AVAILABLE'` hoặc `WHERE version = ?` | Compare-and-swap |
| Deadlock thì các thread treo mãi; JVM không tự gỡ | PostgreSQL tự phát hiện sau `deadlock_timeout`, hủy một bên (`40P01`) | Phải thiết kế để tránh; với DB thì thêm retry |
| Test 100 thread, `CountDownLatch` | Test 100 luồng với PostgreSQL thật (M4, Testcontainers) | Tái hiện race có chủ đích |

Cái mới hoàn toàn ở M3, M0 không có: **ràng buộc database** (mục 6). Bộ nhớ Java không có thứ gì "tự kiểm tra mọi lần ghi, bất kể code nào ghi".

---

## 12. Với JPA/Spring Data (M3)

Ở M3, TicketHub dùng Spring Boot ([G4.03](03-spring-boot.md)). Các cơ chế trên đều có cách viết tương ứng. Các đoạn dưới đây đã biên dịch thử với `jakarta.persistence-api` 3.2 và `spring-data-jpa` 3.5; chúng là trích đoạn, cần một project Spring Boot để chạy.

### 12.1. Optimistic: `@Version`

```java
@Entity
@Table(name = "seats")
public class SeatEntity {
  public enum Status { AVAILABLE, HELD, BOOKED }

  @Id private Long id;

  @Column(name = "event_id", nullable = false)
  private long eventId;

  @Column(nullable = false, length = 3)
  private String code;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private Status status;

  @Column(name = "hold_id")
  private String holdId;

  @Version private int version; // Hibernate tự thêm "AND version = ?" và tự tăng khi UPDATE
}
```

Khi bạn sửa một entity đã tải lên rồi transaction commit, Hibernate sinh ra đại loại `update seats set ..., version = ? where id = ? and version = ?`. Nếu số dòng là 0, nó ném `OptimisticLockException` của JPA; Spring dịch thành `ObjectOptimisticLockingFailureException`. Đây chính là mục 5, chỉ là Hibernate viết SQL hộ bạn.

### 12.2. Pessimistic và cập nhật có điều kiện trong repository

```java
public interface SeatJpaRepository extends JpaRepository<SeatEntity, Long> {

  /** Pessimistic: Hibernate sinh SELECT ... FOR UPDATE (hoặc biến thể tương đương). */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from SeatEntity s where s.eventId = :eventId and s.code in :codes order by s.id")
  List<SeatEntity> lockSeats(@Param("eventId") long eventId, @Param("codes") Collection<String> codes);

  /** Cập nhật có điều kiện: trả về số dòng bị ảnh hưởng. Bulk update bỏ qua @Version nên tự tăng. */
  @Modifying
  @Query("""
      update SeatEntity s
         set s.status = :held, s.holdId = :holdId, s.version = s.version + 1
       where s.eventId = :eventId and s.code in :codes and s.status = :available""")
  int holdIfAvailable(
      @Param("eventId") long eventId,
      @Param("codes") Collection<String> codes,
      @Param("holdId") String holdId,
      @Param("held") SeatEntity.Status held,
      @Param("available") SeatEntity.Status available);
}
```

Những điều cần biết khi dùng:

- Cả hai method phải chạy **bên trong transaction** (`@Transactional` ở tầng service). Gọi method `@Modifying` ngoài transaction sẽ lỗi; gọi `@Lock` ngoài transaction thì khóa vô nghĩa (luật 1, mục 3.3).
- **Câu `update` hàng loạt bằng JPQL bỏ qua cơ chế `@Version`**: Hibernate không tự kiểm tra hay tăng version cho nó. Vì vậy method trên tự viết `s.version = s.version + 1`.
- Câu `update` hàng loạt cũng **không cập nhật các entity đang nằm trong persistence context** (bộ nhớ đệm entity của transaction). Nếu ngay sau đó bạn đọc lại một `SeatEntity` đã tải trước, bạn thấy dữ liệu cũ. Dùng `@Modifying(clearAutomatically = true)` hoặc đừng trộn hai kiểu trong một transaction.
- Câu SQL chính xác mà `PESSIMISTIC_WRITE` sinh ra phụ thuộc phiên bản Hibernate và dialect. **Bật log SQL** (`spring.jpa.show-sql=true` hoặc logger `org.hibernate.SQL`) và đọc tận mắt, đừng đoán.
- Muốn `NOWAIT`/`SKIP LOCKED` rõ ràng, nhiều team viết thẳng native query (`@Query(value = "... FOR UPDATE SKIP LOCKED", nativeQuery = true)`): câu SQL hiện ngay trong code, dễ review.

---

## 13. Luyện tập

Tất cả bài tập chạy với PostgreSQL trong Docker. Không cần project Spring, không sửa gì trong repo TicketHub; viết file nháp ra một thư mục riêng.

### 13.0. Chuẩn bị

```bash
docker run -d --name th-pg -e POSTGRES_PASSWORD=x -e POSTGRES_DB=tickethub -p 5432:5432 postgres:16
# Mở HAI terminal, mỗi terminal một phiên:
docker exec -it th-pg psql -U postgres -d tickethub
```

(Nếu máy bạn đã có PostgreSQL chiếm cổng 5432, đổi thành `-p 55432:5432` và sửa cổng trong code Java tương ứng.)

Trong một phiên, tạo dữ liệu:

```sql
CREATE TABLE events (
  id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name      TEXT NOT NULL,
  starts_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE seats (
  id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id        BIGINT NOT NULL REFERENCES events (id),
  code            VARCHAR(3) NOT NULL,
  status          VARCHAR(10) NOT NULL DEFAULT 'AVAILABLE'
                  CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
  hold_id         TEXT,
  hold_expires_at TIMESTAMPTZ,
  version         INT NOT NULL DEFAULT 0,
  UNIQUE (event_id, code)
);
INSERT INTO events (name, starts_at) VALUES ('Rock Night', '2027-03-01 20:00+07');
INSERT INTO seats (event_id, code)
SELECT 1, r || n FROM unnest(ARRAY['A', 'B']) AS r, generate_series(1, 12) AS n ORDER BY r, n;
```

Hàng A có id 1–12 (A1..A12), hàng B có id 13–24. Muốn làm lại từ đầu giữa các bài: `UPDATE seats SET status = 'AVAILABLE', hold_id = NULL, hold_expires_at = NULL, version = 0;`

**Mẹo:** gõ lệnh theo đúng thứ tự cột "Thời điểm" trong các bảng timeline, chuyển qua lại giữa hai terminal. Phiên nào "đứng chờ" thì sẽ không trả lại dấu nhắc lệnh.

### 13.1. Các bài

| Bài | Việc | Kết quả mong đợi để tự đối chiếu |
|---|---|---|
| 1 | Tái hiện timeline mục 2.2 (cách ngây thơ) | Cả hai phiên đều `UPDATE 1`; cuối cùng `hold_id = 'h-binh'` |
| 2 | Tái hiện mục 4.2 (có `AND status = 'AVAILABLE'`). Lúc phiên B đang chờ, mở **terminal thứ ba** chạy truy vấn `pg_locks` ở mục 3.4 | Phiên B ra `UPDATE 0`. Terminal ba thấy một dòng `transactionid ... ShareLock ... f` |
| 3 | Tạo deadlock như mục 7.1, rồi sửa: cả hai phiên khóa bằng `SELECT ... WHERE code IN ('A1','A2') ORDER BY id FOR UPDATE` trước khi UPDATE | Lần đầu: một phiên nhận `40P01`. Lần sau: phiên B chờ ngay ở câu SELECT, không có deadlock |
| 4 | Phiên A khóa B1, B2 (`FOR UPDATE`, chưa commit). Phiên B viết câu lấy **4 ghế trống bất kỳ ở hàng B** mà không chờ | Phiên B nhận B3, B4, B5, B6 ngay lập tức |
| 5 | Chạy chương trình Java 50 khách (dưới đây), rồi tự viết thêm 3 chiến lược `forUpdate`, `conditional`, `optimistic` | `naive` thường > 1; ba cách còn lại luôn đúng 1 |
| 6 | Viết hàm Java giữ **nhiều ghế, tất cả hoặc không**, coi lượt giữ đã hết hạn là trống (mục 4.6) | Xem bảng kiểm tra bên dưới |
| 7 | Câu hỏi thiết kế (trả lời bằng chữ) | Xem đề bên dưới |

**Bài 5, chương trình 50 khách.** Lưu thành `DoubleBookingDemo.java` ở thư mục nháp. Cần driver JDBC PostgreSQL (tải `postgresql-42.x.jar` từ Maven Central, hoặc lấy trong `~/.m2/repository/org/postgresql/postgresql/` nếu đã có).

```java
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** 50 khách cùng giữ ghế A1 của sự kiện 1, đếm xem bao nhiêu người "thành công". */
public class DoubleBookingDemo {

  static final String URL = "jdbc:postgresql://localhost:5432/tickethub";
  static final int CUSTOMERS = 50; // < max_connections = 100 mặc định của PostgreSQL

  interface Strategy {
    boolean hold(Connection c, String holdId) throws SQLException;
  }

  /** Ngây thơ: SELECT kiểm tra, rồi UPDATE theo mã ghế. */
  static boolean naive(Connection c, String holdId) throws SQLException {
    String status;
    try (var ps = c.prepareStatement(
        "SELECT status FROM seats WHERE event_id = 1 AND code = 'A1'")) {
      var rs = ps.executeQuery();
      rs.next();
      status = rs.getString(1);
    }
    if (!status.equals("AVAILABLE")) {
      return false;
    }
    try (var ps = c.prepareStatement(
        "UPDATE seats SET status = 'HELD', hold_id = ? WHERE event_id = 1 AND code = 'A1'")) {
      ps.setString(1, holdId);
      ps.executeUpdate();
    }
    return true;
  }

  // Bài tập: viết forUpdate, conditional, optimistic theo mục 3, 4, 5.

  static void run(String name, Strategy strategy) throws Exception {
    try (var c = DriverManager.getConnection(URL, "postgres", "x");
        var st = c.createStatement()) {
      st.executeUpdate("UPDATE seats SET status = 'AVAILABLE', hold_id = NULL, version = 0");
    }
    var winners = new AtomicInteger();
    var start = new CountDownLatch(1);
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < CUSTOMERS; i++) {
        String holdId = "h-" + i;
        pool.submit(() -> {
          try (var c = DriverManager.getConnection(URL, "postgres", "x")) {
            c.setAutoCommit(false); // tự quản lý transaction
            start.await();
            boolean ok = strategy.hold(c, holdId);
            c.commit();
            if (ok) {
              winners.incrementAndGet();
            }
          } catch (Exception e) {
            System.out.println(name + ": " + e.getMessage());
          }
          return null;
        });
      }
      Thread.sleep(2000); // chờ mọi kết nối mở xong rồi mới "bắn súng xuất phát"
      start.countDown();
    }
    System.out.printf("%-12s -> %d người nghĩ mình đã giữ được A1%n", name, winners.get());
  }

  public static void main(String[] args) throws Exception {
    for (int round = 1; round <= 3; round++) {
      run("naive", DoubleBookingDemo::naive);
      // run("forUpdate", DoubleBookingDemo::forUpdate); ...
    }
  }
}
```

Chạy: `java -cp postgresql-42.7.x.jar DoubleBookingDemo.java` (thay `x` bằng bản bạn có).

> Nếu gặp lỗi `FATAL: invalid value for parameter "TimeZone": "Asia/Saigon"`: JVM gửi múi giờ mặc định của máy (tên cũ `Asia/Saigon`) cho server, và dữ liệu múi giờ trong image PostgreSQL không còn nhận tên đó. Thêm `-Duser.timezone=Asia/Ho_Chi_Minh` vào lệnh `java`. Mình đã gặp đúng lỗi này khi chạy thử trên Windows.

**Bài 6, bảng kiểm tra.** Hàm `holdAll(Connection c, long eventId, List<String> codes, String holdId, Instant now, Duration ttl)` trả `true`/`false`. Dùng `T0 = 2027-03-01T13:00:00Z`, TTL 10 phút, bắt đầu từ trạng thái sạch:

| Lần gọi | Kết quả |
|---|---|
| `holdAll(c, 1, [A1, A2], "h-an", T0, ttl)` | `true` |
| `holdAll(c, 1, [A2, A3], "h-binh", T0, ttl)` | `false`, và **A3 vẫn AVAILABLE** (đã rollback) |
| `holdAll(c, 1, [A3], "h-binh", T0, ttl)` | `true` |
| `holdAll(c, 1, [A1, A2], "h-chi", T0 + 10 phút, ttl)` | `true` (lượt giữ của An vừa đúng hết hạn) |
| Cuối cùng | A1, A2: HELD bởi `h-chi`, hết hạn 13:20 UTC; A3: HELD bởi `h-binh`, hết hạn 13:10 UTC |

**Bài 7, câu hỏi thiết kế.**

1. Hai ban tổ chức cùng sửa giá khu VIP của Rock Night. Dùng optimistic hay pessimistic? Mô tả luồng xử lý khi xung đột, đến tận HTTP status.
2. Vì sao `ReentrantLock` của CONC-02 không còn bảo vệ được khi chạy 3 instance sau load balancer? Nếu chỉ chạy **1** instance thì nó có đủ không?
3. Một đồng nghiệp đề xuất: "Cứ để `SERIALIZABLE` cho mọi transaction, khỏi nghĩ đến khóa." Bạn trả lời thế nào?

### 13.2. Quy tắc tự học

- Mắc kẹt quá 20 phút thì mở **gợi ý**. Vẫn kẹt thì mới mở **lời giải**.
- Bài 1–4 không có "lời giải" theo nghĩa code: kết quả của bạn phải khớp bảng. Không khớp thì kiểm tra lại: bạn có quên `BEGIN;` ở một phiên không? (Không có `BEGIN`, mỗi câu tự commit ngay và khóa được nhả ngay.)

<details>
<summary>💡 Gợi ý</summary>

- **Bài 3:** đừng quên `COMMIT;` ở phiên còn sống sau khi phiên kia nhận `40P01`. Nếu quên, mọi bài sau sẽ "đứng chờ" vì dòng vẫn bị khóa.
- **Bài 4:** cần ba thứ ở cuối câu: `ORDER BY`, `LIMIT 4`, `FOR UPDATE SKIP LOCKED`.
- **Bài 5:** `forUpdate` giống hệt `naive`, chỉ thêm `FOR UPDATE` vào câu SELECT. `conditional` không cần SELECT. `optimistic` đọc thêm cột `version`.
- **Bài 6:** truyền danh sách mã ghế bằng `c.createArrayOf("text", codes.toArray())` và `= ANY (?)`. Truyền thời gian bằng `OffsetDateTime`, không dùng `now()` của database.

</details>

<details>
<summary>🔑 Lời giải Bài 4 và Bài 5</summary>

**Bài 4:**

```sql
SELECT id, code FROM seats
 WHERE event_id = 1 AND code LIKE 'B%' AND status = 'AVAILABLE'
 ORDER BY id
 LIMIT 4
 FOR UPDATE SKIP LOCKED;
```

Sau đó `UPDATE` 4 dòng đó sang HELD trong cùng transaction. Nếu nhận được ít hơn 4 dòng (hàng B sắp hết), `ROLLBACK` và báo khách. Lưu ý `ORDER BY id` chứ không phải `ORDER BY code`, để "ghế bất kỳ" vẫn ra theo thứ tự chỗ ngồi B1, B2, ..., B10 thay vì B1, B10, B11...

**Bài 5:**

```java
/** Pessimistic: SELECT ... FOR UPDATE rồi mới kiểm tra. */
static boolean forUpdate(Connection c, String holdId) throws SQLException {
  String status;
  try (var ps = c.prepareStatement(
      "SELECT status FROM seats WHERE event_id = 1 AND code = 'A1' FOR UPDATE")) {
    var rs = ps.executeQuery();
    rs.next();
    status = rs.getString(1);
  }
  if (!status.equals("AVAILABLE")) {
    return false;
  }
  try (var ps = c.prepareStatement(
      "UPDATE seats SET status = 'HELD', hold_id = ? WHERE event_id = 1 AND code = 'A1'")) {
    ps.setString(1, holdId);
    ps.executeUpdate();
  }
  return true;
}

/** Cập nhật có điều kiện: kiểm tra và ghi trong MỘT câu lệnh. */
static boolean conditional(Connection c, String holdId) throws SQLException {
  try (var ps = c.prepareStatement(
      "UPDATE seats SET status = 'HELD', hold_id = ?"
          + " WHERE event_id = 1 AND code = 'A1' AND status = 'AVAILABLE'")) {
    ps.setString(1, holdId);
    return ps.executeUpdate() == 1; // 0 dòng = người khác đã giữ
  }
}

/** Optimistic: đọc version, ghi kèm điều kiện version chưa đổi. */
static boolean optimistic(Connection c, String holdId) throws SQLException {
  String status;
  int version;
  try (var ps = c.prepareStatement(
      "SELECT status, version FROM seats WHERE event_id = 1 AND code = 'A1'")) {
    var rs = ps.executeQuery();
    rs.next();
    status = rs.getString(1);
    version = rs.getInt(2);
  }
  if (!status.equals("AVAILABLE")) {
    return false;
  }
  try (var ps = c.prepareStatement(
      "UPDATE seats SET status = 'HELD', hold_id = ?, version = version + 1"
          + " WHERE event_id = 1 AND code = 'A1' AND version = ?")) {
    ps.setString(1, holdId);
    ps.setInt(2, version);
    return ps.executeUpdate() == 1;
  }
}
```

Kết quả khi mình chạy 3 vòng (PostgreSQL 16 trong Docker, Windows): `naive` ra 50, 50, 37; ba cách còn lại luôn ra 1. Máy bạn có thể ra số khác cho `naive`. Nếu `naive` ra 1 nhiều lần liền, kiểm tra xem bạn có quên `setAutoCommit(false)` hay `CountDownLatch` không: không có "súng xuất phát", các thread chạy lệch nhau và race khó lộ ra hơn.

Để ý `optimistic` thua theo hai cách: hoặc ngay ở SELECT đã thấy HELD (đến muộn hẳn), hoặc ở UPDATE ra 0 dòng (đến gần như cùng lúc). Cả hai đều đúng.

</details>

<details>
<summary>🔑 Lời giải Bài 6</summary>

```java
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

final class SeatHoldSql {

  /** Giữ tất cả hoặc không: mọi ghế phải trống (hoặc lượt giữ cũ đã hết hạn). */
  static boolean holdAll(Connection c, long eventId, List<String> codes, String holdId,
      Instant now, Duration ttl) throws SQLException {
    String sql = """
        UPDATE seats
           SET status = 'HELD', hold_id = ?, hold_expires_at = ?
         WHERE event_id = ?
           AND code = ANY (?)
           AND (status = 'AVAILABLE'
                OR (status = 'HELD' AND hold_expires_at <= ?))""";
    try (var ps = c.prepareStatement(sql)) {
      ps.setString(1, holdId);
      ps.setObject(2, OffsetDateTime.ofInstant(now.plus(ttl), ZoneOffset.UTC));
      ps.setLong(3, eventId);
      ps.setArray(4, c.createArrayOf("text", codes.toArray()));
      ps.setObject(5, OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
      int updated = ps.executeUpdate();
      if (updated != codes.size()) {
        c.rollback(); // một ghế không trống: trả lại cả những ghế vừa đổi
        return false;
      }
      c.commit();
      return true;
    }
  }

  private SeatHoldSql() {}
}
```

Gọi với một `Connection` đã `setAutoCommit(false)`. Mình đã chạy đúng bảng kiểm tra ở trên với đoạn code này và ra đúng kết quả.

Ba điểm đáng nói:

- `updated != codes.size()` chỉ đúng nếu danh sách `codes` **không có phần tử trùng**. Khách gửi `[A1, A1]` thì `UPDATE` chỉ đổi 1 dòng, so với 2, bị báo "không trống" oan. Hãy khử trùng (đưa vào `Set<SeatCode>`) trước khi gọi, như `Hold` ở SEAT-03 dùng `Set.copyOf`.
- Mã ghế không tồn tại cũng làm `updated` nhỏ hơn. Muốn phân biệt "ghế không tồn tại" (`SeatNotFoundException`) với "ghế không trống", sau khi `ROLLBACK` hãy chạy thêm một `SELECT` để biết lý do. Đường thất bại được phép chậm hơn đường thành công.
- Ở bản đầy đủ có bảng `holds`, việc "chiếm" ghế của một lượt giữ hết hạn còn phải đánh dấu lượt giữ cũ là `EXPIRED`, trong cùng transaction.

</details>

<details>
<summary>🔑 Đáp án Bài 7</summary>

1. **Optimistic.** Xung đột hiếm (vài người trong ban tổ chức), và giữa lúc mở form và bấm lưu có thời gian suy nghĩ của con người, không giữ khóa được. Luồng: `GET /events/1` trả `ETag: "7"`; client gửi `PUT` kèm `If-Match: "7"`; server chạy `UPDATE ... WHERE id = 1 AND version = 7`. Người thứ hai nhận `412 Precondition Failed`, UI hiện "giá đã bị người khác sửa thành X" và tải lại dữ liệu mới để người đó quyết định có sửa tiếp không.
2. Mỗi instance là một process riêng, có vùng nhớ riêng, nên có `ReentrantLock` riêng. Hai request vào hai instance khác nhau không chặn nhau. Với **1** instance, lock trong JVM đủ **cho các đường ghi đi qua app đó**, nhưng vẫn không chặn được script chạy tay, job khác, hay lúc deploy có hai phiên bản app chạy chồng nhau (rolling deploy). Và bạn không thể scale ngang mà không viết lại. Đó là lý do khóa phải nằm ở nơi dữ liệu nằm.
3. `SERIALIZABLE` của PostgreSQL (Serializable Snapshot Isolation) **có** chống được các race kiểu này, nhưng bằng cách **hủy** transaction xung đột với lỗi `40001`. Nghĩa là: (a) mọi chỗ gọi DB phải có retry, (b) khi tranh chấp cao như giờ mở bán, số transaction bị hủy và phải chạy lại tăng mạnh, (c) database tốn thêm công theo dõi các phụ thuộc đọc–ghi. Nó là một công cụ hợp lệ, không phải "khỏi nghĩ". Với chuyển trạng thái đơn giản như giữ ghế, một câu `UPDATE ... WHERE status = 'AVAILABLE'` ở `READ COMMITTED` rẻ hơn và dễ hiểu hơn. Xem thêm [G4.06](06-transaction.md).

</details>

---

## 14. Áp dụng vào TicketHub (M3)

M3 trong [roadmap](../../SWE-Roadmap.md): "REST API; giữ ghế 10 phút bằng Redis TTL; chống bán trùng bằng locking". Phần này **không đưa code hoàn chỉnh**; đi qua các quyết định thiết kế, bạn tự code khi tới M3.

### 14.1. Quyết định 1: trạng thái giữ ghế nằm ở đâu?

| Phương án | Ưu | Nhược |
|---|---|---|
| **PostgreSQL** (`seats.status`, `hold_id`, `hold_expires_at`) | Một nguồn sự thật; giữ và xác nhận trong cùng database; dễ test | Mỗi lượt giữ là một lần ghi DB; hết hạn phải xử lý "khi truy cập" (mục 4.6) hoặc bằng job |
| **Redis** (`SET hold:{event}:{seat} {holdId} NX EX 600`) | TTL tự hết hạn; rất nhanh; giảm tải ghi cho PostgreSQL lúc flash sale | Hai nơi lưu trạng thái, phải tính đến chuyện lệch nhau; Redis không phải nơi lưu dữ liệu tiền bạc ([G4.09](09-nosql.md)) |

Roadmap chọn Redis cho lượt giữ ở M3 để học TTL ([G4.10](10-caching-redis.md)). Dù chọn bên nào, **bước xác nhận (tạo booking và vé) luôn diễn ra trong PostgreSQL** và cần đúng các kỹ thuật của bài này. Nếu bạn làm bản PostgreSQL trước rồi mới chuyển lượt giữ sang Redis, bạn sẽ thấy rõ cái gì thay đổi và cái gì giữ nguyên.

### 14.2. Quyết định 2: cơ chế cho giữ ghế và xác nhận

- **Giữ ghế:** `UPDATE ... WHERE status = 'AVAILABLE' (hoặc lượt giữ cũ đã hết hạn)`, kiểm tra số dòng bằng số ghế (mục 4.5, 4.6). Thua thì 409, không retry.
- **Xác nhận:** trong **một** transaction:
  1. `UPDATE seats SET status = 'BOOKED' WHERE id = ANY (:seatIds) AND status = 'HELD' AND hold_id = :holdId AND hold_expires_at > :now` → số dòng phải bằng số ghế, nếu không thì `HoldExpiredException` hoặc lỗi trạng thái.
  2. `INSERT` booking và các vé.
  3. `COMMIT`.

  Để ý điều kiện `hold_expires_at > :now` là phủ định chính xác của "hết hạn" (`<=`) ở mục 4.6. Một định nghĩa duy nhất, như SEAT-03 dạy.
- **Sửa sự kiện (ban tổ chức):** optimistic với `version`, đưa ra API bằng `ETag`/`If-Match`.
- **Phương án dự phòng:** `SELECT ... ORDER BY id FOR UPDATE`, nếu sau này luật giữ ghế phức tạp đến mức không viết gọn trong WHERE được (ví dụ "không được để trống một ghế lẻ kẹp giữa hai ghế đã bán").

### 14.3. Quyết định 3: thứ tự khóa

`ORDER BY id` ở mọi nơi cần khóa nhiều ghế. Ghi quy ước này vào ADR, kèm ví dụ `A10` đứng trước `A2` khi sắp theo chuỗi (mục 7.3), để người sau không "sửa cho đẹp" thành `ORDER BY code`.

### 14.4. Quyết định 4: ánh xạ lỗi database sang HTTP

| Tình huống | Dấu hiệu | Domain | HTTP |
|---|---|---|---|
| Ghế không còn trống | `UPDATE` trả ít dòng hơn số ghế | `SeatNotAvailableException` | 409 |
| Lượt giữ đã hết hạn khi xác nhận | `UPDATE ... hold_expires_at > :now` trả thiếu dòng | `HoldExpiredException` | 409 (hoặc 410, tùy quy ước API) |
| Vé trùng (bug ở lớp trên) | SQLSTATE `23505` | log ERROR | 409 |
| Deadlock / serialization | SQLSTATE `40P01`, `40001` | thử lại tối đa 3 lần (mục 7.4) | 503 nếu vẫn lỗi |
| Hết `lock_timeout` / `NOWAIT` | SQLSTATE `55P03` | | 409 hoặc 503 |
| Sửa sự kiện bị xung đột | `UPDATE ... version = ?` trả 0 dòng | | 412 |

### 14.5. Quyết định 5: test (M4, Testcontainers)

| # | Given | When | Then |
|---|---|---|---|
| 1 | A1 trống | 100 luồng cùng giữ A1 (latch xuất phát chung) | Đúng 1 thành công, 99 nhận `SeatNotAvailable`; DB có đúng một `hold_id` cho A1 |
| 2 | A1 trống, A2 đã bị giữ | Giữ [A1, A2] | Thất bại, **A1 vẫn AVAILABLE** (tất cả hoặc không) |
| 3 | An giữ A1 lúc T0, TTL 10 phút | Bình giữ A1 lúc T0 + 10 phút | Thành công (biên: đúng lúc hết hạn là hết hạn) |
| 4 | An giữ A1 lúc T0 | An xác nhận lúc T0 + 10 phút | `HoldExpiredException` |
| 5 | 50 luồng giữ [A1, A2], 50 luồng giữ [A2, A1] | Chạy đồng thời | Không luồng nào treo; đúng 1 thành công; mọi deadlock (nếu có) được retry và kết thúc |
| 6 | Vé VALID cho ghế 5 đã có | `INSERT` vé VALID thứ hai cho ghế 5 bằng SQL trực tiếp | Lỗi `23505` (ràng buộc hoạt động kể cả khi bỏ qua app) |
| 7 | Hai ban tổ chức đọc sự kiện version 7 | Cả hai lưu | Một thành công, một nhận 412 |

Test 1 và 5 là "test 100 người mua cùng 1 ghế" của mốc M4. Chạy chúng nhiều lần trong CI; một test concurrency xanh một lần chưa chứng minh được gì.

### 14.6. Ghi chú cho PR/ADR

```markdown
### Chống bán trùng (M3)
- Giữ ghế: UPDATE ... WHERE status = 'AVAILABLE' (hoặc lượt giữ đã hết hạn), kiểm tra số dòng = số ghế;
  sai thì ROLLBACK, trả 409.
- Xác nhận: UPDATE ... WHERE status = 'HELD' AND hold_id = ? AND hold_expires_at > ?
  + INSERT booking/tickets trong một transaction.
- Lớp cuối: partial unique index tickets(seat_id) WHERE status = 'VALID'.
- Khóa nhiều ghế: luôn ORDER BY id. Deadlock/serialization (40P01, 40001): retry tối đa 3 lần, backoff có jitter.
- Đã cân nhắc: FOR UPDATE (2 vòng gọi, giữ khóa lâu hơn; để dành khi luật phức tạp),
  version cho ghế (thêm 1 SELECT, không lợi gì hơn điều kiện trên status),
  SERIALIZABLE cho mọi thứ (phải retry khắp nơi), khóa trong JVM (sai khi > 1 instance).
```

<details>
<summary>🔑 Lời giải tham khảo: use case xác nhận (chỉ mở sau khi tự làm)</summary>

Phác thảo bằng Spring `JdbcTemplate`, giả định các bảng `holds`, `bookings`, `tickets` như ở [G4.08](08-migration.md) và `seats.hold_id` kiểu UUID. Đây là **trích đoạn**, không chạy độc lập (thiếu khai báo class, `jdbc`, các value object).

```java
@Transactional
public BookingId confirm(HoldId holdId, Instant now) {
  List<Long> seatIds = jdbc.queryForList(
      "SELECT id FROM seats WHERE hold_id = ? ORDER BY id", Long.class, holdId.value());
  if (seatIds.isEmpty()) {
    throw new HoldExpiredException(holdId);   // không còn ghế nào thuộc lượt giữ này
  }
  int booked = jdbc.update("""
      UPDATE seats SET status = 'BOOKED'
       WHERE id = ANY (?) AND status = 'HELD' AND hold_id = ? AND hold_expires_at > ?""",
      seatIds.toArray(Long[]::new), holdId.value(), OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
  if (booked != seatIds.size()) {
    throw new HoldExpiredException(holdId);   // @Transactional tự ROLLBACK khi có exception
  }
  BookingId bookingId = BookingId.newId();
  // customer lấy từ bảng holds, total tính bằng PricingPolicy (bỏ qua cho gọn)
  jdbc.update("INSERT INTO bookings (id, hold_id, customer_id, total_amount) VALUES (?, ?, ?, ?)",
      bookingId.value(), holdId.value(), customer.value(), total.amount());
  for (Long seatId : seatIds) {
    jdbc.update("INSERT INTO tickets (booking_id, seat_id, status) VALUES (?, ?, 'VALID')",
        bookingId.value(), seatId);
  }
  jdbc.update("UPDATE holds SET status = 'CONFIRMED' WHERE id = ? AND status = 'ACTIVE'",
      holdId.value());
  return bookingId;
}
```

Những gì cần đối chiếu với bản của bạn:

- Xác nhận hai lần cùng một hold (SEAT-04 yêu cầu idempotent): lần hai, `UPDATE seats` ra 0 dòng vì ghế đã `BOOKED`. Bản trên sẽ ném `HoldExpiredException`, **chưa** idempotent. Muốn idempotent, trước khi ném lỗi hãy kiểm tra "hold này đã có booking chưa?"; nếu có thì trả về booking cũ. Kết hợp với `UNIQUE (hold_id)` trên bảng `bookings` để hai lần xác nhận đồng thời không tạo hai booking ([G4.12](12-idempotency-retry.md)).
- Cách truyền một mảng Java cho `= ANY (?)` qua `JdbcTemplate` phụ thuộc driver và cấu hình. Đừng tin đoạn trên; kiểm tra bằng integration test. Với JDBC thuần, dùng `connection.createArrayOf("bigint", ...)`.
- Không có gọi thanh toán trong transaction này. Thanh toán (M7) đi trước, có idempotency key riêng.

</details>

---

## 15. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| `synchronized`/`ReentrantLock` khi chạy nhiều instance | Mỗi JVM có khóa riêng (mục 1.2) | Khóa ở nơi dữ liệu nằm: PostgreSQL |
| "Có transaction rồi nên an toàn" | Transaction không biến đọc-rồi-ghi thành nguyên tử ở `READ COMMITTED` (mục 2.3) | Đưa điều kiện vào `WHERE`, hoặc `FOR UPDATE` |
| Quên kiểm tra số dòng của `UPDATE` | `UPDATE 0` không phải exception (mục 4.4) | Luôn so số dòng với số mong đợi |
| `FOR UPDATE` ở chế độ autocommit | Khóa nhả ngay khi câu lệnh kết thúc | `setAutoCommit(false)` / `@Transactional` |
| Gọi thanh toán, gửi email khi đang giữ khóa | Khóa bị giữ hàng giây, hàng chờ dài, pool cạn kết nối | Transaction ngắn; việc bên ngoài làm trước hoặc sau |
| Khóa nhiều ghế không theo thứ tự, hoặc trộn `ORDER BY code` với sắp xếp `SeatCode` | Chờ vòng tròn → deadlock (mục 7.3) | Một quy ước duy nhất: `ORDER BY id` |
| Gặp `40P01` thì thử lại đúng câu lệnh lỗi | Transaction đã bị hủy hết | Thử lại **cả** transaction, có giới hạn và jitter |
| Câu `UPDATE` bên ngoài không tăng `version` | Optimistic locking là quy ước, một đường ghi sai là thủng | Mọi đường ghi tăng version; thêm ràng buộc DB cho luật quan trọng |
| JPQL bulk `update` mà tưởng `@Version` vẫn hoạt động | Bulk update bỏ qua version | Tự `set version = version + 1` |
| Dùng `SKIP LOCKED` để kiểm tra "ghế X còn trống?" | Dòng đang bị khóa bị bỏ qua, kết luận sai | Chỉ dùng cho "lấy bất kỳ" |
| `UNIQUE (seat_id)` trên `tickets` | Không bán lại được ghế đã hủy | Partial unique index `WHERE status = 'VALID'` |
| Bắt `23505` rồi im lặng | Che mất bug ở lớp trên | Trả 409 nhưng log ERROR |
| Advisory lock theo phiên với connection pool | Quên unlock thì khóa đi theo kết nối sang request khác | `pg_advisory_xact_lock` |

---

## 16. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Optimistic và pessimistic locking khác nhau thế nào? Khi nào chọn cái nào?</summary>

Pessimistic khóa **trước khi đọc** (`SELECT ... FOR UPDATE`): ai đến sau phải chờ. Optimistic **không khóa**, đến lúc ghi mới kiểm tra dữ liệu có bị đổi không (`WHERE version = ?`); ai đến sau thì thất bại và tự quyết định thử lại hay báo lỗi.

Chọn pessimistic khi tranh chấp cao **và** transaction ngắn, nằm trọn trong một request. Chọn optimistic khi tranh chấp thấp, hoặc khi giữa đọc và ghi có thời gian suy nghĩ của người dùng (form sửa dữ liệu, ETag/If-Match). Với chuyển trạng thái đơn giản ("giữ ghế nếu đang trống"), câu trả lời tốt nhất thường là không cần cả hai: một câu `UPDATE ... WHERE status = 'AVAILABLE'` rồi kiểm tra số dòng. Ghi điểm thêm nếu bạn nhắc đến ràng buộc unique như lớp cuối.

</details>

<details>
<summary><b>Q2.</b> Thiết kế để một ghế không bao giờ bị bán hai lần khi có 10 instance app.</summary>

1. Nguồn sự thật là một database có transaction (PostgreSQL), không phải bộ nhớ của từng instance.
2. Giữ/xác nhận bằng cập nhật có điều kiện: `UPDATE seats SET status = 'HELD' ... WHERE id = ? AND status = 'AVAILABLE'`, kiểm tra số dòng. Nhiều ghế thì tất cả hoặc không trong một transaction, khóa theo thứ tự id.
3. Lớp cuối: partial unique index "mỗi ghế một vé còn hiệu lực".
4. Lỗi `40P01` thì retry có giới hạn; thua thì 409.
5. Nếu lượt giữ ở Redis cho tốc độ: `SET NX EX` cho lượt giữ, nhưng xác nhận vẫn đi qua PostgreSQL với điều kiện và ràng buộc.
6. Test: 100 luồng cùng giữ một ghế trên PostgreSQL thật, chạy lặp nhiều lần.

</details>

<details>
<summary><b>Q3.</b> Ở READ COMMITTED, vì sao <code>UPDATE ... WHERE status = 'AVAILABLE'</code> an toàn trong khi <code>SELECT</code> rồi <code>UPDATE</code> thì không?</summary>

Vì `UPDATE` khi gặp dòng đang bị transaction khác sửa sẽ **chờ**, rồi **tính lại điều kiện WHERE trên phiên bản mới nhất** của dòng sau khi transaction kia commit. Nếu điều kiện chứa `status = 'AVAILABLE'` thì phiên bản mới (HELD) không khớp, dòng bị bỏ qua, `UPDATE 0`. Còn `SELECT` thường không khóa và chỉ nhìn ảnh chụp lúc nó bắt đầu, nên kết quả kiểm tra có thể đã cũ lúc ta `UPDATE`, và câu `UPDATE` không có điều kiện thì không kiểm tra lại gì cả.

</details>

<details>
<summary><b>Q4.</b> Deadlock trong database xảy ra thế nào, database xử lý ra sao, bạn phòng tránh thế nào?</summary>

Hai transaction mỗi bên giữ một khóa và chờ khóa bên kia đang giữ. PostgreSQL, sau khi một phiên chờ quá `deadlock_timeout` (mặc định 1 giây), tìm vòng tròn chờ và hủy một transaction với lỗi `40P01`. Phòng: khóa theo thứ tự cố định ở mọi nơi (phá điều kiện "chờ vòng tròn"), transaction ngắn, khóa ít dòng nhất có thể. Chữa: bắt `40P01`, thử lại **cả** transaction với số lần giới hạn và backoff có jitter. Theo dõi: log của PostgreSQL ghi chi tiết các câu lệnh trong vòng deadlock; cột `deadlocks` của `pg_stat_database` đếm số lần.

</details>

<details>
<summary><b>Q5.</b> <code>SKIP LOCKED</code> dùng để làm gì? Có nhược điểm gì?</summary>

Để nhiều tiến trình cùng lấy "bất kỳ phần tử nào còn rảnh" mà không chờ nhau: hàng đợi job trong database, cấp phát ghế/mã giảm giá bất kỳ. Mỗi tiến trình bỏ qua dòng đang bị khóa và lấy dòng tiếp theo. Nhược điểm: cho một cái nhìn không nhất quán (dòng bị khóa coi như không tồn tại), nên không dùng được cho câu hỏi cần câu trả lời chính xác về một dòng cụ thể. Với hàng đợi job, thứ tự xử lý cũng không còn đúng FIFO tuyệt đối.

</details>

<details>
<summary><b>Q6.</b> JPA <code>@Version</code> hoạt động thế nào? Có lỗ hổng nào?</summary>

Hibernate đọc version cùng entity, rồi khi flush sinh `UPDATE ... SET ..., version = ? WHERE id = ? AND version = ?` (version mới là version cũ cộng 1). Số dòng là 0 thì ném `OptimisticLockException` (Spring: `ObjectOptimisticLockingFailureException`). Lỗ hổng: chỉ bảo vệ các đường ghi đi qua entity. JPQL/SQL bulk update, script chạy tay, service khác ghi cùng bảng đều có thể bỏ qua version. Vì vậy luật quan trọng vẫn cần ràng buộc trong database.

</details>

---

## 17. Ôn tập

### 17.1. Tóm tắt (đọc lại sau 1 ngày)

- Nhiều instance thì khóa trong JVM vô dụng; khóa phải nằm ở nơi dữ liệu nằm.
- `SELECT` rồi `UPDATE` không điều kiện = lost update, kể cả trong transaction ở `READ COMMITTED`.
- Ba cách đúng: `FOR UPDATE` (khóa trước), `UPDATE ... WHERE status = X` (CAS một câu lệnh), `WHERE version = ?` (optimistic). Hai cách sau **phải kiểm tra số dòng**.
- Bên trong PostgreSQL: khóa dòng ghi vào `xmax` của dòng; người chờ chờ trên số hiệu transaction; `UPDATE` sau khi chờ tính lại WHERE trên phiên bản mới nhất.
- Deadlock: khóa theo **một** thứ tự cố định (`ORDER BY id`); gặp `40P01` thì thử lại cả transaction.
- `NOWAIT`, `lock_timeout` để không chờ mãi; `SKIP LOCKED` cho "lấy bất kỳ"; advisory lock cho thứ không phải dòng.
- Partial unique index là lớp phòng thủ cuối, hoạt động với mọi đường ghi.

### 17.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Lost update là gì? | Hai transaction đọc cùng giá trị, cùng ghi; lần ghi sau đè lần trước mà không ai biết |
| `UPDATE 0` có phải lỗi không? | Không; phải tự kiểm tra số dòng |
| Khóa `FOR UPDATE` được nhả khi nào? | `COMMIT` hoặc `ROLLBACK` |
| `SELECT` thường có bị `FOR UPDATE` chặn không? | Không (MVCC) |
| SQLSTATE: deadlock, serialization failure, unique violation, lock not available? | `40P01`, `40001`, `23505`, `55P03` |
| `deadlock_timeout` mặc định? | 1 giây |
| Vì sao không đặt `UNIQUE (seat_id)` trên `tickets`? | Ghế hủy rồi bán lại sẽ có hai vé; dùng partial unique index `WHERE status = 'VALID'` |
| `ORDER BY code` xếp A2 và A10 thế nào? | A10 trước A2 (so chuỗi) |
| JPQL bulk update có tôn trọng `@Version` không? | Không |
| Advisory lock nên dùng loại nào với connection pool? | Loại theo transaction (`pg_advisory_xact_lock`) |

### 17.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Ba quầy bán vé ở ba cửa khác nhau. Làm sao để không bao giờ bán một ghế cho hai người?"** Nếu bạn tự nói ra được cả ba ý: "đánh dấu lên tấm bảng chung chứ không phải sổ riêng của quầy", "câu 'bán cho tôi nếu còn trống' phải là một động tác", và "chiếc ghế vật lý chỉ ngồi được một người", là bạn đã hiểu bài.

### 17.4. Luyện thêm

| Bài | Ý chính |
|---|---|
| Khi tới M4, viết test "100 luồng giữ cùng ghế" bằng JUnit + Testcontainers | Mục 14.5 |
| Đọc phần "Preventing Lost Updates" và "Write Skew and Phantoms" trong DDIA chương 7, rồi tìm một luật TicketHub có thể bị write skew (gợi ý: "một khách tối đa 8 ghế mỗi sự kiện") | Giới hạn của khóa dòng |
| Sau Bài 3, chạy `SELECT deadlocks FROM pg_stat_database WHERE datname = 'tickethub';` | Quan sát vận hành |

## Đọc thêm

- Tài liệu PostgreSQL, chương **"Concurrency Control"**: phần *Transaction Isolation* (đoạn về Read Committed giải thích việc tính lại WHERE) và phần *Explicit Locking* (bảng xung đột của bốn mức khóa dòng, deadlock, advisory lock). Trang lệnh `SELECT`, mục *The Locking Clause* (`NOWAIT`, `SKIP LOCKED`).
- Tài liệu PostgreSQL, phụ lục **"PostgreSQL Error Codes"**: tra mọi SQLSTATE trong bài.
- Martin Kleppmann, *Designing Data-Intensive Applications*, chương 7 "Transactions", phần "Preventing Lost Updates".
- Vlad Mihalcea, *High-Performance Java Persistence*, phần về concurrency control; blog vladmihalcea.com có nhiều bài về optimistic/pessimistic locking với JPA/Hibernate.
- Hibernate ORM User Guide, chương "Locking".
