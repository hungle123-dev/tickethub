# G4.10 — Caching với Redis

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M3, M8) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 1,5–2 giờ (cần Docker cho phần Redis) |
| **Cần biết trước** | [G0.09 Heap](../gd0-nen-tang/09-heap.md) (giữ ghế có TTL, hết hạn khi truy cập) · [G0.07 Hash map](../gd0-nen-tang/07-hash-map-set.md) · [G0.15 Concurrency](../gd0-nen-tang/15-concurrency.md) (check-then-act) · [G4.12 Idempotency](12-idempotency-retry.md) |
| **Dùng cho** | **M3** giữ ghế 10 phút bằng Redis TTL · M3 cache sơ đồ ghế và thông tin sự kiện · **M8** flash sale, chống cache stampede |
| **Roadmap** | GĐ4 — "Caching với Redis: cache-aside, write-through, TTL, cache invalidation, cache stampede" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích cache **hit, miss, hit ratio, TTL, stale, eviction**, và **tính** được hit ratio ảnh hưởng tới độ trễ và tải database bao nhiêu.
2. **Vẽ dòng thời gian** của cache-aside, write-through, write-behind, và chỉ ra chỗ mỗi chiến lược có thể làm dữ liệu cũ hoặc mất.
3. **Phát hiện** các race condition kinh điển khi cập nhật cache (ghi đè sai thứ tự, "stale set"), và chọn cách xóa cache đúng.
4. **Mô phỏng** cache stampede và **cài** cách chống (single-flight), đo được số lần gọi database trước và sau.
5. Giải thích Redis **xóa key hết hạn thế nào** (lazy + active), và so sánh với cách heap của SEAT-03 làm.
6. **Thiết kế** giữ ghế ở M3 bằng `SET key value NX PX`, giữ nhiều ghế all-or-nothing bằng Lua, và chỉ ra vì sao PostgreSQL vẫn là nguồn sự thật.

## Bản đồ bài học

```
 1. Bài toán: 25.000 lượt xem/giây ──► 2. Trực giác: bảng trắng ở quầy lễ tân
                                                 │
 5. Invalidation và race ◄── 4. Ba chiến lược ghi/đọc ◄── 3. Định nghĩa, hit ratio
        │
        ▼
 6. Stampede, avalanche, penetration ──► 7. Bên trong Redis ──► 8. Redis xóa key hết hạn thế nào
                                                                        │
 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Áp dụng: giữ ghế M3 ◄── 9. Luyện tập
       │
       ▼
 13. Ôn tập
```

---

## 1. Bài toán: 50.000 người cùng nhìn một sơ đồ ghế

### 1.1. Tình huống

Ở M3, TicketHub có API thật và PostgreSQL. 20:00 ngày mở bán **Rock Night**, 50.000 người mở trang sơ đồ ghế. Trang tự tải lại mỗi 2 giây để ai cũng thấy ghế nào vừa có người giữ. Tức là:

```
50.000 người ÷ 2 giây = 25.000 request GET /events/evt42/seats mỗi giây
```

Mỗi request, nếu đi thẳng vào database, phải đọc trạng thái 200 ghế (bảng `seats`), cộng các lượt giữ còn hạn, rồi dựng JSON. Giả sử một truy vấn như vậy mất **20 ms** và database chịu được khoảng **2.000 truy vấn kiểu này mỗi giây** (con số giả định để dễ tính, M8 sẽ đo thật bằng load test). 25.000 so với 2.000: database quá tải gấp hơn 12 lần, và kéo theo luôn các request **giữ ghế** và **xác nhận**, vốn mới là thứ ra tiền.

Nhưng để ý: trong 2 giây, sơ đồ ghế của Rock Night **gần như không đổi** với hầu hết người xem. 25.000 request mỗi giây đang hỏi database **cùng một câu hỏi** và nhận **cùng một câu trả lời**.

### 1.2. Cách ngây thơ: một `HashMap` trong ứng dụng

```java
private final Map<EventId, SeatMapView> cache = new HashMap<>();

SeatMapView seatMap(EventId id) {
  return cache.computeIfAbsent(id, db::loadSeatMap);   // tải một lần, dùng mãi
}
```

Ba vấn đề, theo thứ tự nghiêm trọng:

| Vấn đề | Hậu quả |
|---|---|
| **Không bao giờ cập nhật** | 20:00:05 A1 được giữ, nhưng sơ đồ vẫn báo A1 trống tới khi restart server. Khách bấm giữ A1 liên tục, liên tục nhận lỗi |
| **Mỗi instance một bản riêng** | M3 chạy 3 instance sau load balancer. Mỗi bản tải ở thời điểm khác nhau, nên cùng một khách tải lại trang thấy A1 lúc trống lúc giữ |
| **Không giới hạn kích thước** | Mỗi sự kiện từng được xem đều nằm mãi trong bộ nhớ |

Cache thật phải trả lời được ba câu hỏi mà `HashMap` bỏ qua: **dữ liệu được phép cũ bao lâu?**, **ai cập nhật khi dữ liệu gốc đổi?**, **khi đầy thì bỏ gì?**

> 💬 **Nói thật về M0:** CLI của M0 giữ mọi thứ trong bộ nhớ của một process. "Database" chính là các `HashMap` và mảng 2 chiều, đọc mất vài chục nano giây. Không có gì để cache. Bài này dành cho M3 trở đi. Bạn vẫn nên đọc phần 8 và 10 sớm, vì chúng nối trực tiếp với cách bạn làm SEAT-03 bằng heap.

---

## 2. Trực giác: bảng trắng ở quầy lễ tân

Một khách sạn có 200 phòng. Khách liên tục hỏi lễ tân "còn phòng hướng biển không?". Cách ngây thơ: mỗi lần có người hỏi, lễ tân chạy lên từng tầng kiểm tra. Cách khôn hơn: **cứ 5 phút** lễ tân cập nhật một **bảng trắng** ghi số phòng trống, và trả lời khách bằng cách nhìn bảng.

| Bảng trắng | Cache |
|---|---|
| Hệ thống đặt phòng chính | Nguồn sự thật (source of truth): PostgreSQL |
| Bảng trắng | Cache: Redis, hoặc bộ nhớ trong app |
| Nhìn bảng có câu trả lời | **Cache hit** |
| Bảng trống dòng đó, phải đi hỏi hệ thống | **Cache miss** |
| "Cập nhật mỗi 5 phút" | **TTL** (time to live) |
| Bảng ghi "còn 3 phòng" nhưng thật ra còn 2 | Dữ liệu **cũ** (stale) |
| Bảng hết chỗ viết, xóa dòng lâu không ai hỏi | **Eviction** (loại bỏ khi đầy) |

Điểm quan trọng nhất: khi khách **thật sự nhận phòng**, lễ tân **không** dựa vào bảng trắng. Họ kiểm tra hệ thống chính và khóa phòng ở đó. Bảng trắng chỉ để **trả lời câu hỏi xem**, không để **ra quyết định**.

TicketHub cũng vậy: **cache sơ đồ ghế để hiển thị; giữ ghế và xác nhận thì kiểm tra ở nguồn sự thật.** Câu này quan trọng tới mức bạn sẽ gặp lại nó ở mọi phần của bài.

---

## 3. Định nghĩa chính xác và một chút số học

### 3.1. Thuật ngữ

- **Cache:** bản sao của dữ liệu đặt ở nơi đọc nhanh hơn, để khỏi phải tính hoặc tải lại.
- **Hit / miss:** tìm thấy / không tìm thấy trong cache.
- **Hit ratio** `h`: tỉ lệ request được phục vụ từ cache. `h = hit / (hit + miss)`.
- **TTL:** thời gian một mục được phép sống trong cache. Hết TTL thì coi như không còn.
- **Stale (cũ):** mục còn trong cache nhưng không còn khớp với nguồn sự thật.
- **Invalidation:** chủ động xóa hoặc đánh dấu hết hiệu lực một mục khi dữ liệu gốc đổi.
- **Eviction:** cache đầy, phải bỏ bớt mục để lấy chỗ, theo một chính sách như **LRU** (bỏ mục lâu nhất chưa được dùng) hoặc **LFU** (bỏ mục ít được dùng nhất).

### 3.2. Vì sao cache nhanh: thang độ trễ

Bảng "Latency numbers every programmer should know" (Jeff Dean) cho các con số cỡ độ lớn:

| Thao tác | Độ trễ cỡ |
|---|---|
| Đọc RAM | ~100 ns |
| Một vòng mạng trong cùng datacenter | ~500 µs = 0,5 ms |
| Truy vấn database có join, qua mạng | vài ms tới vài chục ms (tùy truy vấn) |

Đọc từ `HashMap` trong cùng process nhanh hơn một vòng mạng **hàng nghìn lần**. Đọc từ Redis vẫn tốn một vòng mạng, nhưng Redis trả lời một `GET` gần như tức thì, nên tổng thường dưới 1 ms, nhanh hơn nhiều so với một truy vấn database phải join và quét.

### 3.3. Hit ratio thay đổi mọi thứ thế nào

Gọi `t_c` là thời gian đọc cache, `t_db` là thời gian đọc database. Request hit tốn `t_c`; request miss tốn `t_c + t_db` (hỏi cache trước, không có mới hỏi DB). Độ trễ trung bình:

```
trung bình = t_c + (1 − h) × t_db
```

Với `t_c = 0,5 ms`, `t_db = 20 ms`, 25.000 request/giây:

| Hit ratio `h` | Độ trễ trung bình | Request xuống DB mỗi giây |
|---|---|---|
| 0% (không cache) | 20 ms (không hỏi cache) | 25.000 |
| 90% | 0,5 + 0,1 × 20 = **2,5 ms** | 2.500 |
| 99% | 0,5 + 0,01 × 20 = **0,7 ms** | 250 |
| 99,9% | 0,5 + 0,001 × 20 = 0,52 ms | 25 |

