# G0.08 — Cây và cây nhị phân tìm kiếm (BST)

| | |
|---|---|
| **Mức** | ⚪ Bổ trợ (không story M0 nào bắt buộc tự viết BST) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–2 giờ |
| **Cần biết trước** | [G0.04 Big-O](04-big-o.md) (log n) · [G0.06 Stack và queue](06-stack-queue.md) (duyệt theo tầng) · đệ quy cơ bản ([G0.13](13-ky-thuat-giai-thuat.md)) |
| **Dùng cho** | Nền cho [G0.09 Heap](09-heap.md) và [G0.10 Trie](10-trie.md) · `TreeMap`/`TreeSet` (liệt kê sự kiện theo ngày, sắp kết quả SEAT-06) · phương án `TreeSet` ở SEAT-03 · cây của `HashMap` ([G0.07](07-hash-map-set.md)) · B-tree index ở M3 ([G4.05](../gd4-backend/05-index.md)) |
| **Roadmap** | GĐ0 — Cấu trúc dữ liệu: tree, BST |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Dùng đúng thuật ngữ về cây và **dự đoán chính xác** kết quả của bốn cách duyệt cây.
2. **Mô phỏng bằng tay** thêm, tìm và xóa (đủ ba trường hợp) trên cây nhị phân tìm kiếm.
3. Giải thích vì sao BST có thể **suy biến thành danh sách**, và vì sao dữ liệu của TicketHub đặc biệt dễ gây ra chuyện này.
4. Giải thích ý tưởng của **cây tự cân bằng** (phép xoay, luật đỏ–đen) đủ để hiểu vì sao `TreeMap` luôn O(log n).
5. Dùng `TreeMap`/`TreeSet` đúng cách: `floor`, `ceiling`, `subMap`..., và tránh bẫy comparator "nuốt" phần tử.
6. **Chọn** đúng giữa `HashMap`, `TreeMap`, heap và mảng sắp xếp cho một bài toán cụ thể.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Trực giác ──► 3. Thuật ngữ cây ──► 4. Duyệt cây
                                                          │
 7. Suy biến ◄── 6. Xóa ◄── 5. BST: định nghĩa, tìm, thêm ◄┘
     │
     ▼
 8. Cây tự cân bằng ──► 9. TreeMap/TreeSet ──► 10. Chọn cấu trúc nào ──► 11. Luyện tập
                                                                            │
        15. Ôn tập ◄── 14. Phỏng vấn ◄── 13. Sai lầm hay gặp ◄── 12. Trong TicketHub
```

---

## 1. Bài toán: lịch sự kiện

### 1.1. Tình huống

TicketHub có vài trăm sự kiện, mỗi sự kiện một ngày diễn ra. Khách hàng và người tổ chức liên tục hỏi những câu như:

- "Từ ngày 5/3 trở đi, sự kiện **gần nhất** là gì?"
- "Liệt kê mọi sự kiện **trong tháng 3**."
- "Sự kiện **sớm nhất** và **muộn nhất** trong lịch?"

Trong khi đó, người tổ chức **thêm sự kiện mới** bất cứ lúc nào.

Hash map ở [G0.07](07-hash-map-set.md) trả lời rất nhanh câu "sự kiện có mã E7 là gì?", nhưng **bó tay** với các câu trên. Hàm băm cố tình rải các khóa ra lộn xộn, nên trong hash map không có khái niệm "gần nhất", "trong khoảng", "nhỏ nhất". Ta cần một cấu trúc **giữ thứ tự**.

### 1.2. Thử hai cách "ngây thơ"

Gọi n là số sự kiện.

**Cách A: mảng (hoặc `ArrayList`) luôn sắp xếp theo ngày**

Tìm "sự kiện gần nhất từ ngày X" bằng tìm kiếm nhị phân: O(log n). Rất tốt. Nhưng **thêm** một sự kiện phải chèn vào đúng chỗ, dịch mọi phần tử phía sau: O(n).

**Cách B: danh sách liên kết sắp xếp theo ngày**

Chèn chỉ là nối lại hai con trỏ, O(1)... **sau khi đã tìm được chỗ**. Nhưng danh sách liên kết không nhảy thẳng vào giữa được, nên tìm chỗ phải đi từ đầu: O(n). Tìm kiếm nhị phân cũng không làm được vì lý do đó.

### 1.3. Đặt lên bàn cân

| Cách | Thêm | Tìm "gần nhất ≥ X" | Liệt kê k sự kiện trong khoảng |
|---|---|---|---|
| Hash map | O(1) | **O(n)**: phải xét hết | **O(n)** |
| A. Mảng sắp xếp | **O(n)** | O(log n) | O(log n + k) |
| B. Danh sách liên kết sắp xếp | **O(n)** (tìm chỗ) | O(n) | O(n) |
| **BST cân bằng** (bài này) | **O(log n)** | **O(log n)** | **O(log n + k)** |

> 💬 **Nói thật:** ở M0 chỉ có vài trăm sự kiện, sắp xếp lại cả danh sách mỗi lần hỏi cũng chỉ mất vài micro giây. Không story M0 nào yêu cầu bạn **tự viết** BST, và trong code thật bạn sẽ dùng `TreeMap`. Ta vẫn học kỹ vì (1) heap ([G0.09](09-heap.md)) và trie ([G0.10](10-trie.md)) đều là cây, (2) bạn cần hiểu bên trong để dùng `TreeMap` không sai, và (3) index của database ở M3 là một họ hàng của BST (B-tree). Câu hỏi về BST cũng xuất hiện rất thường xuyên khi phỏng vấn.

### 1.4. Ý tưởng then chốt

Mảng sắp xếp có **tìm kiếm nhị phân** tuyệt vời nhưng chèn đắt, vì các phần tử bị "dính" vào vị trí liền nhau. Danh sách liên kết chèn rẻ vì các phần tử nối bằng **con trỏ**, nhưng mất khả năng nhảy vào giữa.

BST kết hợp cả hai: nó **đóng băng các bước của tìm kiếm nhị phân thành con trỏ**. Mỗi nút là một "điểm giữa", con trỏ trái dẫn tới nửa nhỏ hơn, con trỏ phải dẫn tới nửa lớn hơn. Tìm vẫn là chia đôi, còn chèn chỉ là gắn thêm một nút ở cuối đường đi.

---

## 2. Trực giác: trò chơi đoán số

Bạn nghĩ một số từ 1 đến 100, mình đoán. Mỗi lần bạn chỉ trả lời "lớn hơn", "nhỏ hơn" hoặc "đúng rồi". Chiến lược tốt nhất là luôn đoán **số ở giữa** khoảng còn lại:

```
Đoán 50 → "nhỏ hơn"  → còn 1..49
Đoán 25 → "lớn hơn"  → còn 26..49
Đoán 37 → "nhỏ hơn"  → còn 26..36
...
```

Mỗi câu hỏi loại một nửa, nên tối đa khoảng 7 câu là đoán ra (2⁷ = 128 ≥ 100).

Bây giờ hãy **vẽ toàn bộ chiến lược** ra giấy: câu hỏi đầu tiên ở trên cùng, mỗi câu trả lời "nhỏ hơn" là một mũi tên sang trái tới câu hỏi tiếp theo, "lớn hơn" là mũi tên sang phải:

```
              50
           /      \
        25          75
       /  \        /  \
     12    37    62    87
     ...   ...   ...   ...
```

Hình vẽ đó **chính là một BST**. Tìm một số trong BST là chơi lại trò đoán số theo đúng kịch bản đã vẽ sẵn.

| Trò đoán số | BST |
|---|---|
| Một câu hỏi "là X phải không?" | Một nút có khóa X |
| Trả lời "nhỏ hơn" → câu hỏi tiếp theo | Con trỏ trái |
| Trả lời "lớn hơn" → câu hỏi tiếp theo | Con trỏ phải |
| Số câu hỏi tối đa | Chiều cao của cây |
| Kịch bản đoán dở (luôn đoán số nhỏ nhất còn lại) | Cây suy biến (mục 7) |

Dòng cuối là điểm yếu chết người của BST: nếu kịch bản không chia đôi khéo, bạn phải hỏi tới 100 câu.

---

## 3. Thuật ngữ về cây

Cây không chỉ có trong thuật toán. Bố cục một địa điểm trong TicketHub cũng là một cây:

```
              Sân vận động           ← gốc (root): nút trên cùng, không có cha
             /            \
         Khu VIP        Khu Standard  ← con (child) của gốc; hai nút này là anh em (sibling)
         /     \               \
    Hàng A    Hàng B         Hàng C   ← lá (leaf): không có con
