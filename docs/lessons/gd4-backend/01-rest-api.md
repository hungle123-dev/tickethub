# G4.01 — Thiết kế REST API

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2–3 giờ · Áp dụng M3: 1–2 buổi thiết kế |
| **Cần biết trước** | [G0.16 Mạng](../gd0-nen-tang/16-mang-may-tinh.md) (HTTP request/response, header) · [G3.07 Kiến trúc phân tầng](../gd3-thiet-ke/07-kien-truc-phan-tang.md) · [G3.09 DDD](../gd3-thiet-ke/09-ddd.md) (aggregate) · [G4.12 Idempotency](12-idempotency-retry.md) |
| **Dùng cho** | **M3** REST API của TicketHub (chính) · M7 bảo mật API · M8 scale |
| **Roadmap** | GĐ4 — API: "REST: resource naming, HTTP method/status, versioning, pagination, filtering, xử lý lỗi chuẩn (RFC 7807)" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** REST là gì ngoài "dùng JSON qua HTTP": tài nguyên, giao diện thống nhất, stateless, và vì sao các ràng buộc đó giúp hệ thống scale.
2. **Thiết kế** API của TicketHub theo từng tài nguyên (event, seat, hold, booking): URL, method, status code, và lý do cho từng lựa chọn.
3. **Phân biệt** method an toàn và idempotent, rồi **dự đoán** chuyện gì xảy ra khi client gửi lại request sau khi mất phản hồi.
4. **Ánh xạ** các exception thật trong `io.tickethub.domain.error` sang status code và Problem Details (RFC 9457).
5. **Chọn** giữa phân trang offset và cursor, và **chỉ ra** bằng ví dụ cụ thể khi nào offset trả trùng hoặc bỏ sót dữ liệu.
6. **Phân loại** một thay đổi API là phá vỡ hay không phá vỡ, và lên kế hoạch versioning.
7. **Dựng** một API thu nhỏ bằng JDK thuần để tự thấy status code, header và body bằng `curl`.

## Bản đồ bài học

```
 1. Bài toán ──► 2. REST thật ra là gì ──► 3. Tài nguyên TicketHub
                                                   │
 6. Problem Details ◄── 5. Status code ◄── 4. Method & idempotency
        │
        ▼
 7. Biểu diễn dữ liệu ──► 8. Phân trang ──► 9. Versioning ──► 10. ETag
                                                                   │
 15. Ôn tập ◄── 14. Phỏng vấn ◄── 13. Sai lầm ◄── 11–12. Luyện tập, áp dụng M3
```

---

## 1. Bài toán: TicketHub ra khỏi dòng lệnh

### 1.1. Tình huống

Đến M3, TicketHub không còn là CLI chạy trên máy bạn. Có ba loại client cùng gọi vào:

- **Web** cho khách mua vé.
- **App mobile**, chạy trên mạng 4G chập chờn.
- **Đối tác bán lại** (một trang bán vé khác) gọi tự động bằng code của họ.

Tối 01/03/2027, Rock Night mở bán lúc 20:00. Trong phút đầu có vài nghìn request giữ ghế. Một khách trên app mobile bấm "Xác nhận đặt vé". Request đi tới server, server tạo booking, nhưng **phản hồi bị mất** vì điện thoại vừa chuyển từ Wi-Fi sang 4G. App chờ 10 giây không thấy gì, nên tự gửi lại.

Câu hỏi của bài: **làm sao để mọi client hiểu API giống nhau, và gửi lại một request thì không gây hại?**

### 1.2. Cách ngây thơ: "gọi hàm qua HTTP"

Cách nhiều người làm lần đầu là coi HTTP như một ống dẫn để gọi hàm:

```http
POST /api
Content-Type: application/json

{ "action": "confirmBooking", "holdId": "h-123" }
```

Server luôn trả `200 OK`, kết quả nằm trong body:

```json
{ "ok": false, "error": "Lần giữ h-123 đã hết hạn" }
```

Nghe đơn giản. Nhưng nó hỏng ở bốn chỗ:

| Vấn đề | Hậu quả cụ thể ở TicketHub |
|---|---|
| Mọi thứ là `POST /api` | App không biết request nào **gửi lại an toàn**. Gửi lại `confirmBooking` thì tạo hai booking, trừ tiền hai lần. |
| Luôn trả `200` | Dashboard giám sát (M6) đếm lỗi theo status code, nên thấy **0% lỗi** trong khi một nửa khách đang bị từ chối. |
| Lỗi là một chuỗi tự do | Web hiện chuỗi tiếng Việt, đối tác thì phải viết `if (error.contains("hết hạn"))`. Bạn sửa câu chữ là đối tác hỏng. |
| Không có địa chỉ cho dữ liệu | Không cache được sơ đồ ghế, không bookmark được booking, proxy và CDN (M8) không giúp được gì. |

Gốc của cả bốn vấn đề là một: **API tự phát minh lại những thứ HTTP đã có sẵn**, và phát minh kém hơn. HTTP đã có sẵn từ vựng cho "đọc", "tạo", "xóa", có sẵn mã kết quả mà mọi proxy và thư viện đều hiểu, có sẵn quy tắc gửi lại.

### 1.3. Ví dụ đời thường: phòng lưu trữ hồ sơ

Hình dung một phòng lưu trữ có hàng nghìn ngăn, **mỗi ngăn có số hiệu cố định** dán ngoài cửa. Nhân viên chỉ được làm vài **động tác chuẩn**: *xem* hồ sơ trong ngăn, *nộp* hồ sơ mới vào một tủ, *thay* toàn bộ hồ sơ, *rút* hồ sơ ra. Làm xong, nhân viên đóng **một con dấu chuẩn**: "Đã nhận", "Không có ngăn này", "Hồ sơ đang bị khóa".

Ai từng làm việc với một phòng lưu trữ theo chuẩn này thì làm việc được với mọi phòng khác cùng chuẩn, vì số hiệu, động tác và con dấu đều giống nhau. Đó chính là tinh thần của REST:

| Phòng lưu trữ | REST |
|---|---|
| Ngăn có số hiệu | **Tài nguyên** (resource) có **URL**: `/v1/bookings/b-9` |
| Động tác chuẩn | **HTTP method**: `GET`, `POST`, `PUT`, `PATCH`, `DELETE` |
| Con dấu chuẩn | **Status code**: `201`, `404`, `409`... |
| Bản sao hồ sơ đưa cho bạn | **Biểu diễn** (representation): JSON của booking |
| Nhân viên không nhớ bạn là ai, bạn phải mang giấy tờ mỗi lần | **Stateless**: mỗi request tự mang đủ thông tin |

---

## 2. REST thật ra là gì

### 2.1. Nguồn gốc

REST (Representational State Transfer) là tên Roy Fielding đặt cho **phong cách kiến trúc** của Web, trong luận án tiến sĩ năm 2000 (chương 5). REST không phải giao thức, không phải chuẩn, không có "phiên bản". Nó là một tập **ràng buộc**. Hệ thống nào tuân theo các ràng buộc đó thì được hưởng các tính chất tốt của Web: scale được, cache được, các thành phần tiến hóa độc lập.

### 2.2. Các ràng buộc, và chúng giúp TicketHub thế nào

| Ràng buộc | Nghĩa | Lợi ích cụ thể ở TicketHub |
|---|---|---|
| **Client–server** | Giao diện và dữ liệu tách nhau | Web, mobile, đối tác dùng chung một backend |
| **Stateless** | Server không giữ "phiên hội thoại" giữa hai request; mỗi request mang đủ thông tin (token, `holdId`...) | M8 chạy 5 máy sau load balancer: request nào đến máy nào cũng xử lý được |
| **Cacheable** | Response tự nói nó có cache được không, bao lâu | Danh sách sự kiện cache được vài giây ở CDN, giảm tải lúc mở bán |
| **Uniform interface** | Mọi tài nguyên dùng chung một bộ động tác và quy ước | Client biết `GET` không đổi dữ liệu mà không cần đọc tài liệu từng endpoint |
| **Layered system** | Client không biết phía sau có bao nhiêu tầng (proxy, gateway, cache) | Thêm rate limit (M7) hay CDN (M8) mà không sửa client |

**Stateless thường bị hiểu sai.** Stateless **không** có nghĩa là server không có dữ liệu (database vẫn đầy dữ liệu). Nó nghĩa là server không nhớ **ngữ cảnh hội thoại** kiểu "bước trước khách đã chọn ghế A1, bước này chỉ cần nói 'xác nhận'". Request xác nhận phải tự nói rõ: "xác nhận lần giữ `h-123`".

### 2.3. Bên trong: một request REST trên dây

Khi app gọi giữ ghế, thứ thật sự đi qua TCP là văn bản như sau (HTTP/1.1, xem [G0.16](../gd0-nen-tang/16-mang-may-tinh.md)):

```http
POST /v1/events/42/holds HTTP/1.1          ← dòng đầu: METHOD  ĐƯỜNG-DẪN  PHIÊN-BẢN
Host: api.tickethub.example                 ← header: siêu dữ liệu của request
Content-Type: application/json              ← body là JSON
Accept: application/json                    ← client muốn nhận JSON
Idempotency-Key: 6f1c2a9e-8f3b-4b6a-9c1e-2d7a5e4b3c10
Content-Length: 39
                                            ← một dòng trống ngăn header và body
{"customerId":"u1","seats":["A1","A2"]}
```

Và phản hồi:

```http
HTTP/1.1 201 Created                        ← dòng trạng thái: PHIÊN-BẢN  MÃ  LÝ-DO
Location: /v1/holds/h-123                   ← địa chỉ của tài nguyên vừa tạo
Content-Type: application/json

{"id":"h-123","eventId":"42","seats":["A1","A2"],"status":"ACTIVE","expiresAt":"2027-03-01T13:10:00Z"}
```

Những thành phần trung gian (load balancer, proxy, thư viện HTTP ở client) **chỉ đọc dòng đầu và header**, không hiểu body của bạn. Vì vậy mọi thông tin chúng cần để làm đúng việc phải nằm ở đó:

- **Method** cho biết có được tự gửi lại không, có được cache không.
- **Status code** cho biết thành công hay thất bại, lỗi do ai.
- **Header** cho biết kiểu dữ liệu, cache bao lâu, tài nguyên mới ở đâu.

Cách ngây thơ ở mục 1.2 giấu hết vào body, nên mọi thành phần trung gian đều "mù".

> 💡 Phần "lý do" sau mã số (`Created`, `Conflict`) chỉ để người đọc. Máy chỉ dựa vào con số. Có server bỏ hẳn phần này: Tomcat (bên trong Spring Boot) trả `HTTP/1.1 201 ` với lý do để trống. HTTP/2 thì không còn trường lý do nữa.

### 2.4. Mức độ "REST" (Richardson Maturity Model)

Leonard Richardson chia API thành bốn mức, Martin Fowler phổ biến cách chia này:

| Mức | Đặc điểm | Ví dụ |
|---|---|---|
| 0 | Một URL, một method, HTTP chỉ là ống dẫn | `POST /api` ở mục 1.2 |
| 1 | Có nhiều tài nguyên (nhiều URL) | `POST /bookings/confirm`, `POST /bookings/get` |
| 2 | Tài nguyên **và** method, status code đúng nghĩa | `GET /v1/bookings/b-9` → `200` hoặc `404` |
| 3 | Thêm **hypermedia**: response chứa link tới các hành động tiếp theo (HATEOAS) | Response của hold có link `"confirm": "/v1/bookings"` |

> 💬 **Nói thật:** gần như mọi API được gọi là "REST" ngoài thực tế dừng ở **mức 2**. Mức 3 có giá trị khi client được viết để tự khám phá API, điều hiếm khi xảy ra. TicketHub nhắm **mức 2 làm cho thật chắc**. Biết mức 3 để trả lời phỏng vấn và để hiểu vì sao Fielding nói nhiều API "chưa phải REST".

