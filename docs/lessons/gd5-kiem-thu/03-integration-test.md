# G5.03 — Integration test với Testcontainers

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3, M4) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 2–3 giờ (cần Docker) |
| **Cần biết trước** | [G5.01 Unit test](01-unit-test.md) · [G4.06 Transaction](../gd4-backend/06-transaction.md) · [G4.07 Locking trong database](../gd4-backend/07-locking-db.md) · [G6.01 Docker](../gd6-devops/01-docker.md) (chạy được `docker run`) |
| **Dùng cho** | **M3**: repository JDBC, migration, giữ ghế bằng Redis TTL · **M4**: "unit + integration test; test 100 người mua cùng 1 ghế" ([Roadmap](../../SWE-Roadmap.md)) |
| **Roadmap** | GĐ5 — Integration test (Testcontainers) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** vì sao có những lỗi mà unit test với repository trong bộ nhớ **không bao giờ** bắt được, bằng một thí nghiệm bán trùng ghế trên PostgreSQL thật.
2. **Mô tả** Testcontainers làm gì từ lúc test bắt đầu tới lúc container bị xóa: Docker, Ryuk, cổng ngẫu nhiên, chiến lược chờ.
3. **Viết và chạy** một integration test JDBC với PostgreSQL trong Testcontainers 2.0.5, tách khỏi unit test bằng Maven Failsafe.
4. **Chọn** cách cô lập dữ liệu giữa các test và cách dùng lại container, biết đánh đổi của từng cách.
5. **Viết** test đồng thời "100 người cùng giữ ghế A1" trên database thật mà không nuốt mất lỗi.
6. **Quyết định** một hành vi nên được kiểm tra ở tầng unit hay integration, và giải thích bằng chi phí đo được.

## Bản đồ bài học

```
 1. Bài toán: lỗi ở chỗ nối ──► 2. Các cách ngây thơ ──► 3. Integration test là gì, test gì ở đâu
                                                                   │
                                                                   ▼
 6. Cô lập dữ liệu ◄── 5. Viết IT đầu tiên + Failsafe ◄── 4. Bên trong Testcontainers
        │
        ▼
 7. Test đồng thời trên DB thật ──► 8. Spring Boot ở M3 ──► 9. Redis, HTTP ngoài, việc bất đồng bộ
                                                                   │
 13. Sai lầm ◄── 12. Áp dụng M3/M4 ◄── 11. Luyện tập ◄── 10. Kim tự tháp: đánh đổi thật
        │
        ▼
 14. Phỏng vấn ──► 15. Ôn tập
```

---

## 1. Bài toán: lỗi nằm ở chỗ nối

### 1.1. Tình huống

M3: TicketHub thành web API, dữ liệu chuyển từ `HashMap` sang PostgreSQL. Domain `Seat` giữ nguyên, vẫn có 75+ unit test xanh. Bạn viết một repository JDBC, và use case giữ ghế làm việc rất tự nhiên:

1. Đọc trạng thái ghế A1 từ database.
2. Nếu `AVAILABLE` thì ghi `HELD`.

Unit test của use case dùng repository trong bộ nhớ: xanh. Rock Night mở bán lúc 20:00, 100 người cùng bấm "giữ A1" trong cùng một giây.

### 1.2. Thí nghiệm thật

Mình đã dựng đúng tình huống này trên **PostgreSQL 17 thật** (trong Testcontainers, mục 5): 100 luồng, mỗi luồng một kết nối riêng, cùng xuất phát nhờ một `CountDownLatch`, cùng giữ ghế A1. Lặp 20 vòng, mỗi vòng một sự kiện mới. Số người "giữ được" A1 ở mỗi vòng:

```
Cách ngây thơ (SELECT rồi UPDATE):
  [18, 16, 39, 13, 33, 5, 50, 63, 51, 9, 30, 5, 21, 47, 100, 14, 16, 5, 72, 18]

Một câu UPDATE có điều kiện (... WHERE status = 'AVAILABLE'):
  [1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1]
```

Với cách ngây thơ, **không vòng nào** chỉ có 1 người thắng. Có vòng **cả 100 người** đều được báo "giữ thành công" cùng một ghế. Còn với câu `UPDATE` có điều kiện, database bảo đảm đúng một người thắng, 20/20 vòng.

Điều quan trọng: **không unit test nào ở M0 phát hiện được chuyện này**. Repository trong bộ nhớ không có transaction, không có kết nối song song, không có mức cô lập (isolation level). Lỗi không nằm trong domain, cũng không nằm trong SQL đứng riêng; nó nằm ở **chỗ nối** giữa code của bạn và cách PostgreSQL xử lý các câu lệnh đồng thời ([G4.06](../gd4-backend/06-transaction.md), [G4.07](../gd4-backend/07-locking-db.md)).

### 1.3. Những lỗi khác chỉ sống ở chỗ nối

| Loại lỗi | Ví dụ ở TicketHub M3 | Unit test với fake có bắt được? |
|---|---|---|
| SQL sai cú pháp hoặc sai tên cột | `SELECT seat_code` trong khi cột tên `code` | Không: fake không chạy SQL |
| Mapping sai | Đọc `status` ra `String` rồi `SeatStatus.valueOf` gặp giá trị lạ | Không |
| Ràng buộc trong database | `PRIMARY KEY (event_id, code)`, `CHECK (status IN (...))` | Không: fake không có ràng buộc |
| Migration | Flyway V3 thêm cột `NOT NULL` không có giá trị mặc định | Không |
| Đồng thời và transaction | Mục 1.2 | Không |
| Thời gian và múi giờ | Cột `timestamp` (không múi giờ) so với `timestamptz` | Không |
| Cấu hình | Sai URL, thiếu driver, pool quá nhỏ | Không |

**Integration test** sinh ra cho đúng những lỗi này.

---

## 2. Các cách "ngây thơ" để test với database

| Cách | Ý tưởng | Vì sao không đủ |
|---|---|---|
| **Mock repository** | Thay repository bằng mock | Không có SQL nào chạy. Đó là unit test của use case, không phải test của repository |
| **Database nhúng H2** ở "chế độ tương thích PostgreSQL" | Database viết bằng Java, chạy trong bộ nhớ, nhanh | **Đây không phải PostgreSQL.** Chế độ tương thích chỉ bắt chước phần cú pháp phổ biến; tính năng riêng (JSONB và các toán tử của nó, `SKIP LOCKED`, cách khóa và isolation cụ thể, mã lỗi SQLSTATE) có thể không có hoặc chạy khác. Test xanh trên H2 không nói gì chắc chắn về production |
| **Một database dùng chung** cho cả nhóm | Mọi người trỏ test vào một server | Dữ liệu test của người này phá test của người kia; CI không với tới được; ai đó sửa schema là mọi người đỏ |
| **Tự cài PostgreSQL trên máy** | Cài bản thật, test trỏ vào `localhost:5432` | Mỗi máy một phiên bản; phải nhớ bật, nhớ dọn dữ liệu; CI phải cài riêng |
| **Testcontainers** | Mỗi lần chạy test, khởi động một PostgreSQL thật, sạch, đúng phiên bản, trong Docker; xong thì xóa | ✅ Chi phí: cần Docker, chậm hơn unit test vài giây |

---

## 3. Integration test là gì? Test gì ở tầng nào?

### 3.1. Ví dụ đời thường

