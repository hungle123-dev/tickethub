# G4.09 — NoSQL

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–2 giờ |
| **Cần biết trước** | [G0.17 Lý thuyết CSDL](../gd0-nen-tang/17-ly-thuyet-csdl.md) (mô hình quan hệ, chuẩn hóa, ACID) · [G0.07 Hash map](../gd0-nen-tang/07-hash-map-set.md) · [G4.06 Transaction](06-transaction.md) · [G4.07 Locking](07-locking-db.md) |
| **Dùng cho** | **M3**: chốt PostgreSQL + Redis, viết ADR lựa chọn lưu trữ · [G4.10 Redis](10-caching-redis.md) · M6–M8: log, metrics, tìm kiếm, scale |
| **Roadmap** | GĐ4 — Database: NoSQL (document, key-value, wide-column; khi nào dùng loại nào) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Liệt kê các mẫu truy cập** (access pattern) của một hệ thống trước khi chọn database, và giải thích vì sao đó là câu hỏi đầu tiên chứ không phải "SQL hay NoSQL".
2. **Mô tả** bốn họ NoSQL chính (key-value, document, wide-column, graph): dữ liệu được tổ chức thế nào, truy vấn nào nhanh, truy vấn nào gần như không làm được.
3. **Mô hình hóa cùng một dữ liệu TicketHub** theo từng họ, và chỉ ra dữ liệu nào hợp, dữ liệu nào không hợp với từng họ, có lý do.
4. **Dùng JSONB và full-text của PostgreSQL** cho những nhu cầu hay bị coi là "phải dùng NoSQL".
5. **Bảo vệ** lựa chọn PostgreSQL + Redis cho M3 bằng lập luận và đánh đổi cụ thể, kể cả cái giá của việc vận hành hai hệ thống.

## Bản đồ bài học

```
 1. Bài toán: "có nên dùng MongoDB?" ──► 2. Mẫu truy cập của TicketHub
                                                   │
       ┌───────────────────────────────────────────┘
       ▼
 3. Key-value ──► 4. Document ──► 5. Wide-column ──► 6. Graph ──► 7. Search, time-series
                                                                        │
 10. PostgreSQL + Redis cho M3 ◄── 9. PostgreSQL làm được bao nhiêu ◄── 8. Đánh đổi bên dưới
       │
       ▼
 11. Luyện tập ──► 12. Áp dụng M3 ──► 13. Sai lầm ──► 14. Phỏng vấn ──► 15. Ôn tập
```

---

## 1. Bài toán: "có nên dùng MongoDB thay PostgreSQL không?"

### 1.1. Tình huống

Bắt đầu M3, bạn đọc một bài blog: "Chúng tôi chuyển sang MongoDB và API nhanh gấp 5 lần". Một người bạn khuyên: "Làm app bán vé thì dùng Cassandra, Netflix dùng mà". Một người khác: "NoSQL không cần thiết kế schema, code nhanh hơn".

Cả ba lời khuyên đều trả lời một câu hỏi **sai**. "SQL hay NoSQL?" giống câu hỏi "nên mua xe tải hay xe máy?". Không ai trả lời được nếu chưa biết bạn định **chở cái gì, đi đường nào, bao nhiêu chuyến một ngày**.

### 1.2. Ví dụ đời thường: tủ đồ trong nhà

- **Tủ có ngăn đánh số** (key-value): biết số ngăn thì lấy đồ trong một giây. Nhưng hỏi "cái áo màu xanh nằm ngăn nào?" thì phải mở từng ngăn.
- **Hộp đồ theo bộ** (document): mỗi hộp chứa trọn một bộ quần áo đi tiệc, kèm giày, kèm cà vạt. Lấy cả bộ thì một lần là xong. Nhưng muốn đếm "nhà mình có bao nhiêu đôi giày" thì phải lục từng hộp, và đôi giày dùng cho hai bộ thì phải mua hai đôi.
- **Tủ hồ sơ xếp theo ngày** (wide-column): cực kỳ nhanh để nhét thêm giấy vào ngày hôm nay, hay đọc mọi giấy của một ngày. Hỏi kiểu khác thì phải lật cả tủ.
- **Bảng ghim chỉ đỏ** (graph): ai quen ai, ai đi cùng ai. Lần theo sợi chỉ ba bước rất nhanh.
- **Sổ cái kế toán có đối chiếu** (quan hệ): mọi thứ ghi một lần, đúng một chỗ, có quy tắc kiểm tra, hỏi kiểu gì cũng trả lời được. Đổi lại, gom một "bộ đầy đủ" phải đi lấy từ nhiều trang (JOIN).

Không tủ nào "tốt hơn" tủ nào. Mỗi tủ tối ưu cho **một kiểu lấy đồ**.

### 1.3. Vì sao "NoSQL nhanh hơn" là câu vô nghĩa

"Nhanh hơn" luôn phải đi kèm "**cho truy vấn nào, ở quy mô nào, với đảm bảo nhất quán nào**". Câu chuyện "nhanh gấp 5 lần" thường là:

- Dữ liệu được **phi chuẩn hóa** (lưu sẵn kết quả đã JOIN) cho đúng một trang hiển thị. Trang đó nhanh lên; các trang khác và việc cập nhật thì chậm đi hoặc phức tạp hơn.
- Hoặc đảm bảo bị **nới lỏng**: ghi được xác nhận trước khi chắc chắn bền vững, đọc có thể thấy dữ liệu hơi cũ.
- Hoặc database cũ chưa có index đúng ([G4.05](05-index.md)). Thêm index vào PostgreSQL cũng sẽ "nhanh gấp 5 lần".

**NoSQL** ("Not only SQL") là tên chung cho các database **không theo mô hình quan hệ**. Chúng thường **đánh đổi** một phần thứ mà database quan hệ mạnh (JOIN, transaction nhiều bản ghi, schema chặt do database kiểm tra, truy vấn tùy ý) để lấy thứ khác (dễ scale ngang, mô hình dữ liệu khớp một kiểu truy cập, tốc độ cho đúng một kiểu truy vấn). Học NoSQL là học **những đánh đổi đó**.

---

## 2. Bắt đầu từ mẫu truy cập của TicketHub

### 2.1. Liệt kê truy vấn trước, chọn database sau

Một **mẫu truy cập** (access pattern) là một câu hỏi hệ thống phải trả lời thường xuyên, kèm tần suất và yêu cầu. Với TicketHub ở M3–M8:

| # | Mẫu truy cập | Đọc/ghi | Tần suất lúc mở bán | Yêu cầu quan trọng nhất |
|---|---|---|---|---|
| AP1 | Xem trang sự kiện (tên, ngày, địa điểm, khu, giá) | Đọc | Rất cao | Nhanh; dữ liệu cũ vài giây chấp nhận được |
| AP2 | Xem sơ đồ ghế một sự kiện | Đọc | Rất cao | Nhanh; cũ 1–2 giây chấp nhận được |
| AP3 | Giữ ghế (tất cả hoặc không, có TTL) | Ghi, tranh chấp cao | Cao, dồn vào vài phút | **Không bao giờ giữ trùng** |
| AP4 | Xác nhận đặt vé: đổi ghế, tạo booking, tạo vé, ghi thanh toán | Ghi nhiều bảng | Trung bình | **Nguyên tử, bền vững**, là tiền thật |
| AP5 | "Vé của tôi": các booking của một khách | Đọc | Thấp | Đúng, đầy đủ |
| AP6 | Báo cáo cho ban tổ chức: doanh thu theo khu, theo ngày, tỉ lệ lấp đầy | Đọc, tổng hợp | Thấp | Truy vấn **tùy ý**, đổi theo yêu cầu |
| AP7 | Tìm sự kiện theo tên, không dấu ("dem nhac" ra "Đêm nhạc") | Đọc | Trung bình | Khớp mờ, bỏ dấu |
| AP8 | Ghi lượt quét vé ở cổng (M9 check-in) | Ghi | Cao vào giờ mở cửa | Ghi nhanh, chỉ thêm, đọc theo sự kiện và thời gian |
| AP9 | "Khách đi Rock Night thường đi sự kiện nào khác?" | Đọc | Thấp | Quan hệ nhiều bước |

