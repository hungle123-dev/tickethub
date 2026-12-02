# G8.05 — Bảo mật API, chuỗi cung ứng phần mềm, SAST/DAST

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M7) |
| **Thời lượng** | Đọc 80–100 phút · Luyện tập 2–3 giờ · Áp dụng M7: 2 buổi |
| **Cần biết trước** | [G8.04 Mã hóa và secret](04-ma-hoa-secret.md) (HMAC, `MessageDigest.isEqual`, xoay vòng secret) · [G4.01 REST API](../gd4-backend/01-rest-api.md) · [G4.12 Idempotency](../gd4-backend/12-idempotency-retry.md) · [G1.05 CI](../gd1-cong-cu/05-ci.md) · lab Express về xác thực (rate limit, `429`, `Retry-After`) |
| **Dùng cho** | **M7**: validate request, rate limit, CORS cho frontend, **webhook thanh toán có chữ ký** · M5 pipeline CI/CD có bước quét · [G8.06](06-threat-modeling.md) biện pháp giảm thiểu trong threat model |
| **Roadmap** | GĐ8 — Bảo mật API (rate limit, validate input, CORS, xác thực chữ ký webhook), dependency scanning (Dependabot, Trivy), SAST |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Viết** lớp kiểm tra đầu vào ở biên (kích thước, định dạng, allowlist) và **phát hiện** lỗi mass assignment trong một controller.
2. **Mô phỏng và so sánh** bốn thuật toán rate limit (fixed window, sliding log, sliding counter, token bucket) trên cùng một chuỗi request, và tính được `Retry-After`.
3. **Giải thích đúng** CORS: nó do trình duyệt thực thi, nó **nới lỏng** same-origin policy, nó **không** chặn curl, bot hay CSRF; và **cấu hình** được CORS an toàn.
4. **Cài đặt và kiểm thử** xác minh chữ ký webhook HMAC có timestamp, chống phát lại và hỗ trợ xoay vòng secret, cho webhook thanh toán M7.
5. **Thiết lập** Dependabot, Trivy, SAST (CodeQL/Semgrep), SBOM cho TicketHub, và **ghim** GitHub Actions theo SHA; giải thích mỗi công cụ bắt được gì và bỏ sót gì.

## Bản đồ bài học

```
 1. Bài toán
     │
     ├── Phần A: cửa vào (API)
     │     2. Validate đầu vào ──► 3. Rate limiting ──► 4. CORS ──► 5. Header bảo mật
     │                                                                   │
     │     7. Lộ tối thiểu, OWASP API Top 10 ◄── 6. Webhook có chữ ký ◄──┘
     │
     ├── Phần B: nguồn cung (supply chain)
     │     8. Vì sao ──► 9. Dependabot ──► 10. Trivy ──► 11. SBOM ──► 12. Ghim phiên bản, CI
     │
     └── Phần C: 13. SAST, DAST, secret scanning
                   │
                   ▼
        14. Luyện tập ──► 15. Áp dụng M7 ──► 16. Sai lầm ──► 17. Phỏng vấn ──► 18. Ôn tập
```

---

## 1. Bài toán: ba cuộc tấn công vào đêm mở bán

20:00 ngày 01/03/2027, Rock Night mở bán trên TicketHub M7 (đã có REST API, đăng nhập, thanh toán). Ba chuyện xảy ra cùng lúc:

1. **Bot.** Một người bán lại vé (scalper) chạy script gửi 2.000 request giữ ghế mỗi giây, mỗi request đòi 500 ghế. Có request gửi kèm `"status": "BOOKED"` và `"price": 1000` trong JSON, thử xem server có "tin" không.
2. **Webhook giả.** Ai đó đọc được trong tài liệu công khai rằng cổng thanh toán gọi `POST /webhooks/payment` để báo "đã trả tiền". Họ tự gửi request đó: `{"bookingId": "B-124", "status": "succeeded"}`. Nếu server tin, họ có vé miễn phí.
3. **Thư viện có lỗ hổng.** Một CVE (Common Vulnerabilities and Exposures, mã định danh công khai cho một lỗ hổng) mức nghiêm trọng được công bố cho một thư viện mà TicketHub dùng gián tiếp qua ba tầng dependency. Bạn không biết là mình có dùng nó.

Hai chuyện đầu tấn công **cửa vào**: những gì đi qua API. Chuyện thứ ba tấn công **nguồn cung**: code của người khác chạy trong hệ thống của bạn. Một ứng dụng Spring Boot điển hình có vài nghìn dòng code của bạn và hàng trăm nghìn tới hàng triệu dòng code từ thư viện. Vụ **Log4Shell** (CVE-2021-44228, tháng 12/2021) cho thấy điều đó: chỉ cần ghi log một chuỗi do người dùng gửi lên, dạng `${jndi:ldap://...}`, thư viện Log4j 2 sẽ tải và chạy code từ máy chủ của kẻ tấn công. Hàng loạt hệ thống Java bị ảnh hưởng mà chủ của chúng không viết dòng nào liên quan.

---

# Phần A — Cửa vào: bảo mật API

## 2. Validate đầu vào ở biên

### 2.1. Biên là gì, và vì sao kiểm ở đó

Hình dung cổng soát vé ở sân vận động. Bảo vệ kiểm vé **ở cổng**, một lần, theo quy tắc rõ ràng; vào bên trong thì mọi người coi như đã hợp lệ. Nếu không kiểm ở cổng, mỗi quầy nước, mỗi khu ghế đều phải tự kiểm, và chỉ cần một chỗ quên là có người lọt.

Trong TicketHub, **biên** là chỗ dữ liệu từ thế giới bên ngoài (không tin được) đi vào hệ thống: controller REST, consumer đọc message, endpoint webhook. Mọi thứ qua biên đều phải kiểm. Có hai lớp kiểm tra:

| Lớp | Câu hỏi | Ví dụ TicketHub | Ở đâu |
|---|---|---|---|
| **Cú pháp** (syntactic) | Dữ liệu có đúng hình dạng không? | `seats` là danh sách 1–8 phần tử, mỗi phần tử dài ≤ 3 ký tự | DTO ở controller |
| **Ngữ nghĩa** (semantic) | Dữ liệu có hợp lý trong nghiệp vụ không? | Ghế `A1` có tồn tại trong sự kiện này không, còn trống không | Domain (`SeatCode.parse`, `Event.hold`) |

Repo M0 đã có lớp thứ hai: `SeatCode.parse` ném `InvalidInputException` khi mã ghế sai định dạng, và constructor của record `SeatCode` kiểm tra hàng `A`–`Z`, số `1`–`99` (xem [G0.03](../gd0-nen-tang/03-value-object-entity.md)). Lớp DTO ở M7 thêm những giới hạn mà domain không quan tâm nhưng **hạ tầng** cần: kích thước, số lượng, độ dài.

### 2.2. Allowlist, không phải blocklist

Cách ngây thơ là **chặn những gì xấu đã biết**: lọc `'`, `--`, `<script>`. Nó hỏng vì kẻ tấn công có vô số cách viết khác (mã hóa URL, Unicode, chữ hoa thường lẫn lộn), và bạn sẽ chặn nhầm tên người thật như `O'Brien`.

Cách đúng là **chỉ cho phép những gì đã biết là tốt** (allowlist): mã ghế phải khớp `[A-Z][1-9][0-9]?`, hết. Lưu ý quan trọng: validate đầu vào là lớp phòng thủ **bổ sung**. Chống SQL injection vẫn phải dùng câu lệnh có tham số; chống XSS vẫn phải escape khi xuất ra HTML ([G8.01](01-owasp.md)).

### 2.3. Ví dụ chạy được

```java
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public class ValidateDemo {
  /** DTO của request giữ ghế: chỉ có đúng những trường khách được phép gửi. */
  record HoldRequest(List<String> seats) {
    static final int MAX_SEATS = 8;
    static final Pattern SEAT = Pattern.compile("[A-Z][1-9][0-9]?");

    HoldRequest {
      if (seats == null || seats.isEmpty()) {
        throw new IllegalArgumentException("seats: phải có ít nhất 1 ghế");
      }
      if (seats.size() > MAX_SEATS) {
        throw new IllegalArgumentException("seats: tối đa " + MAX_SEATS + " ghế, nhận " + seats.size());
      }
      Set<String> unique = new HashSet<>();
      for (String s : seats) {
        if (s == null || s.length() > 3 || !SEAT.matcher(s).matches()) {
          throw new IllegalArgumentException("seats: mã ghế không hợp lệ");
        }
        if (!unique.add(s)) {
          throw new IllegalArgumentException("seats: ghế trùng " + s);
        }
      }
      seats = List.copyOf(seats);
    }
  }

  public static void main(String[] args) {
    List<List<String>> inputs = new ArrayList<>();
    inputs.add(List.of("A1", "A2"));
    inputs.add(List.of());
    inputs.add(List.of("A1", "A2", "A3", "A4", "A5", "A6", "A7", "A8", "A9"));
    inputs.add(List.of("A1'; DROP TABLE seats;--"));
    inputs.add(List.of("A1", "A1"));
    inputs.add(List.of("a1"));
    for (List<String> in : inputs) {
      try {
        System.out.println("OK      " + new HoldRequest(in).seats());
      } catch (IllegalArgumentException e) {
        System.out.println("400     " + e.getMessage());
      }
    }
  }
}
```

```
OK      [A1, A2]
400     seats: phải có ít nhất 1 ghế
400     seats: tối đa 8 ghế, nhận 9
400     seats: mã ghế không hợp lệ
400     seats: ghế trùng A1
400     seats: mã ghế không hợp lệ
```

Ba chi tiết đáng chú ý:

- **Thông báo lỗi không lặp lại đầu vào độc hại.** Dòng thứ tư không in nguyên chuỗi `A1'; DROP...` ra, tránh việc chuỗi đó đi vào log hay HTML ở chỗ khác.
- **Dòng cuối là một quyết định thiết kế.** `SeatCode.parse` của M0 chấp nhận chữ thường (`a1` → `A1`). DTO ở trên lại từ chối. Hai lớp kiểm tra **mâu thuẫn** là một mùi xấu. Cách sạch hơn: DTO chỉ kiểm **kích thước và độ dài** (việc của hạ tầng), rồi gọi `SeatCode.parse` cho **định dạng** (việc của domain), để chỉ có một định nghĩa duy nhất về "mã ghế hợp lệ".
- Ở Spring Boot (M7), các ràng buộc này thường viết bằng Bean Validation (trích đoạn, cần dependency `spring-boot-starter-validation`):

```java
public record HoldRequest(@NotNull @Size(min = 1, max = 8) List<@NotBlank @Size(max = 3) String> seats) {}

@PostMapping("/events/{eventId}/holds")
HoldResponse hold(@PathVariable String eventId, @Valid @RequestBody HoldRequest req, @AuthenticationPrincipal Jwt jwt) { ... }
```

