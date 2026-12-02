# G0.10 — Trie (cây tiền tố)

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 3) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–2 giờ · Áp dụng SEAT-06: 1 buổi |
| **Cần biết trước** | [G0.07 Hash map](07-hash-map-set.md) (mỗi nút trie chứa một map) · [G0.08 Cây](08-cay-bst.md) (thuật ngữ, duyệt cây) · [G0.04 Big-O](04-big-o.md) |
| **Dùng cho** | **SEAT-06** tìm sự kiện theo tiền tố tên (chính) · M3: `LIKE 'ro%'`, index và tìm kiếm không dấu trong PostgreSQL |
| **Roadmap** | GĐ0 — Cấu trúc dữ liệu: trie |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích trie bằng hình ảnh cây thư mục, và vì sao tìm theo tiền tố trong trie **không phụ thuộc** tổng số tên.
2. **Mô phỏng bằng tay** thêm, tìm theo tiền tố và xóa (có tỉa nút) trên trie, đếm đúng số nút.
3. Viết hàm **chuẩn hóa tiếng Việt** đúng (NFD, bỏ dấu, xử lý riêng `đ`/`Đ`, `Locale.ROOT`, khoảng trắng) và giải thích từng bước ở mức code point.
4. **Tự cài** một `PrefixIndex<V>` và kiểm tra nó bằng cách so với quét tuyến tính.
5. So sánh trie với quét tuyến tính, mảng sắp xếp, `TreeMap.subMap` và database, cả về **thời gian lẫn bộ nhớ**, có số đo.
6. **Thiết kế** SEAT-06 và bảo vệ được các lựa chọn của mình.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Trực giác ──► 3. Định nghĩa ──► 4. Thêm từng bước
                                                          │
 7. Chuẩn hóa tiếng Việt ◄── 6. Xóa và tỉa nút ◄── 5. Tìm theo tiền tố
       │
       ▼
 8. Độ phức tạp và bộ nhớ ──► 9. Luyện tập ──► 10. Áp dụng SEAT-06
                                                      │
        13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm hay gặp
```

---

## 1. Bài toán: gõ "ro", ra "Rock Night"

### 1.1. Tình huống

SEAT-06 yêu cầu lệnh:

```
event search "ro"
→ Rock Night       01/03/2027
→ Romance Show     15/03/2027
```

Kèm hai yêu cầu nghe đơn giản nhưng có nhiều chi tiết:

- **Không phân biệt hoa thường:** gõ `RO` hay `ro` đều ra.
- **Bỏ dấu tiếng Việt:** gõ `dem nhac` phải ra "Đêm Nhạc Trịnh". Người dùng gõ không dấu rất thường xuyên (bàn phím không có bộ gõ, lười, hoặc gõ nhanh).

Ở các mốc sau, khi có giao diện web, ô tìm kiếm sẽ gợi ý **theo từng phím gõ**: gõ "r" là một lần tìm, gõ thêm "o" là lần nữa. Tìm theo tiền tố trở thành thao tác chạy rất thường xuyên.

### 1.2. Thử cách "ngây thơ": duyệt hết, gọi `startsWith`

```java
List<Event> search(String prefix) {
  List<Event> out = new ArrayList<>();
  for (Event e : events) {
    if (e.name().startsWith(prefix)) {
      out.add(e);
    }
  }
  return out;
}
```

Hai vấn đề.

**Vấn đề 1, sai:** `"Đêm Nhạc".startsWith("dem")` là `false`. `"Rock Night".startsWith("ro")` cũng `false` (chữ R hoa). Cách này **không đáp ứng** acceptance criteria. Ta phải **chuẩn hóa** cả tên lẫn từ khóa (mục 7).

**Vấn đề 2, chậm:** mỗi lần tìm phải xét **mọi** sự kiện, với mỗi sự kiện so tới P ký tự (P là độ dài từ khóa). Nếu còn chuẩn hóa tên ngay lúc tìm thì mỗi sự kiện tốn thêm O(L) (L là độ dài tên). Tổng **O(n · P)**, hoặc **O(n · L)** nếu chuẩn hóa mỗi lần.

Mình đo trên 100.000 tên sự kiện tổng hợp (mỗi tên 2–4 từ, đã chuẩn hóa sẵn), tìm tiền tố `"rock ni"`: quét tuyến tính tốn khoảng **125 nghìn** phép so sánh ký tự để ra 226 kết quả; trie (bài này) chỉ đi qua khoảng **1,4 nghìn** nút để ra đúng 226 kết quả đó.

> 💬 **Nói thật:** ở M0 chỉ có vài chục sự kiện, quét tuyến tính xong trong vài micro giây. Ta vẫn làm trie vì (1) backlog yêu cầu và yêu cầu **so sánh** với cách tuyến tính, (2) để học một cấu trúc dữ liệu có hình dạng khớp đúng bài toán tiền tố, và (3) phần chuẩn hóa tiếng Việt thì **bắt buộc đúng** dù dùng cấu trúc nào. Ở M3, việc tìm kiếm chuyển sang database (mục 8.4), nhưng hàm chuẩn hóa bạn viết hôm nay vẫn dùng lại được.

### 1.3. Ý tưởng then chốt

Mọi tên bắt đầu bằng "ro" đều **có chung** hai ký tự đầu. Quét tuyến tính so lại "r", "o" với từng tên một, lặp lại cùng một việc hàng nghìn lần.

Trie **gộp các tiền tố chung lại**: tất cả các tên bắt đầu bằng "ro" đi chung một đường r → o. Tìm theo tiền tố chỉ là đi đúng P bước trên đường đó, rồi lấy hết những gì nằm bên dưới.

---

## 2. Trực giác: cây thư mục

Hình dung bạn lưu mỗi tên sự kiện thành một **đường dẫn thư mục**, mỗi ký tự là một tầng thư mục:

```
rock  → /r/o/c/k/        (đặt một file "★ rock" trong thư mục k)
rose  → /r/o/s/e/
run   → /r/u/n/
```

```
/
└── r/
    ├── o/
    │   ├── c/
    │   │   └── k/      ★ rock
    │   └── s/
    │       └── e/      ★ rose
    └── u/
        └── n/          ★ run
```

Muốn tìm mọi tên bắt đầu bằng "ro": `cd /r/o/`, rồi **liệt kê mọi file trong thư mục đó và các thư mục con**. Bạn không hề nhìn vào thư mục `/r/u/`. Dù máy có 1 triệu tên bắt đầu bằng chữ khác, lệnh `cd /r/o/` vẫn chỉ tốn 2 bước.

| Cây thư mục | Trie |
|---|---|
| Một tầng thư mục | Một ký tự |
| Đường dẫn `/r/o/` | Tiền tố `"ro"` |
| `cd /r/o/` | Đi theo tiền tố, P bước |
| File ★ trong thư mục | Đánh dấu "một tên kết thúc ở đây" |
| Liệt kê đệ quy từ `/r/o/` | Gom mọi tên trong nhánh con |
| Thư mục rỗng thì xóa đi | Tỉa nút khi xóa (mục 6) |

---

## 3. Định nghĩa chính xác

**Trie** (đọc từ chữ re**trie**val, nhiều người đọc là "try") là một cây trong đó:

- Mỗi **cạnh** mang **một ký tự**.
- Mỗi **nút** đại diện cho **tiền tố** được đánh vần bởi đường đi từ gốc tới nó. **Gốc** đại diện cho chuỗi rỗng.
- Một số nút được **đánh dấu là kết thúc** của một khóa (★), và có thể mang theo giá trị (ví dụ mã sự kiện).
- Các con của một nút có ký tự **khác nhau** (không có hai cạnh cùng ký tự đi ra từ một nút).

Hệ quả quan trọng:

- Độ sâu của một nút bằng độ dài tiền tố của nó.
- Các khóa **không được lưu ở đâu cả** dưới dạng chuỗi; chúng được "đánh vần" bởi đường đi.
- Mọi khóa có chung tiền tố p nằm trong **cùng một nhánh**, dưới nút của p.

So với BST ([G0.08](08-cay-bst.md)): ở BST, mỗi nút chứa **cả một khóa** và ta so **cả khóa** để rẽ trái/phải. Ở trie, mỗi tầng chỉ nhìn **một ký tự**, và số con của một nút có thể nhiều hơn 2.

Trong Java, một nút thường là:

```java
final class Node<V> {
  final Map<Character, Node<V>> children = new HashMap<>();  // ký tự → nút con
  final Set<V> values = new LinkedHashSet<>();                // rỗng = không phải điểm kết thúc
}
```

Dùng `values` khác rỗng để đánh dấu ★, thay vì một cờ `boolean` riêng: vừa biết "có khóa kết thúc ở đây", vừa biết đó là những sự kiện nào. Dùng **tập hợp** vì nhiều sự kiện có thể trùng tên (Rock Night năm nay và Rock Night năm sau).

---

## 4. Thêm từng bước

Thêm lần lượt `"rock"`, `"rose"`, `"run"`, `"ro"`. Quy tắc: đi từ gốc theo từng ký tự; ký tự nào chưa có cạnh thì **tạo nút mới**; tới ký tự cuối thì thêm giá trị vào `values`.

```
insert "rock":  r, o, c, k đều chưa có → tạo 4 nút          (tổng 4 nút)

    (gốc)
      └─ r ─ o ─ c ─ k★

