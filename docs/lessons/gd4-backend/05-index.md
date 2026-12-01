# G4.05 — Index và đọc query plan

> Mức: 🟡 · Đọc trong: 40 phút · Học trước: M3 · Roadmap: GĐ4 "Index (B-tree, composite), query plan (EXPLAIN)"

## Vì sao cần?

Cùng một truy vấn, có index chạy 2ms, không có index chạy 4 giây. Phần lớn sự cố "web chậm" trên thực tế là **thiếu index** hoặc **truy vấn không dùng được index**. Đây là kỹ năng tối ưu có hiệu quả cao nhất của backend.

## 1. Index là gì?

Hình dung: **mục lục cuối sách**. Muốn tìm "Dijkstra", không ai đọc lại cả cuốn (full scan); bạn tra mục lục (đã sắp theo ABC) → số trang → mở thẳng tới trang đó.

Index = một cấu trúc **đã sắp xếp** chứa giá trị cột + vị trí dòng tương ứng.

| | Không index | Có index B-tree |
|---|---|---|
| Tìm `WHERE email = ?` trong 10 triệu dòng | Đọc 10 triệu dòng: O(n) | ~4 lần đọc trang: O(log n) |

## 2. B-tree (B+tree)

Cây nhiều nhánh (mỗi nút hàng trăm con), luôn cân bằng, các lá nối với nhau theo thứ tự ([G0.08](../gd0-nen-tang/08-cay-bst.md)).

Hỗ trợ tốt: `=`, `<`, `>`, `BETWEEN`, `ORDER BY`, tiền tố `LIKE 'ro%'`.

Không dùng được cho: `LIKE '%ro%'` (không biết bắt đầu từ đâu trong cây, giống trie phải biết tiền tố, [G0.10](../gd0-nen-tang/10-trie.md)), và hàm bọc cột: `WHERE lower(email) = ?` (trừ khi tạo **expression index** `ON (lower(email))`).

Loại index khác của PostgreSQL: **Hash** (chỉ `=`), **GIN** (full-text, JSONB, mảng), **GiST** (không gian, khoảng), **BRIN** (bảng rất lớn sắp theo thời gian).

## 3. Index nhiều cột (composite) và quy tắc tiền tố trái

```sql
CREATE INDEX idx_seats_event_status ON seats (event_id, status);
```

Giống danh bạ sắp theo **(họ, tên)**:
| Truy vấn | Dùng index? |
|---|---|
| `WHERE event_id = 42` | ✅ (cột đầu) |
| `WHERE event_id = 42 AND status = 'AVAILABLE'` | ✅✅ |
| `WHERE status = 'AVAILABLE'` | ❌ thường không (thiếu cột đầu) |

**Thứ tự cột**: cột so sánh **bằng** trước, cột **khoảng/sắp xếp** sau. Cột lọc được nhiều nhất thường đứng trước.

**Covering index**: index chứa **mọi cột** truy vấn cần → không phải đọc bảng (index-only scan). PostgreSQL: `INCLUDE (code)`.

**Unique index**: vừa tăng tốc vừa là **ràng buộc**: `UNIQUE (event_id, code)` chặn hai ghế A1 trong một sự kiện.

**Partial index**: chỉ index một phần dữ liệu:
```sql
CREATE INDEX idx_active_holds ON holds (expires_at) WHERE status = 'ACTIVE';
```
Nhỏ hơn, nhanh hơn: job hết hạn hold chỉ quan tâm hold còn hoạt động (tương tự heap ở SEAT-03).

## 4. Cái giá của index

- **Ghi chậm hơn**: mỗi `INSERT/UPDATE/DELETE` phải cập nhật mọi index liên quan.
- **Tốn dung lượng**.
- Optimizer có thể **không dùng** index nếu truy vấn trả về phần lớn bảng (đọc tuần tự còn nhanh hơn).

→ Index **có chủ đích**, dựa trên truy vấn thật, không "index mọi cột cho chắc".

## 5. Đọc query plan với `EXPLAIN`

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT code FROM seats WHERE event_id = 42 AND status = 'AVAILABLE';
```

Trước khi có index:
```
Seq Scan on seats  (cost=0.00..18334.00 rows=480 width=4) (actual time=0.03..92.1 rows=512 loops=1)
  Filter: ((event_id = 42) AND (status = 'AVAILABLE'))
  Rows Removed by Filter: 999488
Execution Time: 92.4 ms
```

Sau `CREATE INDEX ... (event_id, status)`:
```
Index Scan using idx_seats_event_status on seats  (actual time=0.02..0.31 rows=512 loops=1)
  Index Cond: ((event_id = 42) AND (status = 'AVAILABLE'))
