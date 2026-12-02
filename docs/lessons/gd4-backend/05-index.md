# G4.05 — Index và đọc query plan

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3) |
| **Thời lượng** | Đọc 90–120 phút · Luyện tập 2–3 giờ (PostgreSQL chạy bằng Docker, 1 triệu ghế giả lập) |
| **Cần biết trước** | [G4.04 SQL nâng cao](04-sql.md) (schema mẫu, JOIN) · [G0.08 Cây BST](../gd0-nen-tang/08-cay-bst.md) · [G0.12 Tìm kiếm nhị phân](../gd0-nen-tang/12-sap-xep-tim-kiem.md) · [G0.04 Big-O](../gd0-nen-tang/04-big-o.md) |
| **Dùng cho** | **M3**: chọn index trong migration · M4: kiểm tra plan trong test tích hợp · **M8**: flash sale, load test |
| **Roadmap** | GĐ4 — Database: "Index (B-tree, composite, covering), đọc `EXPLAIN ANALYZE`" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** PostgreSQL lưu một bảng trên đĩa thế nào (trang 8 KB, `ctid`), và vì sao không có index thì phải đọc cả bảng.
2. **Mô phỏng bằng tay** tìm kiếm, quét khoảng và chèn (kèm tách trang) trên một B-tree nhỏ, và **tính** được vì sao 1 triệu dòng chỉ cần cây 3 tầng.
3. **Chọn thứ tự cột** cho index nhiều cột, và **dự đoán** một truy vấn có dùng được index đó hay không.
4. **Thiết kế** covering index, partial index, expression index cho đúng truy vấn, và nói được cái giá của mỗi loại.
5. **Liệt kê** các lý do phổ biến khiến PostgreSQL không dùng index, và tự kiểm chứng bằng `EXPLAIN`.
6. **Đọc từng dòng** của `EXPLAIN (ANALYZE, BUFFERS)`: cost, rows, actual time, loops, buffers, và tìm ra nút chậm.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Bảng nằm trên đĩa thế nào ──► 3. B-tree từng bước
                                                        │
  6. Covering ◄── 5. Index nhiều cột ◄── 4. Khi nào dùng index (selectivity)
      │
      ▼
  7. Loại index khác ──► 8. Khi index KHÔNG được dùng ──► 9. Đọc EXPLAIN ANALYZE
                                                              │
  13. Áp dụng M3 ◄── 12. Luyện tập ◄── 11. Tìm truy vấn chậm ◄── 10. Cái giá của index
      │
      ▼
  14. Sai lầm ──► 15. Phỏng vấn ──► 16. Ôn tập
```

---

## 1. Bài toán: sơ đồ ghế chậm dần khi bán chạy

### 1.1. Tình huống

M8, TicketHub đã chạy được một năm: 2.000 sự kiện, mỗi sự kiện 500 ghế, tổng **1 triệu dòng** trong bảng `seats` (schema ở [G4.04](04-sql.md)). Rock Night mở bán, mỗi khách mở app thì gọi:

```sql
SELECT code, status FROM seats WHERE event_id = 42;
```

Trên máy thử (PostgreSQL 18 trong Docker, laptop), câu này mất khoảng **80 ms** khi chưa có index phù hợp. Nghe có vẻ ổn, cho tới khi nhân lên:

| | Không index | Có index trên `event_id` |
|---|---|---|
| Số trang 8 KB phải đọc mỗi lần | **10.710** (cả bảng, ~84 MB) | **12** |
| Thời gian đo được | ~80 ms | ~0,1 ms |
| Ở 1.000 request/giây | 1.000 × 84 MB = **84 GB đọc mỗi giây** từ bộ nhớ đệm, cần ~80 giây CPU mỗi giây | ~12.000 trang/giây, dư sức |

Server không có 80 lõi CPU chỉ để quét bảng ghế. Đây là kiểu sự cố "chạy ngon lúc test, sập lúc mở bán": dữ liệu test nhỏ thì đọc cả bảng cũng nhanh.

> Các con số thời gian trong bài được đo trên một máy thử; máy bạn sẽ ra số khác. Thứ nên so là **số trang (buffers)** và **hình dạng plan**, vì chúng ít phụ thuộc máy.

### 1.2. Cách ngây thơ và vì sao không đủ

| Ý tưởng | Vì sao không đủ |
|---|---|
| "Mua máy mạnh hơn" | Chi phí tăng tuyến tính theo dữ liệu; 10 triệu ghế lại chậm gấp 10 |
| "Cache kết quả" ([G4.10](10-caching-redis.md)) | Sơ đồ ghế đổi liên tục khi mở bán; cache hết hạn liên tục |
| "Sắp xếp bảng theo `event_id`" | Bảng chỉ sắp được theo **một** thứ tự; còn truy vấn theo `customer_id`, `expires_at`... thì sao? Và ghi thêm dòng mới sẽ phá thứ tự |
| "Giữ thêm một bản sao đã sắp xếp theo `event_id`, mỗi dòng chỉ ghi khóa + vị trí" | **Đây chính là index.** Phần còn lại của bài là làm sao để bản sao này vừa tìm nhanh, vừa chèn nhanh |

### 1.3. Ví dụ đời thường: mục lục cuối sách

Muốn tìm chữ "Dijkstra" trong một cuốn sách 800 trang, không ai đọc lại từ trang 1 (đó là **sequential scan**). Bạn mở mục lục cuối sách (đã sắp theo ABC), thấy "Dijkstra: trang 312", rồi mở thẳng trang 312. Mục lục là **index**: một cấu trúc **riêng**, **đã sắp xếp**, chứa **khóa** và **vị trí**.

Hai điều cần nhớ từ ví dụ này, vì chúng giải thích gần hết bài:
- Mục lục giúp khi tìm **ít** trang. Nếu cần "mọi trang có chữ 'là'", tra mục lục rồi lật qua lật lại còn chậm hơn đọc cả sách.
- Mỗi lần sửa sách, **mục lục cũng phải sửa theo**. Sách càng nhiều mục lục, sửa càng mệt.

---

## 2. Bảng nằm trên đĩa thế nào

### 2.1. Heap và trang 8 KB

PostgreSQL lưu mỗi bảng thành một file chia thành các **trang** (page, hay block) cỡ **8 KB**. Các dòng được đặt vào trang nào còn chỗ, **không theo thứ tự nào cả**. Kiểu lưu "đống lộn xộn" này gọi là **heap** (khác hoàn toàn với heap ở [G0.09](../gd0-nen-tang/09-heap.md), chỉ trùng tên).

Mỗi dòng có một địa chỉ vật lý gọi là **`ctid`** = (số trang, vị trí trong trang). Bạn xem được:

```sql
SELECT ctid, id, event_id, code FROM seats WHERE id IN (1, 2, 3, 500, 501) ORDER BY id;
```

| ctid | id | event_id | code |
|---|---|---|---|
| (0,1) | 1 | 1 | A1 |
| (0,2) | 2 | 1 | A2 |
| (0,3) | 3 | 1 | A3 |
| (5,33) | 500 | 1 | T25 |
| (5,34) | 501 | 2 | A1 |

Bảng 1 triệu ghế chiếm 10.710 trang, trung bình ~93 dòng mỗi trang. Ghế của sự kiện 1 nằm ở trang 0 đến 5, vì dữ liệu được chèn theo thứ tự sự kiện. Đừng dựa vào điều này: sau nhiều lần `UPDATE`/`DELETE`, dòng mới có thể nằm bất cứ đâu.

### 2.2. Sequential scan = đọc mọi trang

Không có index, câu `WHERE event_id = 42` chỉ có một cách: đọc **mọi** trang, kiểm tra **mọi** dòng. Đó là **Seq Scan**, O(n). Plan đo được:

```
Seq Scan on seats  (cost=0.00..23210.00 rows=497 width=11) (actual time=2.887..80.452 rows=500.00 loops=1)
  Filter: (event_id = 42)
  Rows Removed by Filter: 999500
  Buffers: shared hit=10333 read=377
```

Đọc 1 triệu dòng, vứt đi 999.500 dòng để giữ 500. Mục 9 sẽ giải thích từng con số; tạm thời để ý `Rows Removed by Filter` khổng lồ và `Buffers` = 10.710 trang.

### 2.3. Đọc tuần tự và đọc ngẫu nhiên

Đĩa (kể cả SSD) và hệ điều hành đọc các trang **liền nhau** nhanh hơn nhiều so với nhảy lung tung, vì có đọc trước (read-ahead) và ít lần gọi I/O hơn. PostgreSQL mô hình hóa điều này bằng hai tham số chi phí mặc định:

| Tham số | Mặc định | Nghĩa |
|---|---|---|
| `seq_page_cost` | 1.0 | Chi phí đọc một trang khi đọc tuần tự |
| `random_page_cost` | 4.0 | Chi phí đọc một trang ở vị trí bất kỳ |

Index giúp đọc **ít trang hơn**, nhưng mỗi trang thường là đọc **ngẫu nhiên**. Đây là gốc rễ của câu "index không phải lúc nào cũng nhanh hơn" (mục 4).

---

## 3. B-tree từng bước

### 3.1. Vì sao không dùng mảng sắp xếp hay cây BST?

Bạn đã có hai công cụ tìm kiếm O(log n):

| | Tìm | Chèn | Vấn đề khi dữ liệu nằm trên đĩa |
|---|---|---|---|
| Mảng sắp xếp + tìm nhị phân ([G0.12](../gd0-nen-tang/12-sap-xep-tim-kiem.md)) | O(log n) | **O(n)**: dịch chỗ | Chèn một dòng phải ghi lại nửa file |
| Cây BST cân bằng ([G0.08](../gd0-nen-tang/08-cay-bst.md)) | O(log n) | O(log n) | Mỗi nút 1 khóa; 1 triệu khóa thì cây cao ~20 tầng, **20 lần đọc trang ngẫu nhiên** |

Với dữ liệu trên đĩa, thứ đắt nhất là **số trang phải đọc**, không phải số phép so sánh. So sánh 300 khóa trong một trang đã nằm trong RAM tốn vài trăm nano giây; đọc một trang từ đĩa tốn từ hàng chục micro giây (SSD) tới hàng mili giây (HDD).

Ý tưởng của **B-tree**: mỗi nút là **một trang**, chứa **hàng trăm khóa**. Mỗi lần đọc một trang, ta loại được không phải một nửa mà **hàng trăm phần** không gian tìm kiếm. Cây vì thế rất **thấp và rộng**.

### 3.2. Cấu trúc

PostgreSQL dùng một biến thể **B+tree** (cụ thể là thuật toán của Lehman và Yao, có thêm liên kết sang phải ở mọi tầng):

```
                    ┌──────────────────┐
     gốc (root)     │  khóa phân cách  │          chỉ để chỉ đường
                    └──────────────────┘
                   /         |          \
          ┌────────┐   ┌────────┐   ┌────────┐
 tầng giữa│  ...   │   │  ...   │   │  ...   │     chỉ để chỉ đường
          └────────┘   └────────┘   └────────┘
          /   |   \      ...
   ┌──────┐ ┌──────┐ ┌──────┐