insert "rose":  r có rồi, o có rồi → đi tiếp
                s chưa có → tạo; e chưa có → tạo           (tổng 6 nút)

    (gốc)
      └─ r ─ o ─┬─ c ─ k★
                └─ s ─ e★

insert "run":   r có rồi; u chưa có → tạo; n → tạo          (tổng 8 nút)

    (gốc)
      └─ r ─┬─ o ─┬─ c ─ k★
            │     └─ s ─ e★
            └─ u ─ n★

insert "ro":    r có, o có → dừng ở o, đánh dấu ★           (vẫn 8 nút, KHÔNG tạo nút mới)

    (gốc)
      └─ r ─┬─ o★ ┬─ c ─ k★
            │     └─ s ─ e★
            └─ u ─ n★
```

Số nút mới sau mỗi lần thêm (đã kiểm tra bằng code): 4, 2, 2, 0. Lần thêm `"ro"` cho thấy một điều quan trọng: một tên có thể là **tiền tố của tên khác**, nên ★ **không chỉ nằm ở lá**. Đó là lý do phải có đánh dấu kết thúc riêng; không thể suy ra "là lá thì là một tên".

**Chi phí thêm:** đi đúng L bước (L là độ dài khóa), mỗi bước một lần tra `HashMap` O(1). Tổng **O(L)**, không phụ thuộc trie đang có bao nhiêu khóa.

---

## 5. Tìm theo tiền tố: hai pha

### 5.1. Pha 1: đi theo tiền tố

Đi từ gốc theo từng ký tự của tiền tố. Thiếu cạnh ở đâu thì **không có kết quả**, dừng ngay.

```
search "ro":   gốc ─r→ r ─o→ o     tới nút o sau 2 bước
search "rx":   gốc ─r→ r ─x→ ✗     nút r không có con x → kết quả rỗng
```

### 5.2. Pha 2: gom mọi giá trị trong nhánh

Từ nút vừa tới, duyệt **toàn bộ cây con** (DFS, giống pre-order ở [G0.08](08-cay-bst.md)), gom `values` của mọi nút có ★:

```
Gom từ nút o:
  o★      → "ro"
  o → c   → (không ★)
  c → k★  → "rock"
  o → s   → (không ★)
  s → e★  → "rose"

Kết quả: ro, rock, rose   (đã chạy thử)
```

```java
private void collect(Node<V> node, List<V> out) {
  out.addAll(node.values);                    // nút này có ★ thì lấy
  for (Node<V> child : node.children.values()) {
    collect(child, out);                      // rồi đi xuống mọi nhánh con
  }
}
```

Thứ tự kết quả phụ thuộc thứ tự duyệt `children`. Với `HashMap` thì không đảm bảo thứ tự ([G0.07](07-hash-map-set.md)); với `TreeMap` thì theo bảng chữ cái. SEAT-06 yêu cầu **sắp theo ngày diễn ra**, nên dù sao cũng phải sắp lại sau khi gom (mục 10).

### 5.3. Tìm chính xác

`containsExact("rock")`: làm pha 1 với cả chuỗi, rồi kiểm tra nút cuối có ★ không. Ví dụ với trie trên: `"rock"` có, `"roc"` không (tới được nút c nhưng c không có ★), `"rocket"` không (thiếu cạnh e sau k).

### 5.4. Chi phí

- Pha 1: **O(P)**, P là độ dài tiền tố. **Không phụ thuộc** tổng số tên n.
- Pha 2: **O(S)**, S là số nút trong nhánh con. S ≥ số kết quả k, và có thể lớn hơn nhiều (các nút trung gian không có ★).
- Sắp kết quả theo ngày: O(k log k).

Tổng: **O(P + S + k log k)**. Chỗ nguy hiểm là **tiền tố rất ngắn**: tìm `"r"` có thể phải gom một nửa trie. Với tiền tố đủ dài (người dùng thường gõ 3–4 ký tự), S rất nhỏ.

> ✅ **Tự kiểm tra 5:** Với trie ở cuối mục 4: (a) `search("r")` trả mấy kết quả và phải thăm bao nhiêu nút trong pha 2? (b) `search("rose")` trả gì? (c) `search("roses")` trả gì?
> <details><summary>Đáp án</summary>(a) 4 kết quả (ro, rock, rose, run). Pha 2 thăm cả nhánh dưới nút r, tức 8 nút (r, o, c, k, s, e, u, n). (b) <code>[rose]</code>: tới nút e, nhánh con chỉ có chính e. (c) Rỗng: nút e không có con s, pha 1 dừng.</details>

---

## 6. Xóa và tỉa nút

Khi một sự kiện bị xóa (hoặc bạn muốn hỗ trợ đổi tên), phải gỡ nó khỏi trie. Bước cơ bản: đi tới nút cuối của khóa, bỏ giá trị khỏi `values`. Nhưng nếu chỉ làm vậy, các nút "chết" (không ★, không con) vẫn nằm lại, chiếm bộ nhớ mãi. Phải **tỉa** (prune): đi ngược từ nút cuối lên, nút nào không còn ★ và không còn con thì gỡ khỏi cha; gặp nút còn dùng thì dừng.

Tiếp tục với trie 8 nút ở mục 4 (cả ba trạng thái đã kiểm tra bằng code):

```
remove "rose":  bỏ ★ ở e. e không ★, không con → tỉa e.
                s không ★, không con → tỉa s.
                o có ★ (của "ro") → DỪNG.                    còn 6 nút

    (gốc)
      └─ r ─┬─ o★ ─ c ─ k★
            └─ u ─ n★

remove "ro":    bỏ ★ ở o. o không ★ nhưng còn con c → DỪNG. còn 6 nút

    (gốc)
      └─ r ─┬─ o ─ c ─ k★
            └─ u ─ n★

remove "rock":  bỏ ★ ở k. Tỉa k, c, o (o giờ không ★, không con).
                r còn con u → DỪNG.                           còn 3 nút

    (gốc)
      └─ r ─ u ─ n★
