# G5.02 — TDD: red → green → refactor

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: SEAT-01 · Roadmap: GĐ5 "TDD"

## Vì sao cần?

Viết code trước rồi test sau thường dẫn tới: quên test, test cho có, hoặc code khó test (vì lúc viết không nghĩ tới việc test). **TDD (Test-Driven Development)** đảo ngược thứ tự: **viết test trước**. Test trở thành **đặc tả** và lưới an toàn ngay từ dòng code đầu tiên.

## 1. Vòng lặp

```
   ┌──────────────► 🔴 RED ──────────────┐
   │       Viết MỘT test nhỏ, chạy → đỏ   │
   │       (đỏ đúng lý do: chưa có code)  │
   │                                      ▼
 🔵 REFACTOR                          🟢 GREEN
 Dọn code + test, giữ xanh   ◄──────  Viết code ÍT NHẤT để xanh
```

1. **Red**: viết một test cho hành vi **tiếp theo** nhỏ nhất. Chạy, thấy đỏ. (Nếu xanh ngay → test không kiểm tra điều gì mới, hoặc sai.)
2. **Green**: viết code **đơn giản nhất** để test xanh. Kể cả "ăn gian" (trả hằng số) cũng được; test tiếp theo sẽ buộc bạn tổng quát hóa.
3. **Refactor**: dọn trùng lặp, đặt tên lại, tách method, khi **mọi test đều xanh** ([G1.09](../gd1-cong-cu/09-refactoring.md)).

Mỗi vòng chỉ vài phút. Nhịp nhanh này là cốt lõi.

## 2. Ví dụ: SEAT-01 `SeatMap`

**Vòng 1 — Red**
```java
@Test
void newSeatMapHasAllSeatsAvailable() {
  SeatMap map = SeatMap.of(2, 3);
  assertThat(map.availableCount()).isEqualTo(6);
}
```
Không biên dịch được (chưa có `SeatMap`) = đỏ.

**Green**
```java
public final class SeatMap {
  private final Seat[][] grid;
  private SeatMap(Seat[][] grid) { this.grid = grid; }
  public static SeatMap of(int rows, int cols) {
    Seat[][] g = new Seat[rows][cols];
    for (int r = 0; r < rows; r++)
      for (int c = 0; c < cols; c++)
        g[r][c] = new Seat(new SeatCode((char) ('A' + r), c + 1));
    return new SeatMap(g);
  }
  public int availableCount() { return 6; }   // "ăn gian": đủ để xanh
}
```

**Vòng 2 — Red**: test với 3 × 4 = 12 → đỏ vì trả 6. **Green**: đếm thật. (Đây gọi là **triangulation**: thêm ví dụ để buộc code tổng quát.)

**Vòng 3 — Red**
```java
@Test
void findsSeatByCode() {
  SeatMap map = SeatMap.of(3, 5);
  assertThat(map.seat(SeatCode.parse("C4")).code()).isEqualTo(SeatCode.parse("C4"));
}
```
**Green**: `return grid[code.row() - 'A'][code.number() - 1];`

**Vòng 4 — Red**: ghế ngoài sơ đồ (`D1` với map 3 hàng) phải ném `InvalidInputException`, không phải `ArrayIndexOutOfBoundsException`. **Green**: kiểm tra biên.

**Refactor**: tách `toRowIndex`, `toColIndex`; thêm Javadoc Big-O.

Kết quả: mỗi dòng code đều có test buộc nó tồn tại; lỗi lệch một ([G0.05](../gd0-nen-tang/05-mang-danh-sach.md)) bị bắt ngay ở vòng 3.

## 3. Lợi ích thật

| Lợi ích | Vì sao |
|---|---|
| Thiết kế tốt hơn | Viết test trước buộc bạn nghĩ **từ góc nhìn người dùng API**: tên method, tham số, lỗi. Code khó test = thiết kế có vấn đề (phụ thuộc cứng, làm quá nhiều việc) |
| Không có code thừa | Chỉ viết code mà test đòi |
| Coverage cao tự nhiên | Mọi nhánh đều do một test sinh ra |
| Tiến bộ đều đặn, ít debug | Lỗi xuất hiện ngay sau thay đổi vài dòng |
| Dám refactor | Lưới an toàn luôn có |

## 4. Khi nào TDD hợp, khi nào không?

