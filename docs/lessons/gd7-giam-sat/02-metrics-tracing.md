# G7.02 — Metrics và distributed tracing

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M6) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 1–2 giờ · Áp dụng M6: 2–3 buổi |
| **Cần biết trước** | [G7.01 Logging](01-logging.md) (correlation ID, `traceparent`) · [G0.16 Mạng](../gd0-nen-tang/16-mang-may-tinh.md) (HTTP header) · [G4.11 Message queue](../gd4-backend/11-message-queue.md) (producer, consumer) |
| **Dùng cho** | **M6** dashboard Grafana, tracing qua RabbitMQ · [G7.03](03-health-alerting.md) và [G7.04](04-slo.md) dựng cảnh báo và SLO trên các metric này · M8 tìm nút cổ chai khi load test |
| **Roadmap** | GĐ7 — Metrics (Prometheus, Grafana), RED và USE method, distributed tracing (OpenTelemetry) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Chọn đúng loại metric** (counter, gauge, histogram) cho một con số, và giải thích vì sao trung bình che giấu trải nghiệm tệ.
2. **Mô phỏng bằng tay** cách một histogram đếm vào bucket và cách `histogram_quantile` của Prometheus ước lượng p95 từ các bucket đó.
3. **Ước lượng** số chuỗi thời gian (cardinality) từ các nhãn, và phát hiện nhãn sẽ làm sập hệ thống metric.
4. **Áp dụng** RED cho service và USE cho tài nguyên để chọn metric cho TicketHub.
5. **Giải thích** mô hình scrape (kéo) của Prometheus và **viết** các câu PromQL cơ bản: `rate`, `sum by`, `histogram_quantile`.
6. **Theo dõi** một trace đi qua API → DB → queue → worker → email: span nào là con của span nào, `traceparent` mang gì qua từng chặng, và đọc ra chỗ chậm.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Metric là gì ──► 3. Counter ──► 4. Gauge ──► 5. Histogram
                                                                     │
 8. Prometheus & PromQL ◄── 7. RED / USE ◄── 6. Nhãn & cardinality ◄─┘
       │
       ▼
 9. Tracing: trace, span ──► 10. Context propagation ──► 11. OpenTelemetry
                                                               │
 15. Ôn tập ◄── 14. Phỏng vấn ◄── 13. Áp dụng M6 ◄── 12. Luyện tập
```

---

## 1. Bài toán: "web chậm quá"

### 1.1. Tình huống

20:00, Rock Night mở bán trên TicketHub M6. 20:04, nhóm chat hỗ trợ nhận 30 tin nhắn: *"web chậm quá"*, *"bấm xác nhận mãi không được"*. Bạn mở log ([G7.01](01-logging.md)). Trong 4 phút đã có **2 triệu dòng**. Bạn cần trả lời ngay:

1. Chậm **bao nhiêu**? Từ **lúc nào**? Bao nhiêu **phần trăm** khách bị ảnh hưởng?
2. Chậm ở **đâu**: DB, Redis, cổng thanh toán, hay chính API?

Log không trả lời nhanh được câu nào. Mỗi dòng log là một sự kiện riêng lẻ; muốn ra con số "p95 độ trễ theo từng phút" bạn phải đọc và tổng hợp hai triệu dòng.

### 1.2. Cách ngây thơ 1: tính từ log

```bash
grep "booking confirmed" app.log | awk '{ print $NF }' | sort -n | ...   # lấy cột duration rồi tính
```

- **Chậm và đắt:** mỗi lần hỏi lại quét toàn bộ log. Dashboard tự làm mới mỗi 30 giây thì quét liên tục.
- **Phụ thuộc định dạng log:** ai đó đổi câu log là script hỏng.
- **Không có lịch sử gọn:** muốn so "tối nay với tối thứ Bảy trước" thì phải giữ log cũ, tốn kém (log tốn tiền, xem G7.01 mục 9).

### 1.3. Cách ngây thơ 2: đo trung bình

Bạn thêm một biến đếm tổng thời gian và số request, chia ra trung bình. Giả sử trong một phút có 100 request xác nhận booking: 90 cái mất 100 ms, 10 cái mất 3.000 ms (bị kẹt chờ cổng thanh toán).

| Thống kê | Giá trị |
|---|---|
| Trung bình | (90 × 100 + 10 × 3.000) / 100 = **390 ms** |
| p50 (trung vị) | 100 ms |
| p90 | 100 ms |
| **p95** | **3.000 ms** |

390 ms trông "hơi chậm nhưng ổn". Thực tế **1 trên 10 khách chờ 3 giây**, và đó chính là 30 người đang nhắn tin. **Trung bình che giấu cái đuôi.** Đây là lý do mọi bài về độ trễ đều nói về **percentile**: p95 = 95% request nhanh hơn giá trị này.

(Mình kiểm tra lại bằng một chương trình nhỏ: trung bình 390.0, p90 100, p95 3000.)

### 1.4. Cách ngây thơ 3: nhìn log của một request chậm

Bạn tìm được một request chậm và lọc log theo `request_id`. Bạn thấy "bắt đầu xác nhận" lúc 20:04:01.000 và "booking confirmed" lúc 20:04:03.340. Mất 2,34 giây, nhưng **mất vào việc gì**? Giữa hai dòng đó có truy vấn DB, gọi cổng thanh toán, ghi DB, đẩy message. Log không có dòng nào cho từng bước (và cũng không nên có: sẽ quá nhiều).

### 1.5. Ý tưởng then chốt

Ba câu hỏi khác nhau cần ba công cụ khác nhau:

| Câu hỏi | Công cụ | Đặc điểm |
|---|---|---|
| "Hệ thống có khỏe không? Bao nhiêu, xu hướng thế nào?" | **Metrics** | Con số đã **tổng hợp sẵn** theo thời gian; rẻ, nhanh, giữ được lâu |
| "Request này chậm ở bước nào?" | **Traces** | Hành trình của **một** request qua mọi thành phần, có thời gian từng bước |
| "Chính xác chuyện gì đã xảy ra?" | **Logs** | Chi tiết từng sự kiện ([G7.01](01-logging.md)) |

Ba thứ này hay được gọi là **ba trụ cột của observability** (khả năng quan sát). Cách dùng chung trong thực tế: **metric báo có vấn đề → trace chỉ ra chỗ → log cho chi tiết**.

---

## 2. Metric là gì

### 2.1. Ví dụ đời thường: bảng điều khiển ô tô

Đồng hồ ô tô không ghi lại "lúc 8:01:03 bánh xe quay một vòng". Nó chỉ cho bạn vài **con số đã tổng hợp**: tốc độ hiện tại, tổng số km đã đi, mức xăng. Mấy con số đó đủ để biết xe có ổn không. Khi đèn báo lỗi bật, bạn mới mang xe vào gara để kiểm tra chi tiết (đó là log và trace).

### 2.2. Định nghĩa

Một **metric** là một **chuỗi thời gian** (time series): một dãy các cặp (thời điểm, giá trị số), được định danh bằng **tên** và một bộ **nhãn** (label):

```
tickethub_holds_total{result="rejected"}
   12:00:00  →  1840
   12:00:15  →  1876
   12:00:30  →  1913