Một hãng xe đã thử từng linh kiện trên bàn (unit test). Bây giờ họ lắp **động cơ vào khung xe** và nổ máy **trên giá thử**, chưa lái ra đường. Họ kiểm tra: ống dẫn xăng có khớp, dây điện có đúng chân, động cơ có rung làm lỏng ốc không. Đó là integration test: **một vài bộ phận thật ghép lại**, trong môi trường có kiểm soát.

### 3.2. Định nghĩa

**Integration test** kiểm tra **code của bạn làm việc đúng với một thành phần thật bên ngoài nó**: database, message broker, cache, hệ thống file, hoặc một dịch vụ HTTP (thật hoặc giả lập ở mức giao thức). Nó chậm hơn unit test (giây thay vì mili giây), cần hạ tầng (Docker), nhưng bắt được loại lỗi ở mục 1.3.

Sách *Software Engineering at Google* gọi loại test này là **medium test**: chạy trên một máy, được dùng mạng `localhost`, được dùng database thật.

### 3.3. Ranh giới: cái gì test ở đâu?

Nguyên tắc: **logic test ở tầng unit, chỗ nối test ở tầng integration**. Đừng kiểm tra lại logic ở tầng integration chỉ vì "cho chắc".

| Hành vi ở TicketHub (M3–M4) | Unit | Integration | Lý do |
|---|---|---|---|
| 12 bước chuyển trạng thái ghế | ✅ | | Logic thuần, đã có `SeatTransitionTest` |
| `Money.plus` khác đơn vị tiền | ✅ | | Logic thuần |
| Giữ nhiều ghế là all-or-nothing (trong domain) | ✅ | | Logic của `Event` |
| Giữ nhiều ghế all-or-nothing **khi lưu xuống DB** (lỗi giữa chừng thì rollback) | | ✅ | Transaction là hành vi của database |
| Câu SQL giữ ghế chỉ cho một người thắng | | ✅ | Đồng thời trên database thật (mục 7) |
| Repository lưu rồi đọc lại đúng `Event` | | ✅ | Mapping, SQL |
| Ràng buộc `UNIQUE`, `CHECK` | | ✅ | Chỉ database thật có |
| Migration Flyway chạy được từ đầu | | ✅ | Chạy trên database trống |
| Lượt giữ hết hạn theo TTL của Redis | | ✅ | TTL do Redis thực thi |
| `HoldSeats` gọi repository và `Clock` đúng | ✅ (với fake) | | Logic điều phối |
| `POST /holds` trả 409 khi ghế đã giữ | ✅ (slice test, mục 8) | hoặc ✅ | Mapping HTTP; tùy bạn muốn kiểm tra tới đâu |

---

## 4. Bên trong Testcontainers

### 4.1. Ví dụ đời thường

Phòng thí nghiệm dùng **ống nghiệm dùng một lần**: mỗi thí nghiệm một ống mới, tiệt trùng sẵn, làm xong vứt. Không ai phải rửa ống, không thí nghiệm nào nhiễm bẩn từ thí nghiệm trước. Testcontainers cho bạn "ống nghiệm" là một container PostgreSQL mới tinh cho mỗi lần chạy test.

### 4.2. Testcontainers là gì?

Một thư viện Java (có bản cho nhiều ngôn ngữ khác) điều khiển **Docker** từ trong code test: tạo container, chờ nó sẵn sàng, cho bạn địa chỉ kết nối, rồi xóa nó khi xong. Có module dựng sẵn cho PostgreSQL, MySQL, Redis, Kafka, RabbitMQ...; thứ gì có image Docker thì dùng được qua `GenericContainer`.

### 4.3. Chuyện gì xảy ra, từng bước

Mình đọc bytecode của `org.testcontainers.postgresql.PostgreSQLContainer` (Testcontainers 2.0.5) và chạy thật để kiểm chứng các bước dưới đây:

```
Test bắt đầu (JUnit gặp field @Container static)
 │
 ├─ 1. Kết nối Docker daemon (Docker Desktop trên Windows/macOS, dockerd trên Linux).
 │     Không có Docker → lỗi ngay, test không chạy được.
 │
 ├─ 2. Khởi động container "testcontainers/ryuk" (một lần cho cả JVM).
 │     Ryuk giữ một kết nối tới JVM test. JVM chết (kể cả bị kill) → Ryuk xóa
 │     mọi container mà phiên test này tạo. Không còn container "mồ côi".
 │
 ├─ 3. Kéo image "postgres:17-alpine" nếu máy chưa có (lần đầu có thể mất cả phút).
 │
 ├─ 4. Tạo và chạy container:
 │       biến môi trường POSTGRES_DB=test, POSTGRES_USER=test, POSTGRES_PASSWORD=test
 │       lệnh: postgres -c fsync=off      ← tắt ghi đồng bộ xuống đĩa: nhanh hơn,
 │                                           chấp nhận được vì dữ liệu test vứt đi
 │       cổng 5432 trong container → một cổng NGẪU NHIÊN trên máy (ví dụ 63096)
 │
 ├─ 5. Chờ sẵn sàng: đọc log container tới khi dòng
 │       "database system is ready to accept connections"
 │     xuất hiện HAI lần (tối đa 60 giây).
 │
 ├─ 6. Trả cho test: getJdbcUrl() = "jdbc:postgresql://localhost:63096/test?loggerLevel=OFF"
 │                   getUsername() = "test", getPassword() = "test"
 │
 ├─ 7. Các test chạy, nối tới database qua URL đó.
 │
 └─ 8. Hết class test (hoặc hết JVM): container bị dừng và xóa.
```

Ba chi tiết đáng hiểu kỹ:

- **Vì sao cổng ngẫu nhiên?** Nếu cố định `5432`, nó đụng với PostgreSQL đang chạy sẵn trên máy bạn, hoặc với một bộ test khác chạy song song trên CI. Cổng ngẫu nhiên nghĩa là **đừng bao giờ viết cứng URL**: luôn hỏi container `getJdbcUrl()`.
- **Vì sao chờ dòng log xuất hiện hai lần?** Khi container PostgreSQL chạy lần đầu với thư mục dữ liệu trống, script khởi động của image chạy một server **tạm** để tạo database và user, rồi tắt, rồi mới chạy server **thật**. Dòng "ready to accept connections" in ra một lần cho server tạm và một lần cho server thật. Nếu chỉ chờ lần đầu, test có thể nối vào đúng lúc server tạm đang tắt.
- **Vì sao cần chờ?** Docker báo "container đã chạy" ngay khi process bắt đầu, nhưng PostgreSQL cần vài giây để sẵn sàng. Không có bước chờ, test đầu tiên sẽ lỗi "connection refused" lúc có lúc không (flaky).

### 4.4. Số đo thật

Trên máy mình (Windows, Docker Desktop, image đã có sẵn): khởi động container mất **khoảng 6–16 giây** tùy lần (con số dao động khá nhiều; lần chạy đầu tiên thường chậm nhất). Sau đó mỗi test JDBC chỉ **0,05–0,2 giây**, test 100 luồng **1,6 giây**. Nghĩa là gần như toàn bộ chi phí nằm ở khởi động container, nên **dùng lại container** (mục 6.2) là tối ưu quan trọng nhất.

### 4.5. Phiên bản: cẩn thận với hướng dẫn cũ

Testcontainers **2.x** đổi tên artifact và package so với 1.x. Rất nhiều bài hướng dẫn trên mạng (và bản cũ của bài này) viết cho 1.x:

