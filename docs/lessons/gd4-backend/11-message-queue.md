# G4.11 — Message queue và background job

> Mức: 🟡 · Đọc trong: 45 phút · Học trước: M6 · Roadmap: GĐ4 "Message queue (Kafka, RabbitMQ), background job"

## Vì sao cần?

Khi khách đặt vé, cần: xác nhận booking, gửi email, tạo PDF vé, cập nhật báo cáo, cộng điểm thưởng. Nếu làm **tất cả** trong request:
- khách chờ 5 giây;
- máy chủ email chậm → đặt vé chậm theo;
- máy chủ email sập → **đặt vé thất bại**, dù việc chính đã xong.

**Message queue** cho phép làm việc chính ngay, còn việc phụ **xếp hàng** để làm sau, ở nơi khác.

## 1. Ý tưởng

Hình dung: **hộp thư bưu điện**. Người gửi bỏ thư vào hộp rồi đi; bưu điện lo phần còn lại. Người gửi và người nhận **không cần có mặt cùng lúc**.

```
Producer ──message──► [ Queue / Broker ] ──► Consumer (worker)
(TicketHub API)        (RabbitMQ, Kafka)       (gửi email)
```

Lợi ích:
| Lợi ích | Ví dụ |
|---|---|
| **Tách rời** (decoupling) | API không biết ai gửi email, gửi bằng gì |
| **Hấp thụ đột biến** (buffering) | 10.000 booking/phút lúc mở bán; worker xử lý đều đặn 500 email/phút |
| **Chịu lỗi** | Dịch vụ email sập 10 phút → message nằm chờ, không mất |
| **Scale độc lập** | Thêm worker khi hàng đợi dài |

## 2. Hai kiểu broker

### Message queue truyền thống (RabbitMQ, SQS)
- Message được **một** consumer xử lý rồi **xóa** khỏi hàng.
- Định tuyến linh hoạt (exchange, routing key).
- Hợp với: **giao việc** (task queue): gửi email, tạo PDF.

### Event log (Kafka, Redpanda, Pulsar)
- Message được **ghi vào log**, giữ lại nhiều ngày; mỗi **consumer group** tự nhớ đã đọc tới đâu (offset).
- Nhiều nhóm cùng đọc một log độc lập; có thể **đọc lại** từ đầu.
- Thứ tự đảm bảo **trong một partition** (theo key, ví dụ `eventId`).
- Hợp với: **phát sự kiện** cho nhiều bên, lưu lịch sử, stream processing, khối lượng rất lớn.

| | RabbitMQ | Kafka |
|---|---|---|
| Mô hình | Hàng đợi, xóa sau khi xử lý | Log bền, đọc lại được |
| Nhiều bên cùng nhận | Cần fan-out exchange | Tự nhiên (nhiều consumer group) |
| Thông lượng | Cao | Rất cao |
| Vận hành | Đơn giản hơn | Phức tạp hơn |

## 3. Đảm bảo giao nhận

| Mức | Ý nghĩa | Hệ quả |
|---|---|---|
| At-most-once | Gửi một lần, có thể **mất** | Đơn giản, chấp nhận mất |
| **At-least-once** | Không mất, nhưng có thể **trùng** | Phổ biến nhất → consumer phải **idempotent** |
| Exactly-once | Đúng một lần | Rất khó, chỉ trong phạm vi hẹp (Kafka transaction); thực tế: at-least-once + idempotent |

Consumer **ack** (xác nhận) **sau khi** xử lý xong. Sập giữa chừng → message được giao lại → có thể xử lý **lần hai** → idempotent ([G4.12](12-idempotency-retry.md)): ví dụ lưu `messageId` đã xử lý, gặp lại thì bỏ qua.

## 4. Khi xử lý thất bại

- **Retry** với độ trễ tăng dần.
- Thất bại quá N lần → chuyển vào **Dead Letter Queue (DLQ)** để người xem xét, không chặn các message sau.
- **Poison message** (message lỗi định dạng, xử lý bao nhiêu lần cũng hỏng) → DLQ ngay.
- Giám sát: độ dài hàng đợi, độ trễ tiêu thụ (consumer lag), số message vào DLQ ([G7.03](../gd7-giam-sat/03-health-alerting.md)).

## 5. Vấn đề "dual write" và Outbox

