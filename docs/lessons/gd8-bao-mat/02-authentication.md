# G8.02 — Xác thực: session, JWT, OAuth2/OIDC

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M7) |
| **Thời lượng** | Đọc 90–120 phút · Luyện tập 2–3 giờ · Áp dụng M7: 2 buổi (Keycloak + resource server) |
| **Cần biết trước** | [G8.01 OWASP Top 10](01-owasp.md) · [G0.16 Mạng: HTTP, TLS](../gd0-nen-tang/16-mang-may-tinh.md) · [G4.03 Spring Boot](../gd4-backend/03-spring-boot.md) · bài lab xác thực Express bạn đã làm (bcrypt, cookie, JWT HMAC, refresh token rotation) |
| **Dùng cho** | **M7**: đăng nhập qua Keycloak (OIDC), API là resource server xác minh JWT, refresh token xoay vòng, MFA cho organizer · nền cho [G8.03](03-authorization.md) |
| **Roadmap** | GĐ8 — "Authentication: session vs JWT, refresh token, OAuth2 / OIDC" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích vì sao HTTP cần một **credential** (session ID hoặc token) thay vì gửi mật khẩu mỗi request, bằng số liệu chi phí.
2. Mô tả **chính xác** cách lưu mật khẩu (salt, hàm chậm, nâng cấp thuật toán) và các cách chống dò mật khẩu, kể cả chỗ "khóa tài khoản như thẻ ATM" bị lạm dụng.
3. **So sánh session và JWT** theo 7 tiêu chí, và chọn đúng cho từng loại client của TicketHub.
4. Liệt kê **mọi bước xác minh một JWT** và các tấn công tương ứng nếu bỏ sót bước nào (`alg: none`, nhầm thuật toán, sai `aud`).
5. **Vẽ và giải thích từng bước** luồng OAuth 2.0 Authorization Code + PKCE và OpenID Connect: ai giữ gì sau mỗi bước, vì sao cần `state`, `nonce`, `code_verifier`.
6. Tự tính được **PKCE challenge** và **mã TOTP** bằng Java thuần, và giải thích vì sao passkey chống được phishing còn mã OTP thì không.
7. Thiết kế phần xác thực cho TicketHub M7 trên **Spring Security** (resource server) với Keycloak, kèm danh sách test.

## Bản đồ bài học

```
 1. Bài toán ──► 2. AuthN vs AuthZ ──► 3. Mật khẩu ──► 4. Session
                                                          │
       ┌──────────────────────────────────────────────────┘
       ▼
 5. JWT sâu hơn ──► 6. Session hay JWT? ──► 7. Refresh token
                                                │
       ┌────────────────────────────────────────┘
       ▼
 8. OAuth 2.0 + PKCE ──► 9. OpenID Connect ──► 10. MFA ──► 11. Bên trong Spring Security
                                                                │
 16. Ôn tập ◄── 15. Phỏng vấn ◄── 14. Sai lầm ◄── 13. Áp dụng M7 ◄── 12. Luyện tập
```

---

## 1. Bài toán: API làm sao biết request này của ai?

### 1.1. Tình huống

Ở M0, TicketHub là CLI và khách hàng chỉ là một chuỗi `u1` bạn gõ vào lệnh. Không ai giả làm `u1` vì chỉ có bạn dùng máy.

Ở M7, khách gửi `POST /holds` từ trình duyệt. **HTTP không có trạng thái** (stateless): mỗi request đến server là độc lập, server không "nhớ" request trước của cùng người đó. Vậy khi request giữ ghế A1 đến, server phải trả lời được: **"đây là khách u77, và tôi chắc chắn điều đó"**.

### 1.2. Thử ba cách "ngây thơ"

**Cách A: client tự khai báo.**

```
POST /holds
X-Customer-Id: u77
{"eventId":"E-1","seats":["A1"]}
```

Hỏng ngay: ai cũng sửa được header thành `X-Customer-Id: u78`. Đây là "tự viết tên mình lên vé xem phim". Dữ liệu client gửi lên không chứng minh được gì (nguyên tắc "không tin đầu vào", [G8.01](01-owasp.md)).

**Cách B: gửi email và mật khẩu ở mọi request.**

Đúng về mặt "chứng minh", nhưng:

- Mật khẩu đi qua mạng hàng trăm lần mỗi phiên, nằm trong bộ nhớ trình duyệt, dễ lộ hơn nhiều.
- Server phải kiểm tra mật khẩu **mỗi request**. Kiểm tra mật khẩu **cố ý chậm** (mục 3). Ước lượng: một lần bcrypt cỡ vài chục đến khoảng 100 ms CPU. Với 1.000 request/giây lúc mở bán, đó là **50–100 lõi CPU** chỉ để kiểm tra mật khẩu. Không chấp nhận được.
- Không đăng xuất được, không làm MFA được.

**Cách C: sau khi đăng nhập, trả về mã khách `u77` cho client giữ.**

Quay lại cách A: mã khách không bí mật, đoán được, sửa được.

### 1.3. Ý tưởng then chốt

Chứng minh danh tính **một lần** (đăng nhập, tốn kém, có thể nhiều bước), rồi đổi lấy một **credential** (giấy tờ) mà:

1. **Không giả mạo được**: hoặc là một chuỗi ngẫu nhiên không đoán được (session ID), hoặc có chữ ký mà chỉ server tạo được (JWT).
2. **Rẻ để kiểm tra** ở mỗi request.
3. **Có hạn dùng** và **thu hồi được**.

Hai kiểu credential chính, dùng lại ví dụ bạn đã quen:

| | Ví dụ đời thường | Server phải nhớ gì? |
|---|---|---|
| **Session ID** | **Phiếu gửi đồ** ở quầy giữ đồ: chỉ có một con số, đồ (thông tin) nằm ở quầy | Bảng "số phiếu → ai" |
| **JWT** | **Vé xem phim có con dấu**: thông tin in trên vé, con dấu chứng minh rạp phát hành | Không cần nhớ gì, chỉ cần kiểm tra con dấu |

Phần lớn bài này là về đánh đổi giữa hai kiểu đó, và về cách **lấy** được credential an toàn (đăng nhập, OAuth2, OIDC, MFA).

---

## 2. Xác thực khác phân quyền

| | Câu hỏi | Ví dụ | Lỗi HTTP |
|---|---|---|---|
| **Authentication** (xác thực, AuthN) | Bạn là ai? | Token hợp lệ của u77 | **401** Unauthorized, kèm header `WWW-Authenticate` |
| **Authorization** (phân quyền, AuthZ) | Bạn được làm việc này không? | u77 có được hủy B-124 không? ([G8.03](03-authorization.md)) | **403** Forbidden (hoặc 404 để giấu tài nguyên) |

Tên "401 Unauthorized" là một tai nạn lịch sử: thật ra nó nghĩa là **"chưa xác thực"**. Quy tắc nhớ: **401 = "tôi không biết bạn là ai"**, **403 = "tôi biết bạn là ai, và bạn không được làm việc này"**.

**Yếu tố xác thực** (authentication factor) chia ba loại:

| Loại | Ví dụ |
|---|---|
| Thứ bạn **biết** | Mật khẩu, mã PIN |
| Thứ bạn **có** | Điện thoại chạy app TOTP, khóa bảo mật, passkey trên thiết bị |
| Thứ bạn **là** | Vân tay, khuôn mặt (thường chỉ để mở khóa thứ bạn có) |

**MFA** (multi-factor authentication) là dùng **từ hai loại khác nhau** trở lên. Hai mật khẩu không phải MFA.

---

## 3. Mật khẩu: lưu thế nào, chống dò thế nào

Ở M7 TicketHub dùng Keycloak nên **Keycloak** lưu mật khẩu, không phải code của bạn. Nhưng bạn vẫn cần hiểu, vì (1) bạn phải cấu hình Keycloak đúng, (2) phỏng vấn nào cũng hỏi, (3) bạn đã tự làm trong lab và cần biết vì sao từng bước. Phần thuật toán chi tiết ở [G8.04](04-ma-hoa-secret.md).

### 3.1. Từng bước đi tới cách đúng

| Cách lưu | DB bị lộ thì sao? |
|---|---|
| Lưu nguyên văn | Lộ toàn bộ mật khẩu ngay |
| Mã hóa hai chiều (AES) | Khóa thường nằm cùng hệ thống; lộ khóa là lộ hết |
| `SHA-256(password)` | Hai người cùng mật khẩu có cùng hash; bảng tra sẵn (rainbow table) cho mật khẩu phổ biến; GPU tính **hàng tỉ** SHA-256 mỗi giây |
| `SHA-256(salt + password)` với salt ngẫu nhiên riêng mỗi user | Hết bảng tra sẵn, hết "trùng hash", nhưng vẫn **quá nhanh** để dò từng người |
| **Hàm chậm có salt**: bcrypt, scrypt, **Argon2id** | Mỗi lần thử tốn nhiều thời gian (và với Argon2/scrypt, nhiều bộ nhớ) → dò cực kỳ tốn kém |

Vì sao **chậm** là điều tốt? Người dùng thật đăng nhập vài lần mỗi ngày: chậm 50 ms không ai nhận ra. Kẻ tấn công cần thử hàng tỉ mật khẩu: chậm hơn SHA-256 hàng chục nghìn lần nghĩa là hàng tỉ lần thử trở thành bất khả thi về chi phí.

Một chuỗi bcrypt (bạn đã thấy trong lab) tự chứa mọi thứ cần để kiểm tra:

```
$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy
 │  │  └──── 22 ký tự salt ─────┘└────── 31 ký tự hash ──────┘
 │  └── cost = 10 → 2^10 vòng lặp; tăng 1 thì chậm gấp đôi
 └── phiên bản thuật toán
```

Hướng dẫn của OWASP (*Password Storage Cheat Sheet*): ưu tiên **Argon2id** (tối thiểu 19 MiB bộ nhớ, 2 vòng, độ song song 1); nếu không có thì bcrypt với cost từ 10 trở lên. bcrypt chỉ dùng **72 byte đầu** của mật khẩu.

### 3.2. Nâng cấp thuật toán mà không bắt mọi người đổi mật khẩu

Năm nay bạn dùng bcrypt cost 10. Ba năm sau máy nhanh hơn, bạn muốn Argon2id. Không thể "hash lại" vì không có mật khẩu gốc. Cách làm: **ghi tên thuật toán cạnh hash**, và nâng cấp **lúc người dùng đăng nhập thành công** (lúc đó bạn có mật khẩu gốc trong tay).

Spring Security làm đúng việc này bằng `DelegatingPasswordEncoder`:

