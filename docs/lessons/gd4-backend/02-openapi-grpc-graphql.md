# G4.02 — OpenAPI, API-first, gRPC, GraphQL, webhook

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2 giờ · Áp dụng M3: 1 buổi viết spec |
| **Cần biết trước** | [G4.01 REST API](01-rest-api.md) (bắt buộc: bài này viết tiếp các quyết định ở đó) · [G0.16 Mạng](../gd0-nen-tang/16-mang-may-tinh.md) (HTTP/2) · [G4.12 Idempotency](12-idempotency-retry.md) |
| **Dùng cho** | **M3** sản phẩm "OpenAPI spec" · M7 webhook thanh toán có chữ ký · M8 tách service (gRPC nếu cần) |
| **Roadmap** | GĐ4 — API: "OpenAPI/Swagger; API-first design; Giới thiệu gRPC, GraphQL, Webhook" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Đọc và viết** đặc tả OpenAPI 3.1 cho một endpoint thật của TicketHub (`POST /events/{eventId}/holds`), giải thích được từng khối.
2. **Mô tả** quy trình API-first từ thiết kế tới contract test, và **chỉ ra** bằng ví dụ thật vì sao spec sinh tự động từ code (code-first) thường thiếu thông tin.
3. **Tính tay** các byte mà Protocol Buffers sinh ra cho một message nhỏ, và từ đó **suy ra** các quy tắc tiến hóa schema của gRPC.
4. **Giải thích** GraphQL thực thi một truy vấn thế nào, **đếm** số truy vấn database của lỗi N+1 và cách batching sửa nó.
5. **Viết** hàm xác thực webhook bằng HMAC có chống gửi lại (replay), và liệt kê các việc bắt buộc khi nhận webhook.
6. **Chọn** REST, gRPC, GraphQL hay webhook cho từng tình huống của TicketHub, có lý do và có đánh đổi.

## Bản đồ bài học

```
 1. Bài toán: hợp đồng nằm ở đâu? ──► 2. OpenAPI là gì ──► 3. Spec thật cho POST holds
                                                                    │
 6. gRPC (protobuf, HTTP/2) ◄── 5. API-first vs code-first ◄── 4. Spec sinh ra được gì
        │
        ▼
 7. GraphQL (resolver, N+1) ──► 8. Webhook (HMAC, replay) ──► 9. Chọn công cụ nào
                                                                    │
 14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄── 10–11. Luyện tập, áp dụng M3
```

---

## 1. Bài toán: hợp đồng API nằm ở đâu?

### 1.1. Tình huống

M3, bạn làm backend. Một người bạn nhận làm app mobile cho TicketHub (hoặc chính bạn ba tháng sau, khi đã quên hết). Hai bên thống nhất API qua một trang wiki:

> `POST /v1/events/{id}/holds` — body `{seats}`, trả về `{id, seats, expireAt}`

Bạn code xong, trả về `expiresAt` (có chữ **s**), vì đó là tên trong class diagram. Wiki ghi `expireAt`. App đọc `expireAt`, nhận `undefined`, đồng hồ đếm ngược hiện "NaN:NaN". Không ai sai cố ý: wiki viết từ tuần trước, code đổi tuần này.

Thêm vài chuyện quen thuộc:

- Wiki không ghi lỗi `409` có những trường gì, nên app chỉ hiện "Có lỗi xảy ra".
- App phải chờ backend xong mới thử được, vì không có gì để gọi.
- Ba tháng sau, không ai chắc wiki còn đúng không.

### 1.2. Cách ngây thơ và vì sao hỏng

Cách ngây thơ là **tài liệu viết tay** (wiki, Word, comment trong code). Nó hỏng vì một lý do gốc: **không có gì buộc tài liệu và code khớp nhau**. Tài liệu chỉ là chữ cho người đọc; máy không kiểm tra được, không sinh được code, không chạy thử được.

### 1.3. Ví dụ đời thường: bản vẽ kỹ thuật của ngôi nhà

Xây nhà, thợ điện và thợ nước làm **song song** theo cùng một bản vẽ: ổ cắm ở đâu, ống nước đi đường nào. Khi nghiệm thu, người ta đối chiếu ngôi nhà với bản vẽ. Bản vẽ có ký hiệu chuẩn mà mọi thợ đều đọc được.

| Xây nhà | API |
|---|---|
| Bản vẽ kỹ thuật theo ký hiệu chuẩn | Đặc tả **OpenAPI** (máy đọc được) |
| Vẽ xong, chủ nhà duyệt rồi mới xây | **API-first**: viết spec, review, rồi mới code |
| Thợ điện, thợ nước làm song song | Backend và app làm song song (app dùng **mock** sinh từ spec) |
| Nghiệm thu đối chiếu với bản vẽ | **Contract test**: kiểm tra API thật khớp spec |
| Vẽ lại bản vẽ từ ngôi nhà đã xây | **Code-first**: sinh spec từ code (được, nhưng thường thiếu chi tiết) |

---

## 2. OpenAPI là gì

### 2.1. Định nghĩa và lịch sử ngắn

**OpenAPI Specification (OAS)** là một chuẩn mô tả HTTP API bằng một file YAML hoặc JSON: có những endpoint nào, nhận tham số gì, body hình dạng ra sao, trả về những status code nào với body gì, xác thực thế nào.

- Ban đầu tên là **Swagger** (khoảng 2011). Năm 2015, đặc tả được trao cho **OpenAPI Initiative** thuộc Linux Foundation và đổi tên.
- **OpenAPI 3.0** (2017) là phiên bản được hỗ trợ rộng nhất trong nhiều năm.
- **OpenAPI 3.1** (2021) dùng **JSON Schema 2020-12** cho phần schema. Đây là phiên bản TicketHub chọn: công cụ hiện đại đều hỗ trợ, và schema viết theo chuẩn JSON Schema chung.
- **OpenAPI 3.2** (2025) đã phát hành, nhưng công cụ chưa theo kịp bằng 3.1.
- Ngày nay "Swagger" là tên **bộ công cụ** của SmartBear (Swagger UI, Swagger Editor), không phải tên đặc tả.

### 2.2. Bộ khung của một file OpenAPI

```
openapi: 3.1.0            ← phiên bản ĐẶC TẢ OpenAPI (không phải phiên bản API của bạn)
info                      ← tên API, phiên bản API của bạn (1.0.0), mô tả
servers                   ← URL gốc, ví dụ https://api.tickethub.example/v1
paths                     ← mỗi đường dẫn → các operation (get, post, delete...)
  /events/{eventId}/holds
    post
      parameters          ← tham số path, query, header
      requestBody         ← body gửi lên
      responses           ← theo từng status code: header + body trả về
components                ← các mảnh dùng lại, tham chiếu bằng $ref
  schemas                 ← hình dạng dữ liệu (HoldRequest, Hold, Problem...)
  parameters              ← tham số dùng chung (EventId, Idempotency-Key)
  responses               ← response dùng chung (BadRequest, NotFound...)
  securitySchemes         ← cách xác thực (M7: bearer JWT)
```

`$ref: '#/components/schemas/Hold'` nghĩa là "lấy định nghĩa ở đường dẫn này trong cùng file". Nó giống như gọi một hàm thay vì chép lại code: sửa `Hold` một chỗ, mọi nơi dùng nó cập nhật theo.

---

## 3. Spec thật cho `POST /events/{eventId}/holds`

Đây là đặc tả đầy đủ cho endpoint giữ ghế, viết theo đúng các quyết định ở [G4.01](01-rest-api.md). File này đã được kiểm tra cú pháp YAML và mọi `$ref` đều trỏ tới định nghĩa có thật.

