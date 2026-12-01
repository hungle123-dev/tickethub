# G0.10 — Trie (cây tiền tố)

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: SEAT-06 · Roadmap: GĐ0 "Trie"

## Vì sao cần?

Gõ "ro" vào ô tìm kiếm, muốn hiện ngay "Rock Night", "Romance Show". Duyệt mọi sự kiện và gọi `startsWith` là O(n × độ dài). Với 1 triệu sự kiện và mỗi phím gõ một lần tìm, máy chủ sẽ quá tải. **Trie** tìm theo tiền tố trong O(độ dài tiền tố), **không phụ thuộc** số sự kiện.

## 1. Ý tưởng

Hình dung: **danh bạ có thẻ chữ cái**. Mở thẻ "R", trong đó có thẻ "O", trong đó có "C"... Mỗi tầng là một ký tự.

Lưu "rock", "rose", "run":
```
(gốc)
  └─ r
     ├─ o
     │  ├─ c ─ k ✔      ✔ = kết thúc một từ
     │  └─ s ─ e ✔
     └─ u ─ n ✔
```

Tìm tiền tố "ro": đi r → o, rồi **gom mọi từ** trong nhánh con: rock, rose.

## 2. Cài đặt

```java
final class TrieNode {
  final Map<Character, TrieNode> children = new HashMap<>();
  final List<EventId> events = new ArrayList<>();   // sự kiện kết thúc tại đây
}

final class EventNameIndex {
  private final TrieNode root = new TrieNode();

  /** O(L), L = độ dài tên. */
  void insert(String name, EventId id) {
    TrieNode node = root;
    for (char c : normalize(name).toCharArray()) {
      node = node.children.computeIfAbsent(c, k -> new TrieNode());
    }
    node.events.add(id);
  }

  /** O(P + K), P = độ dài tiền tố, K = số nút trong nhánh kết quả. */
  List<EventId> search(String prefix) {
    TrieNode node = root;
    for (char c : normalize(prefix).toCharArray()) {
      node = node.children.get(c);
      if (node == null) return List.of();
    }
    List<EventId> out = new ArrayList<>();
    collect(node, out);
    return out;
  }

  private void collect(TrieNode node, List<EventId> out) {
    out.addAll(node.events);
    node.children.values().forEach(child -> collect(child, out));
  }
}
```

## 3. Chuẩn hóa tiếng Việt

Người dùng gõ "dem nhac" vẫn phải ra "Đêm Nhạc". Phải **chuẩn hóa** cả khi thêm lẫn khi tìm:

```java
static String normalize(String s) {
  String noMarks = Normalizer.normalize(s, Normalizer.Form.NFD)
      .replaceAll("\\p{M}", "");          // bỏ dấu thanh, dấu mũ
  return noMarks.replace('đ', 'd').replace('Đ', 'D')
      .toLowerCase(Locale.ROOT);
}
```

- **NFD** tách "ế" thành "e" + dấu mũ + dấu sắc; `\p{M}` xóa các dấu.
- "đ" **không** phải "d" + dấu, nên phải thay riêng.
- Dùng `Locale.ROOT` để `toLowerCase` không phụ thuộc ngôn ngữ máy (ví dụ máy cài tiếng Thổ Nhĩ Kỳ).

## 4. So sánh

| Cách | Thêm | Tìm tiền tố | Bộ nhớ |
|---|---|---|---|
| Duyệt list + `startsWith` | O(1) | O(n·L) | Ít |
| Sắp xếp + tìm nhị phân | O(n) chèn | O(log n + K) | Ít |
| **Trie** | O(L) | O(P + K) | Nhiều (mỗi ký tự một nút) |

Muốn tìm cả từ ở **giữa** tên ("night" ra "Rock Night")? Thêm vào trie **từng từ** của tên, mỗi từ trỏ về cùng sự kiện.

## Trong TicketHub: SEAT-06

- `event search "ro"` → các sự kiện có tên bắt đầu bằng "ro".
- Kết quả **sắp theo ngày diễn ra** ([G0.12](12-sap-xep-tim-kiem.md)).
- Ghi Big-O của `insert`/`search` vào Javadoc, so với cách duyệt tuyến tính.

Ở mốc sau, việc này chuyển sang database: PostgreSQL index `LIKE 'ro%'` hoặc full-text search. Hiểu trie giúp hiểu vì sao `LIKE 'ro%'` dùng được index còn `LIKE '%ro%'` thì không ([G4.05](../gd4-backend/05-index.md)).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Chuẩn hóa khi thêm nhưng quên chuẩn hóa khi tìm (hoặc ngược lại) | Một hàm `normalize` dùng cho cả hai |
| Quên trường hợp "đ" | Thay riêng |
| Dùng mảng `TrieNode[26]` cho tiếng Việt | Không đủ ký tự; dùng `Map<Character, TrieNode>` |
| Trả quá nhiều kết quả khi tiền tố ngắn ("r") | Giới hạn số kết quả |

## Tóm tắt

- Trie: mỗi tầng một ký tự; tìm tiền tố O(độ dài tiền tố) không phụ thuộc số từ.
- Đánh đổi: nhanh nhưng tốn bộ nhớ.
- Tiếng Việt: NFD + bỏ dấu + thay "đ" + lowercase `Locale.ROOT`, dùng ở cả insert và search.

## Bài tập

1. Vẽ trie sau khi thêm "rock", "rocket", "rose". Có bao nhiêu nút (không tính gốc)?
2. `normalize("Đêm Nhạc Rock")` trả gì?
3. Thêm method `boolean containsExact(String name)`.
4. Làm sao giới hạn `search` chỉ trả tối đa 10 kết quả mà không duyệt hết nhánh?

<details>
<summary>Xem đáp án</summary>

1. r-o-c-k(✔)-e-t(✔), và nhánh o-s-e(✔). Các nút: r, o, c, k, e, t, s, e = **8 nút**.
2. `"dem nhac rock"`.
3. ```java
   boolean containsExact(String name) {
     TrieNode node = root;
     for (char c : normalize(name).toCharArray()) {
       node = node.children.get(c);
       if (node == null) return false;
     }
     return !node.events.isEmpty();
   }
   ```
4. Truyền `limit` vào `collect`, dừng đệ quy khi `out.size() >= limit`.

</details>

## Đọc thêm

- LeetCode: 208 Implement Trie, 211 Design Add and Search Words, 642 Design Search Autocomplete
- Javadoc `java.text.Normalizer`
