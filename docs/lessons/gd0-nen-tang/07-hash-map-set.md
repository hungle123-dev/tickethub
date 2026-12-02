# G0.07 — Hash map và Hash set

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 70–90 phút · Luyện tập 1–2 giờ · Áp dụng SEAT-01: 1 buổi |
| **Cần biết trước** | [G0.04 Big-O](04-big-o.md) (O(1) trung bình, khấu hao) · [G0.05 Mảng](05-mang-danh-sach.md) (truy cập theo chỉ số) · [G0.03 Value object](03-value-object-entity.md) (`equals` theo giá trị) |
| **Dùng cho** | **SEAT-01** `eventId → Event` (chính) · SEAT-03 chặn chọn trùng ghế · SEAT-04 tra lượt giữ theo mã · SEAT-07 `Set<CustomerId>` · M3 cache Redis |
| **Roadmap** | GĐ0 — Cấu trúc dữ liệu: hash map |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích vì sao hash map tra cứu được trong O(1) **trung bình**, và chỉ ra chính xác lúc nào nó thành O(n) hoặc O(log n).
2. **Tính bằng tay** một khóa `String` rơi vào ngăn (bucket) nào của `HashMap`, trước và sau khi bảng nở to (resize).
3. So sánh hai cách xử lý va chạm (**chaining** và **open addressing**), mô phỏng được cả hai trên giấy, kể cả chuyện xóa phần tử.
4. Mô tả những gì `java.util.HashMap` làm bên trong: trộn bit (hash spreading), bảng kích thước lũy thừa của 2, load factor 0,75, resize, đổi ngăn thành cây (treeify).
5. **Phát hiện** lỗi vi phạm hợp đồng `equals`/`hashCode` và lỗi khóa bị sửa sau khi đã bỏ vào map, giải thích được vì sao phần tử "biến mất".
6. **Thiết kế** kho sự kiện `eventId → Event` cho SEAT-01 và bảo vệ được lựa chọn của mình trước các phương án khác.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Trực giác ──► 3. Định nghĩa ──► 4. Đặt vào ngăn từng bước
                                                          │
 7. Bên trong HashMap ◄── 6. Load factor, resize ◄── 5. Va chạm
       │
       ▼
 8. equals/hashCode ──► 9. HashSet ──► 10. Bộ công cụ Java ──► 11. Luyện tập
                                                                    │
     15. Ôn tập ◄── 14. Phỏng vấn ◄── 13. Sai lầm hay gặp ◄── 12. Áp dụng SEAT-01
```

---

## 1. Bài toán: lệnh nào cũng bắt đầu bằng "tìm sự kiện theo mã"

### 1.1. Tình huống

Ở SEAT-01, người tổ chức tạo sự kiện bằng lệnh:

```
event create --name "Rock Night" --date 2027-03-01 --rows 10 --cols 20
→ Đã tạo sự kiện E7
```

Từ đó trở đi, gần như **mọi lệnh** đều mang theo mã sự kiện:

```
seat map E7
seat hold E7 A1 A2 --ttl 600
seat suggest E7 --count 4
waitlist join E7 --user u1 --count 2
```

Việc đầu tiên của mỗi lệnh là: **"đưa tôi đối tượng `Event` có mã `E7`"**. Thao tác này chạy nhiều nhất hệ thống, nên nó phải rẻ.

### 1.2. Thử ba cách "ngây thơ"

Gọi n là số sự kiện đang có.

**Cách A: một `List<Event>`, tìm thì duyệt từ đầu**

```java
Event find(String id) {
  for (Event e : events) {
    if (e.id().equals(id)) {
      return e;
    }
  }
  return null;
}
```

Mỗi lần tìm phải so trung bình n/2 sự kiện, tệ nhất n. **O(n).**

**Cách B: giữ danh sách sắp xếp theo mã, tìm bằng tìm kiếm nhị phân**

Tìm còn O(log n). Nhưng mỗi lần **thêm** sự kiện phải chèn vào đúng chỗ, dịch các phần tử phía sau: O(n).

**Cách C: mảng, dùng chính mã làm chỉ số**

Nếu mã là số nguyên nhỏ và liền nhau (0, 1, 2...) thì `events[7]` là xong, O(1) thật sự. Nhưng mã thật thường là chuỗi (`"E7"`, `"rock-night-2027"`) hoặc số rất lớn, rất thưa (UUID có 2¹²⁸ giá trị). Không thể cấp một mảng to cỡ đó.

### 1.3. Đặt lên bàn cân

| Cách | Thêm | Tìm theo mã | Điều kiện |
|---|---|---|---|
| A. Duyệt danh sách | O(1) | **O(n)** | Không |
| B. Danh sách sắp xếp + tìm nhị phân | **O(n)** | O(log n) | Khóa so sánh được |
| C. Mảng, mã là chỉ số | O(1) | O(1) | Mã phải là số nhỏ, liền nhau |
| **Hash map** (bài này) | **O(1) trung bình** | **O(1) trung bình** | Khóa có `equals` + `hashCode` đúng |

Ước lượng cho mốc M8: giả sử 50.000 sự kiện trong hệ thống và 1.000 lệnh mỗi giây. Cách A tốn khoảng 25.000 phép so sánh mỗi lệnh, tức 25 triệu phép so sánh mỗi giây chỉ để tìm sự kiện. Hash map tốn vài phép so sánh mỗi lệnh.

> 💬 **Nói thật:** ở M0 chỉ có vài chục sự kiện, cách A cũng chạy nhanh. Ta vẫn dùng hash map vì (1) backlog yêu cầu, (2) nó là cấu trúc **đúng với hình dạng bài toán** ("tra theo khóa chính xác"), và (3) đây là cấu trúc dữ liệu bạn sẽ dùng nhiều nhất trong cả sự nghiệp, nên phải hiểu nó tới tầng bên dưới.

### 1.4. Ý tưởng then chốt

Cách C nhanh vì **chỉ số mảng đi thẳng tới ô nhớ**, không cần so sánh. Nó chỉ hỏng vì khóa không phải là chỉ số nhỏ.

Hash map giữ lại cái hay của cách C bằng một mẹo: **biến khóa bất kỳ thành một chỉ số nhỏ**, rồi dùng mảng như cách C. Phần còn lại của bài là giải quyết các rắc rối sinh ra từ mẹo đó.

---

## 2. Trực giác: tủ gửi đồ có ngăn đánh số

Hình dung quầy gửi đồ ở siêu thị có **16 ngăn**, đánh số 0 đến 15. Quy định của quầy rất lạ: khách không được chọn ngăn. Nhân viên lấy **tên khách**, tính theo một công thức cố định ra một con số, chia lấy dư cho 16, được số ngăn.

- Anh Minh gửi đồ: công thức ra 2.188, chia 16 dư 12, cất vào **ngăn 12**.
- Lúc lấy, anh Minh đọc tên. Nhân viên tính lại đúng công thức đó, ra ngăn 12, **đi thẳng tới ngăn 12**, không cần lục 15 ngăn kia.

Ba rắc rối sẽ xuất hiện ngay:

1. **Hai khách ra cùng một ngăn** (va chạm). Ngăn 12 phải chứa được nhiều túi, và lúc lấy phải **xem thẻ tên** trên từng túi để biết túi nào của ai.
2. **Quầy đông dần**, ngăn nào cũng chất nhiều túi, tìm lâu. Phải **mở rộng** quầy (thêm ngăn) và xếp lại túi.
3. **Khách đổi tên** sau khi gửi đồ. Công thức tính ra ngăn khác, nhân viên đi tìm ở ngăn khác và không bao giờ thấy túi.

| Quầy gửi đồ | Hash map |
|---|---|
| Tên khách | Khóa (key), ví dụ `EventId` |
| Túi đồ | Giá trị (value), ví dụ `Event` |
| Công thức tính số từ tên | Hàm băm, `hashCode()` |
| Số ngăn = số đó chia lấy dư cho 16 | Chỉ số bucket |
| Xem thẻ tên trên từng túi trong ngăn | So sánh bằng `equals()` |
| Mở rộng quầy, xếp lại túi | Resize, rehash |
| Khách đổi tên sau khi gửi | Khóa bị sửa sau khi `put`: phần tử "biến mất" |

Mục 5, 6 và 8 lần lượt giải quyết ba rắc rối trên.

---

## 3. Định nghĩa chính xác

**Hash table** (bảng băm) là một mảng gồm m ô, mỗi ô gọi là một **bucket** (ngăn). Để cất cặp (khóa, giá trị):

1. Tính **hash code** của khóa: một số nguyên `h = hash(key)`.
2. Đổi `h` thành chỉ số trong khoảng `[0, m)`: `index = h mod m` (Java dùng một cách tương đương nhưng nhanh hơn, xem mục 7).
3. Cất vào bucket `index`.

Tìm và xóa cũng làm đúng hai bước 1–2 để biết phải nhìn vào bucket nào.

**Hash map** là hash table lưu cặp khóa–giá trị. **Hash set** là hash table chỉ lưu khóa (để trả lời "có hay không").

**Hàm băm tốt** phải thỏa ba điều:

| Yêu cầu | Nghĩa là | Vi phạm thì sao |
|---|---|---|
| **Tất định** | Cùng một khóa, gọi bao nhiêu lần cũng ra cùng một số (trong một lần chạy chương trình) | Cất ở ngăn này, tìm ở ngăn khác |
| **Nhất quán với `equals`** | Hai khóa bằng nhau thì hash code bằng nhau | Tìm bằng một khóa "bằng" nhưng đi nhầm ngăn (mục 8) |
| **Rải đều** | Các khóa khác nhau nên rơi vào các ngăn khác nhau càng nhiều càng tốt | Dồn vào vài ngăn, tra cứu thành O(n) |

Hai yêu cầu đầu là để **đúng**. Yêu cầu thứ ba là để **nhanh**.

**Va chạm (collision):** hai khóa **khác nhau** rơi vào **cùng một bucket**. Va chạm là **không tránh được**: có vô số chuỗi nhưng chỉ có 2³² giá trị `int`, và bảng chỉ có m ngăn. Ta không cố loại bỏ va chạm, mà xử lý nó cho khéo (mục 5).

**Load factor (hệ số tải):** α = n / m, tức số phần tử chia số ngăn. α càng lớn, mỗi ngăn trung bình càng đông, tìm càng chậm.

### 3.1. `String.hashCode()` tính thế nào?

Java **đặc tả** công thức này trong Javadoc của `String.hashCode`, nên bạn tính tay được:

```
s[0]·31^(n−1) + s[1]·31^(n−2) + … + s[n−1]
```

trong đó `s[i]` là mã của ký tự thứ i, phép tính tràn số theo kiểu `int`.

Ví dụ với `"E1"`: `'E'` = 69, `'1'` = 49.

```
"E1"  = 69·31 + 49                  = 2.139 + 49           = 2.188
"E11" = 69·31² + 49·31 + 49         = 66.309 + 1.519 + 49  = 67.877
"Aa"  = 65·31 + 97                  = 2.112
"BB"  = 66·31 + 66                  = 2.112   ← va chạm ngay cả ở mức hash code!
```

Vì sao lại là 31? Nó là số nguyên tố lẻ, và `31 · x` tính nhanh bằng `(x << 5) − x`. Lý do sâu hơn không quan trọng với bạn lúc này. Điều quan trọng là **cùng chuỗi thì luôn ra cùng số**, và `String` **cache** hash code bên trong (tính một lần, lần sau dùng lại), nên `String` là loại khóa rất rẻ.

> ⚠️ Hash code của `record` (ví dụ `EventId`) cũng tự sinh, nhưng Javadoc của `Record.hashCode` ghi rõ **thuật toán cụ thể không được đặc tả và có thể đổi**. Đừng viết code hay test dựa vào giá trị cụ thể của nó. Trong bài này ta tính tay với chính chuỗi `"E1"`, `"E2"`... cho dễ.

---

## 4. Đặt vào ngăn từng bước

Ta mô phỏng đúng những gì `HashMap<String, Event>` làm khi thêm các mã sự kiện `"E1"`, `"E2"`, ..., `"E13"`. Bảng mặc định có **16 ngăn**. Tạm chấp nhận công thức chỉ số sau (mục 7 giải thích vì sao):

```
h     = key.hashCode()
hash  = h ^ (h >>> 16)        // trộn 16 bit cao xuống 16 bit thấp
index = hash & 15             // lấy 4 bit thấp nhất, tương đương hash mod 16
```

### 4.1. Tính chỉ số cho từng khóa

| Khóa | `hashCode()` | Hệ 16 | Sau khi trộn | Chỉ số (bảng 16) |
|---|---|---|---|---|
| `"E1"` | 2.188 | `0x0088C` | `0x0088C` | **12** |
| `"E2"` | 2.189 | `0x0088D` | `0x0088D` | 13 |
| `"E3"` | 2.190 | `0x0088E` | `0x0088E` | 14 |
| `"E4"` | 2.191 | `0x0088F` | `0x0088F` | 15 |
| `"E5"` | 2.192 | `0x00890` | `0x00890` | 0 |
| `"E6"` … `"E8"` | 2.193 … 2.195 | | | 1 … 3 |
| `"E9"` | 2.196 | `0x00894` | `0x00894` | **4** |
| `"E10"` | 67.876 | `0x10924` | `0x10925` | 5 |
| `"E11"` | 67.877 | `0x10925` | `0x10924` | **4** ← va chạm với E9 |
| `"E12"` | 67.878 | `0x10926` | `0x10927` | 7 |
| `"E13"` | 67.879 | `0x10927` | `0x10926` | 6 |

Cách đọc một dòng, lấy `"E1"`: 2.188 ở hệ 2 là `1000 1000 1100`. `h >>> 16` bằng 0 vì số này nhỏ hơn 2¹⁶, nên trộn không đổi gì. Bốn bit thấp nhất là `1100` = **12**. Kiểm tra bằng phép chia: 2.188 = 136 × 16 + 12. Khớp.

Với `"E11"`: 67.877 = `1 0000 1001 0010 0101` (hệ 2). `h >>> 16` = 1. XOR với 1 làm bit thấp nhất lật từ 1 thành 0, được `...0010 0100`. Bốn bit thấp là `0100` = **4**.

### 4.2. Trạng thái bảng sau mỗi nhóm thao tác

```
Sau put E1..E4:
  ngăn:  0    1    2    3    4    5    6    7   ...  12   13   14   15
         ·    ·    ·    ·    ·    ·    ·    ·        E1   E2   E3   E4