Execution Time: 0.4 ms
```

Đọc gì:
| Dấu hiệu | Ý nghĩa |
|---|---|
| `Seq Scan` trên bảng lớn + `Rows Removed by Filter` rất lớn | Thiếu index |
| `Index Scan` / `Index Only Scan` / `Bitmap Index Scan` | Đang dùng index |
| `rows=` ước lượng khác xa `actual rows=` | Thống kê cũ → `ANALYZE` |
| `Nested Loop` với `loops=` lớn | Có thể là N+1 trong SQL; xem lại JOIN |
| `Sort` tốn thời gian | Index có thứ tự phù hợp có thể bỏ được bước sort |

`EXPLAIN` chỉ ước lượng; `EXPLAIN ANALYZE` **chạy thật** (cẩn thận với `UPDATE/DELETE`: bọc trong transaction rồi rollback).

## 6. Tìm truy vấn chậm

- Bật `pg_stat_statements`: liệt kê truy vấn tốn tổng thời gian nhiều nhất.
- `log_min_duration_statement = 200ms`: ghi log truy vấn chậm.
- Metrics độ trễ DB ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)).

Tối ưu theo dữ liệu: sửa truy vấn **chiếm nhiều tổng thời gian nhất**, không phải truy vấn chậm nhất mà chạy một lần mỗi ngày.

## Trong TicketHub (M3)

| Truy vấn | Index |
|---|---|
| Sơ đồ ghế theo sự kiện | `seats (event_id)` (đã có nhờ `UNIQUE (event_id, code)`) |
| Ghế trống của sự kiện | `seats (event_id, status)` hoặc partial `WHERE status = 'AVAILABLE'` |
| Hold hết hạn | partial `holds (expires_at) WHERE status = 'ACTIVE'` |
| Tìm sự kiện theo tiền tố tên | `events (lower(name) text_pattern_ops)` hoặc trigram (GIN `pg_trgm`) |
| Booking của khách | `bookings (customer_id, created_at DESC)` |

Mỗi index ghi trong migration ([G4.08](08-migration.md)) kèm lý do.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Không có index cho khóa ngoại | PostgreSQL **không** tự tạo; thêm index cho cột FK hay JOIN |
| Hàm bọc cột: `WHERE date(created_at) = ?` | Viết thành khoảng: `created_at >= ? AND created_at < ?` |
| `LIKE '%abc%'` và mong dùng B-tree | Trigram index hoặc full-text search |
| Index mọi cột | Index theo truy vấn thật |
| Thứ tự cột composite sai | Bằng trước, khoảng sau |
| Tối ưu mà không đo | `EXPLAIN ANALYZE` trước và sau |

## Tóm tắt

- Index = mục lục đã sắp xếp; B-tree cho `=`, khoảng, sắp xếp, tiền tố.
- Composite: quy tắc tiền tố trái; covering, unique, partial index.
- Index làm ghi chậm và tốn chỗ → có chủ đích.
- Đọc `EXPLAIN ANALYZE`: Seq Scan + nhiều dòng bị lọc = thiếu index.

## Bài tập

1. Index `(event_id, status, code)` dùng được cho truy vấn nào: (a) `WHERE event_id = 1`; (b) `WHERE status = 'HELD'`; (c) `WHERE event_id = 1 AND code = 'A1'`?
2. Viết lại để dùng được index trên `created_at`: `WHERE EXTRACT(YEAR FROM created_at) = 2027`.
3. Đề xuất index cho: `SELECT * FROM bookings WHERE customer_id = ? ORDER BY created_at DESC LIMIT 10`.

<details>
<summary>Xem đáp án</summary>

1. (a) Có. (b) Thường không (thiếu cột đầu). (c) Có, nhưng chỉ dùng phần `event_id` để thu hẹp; `code` không liền sau `event_id` nên không dùng trực tiếp được cho điều kiện bằng (vẫn lọc được trong index).
2. `WHERE created_at >= '2027-01-01' AND created_at < '2028-01-01'`.
3. `CREATE INDEX ON bookings (customer_id, created_at DESC);`: lọc theo khách, đã sắp sẵn theo thời gian → đọc 10 dòng đầu, không cần sort.

</details>

## Đọc thêm

- use-the-index-luke.com (Markus Winand): tài liệu tốt nhất về index, miễn phí
- PostgreSQL docs: "Using EXPLAIN", "Indexes"
- explain.dalibo.com: trực quan hóa query plan
