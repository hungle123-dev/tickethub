# G0.02 — Lập trình hướng đối tượng (OOP)

> Mức: 🟢 · Đọc trong: 40 phút · Học trước: DOM-04, DOM-05 · Roadmap: GĐ0 "OOP: đóng gói, kế thừa, đa hình, trừu tượng; composition over inheritance"

## Vì sao cần?

Phần mềm lớn có hàng nghìn class. Nếu mọi thứ đều truy cập và sửa được mọi thứ khác, chỉ cần đổi một chỗ là hỏng mười chỗ. OOP là bộ công cụ để **chia nhỏ** phần mềm thành các khối có **ranh giới rõ ràng**: mỗi khối giữ dữ liệu của riêng nó và chỉ cho bên ngoài làm những việc được phép.

## 1. Đóng gói (Encapsulation)

**Ý tưởng:** giấu dữ liệu bên trong, chỉ mở ra các **hành động có ý nghĩa**.

Ví dụ đời thường: máy ATM. Bạn không mở két lấy tiền trực tiếp; bạn bấm "Rút tiền", máy tự kiểm tra số dư rồi mới nhả tiền.

❌ **Không đóng gói:**
```java
public class Seat {
  public SeatStatus status;     // ai cũng sửa được
}
seat.status = SeatStatus.BOOKED;   // bán luôn ghế chưa ai giữ, không ai chặn được
```

✅ **Có đóng gói** (code thật trong TicketHub):
```java
public final class Seat {
  private SeatStatus status;           // giấu bên trong

  public void confirm() {              // chỉ mở hành động nghiệp vụ
    transition(HELD, BOOKED);          // tự kiểm tra luật trước khi đổi
  }
}
```

Lợi ích: **luật nghiệp vụ nằm ở một chỗ duy nhất.** Không có cách nào làm ghế chuyển trạng thái sai, vì không có đường nào khác ngoài các method này.

👉 **Mẹo:** nghi ngờ mọi method `setXxx`. Thay vì `setStatus(BOOKED)`, hãy hỏi "hành động nghiệp vụ nào làm trạng thái đổi?" → `confirm()`.

## 2. Trừu tượng (Abstraction)

**Ý tưởng:** chỉ đưa ra **những gì cần biết**, giấu chi tiết.

Bạn lái xe bằng vô lăng, chân ga, phanh; không cần biết động cơ đốt nhiên liệu ra sao.

Trong code, trừu tượng thường là **interface**:
```java
public interface PricingPolicy {
  Money priceOf(Seat seat, Instant at);
}
```
Người dùng `PricingPolicy` chỉ biết "đưa ghế và thời điểm, nhận giá". Giá cố định hay giảm giá mua sớm là chi tiết bị giấu đi.

## 3. Kế thừa (Inheritance)

**Ý tưởng:** class con nhận lại mọi thứ của class cha, rồi bổ sung hoặc thay đổi.

```java
public abstract class DomainException extends RuntimeException { ... }
public final class SeatNotAvailableException extends DomainException { ... }
```

Đây là chỗ TicketHub **dùng kế thừa hợp lý**: mọi lỗi nghiệp vụ **là một** (is-a) `DomainException`, và tầng CLI bắt chung tất cả bằng `catch (DomainException e)`.

### Vấn đề của kế thừa

Kế thừa tạo **ràng buộc rất chặt** giữa cha và con:
- Cha đổi thì mọi con có thể hỏng (gọi là *fragile base class*).
- Java chỉ cho kế thừa **một** class cha.
- Dễ tạo cây kế thừa sâu, khó hiểu.

Ví dụ kế thừa sai:
```java
class VipSeat extends Seat { ... }          // ghế VIP
class AccessibleSeat extends Seat { ... }   // ghế cho người khuyết tật
// Ghế vừa VIP vừa cho người khuyết tật? Không kế thừa được từ cả hai!
```

## 4. Composition over inheritance: ưu tiên "có một" hơn "là một"

Thay vì ghế VIP **là một** loại ghế, hãy cho ghế **có một** khu (zone) và **có một** tập đặc điểm:
```java
public final class Seat {
  private final SeatCode code;
  private final Zone zone;             // có một khu (VIP, Standard...)
  private final Set<SeatFeature> features;   // có các đặc điểm (ACCESSIBLE, ...)
}
```
Mọi tổ hợp đều biểu diễn được, không cần tạo class mới.

**Quy tắc chọn:**
- Dùng **kế thừa** khi quan hệ thật sự là "**là một**" và ổn định (lỗi nghiệp vụ *là một* `DomainException`).
- Còn lại, dùng **composition**: đối tượng **chứa** đối tượng khác và giao việc cho nó.

## 5. Đa hình (Polymorphism)

**Ý tưởng:** cùng một lời gọi, mỗi đối tượng thực hiện theo cách riêng.

```java
PricingPolicy policy = isEarlyBird ? new EarlyBirdPricing(...) : new FixedZonePricing();
Money price = policy.priceOf(seat, now);    // cùng lời gọi, cách tính khác nhau
```