Đọc bảng theo cột cuối: từ 90% lên 99% nghe như "chỉ thêm 9%", nhưng **tải xuống database giảm 10 lần**. Đó là lý do người ta theo dõi **miss ratio** (`1 − h`) hơn là hit ratio.

> ✅ **Tự kiểm tra 3:** Sơ đồ ghế có TTL 2 giây và có 3 instance, mỗi instance cache riêng trong bộ nhớ. Mỗi giây có bao nhiêu request xuống database **tối thiểu** cho riêng `evt42`?
> <details><summary>Đáp án</summary>Mỗi instance hết hạn và tải lại một lần mỗi 2 giây, tức 3 instance × 0,5 lần/giây = <b>1,5 request/giây</b>, bất kể có 25.000 hay 250.000 người xem. Đó là sức mạnh của cache cho dữ liệu "nhiều người đọc, cùng một câu trả lời". Con số "tối thiểu" này chỉ đúng nếu không có stampede (mục 6): lúc hết hạn mà nhiều request cùng miss thì mỗi instance có thể gửi hàng trăm request cùng lúc.</details>

---

## 4. Ba chiến lược đọc và ghi

### 4.1. Cache-aside (lazy loading): phổ biến nhất

Ứng dụng tự lo mọi thứ: đọc cache, miss thì đọc DB rồi ghi vào cache. Khi **ghi**, ứng dụng cập nhật DB rồi **xóa** mục trong cache.

```java
SeatMapView seatMap(EventId id) {
  String key = "seatmap:" + id.value();
  String cached = redis.get(key);
  if (cached != null) {
    return SeatMapView.fromJson(cached);                    // hit
  }
  SeatMapView view = db.loadSeatMap(id);                     // miss: đọc nguồn sự thật
  redis.set(key, view.toJson(), SetArgs.ex(2));              // ghi vào cache, TTL 2 giây
  return view;
}
```

(`redis.get`, `redis.set`, `SetArgs` là tên minh họa; mỗi thư viện client như Lettuce, Jedis có API riêng.)

Dòng thời gian đọc:

```
t=0      R1: GET seatmap:evt42 → (nil)          miss
t=0      R1: SELECT ... (20 ms)
t=20ms   R1: SET seatmap:evt42 {...} EX 2        cache có dữ liệu, sống tới t≈2,02 s
t=30ms   R2: GET seatmap:evt42 → {...}          hit
...      (mọi request trong 2 giây tiếp theo đều hit)
t=2,02s  key hết hạn → request kế tiếp miss, lặp lại
```

| Ưu | Nhược |
|---|---|
| Chỉ cache thứ thật sự được đọc | Lần đọc đầu (và sau mỗi lần hết hạn) chậm |
| Cache sập thì app vẫn chạy (chậm hơn) | Code cache rải trong app |
| Đơn giản, dễ hiểu | Có cửa sổ dữ liệu cũ (mục 5) |

### 4.2. Write-through

Mọi lần ghi đi qua cache, và cache (hoặc tầng đứng trước nó) ghi **đồng bộ** xuống DB trước khi báo thành công.

```
t=0      App: cập nhật tên sự kiện "Rock Night 2027"
t=0      → ghi DB (15 ms) → ghi cache (0,5 ms) → báo thành công
t=16ms   R: GET event:evt42 → "Rock Night 2027"   luôn mới ngay sau khi ghi
```

| Ưu | Nhược |
|---|---|
| Cache luôn khớp DB ngay sau khi ghi (nếu mọi lần ghi đều đi qua đây) | Mỗi lần ghi chậm thêm |
| Đọc ngay sau ghi không bị cũ | Ghi cả những thứ không ai đọc |
| | Ghi DB thành công mà ghi cache lỗi thì vẫn lệch, cần TTL làm lưới an toàn |

Thường dùng kèm cache-aside cho phần đọc. Trong thực tế, "write-through" của nhiều ứng dụng chỉ là: cập nhật DB, rồi **ghi giá trị mới** vào cache. Mục 5.2 sẽ cho thấy vì sao "ghi giá trị mới" nguy hiểm hơn "xóa".

### 4.3. Write-behind (write-back)

Ghi vào cache, **báo thành công ngay**, rồi một tiến trình nền gom các thay đổi ghi xuống DB sau (theo lô, mỗi vài giây).

```
t=0      App: tăng lượt xem evt42 → INCR views:evt42 (0,5 ms) → thành công
t=0..5s  (thêm 120.000 lần INCR)
t=5s     Nền: đọc views:evt42 = 120.001 → UPDATE events SET views = ... (một câu SQL)
```

| Ưu | Nhược |
|---|---|
| Ghi cực nhanh | **Mất dữ liệu** nếu cache sập trước khi ghi xuống DB |
| Gộp nhiều lần ghi thành một (giảm tải DB) | DB luôn chậm hơn cache một nhịp |

Dùng được cho dữ liệu **chấp nhận mất một ít**: lượt xem, bộ đếm thống kê. **Không bao giờ** dùng cho booking hay tiền: khách đã nhận thông báo "đặt vé thành công" mà Redis sập trước khi ghi DB thì booking biến mất.

### 4.4. Hai biến thể đáng biết tên

- **Read-through:** giống cache-aside, nhưng chính thư viện cache tự gọi hàm tải khi miss; app chỉ nói chuyện với cache. Ví dụ `LoadingCache` của thư viện Caffeine, hay `@Cacheable` của Spring.
- **Refresh-ahead:** làm mới mục **trước khi** nó hết hạn, khi nó còn đang được đọc nhiều. Caffeine có `refreshAfterWrite`. Mục 6 dùng ý này để chống stampede.

> ✅ **Tự kiểm tra 4:** Ghép mỗi dữ liệu TicketHub với chiến lược hợp lý: (a) tên, mô tả, ngày diễn ra sự kiện; (b) sơ đồ ghế để xem; (c) số lượt xem trang sự kiện; (d) booking.
> <details><summary>Đáp án</summary>(a) Cache-aside, TTL vài phút, và xóa cache khi người tổ chức sửa (đọc nhiều, sửa hiếm). (b) Cache-aside với TTL rất ngắn (1–2 giây); chấp nhận cũ chút ít vì chỉ để xem. (c) Write-behind: <code>INCR</code> trong Redis, định kỳ ghi xuống DB; mất vài giây số liệu khi sự cố là chấp nhận được. (d) Không cache để ra quyết định. Booking luôn đọc và ghi ở PostgreSQL; cùng lắm cache trang "vé của tôi" với TTL ngắn và xóa khi có thay đổi.</details>

---

## 5. Invalidation: phần khó nhất

> "There are only two hard things in Computer Science: cache invalidation and naming things." (Phil Karlton)

Khi dữ liệu gốc đổi, cache trở thành cũ. Có bốn cách xử lý:

| Cách | Mô tả | Cái giá |
|---|---|---|
| **TTL** | Tự hết hạn sau X giây | Đơn giản; chấp nhận cũ tối đa X giây |
| **Xóa khi ghi** | Cập nhật DB xong thì `DEL key` | Phải nhớ xóa ở **mọi** chỗ ghi; vẫn có race (5.3) |
| **Phát sự kiện** | Ghi xong phát event, mọi instance xóa bản cục bộ | Cần kênh phát (Redis Pub/Sub, message broker) |
| **Version trong key** | `seatmap:evt42:v17`; đổi version là coi như xóa hết | Phải lưu và tăng version ở đâu đó |

Câu hỏi nền tảng không phải "làm sao cho cache luôn mới" mà là: **dữ liệu này được phép cũ bao lâu?**

| Dữ liệu | Được phép cũ | Vì sao |
|---|---|---|
| Tên, mô tả sự kiện | Vài phút | Hiếm khi đổi, đổi rồi cũ vài phút không ai thiệt |
| Sơ đồ ghế **để xem** | 1–2 giây | Khách thấy A1 trống, bấm giữ, nhận "ghế vừa có người giữ" và sơ đồ tự làm mới. Hơi phiền nhưng không sai |
| Trạng thái ghế **khi giữ/xác nhận** | **0** | Quyết định bán phải dựa trên nguồn sự thật hoặc thao tác nguyên tử |

### 5.1. Vì sao TTL là bắt buộc, kể cả khi đã xóa khi ghi

Xóa khi ghi chỉ đúng nếu **mọi** đường ghi đều nhớ xóa. Một script sửa dữ liệu chạy tay, một migration, một bug quên gọi `DEL`... là đủ để một mục cũ nằm trong cache **mãi mãi**. TTL là **lưới an toàn**: tệ nhất, dữ liệu cũ chỉ sống tới hết TTL.

### 5.2. Xóa hay ghi đè? Hai người ghi cùng lúc

Người tổ chức sửa giá vé hai lần liên tiếp, hai request W1 (giá 500k) và W2 (giá 600k) chạy song song trên hai instance. Code "cập nhật DB rồi **ghi giá trị mới** vào cache":

| Thời điểm | W1 | W2 | DB | Cache |
|---|---|---|---|---|
| t1 | UPDATE giá = 500k | | 500k | (cũ) |
| t2 | | UPDATE giá = 600k | **600k** | (cũ) |
| t3 | | SET cache = 600k | 600k | 600k |
| t4 | SET cache = 500k (W1 bị chậm vì GC) | | 600k | **500k** ✗ |

DB là 600k, cache là 500k, và sẽ sai **tới hết TTL**. Thứ tự ghi DB và thứ tự ghi cache không khớp nhau, vì giữa hai bước có thể có bất kỳ khoảng dừng nào.

