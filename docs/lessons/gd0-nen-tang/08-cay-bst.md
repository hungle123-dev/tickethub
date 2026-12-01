# G0.08 — Cây và cây nhị phân tìm kiếm (BST)

> Mức: ⚪ · Đọc trong: 30 phút · Học trước: trước G0.09 Heap và G0.10 Trie · Roadmap: GĐ0 "Tree (BST)"

## Vì sao cần?

Rất nhiều thứ có dạng **phân cấp**: thư mục máy tính, sơ đồ tổ chức, cây DOM của trang web, **index trong database** (B-tree, [G4.05](../gd4-backend/05-index.md)). Heap và trie (hai story của M0) đều là cây. Hiểu cây trước thì hai bài sau rất nhẹ.

## 1. Thuật ngữ

```
          Sân vận động          ← gốc (root)
          /           \
      Khu A           Khu B     ← nút con (child) của gốc
      /   \              \
   Hàng 1  Hàng 2       Hàng 1  ← lá (leaf): không có con
```

- **Gốc**: nút trên cùng. **Lá**: nút không có con.
- **Chiều cao**: số tầng từ gốc tới lá xa nhất.
- **Cây nhị phân**: mỗi nút có tối đa **2** con (trái, phải).

```java
final class Node {
  int key;
  Node left;
  Node right;
}
```

## 2. Duyệt cây

| Cách | Thứ tự | Dùng khi |
|---|---|---|
| Pre-order | gốc → trái → phải | Sao chép cây, in cấu trúc |
| In-order | trái → gốc → phải | BST: cho ra dãy **đã sắp xếp** |
| Post-order | trái → phải → gốc | Xóa cây, tính kích thước thư mục |
| Level-order (BFS) | từng tầng | Dùng queue ([G0.06](06-stack-queue.md)) |

```java
void inOrder(Node n, List<Integer> out) {
  if (n == null) return;       // điều kiện dừng của đệ quy
  inOrder(n.left, out);
  out.add(n.key);
  inOrder(n.right, out);
}
```

## 3. Cây nhị phân tìm kiếm (BST)

Luật: với mọi nút, **mọi khóa bên trái nhỏ hơn**, **mọi khóa bên phải lớn hơn**.

```
        50
       /  \
     30    70
    /  \     \
   20  40     80
```

Tìm 40: 40 < 50 → sang trái; 40 > 30 → sang phải; thấy. Mỗi bước loại được **một nửa** → giống tìm nhị phân.

```java
boolean contains(Node n, int key) {
  while (n != null) {
    if (key == n.key) return true;
    n = key < n.key ? n.left : n.right;
  }
  return false;
}
```

## 4. Vấn đề: cây lệch

Chèn 10, 20, 30, 40, 50 theo thứ tự tăng dần:
```
10
  \
   20
     \
      30 ...   ← thực chất là danh sách liên kết: tìm O(n)
```

| | Cây cân bằng | Cây lệch |
|---|---|---|
| Chiều cao | ~log n | n |
| Tìm/chèn/xóa | O(log n) | O(n) |

**Cây tự cân bằng** (AVL, Red-Black) tự xoay lại sau mỗi lần chèn/xóa để giữ chiều cao ~log n. Bạn **không cần tự viết**: Java dùng Red-Black tree trong `TreeMap` và `TreeSet`.

## 5. `TreeMap`: map có thứ tự

```java
TreeMap<LocalDate, List<Event>> byDate = new TreeMap<>();
byDate.firstKey();                       // ngày sớm nhất
byDate.ceilingKey(today);                // ngày gần nhất >= hôm nay
byDate.subMap(from, true, to, true);     // mọi sự kiện trong khoảng
```

So với `HashMap`: chậm hơn (O(log n) so với O(1)) nhưng **có thứ tự** và hỗ trợ **truy vấn khoảng**.

## 6. B-tree: cây của database

Database lưu index bằng **B-tree / B+tree**: mỗi nút có **hàng trăm** con thay vì 2, nên cây rất thấp (3–4 tầng cho hàng triệu dòng) → ít lần đọc ổ đĩa. Chi tiết ở [G4.05](../gd4-backend/05-index.md).

## Trong TicketHub

- Không có story nào bắt buộc tự viết BST.
- Có thể dùng `TreeMap<LocalDate, ...>` để liệt kê sự kiện theo ngày, hoặc sắp kết quả tìm kiếm của SEAT-06.
- Nền tảng trực tiếp cho [G0.09 Heap](09-heap.md) (cây nhị phân đầy đủ) và [G0.10 Trie](10-trie.md) (cây nhiều nhánh).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Đệ quy quên điều kiện dừng `if (n == null)` | Luôn viết điều kiện dừng trước |
| Tự viết BST cho code thật | Dùng `TreeMap`/`TreeSet` |
| Nghĩ BST luôn O(log n) | Chỉ khi cân bằng |

## Tóm tắt

- Cây = dữ liệu phân cấp. BST: trái nhỏ, phải lớn → tìm O(chiều cao).
- In-order trên BST cho dãy sắp xếp.
- Cây lệch thành O(n); Java dùng Red-Black tree trong `TreeMap` để luôn O(log n).

## Bài tập

1. Chèn lần lượt 50, 30, 70, 20, 40, 60 vào BST rỗng. Vẽ cây. Duyệt in-order cho ra gì?
2. Viết `int height(Node n)` (cây rỗng cao 0).
3. Khi nào chọn `TreeMap` thay vì `HashMap`?

<details>
<summary>Xem đáp án</summary>

1. ```
        50
       /  \
     30    70
    /  \   /
   20  40 60
   ```
   In-order: 20, 30, 40, 50, 60, 70.
2. ```java
   int height(Node n) {
     if (n == null) return 0;
     return 1 + Math.max(height(n.left), height(n.right));
   }
   ```
3. Khi cần duyệt theo thứ tự khóa, lấy nhỏ nhất/lớn nhất, hoặc truy vấn khoảng ("sự kiện từ ngày X tới Y"). Nếu chỉ tra theo khóa chính xác thì `HashMap` nhanh hơn.

</details>

## Đọc thêm

- visualgo.net/en/bst: mô phỏng chèn, xóa, xoay cây
- LeetCode: 94 In-order Traversal, 98 Validate BST, 104 Maximum Depth
