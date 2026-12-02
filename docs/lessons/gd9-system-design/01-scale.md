# G9.01 — Scale dọc, scale ngang, stateless, load balancer, reverse proxy, CDN

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M8) |
| **Thời lượng** | Đọc 90–110 phút · Luyện tập 1,5–2 giờ (giấy bút và một file Java nhỏ) |
| **Cần biết trước** | [G0.16 Mạng máy tính](../gd0-nen-tang/16-mang-may-tinh.md) (DNS, TCP, HTTP, TLS) · [G4.10 Caching với Redis](../gd4-backend/10-caching-redis.md) (cache-aside, TTL, giữ ghế bằng Redis) · [G6.03 Môi trường, 12-Factor](../gd6-devops/03-moi-truong-12factor.md) · [G0.09 Heap](../gd0-nen-tang/09-heap.md) (heap giữ ghế của M0) |
| **Dùng cho** | **M8**: design doc "Scaling TicketHub cho flash sale" và load test · nền cho [G9.02](02-replication-sharding.md), [G9.03](03-cap-consistency.md), [G9.04](04-rate-limiting-resilience.md) |
| **Roadmap** | GĐ9 — Scale dọc và scale ngang; stateless service; load balancer, reverse proxy, CDN |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Ước lượng** tải của một đợt mở bán (request mỗi giây, băng thông, số request đang xử lý cùng lúc) bằng vài phép nhân, và chỉ ra tầng nào sẽ gãy trước.
2. **So sánh** scale dọc với scale ngang bằng lý do cụ thể (trần phần cứng, điểm chết duy nhất, chi phí, độ phức tạp), và biết khi nào chọn cái nào.
3. **Phát hiện** trạng thái ẩn trong một service (heap giữ ghế trong RAM, session, file tạm), giải thích vì sao nó gây **bán trùng** khi chạy nhiều instance, và chỉ ra nó phải chuyển đi đâu.
4. **Mô phỏng** các thuật toán load balancer (round robin, least connections, hash, power of two choices) trên một dãy request, và chọn thuật toán hợp với từng loại tải.
5. **Vẽ** hành trình từng bước của ba loại request (file tĩnh, xem sơ đồ ghế, giữ ghế) qua DNS, CDN, load balancer, reverse proxy, app, Redis, PostgreSQL.
6. **Viết** header `Cache-Control` đúng cho từng loại response, và giải thích vì sao trạng thái ghế **không** được để CDN trả lời.

## Bản đồ bài học

```
 1. Bài toán: 200.000 người lúc 20:00 ──► 2. Trực giác: quán phở khai trương
                                                  │
 5. Load balancer ◄── 4. Scale ngang + stateless ◄── 3. Scale dọc
        │
        ▼
 6. Reverse proxy, API gateway ──► 7. CDN ──► 8. Ghép lại: ba hành trình request
                                                  │
 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Áp dụng M8 ◄── 9. Luyện tập
        │
        ▼
 13. Ôn tập
```

---

## 1. Bài toán: Rock Night, 200.000 người, 20:00

### 1.1. Tình huống

Rock Night (01/03/2027) mở bán lúc **20:00**. Ban tổ chức đã chạy quảng cáo hai tuần. Đến 19:59 đã có **200.000 người** mở sẵn trang và liên tục bấm F5.

Sân khấu có **2.574 ghế**: 26 hàng `A`–`Z`, mỗi hàng 99 ghế. Đây đúng là giới hạn lớn nhất mà `SeatCode` cho phép (hàng `A`–`Z`, số ghế `1`–`99`, xem [glossary](../../glossary.md)). Tức là cứ khoảng **78 người tranh một ghế**.

Ở M3–M5, TicketHub chạy trên **một** instance Spring Boot và **một** PostgreSQL. Ngày thường có vài chục request mỗi giây, mọi thứ ổn. Câu hỏi của bài này: **20:00 hôm đó chuyện gì xảy ra, và phải thiết kế lại thế nào?**

### 1.2. Ước lượng tải trong phút đầu

Không cần số chính xác, chỉ cần **đúng cỡ** (sai 2 lần thì được, sai 100 lần thì không). Cách ước lượng chi tiết có ở [G9.06](06-uoc-luong-luyen-de.md). Ở đây ta dùng vài giả định, ghi rõ để người khác có thể cãi:

| Loại request | Giả định | Phép tính | Kết quả |
|---|---|---|---|
| File tĩnh (JS, CSS, ảnh poster, font) | Mỗi lần tải trang cần ~30 file, mỗi người tải trang 1 lần trong phút đầu | 200.000 × 30 / 60 giây | **~100.000 req/s** |
| Xem sơ đồ ghế `GET /events/42/seats` | Trang tự làm mới mỗi 2 giây | 200.000 / 2 | **~100.000 req/s** |
| Giữ ghế `POST /events/42/holds` | Mỗi người bấm giữ ~3 lần trong phút đầu (lần đầu hụt, bấm lại) | 200.000 × 3 / 60 | **~10.000 req/s** |
| Băng thông file tĩnh | Trang nặng ~2 MB | 200.000 × 2 MB / 60 giây | ~6,7 GB/s ≈ **53 Gbit/s** |

Giờ so với năng lực của một máy. Giả sử load test ở M5 cho thấy **một instance chịu khoảng 2.000 req/s** cho API sơ đồ ghế trước khi độ trễ p99 vượt 500 ms. (Đây là con số giả định để tính. Ở M8 bạn sẽ đo con số thật của mình.)

- Riêng API sơ đồ ghế: 100.000 / 2.000 = **50 lần** năng lực một instance.
- Băng thông 53 Gbit/s: card mạng của một máy chủ thông thường là 10 hoặc 25 Gbit/s. **Không một máy nào** gửi nổi chừng đó file tĩnh.

### 1.3. Cách ngây thơ thứ nhất: "thuê máy to hơn"

Phản xạ đầu tiên: thuê máy 64 nhân, 256 GB RAM. Đi qua từng vấn đề:

1. **Băng thông**: máy to hơn vẫn chỉ có một (hoặc vài) card mạng. 53 Gbit/s file tĩnh vẫn không qua nổi.
2. **Điểm chết duy nhất** (single point of failure, viết tắt **SPOF**: thành phần mà nó chết thì cả hệ thống chết): 20:00:30 máy đó hết RAM hoặc treo. 200.000 người thấy lỗi 502, và mạng xã hội thấy ảnh chụp màn hình.
3. **Đổi cỡ máy cần khởi động lại**: trên cloud, đổi loại máy thường phải dừng máy rồi bật lại. Không ai làm việc đó lúc 19:55.
4. **Có trần**: máy lớn nhất nhà cung cấp cho thuê là giới hạn cứng. Vượt trần là hết đường.

### 1.4. Cách ngây thơ thứ hai: "chạy 50 bản app"

Lấy nguyên code M3 (vốn viết cho một instance), chạy 50 bản sau một load balancer. Mục 4 sẽ cho thấy từng bước vì sao cách này **bán một ghế cho hai người** nếu app còn giữ trạng thái trong RAM. Và kể cả khi app đã sạch trạng thái, 50 instance × 10 kết nối DB mỗi instance = 500 kết nối, trong khi PostgreSQL mặc định chỉ nhận `max_connections = 100`. Nút cổ chai **chuyển xuống database**.

> 💬 **Nói thật:** ở M0, TicketHub là một CLI chạy trên máy bạn, có đúng một người dùng. Mọi thứ trong bài này đều **chưa cần**. Ta học nó vì (1) M8 yêu cầu design doc scaling và load test flash sale, (2) đây là phần cốt lõi của mọi buổi phỏng vấn system design, và (3) hiểu nó sớm giúp bạn viết code M3 sao cho lên M8 không phải đập đi làm lại.

### 1.5. Ý tưởng then chốt

Không có một "nút scale". Có **nhiều tầng**, mỗi tầng gánh một phần tải:

```
   200.000 người
        │
   ┌────▼────┐   file tĩnh: CDN trả gần hết, origin gần như không thấy
   │   CDN   │
   └────┬────┘
   ┌────▼────┐   chia request cho nhiều instance, bỏ qua instance hỏng
   │   LB    │
   └────┬────┘
   ┌────▼────┐   TLS, giới hạn, đệm client chậm
   │  proxy  │
   └────┬────┘
   ┌────▼────┐   N instance GIỐNG HỆT nhau, không giữ trạng thái riêng
   │ app × N │
   └────┬────┘
   ┌────▼────────────┐   trạng thái dùng chung: Redis (giữ ghế), PostgreSQL (booking)
   │ Redis, Postgres │
   └─────────────────┘
```

Phần còn lại của bài đi lần lượt từng tầng: vì sao cần, bên trong làm gì, và giá phải trả.

---

## 2. Trực giác: quán phở ngày khai trương

Một quán phở nổi tiếng mở chi nhánh mới, phát 2.574 suất miễn phí lúc 20:00. 200.000 người kéo đến.

