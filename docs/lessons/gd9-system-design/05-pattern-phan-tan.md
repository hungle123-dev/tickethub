# G9.05 — Saga, Outbox, CQRS, Event Sourcing

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M6 Outbox, M8 Saga và CQRS) |
| **Thời lượng** | Đọc 100–120 phút · Luyện tập 2–3 giờ · Áp dụng M8: 2 buổi |
| **Cần biết trước** | [G4.06 Transaction](../gd4-backend/06-transaction.md) (ACID, commit, rollback) · [G4.11 Message queue](../gd4-backend/11-message-queue.md) (at-least-once, consumer) · [G4.12 Idempotency](../gd4-backend/12-idempotency-retry.md) (**bắt buộc**) · [G9.03 CAP và nhất quán](03-cap-consistency.md) (eventual consistency) · [G9.04 Resilience](04-rate-limiting-resilience.md) (timeout thanh toán không có nghĩa là thất bại) · [G0.09 Heap](../gd0-nen-tang/09-heap.md) (`expireHolds`, xóa lười) |
| **Dùng cho** | **M6** gửi email `BookingConfirmed` qua queue (Outbox) · **M8** tách Payment service: saga hold → pay → confirm · M8 read model sơ đồ ghế (CQRS) · ADR "không dùng event sourcing" |
| **Roadmap** | GĐ9 — "Pattern phân tán: Saga, Transactional Outbox, CQRS, event sourcing" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Chỉ ra cụ thể** (thời điểm crash nào, dữ liệu sai thế nào) vì sao "ghi DB rồi gửi message" không an toàn theo bất kỳ thứ tự nào, và vì sao một `@Transactional` không cứu được lời gọi ra ngoài.
2. **Mô phỏng** Transactional Outbox qua từng bước và từng điểm crash, giải thích vì sao nó cho at-least-once và consumer phải chống trùng.
3. **Thiết kế** saga hold → pay → confirm cho TicketHub: liệt kê bước, hành động bù, bước "không quay đầu" (pivot), và đi qua từng nhánh lỗi; so sánh orchestration với choreography.
4. **Nhận ra** dị thường do saga thiếu isolation (hold hết hạn giữa lúc đang thanh toán) và dùng semantic lock để chặn nó.
5. **Quyết định** khi nào dùng CQRS và event sourcing, và quan trọng hơn, **khi nào không**, có lý do bằng số hoặc bằng chi phí cụ thể.
6. **Phát lại** (replay) một chuỗi sự kiện bằng tay để ra trạng thái ở một thời điểm bất kỳ.

## Bản đồ bài học

```
 1. Bài toán: mua vé trải qua nhiều hệ thống
        │
        ▼
 2. Dual write: ghi hai nơi, crash ở giữa ──► 3. Transactional Outbox (+ Inbox)
        │
        ▼
 4. Saga: chuỗi giao dịch cục bộ + bù trừ
      4.1 Ý tưởng ─► 4.2 Các bước TicketHub ─► 4.3 Orchestration (4 kịch bản)
      ─► 4.4 Choreography ─► 4.5 Thiếu isolation ─► 4.6 Khi nào KHÔNG dùng
        │
        ▼
 5. CQRS: tách mô hình ghi và đọc ──► 6. Event sourcing: lưu sự kiện thay trạng thái
        │
        ▼
 7. Domain event vs integration event ──► 8. Luyện tập ──► 9. Áp dụng TicketHub
                                                               │
                                10. Sai lầm ◄── 11. Phỏng vấn ◄┘──► 12. Ôn tập
```

---

## 1. Bài toán: mua vé trải qua nhiều hệ thống

### 1.1. Tình huống

Ở M0, "giữ ghế → xác nhận" xảy ra trong RAM của một tiến trình. Ở M3, nó nằm trong một PostgreSQL, và một giao dịch ACID ([G4.06](../gd4-backend/06-transaction.md)) lo trọn: hoặc mọi thay đổi được ghi, hoặc không gì cả.

Đến M8, roadmap yêu cầu **tách Payment service**. Mua một vé giờ gồm:

```
 Khách ──► Booking service ──(DB Booking: ghế, hold, booking)
                │
                ├──► Payment service ──(DB Payment)──► cổng thanh toán bên ngoài
                │
                └──► RabbitMQ ──► worker gửi email, sinh vé PDF
```

Ba hệ thống lưu trữ khác nhau (DB Booking, DB Payment, cổng thanh toán) cộng một message broker. **Không còn một giao dịch nào bao trùm tất cả.** Bài này trả lời: làm sao giữ dữ liệu nhất quán khi không có giao dịch chung?

### 1.2. Cách ngây thơ: một `@Transactional` bao hết

(Các đoạn `@Transactional` trong bài là trích đoạn minh họa kiểu Spring ở M3 trở đi, không phải file chạy độc lập.)

```java
@Transactional
public Booking purchase(HoldId holdId, PaymentInfo card) {
  Hold hold = holds.findById(holdId).orElseThrow();
  PaymentResult paid = paymentClient.charge(hold.id().value(), hold.total(), card); // HTTP
  Booking booking = hold.confirm(clock.instant());
  bookings.save(booking);
  return booking;
}
```

Trông gọn, nhưng hỏng theo ba cách:

**(a) Rollback không hoàn tiền.** Giả sử `bookings.save` ném lỗi (hold vừa hết hạn, hoặc deadlock). Spring rollback giao dịch DB của Booking service. Nhưng lời gọi `charge` đã đi ra ngoài và **tiền đã bị trừ**. `@Transactional` chỉ quản được kết nối database của chính service này; nó không biết gì về HTTP. Kết quả: khách mất tiền, không có vé.

**(b) Giao dịch dài giữ khóa.** Lời gọi thanh toán mất 300 ms đến 1,2 giây (xem [G9.04](04-rate-limiting-resilience.md)). Suốt thời gian đó, giao dịch DB đang mở và giữ khóa trên các dòng đã đọc hoặc ghi (tùy isolation level và câu lệnh). Lúc flash sale, các dòng ghế nóng bị khóa lâu gấp hàng trăm lần bình thường, các giao dịch khác xếp hàng chờ, connection pool cạn.

**(c) Payment service có DB riêng.** Tách service nghĩa là Booking service **không được** ghi thẳng vào DB của Payment service. Không có kết nối DB chung thì không có giao dịch chung.

### 1.3. Còn giao dịch phân tán (2PC) thì sao?

**Two-phase commit** (2PC, cam kết hai pha) là giao thức có một bộ điều phối hỏi mọi bên tham gia:

```
Pha 1 (prepare):  điều phối ──"chuẩn bị commit được không?"──► DB Booking, DB Payment
                  mỗi bên ghi nháp, khóa dữ liệu, trả lời "được" hoặc "không"
Pha 2 (commit):   tất cả "được" ──► "commit đi"     có một "không" ──► "rollback đi"
```

Về lý thuyết nó cho atomicity xuyên hệ thống. Trong thực tế ít ai chọn nó cho trường hợp này:

- **Cổng thanh toán bên ngoài không tham gia 2PC.** Bạn không thể bắt Stripe hay một ngân hàng "ghi nháp và chờ lệnh của tôi". Lý do này tự nó đã đủ loại 2PC.
- **Khóa bị giữ qua cả hai pha.** Nếu bộ điều phối chết sau pha 1, các bên kẹt ở trạng thái "đã chuẩn bị", giữ khóa cho tới khi bộ điều phối sống lại.
- **Sẵn sàng giảm theo cấp số nhân.** Giao dịch chỉ thành công khi **mọi** bên đều sống. Ba bên, mỗi bên sẵn sàng 99,9%: 0,999³ ≈ 99,7%. Thời gian chết mỗi năm tăng từ khoảng 8,8 giờ (một bên) lên khoảng 26 giờ.
- Nhiều broker hiện đại (Kafka, RabbitMQ) không hỗ trợ tham gia giao dịch XA cùng database.

Thay vì một giao dịch lớn nguyên khối, các pattern trong bài này chấp nhận **nhiều giao dịch nhỏ cục bộ**, mỗi cái ACID trong phạm vi một database, rồi dùng cơ chế khác để đảm bảo cuối cùng mọi thứ khớp nhau.

> 💬 **Nói thật:** ở M0–M5, TicketHub là một ứng dụng với một database. Bạn **không cần** saga hay outbox ở đó; một giao dịch ACID tốt hơn mọi pattern trong bài này. Chúng chỉ xuất hiện khi có ranh giới hệ thống thật: message broker (M6) và service tách riêng (M8). Đừng mang chúng về sớm hơn.

---

## 2. Dual write: ghi hai nơi, crash ở giữa

### 2.1. Đoạn code trông vô hại

Ở M6, khi booking được xác nhận, TicketHub cần gửi message `BookingConfirmed` lên RabbitMQ để worker gửi email và sinh vé:

```java
@Transactional
public void confirm(HoldId holdId) {
  Booking booking = /* ... xác nhận hold, tạo booking ... */;
  bookings.save(booking);                                   // (1) ghi DB
  broker.publish("booking.confirmed", toJson(booking));     // (2) gửi message
}                                                           // (3) commit khi method kết thúc
```

Đây gọi là **dual write** (ghi kép): cùng một thay đổi nghiệp vụ phải được ghi vào **hai hệ thống** không chung giao dịch.

### 2.2. Đi qua từng điểm hỏng

Để ý thứ tự thật: `publish` (2) chạy **trước** commit (3), vì commit chỉ xảy ra khi method kết thúc.

| Kịch bản | Diễn biến | DB | Broker | Hậu quả |
|---|---|---|---|---|
| A | (1) OK, (2) OK, (3) commit **lỗi** (hold vừa hết hạn, deadlock, DB mất kết nối) | không có booking | có `BookingConfirmed` | Khách nhận email "Đặt vé thành công" cho booking **không tồn tại** |
| B | (1), (2) OK; worker nhận message sau 5 ms và đọc DB; commit (3) xảy ra ở ms thứ 20 | booking xuất hiện ở ms 20 | có | Worker đọc lúc ms 5: **không tìm thấy** booking, xử lý lỗi hoặc bỏ qua |
| C | (1) OK, (2) **lỗi** vì broker đang khởi động lại | rollback (exception làm giao dịch rollback) | không | Khách bấm xác nhận thất bại **chỉ vì** hệ thống email đang bảo trì |