```

| Thuật ngữ | Nghĩa |
|---|---|
| **Nút** (node) | Một phần tử của cây |
| **Cha / con** (parent / child) | Hai nút nối trực tiếp, cha ở trên |
| **Gốc** (root) | Nút duy nhất không có cha |
| **Lá** (leaf) | Nút không có con |
| **Cây con** (subtree) | Một nút cùng toàn bộ con cháu của nó |
| **Độ sâu** (depth) của nút | Số cạnh từ gốc xuống nút đó; gốc có độ sâu 0 |
| **Chiều cao** (height) của cây | Số **nút** trên đường dài nhất từ gốc xuống lá; cây rỗng cao 0 |
| **Cây nhị phân** (binary tree) | Mỗi nút có **tối đa 2** con, phân biệt con trái và con phải |

> ⚠️ Sách khác nhau định nghĩa chiều cao khác nhau: có sách đếm **cạnh** (cây một nút cao 0), có sách đếm **nút** (cây một nút cao 1). Bài này đếm **nút** cho khớp với code `height` bên dưới. Khi đọc tài liệu khác, xem họ dùng quy ước nào.

Cây nhị phân trong Java chỉ là các đối tượng trỏ vào nhau:

```java
final class Node {
  int key;
  Node left;    // null nếu không có con trái
  Node right;   // null nếu không có con phải
}

/** Chiều cao tính theo số nút; cây rỗng cao 0. */
static int height(Node n) {
  if (n == null) {
    return 0;
  }
  return 1 + Math.max(height(n.left), height(n.right));
}
```

Một tính chất về số lượng nên nhớ: cây nhị phân có chiều cao h chứa **tối đa 2ʰ − 1** nút (tầng 1 có 1 nút, tầng 2 có 2, tầng 3 có 4, ...). Đảo lại: muốn chứa n nút thì chiều cao **ít nhất** khoảng log₂ n. Đây là chiều cao lý tưởng mà mọi cây cân bằng nhắm tới.

---

## 4. Duyệt cây: thăm mọi nút theo thứ tự nào?

Ta dùng cây ví dụ sau xuyên suốt bài (mục 5 sẽ dựng nó từng bước):

```
                15
             /      \
           8          22
         /   \       /   \
        4     11    18    27
             /  \     \
           10    13    20
```

### 4.1. Bốn cách duyệt

Ba cách đầu khác nhau ở **lúc nào thăm nút hiện tại** so với hai cây con:

| Cách | Thứ tự | Kết quả trên cây ví dụ (đã chạy thử) | Dùng khi |
|---|---|---|---|
| **Pre-order** | nút → trái → phải | 15, 8, 4, 11, 10, 13, 22, 18, 20, 27 | Sao chép cây, in cấu trúc thư mục |
| **In-order** | trái → nút → phải | 4, 8, 10, 11, 13, 15, 18, 20, 22, 27 | BST: ra dãy **tăng dần** |
| **Post-order** | trái → phải → nút | 4, 10, 13, 11, 8, 20, 18, 27, 22, 15 | Xóa cây, tính kích thước thư mục (phải biết con trước cha) |
| **Level-order** (BFS) | từng tầng, trái sang phải | 15, 8, 22, 4, 11, 18, 27, 10, 13, 20 | Tìm đường ngắn nhất, in theo tầng |

Ba cách đầu viết bằng đệ quy rất gọn. In-order:

```java
static void inOrder(Node n, List<Integer> out) {
  if (n == null) {
    return;                 // điều kiện dừng: cây rỗng thì không làm gì
  }
  inOrder(n.left, out);     // 1. cả cây con trái
  out.add(n.key);           // 2. chính nút này
  inOrder(n.right, out);    // 3. cả cây con phải
}
```

Đổi chỗ dòng `out.add` lên đầu là pre-order, xuống cuối là post-order.

Level-order dùng **queue** ([G0.06](06-stack-queue.md)): lấy nút ở đầu hàng ra, thăm nó, xếp hai con vào cuối hàng.

```java
static List<Integer> levelOrder(Node root) {
  List<Integer> out = new ArrayList<>();
  Deque<Node> queue = new ArrayDeque<>();
  if (root != null) {
    queue.add(root);
  }
  while (!queue.isEmpty()) {
    Node n = queue.poll();
    out.add(n.key);
    if (n.left != null) {
      queue.add(n.left);
    }
    if (n.right != null) {
      queue.add(n.right);
    }
  }
  return out;
}
```

### 4.2. Đệ quy chạy thế nào: theo dõi call stack

Lấy cây nhỏ `8(4, 11)` để thấy in-order thật sự đi những bước nào. Mỗi dòng là một lời gọi đang nằm trên **call stack** (ngăn xếp lời gọi):

```
inOrder(8)                       stack: [8]
  inOrder(4)                     stack: [8, 4]
    inOrder(null) → return       stack: [8, 4, null] rồi bỏ null
    out.add(4)          out = [4]
    inOrder(null) → return
  ← trở về 8                     stack: [8]
  out.add(8)            out = [4, 8]
  inOrder(11)                    stack: [8, 11]
    inOrder(null) → return
    out.add(11)         out = [4, 8, 11]
    inOrder(null) → return
  ← trở về 8
← xong
```

Độ sâu của call stack bằng **chiều cao** của cây. Với cây cân bằng 1 triệu nút, chỉ khoảng 20 tầng. Với cây suy biến (mục 7), có thể là 1 triệu tầng, và Java sẽ ném `StackOverflowError` từ lâu trước đó.

> ✅ **Tự kiểm tra 4:** Với cây `50(30(20, 40), 70(60, 80))`, viết kết quả pre-order và post-order. Phần tử **cuối cùng** của post-order luôn là gì?
> <details><summary>Đáp án</summary>Pre-order: 50, 30, 20, 40, 70, 60, 80. Post-order: 20, 40, 30, 60, 80, 70, 50. Phần tử cuối của post-order luôn là <b>gốc</b>, vì gốc chỉ được thăm sau khi xong cả hai cây con. (Tương tự, phần tử đầu tiên của pre-order luôn là gốc.)</details>

---

## 5. Cây nhị phân tìm kiếm (BST)

### 5.1. Định nghĩa chính xác

**BST** là cây nhị phân thỏa **bất biến** sau tại **mọi** nút x:

- **Mọi** khóa trong cây con **trái** của x đều **nhỏ hơn** khóa của x.
- **Mọi** khóa trong cây con **phải** của x đều **lớn hơn** khóa của x.

(Bài này giả sử các khóa không trùng nhau, giống `TreeMap`: thêm khóa đã có thì chỉ thay giá trị.)

Chữ "mọi" là chỗ hay sai nhất. Chỉ kiểm tra **con trực tiếp** là không đủ:

```
      10
     /  \
    5    20
     \
      15        ← 15 > 5 nên đúng chỗ so với cha là 5,
                  nhưng 15 nằm trong cây con TRÁI của 10 mà 15 > 10 → KHÔNG phải BST
```

Mình đã chạy thử: một hàm kiểm tra chỉ so cha với con trực tiếp trả về `true` cho cây này, hàm kiểm tra đúng (theo khoảng giá trị, Bài 3 ở mục 11) trả về `false`.

### 5.2. Tìm kiếm

Bắt đầu từ gốc. Bằng thì thấy; nhỏ hơn thì rẽ trái; lớn hơn thì rẽ phải; gặp `null` thì không có.

```java
static boolean contains(Node n, int key) {
  while (n != null) {
    if (key == n.key) {
      return true;
    }
    n = key < n.key ? n.left : n.right;
  }
  return false;
}
```

Tìm **13** và **14** trên cây ví dụ:

```
Tìm 13:                              Tìm 14:
  15: 13 < 15 → trái                   15: 14 < 15 → trái
   8: 13 > 8  → phải                    8: 14 > 8  → phải
  11: 13 > 11 → phải                   11: 14 > 11 → phải
  13: bằng → THẤY (4 nút)              13: 14 > 13 → phải → null → KHÔNG CÓ (4 nút)
```

Mỗi bước đi xuống một tầng, nên số nút phải xét **tối đa bằng chiều cao** h. Tìm là **O(h)**.

Vì sao loại được cả nhánh mà không bỏ sót? Ở nút 15, ta biết **mọi** khóa bên phải đều > 15 (bất biến), mà 13 < 15, nên 13 chắc chắn không nằm bên phải. Đó chính là lý do chữ "mọi" trong định nghĩa quan trọng.

### 5.3. Thêm: đi như tìm, gặp chỗ trống thì gắn vào

Thêm luôn diễn ra **ở lá**: đi theo đúng đường của phép tìm, tới chỗ `null` nào thì gắn nút mới vào đó. Dựng cây ví dụ bằng cách thêm lần lượt **15, 8, 22, 4, 11, 18, 27, 10, 13, 20** (mỗi trạng thái dưới đây đã được kiểm tra bằng code):

```
thêm 15:   15                    (cây rỗng → thành gốc)

thêm 8:    15                    8 < 15 → trái trống → gắn
          /
         8

thêm 22:   15                    22 > 15 → phải trống → gắn
          /  \
         8    22

thêm 4:     15                   4 < 15 → trái; 4 < 8 → trái trống → gắn
           /  \
          8    22
         /
        4

thêm 11:    15                   11 < 15 → trái; 11 > 8 → phải trống → gắn
           /  \
          8    22
         / \
        4   11