```
{bcrypt}$2a$10$N9qo8uLOickgx2ZMRZoMye...     ← tiền tố {id} cho biết thuật toán
{argon2}$argon2id$v=19$m=16384,t=2,p=1$...
```

```java
// Trích đoạn minh họa Spring Security (chưa chạy trong repo này)
PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
encoder.matches(raw, stored);           // đọc tiền tố {id}, gọi đúng thuật toán
encoder.upgradeEncoding(stored);        // true nếu nên hash lại bằng thuật toán mặc định mới
```

### 3.3. Luồng đăng nhập và những rò rỉ tinh vi

```
POST /login {email, password}
  1. Tìm user theo email
  2. Nếu không có user → ???
  3. So khớp mật khẩu với hash
  4. Sai → tăng bộ đếm thất bại; trả lỗi chung
  5. Đúng → tạo credential MỚI (session ID mới / token), xóa bộ đếm
```

**Rò rỉ 1: thông báo lỗi.** "Email không tồn tại" và "Sai mật khẩu" là hai thông báo khác nhau, cho kẻ tấn công biết email nào có tài khoản. Luôn trả **một** thông báo: "Email hoặc mật khẩu không đúng".

**Rò rỉ 2: thời gian.** Ở bước 2, nếu user không tồn tại mà bạn trả lỗi **ngay**, request đó mất 2 ms; request với email có thật thì mất 80 ms vì phải chạy bcrypt. Đo thời gian là đủ để dò email. Cách sửa: khi không có user, vẫn chạy so khớp với một **hash giả** cố định, để hai nhánh tốn thời gian như nhau.

**Rò rỉ 3: form đăng ký và quên mật khẩu.** "Email này đã được dùng" cũng lộ tài khoản. Form quên mật khẩu nên luôn trả "Nếu email tồn tại, bạn sẽ nhận được thư".

### 3.4. Chống dò: thẻ ATM và mặt trái của nó

Trong lab, bạn khóa tài khoản sau 5 lần sai, như **thẻ ATM bị nuốt sau 5 lần sai PIN**. Ở ATM điều đó hợp lý vì kẻ gian phải **cầm thẻ của bạn**. Trên Internet thì khác:

- **Kẻ tấn công khóa được tài khoản người khác.** Đêm Rock Night mở bán, đối thủ cố tình gõ sai 5 lần cho 10.000 email khách hàng (lấy từ đâu đó). 10.000 khách bị khóa đúng lúc cần mua vé. Đây là tấn công từ chối dịch vụ (DoS) bằng chính cơ chế bảo vệ.
- **Không chặn được credential stuffing** ([G8.01](01-owasp.md) mục 10): mỗi tài khoản chỉ bị thử **một** lần.

Cách cân bằng hơn:

| Kỹ thuật | Chặn được | Giá |
|---|---|---|
| **Làm chậm dần** theo tài khoản (lần sai thứ 4 đợi 1 giây, thứ 5 đợi 2 giây...) thay vì khóa cứng | Dò một tài khoản | Không khóa người thật hoàn toàn |
| Rate limit theo **IP** và theo **dải IP** | Một máy dò nhiều tài khoản | Botnet nhiều IP vẫn lọt |
| CAPTCHA **sau** vài lần sai, hoặc khi hệ thống thấy bất thường | Bot đơn giản | Phiền người dùng |
| Kiểm tra mật khẩu với **danh sách đã lộ** | Credential stuffing, mật khẩu yếu | Cần dữ liệu hoặc API bên ngoài |
| **MFA** | Gần như mọi kiểu dò mật khẩu | Phiền hơn, cần khôi phục tài khoản |
| Giám sát **tỷ lệ thất bại toàn hệ thống** | Tấn công phân tán | Cần cảnh báo ([G8.01](01-owasp.md) mục 12) |

Kiểm tra danh sách đã lộ có thể làm mà **không gửi mật khẩu ra ngoài**: API "Pwned Passwords" dùng k-anonymity, bạn chỉ gửi **5 ký tự đầu** của SHA-1 mật khẩu, nhận về mọi hậu tố khớp, rồi tự so ở máy mình.

### 3.5. Quy tắc mật khẩu hiện đại (NIST SP 800-63B, bản Rev. 4)

- Mật khẩu dùng **làm yếu tố duy nhất**: tối thiểu **15 ký tự**. Mật khẩu chỉ dùng **trong MFA**: tối thiểu **8 ký tự**.
- Nên cho phép tối đa **ít nhất 64 ký tự** (để người dùng dùng câu dài, trình quản lý mật khẩu).
- **Không** áp đặt luật thành phần (bắt có chữ hoa, số, ký tự đặc biệt).
- **Không** bắt đổi mật khẩu định kỳ; chỉ bắt đổi khi có bằng chứng bị lộ.
- **Có** kiểm tra với danh sách mật khẩu phổ biến, đã lộ.

Lý do: luật thành phần và đổi định kỳ làm người dùng chọn mật khẩu **dễ đoán hơn** (`Password1!` → `Password2!`). Độ dài và việc không nằm trong danh sách đã lộ mới là thứ làm mật khẩu khó dò.

> ✅ **Tự kiểm tra 3:** Vì sao salt không cần bí mật, và có thể lưu ngay cạnh hash?
> <details><summary>Đáp án</summary>Salt không nhằm giấu gì. Nó làm cho (1) hai người cùng mật khẩu có hash khác nhau, và (2) bảng tra dựng sẵn vô dụng, vì kẻ tấn công phải dò <b>riêng cho từng salt</b>, tức riêng từng người. Biết salt không giúp dò nhanh hơn. Thứ làm dò chậm là hàm hash chậm.</details>

---

## 4. Session phía server

### 4.1. Từng bước, kèm trạng thái server

```
Bước 1. POST /login {email, password} → đúng mật khẩu.
        Server sinh session ID ngẫu nhiên (≥ 128 bit, từ SecureRandom).
        Kho session (Redis):
          s8f2…  →  {customer: u77, createdAt: 20:00, lastSeen: 20:00}

Bước 2. Response: Set-Cookie: SESSION=s8f2…; HttpOnly; Secure; SameSite=Lax; Path=/

Bước 3. Request sau: trình duyệt TỰ gửi Cookie: SESSION=s8f2…
        Server tra kho: s8f2… → u77. Cập nhật lastSeen.

Bước 4. POST /logout → server XÓA s8f2… khỏi kho.
        Kho session: (rỗng)
        Cookie cũ dù còn trong trình duyệt cũng vô dụng: hiệu lực ngay lập tức.
```

Tương ứng với ví dụ **phiếu gửi đồ**: phiếu chỉ là một con số; mất phiếu thì báo quầy hủy số đó, phiếu thành giấy lộn.

### 4.2. Thuộc tính cookie (bạn đã làm trong lab, giờ hiểu vì sao)

| Thuộc tính | Chống | Cơ chế |
|---|---|---|
| `HttpOnly` | XSS đánh cắp session | JavaScript (`document.cookie`) không đọc được cookie |
| `Secure` | Nghe lén trên HTTP | Trình duyệt chỉ gửi cookie qua HTTPS |
| `SameSite=Lax` | Phần lớn CSRF | Không gửi cookie trong request từ site khác, trừ điều hướng cấp cao nhất bằng GET |
| `SameSite=Strict` | CSRF chặt hơn | Không gửi cả khi người dùng bấm link từ site khác (phiền: vào từ email bị đăng xuất) |
| Hạn (`Max-Age`) + hết hạn khi không hoạt động ở server | Session bị đánh cắp dùng mãi | Server xóa session sau X phút không hoạt động |

**CSRF** (Cross-Site Request Forgery) là gì? Khách đang đăng nhập TicketHub, mở trang `evil.example`. Trang đó có một form tự submit `POST https://tickethub.example/bookings/B-123/cancel`. Trình duyệt **tự đính kèm cookie** của TicketHub, nên server tưởng khách tự bấm hủy. Cookie là "tự động", và chính sự tự động đó là lỗ hổng. `SameSite` và **CSRF token** (một giá trị ngẫu nhiên phải có trong form, trang lạ không đọc được) là hai lớp chặn. Spring Security bật chống CSRF **mặc định**.

### 4.3. Session fixation (bạn đã vá trong lab)

```
Bước 1. Kẻ tấn công lấy một session ID hợp lệ chưa đăng nhập: SESSION=abc.
Bước 2. Lừa nạn nhân dùng đúng ID đó (ví dụ qua một subdomain bị chiếm có thể đặt cookie).
Bước 3. Nạn nhân đăng nhập. Nếu server GIỮ NGUYÊN ID abc và gắn u77 vào nó...
Bước 4. Kẻ tấn công dùng abc → là u77.
```

Sửa: **cấp ID mới ngay khi đăng nhập thành công** (và khi đổi quyền). Spring Security mặc định làm việc này (chiến lược `changeSessionId`).

### 4.4. Session khi có nhiều instance

Một instance thì kho session nằm trong RAM là đủ. Ở M5–M8 TicketHub chạy nhiều instance sau load balancer: request 1 đến instance A (tạo session), request 2 đến instance B (không biết session). Hai cách:

- **Sticky session**: load balancer luôn đưa một người về cùng instance. Đơn giản, nhưng instance chết thì mất phiên của mọi người trên đó, và tải không đều.
- **Kho session dùng chung** (Redis, qua Spring Session): mọi instance tra cùng một chỗ. Thêm một lần đọc Redis (cỡ dưới 1 ms trong cùng mạng) mỗi request ([G4.10](../gd4-backend/10-caching-redis.md)).

---

## 5. JWT: đi sâu hơn bài lab

### 5.1. Nhắc lại cấu trúc, bằng Java

