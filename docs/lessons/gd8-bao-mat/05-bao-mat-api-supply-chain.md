# G8.05 — Bảo mật API, chuỗi cung ứng phần mềm, SAST/DAST

> Mức: 🟡 · Đọc trong: 40 phút · Học trước: M7 · Roadmap: GĐ8 "Bảo mật API (rate limit, CORS, validate input), dependency scanning, SAST/DAST, container security"

## Vì sao cần?

Code của bạn chỉ chiếm vài phần trăm những gì chạy trên production: phần còn lại là thư viện, framework, image nền, công cụ build, GitHub Actions của người khác. Kẻ tấn công biết điều đó. **Log4Shell** (2021) làm hàng triệu hệ thống Java bị chiếm quyền vì **một thư viện log**. Bài này gồm hai phần: làm chắc **cửa vào** (API) và làm sạch **nguồn cung** (dependency, build, image).

## Phần A — Bảo mật API

### 1. Validate đầu vào ở biên
```java
public record HoldRequest(
    @NotNull @Size(min = 1, max = 8) List<@Pattern(regexp = "[A-Z][0-9]{1,2}") String> seats) {}
```
- Kiểm tra kiểu, độ dài, khoảng giá trị, định dạng **ở controller**; sau đó đổi sang value object (`SeatCode.parse`) — domain tự bảo vệ bất biến của nó ([G0.03](../gd0-nen-tang/03-value-object-entity.md)).
- Giới hạn **kích thước body** (chống gửi JSON 500MB), số phần tử, độ sâu lồng nhau.
- **Allowlist** (cho phép những gì đã biết) tốt hơn blocklist (chặn những gì xấu đã biết).
- **Mass assignment**: không bind thẳng JSON vào entity (khách gửi `"status": "CONFIRMED"` hay `"role": "ADMIN"`). Dùng DTO riêng cho từng request.

### 2. Rate limiting
Giới hạn số request theo IP/người dùng/API key: chống dò mật khẩu, bot, quá tải. Trả **429 Too Many Requests** + `Retry-After`. Thuật toán ở [G9.04](../gd9-system-design/04-rate-limiting-resilience.md).

### 3. CORS
Trình duyệt chặn JavaScript ở `evil.com` gọi API của bạn **trừ khi** API cho phép. CORS là **nới lỏng** chính sách đó, không phải cơ chế bảo vệ server.
```java
config.setAllowedOrigins(List.of("https://tickethub.example"));   // KHÔNG dùng "*" kèm credentials
```

### 4. Header bảo mật
`Strict-Transport-Security`, `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`. Spring Security bật phần lớn mặc định.

### 5. Xác thực chữ ký webhook
Cổng thanh toán gọi `POST /webhooks/payment` báo "đã thanh toán". Ai cũng gọi được URL đó, nên **phải xác minh** request đến từ cổng thật:
```java
byte[] expected = hmacSha256(webhookSecret, timestampHeader + "." + rawBody);
if (!MessageDigest.isEqual(expected, hexToBytes(signatureHeader))) {
  throw new UnauthorizedException("invalid webhook signature");
}
if (Duration.between(Instant.ofEpochSecond(timestamp), clock.instant()).abs().toMinutes() > 5) {
  throw new UnauthorizedException("stale webhook");          // chống phát lại (replay)
}
```
- Tính HMAC trên **body gốc** (chưa parse); so sánh bằng hàm **thời gian hằng định** (`MessageDigest.isEqual`).
- Kiểm tra timestamp để chống phát lại; xử lý idempotent theo ID sự kiện vì cổng có thể gửi lại ([G4.12](../gd4-backend/12-idempotency-retry.md)).
- Thao tác quan trọng (xác nhận booking): có thể **hỏi lại** API cổng thanh toán để chắc chắn trạng thái.

### 6. Không lộ nhiều hơn cần thiết
- Response chỉ chứa trường cần (không trả cả entity có `passwordHash`).
- Actuator chỉ mở `health` ra ngoài; phần còn lại ở cổng/mạng nội bộ.
- Lỗi chung chung + trace ID ([G8.01](01-owasp.md)).
- **OWASP API Security Top 10**: danh sách riêng cho API (BOLA — tương đương IDOR, lạm dụng luồng nghiệp vụ, tiêu thụ tài nguyên không giới hạn...).

## Phần B — Chuỗi cung ứng phần mềm (supply chain)

### 7. Quét dependency (SCA — Software Composition Analysis)
| Công cụ | Cách dùng |
|---|---|
| **Dependabot** (GitHub) | Cảnh báo CVE + tự mở PR nâng phiên bản |
| OWASP Dependency-Check | Plugin Maven, quét theo cơ sở dữ liệu CVE |
| Trivy, Grype, Snyk | Quét cả dependency lẫn image |

```yaml
# .github/dependabot.yml
version: 2
updates:
  - package-ecosystem: maven
    directory: "/"
    schedule: { interval: weekly }
  - package-ecosystem: github-actions
    directory: "/"
    schedule: { interval: weekly }
```

Không phải CVE nào cũng nguy hiểm với bạn (có thể bạn không gọi tới hàm lỗi), nhưng **cập nhật thường xuyên** rẻ hơn nhiều so với nâng cấp 3 năm một lần.