thêm 18, 27 (tương tự, vào hai bên của 22):
             15
           /    \
          8      22
         / \    /  \
        4  11  18   27

thêm 10:   10 < 15 → trái; 10 > 8 → phải; 10 < 11 → trái trống → gắn dưới 11
thêm 13:   13 < 15 → trái; 13 > 8 → phải; 13 > 11 → phải trống → gắn dưới 11
thêm 20:   20 > 15 → phải; 20 < 22 → trái; 20 > 18 → phải trống → gắn dưới 18

                15
             /      \
           8          22
         /   \       /   \
        4     11    18    27
             /  \     \
           10    13    20
```

Chi phí thêm cũng là **O(h)**: đi hết một đường từ gốc xuống.

Cài đặt bằng **vòng lặp** (không đệ quy, để không bị tràn stack khi cây sâu):

```java
static Node insert(Node root, int key) {
  if (root == null) {
    return new Node(key);
  }
  Node cur = root;
  while (true) {
    if (key == cur.key) {
      return root;                      // đã có, không thêm
    }
    if (key < cur.key) {
      if (cur.left == null) {
        cur.left = new Node(key);
        return root;
      }
      cur = cur.left;
    } else {
      if (cur.right == null) {
        cur.right = new Node(key);
        return root;
      }
      cur = cur.right;
    }
  }
}
```

(Đoạn này giả sử `Node` có constructor `Node(int key)`.)

### 5.4. Vì sao in-order của BST luôn tăng dần?

Lập luận theo kiểu quy nạp (chứng minh từ cây nhỏ lên cây lớn):

- Cây rỗng hoặc một nút: hiển nhiên đúng.
- Cây có gốc x: in-order in ra **(in-order của cây con trái) → x → (in-order của cây con phải)**. Theo giả thiết quy nạp, hai phần trong ngoặc đã tăng dần. Theo bất biến BST, mọi khóa bên trái < x < mọi khóa bên phải. Ghép ba đoạn lại thì cả dãy tăng dần.

Đây là lý do `TreeMap` duyệt khóa theo thứ tự tăng dần: iterator của nó chính là một phép duyệt in-order.

### 5.5. Nhỏ nhất, lớn nhất, floor, ceiling

- **Nhỏ nhất:** đi trái mãi tới khi hết. Trên cây ví dụ: 15 → 8 → 4. **Lớn nhất:** đi phải mãi: 15 → 22 → 27.
- **floor(x)**: khóa lớn nhất mà **≤ x**. **ceiling(x)**: khóa nhỏ nhất mà **≥ x**.

Tìm `floor(14)` trên cây ví dụ. Mẹo: mỗi lần **rẽ phải** ở nút k, k là một "ứng viên" (k < 14), nhớ lại ứng viên mới nhất.

```
15: 14 < 15 → rẽ trái (15 quá lớn, không phải ứng viên)
 8: 14 > 8  → ứng viên = 8,  rẽ phải
11: 14 > 11 → ứng viên = 11, rẽ phải
13: 14 > 13 → ứng viên = 13, rẽ phải → null
Kết quả: floor(14) = 13
```

Tương tự `ceiling(14)` = 15 (đã chạy thử). Cả hai đều O(h). Hash map không làm được hai thao tác này, đó là lý do mục 1 cần cây.

---

## 6. Xóa: ba trường hợp

Xóa là thao tác khó nhất, vì phải giữ bất biến BST sau khi một nút biến mất. Trước hết tìm nút cần xóa (O(h)), rồi xét **số con** của nó.

Ta xóa lần lượt **8, 4, 18, 15** khỏi cây ví dụ. Mỗi trạng thái dưới đây đã chạy thử.

### 6.1. Trường hợp 3 trước, vì nó thú vị nhất: nút có **hai con** (xóa 8)

Nút 8 có hai con (4 và 11). Không thể gỡ 8 ra mà không làm "mồ côi" một trong hai nhánh. Mẹo: tìm một nút khác **thay vào chỗ 8** mà vẫn giữ được luật "trái < nó < phải". Ứng viên hoàn hảo là **successor** (phần tử kế tiếp): **khóa nhỏ nhất trong cây con phải** của 8.

```
Cây con phải của 8 là 11(10, 13). Đi trái mãi: 11 → 10. Successor = 10.

Trước:          15                  Sau:           15
             /      \                           /      \
           8          22                      10         22
         /   \       /  \                    /   \       /  \
        4     11    18   27                 4     11    18   27
             /  \     \                             \     \
           10    13    20                            13    20

Các bước: chép khóa 10 lên chỗ của 8, rồi xóa nút 10 cũ trong cây con phải.
```

Vì sao successor luôn hợp lệ?

- Nó nằm trong cây con phải của 8, nên **lớn hơn mọi khóa bên trái** (4).
- Nó là nhỏ nhất bên phải, nên **nhỏ hơn mọi khóa còn lại bên phải** (11, 13).
- Nó **không có con trái** (nếu có thì đã có khóa nhỏ hơn nó bên phải). Vì vậy xóa nút successor cũ luôn rơi vào trường hợp 1 hoặc 2, rất dễ.

Dùng **predecessor** (lớn nhất trong cây con trái, ở đây là 4) cũng đúng, theo lý lẽ đối xứng.

### 6.2. Trường hợp 1: nút **lá** (xóa 4)

Chỉ cần cắt nó khỏi cha: con trái của 10 thành `null`.

```
               15
            /      \
          10         22
            \       /  \
             11    18   27
               \     \
                13    20
```

### 6.3. Trường hợp 2: nút có **một con** (xóa 18)

Cho đứa con duy nhất (20) **lên thế chỗ**. Mọi khóa trong nhánh của 20 vốn đã nằm đúng phía so với tổ tiên của 18, nên vẫn hợp lệ.

```
               15
            /      \
          10         22
            \       /  \
             11    20   27
               \
                13
```

### 6.4. Xóa gốc (15): lại là trường hợp hai con

Successor của 15 là nhỏ nhất trong cây con phải `22(20, 27)`, tức **20**. Chép 20 lên gốc, xóa nút 20 cũ (là lá).

```
               20
            /      \
          10         22
            \          \
             11         27
               \
                13
```

In-order sau cả bốn lần xóa: 10, 11, 13, 20, 22, 27. Vẫn tăng dần, bất biến được giữ.

### 6.5. Code

```java
/** Xóa key khỏi cây gốc n, trả về gốc mới của cây con này. */
static Node delete(Node n, int key) {
  if (n == null) {
    return null;                        // không có key
  }
  if (key < n.key) {
    n.left = delete(n.left, key);
  } else if (key > n.key) {
    n.right = delete(n.right, key);
  } else if (n.left == null) {
    return n.right;                     // TH1 (lá) và TH2 (chỉ có con phải)
  } else if (n.right == null) {
    return n.left;                      // TH2 (chỉ có con trái)
  } else {
    Node succ = n.right;                // TH3: tìm successor
    while (succ.left != null) {
      succ = succ.left;
    }
    n.key = succ.key;                   // chép khóa lên
    n.right = delete(n.right, succ.key); // xóa successor cũ (TH1 hoặc TH2)
  }
  return n;
}
```

Chi phí: tìm nút O(h), tìm successor O(h), xóa successor O(h). Tổng **O(h)**.

> ✅ **Tự kiểm tra 6:** Trong cây ví dụ ban đầu (trước khi xóa gì), nếu xóa 22 thì successor là ai, và cây con phải của gốc trông thế nào sau đó?
> <details><summary>Đáp án</summary>22 có hai con (18 và 27). Successor là nhỏ nhất trong cây con phải của 22, tức là chính 27 (27 không có con trái). Chép 27 lên chỗ 22, xóa nút 27 cũ (lá). Cây con phải của gốc thành <code>27(18(., 20), .)</code>.</details>

---

## 7. Suy biến: khi BST thành danh sách

### 7.1. Thử nghiệm

Mọi thao tác ở mục 5–6 đều là **O(h)**. Câu hỏi là h bằng bao nhiêu. Thêm 1, 2, 3, 4, 5 theo thứ tự **tăng dần**:

```
1
 \
  2
   \
    3
     \
      4
       \
        5