Thử đảo thứ tự: commit trước, gửi sau (ví dụ dùng sự kiện "after commit"):

| Kịch bản | Diễn biến | DB | Broker | Hậu quả |
|---|---|---|---|---|
| D | Commit OK, rồi process **bị kill** (deploy, OOM) trước khi gửi | có booking | không | Khách trả tiền, có booking, **không bao giờ** nhận vé |
| E | Commit OK, gửi lỗi vì broker sập, bắt exception và log | có booking | không | Như D, chỉ khác là có một dòng log không ai đọc |

Kết luận: **không có thứ tự nào an toàn**. Gửi trước thì có message "ma" (A, B). Gửi sau thì có thể mất message (D, E). Gộp chung thì phụ thuộc lẫn nhau (C). Lỗi này hiếm, nhưng ở quy mô hàng chục nghìn booking mỗi đêm mở bán, "hiếm" vẫn là vài khách mỗi đêm.

> ✅ **Tự kiểm tra 2:** đồng nghiệp đề xuất: "Commit trước, gửi sau, gửi lỗi thì retry 3 lần." Kịch bản nào vẫn còn hỏng?
> <details><summary>Đáp án</summary>Kịch bản D: process bị kill giữa commit và lần gửi đầu tiên (hoặc giữa các lần retry). Retry nằm trong RAM của process, process chết thì mọi ý định retry chết theo. Cần ghi "ý định gửi" xuống chỗ bền vững, trong cùng giao dịch với booking. Đó là Outbox.</details>

---

## 3. Transactional Outbox

### 3.1. Trực giác: khay thư đi ở văn phòng

Ở một văn phòng, bạn ký hợp đồng xong thì không tự chạy ra bưu điện gửi thư báo cho khách. Bạn đặt thư vào **khay thư đi** trên bàn, ngay lúc cất hợp đồng vào tủ. Nhân viên văn thư định kỳ đi gom khay thư đi và mang ra bưu điện.

- Hợp đồng và thư nằm cùng một chỗ, được cất **cùng lúc**: hoặc cả hai, hoặc không cái nào.
- Văn thư nghỉ ốm một hôm thì thư **đi trễ**, không **mất**.
- Văn thư có thể lỡ gửi một thư hai lần (quên đánh dấu "đã gửi"). Người nhận phải biết bỏ qua thư trùng.

### 3.2. Cách làm

Thêm một bảng `outbox` vào **chính database của Booking service**. Ghi message vào đó **trong cùng giao dịch** với booking. Một tiến trình riêng gọi là **relay** đọc bảng outbox và gửi lên broker.

```sql
CREATE TABLE outbox (
  id            BIGSERIAL   PRIMARY KEY,           -- thứ tự ghi
  message_id    UUID        NOT NULL UNIQUE,       -- consumer dùng để chống trùng
  aggregate_id  TEXT        NOT NULL,              -- ví dụ booking id, để giữ thứ tự theo aggregate
  type          TEXT        NOT NULL,              -- 'BookingConfirmed.v1'
  payload       JSONB       NOT NULL,
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
  sent_at       TIMESTAMPTZ                        -- NULL = chưa gửi
);
CREATE INDEX outbox_unsent ON outbox (id) WHERE sent_at IS NULL;   -- index chỉ chứa dòng chưa gửi
```

### 3.3. Mô phỏng từng bước

Khách `u1` xác nhận hold `hold-7` lúc 20:03:12.

**Bước 1: giao dịch nghiệp vụ** (trong Booking service)

```sql
BEGIN;
UPDATE seats SET status = 'BOOKED' WHERE hold_id = 'hold-7';
INSERT INTO bookings (id, hold_id, customer_id, total) VALUES ('B-77', 'hold-7', 'u1', 1000000);
INSERT INTO outbox (message_id, aggregate_id, type, payload)
  VALUES ('9f1c...', 'B-77', 'BookingConfirmed.v1', '{"bookingId":"B-77", ...}');
COMMIT;
```

| | `bookings` | `outbox` | Broker |
|---|---|---|---|
| Sau bước 1 | B-77 | id 1001, `sent_at` NULL | (trống) |

**Bước 2: relay lấy các dòng chưa gửi** (chạy mỗi 200 ms chẳng hạn)

```sql
BEGIN;
SELECT id, message_id, type, payload FROM outbox
 WHERE sent_at IS NULL
 ORDER BY id
 LIMIT 100
 FOR UPDATE SKIP LOCKED;
```

`FOR UPDATE` khóa các dòng vừa đọc; `SKIP LOCKED` bảo PostgreSQL **bỏ qua** dòng đang bị relay khác khóa thay vì chờ. Nhờ vậy chạy 2 relay song song (cho sẵn sàng) mà chúng không gửi trùng cùng một lô.

**Bước 3: relay gửi lên broker** và chờ broker xác nhận đã nhận (với RabbitMQ là *publisher confirm*).

| | `bookings` | `outbox` | Broker |
|---|---|---|---|
| Sau bước 3 | B-77 | id 1001, `sent_at` NULL | message `9f1c...` |

**Bước 4: đánh dấu đã gửi**

```sql
UPDATE outbox SET sent_at = now() WHERE id = 1001;
COMMIT;
```

| | `bookings` | `outbox` | Broker |
|---|---|---|---|
| Sau bước 4 | B-77 | id 1001, `sent_at` 20:03:12.4 | message `9f1c...` |

### 3.4. Crash ở từng điểm

| Crash ở đâu | Sau khi khởi động lại | Kết quả |
|---|---|---|
| Giữa bước 1 (trước COMMIT) | Giao dịch rollback: không booking, không outbox | Nhất quán: chưa có gì xảy ra |
| Sau bước 1, trước bước 3 | Dòng 1001 vẫn `sent_at` NULL, relay gửi ở lần quét kế tiếp | Message **đi trễ**, không mất |
| Sau bước 3, trước bước 4 | Dòng 1001 vẫn `sent_at` NULL, relay **gửi lại** | Broker có **2 bản** của message `9f1c...` |
| Sau bước 4 | Không có gì để làm | Đúng một bản |

So với bảng 2.2: không còn message "ma" (message chỉ tồn tại nếu booking đã commit), không còn mất message (ý định gửi nằm trên đĩa). Cái giá là dòng thứ ba: **trùng lặp**. Outbox cho bạn đảm bảo **at-least-once** (ít nhất một lần), không phải exactly-once.

Có thể làm bước 4 trước bước 3 không (đánh dấu rồi mới gửi)? Có, nhưng khi đó crash ở giữa sẽ **mất** message. Đó là at-most-once. Với vé đã trả tiền, mất tệ hơn trùng nhiều.

### 3.5. Consumer phải chống trùng: Inbox

Vì message có thể đến hai lần, consumer phải **idempotent** ([G4.12](../gd4-backend/12-idempotency-retry.md)). Cách phổ biến là bảng **inbox** (còn gọi `processed_messages`) trong database của consumer:

```sql
BEGIN;
INSERT INTO processed_messages (message_id) VALUES ('9f1c...')
  ON CONFLICT (message_id) DO NOTHING;
-- số dòng được chèn = 0  → đã xử lý rồi → ROLLBACK, ack message, xong
-- số dòng được chèn = 1  → lần đầu → làm việc (tạo bản ghi vé, ...) trong CÙNG giao dịch
COMMIT;
```

Mấu chốt: đánh dấu "đã xử lý" và **tác dụng của việc xử lý** nằm trong **cùng một giao dịch**. Crash giữa chừng thì cả hai cùng rollback, lần nhận sau làm lại từ đầu.

Nói thật về **gửi email**: email đi ra một hệ thống bên ngoài, không nằm trong giao dịch của bạn. Nếu worker gửi email xong rồi chết trước khi commit inbox, lần sau nó gửi **lại** email. Inbox chỉ thu hẹp cửa sổ trùng, không xóa được nó. Hoặc chấp nhận thỉnh thoảng khách nhận 2 email giống hệt (thường là chấp nhận được), hoặc dùng idempotency key nếu nhà cung cấp email hỗ trợ.

### 3.6. Relay: polling hay CDC?

| Cách | Hoạt động | Ưu | Nhược |
|---|---|---|---|
| **Polling** | Relay chạy `SELECT ... FOR UPDATE SKIP LOCKED` định kỳ | Đơn giản, chỉ cần SQL | Độ trễ bằng chu kỳ quét; truy vấn liên tục vào DB |
| **CDC** (change data capture) | Công cụ như Debezium đọc **WAL** (write-ahead log, nhật ký ghi trước) của PostgreSQL, thấy dòng mới trong `outbox` thì đẩy lên broker | Độ trễ thấp, không truy vấn bảng | Thêm hạ tầng (Kafka Connect, Debezium), cấu hình replication slot |

Debezium có sẵn thành phần "Outbox Event Router" cho đúng pattern này. Với TicketHub ở M6, **polling là đủ**: vài chục booking mỗi giây, quét mỗi 200 ms, độ trễ email dưới 1 giây.

Hai việc vận hành đừng quên:

- **Dọn bảng**: xóa dòng đã gửi quá N ngày, nếu không bảng phình mãi.
- **Thứ tự**: relay gửi theo `ORDER BY id`, nhưng nếu có nhiều relay song song hoặc gửi lại, consumer có thể nhận `BookingCancelled` trước `BookingConfirmed` của cùng booking. Nếu thứ tự quan trọng, consumer kiểm tra phiên bản hoặc trạng thái trước khi áp dụng.

### 3.7. Khi nào KHÔNG dùng Outbox