| Ở quán phở | Trong hệ thống |
|---|---|
| Mua nồi to hơn, thuê đầu bếp tay nhanh hơn | **Scale dọc**: máy mạnh hơn |
| Mở thêm 10 quầy, mỗi quầy một đầu bếp | **Scale ngang**: thêm instance |
| Đầu bếp ghi order **lên phiếu treo ở bảng chung**, không nhớ trong đầu | **Stateless**: trạng thái nằm ở nơi dùng chung (Redis, DB) |
| Nếu mỗi đầu bếp tự nhớ "suất số 17 đã phát", hai quầy có thể cùng phát suất 17 | Trạng thái trong RAM của từng instance → **bán trùng** |
| Người dẫn khách ở cửa: "anh vào quầy 3, quầy đó đang vắng" | **Load balancer** |
| Lễ tân: soát vé vào cửa, gửi đồ, không cho mang thú cưng vào | **Reverse proxy**: TLS, giới hạn, lọc |
| Xe bán nước và khăn giấy đặt ở từng đầu phố | **CDN**: thứ ai cũng cần, giống nhau cho mọi người, đặt gần khách |
| Nhưng không ai hỏi xe nước đầu phố "còn suất nào không" | Trạng thái ghế **không** để CDN trả lời |
| Phát số thứ tự, cho vào từng đợt 500 người | **Waiting room** |

Giữ hình ảnh này. Mỗi lần gặp một thuật ngữ mới, hãy hỏi: "ở quán phở, đây là ai?"

---

## 3. Scale dọc (vertical scaling, scale up)

### 3.1. Định nghĩa

**Scale dọc** là tăng năng lực **một máy**: thêm CPU, RAM, ổ đĩa nhanh hơn, card mạng lớn hơn. Code không đổi gì.

### 3.2. Vì sao nó hấp dẫn

- **Không đổi code, không đổi kiến trúc.** Một transaction PostgreSQL vẫn là một transaction trên một máy, mọi đảm bảo ACID ([G0.17](../gd0-nen-tang/17-ly-thuyet-csdl.md)) giữ nguyên.
- **Không có bài toán phân tán.** Không replication lag, không phân vùng mạng giữa các node (chủ đề của [G9.02](02-replication-sharding.md) và [G9.03](03-cap-consistency.md)).
- **Đi được rất xa với database.** Một PostgreSQL trên máy mạnh, có index tốt ([G4.05](../gd4-backend/05-index.md)), phục vụ được tải lớn hơn nhiều so với điều người mới học thường nghĩ.

### 3.3. Vì sao nó không đủ

| Giới hạn | Giải thích cụ thể |
|---|---|
| **Có trần** | Máy lớn nhất bạn thuê được là giới hạn cứng. Băng thông mạng một máy cũng có trần (mục 1.2: 53 Gbit/s file tĩnh). |
| **SPOF** | Một máy chết là cả hệ thống chết, dù máy đó to cỡ nào. |
| **Đổi cỡ cần dừng máy** | Thường phải dừng để đổi loại máy. Không làm được giữa đợt mở bán. |
| **Chi phí ở đỉnh** | Trên cloud, trong cùng một dòng máy, giá thường tăng gần tuyến tính theo kích thước. Nhưng khi cần vượt khỏi các dòng phổ thông (phần cứng đặc biệt, RAM cực lớn) thì giá trên mỗi đơn vị năng lực tăng nhanh. |
| **Code không tự dùng hết** | Thêm 32 nhân chỉ có ích nếu phần việc chạy được song song. Đoạn code phải chạy tuần tự (ví dụ sau một khóa chung, xem [G0.15](../gd0-nen-tang/15-concurrency.md)) không nhanh hơn chút nào. |

### 3.4. Khi nào chọn scale dọc

**Scale dọc trước**, cho tới khi gặp một trong các giới hạn trên. Đặc biệt với **database**: tối ưu truy vấn, thêm index, cache, rồi tăng cỡ máy, trước khi nghĩ tới chia nhỏ dữ liệu. Câu "đừng thiết kế cho Google khi bạn có 100 người dùng" nghĩa là vậy.

Với **app** thì khác: app web viết đúng cách vốn dễ chạy nhiều bản, và scale ngang cho app còn mang lại khả năng **chịu lỗi** (một instance chết, các instance khác chạy tiếp). Nên với app, ta scale ngang từ sớm; với database, ta scale dọc lâu nhất có thể.

---

## 4. Scale ngang (horizontal scaling) và stateless

### 4.1. Định nghĩa

**Scale ngang** là thêm **nhiều máy giống nhau** và chia việc cho chúng. Mỗi bản chạy của app gọi là một **instance**. Để làm được, app phải đạt một điều kiện: **stateless** (không giữ trạng thái riêng).

### 4.2. Xem trạng thái ẩn gây bán trùng thế nào

Code M0 giữ mọi thứ trong RAM: mỗi `Event` có `SeatMap` và một heap các `Hold` theo `expiresAt` ([G0.09](../gd0-nen-tang/09-heap.md)). Giả sử ở M3 bạn chỉ bọc CLI thành REST API mà vẫn giữ `Map<EventId, Event>` trong RAM, rồi chạy **3 instance** sau một load balancer chia lần lượt (round robin).

Mỗi instance khởi động thì nạp Rock Night vào RAM của **riêng nó**:

```
            instance 1            instance 2            instance 3
RAM:        Event 42              Event 42              Event 42
            A1 = AVAILABLE        A1 = AVAILABLE        A1 = AVAILABLE
            heap = []             heap = []             heap = []
```

Giờ đi từng request:

| Bước | Request | LB gửi tới | Trạng thái A1 ở inst 1 / 2 / 3 | Kết quả |
|---|---|---|---|---|
| 1 | u1 `POST /holds {A1}` | inst 1 | **HELD(h-7)** / AVAILABLE / AVAILABLE | 201, h-7 |
| 2 | u2 `POST /holds {A1}` | inst 2 | HELD(h-7) / **HELD(h-8)** / AVAILABLE | 201, h-8 ✗ |
| 3 | u1 `POST /bookings {h-7}` | inst 3 | HELD / HELD / AVAILABLE | inst 3 không biết h-7: **404** ✗ |
| 4 | u1 thử lại, lần này vào inst 1 | inst 1 | **BOOKED** / HELD(h-8) / AVAILABLE | 201, có vé |
| 5 | u2 `POST /bookings {h-8}` | inst 2 | BOOKED / **BOOKED** / AVAILABLE | 201, có vé ✗✗ |

Sau bước 5, **hai người cầm vé A1**. Không có dòng code nào sai nếu nhìn từng instance riêng lẻ. Lỗi nằm ở chỗ có **ba sự thật** về ghế A1, mỗi instance tin một sự thật khác nhau.

### 4.3. "Sticky session" không cứu được

Một ý hay gặp: bật **sticky session** (load balancer nhớ khách nào thì luôn gửi khách đó tới cùng một instance, thường bằng cookie). Bước 3 sẽ hết lỗi, vì u1 luôn về inst 1.

Nhưng bước 2 **vẫn xảy ra**: u1 dính vào inst 1, u2 dính vào inst 2, và ghế A1 là **dữ liệu dùng chung giữa các khách**. Sticky session giải quyết "dữ liệu của tôi", không giải quyết "dữ liệu của mọi người". Ngoài ra nó còn:

- **Phân tải lệch**: instance nhận nhiều khách "nặng" vẫn phải giữ họ.
- **Mất dữ liệu khi instance chết**: mọi hold trong RAM của instance đó biến mất.
- **Khó thu nhỏ**: muốn tắt một instance thì phải chờ mọi khách đang dính vào nó rời đi.

### 4.4. Định nghĩa chính xác: stateless là gì

Một service **stateless** khi: **mọi trạng thái cần tồn tại lâu hơn một request, hoặc cần được nhiều instance nhìn thấy, đều nằm ở một nơi lưu dùng chung bên ngoài instance**. Hệ quả:

- Request gửi tới instance nào cũng cho **cùng kết quả**.
- Thêm hay bớt instance bất kỳ lúc nào.
- Instance chết thì không mất dữ liệu, chỉ hỏng các request đang xử lý dở (client thử lại, nhờ idempotency key ở [G4.12](../gd4-backend/12-idempotency-retry.md)).

Đây là yếu tố VI ("Processes") và IX ("Disposability") của 12-Factor App ([G6.03](../gd6-devops/03-moi-truong-12factor.md)).

**Stateless không có nghĩa là không có trạng thái.** Trạng thái vẫn còn nguyên, chỉ được **đẩy xuống** Redis và PostgreSQL. Hệ quả quan trọng: nơi lưu dùng chung trở thành điểm tập trung tải. Đó là lý do bài [G9.02](02-replication-sharding.md) tồn tại.

**Cache cục bộ vẫn được phép**, với điều kiện chấp nhận được việc nó cũ hoặc khác nhau giữa các instance. Ví dụ: cache sơ đồ ghế 500 ms trong mỗi instance để **xem** (đã thiết kế ở [G4.10](../gd4-backend/10-caching-redis.md)). Không bao giờ dùng nó để **quyết định** giữ ghế.

### 4.5. Kiểm kê trạng thái của TicketHub: chuyển đi đâu

