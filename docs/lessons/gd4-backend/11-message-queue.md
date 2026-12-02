# G4.11 — Message queue và background job

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M6, M8) |
| **Thời lượng** | Đọc 70–85 phút · Luyện tập 1–1,5 giờ |
| **Cần biết trước** | [G4.12 Idempotency, retry](12-idempotency-retry.md) (**bắt buộc**: bài này dựa hẳn vào nó) · [G0.06 Stack và queue](../gd0-nen-tang/06-stack-queue.md) · [G0.15 Concurrency](../gd0-nen-tang/15-concurrency.md) · [G4.06 Transaction](06-transaction.md) |
| **Dùng cho** | **M6** gửi email, thông báo qua queue · M8 Outbox, Saga ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)) · SEAT-07 hàng chờ (ý tưởng FIFO, dạng server) |
| **Roadmap** | GĐ4 — "Message queue: RabbitMQ / Kafka; at-least-once, dead letter queue" và "Background job, scheduler" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích vì sao **tách** việc gửi email xác nhận khỏi request confirm, bằng số liệu thời gian và kịch bản lỗi cụ thể.
2. Mô tả mô hình **RabbitMQ** (exchange, queue, binding, ack) và **Kafka** (topic, partition, offset, consumer group), và chọn được công cụ cho từng việc.
3. Chỉ ra **chính xác** chỗ nào trong vòng đời một message sinh ra **mất** (at-most-once) hoặc **trùng** (at-least-once).
4. Viết **consumer idempotent**, mô phỏng giao lại và **dead letter queue**, phân biệt lỗi nên thử lại với "poison message".
5. Phân tích khi nào **thứ tự** message được đảm bảo, khi nào mất, và thiết kế consumer chịu được sai thứ tự.
6. Nhận ra vấn đề **dual write** (ghi DB rồi publish) và biết Outbox giải quyết nó.

## Bản đồ bài học

```
 1. Bài toán: confirm + email ──► 2. Khái niệm: producer, broker, consumer
                                              │
 5. Đảm bảo giao nhận ◄── 4. Kafka: log và offset ◄── 3. RabbitMQ: exchange, queue, ack
        │
        ▼
 6. Consumer idempotent ──► 7. Lỗi, retry, DLQ ──► 8. Thứ tự ──► 9. Dual write, Outbox
                                                                       │
 14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄── 11. Áp dụng M6 ◄── 10. Luyện tập
```

---

## 1. Bài toán: xác nhận vé thì phải chờ email à?

### 1.1. Tình huống ở M6

Khi khách xác nhận đặt vé, TicketHub cần làm 5 việc:

| Việc | Thời gian điển hình (giả định để tính) | Khách có cần **ngay** không? |
|---|---|---|
| 1. Chuyển ghế sang `BOOKED`, lưu booking (PostgreSQL) | 30 ms | **Có**: đây là "mua được vé" |
| 2. Tạo file PDF vé có mã QR | 400 ms | Không, xem sau cũng được |
| 3. Gửi email xác nhận (qua nhà cung cấp email) | 800 ms, lúc chậm vài giây | Không |
| 4. Cộng điểm thưởng | 50 ms | Không |
| 5. Cập nhật báo cáo doanh thu cho người tổ chức | 100 ms | Không |

Làm **tuần tự, đồng bộ** cả 5 việc trong request `POST /bookings`:

```
t=0       nhận request
t=30ms    booking đã lưu   ← khách thật ra đã "mua được vé" ở đây
t=430ms   PDF xong
t=1230ms  email gửi xong
t=1280ms  điểm thưởng xong
t=1380ms  báo cáo xong → trả 201 cho khách
```

Khách chờ **1,4 giây** cho một việc thật ra xong ở **30 ms**. Nhưng chậm chưa phải vấn đề lớn nhất. Ngày mở bán Rock Night, nhà cung cấp email **sập 10 phút**:

- Nếu lỗi email làm cả request thất bại: khách nhận "đặt vé thất bại" dù ghế **đã** chuyển sang `BOOKED` (hoặc tệ hơn, rollback cả booking). Một dịch vụ **phụ** làm hỏng việc **chính**.
- Nếu bắt lỗi rồi bỏ qua: booking thành công nhưng **không ai** gửi lại email. Khách không có vé trong hộp thư, gọi tổng đài.
- Nếu không có timeout: request treo, cạn thread, cả hệ thống chết ([G4.12](12-idempotency-retry.md), mục 7.1).

### 1.2. Hai cách "ngây thơ"

**Cách A: đẩy sang thread khác.**

```java
bookings.save(booking);
CompletableFuture.runAsync(() -> emailClient.sendConfirmation(booking));   // làm nền
return booking;
```

Khách nhận phản hồi sau 30 ms, rất tốt. Nhưng:

| Vấn đề | Hậu quả |
|---|---|
| Server restart (deploy, sập) khi tác vụ đang chờ | Email **mất vĩnh viễn**, không ai biết |
| Email lỗi | Không có retry; muốn có phải tự viết, và vẫn mất khi restart |
| 3.000 booking dồn trong 10 phút, email chậm | Hàng nghìn tác vụ chồng chất trong RAM của **một** server |
| Muốn thêm việc "cộng điểm thưởng" | Phải sửa code confirm, thêm một dòng `runAsync` nữa |

**Cách B: try/catch rồi ghi log.** Không mất request chính, nhưng email lỗi thì chỉ còn dòng log. Ai đọc log lúc 20:00 ngày mở bán để gửi lại email bằng tay?

Thứ ta cần là: một **nơi lưu bền vững** cho "việc cần làm", tồn tại **độc lập** với server đang xử lý request, có cơ chế **thử lại**, và ai cần làm việc gì thì **tự đến lấy**.

### 1.3. Ví dụ đời thường: tiệm giặt ủi

Bạn mang đồ tới tiệm giặt. Bạn **không** đứng chờ máy giặt chạy xong. Nhân viên nhận đồ, đưa bạn **một tờ phiếu có số**, bỏ đồ vào giỏ trên kệ, và bạn đi về.

- Máy giặt hỏng một buổi sáng? Đồ vẫn nằm trong giỏ, chiều giặt tiếp. Không mất.
- Sáng thứ Hai 50 người mang đồ tới cùng lúc? Giỏ xếp hàng trên kệ, tiệm giặt dần theo năng lực.
- Thêm dịch vụ "là hơi"? Thêm một nhân viên lấy đồ từ kệ, quầy nhận đồ không phải thay đổi gì.

| Tiệm giặt | Message queue |
|---|---|
| Khách mang đồ tới | **Producer** (API TicketHub) |
| Giỏ đồ có phiếu | **Message** (có ID) |
| Kệ giỏ | **Queue** / **broker** (RabbitMQ, Kafka) |
| Nhân viên giặt | **Consumer** / worker (dịch vụ gửi email) |
| Giặt xong thì gạch phiếu | **Ack** (xác nhận đã xử lý) |

---

## 2. Khái niệm cốt lõi

### 2.1. Các vai

```
Producer ──publish──► [ Broker: Queue / Topic ] ──deliver──► Consumer
(API TicketHub)         (RabbitMQ, Kafka)                     (worker gửi email)
                                                    ◄──ack───
```

- **Message:** một gói dữ liệu nhỏ mô tả **việc cần làm** ("gửi email xác nhận cho booking b-9") hoặc **chuyện đã xảy ra** ("booking b-9 đã được xác nhận").
- **Producer:** bên gửi message. Gửi xong là đi tiếp, không chờ ai xử lý.
- **Broker:** phần mềm trung gian lưu message bền vững (xuống đĩa) và giao cho consumer.
- **Consumer:** bên nhận và xử lý. Xử lý xong thì gửi **ack** để broker biết có thể bỏ message.

Hai kiểu message hay gặp:

| | Command (lệnh) | Event (sự kiện) |
|---|---|---|
| Tên | Động từ mệnh lệnh: `SendConfirmationEmail` | Quá khứ: `BookingConfirmed` |
| Ý nghĩa | "Ai đó hãy làm việc X" | "Chuyện X đã xảy ra" |
| Số bên nhận | Thường một | Không biết trước, có thể nhiều |
| Producer biết ai xử lý? | Có | Không cần biết |

Với event, ta đạt được **tách rời** (decoupling): thêm consumer "cộng điểm thưởng" mà không sửa một dòng nào ở code confirm.

### 2.2. Việc nào đồng bộ, việc nào bất đồng bộ?

Quy tắc: **thứ quyết định tính đúng đắn, và thứ khách cần thấy ngay, làm đồng bộ. Tác dụng phụ chấp nhận được "sẽ xảy ra sớm thôi", làm bất đồng bộ.**

| Khi xác nhận booking | Đồng bộ | Bất đồng bộ |
|---|---|---|
| Ghế `HELD → BOOKED`, lưu booking | ✅ | |
| Trả mã booking cho khách | ✅ | |
| Tạo PDF vé, gửi email | | ✅ |
| Cộng điểm thưởng, cập nhật báo cáo | | ✅ |

Kiểm tra lại với lựa chọn sai: nếu đưa "chuyển ghế sang BOOKED" vào queue, khách nhận "thành công" trong khi ghế chưa thật sự là của họ; vài giây sau consumer mới phát hiện ghế đã bị người khác mua. Đó là bán trùng.

### 2.3. Queue làm phẳng đỉnh tải: tính thử

Ngày mở bán, 3.000 booking trong 10 phút đầu, tức **5 booking/giây**. Giả sử nhà cung cấp email chỉ cho gửi **2 email/giây** (giới hạn tốc độ).

| Thời điểm | Đã vào queue | Đã gửi | Còn chờ trong queue |
|---|---|---|---|
| 1 phút | 300 | 120 | 180 |
| 5 phút | 1.500 | 600 | 900 |
| 10 phút (hết đợt mở bán) | 3.000 | 1.200 | **1.800** |
| 25 phút | 3.000 | 3.000 | 0 |

Không có queue: 3 trên 5 email mỗi giây bị nhà cung cấp từ chối, và ta phải tự lo thử lại. Có queue: mọi email đều được gửi, chỉ **trễ** tối đa 1.800 ÷ 2 = 900 giây = **15 phút** (với booking cuối đợt). Đó là đánh đổi: hệ thống không sập, đổi lại khách cuối đợt nhận email muộn. Nếu 15 phút là không chấp nhận được, ta biết phải đàm phán hạn mức cao hơn với nhà cung cấp, chứ không phải viết thêm code.

### 2.4. Cái giá phải trả

Queue không miễn phí. Nói thật trước khi dùng:

| Cái giá | Cụ thể |
|---|---|
| Thêm một hệ thống phải vận hành | Cài đặt, giám sát, nâng cấp, sao lưu broker |
| Nhất quán sau (eventual consistency) | Booking đã có nhưng email chưa tới; báo cáo chậm vài giây |
| Message có thể **trùng** | Mục 5, 6: consumer phải idempotent |
| Thứ tự có thể **sai** | Mục 8 |
| Gỡ lỗi khó hơn | Một thao tác của khách trải qua nhiều process; cần correlation ID ([G7.01](../gd7-giam-sat/01-logging.md)) |

> 💬 **Nói thật về M0:** CLI M0 làm mọi thứ đồng bộ trong một process, không có email, không có dịch vụ ngoài, nên **chưa cần** queue. Ý tưởng FIFO thì có: hàng chờ SEAT-07 là một `Queue` trong bộ nhớ. Bài này dành cho M6. Đọc sớm phần 5 và 6 vẫn có ích, vì chúng là lý do SEAT-04 phải idempotent.

---

## 3. RabbitMQ: exchange, queue, ack

RabbitMQ là broker "giao việc" kinh điển, cài đặt giao thức AMQP 0-9-1.

### 3.1. Mô hình

```
Producer ──► Exchange ──(binding: routing key)──► Queue ──► Consumer
              "booking"   "booking.confirmed"    "email.confirmation"   worker email
                     └───(binding: "booking.*")──► Queue ──► Consumer
                                                 "loyalty.points"      worker điểm thưởng
```

- Producer **không** gửi thẳng vào queue; nó gửi tới một **exchange** kèm **routing key** (ví dụ `booking.confirmed`).
- **Binding** là luật "message có routing key thế này thì chép vào queue kia".
- **Queue** giữ message theo thứ tự đến, chờ consumer lấy.

Các loại exchange:

| Loại | Định tuyến | Ví dụ |
|---|---|---|
| `direct` | Routing key **khớp đúng** binding key | `email.send` → queue email |
| `fanout` | Chép cho **mọi** queue gắn vào, bỏ qua routing key | Mọi bên quan tâm đều nhận |
| `topic` | Khớp mẫu: `*` thay đúng một từ, `#` thay không hoặc nhiều từ | `booking.*` nhận cả `booking.confirmed` và `booking.cancelled` |
| `headers` | Theo header thay vì routing key | Ít dùng |

Một message tới exchange `booking` với key `booking.confirmed` được **chép** vào cả `email.confirmation` lẫn `loyalty.points`. Mỗi queue có bản riêng, mỗi worker xử lý bản của mình, không ảnh hưởng nhau.

### 3.2. Vòng đời một message trong queue

RabbitMQ chia message trong queue thành hai trạng thái: **Ready** (chờ giao) và **Unacked** (đã giao cho consumer, chưa nhận ack).

| Bước | Sự kiện | Trạng thái message m1 |
|---|---|---|
| 1 | Producer publish m1 | Ready |
| 2 | Broker giao m1 cho worker W1 | **Unacked** (W1 đang giữ) |
| 3a | W1 xử lý xong, gửi `basic.ack` | **Bị xóa** khỏi queue |
| 3b | W1 chết, mất kết nối trước khi ack | Quay về **Ready**, đánh dấu `redelivered = true`, sẽ được giao lại (có thể cho W2) |
| 3c | W1 gửi `basic.nack` / `basic.reject` với `requeue = true` | Quay về Ready |
| 3d | W1 nack/reject với `requeue = false` | Bị bỏ, **hoặc** chuyển sang dead letter exchange nếu có cấu hình (mục 7) |

Bước 3b là trái tim của độ tin cậy: **broker không bỏ message cho tới khi nhận ack**. Worker chết giữa chừng thì việc chưa xong vẫn còn đó. Nhưng cũng chính bước 3b sinh ra **trùng lặp**: nếu W1 đã gửi email **rồi mới** chết trước khi ack, m1 sẽ được giao lại và email gửi lần hai (mục 5).

### 3.3. Ba cấu hình bạn sẽ gặp ngay

- **Durable queue + persistent message:** queue và message được ghi xuống đĩa, sống qua restart broker. Thiếu một trong hai là mất message khi broker restart.
- **Publisher confirms:** broker xác nhận lại cho **producer** khi đã nhận và lưu message. Không bật thì producer "gửi" xong không biết message có tới broker hay không.
- **Prefetch** (`basic.qos`): số message tối đa một consumer được giữ ở trạng thái Unacked cùng lúc. Prefetch 1 thì chia việc đều nhất (worker rảnh mới nhận thêm); prefetch lớn thì thông lượng cao hơn nhưng một worker chậm có thể ôm nhiều việc.

---

## 4. Kafka: log, partition, offset

Kafka không phải "hàng đợi xóa sau khi xử lý". Nó là một **log chỉ ghi thêm** (append-only), message được **giữ lại** theo thời gian cấu hình (mặc định 7 ngày) dù đã đọc hay chưa.

### 4.1. Topic và partition

