# G7.03 — Health check và alerting

> Mức: 🟡 · Đọc trong: 30 phút · Học trước: M6 · Roadmap: GĐ7 "Health check, alerting, on-call"

## Vì sao cần?

Dashboard đẹp không có ích gì nếu không ai nhìn lúc hệ thống hỏng. **Health check** cho hạ tầng biết instance nào còn dùng được. **Alerting** gọi đúng người, đúng lúc, với đủ thông tin, khi người dùng bị ảnh hưởng. Cảnh báo sai (quá nhiều hoặc quá ít) đều nguy hiểm.

## 1. Health check

Spring Boot Actuator cung cấp sẵn:

| Endpoint | Câu hỏi | Ai dùng | Thất bại thì |
|---|---|---|---|
| `/actuator/health/liveness` | Tiến trình còn hoạt động? (không treo, không deadlock) | Kubernetes/nền tảng | **Khởi động lại** instance |
| `/actuator/health/readiness` | Sẵn sàng nhận request? (đã khởi động xong, DB kết nối được) | Load balancer | **Ngừng gửi traffic** (không khởi động lại) |
| `/actuator/health` | Tổng hợp chi tiết (DB, Redis, ổ đĩa) | Người vận hành | — |

Quy tắc ([G6.05](../gd6-devops/05-kubernetes-terraform.md)):
- **Liveness không kiểm tra phụ thuộc bên ngoài.** DB sập mà liveness đỏ → mọi instance bị khởi động lại liên tục, không giải quyết gì.
- Readiness có thể kiểm tra phụ thuộc **bắt buộc** (DB). Phụ thuộc **không bắt buộc** (dịch vụ email) không làm readiness đỏ; app chạy ở chế độ suy giảm.
- Endpoint chi tiết **không** công khai ra Internet (lộ thông tin hạ tầng) ([G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)).

**Kiểm tra từ bên ngoài (synthetic monitoring)**: một dịch vụ ở ngoài gọi `GET /events` mỗi phút từ vài vùng → phát hiện cả lỗi DNS, TLS hết hạn, load balancer cấu hình sai, những thứ health check bên trong không thấy.

## 2. Cảnh báo cái gì?

Nguyên tắc vàng: **cảnh báo theo triệu chứng người dùng thấy, không theo nguyên nhân.**

| ❌ Cảnh báo theo nguyên nhân | ✅ Cảnh báo theo triệu chứng |
|---|---|
| CPU > 80% | Tỉ lệ lỗi > 1% trong 5 phút |
| Một instance bị khởi động lại | p99 giữ ghế > 1s trong 10 phút |
| Bộ nhớ heap 70% | Không bán được vé nào trong 5 phút giữa đợt mở bán |

CPU 90% mà người dùng vẫn ổn → không cần đánh thức ai. Nguyên nhân (CPU, RAM) để trên **dashboard** dùng khi điều tra.

Ngoại lệ: những thứ **sắp** gây hỏng mà có thể đoán trước: ổ đĩa sẽ đầy trong 4 giờ, chứng chỉ TLS hết hạn trong 7 ngày.

Cách tốt nhất: cảnh báo dựa trên **tốc độ đốt error budget** của SLO ([G7.04](04-slo.md)).

## 3. Mức độ cảnh báo

| Mức | Khi nào | Kênh |
|---|---|---|
| **Page** (gọi ngay) | Người dùng đang bị ảnh hưởng, cần người xử lý **ngay** | Điện thoại/PagerDuty, kể cả 3 giờ sáng |
| **Ticket** | Cần xử lý trong giờ làm việc | Issue/chat |
| Không cảnh báo | Chỉ để xem | Dashboard |

Mỗi page phải: **cần hành động**, **khẩn cấp**, **có người hiểu xử lý thế nào**. Không thỏa → hạ xuống ticket hoặc xóa.

## 4. Alert fatigue (mệt mỏi vì cảnh báo)

Đội nhận 50 cảnh báo/ngày, 48 cái là "báo động giả" → mọi người bỏ qua → cảnh báo thật bị bỏ qua. Đây là lỗi vận hành phổ biến nhất.

