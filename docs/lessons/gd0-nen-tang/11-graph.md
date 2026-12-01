# G0.11 — Đồ thị: BFS, DFS, Dijkstra

> Mức: 🟢 · Đọc trong: 45 phút · Học trước: SEAT-09 · Roadmap: GĐ0 "Graph, BFS/DFS, Dijkstra"

## Vì sao cần?

Bản đồ đường đi, mạng bạn bè, phụ thuộc giữa các thư viện Maven, các service gọi nhau... đều là **đồ thị**. SEAT-09: "chỉ đường từ cửa vào tới ghế B5" là bài toán **tìm đường ngắn nhất** trên đồ thị.

## 1. Khái niệm

- **Đỉnh (vertex/node)**: một điểm (một ô lối đi, một người, một thư viện).
- **Cạnh (edge)**: nối hai đỉnh (đi được từ ô này sang ô kia).
- **Có hướng / vô hướng**: đường một chiều hay hai chiều.
- **Có trọng số**: mỗi cạnh có "chi phí" (khoảng cách, thời gian).

## 2. Biểu diễn

| Cách | Bộ nhớ | Kiểm tra cạnh (u,v) | Duyệt hàng xóm | Dùng khi |
|---|---|---|---|---|
| Ma trận kề `boolean[n][n]` | O(n²) | O(1) | O(n) | Đồ thị dày, n nhỏ |
| Danh sách kề `Map<Node, List<Node>>` | O(n + m) | O(bậc) | O(bậc) | Hầu hết trường hợp |
| **Lưới** `char[][]` | O(rows·cols) | — | 4 hướng | Bản đồ ô vuông (SEAT-09) |

Với lưới, không cần dựng đồ thị: hàng xóm của ô `(r, c)` là 4 ô trên/dưới/trái/phải.

```java
int[][] DIRS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
```

## 3. BFS: duyệt theo chiều rộng

Hình dung: **ném hòn đá xuống ao**. Sóng lan ra từng vòng: vòng 1 gồm mọi ô cách 1 bước, vòng 2 cách 2 bước...

→ Lần đầu tiên chạm tới đích chắc chắn là **đường ngắn nhất** (khi mọi cạnh có trọng số bằng nhau).

```java
/** BFS trên lưới. O(rows × cols). */
static int shortest(char[][] g, int[] start, int[] goal) {
  int rows = g.length, cols = g[0].length;
  int[][] dist = new int[rows][cols];
  for (int[] row : dist) Arrays.fill(row, -1);    // -1 = chưa thăm
  Deque<int[]> queue = new ArrayDeque<>();
  queue.offer(start);
  dist[start[0]][start[1]] = 0;

  while (!queue.isEmpty()) {
    int[] cur = queue.poll();
    if (cur[0] == goal[0] && cur[1] == goal[1]) return dist[cur[0]][cur[1]];
    for (int[] d : DIRS) {
      int r = cur[0] + d[0], c = cur[1] + d[1];
      if (r < 0 || r >= rows || c < 0 || c >= cols) continue;   // ra ngoài
      if (g[r][c] == '#' || dist[r][c] != -1) continue;         // vật cản / đã thăm
      dist[r][c] = dist[cur[0]][cur[1]] + 1;
      queue.offer(new int[] {r, c});
    }
  }
  return -1;   // không có đường
}
```

Muốn **in đường đi**: lưu thêm `parent[r][c]` (ô đi tới ô này), rồi lần ngược từ đích về.

## 4. DFS: duyệt theo chiều sâu

Hình dung: **đi mê cung bằng cách bám tay vào tường**: đi sâu hết mức, cụt thì quay lại ngã rẽ gần nhất.

- Dùng stack hoặc đệ quy.
- **Không** cho đường ngắn nhất.
- Dùng cho: kiểm tra có đường không, đếm vùng liền nhau, **phát hiện chu trình**, sắp xếp topo (thứ tự build các module phụ thuộc nhau).

## 5. Dijkstra: đường ngắn nhất khi có trọng số

Nếu lối đi có chi phí khác nhau (cầu thang = 3, lối thường = 1), BFS sai. **Dijkstra** luôn mở rộng ô có **tổng chi phí nhỏ nhất** hiện tại, dùng **min-heap** ([G0.09](09-heap.md)).