- **Chỉ có một database, không có broker**: ghi tất cả trong một giao dịch là xong.
- **Message mất cũng không sao** (ví dụ sự kiện phân tích "khách xem trang"): gửi thẳng, chấp nhận mất vài cái; outbox ở đây là chi phí vô ích.
- **Hệ thống đích chính là database** (ví dụ cập nhật bảng thống kê cùng DB): dùng giao dịch, không cần message.

> ✅ **Tự kiểm tra 3:** relay gửi message lên broker thành công lúc 20:03:12.3, rồi database của Booking service sập trước khi relay kịp `UPDATE sent_at`. Ba phút sau DB sống lại. Chuyện gì xảy ra? Khách có bị ảnh hưởng không?
> <details><summary>Đáp án</summary>Giao dịch của relay chưa commit nên bị rollback: dòng outbox vẫn <code>sent_at</code> NULL. Khi DB sống lại, relay gửi lại message. Worker nhận bản thứ hai, inbox thấy <code>message_id</code> đã có, bỏ qua. Khách không bị ảnh hưởng, trừ trường hợp email đã gửi mà inbox chưa kịp commit ở phía worker (khi đó khách có thể nhận 2 email).</details>

---

## 4. Saga

### 4.1. Ý tưởng: đặt một chuyến du lịch tự túc

Bạn tự lên kế hoạch đi Đà Lạt: (1) đặt vé xe, (2) đặt khách sạn, (3) đặt tour. Ba công ty khác nhau, không có "giao dịch chung". Bạn làm lần lượt. Nếu bước 3 hết chỗ, bạn **hủy** khách sạn và **hủy** vé xe (có thể mất phí). Không ai "rollback" giúp bạn; bạn tự thực hiện các thao tác **ngược lại**.

**Saga** chính là như vậy: một giao dịch nghiệp vụ dài được chia thành **chuỗi giao dịch cục bộ** T1, T2, ..., Tn. Mỗi Ti là một giao dịch ACID trong một service. Mỗi Ti (trừ những bước sau điểm không quay đầu) có một **hành động bù** (compensating transaction) Ci làm "ngược lại" về mặt nghiệp vụ. Nếu Tk thất bại, saga chạy C(k−1), ..., C1 theo thứ tự ngược.

Khái niệm saga có từ bài báo "Sagas" của Garcia-Molina và Salem (1987), ban đầu cho các giao dịch chạy lâu trong một database, sau này được dùng rộng rãi cho hệ thống phân tán.

Hai điều khác hẳn rollback:

- **Bù là một thao tác nghiệp vụ mới, không phải xóa dấu vết.** Hoàn tiền là một giao dịch mới trên sao kê của khách; lần trừ tiền vẫn còn đó. Khách có thể thấy cả hai dòng.
- **Giữa các bước, trạng thái trung gian là thật và người khác nhìn thấy được.** Khi saga đang ở bước 2, ghế A1 đang `HELD` và ai xem sơ đồ cũng thấy. Saga **không có isolation** (chữ I trong ACID). Mục 4.5 bàn về hậu quả.

### 4.2. Các bước của saga mua vé TicketHub

| # | Bước (giao dịch cục bộ) | Ở đâu | Hành động bù | Loại bước |
|---|---|---|---|---|
| T1 | Giữ ghế (tạo hold, ghế → `HELD`) | Booking service | C1: nhả ghế (hold → hủy, ghế → `AVAILABLE`) | Bù được |
| T2 | Trừ tiền (gọi cổng, idempotency key = `holdId`) | Payment service | C2: hoàn tiền (refund) | Bù được |
| T3 | Xác nhận booking (hold → `CONFIRMED`, ghế → `BOOKED`, ghi outbox `BookingConfirmed`) | Booking service | — | **Pivot** (điểm không quay đầu) |
| T4 | Gửi email, sinh vé PDF | Worker | — | Thử lại tới khi thành công |

Cách chia ba loại bước này (theo *Microservices Patterns* của Chris Richardson) rất hữu ích:

- **Bước bù được** (compensatable): đứng trước pivot, có Ci.
- **Pivot**: bước quyết định. Nếu nó thành công, saga **chắc chắn** đi tới cuối. Nếu nó thất bại, saga bù ngược.
- **Bước thử lại được** (retriable): đứng sau pivot, không được phép thất bại vĩnh viễn; nếu lỗi thì thử lại (idempotent) tới khi xong.

Vì sao email đứng **sau** pivot? Vì email "Bạn đã mua vé thành công" **không bù được**. Gửi rồi không thu hồi được. Bước không bù được phải đặt sau điểm không quay đầu. Đây là nguyên tắc thiết kế quan trọng nhất của saga.

### 4.3. Orchestration: một bộ điều phối nắm toàn bộ luồng

**Orchestration** (điều phối kiểu nhạc trưởng): một thành phần trung tâm (orchestrator) biết toàn bộ các bước, ra lệnh cho từng service, nhận kết quả, quyết định bước tiếp theo hay bù. Trạng thái của saga được **lưu vào database** sau mỗi bước, để nếu orchestrator chết thì sống lại và đi tiếp.

Máy trạng thái của saga mua vé:

```
 STARTED ──giữ ghế OK──► SEATS_HELD ──► PAYMENT_PENDING ──trừ tiền OK──► PAID ──xác nhận OK──► CONFIRMED
    │                                         │    │                          │
    │ giữ ghế lỗi                    từ chối  │    │ timeout: hỏi lại         │ xác nhận lỗi
    ▼                                         ▼    │ (vẫn PAYMENT_PENDING)    ▼
  FAILED                               COMPENSATING ◄───────────────────── COMPENSATING
  (chưa làm gì, không cần bù)          (nhả ghế)                            (hoàn tiền, nhả ghế)
                                              │                                   │
                                              ▼                                   ▼
                                          CANCELLED                           CANCELLED
```

Bảng `purchase_saga` lưu trạng thái:

```sql
CREATE TABLE purchase_saga (
  id          UUID        PRIMARY KEY,
  hold_id     TEXT        NOT NULL UNIQUE,
  state       TEXT        NOT NULL,        -- STARTED, SEATS_HELD, PAYMENT_PENDING, ...
  payment_id  TEXT,
  updated_at  TIMESTAMPTZ NOT NULL,
  version     INT         NOT NULL         -- optimistic lock: hai worker không cùng đẩy một saga
);
```

Một job nền quét các saga "kẹt" (ví dụ `PAYMENT_PENDING` quá 1 phút) và đẩy chúng đi tiếp: hỏi lại trạng thái thanh toán, rồi chuyển sang `PAID` hoặc `COMPENSATING`.

#### Bốn kịch bản, chạy thật

Dưới đây là log từ một chương trình mô phỏng orchestrator (code ở lời giải Bài 4, mục 8) với cổng thanh toán giả lập. Hold `saga-42` giữ ghế A1, A2.

**A. Mọi thứ suôn sẻ**

```
STARTED -> SEATS_HELD : đã giữ [A1, A2]
SEATS_HELD -> PAYMENT_PENDING : gọi cổng thanh toán, key=saga-42
PAYMENT_PENDING -> PAID : đã trừ tiền, paymentId=pay-9
PAID -> CONFIRMED : booking đã xác nhận
```

**B. Thẻ bị từ chối** (cổng trả "không đủ số dư")

```
STARTED -> SEATS_HELD : đã giữ [A1, A2]
SEATS_HELD -> PAYMENT_PENDING : gọi cổng thanh toán, key=saga-42
PAYMENT_PENDING -> COMPENSATING : thanh toán bị từ chối (không đủ số dư)
  bù bước 1: nhả ghế
COMPENSATING -> CANCELLED : kết thúc, khách không mất tiền
```

Chỉ bù T1, vì T2 chưa thành công thì không có gì để hoàn.

**C. Timeout, hỏi lại thì thấy đã trừ tiền**

```
STARTED -> SEATS_HELD : đã giữ [A1, A2]
SEATS_HELD -> PAYMENT_PENDING : gọi cổng thanh toán, key=saga-42
  timeout: không biết đã trừ tiền chưa -> hỏi lại bằng cùng key
PAYMENT_PENDING -> PAID : đã trừ tiền, paymentId=pay-9
PAID -> CONFIRMED : booking đã xác nhận
```

Đây là kịch bản nguy hiểm nhất nếu làm sai ([G9.04](04-rate-limiting-resilience.md), mục 14.4). Timeout **không** được coi là thất bại. Nếu lần hỏi lại vẫn không rõ, saga **giữ nguyên** `PAYMENT_PENDING` và để job nền hỏi tiếp, không tự ý nhả ghế.

**D. Đã trừ tiền nhưng xác nhận lỗi** (ví dụ hold đã bị hết hạn trong lúc thanh toán)

```
STARTED -> SEATS_HELD : đã giữ [A1, A2]
SEATS_HELD -> PAYMENT_PENDING : gọi cổng thanh toán, key=saga-42
PAYMENT_PENDING -> PAID : đã trừ tiền, paymentId=pay-9
PAID -> COMPENSATING : xác nhận booking thất bại sau khi đã trừ tiền
  bù bước 2: hoàn tiền
  bù bước 1: nhả ghế
COMPENSATING -> CANCELLED : kết thúc, đã hoàn tiền
```

Bù **ngược thứ tự**: C2 rồi C1. Kịch bản D hợp lệ về kỹ thuật, nhưng rất tệ về trải nghiệm: khách thấy tiền bị trừ rồi được hoàn, và mất ghế. Mục 4.5 chỉ cách **thiết kế để D gần như không xảy ra**.

Hai yêu cầu bắt buộc cho hành động bù:

- **Idempotent**: orchestrator có thể chết sau khi gọi refund mà chưa kịp lưu trạng thái; sống lại nó gọi refund lần nữa. Refund với cùng idempotency key thì cổng chỉ hoàn một lần. Nhả ghế lần hai thì không làm gì.
- **Phải thành công được cuối cùng**: bù mà thất bại thì saga kẹt giữa chừng, dữ liệu sai vĩnh viễn. Bù phải được thử lại (có backoff) tới khi xong; nếu vẫn không được sau N lần thì báo động cho người xử lý tay.