| Trạng thái | M0 (CLI) để ở đâu | M8 (nhiều instance) để ở đâu | Vì sao |
|---|---|---|---|
| Sơ đồ ghế, trạng thái `BOOKED` | `SeatMap` trong RAM | **PostgreSQL** | Phải bền vững, có ràng buộc duy nhất chống bán trùng |
| Lượt giữ ghế (hold) và TTL | Heap trong `Event` | **Redis**, mỗi ghế một key có TTL (thiết kế ở G4.10) | Ghi rất nhiều lúc mở bán, tự hết hạn, mọi instance thấy như nhau |
| Hàng chờ (waitlist) | `Queue` trong `Waitlist` | Redis list hoặc bảng PostgreSQL | Dùng chung, phải sống qua restart |
| Booking, ticket | RAM | **PostgreSQL** | Tiền và vé |
| Đăng nhập của khách | Chưa có | Token (JWT) do client giữ, hoặc session trong Redis | Không phụ thuộc instance nào |
| Ảnh poster người tổ chức tải lên | Chưa có | Object storage (kiểu S3), phát qua CDN | Ổ đĩa local của instance biến mất khi instance bị thay |
| Idempotency key | Chưa có | Redis hoặc bảng PostgreSQL | Lần thử lại có thể rơi vào instance khác |
| Cache sơ đồ ghế để xem | Không cần | Trong RAM mỗi instance, 500 ms | Chấp nhận được cũ, chỉ để xem |

Đây cũng là lý do kiến trúc phân tầng ([G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)) có **repository port**: domain `Event` không biết dữ liệu nằm trong RAM hay trong PostgreSQL. Lên M3, bạn thay adapter chứ không sửa domain.

### 4.6. Bảng cân scale dọc và scale ngang

| | Scale dọc | Scale ngang |
|---|---|---|
| Cách làm | Máy to hơn | Thêm máy |
| Đổi code | Không | Phải stateless |
| Trần | Có, cứng | Gần như không, cho tới khi đụng nơi lưu dùng chung |
| Chịu lỗi | Không (SPOF) | Có, một instance chết thì các instance khác gánh |
| Đổi cỡ khi đang chạy | Thường phải dừng | Thêm/bớt instance không cần dừng |
| Cái giá | Tiền, giới hạn | Cần load balancer, cần nơi lưu dùng chung, debug khó hơn (log ở N nơi, xem [G7.01](../gd7-giam-sat/01-logging.md)) |

> ✅ **Tự kiểm tra 4:** (a) Ở bảng 4.2, nếu LB dùng sticky session theo khách thì bước nào hết lỗi, bước nào vẫn lỗi? (b) Một đồng nghiệp đề xuất: "mỗi instance giữ heap riêng, nhưng mỗi giây đồng bộ cho nhau một lần". Chỉ ra một kịch bản bán trùng.
> <details><summary>Đáp án</summary>(a) Bước 3 hết lỗi vì u1 luôn về inst 1. Bước 2 và bước 5 vẫn lỗi vì u2 dính vào inst 2, nơi A1 vẫn trống. (b) u1 giữ A1 ở inst 1 lúc 20:00:00.100, u2 giữ A1 ở inst 2 lúc 20:00:00.300. Lần đồng bộ tiếp theo là 20:00:01, nên trong khoảng đó cả hai cùng thành công. Đồng bộ định kỳ chỉ thu hẹp cửa sổ lỗi, không đóng nó. Muốn đóng hẳn, việc kiểm tra và ghi phải là <b>một thao tác nguyên tử ở một nơi duy nhất</b> (Redis <code>SET NX</code>, hoặc ràng buộc duy nhất trong PostgreSQL).</details>

---

## 5. Load balancer

### 5.1. Nó làm gì

**Load balancer** (LB, bộ cân bằng tải) nhận request của client rồi **chọn một instance** phía sau để chuyển tiếp. Ba việc chính:

1. **Chia tải** theo một thuật toán (mục 5.3).
2. **Bỏ qua instance hỏng** nhờ health check (mục 5.5).
3. **Che giấu** danh sách instance: client chỉ biết một địa chỉ, phía sau thêm bớt instance tùy ý.

### 5.2. L4 hay L7

Nhắc lại mô hình tầng ở [G0.16](../gd0-nen-tang/16-mang-may-tinh.md): tầng 4 là giao vận (TCP/UDP), tầng 7 là ứng dụng (HTTP).

| | **LB tầng 4** (L4) | **LB tầng 7** (L7) |
|---|---|---|
| Nhìn thấy gì | IP, port, gói TCP | Toàn bộ HTTP: method, URL, header, cookie |
| Đơn vị chia tải | **Một kết nối TCP**: cả kết nối đi về một instance | **Từng request HTTP** |
| TLS | Thường chỉ chuyển tiếp, không giải mã | Kết thúc TLS (giải mã) tại LB |
| Định tuyến theo URL | Không | Có: `/api/*` đi một nhóm, `/payments/*` đi nhóm khác |
| Tốc độ | Nhanh, tốn ít tài nguyên | Chậm hơn chút vì phải đọc HTTP |
| Ví dụ | AWS Network Load Balancer, HAProxy `mode tcp` | AWS Application Load Balancer, Nginx, HAProxy `mode http`, Envoy |

Một hệ quả hay bị bỏ qua: với **HTTP/2**, trình duyệt gom nhiều request vào **một** kết nối TCP. LB tầng 4 sẽ đưa toàn bộ kết nối đó về một instance. Muốn chia từng request, cần LB tầng 7.

### 5.3. Các thuật toán chia tải

**Round robin (lần lượt).** Instance 1, 2, 3, 1, 2, 3... Đơn giản, đều **về số lượng**. Biến thể **weighted round robin** cho instance mạnh hơn nhận nhiều lượt hơn (ví dụ trọng số 2:1:1).

**Least connections (ít kết nối nhất).** Gửi tới instance đang có ít request **chưa xong** nhất. Đều **về công việc**, khi các request dài ngắn khác nhau.

**Hash theo khóa.** `instance = hash(khóa) mod N`, khóa có thể là IP client, cookie, hay `event_id`. Cùng khóa luôn về cùng instance. Hữu ích khi instance có cache theo khóa. Nhược điểm: đổi N thì phần lớn khóa đổi instance; cách khắc phục là **consistent hashing**, học kỹ ở [G9.02](02-replication-sharding.md).

**Power of two choices (chọn ngẫu nhiên hai, lấy cái nhẹ hơn).** Chọn ngẫu nhiên 2 instance, gửi tới cái có ít kết nối hơn. Nghe đơn giản nhưng hiệu quả gần bằng least connections, và không cần biết chính xác tải của mọi instance. Nó đặc biệt có ích khi có **nhiều LB** chạy song song: nếu tất cả cùng thấy "instance 3 đang vắng" và cùng dồn vào đó, instance 3 sẽ ngập (hiện tượng **herd behavior**, chạy theo bầy). Chọn ngẫu nhiên hai thì các LB không dồn cùng một chỗ.

### 5.4. Mô phỏng: round robin hỏng ở đâu

Ba instance, mỗi instance **xử lý một request một lúc** (đơn giản hóa), request đến sau phải xếp hàng. Cứ 3 request thì có 1 request **nặng** (giữ ghế, 6 đơn vị thời gian) và 2 request **nhẹ** (xem sơ đồ, 1 đơn vị). Request `i` đến lúc `t = i`.

**Round robin:** request 0, 3, 6, 9 (đều nặng) rơi hết vào instance 0.

```
instance 0:  [req0: 0───6][req3: 6────12][req6: 12───18][req9: 18───24]
instance 1:  [1-2]  [4-5]  [7-8]  [10-11]          ← rảnh gần hết thời gian
instance 2:   [2-3]  [5-6]  [8-9]  [11-12]         ← rảnh gần hết thời gian

Thời gian phản hồi của req9 = xong lúc 24 − đến lúc 9 = 15
```

**Least connections** (khi hòa thì chọn instance số nhỏ hơn; request xong đúng lúc `t` được tính là đã xong):

| Req | Đến | Thời gian xử lý | Chưa xong ở inst 0 / 1 / 2 | Chọn | Xong lúc | Phản hồi |
|---|---|---|---|---|---|---|
| 0 | 0 | 6 | 0 / 0 / 0 | 0 | 6 | 6 |
| 1 | 1 | 1 | 1 / 0 / 0 | 1 | 2 | 1 |
| 2 | 2 | 1 | 1 / 0 / 0 | 1 | 3 | 1 |
| 3 | 3 | 6 | 1 / 0 / 0 | 1 | 9 | 6 |
| 4 | 4 | 1 | 1 / 1 / 0 | 2 | 5 | 1 |
| 5 | 5 | 1 | 1 / 1 / 0 | 2 | 6 | 1 |
| 6 | 6 | 6 | 0 / 1 / 0 | 0 | 12 | 6 |
| 7 | 7 | 1 | 1 / 1 / 0 | 2 | 8 | 1 |
| 8 | 8 | 1 | 1 / 1 / 0 | 2 | 9 | 1 |
| 9 | 9 | 6 | 1 / 0 / 0 | 1 | 15 | 6 |
| 10 | 10 | 1 | 1 / 1 / 0 | 2 | 11 | 1 |
| 11 | 11 | 1 | 1 / 1 / 0 | 2 | 12 | 1 |

| Thuật toán | Phản hồi trung bình | Phản hồi lâu nhất |
|---|---|---|
| Round robin | 4,17 | **15** |
| Least connections | 2,67 | **6** |

(Các con số trên được tính lại bằng chương trình ở Bài 1, mục 9.)

Bài học: round robin chia đều **số request**, không chia đều **lượng việc**. Khi các request nặng nhẹ khác nhau, hoặc tình cờ có chu kỳ trùng với số instance như ở đây, một instance ngập trong khi các instance khác ngồi chơi.

### 5.5. Health check: biết instance nào còn sống

