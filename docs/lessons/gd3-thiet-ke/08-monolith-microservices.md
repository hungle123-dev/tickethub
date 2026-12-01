# G3.08 — Modular monolith, microservices, event-driven

> Mức: 🟡 · Đọc trong: 45 phút · Học trước: M2, M8 · Roadmap: GĐ3 "Monolith vs modular monolith vs microservices, event-driven"

## Vì sao cần?

"Có nên dùng microservices không?" là một trong những câu hỏi kiến trúc gây tranh cãi nhất. Nhiều team chọn microservices quá sớm và trả giá đắt: hệ thống chậm hơn, khó debug hơn, tốn người vận hành hơn. Bài này giúp bạn biết **khi nào** chọn gì, và vì sao TicketHub **bắt đầu bằng modular monolith**.

## 1. Monolith

**Một** ứng dụng, deploy **một** lần, thường **một** database.

| Ưu | Nhược |
|---|---|
| Đơn giản: một repo, một lần build, một lần deploy | Code lớn dần, ranh giới mờ dần ("big ball of mud") |
| Gọi hàm trong bộ nhớ: nhanh, không lỗi mạng | Scale theo **cả khối** |
| Transaction trong một database: dễ nhất quán | Một lỗi bộ nhớ làm sập cả app |
| Debug, test end-to-end dễ | Nhiều team cùng sửa một codebase → giẫm chân |

Monolith **không xấu**. Rất nhiều công ty lớn chạy monolith nhiều năm.

## 2. Modular monolith

Vẫn **một** ứng dụng deploy, nhưng chia thành **module có ranh giới rõ ràng** bên trong:

```
tickethub (một app)
├── catalog   (sự kiện, địa điểm)
├── inventory (sơ đồ ghế, giữ ghế)     ← chỉ giao tiếp qua API công khai của module
├── booking   (đặt vé, hủy)
└── notification
```

- Mỗi module có **API công khai** nhỏ; phần còn lại là nội bộ (package-private, Maven module, hoặc Spring Modulith).
- Mỗi module sở hữu **bảng dữ liệu riêng**, không đọc trực tiếp bảng của module khác.
- Hưởng hầu hết lợi ích tổ chức code của microservices **mà không có** chi phí mạng và vận hành.
- Nếu sau này cần, tách một module thành service riêng **dễ hơn nhiều** vì ranh giới đã sẵn.

## 3. Microservices

Mỗi khả năng nghiệp vụ là **một service riêng**: deploy riêng, database riêng, team riêng, giao tiếp qua mạng.

| Ưu | Nhược |
|---|---|
| Deploy **độc lập** từng service | **Mọi lời gọi là lời gọi mạng**: chậm hơn, có thể lỗi, timeout |
| Scale **riêng** phần chịu tải (inventory lúc flash sale) | **Không có transaction chung** giữa service → cần Saga ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)) |
| Team tự chủ, chọn công nghệ riêng | Debug khó: cần tracing phân tán ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)) |
| Lỗi một service không làm sập tất cả (nếu thiết kế tốt) | Chi phí vận hành lớn: CI/CD, giám sát, mạng cho hàng chục service |

**Distributed monolith** (thứ tệ nhất): tách thành nhiều service nhưng chúng vẫn phải deploy cùng nhau, gọi nhau đồng bộ dày đặc, dùng chung database. Mang mọi nhược điểm của cả hai.

### Khi nào microservices đáng giá?
- **Nhiều team** (thường > 3–4 team) giẫm chân nhau trên một codebase (định luật Conway: kiến trúc phản ánh cấu trúc tổ chức).
- Các phần có **yêu cầu scale hoặc tần suất deploy rất khác nhau**.
- Team đã có **nền tảng vận hành** vững (CI/CD, giám sát, container orchestration).

Lời khuyên phổ biến (Martin Fowler, "MonolithFirst"): **bắt đầu bằng monolith (có module tốt)**, tách khi có lý do cụ thể.

## 4. Giao tiếp: đồng bộ và bất đồng bộ

| | Đồng bộ (REST, gRPC) | Bất đồng bộ (message, event) |
|---|---|---|
| Hình dung | Gọi điện: chờ người kia trả lời | Gửi tin nhắn: gửi xong làm việc khác |
| Coupling thời gian | Bên nhận **phải sống** lúc gọi | Bên nhận có thể đang tắt, xử lý sau |
| Kết quả | Có ngay | Đến sau (eventual consistency) |
| Dùng khi | Cần câu trả lời ngay (kiểm tra ghế trống) | Việc phụ, có thể trễ (gửi email, cập nhật báo cáo) |

