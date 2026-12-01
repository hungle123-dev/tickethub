# G5.01 — Test pyramid, unit test, AAA, test double

> Mức: 🟢 · Đọc trong: 50 phút · Học trước: ngay · Roadmap: GĐ5 "Test pyramid, unit test, AAA, mock/stub/fake"

## Vì sao cần?

Không có test, mỗi lần sửa code bạn phải **tự kiểm tra lại bằng tay** mọi thứ, hoặc cầu nguyện. Có test tốt:
- sửa code **dám sửa** (refactor an toàn, [G1.09](../gd1-cong-cu/09-refactoring.md));
- lỗi bị bắt **trong vài giây** thay vì bởi khách hàng;
- test là **tài liệu sống** mô tả hệ thống phải làm gì.

TicketHub đã có 75 test. Bài này giải thích vì sao chúng được viết như vậy.

## 1. Test pyramid

```
        /\        E2E (ít): chạy cả hệ thống như người dùng thật
       /  \       Chậm, dễ vỡ, nhưng gần thực tế nhất
      /────\
     /      \     Integration (vừa): nhiều thành phần + DB/HTTP thật
    /────────\
   /          \   Unit (nhiều): một đơn vị logic, không I/O
  /____________\  Nhanh (ms), ổn định, chỉ ra chính xác chỗ hỏng
```

| | Unit | Integration | E2E |
|---|---|---|---|
| Phạm vi | Một class/vài class | Nhiều thành phần + hạ tầng thật | Toàn hệ thống |
| Tốc độ | Mili giây | Giây | Giây–phút |
| Khi đỏ, biết lỗi ở đâu? | Rất rõ | Khá rõ | Mơ hồ |
| TicketHub | `SeatTest`, `MoneyTest` | Repository + PostgreSQL ([G5.03](03-integration-test.md)) | Gọi API thật ([G5.04](04-e2e-contract-load.md)) |

Phản mẫu "**cây kem ốc quế**": rất nhiều E2E, rất ít unit → test chậm, hay vỡ, ai cũng ghét.

## 2. Unit test tốt: FIRST

| | Ý nghĩa |
|---|---|
| **F**ast | Chạy hết trong vài giây → chạy thường xuyên |
| **I**ndependent | Không phụ thuộc thứ tự, không chia sẻ trạng thái |
| **R**epeatable | Chạy bao nhiêu lần, ở máy nào cũng cùng kết quả (không phụ thuộc giờ thật, mạng, ngẫu nhiên) |
| **S**elf-validating | Tự xanh/đỏ, không cần người đọc log |
| **T**imely | Viết cùng lúc với code (hoặc trước: TDD, [G5.02](02-tdd.md)) |

## 3. Cấu trúc AAA (Arrange – Act – Assert)

```java
@Test
void confirmMakesHeldSeatBooked() {
  // Arrange: chuẩn bị
  Seat seat = new Seat(SeatCode.parse("A1"));
  seat.hold();

  // Act: thực hiện ĐÚNG MỘT hành động đang kiểm tra
  seat.confirm();

  // Assert: kiểm tra kết quả
  assertThat(seat.status()).isEqualTo(BOOKED);
}
```

Còn gọi là **Given – When – Then**, khớp với acceptance criteria ([G2.03](../gd2-quy-trinh/03-yeu-cau.md)).

## 4. Đặt tên test

Tên test là **câu mô tả hành vi**, đọc lên là hiểu hệ thống làm gì:
- ✅ `confirmMakesHeldSeatBooked`, `rejectsNullCode`, `holdFailsWhenAnySeatIsTaken`
- ❌ `test1`, `testConfirm`, `seatTest`

Khi đỏ, tên test cho biết **hành vi nào** bị hỏng mà chưa cần mở code.

## 5. Kiểm tra cái gì?