```

Mỗi khóa mới đều lớn hơn mọi khóa cũ, nên luôn rẽ phải. Cây thành một **danh sách liên kết** đội lốt cây: h = n, mọi thao tác là **O(n)**.

Ngay cả 3 phần tử cũng thấy rõ: trong 6 thứ tự thêm có thể có của {1, 2, 3}, chỉ 2 thứ tự (2 đứng đầu) cho cây cân bằng cao 2; 4 thứ tự còn lại cho cây cao 3 (đã chạy thử cả 6).

Số đo thật (BST tự viết, không tự cân bằng, chạy trên JDK 21):

| Dữ liệu | n | Chiều cao | log₂ n |
|---|---|---|---|
| Tăng dần 1..n | 1.000 | **1.000** | ≈ 10 |
| Xáo trộn ngẫu nhiên (4 seed khác nhau) | 1.000 | 20, 21, 24, 27 | ≈ 10 |
| Xáo trộn ngẫu nhiên (4 seed khác nhau) | 100.000 | 38, 41, 41, 44 | ≈ 16,6 |

Với cây suy biến 1.000 nút, tìm khóa 1.000 phải xét đủ **1.000 nút**. Thêm 100.000 khóa tăng dần bằng hàm `insert` **đệ quy** còn tệ hơn: trên máy thử, chương trình ném `StackOverflowError` ở khoảng khóa thứ 20.700 (con số này phụ thuộc kích thước stack của máy).

Dữ liệu ngẫu nhiên cho cây cao khoảng 2–3 lần log₂ n: không đẹp như cây cân bằng hoàn hảo, nhưng vẫn là O(log n). Vấn đề là **dữ liệu thật hiếm khi ngẫu nhiên**.

### 7.2. Vì sao TicketHub đặc biệt dễ dính

Nhìn lại dữ liệu của TicketHub:

- Mã sự kiện sinh **tăng dần**: E1, E2, E3...
- Mã lượt giữ, mã booking: tăng dần.
- Thời điểm hết hạn của lượt giữ (`expiresAt` ở SEAT-03): lượt giữ tạo sau thường hết hạn sau, tức gần như **tăng dần**.
- Người tổ chức thường nhập sự kiện theo thứ tự ngày.

Một BST tự viết với các khóa này sẽ suy biến gần như chắc chắn. Đây không phải chuyện lý thuyết: đó là lý do không ai dùng BST thô trong code thật, mà dùng **cây tự cân bằng**.

---

## 8. Cây tự cân bằng

**Cây tự cân bằng** là BST tự sửa hình dạng sau mỗi lần thêm hoặc xóa, sao cho chiều cao luôn là **O(log n)** bất kể thứ tự dữ liệu. Công cụ sửa hình dạng là **phép xoay**.

### 8.1. Phép xoay (rotation)

Xoay trái tại nút x (có con phải y):

```
        x                              y
       / \        xoay trái tại x     / \
      A   y      ───────────────►    x   C
         / \                        / \
        B   C                      A   B
```

A, B, C là các cây con bất kỳ. Kiểm tra bất biến: trước khi xoay, thứ tự in-order là **A, x, B, y, C**. Sau khi xoay, vẫn là **A, x, B, y, C**. Phép xoay **giữ nguyên bất biến BST**, chỉ đổi hình dạng: y lên một tầng, x xuống một tầng. Nó chỉ đổi 3 con trỏ, nên tốn **O(1)**. (Xoay phải là phép ngược lại.)

Áp dụng cho chuỗi suy biến 10 → 20 → 30: xoay trái tại 10.

```
  10                      20
    \       xoay trái    /  \
     20    ──────────►  10   30
       \
        30
```

Từ cao 3 xuống cao 2. Cây tự cân bằng làm đúng việc này, một cách có hệ thống, sau mỗi thao tác.

### 8.2. Hai họ cây phổ biến

**AVL** (Adelson-Velsky và Landis, 1962): tại **mọi** nút, chiều cao hai cây con chênh nhau **tối đa 1**. Luật chặt, nên cây rất thấp (khoảng 1,44 log₂ n trong trường hợp xấu nhất), tìm kiếm nhanh, nhưng thêm và xóa phải xoay nhiều hơn.

**Đỏ–đen** (red-black): mỗi nút được tô **đỏ** hoặc **đen**, và cây giữ 5 luật (theo CLRS, chương 13):

1. Mỗi nút là đỏ hoặc đen.
2. Gốc là đen.
3. Các con `null` (lá rỗng) được coi là đen.
4. Nút đỏ **không có con đỏ** (không có hai nút đỏ liền nhau trên một đường đi).
5. Từ một nút bất kỳ xuống mọi lá rỗng bên dưới, **số nút đen trên đường đi là như nhau**.

Vì sao 5 luật này giữ cây thấp? Gọi số nút đen trên mỗi đường là b (luật 5). Đường **ngắn nhất** có thể là toàn nút đen: dài b. Đường **dài nhất** xen kẽ đen–đỏ (luật 4 cấm hai đỏ liền nhau): dài tối đa 2b. Vậy **đường dài nhất không quá 2 lần đường ngắn nhất**, cây không thể lệch hẳn về một phía. Chứng minh đầy đủ trong CLRS cho kết quả: chiều cao ≤ **2 log₂(n + 1)**.

### 8.3. Xem `TreeMap` tự cân bằng từng bước

`java.util.TreeMap` là cây đỏ–đen (Javadoc ghi: *"A Red-Black tree based NavigableMap implementation"*). Mình thêm 10, 20, ..., 70 (tăng dần, đúng kiểu dữ liệu làm BST thô suy biến) vào một `TreeMap`, rồi đọc cấu trúc bên trong qua reflection sau mỗi lần thêm. Ký hiệu: `B` = đen, `R` = đỏ.

```
put 10:  10B                            gốc luôn đen

put 20:  10B                            nút mới luôn tô đỏ; cha đen → hợp lệ
           \
           20R

put 30:  20B                            30R dưới 20R: vi phạm luật 4.
        /   \                           "Chú" của 30 (con trái của 10) là null, tức đen
      10R   30R                         → XOAY TRÁI tại 10 và đổi màu
                                        (giống hệt ví dụ ở mục 8.1)

put 40:  20B                            40R dưới 30R: vi phạm. Chú của 40 là 10R (đỏ)
        /   \                           → không xoay, chỉ ĐỔI MÀU: 10, 30 thành đen,
      10B   30B                           20 thành đỏ; nhưng 20 là gốc nên tô lại đen
              \
              40R

put 50:  20B                            50R dưới 40R, chú (con trái của 30) là null
        /   \                           → XOAY TRÁI tại 30, đổi màu
      10B   40B
           /   \
         30R   50R

put 60:  20B                            60R dưới 50R, chú là 30R (đỏ) → ĐỔI MÀU:
        /   \                           30, 50 thành đen, 40 thành đỏ; cha của 40 là 20
      10B   40R                         (đen) nên dừng
           /   \
         30B   50B
                 \
                 60R

put 70:  20B                            70R dưới 60R, chú là null → XOAY TRÁI tại 50
        /   \
      10B   40R
           /   \
         30B   60B
              /   \
            50R   70R
```

Chỉ có hai "chiêu": **chú đỏ thì đổi màu** (và đẩy vấn đề lên trên), **chú đen thì xoay** (và xong). Mỗi lần thêm chỉ tốn O(log n) cho việc đi xuống, cộng tối đa vài phép xoay. Bạn **không cần thuộc** đủ các trường hợp (còn có biến thể "zig-zag" cần xoay hai lần); điều cần nhớ là cây tự sửa bằng đổi màu và xoay, mỗi lần chi phí O(log n).

Kết quả ở quy mô lớn (đọc chiều cao `TreeMap` bằng reflection, JDK 21):

| Dữ liệu thêm vào | n | Chiều cao BST thô | Chiều cao `TreeMap` | Giới hạn 2 log₂(n+1) |
|---|---|---|---|---|
| Tăng dần | 1.000.000 | 1.000.000 (và tràn stack nếu đệ quy) | **37** | ≈ 39,9 |
| Xáo trộn | 1.000.000 | (không đo) | **24** | ≈ 39,9 |

Một triệu khóa tăng dần, `TreeMap` chỉ cao 37 tầng. Tìm một khóa tốn tối đa 37 lần so sánh thay vì 1 triệu.

### 8.4. AVL hay đỏ–đen?

| | AVL | Đỏ–đen |
|---|---|---|
| Luật cân bằng | Chặt: chênh chiều cao ≤ 1 | Lỏng hơn: đường dài ≤ 2 × đường ngắn |
| Chiều cao tệ nhất | ≈ 1,44 log₂ n | ≤ 2 log₂(n + 1) |
| Tìm kiếm | Nhanh hơn một chút | Chậm hơn một chút |
| Thêm/xóa | Xoay nhiều hơn | Ít xoay hơn |
| Ai dùng | Thường gặp trong giáo trình, một số cơ sở dữ liệu trong bộ nhớ | `TreeMap`, `TreeSet`, cây trong ngăn của `HashMap`, nhân Linux (`lib/rbtree`) |

Thư viện chuẩn thường chọn đỏ–đen vì nó cân bằng tốt giữa đọc và ghi.

### 8.5. Nhìn trước M3: B-tree

Đĩa (và cả SSD) đọc dữ liệu theo **khối** (trang, page) vài KB, và mỗi lần đọc chậm hơn RAM hàng nghìn lần. Một cây đỏ–đen 1 triệu nút cao khoảng 20–40 tầng; nếu mỗi tầng là một lần đọc đĩa thì quá chậm.

**B-tree** (và biến thể B+tree mà PostgreSQL dùng cho index) giải quyết bằng cách cho mỗi nút chứa **rất nhiều khóa** (hàng trăm), vừa khít một trang đĩa, nên có hàng trăm con. Cây trở nên **rất thấp**: vài tầng là đủ cho hàng triệu dòng. Ý tưởng vẫn y như BST (khóa trong nút chia khoảng giá trị cho các con, tìm bằng cách đi từ gốc xuống), chỉ là "rộng" thay vì "cao". Câu lệnh `WHERE starts_at >= '2027-03-05' ORDER BY starts_at LIMIT 1` ở M3 chính là `ceilingEntry` chạy trên B-tree. Chi tiết ở [G4.05](../gd4-backend/05-index.md).

---

## 9. `TreeMap` và `TreeSet` trong Java

### 9.1. API: những câu hỏi mà hash map không trả lời được

`TreeMap` implement `NavigableMap`. Ví dụ với lịch sự kiện (kết quả bên phải đã chạy thử):

```java
TreeMap<LocalDate, String> byDate = new TreeMap<>();
byDate.put(LocalDate.of(2027, 3, 1), "Rock Night");
byDate.put(LocalDate.of(2027, 3, 8), "Jazz Day");
byDate.put(LocalDate.of(2027, 3, 15), "Romance Show");
byDate.put(LocalDate.of(2027, 4, 2), "Summer Gala");

