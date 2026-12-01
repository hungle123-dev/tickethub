# G4.01 — Thiết kế REST API

> Mức: 🟡 · Đọc trong: 45 phút · Học trước: M3 · Roadmap: GĐ4 "REST: resource, method, status code, versioning, pagination"

## Vì sao cần?

API là **hợp đồng** giữa backend và mọi client (web, mobile, đối tác). Code bên trong sửa thoải mái; **API đã công bố thì rất khó sửa** vì client đang dùng nó. Thiết kế API tốt ngay từ đầu tiết kiệm hàng tháng làm việc sau này.

Cần nắm trước: HTTP method, status code, header ([G0.16](../gd0-nen-tang/16-mang-may-tinh.md)).

## 1. Tài nguyên (resource) là danh từ

REST xoay quanh **tài nguyên**, định danh bằng URL. Hành động thể hiện bằng **HTTP method**, không phải bằng động từ trong URL.

| ❌ | ✅ |
|---|---|
| `POST /createEvent` | `POST /events` |
| `GET /getEventById?id=42` | `GET /events/42` |
| `POST /events/42/deleteEvent` | `DELETE /events/42` |

Quy ước: danh từ **số nhiều**, chữ thường, nối bằng `-`; lồng nhau cho quan hệ sở hữu, **tối đa 2 cấp**.

## 2. API của TicketHub (M3)

| Method + URL | Ý nghĩa | Thành công |
|---|---|---|
| `POST /events` | Tạo sự kiện | `201 Created` + `Location: /events/42` |
| `GET /events?search=ro&from=2027-03-01` | Tìm sự kiện | `200` |
| `GET /events/42` | Xem sự kiện | `200` |
| `GET /events/42/seats` | Sơ đồ ghế | `200` |
| `POST /events/42/holds` | Giữ ghế | `201` |
| `DELETE /holds/h-123` | Nhả ghế đang giữ | `204 No Content` |
| `POST /bookings` (body: `holdId`) | Xác nhận đặt vé từ hold | `201` |
| `GET /bookings/b-9` | Xem booking | `200` |
| `POST /bookings/b-9/cancellation` | Hủy booking | `200` |

**Hành động không vừa CRUD** (hủy, xác nhận, hoàn tiền): biến hành động thành **tài nguyên** (`/cancellation`, `/refunds`) hoặc chấp nhận một sub-resource dạng động từ (`POST /bookings/b-9:cancel`). Chọn một kiểu và nhất quán.

## 3. Method: an toàn và idempotent

| Method | An toàn (không đổi dữ liệu) | Idempotent (gọi N lần = gọi 1 lần) |
|---|---|---|
| GET | ✅ | ✅ |
| PUT (thay thế toàn bộ) | ❌ | ✅ |
| DELETE | ❌ | ✅ |
| PATCH (sửa một phần) | ❌ | Không bắt buộc |
| POST (tạo, hành động) | ❌ | ❌ |

Idempotent quan trọng vì **mạng có thể lỗi**: client không nhận được phản hồi sẽ gửi lại. `POST /bookings` gửi hai lần có thể tạo **hai booking** → cần **Idempotency-Key** ([G4.12](12-idempotency-retry.md)).

## 4. Status code và lỗi

| Tình huống | Code |
|---|---|
| Body sai định dạng, thiếu trường | `400 Bad Request` |
| Chưa đăng nhập | `401 Unauthorized` |
| Đăng nhập rồi nhưng không có quyền | `403 Forbidden` |
| Không có sự kiện 42 | `404 Not Found` |
| **Ghế đã có người giữ** / hold đã hết hạn | `409 Conflict` |
| Dữ liệu đúng định dạng nhưng sai nghiệp vụ (giữ 20 ghế, tối đa 8) | `422 Unprocessable Content` |
| Gọi quá nhiều | `429 Too Many Requests` |
| Lỗi không lường trước | `500` (không lộ stack trace!) |

Định dạng lỗi thống nhất: **RFC 9457 Problem Details**:
```json
{
  "type": "https://tickethub.example/errors/seat-not-available",
  "title": "Ghế không còn trống",
  "status": 409,
  "detail": "Ghế A1 đang được giữ bởi người khác",
  "instance": "/events/42/holds",
  "seat": "A1"
}
```

Ánh xạ lỗi domain → HTTP ở **một chỗ** (Spring: `@RestControllerAdvice`): `SeatNotAvailableException` → 409, `InvalidInputException` → 400/422. Domain không biết HTTP ([G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)).

## 5. Request/response