```
Topic "booking-events", 3 partition

Partition 0: [0: b-1 Confirmed][1: b-4 Confirmed][2: b-1 Cancelled][3: ...]  →
Partition 1: [0: b-2 Confirmed][1: b-5 Confirmed][2: ...]                    →
Partition 2: [0: b-3 Confirmed][1: b-9 Confirmed][2: b-9 Cancelled]           →
              ▲ offset: số thứ tự của message trong partition
```

- **Topic:** một luồng sự kiện có tên.
- **Partition:** topic chia thành nhiều log độc lập để chạy song song. Mỗi partition là một dãy có thứ tự; vị trí trong dãy gọi là **offset**.
- **Key:** producer gửi message kèm key (ví dụ `bookingId`). Mặc định, Kafka băm key để chọn partition, nên **cùng key luôn vào cùng partition** (miễn là số partition không đổi). Hình trên: mọi sự kiện của b-9 nằm ở partition 2, theo đúng thứ tự xảy ra.

### 4.2. Consumer group và offset

```
Consumer group "email-service" (2 consumer)        Consumer group "loyalty-service" (1 consumer)
  C1 ← partition 0, 1                                L1 ← partition 0, 1, 2
  C2 ← partition 2
```

- Mỗi **consumer group** đọc **toàn bộ** topic một cách độc lập. "email-service" và "loyalty-service" đều nhận mọi sự kiện, không ảnh hưởng nhau.
- Trong một group, **mỗi partition được giao cho đúng một consumer**. Nhờ đó thứ tự trong một partition được giữ khi xử lý. Hệ quả: group có nhiều consumer hơn số partition thì consumer thừa **ngồi không**.
- Consumer không ack từng message. Nó **commit offset**: "tôi đã xử lý xong mọi thứ **trước** vị trí này". Offset được lưu trong một topic nội bộ của Kafka.

Đi từng bước với C2 đọc partition 2:

| Bước | C2 làm gì | Offset đã commit |
|---|---|---|
| 1 | Đọc offset 0, 1, 2 (b-3 Confirmed, b-9 Confirmed, b-9 Cancelled) | 0 |
| 2 | Xử lý xong offset 0 và 1 (gửi 2 email) | 0 |
| 3 | Commit offset 2 ("đã xong mọi thứ trước offset 2") | 2 |
| 4 | Gửi email cho offset 2, rồi **chết** trước khi commit 3 | 2 |
| 5 | Group tái phân công (rebalance): C1 nhận thêm partition 2, bắt đầu từ offset đã commit là **2** | 2 |
| 6 | C1 xử lý lại offset 2: email "b-9 đã hủy" gửi **lần hai** | 3 |

Lại là trùng lặp, cùng gốc với RabbitMQ: **làm việc xong rồi mới chết trước khi kịp báo "xong"**.

### 4.3. Đọc lại (replay)

Vì log được giữ lại, một consumer group **mới** có thể đọc từ offset 0, hoặc một group cũ có thể "tua" offset về quá khứ. Ứng dụng: thêm dịch vụ báo cáo mới và cho nó xử lý lại toàn bộ booking 7 ngày qua; hoặc sửa bug trong consumer rồi chạy lại. RabbitMQ (queue thường) không làm được: message đã ack là mất.

### 4.4. RabbitMQ hay Kafka?

| | RabbitMQ (queue) | Kafka |
|---|---|---|
| Mô hình | Hàng đợi; message bị xóa sau ack | Log bền; giữ theo thời gian, đọc lại được |
| Đơn vị xác nhận | Ack **từng message** | Commit **offset** (mọi thứ trước nó) |
| Nhiều bên cùng nhận | Cần exchange chép sang nhiều queue | Tự nhiên: mỗi bên một consumer group |
| Thứ tự | Theo queue, dễ mất khi nhiều consumer hoặc requeue | Theo **partition** (theo key) |
| Định tuyến | Linh hoạt (direct, topic, headers) | Đơn giản: theo topic và key |
| Một message lỗi | Nack riêng message đó, các message khác vẫn chạy | Chặn cả partition phía sau nếu không chuyển nó đi (mục 7.3) |
| Hợp với | **Giao việc** (task queue): email, PDF | **Luồng sự kiện** cho nhiều bên, lưu lịch sử, khối lượng rất lớn |
| Vận hành | Đơn giản hơn | Phức tạp hơn |

Ranh giới không tuyệt đối: RabbitMQ có thêm loại **Streams** (log giống Kafka), Kafka cũng dùng làm task queue được. Với M6, gửi email xác nhận là bài toán giao việc điển hình, **RabbitMQ** là lựa chọn đơn giản. Khi tới M8 có nhiều dịch vụ cùng cần sự kiện booking (thanh toán, báo cáo, chống gian lận), Kafka bắt đầu đáng cái giá vận hành.

> ✅ **Tự kiểm tra 4:** Topic `booking-events` có 3 partition, group "email-service" có 5 consumer. Bao nhiêu consumer làm việc? Muốn tăng song song lên 5 thì làm gì, và có rủi ro gì?
> <details><summary>Đáp án</summary>Chỉ 3 consumer có việc (mỗi partition một consumer), 2 consumer ngồi không. Muốn 5 consumer cùng làm phải tăng lên ít nhất 5 partition. Rủi ro: đổi số partition làm đổi cách băm key sang partition, nên sự kiện <b>mới</b> của b-9 có thể vào partition khác với sự kiện <b>cũ</b> của b-9; trong giai đoạn chuyển tiếp, thứ tự theo key không còn được đảm bảo. Vì vậy nên chọn số partition dư ra từ đầu.</details>

---

## 5. Đảm bảo giao nhận: mất, trùng, hay "đúng một lần"?

### 5.1. Ack trước hay ack sau?

Mọi broker đều quy về một câu hỏi: consumer **báo "xong"** (ack, commit offset) **trước** hay **sau** khi xử lý?

**Ack trước khi xử lý → at-most-once (có thể mất):**

```
nhận m1 → ack m1 (broker xóa m1) → gửi email → ✗ chết giữa chừng
                                    email chưa gửi, m1 đã bị xóa → MẤT
```

**Ack sau khi xử lý → at-least-once (có thể trùng):**

```
nhận m1 → gửi email ✓ → ✗ chết trước khi ack
broker không nhận ack → giao lại m1 → gửi email lần 2 → ack → TRÙNG
```

| Mức | Cách làm | Hậu quả | Dùng khi |
|---|---|---|---|
| **At-most-once** | Ack trước, xử lý sau | Có thể mất, không bao giờ trùng | Mất vài message không sao: số liệu đo lường, log không quan trọng |
| **At-least-once** | Xử lý trước, ack sau | Không mất, có thể trùng | **Mặc định cho hầu hết hệ thống nghiệp vụ** |
| **Exactly-once** | ? | Không mất, không trùng | Xem 5.2 |

### 5.2. Vì sao "đúng một lần" khó đến vậy

Nhìn lại hai dòng thời gian: vấn đề nằm ở khoảnh khắc **giữa** "làm xong việc" và "báo xong". Không có cách nào làm hai việc ở **hai nơi khác nhau** (gửi email ở nhà cung cấp, ghi ack ở broker) **cùng một lúc** một cách nguyên tử. Luôn có một khe nhỏ mà máy có thể chết, và bên còn lại không phân biệt được "chưa làm" với "làm rồi nhưng chưa kịp báo". Đây là dạng của bài toán kinh điển **Two Generals' Problem**: qua một kênh có thể mất tin, hai bên không bao giờ chắc chắn tuyệt đối là đã thống nhất.

Thực tế người ta làm **effectively-once** (hiệu ứng như đúng một lần):

```
at-least-once (không mất)  +  consumer idempotent (trùng thì bỏ qua)  =  hiệu ứng đúng một lần
```