| Hợp | Kém hợp |
|---|---|
| Logic nghiệp vụ, thuật toán (domain TicketHub, DSA) | Khám phá công nghệ mới, chưa biết API ra sao → làm **spike** trước, vứt đi, rồi TDD |
| Sửa bug: viết test tái hiện bug trước | Giao diện thay đổi liên tục |
| Đặc tả rõ (acceptance criteria) | Code "keo dán" mỏng chỉ gọi framework |

TDD là **kỷ luật**, không phải tôn giáo. Nhưng hãy thử nghiêm túc trên vài story trước khi kết luận.

## 5. Sửa bug theo kiểu TDD

1. Viết test **tái hiện bug** → đỏ (chứng minh bug có thật và test bắt được nó).
2. Sửa code → xanh.
3. Test ở lại mãi mãi làm **test hồi quy**: bug không thể quay lại âm thầm.

## 6. Hai trường phái

- **Classic (Chicago/Detroit)**: test từ trong ra ngoài, dùng đồ thật nhiều nhất có thể, kiểm tra **trạng thái**. TicketHub domain dùng cách này.
- **Mockist (London)**: test từ ngoài vào trong (bắt đầu từ use case/controller), mock các cộng tác viên chưa có, kiểm tra **tương tác**. Hữu ích để thiết kế API giữa các lớp.

## 7. BDD

**Behavior-Driven Development** mở rộng TDD: viết đặc tả theo ngôn ngữ nghiệp vụ (Given–When–Then) mà PO, QA, dev cùng đọc được; công cụ như Cucumber chạy được đặc tả đó. Tinh thần quan trọng hơn công cụ: **test mô tả hành vi nghiệp vụ**.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Viết 10 test rồi mới code | **Một** test mỗi vòng |
| Bước green viết cả tính năng lớn | Code ít nhất để xanh |
| Bỏ bước refactor | Nợ kỹ thuật tích tụ; refactor là một phần của vòng lặp |
| Test xanh ngay từ đầu mà không nghi ngờ | Kiểm tra test có thật sự chạy/assert đúng không |
| Test bám chi tiết cài đặt | Test hành vi công khai |

## Tóm tắt

- Red → Green → Refactor, mỗi vòng vài phút, mỗi lần một test.
- Green: code ít nhất; triangulation buộc tổng quát hóa.
- TDD cải thiện thiết kế, giữ lưới an toàn; sửa bug bắt đầu bằng test tái hiện.
- Hợp nhất với logic nghiệp vụ và thuật toán.

## Bài tập

1. Làm SEAT-01 theo TDD. Ghi lại danh sách test theo đúng thứ tự bạn viết.
2. `Money` đã có `times(int n)`. Trên một nhánh thử, xóa method này và test của nó, rồi viết lại bằng TDD, gồm cả trường hợp `n` âm (phải ném lỗi). So sánh với bản gốc.
3. Một bug: `SeatCode.parse(" a1 ")` (có khoảng trắng) bị từ chối. Viết test tái hiện trước, rồi sửa. (Gợi ý: kiểm tra code hiện tại đã `strip()` chưa.)

<details>
<summary>Xem đáp án</summary>

1. Gợi ý thứ tự: số ghế trống ban đầu → tra ghế theo mã → ghế ngoài sơ đồ báo lỗi → kích thước không hợp lệ (0 hàng, quá 26 hàng) báo lỗi → tạo `Event` với `SeatMap` → lưu vào repository hash map → tìm sự kiện theo ID.
2. Vòng 1: `times(2)` của 100 là 200. Vòng 2: `times(0)` là 0. Vòng 3: `times(-1)` ném `InvalidInputException`. Mỗi vòng code tối thiểu, rồi refactor.
3. ```java
   @Test
   void parseTrimsWhitespaceAndUppercases() {
     assertThat(SeatCode.parse(" a1 ")).isEqualTo(new SeatCode('A', 1));
   }
   ```
   Code hiện tại đã `strip()` + uppercase nên test có thể **xanh ngay**: nghĩa là "bug" không tồn tại. Đây là lý do luôn tái hiện trước khi sửa.

</details>

## Đọc thêm

- *Test-Driven Development: By Example* (Kent Beck)
- *Growing Object-Oriented Software, Guided by Tests* (Freeman & Pryce): trường phái mockist
- Martin Fowler: "TestDrivenDevelopment"
