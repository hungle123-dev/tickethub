# G9.06 — Ước lượng nhanh và luyện đề system design

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M8) |
| **Thời lượng** | Đọc 90–110 phút · Luyện tập: 1 đề mỗi tuần, 45 phút mỗi đề, trong 4–6 tuần |
| **Cần biết trước** | [G9.01 Scale](01-scale.md) · [G9.02 Replication, sharding](02-replication-sharding.md) · [G9.03 CAP](03-cap-consistency.md) · [G9.04 Rate limiting, resilience](04-rate-limiting-resilience.md) · [G9.05 Saga, Outbox, CQRS](05-pattern-phan-tan.md) · [G4.07 Locking trong DB](../gd4-backend/07-locking-db.md) |
| **Dùng cho** | **M8** design doc "Scaling TicketHub cho flash sale" và báo cáo load test · phỏng vấn system design từ mức middle trở lên |
| **Roadmap** | GĐ9 — "Ước lượng nhanh (back-of-the-envelope): QPS, storage, bandwidth" và "Luyện bài system design: URL shortener, chat app, news feed, ticket booking, notification system" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Ước lượng** QPS trung bình, QPS đỉnh, dung lượng lưu trữ, băng thông và bộ nhớ cho một hệ thống trong khoảng 5 phút, với mọi giả định được viết ra rõ ràng.
2. **Đọc ra kết luận thiết kế** từ con số: cái gì là nút thắt thật, cái gì không cần lo (ví dụ "không cần sharding vì dung lượng").
3. **Tính đủ** bài ước lượng flash sale Rock Night: từng phép tính, từng đơn vị, và phát hiện được thiết kế sai (gửi sơ đồ ghế 2,5 MB) chỉ bằng số.
4. **Trình bày** một bài system design 45 phút theo 6 bước, với ví dụ đầy đủ là "hệ thống bán vé".
5. **Đào sâu** phần khó nhất của bài bán vé (chống bán trùng khi giữ nhiều ghế) ở mức câu SQL, và so sánh các phương án.
6. **Tự luyện** năm đề kinh điển (URL shortener, rate limiter, chat, news feed, notification) và tự chấm theo dàn ý mẫu.

## Bản đồ bài học

```
 1. Vì sao cần ước lượng
        │
        ▼
 2. Bộ đồ nghề: con số nên thuộc ──► 3. Phương pháp 6 bước
        │
        ▼
 4. Ước lượng đầy đủ: flash sale Rock Night
    (giả định → QPS → ghi → lưu trữ → băng thông → bộ nhớ → máy → DB → thanh toán → phòng chờ)
        │
        ▼
 5. Khung trả lời phỏng vấn 45 phút ──► 6. Bài mẫu: "Thiết kế hệ thống bán vé"
        │
        ▼
 7. Năm đề luyện tập + dàn ý mẫu ──► 8. Bài tập ước lượng ──► 9. Áp dụng TicketHub M8
                                                                    │
                                      10. Sai lầm ◄── 11. Phỏng vấn ◄┘──► 12. Ôn tập
```

---

## 1. Vì sao cần ước lượng

### 1.1. Tình huống

Ba tuần trước đêm mở bán Rock Night, người phụ trách sản phẩm hỏi bạn: **"Đêm đó cần bao nhiêu máy? Database hiện tại có chịu nổi không? Có cần mua thêm gì không?"**

Hai câu trả lời ngây thơ:

- **"Cứ thuê 50 máy cho chắc."** Có thể thừa gấp 10 lần (lãng phí), hoặc vẫn sập, vì nút thắt không nằm ở số máy API mà ở database hay băng thông. Thêm máy không cứu được một thiết kế gửi 2,5 MB cho mỗi lần xem sơ đồ ghế.
- **"Cứ chạy thử rồi tính."** Load test là bước bắt buộc ([G5.04](../gd5-kiem-thu/04-e2e-contract-load.md)), nhưng để thiết kế load test bạn cũng cần biết phải bắn bao nhiêu request, loại nào. Và nếu thiết kế sai từ gốc, bạn chỉ biết sau khi đã xây xong.

Mục 4 sẽ cho thấy: chỉ bằng phép nhân trên giấy, ta phát hiện thiết kế sơ đồ ghế ban đầu cần **667 Gbit/s** băng thông, một con số không hệ thống nào của TicketHub có. Phát hiện trong 2 phút, trước khi viết dòng code nào.

### 1.2. Ước lượng nhanh là gì

**Back-of-the-envelope estimation** (ước lượng "mặt sau phong bì") là tính nhanh bằng những con số tròn để biết **độ lớn** (cỡ 10, 100 hay 10.000), không phải con số chính xác. Mục tiêu: đúng trong khoảng **×10**. Biết là "cỡ 40.000 req/s" là đủ để quyết định; con số thật là 38.000 hay 45.000 không đổi được quyết định nào.

Ví dụ đời thường: bạn định chở đồ chuyển nhà. Không cần cân từng thùng; bạn ước "khoảng 30 thùng, mỗi thùng cỡ 15 kg, tổng gần nửa tấn, xe máy không chở nổi, cần xe ba gác". Độ chính xác đó đủ để chọn phương tiện.

Phỏng vấn system design (thường từ mức middle trở lên) kiểm tra đúng kỹ năng này: tư duy có cấu trúc, ước lượng có giả định rõ ràng, và đánh đổi có lý do.

---

## 2. Bộ đồ nghề: những con số nên thuộc

### 2.1. Quy đổi thời gian

| Khoảng | Số giây | Làm tròn để nhẩm |
|---|---|---|
| 1 phút | 60 | |
| 1 giờ | 3.600 | |
| 1 ngày | 86.400 | **≈ 10⁵** (sai lệch ~15%, chấp nhận được) |
| 1 tháng (30 ngày) | 2.592.000 | ≈ 2,5 × 10⁶ |
| 1 năm | ~31,5 triệu | ≈ 3 × 10⁷ |

Hệ quả hay dùng: **1 triệu request/ngày ≈ 12 req/s** trung bình (10⁶ / 86.400 = 11,6).

### 2.2. Lũy thừa và dung lượng

| Lũy thừa 2 | Giá trị đúng | Xấp xỉ | Đơn vị |
|---|---|---|---|
| 2¹⁰ | 1.024 | 10³ | KB |
| 2²⁰ | 1.048.576 | 10⁶ | MB |
| 2³⁰ | ~1,07 tỷ | 10⁹ | GB |
| 2⁴⁰ | ~1,1 nghìn tỷ | 10¹² | TB |

Kích thước thường gặp (để ước, không phải chính xác): một mã UUID dạng chữ 36 byte; một dòng nghiệp vụ nhỏ (booking) vài trăm byte; một dòng log JSON vài trăm byte; ảnh thumbnail vài chục KB; vé PDF có QR cỡ 100 KB.

**Byte và bit**: băng thông mạng tính bằng **bit**/giây. 1 byte = 8 bit. Card mạng "10 Gbit/s" chuyển tối đa khoảng 1,25 GB/s. Quên nhân 8 là lỗi phổ biến nhất trong ước lượng băng thông.

### 2.3. Độ trễ: thứ tự độ lớn

Bảng dưới phỏng theo danh sách "Numbers everyone should know" do Jeff Dean phổ biến. Phần cứng hiện đại nhanh hơn ở vài dòng (ví dụ SSD NVMe), nên hãy nhớ **bậc độ lớn và tỉ lệ giữa các dòng**, không phải con số cụ thể.

| Thao tác | Cỡ | So với đọc RAM |
|---|---|---|
| Đọc L1 cache | ~1 ns | nhanh hơn 100 lần |
| Đọc RAM | ~100 ns | 1 |
| Đọc ngẫu nhiên SSD | ~100 µs | chậm hơn ~1.000 lần |
| Round trip trong cùng datacenter | ~0,5 ms | ~5.000 lần |
| Truy vấn DB đơn giản có index (gồm mạng) | ~1 ms | ~10.000 lần |
| Đọc tuần tự 1 MB từ SSD | ~1 ms (NVMe nhanh hơn) | |
| Seek ổ đĩa cơ | ~10 ms | ~100.000 lần |
| Round trip Việt Nam ↔ Singapore | vài chục ms | |
| Round trip châu Á ↔ Mỹ | ~150–200 ms | ~1.000.000 lần |

Ba bài học rút ra:

- **Bộ nhớ ≫ đĩa ≫ mạng xa.** Đó là lý do cache trong RAM (Redis) có ý nghĩa.
- **Gọi mạng tuần tự cộng dồn.** Một request gọi DB 50 lần tuần tự, mỗi lần 1 ms, là 50 ms chỉ cho chờ (lỗi "N+1 query").
- **Khoảng cách địa lý là vật lý**, không tối ưu code được. Khách ở Mỹ gọi server ở Việt Nam luôn mất trên 150 ms mỗi vòng; giải pháp là CDN hoặc đặt server gần khách ([G9.01](01-scale.md)).

