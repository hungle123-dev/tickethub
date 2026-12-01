# G4.07 — Locking trong database: pessimistic và optimistic

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: M3 · Roadmap: GĐ4 "Locking: optimistic vs pessimistic"

## Vì sao cần?

CONC-02 và CONC-03 giải bài toán bán trùng ghế **trong bộ nhớ một process**. Từ M3, có thể có **nhiều instance** app cùng ghi vào **một database**: khóa trong Java (`synchronized`, `ReentrantLock`) **không còn tác dụng** vì mỗi instance có bộ nhớ riêng. Khóa phải chuyển xuống **database**.

## 1. Pessimistic locking: khóa trước rồi làm

```sql
BEGIN;
SELECT * FROM seats
WHERE event_id = 42 AND code IN ('A1', 'A2')
ORDER BY code                        -- thứ tự cố định để tránh deadlock!
FOR UPDATE;                          -- khóa các dòng này tới khi COMMIT/ROLLBACK
-- kiểm tra tất cả AVAILABLE trong Java
UPDATE seats SET status = 'HELD' WHERE id IN (...);
COMMIT;
```

Transaction khác muốn `FOR UPDATE` hoặc `UPDATE` các dòng đó phải **chờ**.

Biến thể quan trọng:
| Lệnh | Khi dòng đang bị khóa |
|---|---|
| `FOR UPDATE` | Chờ |
| `FOR UPDATE NOWAIT` | Lỗi ngay lập tức → trả 409 cho người dùng |
| `FOR UPDATE SKIP LOCKED` | **Bỏ qua** dòng bị khóa, lấy dòng khác |

`SKIP LOCKED` rất hợp cho:
- **"Cho tôi 4 ghế bất kỳ ở khu B"**: mỗi người lấy được ghế khác nhau thay vì xếp hàng chờ cùng ghế.
- **Hàng đợi công việc trong DB**: nhiều worker lấy job, không ai lấy trùng.

Spring Data JPA: `@Lock(LockModeType.PESSIMISTIC_WRITE)` trên method repository.

## 2. Optimistic locking: cứ làm, lúc ghi thì kiểm tra

Mỗi dòng có cột `version`. Đọc thì nhớ version; ghi thì **chỉ ghi nếu version chưa đổi**:

```sql
-- Đọc
SELECT id, status, version FROM seats WHERE id = 7;   -- version = 3

-- Ghi
UPDATE seats SET status = 'HELD', version = 4
WHERE id = 7 AND version = 3;
-- 1 dòng bị ảnh hưởng → thành công
-- 0 dòng → ai đó đã sửa trước → đọc lại và thử lại (hoặc báo lỗi)
```

Đây chính là **CAS** ([G0.15](../gd0-nen-tang/15-concurrency.md)) ở tầng database, và là nội dung CONC-03 làm trước trong bộ nhớ.

JPA: thêm `@Version private long version;` → Hibernate tự thêm `AND version = ?` và ném `OptimisticLockException` khi xung đột.

## 3. So sánh và chọn

| | Pessimistic | Optimistic |
|---|---|---|
| Giả định | Xung đột **thường xuyên** | Xung đột **hiếm** |
| Khi xung đột | Người sau **chờ** | Người sau **thất bại, retry** |
| Chi phí khi ít xung đột | Khóa không cần thiết | Gần như không |
| Chi phí khi nhiều xung đột | Chờ, nhưng ổn định | **Retry liên tục**, lãng phí |
| Rủi ro | Deadlock, giữ khóa lâu | Starvation (một người retry mãi) |
| Hợp với | Flash sale cùng ghế hot; tồn kho | Sửa thông tin sự kiện, hồ sơ khách |

TicketHub M3:
- **Giữ ghế**: cập nhật có điều kiện `WHERE status = 'AVAILABLE'` (một câu lệnh, [G4.06](06-transaction.md)), hoặc `FOR UPDATE NOWAIT`. Không cần retry: ghế đã bị giữ thì trả 409 luôn.
- **Sửa sự kiện** (ban tổ chức): optimistic với `version`; xung đột thì báo "đã có người sửa, tải lại".
- **API**: trả `ETag` = version; client gửi `If-Match` khi sửa → `412 Precondition Failed` nếu lệch. Optimistic locking xuyên suốt tới client.

