# G7.02 — Metrics và distributed tracing

> Mức: 🟡 · Đọc trong: 40 phút · Học trước: M6 · Roadmap: GĐ7 "Metrics (Prometheus, Grafana), tracing (OpenTelemetry)"

## Vì sao cần?

Log cho biết chi tiết từng sự kiện, nhưng không trả lời nhanh được: "**hệ thống đang khỏe không?**", "p99 tuần này có tệ hơn tuần trước?", "request chậm 3 giây này chậm ở DB, Redis hay cổng thanh toán?". Metrics trả lời câu đầu; tracing trả lời câu sau.

## 1. Metrics

Metric = **con số theo thời gian**, có nhãn. Rẻ để lưu (gộp lại), nhanh để truy vấn, dùng cho dashboard và cảnh báo.

| Loại | Ý nghĩa | Ví dụ TicketHub |
|---|---|---|
| **Counter** | Chỉ tăng | `holds_total{result="ok"}`, `holds_total{result="rejected"}` |
| **Gauge** | Lên xuống | Số hold đang hoạt động, kích thước hàng chờ, connection pool đang dùng |
| **Histogram** | Phân phối giá trị theo các khoảng → tính được percentile | `http_server_requests_seconds` |
| **Timer** | Histogram chuyên đo thời gian | Thời gian xử lý `ConfirmBooking` |

### Nhãn (label) và cardinality
```
http_server_requests_seconds_count{method="POST", uri="/events/{id}/holds", status="201"}
```
⚠️ Mỗi tổ hợp nhãn là **một chuỗi thời gian riêng**. Nhãn `customer_id` với 1 triệu khách → 1 triệu chuỗi → hệ thống metrics sập. Nhãn chỉ dùng giá trị **ít và có giới hạn** (method, route mẫu, status). Chi tiết từng khách thuộc về log/trace.

### Hai phương pháp chọn metric

**RED** (cho mỗi service/endpoint):
- **R**ate: số request/giây
- **E**rrors: số/tỉ lệ lỗi
- **D**uration: độ trễ (p50, p95, p99)

**USE** (cho mỗi tài nguyên: CPU, RAM, connection pool, ổ đĩa):
- **U**tilization: % đang bận
- **S**aturation: hàng đợi chờ (request chờ connection)
- **E**rrors

Cộng thêm **metric nghiệp vụ**: số vé bán/phút, tỉ lệ hold → booking, số hold hết hạn. Đôi khi metric nghiệp vụ phát hiện sự cố trước metric kỹ thuật (số vé bán về 0 lúc mở bán = có vấn đề, dù CPU bình thường).

### Công cụ
- **Micrometer**: API metric cho Java (giống SLF4J cho log); Spring Boot Actuator tích hợp sẵn, xuất ở `/actuator/prometheus`.
- **Prometheus**: định kỳ **kéo (scrape)** metric từ app, lưu chuỗi thời gian, truy vấn bằng **PromQL**.
- **Grafana**: dashboard và cảnh báo.

```java
Counter.builder("tickethub.holds")
    .tag("result", "rejected")
    .register(registry)
    .increment();
```

```promql
# p99 độ trễ giữ ghế trong 5 phút gần nhất
histogram_quantile(0.99,
  sum by (le) (rate(http_server_requests_seconds_bucket{uri="/events/{id}/holds"}[5m])))

# tỉ lệ lỗi 5xx
sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
  / sum(rate(http_server_requests_seconds_count[5m]))
```

Không thể lấy trung bình của các p99 (từ nhiều instance); phải tính percentile từ **histogram gộp** như trên.

## 2. Distributed tracing

Một request "xác nhận booking":
```
trace 4bf92f…  (tổng 2.340 ms)
├─ POST /bookings                      api        2.340 ms
│  ├─ SELECT hold … FOR UPDATE         postgres      12 ms
│  ├─ POST /charges                    payment    2.250 ms   ← chậm ở đây!
│  ├─ UPDATE seats …                   postgres       8 ms
│  └─ publish booking.confirmed        rabbitmq       3 ms
│      └─ consume → send email         worker       180 ms   (bất đồng bộ)
```

