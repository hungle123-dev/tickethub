# G0.11 — Đồ thị: BFS, DFS, Dijkstra

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (SEAT-09) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2 giờ · Áp dụng SEAT-09: 1–2 buổi |
| **Cần biết trước** | [G0.04 Big-O](04-big-o.md) · [G0.05 Mảng 2 chiều](05-mang-danh-sach.md) · [G0.06 Stack và queue](06-stack-queue.md) · [G0.07 Hash map](07-hash-map-set.md) (bảng `parent`) · [G0.09 Heap](09-heap.md) (cho Dijkstra) |
| **Dùng cho** | **SEAT-09** chỉ đường từ cửa vào đến ghế (chính) · kiểm tra sơ đồ sân hợp lệ · thứ tự build module (M2) · phát hiện deadlock (CONC-02) |
| **Roadmap** | GĐ0 — Cấu trúc dữ liệu: graph · Giải thuật: BFS/DFS |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Mô hình hóa** một bài toán thật (sơ đồ sân, phụ thuộc giữa các module) thành đồ thị: đâu là đỉnh, đâu là cạnh, có hướng hay không, có trọng số hay không.
2. **Chọn cách biểu diễn** (ma trận kề, danh sách kề, lưới ngầm) và tính được bộ nhớ của từng cách cho sơ đồ sân của TicketHub.
3. **Mô phỏng bằng tay** BFS từng bước trên lưới: trạng thái queue và bảng khoảng cách sau mỗi bước, rồi **dựng lại đường đi** bằng bảng `parent`.
4. **Giải thích vì sao** BFS cho đường ngắn nhất khi mọi bước có giá như nhau, và vì sao nó **sai** khi các bước có giá khác nhau.
5. **Mô phỏng và cài** Dijkstra bằng `PriorityQueue` với kỹ thuật bỏ qua mục cũ (xóa lười, như ở G0.09).
6. Dùng **DFS** để kiểm tra sơ đồ, phát hiện chu trình và sắp thứ tự build.
7. **Thiết kế** SEAT-09 (định dạng file sân, nơi đặt code, test case) và bảo vệ được các lựa chọn của mình.

## Bản đồ bài học

```
 1. Bài toán SEAT-09 ──► 2. Đồ thị là gì ──► 3. Biểu diễn ──► 4. Sân thành đồ thị
                                                                    │
   7. Dựng lại đường đi ◄── 6. Vì sao BFS đúng ◄── 5. BFS từng bước ◄┘
          │
          ▼
   8. Có trọng số: BFS sai ──► 9. Dijkstra từng bước ──► 10. DFS
                                                              │
   13. Áp dụng SEAT-09 ◄── 12. Luyện tập ◄── 11. Độ phức tạp ◄┘
          │
          ▼
   14. Sai lầm hay gặp ──► 15. Phỏng vấn ──► 16. Ôn tập
```

---

## 1. Bài toán: khách đứng ở cửa, ghế A3 ở đâu?

### 1.1. Tình huống

Tối 01/03/2027, Rock Night. Khách cầm vé ghế **A3** bước vào cổng. Sân tối, ghế đông, có cột chắn tầm nhìn. Nhân viên soát vé gõ lệnh:

```
seat path <eventId> A3
```

và muốn thấy ngay một đường đi **ngắn nhất** in lên sơ đồ. Theo [SEAT-09](../../TicketHub-M0-Backlog.md):

- Sân là lưới gồm ghế, lối đi và vật cản, nhập từ file text.
- Tìm đường ngắn nhất bằng **BFS**, **chỉ đi qua lối đi**.
- In đường đi lên sơ đồ.
- (Mở rộng) lối đi có trọng số khác nhau thì dùng **Dijkstra**, so sánh hai thuật toán.

Đây là sơ đồ sân nhỏ mà cả bài sẽ dùng. Hàng 0 là sân khấu, hàng 2 là hàng ghế A, hàng 4 là hàng ghế B, cửa vào `E` ở góc dưới bên trái. Có **một cây cột** `#` ở giữa lối đi hàng 3.

```
      cột: 0 1 2 3 4 5 6
 hàng 0    # # # # # # #     ← sân khấu (vật cản)
 hàng 1    . . . . . . .     ← lối đi sát sân khấu
 hàng 2    . S S S S S .     ← hàng ghế A: A1..A5 ở cột 1..5
 hàng 3    . . . # . . .     ← lối đi giữa, có một cây cột ở cột 3
 hàng 4    . S S S S S .     ← hàng ghế B: B1..B5
 hàng 5    E . . . . . .     ← lối đi cuối sân, cửa vào ở cột 0

 Ký hiệu: # vật cản · . lối đi · S ghế · E cửa vào
```

Ta viết vị trí theo dạng `(hàng, cột)`. Ghế A3 là `(2,3)`, cửa là `(5,0)`.

### 1.2. Cách "ngây thơ" thứ nhất: cứ đi thẳng về phía ghế

Ý tưởng tự nhiên nhất: mỗi bước, đi sang ô lối đi nào **gần ghế hơn** (tính theo số hàng + số cột còn cách). Một người không có bản đồ thường làm vậy.

```
 E(5,0) → (4,0) → (3,0) → (3,1) → (3,2) → ?
                                           (3,3) là cột. Ô trên (2,2) là ghế A2,
                                           không được đi xuyên. Ô dưới (4,2) là ghế B2.
                                           Chỉ còn quay lại (3,1), mà ô đó xa ghế hơn → kẹt.
```

Cách này **không đảm bảo gì cả**: gặp vật cản là có thể kẹt, và kể cả khi tới nơi, đường đi cũng chưa chắc ngắn nhất.

### 1.3. Cách "ngây thơ" thứ hai: thử mọi đường

Liệt kê mọi đường không đi lặp ô, chọn đường ngắn nhất. Chắc chắn đúng, nhưng số đường tăng theo **hàm mũ**. Mình đếm thử bằng code số đường không lặp ô nối hai góc đối diện của một lưới trống:

| Lưới | 3×3 | 4×4 | 5×5 | 6×6 |
|---|---|---|---|---|
| Số đường | 12 | 184 | 8.512 | **1.262.816** |

Mới 36 ô đã hơn một triệu đường. Sân thật của TicketHub có thể tới vài nghìn ô.

### 1.4. Ý tưởng then chốt

Ta không cần biết **mọi** đường. Ta chỉ cần biết, với mỗi ô, **khoảng cách ngắn nhất từ cửa tới nó**. Nếu đã biết mọi ô cách cửa d bước, thì các ô cách cửa d + 1 bước chính là những hàng xóm **chưa thăm** của chúng. Lan dần từng "vòng" như vậy, mỗi ô chỉ cần xét **một lần**. Đó là BFS. Nó tốn thời gian tỉ lệ với **số ô**, không phải số đường.

> 💬 **Nói thật:** SEAT-09 là story `P2`. Sân ở M0 nhỏ, cách nào chạy cũng nhanh. Ta vẫn học kỹ vì đồ thị xuất hiện khắp nơi về sau: thứ tự build module, phát hiện deadlock giữa các lock (CONC-02), các service gọi nhau ở M8. Đây cũng là chủ đề phỏng vấn rất phổ biến.

---

## 2. Đồ thị là gì

### 2.1. Trực giác: bản đồ xe buýt

Mở bản đồ tuyến xe buýt của thành phố. Mỗi **trạm** là một chấm. Hai trạm liền nhau trên một tuyến được nối bằng một **đoạn**. Bạn không quan tâm đường cong ra sao, hai bên có nhà cửa gì; bạn chỉ quan tâm **trạm nào nối với trạm nào**, và có thể là **mất bao lâu**.

Đó chính là đồ thị: bỏ hết chi tiết, chỉ giữ **các điểm** và **các mối nối**.

### 2.2. Định nghĩa

**Đồ thị** (graph) gồm:

- Tập **đỉnh** (vertex, còn gọi là node): các "điểm". Ví dụ: một ô lối đi, một trạm xe, một module Maven.
- Tập **cạnh** (edge): mỗi cạnh nối hai đỉnh. Ví dụ: hai ô lối đi kề nhau; module `cli` phụ thuộc module `application`.

Ký hiệu: **V** là số đỉnh, **E** là số cạnh. Mọi độ phức tạp trong bài đều viết theo V và E.

| Khái niệm | Nghĩa | Ví dụ |
|---|---|---|
| **Vô hướng** (undirected) | Cạnh đi được cả hai chiều | Hai ô lối đi kề nhau |
| **Có hướng** (directed) | Cạnh chỉ đi một chiều, vẽ bằng mũi tên | `cli → application`: cli dùng application, không có chiều ngược lại |
| **Có trọng số** (weighted) | Mỗi cạnh có một con số "giá" | Đi qua lối sát sân khấu mất 3 giây mỗi ô vì đông người |
| **Hàng xóm** (neighbor) | Các đỉnh nối trực tiếp với một đỉnh | Hàng xóm đi được của ô `(3,1)` là `(3,0)` và `(3,2)` |
| **Bậc** (degree) | Số cạnh gắn với một đỉnh | Một ô trên lưới có bậc tối đa 4 |
| **Đường đi** (path) | Dãy đỉnh, hai đỉnh liền nhau có cạnh nối | `(5,0) → (4,0) → (3,0)` |
| **Chu trình** (cycle) | Đường đi quay về đỉnh xuất phát | `a → b → a` trong phụ thuộc module là lỗi |
| **Liên thông** (connected) | Từ một đỉnh đi được tới mọi đỉnh khác | Sân hợp lệ: từ cửa tới được mọi ghế |

### 2.3. Đồ thị trong TicketHub, bây giờ và sau này

| Ở đâu | Đỉnh | Cạnh | Loại |
|---|---|---|---|
| SEAT-09 sơ đồ sân | Ô lối đi, cửa, ghế đích | Hai ô kề nhau theo 4 hướng | Vô hướng, không trọng số (bản mở rộng: có trọng số) |
| Module Maven (M2, modular monolith) | Module | `a → b`: a phụ thuộc b | Có hướng, **cấm chu trình** |
| Deadlock (CONC-02) | Thread | `t1 → t2`: t1 chờ lock mà t2 đang giữ | Có hướng; **có chu trình là có deadlock** |
| Các service gọi nhau (M8) | Service | Lời gọi | Có hướng, có trọng số (độ trễ) |

✅ **Tự kiểm tra 2:** Mạng "khách A giới thiệu khách B" để tặng mã giảm giá là đồ thị có hướng hay vô hướng? Có thể có chu trình không, và có nên cho phép không?

<details><summary>Đáp án</summary>

Có hướng: "A giới thiệu B" khác "B giới thiệu A". Về dữ liệu thì chu trình có thể xảy ra (A giới thiệu B, B giới thiệu C, C giới thiệu A). Về nghiệp vụ nên chặn, vì chu trình kiểu này thường là gian lận để "nuôi" mã giảm giá. Kiểm tra chu trình là việc của DFS ở mục 10.

</details>

---

## 3. Biểu diễn đồ thị trong bộ nhớ