---

## 3. Mô hình hóa tài nguyên TicketHub

### 3.1. Từ bảng thuật ngữ ra tài nguyên

Tài nguyên là **danh từ** trong nghiệp vụ, và ta đã có sẵn danh sách danh từ: [bảng thuật ngữ](../../glossary.md). Quy trình:

1. Lấy các danh từ khách hàng hoặc người tổ chức **cần nhìn thấy hoặc thao tác**: event, seat, hold, booking, ticket, waitlist.
2. Với mỗi danh từ, hỏi: nó **tồn tại độc lập** hay **chỉ có nghĩa bên trong** một danh từ khác?
3. Với mỗi động tác trên danh từ đó, hỏi: nó khớp với method HTTP nào? Nếu không khớp, nó có thể biến thành **một tài nguyên mới** không?

Quy ước đặt tên (giữ nhất quán cho toàn API):

- Danh từ **số nhiều**, chữ thường, nối bằng `-`: `/v1/events`, `/v1/waitlist-entries`.
- ID nằm sau tập hợp: `/v1/events/42`.
- **Không có động từ** trong URL khi method đã nói lên hành động: `DELETE /v1/holds/h-123`, không phải `POST /v1/holds/h-123/delete`.
- Lồng nhau tối đa **một cấp** dưới tài nguyên cha (`/v1/events/42/seats`). Lồng sâu hơn làm URL dài và buộc client phải biết cả chuỗi ID.

### 3.2. Event

```
POST   /v1/events                 Người tổ chức tạo sự kiện         201 + Location
GET    /v1/events                 Tìm, lọc, phân trang              200
GET    /v1/events/{eventId}       Xem một sự kiện                   200 | 404
PATCH  /v1/events/{eventId}       Sửa tên, mô tả                    200 | 404 | 412
```

Không có `DELETE /v1/events/{eventId}` ở M3. Vì sao? Sự kiện đã bán vé thì không thể "biến mất": booking tham chiếu tới nó bằng `EventId` ([class diagram](../../architecture/class-diagram-m0.md), mục 3.3). Muốn dừng bán thì sau này thêm trạng thái `CANCELLED` cho event, đó là một thay đổi trạng thái chứ không phải xóa. Bài học chung: **trước khi mở `DELETE`, hỏi "xóa rồi thì những thứ tham chiếu tới nó ra sao?"**

### 3.3. Seat

```
GET    /v1/events/{eventId}/seats             Sơ đồ ghế (lọc ?status=AVAILABLE)     200 | 404
GET    /v1/events/{eventId}/seats/{seatCode}  Một ghế                               200 | 404
```

**Vì sao seat nằm dưới event?** Bảng thuật ngữ nói rõ: ghế `A1` của Rock Night và ghế `A1` của Jazz Day là **hai ghế khác nhau**. Mã ghế chỉ duy nhất **trong một sự kiện**, nên URL phải chứa `eventId`.

**Vì sao không có `PATCH /v1/events/42/seats/A1 {"status": "BOOKED"}`?** Đây là sai lầm thiết kế phổ biến nhất của người mới: lộ trạng thái ra như một trường ghi được. Nếu cho phép, client có thể chuyển ghế sang `BOOKED` mà không qua hold, không tính tiền, không kiểm tra hạn. Toàn bộ luật trong `Seat.hold()`, `Seat.confirm()` và aggregate `Event` bị đi vòng. Trạng thái ghế chỉ được đổi **gián tiếp** qua các tài nguyên nghiệp vụ: tạo hold, tạo booking, hủy booking. API phản ánh đúng quy tắc của domain: "mọi thay đổi trạng thái ghế đi qua một cửa duy nhất".

### 3.4. Hold

```
POST   /v1/events/{eventId}/holds    Giữ ghế (tất cả hoặc không)        201 | 404 | 409 | 422
GET    /v1/holds/{holdId}            Xem lần giữ, còn hạn không         200 | 404
DELETE /v1/holds/{holdId}            Khách tự nhả ghế trước hạn          204 | 404 | 409
```

Có hai quyết định đáng bàn.

**Quyết định A: tạo dưới event, nhưng địa chỉ ở cấp gốc.** Hold được **tạo** qua `/v1/events/{eventId}/holds` vì nó thuộc aggregate `Event` (class diagram, mục 3.2): server cần biết sự kiện nào để khóa và kiểm tra ghế. Nhưng sau khi tạo, hold có ID duy nhất toàn hệ thống, nên địa chỉ của nó là `/v1/holds/{holdId}`. Client chỉ cần giữ một chuỗi ID.

| Phương án | Ưu | Nhược |
|---|---|---|
| **`/v1/holds/{holdId}`** (chọn) | URL ngắn; client chỉ lưu `holdId` | Server phải tra được event từ `holdId` |
| `/v1/events/{eventId}/holds/{holdId}` | Phản ánh đúng quan hệ sở hữu | Client phải lưu cả cặp ID; URL dài |

Cả hai đều đúng REST. Điều quan trọng là **chọn một kiểu và dùng nhất quán** cho mọi tài nguyên con.

**Quyết định B: `DELETE` một hold nghĩa là gì?** Mô hình M0 có `HoldStatus` gồm `ACTIVE`, `CONFIRMED`, `EXPIRED`, chưa có "khách tự nhả". Khi mở `DELETE`, ta cần thêm trạng thái `RELEASED` và cập nhật [bảng thuật ngữ](../../glossary.md) cùng sơ đồ trạng thái **trước** khi viết code (đúng quy ước của glossary). Lần giữ vẫn còn trong hệ thống với trạng thái `RELEASED`, chỉ là không còn hiệu lực. Nếu hold đã `CONFIRMED` thì trả `409`: muốn trả ghế thì phải hủy booking.

### 3.5. Booking

```
POST   /v1/bookings                          Xác nhận một hold → booking       201 | 409 | 422
GET    /v1/bookings/{bookingId}              Xem booking                        200 | 404
POST   /v1/bookings/{bookingId}/cancellation Hủy booking                        200 | 404 | 409
GET    /v1/bookings/{bookingId}/tickets      Vé của booking                     200 | 404
```

**Vì sao `/v1/bookings` ở cấp gốc?** Class diagram (mục 3.3): `Booking` là **aggregate riêng**, vòng đời dài hơn sự kiện, tham chiếu `Event` bằng ID. Cấu trúc URL nên phản ánh ranh giới aggregate.

**Vì sao xác nhận là `POST /v1/bookings` với body `{"holdId": "h-123"}`?** Vì kết quả của việc xác nhận là **một tài nguyên mới ra đời**: booking. "Tạo một phần tử mới trong tập hợp" chính là nghĩa của `POST` lên một tập hợp.

**Hủy booking: vì sao không dùng `DELETE /v1/bookings/{bookingId}`?** `DELETE` nói "tài nguyên này không còn ở địa chỉ này nữa". Nhưng booking bị hủy **vẫn tồn tại**: khách vẫn xem được lịch sử, kế toán vẫn cần nó, trạng thái chỉ chuyển `CONFIRMED → CANCELLED`. Có ba cách thể hiện một hành động không vừa với CRUD:

| Cách | Ví dụ | Nhận xét |
|---|---|---|
| Biến hành động thành **tài nguyên** (chọn) | `POST /v1/bookings/b-9/cancellation` | Thuần REST: tạo ra "một lần hủy". Sau này có thể thêm `GET .../cancellation` để xem lý do, thời điểm |
| Custom method | `POST /v1/bookings/b-9:cancel` | Kiểu Google API Design Guide (AIP-136). Rõ ràng, phổ biến ở Google Cloud |
| Sửa trạng thái | `PATCH /v1/bookings/b-9 {"status":"CANCELLED"}` | **Tránh**: lại là lộ trạng thái ra như trường ghi được (mục 3.3) |

### 3.6. Bảng tổng hợp API M3

| Method | URL | Ý nghĩa | Thành công | Lỗi chính |
|---|---|---|---|---|
| `POST` | `/v1/events` | Tạo sự kiện | `201` + `Location` | `400`, `422` |
| `GET` | `/v1/events` | Tìm sự kiện | `200` | `400` |
| `GET` | `/v1/events/{eventId}` | Xem sự kiện | `200` | `404` |
| `PATCH` | `/v1/events/{eventId}` | Sửa thông tin | `200` | `404`, `412`, `422` |
| `GET` | `/v1/events/{eventId}/seats` | Sơ đồ ghế | `200` | `404` |
| `POST` | `/v1/events/{eventId}/holds` | Giữ ghế | `201` + `Location` | `404`, `409`, `422` |
| `GET` | `/v1/holds/{holdId}` | Xem hold | `200` | `404` |
| `DELETE` | `/v1/holds/{holdId}` | Nhả hold | `204` | `404`, `409` |
| `POST` | `/v1/bookings` | Xác nhận hold | `201` + `Location` | `409`, `422` |
| `GET` | `/v1/bookings/{bookingId}` | Xem booking | `200` | `404` |
| `POST` | `/v1/bookings/{bookingId}/cancellation` | Hủy booking | `200` | `404`, `409` |

> ✅ **Tự kiểm tra 3:** (a) Vì sao không có `PUT /v1/events/42/seats/A1`? (b) Khách muốn xem "các hold đang hoạt động của tôi". URL nào hợp lý?
> <details><summary>Đáp án</summary>(a) Ghế không được client tạo hay thay thế từng cái một: sơ đồ ghế sinh ra cùng sự kiện, trạng thái ghế chỉ đổi qua hold/booking. Cho phép <code>PUT</code> là cho phép đi vòng qua luật nghiệp vụ. (b) <code>GET /v1/customers/me/holds?status=ACTIVE</code> (từ M7, "me" lấy từ token) hoặc <code>GET /v1/holds?customerId=u1&status=ACTIVE</code>. Kiểu <code>/me/...</code> an toàn hơn vì client không thể đổi <code>customerId</code> để xem hold của người khác.</details>

---

## 4. Method: an toàn và idempotent

### 4.1. Hai tính chất, định nghĩa chính xác

RFC 9110 (HTTP Semantics, mục 9.2) định nghĩa:

- **An toàn (safe):** client gửi request **không yêu cầu** thay đổi trạng thái trên server. Ví dụ `GET`. (Server vẫn có thể ghi log, tăng bộ đếm; điều quan trọng là client không *yêu cầu* và không *chịu trách nhiệm* về thay đổi đó.)
- **Idempotent:** gửi **cùng một request N lần** thì **tác động lên trạng thái server** giống như gửi 1 lần.

| Method | An toàn | Idempotent | Dùng trong TicketHub |
|---|---|---|---|
| `GET`, `HEAD`, `OPTIONS` | ✅ | ✅ | Đọc sự kiện, sơ đồ ghế, booking |
| `PUT` (thay thế toàn bộ) | ❌ | ✅ | (Chưa cần ở M3) |
| `DELETE` | ❌ | ✅ | Nhả hold |
| `PATCH` (sửa một phần) | ❌ | Không bắt buộc | Sửa thông tin sự kiện |
| `POST` | ❌ | ❌ | Tạo sự kiện, hold, booking, cancellation |

Để ý: idempotent nói về **trạng thái**, không nói về **response**. Gọi `DELETE /v1/holds/h-123` lần đầu trả `204`, lần hai có thể trả `404` hoặc `204`. Trạng thái sau hai lần vẫn như sau một lần: hold đã nhả. Vậy vẫn idempotent.

**Vì sao `PATCH` không chắc idempotent?** Vì nó tùy vào nội dung. `PATCH {"name": "Rock Night 2027"}` (JSON Merge Patch, RFC 7396) gửi hai lần thì kết quả như nhau, nên idempotent. Nhưng một thao tác `add` vào cuối mảng của JSON Patch (RFC 6902) gửi hai lần thì mảng có thêm **hai** phần tử.

