# G9.06 — Ước lượng nhanh và luyện đề system design

> Mức: 🟡 · Đọc trong: 40 phút · Học trước: G9.01–G9.05 · Roadmap: GĐ9 "Back-of-the-envelope estimation, luyện đề (URL shortener, chat, news feed, ticketing)"

## Vì sao cần?

"Cần bao nhiêu máy? Redis có đủ RAM không? Một DB có chịu nổi không?" Bạn cần trả lời **trong 2 phút với độ chính xác cỡ lần (×10)**, trước khi tốn tuần lễ xây sai hướng. Và phỏng vấn system design (từ mức middle trở lên) kiểm tra đúng kỹ năng này: tư duy có cấu trúc, ước lượng, trade-off.

## 1. Những con số nên thuộc

### Độ trễ (cỡ lớn, làm tròn)
| Thao tác | Thời gian |
|---|---|
| Đọc L1 cache | ~1 ns |
| Đọc RAM | ~100 ns |
| Đọc 1MB tuần tự từ RAM | ~10 µs |
| Đọc ngẫu nhiên SSD | ~100 µs |
| Round trip trong cùng datacenter | ~0,5 ms |
| Truy vấn DB đơn giản có index | ~1 ms |
| Đọc 1MB tuần tự từ SSD | ~1 ms |
| Round trip Hà Nội ↔ Singapore | ~40 ms |
| Round trip châu Á ↔ Mỹ | ~150–200 ms |

Kết luận: RAM ≫ SSD ≫ mạng xa. Tránh gọi mạng tuần tự nhiều lần trong một request.

### Quy đổi
- 1 ngày ≈ 86.400 giây ≈ **10⁵ giây**.
- 1 triệu request/ngày ≈ **12 req/s** trung bình.
- Đỉnh ≈ 2–10× trung bình (bán vé: **100×** hoặc hơn trong vài phút).
- 2¹⁰ ≈ 10³ (KB), 2²⁰ ≈ 10⁶ (MB), 2³⁰ ≈ 10⁹ (GB), 2⁴⁰ ≈ 10¹² (TB).

### Năng lực tham khảo (rất thô, phụ thuộc phần cứng và truy vấn)
- Một instance app Java đơn giản: ~1.000–5.000 req/s.
- PostgreSQL một máy tốt: ~10.000 truy vấn đọc đơn giản/s; ghi có giao dịch ít hơn nhiều.
- Redis một node: ~100.000 thao tác/s.

Luôn **đo** khi có thể ([G5.04](../gd5-kiem-thu/04-e2e-contract-load.md)); con số trên chỉ để ước lượng sơ bộ.

## 2. Ví dụ ước lượng: đợt mở bán TicketHub

Giả định: concert 50.000 ghế; 500.000 người chờ mua; mở bán lúc 10:00.

- **Đỉnh request**: 500.000 người, mỗi người ~5 request trong phút đầu (tải trang, xem sơ đồ, giữ ghế, thử lại) → 2,5 triệu / 60s ≈ **40.000 req/s**.
- **Ghi giữ ghế thành công**: tối đa 50.000 ghế (chia theo hold, ~2 ghế/hold → ~25.000 hold), dồn vào vài phút → vài trăm hold thành công/s, nhưng **số lần thử** gấp hàng chục lần.
- **Dữ liệu sơ đồ ghế**: 50.000 ghế × ~50 byte = **2,5 MB** → nằm gọn trong RAM/Redis; có thể gửi bản nén cho client.
- **Lưu trữ booking/năm**: 10 triệu booking × 1 KB = **10 GB/năm** → một PostgreSQL thoải mái.
- **Băng thông**: nếu mỗi lần tải sơ đồ ghế gửi 2,5 MB thì 500.000 người × 2,5 MB = **1,25 TB** chỉ trong vài phút → không chấp nhận được. Nén (gzip giảm ~5–10×), gửi trạng thái dạng bitmap (50.000 ghế × 2 bit ≈ **12,5 KB**), chỉ gửi phần thay đổi → giảm hơn 100 lần. Ước lượng băng thông thường làm lộ ra thiết kế sai sớm nhất.

