# G1.09 — Refactoring và code smell

> Mức: 🟢 · Đọc trong: 40 phút · Học trước: SEAT-02 · Roadmap: GĐ1 "Refactoring, code smell"

## Vì sao cần?

Code tốt không được viết đúng ngay lần đầu; nó được **cải tiến dần**. Mỗi tính năng mới làm code phức tạp thêm một chút. Không dọn dẹp thường xuyên thì sau vài tháng, thêm một tính năng nhỏ cũng mất cả tuần. **Refactoring** là việc dọn dẹp đó, làm **an toàn**.

## 1. Định nghĩa

> **Refactoring** = thay đổi **cấu trúc bên trong** của code **mà không thay đổi hành vi bên ngoài**.

Hai "chiếc mũ" (Kent Beck): lúc nào bạn cũng chỉ đội **một** mũ:
- 🎩 **Thêm tính năng**: thêm hành vi mới, thêm test.
- 🧹 **Refactor**: không thêm hành vi, test giữ nguyên và **luôn xanh**.

Không trộn cả hai trong cùng một bước (và nên tách commit: `feat:` riêng, `refactor:` riêng).

## 2. Lưới an toàn: test

Refactor mà không có test = **đổi code và cầu nguyện**. Quy trình:
1. Test đang xanh.
2. Thực hiện **một bước nhỏ**.
3. Chạy test. Xanh → commit (hoặc tiếp tục). Đỏ → hoàn tác bước vừa rồi.
4. Lặp lại.

Đây là lý do TicketHub có 75 test ngay từ đầu, và vì sao bước "Refactor" là một phần của TDD ([G5.02](../gd5-kiem-thu/02-tdd.md)).

## 3. Code smell: dấu hiệu code "có mùi"

Smell không phải bug, mà là **dấu hiệu** thiết kế có vấn đề.

| Smell | Nhận biết | Kỹ thuật refactor |
|---|---|---|
| **Long Method** | Hàm dài, phải cuộn | Extract Method |
| **Large Class** | Class làm quá nhiều việc | Extract Class |
| **Long Parameter List** | > 4–5 tham số | Introduce Parameter Object |
| **Duplicated Code** | Copy-paste | Extract Method, Pull Up |
| **Primitive Obsession** | `String seatCode`, `long priceVnd` | Replace Primitive with Object (`SeatCode`, `Money`) |
| **Feature Envy** | Method dùng dữ liệu của class khác nhiều hơn của mình | Move Method |
| **Switch Statements** lặp lại theo loại | `switch (type)` ở nhiều chỗ | Replace Conditional with Polymorphism |
| **Data Class** | Class chỉ có getter/setter, logic nằm ở nơi khác | Move Method vào class |
| **Shotgun Surgery** | Một thay đổi phải sửa 10 file | Gom về một chỗ |
| **Comments** bù cho code khó hiểu | Comment dài giải thích code | Extract Method với tên tốt |
| **Dead Code** | Code không ai gọi | Xóa |

## 4. Các kỹ thuật thường dùng nhất

### Extract Method
```java
// Trước
void printMap(SeatMap map) {
  System.out.print("    ");
  for (int c = 1; c <= map.cols(); c++) System.out.print(c + " ");
  System.out.println();
  for (int r = 0; r < map.rows(); r++) { ... }
}

// Sau
void printMap(SeatMap map) {
  printHeader(map.cols());
  for (int r = 0; r < map.rows(); r++) printRow(map, r);
}
```

### Rename
Tên kém là smell rẻ nhất để sửa. Dùng IDE (`Shift+F6`) để đổi mọi nơi an toàn ([G1.07](07-ide-debugger.md)).

### Introduce Parameter Object
```java
hold(eventId, seats, ttlSeconds, userId, now)          // 5 tham số
hold(new HoldRequest(eventId, seats, ttl, userId), now) // gọn, có chỗ để validate
```