```

Để đi ngược lên, lúc đi xuống hãy lưu các nút trên đường vào một **stack** ([G0.06](06-stack-queue.md)), rồi `pop` dần. Chi phí **O(L)**.

Ở M0 chưa có lệnh xóa hay đổi tên sự kiện, nên phần này là luyện tập (Bài 4, mục 9). Nhưng nếu sau này có, đây là chỗ dễ quên nhất: đổi tên sự kiện mà **không** gỡ tên cũ khỏi trie thì tìm theo tên cũ vẫn ra sự kiện.

---

## 7. Chuẩn hóa tiếng Việt

Đây là phần **khó nhất và dễ sai nhất** của SEAT-06, và nó không liên quan gì tới trie: quét tuyến tính hay database cũng cần đúng hàm này.

### 7.1. Một chữ tiếng Việt có thể được lưu theo hai cách

Máy tính lưu chữ bằng các **code point** (mã điểm Unicode, viết dạng `U+XXXX`). Với chữ có dấu, Unicode cho phép **hai cách** biểu diễn cùng một chữ nhìn y hệt nhau:

- **Dạng dựng sẵn (NFC):** một code point cho cả chữ. `ò` là `U+00F2`.
- **Dạng tách rời (NFD):** chữ gốc **cộng** các **dấu kết hợp** (combining mark) đi sau nó. `ò` là `o` (`U+006F`) + dấu huyền kết hợp (`U+0300`).

NFC và NFD là hai **dạng chuẩn hóa** (normalization form) do Unicode định nghĩa. Java chuyển qua lại bằng `java.text.Normalizer`.

Bảng dưới là kết quả chạy thật trên JDK 21:

| Chữ | NFC (code point) | NFD (code point) |
|---|---|---|
| `ò` | `U+00F2` | `U+006F U+0300` (o + huyền) |
| `ạ` | `U+1EA1` | `U+0061 U+0323` (a + nặng) |
| `ê` | `U+00EA` | `U+0065 U+0302` (e + mũ) |
| `ế` | `U+1EBF` | `U+0065 U+0302 U+0301` (e + mũ + sắc) |
| `ễ` | `U+1EC5` | `U+0065 U+0302 U+0303` (e + mũ + ngã) |
| `ư` | `U+01B0` | `U+0075 U+031B` (u + móc) |
| `ơ` | `U+01A1` | `U+006F U+031B` (o + móc) |
| `ă` | `U+0103` | `U+0061 U+0306` (a + trăng) |
| `Ỷ` | `U+1EF6` | `U+0059 U+0309` (Y + hỏi) |
| `đ` | `U+0111` | `U+0111` (**không đổi!**) |
| `Đ` | `U+0110` | `U+0110` (**không đổi!**) |

Hai dạng trông giống hệt nhau trên màn hình, nhưng với Java là hai chuỗi khác nhau (đã chạy thử):

```java
String nfc = Normalizer.normalize("Hòa", Normalizer.Form.NFC);   // 3 ký tự
String nfd = Normalizer.normalize("Hòa", Normalizer.Form.NFD);   // 4 ký tự
nfc.equals(nfd);          // false
nfc.startsWith("Ho");     // false  ('ò' ≠ 'o')
nfd.startsWith("Ho");     // true   (ký tự thứ 2 đúng là 'o', dấu huyền nằm sau)
```

Dữ liệu thật có thể đến ở **cả hai dạng**: phần lớn bàn phím và web gửi NFC, nhưng văn bản chép từ một số nguồn (ví dụ tên file trên macOS) có thể ở dạng NFD. Đây là lý do không bao giờ so chuỗi tiếng Việt "thô".

### 7.2. Công thức bỏ dấu: tách ra rồi xóa phần dấu

Ý tưởng: chuyển về **NFD** để mọi dấu thành code point riêng, rồi **xóa mọi code point thuộc loại dấu**. Trong regex của Java, `\p{M}` khớp mọi ký tự thuộc nhóm Unicode "Mark" (dấu).

Làm từng bước với `"  Đêm Nhạc   Trịnh "`:

```
Bước 0, đầu vào:          "  Đêm Nhạc   Trịnh "
Bước 1, NFD:              "  Đ e ̂ m   N h a ̣ c     T r i ̣ n h "
                           (ê → e + U+0302, ạ → a + U+0323, ị → i + U+0323;
                            tên 14 ký tự thành 17 ký tự, chưa kể khoảng trắng thừa)
Bước 2, xóa \p{M}:        "  Đem Nhac   Trinh "
Bước 3, đ → d, Đ → D:     "  Dem Nhac   Trinh "
Bước 4, bỏ khoảng trắng hai đầu, gộp khoảng trắng liên tiếp:
                          "Dem Nhac Trinh"
Bước 5, chữ thường (Locale.ROOT):
                          "dem nhac trinh"
```

```java
private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
private static final Pattern SPACES = Pattern.compile("\\s+");

