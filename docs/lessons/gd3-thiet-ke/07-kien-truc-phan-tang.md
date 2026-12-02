# G3.07 — Kiến trúc phân tầng, Clean, Hexagonal, Onion

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2 giờ · Áp dụng DOM-05: 1–2 buổi |
| **Cần biết trước** | [G0.02 OOP](../gd0-nen-tang/02-oop.md) (interface, đa hình) · [G3.01 Nguyên lý](01-nguyen-ly.md) (DIP) · [G3.02 Dependency injection](02-dependency-injection.md) (composition root) |
| **Dùng cho** | **DOM-05** tách domain khỏi CLI (chính) · SEAT-01 → SEAT-04 (đặt use case đúng chỗ) · ADR-0002 · M3 thêm REST và PostgreSQL mà không sửa domain |
| **Roadmap** | GĐ3 — Kiến trúc: Layered (N-tier), Clean / Hexagonal / Onion |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** quy tắc phụ thuộc (dependency rule) và chỉ ra chính xác chỗ mà kiến trúc phân tầng truyền thống bị "đảo mũi tên" để thành Hexagonal/Clean/Onion.
2. **Phân biệt** hướng gọi lúc chạy (flow of control) với hướng phụ thuộc trong mã nguồn (source code dependency), và giải thích vì sao hai hướng này có thể ngược nhau.
3. **Đặt đúng** một class bất kỳ vào một trong năm package của TicketHub bằng bốn câu hỏi kiểm tra.
4. **Lần theo** lệnh `seat hold e1 A1 A2` qua từng tầng: ai gọi ai, dữ liệu đổi hình dạng thế nào, lỗi đi ngược ra sao.
5. **Viết** một ứng dụng nhỏ có port, adapter, use case trong một file, rồi **cắm thêm** một adapter HTTP mà không sửa một dòng domain hay use case.
6. **Tự động kiểm tra** ranh giới bằng `jdeps` và ArchUnit, và **thiết kế** được DOM-05 kèm lý do cho ADR-0002.

## Bản đồ bài học

```
 1. Bài toán: luật nằm ở đâu? ──► 2. Phân tầng truyền thống ──► 3. Mẹo đảo mũi tên (DIP)
                                                                         │
 6. Năm package của TicketHub ◄── 5. Clean và Onion ◄── 4. Hexagonal: port và adapter
       │
       ▼
 7. Lần theo một lệnh ──► 8. Cắm adapter REST ở M3 ──► 9. Giữ ranh giới bằng công cụ
                                                                         │
 14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄── 11. Áp dụng DOM-05 ◄── 10. Luyện tập
```

---

## 1. Bài toán: luật nghiệp vụ nằm ở đâu?

### 1.1. Tình huống

Sprint 2. Bạn vừa xong `Seat`, `SeatCode`, `Money` (DOM-02, DOM-03) và sắp làm lệnh đầu tiên có ý nghĩa: giữ ghế.

```
tickethub> seat hold e1 A1 A2 --ttl 600
Đã giữ A1, A2. Mã giữ: h-7f3a. Hết hạn lúc 20:10.
```

Cách nhanh nhất là viết hết vào một class lệnh picocli. Đây là phiên bản "ngây thơ" (chạy được, mình đã thử với picocli 4.7.7):

```java
/** Cách ngây thơ: mọi thứ nằm trong một lệnh picocli. */
@Command(name = "hold", description = "Giữ ghế")
final class SeatHoldCommand implements Callable<Integer> {

  /** eventId → (mã ghế → trạng thái). Vừa là "database", vừa là "domain". */
  static final Map<String, Map<String, String>> EVENTS = new HashMap<>();

  @Parameters(index = "0")
  String eventId;

  @Parameters(index = "1..*")
  List<String> seats;

  @Option(names = "--ttl", defaultValue = "600")
  long ttlSeconds;

  @Override
  public Integer call() {
    if (seats.size() > 8) { // (1) luật nghiệp vụ
      System.out.println("Tối đa 8 ghế mỗi lần giữ");
      return 1;
    }
    Map<String, String> seatMap = EVENTS.get(eventId); // (2) truy cập lưu trữ
    if (seatMap == null) {
      System.out.println("Không có sự kiện " + eventId); // (3) giao diện
      return 1;
    }
    for (String s : seats) { // (1) luật all-or-nothing
      if (!"AVAILABLE".equals(seatMap.get(s))) {
        System.out.println("Ghế " + s + " không còn trống");
        return 1;
      }
    }
    seats.forEach(s -> seatMap.put(s, "HELD")); // (2) ghi lưu trữ
    Instant expiresAt = Instant.now().plusSeconds(ttlSeconds); // (4) đồng hồ thật
    System.out.println("Đã giữ " + seats + ", hết hạn lúc " + expiresAt);
    return 0;
  }
}
```

(Luật "tối đa 8 ghế" là giả định của bài để làm ví dụ, backlog chưa có luật này.)

Đếm xem trong 25 dòng có bao nhiêu **loại** việc khác nhau đang trộn lẫn:

| Ký hiệu | Loại việc | Ví dụ trong đoạn trên | Bao giờ sẽ đổi? |
|---|---|---|---|
| (1) | Luật nghiệp vụ | "tối đa 8 ghế", "tất cả hoặc không" | Khi **nghiệp vụ** đổi (hiếm) |
| (2) | Lưu trữ | `EVENTS.get`, `seatMap.put` | M0: `HashMap` → DOC-03: file JSON → M3: PostgreSQL |
| (3) | Giao diện | `System.out.println`, `return 1` | M3: thêm REST API, trả JSON và mã HTTP |
| (4) | Thời gian | `Instant.now()` | Khi viết test (cần "tua" thời gian) |

### 1.2. Vì sao cách này hỏng: ba thay đổi sắp tới

**Thay đổi 1, M3 thêm REST API.** Controller mới cũng phải giữ ghế. Bạn có hai lựa chọn, cả hai đều tệ:
- Chép luật (1) sang controller. Hai tháng sau ban tổ chức đổi thành "tối đa 6 ghế", bạn sửa CLI mà quên controller. Bây giờ cùng một hệ thống có hai luật: qua CLI tối đa 6, qua web tối đa 8.
- Để controller gọi `new SeatHoldCommand().call()`. Kết quả trả về là chữ in ra `System.out` và một con số `1`. Controller không biết lỗi vì ghế đã bán (nên trả `409`) hay vì sự kiện không tồn tại (nên trả `404`).

**Thay đổi 2, M3 chuyển sang PostgreSQL.** `EVENTS.get(...)` nằm giữa luật nghiệp vụ. Muốn đổi lưu trữ, bạn phải sửa **chính class chứa luật**, và mỗi lần sửa là một lần có thể làm hỏng luật.

**Thay đổi 3, viết test cho luật all-or-nothing.** Bạn phải: dựng `CommandLine`, nhét dữ liệu vào biến `static` dùng chung (test này làm bẩn test khác), bắt `System.out` để đọc chữ, và không có cách nào thử "hold hết hạn sau 10 phút" ngoài việc chờ thật 10 phút.

Gộp lại: **một luật nghiệp vụ bị trói vào ba thứ hay thay đổi**. Mỗi lần một trong ba thứ đó đổi, luật bị đụng tới.

### 1.3. Ý tưởng cần có

Hãy sắp xếp code sao cho:

> **Phần ổn định và quan trọng nhất (luật nghiệp vụ) không phụ thuộc vào phần hay thay đổi (giao diện, lưu trữ, đồng hồ, framework).**

Cả bài này chỉ là các cách khác nhau để đạt được câu trên.

### 1.4. Ví dụ đời thường: nhà bếp của một nhà hàng

Một nhà hàng nhận đơn từ ba nguồn: khách ngồi tại bàn, điện thoại, và ứng dụng giao đồ ăn.

- **Bếp** (luật nghiệp vụ) biết công thức, biết "hết thịt bò thì không nhận món bò". Bếp **không quan tâm** đơn đến từ đâu.
- Bếp đặt ra **một mẫu phiếu order chuẩn**: tên món, số lượng, ghi chú. Ai muốn gửi đơn vào bếp thì phải điền đúng mẫu đó.
- **Người phục vụ**, **nhân viên nghe điện thoại**, **máy in đơn của app giao hàng** là các "bộ chuyển đổi": mỗi người nhận đơn theo kiểu của nguồn mình, rồi chép sang phiếu chuẩn.
- Phía sau, bếp cần nguyên liệu. Bếp viết **danh sách cần mua theo mẫu của bếp** ("2 kg thịt bò"). Ai giao hàng (chợ, siêu thị, nhà cung cấp mới) là chuyện của bộ phận mua hàng.

Mở thêm kênh đặt bàn qua website? Chỉ cần thêm một "bộ chuyển đổi" mới. Đổi nhà cung cấp thịt? Bếp không biết, không cần biết. Đây chính là Hexagonal Architecture, chỉ khác là ta chưa gọi tên.

---

## 2. Kiến trúc phân tầng truyền thống (Layered, N-tier)

### 2.1. Hình dạng

```
┌───────────────────────────┐
│ Presentation (UI)         │   picocli, controller REST
├───────────────────────────┤
│ Business logic            │   luật giữ ghế, tính giá
├───────────────────────────┤
│ Data access               │   DAO, JDBC, đọc ghi file
└───────────────────────────┘
            │
        Database
```

Quy tắc: **mỗi tầng chỉ gọi tầng nằm ngay dưới nó**. Mũi tên phụ thuộc chạy từ trên xuống dưới: UI → Business → Data.

Có hai biến thể:
- **Phân tầng chặt** (strict layering): UI chỉ được gọi Business, không được nhảy thẳng xuống Data.
- **Phân tầng lỏng** (relaxed layering): tầng trên được gọi bất kỳ tầng nào bên dưới. Dễ viết hơn, nhưng ranh giới mờ nhanh hơn.

### 2.2. Điểm mạnh thật

- **Dễ hiểu**: ai cũng hình dung được ba tầng.
- **Tách được giao diện khỏi phần còn lại**: đã tốt hơn nhiều so với code ở mục 1.
- **Đủ dùng** cho rất nhiều ứng dụng CRUD (form nhập liệu → bảng dữ liệu).

### 2.3. Điểm yếu: tầng nghiệp vụ phụ thuộc vào tầng dữ liệu

Viết lại ví dụ theo ba tầng:

```java
// Tầng business — trích đoạn minh họa, không chạy độc lập
import io.tickethub.data.JdbcEventDao;      // ← business import data
import java.sql.SQLException;               // ← và cả kiểu của JDBC

final class HoldService {
  private final JdbcEventDao dao = new JdbcEventDao(); // ← tự tạo cài đặt cụ thể

  void hold(String eventId, List<String> seats) throws SQLException {
    EventRow row = dao.load(eventId);       // EventRow: đối tượng ánh xạ bảng
    // ... luật all-or-nothing trên EventRow ...
    dao.update(row);
  }
}
```

Vì mũi tên đi từ business xuống data, nên:

| Hệ quả | Cụ thể với TicketHub |
|---|---|
| Đổi database thì phải biên dịch lại và có thể phải sửa business | `JdbcEventDao` đổi chữ ký là `HoldService` hỏng |
| Kiểu dữ liệu của tầng dưới "rò" lên trên | `SQLException`, `EventRow` (hình dạng của **bảng**, không phải của **nghiệp vụ**) xuất hiện trong luật |
| Test luật cần database thật | Muốn thử all-or-nothing phải dựng PostgreSQL |
| Thiết kế bị kéo theo database | Người ta nghĩ "bảng trước, luật sau", luật bị nhét vào chỗ bảng cho phép |