### 4.2. Vì sao tính chất này quan trọng: mạng mất phản hồi

Quay lại tình huống mục 1.1. Đi từng bước:

```
App mobile                         Server                         Database
    │ ── POST /v1/bookings ───────────►│                                 │
    │    {"holdId":"h-123"}            │ ── tạo booking b-9 ────────────►│  bookings: [b-9]
    │                                  │◄── OK ──────────────────────────│
    │     ✗ ◄── 201 Created (b-9) ─────│   phản hồi bị mất trên đường về
    │                                  │
    │  (chờ 10 giây, timeout)          │
    │  "Không biết thành công chưa?"   │
    │ ── POST /v1/bookings ───────────►│                                 │
    │    {"holdId":"h-123"}            │ ── ??? ────────────────────────►│
```

Client **không thể phân biệt** ba trường hợp: request chưa tới server, server đang xử lý, hay server đã xử lý xong nhưng phản hồi bị mất. Cách an toàn duy nhất là **gửi lại**, và điều đó chỉ an toàn nếu request idempotent.

- Với `GET` và `DELETE`: gửi lại thoải mái. RFC 9110 cho phép client **tự động** gửi lại request có method idempotent khi kết nối đứt trước khi đọc được phản hồi.
- Với `POST /v1/bookings`: nếu server ngây thơ tạo booking mới mỗi lần, sẽ có **b-9 và b-10** cho cùng một hold.

### 4.3. Làm cho `POST` an toàn khi gửi lại

Có hai công cụ (chi tiết ở [G4.12](12-idempotency-retry.md)):

**Công cụ 1: khóa tự nhiên.** Với `POST /v1/bookings`, `holdId` chính là khóa tự nhiên: mỗi hold chỉ sinh tối đa một booking (SEAT-04 đã yêu cầu "confirm hai lần không tạo hai booking"). Lần gửi thứ hai, server thấy hold đã `CONFIRMED` bởi booking b-9 thì **trả lại b-9**, không tạo mới. Ở database có thêm `UNIQUE (hold_id)` làm lớp bảo vệ cuối.

**Công cụ 2: `Idempotency-Key`.** Client sinh một UUID cho **mỗi ý định** (không phải mỗi lần gửi) và gửi kèm header. Server lưu `(key → response)` và trả lại đúng response đã lưu nếu gặp lại key. Header này đang được IETF chuẩn hóa (bản nháp `draft-ietf-httpapi-idempotency-key-header`); Stripe và nhiều cổng thanh toán đã dùng từ lâu.

**Bẫy đáng nhớ ở `POST /v1/events/42/holds`.** Không có khóa tự nhiên ở đây. Thử đi từng bước nếu không có `Idempotency-Key`:

```
Lần 1: giữ A1, A2 → server tạo h-123, A1 A2 thành HELD → phản hồi bị mất
Lần 2: giữ A1, A2 → server thấy A1 đang HELD → 409 "Ghế A1 không còn trống"
```

Khách nhận được thông báo "ghế đã có người giữ", trong khi **chính khách** đang giữ nó. Mười phút sau h-123 hết hạn, ghế được nhả, và khách mất ghế mà không hiểu vì sao. Vì vậy TicketHub yêu cầu `Idempotency-Key` cho **cả** `POST .../holds` lẫn `POST /v1/bookings`.

### 4.4. Bảng idempotency từng endpoint của TicketHub

| Endpoint | Idempotent theo HTTP? | Gửi lại lần 2 thì TicketHub làm gì |
|---|---|---|
| `GET` mọi thứ | ✅ | Trả dữ liệu hiện tại (có thể đã khác lần 1, vẫn đúng) |
| `POST /v1/events` | ❌ | Có `Idempotency-Key` thì trả lại sự kiện đã tạo; không có thì có thể tạo trùng (chấp nhận ở M3, vì người tổ chức ít khi gửi lại) |
| `POST /v1/events/{id}/holds` | ❌ | **Bắt buộc** `Idempotency-Key`: trả lại hold đã tạo, không báo `409` oan |
| `DELETE /v1/holds/{id}` | ✅ | Hold đã `RELEASED` thì trả `204` lần nữa |
| `POST /v1/bookings` | ❌ | Khóa tự nhiên `holdId`: trả lại booking đã có |
| `POST /v1/bookings/{id}/cancellation` | ❌ theo HTTP, nhưng **ta thiết kế cho idempotent** | Booking đã `CANCELLED` thì trả `200` với booking hiện tại, không ném lỗi |

Dòng cuối là một quyết định thiết kế có chủ đích. Domain hiện tại (`Seat.cancel()`) ném `InvalidSeatTransitionException` nếu hủy một ghế không ở trạng thái `BOOKED`. Nếu use case gọi thẳng domain lần hai, khách gửi lại sẽ nhận `409` dù việc hủy đã thành công. Use case `CancelBooking` vì thế phải kiểm tra trước: booking đã `CANCELLED` thì trả về luôn.

> ✅ **Tự kiểm tra 4:** Một API có `POST /counters/7/increment`. Nó có idempotent không? Làm sao để client gửi lại an toàn?
> <details><summary>Đáp án</summary>Không: gửi hai lần thì tăng hai lần. Cách sửa: (1) client gửi <code>Idempotency-Key</code>, server nhớ key đã xử lý; hoặc (2) đổi thiết kế thành <code>PUT /counters/7 {"value": 8}</code> kèm <code>If-Match</code> theo phiên bản (mục 10), khi đó gửi lại cùng request thì giá trị vẫn là 8.</details>

---

## 5. Status code: con dấu cho từng tình huống

### 5.1. Năm nhóm và câu hỏi "lỗi của ai?"

| Nhóm | Nghĩa | Ai cần làm gì |
|---|---|---|
| `1xx` | Thông tin tạm thời | Hiếm khi tự dùng |
| `2xx` | Thành công | Không ai |
| `3xx` | Chuyển hướng | Client đi tới địa chỉ khác |
| `4xx` | **Client** sai | Client phải sửa request; gửi lại y nguyên thường vẫn lỗi (ngoại lệ như `409`, `429` khi trạng thái thay đổi) |
| `5xx` | **Server** sai | Client có thể thử lại sau; server phải sửa |

Phân biệt 4xx/5xx có hậu quả thật: hệ thống giám sát (M6) báo động khi tỷ lệ **5xx** tăng, vì đó là lỗi của bạn. Nếu bạn trả `500` cho "ghế đã có người giữ" (lỗi nghiệp vụ bình thường), đêm mở bán Rock Night sẽ có hàng nghìn báo động giả.

### 5.2. Các mã TicketHub dùng

| Mã | Tên | Khi nào ở TicketHub |
|---|---|---|
| `200` | OK | Đọc thành công; hủy booking thành công (trả booking) |
| `201` | Created | Tạo event, hold, booking. **Kèm header `Location`** trỏ tới tài nguyên mới |
| `204` | No Content | Nhả hold thành công, không có body |
| `400` | Bad Request | Request **sai hình dạng**: JSON hỏng, thiếu trường bắt buộc, sai kiểu (`"seats": "A1"` thay vì mảng) |
| `401` | Unauthorized | Chưa xác thực: thiếu hoặc sai token (M7). Tên gây nhầm, thực chất là "chưa xác thực" |
| `403` | Forbidden | Đã xác thực nhưng không có quyền: khách thường gọi `POST /v1/events` |
| `404` | Not Found | Tài nguyên **trong URL** không tồn tại: `/v1/events/99` |
| `405` | Method Not Allowed | `PUT /v1/events/42/seats`. Phải kèm header `Allow: GET` |
| `409` | Conflict | Request hợp lệ nhưng **xung đột với trạng thái hiện tại**: ghế đã được giữ, hold đã hết hạn, hold đã xác nhận |
| `412` | Precondition Failed | `If-Match` không khớp phiên bản hiện tại (mục 10) |
| `415` | Unsupported Media Type | Gửi `Content-Type: text/plain` cho endpoint nhận JSON |
| `422` | Unprocessable Content | Request đúng hình dạng nhưng **giá trị không hợp lệ**: mã ghế `Z0`, giữ ghế không có trong sơ đồ, `holdId` trong body không tồn tại |
| `429` | Too Many Requests | Vượt rate limit (M7). Kèm `Retry-After` |
| `500` | Internal Server Error | Lỗi không lường trước. **Không bao giờ** lộ stack trace |
| `503` | Service Unavailable | Bảo trì, quá tải. Kèm `Retry-After` nếu biết |

### 5.3. Bốn cặp hay nhầm

**`400` hay `422`?** Có hai trường phái. Một số API (Stripe chẳng hạn) dùng `400` cho hầu hết lỗi dữ liệu đầu vào. Một số khác tách: `400` cho sai hình dạng, `422` cho đúng hình dạng nhưng sai giá trị. TicketHub chọn **tách**, vì hai loại lỗi đến từ hai tầng khác nhau và client xử lý khác nhau:

```
{"seats": "A1"}                  → sai kiểu, framework phát hiện khi đọc JSON    → 400
{"seats": []}                    → thiếu dữ liệu, Bean Validation phát hiện        → 400
{"seats": ["Z0"]}                → đúng hình dạng, SeatCode.parse ném lỗi domain  → 422
{"seats": ["A1"]} (A1 đang HELD) → hợp lệ, nhưng xung đột trạng thái              → 409
```

Quy tắc dễ nhớ: `400` là "tôi **không đọc được** bạn nói gì", `422` là "tôi đọc được nhưng **giá trị không chấp nhận được**", `409` là "giá trị đúng nhưng **thế giới hiện tại không cho phép**". Chọn trường phái nào cũng được, miễn là ghi vào quy ước API và làm nhất quán.

**`404` hay `422` khi một ID không tồn tại?** Phụ thuộc ID nằm ở đâu:

- `GET /v1/holds/h-999` → `404`: **tài nguyên đích** (địa chỉ trong URL) không có.
- `POST /v1/bookings {"holdId":"h-999"}` → `422`: tài nguyên đích `/v1/bookings` vẫn tồn tại, chỉ là **giá trị trong body** tham chiếu tới thứ không có.

Nhiều API trả `404` cho cả hai, cũng chấp nhận được. Nhưng `404` cho `POST /v1/bookings` dễ khiến người debug nghĩ sai URL.

**`409` hay `410` cho hold đã hết hạn?** `410 Gone` nghĩa là "tài nguyên **ở URL này** đã vĩnh viễn biến mất". Khi xác nhận bằng `POST /v1/bookings`, URL đích là `/v1/bookings`, nó không biến mất. Cái có vấn đề là **trạng thái** của hold. Vậy `409` đúng hơn. Còn `GET /v1/holds/h-123` cho một hold hết hạn thì sao? Hold vẫn tồn tại (trạng thái `EXPIRED`), nên trả `200` với `"status": "EXPIRED"`.

**`403` hay `404` khi xem booking của người khác?** Trả `403` là ngầm xác nhận "booking b-9 **có tồn tại**, chỉ là không phải của bạn". Kẻ xấu có thể dò ID để biết có bao nhiêu booking. Nhiều hệ thống trả `404` để không lộ sự tồn tại. TicketHub chọn `404` cho tài nguyên thuộc về khách khác (làm ở M7, xem [G8.03](../gd8-bao-mat/03-authorization.md)).

### 5.4. Cây quyết định