lá │k,ctid│→│k,ctid│→│k,ctid│→ ...                (khóa, địa chỉ dòng), đã sắp, nối nhau
   └──────┘ └──────┘ └──────┘
```

- **Lá (leaf)** chứa mọi khóa, đã sắp xếp, mỗi khóa kèm `ctid` của dòng trong heap.
- **Nút trong (internal)** chỉ chứa **khóa phân cách** để chỉ đường xuống.
- Các lá **nối với nhau** theo thứ tự. Nhờ vậy quét một khoảng (`BETWEEN`, `>`, `ORDER BY`) chỉ cần đi ngang.
- Mọi lá nằm **cùng một độ sâu**: cây luôn cân bằng (mục 3.5 giải thích vì sao).

### 3.3. Tìm kiếm từng bước (cây đồ chơi)

Để vẽ được, ta dùng cây đồ chơi: **mỗi trang chứa tối đa 4 khóa** (thật là vài trăm). Khóa là `id` ghế.

```
                  [ 30 | 60 ]                        ← trang gốc
               /       |       \
  [10 20 25] ──► [30 40 50] ──► [60 70]              ← 3 trang lá, nối nhau
```

Luật chỉ đường ở gốc: khóa `< 30` đi trái, `30 ≤ khóa < 60` đi giữa, `≥ 60` đi phải.

**Tìm `id = 50`:**

| Bước | Trang đọc | Làm gì |
|---|---|---|
| 1 | Gốc `[30 \| 60]` | 30 ≤ 50 < 60 → xuống con giữa |
| 2 | Lá `[30 40 50]` | Tìm thấy 50, lấy `ctid`, ví dụ (0,50) |
| 3 | Trang heap 0 | Đọc dòng thật để lấy các cột khác |

3 lần đọc trang, trong đó 2 trang index.

**Tìm `id = 35`:** gốc chỉ xuống lá giữa, lá không có 35, dừng: không tồn tại. Không phải đọc heap.

### 3.4. Quét khoảng từng bước

**`WHERE id BETWEEN 25 AND 55`:**

| Bước | Trang | Làm gì |
|---|---|---|
| 1 | Gốc | 25 < 30 → xuống lá trái |
| 2 | Lá `[10 20 25]` | Bỏ 10, 20. Lấy **25**. Hết trang → theo liên kết sang phải |
| 3 | Lá `[30 40 50]` | Lấy **30, 40, 50**. Hết trang → sang phải |
| 4 | Lá `[60 70]` | 60 > 55 → **dừng** |

Chỉ đi xuống cây **một lần**, sau đó đi ngang. Đây là lý do B-tree phục vụ tốt `=`, `<`, `>`, `BETWEEN`, `ORDER BY` và `LIKE 'tiền tố%'`, còn hash index thì chỉ phục vụ `=`.

### 3.5. Chèn và tách trang từng bước

Bắt đầu từ cây rỗng, chèn lần lượt 10, 20, 30, 40, 25, 50, 60, 70.

**Chèn 10, 20, 30, 40:** một trang duy nhất, vừa là gốc vừa là lá.

```
[10 20 30 40]                    (đầy: 4/4)
```

**Chèn 25:** trang đầy. Xếp tạm 5 khóa `[10 20 25 30 40]`, **tách đôi**: nửa trái giữ `[10 20 25]`, nửa phải sang trang mới `[30 40]`. Cần một nút cha để chỉ đường, nên tạo **gốc mới** chứa khóa phân cách 30:

```
            [ 30 ]
           /      \
 [10 20 25] ──► [30 40]
```

Cây cao thêm một tầng, nhưng **từ phía trên**: hai lá vẫn cùng độ sâu.

**Chèn 50, 60:** 50 ≥ 30 → lá phải, còn chỗ. Rồi 60 cũng vậy.

```
            [ 30 ]
           /      \
 [10 20 25] ──► [30 40 50 60]     (đầy)
```

**Chèn 70:** lá phải đầy. Tách `[30 40 50 60 70]` thành `[30 40 50]` và `[60 70]`, đẩy khóa phân cách **60** lên cha. Gốc còn chỗ:

```
              [ 30 | 60 ]
            /      |      \
 [10 20 25] ──► [30 40 50] ──► [60 70]