Sau put E5..E9:
         E5   E6   E7   E8   E9   ·    ·    ·        E1   E2   E3   E4

Sau put E10:
         E5   E6   E7   E8   E9   E10  ·    ·        E1   E2   E3   E4

Sau put E11 (chỉ số 4, ngăn 4 đã có E9 → nối vào cuối danh sách của ngăn 4):
         E5   E6   E7   E8   E9   E10  ·    ·        E1   E2   E3   E4
                             │
                             ▼
                             E11

Sau put E12 (chỉ số 7):
         E5   E6   E7   E8   E9   E10  ·    E12      E1   E2   E3   E4
                             │
                             ▼
                             E11
```

Lúc này có 12 phần tử trong 16 ngăn. Ngăn 4 có danh sách 2 phần tử, ngăn 6 và các ngăn 8 đến 11 trống. Đó là hình ảnh bình thường của một hash table: **vài ngăn trống, vài ngăn có hơn một phần tử**.

Thêm `"E13"` sẽ làm bảng nở to. Ta để dành cho mục 6.

### 4.3. Tìm `"E11"` diễn ra thế nào?

```
get("E11"):
  1. Tính hash: 67.877 → trộn → 0x10924, chỉ số 4.
  2. Đến ngăn 4. Nút đầu tiên là E9.
     So hash đã lưu trong nút: 0x00894 ≠ 0x10924 → bỏ qua, KHÔNG cần gọi equals.
  3. Nút tiếp theo là E11.
     So hash: 0x10924 = 0x10924 → bằng. Gọi "E11".equals("E11") → true.
  4. Trả về giá trị của E11.
```

Chi tiết nhỏ mà quan trọng: mỗi nút trong `HashMap` **lưu sẵn hash** của khóa. So hai số `int` rẻ hơn nhiều so với gọi `equals` (với chuỗi dài, `equals` phải so từng ký tự). Chỉ khi hash bằng nhau thì mới gọi `equals`.

Tìm một khóa **không có**, ví dụ `"E99"`, cũng chỉ cần tính chỉ số rồi duyệt đúng một ngăn. Không bao giờ phải nhìn 15 ngăn kia.

> ✅ **Tự kiểm tra 4:** (a) Vì sao `"Aa"` và `"BB"` chắc chắn rơi vào cùng một ngăn, dù bảng to cỡ nào? (b) Bỏ cả hai vào một `HashSet`, set có 1 hay 2 phần tử?
> <details><summary>Đáp án</summary>(a) Hai chuỗi có cùng hash code 2.112. Chỉ số chỉ phụ thuộc vào hash code (và kích thước bảng), nên chúng luôn chung ngăn. (b) Hai phần tử. Cùng ngăn, cùng hash, nhưng <code>"Aa".equals("BB")</code> là <code>false</code>, nên chúng là hai khóa khác nhau nằm chung một danh sách. Va chạm chỉ làm chậm, không làm mất dữ liệu (đã chạy thử: <code>size()</code> bằng 2).</details>

---

## 5. Va chạm: hai cách xử lý

Va chạm là chắc chắn có. Câu hỏi là: **khi ngăn đã có người, phần tử mới đi đâu?** Có hai trường phái.

Để so sánh công bằng, dùng cùng một ví dụ: bảng **8 ngăn**, khóa là số nguyên, `index = key mod 8`. Thêm lần lượt **12, 20, 5, 28**:

```
12 mod 8 = 4
20 mod 8 = 4   ← va chạm với 12
 5 mod 8 = 5
28 mod 8 = 4   ← va chạm với 12 và 20
```

### 5.1. Chaining (nối chuỗi): mỗi ngăn là một danh sách

Mỗi ngăn chứa một danh sách liên kết. Va chạm thì **nối thêm vào danh sách** của ngăn đó.

```
ngăn: 0   1   2   3   4            5    6   7
      ·   ·   ·   ·   12→20→28     5    ·   ·
```

- **Tìm 28:** đến ngăn 4, duyệt 12 (không phải), 20 (không phải), 28 (đúng). 3 lần so.
- **Xóa 20:** đến ngăn 4, gỡ 20 khỏi danh sách: `12→28`. Đơn giản, không ảnh hưởng ai khác.
- Load factor **có thể vượt 1** (nhiều phần tử hơn số ngăn), chỉ là danh sách dài hơn.

`java.util.HashMap` dùng cách này (cộng thêm việc đổi danh sách dài thành cây, mục 7.4).

### 5.2. Open addressing (địa chỉ mở): ngăn bận thì đi tìm ngăn trống khác

Mỗi ngăn chỉ chứa **một** phần tử. Ngăn bận thì **dò** sang ngăn khác theo một quy tắc cố định. Quy tắc đơn giản nhất là **linear probing** (dò tuyến tính): thử ngăn kế tiếp, rồi kế tiếp nữa (quay vòng về 0 khi hết bảng).

```
put 12: ngăn 4 trống                      → đặt ở 4
put 20: ngăn 4 bận → thử 5, trống         → đặt ở 5
put  5: ngăn 5 bận (bởi 20!) → thử 6      → đặt ở 6
put 28: 4 bận → 5 bận → 6 bận → 7 trống   → đặt ở 7

ngăn: 0   1   2   3   4    5    6    7
      ·   ·   ·   ·   12   20   5    28
```

Để ý số 5: nó **không hề va chạm** với ai ở mức hash (5 mod 8 = 5), nhưng vẫn bị đẩy đi vì 20 đã chiếm chỗ của nó. Các phần tử dồn thành **cụm** (cluster), và cụm càng to thì càng dễ to thêm. Đó là nhược điểm lớn của linear probing.

**Tìm 28:** bắt đầu từ ngăn 4, dò 4 (12), 5 (20), 6 (5), 7 (28, đúng). Quy tắc dừng: gặp đúng khóa thì thấy, **gặp ngăn trống thì kết luận không có**.

**Xóa là chỗ khó.** Xóa 20 bằng cách để trống ngăn 5:

```
ngăn: 0   1   2   3   4    5    6    7
      ·   ·   ·   ·   12   ·    5    28

Tìm 28: bắt đầu ở 4 (12, không phải) → ngăn 5 TRỐNG → dừng, "không có 28"   ✗ SAI!
```

Ngăn trống ở giữa làm **đứt chuỗi dò**. Cách sửa phổ biến là không để trống mà đặt một **bia mộ** (tombstone): dấu hiệu "từng có người ở đây, cứ dò tiếp".

```
ngăn: 0   1   2   3   4    5    6    7
      ·   ·   ·   ·   12   ✝    5    28

