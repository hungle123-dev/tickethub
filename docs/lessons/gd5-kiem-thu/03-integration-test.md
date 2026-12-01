# G5.03 — Integration test với Testcontainers

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: M4 · Roadmap: GĐ5 "Integration test (Testcontainers)"

## Vì sao cần?

Unit test chứng minh **từng mảnh** đúng. Nhưng lỗi thường nằm ở **chỗ nối**: câu SQL sai cú pháp với PostgreSQL, mapping JSON thiếu trường, migration chưa chạy, transaction không rollback như bạn nghĩ. **Integration test** kiểm tra các mảnh **ghép lại với hạ tầng thật**.

## 1. Test với cái gì?

| Lựa chọn | Vấn đề |
|---|---|
| Mock repository | Không kiểm tra SQL thật |
| Database nhúng (H2) "chế độ PostgreSQL" | **Không phải PostgreSQL**: khác cú pháp, khác hành vi khóa, thiếu tính năng (`SKIP LOCKED`, JSONB...) → test xanh, production đỏ |
| Database dùng chung cho cả team | Dữ liệu lẫn nhau, test ảnh hưởng nhau, không chạy được trên CI |
| **Testcontainers** | ✅ PostgreSQL **thật** trong Docker, tạo mới cho mỗi lần chạy, tự dọn |

## 2. Testcontainers

Thư viện Java khởi động **container Docker** trong lúc test: PostgreSQL, Redis, RabbitMQ, Kafka...

```java
@Testcontainers
@SpringBootTest
class JdbcEventRepositoryIT {

  @Container
  @ServiceConnection                     // Spring Boot tự lấy URL/user/password của container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @Autowired EventRepository events;

  @Test
  void savesAndLoadsEventWithSeats() {
    Event event = Event.create(EventId.random(), "Rock Night", startsAt, 3, 4);
    events.save(event);

    Event loaded = events.findById(event.id()).orElseThrow();

    assertThat(loaded.seatMap().availableCount()).isEqualTo(12);
  }
}
```

- Flyway chạy migration lên container → **kiểm tra luôn migration** ([G4.08](../gd4-backend/08-migration.md)).
- Cần Docker trên máy và CI (runner `ubuntu-latest` của GitHub Actions có sẵn).
- `static` container dùng chung cho mọi test trong class (khởi động một lần, ~2–5 giây).

## 3. Cô lập dữ liệu giữa các test

| Cách | Ưu | Nhược |
|---|---|---|
| `@Transactional` trên test (rollback sau mỗi test) | Nhanh, sạch | Không test được hành vi commit thật, đa luồng |
| Xóa/truncate bảng sau mỗi test | Thật hơn | Chậm hơn một chút |
| Mỗi test dùng dữ liệu riêng (ID ngẫu nhiên) | Chạy song song được | Phải kỷ luật |

Test đồng thời (CONC trên DB) **không** dùng `@Transactional` trên test, vì các luồng cần commit thật.

## 4. Test đồng thời với database thật

Đây là test quan trọng nhất của TicketHub M4:
```java
@Test
void onlyOneOfHundredConcurrentHoldsSucceeds() throws Exception {
  EventId id = givenEventWithSeats(1, 1);          // một ghế A1
  CountDownLatch start = new CountDownLatch(1);
  AtomicInteger ok = new AtomicInteger();

  try (var ex = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int i = 0; i < 100; i++) {
      ex.submit(() -> {
        start.await();
        try { holdSeats.execute(new HoldRequest(id, Set.of(A1), randomCustomer())); ok.incrementAndGet(); }
        catch (SeatNotAvailableException expected) { }
        return null;
      });
    }
    start.countDown();
  }

  assertThat(ok.get()).isEqualTo(1);
  assertThat(seatStatus(id, A1)).isEqualTo(HELD);
}
```
Lặp lại (`@RepeatedTest(20)`) để tăng khả năng lộ race condition ([G0.15](../gd0-nen-tang/15-concurrency.md), [G4.07](../gd4-backend/07-locking-db.md)).

