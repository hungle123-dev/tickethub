# ADR-0002: Tách tầng theo hướng hexagonal rút gọn, kiểm tra bằng ArchUnit

- **Trạng thái:** Chấp nhận
- **Ngày:** 2026-12-03
- **Story:** DOM-05 (#14)

## Bối cảnh

Ở M0, TicketHub là một ứng dụng dòng lệnh nhỏ, dữ liệu nằm trong bộ nhớ. Nhưng mô hình nghiệp vụ viết bây giờ phải sống qua các mốc sau:

- **M2** chia hệ thống thành modular monolith (Event, Booking, Payment…).
- **M3** thay CLI bằng REST API, thay bộ nhớ bằng database, dùng Spring.
- CLAUDE.md yêu cầu domain **dùng lại được nguyên vẹn** ở M3: không phụ thuộc picocli, Spring, Jackson hay bất kỳ cách lưu trữ nào.

Đến SEAT-01, code đã có bốn package `domain`, `application`, `infrastructure`, `cli` và một composition root `TicketHubApp`. Tuy vậy, quy tắc phụ thuộc giữa chúng mới chỉ được **viết ra** (CLAUDE.md, README) và kiểm tra bằng mắt khi review. Một lần import sai, ví dụ `Seat` dùng một class của `application`, vẫn biên dịch được và vẫn qua hết test.

Ràng buộc:
- Dự án do **một người** làm và để **học**, nên mỗi lớp cấu trúc thêm vào phải giải thích được và phải được dùng ngay.
- Ở M0 mới có một use case (`CreateEvent`) và một port (`EventRepository`).

## Các lựa chọn đã cân nhắc

### 1. Một tầng: logic nằm luôn trong lệnh CLI

- (+) Ít file nhất, viết nhanh nhất.
- (−) Nghiệp vụ trộn với picocli và `System.out`. Muốn test luật "không tạo sự kiện trong quá khứ" thì phải chạy cả lệnh CLI.
- (−) Đến M3 phải viết lại gần hết, vì REST controller không gọi được lệnh picocli.

### 2. Layered truyền thống: `cli → application → domain → infrastructure`

- (+) Quen thuộc, dễ hình dung theo chiều từ trên xuống.
- (−) Domain (hoặc application) phụ thuộc **thẳng** vào lớp lưu trữ. Đổi bộ nhớ sang database thì phải sửa tầng trong.
- (−) Trái với yêu cầu domain không phụ thuộc cách lưu trữ.

### 3. Hexagonal rút gọn (ports and adapters)

Domain ở giữa và là Java thuần. Application chứa use case, khai báo **port** (interface) cho những gì nó cần từ bên ngoài. Infrastructure **cài đặt** các port đó (dependency inversion: tầng ngoài phụ thuộc vào interface của tầng trong, không có chiều ngược lại). CLI gọi use case. Composition root nối tất cả bằng tay.

- (+) Domain và use case không biết dữ liệu nằm ở đâu, cũng không biết ai đang gọi.
- (+) Test use case bằng cài đặt in-memory, không cần CLI (xem `CreateEventTest`).
- (+) Thêm adapter mới (REST, database) không phải sửa use case.
- (−) Nhiều file và nhiều lớp gián tiếp hơn lựa chọn 1, khi ứng dụng còn rất nhỏ.

### 4. Hexagonal đầy đủ ngay từ M0

Mỗi use case gồm một interface (driving port) và một class cài đặt. Code chia module theo tính năng (`event/`, `booking/`), mỗi module có đủ bốn tầng. Mỗi tầng có DTO riêng và mapper để đổi qua lại.

- (+) Cấu trúc sẵn sàng cho dự án lớn, giống nhiều codebase Spring thật.
- (−) Ở M0, phần lớn các file đó sẽ rỗng hoặc chỉ chuyển tiếp lời gọi: interface chỉ có một cài đặt, mapper chép nguyên trường, module chỉ có một class.
- (−) Học cấu trúc trước khi gặp vấn đề mà cấu trúc đó giải quyết. Đây là chuyện YAGNI (*You Aren't Gonna Need It*: chưa cần thì chưa làm).

## Quyết định

Chọn **lựa chọn 3: hexagonal rút gọn**. Những phần của lựa chọn 4 chỉ được thêm vào khi gặp **điểm kích hoạt** tương ứng (xem bảng cuối mục này).

### Các tầng

| Package | Vai trò | Được phụ thuộc vào |
|---|---|---|
| `io.tickethub.domain..` | Mô hình nghiệp vụ, lỗi nghiệp vụ | Chỉ JDK (`java..`) và chính nó |
| `io.tickethub.application..` | Use case, port | `domain` |
| `io.tickethub.infrastructure..` | Cài đặt driven port (in-memory, file JSON) | `application`, `domain` |
| `io.tickethub.cli..` | Lệnh picocli: đọc lệnh, gọi use case, in kết quả | `application`, `domain` |
| `io.tickethub` (chỉ `TicketHubApp`) | Composition root: tạo và nối các đối tượng | Tất cả. Không tầng nào được gọi ngược lại nó |

`cli` và `infrastructure` **không được gọi nhau**. Lệnh CLI chỉ biết use case, không biết đằng sau là `HashMap` hay database.

### Port chia theo chiều gọi

```
application/port/
├── driven/     # use case gọi ra ngoài: EventRepository
└── driving/    # bên ngoài gọi vào use case: chưa có ở M0
```

- **Driven port** là interface mà use case cần, ví dụ `EventRepository`. Infrastructure cài đặt nó.
- **Driving port** là interface của chính use case. Ở M0, class use case (`CreateEvent`) với method public `execute` đóng luôn vai này, chưa tách thành interface (xem điểm kích hoạt).
- Port giữ tên nghiệp vụ, **không thêm hậu tố `Port`**. Package `port.driven` đã cho biết đó là port. Hơn nữa bộ bài học trong `docs/lessons/` gọi nó là `EventRepository` ở hàng trăm chỗ, đổi tên sẽ làm code lệch với tài liệu.

### Luật được kiểm tra tự động

`src/test/java/io/tickethub/architecture/LayerRulesTest.java` dùng ArchUnit (chỉ ở scope test) để kiểm tra bốn luật trong mỗi lần `./mvnw verify`:

| Luật | Chặn điều gì |
|---|---|
| `domainDependsOnlyOnJdkAndItself` | Domain import framework hoặc tầng khác |
| `layersOnlyDependInward` | Gọi sai chiều theo bảng ở trên, ví dụ `cli` gọi `infrastructure` |
| `portsAreInterfacesGroupedByDirection` | Đặt class vào `port`, hoặc tạo port mà không ghi chiều |
| `packagesHaveNoCycles` | Vòng phụ thuộc giữa các package cấp một, kể cả package mới chưa được khai báo thành tầng |

Code test **không** bị kiểm tra. Test được phép nối các tầng với nhau, ví dụ `CreateEventTest` dùng `InMemoryEventRepository`.

### Điểm kích hoạt: khi nào thêm phần còn lại của hexagonal đầy đủ

| Thêm gì | Khi nào | Dự kiến |
|---|---|---|
| Interface use case trong `port/driving/` | Có hơn một adapter gọi cùng use case (CLI và REST), hoặc cần thay use case bằng bản giả khi test adapter | M3 |
| Module theo tính năng (`event/`, `booking/`…) | Thiết kế modular monolith được chốt, hoặc `application` có quá nhiều class không liên quan nhau | M2–M3 |
| DTO và mapper riêng cho từng tầng | Định dạng bên ngoài (JSON của REST, bảng database) bắt đầu khác mô hình domain | M3 |
| Entity lưu trữ riêng (ví dụ JPA) trong `infrastructure` | Có database thật | M3 |

Khi thêm một mục trong bảng, cập nhật `LayerRulesTest` cho khớp. Nếu cách chia tầng thay đổi, viết ADR mới thay thế ADR này.

## Hệ quả

- (+) Domain là Java thuần và có luật bảo vệ, nên bê sang M3 được mà không phải sửa.
- (+) Use case test được bằng cài đặt in-memory, không cần chạy CLI.
- (+) Vi phạm kiến trúc làm build đỏ ngay trên máy và trên CI, không phụ thuộc vào trí nhớ của người review.
- (+) Bảng điểm kích hoạt cho biết trước lúc nào thì thêm cấu trúc, tránh vừa thêm quá sớm vừa để quá muộn.
- (−) Với một ứng dụng nhỏ như M0, số file và lớp gián tiếp nhiều hơn mức thật sự cần.
- (−) Thêm một dependency test (ArchUnit), và mỗi lần build mất thêm khoảng 3 giây để đọc các file `.class`.
- (−) Luật vòng phụ thuộc chỉ xét package cấp một, nên vòng **bên trong** một tầng (ví dụ `domain` ↔ `domain.error`) không bị bắt.
- (−) Vài bài học còn ghi đường dẫn cũ `application/port/EventRepository`. Tên interface vẫn đúng, chỉ khác thư mục.

**Xem lại quyết định này khi:** bắt đầu M3 (REST, database, Spring), hoặc khi thiết kế modular monolith ở M2 cần cách chia package khác.

## Tham khảo

- Alistair Cockburn, *Hexagonal Architecture*: https://alistair.cockburn.us/hexagonal-architecture/
- ArchUnit User Guide: https://www.archunit.org/userguide/html/000_Index.html
- Bài học liên quan: [G3.07 Kiến trúc phân tầng](../lessons/gd3-thiet-ke/07-kien-truc-phan-tang.md), [G3.02 Dependency injection](../lessons/gd3-thiet-ke/02-dependency-injection.md)
