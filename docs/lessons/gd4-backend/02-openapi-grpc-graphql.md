# G4.02 — OpenAPI, API-first, gRPC, GraphQL, webhook

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: M3 · Roadmap: GĐ4 "OpenAPI/Swagger, API-first, gRPC, GraphQL, webhook"

## Vì sao cần?

REST không phải lựa chọn duy nhất, và tài liệu API viết tay luôn lỗi thời. Bài này giúp bạn: (1) mô tả API bằng **đặc tả máy đọc được**; (2) biết khi nào dùng **gRPC**, **GraphQL**, **webhook** thay cho REST.

## 1. OpenAPI

**OpenAPI** (trước đây là Swagger) = file YAML/JSON mô tả đầy đủ API: endpoint, tham số, schema request/response, lỗi, xác thực.

```yaml
openapi: 3.1.0
info: { title: TicketHub API, version: 1.0.0 }
paths:
  /events/{eventId}/holds:
    post:
      summary: Giữ ghế
      parameters:
        - { name: eventId, in: path, required: true, schema: { type: string } }
      requestBody:
        required: true
        content:
          application/json:
            schema: { $ref: '#/components/schemas/HoldRequest' }
      responses:
        '201': { description: Đã giữ, content: { application/json: { schema: { $ref: '#/components/schemas/Hold' } } } }
        '409': { description: Ghế không còn trống, content: { application/problem+json: { schema: { $ref: '#/components/schemas/Problem' } } } }
components:
  schemas:
    HoldRequest:
      type: object
      required: [seats]
      properties:
        seats: { type: array, items: { type: string, pattern: '^[A-Z][1-9][0-9]?$' }, minItems: 1, maxItems: 8 }
        ttlSeconds: { type: integer, minimum: 60, maximum: 900, default: 600 }
```

Từ một file này có thể:
- sinh **trang tài liệu** tương tác (Swagger UI, Redoc);
- sinh **code client** (TypeScript, Kotlin...) và **server stub**;
- **validate** request tự động;
- làm **contract test** ([G5.04](../gd5-kiem-thu/04-e2e-contract-load.md));
- **lint** API (Spectral) để giữ quy ước.

## 2. Code-first và API-first

| | Code-first | API-first (design-first) |
|---|---|---|
| Cách làm | Viết controller, thư viện (springdoc-openapi) **sinh** OpenAPI | Viết OpenAPI **trước**, review với client, rồi mới code |
| Ưu | Nhanh, luôn khớp với code | Client và server làm song song; API được thiết kế có chủ đích |
| Nhược | API là "sản phẩm phụ" của code, dễ lộ chi tiết nội bộ | Cần kỷ luật giữ code khớp đặc tả |

TicketHub M3: **API-first** cho các endpoint chính (thiết kế ở M2, review như design doc), dùng springdoc để kiểm tra code khớp đặc tả.

## 3. gRPC

Framework RPC của Google: định nghĩa service bằng **Protocol Buffers**, truyền **nhị phân** trên **HTTP/2**.

```protobuf
service Inventory {
  rpc HoldSeats(HoldSeatsRequest) returns (HoldSeatsResponse);
  rpc WatchSeatMap(EventId) returns (stream SeatChange);   // server streaming
}
message HoldSeatsRequest { string event_id = 1; repeated string seats = 2; int32 ttl_seconds = 3; }
```

| Ưu | Nhược |
|---|---|
| Nhanh, gọn (nhị phân), kiểu chặt | Trình duyệt không gọi trực tiếp được (cần gRPC-Web/proxy) |
| Sinh code client/server nhiều ngôn ngữ | Khó debug bằng mắt (không phải JSON) |
| Streaming hai chiều | Ít công cụ phổ thông (curl...) |

Dùng cho: **giao tiếp nội bộ giữa các service**, nơi hiệu năng và hợp đồng chặt quan trọng.

## 4. GraphQL

Client **tự chọn** dữ liệu cần lấy trong một request:

```graphql
query {
  event(id: "42") {
    name
    startsAt
    seats(status: AVAILABLE) { code zone { name price } }
  }
}
```