Tìm 28: 4 (12) → 5 (✝, dò tiếp) → 6 (5) → 7 (28) ✓
put mới có thể tái sử dụng ngăn ✝.
```

Bia mộ tích tụ dần làm chuỗi dò dài ra, nên bảng open addressing thỉnh thoảng phải dựng lại toàn bộ để dọn.

### 5.3. So sánh

| | Chaining | Open addressing (linear probing) |
|---|---|---|
| Mỗi ngăn chứa | Danh sách (hoặc cây) | Đúng 1 phần tử |
| Load factor tối đa | Có thể > 1 | Phải < 1; thường giữ khá thấp vì gần đầy thì chuỗi dò rất dài |
| Xóa | Dễ: gỡ khỏi danh sách | Khó: cần bia mộ hoặc dời phần tử |
| Bộ nhớ | Mỗi phần tử thêm một nút có con trỏ | Chỉ một mảng, không có nút |
| Cache CPU | Kém hơn: nút nằm rải rác trong bộ nhớ | Tốt: dò các ô liền nhau |
| Hash tệ thì sao | Một ngăn dài ra | Cả vùng bảng thành một cụm khổng lồ |
| Ví dụ | `java.util.HashMap`, `HashSet`, `ConcurrentHashMap` | `java.util.IdentityHashMap`, `dict` của Python |

Không có cách nào thắng tuyệt đối. Chaining chịu được hàm băm kém tốt hơn (điều quan trọng khi người dùng tự viết `hashCode`) và xóa đơn giản; đó là lựa chọn của `HashMap`.

> ✅ **Tự kiểm tra 5:** Với bảng open addressing ở trên (đã có bia mộ ở ngăn 5), thêm khóa 13 (13 mod 8 = 5). Nó được đặt ở đâu? Có nguy cơ gì nếu cài đặt dừng ngay ở ngăn ✝ đầu tiên mà không kiểm tra 13 đã có ở phía sau chưa?
> <details><summary>Đáp án</summary>Đặt vào ngăn 5 (tái sử dụng bia mộ). Nguy cơ: nếu khóa 13 đã tồn tại ở đâu đó phía sau trong chuỗi dò, việc đặt ngay ở ngăn ✝ sẽ tạo ra <b>hai bản</b> của cùng một khóa. Cài đặt đúng phải dò tiếp tới ngăn trống thật để chắc khóa chưa tồn tại, rồi mới quay lại dùng ngăn ✝ đầu tiên đã gặp.</details>

---

## 6. Load factor và resize: khi quầy quá đông

### 6.1. Vì sao phải nở to?

Với chaining, độ dài trung bình của một ngăn bằng load factor α = n/m. Nếu số ngăn m giữ nguyên mà n tăng mãi, α tăng mãi, mỗi lần tìm tốn O(n/m), tức **O(n)**. Muốn giữ O(1), m phải tăng theo n.

`HashMap` dùng **load factor mặc định 0,75**: khi số phần tử **vượt quá** 0,75 × số ngăn thì **gấp đôi** số ngăn. Ngưỡng đó lưu trong biến `threshold`.

| Số ngăn | Ngưỡng (`threshold` = 0,75 × số ngăn) | Resize khi thêm phần tử thứ |
|---|---|---|
| 16 (mặc định) | 12 | 13 |
| 32 | 24 | 25 |
| 64 | 48 | 49 |

(Đã kiểm tra trên JDK 21: sau `put` thứ 12 bảng vẫn 16 ngăn, sau `put` thứ 13 bảng thành 32 ngăn, `threshold` thành 24.)

### 6.2. Mô phỏng: thêm `"E13"`

Bảng ở cuối mục 4.2 đang có 12 phần tử, đúng bằng ngưỡng. Thêm `"E13"`:

```
1. Đặt E13 vào ngăn 6 (chỉ số tính ở mục 4.1). size = 13.
2. 13 > threshold 12 → resize: tạo bảng mới 32 ngăn, threshold mới = 24.
3. Chuyển từng phần tử sang bảng mới. Chỉ số mới = hash & 31 (5 bit thấp thay vì 4).
```

Bước 3 có một mẹo rất đẹp. Khi số ngăn gấp đôi từ 16 lên 32, chỉ số mới chỉ phụ thuộc thêm **đúng một bit**: bit có giá trị 16 trong hash.

- Bit đó bằng 0: phần tử **ở nguyên chỉ số cũ** (gọi là nửa "lo").
- Bit đó bằng 1: phần tử **chuyển sang chỉ số cũ + 16** (nửa "hi").

Không cần tính lại từ đầu, chỉ cần nhìn một bit:

| Khóa | Hash (sau trộn) | Bit 16 | Chỉ số cũ (16 ngăn) | Chỉ số mới (32 ngăn) |
|---|---|---|---|---|
| E1 … E4 | `0x0088C` … `0x0088F` | 0 | 12 … 15 | 12 … 15 (ở nguyên) |
| E5 … E8 | `0x00890` … `0x00893` | 1 | 0 … 3 | **16 … 19** |
| E9 | `0x00894` | 1 | 4 | **20** |
| E10 | `0x10925` | 0 | 5 | 5 |
| E11 | `0x10924` | 0 | 4 | 4 |
| E12 | `0x10927` | 0 | 7 | 7 |
| E13 | `0x10926` | 0 | 6 | 6 |

```
Bảng 32 ngăn sau resize:
  ngăn:  4    5    6    7   ...  12   13   14   15   16   17   18   19   20
         E11  E10  E13  E12      E1   E2   E3   E4   E5   E6   E7   E8   E9
```

Va chạm E9–E11 ở ngăn 4 đã **tự tách ra**: E9 sang ngăn 20, E11 ở lại ngăn 4. Đó chính là mục đích của resize: bảng rộng hơn thì các khóa có thêm chỗ để tản ra.

Kết quả trên **khớp với `HashMap` thật**: mình đã kiểm tra bằng cách đọc mảng `table` bên trong `HashMap` qua reflection (JDK 21). Bạn sẽ tự tái hiện kết quả này ở Bài 2, mục 11.

### 6.3. Hệ quả 1: thứ tự duyệt `HashMap` không phải thứ tự thêm vào

`HashMap` duyệt theo **thứ tự ngăn** (0, 1, 2, …), trong mỗi ngăn thì theo thứ tự danh sách. Với 13 khóa trên, in `map.keySet()` ra (đã chạy thử):

```
[E11, E10, E13, E12, E1, E2, E3, E4, E5, E6, E7, E8, E9]
```

Hoàn toàn không giống thứ tự thêm vào (E1, E2, ..., E13). Và trước khi resize (12 phần tử), thứ tự lại khác: E5 đứng đầu. Nghĩa là **chỉ cần thêm một phần tử, thứ tự duyệt của mọi phần tử khác có thể đổi**. Test nào dựa vào thứ tự duyệt `HashMap` là test "lúc xanh lúc đỏ".

### 6.4. Hệ quả 2: chi phí resize và phân tích khấu hao

Một lần resize chép toàn bộ phần tử đang có: **O(n)**. Nghe đắt, nhưng nó hiếm. Đếm tổng số lần chép khi thêm n phần tử vào bảng bắt đầu từ 16 ngăn:

```
resize ở phần tử 13 (chép 13), 25 (chép 25), 49 (chép 49), …
mỗi lần sau chép gấp đôi lần trước, lần cuối chép không quá n
tổng ≤ n + n/2 + n/4 + …  <  2n
```

Chưa tới 2n lần chép cho n lần thêm, nên **tính trung bình mỗi lần `put` chỉ tốn O(1)**. Đây là phân tích **khấu hao** (amortized), giống `ArrayList` ở [G0.05](05-mang-danh-sach.md).

Nhưng "trung bình" không có nghĩa là "lần nào cũng nhanh". Đúng lần thứ 13, 25, 49... sẽ chậm hơn hẳn. Với ứng dụng cần độ trễ đều, người ta **cấp sẵn sức chứa** để tránh resize giữa chừng.

### 6.5. Cấp sẵn sức chứa: một cái bẫy nhỏ

```java
new HashMap<>(100);          // bảng 128 ngăn, threshold 96
HashMap.newHashMap(100);     // (Java 19+) bảng 256 ngăn, threshold 192
```

Tham số của constructor là **số ngăn mong muốn**, được làm tròn lên lũy thừa của 2 gần nhất (100 → 128). Với 128 ngăn, ngưỡng là 96, nên thêm phần tử thứ 97 **vẫn resize**. Nếu ý bạn là "chứa được 100 phần tử mà không resize" thì dùng `HashMap.newHashMap(100)` (có từ Java 19): nó tự tính 100 / 0,75 ≈ 134 rồi làm tròn lên 256. Hai kết quả trên đã chạy thử trên JDK 21.

### 6.6. Vì sao lại là 0,75?

Đây là thỏa hiệp giữa **thời gian** và **bộ nhớ**:

- Load factor thấp (0,5): ít va chạm, nhưng một nửa số ngăn bỏ trống, tốn bộ nhớ.
- Load factor cao (1,0 trở lên): tiết kiệm bộ nhớ, nhưng danh sách dài hơn, tìm chậm hơn.

Ghi chú trong mã nguồn `HashMap` giải thích thêm: với hàm băm ngẫu nhiên tốt và ngưỡng 0,75, số phần tử trong một ngăn xấp xỉ theo **phân phối Poisson** với tham số khoảng 0,5. Mình tự tính lại xác suất theo công thức Poisson `e^(−0,5) · 0,5ᵏ / k!`:

| Số phần tử trong một ngăn | 0 | 1 | 2 | 3 | 4 | … | 8 |
|---|---|---|---|---|---|---|---|
| Xác suất | 60,7% | 30,3% | 7,6% | 1,3% | 0,16% | … | 0,000006% |

Nghĩa là gần 99% ngăn có tối đa 2 phần tử. Một ngăn có 8 phần tử gần như không bao giờ xảy ra **nếu hàm băm tốt**. Con số 8 này sẽ quay lại ở mục 7.4.

---

## 7. Bên trong `java.util.HashMap` (OpenJDK)

Mở mã nguồn `HashMap` (Ctrl+Click trong IDE, xem [G1.07](../gd1-cong-cu/07-ide-debugger.md)). Phần cốt lõi ngắn hơn bạn nghĩ.

### 7.1. Cấu trúc dữ liệu

```
HashMap
├── Node<K,V>[] table      mảng các ngăn; null cho tới lần put đầu tiên
├── int size               số cặp khóa–giá trị
├── int threshold          ngưỡng resize = capacity × loadFactor
└── float loadFactor       mặc định 0,75