```yaml
openapi: 3.1.0
info:
  title: TicketHub API
  version: 1.0.0
  description: API công khai của TicketHub (mốc M3).
servers:
  - url: https://api.tickethub.example/v1
tags:
  - name: holds
    description: Giữ ghế có thời hạn
paths:
  /events/{eventId}/holds:
    post:
      operationId: createHold
      summary: Giữ một hoặc nhiều ghế (tất cả hoặc không)
      description: |
        Giữ các ghế trong `seats` cho khách hàng trong 10 phút.
        Nếu một ghế không trống thì không giữ ghế nào (409).
      tags: [holds]
      parameters:
        - $ref: '#/components/parameters/EventId'
        - $ref: '#/components/parameters/IdempotencyKey'
      requestBody:
        required: true
        content:
          application/json:
            schema:
              $ref: '#/components/schemas/HoldRequest'
            example:
              customerId: u1
              seats: [A1, A2]
      responses:
        '201':
          description: Đã giữ ghế
          headers:
            Location:
              description: Địa chỉ của lần giữ vừa tạo
              schema:
                type: string
                examples: [/v1/holds/h-123]
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/Hold'
        '400':
          $ref: '#/components/responses/BadRequest'
        '404':
          $ref: '#/components/responses/NotFound'
        '409':
          description: Ghế không còn trống
          content:
            application/problem+json:
              schema:
                $ref: '#/components/schemas/SeatNotAvailableProblem'
              example:
                type: https://tickethub.example/problems/seat-not-available
                title: Ghế không còn trống
                status: 409
                detail: 'Ghế A2 không còn trống (trạng thái: HELD)'
                instance: /v1/events/42/holds
                seat: A2
                seatStatus: HELD
        '422':
          $ref: '#/components/responses/UnprocessableContent'
components:
  parameters:
    EventId:
      name: eventId
      in: path
      required: true
      schema:
        type: string
        examples: ['42']
    IdempotencyKey:
      name: Idempotency-Key
      in: header
      required: false
      description: Khóa do client sinh (UUID) để gửi lại an toàn khi mất phản hồi.
      schema:
        type: string
        maxLength: 255
  schemas:
    SeatCode:
      type: string
      pattern: '^[A-Z][1-9][0-9]?$'
      examples: [A1, B12]
    HoldRequest:
      type: object
      additionalProperties: false
      required: [customerId, seats]
      properties:
        customerId:
          type: string
          description: Tạm thời ở M3; từ M7 lấy từ access token.
        seats:
          type: array
          minItems: 1
          maxItems: 8
          uniqueItems: true
          items:
            $ref: '#/components/schemas/SeatCode'
    Hold:
      type: object
      required: [id, eventId, seats, status, expiresAt]
      properties:
        id:
          type: string
          examples: [h-123]
        eventId:
          type: string
        seats:
          type: array
          items:
            $ref: '#/components/schemas/SeatCode'
        status:
          type: string
          enum: [ACTIVE, CONFIRMED, EXPIRED]
        expiresAt:
          type: string
          format: date-time
          examples: ['2027-03-01T13:10:00Z']
    Problem:
      type: object
      description: RFC 9457 Problem Details
      required: [type, title, status]
      properties:
        type:
          type: string
          format: uri-reference
        title:
          type: string
        status:
          type: integer
          minimum: 400
          maximum: 599
        detail:
          type: string
        instance:
          type: string
          format: uri-reference
    SeatNotAvailableProblem:
      allOf:
        - $ref: '#/components/schemas/Problem'
        - type: object
          properties:
            seat:
              $ref: '#/components/schemas/SeatCode'
            seatStatus:
              type: string
              enum: [HELD, BOOKED]
  responses:
    BadRequest:
      description: Body sai hình dạng (JSON hỏng, thiếu trường, sai kiểu)
      content:
        application/problem+json:
          schema:
            $ref: '#/components/schemas/Problem'
    NotFound:
      description: Không tìm thấy sự kiện
      content:
        application/problem+json:
          schema:
            $ref: '#/components/schemas/Problem'
    UnprocessableContent:
      description: Đúng hình dạng nhưng giá trị không hợp lệ (ví dụ ghế ngoài sơ đồ)
      content:
        application/problem+json:
          schema:
            $ref: '#/components/schemas/Problem'
```

### 3.1. Đọc từng khối, đối chiếu với quyết định ở G4.01

| Chỗ trong spec | Quyết định ở G4.01 nó ghi lại |
|---|---|
| `servers.url` kết thúc bằng `/v1`, nên `paths` không cần `/v1` | Versioning trong URL từ ngày đầu |
| `operationId: createHold` | Tên ổn định cho operation. Công cụ sinh code dùng nó làm tên hàm (`api.createHold(...)`) |
| `parameters` có `Idempotency-Key` | `POST .../holds` phải gửi lại an toàn (mục 4.3 của G4.01). Ở đây để `required: false` cho dễ thử ở M3; khi có client thật thì đổi thành `true` (đó là một thay đổi phá vỡ, nên làm trước khi công bố) |
| `'201'` có `headers.Location` | Tạo mới thì trả `201` kèm `Location` |
| `'409'` dùng `application/problem+json` và schema `SeatNotAvailableProblem` | Lỗi theo RFC 9457, có trường mở rộng `seat`, `seatStatus` |
| `SeatNotAvailableProblem` = `allOf` [`Problem`, thêm `seat`...] | "Kế thừa" trong JSON Schema: hợp lệ khi thỏa **tất cả** các schema trong danh sách |
| `400`, `404`, `422` dùng `$ref` tới `components/responses` | Mọi endpoint dùng chung một định nghĩa lỗi |
| `Hold.status` là `enum` | Liệt kê giá trị hiện có. Nhớ quy ước tolerant reader: client phải chịu được giá trị mới |
| `expiresAt` có `format: date-time` | Thời điểm ISO-8601 (RFC 3339) |

### 3.2. Ba chi tiết dễ bỏ qua

**`additionalProperties: false` chỉ đặt ở request, không đặt ở response.** Ở request, nó bắt lỗi chính tả của client: gửi `"seat"` thay vì `"seats"` sẽ bị từ chối thay vì lặng lẽ bị bỏ qua. Ở response thì **không** đặt, vì làm vậy là tuyên bố "response sẽ không bao giờ có thêm trường", tự trói tay mình khi muốn thêm trường sau này (G4.01, mục 9).

Có một cái bẫy đáng biết: Spring Boot cấu hình Jackson **mặc định bỏ qua trường lạ** khi đọc JSON. Nghĩa là spec nói "trường lạ bị từ chối" nhưng code thật lại chấp nhận. Spec và code lệch nhau mà không ai thấy, trừ khi có contract test (mục 5) hoặc bạn bật kiểm tra request theo spec.

**`pattern` của `SeatCode` chặt hơn domain.** `SeatCode.parse` trong code M0 chấp nhận `" a1 "` (nó `strip()` rồi `toUpperCase`), còn spec chỉ nhận `A1`. Đây là lựa chọn có chủ đích: **API công khai nên chặt**, để mọi client gửi cùng một dạng; sự dễ dãi của `parse` là để phục vụ người gõ lệnh CLI. Điều quan trọng là bạn **biết** hai bên khác nhau và ghi lại.

**`example` và `examples`.** Trong OpenAPI 3.1, bên trong một **schema** nên dùng `examples` (một mảng, theo JSON Schema); trường `example` cũ vẫn chạy nhưng đã bị khuyến cáo bỏ. Còn ở mức **media type** (cạnh `schema`) thì `example` vẫn là trường hợp lệ, như ví dụ của `409` ở trên.

> ✅ **Tự kiểm tra 3:** Một validator đọc spec này nhận body `{"customerId":"u1","seats":["A1","A1"]}`. Nó báo lỗi gì? Còn `{"customerId":"u1","seats":["a1"]}`?
> <details><summary>Đáp án</summary>Body đầu vi phạm <code>uniqueItems: true</code> (A1 lặp lại). Body sau vi phạm <code>pattern</code> của <code>SeatCode</code> (chữ thường). Cả hai bị chặn ở tầng kiểm tra spec, trước khi tới code của bạn, nên thành <code>400</code>.</details>

---

## 4. Một file spec sinh ra được những gì

Vì spec là dữ liệu máy đọc được, cả một hệ sinh thái công cụ dùng nó làm đầu vào. Các lệnh dưới đây là ví dụ thường gặp; chạy chúng cần cài công cụ (thường qua `npx` hoặc Docker), nên ở đây chỉ để bạn biết có những gì.

| Muốn làm gì | Công cụ ví dụ | Ví dụ lệnh |
|---|---|---|
| Trang tài liệu tương tác | Swagger UI, Redoc | Nhúng file spec vào trang |
| **Mock server**: trả response mẫu theo spec | Prism (Stoplight) | `prism mock openapi.yaml` |
| **Sinh code client** (TypeScript, Kotlin, Java...) | OpenAPI Generator | `openapi-generator-cli generate -i openapi.yaml -g typescript-fetch -o client` |
| **Lint**: kiểm tra quy ước (có `operationId`, lỗi dùng `problem+json`...) | Spectral, Redocly CLI | `spectral lint openapi.yaml` |
| **Phát hiện thay đổi phá vỡ** giữa hai phiên bản spec | oasdiff | `oasdiff breaking main.yaml branch.yaml` |
| Kiểm tra request/response thật khớp spec | Thư viện validator theo OpenAPI ở phía server hoặc trong test | Chạy trong test hoặc filter |

Hãy hình dung mock server chạy thế nào: Prism đọc spec, thấy `POST /events/{eventId}/holds` có response `201` với schema `Hold` (và có `examples`), nên khi app gọi tới, nó trả về một `Hold` mẫu hợp lệ. App mobile làm được màn hình giữ ghế **trước khi backend có một dòng code nào**. Đó là lợi ích "làm song song" ở mục 1.3.

---

## 5. API-first và code-first

### 5.1. Hai cách

| | Code-first | API-first (design-first) |
|---|---|---|
| Cách làm | Viết controller trước; thư viện (springdoc-openapi với Spring) **sinh** spec từ code | Viết spec trước, review với bên dùng API, rồi mới code |
| Ưu | Nhanh lúc đầu; spec luôn "khớp" với những gì code **khai báo** | Hai bên làm song song; API được thiết kế có chủ đích; review được trước khi tốn công code |
| Nhược | Spec là sản phẩm phụ, thường thiếu thông tin (xem 5.2); thiết kế API bị chi phối bởi cấu trúc code | Cần kỷ luật và công cụ để giữ code khớp spec |