Hãy nhìn cột cuối. AP3, AP4 đòi **tính nhất quán tuyệt đối**. AP6 đòi **truy vấn tùy ý**. AP1, AP2 đòi **đọc nhanh, chấp nhận hơi cũ**. AP8 đòi **ghi nhanh chỉ thêm**. Không có một database nào giỏi nhất ở tất cả. Phần còn lại của bài đi qua từng họ NoSQL và hỏi: nó giỏi mẫu truy cập nào ở bảng trên?

### 2.2. Hai triết lý thiết kế dữ liệu

| | Quan hệ (PostgreSQL) | Phần lớn NoSQL |
|---|---|---|
| Bắt đầu từ | **Dữ liệu là gì**: thực thể và quan hệ, chuẩn hóa ([G0.17](../gd0-nen-tang/17-ly-thuyet-csdl.md)) | **Truy vấn là gì**: liệt kê mẫu truy cập trước |
| Lưu một sự thật | Đúng **một chỗ** | Có thể **lặp ở nhiều chỗ**, mỗi chỗ phục vụ một truy vấn (phi chuẩn hóa) |
| Truy vấn mới chưa lường trước | Thường viết được bằng JOIN + index | Thường phải **thêm cấu trúc dữ liệu mới** và chép dữ liệu sang |
| Ai kiểm tra schema | Database (schema-on-write) | Thường là code đọc dữ liệu (schema-on-read) |

Câu "NoSQL không cần schema" là ngộ nhận. Schema **vẫn tồn tại**: code của bạn vẫn kỳ vọng document có trường `startsAt` kiểu ngày. Chỉ là không ai kiểm tra lúc ghi, nên lỗi lộ ra lúc đọc, có khi vài tháng sau.

---

## 3. Key-value: tủ có ngăn đánh số

### 3.1. Mô hình

Một bảng băm khổng lồ ([G0.07](../gd0-nen-tang/07-hash-map-set.md)): `key → value`. Database **không hiểu** value bên trong (hoặc chỉ hiểu một ít); nó chỉ biết lấy, đặt, xóa theo key, trong thời gian gần như O(1).

Đại diện: **Redis** (trong bộ nhớ, value có nhiều kiểu cấu trúc: string, hash, list, set, sorted set...), **Memcached** (cache thuần), **DynamoDB** (dịch vụ của AWS, key-value kiêm document, lưu bền trên đĩa).

### 3.2. TicketHub trong key-value

```
hold:1:A1           → "h-an"                    TTL 600 giây
hold:1:A2           → "h-an"                    TTL 600 giây
seatmap:1           → "<JSON sơ đồ ghế đã render>"   TTL 2 giây (cache)
rate:customer:u1    → 17                        TTL 60 giây (đếm request)
idem:7f3c...        → "<response đã trả>"       TTL 24 giờ (idempotency key)
```

Giữ ghế bằng Redis (chi tiết ở [G4.10](10-caching-redis.md)):

```
SET hold:1:A1 h-an NX EX 600
```

- `NX`: chỉ đặt nếu key **chưa tồn tại**. Trả `OK` nếu đặt được, `(nil)` nếu đã có người giữ.
- `EX 600`: key tự biến mất sau 600 giây. Đây chính là TTL của SEAT-03, nhưng Redis tự lo việc hết hạn, không cần heap.

Đây là "cập nhật có điều kiện" của [G4.07](07-locking-db.md) phiên bản key-value: kiểm tra và ghi trong **một lệnh**.

### 3.3. Bên trong: vì sao một lệnh Redis là nguyên tử?

Redis thực thi các lệnh **lần lượt từng lệnh một** trên một luồng chính. Hai client cùng gửi `SET ... NX` cho `hold:1:A1` thì một lệnh chạy xong hoàn toàn rồi lệnh kia mới chạy: không có khe hở check-then-act. Vì dữ liệu nằm trong RAM, mỗi lệnh đơn giản chỉ tốn vài micro giây, nên chạy tuần tự vẫn phục vụ được rất nhiều lệnh mỗi giây.

Hệ quả cần nhớ:

- **Một** lệnh là nguyên tử. **Nhiều** lệnh liên tiếp thì không. Giữ A1 **và** A2 theo kiểu tất cả hoặc không cần `MULTI/EXEC` có kiểm tra, hoặc một Lua script chạy trọn trên server ([G4.10](10-caching-redis.md)).
- Một lệnh chậm (ví dụ `KEYS *` trên hàng triệu key) **chặn mọi client khác** trong lúc nó chạy.

### 3.4. Hợp và không hợp

| Dữ liệu TicketHub | Hợp key-value? | Vì sao |
|---|---|---|
| Lượt giữ ghế có TTL (AP3) | ✅ | Tra theo key xác định, cần TTL, cần thao tác nguyên tử, sống ngắn |
| Cache sơ đồ ghế, trang sự kiện (AP1, AP2) | ✅ | Đọc theo key, chấp nhận cũ vài giây, mất thì tính lại được |
| Đếm rate limit (M7), idempotency key | ✅ | Bộ đếm có TTL, tra theo key |
| Booking, vé, thanh toán (AP4, AP5) | ❌ | Dữ liệu tiền bạc cần bền vững tuyệt đối; cần truy vấn "mọi booking của khách u1" mà key-value không hỗ trợ tự nhiên |
| Báo cáo doanh thu (AP6) | ❌ | Không có truy vấn tùy ý, không có tổng hợp |

**Về độ bền của Redis.** Redis lưu dữ liệu trong RAM và có hai cơ chế ghi xuống đĩa: **RDB** (chụp toàn bộ dữ liệu định kỳ) và **AOF** (ghi nhật ký từng lệnh). Cấu hình phổ biến cho AOF là `appendfsync everysec`: đẩy xuống đĩa mỗi giây, nên khi máy sập có thể mất khoảng một giây ghi cuối. Với lượt giữ ghế, mất một giây dữ liệu nghĩa là vài khách phải bấm giữ lại: chấp nhận được. Với booking đã trả tiền: không chấp nhận được.

**Một cái bẫy ít người biết:** khi Redis đầy bộ nhớ, nó xử lý theo `maxmemory-policy`. Các chính sách `volatile-*` **xóa bớt key có TTL**, mà lượt giữ ghế đều có TTL! Một Redis dùng để giữ ghế phải để chính sách `noeviction` (từ chối ghi khi đầy, mặc định của Redis) và tách riêng khỏi Redis dùng làm cache (nơi bị xóa bớt là bình thường).

---

## 4. Document: hộp đồ theo bộ

### 4.1. Mô hình

Mỗi bản ghi là một **document**: một cây JSON (MongoDB lưu dạng nhị phân BSON) có thể lồng nhau. Database **hiểu** cấu trúc bên trong: truy vấn được theo trường lồng, đánh index được trường lồng. Các document cùng loại nằm trong một **collection** (gần giống bảng, nhưng không bắt buộc mọi document cùng cấu trúc).

Đại diện: **MongoDB**, Couchbase. DynamoDB cũng lưu được document.

### 4.2. Trang sự kiện trong một document

```json
{
  "_id": "evt-1",
  "name": "Rock Night",
  "startsAt": "2027-03-01T13:00:00Z",
  "venue": { "name": "Nhà hát Hòa Bình", "city": "TP.HCM" },
  "zones": [
    { "name": "VIP", "price": 1500000, "rows": "A-B" },
    { "name": "Standard", "price": 500000, "rows": "C-J" }
  ],
  "artists": ["Band X", "Band Y"]
}
```

Hiển thị trang sự kiện (AP1) cần **một** lần đọc, không JOIN. Đó là thế mạnh thật của document: dữ liệu hay được đọc **cùng nhau** thì lưu **cùng nhau**.