Kafka quảng cáo "exactly-once semantics", và nó có thật, nhưng **phạm vi hẹp**: producer idempotent cộng transaction, áp dụng cho chuỗi "đọc từ topic Kafka, xử lý, ghi vào topic Kafka". Khi tác dụng phụ đi **ra ngoài** Kafka (gửi email, gọi API thanh toán, ghi vào PostgreSQL), bạn vẫn phải tự làm idempotent.

> ✅ **Tự kiểm tra 5:** Một bạn đề xuất: "Để chắc chắn không trùng, worker ack ngay khi nhận message rồi mới gửi email." Đánh giá đề xuất này cho email xác nhận đặt vé.
> <details><summary>Đáp án</summary>Đó là at-most-once: không trùng, nhưng worker chết sau ack và trước khi gửi xong thì email <b>mất vĩnh viễn</b>, không ai biết. Với email xác nhận vé, khách không nhận được email tệ hơn nhiều so với nhận hai email. Nên chọn at-least-once (ack sau khi gửi) và làm worker idempotent để giảm trùng.</details>

---

## 6. Consumer idempotent

Đây là phần nối thẳng với [G4.12](12-idempotency-retry.md). Mọi kỹ thuật ở đó áp dụng được ở đây; consumer chỉ là một "server" nhận "request" từ broker thay vì từ trình duyệt.

### 6.1. Chọn khóa chống trùng

| Khóa | Ưu | Nhược |
|---|---|---|
| `messageId` do producer sinh | Đơn giản | Producer gửi lại cùng một sự kiện với ID mới (ví dụ do producer tự retry) thì không bắt được |
| **Khóa nghiệp vụ**: `(bookingId, loại email)` | Bắt được mọi bản trùng về mặt nghiệp vụ, kể cả từ nhiều nguồn | Phải nghĩ xem thế nào là "cùng một việc" |

Với email xác nhận: "mỗi booking chỉ nhận **một** email xác nhận" là luật nghiệp vụ, nên khóa tự nhiên là `(bookingId, 'CONFIRMATION')`. Đúng tinh thần "khóa tự nhiên" ở G4.12 mục 3.1.

### 6.2. Bảng chống trùng

```sql
CREATE TABLE sent_emails (
  booking_id  TEXT        NOT NULL,
  email_type  TEXT        NOT NULL,     -- CONFIRMATION, CANCELLATION, ...
  sent_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (booking_id, email_type)
);
```

Hai cách sắp xếp thứ tự, mỗi cách để lại một khe khác nhau:

| Thứ tự | Chết ở giữa thì sao | Kết quả |
|---|---|---|
| A. `INSERT ... ON CONFLICT DO NOTHING` (thành công mới đi tiếp) → gửi email → ack | Đã ghi "đã gửi" nhưng chưa gửi | Lần giao lại thấy "đã gửi", bỏ qua: **mất email** |
| B. Kiểm tra chưa có → gửi email → `INSERT` → ack | Đã gửi nhưng chưa ghi | Lần giao lại gửi **lần hai** |

Không có thứ tự nào đóng hoàn toàn khe này, vì lý do ở mục 5.2: gửi email (ở nhà cung cấp) và ghi bảng (ở PostgreSQL) là hai nơi khác nhau. Với email xác nhận, chọn **B**: thà thỉnh thoảng trùng còn hơn mất. Khe chỉ mở khi worker chết đúng trong vài mili giây giữa hai bước, nên trùng là hiếm. Muốn đóng nốt: dùng nhà cung cấp email có hỗ trợ idempotency key, truyền `bookingId:CONFIRMATION` làm key (đúng như truyền idempotency key cho cổng thanh toán ở G4.12).

### 6.3. Thao tác tự nhiên idempotent

Nhiều consumer không cần bảng chống trùng nếu thao tác **vốn đã** idempotent:

| Consumer | Thao tác | Idempotent? |
|---|---|---|
| Báo cáo | `UPDATE report SET revenue = revenue + 500000` | ❌ trùng là cộng hai lần |
| Báo cáo | `INSERT INTO report_bookings (booking_id, amount) ... ON CONFLICT DO NOTHING`, tổng tính bằng `SUM` | ✅ |
| Trạng thái vé | `UPDATE tickets SET status = 'ISSUED' WHERE booking_id = ?` | ✅ gán giá trị tuyệt đối |
| Điểm thưởng | `points = points + 100` | ❌ cần lưu `(customer, booking_id)` đã cộng |

Quy luật giống G4.12 mục 2.1: **gán giá trị tuyệt đối** hoặc **ghi kèm khóa duy nhất** thì idempotent; **cộng dồn** thì không.

---

## 7. Khi xử lý thất bại: retry, poison message, dead letter queue

### 7.1. Phân loại lỗi trước khi thử lại

| Lỗi | Ví dụ | Xử lý |
|---|---|---|
| **Tạm thời** | Nhà cung cấp email trả 503, timeout, mất mạng | Thử lại với backoff ([G4.12](12-idempotency-retry.md) mục 8) |
| **Vĩnh viễn** (poison message) | Message thiếu `bookingId`, JSON sai định dạng, booking không tồn tại | Thử lại bao nhiêu cũng hỏng → chuyển thẳng sang DLQ |

Poison message nguy hiểm vì nó **lặp vô hạn**: worker nhận, lỗi, nack với requeue, broker giao lại, worker lại lỗi... Nó đốt CPU, làm đầy log, và (ở Kafka) chặn mọi message phía sau. Lưu ý: mặc định Spring AMQP **requeue** message khi listener ném exception (trừ một số lỗi được coi là "fatal" như lỗi chuyển đổi message), nên một bug trong listener là đủ tạo vòng lặp này nếu bạn không cấu hình giới hạn.

### 7.2. Dead letter queue (DLQ)

**DLQ** là một queue riêng chứa những message không xử lý được, để **con người** xem xét, thay vì chặn hàng hay bị vứt đi.

Trong RabbitMQ, queue có thể khai báo một **dead letter exchange** (tham số `x-dead-letter-exchange`, hoặc qua policy). Message bị chuyển sang đó ("dead-lettered") khi:

- consumer reject/nack với `requeue = false`,
- message hết TTL của nó,
- queue vượt giới hạn độ dài,
- (quorum queue) message bị giao lại quá số lần cho phép (`delivery-limit`).

Một mẫu hay gặp để **thử lại có độ trễ** với RabbitMQ: queue chính → lỗi thì gửi sang queue "chờ 30 giây" (có TTL, không ai đọc, dead-letter quay về queue chính) → hết TTL message tự quay lại. Đếm số lần thử trong header; vượt ngưỡng thì gửi sang DLQ thật.

DLQ không phải thùng rác. Cần:

1. **Cảnh báo** khi có message vào DLQ ([G7.03](../gd7-giam-sat/03-health-alerting.md)).
2. Giữ đủ thông tin: message gốc, lỗi cuối cùng, số lần thử.
3. Có cách **đưa lại** (replay) sau khi sửa bug.

### 7.3. Kafka và vấn đề "chặn đầu hàng"

Kafka không có DLQ dựng sẵn cho consumer, và consumer commit **offset** chứ không ack từng message. Nếu offset 100 của partition 2 là poison message:

```
Partition 2: ... [99 ✓][100 ✗ lỗi mãi][101][102][103] ...
                         ▲ consumer kẹt ở đây; 101, 102, 103 phải chờ
```

Consumer không thể "bỏ qua 100, xử lý 101, quay lại 100 sau" mà vẫn commit offset đúng. Cách thông dụng: thử lại vài lần, rồi **ghi message 100 sang một topic DLQ riêng** và commit offset để đi tiếp. Spring Kafka có sẵn `DeadLetterPublishingRecoverer` dùng với `DefaultErrorHandler` cho việc này. Đổi lại: message 100 giờ được xử lý **sau** 101, 102, tức thứ tự bị phá vỡ cho riêng key đó (mục 8).

---

## 8. Thứ tự message

### 8.1. Đảm bảo được gì?

