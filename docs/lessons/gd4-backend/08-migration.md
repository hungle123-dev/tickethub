# G4.08 — Database migration

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3) |
| **Thời lượng** | Đọc 70–90 phút · Luyện tập 2 giờ (cần Docker) · Áp dụng M3: 1 buổi |
| **Cần biết trước** | [G4.04 SQL](04-sql.md) (`CREATE TABLE`, `ALTER TABLE`) · [G4.05 Index](05-index.md) · [G4.06 Transaction](06-transaction.md) · [G4.07 Locking](07-locking-db.md) (khóa và hàng chờ khóa) · [G1.01 Git](../gd1-cong-cu/01-git-co-ban.md) |
| **Dùng cho** | **M3**: schema TicketHub quản lý bằng Flyway · M4: integration test chạy migration trên PostgreSQL thật · M5: migration trong pipeline CI/CD và rolling deploy ([G6.06](../gd6-devops/06-chien-luoc-deploy.md)) |
| **Roadmap** | GĐ4 — Database: Migration (Flyway / Liquibase) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** vì sao schema database cần được quản lý phiên bản như code, và Flyway biết migration nào đã chạy bằng cách nào (bảng `flyway_schema_history`, checksum).
2. **Viết** bộ migration cho schema TicketHub M3 đúng quy ước đặt tên, mỗi file một thay đổi logic.
3. **Dự đoán chính xác** Flyway làm gì khi: bạn sửa một migration đã chạy, thêm một migration có số nhỏ hơn số hiện tại, hay một migration lỗi giữa chừng trên PostgreSQL.
4. **Nhận diện** thao tác DDL nguy hiểm trên bảng đang có tải (khóa `ACCESS EXCLUSIVE`, viết lại cả bảng, hàng chờ khóa) và **viết bản an toàn** (`lock_timeout`, `CONCURRENTLY`, `NOT VALID` + `VALIDATE`).
5. **Lên kế hoạch expand–contract** cho việc đổi tên hoặc đổi kiểu cột mà không làm sập phiên bản app đang chạy.
6. **Chọn chiến lược rollback** phù hợp: lùi code, roll forward, hay khôi phục backup.

## Bản đồ bài học

```
 1. Bài toán: schema lệch giữa các máy ──► 2. Flyway chạy thế nào ──► 3. Schema TicketHub M3
                                                                            │
 6. DDL và khóa bảng trong PostgreSQL ◄── 5. Migration lỗi giữa chừng ◄── 4. Luật vàng: không sửa migration cũ
        │
        ▼
 7. Expand–contract ──► 8. Rollback ──► 9. Dữ liệu tham chiếu, seed ──► 10. Flyway vs Liquibase
                                                                              │
         15. Ôn tập ◄── 14. Phỏng vấn ◄── 13. Sai lầm ◄── 12. Áp dụng M3 ◄── 11. Luyện tập
```

---

## 1. Bài toán: schema lệch giữa các máy

### 1.1. Tình huống

Đầu M3, bạn làm tính năng giữ ghế có hạn. Trên máy mình, bạn mở DBeaver và gõ tay:

```sql
ALTER TABLE seats ADD COLUMN hold_expires_at TIMESTAMPTZ;
```

Code dùng cột mới chạy ngon. Bạn commit, mở PR, merge. Rồi chuyện xảy ra theo đúng thứ tự này:

1. CI chạy test với một database tạo mới từ đầu. Không ai chạy câu `ALTER` của bạn trên đó. Test đỏ: `column "hold_expires_at" does not exist`.
2. Bạn sửa bằng cách chạy tay câu `ALTER` trên database staging. Staging xanh.
3. Hai tuần sau deploy production, lại quên. App khởi động, request giữ ghế đầu tiên lỗi 500.
4. Trong lúc đó, một bạn khác trong nhóm cũng tự thêm cột `expires_at` (tên khác) trên máy mình cho một tính năng khác.

Đến đây không ai trả lời được câu hỏi đơn giản: **"database production đang có cấu trúc thế nào, và nó khác máy tôi ở đâu?"**

### 1.2. Ví dụ đời thường: sổ nhật ký thi công

Hãy nghĩ tới việc sửa một ngôi nhà qua nhiều năm. Một đội thợ giỏi giữ **sổ nhật ký thi công**: mỗi lần sửa được ghi thành một mục có số thứ tự ("Mục 7: trổ thêm cửa sổ phòng ngủ"). Đội thợ mới đến chỉ cần mở sổ, xem nhà đang ở mục số mấy, rồi làm tiếp từ mục sau. Và luật bất di bất dịch: **không ai tẩy xóa một mục đã thi công**. Lỡ trổ cửa sổ sai chỗ thì ghi mục mới "Mục 8: bịt cửa sổ cũ", chứ không sửa mục 7, vì ngôi nhà thật đã được xây theo mục 7 rồi.

Migration database là cuốn sổ đó. Mỗi thay đổi schema là một **file có đánh số**, nằm trong Git cùng code. Một công cụ (Flyway) ghi trong chính database xem đã thi công tới mục nào, và tự làm nốt các mục còn lại.

### 1.3. Ba cách ngây thơ và vì sao hỏng

| Cách | Làm thế nào | Vì sao hỏng |
|---|---|---|
| A. Chạy tay | Mỗi người tự `ALTER TABLE` ở mỗi môi trường | Quên, chạy sai thứ tự, không ai biết môi trường nào đang ở đâu (mục 1.1) |
| B. Một file `schema.sql` "trạng thái cuối" | Giữ một file mô tả schema hiện tại; tạo DB mới thì chạy file đó | Tạo DB **mới** được, nhưng production **đã có dữ liệu**: không thể DROP rồi CREATE lại. File này không nói được "từ hôm qua đến hôm nay phải đổi gì" |
| C. Để Hibernate tự sửa (`spring.jpa.hibernate.ddl-auto=update`) | Hibernate so entity với DB rồi tự thêm bảng, cột | Nó **đoán**: thêm được cột nhưng không xóa cột thừa, không biết bạn đổi tên (nó tạo cột mới, cột cũ bỏ đó cùng dữ liệu), không đổi kiểu an toàn, không review được trước, không có lịch sử |

Điểm mấu chốt: thứ cần quản lý phiên bản **không phải trạng thái cuối, mà là chuỗi các bước thay đổi**. Có chuỗi bước và biết DB đang ở bước nào, ta đưa được **bất kỳ** database nào (máy dev rỗng, staging cũ, production) về cùng một trạng thái.

---

## 2. Flyway chạy thế nào

### 2.1. Quy ước đặt tên file

```
src/main/resources/db/migration/
├── V1__create_events.sql
├── V2__create_seats.sql
├── V3__create_holds.sql
├── V4__create_bookings_and_tickets.sql
└── V5__index_seats_event_status.sql
```

Tên file có cấu trúc chặt:

```
V   2   __   create_seats   .sql
│   │   │    │
│   │   │    └─ mô tả: dấu _ được đọc thành khoảng trắng ("create seats")
│   │   └────── HAI dấu gạch dưới ngăn cách phiên bản và mô tả
│   └────────── phiên bản: 1, 2, 10, 2.5 (viết V2_5__ hoặc V2.5__), so như số chứ không như chuỗi
└────────────── tiền tố: V = versioned (chạy đúng một lần)
```

Những tiền tố khác:

| Tiền tố | Loại | Chạy khi nào |
|---|---|---|
| `V` | Versioned | Đúng một lần, theo thứ tự phiên bản |
| `R__` (ví dụ `R__seat_map_view.sql`) | Repeatable | Mỗi khi nội dung file thay đổi; chạy sau tất cả `V`. Hợp cho view, function: viết dạng `CREATE OR REPLACE` |
| `U` | Undo | Chỉ có ở bản trả phí của Flyway (mục 8) |

Sai một dấu gạch dưới (`V2_create_seats.sql`) là Flyway không nhận ra file đó là migration. Đây là lỗi hay gặp nhất của người mới.

### 2.2. Lần chạy đầu tiên

Mình chạy Flyway 10 (image Docker `flyway/flyway:10-alpine`) với V1, V2 trên một PostgreSQL 16 rỗng. Đây là output thật (bỏ bớt dòng quảng cáo):

```
Database: jdbc:postgresql://localhost:5432/fw (PostgreSQL 16.15)
Schema history table "public"."flyway_schema_history" does not exist yet
Successfully validated 2 migrations (execution time 00:00.350s)
Creating Schema History table "public"."flyway_schema_history" ...
Current version of schema "public": << Empty Schema >>
Migrating schema "public" to version "1 - create events"
Migrating schema "public" to version "2 - create seats"
Successfully applied 2 migrations to schema "public", now at version v2
```

Rồi nhìn vào "cuốn sổ":

```sql
SELECT installed_rank, version, description, type, script, checksum, success
FROM flyway_schema_history;
```
```
 installed_rank | version |  description  | type |        script         |  checksum  | success
----------------+---------+---------------+------+-----------------------+------------+---------
              1 | 1       | create events | SQL  | V1__create_events.sql | -890472149 | t
              2 | 2       | create seats  | SQL  | V2__create_seats.sql  | -320558934 | t
```

Mỗi dòng là một mục đã thi công: số thứ tự áp dụng, phiên bản, tên file, **checksum** (một con số tính từ nội dung file, giống dấu vân tay), và đã thành công chưa. Bảng còn các cột `installed_by`, `installed_on`, `execution_time`.

### 2.3. Bên trong: `flyway migrate` làm gì, từng bước