Trong lab bạn đã ký JWT bằng HMAC trong Node. Đây là cùng ý đó bằng Java thuần (đã chạy thử với JDK 21), để thấy rằng JWT **chẳng có gì bí ẩn**:

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class JwtDemo {

  static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
  static final Base64.Decoder D64 = Base64.getUrlDecoder();

  static byte[] hmac(byte[] key, String data) throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(key, "HmacSHA256"));
    return mac.doFinal(data.getBytes(StandardCharsets.US_ASCII));
  }

  static String sign(byte[] key, String headerJson, String payloadJson) throws Exception {
    String h = B64.encodeToString(headerJson.getBytes(StandardCharsets.UTF_8));
    String p = B64.encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
    String signingInput = h + "." + p;
    return signingInput + "." + B64.encodeToString(hmac(key, signingInput));
  }

  /** Trả về payload nếu chữ ký đúng. Chỉ để học: KHÔNG dùng ở production (thiếu kiểm tra exp, iss, aud). */
  static String verify(byte[] key, String token) throws Exception {
    String[] parts = token.split(Pattern.quote("."), -1);
    if (parts.length != 3) {
      throw new SecurityException("sai định dạng");
    }
    String header = new String(D64.decode(parts[0]), StandardCharsets.UTF_8);
    if (!header.contains("\"alg\":\"HS256\"")) {          // server CỐ ĐỊNH thuật toán, không nghe theo header
      throw new SecurityException("thuật toán không được chấp nhận: " + header);
    }
    byte[] expected = hmac(key, parts[0] + "." + parts[1]);
    byte[] actual = D64.decode(parts[2]);
    if (!MessageDigest.isEqual(expected, actual)) {        // so sánh thời gian hằng
      throw new SecurityException("chữ ký sai");
    }
    return new String(D64.decode(parts[1]), StandardCharsets.UTF_8);
  }
}
```

Với khóa `demo-secret-at-least-32-bytes-long!!` và payload `{"sub":"u77","roles":["CUSTOMER"],"exp":1803902400}` (`exp` = 01/03/2027 12:00 UTC), token sinh ra là:

```
eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJ1NzciLCJyb2xlcyI6WyJDVVNUT01FUiJdLCJleHAiOjE4MDM5MDI0MDB9.LRMfWPj-lwpfIwx1FjfpdWFx6iylOnc1THLHGBkAHwk
```

Chạy thử ba trường hợp cho kết quả: token gốc → trả payload; đổi `CUSTOMER` thành `ADMIN` trong payload mà giữ chữ ký cũ → "chữ ký sai"; header `{"alg":"none"}` → "thuật toán không được chấp nhận". Đúng như **vé xem phim**: sửa chữ trên vé thì con dấu không còn khớp.

### 5.2. HMAC hay chữ ký bất đối xứng?

Trong lab bạn dùng **HS256**: cùng một secret để ký và để kiểm tra. Ở TicketHub M7, token do **Keycloak** ký, còn **API** kiểm tra. Nếu dùng HS256, API phải giữ **cùng secret** với Keycloak, nghĩa là API cũng **ký được** token. Một service bị chiếm là kẻ tấn công tự phát token admin.

Vì vậy hệ thống nhiều bên dùng **chữ ký bất đối xứng**:

| | HS256 (HMAC) | RS256 / ES256 (RSA / ECDSA) |
|---|---|---|
| Khóa ký | Secret chung | **Khóa riêng**, chỉ Keycloak giữ |
| Khóa kiểm tra | Cùng secret đó | **Khóa công khai**, ai giữ cũng được |
| Ai ký được token? | Mọi bên có secret | Chỉ Keycloak |
| Hợp với | Một app tự phát tự kiểm | Auth server tách riêng, nhiều API |

Khóa công khai được phát qua **JWKS** (JSON Web Key Set), ví dụ ở Keycloak: `/realms/tickethub/protocol/openid-connect/certs`. Header JWT có `kid` (key ID) cho biết khóa nào đã ký. Khi Keycloak **xoay khóa** (rotate), nó công bố cả khóa cũ và mới một thời gian; API gặp `kid` lạ thì tải lại JWKS. Không cần deploy lại API để đổi khóa.

### 5.3. Danh sách xác minh đầy đủ

Mỗi request, resource server phải kiểm tra **tất cả**:

| # | Kiểm tra | Nếu bỏ qua thì |
|---|---|---|
| 1 | Định dạng 3 phần, base64url hợp lệ | Lỗi parse gây 500 thay vì 401 |
| 2 | **Thuật toán nằm trong danh sách server cho phép** (không đọc theo header) | `alg: none` (bạn đã khai thác trong lab), nhầm thuật toán (mục 5.4) |
| 3 | **Chữ ký** đúng với khóa theo `kid` từ JWKS **tin cậy** | Token tự chế được chấp nhận |
| 4 | `exp` chưa qua (cho phép lệch giờ nhỏ, cỡ vài chục giây) | Token cũ dùng mãi |
| 5 | `nbf` (not before) nếu có | Token dùng trước thời điểm cho phép |
| 6 | `iss` đúng auth server của mình | Token từ một realm/hệ thống khác được chấp nhận |
| 7 | `aud` chứa **API của mình** (`tickethub-api`) | Token phát cho **ứng dụng khác** được dùng để gọi TicketHub |
| 8 | Loại token đúng (access token, không phải ID token) | Dùng nhầm ID token để gọi API (mục 9) |

Kiểm tra số 7 hay bị quên nhất. Ví dụ: Keycloak của công ty phát token cho cả TicketHub lẫn một app nội bộ "Quản lý kho". Một nhân viên kho có token hợp lệ của **cùng** Keycloak. Nếu TicketHub không kiểm tra `aud`, token đó gọi được TicketHub API.

### 5.4. Các tấn công vào JWT

**Tấn công 1: `alg: none`.** Bạn đã làm trong lab. Thư viện tin header, header nói "không có chữ ký", thư viện bỏ qua bước kiểm tra. Chặn bằng kiểm tra số 2.

**Tấn công 2: nhầm thuật toán (algorithm confusion), RS256 → HS256.** Tinh vi hơn:

```
Bước 1. API dùng RS256. Khóa CÔNG KHAI của Keycloak ai cũng tải được từ JWKS.
Bước 2. Kẻ tấn công tạo token với header {"alg":"HS256"}, payload {"sub":"admin",...},
        và ký bằng HMAC, dùng chính KHÓA CÔNG KHAI (dạng byte) làm secret.
Bước 3. Thư viện viết kém: "header nói HS256 → kiểm tra HMAC với 'khóa' đang có".
        "Khóa" đang có là khóa công khai → HMAC khớp → token giả được chấp nhận.