```

- **Tên** nói đo cái gì: `tickethub_holds_total`.
- **Nhãn** chia nhỏ phép đo: `result="ok"` và `result="rejected"` là **hai chuỗi thời gian khác nhau**.
- **Giá trị** luôn là số. Không có chuỗi, không có ID khách hàng.

Vì chỉ lưu số đã tổng hợp, metric **rẻ**: một chuỗi lấy mẫu mỗi 15 giây chỉ có 5.760 điểm mỗi ngày, dù hệ thống xử lý 100 triệu request. Đó là điểm khác căn bản với log, nơi mỗi request sinh ra ít nhất một dòng.

Có ba loại metric chính. Mỗi loại trả lời một kiểu câu hỏi.

---

## 3. Counter: chỉ tăng

### 3.1. Ví dụ đời thường

**Công-tơ điện** trong nhà bạn. Con số chỉ tăng. Không ai nhìn công-tơ rồi nói "nhà tôi dùng 15.230 kWh"; người ta lấy **hiệu hai lần đọc** để biết tháng này dùng bao nhiêu.

### 3.2. Định nghĩa và cách dùng

**Counter** là con số **chỉ tăng** (hoặc về 0 khi ứng dụng khởi động lại). Dùng cho thứ **đếm được**: số request, số lỗi, số vé bán, số lượt giữ bị từ chối.

Giá trị thô của counter gần như vô nghĩa ("đã có 1.913 lượt bị từ chối kể từ lúc khởi động"). Thứ có nghĩa là **tốc độ tăng**: "bao nhiêu lượt bị từ chối mỗi giây trong 5 phút qua". Trong PromQL đó là hàm `rate()`:

```promql
rate(tickethub_holds_total{result="rejected"}[5m])
```

### 3.3. Từng bước: `rate` và chuyện khởi động lại

Prometheus đọc counter mỗi 15 giây. Giữa chừng, ứng dụng bị khởi động lại (counter về 0):

| Thời điểm | Giá trị đọc được | Tăng so với lần trước | Ghi chú |
|---|---|---|---|
| 0 s | 1.000 | | |
| 15 s | 1.030 | +30 | |
| 30 s | 1.090 | +60 | |
| 45 s | 12 | **+12** (không phải −1.078) | Giá trị giảm ⇒ Prometheus hiểu là counter đã reset, coi như tăng từ 0 lên 12 |
| 60 s | 40 | +28 | |

Tổng tăng trong 60 giây: 30 + 60 + 12 + 28 = 130, tức khoảng **2,2 lần mỗi giây**. Nếu bạn tự lấy "giá trị cuối trừ giá trị đầu" (40 − 1.000) sẽ ra số âm vô nghĩa. Đây là lý do **luôn dùng `rate`/`increase` cho counter**, không tự trừ. (Trên thực tế `rate` còn ngoại suy một chút ở hai đầu cửa sổ thời gian, nên con số có thể lệch nhẹ so với phép tính tay.)

Hệ quả: **counter không bao giờ được giảm** do code của bạn. Nếu bạn "trừ đi 1 khi lượt giữ bị hủy", Prometheus sẽ tưởng là reset và tính sai. Thứ lên xuống thì dùng gauge.

---

## 4. Gauge: lên xuống

### 4.1. Ví dụ đời thường

**Kim xăng** hoặc **nhiệt kế**. Giá trị hiện tại là thứ bạn quan tâm, và nó lên xuống tự nhiên.

### 4.2. Định nghĩa và cách dùng

**Gauge** là con số **chụp tại thời điểm đọc**, có thể tăng hoặc giảm. Ví dụ TicketHub:

- Số lượt giữ đang hiệu lực (`tickethub_holds_active`).
- Số message đang chờ trong hàng đợi email.
- Số kết nối DB đang dùng / đang chờ trong connection pool.
- Bộ nhớ heap của JVM đang dùng.

Với gauge, bạn đọc **trực tiếp** giá trị hoặc lấy trung bình/lớn nhất theo thời gian (`avg_over_time`, `max_over_time`). **Không** dùng `rate` cho gauge: "tốc độ tăng của số lượt giữ đang hiệu lực" hiếm khi là câu hỏi bạn muốn hỏi.

Một bẫy của gauge: nó chỉ là **ảnh chụp** tại lúc Prometheus đọc. Nếu hàng đợi vọt lên 10.000 rồi về 0 trong 5 giây, giữa hai lần đọc cách nhau 15 giây, bạn sẽ **không bao giờ thấy** cú vọt đó. Muốn bắt sự kiện ngắn, dùng counter (đếm số lần) hoặc histogram.

> ✅ **Tự kiểm tra 4:** Counter hay gauge? (a) số booking đã xác nhận; (b) số ghế còn trống của Rock Night; (c) số email gửi thất bại; (d) tuổi (giây) của message cũ nhất trong hàng đợi email.
> <details><summary>Đáp án</summary>
>
> (a) Counter, dùng `rate`/`increase` để ra "vé bán mỗi phút". (b) Gauge: lên khi lượt giữ hết hạn, xuống khi giữ ghế. (c) Counter. (d) Gauge. Đây là một metric rất tốt cho hàng đợi: "message cũ nhất đã chờ 10 phút" nói rõ khách đang bị ảnh hưởng hơn là "hàng đợi có 500 message".
> </details>

---

## 5. Histogram: phân phối, để tính percentile

### 5.1. Vì sao cần loại thứ ba

Mục 1.3 cho thấy ta cần **p95**, không phải trung bình. Nhưng tính p95 chính xác đòi hỏi giữ **mọi** giá trị độ trễ rồi sắp xếp: không rẻ chút nào khi có 1.000 request mỗi giây. Histogram là thỏa hiệp: **không giữ từng giá trị, chỉ đếm xem mỗi giá trị rơi vào khoảng nào**.

### 5.2. Ví dụ đời thường: phổ điểm thi

Sở giáo dục công bố phổ điểm: "bao nhiêu thí sinh dưới 5 điểm, dưới 7, dưới 9, tổng cộng". Không ai công bố điểm từng người, nhưng nhìn phổ điểm vẫn ước lượng được "điểm mà 95% thí sinh đạt dưới mức đó".

### 5.3. Bucket tích lũy

Histogram kiểu Prometheus có một dãy **bucket**, mỗi bucket có cận trên `le` (less than or equal). Bucket `le="0.3"` đếm **mọi** quan sát ≤ 0,3 giây, **kể cả** những quan sát đã nằm trong bucket nhỏ hơn. Vì vậy số đếm luôn tăng dần theo `le`, và bucket cuối `le="+Inf"` bằng tổng số quan sát. Thêm hai chuỗi phụ: `_sum` (tổng giá trị) và `_count` (số quan sát).

Từng bước, với bucket `0.1, 0.3, 1.0, +Inf` (giây) và 7 lần xác nhận booking mất 40, 80, 120, 250, 280, 900, 2.500 ms:

| Quan sát | `le=0.1` | `le=0.3` | `le=1.0` | `le=+Inf` | Giải thích |
|---|---|---|---|---|---|
| 0,04 s | 1 | 1 | 1 | 1 | ≤ mọi cận, nên mọi bucket +1 |
| 0,08 s | 2 | 2 | 2 | 2 | |
| 0,12 s | 2 | 3 | 3 | 3 | > 0,1 nên bucket đầu đứng yên |
| 0,25 s | 2 | 4 | 4 | 4 | |
| 0,28 s | 2 | 5 | 5 | 5 | |
| 0,90 s | 2 | 5 | 6 | 6 | |
| 2,50 s | 2 | 5 | 6 | 7 | Chỉ +Inf chứa được |

Mỗi quan sát chỉ tốn vài phép so sánh và cộng, **không cần nhớ giá trị**. Đây là lý do histogram rẻ.

Mình đưa đúng 7 giá trị này vào **Micrometer** (thư viện metric của Java, xem mục 8.4) với `PrometheusMeterRegistry`, và nội dung mà Prometheus sẽ đọc được là:

```
# TYPE tickethub_booking_confirm_seconds histogram
tickethub_booking_confirm_seconds_bucket{le="0.1"} 2
tickethub_booking_confirm_seconds_bucket{le="0.3"} 5
tickethub_booking_confirm_seconds_bucket{le="1.0"} 6
tickethub_booking_confirm_seconds_bucket{le="+Inf"} 7
tickethub_booking_confirm_seconds_count 7
tickethub_booking_confirm_seconds_sum 4.17
```

Khớp với hàng cuối bảng trên. (Micrometer còn xuất thêm một gauge `tickethub_booking_confirm_seconds_max 2.5`.)

### 5.4. `histogram_quantile` ước lượng percentile thế nào

Từ các bucket, Prometheus ước lượng quantile `q` theo ba bước:

1. **Hạng cần tìm** = q × tổng số quan sát.
2. Tìm **bucket đầu tiên** có số đếm tích lũy ≥ hạng đó.
3. **Nội suy tuyến tính** bên trong bucket ấy, giả định các quan sát rải đều từ cận dưới đến cận trên.

Ví dụ với số liệu 5 phút của `POST /bookings` trong đợt mở bán (số minh họa), bucket `0.1, 0.3, 1, 3, +Inf`:

| `le` | Tích lũy | Trong bucket |
|---|---|---|
| 0,1 | 6.000 | 6.000 |
| 0,3 | 9.000 | 3.000 |
| 1 | 9.700 | 700 |
| 3 | 9.950 | 250 |
| +Inf | 10.000 | 50 |

**p95:** hạng = 0,95 × 10.000 = 9.500. Bucket đầu tiên có tích lũy ≥ 9.500 là `le=1` (9.700). Trước nó có 9.000 quan sát, nên cần thêm 500 quan sát trong số 700 của bucket `(0,3; 1]`:

```
p95 ≈ 0,3 + (1 − 0,3) × 500 / 700 = 0,3 + 0,5 = 0,8 giây
```

**p99:** hạng 9.900, rơi vào bucket `(1; 3]`: 1 + 2 × (9.900 − 9.700) / 250 = **2,6 giây**.
**p50:** hạng 5.000, rơi vào bucket đầu `(0; 0,1]`: 0,1 × 5.000 / 6.000 ≈ **0,083 giây**.

Mình đã cài lại thuật toán này bằng Java (Bài 2, mục 12) và nhận đúng p50 = 0,0833, p95 = 0,8, p99 = 2,6.

### 5.5. Cái giá của histogram: sai số do bucket

Quay lại 7 giá trị ở mục 5.3. p95 thật là 2,5 giây (giá trị lớn nhất). Nhưng hạng 0,95 × 7 = 6,65 rơi vào bucket `+Inf`, và histogram **không biết gì** về khoảng trên 1 giây. Prometheus trả về cận trên của bucket hữu hạn cuối cùng: **1 giây**. p50 thật là 0,25 giây, nội suy cho ra 0,2 giây.

Bài học thực tế:

- **Đặt cận bucket ngay tại các ngưỡng bạn quan tâm**, ví dụ ngưỡng SLO 300 ms ([G7.04](04-slo.md)). Khi đó câu hỏi "bao nhiêu phần trăm request dưới 300 ms" có câu trả lời **chính xác** (lấy thẳng `le="0.3"` chia `+Inf`), không phải nội suy.
- Bucket phải phủ được vùng chậm. Nếu p99 có thể lên 5 giây, cần bucket 3, 5, 10 giây.
- Nhiều bucket thì chính xác hơn nhưng tốn chuỗi thời gian hơn (mục 6).

### 5.6. Vì sao không lấy trung bình của các p95?

Bạn có 3 instance API, mỗi cái tự tính p95. Có thể lấy trung bình ba con số đó không? **Không.** Instance 1 xử lý 9.000 request nhanh, instance 3 xử lý 1.000 request rất chậm; trung bình cộng ba p95 coi chúng nặng như nhau. Percentile **không cộng/trung bình được**. Nhưng **bucket thì cộng được**: cộng số đếm của bucket `le=0.3` của ba instance là ra số đếm của cả hệ thống. Vì thế ta gửi bucket lên Prometheus và tính percentile **sau khi** gộp (`sum by (le)` ở mục 8).

Micrometer có thể tự tính percentile ngay trong ứng dụng (`publishPercentiles(0.95)`), nhưng các con số đó **không gộp được** giữa các instance. Với hệ có nhiều instance, ưu tiên histogram.

> ✅ **Tự kiểm tra 5:** Với bảng ở mục 5.4, (a) tỉ lệ request xác nhận trong ≤ 300 ms là bao nhiêu? (b) Ước lượng p90.
> <details><summary>Đáp án</summary>
>
> (a) 9.000 / 10.000 = 90%, chính xác, vì 0,3 là cận bucket.
> (b) Hạng 9.000. Bucket đầu tiên có tích lũy ≥ 9.000 là `le=0.3` (đúng bằng 9.000). Nội suy: 0,1 + 0,2 × (9.000 − 6.000) / 3.000 = **0,3 giây**.
> </details>

---

## 6. Nhãn và cardinality: cách làm sập hệ thống metric

### 6.1. Mỗi tổ hợp nhãn là một chuỗi thời gian

Spring Boot đo mọi request HTTP vào metric `http_server_requests_seconds` với các nhãn như `method`, `uri`, `status` (và vài nhãn khác). Mỗi **tổ hợp giá trị** nhãn là một chuỗi riêng:

```
http_server_requests_seconds_count{method="POST", uri="/events/{id}/holds", status="201"}
http_server_requests_seconds_count{method="POST", uri="/events/{id}/holds", status="409"}
http_server_requests_seconds_count{method="GET",  uri="/events/{id}/seats", status="200"}
...
```

Số chuỗi thời gian khác nhau gọi là **cardinality**. Prometheus giữ chỉ mục và dữ liệu gần đây của **mỗi** chuỗi trong RAM, nên cardinality quyết định trực tiếp bộ nhớ và tốc độ.

### 6.2. Tính thử

Giả sử TicketHub M6 có:

- Tổ hợp (method, uri, status) thực sự xuất hiện: khoảng 15 route × 4 status thường gặp = **60**.
- Histogram 5 bucket + `_sum` + `_count` = **7** chuỗi mỗi tổ hợp.
- **3** instance (Prometheus tự gắn nhãn `instance`).

60 × 7 × 3 = **1.260 chuỗi**. Hoàn toàn ổn.

Giờ một bạn thêm nhãn `customer_id` "để biết khách nào chậm". Với 200.000 khách hoạt động trong đợt mở bán, nếu mỗi khách chỉ chạm vào trung bình 5 tổ hợp (method, uri, status):

200.000 × 5 × 7 × 3 = **21 triệu chuỗi**. Prometheus hết RAM, truy vấn treo, dashboard trống trơn **đúng lúc bạn cần nó nhất**.

### 6.3. Quy tắc

- Giá trị nhãn phải **ít và có giới hạn biết trước**: method, route **mẫu** (`/events/{id}`, không phải `/events/rock-night`), status, tên khu (`VIP`, `Standard`), kết quả (`ok`, `rejected`).
- **Không bao giờ** làm nhãn: ID khách, ID booking, mã ghế, email, URL đầy đủ, message lỗi, timestamp.
- Chi tiết từng khách/từng request thuộc về **log và trace**, không phải metric.

> ✅ **Tự kiểm tra 6:** Nhãn nào an toàn? (a) `zone` (VIP/Standard/Balcony); (b) `seat_code`; (c) `event_id`; (d) `payment_provider` (2 nhà cung cấp).
> <details><summary>Đáp án</summary>
>
> (a) An toàn: vài giá trị. (b) Không: hàng nghìn ghế mỗi sự kiện × nhiều sự kiện. (c) **Tùy**: nếu hệ thống chỉ có vài chục sự kiện đang mở bán thì chấp nhận được và rất hữu ích ("sự kiện nào đang lỗi?"); nếu có hàng chục nghìn sự kiện tích lũy theo thời gian thì không. Đây là quyết định cần ghi lại lý do. (d) An toàn.
> </details>

---

## 7. Chọn metric nào: RED, USE và metric nghiệp vụ

Bắt đầu một dashboard từ con số 0, người ta hay vẽ mọi thứ có thể vẽ: 60 biểu đồ, không ai hiểu. Hai "công thức" sau giúp chọn đúng.

### 7.1. RED: cho mỗi service, mỗi endpoint

Do Tom Wilkie đề xuất, nhìn từ phía **người gọi**:

| Chữ | Ý nghĩa | PromQL minh họa cho `POST /bookings` |
|---|---|---|
| **R**ate | Số request mỗi giây | `sum(rate(http_server_requests_seconds_count{uri="/bookings"}[5m]))` |
| **E**rrors | Số (hoặc tỉ lệ) request lỗi | Tỉ lệ 5xx, mục 8.3 |
| **D**uration | Độ trễ, theo percentile | p95 từ histogram, mục 8.3 |

### 7.2. USE: cho mỗi tài nguyên

Do Brendan Gregg đề xuất, nhìn vào **tài nguyên** (CPU, RAM, ổ đĩa, connection pool, thread pool):

| Chữ | Ý nghĩa | Ví dụ: connection pool DB (HikariCP, mặc định tối đa 10 kết nối) |
|---|---|---|
| **U**tilization | Phần trăm thời gian/dung lượng đang bận | Số kết nối đang dùng / 10 |
| **S**aturation | Lượng việc phải **xếp hàng chờ** | Số thread đang chờ lấy kết nối |
| **E**rrors | Lỗi của tài nguyên | Số lần chờ kết nối quá hạn (timeout) |

**Saturation** là chữ hay bị bỏ qua mà quan trọng nhất. Pool 10 kết nối đang dùng 10/10 (utilization 100%) chưa chắc đã có vấn đề. Nhưng có 300 thread đang **chờ** kết nối thì mọi request đều chậm, dù CPU của DB chỉ 30%.

### 7.3. RED và USE bổ sung cho nhau

RED cho biết **triệu chứng** ("POST /bookings chậm"). USE giúp tìm **nguyên nhân** ("vì pool DB bão hòa"). Bài [G7.03](03-health-alerting.md) sẽ dùng đúng sự phân chia này: cảnh báo theo RED (triệu chứng), điều tra bằng USE (nguyên nhân).

Sách *Site Reliability Engineering* của Google (chương 6) có một bộ tương tự gọi là **bốn tín hiệu vàng**: latency, traffic, errors, saturation.

### 7.4. Metric nghiệp vụ

Cộng thêm vài con số mà **người bán vé** quan tâm:

- Số vé bán mỗi phút (`increase(tickethub_bookings_confirmed_total[1m])`).
- Tỉ lệ lượt giữ chuyển thành booking.
- Số lượt giữ hết hạn mà không được xác nhận.

Metric nghiệp vụ đôi khi phát hiện sự cố **trước** metric kỹ thuật. Ví dụ: số vé bán mỗi phút về 0 lúc 20:01 ngay sau khi mở bán, trong khi CPU, độ trễ, tỉ lệ 5xx đều bình thường. Có thể nút "Xác nhận" trên giao diện bị lỗi JavaScript và không gửi request nào: server không lỗi gì vì **không nhận được gì**.

---

## 8. Prometheus: thu thập và truy vấn

### 8.1. Mô hình scrape (kéo)

Prometheus **chủ động đến hỏi** ứng dụng, thay vì ứng dụng tự gửi đi:

```
                         mỗi scrape_interval (vd 15s)
  Prometheus ──── GET http://api-1:8080/actuator/prometheus ────► API instance 1
      │       ──── GET http://api-2:8080/actuator/prometheus ────► API instance 2
      │       ──── GET http://worker-1:8080/actuator/prometheus ─► Email worker
      │
      ├─► lưu vào TSDB (cơ sở dữ liệu chuỗi thời gian) trên đĩa
      ├─► đánh giá rule cảnh báo mỗi evaluation_interval ──► Alertmanager (G7.03)
      └─► trả lời truy vấn PromQL ◄── Grafana (dashboard)
