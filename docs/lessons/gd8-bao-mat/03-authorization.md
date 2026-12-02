# G8.03 — Phân quyền: RBAC, ABAC

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M7) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2 giờ · Áp dụng M7: 1–2 buổi (ma trận phân quyền + test) |
| **Cần biết trước** | [G8.01 OWASP](01-owasp.md) (A01) · [G8.02 Xác thực](02-authentication.md) · [G3.07 Kiến trúc phân tầng](../gd3-thiet-ke/07-kien-truc-phan-tang.md) · [G3.09 DDD](../gd3-thiet-ke/09-ddd.md) · bài lab Express (permission map, IDOR trả 404, mass assignment) |
| **Dùng cho** | **M7**: RBAC cho `CUSTOMER`/`ORGANIZER`/`ADMIN`, kiểm tra theo đối tượng trong use case, ma trận test phân quyền |
| **Roadmap** | GĐ8 — "Authorization: RBAC, ABAC" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Mô tả một quyết định phân quyền bằng bốn thành phần **chủ thể, hành động, tài nguyên, ngữ cảnh**, và phân biệt **nơi thi hành** (PEP) với **nơi quyết định** (PDP).
2. **So sánh RBAC, ABAC, ReBAC** bằng cùng một bài toán TicketHub, và chọn được mô hình hợp cho từng luật.
3. Viết **kiểm tra theo đối tượng** (object-level) đúng cách: khách chỉ xem được booking của mình, kể cả ở endpoint dạng danh sách, và giải thích khi nào trả 403, khi nào trả 404.
4. Đặt mỗi kiểm tra vào **đúng tầng** của kiến trúc phân tầng TicketHub, và phân biệt **luật phân quyền** với **luật nghiệp vụ**.
5. Dùng **Spring Security method security** (`@PreAuthorize`, `@PostAuthorize`) và biết các bẫy của nó (self-invocation, tác dụng phụ, lọc sau khi tải).
6. Viết **ma trận test phân quyền** cho mọi endpoint, dùng nó làm đặc tả.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Từ vựng: ai, làm gì, với cái gì, khi nào ──► 3. Mặc định từ chối
                                                                       │
       ┌───────────────────────────────────────────────────────────────┘
       ▼
 4. RBAC ──► 5. Kiểm tra theo đối tượng (BOLA) ──► 6. ABAC ──► 7. ReBAC
                                                                   │
       ┌───────────────────────────────────────────────────────────┘
       ▼
 8. So sánh ba mô hình ──► 9. Kiểm tra đặt ở tầng nào ──► 10. Spring method security
                                                                   │
 16. Ôn tập ◄── 15. Phỏng vấn ◄── 14. Sai lầm ◄── 13. Áp dụng M7 ◄── 12. Luyện tập ◄── 11. Test
```

---

## 1. Bài toán: đã biết bạn là ai, giờ bạn được làm gì?

### 1.1. Tình huống

Sau [G8.02](02-authentication.md), mọi request tới TicketHub API mang một access token đã được xác minh. API biết chắc: **đây là khách u77, có role `CUSTOMER`**.

Giờ u77 gửi:

```
POST /bookings/B-124/cancel
Authorization: Bearer <token hợp lệ của u77>
```

B-124 là booking của u78. Câu hỏi không còn là "bạn là ai" mà là "**bạn có được hủy cái này không**". Không ai trả lời câu đó hộ bạn: token hợp lệ, role đúng, endpoint tồn tại. Đây là A01 Broken Access Control, rủi ro số 1 của OWASP ([G8.01](01-owasp.md)).

### 1.2. Thử ba cách "ngây thơ"

**Cách A: ẩn nút trên giao diện.**

Trang "Vé của tôi" chỉ hiện nút Hủy cho booking của u77. Nhưng API không biết giao diện là gì. u77 mở DevTools, chép request, đổi `B-123` thành `B-124`. Giao diện là **gợi ý cho người dùng tốt**, không phải **rào chắn cho người dùng xấu**.

**Cách B: chỉ kiểm tra role.**

```java
@PreAuthorize("hasRole('CUSTOMER')")
@PostMapping("/bookings/{id}/cancel")
void cancel(@PathVariable String id) { ... }
```

u77 có role `CUSTOMER`, nên qua. Role trả lời "**loại** người này được hủy booking không?", không trả lời "người này được hủy **booking này** không?". Đây chính là IDOR/BOLA bạn đã khai thác trong lab.

**Cách C: so với `customerId` client gửi lên.**

```java
@PostMapping("/bookings/{id}/cancel")
void cancel(@PathVariable String id, @RequestBody CancelRequest req) {
  Booking b = repo.findById(id).orElseThrow();
  if (b.customerId().equals(req.customerId())) { b.cancel(); }   // req.customerId() do client tự khai
}
```

u77 gửi `{"customerId":"u78"}`. Kiểm tra khớp. Đây là "tự viết tên mình lên vé" ở [G8.02](02-authentication.md) mục 1.2, chỉ chuyển từ header sang body.

### 1.3. Ý tưởng then chốt

Một quyết định phân quyền đúng cần **ba nguồn dữ liệu đáng tin**:

1. **Ai** đang gọi: chỉ lấy từ token đã xác minh.
2. **Cái gì** đang bị tác động: lấy từ **DB**, không phải từ request (request chỉ cho biết **ID**).
3. **Luật**: viết ở server, ở một chỗ có thể đọc và test.

Và nó phải chạy **ở mọi đường vào** dẫn tới hành động đó. Cả bài này là về cách tổ chức ba thứ đó cho rõ ràng.

---

## 2. Từ vựng: ai, làm gì, với cái gì, khi nào

### 2.1. Bốn thành phần của một quyết định

| Thành phần | Tiếng Anh | Ví dụ |
|---|---|---|
| Chủ thể | Subject / principal | u77, role `CUSTOMER`, đã bật MFA |
| Hành động | Action | `cancel` |
| Tài nguyên | Resource | Booking B-124, của u78, trạng thái `CONFIRMED`, thuộc sự kiện Rock Night |
| Ngữ cảnh | Context / environment | Lúc 20:15 ngày 26/02/2027, còn 3 ngày tới giờ diễn, từ IP Việt Nam |

Mọi mô hình phân quyền (RBAC, ABAC, ReBAC) chỉ khác nhau ở chỗ **dùng thành phần nào** và **diễn đạt luật thế nào**.

### 2.2. PEP và PDP: bảo vệ và phòng nhân sự

Ví dụ đời thường: bạn tới cửa phòng server của công ty. **Bảo vệ ở cửa** không tự quyết ai được vào. Anh ta gọi điện cho **phòng nhân sự**, đọc tên bạn và tên phòng; nhân sự tra danh sách rồi trả lời "cho" hoặc "không". Bảo vệ làm theo.

| Vai | Tên chuẩn | Trong TicketHub |
|---|---|---|
| Bảo vệ ở cửa: chặn hoặc cho qua | **PEP** (Policy Enforcement Point, điểm thi hành) | Filter Spring Security, đầu mỗi use case |
| Phòng nhân sự: quyết định theo luật | **PDP** (Policy Decision Point, điểm quyết định) | Một class `BookingPolicy`, hoặc một hệ thống ngoài như OPA, OpenFGA |
| Danh sách, hồ sơ nhân viên | **PIP** (Policy Information Point, nguồn thông tin) | DB booking, thông tin sự kiện |

Tách PEP khỏi PDP có lợi gì? Luật nằm ở **một chỗ** (PDP), đọc được, test riêng được. Nhiều PEP (REST, CLI admin, message consumer) cùng hỏi một PDP, nên luật không bị chép lại và lệch nhau.

---

## 3. Mặc định từ chối (deny by default)

### 3.1. Vì sao

Hai cách viết luật cho một tòa nhà:

- **Danh sách đen**: "Mọi người vào được mọi phòng, **trừ** phòng server và phòng kế toán." Phòng mới xây xong là mở toang tới khi có người nhớ thêm vào danh sách.
- **Danh sách trắng**: "Không ai vào được phòng nào, **trừ** những người có tên trong danh sách của phòng đó." Phòng mới xây xong là đóng.

Trong code, "phòng mới" là **endpoint mới**. Ai đó thêm `GET /admin/export` vào tuần sau và quên cấu hình quyền. Với danh sách đen, endpoint đó mở cho cả Internet. Với danh sách trắng, nó trả 401/403 cho tới khi có luật.

### 3.2. Cấu hình

```java
// Trích đoạn Spring Security 6 (minh họa, chưa chạy trong repo này)
http.authorizeHttpRequests(a -> a
    .requestMatchers(HttpMethod.GET, "/events", "/events/*").permitAll()   // công khai: xem sự kiện
    .requestMatchers("/actuator/health").permitAll()
    .requestMatchers("/admin/**").hasRole("ADMIN")
    .anyRequest().authenticated());       // mọi thứ còn lại: ít nhất phải đăng nhập