Điều quan trọng cần thấy: **tầng quan trọng nhất (business) lại phụ thuộc vào tầng hay đổi nhất (data)**. Ngược với ý tưởng ở mục 1.3.

---

## 3. Mẹo then chốt: đảo mũi tên bằng dependency inversion

### 3.1. Hai loại "mũi tên" khác nhau

Đây là chỗ hay rối nhất của cả bài, nên đi chậm.

Khi chương trình chạy, use case **gọi** repository để lấy sự kiện. Hướng gọi này gọi là **flow of control** (luồng điều khiển), và nó luôn đi từ nghiệp vụ ra lưu trữ: không cách nào tránh được, vì use case cần dữ liệu.

Nhưng có một mũi tên khác: **class A phụ thuộc class B trong mã nguồn** nếu file A nhắc tới tên B (import, khai báo kiểu, gọi `new B()`). Đây là **source code dependency**. Nó quyết định: sửa B thì A có phải biên dịch lại không, xóa B thì A có còn biên dịch được không.

Bí quyết: **hai mũi tên này không bắt buộc cùng hướng**.

```
Phân tầng truyền thống:
  Lúc chạy:      HoldService ──gọi──► JdbcEventDao
  Mã nguồn:      HoldService ──import──► JdbcEventDao          (cùng hướng)

Sau khi đảo (dependency inversion):
  Lúc chạy:      HoldSeats ──gọi──► InMemoryEventRepository    (vẫn như cũ)
  Mã nguồn:      HoldSeats ──import──► EventRepository ◄──implements── InMemoryEventRepository
                 └────────── application ──────────┘              └── infrastructure ──┘
```

### 3.2. Từng bước đảo

**Bước 1.** Use case tự viết ra **interface mô tả cái nó cần**, bằng ngôn ngữ của nó (không phải của database):

```java
// package io.tickethub.application.port — trích đoạn
public interface EventRepository {
  Optional<Event> findById(EventId id);
  void save(Event event);
}
```

Để ý: không có `SQLException`, không có `EventRow`, không có chữ "table". Chỉ có `Event` của domain.

**Bước 2.** Use case chỉ biết interface đó, nhận nó qua constructor ([G3.02](02-dependency-injection.md)):

```java
public final class HoldSeats {
  private final EventRepository events;   // interface, không phải class cụ thể
  private final Clock clock;
  public HoldSeats(EventRepository events, Clock clock) { ... }
}
```

**Bước 3.** Tầng ngoài **cài đặt** interface đó:

```java
// package io.tickethub.infrastructure
public final class InMemoryEventRepository implements EventRepository { ... }
```

**Bước 4.** Một chỗ duy nhất (composition root, `TicketHubApp`) tạo cài đặt cụ thể và đưa vào:

```java
var events = new InMemoryEventRepository();
var holdSeats = new HoldSeats(events, Clock.systemDefaultZone());
```

### 3.3. Kiểm chứng: bỏ infrastructure, application vẫn biên dịch

Đây là phép thử cụ thể nhất cho "application không phụ thuộc infrastructure". Biên dịch **chỉ** `domain` và `application` (bỏ hẳn `infrastructure` và `cli`):

```bash
javac -d /tmp/only src/main/java/io/tickethub/domain/*.java \
                   src/main/java/io/tickethub/domain/error/*.java \
                   src/main/java/io/tickethub/application/*.java \
                   src/main/java/io/tickethub/application/port/*.java
```

- Kiến trúc đúng: **biên dịch thành công**. Phần lõi tự đứng được.
- Nếu ở đâu đó domain lỡ gọi ra `cli` để in, javac báo ngay. Mình đã chạy thử với một class cố tình sai:

```
src\io\tickethub\domain\Event.java:6: error: package io.tickethub.cli does not exist
    io.tickethub.cli.ConsolePrinter.print("held " + seat);
                    ^
1 error
```

Đây cũng là ý tưởng đằng sau cách bảo vệ mạnh nhất ở mục 9: tách thành Maven module riêng thì lỗi kiểu này xảy ra **mỗi lần build**, không cần ai nhớ kiểm tra.

### 3.4. Ai "sở hữu" interface?

Câu hỏi nhỏ nhưng quyết định cả kiến trúc: `EventRepository` nằm ở package nào?

| Đặt ở | Mũi tên mã nguồn | Kết quả |
|---|---|---|
| `infrastructure` (cạnh cài đặt) | application → infrastructure | Chưa đảo gì cả. Application vẫn phải import package hạ tầng |
| **`application.port`** (cạnh use case dùng nó) | infrastructure → application | **Đảo thành công.** Hạ tầng phải "theo chuẩn" của nghiệp vụ |

Nguyên tắc: **interface thuộc về bên dùng nó, không thuộc về bên cài đặt nó**. Giống mẫu phiếu order thuộc về bếp, không thuộc về app giao hàng.

> ✅ **Tự kiểm tra 3.** Một bạn viết `interface EventRepository` trong `infrastructure`, cài đặt `InMemoryEventRepository` cũng trong `infrastructure`, và `HoldSeats` nhận `EventRepository` qua constructor. Bạn ấy nói "mình đã dùng interface và DI rồi, vậy là đúng Clean Architecture". Đúng hay sai?
> <details><summary>Đáp án</summary>Sai. Dùng interface và DI là cần nhưng chưa đủ. Vì interface nằm trong <code>infrastructure</code>, file <code>HoldSeats</code> vẫn phải <code>import io.tickethub.infrastructure.EventRepository</code>, tức mũi tên mã nguồn vẫn đi từ application ra infrastructure. Phép thử ở mục 3.3 thất bại: bỏ thư mục <code>infrastructure</code> thì application không biên dịch được. Chuyển interface về <code>application.port</code> là sửa xong.</details>

---

## 4. Hexagonal Architecture: Ports and Adapters

### 4.1. Nguồn gốc và hình vẽ

Alistair Cockburn đặt tên kiểu kiến trúc này năm 2005, tên gốc là **Ports and Adapters**. Hình lục giác chỉ là cách vẽ cho có nhiều cạnh để gắn nhiều cổng, con số 6 không có ý nghĩa gì.

```
            driving side                                       driven side
       (bên ngoài chủ động gọi vào)                     (ứng dụng gọi ra bên ngoài)

  ┌──────────────┐                                       ┌─────────────────────────────┐
  │ CLI picocli  │──┐                                ┌──►│ InMemoryEventRepository (M0)│
  └──────────────┘  │       ╱‾‾‾‾‾‾‾‾‾‾‾‾‾‾‾‾‾‾╲      │   └─────────────────────────────┘
  ┌──────────────┐  │      ╱    application      ╲    │   ┌─────────────────────────────┐
  │ REST (M3)    │──┼──► ●  HoldSeats             ● ──┼──►│ JdbcEventRepository (M3)    │
  └──────────────┘  │ port ╲  ConfirmBooking     ╱ port   └─────────────────────────────┘
  ┌──────────────┐  │       ╲   + domain        ╱   EventRepository, Clock
  │ Test JUnit   │──┘        ╲_________________╱      └──►  Clock.fixed(...) trong test
  └──────────────┘
      adapter                                                 adapter
```

### 4.2. Bốn khái niệm

| Khái niệm | Định nghĩa | TicketHub |
|---|---|---|
| **Port** | Một "cổng" do ứng dụng định nghĩa, dạng interface hoặc tập method | `EventRepository`, `Clock`, các use case `HoldSeats`... |
| **Adapter** | Code chuyển đổi giữa một công nghệ cụ thể và một port | Lệnh picocli, controller REST, `InMemoryEventRepository` |
| **Driving port / adapter** (còn gọi là primary) | Thế giới bên ngoài **gọi vào** ứng dụng | Người dùng gõ lệnh → `SeatCommand` → `HoldSeats.execute` |
| **Driven port / adapter** (còn gọi là secondary) | Ứng dụng **gọi ra** thế giới bên ngoài | `HoldSeats` → `EventRepository` → `HashMap` hoặc PostgreSQL |

Mẹo nhớ: đứng ở vị trí ứng dụng và hỏi "**ai bấm nút?**". Nếu bên ngoài bấm (người dùng, HTTP request, test, cron job) thì đó là phía driving. Nếu ứng dụng bấm (đọc DB, gửi email, hỏi giờ) thì đó là phía driven.

### 4.3. Test cũng chỉ là một adapter

Đây là lợi ích Cockburn nhấn mạnh nhất: ứng dụng phải chạy được **giống hệt nhau** khi bị điều khiển bởi người dùng, bởi chương trình khác, hay bởi bộ test tự động. Test JUnit gọi thẳng `holdSeats.execute(...)` là một driving adapter. `Clock.fixed(...)` và repository trong bộ nhớ là các driven adapter dành cho test.

Vì thế "test toàn bộ use case mà không cần chạy CLI" (tiêu chí của DOM-05) không phải là một tính năng phải làm thêm. Nó là **hệ quả tự nhiên** khi kiến trúc đúng.

### 4.4. Driving port có cần là interface không?

Ở phía driven, port **bắt buộc** là interface, vì đó là chỗ đảo mũi tên. Ở phía driving thì không bắt buộc:

| Cách | Ví dụ | Ưu | Nhược |
|---|---|---|---|
| Interface + class cài đặt | `interface HoldSeatsUseCase` + `class HoldSeats implements HoldSeatsUseCase` | Adapter phụ thuộc vào trừu tượng; dễ thay bằng bản giả khi test adapter | Gấp đôi số file; mỗi use case chỉ có một cài đặt thật |
| **Class cụ thể** | `final class HoldSeats` với method `execute` | Ít file, dễ đọc | Test adapter CLI phải dùng `HoldSeats` thật (cùng repository in-memory) |

Với M0, **class cụ thể là đủ**: adapter (CLI) nằm ở vòng ngoài, phụ thuộc vào vòng trong là đúng hướng rồi. Chỉ thêm interface khi có lý do cụ thể (ví dụ cần test CLI tách biệt với use case). Đây là chỗ nhiều người áp Hexagonal máy móc, sinh ra hàng chục interface chỉ có một cài đặt.

---

## 5. Clean Architecture và Onion Architecture

### 5.1. Onion (Jeffrey Palermo, 2008)

Vẽ thành các vòng tròn đồng tâm như củ hành:

```
        ┌───────────────────────────────────────────────┐
        │  UI · Infrastructure · Tests                  │
        │   ┌───────────────────────────────────────┐   │
        │   │  Application Services                 │   │
        │   │   ┌───────────────────────────────┐   │   │
        │   │   │  Domain Services              │   │   │
        │   │   │   ┌───────────────────────┐   │   │   │
        │   │   │   │  Domain Model         │   │   │   │
        │   │   │   └───────────────────────┘   │   │   │
        │   │   └───────────────────────────────┘   │   │
        │   └───────────────────────────────────────┘   │
        └───────────────────────────────────────────────┘
                 mọi phụ thuộc hướng vào tâm
```

Điểm đáng nhớ của Onion: **interface của repository nằm ở vòng trong**, cài đặt nằm ở vòng ngoài cùng. Đúng như mục 3.4.

