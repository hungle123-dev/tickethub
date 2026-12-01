# G8.02 — Xác thực: session, JWT, OAuth2/OIDC

> Mức: 🟡 · Đọc trong: 45 phút · Học trước: M7 · Roadmap: GĐ8 "Authentication: session, JWT, OAuth2, OIDC"

## Vì sao cần?

HTTP **không có trạng thái**: mỗi request độc lập. Server cần biết "request này của ai?" một cách **đáng tin** (không giả mạo được). Đó là **xác thực (authentication)**: chứng minh bạn là ai. Khác với **phân quyền (authorization)**: bạn được làm gì ([G8.03](03-authorization.md)).

| | Câu hỏi | Lỗi trả về |
|---|---|---|
| Authentication | Bạn là ai? | **401** Unauthorized (tên gây nhầm, thật ra là "chưa xác thực") |
| Authorization | Bạn được làm việc này không? | **403** Forbidden |

## 1. Mật khẩu

- Lưu bằng **hash chậm có salt**: Argon2id hoặc bcrypt ([G8.04](04-ma-hoa-secret.md)). Không bao giờ lưu mật khẩu gốc hay mã hóa hai chiều.
- Chống dò: giới hạn số lần thử, khóa tạm, CAPTCHA sau vài lần sai.
- Thông báo lỗi chung: "email hoặc mật khẩu không đúng" (không tiết lộ email có tồn tại).
- Quy tắc mật khẩu theo NIST: độ dài tối thiểu (≥ 8, khuyến khích dài hơn), kiểm tra với danh sách mật khẩu đã lộ; **không** bắt buộc ký tự đặc biệt rườm rà hay đổi định kỳ vô cớ.
- **MFA** (TOTP, passkey/WebAuthn) cho tài khoản quan trọng (admin, người tổ chức sự kiện).

## 2. Session (phía server)

```
1. POST /login (email, password) → server kiểm tra → tạo session {id: "s8f2…", user: 77} lưu ở server (Redis)
2. Response: Set-Cookie: SESSION=s8f2…; HttpOnly; Secure; SameSite=Lax
3. Request sau: trình duyệt tự gửi cookie → server tra session → biết là user 77
4. Logout: xóa session ở server → có hiệu lực ngay
```
- ✅ Thu hồi ngay lập tức; cookie không chứa thông tin.
- ❌ Server phải lưu trạng thái (dùng Redis chung khi có nhiều instance).
- Thuộc tính cookie: `HttpOnly` (JavaScript không đọc được → chống đánh cắp qua XSS), `Secure` (chỉ HTTPS), `SameSite` (chống **CSRF**).
- Đổi session ID sau khi đăng nhập (chống session fixation).

## 3. Token và JWT

**JWT (JSON Web Token)**: `header.payload.signature`, mã hóa base64url.
```json
// payload (KHÔNG được mã hóa — ai cũng đọc được!)
{ "sub": "77", "roles": ["CUSTOMER"], "iss": "https://auth.tickethub.example",
  "aud": "tickethub-api", "exp": 1764583200, "iat": 1764582300 }
```
- **Chữ ký** đảm bảo payload không bị sửa. Server xác minh chữ ký mà **không cần tra DB** → stateless, hợp với nhiều service.
- Ký bằng **khóa bất đối xứng** (RS256/ES256): auth server giữ khóa riêng, API chỉ cần khóa công khai (lấy qua JWKS).

Phải kiểm tra **đủ**: chữ ký, thuật toán (từ chối `alg: none`), `exp`, `iss`, `aud`. Dùng thư viện đã kiểm chứng (Spring Security Resource Server), không tự viết.

Nhược điểm lớn: **khó thu hồi** (token hợp lệ tới khi hết hạn). Cách xử lý:
- **Access token ngắn hạn** (5–15 phút) + **refresh token** dài hạn, lưu ở server, thu hồi được, **xoay vòng** mỗi lần dùng.
- Không đưa dữ liệu nhạy cảm vào payload.

Lưu token ở đâu (ứng dụng web)? `localStorage` dễ bị XSS đọc; cookie `HttpOnly` an toàn hơn. Mô hình hiện đại hay dùng: **BFF (Backend for Frontend)** giữ token ở server, trình duyệt chỉ có cookie session.