### 2.4. Năng lực tham khảo (rất thô)

| Thành phần | Cỡ (một máy/instance) | Ghi chú |
|---|---|---|
| App Java, request đơn giản | 1.000–5.000 req/s | Phụ thuộc mạnh vào việc request làm gì |
| PostgreSQL, đọc đơn giản có index | vài nghìn đến vài chục nghìn truy vấn/s | Ghi có giao dịch ít hơn nhiều |
| Redis, lệnh đơn giản | ~100.000 lệnh/s | Pipelining có thể cao hơn nhiều |
| Kết nối PostgreSQL mặc định | `max_connections = 100` | Mỗi kết nối là một process |

> 💬 **Nói thật:** bảng 2.4 sai số rất lớn. Một request "đơn giản" của bạn có thể nặng gấp 10 lần của người khác. Dùng nó để **ước bậc**, rồi **đo** bằng load test ở M8. Trong phỏng vấn, nói rõ "tôi giả định một instance chịu khoảng 2.000 req/s, cần đo lại" là điểm cộng, không phải điểm trừ.

### 2.5. Độ sẵn sàng: các "số 9"

| Sẵn sàng | Thời gian chết mỗi năm | Mỗi tháng (30 ngày) |
|---|---|---|
| 99% | ~3,65 ngày | ~7,2 giờ |
| 99,9% | ~8,76 giờ | ~43 phút |
| 99,99% | ~52,6 phút | ~4,3 phút |

Liên quan tới SLO và error budget ở [G7.04](../gd7-giam-sat/04-slo.md).

---

## 3. Phương pháp: 6 bước

```
 1. Viết giả định        (số người dùng, hành vi, kích thước dữ liệu, thời gian lưu)
 2. QPS trung bình       = tổng request mỗi ngày / 86.400
 3. QPS đỉnh             = trung bình × hệ số đỉnh   (hoặc tính trực tiếp từ kịch bản đỉnh)
 4. Lưu trữ              = số bản ghi × kích thước × thời gian lưu × (hệ số index, bản sao)
 5. Băng thông           = QPS × kích thước mỗi phản hồi   (nhớ × 8 để ra bit)
 6. Kết luận             mỗi con số dẫn tới quyết định gì? nút thắt ở đâu?
```

Ba thói quen giúp không sai:

- **Viết đơn vị cạnh mọi con số** (req/s, byte, GB/ngày). Phần lớn lỗi ước lượng là lỗi đơn vị.
- **Làm tròn mạnh tay, nhưng chỉ một lần mỗi bước**: 86.400 thành 10⁵, 2,5 triệu thành 2,5 × 10⁶. Đừng làm tròn chồng làm tròn.
- **Bước 6 quan trọng nhất.** Một con số không dẫn tới quyết định nào là con số thừa.

**Hệ số đỉnh** (peak factor): tỉ lệ giữa tải lúc cao điểm và tải trung bình. Hệ thống thông thường cỡ 2–10 lần. Bán vé lúc mở bán thì khác hẳn: tải tập trung vào vài phút, hệ số có thể lên hàng trăm, hàng nghìn lần. Với kiểu tải này, **tính trực tiếp từ kịch bản đỉnh** (bao nhiêu người, mỗi người làm gì trong phút đầu) chính xác hơn nhiều so với lấy trung bình nhân hệ số.

---

## 4. Ước lượng đầy đủ: đêm mở bán Rock Night

Mọi phép tính trong mục này đã được kiểm tra lại bằng script.

### 4.1. Bước 1: giả định

| # | Giả định | Giá trị | Lấy từ đâu |
|---|---|---|---|
| G1 | Số ghế Rock Night | 50.000 | Sơ đồ địa điểm |
| G2 | Số người chờ mua lúc 20:00 | 500.000 | Lượt đăng ký nhận thông báo × tỉ lệ quay lại |
| G3 | Request mỗi người trong phút đầu | 5 (4 đọc: trang sự kiện, sơ đồ ghế nhiều lần; 1 ghi: giữ ghế) | Quan sát hành vi, sẽ kiểm chứng bằng log |
| G4 | Số ghế mỗi lượt giữ | 2 | Trung bình bán vé concert |
| G5 | Ngày thường | 200.000 khách/ngày, mỗi khách 20 request | Số liệu hiện tại |
| G6 | Kích thước một ghế trong JSON sơ đồ | ~50 byte, ví dụ `{"code":"A1","zone":"VIP","status":"AVAILABLE"}` | Đo thử một phản hồi |
| G7 | Một instance app chịu | 2.000 req/s | **Giả định, phải đo** |
| G8 | Một giao dịch giữ ghế | ~5 ms trong DB | Đo ở M4 |
| G9 | Một năm | 2.000 sự kiện, trung bình bán 5.000 vé mỗi sự kiện | Kế hoạch kinh doanh |

Đây là phần nhiều người bỏ qua, và là phần người phỏng vấn đánh giá cao nhất. Giả định sai thì kết quả sai, nhưng **giả định được viết ra thì sửa được**.

### 4.2. Bước 2: ngày thường

```
200.000 khách × 20 request = 4.000.000 request/ngày
4.000.000 / 86.400         ≈ 46 req/s trung bình
đỉnh ngày thường (× 3)     ≈ 140 req/s
```

Kết luận: ngày thường, **một** instance app (G7: 2.000 req/s) dư sức. Chạy 2 instance chỉ để có dự phòng khi một cái chết.

### 4.3. Bước 3: đỉnh của đêm mở bán

```
500.000 người × 5 request = 2.500.000 request trong 60 giây
2.500.000 / 60            ≈ 41.667 req/s       (làm tròn: ~42.000)
  trong đó đọc:  500.000 × 4 / 60 ≈ 33.333 req/s
           ghi:  500.000 × 1 / 60 ≈  8.333 req/s
hệ số đỉnh so với trung bình ngày thường: 41.667 / 46 ≈ 900 lần
```

Hệ số **900 lần**. Nếu bạn dùng công thức "trung bình × 3" cho đêm này, bạn ước thấp 300 lần. Đây là lý do mục 3 khuyên tính trực tiếp từ kịch bản.

### 4.4. Ghi: bao nhiêu lượt giữ ghế thành công?

```
số lượt giữ thành công tối đa = 50.000 ghế / 2 ghế mỗi lượt = 25.000
số lượt thử trong phút đầu    = 500.000
tỉ lệ thành công              = 25.000 / 500.000 = 5%
```

Kết luận quan trọng: **95% lệnh ghi sẽ thất bại** (ghế đã có người giữ). Vậy:

- Đường **thất bại phải cực rẻ**. Một lệnh giữ ghế đã hết mà vẫn mở giao dịch DB, khóa dòng, rồi rollback là lãng phí 19 lần trên mỗi 20 lệnh. Kiểm tra nhanh trước bằng Redis (bitmap trạng thái ghế) và từ chối ngay khi chắc chắn ghế không còn; chỉ các lệnh "có cơ hội" mới xuống DB.
- **Ghế nóng** (hàng A, giữa sân khấu) tập trung tranh chấp. Hàng nghìn lệnh cùng nhắm A1 trong một giây nghĩa là hàng nghìn giao dịch tranh nhau một dòng. Đây là nút thắt thật, không phải tổng QPS.

### 4.5. Lưu trữ

**Dữ liệu một sự kiện:**

```
50.000 ghế × ~100 byte mỗi dòng = 5 MB
```

**Dữ liệu nghiệp vụ một năm** (G9):

```
vé:       2.000 sự kiện × 5.000 vé          = 10.000.000 vé × 200 byte  = 2,0 GB
booking:  10.000.000 vé / 2 vé mỗi booking  =  5.000.000    × 500 byte  = 2,5 GB
hold:     ~3 lượt giữ cho mỗi booking       = 15.000.000    × 200 byte  = 3,0 GB
tổng                                                                      = 7,5 GB/năm
nhân 2 cho index                                                          ≈ 15 GB/năm
5 năm                                                                     ≈ 75 GB
```

Kết luận: **75 GB sau 5 năm**, một PostgreSQL bình thường chứa thoải mái. **Không cần sharding vì dung lượng** ([G9.02](02-replication-sharding.md)). Nếu sau này cần sharding, lý do sẽ là tải ghi, không phải dung lượng.

**Log** thì khác:

```
phút đầu:  2.500.000 request × 500 byte/dòng log = 1,25 GB trong 1 phút
10 phút mở bán: ~10.000.000 request × 500 byte   = 5 GB
```

Năm GB log trong 10 phút, gần bằng **cả năm** dữ liệu nghiệp vụ. Kết luận bất ngờ: trong đêm mở bán, **log mới là thứ phình nhanh nhất**. Cần: không log từng request thành công ở mức INFO, lấy mẫu (sampling), hệ thống log chịu được đợt ghi này ([G7.01](../gd7-giam-sat/01-logging.md)).

**Vé PDF** (nếu lưu file): 10 triệu vé × 100 KB = **1 TB/năm**. Không nhét vào database; đưa lên object storage (S3 hoặc tương đương) hoặc sinh lại khi cần.