### 5.2. Clean Architecture (Robert C. Martin, 2012)

Bốn vòng, từ trong ra ngoài: **Entities** → **Use Cases** → **Interface Adapters** (controller, presenter, gateway) → **Frameworks & Drivers** (web framework, database, UI).

Martin gọi luật trung tâm là **Dependency Rule**: phụ thuộc trong mã nguồn chỉ được hướng vào trong. Vòng trong không được nhắc tới **tên** của bất cứ thứ gì ở vòng ngoài: class, hàm, biến, kể cả định dạng dữ liệu.

Vế cuối hay bị bỏ qua: **định dạng dữ liệu** cũng tính. Nếu `HoldSeats.Result` là một `Map<String, Object>` được thiết kế cho đúng chuẩn JSON của REST, thì application đang phụ thuộc vào "hình dạng" của tầng web dù không import gì.

### 5.3. Ba cái tên, một ý tưởng

| Ý tưởng | Hexagonal | Onion | Clean | TicketHub |
|---|---|---|---|---|
| Luật nghiệp vụ thuần | Bên trong lục giác | Domain Model, Domain Services | Entities | `domain`, `domain.error`, `domain.pricing` |
| Điều phối một hành động | Bên trong lục giác | Application Services | Use Cases | `application` |
| Hợp đồng với bên ngoài | Port | Interface ở vòng trong | Input/Output boundary | `application.port` (+ chính các use case) |
| Chi tiết kỹ thuật | Adapter | Infrastructure, UI, Tests | Interface Adapters + Frameworks & Drivers | `infrastructure`, `cli` |
| Nơi lắp ráp | (không đặt tên riêng) | (không đặt tên riêng) | Main component | `TicketHubApp` |

Khác biệt chủ yếu là **số vòng** và **tên gọi**. Luật cốt lõi giống nhau: **phụ thuộc chỉ hướng vào trong, về phía nghiệp vụ**. Khi phỏng vấn ai hỏi "ba cái này khác gì nhau", trả lời thật lòng như trên là điểm cộng, không phải điểm trừ.

---

## 6. Năm package của TicketHub

### 6.1. Đọc chính code thật

Repo đã có sẵn khung package, mỗi package có `package-info.java` ghi luật của nó:

| Package | `package-info.java` nói gì (trích nguyên văn) |
|---|---|
| `io.tickethub.domain` | "Quy tắc: package này KHÔNG được import từ application, infrastructure hay cli, và không dùng framework (Spring, Jackson...). Đây là phần sẽ được dùng lại nguyên vẹn ở M3." |
| `io.tickethub.domain.error` | "Lỗi nghiệp vụ. Tên lỗi khớp với bảng thuật ngữ... Mọi lỗi kế thừa DomainException." |
| `io.tickethub.application` | "Use case của ứng dụng: CreateEvent, HoldSeats, ConfirmBooking, SuggestSeats... Chỉ phụ thuộc vào domain và các interface trong `application.port`." |
| `io.tickethub.application.port` | "Interface mà use case cần từ bên ngoài (EventRepository, Clock...). Infrastructure cài đặt các interface này (dependency inversion)." |
| `io.tickethub.infrastructure` | "Cài đặt kỹ thuật cho các port: InMemoryEventRepository, JsonFileStore..." |
| `io.tickethub.cli` | "Lớp giao diện dòng lệnh: các lệnh picocli, REPL, in sơ đồ ghế. Chỉ đọc input, gọi use case và in kết quả; không chứa logic nghiệp vụ." |
| `io.tickethub` (`TicketHubApp`) | Javadoc: "Đây cũng là 'composition root': nơi duy nhất tạo và nối các đối tượng với nhau (dependency injection bằng tay, xem story DOM-05)." |

### 6.2. Ma trận "ai được import ai"

Đọc theo hàng: package ở cột trái **được phép import** package ở cột trên hay không.

| ↓ import → | `domain` | `application` | `application.port` | `infrastructure` | `cli` |
|---|---|---|---|---|---|
| `domain` | (nội bộ) | ❌ | ❌ | ❌ | ❌ |
| `application` | ✅ | (nội bộ) | ✅ | ❌ | ❌ |
| `application.port` | ✅ | ❌ | — | ❌ | ❌ |
| `infrastructure` | ✅ | ❌ (\*) | ✅ | — | ❌ |
| `cli` | ✅ (\*\*) | ✅ | ❌ (\*\*\*) | ❌ | — |
| `TicketHubApp` | ✅ | ✅ | ✅ | ✅ | ✅ |

- (\*) Infrastructure chỉ cần biết port và domain, không gọi use case.
- (\*\*) CLI được nhìn thấy kiểu domain: `SeatCode.parse` để đọc input, bắt `DomainException` để in thông báo, đọc `SeatStatus` để vẽ sơ đồ `.`, `H`, `X`. Đây là lựa chọn thực dụng cho M0; mục 8.3 giải thích vì sao REST ở M3 nên làm khác.
- (\*\*\*) CLI không cần biết repository. Nếu CLI tự `new InMemoryEventRepository()` thì nó đang làm việc của composition root.

Vẽ thành mũi tên (mũi tên = "import"):

```
     cli ──────────────► application ──────────► domain ◄───────────┐
      │                      │                     ▲                 │
      └──────────────────────┼─────────────────────┘                 │
                             ▼                                       │
                     application.port ───────────────────────────────┤
                             ▲                                       │
     infrastructure ─────────┴───────────────────────────────────────┘

     TicketHubApp ──► (tất cả)              domain ──► (chỉ JDK)
```

Không có mũi tên nào **đi ra** khỏi `domain`. Đó là toàn bộ ý nghĩa của "domain thuần".

### 6.3. Bốn câu hỏi để đặt một class vào đúng chỗ

Gặp một class mới, hỏi lần lượt:

1. **Nếu thay CLI bằng web, đoạn code này có còn đúng nguyên văn không?** Nếu nó là một luật ("ghế BOOKED không được giữ", "giữ nhiều ghế là tất cả hoặc không") thì nó phải đúng ở mọi giao diện → **`domain`**.
2. **Nó có chạm vào thế giới bên ngoài không** (console, file, mạng, database, đồng hồ thật, biến môi trường)? → **adapter**: đọc/ghi dữ liệu thì `infrastructure`, nói chuyện với người dùng terminal thì `cli`.
3. **Nó có điều phối nhiều bước cho một hành động của người dùng không** (lấy giờ, tải sự kiện, gọi domain, lưu lại, phối hợp hai aggregate)? → **`application`**.
4. **Nó có phải một interface mà use case cần để gọi ra ngoài không?** → **`application.port`**.

Thử với vài class thật của TicketHub:

| Class | Câu trả lời | Package |
|---|---|---|
| `SeatCode` | Luật "hàng A–Z, số 1–99" đúng ở mọi giao diện | `domain` |
| `SeatNotAvailableException` | Lỗi nghiệp vụ, đúng ở mọi giao diện | `domain.error` |
| `HoldSeats` | Lấy `now` từ `Clock`, tải `Event`, gọi `event.hold`, lưu | `application` |
| `EventRepository` | Interface use case cần | `application.port` |
| `InMemoryEventRepository` | Chạm vào lưu trữ (dù chỉ là `HashMap`) | `infrastructure` |
| `SeatMapPrinter` | In lưới `.`, `H`, `X` ra terminal | `cli` |

### 6.4. Chỗ đặc biệt: `Clock`

`package-info.java` của `application.port` liệt kê `Clock` như một port. Nhưng TicketHub không cần tự viết `interface Clock`, vì JDK đã có sẵn `java.time.Clock`: một lớp trừu tượng với nhiều cài đặt (`Clock.systemUTC()`, `Clock.systemDefaultZone()`, `Clock.fixed(...)`, `Clock.offset(...)`). Nói cách khác, JDK đã làm sẵn port và vài adapter cho bạn. Use case nhận `Clock` qua constructor; domain thì **không nhận `Clock`** mà nhận `Instant now` làm tham số (class diagram mục 3.4), nên domain còn không cần biết "đồng hồ" là gì.

### 6.5. Một chỗ "chưa đẹp" trong code hiện tại, và vì sao chấp nhận được

Biên dịch các class hiện có của repo rồi chạy `jdeps` (công cụ phân tích phụ thuộc đi kèm JDK), mình thu được:

```
$ jdeps -verbose:package -e 'io\.tickethub.*' target/classes
   io.tickethub.domain                                -> io.tickethub.domain.error
   io.tickethub.domain.error                          -> io.tickethub.domain
```

`domain` dùng `domain.error` (`Seat` ném `SeatNotAvailableException`), còn `domain.error` dùng `domain` (`SeatNotAvailableException` giữ một `SeatCode` và `SeatStatus`). Đây là một **vòng phụ thuộc giữa hai package**. Nó chấp nhận được vì cả hai nằm **trong cùng một vòng tròn** (domain): chúng luôn đi cùng nhau, không bao giờ thay cái này mà giữ cái kia. Vòng phụ thuộc **giữa hai tầng khác nhau** (ví dụ `domain` ↔ `infrastructure`) thì không bao giờ chấp nhận được, vì nó phá luật hướng vào trong.

---

## 7. Lần theo một lệnh qua mọi tầng: `seat hold`

Bây giờ đi trọn một vòng, từ phím Enter tới dòng chữ trên màn hình. Các đoạn code dưới đây là **phác thảo** (đã lược bớt) để thấy luồng, chưa phải lời giải SEAT-03. Cờ `--customer` là giả định của bài, backlog chưa chốt cách truyền mã khách.

### 7.1. Toàn cảnh

```mermaid
sequenceDiagram
    actor U as Khách ở terminal
    participant C as cli SeatCommand
    participant H as application HoldSeats
    participant K as Clock
    participant R as infrastructure InMemoryEventRepository
    participant E as domain Event
    U->>C: seat hold e1 A1 A2 --ttl 600 --customer u1
    C->>C: SeatCode.parse cho từng mã, tạo Command
    C->>H: execute(command)
    H->>K: instant()
    K-->>H: now = 20:00
    H->>R: findById(EventId e1)
    R-->>H: Event e1
    H->>E: expireHolds(now)
    H->>E: hold(u1, A1 A2, now, 10 phút)
    E-->>H: Hold h-7f3a, hết hạn 20:10
    H->>R: save(event)
    H-->>C: Result(h-7f3a, 20:10)
    C-->>U: Đã giữ A1, A2. Mã giữ h-7f3a
```

Lưu ý: `HoldSeats` chỉ biết `EventRepository`. Mũi tên `H->>R` trong sơ đồ là **lúc chạy**, đối tượng thật nhận lời gọi là `InMemoryEventRepository` (mục 3.1).

### 7.2. Từng bước, kèm "hình dạng" của dữ liệu

**Bước 0, terminal.** Dữ liệu là **một chuỗi**: `"seat hold e1 A1 A2 --ttl 600 --customer u1"`. Chưa có gì được kiểm tra.

**Bước 1, picocli (bên trong `cli`).** Picocli tách chuỗi và gán vào các field có annotation:

| Field | Giá trị | Kiểu |
|---|---|---|
| `eventId` | `"e1"` | `String` |
| `seats` | `["A1", "A2"]` | `List<String>` |
| `ttlSeconds` | `600` | `long` |
| `customer` | `"u1"` | `String` |