Node<K,V>
├── final int hash         hash ĐÃ TRỘN của khóa, lưu sẵn (mục 4.3)
├── final K key
├── V value
└── Node<K,V> next         phần tử kế tiếp trong cùng ngăn
```

Để ý: `table` được **tạo lười**. `new HashMap<>()` chưa cấp mảng nào; lần `put` đầu tiên mới tạo bảng 16 ngăn (đã kiểm tra: trước `put` đầu tiên, `table` là `null`). Hàng nghìn map rỗng không tốn bộ nhớ cho bảng.

### 7.2. Các hằng số (đọc trực tiếp từ JDK 21 bằng reflection)

| Hằng số | Giá trị | Ý nghĩa |
|---|---|---|
| `DEFAULT_INITIAL_CAPACITY` | 16 | Số ngăn mặc định |
| `DEFAULT_LOAD_FACTOR` | 0,75 | Load factor mặc định |
| `MAXIMUM_CAPACITY` | 2³⁰ = 1.073.741.824 | Số ngăn tối đa |
| `TREEIFY_THRESHOLD` | 8 | Ngưỡng độ dài danh sách để cân nhắc đổi thành cây |
| `UNTREEIFY_THRESHOLD` | 6 | Khi resize tách một ngăn cây, phần nào còn ≤ 6 nút thì đổi lại thành danh sách |
| `MIN_TREEIFY_CAPACITY` | 64 | Bảng nhỏ hơn 64 ngăn thì resize thay vì đổi thành cây |

### 7.3. Bảng luôn có kích thước lũy thừa của 2, và vì sao cần trộn bit

Số ngăn luôn là 16, 32, 64, ... Lợi ích: phép `hash mod n` (chậm, vì phép chia tốn nhiều chu kỳ CPU) được thay bằng phép `hash & (n − 1)` (rất nhanh). Với n = 16, `n − 1` = 15 = `1111` ở hệ 2, nên `& 15` chính là "lấy 4 bit thấp nhất". Với số không âm, kết quả trùng với `mod 16`. Với hash âm, `&` vẫn cho chỉ số trong [0, 15], còn toán tử `%` của Java sẽ ra số âm; thêm một lý do để dùng `&`.

Nhưng cách này có một điểm yếu: **chỉ vài bit thấp được dùng**. Hai khóa có hash chỉ khác nhau ở các bit cao sẽ luôn chung ngăn. Ví dụ với khóa `Integer` (hash code của `Integer` chính là giá trị của nó):

| Khóa | Hệ 16 | 4 bit thấp (không trộn) | Sau `h ^ (h >>> 16)`, 4 bit thấp |
|---|---|---|---|
| 65.536 | `0x00010000` | 0 | 1 |
| 131.072 | `0x00020000` | 0 | 2 |
| 196.608 | `0x00030000` | 0 | 3 |
| 262.144 | `0x00040000` | 0 | 4 |

Không trộn: bốn khóa dồn hết vào ngăn 0. Có trộn: chúng tản ra 4 ngăn khác nhau (mình đã kiểm tra trên `HashMap` thật: chúng nằm ở ngăn 1, 2, 3, 4). Phép trộn `h ^ (h >>> 16)` kéo 16 bit cao xuống "góp ý" vào 16 bit thấp, chỉ tốn một phép dịch và một phép XOR.

### 7.4. Treeify: khi một ngăn quá dài thì đổi thành cây đỏ–đen

Mục 6.6 nói một ngăn dài 8 gần như không xảy ra **nếu hàm băm tốt**. Nhưng hàm băm có thể tệ (do người dùng tự viết `hashCode` kém), hoặc bị **tấn công cố ý**: kẻ xấu gửi hàng nghìn khóa được chọn sẵn để có cùng hash code (như `"Aa"`/`"BB"` ở trên; ghép chúng lại được vô số chuỗi va chạm: `"AaAa"`, `"AaBB"`, `"BBAa"`, `"BBBB"` đều cùng hash). Cuối năm 2011 đã có công bố tấn công kiểu này (thường gọi là *hash flooding*) vào web framework của nhiều ngôn ngữ: một request chứa rất nhiều tham số có tên va chạm đủ làm máy chủ bận CPU rất lâu.

Từ Java 8 (JEP 180), `HashMap` phòng thủ bằng cách: **khi một ngăn quá dài, đổi danh sách của ngăn đó thành cây đỏ–đen** (cây nhị phân tìm kiếm tự cân bằng, xem [G0.08](08-cay-bst.md)). Tìm trong ngăn đó giảm từ O(k) xuống O(log k).

Quy tắc chính xác, mình đã quan sát bằng thí nghiệm (16 chuỗi cùng hash code ghép từ `"Aa"` và `"BB"`, đọc kiểu nút trong bảng bằng reflection, JDK 21):

```
Bảng tạo bằng new HashMap<>(64), thêm lần lượt các khóa cùng hash:
  put #1 … #8   → ngăn là danh sách (HashMap$Node)
  put #9        → ngăn đã có 8 nút, thêm nút thứ 9 → đổi thành cây (HashMap$TreeNode)

Bảng mặc định new HashMap<>() (16 ngăn), cùng các khóa đó:
  put #1 … #8   → danh sách, bảng 16 ngăn
  put #9        → muốn đổi thành cây, nhưng bảng < 64 ngăn → RESIZE lên 32 thay vì đổi cây
  put #10       → lại resize lên 64
  put #11       → bảng đã đủ 64 → đổi thành cây
```

Lý do của `MIN_TREEIFY_CAPACITY`: khi bảng còn nhỏ, ngăn dài thường chỉ vì **bảng chật**, resize là đủ. Chỉ khi bảng đã to mà một ngăn vẫn dài thì mới chắc là hash code thật sự trùng nhau, lúc đó cây mới đáng giá. (Trong thí nghiệm này mọi khóa cùng hash nên resize không tách được chúng; với dữ liệu bình thường thì resize thường giải quyết xong.)

Hai chi tiết nên biết thêm:

- Nút cây (`TreeNode`) to gấp đôi nút thường, nên JDK chỉ dùng cây khi thật cần. Khi bảng resize, nửa nào của ngăn cây còn ≤ 6 nút thì đổi lại thành danh sách. Khi **xóa** bớt phần tử, JDK không đếm đúng 6 mà kiểm tra "cây đã quá nhỏ" theo hình dạng của cây; trong thí nghiệm của mình, ngăn đổi lại thành danh sách khi còn 3 phần tử.
- Cây sắp xếp các nút theo hash, và nếu các khóa cùng hash **cùng implement `Comparable`** (như `String`) thì dùng `compareTo` để phân biệt, cho tìm kiếm O(log k). Nếu khóa không so sánh được, JDK vẫn dựng cây nhưng khi tìm có thể phải dò cả hai nhánh. Đây là một lý do nhỏ để khóa implement `Comparable` khi hợp lý (`SeatCode` đã làm).

### 7.5. `put` đi qua những bước nào?

Mã giả rút gọn của `putVal` (không phải code Java chạy được):

```
put(key, value):
  hash = spread(key.hashCode())             // h ^ (h >>> 16); khóa null có hash 0
  if table == null: table = resize()        // tạo lười 16 ngăn
  i = hash & (table.length − 1)
  if table[i] == null:
      table[i] = new Node(hash, key, value)
  else if table[i] là TreeNode:
      chèn vào cây
  else:
      duyệt danh sách:
        gặp nút có (nút.hash == hash && nút.key.equals(key)) → THAY value, trả value cũ, KẾT THÚC
      không gặp → nối nút mới vào CUỐI danh sách
      danh sách đã có 8 nút trước khi nối → treeifyBin (hoặc resize nếu bảng < 64)
  if ++size > threshold: resize()
  return null
```

Ba điều rút ra:

1. Khóa trùng thì `put` **thay giá trị**, không thêm bản thứ hai. Giá trị cũ được trả về, nên `put` trả `null` nghĩa là "trước đó chưa có" (hoặc trước đó có nhưng giá trị là `null`).
2. `HashMap` cho phép **một khóa `null`** (hash bằng 0, nằm ở ngăn 0, đã kiểm tra). `TreeMap`, `ConcurrentHashMap` và `Map.of` thì không.
3. Phần tử mới được nối vào **cuối** danh sách, và khi resize, thứ tự tương đối trong mỗi nửa lo/hi được giữ nguyên.

### 7.6. Bảng độ phức tạp

| Thao tác | Trung bình | Tệ nhất (Java 8+) | Ghi chú |
|---|---|---|---|
| `get`, `containsKey` | **O(1)** | O(log n) nếu khóa `Comparable`, có thể O(n) nếu không | Tệ nhất khi mọi khóa cùng hash |
| `put`, `remove` | **O(1)** khấu hao | như trên, cộng O(n) cho lần resize | |
| `containsValue` | O(n) | O(n) | Phải duyệt mọi phần tử, vì giá trị không được băm |
| Duyệt toàn bộ | O(n + m) | | m = số ngăn: duyệt cả ngăn trống |
| Bộ nhớ | O(n + m) | | Mỗi cặp một `Node` |

Dòng "duyệt toàn bộ" có một bẫy thú vị: `HashMap` **không bao giờ tự co lại**. Một map từng chứa 1 triệu phần tử rồi bị `remove` gần hết vẫn giữ bảng hơn 1 triệu ngăn, và duyệt nó vẫn phải đi qua từng ngăn trống.

---

## 8. Hợp đồng `equals`/`hashCode`

### 8.1. Hợp đồng

Javadoc của `Object` đặt ra các luật. Phần liên quan trực tiếp tới hash map:

1. **Bằng nhau thì hash bằng nhau:** `a.equals(b)` → `a.hashCode() == b.hashCode()`. Đây là luật **bắt buộc**.
2. **Hash bằng nhau chưa chắc bằng nhau:** `"Aa"` và `"BB"` là ví dụ. Được phép, chỉ làm chậm.
3. **Nhất quán theo thời gian:** nếu các trường dùng trong `equals` không đổi, `hashCode` phải trả cùng giá trị mỗi lần gọi.
4. `equals` phải **phản xạ** (`a.equals(a)`), **đối xứng**, **bắc cầu**, và `a.equals(null)` là `false`.

Nhìn lại mục 4.3 để thấy vì sao luật 1 là sống còn: `HashMap` **dùng hash để chọn ngăn trước**, rồi mới dùng `equals` bên trong ngăn đó. Nếu hai đối tượng "bằng nhau" mà hash khác nhau, map đi tìm ở **ngăn khác**, hoặc thấy hash khác nên bỏ qua mà không gọi `equals`. `equals` không bao giờ có cơ hội nói "bằng".

### 8.2. Lỗi 1: ghi đè `equals` mà quên `hashCode`

```java
static final class BadCode {
  final String v;

  BadCode(String v) {
    this.v = v;
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof BadCode b && b.v.equals(v);
  }
  // QUÊN hashCode → dùng hashCode của Object, gần như khác nhau với mỗi đối tượng
}

Set<BadCode> set = new HashSet<>();
set.add(new BadCode("A1"));
System.out.println(new BadCode("A1").equals(new BadCode("A1")));  // true
System.out.println(set.contains(new BadCode("A1")));              // false (!)
```

Đã chạy thử: dòng thứ nhất in `true`, dòng thứ hai in `false`. `equals` nói hai đối tượng bằng nhau, nhưng set vẫn trả lời "không có".

### 8.3. Lỗi 2: khóa bị sửa sau khi đã bỏ vào map

Đây là lỗi khó tìm nhất, vì **không có exception nào**, dữ liệu chỉ lặng lẽ "biến mất". Giả sử ai đó viết một lớp ghế có thể sửa được:

```java
static final class MutableSeat {
  char row;
  int number;
  // equals và hashCode viết ĐÚNG, theo cả row và number: Objects.hash(row, number)
}

Map<MutableSeat, String> holders = new HashMap<>();
MutableSeat s = new MutableSeat('A', 1);
holders.put(s, "u1");                    // cất ở ngăn tính từ hash(A1)

s.number = 2;                            // khách "đổi tên" sau khi gửi đồ