```
Request tới
  │
  ├─ Không đọc được JSON / thiếu trường / sai kiểu? ─────────────► 400
  ├─ Chưa xác thực? ─────────────────────────────────────────────► 401
  ├─ Không có quyền? ────────────────────────────────────────────► 403 (hoặc 404 để giấu)
  ├─ Tài nguyên trong URL không tồn tại? ────────────────────────► 404
  ├─ Method không hỗ trợ cho URL này? ───────────────────────────► 405 + Allow
  ├─ Giá trị không hợp lệ theo luật dữ liệu? ────────────────────► 422
  ├─ If-Match không khớp? ───────────────────────────────────────► 412
  ├─ Xung đột với trạng thái hiện tại? ──────────────────────────► 409
  ├─ Quá giới hạn tần suất? ─────────────────────────────────────► 429 + Retry-After
  ├─ Lỗi không lường trước? ─────────────────────────────────────► 500 (log chi tiết, body chung chung)
  └─ Thành công: tạo mới → 201 + Location · không có body → 204 · còn lại → 200
```

(Trong framework thật, thứ tự kiểm tra hơi khác: router thường trả `404`/`405` trước khi đọc body. Cây này để bạn chọn mã, không phải để mô tả thứ tự chạy.)

---

## 6. Problem Details: định dạng lỗi chuẩn

### 6.1. Vấn đề

Status code `409` cho client biết "xung đột", nhưng không nói **xung đột gì**: ghế đã được giữ? hold đã hết hạn? hold đã xác nhận? App mobile cần biết để hiện đúng thông báo và đúng nút bấm ("Chọn ghế khác" hay "Giữ lại từ đầu"). Nếu mỗi endpoint tự nghĩ ra một kiểu JSON lỗi, client phải viết một bộ đọc lỗi riêng cho từng endpoint.

### 6.2. RFC 9457

RFC 9457 "Problem Details for HTTP APIs" (2023) là chuẩn cho body lỗi. Nó **thay thế RFC 7807** (2016). Roadmap ghi RFC 7807 vì đó là tên quen thuộc; hai bản gần như giống nhau, 9457 làm rõ thêm vài điểm. Media type là `application/problem+json`.

```json
{
  "type": "https://tickethub.example/problems/seat-not-available",
  "title": "Ghế không còn trống",
  "status": 409,
  "detail": "Ghế A2 không còn trống (trạng thái: HELD)",
  "instance": "/v1/events/42/holds",
  "seat": "A2",
  "seatStatus": "HELD"
}
```

(Đây là phản hồi thật của bản Spring Boot thử nghiệm ở [G4.03](03-spring-boot.md). Câu `detail` lấy nguyên từ thông điệp của `SeatNotAvailableException` trong code M0.)

| Trường | Ý nghĩa | Quy tắc |
|---|---|---|
| `type` | URI định danh **loại lỗi** | Ổn định mãi mãi. Client dùng trường này để rẽ nhánh. Nên trỏ tới trang tài liệu giải thích lỗi. Không có thì mặc định là `about:blank` |
| `title` | Mô tả ngắn **của loại lỗi** | Giống nhau cho mọi lần xảy ra cùng loại |
| `status` | Bản sao status code | Tiện khi body bị tách khỏi response (log, hàng đợi) |
| `detail` | Mô tả **của lần xảy ra này** | Cho người đọc. **Client không được parse chuỗi này** |
| `instance` | URI của lần xảy ra này | Thường là đường dẫn request, hoặc ID để tra log |
| Trường mở rộng | Dữ liệu riêng của loại lỗi | Ở đây là `seat`, `seatStatus`. Client đọc được bằng máy |

Hai trường `seat` và `seatStatus` cho thấy sức mạnh của chuẩn này: app mobile **không cần đọc câu chữ**, chỉ cần `problem.seat` để tô đỏ ghế A2 trên sơ đồ.

### 6.3. Ánh xạ từ exception thật của TicketHub

Code M0 đã có `DomainException` và các lớp con trong `io.tickethub.domain.error`. Một số exception có sẵn getter mang dữ liệu: `SeatNotAvailableException.seat()`, `.status()`; `InvalidSeatTransitionException.seat()`, `.from()`, `.to()`. Đó chính là nguồn cho các trường mở rộng.

| Exception (domain) | Có trong code M0? | HTTP | `type` (sau `.../problems/`) | Trường mở rộng |
|---|---|---|---|---|
| `SeatNotAvailableException` | ✅ | `409` | `seat-not-available` | `seat`, `seatStatus` |
| `InvalidSeatTransitionException` | ✅ | `409` | `invalid-seat-transition` | `seat`, `from`, `to` |
| `InvalidInputException` | ✅ | `422` | `invalid-input` | (không) |
| `HoldExpiredException` | Có trong glossary, làm ở SEAT-04 | `409` | `hold-expired` | `holdId`, `expiredAt` |
| `EventNotFoundException` | Có trong glossary | `404` | `event-not-found` | `eventId` |
| `SeatNotFoundException` | Có trong glossary | `404` nếu mã ghế trong URL, `422` nếu trong body | `seat-not-found` | `seat` |
| Lỗi đọc JSON, Bean Validation (tầng web) | — | `400` | `malformed-request` | `errors` (danh sách trường sai) |
| Mọi exception khác | — | `500` | `about:blank` | `traceId` |

Ba nguyên tắc khi làm bảng này:

1. **Domain không biết HTTP.** Không thêm `int httpStatus()` vào `DomainException`. Ánh xạ nằm ở **một chỗ duy nhất** trong tầng web (Spring gọi là `@RestControllerAdvice`, xem [G4.03](03-spring-boot.md)). Ngày mai thêm gRPC (M8), bạn viết một bảng ánh xạ khác mà domain không đổi.
2. **Exception mới phải có dòng trong bảng.** Cách để trình biên dịch nhắc bạn: ở M3, đổi `DomainException` thành `sealed` và liệt kê các lớp con trong `permits`. Khi đó một `switch` trên `DomainException` **không cần nhánh `default`**, và thêm exception mới mà quên ánh xạ thì code **không biên dịch được**. Đây là ứng dụng thật của sealed class ([G0.01](../gd0-nen-tang/01-java-hien-dai.md)).
3. **`500` không lộ gì.** Body chỉ có thông báo chung và một `traceId`. Stack trace, tên class, câu SQL chỉ nằm trong log server (INF-07, [G7.01](../gd7-giam-sat/01-logging.md)). Lộ stack trace là đưa cho kẻ tấn công bản đồ bên trong hệ thống ([G8.01](../gd8-bao-mat/01-owasp.md)).

Ví dụ lỗi validate nhiều trường cùng lúc, dùng trường mở rộng `errors`:

```json
{
  "type": "https://tickethub.example/problems/malformed-request",
  "title": "Yêu cầu sai hình dạng",
  "status": 400,
  "detail": "Có 2 trường không hợp lệ",
  "instance": "/v1/events",
  "errors": [
    { "field": "name", "message": "không được để trống" },
    { "field": "rows", "message": "phải từ 1 đến 26" }
  ]
}
```

> ✅ **Tự kiểm tra 6:** Một đồng nghiệp viết client như sau. Sai ở đâu?
> ```js
> if (problem.detail.includes("hết hạn")) showRestartButton();
> ```
> <details><summary>Đáp án</summary><code>detail</code> là câu cho người đọc, có thể đổi câu chữ, đổi ngôn ngữ bất cứ lúc nào. Phải rẽ nhánh theo <code>problem.type === "https://tickethub.example/problems/hold-expired"</code>. <code>type</code> là hợp đồng, <code>detail</code> thì không.</details>

---

## 7. Biểu diễn dữ liệu: DTO, JSON, thời gian, tiền

### 7.1. Không trả thẳng đối tượng domain

Thử tưởng tượng controller trả thẳng đối tượng `Seat` cho thư viện JSON:

- JSON sẽ có **mọi** getter, kể cả những thứ nội bộ bạn không muốn công bố.
- Ngày bạn đổi tên một method trong domain, JSON đổi theo, **mọi client hỏng** mà không ai cố ý.
- Đối tượng có tham chiếu vòng (sau này `Event` ↔ `Hold`) làm thư viện JSON lặp vô hạn hoặc ném lỗi.

Cách đúng: một lớp **DTO** (Data Transfer Object) riêng cho mỗi hình dạng request/response, thường là `record`, nằm ở tầng web. DTO là **hợp đồng với bên ngoài**; domain là **mô hình bên trong**. Hai thứ thay đổi theo hai nhịp khác nhau, nên tách ra để mỗi bên đổi mà không kéo bên kia.

### 7.2. Quy ước JSON của TicketHub

| Chủ đề | Quy ước | Vì sao |
|---|---|---|
| Tên trường | `camelCase`, giống nhau toàn API | Client JS/Kotlin dùng thẳng |
| Thời điểm | ISO-8601 UTC có `Z`: `"2027-03-01T13:00:00Z"` | Không mơ hồ múi giờ. Client tự đổi sang giờ địa phương để hiển thị |
| Tiền | `{"amount": "500000", "currency": "VND"}`, `amount` là **chuỗi** | JSON number thường được client đọc thành số thực (JavaScript chỉ có `double`), dễ sai số; `Money` trong domain dùng `BigDecimal` |
| ID | Chuỗi mờ (opaque): `"h-123"` | Client không được suy luận gì từ ID; server đổi cách sinh ID thoải mái |
| Enum | Chuỗi: `"HELD"` | Đọc được; nhưng client phải **chịu được giá trị lạ** (mục 9) |
| Trường không có giá trị | Bỏ hẳn trường, hoặc `null`: chọn một và nhất quán | Tránh client phải xử lý cả hai |

Response của `GET /v1/bookings/b-9`:

```json
{
  "id": "b-9",
  "eventId": "42",
  "holdId": "h-123",
  "status": "CONFIRMED",
  "seats": ["A1", "A2"],
  "total": { "amount": "1000000", "currency": "VND" },
  "confirmedAt": "2027-03-01T13:04:12Z"
}
```

---

## 8. Phân trang, lọc, sắp xếp

### 8.1. Vì sao phải phân trang

`GET /v1/events` mà không giới hạn thì khi có 50.000 sự kiện, một request kéo về vài chục MB, giữ một kết nối database lâu, và app mobile treo. Mọi tập hợp có thể lớn đều cần **phân trang** và một **giới hạn tối đa** (TicketHub: `limit` mặc định 20, tối đa 100).

Có ngoại lệ đáng nói: **sơ đồ ghế** không cần phân trang. Mã ghế giới hạn ở hàng `A`–`Z` và số `1`–`99` (`SeatCode`), nên một sự kiện có tối đa 26 × 99 = 2.574 ghế. Mỗi ghế khoảng 40 byte JSON, cả sơ đồ chừng 100 KB, nén gzip còn nhỏ hơn nhiều. Phân trang ở đây chỉ làm client khổ hơn mà không được gì. Biết **khi nào không cần** cũng là một phần của thiết kế.

### 8.2. Offset: đơn giản, nhưng trùng và sót

```
GET /v1/events?sort=startsAt&offset=3&limit=3
```

Server chạy `ORDER BY starts_at, id OFFSET 3 LIMIT 3`. Thử đi từng bước với 7 sự kiện, mỗi trang 3:

```
Ban đầu (sắp theo ngày):  E1(01/3) E2(02/3) E3(05/3) E4(07/3) E5(10/3) E6(12/3) E7(15/3)

Trang 1 (offset 0):       [E1 E2 E3]               ← client đã đọc

Người tổ chức tạo E8 (04/3). Danh sách giờ là:
                          E1 E2 E8 E3 E4 E5 E6 E7
                                   ▲ offset 3 bắt đầu ở đây

Trang 2 (offset 3):       [E3 E4 E5]
                           ▲ E3 bị TRÙNG (đã có ở trang 1)
                           E8 bị SÓT hoàn toàn (nằm ở vị trí 2, client đã đi qua)
```

Kịch bản ngược lại, E2 bị xóa sau khi client đọc trang 1:

```
Danh sách giờ là:         E1 E3 E4 E5 E6 E7
Trang 2 (offset 3):       [E5 E6 E7]        ← E4 bị SÓT: nó trượt lên vị trí 2
```

Thêm một vấn đề hiệu năng: `OFFSET 100000` buộc database **đọc rồi vứt** 100.000 dòng trước khi trả 20 dòng cần thiết. Trang càng sâu càng chậm.