LocalDate d = LocalDate.of(2027, 3, 5);
byDate.ceilingEntry(d);             // 2027-03-08=Jazz Day     (nhỏ nhất ≥ 5/3)
byDate.floorEntry(d);               // 2027-03-01=Rock Night   (lớn nhất ≤ 5/3)
byDate.higherKey(LocalDate.of(2027, 3, 8));   // 2027-03-15  (nhỏ nhất > 8/3, NGHIÊM NGẶT)
byDate.ceilingKey(LocalDate.of(2027, 3, 8));  // 2027-03-08  (≥ thì lấy chính nó)
byDate.lowerKey(LocalDate.of(2027, 3, 1));    // null        (không có gì < 1/3)
byDate.ceilingKey(LocalDate.of(2027, 5, 1));  // null        (không có gì ≥ 1/5)

byDate.firstKey();                  // 2027-03-01
byDate.lastKey();                   // 2027-04-02
byDate.subMap(LocalDate.of(2027, 3, 1), true, LocalDate.of(2027, 3, 31), true);
                                    // 3 sự kiện tháng 3
byDate.headMap(LocalDate.of(2027, 3, 8));   // {2027-03-01=Rock Night}  ← KHÔNG gồm 8/3
byDate.tailMap(LocalDate.of(2027, 3, 8));   // từ 8/3 trở đi            ← CÓ gồm 8/3
byDate.descendingMap();             // duyệt ngược
```

| Method | Nghĩa | Không có thì |
|---|---|---|
| `floorKey(x)` | lớn nhất **≤** x | `null` |
| `ceilingKey(x)` | nhỏ nhất **≥** x | `null` |
| `lowerKey(x)` | lớn nhất **<** x | `null` |
| `higherKey(x)` | nhỏ nhất **>** x | `null` |
| `headMap(x)` | các khóa **<** x | map rỗng |
| `tailMap(x)` | các khóa **≥** x | map rỗng |
| `subMap(a, true, b, true)` | a ≤ khóa ≤ b | map rỗng |
| `pollFirstEntry()` | lấy và xóa nhỏ nhất | `null` |

Javadoc của `TreeMap` **cam kết** `get`, `put`, `remove`, `containsKey` là O(log n). Các phép `floor`/`ceiling`/... cũng đi một đường từ gốc xuống nên O(log n). `subMap`, `headMap`, `tailMap` trả về một **view** (cửa sổ nhìn vào map gốc, không chép dữ liệu): tạo view gần như không tốn gì, duyệt k phần tử trong đó tốn O(log n + k) (O(log n) để tìm phần tử đầu tiên).

`TreeSet` là `TreeMap` chỉ dùng khóa (mình kiểm tra bằng reflection: trường bên trong của `TreeSet` là một `java.util.TreeMap`), y như `HashSet` là `HashMap` ở [G0.07](07-hash-map-set.md). Nó có `floor`, `ceiling`, `first`, `pollFirst`, `headSet`...

### 9.2. Thứ tự đến từ đâu?

`TreeMap` cần **so sánh** các khóa, theo một trong hai cách:

- **Thứ tự tự nhiên:** khóa implement `Comparable` (`String`, `Integer`, `LocalDate`, `Instant`, và `SeatCode` của TicketHub).
- **Comparator** truyền vào constructor: `new TreeMap<>(Comparator.comparing(...))`.

`TreeMap` **không dùng `equals` và `hashCode`**. Với nó, hai khóa "bằng nhau" khi và chỉ khi `compare` trả về 0. Điều này dẫn tới cái bẫy lớn nhất ở mục 9.3.

Ví dụ thứ tự tự nhiên của `SeatCode` (đã chạy thử với đúng class `SeatCode` của repo):

```java
new TreeSet<>(List.of(SeatCode.parse("A10"), SeatCode.parse("A2"),
                      SeatCode.parse("B1"), SeatCode.parse("A1")));
// [A1, A2, A10, B1]          ← theo hàng rồi theo số, đúng ý người dùng

new TreeSet<>(List.of("A10", "A2", "B1", "A1"));
// [A1, A10, A2, B1]          ← chuỗi so từng ký tự: '1' < '2' nên "A10" < "A2"
```

Đây là lý do Javadoc của `SeatCode` nói rõ thứ tự "theo hàng rồi theo số, không theo chuỗi".

### 9.3. Bốn cái bẫy

**Bẫy 1: comparator coi hai phần tử khác nhau là "bằng nhau" → phần tử bị nuốt**

```java
record Ev(String name, LocalDate date) {}