Cái giá: tên địa điểm "Nhà hát Hòa Bình" được **chép** vào mọi sự kiện tổ chức ở đó. Nhà hát đổi tên thì phải sửa mọi document chứa nó. Trong mô hình quan hệ, tên đó nằm ở đúng một dòng của bảng `venues`.

### 4.3. Giữ ghế trong document có được không?

Được, nếu cả sơ đồ ghế nằm trong document sự kiện. MongoDB đảm bảo **cập nhật một document là nguyên tử**, và câu cập nhật có thể kèm điều kiện:

```js
db.events.updateOne(
  { _id: "evt-1", seats: { $elemMatch: { code: "A1", status: "AVAILABLE" } } },
  { $set: { "seats.$.status": "HELD", "seats.$.holdId": "h-an" } }
)
// modifiedCount: 1 → giữ được; 0 → ghế không còn trống
```

Nhận ra không? Y hệt `UPDATE ... WHERE status = 'AVAILABLE'` rồi kiểm tra số dòng ở [G4.07](07-locking-db.md). Ý tưởng compare-and-swap đi theo bạn sang mọi database.

Nhưng cách này có giới hạn rõ ràng:

- **Document nóng.** Mọi lượt giữ ghế của Rock Night cùng ghi vào **một** document. Database chỉ cho một thao tác ghi sửa một document tại một thời điểm, nên lúc mở bán, mọi người xếp hàng trên đúng một document, kể cả những người giữ các ghế khác nhau. Trong PostgreSQL, giữ A1 và giữ J20 là hai dòng khác nhau, không chờ nhau.
- **Giới hạn kích thước.** Một document MongoDB tối đa 16 MB. Sân vận động 50.000 ghế, mỗi ghế vài chục byte, vẫn lọt; nhưng document càng to thì mỗi lần ghi càng tốn.
- **Xác nhận đặt vé đụng nhiều document**: đổi ghế trong document sự kiện, tạo document booking, ghi thanh toán. MongoDB có transaction nhiều document (khi chạy dạng replica set), nhưng đó không phải con đường "tự nhiên" của mô hình document; tài liệu của chính MongoDB khuyên thiết kế để hạn chế cần đến nó.

### 4.4. "Vé của tôi" (AP5) dạng document

```json
{
  "_id": "bk-9f2c",
  "customerId": "u1",
  "event": { "id": "evt-1", "name": "Rock Night", "startsAt": "2027-03-01T13:00:00Z" },
  "seats": ["A1", "A2"],
  "total": { "amount": "3000000", "currency": "VND" },
  "status": "CONFIRMED"
}
```

Đọc "vé của tôi" chỉ cần một truy vấn theo `customerId` (có index). Nhưng tên và giờ sự kiện bị chép vào **mọi** booking. Ban tổ chức dời Rock Night sang 21:00 thì phải cập nhật hàng nghìn booking, thường bằng một job chạy nền, và trong lúc job chạy, có khách thấy giờ cũ, có khách thấy giờ mới.

### 4.5. Hợp và không hợp

| Dữ liệu TicketHub | Hợp document? | Vì sao |
|---|---|---|
| Thông tin hiển thị sự kiện (AP1) | ✅ | Dạng cây, đọc cả cụm, ít sửa |
| Thuộc tính tùy biến của sự kiện (thể loại, giới hạn tuổi, nghệ sĩ...) | ✅ | Mỗi loại sự kiện có trường khác nhau. Nhưng xem mục 9: PostgreSQL có JSONB |
| Giữ ghế lúc mở bán (AP3) | ⚠️ | Làm được nguyên tử trong một document, nhưng document nóng thành nút cổ chai |
| Xác nhận đặt vé (AP4) | ⚠️ | Đụng nhiều document, cần transaction nhiều document |
| Báo cáo tùy ý (AP6) | ⚠️ | Có aggregation pipeline, nhưng JOIN (`$lookup`) giữa các collection không phải thế mạnh |

---

## 5. Wide-column: tủ hồ sơ xếp theo ngày

### 5.1. Mô hình

Đại diện: **Apache Cassandra**, ScyllaDB, HBase. Dữ liệu nằm trong bảng (trông giống SQL), nhưng cách tổ chức khác hẳn:

- **Partition key** quyết định dữ liệu nằm trên **máy nào** trong cụm (băm partition key để chọn máy). Mọi dòng cùng partition key nằm cạnh nhau trên cùng một nhóm máy.
- **Clustering column** quyết định **thứ tự sắp xếp** các dòng bên trong một partition.
- Truy vấn hiệu quả gần như chỉ có một dạng: **"cho tôi partition X, lọc/sắp theo clustering column"**. Truy vấn không chỉ rõ partition key thì phải hỏi mọi máy trong cụm; Cassandra từ chối mặc định (bắt bạn ghi `ALLOW FILTERING` để thừa nhận mình đang làm điều đắt).

### 5.2. TicketHub: lượt quét vé ở cổng (AP8)

Giờ mở cửa sân vận động, 40.000 vé được quét trong một tiếng. Truy vấn cần: "các lượt quét của sự kiện 1 trong ngày hôm nay, mới nhất trước".

```sql
-- CQL (ngôn ngữ truy vấn của Cassandra, trông giống SQL)
CREATE TABLE checkins_by_event_day (
  event_id    bigint,
  day         date,
  scanned_at  timestamp,
  ticket_code text,
  gate        text,
  PRIMARY KEY ((event_id, day), scanned_at, ticket_code)
) WITH CLUSTERING ORDER BY (scanned_at DESC, ticket_code ASC);
```

- `(event_id, day)` là partition key: dữ liệu của một sự kiện trong một ngày nằm cùng một chỗ, đọc một lần là đủ.
- Có `day` trong partition key để một partition không phình mãi.
- Ghi chỉ là **nối thêm** (append), cực rẻ: Cassandra ghi vào bộ nhớ và một file nhật ký tuần tự, sắp xếp và gộp file về sau.

Muốn thêm truy vấn "mọi lượt quét của **vé** XYZ"? Phải tạo **thêm một bảng** `checkins_by_ticket` với partition key là `ticket_code`, và **ghi vào cả hai bảng** mỗi lần quét. Một bảng cho mỗi truy vấn: đó là cách sống của wide-column.

### 5.3. Hợp và không hợp

| Dữ liệu TicketHub | Hợp wide-column? | Vì sao |
|---|---|---|
| Lượt quét vé, lịch sử thao tác, sự kiện "khách xem sơ đồ ghế" để phân tích (AP8) | ✅ (khi lưu lượng rất lớn) | Ghi chỉ thêm, khối lượng lớn, đọc theo partition và thời gian |
| Giữ ghế, xác nhận đặt vé (AP3, AP4) | ❌ | Cassandra có *lightweight transaction* (`INSERT ... IF NOT EXISTS`) cho một partition, nhưng nó chạy giao thức đồng thuận Paxos qua nhiều vòng mạng, đắt hơn ghi thường nhiều lần; transaction trải nhiều partition không phải thứ bạn nên thiết kế dựa vào |
| Báo cáo tùy ý (AP6) | ❌ | Không JOIN, truy vấn ngoài partition key rất đắt |

**Nhất quán điều chỉnh được.** Mỗi câu đọc/ghi Cassandra chọn mức nhất quán: `ONE` (một bản sao trả lời là đủ: nhanh, có thể đọc dữ liệu cũ), `QUORUM` (đa số bản sao), `ALL`. Nếu ghi và đọc đều `QUORUM` thì đọc luôn thấy lần ghi gần nhất đã thành công. Đây là ví dụ cụ thể của các mức nhất quán ở [G9.03](../gd9-system-design/03-cap-consistency.md).

> 💬 **Nói thật:** 40.000 lượt quét mỗi giờ là khoảng 11 lượt mỗi giây. PostgreSQL ghi con số đó dễ dàng. Wide-column chỉ đáng cân nhắc khi lượng ghi lên tới hàng chục nghìn mỗi giây liên tục, hoặc cần một cụm nhiều máy, nhiều trung tâm dữ liệu. TicketHub học nó để **biết khi nào cần**, không phải để dùng ở M3.

