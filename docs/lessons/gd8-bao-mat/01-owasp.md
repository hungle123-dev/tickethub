# G8.01 — OWASP Top 10

> Mức: 🟡 · Đọc trong: 45 phút · Học trước: M7 · Roadmap: GĐ8 "OWASP Top 10"

## Vì sao cần?

Bảo mật không phải việc riêng của "đội bảo mật". Phần lớn lỗ hổng là **lỗi lập trình bình thường**: quên kiểm tra quyền, nối chuỗi SQL, tin dữ liệu người dùng gửi lên. **OWASP Top 10** là danh sách 10 nhóm rủi ro phổ biến nhất của ứng dụng web, được cập nhật định kỳ dựa trên dữ liệu thật. Mọi lập trình viên backend nên biết nó.

## 1. Tư duy nền

- **Không tin dữ liệu đầu vào**: mọi thứ từ client (body, query, header, cookie, file) đều có thể bị giả mạo. Kiểm tra ở **server**.
- **Phòng thủ nhiều lớp** (defense in depth): một lớp thủng còn lớp khác.
- **Mặc định từ chối** (deny by default), **quyền tối thiểu** (least privilege).
- **Bảo mật từ thiết kế** (secure by design), không phải dán vào cuối ([G8.06](06-threat-modeling.md)).

## 2. Mười nhóm (phiên bản 2021, ví dụ theo TicketHub)

### A01 — Broken Access Control (kiểm soát truy cập hỏng) ⭐ phổ biến nhất
Người dùng làm được việc không được phép.
```
GET /bookings/B-124     ← khách 77 xem booking của khách 78 chỉ bằng cách đổi ID (IDOR)
```
Phòng: kiểm tra quyền **trên từng tài nguyên** ở server ("booking này có thuộc người đang đăng nhập không?"), mặc định từ chối, test phân quyền ([G8.03](03-authorization.md)).

### A02 — Cryptographic Failures (lỗi mật mã)
Dữ liệu nhạy cảm không được bảo vệ: HTTP thay vì HTTPS, mật khẩu lưu bằng MD5, khóa mã hóa trong mã nguồn.
Phòng: TLS mọi nơi, hash mật khẩu bằng Argon2/bcrypt, quản lý secret đúng ([G8.04](04-ma-hoa-secret.md)).

### A03 — Injection
Dữ liệu người dùng bị hiểu thành **lệnh**.
```java
// ❌ SQL injection: name = "x' OR '1'='1"
String sql = "SELECT * FROM events WHERE name = '" + name + "'";

// ✅ Tham số hóa: dữ liệu luôn là dữ liệu
jdbc.query("SELECT * FROM events WHERE name = ?", mapper, name);
```
Cũng áp dụng cho: lệnh hệ điều hành, LDAP, biểu thức template, và **XSS** (chèn script vào trang HTML: phòng bằng escape đầu ra, Content-Security-Policy).

### A04 — Insecure Design (thiết kế không an toàn)
Lỗi nằm ở thiết kế, code đúng cũng không cứu được. Ví dụ: không giới hạn số ghế một người giữ → bot giữ hết ghế rồi để hết hạn, lặp lại, chặn người mua thật.
Phòng: threat modeling, giới hạn nghiệp vụ (tối đa 8 ghế/hold, rate limit theo người dùng).

### A05 — Security Misconfiguration (cấu hình sai)
Tài khoản mặc định, stack trace trả về client, Actuator mở ra Internet, CORS `*`, bucket công khai.
Phòng: cấu hình an toàn mặc định, tắt thứ không dùng, kiểm tra cấu hình tự động.

### A06 — Vulnerable and Outdated Components (thành phần có lỗ hổng)
Thư viện có CVE đã biết (Log4Shell, 2021).
Phòng: quét dependency, cập nhật thường xuyên (Dependabot) ([G8.05](05-bao-mat-api-supply-chain.md)).

### A07 — Identification and Authentication Failures (lỗi xác thực)
Cho phép mật khẩu yếu, không chống dò mật khẩu, session không hết hạn, token không kiểm tra chữ ký.
Phòng: [G8.02](02-authentication.md).

### A08 — Software and Data Integrity Failures (toàn vẹn phần mềm và dữ liệu)
Tin vào cập nhật, plugin, pipeline CI, dữ liệu deserialize không được xác minh.
Phòng: ký và xác minh artifact, bảo vệ pipeline, không deserialize đối tượng Java từ nguồn không tin cậy.