Ta lấy một đồ thị nhỏ có trọng số làm ví dụ: các khu vực phía trước sân, trọng số là **số giây đi bộ**. Đồ thị này sẽ dùng lại ở mục 8, 9 và 10.

E là cổng vào, K là quầy soát vé, S là sảnh, H là hành lang bên, C là cầu thang, G là cửa vào khu ghế.

```
              1              2
      E ------------ K ------------ S
      | \                         / | \
     2|   \--------- 4 ---------/  1|   \ 7
      |                             |     \
      H ------------ 4 ------------ C ---- G
                                       2
```

Danh sách cạnh chính xác (vô hướng):

| Cạnh | Giây | | Cạnh | Giây |
|---|---|---|---|---|
| E – K | 1 | | S – C | 1 |
| K – S | 2 | | S – G | 7 |
| E – S | 4 | | H – C | 4 |
| E – H | 2 | | C – G | 2 |

### 3.1. Ma trận kề (adjacency matrix)

Mảng 2 chiều: ô `[u][v]` là trọng số cạnh u–v, hoặc một giá trị đặc biệt nếu không có cạnh.

```
       E  K  S  H  C  G
  E  [ 0  1  4  2  ·  · ]
  K  [ 1  0  2  ·  ·  · ]
  S  [ 4  2  0  ·  1  7 ]
  H  [ 2  ·  ·  0  4  · ]
  C  [ ·  ·  1  4  0  2 ]
  G  [ ·  ·  7  ·  2  0 ]     · = không có cạnh
```

- Hỏi "u và v có nối nhau không": **O(1)**, đọc một ô.
- Liệt kê hàng xóm của u: **O(V)**, phải quét cả hàng, kể cả các ô trống.
- Bộ nhớ: **O(V²)**, bất kể có bao nhiêu cạnh. Với đồ thị vô hướng, ma trận đối xứng qua đường chéo.

### 3.2. Danh sách kề (adjacency list)

Mỗi đỉnh giữ danh sách hàng xóm của nó.

```java
record Edge(String to, int seconds) {}

Map<String, List<Edge>> adj = new HashMap<>();
// E: [K/1, S/4, H/2]
// K: [E/1, S/2]
// S: [E/4, K/2, C/1, G/7]
// ...
```

- Hỏi u–v: **O(bậc của u)**.
- Liệt kê hàng xóm: **O(bậc của u)**, đúng bằng số hàng xóm, không phí.
- Bộ nhớ: **O(V + E)**.

### 3.3. Lưới ngầm (implicit grid)

Với sơ đồ sân, ta **không cần dựng** ma trận hay danh sách nào. Lưới `char[][]` đã chứa đủ thông tin: hàng xóm của ô `(r, c)` là 4 ô xung quanh, tính ra ngay khi cần.

```java
// lên, xuống, trái, phải. Thứ tự này quyết định đường nào được chọn khi có nhiều đường bằng nhau.
static final int[][] DIRS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

for (int[] d : DIRS) {
  int r = cur.row() + d[0];
  int c = cur.col() + d[1];
  // (r, c) là một hàng xóm, nếu nằm trong lưới và đi vào được
}
```

### 3.4. Đặt lên bàn cân với sân thật

Giả sử một sân lớn có 26 hàng ghế (A–Z), mỗi hàng 99 ghế, cộng lối đi xen kẽ: khoảng 60 × 110 = **6.600 ô**.

| Cách | Bộ nhớ cho 6.600 ô | Liệt kê hàng xóm | Hợp khi |
|---|---|---|---|
| Ma trận kề `boolean[V][V]` | 6.600² ≈ **43,6 triệu ô**, khoảng 43 MB (HotSpot dùng 1 byte cho mỗi `boolean` trong mảng) | O(V) = 6.600 | V nhỏ, đồ thị dày, cần hỏi "có cạnh không" thật nhanh |
| Danh sách kề | ≤ 4 cạnh mỗi ô, khoảng **26 nghìn** mục | O(bậc) ≤ 4 | Hầu hết đồ thị thực tế (thưa) |
| **Lưới ngầm** | **Không tốn thêm**, dùng chính lưới có sẵn | O(1), 4 hướng | Bản đồ ô vuông: SEAT-09 |

Kết luận: SEAT-09 dùng **lưới ngầm**. Phụ thuộc module hay đồ thị chờ (deadlock) dùng **danh sách kề**.

✅ **Tự kiểm tra 3:** Đồ thị "ai theo dõi ai" của một mạng xã hội có 1 tỷ người, mỗi người theo dõi trung bình 200 người. Ma trận kề tốn bao nhiêu ô? Danh sách kề khoảng bao nhiêu mục?

<details><summary>Đáp án</summary>

Ma trận: (10⁹)² = 10¹⁸ ô, không máy nào chứa nổi. Danh sách kề: 10⁹ × 200 = 2 × 10¹¹ mục. Vẫn lớn (phải chia ra nhiều máy) nhưng nhỏ hơn ma trận 5 triệu lần. Đồ thị thực tế gần như luôn **thưa** (E nhỏ hơn rất nhiều so với V²), nên danh sách kề là lựa chọn mặc định.

</details>

---

## 4. Biến sơ đồ sân thành đồ thị

Trước khi chạy thuật toán, phải trả lời rõ: **ô nào là đỉnh, khi nào hai ô có cạnh?**

| Ô | Đi vào được không? | Lý do |
|---|---|---|
| `.` lối đi | Được | Đây là chỗ để đi |
| `E` cửa vào | Được | Điểm xuất phát |
| `#` vật cản | Không | Sân khấu, cột, tường |
| `S` ghế **khác** | **Không** | Backlog yêu cầu "chỉ đi qua lối đi"; không ai trèo qua ghế người khác |
| `S` ghế **đích** | **Được, và chỉ là bước cuối** | Đường đi phải kết thúc ở ghế của khách |

Quy tắc gọn: **một ô đi vào được nếu nó là lối đi, là cửa, hoặc chính là ghế đích.** Hai ô có cạnh nếu chúng kề nhau theo 4 hướng (không đi chéo) và ô đến đi vào được.

```java
record Cell(int row, int col) {}

static boolean canEnter(char[][] grid, Cell cell, Cell goal) {
  char ch = grid[cell.row()][cell.col()];
  return ch == '.' || ch == 'E' || cell.equals(goal);
}
```

Hệ quả: ghế A3 `(2,3)` có bốn ô kề là `(1,3)` lối đi, `(3,3)` **cột**, `(2,2)` ghế A2, `(2,4)` ghế A4. Vậy chỉ vào được A3 từ **phía trước**, qua `(1,3)`. Cây cột quan trọng chính vì thế.

> **Vì sao không đi chéo?** Đi chéo giữa hai ghế là lách qua một khe không có thật. Muốn đi chéo thì thêm 4 hướng chéo vào `DIRS`, nhưng phải chặn trường hợp "cắt góc" qua hai ô vật cản. Ở M0 giữ 4 hướng cho đơn giản.

---

## 5. BFS: lan như sóng nước

### 5.1. Trực giác

Ném một hòn đá xuống ao. Sóng lan ra **từng vòng**: vòng 1 gồm mọi điểm cách tâm 1 đơn vị, vòng 2 cách 2 đơn vị... Sóng chạm bờ ở đâu **đầu tiên** thì đó là chỗ gần tâm nhất.

**BFS** (Breadth-First Search, duyệt theo chiều rộng) làm đúng như vậy: thăm hết các ô cách cửa 1 bước, rồi hết các ô cách 2 bước, rồi 3 bước... Công cụ để giữ thứ tự "vòng trong trước, vòng ngoài sau" là **queue** (hàng đợi FIFO, [G0.06](06-stack-queue.md)): ô nào được phát hiện trước thì được xử lý trước.

### 5.2. Thuật toán

1. Đặt khoảng cách của cửa bằng 0, cho cửa vào queue. Mọi ô khác có khoảng cách −1 (chưa thăm).
2. Khi queue còn phần tử: lấy ô đầu queue ra, gọi là `cur`.
   - Nếu `cur` là đích: xong.
   - Với mỗi hàng xóm `n` của `cur` (theo thứ tự lên, xuống, trái, phải): nếu `n` nằm trong lưới, đi vào được và **chưa thăm**, thì đặt `dist[n] = dist[cur] + 1`, ghi `parent[n] = cur`, rồi cho `n` vào cuối queue.
3. Queue rỗng mà chưa gặp đích: **không có đường**.

Chú ý: ta **đánh dấu đã thăm ngay khi cho vào queue**, không đợi tới lúc lấy ra. Mục 14 giải thích vì sao.

### 5.3. Mô phỏng từng bước: từ cửa `(5,0)` tới A3 `(2,3)`

Mỗi dòng là một lần lấy ra khỏi queue. Cột "Thêm vào" chỉ ghi các hàng xóm **mới** (đi vào được và chưa thăm).

| Bước | Lấy ra | Thêm vào (khoảng cách mới) | Queue sau bước |
|---|---|---|---|
| 1 | (5,0) d=0 | (4,0), (5,1) với d=1 | (4,0) (5,1) |
| 2 | (4,0) d=1 | (3,0) d=2 | (5,1) (3,0) |
| 3 | (5,1) d=1 | (5,2) d=2 | (3,0) (5,2) |
| 4 | (3,0) d=2 | (2,0), (3,1) với d=3 | (5,2) (2,0) (3,1) |
| 5 | (5,2) d=2 | (5,3) d=3 | (2,0) (3,1) (5,3) |
| 6 | (2,0) d=3 | (1,0) d=4 | (3,1) (5,3) (1,0) |
| 7 | (3,1) d=3 | (3,2) d=4 | (5,3) (1,0) (3,2) |
| 8 | (5,3) d=3 | (5,4) d=4 | (1,0) (3,2) (5,4) |
| 9 | (1,0) d=4 | (1,1) d=5 | (3,2) (5,4) (1,1) |
| 10 | (3,2) d=4 | **không có gì**: trên là ghế A2, dưới là ghế B2, phải là cột | (5,4) (1,1) |
| 11 | (5,4) d=4 | (5,5) d=5 | (1,1) (5,5) |
| 12 | (1,1) d=5 | (1,2) d=6 | (5,5) (1,2) |
| 13 | (5,5) d=5 | (5,6) d=6 | (1,2) (5,6) |
| 14 | (1,2) d=6 | (1,3) d=7 | (5,6) (1,3) |
| 15 | (5,6) d=6 | (4,6) d=7 | (1,3) (4,6) |
| 16 | (1,3) d=7 | **(2,3) d=8** (ghế đích, ở ô dưới), (1,4) d=8 | (4,6) (2,3) (1,4) |
| 17 | (4,6) d=7 | (3,6) d=8 | (2,3) (1,4) (3,6) |
| 18 | **(2,3) d=8** | Là đích → dừng | |

Để ý hai điều:

- **Khoảng cách trong queue không bao giờ giảm**, và queue chỉ chứa tối đa hai "vòng" liền nhau (sau bước 4: d = 2, 3, 3). Đây là chìa khóa của chứng minh ở mục 6.
- Ở bước 10, ô `(3,2)` là **ngõ cụt** vì cây cột. Cách "đi thẳng về phía ghế" ở mục 1.2 kẹt đúng ở đây. BFS không kẹt, vì sóng vẫn đang lan theo các hướng khác.