```http
POST /events/42/holds
Content-Type: application/json

{ "seats": ["A1", "A2"], "ttlSeconds": 600 }
```
```http
HTTP/1.1 201 Created
Location: /holds/h-123

{ "id": "h-123", "seats": ["A1", "A2"], "expiresAt": "2027-03-01T12:10:00Z", "total": { "amount": "1000000", "currency": "VND" } }
```

Quy ước:
- JSON `camelCase`, nhất quán.
- Thời gian: **ISO-8601 UTC** (`...Z`).
- Tiền: **chuỗi** hoặc số nguyên đơn vị nhỏ nhất + mã tiền tệ; không dùng số thực.
- **DTO riêng** cho API, không trả thẳng entity domain: API ổn định ngay cả khi domain đổi, và không lộ trường nội bộ.

## 6. Phân trang, lọc, sắp xếp

```
GET /events?status=ON_SALE&sort=startsAt,asc&limit=20&cursor=eyJpZCI6NDJ9
```

| Kiểu | Ví dụ | Ưu | Nhược |
|---|---|---|---|
| Offset | `?page=3&size=20` | Đơn giản, nhảy trang được | Chậm khi offset lớn; trùng/sót khi dữ liệu thay đổi |
| **Cursor** (keyset) | `?cursor=...&limit=20` | Nhanh, ổn định | Không nhảy tới trang bất kỳ |

Luôn có **giới hạn tối đa** (`limit ≤ 100`), tránh một request kéo cả triệu dòng.

## 7. Versioning

Thay đổi **phá vỡ** (đổi tên trường, xóa trường, đổi ý nghĩa) cần phiên bản mới:
- URL: `/v1/events` (phổ biến, rõ ràng).
- Header: `Accept: application/vnd.tickethub.v2+json`.

Thay đổi **không phá vỡ** (thêm trường mới, thêm endpoint) → không cần version mới. Client phải **bỏ qua trường lạ**.

## 8. Khác

- **HATEOAS**: response kèm link tới hành động tiếp theo. Ít dùng thực tế; biết khái niệm là đủ.
- **Caching**: `ETag`, `Cache-Control` cho GET ([G4.10](10-caching-redis.md)).
- **Bảo mật**: HTTPS, xác thực, rate limit, validate input ([G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Động từ trong URL | Danh từ + method |
| Luôn trả 200, lỗi để trong body | Status code đúng |
| Trả entity JPA thẳng ra ngoài | DTO |
| Lộ stack trace trong lỗi 500 | Problem Details chung chung, log chi tiết ở server |
| `GET` có tác dụng phụ | GET phải an toàn |
| Không giới hạn kích thước trang | `limit` tối đa |

## Tóm tắt

- URL là danh từ (tài nguyên), method là hành động.
- Status code đúng nghĩa; 409 cho xung đột trạng thái; lỗi theo Problem Details.
- DTO riêng, JSON nhất quán, thời gian UTC, tiền không dùng số thực.
- Phân trang có giới hạn; version khi thay đổi phá vỡ; POST cần idempotency key.

## Bài tập

1. Thiết kế endpoint cho: (a) xem các hold đang hoạt động của tôi; (b) tham gia hàng chờ của sự kiện 42; (c) gia hạn hold thêm 5 phút.
2. Status code cho: (a) xác nhận hold đã hết hạn; (b) `ttlSeconds = -5`; (c) xóa sự kiện không phải của mình.
3. Viết Problem Details cho lỗi "giữ quá 8 ghế".
4. Thêm trường `subtitle` vào response sự kiện có cần tăng version không? Đổi tên `startsAt` thành `startTime` thì sao?

<details>
<summary>Xem đáp án</summary>

1. (a) `GET /me/holds?status=ACTIVE`; (b) `POST /events/42/waitlist-entries`; (c) `POST /holds/h-123/extensions` (body `{"seconds": 300}`) hoặc `PATCH /holds/h-123` với `expiresAt` mới.
2. (a) `409 Conflict` (hoặc `410 Gone`); (b) `400` hoặc `422`; (c) `403 Forbidden` (hoặc `404` nếu không muốn lộ sự tồn tại).
3. ```json
   { "type": "https://tickethub.example/errors/too-many-seats", "title": "Quá số ghế cho phép",
     "status": 422, "detail": "Mỗi lần chỉ giữ tối đa 8 ghế, bạn chọn 12", "max": 8, "requested": 12 }
   ```
4. Thêm `subtitle`: **không** (không phá vỡ). Đổi tên `startsAt`: **có**, client cũ sẽ hỏng; hoặc giữ cả hai trường một thời gian rồi bỏ dần (deprecation).

</details>

## Đọc thêm

- Microsoft REST API Guidelines; Google API Design Guide (cloud.google.com/apis/design)
- RFC 9110 (HTTP Semantics), RFC 9457 (Problem Details)
- *API Design Patterns* (JJ Geewax)