Đổi thành "cập nhật DB rồi **xóa** cache": ở t3, t4 cả hai đều `DEL`. Xóa hai lần vẫn là xóa (idempotent, xem [G4.12](12-idempotency-retry.md)), không còn khái niệm "ai ghi sau thắng". Request đọc kế tiếp sẽ miss và tải 600k từ DB.

### 5.3. Xóa vẫn chưa hoàn hảo: "stale set"

Còn một khe hẹp, kể cả khi đã "cập nhật DB rồi xóa cache":

| Thời điểm | Reader R | Writer W | DB | Cache |
|---|---|---|---|---|
| t1 | GET → miss | | 500k | — |
| t2 | SELECT → đọc được **500k** | | 500k | — |
| t3 | (bị chậm) | UPDATE giá = 600k | 600k | — |
| t4 | | DEL cache (không có gì để xóa) | 600k | — |
| t5 | SET cache = **500k** | | 600k | **500k** ✗ |

R mang một giá trị đã cũ từ trước khi W ghi, và đặt nó vào cache **sau** khi W đã xóa. Khe này hẹp (R phải chậm đúng lúc), nhưng với lưu lượng lớn thì sớm muộn sẽ xảy ra.

Cách xử lý, từ đơn giản tới phức tạp:

1. **TTL ngắn** để giới hạn thời gian sai. Với sơ đồ ghế TTL 2 giây, khe này gần như vô hại.
2. **Kèm version:** reader chỉ được `SET` nếu version của dữ liệu nó đọc mới hơn version đang có (kiểm tra và ghi trong một Lua script).
3. **Lease:** bài báo "Scaling Memcache at Facebook" (NSDI 2013) mô tả cơ chế lease: khi miss, cache cấp cho reader một "phiếu" (lease token); nếu trong lúc đó có ai xóa key thì phiếu bị hủy, và lần `SET` mang phiếu cũ bị từ chối. Cùng cơ chế đó còn giúp chống stampede.

Còn cách "xóa cache **trước** rồi mới cập nhật DB"? Tệ hơn: giữa lúc xóa và lúc cập nhật DB, một reader miss, đọc giá **cũ** từ DB, rồi đặt lại vào cache. Khe này rộng bằng cả thời gian cập nhật DB.

> ✅ **Tự kiểm tra 5:** Vì sao với **sơ đồ ghế để xem** ta có thể chỉ dùng TTL 2 giây và không cần xóa khi ghi, còn với **thông tin sự kiện** thì nên xóa khi ghi?
> <details><summary>Đáp án</summary>Sơ đồ ghế đổi liên tục lúc mở bán (mỗi lần giữ, xác nhận, hết hạn). Nếu xóa cache ở mỗi thay đổi, cache gần như luôn trống, hit ratio sụt và mọi request lại xuống DB. Hơn nữa, cũ 2 giây là chấp nhận được với mục đích "xem". Thông tin sự kiện thì ngược lại: hiếm khi đổi, nên ta muốn TTL dài (hit ratio cao); nhưng TTL dài thì cũ lâu, nên phải xóa khi người tổ chức sửa để thay đổi hiện ra ngay.</details>

---

## 6. Các sự cố kinh điển và cách chống

### 6.1. Cache stampede (thundering herd)

20:00:02.000, key `seatmap:evt42` hết hạn. Lúc đó có 25.000 request/giây. Request đầu tiên miss và đi tải từ DB mất 20 ms. Trong 20 ms đó, **mọi** request khác tới cũng thấy miss và cũng đi tải:

```
25.000 request/giây × 0,020 giây ≈ 500 truy vấn giống hệt nhau đập vào DB cùng lúc
```

Database chậm lại vì 500 truy vấn, mỗi truy vấn mất lâu hơn 20 ms, cửa sổ miss **rộng ra**, càng nhiều request lọt xuống. Một key hết hạn có thể kéo sập DB. Đây là **cache stampede**.

Bài 2 (mục 9) cho bạn tự đo: 1.000 request đồng thời trên một key trống. Kết quả đã chạy thử:

```
Cache-aside ngây thơ: 1000 request -> 1000 lần gọi DB
Single-flight      : 1000 request -> 1 lần gọi DB
```

**Cách chống:**

| Cách | Ý tưởng | Cái giá |
|---|---|---|
| **Single-flight** (gộp request) | Trong một process, các request miss cùng key chờ chung **một** lần tải | Mỗi instance vẫn tải một lần; N instance là N lần |
| **Khóa phân tán** | `SET lock:seatmap:evt42 <token> NX PX 3000`; ai lấy được khóa thì tải, còn lại chờ một chút rồi đọc lại cache (hoặc trả bản cũ) | Thêm một vòng Redis; phải xử lý người giữ khóa chết giữa chừng (nhờ `PX`) |
| **Phục vụ bản cũ trong lúc làm mới** (stale-while-revalidate) | Lưu "hạn mềm" trong giá trị và TTL thật dài hơn. Quá hạn mềm thì một request đi làm mới, mọi request khác vẫn nhận bản cũ | Người dùng thấy dữ liệu cũ thêm chút ít |
| **Hết hạn sớm có xác suất** | Mỗi request tự "tung xúc xắc" để làm mới sớm, xác suất tăng dần khi gần hết hạn, nên thường chỉ một request làm mới trước giờ G | Khó hiểu hơn; xem bài báo Vattani và cộng sự (VLDB 2015) ở phần Đọc thêm |

Spring có sẵn single-flight cho cache trong bộ nhớ: `@Cacheable(cacheNames = "seatmap", sync = true)`.

### 6.2. Cache avalanche

Lúc khởi động hệ thống (hoặc sau khi Redis restart), ta nạp sẵn 10.000 sự kiện vào cache, tất cả với TTL đúng 300 giây. 300 giây sau, **cả 10.000 key cùng hết hạn** trong cùng một giây. Đây là stampede trên diện rộng.

Chống: **TTL có jitter**, ví dụ `300 + random(0, 60)` giây, để thời điểm hết hạn rải đều ra. Cùng ý tưởng với jitter khi retry ở [G4.12](12-idempotency-retry.md).

### 6.3. Cache penetration

Ai đó (bot, hoặc kẻ tấn công) gọi `GET /events/evt-khong-ton-tai-1`, `-2`, `-3`... liên tục. Key không tồn tại thì không bao giờ được cache, **mọi** request đều xuống DB.

Chống:
- **Cache cả kết quả "không có"** với TTL ngắn (ví dụ 10 giây). Bài 1 (mục 9) có phần này.
- **Bloom filter:** một cấu trúc rất gọn trả lời "chắc chắn **không** có" hoặc "**có thể** có". Hỏi Bloom filter trước, "chắc chắn không có" thì trả 404 ngay mà không đụng DB.
- Validate định dạng ID và giới hạn tốc độ (rate limit, [G9.04](../gd9-system-design/04-rate-limiting-resilience.md)).

### 6.4. Hot key

Lúc mở bán, `seatmap:evt42` được đọc 25.000 lần mỗi giây, **tất cả vào một node Redis** (trong Redis Cluster, mỗi key nằm ở đúng một node). Node đó nghẽn mạng hoặc CPU trong khi các node khác rảnh.

Chống: thêm một tầng **cache trong bộ nhớ của từng instance** (Caffeine) với TTL rất ngắn (ví dụ 500 ms) phía trước Redis. 3 instance thì Redis chỉ nhận khoảng 6 request/giây cho key đó. Hoặc nhân bản key (`seatmap:evt42:1` tới `:8`, đọc ngẫu nhiên một bản).

---

## 7. Bên trong Redis: vừa đủ để suy luận

### 7.1. Redis là gì

Redis là kho **key–value trong bộ nhớ**, nói chuyện qua mạng bằng giao thức văn bản đơn giản. Ba đặc điểm quyết định cách ta dùng nó:

1. **Thực thi lệnh trên một luồng chính.** Từ Redis 6 có thể bật thêm luồng I/O để đọc/ghi socket, nhưng **từng lệnh** vẫn chạy tuần tự trên một luồng. Hệ quả: **mỗi lệnh là nguyên tử**. `SET key value NX` không bao giờ bị lệnh khác chen vào giữa bước "kiểm tra chưa có" và bước "ghi". Hệ quả ngược lại: một lệnh chậm (như `KEYS *` trên hàng triệu key) **chặn mọi client khác**.
2. **Dữ liệu nằm trong RAM.** Nhanh, nhưng giới hạn bởi bộ nhớ, và cần cấu hình lưu xuống đĩa nếu không muốn mất khi restart (7.3).
3. **Nhiều kiểu dữ liệu**, không chỉ chuỗi.

| Kiểu | Lệnh tiêu biểu | Dùng trong TicketHub |
|---|---|---|
| String | `GET`, `SET ... NX PX`, `INCR` | Cache JSON, bộ đếm, **giữ từng ghế** |
| Hash | `HSET`, `HGETALL` | Thông tin một lượt giữ (khách, danh sách ghế) |
| Sorted set | `ZADD`, `ZRANGEBYSCORE`, `ZREM` | **Chỉ mục lượt giữ theo thời điểm hết hạn** (giống heap) |
| Set | `SADD`, `SISMEMBER` | Khách đã vào hàng chờ |
| List, Stream | `LPUSH`/`BRPOP`, `XADD` | Hàng đợi đơn giản ([G4.11](11-message-queue.md)) |
| Pub/Sub | `PUBLISH`, `SUBSCRIBE` | Báo các instance xóa cache cục bộ |

### 7.2. Khi bộ nhớ đầy: chính sách eviction

Cấu hình `maxmemory` giới hạn bộ nhớ; `maxmemory-policy` quyết định làm gì khi chạm trần:

| Chính sách | Hành vi |
|---|---|
| `noeviction` (mặc định) | Từ chối lệnh ghi mới, báo lỗi |
| `allkeys-lru` / `allkeys-lfu` | Bỏ key ít dùng gần đây / ít dùng nhất, trong **mọi** key |
| `volatile-lru` / `volatile-lfu` | Như trên, nhưng chỉ trong các key **có TTL** |
| `volatile-ttl` | Bỏ key có TTL **sắp hết** nhất |
| `allkeys-random`, `volatile-random` | Bỏ ngẫu nhiên |

Redis không cài LRU chính xác (tốn bộ nhớ). Nó **lấy mẫu** vài key (cấu hình `maxmemory-samples`, mặc định 5) rồi bỏ key "cũ nhất" trong mẫu. Kết quả gần đúng LRU với chi phí rất nhỏ.

**Cái bẫy cho TicketHub:** nếu dùng **cùng một** Redis vừa làm cache vừa giữ ghế, với `allkeys-lru` hoặc `volatile-*`, thì khi bộ nhớ đầy Redis có thể **xóa key giữ ghế** để lấy chỗ cho cache. Key giữ ghế đều có TTL, nên `volatile-*` thậm chí **ưu tiên** xóa chúng. Ghế đang giữ bỗng thành trống, người khác giữ được, hai người cùng tin mình có A1. Cách đúng: tách **hai Redis** (hoặc hai cụm) cho hai mục đích: cache dùng `allkeys-lru`, giữ ghế dùng `noeviction` và theo dõi bộ nhớ chặt.

### 7.3. Bền vững và nhân bản: Redis có thể mất gì?

| Cơ chế | Cách làm | Có thể mất |
|---|---|---|
| RDB snapshot | Định kỳ chụp toàn bộ dữ liệu ra file | Mọi thay đổi từ lần chụp cuối (có thể vài phút) |
| AOF với `appendfsync everysec` | Ghi log từng lệnh, fsync mỗi giây | Khoảng 1 giây cuối |
| Replication | Bản sao nhận thay đổi **bất đồng bộ** từ bản chính | Khi failover: những lệnh đã trả "OK" cho client nhưng chưa kịp sang bản sao |

Dòng cuối là điều quan trọng nhất cho thiết kế giữ ghế: Redis **có thể** trả `OK` cho lệnh giữ A1 rồi mất nó khi node chính chết. Thiết kế ở mục 10 phải chịu được điều này.

### 7.4. Vài lệnh tuyệt đối không chạy trên production

- `KEYS pattern`: quét **toàn bộ** key trong một lệnh, chặn Redis (nhớ: một luồng). Dùng `SCAN` (duyệt dần theo con trỏ).
- `FLUSHALL`, `FLUSHDB`: xóa sạch.
- Lua script chạy lâu: script cũng chiếm luồng chính trong suốt thời gian chạy.

---

## 8. Redis xóa key hết hạn thế nào? So với heap của SEAT-03

### 8.1. Lưu thời điểm hết hạn

Khi bạn gõ `SET hold:{evt42}:A1 h-1 PX 600000`, Redis lưu key vào bảng chính, và lưu **thời điểm hết hạn tuyệt đối** (Unix time tính bằng ms) vào một bảng băm riêng chỉ chứa các key có TTL. Không có heap, không có danh sách sắp xếp.

Vậy làm sao Redis biết key nào hết hạn? Bằng **hai cơ chế song song**.

### 8.2. Cơ chế 1: lười, khi truy cập (passive)

Mỗi khi có lệnh chạm vào một key, Redis kiểm tra thời điểm hết hạn của key đó. Đã quá hạn thì **xóa ngay**, rồi xử lý lệnh như thể key không tồn tại.

Hệ quả: client **không bao giờ đọc thấy** một key đã hết hạn, dù nó chưa bị dọn khỏi bộ nhớ.

Đây **chính là** cách bạn làm ở SEAT-03: use case gọi `expireHolds(now)` ở đầu mỗi lệnh, nên không lệnh nào nhìn thấy một lượt giữ đã quá hạn (bài heap, quyết định 5).

### 8.3. Cơ chế 2: chủ động, định kỳ (active)

Chỉ cơ chế lười thì key hết hạn mà **không ai truy cập nữa** sẽ nằm trong RAM mãi. Vì vậy Redis chạy thêm một chu kỳ dọn dẹp nền. Tài liệu Redis mô tả thuật toán kinh điển như sau, chạy **10 lần mỗi giây** (theo tham số `hz`, mặc định 10):

1. Lấy ngẫu nhiên 20 key trong số các key có TTL.
2. Xóa những key đã hết hạn trong mẫu.
3. Nếu hơn 25% mẫu đã hết hạn thì lặp lại từ bước 1 (vì có vẻ còn nhiều rác).

Lý do dùng **lấy mẫu ngẫu nhiên** thay vì heap: nếu tỉ lệ key hết hạn trong mẫu thấp, thì (về mặt thống kê) tỉ lệ key hết hạn còn sót trong toàn bộ cũng thấp, nên bộ nhớ "bị chiếm bởi rác" được giữ ở mức nhỏ mà mỗi chu kỳ chỉ tốn rất ít CPU. Các bản Redis mới (từ 6.0) đã tinh chỉnh thuật toán này (thích nghi theo tải, có tham số `active-expire-effort`), nhưng ý tưởng "dọn dần, có giới hạn thời gian mỗi lần, không làm đứng Redis" vẫn giữ nguyên.

Bạn có thể **tận mắt thấy** hai cơ chế này ở Bài 3, mục 9.

### 8.4. So sánh với heap

| | Heap ở SEAT-03 (M0) | Redis TTL (M3) |
|---|---|---|
| Cấu trúc theo dõi hạn | Min-heap theo `expiresAt` | Bảng băm key → thời điểm hết hạn |
| Khi nào lượt giữ hết hạn "có hiệu lực" | Lệnh kế tiếp gọi `expireHolds(now)` | Ngay khi bị truy cập (lười) |
| Dọn bộ nhớ | Cùng lúc với `expireHolds` | Chu kỳ nền lấy mẫu, có độ trễ |
| Thứ tự xử lý | **Đúng thứ tự hết hạn** | Không theo thứ tự nào |
| Biết "lượt giữ nào vừa hết hạn" để làm việc khác | **Có**: `expireHolds` trả danh sách | **Không đáng tin**, xem 8.5 |
| Sống sót khi restart | Không | Có, nếu bật RDB/AOF (có thể mất vài giây cuối) |
| Nhiều instance dùng chung | Không | Có |

### 8.5. Vì sao không dùng "thông báo hết hạn" của Redis để nhả ghế ở DB?

Redis có **keyspace notification**: đăng ký kênh `__keyevent@0__:expired` để nhận thông báo khi key hết hạn. Nghe rất hợp để làm "khi lượt giữ hết hạn thì mời người đầu hàng chờ" (SEAT-07). Nhưng:

- Sự kiện `expired` được phát khi Redis **thật sự xóa** key (lúc có người truy cập, hoặc khi chu kỳ nền tình cờ lấy mẫu trúng), **không phải** đúng lúc TTL về 0. Độ trễ không có cận trên chắc chắn.
- Thông báo đi qua Pub/Sub, kiểu "bắn rồi quên": instance đang nghe mà mất kết nối đúng lúc đó thì **mất** thông báo, không có giao lại.

Muốn biết chắc "lượt giữ nào đã hết hạn, theo thứ tự", dùng **sorted set** làm chỉ mục, với điểm (score) là thời điểm hết hạn:

```
ZADD holds:{evt42} 1803906600 h-1          # h-1 hết hạn 20:10 giờ Việt Nam (13:10 UTC)
ZRANGEBYSCORE holds:{evt42} -inf <now>     # mọi lượt giữ đã hết hạn tính tới now
ZREM holds:{evt42} h-1                     # xử lý xong thì gỡ khỏi chỉ mục
```

Sorted set của Redis cài bằng **skip list** kết hợp bảng băm: thêm, xóa O(log n), lấy phần tử điểm nhỏ nhất rất rẻ. Tức là bạn đang dùng lại đúng ý tưởng "luôn biết ai hết hạn sớm nhất" của heap, chỉ là đặt nó trên Redis để nhiều instance dùng chung.

> ✅ **Tự kiểm tra 8:** Lúc 20:15 có lệnh `GET hold:{evt42}:A1`, key được đặt với `PX 600000` lúc 20:00. Chu kỳ nền chưa lấy mẫu trúng key này. Lệnh trả về gì? Key còn trong RAM không?
> <details><summary>Đáp án</summary>Trả về <code>(nil)</code>: cơ chế lười kiểm tra hạn trước khi trả lời, thấy đã quá 20:10 nên xóa luôn. Sau lệnh đó key không còn trong RAM nữa. Trước lệnh đó, key <b>vẫn chiếm RAM</b> dù đã hết hạn, nhưng không client nào đọc được nó.</details>

---

## 9. Luyện tập

Bài 1 và 2 chỉ cần JDK (`java TenFile.java`). Bài 3 và 4 cần Docker. Mọi kết quả mong đợi đã được chạy thử (JDK 21, Redis 7.4). Viết file nháp **ngoài repo**.

### Bài 1: cache-aside có TTL, cache cả "không có" (Java thuần)

Tạo `CachePractice.java`, cài phần `get` và `invalidate`:

```java
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public class CachePractice {

  /** Đồng hồ "tua được" cho bài tập: không phải chờ thật (giống inject Clock ở SEAT-03). */
  static final class MutableClock extends Clock {
    private Instant now;
    MutableClock(Instant start) { this.now = start; }
    void advance(Duration d) { now = now.plus(d); }
    @Override public ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(ZoneId zone) { return this; }
    @Override public Instant instant() { return now; }
  }

  /** Cache-aside có TTL, cache cả kết quả "không có" với TTL ngắn hơn. */
  static final class TtlCache<K, V> {
    private record Entry<V>(Optional<V> value, Instant expiresAt) {}

    private final Map<K, Entry<V>> map = new HashMap<>();
    private final Function<K, Optional<V>> loader;
    private final Duration ttl;
    private final Duration negativeTtl;
    private final Clock clock;
    int hits;
    int misses;

    TtlCache(Function<K, Optional<V>> loader, Duration ttl, Duration negativeTtl, Clock clock) {
      this.loader = loader; this.ttl = ttl; this.negativeTtl = negativeTtl; this.clock = clock;
    }

    /** Mục còn hạn khi now < expiresAt. Miss thì gọi loader, lưu với ttl hoặc negativeTtl. */
    Optional<V> get(K key) { /* TODO */ return Optional.empty(); }

    void invalidate(K key) { /* TODO */ }
  }

  public static void main(String[] args) {
    Map<String, String> db = new HashMap<>(Map.of("evt42", "Rock Night"));
    int[] dbCalls = {0};
    MutableClock clock = new MutableClock(Instant.parse("2027-03-01T13:00:00Z"));
    TtlCache<String, String> cache = new TtlCache<>(
        id -> { dbCalls[0]++; return Optional.ofNullable(db.get(id)); },
        Duration.ofSeconds(60), Duration.ofSeconds(10), clock);

    System.out.println("1. " + cache.get("evt42") + " dbCalls=" + dbCalls[0]);
    System.out.println("2. " + cache.get("evt42") + " dbCalls=" + dbCalls[0]);
    db.put("evt42", "Rock Night (đổi giờ)");
    clock.advance(Duration.ofSeconds(59));
    System.out.println("3. +59s " + cache.get("evt42") + " dbCalls=" + dbCalls[0]);
    clock.advance(Duration.ofSeconds(1));
    System.out.println("4. +60s " + cache.get("evt42") + " dbCalls=" + dbCalls[0]);
    System.out.println("5. " + cache.get("evt99") + " dbCalls=" + dbCalls[0]);
    System.out.println("6. " + cache.get("evt99") + " dbCalls=" + dbCalls[0]);
    clock.advance(Duration.ofSeconds(10));
    System.out.println("7. +10s " + cache.get("evt99") + " dbCalls=" + dbCalls[0]);
    db.put("evt42", "Rock Night (đổi địa điểm)");
    cache.invalidate("evt42");
    System.out.println("8. sau invalidate " + cache.get("evt42") + " dbCalls=" + dbCalls[0]);
    System.out.println("hits=" + cache.hits + " misses=" + cache.misses);
  }
}
```

**Kết quả mong đợi:**

```
1. Optional[Rock Night] dbCalls=1
2. Optional[Rock Night] dbCalls=1
3. +59s Optional[Rock Night] dbCalls=1
4. +60s Optional[Rock Night (đổi giờ)] dbCalls=2
5. Optional.empty dbCalls=3
6. Optional.empty dbCalls=3
7. +10s Optional.empty dbCalls=4
8. sau invalidate Optional[Rock Night (đổi địa điểm)] dbCalls=5
hits=3 misses=5
```

Đọc kỹ dòng 3: DB đã đổi thành "đổi giờ" nhưng cache vẫn trả tên cũ, vì còn trong TTL. Đó là dữ liệu cũ **được phép**, tối đa 60 giây. Dòng 6 cho thấy cache "không có" chặn được request thứ hai xuống DB (chống penetration).

<details>
<summary>🔑 Lời giải Bài 1</summary>

```java
Optional<V> get(K key) {
  Instant now = clock.instant();
  Entry<V> e = map.get(key);
  if (e != null && now.isBefore(e.expiresAt())) {
    hits++;
    return e.value();
  }
  misses++;
  Optional<V> loaded = loader.apply(key);
  Duration life = loaded.isPresent() ? ttl : negativeTtl;
  map.put(key, new Entry<>(loaded, now.plus(life)));
  return loaded;
}

void invalidate(K key) {
  map.remove(key);
}
```

Để ý quy ước biên: mục hết hạn khi `now >= expiresAt` (`!now.isBefore`), giống `isExpired` của SEAT-03. Dòng 4 (đúng +60 giây) là miss. Cache này hết hạn theo kiểu **lười**, giống cơ chế 1 của Redis: mục hết hạn vẫn nằm trong `map` tới khi có người hỏi. Muốn giống cơ chế 2, bạn cần thêm một lượt quét định kỳ.

</details>

### Bài 2: tự đo cache stampede, rồi sửa bằng single-flight

Tạo `StampedeDemo.java`. Lớp `NaiveCache` đã đầy đủ; bạn cài `SingleFlightCache.get`.

```java
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

public class StampedeDemo {

  /** "Database" giả: mỗi lần tải sơ đồ ghế mất 50 ms và được đếm lại. */
  static final AtomicInteger dbCalls = new AtomicInteger();

  static String loadSeatMapFromDb(String eventId) {
    dbCalls.incrementAndGet();
    try {
      Thread.sleep(50);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    return "seatmap-of-" + eventId;
  }

  /** Cache-aside ngây thơ: miss thì ai cũng tự đi tải. */
  static final class NaiveCache {
    private final ConcurrentHashMap<String, String> map = new ConcurrentHashMap<>();
    private final Function<String, String> loader;
    NaiveCache(Function<String, String> loader) { this.loader = loader; }

    String get(String key) {
      String v = map.get(key);
      if (v != null) {
        return v;                      // hit
      }
      v = loader.apply(key);           // miss: tự tải
      map.put(key, v);
      return v;
    }
  }

  /** Single-flight: các request miss cùng một key chờ chung MỘT lần tải. */
  static final class SingleFlightCache {
    private final ConcurrentHashMap<String, String> map = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CompletableFuture<String>> inFlight = new ConcurrentHashMap<>();
    private final Function<String, String> loader;
    SingleFlightCache(Function<String, String> loader) { this.loader = loader; }

    String get(String key) { /* TODO */ return null; }
  }

  static void burst(String label, Function<String, String> get, int requests) throws Exception {
    dbCalls.set(0);
    CountDownLatch start = new CountDownLatch(1);
    CountDownLatch done = new CountDownLatch(requests);
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < requests; i++) {
        pool.submit(() -> {
          start.await();
          get.apply("evt42");
          done.countDown();
          return null;
        });
      }
      start.countDown();               // 1.000 request xuất phát cùng lúc
      done.await();
    }
    System.out.println(label + ": " + requests + " request -> " + dbCalls.get() + " lần gọi DB");
  }

  public static void main(String[] args) throws Exception {
    burst("Cache-aside ngây thơ", new NaiveCache(StampedeDemo::loadSeatMapFromDb)::get, 1000);
    burst("Single-flight      ", new SingleFlightCache(StampedeDemo::loadSeatMapFromDb)::get, 1000);
  }
}
```

**Kết quả mong đợi** (đã chạy nhiều lần, lần nào cũng ra như sau):

```
Cache-aside ngây thơ: 1000 request -> 1000 lần gọi DB
Single-flight      : 1000 request -> 1 lần gọi DB
```

<details>
<summary>💡 Gợi ý Bài 2</summary>

- Ý tưởng: ai miss trước thì "đăng ký" một `CompletableFuture` vào `inFlight` bằng `putIfAbsent`. Ai đến sau thấy đã có future thì `join()` chờ kết quả của future đó.
- Người đăng ký thành công phải: tải, ghi vào `map`, `complete` future, và **luôn** gỡ khỏi `inFlight` (dùng `finally`).
- Nếu tải lỗi thì `completeExceptionally`, để những người đang chờ không bị treo mãi.

</details>

<details>
<summary>🔑 Lời giải Bài 2</summary>

```java
String get(String key) {
  String v = map.get(key);
  if (v != null) {
    return v;
  }
  CompletableFuture<String> mine = new CompletableFuture<>();
  CompletableFuture<String> existing = inFlight.putIfAbsent(key, mine);
  if (existing != null) {
    return existing.join();        // đã có người đi tải: chờ kết quả của họ
  }
  try {
    String again = map.get(key);   // kiểm tra lại: có thể ai đó vừa tải xong
    if (again != null) {
      mine.complete(again);
      return again;
    }
    String loaded = loader.apply(key);
    map.put(key, loaded);
    mine.complete(loaded);
    return loaded;
  } catch (RuntimeException e) {
    mine.completeExceptionally(e);
    throw e;
  } finally {
    inFlight.remove(key);
  }
}
```

**Vì sao có dòng "kiểm tra lại"?** Thử xen kẽ: thread A đọc `map` (miss). Trong lúc đó thread B tải xong, ghi `map`, và gỡ future khỏi `inFlight`. Giờ A gọi `putIfAbsent` và **thắng** (vì `inFlight` đã trống), nên A sẽ tải thêm một lần thừa. Dòng kiểm tra lại đóng khe này. Không có nó, kết quả vẫn gần như luôn là 1, thỉnh thoảng là 2: loại bug hiếm gặp, chỉ lập luận mới thấy, test khó bắt.

**Giới hạn:** single-flight chỉ gộp request **trong một process**. M3 chạy 3 instance thì vẫn tối đa 3 lần tải mỗi lần hết hạn. Với hầu hết trường hợp, như vậy là đủ.

</details>

### Bài 3: chạy Redis, quan sát TTL và hai cơ chế hết hạn

Khởi động Redis bằng Docker (ảnh chính thức `redis`), bật lệnh `DEBUG` để làm thí nghiệm (**chỉ** cho máy cá nhân, không bao giờ bật trên production):