```

Đây đúng là cây ở mục 3.3. Khi đến lượt **gốc** đầy, gốc cũng tách, và một gốc mới được tạo phía trên. **Cây chỉ cao lên ở gốc**, nên mọi lá luôn cùng độ sâu: B-tree **tự cân bằng**, không cần xoay cây như cây đỏ–đen.

Chi phí một lần chèn: đi xuống O(log n) trang, ghi vào lá; thỉnh thoảng tách trang (ghi thêm 2–3 trang). Không bao giờ phải dịch chuyển cả file như mảng sắp xếp. (Thuật toán thật của PostgreSQL chọn điểm tách khéo hơn chia đôi, ví dụ khi khóa luôn tăng dần thì để trang trái gần đầy, nhưng ý tưởng là như trên.)

### 3.6. Số thật: vì sao 1 triệu dòng chỉ cần 3 tầng

Dùng extension `pageinspect` soi index khóa chính `seats_pkey` (khóa `bigint`) của bảng 1 triệu ghế trên máy thử:

| Đo được | Giá trị |
|---|---|
| Số tầng phía trên lá (`level` của gốc) | 2, tức cây có **3 tầng**: gốc → tầng giữa → lá |
| Số mục trong trang gốc | 10 |
| Số mục trong một trang tầng giữa | ~286 |
| Số mục trong một trang lá | ~367 (mỗi mục ~16 byte: khóa 8 byte + `ctid` + đầu mục) |
| Kích thước index | 21 MB (2.745 trang) |

Tính ngược: một cây 3 tầng với độ rẽ nhánh (fan-out) ~286 ở tầng trong và ~367 mục mỗi lá chứa được tối đa khoảng 286 × 286 × 367 ≈ **30 triệu** khóa. Thêm một tầng nữa là khoảng **8,6 tỷ**.

| Số dòng | Số tầng B-tree (ước lượng) | Cây nhị phân cân bằng |
|---|---|---|
| 1.000 | 2 | ~10 |
| 1.000.000 | 3 | ~20 |
| 1.000.000.000 | 4 | ~30 |

Hơn nữa, trang gốc và tầng giữa (vài chục trang) được truy cập liên tục nên gần như luôn nằm sẵn trong bộ nhớ đệm. Thực tế tìm một dòng trong 1 triệu dòng thường chỉ tốn **1–2 lần đọc đĩa thật**: trang lá và trang heap.

**Chi tiết thêm (PostgreSQL 13+): deduplication.** Index trên `event_id` (mỗi giá trị lặp 500 lần) chỉ chiếm **7 MB**, trong khi index khóa chính (mọi giá trị khác nhau) chiếm 21 MB, dù cùng 1 triệu mục. Lý do: khi nhiều mục cùng khóa, PostgreSQL gộp thành một mục "khóa + danh sách `ctid`" (posting list), tiết kiệm chỗ.

> ✅ **Tự kiểm tra 3:** (a) Trong cây đồ chơi cuối mục 3.5, chèn 27 thì cây thay đổi thế nào? (b) Chèn tiếp 22, rồi 23? (c) Vì sao `WHERE id > 65` không cần đọc lá trái?
> <details><summary>Đáp án</summary>(a) 27 < 30 → lá trái `[10 20 25]` còn chỗ → `[10 20 25 27]`. Gốc không đổi. (b) 22: lá trái đầy, tách `[10 20 22 25 27]` thành `[10 20 22]` và `[25 27]`, đẩy 25 lên gốc → gốc `[25 | 30 | 60]` (3 khóa, còn chỗ). 23: 23 < 25 → lá `[10 20 22]` → `[10 20 22 23]`. (c) Gốc nói khóa ≥ 60 nằm ở con phải; đi thẳng xuống lá `[60 70]`, lấy 70, rồi theo liên kết sang phải (hết).</details>

---

## 4. Có index rồi, khi nào PostgreSQL dùng nó?

### 4.1. Ba cách đọc

| Cách | Làm gì | Tốt khi |
|---|---|---|
| **Seq Scan** | Đọc mọi trang heap, lọc từng dòng | Lấy một **phần lớn** bảng, hoặc bảng nhỏ |
| **Index Scan** | Đi B-tree, với **mỗi** khóa khớp thì nhảy sang heap đọc dòng | Lấy **rất ít** dòng |
| **Bitmap Index Scan → Bitmap Heap Scan** | Đi B-tree, gom **mọi** `ctid` khớp thành một bitmap theo trang, rồi đọc các trang heap **theo thứ tự trang**, mỗi trang một lần | Lấy **vừa phải**, hoặc dòng khớp nằm rải rác |
| **Index Only Scan** | Chỉ đọc index, không đụng heap (mục 6) | Index chứa đủ mọi cột cần |

Bitmap là cách "chữa" nhược điểm đọc ngẫu nhiên của Index Scan: thay vì nhảy qua lại giữa các trang heap theo thứ tự khóa, nó sắp lại theo thứ tự trang rồi mới đọc.

### 4.2. Selectivity: tỉ lệ dòng được chọn

**Selectivity** (độ chọn lọc) là tỉ lệ dòng thỏa điều kiện. Planner ước lượng nó từ **thống kê** mà lệnh `ANALYZE` thu thập (phân bố giá trị mỗi cột, lưu trong `pg_stats`).

Thử trên 1 triệu ghế, có index riêng trên `event_id` và trên `status`, truy vấn `SELECT * ... WHERE ...`:

| Điều kiện | Số dòng khớp | Tỉ lệ | Plan PostgreSQL chọn | Trang heap phải đọc |
|---|---|---|---|---|
| `event_id = 42` | 500 | 0,05% | Index Scan | ~6 |
| `status = 'HELD'` | ~20.000 | 2% | Bitmap Heap Scan | 9.059 / 10.710 |
| `status = 'AVAILABLE'` | ~380.000 | 38% | Bitmap Heap Scan | **10.710 / 10.710** (cả bảng) |
| `event_id <> 42` | 999.500 | ~100% | Seq Scan | 10.710 |

Vì sao chỉ 2% mà đã đọc gần hết bảng? 20.000 ghế `HELD` rải trên **9.059** trang heap khác nhau (đo được: `Heap Blocks: exact=9059`), vì mỗi trang chứa ~93 ghế đủ mọi trạng thái. Index Scan sẽ đọc ngẫu nhiên ~20.000 lần; bitmap gom lại thành ~9.000 lần đọc theo thứ tự trang, nhưng vẫn gần bằng đọc cả bảng.

Với `AVAILABLE` (38%), đo cả hai cách trên máy thử: Bitmap Heap Scan đọc **cả 10.710 trang heap cộng thêm 328 trang index**, chạy 132 ms; ép Seq Scan (`SET enable_bitmapscan = off`) đọc 10.710 trang, chạy 128 ms. Index không giúp gì. Bạn có thể tự hỏi vì sao planner vẫn chọn bitmap: hai phương án có chi phí ước lượng sát nhau, và ước lượng chỉ là ước lượng. (Riêng `SELECT count(*)` thì PostgreSQL dùng Index Only Scan, vì index `status` nhỏ hơn bảng nhiều và không cần cột nào khác.)

Bài học: **index trên cột có ít giá trị khác nhau (như `status` với 3 giá trị) một mình hầu như không giúp lấy dòng.** Nó chỉ có ích khi giá trị cần tìm thật hiếm và nằm tập trung, hoặc khi đi kèm một cột chọn lọc khác trong index nhiều cột (mục 5), hoặc dưới dạng partial index (mục 7.2).

### 4.3. Correlation: thứ tự vật lý cũng quan trọng

`pg_stats.correlation` cho biết thứ tự vật lý của dòng trong heap khớp với thứ tự giá trị của cột đến mức nào (1 là khớp hoàn toàn). Trong dữ liệu thử, ghế được chèn theo sự kiện nên `event_id` có correlation = 1: 500 ghế của sự kiện 42 nằm gọn trong ~6 trang heap liền nhau, Index Scan chỉ đọc 12 trang tổng cộng. Còn `status` có correlation ~0,34: các dòng cùng trạng thái rải khắp nơi. Cùng một số dòng khớp, cột có correlation cao rẻ hơn nhiều khi đọc qua index.

---

## 5. Index nhiều cột (composite)

### 5.1. Trực giác: danh bạ điện thoại

Danh bạ giấy sắp theo **(họ, tên)**. Tìm "Nguyễn Văn An" rất nhanh. Tìm mọi người họ "Nguyễn" cũng nhanh: một đoạn liền nhau. Nhưng tìm mọi người **tên** "An" thì danh bạ vô dụng: "An" nằm rải rác trong mọi họ.

### 5.2. Bên trong: lá được sắp thế nào

Index `CREATE INDEX idx_seats_event_status ON seats (event_id, status);` sắp mục theo `event_id` trước, **trong cùng `event_id`** mới sắp theo `status`. Một đoạn lá trông như sau:

| event_id | status | ctid |
|---|---|---|
| 41 | BOOKED | ... |
| 41 | HELD | ... |
| **42** | **AVAILABLE** | (4,7) |
| **42** | **AVAILABLE** | (4,9) |
| **42** | **AVAILABLE** | ... |
| 42 | BOOKED | ... |
| 42 | HELD | ... |
| 43 | AVAILABLE | ... |

| Truy vấn | Vùng cần đọc trong index | Hiệu quả |
|---|---|---|
| `event_id = 42 AND status = 'AVAILABLE'` | Một đoạn **liền nhau** (in đậm) | ✅ Tốt nhất |
| `event_id = 42` | Một đoạn liền nhau (mọi dòng 42) | ✅ Tốt |
| `event_id BETWEEN 40 AND 45` | Một đoạn liền nhau | ✅ Tốt |
| `status = 'HELD'` | Rải rác trong **mọi** `event_id` | ⚠️ Xem 5.4 |

Đây là **quy tắc tiền tố trái** (leftmost prefix): index `(a, b, c)` phục vụ hiệu quả điều kiện trên `a`, `(a, b)`, `(a, b, c)`. Điều kiện chỉ trên `b` hoặc `c` thì không có đoạn liền nhau nào để đọc.

### 5.3. Thứ tự cột: bằng trước, khoảng sau

Truy vấn lịch sử mua vé: `WHERE customer_id = 'u42' AND created_at >= '2027-02-01'`. Hai lựa chọn:

**Index `(customer_id, created_at)`:** mọi booking của u42 nằm liền nhau, **đã sắp theo thời gian** bên trong. Đi xuống tới (u42, 2027-02-01), quét ngang tới khi hết u42. Chỉ đọc đúng các dòng cần.

**Index `(created_at, customer_id)`:** mọi booking từ 01/02 trở đi nằm liền nhau, nhưng của **mọi khách**. Phải quét cả đoạn đó (có thể hàng trăm nghìn mục) và lọc `customer_id = 'u42'` từng mục một.

Quy tắc: **cột so sánh bằng (`=`) đứng trước, cột so sánh khoảng (`<`, `>`, `BETWEEN`) hoặc cột sắp xếp đứng sau.** Sau cột khoảng đầu tiên, các cột tiếp theo không còn giúp thu hẹp vùng quét nữa (chỉ lọc được trong index).

### 5.4. Index nhiều cột cũng bỏ được bước Sort

```sql
SELECT b.id, e.name, b.total_amount, b.created_at
FROM bookings b JOIN events e ON e.id = b.event_id
WHERE b.customer_id = 'u42' AND b.status = 'CONFIRMED'
ORDER BY b.created_at DESC
LIMIT 10;
```

Với index `(customer_id, created_at DESC)`, dòng đọc ra từ index **đã đúng thứ tự** `ORDER BY`, nên plan không còn nút `Sort`, và `LIMIT 10` có thể dừng sau 10 dòng đầu. Plan trước và sau index này được phân tích từng dòng ở mục 9.

### 5.5. Thiếu cột đầu: PostgreSQL 18 có "skip scan"

Với index `(status, event_id)` và truy vấn chỉ có `event_id = 42` (thiếu cột đầu), hai phiên bản cho kết quả khác nhau trên cùng dữ liệu:

| Phiên bản | Plan | Số trang đọc |
|---|---|---|
| PostgreSQL 17 | Index Scan nhưng phải đọc **gần hết index** để lọc `event_id` | ~880 |
| PostgreSQL 18 | **Skip scan**: với mỗi giá trị của `status` (chỉ có 3), nhảy thẳng tới `(status, 42)` | ~34 |

Skip scan (mới từ PostgreSQL 18) chỉ hiệu quả khi cột đầu có **ít** giá trị khác nhau. Với index `(event_id, status)` (2.000 giá trị `event_id`) và điều kiện chỉ trên `status`, PostgreSQL 18 vẫn phải đọc gần hết index. Đừng thiết kế index dựa vào skip scan; hãy đặt cột thật sự dùng để lọc lên đầu.

> ✅ **Tự kiểm tra 5:** index `(event_id, status, seat_no)`. Truy vấn nào thu hẹp được vùng quét tới cột nào? (a) `event_id = 1 AND seat_no = 5` (b) `event_id = 1 AND status = 'AVAILABLE' AND seat_no > 10` (c) `status = 'AVAILABLE' AND seat_no = 5` (d) `event_id > 1 AND status = 'HELD'`
> <details><summary>Đáp án</summary>(a) Thu hẹp theo `event_id`; `seat_no` không liền sau (thiếu `status`) nên chỉ được lọc trong đoạn của event 1. (b) Thu hẹp theo cả ba cột: hai cột bằng rồi một cột khoảng. (c) Thiếu cột đầu: trước PG18 không thu hẹp được; PG18 có thể skip scan nếu `event_id` ít giá trị (ở đây 2.000 giá trị, không lợi). (d) Thu hẹp theo `event_id > 1` (khoảng); `status` sau cột khoảng chỉ còn lọc trong index (PG18 có thể nhảy qua từng giá trị `event_id`, nhưng không nên trông vào).</details>

---

## 6. Covering index và Index Only Scan

### 6.1. Ý tưởng

Index Scan vẫn phải nhảy sang heap để lấy các cột không có trong index. Nếu index **chứa đủ mọi cột** mà truy vấn cần, PostgreSQL có thể trả lời **chỉ từ index**: **Index Only Scan**.

Ví dụ đếm ghế theo trạng thái của một sự kiện: chỉ cần `event_id` và `status`, đều có trong `idx_seats_event_status`:

```
GroupAggregate  (cost=0.42..15.64 rows=3 width=16) (actual time=0.076..0.117 rows=3.00 loops=1)
  Group Key: status
  ->  Index Only Scan using idx_seats_event_status on seats  (cost=0.42..13.12 rows=497 width=8) (actual time=0.046..0.075 rows=500.00 loops=1)
        Index Cond: (event_id = 42)
        Heap Fetches: 0
        Buffers: shared hit=4 read=3
