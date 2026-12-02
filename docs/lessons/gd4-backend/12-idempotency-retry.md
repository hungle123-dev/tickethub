# G4.12 — Idempotency, retry, timeout

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 70–90 phút · Luyện tập 1,5–2 giờ · Áp dụng SEAT-04: 1 buổi |
| **Cần biết trước** | [G0.09 Heap](../gd0-nen-tang/09-heap.md) (`Hold`, `isExpired`, xóa lười) · [G0.03 Value object, entity](../gd0-nen-tang/03-value-object-entity.md) · [G3.07 Kiến trúc phân tầng](../gd3-thiet-ke/07-kien-truc-phan-tang.md) (use case ở tầng `application`) |
| **Dùng cho** | **SEAT-04** xác nhận và hủy vé (chính) · M3 idempotency key cho REST API · M6 consumer nhận message trùng ([G4.11](11-message-queue.md)) · M7 webhook thanh toán |
| **Roadmap** | GĐ4 — "Idempotency key, retry với backoff, timeout" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích vì sao một lời gọi qua mạng có **ba** kết quả (thành công, thất bại, **không biết**), và vì sao kết quả thứ ba buộc ta phải thử lại.
2. Phân biệt **idempotent** với **safe**, và với "trả về cùng một response"; xếp loại được từng thao tác của TicketHub.
3. **Thiết kế** `confirm` idempotent cho SEAT-04 ở bản M0 (trong bộ nhớ), chọn đúng **thứ tự kiểm tra** và viết được test biên.
4. **Phát hiện** vì sao "hủy hai lần" nguy hiểm hơn "xác nhận hai lần", và sửa nó.
5. Thiết kế **idempotency key** cho HTTP API ở M3: bảng lưu, các trạng thái, mã lỗi, cách xử lý hai request trùng chạy song song.
6. Viết **retry** với exponential backoff và jitter, chọn được lỗi nào nên thử lại, đặt **timeout** và **deadline** có lý do.

## Bản đồ bài học

```
 1. Bài toán: "không biết" ──► 2. Idempotent là gì ──► 3. Bốn cách làm cho idempotent
                                                                │
 6. Idempotency key (M3) ◄── 5. Hủy hai lần ◄── 4. Confirm hai lần, từng bước
        │
        ▼
 7. Timeout ──► 8. Retry: backoff, jitter, giới hạn ──► 9. Luyện tập
                                                             │
     13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Áp dụng SEAT-04
```

---

## 1. Bài toán: khi bạn **không biết** việc đã xong hay chưa

### 1.1. Tình huống ở M0: gõ lệnh hai lần

20:03 tối 01/03/2027, khách `u1` đang giữ ghế A1, A2 của **Rock Night** bằng lượt giữ `h-1` (hết hạn lúc 20:10). Họ gõ:

```
> booking confirm h-1
```

Terminal đứng hình vài giây (máy đang chạy nặng). Khách sốt ruột, nhấn mũi tên lên rồi Enter thêm lần nữa. Hoặc đơn giản hơn: họ chạy lại một script có sẵn lệnh confirm. **Lệnh confirm chạy hai lần với cùng `h-1`.**