```bash
docker run -d --name th-redis -p 6379:6379 redis:7.4-alpine redis-server --enable-debug-command yes
docker exec -it th-redis redis-cli
```

**Phần A: giữ ghế với `SET ... NX PX`**

```
127.0.0.1:6379> SET hold:{evt42}:A1 h-1 NX PX 600000
OK
127.0.0.1:6379> SET hold:{evt42}:A1 h-2 NX PX 600000
(nil)
127.0.0.1:6379> GET hold:{evt42}:A1
"h-1"
127.0.0.1:6379> TTL hold:{evt42}:A1
(integer) 591
127.0.0.1:6379> TTL hold:{evt42}:B9
(integer) -2
127.0.0.1:6379> SET hold:{evt42}:A1 h-2 NX PX 600000 GET
"h-1"
```

Giải thích từng dòng:
- `NX` = chỉ ghi nếu key **chưa tồn tại**. `PX 600000` = hết hạn sau 600.000 ms (10 phút). Lần đầu `OK`: h-1 giữ được A1.
- Lần hai trả `(nil)`: A1 đã có người giữ, h-2 **không** ghi đè được. Đây là "kiểm tra rồi ghi" trong **một** lệnh nguyên tử, không có khe check-then-act.
- `TTL` trả số giây còn lại (con số của bạn sẽ khác, tùy bạn gõ nhanh hay chậm). `-2` nghĩa là key không tồn tại; `-1` nghĩa là có key nhưng không có TTL.
- Thêm `GET` (Redis 7.0 trở lên): ghi không được thì trả luôn giá trị hiện tại, tức "ai đang giữ ghế này". Có ích để báo lỗi rõ ràng.

**Phần B: cái bẫy "SET làm mất TTL"**

```
127.0.0.1:6379> SET event:evt42 "Rock Night" EX 300
OK
127.0.0.1:6379> SET event:evt42 "Rock Night (doi gio)"
OK
127.0.0.1:6379> TTL event:evt42
(integer) -1
```

`SET` không kèm `EX`/`PX` (hoặc `KEEPTTL`) sẽ **xóa TTL** cũ. Key giờ sống mãi. Đây là cách một key "tạm thời" biến thành rác vĩnh viễn.

**Phần C: tận mắt thấy hết hạn lười và hết hạn chủ động**

```
127.0.0.1:6379> FLUSHALL
OK
127.0.0.1:6379> DEBUG SET-ACTIVE-EXPIRE 0
OK
127.0.0.1:6379> SET a 1 PX 100
OK
127.0.0.1:6379> SET b 1 PX 100
OK
127.0.0.1:6379> SET c 1
OK
```

Chờ khoảng 1 giây (a và b đã quá hạn), rồi:

```
127.0.0.1:6379> DBSIZE
(integer) 3
127.0.0.1:6379> GET a
(nil)
127.0.0.1:6379> DBSIZE
(integer) 2
127.0.0.1:6379> DEBUG SET-ACTIVE-EXPIRE 1
OK
```

Chờ thêm 1 giây:

```
127.0.0.1:6379> DBSIZE
(integer) 1
```

Đọc kết quả:
- Đã tắt chu kỳ nền (`SET-ACTIVE-EXPIRE 0`), nên dù a, b đã hết hạn, `DBSIZE` vẫn là **3**: chúng vẫn chiếm bộ nhớ.
- `GET a` trả `(nil)`: cơ chế **lười** kiểm tra hạn khi truy cập, xóa a. `DBSIZE` còn 2.
- Bật lại chu kỳ nền, một giây sau b (chưa ai truy cập) bị cơ chế **chủ động** dọn. Còn 1 (chỉ c).

Có thể xem bộ đếm `expired_keys` tăng dần bằng `INFO stats` sau mỗi bước.

### Bài 4: giữ nhiều ghế all-or-nothing bằng Lua

SEAT-03 yêu cầu: giữ A1, A2 là **tất cả hoặc không**. Gọi hai lệnh `SET NX` riêng thì có thể A1 được mà A2 không, phải tự nhả A1, và giữa hai lệnh có người khác chen vào. Redis chạy **Lua script** trên luồng chính như **một** khối nguyên tử: không lệnh nào khác chạy xen giữa.

Đặt trước một ghế đang bị giữ:

```
127.0.0.1:6379> FLUSHALL
OK
127.0.0.1:6379> SET hold:{evt42}:A3 h-9 PX 600000
OK
```

Script giữ ghế (một dòng để gõ trong `redis-cli`; `KEYS` là các key ghế, `ARGV[1]` là holdId, `ARGV[2]` là TTL ms):

```
127.0.0.1:6379> EVAL "for _, k in ipairs(KEYS) do if redis.call('EXISTS', k) == 1 then return 0 end end for _, k in ipairs(KEYS) do redis.call('SET', k, ARGV[1], 'PX', ARGV[2]) end return 1" 2 hold:{evt42}:A1 hold:{evt42}:A2 h-3 600000
(integer) 1
127.0.0.1:6379> EVAL "for _, k in ipairs(KEYS) do if redis.call('EXISTS', k) == 1 then return 0 end end for _, k in ipairs(KEYS) do redis.call('SET', k, ARGV[1], 'PX', ARGV[2]) end return 1" 2 hold:{evt42}:A2 hold:{evt42}:A3 h-4 600000
(integer) 0
127.0.0.1:6379> MGET hold:{evt42}:A1 hold:{evt42}:A2 hold:{evt42}:A3
1) "h-3"
2) "h-3"
3) "h-9"
```

h-3 giữ được A1, A2 (trả 1). h-4 xin A2, A3: A2 đang của h-3 nên **không ghế nào** được ghi (trả 0), A3 vẫn của h-9.

Script nhả ghế **có kiểm tra chủ** (chỉ xóa nếu mọi ghế đều đang thuộc holdId đưa vào):

```
127.0.0.1:6379> EVAL "for _, k in ipairs(KEYS) do if redis.call('GET', k) ~= ARGV[1] then return 0 end end return redis.call('DEL', unpack(KEYS))" 2 hold:{evt42}:A1 hold:{evt42}:A2 h-999
(integer) 0
127.0.0.1:6379> EVAL "for _, k in ipairs(KEYS) do if redis.call('GET', k) ~= ARGV[1] then return 0 end end return redis.call('DEL', unpack(KEYS))" 2 hold:{evt42}:A1 hold:{evt42}:A2 h-3
(integer) 2
```

**Câu hỏi:** vì sao không nhả ghế bằng `DEL hold:{evt42}:A1` cho gọn?

<details>
<summary>Đáp án</summary>

Vì giữa lúc h-3 hết hạn và lúc code của h-3 chạy lệnh nhả, ghế A1 có thể **đã được h-5 giữ**. `DEL` mù sẽ xóa lượt giữ của h-5. Đây đúng là lỗi "hủy hai lần nhả ghế của người khác" ở [G4.12](12-idempotency-retry.md) mục 5, chỉ là trên Redis: thao tác phải kiểm tra **danh tính của chủ** (holdId), không chỉ tên tài nguyên (A1). Script so `GET` với holdId rồi mới `DEL`, và vì chạy nguyên tử nên không ai chen được vào giữa.

</details>

Dọn dẹp sau khi xong: `docker rm -f th-redis`.

> 💡 **Vì sao key có dấu ngoặc nhọn `{evt42}`?** Ở **Redis Cluster**, dữ liệu chia cho nhiều node theo hash của key, và một Lua script chỉ được đụng các key nằm cùng một node. Phần trong `{...}` gọi là **hash tag**: chỉ phần đó được dùng để tính node, nên mọi key `hold:{evt42}:*` của cùng một sự kiện nằm chung node, và script giữ nhiều ghế chạy được. Với một Redis đơn lẻ (như trong bài tập), ngoặc nhọn chỉ là ký tự bình thường.

### Bài 5: trên giấy

a) Cache thông tin sự kiện với TTL 300 giây, xóa khi ghi. Một ngày, người tổ chức báo "đổi tên sự kiện 10 phút rồi mà trang vẫn hiện tên cũ". Nêu 3 nguyên nhân có thể.

b) Lúc mở bán, bạn muốn tăng TTL sơ đồ ghế từ 2 lên 30 giây để giảm tải DB. Phân tích hậu quả cho trải nghiệm khách hàng và cho tính đúng đắn.

<details>
<summary>🔑 Đáp án Bài 5</summary>

a) (1) Một đường ghi nào đó không xóa cache (script sửa tay, endpoint mới quên gọi `DEL`), nhưng khi đó TTL lẽ ra đã dọn sau 5 phút, nên còn phải có lý do khác: (2) có lệnh `SET` không kèm `EX` ghi đè key, làm **mất TTL** (Bài 3 phần B), key sống mãi; (3) "stale set" (mục 5.3) đặt lại giá trị cũ ngay sau khi xóa, kết hợp với (2); hoặc (4) còn một tầng cache khác chưa bị xóa: cache trong bộ nhớ của từng instance, CDN, hay header `Cache-Control` khiến trình duyệt giữ bản cũ.

b) Tính đúng đắn **không đổi**: giữ ghế và xác nhận luôn kiểm tra ở nguồn sự thật (Redis `SET NX` hoặc DB), nên không bao giờ bán trùng vì cache. Trải nghiệm thì tệ đi rõ: lúc mở bán, ghế bị giữ hết trong vài giây, nhưng khách thấy sơ đồ cũ tới 30 giây, bấm giữ liên tục các ghế đã mất, nhận lỗi liên tục. Số request giữ ghế thất bại tăng vọt, có khi làm tải **tăng** chứ không giảm. Cách tốt hơn: giữ TTL ngắn, thêm cache cục bộ cho hot key (mục 6.4), chống stampede (mục 6.1).