/** "  Đêm Nhạc   Trịnh " → "dem nhac trinh". Dùng cho CẢ lúc thêm lẫn lúc tìm. */
static String normalize(String text) {
  String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
  String noMarks = COMBINING_MARKS.matcher(decomposed).replaceAll("");
  String noD = noMarks.replace('đ', 'd').replace('Đ', 'D');
  String oneSpace = SPACES.matcher(noD.strip()).replaceAll(" ");
  return oneSpace.toLowerCase(Locale.ROOT);
}
```

Kết quả chạy thử:

| Đầu vào | `normalize(...)` |
|---|---|
| `"Đêm Nhạc Trịnh"` | `"dem nhac trinh"` |
| `"  Rock   Night  "` | `"rock night"` |
| `"Nguyễn"` | `"nguyen"` |
| `"ĐÀ LẠT Acoustic"` | `"da lat acoustic"` |
| `"Sơn Tùng M-TP"` | `"son tung m-tp"` |
| `"Hòa Nhạc"` và `"Hoa Nhạc"` | cả hai đều `"hoa nhac"` |

`Pattern` được biên dịch **một lần** thành hằng số `static final`. Gọi `String.replaceAll("\\p{M}", "")` trực tiếp cũng đúng, nhưng mỗi lần gọi lại biên dịch regex một lần.

### 7.3. Trường hợp đặc biệt: `đ` và `Đ`

Nhìn lại bảng ở mục 7.1: NFD **không tách** `đ` (`U+0111`, tên Unicode là "Latin small letter d with stroke"). Với Unicode, cái gạch ngang của `đ` là một phần của hình chữ, **không phải** một dấu kết hợp như dấu sắc hay dấu mũ. Mình đã kiểm tra cả dạng NFKD (dạng tách "mạnh" hơn): cũng không tách.

Nếu quên bước thay riêng, kết quả chạy thử là:

```
"Đêm đầu"  → NFD, xóa dấu, chữ thường →  "đem đau"     ← vẫn còn đ!
```

Người dùng gõ `dem` sẽ **không bao giờ** tìm ra "Đêm Nhạc". Đây là lỗi kinh điển của mọi hệ thống tìm kiếm tiếng Việt, và test với tên không có chữ đ sẽ không bắt được nó. Vì vậy test của SEAT-06 **phải** có một tên bắt đầu bằng `Đ`.

### 7.4. Vì sao `toLowerCase(Locale.ROOT)`?

`toLowerCase()` **không tham số** dùng ngôn ngữ mặc định của máy đang chạy. Với tiếng Thổ Nhĩ Kỳ, chữ `I` hoa viết thường thành `ı` (i không chấm, `U+0131`), không phải `i`. Kết quả chạy thử:

```java
"TITLE".toLowerCase(Locale.forLanguageTag("tr"));   // "tıtle"  (U+0131 ở vị trí 2)
"TITLE".toLowerCase(Locale.ROOT);                   // "title"
```

Cùng một code, chạy trên máy cài tiếng Thổ Nhĩ Kỳ thì tìm `"title"` không ra. `Locale.ROOT` nghĩa là "không theo ngôn ngữ nào", cho kết quả giống nhau trên mọi máy. `SeatCode.parse` của repo cũng dùng `toUpperCase(Locale.ROOT)` vì đúng lý do này.

### 7.5. Ba quy tắc khi dùng hàm chuẩn hóa

1. **Một hàm duy nhất, dùng cho cả hai phía.** Chuẩn hóa tên khi thêm vào trie, và chuẩn hóa từ khóa khi tìm, bằng **cùng một hàm**. Nếu hai phía lệch nhau (ví dụ phía thêm gộp khoảng trắng còn phía tìm thì không), sẽ có những từ khóa không bao giờ khớp.
2. **Chỉ dùng chuỗi đã chuẩn hóa để so sánh, không bao giờ để hiển thị.** Kết quả trả về là đối tượng `Event` với tên gốc `"Đêm Nhạc Trịnh"`.
3. **Chấp nhận va chạm.** `"Hòa Nhạc"` và `"Hoa Nhạc"` thành cùng một chuỗi, nên gõ `hoa` sẽ ra cả hai. Đó là cái giá của "bỏ dấu" và thường là điều người dùng muốn. Nếu cần ưu tiên kết quả khớp đúng dấu, đó là chuyện **xếp hạng**, không phải chuyện tìm.

### 7.6. `char` hay code point?

Trie trong bài dùng `char` (16 bit) làm cạnh. Sau khi chuẩn hóa, tên tiếng Việt chỉ còn chữ Latin không dấu, chữ số, khoảng trắng và dấu câu, đều vừa một `char`. Ký tự ngoài vùng cơ bản của Unicode (ví dụ emoji) chiếm **hai** `char` (gọi là surrogate pair); trie vẫn chạy đúng vì cả phía thêm lẫn phía tìm đều tách giống nhau. Muốn chặt chẽ hơn có thể duyệt bằng `String.codePoints()` và dùng `Integer` làm khóa của map, nhưng ở M0 không cần.

> ✅ **Tự kiểm tra 7:** (a) Vì sao chỉ `replaceAll("\\p{M}", "")` mà **không** chuyển NFD trước thì không bỏ được dấu của chữ `"Hòa"` gõ từ bàn phím thông thường? (b) Một bạn chuẩn hóa tên bằng hàm đầy đủ khi thêm vào trie, nhưng khi tìm chỉ gọi `prefix.toLowerCase()`. Gõ `"Đêm"` có ra "Đêm Nhạc Trịnh" không?
> <details><summary>Đáp án</summary>(a) Bàn phím thường gửi dạng NFC: <code>ò</code> là một code point <code>U+00F2</code>, thuộc nhóm chữ cái chứ không phải nhóm dấu, nên <code>\p{M}</code> không khớp gì. Phải NFD trước để dấu tách thành code point riêng. (b) Không. Trong trie, cạnh đầu tiên là <code>d</code>, còn từ khóa sau <code>toLowerCase()</code> là <code>"đêm"</code>, cạnh <code>đ</code> không tồn tại. Đây đúng là lỗi "hai phía lệch nhau" ở quy tắc 1.</details>

---

## 8. Độ phức tạp và bộ nhớ: trie có đáng không?

### 8.1. Bảng so sánh thời gian

Ký hiệu: n = số tên, L = độ dài tên, P = độ dài tiền tố, k = số kết quả, S = số nút trong nhánh của tiền tố. Mọi cách đều giả sử tên đã được chuẩn hóa sẵn khi thêm.

| Cách | Thêm một tên | Tìm theo tiền tố | Ghi chú |
|---|---|---|---|
| Quét tuyến tính + `startsWith` | O(L) (chuẩn hóa) | **O(n · P)** | Đơn giản nhất |
| Mảng sắp xếp + tìm nhị phân ([G0.12](12-sap-xep-tim-kiem.md)) | **O(n)** (chèn, dịch mảng) | O(P log n + k) | Tốt khi dữ liệu gần như không đổi |
| `TreeMap.subMap(p, p + '￿')` ([G0.08](08-cay-bst.md)) | O(L log n)* | O(P log n + k)* | Có sẵn trong JDK, một dòng code |
| **Trie** | **O(L)** | **O(P + S)** | Không phụ thuộc n; tốn bộ nhớ |

\* Cây đi qua O(log n) nút, và mỗi lần so sánh hai chuỗi tốn tới O(độ dài chuỗi), nên có thừa số L hoặc P đi kèm log n. Thực tế hai chuỗi thường khác nhau ngay từ vài ký tự đầu, nên phép so sánh kết thúc sớm.

Điểm mạnh riêng của trie: chi phí pha 1 **hoàn toàn không phụ thuộc n**. Với 100 tên hay 100 triệu tên, đi tới nút "ro" vẫn là 2 bước.

### 8.2. Bảng so sánh bộ nhớ (có số đo)

Trie trả giá bằng bộ nhớ: **mỗi ký tự khác nhau ở mỗi vị trí là một nút**, mỗi nút là một đối tượng Java cộng một map. Mình đo trên máy thử (JDK 21, mặc định), 100.000 tên tổng hợp, tổng khoảng 2,04 triệu ký tự, mỗi tên có hậu tố số riêng nên ít chia sẻ đuôi. Cách đo thô: hiệu `totalMemory − freeMemory` trước và sau khi dựng, sau khi gọi `System.gc()` vài lần. Các con số chỉ để so **bậc độ lớn**, không phải benchmark chính xác:

| Cấu trúc | Bộ nhớ (xấp xỉ) | Ghi chú |
|---|---|---|
| `ArrayList<String>` chứa 100.000 tên | ~7 MB | Chỉ chuỗi |
| Trie, mỗi nút một `HashMap` + `ArrayList` tạo sẵn | ~130 MB | 642.706 nút |
| Trie, mỗi nút một `TreeMap` + `ArrayList` tạo sẵn | ~91 MB | Cùng số nút |
| Trie, map và list chỉ tạo khi cần (lazy) | ~79 MB | Cùng số nút |

Trie tốn **hơn 10 lần** bộ nhớ so với danh sách tên. Đó là đánh đổi cốt lõi: **mua tốc độ bằng bộ nhớ**.

Cách giảm (đọc thêm, không cần ở M0):

- **Tạo lười** map con và tập giá trị (đa số nút là lá hoặc chỉ có một con).
- Bảng chữ cái nhỏ và cố định thì dùng **mảng** con thay cho map (ví dụ 26 ô cho a–z). Với tên sự kiện thì không được: sau chuẩn hóa vẫn còn chữ số, khoảng trắng, dấu gạch, và cả chữ của ngôn ngữ khác.
- **Trie nén** (radix tree, còn gọi là Patricia trie): gộp các chuỗi nút chỉ có một con thành **một cạnh mang cả chuỗi**. Ví dụ đuôi `c → k → ␣ → n → i → g → h → t` của "rock night" thành một cạnh `"ck night"`. Số nút giảm mạnh, nhưng code thêm và xóa phức tạp hơn.

### 8.3. Vậy ở M0 nên chọn gì?

Thành thật: với vài chục đến vài nghìn sự kiện, **mọi cách đều nhanh**, và `TreeMap.subMap` là đơn giản nhất. SEAT-06 yêu cầu trie để bạn học cấu trúc này, và yêu cầu **ghi Big-O, so với tuyến tính** để bạn tập thói quen nói về đánh đổi. Một PR tốt nói rõ cả hai điều: "dùng trie theo yêu cầu, O(P + S) mỗi lần tìm; ở quy mô M0 quét tuyến tính cũng đủ; trie tốn khoảng X lần bộ nhớ".

### 8.4. Nhìn trước M3: database làm việc này thế nào?

Khi sự kiện nằm trong PostgreSQL:

- `WHERE name_search LIKE 'ro%'` (tiền tố) có thể dùng **B-tree index**, vì mọi chuỗi bắt đầu bằng "ro" nằm liền nhau theo thứ tự sắp xếp, giống hệt mẹo `subMap` ở trên. Với collation không phải `C`, index cần được tạo với operator class `text_pattern_ops` thì `LIKE` mới dùng được nó.
- `WHERE name LIKE '%ro%'` (ở giữa) **không** dùng được B-tree, vì chuỗi chứa "ro" ở giữa nằm rải rác khắp nơi trong thứ tự sắp xếp. Cần index kiểu khác (extension `pg_trgm`) hoặc full-text search.
- Bỏ dấu: PostgreSQL có extension `unaccent`. Hoặc đơn giản hơn: lưu thêm một cột `name_search` chứa kết quả của **chính hàm `normalize` bạn viết hôm nay**, đánh index cột đó.

Chi tiết ở [G4.05](../gd4-backend/05-index.md). Ý chính: hiểu trie và tiền tố giúp bạn hiểu **vì sao** `LIKE 'ro%'` nhanh còn `LIKE '%ro%'` thì không.

---

## 9. Luyện tập

Viết vào một file nháp ngoài repo (ví dụ `TriePractice.java`), chạy bằng `java TriePractice.java`. Trên Windows, nếu chữ có dấu in ra bị lỗi font, chạy `java -Dstdout.encoding=UTF-8 TriePractice.java`.

### 9.1. Các bài

| Bài | Việc | Ôn lại mục | Tự kiểm tra bằng |
|---|---|---|---|
| 1 | **Trên giấy:** vẽ trie sau khi thêm `"rock"`, `"rocket"`, `"rose"`. Đếm số nút (không tính gốc) | 4 | 8 nút |
| 2 | **Trên giấy:** dự đoán `normalize` của 5 chuỗi ở bảng mục 7.2 mà không nhìn đáp án | 7 | Bảng mục 7.2 |
| 3 | **Code:** `PrefixIndex<V>` với `insert(key, value)`, `search(prefix, limit)`, `containsExact(key)`, `nodeCount()` | 3–5, 7 | Bảng kết quả bên dưới |
| 4 | **Code:** `remove(key, value)` có tỉa nút | 6 | Bảng kết quả bên dưới |
| 5 | **Kiểm tra chéo:** sinh 3.000 tên ngẫu nhiên (có dấu), so kết quả `search` của trie với quét tuyến tính và với `TreeMap.subMap` | 8.1 | Ba tập kết quả phải **bằng nhau** cho mọi tiền tố |
| 6 | **Mở rộng:** tìm theo tiền tố của **bất kỳ từ nào** trong tên: `"night"` ra "Rock Night" | 3, 4 | Bảng kết quả bên dưới |

**Dữ liệu chung cho Bài 3, 4, 6:**

```java
String[][] events = {
    {"Rock Night", "E1"}, {"Romance Show", "E2"}, {"Rồng Vàng Gala", "E3"}, {"Jazz Day", "E4"},
    {"Đêm Nhạc Trịnh", "E5"}, {"Rock Night", "E6"}, {"Ro", "E7"}};