```
1. Kết nối DB, LẤY KHÓA
   (PostgreSQL: advisory lock) ──► hai instance app khởi động cùng lúc
                                   không cùng chạy migration
2. Quét thư mục migration ──► danh sách file, phiên bản, checksum của từng file
3. Đọc flyway_schema_history ──► danh sách đã áp dụng
4. VALIDATE (mặc định bật):
   - mỗi migration đã áp dụng phải còn file, và checksum phải KHỚP
   - không có migration chưa áp dụng mà phiên bản lại NHỎ HƠN phiên bản hiện tại
   sai một điều là DỪNG, không chạy gì cả
5. Với mỗi migration còn thiếu, theo thứ tự phiên bản:
   BEGIN; <nội dung file>; INSERT dòng vào flyway_schema_history; COMMIT;
6. Nhả khóa
```

Trạng thái sau mỗi lần chạy, khi bạn thêm dần file:

| Lần chạy | File trong thư mục | Lịch sử trước khi chạy | Flyway làm | Lịch sử sau |
|---|---|---|---|---|
| 1 | V1, V2 | (chưa có bảng) | tạo bảng lịch sử, chạy V1, V2 | 1, 2 |
| 2 | V1, V2 | 1, 2 | validate checksum, không có gì để chạy | 1, 2 |
| 3 | V1, V2, V3 | 1, 2 | chạy V3 | 1, 2, 3 |
| 4 | V1, V2 (đã sửa), V3 | 1, 2, 3 | **validate thất bại**, dừng (mục 4) | 1, 2, 3 |

Hai chi tiết "bên trong" đáng nhớ, mình đã chạy thử:

- **Checksum tính trên nội dung, kể cả comment.** Thêm một dòng `-- just a comment` vào V2 đã áp dụng là đủ làm checksum lệch.
- **Đổi kiểu xuống dòng (LF ↔ CRLF) thì không lệch.** Flyway chuẩn hóa xuống dòng trước khi tính. Nhờ vậy cùng một repo checkout trên Windows và Linux vẫn ra cùng checksum.

### 2.4. Flyway trong Spring Boot (M3)

```xml
<dependency>
  <groupId>org.flywaydb</groupId>
  <artifactId>flyway-core</artifactId>
</dependency>
<dependency>
  <groupId>org.flywaydb</groupId>
  <artifactId>flyway-database-postgresql</artifactId>
</dependency>
```

- Từ Flyway 10, hỗ trợ từng loại database nằm trong module riêng. Thiếu `flyway-database-postgresql` thì Flyway không làm việc được với PostgreSQL.
- Có Flyway trên classpath, Spring Boot tự chạy `migrate` lúc khởi động, **trước** khi Hibernate được khởi tạo, đọc file trong `classpath:db/migration` (đổi bằng `spring.flyway.locations`).
- Đặt `spring.jpa.hibernate.ddl-auto=validate`: Hibernate chỉ **kiểm tra** entity có khớp schema không, lệch thì app không khởi động. Flyway sửa schema, Hibernate canh gác. Không bao giờ để hai bên cùng sửa.
- Ngoài Spring Boot, Flyway còn chạy được bằng CLI, image Docker (như mình dùng ở trên) và Maven plugin. Ở M5 bạn có thể tách migration thành một bước riêng trong pipeline (mục 12.4).

---

## 3. Schema TicketHub M3 qua migration

### 3.1. Nguyên tắc: một file, một thay đổi logic

Không viết một file `V1__everything.sql` 300 dòng. Mỗi file làm **một việc** gọi được tên: "tạo bảng sự kiện", "thêm index cho tra ghế". Lợi ích: review dễ, lỗi thì biết ngay ở bước nào, và cột `description` trong `flyway_schema_history` kể lại được lịch sử schema.

### 3.2. Hai file đầu tiên

Dựa trên [mô hình M0](../../architecture/class-diagram-m0.md): `Event` là aggregate root chứa ghế; ghế có trạng thái `AVAILABLE`/`HELD`/`BOOKED` ([glossary](../../glossary.md)).

```sql
-- V1__create_events.sql
CREATE TABLE events (
  id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name      TEXT        NOT NULL,
  starts_at TIMESTAMPTZ NOT NULL
);
```

```sql
-- V2__create_seats.sql
CREATE TABLE seats (
  id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id BIGINT      NOT NULL REFERENCES events (id),
  code     VARCHAR(3)  NOT NULL,
  status   VARCHAR(10) NOT NULL DEFAULT 'AVAILABLE'
           CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
  version  INT         NOT NULL DEFAULT 0,
  CONSTRAINT uq_seats_event_code UNIQUE (event_id, code)
);
```

Vài quyết định nhỏ đáng giải thích:

- **`TIMESTAMPTZ`, không phải `TIMESTAMP`.** `TIMESTAMPTZ` lưu một thời điểm tuyệt đối (khớp với `Instant` trong Java); `TIMESTAMP` chỉ là "ngày giờ trên lịch" không có múi giờ, dễ lệch 7 tiếng khi server và client khác múi giờ.
- **Đặt tên ràng buộc** (`uq_seats_event_code`). Không đặt thì PostgreSQL tự đặt tên. Đến lúc cần `DROP CONSTRAINT` trong một migration sau, bạn phải đoán tên đó.
- **`CHECK (status IN ...)`** là lớp phòng thủ dữ liệu ([G4.07](07-locking-db.md), mục 6). Nó sẽ quay lại ở mục 7.6 khi ta thêm trạng thái mới.
- **Cột `version`** cho optimistic locking ([G4.07](07-locking-db.md), mục 5).

Ba file còn lại (V3 lượt giữ, V4 booking và vé, V5 index) là phần bạn tự viết ở mục 12; lời giải tham khảo nằm cuối mục đó.

---

## 4. Luật vàng: không bao giờ sửa migration đã chạy

### 4.1. Chuyện gì xảy ra

Mình sửa `V2__create_seats.sql` (đã áp dụng) để thêm một cột `price`, rồi chạy lại `migrate`:

```
ERROR: Validate failed: Migrations have failed validation
Migration checksum mismatch for migration version 2
-> Applied to database : -320558934
-> Resolved locally    : 1253941657
Either revert the changes to the migration, or run repair to update the schema history.
```

App Spring Boot sẽ **không khởi động được** cho đến khi bạn xử lý.

### 4.2. Vì sao Flyway khó tính như vậy?

Hãy nghĩ đến hậu quả nếu Flyway **im lặng chấp nhận**:

```
Máy dev mới (DB rỗng):    chạy V2 MỚI  → bảng seats CÓ cột price
Staging, production:      V2 đã chạy từ trước, Flyway KHÔNG chạy lại → KHÔNG có cột price
```

Code dùng `price` chạy ngon trên máy dev, rồi sập trên production. Đúng tình huống mục 1.1 mà migration sinh ra để chấm dứt. Checksum là **chuông báo động** cho đúng lỗi này: "file bạn đang có không còn là thứ đã được thi công nữa".

Trong sổ thi công: mục 7 đã trổ cửa sổ rồi. Bạn tẩy mục 7 và viết "trổ cửa sổ VÀ lắp điều hòa". Ngôi nhà thật không có điều hòa, nhưng sổ nói là có.

### 4.3. Làm đúng: viết migration mới

```sql
-- V6__add_seat_price.sql
ALTER TABLE seats ADD COLUMN price_amount NUMERIC(14, 2);
```

Và trả V2 về đúng nội dung cũ (ví dụ `git checkout` file đó).

**Ngoại lệ hợp lý:** migration **chỉ mới chạy trên máy bạn** (chưa merge, chưa ai khác chạy) thì sửa thoải mái, rồi tạo lại database local. Luật áp dụng cho migration đã chạy ở **môi trường dùng chung**: staging, production, hoặc đã vào nhánh `main` mà đồng nghiệp kéo về.

### 4.4. `flyway repair` và `flyway clean`

| Lệnh | Làm gì | Khi nào dùng |
|---|---|---|
| `repair` | Cập nhật checksum trong bảng lịch sử cho khớp với file hiện tại; xóa các dòng migration thất bại | Khi bạn **cố ý** chấp nhận một thay đổi vô hại (sửa lỗi chính tả trong comment) và hiểu rằng schema thật không đổi. Dùng để "che" một thay đổi thật là tự lừa mình |
| `clean` | **Xóa toàn bộ** đối tượng trong schema (bảng, dữ liệu) | Chỉ trên DB dev/test. Flyway (từ bản 9) và Spring Boot đều mặc định **tắt** lệnh này (`cleanDisabled = true`); hãy để nguyên như vậy ở mọi môi trường có dữ liệu thật |

### 4.5. Hai nhánh cùng tạo `V6`

Bạn làm nhánh `feat/M3-refund` tạo `V6__add_refunds.sql`. Đồng nghiệp làm nhánh khác, cũng tạo `V6__add_venue.sql`. Cả hai merge vào `main`:

- Hai file cùng phiên bản 6: Flyway báo lỗi trùng phiên bản và không chạy gì.
- Bạn đổi số của mình thành `V7`. Nhưng nếu staging đã kịp chạy một V8 của ai đó, còn migration của bạn mang số nhỏ hơn và chưa chạy, Flyway lại dừng. Mình chạy thử tình huống tương tự (thêm `V2_5` sau khi đã có V3):

```
ERROR: Validate failed: Migrations have failed validation
Detected resolved migration not applied to database: 2.5.
To ignore this migration, set -ignoreMigrationPatterns='*:ignored'. To allow executing this migration, set -outOfOrder=true.
```

Ba cách xử lý:

| Cách | Ưu | Nhược |
|---|---|---|
| Đánh số lại trước khi merge, có kiểm tra trong CI | Lịch sử thẳng, dễ đọc | Phải nhớ rebase; CI cần bước phát hiện trùng số |
| Phiên bản theo thời gian, ví dụ `V20270301_1030__add_refunds.sql` | Gần như không bao giờ trùng | Vẫn có thể "chèn vào quá khứ" nếu nhánh sống lâu |
| Bật `outOfOrder = true` | Chạy được migration số nhỏ đến muộn | Thứ tự áp dụng khác nhau giữa các môi trường; chỉ an toàn khi các migration độc lập với nhau |