| | Testcontainers 1.x (cũ) | Testcontainers 2.0.5 (bài này) |
|---|---|---|
| Artifact PostgreSQL | `org.testcontainers:postgresql` | `org.testcontainers:testcontainers-postgresql` |
| Artifact JUnit | `org.testcontainers:junit-jupiter` | `org.testcontainers:testcontainers-junit-jupiter` |
| Class | `org.testcontainers.containers.PostgreSQLContainer<?>` (có generic) | `org.testcontainers.postgresql.PostgreSQLContainer` (không generic) |

Trong 2.0.5, class cũ `org.testcontainers.containers.PostgreSQLContainer` vẫn còn nhưng đã bị đánh dấu **deprecated** (mình đã kiểm tra trong file jar). Khi đọc tài liệu, luôn nhìn phiên bản trước.

---

## 5. Viết integration test đầu tiên

Mọi code trong mục này đã được build và chạy thật bằng Maven với Testcontainers 2.0.5, PostgreSQL JDBC driver 42.7.14, JUnit 6.1.3, AssertJ 3.27.7 và image `postgres:17-alpine`.

### 5.1. Dependency

```xml
<properties>
  <testcontainers.version>2.0.5</testcontainers.version>
  <postgresql.version>42.7.14</postgresql.version>
</properties>

<dependencyManagement>
  <dependencies>
    <!-- junit-bom như pom.xml hiện tại -->
    <dependency>
      <groupId>org.testcontainers</groupId>
      <artifactId>testcontainers-bom</artifactId>
      <version>${testcontainers.version}</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <version>${postgresql.version}</version>
  </dependency>
  <!-- junit-jupiter, assertj-core như hiện tại -->
  <dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>testcontainers-junit-jupiter</artifactId>
    <scope>test</scope>
  </dependency>
  <dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>testcontainers-postgresql</artifactId>
    <scope>test</scope>
  </dependency>
</dependencies>
```

BOM (bill of materials) giữ cho mọi module Testcontainers cùng một phiên bản, giống `junit-bom` mà repo đang dùng ([G1.04](../gd1-cong-cu/04-maven.md)).

### 5.2. Code cần test: một kho ghế JDBC tối giản

Đây là code **cho bài học**, không phải thiết kế repository của M3 (M3 sẽ dùng Spring, migration, `EventRepository`...). Nó đủ nhỏ để thấy rõ chỗ nối:

```java
package lab;

import io.tickethub.domain.SeatCode;
import io.tickethub.domain.SeatStatus;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/** Lưu trạng thái ghế trong PostgreSQL bằng JDBC thuần. Chỉ dùng cho bài học. */
public final class JdbcSeatStore {

  private static final String SCHEMA =
      """
      CREATE TABLE IF NOT EXISTS seats (
        event_id VARCHAR(36) NOT NULL,
        code     VARCHAR(3)  NOT NULL,
        status   VARCHAR(10) NOT NULL CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
        PRIMARY KEY (event_id, code)
      )
      """;

  private final String url;
  private final String user;
  private final String password;

  public JdbcSeatStore(String url, String user, String password) {
    this.url = url;
    this.user = user;
    this.password = password;
  }

  public Connection connect() throws SQLException {
    return DriverManager.getConnection(url, user, password);
  }

  public void createSchema() throws SQLException {
    try (Connection c = connect();
        Statement s = c.createStatement()) {
      s.execute(SCHEMA);
    }
  }

  public void addSeats(String eventId, List<SeatCode> codes) throws SQLException {
    String sql = "INSERT INTO seats (event_id, code, status) VALUES (?, ?, 'AVAILABLE')";
    try (Connection c = connect();
        PreparedStatement ps = c.prepareStatement(sql)) {
      for (SeatCode code : codes) {
        ps.setString(1, eventId);
        ps.setString(2, code.toString());
        ps.addBatch();
      }
      ps.executeBatch();
    }
  }

  public SeatStatus status(String eventId, SeatCode code) throws SQLException {
    String sql = "SELECT status FROM seats WHERE event_id = ? AND code = ?";
    try (Connection c = connect();
        PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setString(1, eventId);
      ps.setString(2, code.toString());
      try (ResultSet rs = ps.executeQuery()) {
        if (!rs.next()) {
          throw new IllegalStateException("Không có ghế " + code);
        }
        return SeatStatus.valueOf(rs.getString("status"));
      }
    }
  }

  /** Giữ ghế bằng MỘT câu UPDATE có điều kiện: database bảo đảm chỉ một người thắng. */
  public boolean tryHold(String eventId, SeatCode code) throws SQLException {
    String sql =
        "UPDATE seats SET status = 'HELD'"
            + " WHERE event_id = ? AND code = ? AND status = 'AVAILABLE'";
    try (Connection c = connect();
        PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setString(1, eventId);
      ps.setString(2, code.toString());
      return ps.executeUpdate() == 1;
    }
  }

  /** Cách ngây thơ: đọc trạng thái rồi mới ghi (check-then-act), hai câu lệnh riêng. */
  public boolean naiveHold(String eventId, SeatCode code) throws SQLException {
    if (status(eventId, code) != SeatStatus.AVAILABLE) {
      return false;
    }
    String sql = "UPDATE seats SET status = 'HELD' WHERE event_id = ? AND code = ?";
    try (Connection c = connect();
        PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setString(1, eventId);
      ps.setString(2, code.toString());
      ps.executeUpdate();
      return true;
    }
  }
}
```

**Vì sao `tryHold` an toàn còn `naiveHold` thì không?** Với `naiveHold`, giữa lúc đọc `AVAILABLE` và lúc ghi `HELD` có một khoảng trống. 100 luồng cùng đọc trong khoảng trống đó, cùng thấy `AVAILABLE`, cùng ghi `HELD`, cùng trả `true`. Với `tryHold`, đọc và ghi nằm trong **một** câu lệnh. Ở mức isolation mặc định của PostgreSQL (READ COMMITTED), khi hai transaction cùng cập nhật một dòng, transaction đến sau **chờ** transaction đầu commit, rồi **kiểm tra lại điều kiện `WHERE`** trên phiên bản mới của dòng. Lúc đó `status` đã là `HELD`, điều kiện sai, `executeUpdate()` trả 0. Chi tiết ở [G4.07](../gd4-backend/07-locking-db.md); bài này chỉ cần biết: **chỉ có database thật mới chứng minh được điều đó**.

### 5.3. Integration test

```java
package lab;

import static io.tickethub.domain.SeatStatus.AVAILABLE;
import static io.tickethub.domain.SeatStatus.HELD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tickethub.domain.SeatCode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class JdbcSeatStoreIT {

  @Container
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:17-alpine")
          .withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=200");

  private static final SeatCode A1 = SeatCode.parse("A1");

  private JdbcSeatStore store;
  private String eventId;

  @BeforeEach
  void setUp() throws SQLException {
    store =
        new JdbcSeatStore(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    store.createSchema();
    eventId = UUID.randomUUID().toString(); // mỗi test một sự kiện riêng, không đụng nhau
    store.addSeats(eventId, List.of(A1, SeatCode.parse("A2")));
  }

  @Test
  void newSeatsAreAvailable() throws SQLException {
    assertThat(store.status(eventId, A1)).isEqualTo(AVAILABLE);
  }

  @Test
  void holdMovesSeatToHeld() throws SQLException {
    boolean held = store.tryHold(eventId, A1);

    assertThat(held).isTrue();
    assertThat(store.status(eventId, A1)).isEqualTo(HELD);
  }

  @Test
  void secondHoldOfSameSeatFails() throws SQLException {
    store.tryHold(eventId, A1);

    boolean again = store.tryHold(eventId, A1);

    assertThat(again).isFalse();
  }

  @Test
  void databaseRejectsUnknownStatus() throws SQLException {
    String sql = "UPDATE seats SET status = 'SOLD' WHERE event_id = ?";
    try (Connection c = store.connect();
        PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setString(1, eventId);
      assertThatThrownBy(ps::executeUpdate)
          .isInstanceOfSatisfying(
              SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("23514"));
    }
  }

  @Test
  void addingSameSeatTwiceViolatesPrimaryKey() {
    assertThatThrownBy(() -> store.addSeats(eventId, List.of(A1)))
        .isInstanceOfSatisfying(
            SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("23505"));
  }

  // onlyOneOfHundredConcurrentHoldsSucceeds: xem mục 7
}
```