### 5.4. Bảng khoảng cách

Lúc dừng (số là khoảng cách từ cửa; ký tự là ô chưa thăm hoặc không đi được):

```
      0  1  2  3  4  5  6
 0    #  #  #  #  #  #  #
 1    4  5  6  7  8  .  .
 2    3  S  S  8  S  S  .
 3    2  3  4  #  .  .  8
 4    1  S  S  S  S  S  7
 5    0  1  2  3  4  5  6
```

Nếu không dừng sớm mà cho BFS chạy hết (truyền vào một đích không tồn tại), ta có khoảng cách tới **mọi** ô đi được. Lúc này hàng 2 chỉ còn chữ S, vì không ghế nào là đích:

```
      0  1  2  3  4  5  6
 0    #  #  #  #  #  #  #
 1    4  5  6  7  8  9 10
 2    3  S  S  S  S  S  9
 3    2  3  4  # 10  9  8
 4    1  S  S  S  S  S  7
 5    0  1  2  3  4  5  6
```

Từ bảng này bạn trả lời được ngay nhiều câu hỏi. Tới ghế A5 `(2,5)`: hai ô kề là `(1,5)` và `(3,5)`, đều có khoảng cách 9, nên A5 cách cửa 10 bước. Tới ghế B3 `(4,3)`: chỉ vào được từ `(5,3)` (khoảng cách 3), nên 4 bước.

### 5.5. Code

```java
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** BFS trên lưới sân. Trả bảng parent; khoảng cách ghi vào mảng dist truyền vào. O(rows × cols). */
static Map<Cell, Cell> bfs(char[][] grid, Cell start, Cell goal, int[][] dist) {
  int rows = grid.length;
  int cols = grid[0].length;
  for (int[] row : dist) {
    Arrays.fill(row, -1); // -1 = chưa thăm
  }
  Map<Cell, Cell> parent = new HashMap<>();
  Deque<Cell> queue = new ArrayDeque<>();
  dist[start.row()][start.col()] = 0;
  queue.offer(start);

  while (!queue.isEmpty()) {
    Cell cur = queue.poll();
    if (cur.equals(goal)) {
      break;
    }
    for (int[] d : DIRS) {
      int r = cur.row() + d[0];
      int c = cur.col() + d[1];
      if (r < 0 || r >= rows || c < 0 || c >= cols) {
        continue; // ra ngoài lưới
      }
      Cell next = new Cell(r, c);
      if (!canEnter(grid, next, goal) || dist[r][c] != -1) {
        continue; // không đi vào được, hoặc đã thăm
      }
      dist[r][c] = dist[cur.row()][cur.col()] + 1; // đánh dấu NGAY khi thêm vào queue
      parent.put(next, cur);
      queue.offer(next);
    }
  }
  return parent;
}
```

Vì sao `ArrayDeque` mà không phải `LinkedList`? Cả hai đều cài `Deque`, nhưng `ArrayDeque` lưu trong một mảng vòng liền bộ nhớ, không tạo một nút mới cho mỗi phần tử. Javadoc của nó ghi rõ: khi dùng làm queue, nó "likely to be faster than `LinkedList`".

✅ **Tự kiểm tra 5:** Nếu đổi `DIRS` thành thứ tự "phải, trái, xuống, lên", độ dài đường tới A3 có đổi không? Đường đi cụ thể có thể đổi không?

<details><summary>Đáp án</summary>

Độ dài **không đổi** (vẫn 8): BFS luôn cho khoảng cách ngắn nhất, bất kể thứ tự duyệt hàng xóm. Nhưng khi có **nhiều đường cùng ngắn nhất**, thứ tự duyệt quyết định đường nào được ghi vào `parent` trước, nên đường cụ thể có thể khác. Vì vậy trong SEAT-09 hãy cố định `DIRS` và viết test theo đúng thứ tự đó; nếu không, test sẽ đỏ khi ai đó đổi thứ tự dù code vẫn đúng.

</details>

---

## 6. Vì sao BFS cho đường ngắn nhất?

Phát biểu: khi mọi bước có giá như nhau, **lần đầu BFS gán khoảng cách cho một ô, khoảng cách đó là ngắn nhất**.

Lập luận bằng bất biến (giống cách chứng minh sift up ở G0.09):

**Bất biến về queue:** tại mọi thời điểm, khoảng cách của các ô trong queue **không giảm** từ đầu tới cuối, và ô cuối hơn ô đầu **tối đa 1**. Nói cách khác, queue luôn có dạng `d, d, ..., d, d+1, ..., d+1`.

- Ban đầu queue chỉ có cửa (d = 0): đúng.
- Mỗi bước, ta lấy ra một ô có khoảng cách d (nhỏ nhất trong queue), và thêm vào cuối các ô có khoảng cách d + 1. Queue vẫn giữ dạng trên.

Từ bất biến suy ra: BFS **lấy các ô ra theo thứ tự khoảng cách tăng dần**: hết vòng 0, rồi hết vòng 1, rồi vòng 2...

Giờ giả sử có một ô `x` được BFS gán khoảng cách k, nhưng thật ra có đường ngắn hơn, dài j < k. Gọi `y` là ô đứng ngay trước `x` trên đường ngắn hơn đó; khoảng cách thật của `y` tối đa là j − 1, nhỏ hơn k − 1. Vì BFS lấy ra theo thứ tự khoảng cách, `y` được lấy ra **trước** ô đã phát hiện ra `x`. Lúc lấy `y` ra, BFS xét hàng xóm `x`, thấy `x` chưa thăm, và gán cho `x` khoảng cách tối đa j < k. Mâu thuẫn. (Chứng minh đầy đủ cần quy nạp theo khoảng cách; *CLRS* mục 22.2 trình bày chi tiết.)

Điều cần nhớ: **BFS đúng nhờ queue trả ô ra theo thứ tự khoảng cách.** Khi các bước có giá khác nhau, "ít bước nhất" không còn là "rẻ nhất", và thứ tự của queue không còn phản ánh chi phí. Mục 8 cho ví dụ cụ thể.

---

## 7. Dựng lại đường đi bằng bảng `parent`

BFS cho ta **khoảng cách**. Nhưng SEAT-09 cần **đường đi** để vẽ lên sơ đồ.

### 7.1. Ý tưởng: rắc vụn bánh mì

Trong truyện cổ tích, Hansel rắc vụn bánh mì để tìm đường về. BFS làm tương tự: mỗi lần phát hiện ô `next` từ ô `cur`, nó ghi `parent[next] = cur`, nghĩa là "tôi tới được `next` bằng cách đi từ `cur`". Mỗi ô chỉ có **một** cha (từ lần đầu được phát hiện), nên các mũi tên cha tạo thành một **cây** có gốc là cửa, gọi là **cây BFS**.

Tới đích, ta đi ngược theo mũi tên cha về tới cửa, rồi đảo ngược danh sách.

### 7.2. Từng bước cho A3

Từ bảng ở mục 5.3:

```
parent[(2,3)] = (1,3)     (ghi ở bước 16)
parent[(1,3)] = (1,2)     (bước 14)
parent[(1,2)] = (1,1)     (bước 12)
parent[(1,1)] = (1,0)     (bước 9)
parent[(1,0)] = (2,0)     (bước 6)
parent[(2,0)] = (3,0)     (bước 4)
parent[(3,0)] = (4,0)     (bước 2)
parent[(4,0)] = (5,0)     (bước 1)
(5,0) là cửa, không có cha → dừng

Đi ngược:  (2,3) (1,3) (1,2) (1,1) (1,0) (2,0) (3,0) (4,0) (5,0)
Đảo lại:   (5,0) (4,0) (3,0) (2,0) (1,0) (1,1) (1,2) (1,3) (2,3)   → 8 bước
```

Vẽ lên sơ đồ (`*` là đường đi, `@` là ghế đích):

```
#######
****...
*SS@SS.
*..#...
*SSSSS.
E......
```

Khách đi dọc lối bên trái lên phía sân khấu, rẽ phải theo lối sát sân khấu, rồi bước xuống vào ghế A3. Nếu **không có cây cột** ở `(3,3)`, BFS cho đường 6 bước `(5,0) (4,0) (3,0) (3,1) (3,2) (3,3) (2,3)`, vào A3 từ phía sau.

### 7.3. Code

```java
/** Dựng đường từ start tới goal. Trả danh sách rỗng nếu không có đường. */
static List<Cell> pathTo(Map<Cell, Cell> parent, Cell start, Cell goal) {
  if (!goal.equals(start) && !parent.containsKey(goal)) {
    return List.of(); // goal chưa từng được phát hiện
  }
  List<Cell> path = new ArrayList<>();
  for (Cell at = goal; at != null; at = parent.get(at)) {
    path.add(at); // start không có trong parent → get trả null → vòng lặp dừng
  }
  Collections.reverse(path);
  return path;
}
```

Hai cách lưu `parent`:

| Cách | Ưu | Nhược |
|---|---|---|
| `Map<Cell, Cell>` | Dễ đọc, dùng được cho mọi đồ thị (kể cả khi đỉnh không phải ô lưới) | Mỗi mục là một đối tượng, tốn bộ nhớ hơn; `Cell` phải có `equals`/`hashCode` đúng (record tự có) |
| `int[] parent`, chỉ số `r * cols + c` | Gọn, nhanh, liền bộ nhớ | Phải tự đổi qua lại giữa `(r, c)` và chỉ số, dễ nhầm |

Với vài nghìn ô của SEAT-09, chọn cách dễ đọc: `Map<Cell, Cell>`.

✅ **Tự kiểm tra 7:** Nếu chỉ lưu `dist` mà không lưu `parent`, có dựng lại được đường đi không?

<details><summary>Đáp án</summary>

Được. Từ đích có khoảng cách k, tìm một hàng xóm có khoảng cách k − 1, bước tới đó, lặp lại cho tới khi gặp khoảng cách 0. Cách này tiết kiệm bộ nhớ của `parent`, đổi lại mỗi bước phải xét 4 hàng xóm và code dài hơn một chút.

</details>

---

## 8. Khi các bước có giá khác nhau: BFS sai

### 8.1. Tình huống

Phần mở rộng của SEAT-09: lối đi sát sân khấu (hàng 1) **đông người** vì có camera và nhân viên kỹ thuật, đi qua mỗi ô mất 3 giây thay vì 1. Ta đánh dấu các ô đó bằng `~`. Quy ước: **giá của một bước là giá của ô mình bước vào**.

```
#######
~~~~~~~     ← mỗi ô ở đây có giá 3
.SSSSS.
...#...
.SSSSS.
E......
```

Khách có vé **A4** `(2,4)`. Hai ô kề A4 đi được là `(1,4)` (phía trước, giá 3) và `(3,4)` (phía sau, giá 1).

### 8.2. BFS chọn gì?

BFS chỉ đếm **số bước**. Nó cho đường 9 bước, đi qua lối sát sân khấu:

```
#######
*****..        (5,0)→(4,0)→(3,0)→(2,0)→(1,0)→(1,1)→(1,2)→(1,3)→(1,4)→(2,4)
*SSS@S.        Giá: 1 + 1 + 1 + 3 + 3 + 3 + 3 + 3 + 1 = 19 giây
*..#...
*SSSSS.
E......
```

### 8.3. Đường rẻ hơn dù dài hơn

Đi vòng phía sau: dọc lối cuối sân sang phải, lên lối bên phải, rẽ trái vào lối giữa, bước lên A4.

```
#######
~~~~~~~        (5,0)→(5,1)→...→(5,6)→(4,6)→(3,6)→(3,5)→(3,4)→(2,4)
.SSS@S.        11 bước, mọi ô có giá 1: tổng 11 giây
...#***
.SSSSS*
E******
```

**11 bước nhưng chỉ 11 giây**, rẻ hơn hẳn 19 giây. BFS không thấy, vì với nó một bước là một bước.

Trên đồ thị khu vực ở mục 3 cũng vậy. Từ cổng E tới cửa khu G:

- BFS (ít cạnh nhất): **E → S → G**, 2 cạnh, tốn 4 + 7 = **11 giây**.
- Đường rẻ nhất: **E → K → S → C → G**, 4 cạnh, tốn 1 + 2 + 1 + 2 = **6 giây**.

### 8.4. Vì sao BFS hỏng?

Chứng minh ở mục 6 dựa vào việc queue lấy ra theo thứ tự **khoảng cách**. Khi khoảng cách là **tổng giá**, một ô được phát hiện sớm (ít bước) có thể đắt hơn một ô phát hiện muộn (nhiều bước nhưng rẻ). Queue FIFO chỉ biết thứ tự phát hiện, không biết giá. Ta cần một hàng đợi **luôn trả ra ô có tổng giá nhỏ nhất**: đó chính là **min-heap** ([G0.09](09-heap.md)).

---

## 9. Dijkstra: BFS với min-heap

### 9.1. Ý tưởng

Edsger Dijkstra công bố thuật toán này năm 1959. Nó chỉ khác BFS ở một chỗ:

> Thay queue FIFO bằng **min-heap theo tổng giá tạm thời**. Mỗi lần lấy ra đỉnh có tổng giá nhỏ nhất. Đỉnh được lấy ra (với giá đúng bằng `dist` hiện tại của nó) thì giá đó **đã chốt**, không thể rẻ hơn được nữa.

Vì sao "đã chốt"? Mọi đường khác tới đỉnh đó phải rời khỏi vùng đã chốt qua một đỉnh còn trong heap, mà đỉnh này có tổng giá **≥** đỉnh vừa lấy ra. Đi thêm các cạnh có giá **không âm** thì chỉ đắt bằng hoặc đắt hơn. (Điều kiện "không âm" là then chốt, xem 9.5.)

Thuật ngữ: cập nhật `dist[v]` khi tìm được đường rẻ hơn tới v gọi là **nới lỏng cạnh** (relaxation).

### 9.2. Mô phỏng từng bước trên đồ thị khu vực

Bắt đầu `dist[E] = 0`, mọi đỉnh khác ∞. Heap chứa các cặp `đỉnh:giá`. Cột heap ghi theo thứ tự tăng dần cho dễ đọc (bên trong mảng heap không xếp như vậy, xem bẫy 1 của G0.09).

| Bước | Lấy ra | Nới lỏng | Heap sau bước | dist (E K S H C G) |
|---|---|---|---|---|
| 1 | E:0 | K=1, H=2, S=4 | K:1 H:2 S:4 | 0 1 4 2 ∞ ∞ |
| 2 | K:1 | S: 1+2 = **3** < 4 | H:2 S:3 S:4 | 0 1 **3** 2 ∞ ∞ |
| 3 | H:2 | C: 2+4 = 6 | S:3 S:4 C:6 | 0 1 3 2 6 ∞ |
| 4 | S:3 | C: 3+1 = **4** < 6; G: 3+7 = 10 | C:4 S:4 C:6 G:10 | 0 1 3 2 **4** 10 |
| 5 | C:4 | G: 4+2 = **6** < 10 | S:4 C:6 G:6 G:10 | 0 1 3 2 4 **6** |
| 6 | S:4 | **Mục cũ**: 4 > dist[S] = 3 → bỏ qua | C:6 G:6 G:10 | |
| 7 | C:6 | Mục cũ: 6 > 4 → bỏ qua | G:6 G:10 | |
| 8 | G:6 | Không cập nhật gì | G:10 | 0 1 3 2 4 6 |
| 9 | G:10 | Mục cũ → bỏ qua | (rỗng) | |

Kết quả: E → G rẻ nhất **6 giây**. Đi ngược `parent`: G ← C ← S ← K ← E, tức **E → K → S → C → G**.

Ở bước 7 và 8, C:6 và G:6 có cùng giá; trace này phá hòa theo tên đỉnh. Phá hòa kiểu khác chỉ đổi thứ tự lấy ra, không đổi kết quả. Nếu đã biết đích là G, ta có thể dừng ngay khi lấy G:6 ra ở bước 8.

### 9.3. "Mục cũ" ở bước 6, 7, 9 là gì?

`java.util.PriorityQueue` không có thao tác "giảm khóa" (decrease-key): không sửa được giá của một mục đã nằm trong heap (bẫy 2 của G0.09). Vì vậy khi tìm ra đường rẻ hơn tới S, ta **thêm một mục mới** S:3 và để mặc mục cũ S:4 nằm đó. Khi mục cũ nổi lên gốc, ta nhận ra nó lỗi thời vì `4 > dist[S]`, và bỏ qua.

Đây chính là **xóa lười** (lazy deletion) bạn đã gặp ở SEAT-03. Cái giá: heap có thể chứa tới khoảng E mục thay vì V, nên mỗi thao tác tốn O(log E). Vì E ≤ V², log E ≤ 2 log V, nên vẫn là O(log V).

### 9.4. Code (trên lưới có trọng số)

```java
/** Giá đi VÀO một ô. */
static int cost(char ch) {
  return ch == '~' ? 3 : 1;
}

record Entry(Cell cell, int dist) {}

/** Dijkstra trên lưới. O((V + E) log V). canEnter cần nhận thêm ký hiệu '~'. */
static Map<Cell, Cell> dijkstra(char[][] grid, Cell start, Cell goal, int[][] dist) {
  int rows = grid.length;
  int cols = grid[0].length;
  for (int[] row : dist) {
    Arrays.fill(row, Integer.MAX_VALUE); // ∞
  }
  Map<Cell, Cell> parent = new HashMap<>();
  PriorityQueue<Entry> heap = new PriorityQueue<>(Comparator.comparingInt(Entry::dist));
  dist[start.row()][start.col()] = 0;
  heap.offer(new Entry(start, 0));

  while (!heap.isEmpty()) {
    Entry top = heap.poll();
    Cell cur = top.cell();
    if (top.dist() > dist[cur.row()][cur.col()]) {
      continue; // mục cũ (xóa lười)
    }
    if (cur.equals(goal)) {
      break; // đích đã chốt
    }
    for (int[] d : DIRS) {
      int r = cur.row() + d[0];
      int c = cur.col() + d[1];
      if (r < 0 || r >= rows || c < 0 || c >= cols) {
        continue;
      }
      Cell next = new Cell(r, c);
      if (!canEnter(grid, next, goal)) {
        continue;
      }
      int candidate = top.dist() + cost(grid[r][c]);
      if (candidate < dist[r][c]) { // nới lỏng
        dist[r][c] = candidate;
        parent.put(next, cur);
        heap.offer(new Entry(next, candidate));
      }
    }
  }
  return parent;
}
```

Đặt cạnh BFS, Dijkstra chỉ khác ba chỗ: `ArrayDeque` thành `PriorityQueue`; điều kiện "chưa thăm" thành "rẻ hơn"; có thêm dòng bỏ qua mục cũ.

Chạy trên sân có hàng `~` ở mục 8, Dijkstra cho đường 11 bước, giá 11, khớp với 8.3. Nếu mọi ô đều giá 1, Dijkstra cho **cùng độ dài** với BFS: BFS là trường hợp đặc biệt của Dijkstra khi mọi cạnh có giá bằng nhau.

### 9.5. Cạnh âm làm Dijkstra sai

Đồ thị có hướng: S → A giá 1, S → B giá 3, B → A giá **−3**.

```
Lấy S:0   → A = 1, B = 3
Lấy A:1   → CHỐT A = 1
Lấy B:3   → B → A cho 3 + (−3) = 0 < 1, nhưng A đã chốt, Dijkstra không xem lại
Kết quả Dijkstra: A = 1.  Đúng ra: A = 0 (đi S → B → A).
```

Lập luận "đỉnh lấy ra đã chốt" dựa vào việc đi thêm cạnh không bao giờ làm đường rẻ đi. Cạnh âm phá điều đó. Có cạnh âm thì dùng **Bellman–Ford**, O(V·E). Thời gian đi bộ không bao giờ âm, nên SEAT-09 an toàn.

✅ **Tự kiểm tra 9:** Vì sao trong Dijkstra ta **không** coi một đỉnh là "xong" ngay khi thêm vào heap, như BFS?

<details><summary>Đáp án</summary>

Vì lần đầu phát hiện một đỉnh chưa chắc là đường rẻ nhất tới nó. Ở bước 1, S được phát hiện với giá 4; tới bước 2 mới tìm ra giá 3 qua K. Nếu coi S là "xong" từ bước 1, ta bỏ lỡ đường rẻ hơn. Trong Dijkstra, một đỉnh chỉ "xong" khi được **lấy ra** khỏi heap với giá bằng `dist` của nó. Còn ở BFS, mọi bước có giá 1 nên lần phát hiện đầu tiên đã là rẻ nhất.

</details>

---

## 10. DFS: đi sâu tới cùng rồi quay lại

### 10.1. Trực giác

Bạn đi trong mê cung với một cuộn chỉ buộc ở cửa. Gặp ngã rẽ thì chọn một nhánh và **đi tới tận cùng**. Gặp ngõ cụt thì lần theo cuộn chỉ **quay về ngã rẽ gần nhất** còn nhánh chưa đi, và thử nhánh đó.

**DFS** (Depth-First Search, duyệt theo chiều sâu) làm đúng như vậy. Công cụ là **stack** (LIFO): ngã rẽ gần nhất được xem lại trước. Viết bằng **đệ quy** thì stack chính là call stack của JVM.

### 10.2. Mô phỏng trên đồ thị khu vực

Bỏ trọng số, duyệt từ E, hàng xóm xét theo thứ tự tên (C, E, G, H, K, S):

```
dfs(E)                    hàng xóm của E: H, K, S → đi H trước
└─ dfs(H)                 hàng xóm của H: C, E(đã thăm) → đi C
   └─ dfs(C)              hàng xóm của C: G, H(đã), S → đi G
      └─ dfs(G)           hàng xóm của G: C(đã), S → đi S
         └─ dfs(S)        hàng xóm của S: C(đã), E(đã), G(đã), K → đi K
            └─ dfs(K)     hàng xóm của K: E(đã), S(đã) → hết, quay về
         S hết hàng xóm → quay về G → về C (S đã thăm) → về H → về E
         E còn K, S nhưng đều đã thăm → xong

Thứ tự thăm: E H C G S K   (độ sâu 0 1 2 3 4 5)
```

