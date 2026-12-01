# G9.04 — Rate limiting và resilience

> Mức: 🟡 · Đọc trong: 40 phút · Học trước: M8 · Roadmap: GĐ9 "Rate limiting, circuit breaker, bulkhead, backpressure, timeout, retry"

## Vì sao cần?

Hai loại thảm họa:
1. **Quá nhiều request từ bên ngoài**: bot, người dùng bấm F5 liên tục lúc mở bán → hệ thống quá tải, **mọi người** đều lỗi.
2. **Một phụ thuộc chậm/hỏng**: cổng thanh toán phản hồi 30 giây → mọi thread chờ nó → hết thread → cả API sập, kể cả những endpoint không dính gì đến thanh toán. Đây là **lỗi dây chuyền** (cascading failure).

Rate limiting chống loại 1. Các pattern resilience chống loại 2.

## Phần A — Rate limiting

### 1. Thuật toán

| Thuật toán | Cách | ✅ | ❌ |
|---|---|---|---|
| **Fixed window** | Đếm request trong mỗi phút cố định | Đơn giản | Dồn ở biên: 100 request lúc 0:59 + 100 lúc 1:00 = 200 trong 2 giây |
| **Sliding window log** | Lưu thời điểm mọi request, đếm trong 60 giây gần nhất | Chính xác | Tốn bộ nhớ |
| **Sliding window counter** | Ước lượng từ cửa sổ hiện tại + cửa sổ trước theo tỉ lệ | Gần chính xác, rẻ | Xấp xỉ |
| **Token bucket** ⭐ | Xô chứa tối đa B token, nạp r token/giây; mỗi request lấy 1 token | Cho phép **bùng nổ ngắn** (B) nhưng giới hạn trung bình (r) | — |
| **Leaky bucket** | Hàng đợi rò ra với tốc độ cố định | Đầu ra đều | Request phải chờ |

Token bucket (dùng trong rất nhiều hệ thống thật):
```java
final class TokenBucket {
  private final long capacity;
  private final double refillPerNano;
  private double tokens;
  private long lastRefill;

  TokenBucket(long capacity, double perSecond, long nowNanos) {
    this.capacity = capacity;
    this.refillPerNano = perSecond / 1_000_000_000.0;
    this.tokens = capacity;
    this.lastRefill = nowNanos;
  }

  synchronized boolean tryAcquire(long nowNanos) {
    tokens = Math.min(capacity, tokens + (nowNanos - lastRefill) * refillPerNano);
    lastRefill = nowNanos;
    if (tokens >= 1) { tokens -= 1; return true; }
    return false;
  }
}
```
Truyền thời gian vào (`nowNanos`) để test được, cùng tinh thần với `Clock` trong TicketHub.

### 2. Phân tán
Nhiều instance → bộ đếm phải dùng chung: **Redis** (lệnh `INCR` + `EXPIRE`, hoặc script Lua để atomic). Hoặc đặt rate limit ở **API gateway** ([G9.01](01-scale.md)).

### 3. Theo cái gì?
- IP (thô, nhiều người chung IP), người dùng, API key, endpoint.
- Giới hạn khác nhau cho endpoint khác nhau: `POST /login` 5/phút, `POST /holds` 10/phút/người, `GET /events` rộng hơn.
- Trả **429** + `Retry-After`; header `RateLimit-*` cho client biết còn bao nhiêu.

### 4. Load shedding
Khi hệ thống **chính nó** quá tải (không phải do một client): chủ động từ chối một phần request (trả 503 nhanh) để phần còn lại vẫn được phục vụ tốt. Ưu tiên giữ luồng quan trọng (xác nhận booking) hơn luồng phụ (tìm kiếm). Waiting room là dạng load shedding thân thiện với người dùng.

## Phần B — Resilience patterns

### 5. Timeout — luôn luôn có
Không đặt timeout = sẵn sàng chờ **mãi mãi**. Mọi lời gọi mạng (HTTP, DB, Redis) đều cần **connect timeout** và **read timeout**.
```java
HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(2))...
```
Chọn theo p99 bình thường của phụ thuộc (p99 = 400ms → timeout ~1–2s), và theo **ngân sách thời gian** của cả request (request của khách có 3 giây → lời gọi con không thể có timeout 10 giây).

### 6. Retry — cẩn thận
- Chỉ retry lỗi **tạm thời** (timeout, 503, mất kết nối); **không** retry 400, 409.
- Chỉ retry thao tác **idempotent** (hoặc có idempotency key) ([G4.12](../gd4-backend/12-idempotency-retry.md)).
- **Exponential backoff + jitter**: chờ 100ms, 200ms, 400ms... cộng ngẫu nhiên, để không tạo "đợt sóng" đồng loạt.
- Giới hạn số lần; **retry budget** (tối đa 10% request là retry).
- Retry ở **một tầng** thôi: 3 tầng × 3 lần retry = 27 lần gọi tới service đang hấp hối.

