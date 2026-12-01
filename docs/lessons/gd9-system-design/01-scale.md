# G9.01 — Scale dọc, scale ngang, stateless, load balancer, CDN

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: M8 · Roadmap: GĐ9 "Scale dọc/ngang, stateless, load balancer, reverse proxy, CDN"

## Vì sao cần?

Ngày thường TicketHub có 50 request/giây. Lúc mở bán concert lớn: **20.000 request/giây** trong 5 phút đầu. Một máy chủ không chịu nổi. Làm sao để hệ thống **lớn lên** khi cần, và vẫn đúng (không bán trùng ghế)?

## 1. Scale dọc và scale ngang

| | Scale dọc (vertical, scale up) | Scale ngang (horizontal, scale out) |
|---|---|---|
| Cách | Máy to hơn: thêm CPU, RAM | Thêm máy |
| ✅ | Đơn giản, không đổi code | Gần như không giới hạn; chịu lỗi (một máy chết, máy khác chạy tiếp) |
| ❌ | Có trần; một điểm chết; đắt dần theo cấp số | Cần app **không trạng thái**; phân phối tải; dữ liệu phức tạp hơn |

Thực tế: **scale dọc trước** (rẻ, nhanh, đơn giản) cho tới khi không còn hợp lý. Database thường scale dọc rất xa trước khi cần sharding ([G9.02](02-replication-sharding.md)). Đừng thiết kế cho Google khi bạn có 100 người dùng.

## 2. Stateless: điều kiện để scale ngang

Instance **không giữ trạng thái riêng** giữa các request (12-factor, yếu tố VI — [G6.03](../gd6-devops/03-moi-truong-12factor.md)):
- Session → Redis hoặc token.
- Hold, booking → PostgreSQL (hoặc Redis).
- File upload → object storage, không ghi vào ổ đĩa local.
- Cache cục bộ được phép, nhưng phải chấp nhận nó có thể khác nhau giữa các instance.

Khi đó: request nào tới instance nào cũng được; thêm/bớt instance tùy ý; instance chết không mất dữ liệu.

Đây là lý do TicketHub M0 lưu dữ liệu trong RAM (đủ cho CLI), nhưng từ M3 chuyển sang DB qua **repository port** mà domain không cần sửa ([G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)).

## 3. Load balancer

Phân phối request tới các instance.

| Thuật toán | Cách | Hợp khi |
|---|---|---|
| Round robin | Lần lượt | Các request tương đương nhau |
| Least connections | Gửi tới instance ít kết nối nhất | Request dài ngắn khác nhau |
| Hash (IP, key) | Cùng key → cùng instance | Cần "dính" (sticky) hoặc cache theo key |

- **L4** (TCP): nhanh, không hiểu HTTP. **L7** (HTTP): định tuyến theo đường dẫn/header, kết thúc TLS, retry.
- **Health check**: chỉ gửi tới instance khỏe (readiness — [G7.03](../gd7-giam-sat/03-health-alerting.md)).
- **Sticky session**: tránh nếu có thể (phá vỡ phân phối đều, instance chết thì mất session).
- Load balancer cũng có thể là điểm chết → dùng dịch vụ managed (ALB) hoặc chạy dư.

## 4. Reverse proxy và API gateway

**Reverse proxy** (Nginx, Envoy, Traefik) đứng trước app: kết thúc TLS, nén, cache, giới hạn kích thước request, phục vụ file tĩnh.

**API gateway**: reverse proxy + xác thực, rate limit ([G9.04](04-rate-limiting-resilience.md)), định tuyến tới nhiều service, gom log/metric. Hữu ích khi có nhiều service.

## 5. CDN

Mạng máy chủ đặt **gần người dùng** trên khắp thế giới, cache nội dung:
- Nội dung tĩnh: JS, CSS, ảnh poster sự kiện.
- Nội dung động **ít thay đổi**: trang thông tin sự kiện (cache 30 giây cũng giảm hàng nghìn request vào backend).
- Không cache: trạng thái ghế real-time, dữ liệu cá nhân.

Ngoài ra CDN hấp thụ một phần tấn công DDoS.