- **Hành vi** quan sát được (trạng thái, kết quả trả về, lỗi ném ra), **không** phải chi tiết cài đặt bên trong (method private, cấu trúc dữ liệu nội bộ). Test bám vào cài đặt sẽ vỡ mỗi lần refactor dù hành vi không đổi.
- **Trường hợp biên**: rỗng, một phần tử, tối đa, null, trùng, hết hạn đúng thời điểm.
- **Trường hợp lỗi**: lỗi đúng loại, thông điệp có ích, **trạng thái không bị đổi** khi lỗi.

Ví dụ từ `SeatTransitionTest`:
```java
assertThatThrownBy(() -> testCase.action().applyTo(seat))
    .isExactlyInstanceOf(testCase.error())
    .hasMessageContaining(seat.code().toString());
assertThat(seat.status()).as("lỗi không được làm đổi trạng thái").isEqualTo(testCase.from());
```

## 6. Test tham số hóa và test dạng bảng

Khi nhiều trường hợp cùng một khuôn, dùng **bảng dữ liệu** thay vì chép test:

```java
private static final List<Case> MATRIX = List.of(
    ok(AVAILABLE, HOLD, HELD),
    fails(AVAILABLE, CONFIRM, InvalidSeatTransitionException.class),
    ...
    ok(BOOKED, CANCEL, AVAILABLE));

@ParameterizedTest(name = "{0}")
@MethodSource("matrix")
void transition(Case testCase) { ... }
```

`SeatTransitionTest` còn có test **kiểm tra chính bảng**: `matrixCoversEveryStatusAndAction` bảo đảm đủ 3 × 4 = 12 ô, không trùng. Thêm trạng thái mới mà quên khai báo → test đỏ. Bảng trở thành **đặc tả** khớp glossary.

Các nguồn tham số khác: `@ValueSource(strings = {"A0", "AA1", ""})`, `@CsvSource({"A1, A, 1", "j9, J, 9"})`.

## 7. Test double: đồ giả thay cho phụ thuộc thật

Khi đơn vị cần test phụ thuộc vào thứ chậm/không kiểm soát được (DB, đồng hồ, email), thay bằng **đồ giả**:

| Loại | Là gì | Ví dụ TicketHub |
|---|---|---|
| **Dummy** | Chỉ để điền tham số, không dùng | `null` hoặc đối tượng rỗng |
| **Stub** | Trả lời sẵn | `PricingPolicy` luôn trả 500.000đ |
| **Fake** | Cài đặt **thật nhưng đơn giản** | `InMemoryEventRepository`, `MutableClock` |
| **Spy** | Ghi lại đã bị gọi thế nào | `RecordingNotifier` lưu danh sách email "đã gửi" |
| **Mock** | Được lập trình **kỳ vọng** lời gọi, tự kiểm tra | Mockito `verify(mailer).send(...)` |

Lời khuyên thực tế:
- Ưu tiên **dùng đồ thật** khi nó nhanh và không có tác dụng phụ (value object, entity: **không bao giờ mock**).
- Ưu tiên **fake** cho repository và clock: test dễ đọc, không bám vào chi tiết lời gọi.
- **Mock** khi cần kiểm tra một tương tác là chính hành vi (đã gửi email chưa?), và ở ranh giới hệ thống bên ngoài.
- Mock quá nhiều → test chỉ kiểm tra "code gọi những gì" thay vì "kết quả có đúng không", và vỡ mỗi lần refactor.

```java
// Stub bằng lambda: PricingPolicy là interface một method
PricingPolicy flat = (seat, at) -> Money.vnd(500_000);
```

## 8. Thời gian, ngẫu nhiên và test "lúc xanh lúc đỏ"

**Flaky test** (lúc xanh lúc đỏ dù code không đổi) phá hủy niềm tin vào bộ test. Nguyên nhân hay gặp:
| Nguyên nhân | Cách chữa |
|---|---|
| `Instant.now()` trong code | Inject `Clock` ([G3.02](../gd3-thiet-ke/02-dependency-injection.md)) |
| `Random`, `UUID.randomUUID()` | Inject generator, hoặc seed cố định |
| Thứ tự duyệt `HashMap`/`HashSet` | So sánh không phụ thuộc thứ tự (`containsExactlyInAnyOrder`) |
| Test chia sẻ trạng thái `static` | Mỗi test tự tạo dữ liệu |
| `Thread.sleep` chờ việc bất đồng bộ | Chờ theo điều kiện (Awaitility), hoặc thiết kế đồng bộ cho test |
| Múi giờ/ngôn ngữ máy | Cố định `ZoneOffset.UTC`, `Locale.ROOT` |