```

7 trang, không đụng heap (`Heap Fetches: 0`). Thêm nữa, vì index đã sắp theo `status` trong mỗi `event_id`, gom nhóm không cần sắp xếp (`GroupAggregate` đọc thẳng các nhóm liền nhau).

### 6.2. `INCLUDE`: thêm cột "đi kèm" không dùng để tìm

Sơ đồ ghế trống cần thêm `row_letter`, `seat_no`. Thêm chúng vào cuối khóa cũng được, nhưng PostgreSQL 11+ có cách gọn hơn:

```sql
CREATE INDEX idx_seats_event_status_cov
  ON seats (event_id, status) INCLUDE (row_letter, seat_no);
```

Cột trong `INCLUDE` chỉ nằm ở **lá**, không tham gia sắp xếp hay chỉ đường. Kết quả:

```
Index Only Scan using idx_seats_event_status_cov on seats  (cost=0.42..8.19 rows=188 width=6) (actual time=0.041..0.071 rows=183.00 loops=1)
  Index Cond: ((event_id = 42) AND (status = 'AVAILABLE'::text))
  Heap Fetches: 0
  Buffers: shared hit=1 read=4
```

Lưu ý: nếu truy vấn chọn `code` (cột sinh, không có trong index), plan quay về Index Scan thường. Covering index chỉ "covering" cho **đúng tập cột** nó chứa. Đây là một lý do để không viết `SELECT *`.

### 6.3. Bên trong: vì sao đôi khi "Index Only" vẫn đọc heap?

Do MVCC ([G4.06](06-transaction.md)), một mục trong index không cho biết dòng đó có **nhìn thấy được** với transaction hiện tại hay không (có thể là phiên bản cũ đã bị xóa). PostgreSQL giữ một **visibility map**: mỗi trang heap một bit "mọi dòng trong trang này đều nhìn thấy được với mọi người". Bit bật thì khỏi đọc heap; bit tắt thì phải đọc heap để kiểm tra, và đó là một **Heap Fetch**.

Thử nghiệm trên máy thử:

| Thời điểm | Heap Fetches |
|---|---|
| Ngay sau khi nạp dữ liệu và `VACUUM` | 0 |
| Sau khi `UPDATE` 20 ghế của sự kiện 42 | 192 (các trang bị sửa mất bit "all-visible") |
| Sau khi `VACUUM` dọn xong | 0 |

`VACUUM` (thường do autovacuum tự chạy) là thứ bật lại các bit này. Bảng bị cập nhật liên tục (như `seats` lúc mở bán) thì Index Only Scan kém hiệu quả hơn trên giấy.

### 6.4. Cái giá

`idx_seats_event_status` nặng 7 MB. Bản covering thêm hai cột nặng **39 MB**: index có `INCLUDE` không dùng được deduplication (mục 3.6), và mỗi mục to hơn. Covering index đáng giá cho truy vấn **rất nóng** (gọi hàng nghìn lần mỗi giây), không phải cho mọi truy vấn.

---

## 7. Các loại index khác cần biết

### 7.1. Unique index: vừa nhanh vừa là ràng buộc

```sql
UNIQUE (event_id, row_letter, seat_no)    -- trong schema mẫu
```

PostgreSQL thực thi `UNIQUE` và `PRIMARY KEY` **bằng một B-tree index**. Nó chặn hai ghế A1 trong cùng sự kiện, **và** phục vụ luôn truy vấn `WHERE event_id = ?` (cột đầu). Trước khi tạo index `(event_id)` riêng, kiểm tra xem đã có index nào bắt đầu bằng `event_id` chưa.

### 7.2. Partial index: chỉ index phần dữ liệu cần

Job hết hạn hold chỉ quan tâm hold `ACTIVE`, mà chúng chỉ chiếm ~1% bảng `holds`:

```sql
CREATE INDEX idx_holds_active_expiry ON holds (expires_at) WHERE status = 'ACTIVE';
```

| | Index đầy đủ `(expires_at)` | Partial `WHERE status = 'ACTIVE'` |
|---|---|---|
| Kích thước (200.000 hold) | 4,4 MB | **64 KB** |
| Truy vấn hết hạn | phải lọc thêm `status` | Index Scan, đã đúng thứ tự `expires_at` |

Điều kiện để planner dùng partial index: `WHERE` của truy vấn phải **kéo theo** điều kiện của index (cách chắc chắn nhất là chép y nguyên `status = 'ACTIVE'` vào truy vấn). Truy vấn `WHERE expires_at <= ...` không kèm `status = 'ACTIVE'` sẽ **không** dùng được nó, vì index thiếu các hold khác trạng thái. Đây là phiên bản database của min-heap theo `expiresAt` ở SEAT-03 ([G0.09](../gd0-nen-tang/09-heap.md)).

Partial **unique** index còn là công cụ ràng buộc mạnh: "một ghế chỉ có tối đa một vé `VALID`":

```sql
CREATE UNIQUE INDEX uq_ticket_valid_seat ON tickets (seat_id) WHERE status = 'VALID';
```

Vé `VOID` cũ không bị ràng buộc, nên ghế đã hủy vẫn bán lại được. [G4.06](06-transaction.md) dùng index này làm lớp bảo vệ cuối chống bán trùng.

### 7.3. Expression index

```sql
CREATE INDEX idx_events_lower_name ON events (lower(name));
-- dùng được cho: WHERE lower(name) = 'rock night'
```

Index lưu **kết quả của biểu thức**, nên truy vấn phải dùng **đúng biểu thức đó**. Hàm trong expression index phải là `IMMUTABLE` (cùng đầu vào luôn cho cùng kết quả). Ví dụ `CREATE INDEX ON bookings ((created_at::date))` bị từ chối với lỗi `functions in index expression must be marked IMMUTABLE`, vì đổi `timestamptz` sang `date` phụ thuộc múi giờ của phiên làm việc.

### 7.4. Các loại không phải B-tree

| Loại | Dùng cho | Ví dụ TicketHub |
|---|---|---|
| **Hash** | Chỉ `=` | Hiếm khi hơn B-tree đáng kể; ít dùng |
| **GIN** | Giá trị "chứa nhiều phần tử": full-text, `jsonb`, mảng, trigram (`pg_trgm`) | Tìm sự kiện theo từ khóa bất kỳ trong tên (`LIKE '%rock%'`) |
| **GiST** | Dữ liệu hình học, khoảng (range), tìm "gần nhất" | Chặn hai sự kiện trùng giờ trên cùng sân khấu (exclusion constraint) |
| **BRIN** | Bảng rất lớn, giá trị tăng theo thứ tự vật lý (thời gian) | Bảng log/audit hàng trăm triệu dòng theo `created_at`; index chỉ vài trăm KB |

---

## 8. Khi nào index KHÔNG được dùng

Đây là phần bạn sẽ dùng nhiều nhất khi điều tra "đã tạo index rồi mà vẫn chậm". Mỗi dòng dưới đây đều được kiểm chứng bằng `EXPLAIN` trên dữ liệu thử.

| # | Tình huống | Ví dụ | Vì sao | Sửa |
|---|---|---|---|---|
| 1 | **Hàm hoặc phép tính bọc cột** | `WHERE created_at::date = '2027-01-15'`, `WHERE date_trunc('day', created_at) = ...` | Index sắp theo `created_at`, không theo kết quả của hàm | Viết thành khoảng: `created_at >= '2027-01-15' AND created_at < '2027-01-16'` (plan đổi từ Seq Scan sang Index Only Scan); hoặc expression index |
| 2 | **Ép kiểu trên cột** | `WHERE customer_id::int = 42` | Cùng lý do với 1 | Ép kiểu **giá trị**, không ép cột: `customer_id = '42'`. Trong Java, truyền tham số đúng kiểu |
| 3 | **`LIKE` có `%` ở đầu** | `name LIKE '%42%'` | Không biết bắt đầu từ đâu trong cây đã sắp | GIN + `pg_trgm`, hoặc full-text search |
| 4 | **`LIKE 'tiền tố%'` với collation không phải `C`** | `name LIKE 'Event 42%'` trên index thường, database dùng `en_US.utf8` | Thứ tự sắp theo ngôn ngữ không khớp với so sánh từng byte mà `LIKE` cần | Tạo index với `text_pattern_ops`: `CREATE INDEX ON events (name text_pattern_ops)`. Plan cho thấy PostgreSQL đổi `LIKE` thành khoảng `name ~>=~ 'Event 42' AND name ~<~ 'Event 43'` |
| 5 | **Chọn quá nhiều dòng** | `event_id <> 42`, hay `status = 'AVAILABLE'` (38%) | Dòng khớp có mặt ở gần như mọi trang; dùng index cũng phải đọc cả bảng (mục 4.2) | Không phải lỗi. Thêm cột chọn lọc hơn vào điều kiện/index |
| 6 | **Bảng quá nhỏ** | Bảng `seats` 14 dòng của G4.04: kể cả `WHERE id = 3` cũng là Seq Scan | Cả bảng nằm trong 1 trang; đọc index tốn hơn | Không phải lỗi. Đừng kết luận "index không chạy" khi test trên dữ liệu nhỏ |
| 7 | **`OR` giữa cột có index và cột không có** | `customer_id = 'u42' OR total_amount = 0` | Nhánh không có index buộc phải quét cả bảng | Có index cho **cả hai** cột thì PostgreSQL ghép bằng `BitmapOr`; hoặc tách thành `UNION` |
| 8 | **Điều kiện phủ định** (`<>`, `NOT IN`) | `event_id <> 42` | B-tree tìm được một giá trị hay một khoảng, không tìm được "mọi thứ trừ X"; thường lại khớp gần hết bảng | Đặt lại câu hỏi theo điều kiện dương |
| 9 | **Thiếu cột đầu của index nhiều cột** | Index `(event_id, status)`, điều kiện chỉ `status` | Không có đoạn liền nhau (mục 5.2) | Index với thứ tự cột khác; PG18 có skip scan cho cột đầu ít giá trị |
| 10 | **Thống kê cũ** | Vừa chèn 90.000 ghế cho một sự kiện mới, chưa `ANALYZE` | Planner ước lượng 544 dòng, thực tế 90.000 | `ANALYZE ten_bang` (autovacuum thường tự làm, nhưng có độ trễ) |

**Mẹo điều tra:** muốn biết "nếu dùng index thì chậm hơn thật không?", trong **phiên làm việc của bạn** chạy `SET enable_seqscan = off;` rồi `EXPLAIN ANALYZE` lại. Planner sẽ tránh Seq Scan nếu có cách khác. So sánh hai con số thời gian. Đây chỉ là công cụ thí nghiệm, **không bao giờ** đặt trong cấu hình production.

---

## 9. Đọc `EXPLAIN ANALYZE` từng dòng

### 9.1. EXPLAIN và EXPLAIN ANALYZE

| Lệnh | Làm gì |
|---|---|
| `EXPLAIN câu_lệnh` | Chỉ **lập kế hoạch**, in plan với các con số **ước lượng**. Không chạy |
| `EXPLAIN ANALYZE câu_lệnh` | **Chạy thật**, in thêm số liệu **thực tế** |
| `EXPLAIN (ANALYZE, BUFFERS) câu_lệnh` | Thêm số trang đã đọc. Từ PostgreSQL 18, `ANALYZE` tự bật `BUFFERS`; bản 17 trở về trước phải ghi rõ |

⚠️ `EXPLAIN ANALYZE` **chạy thật** câu lệnh. Với `UPDATE`/`DELETE`/`INSERT`, bọc trong transaction rồi hủy:

```sql
BEGIN;
EXPLAIN ANALYZE UPDATE seats SET status = 'HELD' WHERE id = 4;
ROLLBACK;
```

### 9.2. Plan minh họa: lịch sử mua vé của một khách

Plan dưới đây được chạy trên dữ liệu thử (300.000 booking, 50.000 khách, PostgreSQL 18), **chỉ mang tính minh họa**: con số trên máy bạn sẽ khác. Truy vấn là câu ở mục 5.4, **chưa có** index trên `customer_id`:

```
 1  Limit  (cost=7349.85..7349.87 rows=6 width=31) (actual time=42.809..42.813 rows=6.00 loops=1)
 2    Buffers: shared hit=2825
 3    ->  Sort  (cost=7349.85..7349.87 rows=6 width=31) (actual time=42.808..42.810 rows=6.00 loops=1)
 4          Sort Key: b.created_at DESC
 5          Sort Method: quicksort  Memory: 25kB
 6          Buffers: shared hit=2825
 7          ->  Nested Loop  (cost=0.28..7349.78 rows=6 width=31) (actual time=0.022..42.763 rows=6.00 loops=1)
 8                Buffers: shared hit=2822
 9                ->  Seq Scan on bookings b  (cost=0.00..7304.00 rows=6 width=29) (actual time=0.013..42.667 rows=6.00 loops=1)