```java
@Transactional
void confirm(...) {
  bookings.save(booking);                       // ghi DB
  broker.publish(new BookingConfirmed(...));    // gửi message
}
```
- DB commit nhưng publish lỗi → mất sự kiện (khách không nhận email).
- Publish xong nhưng DB rollback → email cho booking không tồn tại.

**Transactional Outbox**: ghi sự kiện vào bảng `outbox` **trong cùng transaction** với dữ liệu; một tiến trình riêng đọc `outbox` và publish (rồi đánh dấu đã gửi). Không bao giờ lệch. Chi tiết ở [G9.05](../gd9-system-design/05-pattern-phan-tan.md).

## 6. Background job không cần broker

Không phải lúc nào cũng cần Kafka:
- **Job định kỳ**: `@Scheduled(fixedDelay = 5000)` gọi `expireHolds(now)` mỗi 5 giây (SEAT-03 ở dạng server). Nhiều instance → dùng **ShedLock** hoặc advisory lock để chỉ một instance chạy.
- **Hàng đợi trong PostgreSQL**: bảng `jobs` + `SELECT ... FOR UPDATE SKIP LOCKED` ([G4.07](07-locking-db.md)). Đủ cho khối lượng vừa phải, không thêm hạ tầng.
- **Thư viện job**: JobRunr, Quartz, db-scheduler.

Bắt đầu đơn giản; thêm broker khi có nhu cầu rõ.

## Trong TicketHub (M6)

| Việc | Cách |
|---|---|
| Hết hạn hold | `@Scheduled` + khóa để một instance chạy |
| Gửi email xác nhận / hoàn tiền | Outbox → RabbitMQ → worker email (idempotent theo `bookingId`) |
| Mời người đầu hàng chờ khi có ghế trả lại | Event `SeatsReleased` → consumer `waitlist` |
| Báo cáo doanh thu | Consumer cập nhật bảng tổng hợp |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Consumer không idempotent | Lưu ID đã xử lý; thao tác tự nhiên idempotent |
| Ghi DB rồi publish (dual write) | Outbox |
| Không có DLQ, một message lỗi chặn cả hàng | DLQ + giới hạn retry |
| Dựa vào thứ tự toàn cục | Chỉ có thứ tự trong partition; thiết kế chịu sai thứ tự |
| Đưa vào queue việc mà người dùng cần kết quả ngay | Việc chính làm đồng bộ |
| Message chứa cả object to | Gửi ID + dữ liệu tối thiểu; có version schema |

## Tóm tắt

- Queue tách rời producer/consumer, hấp thụ đột biến, chịu lỗi.
- RabbitMQ cho giao việc; Kafka cho log sự kiện, nhiều bên, đọc lại.
- At-least-once + consumer idempotent; retry + DLQ.
- Outbox giải quyết dual write; bắt đầu đơn giản (`@Scheduled`, bảng jobs).

## Bài tập

1. Liệt kê việc **đồng bộ** và **bất đồng bộ** khi khách hủy booking.
2. Worker gửi email nhận `BookingConfirmed{bookingId: b-9}` hai lần. Làm sao để khách chỉ nhận một email?
3. Vì sao "ghi DB xong rồi publish" vẫn có thể mất sự kiện dù code không có bug?

<details>
<summary>Xem đáp án</summary>

1. Đồng bộ: kiểm tra quyền và chính sách hủy, chuyển booking CANCELLED, trả ghế AVAILABLE (cùng transaction). Bất đồng bộ: hoàn tiền qua cổng thanh toán, gửi email, mời người hàng chờ, cập nhật báo cáo.
2. Bảng `sent_emails(booking_id, type)` có `UNIQUE`; trước khi gửi `INSERT ... ON CONFLICT DO NOTHING`, chỉ gửi nếu insert thành công. (Vẫn còn cửa sổ nhỏ "gửi rồi mới sập trước khi ghi"; chấp nhận hoặc dùng idempotency key của nhà cung cấp email.)
3. Process có thể sập (hoặc mạng tới broker lỗi) **giữa** lúc commit DB và lúc publish. Commit đã xong nên không rollback được, còn message chưa từng được gửi.

</details>

## Đọc thêm

- *Designing Data-Intensive Applications*, chương 11 (Stream Processing)
- rabbitmq.com/tutorials; kafka.apache.org/documentation (Introduction)
- microservices.io: "Transactional outbox"