So với BFS từ E: BFS thăm cả vòng 1 (H, K, S) trước rồi mới tới C, G. DFS lao thẳng xuống một nhánh sâu 5 tầng. **DFS không cho đường ngắn nhất**: theo cây DFS, tới K mất 5 bước, trong khi K nằm ngay cạnh E.

### 10.3. Code: đệ quy và stack tường minh

```java
/** DFS đệ quy. */
static void dfs(String node, Map<String, List<String>> adj, Set<String> visited) {
  visited.add(node);
  for (String next : adj.getOrDefault(node, List.of())) {
    if (!visited.contains(next)) {
      dfs(next, adj, visited);
    }
  }
}

/** DFS dùng stack tường minh: không lo tràn call stack. */
static Set<String> dfsIterative(String start, Map<String, List<String>> adj) {
  Set<String> visited = new LinkedHashSet<>(); // giữ thứ tự thăm
  Deque<String> stack = new ArrayDeque<>();
  stack.push(start);
  while (!stack.isEmpty()) {
    String node = stack.pop();
    if (!visited.add(node)) {
      continue; // đã thăm (một đỉnh có thể bị push nhiều lần)
    }
    List<String> next = new ArrayList<>(adj.getOrDefault(node, List.of()));
    Collections.reverse(next); // push ngược để pop ra đúng thứ tự như bản đệ quy
    for (String n : next) {
      if (!visited.contains(n)) {
        stack.push(n);
      }
    }
  }
  return visited;
}
```

Với danh sách kề sắp theo tên, cả hai bản đều thăm `E H C G S K`.

**Tràn stack xảy ra thật.** Mình thử flood fill đệ quy (mỗi ô gọi đệ quy sang 4 hướng) trên lưới trống: lưới 50×50 chạy được (đệ quy sâu 2.499 tầng), nhưng lưới **100×100 đã ném `StackOverflowError`** ở độ sâu khoảng 8.000 lời gọi. Con số chính xác thay đổi theo JVM, JIT và cờ `-Xss` (kích thước stack của mỗi thread, xem [G0.14](14-he-dieu-hanh.md)). Sân lớn của TicketHub có vài nghìn ô, nên với lưới, **hãy dùng BFS hoặc DFS bằng stack tường minh**.

### 10.4. DFS dùng để làm gì?

DFS không tìm đường ngắn nhất, nhưng giỏi những việc khác.

**(a) Kiểm tra liên thông / kiểm tra sơ đồ.** Duyệt từ cửa, đánh dấu mọi ô tới được. Ghế nào không có ô lối đi kề nào được đánh dấu là ghế **không tới được**. Nên chạy kiểm tra này ngay khi đọc file sân (BFS cũng làm được, kết quả như nhau). Bài 3 ở mục 12 luyện đúng việc này.

**(b) Phát hiện chu trình trong đồ thị có hướng.** Dùng ba màu: **trắng** (chưa thăm), **xám** (đang thăm, còn nằm trên call stack), **đen** (đã thăm xong). Gặp một cạnh trỏ tới đỉnh **xám** nghĩa là quay về một đỉnh đang nằm trên đường đi hiện tại: có chu trình.

**(c) Sắp xếp topo (topological sort):** xếp các đỉnh của một đồ thị có hướng không chu trình (DAG, Directed Acyclic Graph) sao cho với mọi cạnh `a → b` ("a phụ thuộc b"), b đứng trước a, tức b được build trước. Cách làm: DFS, thêm một đỉnh vào kết quả **khi đã thăm xong** nó (post-order).

Ví dụ: giả sử TicketHub tách thành nhiều module Maven ở M2 (`a → b` nghĩa là a phụ thuộc b):

```
app            → cli, infrastructure
cli            → application
infrastructure → application, domain
application    → domain
domain         → (không phụ thuộc gì)

DFS post-order, duyệt lần lượt app, cli, infrastructure, application, domain:
thứ tự build = [domain, application, cli, infrastructure, app]
```

Nếu ai đó lỡ cho `domain` phụ thuộc `cli`, DFS sẽ gặp đỉnh xám trên đường `app → cli → application → domain → cli`. Maven làm đúng việc này: reactor sắp xếp các module theo phụ thuộc trước khi build, và báo lỗi "cyclic reference" khi có chu trình. Đây cũng là lý do kiến trúc phân tầng cấm `domain` import `cli` (DOM-05).

```java
enum Color { WHITE, GRAY, BLACK }

/** Thêm module vào order sau khi đã thêm mọi thứ nó phụ thuộc. Ném lỗi nếu có chu trình. */
static void visit(String module, Map<String, List<String>> deps,
                  Map<String, Color> color, List<String> order) {
  Color c = color.getOrDefault(module, Color.WHITE);
  if (c == Color.BLACK) {
    return;
  }
  if (c == Color.GRAY) {
    throw new IllegalStateException("Phụ thuộc vòng tại " + module);
  }
  color.put(module, Color.GRAY);
  for (String dep : deps.getOrDefault(module, List.of())) {
    visit(dep, deps, color, order);
  }
  color.put(module, Color.BLACK);
  order.add(module); // post-order
}
```

**(d) Phát hiện deadlock.** Ở CONC-02, nếu thread 1 giữ lock ghế A1 và chờ A2, còn thread 2 giữ A2 và chờ A1, thì "đồ thị chờ" có chu trình `t1 → t2 → t1`: đó là deadlock. Cách phòng ở CONC-02 (luôn khóa theo một thứ tự cố định) chính là cách **bảo đảm đồ thị chờ không bao giờ có chu trình**.

### 10.5. BFS hay DFS?

| | BFS | DFS |
|---|---|---|
| Cấu trúc | Queue | Stack (hoặc đệ quy) |
| Thứ tự thăm | Theo vòng, gần trước xa sau | Theo nhánh, sâu trước |
| Đường ngắn nhất (không trọng số) | **Có** | Không |
| Bộ nhớ | Cỡ "vòng" rộng nhất | Cỡ đường đi sâu nhất |
| Hợp với | Đường ngắn nhất, "mọi thứ cách k bước" | Chu trình, sắp topo, liệt kê mọi đường (backtracking), vùng liên thông |
| Thời gian | O(V + E) | O(V + E) |

---

## 11. Bảng độ phức tạp

| Thuật toán | Thời gian | Bộ nhớ thêm | Ghi chú |
|---|---|---|---|
| BFS | O(V + E) | O(V) | Mỗi đỉnh vào queue tối đa 1 lần, mỗi cạnh xét tối đa 2 lần (vô hướng) |
| DFS | O(V + E) | O(V) | Đệ quy có thể tràn stack |
| Dijkstra (heap nhị phân, xóa lười) | O((V + E) log V) | O(V + E) | Cạnh không âm |
| Bellman–Ford | O(V · E) | O(V) | Chịu được cạnh âm |
| Trên lưới R × C | V = R·C, E ≤ 4V | | BFS: O(R·C); Dijkstra: O(R·C·log(R·C)) |

Với sân 6.600 ô: BFS làm khoảng 6.600 lần lấy ra và tối đa 26.400 lần xét hàng xóm. Dijkstra nhân thêm khoảng log₂ của vài chục nghìn, cỡ 15. Cả hai đều rất nhanh. **Ở M0 tốc độ không phải vấn đề**; quan trọng là chọn đúng thuật toán cho đúng loại đồ thị.

**Đi xa hơn (chưa cần ở M0):**

- **0-1 BFS**: khi giá chỉ là 0 hoặc 1, dùng deque: cạnh giá 0 thêm vào đầu, giá 1 thêm vào cuối. O(V + E), không cần heap.
- **A\***: Dijkstra cộng thêm một "ước lượng còn bao xa" (ví dụ số hàng + số cột còn cách ghế) để ưu tiên hướng về đích. Game và bản đồ dùng nhiều. Xem link Red Blob Games ở cuối bài.

---

## 12. Luyện tập

Viết vào một file nháp **ngoài repo** (ví dụ `GraphPractice.java`) và chạy bằng `java GraphPractice.java`. Dùng lại `Cell`, `DIRS`, `canEnter`, `bfs`, `pathTo` ở trên.

Quy tắc tự học như G0.09: kẹt quá 20 phút thì mở gợi ý; đã mở lời giải thì xóa code, đợi 10 phút, viết lại từ đầu.

### Bài 1: BFS trên giấy

Xuất phát từ `E` ở `(0,0)`, chỉ đi qua `.`. Điền khoảng cách vào mọi ô tới được. Ô `(0,4)` cách `E` bao nhiêu bước?

```
E . . # .
# # . # .
. . . . .
. # . # .
```

<details><summary>Đáp án Bài 1</summary>

```
  0  1  2  #  8
  #  #  3  #  7
  6  5  4  5  6
  7  #  5  #  7
```

Ô `(0,4)` cách 8 bước: sang phải tới `(0,2)`, xuống `(2,2)`, sang phải tới `(2,4)`, rồi lên hai ô. Hai ô góc dưới `(3,0)` và `(3,4)` cùng là 7. Nếu bạn ghi `(3,0)` là 9 (đi vòng), xem lại: nó kề `(2,0)` có khoảng cách 6.

</details>

### Bài 2: `shortestPath` hoàn chỉnh

Viết `List<Cell> shortestPath(char[][] grid, Cell start, Cell goal)` dùng `bfs` và `pathTo`. Tự kiểm tra trên sân ở mục 1 (`DIRS` theo thứ tự lên, xuống, trái, phải):

| Đích | Kết quả mong đợi |
|---|---|
| A3 `(2,3)` | 8 bước: `(5,0) (4,0) (3,0) (2,0) (1,0) (1,1) (1,2) (1,3) (2,3)` |
| B5 `(4,5)` | 6 bước: `(5,0) (5,1) (5,2) (5,3) (5,4) (5,5) (4,5)` |
| A4 `(2,4)` | 9 bước: `(5,0) (4,0) (3,0) (2,0) (1,0) (1,1) (1,2) (1,3) (1,4) (2,4)` |
| B3 `(4,3)`, sau khi sửa `(5,3)` thành `#` | Danh sách rỗng (không còn ô nào kề B3 đi vào được) |
| Đích chính là cửa `(5,0)` | `[(5,0)]`, 0 bước |

### Bài 3: kiểm tra sơ đồ sân

Người vẽ sơ đồ dưới đây quên mở lối. Viết hàm trả về các **mã ghế không tới được** từ cửa. Quy ước đánh mã: hàng có ghế thứ nhất (từ trên xuống) là A, thứ hai là B; số ghế đếm từ 1, trái sang phải, chỉ đếm ô `S`.

```
#######
.SSSSS.
.......
##.##.#
#SS#SS#
#..#..#
E..#..#
```

<details><summary>Đáp án Bài 3</summary>

Kết quả: **A1, A2, A3, A4, A5, B3, B4**.