holders.get(new MutableSeat('A', 2));    // null: hash(A2) chỉ tới ngăn khác, ngăn đó trống
holders.get(new MutableSeat('A', 1));    // null: đúng ngăn, nhưng nút giờ là A2, equals(A1) sai
holders.containsKey(s);                  // false: chính đối tượng s cũng không tìm lại được!
holders.size();                          // 1: phần tử vẫn nằm đó, chiếm bộ nhớ
```

Tệ hơn nữa (cũng đã chạy thử):

```java
holders.put(new MutableSeat('A', 2), "u2");
System.out.println(holders);   // {A2=u1, A2=u2}   ← HAI khóa "bằng nhau" trong cùng một map!
```

Map giờ vi phạm chính định nghĩa của nó. Phần tử `A2=u1` sẽ nằm đó mãi, không ai lấy ra hay xóa được bằng khóa. Đây là một dạng **rò rỉ bộ nhớ**.

Nguyên nhân sâu xa: nút trong map đã **lưu sẵn hash cũ** (mục 7.1) và nằm ở **ngăn cũ**. Sửa khóa không làm map tự dời nút.

**Cách đúng:** khóa phải **bất biến**. Đó chính là lý do `SeatCode` là `record` với các trường `final`, và ID là value object ([G0.03](03-value-object-entity.md), class diagram mục 3.5).

### 8.4. `record` giải quyết gần hết, nhưng không phải tất cả

`record` tự sinh `equals` và `hashCode` theo **mọi thành phần**, nên lỗi 1 không thể xảy ra. Hai trường hợp `record` vẫn bẫy bạn (đã chạy thử cả hai):

```java
record Key(int[] codes) {}
new Key(new int[] {1}).equals(new Key(new int[] {1}));   // false!
```

Với thành phần là **mảng**, `equals` của record so **tham chiếu** của mảng chứ không so nội dung. Dùng `List<Integer>` thay cho mảng.

```java
record NameKey(List<String> parts) {}
List<String> parts = new ArrayList<>(List.of("rock"));
NameKey k = new NameKey(parts);
map.put(k, "v");
parts.add("night");        // record "bất biến" nhưng list bên trong thì không
map.get(k);                // null
```

Record chỉ bất biến **ở bề mặt**. Nếu thành phần là một đối tượng sửa được, lỗi 2 quay lại. Cách đúng: chép phòng thủ trong compact constructor, `parts = List.copyOf(parts);`.

### 8.5. Entity làm khóa thì sao?

`Seat` là entity, **cố ý không** ghi đè `equals`/`hashCode` (xem Javadoc của `Seat`). Nó dùng `equals` mặc định của `Object`: chỉ bằng chính nó. Dùng `Seat` làm khóa trong map vẫn chạy đúng, miễn là bạn tra bằng **chính đối tượng đó**. Nhưng thường bạn sẽ có mã chứ không có đối tượng trong tay, nên hãy dùng **ID hoặc mã** (`SeatCode`, `EventId`) làm khóa.

> ✅ **Tự kiểm tra 8:** Một bạn viết `hashCode()` luôn `return 42;` cho `EventId`. Chương trình có chạy **đúng** không? Có chạy **nhanh** không?
> <details><summary>Đáp án</summary>Đúng, vì luật 1 vẫn thỏa: hai ID bằng nhau thì cùng hash 42. Nhưng mọi khóa dồn vào một ngăn. Với n sự kiện, ngăn đó dài n: lúc đầu là danh sách, tra cứu O(n); khi bảng đã ≥ 64 ngăn, ngăn đổi thành cây. Nếu <code>EventId</code> không implement <code>Comparable</code> thì cây cũng không cứu được hoàn toàn (mục 7.4). Kết luận: hash code tệ không làm sai kết quả, chỉ biến O(1) thành O(n). Đó là lý do lỗi này rất khó phát hiện bằng unit test với dữ liệu nhỏ.</details>

---

## 9. `HashSet` chính là `HashMap`

Mở mã nguồn `HashSet`, bạn sẽ thấy:

```java
// trích đoạn OpenJDK, không phải code để chép
private transient HashMap<E, Object> map;
private static final Object PRESENT = new Object();

public boolean add(E e) {
  return map.put(e, PRESENT) == null;
}
```

Một `HashSet` là một `HashMap` mà **chỉ dùng phần khóa**. Mọi giá trị đều là cùng một đối tượng giả `PRESENT`. (Mình đã kiểm tra bằng reflection trên JDK 21: trường `map` của `HashSet` là một `java.util.HashMap`, và giá trị của mỗi khóa đúng là `PRESENT`.)

Hệ quả:

- Mọi điều ở mục 4 đến 8 (ngăn, va chạm, resize, hợp đồng `equals`/`hashCode`, khóa bất biến) **áp dụng nguyên vẹn** cho `HashSet`.
- `add` trả về `true` nếu phần tử **mới**, `false` nếu **đã có**. Đây là cách phát hiện trùng lặp trong một lần duyệt, O(1) mỗi phần tử:

```java
Set<String> seen = new HashSet<>();
seen.add("A1");   // true
seen.add("A2");   // true
seen.add("A1");   // false ← trùng
```

Tương tự: `LinkedHashSet` là `LinkedHashMap` chỉ dùng khóa, `TreeSet` là `TreeMap` chỉ dùng khóa.

---

## 10. Bộ công cụ Java

### 10.1. Chọn loại map nào?

| Class | Thứ tự duyệt | `get`/`put` | Khóa `null` | Dùng khi |
|---|---|---|---|---|
| `HashMap` | Không xác định, đổi khi resize | O(1) TB | 1 khóa | Mặc định |
| `LinkedHashMap` | Thứ tự thêm vào (hoặc thứ tự truy cập) | O(1) TB | 1 khóa | Cần thứ tự ổn định, làm LRU cache |
| `TreeMap` | Tăng dần theo khóa | O(log n) | Không (với thứ tự tự nhiên) | Cần thứ tự, `floor`/`ceiling`, truy vấn khoảng ([G0.08](08-cay-bst.md)) |
| `EnumMap` | Thứ tự khai báo enum | O(1), bên trong là một mảng | Không | Khóa là enum, ví dụ `SeatStatus` |
| `ConcurrentHashMap` | Không xác định | O(1) TB | Không | Nhiều thread dùng chung ([G0.15](15-concurrency.md)) |
| `Map.of(...)` | **Ngẫu nhiên theo mỗi lần chạy JVM** | O(1) TB | Không | Map nhỏ, bất biến |

Dòng cuối không phải nói đùa. Mình chạy cùng một chương trình hai lần, `Map.of("E1",1,…,"E5",5).keySet()` lần đầu in `[E1, E2, E3, E4, E5]`, lần sau in `[E1, E5, E4, E3, E2]`. JDK cố ý xáo thứ tự để code không lỡ phụ thuộc vào nó. `Map.of` còn ném `IllegalArgumentException` nếu khóa trùng và `NullPointerException` nếu có `null`.

**LRU cache trong vài dòng** với `LinkedHashMap` (tham số thứ ba `true` nghĩa là sắp theo thứ tự **truy cập**; LRU là "least recently used", bỏ phần tử lâu nhất chưa dùng):

```java
Map<String, String> lru = new LinkedHashMap<>(16, 0.75f, true) {
  @Override
  protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
    return size() > 3;   // giữ tối đa 3 phần tử
  }
};
lru.put("E1", "a");
lru.put("E2", "b");
lru.put("E3", "c");
lru.get("E1");           // E1 vừa được dùng → thành "mới nhất"
lru.put("E4", "d");      // vượt 3 → xóa phần tử lâu nhất chưa dùng, là E2
System.out.println(lru.keySet());   // [E3, E1, E4]
```

### 10.2. Các method nên thuộc

```java
map.getOrDefault(k, 0);                                    // không có thì trả 0
map.putIfAbsent(id, event);                                // chỉ thêm nếu chưa có; trả giá trị cũ
map.merge(row, 1, Integer::sum);                           // đếm: chưa có thì 1, có rồi thì cộng
map.computeIfAbsent(eventId, id -> new ArrayList<>()).add(booking);   // nhóm
map.keySet().removeIf(id -> shouldDrop(id));               // xóa trong khi duyệt, an toàn
```

Đếm số ghế theo trạng thái bằng `EnumMap`:

```java
Map<SeatStatus, Integer> counts = new EnumMap<>(SeatStatus.class);
for (Seat seat : seats) {
  counts.merge(seat.status(), 1, Integer::sum);
}
// ví dụ {AVAILABLE=180, HELD=12, BOOKED=8}, luôn theo thứ tự khai báo enum
```

### 10.3. Năm cái bẫy khi dùng

**Bẫy 1: sửa map trong lúc duyệt bằng for-each**

```java
for (String k : map.keySet()) {
  if (shouldDrop(k)) {
    map.remove(k);       // thường ném ConcurrentModificationException (đã chạy thử)
  }
}
```

`HashMap` đếm số lần bị sửa cấu trúc (`modCount`). Iterator thấy con số thay đổi thì ném lỗi, thay vì chạy tiếp trên một bảng có thể đã đổi hình dạng. Dùng `map.keySet().removeIf(...)` hoặc `iterator.remove()`.

**Bẫy 2: `get` trả `null` có hai nghĩa.** "Không có khóa" và "có khóa, giá trị là `null`" trông giống hệt nhau. Cách đơn giản nhất: **không bao giờ lưu giá trị `null`** vào map. Cần phân biệt thì dùng `containsKey`.

**Bẫy 3: dựa vào thứ tự duyệt `HashMap`** (mục 6.3). Cần thứ tự thì nói rõ bằng kiểu: `LinkedHashMap`, `TreeMap`, hoặc sắp xếp khi xuất ra.

**Bẫy 4: dùng `HashMap` chung giữa nhiều thread.** Hai thread cùng `put` có thể làm mất dữ liệu, `size` sai. Trên Java 7 trở về trước, hai thread cùng resize còn có thể làm danh sách trong ngăn thành **vòng lặp**, khiến `get` chạy mãi. Dùng `ConcurrentHashMap` hoặc khóa ([G0.15](15-concurrency.md)).

**Bẫy 5: khóa có `equals`/`hashCode` sai hoặc khóa sửa được** (mục 8).

---

## 11. Luyện tập

Viết vào một file nháp ngoài repo (ví dụ `HashPractice.java`), chạy bằng `java HashPractice.java`, không cần Maven.

### 11.1. Các bài

| Bài | Việc | Ôn lại mục | Tự kiểm tra bằng |
|---|---|---|---|
| 1 | **Trên giấy:** tính chỉ số trong bảng 16 ngăn và 32 ngăn cho `"E2"`, `"E10"`, `"A1"` | 3.1, 4.1, 6.2 | Đáp án ngay dưới bảng |
| 2 | **Code:** tự cài `SimpleHashMap<K, V>` kiểu chaining | 4, 6, 7 | Kết quả mong đợi bên dưới |
| 3 | **Trên giấy:** open addressing 8 ngăn, thêm 3, 11, 19, 4 rồi xóa 11, rồi tìm 19 và 4 | 5.2 | Đáp án trong phần lời giải |
| 4 | **Đọc code:** dự đoán kết quả in ra của đoạn code có khóa bị sửa | 8.3 | Chạy thử để đối chiếu |
| 5 | **Code:** `rowCounts(List<SeatCode> sold)` trả `Map<Character, Integer>` số ghế đã bán theo hàng, in theo thứ tự hàng | 10.2 | `A1, A2, B5, A7, C1, B2` → `{A=3, B=2, C=1}` |
| 6 | **Code:** *Two Sum* cho giá vé: tìm hai vé có tổng **đúng** bằng ngân sách, O(n) | 9 | Giá `[500000, 1200000, 800000, 300000]`, ngân sách `1100000` → chỉ số `[2, 3]` |

**Đáp án Bài 1 (che lại trước khi làm):**

<details>
<summary>Xem</summary>

| Khóa | `hashCode()` | Hash sau trộn | Bảng 16 | Bảng 32 |
|---|---|---|---|---|
| `"E2"` | 69·31 + 50 = 2.189 | `0x0088D` | 13 | 13 |
| `"E10"` | 69·961 + 49·31 + 48 = 67.876 | `0x10924 ^ 1` = `0x10925` | 5 | 5 |
| `"A1"` | 65·31 + 49 = 2.064 | `0x00810` | 0 | **16** (bit 16 bằng 1) |

</details>

**Khung cho Bài 2:**

```java
import java.util.*;