| Broker | Đảm bảo |
|---|---|
| RabbitMQ | Message publish trên **một** kênh, qua **một** exchange, vào **một** queue, giao cho **một** consumer thì giữ thứ tự |
| Kafka | Thứ tự **trong một partition** (tức theo key, nếu dùng key) |

### 8.2. Thứ tự mất như thế nào

Ba nguyên nhân phổ biến:

1. **Nhiều consumer trên một queue:** m1 giao cho W1 (chậm), m2 giao cho W2 (nhanh). m2 xử lý xong trước m1.
2. **Giao lại:** m1 lỗi, quay lại hàng, được giao **sau** m2. Bài 1 (mục 10) cho thấy đúng điều này: email của b-9 (m1) được gửi lần hai **sau** email của b-10 (m2).
3. **Retry qua queue chờ hoặc DLQ:** message lỗi đi đường vòng, quay lại muộn.

Kịch bản TicketHub: khách xác nhận b-9 lúc 20:03, rồi đổi ý và hủy lúc 20:04. Hai sự kiện `BookingConfirmed(b-9)` và `BookingCancelled(b-9)` vào queue email. Worker xử lý `BookingConfirmed` bị lỗi tạm thời, quay lại hàng:

| Thứ tự xử lý thật | Email khách nhận |
|---|---|
| 1. `BookingCancelled(b-9)` | "Vé của bạn đã được hủy" |
| 2. `BookingConfirmed(b-9)` (thử lại) | "Đặt vé thành công, đây là vé của bạn" ✗ |

Khách đọc email cuối cùng, tin là mình có vé, mang mã QR đã hết hiệu lực tới cổng.

### 8.3. Thiết kế chịu sai thứ tự

| Cách | Ý tưởng | Giá |
|---|---|---|
| **Cùng key vào cùng partition** (Kafka) hoặc **một consumer hoạt động** (RabbitMQ có tính năng Single Active Consumer) | Mọi sự kiện của b-9 được xử lý tuần tự | Giới hạn song song; retry và DLQ vẫn có thể phá thứ tự |
| **Số phiên bản trong message** | Booking có `version` tăng mỗi lần đổi; consumer nhớ version cao nhất đã xử lý cho mỗi booking, bỏ qua message có version thấp hơn | Phải lưu version ở consumer |
| **Message chỉ là lời nhắc, sự thật nằm ở DB** | Consumer nhận "b-9 vừa thay đổi", đọc **trạng thái hiện tại** của b-9 từ DB rồi mới quyết định gửi email nào | Thêm một lần đọc DB; consumer phụ thuộc DB của dịch vụ booking |

Với email TicketHub, cách thứ ba đơn giản và chắc chắn nhất: trước khi gửi "đặt vé thành công", worker kiểm tra b-9 **hiện tại** còn `CONFIRMED` không. Nếu đã `CANCELLED` thì bỏ qua. Nguyên tắc chung: **đừng thiết kế mà ngầm giả định thứ tự toàn cục**. Hãy hỏi "nếu message này đến muộn, đến hai lần, hoặc đến trước message kia thì sao?".

---

## 9. Dual write và Outbox

Code "hiển nhiên" ở use case confirm:

```java
@Transactional
public Booking confirm(HoldId holdId) {
  Booking booking = /* ... */;
  bookings.save(booking);                                  // (1) ghi PostgreSQL
  broker.publish(new BookingConfirmed(booking.id()));      // (2) gửi message
  return booking;
}                                                          // (3) COMMIT khi ra khỏi method
```

Hai nơi lưu (PostgreSQL và broker) không có transaction chung. Mọi thứ tự đều có khe:

| Chuyện xảy ra | Kết quả |
|---|---|
| (2) gửi xong, rồi (3) COMMIT lỗi (vi phạm ràng buộc, DB mất kết nối) | Email "đặt vé thành công" cho một booking **không tồn tại** |
| Đổi thứ tự: COMMIT trước, publish sau; process chết giữa hai bước | Booking có thật, **không ai** gửi email. Không lỗi nào hiện ra |
| Broker tạm thời không nhận được | Phải chọn: làm hỏng cả confirm, hay mất sự kiện |

Đây là vấn đề **dual write**: ghi vào hai hệ thống mà mong chúng luôn khớp nhau.

**Transactional Outbox** giải quyết bằng cách biến hai lần ghi thành **một**: ghi sự kiện vào bảng `outbox` **trong cùng transaction** với booking. Một tiến trình riêng (relay) đọc `outbox`, publish lên broker, rồi đánh dấu đã gửi.

```
Transaction:  INSERT bookings (b-9) + INSERT outbox (BookingConfirmed b-9)  → COMMIT (cả hai hoặc không)
Relay:        đọc outbox chưa gửi → publish → đánh dấu đã gửi
```

Relay chết sau khi publish mà trước khi đánh dấu? Lần sau publish lại, tức là **trùng**. Không sao: consumer đã idempotent (mục 6). Bạn thấy đấy, at-least-once và idempotency xuất hiện ở mọi tầng. Chi tiết Outbox (đọc bảng bằng polling hay bằng change data capture) ở [G9.05](../gd9-system-design/05-pattern-phan-tan.md).

---

## 10. Luyện tập

Bài 1 và 2 chạy bằng `java TenFile.java`, không cần broker thật. Mọi kết quả mong đợi đã được chạy thử trên JDK 21. Viết file nháp **ngoài repo**.

### Bài 1: mô phỏng at-least-once, trùng lặp và DLQ

Một "broker" thu nhỏ: hàng đợi trong bộ nhớ, handler ném exception thì message được giao lại (như mất kết nối trước ack), giao quá 3 lần thì vào DLQ. Worker gửi email cho m1 rồi **chết trước khi ack** ở lần giao đầu.

Tạo `QueuePractice.java`. Phần cần viết là đoạn chống trùng trong `EmailWorker.handle` (đánh dấu `TODO`).

```java
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class QueuePractice {

  record Message(String id, String type, String bookingId) {}

  /** Worker "chết" sau khi làm xong việc nhưng TRƯỚC khi kịp ack. */
  static final class CrashBeforeAck extends RuntimeException {
    CrashBeforeAck() { super("worker chết trước khi ack"); }
  }

  /** Broker thu nhỏ, giao "ít nhất một lần". */
  static final class MiniBroker {
    private record Delivery(Message message, int attempt) {}

    private final Deque<Delivery> queue = new ArrayDeque<>();
    final List<Message> deadLetters = new ArrayList<>();
    private final int maxDeliveries;

    MiniBroker(int maxDeliveries) { this.maxDeliveries = maxDeliveries; }

    void publish(Message m) { queue.addLast(new Delivery(m, 1)); }

    interface Handler { void handle(Message m, int attempt); }

    void drain(Handler handler) {
      while (!queue.isEmpty()) {
        Delivery d = queue.pollFirst();
        try {
          handler.handle(d.message(), d.attempt());
          // ack: message bị xóa hẳn khỏi hàng đợi
        } catch (RuntimeException e) {
          if (d.attempt() >= maxDeliveries) {
            System.out.println("  -> DLQ: " + d.message().id() + " (" + e.getMessage() + ")");
            deadLetters.add(d.message());
          } else {
            System.out.println("  -> giao lại " + d.message().id() + " (" + e.getMessage() + ")");
            queue.addLast(new Delivery(d.message(), d.attempt() + 1));
          }
        }
      }
    }
  }

  static final class EmailWorker {
    final List<String> sentEmails = new ArrayList<>();
    /** Giả lập bảng sent_emails trong DB: sống sót khi worker "chết" và chạy lại. */
    private final Set<String> processed = new HashSet<>();
    private final boolean idempotent;

    EmailWorker(boolean idempotent) { this.idempotent = idempotent; }

    void handle(Message m, int attempt) {
      if (m.bookingId() == null) {
        throw new IllegalArgumentException("thiếu bookingId");     // poison message
      }
      // TODO (chỉ khi idempotent): nếu đã xử lý (type, bookingId) thì in
      //   "  bỏ qua <id>, đã xử lý <type>:<bookingId>" rồi return.
      sentEmails.add("email xác nhận " + m.bookingId());
      System.out.println("  gửi email cho " + m.bookingId() + " (lần giao " + attempt + ")");
      // TODO (chỉ khi idempotent): ghi nhận (type, bookingId) đã xử lý.
      if (m.id().equals("m1") && attempt == 1) {
        throw new CrashBeforeAck();
      }
    }
  }

  static void run(boolean idempotent) {
    System.out.println(idempotent ? "=== Worker idempotent ===" : "=== Worker ngây thơ ===");
    MiniBroker broker = new MiniBroker(3);
    broker.publish(new Message("m1", "BookingConfirmed", "b-9"));
    broker.publish(new Message("m2", "BookingConfirmed", "b-10"));
    broker.publish(new Message("m3", "BookingConfirmed", null));
    EmailWorker worker = new EmailWorker(idempotent);
    broker.drain(worker::handle);
    System.out.println("Email đã gửi: " + worker.sentEmails);
    System.out.println("DLQ: " + broker.deadLetters.stream().map(Message::id).toList());
  }

  public static void main(String[] args) {
    run(false);
    run(true);
  }
}
```