- Vùng tới được từ cửa chỉ gồm `(5,1) (5,2) (6,0) (6,1) (6,2)`. B1 `(4,1)` và B2 `(4,2)` kề `(5,1)`, `(5,2)` nên tới được.
- Lối `(3,2)` nối lên khu phía trên, nhưng ô dưới nó `(4,2)` là **ghế** B2, không đi xuyên được. Vì vậy cả khu phía trên (toàn bộ hàng A) bị cô lập. Lối `(3,5)` cũng vậy.
- Khu dưới bên phải `(5,4) (5,5) (6,4) (6,5)` bị cột `#` ở cột 3 chặn, nên B3, B4 không tới được.

```java
static List<String> unreachableSeats(char[][] grid, Cell entrance) {
  int[][] dist = new int[grid.length][grid[0].length];
  bfs(grid, entrance, new Cell(-1, -1), dist); // đích không tồn tại → duyệt hết
  List<String> result = new ArrayList<>();
  char rowLetter = 'A';
  for (int r = 0; r < grid.length; r++) {
    int number = 0;
    for (int c = 0; c < grid[0].length; c++) {
      if (grid[r][c] != 'S') {
        continue;
      }
      number++;
      boolean reachable = false;
      for (int[] d : DIRS) {
        int rr = r + d[0];
        int cc = c + d[1];
        if (rr >= 0 && rr < grid.length && cc >= 0 && cc < grid[0].length && dist[rr][cc] >= 0) {
          reachable = true;
        }
      }
      if (!reachable) {
        result.add(String.valueOf(rowLetter) + number);
      }
    }
    if (number > 0) {
      rowLetter++;
    }
  }
  return result;
}
```

</details>

### Bài 4: nhiều cửa vào (multi-source BFS)

Sửa sân ở mục 1 thành có **hai cửa**: hàng cuối là `E.....E`. Với mỗi ghế, tính số bước từ **cửa gần nhất**.

Mẹo: không cần chạy BFS hai lần. Cho **cả hai cửa vào queue từ đầu**, cùng khoảng cách 0. Sóng lan từ hai tâm cùng lúc.

<details><summary>Đáp án Bài 4</summary>

| Ghế | 1 | 2 | 3 | 4 | 5 |
|---|---|---|---|---|---|
| Hàng A | 4 | 5 | 8 | 5 | 4 |
| Hàng B | 2 | 3 | 4 | 3 | 2 |

So với chỉ có cửa trái: A4 từ 9 xuống 5, A5 từ 10 xuống 4. A3 vẫn 8 dù đi cửa nào: cả hai đường đều phải vòng lên lối sát sân khấu vì cây cột.

Vì sao đúng: tưởng tượng một "siêu cửa" ảo nối với cả hai cửa bằng cạnh dài 0. BFS từ siêu cửa chính là BFS đặt hai cửa vào queue ở khoảng cách 0.

```java
Deque<Cell> queue = new ArrayDeque<>();
for (Cell e : entrances) {
  dist[e.row()][e.col()] = 0;
  queue.offer(e);
}
// phần còn lại giống hệt BFS thường
```

</details>

### Bài 5: Dijkstra trên giấy

Đồ thị vô hướng: P–Q 5, P–R 1, R–Q 2, Q–T 1, R–T 6, T–U 3, Q–U 7. Chạy Dijkstra từ P. Ghi lại thứ tự lấy ra khỏi heap (kể cả mục cũ) và `dist` cuối cùng.

<details><summary>Đáp án Bài 5</summary>

| Bước | Lấy ra | Nới lỏng | Heap sau bước |
|---|---|---|---|
| 1 | P:0 | Q=5, R=1 | R:1 Q:5 |
| 2 | R:1 | Q=3 (< 5), T=7 | Q:3 Q:5 T:7 |
| 3 | Q:3 | T=4 (< 7), U=10 | T:4 Q:5 T:7 U:10 |
| 4 | T:4 | U=7 (< 10) | Q:5 T:7 U:7 U:10 |
| 5 | Q:5 | mục cũ, bỏ qua | T:7 U:7 U:10 |
| 6 | T:7 | mục cũ, bỏ qua | U:7 U:10 |
| 7 | U:7 | không gì | U:10 |
| 8 | U:10 | mục cũ, bỏ qua | (rỗng) |

`dist`: P=0, R=1, Q=3, T=4, U=7. Đường tới U: P → R → Q → T → U. Có **4 mục cũ** bị bỏ qua: đó là cái giá của việc không có decrease-key.

</details>

### Bài 6: thứ tự build và chu trình

Viết `List<String> buildOrder(Map<String, List<String>> deps)` theo mục 10.4(c). Kiểm tra:

- Với 5 module ở mục 10.4 (khai báo theo thứ tự app, cli, infrastructure, application, domain): `[domain, application, cli, infrastructure, app]`.
- Thêm `domain → cli`: phải ném lỗi báo phụ thuộc vòng.

<details><summary>💡 Gợi ý</summary>

- Bài 2: trường hợp "đích là cửa" đi vào nhánh `goal.equals(start)` của `pathTo`. Trường hợp "không có đường" đi vào nhánh `!parent.containsKey(goal)`.
- Bài 3: đừng viết lại BFS; chạy BFS với một đích không tồn tại để nó duyệt hết.
- Bài 6: lặp qua **mọi** module (không chỉ `app`), vì có thể có module không ai phụ thuộc. Dùng `LinkedHashMap` để thứ tự duyệt ổn định.

</details>

<details><summary>🔑 Lời giải Bài 2 và Bài 6</summary>

```java
static List<Cell> shortestPath(char[][] grid, Cell start, Cell goal) {
  int[][] dist = new int[grid.length][grid[0].length];
  Map<Cell, Cell> parent = bfs(grid, start, goal, dist);
  return pathTo(parent, start, goal);
}

static List<String> buildOrder(Map<String, List<String>> deps) {
  Map<String, Color> color = new HashMap<>();
  List<String> order = new ArrayList<>();
  for (String module : deps.keySet()) {
    visit(module, deps, color, order);
  }
  return order;
}
```

</details>

### Tự hỏi lại sau khi làm xong

1. Trong BFS, nếu **kiểm tra đích ngay khi thêm vào queue** thay vì khi lấy ra, kết quả có còn đúng không? Được lợi gì?
2. Dòng `if (top.dist() > dist[...]) continue;` trong Dijkstra: bỏ đi thì sai hay chỉ chậm?
3. Bài 4 có trả lời thêm được "ghế này nên đi cửa nào" không? Cần lưu thêm gì?

<details><summary>Đáp án</summary>

1. Vẫn đúng với BFS, vì lần phát hiện đầu đã là khoảng cách ngắn nhất (mục 6). Lợi: dừng sớm hơn một chút. Nhưng **không** áp dụng được cho Dijkstra: ở đó lần phát hiện đầu chưa chắc rẻ nhất.
2. Bỏ đi thì vẫn **đúng**, vì mục cũ có giá lớn hơn `dist` nên nới lỏng từ nó không cập nhật được gì. Nhưng **chậm**: mỗi mục cũ lại duyệt hàng xóm vô ích. Với đồ thị dày, số mục cũ có thể tới O(E).
3. Được. Lưu thêm `source[r][c]` là cửa xuất phát; khi thêm ô mới thì `source[next] = source[cur]`. Hoặc dựng lại đường bằng `parent` rồi nhìn ô đầu tiên.

</details>

---

## 13. Áp dụng vào TicketHub: SEAT-09

Nhắc lại acceptance criteria của [SEAT-09](../../TicketHub-M0-Backlog.md): lưới gồm ghế, lối đi, vật cản, nhập từ file text; BFS chỉ đi qua lối đi; in đường đi lên sơ đồ; mở rộng với Dijkstra và so sánh.

Phần này đi qua **7 quyết định thiết kế**. Code hoàn chỉnh ở cuối, trong `<details>`, chỉ mở sau khi tự làm.

### 13.1. Quyết định 1: sơ đồ đường đi thuộc về ai?

Theo [glossary](../../glossary.md), **Venue** mô tả **bố cục vật lý** và **không biết ghế nào đã bán**; **Event** mới giữ trạng thái bán. Đường từ cửa tới ghế chỉ phụ thuộc bố cục: dù A3 đã bán hay chưa thì đường tới đó vẫn vậy (thường người hỏi đường chính là người đã mua A3).

→ Lưới sân thuộc `Venue`, đặt trong một đối tượng riêng, ví dụ `VenueLayout`. Lệnh `seat path <eventId> A3` đi theo `Event → Venue → VenueLayout`.

Phương án khác: để lưới trong `SeatMap` của `Event`. Bị loại, vì sẽ chép cùng một bố cục cho mọi sự kiện ở cùng địa điểm, và trộn hai mối quan tâm (vật lý và bán vé) mà [class diagram](../../architecture/class-diagram-m0.md) (mục 3.1) đã cố tình tách ra.

### 13.2. Quyết định 2: định dạng file, và ai đọc file

| Ký hiệu | Nghĩa |
|---|---|
| `#` | Vật cản |
| `.` | Lối đi (giá 1) |
| `~` | Lối đi chậm (giá 3), cho phần mở rộng |
| `S` | Ghế |
| `E` | Cửa vào (có thể nhiều cửa) |

**Đánh mã ghế:** hàng có ghế thứ k (từ trên xuống) là chữ cái thứ k (A, B, ...); số ghế đếm từ 1, trái sang phải, chỉ đếm ô `S`. Phương án khác là ghi mã ghế ngay trong file: rõ ràng hơn, nhưng file khó vẽ và khó đọc. Cách tự đánh số đủ cho M0; ghi lại giới hạn của nó (ví dụ: không làm được hàng ghế đánh số từ phải sang trái).

**Ai đọc file?** Theo DOM-05, `domain` không được đụng tới I/O. Vậy:

- `domain`: `VenueLayout.parse(List<String> lines)` nhận các dòng chữ, **kiểm tra** (lưới hình chữ nhật, ký tự hợp lệ, có ít nhất một `E`, số hàng ghế và số ghế mỗi hàng nằm trong giới hạn của `SeatCode`), ném `InvalidInputException` khi sai.
- `infrastructure` (hoặc `cli`): đọc file bằng `Files.readAllLines(path)` rồi đưa `List<String>` vào domain.

Lợi ích: test domain chỉ cần `List.of("#######", ...)`, không cần file thật.

### 13.3. Quyết định 3: quy tắc đi được

Như mục 4: lối đi, cửa, và **chỉ riêng ghế đích**. Viết quy tắc này ở **một** method duy nhất (`canEnter`). Nếu BFS và Dijkstra mỗi cái tự viết điều kiện riêng, sớm muộn sẽ lệch nhau (giống bài học "một định nghĩa `isExpired` duy nhất" ở SEAT-03).

### 13.4. Quyết định 4: nhiều cửa vào

Sân thật có nhiều cửa. Dùng **multi-source BFS** (Bài 4): cho mọi ô `E` vào queue với khoảng cách 0. Không cần hỏi người dùng "đi cửa nào", thuật toán tự chọn cửa gần nhất. Dijkstra cũng vậy: cho mọi cửa vào heap với giá 0.

### 13.5. Quyết định 5: kiểu kết quả