- **Health check chủ động (active):** LB gọi định kỳ, ví dụ `GET /actuator/health/readiness` mỗi 5 giây. Lỗi liên tiếp K lần thì gỡ instance khỏi danh sách; thành công lại M lần thì đưa vào lại.
- **Health check thụ động (passive):** LB quan sát chính các request thật. Instance trả lỗi hoặc không phản hồi nhiều lần thì tạm gác. Nginx bản mã nguồn mở có kiểu này (`max_fails`, `fail_timeout` trong khối `upstream`); health check chủ động của Nginx nằm ở bản thương mại NGINX Plus. HAProxy có health check chủ động qua tùy chọn `check`.

Phân biệt **liveness** (tiến trình còn sống; nếu không thì khởi động lại) và **readiness** (sẵn sàng nhận request, ví dụ đã kết nối được Redis và PostgreSQL). LB nên dựa vào **readiness**. Chi tiết ở [G7.03](../gd7-giam-sat/03-health-alerting.md).

**Connection draining (rút kết nối êm):** khi tắt một instance (deploy, thu nhỏ), LB ngừng gửi request **mới** tới nó nhưng cho các request **đang chạy** chạy xong, trong một khoảng thời gian tối đa. AWS gọi khoảng này là *deregistration delay*. Không có nó, mỗi lần deploy giữa đợt mở bán là một loạt khách nhận lỗi 502.

### 5.6. Retry ở load balancer: cẩn thận với `POST`

LB tầng 7 có thể **tự thử lại** request ở instance khác khi instance đầu lỗi. Với `GET /seats` thì vô hại. Với `POST /holds` thì nguy hiểm: instance đầu có thể **đã giữ ghế xong** rồi mới chết trước khi kịp trả lời. Thử lại sẽ giữ thêm lần nữa.

Nginx từ bản 1.9.13 mặc định **không** chuyển request có method không idempotent (`POST`, `LOCK`, `PATCH`) sang upstream khác sau khi đã gửi đi, trừ khi bạn bật `non_idempotent` trong `proxy_next_upstream`. Đừng bật nó cho TicketHub nếu chưa có **idempotency key** ([G4.12](../gd4-backend/12-idempotency-retry.md)).

### 5.7. Load balancer cũng có thể là SPOF

Nếu chỉ có một LB thì LB chết là hết. Các cách thường dùng:

- **Dịch vụ LB của cloud** (AWS ALB/NLB, Google Cloud Load Balancing): nhà cung cấp tự chạy dư thừa phía sau.
- **Hai LB tự quản lý** chia nhau một địa chỉ IP ảo (virtual IP); một con chết thì con kia nhận IP (ví dụ keepalived, dùng giao thức VRRP).
- **DNS trả về nhiều địa chỉ**: chia tải thô giữa các vùng; nhưng DNS bị cache theo TTL, nên đổi hướng chậm.

### 5.8. Bảng chọn nhanh

| Tình huống | Thuật toán | Ghi chú |
|---|---|---|
| Request đều nhau, instance giống nhau | Round robin | Mặc định của Nginx |
| Request dài ngắn khác nhau (TicketHub: xem sơ đồ nhẹ, giữ ghế và xác nhận nặng hơn) | **Least connections** | Nginx `least_conn`, HAProxy `balance leastconn`, AWS ALB "least outstanding requests" |
| Nhiều LB song song, cần đơn giản | Power of two choices | Nginx `random two least_conn` |
| Instance có cache theo khóa | Hash theo khóa, tốt nhất là consistent hash | Nginx `hash $key consistent` |
| Instance mạnh yếu khác nhau | Weighted round robin hoặc weighted least connections | |

---

## 6. Reverse proxy và API gateway

### 6.1. Forward proxy và reverse proxy

Hai từ này hay bị nhầm.

```
FORWARD PROXY (đứng cạnh client, đại diện cho client)
  máy nhân viên ──► proxy công ty ──► internet ──► nhiều website
  Website thấy IP của proxy, không thấy IP nhân viên.

REVERSE PROXY (đứng cạnh server, đại diện cho server)
  nhiều client ──► internet ──► reverse proxy ──► app instance 1..N
  Client thấy địa chỉ của proxy, không biết phía sau có mấy instance.
```

Load balancer tầng 7 thực chất là một reverse proxy có thêm chức năng chia tải. Trong thực tế, cùng một phần mềm (Nginx, HAProxy, Envoy, Traefik) thường làm cả hai vai.

### 6.2. Reverse proxy làm gì cho TicketHub

| Việc | Vì sao cần lúc flash sale |
|---|---|
| **Kết thúc TLS** | Giải mã HTTPS tốn CPU. Làm ở proxy để app chỉ lo nghiệp vụ, và chứng chỉ chỉ cần quản lý ở một chỗ. |
| **Đệm client chậm** (buffering) | Một khách dùng 3G gửi và nhận rất chậm. Nếu app nói chuyện thẳng với khách, một thread của app bị giữ suốt thời gian đó. Proxy nhận trọn request rồi mới chuyển cho app một lần, và nhận trọn response từ app rồi tự gửi dần cho khách. Thread của app được giải phóng sớm. |
| **Giới hạn** | Kích thước body tối đa (`client_max_body_size` ở Nginx), timeout, số kết nối mỗi IP, rate limit thô ([G9.04](04-rate-limiting-resilience.md)). |
| **Nén** | gzip/brotli cho JSON sơ đồ ghế. |
| **Phát file tĩnh** | Nếu chưa có CDN. |
| **Gắn header** | `X-Request-Id` (correlation ID cho log, [G7.01](../gd7-giam-sat/01-logging.md)), `X-Forwarded-For`, `X-Forwarded-Proto`. |

**Cái bẫy `X-Forwarded-For`:** sau proxy, app thấy mọi request đến từ IP của proxy. Proxy ghi IP thật của client vào header `X-Forwarded-For`. Nhưng **client cũng tự ghi được header này**. Nếu app rate limit theo IP lấy thẳng từ header, kẻ xấu chỉ cần gửi `X-Forwarded-For` ngẫu nhiên để lách. Cách đúng: chỉ tin phần header do **proxy của mình** thêm vào. Spring Boot có cấu hình `server.forward-headers-strategy` cho việc này; khi lên M3 hãy đọc kỹ tài liệu của nó.

### 6.3. API gateway

**API gateway** là reverse proxy có thêm các chức năng ở mức API:

- Xác thực token trước khi request vào service ([G8.02](../gd8-bao-mat/02-authentication.md)).
- Rate limit theo khách, theo API key.
- Định tuyến tới **nhiều service**: `/payments/*` tới Payment service, phần còn lại tới service chính. M8 tách Payment service ra riêng, nên đây là lúc gateway bắt đầu có ích.
- Gom log, metric, tracing ở một cửa.

Khi chỉ có một service, Nginx là đủ. Khi có nhiều service, mỗi service tự làm xác thực và rate limit sẽ trùng lặp, gateway gom chúng về một chỗ. Cái giá: gateway thành một thành phần quan trọng nữa phải chạy dư thừa và theo dõi.

---

## 7. CDN

### 7.1. Định nghĩa

**CDN** (Content Delivery Network) là mạng gồm nhiều máy chủ đặt ở nhiều thành phố, gọi là **edge** (điểm biên). Edge **cache** nội dung từ máy chủ gốc của bạn (**origin**) và trả cho người dùng ở gần nó.

Ví dụ đời thường: thay vì ai muốn mua nước cũng phải tới tận nhà máy, nhà máy gửi nước tới các tạp hóa ở từng khu phố. Tạp hóa hết hàng thì mới nhập lại từ nhà máy.

### 7.2. Hành trình một file tĩnh, từng bước

Khách ở Hà Nội mở trang Rock Night. Trình duyệt cần `https://static.tickethub.example/assets/app.3f9a1c.js`.

```
Bước 1. DNS
  Trình duyệt hỏi: static.tickethub.example là IP nào?
  DNS của CDN trả về IP của một edge gần người dùng
  (CDN dùng GeoDNS theo vị trí, hoặc anycast: nhiều edge cùng quảng bá một IP,
   mạng tự đưa gói tin tới edge gần nhất).

Bước 2. TCP + TLS với edge Hà Nội (gần, nên nhanh: vài ms thay vì vài chục ms).

Bước 3. Edge tra cache theo khóa (mặc định gần như là URL).
```

Cache của edge Hà Nội lúc 19:59:58:

| Khóa cache | Có? |
|---|---|
| `/assets/app.3f9a1c.js` | Chưa |

```
Bước 4a. Người đầu tiên: MISS
  Edge gọi về origin: edge ──► LB ──► Nginx ──► file trên object storage
  Origin trả về file kèm header:
    Cache-Control: public, max-age=31536000, immutable
  Edge lưu file, rồi trả cho người dùng.
```

| Khóa cache | Có? | Hết hạn |
|---|---|---|
| `/assets/app.3f9a1c.js` | **Có** | sau 1 năm |

```
Bước 4b. Những người tiếp theo ở khu vực Hà Nội: HIT
  Edge trả ngay từ cache. Origin KHÔNG thấy request nào.
```

Kết quả: origin nhận **khoảng một request cho mỗi edge** (cộng thêm vài lần khi cache bị đẩy ra), thay vì 200.000 × 30 request. Bài toán 53 Gbit/s ở mục 1.2 được chia cho hàng chục, hàng trăm edge.

### 7.3. Vì sao tên file có chuỗi `3f9a1c`

Đó là **mã băm nội dung** do công cụ build frontend sinh ra. Nội dung đổi thì tên đổi. Nhờ vậy:

