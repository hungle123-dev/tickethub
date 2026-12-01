# G0.16 — Mạng máy tính: TCP/IP, HTTP, HTTPS, DNS, WebSocket

> Mức: 🟡 · Đọc trong: 50 phút · Học trước: M3 · Roadmap: GĐ0 "Mạng: TCP/IP, HTTP/HTTPS, DNS, TLS, WebSocket"

## Vì sao cần?

Từ M3, TicketHub là một **web API**: mọi request đi qua mạng. Khi người dùng báo "không vào được trang", bạn phải biết lỗi ở DNS, kết nối TCP, chứng chỉ TLS, hay chính app. Đây cũng là câu hỏi phỏng vấn kinh điển: **"Gõ một URL vào trình duyệt thì chuyện gì xảy ra?"**

## 1. Mô hình các tầng

Hình dung: **gửi một kiện hàng**.

| Tầng | Ví dụ | Trong kiện hàng |
|---|---|---|
| Ứng dụng | HTTP, DNS, WebSocket | Nội dung thư bên trong |
| Giao vận | TCP, UDP | Dịch vụ chuyển phát: bảo đảm tới nơi hay không |
| Mạng | IP | Địa chỉ nhà người nhận |
| Liên kết / vật lý | Ethernet, Wi-Fi | Xe tải, con đường |

Mỗi tầng chỉ lo việc của nó và dựa vào tầng dưới.

## 2. IP và port

- **Địa chỉ IP** = địa chỉ của **máy** (`203.0.113.10`, hoặc IPv6 dài hơn).
- **Port** = **số phòng** trong máy, xác định chương trình nào nhận. HTTP mặc định 80, HTTPS 443, PostgreSQL 5432, Spring Boot dev 8080.
- `localhost` / `127.0.0.1` = chính máy mình.

## 3. TCP và UDP

| | TCP | UDP |
|---|---|---|
| Hình dung | Gọi điện thoại: bắt máy rồi mới nói | Gửi bưu thiếp: gửi đi, không biết tới chưa |
| Kết nối | Bắt tay 3 bước trước khi gửi | Không |
| Bảo đảm | Đủ, đúng thứ tự, gửi lại nếu mất | Không |
| Tốc độ | Chậm hơn | Nhanh |
| Dùng cho | HTTP, database, email | Video call, game, DNS |

**Bắt tay 3 bước (3-way handshake):** client gửi SYN → server trả SYN-ACK → client gửi ACK. Mỗi kết nối mới tốn một vòng đi-về → lý do cần **connection pool** khi gọi database ([G4.04](../gd4-backend/04-sql.md)).

## 4. DNS: danh bạ của Internet

Máy tính cần IP, con người nhớ tên. DNS đổi `tickethub.example.com` → `203.0.113.10`.

Thứ tự hỏi: cache trình duyệt → cache hệ điều hành → DNS resolver (nhà mạng, 8.8.8.8) → root server → server `.com` → server của `example.com`. Kết quả được **cache** theo thời gian sống (TTL).

Đổi IP máy chủ mà người dùng vẫn vào máy cũ? Thường do cache DNS chưa hết TTL.

## 5. HTTP

Giao thức **hỏi-đáp** dạng văn bản trên TCP.

**Request:**
```http
POST /events/42/holds HTTP/1.1
Host: api.tickethub.example
Content-Type: application/json
Authorization: Bearer eyJhbGciOi...

{"seats": ["A1", "A2"], "ttlSeconds": 600}
```

**Response:**
```http
HTTP/1.1 201 Created
Content-Type: application/json
Location: /holds/h-123

{"holdId": "h-123", "expiresAt": "2027-03-01T19:10:00Z"}
```

| Phần | Ý nghĩa |
|---|---|
| Method | `GET` đọc, `POST` tạo, `PUT` thay thế, `PATCH` sửa một phần, `DELETE` xóa |
| Path | Tài nguyên nào |
| Header | Thông tin kèm: kiểu dữ liệu, xác thực, cache... |
| Body | Dữ liệu (thường là JSON) |
| Status code | Kết quả: 2xx thành công, 3xx chuyển hướng, 4xx lỗi phía client, 5xx lỗi phía server |

Status hay gặp: `200 OK`, `201 Created`, `204 No Content`, `400 Bad Request`, `401 Unauthorized` (chưa đăng nhập), `403 Forbidden` (không có quyền), `404 Not Found`, `409 Conflict` (ghế đã có người giữ!), `429 Too Many Requests`, `500 Internal Server Error`, `503 Service Unavailable`.

**HTTP không có trạng thái (stateless):** mỗi request độc lập, server không "nhớ" request trước. Muốn nhớ người dùng thì gửi kèm cookie/token ([G8.02](../gd8-bao-mat/02-authentication.md)).

Phiên bản: HTTP/1.1 (một request một lúc trên một kết nối), HTTP/2 (nhiều request song song trên một kết nối), HTTP/3 (chạy trên QUIC/UDP).