"Không có đường" là kết quả **bình thường** (sơ đồ có thể có khu bị chặn), không phải lỗi. Còn "mã ghế không có trong sơ đồ" là lỗi nhập liệu (glossary gọi là `SeatNotFoundException`; repo chưa có class này, tạo khi làm story, hoặc tạm dùng `InvalidInputException`). Phân biệt rõ hai trường hợp:

```java
public sealed interface PathResult {
  record Found(List<Cell> cells, int cost) implements PathResult {}
  record Unreachable(SeatCode seat) implements PathResult {}
}
```

Tầng `cli` dùng `switch` với pattern matching để in sơ đồ hoặc in thông báo. Vì `PathResult` là `sealed`, trình biên dịch kiểm tra `switch` đã xử lý đủ mọi trường hợp.

Phương án khác: `Optional<List<Cell>>`. Gọn hơn, nhưng không mang theo được `cost` hay lý do; khi thêm trường hợp thứ ba (ví dụ "ghế đang bảo trì") lại phải đổi kiểu trả về.

### 13.6. Quyết định 6: thứ tự duyệt cố định

Khi có nhiều đường cùng ngắn nhất, kết quả phụ thuộc thứ tự `DIRS`. Cố định `DIRS` (lên, xuống, trái, phải) và ghi vào javadoc. Test luôn kiểm tra **độ dài**; chỉ kiểm tra **đường cụ thể** ở những ca có đúng một đường ngắn nhất (như A3, bị cột chắn phía sau).

### 13.7. Quyết định 7: so sánh BFS và Dijkstra (phần mở rộng)

AC yêu cầu "so sánh hai thuật toán". Một cách trình bày trong PR:

```
seat path ev-1 A4   (hàng 1 là lối đi chậm ~)

BFS (ít bước nhất):      9 bước, 19 giây
Dijkstra (rẻ nhất):     11 bước, 11 giây
```

Ghi thêm: khi mọi ô có giá 1, hai thuật toán cho cùng độ dài; đó cũng là một test tốt.

### 13.8. Test case cần viết

| # | Given | When | Then |
|---|---|---|---|
| 1 | Sân mẫu mục 1 | Đường tới B5 | 6 bước, đi dọc lối cuối sân |
| 2 | Sân mẫu | Đường tới A3 | 8 bước, vòng qua lối sát sân khấu (cột chắn phía sau) |
| 3 | Sân mẫu, bỏ cột `(3,3)` | Đường tới A3 | 6 bước, vào từ phía sau |
| 4 | Sân mẫu | Mọi đường tìm được | Không ô nào trên đường là `S`, **trừ ô cuối** |
| 5 | Sân bị chặn (Bài 3) | Đường tới A1 | `Unreachable`, không ném exception |
| 6 | Sân mẫu | Mã ghế `C1` (không có hàng C) | Lỗi "không có ghế" |
| 7 | Hai cửa (Bài 4) | Đường tới A5 | 4 bước, xuất phát từ cửa phải |
| 8 | Hàng 1 là `~` | Dijkstra tới A4 | 11 bước, giá 11; BFS cho 9 bước |
| 9 | Mọi ô giá 1 | BFS và Dijkstra tới mọi ghế | Cùng độ dài |
| 10 | Các dòng dài ngắn khác nhau / ký tự lạ / không có `E` | `parse` | `InvalidInputException` với thông báo rõ |

### 13.9. Ghi chú Big-O cho PR

```markdown
### Cấu trúc dữ liệu và độ phức tạp
- Sơ đồ sân lưu dạng lưới `char[][]` (đồ thị ngầm, mỗi ô tối đa 4 hàng xóm), không dựng danh sách kề.
- `shortestPath` (BFS nhiều nguồn từ mọi cửa): O(R·C) thời gian, O(R·C) bộ nhớ cho visited + parent.
- `cheapestPath` (Dijkstra, PriorityQueue + xóa lười): O(R·C·log(R·C)).
- Dựng lại đường qua bảng parent: O(độ dài đường).
- Đã cân nhắc: DFS (không cho đường ngắn nhất, đệ quy có thể tràn stack), A* (nhanh hơn trên sân lớn
  nhưng thừa cho M0), ma trận kề (O(V²) bộ nhớ).
```

### 13.10. Lời giải tham khảo

Chỉ mở khi đã tự code xong và test đã xanh, để **so sánh** chứ không phải để chép.

<details>
<summary>🔑 Phần lõi của <code>VenueLayout</code></summary>

```java
package io.tickethub.domain;

import io.tickethub.domain.error.InvalidInputException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** Bố cục vật lý của một địa điểm, dạng lưới. Bất biến sau khi tạo. */
public final class VenueLayout {

  /** Một ô trên lưới. */
  public record Cell(int row, int col) {}

  /** Kết quả tìm đường. */
  public sealed interface PathResult {
    /** Tìm thấy: các ô từ cửa tới ghế, và tổng giá (BFS: số bước). */
    record Found(List<Cell> cells, int cost) implements PathResult {}

    /** Không có đường tới ghế. */
    record Unreachable(SeatCode seat) implements PathResult {}
  }

  /** Lên, xuống, trái, phải. Thứ tự này quyết định đường nào được chọn khi hòa. */
  private static final int[][] DIRS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

  private final char[][] grid;
  private final Map<SeatCode, Cell> seats;
  private final List<Cell> entrances;

  private VenueLayout(char[][] grid, Map<SeatCode, Cell> seats, List<Cell> entrances) {
    this.grid = grid;
    this.seats = seats;
    this.entrances = entrances;
  }

  /** Đọc lưới từ các dòng chữ. Không đụng tới file: đọc file là việc của tầng ngoài. */
  public static VenueLayout parse(List<String> lines) {
    if (lines == null || lines.isEmpty()) {
      throw new InvalidInputException("Sơ đồ sân rỗng");
    }
    int cols = lines.get(0).length();
    char[][] grid = new char[lines.size()][];
    Map<SeatCode, Cell> seats = new HashMap<>();
    List<Cell> entrances = new ArrayList<>();
    char rowLetter = SeatCode.FIRST_ROW;
    for (int r = 0; r < lines.size(); r++) {
      String line = lines.get(r);
      if (line.length() != cols) {
        throw new InvalidInputException(
            "Dòng %d dài %d ký tự, phải dài %d".formatted(r + 1, line.length(), cols));
      }
      grid[r] = line.toCharArray();
      int number = 0;
      for (int c = 0; c < cols; c++) {
        switch (grid[r][c]) {
          case '#', '.', '~' -> { }
          case 'E' -> entrances.add(new Cell(r, c));
          case 'S' -> seats.put(new SeatCode(rowLetter, ++number), new Cell(r, c));
          default -> throw new InvalidInputException(
              "Ký tự '%s' không hợp lệ ở dòng %d".formatted(grid[r][c], r + 1));
        }
      }
      if (number > 0) {
        rowLetter++; // SeatCode tự kiểm tra hàng ≤ Z và số ghế ≤ 99
      }
    }
    if (entrances.isEmpty()) {
      throw new InvalidInputException("Sơ đồ sân phải có ít nhất một cửa vào 'E'");
    }
    return new VenueLayout(grid, Map.copyOf(seats), List.copyOf(entrances));
  }

  /** BFS nhiều nguồn: đường ít bước nhất từ cửa gần nhất tới ghế. O(R·C). */
  public PathResult shortestPath(SeatCode seat) {
    Cell goal = cellOf(seat);
    Map<Cell, Cell> parent = new HashMap<>();
    Set<Cell> visited = new HashSet<>(entrances);
    Deque<Cell> queue = new ArrayDeque<>(entrances);
    while (!queue.isEmpty()) {
      Cell cur = queue.poll();
      if (cur.equals(goal)) {
        List<Cell> path = backtrack(parent, goal);
        return new PathResult.Found(path, path.size() - 1);
      }
      for (Cell next : neighbours(cur, goal)) {
        if (visited.add(next)) { // add trả false nếu đã có: đánh dấu ngay khi thêm vào queue
          parent.put(next, cur);
          queue.offer(next);
        }
      }
    }
    return new PathResult.Unreachable(seat);
  }

  /** Dijkstra nhiều nguồn: đường rẻ nhất khi lối đi có giá khác nhau. O(R·C·log(R·C)). */
  public PathResult cheapestPath(SeatCode seat) {
    record Entry(Cell cell, int dist) {}
    Cell goal = cellOf(seat);
    Map<Cell, Integer> dist = new HashMap<>();
    Map<Cell, Cell> parent = new HashMap<>();
    PriorityQueue<Entry> heap = new PriorityQueue<>(Comparator.comparingInt(Entry::dist));
    for (Cell e : entrances) {
      dist.put(e, 0);
      heap.offer(new Entry(e, 0));
    }
    while (!heap.isEmpty()) {
      Entry top = heap.poll();
      if (top.dist() > dist.get(top.cell())) {
        continue; // mục cũ
      }
      if (top.cell().equals(goal)) {
        return new PathResult.Found(backtrack(parent, goal), top.dist());
      }
      for (Cell next : neighbours(top.cell(), goal)) {
        int candidate = top.dist() + costOf(next);
        if (candidate < dist.getOrDefault(next, Integer.MAX_VALUE)) {
          dist.put(next, candidate);
          parent.put(next, top.cell());
          heap.offer(new Entry(next, candidate));
        }
      }
    }
    return new PathResult.Unreachable(seat);
  }

  /** Vẽ đường đi: '*' cho các ô trên đường, '@' cho ghế đích. */
  public String render(List<Cell> path) {
    char[][] copy = new char[grid.length][];
    for (int r = 0; r < grid.length; r++) {
      copy[r] = grid[r].clone();
    }
    for (int i = 1; i < path.size() - 1; i++) {
      copy[path.get(i).row()][path.get(i).col()] = '*';
    }
    Cell last = path.get(path.size() - 1);
    copy[last.row()][last.col()] = '@';
    StringBuilder sb = new StringBuilder();
    for (char[] row : copy) {
      sb.append(row).append('\n');
    }
    return sb.toString();
  }

  private Cell cellOf(SeatCode seat) {
    Cell cell = seats.get(seat);
    if (cell == null) {
      throw new InvalidInputException("Không có ghế " + seat + " trong sơ đồ");
    }
    return cell;
  }

  /** Quy tắc đi được DUY NHẤT: lối đi, cửa, hoặc chính ghế đích. */
  private boolean canEnter(Cell cell, Cell goal) {
    char ch = grid[cell.row()][cell.col()];
    return ch == '.' || ch == '~' || ch == 'E' || cell.equals(goal);
  }

  private int costOf(Cell cell) {
    return grid[cell.row()][cell.col()] == '~' ? 3 : 1;
  }

  private List<Cell> neighbours(Cell cur, Cell goal) {
    List<Cell> result = new ArrayList<>(4);
    for (int[] d : DIRS) {
      int r = cur.row() + d[0];
      int c = cur.col() + d[1];
      if (r >= 0 && r < grid.length && c >= 0 && c < grid[0].length) {
        Cell next = new Cell(r, c);
        if (canEnter(next, goal)) {
          result.add(next);
        }
      }
    }
    return result;
  }

  private static List<Cell> backtrack(Map<Cell, Cell> parent, Cell goal) {
    List<Cell> path = new ArrayList<>();
    for (Cell at = goal; at != null; at = parent.get(at)) {
      path.add(at); // cửa không có trong parent → dừng
    }
    Collections.reverse(path);
    return List.copyOf(path);
  }
}
```