Với TicketHub (một người làm, trunk-based theo [ADR-0001](../../adr/0001-branching-strategy.md)), số tuần tự và rebase trước khi merge là đủ.

> ✅ **Tự kiểm tra 4:** Đồng nghiệp sửa `V2__create_seats.sql` (đã chạy ở staging) để thêm một cột, rồi deploy staging. Chuyện gì xảy ra? Sửa thế nào?
> <details><summary>Đáp án</summary>Flyway phát hiện checksum của V2 khác lần đã áp dụng, validate thất bại, Spring Boot không khởi động: deploy hỏng. Sửa: trả V2 về nội dung cũ, viết migration mới (V6...) thêm cột. Không dùng `repair` ở đây, vì thay đổi là thật: staging chưa hề có cột đó.</details>

---

## 5. Migration lỗi giữa chừng

### 5.1. Thử nghiệm

Một migration có hai câu, câu thứ hai lỗi. Bảng `events` đã có một dòng (Rock Night):

```sql
-- V4__bookings.sql (phiên bản lỗi)
CREATE TABLE bookings (
  id      UUID PRIMARY KEY,
  hold_id UUID NOT NULL REFERENCES holds (id)
);
ALTER TABLE events ADD COLUMN max_seats_per_hold INT NOT NULL;
```

Output:

```
Migrating schema "public" to version "4 - bookings"
ERROR: Migration of schema "public" to version "4 - bookings" failed! Changes successfully rolled back.
...
SQL State  : 23502
Message    : ERROR: column "max_seats_per_hold" of relation "events" contains null values
```

Sau đó: bảng `bookings` **không tồn tại**, và `flyway_schema_history` **không có** dòng nào cho V4. Như thể migration chưa từng chạy.

### 5.2. Vì sao sạch sẽ như vậy? DDL có transaction

PostgreSQL cho phép `CREATE TABLE`, `ALTER TABLE`... nằm **trong transaction** và rollback được (transactional DDL). Flyway bọc mỗi migration cùng với việc ghi lịch sử trong một transaction (bước 5, mục 2.3). Câu thứ hai lỗi, cả transaction rollback, kéo theo bảng `bookings` vừa tạo.

Không phải database nào cũng vậy. MySQL tự commit sau mỗi câu DDL, nên một migration lỗi giữa chừng để lại trạng thái **nửa vời** (bảng đã tạo, cột chưa thêm). Bạn phải tự dọn tay rồi dùng `repair`. Đây là một lý do nhỏ nhưng thật để thích PostgreSQL khi làm migration.

### 5.3. Bài học thứ hai: "xanh trên máy rỗng" chưa đủ

Lỗi ở trên **không xảy ra trên database rỗng**: thêm cột `NOT NULL` không có giá trị mặc định vào bảng 0 dòng là hợp lệ. Nó chỉ nổ khi bảng **đã có dữ liệu**, tức là ở staging, production. Hai cách phòng:

- Viết đúng: `ADD COLUMN max_seats_per_hold INT NOT NULL DEFAULT 8` (mục 6.4 giải thích vì sao trên PostgreSQL 11+ câu này rẻ).
- Test migration với **dữ liệu giống thật**: ngoài test "chạy toàn bộ migration trên DB rỗng", thêm test "dựng DB ở phiên bản trước, chèn dữ liệu mẫu, rồi chạy migration mới" (mục 12.5).

---

## 6. Bên trong PostgreSQL: DDL và khóa bảng

Một migration **đúng** vẫn có thể làm sập hệ thống nếu nó khóa bảng sai lúc. Phần này giải thích vì sao.

### 6.1. Các mức khóa bảng cần biết

Ở [G4.07](07-locking-db.md) ta học khóa **dòng**. Còn có khóa **bảng**; mỗi câu lệnh tự lấy một mức:

| Mức khóa bảng | Ai lấy | Chặn ai |
|---|---|---|
| `ACCESS SHARE` | `SELECT` | Chỉ `ACCESS EXCLUSIVE` |
| `ROW EXCLUSIVE` | `INSERT`, `UPDATE`, `DELETE` | `SHARE` (ví dụ `CREATE INDEX` thường) và các mức mạnh hơn |
| `SHARE UPDATE EXCLUSIVE` | `CREATE INDEX CONCURRENTLY`, `VALIDATE CONSTRAINT`, `VACUUM` | Các thao tác bảo trì cùng loại và các mức mạnh hơn; **không** chặn đọc, ghi |
| `SHARE` | `CREATE INDEX` (thường) | Mọi câu **ghi** (đọc vẫn được) |
| `ACCESS EXCLUSIVE` | Hầu hết `ALTER TABLE`, `DROP TABLE`, `TRUNCATE` | **Tất cả**, kể cả `SELECT` |

Câu `ALTER TABLE` thường cần `ACCESS EXCLUSIVE`: trong lúc nó giữ khóa, **không ai đọc được bảng**. Với bảng `seats` lúc mở bán, đó là sập.

### 6.2. Cái bẫy hàng chờ khóa: một ALTER "tức thì" làm treo cả hệ thống

Bạn nghĩ: "`ADD COLUMN` không có default thì chỉ sửa metadata, xong trong mili giây, an toàn." Đúng là nó nhanh, **khi lấy được khóa**. Mình dựng thí nghiệm ba phiên trên bảng `seats`:

| Thời điểm | Phiên A (báo cáo chạy lâu) | Phiên B (migration) | Phiên C (khách xem ghế) |
|---|---|---|---|
| t0 | `BEGIN; SELECT count(*) FROM seats;` rồi làm việc khác 8 giây (giữ `ACCESS SHARE`) | | |
| t2 | | `ALTER TABLE seats ADD COLUMN price BIGINT;` → **chờ** A (cần `ACCESS EXCLUSIVE`) | |
| t4 | | (vẫn chờ) | `SELECT code FROM seats WHERE id = 1;` → **chờ!** |
| t8 | `COMMIT` | ALTER chạy xong ngay | SELECT xong ngay sau đó |

Lúc t6 nhìn vào `pg_locks` (cột `q` là câu lệnh đang chạy của phiên):

```
 pid | wait_event_type |        mode         | granted |                     q
-----+-----------------+---------------------+---------+--------------------------------------------
 538 | Timeout         | AccessShareLock     | t       | SELECT pg_sleep(8);
 537 | Lock            | AccessExclusiveLock | f       | ALTER TABLE seats ADD COLUMN price BIGINT;
 539 | Lock            | AccessShareLock     | f       | SELECT code FROM seats WHERE id = 1;
```

Câu `SELECT` của C **không xung đột với A** (hai `AccessShareLock` không chặn nhau). Nó bị chặn vì phải **xếp hàng sau B**: một yêu cầu `ACCESS EXCLUSIVE` đang chờ sẽ chặn các yêu cầu khóa mới đến sau mà xung đột với nó, để B không bị chen hàng mãi. Trong thí nghiệm, một câu SELECT đơn giản mất khoảng 4 giây. Ở production, với hàng trăm request mỗi giây, đó là hàng trăm request treo, pool kết nối cạn, health check thất bại.

Ví dụ đời thường: một xe tải lớn (ALTER) chờ ở đầu cầu hẹp vì đang có một xe chạy chậm trên cầu (A). Người gác cầu không cho xe máy (SELECT) nào lên nữa vì "đến lượt xe tải rồi". Xe máy và xe tải không hề đụng nhau, nhưng xe máy vẫn phải chờ.

### 6.3. Phòng: `lock_timeout` ở đầu mỗi migration đụng bảng nóng

```sql
-- V7__add_seat_note.sql
SET LOCAL lock_timeout = '5s';
ALTER TABLE seats ADD COLUMN note TEXT;
```

Không lấy được khóa trong 5 giây thì **bỏ cuộc** thay vì chặn cả hàng. Chạy lại thí nghiệm trên với `lock_timeout = '1s'` cho phiên B:

```
ERROR:  canceling statement due to lock timeout
```

và phiên C chạy xong **ngay lập tức** thay vì chờ. Migration thất bại, Flyway rollback, bản app mới không khởi động, nhưng bản cũ vẫn phục vụ khách bình thường. Bạn chạy lại vào lúc ít tải hơn. Một migration thất bại sạch sẽ tốt hơn rất nhiều so với một sự cố.

Dùng `SET LOCAL` (chỉ có hiệu lực trong transaction hiện tại, tức là trong migration này) thay vì `SET` (dính vào kết nối, ảnh hưởng các migration sau chạy trên cùng kết nối).

### 6.4. Câu nào viết lại cả bảng?

Lấy khóa là một chuyện; **giữ khóa bao lâu** là chuyện thứ hai. Một số `ALTER TABLE` buộc PostgreSQL **chép lại toàn bộ bảng** sang file mới (rewrite), trong lúc giữ `ACCESS EXCLUSIVE`. Bảng 10 triệu dòng có thể mất vài phút, và vài phút đó không ai đọc được bảng.

Cách kiểm tra: hàm `pg_relation_filenode('seats')` trả số hiệu file chứa bảng; bảng bị viết lại thì số này đổi. Mình chạy từng câu trên PostgreSQL 16 và ghi lại:

| Câu lệnh | Viết lại bảng? | Ghi chú |
|---|---|---|
| `ADD COLUMN price BIGINT` (không default) | Không | Chỉ sửa metadata |
| `ADD COLUMN price BIGINT NOT NULL DEFAULT 0` | **Không** | Từ PostgreSQL 11, default hằng số được lưu một lần trong metadata |
| `ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT now()` | Không | `now()` không thuộc loại "volatile": tính một lần lúc chạy ALTER, mọi dòng cũ nhận cùng giá trị |
| `ADD COLUMN token UUID NOT NULL DEFAULT gen_random_uuid()` | **Có** | Hàm volatile: mỗi dòng cần một giá trị khác, phải ghi từng dòng |
| `ALTER COLUMN code TYPE VARCHAR(10)` (từ `VARCHAR(3)`) | Không | Nới độ dài varchar không cần chép dữ liệu |
| `ALTER COLUMN version TYPE BIGINT` (từ `INT`) | **Có** | Định dạng lưu khác nhau: 4 byte sang 8 byte |
| `RENAME COLUMN price TO price_vnd` | Không | Chỉ đổi metadata, **nhưng** làm code cũ gãy ngay (mục 7) |
| `ALTER COLUMN x SET NOT NULL` | Không viết lại, nhưng **quét toàn bảng** để kiểm tra, trong lúc giữ `ACCESS EXCLUSIVE` | Trừ khi đã có CHECK hợp lệ chứng minh điều đó (mục 7.5) |