```

Thứ tự quan trọng: Spring xét **từ trên xuống**, luật khớp đầu tiên thắng. `anyRequest()` phải đứng cuối. Một số đội đi xa hơn: `anyRequest().denyAll()`, buộc mọi endpoint phải có luật tường minh.

`authenticated()` ở cuối mới chặn được "người lạ". Nó **chưa** chặn được u77 xem booking của u78. Phần đó là mục 5.

### 3.3. Mặc định từ chối trong code

Nguyên tắc này áp dụng cả trong code của bạn:

```java
// ❌ Mặc định cho phép: thêm role mới (STAFF) là STAFF làm được mọi thứ
boolean canCancel(Caller c) {
  if (c.hasRole(Role.ORGANIZER)) {
    return false;
  }
  return true;
}

// ✅ Mặc định từ chối: liệt kê ai ĐƯỢC
boolean canCancel(Caller c) {
  return c.hasRole(Role.CUSTOMER) || c.hasRole(Role.ADMIN);
}
```

Và với `switch` trên enum, đừng dùng `default -> true`. Để trình biên dịch buộc bạn xử lý từng giá trị, hoặc `default -> false`.

---

## 4. RBAC: phân quyền theo vai trò

### 4.1. Ý tưởng

Ví dụ đời thường: **sơ đồ tổ chức công ty**. Bạn không cấp quyền cho từng nhân viên một. Bạn định nghĩa "Kế toán được xem sổ lương", "Kỹ sư được vào phòng server", rồi gán người vào **vị trí**. Nhân viên mới vào chỉ cần gán vị trí; nhân viên chuyển phòng chỉ cần đổi vị trí.

**RBAC** (Role-Based Access Control): người dùng → **vai trò** → **quyền** (permission).

```
u77 ───► CUSTOMER  ───► EVENT_READ, BOOKING_READ_OWN, BOOKING_CANCEL_OWN
o1  ───► ORGANIZER ───► EVENT_READ, EVENT_CREATE
a1  ───► ADMIN     ───► (mọi quyền)
```

Trong lab bạn đã làm "permission map". Điểm quan trọng: **code kiểm tra quyền, không kiểm tra role**.

```java
// ❌ Kiểm tra role rải rác: thêm role SUPPORT thì phải sửa 40 chỗ
if (caller.hasRole(ADMIN) || caller.hasRole(CUSTOMER)) { ... }

// ✅ Kiểm tra quyền: thêm SUPPORT chỉ sửa bảng role → quyền
if (caller.can(Permission.BOOKING_CANCEL_OWN)) { ... }
```

### 4.2. Bảng role → quyền của TicketHub

Đoạn sau là một phần của chương trình đã chạy thử với JDK 21 (bản đầy đủ ở Bài 2, mục 12):

```java
enum Role { CUSTOMER, ORGANIZER, ADMIN }

enum Permission {
  EVENT_READ, EVENT_CREATE,
  BOOKING_READ_OWN, BOOKING_CANCEL_OWN,
  BOOKING_READ_ANY, BOOKING_CANCEL_ANY
}

/** Bảng vai trò → quyền: một chỗ duy nhất để đọc "ai được làm gì". */
static final Map<Role, Set<Permission>> PERMISSIONS = Map.of(
    Role.CUSTOMER, EnumSet.of(Permission.EVENT_READ, Permission.BOOKING_READ_OWN, Permission.BOOKING_CANCEL_OWN),
    Role.ORGANIZER, EnumSet.of(Permission.EVENT_READ, Permission.EVENT_CREATE),
    Role.ADMIN, EnumSet.allOf(Permission.class));

/** Người đang gọi, dựng từ token đã xác minh, KHÔNG từ body request. */
record Caller(CustomerId id, Set<Role> roles) {
  boolean can(Permission p) {
    return roles.stream().anyMatch(r -> PERMISSIONS.getOrDefault(r, Set.of()).contains(p));
  }
}
```

Để ý cặp `_OWN` / `_ANY`. RBAC chỉ nói được "khách **được phép hủy booking của mình**". Nó **không tự kiểm tra** "booking này có phải của mình không". Phần đó vẫn phải làm ở mục 5.

### 4.3. Giới hạn của RBAC: bùng nổ vai trò

Yêu cầu mới: organizer chỉ được sửa **sự kiện của mình**. Thử nhét vào RBAC:

```
ORGANIZER_ROCK_NIGHT, ORGANIZER_JAZZ_DAY, ORGANIZER_EVENT_42, ...
```

Mỗi sự kiện một role. 10.000 sự kiện là 10.000 role. Thêm luật "chỉ được sửa trước khi mở bán" thì nhân đôi. Đây là **bùng nổ vai trò** (role explosion): dấu hiệu bạn đang dùng RBAC cho thứ nó không diễn tả được. Luật dạng "**của mình**", "**khi**", "**nếu**" cần mô hình khác (mục 5–7).

| RBAC tốt cho | RBAC kém cho |
|---|---|
| Quyền thô theo chức năng: ai được vào trang admin, ai được tạo sự kiện | Quyền theo từng đối tượng: booking **này**, sự kiện **này** |
| Kiểm toán: "liệt kê mọi người có quyền X" | Luật có điều kiện thời gian, trạng thái |
| Ít vai trò, ổn định | Quan hệ thay đổi liên tục (thành viên đội tổ chức) |

---

## 5. Kiểm tra theo đối tượng: khách chỉ thấy booking của mình

### 5.1. Đây là chỗ lỗi thật nằm

OWASP API Security Top 10 (2023) xếp **API1: Broken Object Level Authorization** (BOLA) ở vị trí số 1. BOLA là tên mới của IDOR. Vai trò đúng, endpoint đúng, chỉ có **đối tượng** là của người khác.

### 5.2. Cách làm, từng bước

```java
// Use case ở tầng application (đã chạy thử trong chương trình ở Bài 2)
Booking handle(Caller caller, BookingId id) {
  if (caller.can(Permission.BOOKING_READ_ANY)) {                 // admin: xem mọi booking
    return Optional.ofNullable(store.get(id))
        .orElseThrow(() -> new BookingNotFoundException(id));
  }
  if (!caller.can(Permission.BOOKING_READ_OWN)) {
    throw new AccessDeniedException("thiếu quyền BOOKING_READ_OWN");   // → 403
  }
  return Optional.ofNullable(store.get(id))
      .filter(b -> b.customer().equals(caller.id()))             // KIỂM TRA ĐỐI TƯỢNG
      .orElseThrow(() -> new BookingNotFoundException(id));      // → 404 cho cả "không có" lẫn "không phải của bạn"
}
```

Chạy với dữ liệu B-123 (của u77), B-124 (của u78), kết quả thật:

| Người gọi | Booking | Kết quả | Vì sao |
|---|---|---|---|
| u77 (CUSTOMER) | B-123 | **200** | Có quyền `_OWN`, là chủ |
| u77 (CUSTOMER) | B-124 | **404** | Có quyền `_OWN`, nhưng không phải chủ |
| u77 (CUSTOMER) | B-999 | **404** | Không tồn tại |
| o1 (ORGANIZER) | B-123 | **403** | Không có quyền đọc booking nào |
| a1 (ADMIN) | B-124 | **200** | Có quyền `_ANY` |

### 5.3. 403 hay 404?

Hai dòng "u77 xem B-124" và "u77 xem B-999" trả **cùng** 404. Đây là chủ đích: nếu B-124 trả 403 còn B-999 trả 404, kẻ tấn công biết được **booking nào tồn tại** (và qua đó, ví dụ, ước lượng được số vé đã bán). Bạn đã làm điều này trong lab.

Nhưng không phải lúc nào cũng 404. Quy tắc:

| Tình huống | Trả | Lý do |
|---|---|---|
| Có quyền loại hành động, nhưng đối tượng không phải của bạn | **404** | Không xác nhận đối tượng tồn tại |
| Không có quyền **loại** hành động này (organizer gọi `GET /bookings/{id}`) | **403** | Sự tồn tại của **endpoint** không phải bí mật; 403 giúp client hiểu lỗi |
| Đối tượng **công khai** (sự kiện đã công bố) nhưng không được sửa | **403** | Ai cũng biết sự kiện đó tồn tại, giấu cũng vô ích |

### 5.4. Endpoint dạng danh sách

`GET /bookings` cũng phải lọc theo người gọi, và lọc **trong truy vấn**, không phải tải hết rồi lọc:

```java
// ❌ Nhận customerId từ query: ai cũng liệt kê được của người khác
GET /bookings?customerId=u78

// ❌ Tải hết rồi lọc trong Java: chậm, và phân trang sai (trang 1 có thể rỗng)
bookings.findAll().stream().filter(b -> b.customer().equals(caller.id()))...