TreeSet<Ev> bad = new TreeSet<>(Comparator.comparing(Ev::date));
bad.add(new Ev("Rock Night", LocalDate.of(2027, 3, 1)));   // true
bad.add(new Ev("Jazz Day",   LocalDate.of(2027, 3, 1)));   // FALSE: cùng ngày → compare = 0
bad.size();                                                // 1  ← Jazz Day biến mất!
```

Đã chạy thử đúng như trên. Không có exception, không có cảnh báo. Sửa: thêm tiêu chí phụ để **mọi phần tử khác nhau đều phân biệt được**:

```java
new TreeSet<>(Comparator.comparing(Ev::date).thenComparing(Ev::name));   // size = 2
```

Trong TicketHub, tiêu chí phụ an toàn nhất là **ID** (luôn duy nhất), ví dụ `comparing(Event::startsAt).thenComparing(e -> e.id().value())`. Javadoc gọi yêu cầu này là comparator phải **nhất quán với `equals`** (consistent with equals).

**Bẫy 2: sửa trường dùng để so sánh sau khi đã bỏ vào cây.** Giống hệt lỗi khóa bị sửa ở hash map ([G0.07](07-hash-map-set.md)): nút nằm ở vị trí tính theo giá trị cũ, tìm kiếm đi theo giá trị mới, không thấy. Khóa phải bất biến.

**Bẫy 3: `headMap(x)` không gồm x, `tailMap(x)` gồm x.** Khi cần rõ ràng, dùng bản có tham số `boolean inclusive`: `headMap(x, true)`.

**Bẫy 4: khóa `null` và đa luồng.** `TreeMap` với thứ tự tự nhiên ném `NullPointerException` khi `put(null, ...)` (đã chạy thử). `TreeMap` không an toàn đa luồng; cần map có thứ tự dùng chung giữa nhiều thread thì dùng `ConcurrentSkipListMap`.

### 9.4. Mẹo: tìm theo tiền tố bằng `subMap`

Mọi chuỗi bắt đầu bằng `"ro"` đều **≥ "ro"** và **< "ro" + ký tự lớn nhất**. Nên:

```java
TreeMap<String, String> names = new TreeMap<>();
for (String n : List.of("rock night", "romance show", "rong vang", "jazz day", "rap viet")) {
  names.put(n, n);
}
String p = "ro";
names.subMap(p, true, p + Character.MAX_VALUE, false).keySet();
// [rock night, romance show, rong vang]     (đã chạy thử)
```

O(log n + k). Đây là một phương án thay thế trie cho SEAT-06, bạn sẽ so sánh hai cách ở [G0.10](10-trie.md).

> ✅ **Tự kiểm tra 9:** Bạn muốn một `TreeSet<Hold>` sắp theo `expiresAt` cho SEAT-03. Comparator `Comparator.comparing(Hold::expiresAt)` sai ở đâu? Viết lại cho đúng.
> <details><summary>Đáp án</summary>Hai lượt giữ cùng <code>expiresAt</code> (rất dễ xảy ra khi nhiều khách giữ ghế trong cùng một giây) bị coi là bằng nhau, lượt sau bị <code>add</code> từ chối âm thầm, và ghế của nó sẽ không bao giờ được nhả. Đúng: <code>Comparator.comparing(Hold::expiresAt).thenComparing(h -> h.id().value())</code>. Bài <a href="09-heap.md">G0.09</a> cũng nhắc chuyện này khi so heap với TreeSet.</details>

---

## 10. Chọn cấu trúc nào?

| Cần làm | `HashMap` | `TreeMap` / `TreeSet` | Heap (`PriorityQueue`) | Mảng sắp xếp |
|---|---|---|---|---|
| Tra theo khóa chính xác | **O(1)** TB | O(log n) | O(n) | O(log n) |
| Thêm / xóa bất kỳ | **O(1)** TB | O(log n) | thêm O(log n), xóa bất kỳ O(n) | **O(n)** |
| Lấy nhỏ nhất | O(n) | O(log n) | **O(1)** xem, O(log n) lấy ra | O(1) |
| Lấy cả nhỏ nhất **và** lớn nhất | O(n) | **O(log n)** | Chỉ một đầu | O(1) |
| `floor` / `ceiling` | Không | **O(log n)** | Không | O(log n) |
| Duyệt theo thứ tự | Không (phải sắp) | **O(n)** | Không (phải `poll` hết) | O(n) |
| Truy vấn khoảng | Không | **O(log n + k)** | Không | O(log n + k) |
| Bộ nhớ, hằng số | Trung bình | Lớn (mỗi nút có 3 con trỏ, màu...) | **Nhỏ** (một mảng) | **Nhỏ nhất** |

Quy tắc ngắn gọn:

- Chỉ tra theo khóa → **`HashMap`**.
- Cần thứ tự, `floor`/`ceiling`, khoảng, hoặc min **và** max, **có thêm/xóa liên tục** → **`TreeMap`/`TreeSet`**.
- Chỉ cần "lấy nhỏ nhất liên tục" → **heap** ([G0.09](09-heap.md)).
- Dữ liệu **gần như không đổi**, chỉ đọc → **mảng sắp xếp + tìm kiếm nhị phân** ([G0.12](12-sap-xep-tim-kiem.md)): nhanh nhất, ít bộ nhớ nhất.
- Kết hợp được: `HashMap` để tra theo mã **và** `TreeMap` để duyệt theo ngày, cùng trỏ tới các đối tượng `Event`. Cái giá là phải cập nhật cả hai mỗi khi dữ liệu đổi.

---

## 11. Luyện tập

Viết vào một file nháp ngoài repo (ví dụ `BstPractice.java`), chạy bằng `java BstPractice.java`.

### 11.1. Các bài

| Bài | Việc | Ôn lại mục | Tự kiểm tra bằng |
|---|---|---|---|
| 1 | **Trên giấy:** thêm 50, 30, 70, 20, 40, 60, 80, 35, 45, 65 vào BST rỗng. Vẽ cây, viết 4 cách duyệt, tính chiều cao. Rồi xóa 30, sau đó xóa 50 | 4, 5, 6 | Đáp án trong lời giải |
| 2 | **Code:** lớp `IntBst` với `insert` (vòng lặp), `contains`, `floor`, `ceiling`, `inOrder`, `height`, `delete`, `size` | 5, 6 | Kết quả mong đợi bên dưới |
| 3 | **Code:** `isValidBst(Node root)` | 5.1 | Cây bẫy `10(5(., 15), 20)` → `false`; cây ví dụ → `true` |
| 4 | **Thí nghiệm:** chiều cao `IntBst` khi thêm 1..1000 tăng dần và khi thêm xáo trộn | 7 | Tăng dần: 1000. Xáo trộn với `new Random(1)`: 21 (seed khác sẽ khác, khoảng 20–27) |
| 5 | **Code:** lịch sự kiện `TreeMap<LocalDate, List<Ev>>`: `nextFrom(date)` và `inMonth(YearMonth)` | 9 | Xem bên dưới |

**Khung và kết quả mong đợi cho Bài 2** (dùng lại cây ví dụ của bài):

```java
IntBst t = new IntBst();
for (int k : new int[] {15, 8, 22, 4, 11, 18, 27, 10, 13, 20}) {
  t.insert(k);
}
System.out.println(t.shape() + " size=" + t.size() + " h=" + t.height());
System.out.println(t.inOrder() + " dup=" + t.insert(11));
System.out.println("contains 13=" + t.contains(13) + " 14=" + t.contains(14));
System.out.println("floor 14=" + t.floor(14) + " ceiling 14=" + t.ceiling(14)
    + " floor 3=" + t.floor(3) + " ceiling 28=" + t.ceiling(28) + " floor 22=" + t.floor(22));
for (int k : new int[] {8, 4, 18, 15, 99}) {
  System.out.println("delete " + k + "=" + t.delete(k) + " -> " + t.shape() + " size=" + t.size());
}
```

`shape()` in cây dạng `khóa(trái,phải)`, `.` là rỗng, lá in mỗi khóa. Kết quả mong đợi:

```
15(8(4,11(10,13)),22(18(.,20),27)) size=10 h=4
[4, 8, 10, 11, 13, 15, 18, 20, 22, 27] dup=false
contains 13=true 14=false
floor 14=13 ceiling 14=15 floor 3=null ceiling 28=null floor 22=22
delete 8=true -> 15(10(4,11(.,13)),22(18(.,20),27)) size=9
delete 4=true -> 15(10(.,11(.,13)),22(18(.,20),27)) size=8
delete 18=true -> 15(10(.,11(.,13)),22(20,27)) size=7
delete 15=true -> 20(10(.,11(.,13)),22(.,27)) size=6
delete 99=false -> 20(10(.,11(.,13)),22(.,27)) size=6
```

**Bài 5:** với 5 sự kiện Rock Night (1/3/2027), Jazz Day (8/3), Romance Show (15/3), Acoustic Live (15/3), Summer Gala (2/4):

| Gọi | Mong đợi |
|---|---|
| `nextFrom(5/3)` | Jazz Day |
| `nextFrom(8/3)` | Jazz Day (đúng ngày cũng tính) |
| `nextFrom(1/5)` | `Optional.empty()` |
| `inMonth(2027-03)` | Rock Night, Jazz Day, Romance Show, Acoustic Live |
| `inMonth(2027-02)` | danh sách rỗng |

Để ý: hai sự kiện cùng ngày 15/3 nên value phải là `List<Ev>`, không phải `Ev` (nếu không, `put` lần hai sẽ ghi đè lần một).

### 11.2. Quy tắc tự học

- Mắc kẹt quá 20 phút thì mở **gợi ý**. Vẫn kẹt thì mới mở **lời giải**.
- Đã mở lời giải thì **xóa code, đợi 10 phút, rồi tự viết lại** từ đầu.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** khi xóa nút hai con, nhớ successor là nhỏ nhất của cây con **phải**.
- **Bài 2 `floor`:** mỗi lần rẽ **phải** thì nút vừa rời là ứng viên (mục 5.5). `ceiling` thì ngược lại: mỗi lần rẽ **trái**.
- **Bài 2 `delete`:** để đếm `size` đúng, kiểm tra `contains` trước, rồi giảm `size` đúng một lần ở hàm public. Đừng giảm trong hàm đệ quy (TH3 gọi đệ quy hai lần).
- **Bài 3:** truyền **khoảng hợp lệ** `(lo, hi)` xuống. Đi sang trái thì cận trên thành khóa của nút; sang phải thì cận dưới thành khóa của nút.
- **Bài 5:** `ceilingEntry`, `subMap`, `YearMonth.atDay(1)` và `YearMonth.atEndOfMonth()`.

</details>

<details>
<summary>🔑 Lời giải Bài 1</summary>

```
                50
             /      \
           30        70
          /  \      /  \
        20    40   60   80
             /  \    \
           35    45   65
```

- Chiều cao 4.
- Pre-order: 50, 30, 20, 40, 35, 45, 70, 60, 65, 80
- In-order: 20, 30, 35, 40, 45, 50, 60, 65, 70, 80
- Post-order: 20, 35, 45, 40, 30, 65, 60, 80, 70, 50
- Level-order: 50, 30, 70, 20, 40, 60, 80, 35, 45, 65

Xóa 30 (hai con): successor là nhỏ nhất của `40(35, 45)`, tức 35. Kết quả: `50(35(20, 40(., 45)), 70(60(., 65), 80))`.

Xóa 50 (gốc, hai con): successor là nhỏ nhất của `70(60(., 65), 80)`, tức 60. Nút 60 cũ có một con phải (65), nên khi xóa nó, 65 lên thế chỗ. Kết quả: `60(35(20, 40(., 45)), 70(65, 80))`.

(Cả hai kết quả đã kiểm tra bằng code.)

</details>

<details>
<summary>🔑 Lời giải Bài 2</summary>

Phần lớn các method giống hệt phần thân bài, chỉ chuyển thành method của lớp:

- `contains`: vòng lặp ở mục 5.2, bắt đầu từ `root`.
- `height`, `inOrder`: hàm đệ quy ở mục 3 và mục 4.1, gọi với `root`.
- `delete(Node, int)`: y nguyên mục 6.5, khai báo `private static`.

Những phần mới:

```java
static final class IntBst {
  private static final class Node {
    int key;                   // không final: TH3 của delete chép khóa successor lên
    Node left;
    Node right;