## 6. HTTPS và TLS

HTTP gửi **văn bản trần**: ai ở giữa (Wi-Fi quán cà phê) cũng đọc và sửa được. **HTTPS = HTTP + TLS**:
- **Mã hóa**: người ở giữa không đọc được.
- **Toàn vẹn**: không sửa được mà không bị phát hiện.
- **Xác thực server**: chứng chỉ (certificate) do một tổ chức tin cậy (CA) ký, chứng minh bạn đang nói chuyện với đúng `tickethub.example`.

TLS handshake (giản lược): client chào → server gửi chứng chỉ → client kiểm tra chứng chỉ → hai bên thống nhất **khóa phiên** (dùng mã hóa bất đối xứng để trao đổi) → từ đó dùng **mã hóa đối xứng** (nhanh) cho dữ liệu. Chi tiết mã hóa ở [G8.04](../gd8-bao-mat/04-ma-hoa-secret.md).

## 7. WebSocket

HTTP: client hỏi thì server mới trả lời. Muốn server **chủ động đẩy** thông tin ("ghế A1 vừa có người giữ") cho mọi người đang xem sơ đồ, dùng **WebSocket**: một kết nối **hai chiều, giữ mở lâu**, bắt đầu bằng một HTTP request "Upgrade".

Các lựa chọn khác: polling (hỏi lại mỗi vài giây, tốn), long polling, Server-Sent Events (chỉ server → client).

## 8. Gõ `https://tickethub.example/events` thì chuyện gì xảy ra?

1. Trình duyệt phân tích URL: giao thức `https`, tên miền, đường dẫn `/events`.
2. **DNS**: đổi tên miền thành IP.
3. **TCP**: bắt tay 3 bước tới IP đó, port 443.
4. **TLS**: bắt tay, kiểm tra chứng chỉ, thống nhất khóa.
5. **HTTP**: gửi `GET /events` (đã mã hóa).
6. Phía server: load balancer → app Spring Boot → database → tạo JSON/HTML.
7. Trình duyệt nhận response, đọc HTML, tải thêm CSS/JS/ảnh (lặp lại các bước trên, có cache), rồi hiển thị.

## Trong TicketHub

| Mốc | Dùng |
|---|---|
| M3 | REST API trên HTTP; status 201, 409, 404 ([G4.01](../gd4-backend/01-rest-api.md)) |
| M5 | Port, `localhost`, mạng giữa các container ([G6.01](../gd6-devops/01-docker.md)) |
| M7 | HTTPS, header bảo mật ([G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)) |
| M8 | WebSocket cập nhật sơ đồ ghế theo thời gian thực (tùy chọn) |

Công cụ thử: `curl -v https://example.com` hiện đầy đủ quá trình kết nối, TLS và header.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Trả 200 kèm `{"error": ...}` | Dùng đúng status code |
| Dùng `GET` để thay đổi dữ liệu | `GET` phải an toàn (không đổi gì) |
| Nhầm 401 và 403 | 401 = chưa biết bạn là ai; 403 = biết rồi nhưng không được phép |
| Mở kết nối mới cho mỗi lần gọi DB | Connection pool |

## Tóm tắt

- Các tầng: ứng dụng (HTTP) → giao vận (TCP/UDP) → mạng (IP).
- DNS đổi tên miền thành IP; TCP bảo đảm tin cậy; TLS mã hóa và xác thực.
- HTTP: method + path + header + body → status code. Không có trạng thái.
- WebSocket cho giao tiếp hai chiều, server chủ động đẩy.

## Bài tập

1. Giữ ghế đã có người giữ: API nên trả status code nào? Vì sao không phải 400 hay 500?
2. Vì sao DNS thường dùng UDP còn HTTP dùng TCP?
3. Chạy `curl -v https://github.com` và chỉ ra: IP được kết nối, phiên bản TLS, status code.
4. Kể lại theo lời của bạn: gõ URL rồi Enter thì chuyện gì xảy ra (tối thiểu 5 bước).

<details>
<summary>Xem đáp án</summary>

1. **409 Conflict**: request hợp lệ về cú pháp (không phải 400), server không lỗi (không phải 500), nhưng **xung đột với trạng thái hiện tại** của tài nguyên.
2. Truy vấn DNS rất nhỏ, cần nhanh; mất thì hỏi lại, không cần bắt tay. HTTP cần dữ liệu đủ và đúng thứ tự.
3. Tìm các dòng `* Connected to github.com (IP) port 443`, `* SSL connection using TLSv1.3`, và `< HTTP/2 200`.
4. Xem phần 8.

</details>

## Đọc thêm

- *High Performance Browser Networking* (Ilya Grigorik), miễn phí tại hpbn.co
- MDN Web Docs: "An overview of HTTP"
- github.com/alex/what-happens-when