## 5. Event-driven architecture

Service **phát sự kiện** về những gì **đã xảy ra** ("BookingConfirmed"); các service khác **đăng ký** và phản ứng. Đây là Observer ([G3.05](05-pattern-behavioral.md)) ở mức hệ thống, qua message broker (Kafka, RabbitMQ, [G4.11](../gd4-backend/11-message-queue.md)).

```
Booking ──"BookingConfirmed"──► [broker] ──► Notification (gửi email)
                                         ├─► Analytics (cập nhật doanh thu)
                                         └─► Loyalty (cộng điểm)
```

| Ưu | Nhược |
|---|---|
| Bên phát không biết bên nghe → coupling thấp | Luồng khó theo dõi ("ai xử lý sự kiện này?") |
| Thêm phản ứng mới không sửa bên phát | Eventual consistency, trùng lặp, sai thứ tự |
| Chịu được bên nghe tạm thời sập | Cần idempotency ([G4.12](../gd4-backend/12-idempotency-retry.md)) |

**Event** (đã xảy ra, thì quá khứ: `BookingConfirmed`) khác **command** (yêu cầu làm: `SendEmail`).

## 6. Chia ranh giới thế nào?

Theo **khả năng nghiệp vụ** (bounded context, [G3.09](09-ddd.md)), **không** theo tầng kỹ thuật.
- ✅ `inventory`, `booking`, `payment`, `notification`
- ❌ `database-service`, `validation-service`, `controller-service`

Dấu hiệu chia sai: một tính năng nhỏ phải sửa và deploy 4 service cùng lúc.

## Trong TicketHub

| Mốc | Kiến trúc |
|---|---|
| M0–M2 | Monolith một module, phân tầng (domain/application/infrastructure/cli) |
| M2 | Thiết kế ranh giới module (catalog, inventory, booking, notification), ghi ADR |
| M3–M6 | **Modular monolith**; gửi email qua message queue (bất đồng bộ) |
| M8 | Cân nhắc tách `inventory` (chịu tải flash sale) thành service riêng, **chỉ khi** số đo cho thấy cần; viết ADR so sánh |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Chọn microservices vì "công ty lớn dùng" | Chọn theo vấn đề thật: team, scale, deploy |
| Service dùng chung database | Mỗi service sở hữu dữ liệu riêng |
| Chuỗi gọi đồng bộ A → B → C → D | Một service chết là cả chuỗi chết; dùng bất đồng bộ khi được |
| Chia theo tầng kỹ thuật | Chia theo nghiệp vụ |
| Monolith không có ranh giới module | Modular monolith ngay từ đầu |

## Tóm tắt

- Monolith đơn giản và đủ tốt cho đa số; modular monolith thêm ranh giới rõ.
- Microservices đổi sự đơn giản lấy deploy/scale độc lập; đáng giá khi có nhiều team và nền tảng vận hành tốt.
- Đồng bộ khi cần câu trả lời ngay; bất đồng bộ/event-driven cho việc phụ, giảm coupling.
- Chia theo nghiệp vụ. TicketHub: modular monolith trước, tách khi có số đo.

## Bài tập

1. Liệt kê 4 module cho TicketHub và **một** API công khai của mỗi module.
2. Khi khách xác nhận booking, những việc nào nên **đồng bộ**, việc nào nên **bất đồng bộ**?
3. Một team 5 người đề xuất tách TicketHub thành 8 microservices ngay từ đầu. Bạn phản biện thế nào?

<details>
<summary>Xem đáp án</summary>

1. Ví dụ: `catalog.findEvent(EventId)`, `inventory.hold(EventId, seats, customer)`, `booking.confirm(HoldId)`, `notification.send(Message)`.
2. Đồng bộ: kiểm tra hold còn hạn, chuyển ghế sang BOOKED, tạo booking (phải đúng ngay, khách chờ kết quả). Bất đồng bộ: gửi email, cập nhật báo cáo, cộng điểm thưởng.
3. 5 người vận hành 8 service = chi phí CI/CD, giám sát, mạng rất lớn; chưa có số đo cần scale riêng phần nào; không có transaction chung, phải làm Saga cho mọi luồng đặt vé. Đề xuất: modular monolith với ranh giới module rõ, viết ADR nêu điều kiện cụ thể để tách (ví dụ inventory cần scale gấp 10 lần phần còn lại).

</details>

## Đọc thêm

- Martin Fowler: "MonolithFirst", "Microservices" (martinfowler.com)
- *Building Microservices* (Sam Newman), 2nd ed., chương 1–3
- *Monolith to Microservices* (Sam Newman)
- Spring Modulith docs
