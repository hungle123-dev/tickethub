# G4.06 — Transaction và isolation level

> Mức: 🟡 · Đọc trong: 45 phút · Học trước: M3 · Roadmap: GĐ4 "Transaction, ACID, isolation level"

## Vì sao cần?

[G0.17](../gd0-nen-tang/17-ly-thuyet-csdl.md) giới thiệu ACID. Bài này đi sâu vào chữ **I (Isolation)**: khi nhiều transaction chạy **đồng thời**, chúng ảnh hưởng nhau thế nào? Đây chính là race condition của [G0.15](../gd0-nen-tang/15-concurrency.md), nhưng ở tầng database, và là nơi TicketHub **thật sự** chặn bán trùng ghế từ M3.

## 1. Các hiện tượng bất thường

| Hiện tượng | Mô tả | Ví dụ TicketHub |
|---|---|---|
| **Dirty read** | Đọc dữ liệu transaction khác **chưa commit** (có thể bị rollback) | Thấy ghế A1 HELD, nhưng transaction kia rollback → ghế thực ra vẫn trống |
| **Non-repeatable read** | Đọc cùng một dòng hai lần, giá trị **khác nhau** | Đọc giá vé, chưa kịp tính tiền thì ban tổ chức sửa giá |
| **Phantom read** | Chạy cùng truy vấn hai lần, **tập dòng** khác nhau | Đếm 3 ghế trống, lần sau đếm còn 2 |
| **Lost update** | Hai transaction đọc–sửa–ghi cùng dòng, một bản ghi **đè mất** bản kia | Hai người cùng đọc A1 AVAILABLE, cùng ghi HELD → **bán trùng** |
| **Write skew** | Hai transaction đọc dữ liệu chung, mỗi bên ghi **dòng khác nhau**, cùng nhau phá vỡ ràng buộc | Luật "khách tối đa 8 ghế mỗi sự kiện": hai request song song mỗi cái thêm 5 ghế, mỗi bên thấy khách mới có 0 → tổng 10 |

## 2. Bốn mức isolation (chuẩn SQL)

| Mức | Dirty read | Non-repeatable | Phantom | Ghi chú PostgreSQL |
|---|---|---|---|---|
| Read Uncommitted | có thể | có thể | có thể | PostgreSQL coi như Read Committed |
| **Read Committed** | ❌ | có thể | có thể | **Mặc định** của PostgreSQL |
| Repeatable Read | ❌ | ❌ | có thể (chuẩn) | PostgreSQL: snapshot, cũng chặn phantom; lost update bị phát hiện → lỗi |
| **Serializable** | ❌ | ❌ | ❌ | Như thể chạy lần lượt; có thể ném lỗi serialization → **phải retry** |

Mức càng cao càng an toàn, nhưng **tranh chấp nhiều hơn** và nhiều transaction bị hủy phải chạy lại hơn.

### MVCC
PostgreSQL dùng **MVCC (Multi-Version Concurrency Control)**: mỗi transaction thấy một **ảnh chụp** dữ liệu; ghi tạo **phiên bản mới** của dòng thay vì ghi đè. Nhờ vậy **đọc không chặn ghi, ghi không chặn đọc**.

## 3. Read Committed không đủ cho check-then-act

```sql
-- Transaction A                         -- Transaction B
BEGIN;                                    BEGIN;
SELECT status FROM seats WHERE id=1;      SELECT status FROM seats WHERE id=1;
-- 'AVAILABLE'                            -- 'AVAILABLE'
UPDATE seats SET status='HELD' WHERE id=1;
COMMIT;                                   UPDATE seats SET status='HELD' WHERE id=1;
                                          COMMIT;   -- cả hai đều "thành công"!
```

Đây là **check-then-act** y hệt [G0.15](../gd0-nen-tang/15-concurrency.md). Ba cách sửa:

### Cách 1: cập nhật có điều kiện (nguyên tử)
```sql
UPDATE seats SET status = 'HELD', version = version + 1
WHERE event_id = 42 AND code IN ('A1', 'A2') AND status = 'AVAILABLE';
-- Kiểm tra số dòng bị ảnh hưởng: phải đúng bằng 2, nếu không thì ROLLBACK (all-or-nothing)
```
Kiểm tra và ghi trong **một câu lệnh** → database tự khóa dòng. Đơn giản và hiệu quả nhất cho TicketHub.

### Cách 2: khóa bi quan `SELECT ... FOR UPDATE`
### Cách 3: khóa lạc quan với `version`
Chi tiết cả hai ở [G4.07](07-locking-db.md).

## 4. Transaction trong Spring