Tầng `cli` in kết quả:

```java
switch (layout.shortestPath(SeatCode.parse(args[1]))) {
  case PathResult.Found(var cells, var cost) -> {
    out.print(layout.render(cells));
    out.println("Số bước: " + cost);
  }
  case PathResult.Unreachable(var seat) -> out.println("Không có đường tới ghế " + seat);
}
```

Trên sân mẫu: `shortestPath(A3)` cho 8 bước, `shortestPath(B5)` cho 6 bước. Thêm hàng `~` thì `cheapestPath(A4)` cho 11 bước giá 11, còn `shortestPath(A4)` cho 9 bước.

</details>

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Đánh dấu "đã thăm" khi **lấy ra** khỏi queue thay vì khi **thêm vào** | Một ô bị thêm nhiều lần, từ nhiều hàng xóm. Mình đếm trên lưới trống 30×40 (1.200 ô): cách sai thêm vào queue **2.331** lần thay vì **1.200**. Trên đồ thị dày có thể tới O(E) | Đánh dấu (gán `dist`) ngay lúc `offer` |
| Quên kiểm tra biên lưới trước khi đọc `grid[r][c]` | `ArrayIndexOutOfBoundsException` ở ô sát mép | Kiểm tra `0 ≤ r < rows`, `0 ≤ c < cols` **trước** |
| Cho đi xuyên mọi ô `S` | Đường đi trèo qua ghế người khác, ngắn một cách vô lý | Chỉ ghế đích được đi vào (mục 4) |
| Dùng BFS khi các bước có giá khác nhau | Ra đường ít bước nhất, không phải rẻ nhất (19 giây thay vì 11) | Dijkstra |
| Dijkstra coi đỉnh "xong" khi thêm vào heap | Bỏ lỡ đường rẻ hơn tìm ra sau | Chỉ "xong" khi lấy ra, kèm kiểm tra mục cũ |
| Dijkstra với cạnh âm | Đỉnh đã chốt vẫn có thể rẻ hơn (mục 9.5) | Bellman–Ford, hoặc chứng minh không có cạnh âm |
| DFS đệ quy trên lưới lớn | `StackOverflowError` (lưới 100×100 đã tràn khi mình thử) | BFS, hoặc DFS với `ArrayDeque` làm stack |
| Dựng lại đường mà quên đảo ngược | Đường in ra từ ghế về cửa | `Collections.reverse` |
| `Cell` là class thường không có `equals`/`hashCode` | `Map<Cell, Cell>` và `Set<Cell>` không nhận ra hai ô cùng tọa độ ([G0.07](07-hash-map-set.md)) | Dùng `record` |
| Test so sánh đường cụ thể khi có nhiều đường cùng ngắn | Đổi thứ tự `DIRS` là test đỏ dù code vẫn đúng | Test độ dài; chỉ test đường khi nó là duy nhất |

---

## 15. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Khi nào dùng BFS, khi nào dùng DFS?</summary>

BFS khi cần **đường ngắn nhất trên đồ thị không trọng số**, hoặc "mọi thứ cách k bước" (ví dụ bạn của bạn). DFS khi cần **khám phá sâu**: phát hiện chu trình, sắp xếp topo, liệt kê mọi đường (backtracking), đếm vùng liên thông. Cả hai O(V + E). Về bộ nhớ: BFS giữ cả một "vòng", có thể rất rộng; DFS giữ một đường đi, có thể rất sâu (và tràn stack nếu đệ quy).

</details>

<details>
<summary><b>Q2.</b> Chứng minh ngắn gọn vì sao BFS cho đường ngắn nhất.</summary>

Queue luôn có dạng `d,...,d,d+1,...,d+1`, nên BFS lấy các đỉnh ra theo thứ tự khoảng cách không giảm. Nếu một đỉnh x được gán khoảng cách k nhưng có đường ngắn hơn, thì đỉnh đứng ngay trước x trên đường đó có khoảng cách nhỏ hơn k − 1, nên được lấy ra sớm hơn và đã gán cho x một khoảng cách nhỏ hơn k. Mâu thuẫn.

</details>

<details>
<summary><b>Q3.</b> Vì sao Dijkstra không chạy được với cạnh âm? Dùng gì thay?</summary>

Dijkstra chốt một đỉnh khi lấy nó ra khỏi heap, dựa trên giả định đi thêm cạnh chỉ làm đường đắt lên. Cạnh âm phá giả định đó: một đường vòng phát hiện muộn có thể rẻ hơn (S→A 1, S→B 3, B→A −3). Dùng **Bellman–Ford** (O(V·E), còn phát hiện được chu trình âm). Nếu đồ thị là DAG thì sắp topo rồi nới lỏng theo thứ tự đó, O(V + E).

</details>

<details>
<summary><b>Q4.</b> Đếm số "đảo" trong lưới 0/1 (LeetCode 200). Độ phức tạp?</summary>

Duyệt từng ô; gặp ô `1` chưa thăm thì tăng bộ đếm và loang (BFS hoặc DFS) đánh dấu cả đảo. Mỗi ô được thăm đúng một lần: O(R·C) thời gian, O(R·C) bộ nhớ trong trường hợp xấu. Nên chủ động nói với người phỏng vấn rằng DFS đệ quy có thể tràn stack với lưới lớn.

</details>

<details>
<summary><b>Q5.</b> Cho danh sách môn học và điều kiện tiên quyết, có học hết được không? (LeetCode 207)</summary>

Đây là câu hỏi "đồ thị có hướng có chu trình không". Hai cách: DFS ba màu (gặp đỉnh xám là có chu trình), hoặc **thuật toán Kahn**: lặp lại việc lấy ra các đỉnh có bậc vào bằng 0 bằng một queue; lấy ra được đủ V đỉnh thì không có chu trình, và thứ tự lấy ra chính là thứ tự topo. Cả hai O(V + E). Liên hệ: Maven sắp xếp module; deadlock là chu trình trong đồ thị chờ.

</details>

<details>
<summary><b>Q6.</b> Dijkstra dùng heap có độ phức tạp bao nhiêu? Không có decrease-key thì sao?</summary>

O((V + E) log V) với heap nhị phân. `PriorityQueue` của Java không có decrease-key, nên ta thêm mục mới và bỏ qua mục cũ khi lấy ra (xóa lười). Heap có thể chứa tới O(E) mục, mỗi thao tác O(log E) = O(log V) vì E ≤ V². Đổi chút bộ nhớ lấy code đơn giản hơn nhiều so với tự cài heap có decrease-key.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt

- Đồ thị = đỉnh + cạnh; có hướng hoặc vô hướng, có hoặc không trọng số. Đồ thị thực tế thường thưa nên dùng **danh sách kề**; bản đồ ô vuông thì dùng **lưới ngầm**.
- **BFS** dùng queue, lan theo vòng, cho đường **ít bước nhất**. Đánh dấu đã thăm **khi thêm vào queue**. O(V + E).
- Dựng lại đường đi bằng bảng **`parent`**: đi ngược từ đích rồi đảo lại.
- Các bước có giá khác nhau thì BFS sai; dùng **Dijkstra** = BFS với **min-heap**, bỏ qua mục cũ. O((V + E) log V). Không dùng được với cạnh âm.
- **DFS** dùng stack hoặc đệ quy, không cho đường ngắn nhất, nhưng dùng để tìm **chu trình**, **sắp topo**, kiểm tra **liên thông**. Đệ quy trên lưới lớn sẽ tràn stack.
- SEAT-09: lưới thuộc `Venue`; chỉ đi qua lối đi (trừ ghế đích); multi-source BFS cho nhiều cửa; kết quả là `sealed` `Found | Unreachable`.

### 16.2. Flashcard

| Hỏi | Đáp |
|---|---|
| BFS dùng cấu trúc gì? DFS dùng gì? | Queue; stack (hoặc đệ quy) |
| Khi nào đánh dấu đã thăm trong BFS? | Khi thêm vào queue |
| Độ phức tạp BFS trên lưới R×C? | O(R·C) |
| Dựng lại đường đi thế nào? | Lưu `parent[next] = cur`, đi ngược từ đích, đảo danh sách |
| Vì sao BFS sai khi có trọng số? | Ít bước nhất ≠ rẻ nhất; queue FIFO không biết giá |
| Dijkstra thay queue bằng gì? | Min-heap theo tổng giá tạm thời |
| "Mục cũ" trong Dijkstra là gì, xử lý sao? | Mục có giá lớn hơn `dist` hiện tại; lấy ra thì bỏ qua |
| Điều kiện để Dijkstra đúng? | Mọi cạnh có giá không âm |
| DFS ba màu dùng để làm gì? | Phát hiện chu trình trong đồ thị có hướng (gặp đỉnh xám) |
| Nhiều cửa vào thì làm sao? | Multi-source BFS: cho mọi cửa vào queue với khoảng cách 0 |

### 16.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn không học lập trình: **"Làm sao máy tính tìm được đường ngắn nhất từ cửa tới ghế mà không phải thử hết mọi đường?"** Nếu bạn nói được ý "sóng nước lan từng vòng, chạm ghế lần đầu là gần nhất", và giải thích được vì sao khi có lối đi đông người thì cách đó không còn đúng nữa, là bạn đã hiểu bài.

### 16.4. Luyện thêm (LeetCode, từ dễ đến khó)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 733 Flood Fill | DFS/BFS cơ bản trên lưới | Mục 10.4(a) |
| 200 Number of Islands | Đếm vùng liên thông | Q4 |
| 1091 Shortest Path in Binary Matrix | BFS trên lưới (8 hướng) | Mục 5 |
| 994 Rotting Oranges | Multi-source BFS | Bài 4 |
| 207 Course Schedule | Phát hiện chu trình, sắp topo | Mục 10.4(c), Q5 |
| 743 Network Delay Time | Dijkstra | Mục 9 |
| 1631 Path With Minimum Effort | Dijkstra trên lưới | Mục 9.4 |

## Đọc thêm

- *Introduction to Algorithms* (Cormen, Leiserson, Rivest, Stein), bản thứ 3: chương 22 "Elementary Graph Algorithms" (BFS, DFS, sắp topo) và chương 24 "Single-Source Shortest Paths" (Bellman–Ford, Dijkstra).
- *Algorithms* (Sedgewick & Wayne), chương 4 "Graphs": 4.1 đồ thị vô hướng, 4.2 có hướng và sắp topo, 4.4 đường ngắn nhất.
- Red Blob Games, "Introduction to the A\* Algorithm" (redblobgames.com/pathfinding/a-star/introduction.html): minh họa BFS, Dijkstra, A* trên lưới, rất hợp với SEAT-09.
- visualgo.net/en/dfsbfs và visualgo.net/en/sssp: xem BFS, DFS, Dijkstra chạy dạng hoạt hình.
- Javadoc của `java.util.ArrayDeque` và `java.util.PriorityQueue`.