Đọc từng phần:

- **`@Testcontainers`** (trên class) bật extension của Testcontainers cho JUnit. Extension này tìm các field có **`@Container`**.
- Field **`static`**: container khởi động **một lần** trước mọi test trong class và dừng sau test cuối. Nếu field không `static`, mỗi test sẽ khởi động một container mới, tức 6 test tốn thêm cả phút.
- **`withCommand(...)`** ghi đè lệnh mặc định. Mình giữ `fsync=off` của mặc định và tăng `max_connections` lên 200 cho test 100 luồng ở mục 7 (PostgreSQL mặc định cho 100 kết nối, trong đó vài kết nối dành cho superuser).
- **`SQLState`** là mã lỗi chuẩn: `23505` là vi phạm `UNIQUE`/khóa chính, `23514` là vi phạm `CHECK` (bảng mã lỗi ở phụ lục "PostgreSQL Error Codes" của tài liệu PostgreSQL). Kiểm tra mã lỗi thay vì kiểm tra câu thông báo, vì câu thông báo đổi theo ngôn ngữ và phiên bản server.
- Hai test ràng buộc (`23505`, `23514`) là ví dụ rõ nhất của "chỉ integration test mới làm được": ràng buộc sống **trong database**.

Kết quả chạy:

```
[INFO] Running lab.JdbcSeatStoreIT
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 9.403 s -- in lab.JdbcSeatStoreIT
```

(Lần chạy đầu tiên của mình mất 18,2 giây, dù image đã có sẵn trên máy; các lần sau khoảng 9–10 giây. Thời gian khởi động Docker thay đổi khá nhiều giữa các lần.)

### 5.4. Tách integration test khỏi unit test: Maven Failsafe

Bạn không muốn chờ 10–20 giây mỗi lần chạy `./mvnw test` trong lúc TDD. Maven có sẵn cách tách:

| | Unit test | Integration test |
|---|---|---|
| Đặt tên | `*Test.java` | `*IT.java` |
| Plugin | `maven-surefire-plugin` | `maven-failsafe-plugin` |
| Mẫu tên mặc định | `**/Test*.java`, `**/*Test.java`, `**/*Tests.java`, `**/*TestCase.java` | `**/IT*.java`, `**/*IT.java`, `**/*ITCase.java` |
| Phase | `test` | `integration-test`, rồi `verify` |
| Lệnh | `./mvnw test` | `./mvnw verify` (chạy cả hai) |

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-failsafe-plugin</artifactId>
  <version>${maven-failsafe-plugin.version}</version>
  <executions>
    <execution>
      <goals>
        <goal>integration-test</goal>
        <goal>verify</goal>
      </goals>
    </execution>
  </executions>
</plugin>
```

**Vì sao Failsafe có hai goal?** Goal `integration-test` chạy test nhưng **không làm build thất bại** ngay cả khi test đỏ; nó chỉ ghi kết quả. Các bước dọn dẹp ở phase `post-integration-test` (ví dụ dừng một server đã khởi động ở `pre-integration-test`) nhờ vậy vẫn chạy. Sau đó goal `verify` đọc kết quả và làm build đỏ nếu có test hỏng. Đó cũng là nguồn gốc tên "fail-safe". Với Testcontainers, container tự dọn, nhưng thói quen dùng `verify` thay cho `integration-test` vẫn đúng.

Lệnh hữu ích: `./mvnw verify -Dit.test=JdbcSeatStoreIT` chỉ chạy một class IT.

> 💬 **Về phiên bản Failsafe:** Surefire và Failsafe được phát hành chung, cùng số phiên bản. Repo đang dùng Surefire 3.6.1, nên khai báo Failsafe cùng 3.6.1. Riêng lần chạy kiểm chứng cho bài này, mình dùng Failsafe 3.5.3 vì máy thử không tải được bản mới; cách cấu hình hai bản giống nhau.

---

## 6. Cô lập dữ liệu và dùng lại container

### 6.1. Dữ liệu giữa các test

Khác với unit test (JUnit tạo đối tượng mới mỗi test), **database thì dùng chung** cho mọi test trong class. Dữ liệu test trước để lại có thể làm test sau đỏ, hoặc tệ hơn, xanh nhầm.

| Cách | Làm thế nào | Ưu | Nhược |
|---|---|---|---|
| **Dữ liệu riêng mỗi test** | Mỗi test dùng một `eventId` ngẫu nhiên (cách của `JdbcSeatStoreIT`) | Nhanh, chạy song song được, giống thực tế (database có nhiều sự kiện) | Phải kỷ luật: test không được hỏi "có bao nhiêu dòng trong bảng" |
| **Dọn bảng** | `TRUNCATE seats` trong `@BeforeEach` | Mỗi test bắt đầu từ trống | Chậm hơn chút; không chạy song song các test cùng bảng được |
| **Rollback transaction** | Spring: `@Transactional` trên test, tự rollback cuối test | Rất nhanh, sạch | Test không bao giờ commit thật, nên **không** dùng được cho test đồng thời (mục 7), cũng không thấy được lỗi chỉ xuất hiện lúc commit (ví dụ ràng buộc trì hoãn) |
| **Container mới mỗi test** | Field `@Container` không `static` | Sạch tuyệt đối | Chậm: mỗi test thêm 6–16 giây |

Với TicketHub, **dữ liệu riêng mỗi test** là mặc định tốt: mỗi test tạo sự kiện của nó. Dùng `TRUNCATE` khi test cần "bảng trống" (ví dụ test danh sách sự kiện).

### 6.2. Dùng lại container giữa nhiều class

`@Container static` giúp một class dùng chung một container. Nhưng khi có 10 class IT, bạn vẫn khởi động 10 container. Mẫu **singleton container** khởi động **một** container cho cả JVM:

```java
/** Singleton container: khởi động MỘT lần cho mọi class IT kế thừa, Ryuk dọn khi JVM kết thúc. */
abstract class PostgresIT {

  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:17-alpine")
          .withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=200");

  static {
    POSTGRES.start();
  }
}