### Session hay JWT?
| Tình huống | Gợi ý |
|---|---|
| Một web app + một backend | **Session** (đơn giản, thu hồi được) |
| Nhiều service, API cho bên thứ ba, mobile | Token (JWT) từ một auth server |

## 4. OAuth 2.0 và OpenID Connect

**OAuth 2.0** là giao thức **ủy quyền**: cho phép ứng dụng A truy cập tài nguyên của bạn ở B **mà không cần mật khẩu B**. **OIDC** xây trên OAuth 2.0, thêm **xác thực**: "Đăng nhập bằng Google" (trả về `id_token` cho biết bạn là ai).

**Authorization Code flow + PKCE** (luồng chuẩn cho web/mobile hiện nay):
```
1. Người dùng bấm "Đăng nhập bằng Google"
2. App chuyển hướng tới Google kèm client_id, redirect_uri, scope, state, code_challenge (PKCE)
3. Người dùng đăng nhập ở Google, đồng ý chia sẻ email
4. Google chuyển hướng về redirect_uri?code=…&state=…
5. App (phía server) đổi code + code_verifier lấy access_token, id_token
6. App xác minh id_token → biết người dùng là ai
```
- `state`: chống CSRF trong luồng đăng nhập. **PKCE**: chống đánh cắp `code`.
- Đừng dùng **Implicit flow** hay **Resource Owner Password flow**: đã lỗi thời.
- **Client Credentials flow**: service gọi service (không có người dùng).

Thực tế: dùng nhà cung cấp danh tính (**Keycloak** tự host, Auth0, Cognito, Google) thay vì tự xây cả hệ thống đăng nhập.

## Trong TicketHub (M7)

- Khách hàng: đăng nhập bằng **Keycloak** (chạy trong Compose) qua OIDC; API là **resource server** xác minh JWT.
- Vai trò `CUSTOMER`, `ORGANIZER`, `ADMIN` trong token ([G8.03](03-authorization.md)).
- Access token 10 phút, refresh token xoay vòng.
- Test: không token → 401; token hết hạn → 401; chữ ký sai → 401; `aud` sai → 401.
- ADR: "Session hay JWT, tự xây hay Keycloak".

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Lưu mật khẩu bằng SHA-256 không salt | Argon2id / bcrypt |
| Tin JWT mà không kiểm tra chữ ký, `exp`, `aud` | Thư viện chuẩn, cấu hình đủ |
| Đưa email, số điện thoại vào JWT | Payload ai cũng đọc được |
| Access token sống 30 ngày | Ngắn hạn + refresh token |
| Tự chế giao thức đăng nhập | OIDC + nhà cung cấp danh tính |
| Lộ email tồn tại qua thông báo lỗi | Thông báo chung |

## Tóm tắt

- Authentication (ai?) ≠ authorization (được làm gì?); 401 ≠ 403.
- Mật khẩu: hash chậm có salt, chống dò, MFA.
- Session: đơn giản, thu hồi ngay; cookie HttpOnly, Secure, SameSite.
- JWT: stateless, ký số, payload không bí mật; ngắn hạn + refresh token.
- OAuth2 = ủy quyền; OIDC = xác thực; Authorization Code + PKCE.

## Bài tập

1. Giải mã (base64url) payload của một JWT bất kỳ trên jwt.io. Bạn đọc được gì? Điều này dạy gì?
2. Người dùng đổi mật khẩu vì nghi bị lộ. Với session và với JWT, làm sao đăng xuất mọi thiết bị khác?
3. Vì sao trả 404 (không phải 403) khi khách truy cập booking của người khác?

<details>
<summary>Xem đáp án</summary>

1. Đọc được toàn bộ payload mà không cần khóa: JWT được **ký**, không được **mã hóa**. Không đưa dữ liệu bí mật vào.
2. Session: xóa mọi session của user ở server (Redis). JWT: thu hồi mọi refresh token của user; access token còn sống tới khi hết hạn (vài phút), hoặc kiểm tra "token phát hành trước thời điểm đổi mật khẩu" (lưu `password_changed_at`, so với `iat`).
3. 403 xác nhận booking tồn tại → kẻ tấn công dò được ID hợp lệ. 404 không tiết lộ gì.

</details>

## Đọc thêm

- OWASP Authentication Cheat Sheet, Session Management Cheat Sheet
- oauth.net/2; *OAuth 2 in Action* (Richer & Sanso)
- NIST SP 800-63B (Digital Identity Guidelines)