### 2.4. Giới hạn tài nguyên: kích thước, số lượng, độ sâu

Kẻ tấn công không cần lỗi logic để làm sập server; chỉ cần gửi thứ **to**:

| Tấn công | Giới hạn | Đặt ở đâu |
|---|---|---|
| Body JSON 500 MB | Kích thước body tối đa (ví dụ 64 KB cho API giữ ghế) | Reverse proxy (`client_max_body_size` của Nginx) và cấu hình server |
| Danh sách 1 triệu ghế | Số phần tử tối đa (`@Size(max = 8)`) | DTO |
| JSON lồng nhau 100.000 tầng | Độ sâu tối đa | Cấu hình thư viện JSON (Jackson có `StreamReadConstraints`) |
| `?pageSize=1000000` | Giá trị tối đa cho phân trang | DTO, mặc định an toàn |
| Regex do người dùng ảnh hưởng chạy rất lâu (ReDoS) | Regex đơn giản, giới hạn độ dài trước khi match | Code |

Chú ý thứ tự trong `HoldRequest`: kiểm `s.length() > 3` **trước** khi chạy regex. Chuỗi dài bị loại bằng một phép so sánh, không tốn thời gian chạy regex.

### 2.5. Mass assignment: khách tự đặt giá vé

Cách ngây thơ, viết cho nhanh:

```java
@PostMapping("/bookings")
Booking create(@RequestBody Booking booking) {   // ✗ bind thẳng JSON vào entity
  return repo.save(booking);
}
```

Thư viện JSON điền **mọi trường có trong JSON** vào entity. Kẻ tấn công gửi:

```json
{ "eventId": "rock-night", "seats": ["A1"], "status": "CONFIRMED", "totalPrice": 1000, "customerId": "u99" }
```

và có một booking đã xác nhận, giá 1.000 đồng, đứng tên người khác. Lỗi này gọi là **mass assignment** (OWASP API Top 10 gọi là "Broken Object Property Level Authorization"). Cách đúng:

- **DTO riêng cho từng request**, chỉ có trường khách **được phép** gửi (`HoldRequest` chỉ có `seats`).
- **Giá luôn tính ở server** từ chính sách giá (`PricingPolicy` trong [glossary](../../glossary.md)), không bao giờ đọc từ request.
- **Danh tính lấy từ token**, không từ body: `customerId` đến từ JWT đã xác thực.
- **Response cũng là DTO riêng**, để không lỡ trả ra trường nội bộ.

> ✅ **Tự kiểm tra 2:** (a) Vì sao kiểm độ dài trước khi chạy regex? (b) Tìm ba vấn đề trong `Booking create(@RequestBody Booking booking) { return repo.save(booking); }`.
> <details><summary>Đáp án</summary>(a) Để loại chuỗi dài bằng một phép so sánh rẻ, tránh tốn CPU (và tránh ReDoS nếu regex phức tạp). (b) Mass assignment (khách đặt được <code>status</code>, giá, <code>customerId</code>); không validate gì; bỏ qua xác thực, phân quyền và toàn bộ logic nghiệp vụ (domain kiểm ghế trống, use case giữ ghế). Thêm: trả nguyên entity ra ngoài có thể lộ trường nội bộ.</details>

---

## 3. Rate limiting

### 3.1. Vì sao, và giới hạn theo cái gì

Rate limiting là giới hạn số request trong một khoảng thời gian. Trong lab Express bạn đã làm: vượt giới hạn thì trả `429 Too Many Requests` kèm `Retry-After`. Nó chống ba thứ: **dò mật khẩu** (thử hàng nghìn mật khẩu), **lạm dụng nghiệp vụ** (bot giữ ghế), **quá tải** (vô tình hay cố ý). Như [G8.04](04-ma-hoa-secret.md) đã nói, với endpoint đăng nhập dùng hash chậm, rate limit là bắt buộc.

Câu hỏi đầu tiên không phải "thuật toán nào" mà là **đếm theo cái gì** (key):

| Key | Ưu | Nhược |
|---|---|---|
| Địa chỉ IP | Chặn được cả người chưa đăng nhập | Cả một trường đại học, một công ty dùng chung IP (NAT); bot đổi IP liên tục bằng proxy |
| Người dùng (từ JWT) | Công bằng giữa người dùng | Chỉ áp dụng sau đăng nhập; bot tạo nhiều tài khoản |
| API key | Hợp với đối tác | Chỉ cho API có key |
| Tổ hợp (IP + tài khoản đích) | Chống dò mật khẩu một tài khoản từ nhiều IP | Phức tạp hơn |

Thực tế dùng **nhiều lớp**: giới hạn rộng theo IP ở gateway, giới hạn chặt theo người dùng cho các thao tác đắt (giữ ghế, đăng nhập).

### 3.2. Bốn thuật toán, chạy trên cùng một kịch bản

Kịch bản: giới hạn **5 request mỗi 60 giây**. Bot biết cách đếm, nên gửi 5 request lúc 0:59 và 5 request ngay lúc 1:00.

**Fixed window (cửa sổ cố định).** Chia thời gian thành các phút "đồng hồ treo tường" (0:00–0:59, 1:00–1:59...), mỗi phút một bộ đếm, sang phút mới thì đếm lại từ 0. Đơn giản, tốn một số nguyên mỗi key. Nhiều thư viện dùng nó làm mặc định.

```
phút 0             │ phút 1
 . . . . . ▲▲▲▲▲   │ ▲▲▲▲▲ . . . . .
           0:59    │ 1:00
 đếm: 1 2 3 4 5    │ đếm: 1 2 3 4 5     ← mỗi phút đều "chưa vượt"
```

**Sliding window log (cửa sổ trượt dạng nhật ký).** Ghi lại thời điểm của từng request. Request mới đến thì xóa các mốc cũ hơn 60 giây, đếm số mốc còn lại. Chính xác tuyệt đối, nhưng tốn bộ nhớ tỷ lệ với giới hạn (giới hạn 1.000 request/phút thì nhớ tới 1.000 mốc mỗi key).

**Sliding window counter (cửa sổ trượt dạng đếm).** Chỉ giữ hai bộ đếm: phút trước và phút này. Ước lượng số request trong 60 giây gần nhất bằng:

```
ước lượng = đếm_phút_trước × (phần của phút trước còn nằm trong cửa sổ) + đếm_phút_này
```

Rẻ như fixed window, gần chính xác như sliding log.

**Token bucket (xô token).** Hình dung một xô chứa tối đa 5 token. Mỗi request lấy một token; hết token thì bị từ chối. Token được **nhỏ giọt** vào xô với tốc độ đều (ở đây 5 token mỗi 60 giây, tức một token mỗi 12 giây). Hai tham số tách biệt: **sức chứa** (cho phép dồn cục bao nhiêu) và **tốc độ nạp** (trung bình dài hạn). Đây là thuật toán phổ biến nhất ở API gateway.

Code mô phỏng (thời gian truyền vào dưới dạng mili giây để test được, không phụ thuộc đồng hồ thật):

```java
import java.util.ArrayDeque;
import java.util.Deque;

/** So sánh fixed window, sliding window log và token bucket trên cùng một chuỗi request. */
public class RateLimitDemo {

  interface Limiter {
    boolean tryAcquire(long nowMs);
  }

  /** Cửa sổ cố định: đếm theo từng phút "đồng hồ treo tường". */
  static final class FixedWindow implements Limiter {
    private final int limit;
    private final long windowMs;
    private long windowStart = -1;
    private int count;

    FixedWindow(int limit, long windowMs) {
      this.limit = limit;
      this.windowMs = windowMs;
    }

    @Override
    public boolean tryAcquire(long nowMs) {
      long start = nowMs - (nowMs % windowMs);
      if (start != windowStart) {
        windowStart = start;
        count = 0;
      }
      if (count < limit) {
        count++;
        return true;
      }
      return false;
    }
  }

  /** Cửa sổ trượt dạng log: nhớ thời điểm từng request trong windowMs gần nhất. */
  static final class SlidingLog implements Limiter {
    private final int limit;
    private final long windowMs;
    private final Deque<Long> times = new ArrayDeque<>();

    SlidingLog(int limit, long windowMs) {
      this.limit = limit;
      this.windowMs = windowMs;
    }

    @Override
    public boolean tryAcquire(long nowMs) {
      while (!times.isEmpty() && times.peekFirst() <= nowMs - windowMs) {
        times.pollFirst();
      }
      if (times.size() < limit) {
        times.addLast(nowMs);
        return true;
      }
      return false;
    }
  }

  /** Token bucket: xô chứa tối đa capacity token, nạp refillPerSec token mỗi giây. */
  static final class TokenBucket implements Limiter {
    private final double capacity;
    private final double refillPerMs;
    private double tokens;
    private long lastMs;

    TokenBucket(int capacity, double refillPerSec, long nowMs) {
      this.capacity = capacity;
      this.refillPerMs = refillPerSec / 1000.0;
      this.tokens = capacity;
      this.lastMs = nowMs;
    }

    @Override
    public boolean tryAcquire(long nowMs) {
      tokens = Math.min(capacity, tokens + (nowMs - lastMs) * refillPerMs);
      lastMs = nowMs;
      if (tokens >= 1) {
        tokens -= 1;
        return true;
      }
      return false;
    }

    /** Bao lâu nữa thì có 1 token, dùng cho header Retry-After. */
    long millisUntilNextToken() {
      return tokens >= 1 ? 0 : (long) Math.ceil((1 - tokens) / refillPerMs);
    }
  }

  public static void main(String[] args) {
    // Giới hạn: 5 request mỗi 60 giây. Bot gửi 5 request lúc 00:59 và 5 request lúc 01:00.
    long[] times = new long[10];
    for (int i = 0; i < 5; i++) times[i] = 59_000 + i * 100;      // 59.0s .. 59.4s
    for (int i = 5; i < 10; i++) times[i] = 60_000 + (i - 5) * 100; // 60.0s .. 60.4s

    run("Fixed window ", new FixedWindow(5, 60_000), times);
    run("Sliding log  ", new SlidingLog(5, 60_000), times);
    run("Token bucket ", new TokenBucket(5, 5 / 60.0, 0), times);

    TokenBucket tb = new TokenBucket(5, 5 / 60.0, 0);
    for (int i = 0; i < 5; i++) tb.tryAcquire(1_000);
    System.out.println("Token bucket hết token lúc 1s, chờ thêm "
        + tb.millisUntilNextToken() + " ms -> Retry-After: "
        + (long) Math.ceil(tb.millisUntilNextToken() / 1000.0));
  }

  static void run(String name, Limiter limiter, long[] times) {
    StringBuilder sb = new StringBuilder();
    int allowed = 0;
    for (long t : times) {
      boolean ok = limiter.tryAcquire(t);
      sb.append(ok ? "✓" : "✗");
      if (ok) allowed++;
    }
    System.out.println(name + sb + "  -> cho qua " + allowed + "/10 trong 1,4 giây");
  }
}
```