### 5.2. Spec sinh từ code trông thế nào: một thí nghiệm thật

Bản Spring Boot thử nghiệm của bài [G4.03](03-spring-boot.md) có controller `POST /v1/events/{eventId}/holds` trả `201`, có `Location`, có xử lý lỗi `409`/`422` theo Problem Details. Thêm thư viện `springdoc-openapi` (phiên bản 2.8.17) và mở `/v3/api-docs.yaml`, đây là spec nó sinh ra, **không thêm annotation nào**:

```yaml
openapi: 3.1.0
info:
  title: OpenAPI definition
  version: v0
paths:
  /v1/events/{eventId}/holds:
    post:
      tags:
      - hold-controller
      operationId: create
      parameters:
      - name: eventId
        in: path
        required: true
        schema:
          type: string
      requestBody:
        content:
          application/json:
            schema:
              $ref: "#/components/schemas/HoldRequest"
        required: true
      responses:
        "200":
          description: OK
          content:
            '*/*':
              schema:
                $ref: "#/components/schemas/HoldResponse"
components:
  schemas:
    HoldRequest:
      type: object
      properties:
        customerId:
          type: string
          minLength: 1
        seats:
          type: array
          items:
            type: string
            minLength: 1
          maxItems: 8
          minItems: 0
      required:
      - customerId
      - seats
```

So với spec thiết kế ở mục 3, bản sinh tự động **sai hoặc thiếu** ở nhiều chỗ:

| Chỗ | Bản sinh từ code | Thực tế API làm gì |
|---|---|---|
| Status thành công | `"200"` | Trả `201` (thư viện không đọc được `ResponseEntity.created(...)` bên trong thân hàm) |
| Header `Location` | Không có | Có |
| Lỗi `409`, `422`, `400` | Không có | Có, dạng `application/problem+json` |
| Content type | `'*/*'` | `application/json` |
| `minItems` | `0` | Code có `@NotEmpty`, nên thực tế mảng rỗng bị từ chối. Ở đây `@Size(max = 8)` có `min` mặc định là 0 và bản sinh lấy con số đó |
| Mã ghế | Chuỗi bất kỳ | Phải đúng định dạng `A1` |
| Tên | `operationId: create`, tag `hold-controller` | Tên lấy từ tên method và class Java, đổi tên class là đổi hợp đồng |

Muốn bản sinh tự động đầy đủ, bạn phải thêm rất nhiều annotation (`@Operation`, `@ApiResponse`, `@Schema`...) vào controller. Lúc đó bạn **vẫn đang viết spec**, chỉ là viết rải rác trong code Java. Đây không phải lỗi của springdoc: thư viện chỉ thấy được những gì code **khai báo**, không thấy những gì code **làm**.

### 5.3. Quy trình API-first cho một endpoint của TicketHub

Đi từng bước, kèm trạng thái sau mỗi bước:

```
Bước 1  Viết/sửa docs/api/openapi.yaml trên nhánh feat/...
        Trạng thái: spec mới tồn tại, chưa có code.

Bước 2  Mở PR chỉ chứa spec. Người dùng API (bạn ở vai app mobile) review:
        "409 có trường seat không? expiresAt là UTC chứ?"
        Trạng thái: hợp đồng được chốt trước khi tốn công code.

Bước 3  CI chạy lint (quy ước của TicketHub) và kiểm tra thay đổi phá vỡ so với main.
        Trạng thái: không ai vô tình phá client.

Bước 4  Bật mock server từ spec. App làm song song.
        Trạng thái: app gọi được API "giả" đúng hợp đồng.

Bước 5  Viết controller, use case, domain (G4.03).
        Trạng thái: có API thật.

Bước 6  Contract test: gọi API thật, kiểm tra status, header, body khớp spec.
        Có thể thêm bước so spec sinh bởi springdoc với spec thiết kế.
        Trạng thái: code và spec được MÁY kiểm tra là khớp nhau, mỗi lần CI chạy.
```

Bước 6 là chỗ phân biệt API-first thật với "viết spec cho đẹp rồi bỏ đó". Không có bước này, spec lại thành wiki ở mục 1. Contract test chi tiết ở [G5.04](../gd5-kiem-thu/04-e2e-contract-load.md).

> 💬 **Nói thật:** bạn đang làm TicketHub một mình, nên "hai bên làm song song" chưa xảy ra. API-first vẫn đáng làm vì hai lý do: (1) viết spec buộc bạn **nghĩ hết các trường hợp lỗi** trước khi code, và (2) roadmap yêu cầu OpenAPI spec là sản phẩm của M3. Cái **chưa** đáng làm ở M3 là sinh code server từ spec: code sinh ra thường đi ngược kiến trúc phân tầng ([G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)) và bạn sẽ mất thời gian chống lại nó.

---

## 6. gRPC

### 6.1. Bài toán

Đến M8, roadmap tách **Payment** thành một service riêng. Service Booking gọi Payment hàng nghìn lần mỗi giây lúc mở bán. Với REST + JSON:

- Mỗi lần gọi phải gửi **tên trường dạng chữ** (`"eventId"`, `"ttlSeconds"`), rồi bên kia phân tích chuỗi JSON.
- Hợp đồng giữa hai service chỉ chặt khi có thêm OpenAPI và kỷ luật; trình biên dịch không giúp gì.
- Muốn "server đẩy dữ liệu liên tục" (ví dụ thay đổi sơ đồ ghế) thì REST không có sẵn.

### 6.2. Ví dụ đời thường: tờ khai có ô đánh số

Hai bên đã có **cùng một mẫu tờ khai in sẵn**, ô số 1 là mã sự kiện, ô số 2 là mã ghế, ô số 3 là thời hạn. Người gửi chỉ cần viết "ô 1: 42; ô 2: A1; ô 2: A2; ô 3: 600", không cần viết lại tên ô. Người nhận nhìn số ô là hiểu. Ngắn hơn nhiều, và không thể viết nhầm tên ô. Đó là ý tưởng của **Protocol Buffers**.

### 6.3. Định nghĩa service bằng `.proto`

**gRPC** là framework gọi hàm từ xa (RPC) do Google phát triển. Hợp đồng viết bằng **Protocol Buffers** (protobuf), truyền **nhị phân** trên **HTTP/2**. Từ file `.proto`, công cụ `protoc` sinh code client và server cho nhiều ngôn ngữ.

```protobuf
syntax = "proto3";

package tickethub.inventory.v1;

import "google/protobuf/timestamp.proto";

option java_package = "io.tickethub.inventory.v1";
option java_multiple_files = true;

service InventoryService {
  // Unary: một request, một response.
  rpc HoldSeats(HoldSeatsRequest) returns (HoldSeatsResponse);
  // Server streaming: một request, server đẩy nhiều message.
  rpc WatchSeatMap(WatchSeatMapRequest) returns (stream SeatChanged);
}

message HoldSeatsRequest {
  string event_id = 1;
  repeated string seats = 2;
  int32 ttl_seconds = 3;
}

message HoldSeatsResponse {
  string hold_id = 1;
  google.protobuf.Timestamp expires_at = 2;
}

message WatchSeatMapRequest {
  string event_id = 1;
}

enum SeatStatus {
  SEAT_STATUS_UNSPECIFIED = 0; // proto3: giá trị đầu tiên của enum phải là 0
  SEAT_STATUS_AVAILABLE = 1;
  SEAT_STATUS_HELD = 2;
  SEAT_STATUS_BOOKED = 3;
}

message SeatChanged {
  string seat = 1;
  SeatStatus status = 2;
}
```

Các con số `= 1`, `= 2` **không phải giá trị mặc định**. Chúng là **số hiệu trường** (field number), chính là "số ô" trong tờ khai. Mục 6.4 cho thấy vì sao chúng quan trọng hơn cả tên trường.

### 6.4. Bên trong: protobuf mã hóa thành byte thế nào

Lấy message `HoldSeatsRequest{event_id: "42", seats: ["A1", "A2"], ttl_seconds: 600}`. Protobuf ghi lần lượt từng trường dưới dạng **(thẻ, giá trị)**.

**Thẻ (tag)** = `(số hiệu trường << 3) | kiểu dây (wire type)`. Hai kiểu dây hay gặp: `0` là **varint** (số nguyên), `2` là **length-delimited** (chuỗi, bytes, message con: ghi độ dài trước rồi tới nội dung).

**Varint** là cách ghi số nguyên dùng ít byte cho số nhỏ: mỗi byte chứa 7 bit dữ liệu, bit cao nhất bằng 1 nghĩa là "còn byte nữa". Byte thấp được ghi trước.

Đi từng trường:

```
event_id = "42"      số hiệu 1, kiểu 2 → thẻ = (1<<3)|2 = 0x0A
                     độ dài 2 → 0x02;  '4' = 0x34, '2' = 0x32
                     → 0A 02 34 32

seats = "A1"         số hiệu 2, kiểu 2 → thẻ = (2<<3)|2 = 0x12
                     → 12 02 41 31          ('A' = 0x41, '1' = 0x31)
seats = "A2"         repeated: lặp lại thẻ cho từng phần tử
                     → 12 02 41 32

ttl_seconds = 600    số hiệu 3, kiểu 0 → thẻ = (3<<3)|0 = 0x18
                     600 ở hệ nhị phân = 100 1011000
                       7 bit thấp: 1011000 = 0x58, còn nữa → bật bit cao → 0xD8
                       phần còn lại: 600 >> 7 = 4 → 0x04 (hết, bit cao = 0)
                     → 18 D8 04
```

Ghép lại: `0A 02 34 32 12 02 41 31 12 02 41 32 18 D8 04`, tức **15 byte**. Cùng nội dung dạng JSON `{"eventId":"42","seats":["A1","A2"],"ttlSeconds":600}` là **53 byte**. (Cả hai con số đã được kiểm chứng bằng chương trình ở Bài 3.)

Từ cách mã hóa này, bạn **tự suy ra** được các quy tắc tiến hóa schema, thay vì học thuộc:

| Thay đổi trong `.proto` | An toàn trên dây? | Vì sao (nhìn vào byte) |
|---|---|---|
| Đổi **tên** trường `ttl_seconds` → `hold_seconds` | ✅ | Tên không có trên dây, chỉ có số hiệu 3 (nhưng code sinh ra đổi tên hàm, nên code gọi phải sửa) |
| Đổi **số hiệu** `ttl_seconds = 3` → `= 4` | ❌ | Bên cũ gửi thẻ `0x18` (trường 3), bên mới tìm trường 4, không thấy |
| Thêm trường mới `string note = 4` | ✅ | Bên cũ gặp thẻ lạ thì đọc kiểu dây để biết bỏ qua bao nhiêu byte, rồi đọc tiếp |
| Xóa trường rồi dùng lại số hiệu cho trường khác | ❌ **nguy hiểm nhất** | Bên cũ hiểu byte của trường mới theo nghĩa của trường cũ, sai âm thầm |
| Đổi `int32` → `string` | ❌ | Kiểu dây đổi từ 0 sang 2 |

Quy tắc thực hành: xóa trường thì đánh dấu số hiệu là `reserved 3;` để không ai dùng lại.

### 6.5. HTTP/2 và bốn kiểu gọi

gRPC chạy trên HTTP/2 ([G0.16](../gd0-nen-tang/16-mang-may-tinh.md)), nên được:

- **Multiplexing:** nhiều lời gọi song song trên **một** kết nối TCP, mỗi lời gọi là một stream riêng.
- **Header nén** (HPACK), khung nhị phân.
- **Streaming hai chiều**, từ đó có bốn kiểu RPC:

| Kiểu | Khai báo | Ví dụ TicketHub |
|---|---|---|
| Unary | `rpc A(Req) returns (Res)` | Giữ ghế |
| Server streaming | `returns (stream Res)` | `WatchSeatMap`: đẩy mỗi thay đổi ghế |
| Client streaming | `rpc A(stream Req) returns (Res)` | Gửi lô vé quét ở cổng soát vé |
| Bidirectional | `rpc A(stream Req) returns (stream Res)` | Kênh hai chiều kiểu chat |

**Deadline:** client đặt "lời gọi này phải xong trước thời điểm T". Server biết hạn chót đó và có thể dừng sớm. Đây là cách gRPC cài đặt nguyên tắc "luôn có timeout" ở [G4.12](12-idempotency-retry.md).

### 6.6. Lỗi trong gRPC: một bảng ánh xạ thứ hai

gRPC không dùng HTTP status cho lỗi nghiệp vụ; nó có bộ **status code riêng**. Và đây là lúc nguyên tắc "domain không biết HTTP" ở G4.01 được trả công: cùng các exception domain, bạn chỉ cần thêm **một bảng ánh xạ mới** ở tầng gRPC.

| Exception domain | REST (G4.01) | gRPC status |
|---|---|---|
| `InvalidInputException` | `422` | `INVALID_ARGUMENT` |
| `EventNotFoundException` | `404` | `NOT_FOUND` |
| `SeatNotAvailableException` | `409` | `FAILED_PRECONDITION` |
| `HoldExpiredException` | `409` | `FAILED_PRECONDITION` |
| Lỗi bất ngờ | `500` | `INTERNAL` |
| Hết deadline | (`504` ở gateway) | `DEADLINE_EXCEEDED` |

Tài liệu gRPC phân biệt `FAILED_PRECONDITION` (client **không nên** thử lại cho tới khi trạng thái hệ thống thay đổi, ví dụ ghế đã có người giữ) với `ABORTED` (xung đột đồng thời, thử lại cả chuỗi thao tác là hợp lý) và `UNAVAILABLE` (lỗi tạm thời, thử lại được).

### 6.7. Đánh đổi

| Ưu | Nhược |
|---|---|
| Gọn (15 byte so với 53), phân tích nhanh | **Trình duyệt không gọi trực tiếp được**: cần gRPC-Web qua proxy, hoặc giao thức tương thích như Connect |
| Hợp đồng chặt, sinh code nhiều ngôn ngữ, sai kiểu là lỗi biên dịch | Không đọc được bằng mắt; debug cần công cụ riêng (ví dụ `grpcurl`) |
| Streaming có sẵn, deadline có sẵn | **Cân bằng tải khó hơn**: HTTP/2 giữ kết nối lâu, load balancer tầng 4 (TCP) sẽ dồn mọi lời gọi của một client vào một máy. Cần load balancer tầng 7 hiểu HTTP/2, hoặc cân bằng tải phía client |

> 💬 **Nói thật về TicketHub:** ở M2–M7, TicketHub là **modular monolith** ([G3.08](../gd3-thiet-ke/08-monolith-microservices.md)): Booking gọi Payment là **gọi method trong cùng tiến trình**, nhanh hơn mọi giao thức mạng. gRPC chỉ có lý do xuất hiện ở M8 nếu thật sự tách service, và chỉ cho giao tiếp **nội bộ**. API công khai vẫn là REST.

---

## 7. GraphQL

### 7.1. Bài toán

Màn hình chính của app mobile hiện 20 sự kiện sắp diễn ra, mỗi sự kiện có: tên, ngày, **tên địa điểm**, **số ghế còn trống**. Với REST API ở G4.01:

```
GET /v1/events?limit=20                      → 20 sự kiện, có venueId nhưng không có tên địa điểm
GET /v1/venues/{id}               × 20       → tên địa điểm
GET /v1/events/{id}/seats         × 20       → cả sơ đồ ghế (tới 2.574 ghế) chỉ để ĐẾM số ghế trống
```

41 request, và phần lớn dữ liệu tải về bị vứt đi. Hai hiện tượng này có tên:

- **Under-fetching:** một endpoint không đủ, phải gọi nhiều lần.
- **Over-fetching:** endpoint trả thừa, client chỉ cần một phần nhỏ.

Cách sửa trong REST là làm endpoint riêng cho màn hình đó (`GET /v1/home-feed`), gọi là mẫu **BFF** (Backend For Frontend). Được, nhưng mỗi màn hình mới, mỗi loại client mới lại cần endpoint mới.

### 7.2. GraphQL: client nói rõ mình cần gì

GraphQL (Facebook công bố năm 2015) cho client gửi một **truy vấn mô tả đúng hình dạng dữ liệu cần**, server trả về đúng hình dạng đó. Server công bố một **schema có kiểu**:

```graphql
scalar DateTime

type Query {
  events(limit: Int = 20): [Event!]!
  event(id: ID!): Event
}

type Event {
  id: ID!
  name: String!
  startsAt: DateTime!
  venue: Venue!
  availableSeatCount: Int!
  seats(status: SeatStatus): [Seat!]!
}

type Venue {
  id: ID!
  name: String!
}

type Seat {
  code: String!
  status: SeatStatus!
}

enum SeatStatus {
  AVAILABLE
  HELD
  BOOKED
}

type Mutation {
  holdSeats(eventId: ID!, seats: [String!]!): Hold!
}

type Hold {
  id: ID!
  seats: [String!]!
  expiresAt: DateTime!
}
```

(`!` nghĩa là không được null. `scalar DateTime` là kiểu tự định nghĩa, vì GraphQL chỉ có sẵn `Int`, `Float`, `String`, `Boolean`, `ID`.)

Màn hình chính chỉ cần **một** request:

```graphql
query HomeFeed {
  events(limit: 20) {
    name
    startsAt
    venue { name }
    availableSeatCount
  }
}
```

Response có **đúng hình dạng của truy vấn**:

```json
{
  "data": {
    "events": [
      { "name": "Rock Night", "startsAt": "2027-03-01T13:00:00Z",
        "venue": { "name": "Nhà hát Lớn" }, "availableSeatCount": 187 }
    ]
  }
}
```