### 4.6. Băng thông: nơi thiết kế sai lộ ra

Thiết kế ban đầu: mỗi lần xem sơ đồ ghế, API trả nguyên JSON 50.000 ghế.

```
kích thước phản hồi = 50.000 ghế × 50 byte = 2.500.000 byte = 2,5 MB
băng thông = 33.333 req/s × 2,5 MB = 83 GB/s = 83 × 8 = 667 Gbit/s
```

**667 Gbit/s.** Một server thường có card 10–25 Gbit/s. Không có cách nào phục vụ con số này. Thiết kế phải đổi. Lần lượt từng cải tiến:

| Cải tiến | Kích thước mỗi lần | Băng thông ở 33.333 req/s |
|---|---|---|
| JSON đầy đủ | 2,5 MB | 667 Gbit/s |
| Nén gzip (giả định giảm ~8 lần) | ~312 KB | ~83 Gbit/s, vẫn quá lớn |
| **Tách tĩnh và động**: bố cục ghế (mã, khu, tọa độ) không đổi, tải **một lần** qua CDN và cache ở trình duyệt; API chỉ trả **trạng thái**, 2 bit mỗi ghế (trống, đang giữ, đã bán) | 50.000 × 2 / 8 = **12,5 KB** | **3,3 Gbit/s** |
| Chỉ 1 bit mỗi ghế (trống hay không) | 6,25 KB | 1,67 Gbit/s |

Từ 667 xuống 3,3 Gbit/s: **giảm 200 lần**, chỉ bằng thay đổi định dạng dữ liệu. Cộng thêm:

- **Micro-cache**: trạng thái sơ đồ được tính lại **mỗi giây một lần** cho mỗi sự kiện và đặt sau CDN với TTL 1 giây. App chỉ phải dựng phản hồi 1 lần/giây thay vì 33.333 lần/giây; CDN gánh băng thông. Khách thấy dữ liệu cũ tối đa 1 giây, và lệnh giữ ghế vẫn kiểm tra lại ở phía ghi ([G9.05](05-pattern-phan-tan.md), CQRS).
- **Phòng chờ** (mục 4.10) giảm số người xem sơ đồ cùng lúc.

Đây là bài học lớn nhất của mục 4: **ước lượng băng thông thường làm lộ thiết kế sai sớm nhất**.

### 4.7. Bộ nhớ Redis

```
hold đang mở:       25.000 × ~200 byte    = 5 MB
khóa rate limit:    500.000 khách × ~100 byte = 50 MB
hàng đợi phòng chờ: 500.000 × ~100 byte   = 50 MB
bitmap trạng thái ghế: 12,5 KB mỗi sự kiện
tổng                                      ≈ 105 MB
```

Bộ nhớ không phải vấn đề. Nhưng **số lệnh** thì cần để ý:

```
mỗi request: 1 lệnh rate limit + 1 lệnh đọc trạng thái ≈ 2 lệnh
41.667 req/s × 2 ≈ 83.000 lệnh/s
```

Sát mức tham khảo ~100.000 lệnh/s của một node (bảng 2.4). Kết luận: cần đo kỹ; các hướng giảm tải là gộp lệnh bằng Lua script hoặc pipelining, micro-cache sơ đồ ghế trong RAM của app (1 giây), tách Redis cho rate limit và Redis cho dữ liệu.

### 4.8. Số instance app

```
41.667 req/s / 2.000 req/s mỗi instance ≈ 21 instance
chạy ở 70% công suất để có dư địa: 21 / 0,7 ≈ 30 instance
```

Với micro-cache và phòng chờ, con số thật sẽ thấp hơn nhiều. Nhưng 30 là trần để chuẩn bị autoscaling, và là con số để thiết kế load test.

### 4.9. Database: kết nối và giao dịch

Giả sử phòng chờ cho vào **1.000 người/giây** (mục 4.10), mỗi người thử giữ ghế trung bình 2 lần:

```
giao dịch giữ ghế: 1.000 × 2 = 2.000 giao dịch/s
định luật Little: kết nối cần = 2.000 × 0,005 s = 10 kết nối đồng thời
```

Chỉ **10** kết nối đang làm việc. Nhưng nếu 30 instance mỗi cái mở pool 10 kết nối (mặc định của HikariCP):

```
30 instance × 10 kết nối = 300 kết nối  >  max_connections mặc định 100 của PostgreSQL
```

Kết luận: autoscale app lên 30 instance sẽ **làm hỏng database** vì cạn kết nối, dù chỉ cần 10. Cần pool nhỏ hơn mỗi instance (ví dụ 3) hoặc đặt một connection pooler (PgBouncer) ở giữa. Đây là loại vấn đề chỉ lộ ra khi bạn chịu nhân các con số với nhau.

### 4.10. Thanh toán và phòng chờ

**Thanh toán.** 25.000 booking, giả sử dồn trong khoảng 5 phút đầu sau khi giữ ghế:

```
25.000 / 300 giây ≈ 83 giao dịch/s
```

Nếu hợp đồng với cổng thanh toán cho phép 100 giao dịch/s, ta dùng tới 83% hạn mức. Kết luận: cần hàng đợi kiểu leaky bucket phía gọi ra ([G9.04](04-rate-limiting-resilience.md)) để không vượt 100, và nói chuyện với cổng thanh toán trước đêm mở bán.

**Phòng chờ.** Hệ thống chịu được 2.000 giao dịch giữ ghế mỗi giây, mỗi người thử khoảng 2 lần:

```
tốc độ cho vào = 2.000 / 2 = 1.000 người/giây
thời gian cho hết 500.000 người vào = 500.000 / 1.000 = 500 giây ≈ 8,3 phút
```

Nhưng vé hết trước đó rất lâu: chỉ có 25.000 lượt giữ thành công. Giả sử một nửa số người được cho vào giữ được ghế, thì sau khoảng 50.000 người (50 giây) là hết ghế. Kết luận cho thiết kế phòng chờ:

- Báo **sớm và trung thực** khi hết ghế, để 450.000 người phía sau không chờ vô ích 8 phút.
- Nhưng đừng đóng hẳn: khoảng 10 phút sau, các hold không thanh toán sẽ hết hạn và ghế quay lại. Phòng chờ nên chuyển sang chế độ "chờ ghế trả lại" (gần với waitlist của TicketHub M0).

### 4.11. Tổng kết: con số nói gì

| Con số | Kết luận thiết kế |
|---|---|
| ~42.000 req/s đỉnh, hệ số 900 | Cần phòng chờ, autoscaling chuẩn bị trước, không dựa vào "trung bình × 3" |
| 95% lệnh giữ ghế thất bại | Đường thất bại phải rẻ: lọc bằng Redis trước DB |
| 75 GB sau 5 năm | Không cần sharding vì dung lượng |
| 5 GB log trong 10 phút | Giảm log, lấy mẫu |
| 667 Gbit/s với JSON đầy đủ | **Đổi thiết kế**: tách tĩnh/động, bitmap, CDN, micro-cache |
| 83.000 lệnh Redis/s | Sát giới hạn một node: gộp lệnh, tách Redis |
| 300 kết nối DB > 100 | Pool nhỏ hoặc PgBouncer |
| 83 giao dịch thanh toán/s | Hàng đợi giới hạn tốc độ, báo trước cho cổng |

> ✅ **Tự kiểm tra 4:** nếu ban tổ chức đổi sang một sân lớn hơn, 80.000 ghế, và số người chờ tăng lên 800.000, những con số nào ở bảng 4.11 thay đổi, theo tỉ lệ nào?
> <details><summary>Đáp án</summary>QPS đỉnh tăng theo số người: 800.000 × 5 / 60 ≈ 66.667 req/s (× 1,6). Bitmap trạng thái: 80.000 × 2 / 8 = 20 KB; băng thông đọc = (800.000 × 4 / 60) × 20 KB ≈ 53.333 × 20.000 byte ≈ 1,07 GB/s ≈ 8,5 Gbit/s (× 2,56, vì cả số người lẫn kích thước đều tăng 1,6 lần). Tỉ lệ thành công: 40.000 lượt giữ / 800.000 = vẫn 5%. Lưu trữ năm gần như không đổi (phụ thuộc tổng số vé cả năm). Tốc độ phòng chờ không đổi (phụ thuộc năng lực DB), nhưng thời gian cho hết người vào tăng lên 800 giây.</details>

---

## 5. Khung trả lời phỏng vấn 45 phút