| Ưu | Nhược |
|---|---|
| Không over-fetching (lấy thừa) hay under-fetching (phải gọi nhiều lần) | Cache HTTP khó hơn (thường POST một endpoint) |
| Một endpoint, schema có kiểu, tự sinh tài liệu | Truy vấn lồng sâu có thể rất nặng → cần giới hạn độ sâu/độ phức tạp |
| Hợp với nhiều client có nhu cầu khác nhau (web, mobile) | Lỗi N+1 query nếu không dùng DataLoader |

Dùng cho: backend phục vụ **nhiều loại giao diện** với nhu cầu dữ liệu đa dạng.

## 5. Webhook

API ngược chiều: **server của họ gọi vào server của bạn** khi có sự kiện.

Ví dụ: cổng thanh toán gọi `POST https://api.tickethub.example/webhooks/payments` khi giao dịch thành công.

Điều bắt buộc khi **nhận** webhook:
- **Xác thực chữ ký** (HMAC với secret chung) → không ai giả mạo được ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).
- **Idempotent**: nhà cung cấp có thể gửi lại cùng sự kiện nhiều lần ([G4.12](12-idempotency-retry.md)).
- Trả `2xx` **nhanh**, xử lý nặng ở background ([G4.11](11-message-queue.md)).
- Chấp nhận **sai thứ tự**: "refunded" có thể đến trước "succeeded".

## 6. Chọn gì?

| Tình huống | Chọn |
|---|---|
| API công khai, client đa dạng, trình duyệt | **REST + OpenAPI** |
| Service nội bộ gọi nhau, cần nhanh, streaming | **gRPC** |
| Nhiều giao diện với nhu cầu dữ liệu rất khác nhau | **GraphQL** |
| Thông báo sự kiện cho hệ thống bên ngoài | **Webhook** |
| Cập nhật thời gian thực tới trình duyệt | WebSocket / SSE ([G0.16](../gd0-nen-tang/16-mang-may-tinh.md)) |

TicketHub: REST + OpenAPI cho API công khai; webhook nhận kết quả thanh toán; (M8, tùy chọn) gRPC nếu tách `inventory` thành service riêng.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Tài liệu API viết tay trong Word | OpenAPI trong repo |
| Đặc tả và code lệch nhau | Contract test, sinh/kiểm tra tự động trong CI |
| Nhận webhook không kiểm chữ ký | Luôn xác thực HMAC |
| Chọn GraphQL/gRPC vì "mới" | Chọn theo nhu cầu client |

## Tóm tắt

- OpenAPI: đặc tả máy đọc được → tài liệu, code, validate, contract test.
- API-first: thiết kế hợp đồng trước, code sau.
- gRPC cho nội bộ hiệu năng cao; GraphQL cho client đa dạng; webhook cho sự kiện từ hệ thống ngoài.

## Bài tập

1. Viết OpenAPI cho `GET /events/{eventId}/seats` trả danh sách `{code, status}`.
2. Liệt kê 4 việc phải làm khi nhận webhook thanh toán.
3. Viết truy vấn GraphQL lấy tên sự kiện và số ghế còn trống, không lấy gì khác.

<details>
<summary>Xem đáp án</summary>

1. ```yaml
   /events/{eventId}/seats:
     get:
       parameters: [{ name: eventId, in: path, required: true, schema: { type: string } }]
       responses:
         '200':
           description: Sơ đồ ghế
           content:
             application/json:
               schema:
                 type: array
                 items:
                   type: object
                   properties:
                     code: { type: string, example: A1 }
                     status: { type: string, enum: [AVAILABLE, HELD, BOOKED] }
         '404': { description: Không có sự kiện }
   ```
2. Xác thực chữ ký; kiểm tra trùng (idempotent theo event ID của nhà cung cấp); trả 2xx nhanh và đưa vào hàng đợi; xử lý được sai thứ tự (dựa trên trạng thái hiện tại, không giả định thứ tự).
3. `query { event(id: "42") { name availableSeatCount } }`

</details>

## Đọc thêm

- spec.openapis.org; swagger.io/tools
- grpc.io/docs; protobuf.dev
- graphql.org/learn
- Stripe docs: "Webhooks" (ví dụ thực tế rất tốt)
