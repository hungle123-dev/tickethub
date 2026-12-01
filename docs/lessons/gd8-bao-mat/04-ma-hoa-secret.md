# G8.04 — Hash mật khẩu, mã hóa, quản lý secret

> Mức: 🟡 · Đọc trong: 40 phút · Học trước: M7 · Roadmap: GĐ8 "Mã hóa (at rest, in transit), hashing mật khẩu, quản lý secret (Vault)"

## Vì sao cần?

Ba câu hỏi:
1. DB bị lộ (backup bị đánh cắp), mật khẩu khách hàng có bị lộ theo không?
2. Dữ liệu đi qua mạng có bị nghe lén không?
3. Mật khẩu DB production nằm ở đâu, ai đọc được?

Trả lời sai một trong ba là tin trên báo.

## 1. Hash, mã hóa, encoding: ba thứ khác nhau

| | Đảo ngược được? | Cần khóa? | Dùng cho |
|---|---|---|---|
| **Encoding** (Base64, URL encoding) | Có, ai cũng làm được | Không | Định dạng dữ liệu. **Không phải bảo mật** |
| **Hash** (SHA-256, Argon2) | **Không** (một chiều) | Không | Kiểm tra toàn vẹn, lưu mật khẩu |
| **Mã hóa** (AES, RSA) | Có, **nếu có khóa** | Có | Bảo vệ dữ liệu cần đọc lại |

## 2. Lưu mật khẩu

Mật khẩu chỉ cần **kiểm tra**, không cần đọc lại → **hash**. Nhưng không phải hash nào cũng được.

| Cách | Vấn đề |
|---|---|
| Lưu gốc | Lộ DB = lộ mọi mật khẩu |
| MD5/SHA-256 | Quá **nhanh**: GPU thử hàng tỉ mật khẩu/giây; **rainbow table** tra sẵn |
| SHA-256 + salt | Chống rainbow table, nhưng vẫn quá nhanh |
| **Argon2id / bcrypt / scrypt** ✅ | Cố ý **chậm** và tốn bộ nhớ, có **salt** ngẫu nhiên cho mỗi mật khẩu, chỉnh được độ khó |

- **Salt**: chuỗi ngẫu nhiên riêng cho mỗi người dùng, lưu cùng hash → hai người cùng mật khẩu có hash khác nhau.
- **Pepper** (tùy chọn): bí mật chung lưu **ngoài** DB.
- Chỉnh độ khó sao cho mỗi lần hash ~ 100–500ms trên server của bạn.

```java
PasswordEncoder encoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
String stored = encoder.encode(rawPassword);            // $argon2id$v=19$m=16384,t=2,p=1$<salt>$<hash>
boolean ok = encoder.matches(rawPassword, stored);      // so sánh thời gian hằng định
```

Nếu dùng Keycloak ([G8.02](02-authentication.md)), nó lo việc này cho bạn.

## 3. Mã hóa khi truyền (in transit): TLS

- **HTTPS mọi nơi**, kể cả giữa các service nội bộ khi có thể. Chứng chỉ miễn phí, tự gia hạn: Let's Encrypt; trên cloud: chứng chỉ của load balancer.
- TLS 1.2 trở lên (ưu tiên 1.3).
- **HSTS** header: buộc trình duyệt luôn dùng HTTPS.
- Kết nối DB: bật SSL (`sslmode=verify-full` cho PostgreSQL).
- Cách TLS hoạt động (bắt tay, chứng chỉ, khóa phiên): [G0.16](../gd0-nen-tang/16-mang-may-tinh.md).

## 4. Mã hóa khi lưu (at rest)

| Mức | Bảo vệ khỏi | Ví dụ |
|---|---|---|
| Ổ đĩa / dịch vụ (RDS encryption, S3 SSE) | Đánh cắp ổ đĩa, backup | Bật một tùy chọn, gần như miễn phí → **luôn bật** |
| Cột / trường (application-level) | Người có quyền đọc DB (DBA, kẻ có SQL injection) | Mã hóa số CCCD, số tài khoản trước khi lưu |

Mã hóa trường: dùng **AES-GCM** (mã hóa có xác thực) qua thư viện đã kiểm chứng (Google Tink), **không tự viết thuật toán**, không dùng chế độ ECB.

**Envelope encryption**: dữ liệu mã hóa bằng *data key*; data key được mã hóa bằng *master key* nằm trong **KMS** (AWS KMS, Vault Transit), không bao giờ rời khỏi đó. Xoay vòng master key không cần mã hóa lại toàn bộ dữ liệu.

**Tốt nhất là không lưu**: TicketHub **không** lưu số thẻ. Cổng thanh toán giữ thẻ, trả cho bạn một **token**. Dữ liệu không lưu thì không thể bị lộ (và bạn tránh được chuẩn PCI DSS nặng nề).

## 5. Quản lý secret

Secret: mật khẩu DB, API key cổng thanh toán, khóa ký JWT, mật khẩu SMTP.