---

## 6. Graph: bảng ghim chỉ đỏ

### 6.1. Mô hình

Đỉnh (node) và cạnh (relationship), **cả hai** đều có thuộc tính. Database lưu cạnh như con trỏ trực tiếp giữa các đỉnh, nên đi từ một đỉnh sang hàng xóm không cần tra index toàn bảng như một JOIN. Đại diện: **Neo4j** (ngôn ngữ truy vấn Cypher).

### 6.2. TicketHub: "khách đi Rock Night thường đi sự kiện nào khác?" (AP9)

```
(:Customer {id: "u1"}) -[:ATTENDED]-> (:Event {name: "Rock Night"})
(:Customer {id: "u1"}) -[:ATTENDED]-> (:Event {name: "Jazz Day"})
```

```cypher
MATCH (c:Customer)-[:ATTENDED]->(:Event {name: 'Rock Night'}),
      (c)-[:ATTENDED]->(other:Event)
WHERE other.name <> 'Rock Night'
RETURN other.name, count(c) AS fans
ORDER BY fans DESC
LIMIT 5
```

Câu này viết được bằng SQL (một self-join trên bảng booking). Graph database thật sự vượt trội khi số bước **nhiều và không cố định**: "bạn của bạn của bạn", hay **phát hiện gian lận**: tìm cụm tài khoản chung thẻ thanh toán, chung thiết bị, chung địa chỉ, nối với nhau qua 4–5 bước. Trong SQL, mỗi bước là một JOIN nữa, và số bước không cố định thì cần truy vấn đệ quy (`WITH RECURSIVE`).

### 6.3. Hợp và không hợp

| Dữ liệu TicketHub | Hợp graph? | Vì sao |
|---|---|---|
| Gợi ý sự kiện, phát hiện cụm tài khoản đáng ngờ mua vé để bán lại (M7+) | ✅ | Quan hệ nhiều bước |
| Đường đi từ cửa vào tới ghế (SEAT-09) | ❌ (không cần) | Đúng là một đồ thị, nhưng chỉ vài nghìn ô, nằm gọn trong bộ nhớ; BFS/Dijkstra trong Java ([G0.11](../gd0-nen-tang/11-graph.md)) là đủ |
| Giữ ghế, booking, báo cáo | ❌ | Không phải bài toán quan hệ nhiều bước |

---

## 7. Hai loại nữa: search engine và time-series

| Loại | Đại diện | Giỏi | TicketHub |
|---|---|---|---|
| **Search engine** | Elasticsearch, OpenSearch | Tìm kiếm toàn văn, khớp mờ, bỏ dấu, xếp hạng theo độ liên quan, gợi ý khi gõ | AP7 khi số sự kiện rất lớn. Ở M0 bạn dùng trie (SEAT-06); ở M3 PostgreSQL làm được (mục 9.2) |
| **Time-series** | Prometheus, InfluxDB, TimescaleDB (extension của PostgreSQL) | Chuỗi số theo thời gian: nén tốt, tổng hợp theo khoảng thời gian | Metrics ở M6 ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)): Prometheus chính là một time-series database |

Search engine thường là **bản sao phục vụ tìm kiếm**, không phải nguồn sự thật: dữ liệu gốc nằm ở PostgreSQL và được đồng bộ sang (với độ trễ). Mất index tìm kiếm thì dựng lại từ PostgreSQL.

---

## 8. Bên dưới các nhãn: những đánh đổi thật sự

Bỏ qua tên sản phẩm, mọi lựa chọn lưu trữ là trả lời vài câu hỏi:

| Câu hỏi | PostgreSQL | Redis | MongoDB | Cassandra |
|---|---|---|---|---|
| Transaction nhiều bản ghi? | Có, ACID đầy đủ | `MULTI/EXEC`, Lua script, trên một máy | Có (replica set), nên hạn chế dùng | Không theo nghĩa đó; lightweight transaction cho một partition |
| Ai kiểm tra schema? | Database (`NOT NULL`, `CHECK`, khóa ngoại, unique) | Không ai | Mặc định không ai (có tùy chọn schema validation) | Kiểu cột, không có khóa ngoại |
| Truy vấn tùy ý, JOIN? | Mạnh | Không | Hạn chế (`$lookup`) | Không |
| Dữ liệu sống ở đâu? | Đĩa, có WAL | RAM, tùy chọn ghi đĩa (mục 3.4) | Đĩa | Đĩa |
| Scale ghi ngang (thêm máy để ghi nhiều hơn)? | Khó hơn: một máy chính nhận ghi; muốn hơn phải sharding ([G9.02](../gd9-system-design/02-replication-sharding.md)) | Redis Cluster chia key theo slot | Sharding có sẵn | Thiết kế ra để làm việc này |
| Nhất quán mặc định | Mạnh (một máy chính) | Mạnh trên một máy; bản sao bất đồng bộ | Đọc từ primary: mạnh; đọc từ bản sao: có thể cũ | Chọn theo từng câu (`ONE`, `QUORUM`, `ALL`) |

Hai bài học từ bảng:

1. **"Scale ngang dễ" có giá:** để chia dữ liệu lên nhiều máy, database phải từ bỏ hoặc làm đắt những thao tác đụng dữ liệu trên nhiều máy: JOIN, transaction, ràng buộc unique toàn cục. Đó là lý do NoSQL scale dễ hơn, không phải phép màu.
2. **Phi chuẩn hóa chuyển việc từ lúc đọc sang lúc ghi.** Đọc nhanh hơn vì dữ liệu đã gom sẵn; ghi phức tạp hơn vì một sự thật phải cập nhật ở nhiều nơi, và giữa các lần cập nhật đó dữ liệu không nhất quán.

---

## 9. PostgreSQL làm được bao nhiêu "việc của NoSQL"?

Trước khi thêm một database mới, hãy hỏi: PostgreSQL có làm được không? Câu trả lời thường xuyên là có.

### 9.1. JSONB: document bên trong bảng quan hệ

Thuộc tính sự kiện khác nhau theo loại (concert có nghệ sĩ và giới hạn tuổi, hội thảo có diễn giả và chủ đề). Thay vì thêm 20 cột hay chuyển sang MongoDB, thêm một cột `JSONB`:

```sql
ALTER TABLE events ADD COLUMN attributes JSONB NOT NULL DEFAULT '{}';

UPDATE events
   SET attributes = '{"genre": "rock", "ageLimit": 16, "artists": ["Band X", "Band Y"]}'
 WHERE id = 1;

CREATE INDEX idx_events_attributes ON events USING GIN (attributes jsonb_path_ops);

SELECT id, name, attributes->>'genre' AS genre, attributes->'artists' AS artists
  FROM events
 WHERE attributes @> '{"genre": "rock"}';
```
```
 id |    name    | genre |       artists
----+------------+-------+----------------------
  1 | Rock Night | rock  | ["Band X", "Band Y"]
```

(Chạy thật trên PostgreSQL 16.) Toán tử `@>` nghĩa là "chứa": tìm sự kiện có `genre` là `rock`. Index **GIN** (Generalized Inverted Index: chỉ mục ngược, ghi lại "giá trị này xuất hiện trong những dòng nào") giúp truy vấn đó không phải quét cả bảng.

Bạn được cả hai thế giới: phần dữ liệu có cấu trúc chặt (`id`, `starts_at`, ghế, booking) vẫn có ràng buộc và JOIN; phần linh hoạt nằm trong JSONB. Giới hạn: database không kiểm tra cấu trúc bên trong JSONB (trừ khi bạn tự viết `CHECK`), và JSONB không thay được cột thường cho những trường bạn hay lọc, sắp xếp, JOIN.

### 9.2. Tìm kiếm bỏ dấu tiếng Việt (AP7)

Extension `unaccent` có sẵn trong bản PostgreSQL chính thức:

```sql
CREATE EXTENSION IF NOT EXISTS unaccent;

SELECT unaccent('Đêm nhạc Trịnh');
-- Dem nhac Trinh

SELECT name FROM events
 WHERE unaccent(lower(name)) LIKE unaccent(lower('dem nh')) || '%';
-- Đêm nhạc Trịnh
```

(Cũng chạy thật.) Đây là bản database của SEAT-06 (tìm theo tiền tố, không phân biệt hoa thường, bỏ dấu). Muốn nhanh trên bảng lớn thì cần index phù hợp ([G4.05](05-index.md)); muốn tìm toàn văn có xếp hạng thì PostgreSQL có full-text search (`tsvector`, `tsquery`). Chỉ khi cần những thứ như sửa lỗi gõ, gợi ý thông minh, xếp hạng phức tạp trên khối lượng lớn mới cần OpenSearch.

### 9.3. Những thứ khác

- **Hàng đợi job**: `FOR UPDATE SKIP LOCKED` ([G4.07](07-locking-db.md)), đủ cho lưu lượng vừa phải trước khi cần RabbitMQ/Kafka ([G4.11](11-message-queue.md)).
- **Time-series**: extension TimescaleDB. **Vector cho tìm kiếm ngữ nghĩa**: extension pgvector.
- **Key-value đơn giản**: một bảng hai cột với khóa chính. Thiếu TTL tự động và tốc độ của RAM, nhưng đủ cho nhiều việc.

> 💬 **Nói thật:** "PostgreSQL làm được" không có nghĩa là "PostgreSQL luôn tốt nhất". Nó có nghĩa là **bắt đầu** với PostgreSQL, đo, và chỉ thêm hệ thống mới khi có số liệu cho thấy cần. Mỗi database thêm vào là thêm một thứ phải cài, sao lưu, giám sát, nâng cấp, bảo mật, và thêm một nơi dữ liệu có thể lệch nhau.

---

## 10. Vì sao M3 chọn PostgreSQL + Redis

### 10.1. Mỗi dữ liệu một chỗ

| Dữ liệu | Lưu ở | Mẫu truy cập | Lý do |
|---|---|---|---|
| Sự kiện, ghế, booking, vé, khách, thanh toán | **PostgreSQL** | AP3, AP4, AP5, AP6 | **Nguồn sự thật.** Transaction nhiều bảng, ràng buộc chống bán trùng ([G4.07](07-locking-db.md)), truy vấn tùy ý cho báo cáo, migration có kiểm soát ([G4.08](08-migration.md)) |
| Thuộc tính tùy biến của sự kiện | PostgreSQL, cột JSONB | AP1 | Linh hoạt mà không cần database thứ hai (mục 9.1) |
| Tìm sự kiện theo tên | PostgreSQL (`unaccent`, full-text) | AP7 | Đủ ở quy mô M3; xem lại ở M8 |
| Lượt giữ ghế có TTL | **Redis** | AP3 | Roadmap M3: "giữ ghế 10 phút bằng Redis TTL". `SET NX EX` nguyên tử, tự hết hạn ([G4.10](10-caching-redis.md)) |
| Cache sơ đồ ghế, trang sự kiện | **Redis** | AP1, AP2 | Đọc rất nhiều, chấp nhận cũ 1–2 giây, mất thì tính lại từ PostgreSQL |
| Rate limit (M7), idempotency key | Redis | | Bộ đếm và key có TTL |
| Lượt quét vé (M9), metrics (M6) | PostgreSQL / Prometheus | AP8 | Lưu lượng chưa cần wide-column |

### 10.2. Vì sao không chỉ PostgreSQL?

Nói thật: **ở quy mô M3, PostgreSQL một mình làm được hết**, kể cả lượt giữ ghế (cột `hold_expires_at` và điều kiện hết hạn trong câu `UPDATE`, [G4.07](07-locking-db.md) mục 4.6). Redis có mặt ở M3 vì hai lý do: (1) roadmap muốn bạn học TTL, cache và thao tác nguyên tử của Redis trên một bài toán thật, và (2) ở M8 (flash sale), chuyển lượt giữ và cache sang Redis giúp giảm tải ghi và đọc cho PostgreSQL đúng lúc nó căng nhất. Ghi rõ lý do này trong ADR, để người đọc sau không nghĩ "Redis là bắt buộc".

### 10.3. Vì sao không chỉ Redis?

- **Độ bền:** dữ liệu trong RAM, ghi đĩa bất đồng bộ; có thể mất khoảng một giây ghi cuối khi sập (mục 3.4). Booking là tiền.
- **Không có ràng buộc:** không unique toàn cục cho "mỗi ghế một vé còn hiệu lực", không khóa ngoại, không `CHECK`.
- **Không có truy vấn tùy ý:** "doanh thu khu VIP tuần này" phải tự viết bằng tay trên cấu trúc dữ liệu tự quản.

### 10.4. Vì sao không MongoDB làm database chính?

- Lõi giá trị của TicketHub là **không bán trùng ghế và không mất tiền**: transaction nhiều thực thể và ràng buộc. Đó là sân nhà của database quan hệ.
- Dữ liệu TicketHub **có quan hệ dày**: sự kiện ↔ ghế ↔ lượt giữ ↔ booking ↔ vé ↔ thanh toán ↔ khách. Báo cáo (AP6) cắt qua tất cả.
- Thứ document làm tốt (trang sự kiện dạng cây, thuộc tính linh hoạt) thì JSONB và cache Redis đã đáp ứng.
- MongoDB vẫn có thể làm được TicketHub. Nhưng bạn sẽ phải tự xây lại nhiều thứ PostgreSQL có sẵn, để đổi lấy những lợi ích TicketHub chưa cần.

### 10.5. Cái giá của hai hệ thống: dữ liệu ở hai nơi có thể lệch nhau

Ngay khi lượt giữ ở Redis còn booking ở PostgreSQL, bạn có một bài toán mới: **hai nơi lưu không cùng một transaction**.

```
1. Redis:   SET hold:1:A1 h-an NX EX 600   → OK          (An giữ ghế)
2. ...An thanh toán mất 9 phút 58 giây...
3. App:     kiểm tra Redis: hold:1:A1 = h-an → còn hạn
4. Redis:   key hết hạn (10 phút)
5. Redis:   Bình: SET hold:1:A1 h-binh NX EX 600 → OK
6. PostgreSQL: tạo booking A1 cho An                      ← An và Bình cùng "có" A1!
```

Bước 3 và bước 6 là check-then-act trải trên **hai hệ thống**, đúng loại lỗi của [G4.07](07-locking-db.md) mục 2. Không có transaction nào bao trùm cả Redis và PostgreSQL. Cách phòng là để **PostgreSQL có tiếng nói cuối cùng**: bước xác nhận chạy câu cập nhật có điều kiện trên bảng `seats` cùng partial unique index trên `tickets`. Nếu Bình cũng đi tới bước xác nhận, một trong hai sẽ nhận `UPDATE 0` hoặc lỗi `23505`, không bao giờ cả hai cùng thành công. Redis là "cửa ngoài" để lọc nhanh; PostgreSQL là "két sắt". Bạn sẽ thiết kế chi tiết luồng này ở [G4.10](10-caching-redis.md).

---

## 11. Luyện tập

### 11.1. Các bài

| Bài | Việc | Hình thức |
|---|---|---|
| 1 | Chọn loại lưu trữ cho 6 tình huống (dưới đây), mỗi tình huống một câu lý do | Viết |
| 2 | Thiết kế document MongoDB cho "trang booking của tôi". Nếu sự kiện đổi giờ thì phải làm gì? | Viết |
| 3 | Nêu ít nhất 3 lý do TicketHub không dùng Redis làm nơi lưu booking chính thức | Viết |
| 4 | Thực hành JSONB và `unaccent` trên PostgreSQL trong Docker | Chạy lệnh |
| 5 | Thiết kế bảng Cassandra cho truy vấn "các lượt quét của một vé" và giải thích vì sao không dùng được bảng ở mục 5.2 | Viết |
| 6 | Với tình huống mục 10.5, viết luồng xác nhận đặt vé sao cho An và Bình không bao giờ cùng có A1 | Viết |