Kết quả (đã chạy thật):

```
Fixed window ✓✓✓✓✓✓✓✓✓✓  -> cho qua 10/10 trong 1,4 giây
Sliding log  ✓✓✓✓✓✗✗✗✗✗  -> cho qua 5/10 trong 1,4 giây
Token bucket ✓✓✓✓✓✗✗✗✗✗  -> cho qua 5/10 trong 1,4 giây
Token bucket hết token lúc 1s, chờ thêm 12000 ms -> Retry-After: 12
```

**Fixed window cho qua gấp đôi giới hạn** ở ranh giới hai cửa sổ. Đây là điểm yếu nổi tiếng nhất của nó: trong một khoảng 60 giây bất kỳ, nó có thể cho qua tới 2 × giới hạn.

Sliding window counter thì sao? Tính tay ở thời điểm 60,0 giây (request thứ 6): phút trước có 5 request, phần phút trước còn trong cửa sổ là 1 − 0/60 = 1, nên ước lượng = 5 × 1 + 0 = 5, đạt giới hạn, **từ chối**. Đến 60,1 giây: phần còn lại là 1 − 0,1/60 ≈ 0,998, ước lượng ≈ 4,99 + 0 < 5, **cho qua**. Đến 60,2 giây: ≈ 4,98 + 1 = 5,98, từ chối. Kết quả `✓✓✓✓✓✗✓✗✗✗`, cho qua 6/10: gần đúng, sai lệch nhỏ vì nó giả định request của phút trước rải đều. Bạn sẽ tự cài và kiểm lại con số này ở bài tập 1.

### 3.3. Bảng so sánh

| Thuật toán | Bộ nhớ mỗi key | Độ chính xác | Cho phép dồn cục | Dùng khi |
|---|---|---|---|---|
| Fixed window | 1 số đếm | Có thể gấp đôi ở ranh giới | Có, không kiểm soát | Giới hạn thô, đơn giản (ví dụ quota theo ngày) |
| Sliding log | Tới `limit` mốc thời gian | Chính xác | Không | Giới hạn nhỏ, cần chính xác (đăng nhập: 5 lần/15 phút) |
| Sliding counter | 2 số đếm | Gần đúng | Ít | Mặc định tốt cho API theo phút |
| Token bucket | 1 số thực + 1 mốc thời gian | Chính xác theo tốc độ trung bình | **Có, kiểm soát được** qua sức chứa | API gateway; người dùng thật hay bấm dồn rồi nghỉ |

### 3.4. Trả lời client thế nào

```http
HTTP/1.1 429 Too Many Requests
Retry-After: 12
Content-Type: application/problem+json

{"type":"https://tickethub.example/errors/rate-limited","title":"Quá nhiều yêu cầu","status":429}
```

- `429` được định nghĩa trong RFC 6585; `Retry-After` (số giây, hoặc một mốc thời gian HTTP) định nghĩa trong RFC 9110. Client tử tế sẽ chờ đúng chừng đó.
- Token bucket tính `Retry-After` chính xác (như dòng cuối của kết quả). Fixed window thì là "số giây tới đầu phút sau".
- Đừng trả `503` hay `400` cho rate limit: client không phân biệt được "server hỏng" với "bạn gửi quá nhanh".

### 3.5. Đặt rate limit ở đâu, và khi có nhiều server

- **Gateway / reverse proxy** (Nginx, API gateway của cloud): chặn sớm, rẻ, theo IP.
- **Ứng dụng**: theo người dùng, theo nghiệp vụ ("mỗi khách tối đa 8 ghế đang giữ cho một sự kiện" là giới hạn **nghiệp vụ**, đặt trong domain, không phải rate limit).
- **Nhiều instance**: bộ đếm trong RAM của từng instance thì 3 instance cho qua gấp 3. Cần kho chung như **Redis** (lệnh `INCR` + `EXPIRE` cho fixed window, hoặc script Lua cho token bucket để đọc-sửa-ghi nguyên tử). Chi tiết ở [G9.04](../gd9-system-design/04-rate-limiting-resilience.md) và [G4.10](../gd4-backend/10-caching-redis.md).

Nói thật: rate limit **không** chặn được bot có hàng nghìn IP và hàng trăm tài khoản. Chống scalper cần thêm biện pháp nghiệp vụ (giới hạn vé mỗi người, xác minh số điện thoại, phòng chờ ảo), sẽ xuất hiện trong threat model ở [G8.06](06-threat-modeling.md).

---

## 4. CORS: hiểu cho đúng

CORS là chủ đề bị hiểu sai nhiều nhất trong bài này. Hãy xây lại từ đầu.

### 4.1. Same-origin policy: luật của trình duyệt

**Origin** = scheme + host + port. `https://tickethub.example` và `https://api.tickethub.example` là **hai origin khác nhau** (khác host). `http://` và `https://` cùng host cũng khác origin.

Trình duyệt có một luật gọi là **same-origin policy** (SOP): JavaScript chạy trên trang của origin A **không được đọc** response từ origin B. Lý do: bạn đang đăng nhập ngân hàng trong một tab. Bạn mở `evil.example` ở tab khác. Nếu không có SOP, JavaScript của `evil.example` có thể gọi `fetch("https://bank.example/account")`, trình duyệt **tự gửi kèm cookie** đăng nhập ngân hàng, và `evil.example` đọc được số dư của bạn.

Hình ảnh: bạn ở khách sạn, lễ tân (trình duyệt) giữ chìa phòng (cookie) của bạn. Một người lạ nhờ lễ tân "lấy giúp đồ trong phòng anh kia". SOP là luật của lễ tân: **không đưa đồ của phòng này cho người của phòng khác**.

### 4.2. CORS là cách **nới** luật đó, có kiểm soát

Frontend TicketHub ở `https://tickethub.example`, API ở `https://api.tickethub.example`. Theo SOP, frontend của chính bạn cũng không đọc được response của API. **CORS** (Cross-Origin Resource Sharing) là cơ chế để server nói với trình duyệt: "origin này được phép đọc response của tôi".

**Request đơn giản** (GET, hoặc POST với `Content-Type` là form hay `text/plain`, không header tùy chỉnh):

```
Trình duyệt (trang ở https://tickethub.example)            API
   │ GET /events/rock-night                                 │
   │ Origin: https://tickethub.example ───────────────────► │  ① server XỬ LÝ request bình thường
   │                                                        │
   │ ◄─── 200 OK                                            │
   │      Access-Control-Allow-Origin: https://tickethub.example
   │                                                        │
   ② Trình duyệt so header với origin của trang:
      khớp → đưa response cho JavaScript
      không khớp / không có header → CHẶN, JavaScript chỉ thấy lỗi CORS
```

**Request cần preflight** (PUT/DELETE, `Content-Type: application/json`, có header `Authorization`): trình duyệt **hỏi trước** bằng một request `OPTIONS`:

```
① OPTIONS /events/rock-night/holds
   Origin: https://tickethub.example
   Access-Control-Request-Method: POST
   Access-Control-Request-Headers: authorization, content-type
                                         ──► server trả lời chính sách:
   ◄── 204 No Content
       Access-Control-Allow-Origin: https://tickethub.example
       Access-Control-Allow-Methods: GET, POST, DELETE
       Access-Control-Allow-Headers: authorization, content-type
       Access-Control-Max-Age: 600            ← nhớ câu trả lời 10 phút

② Nếu được phép, trình duyệt mới gửi POST thật. Không được phép thì POST KHÔNG được gửi.
```

Hầu hết request của API TicketHub (JSON + `Authorization: Bearer ...`) đều cần preflight.

### 4.3. CORS **không** bảo vệ những gì

Đây là phần quan trọng nhất của mục này:

| Hiểu lầm | Sự thật |
|---|---|
| "Cấu hình CORS chặt thì không ai gọi được API của tôi" | CORS do **trình duyệt** thực thi. `curl`, Postman, script Python, bot **không quan tâm** CORS. Bot ở mục 1 gọi API thoải mái |
| "CORS chặn request từ origin lạ tới server" | Với request đơn giản, request **vẫn tới server và được xử lý** (bước ① ở trên); trình duyệt chỉ chặn JavaScript **đọc** kết quả. Nếu request đó có tác dụng phụ (chuyển tiền), tác dụng phụ đã xảy ra |
| "Có CORS rồi thì khỏi lo CSRF" | CSRF dùng form HTML hoặc request đơn giản, không cần đọc response. Chống CSRF cần cookie `SameSite`, CSRF token, hoặc dùng token trong header thay vì cookie |
| "CORS là để bảo vệ server" | CORS bảo vệ **người dùng** (dữ liệu của họ trong trình duyệt), và chỉ khi trình duyệt có gửi kèm thông tin đăng nhập |

Bảo vệ server là việc của **xác thực, phân quyền, rate limit, validate**. CORS chỉ quyết định trang web nào trong trình duyệt được đọc response.

### 4.4. Cấu hình sai thường gặp

| Cấu hình | Vấn đề |
|---|---|
| `Access-Control-Allow-Origin: *` kèm `Access-Control-Allow-Credentials: true` | Trình duyệt **từ chối** tổ hợp này. Người ta "chữa" bằng cách dưới đây, còn tệ hơn |
| Server **phản chiếu** mọi header `Origin` vào `Access-Control-Allow-Origin` + `Allow-Credentials: true` | Tương đương mở cửa cho mọi trang web đọc dữ liệu của người dùng đang đăng nhập. Lỗ hổng thật, gặp thường xuyên |
| So khớp origin bằng `endsWith("tickethub.example")` | `eviltickethub.example` cũng khớp |
| Cho phép origin `null` | Trang trong iframe sandbox, file cục bộ có origin `null`, kẻ tấn công tạo được |
| Phản chiếu origin mà quên `Vary: Origin` | Cache (CDN) lưu response có header của origin A rồi trả cho origin B |

Cấu hình đúng cho TicketHub M7 (trích đoạn Spring):

```java
CorsConfiguration config = new CorsConfiguration();
config.setAllowedOrigins(List.of("https://tickethub.example"));        // danh sách cụ thể, so khớp chính xác
config.setAllowedMethods(List.of("GET", "POST", "DELETE"));
config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
config.setAllowCredentials(false);   // API dùng Bearer token trong header, không dùng cookie
config.setMaxAge(Duration.ofMinutes(10));
```

Vì TicketHub gửi access token trong header `Authorization` (do JavaScript tự gắn) chứ không dựa vào cookie tự động gửi, nguy cơ CSRF thấp hơn hẳn. Nhưng đánh đổi: token nằm trong bộ nhớ JavaScript, nên XSS trở nên nguy hiểm hơn ([G8.02](02-authentication.md) bàn về lựa chọn này).