### Không được
- Commit vào git (kể cả repo riêng tư; lịch sử git giữ mãi mãi).
- Viết cứng trong code hay trong Dockerfile (`ENV`) ([G6.01](../gd6-devops/01-docker.md)).
- Gửi qua chat, email.
- In ra log ([G7.01](../gd7-giam-sat/01-logging.md)).

### Nên
| Môi trường | Cách |
|---|---|
| Máy dev | File `.env` **trong `.gitignore`**; giá trị chỉ dùng cho dev |
| CI | GitHub Actions secrets / environment secrets |
| Production | **Secret manager**: HashiCorp Vault, AWS Secrets Manager, GCP Secret Manager; app đọc lúc khởi động hoặc nhận qua biến môi trường do nền tảng tiêm vào |

Secret manager cho: kiểm soát ai đọc được, **log kiểm toán**, **xoay vòng** (rotation), thậm chí **secret động** (Vault tạo DB user tạm thời cho mỗi lần chạy).

### Đã lỡ commit secret?
1. **Thu hồi / đổi secret ngay** — đây là bước quan trọng nhất. Coi như nó đã bị lộ.
2. Sau đó mới xóa khỏi lịch sử git (git-filter-repo) nếu cần.
3. Bật **secret scanning** (GitHub push protection, gitleaks trong pre-commit) để chặn lần sau.

## 6. Dữ liệu cá nhân

- Thu thập **tối thiểu** (cần ngày sinh để làm gì?).
- Ẩn danh / giả danh hóa dữ liệu khi dùng cho staging, phân tích.
- Chính sách xóa dữ liệu; tuân thủ luật bảo vệ dữ liệu cá nhân (Nghị định 13/2023 ở Việt Nam, GDPR ở EU).

## Trong TicketHub (M7)

- Mật khẩu: Keycloak (Argon2/PBKDF2 theo cấu hình), hoặc Argon2id nếu tự xây.
- TLS ở load balancer; HSTS; kết nối DB có SSL ở production.
- Không lưu số thẻ; chỉ lưu token và 4 số cuối từ cổng thanh toán.
- `.env.example` (không có giá trị thật) commit vào git; `.env` trong `.gitignore`.
- gitleaks trong pre-commit và CI; GitHub secret scanning bật.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| "Mã hóa" mật khẩu bằng Base64 | Base64 là encoding; dùng Argon2id |
| SHA-256 cho mật khẩu | Hash chậm có salt |
| Tự viết thuật toán mã hóa | Thư viện chuẩn (Tink, JCA với AES-GCM) |
| Lỡ commit key → chỉ xóa file | Thu hồi key trước tiên |
| Dữ liệu thật của khách trên staging | Dữ liệu giả hoặc ẩn danh hóa |
| Lưu số thẻ "để tiện" | Token của cổng thanh toán |

## Tóm tắt

- Encoding ≠ hash ≠ mã hóa.
- Mật khẩu: Argon2id/bcrypt có salt, cố ý chậm.
- TLS mọi nơi; mã hóa at rest luôn bật; mã hóa trường cho dữ liệu cực nhạy cảm; envelope encryption với KMS.
- Secret: không trong git/code/log; secret manager ở production; lộ thì thu hồi ngay.
- Không lưu thì không bị lộ.

## Bài tập

1. Vì sao hash nhanh (SHA-256) là **nhược điểm** khi lưu mật khẩu?
2. Bạn phát hiện `PAYMENT_API_KEY=sk_live_…` trong một commit tuần trước. Liệt kê các bước theo thứ tự.
3. Thiết kế cách lưu số điện thoại khách hàng sao cho: nhân viên hỗ trợ tìm được khách theo số điện thoại, nhưng người đọc trộm DB không thấy số điện thoại.

<details>
<summary>Xem đáp án</summary>

1. Kẻ tấn công có hash có thể thử hàng tỉ mật khẩu đoán mỗi giây bằng GPU. Hash chậm (100ms) giảm tốc độ đó hàng triệu lần.
2. (1) Thu hồi key ở trang quản trị cổng thanh toán, tạo key mới. (2) Cập nhật key mới vào secret manager / CI secrets, deploy lại. (3) Kiểm tra log giao dịch của cổng thanh toán trong khoảng thời gian bị lộ. (4) Xóa khỏi lịch sử git nếu cần. (5) Bật secret scanning/push protection; viết postmortem ngắn.
3. Lưu hai cột: `phone_encrypted` (AES-GCM, để hiển thị khi cần) và `phone_hash` = HMAC-SHA256(số điện thoại chuẩn hóa, khóa bí mật trong KMS) để **tìm kiếm** chính xác. Người đọc trộm DB không có khóa nên không giải mã hay dò ngược được HMAC.

</details>

## Đọc thêm

- OWASP Password Storage Cheat Sheet, Cryptographic Storage Cheat Sheet
- developer.hashicorp.com/vault
- *Serious Cryptography* (Aumasson)