Đừng học thuộc bảng. Hãy nhớ **cách kiểm tra** (`pg_relation_filenode` trước và sau, trên một bản sao dữ liệu) và nguyên tắc: thay đổi phải **đụng vào từng dòng** thì đắt.

### 6.5. Tạo index không chặn ghi: `CREATE INDEX CONCURRENTLY`

`CREATE INDEX` thường lấy khóa `SHARE`: trong lúc dựng index (có thể vài phút), **mọi câu ghi bị chặn**, nghĩa là không ai giữ ghế được. `CREATE INDEX CONCURRENTLY` chỉ lấy `SHARE UPDATE EXCLUSIVE`, không chặn đọc ghi, đổi lại:

- Chậm hơn (quét bảng hai lần, chờ các transaction đang chạy kết thúc).
- **Không chạy được trong transaction** (`CREATE INDEX CONCURRENTLY cannot run inside a transaction block`).
- Nếu thất bại giữa chừng, nó để lại một index ở trạng thái **`INVALID`**: không dùng được cho truy vấn nhưng vẫn tốn công cập nhật mỗi lần ghi.

Với Flyway, ba điều này dẫn tới ba chuyện mà mình đã gặp khi chạy thử Flyway 10.22:

1. **Flyway tự nhận ra** câu `CONCURRENTLY` và chạy migration đó ngoài transaction. Output ghi: `Migrating schema "public" to version "5 - idx seats status" [non-transactional]`.
2. **Không được trộn** câu thường và câu `CONCURRENTLY` trong cùng một file:
   ```
   ERROR: Detected both transactional and non-transactional statements within the same migration
   (even though mixed is false). Offending statement found at line 2: CREATE INDEX CONCURRENTLY ...
   ```
   Cách đúng: tách index ra một file riêng.
3. **Bị treo.** Với cấu hình mặc định trên PostgreSQL, Flyway giữ khóa của nó (mục 2.3, bước 1) bằng một transaction mở trên một kết nối riêng. `CREATE INDEX CONCURRENTLY` phải chờ các transaction đang mở kết thúc, **kể cả transaction của chính Flyway**. Kết quả: chờ mãi. `pg_stat_activity` cho thấy một kết nối Flyway ở trạng thái `idle in transaction`, còn câu `CREATE INDEX CONCURRENTLY` chờ với `wait_event = virtualxid`. Cách khắc phục là tắt kiểu khóa đó: CLI dùng `-postgresql.transactional.lock=false` (mình chạy lại với cờ này và migration xong trong 0,2 giây); Spring Boot có thuộc tính `spring.flyway.postgresql.transactional-lock=false`.

Khi mình phải giết phiên bị treo, index ở lại với trạng thái `INVALID` (`\d seats` hiện `"idx_seats_event_status" btree (event_id, status) INVALID`). Chạy lại migration thì lỗi `relation "idx_seats_event_status" already exists`. Phải dọn trước:

```sql
DROP INDEX CONCURRENTLY IF EXISTS idx_seats_event_status;
```

Đừng "chữa" bằng `CREATE INDEX CONCURRENTLY IF NOT EXISTS`: nó thấy index (dù hỏng) đã tồn tại và **bỏ qua**, để lại index `INVALID` mãi mãi.

> 💬 **Nói thật:** ở M3, bảng `seats` có vài nghìn dòng; `CREATE INDEX` thường mất vài mili giây và mọi câu trong mục 6.4 đều "tức thì". Bạn vẫn học bây giờ vì (1) thói quen viết migration an toàn hình thành lúc bảng còn nhỏ thì gần như không tốn gì, (2) cái bẫy hàng chờ khóa ở mục 6.2 xảy ra **bất kể bảng nhỏ hay lớn**, chỉ cần có một transaction dài đang mở, và (3) ở M8 (flash sale) bạn sẽ cần nó thật.

> ✅ **Tự kiểm tra 6:** Migration `ALTER TABLE seats ADD COLUMN note TEXT;` (chỉ sửa metadata) có thể làm khách hàng không xem được sơ đồ ghế không? Khi nào?
> <details><summary>Đáp án</summary>Có. Khi có một transaction đang mở và đã đọc bảng `seats` (một báo cáo chạy lâu, hoặc một kết nối "idle in transaction" do app quên commit). ALTER phải chờ transaction đó, và trong lúc chờ, mọi SELECT mới trên `seats` xếp hàng sau nó (mục 6.2). Phòng bằng `SET LOCAL lock_timeout`, và bằng `idle_in_transaction_session_timeout` để không có transaction "bỏ quên" ([G4.07](07-locking-db.md), mục 8.2).</details>

---

## 7. Expand–contract: đổi schema mà không làm sập app đang chạy

### 7.1. Vì sao code cũ và schema mới phải sống chung?

Ở M5 bạn deploy kiểu **rolling** ([G6.06](../gd6-devops/06-chien-luoc-deploy.md)): thay từng instance một, không tắt cả hệ thống. Migration chạy khi instance mới đầu tiên khởi động. Hãy xem vài phút deploy:

```
Trước deploy:    [v1] [v1] [v1]       schema S1
Instance mới 1:  [v1] [v1] [v2]       migration chạy → schema S2
                  ▲    ▲
                  └────┴── v1 vẫn đang phục vụ khách, nhưng đã phải chạy trên S2!
Instance mới 2:  [v1] [v2] [v2]       schema S2
Xong:            [v2] [v2] [v2]       schema S2
```

Trong lúc đó, schema S2 phải chạy được với **cả** code v1 lẫn v2. Và nếu v2 có bug phải lùi về v1, v1 phải chạy được trên S2. Đây là ràng buộc cốt lõi: **mỗi bước thay đổi schema phải tương thích với phiên bản code chạy trước nó và phiên bản code chạy sau nó**.

### 7.2. Cách ngây thơ: đổi tên trong một bước

Bạn muốn đổi `events.starts_at` thành `start_time` cho thống nhất tên gọi:

```sql
-- V8__rename_starts_at.sql
ALTER TABLE events RENAME COLUMN starts_at TO start_time;
```

Ngay khi migration chạy, hai instance v1 còn lại đang `SELECT starts_at FROM events` nhận lỗi `column "starts_at" does not exist`. Mọi trang sự kiện lỗi 500 cho đến khi deploy xong. Và nếu v2 có bug, bạn **không lùi được** về v1, vì v1 không còn chạy được trên schema mới.

### 7.3. Expand → migrate → contract

Ý tưởng: thay vì một bước "phá rồi xây", đi qua nhiều lần deploy. Mỗi lần chỉ **thêm** (expand) hoặc chỉ **bớt** (contract) thứ mà không phiên bản code nào đang chạy còn cần.

Ví dụ đời thường: chuyển văn phòng. Bạn không trả nhà cũ rồi mới đi tìm nhà mới. Bạn thuê nhà mới (expand), chuyển đồ dần, có giai đoạn làm việc ở cả hai nơi, đổi địa chỉ trên danh thiếp, rồi mới trả nhà cũ (contract) khi chắc không ai còn gửi thư về đó.

| Lần deploy | Migration | Code | Code phiên bản trước còn chạy được không? |
|---|---|---|---|
| 1. Expand | `V8`: thêm cột `start_time TIMESTAMPTZ` (cho phép NULL) | v2: **ghi cả hai** cột, vẫn **đọc cột cũ** | v1 không biết cột mới, vẫn đọc ghi cột cũ ✅ |
| 2. Migrate | Backfill: chép `starts_at` sang `start_time` cho các dòng cũ (theo lô, mục 7.4) | (không đổi) | ✅ |
| 3. Chuyển đọc | `V9`: `start_time` thành `NOT NULL` (an toàn, mục 7.5) | v3: **đọc cột mới**, vẫn ghi cả hai | v2 ghi cả hai cột nên dữ liệu luôn đủ ✅ |
| 4. Ngừng ghi cũ | (không có) | v4: chỉ đọc ghi `start_time` | v3 đọc cột mới ✅; cột cũ không còn ai đọc |
| 5. Contract | `V10`: `DROP COLUMN starts_at` (sau khi qua thời gian có thể phải lùi về v3) | v4 | v4 không dùng cột cũ ✅ |

Năm bước thay cho một câu `RENAME`. Đó là cái giá. Đổi lại: **không có thời điểm nào** mà code đang chạy gặp schema nó không hiểu, và ở **mọi bước** bạn đều lùi được code về phiên bản trước.

Một biến thể: thay vì code "ghi cả hai cột" ở bước 1, dùng một trigger trong database tự đồng bộ hai cột trong giai đoạn chuyển tiếp. Code đơn giản hơn, nhưng logic ẩn trong database, dễ bị quên khi contract.

### 7.4. Backfill theo lô

Câu ngây thơ:

```sql
UPDATE events SET start_time = starts_at WHERE start_time IS NULL;
```

Với bảng lớn, câu này là một transaction khổng lồ: **khóa mọi dòng** nó sửa đến khi xong (ai muốn sửa các dòng đó phải chờ, [G4.07](07-locking-db.md)), sinh lượng WAL lớn một lúc, và giữ một transaction dài cản việc dọn dẹp phiên bản dòng cũ (vacuum). Nếu đó là bảng `seats` lúc mở bán, khách giữ ghế sẽ chờ theo.