```

Gốc rễ vẫn là: **để token tự quyết định cách kiểm tra nó**. Sửa: server cố định thuật toán theo cấu hình, mỗi khóa gắn với đúng một thuật toán.

**Tấn công 3: secret yếu.** Bạn đã dò secret `secret` bằng từ điển trong lab. Với HS256, chỉ cần một token hợp lệ là kẻ tấn công dò offline thoải mái, không chạm vào server. Secret HMAC phải là byte ngẫu nhiên ít nhất 256 bit (32 byte), không phải một từ.

**Tấn công 4: header trỏ tới khóa do kẻ tấn công cung cấp.** Header JWT có thể chứa `jku` (URL tới JWKS) hoặc `jwk` (khóa nhúng thẳng). Thư viện nào tải khóa theo `jku` trong token thì kẻ tấn công chỉ cần trỏ tới JWKS của họ. Sửa: chỉ dùng JWKS URL **cấu hình sẵn** phía server.

### 5.5. Điểm yếu cố hữu: khó thu hồi

Vé xem phim đã phát thì **rạp không lấy lại được**. Ai cầm vé là vào được tới giờ hết hạn. Tương tự, JWT hợp lệ tới `exp` dù:

- khách đã bấm đăng xuất,
- admin vừa khóa tài khoản vì gian lận,
- token vừa bị đánh cắp.

Các cách xử lý, từ đơn giản tới phức tạp:

| Cách | Hiệu lực | Giá |
|---|---|---|
| **Access token ngắn** (5–15 phút) + refresh token thu hồi được (mục 7) | Tối đa vài phút | Phải có luồng refresh |
| Danh sách đen theo `jti` (ID của token) trong Redis | Ngay lập tức | Mỗi request tra Redis: mất tính "không trạng thái" |
| So `iat` với `revokedBefore` của user (ví dụ thời điểm đổi mật khẩu) | Ngay lập tức, cho cả loạt token | Mỗi request tra một giá trị theo user (cache được) |

Không có cách nào vừa "không trạng thái" vừa "thu hồi tức thì". Đó là **đánh đổi cốt lõi**.

### 5.6. Lưu token ở đâu trên trình duyệt?

| Nơi lưu | XSS đọc được? | CSRF? | Ghi chú |
|---|---|---|---|
| `localStorage` | **Có** | Không (phải tự gắn header) | Một lỗ XSS là mất token |
| Biến trong bộ nhớ JS | Khó hơn nhưng vẫn có thể (script độc chạy trong cùng trang) | Không | Mất khi tải lại trang |
| Cookie `HttpOnly` | Không | **Có**, cần SameSite/CSRF token | |
| **BFF** (Backend for Frontend): token nằm ở server, trình duyệt chỉ có cookie session | Không | Cần SameSite/CSRF token | Mô hình khuyến nghị cho ứng dụng web chạy trong trình duyệt |

Để ý: BFF đưa ta **quay về session** ở phía trình duyệt. JWT vẫn được dùng, nhưng ở chặng **BFF → API**, nơi không có trình duyệt và không có XSS.

---

## 6. Session hay JWT?

### 6.1. Bảng so sánh

| Tiêu chí | Session (server lưu) | JWT (tự chứa) |
|---|---|---|
| Thu hồi | **Tức thì** (xóa khỏi kho) | Khó; chờ `exp` hoặc thêm trạng thái |
| Mỗi request tốn | Một lần tra kho (Redis) | Kiểm tra chữ ký (CPU), không gọi mạng |
| Kích thước gửi đi | ~ 30–40 byte | Vài trăm byte tới vài KB (nhiều claim) |
| Nhiều service cùng xác minh | Mọi service phải tra chung kho | Mỗi service tự kiểm bằng khóa công khai |
| Bên thứ ba, mobile, service khác gọi API | Kém tự nhiên (cookie gắn với trình duyệt, domain) | Tự nhiên (`Authorization: Bearer`) |
| Rủi ro chính trên trình duyệt | CSRF (cookie tự gửi) | XSS nếu lưu ở chỗ JS đọc được |
| Đọc được nội dung? | Không (chỉ là số ngẫu nhiên) | **Có** (payload chỉ là base64url) |

### 6.2. Một hiểu lầm phổ biến

"JWT không trạng thái nên scale tốt hơn session." Một phần đúng, nhưng thường bị thổi phồng. Tra Redis cỡ dưới 1 ms, và một cụm Redis chịu được rất nhiều lượt đọc mỗi giây. Với 1.000 request/giây lúc mở bán Rock Night, kho session **không phải** điểm nghẽn. Lý do thật để dùng JWT là **kiến trúc**: auth server tách riêng (Keycloak), nhiều API cùng xác minh, client không phải trình duyệt.

### 6.3. TicketHub chọn gì cho từng client?

| Client | Chặng | Credential | Lý do |
|---|---|---|---|
| Web (trình duyệt) | Trình duyệt → BFF | **Cookie session** `HttpOnly; Secure; SameSite` | Không để token trong JS |
| Web (BFF) | BFF → API | **JWT** access token từ Keycloak | API là resource server, kiểm chữ ký |
| CLI của TicketHub | CLI → API | JWT lấy qua **Device Authorization Grant** (mục 8.6) | CLI không có trình duyệt nhúng |
| Payment service (M8) | Service → service | JWT qua **Client Credentials** | Không có người dùng |

> 💬 **Nói thật:** với một web app và một backend, **session thuần** là lựa chọn đơn giản và đúng. TicketHub dùng Keycloak + JWT ở M7 vì Roadmap muốn bạn luyện OAuth2/OIDC, và vì M8 sẽ tách Payment thành service riêng. Ghi rõ lý do đó trong ADR, đừng viết "JWT vì hiện đại".

---

## 7. Refresh token: đi sâu hơn bài lab

### 7.1. Vì sao cần hai loại token?

Muốn access token ngắn (để thu hồi nhanh), nhưng không muốn khách đăng nhập lại mỗi 10 phút. Giải pháp: hai loại token với hai vai trò.

| | Access token | Refresh token |
|---|---|---|
| Dùng để | Gọi API, mỗi request | Xin access token mới, mỗi vài phút |
| Gửi tới | Mọi API | **Chỉ** auth server (endpoint `/token`) |
| Sống | 5–15 phút | Hàng giờ tới hàng ngày |
| Server lưu trạng thái? | Không (JWT) | **Có**, nên thu hồi được |
| Ví dụ đời thường | Vé vào cửa từng buổi | Thẻ thành viên dùng để đổi vé mới |

Chỗ hay: phần lớn traffic (gọi API) không cần trạng thái, còn phần cần kiểm soát (gia hạn) thì ít và đi qua một chỗ.

### 7.2. Xoay vòng và phát hiện dùng lại (bạn đã làm, giờ xem kỹ dòng thời gian)

Mỗi lần dùng refresh token, auth server cấp refresh token **mới** và vô hiệu cái cũ. Tất cả refresh token sinh ra từ một lần đăng nhập thuộc cùng một **họ** (family).

| Thời điểm | Ai | Gửi | Kết quả | Trạng thái họ F1 |
|---|---|---|---|---|
| 20:00 | Khách | Đăng nhập | AT1, RT1 | RT1 hợp lệ |
| 20:10 | Khách | RT1 | AT2, **RT2**; RT1 bị đánh dấu đã dùng | RT2 hợp lệ |
| 20:12 | Kẻ trộm (đã đánh cắp RT1 lúc 20:05) | RT1 | **RT1 đã dùng rồi → phát hiện dùng lại** | **Thu hồi cả họ**: RT2 cũng chết |
| 20:20 | Khách | RT2 | Bị từ chối, phải đăng nhập lại | Họ F1 đã chết |

Bạn không biết ai là khách thật, ai là kẻ trộm. Nhưng **có hai bên đang giữ cùng một họ token** là chắc chắn có chuyện, nên giết cả họ. Khách thật bị đăng nhập lại một lần; kẻ trộm mất quyền truy cập.

### 7.3. Ba chi tiết thực tế

1. **Request song song.** Ứng dụng mở hai tab, cả hai thấy AT hết hạn và gửi cùng RT1 gần như đồng thời. Request thứ hai bị coi là "dùng lại", người dùng bị đăng xuất oan. Cách xử lý: một **khoảng ân hạn** ngắn (vài giây) cho phép dùng lại RT vừa xoay, hoặc client gộp các lần refresh thành một.
2. **Lưu hash của refresh token**, không lưu nguyên văn. Refresh token giống mật khẩu: DB lộ thì kẻ tấn công không dùng được ngay. Vì refresh token là chuỗi ngẫu nhiên dài (không phải mật khẩu do người chọn), dùng SHA-256 là đủ, không cần hàm chậm.
3. **Token gắn với người gửi** (sender-constrained). DPoP (RFC 9449) bắt client chứng minh giữ một khóa riêng ở mỗi request, nên token bị đánh cắp mà không có khóa thì vô dụng. Ở M7 chưa cần, nhưng nên biết là có.

Với Keycloak, bạn **cấu hình** chứ không tự viết những thứ trên: thời gian sống của token, bật thu hồi refresh token sau khi dùng (Revoke Refresh Token) trong phần cài đặt Tokens của realm.

### 7.4. "Đăng xuất mọi thiết bị" sau khi đổi mật khẩu

| | Session | JWT + refresh token |
|---|---|---|
| Bước 1 | Xóa **mọi** session của user khỏi kho | Thu hồi **mọi** họ refresh token của user |
| Bước 2 | Xong, hiệu lực ngay | Access token đang sống vẫn dùng được tới `exp` (tối đa 10 phút ở TicketHub) |
| Muốn tức thì | | Lưu `revokedBefore = now` cho user; API từ chối token có `iat < revokedBefore` |

---

## 8. OAuth 2.0: Authorization Code + PKCE

### 8.1. Bài toán OAuth thật sự giải quyết

OAuth 2.0 **không phải** giao thức đăng nhập. Nó là giao thức **ủy quyền** (delegated authorization): cho phép một ứng dụng truy cập tài nguyên **thay mặt** bạn mà không cần mật khẩu của bạn.

Ví dụ đời thường: **chìa khóa cho người giữ xe** (valet key) của một số ô tô. Nó nổ máy và lái được, nhưng không mở được cốp và hộc đồ. Bạn đưa chìa phụ cho nhân viên giữ xe, **không** đưa chìa chính. Chìa phụ có **phạm vi** (scope) hẹp và thu hồi được.

Ví dụ TicketHub: app "Lịch của tôi" muốn đọc danh sách vé của bạn để tự thêm vào lịch. Không có OAuth, app đó sẽ hỏi email và mật khẩu TicketHub của bạn, nghĩa là nó làm được **mọi thứ**: hủy vé, đổi mật khẩu. Với OAuth, nó chỉ nhận một access token với scope `bookings:read`.

### 8.2. Bốn vai

| Vai | Định nghĩa | Trong TicketHub M7 |
|---|---|---|
| **Resource owner** | Người sở hữu dữ liệu | Khách hàng u77 |
| **Client** | Ứng dụng muốn truy cập thay mặt người dùng | BFF của TicketHub Web, CLI, app "Lịch của tôi" |
| **Authorization server** | Xác thực người dùng, hỏi đồng ý, cấp token | **Keycloak** |
| **Resource server** | Giữ dữ liệu, nhận và kiểm tra access token | **TicketHub API** |

Client chia hai loại: **confidential** (giữ được secret, ví dụ BFF chạy trên server) và **public** (không giữ được secret, ví dụ SPA, app mobile, CLI: ai cũng mở mã ra đọc được).

### 8.3. Luồng Authorization Code + PKCE, sơ đồ

```mermaid
sequenceDiagram
    participant U as Trình duyệt (u77)
    participant B as TicketHub BFF (client)
    participant K as Keycloak (authorization server)
    participant A as TicketHub API (resource server)

    U->>B: 1. Bấm "Đăng nhập"
    Note over B: Sinh state, nonce, code_verifier<br/>Tính code_challenge = BASE64URL(SHA256(verifier))<br/>Lưu cả ba vào session tạm
    B-->>U: 2. 302 Redirect tới Keycloak /auth?...&code_challenge&state&nonce
    U->>K: 3. GET /auth (front channel, qua trình duyệt)
    K-->>U: Trang đăng nhập (+ MFA nếu cấu hình)
    U->>K: 4. Nhập mật khẩu, mã TOTP
    Note over K: Lưu code_challenge gắn với code sắp phát
    K-->>U: 5. 302 Redirect về redirect_uri?code=XYZ&state=...
    U->>B: 6. GET /callback?code=XYZ&state=...
    Note over B: So state với session. Khác → dừng.
    B->>K: 7. POST /token: code=XYZ, code_verifier, client secret (back channel)
    Note over K: Kiểm tra SHA256(verifier) == challenge đã lưu
    K-->>B: 8. access_token, refresh_token, id_token
    Note over B: Xác minh id_token (chữ ký, iss, aud, exp, nonce)<br/>Tạo session, cấp ID mới
    B-->>U: 9. Set-Cookie: SESSION=... (HttpOnly)
    U->>B: 10. POST /holds (cookie)
    B->>A: 11. POST /holds, Authorization: Bearer access_token
    Note over A: Xác minh JWT (mục 5.3), lấy sub = u77
    A-->>B: 201 Created
    B-->>U: 201 Created
```

### 8.4. Từng bước: ai giữ gì

| Sau bước | Trình duyệt biết | BFF biết | Keycloak biết | Ghi chú |
|---|---|---|---|---|
| 1 | | `state`, `nonce`, `code_verifier` | | Ba giá trị ngẫu nhiên, sinh mới mỗi lần đăng nhập |
| 2–3 | URL có `state`, `nonce`, `code_challenge` | | `code_challenge`, `state`, `nonce` | **Không** có verifier trên URL |
| 4–5 | `code`, `state` | | `code` gắn với `code_challenge`, u77 | `code` sống rất ngắn, dùng một lần |
| 6 | | `code` | | BFF so `state` |
| 7–8 | | **token** | đã kiểm tra verifier, đánh dấu `code` đã dùng | Token **không bao giờ** đi qua trình duyệt |
| 9 | Cookie session | Session → token | | |

Request ở bước 2 trông như sau (Keycloak, realm `tickethub`, đã xuống dòng cho dễ đọc):

```
GET http://localhost:8081/realms/tickethub/protocol/openid-connect/auth
    ?response_type=code
    &client_id=tickethub-web
    &redirect_uri=https://tickethub.example/callback
    &scope=openid profile
    &state=Vf3k...ngẫu nhiên
    &nonce=8sQp...ngẫu nhiên
    &code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM
    &code_challenge_method=S256
```

Request ở bước 7 (back channel, server tới server):

```
POST http://localhost:8081/realms/tickethub/protocol/openid-connect/token
Content-Type: application/x-www-form-urlencoded