> ✅ **Tự kiểm tra 4:** (a) Trang `https://evil.example` chạy `fetch("https://api.tickethub.example/events")` (GET, không header đặc biệt). API trả `Access-Control-Allow-Origin: https://tickethub.example`. Request có tới server không? JavaScript của evil có đọc được không? (b) Bạn bỏ hết cấu hình CORS. Bot có bị chặn không?
> <details><summary>Đáp án</summary>(a) Có, request tới server và được xử lý (request đơn giản, không preflight). Trình duyệt thấy origin không khớp nên không cho JavaScript của evil đọc response. (b) Không. Bot không phải trình duyệt; CORS không liên quan. Cái bị ảnh hưởng là frontend thật của bạn: nó không đọc được response từ API khác origin nữa.</details>

---

## 5. Header bảo mật

Vài header response giúp trình duyệt tự bảo vệ người dùng. Spring Security bật phần lớn mặc định; việc của bạn là biết chúng làm gì để không vô tình tắt:

| Header | Tác dụng |
|---|---|
| `Strict-Transport-Security: max-age=31536000; includeSubDomains` | Trình duyệt chỉ dùng HTTPS cho tên miền này trong 1 năm (HSTS, xem G8.04) |
| `Content-Security-Policy` | Quy định trang được tải script, ảnh từ đâu; giảm thiệt hại khi có XSS. Chủ yếu cho trang HTML |
| `X-Content-Type-Options: nosniff` | Cấm trình duyệt "đoán" kiểu nội dung (ví dụ coi file upload là script) |
| `Referrer-Policy: strict-origin-when-cross-origin` | Không gửi đường dẫn đầy đủ (có thể chứa token) sang trang khác |
| `Cache-Control: no-store` | Cho response có dữ liệu cá nhân, tránh bị lưu trong cache dùng chung |

---

## 6. Webhook thanh toán có chữ ký

Đây là phần quan trọng nhất của M7, vì nó trực tiếp quyết định **ai có vé mà không trả tiền**.

### 6.1. Luồng thanh toán

```
Khách ──① tạo booking chờ thanh toán──► TicketHub API
  │                                          │
  │ ◄──② chuyển sang trang thanh toán ───────┘
  │
  └──③ nhập thẻ trên trang của cổng ──► Cổng thanh toán
                                             │
         TicketHub API ◄──④ POST /webhooks/payment ─┘
                           {"id":"evt_001","type":"payment.succeeded","bookingId":"B-124","amount":500000}
                           │
                           └─⑤ xác nhận booking B-124, phát vé
```

Bước ④ là một request HTTP tới URL công khai. **Ai cũng gửi được** request đó. Vấn đề ở mục 1: làm sao biết nó thật sự đến từ cổng thanh toán, nội dung không bị sửa, và không phải một bản ghi lại từ hôm qua?

### 6.2. Các cách ngây thơ

| Cách | Vì sao hỏng |
|---|---|
| Không kiểm gì | Ai cũng tạo được vé miễn phí |
| URL bí mật (`/webhooks/payment/8f3a...`) | URL rò rỉ qua log của proxy, công cụ giám sát, ảnh chụp màn hình; không chống sửa nội dung |
| Chỉ nhận từ danh sách IP của cổng | Hữu ích như một lớp phụ, nhưng IP thay đổi, và không chống được ai đứng giữa sửa nội dung trên đường (nếu TLS kết thúc sớm) |
| Kiểm chữ ký HMAC trên **JSON đã parse rồi serialize lại** | Thứ tự trường, khoảng trắng, cách viết số thay đổi khi serialize lại, chữ ký không bao giờ khớp. Nhiều người "chữa" bằng cách tắt kiểm tra |

### 6.3. Cách đúng: HMAC trên body gốc, có timestamp

Đa số cổng thanh toán (Stripe là ví dụ tiêu biểu) dùng cùng một khuôn. Cổng và TicketHub chia sẻ một **secret webhook** (sinh ngẫu nhiên, lấy từ trang quản trị của cổng, lưu trong secret manager, xem G8.04). Mỗi lần gửi:

```
Cổng thanh toán:
  t       = thời điểm gửi (giây Unix), ví dụ 1803906270
  payload = t + "." + body_gốc_từng_byte
  v1      = hex(HMAC-SHA256(secret, payload))
  Gửi header:  Payment-Signature: t=1803906270,v1=d702b96a...

TicketHub nhận:
  1. Đọc BODY GỐC dạng byte (trước khi parse JSON).
  2. Tách t và v1 từ header. Thiếu hoặc sai định dạng → từ chối.
  3. Tự tính HMAC-SHA256(secret, t + "." + body_gốc), so với v1 bằng MessageDigest.isEqual.
  4. Kiểm |bây giờ − t| ≤ 5 phút. Quá → từ chối (chống phát lại gói cũ).
  5. Kiểm event id (evt_001) chưa xử lý. Đã xử lý → trả 200 nhưng không làm gì (idempotent).
  6. Trả 2xx nhanh; việc nặng (phát vé, gửi email) làm bất đồng bộ.
```

Vì sao từng bước:

- **Ký trên body gốc**: chữ ký là về **byte**, không phải về "ý nghĩa JSON". Bất kỳ thay đổi nào, kể cả thêm một dấu cách, đều làm chữ ký khác.
- **Timestamp nằm trong phần được ký**: kẻ tấn công không thể lấy một gói cũ rồi sửa `t` cho "mới" lại, vì sửa `t` thì chữ ký sai.
- **Kiểm thời gian sau khi chữ ký đúng**: khi chữ ký đúng, ta mới chắc `t` do cổng đặt.
- **Cửa sổ thời gian chưa đủ**: trong 5 phút, kẻ nghe lén (hoặc chính cổng gửi lại do retry) vẫn có thể gửi lại **đúng** gói hợp lệ. Vì vậy cần bước 5: nhớ event id đã xử lý (bảng DB có ràng buộc unique). Đây chính là idempotency của [G4.12](../gd4-backend/12-idempotency-retry.md). Cổng thanh toán **sẽ** gửi lại khi không nhận được 2xx, nên bước 5 cần ngay cả khi không có ai tấn công.
- **So sánh hằng định**: lý do ở G8.04 mục 6.
- **Nhiều secret**: để xoay vòng secret không gián đoạn (G8.04 mục 9.4), bộ kiểm chấp nhận một **danh sách** secret.

Kết quả chạy bộ kiểm tra mẫu (code ở bài tập 3) với 9 tình huống:

```
Header: t=1803906270,v1=d702b96aec2624b2c43115237110aab63d1f9616d3e21d94cfe09f7165af0da9
1. Hợp lệ                              CHẤP NHẬN
2. Sửa số tiền                         TỪ CHỐI: chữ ký không khớp
3. JSON định dạng lại                  TỪ CHỐI: chữ ký không khớp
4. Kẻ giả không có secret              TỪ CHỐI: chữ ký không khớp
5. Gói cũ 2 giờ trước                  TỪ CHỐI: quá cũ hoặc ở tương lai (7200 giây)
6. Đổi t cho 'mới' lại                 TỪ CHỐI: chữ ký không khớp
7. Thiếu header                        TỪ CHỐI: thiếu chữ ký
8.1 Gửi gói evt_001 lần 1: chữ ký đúng, xử lý
8.2 Gửi gói evt_001 lần 2: chữ ký đúng, bỏ qua (đã xử lý)
9. Ký bằng secret cũ, đang xoay vòng   CHẤP NHẬN
```

Đọc kỹ dòng 3: cùng một JSON, chỉ khác khoảng trắng, đã bị từ chối. Đó là lý do phải đọc body gốc. Trong Spring, nghĩa là endpoint webhook nhận `@RequestBody byte[] body` (hoặc `String` với đúng charset), kiểm chữ ký, rồi **mới** tự parse JSON.

Và dòng 8.2: chữ ký vẫn đúng, chỉ có bảng event id mới chặn được.

### 6.4. Thêm một lớp: hỏi lại cổng

Với thao tác giá trị cao như xác nhận booking, sau khi webhook hợp lệ, có thể **gọi API của cổng** để lấy trạng thái giao dịch (`GET /payments/{id}`) và đối chiếu số tiền, đơn vị tiền tệ, booking id với dữ liệu của TicketHub. Webhook chỉ còn là "chuông báo có việc", sự thật lấy từ API (có xác thực bằng API key). Đánh đổi: thêm một lời gọi mạng, phụ thuộc vào cổng còn sống.

Dù làm cách nào, luôn **đối chiếu số tiền** trong sự kiện với tổng tiền của booking. Một chữ ký đúng chỉ chứng minh cổng đã gửi tin nhắn đó, không chứng minh khách đã trả **đủ**.

> ✅ **Tự kiểm tra 6:** (a) Vì sao timestamp phải nằm trong phần được ký? (b) Đã có kiểm tra timestamp 5 phút, vì sao vẫn cần bảng event id? (c) Vì sao không được parse JSON rồi mới kiểm chữ ký?
> <details><summary>Đáp án</summary>(a) Nếu không, kẻ tấn công lấy gói cũ hợp lệ, sửa timestamp thành hiện tại, chữ ký vẫn đúng. (b) Trong 5 phút, gói hợp lệ vẫn có thể bị gửi lại (do kẻ nghe lén hoặc do cổng tự retry); chỉ bảng event id mới làm xử lý idempotent. (c) Parse rồi serialize lại thay đổi byte (khoảng trắng, thứ tự trường, cách viết số), chữ ký không khớp; và nếu parse trước, code xử lý có thể vô tình dùng dữ liệu chưa được xác minh.</details>

---

## 7. Không lộ nhiều hơn cần thiết, và OWASP API Top 10

- **Response là DTO**: không trả cả entity (có thể chứa `passwordHash`, ghi chú nội bộ).
- **Lỗi chung chung kèm trace ID**: không trả stack trace, câu SQL, tên bảng ([G8.01](01-owasp.md)).
- **Actuator**: chỉ mở `health` ra ngoài; `env`, `heapdump` (có thể chứa secret trong bộ nhớ) chỉ ở mạng nội bộ hoặc tắt hẳn.
- **Không tiết lộ tồn tại**: booking của người khác trả `404` như không tồn tại, không phải `403` ([G8.03](03-authorization.md)).

OWASP có một danh sách riêng cho API, **OWASP API Security Top 10 (bản 2023)**. Đối chiếu với TicketHub:

| Mã | Tên | Ví dụ TicketHub | Mục liên quan |
|---|---|---|---|
| API1 | Broken Object Level Authorization (BOLA) | Đổi `/bookings/B-124` thành `B-125` xem được booking người khác | G8.03 |
| API2 | Broken Authentication | JWT `alg: none`, secret yếu | G8.02, G8.04 |
| API3 | Broken Object Property Level Authorization | Mass assignment `status`, `price` | 2.5 |
| API4 | Unrestricted Resource Consumption | Body 500 MB, giữ 1 triệu ghế, không rate limit | 2.4, 3 |
| API5 | Broken Function Level Authorization | Khách gọi được `POST /events` của người tổ chức | G8.03 |
| API6 | Unrestricted Access to Sensitive Business Flows | Bot giữ hết ghế đêm mở bán | 3, G8.06 |
| API7 | Server Side Request Forgery | Tính năng "nhập URL ảnh sự kiện" bị lợi dụng gọi vào mạng nội bộ | G8.01 |
| API8 | Security Misconfiguration | CORS phản chiếu origin, Actuator mở | 4.4, 7 |
| API9 | Improper Inventory Management | API `v1` cũ quên tắt, không có kiểm tra mới | Quản lý phiên bản API |
| API10 | Unsafe Consumption of APIs | Tin webhook không kiểm chữ ký, tin dữ liệu từ API bên thứ ba | 6 |

---

# Phần B — Nguồn cung: chuỗi cung ứng phần mềm

## 8. Vì sao code của người khác là vấn đề của bạn

Mở `pom.xml` của TicketHub M0: chỉ có **3 dependency** trực tiếp (picocli, JUnit, AssertJ) và một loạt plugin. Nhưng mỗi dependency kéo theo dependency của nó (**transitive dependency**, dependency bắc cầu). Đến M7 với Spring Boot, cây này có thể dài hàng trăm thư viện. Lệnh `./mvnw dependency:tree` cho bạn thấy cả cây.

Các kiểu tấn công vào chuỗi cung ứng, mỗi kiểu một vụ thật:

| Kiểu | Vụ thật | Bài học |
|---|---|---|
| Lỗ hổng vô tình trong thư viện phổ biến | **Log4Shell** (2021): Log4j 2 thực thi lookup JNDI trong chuỗi được ghi log | Phải **biết mình dùng gì** và cập nhật nhanh |
| Người bảo trì mới cài mã độc | **event-stream** (2018, npm): người tiếp quản dự án thêm một dependency độc nhắm vào ví Bitcoin | Dependency nhỏ, ít người để ý cũng là rủi ro |
| Kẻ tấn công kiên nhẫn chiếm lòng tin | **xz utils** (2024, CVE-2024-3094): một cửa hậu được cài sau nhiều năm đóng góp, bị phát hiện vì đăng nhập SSH chậm bất thường | Không công cụ quét nào bắt được trước |
| Đổi nội dung đằng sau một tag | **tj-actions/changed-files** (3/2025, CVE-2025-30066): GitHub Action phổ biến bị chiếm, các tag phiên bản bị trỏ sang commit độc, in secret của CI ra log | **Ghim theo SHA**, không theo tag |
| Tên gần giống (typosquatting) | Nhiều gói độc trên npm, PyPI đặt tên sai một chữ so với gói nổi tiếng | Kiểm tra kỹ `groupId`/tên trước khi thêm |

Phòng thủ gồm bốn việc, ứng với bốn mục tiếp theo: **biết mình có gì** (SBOM), **biết cái nào có lỗ hổng** (Dependabot, Trivy), **cập nhật thường xuyên**, và **khóa chặt những gì đi vào build** (ghim phiên bản, quyền CI tối thiểu).

---

## 9. Dependabot

Dependabot là tính năng có sẵn của GitHub, gồm ba phần riêng biệt hay bị gộp làm một:

| Phần | Làm gì | Bật ở đâu |
|---|---|---|
| **Dependabot alerts** | Đối chiếu dependency của repo với cơ sở dữ liệu lỗ hổng (GitHub Advisory Database), báo khi có CVE | Settings → Code security |
| **Dependabot security updates** | Tự mở PR nâng **đúng** dependency có lỗ hổng lên bản đã sửa | Settings → Code security |
| **Dependabot version updates** | Định kỳ mở PR nâng **mọi** dependency lên bản mới, kể cả khi không có CVE | File `.github/dependabot.yml` |

Cấu hình cho TicketHub (Maven và GitHub Actions):

```yaml
# .github/dependabot.yml
version: 2
updates:
  - package-ecosystem: maven
    directory: "/"
    schedule:
      interval: weekly
    groups:
      test-libs:                 # gộp JUnit, AssertJ vào một PR cho đỡ ồn
        patterns: ["org.junit*", "org.assertj*"]

  - package-ecosystem: github-actions
    directory: "/"
    schedule:
      interval: weekly
```

Dependabot đọc được `pom.xml` kể cả khi phiên bản khai báo qua `<properties>` (như `${picocli.version}` của TicketHub).

Nó chỉ hữu ích nếu bạn **thật sự merge** PR. Đây là lý do CI (`./mvnw verify`, đã có từ INF-04) đáng giá: PR của Dependabot chạy toàn bộ test; xanh thì merge tự tin. Nâng cấp nhỏ mỗi tuần rẻ hơn rất nhiều so với nâng một lần sau ba năm, khi ba phiên bản lớn chồng lên nhau và CVE đang chờ.

Nói thật: không phải CVE nào cũng ảnh hưởng tới bạn. Lỗ hổng nằm trong một hàm bạn không bao giờ gọi thì rủi ro thấp hơn. Nhưng chứng minh "không bao giờ gọi" thường tốn công hơn nâng phiên bản.

---

## 10. Trivy

**Trivy** là công cụ quét mã nguồn mở (của Aqua Security), quét được nhiều thứ trong một lệnh: dependency có CVE, secret lọt trong file, cấu hình sai (Dockerfile, Kubernetes, Terraform), và image container.

Hai cách dùng chính cho TicketHub:

```bash
# Quét thư mục repo: dependency (đọc pom.xml), secret, cấu hình sai
trivy fs --scanners vuln,secret,misconfig .

# Quét image (từ M5), chỉ fail khi có lỗi CRITICAL/HIGH đã có bản sửa
trivy image --severity CRITICAL,HIGH --ignore-unfixed --exit-code 1 ghcr.io/<owner>/tickethub:<tag>
```

Ý nghĩa các cờ:

- `--severity CRITICAL,HIGH`: chỉ báo hai mức cao nhất.
- `--ignore-unfixed`: bỏ qua lỗ hổng chưa có bản sửa (bạn không làm gì được ngay, báo chỉ gây ồn).
- `--exit-code 1`: trả mã lỗi 1 khi có phát hiện, để bước CI **fail**.

Khác biệt chính với Dependabot: Trivy quét được **image**, tức cả những gì nằm trong hệ điều hành nền (thư viện C của Debian, OpenSSL...) mà `pom.xml` không biết tới. Một app Java không lỗi gì vẫn có thể chạy trên image nền đầy CVE.

**Xử lý kết quả (triage)** cho từng phát hiện, theo thứ tự ưu tiên:

1. Có bản sửa → nâng phiên bản (dependency hoặc image nền).
2. Chưa có bản sửa nhưng có cách giảm thiểu (tắt tính năng, cấu hình) → làm, ghi lại.
3. Xác định không ảnh hưởng (không dùng phần có lỗi) → ghi vào file bỏ qua `.trivyignore` **kèm lý do và ngày xem lại**, không bỏ qua mà không giải thích.

---

## 11. SBOM: danh sách thành phần

**SBOM** (Software Bill of Materials) là "danh sách nguyên liệu" của một bản build: mọi thư viện, phiên bản, giấy phép, mã định danh (purl). Hai định dạng chuẩn: **CycloneDX** và **SPDX**.

Hình ảnh: nhãn thành phần trên hộp thực phẩm. Khi có tin "lô bột mì X bị nhiễm khuẩn", nhà sản xuất có nhãn thành phần trả lời trong vài phút sản phẩm nào bị ảnh hưởng. Nhà sản xuất không có nhãn phải đi hỏi từng xưởng.

Với Maven, plugin CycloneDX sinh SBOM từ cây dependency:

```bash
./mvnw org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom
# kết quả: target/bom.json và target/bom.xml
```

Trivy cũng sinh được SBOM từ image: `trivy image --format cyclonedx --output sbom.json <image>`.

Dùng SBOM thế nào: đính kèm SBOM vào **mỗi release**. Khi CVE mới xuất hiện, tìm tên và phiên bản thư viện trong SBOM của từng bản đang chạy, hoặc nạp SBOM vào công cụ như **OWASP Dependency-Track** để nó tự đối chiếu liên tục. Câu hỏi "bản đang chạy ở production có bị ảnh hưởng không?" được trả lời mà không cần build lại hay đoán.

---

## 12. Ghim phiên bản và bảo vệ CI

### 12.1. Những gì TicketHub đã làm đúng

Đọc lại `pom.xml` và `.github/workflows/ci.yml`:

- Mọi dependency và plugin có **phiên bản cố định** khai báo trong `<properties>` (`picocli.version` 4.7.7, `junit.version` qua BOM...). Không dùng khoảng phiên bản (`[1.0,)`) hay `LATEST`, nên hai lần build cách nhau một tháng dùng đúng cùng thư viện.
- `ci.yml` khai báo `permissions: contents: read`: token của workflow chỉ đọc được code. Một bước CI bị chiếm cũng không push được code hay sửa release.
- Nhánh `main` được bảo vệ, mọi thay đổi qua PR có review ([ADR-0001](../../adr/0001-branching-strategy.md)).

### 12.2. Những gì còn có thể làm chặt hơn

**(a) GitHub Actions đang ghim theo tag:**

```yaml
- uses: actions/checkout@v7
- uses: actions/setup-java@v6
- uses: actions/upload-artifact@v7
```

Tag trong Git **di chuyển được**: chủ repo (hoặc kẻ chiếm được tài khoản của họ) có thể trỏ `v7` sang một commit khác bất kỳ lúc nào. Workflow của bạn sẽ chạy code mới đó với quyền và secret của bạn, đúng như vụ tj-actions ở mục 8. Từng bước vụ đó diễn ra:

```
1. Kẻ tấn công lấy được quyền ghi vào repo của action.
2. Tạo một commit độc: đọc bộ nhớ runner, in secret ra log (mã hóa để khó nhận ra).
3. Trỏ lại các tag phiên bản (v1, v35, v44...) sang commit độc.
4. Hàng nghìn workflow dùng "@v44" chạy lần tiếp theo → chạy code độc, secret lộ trong log.
5. Workflow nào ghim theo SHA của commit cũ → vẫn chạy code cũ, không bị ảnh hưởng.
```

Commit SHA là hash nội dung (G1.01), không ai thay được nội dung đằng sau một SHA. Cách ghim:

```yaml
- uses: actions/checkout@<SHA-đầy-đủ-40-ký-tự>   # v7
```

Lấy SHA từ trang release của action (hoặc `git ls-remote https://github.com/actions/checkout refs/tags/v7`, lưu ý tag có annotation thì cần SHA của commit mà nó trỏ tới). Giữ comment phiên bản ở cuối dòng: Dependabot (mục `github-actions` ở trên) hiểu dạng này và mở PR cập nhật cả SHA lẫn comment. Mức độ ưu tiên: action của bên thứ ba **bắt buộc** ghim SHA; action của chính GitHub (`actions/*`) rủi ro thấp hơn nhưng ghim cũng không tốn gì.