Cách chống:
- Mỗi lần bị page mà không cần làm gì → sửa hoặc xóa cảnh báo đó.
- Dùng `for: 5m` (điều kiện phải đúng liên tục 5 phút) để tránh dao động ngắn.
- Gom cảnh báo liên quan (một sự cố DB không sinh 30 cảnh báo riêng lẻ).
- Mỗi cảnh báo kèm **link runbook** ([G7.05](05-su-co-postmortem.md)) và link dashboard.

```yaml
# Prometheus alerting rule
- alert: HoldApiHighErrorRate
  expr: |
    sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds",status=~"5.."}[5m]))
      / sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds"}[5m])) > 0.01
  for: 5m
  labels: { severity: page }
  annotations:
    summary: "Tỉ lệ lỗi 5xx khi giữ ghế > 1%"
    runbook: "https://github.com/<owner>/TicketHub/blob/main/docs/runbooks/hold-errors.md"
    dashboard: "https://grafana.example/d/tickethub-api"
```

## 5. On-call

- Lịch trực luân phiên; có người trực chính và người dự phòng; quy trình chuyển cấp (escalation) nếu không ai trả lời.
- Người trực có **quyền và công cụ** để hành động (rollback, tắt feature flag, scale).
- Sau ca trực: xem lại các page, sửa cảnh báo tệ; lượng page lớn là tín hiệu cần đầu tư vào độ tin cậy, không phải "cố chịu".

Với TicketHub (dự án cá nhân): cảnh báo gửi về email/Discord/Telegram là đủ; quan trọng là tập **thiết kế cảnh báo đúng**.

## Trong TicketHub (M6)

- Actuator liveness/readiness; readiness kiểm tra PostgreSQL; Redis/email không bắt buộc.
- Prometheus Alertmanager với 3–5 cảnh báo theo triệu chứng, mỗi cảnh báo có runbook.
- Synthetic check `GET /events` mỗi phút trên staging.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Liveness kiểm tra DB | Liveness chỉ kiểm tra tiến trình |
| Cảnh báo CPU, RAM, mọi thứ | Cảnh báo triệu chứng; nguyên nhân để dashboard |
| Cảnh báo không có runbook | Mỗi cảnh báo có link runbook |
| Ngưỡng tức thời, dao động liên tục | `for:` + cửa sổ thời gian |
| Không ai sửa cảnh báo giả | Xem lại sau mỗi ca trực |

## Tóm tắt

- Liveness (khởi động lại) ≠ readiness (ngừng gửi traffic); liveness không kiểm tra phụ thuộc ngoài.
- Cảnh báo theo triệu chứng người dùng thấy; nguyên nhân để dashboard.
- Page chỉ khi cần hành động khẩn cấp; chống alert fatigue.
- Mỗi cảnh báo có runbook và dashboard.

## Bài tập

1. Phân loại page / ticket / chỉ dashboard: (a) chứng chỉ TLS hết hạn sau 10 ngày; (b) tỉ lệ lỗi thanh toán 20% trong 5 phút; (c) một Pod bị khởi động lại; (d) ổ đĩa DB đầy sau 3 giờ.
2. Viết rule cảnh báo "không có booking nào được xác nhận trong 10 phút" — nhưng chỉ có nghĩa khi đang mở bán. Xử lý thế nào?
3. Dịch vụ email sập. Readiness của API có nên đỏ không? Vì sao?

<details>
<summary>Xem đáp án</summary>

1. (a) Ticket. (b) Page. (c) Chỉ dashboard (trừ khi lặp liên tục và ảnh hưởng người dùng). (d) Page (sắp hỏng, cần hành động trong vài giờ).
2. `sum(increase(tickethub_bookings_confirmed_total[10m])) == 0 and on() sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds"}[10m])) > 1` — chỉ cảnh báo khi vẫn có người đang cố giữ ghế (có nhu cầu) mà không ai mua được.
3. Không. Email không bắt buộc cho việc bán vé; message chờ trong queue và được gửi khi dịch vụ phục hồi. Nếu readiness đỏ, toàn bộ API ngừng nhận traffic chỉ vì email — thiệt hại lớn hơn nhiều.

</details>

## Đọc thêm

- *Site Reliability Engineering* (Google), chương 6 (Monitoring Distributed Systems)
- Rob Ewaschuk: "My Philosophy on Alerting"
- Spring Boot docs: "Kubernetes Probes"