```

Từng bước của **một lần scrape**:

1. Prometheus có danh sách **target** (đích): khai báo tĩnh trong file cấu hình, hoặc tự phát hiện (service discovery) từ Kubernetes, Docker...
2. Đến lượt, nó gửi `GET /actuator/prometheus` tới target.
3. Ứng dụng trả về **văn bản** dạng như mục 5.3: mỗi dòng là `tên{nhãn} giá_trị`. Đó là **ảnh chụp** giá trị hiện tại của mọi metric.
4. Prometheus gắn **thời điểm scrape** và nhãn `job`, `instance` vào từng dòng, rồi lưu.
5. Nó cũng ghi một chuỗi đặc biệt `up{job=..., instance=...}`: 1 nếu scrape thành công, 0 nếu thất bại. `up == 0` là cách đơn giản nhất để biết một target đã chết.

Một cấu hình tối thiểu:

```yaml
# prometheus.yml (minh họa cho Docker Compose ở M6)
global:
  scrape_interval: 15s        # mặc định của Prometheus là 1m nếu không khai báo
scrape_configs:
  - job_name: tickethub-api
    metrics_path: /actuator/prometheus
    static_configs:
      - targets: ["api:8080"]
```

Mặc định Prometheus giữ dữ liệu **15 ngày** (`--storage.tsdb.retention.time`).

### 8.2. Kéo hay đẩy: đánh đổi

| | Kéo (Prometheus) | Đẩy (app gửi đi, vd StatsD, OTLP push) |
|---|---|---|
| Biết target chết? | **Có**, tự nhiên: scrape thất bại thì `up = 0` | Khó: "không nhận được gì" có thể là chết, cũng có thể là không có traffic |
| Kiểm soát tải | Prometheus quyết định tần suất | App có thể gửi dồn dập |
| Job ngắn (chạy 10 giây rồi tắt) | **Khó**: có khi chưa kịp scrape đã tắt. Prometheus có Pushgateway cho trường hợp này | Tự nhiên |
| Mạng | Prometheus phải **gọi được vào** app | App chỉ cần gọi ra |

TicketHub M6 là service chạy liên tục, nên mô hình kéo hợp lý.

### 8.3. PromQL cơ bản

**PromQL** là ngôn ngữ truy vấn của Prometheus. Ba khái niệm:

- **Instant vector:** giá trị mới nhất của nhiều chuỗi, ví dụ `tickethub_holds_active`.
- **Range vector:** các mẫu trong một cửa sổ thời gian, ví dụ `tickethub_holds_total[5m]`. Chỉ dùng làm đầu vào cho hàm như `rate`.
- **Gộp:** `sum`, `avg`, `max` ... `by (nhãn)` để gộp nhiều chuỗi, giữ lại nhãn được liệt kê.

Các câu dưới đây là **minh họa**: tên metric và nhãn đúng với cách Spring Boot Actuator + Micrometer đặt tên, nhưng `uri` cụ thể phụ thuộc API thật của bạn ở M3. Lưu ý Spring Boot chỉ xuất bucket cho `http_server_requests_seconds` khi bạn bật `management.metrics.distribution.percentiles-histogram.http.server.requests=true`.

**Rate:** số request xác nhận booking mỗi giây, cả hệ thống:

```promql
sum(rate(http_server_requests_seconds_count{method="POST", uri="/bookings"}[5m]))
```

**Errors:** tỉ lệ 5xx:

```promql
  sum(rate(http_server_requests_seconds_count{uri="/bookings", status=~"5.."}[5m]))