// ✅ Lọc trong truy vấn, tham số lấy từ người gọi
bookings.findByCustomer(caller.id(), page);
// SQL: SELECT ... FROM bookings WHERE customer_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?
```

Cẩn thận cả với **số đếm**: `{"total": 48213, "items": [...]}` trên endpoint của khách lộ ra tổng số booking của cả hệ thống nếu `total` đếm sai bảng.

### 5.5. Mức thuộc tính: ai được sửa trường nào (mass assignment)

OWASP API Security xếp riêng **API3: Broken Object Property Level Authorization**: được phép với **đối tượng**, nhưng không phải với **mọi trường** của nó. Bạn đã khai thác mass assignment trong lab:

```
PATCH /bookings/B-123
{"note": "Ngồi gần lối đi", "status": "CONFIRMED", "total": {"amount": 0}}
```

Nếu body được bind thẳng vào entity, u77 vừa tự đổi giá vé về 0. Chặn bằng **DTO đầu vào chỉ có các trường được phép sửa**:

```java
/** Khách chỉ được sửa ghi chú. Không có status, không có total: không thể gửi lên. */
record UpdateBookingNoteRequest(String note) {}
```

Chiều ngược lại cũng vậy: **DTO đầu ra** chỉ chứa trường người gọi được xem. Organizer xem danh sách người mua của sự kiện mình có thể thấy tên và số ghế, nhưng không thấy email, số điện thoại.

### 5.6. Phòng thủ nhiều lớp ở tầng dữ liệu (nâng cao)

Kiểm tra trong use case là lớp chính. Có thể thêm một lớp ở DB: **Row-Level Security** của PostgreSQL buộc mọi truy vấn trên bảng tự lọc theo một biến phiên.

```sql
ALTER TABLE bookings ENABLE ROW LEVEL SECURITY;
CREATE POLICY own_bookings ON bookings
  USING (customer_id = current_setting('app.customer_id'));
-- Ứng dụng đặt biến trong mỗi transaction: SET LOCAL app.customer_id = 'u77';
```

Lợi: một truy vấn quên `WHERE customer_id = ?` vẫn không lộ dữ liệu. Giá: phức tạp hơn với connection pool (phải đặt biến trong mỗi transaction), admin và job nền cần đường đi riêng, khó gỡ lỗi. **Ở M7 chưa cần**; biết để cân nhắc khi dữ liệu nhạy cảm hơn.

> ✅ **Tự kiểm tra 5:** Booking ID là UUID ngẫu nhiên, không đoán được. Có cần kiểm tra đối tượng nữa không?
> <details><summary>Đáp án</summary>Có. UUID chỉ làm việc <b>đoán</b> khó hơn, không làm việc <b>biết</b> khó hơn. ID lộ qua email xác nhận bị chuyển tiếp, ảnh chụp màn hình, log, lịch sử trình duyệt máy dùng chung, link chia sẻ. ID là tên, không phải chìa khóa.</details>

---

## 6. ABAC: phân quyền theo thuộc tính

### 6.1. Ý tưởng

**ABAC** (Attribute-Based Access Control): quyết định dựa trên **thuộc tính** của cả bốn thành phần ở mục 2.1, kết hợp bằng biểu thức logic.

Ví dụ đời thường: **thẻ ra vào tòa nhà có điều kiện**. "Nhân viên phòng IT (thuộc tính người) được vào phòng server (thuộc tính tài nguyên) trong giờ hành chính (ngữ cảnh), trừ khi phòng đang bảo trì (trạng thái tài nguyên)."

Luật hủy vé của TicketHub viết theo ABAC:

```
CHO PHÉP  action = cancel  trên  booking
NẾU   caller.id == booking.customerId                 ← thuộc tính chủ thể + tài nguyên
  VÀ  booking.status == CONFIRMED                     ← thuộc tính tài nguyên
  VÀ  event.startsAt − now > 48 giờ                   ← tài nguyên + ngữ cảnh
HOẶC  caller.roles chứa ADMIN
```

### 6.2. Luật phân quyền hay luật nghiệp vụ?

Nhìn kỹ luật trên. Ba điều kiện có bản chất khác nhau:

| Điều kiện | Câu hỏi | Bản chất | Nơi đặt |
|---|---|---|---|
| `caller.id == booking.customerId` | **Ai** được làm? | Phân quyền | Tầng application (use case) |
| `booking.status == CONFIRMED` | Đối tượng có ở trạng thái làm được không? | Bất biến nghiệp vụ | Domain (`Booking.cancel()`) |
| `startsAt − now > 48h` | Chính sách hủy cho phép không? | Luật nghiệp vụ | Domain |

Phép thử: **"Nếu admin làm việc này thì luật còn áp dụng không?"**

- Admin hủy booking của người khác: được. Vậy "chủ booking" là luật **phân quyền**.
- Admin hủy booking đã `CANCELLED`: vẫn vô nghĩa. Vậy "trạng thái" là **bất biến domain**.
- Admin hủy trong vòng 48 giờ: tùy sản phẩm. Nếu admin được ngoại lệ (xử lý khiếu nại), thì luật 48 giờ có một phần là chính sách; mô hình hóa thành tham số `CancellationPolicy` truyền vào domain.

Vì sao phải phân biệt? Vì chúng **thất bại khác nhau**: luật phân quyền vi phạm thì trả 403/404 và log như sự kiện bảo mật; luật nghiệp vụ vi phạm thì trả 409/422 với thông báo cho người dùng ("Đã quá hạn hủy vé"). Trộn chúng là log bảo mật đầy nhiễu, và thông báo cho người dùng lộ thông tin ("Bạn không phải chủ booking này" xác nhận booking tồn tại).

Luật 48 giờ trong domain (đã chạy thử trong chương trình ở Bài 2):

```java
/** Luật nghiệp vụ: chỉ hủy được khi còn hơn 48 giờ trước giờ diễn. Thuộc domain. */
static boolean cancellable(Booking b, Instant now) {
  return b.status() == BookingStatus.CONFIRMED
      && Duration.between(now, b.eventStartsAt()).compareTo(Duration.ofHours(48)) > 0;
}
```

Với Rock Night lúc `2027-03-01T13:00:00Z`: hủy lúc trước 49 giờ → `true`; hủy lúc trước **đúng** 48 giờ → `false` (vì so sánh `> 0`). Biên này cũng phải có test riêng, giống biên hết hạn ở [G0.09](../gd0-nen-tang/09-heap.md).

### 6.3. ABAC có giá gì?

| Ưu | Nhược |
|---|---|
| Diễn tả được luật phức tạp mà không bùng nổ vai trò | **Khó kiểm toán**: "ai có thể hủy B-124 ngay lúc này?" phải đánh giá luật với dữ liệu, không tra bảng được |
| Thêm điều kiện không cần đổi cấu trúc | Luật rải rác thì khó đọc; cần một chỗ tập trung |
| Hợp với ngữ cảnh (thời gian, IP, MFA) | Cần dữ liệu thuộc tính đáng tin và kịp thời |

Khi luật nhiều và đổi thường xuyên, các đội dùng **policy engine** (công cụ đánh giá luật) tách khỏi code: **OPA** (Open Policy Agent, ngôn ngữ Rego) hoặc **Cedar** (của AWS). Luật thành dữ liệu có version, review và test riêng. Ở M7 với chừng chục luật, một class Java `BookingPolicy` là đủ và dễ test hơn.

---

## 7. ReBAC: phân quyền theo quan hệ

### 7.1. Bài toán ABAC làm vụng

Yêu cầu M7 mở rộng: một **công ty tổ chức** (Rock Co.) có nhiều thành viên. Mọi thành viên của Rock Co. được xem báo cáo doanh thu của mọi sự kiện Rock Co. tổ chức. Nhân viên soát vé (`STAFF`) chỉ được check-in vé của sự kiện **được phân công**.

Viết bằng ABAC:

```
CHO PHÉP xem báo cáo của event
NẾU  tồn tại org: event.ownerOrg == org  VÀ  caller ∈ org.members
```

Viết được, nhưng mỗi lần kiểm tra phải **đi theo chuỗi quan hệ** (event → org → members). Thêm "công ty mẹ thấy được báo cáo của công ty con" là chuỗi dài thêm một bậc.

### 7.2. Ý tưởng

**ReBAC** (Relationship-Based Access Control): lưu **quan hệ** giữa các đối tượng dưới dạng bộ ba, và quyền được **suy ra** bằng cách đi theo quan hệ. Ý tưởng được biết đến rộng rãi qua bài báo **Google Zanzibar** (2019), hệ thống phân quyền của Google Drive, YouTube...

Ví dụ đời thường: **chia sẻ thư mục trên Google Drive**. Bạn được xem file vì bạn là thành viên của nhóm được chia sẻ thư mục chứa file đó. Không ai gán quyền cho bạn trên **file**; quyền chảy theo quan hệ.

Quan hệ dạng bộ ba `đối tượng#quan hệ@chủ thể`:

```
organization:rock-co#member@user:o1
organization:rock-co#member@user:o2
event:rock-night#owner@organization:rock-co
event:rock-night#staff@user:s9
```

Mô hình (cú pháp DSL của **OpenFGA**, một triển khai mã nguồn mở theo ý tưởng Zanzibar; chỉ để minh họa):