**(b) Maven Wrapper chưa kiểm checksum.** File `.mvn/wrapper/maven-wrapper.properties` có `distributionUrl` nhưng chưa có `distributionSha256Sum`. Script `mvnw` của repo đã hỗ trợ sẵn: thêm dòng `distributionSha256Sum=<sha256 của file zip Maven>` (lấy từ trang tải Maven chính thức) thì wrapper sẽ từ chối chạy nếu file tải về không khớp.

**(c) `pull_request_target`.** Sự kiện này chạy workflow trong ngữ cảnh repo **gốc**, có secret, kể cả cho PR từ fork. Nếu workflow đó checkout và chạy code của PR, bất kỳ ai mở PR đều chạy được code với secret của bạn. TicketHub dùng `pull_request` (không có secret cho fork), đúng. Giữ như vậy.

---

# Phần C — Kiểm thử bảo mật tự động

## 13. SAST, DAST, secret scanning

| Loại | Làm gì | Bắt được | Bỏ sót | Công cụ | Khi nào chạy |
|---|---|---|---|---|---|
| **SAST** (static application security testing) | Đọc mã nguồn, lần theo dữ liệu từ nguồn không tin được (request) tới chỗ nguy hiểm (câu SQL, lệnh hệ thống) | SQL nối chuỗi, deserialize không an toàn, regex nguy hiểm, dùng thuật toán mã hóa yếu | Lỗi logic nghiệp vụ, phân quyền sai | **CodeQL** (miễn phí cho repo công khai), Semgrep, SpotBugs + FindSecBugs | Mỗi PR |
| **SCA** (software composition analysis) | Đối chiếu dependency với CVE | Thư viện có lỗ hổng đã biết | Lỗ hổng chưa công bố, cửa hậu | Dependabot, Trivy, OWASP Dependency-Check | Mỗi PR + định kỳ (CVE mới xuất hiện cho code cũ) |
| **Secret scanning** | Tìm chuỗi giống secret | Key, token lỡ commit | Secret không có định dạng đặc trưng | gitleaks, GitHub secret scanning + push protection, Trivy | Pre-commit + mỗi push |
| **DAST** (dynamic) | Tấn công app **đang chạy** từ bên ngoài | Header thiếu, cấu hình sai, một số injection | Đường đi cần đăng nhập phức tạp, logic | **OWASP ZAP** | Trên staging, định kỳ |
| **Pentest** | Chuyên gia tấn công thủ công | Chuỗi lỗi nhỏ ghép thành lỗi lớn, lỗi logic | Phụ thuộc thời gian và kỹ năng | Con người | Trước phát hành lớn |

Hiểu SAST hoạt động thế nào để đọc được kết quả của nó. Với đoạn code:

```java
String sql = "SELECT * FROM bookings WHERE id = '" + request.getParameter("id") + "'";
jdbc.queryForList(sql);
```

công cụ SAST đánh dấu `request.getParameter` là **nguồn** (source, dữ liệu không tin được), `queryForList` là **đích** (sink, chỗ nguy hiểm), và tìm thấy một đường đi từ nguồn tới đích không qua bước làm sạch nào. Đó gọi là **phân tích luồng ô nhiễm** (taint analysis). Kết quả có thể **báo nhầm** (false positive) khi công cụ không hiểu bước làm sạch của bạn; xử lý bằng cách xem từng cảnh báo, sửa hoặc đánh dấu "không phải lỗi" kèm lý do, đừng tắt cả quy tắc.

Thêm CodeQL cho TicketHub: cách nhanh nhất là bật **default setup** trong Settings → Code security → Code scanning, GitHub tự chọn ngôn ngữ (Java dùng định danh `java-kotlin`) và cách build. Muốn kiểm soát nhiều hơn (ví dụ build bằng JDK 25 qua Maven Wrapper), dùng advanced setup với workflow mẫu của GitHub, nhớ ghim các action `github/codeql-action/*` theo SHA như mục 12.

Nói thật về giới hạn: công cụ tự động bắt các lỗi **phổ biến, có khuôn mẫu**. Chúng không biết rằng "khách không được hủy booking của người khác" hay "giá phải tính ở server". Những lỗi đó chỉ tìm được bằng review của con người và threat modeling ([G8.06](06-threat-modeling.md)).

---

## 14. Luyện tập

Viết mọi file nháp **ngoài repo**. Các bài có chạy công cụ (Dependabot, Trivy) làm trên một bản fork hoặc repo thử, không làm trên nhánh đang học.

### Bài 1: sliding window counter

Tự cài `SlidingWindowCounter` (mục 3.2) với cùng interface `Limiter`, chạy trên kịch bản 10 request của mục 3.2.

**Kết quả mong đợi:** `✓✓✓✓✓✗✓✗✗✗`, cho qua 6/10. Sau đó gọi thêm ở 90,0 s, 90,1 s, 90,2 s: kết quả `true, true, false`.

<details>
<summary>💡 Gợi ý</summary>

Giữ `currentStart`, `currentCount`, `previousCount`. Khi sang cửa sổ mới: nếu cửa sổ mới **liền ngay sau** cửa sổ cũ thì `previousCount = currentCount`, nếu cách xa hơn một cửa sổ thì `previousCount = 0`. Phần chồng lấn = `1 − (now − currentStart) / window`. Tính tay ở 90,0 s: phút trước có 5 request, chồng lấn 0,5, cộng số request đã cho qua trong phút hiện tại.

</details>

<details>
<summary>🔑 Lời giải</summary>

```java
/** Cửa sổ trượt dạng đếm: ước lượng = đếm cửa sổ trước × phần còn chồng lấn + đếm cửa sổ hiện tại. */
static final class SlidingWindowCounter implements Limiter {
  private final int limit;
  private final long windowMs;
  private long currentStart = 0;
  private int currentCount;
  private int previousCount;

  SlidingWindowCounter(int limit, long windowMs) {
    this.limit = limit;
    this.windowMs = windowMs;
  }

  @Override
  public boolean tryAcquire(long nowMs) {
    long start = nowMs - (nowMs % windowMs);
    if (start != currentStart) {
      previousCount = (start - currentStart == windowMs) ? currentCount : 0;
      currentCount = 0;
      currentStart = start;
    }
    double overlap = 1.0 - (double) (nowMs - start) / windowMs;
    double estimate = previousCount * overlap + currentCount;
    if (estimate < limit) {
      currentCount++;
      return true;
    }
    return false;
  }
}
```

Đã chạy: `✓✓✓✓✓✗✓✗✗✗` và `true, true, false`. Tính tay ba lần gọi cuối, nhớ rằng phút hiện tại (60–120 s) **đã có 1 request** được cho qua lúc 60,1 s:

| Thời điểm | Phần chồng lấn | Ước lượng | Kết quả | Đếm phút này sau đó |
|---|---|---|---|---|
| 90,0 s | 1 − 30/60 = 0,5 | 5 × 0,5 + 1 = 3,5 | cho qua | 2 |
| 90,1 s | ≈ 0,498 | ≈ 2,49 + 2 = 4,49 | cho qua | 3 |
| 90,2 s | ≈ 0,497 | ≈ 2,48 + 3 = 5,48 | **từ chối** | 3 |

Chỗ dễ sai nhất là quên request lúc 60,1 s. Tự tính từng bước như bảng trên là đúng mục đích của bài này.

</details>

### Bài 2 (giấy): đoán hành vi CORS

API `https://api.tickethub.example` trả `Access-Control-Allow-Origin: https://tickethub.example` (không có `Allow-Credentials`). Với mỗi tình huống, trả lời: request có tới server không, JavaScript có đọc được response không.

1. Trang `https://tickethub.example` gọi `GET /events` không header đặc biệt.
2. Trang `https://evil.example` gọi `GET /events` không header đặc biệt.
3. Trang `https://evil.example` gọi `POST /holds` với `Content-Type: application/json` và `Authorization`.
4. `curl -X POST https://api.tickethub.example/holds -H "Authorization: Bearer <token>"` từ máy tính.
5. Trang `http://tickethub.example` (không có `s`) gọi `GET /events`.

<details>
<summary>🔑 Đáp án</summary>

1. Tới server; đọc được (origin khớp).
2. **Tới server** và được xử lý (request đơn giản, không preflight); trình duyệt **không** cho JavaScript đọc.
3. Trình duyệt gửi preflight `OPTIONS` trước; server trả origin không khớp nên trình duyệt **không gửi** POST thật. POST không tới server.
4. Tới server, curl đọc được. CORS không áp dụng ngoài trình duyệt. Chỉ xác thực, phân quyền, rate limit mới bảo vệ được ở đây.
5. Tới server; không đọc được, vì `http://` khác scheme nên là origin khác.

Tình huống 2 và 4 là hai lý do CORS không phải là cơ chế bảo vệ server.

</details>

### Bài 3: xác minh chữ ký webhook

Viết `WebhookVerifier` theo thiết kế ở mục 6.3, cộng một `ProcessedEvents` nhớ event id. Dùng `Clock.fixed(...)` để test không phụ thuộc giờ thật. Header dạng `t=<giây>,v1=<hex>`, payload ký là `t + "." + body_gốc`, cửa sổ 5 phút, nhận danh sách secret.

**Kết quả mong đợi:** chạy 9 tình huống ở mục 6.3, ra đúng bảng kết quả ở đó (giá trị `t` và `v1` cụ thể phụ thuộc thời điểm và secret bạn chọn; với `now = 2027-03-01T13:05:00Z`, `t = now − 30 giây`, secret `whsec_demo_khong_dung_that` thì header ra đúng như mục 6.3).

<details>
<summary>💡 Gợi ý</summary>

- Kết quả trả về nên là `sealed interface Result permits Accepted, Rejected`, để mọi chỗ gọi phải xử lý cả hai trường hợp (switch pattern của Java 21+).
- Ghép byte: `(t + ".").getBytes(UTF_8)` nối với `rawBody`, **không** đổi `rawBody` sang `String` rồi ghép.
- Đổi `v1` từ hex sang byte bằng `HexFormat.of().parseHex`, bắt `IllegalArgumentException` khi hex sai.
- Với nhiều secret: tính HMAC với **từng** secret, OR kết quả `isEqual` lại.
- Kiểm thời gian bằng `Duration.between(Instant.ofEpochSecond(t), clock.instant()).abs()`.

