# G6.03 — Môi trường và The Twelve-Factor App

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: M5 · Roadmap: GĐ6 "Môi trường dev/staging/prod, cấu hình, 12-factor app"

## Vì sao cần?

Code chạy ở máy dev, CI, staging, production. Mỗi nơi có database khác, mật khẩu khác, mức log khác. Nếu những thứ đó **viết cứng trong code**, bạn phải build lại cho từng nơi, và mật khẩu production nằm trong git. **The Twelve-Factor App** là bộ 12 nguyên tắc (Heroku, 2011) để ứng dụng chạy tốt trên cloud, và vẫn là chuẩn chung hiện nay.

## 1. Các môi trường

| Môi trường | Mục đích | Dữ liệu |
|---|---|---|
| **local/dev** | Lập trình viên code, chạy thử | Dữ liệu giả, Docker Compose |
| **CI** | Chạy test tự động | Testcontainers, tạo rồi xóa |
| **staging** | Giống production nhất có thể; kiểm tra lần cuối, smoke test, load test | Giả hoặc đã ẩn danh, quy mô gần thật |
| **production** | Người dùng thật | Thật; bảo vệ nghiêm ngặt |

Nguyên tắc **dev/prod parity**: các môi trường càng giống nhau càng tốt (cùng PostgreSQL 17, không dùng H2 ở dev). Khác biệt nằm ở **quy mô và cấu hình**, không ở loại công nghệ.

**Không** dùng dữ liệu cá nhân thật ở staging/dev ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

## 2. Mười hai yếu tố (tóm tắt, theo TicketHub)

| # | Yếu tố | Nghĩa là | TicketHub |
|---|---|---|---|
| I | **Codebase** | Một repo, nhiều lần deploy | Một repo `TicketHub`, deploy staging + production |
| II | **Dependencies** | Khai báo rõ ràng, cô lập | `pom.xml` + Maven Wrapper; không dựa vào thư viện cài sẵn trên máy |
| III | **Config** | Cấu hình trong **biến môi trường**, không trong code | `DB_URL`, `DB_PASSWORD`, `HOLD_TTL` |
| IV | **Backing services** | DB, Redis, queue là tài nguyên gắn vào qua URL; đổi được mà không sửa code | Đổi PostgreSQL local sang RDS chỉ bằng `DB_URL` |
| V | **Build, release, run** | Tách 3 giai đoạn: build (image) → release (image + config) → run | Image SHA + biến môi trường của từng môi trường |
| VI | **Processes** | Tiến trình **không trạng thái**; trạng thái nằm ở backing service | Không lưu hold trong RAM của một instance khi đã chạy nhiều instance (từ M3) |
| VII | **Port binding** | App tự mở cổng HTTP | Spring Boot nhúng server, lắng nghe 8080 |
| VIII | **Concurrency** | Mở rộng bằng cách **chạy thêm tiến trình** | Nhiều instance API, nhiều worker |
| IX | **Disposability** | Khởi động nhanh, tắt êm (graceful shutdown) | Nhận SIGTERM → ngừng nhận request mới, xử lý xong request đang chạy |
| X | **Dev/prod parity** | Môi trường giống nhau | Compose + Testcontainers dùng cùng image DB |
| XI | **Logs** | Ghi log ra **stdout** như một dòng sự kiện; hạ tầng thu gom | Không tự ghi file log, không tự xoay vòng file ([G7.01](../gd7-giam-sat/01-logging.md)) |
| XII | **Admin processes** | Tác vụ quản trị (migration, script) chạy như tiến trình một lần, cùng code và config | Flyway migration chạy trong pipeline |

## 3. Cấu hình trong thực tế (Spring Boot)

```yaml
# application.yaml — giá trị mặc định an toàn, KHÔNG có secret
tickethub:
  hold-ttl: ${HOLD_TTL:PT10M}
spring:
  datasource:
    url: ${DB_URL}
    username: ${DB_USER}
    password: ${DB_PASSWORD}
```