```
model
  schema 1.1

type user

type organization
  relations
    define member: [user]

type event
  relations
    define owner: [organization]
    define organizer: member from owner
    define staff: [user]
    define can_view_sales: organizer
    define can_check_in: staff or organizer
```

Câu hỏi "o2 có xem được báo cáo Rock Night không?" được trả lời bằng cách đi theo đồ thị:

```
event:rock-night ──owner──► organization:rock-co ──member──► user:o2   ✓
→ o2 là organizer của rock-night → can_view_sales = true
```

Đây là **duyệt đồ thị** ([G0.11](../gd0-nen-tang/11-graph.md)): quyền là "có đường đi từ tài nguyên tới chủ thể theo các cạnh hợp lệ không".

### 7.3. Giá phải trả

| Ưu | Nhược |
|---|---|
| Quan hệ lồng nhau, chia sẻ, nhóm, kế thừa diễn tả tự nhiên | Thêm một hệ thống (OpenFGA, SpiceDB...) phải vận hành |
| Trả lời được cả hai chiều: "o2 làm được gì?" và "ai làm được việc X trên đối tượng Y?" | Quan hệ phải **đồng bộ** với dữ liệu chính (thêm thành viên ở DB thì phải ghi tuple) |
| Mở rộng tốt khi số đối tượng rất lớn | Một lời gọi mạng cho mỗi lần kiểm tra; cần cache, và khi đó có độ trễ cập nhật |

> 💬 **Nói thật:** ở M7, TicketHub chưa cần ReBAC. Một bảng `organization_members(org_id, user_id)` và `staff_assignments(event_id, user_id)` cùng một câu truy vấn trong use case là đủ, và dễ hiểu hơn. Bạn học ReBAC để **nhận ra** khi nào luật quan hệ bắt đầu chồng chất, và để trả lời câu phỏng vấn "Google Drive phân quyền thế nào?".

---

## 8. Ba mô hình, đặt cạnh nhau

| | RBAC | ABAC | ReBAC |
|---|---|---|---|
| Quyết định dựa trên | Vai trò của người | Thuộc tính của người, tài nguyên, ngữ cảnh | Quan hệ giữa các đối tượng |
| Ví dụ TicketHub | `ORGANIZER` được tạo sự kiện | Hủy được nếu là chủ, `CONFIRMED`, còn > 48 giờ | Thành viên công ty tổ chức xem được doanh thu sự kiện của công ty |
| Ví dụ đời thường | Sơ đồ tổ chức | Thẻ ra vào có điều kiện giờ giấc | Chia sẻ thư mục Google Drive |
| Kiểm toán "ai làm được X?" | **Dễ** (tra bảng) | Khó (phải đánh giá luật) | Được (duyệt ngược đồ thị) |
| Luật "của mình" | Không | Có | Có |
| Độ phức tạp vận hành | Thấp | Trung bình | Cao (thường cần hệ thống riêng) |

**Trong thực tế, các mô hình kết hợp**, không loại trừ nhau. TicketHub M7:

```
Lớp 1 (thô, ở filter/URL):   RBAC     — phải là ORGANIZER mới gọi được /organizer/**
Lớp 2 (đối tượng, use case): ABAC nhẹ — booking.customer == caller; event.organizer == caller
Lớp 3 (nghiệp vụ, domain):   bất biến — CONFIRMED, còn > 48 giờ
```

---

## 9. Kiểm tra đặt ở tầng nào?

### 9.1. Kiến trúc TicketHub

Theo [class diagram M0](../../architecture/class-diagram-m0.md) (mục 4) và các `package-info.java`, TicketHub có bốn tầng. Tới M7, tầng `cli` có thêm "anh em" là REST controller (adapter đầu vào), và `infrastructure` có repository thật:

```
                ┌───────────────────────────────────────────────┐
 Đường vào ───► │ Adapter đầu vào: REST controller, CLI, consumer│  ← PEP thô: đã xác thực? role?
                │ (Spring Security filter đứng TRƯỚC tầng này)  │     Jwt → Caller
                └───────────────────────┬───────────────────────┘
                                        ▼
                ┌───────────────────────────────────────────────┐
                │ application: HoldSeats, ConfirmBooking,        │  ← PEP + PDP chính:
                │              CancelBooking, ViewBooking...     │     người này, đối tượng này?
                └───────────────────────┬───────────────────────┘
                                        ▼
                ┌───────────────────────────────────────────────┐
                │ domain: Event, Booking, Hold, Seat...          │  ← bất biến nghiệp vụ
                │ (không biết user, role, Spring)                │     (trạng thái, 48 giờ)
                └───────────────────────────────────────────────┘
                ┌───────────────────────────────────────────────┐
                │ infrastructure: repository, Keycloak adapter   │  ← lọc truy vấn theo người gọi
                └───────────────────────────────────────────────┘     (phòng thủ thêm)
```

### 9.2. Mỗi tầng làm gì, và vì sao

| Tầng | Kiểm tra gì | Vì sao ở đây | Không làm gì |
|---|---|---|---|
| Filter / adapter | Đã đăng nhập chưa; role có hợp với **loại** endpoint không | Chặn sớm, rẻ, không tải dữ liệu | Không quyết định theo đối tượng (chưa có dữ liệu) |
| **application** | Người gọi có được làm hành động này với **đối tượng này** không | Là nơi duy nhất có **cả** người gọi lẫn đối tượng đã tải; mọi đường vào đều đi qua đây | Không đọc `SecurityContextHolder` hay `Jwt`; nhận `Caller` như một tham số bình thường |
| domain | Bất biến: trạng thái, thời hạn, số ghế | Đúng với **mọi** người gọi, kể cả admin | Không biết khái niệm user, role |
| infrastructure | Truy vấn có `WHERE customer_id = ?` | Phòng thủ thêm, hiệu năng (lọc ở DB) | Không là lớp **duy nhất** |

Vì sao **không chỉ** kiểm ở controller? Vì controller REST chỉ là **một** đường vào. Ở M6 có consumer nhận message từ queue; có thể có lệnh CLI admin; M8 có Payment service gọi vào. Luật nằm ở controller thì mỗi đường vào mới phải chép lại, và sẽ có lúc quên. Luật nằm ở use case thì mọi đường vào **buộc phải** đi qua.

Vì sao **không** đặt trong domain? Package `io.tickethub.domain` có quy tắc "không dùng framework" và không biết ai đang gọi. Đưa `Caller` vào `Booking.cancel(caller)` làm domain dính vào khái niệm phân quyền, và luật "admin được ngoại lệ" làm rối bất biến. Domain trả lời "**có thể** hủy không"; application trả lời "**người này** có được hủy không".

### 9.3. Hình dạng của một use case có phân quyền

```java
// Trích đoạn minh họa: application/CancelBooking.java
public final class CancelBooking {

  private final BookingRepository bookings;     // port, cài đặt ở infrastructure
  private final EventRepository events;
  private final BookingPolicy policy;           // PDP: luật phân quyền ở một chỗ
  private final Clock clock;

  public void handle(Caller caller, BookingId id) {
    Booking booking = bookings.findById(id)
        .filter(b -> policy.canCancel(caller, b))                  // 1. phân quyền (application)
        .orElseThrow(() -> new BookingNotFoundException(id));      //    không được → 404
    Event event = events.findById(booking.eventId()).orElseThrow();
    booking.cancel(clock.instant(), event.startsAt());              // 2. bất biến (domain), có thể ném lỗi nghiệp vụ
    event.releaseSeats(booking.seats());                            // 3. phối hợp hai aggregate (class diagram, mục 3.3)
    bookings.save(booking);
    events.save(event);
  }
}
```

Thứ tự: **phân quyền trước, nghiệp vụ sau**. Nếu đảo ngược, u77 hủy B-124 (của u78) có thể nhận thông báo "Đã quá hạn hủy vé", tức là xác nhận B-124 tồn tại và cho biết giờ diễn của nó.

### 9.4. Đường vào không đồng bộ (queue, job)

Ở M6, có thể có luồng: khách bấm hủy → API đẩy message `CancelBookingRequested{bookingId, requestedBy}` vào queue → consumer xử lý.

Câu hỏi: consumer có kiểm tra quyền lại không?

- Nếu **chỉ** API của bạn (đã kiểm tra quyền) được phép đẩy vào queue đó, và queue không nhận message từ bên ngoài: consumer có thể tin `requestedBy` vì nó nằm **trong** ranh giới tin cậy. Ghi rõ giả định này.
- Nếu message đến từ nơi khác, hoặc nhiều service cùng đẩy vào: consumer phải kiểm lại, và `requestedBy` phải đến từ một nguồn đáng tin (ví dụ token đi kèm), không phải một trường tự khai.

Cái bẫy kinh điển ở đây là **confused deputy** (người được ủy quyền bị lừa): một service có quyền rộng làm việc **thay** cho người gọi, nhưng dùng **quyền của chính nó** thay vì quyền của người gọi. Ví dụ: job xuất báo cáo chạy với quyền admin, nhận tham số `eventId` từ organizer, và xuất được báo cáo của sự kiện người khác. Luôn mang theo "**thay mặt ai**" và kiểm tra theo người đó.