class RaceExperimentIT extends PostgresIT {
  // dùng POSTGRES.getJdbcUrl()...
}
```

Khối `static` chạy một lần khi class `PostgresIT` được nạp. Không có `@Testcontainers`/`@Container` nên không ai dừng container sau từng class; Ryuk xóa nó khi JVM test kết thúc. Mình đã chạy mẫu này (lần đó container khởi động trong 6,2 giây).

Đánh đổi: mọi class IT dùng chung **một** database, nên cô lập dữ liệu (mục 6.1) càng phải nghiêm.

Testcontainers còn có tính năng **reuse** (giữ container sống **giữa các lần chạy** Maven, bật bằng `testcontainers.reuse.enable=true` trong file `~/.testcontainers.properties` và `.withReuse(true)` trên container). Nó tăng tốc lúc phát triển trên máy mình, nhưng container không còn "dùng một lần", dữ liệu cũ có thể còn đó. **Không dùng trên CI.**

> ✅ **Tự kiểm tra 6.** (a) Vì sao `JdbcSeatStoreIT` không cần `TRUNCATE` mà các test vẫn không ảnh hưởng nhau? (b) Một test mới đếm "số ghế `AVAILABLE` trong bảng phải là 2". Nó có vấn đề gì?
> <details><summary>Đáp án</summary>(a) Mỗi test tạo một <code>eventId</code> ngẫu nhiên và chỉ đọc/ghi các dòng của sự kiện đó. (b) Bảng chứa ghế của mọi test đã chạy trước, nên con số phụ thuộc thứ tự chạy. Phải đếm theo <code>event_id</code> của chính test, hoặc dọn bảng trước.</details>

---

## 7. Test đồng thời trên database thật

Đây là test quan trọng nhất của M4 ("test 100 người mua cùng 1 ghế").

### 7.1. Code

```java
@Test
void onlyOneOfHundredConcurrentHoldsSucceeds() throws Exception {
  int wins = race(100);

  assertThat(wins).isEqualTo(1);
  assertThat(store.status(eventId, A1)).isEqualTo(HELD);
}

/** 100 người cùng bấm "giữ A1" đúng một lúc; trả về số người giữ được. */
private int race(int buyers) throws Exception {
  CountDownLatch start = new CountDownLatch(1);
  AtomicInteger wins = new AtomicInteger();
  List<Future<?>> results = new ArrayList<>();
  try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int i = 0; i < buyers; i++) {
      results.add(
          pool.submit(
              () -> {
                start.await();
                if (store.tryHold(eventId, A1)) {
                  wins.incrementAndGet();
                }
                return null;
              }));
    }
    start.countDown();
  }
  for (Future<?> result : results) {
    result.get(); // ném lại lỗi nếu có task hỏng, đừng để lỗi bị nuốt
  }
  return wins.get();
}
```

(Cần thêm các import `java.util.ArrayList`, `java.util.concurrent.CountDownLatch`, `ExecutorService`, `Executors`, `Future`, `java.util.concurrent.atomic.AtomicInteger`.) Mình đã chạy: xanh, 1,6 giây.

### 7.2. Từng chi tiết có lý do

| Chi tiết | Vì sao |
|---|---|
| `CountDownLatch start` | Mọi task **chờ** ở `start.await()` cho tới khi cả 100 đã được tạo, rồi `countDown()` thả tất cả cùng lúc. Không có nó, task đầu có thể xong trước khi task cuối được tạo, và không có cạnh tranh thật |
| `newVirtualThreadPerTaskExecutor()` | Mỗi task một virtual thread, tạo 100 cái rất rẻ ([G0.15](../gd0-nen-tang/15-concurrency.md)) |
| `try (ExecutorService pool = ...)` | `close()` (có từ Java 19) chờ mọi task xong trước khi đi tiếp |
| `submit` một lambda có `return null` | Thành `Callable`, được phép ném checked exception (`SQLException`, `InterruptedException`) |
| **`result.get()` cho từng `Future`** | Nếu một task ném lỗi, lỗi bị **giữ trong `Future`**, không ai thấy. Không gọi `get()`, test có thể **xanh nhầm**: ví dụ 99 task lỗi "too many clients", 1 task thắng, `wins == 1`, test xanh dù hệ thống đang hỏng |
| `max_connections=200` | Mỗi task mở một kết nối; mặc định PostgreSQL không đủ cho 100 kết nối cùng lúc của người dùng thường |

### 7.3. Nói thật: test đồng thời không chứng minh được "không bao giờ"

Một lần xanh nghĩa là **lần đó** không lộ ra race condition. Nó không chứng minh code đúng với mọi cách xen kẽ. Hai cách tăng độ tin cậy:

- **Lặp lại:** `@RepeatedTest(20)` thay cho `@Test`. Thí nghiệm ở mục 1.2 cho thấy cách ngây thơ lộ lỗi ở **mọi** vòng trong 20 vòng, nên với lỗi kiểu này, vài vòng là đủ thấy.
- **Lý luận:** test xác nhận, còn lý do code đúng phải nằm ở thiết kế (một câu `UPDATE` có điều kiện, khóa dòng, version cho optimistic locking). Ghi lý do đó vào PR hoặc ADR.

### 7.4. Một trục trặc thật khi chạy thí nghiệm

Bản đầu tiên của thí nghiệm ở mục 1.2 mở **kết nối mới cho mỗi lệnh SQL** (như `JdbcSeatStore`), nên mỗi vòng cách ngây thơ mở tới khoảng 200 kết nối trong chớp mắt. Trên máy mình (Windows, Docker Desktop), cách đó làm vài kết nối thất bại với `PSQLException: The connection attempt failed` ở tầng socket. Nhờ có `result.get()`, test **đỏ rõ ràng** chứ không xanh nhầm. Cách sửa: mỗi "người mua" mở **sẵn một kết nối** trước khi xuất phát, rồi dùng kết nối đó. Đó cũng là cách ứng dụng thật làm việc: dùng **connection pool** (ở M3, Spring Boot dùng HikariCP) thay vì mở kết nối cho từng câu lệnh. Bài học phụ: integration test còn lộ ra cả vấn đề **môi trường và tài nguyên**, thứ unit test không bao giờ chạm tới.

---

## 8. Ở M3: Spring Boot và Testcontainers

Ở M3, TicketHub dùng Spring Boot ([G4.03](../gd4-backend/03-spring-boot.md)). Spring Boot có tích hợp sẵn với Testcontainers: annotation `@ServiceConnection` đọc URL, user, password từ container và cấu hình `DataSource` cho bạn, không cần viết `spring.datasource.url` bằng tay.

> ⚠️ Đoạn dưới là **phác thảo cho M3, chưa được chạy trong bài này**. Lúc làm M3, đối chiếu với tài liệu của đúng phiên bản Spring Boot bạn dùng.

```java
@SpringBootTest
@Testcontainers
class JdbcEventRepositoryIT {

  @Container
  @ServiceConnection
  static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

  @Autowired EventRepository events;

  @Test
  void savesAndLoadsEventWithSeats() {
    // tạo Event "Rock Night" 3 × 4, lưu, đọc lại theo id,
    // kiểm tra availableCount() == 12 và trạng thái từng ghế
  }
}
```

Khi ứng dụng khởi động trong test, Flyway chạy toàn bộ migration lên database trống trong container, nên test này kiểm tra luôn **migration** ([G4.08](../gd4-backend/08-migration.md)).

Spring còn có các **slice test** chỉ dựng một phần ứng dụng, nhanh hơn `@SpringBootTest`:

| Slice | Dựng gì | Dùng để test |
|---|---|---|
| `@WebMvcTest` | Chỉ tầng web (controller, mapping JSON, validation) | `POST /holds` trả 409 khi use case ném `SeatNotAvailableException`; use case là fake hoặc mock |
| `@JdbcTest`, `@DataJpaTest` | Chỉ tầng truy cập dữ liệu | Repository với Testcontainers |
| `@SpringBootTest` | Cả ứng dụng | Luồng xuyên suốt, ít test |

---

## 9. Ngoài database: Redis, dịch vụ HTTP bên ngoài, việc bất đồng bộ

Các đoạn trong mục này là **phác thảo cho M3**, chưa chạy trong bài.

**Redis TTL (M3: giữ ghế 10 phút bằng Redis).** Dùng `GenericContainer` với image Redis:

```java
@Container
static GenericContainer<?> redis =
    new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine")).withExposedPorts(6379);