| Bước | Thời gian | Làm gì | Người phỏng vấn muốn thấy |
|---|---|---|---|
| 1. **Làm rõ yêu cầu** | 5–8 phút | 3–5 chức năng chính; phi chức năng (quy mô, độ trễ, nhất quán, sẵn sàng); cái gì **ngoài phạm vi** | Bạn không lao vào vẽ khi chưa hiểu đề |
| 2. **Ước lượng** | 3–5 phút | QPS đọc/ghi, đỉnh, dung lượng, băng thông | Giả định rõ, đơn vị đúng, có kết luận |
| 3. **API và mô hình dữ liệu** | 5 phút | Endpoint chính; bảng/thực thể chính, khóa | Bạn nghĩ từ phía người dùng và dữ liệu |
| 4. **Thiết kế tổng thể** | 10 phút | Sơ đồ khối; đi qua 1–2 luồng chính từ đầu đến cuối | Mỗi khối có lý do tồn tại |
| 5. **Đào sâu** | 10–15 phút | 1–2 phần khó nhất (với bán vé: **chống bán trùng** và **đỉnh tải**) | Hiểu sâu, so sánh phương án, nói được trade-off |
| 6. **Tổng kết** | 3–5 phút | Nút thắt, điểm yếu, giám sát, hướng mở rộng | Bạn tự thấy hạn chế của thiết kế mình |

Nguyên tắc nói:

- **Hỏi trước khi vẽ.** Vẽ ngay 8 microservice và Kafka khi chưa biết có bao nhiêu người dùng là dấu hiệu xấu.
- **Nói thành tiếng các đánh đổi**: "Tôi chọn X vì..., cái giá là..., nếu yêu cầu đổi thành Y thì tôi chuyển sang Z."
- **Bắt đầu đơn giản**, rồi mở rộng **theo con số** đã ước lượng, không theo cảm giác.
- **Dẫn dắt nhưng lắng nghe.** Người phỏng vấn gợi ý "nếu hai người cùng bấm thì sao?" nghĩa là họ muốn bạn đào sâu chỗ đó.

---

## 6. Bài mẫu: "Thiết kế hệ thống bán vé sự kiện"

Phần này viết như một buổi phỏng vấn thật. **PV** là người phỏng vấn, **Bạn** là người trả lời. Đọc một lần, rồi tự làm lại trên giấy không nhìn bài.

### 6.1. Bước 1: làm rõ yêu cầu (khoảng 6 phút)

> **PV:** Hãy thiết kế một hệ thống bán vé sự kiện, kiểu Ticketmaster.
>
> **Bạn:** Cho em hỏi vài câu để giới hạn phạm vi. Chức năng chính em hình dung là: xem sự kiện, xem sơ đồ ghế, chọn và **giữ ghế** trong một thời gian ngắn, thanh toán, nhận vé. Còn phần người tổ chức tạo sự kiện, bán lại vé, gợi ý sự kiện, em để ngoài phạm vi được không?
>
> **PV:** Được.
>
> **Bạn:** Ghế có số cụ thể, hay vé đứng không số?
>
> **PV:** Ghế có số.
>
> **Bạn:** Quy mô thế nào? Sự kiện lớn nhất bao nhiêu ghế, bao nhiêu người tranh mua lúc mở bán?
>
> **PV:** Sân 50.000 ghế, khoảng 500.000 người chờ lúc mở bán.
>
> **Bạn:** Yêu cầu quan trọng nhất em hiểu là **tuyệt đối không bán một ghế cho hai người**. Phần xem sơ đồ ghế thì có thể chậm một chút, ví dụ một giây, có được không?
>
> **PV:** Đúng vậy.
>
> **Bạn:** Khách giữ ghế bao lâu trước khi phải thanh toán? Thanh toán qua cổng bên ngoài phải không?
>
> **PV:** 10 phút. Cổng bên ngoài.
>
> **Bạn:** Một yêu cầu nữa em đề xuất: **công bằng**, người đến trước có cơ hội trước, và hệ thống không sập lúc mở bán. Em tóm lại:

| Loại | Yêu cầu |
|---|---|
| Chức năng | Xem sự kiện; xem sơ đồ ghế; giữ 1–N ghế (tất cả hoặc không), giữ 10 phút; thanh toán; nhận vé |
| Phi chức năng | **Nhất quán mạnh** cho trạng thái ghế (không bán trùng); sơ đồ ghế cho phép cũ ~1 giây; chịu được 500.000 người lúc mở bán; công bằng; p99 giữ ghế < 500 ms |
| Ngoài phạm vi | Tạo sự kiện, bán lại, gợi ý, chống bot nâng cao |

### 6.2. Bước 2: ước lượng (khoảng 4 phút)

> **Bạn:** Em ước nhanh. 500.000 người, phút đầu mỗi người khoảng 5 request, tức 2,5 triệu request trong 60 giây, khoảng **42.000 request/giây**, trong đó khoảng 33.000 là đọc sơ đồ ghế, 8.000 là giữ ghế. Nhưng chỉ có 25.000 lượt giữ thành công, nên **95% lệnh giữ ghế sẽ thất bại**: đường thất bại phải rẻ.
>
> Lưu trữ nhỏ: 50.000 ghế là 5 MB; cả năm vài chục GB, một database quan hệ đủ.
>
> Băng thông: nếu trả nguyên JSON sơ đồ 2,5 MB thì cần hơn 600 Gbit/s, không được. Em sẽ tách bố cục tĩnh qua CDN, và chỉ trả trạng thái dạng bitmap 2 bit mỗi ghế, khoảng 12,5 KB, còn khoảng 3 Gbit/s, và có thể cache 1 giây.
>
> Kết luận: nút thắt là **tranh chấp ghi trên ghế nóng** và **đỉnh đọc**, không phải dung lượng.

(Chi tiết từng phép tính ở mục 4.)

### 6.3. Bước 3: API và mô hình dữ liệu (khoảng 5 phút)

```
GET    /events/{eventId}                     → thông tin sự kiện (cache CDN)
GET    /events/{eventId}/layout              → bố cục ghế tĩnh (CDN, cache lâu)
GET    /events/{eventId}/seat-status         → bitmap trạng thái (cache 1 giây)
POST   /events/{eventId}/holds               → giữ ghế
         body: {"seats": ["A1","A2"]}, header Idempotency-Key
         201 {"holdId": "...", "expiresAt": "..."} | 409 ghế không còn trống
POST   /holds/{holdId}/purchase              → thanh toán và xác nhận
         202 {"status": "PROCESSING"} | 200 {"bookingId": "..."}
DELETE /holds/{holdId}                       → khách tự hủy giữ
POST   /payments/webhook                     → cổng thanh toán báo kết quả (có chữ ký)
POST   /events/{eventId}/queue               → vào phòng chờ, nhận token
GET    /queue/{token}                        → vị trí trong hàng, được vào chưa
```

```sql
CREATE TABLE events   (id TEXT PRIMARY KEY, venue_id TEXT, starts_at TIMESTAMPTZ, ...);
CREATE TABLE seats (
  event_id  TEXT NOT NULL,
  code      TEXT NOT NULL,             -- 'A1'
  zone      TEXT NOT NULL,
  status    TEXT NOT NULL,             -- AVAILABLE | HELD | BOOKED
  hold_id   TEXT,
  PRIMARY KEY (event_id, code)
);
CREATE TABLE holds (
  id          TEXT PRIMARY KEY,
  event_id    TEXT NOT NULL,
  customer_id TEXT NOT NULL,
  status      TEXT NOT NULL,           -- ACTIVE | PAYING | CONFIRMED | EXPIRED
  expires_at  TIMESTAMPTZ NOT NULL
);
CREATE INDEX holds_active_expiry ON holds (expires_at) WHERE status = 'ACTIVE';
CREATE TABLE bookings (id TEXT PRIMARY KEY, hold_id TEXT UNIQUE, customer_id TEXT, total NUMERIC, ...);
CREATE TABLE tickets  (id TEXT PRIMARY KEY, booking_id TEXT, event_id TEXT, seat_code TEXT, ...);
-- cộng outbox, purchase_saga như G9.05
```

> **Bạn:** Em để `hold_id UNIQUE` ở `bookings` để một lượt giữ không thể sinh hai booking, dù request xác nhận bị gửi hai lần. Khóa chính `(event_id, code)` của `seats` là đơn vị khóa tự nhiên khi giữ ghế.

### 6.4. Bước 4: thiết kế tổng thể (khoảng 10 phút)

```
                         ┌─────────────────────────────┐
 [Trình duyệt] ──────────►  CDN: trang tĩnh, bố cục ghế, │
       │                 │  seat-status (TTL 1 giây)    │
       │                 └─────────────────────────────┘
       ▼
 [Phòng chờ] ── cấp token theo tốc độ 1.000 người/giây
       │
       ▼
 [Load balancer] ──► [API, N instance, stateless]
                        │  rate limit (Redis)
                        │
                        ├──► [Redis] bitmap trạng thái ghế: lọc nhanh lệnh chắc chắn thất bại
                        │
                        ├──► [PostgreSQL leader] seats, holds, bookings, outbox ← NGUỒN SỰ THẬT
                        │          └──► [replica] báo cáo, tìm kiếm
                        │
                        ├──► [Payment service] ──► cổng thanh toán (saga, idempotency key,
                        │                            circuit breaker)
                        │
                        └──► outbox ─► [relay] ─► [RabbitMQ] ─► [worker] email, vé PDF,
                                                               cập nhật bitmap Redis
 [Job] hết hạn hold → nhả ghế → cập nhật bitmap → báo phòng chờ có ghế trả lại
```