10                      Filter: ((customer_id = 'u42'::text) AND (status = 'CONFIRMED'::text))
11                      Rows Removed by Filter: 299994
12                      Buffers: shared hit=2804
13                ->  Index Scan using events_pkey on events e  (cost=0.28..7.63 rows=1 width=18) (actual time=0.010..0.010 rows=1.00 loops=6)
14                      Index Cond: (id = b.event_id)
15                      Index Searches: 6
16                      Buffers: shared hit=18
17  Planning Time: 0.628 ms
18  Execution Time: 42.900 ms
```

(Số dòng ở đầu do bài thêm vào để tiện tham chiếu; PostgreSQL không in.)

### 9.3. Đọc cấu trúc cây trước

Plan là một **cây**. Mỗi dòng có `->` là một **nút** (node); nút thụt vào sâu hơn là **con**, cung cấp dữ liệu cho nút cha. Đọc **từ trong ra ngoài, từ dưới lên**:

```
Limit (1)                     ← lấy tối đa 10 dòng
 └─ Sort (3)                  ← sắp theo created_at DESC
     └─ Nested Loop (7)       ← nối booking với event
         ├─ Seq Scan bookings (9)       ← nguồn ngoài: tìm booking của u42
         └─ Index Scan events (13)      ← nguồn trong: với MỖI booking, tìm event
```

Dữ liệu chảy từ lá lên gốc: Seq Scan tìm 6 booking → Nested Loop ghép mỗi booking với event của nó → Sort sắp → Limit cắt.

### 9.4. Giải thích từng dòng

**Dòng 9, `Seq Scan on bookings b`:** đọc tuần tự toàn bộ bảng `bookings`.

- `cost=0.00..7304.00`: chi phí **ước lượng**, đơn vị tùy ý (xấp xỉ "số lần đọc một trang tuần tự"). Số đầu là **chi phí khởi động** (trước khi trả dòng đầu tiên), số sau là **tổng chi phí** để trả hết dòng. Seq Scan không cần chuẩn bị nên khởi động bằng 0.
  Con số được tính theo công thức của planner. Với bảng `seats` ở mục 2.2 (10.710 trang, 1 triệu dòng, một điều kiện lọc), bạn tính lại được đúng `23210.00`:
  `10.710 trang × seq_page_cost 1.0 + 1.000.000 dòng × cpu_tuple_cost 0.01 + 1.000.000 × cpu_operator_cost 0.0025 = 10.710 + 10.000 + 2.500 = 23.210`.
- `rows=6`: planner **ước lượng** có 6 dòng ra khỏi nút. `width=29`: độ rộng trung bình mỗi dòng (byte).
- `actual time=0.013..42.667`: thời gian **thật**, tính bằng mili giây: dòng đầu tiên ra sau 0,013 ms, dòng cuối cùng ra sau 42,667 ms. Đây là nút tốn gần hết thời gian của cả truy vấn.
- `rows=6.00`: số dòng **thật** (PostgreSQL 18 in kèm phần thập phân vì đây là **trung bình mỗi vòng**; bản cũ in số nguyên). Ước lượng 6, thực tế 6: thống kê tốt.
- `loops=1`: nút này chạy 1 lần.
- **Dòng 10 `Filter:`** điều kiện được kiểm tra **sau khi** đọc dòng (không phải dùng để tìm).
- **Dòng 11 `Rows Removed by Filter: 299994`:** đọc 300.000 dòng để giữ 6. **Đây là dấu hiệu thiếu index rõ nhất.**
- **Dòng 12 `Buffers: shared hit=2804`:** đọc 2.804 trang, tất cả đều **có sẵn** trong bộ nhớ đệm của PostgreSQL (`hit`). Nếu có `read=...` nghĩa là phải lấy từ hệ điều hành/đĩa. `dirtied`/`written` là trang bị sửa/ghi ra.

**Dòng 13, `Index Scan using events_pkey on events e`:** với mỗi booking, tìm event theo khóa chính.

- `loops=6`: nút này chạy **6 lần**, mỗi lần cho một dòng từ Seq Scan.
- `actual time=0.010..0.010` và `rows=1.00` là **trung bình mỗi vòng**. Tổng thời gian thật ≈ 0,010 × 6 = 0,06 ms. **Luôn nhân với `loops`** khi đánh giá nút trong vòng lặp. Một nút "0,05 ms" với `loops=100000` là 5 giây.
- `Index Cond: (id = b.event_id)`: điều kiện được dùng **để tìm trong index** (khác `Filter`).
- `Index Searches: 6` (mới từ PostgreSQL 18): số lần đi xuống B-tree.
- `Buffers: shared hit=18`: 6 lần × 3 trang (gốc, lá index, trang heap).

**Dòng 7, `Nested Loop`:** với mỗi dòng của con thứ nhất (bên ngoài), chạy con thứ hai (bên trong). Hợp lý ở đây vì bên ngoài chỉ có 6 dòng và bên trong có index. Nếu bên ngoài có 100.000 dòng thì planner thường chọn Hash Join.

**Dòng 3–5, `Sort`:** sắp 6 dòng theo `created_at DESC`. `cost=7349.85..7349.87`: **chi phí khởi động gần bằng tổng chi phí**, vì Sort phải nhận **hết** dữ liệu đầu vào mới trả được dòng đầu tiên. `Sort Method: quicksort Memory: 25kB`: sắp trong RAM. Nếu thấy `external merge Disk: ...` nghĩa là dữ liệu vượt `work_mem` (mặc định 4 MB), phải ghi đĩa tạm.

**Dòng 1, `Limit`:** cắt lấy 10 dòng đầu. Ở đây chỉ có 6.

**Dòng 17–18:** `Planning Time` là thời gian lập kế hoạch; `Execution Time` là thời gian chạy (chưa gồm thời gian gửi kết quả qua mạng). Thời gian của nút gốc (`Limit`, 42,8 ms) xấp xỉ `Execution Time`.

**Kết luận đọc plan:** 42,7 / 42,9 ms nằm ở Seq Scan dòng 9, lọc bỏ 299.994 dòng. Cần index trên `customer_id`. Vì còn `ORDER BY created_at DESC`, chọn `(customer_id, created_at DESC)` để bỏ luôn Sort.

### 9.5. Sau khi tạo index

```sql
CREATE INDEX idx_bookings_customer_created ON bookings (customer_id, created_at DESC);
```

```
Limit  (cost=0.70..74.27 rows=6 width=31) (actual time=0.043..0.057 rows=6.00 loops=1)
  Buffers: shared hit=24 read=3
  ->  Nested Loop  (cost=0.70..74.27 rows=6 width=31) (actual time=0.042..0.056 rows=6.00 loops=1)
        ->  Index Scan using idx_bookings_customer_created on bookings b  (cost=0.42..28.50 rows=6 width=29) (actual time=0.036..0.043 rows=6.00 loops=1)
              Index Cond: (customer_id = 'u42'::text)
              Filter: (status = 'CONFIRMED'::text)
              Index Searches: 1
              Buffers: shared hit=6 read=3
        ->  Index Scan using events_pkey on events e  (cost=0.28..7.63 rows=1 width=18) (actual time=0.001..0.001 rows=1.00 loops=6)
              Index Cond: (id = b.event_id)