- Có thể cache **một năm** và đánh dấu `immutable` (không bao giờ đổi), vì phiên bản mới sẽ có **tên mới**.
- Không bao giờ phải "xóa cache" (purge) cho file JS/CSS. Trang HTML trỏ sang tên mới là xong.

Trang HTML thì ngược lại: tên cố định, nên cache ngắn hoặc không cache.

### 7.4. Header `Cache-Control` cần biết

| Chỉ thị | Nghĩa |
|---|---|
| `public` | Cache dùng chung (CDN, proxy) được phép lưu |
| `private` | Chỉ trình duyệt của chính người dùng được lưu, CDN **không** được lưu |
| `no-store` | Không ai được lưu |
| `no-cache` | Được lưu, nhưng **phải hỏi lại origin** trước mỗi lần dùng (tên dễ gây hiểu lầm: nó không có nghĩa là "không cache") |
| `max-age=N` | Còn tươi trong N giây |
| `s-maxage=N` | Như `max-age` nhưng chỉ cho cache dùng chung (CDN); ở đó nó được ưu tiên hơn `max-age` |
| `stale-while-revalidate=N` | Hết hạn rồi vẫn được trả bản cũ thêm N giây trong lúc tải bản mới ở nền |
| `immutable` | Nội dung không đổi trong thời gian còn tươi, trình duyệt không cần hỏi lại |

### 7.5. Vì sao **không** để CDN trả trạng thái ghế

Thử cách ngây thơ: cache `GET /events/42/seats` ở CDN 30 giây.

```
20:00:00.0  Edge cache sơ đồ: A1 = AVAILABLE
20:00:00.4  u1 giữ A1 thành công (Redis). Edge vẫn giữ bản cũ.
20:00:01 → 20:00:30   Mọi người ở Hà Nội vẫn thấy A1 trống.
            Hàng chục nghìn người bấm "Giữ A1" → từng ấy POST đi thẳng về origin → từng ấy lỗi 409.
```

Ba lý do, từ nhẹ đến nặng:

1. **Dữ liệu đổi nhanh hơn cache.** 2.574 ghế, mỗi ghế đổi trạng thái nhiều lần trong phút đầu. Cache 30 giây gần như luôn sai. Và sơ đồ sai không giảm tải: nó **tạo thêm** request giữ ghế chắc chắn thất bại.
2. **Purge không đủ nhanh.** Có thể nghĩ: "mỗi lần ghế đổi thì purge". Nhưng lệnh purge phải lan tới mọi edge, mất thời gian, và hàng trăm lượt purge mỗi giây không phải cách CDN được thiết kế để dùng.
3. **Rò rỉ dữ liệu cá nhân.** Nếu response có phần riêng cho từng khách ("ghế bạn đang giữ: A1, hết hạn 20:10"), cache `public` ở CDN sẽ trả phần đó cho **người khác**. Response có dữ liệu cá nhân phải là `private` hoặc `no-store`.

Và lý do cốt lõi: **quyết định** giữ ghế không bao giờ được dựa vào bản sao có thể cũ. CDN chỉ là một tầng cache nữa, nên áp dụng đúng quy tắc của G4.10: cache để **xem**, nguồn sự thật để **quyết định**.

**Cách dung hòa có kiểm soát:** một bản tóm tắt **không cá nhân** ("khu VIP còn 12 ghế, khu Standard còn 340") có thể cache ở edge **1 giây** (`public, s-maxage=1`). Một giây cũ là chấp nhận được để hiển thị, và nó gộp hàng nghìn request mỗi giây ở mỗi edge thành khoảng một request về origin. Kỹ thuật cache rất ngắn như vậy gọi là **micro-caching**. Nút "Giữ ghế" vẫn đi thẳng về origin.

### 7.6. CDN còn làm được gì

- **Hấp thụ một phần tấn công DDoS**: tải bị chia ra nhiều edge thay vì dồn vào origin.
- **Waiting room ở edge**: một số CDN và dịch vụ chuyên biệt (ví dụ Cloudflare Waiting Room, Queue-it) giữ người dùng ở trang chờ ngay tại edge, rồi cho vào từng đợt (mục 8.4).

> ✅ **Tự kiểm tra 7:** Viết `Cache-Control` cho: (a) `app.3f9a1c.js`; (b) trang HTML Rock Night; (c) `GET /me/holds` (lượt giữ của tôi); (d) ảnh `poster-rock-night.jpg` (tên không có mã băm).
> <details><summary>Đáp án</summary>(a) <code>public, max-age=31536000, immutable</code>. (b) Ví dụ <code>public, s-maxage=30, max-age=0</code>: CDN giữ 30 giây, trình duyệt luôn hỏi lại; khi người tổ chức sửa trang thì purge. (c) <code>private, no-store</code>: dữ liệu cá nhân, đổi liên tục. (d) Tên không có mã băm nên không được đặt 1 năm (đổi ảnh thì khách vẫn thấy ảnh cũ tới 1 năm). Ví dụ <code>public, max-age=3600</code>; tốt hơn là đổi quy trình build để tên ảnh cũng có mã băm.</details>

---

## 8. Ghép lại: Rock Night lúc 20:00

### 8.1. Sơ đồ M8

```
                    200.000 trình duyệt
                     │                │
           static.*  │                │  api.*
                     ▼                ▼
                ┌─────────┐    ┌──────────────┐
                │   CDN   │    │ Waiting room │  cấp "vé vào cửa" có chữ ký
                └────┬────┘    └──────┬───────┘
                     │ miss           ▼
                     │         ┌──────────────┐
                     └───────► │  LB / proxy  │  L7, least_conn, health check readiness
                               └──────┬───────┘
                      ┌───────────────┼───────────────┐
                      ▼               ▼               ▼
                  ┌───────┐       ┌───────┐       ┌───────┐
                  │ app 1 │       │ app 2 │  ...  │ app N │   stateless, cache sơ đồ 500 ms
                  └───┬───┘       └───┬───┘       └───┬───┘
                      └───────┬───────┴───────┬───────┘
                              ▼               ▼
                         ┌────────┐     ┌────────────┐
                         │ Redis  │     │ PostgreSQL │   (+ read replica ở G9.02)
                         │ (hold) │     │ (booking)  │
                         └────────┘     └────────────┘
```

(Reverse proxy được gộp vào khối LB, vì ở nhiều triển khai một Nginx hay một ALB làm cả hai việc.)

### 8.2. Hành trình `GET /events/42/seats` (xem sơ đồ ghế)

| Bước | Ở đâu | Việc | Tải đi tiếp xuống dưới |
|---|---|---|---|
| 1 | DNS | `api.tickethub.example` → IP của LB | |
| 2 | CDN (nếu micro-cache bản tóm tắt) | Bản tóm tắt không cá nhân, `s-maxage=1` | Mỗi edge ~1 req/s về origin |
| 3 | LB | Kết thúc TLS, chọn instance theo least connections | Sơ đồ chi tiết: ~100.000 req/s |
| 4 | App, cache 500 ms trong RAM | Hit: trả ngay. Miss: đọc tiếp | Mỗi instance ~2 lần/giây |
| 5 | Redis + PostgreSQL | Gộp trạng thái: `BOOKED` từ PostgreSQL, `HELD` từ Redis | N instance × 2 lần/giây |

Với N = 50 instance (đủ cho 100.000 req/s theo giả định 2.000 req/s mỗi instance), bước 5 chỉ còn khoảng **100 lần đọc mỗi giây** dù có 200.000 người đang xem. Đó là sức mạnh của cache nhiều tầng, đổi lại sơ đồ có thể cũ khoảng nửa giây đến một giây. Ta chấp nhận được vì đây chỉ là **xem**.

### 8.3. Hành trình `POST /events/42/holds {A1, A2}` (giữ ghế)

| Bước | Ở đâu | Việc |
|---|---|---|
| 1 | Waiting room | Kiểm tra khách có "vé vào cửa" hợp lệ chưa. Chưa có thì trả trang chờ |
| 2 | LB / proxy | TLS, rate limit thô theo khách (ví dụ 5 lần giữ mỗi 10 giây), chọn instance |
| 3 | App (instance **bất kỳ**) | Kiểm tra đầu vào, `Idempotency-Key` |
| 4 | Redis, một script Lua | **Nguyên tử**: nếu mọi ghế trống thì `SET NX PX 600000` cho tất cả, ngược lại không giữ ghế nào (all-or-nothing) |
| 5 | App | Trả `201 {holdId: h-7, expiresAt}` hoặc `409` |

Sau đó, `POST /bookings {h-7}` có thể rơi vào **instance khác** mà vẫn đúng, vì h-7 nằm trong Redis chứ không nằm trong RAM của instance nào. So với bảng 4.2: lỗi ở bước 3 và bước 5 biến mất.

Thiết kế chi tiết của bước 4 và các ca hỏng đã có ở [G4.10](../gd4-backend/10-caching-redis.md), mục "Áp dụng vào TicketHub". Lưới an toàn cuối cùng vẫn là **ràng buộc duy nhất trong PostgreSQL** khi xác nhận.

### 8.4. Waiting room: giảm số người tranh cùng lúc

Kể cả khi mọi tầng chạy tốt, sự thật vẫn là: **2.574 ghế, 200.000 người**. Khoảng 197.000 người sẽ không có ghế, dù hệ thống nhanh đến đâu. Để họ cùng lúc đập vào API giữ ghế chỉ tạo ra 10.000 req/s, phần lớn là 409.