> **Bạn:** Em đi qua luồng chính. Khách vào phòng chờ, nhận token. Khi tới lượt, khách tải bố cục từ CDN một lần, rồi poll `seat-status` mỗi vài giây, cũng từ CDN. Khách chọn A1, A2 và gửi `POST /holds`. API kiểm tra token phòng chờ, rate limit, rồi nhìn bitmap trong Redis: nếu A1 hoặc A2 đã không trống thì trả 409 ngay, không đụng DB. Nếu có vẻ trống, API chạy giao dịch giữ ghế trên PostgreSQL (em sẽ đào sâu ở bước 5). Thành công thì trả `holdId` và `expiresAt`, ghi outbox `SeatsHeld` để worker cập nhật bitmap.
>
> Khi khách thanh toán, Booking service chạy saga: chuyển hold sang `PAYING` để job hết hạn không nhả, gọi Payment service với idempotency key là `holdId`, thành công thì xác nhận booking và ghi outbox `BookingConfirmed` để gửi vé.

### 6.5. Bước 5, đào sâu 1: chống bán trùng khi giữ nhiều ghế

> **PV:** Hai người cùng bấm giữ A1 và A2 trong cùng một mili giây. Chuyện gì xảy ra?
>
> **Bạn:** Em dùng **câu UPDATE có điều kiện** trong một giao dịch:

```sql
BEGIN;
UPDATE seats
   SET status = 'HELD', hold_id = :holdId
 WHERE event_id = :eventId
   AND code = ANY(:codes)            -- ['A1','A2']
   AND status = 'AVAILABLE';
-- app kiểm tra: số dòng được cập nhật == số ghế yêu cầu (2)?
--   đúng → INSERT INTO holds ...; INSERT INTO outbox ...; COMMIT
--   sai  → ROLLBACK, trả 409 (tất cả hoặc không)
```

> **Bạn:** Đi qua từng bước với hai khách u1 và u2:

| Thời điểm | Giao dịch của u1 | Giao dịch của u2 |
|---|---|---|
| t1 | `UPDATE ... A1, A2 ... status='AVAILABLE'`: khóa dòng A1, A2, cập nhật 2 dòng | |
| t2 | | `UPDATE` cùng điều kiện: gặp khóa trên A1, **chờ** |
| t3 | 2 dòng = 2 ghế → `INSERT holds`, `COMMIT`, nhả khóa | |
| t4 | | PostgreSQL (mức READ COMMITTED) **đánh giá lại** điều kiện trên dòng mới nhất: `status` giờ là `HELD`, không khớp → cập nhật **0 dòng** |
| t5 | | 0 ≠ 2 → `ROLLBACK`, trả 409 |

> **Bạn:** Không có bán trùng, và không cần `SELECT` trước rồi mới `UPDATE` (đọc rồi ghi là check-then-act, sẽ có lỗi). Điểm cần chú ý là **deadlock**: nếu u1 giữ A1, A2 còn u2 giữ A2, A1, và mỗi bên khóa một ghế trước, chúng có thể chờ nhau. Em sắp xếp mã ghế trước khi gửi và, để chắc chắn thứ tự khóa, có thể khóa bằng `SELECT ... ORDER BY code FOR UPDATE` trước khi `UPDATE`. PostgreSQL phát hiện deadlock và hủy một bên, nên kể cả khi lỡ xảy ra thì cũng chỉ là một lệnh 409/thử lại, không phải bán trùng.
>
> **PV:** Còn phương án khác?

| Phương án | Cách | Ưu | Nhược |
|---|---|---|---|
| **UPDATE có điều kiện** (chọn) | Như trên | Một câu lệnh, nguyên khối, ít khóa | Ghế nóng vẫn xếp hàng trên khóa dòng |
| `SELECT ... FOR UPDATE` rồi kiểm tra | Khóa bi quan ([G4.07](../gd4-backend/07-locking-db.md)) | Logic kiểm tra phức tạp viết được trong app | Giữ khóa lâu hơn, thêm vòng mạng |
| Optimistic, cột `version` | `UPDATE ... WHERE version = :v` | Không khóa lâu | Tranh chấp cao thì phần lớn thất bại và thử lại: tệ lúc flash sale |
| Redis Lua làm cổng giữ ghế | Kiểm tra và đặt trạng thái nguyên khối trong Redis | Rất nhanh, gỡ tải khỏi DB | Hai nguồn sự thật, phải đồng bộ; Redis mất dữ liệu khi sập nếu không cấu hình bền vững ([G9.03](03-cap-consistency.md)) |

> **Bạn:** Em giữ PostgreSQL làm nguồn sự thật, Redis chỉ làm **bộ lọc** từ chối nhanh. Nếu Redis nói "trống" mà thật ra đã hết, DB vẫn chặn đúng. Nếu Redis nói "hết" mà thật ra trống (cũ 1 giây), khách bị từ chối oan một lần, chấp nhận được.

### 6.6. Bước 5, đào sâu 2: giữ ghế hết hạn

> **Bạn:** Mỗi hold có `expires_at`. Có hai cơ chế chạy song song:
>
> - **Kiểm tra khi truy cập**: khi xác nhận, so `now` với `expires_at`; hết hạn thì từ chối (một định nghĩa "hết hạn" duy nhất, như M0).
> - **Job quét định kỳ** mỗi vài giây: `SELECT ... FROM holds WHERE status = 'ACTIVE' AND expires_at <= now() LIMIT 500 FOR UPDATE SKIP LOCKED`, nhả ghế, ghi outbox `HoldExpired` để cập nhật bitmap và báo phòng chờ. Index một phần `holds_active_expiry` làm truy vấn này rẻ, giống vai trò của heap trong bản CLI.
>
> Hold đang `PAYING` không bị job nhả, nhưng có hạn chót riêng, để saga treo không giữ ghế mãi. Phương án khác là Redis key có TTL kèm thông báo khi hết hạn; em không chọn làm nguồn sự thật vì thông báo hết hạn của Redis không đảm bảo được giao đúng hẹn và không bền.

### 6.7. Bước 5, đào sâu 3: đỉnh tải

> **Bạn:** Bốn lớp, từ ngoài vào:
>
> 1. **CDN** cho mọi thứ đọc được: trang, bố cục, `seat-status` TTL 1 giây. Phần lớn 33.000 req/s đọc không chạm tới server.
> 2. **Phòng chờ**: cho vào 1.000 người/giây, tính từ năng lực ghi của DB (2.000 giao dịch/s, mỗi người khoảng 2 lần thử). Token có chữ ký để không vượt hàng.
> 3. **Rate limit** theo khách bằng token bucket trên Redis, chặn script săn ghế.
> 4. **Bộ lọc Redis** từ chối nhanh lệnh giữ ghế chắc chắn thất bại; DB chỉ nhận lệnh có cơ hội.
>
> Cộng thêm autoscaling **chuẩn bị trước** (scale lên trước 20:00, không chờ CPU tăng mới scale, vì máy mới khởi động mất vài phút) và connection pooler cho PostgreSQL.

### 6.8. Bước 5, đào sâu 4: thanh toán

> **Bạn:** Thanh toán là saga orchestration: giữ ghế, trừ tiền, xác nhận. Bù: hoàn tiền, nhả ghế. Idempotency key là `holdId` cho mọi lần gọi cổng. Timeout thì hỏi lại trạng thái, không tự coi là thất bại. Webhook của cổng được xác thực chữ ký và xử lý idempotent. Circuit breaker và bulkhead quanh cổng để cổng chậm không kéo sập API. Gửi vé qua outbox. (Chi tiết ở [G9.04](04-rate-limiting-resilience.md) và [G9.05](05-pattern-phan-tan.md).)

### 6.9. Bước 6: tổng kết (khoảng 4 phút)

> **Bạn:** Điểm yếu và rủi ro:
>
> - **PostgreSQL leader là điểm nghẽn ghi duy nhất.** Ở quy mô này nó đủ; nếu cần hơn, có thể shard theo `event_id` (các sự kiện độc lập nhau, không có giao dịch xuyên sự kiện), nhưng một sự kiện cực nóng vẫn nằm trên một shard.
> - **Leader sập giữa lúc mở bán**: failover sang replica mất vài chục giây; phòng chờ tạm dừng cho vào. Replica bất đồng bộ có thể mất vài giao dịch cuối, nên các lệnh giữ ghế vừa trả thành công có thể biến mất; cân nhắc replica đồng bộ cho sự kiện lớn ([G9.02](02-replication-sharding.md)).
> - **Công bằng**: phòng chờ theo thứ tự đến, nhưng bot vẫn có thể chiếm chỗ; cần chống bot (ngoài phạm vi).
>
> Giám sát: tỉ lệ giữ ghế thành công/thất bại, p99 giữ ghế, độ dài phòng chờ, số kết nối DB, trạng thái circuit breaker của cổng, độ trễ outbox. Và em sẽ load test với 42.000 req/s theo đúng kịch bản trước ngày mở bán.