---

## 10. Spring Security method security

### 10.1. Bật và dùng

Spring Security cho phép đặt luật ngay trên method, qua annotation. Trích đoạn minh họa (Spring Security 6, **chưa chạy trong repo này**):

```java
@Configuration
@EnableMethodSecurity               // bật @PreAuthorize, @PostAuthorize, @PreFilter, @PostFilter
class MethodSecurityConfig {}
```

```java
@RestController
class OrganizerController {

  // Luật theo role: đọc được ngay trên method
  @PreAuthorize("hasRole('ORGANIZER')")
  @PostMapping("/organizer/events")
  EventResponse create(@RequestBody CreateEventRequest req, @AuthenticationPrincipal Jwt jwt) { ... }

  // Luật theo đối tượng: gọi một bean Java cho phần logic
  @PreAuthorize("hasRole('ORGANIZER') and @eventAuthz.isOrganizerOf(#eventId, authentication)")
  @GetMapping("/organizer/events/{eventId}/sales")
  SalesReport sales(@PathVariable String eventId) { ... }
}

@Component("eventAuthz")
class EventAuthz {
  boolean isOrganizerOf(String eventId, Authentication auth) {
    // tra DB: sự kiện eventId có organizer là auth.getName() (sub) không
    ...
  }
}
```

Ghi chú:
- `hasRole('ORGANIZER')` kiểm tra authority `ROLE_ORGANIZER`, chính là thứ converter ở [G8.02](02-authentication.md) mục 11.2 tạo ra từ `realm_access.roles`.
- `#eventId` tham chiếu tham số method **theo tên**. Tên tham số chỉ có lúc chạy nếu biên dịch với cờ `-parameters` (Spring Boot parent bật sẵn), hoặc bạn đánh dấu `@P("eventId")`.
- `@eventAuthz` gọi bean tên `eventAuthz`. Đặt logic trong Java thay vì viết biểu thức dài trong chuỗi: test được, IDE hiểu được.

### 10.2. Bên trong: proxy

`@PreAuthorize` không phải phép màu. Spring bọc bean của bạn trong một **proxy** (đối tượng đứng trước, cùng interface). Khi **bên ngoài** gọi method, proxy chạy biểu thức trước, rồi mới gọi method thật:

```
Controller khác ──► [Proxy: đánh giá @PreAuthorize] ──► BookingService.cancel (thật)
                          └─ không đạt → AccessDeniedException → 403
```

Hệ quả nguy hiểm, gọi là **self-invocation**:

```java
@Service
public class BookingService {

  public void cancelMany(Caller caller, List<String> ids) {
    ids.forEach(id -> this.cancel(id));     // gọi qua "this": KHÔNG đi qua proxy
  }

  @PreAuthorize("@bookingAuthz.isOwner(#id, authentication)")
  public void cancel(String id) { ... }     // luật bị BỎ QUA khi gọi từ cancelMany
}
```

`this.cancel(...)` gọi thẳng đối tượng thật, không qua proxy, nên `@PreAuthorize` **không chạy**. Không lỗi biên dịch, không cảnh báo, không exception. u77 gọi `cancelMany` với ID của người khác và hủy được hết.

### 10.3. `@PostAuthorize` và `@PostFilter`: chạy trước, kiểm sau

```java
@PostAuthorize("returnObject.customer() == authentication.name")
public BookingView get(String id) { ... }
```

Method chạy **xong** rồi mới kiểm tra kết quả. Ổn với method chỉ đọc. Nguy hiểm nếu method có tác dụng phụ (ghi log truy cập, tăng bộ đếm, gửi email): tác dụng phụ đã xảy ra dù kết quả bị chặn. Và nó trả **403**, không phải 404, nên lộ sự tồn tại.

`@PostFilter` lọc một collection **sau khi** tải: tải 10.000 booking để trả 3. Sai cả hiệu năng lẫn phân trang (mục 5.4).

### 10.4. Vậy TicketHub dùng thế nào?

| Phương án | Ưu | Nhược |
|---|---|---|
| A. Mọi luật bằng `@PreAuthorize` trên controller | Ngắn, nhìn method là thấy luật | Luật trong chuỗi SpEL (không kiểm tra kiểu); chỉ bảo vệ đường vào REST; bẫy proxy |
| B. `@PreAuthorize` trên use case ở tầng application | Mọi đường vào đi qua | Tầng application phụ thuộc Spring Security |
| **C. Kết hợp**: `@PreAuthorize`/URL rule cho **role** ở adapter; kiểm tra **đối tượng** bằng code Java thường trong use case (`BookingPolicy`) | Use case không phụ thuộc framework, test bằng JUnit thuần; luật đối tượng có kiểu, rõ ràng | Hai nơi chứa luật (nhưng mỗi nơi một loại rõ ràng) |

Đề xuất: **C**. Nó khớp với quy tắc package hiện có (application chỉ phụ thuộc domain và port), và kiểm tra đối tượng, phần dễ sai nhất, là code Java bình thường mà bạn test được như mọi logic khác.

---

## 11. Test phân quyền: ma trận là đặc tả

### 11.1. Ma trận

Giống bảng chuyển trạng thái ghế trong [glossary](../../glossary.md) (mục 3), phân quyền nên được viết thành **bảng**, và bảng đó là **đặc tả**:

| Endpoint | Ẩn danh | u77 (chủ) | u78 (khách khác) | o1 (organizer của sự kiện) | o2 (organizer khác) | Admin |
|---|---|---|---|---|---|---|
| `GET /events/{id}` (đã công bố) | 200 | 200 | 200 | 200 | 200 | 200 |
| `POST /holds` | 401 | 201 | 201 | 403 | 403 | 403 |
| `GET /bookings/{id}` | 401 | 200 | **404** | 403 | 403 | 200 |
| `POST /bookings/{id}/cancel` | 401 | 204 | **404** | 403 | 403 | 204 |
| `POST /organizer/events` | 401 | 403 | 403 | 201 | 201 | 201 |
| `GET /organizer/events/{id}/sales` | 401 | 403 | 403 | 200 | **404** | 200 |

(Admin có giữ ghế được không là quyết định sản phẩm; ở đây chọn "không", vì admin không mua vé bằng tài khoản quản trị. Ghi lại lý do.)

### 11.2. Viết thành test tham số hóa

Ở tầng use case (JUnit 5 thuần, không cần Spring; trích đoạn):

```java
@ParameterizedTest(name = "{0} xem {1} → {2}")
@CsvSource({
    "u77,   B-123, OK",
    "u77,   B-124, NOT_FOUND",
    "u77,   B-999, NOT_FOUND",
    "o1,    B-123, FORBIDDEN",
    "admin, B-124, OK",
})
void viewBookingMatrix(String caller, String bookingId, Outcome expected) {
  assertThat(outcomeOf(() -> viewBooking.handle(callers.get(caller), new BookingId(bookingId))))
      .isEqualTo(expected);
}
```

Ở tầng HTTP, `spring-security-test` cho phép giả lập JWT mà không cần Keycloak (trích đoạn):

```java
mockMvc.perform(get("/bookings/B-124")
        .with(jwt().jwt(j -> j.subject("u77"))
                   .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
    .andExpect(status().isNotFound());
```

### 11.3. Test cho "endpoint mới quên luật"

Một kỹ thuật hữu ích: test liệt kê **mọi** endpoint đã đăng ký trong ứng dụng (Spring MVC giữ danh sách này), rồi so với danh sách endpoint có trong ma trận. Endpoint nào có trong ứng dụng mà không có trong ma trận thì test đỏ. Bạn không thể thêm endpoint mà "quên" khai báo phân quyền.

---

## 12. Luyện tập

Viết file nháp **ngoài repo**. Bài 2 chạy được bằng `java AuthzDemo.java`.

### Bài 1: Điền ma trận

TicketHub thêm hai endpoint. Điền kết quả cho 6 cột như ma trận ở mục 11.1, kèm lý do cho từng ô "lạ" (404, 403):

1. `PATCH /organizer/events/{id}` (sửa mô tả sự kiện).
2. `GET /bookings` (danh sách booking của "tôi").

<details>
<summary>Đáp án</summary>

| Endpoint | Ẩn danh | u77 | u78 | o1 (của sự kiện) | o2 (khác) | Admin |
|---|---|---|---|---|---|---|
| `PATCH /organizer/events/{id}` | 401 | 403 | 403 | 200 | **403 hoặc 404** | 200 |
| `GET /bookings` | 401 | 200, chỉ booking của u77 | 200, chỉ booking của u78 | 403 (organizer không có booking; hoặc 200 rỗng nếu cho organizer mua vé) | như o1 | 200 (của chính admin) hoặc cần endpoint admin riêng |