PrefixIndex<String> idx = new PrefixIndex<>();
for (String[] e : events) {
  idx.insert(e[0], e[1]);
}
```

**Kết quả mong đợi Bài 3** (sắp kết quả trước khi in, vì thứ tự duyệt `HashMap` không xác định):

| Gọi | Mong đợi |
|---|---|
| `nodeCount()` | 54 |
| `search("ro")`, `search("RO")`, `search("rồ")` | `[E1, E2, E3, E6, E7]` |
| `search("roc")`, `search("rock night")` | `[E1, E6]` |
| `search("dem")`, `search("Đêm nhạc")` | `[E5]` |
| `search("x")`, `search("rock nightx")` | `[]` |
| `search("r", 2).size()` | 2 |
| `containsExact("ROCK NIGHT")`, `containsExact("rock")`, `containsExact("ro")` | `true`, `false`, `true` |

**Kết quả mong đợi Bài 4** (gọi lần lượt trên cùng `idx` ở trên):

| Gọi | Trả về | `nodeCount()` sau đó | Ghi chú |
|---|---|---|---|
| `remove("Ro", "E7")` | `true` | 54 | Nút o vẫn còn con, không tỉa |
| `remove("Rock Night", "E1")` | `true` | 54 | E6 vẫn dùng nút cuối |
| `remove("Đêm Nhạc Trịnh", "E5")` | `true` | 40 | Tỉa cả 14 nút của "dem nhac trinh" |
| `remove("Đêm Nhạc Trịnh", "E5")` lần nữa | `false` | 40 | |
| `remove("abc", "E9")` | `false` | 40 | |
| `remove("Rock Night", "E6")` | `true` | 32 | Tỉa 8 nút `c, k, ␣, n, i, g, h, t` |

Sau đó `search("ro")` phải là `[E2, E3]`.

**Kết quả mong đợi Bài 6** (thêm sự kiện `{"Rock Rock Fest", "E8"}` vào dữ liệu):

| Gọi | Mong đợi (thứ tự không quan trọng) |
|---|---|
| `"night"` | E1, E6 |
| `"nhac"` | E5 |
| `"vang g"` | E3 |
| `"rock"` | E1, E6, E8 (**E8 chỉ một lần**, dù cả hai từ của nó khớp) |
| `"ro"` | E1, E2, E3, E6, E7, E8 |

### 9.2. Quy tắc tự học

- Mắc kẹt quá 20 phút thì mở **gợi ý**. Vẫn kẹt thì mới mở **lời giải**.
- Đã mở lời giải thì **xóa code, đợi 10 phút, rồi tự viết lại** từ đầu.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** "rocket" đi chung r-o-c-k với "rock", chỉ thêm e, t. "rose" chung r-o.
- **Bài 3:** viết một hàm riêng `find(normalized)` trả nút cuối hoặc `null`; cả `search` và `containsExact` dùng nó. Đếm `nodeCount` ở đúng chỗ tạo nút mới. Với `limit`, kiểm tra `out.size() >= limit` cả trước khi thêm giá trị lẫn trước khi đi xuống con.
- **Bài 4:** lưu đường đi vào `Deque` (dùng như stack). Sau khi bỏ giá trị, đi ngược từ cuối: nút nào `values` rỗng **và** `children` rỗng thì `remove` khỏi map của cha bằng đúng ký tự tương ứng.
- **Bài 5:** chuẩn hóa tiền tố một lần, rồi so `Set` kết quả của ba cách.
- **Bài 6:** với mỗi tên, thêm vào trie **mọi hậu tố bắt đầu ở đầu một từ** ("rock night" và "night"). Khi tìm, khử trùng bằng `LinkedHashSet`.

</details>

<details>
<summary>🔑 Lời giải Bài 1–2</summary>

**Bài 1.**

```
(gốc)
  └─ r ─ o ─┬─ c ─ k★ ─ e ─ t★
            └─ s ─ e★
```

8 nút: r, o, c, k, e, t, s, e (hai nút `e` là hai nút khác nhau ở hai nhánh). `"rock"` có ★ ở nút **giữa** đường (k), vì nó là tiền tố của `"rocket"`. Đã kiểm tra bằng code: 8 nút.

**Bài 2.** Xem bảng mục 7.2. Chỗ hay sai: quên đổi `Đ` (ra `"đem nhac trinh"`), quên gộp khoảng trắng (ra `"rock   night"`).

</details>

<details>
<summary>🔑 Lời giải Bài 3–4</summary>

```java
static final class PrefixIndex<V> {
  private static final class Node<V> {
    final Map<Character, Node<V>> children = new HashMap<>();
    final Set<V> values = new LinkedHashSet<>();
  }

  private final Node<V> root = new Node<>();
  private int nodeCount;

  int nodeCount() {
    return nodeCount;
  }

  /** O(L), L = độ dài khóa đã chuẩn hóa. */
  void insert(String key, V value) {
    Node<V> node = root;
    for (char c : SearchText.normalize(key).toCharArray()) {
      Node<V> next = node.children.get(c);
      if (next == null) {
        next = new Node<>();
        node.children.put(c, next);
        nodeCount++;
      }
      node = next;
    }
    node.values.add(value);
  }

  /** O(P + S): P = độ dài tiền tố, S = số nút trong nhánh bên dưới. */
  List<V> search(String prefix, int limit) {
    Node<V> node = find(SearchText.normalize(prefix));
    List<V> out = new ArrayList<>();
    if (node != null) {
      collect(node, out, limit);
    }
    return out;
  }

  boolean containsExact(String key) {
    Node<V> node = find(SearchText.normalize(key));
    return node != null && !node.values.isEmpty();
  }

  /** Bỏ một giá trị khỏi một khóa; tỉa các nút không còn dùng. O(L). */
  boolean remove(String key, V value) {
    String k = SearchText.normalize(key);
    Deque<Node<V>> path = new ArrayDeque<>();
    Node<V> node = root;
    path.push(node);
    for (char c : k.toCharArray()) {
      node = node.children.get(c);
      if (node == null) {
        return false;
      }
      path.push(node);
    }
    if (!node.values.remove(value)) {
      return false;
    }
    for (int i = k.length() - 1; i >= 0; i--) {
      Node<V> child = path.pop();
      if (!child.values.isEmpty() || !child.children.isEmpty()) {
        break;                                  // nút còn dùng → dừng tỉa
      }
      path.peek().children.remove(k.charAt(i)); // gỡ khỏi cha
      nodeCount--;
    }
    return true;
  }

  private Node<V> find(String normalized) {
    Node<V> node = root;
    for (char c : normalized.toCharArray()) {
      node = node.children.get(c);
      if (node == null) {
        return null;
      }
    }
    return node;
  }