### 6.10. Người phỏng vấn chấm gì?

| Tiêu chí | Tín hiệu tốt | Tín hiệu xấu |
|---|---|---|
| Làm rõ yêu cầu | Hỏi quy mô, nhất quán, phạm vi; tóm tắt lại | Vẽ ngay |
| Ước lượng | Giả định rõ, có kết luận (95% thất bại, băng thông) | Tính rồi bỏ đó, hoặc không tính |
| Thiết kế | Mỗi khối có lý do, đi qua luồng cụ thể | Liệt kê công nghệ |
| Đào sâu | Câu SQL cụ thể, đi qua hai giao dịch đồng thời, so phương án | "Dùng lock là được" |
| Trade-off | Tự nói điểm yếu của thiết kế mình | Bảo vệ thiết kế như hoàn hảo |
| Giao tiếp | Dẫn dắt, lắng nghe gợi ý | Im lặng vẽ, hoặc nói liên tục không dừng |

---

## 7. Năm đề luyện tập

Mỗi đề: tự làm 45 phút trên giấy theo khung mục 5, **rồi** mở dàn ý mẫu để tự chấm. Dàn ý chỉ là một đáp án hợp lý, không phải đáp án duy nhất. Mọi con số trong dàn ý đã được kiểm tra lại.

### Đề 1: URL shortener (rút gọn link)

Yêu cầu gợi ý: tạo link ngắn từ link dài, chuyển hướng khi truy cập; 100 triệu link mới mỗi tháng; tỉ lệ đọc:ghi 100:1; lưu 5 năm.

<details>
<summary>Dàn ý mẫu</summary>

**Ước lượng:**

```
ghi: 10⁸ / (30 × 86.400 s) ≈ 39 req/s (đỉnh × 3 ≈ 120)
đọc: × 100 ≈ 3.900 req/s
số link sau 5 năm: 10⁸ × 12 × 5 = 6 × 10⁹
lưu trữ: 6 × 10⁹ × 500 byte = 3 TB
độ dài mã: 62⁶ ≈ 5,7 × 10¹⁰ (gấp ~9,5 lần 6 × 10⁹, hơi sát), 62⁷ ≈ 3,5 × 10¹² (dư dả) → chọn 7 ký tự
```

**API:** `POST /urls {longUrl}` → `{shortCode}`; `GET /{shortCode}` → 301/302.

**Sinh mã** (phần đào sâu chính):

| Cách | Ưu | Nhược |
|---|---|---|
| Bộ đếm tăng dần + mã hóa base62 | Không va chạm | Đoán được link kế tiếp; bộ đếm là điểm tập trung (cấp phát theo khoảng cho mỗi server) |
| Băm link dài, lấy 7 ký tự đầu | Cùng link cho cùng mã | Va chạm: phải kiểm tra và thử lại |
| Ngẫu nhiên 7 ký tự | Đơn giản, khó đoán | Va chạm hiếm nhưng có: ràng buộc UNIQUE và thử lại |

**301 hay 302:** 301 (chuyển vĩnh viễn) được trình duyệt cache, giảm tải nhưng mất số liệu thống kê lượt click; 302 thì mọi click đi qua server.

**Kết luận từ số:** đọc ≫ ghi nên cache (Redis) cho link nóng, ví dụ 20% link của tháng gần nhất: 2 × 10⁷ × 500 byte = 10 GB, vừa một Redis. 3 TB thì cần tính tới phân vùng hoặc kho key-value (đây là chỗ sharding có lý do thật, khác với TicketHub).

</details>

### Đề 2: Rate limiter phân tán

Yêu cầu gợi ý: giới hạn request cho một API có 20 instance, 10 triệu người dùng, hạn mức khác nhau theo endpoint.

<details>
<summary>Dàn ý mẫu</summary>

- **Làm rõ:** giới hạn theo user hay IP; cứng hay mềm; Redis lỗi thì mở hay đóng; một region hay nhiều.
- **Ước lượng:** 10⁷ khóa × ~100 byte = 1 GB nếu tất cả cùng hoạt động, vừa một Redis. Số lệnh Redis = QPS của API (mỗi request một lệnh Lua).
- **Thuật toán:** token bucket (cho bùng nổ ngắn) hoặc sliding window counter (rẻ, mượt). So sánh 5 thuật toán như [G9.04](04-rate-limiting-resilience.md).
- **Đào sâu:** Lua script nguyên khối; TTL tự dọn; đồng hồ lấy ở đâu; middleware đặt ở gateway hay app; trả 429 + `Retry-After`.
- **Mở rộng:** Redis Cluster phân khóa theo user; nhiều region thì chia hạn mức cho từng region thay vì đồng bộ toàn cầu; bộ đếm cục bộ dự phòng khi Redis lỗi.

</details>

### Đề 3: Ứng dụng chat (1–1 và nhóm)

Yêu cầu gợi ý: 50 triệu người dùng hoạt động mỗi ngày, mỗi người 40 tin nhắn/ngày, nhóm tối đa 100 người, hiện trạng thái online.

<details>
<summary>Dàn ý mẫu</summary>

**Ước lượng:**

```
tin nhắn: 5 × 10⁷ × 40 = 2 × 10⁹ /ngày → 2 × 10⁹ / 86.400 ≈ 23.000 tin/s (đỉnh × 3 ≈ 69.000)
lưu trữ: 2 × 10⁹ × 100 byte = 200 GB/ngày ≈ 73 TB/năm
kết nối đồng thời: giả định 20% online lúc cao điểm = 10⁷ WebSocket;
  giả định một server giữ 10⁵ kết nối → khoảng 100 server kết nối
```

- **Kết nối:** WebSocket giữ kết nối lâu ([G0.16](../gd0-nen-tang/16-mang-may-tinh.md)); server kết nối là stateful, cần bảng "user nào đang ở server nào" (Redis).
- **Gửi tin:** người gửi → server kết nối → lưu tin → tìm server của người nhận → đẩy. Người nhận offline thì lưu và gửi push notification.
- **Thứ tự:** thứ tự trong một cuộc hội thoại (không cần toàn cục): ID tăng dần theo cuộc hội thoại.
- **Lưu trữ:** 73 TB/năm, ghi nhiều, đọc theo cuộc hội thoại và thời gian: kho wide-column (kiểu Cassandra) phân vùng theo `conversation_id` hợp hơn một PostgreSQL ([G4.09](../gd4-backend/09-nosql.md)).
- **Nhóm:** fan-out tới tối đa 100 người: gửi lần lượt từ server.
- **Đào sâu hay gặp:** giao tin đúng một lần (ID tin nhắn do client sinh để chống trùng khi gửi lại), trạng thái đã đọc, đồng bộ nhiều thiết bị.

</details>

### Đề 4: News feed

Yêu cầu gợi ý: 100 triệu người dùng hoạt động mỗi ngày; mỗi người đăng trung bình 0,1 bài/ngày, xem feed 10 lần/ngày; trung bình 200 người theo dõi, có tài khoản nổi tiếng 10 triệu người theo dõi.

<details>
<summary>Dàn ý mẫu</summary>

**Ước lượng:**

```
bài mới: 10⁸ × 0,1 = 10⁷ /ngày → ~116 bài/s
đọc feed: 10⁸ × 10 = 10⁹ /ngày → ~11.600 lần/s
fan-out khi ghi: 10⁷ bài × 200 người theo dõi = 2 × 10⁹ lần chèn/ngày → ~23.000 lần chèn/s
một bài của tài khoản 10 triệu người theo dõi = 10⁷ lần chèn:
  nếu dùng hết năng lực 23.000 lần/s cho riêng bài này: 10⁷ / 23.000 ≈ 432 giây ≈ 7 phút
```

- **Hai chiến lược:** *fan-out khi ghi* (push: chèn bài vào feed đã tính sẵn của từng người theo dõi; đọc nhanh, ghi tốn) và *fan-out khi đọc* (pull: lúc xem feed mới gom bài từ những người mình theo dõi; ghi rẻ, đọc chậm).
- **Kết luận từ số:** fan-out khi ghi ổn cho tài khoản thường, nhưng tài khoản nổi tiếng mất 7 phút mới tới hết người theo dõi. **Lai**: push cho tài khoản thường, pull cho tài khoản nổi tiếng, trộn lúc đọc.
- **Lưu feed tính sẵn:** Redis list chỉ giữ vài trăm ID bài gần nhất mỗi người; nội dung bài lấy từ kho bài (cache).
- **Xếp hạng:** bắt đầu theo thời gian; xếp hạng bằng mô hình là phần mở rộng.

</details>

### Đề 5: Notification service

Yêu cầu gợi ý: gửi thông báo qua email, push, SMS; 10 triệu người dùng, trung bình 5 thông báo/người/ngày; có đợt gửi lớn (báo mở bán Rock Night cho 2 triệu người đăng ký trong 10 phút).

