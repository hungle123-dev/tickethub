# G1.08 — Clean code

> Mức: 🟢 · Đọc trong: 40 phút · Học trước: DOM-05 · Roadmap: GĐ1 "Clean code"

## Vì sao cần?

Code được **đọc nhiều gấp 10 lần** số lần được viết. Bạn của 3 tháng sau, hoặc đồng nghiệp, sẽ đọc code này mà không có bạn ngồi bên giải thích. **Clean code** = code mà người khác đọc là hiểu, sửa là dám sửa.

## 1. Đặt tên

Tên tốt **trả lời câu hỏi** "cái này là gì / làm gì" mà không cần đọc phần thân.

| ❌ | ✅ | Vì sao |
|---|---|---|
| `int d;` | `int daysUntilEvent;` | Nói rõ ý nghĩa và đơn vị |
| `List<Seat> list` | `List<Seat> availableSeats` | Nói rõ nội dung |
| `process()` | `expireHolds(now)` | Động từ cụ thể |
| `flag` | `isSoldOut` | Boolean đọc như câu hỏi |
| `SeatManagerHelperUtil` | `SeatMap` | Tên danh từ của miền nghiệp vụ |
| `hold2`, `holdNew` | `holdAll`, `holdWithTtl` | Nói khác biệt thật |

- Dùng **ngôn ngữ chung** của nghiệp vụ trong `glossary.md`: `Hold` chứ không `Reservation`, `Booking` chứ không `Order` ([G3.09](../gd3-thiet-ke/09-ddd.md)).
- Độ dài tên tỉ lệ với phạm vi: biến vòng lặp 3 dòng có thể là `i`; trường của class phải đầy đủ.

## 2. Hàm nhỏ, làm một việc

```java
// ❌ Một hàm làm 4 việc
public void handle(String[] args) {
  // 1. đọc tham số ... 15 dòng
  // 2. kiểm tra hợp lệ ... 10 dòng
  // 3. giữ ghế ... 20 dòng
  // 4. in kết quả ... 10 dòng
}

// ✅ Mỗi hàm một việc, đọc như một đoạn văn
public void handle(String[] args) {
  HoldRequest request = parse(args);
  Hold hold = holdSeats.execute(request);
  print(hold);
}
```

Checkstyle của TicketHub giới hạn: **MethodLength 40**, **ParameterNumber 5**, **CyclomaticComplexity 10** (số nhánh `if`/`for`/`case`), **NestedIfDepth 2**. Vượt là CI đỏ. Đây không phải luật tùy tiện mà là tín hiệu "hàm này đang làm quá nhiều".

### Một mức trừu tượng mỗi hàm
Không trộn "chính sách" và "chi tiết" trong cùng hàm: `holdSeats.execute(request)` (mức cao) đứng cạnh `grid[r][n - 1]` (mức thấp) làm người đọc phải chuyển đổi liên tục.

## 3. Giảm lồng nhau: guard clause

```java
// ❌
if (hold != null) {
  if (!hold.isExpired(now)) {
    if (hold.owner().equals(user)) {
      confirm(hold);
    }
  }
}

// ✅ Thoát sớm
if (hold == null) throw new HoldNotFoundException(id);
if (hold.isExpired(now)) throw new HoldExpiredException(id);
if (!hold.owner().equals(user)) throw new NotHoldOwnerException(id);
confirm(hold);
```

## 4. Comment: giải thích **vì sao**, không phải **cái gì**

```java
// ❌ Lặp lại code
i++;   // tăng i

// ❌ Comment bù cho tên kém
int t;  // thời gian giữ tính bằng giây

// ✅ Giải thích quyết định không hiển nhiên
// Khóa theo thứ tự mã ghế để mọi thread khóa cùng thứ tự → không deadlock (ADR-0003)
List<SeatCode> ordered = requested.stream().sorted().toList();
```

- Code tự giải thích bằng tên tốt; comment dành cho **ý định, ràng buộc, cảnh báo**.
- **Javadoc** cho API công khai: method làm gì, tham số, lỗi ném ra, **Big-O** (yêu cầu của các story DSA).
- Code bị comment out (`// oldMethod();`) → **xóa**. Git đã nhớ giùm.

## 5. Xử lý lỗi