Nếu người dùng gõ `--ttl abc`, picocli báo lỗi cú pháp và trả exit code `2` (`CommandLine.ExitCode.USAGE`) **trước khi** chạm tới use case. Đây là lỗi của giao diện, không phải lỗi nghiệp vụ.

**Bước 2, CLI dịch sang ngôn ngữ của application.** Chuỗi thô được đổi thành **value object**:

```java
// trong SeatCommand.call() — phác thảo
var command = new HoldSeats.Command(
    new EventId(eventId),
    new CustomerId(customer),
    seats.stream().map(SeatCode::parse).collect(toSet()),   // "A0" → InvalidInputException ngay tại đây
    Duration.ofSeconds(ttlSeconds));
```

Để ý ai kiểm tra định dạng mã ghế: **`SeatCode.parse`, tức domain**. CLI không tự viết regex `[A-Z][1-9][0-9]?`. Nếu CLI tự viết, M3 sẽ phải viết lại regex đó cho REST, và lại có hai luật lệch nhau như mục 1.2.

**Bước 3, use case điều phối.** Dữ liệu giờ là `Command` (một record bất biến):

```java
// HoldSeats.execute — phác thảo
public Result execute(Command c) {
  Instant now = clock.instant();                                   // (a) hỏi giờ qua port
  Event event = events.findById(c.eventId())                       // (b) tải aggregate qua port
      .orElseThrow(() -> new EventNotFoundException(c.eventId()));
  event.expireHolds(now);                                          // (c) nhả hold quá hạn (G0.09)
  Hold hold = event.hold(c.customer(), c.seats(), now, c.ttl());   // (d) giao cho domain
  events.save(event);                                              // (e) lưu qua port
  return new Result(hold.id(), hold.expiresAt());                  // (f) trả kết quả, không in gì
}
```

Đếm số dòng **luật nghiệp vụ** trong `execute`: **không dòng nào**. Use case không biết ghế nào trống, không biết thế nào là all-or-nothing. Nó chỉ biết **thứ tự các bước**. Nếu bạn thấy một `if (seat.status() == ...)` trong use case, đó là luật đang bị rò ra ngoài domain.

**Bước 4, domain quyết định.** `Event.hold` làm việc theo hai pha:

```
Trước:            A1 .   A2 .   A3 .
Pha 1 (kiểm tra): A1 trống? có.  A2 trống? có.   → chưa đổi gì
Pha 2 (đổi):      A1 H   A2 H   A3 .
Tạo Hold h-7f3a { seats = {A1, A2}, expiresAt = 20:10, status = ACTIVE },
đưa vào heap theo expiresAt (G0.09)
```

**Bước 5, infrastructure lưu.** `InMemoryEventRepository.save` chỉ là `map.put(event.id(), event)`. Ở M0, đối tượng vốn nằm sẵn trong bộ nhớ nên `save` gần như không làm gì. Vẫn **phải gọi**, vì đến M3 cài đặt JDBC sẽ thật sự ghi xuống database. Use case viết đúng một lần, chạy đúng với cả hai.

**Bước 6, quay ra.** `Result(holdId, expiresAt)` đi ngược về CLI. CLI mới là nơi quyết định **cách hiển thị**: định dạng giờ theo múi giờ Việt Nam, chọn câu chữ tiếng Việt, exit code `0`.

### 7.3. Khi có lỗi: lỗi đi ngược ra thế nào?

Giả sử A2 đã có người giữ (`HELD`).

```
Pha 1: A1 trống? có.  A2 trống? KHÔNG → ném SeatNotAvailableException(A2, HELD)
       (chưa sang pha 2, nên A1 vẫn là "."  ← đây là "all-or-nothing")

domain Event.hold        ──ném──►  SeatNotAvailableException
application HoldSeats    ──không bắt, để lỗi đi qua──►  (không gọi save)
cli SeatCommand          ──bắt DomainException──► in "Ghế A2 không còn trống (trạng thái: HELD)", trả exit code 1
```

Ba quyết định đáng chú ý:

1. **Use case không bắt lỗi nghiệp vụ.** Nó không biết nên hiển thị thế nào. Nó chỉ cần đảm bảo không lưu trạng thái dở dang.
2. **CLI bắt `DomainException` (lớp cha chung), không bắt `Exception`.** Javadoc của `DomainException` trong repo ghi rõ: "Tầng CLI chỉ cần bắt `DomainException` để in thông báo thân thiện". Lỗi lập trình (`NullPointerException`) không do người dùng gây ra, nên để nó lộ ra với stack trace (hoặc in khi có `--debug` ở INF-07).
3. **Thông điệp lỗi đến từ domain** (`"Ghế %s không còn trống (trạng thái: %s)"`). Nhờ vậy CLI và REST nói cùng một câu.

Nếu Pha 1 và Pha 2 bị gộp làm một (vừa kiểm tra vừa đổi), trạng thái sau lỗi sẽ là:

| Ghế | Đúng (hai pha) | Sai (gộp một pha) |
|---|---|---|
| A1 | `.` | `H` ← giữ dở, không thuộc hold nào, không bao giờ hết hạn |
| A2 | `H` (của người khác) | `H` (của người khác) |

Ghế A1 bị "treo" vĩnh viễn. Không tầng nào ngoài domain có thể ngăn lỗi này, nên luật all-or-nothing **phải** nằm trong `Event`.

### 7.4. Bảng "ai biết gì"

| | Biết picocli? | Biết `HashMap`/SQL? | Biết luật all-or-nothing? | Biết giờ hiện tại? | Biết câu chữ hiển thị? |
|---|---|---|---|---|---|
| `cli` | ✅ | ❌ | ❌ | ❌ | ✅ |
| `application` | ❌ | ❌ | ❌ | ✅ (qua `Clock`) | ❌ |
| `domain` | ❌ | ❌ | ✅ | ❌ (nhận `now` từ ngoài) | Chỉ thông điệp lỗi |
| `infrastructure` | ❌ | ✅ | ❌ | ❌ | ❌ |

Mỗi cột chỉ có một hoặc hai dấu ✅. Đó là dấu hiệu của **separation of concerns**: mỗi mối quan tâm chỉ sống ở một nơi, nên khi nó đổi, chỉ một nơi phải sửa.

> ✅ **Tự kiểm tra 7.** (a) Nếu bỏ dòng `event.expireHolds(now)` ở bước 3(c), lỗi gì có thể xảy ra? (b) Dòng đó nên nằm trong use case hay trong `Event.hold`?
> <details><summary>Đáp án</summary>(a) Một ghế mà hold đã hết hạn từ lâu vẫn hiện <code>H</code>, và khách mới nhận <code>SeatNotAvailableException</code> dù ghế lẽ ra đã trống. (b) Cả hai cách đều giữ được luật. Đặt trong use case (như G0.09 đề xuất) thì mọi lệnh đụng tới ghế gọi cùng một bước "dọn trước", dễ thấy. Đặt bên trong <code>Event.hold</code> thì lệnh hold không thể quên, nhưng các lệnh khác (xem sơ đồ, confirm) cũng phải tự gọi. Điều quan trọng là quyết định một lần, ghi lại, và test ca "hold hết hạn nhưng chưa ai dọn" ở cả lệnh hold lẫn confirm.</details>

---

## 8. Cùng một domain, cắm thêm adapter REST ở M3

### 8.1. Cái gì đổi, cái gì không

Ở M3, TicketHub có REST API (Spring Boot) và PostgreSQL. Nếu DOM-05 làm đúng, đây là bảng thay đổi:

| Package | M0 → M3 | Số dòng phải sửa |
|---|---|---|
| `domain` | Không đổi | **0** |
| `application` | Không đổi (có thể thêm chỗ đánh dấu transaction, xem 8.4) | **0** đến vài dòng |
| `application.port` | Không đổi | **0** |
| `infrastructure` | **Thêm** `JdbcEventRepository` (giữ bản in-memory cho test) | Code mới |
| `cli` | Không đổi, CLI vẫn chạy được | **0** |
| `web` (mới) | **Thêm** controller | Code mới |
| Composition root | Spring tự lắp thay cho `TicketHubApp` | Thay đổi |

Đây là lời hứa của `package-info.java` trong `domain`: "phần sẽ được dùng lại nguyên vẹn ở M3".

### 8.2. Controller là một driving adapter khác

Đoạn dưới đây là mã M3 (đã lược import). Mình đã biên dịch thử với spring-web 6.2.10 cùng các class domain thật của repo (`SeatCode`, `DomainException`, `SeatNotAvailableException`); riêng `HoldSeats`, `EventId`, `CustomerId` là bản rút gọn chỉ để biên dịch.

```java
package io.tickethub.web;

/** Driving adapter thứ hai (M3): HTTP/JSON thay cho dòng lệnh. */
@RestController
@RequestMapping("/events/{eventId}/holds")
class HoldController {

  record HoldRequest(String customerId, List<String> seats) {}

  record HoldResponse(String holdId, Instant expiresAt) {}

  private final HoldSeats holdSeats;

  HoldController(HoldSeats holdSeats) {
    this.holdSeats = holdSeats;
  }

  @PostMapping
  ResponseEntity<HoldResponse> hold(@PathVariable String eventId, @RequestBody HoldRequest body) {
    var command =
        new HoldSeats.Command(
            new EventId(eventId),
            new CustomerId(body.customerId()),
            body.seats().stream().map(SeatCode::parse).collect(toSet()),
            Duration.ofMinutes(10));
    var result = holdSeats.execute(command);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(new HoldResponse(result.holdId().value(), result.expiresAt()));
  }

  @ExceptionHandler(SeatNotAvailableException.class)
  ResponseEntity<String> conflict(SeatNotAvailableException e) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
  }

  @ExceptionHandler(DomainException.class)
  ResponseEntity<String> badRequest(DomainException e) {
    return ResponseEntity.badRequest().body(e.getMessage());
  }
}
```

So với `SeatCommand` của CLI: **cùng một khuôn** ba bước. (1) Dịch input (JSON thay cho chữ gõ) thành `Command`. (2) Gọi `holdSeats.execute`. (3) Dịch kết quả hoặc lỗi sang ngôn ngữ của kênh mình (mã HTTP `201`/`409`/`400` thay cho exit code `0`/`1`). Không có dòng luật nghiệp vụ nào.

Chi tiết đáng chú ý: khi có nhiều `@ExceptionHandler`, Spring chọn handler khớp **gần nhất** với kiểu lỗi trong cây kế thừa. `SeatNotAvailableException` vào handler 409; mọi `DomainException` khác (như `InvalidInputException` khi gõ `"A0"`) rơi vào handler 400. Cây kế thừa của `domain.error` giúp adapter ánh xạ lỗi sang mã HTTP gọn gàng.

### 8.3. Có nên để kiểu domain đi ra ngoài API?

Ở CLI, ta cho phép dùng thẳng `SeatCode`, `SeatStatus`. Ở REST, controller trên **không** trả `Event` hay `Hold` ra JSON, mà dùng record riêng `HoldResponse`. Vì sao khác nhau?

| | Trả thẳng đối tượng domain ra JSON | Dùng DTO riêng (`HoldRequest`, `HoldResponse`) |
|---|---|---|
| Số code | Ít hơn | Thêm vài record và đoạn chuyển đổi |
| Đổi tên field trong domain | **Làm vỡ API** của mọi client (app mobile, đối tác) | API không đổi, chỉ sửa đoạn chuyển đổi |
| Lộ dữ liệu | Dễ lộ field nội bộ | Chỉ lộ những gì khai báo |
| Annotation JSON | Phải gắn annotation Jackson vào domain, phá luật "domain không dùng framework" | Annotation (nếu cần) nằm ở DTO trong `web` |