public class HashPractice {

  static final class SimpleHashMap<K, V> {
    private static final class Node<K, V> {
      final int hash;
      final K key;
      V value;
      Node<K, V> next;

      Node(int hash, K key, V value, Node<K, V> next) {
        this.hash = hash;
        this.key = key;
        this.value = value;
        this.next = next;
      }
    }

    private Node<K, V>[] table = newTable(16);
    private int size;

    @SuppressWarnings("unchecked")
    private static <K, V> Node<K, V>[] newTable(int n) {
      return (Node<K, V>[]) new Node[n];
    }

    static int spread(Object key) {
      int h = key.hashCode();
      return h ^ (h >>> 16);
    }

    int indexFor(int hash) {
      return hash & (table.length - 1);
    }

    int size() { return size; }

    int capacity() { return table.length; }

    V get(K key)          { /* Bài 2a */ return null; }
    V put(K key, V value) { /* Bài 2b: nối vào CUỐI ngăn; resize khi size > 0,75 × capacity */ return null; }
    V remove(K key)       { /* Bài 2c */ return null; }
    private void resize() { /* Bài 2d: gấp đôi, chuyển từng nút, giữ thứ tự trong ngăn */ }

    /** In các ngăn không rỗng, ví dụ "4:[E9, E11] 5:[E10]". */
    String dump() {
      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < table.length; i++) {
        if (table[i] == null) {
          continue;
        }
        sb.append(i).append(":[");
        for (Node<K, V> n = table[i]; n != null; n = n.next) {
          sb.append(n.key).append(n.next == null ? "" : ", ");
        }
        sb.append("] ");
      }
      return sb.toString().trim();
    }
  }

  public static void main(String[] args) {
    SimpleHashMap<String, Integer> m = new SimpleHashMap<>();
    for (int i = 1; i <= 12; i++) {
      m.put("E" + i, i);
    }
    System.out.println(m.capacity() + " " + m.dump());
    m.put("E13", 13);
    System.out.println(m.capacity() + " " + m.dump());
    System.out.println(m.get("E11") + " " + m.get("E99") + " " + m.put("E1", 100) + " " + m.get("E1") + " " + m.size());
    System.out.println(m.remove("E9") + " " + m.remove("E9") + " " + m.size());
  }
}
```

Kết quả mong đợi (khớp từng ngăn với `HashMap` thật ở mục 4 và 6):

```
16 0:[E5] 1:[E6] 2:[E7] 3:[E8] 4:[E9, E11] 5:[E10] 7:[E12] 12:[E1] 13:[E2] 14:[E3] 15:[E4]
32 4:[E11] 5:[E10] 6:[E13] 7:[E12] 12:[E1] 13:[E2] 14:[E3] 15:[E4] 16:[E5] 17:[E6] 18:[E7] 19:[E8] 20:[E9]
11 null 1 100 13
9 null 12
```

**Kiểm tra thêm (nên làm):** chạy 200.000 thao tác ngẫu nhiên (`put`/`get`/`remove` với khóa ngẫu nhiên trong 0..4999) đồng thời trên map của bạn và trên `java.util.HashMap`. Mọi giá trị trả về và `size()` phải trùng nhau. Đây là kỹ thuật "so với bản cài đặt đã biết là đúng", như ở bài [G0.09](09-heap.md).

**Bài 4: dự đoán trước khi chạy.**

```java
Map<MutableSeat, String> m = new HashMap<>();
MutableSeat s = new MutableSeat('B', 3);
m.put(s, "u1");
s.row = 'C';
System.out.println(m.get(s));
System.out.println(m.size());
m.put(s, "u2");
System.out.println(m.size());
```

(`MutableSeat` như mục 8.3, `hashCode` dùng `Objects.hash(row, number)`.)

### 11.2. Quy tắc tự học

- Mắc kẹt quá 20 phút thì mở **gợi ý**. Vẫn kẹt thì mới mở **lời giải**.
- Đã mở lời giải thì **xóa code, đợi 10 phút, rồi tự viết lại** từ đầu.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 2a:** tính `h = spread(key)`, đi danh sách ở `table[indexFor(h)]`, so `n.hash == h && n.key.equals(key)`.
- **Bài 2b:** đi danh sách giống `get`, giữ con trỏ `last`. Gặp khóa trùng thì thay `value` và trả giá trị cũ. Không gặp thì nối vào sau `last` (hoặc đặt vào `table[i]` nếu ngăn trống). Tăng `size` rồi mới kiểm tra ngưỡng.
- **Bài 2c:** cần con trỏ `prev` để gỡ nút. Trường hợp riêng: nút cần xóa là nút đầu ngăn.
- **Bài 2d:** nhớ lưu `next` **trước khi** gán `n.next = null`, nếu không bạn sẽ mất phần còn lại của danh sách. Dùng `n.hash` đã lưu, không gọi lại `hashCode()`.
- **Bài 5:** `TreeMap` + `merge`.

</details>

<details>
<summary>🔑 Lời giải Bài 2</summary>

```java
V get(K key) {
  int h = spread(key);
  for (Node<K, V> n = table[indexFor(h)]; n != null; n = n.next) {
    if (n.hash == h && n.key.equals(key)) {   // so int trước, equals sau
      return n.value;
    }
  }
  return null;
}

V put(K key, V value) {
  Objects.requireNonNull(key, "key");
  int h = spread(key);
  int i = indexFor(h);
  Node<K, V> last = null;
  for (Node<K, V> n = table[i]; n != null; n = n.next) {
    if (n.hash == h && n.key.equals(key)) {
      V old = n.value;
      n.value = value;                          // khóa trùng: thay giá trị
      return old;
    }
    last = n;
  }
  Node<K, V> fresh = new Node<>(h, key, value, null);
  if (last == null) {
    table[i] = fresh;
  } else {
    last.next = fresh;                          // nối vào cuối, như HashMap
  }
  if (++size > table.length * 3 / 4) {          // vượt ngưỡng 0,75
    resize();
  }
  return null;
}

V remove(K key) {
  int h = spread(key);
  int i = indexFor(h);
  Node<K, V> prev = null;
  for (Node<K, V> n = table[i]; n != null; prev = n, n = n.next) {
    if (n.hash == h && n.key.equals(key)) {
      if (prev == null) {
        table[i] = n.next;                      // xóa nút đầu ngăn
      } else {
        prev.next = n.next;
      }
      size--;
      return n.value;
    }
  }
  return null;
}

private void resize() {
  Node<K, V>[] old = table;
  table = newTable(old.length * 2);
  for (Node<K, V> head : old) {
    for (Node<K, V> n = head; n != null; ) {
      Node<K, V> next = n.next;                 // lưu trước khi cắt
      n.next = null;
      int i = indexFor(n.hash);                 // dùng hash đã lưu
      if (table[i] == null) {
        table[i] = n;
      } else {
        Node<K, V> t = table[i];
        while (t.next != null) {
          t = t.next;
        }
        t.next = n;                             // giữ thứ tự tương đối
      }
      n = next;
    }
  }
}
```

Lời giải này đã chạy với `main` ở trên (ra đúng kết quả mong đợi) và qua bài kiểm tra 200.000 thao tác ngẫu nhiên so với `HashMap`.

**Cải tiến bạn có thể tự làm:** `resize` ở trên phải đi tới cuối danh sách mỗi lần nối, nên tệ nhất là O(k²) cho một ngăn dài k. `HashMap` thật dùng mẹo lo/hi ở mục 6.2: duyệt mỗi ngăn cũ một lần, tách thành hai danh sách (giữ con trỏ đầu và đuôi của mỗi danh sách), rồi gắn vào ngăn `i` và `i + oldCap`. Thử viết lại theo cách đó.

</details>

<details>
<summary>🔑 Lời giải Bài 3–6</summary>

**Bài 3.** 3 mod 8 = 3, 11 mod 8 = 3, 19 mod 8 = 3, 4 mod 8 = 4.

```
put 3 : ngăn 3                         → [3]=3
put 11: 3 bận → 4                      → [4]=11
put 19: 3 bận → 4 bận → 5              → [5]=19
put 4 : 4 bận (bởi 11) → 5 bận → 6     → [6]=4

ngăn: 0  1  2  3  4   5   6   7
      ·  ·  ·  3  11  19  4   ·

xóa 11 → đặt bia mộ:
      ·  ·  ·  3  ✝   19  4   ·

tìm 19: 3 (3) → 4 (✝, dò tiếp) → 5 (19) ✓
tìm 4 : 4 (✝, dò tiếp) → 5 (19) → 6 (4) ✓
```

Nếu xóa 11 bằng cách để trống ngăn 4, **cả hai** lần tìm đều sai: tìm 19 dừng ở ngăn 4 trống, tìm 4 bắt đầu ngay ở ngăn 4 trống.

**Bài 4.** In ra `null`, `1`, `2` (đã chạy thử). Lần `get(s)` tính hash của `C3` và đi tới ngăn tương ứng; nút cũ được lưu với hash của `B3`, nên dù có rơi chung ngăn thì phép so hash cũng loại nó. `put(s, "u2")` cũng không tìm thấy nút cũ nên thêm nút mới: map có hai nút, cả hai đều trỏ tới **cùng một đối tượng** `s`.

**Bài 5.**

```java
static Map<Character, Integer> rowCounts(List<SeatCode> sold) {
  Map<Character, Integer> perRow = new TreeMap<>();   // TreeMap: in theo thứ tự hàng
  for (SeatCode code : sold) {
    perRow.merge(code.row(), 1, Integer::sum);
  }
  return perRow;
}
```

**Bài 6.** Ý tưởng: khi gặp giá `p`, câu hỏi là "đã từng gặp giá `budget − p` chưa?". Một `HashMap<giá, chỉ số>` trả lời câu đó trong O(1).

```java
static int[] twoSum(long[] prices, long budget) {
  Map<Long, Integer> seen = new HashMap<>();
  for (int i = 0; i < prices.length; i++) {
    Integer j = seen.get(budget - prices[i]);
    if (j != null) {
      return new int[] {j, i};
    }
    seen.put(prices[i], i);
  }
  return new int[0];
}
```

Vì sao phải `get` **trước** rồi mới `put`? Để một vé không tự ghép với chính nó (ví dụ ngân sách 1.000.000 và có một vé 500.000).

</details>

---

## 12. Áp dụng vào TicketHub: SEAT-01

Nhắc lại acceptance criteria của [SEAT-01](../../TicketHub-M0-Backlog.md#seat-01--tạo-sự-kiện--sơ-đồ-ghế--p0--3-sp):

- Sơ đồ ghế lưu bằng **mảng 2 chiều**, tra ghế theo mã trong O(1).
- Danh sách sự kiện lưu trong **hash map** `eventId → Event`.
- Validate: ngày trong tương lai, số hàng/cột trong giới hạn.

Phần này **không đưa code hoàn chỉnh ngay**. Mình đi qua các quyết định thiết kế, bạn tự code rồi đối chiếu với lời giải tham khảo ở cuối.

### 12.1. Quyết định 1: map nằm ở đâu?

Theo cấu trúc package trong backlog, use case ở tầng `application` chỉ biết một **port** (interface) `EventRepository` trong `application/port`. Map thật nằm trong `InMemoryEventRepository` ở tầng `infrastructure`.

```
application/port/EventRepository        (interface)
   save(Event), findById(EventId) → Optional<Event>, findAll() → List<Event>
        ▲
        │ implements