- **Trace**: toàn bộ hành trình của một request. **Span**: một bước, có thời điểm bắt đầu, độ dài, thuộc tính, span cha.
- **Context propagation**: trace ID được truyền qua header HTTP (`traceparent` chuẩn W3C) và qua thuộc tính message, nên span ở service khác nối vào đúng trace.
- **Sampling**: lưu mọi trace thì quá đắt → lấy mẫu (ví dụ 10%), nhưng **giữ mọi trace lỗi hoặc chậm** (tail-based sampling).

### OpenTelemetry (OTel)
Chuẩn mở, trung lập nhà cung cấp, cho cả traces, metrics và logs:
- **Java agent**: gắn vào JVM (`-javaagent:opentelemetry-javaagent.jar`), tự tạo span cho HTTP, JDBC, Redis, RabbitMQ mà không sửa code.
- **Collector**: nhận dữ liệu, xử lý, gửi tới backend (Jaeger, Grafana Tempo, Zipkin, hoặc dịch vụ trả phí).
- Tự thêm span cho logic quan trọng:

```java
Span span = tracer.spanBuilder("suggestAdjacentSeats").startSpan();
try (Scope s = span.makeCurrent()) {
  span.setAttribute("seat.count", n);
  return seatMap.suggest(n);
} finally {
  span.end();
}
```

### Nối ba trụ cột
- Log có `trace_id` ([G7.01](01-logging.md)) → từ trace nhảy sang log của nó.
- **Exemplar**: điểm trên biểu đồ p99 gắn với một trace cụ thể → bấm vào là thấy request chậm đó.

## Trong TicketHub (M6)

- Actuator + Micrometer + Prometheus + Grafana trong Compose.
- Dashboard: RED cho API; USE cho connection pool DB, Redis; metric nghiệp vụ (vé bán/phút, hold đang hoạt động, độ dài hàng chờ).
- OTel Java agent + Tempo/Jaeger; trace đi qua RabbitMQ tới worker.
- M8: dùng dashboard này để tìm nút cổ chai khi load test ([G5.04](../gd5-kiem-thu/04-e2e-contract-load.md)).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Nhãn có ID người dùng, URL đầy đủ | Nhãn ít giá trị; route mẫu `/events/{id}` |
| Dashboard 60 biểu đồ, không ai hiểu | Bắt đầu từ RED + metric nghiệp vụ |
| Theo dõi trung bình | Percentile từ histogram |
| Trace bị đứt khi qua queue | Truyền context trong thuộc tính message |
| Lấy mẫu 1% và mất hết trace lỗi | Tail-based sampling giữ trace lỗi/chậm |

## Tóm tắt

- Metrics: counter, gauge, histogram; nhãn có giới hạn; RED cho service, USE cho tài nguyên, cộng metric nghiệp vụ.
- Prometheus kéo metric, Grafana vẽ, PromQL truy vấn.
- Tracing: trace gồm span, truyền context qua header/message; OpenTelemetry là chuẩn.
- Nối log ↔ trace ↔ metric bằng trace ID và exemplar.

## Bài tập

1. Viết 5 metric quan trọng nhất cho TicketHub M6, kèm loại và nhãn.
2. Vì sao không được dùng `seat_code` làm nhãn metric?
3. p99 của `POST /bookings` tăng từ 200ms lên 2s. Mô tả các bước điều tra bằng metrics, traces, logs.

<details>
<summary>Xem đáp án</summary>

1. `http_server_requests_seconds` (histogram; method, uri, status); `tickethub_holds_total` (counter; result); `tickethub_holds_active` (gauge); `tickethub_bookings_confirmed_total` (counter); `hikaricp_connections_pending` (gauge).
2. Mỗi sự kiện có hàng nghìn ghế × nhiều sự kiện → số chuỗi thời gian bùng nổ, tốn bộ nhớ và làm chậm Prometheus. Thông tin theo ghế thuộc về log/trace.
3. Metrics: tăng từ lúc nào? Trùng với một lần deploy? Chỉ endpoint này hay tất cả? USE: connection pool có chờ không, CPU DB? → Traces: mở vài trace chậm (exemplar), xem span nào dài (DB? cổng thanh toán?) → Logs: lọc theo trace_id của trace chậm để xem chi tiết (retry, timeout, lỗi).

</details>

## Đọc thêm

- prometheus.io/docs; grafana.com/docs
- opentelemetry.io/docs/languages/java
- Tom Wilkie: "The RED Method"; Brendan Gregg: "The USE Method"