Chia lô:

```sql
UPDATE events
   SET start_time = starts_at
 WHERE id IN (SELECT id FROM events
               WHERE start_time IS NULL
               ORDER BY id
               LIMIT 1000);
-- lặp lại (mỗi lần một transaction riêng) cho đến khi UPDATE 0
```

Mỗi lô khóa tối đa 1.000 dòng trong thời gian rất ngắn. Vòng lặp nằm ở một script hoặc job của app, **không** nằm trong một file Flyway, vì một file Flyway chạy trong **một** transaction (mục 2.3), gộp mọi lô lại thành đúng câu khổng lồ ta muốn tránh.

> 💬 **Nói thật:** bảng `events` của TicketHub có vài chục dòng. Một câu `UPDATE` duy nhất trong migration là hoàn toàn ổn. Hãy ghi rõ lý do đó trong PR ("bảng dưới 1.000 dòng, backfill ngay trong migration") thay vì làm phức tạp vô ích. Chia lô khi bảng thật sự lớn hoặc nóng.

### 7.5. Thêm `NOT NULL` an toàn

`ALTER COLUMN start_time SET NOT NULL` quét toàn bảng trong lúc giữ `ACCESS EXCLUSIVE` (mục 6.4). Cách tránh dựa vào hai đặc điểm của PostgreSQL:

```sql
-- Bước a: thêm ràng buộc NHƯNG không kiểm tra dữ liệu cũ (nhanh, chỉ sửa metadata)
ALTER TABLE events ADD CONSTRAINT events_start_time_not_null
  CHECK (start_time IS NOT NULL) NOT VALID;

-- Bước b: kiểm tra dữ liệu cũ, chỉ giữ SHARE UPDATE EXCLUSIVE: đọc ghi vẫn chạy
ALTER TABLE events VALIDATE CONSTRAINT events_start_time_not_null;

-- Bước c: PostgreSQL 12+ thấy CHECK hợp lệ đã chứng minh không có NULL, nên bỏ qua bước quét
ALTER TABLE events ALTER COLUMN start_time SET NOT NULL;

-- Bước d: CHECK giờ thừa
ALTER TABLE events DROP CONSTRAINT events_start_time_not_null;
```

Mình đã kiểm chứng bước c bằng cách bật `SET client_min_messages = debug1` trước khi chạy (thí nghiệm làm trên một cột thử `hold_minutes` của bảng `seats`, cơ chế y hệt). PostgreSQL in ra:

```
DEBUG:  existing constraints on column "seats.hold_minutes" are sufficient to prove that it does not contain nulls
```

Cùng kỹ thuật `NOT VALID` + `VALIDATE` áp dụng cho **khóa ngoại** mới trên bảng lớn: `ADD CONSTRAINT ... FOREIGN KEY ... NOT VALID`, rồi `VALIDATE CONSTRAINT`.

Lưu ý: với Flyway, đặt bước `VALIDATE` ở **một migration riêng**. Nó là bước chạy lâu trên bảng lớn; nếu nó thất bại, các bước trước vẫn được giữ.

### 7.6. Các thay đổi thường gặp, theo kiểu expand–contract

| Muốn | Bước expand (an toàn ngay) | Bước contract (sau khi code mới đã chạy hết) |
|---|---|---|
| Thêm cột | `ADD COLUMN` (nullable, hoặc default hằng số) | Không cần |
| Xóa cột | Deploy code **không còn đọc/ghi** cột đó (với JPA: bỏ field khỏi entity) | `DROP COLUMN` |
| Đổi tên cột / bảng | Thêm cột / bảng mới, ghi cả hai, backfill | Xóa cái cũ |
| Đổi kiểu cột (`INT` → `BIGINT`) | Cột mới kiểu mới, ghi cả hai, backfill | Xóa cột cũ, (tùy chọn) đổi tên cột mới |
| Thêm `NOT NULL` | `CHECK ... NOT VALID`, `VALIDATE`, `SET NOT NULL` (mục 7.5) | Xóa CHECK |
| Thêm index | `CREATE INDEX CONCURRENTLY` (file riêng) | Không cần |
| Thêm giá trị trạng thái mới, ví dụ `bookings.status` thêm `REFUNDED` | Nới `CHECK` để **chấp nhận** `REFUNDED` trước; deploy code **đọc hiểu** `REFUNDED` | Sau đó mới deploy code **ghi** `REFUNDED` |
| Bớt giá trị trạng thái | Deploy code ngừng ghi giá trị đó; chuyển dữ liệu cũ | Siết `CHECK` |

Dòng "thêm trạng thái" đáng dừng lại: nếu code mới ghi `REFUNDED` trong khi một instance code cũ đọc dòng đó, code cũ có thể nổ ở `BookingStatus.valueOf(...)` hay ở một `switch` không có nhánh cho nó. Quy tắc: **đọc hiểu trước, ghi sau**, ở hai lần deploy khác nhau.

---

## 8. Rollback: khi migration (hoặc code) có vấn đề

### 8.1. Ba thứ khác nhau có thể "lùi"

| Lùi cái gì | Dễ không? |
|---|---|
| **Code** (deploy lại bản trước) | Dễ, nếu schema hiện tại vẫn tương thích với code cũ |
| **Schema** (gỡ cột vừa thêm, khôi phục cột vừa xóa) | Gỡ thứ vừa thêm thì dễ; khôi phục thứ vừa xóa thì **dữ liệu đã mất** |
| **Dữ liệu** (dữ liệu bị migration sửa sai) | Chỉ có backup |

### 8.2. Flyway không tự rollback

Bản miễn phí của Flyway không có lệnh `undo`. Migration undo (tiền tố `U`) chỉ có ở bản trả phí. Và kể cả có undo, một `DROP COLUMN` đã chạy thì undo cũng chỉ tạo lại **cột rỗng**; dữ liệu đã mất. Undo không phải phép màu.

### 8.3. Chiến lược thực tế

1. **Thiết kế để lùi code mà không cần lùi schema.** Đây là lý do số một của expand–contract: ở mọi bước, code phiên bản trước vẫn chạy trên schema hiện tại. Có sự cố thì lùi code (vài phút), schema để nguyên.
2. **Roll forward**: sửa lỗi bằng một migration **mới** (`V11__fix_...`) và deploy tiếp. Nhanh, vì pipeline đã sẵn; được ghi lại trong lịch sử như mọi thay đổi khác. Đây là cách xử lý mặc định cho lỗi schema.
3. **Kịch bản lùi viết tay** cho những migration rủi ro: viết sẵn câu SQL đảo ngược, chạy thử trên staging, để trong runbook ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)). Không cần cho mọi migration, chỉ cho cái đáng sợ.
4. **Khôi phục backup** (hoặc point-in-time recovery: khôi phục về đúng một thời điểm trước sự cố): biện pháp cuối khi dữ liệu bị hỏng. Mất mọi thay đổi hợp lệ sau thời điểm đó (booking của khách!), nên chỉ dùng khi không còn cách nào khác.

| Sự cố | Làm gì |
|---|---|
| Code mới có bug, schema mới chỉ expand | Lùi code. Schema giữ nguyên |
| Migration tạo index sai cột | Roll forward: `V12` xóa index sai, tạo index đúng |
| Migration chạy lâu, khóa bảng | Hủy câu lệnh (`pg_cancel_backend`); với PostgreSQL, migration rollback sạch (mục 5.2). Sửa migration (thêm `lock_timeout`, tách bước) rồi chạy lại |
| Migration xóa nhầm cột còn dữ liệu cần | Khôi phục dữ liệu cột đó từ backup vào một bảng tạm, chép lại. Rồi viết postmortem |

### 8.4. Trước một migration rủi ro

- Đã chạy trên một bản sao dữ liệu **cỡ production** và đo thời gian.
- Có `SET LOCAL lock_timeout`.
- Backup gần nhất **đã được thử khôi phục** (backup chưa từng thử khôi phục thì chưa chắc là backup).
- Chạy lúc ít tải; có người theo dõi; có kịch bản lùi.

---

## 9. Dữ liệu tham chiếu và dữ liệu mẫu

- **Dữ liệu tham chiếu** mà code cần để chạy đúng (danh sách tiền tệ hỗ trợ, các loại vé cố định): thuộc migration, vì mọi môi trường đều cần, kể cả production.
- **Dữ liệu mẫu** cho dev/test (sự kiện Rock Night giả, 200 ghế, vài khách hàng): **không** để trong migration production. Hai cách:
  - Thư mục migration riêng chỉ bật ở profile dev, ví dụ trong `application-dev.properties`: `spring.flyway.locations=classpath:db/migration,classpath:db/dev`.
  - Script seed riêng, hoặc tạo dữ liệu ngay trong code test (Testcontainers ở M4).
- **View và function**: dùng repeatable migration (`R__seat_map_view.sql` với `CREATE OR REPLACE VIEW ...`). Sửa file là Flyway chạy lại nó, không cần tạo file `V` mới cho mỗi lần đổi view.

---

## 10. Flyway và Liquibase

Cùng ý tưởng "chuỗi thay đổi có quản lý", khác cách thể hiện:

| | Flyway | Liquibase |
|---|---|---|
| Viết migration bằng | SQL thuần (hoặc Java) | "Changelog" dạng XML / YAML / JSON / SQL |
| Đơn vị thay đổi | File, định danh bằng phiên bản | Changeset, định danh bằng `id` + `author` + file |
| Bảng lịch sử | `flyway_schema_history` | `DATABASECHANGELOG` (và `DATABASECHANGELOGLOCK` để khóa) |
| Rollback | Bản miễn phí: không | Có lệnh rollback; changeset khai báo được khối rollback |
| Độc lập database | Bạn viết SQL của database cụ thể | Changelog dạng XML/YAML có thể sinh SQL cho nhiều loại DB |
| Hợp với | Team giỏi SQL, một loại DB | Sản phẩm phải chạy trên nhiều loại DB, cần rollback có cấu trúc |