## 4. Deadlock trong database

```
Tx A: khóa A1 → chờ A2
Tx B: khóa A2 → chờ A1
```
PostgreSQL tự **phát hiện** và hủy một transaction (lỗi `40P01`). Phòng tránh y như [G0.15](../gd0-nen-tang/15-concurrency.md): **khóa theo thứ tự cố định** (`ORDER BY code` trước `FOR UPDATE`, hoặc sắp mã ghế trước khi update), transaction ngắn, retry khi bị hủy.

## 5. Advisory lock và khóa phân tán

- **Advisory lock** của PostgreSQL: khóa theo một con số do app tự quy ước (`pg_advisory_xact_lock(eventId)`), không gắn với dòng nào. Hữu ích để "khóa cả sự kiện" (tương đương khóa thô của CONC-02).
- Khi trạng thái giữ ghế chuyển sang **Redis** (M8): khóa phân tán bằng `SET key value NX PX ttl` hoặc thao tác nguyên tử bằng Lua script. Khó làm đúng hơn nhiều ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)).

## 6. Từ CONC sang M3

| M0 (bộ nhớ, một process) | M3 (database, nhiều instance) |
|---|---|
| `synchronized` / `ReentrantLock` cho cả sự kiện | Advisory lock theo `event_id` |
| Lock theo từng ghế, thứ tự cố định | `SELECT ... ORDER BY code FOR UPDATE` |
| `AtomicReference.compareAndSet` + version | `UPDATE ... WHERE version = ?` |
| Test 100 thread | Test 100 luồng với PostgreSQL thật |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Dùng `synchronized` khi chạy nhiều instance | Khóa ở database/Redis |
| `FOR UPDATE` không có thứ tự | `ORDER BY` khóa |
| Optimistic cho dữ liệu tranh chấp cao | Pessimistic hoặc cập nhật có điều kiện |
| Quên kiểm tra số dòng bị ảnh hưởng | Luôn kiểm tra; 0 dòng = xung đột |
| `FOR UPDATE` trong transaction dài | Transaction ngắn |

## Tóm tắt

- Pessimistic (`FOR UPDATE`, `NOWAIT`, `SKIP LOCKED`): khóa trước, hợp khi tranh chấp nhiều.
- Optimistic (`version`): kiểm tra lúc ghi, retry; hợp khi tranh chấp ít.
- Khóa theo thứ tự cố định để tránh deadlock; PG tự phát hiện deadlock.
- Nhiều instance → khóa trong Java không đủ.

## Bài tập

1. Viết SQL: lấy 4 ghế AVAILABLE bất kỳ ở hàng B của sự kiện 42 và khóa chúng, không chờ ghế đang bị người khác khóa.
2. Hai ban tổ chức cùng sửa giá khu VIP. Dùng optimistic hay pessimistic? Mô tả luồng xử lý khi xung đột.
3. Vì sao `ReentrantLock` của CONC-02 không còn bảo vệ được khi chạy 3 instance sau load balancer?

<details>
<summary>Xem đáp án</summary>

1. ```sql
   SELECT id, code FROM seats
   WHERE event_id = 42 AND code LIKE 'B%' AND status = 'AVAILABLE'
   ORDER BY code
   LIMIT 4
   FOR UPDATE SKIP LOCKED;
   ```
   Sau đó `UPDATE` 4 dòng đó sang HELD trong cùng transaction; nếu ít hơn 4 dòng thì rollback.
2. **Optimistic** (xung đột hiếm). Người thứ hai nhận `409`/`412` "dữ liệu đã thay đổi", tải lại giá mới, quyết định sửa lại hay không.
3. Mỗi instance là một process riêng với bộ nhớ riêng, nên mỗi cái có `ReentrantLock` riêng. Hai request vào hai instance khác nhau không chặn nhau.

</details>

## Đọc thêm

- PostgreSQL docs: "Explicit Locking", "Advisory Locks"
- Vlad Mihalcea: các bài về optimistic/pessimistic locking với JPA (vladmihalcea.com)
- *Designing Data-Intensive Applications*, chương 7
