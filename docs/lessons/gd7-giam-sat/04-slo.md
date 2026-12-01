# G7.04 — SLI, SLO, SLA và error budget

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: M6 · Roadmap: GĐ7 "SLI/SLO/SLA, error budget"

## Vì sao cần?

"Hệ thống phải luôn chạy" nghe hay nhưng không làm được và không đo được. 100% uptime là không thể, và cố tiến gần nó tốn chi phí tăng theo cấp số nhân. Câu hỏi đúng: **đáng tin cậy bao nhiêu là đủ** để người dùng hài lòng? Và khi nào nên dừng làm tính năng để sửa độ ổn định? SLO trả lời bằng con số.

## 1. Ba khái niệm

| Khái niệm | Định nghĩa | Ví dụ TicketHub |
|---|---|---|
| **SLI** (Service Level Indicator) | **Thước đo**: tỉ lệ sự kiện tốt / tổng sự kiện | % request giữ ghế trả về thành công (không phải 5xx) trong < 300ms |
| **SLO** (Service Level Objective) | **Mục tiêu nội bộ** cho SLI trong một khoảng thời gian | 99,5% request giữ ghế tốt, tính trên 28 ngày |
| **SLA** (Service Level Agreement) | **Hợp đồng** với khách hàng, vi phạm thì có hậu quả (hoàn tiền) | 99% khả dụng/tháng, không đạt thì giảm 10% phí |

SLA **lỏng hơn** SLO: SLO là hàng rào cảnh báo sớm để bạn sửa trước khi vi phạm hợp đồng.

## 2. Chọn SLI tốt

SLI phải phản ánh **trải nghiệm người dùng**, đo ở chỗ gần người dùng nhất có thể (load balancer tốt hơn bên trong app).

| Loại hệ thống | SLI hay dùng |
|---|---|
| API phục vụ request | **Availability** (tỉ lệ không lỗi), **latency** (tỉ lệ nhanh hơn ngưỡng) |
| Xử lý nền (worker) | **Freshness** (dữ liệu cập nhật trong X phút), **correctness** |
| Lưu trữ | **Durability** (không mất dữ liệu) |

Cho TicketHub:
- `hold-availability`: request `POST /holds` không trả 5xx (409 là kết quả **đúng**, tính là tốt).
- `hold-latency`: request `POST /holds` hoàn thành < 300ms.
- `email-freshness`: email xác nhận gửi trong vòng 5 phút sau khi xác nhận booking.
- `correctness`: 0 ghế bị bán hai lần (đây là bất biến, không phải SLO: **mọi** vi phạm đều là sự cố).

## 3. Bao nhiêu số 9?

| SLO | Thời gian "hỏng" cho phép / 30 ngày |
|---|---|
| 99% | 7 giờ 12 phút |
| 99,5% | 3 giờ 36 phút |
| 99,9% | 43 phút |
| 99,99% | 4 phút 19 giây |

Mỗi số 9 thêm vào đắt hơn rất nhiều (nhiều region, on-call 24/7, deploy cực kỳ cẩn thận). Hệ thống của bạn phụ thuộc vào cổng thanh toán 99,9% thì không thể đạt 99,99% cho luồng thanh toán.

Chọn SLO dựa trên: người dùng thực sự cần gì, hiệu năng hiện tại đo được, chi phí. Bắt đầu với mức **đang đạt được**, rồi điều chỉnh.

## 4. Error budget

**Error budget = 100% − SLO.** SLO 99,5% trên 28 ngày, 2 triệu request → được phép **10.000 request hỏng**.

Đây là ý tưởng quan trọng nhất của bài:
- Còn nhiều budget → **được phép mạo hiểm**: deploy nhanh hơn, thử nghiệm, nâng cấp hạ tầng.
- Hết budget → **ưu tiên độ tin cậy**: tạm dừng tính năng mới không khẩn cấp, sửa nguyên nhân gốc, thêm test.

Budget biến cuộc tranh cãi "dev muốn nhanh, ops muốn ổn định" thành **quyết định dựa trên dữ liệu** mà cả hai bên đồng ý từ trước (error budget policy).