**Kết quả mong đợi:**

```
=== Worker ngây thơ ===
  gửi email cho b-9 (lần giao 1)
  -> giao lại m1 (worker chết trước khi ack)
  gửi email cho b-10 (lần giao 1)
  -> giao lại m3 (thiếu bookingId)
  gửi email cho b-9 (lần giao 2)
  -> giao lại m3 (thiếu bookingId)
  -> DLQ: m3 (thiếu bookingId)
Email đã gửi: [email xác nhận b-9, email xác nhận b-10, email xác nhận b-9]
DLQ: [m3]
=== Worker idempotent ===
  gửi email cho b-9 (lần giao 1)
  -> giao lại m1 (worker chết trước khi ack)
  gửi email cho b-10 (lần giao 1)
  -> giao lại m3 (thiếu bookingId)
  bỏ qua m1, đã xử lý BookingConfirmed:b-9
  -> giao lại m3 (thiếu bookingId)
  -> DLQ: m3 (thiếu bookingId)
Email đã gửi: [email xác nhận b-9, email xác nhận b-10]
DLQ: [m3]
```

Ba điều để đọc ra từ kết quả:

1. Worker ngây thơ: khách b-9 nhận **hai** email. Không có bug nào trong code; đó là hệ quả tự nhiên của at-least-once.
2. Thứ tự: m1 được gửi email (lần 2) **sau** m2. Giao lại phá thứ tự (mục 8.2).
3. m3 thiếu `bookingId`, lỗi vĩnh viễn, nhưng vẫn bị thử **3 lần** trước khi vào DLQ. Lãng phí. Bài 2 sửa điều này.

<details>
<summary>🔑 Lời giải Bài 1</summary>

```java
void handle(Message m, int attempt) {
  if (m.bookingId() == null) {
    throw new IllegalArgumentException("thiếu bookingId");     // poison message
  }
  String dedupKey = m.type() + ":" + m.bookingId();
  if (idempotent && processed.contains(dedupKey)) {
    System.out.println("  bỏ qua " + m.id() + ", đã xử lý " + dedupKey);
    return;
  }
  sentEmails.add("email xác nhận " + m.bookingId());
  System.out.println("  gửi email cho " + m.bookingId() + " (lần giao " + attempt + ")");
  if (idempotent) {
    processed.add(dedupKey);
  }
  if (m.id().equals("m1") && attempt == 1) {
    throw new CrashBeforeAck();
  }
}
```

Để ý khóa chống trùng là `type:bookingId` (khóa nghiệp vụ), không phải `m.id()`. Ở đây hai cách cho cùng kết quả, nhưng nếu producer gửi lại cùng sự kiện với ID mới thì chỉ khóa nghiệp vụ bắt được (mục 6.1).

Thứ tự "gửi email → ghi processed" là thứ tự B ở mục 6.2. Thử đặt lệnh "chết" vào **giữa** hai dòng đó (tức sau khi gửi, trước khi ghi `processed`) rồi chạy lại: bạn sẽ thấy email trùng quay lại, đúng như bảng ở mục 6.2 dự đoán.

</details>

### Bài 2: poison message vào thẳng DLQ

Sửa `MiniBroker.drain` để lỗi `IllegalArgumentException` (lỗi vĩnh viễn) đi **thẳng** vào DLQ, không thử lại. Chỉ chạy `run(true)`.

**Kết quả mong đợi:**

```
=== Worker idempotent ===
  gửi email cho b-9 (lần giao 1)
  -> giao lại m1 (worker chết trước khi ack)
  gửi email cho b-10 (lần giao 1)
  -> DLQ: m3 (thiếu bookingId)
  bỏ qua m1, đã xử lý BookingConfirmed:b-9
Email đã gửi: [email xác nhận b-9, email xác nhận b-10]
DLQ: [m3]
```

<details>
<summary>🔑 Lời giải Bài 2</summary>

```java
} catch (RuntimeException e) {
  if (e instanceof IllegalArgumentException || d.attempt() >= maxDeliveries) {
    System.out.println("  -> DLQ: " + d.message().id() + " (" + e.getMessage() + ")");
    deadLetters.add(d.message());
  } else {
    // ... giao lại như cũ
  }
}
```

Code thật nên phân loại bằng kiểu exception riêng (ví dụ `NonRetryableMessageException`) thay vì dựa vào `IllegalArgumentException` của Java, để một bug bất ngờ ném `IllegalArgumentException` ở chỗ khác không bị coi nhầm là "message hỏng". Với Spring AMQP, ném `AmqpRejectAndDontRequeueException` là cách báo "đừng requeue message này".

</details>

### Bài 3: Kafka offset trên giấy

Partition 0 của topic `booking-events` có các message offset 0 đến 5. Consumer C1 (auto-commit **tắt**) làm như sau: đọc 0–5; xử lý 0, 1, 2; commit offset 3; xử lý 3, 4; chết. Consumer C2 nhận partition 0.

a) C2 bắt đầu đọc từ offset nào? Những message nào bị xử lý hai lần?
b) Nếu C1 commit offset **6** ngay sau khi **đọc** (trước khi xử lý), rồi chết sau khi xử lý 3, 4: điều gì xảy ra? Đây là mức đảm bảo nào?

<details>
<summary>🔑 Đáp án Bài 3</summary>

a) Từ offset **3** (offset đã commit nghĩa là "mọi thứ trước 3 đã xong"). Message 3 và 4 bị xử lý hai lần; message 5 được xử lý lần đầu bởi C2.

b) C2 bắt đầu từ offset 6. Message 5 **không bao giờ** được xử lý: **mất**. Đây là at-most-once (commit trước, xử lý sau). Bài học: commit offset **sau** khi xử lý xong, và consumer phải idempotent vì phần đã xử lý mà chưa commit sẽ bị làm lại.

</details>

### Bài 4: tính tồn đọng

Mở bán Jazz Day: 6.000 booking trong 20 phút đầu (đều đặn), sau đó gần như không có. Worker email xử lý 4 email/giây.

a) Lúc kết thúc 20 phút, queue còn bao nhiêu message?
b) Email cuối cùng được gửi lúc nào (tính từ lúc mở bán)?
c) Muốn mọi email đến trong vòng 5 phút sau khi đặt vé, cần xử lý tối thiểu bao nhiêu email/giây?

<details>
<summary>🔑 Đáp án Bài 4</summary>

a) Tốc độ đến 6.000 ÷ 1.200 giây = 5 email/giây. Trong 1.200 giây gửi được 4 × 1.200 = 4.800. Còn **1.200** message.