### 4.4. Choreography: không có nhạc trưởng

**Choreography** (điều phối kiểu vũ đạo): không có orchestrator. Mỗi service nghe sự kiện của service khác và tự quyết định làm bước tiếp theo, rồi phát sự kiện của mình.

```
 Booking service                     Payment service
 ───────────────                     ───────────────
 giữ ghế
   └─► phát HoldPlaced ───────────►  nghe HoldPlaced → trừ tiền
                                       ├─► phát PaymentSucceeded ──┐
                                       └─► phát PaymentFailed ─────┤
 nghe PaymentSucceeded ◄───────────────────────────────────────────┘
   → xác nhận booking
       ├─► phát BookingConfirmed (worker email nghe cái này)
       └─► nếu lỗi: phát BookingConfirmationFailed ──► Payment nghe → hoàn tiền
 nghe PaymentFailed → nhả ghế
```

Mỗi mũi tên là một message đi qua broker, và **mỗi service phát sự kiện bằng outbox** (nếu không thì quay lại bài toán dual write ở mục 2).

| | **Orchestration** | **Choreography** |
|---|---|---|
| Luồng nằm ở đâu | Một chỗ: orchestrator | Rải rác trong nhiều service |
| Muốn biết "saga 42 đang ở đâu" | Đọc một dòng trong `purchase_saga` | Ghép log từ nhiều service (cần tracing, [G7.02](../gd7-giam-sat/02-metrics-tracing.md)) |
| Thêm một bước | Sửa orchestrator | Sửa nhiều service, dễ tạo vòng lặp sự kiện |
| Phụ thuộc | Orchestrator biết mọi service | Các service chỉ biết sự kiện, ít phụ thuộc trực tiếp |
| Điểm yếu | Orchestrator dễ phình thành "god service" chứa hết logic | "Mì sợi sự kiện": không ai nhìn thấy toàn cảnh |
| Hợp với | Luồng nhiều bước, nhiều nhánh lỗi, cần theo dõi | 2–3 bước đơn giản, ít nhánh lỗi |

Với saga mua vé (4 bước, 3 nhánh lỗi, liên quan đến tiền), **orchestration** dễ hiểu, dễ test, dễ trả lời câu hỏi của bộ phận chăm sóc khách hàng "tiền của tôi đâu?". Có những engine chuyên cho orchestration bền vững như Temporal hay Camunda; ở M8, một máy trạng thái tự viết lưu trong PostgreSQL là đủ và giúp bạn hiểu bản chất.

### 4.5. Saga thiếu isolation: hold hết hạn giữa lúc đang thanh toán

Nhớ lại [G0.09](../gd0-nen-tang/09-heap.md): hold có TTL 10 phút, `expireHolds(now)` nhả các hold quá hạn. Giờ hãy xem dòng thời gian này:

| Giờ | Saga 42 (khách u1) | Việc khác trong hệ thống |
|---|---|---|
| 20:00:05 | T1: giữ A1, hết hạn lúc 20:10:05 | |
| 20:10:03 | T2: gọi cổng thanh toán | |
| 20:10:05 | (đang chờ cổng) | `expireHolds` thấy hold 42 hết hạn → nhả A1 |
| 20:10:06 | | Khách u2 giữ A1 thành công |
| 20:10:07 | Cổng trả OK, đã trừ tiền | |
| 20:10:07 | T3: xác nhận → **lỗi**: hold đã hết hạn | |
| | Bù: hoàn tiền u1, ... | |

Đây là kịch bản D. Nguyên nhân: một giao dịch khác (`expireHolds`) đã thay đổi dữ liệu mà saga đang dựa vào, **giữa hai bước** của saga. Trong database, isolation sẽ ngăn chuyện này; saga thì không có isolation.

Richardson liệt kê một số "biện pháp đối phó" (countermeasure). Biện pháp hợp nhất ở đây là **semantic lock** (khóa ngữ nghĩa): đặt một trạng thái nghiệp vụ báo hiệu "đang có saga làm việc với cái này, đừng đụng vào".

Thật ra TicketHub **đã có** một semantic lock từ M0: trạng thái ghế `HELD`. Nó ngăn khách khác giữ ghế trong khi khách này đang mua. Ta chỉ cần làm nó mạnh thêm một bậc:

- Khi saga bước vào `PAYMENT_PENDING`, hold chuyển sang một trạng thái riêng (ví dụ `PAYING`) mà `expireHolds` **không nhả**. Theo đúng cơ chế xóa lười ở G0.09, `expireHolds` chỉ nhả hold `ACTIVE`, hold ở trạng thái khác được coi là "không phải việc của mình".
- Nhưng không được giữ mãi: nếu saga chết, ghế kẹt vĩnh viễn. Nên đặt một **hạn chót thứ hai** cho trạng thái `PAYING` (ví dụ 2 phút, đủ dài hơn ngân sách thanh toán). Job xử lý saga kẹt sẽ hỏi lại cổng và kết thúc saga theo kết quả thật.

Kết quả: kịch bản D chỉ còn xảy ra khi có lỗi thật ở bước xác nhận (DB sập), không còn vì một cuộc đua thời gian vô lý.

Các biện pháp khác, để bạn biết tên khi đọc tài liệu: **commutative updates** (thiết kế thao tác có thể làm theo thứ tự bất kỳ, như cộng/trừ số dư), **pessimistic view** (sắp xếp lại các bước để giảm rủi ro, ví dụ đặt bước dễ thất bại nhất lên đầu), **reread value** (đọc lại dữ liệu trước khi ghi để chắc nó chưa đổi, giống optimistic locking ở [G4.07](../gd4-backend/07-locking-db.md)).

> ✅ **Tự kiểm tra 4:** vì sao không đặt "gửi email xác nhận" làm bước T2, trước bước trừ tiền, để khách biết sớm?
> <details><summary>Đáp án</summary>Email không bù được. Nếu sau đó trừ tiền thất bại, bạn đã nói với khách "mua thành công" mà không rút lại được (gửi email "xin lỗi, nhầm" là bù kiểu rất tệ). Bước không bù được phải nằm sau pivot.</details>

### 4.6. Khi nào KHÔNG dùng saga

- **Mọi bước nằm trong một database**: dùng một giao dịch ACID. Saga là thứ bạn **buộc phải** dùng khi không còn giao dịch chung, không phải thứ nên chọn.
- **Nghiệp vụ không chấp nhận trạng thái trung gian nhìn thấy được** và không thiết kế được semantic lock: ví dụ chuyển tiền giữa hai tài khoản mà số dư tạm thời âm là vi phạm pháp lý. Lúc đó cần thiết kế lại ranh giới service (gộp hai thứ vào cùng một DB), không phải cố vá saga.
- **Bạn tách service chỉ vì "microservice là xu hướng"**: chi phí của saga (máy trạng thái, bù trừ, test mọi nhánh lỗi) là lý do mạnh để **không** tách những thứ thay đổi cùng nhau ([G3.08](../gd3-thiet-ke/08-monolith-microservices.md)).

---

## 5. CQRS: tách mô hình ghi và mô hình đọc

### 5.1. Vấn đề

Đêm Rock Night, [G9.06](06-uoc-luong-luyen-de.md) ước lượng có khoảng 33.000 request **đọc** sơ đồ ghế mỗi giây, trong khi số **ghi** thành công (giữ ghế) chỉ cỡ vài trăm mỗi giây. Hai luồng này khác nhau rất nhiều:

| | Ghi (command) | Đọc (query) |
|---|---|---|
| Ví dụ | Giữ ghế, xác nhận, hủy | Xem sơ đồ ghế, báo cáo doanh thu |
| Cần gì | Kiểm tra bất biến (all-or-nothing, không bán trùng), giao dịch | Nhanh, đúng hình dạng màn hình cần |
| Tải | Thấp hơn nhiều | Rất cao, theo chùm |
| Mô hình hợp | Aggregate `Event` với `SeatMap`, `Hold` ([G3.09](../gd3-thiet-ke/09-ddd.md)) | Một khối dữ liệu phẳng, đã tính sẵn |

Dùng **một** mô hình cho cả hai: mỗi lần xem sơ đồ phải nạp cả aggregate `Event` từ DB, dựng lại các object, rồi chuyển thành JSON. 33.000 lần mỗi giây. Database chịu tải đọc lớn đúng lúc nó cần dành sức cho ghi.

### 5.2. Định nghĩa

**CQRS** (Command Query Responsibility Segregation, tách trách nhiệm lệnh và truy vấn) là dùng **hai mô hình khác nhau**: một cho ghi (command), một cho đọc (query). Phía đọc có thể được **tính sẵn** từ phía ghi.

```
 Command ──► [Domain model: Event, Seat, Hold, Booking] ──► PostgreSQL (nguồn sự thật)
                                     │
                                     │ sự kiện (qua outbox)
                                     ▼
                           [Projector: cập nhật read model]
                                     │
                                     ▼
 Query  ◄── [Read model: seatmap:rock-night trong Redis, dạng bitmap] 
```

Có hai mức:

- **Mức nhẹ** (rất phổ biến, nên bắt đầu từ đây): cùng database, nhưng truy vấn đọc dùng SQL riêng trả thẳng DTO cho màn hình, không đi qua aggregate. Không có độ trễ đồng bộ.
- **Mức đầy đủ**: read model nằm ở kho khác (Redis, Elasticsearch), được cập nhật **bất đồng bộ** từ sự kiện. Đọc nhanh và scale riêng, nhưng **đọc có thể cũ** (eventual consistency, [G9.03](03-cap-consistency.md)).

### 5.3. Theo dõi độ trễ của read model

| Thời điểm | Phía ghi (PostgreSQL) | Read model (Redis) | Khách u3 xem sơ đồ |
|---|---|---|---|
| 20:00:05.000 | u1 giữ A1 → A1 `HELD`, ghi outbox | A1 còn `AVAILABLE` | |
| 20:00:05.050 | | | Thấy A1 **trống** (cũ) |
| 20:00:05.120 | | Relay gửi, projector cập nhật: A1 `HELD` | |
| 20:00:05.200 | | | Thấy A1 đã giữ |