grant_type=authorization_code
&code=XYZ
&redirect_uri=https://tickethub.example/callback
&client_id=tickethub-web
&client_secret=...
&code_verifier=dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk
```

### 8.5. Vì sao từng mảnh tồn tại?

**Vì sao trả `code` rồi mới đổi lấy token, không trả token luôn?** Bước 5 đi qua **front channel** (URL redirect của trình duyệt): nằm trong lịch sử trình duyệt, log của proxy, header `Referer`, extension trình duyệt. Thứ đi qua đó phải **vô dụng một mình**. `code` sống rất ngắn, chỉ dùng được một lần, và phải kèm `code_verifier` (và client secret nếu là confidential client) mới đổi được. Token thật chỉ đi qua **back channel** (server ↔ server, HTTPS).

**Vì sao cần `state`?** Chống CSRF trên chính luồng đăng nhập. Không có `state`, kẻ tấn công có thể lừa trình duyệt của bạn gọi `/callback?code=<code của kẻ tấn công>`, và bạn bị đăng nhập vào **tài khoản của kẻ tấn công** mà không biết. Sau đó bạn lưu thông tin thanh toán vào tài khoản đó. `state` ngẫu nhiên gắn với session của bạn khiến callback giả bị từ chối ở bước 6.

**Vì sao cần PKCE?** PKCE (Proof Key for Code Exchange, RFC 7636, đọc là "pixy") chống **đánh cắp `code`**. Kịch bản gốc trên mobile: app độc đăng ký cùng custom URL scheme `tickethub://callback`, nhận được `code` thay cho app thật. Với public client không có secret, `code` bị cướp là đổi được token. Với PKCE:

```
Client giữ bí mật:   code_verifier  = chuỗi ngẫu nhiên 43–128 ký tự
Gửi công khai:       code_challenge = BASE64URL(SHA256(code_verifier))
```

Kẻ cướp `code` thấy được `code_challenge` (nó nằm trên URL), nhưng SHA-256 là một chiều, nên không suy ra được `code_verifier`. Không có verifier thì bước 7 thất bại. Ví dụ đời thường: bạn gửi **ổ khóa đã khóa** (challenge) đi trước, giữ **chìa** (verifier) bên mình; ai chặn được ổ khóa cũng không mở được.

Ngày nay PKCE được khuyến nghị cho **mọi** client, kể cả confidential client (RFC 9700, *OAuth 2.0 Security Best Current Practice*, 2025), vì nó còn chống một số tấn công tiêm `code` mà secret không chặn được.

**Vì sao cần `nonce`?** Là của OIDC (mục 9): gắn `id_token` với đúng lần đăng nhập này, chống phát lại một `id_token` cũ.

**Vì sao `redirect_uri` phải đăng ký chính xác?** Nếu Keycloak cho phép redirect tới URL tùy ý (hoặc wildcard lỏng lẻo), kẻ tấn công đổi `redirect_uri` thành `https://evil.example/` và nhận `code` trực tiếp. Đăng ký **chính xác từng URL**, không dùng wildcard ở production.

### 8.6. Các luồng khác: dùng gì, bỏ gì

| Luồng (grant) | Dùng khi | Trạng thái |
|---|---|---|
| **Authorization Code + PKCE** | Có người dùng, có trình duyệt | **Chuẩn** cho web, SPA, mobile |
| **Client Credentials** | Service gọi service, không có người dùng | Dùng cho Payment service ở M8 |
| **Device Authorization Grant** (RFC 8628) | Thiết bị không có trình duyệt tiện dụng: TV, **CLI** | Hợp với CLI TicketHub |
| **Refresh Token** | Gia hạn access token | Dùng kèm các luồng trên |
| Implicit | (Cũ) SPA nhận token thẳng trên URL | **Không dùng nữa**: token lộ ở front channel |
| Resource Owner Password Credentials | (Cũ) client nhận thẳng mật khẩu người dùng | **Không dùng nữa**: phá đúng mục đích của OAuth |

Device grant cho CLI, từng bước:

```
$ tickethub login
1. CLI → Keycloak: xin mã thiết bị → nhận device_code (bí mật), user_code = "WDJB-MJHT",
   verification_uri = https://auth.tickethub.example/realms/tickethub/device
2. CLI in ra: "Mở trình duyệt tới <verification_uri> và nhập mã WDJB-MJHT"
3. Người dùng đăng nhập (có MFA) trên trình duyệt ở điện thoại hoặc máy tính, nhập mã.
4. Trong lúc đó CLI hỏi lại /token định kỳ với device_code:
     "authorization_pending" ... "authorization_pending" ... → access_token + refresh_token
5. CLI lưu refresh token vào kho bí mật của hệ điều hành (không lưu file văn bản thường).
```

> ✅ **Tự kiểm tra 8:** Một SPA (React) chạy hoàn toàn trên trình duyệt, không có BFF. Nó có giữ được `client_secret` không? Nó nên dùng luồng nào?
> <details><summary>Đáp án</summary>Không. Mọi thứ trong SPA đều tải về trình duyệt, ai cũng đọc được. Nó là <b>public client</b>: dùng Authorization Code + PKCE, không có secret, và PKCE là thứ bảo vệ chính. Nhưng token sẽ nằm trong JS (XSS đọc được), nên hướng dẫn hiện nay ưu tiên thêm BFF để token ở server.</details>

---

## 9. OpenID Connect: lớp đăng nhập trên OAuth

### 9.1. OAuth không nói bạn là ai

Access token của OAuth trả lời "**client này được làm gì**", và được viết cho **resource server** đọc. Nó không được thiết kế để nói cho **client** biết "người vừa đăng nhập là ai". Trước khi có OIDC, mỗi nhà cung cấp tự chế cách riêng, nhiều cách sai (dùng access token làm bằng chứng đăng nhập, dễ bị dùng lại giữa các app).

**OpenID Connect** (OIDC) thêm vào OAuth 2.0:

| Thêm | Là gì |
|---|---|
| Scope `openid` | Bật chế độ OIDC |
| **ID token** | Một JWT viết **cho client**, nói "người dùng `sub` vừa xác thực lúc `auth_time`" |
| UserInfo endpoint | Lấy thêm thông tin hồ sơ bằng access token |
| Discovery | `/.well-known/openid-configuration`: mọi endpoint, JWKS, thuật toán hỗ trợ ở một chỗ |

### 9.2. ID token và access token: đừng dùng lẫn

| | ID token | Access token |
|---|---|---|
| Đọc bởi | **Client** (BFF) | **Resource server** (API) |
| `aud` | `client_id` của client (`tickethub-web`) | API (`tickethub-api`) |
| Trả lời | "Ai vừa đăng nhập, lúc nào, bằng cách nào" | "Được phép gọi API nào, với scope gì" |
| Gửi tới API? | **Không** | Có |

Ví dụ đời thường: ID token là **thẻ căn cước** bạn trình ở quầy lễ tân (client) để chứng minh bạn là ai. Access token là **thẻ ra vào phòng họp** lễ tân phát cho bạn để mở cửa phòng (API). Bạn không quẹt thẻ căn cước vào khóa cửa.

### 9.3. Client xác minh ID token thế nào (bước 8 ở sơ đồ)

1. Chữ ký đúng theo JWKS của Keycloak, thuật toán nằm trong danh sách cho phép.
2. `iss` = `http://localhost:8081/realms/tickethub` (đúng issuer đã cấu hình).
3. `aud` chứa `tickethub-web`.
4. `exp` chưa qua.
5. `nonce` = giá trị đã lưu trong session ở bước 1.

Ví dụ payload ID token (rút gọn):

```json
{
  "iss": "http://localhost:8081/realms/tickethub",
  "sub": "3f1c9a52-7d2e-4b8e-9a61-0c5e8f2b7d41",
  "aud": "tickethub-web",
  "exp": 1803902400,
  "iat": 1803902100,
  "auth_time": 1803902090,
  "nonce": "8sQp...",
  "acr": "1",
  "preferred_username": "u77"
}
```

Để ý `sub` của Keycloak là một UUID. Đó là **khóa ổn định** để liên kết với `CustomerId` trong TicketHub, không phải email (email có thể đổi).

---

## 10. MFA: TOTP và passkey

### 10.1. Vì sao cần

Mật khẩu bị lộ (credential stuffing, phishing, keylogger) là chuyện thường. Organizer của TicketHub có quyền sửa giá vé, xem doanh thu, đổi tài khoản nhận tiền. Một tài khoản organizer bị chiếm là mất tiền thật. Ở M7, bắt buộc MFA cho `ORGANIZER` và `ADMIN`.

### 10.2. TOTP: bên trong app "Authenticator"

**TOTP** (Time-based One-Time Password, RFC 6238) là mã 6 số đổi mỗi 30 giây. Khi bật MFA, server và điện thoại **chia sẻ một secret** (qua mã QR). Sau đó cả hai **tự tính** cùng một mã từ secret và đồng hồ, không cần liên lạc với nhau.

Từng bước (đã chạy thử với JDK 21, khớp vector kiểm thử của RFC 6238):

```java
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class Totp {

  /** RFC 6238 với HMAC-SHA1, bước 30 giây. */
  static String totp(byte[] secret, long unixSeconds, int digits) throws Exception {
    long counter = unixSeconds / 30;                              // bước 1: số khoảng 30 giây
    byte[] msg = ByteBuffer.allocate(8).putLong(counter).array(); // 8 byte big-endian
    Mac mac = Mac.getInstance("HmacSHA1");
    mac.init(new SecretKeySpec(secret, "HmacSHA1"));
    byte[] h = mac.doFinal(msg);                                  // bước 2: 20 byte HMAC
    int offset = h[h.length - 1] & 0x0f;                          // bước 3: cắt động
    int binary = ((h[offset] & 0x7f) << 24)
        | ((h[offset + 1] & 0xff) << 16)
        | ((h[offset + 2] & 0xff) << 8)
        | (h[offset + 3] & 0xff);
    int otp = binary % (int) Math.pow(10, digits);                // bước 4: lấy các chữ số cuối
    return String.format("%0" + digits + "d", otp);
  }

  public static void main(String[] args) throws Exception {
    byte[] secret = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    System.out.println(totp(secret, 59, 8));          // 94287082
    System.out.println(totp(secret, 59, 6));          // 287082
    System.out.println(totp(secret, 1111111109, 8));  // 07081804
  }
}
```

Giải thích từng bước:

| Bước | Làm gì | Với T = 59 giây |
|---|---|---|
| 1 | Đếm số khoảng 30 giây từ 1970 | 59 / 30 = **1** |
| 2 | HMAC-SHA1(secret, counter) | 20 byte |
| 3 | **Cắt động** (dynamic truncation): 4 bit cuối của HMAC cho biết lấy 4 byte bắt đầu từ đâu; bỏ bit dấu | một số 31 bit |
| 4 | Lấy phần dư cho 10⁶ (6 chữ số) | **287082** |

Vì sao TOTP vẫn là **HMAC** bạn đã học với JWT? Vì nó cùng một ý: chỉ ai có secret mới tính ra đúng kết quả. Khác ở chỗ "dữ liệu được ký" là **thời gian**, nên kết quả tự đổi mỗi 30 giây.

