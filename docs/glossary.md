# Bảng thuật ngữ nghiệp vụ (Ubiquitous Language)

> Story: DOM-01 (#10) · Phạm vi: mốc M0 (`tickethub-cli`)
> Sơ đồ lớp và sơ đồ trạng thái: [architecture/class-diagram-m0.md](architecture/class-diagram-m0.md)

Đây là "ngôn ngữ chung" của TicketHub. Tài liệu, issue, tên class, tên method và thông báo lỗi đều dùng **đúng** các từ dưới đây. Khi một từ mới xuất hiện trong lúc làm, thêm nó vào đây trước khi đưa vào code.

**Quy ước:** giải thích bằng tiếng Việt, tên trong code dùng tiếng Anh (cột *Tên trong code*).

---

## 1. Tác nhân

| Thuật ngữ | Tên trong code | Định nghĩa |
|---|---|---|
| Người tổ chức | `Organizer` | Người tạo sự kiện, khai báo sơ đồ ghế và giá vé. Ở M0 chưa có đăng nhập nên chưa có class riêng. |
| Khách hàng | `CustomerId` | Người giữ ghế, đặt vé, vào hàng chờ. Ở M0 chỉ là một mã định danh dạng chuỗi (ví dụ `u1`), chưa có thông tin cá nhân. |

## 2. Thuật ngữ chính

### Địa điểm (Venue) — `Venue`
Nơi tổ chức sự kiện, mô tả **bố cục vật lý**: số hàng, số ghế mỗi hàng, các khu.
- Bố cục không thay đổi theo sự kiện. Cùng một địa điểm có thể dùng cho nhiều sự kiện.
- Địa điểm **không** biết ghế nào đã bán. Việc đó thuộc về từng sự kiện.

### Khu (Zone) — `Zone`
Một nhóm hàng ghế liên tiếp trong địa điểm có **cùng mức giá**, ví dụ `VIP` gồm hàng A–B, `Standard` gồm hàng C–J.
- Mỗi ghế thuộc đúng một khu.
- Các khu không chồng lên nhau.

### Mã ghế (Seat code) — `SeatCode`
Vị trí của một ghế, gồm **chữ hàng** và **số ghế**: `A1`, `B12`, `J20`.
- Hàng là chữ in hoa `A`–`Z`, số ghế từ `1` đến `99`.
- Là *value object*: hai mã ghế bằng nhau khi hàng và số bằng nhau. Không thay đổi được sau khi tạo.

### Sự kiện (Event) — `Event`
Một buổi diễn cụ thể tại một địa điểm, vào một **thời điểm** cụ thể: "Rock Night, 01/03/2027 20:00".
- Thời điểm diễn ra phải ở tương lai lúc tạo sự kiện.
- Mỗi sự kiện có **sơ đồ ghế riêng**, tạo từ bố cục của địa điểm.

### Ghế (Seat) — `Seat`
Một chỗ ngồi **trong một sự kiện cụ thể**, có mã ghế, khu và **trạng thái bán**.
- Ghế `A1` của "Rock Night" và ghế `A1` của "Jazz Day" là hai ghế khác nhau, dù cùng một chỗ ngồi vật lý.
- Trạng thái chỉ chuyển theo các bước hợp lệ (xem mục 3).

### Sơ đồ ghế (Seat map) — `SeatMap`
Toàn bộ ghế của một sự kiện, sắp theo lưới hàng × cột. Dùng để tra ghế theo mã, hiển thị, và tìm ghế trống liền nhau.

### Giữ ghế (Hold) — `Hold`
Việc **tạm giữ** một hoặc nhiều ghế cho một khách hàng trong một khoảng thời gian (TTL), để khách có thời gian thanh toán.
- **Tất cả hoặc không:** nếu một ghế trong yêu cầu không trống thì không giữ ghế nào.
- Có **thời điểm hết hạn**. Quá hạn mà chưa xác nhận thì các ghế tự trở về trống.
- Một lần giữ chỉ được xác nhận **một lần**.

### Đặt vé (Booking) — `Booking`
Kết quả của việc **xác nhận** một lần giữ ghế còn hạn. Ghế chuyển sang đã bán.
- Có tổng tiền, tính tại thời điểm xác nhận theo chính sách giá.
- Có thể **hủy**. Khi hủy, ghế trở về trống và người đứng đầu hàng chờ (nếu có) được giữ ghế.

### Vé (Ticket) — `Ticket`
Bằng chứng vào cửa cho **đúng một ghế** trong một lần đặt vé. Một booking 3 ghế có 3 vé.
- Có mã vé duy nhất (sau này in thành QR để check-in).
- Vé của booking đã hủy không còn hiệu lực.

### Hàng chờ (Waitlist) — `Waitlist`
Danh sách khách hàng chờ ghế của một sự kiện đã hết chỗ, phục vụ theo thứ tự **đến trước, phục vụ trước**.
- Mỗi khách hàng chỉ có tối đa một vị trí trong hàng chờ của một sự kiện.
- Khi có ghế trả lại, khách đứng đầu được **tự động giữ ghế**, không phải đặt ngay.

### Tiền (Money) — `Money`
Một số tiền kèm đơn vị tiền tệ, ví dụ `500 000 VND`.
- Không âm. Không dùng `float`/`double` (sai số làm tròn); dùng `BigDecimal`.
- Chỉ cộng được hai khoản tiền cùng đơn vị.

### Chính sách giá (Pricing policy) — `PricingPolicy`
Quy tắc tính giá một ghế, ví dụ giá cố định theo khu, hay giảm giá khi mua sớm (early bird). Có thể thay chính sách mà không sửa sự kiện hay đặt vé.

## 3. Trạng thái ghế — `SeatStatus`

| Trạng thái | Ý nghĩa | Ký hiệu trên sơ đồ CLI |
|---|---|---|
| `AVAILABLE` | Còn trống, ai cũng giữ được | `.` |
| `HELD` | Đang được giữ, chờ xác nhận | `H` |
| `BOOKED` | Đã bán | `X` |

| Từ | Sang | Hành động | Điều kiện |
|---|---|---|---|
| `AVAILABLE` | `HELD` | giữ ghế (`hold`) | — |
| `HELD` | `BOOKED` | xác nhận (`confirm`) | lần giữ còn hạn |
| `HELD` | `AVAILABLE` | nhả ghế (`release`) | lần giữ hết hạn hoặc bị hủy |
| `BOOKED` | `AVAILABLE` | hủy vé (`cancel`) | — |

Mọi chuyển trạng thái khác (ví dụ `BOOKED → HELD`) là **lỗi nghiệp vụ**.

## 4. Lỗi nghiệp vụ

Tên lỗi dùng chung trong code (`domain.error`) và thông báo cho người dùng.

| Lỗi | Tên trong code | Khi nào |
|---|---|---|
| Ghế không còn trống | `SeatNotAvailableException` | Giữ ghế đang `HELD` hoặc `BOOKED` |
| Lần giữ đã hết hạn | `HoldExpiredException` | Xác nhận một lần giữ quá hạn |
| Không tìm thấy sự kiện | `EventNotFoundException` | Mã sự kiện không tồn tại |
| Không tìm thấy ghế | `SeatNotFoundException` | Mã ghế nằm ngoài sơ đồ |
| Chuyển trạng thái sai | `InvalidSeatTransitionException` | Ví dụ xác nhận ghế đang `AVAILABLE` |
| Dữ liệu không hợp lệ | `InvalidInputException` | Mã ghế sai định dạng, tiền âm, ngày ở quá khứ… |

## 5. Từ cần tránh

| Không dùng | Dùng | Lý do |
|---|---|---|
| reserve, lock (cho nghiệp vụ) | **hold** | "lock" là khái niệm kỹ thuật (concurrency), dễ nhầm |
| order, purchase | **booking** | Một từ duy nhất cho một khái niệm |
| show, concert, performance | **event** | Concert chỉ là một loại sự kiện |
| place, slot, chair | **seat** | |
| user (cho người mua) | **customer** | "user" quá chung, gồm cả người tổ chức |
| price (cho số tiền) | **money** / **amount** | "price" dành cho kết quả của `PricingPolicy` |