### Replace Primitive with Object
Chính là cách TicketHub tạo `SeatCode` và `Money` thay vì `String`/`long` ([G0.03](../gd0-nen-tang/03-value-object-entity.md)).

### Replace Conditional with Polymorphism
```java
// Trước: mỗi loại giá mới lại sửa switch
switch (policyType) { case "FIXED" -> ...; case "EARLY" -> ...; }

// Sau: mỗi loại một class cài đặt PricingPolicy (DOM-04)
Money price = policy.priceOf(seat, now);
```

## 5. Khi nào refactor?

- **Quy tắc hướng đạo sinh**: rời khu cắm trại sạch hơn lúc đến. Chạm vào file nào, dọn một chút.
- **Trước khi thêm tính năng**: "làm cho thay đổi trở nên dễ, rồi thực hiện thay đổi dễ đó" (Kent Beck).
- **Khi review** thấy smell.
- **Không** refactor khi: không có test, sắp deadline mà phần đó không cần đụng, hoặc code sắp bị bỏ.

## 6. Refactor lớn

Đổi kiến trúc lớn (ví dụ tách module) thì làm **từng bước nhỏ**, mỗi bước merge được, test luôn xanh. Kỹ thuật **Strangler Fig**: xây phần mới bên cạnh, chuyển dần từng chức năng, cuối cùng bỏ phần cũ ([G3.08](../gd3-thiet-ke/08-monolith-microservices.md)).

## Trong TicketHub

- SEAT-02 (in sơ đồ ghế): hàm in dễ dài ra → Extract Method `printHeader`, `printRow`, `symbolOf(status)`.
- DOM-05 (tách domain khỏi CLI): một refactor lớn, chia nhiều bước, test xanh sau mỗi bước.
- Mỗi PR: commit `refactor:` tách riêng khỏi commit `feat:`.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Refactor + thêm tính năng cùng lúc | Hai mũ, hai commit |
| Bước refactor quá lớn, test đỏ không biết vì sao | Bước nhỏ, chạy test sau mỗi bước |
| Refactor code không có test | Viết **characterization test** (ghi lại hành vi hiện tại) trước |
| Refactor theo sở thích cá nhân, không có lý do | Chỉ ra smell cụ thể |

## Tóm tắt

- Refactor = đổi cấu trúc, **giữ nguyên hành vi**; test là lưới an toàn.
- Học nhận biết smell: Long Method, Primitive Obsession, Duplicated Code, Feature Envy, Switch lặp lại...
- Bước nhỏ, test sau mỗi bước, commit `refactor:` riêng.

## Bài tập

1. Gọi tên smell và kỹ thuật sửa: `void book(String eventId, String seat1, String seat2, String seat3, String email, String phone)`.
2. Đoạn sau có smell gì?
   ```java
   class BookingPrinter {
     String format(Booking b) {
       return b.customer().name() + " - " + b.customer().email() + " - " + b.customer().phone();
     }
   }
   ```
3. Áp dụng Extract Method cho đoạn in sơ đồ ở phần 4: viết `symbolOf(SeatStatus)`.

<details>
<summary>Xem đáp án</summary>

1. **Long Parameter List** + **Primitive Obsession**. Sửa: `book(EventId event, List<SeatCode> seats, Contact contact)` với `Contact(email, phone)` là value object.
2. **Feature Envy**: `format` dùng toàn dữ liệu của `Customer`. Sửa: Move Method, thêm `Customer.displayName()` (hoặc `toString`) rồi gọi từ `BookingPrinter`.
3. ```java
   static char symbolOf(SeatStatus status) {
     return switch (status) {
       case AVAILABLE -> '.';
       case HELD -> 'H';
       case BOOKED -> 'X';
     };
   }
   ```

</details>

## Đọc thêm

- *Refactoring* (Martin Fowler), bản 2: danh mục kỹ thuật tại refactoring.com/catalog
- refactoring.guru/refactoring/smells: danh sách smell có hình minh họa
- *Working Effectively with Legacy Code* (Michael Feathers): refactor code không có test
