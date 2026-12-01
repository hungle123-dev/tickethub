# G7.01 — Logging có cấu trúc, correlation ID

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: INF-07 · Roadmap: GĐ7 "Logging có cấu trúc (ELK/Loki)"

## Vì sao cần?

2 giờ sáng, khách hàng báo "tôi trả tiền rồi mà không có vé". Bạn không thể gắn debugger vào production. Thứ duy nhất bạn có là **log**: hệ thống đã làm gì, lúc nào, với ai. Log tốt giúp tìm ra nguyên nhân trong 5 phút; log tệ (hoặc không có) thì bạn đoán mò cả đêm.

## 1. Ba trụ cột của observability

| Trụ cột | Trả lời | Bài |
|---|---|---|
| **Logs** | Chuyện **gì** đã xảy ra, chi tiết từng sự kiện | Bài này |
| **Metrics** | **Bao nhiêu**, xu hướng theo thời gian (số request/giây, p99) | [G7.02](02-metrics-tracing.md) |
| **Traces** | Request đi **qua đâu**, chậm ở chỗ nào | [G7.02](02-metrics-tracing.md) |

**Monitoring** trả lời câu hỏi bạn đã biết trước ("CPU có cao không?"). **Observability** là khả năng trả lời câu hỏi **chưa nghĩ tới** ("vì sao chỉ khách ở sự kiện 42 dùng thẻ Visa bị lỗi?") từ dữ liệu hệ thống phát ra.

## 2. Mức log

| Mức | Dùng khi | Ví dụ TicketHub |
|---|---|---|
| `ERROR` | Có lỗi cần người xem; thao tác thất bại ngoài dự kiến | Không kết nối được cổng thanh toán sau 3 lần thử |
| `WARN` | Bất thường nhưng hệ thống tự xử lý được | Retry lần 2; hold hết hạn đúng lúc đang xác nhận |
| `INFO` | Sự kiện nghiệp vụ quan trọng | Booking `B-123` đã xác nhận, 2 ghế |
| `DEBUG` | Chi tiết để gỡ lỗi; tắt ở production | Nội dung min-heap trước khi `expireHolds` |
| `TRACE` | Cực chi tiết | Hiếm khi dùng |

Lỗi **nghiệp vụ dự kiến** (ghế đã có người giữ → 409) **không phải** `ERROR`. Nếu mọi 409 đều là ERROR, log ERROR sẽ đầy rác và không ai đọc nữa.

## 3. Log có cấu trúc (structured logging)

Log văn bản tự do khó tìm kiếm:
```
2026-12-01 10:00:01 INFO Booking confirmed for customer 77 seats A1,A2 event 42
```

Log **JSON** có trường rõ ràng, máy đọc và lọc được:
```json
{"ts":"2026-12-01T10:00:01.123Z","level":"INFO","logger":"io.tickethub.application.ConfirmBooking",
 "msg":"booking confirmed","event_id":"42","booking_id":"B-123","seat_count":2,
 "trace_id":"4bf92f3577b34da6","customer_id":"77"}
```
Giờ có thể truy vấn: "mọi log có `event_id=42` và `level=ERROR` trong 10 phút qua".

Trong Java: **SLF4J** (API) + **Logback** (cài đặt) + encoder JSON (logstash-logback-encoder, hoặc structured logging có sẵn trong Spring Boot 3.4+).

```java
private static final Logger log = LoggerFactory.getLogger(ConfirmBooking.class);

log.atInfo()
   .addKeyValue("booking_id", booking.id())
   .addKeyValue("seat_count", booking.seats().size())
   .log("booking confirmed");
```

- Dùng **tham số** (`log.info("x {}", value)`), không nối chuỗi: tránh tốn công khi mức log bị tắt.
- Ghi log ra **stdout**; hạ tầng thu gom ([G6.03](../gd6-devops/03-moi-truong-12factor.md)).

## 4. Correlation ID (trace ID)

Một request đi qua API → use case → DB → queue → worker gửi email. Làm sao gom mọi dòng log của **cùng một request**?

1. Request đến: lấy ID từ header (`traceparent` theo chuẩn W3C, hoặc `X-Request-Id`) hoặc tạo mới.
2. Đặt vào **MDC** (Mapped Diagnostic Context): mọi dòng log trong luồng đó tự có trường `trace_id`.
3. Trả ID trong header response; khách báo lỗi kèm ID → tìm ngay.
4. Gửi message lên queue: **đính ID vào message**; worker đặt lại vào MDC.