Chi tiết khi kiểm tra ở server:
- Chấp nhận lệch **±1 bước** (30 giây) vì đồng hồ điện thoại không chính xác tuyệt đối.
- Lưu **counter cuối đã dùng** để mã vừa dùng không dùng lại được trong cùng 30 giây.
- Rate limit việc nhập mã: chỉ có 10⁶ khả năng, không giới hạn thì dò được.
- Secret TOTP phải **mã hóa** khi lưu (không hash được, vì server cần secret gốc để tính) ([G8.04](04-ma-hoa-secret.md)).

### 10.3. Điểm yếu của mọi loại mã: phishing

```
Bước 1. Organizer nhận email giả, bấm vào tickethub-login.example (giống hệt trang thật).
Bước 2. Nhập mật khẩu → trang giả chuyển ngay mật khẩu tới Keycloak thật.
Bước 3. Keycloak thật hỏi TOTP → trang giả hỏi organizer → organizer nhập 287082.
Bước 4. Trang giả chuyển 287082 tới Keycloak thật trong vòng 30 giây → đăng nhập thành công.
```

TOTP và SMS OTP đều thua kiểu tấn công chuyển tiếp thời gian thực này, vì **mã không biết nó đang được gõ vào trang nào**. SMS còn yếu thêm vì bị chiếm qua đổi SIM (SIM swap).

### 10.4. Passkey / WebAuthn: chống phishing theo cấu trúc

**WebAuthn** (chuẩn W3C, cùng FIDO2) và **passkey** dùng chữ ký bất đối xứng, như RS256 ở mục 5.2:

```
Đăng ký:  thiết bị sinh cặp khóa RIÊNG cho tickethub.example.
          Khóa công khai gửi lên server. Khóa riêng không bao giờ rời thiết bị.

Đăng nhập:
  1. Server gửi một challenge ngẫu nhiên.
  2. TRÌNH DUYỆT (không phải trang web) ghi lại origin thật đang mở: https://tickethub.example
  3. Thiết bị chỉ dùng khóa đã đăng ký cho đúng site đó, ký (challenge + origin + ...).
  4. Server kiểm chữ ký bằng khóa công khai, và kiểm origin = tickethub.example.
```

Trên trang giả `tickethub-login.example`: trình duyệt ghi origin là `tickethub-login.example`, thiết bị **không có khóa** nào cho site đó, và kể cả có chữ ký thì server thật cũng thấy origin sai. Người dùng **không thể** bị lừa đưa thứ dùng được cho kẻ tấn công. Đây là khác biệt về chất so với "mã 6 số".

| Phương thức | Chống mật khẩu lộ | Chống phishing chuyển tiếp | Ghi chú |
|---|---|---|---|
| SMS OTP | Có | Không | SIM swap; NIST xếp vào loại hạn chế |
| TOTP | Có | Không | Không cần mạng, phổ biến |
| Push "Có phải bạn không?" | Có | Không hoàn toàn | Bị "dội" thông báo tới khi bấm nhầm |
| **Passkey / khóa bảo mật** | Có | **Có** | Gắn với origin |

### 10.5. Khôi phục: cửa sau hay bị quên

MFA mạnh tới đâu cũng vô dụng nếu "mất điện thoại" được giải quyết bằng "trả lời câu hỏi bí mật" hay "gọi hỗ trợ đọc ngày sinh". Cấp **mã khôi phục** dùng một lần lúc bật MFA (lưu dạng hash, như mật khẩu), và coi luồng khôi phục là một luồng đăng nhập cần bảo vệ ngang hàng.

**Step-up authentication**: không bắt MFA cho mọi thứ, mà yêu cầu xác thực mạnh **lại** khi làm việc nhạy cảm (organizer đổi tài khoản nhận tiền). OIDC hỗ trợ việc này qua tham số `acr_values` và `max_age` khi chuyển hướng đăng nhập, và claim `acr`, `auth_time` trong ID token.

---

## 11. Bên trong Spring Security: một request có Bearer token đi qua những gì

### 11.1. Chuỗi filter

Spring Security là một chuỗi **filter** của Servlet chạy **trước** controller. Với resource server dùng JWT, một request đi như sau:

```
Request: GET /bookings/B-123   Authorization: Bearer eyJ...
   │
   ▼
SecurityFilterChain
   │
   ├─ ... (header an toàn, CORS, ...)
   │
   ├─ BearerTokenAuthenticationFilter
   │     ├─ tách "eyJ..." khỏi header Authorization
   │     ├─ JwtAuthenticationProvider → JwtDecoder (Nimbus):
   │     │     ├─ chọn khóa theo kid từ JWKS (có cache, tải lại khi gặp kid lạ)
   │     │     ├─ kiểm chữ ký, thuật toán
   │     │     └─ chạy các validator: exp/nbf, iss, (aud nếu bạn thêm)
   │     ├─ JwtAuthenticationConverter: claim → GrantedAuthority (quyền)
   │     └─ lưu JwtAuthenticationToken vào SecurityContextHolder (theo thread)
   │       (lỗi ở bất kỳ bước nào → 401, WWW-Authenticate: Bearer error="invalid_token")
   │
   ├─ AuthorizationFilter: luật URL (authorizeHttpRequests) → không đạt thì 403
   │
   ▼
DispatcherServlet → Controller → Use case
```

Hai hệ quả thực tế:

- **`SecurityContextHolder` mặc định gắn với thread.** Nếu bạn chuyển việc sang một thread khác (`CompletableFuture.supplyAsync`, `@Async`) mà không truyền ngữ cảnh, code ở thread đó **không thấy** người dùng hiện tại. Đây là một nguồn bug phân quyền.
- Mọi lỗi xác thực bị chặn ở filter, **trước** controller. Controller của bạn không bao giờ thấy một request có token sai.

### 11.2. Cấu hình resource server

Trích đoạn minh họa cho Spring Boot 3 / Spring Security 6. **Chưa được chạy trong repo này** (TicketHub hiện ở M0, chưa có Spring). Đối chiếu với tài liệu Spring Security phiên bản bạn dùng khi làm M7.

```java
@Configuration
@EnableWebSecurity
class SecurityConfig {

  @Bean
  SecurityFilterChain api(HttpSecurity http) throws Exception {
    http
        .csrf(csrf -> csrf.disable())   // API chỉ nhận Bearer token, không dựa vào cookie
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a -> a
            .requestMatchers(HttpMethod.GET, "/events/**").permitAll()
            .requestMatchers("/actuator/health").permitAll()
            .anyRequest().authenticated())                 // mặc định: phải đăng nhập
        .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakRoles())));
    return http.build();
  }

  /** Thêm kiểm tra aud: mặc định Spring kiểm exp/nbf và iss, KHÔNG tự kiểm aud cho bạn. */
  @Bean
  JwtDecoder jwtDecoder(@Value("${tickethub.auth.issuer}") String issuer) {
    NimbusJwtDecoder decoder = JwtDecoders.fromIssuerLocation(issuer);
    OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(
        JwtClaimNames.AUD, aud -> aud != null && aud.contains("tickethub-api"));
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
        JwtValidators.createDefaultWithIssuer(issuer), audience));
    return decoder;
  }

  /** Keycloak để role trong claim lồng nhau realm_access.roles; Spring mặc định chỉ đọc scope. */
  Converter<Jwt, AbstractAuthenticationToken> keycloakRoles() {
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(jwt -> {
      Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
      Object roles = realmAccess == null ? null : realmAccess.get("roles");
      if (!(roles instanceof Collection<?> list)) {
        return List.of();
      }
      return list.stream()
          .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r))
          .toList();
    });
    return converter;
  }
}
```

Ba điểm đáng chú ý:

1. **`fromIssuerLocation`** đọc tài liệu discovery của Keycloak để biết JWKS URL. Lúc khởi động app phải gọi được Keycloak.
2. **Mặc định Spring không kiểm `aud`**, nên ta thêm validator. Phía Keycloak cũng phải cấu hình một **Audience mapper** để token có `aud: tickethub-api` (mặc định access token của Keycloak không chứa API của bạn trong `aud`).
3. **Quyền mặc định** Spring lấy từ claim `scope`/`scp` với tiền tố `SCOPE_` (ví dụ `SCOPE_bookings:read`). Role của Keycloak nằm ở `realm_access.roles`, nên cần converter riêng để ra `ROLE_CUSTOMER`, `ROLE_ORGANIZER`. Phần dùng các quyền này ở [G8.03](03-authorization.md).

### 11.3. Lấy người dùng hiện tại trong controller

```java
// Trích đoạn minh họa
@GetMapping("/bookings/{id}")
BookingResponse get(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
  CustomerId caller = customers.bySubject(jwt.getSubject());   // sub (UUID Keycloak) → CustomerId
  return BookingResponse.from(viewBooking.handle(caller, new BookingId(id)));
}
```

Controller chuyển `Jwt` (kiểu của Spring) thành `CustomerId` (kiểu của domain) **trước** khi gọi use case. Use case và domain không biết tới JWT hay Spring: đúng quy tắc trong `package-info.java` của `io.tickethub.domain` ("không dùng framework").

---

## 12. Luyện tập

Viết file nháp **ngoài repo**, chạy bằng `java TenFile.java`.

### Bài 1: Đọc một JWT bằng tay

Không dùng thư viện, không dùng jwt.io. Viết `DecodeJwt.java` tách token ở mục 5.1 theo dấu chấm và decode phần giữa bằng `Base64.getUrlDecoder()`.

Kết quả mong đợi:

```
{"sub":"u77","roles":["CUSTOMER"],"exp":1803902400}
```

Câu hỏi: bạn có cần khóa để đọc không? Điều này cấm bạn đưa gì vào payload?

<details>
<summary>Đáp án</summary>

Không cần khóa: payload chỉ là base64url. Vì vậy **không** đưa vào JWT: email, số điện thoại, địa chỉ, bất cứ dữ liệu cá nhân hay bí mật nào. Chỉ đưa `sub` và thông tin quyền. Nếu thật sự cần nội dung bí mật trong token, có JWE (JWT mã hóa), nhưng thường dấu hiệu là thiết kế đang sai chỗ.

Gợi ý code: `token.split(Pattern.quote("."))` rồi `new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)`.

</details>

### Bài 2: Tự tính PKCE

Viết `Pkce.java` với hai hàm:
- `newVerifier()`: 32 byte từ `SecureRandom`, mã hóa base64url không padding.
- `challengeS256(String verifier)`: `BASE64URL(SHA-256(ASCII(verifier)))`.

Kết quả mong đợi:
- `challengeS256("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")` → `E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM` (vector kiểm thử trong phụ lục của RFC 7636).
- `newVerifier().length()` → `43`, và challenge của nó cũng dài `43` ký tự.

<details>
<summary>🔑 Lời giải (đã chạy thử)</summary>

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