## 5. Test các tầng khác

| Thứ cần test | Công cụ |
|---|---|
| Controller: mapping URL, validate, mã lỗi, JSON | `@WebMvcTest` + `MockMvc` (use case là mock/fake) |
| Repository + SQL | `@JdbcTest`/`@DataJpaTest` + Testcontainers |
| Gọi HTTP ra dịch vụ ngoài (cổng thanh toán) | **WireMock**: giả lập server HTTP, cấu hình response, kể cả chậm/lỗi |
| Redis, RabbitMQ | Testcontainers |
| Toàn bộ app | `@SpringBootTest(webEnvironment = RANDOM_PORT)` + gọi HTTP thật |

## 6. Tổ chức trong Maven

- Unit test: `*Test.java`, chạy bởi **Surefire** ở phase `test`.
- Integration test: `*IT.java`, chạy bởi **Failsafe** ở phase `integration-test`/`verify`.
- Lợi ích: `./mvnw test` vẫn nhanh khi đang code; CI chạy `./mvnw verify` gồm cả hai ([G1.04](../gd1-cong-cu/04-maven.md)).

## Trong TicketHub (M4)

- `*IT` cho repository JDBC, migration, use case với PostgreSQL thật.
- Test 100 luồng giữ cùng ghế với PostgreSQL.
- WireMock cho adapter cổng thanh toán: thành công, thất bại, timeout ([G4.12](../gd4-backend/12-idempotency-retry.md)).
- CI chạy integration test trong job riêng (song song với unit test).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Dùng H2 thay PostgreSQL | Testcontainers |
| Test phụ thuộc dữ liệu test khác để lại | Cô lập dữ liệu |
| Mỗi test khởi động một container mới | Container `static` dùng chung; Spring context cache |
| Integration test cho mọi logic | Logic → unit test; integration cho **chỗ nối** |
| `Thread.sleep` chờ consumer xử lý message | Awaitility (`await().atMost(...).until(...)`) |

## Tóm tắt

- Integration test kiểm tra chỗ nối với hạ tầng thật.
- Testcontainers: PostgreSQL/Redis thật trong Docker, tạo mới mỗi lần chạy.
- Cô lập dữ liệu; test đồng thời phải commit thật.
- `*IT` chạy bằng Failsafe; WireMock cho HTTP bên ngoài.

## Bài tập

1. Vì sao test "100 luồng giữ ghế" không nên đánh dấu `@Transactional`?
2. Viết test (giả mã) cho adapter thanh toán: cổng trả về sau 5 giây, timeout là 2 giây → adapter phải ném `PaymentTimeoutException`.
3. Test nào nên là unit, test nào integration: (a) `Money.plus`; (b) câu SQL giữ ghế với `SKIP LOCKED`; (c) `POST /holds` trả 409 khi ghế đã giữ; (d) migration V3.

<details>
<summary>Xem đáp án</summary>

1. Các luồng chạy trong transaction riêng của chúng và phải **commit** thì luồng khác mới thấy; hơn nữa transaction của test chỉ gắn với thread của test. Rollback kiểu `@Transactional` không phản ánh hành vi thật.
2. ```java
   wireMock.stubFor(post("/charges").willReturn(ok().withFixedDelay(5000)));
   assertThatThrownBy(() -> adapter.charge(bookingId, Money.vnd(500_000)))
       .isInstanceOf(PaymentTimeoutException.class);
   ```
3. (a) unit; (b) integration (PostgreSQL thật); (c) `@WebMvcTest` (slice) với use case giả ném lỗi, hoặc integration đầy đủ; (d) integration (Flyway chạy trên Testcontainers).

</details>

## Đọc thêm

- testcontainers.com/guides
- Spring Boot docs: "Testcontainers", "Testing"
- wiremock.org/docs