/
  sum(rate(http_server_requests_seconds_count{uri="/bookings"}[5m]))
```

**Duration:** p95 độ trễ xác nhận booking:

```promql
histogram_quantile(
  0.95,
  sum by (le) (
    rate(http_server_requests_seconds_bucket{method="POST", uri="/bookings"}[5m])
  )
)
```

Đọc từ trong ra ngoài:

1. `http_server_requests_seconds_bucket{...}[5m]`: mẫu 5 phút qua của **mọi** bucket, của **mọi** instance.
2. `rate(...)`: mỗi bucket là một counter, nên lấy tốc độ tăng.
3. `sum by (le)`: cộng các instance lại, **giữ nguyên nhãn `le`** (mục 5.6: bucket cộng được). Nếu quên `by (le)`, mọi bucket bị cộng thành một số và `histogram_quantile` không còn gì để tính.
4. `histogram_quantile(0.95, ...)`: nội suy như mục 5.4.

**Saturation của pool DB** (tên metric của HikariCP qua Micrometer):

```promql
max(hikaricp_connections_pending{pool="HikariPool-1"})
```

### 8.4. Trong code Java: Micrometer

**Micrometer** với metric giống SLF4J với log: một API chung, phía sau gắn được nhiều hệ thống (Prometheus, Datadog...). Spring Boot Actuator đã tự đo HTTP, JVM, connection pool. Bạn chỉ thêm metric nghiệp vụ:

```java
// Counter có nhãn
Counter.builder("tickethub.holds")
    .tag("result", "rejected")
    .register(registry)
    .increment();

// Gauge đọc giá trị từ một đối tượng có sẵn
Gauge.builder("tickethub.holds.active", activeHolds, AtomicInteger::get).register(registry);

// Timer với bucket đặt đúng ngưỡng SLO
Timer confirm = Timer.builder("tickethub.booking.confirm")
    .serviceLevelObjectives(Duration.ofMillis(100), Duration.ofMillis(300), Duration.ofSeconds(1))
    .register(registry);