<details>
<summary>Dàn ý mẫu</summary>

**Ước lượng:**

```
bình thường: 10⁷ × 5 = 5 × 10⁷ /ngày → ~580 thông báo/s
đợt lớn: 2 × 10⁶ / 600 s ≈ 3.300 thông báo/s, gấp ~6 lần bình thường
```

- **Kiến trúc:** API nhận yêu cầu → kiểm tra tùy chọn của người dùng (tắt kênh nào, giờ yên lặng) → **hàng đợi riêng cho từng kênh** → worker từng kênh → nhà cung cấp (SMTP, dịch vụ push, nhà mạng SMS).
- **Vì sao hàng đợi riêng:** mỗi nhà cung cấp có giới hạn tốc độ khác nhau (leaky bucket phía gọi ra); SMS chậm không được làm nghẽn email (bulkhead, [G9.04](04-rate-limiting-resilience.md)).
- **Ưu tiên:** mã OTP và "vé của bạn" ưu tiên cao hơn tin quảng cáo mở bán: hàng đợi ưu tiên hoặc hàng đợi tách riêng.
- **Chống trùng:** mỗi thông báo có ID; worker dùng inbox ([G9.05](05-pattern-phan-tan.md)); chấp nhận at-least-once cho kênh không hỗ trợ idempotency.
- **Retry:** backoff + jitter, dead letter queue ([G4.11](../gd4-backend/11-message-queue.md)); theo dõi tỉ lệ gửi thành công từng kênh.
- **Đợt gửi lớn:** đưa vào hàng đợi trước giờ G, giới hạn tốc độ để không làm sập chính trang web khi 2 triệu người bấm link cùng lúc (đây là lúc nối với phòng chờ của TicketHub).

</details>

---

## 8. Bài tập ước lượng

Tự làm trên giấy, rồi đối chiếu.

### Bài 1: ngày check-in

Rock Night có 50.000 khách. Cửa mở 90 phút trước giờ diễn, có 40 cổng soát vé, mỗi lần quét QR gọi API `POST /checkins`. Kinh nghiệm: 70% khách đến trong 30 phút cuối. Tính QPS trung bình cả 90 phút, QPS trong 30 phút cuối, và mỗi cổng quét bao lâu một lần.

<details>
<summary>Đáp án Bài 1</summary>

```
trung bình 90 phút: 50.000 / 5.400 s ≈ 9,3 req/s
30 phút cuối: 35.000 / 1.800 s ≈ 19,4 req/s
mỗi cổng: 19,4 / 40 ≈ 0,49 lần/s → khoảng 2 giây một lần quét
```

Kết luận: tải API rất nhỏ, một instance thừa sức. Nút thắt thật là **con người và mạng ở cổng**: 2 giây mỗi khách là sát tốc độ quét thực tế, và nếu Wi-Fi sân vận động chập chờn thì máy quét cần chế độ **offline** (tải trước danh sách vé hợp lệ, đồng bộ sau). Bài học: ước lượng cũng cho bạn biết khi nào **không** cần lo về server.

</details>

### Bài 2: phòng chờ

Có 500.000 người chờ; hệ thống xử lý được 2.000 lượt giữ ghế/giây; mỗi người trung bình thử 2 lần. (a) Cho vào với tốc độ nào? (b) Người cuối hàng chờ bao lâu? (c) Nếu muốn dư địa 20% thì sao?

<details>
<summary>Đáp án Bài 2</summary>

(a) 2.000 / 2 = **1.000 người/giây**.
(b) 500.000 / 1.000 = 500 giây ≈ **8,3 phút**. Nhưng vé (25.000 lượt giữ) hết sau khoảng 50.000 người đầu (nếu một nửa giữ thành công), nên phòng chờ phải báo hết vé sớm.
(c) Chạy ở 80% công suất: 800 người/giây, người cuối chờ 500.000 / 800 = 625 giây ≈ 10,4 phút.

</details>

### Bài 3: lưu vé PDF

Mỗi năm 10 triệu vé, mỗi vé PDF có QR khoảng 100 KB. Lưu PDF trong PostgreSQL (cột `bytea`) có hợp lý không?

<details>
<summary>Đáp án Bài 3</summary>

10⁷ × 10⁵ byte = 10¹² byte = **1 TB/năm**. So với 7,5 GB dữ liệu nghiệp vụ mỗi năm (mục 4.5), PDF lớn gấp hơn 100 lần. Nhét vào PostgreSQL làm backup, replication, restore chậm đi hơn 100 lần vì một thứ có thể sinh lại được. Phương án: lưu trên object storage (đường dẫn trong DB), hoặc **không lưu**, sinh PDF khi khách tải (từ dữ liệu vé, có cache ngắn).

</details>

### Bài 4: tìm lỗi trong ước lượng của đồng nghiệp

Đồng nghiệp viết: "Sơ đồ ghế 12,5 KB, 33.333 req/s, vậy băng thông là 12,5 × 33.333 ≈ 416.000 KB/s ≈ 416 MB/s. Card mạng 1 Gbit/s là đủ vì 416 MB < 1 GB." Sai ở đâu?

<details>
<summary>Đáp án Bài 4</summary>

Nhầm **byte và bit**. 416 MB/s × 8 = **3,3 Gbit/s**, gấp hơn 3 lần card 1 Gbit/s. Card mạng tính bằng bit/giây, dung lượng tính bằng byte. Cũng nên hỏi thêm: 33.333 req/s đó có đi qua server không, hay CDN gánh (mục 4.6)?

</details>

### Bài 5: URL shortener với số khác

Làm lại Đề 1 với 500 triệu link mới/tháng, đọc:ghi 10:1, lưu 10 năm, 400 byte mỗi link. Bao nhiêu ký tự base62 là đủ?

<details>
<summary>Đáp án Bài 5</summary>

```
ghi: 5 × 10⁸ / 2.592.000 s ≈ 193 req/s
đọc: × 10 ≈ 1.930 req/s
số link: 5 × 10⁸ × 12 × 10 = 6 × 10¹⁰
lưu trữ: 6 × 10¹⁰ × 400 byte = 2,4 × 10¹³ byte = 24 TB
62⁶ ≈ 5,7 × 10¹⁰ < 6 × 10¹⁰ → KHÔNG đủ; 62⁷ ≈ 3,5 × 10¹² → đủ (dư ~59 lần)
```

Chọn 7 ký tự. Lưu ý tỉ lệ đọc:ghi chỉ 10:1 nên cache bớt quan trọng hơn Đề 1; 24 TB thì chắc chắn phải phân vùng.

</details>

---

## 9. Áp dụng vào TicketHub (M8)

Đầu ra của GĐ9 trong roadmap là **design doc "Scaling TicketHub cho flash sale", kèm kết quả load test** ([SWE Roadmap](../../SWE-Roadmap.md)). Bài này cho bạn khung để viết nó.

### 9.1. Quyết định 1: tách file ước lượng riêng

Viết `docs/design/capacity-estimation.md` (tạo ở M8) gồm: bảng giả định (mục 4.1, có cột "nguồn"), các phép tính (mục 4.2–4.10), bảng kết luận (mục 4.11). Mỗi giả định đánh dấu **đo rồi** hay **đoán**. Đây là tài liệu sống: cập nhật sau mỗi lần load test.

### 9.2. Quyết định 2: load test kiểm chứng từng giả định

| Giả định | Cách kiểm chứng ở M8 |
|---|---|
| G3: 5 request/người phút đầu | Log thật của đợt mở bán nhỏ trước đó |
| G7: 2.000 req/s mỗi instance | Load test một instance tới khi p99 vượt SLO |
| G8: 5 ms mỗi giao dịch giữ ghế | Đo trong load test, xem `pg_stat_statements` |
| 95% lệnh giữ ghế thất bại | Kịch bản k6 có 500.000 người ảo nhắm 50.000 ghế (thu nhỏ theo tỉ lệ nếu cần) |
| Băng thông `seat-status` | Đo kích thước phản hồi thật sau nén |

**Chênh lệch giữa ước lượng và đo** là phần đáng viết nhất trong báo cáo: "ước 2.000 req/s, đo được 1.200, nguyên nhân là serialize JSON chiếm 40% CPU" dạy bạn và người đọc nhiều hơn mọi con số đúng.

### 9.3. Quyết định 3: design doc theo khung 6 bước

Cấu trúc gợi ý cho design doc ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)): bối cảnh và mục tiêu (yêu cầu ở mục 6.1) → ước lượng (link file 9.1) → thiết kế (sơ đồ 6.4) → các quyết định chính, mỗi cái một ADR (phòng chờ, bộ lọc Redis, tách tĩnh/động, saga thanh toán) → rủi ro (6.9) → kế hoạch load test và kết quả.

### 9.4. Quyết định 4: luyện đề có kế hoạch