Với o2 sửa sự kiện của o1: sự kiện đã công bố là thông tin công khai, giấu bằng 404 vô ích, nên **403** hợp lý; nếu là sự kiện **nháp** (chưa công bố) thì **404** để không lộ sự kiện sắp ra. Đây là ví dụ quy tắc ở mục 5.3. `GET /bookings` của admin: đừng để admin thấy booking của mọi người qua endpoint "của tôi"; tách `GET /admin/bookings` để luật và log rõ ràng.

</details>

### Bài 2: Tự viết `ViewBooking`

Viết `AuthzDemo.java` với các phần ở mục 4.2 (`Role`, `Permission`, `PERMISSIONS`, `Caller` đổi tên thành `Principal` cũng được), thêm:

```java
record CustomerId(String value) {}
record BookingId(String value) {}
enum BookingStatus { CONFIRMED, CANCELLED }
record Booking(BookingId id, CustomerId customer, BookingStatus status, Instant eventStartsAt) {}

static final class BookingNotFoundException extends RuntimeException { ... }
static final class AccessDeniedException extends RuntimeException { ... }

static final class ViewBooking {
  private final Map<BookingId, Booking> store;
  ViewBooking(Map<BookingId, Booking> store) { this.store = store; }
  Booking handle(Principal caller, BookingId id) { /* TODO */ }
}
```

`main` tạo B-123 (của u77), B-124 (của u78), cả hai cho Rock Night lúc `2027-03-01T13:00:00Z`, rồi in kết quả cho 5 ca. Thêm hàm `cancellable(Booking, Instant)` ở mục 6.2 và in hai ca biên.

Kết quả mong đợi:

```
u77 xem B-123 -> 200 u77
u77 xem B-124 -> 404
u77 xem B-999 -> 404
org xem B-123 -> 403
admin xem B-124 -> 200 u78
true
false
```

(Hai dòng cuối: `cancellable` lúc 49 giờ trước giờ diễn, và lúc đúng 48 giờ trước.)

<details>
<summary>🔑 Lời giải (đã chạy thử với JDK 21)</summary>

```java
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class AuthzDemo {

  record CustomerId(String value) {}

  record BookingId(String value) {}

  enum BookingStatus { CONFIRMED, CANCELLED }

  enum Role { CUSTOMER, ORGANIZER, ADMIN }

  enum Permission { EVENT_READ, EVENT_CREATE, BOOKING_READ_OWN, BOOKING_CANCEL_OWN, BOOKING_READ_ANY, BOOKING_CANCEL_ANY }

  static final Map<Role, Set<Permission>> PERMISSIONS = Map.of(
      Role.CUSTOMER, EnumSet.of(Permission.EVENT_READ, Permission.BOOKING_READ_OWN, Permission.BOOKING_CANCEL_OWN),
      Role.ORGANIZER, EnumSet.of(Permission.EVENT_READ, Permission.EVENT_CREATE),
      Role.ADMIN, EnumSet.allOf(Permission.class));

  record Principal(CustomerId id, Set<Role> roles) {
    boolean can(Permission p) {
      return roles.stream().anyMatch(r -> PERMISSIONS.getOrDefault(r, Set.of()).contains(p));
    }
  }

  record Booking(BookingId id, CustomerId customer, BookingStatus status, Instant eventStartsAt) {}

  static final class BookingNotFoundException extends RuntimeException {
    BookingNotFoundException(BookingId id) { super("Không tìm thấy booking " + id.value()); }
  }

  static final class AccessDeniedException extends RuntimeException {
    AccessDeniedException(String msg) { super(msg); }
  }

  static final class ViewBooking {
    private final Map<BookingId, Booking> store;
    ViewBooking(Map<BookingId, Booking> store) { this.store = store; }

    Booking handle(Principal caller, BookingId id) {
      if (caller.can(Permission.BOOKING_READ_ANY)) {
        return Optional.ofNullable(store.get(id)).orElseThrow(() -> new BookingNotFoundException(id));
      }
      if (!caller.can(Permission.BOOKING_READ_OWN)) {
        throw new AccessDeniedException("thiếu quyền BOOKING_READ_OWN");
      }
      return Optional.ofNullable(store.get(id))
          .filter(b -> b.customer().equals(caller.id()))
          .orElseThrow(() -> new BookingNotFoundException(id));
    }
  }

  static boolean cancellable(Booking b, Instant now) {
    return b.status() == BookingStatus.CONFIRMED
        && Duration.between(now, b.eventStartsAt()).compareTo(Duration.ofHours(48)) > 0;
  }

  public static void main(String[] args) {
    Instant rockNight = Instant.parse("2027-03-01T13:00:00Z");
    Map<BookingId, Booking> store = new HashMap<>();
    store.put(new BookingId("B-123"), new Booking(new BookingId("B-123"), new CustomerId("u77"), BookingStatus.CONFIRMED, rockNight));
    store.put(new BookingId("B-124"), new Booking(new BookingId("B-124"), new CustomerId("u78"), BookingStatus.CONFIRMED, rockNight));
    var view = new ViewBooking(store);

    Principal u77 = new Principal(new CustomerId("u77"), Set.of(Role.CUSTOMER));
    Principal org = new Principal(new CustomerId("o1"), Set.of(Role.ORGANIZER));
    Principal admin = new Principal(new CustomerId("a1"), Set.of(Role.ADMIN));

    String[][] cases = {{"u77", "B-123"}, {"u77", "B-124"}, {"u77", "B-999"}, {"org", "B-123"}, {"admin", "B-124"}};
    for (String[] c : cases) {
      Principal p = switch (c[0]) { case "u77" -> u77; case "org" -> org; default -> admin; };
      try {
        Booking b = view.handle(p, new BookingId(c[1]));
        System.out.println(c[0] + " xem " + c[1] + " -> 200 " + b.customer().value());
      } catch (BookingNotFoundException e) {
        System.out.println(c[0] + " xem " + c[1] + " -> 404");
      } catch (AccessDeniedException e) {
        System.out.println(c[0] + " xem " + c[1] + " -> 403");
      }
    }
    Booking b = store.get(new BookingId("B-123"));
    System.out.println(cancellable(b, rockNight.minus(Duration.ofHours(49))));
    System.out.println(cancellable(b, rockNight.minus(Duration.ofHours(48))));
  }
}
```

Để ý: hai ca 404 đi qua **cùng một dòng** `orElseThrow`. Đó là cách đảm bảo "không tồn tại" và "không phải của bạn" không thể khác nhau, kể cả về thời gian xử lý (cả hai đều đã tra store).

</details>

### Bài 3: Tìm lỗi phân quyền

```java
// Minh họa, không chạy
@RestController
class TicketController {

  @PreAuthorize("hasRole('STAFF')")
  @PostMapping("/tickets/{code}/check-in")
  void checkIn(@PathVariable String code) {
    tickets.findByCode(code).orElseThrow().markUsed();
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @PostMapping("/bookings/batch-cancel")
  void batchCancel(@RequestBody List<String> ids) {
    ids.forEach(this::cancelOne);
  }

  @PreAuthorize("@bookingAuthz.isOwner(#id, authentication)")
  void cancelOne(String id) { bookings.findById(id).orElseThrow().cancel(); }

  @PostAuthorize("returnObject.customerId == authentication.name")
  @GetMapping("/bookings/{id}/receipt")
  Receipt receipt(@PathVariable String id) {
    Receipt r = receipts.render(id);
    mailer.send(r.customerEmail(), r);         // gửi lại hóa đơn qua email
    return r;
  }
}
```

Tìm 4 lỗi.

<details>
<summary>Đáp án</summary>

1. **`checkIn`**: chỉ kiểm role `STAFF`, không kiểm vé thuộc sự kiện **được phân công** cho nhân viên này. Nhân viên soát vé sự kiện A check-in (làm hỏng) vé sự kiện B. Cần kiểm `staff_assignments(event_id, user_id)` với `ticket.eventId()`.
2. **`batchCancel` → `this::cancelOne`**: self-invocation, `@PreAuthorize` trên `cancelOne` **không chạy** (mục 10.2). Hơn nữa `cancelOne` không public, càng không được proxy bảo vệ. Khách hủy được booking của bất kỳ ai. Sửa: kiểm tra đối tượng bằng code trong use case, cho từng ID.
3. **`receipt` dùng `@PostAuthorize` với method có tác dụng phụ**: email hóa đơn đã được gửi **trước** khi kiểm tra; kẻ tấn công không xem được hóa đơn, nhưng làm nạn nhân bị spam email. Và trả 403 thay vì 404 (lộ tồn tại).
4. **`receipt` so `customerId` với `authentication.name`**: phải chắc `name` là đúng định danh (ở resource server JWT, mặc định là `sub`). Nếu `customerId` là mã nội bộ khác `sub` (mục 13.3 của [G8.02](02-authentication.md)), so sánh luôn sai hoặc, tệ hơn, trùng ngẫu nhiên. Đặt việc chuyển đổi danh tính ở một chỗ.

</details>

### Bài 4: Mô hình hóa nhân viên soát vé