TicketHub chỉ dùng PostgreSQL và mục tiêu là **học SQL thật**, nên chọn Flyway. Chọn một, dùng nhất quán; trộn hai công cụ trên một database là tự chuốc rắc rối.

---

## 11. Luyện tập

Tất cả chạy bằng Docker; viết file vào một thư mục nháp ngoài repo (ví dụ `~/flyway-lab/sql/`).

### 11.0. Chuẩn bị

```bash
docker run -d --name th-pg -e POSTGRES_PASSWORD=x -e POSTGRES_DB=tickethub postgres:16
mkdir -p ~/flyway-lab/sql && cd ~/flyway-lab
```

Chạy Flyway bằng image Docker, dùng chung mạng với container PostgreSQL (nên `localhost` trỏ đúng vào nó):

```bash
docker run --rm --network container:th-pg -v "$PWD/sql:/flyway/sql" flyway/flyway:10-alpine \
  -url=jdbc:postgresql://localhost:5432/tickethub -user=postgres -password=x migrate
```

Thay `migrate` bằng `info`, `validate`, `repair` khi bài yêu cầu. Trên Git Bash cho Windows, nếu đường dẫn bị đổi sai, đặt `MSYS_NO_PATHCONV=1` trước lệnh `docker run`. Flyway sẽ in một cảnh báo về việc để migration trong thư mục `sql`; bỏ qua được. Mở thêm một terminal `docker exec -it th-pg psql -U postgres -d tickethub` để xem kết quả.

### 11.1. Các bài

| Bài | Việc | Kết quả mong đợi |
|---|---|---|
| 1 | Tạo V1, V2 (mục 3.2), `migrate`, rồi `SELECT * FROM flyway_schema_history;` và `info` | 2 dòng, `success = t`; `info` hiện cột State là `Success` |
| 2 | Thêm một comment vào V2, chạy `validate`. Rồi bỏ comment, đổi file sang CRLF, `validate` lần nữa | Lần 1: `checksum mismatch for migration version 2`. Lần 2: `Successfully validated` |
| 3 | Chèn một sự kiện vào `events`. Viết V3 tạo bảng `holds` **và** thêm cột `max_seats_per_hold INT NOT NULL` vào `events` trong cùng file. `migrate` | Lỗi `23502 ... contains null values`; bảng `holds` **không** tồn tại; lịch sử vẫn chỉ có 1, 2 |
| 4 | Sửa cho đúng: V3 chỉ tạo `holds`; V4 thêm cột với `DEFAULT 8` và `CHECK` 1–20. `migrate` | Áp dụng V3, V4; sự kiện cũ có `max_seats_per_hold = 8` |
| 5 | Tái hiện hàng chờ khóa (mục 6.2) bằng ba terminal `psql`. Sau đó làm lại với `SET lock_timeout = '1s';` trước câu `ALTER` | Lần 1: SELECT ở terminal 3 chờ đến khi terminal 1 commit. Lần 2: ALTER lỗi `lock timeout`, SELECT chạy ngay |
| 6 | Viết V5 tạo index `(event_id, status)` trên `seats` bằng `CONCURRENTLY`. Chạy **không có**, rồi **có** `-postgresql.transactional.lock=false` | Không có cờ: Flyway treo (Ctrl+C, rồi dọn index `INVALID`). Có cờ: `[non-transactional]`, thành công |
| 7 | Lên kế hoạch expand–contract (bằng chữ và SQL) để đổi `bookings.total_amount BIGINT` (tiền VND tính bằng đồng) thành `total NUMERIC(14,2)` kèm cột `currency CHAR(3)` để hỗ trợ USD | Xem lời giải |
| 8 | Tạo `V2_5__add_venue.sql` sau khi đã có V3, V4. `migrate`. Rồi xử lý theo hai cách: đổi số, và `-outOfOrder=true` | Lỗi `Detected resolved migration not applied to database: 2.5.`; đổi thành V6 thì chạy được |

### 11.2. Quy tắc tự học

- Mắc kẹt quá 20 phút thì mở **gợi ý**. Vẫn kẹt thì mới mở **lời giải**.
- Làm hỏng database thử thì cứ xóa đi làm lại: `docker rm -f th-pg` rồi chạy lại lệnh chuẩn bị. Đây chính là lợi ích của migration: dựng lại từ đầu chỉ mất vài giây.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 2:** đổi sang CRLF bằng `unix2dos V2__create_seats.sql` nếu có, hoặc mở file trong editor và đổi kiểu xuống dòng ở thanh trạng thái.
- **Bài 3:** nhớ chèn sự kiện **trước** khi chạy migration lỗi; với bảng rỗng, lỗi không xảy ra (mục 5.3).
- **Bài 5:** terminal 1 dùng `BEGIN; SELECT count(*) FROM seats;` và **chưa** commit. Đọc lại mục 6.2.
- **Bài 6:** khi Flyway treo, mở `psql` chạy `SELECT pid, state, wait_event FROM pg_stat_activity WHERE datname = 'tickethub';`. Sau khi Ctrl+C, xem `\d seats` để thấy chữ `INVALID`. Nếu phiên `CREATE INDEX` vẫn còn chạy sau Ctrl+C, dừng nó bằng `SELECT pg_cancel_backend(<pid>);`.
- **Bài 7:** làm theo dòng "Đổi kiểu cột" ở bảng mục 7.6. Đừng quên cột `currency` cần giá trị cho các dòng cũ.

</details>

<details>
<summary>🔑 Lời giải Bài 4</summary>

```sql
-- V3__create_holds.sql
CREATE TABLE holds (
  id          UUID        PRIMARY KEY,
  event_id    BIGINT      NOT NULL REFERENCES events (id),
  customer_id TEXT        NOT NULL,
  expires_at  TIMESTAMPTZ NOT NULL,
  status      VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE', 'CONFIRMED', 'EXPIRED'))
);
```

```sql
-- V4__add_max_seats_per_hold.sql
ALTER TABLE events
  ADD COLUMN max_seats_per_hold INT NOT NULL DEFAULT 8
  CONSTRAINT ck_events_max_seats_per_hold CHECK (max_seats_per_hold BETWEEN 1 AND 20);
```

Vì sao tách hai file: hai thay đổi không liên quan nhau (mục 3.1), và nếu V4 lỗi thì bảng `holds` vẫn được giữ. Vì sao câu V4 rẻ: default là hằng số, PostgreSQL 11+ không viết lại bảng (mục 6.4). Mọi sự kiện cũ nhận giá trị 8, và 8 thỏa `CHECK`.

</details>

<details>
<summary>🔑 Lời giải Bài 7</summary>

Mục tiêu: `bookings.total_amount BIGINT` (đồng) → `total NUMERIC(14,2)` + `currency CHAR(3)`. Đổi kiểu tại chỗ (`ALTER COLUMN ... TYPE NUMERIC`) viết lại cả bảng và làm code cũ (đọc `long` từ `total_amount`) gãy, nên đi theo expand–contract:

| Bước | Migration | Code |
|---|---|---|
| 1. Expand | `V13`: `ALTER TABLE bookings ADD COLUMN total NUMERIC(14,2), ADD COLUMN currency CHAR(3) NOT NULL DEFAULT 'VND';` | Ghi cả `total_amount` lẫn `total`; vẫn đọc `total_amount` |
| 2. Backfill | Script/job theo lô: `UPDATE bookings SET total = total_amount WHERE id IN (SELECT id FROM bookings WHERE total IS NULL ORDER BY id LIMIT 1000);` lặp đến 0 dòng | (không đổi) |
| 3. Siết | `V14`: `CHECK (total IS NOT NULL) NOT VALID`; `V15`: `VALIDATE CONSTRAINT`, `SET NOT NULL`, xóa CHECK | Đọc `total` + `currency` (map sang `Money`) |
| 4. Ngừng ghi cũ | | Chỉ ghi `total`, `currency` |
| 5. Contract | `V16`: `ALTER TABLE bookings DROP COLUMN total_amount;` | |

Ghi chú:
- `currency ... DEFAULT 'VND'` là hằng số nên bước 1 không viết lại bảng, và mọi booking cũ (đều là VND) có ngay giá trị đúng.
- Nếu bảng `bookings` còn nhỏ (M3), bước 2–3 gộp vào một migration là chấp nhận được; ghi lý do trong PR.
- Chỉ bắt đầu bán vé USD (ghi `currency = 'USD'`) **sau** bước 4, khi không còn instance nào đọc `total_amount`: cột đó không biểu diễn được tiền USD có phần lẻ, và code cũ sẽ hiểu sai đơn vị.

</details>

<details>
<summary>🔑 Đáp án Bài 8</summary>

- **Đổi số:** `git mv V2_5__add_venue.sql V6__add_venue.sql` (hoặc số tiếp theo còn trống), chạy `migrate`. Đây là cách nên dùng.
- **`-outOfOrder=true`:** Flyway chạy `2.5` dù DB đã ở phiên bản 4, và ghi nó vào lịch sử với `installed_rank` lớn nhất. Hệ quả: thứ tự áp dụng trên DB này (1, 2, 3, 4, 2.5) khác thứ tự trên một DB dựng mới (1, 2, 2.5, 3, 4). Nếu 2.5 và 3, 4 không đụng cùng đối tượng thì vô hại; nếu có thì hai môi trường có thể ra hai schema khác nhau. Chỉ bật khi hiểu rõ điều đó.

</details>

---

## 12. Áp dụng vào TicketHub (M3)

M3 trong [roadmap](../../SWE-Roadmap.md) yêu cầu sản phẩm "OpenAPI spec, migration". Phần này đi qua các quyết định; schema chi tiết bạn tự viết, rồi đối chiếu với lời giải tham khảo ở cuối.

### 12.1. Quyết định 1: công cụ và vị trí