</details>

---

## 10. Áp dụng vào TicketHub: giữ ghế bằng Redis ở M3

Roadmap ghi rõ mốc M3: "REST API; **giữ ghế 10 phút bằng Redis TTL**; chống bán trùng bằng locking". Phần này là bản phác thảo thiết kế để bạn mang vào design doc ở M3 ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)). Không có code hoàn chỉnh: ở M3 bạn sẽ có Spring Boot, client Redis và PostgreSQL thật.

### 10.1. Quyết định 1: nguồn sự thật nằm ở đâu?

| Dữ liệu | Nơi lưu | Lý do |
|---|---|---|
| Booking, ghế đã bán | **PostgreSQL** | Phải bền vững, có transaction, có ràng buộc duy nhất |
| Lượt giữ ghế (sống 10 phút) | **Redis** | Ghi rất nhiều lúc mở bán, tự hết hạn, mất thì khách giữ lại được |
| Sơ đồ ghế để xem | Cache (Redis hoặc bộ nhớ), TTL 1–2 giây | Chỉ để hiển thị |

Câu chốt: **mất một lượt giữ là phiền; bán trùng một ghế là sự cố.** Vì vậy chỉ thứ thứ hai cần đặt ở nơi bền vững nhất.

### 10.2. Quyết định 2: mô hình key

```
hold:{evt42}:A1          = "h-7"                         PX 600000   (mỗi ghế một key)
holdinfo:{evt42}:h-7     = HASH {customer: u1, seats: "A1,A2"}   PX 600000
holds:{evt42}            = ZSET  h-7 → expiresAt                   (chỉ mục hết hạn, mục 8.5)
```

- **Mỗi ghế một key** để `NX` chặn hai người giữ cùng ghế, và TTL nhả ghế tự động.
- `holdinfo` trả lời "h-7 gồm những ghế nào, của ai" khi confirm.
- `holds` (sorted set) cho phép một job định kỳ biết **chính xác** lượt giữ nào vừa hết hạn, để mời người trong hàng chờ (SEAT-07 ở dạng server). Nhớ: TTL tự xóa key ghế, nhưng **không** tự gỡ mục trong sorted set; job phải `ZREM` sau khi xử lý.

Thời điểm hết hạn: dùng `PX` (tương đối) và để Redis tự tính bằng đồng hồ của nó, **hoặc** tính `expiresAt` một lần ở app rồi dùng `PXAT` (thời điểm tuyệt đối, Redis 6.2+) cho mọi key. Đừng trộn: một nơi tính bằng đồng hồ app, nơi khác bằng đồng hồ Redis, hai đồng hồ lệch nhau vài trăm ms là đủ tạo bug ở biên (giống bài heap, quyết định 3: một định nghĩa "hết hạn" duy nhất).

### 10.3. Quyết định 3: luồng giữ ghế và xác nhận

```
POST /holds {A1, A2}   (có Idempotency-Key, xem G4.12)
  1. Lua: nếu mọi hold:{evt42}:Ax chưa tồn tại → SET tất cả NX PX, HSET holdinfo, ZADD holds
  2. Trả 201 {holdId: h-7, expiresAt}

POST /bookings {holdId: h-7}
  1. Lua: kiểm tra mọi ghế trong holdinfo vẫn = h-7          ← còn là chủ không?
  2. PostgreSQL transaction:
       INSERT booking (hold_id UNIQUE) + INSERT booking_seats (UNIQUE event_id, seat_code
       cho các booking còn hiệu lực)                          ← lưới an toàn cuối cùng
  3. Lua: xóa các key ghế CÓ KIỂM TRA CHỦ, xóa holdinfo, ZREM
```

### 10.4. Những gì có thể hỏng, và vì sao vẫn không bán trùng

| Sự cố | Chuyện gì xảy ra | Vì sao vẫn đúng |
|---|---|---|
| Redis restart, mất dữ liệu | Mọi lượt giữ biến mất, ghế hiện trống | Khách phải giữ lại; phiền nhưng không bán trùng. Booking đã có nằm ở PostgreSQL |
| Failover: node chính chết sau khi trả `OK` cho h-7 nhưng trước khi sao chép (mục 7.3) | u2 giữ được A1 dù u1 cũng tin mình đang giữ | Cả hai cùng confirm: chỉ một `INSERT` vượt qua ràng buộc duy nhất ở bước 2; người kia nhận lỗi rõ ràng |
| Lượt giữ hết hạn **giữa** bước 1 và bước 2 của confirm, u2 kịp giữ A1 | u1 vẫn insert booking (DB chưa có booking nào cho A1) | u1 có vé hợp lệ. u2 đang "giữ" một ghế đã bán; confirm của u2 sẽ bị ràng buộc duy nhất chặn. Muốn trải nghiệm tốt hơn: bước 1 gia hạn TTL thêm vài giây, hoặc lúc giữ kiểm tra cả DB |
| App chết sau bước 2, trước bước 3 | Key giữ ghế còn tới hết TTL | Sơ đồ ghế lấy trạng thái "đã bán" từ DB, ưu tiên hơn "đang giữ" từ Redis; key tự hết hạn |

Đọc cột cuối: **mọi** dòng đều dựa vào ràng buộc trong PostgreSQL ở bước cuối. Redis làm cho giữ ghế **nhanh và tự hết hạn**; PostgreSQL làm cho bán vé **đúng**. Nếu bạn thấy mình muốn bỏ ràng buộc ở DB "vì Redis đã kiểm tra rồi", hãy đọc lại dòng thứ hai.

### 10.5. Phương án đã cân nhắc (đưa vào design doc)

| Phương án | Ưu | Nhược | Kết luận |
|---|---|---|---|
| Chỉ PostgreSQL: bảng `holds` có `expires_at`, `SELECT ... FOR UPDATE`, job dọn định kỳ | Một nguồn sự thật, có transaction | Mỗi lần giữ là một transaction có khóa dòng; lúc flash sale DB thành nút cổ chai; cần job dọn | Hợp lý cho tải vừa phải; **đo trước** rồi mới thêm Redis |
| **Redis key có TTL + ràng buộc ở PostgreSQL** | Giữ ghế cực nhanh, tự hết hạn, nhiều instance dùng chung | Hai nơi lưu, phải nghĩ kỹ các ca hỏng (10.4) | **Chọn cho M3** (theo roadmap) |
| Redis "distributed lock" (Redlock) bảo vệ cả luồng mua | Nghe an toàn | Martin Kleppmann chỉ ra khóa dựa trên thời gian có thể hỏng khi tiến trình bị dừng (GC pause) hoặc đồng hồ lệch; vẫn cần "fencing token" ở nơi lưu cuối | Không dựa vào nó cho tính đúng; dùng ràng buộc ở DB |
| Heap trong bộ nhớ như M0 | Đơn giản, đã có code | Không dùng chung giữa các instance, mất khi restart | Chỉ cho M0 |

### 10.6. Cache trong M3 và M8

| Dữ liệu | Cách cache | TTL | Invalidation |
|---|---|---|---|
| Thông tin sự kiện | Cache-aside, Redis | 5 phút + jitter | Xóa khi người tổ chức sửa |
| Sơ đồ ghế để xem | Cache-aside, single-flight | 1–2 giây | Chỉ TTL |
| Sơ đồ ghế lúc flash sale (M8) | Thêm tầng Caffeine trong mỗi instance | 500 ms | Chỉ TTL |
| Kết quả "sự kiện không tồn tại" | Cache giá trị rỗng | 10 giây | Chỉ TTL |
| Trạng thái ghế khi **giữ, xác nhận** | **Không cache** | — | — |

Ghi chú cho Spring Boot ở M3: `@Cacheable` và `@CacheEvict` (thêm `spring-boot-starter-cache`, `spring-boot-starter-data-redis`) hoạt động qua **proxy** ([G3.04](../gd3-thiet-ke/04-pattern-structural.md)), nên gọi một method `@Cacheable` từ chính class đó (`this.findEvent(...)`) sẽ **không** đi qua cache. Đây là bẫy kinh điển khi mới dùng.

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Quyết định giữ ghế, bán vé dựa trên dữ liệu trong cache | Cache được phép cũ; quyết định thì không | Cache chỉ để xem; quyết định ở nguồn sự thật hoặc thao tác nguyên tử |
| Không đặt TTL "vì đã xóa khi ghi" | Một đường ghi quên xóa là cũ vĩnh viễn | Luôn có TTL làm lưới an toàn |
| Cập nhật DB rồi **ghi đè** cache | Hai người ghi đảo thứ tự, cache sai tới hết TTL (5.2) | Cập nhật DB rồi **xóa** cache |
| Xóa cache **trước** khi cập nhật DB | Reader nạp lại giá trị cũ trong lúc chờ | Cập nhật DB trước, xóa sau |
| `SET` không kèm `EX`/`PX` trên key đã có TTL | TTL bị xóa, key sống mãi (Bài 3 B) | Luôn kèm TTL, hoặc `KEEPTTL` |
| Mọi key cùng một TTL cố định | Hết hạn đồng loạt (avalanche) | TTL + jitter |
| Không chống stampede cho hot key | Một key hết hạn kéo sập DB | Single-flight, khóa, stale-while-revalidate |
| Dùng chung Redis cho cache và giữ ghế với chính sách eviction | Redis xóa key giữ ghế khi đầy bộ nhớ (7.2) | Tách hai Redis; giữ ghế dùng `noeviction` |
| `DEL` key giữ ghế không kiểm tra chủ | Xóa lượt giữ của người khác (Bài 4) | Lua: so holdId rồi mới xóa |
| Dựa vào keyspace notification để nhả ghế ở DB | Thông báo trễ, có thể mất (8.5) | Sorted set làm chỉ mục + job định kỳ |
| `KEYS *` trên production | Chặn toàn bộ Redis | `SCAN` |
| App sập khi Redis sập | Cache là tối ưu, không phải phụ thuộc bắt buộc | Redis lỗi thì đọc thẳng DB (có giới hạn tốc độ), có timeout cho client Redis |