Execution Time: 0.084 ms
```

| | Trước | Sau |
|---|---|---|
| Trang đọc | 2.825 | 27 |
| Thời gian | 42,9 ms | 0,084 ms |
| Nút `Sort` | Có | **Không còn**: index đã trả dòng đúng thứ tự |

Để ý dòng `Filter: (status = 'CONFIRMED')`: `status` không có trong index nên vẫn phải lọc sau khi đọc heap. Với 6 dòng thì không đáng kể. Nếu đa số booking của khách bị hủy, mới cần nghĩ tới việc thêm `status` vào index.

### 9.6. Bảng tra nhanh các nút và dấu hiệu

| Thấy gì | Nghĩa là gì | Làm gì |
|---|---|---|
| `Seq Scan` trên bảng lớn + `Rows Removed by Filter` rất lớn | Thiếu index phù hợp | Thêm index theo điều kiện lọc |
| `rows=` ước lượng lệch thực tế 10 lần trở lên | Thống kê cũ hoặc điều kiện khó ước lượng | `ANALYZE`; xem lại điều kiện |
| Nút trong vòng lặp có `loops` rất lớn | Nested Loop với bên ngoài quá nhiều dòng | Kiểm tra index ở cột nối; xem ước lượng có sai không |
| `Sort` với `external merge Disk` | Sắp xếp tràn ra đĩa | Index đúng thứ tự `ORDER BY`, hoặc giảm dữ liệu phải sắp |
| `Index Only Scan` với `Heap Fetches` lớn | Visibility map chưa cập nhật | Kiểm tra autovacuum |
| `Bitmap Heap Scan` với `Heap Blocks: lossy=...` | Bitmap quá lớn so với `work_mem`, phải kiểm tra lại cả trang | Thường chấp nhận được; cân nhắc index chọn lọc hơn |
| `Gather` + `Parallel Seq Scan`, `Workers Launched: 2` | Quét song song nhiều tiến trình; `rows` mỗi worker là trung bình, `loops=3` gồm 2 worker + tiến trình chính | Song song giúp nhanh hơn nhưng vẫn là đọc cả bảng |

Khi plan dài hàng trăm dòng, dán vào **explain.dalibo.com** hoặc **explain.depesz.com** để xem dạng cây có tô màu nút chậm.

---

## 10. Cái giá của index

### 10.1. Ghi chậm hơn

Mỗi `INSERT` phải chèn vào **mọi** index của bảng. Mỗi `UPDATE` thường tạo một phiên bản dòng mới (MVCC), và phiên bản mới cần mục mới trong index. Bảng có 6 index thì một lần ghi dòng thành 7 lần ghi cấu trúc.

**HOT update (Heap-Only Tuple):** nếu `UPDATE` **không đổi cột nào có trong index** (B-tree và các loại thông thường) và trang heap còn chỗ, PostgreSQL đặt phiên bản mới ngay trong trang đó và **không phải sửa index nào**. Hệ quả thực tế cho TicketHub: index chứa `status` (như `(event_id, status)`) làm **mọi** lần đổi trạng thái ghế mất khả năng HOT. Lúc mở bán, `status` đổi hàng nghìn lần mỗi giây. Đó là đánh đổi phải đo, không đoán.

### 10.2. Tốn chỗ, tốn bộ nhớ đệm

Index chiếm đĩa và, quan trọng hơn, chiếm chỗ trong bộ nhớ đệm (`shared_buffers`, page cache), đẩy dữ liệu khác ra ngoài. Index không ai dùng là chi phí thuần.

```sql
-- index chưa từng được dùng kể từ lần reset thống kê
SELECT indexrelname, idx_scan FROM pg_stat_user_indexes WHERE idx_scan = 0;
```

(Cẩn thận: index chỉ dùng cho báo cáo cuối tháng, hoặc index phục vụ ràng buộc `UNIQUE`, vẫn cần dù `idx_scan` thấp.)

### 10.3. Tạo index trên bảng đang chạy

`CREATE INDEX` thường **chặn mọi lệnh ghi** vào bảng cho tới khi xong (đọc vẫn được). Bảng `seats` lớn ở production thì dùng:

```sql
CREATE INDEX CONCURRENTLY idx_seats_event_status ON seats (event_id, status);
```

Chậm hơn (quét bảng hai lần) nhưng không chặn ghi. Không chạy được bên trong transaction block, và nếu thất bại sẽ để lại index ở trạng thái `INVALID` phải xóa đi tạo lại. Chi tiết khi viết migration ở [G4.08](08-migration.md).

### 10.4. Khóa ngoại không tự có index

PostgreSQL tự tạo index cho `PRIMARY KEY` và `UNIQUE`, nhưng **không** tự tạo cho cột khóa ngoại (`REFERENCES`). `tickets.booking_id` không có index thì (a) truy vấn "vé của booking X" phải quét cả bảng, và (b) xóa một booking phải quét cả `tickets` để kiểm tra ràng buộc. Hầu hết cột khóa ngoại cần index.

---

## 11. Tìm truy vấn chậm ở production

Đừng đoán; đo.

| Công cụ | Cho biết | Ghi chú |
|---|---|---|
| `pg_stat_statements` (extension đi kèm PostgreSQL) | Mỗi **dạng** câu SQL: số lần gọi, tổng thời gian, thời gian trung bình | Phải thêm vào `shared_preload_libraries` và khởi động lại |
| `log_min_duration_statement = 200ms` | Ghi log mọi câu chạy lâu hơn 200 ms | Đặt ngưỡng hợp lý, quá thấp thì log ngập |
| `auto_explain` | Tự ghi **plan** của câu chạy chậm vào log | Biết plan thật lúc sự cố, không phải plan lúc bạn thử lại |
| Metrics độ trễ DB ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)) | Xu hướng theo thời gian | |

Sắp theo **tổng thời gian** (`total_exec_time`), không theo thời gian trung bình. Một câu 2 ms gọi 5 triệu lần mỗi ngày (10.000 giây) đáng tối ưu hơn một câu 30 giây chạy một lần mỗi đêm.

---

## 12. Luyện tập

### 12.1. Chuẩn bị dữ liệu lớn

Dùng PostgreSQL trong Docker như [G4.04](04-sql.md). Tạo database mới `CREATE DATABASE big; \c big`, dán **phần tạo bảng** (các lệnh `CREATE TABLE`) trong phụ lục G4.04, **bỏ** dòng `UNIQUE (event_id, row_letter, seat_no)` trong bảng `seats` (để tự thí nghiệm index), rồi chạy script sinh dữ liệu dưới đây (mất khoảng 1 phút):

```sql
INSERT INTO venues SELECT g, 'Venue ' || g, 'City ' || (g % 10) FROM generate_series(1, 50) g;
INSERT INTO zones  SELECT v * 2 - 1, v, 'VIP', 1500000 FROM generate_series(1, 50) v;
INSERT INTO zones  SELECT v * 2, v, 'Standard', 800000 FROM generate_series(1, 50) v;
INSERT INTO events SELECT g, 1 + (g % 50), 'Event ' || g,
                          timestamptz '2027-01-01 20:00+07' + g * interval '1 hour'
                   FROM generate_series(1, 2000) g;

-- 2.000 sự kiện × 500 ghế (20 hàng A..T × 25 ghế) = 1.000.000 ghế
INSERT INTO seats (id, event_id, zone_id, row_letter, seat_no, status)
SELECT (e - 1) * 500 + r * 25 + n, e,
       CASE WHEN r < 4 THEN (1 + (e % 50)) * 2 - 1 ELSE (1 + (e % 50)) * 2 END,
       chr(65 + r), n,
       CASE WHEN random() < 0.60 THEN 'BOOKED' WHEN random() < 0.05 THEN 'HELD' ELSE 'AVAILABLE' END
FROM generate_series(1, 2000) e, generate_series(0, 19) r, generate_series(1, 25) n;

-- 200.000 hold, 1% ACTIVE
INSERT INTO holds SELECT g, 1 + (g % 2000), 'u' || (g % 50000), 1 + (g % 4),
       CASE WHEN g % 100 = 0 THEN 'ACTIVE' WHEN g % 3 = 0 THEN 'EXPIRED' ELSE 'CONFIRMED' END,
       timestamptz '2027-02-01 20:00+07' + g * interval '1 second'
FROM generate_series(1, 200000) g;

-- 300.000 booking của 50.000 khách
INSERT INTO bookings SELECT g, 1 + (g % 2000), 'u' || (g % 50000), NULL,
       CASE WHEN g % 20 = 0 THEN 'CANCELLED' ELSE 'CONFIRMED' END,
       800000 * (1 + g % 3), timestamptz '2027-01-01 00:00+07' + g * interval '37 seconds'
FROM generate_series(1, 300000) g;