## 5. Cảnh báo theo burn rate

**Burn rate** = tốc độ tiêu budget so với tốc độ "đều". Burn rate 1 = tiêu hết đúng vào cuối kỳ; burn rate 14,4 = hết budget 28 ngày trong 2 ngày.

```
Page:   burn rate > 14,4 trong 1 giờ  (VÀ > 14,4 trong 5 phút để xác nhận còn đang xảy ra)
Ticket: burn rate > 1 trong 3 ngày
```
- Lỗi lớn đột ngột → page nhanh.
- Lỗi nhỏ âm ỉ → ticket, không đánh thức ai lúc nửa đêm.

Đây là cách cảnh báo theo triệu chứng tốt nhất ([G7.03](03-health-alerting.md)). Công cụ như Sloth hoặc Pyrra sinh sẵn rule Prometheus từ định nghĩa SLO.

```yaml
# Sloth SLO spec (rút gọn)
service: tickethub-api
slos:
  - name: hold-availability
    objective: 99.5
    sli:
      events:
        error_query: sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds",status=~"5.."}[{{.window}}]))
        total_query: sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds"}[{{.window}}]))
    alerting:
      page_alert: { labels: { severity: page } }
      ticket_alert: { labels: { severity: ticket } }
```

## 6. SLO và NFR

NFR trong SRS ([G2.04](../gd2-quy-trinh/04-prd-srs.md)) như "p99 < 300ms" là **mong muốn thiết kế**. SLO là cách **đo và giữ** điều đó khi hệ thống đã chạy thật. Load test (M8) kiểm tra trước; SLO theo dõi liên tục sau đó.

## Trong TicketHub (M6)

- Viết `docs/slo.md`: 2–3 SLO (hold availability, hold latency, email freshness), cách đo, error budget policy.
- Dashboard SLO: SLI hiện tại, budget còn lại, burn rate.
- Cảnh báo burn rate thay cho cảnh báo ngưỡng thô.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| SLO 100% | Không thể; không còn budget để thay đổi gì |
| SLI đo CPU, RAM | SLI theo trải nghiệm người dùng |
| Tính 409 (ghế đã giữ) là lỗi | Đó là kết quả đúng nghiệp vụ |
| Đặt SLO rồi không ai làm gì khi vượt | Error budget policy được thống nhất trước |
| SLA chặt bằng SLO | SLA lỏng hơn, SLO làm vùng đệm |

## Tóm tắt

- SLI (thước đo) → SLO (mục tiêu nội bộ) → SLA (hợp đồng, lỏng hơn).
- SLI phản ánh người dùng: availability, latency, freshness.
- Error budget = 100% − SLO: còn thì mạo hiểm, hết thì ưu tiên độ tin cậy.
- Cảnh báo theo burn rate, nhiều cửa sổ thời gian.

## Bài tập

1. SLO 99,9% trên 30 ngày, 5 triệu request. Error budget là bao nhiêu request? Một sự cố làm 3.000 request lỗi tiêu bao nhiêu % budget?
2. Định nghĩa SLI cho "email xác nhận" (tử số, mẫu số).
3. Budget tháng này đã hết vào ngày 18. Theo error budget policy, đội nên làm gì trong 12 ngày còn lại?

<details>
<summary>Xem đáp án</summary>

1. 0,1% × 5.000.000 = 5.000 request. 3.000 / 5.000 = 60% budget.
2. Tử số: số booking đã xác nhận có email được gửi thành công trong vòng 5 phút. Mẫu số: số booking đã xác nhận (trừ những booking vừa xác nhận chưa đủ 5 phút).
3. Tạm dừng deploy tính năng không khẩn cấp; chỉ deploy bản sửa lỗi và cải thiện độ tin cậy; làm postmortem cho các sự cố đã tiêu budget và thực hiện hành động khắc phục; xem lại cảnh báo, test, quy trình deploy.

</details>

## Đọc thêm

- *The Site Reliability Workbook* (Google), chương 2 (Implementing SLOs), chương 5 (Alerting on SLOs)
- *Implementing Service Level Objectives* (Alex Hidalgo)
- sloth.dev