  private void collect(Node<V> node, List<V> out, int limit) {
    for (V v : node.values) {
      if (out.size() >= limit) {
        return;
      }
      out.add(v);
    }
    for (Node<V> child : node.children.values()) {
      if (out.size() >= limit) {
        return;
      }
      collect(child, out, limit);
    }
  }
}
```

`SearchText.normalize` là hàm ở mục 7.2, đặt trong một class tiện ích `final` có constructor `private`. Toàn bộ lời giải (Bài 3–6) đã chạy với dữ liệu ở mục 9.1 và ra đúng các bảng kết quả.

Chú ý vòng tỉa: `i` đi từ ký tự cuối về đầu, đúng thứ tự `pop` từ stack, nên `k.charAt(i)` là ký tự của cạnh nối nút vừa `pop` với cha của nó (`path.peek()`).

</details>

<details>
<summary>🔑 Lời giải Bài 5–6</summary>

**Bài 5** (khung kiểm tra, `names` là danh sách tên ngẫu nhiên, `trie.insert(names.get(i), i)`):

```java
TreeMap<String, List<Integer>> sorted = new TreeMap<>();
for (int i = 0; i < names.size(); i++) {
  sorted.computeIfAbsent(SearchText.normalize(names.get(i)), x -> new ArrayList<>()).add(i);
}
for (String q : List.of("r", "ro", "roc", "rồng", "dem", "đêm n", "hoa", "hòa", "x")) {
  String nq = SearchText.normalize(q);
  Set<Integer> byTrie = new HashSet<>(trie.search(q, Integer.MAX_VALUE));
  Set<Integer> byScan = new HashSet<>();
  for (int i = 0; i < names.size(); i++) {
    if (SearchText.normalize(names.get(i)).startsWith(nq)) {
      byScan.add(i);
    }
  }
  Set<Integer> byTree = new HashSet<>();
  sorted.subMap(nq, true, nq + Character.MAX_VALUE, false).values().forEach(byTree::addAll);
  if (!byTrie.equals(byScan) || !byScan.equals(byTree)) {
    throw new AssertionError("Lệch ở tiền tố: " + q);
  }
}
```

Ba cách cho cùng kết quả trên mọi tiền tố là bằng chứng mạnh rằng trie của bạn đúng (đã chạy với 3.000 tên).

**Bài 6.**

```java
static final class WordIndex {
  private final PrefixIndex<String> index = new PrefixIndex<>();

  void add(String name, String id) {
    String n = SearchText.normalize(name);
    for (int i = 0; i < n.length(); i++) {
      if (i == 0 || n.charAt(i - 1) == ' ') {
        index.insert(n.substring(i), id);     // "rock night" và "night"
      }
    }
  }

  List<String> search(String prefix) {
    return List.copyOf(new LinkedHashSet<>(index.search(prefix, Integer.MAX_VALUE)));
  }
}
```

Cái giá: một tên có w từ được thêm w lần, tổng độ dài các hậu tố có thể gấp nhiều lần tên gốc, nên bộ nhớ tăng mạnh. Đây là lý do SEAT-06 chỉ yêu cầu tiền tố của **cả tên**.

</details>

---

## 10. Áp dụng vào TicketHub: SEAT-06

Nhắc lại acceptance criteria của [SEAT-06](../../TicketHub-M0-Backlog.md#seat-06--tìm-sự-kiện-theo-tiền-tố-tên--p1--3-sp):

- Dùng **trie** (không phân biệt hoa thường, bỏ dấu tiếng Việt).
- Kết quả **sắp xếp theo ngày diễn ra**.
- Ghi Big-O của insert và search; **so sánh với cách duyệt tuyến tính**.

Phần này **không đưa code hoàn chỉnh ngay**. Mình đi qua các quyết định thiết kế; bạn tự code rồi đối chiếu với lời giải tham khảo ở cuối.

### 10.1. Quyết định 1: hàm chuẩn hóa đặt ở đâu?

"Tìm kiếm không phân biệt hoa thường và dấu" là một **quy tắc nghiệp vụ** của TicketHub, không phải chi tiết của trie. Ở M3, adapter PostgreSQL cũng phải chuẩn hóa **y hệt** (để điền cột `name_search`, mục 8.4).

| Phương án | Ưu | Nhược |
|---|---|---|
| Viết thẳng trong class trie | Gọn | M3 phải chép lại; dễ lệch |
| **Hàm thuần (pure function) trong `domain`, ví dụ `SearchText.normalize`** | Một định nghĩa duy nhất, test riêng được, M3 dùng lại | Thêm một class nhỏ |
| Trong tầng `cli` | | Domain và repository không dùng được; sai tầng |

Chọn **hàm thuần trong `domain`**: không I/O, không phụ thuộc gì ngoài JDK, đúng quy tắc "domain không import gì từ các tầng khác".

### 10.2. Quyết định 2: trie nằm ở đâu?

Trie là **cách cài đặt** của câu hỏi "tìm sự kiện theo tiền tố tên". Ở M3, câu hỏi đó sẽ được trả lời bằng SQL. Vì vậy:

```
application/port/EventRepository
   ... + findByNamePrefix(String prefix) → List<Event>
        ▲
infrastructure/InMemoryEventRepository
   Map<EventId, Event> events         (SEAT-01, G0.07)
   PrefixIndex<EventId> nameIndex     (SEAT-06, bài này)
   save(): thêm vào CẢ HAI cấu trúc
```

Use case `SearchEvents` ở tầng `application` chỉ gọi port, không biết có trie. Phương án khác là để `PrefixIndex` thành một thành phần riêng do use case `CreateEvent` cập nhật; cách đó tách bạch hơn nhưng dễ **quên cập nhật** khi có thêm đường tạo sự kiện mới (ví dụ nạp từ file JSON ở DOC-03). Để repository giữ cả hai cấu trúc thì chỉ có **một cửa** là `save`.

### 10.3. Quyết định 3: lưu gì ở nút kết thúc?

Lưu **`EventId`**, không lưu `Event`. Lý do: `Event` là aggregate thay đổi liên tục (ghế được giữ, bán); repository đã có `Map<EventId, Event>` làm nguồn sự thật duy nhất. Trie chỉ trả về mã, rồi tra map O(1) mỗi mã. Dùng **`Set`** vì hai sự kiện có thể trùng tên sau chuẩn hóa ("Rock Night" hai năm, "Hòa Nhạc" và "Hoa Nhạc").

### 10.4. Quyết định 4: map con dùng gì?

| Phương án | Ưu | Nhược |
|---|---|---|
| `Node[26]` (a–z) | Nhanh, gọn | Tên sau chuẩn hóa vẫn có số, khoảng trắng, dấu gạch ("Sơn Tùng M-TP"): **không đủ** |
| **`HashMap<Character, Node>`** | Nhận mọi ký tự | Tốn bộ nhớ nhất (mục 8.2) |
| `TreeMap<Character, Node>` | Nhận mọi ký tự, duyệt theo bảng chữ cái, ít bộ nhớ hơn `HashMap` trong phép đo | Mỗi bước O(log số con), thường chỉ vài con nên không đáng kể |

Ở M0, chọn `HashMap` hoặc `TreeMap` đều được. Thứ tự duyệt không quan trọng vì kết quả còn phải sắp theo ngày.

### 10.5. Quyết định 5: từ khóa rỗng, giới hạn kết quả, thứ tự

- **Từ khóa rỗng** (hoặc chỉ toàn khoảng trắng, hoặc chỉ toàn dấu): sau chuẩn hóa thành `""`, trie sẽ trả **mọi** sự kiện. Quyết định: ném `InvalidInputException("Từ khóa tìm kiếm không được để trống")`. Kiểm tra trên chuỗi **đã chuẩn hóa**, không phải chuỗi gốc.
- **Sắp theo ngày:** gom xong mới sắp, theo `(startsAt, id)`. Có `id` để hai sự kiện cùng giờ vẫn ra thứ tự xác định ([G0.08](08-cay-bst.md), bẫy comparator; [G0.09](09-heap.md), bẫy 3).
- **Giới hạn kết quả:** acceptance criteria không yêu cầu. Nếu thêm `--limit 10`, lưu ý một điều tinh tế: "sắp theo ngày" và "dừng sớm khi đủ 10" **xung đột nhau**. Trie duyệt theo ký tự, không theo ngày, nên 10 kết quả đầu tiên gom được chưa chắc là 10 sự kiện sớm nhất. Muốn đúng thì phải gom **hết**, sắp, rồi cắt 10. (Muốn vừa đúng vừa dừng sớm thì mỗi nút phải lưu sẵn top 10 theo ngày của cả nhánh, phức tạp hơn nhiều; chưa cần ở M0.)

### 10.6. Quyết định 6: chỉ tiền tố cả tên, hay tiền tố từng từ?

Acceptance criteria nói "tiền tố tên": `"ro"` ra "Rock Night", còn `"night"` thì không bắt buộc. Làm theo đúng yêu cầu. Nếu muốn mở rộng (Bài 6), ghi lại trong PR như một đề xuất cho sau, kèm chi phí bộ nhớ.

### 10.7. Test cần viết

Test cho `SearchText.normalize` (domain, không cần trie):

| # | Đầu vào | Mong đợi | Bắt lỗi gì |
|---|---|---|---|
| 1 | `"Đêm Nhạc Trịnh"` | `"dem nhac trinh"` | Quên `Đ`/`đ`, quên dấu nặng |
| 2 | `"ROCK NIGHT"` | `"rock night"` | Hoa thường |
| 3 | `"  Rock   Night  "` | `"rock night"` | Khoảng trắng |
| 4 | Chuỗi `"Hòa"` ở dạng **NFD** (`Normalizer.normalize("Hòa", NFD)`) | `"hoa"` | Đầu vào dạng tách rời |
| 5 | `"Sơn Tùng M-TP"` | `"son tung m-tp"` | ư, ơ; giữ ký tự không phải chữ |
| 6 | Đặt `Locale.setDefault(Locale.forLanguageTag("tr"))` rồi `"TITLE"` | `"title"` | Quên `Locale.ROOT` (nhớ khôi phục locale cũ sau test) |

Test cho use case `SearchEvents`:

| # | Given | When | Then |
|---|---|---|---|
| 1 | Rock Night (1/3), Romance Show (15/3), Jazz Day (8/3) | `search("ro")` | Rock Night, Romance Show, **theo ngày** |
| 2 | Như trên, thêm Rồng Vàng Gala (5/3) | `search("RO")` | Rock Night, Rồng Vàng Gala, Romance Show |
| 3 | Đêm Nhạc Trịnh | `search("dem")` và `search("Đêm")` | Đều tìm thấy |
| 4 | Hai sự kiện **cùng tên** Rock Night, ngày khác nhau | `search("rock")` | Cả hai, theo ngày |
| 5 | Bất kỳ | `search("xyz")` | Danh sách rỗng, không lỗi |
| 6 | Bất kỳ | `search("")`, `search("   ")` | `InvalidInputException` |
| 7 | Sự kiện tên `"Ro"` và `"Rock Night"` | `search("ro")` | Cả hai (tên là tiền tố của tên khác) |
| 8 | Hai sự kiện cùng thời điểm | `search(...)` | Thứ tự xác định theo `id` |

### 10.8. Ghi chú Big-O cho PR (Definition of Done)

```markdown
### Cấu trúc dữ liệu và độ phức tạp
- Chuẩn hóa: `SearchText.normalize` (NFD → bỏ \p{M} → đ/Đ → gộp khoảng trắng → lowercase ROOT), O(L).
- Chỉ mục tên: trie `PrefixIndex<EventId>` trong `InMemoryEventRepository`, map con là `HashMap`.
  - insert: O(L), L = độ dài tên.
  - search: O(P + S + k log k), P = độ dài tiền tố, S = số nút trong nhánh, k = số kết quả
    (k log k để sắp theo ngày). Không phụ thuộc tổng số sự kiện n.