- Thiếu biến bắt buộc → app **dừng ngay khi khởi động** với thông báo rõ (fail fast), thay vì chạy rồi lỗi lúc 2 giờ sáng.
- Gom cấu hình vào lớp có kiểu (`@ConfigurationProperties` + validate) thay vì rải `@Value` khắp nơi.
- Secret ở production đến từ **secret manager** ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)), không nằm trong file `.env` commit vào git.

Ở M0 (CLI thuần): đọc `System.getenv("TICKETHUB_HOLD_TTL")` trong `TicketHubApp.main` và truyền vào các lớp qua constructor ([G3.02](../gd3-thiet-ke/02-dependency-injection.md)). Domain **không** đọc biến môi trường.

## 4. Feature flag

Cấu hình đặc biệt: **bật/tắt tính năng** mà không cần deploy lại.

```java
if (flags.isEnabled("waitlist-auto-offer")) { ... }
```

- Tách **deploy** (đưa code lên) khỏi **release** (người dùng thấy tính năng).
- Cho phép bật dần (5% người dùng → 100%) và tắt ngay khi có sự cố ([G6.06](06-chien-luoc-deploy.md)).
- Nợ kỹ thuật: flag cũ phải được **xóa** sau khi tính năng ổn định.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| `if (env.equals("prod"))` rải trong code | Cấu hình cụ thể (`payment.url`), không hỏi "đang ở môi trường nào" |
| Mật khẩu trong `application.yaml` commit lên git | Biến môi trường / secret manager |
| Lưu session/hold trong RAM khi chạy 3 instance | Lưu ở DB/Redis |
| Ghi log vào file trong container | Ghi ra stdout |
| Staging khác production quá nhiều | Cùng công nghệ, cùng phiên bản; khác quy mô |

## Tóm tắt

- Bốn môi trường: dev, CI, staging, production; giữ chúng giống nhau.
- 12-factor: cấu hình trong biến môi trường, tiến trình không trạng thái, log ra stdout, build/release/run tách biệt, tắt êm.
- Fail fast khi thiếu cấu hình; domain không đọc biến môi trường.
- Feature flag tách deploy khỏi release.

## Bài tập

1. Liệt kê mọi giá trị cấu hình TicketHub cần ở M5 và đánh dấu cái nào là secret.
2. Vì sao yếu tố VI (không trạng thái) quan trọng khi chạy 3 instance sau load balancer?
3. Viết code M0 đọc `TICKETHUB_HOLD_TTL` (ISO-8601, mặc định 10 phút), từ chối giá trị ≤ 0.

<details>
<summary>Xem đáp án</summary>

1. `DB_URL`, `DB_USER`, `DB_PASSWORD` 🔒, `REDIS_HOST`, `REDIS_PASSWORD` 🔒, `RABBITMQ_URL` (chứa mật khẩu 🔒), `JWT_SIGNING_KEY` 🔒, `PAYMENT_API_KEY` 🔒, `HOLD_TTL`, `LOG_LEVEL`.
2. Load balancer có thể chuyển request tiếp theo sang instance khác. Nếu hold chỉ nằm trong RAM instance 1, instance 2 không biết hold đó tồn tại → xác nhận thất bại, hoặc ghế bị giữ hai lần. Instance chết thì mất dữ liệu.
3. ```java
   static Duration holdTtl(Map<String, String> env) {
     String raw = env.getOrDefault("TICKETHUB_HOLD_TTL", "PT10M");
     Duration ttl;
     try {
       ttl = Duration.parse(raw);
     } catch (DateTimeParseException e) {
       throw new IllegalStateException("TICKETHUB_HOLD_TTL must be ISO-8601, e.g. PT10M: " + raw, e);
     }
     if (ttl.isNegative() || ttl.isZero()) {
       throw new IllegalStateException("TICKETHUB_HOLD_TTL must be positive: " + raw);
     }
     return ttl;
   }
   ```
   Nhận `Map` (gọi với `System.getenv()`) để test được dễ dàng.

</details>

## Đọc thêm

- 12factor.net (ngắn, đọc hết trong 30 phút)
- martinfowler.com: "Feature Toggles (aka Feature Flags)"