```java
PriorityQueue<int[]> pq = new PriorityQueue<>(Comparator.comparingInt(a -> a[2]));  // {r, c, cost}
pq.offer(new int[] {sr, sc, 0});
while (!pq.isEmpty()) {
  int[] cur = pq.poll();
  if (cur[2] > dist[cur[0]][cur[1]]) continue;      // bản cũ, bỏ qua
  for (int[] d : DIRS) {
    // ... nếu dist[cur] + weight(next) < dist[next] thì cập nhật và offer
  }
}
```

| | BFS | Dijkstra |
|---|---|---|
| Trọng số | Bằng nhau | Không âm, khác nhau |
| Cấu trúc | Queue | Min-heap |
| Big-O | O(V + E) | O((V + E) log V) |

## Trong TicketHub: SEAT-09

1. Đọc sơ đồ sân từ file text: `.` lối đi, `#` vật cản, `S` ghế, `E` cửa vào.
2. BFS từ cửa tới **ô lối đi kề ghế** đích.
3. In đường đi lên sơ đồ bằng `*`.
4. (Mở rộng) lối đi có trọng số → Dijkstra; so sánh kết quả với BFS.

```
E . . # .        E * * # .
# # . # .   →    # # * # .
S S . . S        S S * * B5
```

## Lỗi hay gặp

| Lỗi | Hậu quả |
|---|---|
| Đánh dấu "đã thăm" khi **lấy ra** thay vì khi **thêm vào** queue | Một ô vào queue nhiều lần, chậm |
| Quên kiểm tra biên lưới | `ArrayIndexOutOfBoundsException` |
| Dùng BFS cho đồ thị có trọng số | Kết quả không phải ngắn nhất |
| DFS đệ quy trên lưới rất lớn | `StackOverflowError` ([G0.14](14-he-dieu-hanh.md)) |

## Tóm tắt

- Đồ thị = đỉnh + cạnh; biểu diễn bằng danh sách kề hoặc lưới.
- BFS (queue) → đường ngắn nhất khi trọng số bằng nhau.
- DFS (stack/đệ quy) → khám phá, chu trình, topo.
- Dijkstra (heap) → đường ngắn nhất có trọng số không âm.

## Bài tập

1. Trên lưới không vật cản 3×3, từ góc trên trái tới góc dưới phải, BFS cho khoảng cách bao nhiêu?
2. Sửa hàm BFS để trả về **danh sách ô** trên đường đi.
3. Đếm số "vùng ghế" liền nhau (ghế `S` nối nhau theo 4 hướng) bằng DFS.
4. Vì sao Dijkstra không dùng được khi có trọng số âm?

<details>
<summary>Xem đáp án</summary>

1. 4 (2 bước xuống + 2 bước sang).
2. Thêm `int[][][] parent`; khi cập nhật `dist[r][c]` thì `parent[r][c] = cur`. Tới đích, lần theo `parent` về `start`, rồi đảo ngược danh sách.
3. ```java
   int regions(char[][] g) {
     int count = 0;
     for (int r = 0; r < g.length; r++)
       for (int c = 0; c < g[0].length; c++)
         if (g[r][c] == 'S') { count++; sink(g, r, c); }
     return count;
   }
   void sink(char[][] g, int r, int c) {
     if (r < 0 || r >= g.length || c < 0 || c >= g[0].length || g[r][c] != 'S') return;
     g[r][c] = 'v';     // đánh dấu đã thăm
     sink(g, r + 1, c); sink(g, r - 1, c); sink(g, r, c + 1); sink(g, r, c - 1);
   }
   ```
4. Dijkstra giả định một đỉnh đã lấy ra khỏi heap thì khoảng cách của nó là cuối cùng. Cạnh âm có thể làm một đường đi vòng sau đó rẻ hơn, phá giả định này. Khi có cạnh âm dùng Bellman-Ford.

</details>

## Đọc thêm

- visualgo.net/en/dfsbfs, visualgo.net/en/sssp
- redblobgames.com/pathfinding/a-star/introduction.html: BFS, Dijkstra, A* minh họa rất đẹp
- LeetCode: 200 Number of Islands, 1091 Shortest Path in Binary Matrix, 743 Network Delay Time