Trong 120 ms, u3 thấy thông tin cũ. Nếu u3 bấm giữ A1 lúc 20:00:05.060, chuyện gì xảy ra? Lệnh giữ đi vào **phía ghi**, nơi kiểm tra trên nguồn sự thật, và nhận **409 Conflict** "ghế không còn trống". Không bán trùng. Khách chỉ bị một trải nghiệm hơi khó chịu.

Đây là quy tắc cốt lõi khi dùng CQRS đầy đủ: **mọi quyết định quan trọng phải được kiểm tra lại ở phía ghi**. Read model chỉ để hiển thị, không bao giờ để quyết định bán ghế.

### 5.4. Khi nào KHÔNG dùng CQRS

- **CRUD đơn giản** (trang quản trị tạo địa điểm, sửa tên sự kiện): đọc và ghi cùng hình dạng, tải thấp. Hai mô hình chỉ gấp đôi code.
- **Khách không chấp nhận đọc cũ**: ví dụ ngay sau khi xác nhận, trang "Vé của tôi" phải hiện booking vừa mua. Nếu đọc từ read model chậm 200 ms, khách thấy trống và hoảng. Cách xử lý: trang đó đọc từ phía ghi, hoặc frontend hiển thị ngay kết quả từ phản hồi của lệnh xác nhận.
- **Chưa đo thấy vấn đề**: CQRS mức đầy đủ thêm projector, broker, xử lý dựng lại read model khi hỏng. Hãy bắt đầu bằng mức nhẹ và cache ([G4.10](../gd4-backend/10-caching-redis.md)), chỉ đi xa hơn khi load test cho thấy cần.

---

## 6. Event sourcing: lưu sự kiện thay cho trạng thái

### 6.1. Trực giác: sao kê tài khoản ngân hàng

Ngân hàng không lưu "số dư hiện tại là 5.200.000đ" rồi ghi đè mỗi khi có giao dịch. Ngân hàng lưu **mọi giao dịch**: +10.000.000 lương, −3.000.000 tiền nhà, −1.800.000 mua sắm. Số dư là **kết quả cộng dồn** các giao dịch. Muốn biết số dư ngày 15 tháng trước, cộng dồn tới ngày đó.

**Event sourcing** áp dụng đúng ý đó cho dữ liệu nghiệp vụ: nguồn sự thật là **chuỗi sự kiện chỉ thêm, không sửa** (append-only). Trạng thái hiện tại là kết quả **phát lại** (replay) các sự kiện.

### 6.2. Phát lại từng bước

Chuỗi sự kiện của ghế A1, sự kiện Rock Night:

| # | Sự kiện | Thời điểm |
|---|---|---|
| 1 | `SeatHeld(A1, hold-7, u1, expiresAt 20:10:05)` | 20:00:05 |
| 2 | `HoldExpired(hold-7)` | 20:10:05 |
| 3 | `SeatHeld(A1, hold-9, u2, expiresAt 20:20:30)` | 20:10:30 |
| 4 | `BookingConfirmed(hold-9, booking-3)` | 20:12:00 |
| 5 | `BookingCancelled(booking-3)` | 21:00:00 |

Phát lại, trạng thái sau mỗi sự kiện:

| Sau sự kiện | Trạng thái A1 | Ai liên quan |
|---|---|---|
| (ban đầu) | `AVAILABLE` | |
| 1 | `HELD` | u1, hold-7 |
| 2 | `AVAILABLE` | |
| 3 | `HELD` | u2, hold-9 |
| 4 | `BOOKED` | u2, booking-3 |
| 5 | `AVAILABLE` | |

- "A1 bây giờ thế nào?" → phát lại cả 5: `AVAILABLE`.
- "A1 lúc 20:11 thế nào?" → chỉ phát lại các sự kiện có thời điểm ≤ 20:11, tức 1, 2, 3: `HELD` bởi u2. Đây là "du hành thời gian" mà một bảng `seats` thông thường (chỉ lưu trạng thái hiện tại) không làm được.
- Một câu hỏi mới chưa ai nghĩ tới lúc thiết kế, ví dụ "bao nhiêu hold hết hạn mà không mua trong đêm Rock Night?", trả lời được bằng cách duyệt lại sự kiện, vì không có thông tin nào bị ghi đè mất.

Với bảng `seats` thông thường, sau sự kiện 5 bạn chỉ còn `A1 | AVAILABLE`. Bốn sự kiện trước đó biến mất.

### 6.3. Bên trong: các mảnh ghép

- **Event store**: bảng (hoặc hệ thống chuyên dụng) lưu sự kiện theo từng **stream** (thường là một stream cho một aggregate, ví dụ `event-rock-night`), mỗi sự kiện có số thứ tự (version) trong stream.
- **Ghi có kiểm tra phiên bản** (optimistic concurrency): "thêm sự kiện này, **với điều kiện** stream đang ở version 3". Hai khách cùng giữ A1, cùng đọc stream ở version 3, cùng muốn ghi `SeatHeld`: chỉ một lần ghi thành công, lần kia nhận lỗi xung đột, phải đọc lại và thấy A1 đã bị giữ. Chống bán trùng theo đúng tinh thần [G4.07](../gd4-backend/07-locking-db.md).
- **Snapshot**: stream một sự kiện lớn có thể có hàng trăm nghìn sự kiện. Phát lại từ đầu mỗi lần thì chậm. Cứ mỗi N sự kiện lưu một bản chụp trạng thái; lần sau nạp snapshot gần nhất rồi chỉ phát lại phần sau đó.
- **Projection**: các read model (CQRS) được dựng bằng cách nghe sự kiện. Event sourcing gần như luôn đi kèm CQRS, vì truy vấn trực tiếp trên chuỗi sự kiện ("ghế nào đang trống?") rất bất tiện.

### 6.4. Cái giá

| Ưu | Nhược |
|---|---|
| Lịch sử đầy đủ, audit có sẵn | **Tiến hóa schema sự kiện**: sự kiện cũ lưu mãi, code mới phải đọc được cả `SeatHeld` v1 lẫn v2 |
| Truy vấn trạng thái ở thời điểm bất kỳ | Truy vấn trạng thái hiện tại cần projection (eventual) |
| Dựng read model mới từ lịch sử | Snapshot, dựng lại projection: thêm việc vận hành |
| Hợp tự nhiên với CQRS và tích hợp qua sự kiện | **Xóa dữ liệu cá nhân** (quyền được xóa theo luật bảo vệ dữ liệu) khó khi sự kiện là bất biến; cần kỹ thuật riêng như mã hóa rồi hủy khóa |
| | Đội ngũ phải học một cách nghĩ khác hẳn CRUD |

### 6.5. Khi nào KHÔNG dùng event sourcing

- **Bạn chỉ cần audit log**: thêm bảng `audit_log` ghi lại thay đổi (hoặc dùng outbox) là đủ. Không cần biến toàn bộ mô hình thành sự kiện.
- **Bạn chỉ cần phát sự kiện cho hệ thống khác**: outbox làm việc đó.
- **Domain chủ yếu là CRUD**, ít quy tắc nghiệp vụ theo thời gian.
- **Đội chưa từng vận hành nó**: chi phí học và sai lầm ban đầu rất lớn, đặc biệt là tiến hóa schema sự kiện.

**Quyết định cho TicketHub: không dùng event sourcing** cho hệ thống chính. Bảng `seats`, `holds`, `bookings` thông thường cộng outbox cộng một bảng audit là đủ cho mọi yêu cầu trong roadmap. Ghi quyết định này thành ADR, kèm điều kiện để xem xét lại (ví dụ: yêu cầu pháp lý về lưu vết đầy đủ mọi thay đổi giá).

Một liên hệ thú vị: **undo** ở SEAT-08 ([backlog](../../TicketHub-M0-Backlog.md)) dùng stack các lệnh (Command pattern, [G3.05](../gd3-thiet-ke/05-pattern-behavioral.md)). Lưu "những gì đã xảy ra" để đi ngược lại là cùng họ với event sourcing, chỉ khác là undo xóa lệnh khỏi stack, còn event sourcing không bao giờ xóa, mà thêm sự kiện bù.

> ✅ **Tự kiểm tra 6:** từ bảng 6.2, nếu thêm sự kiện 6 `SeatHeld(A1, hold-12, u3)` lúc 21:05, rồi hỏi "A1 lúc 21:01 thế nào?", bạn phát lại những sự kiện nào và kết quả là gì?
> <details><summary>Đáp án</summary>Phát lại các sự kiện có thời điểm ≤ 21:01: sự kiện 1 đến 5. Kết quả <code>AVAILABLE</code>. Sự kiện 6 (21:05) không được tính dù nó đã nằm trong stream.</details>

---

## 7. Domain event và integration event

Hai loại "sự kiện" hay bị lẫn:

| | Domain event | Integration event |
|---|---|---|
| Phạm vi | Bên trong một bounded context ([G3.09](../gd3-thiet-ke/09-ddd.md)) | Giữa các service, hệ thống |
| Ví dụ | `SeatHeld` trong Booking service | `BookingConfirmed.v1` gửi cho worker email, Payment service |
| Thay đổi | Tự do, cùng code | Như **API công khai**: có phiên bản, tương thích ngược, contract test ([G5.04](../gd5-kiem-thu/04-e2e-contract-load.md)) |
| Nội dung | Có thể chứa object domain | Chỉ dữ liệu cần thiết, kiểu đơn giản, không lộ cấu trúc bên trong |

Đưa nguyên domain event ra ngoài làm integration event là cách nhanh nhất để mọi service bị buộc chặt vào cấu trúc bên trong của bạn. Sửa tên một trường trong `Hold` sẽ làm hỏng worker email. Hãy **chuyển đổi** domain event thành integration event ở ranh giới (lúc ghi outbox).