Acceptance criteria của [SEAT-04](../../TicketHub-M0-Backlog.md#seat-04--xác-nhận-đặt-vé--hủy-vé--p0--3-sp) nói rõ:

> Confirm hai lần cùng một hold không tạo hai booking (**idempotent**).

### 1.2. Tình huống ở M3: mạng đứt đúng lúc

Ở M3, TicketHub thành REST API. Chuyện sau xảy ra hằng ngày với mọi hệ thống thật:

```
Trình duyệt                       Server TicketHub                 Database
    │  POST /bookings {h-1}             │                              │
    │──────────────────────────────────►│  tạo booking b-1             │
    │                                   │─────────────────────────────►│ COMMIT ✓
    │        ✗ wifi rớt, phản hồi       │                              │
    │ ◄ ─ ─ ─ ─ 201 Created ─ ─ ─ ─ ─ ─ │  (gói tin không tới nơi)     │
    │                                   │                              │
    │  (chờ 10 giây... timeout)         │                              │
    │  Khách bấm "Thanh toán" lần nữa   │                              │
    │  POST /bookings {h-1}             │                              │
    │──────────────────────────────────►│  ??? tạo b-2 ???             │
```

Ở góc nhìn của trình duyệt, request đầu **không thành công cũng không thất bại**. Nó chỉ **không biết**. Server có thể:

- chưa nhận được request (gói tin đi đã mất),
- đã nhận, đang xử lý dở,
- đã xử lý xong, chỉ có phản hồi bị mất (trường hợp trong hình).

Từ phía client, **ba trường hợp này trông y hệt nhau**: chờ mãi không thấy gì.

### 1.3. Ví dụ đời thường: gọi điện đặt bàn

Bạn gọi nhà hàng đặt bàn tối thứ Bảy. Nhân viên vừa nói "Dạ vâng, em ghi..." thì rớt sóng. Bạn không biết họ đã ghi chưa. Gọi lại thì sao?

- Nếu nhà hàng **ghi theo số điện thoại**: "Anh đặt rồi ạ, bàn số 5 lúc 19:00." Gọi lại bao nhiêu lần cũng chỉ có một bàn.
- Nếu nhà hàng **ghi mỗi cuộc gọi thành một dòng mới**: bạn có hai bàn, và một bàn bỏ trống tối hôm đó.

Cách thứ nhất là **idempotent**: lặp lại thao tác không đổi kết quả. Số điện thoại đóng vai trò **khóa** nhận diện "đây là cùng một ý định".

### 1.4. Ba cách "ngây thơ" và vì sao hỏng

| Cách | Làm gì | Vì sao hỏng |
|---|---|---|
| A. Không bao giờ thử lại | Lỗi thì báo lỗi, khách tự lo | Trường hợp "server chưa nhận được" mất đơn oan. Ở M3, với mạng di động, chuyện này không hiếm |
| B. Thử lại mù | Lỗi hay timeout thì gửi lại y nguyên | Trường hợp "đã xử lý xong" bị làm **lần hai**: hai booking, trừ tiền hai lần |
| C. Client hỏi trước "đã có chưa?" rồi mới gửi | `GET` trước, `POST` sau | Giữa lúc hỏi và lúc gửi, request cũ có thể vừa xử lý xong. Đây là lỗi **check-then-act** bạn đã gặp ở [G0.15](../gd0-nen-tang/15-concurrency.md) |

Lối ra là: **làm cho thao tác idempotent ở phía server, rồi client cứ việc thử lại.** Hai nửa này đi cùng nhau. Retry mà không idempotent thì nguy hiểm. Idempotent mà không retry thì vẫn mất đơn khi gặp lỗi tạm thời.

> 💬 **Nói thật về M0:** CLI chạy trong một process, không có mạng, nên kịch bản "phản hồi bị mất" chưa xảy ra. Nhưng kịch bản "chạy lệnh hai lần" thì có, và backlog yêu cầu xử lý nó. Quan trọng hơn: thiết kế bạn làm ở SEAT-04 (mỗi hold sinh tối đa một booking) sẽ trở thành ràng buộc `UNIQUE (hold_id)` ở M3. Học kỹ bây giờ là đỡ phải làm lại sau.

---

## 2. Idempotent chính xác là gì?

### 2.1. Định nghĩa

> Một thao tác là **idempotent** nếu thực hiện nó **một lần hay nhiều lần** (với cùng đầu vào) đều để lại **cùng một trạng thái** cho hệ thống.

Trong toán học: `f(f(x)) = f(x)`. Ví dụ `abs(abs(-5)) = abs(-5) = 5`.

Hai ví dụ đời thường để phân biệt:

| Idempotent | Không idempotent |
|---|---|
| Nút gọi thang máy: bấm 5 lần, thang vẫn đến một lần | Chuyển khoản 100 nghìn: bấm 5 lần, mất 500 nghìn |
| Công tắc có hai nút "Bật" và "Tắt": bấm "Bật" mấy lần đèn cũng chỉ sáng | Công tắc **đảo** (bấm là đổi trạng thái): bấm hai lần thì đèn tắt |

Quy luật rút ra: **gán giá trị tuyệt đối** thường idempotent, **thay đổi tương đối** thường không.

| Thao tác | Idempotent? | Vì sao |
|---|---|---|
| `seat.status = BOOKED` | ✅ | Gán lần hai vẫn là `BOOKED` |
| `balance = balance - 100` | ❌ | Mỗi lần trừ thêm 100 |
| `set.add(u1)` | ✅ | Set không chứa trùng |
| `list.add(u1)` | ❌ | List thêm một phần tử mới mỗi lần |
| `bookings.save(new Booking(...))` với ID mới mỗi lần | ❌ | Mỗi lần thêm một booking |
| `map.put(holdId, bookingId)` | ✅ | Cùng khóa, cùng giá trị |

### 2.2. Ba điều hay bị hiểu nhầm

**Nhầm 1: "Idempotent nghĩa là lần hai trả về y hệt lần một."**

Không hẳn. Định nghĩa nói về **trạng thái**, không nói về **phản hồi**. `DELETE /bookings/b-1` lần đầu trả `204 No Content`, lần hai có thể trả `404 Not Found`. Trạng thái sau hai lần vẫn như sau một lần (b-1 không còn), nên `DELETE` vẫn idempotent.

Tuy vậy, với thao tác **tạo ra thứ gì đó** (confirm, thanh toán), ta thường muốn mạnh hơn: lần hai trả **đúng kết quả của lần một** (cùng `bookingId`). Lý do ở mục 4.4: client cần biết kết quả để đi tiếp.

**Nhầm 2: "Idempotent thì chống được mọi trùng lặp."**

Idempotent chỉ gộp các lần lặp của **cùng một ý định**. Hai ý định khác nhau mà nội dung giống nhau thì **không được** gộp. Ví dụ: 20:00 khách `u1` giữ A1, A2 rồi để hết hạn vì chưa đủ tiền. 20:30 họ nạp tiền xong và giữ lại đúng A1, A2. Hai request `POST /holds {A1, A2}` giống hệt nhau từng byte, nhưng là **hai lần giữ thật**. Vì vậy ta không chống trùng bằng cách "băm nội dung request rồi so". Ta cần một **khóa nhận diện ý định**: `holdId`, hoặc idempotency key do client sinh.

**Nhầm 3: "Ném lỗi ở lần hai là đủ idempotent."**

`Seat.hold()` trong code hiện tại ném `SeatNotAvailableException` khi gọi lần hai. Trạng thái không đổi, nên **về mặt trạng thái** nó idempotent. Nhưng client nhận lỗi "ghế không còn trống" và **không phân biệt được** "chính mình đã giữ rồi" với "người khác giữ mất rồi". Với thao tác người dùng có thể lặp lại (confirm, cancel), hãy thiết kế để lần lặp lại nhận được câu trả lời **có ích**, không chỉ "không làm hỏng gì".

### 2.3. Safe và idempotent trong HTTP

RFC 9110 (mục 9.2) định nghĩa hai tính chất của phương thức HTTP:

- **Safe:** chỉ đọc, không có ý định đổi trạng thái server.
- **Idempotent:** gửi nhiều lần có cùng hiệu ứng như gửi một lần.

| Phương thức | Safe | Idempotent | Ví dụ TicketHub (M3) |
|---|---|---|---|
| `GET`, `HEAD`, `OPTIONS` | ✅ | ✅ | `GET /events/evt42/seats` xem sơ đồ ghế |
| `PUT` | ❌ | ✅ | `PUT /events/evt42` thay toàn bộ thông tin sự kiện |
| `DELETE` | ❌ | ✅ | `DELETE /holds/h-1` nhả lượt giữ |
| `POST` | ❌ | ❌ | `POST /holds`, `POST /bookings` |
| `PATCH` | ❌ | ❌ (tùy cách viết) | `PATCH /events/evt42 {"name": ...}` |

Lưu ý: đây là **lời hứa của giao thức**, không phải phép màu. Nếu bạn viết `PUT` mà bên trong cộng dồn số lượng, nó không còn idempotent nữa, và mọi proxy hay thư viện client tự thử lại `PUT` sẽ gây lỗi. Ngược lại, `POST` **không tự idempotent**, nên muốn thử lại an toàn phải thiết kế thêm (mục 6).

> ✅ **Tự kiểm tra 2:** thao tác nào idempotent? (a) `expireHolds(now)` gọi hai lần với cùng `now`; (b) `waitlist.join(u1)` khi hàng chờ là `Queue` không kèm `Set`; (c) gửi email xác nhận; (d) `Seat.release()` gọi hai lần.
> <details><summary>Đáp án</summary>(a) ✅ Lần hai không còn hold nào hết hạn để nhả, trả danh sách rỗng (test số 5 trong bài heap). (b) ❌ u1 đứng hai chỗ trong hàng; SEAT-07 thêm <code>Set</code> chính là để chặn điều này. (c) ❌ Khách nhận hai email; phải chống trùng bằng khóa (xem G4.11). (d) Về trạng thái thì lần hai không đổi gì, vì nó ném <code>InvalidSeatTransitionException</code> (HELD → AVAILABLE chỉ đi được một lần). Nhưng nếu giữa hai lần gọi, ghế đã bị người khác giữ (AVAILABLE → HELD), thì lần gọi thứ hai sẽ <b>nhả ghế của người khác</b>. Mục 5 mổ xẻ đúng kiểu lỗi này.</details>

---

## 3. Bốn cách làm một thao tác thành idempotent

Hầu hết thiết kế idempotent trong thực tế là một (hoặc vài) trong bốn kỹ thuật sau.

### 3.1. Khóa tự nhiên (natural key)

Thao tác đã có sẵn một định danh **nghiệp vụ** sao cho "một định danh, tối đa một kết quả".

TicketHub: **một hold sinh tối đa một booking**. `holdId` chính là khóa idempotency tự nhiên của `confirm`. Không cần client gửi thêm gì.

### 3.2. Chuyển trạng thái có điều kiện

Chỉ làm khi đối tượng đang ở đúng trạng thái mong đợi; nếu đã ở trạng thái đích thì coi như xong.

```
cancel(b-1):  nếu b-1 đang CONFIRMED → hủy, trả ghế
              nếu b-1 đã CANCELLED   → không làm gì (đã xong từ trước)
```

Đây là ý của **compare-and-set** (CAS) bạn gặp ở CONC-03: "đổi từ A sang B, **chỉ khi** giá trị hiện tại vẫn là A". Ở M3 nó thành câu SQL `UPDATE bookings SET status = 'CANCELLED' WHERE id = ? AND status = 'CONFIRMED'` rồi kiểm tra số dòng bị ảnh hưởng.

### 3.3. Khóa do client sinh (idempotency key)

Khi thao tác **không có** khóa tự nhiên (tạo hold mới, thanh toán), client sinh một ID duy nhất (thường là UUID) cho **mỗi ý định**, gửi kèm request, và **dùng lại đúng ID đó** khi thử lại. Server nhớ "key này đã xử lý, kết quả là X". Mục 6 đi sâu.

### 3.4. Ràng buộc duy nhất ở tầng lưu trữ

Lớp bảo vệ cuối cùng, kể cả khi code ở trên có bug hoặc hai request chạy song song: `UNIQUE (hold_id)` trên bảng `bookings`. Request thứ hai cố `INSERT` sẽ bị database từ chối.

| Kỹ thuật | Dùng khi | Ví dụ TicketHub | Mốc |
|---|---|---|---|
| Khóa tự nhiên | Nghiệp vụ có sẵn "1 → tối đa 1" | `confirm(holdId)` | M0 |
| Chuyển trạng thái có điều kiện | Thao tác đổi trạng thái | `cancel(bookingId)` | M0 |
| Idempotency key | Tạo mới, không có khóa tự nhiên | `POST /holds`, thanh toán | M3, M7 |
| Ràng buộc duy nhất | Luôn luôn, làm lưới an toàn | `UNIQUE (hold_id)` | M3 |

---

## 4. Confirm hai lần: đi từng bước

Phần này dùng **bản thu nhỏ**, không phải code thật của TicketHub, để bạn thấy lỗi xảy ra thế nào. Thiết kế thật ở mục 10.

Trạng thái ban đầu (`T0` = 20:00):

```
Ghế:     A1 = HELD   A2 = HELD   A3 = AVAILABLE
Hold:    h-1 { seats: A1, A2, expiresAt: 20:10, status: ACTIVE }
Booking: (chưa có)
```

### 4.1. Bản ngây thơ 1: không kiểm tra gì

```java
Booking confirm(HoldId holdId, Instant now) {
  Hold hold = holds.get(holdId);
  Booking booking = new Booking(newBookingId(), holdId, hold.seats());
  bookings.save(booking);                       // (1) tạo booking trước
  hold.seats().forEach(c -> seat(c).confirm()); // (2) rồi mới đổi trạng thái ghế
  hold.markConfirmed();
  return booking;
}
```

| Bước | Hành động | Ghế | Hold h-1 | Booking |
|---|---|---|---|---|
| 0 | Ban đầu | A1 H, A2 H | ACTIVE | — |
| 1 | `confirm(h-1)` lúc 20:03, dòng (1) | A1 H, A2 H | ACTIVE | **b-1** |
| 2 | dòng (2) | A1 **B**, A2 **B** | ACTIVE | b-1 |
| 3 | `markConfirmed` | A1 B, A2 B | **CONFIRMED** | b-1 |
| 4 | `confirm(h-1)` lần hai, dòng (1) | A1 B, A2 B | CONFIRMED | b-1, **b-2** ✗ |
| 5 | dòng (2): `A1.confirm()` trên ghế BOOKED | ném `InvalidSeatTransitionException` | CONFIRMED | b-1, **b-2 vẫn còn** ✗ |

Hai lỗi cùng lúc: **b-2 đã được lưu** trước khi exception ném ra, và khách nhận thông báo khó hiểu "Ghế A1 không thể chuyển từ BOOKED sang BOOKED".

Bạn có thể nói: "Thì đảo dòng (1) và (2), để ghế ném lỗi trước khi tạo booking." Đúng là khi đó không có b-2. Nhưng tính đúng đắn giờ **phụ thuộc tình cờ vào thứ tự hai dòng code**. Người sau refactor đảo lại là lỗi quay về, và không test nào báo nếu bạn chưa viết test "confirm hai lần". Khách thì vẫn nhận thông báo lỗi khó hiểu cho một thao tác **đã thành công**.

### 4.2. Bản ngây thơ 2: kiểm tra hết hạn trước

Ai đó sửa lại cho "đúng nghiệp vụ":

```java
Booking confirm(HoldId holdId, Instant now) {
  Hold hold = holds.get(holdId);
  if (hold.isExpired(now)) {
    throw new HoldExpiredException(holdId);    // kiểm tra hết hạn trước
  }
  if (hold.status() == CONFIRMED) {
    return bookingOf(hold);                    // rồi mới kiểm tra đã xác nhận chưa
  }
  // ... tạo booking như bình thường
}
```

Thử với dòng thời gian này:

| Lúc | Hành động | Kết quả |
|---|---|---|
| 20:03 | `confirm(h-1)` | Tạo b-1, A1 A2 thành BOOKED ✓ |
| 20:15 | Khách mở lại terminal, chạy lại script có `confirm(h-1)` | `isExpired(20:15)` đúng (20:15 ≥ 20:10) → **"Lần giữ h-1 đã hết hạn"** ✗ |

Khách **đã có vé**, nhưng hệ thống bảo lượt giữ hết hạn. Họ hoảng, gọi tổng đài, hoặc tệ hơn: giữ ghế khác và mua thêm lần nữa.

Lỗi nằm ở **thứ tự kiểm tra**. Một hold đã `CONFIRMED` thì thời điểm hết hạn **không còn ý nghĩa** gì nữa: việc giữ ghế đã hoàn thành nhiệm vụ. Câu hỏi "đã xong chưa?" phải được hỏi **trước** câu hỏi "còn kịp không?".

### 4.3. Bản đúng: thứ tự kiểm tra

```
confirm(holdId, now):
  1. hold không tồn tại             → lỗi "không tìm thấy lượt giữ"
  2. hold đã CONFIRMED              → trả lại booking cũ (phát lại kết quả)
  3. hold đã EXPIRED, hoặc hết hạn  → HoldExpiredException
  4. còn lại (ACTIVE, còn hạn)      → đổi ghế sang BOOKED, tạo booking,
                                      đánh dấu hold CONFIRMED và nhớ bookingId
```

Chạy lại các dòng thời gian ở trên:

| Lúc | Hành động | Nhánh | Kết quả |
|---|---|---|---|
| 20:03 | `confirm(h-1)` | 4 | Tạo b-1, nhớ `h-1 → b-1` |
| 20:03 | `confirm(h-1)` | 2 | Trả **b-1**, không tạo gì |
| 20:15 | `confirm(h-1)` | 2 | Trả **b-1** (không phải HoldExpired) |
| 20:10 | `confirm(h-2)`, h-2 hết hạn 20:10, chưa ai gọi `expireHolds` | 3 | `HoldExpiredException` (biên: đúng phút hết hạn là hết hạn, như bài heap) |

Nhánh 3 kiểm tra **cả** `status == EXPIRED` **lẫn** `isExpired(now)`. Nhờ đó confirm vẫn đúng dù use case quên gọi `expireHolds` trước, hoặc gọi nó với một `now` cũ hơn.

### 4.4. Vì sao lần hai nên trả **cùng booking**, không chỉ "không tạo thêm"?

Ba lựa chọn cho lần confirm thứ hai:

| Lựa chọn | Khách thấy gì | Đánh giá |
|---|---|---|
| A. Trả lại booking b-1 | "Đã xác nhận trước đó. Mã đặt vé: b-1" | Client đi tiếp được (in vé, sang bước thanh toán ở M3). **Chọn** |
| B. Ném `HoldAlreadyConfirmedException` | "Lượt giữ đã được xác nhận" | Không tạo trùng, nhưng client **mất** mã booking nếu phản hồi lần một bị rớt. Ở M3, client phải gọi thêm API để tìm lại |
| C. Không làm gì, không báo gì | Không có gì | Client không biết thành công hay không. Loại |

Lựa chọn A biến confirm thành thao tác mà client **cứ việc gọi lại khi không chắc**, và lần nào cũng nhận đủ thông tin để đi tiếp. Đây chính là thứ ta cần ở M3, khi phản hồi có thể bị mất trên đường về.

> ✅ **Tự kiểm tra 4:** Ở nhánh 2, vì sao phải **ghi nhớ** `bookingId` vào hold (hoặc tra được booking theo `holdId`), mà không tạo lại một đối tượng `Booking` mới có cùng nội dung?
> <details><summary>Đáp án</summary>Vì booking là <b>entity</b>: danh tính của nó là <code>BookingId</code>, không phải nội dung. Tạo đối tượng mới, dù cùng ghế cùng khách, là tạo một booking khác với mã khác. Khách sẽ có hai mã đặt vé cho cùng một lần mua; sau này hủy một mã thì mã kia vẫn còn. "Phát lại kết quả" nghĩa là trả lại <b>đúng</b> thứ đã tạo, nên phải có chỗ nhớ <code>h-1 → b-1</code>.</details>

---

## 5. Hủy hai lần: lỗi im lặng nguy hiểm hơn

Confirm hai lần ít ra còn ném exception để ta thấy. Hủy hai lần với code ngây thơ thì **không báo lỗi gì** mà vẫn làm hỏng dữ liệu của **người khác**.

```java
void cancelNaive(BookingId id) {
  Booking b = bookings.get(id);
  b.seats().forEach(c -> seat(c).cancel());    // BOOKED → AVAILABLE
  b.markCancelled();
}
```

Dòng thời gian (đã chạy thử bằng bản thu nhỏ ở Bài 2, mục 9):

| Bước | Ai | Hành động | Ghế A1 | b-1 (của u1) | b-2 (của u2) |
|---|---|---|---|---|---|
| 0 | u1 | đã mua A1 | BOOKED | CONFIRMED | — |
| 1 | u1 | `cancel(b-1)` | **AVAILABLE** | CANCELLED | — |
| 2 | u2 | giữ A1, xác nhận | **BOOKED** | CANCELLED | CONFIRMED |
| 3 | u1 | chạy lại `cancel(b-1)` (gõ lại lệnh cũ) | `A1.cancel()`: BOOKED → **AVAILABLE**, không lỗi! | CANCELLED | **CONFIRMED** ✗ |

Sau bước 3: b-2 vẫn ghi `CONFIRMED` nhưng ghế A1 lại `AVAILABLE`. Người thứ ba có thể giữ và mua A1. **Một ghế, hai vé hợp lệ.** Đây chính là lỗi "bán trùng" mà cả dự án TicketHub được dựng lên để chống.

Vì sao `Seat` không chặn được? Vì nhìn từ `Seat`, bước 3 hoàn toàn hợp lệ: ghế đang `BOOKED`, ai đó gọi `cancel()`. `Seat` không biết lần `BOOKED` này thuộc về b-2 chứ không phải b-1. Thông tin "đã hủy rồi" nằm ở **booking**, nên phải kiểm tra ở booking:

```
cancel(bookingId):
  1. booking không tồn tại     → lỗi "không tìm thấy booking"
  2. booking đã CANCELLED      → không làm gì, báo "đã hủy trước đó"
  3. booking CONFIRMED         → trả ghế, đánh dấu CANCELLED
```

Bài học tổng quát: **idempotency phải được kiểm tra ở đối tượng mang danh tính của thao tác** (booking b-1), không phải ở tài nguyên dùng chung (ghế A1), vì tài nguyên dùng chung có thể đã đổi chủ giữa hai lần gọi.

> 💬 Đây cũng là lý do bảng thuật ngữ nói "một lần giữ chỉ được xác nhận **một lần**" mà không nói "một ghế chỉ được xác nhận một lần": một ghế được bán đi bán lại nhiều lần qua các vòng hủy và mua.

---

## 6. Idempotency key cho HTTP API (M3)

### 6.1. Vì sao khóa tự nhiên không đủ

`confirm` có `holdId`. Nhưng `POST /holds` (giữ A1, A2) thì **tạo mới** một hold, chưa có ID nào để làm khóa. Thử lại mù sẽ ra sao?

```
Client                                  Server
  │ POST /holds {A1, A2}                   │ tạo h-7, A1 A2 → HELD   ✓
  │ ◄ ─ ─ ─ ─ ─ 201 {h-7} bị mất ─ ─ ─ ─ ─ │
  │ (timeout, thử lại)                      │
  │ POST /holds {A1, A2}                   │ A1 đang HELD → 409 Conflict
  │ ◄────── 409 "Ghế A1 không còn trống" ──│
```

Khách nhận "ghế không còn trống" cho **chính ghế mình vừa giữ**. Họ không biết mã `h-7`, nên không confirm được. A1, A2 bị khóa vô ích **10 phút** cho tới khi h-7 hết hạn. Lúc mở bán Rock Night, 10 phút là đủ để mất khách.

### 6.2. Giao thức

Client sinh một **UUID cho mỗi ý định** (một lần bấm "Giữ ghế"), gửi trong header, và **dùng lại đúng UUID đó** cho mọi lần thử lại của ý định ấy:

```http
POST /holds HTTP/1.1
Idempotency-Key: 6f1c2a9e-8f3b-4b6a-9c1e-2d7a5e4b3c10
Content-Type: application/json

{ "eventId": "evt42", "seats": ["A1", "A2"] }
```

Header `Idempotency-Key` được Stripe và nhiều cổng thanh toán dùng từ lâu, và đang được chuẩn hóa trong bản nháp IETF *draft-ietf-httpapi-idempotency-key-header*.

Server xử lý theo sơ đồ:

```
nhận request (customer, key, body)
        │
        ▼
 đã có bản ghi (customer, key)? ──── chưa ───► ghi bản ghi IN_PROGRESS + hash(body)
        │ có                                         │
        ▼                                            ▼
 hash(body) khớp không? ── không ──► 422           xử lý nghiệp vụ
        │ khớp                                       │
        ▼                                            ▼
 trạng thái? ── IN_PROGRESS ──► 409               lưu COMPLETED + status + body phản hồi
        │ COMPLETED                                  │
        ▼                                            ▼
 trả lại ĐÚNG phản hồi đã lưu                 trả phản hồi
```

| Tình huống | Phản hồi | Lý do |
|---|---|---|
| Key mới | Xử lý bình thường | Lần đầu |
| Key đã xong, body giống | **Phát lại** phản hồi cũ (cùng `201`, cùng `h-7`) | Đây là lần thử lại |
| Key đang xử lý dở | `409 Conflict` | Hai request cùng key chạy song song; client chờ rồi thử lại |
| Key đã dùng, body **khác** | `422 Unprocessable Content` | Client dùng sai key (bug phía client), server không được đoán ý |

(Mã 409 và 422 theo đề xuất trong bản nháp IETF nói trên. Stripe trả lỗi loại `idempotency_error` cho trường hợp body khác.)

### 6.3. Lưu ở đâu: bảng `idempotency_keys`

```sql
CREATE TABLE idempotency_keys (
  customer_id    TEXT        NOT NULL,
  key            TEXT        NOT NULL,
  request_hash   TEXT        NOT NULL,
  status         TEXT        NOT NULL,      -- IN_PROGRESS | COMPLETED
  response_code  INT,
  response_body  JSONB,
  created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (customer_id, key)
);
```

Ba quyết định đáng chú ý:

1. **Khóa chính gồm `customer_id`.** Key chỉ có nghĩa trong phạm vi một khách. Nếu không, hai khách vô tình (hoặc cố ý) dùng cùng key sẽ nhận phản hồi của nhau, tức là **rò rỉ dữ liệu**.
2. **"Chiếm" key bằng một câu lệnh nguyên tử:** `INSERT ... ON CONFLICT (customer_id, key) DO NOTHING`. Insert được một dòng thì mình là người đầu tiên. Không được dòng nào thì đọc bản ghi cũ ra để quyết định. Đừng làm "SELECT xem có chưa, chưa có thì INSERT": giữa hai câu, request song song có thể chen vào (lại là check-then-act).
3. **Lưu kết quả trong cùng transaction với dữ liệu nghiệp vụ.** Tạo hold và cập nhật `COMPLETED` phải commit cùng nhau. Nếu tách rời, có thể xảy ra "hold đã tạo nhưng key vẫn IN_PROGRESS" (hoặc ngược lại) khi server sập giữa chừng.

Hai request trùng key đến cùng lúc:

| Thời điểm | Request R1 | Request R2 |
|---|---|---|
| t1 | `INSERT ... ON CONFLICT DO NOTHING` → 1 dòng, R1 thắng | |
| t2 | đang tạo hold... | `INSERT ...` → 0 dòng; đọc bản ghi: `IN_PROGRESS` → trả **409** |
| t3 | `COMMIT`: hold h-7 + key `COMPLETED` | |
| t4 | trả `201 {h-7}` (có thể bị mất trên đường về) | client của R2 chờ một chút, thử lại → đọc thấy `COMPLETED` → **phát lại** `201 {h-7}` |

Bản ghi key không cần giữ mãi. Stripe cho phép xóa key sau tối thiểu 24 giờ. Thời hạn của bạn chỉ cần dài hơn **khoảng thời gian client còn có thể thử lại**.

### 6.4. Những chỗ khó mà bài này chỉ nêu tên

- **Server sập khi key đang IN_PROGRESS.** Để R2 thấy được trạng thái IN_PROGRESS (bước t2), bản ghi key phải được commit **trước** khi xử lý xong. Server chết ở giữa thì key kẹt mãi ở IN_PROGRESS. Cách thường dùng: lưu thêm thời điểm bắt đầu, coi bản ghi IN_PROGRESS quá lâu (ví dụ 1 phút) là "bị bỏ rơi" và cho phép chiếm lại. Bài viết của Brandur Leach (phần Đọc thêm) mô tả thêm kỹ thuật "recovery point" cho thao tác nhiều bước.
- **Lỗi 5xx có lưu lại không?** Stripe lưu và phát lại **cả** phản hồi lỗi 500 cho cùng key, vì không chắc thao tác lỗi đã để lại tác dụng phụ hay chưa. Một số hệ thống khác xóa bản ghi khi lỗi 5xx để client thử lại được, nhưng chỉ an toàn khi chắc chắn lỗi xảy ra **trước** mọi thay đổi (ví dụ cả transaction đã rollback). Bài tập 4 dùng cách thứ hai với giả định đó.
- **Dùng Redis thay vì bảng:** `SET idem:u1:6f1c... IN_PROGRESS NX EX 86400`. Nhanh, nhưng key nằm ở Redis còn hold nằm ở PostgreSQL: hai nơi lưu, **không có transaction chung**, nên mất tính chất ở quyết định 3. Chấp nhận được khi thao tác nghiệp vụ cũng nằm trong Redis (như giữ ghế ở [G4.10](10-caching-redis.md)), hoặc khi bạn có ràng buộc duy nhất ở DB làm lưới an toàn.

> ✅ **Tự kiểm tra 6:** Client sinh key mới cho **mỗi lần thử lại** (thay vì mỗi ý định). Chuyện gì xảy ra?
> <details><summary>Đáp án</summary>Mỗi lần thử lại là một key chưa từng thấy, server coi như request mới và xử lý lại từ đầu. Idempotency key mất hoàn toàn tác dụng: ta quay về "thử lại mù" ở mục 1.4. Key phải được sinh <b>một lần khi người dùng bấm nút</b>, lưu lại (biến trong bộ nhớ, hoặc localStorage nếu muốn sống sót qua reload trang), và gửi lại y nguyên cho mọi lần thử.</details>

---

## 7. Timeout: lời gọi nào cũng phải có hạn chót

### 7.1. Không có timeout thì sao?

Mặc định, `java.net.http.HttpClient` **không có** timeout cho request: nếu server bên kia nhận kết nối rồi im lặng, `send` sẽ chờ vô hạn.

Hình dung M6: API TicketHub (Spring Boot, Tomcat mặc định tối đa **200** thread xử lý request) gọi đồng bộ dịch vụ email sau mỗi lần confirm. Một tối, dịch vụ email bị treo: nhận kết nối nhưng không trả lời.

| Thời điểm | Chuyện gì xảy ra |
|---|---|
| 20:00:00 | Mở bán, 50 confirm mỗi giây. Mỗi confirm chiếm một thread, chờ email mãi mãi |
| 20:00:04 | 200 thread đều đang chờ email. **Hết thread** |
| 20:00:05 | Request **xem sơ đồ ghế**, vốn chẳng liên quan gì tới email, cũng xếp hàng không ai xử lý |
| 20:00:30 | Toàn bộ TicketHub "chết", dù chỉ một dịch vụ phụ bị treo |

Công thức đằng sau là **định luật Little**: số request đang xử lý cùng lúc = tốc độ request đến × thời gian xử lý mỗi request. 50 request/giây × 30 giây chờ = 1.500 request cùng lúc, gấp hơn 7 lần số thread có. Thời gian chờ không giới hạn thì số request treo cũng không giới hạn.

Timeout là cách **giới hạn thiệt hại**: dịch vụ email treo thì confirm báo lỗi (hoặc chuyển việc gửi email sang hàng đợi), còn phần còn lại của hệ thống vẫn sống.

### 7.2. Các loại timeout

| Loại | Giới hạn cái gì | Trong Java `HttpClient` |
|---|---|---|
| Connect timeout | Thời gian thiết lập kết nối TCP | `HttpClient.newBuilder().connectTimeout(...)` |
| Request timeout | Thời gian chờ phản hồi sau khi gửi | `HttpRequest.newBuilder(uri).timeout(...)` |
| Deadline tổng | Toàn bộ thao tác, **kể cả các lần thử lại** | Tự tính (mục 7.4) |

Database cũng cần timeout: PostgreSQL có `statement_timeout` (giới hạn thời gian một câu lệnh) và `lock_timeout` (giới hạn thời gian chờ khóa). Redis client, broker client cũng vậy. Quy tắc: **mọi lời gọi ra khỏi process đều có timeout**.

Ví dụ chạy được (đã chạy thử trên JDK 21): một "server" nhận kết nối nhưng không bao giờ trả lời.

```java
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

public class TimeoutDemo {
  public static void main(String[] args) throws Exception {
    try (ServerSocket server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
      Thread.ofVirtual().start(() -> {
        try {
          Socket s = server.accept();   // nhận kết nối rồi... im lặng
          Thread.sleep(60_000);
          s.close();
        } catch (Exception ignored) {
        }
      });

      HttpClient client = HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(1))     // tối đa 1 giây để kết nối
          .build();
      HttpRequest request = HttpRequest.newBuilder(
              URI.create("http://127.0.0.1:" + server.getLocalPort() + "/payments/p-1"))
          .timeout(Duration.ofSeconds(2))            // tối đa 2 giây chờ phản hồi
          .GET()
          .build();

      long start = System.nanoTime();
      try {
        client.send(request, HttpResponse.BodyHandlers.ofString());
      } catch (HttpTimeoutException e) {
        long ms = (System.nanoTime() - start) / 1_000_000;
        System.out.println(e.getClass().getSimpleName() + " sau khoảng " + (ms / 100 * 100)
            + " ms: " + e.getMessage());
      }
    }
  }
}
```

Kết quả:

```
HttpTimeoutException sau khoảng 2000 ms: request timed out
```

Bỏ dòng `.timeout(...)` rồi chạy lại: chương trình đứng yên cho tới khi thread "server" đóng socket sau 60 giây. Đó chính là thread bị treo ở bảng 7.1.

### 7.3. Đặt timeout bao nhiêu?

Đặt **theo số đo**, không theo cảm giác. Cách làm phổ biến: lấy **p99** (99% request nhanh hơn mức này) của dịch vụ bên kia, cộng một biên an toàn.

- Dịch vụ email có p99 = 800 ms. Timeout 2 giây: đủ rộng để request bình thường không bị cắt oan, đủ chặt để lúc dịch vụ treo, thread được giải phóng sau 2 giây thay vì vô hạn.
- Timeout 60 giây "cho chắc" gần như vô dụng: theo định luật Little, 60 giây × 50 request/giây = 3.000 request treo.
- Timeout quá chặt (bằng p50) thì một nửa request bình thường bị cắt, rồi bị thử lại, càng làm bên kia quá tải.

### 7.4. Deadline lan truyền

Một request vào TicketHub có **ngân sách thời gian** tổng, ví dụ 3 giây (quá mức đó người dùng đã bỏ đi). Mỗi lời gọi con chỉ được dùng **phần còn lại**:

```
POST /bookings, deadline 3.000 ms
 ├─ kiểm tra hold (Redis)        dùng 20 ms     → còn 2.980 ms
 ├─ ghi booking (PostgreSQL)     dùng 80 ms     → còn 2.900 ms
 └─ gọi cổng thanh toán          timeout = min(2.000, 2.900 − biên) ms
```

Nếu mỗi tầng tự đặt timeout cố định mà không trừ phần đã dùng, tầng dưới vẫn chăm chỉ làm việc cho một request mà người dùng đã bỏ đi từ lâu. Sách *Site Reliability Engineering* của Google (chương 22) gọi đây là **deadline propagation**.

### 7.5. Timeout nghĩa là "không biết", không phải "thất bại"

Đây là chỗ nhiều người sai nhất. Gọi cổng thanh toán, sau 2 giây nhận `HttpTimeoutException`. Tiền **đã trừ hay chưa?** Không biết. Cổng có thể đã trừ xong, chỉ là phản hồi chậm.

| Phản ứng sai | Phản ứng đúng |
|---|---|
| Báo khách "thanh toán thất bại", nhả ghế | Đánh dấu booking đang chờ xác minh thanh toán, rồi **hỏi lại** cổng trạng thái giao dịch, hoặc chờ webhook ([G4.02](02-openapi-grpc-graphql.md)) |
| Thử lại với giao dịch **mới** | Thử lại với **cùng** idempotency key của giao dịch cũ (cổng sẽ phát lại kết quả) |

---

## 8. Retry đúng cách

### 8.1. Lỗi nào nên thử lại?

Chỉ thử lại lỗi **tạm thời** (transient): lỗi có khả năng tự hết nếu chờ một chút.

| Loại lỗi | Ví dụ | Thử lại? |
|---|---|---|
| Mạng chập chờn | `ConnectException`, connection reset | ✅ |
| Timeout | `HttpTimeoutException` | ✅ **nếu** thao tác idempotent |
| Server quá tải, đang bảo trì | `503 Service Unavailable`, `502`, `504` | ✅ |
| Bị giới hạn tốc độ | `429 Too Many Requests` | ✅ sau thời gian `Retry-After` |
| Xung đột khóa trong DB | deadlock, serialization failure | ✅ (chạy lại cả transaction) |
| Request sai | `400`, `422` | ❌ gửi lại vẫn sai |
| Không có quyền | `401`, `403` | ❌ |
| Lỗi nghiệp vụ | `409` "ghế đã bán", `HoldExpiredException` | ❌ thử lại 100 lần ghế vẫn đã bán |
| Lỗi chung phía server | `500` | ⚠️ tùy: có thể là bug (thử lại vô ích) hoặc lỗi tạm thời |

### 8.2. Thao tác nào an toàn để thử lại?

Lỗi "nên thử lại" chỉ là điều kiện cần. Điều kiện đủ là **thao tác idempotent**.

| Thao tác TicketHub | An toàn để thử lại? | Vì sao |
|---|---|---|
| `GET /events/evt42/seats` | ✅ | Safe, chỉ đọc |
| `confirm(h-1)` sau SEAT-04 | ✅ | Khóa tự nhiên `holdId`, lần sau phát lại b-1 |
| `cancel(b-1)` sau SEAT-04 | ✅ | Chuyển trạng thái có điều kiện |
| `DELETE /holds/h-1` | ✅ | Idempotent theo HTTP, nếu cài đặt đúng (kiểm tra trạng thái hold, không dựa vào ghế) |
| `POST /holds` **không** có key | ❌ | Mục 6.1: tự khóa ghế của chính mình |
| `POST /holds` **có** `Idempotency-Key` | ✅ | Mục 6 |
| Gọi cổng thanh toán có idempotency key của cổng | ✅ | Cổng phát lại kết quả |
| Gửi email qua SMTP | ❌ | Khách nhận hai email. Dùng hàng đợi + chống trùng ([G4.11](11-message-queue.md)) |

### 8.3. Exponential backoff: chờ lâu dần

Thử lại **ngay lập tức** thường vô ích: nếu server đang quá tải, request thử lại chỉ đổ thêm dầu vào lửa. Ta chờ, và mỗi lần thất bại thì chờ **gấp đôi** lần trước, có **trần** (cap):

```
trần(lần thứ n) = min(cap, base × 2^(n−1))
```

Với `base = 100 ms`, `cap = 2 s`:

| Lần thất bại thứ | 1 | 2 | 3 | 4 | 5 | 6 | 7 |
|---|---|---|---|---|---|---|---|
| Trần chờ (ms) | 100 | 200 | 400 | 800 | 1.600 | 2.000 | 2.000 |

Vì sao gấp đôi? Vì ta không biết sự cố kéo dài bao lâu. Tăng theo cấp số nhân giúp thử lại **nhanh** khi sự cố ngắn (vài trăm ms), và **thưa** dần khi sự cố dài, để bên kia có thời gian hồi phục.

### 8.4. Jitter: đừng để mọi người thử lại cùng một lúc

Backoff một mình chưa đủ. Hình dung 20:00:00 Redis khựng lại 50 ms, **1.000 client** cùng nhận lỗi. Tất cả đều chờ đúng 100 ms, rồi cùng thử lại lúc 20:00:00.100. Rồi cùng chờ 200 ms, cùng thử lại lúc .300... Mỗi lần là một **cú đập đồng loạt** (thundering herd) vào đúng hệ thống đang yếu.

**Jitter** là thêm ngẫu nhiên vào thời gian chờ. Cách đơn giản và hiệu quả là **full jitter**: chờ một khoảng ngẫu nhiên đều trong `[0, trần)`.

Mô phỏng (đã chạy thử): 1.000 client cùng lỗi lúc t = 0, mỗi client thử lại 4 lần, đếm số request rơi vào mỗi khung 10 ms.

```
Không jitter, cao nhất trong một khung 10 ms: 1000
Full jitter, cao nhất trong một khung 10 ms:  154
Không jitter, các khung có request: 100ms=1000 300ms=1000 700ms=1000 1500ms=1000
```

Không jitter: 4 cú đập, mỗi cú 1.000 request trong cùng 10 ms. Full jitter: cùng tổng số request, nhưng đỉnh chỉ còn 154, tức **giảm khoảng 6,5 lần**.

<details>
<summary>Mã nguồn mô phỏng (để bạn tự chạy và chỉnh)</summary>

```java
import java.util.Random;

/** 1.000 client cùng lỗi lúc t = 0, mỗi client thử lại 4 lần. Đếm request mỗi khung 10 ms. */
public class JitterDemo {
  public static void main(String[] args) {
    int clients = 1000;
    int retries = 4;
    long base = 100;
    int bucketMs = 10;
    int[] noJitter = new int[400];
    int[] fullJitter = new int[400];
    Random random = new Random(7);
    for (int c = 0; c < clients; c++) {
      long t1 = 0;
      long t2 = 0;
      for (int a = 1; a <= retries; a++) {
        long ceiling = base << (a - 1);               // 100, 200, 400, 800
        t1 += ceiling;                                // không jitter: chờ đúng trần
        t2 += (long) (random.nextDouble() * ceiling); // full jitter
        noJitter[(int) (t1 / bucketMs)]++;
        fullJitter[(int) (t2 / bucketMs)]++;
      }
    }
    System.out.println("Không jitter, cao nhất trong một khung 10 ms: " + max(noJitter));
    System.out.println("Full jitter, cao nhất trong một khung 10 ms:  " + max(fullJitter));
    System.out.print("Không jitter, các khung có request: ");
    for (int i = 0; i < noJitter.length; i++) {
      if (noJitter[i] > 0) {
        System.out.print(i * bucketMs + "ms=" + noJitter[i] + " ");
      }
    }
    System.out.println();
  }

  static int max(int[] a) {
    int m = 0;
    for (int x : a) {
      m = Math.max(m, x);
    }
    return m;
  }
}
```

</details>

Bài viết "Exponential Backoff And Jitter" (AWS Architecture Blog) so sánh ba biến thể:

| Biến thể | Công thức chờ | Ghi chú |
|---|---|---|
| Full jitter | `random(0, trần)` | Đơn giản, dàn tải tốt |
| Equal jitter | `trần/2 + random(0, trần/2)` | Luôn chờ ít nhất nửa trần |
| Decorrelated jitter | `min(cap, random(base, chờ_lần_trước × 3))` | Phụ thuộc lần chờ trước |

### 8.5. Giới hạn: số lần, tổng thời gian, và chỉ ở một tầng

**Giới hạn số lần và deadline tổng.** Thử lại vô hạn biến một sự cố ngắn thành tải vĩnh viễn. Thường dùng 3–5 lần, và dừng khi hết deadline (mục 7.4) dù chưa hết số lần.

**Chỉ thử lại ở một tầng.** Giả sử request đi qua chuỗi: client → API → dịch vụ booking → dịch vụ thanh toán → database. Mỗi tầng tự thử lại, tức gọi tầng dưới tối đa 3 lần. Khi database có sự cố:

```
client gọi API:         3 lần
API gọi booking:        3 × 3 = 9 lần
booking gọi payment:    9 × 3 = 27 lần
payment gọi database:  27 × 3 = 81 lần   ← cho MỘT thao tác của người dùng
```

Đây là **retry storm**: đúng lúc database yếu nhất, nó nhận gấp 81 lần tải. Quy tắc: thử lại ở **một** tầng (thường là tầng gần nguồn nhất có đủ thông tin), các tầng khác báo lỗi nhanh lên trên.

**Tôn trọng `Retry-After`.** Với `429` hoặc `503`, server có thể gửi header `Retry-After: 30` (RFC 9110, mục 10.2.3). Khi có, hãy chờ đúng thời gian đó thay vì tự tính.

**Khi lỗi kéo dài, ngừng thử hẳn.** Nếu 50% lời gọi tới cổng thanh toán đang lỗi, mỗi request mới vẫn kiên nhẫn thử 3 lần là lãng phí. **Circuit breaker** ("cầu dao") theo dõi tỉ lệ lỗi và tạm thời từ chối ngay mọi lời gọi, rồi thỉnh thoảng thả một lời gọi thử xem bên kia hồi phục chưa. Chi tiết ở [G9.04](../gd9-system-design/04-rate-limiting-resilience.md).

### 8.6. Thư viện thật

Ở M3 bạn không tự viết vòng retry cho code production. Hai lựa chọn phổ biến trong hệ Spring:

- **Resilience4j**: các module `Retry`, `CircuitBreaker`, `TimeLimiter`, `Bulkhead`; có sẵn hàm tính backoff ngẫu nhiên theo cấp số nhân (`IntervalFunction.ofExponentialRandomBackoff`).
- **Spring Retry**: annotation `@Retryable` với cấu hình backoff.

Bạn vẫn nên **tự viết một lần** (Bài 3) để hiểu thư viện làm gì bên trong, và để biết cấu hình nào cần chỉnh.

---

## 9. Luyện tập

Viết vào file nháp **ngoài repo** và chạy bằng `java TenFile.java` (không cần Maven). Mọi kết quả mong đợi dưới đây đã được chạy thử trên JDK 21.

Quy tắc tự học như các bài trước: kẹt quá 20 phút thì mở **gợi ý**, vẫn kẹt mới mở **lời giải**. Đã mở lời giải thì xóa code, đợi 10 phút, tự viết lại.

### Bài 1: confirm idempotent (bản thu nhỏ)

Tạo `IdempotencyPractice.java`:

```java
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class IdempotencyPractice {

  enum HoldStatus { ACTIVE, CONFIRMED, EXPIRED }
  enum SeatStatus { AVAILABLE, HELD, BOOKED }
  enum BookingStatus { CONFIRMED, CANCELLED }

  static final class LabSeat {
    final String code;
    SeatStatus status = SeatStatus.AVAILABLE;
    LabSeat(String code) { this.code = code; }
    void hold()    { move(SeatStatus.AVAILABLE, SeatStatus.HELD); }
    void confirm() { move(SeatStatus.HELD, SeatStatus.BOOKED); }
    void release() { move(SeatStatus.HELD, SeatStatus.AVAILABLE); }
    void cancel()  { move(SeatStatus.BOOKED, SeatStatus.AVAILABLE); }
    private void move(SeatStatus from, SeatStatus to) {
      if (status != from) {
        throw new IllegalStateException(code + ": không thể " + status + " -> " + to);
      }
      status = to;
    }
    @Override public String toString() { return code + "=" + status; }
  }

  static final class LabHold {
    final String id;
    final List<String> seats;
    final Instant expiresAt;
    HoldStatus status = HoldStatus.ACTIVE;
    String bookingId;                       // có giá trị khi đã CONFIRMED
    LabHold(String id, List<String> seats, Instant expiresAt) {
      this.id = id; this.seats = List.copyOf(seats); this.expiresAt = expiresAt;
    }
    boolean isExpired(Instant now) { return !now.isBefore(expiresAt); }
  }

  static final class LabBooking {
    final String id;
    final String holdId;
    final List<String> seats;
    BookingStatus status = BookingStatus.CONFIRMED;
    LabBooking(String id, String holdId, List<String> seats) {
      this.id = id; this.holdId = holdId; this.seats = seats;
    }
    @Override public String toString() { return id + "(" + status + ")"; }
  }

  static final class HoldExpiredException extends RuntimeException {
    HoldExpiredException(String holdId) { super("HoldExpired: " + holdId); }
  }

  static final class BookingDesk {
    final Map<String, LabSeat> seats = new LinkedHashMap<>();
    final Map<String, LabHold> holds = new HashMap<>();
    final Map<String, LabBooking> bookings = new LinkedHashMap<>();
    private int nextBooking = 1;

    BookingDesk(String... codes) { for (String c : codes) seats.put(c, new LabSeat(c)); }

    LabHold hold(String holdId, List<String> codes, Instant expiresAt) {
      codes.forEach(c -> seats.get(c).hold());
      LabHold h = new LabHold(holdId, codes, expiresAt);
      holds.put(holdId, h);
      return h;
    }

    int bookingCount() { return bookings.size(); }

    /** Bài 1. Booking mới có id "b1", "b2"... theo nextBooking. */
    LabBooking confirm(String holdId, Instant now) { /* TODO */ return null; }

    /** Bài 2: bản ngây thơ, giữ nguyên để so sánh. */
    void cancelNaive(String bookingId) {
      LabBooking b = bookings.get(bookingId);
      b.seats.forEach(c -> seats.get(c).cancel());
      b.status = BookingStatus.CANCELLED;
    }

    /** Bài 2. Trả true nếu lần này thật sự hủy, false nếu đã hủy từ trước. */
    boolean cancel(String bookingId) { /* TODO */ return false; }
  }

  static final Instant T0 = Instant.parse("2027-03-01T13:00:00Z");
  static Instant at(int minutes) { return T0.plus(Duration.ofMinutes(minutes)); }

  static void tryRun(String label, Runnable r) {
    try {
      r.run();
      System.out.println(label + " -> OK");
    } catch (RuntimeException e) {
      System.out.println(label + " -> " + e.getMessage());
    }
  }

  public static void main(String[] args) {
    BookingDesk desk = new BookingDesk("A1", "A2", "A3");
    desk.hold("h1", List.of("A1", "A2"), at(10));
    desk.hold("h2", List.of("A3"), at(10));

    LabBooking first = desk.confirm("h1", at(3));
    LabBooking second = desk.confirm("h1", at(3));
    System.out.println("Lần 1: " + first.id + ", lần 2: " + second.id
        + ", cùng đối tượng: " + (first == second) + ", số booking: " + desk.bookingCount());
    LabBooking late = desk.confirm("h1", at(15));
    System.out.println("Xác nhận lại lúc +15 phút: " + late.id);
    tryRun("Confirm h2 lúc +10 phút", () -> desk.confirm("h2", at(10)));
    tryRun("Confirm h9", () -> desk.confirm("h9", at(1)));
    System.out.println("Ghế: " + desk.seats.values() + ", số booking: " + desk.bookingCount());
  }
}
```

**Kết quả mong đợi:**

```
Lần 1: b1, lần 2: b1, cùng đối tượng: true, số booking: 1
Xác nhận lại lúc +15 phút: b1
Confirm h2 lúc +10 phút -> HoldExpired: h2
Confirm h9 -> Không có hold h9
Ghế: [A1=BOOKED, A2=BOOKED, A3=HELD], số booking: 1
```

Để ý dòng cuối: A3 vẫn `HELD` vì bản thu nhỏ này không có `expireHolds`. Trong TicketHub thật, use case gọi `expireHolds(now)` trước nên A3 sẽ về `AVAILABLE`.

### Bài 2: hủy idempotent

Thêm vào cuối `main`:

```java
    System.out.println("--- Bài 2: bản ngây thơ ---");
    BookingDesk naive = new BookingDesk("A1");
    naive.hold("h1", List.of("A1"), at(10));
    naive.confirm("h1", at(1));                 // b1 của khách u1
    naive.cancelNaive("b1");                    // u1 hủy
    naive.hold("h2", List.of("A1"), at(12));
    naive.confirm("h2", at(3));                 // b2 của khách u2 mua lại A1
    tryRun("u1 bấm hủy b1 lần nữa", () -> naive.cancelNaive("b1"));
    System.out.println("Ghế: " + naive.seats.values() + ", b2: " + naive.bookings.get("b2"));

    System.out.println("--- Bài 2: bản idempotent ---");
    BookingDesk safe = new BookingDesk("A1");
    safe.hold("h1", List.of("A1"), at(10));
    safe.confirm("h1", at(1));
    System.out.println("Hủy lần 1: " + safe.cancel("b1"));
    safe.hold("h2", List.of("A1"), at(12));
    safe.confirm("h2", at(3));
    System.out.println("Hủy lần 2: " + safe.cancel("b1"));
    System.out.println("Ghế: " + safe.seats.values() + ", b2: " + safe.bookings.get("b2"));
```

**Kết quả mong đợi:**

```
--- Bài 2: bản ngây thơ ---
u1 bấm hủy b1 lần nữa -> OK
Ghế: [A1=AVAILABLE], b2: b2(CONFIRMED)
--- Bài 2: bản idempotent ---
Hủy lần 1: true
Hủy lần 2: false
Ghế: [A1=BOOKED], b2: b2(CONFIRMED)
```

Dòng "`-> OK`" ở bản ngây thơ là điều đáng sợ nhất: không lỗi, không cảnh báo, nhưng b2 `CONFIRMED` trong khi ghế của nó `AVAILABLE`.

<details>
<summary>💡 Gợi ý Bài 1–2</summary>

- **Bài 1:** viết đúng 4 nhánh ở mục 4.3, theo đúng thứ tự. Thông báo "Không có hold h9" dùng `IllegalArgumentException`.
- Nhánh 4: đổi ghế **trước**, tạo booking **sau**. Nếu đổi ghế ném lỗi thì chưa có booking nào được tạo.
- **Bài 2:** idempotency kiểm tra ở booking (`b.status`), không ở ghế.

</details>

<details>
<summary>🔑 Lời giải Bài 1–2</summary>

```java
LabBooking confirm(String holdId, Instant now) {
  LabHold hold = holds.get(holdId);
  if (hold == null) {
    throw new IllegalArgumentException("Không có hold " + holdId);
  }
  if (hold.status == HoldStatus.CONFIRMED) {
    return bookings.get(hold.bookingId);     // phát lại kết quả cũ
  }
  if (hold.status == HoldStatus.EXPIRED || hold.isExpired(now)) {
    throw new HoldExpiredException(holdId);
  }
  hold.seats.forEach(c -> seats.get(c).confirm());
  LabBooking b = new LabBooking("b" + nextBooking++, holdId, hold.seats);
  bookings.put(b.id, b);
  hold.status = HoldStatus.CONFIRMED;
  hold.bookingId = b.id;
  return b;
}

boolean cancel(String bookingId) {
  LabBooking b = bookings.get(bookingId);
  if (b == null) {
    throw new IllegalArgumentException("Không có booking " + bookingId);
  }
  if (b.status == BookingStatus.CANCELLED) {
    return false;                           // đã hủy rồi: không làm gì thêm
  }
  b.seats.forEach(c -> seats.get(c).cancel());
  b.status = BookingStatus.CANCELLED;
  return true;
}
```

**Vì sao `confirm` đổi ghế trước khi tạo booking?** Nếu một ghế không ở `HELD` (do bug ở chỗ khác), `seats.get(c).confirm()` ném lỗi trước khi có booking nào được lưu. Nhưng để ý: nếu hold có 2 ghế và ghế **thứ hai** ném lỗi, ghế thứ nhất **đã** thành `BOOKED`. Bản thu nhỏ chấp nhận điều này; code thật nên kiểm tra mọi ghế trước rồi mới đổi (giống all-or-nothing ở SEAT-03).

</details>

### Bài 3: tự viết `Retrier` với backoff và full jitter

Tạo `RetryPractice.java`. Phần cần viết là `backoff` và `call`.

```java
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.function.Predicate;

public class RetryPractice {

  static final class TransientException extends RuntimeException {
    TransientException(String m) { super(m); }
  }

  static final class BusinessException extends RuntimeException {
    BusinessException(String m) { super(m); }
  }

  /** Cách "ngủ", tách ra để test không phải chờ thật (giống inject Clock ở SEAT-03). */
  interface Sleeper {
    void sleep(Duration d) throws InterruptedException;
  }

  record RetryPolicy(int maxAttempts, Duration base, Duration cap) {}

  static final class Retrier {
    private final RetryPolicy policy;
    private final Predicate<Exception> retryable;
    private final Sleeper sleeper;
    private final Random random;

    Retrier(RetryPolicy policy, Predicate<Exception> retryable, Sleeper sleeper, Random random) {
      this.policy = policy; this.retryable = retryable; this.sleeper = sleeper; this.random = random;
    }

    /** Full jitter: chờ ngẫu nhiên trong [0, min(cap, base * 2^(attempt-1))). */
    Duration backoff(int attempt) { /* TODO */ return Duration.ZERO; }

    /**
     * Gọi action; lỗi thuộc loại retryable thì chờ backoff(attempt) rồi thử lại,
     * tối đa maxAttempts lần GỌI (tính cả lần đầu). In mỗi lần chờ theo mẫu:
     * "  lần 1 lỗi (503), chờ 72 ms"
     */
    <T> T call(Callable<T> action) throws Exception { /* TODO */ return null; }
  }

  public static void main(String[] args) throws Exception {
    List<Duration> slept = new ArrayList<>();
    Sleeper fake = slept::add;                         // không ngủ thật, chỉ ghi lại
    RetryPolicy policy = new RetryPolicy(5, Duration.ofMillis(100), Duration.ofSeconds(2));
    Retrier retrier = new Retrier(policy, e -> e instanceof TransientException, fake, new Random(42));

    System.out.println("Tình huống 1: lỗi tạm thời 3 lần rồi thành công");
    int[] calls = {0};
    String result = retrier.call(() -> {
      calls[0]++;
      if (calls[0] <= 3) throw new TransientException("503");
      return "OK";
    });
    System.out.println("  kết quả: " + result + " sau " + calls[0] + " lần gọi, đã chờ " + slept);

    System.out.println("Tình huống 2: lỗi nghiệp vụ, không thử lại");
    calls[0] = 0;
    try {
      retrier.call(() -> { calls[0]++; throw new BusinessException("409 ghế đã bán"); });
    } catch (BusinessException e) {
      System.out.println("  bỏ cuộc ngay: " + e.getMessage() + ", số lần gọi: " + calls[0]);
    }

    System.out.println("Tình huống 3: lỗi tạm thời mãi");
    calls[0] = 0;
    try {
      retrier.call(() -> { calls[0]++; throw new TransientException("timeout"); });
    } catch (TransientException e) {
      System.out.println("  hết lượt: " + e.getMessage() + ", số lần gọi: " + calls[0]);
    }
  }
}
```

**Kết quả mong đợi.** Các số ms chỉ khớp đúng nếu bạn tính thời gian chờ bằng `(long) (random.nextDouble() * trần)` với `Random(42)`. Cách tính khác thì ra số khác, nhưng **mỗi số phải nhỏ hơn trần** tương ứng (100, 200, 400, 800):

```
Tình huống 1: lỗi tạm thời 3 lần rồi thành công
  lần 1 lỗi (503), chờ 72 ms
  lần 2 lỗi (503), chờ 136 ms
  lần 3 lỗi (503), chờ 123 ms
  kết quả: OK sau 4 lần gọi, đã chờ [PT0.072S, PT0.136S, PT0.123S]
Tình huống 2: lỗi nghiệp vụ, không thử lại
  bỏ cuộc ngay: 409 ghế đã bán, số lần gọi: 1
Tình huống 3: lỗi tạm thời mãi
  lần 1 lỗi (timeout), chờ 27 ms
  lần 2 lỗi (timeout), chờ 133 ms
  lần 3 lỗi (timeout), chờ 361 ms
  lần 4 lỗi (timeout), chờ 295 ms
  hết lượt: timeout, số lần gọi: 5
```

Để ý tình huống 3: 5 lần **gọi** nhưng chỉ 4 lần **chờ**. Sau lần gọi cuối thất bại thì ném lỗi luôn, chờ thêm là vô ích.

<details>
<summary>💡 Gợi ý Bài 3</summary>

- `backoff`: `1L << (attempt - 1)` là 2^(attempt−1). Lấy `Math.min` với `cap` **trước** khi nhân ngẫu nhiên.
- `call`: vòng `for (int attempt = 1; ; attempt++)` với `try/catch (Exception e)`. Ném lại ngay nếu `!retryable.test(e)` **hoặc** `attempt == maxAttempts`.

</details>

<details>
<summary>🔑 Lời giải Bài 3</summary>

```java
Duration backoff(int attempt) {
  long ceiling = Math.min(policy.cap().toMillis(),
      policy.base().toMillis() * (1L << (attempt - 1)));
  return Duration.ofMillis((long) (random.nextDouble() * ceiling));
}

<T> T call(Callable<T> action) throws Exception {
  for (int attempt = 1; ; attempt++) {
    try {
      return action.call();
    } catch (Exception e) {
      if (!retryable.test(e) || attempt == policy.maxAttempts()) {
        throw e;                       // lỗi vĩnh viễn, hoặc đã hết lượt
      }
      Duration wait = backoff(attempt);
      System.out.println("  lần " + attempt + " lỗi (" + e.getMessage() + "), chờ "
          + wait.toMillis() + " ms");
      sleeper.sleep(wait);
    }
  }
}
```

**Bẫy tràn số:** với `attempt` lớn (ví dụ 64), `1L << 63` thành số âm và `base * 2^n` tràn. Code trên an toàn vì `maxAttempts` nhỏ; nếu cho cấu hình tùy ý, hãy chặn số mũ (ví dụ `Math.min(attempt - 1, 30)`).

**Mở rộng:** thêm tham số `Duration deadline` và một `Clock`; trước khi chờ, nếu `now + wait` vượt deadline thì ném lỗi luôn (mục 7.4).

</details>

### Bài 4: idempotency key store (mô phỏng M3 bằng Java thuần)

Chưa có HTTP, ta mô phỏng phần lõi bằng một `Map`. Tạo `IdempotencyKeyPractice.java`:

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.Supplier;

public class IdempotencyKeyPractice {

  record Response(int status, String body) {}

  enum State { IN_PROGRESS, COMPLETED }

  record Record(String requestHash, State state, Response response) {}

  static final class IdempotencyStore {
    private final Map<String, Record> records = new HashMap<>();

    /**
     * Theo bảng ở mục 6.2. Quy ước cho bài này: action trả status >= 500 thì XÓA bản ghi
     * (giả định lỗi 5xx không để lại tác dụng phụ), để client thử lại được.
     */
    Response handle(String customerId, String key, String requestBody, Supplier<Response> action) {
      /* TODO */
      return null;
    }

    /** Chỉ dùng trong bài tập: giả lập một request đang chạy dở. */
    void simulateInProgress(String customerId, String key, String requestBody) {
      records.put(customerId + ":" + key, new Record(sha256(requestBody), State.IN_PROGRESS, null));
    }
  }

  static String sha256(String s) {
    try {
      byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(d);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public static void main(String[] args) {
    IdempotencyStore store = new IdempotencyStore();
    int[] created = {0};
    Supplier<Response> createHold = () -> {
      created[0]++;
      return new Response(201, "{\"holdId\":\"h-" + created[0] + "\"}");
    };
    String body = "{\"seats\":[\"A1\",\"A2\"]}";

    System.out.println("1. " + store.handle("u1", "k-111", body, createHold));
    System.out.println("2. " + store.handle("u1", "k-111", body, createHold));
    System.out.println("3. " + store.handle("u1", "k-111", "{\"seats\":[\"B5\"]}", createHold));
    System.out.println("4. " + store.handle("u2", "k-111", body, createHold));
    store.simulateInProgress("u1", "k-222", body);
    System.out.println("5. " + store.handle("u1", "k-222", body, createHold));
    int[] calls = {0};
    Supplier<Response> flaky = () -> ++calls[0] == 1
        ? new Response(503, "Redis không phản hồi")
        : new Response(201, "{\"holdId\":\"h-x\"}");
    System.out.println("6. " + store.handle("u1", "k-333", body, flaky));
    System.out.println("7. " + store.handle("u1", "k-333", body, flaky));
    System.out.println("Số hold thật sự được tạo bởi createHold: " + created[0]);
  }
}
```

**Kết quả mong đợi:**

```
1. Response[status=201, body={"holdId":"h-1"}]
2. Response[status=201, body={"holdId":"h-1"}]
3. Response[status=422, body=Idempotency-Key đã dùng cho một request khác]
4. Response[status=201, body={"holdId":"h-2"}]
5. Response[status=409, body=Request với key này đang được xử lý]
6. Response[status=503, body=Redis không phản hồi]
7. Response[status=201, body={"holdId":"h-x"}]
Số hold thật sự được tạo bởi createHold: 2
```

Dòng 4 cho thấy vì sao key phải gắn với khách: u2 dùng trùng key `k-111` với u1 nhưng vẫn được xử lý riêng, và **không** nhìn thấy `h-1` của u1.

<details>
<summary>🔑 Lời giải Bài 4</summary>

```java
Response handle(String customerId, String key, String requestBody, Supplier<Response> action) {
  String scopedKey = customerId + ":" + key;          // key chỉ có nghĩa trong phạm vi một khách
  String hash = sha256(requestBody);
  Record existing = records.get(scopedKey);
  if (existing != null) {
    if (!existing.requestHash().equals(hash)) {
      return new Response(422, "Idempotency-Key đã dùng cho một request khác");
    }
    if (existing.state() == State.IN_PROGRESS) {
      return new Response(409, "Request với key này đang được xử lý");
    }
    return existing.response();                     // phát lại y nguyên
  }
  records.put(scopedKey, new Record(hash, State.IN_PROGRESS, null));
  Response r = action.get();
  if (r.status() >= 500) {
    records.remove(scopedKey);                      // lỗi tạm thời: cho phép thử lại
  } else {
    records.put(scopedKey, new Record(hash, State.COMPLETED, r));
  }
  return r;
}
```

**Tự tìm lỗi:** nếu `action.get()` **ném exception** thay vì trả 5xx, bản ghi kẹt ở `IN_PROGRESS` mãi mãi và mọi lần thử lại nhận 409. Sửa bằng `try/catch`: xóa bản ghi rồi ném lại. Đây là bản thu nhỏ của vấn đề "server sập giữa chừng" ở mục 6.4.

**Vì sao bản này chưa an toàn đa luồng?** `get` rồi `put` là check-then-act. Ở M3, `INSERT ... ON CONFLICT DO NOTHING` làm hai việc đó trong một bước nguyên tử. Trong Java thuần, bạn có thể dùng `ConcurrentHashMap.putIfAbsent`.

</details>

### Bài 5: phân tích trên giấy

Bối cảnh M3: `POST /bookings` **không** có idempotency key, và bảng `bookings` **chưa** có `UNIQUE (hold_id)`. Server xử lý mỗi request trong một transaction gồm: (1) đọc hold, kiểm tra `ACTIVE`; (2) insert booking; (3) update hold thành `CONFIRMED`; (4) commit. Hai request R1, R2 cho cùng `h-1` đến gần như cùng lúc trên **hai instance** khác nhau, isolation level là `READ COMMITTED` (mặc định của PostgreSQL).

a) Vẽ một thứ tự xen kẽ các bước để có **hai** booking.
b) Sửa bằng hai cách khác nhau, mỗi cách một câu.

<details>
<summary>🔑 Đáp án Bài 5</summary>

a) R1(1) đọc h-1 `ACTIVE` → R2(1) đọc h-1 `ACTIVE` (R1 chưa commit nên R2 vẫn thấy ACTIVE) → R1(2) insert b-1 → R1(3) update h-1 → R2(2) insert b-2 → R2(3) update h-1: bị chặn, chờ R1 → R1(4) commit → R2(3) được chạy tiếp (câu `UPDATE` không có điều kiện trạng thái nên vẫn cập nhật, READ COMMITTED không báo lỗi) → R2(4) commit. Kết quả: hai booking. Đây vẫn là check-then-act, chỉ là xảy ra giữa hai máy thay vì hai thread.

b) Cách 1: `UNIQUE (hold_id)` trên `bookings`. R2 insert sẽ lỗi vi phạm ràng buộc; bắt lỗi đó, đọc booking của h-1 ra và phát lại (idempotent). Cách 2: bước (1) dùng `SELECT ... FOR UPDATE` để khóa dòng hold; R2 phải chờ R1 commit rồi mới đọc được, lúc đó thấy `CONFIRMED` và đi nhánh "phát lại". (Biến thể của cách 2: gộp (1) và (3) thành một câu có điều kiện `UPDATE holds SET status = 'CONFIRMED' WHERE id = 'h-1' AND status = 'ACTIVE'`; request nào cập nhật được 1 dòng mới insert booking.) Chi tiết ở [G4.06](06-transaction.md) và [G4.07](07-locking-db.md).

</details>

---

## 10. Áp dụng vào TicketHub: SEAT-04

Nhắc lại acceptance criteria của [SEAT-04](../../TicketHub-M0-Backlog.md#seat-04--xác-nhận-đặt-vé--hủy-vé--p0--3-sp) (lệnh `booking confirm <holdId>`, `booking cancel <bookingId>`):

- Confirm hold đã hết hạn thì báo lỗi `HoldExpired`.
- Confirm hai lần cùng một hold không tạo hai booking (**idempotent**).
- Hủy booking trả ghế về `AVAILABLE`.

Bối cảnh từ [class diagram M0](../../architecture/class-diagram-m0.md): `Event` là aggregate root của ghế và hold; `Booking` là **aggregate riêng**, tham chiếu `Event` bằng `EventId`; use case ở tầng `application` (`ConfirmBooking`, `CancelBooking`) phối hợp hai aggregate (mục 3.3 của class diagram).

Như bài heap, phần này đi qua **các quyết định thiết kế**. Bạn tự code, rồi mới đối chiếu với lời giải ở cuối.

### 10.1. Quyết định 1: lần confirm thứ hai trả gì?

Đã phân tích ở mục 4.4: **trả lại đúng booking cũ**. CLI in thông điệp khác đi một chút để khách biết chuyện gì xảy ra:

```
> booking confirm h-1
Đã đặt vé b-1: A1, A2 — 1.000.000 VND
> booking confirm h-1
Lượt giữ h-1 đã được xác nhận trước đó. Mã đặt vé: b-1
```

Muốn in được hai thông điệp khác nhau, tầng CLI phải biết lần này là "mới tạo" hay "phát lại". Đó là lý do cho quyết định 3.

### 10.2. Quyết định 2: nhớ "hold này đã sinh ra booking nào" ở đâu?

| Phương án | Ưu | Nhược |
|---|---|---|
| **A. `Hold` có trường `BookingId bookingId`**, gán trong `markConfirmed(BookingId)` | Domain tự trả lời được "đã confirm chưa, ra booking nào" mà không cần repository | Hold biết ID của aggregate khác (chỉ ID, không giữ đối tượng, nên vẫn đúng luật aggregate) |
| B. `Booking` có `HoldId holdId`, repository có `findByHoldId` | Giống hệt `UNIQUE (hold_id)` ở M3 | `Event` không tự kiểm tra được; phải dựa vào use case nhớ gọi `findByHoldId` trước |
| C. Use case giữ `Map<HoldId, BookingId>` riêng | Không đụng domain | Luật nghiệp vụ "một hold, một booking" bị đẩy ra ngoài domain. Mất map là mất luật |

Gợi ý: **A làm chính, B làm phụ**. Hold mang `bookingId` để `Event.confirm` tự quyết định nhánh; `Booking` vẫn lưu `holdId` để truy vết (booking này sinh từ lượt giữ nào) và để M3 đặt `UNIQUE (hold_id)` thẳng trên cột đó.

### 10.3. Quyết định 3: `Event.confirm` trả về kiểu gì?

Class diagram phác thảo `confirm(HoldId, Instant) Booking`. Nhưng ở lần thứ hai, `Event` **không có** đối tượng `Booking` (booking là aggregate riêng, nằm trong repository); nó chỉ có `BookingId` lưu trong hold. Ba lựa chọn:

| Phương án | Nhận xét |
|---|---|
| `Event` giữ luôn danh sách `Booking` đã tạo | Vi phạm quyết định 3.3 của class diagram (booking là aggregate riêng) |
| Luôn trả `BookingId`, use case tự tra repository | Đơn giản, nhưng use case không phân biệt được "mới tạo" (cần `save`) với "phát lại" (không được `save` lại) |
| **Trả một kiểu kết quả có hai trường hợp**: `Created(Booking)` hoặc `AlreadyConfirmed(BookingId)` | Rõ ràng, trình biên dịch ép use case xử lý đủ hai trường hợp. **Gợi ý chọn** |

Java hiện đại có sẵn công cụ cho kiểu "hoặc A hoặc B": **sealed interface** với hai **record**, và `switch` theo pattern ([G0.01](../gd0-nen-tang/01-java-hien-dai.md)). Nếu sau này thêm trường hợp thứ ba, mọi `switch` chưa xử lý nó sẽ **không biên dịch được**, đúng thứ ta muốn.

Nếu thấy phương án này nặng cho M0, phương án "trả `BookingId`" cũng chấp nhận được. Khi đó use case phải tự kiểm tra hold đã `CONFIRMED` hay chưa **trước** khi gọi domain, và bạn cần ghi rõ lựa chọn trong PR. Dù chọn gì, cập nhật lại chữ ký `confirm` trong class diagram cho khớp code.

### 10.4. Quyết định 4: thứ tự kiểm tra

Đúng như mục 4.3, và đây là chỗ dễ sai nhất nên viết test cho nó trước:

1. Không tìm thấy hold → lỗi.
2. `CONFIRMED` → `AlreadyConfirmed(bookingId)`.
3. `EXPIRED` hoặc `isExpired(now)` → `HoldExpiredException`.
4. Còn lại → đổi ghế, tạo booking, `markConfirmed(bookingId)`.

Dùng lại **đúng** method `isExpired` của SEAT-03 (bài heap, mục 11.3): một định nghĩa "hết hạn" duy nhất cho cả `expireHolds` lẫn `confirm`.

### 10.5. Quyết định 5: hủy hai lần

`CancelBooking` kiểm tra **trạng thái booking**, không dựa vào trạng thái ghế (mục 5):

- `CANCELLED` → không làm gì, trả về thông tin "đã hủy trước đó" (CLI in: "Booking b-1 đã được hủy trước đó").
- `CONFIRMED` → `event.cancel(booking)` trả ghế, `booking.cancel()` đổi trạng thái.

Lựa chọn khác là ném lỗi "booking đã hủy". Cách đó cũng không làm hỏng dữ liệu. Chọn cách nào cũng được, miễn **không bao giờ** gọi `seat.cancel()` lần hai.

### 10.6. Quyết định 6: lỗi mới và bảng thuật ngữ

Bảng lỗi trong [glossary](../../glossary.md) (mục 4) đã có `HoldExpiredException` nhưng **chưa có** lỗi "không tìm thấy lượt giữ" hay "không tìm thấy booking". Theo quy ước của chính glossary ("khi một từ mới xuất hiện, thêm nó vào đây trước khi đưa vào code"), hãy thêm `HoldNotFoundException`, `BookingNotFoundException` vào glossary trong cùng PR. Tất cả kế thừa `DomainException` để CLI bắt ở một chỗ và in thông báo thân thiện.

### 10.7. Quyết định 7: còn concurrency thì sao?

Ở M0 (Sprint 2), CLI chạy một thread, nên "kiểm tra trạng thái rồi đổi" là an toàn. Đến CONC-02, khóa theo từng `Event` sẽ bảo vệ toàn bộ `confirm` (đọc trạng thái hold, đổi ghế, đánh dấu hold) như một khối. Đến M3, nhiều instance chạy song song nên cần thêm `UNIQUE (hold_id)` hoặc `SELECT ... FOR UPDATE` (Bài 5). Ghi điều này vào PR để người review biết bạn đã nghĩ tới.

### 10.8. Test cần viết

Viết test **trước** ([G5.02 TDD](../gd5-kiem-thu/02-tdd.md)). Dùng `T0 = Instant.parse("2027-03-01T13:00:00Z")`, TTL 10 phút như bài heap.

| # | Given | When | Then |
|---|---|---|---|
| 1 | Hold h-1 (A1, A2) còn hạn | `confirm(h-1, T0+3m)` | Tạo booking; A1, A2 `BOOKED`; h-1 `CONFIRMED` |
| 2 | Như test 1, đã confirm một lần | `confirm(h-1, T0+3m)` lần hai | Trả **cùng** `BookingId`; repository chỉ có **1** booking |
| 3 | Đã confirm lúc T0+3m | `confirm(h-1, T0+15m)` (sau `expiresAt`) | Vẫn trả booking cũ, **không** ném `HoldExpiredException` |
| 4 | Hold h-2 hết hạn lúc T0+10m, chưa ai gọi `expireHolds` | `confirm(h-2, T0+10m)` | **Biên:** `HoldExpiredException`, không tạo booking |
| 5 | h-2 đã bị `expireHolds` nhả | `confirm(h-2, T0+11m)` | `HoldExpiredException` |
| 6 | Không có h-9 | `confirm(h-9, ...)` | `HoldNotFoundException` |
| 7 | Booking b-1 `CONFIRMED` (A1) | `cancel(b-1)` | A1 `AVAILABLE`; b-1 `CANCELLED` |
| 8 | b-1 đã hủy, rồi A1 được u2 giữ và mua (b-2) | `cancel(b-1)` lần hai | Không đổi gì: A1 vẫn `BOOKED`, b-2 vẫn `CONFIRMED` (kịch bản mục 5) |
| 9 | Ở tầng use case, `Clock` cố định T0+3m | `ConfirmBooking.execute(h-1)` hai lần | `BookingRepository.save` chỉ được gọi **một** lần |

Test 3 và test 8 là hai test "đáng tiền" nhất: chúng bắt đúng hai lỗi khó thấy ở mục 4.2 và mục 5.

### 10.9. Ghi chú cho PR

```markdown
### Idempotency (SEAT-04)
- confirm: idempotent theo khóa tự nhiên holdId. Hold lưu bookingId khi CONFIRMED;
  lần confirm sau trả lại booking cũ (AlreadyConfirmed), không tạo mới.
- Thứ tự kiểm tra: CONFIRMED trước EXPIRED (test #3: confirm lại sau expiresAt vẫn ra booking cũ).
- cancel: kiểm tra BookingStatus, không dựa vào SeatStatus (test #8: không nhả ghế đã bán lại cho người khác).
- Concurrency: M0 một thread; CONC-02 sẽ khóa theo Event; M3 thêm UNIQUE (hold_id).
- Đã cân nhắc: ném HoldAlreadyConfirmedException (client mất bookingId nếu phản hồi đầu bị mất),
  Map<HoldId, BookingId> ở use case (đẩy luật nghiệp vụ ra ngoài domain).
```

### 10.10. Lời giải tham khảo

Chỉ mở khi đã tự code xong và test đã xanh, để **so sánh** chứ không phải để chép. Đây là **trích đoạn**, bỏ bớt validate và javadoc. Luồng các nhánh, sealed interface và `switch` đã được kiểm tra biên dịch và chạy trong một bản thu gọn; các tên đánh dấu "giả định" bên dưới thì bạn đặt theo code thật của mình.

<details>
<summary>🔑 Trích đoạn <code>Hold</code>, <code>ConfirmOutcome</code>, <code>Event.confirm</code>, <code>ConfirmBooking</code></summary>

```java
// domain/Hold.java (phần thêm cho SEAT-04)
private BookingId bookingId;                 // có giá trị khi status == CONFIRMED

public Optional<BookingId> bookingId() {
  return Optional.ofNullable(bookingId);
}

void markConfirmed(BookingId booking) {
  if (status != HoldStatus.ACTIVE) {
    throw new IllegalStateException("Hold " + id + " đang " + status);
  }
  status = HoldStatus.CONFIRMED;
  bookingId = booking;
}
```

```java
// domain/ConfirmOutcome.java
/** Kết quả xác nhận: hoặc vừa tạo booking mới, hoặc hold này đã được xác nhận trước đó. */
public sealed interface ConfirmOutcome {
  record Created(Booking booking) implements ConfirmOutcome {}

  record AlreadyConfirmed(BookingId bookingId) implements ConfirmOutcome {}
}
```

```java
// Trong Event
public ConfirmOutcome confirm(HoldId holdId, Instant now) {
  Hold hold = holds.get(holdId);
  if (hold == null) {
    throw new HoldNotFoundException(holdId);
  }
  if (hold.status() == HoldStatus.CONFIRMED) {                        // 1. đã xong: phát lại
    return new ConfirmOutcome.AlreadyConfirmed(hold.bookingId().orElseThrow());
  }
  if (hold.status() == HoldStatus.EXPIRED || hold.isExpired(now)) {   // 2. hết hạn
    throw new HoldExpiredException(holdId);
  }
  hold.seats().forEach(code -> seatMap.seat(code).confirm());         // 3. lần đầu
  Booking booking = Booking.create(                                   // giả định
      BookingId.newId(), id, holdId, hold.customer(), hold.seats(),
      pricing.totalFor(hold.seats(), now));                           // giả định
  hold.markConfirmed(booking.id());
  return new ConfirmOutcome.Created(booking);
}
```

```java
// application/ConfirmBooking.java
public Booking execute(EventId eventId, HoldId holdId) {
  Instant now = clock.instant();
  Event event = events.findById(eventId)                              // giả định
      .orElseThrow(() -> new EventNotFoundException(eventId));
  event.expireHolds(now);                                             // SEAT-03
  return switch (event.confirm(holdId, now)) {
    case ConfirmOutcome.Created c -> {
      bookings.save(c.booking());
      yield c.booking();
    }
    case ConfirmOutcome.AlreadyConfirmed a -> bookings.findById(a.bookingId()).orElseThrow();
  };
}
```

Muốn CLI in "đã xác nhận trước đó", cho `execute` trả về chính `ConfirmOutcome` (sau khi đã `save`) thay vì `Booking`.

</details>

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Kiểm tra hết hạn **trước** kiểm tra đã xác nhận | Confirm lại sau `expiresAt` báo "hết hạn" dù khách đã có vé (mục 4.2) | Hỏi "đã xong chưa?" trước "còn kịp không?" |
| Lần hai tạo đối tượng `Booking` mới cùng nội dung | Booking là entity, mới là khác (Tự kiểm tra 4) | Nhớ `bookingId`, trả lại đúng booking cũ |
| Hủy dựa vào trạng thái ghế | Ghế có thể đã đổi chủ giữa hai lần hủy (mục 5) | Kiểm tra trạng thái booking |
| Chống trùng bằng cách so nội dung request | Hai lần giữ hoặc mua thật có thể giống hệt nhau | Khóa nhận diện **ý định**: `holdId`, `Idempotency-Key` |
| Sinh idempotency key mới cho mỗi lần thử lại | Server coi mỗi lần là request mới | Sinh một lần khi người dùng bấm, dùng lại khi thử lại |
| Idempotency key không gắn với khách hàng | Khách này nhận phản hồi (dữ liệu) của khách kia | Khóa chính `(customer_id, key)` |
| Gọi mạng không đặt timeout | Một dịch vụ treo kéo sập cả hệ thống (mục 7.1) | Connect timeout + request timeout + deadline |
| Coi timeout là thất bại chắc chắn | Có thể bên kia đã làm xong | Hỏi lại trạng thái, hoặc thử lại với cùng key |
| Thử lại lỗi `400`/`409`/`HoldExpired` | Lỗi vĩnh viễn, thử lại vô ích | Chỉ thử lại lỗi tạm thời (mục 8.1) |
| Thử lại ngay, không backoff, không jitter | Đập đồng loạt vào hệ thống đang yếu | Exponential backoff + full jitter |
| Mỗi tầng tự thử lại 3 lần | 4 tầng thành 81 lời gọi xuống đáy | Thử lại ở một tầng |
| Test retry bằng `Thread.sleep` thật | Test chậm, chập chờn | Inject `Sleeper` (hoặc `Clock`), giống SEAT-03 |

---

## 12. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Idempotent và safe khác nhau thế nào? Cho ví dụ phương thức HTTP idempotent nhưng không safe.</summary>

Safe là không có ý định đổi trạng thái server (chỉ đọc). Idempotent là gọi nhiều lần có cùng hiệu ứng như gọi một lần. Mọi phương thức safe đều idempotent, nhưng ngược lại thì không. `PUT` và `DELETE` idempotent nhưng không safe: chúng đổi trạng thái, chỉ là đổi đến cùng một kết quả dù gọi bao nhiêu lần. Lưu ý idempotent nói về trạng thái, không nói về phản hồi: `DELETE` lần hai có thể trả `404`.

</details>

<details>
<summary><b>Q2.</b> Thiết kế API thanh toán để khách bấm "Thanh toán" hai lần không bị trừ tiền hai lần.</summary>

Client sinh `Idempotency-Key` (UUID) khi khách bấm lần đầu, dùng lại cho mọi lần thử. Server lưu bảng `(customer_id, key) → request_hash, status, response`, "chiếm" key bằng `INSERT ... ON CONFLICT DO NOTHING`, lưu kết quả trong cùng transaction với giao dịch. Key đã xong thì phát lại phản hồi cũ; đang xử lý thì `409`; cùng key khác body thì `422`. Khi gọi cổng thanh toán bên ngoài, server truyền idempotency key **của chính nó** cho cổng. Timeout với cổng thì không kết luận thất bại mà hỏi lại trạng thái hoặc chờ webhook. Thêm ràng buộc duy nhất ở DB (ví dụ mỗi booking tối đa một payment thành công) làm lưới an toàn.

</details>

<details>
<summary><b>Q3.</b> Vì sao cần jitter khi đã có exponential backoff?</summary>

Backoff không jitter thì mọi client lỗi cùng lúc sẽ thử lại cùng lúc (cùng chờ 100 ms, 200 ms...), tạo các đợt tải đồng loạt đúng vào hệ thống đang yếu. Jitter (ví dụ full jitter: chờ ngẫu nhiên trong `[0, trần)`) dàn các lần thử lại ra. Trong mô phỏng ở mục 8.4, với 1.000 client, đỉnh tải trong một khung 10 ms giảm từ 1.000 xuống 154 request.

</details>

<details>
<summary><b>Q4.</b> Có nên thử lại khi gặp timeout không?</summary>

Chỉ khi thao tác idempotent. Timeout nghĩa là "không biết": bên kia có thể đã làm xong. Với `GET`, `PUT`, hoặc `POST` có idempotency key thì thử lại an toàn (có backoff, jitter, giới hạn, trong deadline). Với `POST` không có key, thử lại có thể tạo bản ghi trùng; khi đó nên hỏi lại trạng thái trước. Ngoài ra, nếu timeout xảy ra vì bên kia quá tải, thử lại làm quá tải nặng thêm, nên cần circuit breaker để dừng hẳn khi tỉ lệ lỗi cao.

</details>

<details>
<summary><b>Q5.</b> Retry storm là gì và tránh thế nào?</summary>

Khi nhiều tầng trong chuỗi gọi đều tự thử lại, số lời gọi nhân lên theo cấp số nhân: 4 tầng mỗi tầng thử 3 lần thì tầng đáy nhận 3⁴ = 81 lời gọi cho một thao tác. Tránh bằng: chỉ thử lại ở một tầng; giới hạn số lần và deadline tổng; "retry budget" (chỉ cho phép thử lại khi số lần thử lại dưới một tỉ lệ nhỏ so với tổng request); circuit breaker; tôn trọng `Retry-After`.

</details>

<details>
<summary><b>Q6.</b> Exactly-once delivery có tồn tại không?</summary>

Qua một mạng có thể mất gói tin và máy có thể sập, không thể **giao** một message đúng một lần theo nghĩa tuyệt đối: bên gửi không phân biệt được "chưa tới" với "tới rồi nhưng xác nhận bị mất", nên phải chọn giữa có thể mất (at-most-once) và có thể trùng (at-least-once). Cái làm được là **xử lý có hiệu ứng như một lần** (effectively-once): giao at-least-once, bên nhận idempotent. Kafka có "exactly-once semantics" nhưng chỉ trong phạm vi đọc-xử lý-ghi giữa các topic Kafka; tác dụng phụ ra ngoài (gửi email, gọi API) vẫn cần idempotency. Xem [G4.11](11-message-queue.md).

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- Lời gọi qua mạng có ba kết quả; "không biết" chỉ xử lý được bằng thử lại, và thử lại chỉ an toàn khi thao tác **idempotent**.
- Idempotent nói về **trạng thái** sau N lần bằng sau 1 lần. Với thao tác tạo mới, ta muốn thêm: lần sau **phát lại đúng kết quả** lần đầu.
- Bốn kỹ thuật: khóa tự nhiên (`holdId`), chuyển trạng thái có điều kiện, idempotency key do client sinh, ràng buộc duy nhất ở DB.
- SEAT-04: hold nhớ `bookingId`; kiểm tra **CONFIRMED trước EXPIRED**; hủy kiểm tra **trạng thái booking**, không phải ghế.
- Idempotency key: một key cho mỗi **ý định**, phạm vi theo khách, chiếm key nguyên tử, lưu kết quả cùng transaction; 409 khi đang xử lý, 422 khi body khác.
- Mọi lời gọi ra ngoài có timeout; timeout là "không biết"; đặt theo p99, có deadline lan truyền.
- Retry: chỉ lỗi tạm thời, chỉ thao tác idempotent, exponential backoff + full jitter, giới hạn số lần và thời gian, ở một tầng.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Ba kết quả của một lời gọi mạng? | Thành công, thất bại, không biết |
| `DELETE` lần hai trả 404, có còn idempotent? | Có, idempotent nói về trạng thái, không về phản hồi |
| Khóa idempotency tự nhiên của confirm ở SEAT-04? | `holdId`: một hold sinh tối đa một booking |
| Kiểm tra gì trước: hết hạn hay đã xác nhận? | Đã xác nhận |
| Vì sao hủy hai lần nguy hiểm? | Ghế có thể đã bán cho người khác; hủy lại sẽ nhả ghế của họ |
| Mã HTTP khi cùng key nhưng body khác? Khi key đang xử lý? | 422; 409 |
| Vì sao khóa chính bảng key gồm `customer_id`? | Tránh khách này nhận phản hồi của khách kia |
| Full jitter là gì? | Chờ ngẫu nhiên đều trong `[0, min(cap, base × 2^n))` |
| 4 tầng, mỗi tầng thử 3 lần, tầng đáy nhận bao nhiêu lời gọi? | 3⁴ = 81 |
| `HttpClient` của Java mặc định có request timeout không? | Không, phải đặt `HttpRequest.Builder.timeout` |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không làm phần mềm: **"Vì sao bấm nút Thanh toán hai lần trên một trang web tử tế không bị trừ tiền hai lần, và vì sao trang web kém thì có?"** Nếu bạn dùng được ví dụ "gọi điện đặt bàn bị rớt sóng" và nói được vai trò của "số điện thoại" trong ví dụ đó, bạn đã hiểu bài.

### 13.4. Luyện thêm

- Làm lại Bài 3 với **decorrelated jitter**, rồi chỉnh mô phỏng ở mục 8.4 để so sánh đỉnh tải của ba biến thể.
- Đọc phần "Idempotent requests" trong tài liệu API của Stripe, rồi liệt kê 3 điểm thiết kế của họ khác với mục 6 của bài này.

## Đọc thêm

- RFC 9110 *HTTP Semantics*, mục 9.2.1 "Safe Methods", 9.2.2 "Idempotent Methods", 10.2.3 "Retry-After".
- IETF draft *The Idempotency-Key HTTP Header Field* (draft-ietf-httpapi-idempotency-key-header).
- Stripe API docs: "Idempotent requests"; Stripe blog: "Designing robust and predictable APIs with idempotency" (Brandur Leach).
- Brandur Leach, "Implementing Stripe-like Idempotency Keys in Postgres" (brandur.org): bảng key, recovery point, xử lý server sập giữa chừng.
- Amazon Builders' Library: "Timeouts, retries, and backoff with jitter" (Marc Brooker) và "Making retries safe with idempotent APIs" (Malcolm Featonby).
- AWS Architecture Blog: "Exponential Backoff And Jitter" (Marc Brooker): mô phỏng so sánh full/equal/decorrelated jitter.
- *Site Reliability Engineering* (Google), chương 22 "Addressing Cascading Failures": retry, deadline, deadline propagation.
- *Release It!* (Michael Nygard), phần Stability Patterns: Timeouts, Circuit Breaker.
- Tài liệu Resilience4j (resilience4j.readme.io): module Retry và CircuitBreaker, dùng ở M3.