VACUUM ANALYZE;
```

Để plan dễ đọc lúc mới học, tắt quét song song trong phiên của bạn: `SET max_parallel_workers_per_gather = 0;`. Vì dữ liệu có `random()`, số đếm của bạn sẽ lệch vài phần trăm so với bài.

### 12.2. Các bài

Với mỗi bài: chạy `EXPLAIN (ANALYZE, BUFFERS)` **trước**, dự đoán plan **sau** khi thêm index, rồi kiểm chứng.

| Bài | Việc | Kết quả mong đợi (hình dạng, không phải số ms) |
|---|---|---|
| 1 | `SELECT code, status FROM seats WHERE event_id = 42` không có index; tính tay `cost` tổng của Seq Scan từ `relpages`, `reltuples` trong `pg_class` | Seq Scan, `Rows Removed by Filter` ≈ 999.500; cost khớp công thức ở mục 9.4 |
| 2 | Tạo index phù hợp nhất cho bài 1 và cho `... WHERE event_id = 42 AND status = 'AVAILABLE'` cùng lúc (một index) | `(event_id, status)`; cả hai câu là Index Scan, buffers giảm từ ~10.700 xuống dưới 30 |
| 3 | Viết lại `WHERE created_at::date = '2027-01-15'` trên `bookings` để dùng được index `(created_at)` | Seq Scan → Index (Only) Scan với `Index Cond` là khoảng |
| 4 | Truy vấn job hết hạn: hold `ACTIVE` có `expires_at <= '2027-02-02 20:00+07'`, sắp theo `expires_at`. Thiết kế index nhỏ nhất có thể | Partial index; không còn nút `Sort`; kích thước vài chục KB |
| 5 | `SELECT row_letter, seat_no FROM seats WHERE event_id = 42 AND status = 'AVAILABLE'` chạy bằng Index Only Scan | `INCLUDE (row_letter, seat_no)`; `Heap Fetches: 0` sau `VACUUM` |
| 6 | `UPDATE seats SET version = version + 1 WHERE event_id = 42 AND seat_no = 1;` rồi chạy lại bài 5. Giải thích `Heap Fetches`. Chạy `VACUUM seats;` rồi thử lại | `Heap Fetches` > 0 ngay sau UPDATE, về 0 sau VACUUM (nếu chưa về 0, xem lời giải) |
| 7 | Chèn 90.000 ghế cho sự kiện mới 9999, **không** `ANALYZE`, xem ước lượng `rows` của `WHERE event_id = 9999`; rồi `ANALYZE seats` và xem lại | Ước lượng vài trăm so với thực tế 90.000; sau `ANALYZE` khớp |

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** `SELECT relpages, reltuples FROM pg_class WHERE relname = 'seats';` Có một điều kiện lọc, nên mỗi dòng tốn thêm một `cpu_operator_cost`.
- **Bài 3:** cận dưới bao gồm (`>=`), cận trên loại trừ (`<`). Đừng dùng `BETWEEN '2027-01-15' AND '2027-01-15 23:59:59'` (bỏ sót phần lẻ giây).
- **Bài 4:** điều kiện `WHERE` của index phải xuất hiện y hệt trong truy vấn.
- **Bài 7:** autovacuum có thể tự `ANALYZE` nếu bạn chèn quá nhiều (mặc định khi số dòng thay đổi vượt 50 + 10% số dòng của bảng). 90.000 trên 1 triệu thì chưa tới ngưỡng.

</details>

<details>
<summary>🔑 Lời giải</summary>

**Bài 1.** Với `relpages = 10710`, `reltuples = 1000000`: `10710 × 1.0 + 1000000 × 0.01 + 1000000 × 0.0025 = 23210`. Plan in `cost=0.00..23210.00`. Nếu số trang của bạn khác (do `random()` và cách nạp dữ liệu), công thức vẫn khớp với số của bạn.

**Bài 2.**

```sql
CREATE INDEX idx_seats_event_status ON seats (event_id, status);
```

Một index phục vụ cả hai câu nhờ quy tắc tiền tố trái. Không cần thêm index `(event_id)` riêng: nó chỉ tốn thêm chỗ và làm ghi chậm hơn.

**Bài 3.**

```sql
CREATE INDEX idx_bookings_created ON bookings (created_at);
SELECT count(*) FROM bookings
WHERE created_at >= '2027-01-15' AND created_at < '2027-01-16';
```

Lưu ý: chuỗi `'2027-01-15'` được hiểu theo múi giờ của phiên (`timezone`). Ở ứng dụng, tính hai mốc trong Java (`LocalDate` + `ZoneId` → `Instant`) rồi truyền vào tham số, để không phụ thuộc cấu hình phiên.

**Bài 4.**

```sql
CREATE INDEX idx_holds_active_expiry ON holds (expires_at) WHERE status = 'ACTIVE';
SELECT id FROM holds
WHERE status = 'ACTIVE' AND expires_at <= '2027-02-02 20:00+07'
ORDER BY expires_at;
```

Plan: `Index Scan using idx_holds_active_expiry`, `Index Cond: (expires_at <= ...)`, không có `Sort`. Index ~64 KB so với ~4,4 MB nếu index cả bảng.

**Bài 5.**

```sql
CREATE INDEX idx_seats_event_status_cov ON seats (event_id, status) INCLUDE (row_letter, seat_no);
```

**Bài 6.** `UPDATE` tạo phiên bản dòng mới, các trang heap liên quan mất bit "all-visible" trong visibility map, nên Index Only Scan phải đọc heap để kiểm tra (Heap Fetches). `VACUUM` bật lại bit. Nếu ngay sau `VACUUM` vẫn còn Heap Fetches: khi số dòng chết rất ít, `VACUUM` có thể bỏ qua bước dọn index để tiết kiệm (log `VACUUM (VERBOSE)` ghi "index scan bypassed"), nên trang chưa được đánh dấu all-visible. `VACUUM (INDEX_CLEANUP ON) seats;` ép làm đủ. Ở production, autovacuum sẽ dọn trong các lượt sau; đây là chi tiết vận hành, không phải lỗi của bạn.

**Bài 7.** Trước `ANALYZE`, planner chỉ biết thống kê cũ (sự kiện 9999 chưa tồn tại), nên đoán vài trăm dòng như mọi `event_id` khác. Với câu đơn giản này plan vẫn đúng, nhưng trong câu có JOIN, ước lượng sai 100 lần có thể làm planner chọn Nested Loop chạy 90.000 vòng thay vì Hash Join. Bài học: sau khi nạp dữ liệu lớn (import, migration), chạy `ANALYZE`.

</details>

---

## 13. Áp dụng vào TicketHub (M3)

### 13.1. Quyết định 1: index nào cho bảng nào?

Bắt đầu từ **truy vấn thật** của M3 (xem G4.04, mục áp dụng), không phải từ "cột nào quan trọng":

| Truy vấn | Index đề xuất | Lý do |
|---|---|---|
| Sơ đồ ghế: `WHERE event_id = ?` | **Đã có** nhờ `UNIQUE (event_id, row_letter, seat_no)` | Cột đầu là `event_id`; đã sắp sẵn theo hàng, số |
| Ghế trống của sự kiện, đếm theo trạng thái | `(event_id, status)`, cân nhắc `INCLUDE` | Đo trước: index chứa `status` làm mất HOT update (mục 10.1) |
| Job hết hạn hold | Partial `holds (expires_at) WHERE status = 'ACTIVE'` | Nhỏ, đã sắp theo thời gian hết hạn |
| Lịch sử mua vé của khách | `bookings (customer_id, created_at DESC)` | Bằng trước, sắp xếp sau; bỏ Sort |
| Vé của một booking | `tickets (booking_id)` | Khóa ngoại không tự có index |
| Một ghế chỉ có một vé hợp lệ | Partial unique `tickets (seat_id) WHERE status = 'VALID'` | Ràng buộc, không chỉ để tăng tốc ([G4.06](06-transaction.md)) |
| Tìm sự kiện theo tên | `events (lower(name) text_pattern_ops)` cho tiền tố; GIN `pg_trgm` nếu cần tìm giữa chuỗi | Chọn theo yêu cầu thật của UI |

### 13.2. Quyết định 2: ghi lý do vào migration

Mỗi index nằm trong một file migration ([G4.08](08-migration.md)) với một dòng chú thích: phục vụ truy vấn nào, đo được gì. Ví dụ:

```sql
-- V7__idx_bookings_customer_created.sql
-- Phục vụ GET /customers/{id}/bookings (ORDER BY created_at DESC LIMIT 20).
-- Đo trên dữ liệu thử 300k booking: Seq Scan 43 ms → Index Scan 0,08 ms, bỏ được Sort.
CREATE INDEX CONCURRENTLY idx_bookings_customer_created
  ON bookings (customer_id, created_at DESC);