infrastructure/InMemoryEventRepository
   private final Map<EventId, Event> events = new HashMap<>();
```

Vì sao không để `Map<EventId, Event>` thẳng trong use case? Vì ở M3 kho sự kiện chuyển sang PostgreSQL. Khi đó chỉ cần viết thêm một class implement `EventRepository`, use case không phải sửa ([G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)).

### 12.2. Quyết định 2: khóa là gì?

| Phương án | Ưu | Nhược |
|---|---|---|
| `String` | Đơn giản | Truyền nhầm `holdId` vào chỗ `eventId` vẫn biên dịch được |
| `Event` làm khóa | Không có lý do gì | `Event` là entity, thay đổi liên tục; tra cứu thì bạn chỉ có mã trong tay |
| **`EventId` (record bọc `String`)** | Bất biến, `equals`/`hashCode` tự sinh đúng, trình biên dịch chặn nhầm loại ID | Thêm một class nhỏ |

Chọn **`EventId`**, đúng như class diagram mục 3.5. Thành phần của nó là `String`, bất biến, nên tránh được cả hai bẫy ở mục 8.4. Validate trong compact constructor (không rỗng, đúng định dạng) giống cách `SeatCode` làm.

### 12.3. Quyết định 3: `HashMap`, `LinkedHashMap` hay `TreeMap`?

Lệnh liệt kê sự kiện (nếu có) cần in ra theo một thứ tự **ổn định**. Có ba cách:

| Phương án | `findById` | `findAll` theo thứ tự | Ghi chú |
|---|---|---|---|
| `HashMap` + sắp xếp khi `findAll` | O(1) | O(n log n) | Thứ tự do **nghiệp vụ** quyết định (theo ngày diễn ra) |
| `LinkedHashMap` | O(1) | O(n), theo thứ tự tạo | Thứ tự do **cấu trúc dữ liệu** quyết định |
| `TreeMap<EventId, Event>` | O(log n) | O(n), theo mã | Cần `EventId` implement `Comparable`; so theo chuỗi thì `"E10"` đứng trước `"E2"` |

Đề xuất: **`HashMap`**, và `findAll` trả về danh sách **sắp theo thời điểm diễn ra** (cùng tiêu chí với kết quả tìm kiếm SEAT-06). Lý do: người dùng quan tâm "sự kiện nào sắp diễn ra", không quan tâm sự kiện nào được tạo trước. Và test không bao giờ phụ thuộc thứ tự của `HashMap`. `LinkedHashMap` cũng là lựa chọn chấp nhận được; ghi lại lý do trong PR là được.

### 12.4. Quyết định 4: tạo trùng mã và không tìm thấy

- `save` một sự kiện có mã **đã tồn tại**: `put` sẽ **âm thầm ghi đè** (mục 7.5). Nếu mã được sinh tự động thì chuyện này không nên xảy ra, nên coi đó là lỗi lập trình. Dùng `putIfAbsent` và kiểm tra kết quả khác `null` để phát hiện.
- `findById` trả `Optional<Event>`. Use case gặp `Optional.empty()` thì ném `EventNotFoundException` (có trong glossary). Repository không ném lỗi nghiệp vụ, vì "không có" là một câu trả lời hợp lệ với repository.

### 12.5. Quyết định 5: tra ghế theo mã, mảng hay map?

SEAT-01 yêu cầu tra ghế theo mã trong O(1). Bạn có hai lựa chọn đều O(1):

| | Mảng 2 chiều `Seat[rows][cols]` | `HashMap<SeatCode, Seat>` |
|---|---|---|
| Tra `A1` | `seats[row − 'A'][number − 1]`: hai phép trừ | Tính hash, chọn ngăn, so `equals` |
| Bộ nhớ (200 ghế) | Một mảng các tham chiếu | Bảng 256 ngăn + 200 nút `Node` |
| Duyệt theo hàng, cột (SEAT-02 in sơ đồ, SEAT-05 sliding window) | Tự nhiên | Không có thứ tự, phải tự sắp |
| Mã ngoài sơ đồ (ví dụ `K5` khi chỉ có 10 hàng) | Phải kiểm tra biên | `get` trả `null` |

Chọn **mảng** cho ghế, như backlog yêu cầu. Bài học đáng nhớ: **khi khóa quy được thành các số nguyên nhỏ, liền nhau, mảng chính là một "hàm băm hoàn hảo"**: không va chạm, không cần `equals`. `SeatCode` có hàng `A..Z` và số `1..99`, quy được thành chỉ số mảng. Còn `EventId` thì không (thưa, không giới hạn), nên mới cần hash map. Hai cấu trúc cho hai loại khóa khác nhau.

### 12.6. Quyết định 6: các `Set` đi kèm ở story sau

Bạn sẽ dùng lại `HashSet` ở hai chỗ, ghi lại luôn để thiết kế cho nhất quán:

- **SEAT-03**, `seat hold E7 A1 A2 A1`: ghế bị chọn trùng phải bị phát hiện. Cách trực tiếp: duyệt danh sách mã, `if (!seen.add(code))` thì ném `InvalidInputException`. Tham số của `Event.hold` trong class diagram đã là `Set<SeatCode>`, nên việc phát hiện trùng nằm ở tầng chuyển đổi đầu vào, trước khi gọi domain.
- **SEAT-07**: `Waitlist` có `Set<CustomerId> members` để kiểm tra "đã ở trong hàng chờ chưa" trong O(1), song song với `Queue` giữ thứ tự (class diagram).

### 12.7. Test cần viết

| # | Given | When | Then |
|---|---|---|---|
| 1 | Repository rỗng | `save(e)` rồi `findById(e.id())` | Trả về đúng `e` |
| 2 | Repository rỗng | `findById(new EventId("E99"))` | `Optional.empty()` |
| 3 | Đã có `E1` | Tra bằng **một đối tượng `EventId` mới** có cùng giá trị `"E1"` | Tìm thấy (kiểm tra `equals`/`hashCode` của `EventId`) |
| 4 | Đã có `E1` | `save` một sự kiện khác cũng mã `E1` | Báo lỗi, sự kiện cũ không bị ghi đè |
| 5 | Có 3 sự kiện tạo theo thứ tự ngày 15/3, 1/3, 8/3 | `findAll()` | Thứ tự 1/3, 8/3, 15/3 |
| 6 | Use case nhận mã không tồn tại | `seat map E99` | Ném `EventNotFoundException` |
| 7 | Sự kiện 10 hàng × 20 cột | Tra `A1`, `J20` | Đúng ghế, kiểm tra cả **hai góc** của lưới |
| 8 | Như trên | Tra `K1` hoặc `A21` | Ném `SeatNotFoundException` |

Test 3 là test quan trọng nhất của bài này: nó bắt đúng loại lỗi ở mục 8. Nếu `EventId` là record thì nó xanh ngay; nhưng nếu sau này ai đó đổi `EventId` thành class thường và quên `hashCode`, test này sẽ đỏ.

### 12.8. Ghi chú Big-O cho PR (Definition of Done)

```markdown
### Cấu trúc dữ liệu và độ phức tạp
- Sự kiện: `HashMap<EventId, Event>` trong `InMemoryEventRepository`.
  `save`, `findById`: O(1) trung bình (EventId là record bất biến, equals/hashCode tự sinh).
  `findAll`: O(n log n), sắp theo thời điểm diễn ra; không phụ thuộc thứ tự duyệt HashMap.
- Ghế: mảng 2 chiều `Seat[rows][cols]` trong `SeatMap`; tra theo `SeatCode` O(1) bằng
  `row − 'A'`, `number − 1`. Không dùng map vì khóa là số nhỏ liền nhau.
- Đã cân nhắc: `LinkedHashMap` (thứ tự theo lúc tạo, không phải theo ngày diễn ra),
  `TreeMap` (O(log n), thứ tự theo chuỗi mã không có ý nghĩa nghiệp vụ).
```

### 12.9. Lời giải tham khảo

Chỉ mở khi đã tự code xong và test đã xanh.

<details>
<summary>🔑 Phần lõi của <code>EventId</code> và <code>InMemoryEventRepository</code></summary>

```java
/** Mã sự kiện, ví dụ {@code E7}. Value object bất biến. */
public record EventId(String value) {
  public EventId {
    if (value == null || value.isBlank()) {
      throw new InvalidInputException("Mã sự kiện không được để trống");
    }
    value = value.strip().toUpperCase(Locale.ROOT);   // "e7" và "E7" là một
  }

  @Override
  public String toString() {
    return value;
  }
}
```

```java
public final class InMemoryEventRepository implements EventRepository {

  private static final Comparator<Event> BY_START =
      Comparator.comparing(Event::startsAt).thenComparing(e -> e.id().value());

  private final Map<EventId, Event> events = new HashMap<>();

  /** O(1) trung bình. */
  @Override
  public void save(Event event) {
    Event existing = events.putIfAbsent(event.id(), event);
    if (existing != null && existing != event) {
      throw new IllegalStateException("Mã sự kiện bị trùng: " + event.id());
    }
  }

  /** O(1) trung bình. */
  @Override
  public Optional<Event> findById(EventId id) {
    return Optional.ofNullable(events.get(id));
  }