### 8.3. Cursor (keyset): nhớ "đã đọc tới đâu"

Thay vì nói "bỏ qua 3 dòng", client nói "cho tôi các dòng **đứng sau** dòng cuối cùng tôi đã thấy":

```sql
SELECT * FROM events
WHERE (starts_at, id) > (:lastStartsAt, :lastId)   -- vị trí dòng cuối trang trước
ORDER BY starts_at, id
LIMIT 21;                                          -- lấy dư 1 dòng để biết còn trang sau không
```

Cùng hai kịch bản trên:

```
Trang 1:                  [E1 E2 E3], con trỏ = (05/3, E3)
Chèn E8 (04/3), trang 2:  các dòng sau (05/3, E3) → [E4 E5 E6]   ✓ không trùng
Xóa E2, trang 2:          các dòng sau (05/3, E3) → [E4 E5 E6]   ✓ không sót
```

E8 vẫn không xuất hiện trong lượt duyệt này, vì nó đứng **trước** con trỏ. Đó là hành vi chấp nhận được: lượt duyệt tiến về phía trước nhất quán, không trùng, không sót những gì đã tồn tại. (Các kết quả này đã được kiểm chứng bằng chương trình ở Bài 5.)

**Vì sao cần `id` trong con trỏ?** Hai sự kiện có thể cùng `starts_at`. Nếu con trỏ chỉ có ngày, các sự kiện trùng ngày với dòng cuối sẽ bị nhảy qua. Thêm `id` làm cột phụ để thứ tự là **duy nhất**, giống bẫy 3 trong [bài heap](../gd0-nen-tang/09-heap.md).

Với index trên `(starts_at, id)`, database nhảy thẳng tới vị trí con trỏ ([G4.05](05-index.md)), nên trang thứ 1.000 nhanh như trang 1.

Con trỏ gửi cho client nên là **chuỗi mờ**, ví dụ Base64 của `{"startsAt":"2027-03-05T13:00:00Z","id":"E3"}`. Client chỉ việc gửi lại, không tự chế. Server đổi cấu trúc con trỏ thoải mái.

```json
{
  "items": [ { "id": "E1" }, { "id": "E2" }, { "id": "E3" } ],
  "nextCursor": "eyJzdGFydHNBdCI6IjIwMjctMDMtMDVUMTM6MDA6MDBaIiwiaWQiOiJFMyJ9"
}
```

`nextCursor` vắng mặt nghĩa là hết dữ liệu.

| | Offset | Cursor |
|---|---|---|
| Nhảy tới trang bất kỳ | ✅ | ❌ (chỉ tới/lui) |
| Đúng khi dữ liệu thay đổi | ❌ trùng, sót | ✅ |
| Hiệu năng trang sâu | Chậm dần | Đều |
| Hiện "trang 5/120" | Dễ | Khó (phải đếm riêng) |
| Hợp với | Bảng quản trị ít thay đổi | Danh sách lớn, cuộn vô hạn, API công khai |

TicketHub chọn **cursor** cho `GET /v1/events` và mọi danh sách công khai.

### 8.4. Lọc và sắp xếp

```
GET /v1/events?status=ON_SALE&from=2027-03-01T00:00:00Z&to=2027-03-31T23:59:59Z&q=rock&sort=startsAt&limit=20
```

- Lọc bằng query parameter cùng tên với trường trong response.
- Sắp xếp chỉ theo **danh sách cho phép** (`startsAt`, `name`). Cho sắp theo cột tùy ý thì client có thể yêu cầu sắp theo cột không có index, và database phải quét cả bảng.
- Tham số lạ (`?sotr=name`) thì trả `400` thay vì lặng lẽ bỏ qua: lỗi chính tả của client lộ ra ngay.

---

## 9. Versioning và tiến hóa API

### 9.1. Thay đổi nào phá vỡ client?

Nguyên tắc: một thay đổi là **phá vỡ** (breaking) nếu một client đang chạy đúng, không sửa gì, sẽ chạy sai sau thay đổi.

| Thay đổi | Phá vỡ? | Vì sao |
|---|---|---|
| Thêm trường `subtitle` vào response | Không* | Client đúng chuẩn bỏ qua trường lạ |
| Thêm endpoint mới | Không | Không ai đang gọi nó |
| Thêm query parameter **tùy chọn** | Không | Không gửi thì hành vi như cũ |
| Đổi tên `startsAt` → `startTime` | **Có** | Client đọc `startsAt` nhận `undefined` |
| Xóa trường | **Có** | Như trên |
| Đổi kiểu `amount` từ chuỗi sang số | **Có** | Code parse của client hỏng |
| Thêm trường **bắt buộc** vào request | **Có** | Request cũ thiếu trường, bị `400` |
| Đổi `409` thành `422` cho cùng một lỗi | **Có** | Client rẽ nhánh theo status code |
| Thêm giá trị enum mới (`SeatStatus.BLOCKED`) | **Có thể** | Client viết `switch` không có nhánh mặc định sẽ hỏng |

(*) "Không" với điều kiện client tuân theo nguyên tắc **tolerant reader**: bỏ qua trường lạ, chịu được giá trị enum lạ. Ghi điều này vào tài liệu API ngay từ đầu, để sau này bạn có quyền thêm trường.

### 9.2. Các cách đánh phiên bản

| Cách | Ví dụ | Ưu | Nhược |
|---|---|---|---|
| **Trong URL** (chọn) | `/v1/events` | Rõ ràng, thấy ngay trong log, dễ định tuyến ở gateway | "Cùng một tài nguyên" có hai URL |
| Header tùy chỉnh | `Api-Version: 2` | URL sạch | Khó thử bằng trình duyệt, dễ quên |
| Media type | `Accept: application/vnd.tickethub.v2+json` | Đúng tinh thần HTTP nhất | Phức tạp với client và công cụ |

TicketHub dùng `/v1` trong URL **ngay từ ngày đầu**, kể cả khi chưa có v2. Thêm `/v1` sau khi đã công bố thì chính việc thêm đó là một thay đổi phá vỡ.

### 9.3. Quy trình bỏ một phiên bản cũ

1. Ra `/v2` song song với `/v1`.
2. Response của `/v1` thêm header báo trước: `Deprecation` (RFC 9745) cho biết phiên bản đã bị khuyến cáo ngừng dùng, `Sunset` (RFC 8594) cho biết ngày tắt.
3. Đo xem client nào còn gọi `/v1` (log theo API key, M6).
4. Liên hệ, chờ hết hạn, rồi mới tắt.

> 💬 **Nói thật:** ở M3, TicketHub chỉ có client do chính bạn viết, nên mọi thay đổi đều "không phá vỡ ai". Ta vẫn làm đúng quy trình vì thói quen này đắt giá đúng vào lúc bạn **không** kiểm soát được client: app mobile cũ người dùng không chịu cập nhật, hoặc đối tác bán lại.

---

## 10. ETag: chống ghi đè lẫn nhau và cache có điều kiện

Hai nhân viên của người tổ chức cùng mở trang sửa Rock Night. Anh Minh sửa mô tả, chị Lan sửa tên. Cả hai bấm lưu. Với `PATCH` ngây thơ, bản lưu sau **đè mất** thay đổi của người kia mà không ai biết. Đây là lỗi "lost update" (bạn sẽ gặp lại ở tầng database trong [G4.07](07-locking-db.md)).

HTTP có sẵn cơ chế khóa lạc quan (optimistic locking):

```
1. GET /v1/events/42          → 200, ETag: "v7"        (cả Minh và Lan đều nhận "v7")
2. Minh: PATCH /v1/events/42, If-Match: "v7"  → 200, ETag: "v8"
3. Lan:  PATCH /v1/events/42, If-Match: "v7"  → 412 Precondition Failed
         (phiên bản hiện tại là v8, Lan phải tải lại rồi sửa tiếp)
```

`ETag` là một chuỗi đại diện cho phiên bản của tài nguyên (thường là số phiên bản trong database, hoặc hash nội dung). Cùng cơ chế này dùng cho cache: client gửi `If-None-Match: "v8"`, nếu chưa đổi thì server trả `304 Not Modified` không kèm body, tiết kiệm băng thông. Chi tiết về cache ở [G4.10](10-caching-redis.md).

---

## 11. Luyện tập

Các bài 1–4 làm trên giấy (hoặc file ghi chú). Bài 5–6 viết code Java chạy thật, không cần Spring, không cần Maven. Viết vào thư mục nháp **ngoài repo**.

### Bài 1. Thiết kế endpoint

Thiết kế URL, method, status code thành công cho: (a) xem các hold đang hoạt động của tôi; (b) tham gia hàng chờ của sự kiện 42 (SEAT-07, mỗi khách tối đa một vị trí); (c) gia hạn hold thêm 5 phút; (d) xem các vé của booking b-9; (e) rời hàng chờ.

<details>
<summary>Lời giải</summary>

(a) `GET /v1/customers/me/holds?status=ACTIVE` → `200`.

(b) `POST /v1/events/42/waitlist-entries` → `201` + `Location: /v1/waitlist-entries/w-5`. Khách đã có trong hàng chờ thì `409` (glossary: mỗi khách tối đa một vị trí), kèm `type` `.../already-in-waitlist`. Một phương án khác cũng hợp lý: trả `200` với vị trí hiện có (idempotent), miễn là ghi rõ trong tài liệu.

(c) `POST /v1/holds/h-123/extensions` với body `{"minutes": 5}` → `201`. Biến hành động thành tài nguyên, giữ được lịch sử gia hạn. Phương án `PATCH /v1/holds/h-123 {"expiresAt": "..."}` cũng gặp, nhưng nó cho client tự đặt thời điểm hết hạn, khó kiểm soát luật "tối đa gia hạn 1 lần". Lưu ý: gia hạn đụng tới khóa của heap ở SEAT-03 (bẫy 2 trong [bài heap](../gd0-nen-tang/09-heap.md)), nên trong domain phải làm bằng cách đánh dấu mục cũ là rác và thêm mục mới.

(d) `GET /v1/bookings/b-9/tickets` → `200`.

(e) `DELETE /v1/waitlist-entries/w-5` → `204`. Rời hàng chờ thật sự làm vị trí biến mất, nên `DELETE` đúng nghĩa (khác với hủy booking).

</details>

### Bài 2. Chọn status code

Chọn mã và giải thích một câu: (a) xác nhận một hold đã hết hạn; (b) `POST /v1/events/42/holds` với body `{"seats": "A1"}`; (c) cùng endpoint với `{"seats": ["A0"]}`; (d) khách thường gọi `POST /v1/events`; (e) `GET /v1/events/42/seats` thành công; (f) `DELETE /v1/holds/h-123` khi hold đã `CONFIRMED`; (g) `NullPointerException` trong use case; (h) `GET /v1/bookings/b-9` của khách khác.

<details>
<summary>Lời giải</summary>

| | Mã | Lý do |
|---|---|---|
| a | `409` | Xung đột trạng thái; URL `/v1/bookings` không biến mất nên không dùng `410` |
| b | `400` | Sai kiểu: mong một mảng, nhận một chuỗi. Framework phát hiện khi đọc JSON |
| c | `422` | Đúng hình dạng, giá trị sai: `A0` vi phạm luật số ghế 1–99, `SeatCode.parse` ném `InvalidInputException` |
| d | `403` | Đã đăng nhập nhưng không có vai trò người tổ chức (M7) |
| e | `200` | Đọc thành công |
| f | `409` | Hold đã xác nhận thì không nhả được; phải hủy booking |
| g | `500` | Lỗi lập trình. Body chung chung + `traceId`, stack trace chỉ trong log |
| h | `404` | Không lộ sự tồn tại của booking người khác |

</details>

### Bài 3. Viết Problem Details