---

## 8. Luyện tập

Viết code vào thư mục nháp ngoài repo, chạy bằng `java TenFile.java`.

### Bài 1: phân tích dual write

Đoạn code ở M7 xử lý webhook từ cổng thanh toán:

```java
@Transactional
public void onPaymentWebhook(PaymentEvent e) {
  payments.markPaid(e.paymentId());                 // (1) ghi DB
  emailClient.sendReceipt(e.customerEmail());       // (2) gọi HTTP tới dịch vụ email
}                                                   // (3) commit
```

Liệt kê ít nhất ba kịch bản hỏng (thời điểm, trạng thái DB, trạng thái email, hậu quả cho khách). Đề xuất cách sửa.

<details>
<summary>Đáp án Bài 1</summary>

| Kịch bản | DB | Email | Hậu quả |
|---|---|---|---|
| (2) gửi xong, (3) commit lỗi | chưa `PAID` | đã gửi | Khách có biên lai cho khoản chưa được ghi nhận. Cổng sẽ gửi lại webhook, (2) chạy lần nữa: **2 biên lai** |
| (2) lỗi (dịch vụ email sập) | rollback | không | Thanh toán **không được ghi nhận** chỉ vì email sập. Cổng retry webhook, may ra lần sau được |
| (2) chậm 30 giây | giao dịch mở 30 giây, giữ khóa | gửi muộn | Khóa dòng payment lâu; cổng thanh toán timeout webhook và gửi lại, tạo xử lý đồng thời trùng |

Cách sửa: trong giao dịch chỉ ghi DB và một dòng outbox `ReceiptRequested`; worker đọc outbox (hoặc message từ relay) và gửi email, có inbox chống trùng. Ngoài ra webhook handler phải idempotent theo `paymentId` (cổng gửi lại webhook là chuyện bình thường).

</details>

### Bài 2: relay outbox

Viết (trên giấy hoặc SQL thật nếu bạn có PostgreSQL) vòng lặp relay: lấy tối đa 100 dòng chưa gửi theo thứ tự, gửi, đánh dấu. Trả lời: (a) vì sao cần `SKIP LOCKED` khi chạy 2 relay? (b) nếu bỏ `FOR UPDATE` hoàn toàn thì sao? (c) relay gửi lô 100 message, message thứ 37 lỗi, nên làm gì?

<details>
<summary>Đáp án Bài 2</summary>

```sql
BEGIN;
SELECT id, message_id, type, payload FROM outbox
 WHERE sent_at IS NULL ORDER BY id LIMIT 100
 FOR UPDATE SKIP LOCKED;
-- app gửi từng message, chờ publisher confirm
UPDATE outbox SET sent_at = now() WHERE id = ANY(:ids_da_gui);
COMMIT;
```

(a) Không có `SKIP LOCKED`, relay thứ hai sẽ **chờ** relay thứ nhất commit rồi mới đọc, tức hai relay chạy tuần tự, mất ý nghĩa song song. (b) Không khóa: hai relay đọc **cùng** 100 dòng, cùng gửi, mọi message bị gửi 2 lần. Vẫn đúng nhờ inbox, nhưng gấp đôi tải. (c) Đánh dấu `sent_at` cho 36 message đã gửi thành công, dừng lô, để message 37 trở đi cho lần quét sau (giữ thứ tự). Nếu message 37 lỗi mãi (payload hỏng), cần cơ chế đếm số lần thử và chuyển nó sang trạng thái "chết" để không chặn cả hàng, tương tự dead letter queue ([G4.11](../gd4-backend/11-message-queue.md)).

</details>

### Bài 3: vẽ saga

Saga **hủy vé** (khách hủy booking trước sự kiện 7 ngày, được hoàn 80%): các bước là (1) đánh dấu booking `CANCELLING`, (2) hoàn tiền 80% qua cổng, (3) nhả ghế, đánh dấu booking `CANCELLED`, (4) mời người đầu hàng chờ (waitlist) giữ ghế, (5) gửi email. Xác định bước nào bù được, pivot là bước nào, bước nào thử lại được, và hành động bù của từng bước bù được.

<details>
<summary>Đáp án Bài 3</summary>

| Bước | Loại | Bù |
|---|---|---|
| 1. Booking → `CANCELLING` | Bù được | Đưa về `CONFIRMED` |
| 2. Hoàn tiền 80% | **Pivot**: tiền đã ra khỏi tài khoản thì coi như đã hủy; không "thu hồi lại" tiền hoàn | — |
| 3. Nhả ghế, booking → `CANCELLED` | Thử lại được (DB nội bộ, idempotent) | — |
| 4. Mời người đầu waitlist | Thử lại được | — |
| 5. Gửi email | Thử lại được | — |

Nếu bước 2 thất bại hẳn (cổng từ chối hoàn tiền), bù bước 1: booking về `CONFIRMED`, báo khách. `CANCELLING` là một semantic lock: trong lúc đó không cho khách check-in hay chuyển nhượng vé. Lưu ý thứ tự: nhả ghế **sau** hoàn tiền, để không xảy ra chuyện ghế đã bán cho người khác mà hoàn tiền lại thất bại.

</details>

### Bài 4: tự viết orchestrator và tái hiện 4 kịch bản

Viết `PurchaseSaga` với interface `SeatService` (`hold`, `confirm`, `release`) và `PaymentGateway` (`charge`, `status`, `refund`). Kết quả `charge` là một trong ba: `Charged`, `Declined`, `Unknown` (timeout). Viết fake cho hai interface, chạy 4 kịch bản A, B, C, D ở mục 4.3. Log phải khớp từng dòng.

<details>
<summary>💡 Gợi ý</summary>

- Dùng `sealed interface PaymentResult permits Charged, Declined, Unknown` với các `record`, rồi `switch` theo pattern: trình biên dịch nhắc nếu bạn quên một nhánh.
- Gặp `Unknown` thì gọi `status` bằng **cùng** idempotency key trước khi quyết định.
- Ghi log trong một method `moveTo(next, why)` để mọi chuyển trạng thái đều đi qua một chỗ.

</details>

<details>
<summary>🔑 Lời giải Bài 4 (chỉ mở sau khi tự làm)</summary>

```java
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SagaDemo {

  enum SagaState { STARTED, SEATS_HELD, PAYMENT_PENDING, PAID, CONFIRMED, COMPENSATING, CANCELLED, FAILED }

  /** Kết quả gọi cổng thanh toán: thành công, bị từ chối, hoặc không biết (timeout). */
  sealed interface PaymentResult permits Charged, Declined, Unknown {}
  record Charged(String paymentId) implements PaymentResult {}
  record Declined(String reason) implements PaymentResult {}
  record Unknown() implements PaymentResult {}

  interface SeatService {
    boolean hold(String sagaId, List<String> seats);   // giao dịch cục bộ 1
    boolean confirm(String sagaId);                    // giao dịch cục bộ 3
    void release(String sagaId);                       // bù cho bước 1 (idempotent)
  }

  interface PaymentGateway {
    PaymentResult charge(String idempotencyKey, long amount);   // bước 2
    PaymentResult status(String idempotencyKey);                // hỏi lại khi không rõ
    void refund(String idempotencyKey);                         // bù cho bước 2 (idempotent)
  }

  /** Bộ điều phối saga. Ở hệ thống thật, state được lưu vào DB sau MỖI bước. */
  static final class PurchaseSaga {
    private final String id;
    private final SeatService seats;
    private final PaymentGateway payments;
    private SagaState state = SagaState.STARTED;
    final List<String> log = new ArrayList<>();

    PurchaseSaga(String id, SeatService seats, PaymentGateway payments) {
      this.id = id;
      this.seats = seats;
      this.payments = payments;
    }

    SagaState run(List<String> seatCodes, long amount) {
      if (!seats.hold(id, seatCodes)) {
        return moveTo(SagaState.FAILED, "giữ ghế thất bại, chưa làm gì nên không cần bù");
      }
      moveTo(SagaState.SEATS_HELD, "đã giữ " + seatCodes);

      moveTo(SagaState.PAYMENT_PENDING, "gọi cổng thanh toán, key=" + id);
      PaymentResult result = payments.charge(id, amount);
      if (result instanceof Unknown) {
        log.add("  timeout: không biết đã trừ tiền chưa -> hỏi lại bằng cùng key");
        result = payments.status(id);
      }
      switch (result) {
        case Declined d -> {
          moveTo(SagaState.COMPENSATING, "thanh toán bị từ chối (" + d.reason() + ")");
          seats.release(id);
          log.add("  bù bước 1: nhả ghế");
          return moveTo(SagaState.CANCELLED, "kết thúc, khách không mất tiền");
        }
        case Unknown u -> {
          return moveTo(SagaState.PAYMENT_PENDING, "vẫn chưa rõ, giữ nguyên trạng thái, job sẽ hỏi lại sau");
        }
        case Charged c -> moveTo(SagaState.PAID, "đã trừ tiền, paymentId=" + c.paymentId());
      }

      if (!seats.confirm(id)) {
        moveTo(SagaState.COMPENSATING, "xác nhận booking thất bại sau khi đã trừ tiền");
        payments.refund(id);
        log.add("  bù bước 2: hoàn tiền");
        seats.release(id);
        log.add("  bù bước 1: nhả ghế");
        return moveTo(SagaState.CANCELLED, "kết thúc, đã hoàn tiền");
      }
      return moveTo(SagaState.CONFIRMED, "booking đã xác nhận");
    }

    private SagaState moveTo(SagaState next, String why) {
      log.add(state + " -> " + next + " : " + why);
      state = next;
      return state;
    }
  }

  // ---- fake để test, không có I/O thật ----
  static final class FakeSeats implements SeatService {
    final Set<String> held = new HashSet<>();
    boolean failConfirm;
    @Override public boolean hold(String sagaId, List<String> seats) { held.addAll(seats); return true; }
    @Override public boolean confirm(String sagaId) { return !failConfirm; }
    @Override public void release(String sagaId) { held.clear(); }
  }

  static final class FakeGateway implements PaymentGateway {
    final PaymentResult onCharge;
    final PaymentResult onStatus;
    int refunds;
    FakeGateway(PaymentResult onCharge, PaymentResult onStatus) { this.onCharge = onCharge; this.onStatus = onStatus; }
    @Override public PaymentResult charge(String key, long amount) { return onCharge; }
    @Override public PaymentResult status(String key) { return onStatus; }
    @Override public void refund(String key) { refunds++; }
  }

  static void scenario(String name, FakeGateway gw, boolean failConfirm) {
    FakeSeats seats = new FakeSeats();
    seats.failConfirm = failConfirm;
    PurchaseSaga saga = new PurchaseSaga("saga-42", seats, gw);
    SagaState end = saga.run(List.of("A1", "A2"), 1_000_000);
    System.out.println("== " + name);
    saga.log.forEach(System.out::println);
    System.out.println("  => " + end + ", số lần hoàn tiền: " + gw.refunds);
  }

  public static void main(String[] args) {
    scenario("A. Mọi thứ suôn sẻ", new FakeGateway(new Charged("pay-9"), null), false);
    scenario("B. Thẻ bị từ chối", new FakeGateway(new Declined("không đủ số dư"), null), false);
    scenario("C. Timeout, hỏi lại thì thấy ĐÃ trừ", new FakeGateway(new Unknown(), new Charged("pay-9")), false);
    scenario("D. Đã trừ tiền nhưng xác nhận lỗi", new FakeGateway(new Charged("pay-9"), null), true);
  }
}
```