  /** O(n log n): sắp theo thời điểm diễn ra, không phụ thuộc thứ tự của HashMap. */
  @Override
  public List<Event> findAll() {
    List<Event> all = new ArrayList<>(events.values());
    all.sort(BY_START);
    return List.copyOf(all);
  }
}
```

`existing != event` cho phép gọi `save` lại với **chính** sự kiện đó (ví dụ sau khi giữ ghế) mà không báo lỗi. Đây là một lựa chọn; bạn cũng có thể tách thành hai method `add` và `update`.

```java
// Trong SeatMap: tra ghế O(1) bằng chỉ số mảng
public Seat seat(SeatCode code) {
  int r = code.row() - SeatCode.FIRST_ROW;
  int c = code.number() - 1;
  if (r >= seats.length || c >= seats[r].length) {
    throw new SeatNotFoundException(code);
  }
  return seats[r][c];
}
```

(`r`, `c` không thể âm vì `SeatCode` đã kiểm tra `row ≥ 'A'` và `number ≥ 1` trong constructor. `SeatNotFoundException` là lỗi có trong glossary, bạn tạo nó trong `domain.error` khi làm story.)

</details>

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Ghi đè `equals` mà không ghi đè `hashCode` | Hai đối tượng "bằng nhau" rơi vào hai ngăn khác nhau (mục 8.2) | Dùng `record`, hoặc sinh cả hai bằng IDE / `Objects.hash` |
| Sửa khóa sau khi `put` | Nút nằm ở ngăn cũ với hash cũ, không tìm lại được (mục 8.3) | Khóa bất biến: `record`, trường `final`, chép phòng thủ |
| Record có thành phần mảng hoặc list sửa được | `equals` so tham chiếu mảng; list sửa được làm hash đổi (mục 8.4) | `List.copyOf`, không dùng mảng làm thành phần của khóa |
| Dựa vào thứ tự duyệt `HashMap` hoặc `Map.of` | Thứ tự đổi khi resize; `Map.of` đổi theo mỗi lần chạy | `LinkedHashMap`, `TreeMap`, hoặc sắp xếp khi xuất |
| `new HashMap<>(100)` để "chứa 100 phần tử không resize" | 128 ngăn × 0,75 = 96, phần tử 97 vẫn resize | `HashMap.newHashMap(100)` (Java 19+) |
| `map.remove` trong vòng for-each | `ConcurrentModificationException` | `removeIf`, `iterator.remove()` |
| Lưu giá trị `null` trong map | `get` trả `null` không phân biệt được "không có" | Không lưu `null`; dùng `Optional` ở chỗ trả về |
| `put` để thêm mới mà không kiểm tra trùng | Ghi đè âm thầm (mục 12.4) | `putIfAbsent` và kiểm tra kết quả |
| Dùng `HashMap` chung giữa nhiều thread | Mất dữ liệu, `size` sai | `ConcurrentHashMap` hoặc khóa |
| Nghĩ hash map "luôn O(1)" | Hash tệ hoặc bị tấn công thì O(n) / O(log n) | Nói "O(1) trung bình", và viết `hashCode` rải đều |
| Dùng map khi khóa là số nhỏ liền nhau | Tốn bộ nhớ, mất thứ tự, chậm hơn mảng | Mảng (mục 12.5) |

---

## 14. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> <code>HashMap.get</code> hoạt động thế nào? Độ phức tạp?</summary>

Tính `hashCode()` của khóa, trộn bit `h ^ (h >>> 16)`, lấy chỉ số `hash & (n − 1)`. Tới ngăn đó, duyệt danh sách (hoặc cây), với mỗi nút so hash đã lưu rồi mới gọi `equals`. Trung bình O(1) khi hàm băm rải đều và load factor ≤ 0,75. Tệ nhất (mọi khóa cùng hash) là O(n) trước Java 8; từ Java 8 ngăn dài được đổi thành cây đỏ–đen nên còn O(log n) nếu khóa `Comparable`.

</details>

<details>
<summary><b>Q2.</b> Vì sao số ngăn của <code>HashMap</code> luôn là lũy thừa của 2?</summary>

Để thay phép `mod` bằng phép `&` với `n − 1`, nhanh hơn nhiều. Khi gấp đôi, mỗi phần tử chỉ ở nguyên chỗ hoặc dời đi đúng `oldCap`, xác định bằng một bit, không phải tính lại. Cái giá là chỉ các bit thấp được dùng, nên `HashMap` phải trộn bit cao xuống (`h ^ (h >>> 16)`) để bù cho các hàm băm có bit thấp kém.

</details>

<details>
<summary><b>Q3.</b> Nếu ghi đè <code>equals</code> mà không ghi đè <code>hashCode</code> thì chuyện gì xảy ra?</summary>

Vi phạm hợp đồng "bằng nhau thì cùng hash". Hai đối tượng bằng nhau có hash khác nhau (hash mặc định của `Object`), nên rơi vào ngăn khác nhau; `contains`/`get` trả `false`/`null` dù phần tử "có" trong map, và `HashSet` chứa được hai phần tử "bằng nhau". Không có exception, chỉ sai lặng lẽ. Phòng tránh: `record`, hoặc sinh cả hai cùng lúc, và có test tra cứu bằng một đối tượng **mới** có cùng giá trị.

</details>

<details>
<summary><b>Q4.</b> So sánh <code>HashMap</code>, <code>Hashtable</code>, <code>ConcurrentHashMap</code>, <code>Collections.synchronizedMap</code>.</summary>

`HashMap`: không đồng bộ, nhanh nhất cho một thread, cho phép một khóa `null`. `Hashtable`: lớp cũ từ Java 1.0, mọi method `synchronized` (một khóa cho cả bảng), không cho `null`; không nên dùng trong code mới. `Collections.synchronizedMap(m)`: bọc một map bằng một khóa chung, đơn giản nhưng mọi thread xếp hàng nhau. `ConcurrentHashMap`: thiết kế cho đa luồng, đọc gần như không khóa, ghi chỉ khóa ở mức từng ngăn, có các thao tác nguyên tử như `computeIfAbsent`, `merge`; không cho `null`. Chọn `ConcurrentHashMap` khi nhiều thread cùng truy cập.

</details>

<details>
<summary><b>Q5.</b> Thiết kế một LRU cache với <code>get</code> và <code>put</code> O(1).</summary>

Kết hợp **hash map** (khóa → nút) và **danh sách liên kết đôi** (thứ tự sử dụng). `get`: tra map O(1), chuyển nút lên đầu danh sách O(1). `put`: thêm nút vào đầu; nếu vượt sức chứa thì xóa nút cuối và xóa khóa của nó khỏi map. Trong Java có sẵn: `LinkedHashMap` với `accessOrder = true` và ghi đè `removeEldestEntry` (mục 10.1). Người phỏng vấn thường muốn bạn tự cài cả hai cấu trúc (LeetCode 146). Ý tưởng LRU sẽ quay lại khi bạn cấu hình chính sách bỏ khóa của Redis ở M3.

</details>

<details>
<summary><b>Q6.</b> Vì sao <code>String</code> là khóa tốt cho <code>HashMap</code>?</summary>

Bất biến (khóa không bao giờ đổi sau khi `put`), `equals`/`hashCode` đúng hợp đồng, và hash được **cache** trong đối tượng nên chỉ tính một lần. Điểm yếu: công thức hash được đặc tả công khai nên dễ chế ra chuỗi va chạm (`"Aa"`/`"BB"`), đó là lý do Java 8 thêm treeify. Với dữ liệu do người dùng gửi lên, nên giới hạn số lượng khóa (số tham số, số trường JSON).

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- Hash map = **mảng các ngăn** + **hàm băm** biến khóa thành chỉ số. Tra cứu O(1) **trung bình**.
- Va chạm là chắc chắn có. `HashMap` dùng **chaining** (mỗi ngăn một danh sách; ngăn đã có 8 nút mà còn thêm, và bảng ≥ 64 ngăn, thì thành cây). Open addressing dò sang ngăn khác, xóa phải dùng bia mộ.
- Load factor 0,75: vượt `0,75 × số ngăn` thì **gấp đôi**. Mỗi phần tử ở nguyên chỗ hoặc dời đi `oldCap`, quyết định bởi một bit. Chi phí khấu hao O(1).
- Chỉ số = `(h ^ (h >>> 16)) & (n − 1)`. Bảng luôn là lũy thừa của 2.
- **Bằng nhau thì cùng hash.** Khóa phải **bất biến**. `record` làm sẵn cả hai, trừ khi thành phần là mảng hoặc đối tượng sửa được.
- `HashSet` = `HashMap` chỉ dùng khóa. `add` trả `false` khi trùng.
- Không dựa vào thứ tự duyệt `HashMap`. Khóa là số nhỏ liền nhau thì dùng mảng.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| `"E1".hashCode()` tính thế nào? | 69 · 31 + 49 = 2.188 |
| Công thức chỉ số của `HashMap`? | `(h ^ (h >>> 16)) & (n − 1)` |
| Bảng mặc định bao nhiêu ngăn, resize khi nào? | 16 ngăn; khi thêm phần tử thứ 13 (vượt 12 = 16 × 0,75) |
| Khi resize, một phần tử ở chỉ số i đi đâu? | Ở nguyên i, hoặc sang i + oldCap, tùy một bit của hash |
| Khi nào một ngăn thành cây? | Thêm nút thứ 9 vào ngăn **và** bảng ≥ 64 ngăn (bảng nhỏ hơn thì resize) |
| Luật bắt buộc của `equals`/`hashCode`? | `a.equals(b)` thì `a.hashCode() == b.hashCode()` |
| Hash bằng nhau có chắc `equals` không? | Không (`"Aa"`, `"BB"`) |
| Sửa khóa sau khi `put` thì sao? | Phần tử không tìm lại được, vẫn chiếm bộ nhớ |
| `HashSet` bên trong là gì? | `HashMap<E, Object>` với giá trị giả `PRESENT` |
| Xóa trong open addressing cần gì? | Bia mộ (tombstone), nếu không chuỗi dò bị đứt |
| `new HashMap<>(100)` chứa 100 phần tử có resize không? | Có, ở phần tử 97; dùng `HashMap.newHashMap(100)` |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, hãy giải thích cho một người chưa học lập trình: **"Vì sao gõ `seat map E7`, máy tìm ra ngay sự kiện E7 trong 50.000 sự kiện mà không phải xem từng cái?"** Nếu bạn kể được chuyện "tủ gửi đồ tính số ngăn từ tên", rồi giải thích được vì sao "khách đổi tên thì mất đồ", là bạn đã hiểu bài.

### 15.4. Luyện thêm (LeetCode, xếp từ dễ đến khó)

| Bài | Ý chính | Liên hệ |
|---|---|---|
| 217 Contains Duplicate | `HashSet.add` trả `false` | Mục 9 |
| 1 Two Sum | Map giá trị → chỉ số | Bài 6 |
| 242 Valid Anagram | Đếm bằng map hoặc mảng 26 ô | Mục 12.5 (mảng là hash hoàn hảo) |
| 49 Group Anagrams | Chọn khóa cho đúng | Mục 8 |
| 706 Design HashMap | Tự cài chaining | Bài 2 |
| 128 Longest Consecutive Sequence | Set + mẹo chỉ bắt đầu đếm từ đầu dãy | Mục 9 |
| 146 LRU Cache | Map + danh sách đôi | Q5 |

## Đọc thêm

- *Effective Java* (Bloch), mục 10 "Obey the general contract when overriding equals" và mục 11 "Always override hashCode when you override equals".
- *Algorithms* (Sedgewick & Wayne), mục 3.4 "Hash Tables": chaining và linear probing có hình minh họa.
- *Introduction to Algorithms* (CLRS), chương 11 "Hash Tables": phân tích xác suất.
- Mã nguồn OpenJDK `java.util.HashMap`: đọc phần ghi chú "Implementation notes" ở đầu class, rồi `hash()`, `putVal()`, `resize()`.
- JEP 180 "Handle Frequent HashMap Collisions with Balanced Trees" (openjdk.org/jeps/180).
- Javadoc `java.lang.Object#hashCode` và `java.lang.Record#hashCode`.
- visualgo.net/en/hashtable: xem chaining và linear probing chạy dạng hoạt hình.