Một đề mỗi tuần trong 5 tuần (mục 7), 45 phút, tự bấm giờ, chụp lại giấy. Tuần thứ 6 làm lại đề bán vé **không nhìn bài**, so với bản tuần đầu. Mạnh nhất: trong phỏng vấn, kể TicketHub bằng số đo thật ("tôi đã đo p99, đã thấy bán trùng trong test 100 luồng ở M4, đã sửa bằng UPDATE có điều kiện, đã viết ADR so sánh với optimistic lock") có sức nặng hơn nhiều so với lý thuyết suông.

---

## 10. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Vẽ ngay không hỏi yêu cầu | Thiết kế cho bài toán không ai đặt ra | Làm rõ chức năng, phi chức năng, phạm vi |
| Không viết giả định | Không ai kiểm tra hay sửa được | Bảng giả định có nguồn |
| Dùng "trung bình × 3" cho flash sale | Ước thấp hàng trăm lần (mục 4.3) | Tính từ kịch bản đỉnh |
| Nhầm byte và bit | Sai 8 lần ở băng thông (Bài 4) | Viết đơn vị cạnh mọi số |
| Tính toán quá chi tiết | Tốn thời gian, độ chính xác giả | Cỡ ×10 là đủ |
| Tính xong không kết luận | Con số vô dụng | Mỗi con số dẫn tới một quyết định |
| Chỉ ước QPS, quên băng thông | Bỏ sót thiết kế sai lớn nhất (667 Gbit/s) | Luôn nhân QPS với kích thước phản hồi |
| Quên nhân số instance với pool kết nối | Cạn `max_connections` khi autoscale | Tính tổng kết nối, dùng pooler |
| Liệt kê công nghệ không giải thích | Người nghe không biết vì sao có Kafka | Mỗi khối có lý do và trade-off |
| Thiết kế cho quy mô Google từ đầu | Phức tạp không cần thiết | Đơn giản, mở rộng theo con số |
| Bỏ qua phần khó nhất (đồng thời, nhất quán) | Đó là phần người phỏng vấn muốn nghe | Dành 10–15 phút đào sâu đúng chỗ |

---

## 11. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Ước lượng số request/giây cho một dịch vụ có 10 triệu người dùng hoạt động mỗi ngày. Bạn làm thế nào?</summary>

Viết giả định trước: mỗi người bao nhiêu request/ngày (ví dụ 30), phân bố trong ngày thế nào. 10⁷ × 30 = 3 × 10⁸ request/ngày, chia 10⁵ giây ≈ 3.000 req/s trung bình (chính xác: 3 × 10⁸ / 86.400 ≈ 3.472). Đỉnh: hệ số 2–3 cho dịch vụ thông thường, khoảng 7.000–10.000 req/s; nếu có sự kiện đột biến thì tính riêng từ kịch bản. Tách đọc/ghi vì chúng dẫn tới quyết định khác nhau. Kết thúc bằng kết luận: bao nhiêu instance, cache có cần không.

</details>

<details>
<summary><b>Q2.</b> Trong bài bán vé, vì sao bạn không shard database ngay từ đầu?</summary>

Vì con số không đòi hỏi: dữ liệu 5 năm khoảng 75 GB, một máy chứa thoải mái; tải ghi sau phòng chờ khoảng 2.000 giao dịch/s, trong tầm một PostgreSQL tốt. Shard thêm độ phức tạp (định tuyến, giao dịch xuyên shard, rebalancing). Nếu cần sau này, khóa shard tự nhiên là `event_id` vì các sự kiện độc lập, nhưng một sự kiện cực nóng vẫn nằm trên một shard, nên shard không giải quyết được tranh chấp ghế nóng; phòng chờ và bộ lọc mới giải quyết.

</details>

<details>
<summary><b>Q3.</b> Hai người cùng giữ một ghế cùng lúc. Bạn đảm bảo không bán trùng thế nào?</summary>

Nguồn sự thật duy nhất là database, dùng `UPDATE seats SET status='HELD' ... WHERE ... AND status='AVAILABLE'` trong giao dịch, kiểm tra số dòng cập nhật bằng số ghế yêu cầu (tất cả hoặc không). Dòng bị khóa khi cập nhật; giao dịch thứ hai chờ, rồi đánh giá lại điều kiện trên dữ liệu mới nhất và cập nhật 0 dòng. Sắp xếp mã ghế để giảm deadlock. So sánh với `SELECT FOR UPDATE`, optimistic version (tệ khi tranh chấp cao), Redis Lua (nhanh nhưng hai nguồn sự thật). Redis có thể làm bộ lọc từ chối nhanh nhưng không làm trọng tài cuối cùng.

</details>

<details>
<summary><b>Q4.</b> Bạn làm gì trong 5 phút đầu khi nhận một đề system design hoàn toàn lạ?</summary>

Không vẽ. Hỏi: ai dùng, làm được gì (3–5 chức năng), quy mô (người dùng, dữ liệu, đỉnh), yêu cầu nhất quán và độ trễ, cái gì ngoài phạm vi. Tóm tắt lại thành bảng chức năng / phi chức năng / ngoài phạm vi và xin xác nhận. Sau đó mới ước lượng. Năm phút này quyết định 40 phút còn lại có đi đúng hướng không.

</details>

---

## 12. Ôn tập

### 12.1. Tóm tắt

- Ước lượng để biết **độ lớn** (đúng trong ×10) và **ra quyết định**, không để có số chính xác.
- Thuộc: 1 ngày ≈ 10⁵ giây; 1 triệu/ngày ≈ 12/s; 2¹⁰ ≈ 10³; byte × 8 = bit; RAM ≫ SSD ≫ mạng xa.
- Phương pháp: giả định → QPS trung bình → đỉnh → lưu trữ → băng thông → **kết luận**. Flash sale thì tính đỉnh trực tiếp từ kịch bản.
- Rock Night: ~42.000 req/s, 95% lệnh giữ ghế thất bại, 75 GB/5 năm (không cần shard), 667 Gbit/s nếu gửi JSON đầy đủ (phải đổi thiết kế), 300 kết nối DB khi autoscale (cần pooler).
- Khung phỏng vấn 6 bước; dành thời gian đào sâu chống bán trùng và đỉnh tải; tự nói điểm yếu.

### 12.2. Flashcard

| Hỏi | Đáp |
|---|---|
| 1 ngày bao nhiêu giây, làm tròn thế nào? | 86.400 ≈ 10⁵ |
| 1 triệu request/ngày ≈ bao nhiêu req/s? | ~12 |
| 1 byte bằng bao nhiêu bit? | 8 |
| Đọc RAM so với round trip trong datacenter? | ~100 ns so với ~0,5 ms, chênh ~5.000 lần |
| Hệ số đỉnh đêm Rock Night so với ngày thường? | ~900 lần |
| Bitmap 2 bit cho 50.000 ghế nặng bao nhiêu? | 12,5 KB |
| Sáu bước phỏng vấn system design? | Yêu cầu → ước lượng → API/dữ liệu → tổng thể → đào sâu → tổng kết |
| Câu SQL chống bán trùng? | UPDATE có điều kiện `status='AVAILABLE'`, kiểm tra số dòng |
| Fan-out khi ghi gặp vấn đề gì? | Tài khoản rất nhiều người theo dõi |
| `max_connections` mặc định của PostgreSQL? | 100 |

### 12.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho người phụ trách sản phẩm (không biết kỹ thuật): **"Vì sao chỉ cần 10 phút làm phép nhân trên giấy mà mình biết thiết kế sơ đồ ghế ban đầu không chạy được trong đêm mở bán?"** Nếu bạn nói được bằng ví dụ chở đồ chuyển nhà và con số 667 Gbit/s so với card mạng 10 Gbit/s, bạn đã hiểu.

### 12.4. Luyện thêm

- Làm lại mục 4 với số liệu của một sự kiện bạn tự nghĩ ra (sân nhỏ 5.000 ghế, 20.000 người chờ). Những kết luận nào ở bảng 4.11 không còn đúng?
- Năm đề ở mục 7, mỗi tuần một đề.
- Kho tài liệu mở "system-design-primer" trên GitHub (repo `donnemartin/system-design-primer`): phần "Appendix" có bảng con số và nhiều đề mẫu.

## Đọc thêm

- Alex Xu, *System Design Interview – An Insider's Guide* (tập 1): chương "Back-of-the-envelope Estimation", "A Framework for System Design Interviews", và các đề URL shortener, rate limiter, chat, news feed, notification system. Tập 2 có thêm nhiều đề.
- Martin Kleppmann, *Designing Data-Intensive Applications*: chương 1 (mô tả tải, mô tả hiệu năng bằng percentile) là nền tảng cho cách nghĩ về con số.
- Jeff Dean, bài nói "Designs, Lessons and Advice from Building Large Distributed Systems" (2009), nguồn gốc của danh sách "Numbers everyone should know".
- donnemartin/system-design-primer trên GitHub.
- Tài liệu PostgreSQL: tham số `max_connections`; tài liệu PgBouncer.