- Flyway (mục 10), `flyway-core` + `flyway-database-postgresql`.
- File trong `src/main/resources/db/migration/`, tên `V<số>__<mô_tả_snake_case>.sql`, số tuần tự.
- `spring.jpa.hibernate.ddl-auto=validate`.

### 12.2. Quyết định 2: các bảng M3

Dựa trên [class diagram](../../architecture/class-diagram-m0.md) và [G4.07](07-locking-db.md):

| Migration | Nội dung | Lưu ý thiết kế |
|---|---|---|
| V1 | `events` | `TIMESTAMPTZ` cho `starts_at` |
| V2 | `seats` | `UNIQUE (event_id, code)`, `CHECK` trạng thái, `version` |
| V3 | `holds`; thêm `seats.hold_id`, `seats.hold_expires_at` | `hold_expires_at` lặp lại `holds.expires_at` để câu `UPDATE` có điều kiện chỉ cần một bảng (G4.07, mục 4.6). Lặp dữ liệu có chủ đích thì phải ghi lại lý do |
| V4 | `bookings`, `tickets` | `UNIQUE (hold_id)` trên `bookings` (xác nhận idempotent); partial unique index một vé `VALID` mỗi ghế |
| V5 | Index phục vụ truy vấn sơ đồ ghế ([G4.05](05-index.md)) | File riêng; dùng `CONCURRENTLY` nếu muốn tập thói quen (nhớ mục 6.5) |

Quy tắc bổ sung: ID theo các value object của M0 (`EventId`, `HoldId`, `BookingId`). `HoldId`, `BookingId` sinh ở app nên dùng `UUID`; `events`, `seats` dùng identity tự tăng. Tiền dùng `NUMERIC(14,2)` + `currency CHAR(3)`, khớp với `Money` (`BigDecimal` + `Currency`); không dùng `REAL`/`DOUBLE PRECISION`.

### 12.3. Quyết định 3: ai được sửa schema

Chỉ Flyway. Không ai `ALTER` tay trên staging hay production, kể cả "chỉ một cột nhỏ". Nếu buộc phải sửa nóng trong sự cố, sau đó **viết ngay migration tương ứng** để mọi môi trường khớp lại, và ghi vào postmortem.

### 12.4. Quyết định 4: migration chạy lúc nào

| Phương án | Ưu | Nhược |
|---|---|---|
| **Lúc app khởi động** (mặc định Spring Boot) | Không cần bước riêng; Flyway tự khóa để nhiều instance không chạy trùng | Migration dài làm app khởi động chậm, health check có thể giết instance giữa chừng |
| Bước riêng trong pipeline, trước khi deploy code (CLI/Docker/Maven plugin) | Tách rõ "đổi schema" và "đổi code"; thấy lỗi migration trước khi đụng tới app; app chạy với quyền database hẹp hơn | Thêm một bước trong pipeline |

M3: chạy lúc khởi động, đơn giản. M5 ([G6.02](../gd6-devops/02-ci-cd.md)): cân nhắc tách thành bước riêng. Dù cách nào, migration phải theo expand–contract để chạy được trước code mới.

### 12.5. Quyết định 5: test

| # | Test | Bắt lỗi gì |
|---|---|---|
| 1 | Testcontainers PostgreSQL rỗng, chạy toàn bộ migration, rồi khởi động context Spring với `ddl-auto=validate` | Lỗi cú pháp; entity lệch schema |
| 2 | Dựng DB ở phiên bản trước (Flyway có cấu hình `target` để dừng ở một phiên bản), chèn dữ liệu mẫu, rồi chạy migration mới | Lỗi chỉ lộ ra khi có dữ liệu (mục 5.3) |
| 3 | Sau migration, kiểm tra ràng buộc: chèn hai vé `VALID` cho một ghế phải lỗi `23505`; chèn `status = 'FOO'` phải lỗi `CHECK` | Ràng buộc bị quên hoặc viết sai |
| 4 | CI: không có hai file cùng số phiên bản, và không file migration nào đã có trên `main` bị sửa | Mục 4 |

### 12.6. Checklist review một PR có migration

```markdown
### Migration
- [ ] Tên file đúng quy ước, số tiếp theo, không trùng
- [ ] Không sửa file migration đã có trên main
- [ ] Một file = một thay đổi logic
- [ ] Code phiên bản trước có chạy được trên schema mới không? (expand–contract)
- [ ] Có câu nào lấy ACCESS EXCLUSIVE trên bảng nóng (seats, holds)? Đã có SET LOCAL lock_timeout chưa?
- [ ] Có câu nào viết lại cả bảng (đổi kiểu, default volatile)? Bảng lớn cỡ nào?
- [ ] CREATE INDEX trên bảng có tải: đã dùng CONCURRENTLY, ở file riêng?
- [ ] Ràng buộc mới trên bảng lớn: NOT VALID + VALIDATE?
- [ ] Đã chạy trên DB có dữ liệu mẫu, không chỉ DB rỗng?
- [ ] Nếu phải lùi: lùi code được không? Có cần kịch bản lùi viết tay không?
```

<details>
<summary>🔑 Lời giải tham khảo: V3–V5 cho TicketHub M3 (chỉ mở sau khi tự làm)</summary>

```sql
-- V3__create_holds.sql
CREATE TABLE holds (
  id          UUID        PRIMARY KEY,
  event_id    BIGINT      NOT NULL REFERENCES events (id),
  customer_id TEXT        NOT NULL,
  expires_at  TIMESTAMPTZ NOT NULL,
  status      VARCHAR(10) NOT NULL DEFAULT 'ACTIVE'
              CONSTRAINT ck_holds_status CHECK (status IN ('ACTIVE', 'CONFIRMED', 'EXPIRED'))
);

-- Lặp expires_at trên seats có chủ đích: câu UPDATE giữ ghế có điều kiện chỉ đọc một bảng (G4.07).
ALTER TABLE seats
  ADD COLUMN hold_id         UUID REFERENCES holds (id),
  ADD COLUMN hold_expires_at TIMESTAMPTZ;
```

```sql
-- V4__create_bookings_and_tickets.sql
CREATE TABLE bookings (
  id          UUID          PRIMARY KEY,
  hold_id     UUID          NOT NULL REFERENCES holds (id),
  event_id    BIGINT        NOT NULL REFERENCES events (id),
  customer_id TEXT          NOT NULL,
  total       NUMERIC(14,2) NOT NULL CONSTRAINT ck_bookings_total CHECK (total >= 0),
  currency    CHAR(3)       NOT NULL DEFAULT 'VND',
  status      VARCHAR(10)   NOT NULL DEFAULT 'CONFIRMED'
              CONSTRAINT ck_bookings_status CHECK (status IN ('CONFIRMED', 'CANCELLED')),
  created_at  TIMESTAMPTZ   NOT NULL,
  CONSTRAINT uq_bookings_hold UNIQUE (hold_id)          -- một hold chỉ thành một booking
);

CREATE TABLE tickets (
  id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code       TEXT       NOT NULL CONSTRAINT uq_tickets_code UNIQUE,   -- mã in QR sau này
  booking_id UUID       NOT NULL REFERENCES bookings (id),
  seat_id    BIGINT     NOT NULL REFERENCES seats (id),
  status     VARCHAR(5) NOT NULL DEFAULT 'VALID'
             CONSTRAINT ck_tickets_status CHECK (status IN ('VALID', 'VOID'))
);

-- Lớp phòng thủ cuối chống bán trùng (G4.07, mục 6)
CREATE UNIQUE INDEX uq_tickets_one_valid_per_seat ON tickets (seat_id) WHERE status = 'VALID';
```

```sql
-- V5__index_seats_event_status.sql   (file riêng: CONCURRENTLY không chạy trong transaction)
CREATE INDEX CONCURRENTLY idx_seats_event_status ON seats (event_id, status);
```

Đối chiếu với bản của bạn:

- Bạn có đặt tên cho mọi ràng buộc không (mục 3.2)?
- `created_at` không có `DEFAULT now()`: thời gian đến từ `Clock` của app, đúng nguyên tắc "thời gian được truyền vào" của M0. Đặt default ở DB cũng được, nhưng khi đó test không điều khiển được giá trị.
- `uq_bookings_hold` là thứ giúp SEAT-04 (xác nhận hai lần không tạo hai booking) đúng kể cả khi hai request xác nhận đến cùng lúc ([G4.12](12-idempotency-retry.md)).
- Index ở V5 có thật sự cần không? Trả lời bằng `EXPLAIN ANALYZE` truy vấn sơ đồ ghế ([G4.05](05-index.md)): `UNIQUE (event_id, code)` ở V2 đã tạo một index bắt đầu bằng `event_id`, có thể đã đủ. Đừng thêm index chỉ vì "chắc là cần".
- Nhớ cấu hình `spring.flyway.postgresql.transactional-lock=false` nếu giữ `CONCURRENTLY` (mục 6.5).