b) Gửi nốt 1.200 với 4 email/giây mất 300 giây. Email cuối gửi lúc 1.200 + 300 = **1.500 giây = 25 phút** sau mở bán, tức trễ 5 phút so với lúc đặt.

c) Booking cuối cùng (đặt lúc 20:00 phút) phải được gửi trước phút 25; cách tính ở (b) cho thấy 4 email/giây vừa đủ đạt **đúng** 5 phút cho booking cuối. Nhưng đó là tính với tốc độ đều; thực tế lượng đặt dồn mạnh ở phút đầu. Câu trả lời an toàn là xử lý ít nhất bằng tốc độ đến lúc đỉnh (5 email/giây trở lên), cộng biên an toàn. Bài học: **giám sát độ dài queue và độ trễ** (consumer lag), không chỉ giám sát lỗi.

</details>

---

## 11. Áp dụng vào TicketHub: email xác nhận ở M6

Roadmap mốc M6: "Gửi email/thông báo qua queue; log, metrics, tracing". Ở M0 không có code cho phần này. Dưới đây là các quyết định để bạn mang vào design doc ở M6.

### 11.1. Quyết định 1: việc gì đi qua queue

Theo mục 2.2: đồng bộ gồm đổi trạng thái ghế, lưu booking, trả mã booking. Bất đồng bộ gồm email xác nhận, email hủy, PDF vé, điểm thưởng, báo cáo, và mời người đầu hàng chờ khi có ghế trả lại (SEAT-07 ở dạng server: event `SeatsReleased`).

### 11.2. Quyết định 2: hình dạng message

```json
{
  "messageId": "0b6f0e4e-6f33-4a52-9d6c-2a8a1c7f9e10",
  "type": "BookingConfirmed",
  "schemaVersion": 1,
  "occurredAt": "2027-03-01T13:03:12Z",
  "bookingId": "b-9",
  "eventId": "evt42",
  "customerId": "u1",
  "bookingVersion": 1
}
```

| Lựa chọn | Lý do |
|---|---|
| Gửi **ID** và dữ liệu tối thiểu, không gửi cả object booking | Message nhỏ; consumer đọc trạng thái **hiện tại** từ nguồn (mục 8.3), tránh gửi email theo dữ liệu đã cũ |
| Có `schemaVersion` | Đổi cấu trúc message sau này mà consumer cũ không vỡ |
| Có `bookingVersion` | Cho phép bỏ qua message cũ đến muộn |
| Có `occurredAt`, `messageId` | Truy vết, log, gỡ lỗi |

### 11.3. Quyết định 3: broker

RabbitMQ cho M6: exchange `booking` (loại `topic`), queue `email.confirmation` bind `booking.confirmed`, queue `email.cancellation` bind `booking.cancelled`. Durable queue, persistent message, publisher confirms, prefetch nhỏ. Cân nhắc lại Kafka ở M8 khi có nhiều dịch vụ cùng đọc sự kiện booking.

### 11.4. Quyết định 4: consumer idempotent và chịu sai thứ tự

- Khóa chống trùng: `(bookingId, emailType)`, bảng `sent_emails` (mục 6.2, thứ tự B).
- Trước khi gửi "đặt vé thành công", đọc trạng thái hiện tại của booking; đã `CANCELLED` thì bỏ qua.
- Nếu nhà cung cấp email hỗ trợ idempotency key, truyền `bookingId:emailType`.

### 11.5. Quyết định 5: lỗi và DLQ

- Lỗi tạm thời: thử lại tối đa 5 lần với backoff tăng dần (queue chờ có TTL, mục 7.2).
- Lỗi vĩnh viễn (message hỏng, booking không tồn tại): thẳng vào DLQ.
- Cảnh báo khi DLQ có message; runbook mô tả cách xem và đưa lại.

### 11.6. Quyết định 6: không dual write

Use case confirm ghi booking và bản ghi `outbox` trong **cùng transaction**; relay publish lên RabbitMQ (mục 9). Nếu ở M6 bạn chưa muốn làm Outbox, ghi rõ trong ADR rủi ro "mất email khi process chết giữa commit và publish" và kế hoạch làm Outbox ở M8.

### 11.7. Quyết định 7: background job không cần broker

Không phải việc nền nào cũng cần message queue:

| Việc | Cách đơn giản đủ dùng |
|---|---|
| Quét lượt giữ hết hạn ở M3 (sorted set ở [G4.10](10-caching-redis.md), mục 8.5) | `@Scheduled(fixedDelay = 5000)`; nhiều instance thì dùng ShedLock (hoặc advisory lock của PostgreSQL) để chỉ một instance chạy mỗi lần |
| Hàng việc nhỏ, khối lượng vừa | Bảng `jobs` trong PostgreSQL, worker lấy việc bằng `SELECT ... FOR UPDATE SKIP LOCKED` ([G4.07](07-locking-db.md)): nhiều worker cùng lấy mà không giẫm chân nhau |
| Lịch phức tạp, lưu bền | Thư viện như Quartz, JobRunr, db-scheduler |

Nguyên tắc: **bắt đầu đơn giản**, thêm broker khi có nhu cầu rõ (nhiều bên cùng nhận, khối lượng lớn, cần tách dịch vụ).

### 11.8. Test và giám sát

| # | Given | When | Then |
|---|---|---|---|
| 1 | `BookingConfirmed(b-9)` | Consumer nhận **hai lần** | Chỉ một email; bảng `sent_emails` một dòng |
| 2 | b-9 đã `CANCELLED` trong DB | Nhận `BookingConfirmed(b-9)` (đến muộn) | Không gửi email "thành công" |
| 3 | Nhà cung cấp email trả 503 hai lần rồi OK | Consumer xử lý | Gửi thành công sau 3 lần thử, có backoff |
| 4 | Message thiếu `bookingId` | Consumer xử lý | Vào DLQ ngay, không thử lại |
| 5 | Confirm thành công nhưng broker không chạy | Use case confirm | Booking vẫn lưu, sự kiện nằm trong `outbox`, được gửi khi broker chạy lại |

Integration test với broker thật dùng Testcontainers ([G5.03](../gd5-kiem-thu/03-integration-test.md)). Ba chỉ số cần trên dashboard: **độ dài queue** (hoặc consumer lag ở Kafka), **tuổi message cũ nhất** trong queue, **số message trong DLQ**.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Consumer không idempotent | At-least-once chắc chắn có lúc giao trùng | Khóa chống trùng nghiệp vụ, hoặc thao tác tự nhiên idempotent |
| Ack trước khi xử lý "cho chắc không trùng" | Thành at-most-once: chết giữa chừng là mất | Ack sau khi xử lý xong |
| Ghi DB rồi publish trong cùng method | Dual write: mất sự kiện hoặc sự kiện "ma" | Outbox |
| Không có DLQ, không giới hạn số lần thử | Poison message lặp vô hạn, chặn hàng | Giới hạn thử, DLQ, phân loại lỗi |
| DLQ không ai theo dõi | Message lỗi nằm im hàng tuần | Cảnh báo, runbook, cách replay |
| Ngầm giả định thứ tự toàn cục | Nhiều consumer, giao lại, retry đều phá thứ tự | Key/partition, version, đọc trạng thái hiện tại |
| Đưa vào queue việc quyết định tính đúng đắn (đổi trạng thái ghế) | Khách nhận "thành công" trước khi việc thật xảy ra | Việc chính làm đồng bộ, queue cho tác dụng phụ |
| Message chứa cả object to, không có version schema | Dữ liệu cũ, khó đổi cấu trúc | Gửi ID + dữ liệu tối thiểu, có `schemaVersion` |
| Nhiều consumer hơn partition (Kafka) "để chạy nhanh hơn" | Consumer thừa ngồi không | Song song tối đa bằng số partition |
| Thêm Kafka cho một việc `@Scheduled` làm được | Thêm hạ tầng không cần thiết | Bắt đầu đơn giản, đo nhu cầu |