## 6. Kiến trúc TicketHub theo tải

```
Giai đoạn 1 (M3–M5): 1 instance app + 1 PostgreSQL                 → vài trăm req/s
Giai đoạn 2 (M8):    LB → N instance app (stateless) → PostgreSQL + Redis cache
                     + CDN cho trang sự kiện                        → vài nghìn req/s
Giai đoạn 3 (mở bán lớn): + waiting room (hàng chờ vào cửa)
                     + read replica cho truy vấn đọc ([G9.02])
                     + hàng đợi xử lý bất đồng bộ cho email/PDF      → hấp thụ đỉnh
```

**Waiting room** là chiêu quan trọng cho bán vé: thay vì để 100.000 người đập vào hệ thống cùng lúc, cho họ vào hàng chờ và **cho vào từng đợt** với tốc độ hệ thống chịu được. Đây là ứng dụng của **load shedding** và rate limiting ở mức sản phẩm.

Nút cổ chai thật của bán vé thường không phải CPU của app mà là **tranh chấp ghi trên cùng một số ghế "hot"** trong DB ([G4.07](../gd4-backend/07-locking-db.md)). Thêm instance app không giải quyết được điều đó.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Thiết kế microservices + sharding cho 100 người dùng | Bắt đầu đơn giản; đo rồi mới scale |
| Thêm instance app khi nút cổ chai là DB | Đo trước (metrics, tracing) |
| Lưu trạng thái trong RAM của instance | Stateless; trạng thái ở DB/Redis |
| Sticky session để "chữa" trạng thái cục bộ | Bỏ trạng thái cục bộ |
| Cache trạng thái ghế trên CDN | Chỉ cache dữ liệu chấp nhận được cũ |

## Tóm tắt

- Scale dọc trước, scale ngang khi cần; scale ngang đòi hỏi stateless.
- Load balancer: thuật toán, L4/L7, health check, tránh sticky session.
- Reverse proxy / API gateway: TLS, rate limit, định tuyến.
- CDN cho nội dung tĩnh và ít đổi; waiting room cho đỉnh tải.
- Đo để tìm nút cổ chai thật.

## Bài tập

1. Liệt kê mọi trạng thái mà TicketHub M0 đang giữ trong RAM. Mỗi cái sẽ chuyển đi đâu khi chạy 3 instance?
2. Trang `GET /events/42` (tên, mô tả, giá, số ghế còn lại) nhận 10.000 req/s. Thiết kế cache thế nào?
3. Vì sao thêm 10 instance app không làm việc giữ ghế A1 nhanh hơn khi 5.000 người cùng giữ A1?

<details>
<summary>Xem đáp án</summary>

1. Map `eventId → Event` (sơ đồ ghế, trạng thái ghế) → PostgreSQL. Min-heap hold theo thời điểm hết hạn → bảng `holds` có index `expires_at` + job quét định kỳ. Hàng chờ (waitlist) → bảng DB hoặc Redis list. Lịch sử undo (CLI) → không cần ở bản web.
2. Tách hai phần: thông tin tĩnh (tên, mô tả, giá) cache ở CDN 60 giây; "số ghế còn lại" lấy từ Redis (cập nhật khi giữ/hủy), có thể cache 1–2 giây, hiển thị là gần đúng. Khi khách bấm giữ ghế, kiểm tra chính xác ở DB.
3. Mọi request cho A1 đều phải tranh **cùng một dòng** trong DB; chỉ một người thắng, việc khóa/kiểm tra là tuần tự. Thêm instance chỉ thêm người xếp hàng tranh khóa. Giải pháp: từ chối nhanh (CAS/`UPDATE ... WHERE status='AVAILABLE'`), Redis cho kiểm tra sơ bộ, waiting room để giảm số người tranh cùng lúc.

</details>

## Đọc thêm

- *Designing Data-Intensive Applications* (Kleppmann), chương 1
- Alex Xu, *System Design Interview* tập 1, chương 1 (Scale from zero to millions)
- Cloudflare / Queue-it: tài liệu về virtual waiting room