```java
// Filter đơn giản (OpenTelemetry làm việc này tự động, xem G7.02)
String id = Optional.ofNullable(req.getHeader("X-Request-Id")).orElse(UUID.randomUUID().toString());
MDC.put("trace_id", id);
try { chain.doFilter(req, res); } finally { MDC.remove("trace_id"); }
```

⚠️ MDC gắn với **thread**: với thread pool hoặc async phải chuyển MDC sang thread mới; quên `MDC.remove` thì ID bị dính sang request khác.

## 5. Không được ghi gì vào log?

- **Mật khẩu, token, API key, số thẻ, CVV** — tuyệt đối không.
- Dữ liệu cá nhân (email, số điện thoại) — hạn chế; che bớt (`h***@gmail.com`) hoặc dùng ID nội bộ.
- Toàn bộ request/response body — có thể chứa mọi thứ ở trên.

Log thường được giữ lâu, nhiều người đọc được, gửi sang hệ thống bên thứ ba: rò rỉ qua log là lỗi bảo mật thật ([G8.01](../gd8-bao-mat/01-owasp.md), mục "Logging & monitoring failures").

## 6. Thu gom và tìm kiếm log

| Bộ công cụ | Thành phần |
|---|---|
| **ELK / Elastic** | Elasticsearch (lưu, tìm kiếm full-text) + Logstash/Beats (thu gom) + Kibana (giao diện) |
| **Grafana Loki** | Chỉ đánh chỉ mục **nhãn** (service, env), không đánh chỉ mục nội dung → rẻ hơn; xem trong Grafana |
| Cloud | CloudWatch Logs, Google Cloud Logging |

Chính sách lưu trữ: ví dụ 14 ngày đầy đủ, 90 ngày cho log kiểm toán. Log tốn tiền.

## Trong TicketHub

| Mốc | Việc |
|---|---|
| M0 (INF-07) | SLF4J + Logback; CLI ghi INFO cho sự kiện nghiệp vụ; `--verbose` bật DEBUG |
| M3 | Log JSON; filter correlation ID; MDC |
| M6 | ID đi theo message qua RabbitMQ; Loki + Grafana trong Compose |

Domain **không** cần log nhiều: nó ném exception có thông tin đầy đủ; tầng application/adapter quyết định log ở mức nào.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| `catch (e) { log.error(e.getMessage()); }` mất stack trace | `log.error("msg", e)` |
| Log lỗi rồi ném lại → cùng lỗi bị log 3 lần ở 3 tầng | Log **hoặc** ném; log một lần ở nơi xử lý cuối |
| Mọi thứ là INFO, 10.000 dòng/giây | Chọn mức đúng; DEBUG tắt ở production |
| Ghi token, mật khẩu | Che dữ liệu nhạy cảm |
| `System.out.println` | Dùng logger |
| Không có correlation ID | MDC + header |

## Tóm tắt

- Logs, metrics, traces: ba trụ cột observability.
- Mức log đúng; lỗi nghiệp vụ dự kiến không phải ERROR.
- Log JSON có trường; correlation ID qua MDC, đi theo request và message.
- Không log secret, hạn chế dữ liệu cá nhân.

## Bài tập

1. Chọn mức log: (a) khách giữ ghế đã HELD; (b) job `expireHolds` giải phóng 120 hold; (c) DB timeout, retry thành công lần 2; (d) retry hết 3 lần vẫn thất bại.
2. Viết lại cho đúng: `log.info("Customer " + c.email() + " paid with card " + card.number());`
3. Vì sao MDC phải được xóa trong `finally`?

<details>
<summary>Xem đáp án</summary>

1. (a) Không log, hoặc DEBUG (đã trả 409 là đủ; metric đếm số lần từ chối). (b) INFO (một dòng có số lượng). (c) WARN. (d) ERROR kèm exception.
2. `log.info("payment succeeded customer_id={} card_last4={}", c.id(), card.last4());` — không email, không số thẻ, dùng tham số.
3. Thread được tái sử dụng trong pool; không xóa thì request kế tiếp chạy trên thread đó mang `trace_id` của request cũ → log bị gán sai, điều tra sai hướng.

</details>

## Đọc thêm

- slf4j.org/manual.html (fluent API); Spring Boot docs: "Structured Logging"
- *Observability Engineering* (Majors, Fong-Jones, Miranda)
- OWASP Logging Cheat Sheet