### 7.3. Bên trong: resolver và lỗi N+1

Server GraphQL thực thi truy vấn qua ba bước: **phân tích** chuỗi truy vấn, **kiểm tra** nó với schema (trường có tồn tại không, kiểu có đúng không), rồi **thực thi**. Bước thực thi gọi một hàm **resolver** cho mỗi trường. Resolver của `Query.events` lấy danh sách sự kiện; resolver của `Event.venue` lấy địa điểm **của một sự kiện**.

Đếm số truy vấn database cho `HomeFeed` nếu viết resolver ngây thơ:

```
Query.events               → SELECT ... FROM events LIMIT 20            1 truy vấn
Event.venue          × 20  → SELECT ... FROM venues WHERE id = ?        20 truy vấn
Event.availableSeatCount × 20 → SELECT count(*) FROM seats
                                 WHERE event_id = ? AND status = 'AVAILABLE'   20 truy vấn
                                                                   Tổng: 41 truy vấn
```

Đây là **lỗi N+1**: 1 truy vấn lấy danh sách, rồi N truy vấn cho từng phần tử. Request từ client giờ chỉ còn một, nhưng 41 lượt đi về database vẫn ở đó, chỉ là chuyển vào bên trong server.

**Cách sửa: batching (DataLoader).** Thay vì truy vấn ngay, resolver `Event.venue` chỉ **ghi lại** "tôi cần venue id = 7". Khi cả 20 resolver đã ghi xong, thư viện gom lại thành **một** truy vấn:

```
SELECT ... FROM venues WHERE id IN (7, 9, 12, ...)                         1 truy vấn
SELECT event_id, count(*) FROM seats
 WHERE event_id IN (...) AND status = 'AVAILABLE' GROUP BY event_id        1 truy vấn
                                                    Tổng: 1 + 1 + 1 = 3 truy vấn
```

Spring for GraphQL hỗ trợ việc này bằng `@BatchMapping`. Bạn sẽ gặp lại lỗi N+1 ở ORM (JPA) trong [G4.04](04-sql.md): cùng một bệnh, khác chỗ.

### 7.4. Đánh đổi

| Ưu | Nhược |
|---|---|
| Hết over/under-fetching; client tự quyết hình dạng | **Cache HTTP gần như vô dụng**: mọi truy vấn thường là `POST /graphql`, URL như nhau |
| Một schema có kiểu, tự sinh tài liệu, công cụ khám phá tốt | **Lỗi trả với HTTP `200`** kèm mảng `errors` (và có thể có `data` một phần). Giám sát theo status code, như phê phán ở G4.01 mục 1.2, không còn tác dụng |
| Thêm trường không phá vỡ ai, vì client chỉ nhận trường mình hỏi | Truy vấn lồng sâu có thể **rất nặng**: kẻ xấu gửi truy vấn lồng 10 tầng. Cần giới hạn độ sâu, độ phức tạp, hoặc chỉ cho chạy các truy vấn đã đăng ký trước (persisted queries) |
| Hợp với nhiều loại client có nhu cầu khác nhau | Lỗi N+1 nếu không batching; phân quyền phải làm ở **từng trường** |

> 💬 **Nói thật về TicketHub:** M3 có một web và một app, nhu cầu dữ liệu gần giống nhau. REST cộng với một hai endpoint được thiết kế cho màn hình (ví dụ thêm `venueName` và `availableSeatCount` vào response danh sách sự kiện) là đủ, rẻ hơn và cache được. GraphQL đáng cân nhắc khi có **nhiều** loại client với nhu cầu khác nhau rõ rệt, hoặc khi một lớp API phải gom dữ liệu từ nhiều service.

---

## 8. Webhook

### 8.1. Bài toán

M7: khách trả tiền trên trang của cổng thanh toán. Làm sao TicketHub biết lúc nào giao dịch thành công để xác nhận booking?

**Cách ngây thơ: hỏi liên tục (polling).** Cứ 2 giây gọi `GET /payments/{id}` lên cổng thanh toán. Lúc mở bán có 1.000 giao dịch đang chờ, tức **500 request mỗi giây**, gần như tất cả nhận về "vẫn đang chờ". Tốn tài nguyên hai bên, lại trễ tới 2 giây.

**Đời thường:** thay vì cứ vài phút lại ra quầy hỏi "xong chưa", bạn **để lại số điện thoại**, xong thì họ gọi.

**Webhook** là "số điện thoại" đó: bạn đăng ký một URL với cổng thanh toán, ví dụ `https://api.tickethub.example/webhooks/payments`. Khi có sự kiện, **server của họ gọi `POST` vào server của bạn**. Chiều gọi đảo ngược so với API thường.

### 8.2. Vì sao nhận webhook là việc nguy hiểm

URL webhook là một endpoint **công khai trên Internet**. Bất kỳ ai biết URL đều gửi được:

```http
POST /webhooks/payments
{"id":"evt_fake","type":"payment.succeeded","bookingId":"b-9"}
```

Nếu bạn tin ngay, kẻ xấu có vé miễn phí. Từ đó có các quy tắc bắt buộc, mỗi quy tắc chặn một kiểu tấn công hoặc một kiểu sự cố:

| # | Quy tắc | Chặn được gì |
|---|---|---|
| 1 | **Xác thực chữ ký HMAC** trên body | Request giả mạo |
| 2 | **Kiểm tra thời điểm ký** (ví dụ lệch quá 5 phút thì từ chối) | Kẻ xấu bắt được một request thật rồi **gửi lại** sau (replay) |
| 3 | Ký và kiểm tra trên **byte gốc** của body, không phải JSON đã parse rồi in lại | In lại có thể đổi thứ tự trường, khoảng trắng, nên chữ ký không khớp |
| 4 | **Idempotent theo id sự kiện**: lưu các `evt_...` đã xử lý | Bên gửi **gửi lại** khi không nhận được `2xx` (giao hàng ít nhất một lần) |
| 5 | **Trả `2xx` nhanh**, việc nặng đẩy vào hàng đợi ([G4.11](11-message-queue.md)) | Xử lý chậm làm bên gửi hết thời gian chờ, tưởng thất bại và gửi lại, sinh trùng |
| 6 | **Chịu được sai thứ tự**: "refunded" có thể tới trước "succeeded" | Dựa trên máy trạng thái; nghi ngờ thì gọi API của bên gửi để lấy trạng thái hiện tại |

### 8.3. Bên trong: chữ ký HMAC