- Ném lỗi **cụ thể, có ý nghĩa nghiệp vụ** (`SeatNotAvailableException`), không ném `RuntimeException("error")`.
- Thông điệp lỗi giúp người đọc **biết phải làm gì**: "Ghế A1 đang được giữ, hãy chọn ghế khác".
- Không trả `null` để báo lỗi; không nuốt exception (`catch (Exception e) {}`). Checkstyle `IllegalCatch` của TicketHub chặn bắt `Exception` chung chung.

## 6. DRY, KISS, YAGNI

| Nguyên tắc | Ý nghĩa | Cạm bẫy |
|---|---|---|
| **DRY** (Don't Repeat Yourself) | Mỗi **kiến thức** chỉ ở một chỗ | Gộp hai đoạn code *trông giống* nhưng *khác lý do thay đổi* → gộp sai |
| **KISS** (Keep It Simple) | Chọn cách đơn giản nhất chạy được | — |
| **YAGNI** (You Aren't Gonna Need It) | Không làm thứ "có thể sau này cần" | Thiết kế 5 lớp abstraction cho một tính năng |

Quy tắc "ba lần": lặp lần thứ ba mới trừu tượng hóa.

## 7. Format nhất quán

Không tranh cãi về dấu cách. TicketHub dùng **google-java-format** qua Spotless: `./mvnw spotless:apply` là xong. Máy lo format, người lo logic.

## 8. Magic number

```java
if (number > 99) ...                         // ❌ 99 là gì?
private static final int MAX_SEAT_NUMBER = 99;
if (number > MAX_SEAT_NUMBER) ...            // ✅
```

## Trong TicketHub: đọc lại code thật

`Seat.java` là ví dụ khá sạch:
- method nghiệp vụ ngắn: `hold`, `confirm`, `release`, `cancel`;
- phần lặp lại được gom vào `transition(expected, target)` (DRY đúng chỗ: cùng một luật);
- lỗi cụ thể, thông điệp tiếng Việt rõ ràng;
- class `final`, trường `private`.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Tên viết tắt khó hiểu (`evtMgr`) | Viết đủ (`eventRepository`) |
| Hàm boolean nhận tham số `boolean` (`print(true)`) | Tách hai hàm hoặc dùng enum |
| Comment nói một đằng, code làm một nẻo | Comment lỗi thời còn tệ hơn không có |
| Gộp code giống nhau ngẫu nhiên | Chỉ DRY khi cùng một kiến thức |

## Tóm tắt

- Tên nói rõ ý định, dùng ngôn ngữ nghiệp vụ.
- Hàm nhỏ, làm một việc, một mức trừu tượng; thoát sớm thay vì lồng `if`.
- Comment giải thích **vì sao**; xóa code chết.
- DRY cho kiến thức, KISS, YAGNI; để máy format.

## Bài tập

1. Đặt lại tên: `List<Event> l = repo.get(d);` (lấy các sự kiện diễn ra vào ngày `d`).
2. Viết lại bằng guard clause:
   ```java
   void join(Waitlist w, User u) {
     if (w != null) {
       if (!w.contains(u)) {
         w.add(u);
       } else { throw new AlreadyInWaitlistException(u); }
     } else { throw new IllegalArgumentException(); }
   }
   ```
3. Comment nào nên giữ, nào nên xóa? (a) `// lặp qua các ghế`; (b) `// TTL tối đa 15 phút theo yêu cầu của cổng thanh toán`; (c) `// seats.clear();`.

<details>
<summary>Xem đáp án</summary>

1. `List<Event> eventsOnDate = eventRepository.findByDate(date);`
2. ```java
   void join(Waitlist waitlist, User user) {
     Objects.requireNonNull(waitlist, "waitlist");
     if (waitlist.contains(user)) throw new AlreadyInWaitlistException(user);
     waitlist.add(user);
   }
   ```
3. (a) xóa: lặp lại code. (b) **giữ**: giải thích ràng buộc bên ngoài, không suy ra được từ code. (c) xóa: code chết.

</details>

## Đọc thêm

- *Clean Code* (Robert C. Martin), chương 2–4, 7 (đọc có phê phán: một số lời khuyên đã cũ)
- *The Pragmatic Programmer* (Hunt & Thomas): DRY, orthogonality
- *A Philosophy of Software Design* (John Ousterhout): "deep modules", một góc nhìn khác về hàm nhỏ