Yêu cầu: role `STAFF` được check-in vé, nhưng chỉ cho sự kiện được phân công. Organizer của sự kiện cũng được check-in.

(a) Làm bằng RBAC + bảng phân công: viết câu SQL kiểm tra.
(b) Làm bằng ReBAC: viết các tuple cho "s9 soát vé Rock Night, Rock Night thuộc Rock Co., o1 là thành viên Rock Co." và câu hỏi cần gửi cho hệ thống ReBAC.

<details>
<summary>Đáp án</summary>

(a)

```sql
SELECT EXISTS (
  SELECT 1 FROM staff_assignments sa
  JOIN tickets t ON t.event_id = sa.event_id
  WHERE t.code = ? AND sa.user_id = ?
)
```

Cộng một nhánh cho organizer (`events.organizer_id = ?` hoặc qua `organization_members`). Use case `CheckInTicket`: `STAFF` hoặc `ORGANIZER` (RBAC thô) **và** truy vấn trên trả `true` (đối tượng).

(b)

```
event:rock-night#staff@user:s9
event:rock-night#owner@organization:rock-co
organization:rock-co#member@user:o1
```

Câu hỏi: `check(user:s9, can_check_in, event:rock-night)` → `true` (qua `staff`); `check(user:o1, can_check_in, event:rock-night)` → `true` (qua `owner` → `member`). Với model ở mục 7.2.

</details>

### Bài 5: Phân loại luật

Mỗi luật sau thuộc **phân quyền** (đặt ở application) hay **bất biến nghiệp vụ** (đặt ở domain)?

1. Chỉ chủ booking được hủy booking.
2. Không giữ được ghế đang `HELD`.
3. Tối đa 8 ghế mỗi lượt giữ.
4. Chỉ organizer của sự kiện được đổi giá vé.
5. Không đổi giá vé sau khi sự kiện đã mở bán.
6. Organizer phải bật MFA mới được đổi tài khoản nhận tiền.

<details>
<summary>Đáp án</summary>

1 → phân quyền. 2 → nghiệp vụ (`SeatNotAvailableException` trong [glossary](../../glossary.md)). 3 → nghiệp vụ (giới hạn chống lạm dụng, A04, nhưng đúng với mọi người gọi). 4 → phân quyền. 5 → nghiệp vụ (đúng với cả admin, trừ khi sản phẩm cho admin ngoại lệ; khi đó mô hình hóa ngoại lệ tường minh). 6 → phân quyền theo **ngữ cảnh xác thực** (ABAC trên thuộc tính `acr`/`amr` của token, [G8.02](02-authentication.md) mục 10.5).

Phép thử dùng: "Nếu admin làm việc này thì luật còn áp dụng không?"

</details>

---

## 13. Áp dụng vào TicketHub: M7

### 13.1. Quyết định 1: vai trò và quyền

| Role | Từ đâu | Quyền chính |
|---|---|---|
| `CUSTOMER` | Mặc định khi đăng ký qua Keycloak | `EVENT_READ`, `HOLD_CREATE`, `BOOKING_*_OWN` |
| `ORGANIZER` | Admin cấp sau khi xác minh | `EVENT_CREATE`, `EVENT_UPDATE_OWN`, `SALES_READ_OWN` |
| `ADMIN` | Gán tay, ít người | Quản trị; **không** dùng để mua vé |
| `STAFF` (nếu làm check-in) | Organizer phân công | `TICKET_CHECK_IN_ASSIGNED` |

Role sống trong Keycloak (realm role), đi vào token qua `realm_access.roles`, được Spring đổi thành `ROLE_*` ([G8.02](02-authentication.md) mục 11.2). **Bảng role → quyền** sống trong code TicketHub (như mục 4.2), vì đó là kiến thức nghiệp vụ, cần review và test cùng code.

### 13.2. Quyết định 2: nơi đặt từng loại kiểm tra

Theo phương án C ở mục 10.4:

```
SecurityFilterChain   : /organizer/** cần ORGANIZER; /admin/** cần ADMIN; còn lại authenticated()
Controller (adapter)  : Jwt → Caller (CustomerId + roles); không chứa luật đối tượng
Use case (application): BookingPolicy / EventPolicy quyết định theo đối tượng; không được → 404
Domain                : bất biến (trạng thái, 48 giờ, 8 ghế); ném DomainException
Repository            : truy vấn danh sách luôn có điều kiện theo người gọi
```

### 13.3. Quyết định 3: phân biệt lỗi

| Loại | Exception | HTTP | Log |
|---|---|---|---|
| Chưa xác thực | (Spring Security) | 401 | Mức INFO |
| Thiếu quyền loại hành động | `AccessDeniedException` | 403 | **Sự kiện bảo mật**, có `sub`, endpoint |
| Đối tượng không phải của bạn | `BookingNotFoundException` | 404 | **Sự kiện bảo mật** (ghi rõ lý do thật trong log, không trong response) |
| Vi phạm nghiệp vụ | `DomainException` (ví dụ `HoldExpiredException`) | 409 / 422 | Mức INFO, không phải sự kiện bảo mật |

Ghi lý do thật ("u77 truy cập B-124 của u78") vào log để A09 ([G8.01](01-owasp.md)) có dữ liệu cảnh báo dò ID, trong khi response vẫn chỉ là 404.

### 13.4. Quyết định 4: quyền tối thiểu ngoài code

- DB user của ứng dụng: `SELECT/INSERT/UPDATE/DELETE` trên bảng nghiệp vụ, **không** có DDL. Migration ([G4.08](../gd4-backend/08-migration.md)) chạy bằng user riêng trong pipeline.
- Client `tickethub-web` trong Keycloak chỉ xin những scope cần.
- Tài khoản `ADMIN` ít người, bắt buộc MFA, mọi hành động được log.
- Service account của Payment (M8) chỉ có quyền gọi endpoint xác nhận thanh toán, không có quyền đọc booking tùy ý.

### 13.5. Test

| # | Test | Tầng |
|---|---|---|
| 1 | Ma trận mục 11.1, tham số hóa | Use case (JUnit thuần) |
| 2 | Cùng ma trận qua HTTP với `jwt()` giả lập | Controller (`spring-security-test`) |
| 3 | `GET /bookings` của u77 không chứa booking của u78 | Integration (Testcontainers PostgreSQL) |
| 4 | `PATCH` booking với `status`, `total` trong body → các trường đó không đổi | Controller |
| 5 | Mọi endpoint trong app đều có dòng trong ma trận | Test liệt kê endpoint (mục 11.3) |
| 6 | Hủy B-124 (của u78) bởi u77 khi đã quá 48 giờ → vẫn **404**, không phải 422 | Use case (thứ tự kiểm tra, mục 9.3) |
| 7 | Lần truy cập bị từ chối sinh log có `sub`, `bookingId`, lý do | Use case |

### 13.6. Ghi chú cho PR

```markdown
### Phân quyền
- RBAC thô ở SecurityFilterChain (/organizer/**, /admin/**). Mặc định: authenticated().
- Kiểm tra theo đối tượng trong use case (BookingPolicy, EventPolicy); không phải chủ → 404.
- Bất biến nghiệp vụ trong domain (Booking.cancel: CONFIRMED, > 48 giờ).
- customerId luôn từ token (sub → CustomerId), không bao giờ từ body/query.
- DTO đầu vào chỉ có trường được sửa (chặn mass assignment).
- Test: AuthorizationMatrixTest (use case + HTTP), EndpointCoverageTest.
- Đã cân nhắc: @PreAuthorize cho mọi luật (loại: phụ thuộc framework, bẫy self-invocation);
  OpenFGA (để dành khi có tổ chức nhiều thành viên).
```

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Chỉ ẩn nút trên giao diện | API vẫn nhận request trực tiếp | Kiểm tra ở server |
| Chỉ kiểm role, quên kiểm đối tượng | BOLA/IDOR: role đúng, đối tượng của người khác | Kiểm tra đối tượng trong use case |
| Lấy `customerId` từ body/query | Client tự khai | Từ token đã xác minh |
| Kiểm tra role rải rác (`hasRole` ở 40 chỗ) | Thêm role mới phải sửa khắp nơi | Kiểm tra **quyền**; bảng role → quyền ở một chỗ |
| Trả 403 cho đối tượng không phải của bạn | Lộ sự tồn tại | 404, cùng một nhánh code với "không tồn tại" |
| Kiểm tra nghiệp vụ trước phân quyền | Thông báo lỗi nghiệp vụ lộ thông tin đối tượng | Phân quyền trước |
| Luật chỉ ở controller REST | Queue, CLI, job đi vòng qua | Luật ở tầng application |
| Đưa `Caller` vào domain | Domain dính khái niệm người dùng; bất biến bị trộn ngoại lệ | Domain chỉ giữ bất biến |
| `@PreAuthorize` trên method gọi bằng `this` | Proxy bị bỏ qua, luật không chạy | Kiểm tra bằng code trong use case, hoặc gọi qua bean khác |
| `@PostAuthorize` trên method có tác dụng phụ | Tác dụng phụ đã xảy ra | `@PreAuthorize` hoặc kiểm tra trước trong code |
| Tải hết rồi lọc trong Java | Chậm, phân trang sai | `WHERE customer_id = ?` trong truy vấn |
| Bind body vào entity | Mass assignment | DTO chỉ có trường được phép |
| `default -> true` trong switch quyền | Role mới tự động có quyền | Mặc định từ chối |