    Node(int key) {
      this.key = key;
    }
  }

  private Node root;
  private int size;

  /** Thêm khóa; trả false nếu đã có. Vòng lặp, không đệ quy: cây sâu cũng không tràn stack. */
  boolean insert(int key) {
    if (root == null) {
      root = new Node(key);
      size++;
      return true;
    }
    Node cur = root;
    while (true) {
      if (key == cur.key) {
        return false;
      }
      if (key < cur.key) {
        if (cur.left == null) {
          cur.left = new Node(key);
          size++;
          return true;
        }
        cur = cur.left;
      } else {
        if (cur.right == null) {
          cur.right = new Node(key);
          size++;
          return true;
        }
        cur = cur.right;
      }
    }
  }

  /** Khóa lớn nhất mà ≤ key, hoặc null. */
  Integer floor(int key) {
    Integer best = null;
    Node cur = root;
    while (cur != null) {
      if (key == cur.key) {
        return cur.key;
      }
      if (key < cur.key) {
        cur = cur.left;
      } else {
        best = cur.key;        // cur.key < key: ứng viên, thử tìm cái lớn hơn bên phải
        cur = cur.right;
      }
    }
    return best;
  }

  /** Khóa nhỏ nhất mà ≥ key, hoặc null. */
  Integer ceiling(int key) {
    Integer best = null;
    Node cur = root;
    while (cur != null) {
      if (key == cur.key) {
        return cur.key;
      }
      if (key > cur.key) {
        cur = cur.right;
      } else {
        best = cur.key;        // cur.key > key: ứng viên, thử tìm cái nhỏ hơn bên trái
        cur = cur.left;
      }
    }
    return best;
  }

  boolean delete(int key) {
    if (!contains(key)) {
      return false;
    }
    root = delete(root, key);  // hàm đệ quy ở mục 6.5
    size--;                    // giảm đúng một lần ở đây
    return true;
  }

  String shape() {
    return shape(root);
  }

  private static String shape(Node n) {
    if (n == null) {
      return ".";
    }
    if (n.left == null && n.right == null) {
      return String.valueOf(n.key);
    }
    return n.key + "(" + shape(n.left) + "," + shape(n.right) + ")";
  }

  // size(), contains, height, inOrder, delete(Node, int): như mô tả ở trên
}
```

Bản đầy đủ đã chạy với đoạn `main` ở mục 11.1 và ra đúng kết quả mong đợi. `height`, `inOrder`, `shape` vẫn đệ quy: với cây suy biến rất sâu chúng sẽ tràn stack. Ở đây chấp nhận được vì chỉ dùng để học; muốn an toàn thì viết lại bằng stack tường minh.

</details>

<details>
<summary>🔑 Lời giải Bài 3–5</summary>

**Bài 3.** Mỗi nút phải nằm **trong khoảng** do mọi tổ tiên đặt ra, không chỉ do cha.

```java
static boolean isValidBst(Node root) {
  return isValid(root, null, null);
}

/** lo, hi là cận dưới, cận trên (không tính bằng); null nghĩa là không giới hạn. */
private static boolean isValid(Node n, Integer lo, Integer hi) {
  if (n == null) {
    return true;
  }
  if ((lo != null && n.key <= lo) || (hi != null && n.key >= hi)) {
    return false;
  }
  return isValid(n.left, lo, n.key) && isValid(n.right, n.key, hi);
}
```

Với cây bẫy: tới nút 15, khoảng hợp lệ là (5, 10), mà 15 ≥ 10, nên `false`. Cách khác: duyệt in-order và kiểm tra dãy tăng nghiêm ngặt (mục 5.4).

Vì sao dùng `Integer` có thể `null` thay vì `Integer.MIN_VALUE`/`MAX_VALUE`? Vì nếu cây chứa đúng khóa `Integer.MIN_VALUE`, phép so `n.key <= lo` sẽ báo sai.

**Bài 4.** Tăng dần cho chiều cao 1000; xáo trộn với `new Random(1)` cho 21 (đã chạy). Nếu bạn dùng `insert` đệ quy và thử n = 100.000 tăng dần, chương trình sẽ tràn stack.

**Bài 5.**

```java
record Ev(String name, LocalDate date) {}

static Optional<Ev> nextFrom(TreeMap<LocalDate, List<Ev>> byDate, LocalDate from) {
  Map.Entry<LocalDate, List<Ev>> e = byDate.ceilingEntry(from);
  return e == null ? Optional.empty() : Optional.of(e.getValue().get(0));
}

static List<Ev> inMonth(TreeMap<LocalDate, List<Ev>> byDate, YearMonth month) {
  List<Ev> out = new ArrayList<>();
  byDate.subMap(month.atDay(1), true, month.atEndOfMonth(), true).values().forEach(out::addAll);
  return out;
}