### 8. Bảo vệ build và CI
- **Ghim phiên bản**: dependency trong `pom.xml` có phiên bản cố định; Maven Wrapper có checksum; GitHub Actions bên thứ ba ghim theo **SHA commit** (tag có thể bị di chuyển).
- `permissions` tối thiểu cho `GITHUB_TOKEN` ([G6.02](../gd6-devops/02-ci-cd.md)).
- Không chạy workflow có secret cho PR từ fork không tin cậy (`pull_request_target` nguy hiểm).
- Branch protection + review bắt buộc: không ai một mình đưa code lên production ([G1.03](../gd1-cong-cu/03-branching-commit.md)).
- **SBOM** (Software Bill of Materials, CycloneDX/SPDX): danh sách mọi thành phần trong bản build → khi có CVE mới, trả lời ngay "chúng ta có bị ảnh hưởng không?".
- **Ký artifact** (Sigstore/cosign) và **SLSA** (khung đánh giá mức độ an toàn của chuỗi build).
- Cẩn thận **typosquatting**: thư viện tên gần giống thư viện nổi tiếng.

### 9. Bảo mật container
- Image nền tối thiểu (JRE slim, distroless), cập nhật thường xuyên.
- Không chạy bằng root; hệ thống file chỉ đọc khi có thể ([G6.01](../gd6-devops/01-docker.md)).
- Quét image trong CI: `trivy image ghcr.io/<owner>/tickethub:sha-…` — fail khi có lỗ hổng CRITICAL đã có bản sửa.
- Không đưa secret vào image.

## Phần C — Kiểm thử bảo mật tự động

| Loại | Làm gì | Khi nào | Công cụ |
|---|---|---|---|
| **SAST** (Static) | Đọc mã nguồn tìm mẫu lỗ hổng (SQL nối chuỗi, deserialize không an toàn) | Mỗi PR | **CodeQL** (miễn phí cho repo công khai), Semgrep, SpotBugs + FindSecBugs |
| **SCA** | Dependency có CVE | Mỗi PR + định kỳ | Dependabot, Trivy |
| **Secret scanning** | Secret trong code | Pre-commit + mỗi push | gitleaks, GitHub push protection |
| **DAST** (Dynamic) | Tấn công app đang chạy từ bên ngoài | Trên staging, định kỳ | **OWASP ZAP** |
| **Pentest** | Chuyên gia thử xâm nhập thủ công | Trước phát hành lớn | — |

Công cụ tự động bắt được lỗi phổ biến; **không** thay được review của con người và threat modeling ([G8.06](06-threat-modeling.md)) cho lỗi logic (IDOR, lạm dụng nghiệp vụ).

## Trong TicketHub (M7)

- Bean Validation cho mọi request DTO; giới hạn body; DTO riêng (không bind entity).
- CORS chỉ cho domain frontend; Actuator chỉ mở health.
- Dependabot cho Maven + GitHub Actions; CodeQL workflow; gitleaks; Trivy quét image, fail với CRITICAL.
- SBOM CycloneDX đính kèm mỗi release.
- ZAP baseline scan trên staging hằng tuần.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Bind JSON thẳng vào entity | DTO + ánh xạ tường minh |
| CORS `*` "cho chạy được" | Liệt kê origin cụ thể |
| Bỏ qua PR Dependabot hàng tháng | Merge thường xuyên; test tự động giúp merge tự tin |
| `uses: some/action@v1` | Ghim SHA |
| Image `latest`, chạy root | Image cố định, không root, quét CVE |
| Tin rằng công cụ quét là đủ | Kết hợp review + threat modeling |

## Tóm tắt

- API: validate ở biên + value object; giới hạn kích thước; DTO chống mass assignment; rate limit; CORS cụ thể; header bảo mật; lộ tối thiểu.
- Supply chain: quét dependency, cập nhật đều; ghim phiên bản/SHA; quyền CI tối thiểu; SBOM; ký artifact.
- Container: image tối thiểu, không root, quét CVE.
- SAST + SCA + secret scanning mỗi PR; DAST trên staging; con người cho lỗi logic.

## Bài tập

1. Tìm 3 vấn đề: `@PostMapping("/bookings") Booking create(@RequestBody Booking booking) { return repo.save(booking); }`.
2. Thêm workflow CodeQL cho TicketHub (dùng template "CodeQL Analysis" của GitHub). Chạy và đọc kết quả.
3. Một CVE mới được công bố cho thư viện JSON bạn đang dùng. Với SBOM, bạn trả lời "có bị ảnh hưởng không?" nhanh thế nào?

<details>
<summary>Xem đáp án</summary>

1. (a) Mass assignment: khách gửi được `status`, `customerId`, giá tiền. (b) Không validate. (c) Không kiểm tra quyền/không lấy khách từ token; bỏ qua toàn bộ logic nghiệp vụ (domain, use case). (Thêm: trả entity ra ngoài có thể lộ trường nội bộ.)
2. Tự làm. Chú ý chọn ngôn ngữ `java-kotlin`, chế độ build phù hợp với Maven Wrapper và JDK 25.
3. Tìm tên + phiên bản thư viện trong SBOM của từng bản release đang chạy (hoặc dùng công cụ như Dependency-Track nạp SBOM và tự đối chiếu CVE) → biết ngay bản nào bị ảnh hưởng, không cần build lại hay đoán.

</details>

## Đọc thêm

- OWASP API Security Top 10; OWASP Input Validation Cheat Sheet
- slsa.dev; cyclonedx.org; sigstore.dev
- docs.github.com: "Security hardening for GitHub Actions"
