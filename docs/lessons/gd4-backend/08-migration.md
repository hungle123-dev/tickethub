# G4.08 — Database migration

> Mức: 🟡 · Đọc trong: 30 phút · Học trước: M3 · Roadmap: GĐ4 "Migration (Flyway/Liquibase)"

## Vì sao cần?

Code được quản lý bằng Git. Còn **cấu trúc database** (bảng, cột, index)? Nếu mỗi người tự chạy `ALTER TABLE` bằng tay:
- máy dev, staging, production lệch nhau;
- không ai biết production đang ở "phiên bản" schema nào;
- deploy code mới cần cột mới mà quên tạo → sập.

**Migration** = các thay đổi schema được viết thành **file có đánh số**, lưu trong Git, chạy **tự động theo thứ tự**.

## 1. Flyway

```
src/main/resources/db/migration/
├── V1__create_events.sql
├── V2__create_seats.sql
├── V3__create_holds_and_bookings.sql
└── V4__add_index_seats_event_status.sql
```

```sql
-- V2__create_seats.sql
CREATE TABLE seats (
  id        BIGSERIAL PRIMARY KEY,
  event_id  BIGINT NOT NULL REFERENCES events(id),
  code      VARCHAR(3) NOT NULL,
  status    VARCHAR(10) NOT NULL CHECK (status IN ('AVAILABLE','HELD','BOOKED')),
  version   INT NOT NULL DEFAULT 0,
  UNIQUE (event_id, code)
);
```

Cách hoạt động:
1. Flyway tạo bảng `flyway_schema_history` ghi lại migration nào **đã chạy** và **checksum** của nó.
2. Khi app khởi động (Spring Boot tự chạy nếu có dependency `flyway-core`), Flyway chạy những migration **chưa chạy**, theo thứ tự số.
3. Mọi môi trường đi qua **cùng một chuỗi** migration → schema giống nhau.

**Liquibase** cùng ý tưởng, viết bằng XML/YAML/SQL, hỗ trợ rollback tự động tốt hơn. Chọn một, dùng nhất quán.

## 2. Quy tắc vàng

1. **Không bao giờ sửa** migration đã chạy ở môi trường dùng chung. Checksum đổi → Flyway báo lỗi. Muốn sửa → viết migration **mới**.
2. Một migration = **một thay đổi logic**, nhỏ.
3. Migration chạy trong **CI** (test với PostgreSQL thật, [G5.03](../gd5-kiem-thu/03-integration-test.md)) trước khi lên production.
4. Không dùng `spring.jpa.hibernate.ddl-auto=update` ở môi trường thật: Hibernate tự đoán thay đổi, không kiểm soát được, không có lịch sử.

## 3. Thay đổi không gây downtime: expand → contract

Khi deploy, có lúc **phiên bản code cũ và mới chạy song song** (rolling deploy, [G6.06](../gd6-devops/06-chien-luoc-deploy.md)). Migration phải tương thích với **cả hai**.

Ví dụ: đổi tên cột `starts_at` → `start_time`.

❌ Một bước `ALTER TABLE events RENAME COLUMN starts_at TO start_time;` → code cũ đang chạy lập tức lỗi.

✅ **Expand → migrate → contract**, qua nhiều lần deploy:
| Bước | Migration | Code |
|---|---|---|
| 1. Expand | Thêm cột `start_time` (cho phép NULL) | Ghi **cả hai** cột, đọc cột cũ |
| 2. Migrate | Sao chép dữ liệu cũ sang cột mới (theo lô) | Đọc cột mới |
| 3. Contract | (sau khi không còn code cũ) Xóa `starts_at` | Chỉ dùng cột mới |

Thao tác nguy hiểm trên bảng lớn:
| Thao tác | Rủi ro | An toàn hơn |
|---|---|---|
| `ADD COLUMN ... NOT NULL` không default | Lỗi nếu bảng có dữ liệu | Thêm nullable → backfill → thêm ràng buộc |
| `CREATE INDEX` | Khóa ghi cả bảng | `CREATE INDEX CONCURRENTLY` (không chạy được trong transaction) |
| Đổi kiểu cột | Viết lại cả bảng, khóa lâu | Cột mới + backfill |
| `UPDATE` hàng triệu dòng một lần | Transaction khổng lồ | Chia lô |

## 4. Rollback

Flyway bản miễn phí không tự rollback. Chiến lược thực tế: **roll forward**: viết migration mới sửa lỗi. Vì vậy mỗi migration phải nhỏ, đã test, và theo expand/contract để code cũ vẫn chạy được nếu phải rollback code.

## 5. Dữ liệu tham chiếu và dữ liệu test

- Dữ liệu tham chiếu bắt buộc (danh sách tiền tệ, trạng thái) → migration.
- Dữ liệu mẫu cho dev/test → **không** để trong migration production; dùng script seed riêng, hoặc migration theo profile (`db/migration/dev`).

## Trong TicketHub (M3)

- Thêm `flyway-core` + `flyway-database-postgresql`.
- `V1`–`V4` tạo schema theo ERD ([G3.06](../gd3-thiet-ke/06-uml-c4-erd.md)), kèm index ([G4.05](05-index.md)).
- CI chạy migration trên PostgreSQL trong Testcontainers mỗi PR.
- Review migration kỹ như review code: có khóa bảng lâu không? có tương thích với code cũ không?

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Sửa file migration đã chạy | Viết migration mới |
| `ddl-auto=update` ở production | Flyway/Liquibase |
| Đổi tên/xóa cột một bước | Expand → contract |
| `CREATE INDEX` thường trên bảng lớn đang chạy | `CONCURRENTLY` |
| Hai nhánh cùng tạo `V5__...` | Thống nhất đánh số (timestamp) hoặc rebase sửa số trước khi merge |

## Tóm tắt

- Migration = thay đổi schema có đánh số, trong Git, chạy tự động theo thứ tự.
- Không sửa migration đã chạy; thay đổi nhỏ; test trong CI.
- Expand → migrate → contract để không downtime; roll forward thay cho rollback.

## Bài tập

1. Viết `V5__add_max_seats_per_hold.sql` thêm cột `max_seats_per_hold` (mặc định 8, không NULL) vào `events`.
2. Lên kế hoạch các bước đổi `bookings.total_amount` từ `INTEGER` sang `NUMERIC(12,0)` không downtime.
3. Đồng nghiệp sửa `V2__create_seats.sql` (đã chạy ở staging) để thêm một cột. Chuyện gì xảy ra khi deploy?

<details>
<summary>Xem đáp án</summary>

1. ```sql
   ALTER TABLE events ADD COLUMN max_seats_per_hold INT NOT NULL DEFAULT 8
     CHECK (max_seats_per_hold BETWEEN 1 AND 20);
   ```
   (PostgreSQL 11+ thêm cột có default hằng số mà không viết lại bảng.)
2. (1) Thêm cột `total_amount_v2 NUMERIC(12,0)` nullable; code ghi cả hai. (2) Backfill theo lô. (3) Code đọc cột mới. (4) Thêm `NOT NULL`. (5) Xóa cột cũ; (tùy chọn) đổi tên cột mới.
3. Flyway phát hiện checksum của V2 khác với lần chạy trước → báo lỗi validate, app không khởi động. Sửa: hoàn tác thay đổi ở V2, viết migration mới thêm cột.

</details>

## Đọc thêm

- documentation.red-gate.com/flyway
- Martin Fowler & Pramod Sadalage: "Evolutionary Database Design"
- *Refactoring Databases* (Ambler & Sadalage)
