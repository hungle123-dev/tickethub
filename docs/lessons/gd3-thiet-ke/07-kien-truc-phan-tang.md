# G3.07 — Kiến trúc phân tầng, Clean, Hexagonal, Onion

> Mức: 🟢 · Đọc trong: 45 phút · Học trước: DOM-05 · Roadmap: GĐ3 "Layered, Clean Architecture, Hexagonal, Onion"

## Vì sao cần?

Đây là câu trả lời đầy đủ cho câu hỏi bạn từng hỏi: **"tại sao lại `domain`, `application`, `infrastructure`?"**

Nếu luật nghiệp vụ (không bán trùng ghế) nằm lẫn với code in ra màn hình và code ghi file, thì:
- đổi từ CLI sang web → phải viết lại luật;
- đổi từ file sang PostgreSQL → phải sửa luật;
- test luật → phải chạy cả CLI và file.

Kiến trúc tốt **tách phần quan trọng nhất (nghiệp vụ) ra khỏi phần hay thay đổi (giao diện, lưu trữ, framework)**.

## 1. Kiến trúc phân tầng truyền thống

```
┌────────────────────┐
│ Presentation (UI)  │
├────────────────────┤
│ Business logic     │
├────────────────────┤
│ Data access        │  ← nghiệp vụ phụ thuộc vào tầng dữ liệu
└────────────────────┘
        Database
```
Mỗi tầng chỉ gọi tầng ngay dưới. Đơn giản, phổ biến. Vấn đề: **nghiệp vụ phụ thuộc vào data access**, nên đổi database ảnh hưởng tới nghiệp vụ, và test nghiệp vụ cần database.

## 2. Đảo ngược: nghiệp vụ ở trung tâm

Clean, Hexagonal, Onion là **ba cách vẽ cùng một ý tưởng**:

> **Mọi phụ thuộc chỉ hướng vào trong, về phía nghiệp vụ.** Nghiệp vụ không biết gì về UI, database, framework.

```
            ┌──────────────────────────────────────┐
            │  infrastructure / cli  (adapter)      │
            │   ┌──────────────────────────────┐    │
            │   │  application (use case, port)│    │
            │   │   ┌──────────────────────┐   │    │
            │   │   │  domain (entity, VO,  │   │    │
            │   │   │  luật nghiệp vụ)      │   │    │
            │   │   └──────────────────────┘   │    │
            │   └──────────────────────────────┘    │
            └──────────────────────────────────────┘
                   mọi mũi tên phụ thuộc → vào trong
```

Làm sao use case lưu dữ liệu mà không phụ thuộc vào database? **Dependency inversion** ([G3.01](01-nguyen-ly.md)): use case định nghĩa **interface** (port) mình cần; tầng ngoài **cài đặt** (adapter).

## 3. Hexagonal: Ports and Adapters

Hình dung: **một cái máy có các cổng cắm chuẩn**. Máy (nghiệp vụ) định nghĩa hình dạng cổng; thiết bị bên ngoài muốn cắm vào phải có **adapter** đúng chuẩn.

| | Driving (bên gọi vào) | Driven (bên bị gọi ra) |
|---|---|---|
| Port | Interface use case: `HoldSeats` | `EventRepository`, `PaymentGateway`, `Clock` |
| Adapter | CLI (picocli), REST controller, test | `InMemoryEventRepository`, `JdbcEventRepository`, adapter thanh toán |

Nghiệp vụ có thể chạy với **bất kỳ** adapter nào: CLI hôm nay, REST ngày mai, test lúc nào cũng được.

## 4. Bốn package của TicketHub

| Package | Chứa | Được phụ thuộc vào |
|---|---|---|
| `io.tickethub.domain` | `Seat`, `SeatCode`, `Money`, `Event`, lỗi nghiệp vụ | **Không gì cả** (chỉ JDK) |
| `io.tickethub.application` | Use case: `HoldSeats`, `ConfirmBooking`... | `domain` |
| `io.tickethub.application.port` | Interface: `EventRepository`, `BookingRepository` | `domain` |
| `io.tickethub.infrastructure` | Cài đặt port: `InMemoryEventRepository`, sau này JDBC | `application.port`, `domain` |
| `io.tickethub.cli` | Lệnh picocli, in kết quả | `application`, `domain` |
| `TicketHubApp` | Composition root: lắp mọi thứ ([G3.02](02-dependency-injection.md)) | Tất cả |

```
cli ──► application ──► domain
             ▲
infrastructure ┘ (implements port)
```

### Tầng nào làm gì?
- **Domain**: luật nghiệp vụ thuần. "Ghế đã BOOKED không được hold." Không I/O, không framework.
- **Application**: **điều phối** một use case: tải dữ liệu qua port, gọi domain, lưu lại, phối hợp nhiều aggregate (Event + Booking). **Không chứa luật nghiệp vụ.**
- **Infrastructure**: chi tiết kỹ thuật: file, database, HTTP client.
- **CLI**: đọc lệnh, chuyển thành request, gọi use case, in kết quả. **Không chứa luật nghiệp vụ.**