### 7. Circuit breaker
Phụ thuộc đang hỏng → **ngừng gọi** một lúc thay vì tiếp tục chờ timeout.
```
 CLOSED ──(tỉ lệ lỗi > 50% trong 20 lần gọi)──► OPEN ──(sau 30 giây)──► HALF-OPEN
   ▲                                              │ trả lỗi ngay,           │ cho vài lời gọi thử
   └──────────────(thử thành công)────────────────┴─────────(thử lỗi)──────┘→ OPEN
```
- Fail fast: không tốn thread chờ.
- Cho phụ thuộc thời gian hồi phục.
- Kèm **fallback**: cổng thanh toán chính lỗi → cổng dự phòng; dịch vụ gợi ý ghế lỗi → để khách tự chọn ghế.

Đây chính là **State pattern** ([G3.05](../gd3-thiet-ke/05-pattern-behavioral.md)) với 3 trạng thái — giống máy trạng thái ghế.

### 8. Bulkhead (vách ngăn)
Như khoang tàu: thủng một khoang không chìm cả tàu. **Tách tài nguyên** cho từng phụ thuộc: pool 20 thread/connection cho cổng thanh toán, pool riêng cho email. Thanh toán treo hết 20 thread thì các luồng khác vẫn chạy.

### 9. Backpressure
Bên nhận báo cho bên gửi "chậm lại": hàng đợi có **giới hạn** (đầy → từ chối/chặn thay vì phình bộ nhớ tới khi OOM); consumer chỉ lấy message khi có khả năng xử lý (prefetch của RabbitMQ — [G4.11](../gd4-backend/11-message-queue.md)).

### 10. Thư viện
**Resilience4j** (Java): RateLimiter, CircuitBreaker, Retry, Bulkhead, TimeLimiter; tích hợp Spring Boot và Micrometer (theo dõi trạng thái breaker trên dashboard).

```java
@CircuitBreaker(name = "payment", fallbackMethod = "paymentUnavailable")
@Retry(name = "payment")
public PaymentResult charge(BookingId id, Money amount) { ... }
```

## Trong TicketHub (M8)

- Rate limit theo người dùng cho `POST /holds` và `POST /login` (Redis token bucket hoặc Resilience4j + gateway).
- Adapter cổng thanh toán: timeout 2s, retry 2 lần có backoff + jitter (kèm idempotency key), circuit breaker, bulkhead riêng.
- Waiting room cho sự kiện hot.
- Game day ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)): thêm độ trễ 10s vào cổng thanh toán giả (WireMock/Toxiproxy), chứng minh `GET /events` vẫn nhanh.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Không đặt timeout | Mọi lời gọi mạng có timeout |
| Retry ngay lập tức, vô hạn | Backoff + jitter + giới hạn |
| Retry thao tác không idempotent (thanh toán) | Idempotency key |
| Retry ở mọi tầng | Một tầng |
| Rate limit trong RAM của mỗi instance | Bộ đếm chung (Redis) hoặc gateway |
| Hàng đợi không giới hạn | Giới hạn + backpressure |

## Tóm tắt

- Rate limit: token bucket phổ biến nhất; bộ đếm phân tán; 429 + Retry-After; load shedding.
- Timeout cho mọi lời gọi mạng; retry chỉ lỗi tạm thời, idempotent, có backoff + jitter, một tầng.
- Circuit breaker (closed/open/half-open) + fallback; bulkhead tách tài nguyên; backpressure.
- Mục tiêu: lỗi một phần không lan thành sập toàn bộ.

## Bài tập

1. Viết test cho `TokenBucket`: capacity 3, 1 token/giây. Gọi 4 lần tại t=0 → 3 true, 1 false; tại t=1s → 1 true.
2. Cổng thanh toán có p99 800ms. Request xác nhận booking có ngân sách 3 giây. Đặt timeout và retry thế nào?
3. Vì sao retry không jitter có thể làm một service vừa hồi phục sập lại?

<details>
<summary>Xem đáp án</summary>

1. ```java
   @Test
   void allowsBurstThenRefills() {
     var bucket = new TokenBucket(3, 1.0, 0);
     assertThat(List.of(bucket.tryAcquire(0), bucket.tryAcquire(0), bucket.tryAcquire(0), bucket.tryAcquire(0)))
         .containsExactly(true, true, true, false);
     assertThat(bucket.tryAcquire(1_000_000_000L)).isTrue();
     assertThat(bucket.tryAcquire(1_000_000_000L)).isFalse();
   }
   ```
2. Timeout ~1,2s; tối đa 1 retry sau backoff ~200ms + jitter → tổng tệ nhất ~2,6s < 3s. Kèm idempotency key để retry không trừ tiền hai lần; circuit breaker để khi cổng sập thì fail fast.
3. Mọi client lỗi cùng lúc sẽ retry **cùng lúc** (sau đúng 1s, 2s, 4s) → các đợt tải đồng loạt đập vào service đúng lúc nó vừa khởi động lại (thundering herd). Jitter rải các retry ra theo thời gian.

</details>

## Đọc thêm

- *Release It!* (Michael Nygard) — sách kinh điển về stability patterns
- resilience4j.readme.io
- AWS Builders' Library: "Timeouts, retries, and backoff with jitter"; Stripe blog: "Scaling your API with rate limiters"