</details>

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class WebhookDemo {

  sealed interface Result permits Accepted, Rejected {}

  record Accepted() implements Result {}

  record Rejected(String reason) implements Result {}

  /** Xác minh webhook kiểu "t=<giây>,v1=<hex>" trên chuỗi "<t>.<body gốc>". */
  static final class WebhookVerifier {
    private static final Duration TOLERANCE = Duration.ofMinutes(5);
    private final List<byte[]> secrets; // nhiều secret để xoay vòng không gián đoạn
    private final Clock clock;

    WebhookVerifier(List<byte[]> secrets, Clock clock) {
      this.secrets = List.copyOf(secrets);
      this.clock = clock;
    }

    Result verify(String signatureHeader, byte[] rawBody) {
      if (signatureHeader == null) {
        return new Rejected("thiếu chữ ký");
      }
      String t = null;
      String v1 = null;
      for (String part : signatureHeader.split(",")) {
        String[] kv = part.split("=", 2);
        if (kv.length != 2) {
          continue;
        }
        switch (kv[0].strip()) {
          case "t" -> t = kv[1].strip();
          case "v1" -> v1 = kv[1].strip();
          default -> { } // bỏ qua trường lạ, để bên gửi thêm phiên bản mới
        }
      }
      if (t == null || v1 == null) {
        return new Rejected("header sai định dạng");
      }
      long epochSeconds;
      byte[] given;
      try {
        epochSeconds = Long.parseLong(t);
        given = HexFormat.of().parseHex(v1);
      } catch (IllegalArgumentException e) {
        return new Rejected("header sai định dạng");
      }

      byte[] signedPayload = concat((t + ".").getBytes(StandardCharsets.UTF_8), rawBody);
      boolean match = false;
      for (byte[] secret : secrets) {
        match |= MessageDigest.isEqual(hmacSha256(secret, signedPayload), given);
      }
      if (!match) {
        return new Rejected("chữ ký không khớp");
      }
      // Kiểm tra thời gian SAU khi chữ ký đúng: lúc này t chắc chắn do bên gửi đặt
      Duration age = Duration.between(Instant.ofEpochSecond(epochSeconds), clock.instant());
      if (age.abs().compareTo(TOLERANCE) > 0) {
        return new Rejected("quá cũ hoặc ở tương lai (" + age.toSeconds() + " giây)");
      }
      return new Accepted();
    }
  }

  /** Chống phát lại trong cửa sổ 5 phút: nhớ event id đã xử lý (ngoài đời: bảng DB có unique). */
  static final class ProcessedEvents {
    private final Set<String> seen = new HashSet<>();

    boolean firstTime(String eventId) {
      return seen.add(eventId);
    }
  }

  public static void main(String[] args) {
    byte[] secret = "whsec_demo_khong_dung_that".getBytes(StandardCharsets.UTF_8);
    Instant now = Instant.parse("2027-03-01T13:05:00Z");
    Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    WebhookVerifier verifier = new WebhookVerifier(List.of(secret), clock);
    ProcessedEvents processed = new ProcessedEvents();

    String body = "{\"id\":\"evt_001\",\"type\":\"payment.succeeded\",\"bookingId\":\"B-124\",\"amount\":500000}";
    byte[] raw = body.getBytes(StandardCharsets.UTF_8);
    long ts = now.minusSeconds(30).getEpochSecond();
    String header = sign(secret, ts, raw);
    System.out.println("Header: " + header);

    show("1. Hợp lệ", verifier.verify(header, raw));

    String tampered = body.replace("500000", "5000");
    show("2. Sửa số tiền", verifier.verify(header, tampered.getBytes(StandardCharsets.UTF_8)));

    String reformatted = body.replace(",", ", "); // cùng JSON, khác khoảng trắng
    show("3. JSON định dạng lại", verifier.verify(header, reformatted.getBytes(StandardCharsets.UTF_8)));

    String forged = sign("doan-bua".getBytes(StandardCharsets.UTF_8), ts, raw);
    show("4. Kẻ giả không có secret", verifier.verify(forged, raw));

    long old = now.minus(Duration.ofHours(2)).getEpochSecond();
    show("5. Gói cũ 2 giờ trước", verifier.verify(sign(secret, old, raw), raw));

    String swappedTs = header.replace("t=" + ts, "t=" + now.getEpochSecond());
    show("6. Đổi t cho 'mới' lại", verifier.verify(swappedTs, raw));

    show("7. Thiếu header", verifier.verify(null, raw));

    // 8. Phát lại đúng gói hợp lệ trong vòng 5 phút: chữ ký vẫn đúng -> cần chống trùng theo event id
    for (int i = 1; i <= 2; i++) {
      Result r = verifier.verify(header, raw);
      boolean fresh = r instanceof Accepted && processed.firstTime("evt_001");
      System.out.printf("8.%d Gửi gói evt_001 lần %d: chữ ký %s, %s%n", i, i,
          r instanceof Accepted ? "đúng" : "sai", fresh ? "xử lý" : "bỏ qua (đã xử lý)");
    }

    // 9. Xoay vòng secret: chấp nhận cả cũ lẫn mới trong giai đoạn chuyển tiếp
    byte[] newSecret = "whsec_moi_khong_dung_that".getBytes(StandardCharsets.UTF_8);
    WebhookVerifier rotating = new WebhookVerifier(List.of(newSecret, secret), clock);
    show("9. Ký bằng secret cũ, đang xoay vòng", rotating.verify(header, raw));
  }

  static String sign(byte[] secret, long ts, byte[] rawBody) {
    byte[] payload = concat((ts + ".").getBytes(StandardCharsets.UTF_8), rawBody);
    return "t=" + ts + ",v1=" + HexFormat.of().formatHex(hmacSha256(secret, payload));
  }

  static void show(String label, Result r) {
    String text = switch (r) {
      case Accepted a -> "CHẤP NHẬN";
      case Rejected rej -> "TỪ CHỐI: " + rej.reason();
    };
    System.out.printf("%-38s %s%n", label, text);
  }

  static byte[] hmacSha256(byte[] key, byte[] data) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key, "HmacSHA256"));
      return mac.doFinal(data);
    } catch (java.security.GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  static byte[] concat(byte[] a, byte[] b) {
    byte[] out = new byte[a.length + b.length];
    System.arraycopy(a, 0, out, 0, a.length);
    System.arraycopy(b, 0, out, a.length, b.length);
    return out;
  }
}
```

Ghi chú về lời giải:

- Vòng lặp secret **không** dừng sớm khi gặp secret khớp (`match |= ...`), để thời gian không tiết lộ secret nào trong danh sách đang dùng. Đây là cẩn thận thừa một chút, nhưng rẻ.
- `ProcessedEvents` dùng `HashSet` cho bản thử. Ở M7 nó là bảng `processed_webhook_events(event_id PRIMARY KEY, received_at)`, và việc ghi event id phải nằm **cùng transaction** với việc xác nhận booking, nếu không sẽ có khe hở giữa "đã ghi id" và "đã xác nhận".
- Event id lấy từ body **sau khi** chữ ký đã đúng. Bản thử truyền thẳng `"evt_001"` cho gọn.

</details>

### Bài 4: Dependabot và ghim SHA (trên fork hoặc repo thử)

1. Tạo `.github/dependabot.yml` như mục 9, push lên fork. Vào tab Insights → Dependency graph → Dependabot để xem lần chạy đầu.
2. Đổi ba dòng `uses:` trong `ci.yml` sang dạng `@<SHA> # vX`. Chạy CI, phải xanh như cũ.

**Kết quả mong đợi:** trong vòng vài phút đến một ngày, Dependabot mở PR cho những dependency hoặc action có bản mới hơn (có thể không có PR nào nếu mọi thứ đã mới nhất; đó cũng là một kết quả). CI với action ghim SHA chạy xanh.

<details>
<summary>🔑 Gợi ý kiểm tra SHA</summary>

`git ls-remote --tags https://github.com/actions/checkout` liệt kê tag và SHA. Với tag có annotation sẽ có thêm dòng kết thúc bằng `^{}`; SHA trên dòng đó mới là SHA của **commit**. Hoặc mở trang release trên GitHub, bấm vào commit của release để lấy SHA đầy đủ 40 ký tự.

</details>

### Bài 5: quét bằng Trivy (nếu bạn cài được Trivy)

Chạy `trivy fs --scanners vuln,secret .` trong thư mục TicketHub. Đọc kết quả: có lỗ hổng nào trong dependency không, có secret nào không. Sau đó tạo một file thử chứa chuỗi giống AWS access key (ví dụ `AKIA` + 16 ký tự in hoa) **trong một thư mục thử ngoài repo**, quét thư mục đó.

**Kết quả mong đợi:** với TicketHub M0, có thể không có phát hiện nào (ít dependency, phiên bản mới); thư mục thử thì Trivy báo một secret loại AWS. Nếu Trivy báo lỗ hổng trong dependency của TicketHub, áp dụng quy trình triage ở mục 10.

---

## 15. Áp dụng vào TicketHub (M7)

Đi qua các **quyết định thiết kế**; code thật bạn viết trong story M7.

### 15.1. Quyết định 1: lớp validate

- DTO riêng cho từng request (`HoldRequest`, `ConfirmBookingRequest`...) với Bean Validation cho kích thước và độ dài; định dạng nghiệp vụ giao cho value object của domain (`SeatCode.parse`), để chỉ có **một** định nghĩa mã ghế hợp lệ.
- Lỗi validate trả `400` dạng `application/problem+json`, không lặp lại giá trị độc hại.
- Giới hạn body ở reverse proxy và ở server.

### 15.2. Quyết định 2: rate limit

| Endpoint | Key | Thuật toán | Giới hạn gợi ý | Vì sao |
|---|---|---|---|---|
| `POST /auth/login` (nếu tự làm) | IP + email đích | Sliding log | 5 lần / 15 phút | Ít request, cần chính xác; hash chậm đắt |
| `POST /events/{id}/holds` | Người dùng | Token bucket | Sức chứa 5, nạp 1 / 10 giây | Cho phép bấm dồn vài lần, chặn bot |
| Toàn bộ API | IP | Sliding counter ở gateway | 300 / phút | Chặn thô, rẻ |

Giới hạn **nghiệp vụ** (tối đa 8 ghế đang giữ mỗi khách mỗi sự kiện) nằm trong domain, không phải rate limit. Nhiều instance thì bộ đếm ở Redis.

### 15.3. Quyết định 3: CORS

Chỉ cho `https://tickethub.example` (và origin của staging, cấu hình theo môi trường, **không** cộng chuỗi hay so khớp đuôi); `allowCredentials = false` vì dùng Bearer token; liệt kê method và header cụ thể.

### 15.4. Quyết định 4: webhook thanh toán

| Quyết định | Chọn | Phương án đã cân nhắc |
|---|---|---|
| Xác minh nguồn gửi | HMAC-SHA256 trên `t.body_gốc`, so bằng `isEqual` | URL bí mật (lộ qua log); chỉ IP allowlist (không chống sửa nội dung) |
| Chống phát lại | Cửa sổ 5 phút + bảng event id unique | Chỉ cửa sổ thời gian (vẫn phát lại được trong 5 phút) |
| Xoay vòng secret | Danh sách secret, cấu hình qua secret manager | Một secret (phải chấp nhận gián đoạn khi đổi) |
| Phản hồi cổng | `2xx` nhanh, xử lý nặng bất đồng bộ (M6 có queue) | Xử lý đồng bộ (cổng timeout và gửi lại) |
| Độ tin cậy dữ liệu | Đối chiếu số tiền với booking; cân nhắc hỏi lại API cổng | Tin hoàn toàn nội dung webhook |