Code gọi `priceOf` **không cần `if/else`** để phân biệt loại chính sách. Muốn thêm chính sách mới (giảm giá sinh viên)? Viết class mới cài đặt `PricingPolicy`, **không sửa code cũ**. Đây là nguyên lý Open/Closed trong [G3.01](../gd3-thiet-ke/01-nguyen-ly.md), và là nội dung story DOM-04.

❌ Không có đa hình:
```java
if (type.equals("FIXED")) { ... }
else if (type.equals("EARLY_BIRD")) { ... }
else if (type.equals("STUDENT")) { ... }   // mỗi loại mới lại phải sửa chỗ này
```

## 6. Class `final`, `abstract`, interface: khi nào dùng gì

| Từ khóa | Ý nghĩa | Trong TicketHub |
|---|---|---|
| `final class` | Không ai được kế thừa | `Seat`, các exception cụ thể (Checkstyle yêu cầu) |
| `abstract class` | Không tạo trực tiếp được, chỉ để kế thừa; có thể chứa code chung | `DomainException` |
| `interface` | Hợp đồng, không có trạng thái | `PricingPolicy`, `EventRepository` |

Mặc định nên đánh dấu class là `final`. Chỉ mở cho kế thừa khi có lý do (*Effective Java*, mục 19: "Design and document for inheritance or else prohibit it").

## Lỗi hay gặp

| Lỗi | Vì sao sai | Sửa |
|---|---|---|
| Getter + setter cho mọi trường | Mất đóng gói, ai cũng đổi được trạng thái | Chỉ mở hành động nghiệp vụ |
| Kế thừa chỉ để dùng lại code | Ràng buộc chặt, khó đổi | Dùng composition |
| `if (obj instanceof X)` khắp nơi | Bỏ qua đa hình | Đưa hành vi vào chính class đó |
| Class "Thần" (God class) làm mọi việc | Không đóng gói được gì | Chia theo trách nhiệm |

## Tóm tắt

- **Đóng gói**: giấu dữ liệu, chỉ mở hành động nghiệp vụ; luật nằm ở một chỗ.
- **Trừu tượng**: chỉ đưa ra điều cần biết, thường qua interface.
- **Kế thừa**: chỉ khi thật sự "là một"; mặc định dùng **composition**.
- **Đa hình**: cùng lời gọi, nhiều cách làm; thêm loại mới không sửa code cũ.

## Bài tập

1. Vì sao `Seat` không có method `setStatus`? Nếu có thì chuyện gì có thể xảy ra?
2. Thiết kế lại bằng composition: hệ thống có "vé thường", "vé VIP", "vé có đồ ăn kèm", và vé có thể vừa VIP vừa có đồ ăn.
3. Viết interface `PricingPolicy` và hai class `FixedZonePricing` (giá theo khu), `StudentPricing` (giảm 20% so với giá khu). Code gọi không được dùng `if/else` theo loại chính sách.
4. `DomainException` dùng kế thừa. Vì sao ở đây kế thừa là hợp lý?

<details>
<summary>Xem đáp án</summary>

1. Vì `setStatus` cho phép bất kỳ ai đặt trạng thái tùy ý, bỏ qua luật (ví dụ đặt `BOOKED` cho ghế chưa ai giữ, hoặc từ `BOOKED` về `HELD`). Các method `hold/confirm/release/cancel` bảo đảm chỉ có chuyển trạng thái hợp lệ.
2. Một class `Ticket` có `TicketTier tier` (STANDARD, VIP) và `Set<AddOn> addOns` (FOOD, ...). Mọi tổ hợp đều biểu diễn được mà không cần class `VipFoodTicket`.
3. ```java
   public interface PricingPolicy { Money priceOf(Seat seat, Instant at); }

   public final class FixedZonePricing implements PricingPolicy {
     public Money priceOf(Seat seat, Instant at) { return seat.zone().basePrice(); }
   }

   public final class StudentPricing implements PricingPolicy {
     private final PricingPolicy base = new FixedZonePricing();
     public Money priceOf(Seat seat, Instant at) {
       Money full = base.priceOf(seat, at);
       return new Money(full.amount().multiply(new BigDecimal("0.8")), full.currency());
     }
   }
   ```
   `StudentPricing` dùng composition (chứa một `PricingPolicy` khác). Lưu ý: với VND cần làm tròn trước khi tạo `Money`, vì `Money` không cho số lẻ.
4. Vì quan hệ "là một" thật sự và ổn định: mọi lỗi nghiệp vụ **là một** `DomainException`. Lợi ích cụ thể là tầng CLI bắt chung một loại. Lớp cha gần như không có code nên không có rủi ro "cha đổi làm hỏng con".

</details>

## Đọc thêm

- *Effective Java*, mục 15–20 (đóng gói, composition, interface)
- *Head First Design Patterns*, chương 1 (vì sao composition tốt hơn kế thừa)
- refactoring.guru: "Replace Inheritance with Delegation"