Viết JSON Problem Details cho: (a) giữ 12 ghế trong khi tối đa 8; (b) xác nhận hold `h-123` đã hết hạn lúc 13:10:00Z; (c) lỗi không lường trước.

<details>
<summary>Lời giải</summary>

```json
{
  "type": "https://tickethub.example/problems/too-many-seats",
  "title": "Quá số ghế cho phép trong một lần giữ",
  "status": 422,
  "detail": "Mỗi lần chỉ giữ tối đa 8 ghế, yêu cầu có 12 ghế",
  "instance": "/v1/events/42/holds",
  "maxSeats": 8,
  "requestedSeats": 12
}
```

Ghi chú cho (a): nếu kiểm tra "tối đa 8" bằng `@Size(max = 8)` ở DTO thì lỗi bị bắt ở tầng web và thành `400`. Nếu luật nằm trong domain (vì nó là luật nghiệp vụ, có thể khác nhau theo sự kiện) thì thành `422`. Hai cách đều có lý; quyết định nằm ở chỗ "8" là **giới hạn kỹ thuật của API** hay **luật bán vé**.

```json
{
  "type": "https://tickethub.example/problems/hold-expired",
  "title": "Lần giữ đã hết hạn",
  "status": 409,
  "detail": "Lần giữ h-123 đã hết hạn lúc 2027-03-01T13:10:00Z",
  "instance": "/v1/bookings",
  "holdId": "h-123",
  "expiredAt": "2027-03-01T13:10:00Z"
}
```

```json
{
  "type": "about:blank",
  "title": "Internal Server Error",
  "status": 500,
  "detail": "Đã có lỗi phía máy chủ. Vui lòng thử lại sau.",
  "instance": "/v1/bookings",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736"
}
```

Với `type` là `about:blank`, RFC 9457 khuyên `title` nên trùng tên chuẩn của status code.

</details>

### Bài 4. Phá vỡ hay không?

(a) Thêm trường `venueName` vào response sự kiện. (b) Đổi `total.amount` từ `"1000000"` thành `1000000`. (c) Thêm giá trị `RESALE` vào `status` của booking. (d) Cho phép `limit` tối đa 200 thay vì 100. (e) Bắt `seats` trong request giữ ghế phải có ít nhất 2 phần tử. (f) Thêm header phản hồi `X-RateLimit-Remaining`.

<details>
<summary>Lời giải</summary>

(a) Không phá vỡ (tolerant reader). (b) **Phá vỡ**: đổi kiểu. (c) **Có thể phá vỡ**: client có `switch` không có nhánh mặc định sẽ lỗi; nên báo trước, và ghi trong quy ước từ đầu là enum có thể thêm giá trị. (d) Không phá vỡ: nới lỏng ràng buộc đầu vào. (e) **Phá vỡ**: siết ràng buộc, request 1 ghế đang hợp lệ thành `400`. (f) Không phá vỡ.

Quy tắc tổng quát: **nới lỏng đầu vào, mở rộng đầu ra** thường an toàn; **siết đầu vào, đổi hoặc bớt đầu ra** thì phá vỡ.

</details>

### Bài 5. Mô phỏng phân trang

Dùng 7 sự kiện ở mục 8.2, trang 3 phần tử. Tính trang 2 theo cả offset và cursor cho hai kịch bản: (a) sau trang 1, thêm E8 ngày 04/3; (b) sau trang 1, xóa E2. Sau đó viết một chương trình Java nhỏ (record `Ev(String id, String date)`, sắp theo `date` rồi `id`) để kiểm chứng.

**Kết quả mong đợi:**

```
Chèn E8: offset p1=[E1, E2, E3] p2=[E3, E4, E5]
Chèn E8: cursor p1=[E1, E2, E3] p2=[E4, E5, E6]
Xóa E2: offset p1=[E1, E2, E3] p2=[E5, E6, E7]
Xóa E2: cursor p1=[E1, E2, E3] p2=[E4, E5, E6]
```

<details>
<summary>Lời giải (chương trình kiểm chứng)</summary>

```java
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class Paging {
  record Ev(String id, String date) {}

  static final Comparator<Ev> ORDER = Comparator.comparing(Ev::date).thenComparing(Ev::id);

  static List<Ev> offset(List<Ev> all, int offset, int limit) {
    var sorted = all.stream().sorted(ORDER).toList();
    return sorted.subList(Math.min(offset, sorted.size()), Math.min(offset + limit, sorted.size()));
  }

  static List<Ev> after(List<Ev> all, Ev cursor, int limit) {
    return all.stream()
        .sorted(ORDER)
        .filter(e -> cursor == null || ORDER.compare(e, cursor) > 0) // "đứng sau con trỏ"
        .limit(limit)
        .toList();
  }

  static String ids(List<Ev> l) {
    return l.stream().map(Ev::id).toList().toString();
  }

  public static void main(String[] args) {
    List<Ev> base =
        List.of(
            new Ev("E1", "03-01"), new Ev("E2", "03-02"), new Ev("E3", "03-05"),
            new Ev("E4", "03-07"), new Ev("E5", "03-10"), new Ev("E6", "03-12"),
            new Ev("E7", "03-15"));

    var all = new ArrayList<>(base);
    var p1 = offset(all, 0, 3);
    var c1 = after(all, null, 3);
    all.add(new Ev("E8", "03-04"));
    System.out.println("Chèn E8: offset p1=" + ids(p1) + " p2=" + ids(offset(all, 3, 3)));
    System.out.println("Chèn E8: cursor p1=" + ids(c1) + " p2=" + ids(after(all, c1.get(2), 3)));

    all = new ArrayList<>(base);
    p1 = offset(all, 0, 3);
    c1 = after(all, null, 3);
    all.removeIf(e -> e.id().equals("E2"));
    System.out.println("Xóa E2: offset p1=" + ids(p1) + " p2=" + ids(offset(all, 3, 3)));
    System.out.println("Xóa E2: cursor p1=" + ids(c1) + " p2=" + ids(after(all, c1.get(2), 3)));
  }
}
```

`filter(... > 0)` chính là mệnh đề `WHERE (starts_at, id) > (?, ?)` trong SQL. Chạy bằng `java Paging.java`. Trên Windows, nếu tiếng Việt hiện sai dấu thì thêm `-Dstdout.encoding=UTF-8`.

</details>

### Bài 6. Dựng API thu nhỏ bằng JDK thuần

Mục tiêu: **tự tay** quyết định status code, header và body, rồi nhìn chúng bằng `curl`. JDK có sẵn một HTTP server nhỏ trong gói `com.sun.net.httpserver`, đủ để thử mà không cần framework. (Không dùng nó cho sản phẩm thật: không có validate, không có thư viện JSON, mặc định xử lý tuần tự trên một thread. Spring Boot ở [G4.03](03-spring-boot.md) làm những việc này thay bạn.)

Sự kiện 42 có 5 ghế `A1`–`A5`. Cài ba handler:

| Endpoint | Hành vi |
|---|---|
| `GET /v1/events/{eventId}/seats` | `200` + mảng `{code, status}`; sự kiện khác 42 thì `404` |
| `POST /v1/events/{eventId}/holds` | Body `{"seats":["A1","A2"]}`. **Tất cả hoặc không.** Thành công `201` + `Location`. Thiếu `seats` hoặc mảng rỗng `400`; mã ghế không có trong sơ đồ `422`; ghế không trống `409`; sự kiện khác 42 thì `404` |
| `DELETE /v1/holds/{holdId}` | Nhả ghế, `204` không body; không có hold thì `404` |

Khung có sẵn (định tuyến, `405`, và tiện ích gửi Problem Details đã viết xong):

```java
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** API thu nhỏ của TicketHub chỉ dùng JDK. Chạy: java RestPractice.java [cổng] */
public class RestPractice {

  // ----- Dữ liệu trong bộ nhớ: sự kiện 42 có 5 ghế A1..A5 -----
  static final Map<String, String> seats = new LinkedHashMap<>(); // mã ghế -> trạng thái
  static final Map<String, List<String>> holds = new LinkedHashMap<>(); // holdId -> ghế
  static int nextHold = 1;

  static {
    for (int i = 1; i <= 5; i++) {
      seats.put("A" + i, "AVAILABLE");
    }
  }

  static final Pattern SEATS_PATH = Pattern.compile("/v1/events/([^/]+)/seats");
  static final Pattern HOLDS_PATH = Pattern.compile("/v1/events/([^/]+)/holds");
  static final Pattern HOLD_PATH = Pattern.compile("/v1/holds/([^/]+)");
  static final Pattern SEATS_FIELD = Pattern.compile("\"seats\"\\s*:\\s*\\[([^\\]]*)\\]");
  static final Pattern SEAT_CODE = Pattern.compile("[A-Z][1-9][0-9]?");

  public static void main(String[] args) throws IOException {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080; // cổng bận thì truyền cổng khác
    HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
    server.createContext("/v1/", RestPractice::route);
    server.start();
    System.out.println("Đang chạy ở http://localhost:" + port + " (Ctrl+C để dừng)");
  }

  static void route(HttpExchange ex) throws IOException {
    String method = ex.getRequestMethod();
    String path = ex.getRequestURI().getPath();
    Matcher m;
    if ((m = SEATS_PATH.matcher(path)).matches()) {
      if (!method.equals("GET")) {
        ex.getResponseHeaders().set("Allow", "GET");
        problem(ex, 405, "method-not-allowed", "Method không được hỗ trợ", method + " " + path);
      } else {
        getSeats(ex, m.group(1));
      }
    } else if ((m = HOLDS_PATH.matcher(path)).matches()) {
      if (!method.equals("POST")) {
        ex.getResponseHeaders().set("Allow", "POST");
        problem(ex, 405, "method-not-allowed", "Method không được hỗ trợ", method + " " + path);
      } else {
        createHold(ex, m.group(1));
      }
    } else if ((m = HOLD_PATH.matcher(path)).matches()) {
      if (!method.equals("DELETE")) {
        ex.getResponseHeaders().set("Allow", "DELETE");
        problem(ex, 405, "method-not-allowed", "Method không được hỗ trợ", method + " " + path);
      } else {
        deleteHold(ex, m.group(1));
      }
    } else {
      problem(ex, 404, "not-found", "Không có tài nguyên này", path);
    }
  }

  // GET /v1/events/{eventId}/seats
  static void getSeats(HttpExchange ex, String eventId) throws IOException {
    problem(ex, 501, "todo", "Chưa làm", "Bài 6"); // TODO
  }

  // POST /v1/events/{eventId}/holds   body: {"seats":["A1","A2"]}
  static synchronized void createHold(HttpExchange ex, String eventId) throws IOException {
    problem(ex, 501, "todo", "Chưa làm", "Bài 6"); // TODO
  }

  // DELETE /v1/holds/{holdId}
  static synchronized void deleteHold(HttpExchange ex, String holdId) throws IOException {
    problem(ex, 501, "todo", "Chưa làm", "Bài 6"); // TODO
  }

  // ----- Tiện ích -----
  static void problem(HttpExchange ex, int status, String slug, String title, String detail)
      throws IOException {
    String json =
        "{\"type\":\"https://tickethub.example/problems/%s\",\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\",\"instance\":\"%s\"}"
            .formatted(slug, title, status, detail, ex.getRequestURI().getPath());
    send(ex, status, "application/problem+json", json);
  }

  static void send(HttpExchange ex, int status, String contentType, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
    ex.sendResponseHeaders(status, bytes.length);
    try (var out = ex.getResponseBody()) {
      out.write(bytes);
    }
  }
}
```

Chạy `java RestPractice.java` (cổng 8080 bị chiếm thì `java RestPractice.java 8081` và đổi `B` bên dưới), rồi ở một cửa sổ Git Bash khác gọi lần lượt. `-i` để `curl` in cả dòng trạng thái và header.