</details>

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Sửa file migration đã chạy ở môi trường dùng chung | Môi trường cũ không chạy lại; schema lệch nhau. Flyway chặn bằng checksum | Viết migration mới (mục 4) |
| Dùng `repair` để "cho qua" lỗi checksum khi thay đổi là thật | Lịch sử nói dối về schema | Chỉ `repair` khi thay đổi vô hại và bạn hiểu rõ |
| `ddl-auto=update` ở môi trường thật | Hibernate đoán, không xóa, không đổi tên đúng, không lịch sử | Flyway sửa, Hibernate `validate` |
| Tên file `V2_create_seats.sql` (một dấu gạch) | Flyway không nhận ra migration | `V2__create_seats.sql` |
| Một file làm nhiều việc không liên quan | Khó review, lỗi một phần kéo cả file | Một file, một thay đổi logic |
| Chỉ test migration trên DB rỗng | `NOT NULL` không default, dữ liệu trùng... chỉ lỗi khi có dữ liệu | Test cả "migrate từ phiên bản trước có dữ liệu" |
| `ALTER TABLE` trên bảng nóng không có `lock_timeout` | Hàng chờ khóa chặn cả SELECT (mục 6.2) | `SET LOCAL lock_timeout = '5s'` |
| `CREATE INDEX` thường trên bảng đang có tải | Chặn mọi câu ghi trong lúc dựng index | `CONCURRENTLY`, file riêng |
| `CREATE INDEX CONCURRENTLY IF NOT EXISTS` để "chạy lại an toàn" | Bỏ qua index `INVALID` còn sót | `DROP INDEX CONCURRENTLY IF EXISTS` rồi tạo lại |
| Đổi tên / xóa cột trong một bước | Code đang chạy gãy ngay; không lùi code được | Expand → migrate → contract (mục 7) |
| Backfill hàng triệu dòng trong một câu `UPDATE` | Transaction khổng lồ, khóa nhiều dòng lâu | Chia lô, ngoài Flyway (hoặc ghi rõ vì sao bảng đủ nhỏ) |
| Code mới ghi giá trị trạng thái mới ngay trong lần deploy đầu | Instance cũ đọc không hiểu, nổ | Đọc hiểu trước, ghi sau, hai lần deploy |
| Hai nhánh cùng tạo `V6` | Trùng phiên bản hoặc "chèn vào quá khứ" | Đánh số lại trước khi merge; kiểm tra trong CI |
| Dữ liệu mẫu dev nằm trong migration chính | Rác lên production | Thư mục riêng theo profile, hoặc seed trong test |

---

## 14. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Flyway biết migration nào cần chạy bằng cách nào? Vì sao không được sửa migration đã chạy?</summary>

Flyway giữ bảng `flyway_schema_history` trong chính database, mỗi dòng ghi một migration đã áp dụng cùng checksum nội dung file. Khi chạy, nó so danh sách file với bảng này, validate checksum, rồi chạy các file chưa có theo thứ tự phiên bản, mỗi file trong một transaction cùng với dòng lịch sử (trên database hỗ trợ DDL trong transaction như PostgreSQL). Không được sửa migration đã chạy vì các môi trường đã áp dụng bản cũ sẽ không chạy lại bản mới: schema giữa các môi trường lệch nhau âm thầm. Checksum mismatch là cơ chế phát hiện đúng lỗi đó.

</details>

<details>
<summary><b>Q2.</b> Làm thế nào để đổi tên một cột trên production mà không downtime?</summary>

Expand–contract qua nhiều lần deploy: thêm cột mới (nullable), code ghi cả hai cột và đọc cột cũ; backfill theo lô; code đọc cột mới; thêm `NOT NULL` an toàn (`CHECK ... NOT VALID`, `VALIDATE`, `SET NOT NULL`); code ngừng ghi cột cũ; cuối cùng xóa cột cũ. Ở mọi bước, phiên bản code trước vẫn chạy được trên schema hiện tại, nên rolling deploy không lỗi và lùi code được bất cứ lúc nào. Ghi điểm thêm nếu nhắc tới `lock_timeout` cho các câu `ALTER`.

</details>

<details>
<summary><b>Q3.</b> Một câu ALTER TABLE chỉ sửa metadata, chạy trong 1 ms. Nó có thể gây sự cố không?</summary>

Có. Hầu hết `ALTER TABLE` cần khóa `ACCESS EXCLUSIVE`. Nếu đang có một transaction dài giữ khóa trên bảng (kể cả chỉ là SELECT), ALTER phải chờ, và trong lúc chờ, các yêu cầu khóa mới trên bảng (kể cả SELECT) xếp hàng sau nó. Một câu 1 ms biến thành sự cố kéo dài bằng transaction dài nhất đang chạy. Phòng bằng `lock_timeout` trong migration để bỏ cuộc sớm, và giới hạn transaction treo bằng `idle_in_transaction_session_timeout`.

</details>

<details>
<summary><b>Q4.</b> Chiến lược rollback của bạn cho database migration là gì?</summary>

Thiết kế để không phải lùi schema: theo expand–contract, mọi migration tương thích với code phiên bản trước, nên sự cố thì lùi code. Lỗi trong chính migration thì roll forward bằng migration mới. Migration rủi ro có kịch bản lùi viết tay, đã chạy thử trên staging. Mất dữ liệu thì khôi phục từ backup/point-in-time recovery, biện pháp cuối vì mất các thay đổi hợp lệ sau đó. Flyway miễn phí không có undo, và undo cũng không lấy lại được dữ liệu đã xóa.

</details>

<details>
<summary><b>Q5.</b> Migration chạy lúc app khởi động hay là bước riêng trong pipeline? Nhiều instance khởi động cùng lúc thì sao?</summary>

Cả hai đều dùng được. Lúc khởi động thì đơn giản; Flyway lấy khóa (advisory lock trên PostgreSQL) nên chỉ một instance chạy migration, các instance khác chờ rồi thấy không còn gì để làm. Nhược điểm: migration dài làm chậm khởi động, health check có thể giết instance. Bước riêng trong pipeline tách rõ đổi schema và đổi code, cho phép app chạy với quyền database hẹp hơn. Dù chọn cách nào, migration phải tương thích ngược, vì nó luôn chạy **trước** khi code mới phục vụ hết lưu lượng.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- Quản lý phiên bản **chuỗi thay đổi**, không phải trạng thái cuối. Flyway ghi lịch sử trong `flyway_schema_history`, kèm checksum.
- `V<số>__<mô tả>.sql`, hai dấu gạch dưới; `R__` cho view/function.
- Không sửa migration đã chạy ở môi trường dùng chung; viết migration mới.
- PostgreSQL có DDL trong transaction: migration lỗi giữa chừng rollback sạch. Test migration với dữ liệu, không chỉ DB rỗng.
- `ALTER TABLE` lấy `ACCESS EXCLUSIVE`; hàng chờ khóa có thể chặn cả SELECT. Luôn `SET LOCAL lock_timeout` cho bảng nóng.
- Biết câu nào viết lại bảng (đổi kiểu, default volatile); `CREATE INDEX CONCURRENTLY` (file riêng, coi chừng index `INVALID` và khóa transactional của Flyway); `NOT VALID` + `VALIDATE`.
- Expand → migrate → contract để code cũ và mới cùng chạy được; rollback chủ yếu bằng lùi code và roll forward.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Bảng lịch sử của Flyway tên gì, lưu gì quan trọng nhất? | `flyway_schema_history`; phiên bản và checksum của mỗi migration đã chạy |
| Thêm comment vào migration đã chạy thì sao? | Checksum mismatch, validate thất bại |
| Đổi LF sang CRLF thì sao? | Không sao, Flyway chuẩn hóa xuống dòng |
| Migration lỗi giữa chừng trên PostgreSQL để lại gì? | Không gì cả: rollback cả file, không có dòng lịch sử |
| `ADD COLUMN ... NOT NULL DEFAULT 0` trên PostgreSQL 11+ có viết lại bảng không? | Không |
| `ALTER COLUMN ... TYPE BIGINT` từ `INT`? | Có viết lại bảng |
| Vì sao SELECT bị chặn bởi một ALTER đang **chờ**? | Hàng chờ khóa: yêu cầu `ACCESS EXCLUSIVE` đang chờ chặn yêu cầu mới xung đột đến sau |
| `CREATE INDEX CONCURRENTLY` lỗi giữa chừng để lại gì? | Index `INVALID`; phải `DROP INDEX CONCURRENTLY` |
| Ba bước thêm `NOT NULL` an toàn? | `CHECK ... NOT VALID` → `VALIDATE CONSTRAINT` → `SET NOT NULL` (rồi xóa CHECK) |
| Thêm giá trị trạng thái mới theo thứ tự nào? | Cho phép và đọc hiểu trước, ghi sau |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao đội thợ sửa nhà không được tẩy xóa trang cũ trong sổ nhật ký thi công, và vì sao muốn chuyển văn phòng thì phải thuê nhà mới trước khi trả nhà cũ?"** Nếu bạn nối được hai hình ảnh đó với checksum và expand–contract, là bạn đã hiểu bài.

### 15.4. Luyện thêm

| Việc | Liên hệ |
|---|---|
| Đọc trang tài liệu `ALTER TABLE` của PostgreSQL, tìm đoạn nói mỗi dạng lệnh lấy khóa mức nào | Mục 6 |
| Viết một repeatable migration `R__seat_map_view.sql` tạo view đếm ghế theo trạng thái cho mỗi sự kiện; sửa view và quan sát Flyway chạy lại nó | Mục 9 |
| Thêm vào CI một bước `git diff --name-status origin/main -- src/main/resources/db/migration`, báo lỗi nếu có dòng bắt đầu bằng `M` (sửa file cũ) | Mục 12.5 |

## Đọc thêm

- Tài liệu Flyway (documentation.red-gate.com/flyway): các trang về migration versioned/repeatable, quy ước đặt tên, `validate`, `repair`, `outOfOrder`, và cấu hình riêng cho PostgreSQL (`postgresql.transactional.lock`).
- Tài liệu PostgreSQL: trang lệnh **`ALTER TABLE`** (phần Notes nói khi nào bảng bị viết lại và mức khóa), trang **`CREATE INDEX`** (mục *Building Indexes Concurrently*), chương *Concurrency Control → Explicit Locking* (bảng xung đột khóa bảng).
- Scott Ambler & Pramod Sadalage, *Refactoring Databases: Evolutionary Database Design*: nguồn gốc của các mẫu đổi schema theo từng bước có giai đoạn chuyển tiếp.
- Martin Fowler & Pramod Sadalage, bài "Evolutionary Database Design" trên martinfowler.com.
- Martin Kleppmann, *Designing Data-Intensive Applications*, chương 4 "Encoding and Evolution": tương thích xuôi và ngược khi code cũ và mới cùng chạy.