```

(Lưu ý: `CREATE INDEX CONCURRENTLY` không chạy trong transaction; Flyway cần cấu hình cho phép migration đó chạy ngoài transaction. Bạn sẽ gặp lại ở G4.08.)

### 13.3. Quyết định 3: kiểm tra plan ở đâu?

| Cách | Ưu | Nhược |
|---|---|---|
| Chạy `EXPLAIN ANALYZE` bằng tay, dán kết quả vào PR | Đơn giản, người review thấy ngay | Dễ quên khi sửa truy vấn sau này |
| Test tích hợp (Testcontainers, [G5.03](../gd5-kiem-thu/03-integration-test.md)) chạy `EXPLAIN (FORMAT JSON)` và khẳng định "không có Seq Scan trên `seats`" | Bắt được hồi quy | Dữ liệu test nhỏ → planner chọn Seq Scan hợp lý (mục 8, dòng 6); phải nạp đủ dữ liệu hoặc chỉ kiểm tra vài truy vấn quan trọng |
| `pg_stat_statements` + cảnh báo ở staging/production (M6) | Đo trên dữ liệu thật | Phát hiện muộn |

Đề xuất cho M3–M4: bằng tay trong PR cho mọi truy vấn mới; ở M8 (load test) bật `pg_stat_statements` và `auto_explain` trên môi trường thử tải.

### 13.4. Checklist trong PR có truy vấn mới

```markdown
### Truy vấn và index
- [ ] Đã chạy `EXPLAIN (ANALYZE, BUFFERS)` trên dữ liệu đủ lớn (dán plan bên dưới)
- [ ] Không có Seq Scan trên bảng lớn với `Rows Removed by Filter` lớn
- [ ] `rows` ước lượng không lệch quá 10 lần so với thực tế
- [ ] Index mới có lý do ghi trong migration; đã cân nhắc ảnh hưởng tới ghi (HOT, số index)
- [ ] Không bọc cột bằng hàm/ép kiểu trong WHERE
```

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| "Index mọi cột cho chắc" | Mỗi index làm chậm mọi lần ghi và tốn bộ nhớ đệm | Index theo truy vấn thật, đo trước và sau |
| Thêm index `(a)` khi đã có `(a, b)` | Trùng lặp; `(a, b)` đã phục vụ điều kiện trên `a` | Kiểm tra index sẵn có, kể cả index của `UNIQUE` |
| Thứ tự cột composite sai | Cột khoảng đứng trước làm cột sau chỉ còn lọc | Bằng trước, khoảng/sắp xếp sau |
| Index cột ít giá trị (`status`) một mình | Chọn quá nhiều dòng, planner bỏ qua | Ghép với cột chọn lọc, hoặc partial index cho giá trị hiếm |
| `WHERE date(created_at) = ?`, `WHERE col::int = ?` | Hàm/ép kiểu trên cột làm index vô dụng | Viết thành khoảng; ép kiểu giá trị |
| `LIKE '%abc%'` với B-tree | Không có tiền tố để tìm | GIN `pg_trgm` hoặc full-text |
| Quên index cho khóa ngoại | Truy vấn và xóa ở bảng cha quét cả bảng con | Thêm index cho cột FK |
| Kết luận "index không chạy" khi test trên 10 dòng | Bảng nhỏ thì Seq Scan rẻ hơn thật | Thử với dữ liệu cỡ thật |
| `EXPLAIN ANALYZE DELETE ...` trên dữ liệu thật | `ANALYZE` chạy thật câu lệnh | Bọc trong `BEGIN; ... ROLLBACK;` |
| Đọc `actual time` của nút trong vòng lặp mà quên `loops` | Thời gian là trung bình mỗi vòng | Nhân với `loops` |
| `CREATE INDEX` thường trên bảng lớn ở production | Chặn ghi suốt thời gian tạo | `CREATE INDEX CONCURRENTLY` |

---

## 15. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Vì sao database dùng B-tree mà không dùng cây nhị phân cân bằng?</summary>

Dữ liệu nằm trên đĩa, đơn vị đọc là trang (8 KB ở PostgreSQL). Chi phí chính là số trang phải đọc, không phải số phép so sánh. B-tree đặt hàng trăm khóa vào một nút = một trang, nên fan-out vài trăm, cây chỉ 3–4 tầng cho hàng triệu tới hàng tỷ dòng. Cây nhị phân cần ~20–30 tầng, mỗi tầng một lần đọc ngẫu nhiên. Thêm nữa, B+tree nối các lá theo thứ tự nên quét khoảng và `ORDER BY` chỉ cần đi ngang.

</details>

<details>
<summary><b>Q2.</b> Đã có index trên cột trong WHERE mà PostgreSQL vẫn Seq Scan. Bạn điều tra thế nào?</summary>

Chạy `EXPLAIN (ANALYZE, BUFFERS)`. Kiểm tra lần lượt: (1) điều kiện có bọc cột bằng hàm/ép kiểu không; (2) `LIKE` có `%` đầu hoặc collation không hợp; (3) truy vấn chọn bao nhiêu % bảng, nếu nhiều thì Seq Scan là đúng; (4) bảng có nhỏ không; (5) `rows` ước lượng có lệch xa thực tế không, nếu có thì `ANALYZE`; (6) index nhiều cột có thiếu cột đầu không; (7) có `OR` với cột không có index không. Để so sánh, thử `SET enable_seqscan = off` trong phiên của mình và đo lại, nhưng không đặt cấu hình này ở production.

</details>

<details>
<summary><b>Q3.</b> Index <code>(a, b)</code> và <code>(b, a)</code> khác nhau thế nào? Chọn ra sao?</summary>

Index sắp theo cột đầu, rồi cột thứ hai trong mỗi giá trị của cột đầu. `(a, b)` phục vụ điều kiện trên `a` hoặc `a` và `b`; `(b, a)` phục vụ `b` hoặc `b` và `a`. Chọn theo truy vấn: cột luôn có điều kiện bằng đứng trước; cột có điều kiện khoảng hoặc dùng cho `ORDER BY` đứng sau. Nếu cả hai đều luôn dùng `=`, đặt cột cũng được dùng một mình ở truy vấn khác lên trước. PostgreSQL 18 có skip scan giúp trường hợp thiếu cột đầu khi cột đầu có ít giá trị, nhưng không nên thiết kế dựa vào nó.

</details>

<details>
<summary><b>Q4.</b> Covering index là gì? Vì sao Index Only Scan đôi khi vẫn đọc bảng?</summary>

Index chứa mọi cột truy vấn cần (trong khóa hoặc qua `INCLUDE`), nên trả lời được chỉ từ index. Nhưng do MVCC, index không biết một mục có nhìn thấy được với transaction hiện tại không. PostgreSQL tra visibility map: trang heap được đánh dấu "all-visible" thì bỏ qua heap, không thì phải đọc heap kiểm tra (Heap Fetches). Bảng cập nhật nhiều mà VACUUM chưa kịp chạy thì Index Only Scan mất lợi thế.

</details>

<details>
<summary><b>Q5.</b> Trong <code>EXPLAIN ANALYZE</code>, <code>cost</code> và <code>actual time</code> khác nhau thế nào? <code>loops</code> ảnh hưởng ra sao?</summary>

`cost=a..b` là ước lượng của planner, đơn vị tùy ý (dựa trên `seq_page_cost`, `random_page_cost`, `cpu_tuple_cost`...); `a` là chi phí trước khi trả dòng đầu, `b` là tổng. `actual time=x..y` là mili giây thật, cũng là thời điểm dòng đầu và dòng cuối, nhưng **tính trung bình mỗi vòng**; `rows` thật cũng là trung bình mỗi vòng. Tổng thời gian của nút ≈ `y × loops`. So sánh `rows` ước lượng với thực tế để phát hiện thống kê sai.

</details>

<details>
<summary><b>Q6.</b> Index có hại không? Khi nào nên xóa index?</summary>

Có: mỗi index làm chậm `INSERT/UPDATE/DELETE`, ngăn HOT update nếu chứa cột hay bị cập nhật, tốn đĩa và bộ nhớ đệm, và làm VACUUM lâu hơn. Xóa khi `pg_stat_user_indexes.idx_scan` bằng 0 trong khoảng thời gian đủ dài (có tính các job định kỳ), khi bị một index khác bao trùm (ví dụ `(a)` khi đã có `(a, b)`), trừ index phục vụ ràng buộc `UNIQUE`/`PRIMARY KEY`.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt

- Bảng là heap các trang 8 KB, dòng có địa chỉ `ctid`. Không index thì Seq Scan đọc mọi trang.
- B-tree: mỗi nút là một trang chứa hàng trăm khóa; lá chứa (khóa, `ctid`), đã sắp, nối nhau; cây cao lên ở gốc nên luôn cân bằng. 1 triệu dòng ≈ 3 tầng.
- Index chỉ có lợi khi chọn **ít** dòng (selectivity thấp); thứ tự vật lý (correlation) cũng ảnh hưởng. Bitmap Heap Scan ở giữa Index Scan và Seq Scan.
- Composite: quy tắc tiền tố trái; **bằng trước, khoảng/sắp xếp sau**; index đúng thứ tự bỏ được `Sort`.
- Covering (`INCLUDE`) → Index Only Scan, phụ thuộc visibility map/VACUUM. Partial, expression, unique (cũng là ràng buộc).
- Index không được dùng khi: hàm/ép kiểu trên cột, `LIKE '%..'`, chọn quá nhiều, bảng nhỏ, `OR` với cột không index, thiếu cột đầu, thống kê cũ.
- `EXPLAIN (ANALYZE, BUFFERS)`: đọc cây từ trong ra; so `rows` ước lượng với thật; nhân `actual time` với `loops`; tìm `Rows Removed by Filter` lớn.
- Index có giá: ghi chậm, mất HOT, tốn chỗ; tạo bằng `CONCURRENTLY` ở production; FK không tự có index.

### 16.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Kích thước trang mặc định của PostgreSQL? | 8 KB |
| `ctid` là gì? | Địa chỉ vật lý (trang, vị trí) của một phiên bản dòng |
| Vì sao B-tree thấp? | Fan-out hàng trăm khóa mỗi trang |
| Lá B+tree nối nhau để làm gì? | Quét khoảng, `ORDER BY` bằng cách đi ngang |
| Quy tắc thứ tự cột composite? | Bằng trước, khoảng/sắp xếp sau; tiền tố trái |
| `INCLUDE` khác thêm cột vào khóa thế nào? | Chỉ nằm ở lá, không tham gia sắp xếp/tìm kiếm |
| `Heap Fetches` > 0 trong Index Only Scan nghĩa là? | Trang heap chưa all-visible; phải đọc heap kiểm tra |
| `cost=0.00..23210.00`: hai số là gì? | Chi phí khởi động và tổng chi phí (ước lượng) |
| `loops=6` thì tổng thời gian nút? | `actual time` (cuối) × 6 |
| Vì sao `WHERE created_at::date = ?` không dùng index `created_at`? | Hàm/ép kiểu trên cột; viết thành khoảng |
| HOT update là gì? | UPDATE không đổi cột có index, đặt phiên bản mới cùng trang, khỏi sửa index |

### 16.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người quản lý kho: **"Vì sao có sổ tra cứu thì tìm hàng nhanh, nhưng nhập hàng lại chậm hơn, và vì sao khi cần kiểm kê 40% kho thì bỏ sổ đi, đi từng kệ còn nhanh hơn?"** Nếu bạn nói trôi chảy được cả ba vế, bạn đã nắm bài.

### 16.4. Luyện thêm

- use-the-index-luke.com: làm bài kiểm tra 5 câu ở trang chủ ("3-minute test") trước và sau khi học bài này.
- Lặp lại các bài ở mục 12 trên PostgreSQL 17 và 18, so sánh mục 5.5 (skip scan).

## Đọc thêm

- Markus Winand, *SQL Performance Explained* (bản web miễn phí: use-the-index-luke.com): chương 1 "Anatomy of an Index", chương 2 "The Where Clause" (index nhiều cột, hàm trên cột).
- Tài liệu PostgreSQL: chương "Indexes" (đặc biệt "Multicolumn Indexes", "Index-Only Scans and Covering Indexes", "Partial Indexes", "Indexes on Expressions"); chương "Performance Tips" → "Using EXPLAIN".
- Tài liệu PostgreSQL: mục "B-Tree Indexes" → "Implementation" (deduplication, cấu trúc trang); file `src/backend/access/nbtree/README` trong mã nguồn PostgreSQL (thuật toán Lehman–Yao).
- Ghi chú phát hành PostgreSQL 18 (mục skip scan cho B-tree, `EXPLAIN ANALYZE` tự bật `BUFFERS`).
- explain.dalibo.com, explain.depesz.com: xem plan dạng trực quan.
