# G8.03 — Phân quyền: RBAC, ABAC

> Mức: 🟡 · Đọc trong: 30 phút · Học trước: M7 · Roadmap: GĐ8 "Authorization: RBAC, ABAC, least privilege"

## Vì sao cần?

Đã biết request là của **khách 77** ([G8.02](02-authentication.md)). Khách 77 có được hủy booking B-124 không? Có được tạo sự kiện không? Có được xem doanh thu không? **Kiểm soát truy cập hỏng** là rủi ro số 1 của OWASP ([G8.01](01-owasp.md)), vì phân quyền thường bị quên ở một endpoint nào đó.

## 1. RBAC — phân quyền theo vai trò

Người dùng có **vai trò**; vai trò có **quyền**.

| Vai trò | Quyền |
|---|---|
| `CUSTOMER` | Xem sự kiện, giữ ghế, xác nhận/hủy **booking của mình** |
| `ORGANIZER` | Tạo/sửa sự kiện **của mình**, xem báo cáo **sự kiện của mình** |
| `ADMIN` | Mọi thứ, quản lý người dùng |

```java
@PreAuthorize("hasRole('ORGANIZER')")
@PostMapping("/events")
EventResponse create(@RequestBody CreateEventRequest req) { ... }
```

- ✅ Đơn giản, dễ hiểu, dễ kiểm toán.
- ❌ Không diễn tả được "**của mình**". Vai trò bùng nổ nếu cố nhét điều kiện vào (`ORGANIZER_EVENT_42`...).

## 2. Kiểm tra theo tài nguyên (ownership)

Phần lớn lỗi thật nằm ở đây: vai trò đúng nhưng **tài nguyên không phải của bạn**.

```java
public void cancel(BookingId id, CustomerId current) {
  Booking booking = bookings.findById(id)
      .filter(b -> b.customerId().equals(current))
      .orElseThrow(() -> new NotFoundException(id));   // không tiết lộ tồn tại
  booking.cancel(clock.instant());
}
```

Kiểm tra quyền sở hữu nằm ở **tầng application** (use case), nơi có cả người dùng hiện tại và tài nguyên. Không chỉ ở controller (dễ bị bỏ qua khi có đường vào mới như message queue, CLI admin).

## 3. ABAC — phân quyền theo thuộc tính

Quyết định dựa trên **thuộc tính** của người dùng, tài nguyên, hành động, ngữ cảnh:
```
CHO PHÉP hủy booking NẾU
  user.id == booking.customerId
  VÀ booking.status == CONFIRMED
  VÀ event.startsAt - now > 48 giờ
```
- ✅ Diễn tả được chính sách phức tạp.
- ❌ Khó kiểm toán ("ai có thể làm X?" khó trả lời).
- Thường kết hợp: RBAC cho quyền thô + kiểm tra thuộc tính/sở hữu cho quyền chi tiết.

Một số quy tắc ở đây là **nghiệp vụ** (48 giờ) → nằm trong domain (`Booking.cancel`). Quy tắc **ai** được làm (chủ booking) → tầng application. Phân biệt hai loại giúp code rõ ràng.

**ReBAC** (theo quan hệ, kiểu Google Zanzibar, OpenFGA): "người dùng là thành viên của đội tổ chức sự kiện X" — dùng khi quan hệ phức tạp (chia sẻ, nhóm, tổ chức).

## 4. Nguyên tắc

- **Mặc định từ chối**: endpoint mới không có quy tắc → bị chặn, không phải mở toang.
  ```java
  http.authorizeHttpRequests(a -> a
      .requestMatchers(GET, "/events/**").permitAll()
      .requestMatchers("/actuator/health/**").permitAll()
      .anyRequest().authenticated());     // mọi thứ còn lại cần đăng nhập
  ```
- **Quyền tối thiểu**: người dùng, service, DB user, IAM role ([G6.04](../gd6-devops/04-cloud.md)) chỉ có quyền cần thiết. App dùng DB user không có quyền `DROP TABLE`.
- **Kiểm tra ở server, ở mọi đường vào**: REST, message consumer, job, CLI admin.
- **Không tin dữ liệu phân quyền từ client**: `customerId` lấy từ token, **không** từ body request.
- **Log** các lần bị từ chối và thay đổi quyền (A09).

## 5. Test phân quyền

Ma trận vai trò × endpoint × chủ sở hữu, giống ma trận chuyển trạng thái ghế:

| Endpoint | Ẩn danh | Khách (chủ) | Khách (khác) | Organizer | Admin |
|---|---|---|---|---|---|
| `GET /events` | 200 | 200 | 200 | 200 | 200 |
| `POST /events` | 401 | 403 | 403 | 201 | 201 |
| `DELETE /bookings/{id}` | 401 | 204 | **404** | 403 | 204 |

Viết test tham số hóa cho cả bảng ([G5.01](../gd5-kiem-thu/01-unit-test.md)): bảng này là **đặc tả** phân quyền.

## Trong TicketHub (M7)

- Vai trò từ Keycloak trong JWT; Spring Security ánh xạ sang `ROLE_*`.
- Kiểm tra sở hữu trong use case (`CancelBooking`, `ViewSalesReport`).
- `customerId` luôn lấy từ token.
- Test ma trận phân quyền cho mọi endpoint.
- DB user của app không có quyền DDL; migration chạy bằng user riêng.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Chỉ kiểm tra vai trò, quên kiểm tra sở hữu | Kiểm tra sở hữu trong use case |
| Lấy `customerId` từ body | Từ token |
| Endpoint mới mặc định mở | `anyRequest().authenticated()` hoặc `denyAll()` |
| Phân quyền chỉ ở controller REST | Ở tầng application, mọi đường vào |
| Trả 403 làm lộ tài nguyên tồn tại | 404 cho tài nguyên không thuộc về bạn |

## Tóm tắt

- RBAC: vai trò → quyền; đơn giản nhưng không diễn tả "của mình".
- Kiểm tra sở hữu tài nguyên ở tầng application; ABAC cho chính sách theo thuộc tính.
- Mặc định từ chối, quyền tối thiểu, kiểm tra ở mọi đường vào, không tin client.
- Test phân quyền như một ma trận.

## Bài tập

1. Thêm vai trò `STAFF` (nhân viên soát vé tại cửa): được đánh dấu vé đã sử dụng cho sự kiện **được phân công**. Mô hình hóa thế nào?
2. Tìm lỗi: `POST /bookings/{id}/cancel` với body `{"customerId": 77}`.
3. Vì sao DB user của ứng dụng không nên có quyền `DROP TABLE`?

<details>
<summary>Xem đáp án</summary>

1. Vai trò `STAFF` (RBAC) + bảng phân công `staff_assignments(staff_id, event_id)`; use case `CheckInTicket` kiểm tra `assignments.exists(current, ticket.eventId())`. Có thể dùng ReBAC nếu quan hệ phức tạp hơn.
2. `customerId` lấy từ body → ai cũng hủy được booking của người khác bằng cách gửi ID của họ. Lấy từ token.
3. Quyền tối thiểu: nếu có SQL injection hoặc bug, thiệt hại bị giới hạn (đọc/ghi dữ liệu, không xóa được cấu trúc). Migration dùng user riêng có quyền DDL, chỉ chạy trong pipeline.

</details>

## Đọc thêm

- OWASP Authorization Cheat Sheet
- Spring Security docs: "Authorization"
- openfga.dev (ReBAC)