Nếu console Windows hiện sai dấu tiếng Việt, chạy `java -Dstdout.encoding=UTF-8 SagaDemo.java`.

**Chỗ còn thiếu so với bản thật ở M8:** trạng thái chưa được lưu xuống DB sau mỗi bước (orchestrator chết là mất saga); chưa có job xử lý saga kẹt ở `PAYMENT_PENDING`; hành động bù chưa có retry; `seats.hold` thật trả về lỗi cụ thể (`SeatNotAvailableException`) thay vì `false`. Đó chính là danh sách việc khi bạn làm thật.

</details>

### Bài 5: phát lại sự kiện

Stream của sự kiện "Jazz Day" (3 ghế B1, B2, B3, giá 500.000đ mỗi ghế):

```
1. SeatHeld(B1, h1, u1)          5. BookingConfirmed(h2, bk2)
2. SeatHeld(B2, h2, u2)          6. HoldExpired(h1)
3. SeatHeld(B3, h3, u3)          7. BookingCancelled(bk2)
4. HoldExpired(h3)               8. SeatHeld(B1, h4, u4)
                                 9. BookingConfirmed(h4, bk4)
```

(a) Trạng thái ba ghế sau sự kiện 5? (b) Sau sự kiện 9? (c) Projection "doanh thu đã xác nhận" sau sự kiện 9 là bao nhiêu (booking bị hủy thì trừ)?

<details>
<summary>Đáp án Bài 5</summary>

(a) Sau 5: B1 `HELD` (h1), B2 `BOOKED` (bk2), B3 `AVAILABLE` (h3 hết hạn ở sự kiện 4).
(b) Sau 6: B1 `AVAILABLE`. Sau 7: B2 `AVAILABLE`. Sau 8: B1 `HELD` (h4). Sau 9: B1 `BOOKED`. Kết quả: **B1 `BOOKED`, B2 `AVAILABLE`, B3 `AVAILABLE`**.
(c) +500.000 (bk2, sự kiện 5) − 500.000 (bk2 hủy, sự kiện 7) + 500.000 (bk4, sự kiện 9) = **500.000đ**.

</details>

### Bài 6: chọn pattern

Với mỗi yêu cầu, chọn: giao dịch ACID thường, Outbox, Saga, CQRS (nhẹ hay đầy đủ), event sourcing, hay không cần gì. Giải thích ngắn.

1. Admin sửa tên địa điểm (venue).
2. Sau khi booking xác nhận, gửi dữ liệu sang hệ thống kế toán bên ngoài, không được mất.
3. Trang chủ hiển thị "Top 10 sự kiện bán chạy", chấp nhận chậm 1 phút.
4. Khách đổi ghế: nhả ghế cũ, giữ ghế mới, thu thêm tiền chênh lệch qua cổng thanh toán.

<details>
<summary>Đáp án Bài 6</summary>

1. **Giao dịch thường.** CRUD, một database. Mọi pattern khác là thừa.
2. **Outbox** (cùng giao dịch với booking) + consumer idempotent phía gửi sang kế toán. Không cần saga vì không có gì phải bù: việc gửi chỉ cần chắc chắn xảy ra.
3. **CQRS mức nhẹ hoặc cache**: một truy vấn tổng hợp chạy định kỳ mỗi phút ghi vào bảng/khóa Redis. Chấp nhận đọc cũ 1 phút nên không cần đồng bộ theo sự kiện.
4. **Saga** (có cổng thanh toán bên ngoài): giữ ghế mới (bù: nhả ghế mới) → thu chênh lệch (pivot) → chuyển booking sang ghế mới, nhả ghế cũ (thử lại được). Lưu ý thứ tự: **giữ ghế mới trước, nhả ghế cũ sau cùng**, để nếu thu tiền thất bại khách vẫn còn ghế cũ.

</details>

---

## 9. Áp dụng vào TicketHub (M6, M8)

Roadmap: M6 "gửi email/thông báo qua queue", M8 "tách Payment service, Saga + Outbox, cache, load test flash sale" ([SWE Roadmap](../../SWE-Roadmap.md), mục 4.3). Phần này đi qua các **quyết định thiết kế**; code hoàn chỉnh là việc của bạn ở mốc đó.

### 9.1. Quyết định 1 (M6): Outbox cho `BookingConfirmed`

- Bảng `outbox` trong DB của Booking (thiết kế ở mục 3.2), ghi cùng giao dịch xác nhận.
- Relay polling 200 ms với `FOR UPDATE SKIP LOCKED`, publisher confirm của RabbitMQ.
- Worker email có bảng `processed_messages`; chấp nhận email trùng hiếm hoi (ghi rõ trong ADR).
- Phương án đã cân nhắc: gửi sau commit (mất message khi crash, mục 2.2 kịch bản D), Debezium CDC (thừa hạ tầng ở quy mô M6).

### 9.2. Quyết định 2 (M8): orchestration, đặt ở Booking service

- Orchestrator `PurchaseSaga` nằm trong Booking service (nơi sở hữu hold và booking), gọi Payment service.
- Trạng thái lưu trong bảng `purchase_saga`, có cột `version` (optimistic lock).
- Lệnh gửi sang Payment service có thể đi qua HTTP (đơn giản) hoặc qua message (cần outbox ở phía gửi). Gợi ý cho M8: HTTP có idempotency key, vì luồng thanh toán là đồng bộ với khách đang chờ.
- Phương án đã cân nhắc: choreography (khó trả lời "tiền của tôi đâu", mục 4.4), Temporal (thêm hạ tầng, để dành sau khi hiểu bản chất).

### 9.3. Quyết định 3: semantic lock khi thanh toán

- Thêm trạng thái hold `PAYING`. `expireHolds` chỉ nhả hold `ACTIVE` (giữ nguyên logic xóa lười của G0.09).
- `PAYING` có hạn chót riêng 2 phút; job saga kẹt xử lý khi quá hạn bằng cách hỏi lại cổng.
- Cập nhật glossary ([docs/glossary.md](../../glossary.md)) và state diagram trước khi code, đúng quy ước "từ mới vào glossary trước".

### 9.4. Quyết định 4: CQRS mức nhẹ cho sơ đồ ghế

- Phía ghi: aggregate `Event` + PostgreSQL, như hiện tại.
- Phía đọc: khóa Redis `seatmap:{eventId}` dạng bitmap trạng thái, cập nhật bởi projector nghe `SeatHeld`, `HoldExpired`, `BookingConfirmed`, `BookingCancelled` từ outbox.
- Mọi lệnh giữ ghế kiểm tra lại ở phía ghi; read model chỉ để hiển thị.
- Đo trước, làm sau: chỉ chuyển từ "cache sơ đồ ghế TTL 1 giây" sang projector nếu load test cho thấy cần.

### 9.5. Quyết định 5: không event sourcing (ADR)

Ghi ADR "Không dùng event sourcing cho TicketHub" với lý do ở mục 6.5 và điều kiện xem xét lại.

### 9.6. Test cần viết

| # | Kịch bản | Mong đợi |
|---|---|---|
| 1 | Xác nhận booking, broker tắt | Booking được xác nhận; dòng outbox `sent_at` NULL; bật broker thì email đến |
| 2 | Relay gửi xong, chết trước khi đánh dấu | Worker nhận 2 lần, xử lý 1 lần (inbox) |
| 3 | Cổng từ chối thẻ | Saga `CANCELLED`, ghế `AVAILABLE`, không có refund |
| 4 | Cổng timeout, thật ra đã trừ | Saga hỏi lại, `CONFIRMED`, **một** lần trừ tiền |
| 5 | Cổng timeout, hỏi lại vẫn không rõ | Saga giữ `PAYMENT_PENDING`, hold `PAYING` không bị `expireHolds` nhả |
| 6 | Xác nhận lỗi sau khi đã trừ | Refund đúng 1 lần (gọi lại refund lần 2 không hoàn thêm), ghế nhả |
| 7 | Orchestrator bị kill giữa `PAID` và `CONFIRMED` | Khởi động lại, job saga kẹt đẩy tiếp tới `CONFIRMED` |
| 8 | u1 giữ A1, read model chưa kịp cập nhật, u2 giữ A1 | u2 nhận 409, không bán trùng |

Giả lập cổng thanh toán bằng WireMock, broker bằng Testcontainers ([G5.03](../gd5-kiem-thu/03-integration-test.md)).

---