### A09 — Security Logging and Monitoring Failures
Bị tấn công mà không biết: không log đăng nhập thất bại, không cảnh báo. Hoặc ngược lại: log chứa mật khẩu.
Phòng: log sự kiện bảo mật (đăng nhập, đổi quyền, truy cập bị từ chối), cảnh báo bất thường, không log secret ([G7.01](../gd7-giam-sat/01-logging.md)).

### A10 — Server-Side Request Forgery (SSRF)
Server bị lừa gọi tới địa chỉ do kẻ tấn công chọn. Ví dụ: tính năng "nhập URL ảnh sự kiện" → kẻ tấn công nhập `http://169.254.169.254/` (dịch vụ metadata của cloud, chứa credential).
Phòng: danh sách cho phép (allowlist) domain, chặn địa chỉ nội bộ, không trả nguyên response về client.

> OWASP cập nhật danh sách định kỳ (bản mới nhất có thể đã đổi thứ tự hoặc gộp nhóm). Tinh thần không đổi; hãy xem bản hiện hành trên owasp.org.

## 3. Xử lý lỗi an toàn

```json
// ❌ Lộ thông tin nội bộ
{"error": "org.postgresql.util.PSQLException: relation \"bookings\" ... at io.tickethub..."}

// ✅ Thông báo chung + mã để tra log
{"type": "about:blank", "title": "Internal error", "status": 500, "traceId": "4bf92f…"}
```
Chi tiết nằm trong log (có trace ID), không nằm trong response ([G4.01](../gd4-backend/01-rest-api.md)).

## Trong TicketHub (M7)

- Checklist OWASP cho mỗi endpoint trong PR template.
- Test tự động: khách A không xem/hủy được booking của khách B; truy vấn đều tham số hóa; lỗi 500 không lộ stack trace.
- Giới hạn nghiệp vụ: số ghế/hold, số hold đang hoạt động/người dùng.
- Quét bằng **OWASP ZAP** trên staging (DAST).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Chỉ ẩn nút trên giao diện, server không kiểm tra quyền | Kiểm tra ở server |
| Nối chuỗi SQL "vì input đã validate" | Luôn tham số hóa |
| Trả stack trace ra client | Thông báo chung + trace ID |
| Validate ở client là đủ | Client chỉ để trải nghiệm; server mới là rào chắn |
| "Hệ thống nhỏ, ai thèm tấn công" | Bot quét tự động mọi thứ có trên Internet |

## Tóm tắt

- Không tin đầu vào; phòng thủ nhiều lớp; mặc định từ chối; quyền tối thiểu.
- Top 3 cần nhớ nhất: kiểm soát truy cập hỏng, lỗi mật mã, injection.
- Thiết kế cũng có thể không an toàn (giới hạn nghiệp vụ).
- Lỗi trả về chung chung; chi tiết ở log.

## Bài tập

1. Tìm lỗ hổng: `GET /bookings/{id}` trả booking nếu tồn tại. Sửa thế nào?
2. Vì sao `PreparedStatement` chống được SQL injection, còn "escape dấu nháy" thì không đáng tin?
3. Nêu 3 cách bot có thể lạm dụng TicketHub (không phải lỗi code) và cách phòng.

<details>
<summary>Xem đáp án</summary>

1. IDOR (A01). Sửa: tải booking theo **cả** `id` và `customerId` của người đang đăng nhập (hoặc kiểm tra `booking.customerId().equals(current)`), không khớp → trả **404** (không tiết lộ booking tồn tại). Viết test cho trường hợp khách khác.
2. Với tham số, câu SQL và dữ liệu được gửi **tách riêng** tới DB; dữ liệu không bao giờ được phân tích như SQL. Escape thủ công dễ sót trường hợp (bảng mã, ký tự đặc biệt của từng DB, quên ở một chỗ).
3. (a) Giữ hàng loạt ghế rồi để hết hạn để chặn người khác → giới hạn ghế/hold, hold đang hoạt động/người dùng, rate limit. (b) Mua hết vé để bán lại → giới hạn vé/người/sự kiện, xác minh tài khoản, phát hiện bất thường. (c) Dò hàng triệu lần sơ đồ ghế → rate limit, cache, CAPTCHA/hàng chờ vào cửa khi tải cao.

</details>

## Đọc thêm

- owasp.org/Top10
- OWASP Cheat Sheet Series (cheatsheetseries.owasp.org)
- PortSwigger Web Security Academy (bài thực hành miễn phí)