```bash
B=http://localhost:8080
curl -i $B/v1/events/42/seats                                                                        # 1
curl -i -X POST $B/v1/events/42/holds -H "Content-Type: application/json" -d '{"seats":["A1","A2"]}'  # 2
curl -i -X POST $B/v1/events/42/holds -H "Content-Type: application/json" -d '{"seats":["A2","A3"]}'  # 3
curl -i -X POST $B/v1/events/42/holds -H "Content-Type: application/json" -d '{"seats":["Z9"]}'       # 4
curl -i -X POST $B/v1/events/42/holds -H "Content-Type: application/json" -d '{"ghe":["A1"]}'         # 5
curl -i -X POST $B/v1/events/99/holds -H "Content-Type: application/json" -d '{"seats":["A1"]}'       # 6
curl -i -X DELETE $B/v1/holds/h-1                                                                    # 7
curl -i -X DELETE $B/v1/holds/h-1                                                                    # 8
curl -i -X PUT $B/v1/events/42/seats                                                                 # 9
curl $B/v1/events/42/seats                                                                           # 10
```

**Kết quả mong đợi** (đã chạy thật với lời giải, bỏ bớt header `Date` và `Content-length`):

```
#1  HTTP/1.1 200 OK            [{"code":"A1","status":"AVAILABLE"}, ... đủ 5 ghế AVAILABLE]
#2  HTTP/1.1 201 Created       Location: /v1/holds/h-1      {"id":"h-1","seats":["A1","A2"]}
#3  HTTP/1.1 409 Conflict      application/problem+json     "detail":"Ghế A2 không còn trống (trạng thái: HELD)"
#4  HTTP/1.1 422               "type":".../problems/invalid-input", "detail":"Ghế Z9 không có trong sơ đồ"
#5  HTTP/1.1 400 Bad Request   "type":".../problems/malformed-request"
#6  HTTP/1.1 404 Not Found     "type":".../problems/event-not-found"
#7  HTTP/1.1 204 No Content    (không có body)
#8  HTTP/1.1 404 Not Found     "type":".../problems/hold-not-found"
#9  HTTP/1.1 405 Method Not Allowed   Allow: GET
#10 cả 5 ghế lại AVAILABLE
```

Để ý ba điều khi chạy:

- **#3 chứng minh "tất cả hoặc không":** A3 vẫn `AVAILABLE` sau request này, vì A2 không trống nên không ghế nào được giữ. Gọi lại #1 để thấy.
- **#4 có dòng trạng thái `HTTP/1.1 422 ` với phần lý do để trống:** server của JDK không có sẵn tên cho mã 422. Client vẫn hiểu đúng, vì máy chỉ đọc con số (mục 2.3).
- **#8 trả `404` chứ không phải `204`:** bản thu nhỏ này **xóa hẳn** hold khỏi bộ nhớ. Thiết kế thật ở mục 3.4 giữ hold với trạng thái `RELEASED`, nên lần `DELETE` thứ hai trả `204`. Cả hai đều idempotent về trạng thái (ghế đã nhả), chỉ khác response.

<details>
<summary>💡 Gợi ý</summary>

- `getSeats`: duyệt `seats`, ghép mỗi cặp thành `{"code":"A1","status":"AVAILABLE"}`, nối bằng dấu phẩy, bọc trong `[` `]`.
- `createHold`: đọc body bằng `ex.getRequestBody().readAllBytes()`. Dùng `SEATS_FIELD` để lấy phần giữa hai ngoặc vuông, `split(",")`, bỏ dấu `"`. **Kiểm tra tất cả ghế trước, đổi trạng thái sau**: đây là cách làm "tất cả hoặc không" khi không có transaction.
- `deleteHold`: `ex.sendResponseHeaders(204, -1)` gửi phản hồi không body (`-1` nghĩa là không có body), sau đó `ex.close()`.
- Vì sao `createHold` và `deleteHold` có `synchronized`? HttpServer mặc định xử lý tuần tự, nhưng chỉ cần gắn một executor nhiều thread (`server.setExecutor(...)`) là nhiều request chạy song song. "Kiểm tra rồi đổi trạng thái" là chuỗi thao tác check-then-act, cần khóa ([G0.15](../gd0-nen-tang/15-concurrency.md)).

</details>

<details>
<summary>🔑 Lời giải ba handler (chỉ mở sau khi tự làm)</summary>

```java
// GET /v1/events/{eventId}/seats
static void getSeats(HttpExchange ex, String eventId) throws IOException {
  if (!eventId.equals("42")) {
    problem(ex, 404, "event-not-found", "Không tìm thấy sự kiện", "Không có sự kiện " + eventId);
    return;
  }
  List<String> items = new ArrayList<>();
  seats.forEach((code, status) -> items.add("{\"code\":\"%s\",\"status\":\"%s\"}".formatted(code, status)));
  send(ex, 200, "application/json", "[" + String.join(",", items) + "]");
}

// POST /v1/events/{eventId}/holds   body: {"seats":["A1","A2"]}
static synchronized void createHold(HttpExchange ex, String eventId) throws IOException {
  if (!eventId.equals("42")) {
    problem(ex, 404, "event-not-found", "Không tìm thấy sự kiện", "Không có sự kiện " + eventId);
    return;
  }
  String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
  Matcher m = SEATS_FIELD.matcher(body);
  if (!m.find() || m.group(1).isBlank()) {
    problem(ex, 400, "malformed-request", "Yêu cầu sai hình dạng", "Cần trường seats là mảng không rỗng");
    return;
  }
  List<String> wanted = new ArrayList<>();
  for (String raw : m.group(1).split(",")) {
    wanted.add(raw.strip().replace("\"", ""));
  }
  for (String code : wanted) { // kiểm tra hết TRƯỚC khi đổi gì: tất cả hoặc không
    if (!SEAT_CODE.matcher(code).matches() || !seats.containsKey(code)) {
      problem(ex, 422, "invalid-input", "Dữ liệu không hợp lệ", "Ghế " + code + " không có trong sơ đồ");
      return;
    }
    if (!seats.get(code).equals("AVAILABLE")) {
      problem(ex, 409, "seat-not-available", "Ghế không còn trống",
          "Ghế %s không còn trống (trạng thái: %s)".formatted(code, seats.get(code)));
      return;
    }
  }
  wanted.forEach(code -> seats.put(code, "HELD"));
  String id = "h-" + nextHold++;
  holds.put(id, wanted);
  ex.getResponseHeaders().set("Location", "/v1/holds/" + id);
  String seatsJson = String.join(",", wanted.stream().map(s -> "\"" + s + "\"").toList());
  send(ex, 201, "application/json", "{\"id\":\"%s\",\"seats\":[%s]}".formatted(id, seatsJson));
}

// DELETE /v1/holds/{holdId}
static synchronized void deleteHold(HttpExchange ex, String holdId) throws IOException {
  List<String> held = holds.remove(holdId);
  if (held == null) {
    problem(ex, 404, "hold-not-found", "Không tìm thấy lần giữ", "Không có lần giữ " + holdId);
    return;
  }
  held.forEach(code -> seats.put(code, "AVAILABLE"));
  ex.sendResponseHeaders(204, -1); // -1: không có body
  ex.close();
}
```

**Những chỗ bản thu nhỏ này cố ý làm ẩu** (và Spring sẽ làm đúng thay bạn): đọc JSON bằng regex (body `{"seats":["A1"],"x":"]"}` sẽ làm nó hiểu sai); `detail` chứa dấu `"` sẽ sinh JSON hỏng vì không escape; không kiểm tra `Content-Type`; giữ cùng một ghế hai lần trong một request (`["A1","A1"]`) không bị chặn; mọi thứ mất khi tắt chương trình. Hãy thử phá nó bằng vài request "xấu" để thấy vì sao cần thư viện JSON và validate thật.

</details>

**Làm thêm (tùy chọn):** hỗ trợ header `Idempotency-Key` cho `POST .../holds`. Lưu một `Map<String, String>` từ key sang body đã trả; gặp lại key thì trả lại đúng `201` và body cũ. Gửi #2 hai lần với cùng key (`-H "Idempotency-Key: k1"`): lần hai phải nhận `201` với `h-1`, không phải `409`.

---

## 12. Áp dụng vào TicketHub: thiết kế API cho M3

M3 trong [roadmap](../../SWE-Roadmap.md) yêu cầu "REST API; giữ ghế 10 phút bằng Redis TTL; chống bán trùng bằng locking", với sản phẩm bắt buộc là **OpenAPI spec** và **migration**. Bài này lo phần hợp đồng API; OpenAPI ở [G4.02](02-openapi-grpc-graphql.md), Spring ở [G4.03](03-spring-boot.md), database ở G4.04–G4.08.

### 12.1. Các quyết định cần chốt (ghi vào ADR "Quy ước API")

| # | Quyết định | Lựa chọn đề xuất | Phương án đã cân nhắc |
|---|---|---|---|
| 1 | Bố cục URL | Tài nguyên theo aggregate: `/v1/events/{id}/seats`, `/v1/holds/{id}`, `/v1/bookings/{id}` | Lồng hết dưới event (URL dài, client giữ nhiều ID) |
| 2 | Hành động ngoài CRUD | Biến thành tài nguyên: `/cancellation`, `/extensions` | `:cancel` kiểu Google; `PATCH status` (loại: đi vòng luật domain) |
| 3 | Phân biệt `400`/`422`/`409` | Hình dạng / giá trị / trạng thái (mục 5.3) | `400` cho mọi lỗi đầu vào (đơn giản hơn, mất thông tin) |
| 4 | Định dạng lỗi | RFC 9457, `type` dưới `https://tickethub.example/problems/` | JSON lỗi tự chế (loại) |
| 5 | Ánh xạ lỗi | Một chỗ ở tầng web; `DomainException` thành `sealed` để `switch` không cần `default` | Thêm `httpStatus()` vào exception (loại: domain biết HTTP) |
| 6 | Gửi lại an toàn | `Idempotency-Key` bắt buộc cho `POST .../holds` và `POST /v1/bookings`; `holdId` là khóa tự nhiên của booking | Không làm (loại: lỗi `409` oan ở mục 4.3) |
| 7 | Phân trang | Cursor mờ, `limit` mặc định 20, tối đa 100; sơ đồ ghế không phân trang | Offset (loại cho danh sách công khai) |
| 8 | Versioning | `/v1` trong URL từ ngày đầu; tolerant reader ghi trong tài liệu | Header (loại: khó thử, dễ quên) |
| 9 | Thời gian, tiền | ISO-8601 UTC; tiền là `{amount: string, currency}` | Epoch millis (khó đọc khi debug); số thực (loại) |
| 10 | Thêm vào glossary trước khi code | `HoldStatus.RELEASED`, `HoldNotFoundException`, `BookingNotFoundException` | — |

### 12.2. Test case ở mức API (viết trước khi code)

Đây là danh sách **hành vi** cần kiểm chứng. Ở [G4.03](03-spring-boot.md) bạn học cách viết chúng bằng `@WebMvcTest`; ở [G5.04](../gd5-kiem-thu/04-e2e-contract-load.md) bằng contract test.