confirm.record(Duration.ofMillis(250));
```

Micrometer đổi tên theo quy ước Prometheus: dấu chấm thành gạch dưới, counter thêm hậu tố `_total`, timer thêm `_seconds`. Kết quả chạy thật của đoạn trên (Micrometer 1.15.3) cho ra `tickethub_holds_total{result="rejected"}`, `tickethub_holds_active`, và các dòng `tickethub_booking_confirm_seconds_bucket{le=...}` như mục 5.3.

---

## 9. Distributed tracing: trace và span

### 9.1. Ví dụ đời thường: theo dõi đơn hàng

Bạn đặt một món hàng online. Trang theo dõi đơn hiện: *đã xác nhận 10:00 → đóng gói 10:20 → rời kho Hà Nội 14:00 → đến kho TP.HCM hôm sau 08:00 → đang giao 09:30 → đã giao 11:00*. Nhìn vào là biết đơn **chậm ở chặng nào** (kho Hà Nội giữ hàng 3 tiếng 40 phút). Mọi chặng đều gắn **mã vận đơn**.

Tracing làm đúng việc đó cho một request: mã vận đơn là **trace ID**, mỗi chặng là một **span**.

### 9.2. Định nghĩa

| Khái niệm | Là gì |
|---|---|
| **Trace** | Toàn bộ hành trình của một request (hoặc một thao tác) qua mọi thành phần. Định danh bằng **trace ID** (16 byte) |
| **Span** | Một **bước** trong hành trình: một lần xử lý HTTP, một truy vấn DB, một lần gửi message. Có span ID (8 byte), tên, thời điểm bắt đầu, thời lượng, **span cha**, thuộc tính (attribute), trạng thái lỗi |
| **Span context** | Phần cần truyền đi để bước sau nối được vào: trace ID, span ID hiện tại, cờ lấy mẫu |
| **Span kind** | Vai trò của span: `SERVER` (nhận request), `CLIENT` (gọi ra ngoài), `PRODUCER` (gửi message), `CONSUMER` (nhận message), `INTERNAL` (xử lý nội bộ) |

Các span nối với nhau bằng quan hệ **cha–con** thành một cây. Span gốc là span đầu tiên của trace.

### 9.3. Một trace đầy đủ của "xác nhận booking"

Kiến trúc M6: API nhận `POST /bookings`, đọc DB, gọi cổng thanh toán, ghi DB, đẩy message `booking.confirmed` vào RabbitMQ. Worker nhận message và gửi email qua SMTP.

```
trace 4bf92f3577b34da6a3ce929d0e0e4736                          0ms        1000ms       2000ms
│
├─ [SERVER]   POST /bookings              api       2.340 ms   ████████████████████████████
│  ├─ [CLIENT]   SELECT holds ... FOR UPDATE  postgres   12 ms  █
│  ├─ [CLIENT]   POST /charges            payment   2.250 ms    ███████████████████████████   ← đây
│  ├─ [CLIENT]   UPDATE seats ...         postgres      8 ms                                █
│  ├─ [CLIENT]   INSERT bookings ...      postgres      6 ms                                █
│  └─ [PRODUCER] booking.confirmed publish rabbitmq     3 ms                                █
│     └─ [CONSUMER] booking.confirmed process  worker 180 ms                                ██
│        └─ [CLIENT]  SMTP send           smtp       160 ms                                 ██
```

Đọc trace này:

- Request mất 2.340 ms, trong đó **2.250 ms là chờ cổng thanh toán**. DB tổng cộng chỉ 26 ms. Không cần đoán, không cần thêm log.
- Phần email (180 ms) chạy **sau** khi API đã trả lời khách, vì là bất đồng bộ qua queue. Nó nằm trong cùng trace nhưng **không** làm khách chờ thêm.

So với mục 1.4: log chỉ cho bạn "bắt đầu" và "kết thúc", trace cho bạn **từng bước có thời lượng**.

### 9.4. Self time và đường găng

Hai khái niệm giúp đọc trace nhanh:

- **Self time** của một span = thời lượng của nó trừ thời lượng các span con (chạy tuần tự). Span `POST /bookings` có self time = 2.340 − (12 + 2.250 + 8 + 6 + 3) = **61 ms**: thời gian API tự xử lý (kiểm tra, ánh xạ dữ liệu...).
- **Đường găng** (critical path): chuỗi span mà nếu bất kỳ span nào nhanh lên thì cả request nhanh lên. Ở đây là `POST /charges`. Tối ưu truy vấn DB từ 12 ms xuống 2 ms gần như không ai nhận ra.

---

## 10. Context propagation: trace ID đi qua ranh giới thế nào

Trace chỉ nối được nếu **mỗi bên biết mình là con của ai**. Đó là việc của **context propagation** (truyền ngữ cảnh). Chuẩn chung là header `traceparent` của W3C Trace Context mà bạn đã gặp ở [G7.01](01-logging.md):

```
traceparent: 00-<trace id 32 hex>-<span id của bên gửi 16 hex>-<cờ 2 hex>
```

### 10.1. Từng chặng

Giả sử trình duyệt không gửi `traceparent` (trace bắt đầu ở API). Các span ID dưới đây là giá trị minh họa.

| Chặng | Ai làm gì | Trace ID | Span mới | Cha của span mới | Mang đi |
|---|---|---|---|---|---|
| 1 | API nhận `POST /bookings`, không thấy `traceparent` → **tạo trace mới** | `4bf9…4736` | `a1` (SERVER) | (không có, là gốc) | |
| 2 | API truy vấn Postgres qua JDBC | `4bf9…4736` | `b2` (CLIENT) | `a1` | Không có header với DB; span chỉ ghi phía API |
| 3 | API gọi `POST /charges` của cổng thanh toán | `4bf9…4736` | `c3` (CLIENT) | `a1` | Header `traceparent: 00-4bf9…4736-c3…-01` |
| 4 | API publish `booking.confirmed` | `4bf9…4736` | `d4` (PRODUCER) | `a1` | **Header của message** AMQP: `traceparent: 00-4bf9…4736-d4…-01` |
| 5 | Worker nhận message, đọc header | `4bf9…4736` | `e5` (CONSUMER) | `d4` | |
| 6 | Worker gửi email qua SMTP | `4bf9…4736` | `f6` (CLIENT) | `e5` | |

Ba điểm cần để ý:

- **Trace ID không đổi** suốt hành trình; **span ID đổi** ở mỗi bước. Phần thứ ba của `traceparent` là span ID **của bên gửi**, để bên nhận biết cha của mình.
- **Chặng 4 là chỗ trace hay đứt.** HTTP có header sẵn, nhưng message trong queue thì không tự nhiên mang ngữ cảnh. Nếu không ai chép `traceparent` vào header của message, worker sẽ tạo một trace **mới**, và bạn có hai trace rời nhau.
- Quan hệ giữa producer và consumer có hai cách mô hình hóa: consumer là **con** của producer (như bảng trên), hoặc consumer bắt đầu trace riêng và **liên kết** (span link) về producer. Cách thứ hai hợp với trường hợp một message được xử lý rất lâu sau, hoặc một lần xử lý gom nhiều message. Thư viện bạn dùng sẽ chọn sẵn một cách; hãy biết cả hai để đọc trace không bị bối rối.

### 10.2. Bên trong một tiến trình: ngữ cảnh "hiện tại"

Trong cùng một tiến trình, OpenTelemetry giữ **span hiện tại** trong một ngữ cảnh gắn với thread (cùng ý tưởng với MDC ở G7.01). Khi thư viện JDBC tạo span `b2`, nó hỏi "span hiện tại là gì?" và nhận `a1`, nên `b2` thành con của `a1`. Đó là lý do code tạo span thủ công luôn có `makeCurrent()` (mục 11.3), và cũng là lý do ngữ cảnh bị mất khi chuyển việc sang thread khác mà không chép theo.

---

## 11. OpenTelemetry

### 11.1. Là gì

**OpenTelemetry** (OTel) là một chuẩn mở, trung lập nhà cung cấp, cho cả traces, metrics và logs. Nó gồm:

| Thành phần | Việc |
|---|---|
| **API** | Interface để code tạo span, đặt attribute (`Tracer`, `Span`) |
| **SDK** | Cài đặt phía sau API: lấy mẫu, gom lô, xuất dữ liệu |
| **Instrumentation** | Code tự động tạo span cho thư viện phổ biến (HTTP server/client, JDBC, Redis, RabbitMQ...) |
| **Java agent** | Gói sẵn SDK + instrumentation, gắn vào JVM bằng `-javaagent:` mà **không sửa code** |
| **OTLP** | Giao thức để gửi dữ liệu đi |
| **Collector** | Tiến trình riêng nhận dữ liệu, xử lý (lọc, lấy mẫu), rồi gửi tới backend |
| **Backend** | Nơi lưu và xem trace: Jaeger, Grafana Tempo, Zipkin, hoặc dịch vụ trả phí |

```
API ──(OTel Java agent)──► OTLP ──► Collector ──► Tempo/Jaeger ◄── Grafana
Worker ──(agent)─────────► OTLP ──┘
```

### 11.2. Bật bằng Java agent

```bash
java -javaagent:/opt/opentelemetry-javaagent.jar \
     -jar tickethub-api.jar