**Bài 1, tình huống:**
(a) lịch sử click của 50 triệu người dùng, chỉ thêm, đọc theo người dùng và thời gian;
(b) "bạn của bạn tôi cũng đi concert này";
(c) giỏ hàng tạm 15 phút;
(d) đơn hàng và thanh toán;
(e) trang chi tiết sản phẩm với thuộc tính khác nhau theo loại sản phẩm, ở một hệ thống đã dùng PostgreSQL;
(f) tìm kiếm sự kiện có gợi ý sửa lỗi gõ trên 2 triệu sự kiện.

**Bài 4, các bước:**

```bash
docker run -d --name th-pg -e POSTGRES_PASSWORD=x -e POSTGRES_DB=tickethub postgres:16
docker exec -it th-pg psql -U postgres -d tickethub
```

```sql
CREATE TABLE events (
  id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name       TEXT NOT NULL,
  starts_at  TIMESTAMPTZ NOT NULL,
  attributes JSONB NOT NULL DEFAULT '{}'
);
INSERT INTO events (name, starts_at, attributes) VALUES
  ('Rock Night',      '2027-03-01 20:00+07', '{"genre": "rock", "ageLimit": 16, "artists": ["Band X", "Band Y"]}'),
  ('Đêm nhạc Trịnh',  '2027-04-01 20:00+07', '{"genre": "ballad"}'),
  ('Java Conf',       '2027-05-10 08:30+07', '{"genre": "conference", "speakers": ["A", "B", "C"]}');
CREATE INDEX idx_events_attributes ON events USING GIN (attributes jsonb_path_ops);
CREATE EXTENSION IF NOT EXISTS unaccent;
```

Viết truy vấn cho từng yêu cầu và đối chiếu kết quả:

| Yêu cầu | Kết quả mong đợi |
|---|---|
| Sự kiện thể loại `rock` | Rock Night |
| Sự kiện có trường `speakers` (gợi ý: toán tử `?`) | Java Conf |
| Sự kiện có `ageLimit` từ 16 trở lên (gợi ý: `(attributes->>'ageLimit')::int`) | Rock Night |
| Tên bắt đầu bằng "dem nh" (không dấu, không phân biệt hoa thường) | Đêm nhạc Trịnh |

### 11.2. Quy tắc tự học

- Bài 1–3, 5–6 không có đáp án duy nhất. So lập luận của bạn với đáp án mẫu: bạn có nêu **mẫu truy cập** và **đánh đổi** không?
- Mắc kẹt quá 20 phút thì mở đáp án, đọc, rồi đóng lại và tự viết lại bằng lời của mình.

<details>
<summary>🔑 Đáp án Bài 1</summary>

- **(a) Wide-column** (Cassandra/ScyllaDB), partition theo `(user_id, tháng)`, clustering theo thời gian. Ghi chỉ thêm khối lượng rất lớn, đọc theo partition. Nếu chỉ dùng để phân tích tổng hợp thì kho dữ liệu cột (data warehouse) có thể hợp hơn.
- **(b) Graph.** Quan hệ nhiều bước. Ở quy mô nhỏ, SQL với self-join hoặc `WITH RECURSIVE` vẫn làm được.
- **(c) Key-value có TTL** (Redis). Tra theo key giỏ hàng/khách, tự hết hạn, mất thì khách chọn lại được.
- **(d) Quan hệ** (PostgreSQL). Tiền bạc: transaction, ràng buộc, bền vững, kiểm toán.
- **(e) Cột JSONB trong PostgreSQL** đã có. Thêm MongoDB chỉ vì thuộc tính linh hoạt là thêm một hệ thống không cần thiết.
- **(f) Search engine** (OpenSearch/Elasticsearch) làm bản sao tìm kiếm, nguồn sự thật vẫn ở PostgreSQL. Sửa lỗi gõ và xếp hạng ở quy mô đó là thế mạnh của nó.

</details>

<details>
<summary>🔑 Đáp án Bài 2</summary>

Mỗi document một booking (mẫu ở mục 4.4), index trên `customerId`. Thông tin sự kiện cần hiển thị (`id`, `name`, `startsAt`) được **chép** vào booking để trang "vé của tôi" chỉ cần một truy vấn.

Khi sự kiện đổi giờ:
1. Cập nhật document sự kiện (nguồn sự thật cho thông tin sự kiện).
2. Phát một sự kiện nghiệp vụ `EventRescheduled`; một job chạy nền cập nhật `event.startsAt` trong **mọi** booking của sự kiện đó, theo lô.
3. Chấp nhận có một khoảng thời gian dữ liệu không nhất quán (có booking thấy giờ cũ). Nếu điều đó không chấp nhận được (ví dụ email nhắc lịch gửi giờ sai), thì **đừng chép** `startsAt`: chỉ lưu `event.id` và đọc giờ từ document sự kiện khi hiển thị, chấp nhận hai lần đọc.

Bài học: phi chuẩn hóa là một quyết định về **cái gì được phép cũ, cũ bao lâu**, không phải chỉ là mẹo tăng tốc.

</details>

<details>
<summary>🔑 Đáp án Bài 3</summary>

1. **Độ bền:** Redis giữ dữ liệu trong RAM, ghi đĩa bất đồng bộ; với `appendfsync everysec` có thể mất khoảng một giây ghi cuối khi sập. Booking đã thanh toán không được phép mất.
2. **Ràng buộc:** không có unique toàn cục, khóa ngoại, `CHECK`. Lớp phòng thủ cuối chống bán trùng ([G4.07](07-locking-db.md) mục 6) không tồn tại.
3. **Truy vấn:** "mọi booking của khách u1", "doanh thu theo khu" phải tự duy trì cấu trúc phụ (set, sorted set) và cập nhật tay mỗi lần ghi.
4. **Bộ nhớ và chính sách xóa:** dữ liệu bị giới hạn bởi RAM; cấu hình `maxmemory-policy` sai có thể khiến key bị xóa bớt.
5. **Vận hành:** sao lưu, kiểm toán, phân quyền, công cụ báo cáo cho dữ liệu tiền bạc trên PostgreSQL trưởng thành hơn nhiều.

</details>

<details>
<summary>🔑 Lời giải Bài 4</summary>

```sql
SELECT name FROM events WHERE attributes @> '{"genre": "rock"}';
SELECT name FROM events WHERE attributes ? 'speakers';
SELECT name FROM events WHERE (attributes->>'ageLimit')::int >= 16;
SELECT name FROM events WHERE unaccent(lower(name)) LIKE unaccent(lower('dem nh')) || '%';
```

Ghi chú:
- `->` trả về JSONB, `->>` trả về text. Muốn so số thì phải ép kiểu `::int`. Dòng không có `ageLimit` cho ra `NULL`, và `NULL >= 16` không đúng, nên tự động bị loại.
- Index `jsonb_path_ops` hỗ trợ `@>` nhưng **không** hỗ trợ `?`. Muốn index cho `?` thì dùng GIN với operator class mặc định (`jsonb_ops`). Với 3 dòng thì PostgreSQL quét bảng luôn; bạn chỉ thấy khác biệt khi bảng lớn và xem bằng `EXPLAIN` ([G4.05](05-index.md)).
- Câu `ageLimit` không dùng được index GIN. Nếu đó là truy vấn thường xuyên, `ageLimit` nên là một **cột thật**: JSONB dành cho phần thật sự linh hoạt.

</details>

<details>
<summary>🔑 Đáp án Bài 5</summary>

```sql
CREATE TABLE checkins_by_ticket (
  ticket_code text,
  scanned_at  timestamp,
  event_id    bigint,
  gate        text,
  PRIMARY KEY ((ticket_code), scanned_at)
) WITH CLUSTERING ORDER BY (scanned_at DESC);
```

