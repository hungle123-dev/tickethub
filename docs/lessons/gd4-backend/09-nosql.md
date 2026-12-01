# G4.09 — NoSQL

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: M3 · Roadmap: GĐ4 "NoSQL: document, key-value, column, graph; khi nào chọn"

## Vì sao cần?

"Có nên dùng MongoDB thay PostgreSQL không?" Câu trả lời đúng hầu như luôn là "**tùy vào cách bạn truy cập dữ liệu**". Bài này giúp bạn biết các loại NoSQL giỏi việc gì, và vì sao TicketHub vẫn chọn PostgreSQL làm nguồn sự thật, cộng Redis cho việc riêng.

## 1. NoSQL là gì?

"Not only SQL": các database **không theo mô hình quan hệ** truyền thống. Thường đánh đổi một phần (JOIN, transaction nhiều bảng, schema chặt) để được thứ khác (scale ngang dễ, mô hình dữ liệu linh hoạt, tốc độ cho một kiểu truy cập cụ thể).

## 2. Bốn họ chính

| Loại | Mô hình | Ví dụ | Giỏi | Ví dụ dùng |
|---|---|---|---|---|
| **Key-value** | `key → value` | Redis, DynamoDB, Memcached | Tra theo khóa cực nhanh | Cache, session, **giữ ghế có TTL**, rate limit |
| **Document** | Tài liệu JSON lồng nhau | MongoDB, Couchbase | Dữ liệu dạng cây, schema linh hoạt, đọc cả cụm một lần | Catalog sản phẩm, nội dung CMS |
| **Wide-column** | Hàng → nhiều cột động, phân theo partition key | Cassandra, ScyllaDB, HBase | **Ghi** khối lượng cực lớn, scale ngang | Log sự kiện, IoT, lịch sử hoạt động |
| **Graph** | Đỉnh + cạnh | Neo4j | Truy vấn quan hệ nhiều tầng | Mạng xã hội, gợi ý, phát hiện gian lận |

Thêm: **search engine** (Elasticsearch/OpenSearch: full-text, gợi ý), **time-series** (InfluxDB, TimescaleDB: metrics).

## 3. Thiết kế theo truy vấn

Với SQL: chuẩn hóa dữ liệu trước, truy vấn kiểu gì cũng được (JOIN).
Với NoSQL: **liệt kê truy vấn trước**, rồi thiết kế dữ liệu cho đúng những truy vấn đó (thường **phi chuẩn hóa**, lặp dữ liệu).

Ví dụ document cho trang chi tiết sự kiện (đọc một lần là đủ hiển thị):
```json
{
  "_id": "evt-42",
  "name": "Rock Night",
  "startsAt": "2027-03-01T12:00:00Z",
  "venue": { "name": "Nhà hát Hòa Bình", "city": "TP.HCM" },
  "zones": [
    { "name": "VIP", "price": 1500000, "rows": "A-C" },
    { "name": "Standard", "price": 500000, "rows": "D-J" }
  ],
  "artists": ["Band X", "Band Y"]
}
```
Rất tiện để **đọc**. Nhưng nếu tên địa điểm đổi, phải sửa mọi document chứa nó.

## 4. Đánh đổi

| | Quan hệ (PostgreSQL) | NoSQL (tùy loại) |
|---|---|---|
| Schema | Chặt, ràng buộc ở DB | Linh hoạt (nhưng vẫn **có** schema, chỉ là nằm trong code) |
| Transaction nhiều bản ghi | Mạnh (ACID) | Thường hạn chế (MongoDB có transaction nhưng tốn) |
| JOIN, truy vấn tùy ý | Mạnh | Yếu; thiết kế theo truy vấn biết trước |
| Scale ghi ngang | Khó hơn (sharding, [G9.02](../gd9-system-design/02-replication-sharding.md)) | Thường dễ hơn (Cassandra, DynamoDB) |
| Nhất quán | Mạnh | Thường cấu hình được; nhiều hệ mặc định eventual ([G9.03](../gd9-system-design/03-cap-consistency.md)) |