# cấu hình bằng biến môi trường, ví dụ:
#   OTEL_SERVICE_NAME=tickethub-api
#   OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-collector:4318
#   OTEL_TRACES_SAMPLER=parentbased_traceidratio
#   OTEL_TRACES_SAMPLER_ARG=0.1
```

Agent tự tạo span cho các thư viện được hỗ trợ, tự truyền `traceparent` qua HTTP và qua header message của các thư viện messaging được hỗ trợ, và (với Logback) tự đặt `trace_id`, `span_id` vào MDC để log có trace ID. Đây là cách nối log với trace mà G7.01 nhắc tới.

### 11.3. Tạo span thủ công cho logic quan trọng

Agent không biết hàm `suggestAdjacentSeats` của bạn quan trọng. Muốn nó hiện trong trace, tạo span bằng API:

```java
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import java.util.List;

public class SeatSuggestions {
  private static final Tracer TRACER = GlobalOpenTelemetry.getTracer("io.tickethub.booking");

  static List<String> suggestAdjacentSeats(String eventId, int count) {
    Span span =
        TRACER
            .spanBuilder("suggestAdjacentSeats")
            .setSpanKind(SpanKind.INTERNAL)
            .setAttribute("tickethub.event_id", eventId)
            .setAttribute("tickethub.seat_count", count)
            .startSpan();
    try (Scope scope = span.makeCurrent()) {      // span này thành "hiện tại": span con sẽ nối vào nó
      List<String> seats = List.of("C5", "C6");   // thuật toán thật ở SEAT-05
      span.setAttribute("tickethub.found", seats.size());
      return seats;
    } catch (RuntimeException e) {
      span.recordException(e);
      span.setStatus(StatusCode.ERROR, e.getMessage());
      throw e;
    } finally {
      span.end();                                 // quên end() thì span không bao giờ được gửi
    }
  }
}
```

Đoạn này biên dịch được với `opentelemetry-api` 1.49.0 (mình đã chạy thử). Khi không có SDK hay agent, `GlobalOpenTelemetry` trả về bản "không làm gì", nên code vẫn chạy bình thường trong unit test.

Attribute của span **được phép** chứa giá trị nhiều loại (event ID, số ghế) vì trace được lưu theo từng request, không bị vấn đề cardinality như nhãn metric. Nhưng vẫn áp dụng quy tắc "không ghi dữ liệu nhạy cảm" của G7.01.

### 11.4. Lấy mẫu (sampling)

Lưu **mọi** trace của 1.000 request mỗi giây rất tốn. Có hai cách lấy mẫu:

| Cách | Quyết định lúc nào | Ưu | Nhược |
|---|---|---|---|
| **Head-based** (vd `parentbased_traceidratio` 0,1) | Ngay khi trace **bắt đầu**, dựa trên trace ID; quyết định truyền theo cờ trong `traceparent` | Rẻ, đơn giản, cả trace được giữ hoặc bỏ đồng bộ | Quyết định khi **chưa biết** request có lỗi/chậm không: giữ 10% nghĩa là **mất 90% trace lỗi** |
| **Tail-based** (trong Collector) | Sau khi trace **kết thúc**, xem toàn bộ span | Giữ được **mọi** trace lỗi hoặc chậm, bỏ bớt trace bình thường | Collector phải giữ span trong bộ nhớ chờ trace xong; phức tạp hơn khi có nhiều Collector |

Mặc định của SDK OTel là `parentbased_always_on`: giữ tất cả. Với TicketHub M6 (lưu lượng nhỏ, chạy trên máy bạn), giữ tất cả là được. Lấy mẫu trở thành vấn đề ở M8 khi load test.

### 11.5. Nối ba trụ cột

- **Log → trace:** mỗi dòng log có `trace_id`. Từ một dòng log lỗi, mở thẳng trace của nó.
- **Trace → log:** từ một span chậm, lọc log theo `trace_id` để xem chi tiết.
- **Metric → trace:** **exemplar** là một trace ID mẫu được gắn kèm một điểm dữ liệu histogram. Trên biểu đồ p95 trong Grafana, bấm vào điểm cao bất thường là mở được một trace cụ thể đã rơi vào bucket chậm đó. Prometheus cần bật tính năng lưu exemplar (`--enable-feature=exemplar-storage`).

---

## 12. Luyện tập

### Bài 1: tính `rate` bằng tay

Counter `tickethub_bookings_confirmed_total` được đọc mỗi 15 giây: 500, 560, 650, 20 (app khởi động lại), 80. Tính tổng số booking trong 60 giây và tốc độ trung bình mỗi giây.

<details>
<summary>Đáp án</summary>

Các đoạn tăng: +60, +90, reset nên +20, +60. Tổng **230** booking trong 60 giây, khoảng **3,8 booking/giây**. Nếu lấy 80 − 500 sẽ ra −420, vô nghĩa.

</details>

### Bài 2: tự cài `histogram_quantile`

Viết chương trình Java (file nháp ngoài repo) có `record Bucket(double le, double cumulativeCount)` và hàm `histogramQuantile(double q, List<Bucket> buckets)` theo ba bước ở mục 5.4. Xử lý trường hợp rơi vào bucket `+Inf` như Prometheus (trả về cận trên của bucket hữu hạn cuối).

Tự kiểm tra:

| Dữ liệu | Kết quả mong đợi |
|---|---|
| Bảng mục 5.4, q = 0,50 / 0,95 / 0,99 | 0,0833 / 0,8 / 2,6 |
| Bucket `0.1:2, 0.3:5, 1.0:6, +Inf:7`, q = 0,95 | 1,0 (không phải 2,5) |
| Như trên, q = 0,50 | 0,2 |

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
import java.util.List;

public class Quantile {

  /** Một bucket tích lũy: số quan sát có giá trị <= le. */
  record Bucket(double le, double cumulativeCount) {}

  /** Mô phỏng histogram_quantile của Prometheus (bucket cuối là +Inf). */
  static double histogramQuantile(double q, List<Bucket> buckets) {
    double total = buckets.get(buckets.size() - 1).cumulativeCount();
    double rank = q * total;
    double prevLe = 0;
    double prevCount = 0;
    for (Bucket b : buckets) {
      if (b.cumulativeCount() >= rank) {
        if (Double.isInfinite(b.le())) {
          return prevLe; // rơi vào +Inf: chỉ biết "lớn hơn bucket hữu hạn cuối"
        }
        double inBucket = b.cumulativeCount() - prevCount;
        return prevLe + (b.le() - prevLe) * (rank - prevCount) / inBucket;
      }
      prevLe = b.le();
      prevCount = b.cumulativeCount();
    }
    throw new IllegalStateException("bucket cuối phải là +Inf");
  }

  public static void main(String[] args) {
    double inf = Double.POSITIVE_INFINITY;
    List<Bucket> booking =
        List.of(
            new Bucket(0.1, 6000),
            new Bucket(0.3, 9000),
            new Bucket(1.0, 9700),
            new Bucket(3.0, 9950),
            new Bucket(inf, 10000));
    System.out.printf("p50=%.4f p95=%.4f p99=%.4f%n",
        histogramQuantile(0.50, booking),
        histogramQuantile(0.95, booking),
        histogramQuantile(0.99, booking));
    // in: p50=0.0833 p95=0.8000 p99=2.6000
  }
}
```

Bản thật của Prometheus xử lý thêm vài trường hợp biên (bucket rỗng, dữ liệu không đơn điệu do lỗi đo, q ngoài khoảng [0, 1]). Ý chính giống hệt.

</details>

### Bài 3: ước lượng cardinality

Metric `tickethub_holds_total` có nhãn `result` (3 giá trị: ok, rejected, invalid) và `zone` (4 khu). Timer `tickethub_booking_confirm_seconds` có 6 bucket hữu hạn, nhãn `payment_provider` (2 giá trị). Hệ thống chạy 4 instance. (a) Tổng số chuỗi? (b) Một bạn đề xuất thêm nhãn `event_id` vào cả hai metric, hệ thống có 50 sự kiện đang mở bán. Tổng mới? Chấp nhận được không?

<details>
<summary>Đáp án</summary>