Bảng ở mục 5.2 có partition key `(event_id, day)`. Hỏi theo `ticket_code` thì không biết partition nào chứa vé đó, phải quét mọi partition trên mọi máy, điều Cassandra từ chối nếu không có `ALLOW FILTERING`. Vì vậy cần một bảng thứ hai có partition key là `ticket_code`, và mỗi lượt quét được **ghi vào cả hai bảng**. Hai lần ghi đó không nằm chung một transaction kiểu PostgreSQL, nên cần chấp nhận (hoặc xử lý) trường hợp một bảng có dòng mà bảng kia chưa có.

</details>

<details>
<summary>🔑 Đáp án Bài 6</summary>

Nguyên tắc: Redis để lọc nhanh, **PostgreSQL quyết định**.

1. Giữ ghế: `SET hold:1:A1 <holdId> NX EX 600` cho từng ghế (nhiều ghế: Lua script, [G4.10](10-caching-redis.md)). Đồng thời ghi lượt giữ vào bảng `holds` và đặt `seats.status = 'HELD', hold_id, hold_expires_at` bằng câu cập nhật có điều kiện ([G4.07](07-locking-db.md) mục 4.6). Nếu PostgreSQL trả thiếu dòng thì xóa các key Redis vừa đặt và báo 409.
2. Xác nhận, trong **một transaction PostgreSQL**: `UPDATE seats SET status = 'BOOKED' WHERE id = ANY (...) AND status = 'HELD' AND hold_id = :holdId AND hold_expires_at > :now`, số dòng phải bằng số ghế; rồi tạo booking và vé. Partial unique index trên `tickets` là lớp cuối.
3. Bỏ qua Redis ở bước xác nhận: việc key Redis còn hay mất **không** được dùng để quyết định bán.

Với tình huống mục 10.5: khi Bình giữ A1 ở bước 5 sau khi lượt giữ của An đã hết hạn, câu `UPDATE` giữ ghế của Bình chiếm A1 trong PostgreSQL (lượt giữ cũ quá hạn được coi như trống) và đổi `hold_id` sang của Bình. Lúc An xác nhận ở bước 6, điều kiện `hold_id = h-an` không còn khớp, `UPDATE` trả 0 dòng, An nhận `HoldExpiredException`. Chỉ một người có A1. Câu hỏi "ai đúng lúc nào" được trả lời ở đúng một nơi.

Đổi lại, mỗi lượt giữ vẫn ghi vào PostgreSQL, nên Redis ở đây chủ yếu giảm tải **đọc** (kiểm tra nhanh ghế còn giữ không, cache sơ đồ ghế). Muốn Redis gánh cả phần **ghi** lượt giữ (M8) thì phải chấp nhận PostgreSQL chỉ biết về ghế lúc xác nhận, và câu xác nhận chuyển từ `status = 'HELD'` sang `status = 'AVAILABLE'`. Đó là một quyết định có đánh đổi, đáng một ADR riêng.

</details>

---

## 12. Áp dụng vào TicketHub (M3)

### 12.1. Quyết định 1: liệt kê mẫu truy cập trước

Đưa bảng AP1–AP9 (mục 2.1) vào design doc M3 ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)), có cột tần suất ước lượng theo NFR của M1 (ví dụ "1.000 request/giây khi mở bán"). Mọi quyết định lưu trữ sau đó trỏ về bảng này.

### 12.2. Quyết định 2: nguồn sự thật

PostgreSQL là nguồn sự thật cho **mọi** dữ liệu nghiệp vụ. Bất kỳ dữ liệu nào ở Redis cũng phải **dựng lại được** từ PostgreSQL, hoặc mất đi cũng không sao (lượt giữ: khách giữ lại). Đây là luật kiểm tra nhanh mọi đề xuất "lưu cái này vào Redis đi".

### 12.3. Quyết định 3: khi nào xem lại

Ghi rõ **tín hiệu** khiến bạn mở lại quyết định, thay vì "sau này tính":

| Tín hiệu (đo được) | Cân nhắc |
|---|---|
| Truy vấn tìm kiếm sự kiện p95 > 200 ms dù đã có index, hoặc cần sửa lỗi gõ | OpenSearch làm bản sao tìm kiếm |
| Ghi lượt quét / log hành vi vượt khả năng một PostgreSQL sau khi đã tối ưu | Wide-column, hoặc đẩy qua Kafka sang kho phân tích |
| Báo cáo nặng làm chậm truy vấn bán vé | Bản sao chỉ đọc (read replica, [G9.02](../gd9-system-design/02-replication-sharding.md)) trước khi nghĩ đến database khác |

### 12.4. ADR mẫu

```markdown
# ADR-000X: Chọn PostgreSQL làm nguồn sự thật, Redis cho lượt giữ ghế và cache (M3)

## Bối cảnh
Mẫu truy cập: AP1–AP9 (design doc M3). Lõi nghiệp vụ là không bán trùng ghế (AP3, AP4)
và báo cáo tùy ý cho ban tổ chức (AP6). Quy mô M3: vài nghìn ghế mỗi sự kiện.

## Quyết định
- PostgreSQL: sự kiện, ghế, booking, vé, khách, thanh toán; JSONB cho thuộc tính sự kiện;
  unaccent cho tìm kiếm.
- Redis: lượt giữ ghế (SET NX EX), cache sơ đồ ghế; maxmemory-policy noeviction cho Redis giữ ghế.
- PostgreSQL có tiếng nói cuối khi xác nhận (UPDATE có điều kiện + partial unique index).

## Phương án đã cân nhắc
- Chỉ PostgreSQL: đủ ở quy mô M3; không chọn vì muốn học TTL/cache trước M8.
- MongoDB làm DB chính: mạnh ở document đọc cả cụm, nhưng transaction nhiều thực thể
  và ràng buộc là lõi của TicketHub.
- Cassandra: thừa cho lưu lượng hiện tại; xem lại khi log quét vé vượt khả năng PostgreSQL.

## Hệ quả
+ Một nguồn sự thật, ràng buộc ở database, SQL cho báo cáo.
- Vận hành hai hệ thống; dữ liệu Redis có thể lệch PostgreSQL, phải thiết kế để PostgreSQL quyết định.
```

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Chọn NoSQL vì "nhanh hơn" chung chung | Nhanh cho truy vấn nào, đổi lấy cái gì? (mục 1.3) | Liệt kê mẫu truy cập, đo |
| "Schemaless nên khỏi thiết kế" | Schema vẫn tồn tại trong code, chỉ không ai kiểm tra lúc ghi | Thiết kế theo truy vấn; dùng schema validation nếu có |
| Đặt dữ liệu tiền, tồn kho ở nơi không có transaction và ràng buộc mạnh | Bán trùng, mất tiền | Database có transaction mạnh làm nguồn sự thật |
| Phi chuẩn hóa mà không có kế hoạch cập nhật bản sao | Dữ liệu lệch nhau mãi mãi | Ghi rõ: cái gì được chép, ai cập nhật, cũ được bao lâu |
| Dùng chung một Redis cho cache (bị xóa bớt) và lượt giữ ghế (không được xóa) | Chính sách `volatile-*` xóa key có TTL, tức là xóa lượt giữ | Tách riêng, Redis giữ ghế dùng `noeviction` |
| Tin key Redis còn tồn tại nghĩa là "được bán" | Check-then-act trải trên hai hệ thống (mục 10.5) | PostgreSQL quyết định ở bước xác nhận |
| Truy vấn Cassandra không theo partition key | Quét mọi máy | Một bảng cho mỗi truy vấn |
| Thêm 4 loại database cho app nhỏ | Mỗi DB là thêm chi phí vận hành và thêm chỗ lệch dữ liệu | Bắt đầu với PostgreSQL; thêm khi có số liệu |
| Nhét mọi thứ vào JSONB "cho linh hoạt" | Mất ràng buộc, mất index hiệu quả cho trường hay lọc | Cột thật cho trường cốt lõi, JSONB cho phần thật sự biến đổi |