Waiting room đổi cách chơi:

1. 20:00 mọi người vào trang chờ (tĩnh, phát từ CDN, gần như không tốn gì).
2. Hệ thống cấp số thứ tự (ngẫu nhiên hay theo giờ đến là quyết định **nghiệp vụ**).
3. Mỗi giây cho vào một số người vừa với năng lực đã đo (ví dụ 500 người mỗi giây).
4. Người được vào nhận một **token có chữ ký** và hạn dùng; API giữ ghế chỉ nhận request có token hợp lệ.
5. Khi hết ghế, trang chờ báo "đã bán hết" và đóng cửa.

Đây là **load shedding** (chủ động từ chối hoặc hoãn bớt tải) ở mức sản phẩm. Thuật toán rate limiting nằm ở [G9.04](04-rate-limiting-resilience.md).

### 8.5. Little's Law: tính số request đồng thời và số kết nối

**Little's Law** nói: số request đang ở trong hệ thống cùng lúc (L) bằng tốc độ đến (λ) nhân thời gian mỗi request nằm trong hệ thống (W):

```
L = λ × W
```

Ví dụ đời thường: quán phở có 30 khách vào mỗi phút, mỗi khách ngồi 20 phút, thì lúc nào trong quán cũng có khoảng 30 × 20 = 600 khách. Quán chỉ có 200 ghế thì sẽ có hàng dài ngoài cửa.

Áp dụng cho API giữ ghế, sau waiting room còn λ = 2.000 req/s, mỗi request mất W = 50 ms:

```
L = 2.000 × 0,05 = 100 request đang xử lý cùng lúc
```

- Spring Boot dùng Tomcat với mặc định tối đa **200 thread** xử lý request (`server.tomcat.threads.max`). Xét riêng số thread thì một instance là đủ. Ta vẫn chạy nhiều instance để chịu lỗi và để còn CPU cho API xem sơ đồ.
- Nếu mỗi request giữ một kết nối PostgreSQL trong 20 ms: L_db = 2.000 × 0,02 = **40 kết nối** đang dùng cùng lúc. Pool HikariCP mặc định có **10 kết nối** mỗi instance; 20 instance là 200 kết nối mở sẵn, vượt `max_connections = 100` mặc định của PostgreSQL. Phải giảm pool mỗi instance, hoặc đặt một bộ gom kết nối (connection pooler, ví dụ PgBouncer) trước PostgreSQL.

Đây là kiểu phép tính bạn cần đưa vào design doc: nó biến "chắc là đủ" thành "đủ, vì...".

### 8.6. Nút cổ chai thật thường ở đâu

Thêm instance app giúp khi nút cổ chai là CPU của app. Nhưng với bán vé, nút cổ chai thật thường là **tranh chấp ghi trên cùng một dữ liệu**: hàng chục nghìn người cùng muốn ghế A1, và chỉ một người thắng. Việc kiểm tra và ghi A1 phải tuần tự ở **một** nơi (một key Redis, một dòng PostgreSQL, xem [G4.07](../gd4-backend/07-locking-db.md)). Thêm 100 instance app chỉ thêm 100 hàng người xếp trước cùng một cánh cửa.

Cách xử lý không phải "thêm máy" mà là:

- **Từ chối nhanh và rẻ**: thao tác nguyên tử `SET NX` thất bại trả về ngay, không giữ khóa.
- **Giảm số người tranh cùng lúc**: waiting room.
- **Đo trước khi sửa**: metrics và tracing ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)) cho biết thời gian đang tiêu ở đâu.

---

## 9. Luyện tập

Viết code vào file nháp **ngoài repo** và chạy bằng `java TenFile.java`. Nếu terminal Windows hiện sai dấu tiếng Việt, chạy `java -Dstdout.encoding=UTF-8 TenFile.java`.

### Bài 1: mô phỏng round robin và least connections

Viết `LbLab.java` mô phỏng mục 5.4:

- `record Request(int id, int arrival, int service)`.
- Lớp `Instance` có một worker, xếp hàng FIFO: request bắt đầu lúc `max(lúc instance rảnh, lúc đến)`, xong lúc `bắt đầu + service`.
- `outstanding(t)`: số request đã nhận mà **chưa xong** tại thời điểm `t` (xong đúng lúc `t` thì tính là đã xong).
- Interface `Balancer { Instance pick(List<Instance> all, Request r); }`, cài hai bản: round robin và least connections (hòa thì chọn instance số nhỏ hơn).
- 12 request, request `i` đến lúc `i`, thời gian xử lý lặp lại theo mẫu `{6, 1, 1}`.

**Kết quả mong đợi** (dòng cuối của mỗi phần):

```
== Round robin ==
...
Trung bình 4.17, lâu nhất 15

== Least connections ==
...
Trung bình 2.67, lâu nhất 6
```

Từng dòng ở giữa phải khớp với hình và bảng ở mục 5.4.

**Mở rộng:** (a) đổi mẫu thành `{1, 1, 1}`: hai thuật toán cho kết quả thế nào, vì sao? (b) đổi mẫu thành `{6, 1, 1, 1}` (chu kỳ 4, không trùng với 3 instance): round robin còn tệ như trước không?

<details>
<summary>💡 Gợi ý</summary>

- Round robin cần một biến đếm sửa được bên trong lambda; dùng mảng một phần tử `int[] next = {0}`.
- Least connections: duyệt các instance, giữ instance có `outstanding(r.arrival())` nhỏ nhất; dùng `<` (không phải `<=`) để khi hòa thì giữ instance số nhỏ hơn.

</details>

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
import java.util.*;

public class LbLab {

  record Request(int id, int arrival, int service) {}

  /** Một instance có đúng 1 worker, xếp hàng FIFO. */
  static final class Instance {
    final int id;
    final List<int[]> jobs = new ArrayList<>(); // {start, finish}
    int freeAt = 0;

    Instance(int id) { this.id = id; }

    /** Số request chưa xong tại thời điểm t (đang chạy + đang chờ). */
    int outstanding(int t) {
      int n = 0;
      for (int[] j : jobs) if (j[1] > t) n++;
      return n;
    }

    int[] accept(Request r) {
      int start = Math.max(freeAt, r.arrival());
      int finish = start + r.service();
      freeAt = finish;
      int[] job = {start, finish};
      jobs.add(job);
      return job;
    }
  }

  interface Balancer { Instance pick(List<Instance> all, Request r); }

  static void run(String name, Balancer lb, List<Request> reqs) {
    List<Instance> all = List.of(new Instance(0), new Instance(1), new Instance(2));
    System.out.println("== " + name + " ==");
    int sum = 0, max = 0;
    for (Request r : reqs) {
      Instance in = lb.pick(all, r);
      int[] job = in.accept(r);
      int resp = job[1] - r.arrival();
      sum += resp;
      max = Math.max(max, resp);
      System.out.printf("req %2d (t=%2d, %d đv) -> instance %d, xong t=%2d, phản hồi %2d%n",
          r.id(), r.arrival(), r.service(), in.id, job[1], resp);
    }
    System.out.printf("Trung bình %.2f, lâu nhất %d%n%n", (double) sum / reqs.size(), max);
  }