- So với duyệt tuyến tính: O(n · P) mỗi lần tìm (tên đã chuẩn hóa sẵn), O(n · L) nếu chuẩn hóa mỗi lần.
  Ở quy mô M0 (vài chục sự kiện) cả hai đều tức thời; trie tốn bộ nhớ hơn nhiều lần
  (mỗi ký tự một nút).
- Đã cân nhắc: `TreeMap.subMap(p, p + '￿')` (đơn giản hơn, O(P log n + k)), tìm theo từng từ
  (chưa làm: không có trong acceptance criteria, tốn thêm bộ nhớ).
```

### 10.9. Lời giải tham khảo

Chỉ mở khi đã tự code xong và test đã xanh.

<details>
<summary>🔑 Phần lõi của <code>SearchText</code>, repository và <code>SearchEvents</code></summary>

```java
// domain
/** Chuẩn hóa chuỗi để tìm kiếm: không phân biệt hoa thường, bỏ dấu tiếng Việt. */
public final class SearchText {
  private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern SPACES = Pattern.compile("\\s+");

  private SearchText() {}

  public static String normalize(String text) {
    String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
    String noMarks = COMBINING_MARKS.matcher(decomposed).replaceAll("");
    String noD = noMarks.replace('đ', 'd').replace('Đ', 'D');
    String oneSpace = SPACES.matcher(noD.strip()).replaceAll(" ");
    return oneSpace.toLowerCase(Locale.ROOT);
  }
}
```

```java
// infrastructure: phần thêm vào InMemoryEventRepository của SEAT-01
private final PrefixIndex<EventId> nameIndex = new PrefixIndex<>();

@Override
public void save(Event event) {
  Event existing = events.putIfAbsent(event.id(), event);
  if (existing == null) {
    nameIndex.insert(event.name(), event.id());   // chỉ thêm khi là sự kiện mới
  } else if (existing != event) {
    throw new IllegalStateException("Mã sự kiện bị trùng: " + event.id());
  }
}

/** O(P + S). Thứ tự chưa sắp; use case sắp theo ngày. */
@Override
public List<Event> findByNamePrefix(String prefix) {
  return nameIndex.search(prefix, Integer.MAX_VALUE).stream().map(events::get).toList();
}
```

```java
// application
public final class SearchEvents {
  private static final Comparator<Event> BY_START =
      Comparator.comparing(Event::startsAt).thenComparing(e -> e.id().value());

  private final EventRepository repository;

  public SearchEvents(EventRepository repository) {
    this.repository = repository;
  }