| # | Given | When | Then |
|---|---|---|---|
| 1 | Sự kiện 42, A1 trống | `POST /v1/events/42/holds {"seats":["A1"]}` | `201`, `Location` khớp `/v1/holds/{id}`, body có `expiresAt` dạng ISO-8601 `Z` |
| 2 | A1 đang `HELD` | Giữ `["A1","A2"]` | `409`, `type` = `.../seat-not-available`, `seat` = `"A1"`, **A2 vẫn trống** |
| 3 | — | Giữ `["Z0"]` | `422`, `type` = `.../invalid-input` |
| 4 | — | Body `{"seats":"A1"}` | `400`, `Content-Type: application/problem+json` |
| 5 | — | `POST /v1/events/99/holds` | `404`, `type` = `.../event-not-found` |
| 6 | Đã giữ thành công với key K | Gửi lại y nguyên với key K | `201` với **cùng** hold id, không `409` |
| 7 | Hold `h-1` còn hạn | `POST /v1/bookings {"holdId":"h-1"}` hai lần | Cả hai trả cùng booking id; database chỉ có 1 booking |
| 8 | Hold đã hết hạn | `POST /v1/bookings` | `409`, `type` = `.../hold-expired` |
| 9 | Booking đã hủy | Hủy lần nữa | `200`, `status` = `CANCELLED`, không lỗi |
| 10 | Use case ném `NullPointerException` | Bất kỳ request | `500`, body không chứa tên class Java hay stack trace |
| 11 | 25 sự kiện | `GET /v1/events?limit=10` ba lần theo `nextCursor` | 10 + 10 + 5, không trùng, trang cuối không có `nextCursor` |
| 12 | — | `GET /v1/events?limit=1000` | `400` (hoặc kẹp về 100: chọn một và ghi trong tài liệu) |

### 12.3. Ghi chú cho PR

```markdown
### Hợp đồng API
- Endpoint mới: POST /v1/events/{eventId}/holds (201 | 400 | 404 | 409 | 422)
- Idempotency: bắt buộc header Idempotency-Key; key lưu 24 giờ.
- Lỗi: Problem Details (RFC 9457); type mới: seat-not-available, invalid-input.
- Tương thích: chỉ thêm, không đổi/xóa trường nào của v1.
- Đã cân nhắc: tạo hold ở /v1/holds với eventId trong body (loại: hold thuộc aggregate Event).
```

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Động từ trong URL: `POST /createEvent` | Lặp lại thông tin method đã nói; mỗi hành động một URL, không nhất quán | Danh từ + method: `POST /v1/events` |
| Luôn trả `200`, lỗi để trong body | Proxy, giám sát, thư viện client đều "mù"; dashboard báo 0% lỗi | Status code đúng nghĩa (mục 5) |
| Trả `500` cho lỗi nghiệp vụ | Báo động giả; client tưởng nên thử lại | `409`/`422` cho lỗi nghiệp vụ; `500` chỉ cho lỗi bất ngờ |
| Cho `PATCH` trường `status` của ghế/booking | Đi vòng luật domain: ghế thành `BOOKED` mà không qua hold | Chỉ đổi trạng thái qua tài nguyên nghiệp vụ (mục 3.3, 3.5) |
| `GET` có tác dụng phụ (`GET /holds/h-1/confirm`) | Trình duyệt, crawler, proxy được phép gọi `GET` thoải mái, kể cả tải trước (prefetch) | `GET` phải an toàn |
| `POST` không có cơ chế gửi lại an toàn | Mất phản hồi → booking trùng hoặc `409` oan | Khóa tự nhiên hoặc `Idempotency-Key` (mục 4.3) |
| Client rẽ nhánh theo `detail` | Đổi câu chữ là client hỏng | Rẽ nhánh theo `type` |
| Lộ stack trace trong lỗi `500` | Đưa cho kẻ tấn công bản đồ hệ thống | Body chung chung + `traceId`; chi tiết trong log |
| Trả thẳng entity domain/JPA | API đổi theo mọi lần refactor; lộ trường nội bộ | DTO riêng (mục 7.1) |
| Tiền là số thực | Sai số làm tròn | `amount` dạng chuỗi + `currency` |
| Không giới hạn `limit` | Một request kéo cả bảng | Mặc định 20, tối đa 100 |
| Phân trang offset cho danh sách thay đổi liên tục | Trùng và sót (mục 8.2) | Cursor |
| Thêm `/v1` sau khi đã công bố | Chính việc thêm là thay đổi phá vỡ | Có `/v1` từ ngày đầu |
| Thêm giá trị enum mà không báo | Client `switch` không có nhánh mặc định sẽ hỏng | Ghi "enum có thể mở rộng" trong quy ước; báo trước |

---

## 14. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> PUT và POST khác nhau thế nào? Khi nào dùng PUT để tạo mới?</summary>

`POST` lên một tập hợp: server quyết định ID và tạo phần tử mới; không idempotent. `PUT` lên một địa chỉ cụ thể: "đặt tài nguyên ở URL này thành đúng nội dung này"; idempotent vì gửi lại cùng nội dung thì kết quả như nhau. Dùng `PUT` để tạo khi **client quyết định ID**, ví dụ `PUT /v1/venues/nha-hat-lon`, hoặc khi ID là UUID do client sinh. Khi đó `PUT` vừa tạo vừa cập nhật, và gửi lại an toàn mà không cần `Idempotency-Key`.

</details>

<details>
<summary><b>Q2.</b> DELETE có idempotent không, khi lần gọi thứ hai trả 404?</summary>

Có. Idempotency nói về **tác động lên trạng thái server**, không nói về response. Sau một hay hai lần `DELETE`, trạng thái như nhau: tài nguyên không còn (hoặc ở trạng thái "đã nhả"). Response khác nhau (`204` rồi `404`) không ảnh hưởng tính chất này. Thiết kế tốt có thể trả `204` cả hai lần để client không phải xử lý `404` khi gửi lại.

</details>

<details>
<summary><b>Q3.</b> Làm sao để POST /payments an toàn khi client gửi lại?</summary>

Client sinh `Idempotency-Key` cho mỗi ý định thanh toán. Server: (1) tìm key; (2) chưa có thì xử lý và lưu `(key, hash body, response)` trong cùng transaction với kết quả; (3) có rồi và đã xong thì trả lại đúng response cũ; (4) có rồi nhưng đang xử lý thì `409` để client thử lại sau; (5) cùng key nhưng body khác thì `422` (dùng sai key). Key có hạn (ví dụ 24 giờ). Nếu nghiệp vụ có khóa tự nhiên (một hold chỉ sinh một booking) thì thêm ràng buộc `UNIQUE` ở database làm lớp bảo vệ cuối. Chi tiết: [G4.12](12-idempotency-retry.md).

</details>

<details>
<summary><b>Q4.</b> Offset hay cursor pagination? Vì sao?</summary>

Offset đơn giản, nhảy trang được, nhưng (1) trùng/sót khi dữ liệu bị chèn hoặc xóa giữa hai lần đọc, (2) chậm dần vì database phải đọc rồi bỏ `offset` dòng. Cursor (keyset) dùng `WHERE (sort_key, id) > (last_sort_key, last_id)` với index, nên ổn định và nhanh đều ở mọi độ sâu, nhưng không nhảy tới trang bất kỳ. Chọn cursor cho API công khai, danh sách lớn, cuộn vô hạn; offset chấp nhận được cho trang quản trị nhỏ cần "trang 5/20".

</details>

<details>
<summary><b>Q5.</b> 401 và 403 khác nhau thế nào? Khi nào trả 404 thay cho 403?</summary>

`401`: chưa xác thực được bạn là ai (thiếu/sai/hết hạn token), server phải kèm header `WWW-Authenticate`. `403`: biết bạn là ai nhưng bạn không có quyền. Trả `404` thay `403` khi chính **sự tồn tại** của tài nguyên là thông tin nhạy cảm, ví dụ booking của khách khác: `403` xác nhận ID đó có thật, giúp kẻ xấu dò ID.

</details>

<details>
<summary><b>Q6.</b> Thế nào là thay đổi phá vỡ API? Cho ví dụ một thay đổi trông vô hại nhưng phá vỡ.</summary>

Thay đổi khiến một client đang chạy đúng, không sửa gì, chạy sai. Ví dụ rõ: đổi tên/xóa trường, đổi kiểu, thêm trường bắt buộc vào request. Ví dụ trông vô hại: **thêm một giá trị enum** (client có `switch` không có nhánh mặc định sẽ ném lỗi), **siết validate** (giới hạn tên từ 200 xuống 100 ký tự làm request cũ bị từ chối), **đổi status code** cho cùng một lỗi (`409` thành `422`), hoặc **đổi thứ tự mặc định** của danh sách mà client ngầm dựa vào.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- REST là tập ràng buộc (tài nguyên có URL, giao diện thống nhất, stateless, cache được), không phải "JSON qua HTTP". Thành phần trung gian chỉ đọc method, status, header, nên mọi thứ chúng cần phải nằm ở đó.
- Tài nguyên lấy từ danh từ của glossary, theo ranh giới aggregate; trạng thái chỉ đổi qua tài nguyên nghiệp vụ, không qua `PATCH status`.
- `GET`/`PUT`/`DELETE` idempotent, `POST` thì không, `PATCH` tùy nội dung. Idempotent nói về trạng thái, không về response. `POST` quan trọng cần khóa tự nhiên hoặc `Idempotency-Key`.
- `400` hình dạng, `422` giá trị, `409` trạng thái, `404` tài nguyên trong URL, `500` chỉ cho lỗi bất ngờ và không lộ gì.
- Lỗi theo RFC 9457: client rẽ nhánh theo `type`, đọc dữ liệu từ trường mở rộng, không parse `detail`. Ánh xạ exception ở một chỗ; `sealed` để trình biên dịch bắt quên.
- Phân trang cursor cho danh sách thay đổi; `/v1` từ ngày đầu; nới đầu vào và mở rộng đầu ra thì an toàn.

### 15.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Hai method idempotent nhưng không an toàn? | `PUT`, `DELETE` |
| `201` phải kèm header gì? | `Location` |
| `405` phải kèm header gì? | `Allow` |
| Media type của Problem Details? | `application/problem+json` |
| Trường nào của Problem Details để máy rẽ nhánh? | `type` |
| RFC nào thay RFC 7807? | RFC 9457 |
| Hold hết hạn khi xác nhận: mã nào, vì sao không phải 410? | `409`; URL đích `/v1/bookings` không biến mất, vấn đề là trạng thái |
| Vì sao con trỏ phân trang cần cả `id`? | Để thứ tự duy nhất khi trùng khóa sắp xếp |
| `If-Match` sai phiên bản trả mã gì? | `412` |
| Gửi lại `POST .../holds` không có key thì bị gì? | `409` oan: chính khách đang giữ ghế đó |

### 15.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn không học lập trình: **"Vì sao app bán vé có thể bấm 'xác nhận' hai lần mà vẫn chỉ bị trừ tiền một lần?"** Nếu bạn nói được ý "mất phản hồi thì không biết thành công chưa" và "mỗi ý định có một mã riêng", bạn đã hiểu phần cốt lõi.

### 15.4. Luyện thêm

- Đọc mục "Errors" và "Idempotent requests" trong tài liệu API của Stripe (docs.stripe.com/api), rồi so với quy ước TicketHub ở 12.1: họ chọn gì khác, vì sao.
- Lấy một API công khai bạn hay dùng (GitHub REST API chẳng hạn), liệt kê 5 endpoint và chấm theo bảng ở mục 13: chỗ nào họ làm khác bài này, và họ có lý do gì?

## Đọc thêm

- RFC 9110 *HTTP Semantics*: mục 9 (method, safe, idempotent) và mục 15 (status code). Đây là nguồn gốc của mọi bảng trong bài.
- RFC 9457 *Problem Details for HTTP APIs*.
- Roy Fielding, *Architectural Styles and the Design of Network-based Software Architectures* (2000), chương 5 "Representational State Transfer (REST)".
- Martin Fowler, "Richardson Maturity Model" (martinfowler.com, 2010).
- Google API Improvement Proposals (aip.dev): AIP-121 (resource-oriented design), AIP-136 (custom methods), AIP-158 (pagination), AIP-180 (backwards compatibility).
- Microsoft REST API Guidelines (github.com/microsoft/api-guidelines).
- JJ Geewax, *API Design Patterns* (Manning, 2021).
- IETF draft `draft-ietf-httpapi-idempotency-key-header`; RFC 8594 (header `Sunset`), RFC 9745 (header `Deprecation`), RFC 8288 (header `Link`).