---

## 13. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Khác nhau giữa message queue (RabbitMQ) và event log (Kafka)?</summary>

RabbitMQ: message vào queue, giao cho consumer, bị xóa sau khi ack; mỗi message ack riêng; định tuyến linh hoạt qua exchange; hợp với giao việc. Kafka: message ghi vào log theo partition, được giữ theo thời gian cấu hình dù đã đọc hay chưa; consumer group tự giữ offset, nhiều group đọc độc lập và có thể đọc lại; thứ tự đảm bảo trong partition; hợp với luồng sự kiện cho nhiều bên và khối lượng lớn. Đổi lại Kafka vận hành phức tạp hơn và một message lỗi có thể chặn cả partition nếu không chuyển nó sang DLQ.

</details>

<details>
<summary><b>Q2.</b> At-least-once, at-most-once, exactly-once khác nhau thế nào? Hệ thống của bạn chọn gì?</summary>

Khác nhau ở chỗ consumer xác nhận trước hay sau khi xử lý. Ack trước: có thể mất, không trùng (at-most-once). Ack sau: không mất, có thể trùng (at-least-once). Exactly-once theo nghĩa giao nhận tuyệt đối không đạt được qua mạng không tin cậy; thực tế làm effectively-once bằng at-least-once cộng consumer idempotent. Kafka có exactly-once trong phạm vi đọc-xử lý-ghi giữa các topic Kafka, nhưng tác dụng phụ ra ngoài vẫn cần idempotency. Với nghiệp vụ như email xác nhận vé: at-least-once + idempotent.

</details>

<details>
<summary><b>Q3.</b> Dead letter queue là gì, khi nào message vào đó?</summary>

Queue riêng chứa message không xử lý được, để con người xem xét thay vì chặn hàng hoặc mất. Message vào DLQ khi: lỗi vĩnh viễn (định dạng sai, dữ liệu không tồn tại), thử lại quá số lần, hoặc (ở RabbitMQ) bị reject không requeue, hết TTL, vượt giới hạn độ dài queue. DLQ cần cảnh báo, đủ thông tin để gỡ lỗi, và cơ chế đưa lại sau khi sửa.

</details>

<details>
<summary><b>Q4.</b> Làm sao đảm bảo các sự kiện của cùng một đơn hàng được xử lý đúng thứ tự?</summary>

Kafka: dùng ID đơn hàng làm key để mọi sự kiện của nó vào cùng partition, được một consumer xử lý tuần tự; giữ số partition ổn định. RabbitMQ: một queue với một consumer hoạt động (Single Active Consumer) cho luồng cần thứ tự. Nhưng retry và DLQ vẫn có thể phá thứ tự, nên consumer cũng nên tự bảo vệ: kèm version trong message và bỏ qua version cũ, hoặc coi message chỉ là lời nhắc và đọc trạng thái hiện tại từ nguồn sự thật trước khi hành động.

</details>

<details>
<summary><b>Q5.</b> Vì sao "lưu DB rồi publish message" có thể mất sự kiện dù code không có bug? Giải pháp?</summary>

Vì đó là hai lần ghi vào hai hệ thống không có transaction chung. Process có thể chết, hoặc broker có thể không nhận, giữa lúc commit DB và lúc publish; commit không rollback được, message chưa từng được gửi. Đảo thứ tự thì có thể gửi sự kiện cho dữ liệu chưa commit (hoặc bị rollback). Giải pháp: Transactional Outbox: ghi sự kiện vào bảng outbox trong cùng transaction với dữ liệu, một relay đọc outbox và publish; relay có thể publish trùng, nên consumer phải idempotent.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- Queue tách việc chính (đồng bộ, quyết định đúng sai) khỏi tác dụng phụ (bất đồng bộ), hấp thụ đỉnh tải, chịu được dịch vụ phụ sập. Cái giá: thêm hạ tầng, nhất quán sau, trùng, sai thứ tự.
- RabbitMQ: exchange định tuyến vào queue, ack từng message, chưa ack thì giao lại. Kafka: log theo partition, giữ lại theo thời gian, consumer group commit offset, thứ tự theo key.
- Ack sau khi xử lý = at-least-once = **có trùng**. Exactly-once thực tế = at-least-once + consumer idempotent.
- Consumer idempotent bằng khóa nghiệp vụ `(bookingId, loại email)`; luôn còn một khe nhỏ, chọn hướng "thà trùng còn hơn mất" cho email.
- Phân loại lỗi: tạm thời thì thử lại có backoff; vĩnh viễn thì thẳng vào DLQ. DLQ cần cảnh báo và cách replay.
- Thứ tự chỉ được đảm bảo trong một queue một consumer, hoặc một partition; giao lại và retry phá thứ tự. Thiết kế: key, version, đọc trạng thái hiện tại.
- Dual write gây mất hoặc thừa sự kiện; Outbox biến nó thành một transaction.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Hai trạng thái của message trong queue RabbitMQ? | Ready, Unacked |
| Worker chết trước khi ack thì message ra sao? | Quay về Ready, `redelivered = true`, giao lại |
| Trong một consumer group Kafka, một partition do mấy consumer đọc? | Đúng một |
| Commit offset 7 nghĩa là gì? | Mọi message trước offset 7 đã xử lý xong |
| Ack trước khi xử lý là mức đảm bảo nào? | At-most-once |
| Exactly-once thực tế làm thế nào? | At-least-once + consumer idempotent |
| Poison message là gì? | Message xử lý bao nhiêu lần cũng lỗi |
| Bốn lý do RabbitMQ dead-letter một message? | Reject/nack không requeue, hết TTL, queue quá dài, vượt delivery-limit (quorum queue) |
| Vì sao thứ tự bị mất khi giao lại? | Message lỗi quay lại hàng sau các message khác |
| Dual write là gì? | Ghi vào hai hệ thống (DB, broker) không có transaction chung |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không làm phần mềm: **"Vì sao đôi khi tôi nhận hai email xác nhận giống hệt nhau cho cùng một vé, và vì sao kỹ sư cố tình chọn chuyện đó thay vì để tôi không nhận được email nào?"** Nếu bạn dùng được ví dụ tiệm giặt ủi (gạch phiếu sau khi giặt hay trước khi giặt), bạn đã hiểu bài.

### 14.4. Luyện thêm

- Làm hết các bài "Tutorials" trên rabbitmq.com (bắt đầu với "Hello World", "Work Queues", "Publish/Subscribe", "Routing", "Topics"); bài "Work Queues" nói về ack và prefetch.
- Chạy Kafka bằng Docker theo "Quickstart" trên kafka.apache.org, tạo topic 3 partition, chạy 2 consumer cùng group và quan sát partition được chia ra sao.

## Đọc thêm

- *Designing Data-Intensive Applications* (Martin Kleppmann), chương 11 "Stream Processing": message broker, log, thứ tự, exactly-once; chương 9 có phần về các bài toán đồng thuận liên quan.
- Tài liệu RabbitMQ (rabbitmq.com/docs): "Consumer Acknowledgements and Publisher Confirms", "Dead Letter Exchanges", "Reliability Guide", "Quorum Queues", "Single Active Consumer".
- Tài liệu Kafka (kafka.apache.org/documentation): phần "Introduction" và mục "Message Delivery Semantics" trong phần Design.
- Chris Richardson, microservices.io: "Pattern: Transactional outbox", "Pattern: Idempotent Consumer".
- *Enterprise Integration Patterns* (Gregor Hohpe, Bobby Woolf): các mẫu Dead Letter Channel, Idempotent Receiver, Guaranteed Delivery.
- Tài liệu Spring AMQP và Spring for Apache Kafka: phần xử lý lỗi (error handling) của listener.