---

## 12. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> So sánh cache-aside, write-through, write-behind. Khi nào dùng cái nào?</summary>

Cache-aside: app đọc cache, miss thì đọc DB rồi nạp cache; ghi thì cập nhật DB rồi xóa cache. Phổ biến nhất, chịu được cache sập, nhưng có cửa sổ dữ liệu cũ. Write-through: ghi đi qua cache và xuống DB đồng bộ; đọc sau ghi luôn mới, đổi lại ghi chậm hơn và cache cả thứ không ai đọc. Write-behind: ghi vào cache, báo thành công, DB được cập nhật sau theo lô; ghi rất nhanh nhưng có thể mất dữ liệu, chỉ dùng cho dữ liệu chấp nhận mất (bộ đếm, thống kê), không bao giờ cho tiền hay booking.

</details>

<details>
<summary><b>Q2.</b> Sau khi cập nhật DB, nên xóa cache hay cập nhật cache? Vì sao?</summary>

Xóa. Cập nhật (ghi đè) có race khi hai người ghi song song: thứ tự ghi cache có thể ngược thứ tự ghi DB, cache giữ giá trị sai tới hết TTL. Xóa là idempotent, không phụ thuộc thứ tự. Xóa vẫn còn khe "stale set" (reader đọc giá trị cũ trước khi writer cập nhật, rồi nạp vào cache sau khi writer đã xóa); giới hạn bằng TTL ngắn, hoặc dùng version hay lease (Facebook memcache) nếu cần chặt hơn.

</details>

<details>
<summary><b>Q3.</b> Cache stampede là gì? Nêu ít nhất ba cách chống.</summary>

Một key được đọc nhiều hết hạn, rất nhiều request cùng miss và cùng tải từ DB trong khoảng thời gian tải lại, có thể làm DB quá tải. Chống: (1) single-flight/khóa: chỉ một request tải, những request khác chờ kết quả; (2) stale-while-revalidate: tiếp tục phục vụ bản cũ trong khi một request làm mới; (3) làm mới trước khi hết hạn (refresh-ahead, hoặc hết hạn sớm có xác suất); (4) với nhiều key cùng hết hạn (avalanche), thêm jitter vào TTL.

</details>

<details>
<summary><b>Q4.</b> Redis xóa key hết hạn thế nào? Key hết hạn có chiếm bộ nhớ không?</summary>

Hai cơ chế. Lười: mỗi khi key bị truy cập, Redis kiểm tra hạn và xóa nếu đã quá, nên client không bao giờ đọc được key hết hạn. Chủ động: một chu kỳ nền (mặc định 10 lần mỗi giây) lấy mẫu ngẫu nhiên các key có TTL, xóa những key đã hết hạn, lặp lại nếu tỉ lệ hết hạn trong mẫu còn cao. Vì vậy key hết hạn mà chưa bị truy cập hay lấy mẫu trúng **vẫn chiếm bộ nhớ** một thời gian ngắn. Đánh đổi: không phải duy trì cấu trúc sắp xếp theo thời điểm hết hạn, chi phí CPU nhỏ và có giới hạn.

</details>

<details>
<summary><b>Q5.</b> Thiết kế giữ ghế 10 phút cho hệ thống bán vé có nhiều instance.</summary>

Mỗi ghế một key Redis `hold:{event}:{seat}` với giá trị là holdId, ghi bằng `SET NX PX 600000` để nguyên tử và tự hết hạn. Giữ nhiều ghế all-or-nothing bằng Lua script. Nhả ghế hoặc xác nhận thì kiểm tra chủ (so holdId) trong Lua trước khi xóa. Chỉ mục hết hạn bằng sorted set nếu cần phản ứng khi hết hạn (hàng chờ). Booking ghi vào PostgreSQL với ràng buộc duy nhất làm lưới an toàn, vì Redis có thể mất lượt giữ khi restart hoặc failover. Tách Redis giữ ghế (noeviction) khỏi Redis cache. Thêm idempotency key cho API giữ ghế.

</details>

<details>
<summary><b>Q6.</b> Cache trong bộ nhớ của app (Caffeine) hay cache phân tán (Redis)?</summary>

Trong bộ nhớ: nhanh nhất (không qua mạng), nhưng mỗi instance một bản (có thể lệch nhau), mất khi restart, tốn RAM của app. Redis: mọi instance thấy cùng dữ liệu, sống qua restart app, nhưng tốn một vòng mạng và thêm một hệ thống cần vận hành. Thường kết hợp hai tầng: Caffeine với TTL rất ngắn phía trước Redis cho hot key, Redis cho phần còn lại. Dữ liệu cần nhất quán giữa các instance (lượt giữ ghế) thì không để ở cache cục bộ.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- Cache đổi **độ tươi** lấy **tốc độ và giảm tải**. Hỏi trước tiên: dữ liệu này được phép cũ bao lâu?
- Từ 90% lên 99% hit ratio, tải xuống DB giảm 10 lần. Theo dõi miss ratio.
- Cache-aside: đọc miss thì nạp; ghi thì cập nhật DB rồi **xóa** cache. Luôn có TTL làm lưới an toàn.
- Stampede: một key hết hạn, nhiều request cùng tải. Chống bằng single-flight, khóa, stale-while-revalidate; avalanche chống bằng TTL + jitter.
- Redis: lệnh chạy tuần tự trên một luồng nên mỗi lệnh nguyên tử; Lua script nguyên tử; replication bất đồng bộ nên có thể mất lệnh đã `OK`.
- Key hết hạn bị xóa **lười** khi truy cập và **chủ động** bằng lấy mẫu định kỳ; client không bao giờ đọc thấy key hết hạn. Heap ở M0 làm phần "lười" theo đúng thứ tự.
- Giữ ghế M3: `SET NX PX` mỗi ghế, Lua cho all-or-nothing và nhả có kiểm tra chủ, sorted set làm chỉ mục hết hạn, **PostgreSQL với ràng buộc duy nhất là nguồn sự thật**.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Công thức độ trễ trung bình theo hit ratio? | `t_c + (1 − h) × t_db` |
| Sau khi ghi DB: xóa hay ghi đè cache? | Xóa |
| Stale set là gì? | Reader nạp giá trị cũ vào cache **sau** khi writer đã xóa |
| `SET k v NX PX 600000` nghĩa là gì? | Chỉ ghi nếu chưa có, hết hạn sau 600.000 ms |
| `TTL` trả `-1` và `-2` nghĩa là gì? | `-1`: có key, không có TTL. `-2`: không có key |
| `SET` không kèm `EX` trên key có TTL thì sao? | TTL bị xóa |
| Hai cơ chế hết hạn của Redis? | Lười khi truy cập; chủ động lấy mẫu định kỳ |
| Vì sao không dùng keyspace notification để nhả ghế? | Phát trễ (khi key thật sự bị xóa), Pub/Sub có thể mất |
| Hash tag `{evt42}` để làm gì? | Các key cùng sự kiện nằm cùng node Cluster, để Lua script đụng được tất cả |
| Vì sao giữ ghế không dùng chung Redis với cache? | Chính sách eviction có thể xóa key giữ ghế |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không làm phần mềm: **"Vì sao trang bán vé đôi khi báo ghế còn trống, nhưng bấm vào lại báo đã có người giữ, và vì sao đó không phải lỗi?"** Nếu bạn dùng được ví dụ "bảng trắng ở quầy lễ tân" và nói được vì sao lễ tân không dựa vào bảng trắng khi giao phòng, bạn đã hiểu bài.

### 13.4. Luyện thêm

- Thêm vào `TtlCache` (Bài 1) một chính sách eviction LRU giới hạn số mục. Gợi ý: `LinkedHashMap` với `accessOrder = true` và ghi đè `removeEldestEntry`.
- Thêm "hạn mềm" vào `TtlCache` để làm stale-while-revalidate: quá hạn mềm thì trả bản cũ và đánh dấu cần làm mới.
- Viết Lua script giữ ghế (Bài 4) thành file và chạy bằng `redis-cli --eval`, thêm `HSET holdinfo` và `ZADD holds` như mục 10.2.

## Đọc thêm

- Tài liệu Redis (redis.io/docs): trang lệnh `SET` (các tùy chọn `NX`, `PX`, `PXAT`, `GET`, `KEEPTTL`), trang `EXPIRE` (mục "How Redis expires keys"), "Key eviction", "Redis persistence", "Scripting with Lua", "Keyspace notifications".
- Rajesh Nishtala và cộng sự, "Scaling Memcache at Facebook", NSDI 2013: lease chống stale set và thundering herd.
- Andrea Vattani, Flavio Chierichetti, Keegan Lowenstein, "Optimal Probabilistic Cache Stampede Prevention", VLDB 2015.
- Martin Kleppmann, "How to do distributed locking" (2016): vì sao không dựa vào khóa Redis cho tính đúng đắn.
- *Designing Data-Intensive Applications* (Martin Kleppmann), chương 5 "Replication": replication bất đồng bộ và mất dữ liệu khi failover.
- AWS Whitepaper / tài liệu "Caching Best Practices" và "Database Caching Strategies Using Redis".
- Thư viện Caffeine (github.com/ben-manes/caffeine): wiki về `expireAfterWrite`, `refreshAfterWrite`.