```java
@Service
public class ConfirmBooking {
  @Transactional                    // mở transaction trước, commit sau, rollback khi RuntimeException
  public Booking execute(HoldId holdId) {
    Event event = events.findByHold(holdId)...;
    Booking booking = event.confirm(holdId, clock.instant());
    events.save(event);
    bookings.save(booking);         // cả hai cùng commit hoặc cùng rollback
    return booking;
  }
}
```

Lưu ý:
- Mặc định chỉ rollback với **unchecked exception**. `DomainException` là `RuntimeException` → rollback đúng.
- Hoạt động qua **proxy**: gọi từ cùng class không có tác dụng ([G3.04](../gd3-thiet-ke/04-pattern-structural.md)).
- Đổi mức: `@Transactional(isolation = Isolation.SERIALIZABLE)`.
- `readOnly = true` cho truy vấn chỉ đọc.

## 5. Giữ transaction ngắn

Transaction mở lâu = **giữ khóa lâu** = request khác chờ, connection pool cạn.

❌ **Không bao giờ** gọi dịch vụ bên ngoài (cổng thanh toán, gửi email, HTTP) **bên trong** transaction:
```java
@Transactional
void confirm(...) {
  ...
  paymentGateway.charge(...);   // ❌ 3 giây chờ mạng, khóa giữ suốt 3 giây
  mailer.send(...);             // ❌ email gửi rồi nhưng transaction rollback thì sao?
}
```
✅ Tách: transaction ngắn để ghi trạng thái; việc bên ngoài làm trước/sau, hoặc qua **outbox** + message queue ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)).

## 6. Retry khi Serializable/optimistic thất bại

Lỗi serialization (`SQLSTATE 40001`) và deadlock (`40P01`) là **bình thường** ở mức cao: retry **cả transaction** vài lần với độ trễ ngẫu nhiên tăng dần ([G4.12](12-idempotency-retry.md)).

## Trong TicketHub (M3)

- Giữ ghế: `UPDATE ... WHERE status = 'AVAILABLE'` + kiểm tra số dòng (cách 1), trong transaction Read Committed.
- Xác nhận booking: một transaction cập nhật `seats`, `holds`, chèn `bookings`, `booking_seats`.
- Ràng buộc DB làm lớp bảo vệ cuối: `UNIQUE` trong `booking_seats` cho ghế đang có booking hiệu lực (partial unique index).
- Test đồng thời với PostgreSQL thật (Testcontainers), 100 luồng giữ cùng ghế ([G5.03](../gd5-kiem-thu/03-integration-test.md)).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| `SELECT` rồi `UPDATE` dựa trên kết quả, ở Read Committed | Cập nhật có điều kiện hoặc khóa |
| Gọi API ngoài trong transaction | Tách ra; outbox |
| Bắt exception trong method `@Transactional` rồi nuốt | Transaction commit dữ liệu dở dang |
| Dùng Serializable mà không retry | Người dùng thấy lỗi ngẫu nhiên |
| Transaction bao cả request dài | Thu hẹp phạm vi |

## Tóm tắt

- Hiện tượng: dirty read, non-repeatable, phantom, lost update, write skew.
- Mức isolation: Read Committed (mặc định PG) → Repeatable Read → Serializable (an toàn nhất, cần retry).
- Check-then-act ở DB: cập nhật có điều kiện, `FOR UPDATE`, hoặc version.
- Transaction ngắn, không gọi dịch vụ ngoài bên trong.

## Bài tập

1. Viết câu SQL giữ ghế A1, A2, A3 của sự kiện 42 theo kiểu all-or-nothing. Java kiểm tra gì sau khi chạy?
2. Hiện tượng nào xảy ra: khách xem tổng tiền 1.000.000đ, bấm thanh toán, bị trừ 1.200.000đ vì giá vừa đổi?
3. Vì sao gửi email trong transaction là ý tưởng tệ (nêu 2 lý do)?

<details>
<summary>Xem đáp án</summary>

1. ```sql
   UPDATE seats SET status = 'HELD', version = version + 1
   WHERE event_id = 42 AND code IN ('A1','A2','A3') AND status = 'AVAILABLE';
   ```
   Java kiểm tra `updatedRows == 3`; nếu nhỏ hơn thì ném `SeatNotAvailableException` → transaction rollback, các ghế đã đổi trở lại AVAILABLE.
2. **Non-repeatable read** (giá đọc lúc xem khác lúc thanh toán). Cách đúng: chốt giá vào hold lúc giữ ghế, khi thanh toán dùng giá đã chốt.
3. (a) Giữ transaction và khóa lâu trong khi chờ mạng. (b) Email đã gửi nhưng transaction có thể rollback sau đó → khách nhận email xác nhận cho booking không tồn tại.

</details>

## Đọc thêm

- *Designing Data-Intensive Applications*, chương 7 (Transactions): tài liệu hay nhất về chủ đề này
- PostgreSQL docs: "Transaction Isolation"
- Spring docs: "Transaction Management"