## 10. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| `@Transactional` bao cả lời gọi HTTP | Rollback không hoàn tiền; giao dịch dài giữ khóa | Saga; không gọi mạng trong giao dịch DB |
| Ghi DB rồi publish message trực tiếp | Mất message hoặc message "ma" (mục 2.2) | Outbox |
| Consumer không chống trùng | Outbox là at-least-once, trùng là chắc chắn sẽ xảy ra | Inbox `processed_messages` cùng giao dịch |
| Đánh dấu `sent_at` trước khi gửi | Crash giữa chừng là mất message | Gửi trước, đánh dấu sau, chấp nhận trùng |
| Coi timeout thanh toán là thất bại rồi bù | Khách mất tiền, không có vé | Hỏi lại bằng idempotency key; chưa rõ thì giữ trạng thái chờ |
| Hành động bù không idempotent | Orchestrator chạy lại thì hoàn tiền 2 lần | Bù với idempotency key |
| Đặt bước không bù được (email) trước pivot | Không rút lại được khi saga thất bại | Bước không bù được đặt sau pivot |
| Quên isolation: hold hết hạn giữa lúc thanh toán | Kịch bản D xảy ra đều đặn lúc flash sale | Semantic lock (`PAYING`) có hạn chót riêng |
| Quyết định bán ghế dựa trên read model | Read model có thể cũ, gây bán trùng | Mọi lệnh kiểm tra lại ở phía ghi |
| CQRS + event sourcing cho CRUD đơn giản | Gấp đôi code, thêm hạ tầng, không lợi ích | Chỉ dùng khi đo thấy cần |
| Đưa domain event ra ngoài làm integration event | Buộc các service vào cấu trúc bên trong | Chuyển đổi ở ranh giới, có phiên bản |

---

## 11. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Vấn đề dual write là gì? Transactional Outbox giải quyết thế nào, và cái giá là gì?</summary>

Dual write là ghi một thay đổi vào hai hệ thống không chung giao dịch (database và message broker). Crash hoặc lỗi giữa hai lần ghi làm chúng lệch nhau: gửi trước thì có message cho dữ liệu không tồn tại, gửi sau thì có thể mất message. Outbox ghi message vào một bảng trong **cùng database, cùng giao dịch** với dữ liệu nghiệp vụ, nên hai thứ commit hoặc rollback cùng nhau. Một relay (polling với `FOR UPDATE SKIP LOCKED`, hoặc CDC như Debezium) đọc bảng và gửi lên broker, rồi đánh dấu đã gửi. Cái giá: **at-least-once** (crash giữa gửi và đánh dấu sinh message trùng), nên consumer phải idempotent (inbox); thêm độ trễ; thêm việc vận hành (dọn bảng, theo dõi relay).

</details>

<details>
<summary><b>Q2.</b> Saga là gì? So sánh orchestration và choreography. Bạn chọn cái nào cho thanh toán?</summary>

Saga là chuỗi giao dịch cục bộ, mỗi bước có hành động bù; bước sau lỗi thì chạy bù ngược thứ tự. Phân loại bước: bù được, pivot, thử lại được; bước không bù được đặt sau pivot. Orchestration: một bộ điều phối giữ máy trạng thái (lưu DB), ra lệnh từng bước; dễ theo dõi, dễ test, nhưng orchestrator có thể phình to. Choreography: các service nghe và phát sự kiện; ít phụ thuộc trực tiếp nhưng luồng rải rác, khó thấy toàn cảnh. Cho thanh toán chọn orchestration: nhiều nhánh lỗi, liên quan tiền, cần trả lời ngay "giao dịch này đang ở đâu".

</details>

<details>
<summary><b>Q3.</b> Saga không có isolation. Cho một ví dụ hậu quả và cách xử lý.</summary>

Ví dụ TicketHub: saga đã trừ tiền, nhưng giữa lúc chờ cổng thanh toán, job hết hạn nhả hold và người khác giữ mất ghế, bước xác nhận thất bại, phải hoàn tiền. Đây là dữ liệu bị giao dịch khác thay đổi giữa hai bước của saga. Xử lý bằng **semantic lock**: trạng thái nghiệp vụ `PAYING` báo "đang có saga", job hết hạn không đụng vào, kèm hạn chót riêng để không kẹt mãi. Các biện pháp khác: commutative updates, pessimistic view (sắp xếp lại bước), reread value.

</details>

<details>
<summary><b>Q4.</b> CQRS là gì? Khi nào bạn không dùng nó?</summary>

Tách mô hình ghi (domain, bất biến, giao dịch) và mô hình đọc (tối ưu cho màn hình, có thể ở kho khác, cập nhật bất đồng bộ). Lợi: đọc và ghi tối ưu, scale riêng. Giá: thêm code, đọc có thể cũ, cần dựng lại read model khi hỏng. Không dùng cho CRUD đơn giản, khi người dùng không chấp nhận đọc cũ ở màn hình đó, hoặc khi chưa đo thấy vấn đề; bắt đầu bằng mức nhẹ (truy vấn đọc riêng, cùng DB) hoặc cache. Quy tắc: quyết định quan trọng luôn kiểm tra ở phía ghi.

</details>

<details>
<summary><b>Q5.</b> Event sourcing khác "bảng audit log" ở đâu? Vì sao nhiều đội hối hận khi chọn nó?</summary>

Audit log là bản ghi **phụ** bên cạnh trạng thái; nguồn sự thật vẫn là bảng trạng thái. Event sourcing lấy **chuỗi sự kiện làm nguồn sự thật**, trạng thái chỉ là kết quả phát lại. Lợi: lịch sử đầy đủ, truy vấn theo thời điểm, dựng read model mới từ lịch sử. Hối hận vì: tiến hóa schema sự kiện (sự kiện cũ sống mãi), cần projection cho mọi truy vấn, snapshot, xóa dữ liệu cá nhân khó, đội phải đổi cách nghĩ. Nếu chỉ cần audit hoặc phát sự kiện ra ngoài, audit table hoặc outbox rẻ hơn nhiều.

</details>

---

## 12. Ôn tập

### 12.1. Tóm tắt

- Khi có nhiều hệ thống lưu trữ, không còn giao dịch chung; `@Transactional` không bao được HTTP; 2PC không dùng được với cổng thanh toán và làm giảm sẵn sàng.
- Dual write không an toàn theo bất kỳ thứ tự nào. **Outbox** ghi message cùng giao dịch, relay gửi sau: at-least-once, consumer chống trùng bằng **inbox**.
- **Saga** = chuỗi giao dịch cục bộ + bù ngược thứ tự. Bước bù được, pivot, thử lại được; bước không bù được đặt sau pivot. Bù phải idempotent và thành công được.
- Orchestration (máy trạng thái lưu DB) hợp luồng nhiều nhánh lỗi; choreography hợp luồng ngắn.
- Saga thiếu isolation: dùng **semantic lock** (`HELD`, `PAYING`) có hạn chót.
- **CQRS**: tách đọc và ghi; read model chỉ để hiển thị, quyết định luôn ở phía ghi. **Event sourcing**: sự kiện là nguồn sự thật; mạnh nhưng đắt. TicketHub không dùng.

### 12.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Dual write là gì? | Ghi một thay đổi vào hai hệ thống không chung giao dịch |
| Outbox cho đảm bảo gì? | At-least-once |
| Vì sao relay cần `SKIP LOCKED`? | Để nhiều relay chạy song song mà không chờ nhau, không lấy trùng lô |
| Inbox là gì? | Bảng `message_id` đã xử lý, ghi cùng giao dịch với tác dụng xử lý |
| Pivot trong saga là gì? | Bước mà nếu thành công thì saga chắc chắn đi tới cuối |
| Bù chạy theo thứ tự nào? | Ngược thứ tự các bước đã thành công |
| Hai yêu cầu bắt buộc của hành động bù? | Idempotent, và cuối cùng phải thành công |
| Semantic lock trong TicketHub? | Trạng thái `HELD` (và `PAYING` ở M8) |
| CQRS: quyết định bán ghế dựa vào đâu? | Phía ghi (nguồn sự thật), không bao giờ read model |
| Event sourcing: trạng thái hiện tại lấy từ đâu? | Phát lại chuỗi sự kiện (có thể từ snapshot) |

### 12.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người không làm phần mềm: **"Khi mua vé online, nếu tiền đã bị trừ mà hệ thống không xuất được vé, chuyện gì nên xảy ra, và làm sao hệ thống biết mà tự sửa?"** Nếu bạn nói được ý "đặt tour du lịch tự túc, hủy ngược từng bước" và "khay thư đi ở văn phòng" mà không cần thuật ngữ, bạn đã hiểu.

### 12.4. Luyện thêm

- Đọc microservices.io, các trang "Saga", "Transactional outbox", "CQRS", "Event sourcing" của Chris Richardson: mỗi trang có phần "Resulting context" (hệ quả) rất đáng đọc.
- Tự thêm vào lời giải Bài 4: lưu trạng thái saga vào một `Map` giả làm DB, "giết" saga giữa chừng (ném exception sau `PAID`), rồi viết hàm `resume(sagaId)` đẩy nó tới kết thúc đúng.

## Đọc thêm

- Chris Richardson, *Microservices Patterns* (Manning, 2018): chương 3 (giao tiếp giữa các service, có Transactional Outbox), chương 4 "Managing transactions with sagas" (phân loại bước, countermeasure cho thiếu isolation), chương 6 (event sourcing), chương 7 (CQRS).
- Martin Kleppmann, *Designing Data-Intensive Applications*: chương 9 (2PC và giới hạn của nó) và chương 11 (stream processing, change data capture, event sourcing).
- Hector Garcia-Molina, Kenneth Salem, "Sagas" (ACM SIGMOD, 1987): bài báo gốc.
- Martin Fowler trên martinfowler.com: "CQRS", "Event Sourcing".
- Tài liệu Debezium: "Outbox Event Router".
- Tài liệu PostgreSQL: mệnh đề `FOR UPDATE ... SKIP LOCKED` trong `SELECT`.