## 9. Công cụ trong TicketHub

- **JUnit 6** (`@Test`, `@Nested`, `@ParameterizedTest`, `@DisplayName`).
- **AssertJ**: assert đọc như câu tiếng Anh, thông điệp lỗi rõ:
  ```java
  assertThat(seats).extracting(Seat::code).containsExactly(A1, A2);
  assertThatThrownBy(() -> ...).isInstanceOf(SeatNotAvailableException.class);
  ```
- **JaCoCo** đo coverage ([G5.05](05-chat-luong-code.md)).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Một test kiểm tra 5 hành vi | Một hành vi mỗi test |
| Test không có assert (chỉ "chạy không lỗi") | Luôn assert kết quả |
| Mock value object / entity | Dùng đồ thật |
| Test bám vào method private | Test qua API công khai |
| Bỏ qua test đỏ bằng `@Disabled` mãi mãi | Sửa hoặc xóa có lý do |
| Logic phức tạp (if/for) trong test | Test phải hiển nhiên đúng; dùng bảng dữ liệu |

## Tóm tắt

- Kim tự tháp: nhiều unit, vừa integration, ít E2E.
- FIRST; AAA; tên test mô tả hành vi.
- Kiểm tra hành vi, trường hợp biên, lỗi (và trạng thái không đổi khi lỗi).
- Test double: ưu tiên đồ thật → fake → mock. Inject thời gian/ngẫu nhiên để test lặp lại được.

## Bài tập

1. Viết test cho `Money.plus` khi hai tiền tệ khác nhau.
2. Viết `@ParameterizedTest` kiểm tra `SeatCode.parse` từ chối: `""`, `"A0"`, `"A100"`, `"1A"`, `"AA1"`.
3. Phân loại test double: (a) `InMemoryEventRepository`; (b) `(seat, at) -> Money.vnd(1)`; (c) `verify(mailer, times(1)).send(any())`; (d) `MutableClock`.
4. Test sau có vấn đề gì?
   ```java
   @Test void holdExpires() throws Exception {
     service.hold(e, A1, Duration.ofSeconds(1));
     Thread.sleep(1100);
     service.expireHolds();
     assertThat(seat.status()).isEqualTo(AVAILABLE);
   }
   ```

<details>
<summary>Xem đáp án</summary>

1. ```java
   @Test
   void cannotAddDifferentCurrencies() {
     Money vnd = Money.vnd(100);
     Money usd = Money.of("1.00", "USD");
     assertThatThrownBy(() -> vnd.plus(usd)).isInstanceOf(InvalidInputException.class);
   }
   ```
2. ```java
   @ParameterizedTest
   @ValueSource(strings = {"", "A0", "A100", "1A", "AA1"})
   void rejectsInvalidCodes(String text) {
     assertThatThrownBy(() -> SeatCode.parse(text)).isInstanceOf(InvalidInputException.class);
   }
   ```
3. (a) fake; (b) stub; (c) mock; (d) fake.
4. Chậm (1,1 giây mỗi lần chạy), phụ thuộc giờ thật → có thể flaky trên máy CI chậm; `expireHolds()` tự lấy giờ bên trong. Sửa: inject `Clock`, `clock.advance(Duration.ofSeconds(2))`, gọi `expireHolds(clock.instant())`.

</details>

## Đọc thêm

- *Unit Testing: Principles, Practices, and Patterns* (Vladimir Khorikov): rất nên đọc
- Martin Fowler: "TestPyramid", "Mocks Aren't Stubs"
- junit.org/junit5/docs; assertj.github.io