Kết luận từ ước lượng:
- Lưu trữ **không** phải vấn đề → không cần sharding vì dung lượng.
- **40.000 req/s đọc** → cần cache/CDN cho sơ đồ ghế, nhiều instance app.
- **Tranh chấp ghi** trên ghế hot là nút thắt thật → waiting room để giới hạn số người vào cùng lúc (ví dụ 5.000 người/phút), giữ ghế bằng thao tác atomic nhanh ([G9.01](01-scale.md), [G9.04](04-rate-limiting-resilience.md)).

## 3. Khung trả lời đề system design (45 phút)

| Bước | Thời gian | Làm gì |
|---|---|---|
| 1. **Làm rõ yêu cầu** | 5–8 phút | Chức năng chính (3–5 cái); phi chức năng (quy mô, độ trễ, nhất quán, khả dụng); cái gì **ngoài phạm vi** |
| 2. **Ước lượng** | 3–5 phút | QPS đọc/ghi, đỉnh, dung lượng, băng thông |
| 3. **API + mô hình dữ liệu** | 5 phút | Endpoint chính; bảng/thực thể chính, khóa |
| 4. **Thiết kế tổng thể** | 10 phút | Sơ đồ khối: client, LB, service, DB, cache, queue; đi qua 1–2 luồng chính |
| 5. **Đào sâu** | 10–15 phút | 1–2 phần khó nhất (với bán vé: **chống bán trùng** và **đỉnh tải**) |
| 6. **Tổng kết, trade-off** | 3–5 phút | Điểm yếu, nút cổ chai, giám sát, mở rộng tiếp theo |

Nguyên tắc:
- **Hỏi trước khi vẽ.** Nhảy vào vẽ microservices ngay là dấu hiệu xấu.
- **Nói ra trade-off**: "Tôi chọn X vì..., cái giá là..., nếu yêu cầu Y thì tôi đổi sang Z."
- Bắt đầu **đơn giản**, rồi mở rộng có lý do (theo con số ước lượng).
- Người phỏng vấn đánh giá **cách tư duy**, không phải đáp án đúng duy nhất.

## 4. Đề luyện tập

| Đề | Điểm mấu chốt cần tập |
|---|---|
| **Hệ thống bán vé** (chính là TicketHub) | Chống bán trùng (khóa/CAS/Redis), hold có TTL, waiting room, thanh toán (saga, idempotency), đỉnh tải |
| URL shortener | Sinh ID (base62, counter, hash + xử lý va chạm), đọc ≫ ghi, cache, chuyển hướng 301/302 |
| Rate limiter phân tán | Thuật toán, Redis atomic, nhiều region |
| Chat (1–1, nhóm) | WebSocket, trạng thái online, thứ tự tin nhắn, lưu trữ, thông báo đẩy |
| News feed | Fan-out khi ghi vs khi đọc, người nổi tiếng (nhiều follower), xếp hạng |
| Notification service | Nhiều kênh (email, push, SMS), retry, ưu tiên, chống trùng, tùy chọn người dùng |
| Thiết kế key-value store | Partitioning (consistent hashing), replication, quorum, xử lý lỗi node |

Mẹo: TicketHub là "đề" mà **bạn đã xây thật**. Trong phỏng vấn, kể "tôi đã đo p99, đã gặp bán trùng trong test 100 luồng, đã sửa bằng X, đã viết ADR so sánh Y và Z" mạnh hơn nhiều so với lý thuyết suông.

## 5. Ví dụ phác nhanh: đề bán vé

```
[Client] → [CDN: trang tĩnh, ảnh]
        → [Waiting room] → [LB] → [API (N instance, stateless)]
                                     ├─► [Redis: sơ đồ ghế (đọc), rate limit, từ chối nhanh]
                                     ├─► [PostgreSQL leader: ghế, hold, booking (nguồn sự thật)]
                                     │       └─► [Read replica: tìm kiếm, báo cáo]
                                     ├─► [Cổng thanh toán] (saga, idempotency key, circuit breaker)
                                     └─► [Outbox → RabbitMQ → Worker: email, PDF vé]
[Job hết hạn hold] → nhả ghế → mời người trong waitlist
```