  public static void main(String[] args) {
    List<Request> reqs = new ArrayList<>();
    int[] pattern = {6, 1, 1};
    for (int i = 0; i < 12; i++) reqs.add(new Request(i, i, pattern[i % 3]));

    int[] next = {0};
    run("Round robin", (all, r) -> all.get(next[0]++ % all.size()), reqs);
    run("Least connections", (all, r) -> {
      Instance best = all.get(0);
      for (Instance in : all) {
        if (in.outstanding(r.arrival()) < best.outstanding(r.arrival())) best = in;
      }
      return best;
    }, reqs);
  }
}
```

**Mở rộng (a):** mọi request nhẹ như nhau và đến cách nhau 1 đơn vị, nên instance nào cũng rảnh khi request tới. Cả hai thuật toán đều cho phản hồi 1 với mọi request. Khi request đồng đều, round robin là đủ.

**Mở rộng (b):** request nặng ở vị trí 0, 4, 8 rơi vào instance 0, 1, 2 (vì 4 mod 3 = 1, 8 mod 3 = 2), nên round robin không còn dồn hết vào một chỗ. Tự chạy để xem con số. Bài học: round robin tệ nhất khi tải có **chu kỳ trùng với số instance**, và ngoài đời bạn không kiểm soát được điều đó.

</details>

### Bài 2: kiểm kê trạng thái (trên giấy)

Đọc lại [class diagram M0](../../architecture/class-diagram-m0.md). Với **mỗi** thành phần có trạng thái thay đổi được (`SeatMap`, `Seat.status`, `Hold`, `Waitlist`, `Booking`...), ghi: (1) ở M8 nó nằm ở đâu, (2) nếu để sai chỗ (trong RAM instance) thì kịch bản lỗi cụ thể là gì.

**Tự đối chiếu:** bảng ở mục 4.5. Bạn phải có ít nhất một kịch bản bán trùng (Hold hoặc Seat trong RAM) và một kịch bản "mất dữ liệu khi instance bị thay" (Waitlist hoặc Booking).

### Bài 3: ước lượng cho một sự kiện khác

"Jazz Day" bán 500 ghế, dự kiến 20.000 người chờ lúc 19:00. Trang tự làm mới sơ đồ mỗi 3 giây, mỗi người bấm giữ ~2 lần trong phút đầu, trang nặng 1,5 MB.

Tính: (a) req/s xem sơ đồ, (b) req/s giữ ghế, (c) băng thông file tĩnh trong phút đầu (Gbit/s), (d) với một instance chịu 2.000 req/s cho API sơ đồ, cần bao nhiêu instance nếu **không** có cache trong RAM.

<details>
<summary>🔑 Đáp án</summary>

(a) 20.000 / 3 ≈ **6.700 req/s**. (b) 20.000 × 2 / 60 ≈ **670 req/s**. (c) 20.000 × 1,5 MB = 30.000 MB trong 60 giây = 500 MB/s ≈ **4 Gbit/s**. Một máy có card 10 Gbit/s về lý thuyết gửi được, nhưng còn rất ít dư địa và khách ở xa vẫn chậm; CDN vẫn đáng dùng. (d) 6.700 / 2.000 ≈ 3,4, nên **4 instance**, cộng dư phòng một instance chết: **5**. Có cache 500 ms trong RAM thì tải xuống Redis/PostgreSQL chỉ còn khoảng 2 lần/giây mỗi instance.

</details>

### Bài 4: vẽ hành trình khi có sự cố

Vẽ (trên giấy hoặc file nháp) hành trình từng bước của `POST /bookings {holdId: h-7}` qua mọi tầng ở mục 8.1, kể cả trường hợp **instance chết sau khi đã ghi booking vào PostgreSQL nhưng trước khi trả response**. Khách thấy gì? Khách bấm lại thì sao?

<details>
<summary>🔑 Đáp án</summary>

1. Trình duyệt → DNS → LB (không qua CDN: đây là `POST` và là dữ liệu cá nhân).
2. LB chọn instance theo least connections. Instance chết giữa chừng thì LB thấy kết nối bị đóng, trả `502` cho client. LB **không** tự thử lại vì đây là `POST` (mục 5.6).
3. Khách thấy lỗi, bấm lại. Request mới mang **cùng `Idempotency-Key`**, rơi vào instance khác.
4. Instance mới tra idempotency key (trong Redis hoặc PostgreSQL), thấy request này đã hoàn thành, trả lại **đúng booking cũ**. Không có booking thứ hai.
5. Nếu không có idempotency key: instance mới thử tạo booking cho h-7 lần nữa, ràng buộc duy nhất `hold_id` chặn lại. Khách nhận lỗi khó hiểu dù thực ra đã có vé. Đây là lý do G4.12 là bài bắt buộc trước M8.

</details>

---

## 10. Áp dụng vào TicketHub: design doc scaling ở M8

Roadmap ghi đầu ra của GĐ9: **design doc "Scaling TicketHub cho flash sale", kèm kết quả load test** ([SWE Roadmap](../../SWE-Roadmap.md), mốc M8). Bài này cho bạn phần "tầng web và app" của design doc đó. Phần database ở [G9.02](02-replication-sharding.md), phần nhất quán ở [G9.03](03-cap-consistency.md). Cách viết design doc ở [G3.10](../gd3-thiet-ke/10-adr-design-doc.md).

Phần này đi qua **các quyết định**, không đưa sẵn design doc hoàn chỉnh. Bạn tự viết, dùng số liệu **đo được** của mình ở M5–M6.

### 10.1. Quyết định 1: app stateless, trạng thái ở đâu

Dùng bảng kiểm kê ở Bài 2. Ghi rõ trong design doc: "mọi instance giống hệt nhau, có thể tắt bất kỳ instance nào bất kỳ lúc nào". Rồi **chứng minh** bằng load test (10.6, kịch bản 3).

| Phương án | Ưu | Nhược | Kết luận |
|---|---|---|---|
| Giữ `Event` trong RAM + sticky session | Ít sửa code | Bán trùng (mục 4.3), mất hold khi instance chết | Loại |
| Một instance duy nhất, scale dọc | Không cần nghĩ phân tán | SPOF, có trần, không deploy được lúc mở bán | Loại cho M8 |
| **Stateless, hold ở Redis, booking ở PostgreSQL** | Scale ngang, chịu lỗi | Hai nơi lưu, phải nghĩ các ca hỏng (G4.10) | **Chọn** |

### 10.2. Quyết định 2: load balancer và thuật toán

- L7 (cần định tuyến `/payments/*` sang Payment service tách ra ở M8, cần kết thúc TLS).
- **Least connections**, vì request xem sơ đồ và request giữ ghế nặng nhẹ khác nhau (mục 5.4). Ghi lại kết quả Bài 1 làm lý do.
- Health check readiness, connection draining khi deploy.
- **Không** bật retry cho `POST` ở LB.

### 10.3. Quyết định 3: chính sách cache theo từng loại response

| Response | `Cache-Control` | Ai cache |
|---|---|---|
| JS, CSS, font có mã băm | `public, max-age=31536000, immutable` | CDN + trình duyệt |
| Trang HTML sự kiện | `public, s-maxage=30, max-age=0` | CDN, purge khi người tổ chức sửa |
| Tóm tắt số ghế còn theo khu (không cá nhân) | `public, s-maxage=1` (micro-cache) | CDN |
| Sơ đồ ghế chi tiết | `no-store` ở HTTP; cache 500 ms trong RAM app | App |
| `/me/holds`, `/me/bookings` | `private, no-store` | Không ai |
| Mọi `POST` | Không cache | |

### 10.4. Quyết định 4: waiting room

Ghi số người cho vào mỗi giây **bằng số đo được** từ load test (không phải con số đoán). Ghi rõ đây là quyết định nghiệp vụ cần chủ sản phẩm duyệt: vào theo thứ tự đến hay ngẫu nhiên.

### 10.5. Quyết định 5: database scale dọc trước

Ở M8, PostgreSQL vẫn là **một** leader. Tăng cỡ máy, thêm read replica cho truy vấn đọc ([G9.02](02-replication-sharding.md)), đặt PgBouncer nếu tổng kết nối vượt giới hạn (mục 8.5). Không shard.

### 10.6. Kịch bản load test cần có (k6, xem [G5.04](../gd5-kiem-thu/04-e2e-contract-load.md))

| # | Kịch bản | Đo gì | Đạt khi |
|---|---|---|---|
| 1 | Tăng dần người xem sơ đồ tới khi p99 > 500 ms | Năng lực một instance | Có con số thật thay cho "2.000 req/s giả định" |
| 2 | 10.000 người cùng giữ 100 ghế trong 10 giây | Số booking, số 409 | **Số ghế đã bán ≤ 100, không ghế nào có hai booking** |
| 3 | Như kịch bản 2, giữa chừng tắt một instance | Lỗi khách thấy, dữ liệu | Không bán trùng, không mất booking đã xác nhận; lỗi chỉ trong vài giây |
| 4 | Deploy phiên bản mới giữa lúc tải cao | Số 5xx | Gần 0 nhờ connection draining |
| 5 | Mẫu request có chu kỳ trùng số instance | Phân bố tải từng instance | Least connections giữ tải đều |

Truy vấn kiểm tra sau kịch bản 2 và 3:

```sql
-- Không được trả về dòng nào
SELECT event_id, seat_code, COUNT(*)
FROM booking_seats
WHERE status = 'CONFIRMED'
GROUP BY event_id, seat_code
HAVING COUNT(*) > 1;
```

(Tên bảng và cột là ví dụ; dùng tên thật trong migration của bạn ở M3.)

### 10.7. Ghi chú cho PR hoặc ADR

```markdown
### Scaling (M8)
- App stateless: hold ở Redis (TTL), booking ở PostgreSQL, không có trạng thái trong RAM
  ngoài cache sơ đồ 500 ms để xem. Kiểm chứng: load test kịch bản 3 (tắt instance giữa chừng).
- LB L7, least connections (round robin dồn tải khi request nặng nhẹ khác nhau: xem mô phỏng).
- CDN chỉ cho file tĩnh và tóm tắt không cá nhân (s-maxage=1). Trạng thái ghế không qua CDN.
- Ước lượng: 2.000 req/s giữ ghế sau waiting room × 20 ms giữ kết nối DB = 40 kết nối đồng thời
  (Little's Law). Pool 5/instance × 16 instance = 80 < max_connections 100
  (16 là số instance ví dụ; thay bằng số thật sau load test).
```

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Thiết kế microservices và sharding cho 100 người dùng | Trả giá phức tạp cho tải không tồn tại | Bắt đầu đơn giản; đo rồi mới scale |
| Thêm instance app khi nút cổ chai là DB hoặc tranh chấp trên một ghế | Thêm người xếp hàng trước cùng một cánh cửa (mục 8.6) | Đo trước; giảm tranh chấp bằng thao tác nguyên tử và waiting room |
| Giữ hold, session, file trong RAM hoặc ổ đĩa của instance | Bán trùng, mất dữ liệu khi instance bị thay (mục 4.2) | Stateless; trạng thái ở Redis, PostgreSQL, object storage |
| Dùng sticky session để "chữa" trạng thái cục bộ | Chỉ chữa dữ liệu riêng của một khách, không chữa dữ liệu dùng chung (mục 4.3) | Bỏ trạng thái cục bộ |
| Round robin cho request nặng nhẹ khác nhau | Chia đều số request, không chia đều công việc (mục 5.4) | Least connections hoặc power of two choices |
| Cho LB tự thử lại `POST` | Có thể giữ ghế hoặc tạo booking hai lần | Chỉ thử lại request idempotent; dùng idempotency key |
| Cache trạng thái ghế ở CDN | Cũ, tạo thêm 409, có thể rò dữ liệu cá nhân (mục 7.5) | CDN cho file tĩnh và dữ liệu không cá nhân, được phép cũ |
| Đặt `public` cho response có dữ liệu cá nhân | CDN trả dữ liệu của khách này cho khách khác | `private, no-store` |
| Hiểu `no-cache` là "không cache" | `no-cache` nghĩa là phải hỏi lại trước khi dùng | Muốn không lưu thì dùng `no-store` |
| Tin `X-Forwarded-For` do client gửi | Client tự ghi được, lách rate limit | Chỉ tin phần do proxy của mình thêm vào |
| Tăng số instance mà quên tổng kết nối DB | 20 instance × 10 = 200 > `max_connections` 100 | Tính bằng Little's Law; giảm pool hoặc dùng PgBouncer |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Scale dọc và scale ngang khác nhau thế nào? Bạn chọn cái nào cho database, cái nào cho app?</summary>

Scale dọc là máy to hơn: không đổi code, nhưng có trần, là SPOF, đổi cỡ thường phải dừng máy. Scale ngang là thêm máy: gần như không có trần và chịu lỗi được, nhưng app phải stateless và cần load balancer. Với **app**: scale ngang sớm, vì app stateless dễ nhân bản và cần chịu lỗi. Với **database**: scale dọc lâu nhất có thể (index, cache, máy to hơn, read replica), vì chia nhỏ dữ liệu (sharding) đánh mất transaction và join dễ dàng. Câu trả lời tốt luôn kèm "đo trước để biết nút cổ chai ở đâu".

</details>

<details>
<summary><b>Q2.</b> "Stateless" nghĩa là gì? Service bán vé có trạng thái giữ ghế thì làm sao stateless được?</summary>

Stateless nghĩa là instance không giữ trạng thái nào cần tồn tại lâu hơn một request hoặc cần được instance khác nhìn thấy. Trạng thái không biến mất, nó được **đẩy xuống** nơi lưu dùng chung: lượt giữ ghế vào Redis (mỗi ghế một key, `SET NX` có TTL), booking vào PostgreSQL. Instance nào nhận request cũng đọc và ghi cùng một nơi, nên kết quả như nhau. Cái giá: nơi lưu dùng chung thành điểm tập trung tải, phải scale riêng (replication, cache).

</details>

<details>
<summary><b>Q3.</b> Khi nào round robin tệ? Bạn thay bằng gì?</summary>

Khi request nặng nhẹ khác nhau, đặc biệt khi chuỗi request có chu kỳ trùng với số instance: mọi request nặng rơi vào cùng một instance trong khi các instance khác rảnh. Thay bằng **least connections** (gửi tới instance có ít request chưa xong nhất) hoặc **power of two choices** (chọn ngẫu nhiên hai instance, lấy cái nhẹ hơn). Cái sau hợp khi có nhiều LB chạy song song, vì tránh việc mọi LB cùng dồn vào một instance "đang vắng".

</details>

<details>
<summary><b>Q4.</b> L4 và L7 load balancer khác nhau thế nào? TicketHub dùng loại nào?</summary>

L4 nhìn IP/port, chia theo **kết nối TCP**, nhanh, thường không giải mã TLS, không định tuyến theo URL. L7 đọc HTTP, chia theo **từng request**, kết thúc TLS, định tuyến theo đường dẫn hoặc header, có thể thử lại. TicketHub ở M8 dùng L7: cần định tuyến `/payments/*` sang Payment service, cần chia từng request khi trình duyệt dùng HTTP/2 (nhiều request trên một kết nối), và cần health check theo HTTP.

</details>

<details>
<summary><b>Q5.</b> Bạn có cache trang sự kiện lên CDN không? Còn trạng thái ghế?</summary>

File tĩnh có mã băm: cache 1 năm, `immutable`. Trang HTML sự kiện: cache ngắn ở CDN (vài chục giây), purge khi sửa. Tóm tắt số ghế còn theo khu, không cá nhân: có thể micro-cache 1 giây để chặn hàng nghìn request mỗi giây. Trạng thái ghế chi tiết và mọi thao tác giữ, xác nhận: **không**, vì dữ liệu đổi nhanh hơn cache, purge không theo kịp, sơ đồ cũ tạo thêm request thất bại, và quyết định không bao giờ được dựa trên bản sao có thể cũ. Response có dữ liệu cá nhân phải `private` hoặc `no-store`.

</details>

<details>
<summary><b>Q6.</b> Thiết kế hệ thống để 200.000 người cùng mua vé lúc 20:00 cho 2.574 ghế.</summary>

Khung trả lời: (1) Ước lượng: ~100k req/s file tĩnh, ~100k req/s xem sơ đồ, ~10k req/s giữ ghế, ~50 Gbit/s băng thông. (2) CDN cho file tĩnh và trang chờ. (3) Waiting room cho vào theo năng lực đã đo, vì chỉ khoảng 1,3% số người có ghế. (4) LB L7 least connections, N instance stateless. (5) Sơ đồ ghế: cache nhiều tầng (micro-cache ở edge, 500 ms trong app), chấp nhận cũ khoảng 1 giây để xem. (6) Giữ ghế: thao tác nguyên tử trong Redis (Lua, all-or-nothing, TTL 10 phút), idempotency key. (7) Xác nhận: transaction PostgreSQL với ràng buộc duy nhất làm lưới an toàn. (8) Load test chứng minh không bán trùng, kể cả khi tắt instance. Nêu rõ nút cổ chai là tranh chấp trên ghế, không phải CPU.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- Ước lượng trước: request mỗi giây, băng thông, số request đồng thời (Little's Law: L = λ × W).
- Scale dọc: đơn giản nhưng có trần và là SPOF. Database scale dọc lâu nhất có thể; app scale ngang sớm.
- Scale ngang cần **stateless**: trạng thái đẩy xuống Redis/PostgreSQL. Trạng thái trong RAM instance gây bán trùng; sticky session không chữa được dữ liệu dùng chung.
- Load balancer: L4 theo kết nối, L7 theo request. Round robin đều về số lượng, least connections đều về công việc. Health check readiness, connection draining, không tự thử lại `POST`.
- Reverse proxy: TLS, đệm client chậm, giới hạn, header. API gateway khi có nhiều service.
- CDN: file tĩnh có mã băm cache 1 năm. Trạng thái ghế không qua CDN; dữ liệu cá nhân `private, no-store`.
- Nút cổ chai của bán vé là tranh chấp trên ghế hot: giải bằng thao tác nguyên tử và waiting room, không phải thêm máy.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| SPOF là gì? | Thành phần mà nó chết thì cả hệ thống chết |
| Điều kiện để scale ngang app? | Stateless: không giữ trạng thái cần sống qua request hoặc cần instance khác thấy |
| Vì sao sticky session không chống được bán trùng? | Ghế là dữ liệu dùng chung giữa nhiều khách, mỗi khách dính một instance khác nhau |
| Round robin tệ khi nào? | Request nặng nhẹ khác nhau, nhất là khi chu kỳ trùng số instance |
| L4 LB chia theo gì? | Theo kết nối TCP |
| `no-cache` nghĩa là gì? | Được lưu nhưng phải hỏi lại origin trước khi dùng |
| Vì sao file JS có mã băm trong tên? | Cache được 1 năm; đổi nội dung thì đổi tên |
| Little's Law? | Số đồng thời = tốc độ đến × thời gian mỗi request |
| Mặc định `max_connections` của PostgreSQL? | 100 |
| Waiting room là gì? | Cho người dùng vào từng đợt theo năng lực, một dạng load shedding |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao trang bán vé hay sập lúc mở bán, và vì sao mua thêm máy chủ chưa chắc đã hết sập?"** Nếu bạn dùng được hình ảnh quán phở (thêm quầy, phiếu order treo ở bảng chung, người dẫn khách, và hàng chục nghìn người cùng muốn một suất) thì bạn đã hiểu bài.

### 13.4. Luyện thêm

- Đọc chương "Scale From Zero To Millions Of Users" trong sách của Alex Xu (dưới đây), rồi đối chiếu từng bước trong đó với sơ đồ mục 8.1: bước nào TicketHub cần, bước nào chưa.
- Chạy Nginx trong Docker ([G6.01](../gd6-devops/01-docker.md)) trước 3 tiến trình Java đơn giản trả về tên instance, thử lần lượt `upstream` mặc định, `least_conn`, `hash $arg_event consistent`, và quan sát response.

## Đọc thêm

- Martin Kleppmann, *Designing Data-Intensive Applications* (bản đầu, 2017), chương 1 "Reliable, Scalable, and Maintainable Applications": cách mô tả tải và hiệu năng, phân vị p99.
- Alex Xu, *System Design Interview – An Insider's Guide* (tập 1), chương 1 "Scale From Zero To Millions Of Users".
- Tài liệu Nginx: module `ngx_http_upstream_module` (các chỉ thị `least_conn`, `hash`, `random`, `max_fails`) và `ngx_http_proxy_module` (`proxy_next_upstream`, `proxy_buffering`).
- MDN Web Docs: các trang "Cache-Control" và "HTTP caching".
- The Twelve-Factor App (12factor.net), mục VI "Processes" và IX "Disposability".
- Michael Mitzenmacher, *The Power of Two Choices in Randomized Load Balancing* (luận án tiến sĩ, 1996): nguồn gốc của thuật toán chọn hai.