// Dựng lịch:
// byDate.computeIfAbsent(e.date(), d -> new ArrayList<>()).add(e);
```

</details>

---

## 12. Trong TicketHub

Không story M0 nào yêu cầu tự viết BST. Nhưng cây xuất hiện ở nhiều chỗ, và bạn nên nhận ra chúng.

### 12.1. Những chỗ bạn sẽ gặp cây

| Chỗ | Cây nào | Ghi chú |
|---|---|---|
| SEAT-03 giữ ghế có hạn | Heap ([G0.09](09-heap.md)); phương án dự phòng là `TreeSet<Hold>` | Comparator phải là `(expiresAt, id)` (Tự kiểm tra 9) |
| SEAT-06 tìm theo tiền tố | Trie ([G0.10](10-trie.md)); phương án thay thế là `TreeMap.subMap` (mục 9.4) | Kết quả sắp theo ngày |
| `HashMap<EventId, Event>` của SEAT-01 | Ngăn quá dài thành cây đỏ–đen | Bên trong JDK, bạn không đụng tới ([G0.07](07-hash-map-set.md)) |
| In danh sách ghế của một lượt giữ | `new TreeSet<>(hold.seats())` | Dùng thứ tự tự nhiên của `SeatCode`: A2 trước A10 |
| M3: bảng `events` trong PostgreSQL | B-tree index trên `starts_at` | `ORDER BY`, `WHERE starts_at >= ?` (mục 8.5) |

### 12.2. Bài mở rộng (không thuộc story nào): "sự kiện sắp tới"

Giả sử sau này cần lệnh `event upcoming --limit 5`: 5 sự kiện sắp diễn ra kể từ bây giờ. Hai phương án:

| Phương án | Chi phí mỗi lần hỏi | Chi phí khi thêm sự kiện | Rủi ro |
|---|---|---|---|
| Lấy `findAll()` (đã sắp theo ngày ở [G0.07](07-hash-map-set.md)), lọc `startsAt ≥ now`, lấy 5 | O(n log n) | O(1) | Không có; đơn giản nhất |
| Giữ thêm một `TreeSet<Event>` theo `(startsAt, id)` trong repository; `tailSet(mốc)` lấy 5 phần tử đầu | O(log n + 5) | O(log n), phải cập nhật **hai** cấu trúc | Quên cập nhật một trong hai; comparator thiếu `id` sẽ nuốt sự kiện |

Ở M0 với vài trăm sự kiện, **phương án 1 là đúng**: đơn giản, không có trạng thái thừa để giữ đồng bộ. Phương án 2 chỉ đáng khi số sự kiện lớn và câu hỏi này chạy rất thường xuyên, mà khi đó (M3) database đã làm việc đó bằng B-tree. Biết cả hai phương án và chọn cái đơn giản với lý do rõ ràng là một kỹ năng; ghi lý do đó vào PR.

Nếu bạn vẫn muốn thử phương án 2 để luyện tay, các test cần có:

| # | Given | When | Then |
|---|---|---|---|
| 1 | Sự kiện 1/3, 8/3, 15/3 | `upcoming(5/3, 5)` | 8/3, 15/3 |
| 2 | Hai sự kiện **cùng thời điểm** 8/3 20:00 | `upcoming(1/3, 5)` | Cả hai đều có (bẫy comparator) |
| 3 | Sự kiện đúng lúc `now` | `upcoming(now, 5)` | Có sự kiện đó (≥, không phải >) |
| 4 | 10 sự kiện tương lai | `upcoming(now, 3)` | Đúng 3 sự kiện sớm nhất |

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Kiểm tra BST chỉ bằng cách so cha với con trực tiếp | Bất biến nói về **mọi** nút trong cây con (mục 5.1) | Truyền khoảng `(lo, hi)`, hoặc kiểm tra in-order tăng dần |
| Nghĩ BST luôn O(log n) | Chỉ khi cân bằng; dữ liệu tăng dần làm cây thành danh sách (mục 7) | Dùng `TreeMap`/`TreeSet` (đỏ–đen) |
| Tự viết BST thô cho code thật | Suy biến với dữ liệu thật của TicketHub (ID, thời gian tăng dần) | Thư viện chuẩn |
| Đệ quy trên cây có thể rất sâu | `StackOverflowError` (khoảng 20.700 tầng trên máy thử) | Vòng lặp cho `insert`/`contains`; cây cân bằng |
| Quên điều kiện dừng `if (n == null)` | `NullPointerException` hoặc đệ quy vô hạn | Viết điều kiện dừng đầu tiên |
| Xóa nút hai con bằng cách lấy con trái hoặc phải bất kỳ lên thế | Phá bất biến hoặc làm mất một nhánh | Successor (nhỏ nhất bên phải) hoặc predecessor |
| Comparator chỉ so một trường trong `TreeSet`/`TreeMap` | Phần tử khác nhau nhưng `compare` = 0 bị nuốt (mục 9.3) | `thenComparing(id)` |
| Sắp mã ghế như chuỗi | `"A10"` < `"A2"` | Thứ tự tự nhiên của `SeatCode` |
| Nhầm `headMap` (không gồm) và `tailMap` (có gồm) | Lệch một phần tử ở biên | Dùng bản có tham số `inclusive` |
| Dùng `TreeMap` khi chỉ tra theo khóa | Chậm hơn `HashMap` mà không dùng tới thứ tự | `HashMap` |

---

## 14. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Kiểm tra một cây nhị phân có phải BST không (LeetCode 98).</summary>

Cách 1: đệ quy truyền khoảng hợp lệ `(lo, hi)`: sang trái thì `hi = key`, sang phải thì `lo = key`; nút nào nằm ngoài khoảng thì sai. Cách 2: duyệt in-order, kiểm tra mỗi phần tử lớn hơn phần tử trước. Cả hai O(n) thời gian, O(h) bộ nhớ cho stack. Bẫy hay gặp: chỉ so với con trực tiếp (cây `10(5(., 15), 20)` qua được nhưng sai), và dùng `Integer.MIN_VALUE` làm cận khi cây có thể chứa đúng giá trị đó.

</details>

<details>
<summary><b>Q2.</b> Tìm phần tử nhỏ thứ k trong BST (LeetCode 230).</summary>

Duyệt in-order (dãy tăng dần), dừng ở phần tử thứ k: O(h + k). Nếu phải hỏi nhiều lần trên cây hay thay đổi, lưu thêm **kích thước cây con** ở mỗi nút: so k với `size(left) + 1` để biết rẽ trái, dừng, hay rẽ phải với `k − size(left) − 1`. Mỗi lần hỏi còn O(h). Kỹ thuật "lưu thêm thông tin tổng hợp ở mỗi nút" này gọi là augmented tree.

</details>

<details>
<summary><b>Q3.</b> BST (cân bằng) và hash table, khi nào dùng cái nào?</summary>

Hash table: tra, thêm, xóa theo khóa chính xác O(1) trung bình; không có thứ tự. Cây cân bằng: O(log n) cho mọi thao tác **được đảm bảo** (không phụ thuộc hàm băm), và có thêm thứ tự: min/max, `floor`/`ceiling`, duyệt có thứ tự, truy vấn khoảng. Chỉ tra theo khóa thì chọn hash table. Cần bất kỳ câu hỏi nào liên quan tới thứ tự thì chọn cây. Hash table cũng cần hàm băm tốt; cây cần thứ tự so sánh tốt.

</details>

<details>
<summary><b>Q4.</b> Vì sao thư viện chuẩn hay dùng cây đỏ–đen thay vì AVL?</summary>

Đỏ–đen cân bằng lỏng hơn (chiều cao ≤ 2 log₂(n+1) so với khoảng 1,44 log₂ n của AVL), nên tìm kiếm có thể chậm hơn chút, nhưng thêm và xóa cần ít phép xoay hơn: mỗi lần thêm tối đa 2 phép xoay, mỗi lần xóa tối đa 3 (theo CLRS). Với cấu trúc dùng chung cho mọi loại tải đọc/ghi như `TreeMap`, đó là thỏa hiệp tốt. AVL hợp hơn khi đọc chiếm áp đảo.

</details>

<details>
<summary><b>Q5.</b> Tìm tổ tiên chung gần nhất (LCA) của hai nút p, q trong BST (LeetCode 235).</summary>

Tận dụng thứ tự: đi từ gốc; nếu cả p và q đều nhỏ hơn nút hiện tại thì rẽ trái, cả hai đều lớn hơn thì rẽ phải; còn lại (một bên trái một bên phải, hoặc một trong hai chính là nút hiện tại) thì nút hiện tại là LCA. O(h), không cần đệ quy. Với cây nhị phân thường (không phải BST) thì phải dùng cách khác, O(n).

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- BST: tại **mọi** nút, mọi khóa bên trái nhỏ hơn, mọi khóa bên phải lớn hơn. Nó là tìm kiếm nhị phân "đóng băng" thành con trỏ.
- Tìm, thêm, xóa, `floor`, `ceiling` đều **O(h)**. In-order cho dãy tăng dần.
- Xóa có 3 trường hợp: lá (cắt), một con (con lên thế), hai con (chép successor rồi xóa successor).
- h có thể bằng n khi dữ liệu tăng dần, và dữ liệu TicketHub (ID, thời gian) thường tăng dần.
- Cây tự cân bằng giữ h = O(log n) bằng **phép xoay** (giữ nguyên in-order, O(1)). `TreeMap`/`TreeSet` là cây đỏ–đen: 1 triệu khóa tăng dần chỉ cao 37.
- `TreeMap` so bằng `compare`, không bằng `equals`: comparator phải phân biệt mọi phần tử khác nhau (`thenComparing(id)`).
- Chỉ tra theo khóa thì `HashMap`; cần thứ tự thì `TreeMap`; chỉ cần min liên tục thì heap; dữ liệu tĩnh thì mảng sắp xếp.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Bất biến của BST? | Mọi khóa cây con trái < nút < mọi khóa cây con phải, tại mọi nút |
| Cách duyệt nào cho dãy tăng dần trên BST? | In-order (trái → nút → phải) |
| Xóa nút có hai con dùng gì thế chỗ? | Successor: nhỏ nhất trong cây con phải |
| Vì sao successor dễ xóa? | Nó không có con trái |
| Chiều cao BST khi thêm 1..n tăng dần? | n |
| Phép xoay giữ nguyên gì? | Thứ tự in-order (bất biến BST) |
| Luật then chốt của cây đỏ–đen? | Không có hai đỏ liền nhau; mọi đường có cùng số nút đen |
| Chiều cao tối đa của cây đỏ–đen n nút? | 2 log₂(n + 1) |
| `TreeMap` là cây gì? | Đỏ–đen |
| `ceilingKey(x)` trả gì? | Khóa nhỏ nhất ≥ x, hoặc `null` |
| `TreeSet` với comparator chỉ theo ngày bị gì? | Hai phần tử cùng ngày, phần tử sau bị nuốt |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, hãy giải thích cho một người chưa học lập trình: **"Vì sao hỏi 'sự kiện gần nhất từ ngày 5/3' thì một cái cây trả lời nhanh, còn cái tủ gửi đồ đánh số (hash map) thì không?"** Nếu bạn kể được trò đoán số, và giải thích được vì sao "đoán dở" (luôn đoán số nhỏ nhất) làm trò chơi kéo dài, là bạn đã hiểu bài.

### 15.4. Luyện thêm (LeetCode, xếp từ dễ đến khó)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 94 Binary Tree Inorder Traversal | Duyệt in-order, thử cả cách dùng stack | Mục 4 |
| 104 Maximum Depth of Binary Tree | Chiều cao | Mục 3 |
| 700 Search in a BST | Tìm | Mục 5.2 |
| 701 Insert into a BST | Thêm | Mục 5.3 |
| 235 Lowest Common Ancestor of a BST | Tận dụng thứ tự | Q5 |
| 98 Validate Binary Search Tree | Khoảng `(lo, hi)` | Bài 3, Q1 |
| 230 Kth Smallest Element in a BST | In-order dừng sớm | Q2 |
| 450 Delete Node in a BST | Ba trường hợp | Mục 6 |
| 102 Binary Tree Level Order Traversal | BFS với queue | Mục 4.1 |

## Đọc thêm

- *Introduction to Algorithms* (CLRS), chương 12 "Binary Search Trees" và chương 13 "Red-Black Trees".
- *Algorithms* (Sedgewick & Wayne), mục 3.2 "Binary Search Trees" và mục 3.3 "Balanced Search Trees" (cây 2-3 và cây đỏ–đen nghiêng trái, cách dễ hiểu nhất để học đỏ–đen).
- Javadoc `java.util.TreeMap` và `java.util.NavigableMap`: danh sách đầy đủ các method điều hướng.
- visualgo.net/en/bst: xem thêm, xóa, xoay cây (có cả AVL) dạng hoạt hình.