PostgreSQL hiện đại cũng có **JSONB** (lưu và index JSON), **full-text search**, **extension** (TimescaleDB, pgvector). Nhiều trường hợp "cần NoSQL" thực ra PostgreSQL làm tốt.

## 5. Polyglot persistence

Dùng **nhiều loại** lưu trữ, mỗi loại cho việc nó giỏi nhất. Cái giá: vận hành nhiều hệ thống hơn, và phải **đồng bộ** dữ liệu giữa chúng.

## Trong TicketHub

| Dữ liệu | Lưu ở | Vì sao |
|---|---|---|
| Sự kiện, ghế, booking, khách | **PostgreSQL** | Nguồn sự thật; cần transaction, ràng buộc, không bán trùng |
| Giữ ghế tạm thời (M8, flash sale) | **Redis** | Tốc độ, TTL tự hết hạn, thao tác nguyên tử ([G4.10](10-caching-redis.md)) |
| Cache sơ đồ ghế, trang sự kiện | **Redis** | Đọc rất nhiều |
| Tìm kiếm sự kiện full-text (tùy chọn) | PostgreSQL full-text, sau này OpenSearch | Bắt đầu đơn giản |

**Không** chọn MongoDB làm DB chính: lõi của TicketHub là **tính nhất quán** khi bán ghế, đúng thế mạnh của database quan hệ.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Chọn NoSQL vì "nhanh hơn" chung chung | Nhanh **cho kiểu truy cập nào**? |
| "Schemaless nên khỏi thiết kế" | Schema vẫn tồn tại, chỉ là trong code; thiết kế theo truy vấn |
| Dữ liệu tiền, tồn kho cần ACID đặt ở store eventual | Dùng DB có transaction mạnh |
| Thêm 4 loại database cho app nhỏ | Mỗi DB thêm là thêm chi phí vận hành |

## Tóm tắt

- Key-value, document, wide-column, graph (+ search, time-series): mỗi loại giỏi một kiểu truy cập.
- NoSQL: thiết kế theo truy vấn, thường phi chuẩn hóa; đánh đổi JOIN/transaction lấy scale/linh hoạt.
- PostgreSQL (kèm JSONB) đủ cho rất nhiều trường hợp. TicketHub: PostgreSQL làm nguồn sự thật, Redis cho TTL/cache.

## Bài tập

1. Chọn loại lưu trữ cho: (a) lịch sử click của 50 triệu người dùng; (b) "bạn của bạn tôi cũng đi concert này"; (c) giỏ hàng tạm 15 phút; (d) đơn hàng và thanh toán.
2. Thiết kế document MongoDB cho "trang booking của tôi" (danh sách booking kèm tên sự kiện, ngày, ghế). Nếu sự kiện đổi ngày, phải làm gì?
3. Nêu 2 lý do TicketHub không dùng Redis làm nơi lưu booking chính thức.

<details>
<summary>Xem đáp án</summary>

1. (a) Wide-column (Cassandra) hoặc time-series; (b) graph; (c) key-value có TTL (Redis); (d) quan hệ (PostgreSQL).
2. Mỗi document một booking: `{ _id, customerId, event: { id, name, startsAt }, seats: ["A1","A2"], total }`. Khi sự kiện đổi ngày phải cập nhật **mọi** booking chứa sự kiện đó (thường qua job hoặc event `EventRescheduled`), chấp nhận có lúc chưa nhất quán.
3. (a) Redis chủ yếu ở bộ nhớ; cấu hình persistence có thể mất dữ liệu gần nhất khi sập. (b) Không có ràng buộc, JOIN, transaction nhiều bảng như PostgreSQL. Booking là dữ liệu tiền bạc, cần độ bền và kiểm toán.

</details>

## Đọc thêm

- *Designing Data-Intensive Applications*, chương 2–3
- *NoSQL Distilled* (Sadalage & Fowler)
- MongoDB docs: "Data Modeling"; Alex DeBrie: *The DynamoDB Book*