---

## 15. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> RBAC, ABAC, ReBAC khác nhau thế nào? Cho ví dụ khi nào dùng từng loại.</summary>

RBAC: người → vai trò → quyền; đơn giản, dễ kiểm toán, nhưng không diễn tả được "của mình" và bùng nổ vai trò khi cố nhét điều kiện. Dùng cho quyền thô theo chức năng (ai vào được trang admin). ABAC: luật trên thuộc tính của người, tài nguyên, ngữ cảnh; diễn tả được "chủ booking, trạng thái CONFIRMED, còn hơn 48 giờ"; khó trả lời "ai làm được X". ReBAC: quyền suy ra từ quan hệ (thành viên của tổ chức sở hữu sự kiện), kiểu Google Zanzibar; hợp với chia sẻ, nhóm, kế thừa; cần hệ thống riêng và đồng bộ quan hệ. Thực tế kết hợp: RBAC ở lớp thô, kiểm tra đối tượng/thuộc tính ở use case.

</details>

<details>
<summary><b>Q2.</b> BOLA/IDOR là gì? Phòng thế nào? Vì sao UUID không đủ?</summary>

Người dùng đã xác thực, có đúng role, nhưng truy cập được đối tượng của người khác bằng cách đổi ID. Phòng: ở tầng use case, tải đối tượng rồi kiểm tra quan hệ với người gọi (lấy từ token), hoặc truy vấn theo cả ID và chủ sở hữu; không khớp trả 404; endpoint danh sách lọc trong truy vấn; ma trận test cho mọi endpoint. UUID chỉ làm khó việc đoán, không làm khó việc biết: ID lộ qua log, email, link chia sẻ, lịch sử trình duyệt.

</details>

<details>
<summary><b>Q3.</b> Kiểm tra phân quyền nên đặt ở tầng nào trong kiến trúc phân tầng?</summary>

Kiểm tra thô (đã đăng nhập, role hợp với loại endpoint) ở filter hoặc adapter đầu vào: rẻ, chặn sớm. Kiểm tra theo đối tượng ở tầng application (use case): nơi duy nhất có cả người gọi lẫn đối tượng, và mọi đường vào (REST, queue, CLI) đều đi qua. Bất biến nghiệp vụ (trạng thái, thời hạn) ở domain, đúng với mọi người gọi. Repository lọc theo người gọi như một lớp phòng thủ thêm. Không đặt luật đối tượng chỉ ở controller (đường vào khác đi vòng), không đưa danh tính người dùng vào domain.

</details>

<details>
<summary><b>Q4.</b> `@PreAuthorize` hoạt động thế nào? Có bẫy gì?</summary>

Spring bọc bean trong proxy; khi có lời gọi từ bên ngoài vào method có annotation, proxy đánh giá biểu thức SpEL trước, không đạt thì ném `AccessDeniedException` (403). Bẫy: self-invocation (gọi qua `this` không đi qua proxy, luật bị bỏ qua lặng lẽ); method không public trên proxy dựa trên class có thể không được bảo vệ; biểu thức là chuỗi, không kiểm tra kiểu, lỗi chỉ lộ lúc chạy; tham chiếu tham số theo tên cần `-parameters` hoặc `@P`. `@PostAuthorize` chạy method trước (tác dụng phụ đã xảy ra) và trả 403; `@PostFilter` lọc sau khi tải hết.

</details>

<details>
<summary><b>Q5.</b> Khi nào trả 403, khi nào trả 404 cho truy cập bị từ chối?</summary>

404 khi người gọi có quyền loại hành động nhưng đối tượng không phải của họ, và sự tồn tại của đối tượng là thông tin nhạy cảm (booking, sự kiện nháp): đi chung nhánh code với "không tồn tại". 403 khi người gọi không có quyền loại hành động (sự tồn tại của endpoint không bí mật), hoặc đối tượng vốn công khai. Dù trả gì cho client, log phải ghi lý do thật để phát hiện dò quét.

</details>

<details>
<summary><b>Q6.</b> "Confused deputy" là gì? Cho ví dụ trong hệ thống bán vé.</summary>

Một thành phần có quyền rộng thực hiện việc **thay mặt** người gọi nhưng dùng quyền của chính nó, nên người gọi mượn được quyền họ không có. Ví dụ: job xuất báo cáo chạy bằng service account có quyền đọc mọi sự kiện, nhận `eventId` từ organizer mà không kiểm organizer đó có sở hữu sự kiện không; organizer xuất được doanh thu của đối thủ. Phòng: mang theo "thay mặt ai" (danh tính người gọi gốc) xuyên suốt, và kiểm tra quyền theo người đó, không theo service account.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt

- Phân quyền cần ba nguồn đáng tin: người gọi (từ token), đối tượng (từ DB), luật (ở server, một chỗ).
- Một quyết định = chủ thể + hành động + tài nguyên + ngữ cảnh. PEP thi hành, PDP quyết định.
- Mặc định từ chối: ở cấu hình URL (`anyRequest()` cuối cùng) và trong code (liệt kê ai được).
- RBAC cho quyền thô; kiểm tra **quyền** chứ không kiểm tra role; RBAC không diễn tả được "của mình".
- BOLA là lỗi số 1 của API: kiểm tra đối tượng ở use case, 404 chung nhánh với "không tồn tại", lọc danh sách trong truy vấn, DTO chặn mass assignment.
- ABAC cho luật có điều kiện; phân biệt luật phân quyền (application) với bất biến nghiệp vụ (domain) bằng phép thử "admin thì sao?".
- ReBAC cho quyền theo quan hệ (Zanzibar, OpenFGA); chưa cần ở M7.
- Spring method security dùng proxy: cẩn thận self-invocation, `@PostAuthorize` có tác dụng phụ. TicketHub: role ở adapter, đối tượng bằng code Java trong use case.

### 16.2. Flashcard

| Hỏi | Đáp |
|---|---|
| PEP và PDP? | Điểm thi hành (bảo vệ ở cửa) và điểm quyết định (phòng nhân sự) |
| Dấu hiệu RBAC bị dùng quá sức? | Bùng nổ vai trò (`ORGANIZER_EVENT_42`) |
| Code nên kiểm role hay quyền? | Quyền; bảng role → quyền ở một chỗ |
| BOLA là gì? | Broken Object Level Authorization (IDOR), API1 của OWASP API Top 10 |
| "Không phải của bạn" trả gì? | 404, chung nhánh với "không tồn tại" |
| Phép thử luật phân quyền hay nghiệp vụ? | "Nếu admin làm thì luật còn áp dụng không?" |
| Kiểm tra đối tượng đặt ở tầng nào? | Application (use case) |
| Thứ tự trong use case? | Phân quyền trước, nghiệp vụ sau |
| Self-invocation là gì? | Gọi qua `this`, bỏ qua proxy, `@PreAuthorize` không chạy |
| Mass assignment chặn bằng gì? | DTO đầu vào chỉ có trường được phép sửa |
| ReBAC lưu gì? | Bộ ba quan hệ `đối tượng#quan hệ@chủ thể` |

### 16.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho bạn bè: **"Vì sao đăng nhập rồi mà vẫn phải kiểm tra từng vé có phải của mình không, và việc kiểm tra đó nên nằm ở đâu trong chương trình?"** Nếu bạn dùng được hình ảnh "thẻ nhân viên cho bạn vào tòa nhà, không cho bạn mở tủ của người khác", và giải thích được vì sao không đặt kiểm tra ở controller, bạn đã hiểu bài.

### 16.4. Luyện thêm

- PortSwigger Web Security Academy, chủ đề *Access control vulnerabilities*: các lab IDOR, leo thang quyền theo chiều ngang và chiều dọc.
- OWASP crAPI (Completely Ridiculous API): API cố tình có lỗi BOLA, BOPLA, mass assignment.
- Thử OpenFGA Playground trên trang của OpenFGA: dán model ở mục 7.2, thêm tuple, chạy câu hỏi `check`.

## Đọc thêm

- OWASP Cheat Sheet Series: *Authorization*, *Insecure Direct Object Reference Prevention*, *Mass Assignment*.
- OWASP API Security Top 10 (2023): API1 BOLA, API3 BOPLA, API5 Broken Function Level Authorization.
- Tài liệu Spring Security: *Authorization → Authorize HTTP Requests* và *Method Security*.
- NIST SP 800-162 *Guide to Attribute Based Access Control (ABAC) Definition and Considerations*.
- Bài báo *Zanzibar: Google's Consistent, Global Authorization System* (USENIX ATC 2019).
- openfga.dev: tài liệu mô hình hóa ReBAC.