Test case cho story webhook:

| # | Given | When | Then |
|---|---|---|---|
| 1 | Booking B-124 chờ thanh toán, webhook hợp lệ | Nhận | `200`, booking `CONFIRMED`, vé được phát |
| 2 | Body bị sửa số tiền | Nhận | `401`/`400`, booking không đổi, có log cảnh báo bảo mật |
| 3 | Timestamp cũ 10 phút | Nhận | Từ chối |
| 4 | Cùng event id gửi hai lần | Nhận lần 2 | `200`, không phát vé lần hai |
| 5 | Chữ ký đúng nhưng số tiền nhỏ hơn tổng booking | Nhận | Không xác nhận, đánh dấu cần xem xét |
| 6 | Đang xoay vòng, ký bằng secret cũ | Nhận | Chấp nhận |
| 7 | Thiếu header chữ ký | Nhận | Từ chối |
| 8 | Webhook cho booking đã hết hạn giữ ghế | Nhận | Không xác nhận ghế đã nhả; hoàn tiền theo quy trình (G4.12) |

### 15.5. Quyết định 5: pipeline bảo mật trong CI (M5 → M7)

```
PR mở ──► ./mvnw verify (test, format, lint)        đã có từ INF-04
      ├─► CodeQL (SAST)                              mới ở M7
      ├─► gitleaks (secret scanning)                 mới ở M7
      ├─► Trivy fs (dependency + misconfig)          mới ở M7
      └─► (build image) ─► Trivy image, fail CRITICAL/HIGH đã có bản sửa
Release ─► SBOM CycloneDX đính kèm
Hằng tuần ─► Dependabot PR; ZAP baseline scan trên staging
```

Ghi vào PR/ADR: các action bên thứ ba ghim SHA; `permissions` tối thiểu cho từng job (job CodeQL cần thêm `security-events: write` để tải kết quả lên).

---

## 16. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Bind JSON thẳng vào entity | Mass assignment: khách đặt giá, trạng thái (2.5) | DTO riêng, giá tính ở server |
| Validate bằng blocklist ký tự "xấu" | Luôn có cách viết khác; chặn nhầm dữ liệu thật | Allowlist + câu lệnh SQL có tham số |
| Không giới hạn kích thước body, số phần tử | Một request làm cạn RAM/CPU (API4) | Giới hạn ở proxy, server, DTO |
| Rate limit fixed window cho đăng nhập | Cho qua gấp đôi ở ranh giới (3.2) | Sliding log hoặc token bucket |
| Bộ đếm rate limit trong RAM khi có nhiều instance | Mỗi instance đếm riêng | Redis |
| Trả `503` cho rate limit | Client không phân biệt được với lỗi server | `429` + `Retry-After` |
| Nghĩ CORS bảo vệ API | Bot, curl không quan tâm CORS (4.3) | Xác thực, phân quyền, rate limit |
| Phản chiếu `Origin` kèm `Allow-Credentials: true` | Mọi trang web đọc được dữ liệu người dùng | Danh sách origin cụ thể |
| Kiểm chữ ký webhook trên JSON đã parse | Byte khác, chữ ký không khớp, rồi bị tắt kiểm tra | Body gốc |
| Chỉ kiểm timestamp, không lưu event id | Phát lại trong cửa sổ, cổng retry gây xử lý trùng | Bảng event id unique |
| So chữ ký bằng `equals` | Timing attack | `MessageDigest.isEqual` |
| Bỏ mặc PR Dependabot | Nợ nâng cấp tích lũy, CVE không được vá | Merge hằng tuần, nhờ CI xanh |
| `uses: some/action@v1` | Tag di chuyển được (tj-actions) | Ghim SHA, Dependabot cập nhật |
| `.trivyignore` không lý do | Lỗ hổng bị lãng quên mãi | Ghi lý do và ngày xem lại |
| Tin công cụ quét là đủ | Không bắt được lỗi logic | Review + threat modeling |

---

## 17. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> So sánh token bucket và sliding window. Khi nào dùng cái nào?</summary>

Token bucket có hai tham số: sức chứa (cho phép dồn cục) và tốc độ nạp (trung bình dài hạn); bộ nhớ nhỏ; hợp với API gateway và người dùng thật hay thao tác theo đợt. Sliding window log chính xác tuyệt đối nhưng tốn bộ nhớ theo giới hạn; hợp với giới hạn nhỏ như đăng nhập. Sliding window counter xấp xỉ bằng hai bộ đếm, rẻ, sai số nhỏ. Fixed window đơn giản nhất nhưng cho qua tới gấp đôi ở ranh giới. Nhiều instance thì cần kho chung (Redis) với thao tác nguyên tử.

</details>

<details>
<summary><b>Q2.</b> CORS bảo vệ cái gì và không bảo vệ cái gì?</summary>

CORS là cơ chế trình duyệt cho phép server nới same-origin policy: chỉ định origin nào được JavaScript đọc response. Nó bảo vệ dữ liệu của người dùng trong trình duyệt khỏi trang web khác. Nó không chặn client ngoài trình duyệt (curl, bot), không chặn request đơn giản tới server (chỉ chặn đọc kết quả), và không thay thế chống CSRF. Lỗi cấu hình nguy hiểm nhất là phản chiếu mọi origin kèm cho phép credentials.

</details>

<details>
<summary><b>Q3.</b> Thiết kế xác minh webhook thanh toán.</summary>

Secret chung sinh ngẫu nhiên, lưu ở secret manager. Bên gửi ký HMAC-SHA256 trên `timestamp + "." + body gốc`, gửi trong header. Bên nhận đọc body gốc, tính lại, so bằng hàm thời gian hằng định, kiểm timestamp trong cửa sổ vài phút, kiểm event id chưa xử lý (bảng unique, cùng transaction với thay đổi nghiệp vụ), trả 2xx nhanh và xử lý bất đồng bộ. Hỗ trợ nhiều secret để xoay vòng. Đối chiếu số tiền; với giao dịch quan trọng thì hỏi lại API của cổng.

</details>

<details>
<summary><b>Q4.</b> Vì sao nên ghim GitHub Actions theo SHA thay vì tag?</summary>

Tag Git di chuyển được; nếu repo của action bị chiếm, kẻ tấn công trỏ tag sang commit độc và mọi workflow dùng tag đó chạy code độc với secret của bạn (vụ tj-actions/changed-files năm 2025). SHA là hash nội dung commit, không thay được. Kết hợp Dependabot để tự cập nhật SHA, và `permissions` tối thiểu để giới hạn thiệt hại.

</details>

<details>
<summary><b>Q5.</b> SAST, DAST, SCA khác nhau thế nào? SBOM dùng để làm gì?</summary>

SAST đọc mã nguồn (phân tích luồng ô nhiễm) tìm khuôn mẫu lỗ hổng, chạy mỗi PR. DAST tấn công ứng dụng đang chạy từ bên ngoài, chạy trên staging. SCA đối chiếu dependency với cơ sở dữ liệu CVE. SBOM là danh sách thành phần của một bản build theo chuẩn CycloneDX hoặc SPDX; khi CVE mới xuất hiện, tra SBOM để biết ngay bản nào đang chạy bị ảnh hưởng. Cả ba công cụ đều không bắt được lỗi logic nghiệp vụ.

</details>

---

## 18. Ôn tập

### 18.1. Tóm tắt

- Validate ở biên: allowlist, giới hạn kích thước/số lượng/độ sâu; DTO riêng chống mass assignment; định dạng nghiệp vụ giao cho value object.
- Rate limit: chọn key trước, thuật toán sau; fixed window gấp đôi ở ranh giới; token bucket cho phép dồn có kiểm soát; trả `429` + `Retry-After`; nhiều instance thì Redis.
- CORS do trình duyệt thực thi, nới SOP; không bảo vệ server, không chặn bot, không thay chống CSRF; origin cụ thể, không phản chiếu.
- Webhook: HMAC trên body gốc kèm timestamp được ký, so hằng định, cửa sổ thời gian + event id, nhiều secret khi xoay vòng, đối chiếu số tiền.
- Supply chain: biết mình dùng gì (SBOM), biết cái nào có lỗ hổng (Dependabot, Trivy), cập nhật đều, ghim phiên bản và SHA, quyền CI tối thiểu.
- SAST/SCA/secret scanning mỗi PR, DAST trên staging, con người cho lỗi logic.

### 18.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Origin gồm những gì? | Scheme + host + port |
| CORS do ai thực thi? | Trình duyệt |
| Request đơn giản có tới server khi origin không được phép? | Có; chỉ bị chặn đọc response |
| Khi nào có preflight? | Method/header/content-type không thuộc nhóm "đơn giản", ví dụ JSON hoặc `Authorization` |
| Fixed window sai ở đâu? | Ranh giới cửa sổ, cho qua tới 2 × giới hạn |
| Hai tham số của token bucket? | Sức chứa và tốc độ nạp |
| Webhook ký trên gì? | `timestamp + "." + body gốc` |
| Vì sao cần bảng event id khi đã có timestamp? | Phát lại trong cửa sổ, cổng retry |
| Vì sao ghim action theo SHA? | Tag di chuyển được |
| SBOM trả lời câu hỏi nào? | "Bản đang chạy có dùng thư viện X phiên bản Y không?" |

### 18.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao TicketHub biết chắc tin nhắn 'khách đã trả tiền' là thật, dù ai cũng có thể gửi tin nhắn đến cùng địa chỉ đó?"** Nói được ý con dấu riêng, ý ghi giờ lên tin nhắn và ý sổ ghi tin nhắn đã nhận là bạn đã hiểu.

### 18.4. Luyện thêm

- **OWASP crAPI** (completely ridiculous API): một API cố ý có lỗ hổng, luyện đúng OWASP API Top 10.
- **PortSwigger Web Security Academy**, chủ đề CORS: các bài lab về phản chiếu origin và origin `null`.

## Đọc thêm

- OWASP API Security Top 10 (2023); OWASP Cheat Sheet Series: *Input Validation*, *REST Security*, *Mass Assignment*.
- MDN Web Docs: *Cross-Origin Resource Sharing (CORS)* và *Same-origin policy*.
- RFC 6585 (mã `429`), RFC 9110 (`Retry-After`).
- Tài liệu Stripe về xác minh chữ ký webhook (mục "Check the webhook signatures"): một thiết kế thật để đối chiếu với mục 6.
- GitHub Docs: *Security hardening for GitHub Actions*, *Configuring Dependabot version updates*.
- Tài liệu Trivy (trivy.dev), CycloneDX (cyclonedx.org), SLSA (slsa.dev).