Câu hỏi kiểm tra: *"Nếu thay CLI bằng web, đoạn code này có phải viết lại không?"* Nếu có mà nó là luật nghiệp vụ → đặt sai chỗ.

## 5. Bảo vệ ranh giới

Quy ước dễ bị phá khi vội. Cách giữ:
- Review: kiểm tra `import` trong `domain` ([G1.10](../gd1-cong-cu/10-code-review.md)).
- Tự động: **ArchUnit** viết test kiến trúc:
  ```java
  @Test
  void domainDependsOnNothingElse() {
    noClasses().that().resideInAPackage("..domain..")
        .should().dependOnClassesThat().resideInAnyPackage("..application..", "..infrastructure..", "..cli..")
        .check(new ClassFileImporter().importPackages("io.tickethub"));
  }
  ```
- Mạnh nhất: tách thành **Maven module** riêng (`tickethub-domain` không khai báo dependency tới module khác → không thể import).

## 6. Clean Architecture và Onion

- **Clean Architecture** (Robert C. Martin): các vòng Entities → Use Cases → Interface Adapters → Frameworks & Drivers. "Dependency Rule": phụ thuộc chỉ hướng vào trong.
- **Onion** (Jeffrey Palermo): Domain Model → Domain Services → Application Services → Infrastructure/UI/Tests.

Khác biệt chủ yếu ở **tên gọi và số vòng**. Ý tưởng cốt lõi giống nhau.

## 7. Khi nào KHÔNG cần?

- CRUD đơn giản (form → bảng) ít luật nghiệp vụ: phân tầng đơn giản hoặc thậm chí không tách là đủ.
- Script dùng một lần, prototype.

TicketHub đáng dùng vì có **luật nghiệp vụ phức tạp và quan trọng** (giữ ghế, hết hạn, đồng thời) và sẽ **đổi vỏ** nhiều lần (CLI → REST, bộ nhớ → PostgreSQL + Redis).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Domain import `picocli` hoặc annotation JPA | Giữ domain thuần; ánh xạ ở infrastructure |
| Luật nghiệp vụ trong CLI/controller ("nếu > 8 ghế thì từ chối") | Đưa vào domain |
| Use case chứa logic nghiệp vụ dài | Đẩy xuống entity/value object; use case chỉ điều phối |
| Interface port nằm ở infrastructure | Đưa về `application.port` |
| Một interface cho mọi class "cho đúng kiến trúc" | Port chỉ ở **ranh giới** với thế giới bên ngoài |

## Tóm tắt

- Mục tiêu: tách nghiệp vụ (ổn định, quan trọng) khỏi chi tiết (hay đổi).
- Quy tắc: phụ thuộc chỉ hướng vào trong; dùng port (interface) + adapter (cài đặt).
- TicketHub: `domain` ← `application` (+ `port`) ← `infrastructure`, `cli`; lắp ở `TicketHubApp`.
- Bảo vệ ranh giới bằng review, ArchUnit, hoặc Maven module.

## Bài tập

1. Đặt các class sau vào đúng package: `HoldExpiredException`, `JsonFileEventStore`, `ConfirmBooking`, `SeatMapPrinter`, `BookingRepository`, `EarlyBirdPricing`.
2. Đoạn sau trong `SeatCommand` (CLI) có vấn đề gì?
   ```java
   if (seats.size() > 8) { System.out.println("Tối đa 8 ghế"); return 1; }
   ```
3. M3 thay CLI bằng REST và bộ nhớ bằng PostgreSQL. Liệt kê những package phải sửa và những package **không** phải sửa.
4. Viết một test ArchUnit: `cli` không được phụ thuộc vào `infrastructure`.

<details>
<summary>Xem đáp án</summary>

1. `HoldExpiredException` → `domain.error`; `JsonFileEventStore` → `infrastructure`; `ConfirmBooking` → `application`; `SeatMapPrinter` → `cli`; `BookingRepository` → `application.port`; `EarlyBirdPricing` → `domain.pricing`.
2. Luật nghiệp vụ "tối đa 8 ghế" nằm ở CLI. Khi có REST API, luật này bị bỏ qua hoặc phải chép lại. Đưa vào `Event.hold` (ném `InvalidInputException`); CLI chỉ bắt lỗi và in thông điệp.
3. Thêm mới/sửa: `infrastructure` (JDBC repository), thêm package `web` (controller), composition root (Spring). **Không** sửa: `domain`, `application` (có thể chỉ thêm annotation `@Transactional` ở use case, tùy cách làm).
4. ```java
   noClasses().that().resideInAPackage("..cli..")
       .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
       .check(classes);
   ```

</details>

## Đọc thêm

- *Clean Architecture* (Robert C. Martin), phần V
- Alistair Cockburn: "Hexagonal architecture" (alistair.cockburn.us)
- *Get Your Hands Dirty on Clean Architecture* (Tom Hombergs): ví dụ Java/Spring
- archunit.org