(a) Counter: 3 × 4 × 4 = 48. Timer: mỗi tổ hợp có 6 bucket + `+Inf` + `_sum` + `_count` = 9 chuỗi (Micrometer còn thêm `_max`, thành 10), × 2 × 4 = 72 (hoặc 80). Tổng khoảng **120–130**.
(b) Nhân 50: khoảng **6.000–6.500** chuỗi. Prometheus xử lý thoải mái hàng trăm nghìn chuỗi trên một máy bình thường, nên chấp nhận được **nếu** số sự kiện đang mở bán bị giới hạn. Cần nghĩ tới: sự kiện cũ có tự biến mất khỏi metric không? Với Micrometer, một tổ hợp nhãn đã tạo sẽ tồn tại tới khi ứng dụng khởi động lại, nên số chuỗi có thể **tích lũy** theo thời gian. Ghi quyết định này lại.

</details>

### Bài 4: đọc trace

Một trace `POST /holds` có các span (thời điểm bắt đầu, thời lượng tính bằng ms, tính từ đầu trace):

| Span | Cha | Bắt đầu | Thời lượng |
|---|---|---|---|
| `POST /holds` (SERVER) | | 0 | 940 |
| `GET seatmap` Redis (CLIENT) | `POST /holds` | 3 | 2 |
| `SELECT seats ... FOR UPDATE` (CLIENT) | `POST /holds` | 8 | 870 |
| `INSERT holds` (CLIENT) | `POST /holds` | 880 | 9 |
| `SET hold:ttl` Redis (CLIENT) | `POST /holds` | 892 | 2 |

(a) Vẽ cây span. (b) Self time của `POST /holds`? (c) Đường găng? (d) Trace này cho bạn biết nguyên nhân gốc chưa? Cần nhìn thêm gì?

<details>
<summary>Đáp án</summary>

(a) Một gốc `POST /holds` với 4 con nằm cùng cấp, chạy tuần tự.
(b) 940 − (2 + 870 + 9 + 2) = **57 ms**.
(c) `SELECT seats ... FOR UPDATE` (870 ms).
(d) Chưa. Trace chỉ ra **chỗ** chậm: một câu `SELECT ... FOR UPDATE` mất 870 ms. Câu này lấy **khóa hàng** ([G4.07](../gd4-backend/07-locking-db.md)), nên nghi ngờ hàng đầu là **chờ khóa** vì nhiều khách tranh cùng ghế, không phải truy vấn chậm. Kiểm tra: metric USE của pool (có thread chờ kết nối không), số request đang tranh cùng ghế, log/thống kê khóa của Postgres (`pg_stat_activity`, `pg_locks`) trong lúc đó.

</details>

### Bài 5: viết PromQL

Viết (minh họa) các truy vấn: (a) số vé bán trong 1 phút gần nhất; (b) tỉ lệ lượt giữ bị từ chối trong 5 phút; (c) phần trăm request `POST /bookings` hoàn thành trong 300 ms, biết có bucket `le="0.3"`; (d) instance nào đang không scrape được.

<details>
<summary>Đáp án</summary>

```promql
# (a)
sum(increase(tickethub_bookings_confirmed_total[1m]))

# (b)
  sum(rate(tickethub_holds_total{result="rejected"}[5m]))
/ sum(rate(tickethub_holds_total[5m]))

# (c)
  sum(rate(http_server_requests_seconds_bucket{uri="/bookings", le="0.3"}[5m]))
/ sum(rate(http_server_requests_seconds_count{uri="/bookings"}[5m]))

# (d)
up == 0
```

Lưu ý (c): giá trị `le` phải khớp **đúng chuỗi** mà ứng dụng xuất ra (Micrometer xuất `"0.3"`). Câu (c) chính là SLI độ trễ mà [G7.04](04-slo.md) sẽ dùng.

</details>

---

## 13. Áp dụng vào TicketHub (M6)

Theo [roadmap](../../SWE-Roadmap.md), M6 thêm gửi email qua queue và "log, metrics, tracing", với sản phẩm là **dashboard Grafana**, SLO và runbook. Phần này là các quyết định thiết kế; code thật bạn tự làm ở M6.

### 13.1. Quyết định 1: hạ tầng

Thêm vào Docker Compose (M5, [G6.01](../gd6-devops/01-docker.md)): Prometheus, Grafana, một backend trace (Tempo hoặc Jaeger), OpenTelemetry Collector (tùy chọn: có thể gửi thẳng từ agent tới Tempo/Jaeger ở quy mô này).

**Nói thật:** với một dự án cá nhân, bộ này nặng hơn chính ứng dụng. Bạn vẫn làm vì đây là **đầu ra của GĐ7** và là kỹ năng thật của nghề. Nếu máy yếu, bắt đầu chỉ với Prometheus + Grafana, thêm tracing sau.

### 13.2. Quyết định 2: metric nào

| Nhóm | Metric | Loại | Nhãn |
|---|---|---|---|
| RED API | `http_server_requests_seconds` (Actuator, bật histogram) | Histogram | method, uri, status |
| RED worker | `tickethub_email_send_seconds` | Timer | result |
| USE DB | `hikaricp_connections_active`, `hikaricp_connections_pending` | Gauge | pool |
| USE queue | độ dài hàng đợi email, tuổi message cũ nhất | Gauge | queue |
| Nghiệp vụ | `tickethub_holds_total` | Counter | result, zone |
| Nghiệp vụ | `tickethub_bookings_confirmed_total` | Counter | zone |
| Nghiệp vụ | `tickethub_holds_active` | Gauge | (không) |

Bucket của độ trễ HTTP: đặt tại **100 ms, 300 ms, 1 s, 3 s**, khớp với SLO bạn sẽ đặt ở G7.04.

### 13.3. Quyết định 3: dashboard

Một dashboard "TicketHub overview", đọc từ trên xuống theo thứ tự điều tra:

1. Hàng 1: metric nghiệp vụ (vé bán/phút, lượt giữ đang hiệu lực).
2. Hàng 2: RED của `POST /holds` và `POST /bookings`.
3. Hàng 3: USE của pool DB, hàng đợi email.
4. Hàng 4: JVM (heap, GC) để tham khảo.

Ít hơn 15 biểu đồ. Mỗi biểu đồ có tiêu đề là **một câu hỏi** ("Khách có xác nhận được nhanh không?") thay vì tên metric.

### 13.4. Quyết định 4: tracing qua RabbitMQ

Dùng OTel Java agent cho cả API lẫn worker. Kiểm tra bằng mắt: một booking phải sinh **một** trace gồm cả span của worker (như mục 9.3). Nếu thấy hai trace rời nhau, propagation qua message đang hỏng (mục 10.1, chặng 4).

### 13.5. Test

Metric nghiệp vụ là code của bạn, nên test được. Micrometer có `SimpleMeterRegistry` để dùng trong unit test:

| # | Given | When | Then |
|---|---|---|---|
| 1 | Use case giữ ghế với registry giả | Giữ ghế thành công | `tickethub.holds` với `result=ok` tăng 1 |
| 2 | Ghế đã có người giữ | Giữ ghế | `result=rejected` tăng 1, `result=ok` không đổi |
| 3 | 3 lượt giữ đang hiệu lực, 1 hết hạn | `expireHolds` | Gauge `tickethub.holds.active` = 2 |
| 4 | Một booking được xác nhận (test tích hợp với agent, chạy tay) | Mở Tempo/Jaeger | Một trace có span CONSUMER của worker |

### 13.6. Ghi chú cho PR/ADR