**HMAC** (Hash-based Message Authentication Code) là một hàm băm có **khóa bí mật**: `HMAC(khóa, thông điệp)` ra một chuỗi cố định độ dài. Chỉ ai có khóa mới tính ra đúng chuỗi đó. TicketHub và cổng thanh toán chia sẻ một khóa bí mật lúc đăng ký webhook (quản lý khóa ở [G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

Một cách làm phổ biến (Stripe dùng kiểu này): bên gửi tính chữ ký trên chuỗi `thời_điểm + "." + body`, và gửi header:

```
Signature: t=1793520000,v1=7607953fdda4087e7152e860662fbbbd8ce5c2b4b37d95db4a22023c969c0572
```

Bên nhận làm ba bước: (1) tách `t` và `v1`; (2) từ chối nếu `t` lệch quá 5 phút so với đồng hồ của mình; (3) tự tính `HMAC(khóa, t + "." + body)` và so với `v1` bằng **phép so sánh thời gian hằng**.

**Vì sao phải so sánh thời gian hằng?** `String.equals` dừng ngay ở ký tự sai đầu tiên. Kẻ tấn công đo thời gian phản hồi có thể đoán dần từng ký tự đúng của chữ ký (tấn công thời gian, timing attack). `MessageDigest.isEqual` so hết mọi byte dù sai sớm, nên thời gian không lộ thông tin.

**Vì sao đưa `t` vào phần được ký?** Nếu chỉ ký body, kẻ xấu chép lại request cũ và **sửa `t` thành hiện tại** để vượt bước 2. Khi `t` nằm trong phần được ký, sửa `t` thì chữ ký sai.

Code đầy đủ ở Bài 5. Kết quả chạy thật:

```
t=1793520000,v1=7607953fdda4087e7152e860662fbbbd8ce5c2b4b37d95db4a22023c969c0572
Đúng:            true
Sửa body:        false
Gửi lại sau 1 giờ: false
```

### 8.4. Khi TicketHub là bên **gửi** webhook

Sau này người tổ chức có thể muốn nhận thông báo "có booking mới". Khi đó TicketHub là bên gửi và phải làm phần ngược lại: ký mỗi request bằng khóa riêng của từng người nhận, kèm id sự kiện và thời điểm; thử lại với khoảng chờ tăng dần khi không nhận được `2xx`; sau nhiều lần thất bại thì đưa vào hàng chờ lỗi và báo cho người nhận; hỗ trợ đổi khóa (gửi hai chữ ký trong thời gian chuyển giao). Bản đặc tả **Standard Webhooks** (standardwebhooks.com) gom các thực hành này thành quy ước chung (header `webhook-id`, `webhook-timestamp`, `webhook-signature`), đáng đọc trước khi tự nghĩ ra định dạng riêng.

---

## 9. Chọn công cụ nào

| Tình huống | Chọn | Lý do |
|---|---|---|
| API công khai, client đa dạng, có trình duyệt | **REST + OpenAPI** | Ai cũng gọi được, cache được, công cụ phong phú |
| Service nội bộ gọi nhau, lưu lượng cao, cần hợp đồng chặt, streaming | **gRPC** | Gọn, nhanh, sinh code, deadline |
| Nhiều loại client với nhu cầu dữ liệu rất khác nhau; gom nhiều nguồn | **GraphQL** | Client tự chọn hình dạng |
| Báo sự kiện cho hệ thống bên ngoài, hoặc nhận sự kiện từ họ | **Webhook** | Không phải hỏi liên tục |
| Đẩy cập nhật thời gian thực tới trình duyệt (sơ đồ ghế đổi màu) | **SSE** hoặc **WebSocket** ([G0.16](../gd0-nen-tang/16-mang-may-tinh.md)) | Trình duyệt hỗ trợ sẵn |

Bản đồ cho TicketHub:

| Mốc | Dùng gì | Ở đâu |
|---|---|---|
| M3 | REST + OpenAPI 3.1 (API-first) | Toàn bộ API công khai |
| M7 | Nhận webhook có chữ ký | Kết quả thanh toán từ cổng thanh toán |
| M8 | gRPC (tùy chọn) | Chỉ nếu tách Payment/Inventory thành service riêng |
| M8 | SSE (tùy chọn) | Sơ đồ ghế cập nhật trực tiếp lúc flash sale |
| — | GraphQL | Chưa có lý do dùng; xem lại nếu có nhiều loại client |

---

## 10. Luyện tập

### Bài 1. Viết spec cho `GET /events/{eventId}/seats`

Viết phần `paths` và `components` cần thêm (dùng lại `EventId`, `NotFound`, `SeatCode` ở mục 3). Response `200` là mảng các ghế `{code, status}`; có query parameter tùy chọn `status` để lọc; `404` khi không có sự kiện.

<details>
<summary>Lời giải</summary>

```yaml
paths:
  /events/{eventId}/seats:
    get:
      operationId: listSeats
      summary: Sơ đồ ghế của một sự kiện
      tags: [seats]
      parameters:
        - $ref: '#/components/parameters/EventId'
        - name: status
          in: query
          required: false
          description: Chỉ lấy ghế ở trạng thái này
          schema:
            $ref: '#/components/schemas/SeatStatus'
      responses:
        '200':
          description: Sơ đồ ghế (không phân trang, tối đa 26 × 99 ghế)
          content:
            application/json:
              schema:
                type: array
                items:
                  $ref: '#/components/schemas/Seat'
        '404':
          $ref: '#/components/responses/NotFound'
components:
  schemas:
    SeatStatus:
      type: string
      enum: [AVAILABLE, HELD, BOOKED]
    Seat:
      type: object
      required: [code, status]
      properties:
        code:
          $ref: '#/components/schemas/SeatCode'
        status:
          $ref: '#/components/schemas/SeatStatus'
```

Ghi chú: tách `SeatStatus` thành schema riêng để dùng chung cho tham số lọc và cho response. Mô tả "không phân trang" là một quyết định có chủ đích (G4.01, mục 8.1), nên ghi thẳng vào spec để người đọc không tưởng là quên.

</details>

### Bài 2. Tìm lỗi trong spec

Spec dưới đây có ít nhất **7** chỗ sai so với quy ước của TicketHub. Tìm và giải thích.

```yaml
openapi: 3.1.0
info:
  title: TicketHub API
  version: 3.1.0
paths:
  /bookings:
    post:
      requestBody:
        content:
          application/json:
            schema:
              type: object
              properties:
                holdId: { type: string }
      responses:
        '201':
          description: Đã tạo booking
          content:
            application/json:
              schema:
                type: object
                additionalProperties: false
                properties:
                  id: { type: string }
                  total: { type: number }
        '409':
          description: Hold đã hết hạn
          content:
            application/json:
              schema: { type: string }
```

<details>
<summary>Lời giải</summary>

1. `info.version: 3.1.0` nhầm với phiên bản đặc tả. Đây là phiên bản **API của bạn**, nên là `1.0.0`.
2. Thiếu `servers` với `/v1`, và `paths` cũng không có `/v1`: API không có phiên bản trong URL.
3. `holdId` không nằm trong `required`, và `requestBody` thiếu `required: true`: client gửi `{}` vẫn "hợp lệ" theo spec.
4. `201` thiếu header `Location`.
5. Response có `additionalProperties: false`: tự trói tay, sau này thêm trường là "vi phạm spec".
6. `total` là `number`: tiền phải là `{amount: string, currency}`.
7. Lỗi `409` dùng `application/json` với schema là chuỗi tự do: phải là `application/problem+json` với schema `Problem` (có `type` `.../hold-expired`).
8. Thiếu tham số header `Idempotency-Key` (dù ở đây `holdId` là khóa tự nhiên, quy ước TicketHub vẫn yêu cầu).
9. Thiếu `operationId`, nên công cụ sinh code tự đặt tên hàm, kiểu như `bookingsPost`.

</details>

### Bài 3. Mã hóa protobuf bằng tay

Với message `HoldSeatsRequest` ở mục 6.3, viết các byte (hệ 16) cho `{event_id: "7", seats: ["B12"], ttl_seconds: 300}`. Rồi chạy chương trình dưới đây để kiểm tra (sửa `main` theo message của bạn). Chương trình tự cài varint đúng theo mục 6.4, không cần thư viện protobuf.

```java
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

public class ProtoBytes {
  static void varint(ByteArrayOutputStream out, long v) {
    while ((v & ~0x7FL) != 0) {
      out.write((int) ((v & 0x7F) | 0x80)); // 7 bit thấp, bật bit "còn nữa"
      v >>>= 7;
    }
    out.write((int) v);
  }

  static void tag(ByteArrayOutputStream out, int field, int wireType) {
    varint(out, ((long) field << 3) | wireType);
  }

  static void string(ByteArrayOutputStream out, int field, String s) {
    byte[] b = s.getBytes(StandardCharsets.UTF_8);
    tag(out, field, 2);
    varint(out, b.length);
    out.writeBytes(b);
  }

  public static void main(String[] args) {
    var out = new ByteArrayOutputStream();
    string(out, 1, "42");
    string(out, 2, "A1");
    string(out, 2, "A2");
    tag(out, 3, 0);
    varint(out, 600);
    byte[] bytes = out.toByteArray();
    System.out.println(HexFormat.ofDelimiter(" ").formatHex(bytes).toUpperCase());
    System.out.println("protobuf: " + bytes.length + " byte");
    String json = "{\"eventId\":\"42\",\"seats\":[\"A1\",\"A2\"],\"ttlSeconds\":600}";
    System.out.println("json: " + json.getBytes(StandardCharsets.UTF_8).length + " byte");
  }
}
```

**Kết quả mong đợi** khi chạy nguyên văn (message ở mục 6.4):

```
0A 02 34 32 12 02 41 31 12 02 41 32 18 D8 04
protobuf: 15 byte
json: 53 byte
```

<details>
<summary>Lời giải cho message của bài</summary>

```
event_id = "7"     thẻ 0x0A, độ dài 0x01, '7' = 0x37            → 0A 01 37
seats = "B12"      thẻ 0x12, độ dài 0x03, 'B' '1' '2' = 42 31 32 → 12 03 42 31 32
ttl_seconds = 300  thẻ 0x18; 300 = 10 0101100
                   7 bit thấp 0101100 = 0x2C, bật bit cao → 0xAC
                   300 >> 7 = 2 → 0x02                           → 18 AC 02

Kết quả: 0A 01 37 12 03 42 31 32 18 AC 02   (11 byte)
```

Sửa `main` thành `string(out, 1, "7"); string(out, 2, "B12"); tag(out, 3, 0); varint(out, 300);` sẽ in đúng dòng trên.

</details>

### Bài 4. GraphQL và N+1

(a) Viết truy vấn lấy **tên** sự kiện `42` và **số ghế còn trống**, không lấy gì khác. (b) Truy vấn `events(limit: 50) { name venue { name } availableSeatCount }` chạy bao nhiêu truy vấn database nếu resolver ngây thơ? Bao nhiêu nếu dùng batching? (c) Vì sao giám sát theo tỷ lệ HTTP 5xx không đủ cho một API GraphQL?

<details>
<summary>Lời giải</summary>

(a)

```graphql
query {
  event(id: "42") {
    name
    availableSeatCount
  }
}
```

(b) Ngây thơ: 1 (danh sách) + 50 (venue) + 50 (đếm ghế) = **101**. Batching: **3** (danh sách, một `IN (...)` cho venue, một `GROUP BY` cho số ghế). Số truy vấn không còn tăng theo số sự kiện.

(c) Lỗi GraphQL thường trả kèm HTTP `200` và nằm trong mảng `errors` của body. Phải đo thêm tỷ lệ response có `errors`, theo từng loại lỗi, ở tầng ứng dụng.

</details>

### Bài 5. Viết hàm xác thực webhook

Cho sẵn `sign(...)` và `main`. Viết `verify(header, rawBody, now)` theo ba bước ở mục 8.3: tách `t` và `v1` (header sai định dạng thì trả `false`), từ chối nếu lệch quá 5 phút, so sánh bằng `MessageDigest.isEqual`.

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Xác thực webhook theo kiểu "t=...,v1=..." (giống cách Stripe làm). */
public class WebhookVerifier {

  private static final Duration TOLERANCE = Duration.ofMinutes(5);

  private final byte[] secret;

  WebhookVerifier(String secret) {
    this.secret = secret.getBytes(StandardCharsets.UTF_8);
  }

  String sign(long timestamp, String rawBody) throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret, "HmacSHA256"));
    byte[] digest = mac.doFinal((timestamp + "." + rawBody).getBytes(StandardCharsets.UTF_8));
    return HexFormat.of().formatHex(digest);
  }

  /** header dạng: t=1793520000,v1=5f2c... */
  boolean verify(String header, String rawBody, Instant now) throws Exception {
    return false; // TODO Bài 5
  }

  public static void main(String[] args) throws Exception {
    var verifier = new WebhookVerifier("whsec_demo_secret");
    String body = "{\"id\":\"evt_1\",\"type\":\"payment.succeeded\",\"bookingId\":\"b-9\"}";
    long t = 1793520000L; // 2026-11-01T08:00:00Z
    String header = "t=" + t + ",v1=" + verifier.sign(t, body);
    System.out.println(header);
    Instant now = Instant.ofEpochSecond(t + 30);
    System.out.println("Đúng:            " + verifier.verify(header, body, now));
    System.out.println("Sửa body:        " + verifier.verify(header, body.replace("b-9", "b-1"), now));
    System.out.println("Gửi lại sau 1 giờ: " + verifier.verify(header, body, now.plusSeconds(3600)));
  }
}
```

**Kết quả mong đợi:**

```
t=1793520000,v1=7607953fdda4087e7152e860662fbbbd8ce5c2b4b37d95db4a22023c969c0572
Đúng:            true
Sửa body:        false
Gửi lại sau 1 giờ: false
```

<details>
<summary>🔑 Lời giải</summary>

```java
boolean verify(String header, String rawBody, Instant now) throws Exception {
  long t = -1;
  String v1 = null;
  for (String part : header.split(",")) {
    String[] kv = part.split("=", 2);
    if (kv.length != 2) {
      return false;
    }
    switch (kv[0]) {
      case "t" -> t = Long.parseLong(kv[1]);
      case "v1" -> v1 = kv[1];
      default -> {} // bỏ qua phần lạ: bên gửi có thể thêm v2 sau này
    }
  }
  if (t < 0 || v1 == null) {
    return false;
  }
  Duration age = Duration.between(Instant.ofEpochSecond(t), now).abs();
  if (age.compareTo(TOLERANCE) > 0) {
    return false; // quá cũ (hoặc quá xa trong tương lai): có thể là replay
  }
  byte[] expected = sign(t, rawBody).getBytes(StandardCharsets.US_ASCII);
  byte[] actual = v1.getBytes(StandardCharsets.US_ASCII);
  return MessageDigest.isEqual(expected, actual); // so sánh thời gian hằng
}
```

Ba câu hỏi để tự kiểm tra hiểu biết: (1) Vì sao dùng `.abs()` cho độ lệch? Để từ chối cả `t` ở **tương lai** xa (đồng hồ bên gửi sai, hoặc bị giả). (2) `Long.parseLong` ném lỗi khi `t=abc`, nên trong code thật hãy bắt `NumberFormatException` và trả `false`. (3) Nếu dùng `sign(t, rawBody).equals(v1)` thì kết quả ba dòng vẫn y hệt; cái mất là khả năng chống tấn công thời gian, thứ test chức năng không bao giờ bắt được.

</details>

### Bài 6. Chọn công nghệ

Chọn và giải thích một câu: (a) trang web hiển thị sơ đồ ghế đổi màu ngay khi ai đó giữ ghế; (b) đối tác bán lại muốn biết khi Rock Night được thêm suất diễn; (c) service Booking gọi service Payment 2.000 lần/giây; (d) app mobile, web, màn hình soát vé và bảng điều khiển của người tổ chức, mỗi loại cần dữ liệu sự kiện rất khác nhau; (e) API cho nhà phát triển bên ngoài tích hợp bán vé.

<details>
<summary>Lời giải</summary>

(a) **SSE** (một chiều server → trình duyệt là đủ) hoặc WebSocket. (b) **Webhook** do TicketHub gửi, có chữ ký. (c) **gRPC** nội bộ (nếu thật sự là hai service; nếu vẫn là modular monolith thì gọi method). (d) **GraphQL** hoặc nhiều BFF; GraphQL bắt đầu đáng giá khi số loại client tăng. (e) **REST + OpenAPI**: dễ tiếp cận nhất, công cụ phong phú, tài liệu sinh từ spec.

</details>

---

## 11. Áp dụng vào TicketHub: sản phẩm "OpenAPI spec" của M3

### 11.1. Các quyết định cần chốt

| # | Quyết định | Lựa chọn đề xuất | Phương án đã cân nhắc |
|---|---|---|---|
| 1 | Vị trí file | `docs/api/openapi.yaml`, một file, review trong PR như code | Nhiều file tách theo tài nguyên (khi spec lớn hơn ~1.500 dòng) |
| 2 | Phiên bản đặc tả | OpenAPI **3.1.0** | 3.0 (công cụ cũ hỗ trợ tốt hơn, nhưng schema không theo JSON Schema chuẩn); 3.2 (công cụ chưa theo kịp) |
| 3 | Cách làm | **API-first** cho endpoint công khai; springdoc chỉ để so sánh/hiển thị | Code-first thuần (loại: spec thiếu thông tin, mục 5.2) |
| 4 | Giữ code khớp spec | Contract test trong CI | Tin vào kỷ luật (loại: đó chính là wiki của mục 1) |
| 5 | Sinh code | Không sinh code server; có thể sinh client cho app | Sinh server stub (loại ở M3: đi ngược kiến trúc phân tầng) |
| 6 | Quy ước bắt buộc trong spec | Mọi operation có `operationId`, `tags`; mọi lỗi dùng `components/responses` kiểu `problem+json`; `POST` có `Idempotency-Key` | — |
| 7 | Webhook (M7) | Xác thực HMAC + thời điểm + id sự kiện, trả `2xx` nhanh | Polling (loại: lãng phí, trễ) |
| 8 | gRPC, GraphQL | Không dùng ở M3; ghi lý do trong ADR | — |

### 11.2. Test case cần có

| # | Kiểm tra | Mong đợi |
|---|---|---|
| 1 | Lint spec trong CI | Không lỗi: mọi operation có `operationId`, mọi `4xx`/`5xx` là `application/problem+json` |
| 2 | So sánh spec của nhánh với `main` | Không có thay đổi phá vỡ (hoặc có, nhưng PR ghi rõ và tăng phiên bản) |
| 3 | Contract test `POST .../holds` thành công | Status `201`, có `Location`, body khớp schema `Hold` |
| 4 | Contract test `409` | Body khớp `SeatNotAvailableProblem`, `Content-Type: application/problem+json` |
| 5 | Contract test body có trường lạ | Hành vi khớp với `additionalProperties: false` của spec (nếu không, sửa code hoặc sửa spec, không để lệch) |
| 6 | Mọi `example` trong spec | Hợp lệ theo chính schema của nó (lint thường kiểm tra việc này) |
| 7 | (M7) Webhook chữ ký sai / quá 5 phút / id đã xử lý | `400` / `400` / `200` mà không xử lý lại |

### 11.3. Ghi chú cho PR

```markdown
### Spec
- docs/api/openapi.yaml: thêm POST /events/{eventId}/holds (201/400/404/409/422).
- Schema mới: HoldRequest, Hold, SeatNotAvailableProblem. Dùng lại: Problem, EventId, IdempotencyKey.
- Không có thay đổi phá vỡ so với main (đã chạy kiểm tra breaking change).
- Khác biệt có chủ đích với domain: SeatCode trong API chỉ nhận chữ hoa (parse của CLI dễ dãi hơn).
```

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Tài liệu API viết tay trên wiki/Word | Không gì buộc tài liệu khớp code; lệch sau vài tuần | OpenAPI trong repo, review trong PR |
| Viết spec rồi không kiểm tra code có khớp không | Spec thành wiki thứ hai | Contract test trong CI |
| Tin spec sinh tự động là đầy đủ | Thiếu `201`, `Location`, lỗi, ràng buộc (mục 5.2) | API-first, hoặc bổ sung annotation có chủ đích |
| `info.version` ghi phiên bản OpenAPI | Nhầm hai khái niệm | `openapi: 3.1.0` là đặc tả; `info.version` là API của bạn |
| `additionalProperties: false` ở response | Không thêm trường được nữa | Chỉ dùng ở request, nếu muốn chặt |
| Đổi số hiệu trường protobuf, hoặc dùng lại số đã xóa | Hỏng tương thích trên dây, có khi sai âm thầm | Không bao giờ đổi số; `reserved` số đã xóa |
| Dùng gRPC cho API công khai cho trình duyệt | Trình duyệt không gọi trực tiếp được | REST cho công khai, gRPC cho nội bộ |
| Load balancer tầng 4 trước gRPC | Một client dính vào một máy | Load balancer tầng 7 hiểu HTTP/2, hoặc cân bằng phía client |
| GraphQL không batching | N+1 truy vấn database | DataLoader / `@BatchMapping` |
| GraphQL không giới hạn độ sâu/độ phức tạp | Một truy vấn có thể đánh sập server | Giới hạn độ sâu, độ phức tạp, persisted queries |
| Nhận webhook không kiểm chữ ký | Ai cũng giả được "thanh toán thành công" | HMAC trên byte gốc + thời điểm |
| So chữ ký bằng `String.equals` | Tấn công thời gian | `MessageDigest.isEqual` |
| Xử lý webhook nặng trước khi trả `2xx` | Bên gửi hết thời gian chờ và gửi lại, sinh trùng | Lưu, đẩy vào hàng đợi, trả `2xx` ngay |
| Chọn GraphQL/gRPC vì "mới, xịn" | Thêm độ phức tạp mà không giải quyết vấn đề nào đang có | Chọn theo nhu cầu client (mục 9) |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> API-first và code-first khác nhau thế nào? Bạn chọn cái nào cho một API công khai?</summary>

Code-first: viết code rồi sinh spec; nhanh lúc đầu nhưng spec chỉ phản ánh những gì code khai báo, thường thiếu status thật, header, lỗi, và thiết kế API bị cấu trúc code chi phối. API-first: thiết kế spec, review với bên dùng, rồi code; cho phép làm song song (mock) và bắt vấn đề thiết kế sớm, đổi lại cần contract test để giữ code khớp spec. Với API công khai tôi chọn API-first, vì hợp đồng với bên ngoài khó sửa nhất, đáng được thiết kế có chủ đích.

</details>

<details>
<summary><b>Q2.</b> Vì sao protobuf gọn hơn JSON, và quy tắc nào để thay đổi schema mà không phá client cũ?</summary>

Protobuf không gửi tên trường, chỉ gửi số hiệu trường và kiểu dây trong một thẻ ngắn; số nguyên dùng varint nên số nhỏ chỉ tốn một byte; không có dấu ngoặc, dấu phẩy, khoảng trắng. Quy tắc tiến hóa suy ra từ cách mã hóa: thêm trường mới với số hiệu mới là an toàn (bên cũ bỏ qua thẻ lạ); không đổi số hiệu hay kiểu của trường đã có; xóa trường thì `reserved` số hiệu để không ai dùng lại; đổi tên an toàn trên dây nhưng ảnh hưởng code sinh ra.

</details>

<details>
<summary><b>Q3.</b> Lỗi N+1 trong GraphQL là gì và sửa thế nào?</summary>

Mỗi trường có resolver riêng. Truy vấn danh sách N phần tử, mỗi phần tử có trường quan hệ (ví dụ `venue`), thì resolver của trường đó chạy N lần, mỗi lần một truy vấn database: tổng 1 + N. Sửa bằng batching: resolver chỉ ghi lại các khóa cần, thư viện (DataLoader, `@BatchMapping` trong Spring for GraphQL) gom lại thành một truy vấn `WHERE id IN (...)`, đưa tổng số truy vấn về hằng số.

</details>

<details>
<summary><b>Q4.</b> Thiết kế endpoint nhận webhook thanh toán. Cần những gì?</summary>

(1) Xác thực chữ ký HMAC trên **byte gốc** của body, so sánh thời gian hằng; (2) thời điểm ký nằm trong phần được ký, từ chối nếu lệch quá vài phút (chống replay); (3) lưu id sự kiện đã xử lý để idempotent, vì bên gửi giao ít nhất một lần; (4) trả `2xx` nhanh, xử lý qua hàng đợi; (5) chịu được sai thứ tự bằng máy trạng thái, khi nghi ngờ thì hỏi lại API của bên gửi; (6) giám sát số webhook bị từ chối để phát hiện tấn công hoặc lỗi cấu hình khóa.

</details>

<details>
<summary><b>Q5.</b> Khi nào KHÔNG nên dùng GraphQL?</summary>

Khi có ít loại client với nhu cầu dữ liệu tương tự nhau; khi cache HTTP quan trọng (dữ liệu công khai đọc nhiều); khi đội chưa sẵn sàng xử lý N+1, giới hạn độ phức tạp truy vấn và phân quyền theo trường; khi API chủ yếu là các lệnh (command) hơn là truy vấn dữ liệu đồ thị. Lúc đó REST cộng một hai endpoint thiết kế cho màn hình là đơn giản và rẻ hơn.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- OpenAPI là bản vẽ máy đọc được của API: từ một file có tài liệu, mock, code client, lint, kiểm tra thay đổi phá vỡ, contract test.
- API-first: spec → review → mock → code → contract test. Không có contract test thì spec lại thành wiki.
- Spec sinh từ code chỉ thấy những gì code khai báo: thiếu `201`, `Location`, lỗi, ràng buộc thật.
- gRPC: protobuf (số hiệu trường + varint) trên HTTP/2; gọn và chặt; hợp cho nội bộ; không gọi được thẳng từ trình duyệt; cân bằng tải cần tầng 7.
- GraphQL: client chọn hình dạng dữ liệu; resolver từng trường; coi chừng N+1, lỗi trong `200`, truy vấn nặng.
- Webhook: HMAC trên byte gốc + thời điểm, so sánh thời gian hằng, idempotent theo id sự kiện, trả `2xx` nhanh, chịu sai thứ tự.

### 14.2. Flashcard

| Hỏi | Đáp |
|---|---|
| `openapi: 3.1.0` và `info.version` khác nhau thế nào? | Phiên bản đặc tả OpenAPI và phiên bản API của bạn |
| OpenAPI 3.1 dùng chuẩn schema nào? | JSON Schema 2020-12 |
| Thẻ protobuf tính thế nào? | `(số hiệu << 3) \| kiểu dây` |
| Varint của 600? | `D8 04` |
| Xóa trường protobuf thì làm gì với số hiệu? | `reserved` |
| Lỗi nghiệp vụ "ghế đã được giữ" trong gRPC là status nào? | `FAILED_PRECONDITION` |
| N+1 trong GraphQL sửa bằng gì? | Batching (DataLoader, `@BatchMapping`) |
| Vì sao đưa timestamp vào phần được ký của webhook? | Để không sửa được timestamp khi replay |
| So sánh chữ ký bằng hàm nào trong Java? | `MessageDigest.isEqual` |

### 14.3. Tự giải thích (Feynman)

Giải thích cho người không học lập trình: **"Vì sao gửi 'ô 1: 42' gọn hơn gửi 'mã sự kiện: 42', và vì sao hai bên tuyệt đối không được đổi số ô?"** Rồi giải thích tiếp: **"Vì sao cổng thanh toán phải ký tên vào mỗi cuộc gọi tới TicketHub?"**

### 14.4. Luyện thêm

- Mở trang thử nghiệm Swagger Petstore (petstore3.swagger.io), đọc spec của nó và tìm ba chỗ nó làm khác quy ước TicketHub.
- Đọc trang "Encoding" ở protobuf.dev, tự mã hóa thêm một message có trường `bool` và một message con lồng nhau.
- Đọc tài liệu "Webhooks" của Stripe, so các bước của họ với bảng ở mục 8.2.

## Đọc thêm

- OpenAPI Specification 3.1.0 (spec.openapis.org) và trang hướng dẫn learn.openapis.org.
- JSON Schema (json-schema.org), phần "Understanding JSON Schema".
- protobuf.dev: "Language Guide (proto 3)" và "Encoding".
- grpc.io: "Core concepts" và "Status codes and their use in gRPC".
- graphql.org/learn; đặc tả GraphQL (spec.graphql.org).
- Stripe docs: "Webhooks" và hướng dẫn kiểm tra chữ ký; standardwebhooks.com.
- Kasun Indrasiri, Danesh Kuruppu, *gRPC: Up and Running* (O'Reilly, 2020).
- Marc-André Giroux, *Production Ready GraphQL* (2020).
- Brenda Jin, Saurabh Sahni, Amir Shevat, *Designing Web APIs* (O'Reilly, 2018).