---

## 14. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Khi nào bạn chọn NoSQL thay vì database quan hệ?</summary>

Khi mẫu truy cập đã biết rõ và khớp với thế mạnh của một họ NoSQL, **và** đánh đổi của nó chấp nhận được: tra cứu theo key với TTL và tốc độ RAM (key-value); dữ liệu dạng cây đọc cả cụm (document); ghi chỉ thêm khối lượng rất lớn trên nhiều máy (wide-column); quan hệ nhiều bước không cố định (graph). Còn khi cần transaction nhiều thực thể, ràng buộc, truy vấn tùy ý, hoặc mẫu truy cập chưa rõ, database quan hệ là điểm khởi đầu an toàn. Câu trả lời tốt luôn bắt đầu bằng "mẫu truy cập là gì".

</details>

<details>
<summary><b>Q2.</b> Thiết kế dữ liệu "theo truy vấn" nghĩa là gì? Cái giá là gì?</summary>

Liệt kê các truy vấn cần phục vụ trước, rồi tổ chức dữ liệu sao cho mỗi truy vấn chỉ cần đọc một chỗ (một key, một document, một partition), thường bằng cách chép dữ liệu ra nhiều nơi (phi chuẩn hóa). Cái giá: ghi phức tạp hơn (một sự thật cập nhật ở nhiều chỗ), có những khoảng thời gian dữ liệu không nhất quán, và một truy vấn mới chưa lường trước thường đòi thêm cấu trúc dữ liệu mới và chép dữ liệu cũ sang.

</details>

<details>
<summary><b>Q3.</b> Vì sao NoSQL thường scale ngang dễ hơn PostgreSQL?</summary>

Vì nó từ bỏ hoặc làm đắt những thao tác cần nhìn dữ liệu trên nhiều máy cùng lúc: JOIN, transaction nhiều bản ghi, ràng buộc unique toàn cục. Khi mỗi thao tác chỉ đụng một key hoặc một partition, chia dữ liệu theo key lên nhiều máy là tự nhiên. PostgreSQL giữ những đảm bảo đó, nên scale ghi ngang cần sharding và chấp nhận mất một phần các đảm bảo trên dữ liệu khác shard. Không có phép màu, chỉ có chọn đánh đổi khác nhau.

</details>

<details>
<summary><b>Q4.</b> Redis có dùng làm database chính được không?</summary>

Được với dữ liệu chấp nhận mất một ít khi sập và chỉ cần tra theo key: session, cache, bộ đếm, lượt giữ có TTL. Không nên với dữ liệu tiền bạc hay dữ liệu cần truy vấn phức tạp: dữ liệu nằm trong RAM, ghi đĩa bất đồng bộ (RDB, AOF `everysec`), không có ràng buộc và JOIN, kích thước giới hạn bởi RAM, và chính sách xóa khi đầy bộ nhớ có thể xóa key.

</details>

<details>
<summary><b>Q5.</b> Khi dùng Redis cho lượt giữ và PostgreSQL cho booking, làm sao tránh bán trùng?</summary>

Không có transaction bao trùm hai hệ thống, nên kiểm tra ở Redis rồi ghi ở PostgreSQL là check-then-act có khe hở. Để PostgreSQL có tiếng nói cuối: bước xác nhận dùng câu cập nhật có điều kiện trên bảng ghế (kiểm tra số dòng) và partial unique index "một vé còn hiệu lực mỗi ghế". Redis chỉ là lớp lọc nhanh, giảm tải; quyết định bán nằm ở một nơi duy nhất.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- Câu hỏi đúng không phải "SQL hay NoSQL" mà là "**mẫu truy cập là gì**". Liệt kê trước, chọn sau.
- Key-value: tra theo key, TTL, nguyên tử từng lệnh (Redis chạy lệnh tuần tự). Document: dữ liệu dạng cây đọc cả cụm, nguyên tử trong một document. Wide-column: ghi chỉ thêm khối lượng lớn, truy vấn theo partition key, một bảng cho mỗi truy vấn. Graph: quan hệ nhiều bước.
- NoSQL scale dễ vì từ bỏ JOIN, transaction nhiều bản ghi, ràng buộc toàn cục. Phi chuẩn hóa chuyển việc từ lúc đọc sang lúc ghi.
- PostgreSQL có JSONB + GIN, `unaccent`, full-text, `SKIP LOCKED`: nhiều "việc của NoSQL" làm được mà không thêm hệ thống.
- TicketHub M3: PostgreSQL là nguồn sự thật; Redis cho lượt giữ có TTL và cache. PostgreSQL quyết định khi xác nhận.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Câu hỏi đầu tiên khi chọn database? | Mẫu truy cập là gì (đọc/ghi gì, bao nhiêu, cần đảm bảo gì) |
| `SET k v NX EX 600` làm gì? | Đặt key nếu chưa tồn tại, tự hết hạn sau 600 giây; trả `OK` hoặc `(nil)` |
| Vì sao một lệnh Redis là nguyên tử? | Redis thực thi các lệnh lần lượt từng lệnh một |
| Giới hạn kích thước một document MongoDB? | 16 MB |
| "Document nóng" là gì? | Một document nhận rất nhiều lượt ghi đồng thời, mọi lượt xếp hàng trên nó |
| Partition key trong Cassandra quyết định gì? | Dữ liệu nằm trên máy nào; truy vấn hiệu quả phải chỉ rõ nó |
| Toán tử `@>` của JSONB nghĩa là gì? | "Chứa" (JSON bên trái chứa JSON bên phải) |
| Vì sao không dùng chung Redis cho cache và lượt giữ ghế? | Chính sách xóa khi đầy bộ nhớ có thể xóa key có TTL, tức là xóa lượt giữ |
| Ở M3, ai quyết định cuối cùng ghế thuộc về ai? | PostgreSQL (UPDATE có điều kiện + partial unique index) |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao nhà mình có cả tủ ngăn đánh số, hộp đồ theo bộ và sổ cái kế toán, mà không dồn hết vào một chỗ?"** Rồi nối từng thứ với TicketHub: cái gì để ở Redis, cái gì để ở PostgreSQL, và vì sao "sổ cái" luôn là nơi quyết định cuối cùng.

### 15.4. Luyện thêm

| Việc | Liên hệ |
|---|---|
| Đọc *Designing Data-Intensive Applications* chương 2, rồi viết lại bảng AP1–AP9 theo mô hình document và đếm xem phải chép dữ liệu ở bao nhiêu chỗ | Mục 2, 4 |
| Cài thử Redis bằng Docker (`docker run -d --name th-redis -p 6379:6379 redis`), chạy `SET hold:1:A1 h-an NX EX 30` hai lần, rồi `TTL hold:1:A1`, chờ hết hạn và chạy lại | Mục 3, chuẩn bị cho [G4.10](10-caching-redis.md) |
| Đọc tài liệu MongoDB phần "Data Modeling" (embedding vs referencing) và so với bài 2 | Mục 4 |

## Đọc thêm

- Martin Kleppmann, *Designing Data-Intensive Applications*: chương 2 "Data Models and Query Languages" (quan hệ, document, graph), chương 3 "Storage and Retrieval" (cấu trúc lưu trữ bên trong, nền tảng của wide-column), chương 5–6 (replication, partitioning).
- Pramod Sadalage & Martin Fowler, *NoSQL Distilled*: ngắn, tổng quan các họ NoSQL và polyglot persistence.
- Tài liệu PostgreSQL: chương "JSON Types" (JSONB, toán tử, index GIN), trang extension `unaccent`, chương "Full Text Search".
- Tài liệu Redis: trang về persistence (RDB, AOF) và về eviction (`maxmemory-policy`).
- Tài liệu MongoDB: phần "Data Modeling"; tài liệu Apache Cassandra: phần data modeling.
- Alex DeBrie, *The DynamoDB Book*: thiết kế dữ liệu theo truy vấn cho key-value/document, đọc khi cần đi sâu.