Một ADR nhỏ ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)) "Chọn bộ observability cho M6": Prometheus + Grafana + Tempo + OTel agent; đã cân nhắc dịch vụ trả phí (đơn giản hơn nhưng tốn tiền, không học được bên trong), ELK cho cả log lẫn metric (nặng). Ghi rõ quy tắc nhãn (mục 6.3) để người sau không thêm `customer_id`.

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Theo dõi độ trễ trung bình | Che giấu cái đuôi (mục 1.3) | Percentile từ histogram |
| Lấy trung bình các p95 của từng instance | Percentile không gộp được (mục 5.6) | `sum by (le)` rồi `histogram_quantile` |
| Quên `by (le)` | Gộp mất bucket, `histogram_quantile` vô nghĩa | `sum by (le) (rate(..._bucket[5m]))` |
| Nhãn có ID khách, mã ghế, URL đầy đủ | Bùng nổ cardinality (mục 6.2) | Nhãn ít giá trị; chi tiết để log/trace |
| Giảm counter khi hủy | Prometheus tưởng là reset | Counter riêng cho "hủy", hoặc dùng gauge |
| Dùng giá trị thô của counter | Vô nghĩa, bị reset | `rate`, `increase` |
| Bucket không phủ vùng chậm | p99 bị "kẹt" ở cận bucket cuối (mục 5.5) | Thêm bucket 3 s, 5 s... |
| Dashboard 60 biểu đồ | Không ai biết nhìn đâu | Bắt đầu từ RED + USE + nghiệp vụ |
| Trace đứt ở queue | Không truyền `traceparent` qua header message | Agent/thư viện hỗ trợ, hoặc tự chép header |
| Tạo span quên `end()` hoặc `makeCurrent()` | Span không được gửi, hoặc span con không nối vào | `try-with-resources` + `finally { span.end(); }` |
| Head sampling 1% rồi tìm trace lỗi | 99% trace lỗi đã bị bỏ | Tail sampling giữ trace lỗi/chậm |

---

## 15. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Counter, gauge, histogram khác nhau thế nào? Cho ví dụ.</summary>

Counter chỉ tăng (hoặc về 0 khi khởi động lại), dùng cho thứ đếm được, đọc bằng `rate` (số request, số lỗi). Gauge là giá trị tức thời lên xuống được (số kết nối đang dùng, độ dài hàng đợi). Histogram đếm quan sát vào các bucket tích lũy để ước lượng phân phối và percentile (độ trễ, kích thước request). Chọn sai loại dẫn tới truy vấn sai: `rate` của gauge, hoặc giá trị thô của counter.

</details>

<details>
<summary><b>Q2.</b> Vì sao dùng p99 thay vì trung bình? Và tính p99 trên nhiều instance thế nào?</summary>

Trung bình bị số đông request nhanh kéo xuống, che giấu nhóm khách chờ rất lâu. p99 cho biết 1% khách tệ nhất trải nghiệm thế nào; với hệ có nhiều bước nối tiếp, một trang gọi nhiều service sẽ dễ dính đuôi chậm của ít nhất một service. Trên nhiều instance, không lấy trung bình các p99 vì percentile không gộp được; cộng bucket histogram của mọi instance (`sum by (le)`) rồi mới tính quantile.

</details>

<details>
<summary><b>Q3.</b> Cardinality là gì, và bạn đã/sẽ phòng tránh vấn đề này thế nào?</summary>

Là số chuỗi thời gian khác nhau, bằng tích số giá trị của các nhãn (cộng số bucket với histogram, nhân số instance). Hệ metric giữ mỗi chuỗi trong bộ nhớ, nên nhãn có giá trị không giới hạn (ID người dùng, URL đầy đủ) làm sập hệ thống. Phòng tránh: chỉ dùng nhãn có tập giá trị nhỏ và biết trước, dùng route mẫu thay URL thật, đưa chi tiết theo từng request sang log/trace, và theo dõi số chuỗi của Prometheus.

</details>

<details>
<summary><b>Q4.</b> RED và USE là gì? Khi nào dùng cái nào?</summary>

RED (Rate, Errors, Duration) cho mỗi service/endpoint, nhìn từ phía người gọi, nên phản ánh triệu chứng người dùng thấy. USE (Utilization, Saturation, Errors) cho mỗi tài nguyên (CPU, pool, đĩa), giúp tìm nguyên nhân. Cảnh báo dựa trên RED, điều tra bằng USE. Saturation (lượng việc phải chờ) thường là tín hiệu sớm nhất của tắc nghẽn.

</details>

<details>
<summary><b>Q5.</b> Distributed tracing hoạt động thế nào? Làm sao trace đi qua được message queue?</summary>

Mỗi request có trace ID; mỗi bước là một span có span ID và cha. Khi gọi sang thành phần khác, bên gọi gửi ngữ cảnh (trace ID, span ID của mình, cờ lấy mẫu) trong header, chuẩn là W3C `traceparent`; bên nhận tạo span con. Với queue, ngữ cảnh được chép vào header của message lúc publish, consumer đọc ra lúc nhận và tạo span con (hoặc span link). Nếu bước này thiếu, trace bị đứt thành hai. OpenTelemetry agent làm tự động cho các thư viện phổ biến.

</details>

<details>
<summary><b>Q6.</b> Head-based và tail-based sampling khác nhau thế nào?</summary>

Head-based quyết định giữ hay bỏ ngay khi trace bắt đầu (thường theo tỉ lệ trên trace ID), rẻ và đồng bộ giữa các service, nhưng không biết trước request sẽ lỗi hay chậm nên bỏ mất phần lớn trace lỗi. Tail-based quyết định sau khi trace hoàn tất, giữ được mọi trace lỗi/chậm, nhưng Collector phải đệm span trong bộ nhớ và phức tạp hơn khi mở rộng.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt (đọc lại sau 1 ngày)

- Metric = chuỗi thời gian số, định danh bằng tên + nhãn; rẻ vì đã tổng hợp. Trace = hành trình một request; log = chi tiết.
- Counter chỉ tăng → `rate`/`increase`, Prometheus tự xử lý reset. Gauge lên xuống → đọc trực tiếp. Histogram → bucket tích lũy `le`, `_sum`, `_count`.
- `histogram_quantile`: hạng = q × tổng → bucket đầu tiên đủ hạng → nội suy tuyến tính. Đặt cận bucket tại ngưỡng SLO.
- Percentile không gộp được; bucket thì gộp được: `sum by (le)` trước, quantile sau.
- Cardinality = tích số giá trị nhãn; không bao giờ làm nhãn từ ID hay URL đầy đủ.
- RED cho service (triệu chứng), USE cho tài nguyên (nguyên nhân), cộng metric nghiệp vụ.
- Prometheus kéo `/actuator/prometheus` mỗi scrape interval, ghi `up`, lưu TSDB.
- Trace gồm span cha–con; `traceparent` mang trace ID + span ID bên gửi qua HTTP và header message; OTel agent tự làm phần lớn.

### 16.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Counter về 0 khi app restart, `rate` có sai không? | Không, Prometheus phát hiện giá trị giảm và coi là reset |
| Bucket `le="0.3"` đếm gì? | Mọi quan sát ≤ 0,3 giây (tích lũy) |
| p95 rơi vào bucket `+Inf` thì Prometheus trả gì? | Cận trên của bucket hữu hạn cuối |
| Vì sao không trung bình các p95? | Percentile không gộp được; phải gộp bucket |
| USE là gì? | Utilization, Saturation, Errors cho tài nguyên |
| RED là gì? | Rate, Errors, Duration cho service |
| Metric `up` nghĩa là gì? | 1 nếu lần scrape gần nhất thành công, 0 nếu thất bại |
| Phần thứ ba của `traceparent` là gì? | Span ID của bên gửi (cha của span bên nhận) |
| Self time của span? | Thời lượng trừ thời lượng các span con |
| Sampler mặc định của OTel SDK? | `parentbased_always_on` |

### 16.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không làm kỹ thuật: **"Khi trang bán vé chậm, làm sao đội kỹ thuật biết chậm bao nhiêu, bao nhiêu người bị ảnh hưởng, và chậm ở khâu nào?"** Dùng hình ảnh bảng điều khiển ô tô và trang theo dõi đơn hàng.

## Đọc thêm

- Tài liệu Prometheus (prometheus.io/docs): "Metric types", "Histograms and summaries" (rất nên đọc), "Querying basics", "Configuration".
- Tom Wilkie, "The RED Method: How to Instrument Your Services" (bài viết và talk, 2018).
- Brendan Gregg, "The USE Method" (brendangregg.com/usemethod.html).
- *Site Reliability Engineering* (Google), chương 6 "Monitoring Distributed Systems": bốn tín hiệu vàng.
- Micrometer docs (docs.micrometer.io): "Concepts", phần Timers và Histograms.
- OpenTelemetry docs (opentelemetry.io/docs): "Traces", "Context propagation", "Sampling", và trang Java agent.
- W3C Trace Context (w3.org/TR/trace-context).
- Benjamin H. Sigelman và cộng sự, "Dapper, a Large-Scale Distributed Systems Tracing Infrastructure" (Google, 2010): bài báo gốc của distributed tracing.