public class Pkce {

  static String newVerifier() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  static String challengeS256(String verifier) throws Exception {
    byte[] hash = MessageDigest.getInstance("SHA-256")
        .digest(verifier.getBytes(StandardCharsets.US_ASCII));
    return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
  }

  public static void main(String[] args) throws Exception {
    System.out.println(challengeS256("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));
    String v = newVerifier();
    System.out.println(v.length() + " " + challengeS256(v).length());
  }
}
```

Vì sao 43? 32 byte = 256 bit; base64 mã hóa mỗi 6 bit thành 1 ký tự, 256 / 6 ≈ 42,7, làm tròn lên 43 khi bỏ padding. SHA-256 cũng ra 32 byte, nên challenge cũng 43 ký tự.

</details>

### Bài 3: Tự tính TOTP

Chép `Totp` ở mục 10.2, rồi tự kiểm tra:

| Secret (ASCII) | T (giây) | Số chữ số | Kết quả mong đợi |
|---|---|---|---|
| `12345678901234567890` | 59 | 8 | `94287082` |
| `12345678901234567890` | 59 | 6 | `287082` |
| `12345678901234567890` | 1111111109 | 8 | `07081804` |
| `12345678901234567890` | 60 | 6 | Khác `287082` (vì 60/30 = 2, đã sang khoảng mới) |

Câu hỏi: viết hàm `boolean verify(byte[] secret, String code, long now)` chấp nhận lệch ±1 bước. Vì sao cần, và vì sao không nên cho ±10 bước?

<details>
<summary>Đáp án</summary>

```java
static boolean verify(byte[] secret, String code, long now) throws Exception {
  for (int step = -1; step <= 1; step++) {
    String expected = totp(secret, now + step * 30L, code.length());
    if (MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.US_ASCII), code.getBytes(StandardCharsets.US_ASCII))) {
      return true;
    }
  }
  return false;
}
```

±1 bước bù lệch đồng hồ và thời gian người dùng gõ mã. ±10 bước nghĩa là 21 mã cùng hợp lệ, mỗi lần đoán có xác suất trúng 21/10⁶ thay vì 3/10⁶, và mã bị lộ dùng được tới 5 phút. Bản thật còn phải lưu counter cuối đã dùng để chống dùng lại (cần import `java.security.MessageDigest`).

</details>

### Bài 4: Mô phỏng xoay vòng refresh token trên giấy

Kẻ trộm đánh cắp RT2 lúc 20:15. Điền bảng (khách refresh mỗi 10 phút, bắt đầu đăng nhập lúc 20:00):

| Thời điểm | Ai | Gửi | Kết quả | RT hợp lệ sau đó |
|---|---|---|---|---|
| 20:00 | Khách | Đăng nhập | ? | ? |
| 20:10 | Khách | RT1 | ? | ? |
| 20:16 | Kẻ trộm | RT2 | ? | ? |
| 20:20 | Khách | RT2 | ? | ? |

<details>
<summary>Đáp án</summary>

| Thời điểm | Ai | Gửi | Kết quả | RT hợp lệ sau đó |
|---|---|---|---|---|
| 20:00 | Khách | Đăng nhập | AT1, RT1 | RT1 |
| 20:10 | Khách | RT1 | AT2, RT2 | RT2 |
| 20:16 | Kẻ trộm | RT2 | **Thành công**: AT3, RT3 (server chưa biết có trộm) | RT3 (trong tay kẻ trộm) |
| 20:20 | Khách | RT2 | **RT2 đã dùng → dùng lại → thu hồi cả họ** | Không còn RT nào |

Bài học: rotation không ngăn được lần dùng **đầu tiên** của kẻ trộm. Nó **phát hiện** khi bên thứ hai xuất hiện và chặn từ đó. Trong 4 phút giữa 20:16 và 20:20, kẻ trộm có AT3. Đây là lý do access token phải ngắn, và vì sao DPoP (token gắn với khóa của người gửi) là bước tiếp theo.

</details>

### Bài 5: Tìm lỗi trong một luồng đăng nhập tự viết

```java
// Minh họa, không chạy
@PostMapping("/login")
ResponseEntity<?> login(@RequestBody LoginRequest req, HttpSession session) {
  User u = users.findByEmail(req.email());
  if (u == null) {
    return ResponseEntity.status(401).body("Email không tồn tại");
  }
  if (!u.passwordHash().equals(sha256(req.password()))) {
    u.incrementFailures();
    if (u.failures() >= 5) {
      u.lock();
    }
    return ResponseEntity.status(401).body("Sai mật khẩu");
  }
  session.setAttribute("customerId", u.id());
  String token = Jwts.builder().subject(u.id()).claim("email", u.email())
      .expiration(Date.from(Instant.now().plus(Duration.ofDays(30))))
      .signWith(Keys.hmacShaKeyFor("tickethub-secret-key-2027-very-long!!".getBytes()))
      .compact();
  return ResponseEntity.ok(token);
}
```

Tìm ít nhất 7 vấn đề.

<details>
<summary>🔑 Lời giải</summary>

1. Thông báo khác nhau cho "email không tồn tại" và "sai mật khẩu" → lộ tài khoản (mục 3.3).
2. Nhánh email không tồn tại trả về ngay → lộ qua thời gian (mục 3.3).
3. `sha256` không salt, quá nhanh → phải dùng Argon2id/bcrypt (mục 3.1).
4. So sánh hash bằng `equals` → nên dùng `PasswordEncoder.matches` (vừa đúng thuật toán, vừa so sánh an toàn).
5. Khóa cứng sau 5 lần → kẻ tấn công khóa được tài khoản người khác (mục 3.4); không có rate limit theo IP.
6. Không đổi session ID sau đăng nhập → session fixation (mục 4.3).
7. Email nằm trong payload JWT → ai cầm token cũng đọc được (mục 5.1).
8. Access token sống 30 ngày, không có refresh token → không thu hồi được (mục 5.5, 7).
9. Secret HMAC viết cứng trong code, là chữ dễ đoán → lộ qua Git, dò được (mục 5.4; [G8.04](04-ma-hoa-secret.md)).
10. Token không có `iss`, `aud` → không phân biệt được token của hệ thống nào, cho ai.
11. Không log lần đăng nhập thất bại ([G8.01](01-owasp.md) A09).
12. Tự viết cả luồng thay vì dùng nhà cung cấp danh tính: mọi lỗi trên đều là lý do ở M7 dùng Keycloak.

</details>

---

## 13. Áp dụng vào TicketHub: M7

Theo [Roadmap](../../SWE-Roadmap.md), M7 là "JWT/OAuth2, RBAC, rate limit, webhook thanh toán có chữ ký". Phần này là các quyết định thiết kế. Code hoàn chỉnh bạn tự viết.

### 13.1. Quyết định 1: tự xây hay dùng nhà cung cấp danh tính?

| Phương án | Ưu | Nhược |
|---|---|---|
| Tự xây (Spring Security + bảng users) | Toàn quyền, ít thành phần | Bạn phải tự làm đúng **mọi thứ** ở mục 3, 4, 7, 10; Bài 5 cho thấy dễ sai thế nào |
| **Keycloak** tự host (trong Docker Compose) | Miễn phí, OIDC đầy đủ, MFA, xoay khóa, device grant có sẵn; học được chuẩn thật | Thêm một hệ thống phải vận hành, cấu hình nhiều |
| Dịch vụ quản lý (Auth0, Cognito...) | Không phải vận hành | Tốn tiền, phụ thuộc nhà cung cấp |

Đề xuất: **Keycloak**. Ghi vào ADR (gợi ý tên: "Xác thực bằng OIDC với Keycloak; API là resource server") ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)).

### 13.2. Quyết định 2: thông số token

| Thông số | Giá trị đề xuất | Lý do |
|---|---|---|
| Access token | 10 phút | Giới hạn thời gian lạm dụng nếu bị đánh cắp |
| Refresh token | Xoay vòng, thu hồi sau khi dùng | Phát hiện dùng lại (mục 7.2) |
| Phiên đăng nhập tối đa | Vài ngày với khách, ngắn hơn với organizer/admin | Quyền cao hơn, rủi ro cao hơn |
| Thuật toán ký | RS256 (hoặc ES256) | API chỉ cần khóa công khai |
| `aud` | `tickethub-api` (Audience mapper) | Kiểm tra số 7, mục 5.3 |
| MFA | Bắt buộc cho `ORGANIZER`, `ADMIN`; tùy chọn cho `CUSTOMER` | Mục 10.1 |

### 13.3. Quyết định 3: liên kết `sub` với `CustomerId`

Glossary định nghĩa khách hàng là `CustomerId` ([glossary](../../glossary.md)). Keycloak có `sub` là UUID riêng. Hai lựa chọn:

- **Dùng thẳng `sub` làm `CustomerId`**: đơn giản, nhưng domain phụ thuộc vào định danh của một hệ thống ngoài; đổi nhà cung cấp danh tính là phải đổi dữ liệu.
- **Bảng ánh xạ `sub → CustomerId`** ở tầng infrastructure, tạo bản ghi khách lần đầu đăng nhập: thêm một lần tra (cache được), nhưng domain độc lập.

Chọn cách nào cũng được, nhưng **ghi rõ trong ADR** và chuyển đổi ở **một chỗ duy nhất** (adapter ở mục 11.3).

### 13.4. Quyết định 4: kiểm thử

Dùng `spring-security-test` để giả lập token trong test controller, và một test tích hợp chạy Keycloak thật bằng Testcontainers cho vài ca quan trọng ([G5.03](../gd5-kiem-thu/03-integration-test.md)).

| # | Given | When | Then |
|---|---|---|---|
| 1 | Không có header `Authorization` | `GET /bookings/B-123` | 401 |
| 2 | Token hết hạn 1 phút trước | Gọi API | 401, có `WWW-Authenticate: Bearer` |
| 3 | Token với payload bị sửa (đổi role), chữ ký cũ | Gọi API | 401 |
| 4 | Header `alg: none` | Gọi API | 401 |
| 5 | Token hợp lệ nhưng `aud` = app khác | Gọi API | 401 |
| 6 | Token hợp lệ nhưng `iss` = realm khác | Gọi API | 401 |
| 7 | Token hợp lệ của u77 | `GET /events` | 200 (công khai, không cần token vẫn 200) |
| 8 | Refresh token đã dùng | Dùng lại | Bị từ chối, cả họ bị thu hồi (test tích hợp với Keycloak) |
| 9 | Organizer chưa bật MFA | Đăng nhập | Bị yêu cầu cấu hình TOTP (cấu hình Keycloak "required action") |

### 13.5. Ghi chú cho PR

```markdown
### Xác thực
- API là OAuth2 resource server; JWT do Keycloak ký RS256, JWKS lấy qua issuer discovery.
- Kiểm tra: chữ ký, exp/nbf, iss, aud=tickethub-api. Role từ realm_access.roles → ROLE_*.
- Access token 10 phút; refresh token xoay vòng (Keycloak: Revoke Refresh Token bật).
- MFA bắt buộc cho ORGANIZER, ADMIN.
- Test: AuthenticationTest (ca 1–7), KeycloakIT (ca 8–9, Testcontainers).
- Đã cân nhắc: tự xây (loại: rủi ro cao), session thuần (để dành cho chặng trình duyệt ↔ BFF).
```

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Lưu mật khẩu bằng SHA-256 (có hay không có salt) | Quá nhanh, GPU dò hàng tỉ lần/giây | Argon2id hoặc bcrypt qua `PasswordEncoder` |
| Khóa cứng tài khoản sau N lần sai | Kẻ tấn công khóa được người khác | Làm chậm dần, rate limit theo IP, MFA |
| Tin `alg` trong header JWT | `alg: none`, nhầm thuật toán | Server cố định thuật toán |
| Không kiểm `aud` | Token của app khác dùng được | Validator `aud` + Audience mapper |
| Dùng ID token để gọi API | Sai người nhận (`aud` là client), sai mục đích | Gọi API bằng access token |
| Đưa email, số điện thoại vào JWT | Payload ai cũng đọc được | Chỉ `sub` và quyền |
| Access token sống 30 ngày | Không thu hồi được | 5–15 phút + refresh token |
| Lưu token trong `localStorage` | Một lỗ XSS là mất token | BFF + cookie `HttpOnly` |
| `redirect_uri` dùng wildcard | `code` bị chuyển tới domain lạ | Đăng ký chính xác từng URL |
| Bỏ `state` hoặc PKCE "vì có client secret" | CSRF đăng nhập, tiêm code | Luôn dùng cả hai |
| Không đổi session ID khi đăng nhập | Session fixation | `changeSessionId` (mặc định của Spring Security) |
| Coi SMS OTP là chống phishing | Mã bị chuyển tiếp thời gian thực | Passkey/WebAuthn cho tài khoản quan trọng |
| Chuyển việc sang thread khác rồi đọc `SecurityContextHolder` | Ngữ cảnh gắn với thread gốc | Truyền `CustomerId` tường minh vào use case |

---

## 15. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Session và JWT khác nhau thế nào? Khi nào chọn cái nào?</summary>

Session: server lưu trạng thái, client chỉ giữ một ID ngẫu nhiên; thu hồi tức thì; mỗi request tra kho. JWT: thông tin nằm trong token có chữ ký, server kiểm chữ ký mà không tra kho; khó thu hồi trước `exp`; payload đọc được. Một web app + một backend: session đơn giản và đúng. Nhiều service, auth server tách riêng, client không phải trình duyệt (mobile, CLI, service): JWT từ một auth server. Thực tế hay kết hợp: trình duyệt ↔ BFF dùng session, BFF ↔ API dùng JWT. Lý do chọn JWT là kiến trúc, không phải "scale tốt hơn", vì kho session trên Redis hiếm khi là điểm nghẽn.

</details>

<details>
<summary><b>Q2.</b> Mô tả luồng Authorization Code + PKCE. Vì sao không trả token thẳng trên URL?</summary>

Client sinh `state`, `nonce`, `code_verifier`; chuyển hướng người dùng tới authorization server kèm `code_challenge = BASE64URL(SHA256(verifier))`. Người dùng đăng nhập, server chuyển hướng về `redirect_uri` với `code` và `state`. Client so `state`, rồi qua back channel đổi `code` + `code_verifier` (+ secret nếu có) lấy token. Không trả token trên URL vì front channel lộ qua lịch sử, log, Referer, extension; thứ đi qua đó (`code`) phải ngắn hạn, dùng một lần và vô dụng nếu không có verifier. PKCE chống kẻ cướp `code`: họ chỉ thấy challenge, không suy ra được verifier.

</details>

<details>
<summary><b>Q3.</b> OAuth 2.0 và OpenID Connect khác nhau thế nào?</summary>

OAuth 2.0 là **ủy quyền**: cấp access token cho client để gọi resource server với phạm vi giới hạn; access token viết cho resource server, không nói cho client biết ai đăng nhập. OIDC là lớp **xác thực** trên OAuth: scope `openid`, **ID token** (JWT viết cho client, có `sub`, `aud` = client, `nonce`, `auth_time`), UserInfo, discovery. ID token để client biết ai đăng nhập; access token để gọi API. Không dùng lẫn.

</details>

<details>
<summary><b>Q4.</b> Làm sao thu hồi JWT trước khi hết hạn?</summary>

Bản thân JWT không thu hồi được. Cách chuẩn: access token ngắn (5–15 phút) + refresh token lưu ở server, thu hồi được, xoay vòng có phát hiện dùng lại. Cần tức thì thì thêm trạng thái: danh sách đen theo `jti`, hoặc so `iat` với `revokedBefore` của user (cache được). Đánh đổi: thêm trạng thái là mất một phần lợi ích "không trạng thái". Không có cách nào vừa không trạng thái vừa thu hồi tức thì.

</details>

<details>
<summary><b>Q5.</b> Vì sao passkey chống được phishing mà TOTP thì không?</summary>

Mã TOTP là một chuỗi số không biết nó được gõ vào trang nào; trang giả chuyển tiếp nó tới trang thật trong vòng 30 giây là đăng nhập được. Passkey dùng chữ ký bất đối xứng: khóa riêng gắn với đúng một site (RP ID), trình duyệt (không phải trang web) đưa origin thật vào dữ liệu được ký, và server kiểm origin. Trên trang giả, thiết bị không có khóa cho domain đó, và chữ ký (nếu có) mang origin sai. Người dùng không thể bị lừa đưa ra thứ dùng được.

</details>

<details>
<summary><b>Q6.</b> Tấn công nhầm thuật toán (RS256 → HS256) hoạt động thế nào?</summary>

API dùng RS256, khóa công khai ai cũng tải được. Kẻ tấn công tạo token với `alg: HS256`, ký HMAC bằng chính khóa công khai làm secret. Thư viện kém đọc `alg` từ header và kiểm HMAC bằng "khóa đang có", tức khóa công khai, nên khớp. Gốc rễ: để token tự quyết định cách kiểm tra nó. Phòng: server cố định danh sách thuật toán, mỗi khóa chỉ dùng với một thuật toán, dùng thư viện đã được kiểm chứng.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt

- Đăng nhập một lần, đổi lấy credential không giả được, rẻ để kiểm, có hạn, thu hồi được.
- Mật khẩu: hàm chậm có salt (Argon2id/bcrypt), lưu kèm tên thuật toán để nâng cấp; thông báo lỗi chung, thời gian như nhau; chống dò bằng làm chậm, rate limit, danh sách đã lộ, MFA, không chỉ khóa cứng.
- Session = phiếu gửi đồ (thu hồi tức thì, cần kho chung). JWT = vé có con dấu (kiểm offline, khó thu hồi, payload đọc được).
- Xác minh JWT: thuật toán cố định, chữ ký theo JWKS tin cậy, `exp`, `iss`, **`aud`**, đúng loại token.
- Access token ngắn + refresh token xoay vòng có phát hiện dùng lại; lưu hash của refresh token.
- OAuth2 = ủy quyền; Authorization Code + PKCE cho mọi client có người dùng; `state` chống CSRF đăng nhập, PKCE chống cướp `code`, `redirect_uri` chính xác.
- OIDC thêm ID token cho client; access token cho API.
- TOTP là HMAC trên thời gian; passkey chống phishing nhờ gắn với origin.

### 16.2. Flashcard

| Hỏi | Đáp |
|---|---|
| 401 khác 403? | 401: chưa biết bạn là ai. 403: biết nhưng không cho |
| Vì sao hash mật khẩu phải chậm? | Người thật thử vài lần, kẻ tấn công thử hàng tỉ lần |
| Salt có cần bí mật không? | Không; nó chống bảng tra sẵn và trùng hash |
| `DelegatingPasswordEncoder` giải quyết gì? | Nhiều thuật toán cùng tồn tại, nâng cấp khi đăng nhập |
| Kiểm tra JWT hay bị quên nhất? | `aud` |
| `code_challenge` tính thế nào? | `BASE64URL(SHA256(code_verifier))` |
| `state` chống gì? | CSRF trên luồng đăng nhập |
| ID token gửi cho ai? | Client; không gửi tới API |
| Device grant dùng cho gì? | Thiết bị không có trình duyệt tiện dụng, ví dụ CLI |
| TOTP với T = 59, secret RFC, 6 số? | `287082` |
| Refresh token bị dùng lại thì làm gì? | Thu hồi cả họ |

### 16.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho bạn bè: **"Khi bấm 'Đăng nhập bằng Google' trên một trang web, chuyện gì xảy ra, và vì sao trang web đó không bao giờ thấy mật khẩu Google của bạn?"** Nếu bạn giải thích được vì sao có cả `code` lẫn token, và vì sao có ổ khóa (challenge) với chìa (verifier), bạn đã hiểu bài.

### 16.4. Luyện thêm

- Chạy Keycloak bằng Docker, tạo realm `tickethub`, client `tickethub-web`, rồi tự gửi request bước 2 và bước 7 ở mục 8.4 bằng trình duyệt và `curl` hoặc Postman. Xem token trả về, decode bằng chương trình ở Bài 1.
- PortSwigger Web Security Academy: các chủ đề *Authentication*, *JWT attacks*, *OAuth authentication*.

## Đọc thêm

- OWASP Cheat Sheet Series: *Authentication*, *Password Storage*, *Session Management*, *JSON Web Token for Java*, *Multifactor Authentication*.
- NIST SP 800-63B (Rev. 4): mục về password verifiers và các loại authenticator.
- RFC 6749 (OAuth 2.0), RFC 7636 (PKCE), RFC 8628 (Device Authorization Grant), RFC 9700 (OAuth 2.0 Security Best Current Practice), RFC 7519 (JWT), RFC 8725 (JWT Best Current Practices), RFC 6238 (TOTP), RFC 9449 (DPoP).
- OpenID Connect Core 1.0: mục ID Token và ID Token Validation.
- *OAuth 2 in Action* (Justin Richer, Antonio Sanso): giải thích từng luồng kèm code.
- Tài liệu Spring Security, phần *OAuth2 Resource Server → JWT*.
- Tài liệu Keycloak: *Server Administration Guide* (realm, client, token settings, required actions).