Đào sâu "chống bán trùng":
- `UPDATE seats SET status='HELD', hold_id=? WHERE event_id=? AND code=? AND status='AVAILABLE'` → số dòng cập nhật = 1 thì thắng (atomic, không cần khóa tường minh) ([G4.07](../gd4-backend/07-locking-db.md)).
- Nhiều ghế all-or-nothing → một giao dịch, sắp xếp mã ghế trước khi khóa để tránh deadlock.
- Redis làm bộ lọc từ chối nhanh, DB là nguồn sự thật ([G9.03](03-cap-consistency.md)).

## Trong TicketHub (M8)

- Viết `docs/design/capacity-estimation.md` với các con số ở mục 2, rồi **so với kết quả load test** thật. Chênh lệch dạy bạn nhiều nhất.
- Tự luyện 1 đề/tuần trên giấy (45 phút), sau đó so với tài liệu tham khảo.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Vẽ ngay không hỏi yêu cầu | Làm rõ chức năng, phi chức năng, phạm vi |
| Tính toán quá chi tiết | Cỡ lần (×10) là đủ |
| Liệt kê công nghệ không giải thích | Mỗi thành phần có lý do + trade-off |
| Thiết kế cho quy mô Google ngay từ đầu | Đơn giản → mở rộng theo con số |
| Bỏ qua phần khó nhất (đồng thời, nhất quán) | Dành thời gian đào sâu đúng chỗ |

## Tóm tắt

- Thuộc vài con số độ trễ và quy đổi (1 ngày ≈ 10⁵ giây).
- Ước lượng QPS, đỉnh, dung lượng để biết nút thắt thật ở đâu.
- Khung 6 bước: yêu cầu → ước lượng → API/dữ liệu → tổng thể → đào sâu → trade-off.
- TicketHub là đề bán vé bạn đã xây thật: kể bằng số liệu đo được.

## Bài tập

1. Ước lượng cho URL shortener: 100 triệu URL mới/tháng, tỉ lệ đọc:ghi 100:1, lưu 5 năm. QPS ghi, QPS đọc, dung lượng?
2. Làm đề "hệ thống bán vé" trong 45 phút trên giấy theo khung 6 bước, không xem lại bài. Sau đó đối chiếu mục 5.
3. Với 500.000 người chờ và hệ thống xử lý được 2.000 lượt giữ ghế/giây, waiting room nên cho vào với tốc độ nào? Người cuối hàng chờ bao lâu (giả sử mỗi người ~2 lượt thử)?

<details>
<summary>Xem đáp án</summary>

1. Ghi: 10⁸ / (30 × 10⁵ s) ≈ **~40 req/s** (đỉnh ~100). Đọc: ×100 ≈ **~4.000 req/s** → cần cache. Dung lượng: 10⁸ × 12 tháng × 5 năm = 6 × 10⁹ URL × ~500 byte ≈ **3 TB** → cần tính tới partitioning hoặc kho phù hợp.
2. Tự làm. Kiểm tra bạn đã: hỏi quy mô và yêu cầu "không bán trùng", ước lượng đỉnh, có hold TTL, đào sâu chống bán trùng và đỉnh tải, nói về thanh toán.
3. ~2.000 / 2 = **~1.000 người/giây** (để dư địa, có thể chọn ~800/giây). 500.000 / 1.000 = 500 giây ≈ **8–10 phút** cho người cuối hàng. Thực tế vé hết trước đó (50.000 ghế) → waiting room nên **báo sớm** khi hết vé để người phía sau không phải chờ vô ích.

</details>

## Đọc thêm

- Alex Xu, *System Design Interview* tập 1 và 2
- github.com/donnemartin/system-design-primer
- Jeff Dean: "Numbers Everyone Should Know"; *Designing Data-Intensive Applications* (Kleppmann)