API là **hợp đồng với người ngoài**, và người ngoài không thể sửa code theo bạn. Terminal của chính bạn thì có thể. Vì thế: CLI dùng kiểu domain là chấp nhận được; REST nên dùng DTO (DTO, data transfer object: đối tượng chỉ để chở dữ liệu qua ranh giới, không có hành vi).

### 8.4. Những chuyện mới phát sinh ở M3 (nói thật)

Kiến trúc sạch không làm mọi thứ miễn phí. Ở M3 bạn sẽ gặp:

1. **Transaction đặt ở đâu?** Ranh giới transaction tự nhiên là **một lần gọi use case**: tải, sửa, lưu phải cùng thành công hoặc cùng thất bại. Spring làm việc này bằng `@Transactional`. Nhưng gắn annotation Spring vào `HoldSeats` thì `application` bắt đầu phụ thuộc framework. Hai lựa chọn: (a) chấp nhận, vì đó chỉ là một annotation và lợi ích lớn hơn; (b) giữ `HoldSeats` sạch, bọc nó bằng một decorator ([G3.04](04-pattern-structural.md)) hoặc cấu hình transaction từ bên ngoài. Nhiều team chọn (a). Điều quan trọng là **quyết định có chủ đích và ghi vào ADR**, không phải để nó tự rò vào.
2. **Ánh xạ domain ↔ bảng.** Domain không có annotation JPA, nên `JdbcEventRepository` phải tự chuyển `Event` thành các dòng trong bảng ghế, bảng hold và ngược lại. Đây là code thêm, có thể vài trăm dòng. Đổi lại, domain không bị bảng database "nặn" hình.
3. **Concurrency đổi chỗ.** Ở M0, chống bán trùng bằng khóa trong bộ nhớ (CONC-02). Ở M3, hai máy chủ không dùng chung bộ nhớ, nên phải khóa ở database hoặc Redis ([G4.07](../gd4-backend/07-locking-db.md)). Domain vẫn giữ luật "không bán trùng"; adapter lo cách khóa.

---

## 9. Giữ ranh giới: quy ước sẽ bị phá nếu không có công cụ

Quy ước "domain không import cli" rất dễ bị phá lúc vội: IDE gợi ý import, bạn bấm Enter, xong. Có bốn mức bảo vệ, từ yếu đến mạnh.

### 9.1. Mức 1, review bằng mắt

Mỗi PR, mở các file trong `domain` và nhìn khối `import` ([G1.10](../gd1-cong-cu/10-code-review.md)). Rẻ, nhưng phụ thuộc trí nhớ và sự tỉnh táo.

### 9.2. Mức 2, `jdeps`: có sẵn trong JDK

```bash
./mvnw -q compile
jdeps -verbose:package -e 'io\.tickethub.*' target/classes
```

- `-verbose:package`: in phụ thuộc ở mức package.
- `-e <regex>`: chỉ in những phụ thuộc mà package **đích** khớp regex, ở đây là các package của chính TicketHub (bỏ qua `java.lang`, `java.util`...).

Đọc output: mỗi dòng `A -> B` nghĩa là "package A dùng package B". Tìm dòng nào bắt đầu bằng `io.tickethub.domain` mà trỏ tới `application`, `infrastructure` hay `cli`. Có là vi phạm. Đây là công cụ để **soát bằng tay**; nó không tự làm build đỏ.

### 9.3. Mức 3, ArchUnit: biến luật kiến trúc thành unit test