  /** Tìm sự kiện theo tiền tố tên, sắp theo thời điểm diễn ra. */
  public List<Event> search(String prefix) {
    if (prefix == null || SearchText.normalize(prefix).isEmpty()) {
      throw new InvalidInputException("Từ khóa tìm kiếm không được để trống");
    }
    List<Event> found = new ArrayList<>(repository.findByNamePrefix(prefix));
    found.sort(BY_START);
    return found;
  }
}
```

Giả định: tên sự kiện **không đổi** sau khi tạo (M0 chưa có lệnh đổi tên). Nếu sau này có, `save` phải gỡ tên cũ khỏi `nameIndex` (mục 6) trước khi thêm tên mới.

</details>

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Chuẩn hóa khi thêm nhưng không chuẩn hóa (hoặc chuẩn hóa khác) khi tìm | Hai phía lệch nhau, có từ khóa không bao giờ khớp (Tự kiểm tra 7b) | Một hàm `normalize` duy nhất cho cả hai phía |
| Bỏ dấu bằng `replaceAll("\\p{M}", "")` mà không NFD trước | Dạng NFC không có code point dấu riêng, không xóa được gì | NFD trước, rồi mới xóa `\p{M}` |
| Quên `đ`/`Đ` | NFD không tách `đ`; gõ "dem" không ra "Đêm" | `replace('đ', 'd').replace('Đ', 'D')` và có test với tên bắt đầu bằng `Đ` |
| `toLowerCase()` không tham số | Phụ thuộc ngôn ngữ của máy (tiếng Thổ Nhĩ Kỳ: `I` → `ı`) | `toLowerCase(Locale.ROOT)` |
| Quên gộp khoảng trắng | `"Rock  Night"` (hai dấu cách) không khớp `"rock night"` | Gộp `\s+` thành một dấu cách, `strip` hai đầu |
| Dùng `TrieNode[26]` cho tên sự kiện | Không chứa được chữ số, khoảng trắng, dấu gạch | `Map<Character, Node>` |
| Coi "là lá" nghĩa là "kết thúc một tên" | `"ro"` là tiền tố của `"rock"`, ★ nằm giữa đường | Đánh dấu kết thúc riêng (`values` khác rỗng) |
| Lưu một giá trị duy nhất ở nút kết thúc | Hai sự kiện trùng tên, cái sau ghi đè cái trước | Lưu `Set` |
| Từ khóa rỗng trả về mọi sự kiện | Pha 1 dừng ở gốc, pha 2 gom cả trie | Kiểm tra chuỗi đã chuẩn hóa, báo lỗi |
| Giới hạn 10 kết quả bằng cách dừng sớm rồi mới sắp theo ngày | 10 kết quả gom được chưa chắc là 10 sự kiện sớm nhất (mục 10.5) | Gom hết, sắp, rồi cắt |
| Hiển thị tên đã chuẩn hóa ("dem nhac trinh") | Mất dấu, xấu, sai tên | Chỉ dùng chuỗi chuẩn hóa để so sánh |
| Xóa giá trị khỏi trie mà không tỉa nút | Nút chết chiếm bộ nhớ mãi | Tỉa ngược lên (mục 6) |

---

## 12. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Cài đặt trie với <code>insert</code>, <code>search</code>, <code>startsWith</code> (LeetCode 208).</summary>

Mỗi nút có map (hoặc mảng 26 ô nếu chỉ có a–z) từ ký tự tới nút con, và cờ `isEnd`. `insert` đi theo từng ký tự, tạo nút khi thiếu, đặt `isEnd` ở nút cuối: O(L). `search` đi hết từ, trả về `isEnd` của nút cuối. `startsWith` đi hết tiền tố, trả `true` nếu không bị thiếu cạnh. Cả hai O(L). Điểm hay bị hỏi tiếp: vì sao cần `isEnd` (một từ có thể là tiền tố của từ khác), và bộ nhớ tệ nhất là O(tổng độ dài các từ) nút.

</details>

<details>
<summary><b>Q2.</b> Thiết kế autocomplete trả về 5 gợi ý phổ biến nhất cho mỗi tiền tố.</summary>

Trie theo từ khóa, mỗi từ có điểm phổ biến. Cách đơn giản: tới nút tiền tố, gom cả nhánh, lấy top 5 bằng min-heap kích thước 5 ([G0.09](09-heap.md)): O(P + S log 5). Cách nhanh khi đọc nhiều: **mỗi nút lưu sẵn top 5 của cả nhánh**, trả lời trong O(P); cái giá là mỗi lần thêm hoặc đổi điểm phải cập nhật top 5 của mọi nút trên đường đi (O(L) nút), và tốn thêm bộ nhớ. Ở quy mô lớn, dữ liệu phổ biến được tính lại định kỳ và trie được dựng lại theo lô, không cập nhật từng lần gõ. Liên hệ TicketHub: "sắp theo ngày" của SEAT-06 là một tiêu chí xếp hạng, cùng vấn đề với "phổ biến nhất".

</details>

<details>
<summary><b>Q3.</b> Trie hay <code>HashSet</code> để lưu một từ điển?</summary>

Chỉ cần "từ này có trong từ điển không?" thì `HashSet<String>`: O(L) để tính hash, ít bộ nhớ hơn nhiều. Cần các câu hỏi về **tiền tố** (mọi từ bắt đầu bằng "ro", có từ nào bắt đầu bằng "xq" không, tiền tố chung dài nhất) thì trie, vì hash set không có khái niệm "gần nhau theo tiền tố". Một ý hay để nói thêm: `TreeSet` (hoặc mảng sắp xếp) cũng trả lời được câu hỏi tiền tố bằng `subSet(p, p + '￿')` với ít bộ nhớ hơn trie.

</details>

<details>
<summary><b>Q4.</b> Trie tốn quá nhiều bộ nhớ. Bạn giảm thế nào?</summary>

(1) Tạo map con và danh sách giá trị một cách lười. (2) Bảng chữ cái nhỏ và cố định thì dùng mảng thay cho map. (3) **Radix tree / Patricia trie**: gộp chuỗi các nút chỉ có một con thành một cạnh mang cả chuỗi con. (4) Cấu trúc chỉ đọc thì có các dạng nén mạnh hơn (ví dụ trie nén thành mảng, automaton tối thiểu chia sẻ cả **hậu tố** chung). (5) Hoặc đổi sang mảng sắp xếp + tìm nhị phân nếu dữ liệu ít thay đổi. Kèm số liệu: trong phép đo của bài, chỉ riêng việc tạo lười đã giảm từ khoảng 130 MB xuống khoảng 79 MB cho cùng 642.706 nút.

</details>

<details>
<summary><b>Q5.</b> Tìm kiếm không dấu tiếng Việt: những cái bẫy nào?</summary>

Dữ liệu có thể ở dạng NFC hoặc NFD, phải chuẩn hóa về NFD trước khi xóa dấu (`\p{M}`); `đ`/`Đ` không tách được nên phải thay riêng; viết thường phải dùng `Locale.ROOT`; gộp khoảng trắng; dùng **cùng một hàm** cho dữ liệu và từ khóa; chấp nhận va chạm ("Hòa"/"Hoa") và xử lý bằng xếp hạng nếu cần; luôn hiển thị tên gốc. Trong database: cột chuẩn hóa có index, hoặc extension `unaccent` của PostgreSQL.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- Trie: mỗi cạnh một ký tự, mỗi nút là một tiền tố; mọi khóa có chung tiền tố nằm chung một nhánh.
- Thêm O(L). Tìm theo tiền tố O(P + S): đi P bước (không phụ thuộc n), rồi gom nhánh S nút.
- Đánh dấu kết thúc riêng, vì một tên có thể là tiền tố của tên khác. Lưu `Set` giá trị vì tên có thể trùng.
- Xóa phải tỉa ngược các nút không còn ★ và không còn con.
- Chuẩn hóa tiếng Việt: **NFD → xóa `\p{M}` → `đ`/`Đ` → gộp khoảng trắng → `toLowerCase(Locale.ROOT)`**, một hàm duy nhất cho cả thêm lẫn tìm.
- Đánh đổi: nhanh nhưng tốn bộ nhớ (trong phép đo, hơn 10 lần danh sách tên). Ở M0 mọi cách đều nhanh; ghi rõ điều đó trong PR.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Chi phí tìm theo tiền tố trong trie? | O(P + S); pha 1 không phụ thuộc số tên |
| Vì sao cần đánh dấu kết thúc riêng? | Một tên có thể là tiền tố của tên khác ("ro", "rock") |
| Trie "rock", "rocket", "rose" có mấy nút? | 8 |
| NFD làm gì với "ế"? | Tách thành e + U+0302 (mũ) + U+0301 (sắc) |
| `\p{M}` khớp gì? | Mọi ký tự thuộc nhóm Unicode Mark (dấu kết hợp) |
| Vì sao phải thay `đ` riêng? | NFD (và NFKD) không tách `đ`: gạch ngang là một phần của chữ |
| Vì sao `Locale.ROOT`? | Tránh `I` → `ı` trên máy tiếng Thổ Nhĩ Kỳ |
| Tỉa nút khi xóa dừng ở đâu? | Ở nút đầu tiên còn ★ hoặc còn con |
| Giảm bộ nhớ trie bằng cách nào? | Tạo lười, mảng con cho bảng chữ nhỏ, radix tree |
| `LIKE 'ro%'` hay `LIKE '%ro%'` dùng được B-tree? | `'ro%'` (tiền tố) |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, hãy giải thích cho một người chưa học lập trình: **"Vì sao gõ 'dem' mà máy vẫn tìm ra 'Đêm Nhạc', và vì sao nó không cần xem hết mọi sự kiện?"** Nếu bạn kể được chuyện "mỗi tên là một đường dẫn thư mục", và chuyện "chữ có dấu thực ra là chữ gốc cộng dấu, riêng chữ đ thì không", là bạn đã hiểu bài.

### 13.4. Luyện thêm (LeetCode, xếp từ dễ đến khó)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 14 Longest Common Prefix | Có thể giải bằng trie hoặc so trực tiếp | Mục 3 |
| 208 Implement Trie (Prefix Tree) | Cài đặt cơ bản | Bài 3, Q1 |
| 1268 Search Suggestions System | Gợi ý 3 từ theo từng ký tự gõ | Mục 10.5, Q2 |
| 211 Design Add and Search Words Data Structure | Ký tự đại diện `.` → rẽ mọi nhánh | Mục 5 |
| 648 Replace Words | Tìm tiền tố ngắn nhất có trong từ điển | Mục 5.3 |
| 212 Word Search II | Trie + quay lui trên lưới | Nâng cao |

## Đọc thêm

- *Algorithms* (Sedgewick & Wayne), mục 5.2 "Tries": trie R-way, ternary search trie, có phân tích bộ nhớ.
- Javadoc `java.text.Normalizer` và `java.text.Normalizer.Form`.
- Unicode Standard Annex #15 "Unicode Normalization Forms" (unicode.org/reports/tr15): định nghĩa chính thức NFC, NFD, NFKC, NFKD.
- Javadoc `java.util.regex.Pattern`: mục "Unicode support" (cách viết `\p{M}` và các nhóm Unicode khác).
- Tài liệu PostgreSQL: extension `unaccent` và `pg_trgm`, và mục "Operator Classes and Operator Families" (`text_pattern_ops`), đọc khi tới M3.