// kết nối tới redis.getHost() và redis.getMappedPort(6379)
```

Cẩn thận: TTL của Redis chạy theo **đồng hồ thật của server Redis**, không inject `Clock` được. Test "hết hạn sau 10 phút" vì vậy không thể chờ thật. Cách thường làm: unit test logic với `Clock` giả, còn integration test chỉ kiểm tra **TTL được đặt đúng** (lệnh `TTL key` trả khoảng 600 giây) và một trường hợp hết hạn với TTL rất ngắn (1–2 giây). Đây là chỗ hiếm hoi chấp nhận chờ thật, và phải chờ bằng điều kiện (dưới đây), không bằng `sleep` cố định.

**Dịch vụ HTTP bên ngoài (cổng thanh toán).** Dùng **WireMock**: một server HTTP giả lập ở mức giao thức, cấu hình được response, độ trễ, lỗi:

```java
wireMock.stubFor(post("/charges").willReturn(ok().withFixedDelay(5000)));
assertThatThrownBy(() -> adapter.charge(bookingId, Money.vnd(500_000)))
    .isInstanceOf(PaymentTimeoutException.class);
```

Test này kiểm tra adapter thật của bạn: timeout có được cấu hình không, lỗi có được dịch đúng không ([G4.12](../gd4-backend/12-idempotency-retry.md)).

**Việc bất đồng bộ** (consumer đọc message, job nền). Đừng `Thread.sleep(2000)` rồi kiểm tra: chậm khi việc xong sớm, đỏ khi máy CI chậm. Dùng thư viện **Awaitility** để chờ **theo điều kiện**, có giới hạn:

```java
await().atMost(Duration.ofSeconds(5)).until(() -> seatStatus(A1) == AVAILABLE);
```

---

## 10. Kim tự tháp test: đánh đổi thật

### 10.1. Chi phí đo được

| | Unit (M0 hiện tại) | Integration (bài này) |
|---|---|---|
| Số test | 75 | 6 |
| Thời gian | dưới 1 giây cho cả 75 | 9–18 giây, phần lớn là khởi động container |
| Cần gì | JDK | JDK + Docker + image (lần đầu tải hàng trăm MB) |
| Đỏ vì lý do ngoài code | Gần như không | Docker chưa bật, hết cổng, kết nối lỗi (mục 7.4), image không tải được |
| Bắt được | Lỗi logic | Lỗi SQL, ràng buộc, transaction, đồng thời, cấu hình, migration |

### 10.2. Những đánh đổi phải nói rõ

- **Integration test không thay được unit test.** Muốn kiểm tra 12 bước chuyển trạng thái ghế bằng integration test thì mỗi lần chạy tốn thêm giây, và khi đỏ bạn phải đoán lỗi ở domain hay ở SQL. Kiểm tra logic ở tầng unit, kiểm tra **mỗi adapter** ở tầng integration.
- **Unit test không thay được integration test.** Mục 1.2 là bằng chứng: unit test xanh 100%, production bán một ghế cho tới 100 người.
- **Docker là phụ thuộc mới của bộ test.** Người mới clone repo phải cài Docker mới chạy được `./mvnw verify`. Có thể dùng `@Testcontainers(disabledWithoutDocker = true)` để **bỏ qua** (skip) IT khi máy không có Docker, nhưng cẩn thận: test bị bỏ qua thì không bảo vệ gì, nên trên CI **phải** có Docker. Runner `ubuntu-latest` của GitHub Actions có sẵn Docker.
- **Thời gian CI tăng.** Có thể tách thành hai job: job nhanh `./mvnw test` cho phản hồi sớm, job `./mvnw verify` chạy song song ([G1.05](../gd1-cong-cu/05-ci.md), [G6.02](../gd6-devops/02-ci-cd.md)).
- **Phiên bản database trong test phải khớp production.** Test với `postgres:17-alpine` trong khi production chạy PostgreSQL 14 là tự lừa mình. Ghim cùng phiên bản chính (major version).
- **Ở M0 chưa cần gì trong bài này.** M0 không có database. Học trước để khi tới M3 bạn thiết kế repository **sao cho test được** (interface ở `application/port`, adapter ở `infrastructure`), và để thấy vì sao M0 tách domain khỏi I/O ngay từ đầu.

---

## 11. Luyện tập

Các bài này **cần Docker** (kiểm tra bằng `docker info`). Làm trong một **thư mục riêng ngoài repo TicketHub**, ví dụ `~/practice/g5-03/`.

### Bài 1. Chạy integration test đầu tiên

1. Tạo project Maven mới: chép `mvnw`, `mvnw.cmd` và thư mục `.mvn/` từ repo TicketHub sang để có Maven Wrapper.
2. Viết `pom.xml` với: JUnit BOM 6.1.3 và `junit-jupiter`, AssertJ 3.27.7, Testcontainers BOM 2.0.5 với `testcontainers-junit-jupiter` và `testcontainers-postgresql`, driver `org.postgresql:postgresql:42.7.14`, Surefire và Failsafe (mục 5.1, 5.4). `maven.compiler.release` đặt theo JDK trên máy bạn (25 như repo).
3. Chép các class `io.tickethub.domain.SeatCode`, `SeatStatus` và package `domain.error` từ repo sang (cần cho `SeatCode`), cùng `JdbcSeatStore` (mục 5.2) và `JdbcSeatStoreIT` (mục 5.3 + 7.1).
4. Chạy `./mvnw verify`.

**Kết quả mong đợi:**

```
[INFO] Running lab.JdbcSeatStoreIT
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: ... s -- in lab.JdbcSeatStoreIT
```

Trong lúc test chạy, mở một terminal khác và gõ `docker ps`: bạn sẽ thấy một container `postgres:17-alpine` và một container `testcontainers/ryuk`. Chạy xong, `docker ps` lại: cả hai đã biến mất.

<details>
<summary>💡 Nếu lỗi</summary>

- `Could not find a valid Docker environment`: Docker chưa chạy, hoặc người dùng không có quyền truy cập Docker.
- Lỗi biên dịch `package org.testcontainers.postgresql does not exist`: bạn đang dùng artifact 1.x (`org.testcontainers:postgresql`), xem mục 4.5.
- `./mvnw test` không chạy `JdbcSeatStoreIT`: đúng như thiết kế, IT chỉ chạy ở `verify` (mục 5.4).

</details>

### Bài 2. Tự tái hiện bán trùng ghế

Thêm một test `naiveHoldSellsTheSameSeatManyTimes` dùng `naiveHold` thay cho `tryHold` trong `race(100)`, chạy 5 lần, ghi lại số người thắng mỗi lần. Rồi trả lời: có nên giữ test này trong bộ test không?

**Kết quả mong đợi:** số người thắng thường lớn hơn 1 và thay đổi giữa các lần (của mình: từ 5 tới 100 qua 20 vòng). Có thể gặp lỗi kết nối như mục 7.4 trên Windows; khi đó chuyển sang mở sẵn một kết nối cho mỗi người mua.

<details>
<summary>🔑 Đáp án</summary>

**Không** giữ dưới dạng test khẳng định "lớn hơn 1": kết quả phụ thuộc lịch chạy luồng, có thể (dù hiếm) ra 1, khiến test flaky. Giá trị của nó là **thí nghiệm** để hiểu vấn đề và làm bằng chứng trong PR hoặc ADR ("cách ngây thơ cho 5–100 người thắng; cách UPDATE có điều kiện luôn cho 1"). Test được giữ lại là test khẳng định hành vi **đúng**: đúng 1 người thắng với `tryHold`.

</details>

### Bài 3. Unit hay integration?

Mỗi hành vi sau nên kiểm tra ở tầng nào? Giải thích bằng một câu.

(a) `Money.plus` khác đơn vị tiền ném lỗi. (b) Câu SQL giữ ghế dùng `FOR UPDATE SKIP LOCKED`. (c) `POST /holds` trả 409 khi ghế đã được giữ. (d) Migration V3 thêm cột `version` cho optimistic locking. (e) Use case `HoldSeats` tính `expiresAt = now + ttl`. (f) Lượt giữ trong Redis có TTL đúng 600 giây.

<details>
<summary>🔑 Đáp án</summary>

(a) Unit: logic thuần. (b) Integration: `SKIP LOCKED` là hành vi khóa của PostgreSQL, chỉ database thật mới có. (c) Slice test `@WebMvcTest` với use case giả ném `SeatNotAvailableException`, vì cái cần kiểm tra là mapping lỗi sang HTTP; thêm một test integration đầy đủ nếu muốn kiểm tra cả luồng. (d) Integration: Flyway chạy migration trên container trống. (e) Unit với `Clock.fixed`: logic điều phối. (f) Integration với Redis trong container, kiểm tra bằng lệnh `TTL`, không chờ 10 phút.

</details>

### Bài 4. Hai lỗi trong một test đồng thời

Test sau xanh trên máy bạn. Tìm hai lỗi làm nó có thể **xanh nhầm**.

```java
@Test
@Transactional
void onlyOneWins() throws Exception {
  AtomicInteger wins = new AtomicInteger();
  try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int i = 0; i < 100; i++) {
      pool.submit(() -> {
        if (store.tryHold(eventId, A1)) {
          wins.incrementAndGet();
        }
        return null;
      });
    }
  }
  assertThat(wins.get()).isEqualTo(1);
}
```

<details>
<summary>🔑 Đáp án</summary>

1. **Không giữ `Future`, không gọi `get()`**: lỗi trong task (hết kết nối, SQL sai) bị nuốt. 99 task lỗi + 1 task thắng vẫn cho `wins == 1`.
2. **Không có `CountDownLatch`**: task đầu có thể chạy xong trước khi task sau được tạo, nên không có cạnh tranh thật, test gần như luôn xanh dù code sai.

Thêm một vấn đề (nếu chạy với Spring): **`@Transactional`** trên test gắn transaction với **thread của test**; các virtual thread không tham gia transaction đó, nên việc "rollback sau test" không áp dụng cho dữ liệu chúng ghi, và test cũng không phản ánh hành vi commit thật. Test đồng thời không dùng `@Transactional` trên test.

</details>

---

## 12. Áp dụng vào TicketHub (M3, M4)

Phần này là các **quyết định** cần chốt khi tới M3–M4, nên ghi thành một ADR ("Chiến lược integration test", [G3.10](../gd3-thiet-ke/10-adr-design-doc.md)).

### 12.1. Quyết định 1: Testcontainers, không H2

**Lý do:** TicketHub dựa vào hành vi đặc thù của PostgreSQL để chống bán trùng ghế (câu `UPDATE` có điều kiện, khóa dòng, có thể cả `SKIP LOCKED`). Test trên database khác không chứng minh được điều đó. **Đánh đổi chấp nhận:** cần Docker trên máy dev và CI, bộ IT chậm hơn vài chục giây.

### 12.2. Quyết định 2: một container dùng chung, dữ liệu riêng mỗi test

Singleton container (mục 6.2) cho mọi class IT; mỗi test tạo sự kiện với id riêng. `TRUNCATE` chỉ ở các test cần bảng trống. **Không** `@Transactional` trên test đồng thời.

### 12.3. Quyết định 3: phiên bản image khớp production

Ghim `postgres:<major>-alpine` cùng major version với database ở môi trường thật (M5), khai báo một chỗ (một hằng số trong lớp cơ sở `PostgresIT`).

### 12.4. Quyết định 4: tách job trên CI

`./mvnw test` (nhanh) và `./mvnw verify` (có IT) là hai job song song; PR chỉ được merge khi cả hai xanh. Lưu `target/failsafe-reports/` làm artifact giống cách `ci.yml` hiện lưu `surefire-reports`.

### 12.5. Danh sách integration test tối thiểu cho M4

| # | Given | When | Then |
|---|---|---|---|
| 1 | Database trống | Ứng dụng khởi động | Mọi migration Flyway chạy thành công |
| 2 | Sự kiện Rock Night 3 × 4 | Lưu rồi đọc lại theo id | Đủ 12 ghế, đúng trạng thái |
| 3 | Ghế A1 đã tồn tại | Thêm A1 lần nữa | `SQLState 23505` (hoặc lỗi domain tương ứng) |
| 4 | Ghế A1 trống | 100 luồng cùng giữ A1 (`@RepeatedTest`) | Đúng 1 thành công; A1 là `HELD`; không task nào lỗi |
| 5 | Giữ A1, A2 trong đó A2 đã bị giữ | Giữ cả hai | Không ghế nào đổi trạng thái (rollback thật) |
| 6 | Giữ ghế với TTL 600 giây trong Redis | Đọc `TTL` | Khoảng 600 giây |
| 7 | Cổng thanh toán (WireMock) trả chậm 5 giây | Thanh toán với timeout 2 giây | `PaymentTimeoutException` |

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Dùng H2 "chế độ PostgreSQL" thay PostgreSQL | Khác hành vi khóa, tính năng, mã lỗi; test xanh không chứng minh gì | Testcontainers với đúng phiên bản |
| Viết cứng `localhost:5432` | Container dùng cổng ngẫu nhiên; đụng PostgreSQL có sẵn | Luôn dùng `getJdbcUrl()` |
| Field `@Container` không `static` | Mỗi test khởi động một container | `static`, hoặc singleton container |
| Test dựa vào dữ liệu test khác để lại | Đỏ/xanh tùy thứ tự chạy | Dữ liệu riêng mỗi test, hoặc `TRUNCATE` |
| Kiểm tra lại toàn bộ logic domain ở tầng IT | Chậm, đỏ thì khó biết lỗi ở đâu | Logic ở unit; IT cho chỗ nối |
| Test đồng thời không gọi `Future.get()` | Lỗi trong task bị nuốt, test xanh nhầm | Giữ `Future`, gọi `get()` từng cái |
| Test đồng thời không có `CountDownLatch` | Không có cạnh tranh thật | Cho mọi task chờ rồi thả cùng lúc |
| `@Transactional` trên test đồng thời | Transaction gắn với thread test; không commit thật | Không dùng; dọn dữ liệu bằng cách khác |
| So câu thông báo lỗi của database | Đổi theo ngôn ngữ, phiên bản | So `SQLState` |
| `Thread.sleep` chờ việc bất đồng bộ | Chậm hoặc flaky | Awaitility, chờ theo điều kiện |
| Dùng tutorial Testcontainers 1.x với bản 2.x | Sai artifact, sai package | Đối chiếu phiên bản (mục 4.5) |
| Bật reuse container trên CI | Dữ liệu cũ còn lại, test không còn sạch | Reuse chỉ trên máy dev |

---

## 14. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Vì sao không dùng H2 cho integration test của ứng dụng chạy PostgreSQL?</summary>

H2 là database khác; chế độ tương thích chỉ bắt chước cú pháp phổ biến. Các hành vi quan trọng như khóa dòng, isolation, `SKIP LOCKED`, JSONB, mã lỗi có thể khác hoặc không có. Test xanh trên H2 không nói lên điều gì chắc chắn về production. Testcontainers cho PostgreSQL thật, đúng phiên bản, với chi phí vài giây khởi động và yêu cầu có Docker.

</details>

<details>
<summary><b>Q2.</b> Testcontainers hoạt động thế nào? Làm sao container không bị bỏ lại khi test bị kill?</summary>

Thư viện nói chuyện với Docker daemon: kéo image, tạo container với cổng ngẫu nhiên, chờ theo một chiến lược (với PostgreSQL là chờ dòng log "ready to accept connections" hai lần), rồi đưa URL cho test. Một container phụ tên Ryuk giữ kết nối với JVM test; khi JVM kết thúc, kể cả bị kill, Ryuk xóa mọi container của phiên đó.

</details>

<details>
<summary><b>Q3.</b> Bạn test "100 người cùng giữ một ghế" thế nào?</summary>

Integration test trên database thật: 100 task trên virtual thread, mỗi task một kết nối, cùng chờ một `CountDownLatch` rồi được thả cùng lúc; đếm số lần thành công bằng `AtomicInteger`; gọi `get()` trên mọi `Future` để không nuốt lỗi; assert đúng 1 thành công và trạng thái cuối là `HELD`. Lặp bằng `@RepeatedTest`. Không dùng `@Transactional` trên test. Và nói rõ: test xanh không chứng minh "không bao giờ", lý do đúng phải nằm ở thiết kế (UPDATE có điều kiện hoặc khóa).

</details>

<details>
<summary><b>Q4.</b> Tách unit test và integration test trong Maven thế nào? Vì sao Failsafe có goal `verify` riêng?</summary>

Unit test `*Test` chạy bằng Surefire ở phase `test`; integration test `*IT` chạy bằng Failsafe ở `integration-test` và `verify`. Goal `integration-test` không làm build thất bại ngay để các bước dọn dẹp ở `post-integration-test` vẫn chạy; goal `verify` mới đọc kết quả và làm build đỏ. Dev chạy `test` cho nhanh, CI chạy `verify`.

</details>

<details>
<summary><b>Q5.</b> Làm sao để integration test không ảnh hưởng nhau qua dữ liệu?</summary>

Các cách: mỗi test dùng dữ liệu riêng (id ngẫu nhiên), dọn bảng trước mỗi test, rollback transaction sau mỗi test (không dùng được cho test đồng thời hay khi cần kiểm tra commit thật), hoặc container mới mỗi test (sạch nhưng chậm). Tôi mặc định dữ liệu riêng mỗi test vì nhanh và chạy song song được, và chỉ dọn bảng khi test cần bảng trống.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- Integration test kiểm tra **chỗ nối**: SQL, mapping, ràng buộc, transaction, đồng thời, migration, cấu hình. Unit test với fake không bao giờ thấy được những lỗi này.
- Thí nghiệm thật: SELECT rồi UPDATE cho 5–100 người cùng "giữ" một ghế; một câu UPDATE có điều kiện luôn cho đúng 1.
- Testcontainers: Docker + Ryuk + cổng ngẫu nhiên + chờ sẵn sàng; dùng `getJdbcUrl()`, đừng viết cứng. Bản 2.x đổi artifact và package.
- `*IT` + Failsafe (`integration-test`, `verify`); `./mvnw test` vẫn nhanh.
- Container `static` hoặc singleton; dữ liệu riêng mỗi test; không `@Transactional` cho test đồng thời.
- Test đồng thời: `CountDownLatch`, gọi `get()` trên mọi `Future`, lặp lại; xanh không chứng minh "không bao giờ".
- Chi phí: vài giây đến vài chục giây và cần Docker. Logic để ở unit, mỗi adapter một ít IT.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Ryuk làm gì? | Xóa container của phiên test khi JVM kết thúc, kể cả bị kill |
| Vì sao Testcontainers dùng cổng ngẫu nhiên? | Tránh đụng cổng với dịch vụ khác hoặc bộ test song song |
| `PostgreSQLContainer` chờ gì trước khi cho test chạy? | Dòng log "ready to accept connections" xuất hiện hai lần |
| User/password/database mặc định? | `test` / `test` / `test` |
| Mẫu tên mặc định của Failsafe? | `**/IT*.java`, `**/*IT.java`, `**/*ITCase.java` |
| SQLState `23505`? `23514`? | Vi phạm unique/khóa chính; vi phạm CHECK |
| Vì sao gọi `get()` trên từng `Future`? | Để lỗi trong task không bị nuốt, tránh test xanh nhầm |
| Vì sao không `@Transactional` cho test đồng thời? | Transaction gắn với thread test; các thread khác không tham gia, không commit thật |
| Artifact PostgreSQL của Testcontainers 2.x? | `org.testcontainers:testcontainers-postgresql` |
| Redis TTL có inject `Clock` được không? | Không; test TTL được đặt đúng, logic thời gian để ở unit test |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao phần mềm bán vé đã được kiểm tra kỹ vẫn có thể bán một ghế cho nhiều người, và người ta kiểm tra chuyện đó bằng cách nào?"** Nếu bạn kể được thí nghiệm 100 người cùng bấm và vai trò của "ống nghiệm dùng một lần", là bạn đã hiểu bài.

### 15.4. Luyện thêm

- Viết lại `tryHold` theo kiểu **optimistic locking** (thêm cột `version`, `UPDATE ... WHERE version = ?`), viết integration test 100 luồng cho nó, và so sánh với bản UPDATE có điều kiện ([G4.07](../gd4-backend/07-locking-db.md), tiền đề là CONC-03 của M0).
- Thêm test cho all-or-nothing khi giữ hai ghế trong **một transaction JDBC** (`setAutoCommit(false)`, `commit`, `rollback`): giữ A1, A2 khi A2 đã bị giữ thì A1 phải vẫn `AVAILABLE`.

## Đọc thêm

- Tài liệu Testcontainers for Java (java.testcontainers.org): mục "JUnit 5 integration", "Database containers", "Singleton containers". Luôn chọn đúng phiên bản 2.x.
- Vladimir Khorikov, *Unit Testing: Principles, Practices, and Patterns* (Manning, 2020): chương 8 (vì sao cần integration test, test gì ở đâu) và chương 10 (test với database).
- *Software Engineering at Google* (2020), chương 14 "Larger Testing".
- Tài liệu PostgreSQL: chương "Concurrency Control" (mục về READ COMMITTED) và phụ lục "PostgreSQL Error Codes".
- Tài liệu Spring Boot: phần "Testing", mục "Testcontainers" (đọc khi tới M3).
- Tài liệu Maven Failsafe Plugin (maven.apache.org/surefire/maven-failsafe-plugin).