[ArchUnit](https://www.archunit.org/) là thư viện đọc file `.class` rồi kiểm tra luật bạn viết bằng Java. Vi phạm thì test đỏ, CI đỏ, PR không merge được.

```java
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

class ArchitectureTest {

  @Test
  void domainDoesNotDependOnOuterLayers() {
    var classes = new ClassFileImporter().importPackages("io.tickethub");
    noClasses()
        .that()
        .resideInAPackage("io.tickethub.domain..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "io.tickethub.application..", "io.tickethub.infrastructure..", "io.tickethub.cli..")
        .check(classes);
  }
}
```

`..` ở cuối tên package nghĩa là "package này và mọi package con". Mình đã chạy luật này (ArchUnit 1.5.1) trên một bộ class có `domain.Event` cố tình gọi `cli.ConsolePrinter`. Thông điệp lỗi chỉ đúng dòng vi phạm:

```
Architecture Violation [Priority: MEDIUM] - Rule 'no classes that reside in a package
'io.tickethub.domain..' should depend on classes that reside in any package
['io.tickethub.application..', 'io.tickethub.infrastructure..', 'io.tickethub.cli..']'
was violated (1 times):
Method <io.tickethub.domain.Event.hold(java.lang.String)> calls method
<io.tickethub.cli.ConsolePrinter.print(java.lang.String)> in (Event.java:6)
```

Muốn kiểm tra **cả ma trận ở mục 6.2** trong một luật, ArchUnit có `layeredArchitecture()` (cũng đã chạy thử):

```java
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

layeredArchitecture()
    .consideringOnlyDependenciesInLayers()
    .layer("Root").definedBy("io.tickethub")
    .layer("Cli").definedBy("io.tickethub.cli..")
    .layer("Application").definedBy("io.tickethub.application")
    .layer("Port").definedBy("io.tickethub.application.port..")
    .layer("Infrastructure").definedBy("io.tickethub.infrastructure..")
    .layer("Domain").definedBy("io.tickethub.domain..")
    .whereLayer("Root").mayNotBeAccessedByAnyLayer()
    .whereLayer("Cli").mayOnlyBeAccessedByLayers("Root")
    .whereLayer("Infrastructure").mayOnlyBeAccessedByLayers("Root")
    .whereLayer("Application").mayOnlyBeAccessedByLayers("Root", "Cli")
    .whereLayer("Port").mayOnlyBeAccessedByLayers("Application", "Infrastructure", "Root")
    .whereLayer("Domain")
    .mayOnlyBeAccessedByLayers("Application", "Port", "Infrastructure", "Cli", "Root")
    .check(classes);
```

Để ý: `"io.tickethub.application"` **không có** `..`, nên layer Application không nuốt luôn `application.port`. Còn `"io.tickethub"` (không `..`) chỉ khớp đúng package gốc chứa `TicketHubApp`.

Ghi chú cài đặt: thêm dependency `com.tngtech.archunit:archunit` scope `test`. Dùng artifact lõi `archunit` và gọi `.check(classes)` trong một `@Test` bình thường như trên chạy được với bất kỳ phiên bản JUnit nào, kể cả JUnit 6 mà repo đang dùng. (ArchUnit còn có artifact `archunit-junit5` với annotation `@AnalyzeClasses`, `@ArchTest`; nếu muốn dùng, tự kiểm tra nó chạy được với JUnit Platform của repo.) Thêm dependency là một quyết định nên nêu trong PR.

### 9.4. Mức 4, tách Maven module

```
tickethub/
├── tickethub-domain/          pom.xml: KHÔNG có dependency nào tới module khác
├── tickethub-application/     pom.xml: phụ thuộc tickethub-domain
├── tickethub-infrastructure/  pom.xml: phụ thuộc tickethub-application
└── tickethub-cli/             pom.xml: phụ thuộc application, infrastructure (để lắp ráp)
```

Domain **không thể** import CLI vì class của CLI không có trên classpath khi biên dịch domain. Vi phạm không còn là "test đỏ" mà là "**không biên dịch được**", đúng như phép thử ở mục 3.3.

| Mức | Bắt lỗi lúc nào | Chi phí | Hợp với M0? |
|---|---|---|---|
| Review | Khi có người nhớ nhìn | 0 | Luôn làm |
| `jdeps` | Khi bạn chạy tay | 0, có sẵn trong JDK | Dùng khi muốn soát nhanh |
| **ArchUnit** | Mỗi lần `mvn verify`, trên CI | Một dependency test, một file test | **Nên làm ở DOM-05** |
| Maven module | Mỗi lần biên dịch | Cấu trúc build phức tạp hơn, 4–5 file `pom.xml` | Chưa cần; cân nhắc ở M2 khi chia module nghiệp vụ |

Java còn có JPMS (`module-info.java`, chỉ `exports` những package công khai). Nó mạnh, nhưng thêm độ phức tạp với các thư viện dùng reflection (picocli, Jackson, sau này Spring). Ở M0 chưa cần.

---

## 10. Luyện tập

Viết các file nháp **ngoài repo** và chạy bằng `java TenFile.java`.

### Bài 1: đặt class vào đúng package

Dùng bốn câu hỏi ở mục 6.3: `HoldExpiredException`, `JsonFileEventStore`, `ConfirmBooking`, `SeatMapPrinter`, `BookingRepository`, `EarlyBirdPricing`, `SeatSuggester` (tìm N ghế liền nhau tốt nhất), `SystemClockProvider` (một class chỉ để trả `Clock.systemUTC()`), `HoldResultFormatter` (đổi `Result` thành câu tiếng Việt).

<details>
<summary>Đáp án</summary>

| Class | Package | Lý do |
|---|---|---|
| `HoldExpiredException` | `domain.error` | Lỗi nghiệp vụ, có trong glossary mục 4 |
| `JsonFileEventStore` | `infrastructure` | Đọc/ghi file |
| `ConfirmBooking` | `application` | Phối hợp `Event` và `Booking` (class diagram mục 3.3) |
| `SeatMapPrinter` | `cli` | In ra terminal |
| `BookingRepository` | `application.port` | Interface use case cần |
| `EarlyBirdPricing` | `domain.pricing` | Luật giá, đúng ở mọi giao diện |
| `SeatSuggester` | `domain` | "Thế nào là tốt nhất" là luật nghiệp vụ; nó chỉ đọc sơ đồ ghế, không I/O |
| `SystemClockProvider` | Không cần class này | Gọi `Clock.systemUTC()` thẳng trong composition root là đủ. Thêm một class bọc là thêm một lớp không có lý do |
| `HoldResultFormatter` | `cli` | Cách trình bày cho terminal. REST sẽ có cách trình bày riêng (JSON) |

</details>

### Bài 2: tìm lỗi kiến trúc

Mỗi đoạn có đúng một lỗi kiến trúc. Chỉ ra lỗi, hậu quả cụ thể, và cách sửa.

```java
// (a) trong io.tickethub.cli.SeatCommand
if (seats.size() > 8) { System.out.println("Tối đa 8 ghế"); return 1; }

// (b) trong io.tickethub.domain.Event
import picocli.CommandLine.Help.Ansi;
String render() { return Ansi.AUTO.string("@|red X|@"); }

// (c) trong io.tickethub.application.HoldSeats
for (SeatCode code : c.seats()) {
  if (event.seatMap().seat(code).status() != SeatStatus.AVAILABLE) throw new SeatNotAvailableException(...);
}
event.hold(...);

// (d) trong io.tickethub.infrastructure
public interface EventRepository { ... }

// (e) trong io.tickethub.cli.SeatCommand
private final HoldSeats holdSeats = new HoldSeats(new InMemoryEventRepository(), Clock.systemUTC());
```

<details>
<summary>Đáp án</summary>

- **(a)** Luật nghiệp vụ nằm ở adapter. REST ở M3 sẽ bỏ qua luật hoặc phải chép lại. Sửa: đưa vào `Event.hold`, ném `InvalidInputException`; CLI chỉ bắt `DomainException` và in.
- **(b)** Domain import picocli, phá luật trong `package-info.java`. Hậu quả: domain không dùng lại được ở M3 nếu không kéo theo picocli; mã màu terminal vô nghĩa với JSON. Sửa: domain chỉ cung cấp dữ liệu (`SeatStatus`); `SeatMapPrinter` ở `cli` quyết định tô màu.
- **(c)** Luật all-or-nothing bị chép ra use case, và use case "thò tay" vào `Seat` bên trong aggregate, vượt qua aggregate root ([G3.09](09-ddd.md)). Hậu quả: hai nơi kiểm tra, dễ lệch nhau; luồng khác (hàng chờ tự giữ ghế ở SEAT-07) có thể quên kiểm tra. Sửa: xóa vòng lặp, để `event.hold` tự kiểm tra.
- **(d)** Port nằm sai chỗ, mũi tên không được đảo (mục 3.4). Sửa: chuyển về `application.port`.
- **(e)** CLI tự tạo adapter hạ tầng, làm việc của composition root. Hậu quả: không test được `SeatCommand` với repository khác; có thể vô tình có hai `InMemoryEventRepository` khác nhau (lệnh hold và lệnh xem sơ đồ nhìn hai "database" khác nhau). Sửa: `SeatCommand` nhận `HoldSeats` qua constructor; `TicketHubApp` tạo mọi thứ đúng một lần.

</details>

### Bài 3: ứng dụng Hexagonal thu nhỏ, hai adapter

Viết một file `MiniHex.java` gồm, theo thứ tự trong file:

1. **Domain:** `enum SeatStatus`, `DomainException`, các record `EventId`, `CustomerId`, `HoldId`, và class `Event` giữ `Map<String, SeatStatus>` (mã ghế là `String` cho gọn) với method `HoldId hold(CustomerId, Set<String>)` theo kiểu **hai pha**. Thêm `String render()` in dạng `A1:H A2:A`.
2. **Port:** `interface EventRepository { Optional<Event> findById(EventId); void save(Event); }`.
3. **Application:** `HoldSeats` với record lồng `Command(EventId, CustomerId, Set<String>)` và `Result(HoldId, Instant heldAt)`, nhận `EventRepository` và `Clock` qua constructor.
4. **Infrastructure:** `InMemoryEventRepository` dùng `HashMap`.
5. **CLI adapter:** `int run(String line)` đọc dạng `seat hold e1 A1 A2 --customer u1`, in `[cli] Đã giữ [A1, A2]. Mã giữ: e1-h1` hoặc `[cli] Lỗi: ...`, trả exit code.
6. **HTTP adapter:** dùng `com.sun.net.httpserver.HttpServer` có sẵn trong JDK (module `jdk.httpserver`), nghe ở cổng ngẫu nhiên (`new InetSocketAddress("127.0.0.1", 0)`), xử lý `POST /events/{id}/holds` với body `customer=u3&seats=A3,A4`, trả `201 {"holdId":"..."}` hoặc `409 {"error":"..."}`.
7. **`main` (composition root):** tạo sự kiện `e1` có ghế A1–A4, dùng `Clock.fixed(...)`, rồi chạy kịch bản: CLI giữ A1 A2 cho u1; CLI giữ A2 A3 cho u2; in exit code và sơ đồ; khởi động HTTP adapter; dùng `java.net.http.HttpClient` gửi hai request giữ `A3,A4` rồi `A4` cho u3; in sơ đồ cuối.

**Kết quả mong đợi** (mình đã chạy lời giải bên dưới bằng JDK 21; trên Windows, nếu terminal hiện sai dấu tiếng Việt thì chạy `java -Dstdout.encoding=UTF-8 MiniHex.java`):

```
[cli] Đã giữ [A1, A2]. Mã giữ: e1-h1
[cli] Lỗi: Ghế A2 không còn trống (HELD)
exit code = 1 | sơ đồ: A1:H A2:H A3:A A4:A
[http] 201 {"holdId":"e1-h2"}
[http] 409 {"error":"Ghế A4 không còn trống (HELD)"}
sơ đồ cuối: A1:H A2:H A3:H A4:H
```

Đối chiếu từng dòng: dòng 3 chứng minh all-or-nothing (A3 vẫn `A` dù lệnh thứ hai có A3); dòng 4–5 chứng minh **cùng một `HoldSeats`, cùng một `Event`** phục vụ cả hai adapter (mã giữ tiếp tục đếm thành `e1-h2`).

**Câu hỏi sau khi làm xong:** đếm số dòng bạn phải sửa trong phần domain và application khi thêm HTTP adapter. Nếu khác 0, có gì đó đang sai.

<details>
<summary>💡 Gợi ý</summary>

- CLI: `Arrays.asList(line.trim().split("\\s+"))`, tìm vị trí `--customer` bằng `indexOf`, mã ghế là `subList(3, flag)`. Dùng `LinkedHashSet` để giữ thứ tự in.
- HTTP: `server.createContext("/events/", handler)`. Lấy `eventId` từ `exchange.getRequestURI().getPath().split("/")[2]`. Nhớ gọi `sendResponseHeaders(status, bytes.length)` **trước khi** ghi body, và đóng `getResponseBody()`.
- Gọi `server.stop(0)` ở cuối, nếu không chương trình không thoát.

</details>

<details>
<summary>🔑 Lời giải đầy đủ (chỉ mở sau khi tự làm)</summary>

```java
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

public class MiniHex {

  // ===================== DOMAIN: chỉ dùng JDK =====================

  enum SeatStatus { AVAILABLE, HELD, BOOKED }

  static final class DomainException extends RuntimeException {
    DomainException(String message) {
      super(message);
    }
  }

  record EventId(String value) {}

  record CustomerId(String value) {}

  record HoldId(String value) {}

  /** Aggregate root, đơn giản hóa: mã ghế là String, chưa có TTL. */
  static final class Event {
    private final EventId id;
    private final Map<String, SeatStatus> seats = new TreeMap<>();
    private int holdCounter = 0;

    Event(EventId id, List<String> seatCodes) {
      this.id = id;
      seatCodes.forEach(code -> seats.put(code, SeatStatus.AVAILABLE));
    }

    EventId id() {
      return id;
    }

    /** Giữ nhiều ghế theo kiểu tất cả hoặc không. */
    HoldId hold(CustomerId customer, Set<String> codes) {
      for (String code : codes) { // pha 1: chỉ kiểm tra, chưa đổi gì
        SeatStatus status = seats.get(code);
        if (status == null) {
          throw new DomainException("Không tìm thấy ghế " + code);
        }
        if (status != SeatStatus.AVAILABLE) {
          throw new DomainException("Ghế " + code + " không còn trống (" + status + ")");
        }
      }
      codes.forEach(code -> seats.put(code, SeatStatus.HELD)); // pha 2: đổi trạng thái
      holdCounter++;
      return new HoldId(id.value() + "-h" + holdCounter);
    }

    String render() {
      return seats.entrySet().stream()
          .map(e -> e.getKey() + ":" + e.getValue().name().charAt(0))
          .collect(Collectors.joining(" "));
    }
  }

  // ===================== APPLICATION + PORT =====================

  /** Driven port: use case cần, infrastructure cài đặt. */
  interface EventRepository {
    Optional<Event> findById(EventId id);

    void save(Event event);
  }

  /** Use case: điều phối, không chứa luật nghiệp vụ. */
  static final class HoldSeats {
    record Command(EventId eventId, CustomerId customer, Set<String> seats) {}

    record Result(HoldId holdId, Instant heldAt) {}

    private final EventRepository events;
    private final Clock clock;

    HoldSeats(EventRepository events, Clock clock) {
      this.events = events;
      this.clock = clock;
    }

    Result execute(Command command) {
      Event event =
          events
              .findById(command.eventId())
              .orElseThrow(
                  () -> new DomainException("Không tìm thấy sự kiện " + command.eventId().value()));
      HoldId holdId = event.hold(command.customer(), command.seats());
      events.save(event);
      return new Result(holdId, clock.instant());
    }
  }

  // ===================== INFRASTRUCTURE: driven adapter =====================

  static final class InMemoryEventRepository implements EventRepository {
    private final Map<EventId, Event> store = new HashMap<>();

    @Override
    public Optional<Event> findById(EventId id) {
      return Optional.ofNullable(store.get(id));
    }

    @Override
    public void save(Event event) {
      store.put(event.id(), event);
    }
  }

  // ===================== CLI: driving adapter =====================

  static final class CliAdapter {
    private final HoldSeats holdSeats;
    private final PrintStream out;

    CliAdapter(HoldSeats holdSeats, PrintStream out) {
      this.holdSeats = holdSeats;
      this.out = out;
    }

    /** Ví dụ: "seat hold e1 A1 A2 --customer u1". Trả về exit code. */
    int run(String line) {
      List<String> words = Arrays.asList(line.trim().split("\\s+"));
      int flag = words.indexOf("--customer");
      var seats = new LinkedHashSet<>(words.subList(3, flag));
      var command =
          new HoldSeats.Command(
              new EventId(words.get(2)), new CustomerId(words.get(flag + 1)), seats);
      try {
        var result = holdSeats.execute(command);
        out.println("[cli] Đã giữ " + seats + ". Mã giữ: " + result.holdId().value());
        return 0;
      } catch (DomainException e) {
        out.println("[cli] Lỗi: " + e.getMessage());
        return 1;
      }
    }
  }

  // ===================== WEB: một driving adapter khác =====================

  static final class HttpAdapter {
    private final HoldSeats holdSeats;
    private final HttpServer server;

    HttpAdapter(HoldSeats holdSeats) throws IOException {
      this.holdSeats = holdSeats;
      this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext("/events/", this::handle);
    }

    int start() {
      server.start();
      return server.getAddress().getPort();
    }

    void stop() {
      server.stop(0);
    }

    /** POST /events/{id}/holds, body: customer=u3&seats=A3,A4 */
    private void handle(HttpExchange exchange) throws IOException {
      String eventId = exchange.getRequestURI().getPath().split("/")[2];
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      Map<String, String> form =
          Arrays.stream(body.split("&"))
              .map(pair -> pair.split("=", 2))
              .collect(Collectors.toMap(kv -> kv[0], kv -> kv[1]));
      var command =
          new HoldSeats.Command(
              new EventId(eventId),
              new CustomerId(form.get("customer")),
              new LinkedHashSet<>(Arrays.asList(form.get("seats").split(","))));
      int status;
      String json;
      try {
        var result = holdSeats.execute(command);
        status = 201;
        json = "{\"holdId\":\"" + result.holdId().value() + "\"}";
      } catch (DomainException e) {
        status = 409;
        json = "{\"error\":\"" + e.getMessage() + "\"}";
      }
      byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
      exchange.sendResponseHeaders(status, bytes.length);
      try (var os = exchange.getResponseBody()) {
        os.write(bytes);
      }
    }
  }

  // ===================== COMPOSITION ROOT =====================

  public static void main(String[] args) throws Exception {
    var repo = new InMemoryEventRepository();
    var clock = Clock.fixed(Instant.parse("2027-03-01T13:00:00Z"), ZoneOffset.UTC);
    repo.save(new Event(new EventId("e1"), List.of("A1", "A2", "A3", "A4")));
    var holdSeats = new HoldSeats(repo, clock);

    var cli = new CliAdapter(holdSeats, System.out);
    cli.run("seat hold e1 A1 A2 --customer u1");
    int code = cli.run("seat hold e1 A2 A3 --customer u2");
    System.out.println("exit code = " + code + " | sơ đồ: " + repo.findById(new EventId("e1")).orElseThrow().render());

    var http = new HttpAdapter(holdSeats);
    int port = http.start();
    var client = HttpClient.newHttpClient();
    for (String seats : List.of("A3,A4", "A4")) {
      var request =
          HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/events/e1/holds"))
              .POST(HttpRequest.BodyPublishers.ofString("customer=u3&seats=" + seats))
              .build();
      var response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      System.out.println("[http] " + response.statusCode() + " " + response.body());
    }
    http.stop();
    System.out.println("sơ đồ cuối: " + repo.findById(new EventId("e1")).orElseThrow().render());
  }
}
```

**Giới hạn của bài tập này:** mọi thứ nằm trong một file, các class lồng nhau thấy được nhau, nên trình biên dịch **không** chặn domain gọi ra CLI. Ở repo thật, việc tách package cộng với ArchUnit (mục 9.3) mới giữ được ranh giới. Bài tập chỉ để bạn cảm nhận "thêm adapter mà không sửa lõi".

</details>

### Bài 4: viết luật ArchUnit

Viết luật: "không class nào trong `cli` được phụ thuộc vào `infrastructure`" (bắt được lỗi (e) của Bài 2).

<details>
<summary>Đáp án</summary>

```java
noClasses()
    .that()
    .resideInAPackage("io.tickethub.cli..")
    .should()
    .dependOnClassesThat()
    .resideInAPackage("io.tickethub.infrastructure..")
    .check(classes);
```

Với đoạn (e), ArchUnit báo một dòng dạng `Constructor <io.tickethub.cli.SeatCommand.<init>()> calls constructor <io.tickethub.infrastructure.InMemoryEventRepository.<init>()>`. Luật `layeredArchitecture()` ở mục 9.3 cũng bắt được lỗi này, vì Infrastructure chỉ cho Root truy cập; mình đã chạy và thấy đúng dòng trên.

</details>

### Bài 5: đọc output `jdeps`

Một bạn chạy `jdeps -verbose:package -e 'io\.tickethub.*' target/classes` và nhận được kết quả dưới đây (đây là output thật khi chạy trên bộ class cố tình sai mà mình dùng ở mục 9.3, đã bỏ cột cuối):

```
   io.tickethub                    -> io.tickethub.application
   io.tickethub                    -> io.tickethub.application.port
   io.tickethub                    -> io.tickethub.infrastructure
   io.tickethub.application        -> io.tickethub.application.port
   io.tickethub.application        -> io.tickethub.domain
   io.tickethub.application.port   -> io.tickethub.domain
   io.tickethub.cli                -> io.tickethub.application
   io.tickethub.cli                -> io.tickethub.application.port
   io.tickethub.cli                -> io.tickethub.infrastructure
   io.tickethub.domain             -> io.tickethub.cli
   io.tickethub.infrastructure     -> io.tickethub.application.port
   io.tickethub.infrastructure     -> io.tickethub.domain
```

Đối chiếu với ma trận mục 6.2: dòng nào vi phạm?

<details>
<summary>Đáp án</summary>

Ba dòng:
- `io.tickethub.domain -> io.tickethub.cli`: vi phạm nặng nhất, domain gọi ra ngoài.
- `io.tickethub.cli -> io.tickethub.infrastructure`: CLI tự tạo adapter hạ tầng (lỗi (e) ở Bài 2).
- `io.tickethub.cli -> io.tickethub.application.port`: dòng này **là hệ quả** của dòng trên. Khi CLI gọi `new HoldSeats(new InMemoryEventRepository())`, chữ ký constructor của `HoldSeats` nhắc tới kiểu `EventRepository`, nên bytecode của CLI có tham chiếu tới port. Sửa lỗi (e) thì dòng này cũng biến mất.

Các dòng còn lại đúng: root được dùng mọi thứ; application dùng port và domain; infrastructure dùng port và domain.

</details>

---

## 11. Áp dụng vào TicketHub: DOM-05

Nhắc lại acceptance criteria của [DOM-05](../../TicketHub-M0-Backlog.md):
- Code chia ít nhất 3 lớp: `domain` (không import gì từ CLI hay I/O), `application` (use case), `cli` (đọc lệnh, in kết quả).
- Có thể test toàn bộ use case mà không cần chạy CLI.
- Ghi lại ở ADR-0002: lý do tách lớp (cách viết ADR ở [G3.10](10-adr-design-doc.md)).

Phần này đi qua các **quyết định**; code tham khảo nằm cuối, chỉ mở sau khi tự làm.

### 11.1. Quyết định 1: làm DOM-05 lúc nào so với SEAT-01?

Sprint 2 có cả DOM-05 lẫn SEAT-01 → SEAT-04, nhưng `Event` chưa tồn tại (nó là việc của SEAT-01). Hai cách:

| Cách | Ưu | Nhược |
|---|---|---|
| DOM-05 trước: dựng khung (port, repository in-memory, composition root, ArchUnit) và một use case nhỏ | Mọi story SEAT sau đó có sẵn "đường ray", chỉ việc thêm use case | Use case đầu tiên hơi mỏng nếu `Event` còn sơ sài |
| SEAT-01 trước, DOM-05 sau như một bước refactor | Có code thật để tách | Phải sửa lại code SEAT-01 vừa viết |

Đề xuất: **dựng khung DOM-05 cùng lúc với SEAT-01**, với use case đầu tiên là `CreateEvent` (lệnh `event create`). `HoldSeats`, `ConfirmBooking` thêm dần ở SEAT-03, SEAT-04 theo đúng khuôn đã dựng.

### 11.2. Quyết định 2: một class cho mỗi use case, hay một "service" nhiều method?

| | `HoldSeats`, `ConfirmBooking`, `CancelBooking` (mỗi class một việc) | `BookingService` với `hold()`, `confirm()`, `cancel()` |
|---|---|---|
| Phụ thuộc | Mỗi class chỉ nhận đúng thứ nó cần | Constructor nhận hợp của mọi thứ mọi method cần |
| Kích thước | Nhỏ, dễ đọc | Phình theo thời gian |
| Tìm code | Tên file = tên hành động | Phải mở file lớn |
| Số file | Nhiều hơn | Ít hơn |

`package-info.java` của `application` đã gọi tên theo kiểu thứ nhất (`CreateEvent`, `HoldSeats`, `ConfirmBooking`). Giữ nhất quán với nó.

### 11.3. Quyết định 3: input và output của use case

Dùng **record lồng** `Command` và `Result` (hoặc record riêng cùng package). Lý do:
- Bất biến, có `equals` sẵn, dễ so sánh trong test.
- Chứa **value object** (`EventId`, `SeatCode`), không chứa `String` thô, nên dữ liệu đã hợp lệ khi vào use case.
- Không chứa gì của picocli hay HTTP.

### 11.4. Quyết định 4: lỗi và exit code

- Domain ném lỗi con của `DomainException`. Use case **không bắt**.
- CLI bắt `DomainException`, in `e.getMessage()`, trả `CommandLine.ExitCode.SOFTWARE` (giá trị `1`). Lỗi cú pháp lệnh do picocli xử lý, trả `CommandLine.ExitCode.USAGE` (giá trị `2`). Hai mã khác nhau giúp script gọi CLI phân biệt "gõ sai lệnh" với "nghiệp vụ từ chối".
- Phần `--debug` in stack trace để INF-07 làm.

### 11.5. Quyết định 5: composition root

`TicketHubApp` tạo **một** `InMemoryEventRepository`, **một** `Clock`, các use case, rồi đưa use case vào các lệnh picocli. Picocli nhận được đối tượng lệnh đã tạo sẵn (truyền instance vào `new CommandLine(...)` và `addSubcommand(...)`), nên không cần framework DI.

### 11.6. Quyết định 6: có thêm ArchUnit ngay ở DOM-05 không?

| | Thêm ngay | Để sau |
|---|---|---|
| Ưu | Ranh giới được bảo vệ từ commit đầu tiên; vi phạm bị CI chặn | Không thêm dependency |
| Nhược | Thêm một dependency test | Dựa vào trí nhớ khi review; vi phạm dễ lọt vào lúc vội ở SEAT-03, SEAT-04 |

Đề xuất: **thêm ngay**, với hai luật ở mục 9.3. Ghi vào ADR-0002 như "cách thực thi", giống ADR-0001 có bảng "Cách thực thi tự động".

### 11.7. Test case cần viết

| # | Loại | Given | When | Then |
|---|---|---|---|---|
| 1 | Use case | Repository in-memory rỗng, `Clock.fixed` | `CreateEvent` rồi `findById` | Tìm thấy sự kiện, không cần CLI |
| 2 | Use case | `e1` có A1, A2 trống | `HoldSeats` A1 A2 | Trả `Result`, A1 A2 `HELD` |
| 3 | Use case | A2 đang `HELD` | `HoldSeats` A1 A2 | Ném `SeatNotAvailableException`; A1 vẫn `AVAILABLE` |
| 4 | Use case | Không có `e9` | `HoldSeats` trên `e9` | Ném `EventNotFoundException` |
| 5 | CLI | Use case thật + repository in-memory | Chạy `seat hold e1 A1` qua `CommandLine.execute` | Exit code 0, output chứa mã giữ |
| 6 | CLI | Như trên | `seat hold e1 A0` | Exit code 1, output chứa "sai định dạng" |
| 7 | CLI | Như trên | `seat hold e1 A1 --ttl abc` | Exit code 2 (lỗi cú pháp) |
| 8 | Kiến trúc | Mọi class đã biên dịch | ArchUnit | `domain` không phụ thuộc vòng ngoài; ma trận mục 6.2 được giữ |

Test 1–4 là bằng chứng cho tiêu chí "test toàn bộ use case mà không cần chạy CLI". Test 5–7 kiểm tra adapter; `TicketHubAppTest` hiện có đã cho thấy cách gọi `CommandLine` mà không cần `System.exit`.

### 11.8. Ghi chú cho PR và ADR-0002

```markdown
### Kiến trúc
- Tách 5 package: domain, application, application.port, infrastructure, cli; lắp ráp ở TicketHubApp.
- Quy tắc phụ thuộc: mọi mũi tên hướng vào domain. Kiểm tra bằng ArchitectureTest (ArchUnit).
- Use case nhận EventRepository và Clock qua constructor; test dùng InMemoryEventRepository + Clock.fixed.
- Đã cân nhắc: giữ một tầng (loại: luật trói vào picocli), phân tầng truyền thống (loại: application
  phụ thuộc lưu trữ), Maven multi-module (hoãn: quá nặng cho M0, xem lại ở M2). Chi tiết: ADR-0002.
```

### 11.9. Lời giải tham khảo

<details>
<summary>🔑 Khung DOM-05 (chỉ mở sau khi tự làm và test đã xanh)</summary>

```java
// io/tickethub/application/port/EventRepository.java
package io.tickethub.application.port;

public interface EventRepository {
  Optional<Event> findById(EventId id);

  void save(Event event);
}
```

```java
// io/tickethub/infrastructure/InMemoryEventRepository.java
package io.tickethub.infrastructure;

public final class InMemoryEventRepository implements EventRepository {
  private final Map<EventId, Event> events = new HashMap<>();

  @Override
  public Optional<Event> findById(EventId id) {
    return Optional.ofNullable(events.get(id));
  }

  @Override
  public void save(Event event) {
    events.put(event.id(), event);
  }
}
```

```java
// io/tickethub/application/HoldSeats.java
package io.tickethub.application;

public final class HoldSeats {

  public record Command(EventId eventId, CustomerId customer, Set<SeatCode> seats, Duration ttl) {}

  public record Result(HoldId holdId, Instant expiresAt) {}

  private final EventRepository events;
  private final Clock clock;

  public HoldSeats(EventRepository events, Clock clock) {
    this.events = Objects.requireNonNull(events);
    this.clock = Objects.requireNonNull(clock);
  }

  public Result execute(Command command) {
    Instant now = clock.instant();
    Event event =
        events
            .findById(command.eventId())
            .orElseThrow(() -> new EventNotFoundException(command.eventId()));
    event.expireHolds(now);
    Hold hold = event.hold(command.customer(), command.seats(), now, command.ttl());
    events.save(event);
    return new Result(hold.id(), hold.expiresAt());
  }
}
```

```java
// io/tickethub/TicketHubApp.java — phần lắp ráp
static CommandLine newCommandLine(EventRepository events, Clock clock) {
  var holdSeats = new HoldSeats(events, clock);
  var createEvent = new CreateEvent(events, clock);
  return new CommandLine(new TicketHubApp())
      .addSubcommand(new EventCommand(createEvent))
      .addSubcommand(new SeatCommand(holdSeats));
}

public static void main(String[] args) {
  System.exit(newCommandLine(new InMemoryEventRepository(), Clock.systemDefaultZone()).execute(args));
}
```

Các đoạn trên là khung (đã lược import); `Event`, `Hold`, `EventNotFoundException`, `CreateEvent`, `EventCommand`, `SeatCommand` là việc của DOM-05 và các story SEAT. Cho `newCommandLine` nhận `EventRepository` và `Clock` làm tham số giúp test CLI truyền vào bản dành cho test; nhớ cập nhật `TicketHubAppTest` hiện đang gọi `newCommandLine()` không tham số.

</details>

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Domain import picocli, Jackson, JPA, Spring | Domain không dùng lại được ở M3; phá luật trong `package-info.java` | Domain chỉ dùng JDK; ánh xạ ở adapter |
| Luật nghiệp vụ trong lệnh CLI hay controller | Kênh khác bỏ qua luật hoặc phải chép, hai bản lệch nhau (mục 1.2) | Đưa vào domain; adapter chỉ dịch input/output |
| Use case chứa `if` về trạng thái ghế | Luật rò ra ngoài aggregate, nhiều nơi kiểm tra | Use case chỉ điều phối; luật ở `Event` |
| Interface repository nằm ở `infrastructure` | Mũi tên không được đảo (mục 3.4) | Port thuộc về bên dùng: `application.port` |
| Tạo interface cho **mọi** class "cho đúng kiến trúc" | Gấp đôi số file mà không đảo thêm được gì | Interface ở ranh giới driven; driving port có thể là class (mục 4.4) |
| Adapter tự `new` adapter khác | Nhiều "database" khác nhau, không test được | Mọi `new` hạ tầng nằm ở composition root |
| Gọi `Instant.now()` trong domain hoặc use case | Không test được thời gian | Use case dùng `Clock` được inject; domain nhận `Instant now` |
| Trả đối tượng domain thẳng ra JSON | Đổi domain là vỡ API (mục 8.3) | DTO ở tầng `web` |
| Bắt `Exception` ở CLI để "an toàn" | Nuốt luôn lỗi lập trình, khó debug | Bắt `DomainException`; lỗi khác để lộ ra |
| Chỉ dựa vào review để giữ ranh giới | Lúc vội sẽ lọt | ArchUnit chạy trên CI |

---

## 13. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Clean, Hexagonal, Onion khác nhau thế nào?</summary>

Khác nhau chủ yếu ở cách vẽ và tên gọi. Hexagonal (Cockburn) nhấn mạnh port và adapter, phân biệt bên chủ động gọi vào và bên bị gọi ra. Onion (Palermo) vẽ các vòng đồng tâm, đặt interface repository ở vòng trong. Clean (Martin) có bốn vòng Entities, Use Cases, Interface Adapters, Frameworks & Drivers và gọi luật chung là Dependency Rule. Cả ba cùng một ý: phụ thuộc mã nguồn chỉ hướng vào nghiệp vụ; nghiệp vụ không biết UI, database, framework. Nên kể một ví dụ cụ thể: "ở dự án của tôi, thêm REST bên cạnh CLI không phải sửa domain".

</details>

<details>
<summary><b>Q2.</b> Use case phải gọi database, sao lại nói nó không phụ thuộc database?</summary>

Phân biệt hai mũi tên. Lúc chạy, use case gọi ra repository (flow of control đi ra ngoài). Nhưng trong mã nguồn, use case chỉ biết một interface do chính nó định nghĩa (`EventRepository` trong `application.port`); class JDBC ở vòng ngoài mới là bên `implements` interface đó, tức mũi tên mã nguồn đi từ ngoài vào trong. Đó là dependency inversion. Phép thử: bỏ hết code hạ tầng, application vẫn biên dịch.

</details>

<details>
<summary><b>Q3.</b> Use case và domain service khác nhau thế nào?</summary>

Domain service chứa **luật nghiệp vụ** không thuộc tự nhiên về một entity (ví dụ chấm điểm và chọn N ghế liền nhau tốt nhất). Nó thuần, không I/O. Use case (application service) **điều phối** một hành động của người dùng: lấy giờ, tải aggregate qua repository, gọi domain, lưu, phối hợp nhiều aggregate, đánh dấu ranh giới transaction. Phép thử: nếu bỏ hết I/O mà đoạn code vẫn có ý nghĩa nghiệp vụ thì nó thuộc domain.

</details>

<details>
<summary><b>Q4.</b> Kiến trúc này có nhược điểm gì? Khi nào không nên dùng?</summary>

Nhiều file và nhiều lớp chuyển đổi hơn (DTO ↔ command, domain ↔ bảng), thêm bước gián tiếp khi đọc code, người mới cần thời gian làm quen. Với ứng dụng CRUD ít luật, prototype hay script dùng một lần, phân tầng đơn giản là đủ. Nó đáng giá khi có luật nghiệp vụ quan trọng và phức tạp, và khi "vỏ" sẽ đổi (TicketHub: CLI → REST, bộ nhớ → PostgreSQL + Redis).

</details>

<details>
<summary><b>Q5.</b> Làm sao đảm bảo team không phá ranh giới kiến trúc?</summary>

Theo mức tăng dần: review import; chạy `jdeps` định kỳ; viết test kiến trúc bằng ArchUnit để CI chặn; tách Maven/Gradle module để vi phạm không biên dịch được; hoặc dùng JPMS. Chọn mức theo kích thước team và codebase. Dự án nhỏ thì ArchUnit là điểm cân bằng tốt.

</details>

<details>
<summary><b>Q6.</b> Đặt <code>@Transactional</code> ở đâu trong Clean Architecture?</summary>

Ranh giới transaction tự nhiên là một lần gọi use case, nên nó thuộc tầng application. Đặt annotation Spring vào use case là đánh đổi: tiện và rõ, nhưng application phụ thuộc framework. Cách giữ thuần là bọc use case bằng decorator hoặc proxy ở vòng ngoài. Câu trả lời tốt nêu được cả hai và nói rõ mình chọn gì, vì sao.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- Mục tiêu: luật nghiệp vụ (ổn định, quan trọng) **không phụ thuộc** vào giao diện, lưu trữ, đồng hồ, framework (hay đổi).
- Phân tầng truyền thống: UI → Business → Data. Nhược điểm chính: business phụ thuộc data.
- Dependency inversion: use case tự định nghĩa interface (port) nó cần; hạ tầng cài đặt. Lúc chạy vẫn gọi ra ngoài, nhưng mũi tên **mã nguồn** hướng vào trong.
- Hexagonal = port + adapter, phía driving (gọi vào) và driven (bị gọi ra). Test là một adapter.
- Clean, Onion: cùng ý, khác tên và số vòng.
- TicketHub: `domain` ← `application` + `application.port` ← `infrastructure`, `cli`; lắp ở `TicketHubApp`.
- Một lệnh đi qua: CLI dịch chuỗi → `Command`; use case điều phối; domain quyết định; adapter lưu; CLI trình bày. Lỗi nghiệp vụ đi ngược, chỉ adapter bắt.
- Bảo vệ ranh giới: review, `jdeps`, ArchUnit (nên làm), Maven module.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Dependency Rule nói gì? | Phụ thuộc mã nguồn chỉ hướng vào trong, về phía nghiệp vụ |
| Interface repository nằm ở đâu? Vì sao? | `application.port`, vì interface thuộc về bên dùng nó |
| Driving adapter của TicketHub M0? M3? | Lệnh picocli; controller REST (và test ở mọi mốc) |
| Driven adapter của TicketHub M0? M3? | `InMemoryEventRepository`; `JdbcEventRepository` |
| Use case có chứa luật nghiệp vụ không? | Không, chỉ điều phối |
| CLI bắt lỗi gì? | `DomainException` |
| Phép thử "application không phụ thuộc infrastructure"? | Biên dịch domain + application mà không có infrastructure |
| Công cụ có sẵn trong JDK để xem phụ thuộc package? | `jdeps -verbose:package` |
| Vì sao REST nên dùng DTO dù CLI dùng kiểu domain? | API là hợp đồng với người ngoài; đổi domain không được làm vỡ API |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao khi TicketHub có thêm trang web, luật 'không bán một ghế hai lần' không phải viết lại?"** Nếu bạn dùng được hình ảnh "nhà bếp với mẫu phiếu order chuẩn" và nói được **ai** định nghĩa mẫu phiếu, là bạn đã hiểu.

### 14.4. Luyện thêm

- Đọc mã nguồn dự án mẫu "BuckPal" đi kèm sách của Tom Hombergs (tìm trên GitHub theo tên sách) và tự trả lời: port nằm ở đâu, adapter nằm ở đâu, có test kiến trúc không.
- Vẽ lại sơ đồ lục giác ở mục 4.1 cho M8, khi có thêm cổng thanh toán và gửi email qua message queue ([G3.08](08-monolith-microservices.md)).

## Đọc thêm

- Robert C. Martin, *Clean Architecture* (2017), Phần V "Architecture", đặc biệt chương 22 "The Clean Architecture". Bài blog gốc "The Clean Architecture" (2012) trên blog.cleancoder.com.
- Alistair Cockburn, "Hexagonal Architecture" (2005), alistair.cockburn.us.
- Jeffrey Palermo, loạt bài "The Onion Architecture" (2008), jeffreypalermo.com.
- Tom Hombergs, *Get Your Hands Dirty on Clean Architecture*: ví dụ Java đầy đủ, có bàn về ánh xạ giữa các tầng.
- Tài liệu ArchUnit: archunit.org/userguide, phần về `layeredArchitecture` và `onionArchitecture`.
- `jdeps`: gõ `jdeps --help`, hoặc xem trang "jdeps" trong tài liệu JDK Tools của Oracle.
