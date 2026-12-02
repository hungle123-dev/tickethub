# G9.04 — Rate limiting và resilience

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M7 rate limit, M8 resilience) |
| **Thời lượng** | Đọc 90–110 phút · Luyện tập 2–3 giờ · Áp dụng M8: 1–2 buổi |
| **Cần biết trước** | [G4.12 Idempotency, retry, timeout](../gd4-backend/12-idempotency-retry.md) (**bắt buộc**: backoff, jitter, idempotency key) · [G4.10 Caching với Redis](../gd4-backend/10-caching-redis.md) (lệnh Redis, TTL) · [G0.15 Concurrency](../gd0-nen-tang/15-concurrency.md) (thread pool, `synchronized`, semaphore) · [G9.01 Scale](01-scale.md) (load balancer, nhiều instance) |
| **Dùng cho** | **M7** rate limit cho `POST /holds`, `POST /login` · **M8** adapter cổng thanh toán khi tách Payment service, load test flash sale · M9 game day, chaos |
| **Roadmap** | GĐ9 — "Rate limiting (token bucket, sliding window)" và "Resilience: circuit breaker, bulkhead, retry, fallback" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Mô phỏng bằng tay** năm thuật toán rate limiting (fixed window, sliding log, sliding window counter, token bucket, leaky bucket) trên cùng một dòng thời gian, và chỉ ra chỗ chúng cho kết quả khác nhau.
2. **Viết** một `TokenBucket` test được (thời gian truyền vào), tính được giá trị `Retry-After`.
3. **Giải thích** vì sao rate limit trong RAM của từng instance sai khi chạy nhiều instance, và **thiết kế** bản phân tán bằng Redis (Lua script, fail-open hay fail-closed).
4. **Tính** bằng định luật Little xem một phụ thuộc chậm làm cạn thread pool sau bao nhiêu giây, và chứng minh bằng số vì sao timeout, bulkhead, circuit breaker cứu được hệ thống.
5. **Mô phỏng** máy trạng thái circuit breaker (CLOSED → OPEN → HALF_OPEN) qua một chuỗi lời gọi cụ thể.
6. **Đặt** timeout, retry, circuit breaker, bulkhead, fallback cho adapter cổng thanh toán của TicketHub, có ngân sách thời gian rõ ràng và lý do cho từng con số.

## Bản đồ bài học

```
 1. Bài toán: hai kiểu sập
        │
        ├──► PHẦN A: RATE LIMITING (chặn bớt request từ ngoài)
        │      2. Trực giác ─► 3. Đề chung ─► 4. Fixed window ─► 5. Sliding log
        │      ─► 6. Sliding window counter ─► 7. Token bucket ─► 8. Leaky bucket
        │      ─► 9. So sánh ─► 10. Phân tán với Redis ─► 11. Trả lời client, load shedding
        │
        └──► PHẦN B: RESILIENCE (không để một chỗ hỏng kéo sập cả hệ thống)
               12. Lỗi dây chuyền bằng số ─► 13. Timeout ─► 14. Retry
               ─► 15. Circuit breaker ─► 16. Bulkhead ─► 17. Fallback, backpressure
               ─► 18. Ghép lại cho cổng thanh toán
                         │
 19. Luyện tập ─► 20. Áp dụng TicketHub ─► 21. Sai lầm ─► 22. Phỏng vấn ─► 23. Ôn tập
```

---

## 1. Bài toán: hai kiểu sập trong đêm mở bán

### 1.1. Tình huống

Tối 01/03/2027, **Rock Night** mở bán lúc 20:00. Đến mốc M8, TicketHub đã là một hệ thống web: nhiều instance API sau load balancer, PostgreSQL, Redis, và một **Payment service** tách riêng gọi ra cổng thanh toán bên ngoài.

Trong đêm đó có hai chuyện có thể xảy ra, và mỗi chuyện đủ sức làm sập toàn bộ hệ thống.

**Kiểu sập 1: quá nhiều request từ bên ngoài.** Một khách hàng viết script gửi `POST /holds` 200 lần mỗi giây để "săn" ghế A1. Vài trăm người khác bấm F5 liên tục. Database nhận hàng chục nghìn lệnh ghi mỗi giây, phần lớn là rác. Truy vấn của **mọi người** đều chậm, kể cả những khách cư xử bình thường.

**Kiểu sập 2: một phụ thuộc chậm.** Cổng thanh toán bên ngoài gặp sự cố, thay vì trả lời trong 300 ms thì treo 30 giây mới trả lỗi. Mỗi request xác nhận booking giữ một thread để chờ. Thread cạn dần. Sau vài giây, đến cả `GET /events` (chẳng liên quan gì đến thanh toán) cũng không còn thread để chạy. Một bộ phận hỏng kéo sập cả hệ thống. Hiện tượng này gọi là **lỗi dây chuyền** (cascading failure).

Hai kiểu sập cần hai nhóm công cụ khác nhau:

| Kiểu sập | Nguyên nhân | Nhóm công cụ |
|---|---|---|
| 1 | Tải từ ngoài vào vượt sức chịu | **Rate limiting**, load shedding (Phần A) |
| 2 | Một phụ thuộc bên trong chậm hoặc hỏng | **Resilience**: timeout, retry, circuit breaker, bulkhead, fallback (Phần B) |

### 1.2. Cách ngây thơ và vì sao nó hỏng

**Ngây thơ 1: "Thêm máy là xong."** Script của kẻ săn ghế gửi bao nhiêu cũng được, chi phí của hắn gần bằng 0, còn chi phí của bạn tăng theo số máy. Hơn nữa, nút thắt thật thường là **database** và **ghế nóng** (ghế A1 chỉ có một), không phải số instance API. Thêm máy API chỉ dồn thêm tải vào database.

**Ngây thơ 2: "Cổng thanh toán chậm thì cứ chờ, rồi nó sẽ trả lời."** Mục 12 sẽ tính cho bạn thấy: với 50 request thanh toán mỗi giây và cổng treo 30 giây, bạn cần 1.500 thread chỉ để chờ. Thread pool 200 cạn sau khoảng 3 giây.

**Ngây thơ 3: "Lỗi thì thử lại."** Khi cổng đang quá tải, mỗi lần thử lại là thêm một request đập vào nó. Mỗi tầng thử 3 lần, qua 3 tầng, là gấp 27 lần tải đúng lúc nó yếu nhất. Mục 14 có số liệu.

> 💬 **Nói thật:** ở M0 (CLI một người dùng) bạn chưa cần gì trong bài này. Rate limit xuất hiện ở M7 (roadmap ghi rõ "rate limit"), các pattern resilience xuất hiện ở M8 khi tách Payment service. Bạn học bây giờ để khi tới đó hiểu **vì sao** từng tham số có giá trị như vậy, thay vì chép cấu hình từ mạng.

---

# PHẦN A — RATE LIMITING

## 2. Trực giác: người soát vé ở cửa

Hình dung cửa vào một sân vận động. Ban tổ chức dặn người soát vé: **"Mỗi cửa chỉ cho tối đa 4 người qua trong 10 giây"**, để bên trong không bị chen lấn.

Có nhiều cách để người soát vé thực hiện lời dặn này:

- Nhìn đồng hồ treo tường, cứ hết mỗi khung 10 giây (0–10, 10–20...) thì **xóa sổ đếm về 0**. (Fixed window)
- Ghi lại **giờ của từng người** đã qua; mỗi lần có người mới thì đếm xem bao nhiêu người qua trong 10 giây vừa rồi. (Sliding log)
- Chỉ nhớ hai con số: số người khung trước và khung này, rồi **ước lượng**. (Sliding window counter)
- Cầm một xấp **thẻ vào cửa**, tối đa 4 thẻ, cứ 2,5 giây được phát thêm 1 thẻ. Ai đến lấy được thẻ thì qua. (Token bucket)
- Cho mọi người **xếp hàng** trong một hành lang chứa được 3 người, và cứ 2,5 giây mở cửa cho đúng 1 người. (Leaky bucket)

Cả năm cách đều "giới hạn 4 người / 10 giây", nhưng cho kết quả **khác nhau** với cùng một dòng người. Phần A đi qua từng cách trên cùng một dòng thời gian để bạn thấy khác ở đâu.

**Định nghĩa.** **Rate limiting** (giới hạn tốc độ) là chặn bớt request khi một **chủ thể** (khách hàng, IP, API key) gửi vượt **hạn mức** trong một khoảng thời gian. Request bị chặn được trả về ngay với mã HTTP **429 Too Many Requests** (định nghĩa trong RFC 6585), thường kèm header **`Retry-After`** cho biết nên thử lại sau bao nhiêu giây.

Ba thứ cần chọn cho mỗi rate limit:

| Thứ cần chọn | Ví dụ trong TicketHub |
|---|---|
| **Khóa** (giới hạn theo ai) | `customerId`, địa chỉ IP, API key của đối tác |
| **Hạn mức** | 4 request / 10 giây cho `POST /holds` |
| **Thuật toán** | Một trong năm cách ở trên |

---

## 3. Đề chung cho mọi thuật toán

Khách `u1` gửi `POST /holds` vào các thời điểm sau (giây, tính từ 20:00:00). Hạn mức: **4 request / 10 giây**.

```
 t (giây):  1        9.0 9.3 9.6 9.9 │10.1 10.4 10.7 11.0      14         19.5 │ 21
            ●         ●   ●   ●   ●  │ ●    ●    ●    ●         ●           ●  │ ●
 ───────────┼────────────────────────┼───────────────────────────────────────────┼────►
            0                        10                                          20
```

12 request. Chú ý chùm 8 request dày đặc quanh mốc 10 giây: đây là kiểu "bấm liên tục lúc mở bán". Bạn sẽ thấy mỗi thuật toán xử lý chùm này rất khác nhau.

(Mọi bảng trong Phần A được tính bằng một chương trình mô phỏng nhỏ và đối chiếu lại bằng tay.)

---

## 4. Fixed window (cửa sổ cố định)

### 4.1. Cách làm

Chia thời gian thành các khung cố định: [0, 10), [10, 20), [20, 30)... Mỗi khung có một bộ đếm bắt đầu từ 0. Request đến: nếu bộ đếm của khung hiện tại < 4 thì cho qua và tăng đếm; ngược lại thì từ chối.

Số khung = `floor(t / 10)`. Bộ nhớ: **một số nguyên cho mỗi khóa**.

### 4.2. Mô phỏng

| t | Khung | Đếm trước | Kết quả | Đếm sau |
|---|---|---|---|---|
| 1 | 0 | 0 | ✅ | 1 |
| 9.0 | 0 | 1 | ✅ | 2 |
| 9.3 | 0 | 2 | ✅ | 3 |
| 9.6 | 0 | 3 | ✅ | 4 |
| 9.9 | 0 | 4 | ❌ | 4 |
| **10.1** | **1** | **0** ← khung mới, đếm về 0 | ✅ | 1 |
| 10.4 | 1 | 1 | ✅ | 2 |
| 10.7 | 1 | 2 | ✅ | 3 |
| 11.0 | 1 | 3 | ✅ | 4 |
| 14 | 1 | 4 | ❌ | 4 |
| 19.5 | 1 | 4 | ❌ | 4 |
| 21 | 2 | 0 | ✅ | 1 |

Cho qua 9, từ chối 3.

### 4.3. Lỗ hổng ở biên khung

Nhìn khoảng từ 9.0 đến 11.0: **7 request được cho qua trong 2 giây**, trong khi hạn mức là 4 trong 10 giây. Xét cửa sổ 10 giây (1, 11], có 8 request được qua, **gấp đôi** hạn mức.

```
         khung 0 (đếm tới 4)  │  khung 1 (đếm lại từ 0)
     ... ● ● ● ●              │ ● ● ● ●
         9.0 ──────────────── 10 ────────── 11.0
              4 request    +     4 request  = 8 request trong ~2 giây
```

Lý do: bộ đếm **quên sạch** ngay khi qua mốc 10. Kẻ săn ghế chỉ cần canh gửi dồn ngay trước và ngay sau mốc là được gấp đôi hạn mức. Trường hợp xấu nhất, fixed window cho qua **2 × hạn mức** trong một khoảng ngắn.

Ngược lại, ở t = 14 và 19.5, khách bị từ chối dù 10 giây gần nhất của họ đã thưa đi. Fixed window vừa quá dễ dãi ở biên, vừa quá khắt khe trong lòng khung.

| Ưu | Nhược |
|---|---|
| Đơn giản nhất, 1 số nguyên mỗi khóa | Cho qua tới 2 × hạn mức ở biên khung |
| Trên Redis chỉ cần `INCR` + hết hạn | Khách bị chặn phải chờ đến hết khung, dù đã dừng gửi từ lâu |

---

## 5. Sliding log (nhật ký trượt)

### 5.1. Cách làm

Với mỗi khóa, lưu **thời điểm của từng request đã được cho qua**. Request mới đến lúc `t`:

1. Xóa mọi mốc `≤ t − 10` (đã trượt ra khỏi cửa sổ 10 giây).
2. Nếu số mốc còn lại < 4 thì cho qua và ghi thêm `t`; ngược lại thì từ chối.

Cửa sổ ở đây **trượt theo từng request**: luôn là "10 giây ngay trước lúc này", không có biên cố định.

### 5.2. Mô phỏng

| t | Xóa mốc ≤ t − 10 | Nhật ký trước khi quyết | Số mốc | Kết quả | Nhật ký sau |
|---|---|---|---|---|---|
| 1 | — | [] | 0 | ✅ | [1] |
| 9.0 | — | [1] | 1 | ✅ | [1, 9.0] |
| 9.3 | — | [1, 9.0] | 2 | ✅ | [1, 9.0, 9.3] |
| 9.6 | — | [1, 9.0, 9.3] | 3 | ✅ | [1, 9.0, 9.3, 9.6] |
| 9.9 | ≤ −0.1: không có | [1, 9.0, 9.3, 9.6] | 4 | ❌ | không đổi |
| 10.1 | ≤ 0.1: không có | [1, 9.0, 9.3, 9.6] | 4 | ❌ | không đổi |
| 10.4 | ≤ 0.4: không có | như trên | 4 | ❌ | |
| 10.7 | ≤ 0.7: không có | như trên | 4 | ❌ | |
| **11.0** | ≤ 1.0: **xóa 1** | [9.0, 9.3, 9.6] | 3 | ✅ | [9.0, 9.3, 9.6, 11.0] |
| 14 | ≤ 4: không có | [9.0, 9.3, 9.6, 11.0] | 4 | ❌ | |
| 19.5 | ≤ 9.5: **xóa 9.0, 9.3** | [9.6, 11.0] | 2 | ✅ | [9.6, 11.0, 19.5] |
| 21 | ≤ 11: **xóa 9.6, 11.0** | [19.5] | 1 | ✅ | [19.5, 21] |

Cho qua 7, từ chối 5. Bạn có thể kiểm tra: **trong bất kỳ khoảng 10 giây nào, không bao giờ có quá 4 request được qua**. Đây là thuật toán **chính xác**.

> Ghi chú: có biến thể ghi cả request **bị từ chối** vào nhật ký. Biến thể đó trừng phạt khách cứ gửi liên tục (càng gửi càng bị chặn lâu), nhưng tốn bộ nhớ hơn. Bảng trên dùng biến thể chỉ ghi request được qua.

### 5.3. Cái giá: bộ nhớ

Mỗi khóa phải lưu tới `hạn mức` mốc thời gian. Với hạn mức nhỏ (4 / 10 giây) thì không sao. Nhưng thử API của đối tác với hạn mức **1.000 request / phút** và 10.000 đối tác: tới 10.000 × 1.000 = 10 triệu mốc thời gian. Mỗi mốc trong Redis sorted set tốn vài chục byte (nhiều hơn 8 byte của một con số, vì có cấu trúc dữ liệu bao quanh), tức hàng trăm MB chỉ cho rate limit.

| Ưu | Nhược |
|---|---|
| Chính xác tuyệt đối, không có lỗ hổng biên | Bộ nhớ O(hạn mức) cho mỗi khóa |
| | Mỗi request phải dọn các mốc cũ |

---

## 6. Sliding window counter (bộ đếm cửa sổ trượt)

### 6.1. Ý tưởng

Lấy cái rẻ của fixed window (chỉ lưu số đếm) cộng cái mượt của sliding log (cửa sổ trượt). Ta chỉ nhớ hai con số: **số request được qua ở khung trước** (`prev`) và **ở khung hiện tại** (`cur`). Rồi **giả định** request của khung trước rải đều trong khung đó, để ước lượng có bao nhiêu cái còn nằm trong cửa sổ 10 giây gần nhất.

```
          khung trước (prev = 4)            khung hiện tại (cur)
   |──────────────────────────────|──────────────────────────────|
   0                              10        t=14                 20
                  |◄──────── cửa sổ 10 giây trượt ────────►|
                  4                                        14
   Phần khung trước còn nằm trong cửa sổ: từ 4 đến 10 = 6 giây = 60% khung
   Ước lượng = prev × 60% + cur
```

Công thức, với `elapsed` là số giây đã trôi qua trong khung hiện tại:

```
ước lượng = prev × (1 − elapsed / 10) + cur
cho qua nếu  ước lượng + 1 ≤ 4      (cộng 1 là tính cả request đang xét)
```

### 6.2. Mô phỏng

| t | Khung | prev | Trọng số `1 − elapsed/10` | cur trước | Ước lượng | +1 ≤ 4? | Kết quả |
|---|---|---|---|---|---|---|---|
| 1 | 0 | 0 | 0,90 | 0 | 0 | có | ✅ cur=1 |
| 9.0 | 0 | 0 | 0,10 | 1 | 1 | có | ✅ cur=2 |
| 9.3 | 0 | 0 | 0,07 | 2 | 2 | có | ✅ cur=3 |
| 9.6 | 0 | 0 | 0,04 | 3 | 3 | có | ✅ cur=4 |
| 9.9 | 0 | 0 | 0,01 | 4 | 4 | không | ❌ |
| 10.1 | 1 | **4** | 0,99 | 0 | 3,96 | không | ❌ |
| 10.4 | 1 | 4 | 0,96 | 0 | 3,84 | không | ❌ |
| 10.7 | 1 | 4 | 0,93 | 0 | 3,72 | không | ❌ |
| 11.0 | 1 | 4 | 0,90 | 0 | 3,60 | không | ❌ |
| 14 | 1 | 4 | 0,60 | 0 | 2,40 | có | ✅ cur=1 |
| 19.5 | 1 | 4 | 0,05 | 1 | 1,20 | có | ✅ cur=2 |
| 21 | 2 | **2** | 0,90 | 0 | 1,80 | có | ✅ cur=1 |

Cho qua 7, từ chối 5. Chùm request ở biên khung bị chặn như sliding log, không còn lỗ hổng "gấp đôi".

### 6.3. Sai số đến từ giả định "rải đều"

So với sliding log, kết quả khác nhau ở hai chỗ:

- **t = 11.0: counter từ chối, nhưng lẽ ra nên cho qua.** Trong (1, 11] chỉ có 3 request được qua (9.0, 9.3, 9.6), vì request lúc 1 đã trượt ra ngoài. Nhưng counter giả định 4 request của khung trước **rải đều** trong [0, 10), nên nghĩ vẫn còn 3,6 request trong cửa sổ. Thực tế 3 trong 4 request dồn vào cuối khung, chỉ 1 request ở đầu khung. Giả định sai, và lần này nó làm counter **khắt khe hơn** cần thiết.
- **t = 14: counter cho qua.** Ở đây không mâu thuẫn: theo lịch sử của chính counter (request 11.0 đã bị từ chối), trong (4, 14] chỉ có 9.0, 9.3, 9.6 được qua, nên cho qua là đúng. Hai thuật toán đã khác lịch sử từ t = 11, nên đừng so từng dòng một cách máy móc.

Nếu request của khung trước dồn vào **giữa hoặc cuối** khung thì counter đánh giá thấp chúng; dồn vào **đầu** khung thì đánh giá cao. Sai số có thể theo cả hai chiều, nhưng bị chặn trong phạm vi số request của khung trước. Với lưu lượng thật của nhiều người dùng, sai số này nhỏ. Cloudflare đã mô tả trên blog kỹ thuật của họ việc dùng chính cách xấp xỉ này cho rate limiting ở quy mô rất lớn.

| Ưu | Nhược |
|---|---|
| 2 số nguyên mỗi khóa (rẻ như fixed window) | Xấp xỉ, giả định request rải đều trong khung trước |
| Không có lỗ hổng gấp đôi ở biên | Khó giải thích chính xác cho khách "vì sao tôi bị chặn" |

> ✅ **Tự kiểm tra 6:** hạn mức 4 / 10 giây. Khung trước có `prev = 4`, khung này `cur = 1`. Một request đến lúc elapsed = 2,5 giây. Cho qua không?
> <details><summary>Đáp án</summary>Ước lượng = 4 × (1 − 2,5/10) + 1 = 4 × 0,75 + 1 = 4,0. Cộng request đang xét thành 5 > 4, nên <b>từ chối</b>. Đến elapsed = 5 giây: 4 × 0,5 + 1 = 3, cộng 1 thành 4 ≤ 4, cho qua.</details>

---

## 7. Token bucket (xô token)

### 7.1. Cách làm

Mỗi khóa có một cái xô:

- Xô chứa tối đa **B token** (capacity, sức chứa). Lúc đầu xô đầy.
- Token được **nạp đều r token mỗi giây** (refill rate), nhưng không vượt quá B.
- Mỗi request lấy 1 token. Không còn token nguyên nào thì từ chối.

Để giới hạn "trung bình 4 request / 10 giây", ta chọn **r = 0,4 token/giây**. Còn **B = 4** là độ "bùng nổ" cho phép: khách đã im lặng lâu thì được gửi liền một mạch 4 request.

Điểm hay trong cài đặt: **không cần thread nào đi nạp token**. Mỗi lần có request, ta tính bù số token lẽ ra đã được nạp từ lần trước:

```
tokens = min(B, tokens + (t − t_lần_trước) × r)
```

Bộ nhớ: **2 số mỗi khóa** (số token và thời điểm nạp gần nhất).

### 7.2. Mô phỏng (B = 4, r = 0,4/giây, xô đầy lúc t = 0)

| t | Token trước | Nạp thêm `(t − t_trước) × 0,4` | Sau khi nạp (≤ 4) | Kết quả | Token sau |
|---|---|---|---|---|---|
| 1 | 4,00 | 0,4 | 4,00 (chạm trần) | ✅ | 3,00 |
| 9.0 | 3,00 | 8 × 0,4 = 3,2 | 6,2 → **4,00** | ✅ | 3,00 |
| 9.3 | 3,00 | 0,12 | 3,12 | ✅ | 2,12 |
| 9.6 | 2,12 | 0,12 | 2,24 | ✅ | 1,24 |
| 9.9 | 1,24 | 0,12 | 1,36 | ✅ | 0,36 |
| 10.1 | 0,36 | 0,08 | 0,44 | ❌ | 0,44 |
| 10.4 | 0,44 | 0,12 | 0,56 | ❌ | 0,56 |
| 10.7 | 0,56 | 0,12 | 0,68 | ❌ | 0,68 |
| 11.0 | 0,68 | 0,12 | 0,80 | ❌ | 0,80 |
| 14 | 0,80 | 1,2 | 2,00 | ✅ | 1,00 |
| 19.5 | 1,00 | 2,2 | 3,20 | ✅ | 2,20 |
| 21 | 2,20 | 0,6 | 2,80 | ✅ | 1,80 |

Cho qua 8, từ chối 4.

Hai điều đáng chú ý:

- **Request lúc 9.9 được qua**, trong khi sliding log từ chối nó. Lý do: từ t = 1 đến 9.0, xô đã nạp đầy lại. Token bucket "thưởng" cho khách đã im lặng. Trong cửa sổ (−0,1; 9,9] có 5 request được qua, nhiều hơn 4.
- Chính xác hơn, token bucket đảm bảo: **trong mọi khoảng dài T giây, số request được qua ≤ B + r × T**. Với T = 10: ≤ 4 + 0,4 × 10 = 8. Nó giới hạn **tốc độ trung bình** chặt, nhưng cho phép **bùng nổ ngắn** tới B.

Đó là lý do token bucket phổ biến cho API hướng người dùng: hành vi người thật vốn theo chùm (mở trang thì gọi 3–4 API cùng lúc, rồi đọc một lúc). Phạt chùm ngắn là làm phiền người dùng thật.

### 7.3. Tính `Retry-After`

Lúc 10.1 khách bị từ chối, xô còn 0,44 token. Thiếu 1 − 0,44 = 0,56 token. Với tốc độ 0,4 token/giây, cần 0,56 / 0,4 = **1,4 giây** nữa. Header `Retry-After` nhận số giây nguyên, nên trả `Retry-After: 2` (làm tròn lên, để khách không thử lại quá sớm rồi lại bị chặn).

Fixed window ở cùng thời điểm thì phải bảo khách chờ đến hết khung (giây 20), tức gần 10 giây. Token bucket cho câu trả lời chính xác và công bằng hơn.

### 7.4. Cài đặt trong Java

```java
import java.time.Duration;

/**
 * Token bucket: chứa tối đa {@code capacity} token, nạp đều {@code tokensPerSecond} token mỗi
 * giây. Mỗi request lấy 1 token; hết token thì bị từ chối.
 *
 * <p>Thời gian được truyền vào (nanos) thay vì gọi {@code System.nanoTime()} bên trong, để test
 * "tua" thời gian được, cùng tinh thần với {@code Clock} trong TicketHub.
 */
final class TokenBucket {
  private static final double NANOS_PER_SECOND = 1_000_000_000.0;

  private final double capacity;
  private final double tokensPerNano;
  private double tokens;
  private long lastRefillNanos;

  TokenBucket(int capacity, double tokensPerSecond, long nowNanos) {
    if (capacity < 1 || tokensPerSecond <= 0) {
      throw new IllegalArgumentException("capacity >= 1 và tokensPerSecond > 0");
    }
    this.capacity = capacity;
    this.tokensPerNano = tokensPerSecond / NANOS_PER_SECOND;
    this.tokens = capacity; // xô đầy lúc khởi tạo
    this.lastRefillNanos = nowNanos;
  }

  /** Thử lấy 1 token. Trả về true nếu request được đi tiếp. */
  synchronized boolean tryAcquire(long nowNanos) {
    refill(nowNanos);
    if (tokens >= 1) {
      tokens -= 1;
      return true;
    }
    return false;
  }

  /** Còn bao lâu nữa mới có đủ 1 token (dùng cho header Retry-After). */
  synchronized Duration timeUntilNextToken(long nowNanos) {
    refill(nowNanos);
    if (tokens >= 1) {
      return Duration.ZERO;
    }
    return Duration.ofNanos((long) Math.ceil((1 - tokens) / tokensPerNano));
  }

  synchronized double availableTokens(long nowNanos) {
    refill(nowNanos);
    return tokens;
  }

  private void refill(long nowNanos) {
    long elapsed = nowNanos - lastRefillNanos;
    if (elapsed <= 0) {
      return; // thời gian không lùi; gọi hai lần cùng thời điểm thì không nạp thêm
    }
    tokens = Math.min(capacity, tokens + elapsed * tokensPerNano);
    lastRefillNanos = nowNanos;
  }
}
```

Chạy lớp này trên dòng thời gian ở mục 3 (`new TokenBucket(4, 0.4, 0)`, đổi giây sang nanos) cho ra đúng cột "Kết quả" và "Token sau" của bảng 7.2, và `timeUntilNextToken` lúc 10.1 trả về `PT1.4S` (1,4 giây).

Ba chi tiết thiết kế:

- **`synchronized`**: hai thread cùng gọi `tryAcquire` cho cùng một khách có thể cùng thấy `tokens = 1` rồi cùng trừ, cho qua 2 request với 1 token. Đây là lỗi check-then-act kinh điển ([G0.15](../gd0-nen-tang/15-concurrency.md)). Khóa nằm trên từng xô (không phải khóa toàn cục) nên các khách khác nhau không chặn nhau.
- **`elapsed <= 0` thì bỏ qua**: nếu thời gian truyền vào lùi lại (hai thread đọc đồng hồ lệch nhau một chút), ta không nạp âm.
- **`double` cho số token**: số token lẻ (0,44) là chuyện bình thường. Sai số dấu phẩy động ở đây không đáng kể vì mỗi lần nạp đều bị kẹp bởi `min(capacity, ...)`.

> ✅ **Tự kiểm tra 7:** xô B = 10, r = 1/giây, đang đầy. Khách gửi 15 request cùng lúc ở t = 0, rồi 1 request ở t = 3. Bao nhiêu request được qua?
> <details><summary>Đáp án</summary>Ở t = 0: 10 request đầu lấy hết 10 token, 5 request sau bị từ chối. Ở t = 3: nạp 3 token, request được qua (còn 2). Tổng 11 request qua.</details>

---

## 8. Leaky bucket (xô rò)

### 8.1. Cách làm

Hình dung một cái xô thủng đáy: nước (request) đổ vào ở tốc độ bất kỳ, nhưng **chỉ rò ra ở một tốc độ cố định**. Xô đầy thì nước tràn ra ngoài (request bị từ chối).

Cài đặt phổ biến là một **hàng đợi có giới hạn** và một bộ xử lý lấy request ra với nhịp đều:

- Hàng đợi chứa tối đa **3** request đang chờ.
- Cứ **2,5 giây** xử lý xong 1 request (tốc độ rò 0,4/giây, khớp hạn mức 4/10 giây).

### 8.2. Mô phỏng

| Thời điểm | Sự kiện | Hàng đợi sau sự kiện |
|---|---|---|
| 1 | Request 1 đến, bộ xử lý rảnh → **xử lý ngay**, xong lúc 3,5 | [] |
| 9.0 | Request 9.0 đến, bộ xử lý rảnh → xử lý ngay, xong lúc 11,5 | [] |
| 9.3 | Bộ xử lý bận → **vào hàng** | [9.3] |
| 9.6 | Vào hàng | [9.3, 9.6] |
| 9.9 | Vào hàng | [9.3, 9.6, 9.9] ← **đầy** |
| 10.1, 10.4, 10.7, 11.0 | Hàng đầy → **từ chối** cả 4 | [9.3, 9.6, 9.9] |
| 11.5 | Xong request 9.0 → lấy 9.3 ra xử lý, xong lúc 14,0 | [9.6, 9.9] |
| 14.0 | Xong 9.3 → lấy 9.6, xong lúc 16,5. Cùng lúc request 14 đến → vào hàng | [9.9, 14] |
| 16.5 | Lấy 9.9, xong lúc 19,0 | [14] |
| 19.0 | Lấy 14, xong lúc 21,5 | [] |
| 19.5 | Vào hàng | [19.5] |
| 21 | Vào hàng | [19.5, 21] |
| 21.5 | Lấy 19.5, xong lúc 24,0 | [21] |
| 24.0 | Lấy 21, xong lúc 26,5 | [] |

Bảng thời gian chờ:

| Request | Bắt đầu xử lý | Phải chờ |
|---|---|---|
| 1 | 1,0 | 0 |
| 9.0 | 9,0 | 0 |
| 9.3 | 11,5 | 2,2 giây |
| 9.6 | 14,0 | 4,4 giây |
| 9.9 | 16,5 | **6,6 giây** |
| 14 | 19,0 | 5,0 giây |
| 19.5 | 21,5 | 2,0 giây |
| 21 | 24,0 | 3,0 giây |

Nhận 8, từ chối 4. Nhìn cột "Bắt đầu xử lý" từ 9,0 trở đi: 9,0 → 11,5 → 14,0 → 16,5 → 19,0 → 21,5 → 24,0, **cách đều đúng 2,5 giây**. Đầu ra hoàn toàn đều, bất kể đầu vào dồn cục thế nào.

### 8.3. Khi nào dùng?

Cái giá là **độ trễ**: request 9.9 phải chờ 6,6 giây. Với khách đang bấm "giữ ghế", chờ 6,6 giây rồi mới biết kết quả là trải nghiệm tệ. Vì vậy leaky bucket dạng hàng đợi **ít dùng cho API hướng người dùng**, mà hợp với **chiều đi ra**, khi bạn phải tôn trọng giới hạn của bên khác:

- Cổng thanh toán cho phép tối đa 100 giao dịch/giây theo hợp đồng → đưa lời gọi thanh toán qua hàng đợi rò đều 100/giây.
- Nhà cung cấp SMS chỉ nhận 50 tin/giây → worker gửi SMS đọc hàng đợi với nhịp đó.

Một sự thật về công cụ thật: module `limit_req` của nginx dùng phương pháp leaky bucket (tài liệu của nginx ghi rõ như vậy). Tham số `burst` của nó chính là kích thước hàng đợi, còn `nodelay` cho phép xử lý ngay các request trong burst thay vì dàn đều; lúc đó hành vi gần với token bucket.

> Ghi chú: còn có cách hiểu leaky bucket "dạng đồng hồ đo" (meter): không có hàng đợi, chỉ có mực nước giảm đều và mỗi request cộng 1 vào mực nước; vượt mức thì từ chối. Dạng này về toán học **tương đương token bucket** (mực nước = B − số token). Khi đọc tài liệu, để ý tác giả đang nói dạng nào.

---

## 9. So sánh năm thuật toán

### 9.1. Trên cùng dòng thời gian

| t | Fixed window | Sliding log | Sliding counter | Token bucket | Leaky bucket (hàng đợi) |
|---|---|---|---|---|---|
| 1 | ✅ | ✅ | ✅ | ✅ | ✅ ngay |
| 9.0 | ✅ | ✅ | ✅ | ✅ | ✅ ngay |
| 9.3 | ✅ | ✅ | ✅ | ✅ | ✅ chờ 2,2s |
| 9.6 | ✅ | ✅ | ✅ | ✅ | ✅ chờ 4,4s |
| 9.9 | ❌ | ❌ | ❌ | ✅ | ✅ chờ 6,6s |
| 10.1 | ✅ | ❌ | ❌ | ❌ | ❌ |
| 10.4 | ✅ | ❌ | ❌ | ❌ | ❌ |
| 10.7 | ✅ | ❌ | ❌ | ❌ | ❌ |
| 11.0 | ✅ | ✅ | ❌ | ❌ | ❌ |
| 14 | ❌ | ❌ | ✅ | ✅ | ✅ chờ 5,0s |
| 19.5 | ❌ | ✅ | ✅ | ✅ | ✅ chờ 2,0s |
| 21 | ✅ | ✅ | ✅ | ✅ | ✅ chờ 3,0s |
| **Tổng qua** | 9 | 7 | 7 | 8 | 8 (có trễ) |

### 9.2. Bảng chọn

| Thuật toán | Bộ nhớ mỗi khóa | Chính xác | Cho bùng nổ | Hợp với |
|---|---|---|---|---|
| Fixed window | 1 số | Kém ở biên (tới 2×) | Có, ngoài ý muốn | Hạn mức thô theo ngày/giờ (ví dụ "1.000 SMS/ngày") |
| Sliding log | O(hạn mức) | Chính xác | Không | Hạn mức nhỏ cần chính xác, như `POST /login` 5 lần / 15 phút |
| Sliding counter | 2 số | Xấp xỉ tốt | Không | Hạn mức lớn, nhiều khóa, cần rẻ |
| **Token bucket** | 2 số | Chính xác theo định nghĩa của nó | **Có, tới B** | API hướng người dùng (lựa chọn mặc định) |
| Leaky bucket | Hàng đợi | Đầu ra đều tuyệt đối | Không (dàn đều) | Gọi ra bên thứ ba có giới hạn cứng |

> ✅ **Tự kiểm tra 9:** endpoint `POST /login` cần chặn dò mật khẩu: tối đa 5 lần sai mỗi 15 phút mỗi tài khoản. Bạn chọn thuật toán nào, vì sao không chọn fixed window?
> <details><summary>Đáp án</summary>Sliding log: hạn mức nhỏ (5 mốc mỗi tài khoản, rẻ) mà cần chính xác. Fixed window cho kẻ tấn công thử 5 lần cuối khung và 5 lần đầu khung kế tiếp, tức 10 lần trong vài giây. Token bucket với B = 5 cũng tạm ổn nhưng "hồi" dần 1 lượt mỗi 3 phút, kém chặt hơn so với ngữ nghĩa "5 lần / 15 phút".</details>

---

## 10. Rate limiting phân tán với Redis

### 10.1. Vì sao bộ đếm trong RAM sai khi có nhiều instance

Đến M8, TicketHub chạy 3 instance API sau load balancer kiểu round-robin (chia lần lượt). Mỗi instance có một `TokenBucket` trong RAM của nó, B = 4.

```
                    ┌──► Instance 1  (xô riêng: 4 token) ── cho qua 4
 u1 gửi 12 request ─┼──► Instance 2  (xô riêng: 4 token) ── cho qua 4
 (round-robin)      └──► Instance 3  (xô riêng: 4 token) ── cho qua 4
                                                        tổng: 12 request qua
```

Hạn mức thật trở thành **4 × số instance**. Tệ hơn, nó thay đổi mỗi khi autoscaling thêm bớt máy. Bạn cần **một bộ đếm dùng chung**. Hai chỗ đặt phổ biến:

- **API gateway** đứng trước mọi instance (nginx, Kong, gateway của cloud). Đơn giản, không đụng code. Nhưng gateway thường chỉ biết IP hoặc header, khó áp luật theo nghiệp vụ.
- **Redis dùng chung** ([G4.10](../gd4-backend/10-caching-redis.md)), app gọi trước khi xử lý. Linh hoạt theo nghiệp vụ, đổi lại mỗi request tốn thêm một vòng mạng tới Redis (thường dưới 1 ms trong cùng datacenter).

### 10.2. Fixed window trên Redis, và cái bẫy không nguyên khối

Cách "hiển nhiên":

```
INCR   rl:holds:u1:2           ← khóa gồm số khung (ở đây khung 2)
EXPIRE rl:holds:u1:2 10        ← chỉ đặt khi INCR trả về 1
```

Nếu app chết **giữa** hai lệnh (sau `INCR`, trước `EXPIRE`), khóa tồn tại mãi không hết hạn. Với khóa có số khung trong tên thì chỉ phí bộ nhớ. Nhưng nếu khóa **không** có số khung (nhiều người viết `rl:holds:u1` rồi trông vào `EXPIRE` để reset), khách `u1` bị chặn **vĩnh viễn** sau khi đếm đủ 4.

Cách sửa: gửi cả logic thành **một Lua script**. Redis chạy script **nguyên khối** (atomic): trong lúc script chạy, không lệnh nào khác chen vào.

```lua
-- KEYS[1] = khóa bộ đếm, ARGV[1] = độ dài khung (mili giây)
local n = redis.call('INCR', KEYS[1])
if n == 1 then
  redis.call('PEXPIRE', KEYS[1], ARGV[1])
end
return n
```

App so kết quả trả về với hạn mức: `n ≤ 4` thì cho qua.

### 10.3. Token bucket trên Redis

```lua
-- KEYS[1] = khóa xô, ví dụ "rl:holds:u1"
-- ARGV[1] = capacity, ARGV[2] = token mỗi giây, ARGV[3] = now (mili giây)
local capacity = tonumber(ARGV[1])
local rate     = tonumber(ARGV[2])
local now      = tonumber(ARGV[3])

local state  = redis.call('HMGET', KEYS[1], 'tokens', 'ts')
local tokens = tonumber(state[1]) or capacity   -- chưa có khóa: xô đầy
local ts     = tonumber(state[2]) or now

local elapsed = math.max(0, now - ts)
tokens = math.min(capacity, tokens + elapsed * rate / 1000)

local allowed = 0
if tokens >= 1 then
  tokens = tokens - 1
  allowed = 1
end

redis.call('HSET', KEYS[1], 'tokens', tokens, 'ts', now)
-- sau capacity/rate giây không ai gọi thì xô chắc chắn đã đầy lại: cho khóa tự biến mất
redis.call('PEXPIRE', KEYS[1], math.ceil(capacity / rate * 1000))
return allowed
```

Đọc từng phần:

- `HMGET` trả về `false` cho trường chưa có; `tonumber(false)` cho `nil`, nên `or capacity` xử lý được khách mới. Phần còn lại đúng là logic của lớp Java ở mục 7.4, chỉ khác chỗ lưu trạng thái.
- `PEXPIRE` để khóa của khách không quay lại tự biến mất. Không có dòng này, mỗi khách từng ghé để lại một khóa vĩnh viễn trong Redis.
- **`now` do app truyền vào.** Nếu đồng hồ các instance lệch nhau vài trăm mili giây, khách có thể được lợi hoặc bị thiệt chút ít; `math.max(0, ...)` chặn trường hợp thời gian lùi. Muốn tránh hẳn thì lấy giờ ngay trong Redis bằng `redis.call('TIME')` (các bản Redis hiện đại cho phép gọi lệnh này trong script).

Cách chạy thử bằng `redis-cli` khi bạn có Redis (ví dụ chạy bằng Docker ở [G6.01](../gd6-devops/01-docker.md)):

```bash
redis-cli EVAL "$(cat bucket.lua)" 1 rl:holds:u1 4 0.4 1000
# (integer) 1    ← được qua
```

Cú pháp là `EVAL <script> <số khóa> <các khóa...> <các tham số...>`. Trong ứng dụng thật, bạn nạp script một lần (`SCRIPT LOAD`) rồi gọi bằng `EVALSHA` để khỏi gửi lại nội dung script mỗi lần. Thư viện client như Lettuce hay Redisson có sẵn hỗ trợ cho việc này; Redisson còn có sẵn `RRateLimiter`.

### 10.4. Sliding log trên Redis

Dùng **sorted set**: mỗi phần tử là một request, điểm (score) là thời điểm. Trong một Lua script:

```
ZREMRANGEBYSCORE key -inf (now - window)   ← xóa mốc đã trượt ra ngoài
ZCARD key                                  ← đếm mốc còn lại
nếu < hạn mức: ZADD key now <request-id>   ← ghi mốc mới (member phải duy nhất)
PEXPIRE key window
```

Member phải duy nhất (dùng request ID), vì hai request trong cùng một mili giây có cùng score; nếu dùng chính thời điểm làm member thì `ZADD` lần hai chỉ ghi đè, đếm thiếu.

### 10.5. Redis chết thì sao: fail-open hay fail-closed?

Rate limiter giờ là một phụ thuộc. Redis không trả lời thì app làm gì?

| Chính sách | Hành vi | Hợp với |
|---|---|---|
| **Fail-open** (mở) | Cho request qua như không có rate limit | Rate limit để chống lạm dụng nhẹ; ưu tiên khách vẫn mua được vé |
| **Fail-closed** (đóng) | Từ chối mọi request | Rate limit là hàng rào bảo mật (chống dò mật khẩu ở `POST /login`) |

Cách hay dùng: gọi Redis với **timeout rất ngắn** (vài chục mili giây); lỗi thì rơi về **rate limit cục bộ** trong RAM với hạn mức chia theo số instance (ví dụ 4 / 3, làm tròn thành 1–2 mỗi instance). Không chính xác, nhưng tốt hơn không có gì và tốt hơn chặn tất cả. Quan trọng nhất: **ghi quyết định này vào ADR**, vì đây là đánh đổi giữa sẵn sàng và an toàn ([G9.03](03-cap-consistency.md)).

> ✅ **Tự kiểm tra 10:** vì sao không thể làm rate limit phân tán bằng cách "mỗi instance `GET` số đếm, nếu < 4 thì `INCR`"?
> <details><summary>Đáp án</summary>Hai instance cùng <code>GET</code> thấy 3, cùng thấy &lt; 4, cùng <code>INCR</code>: cho qua 5 request. Đây là check-then-act qua mạng. Phải dùng thao tác nguyên khối: <code>INCR</code> trước rồi so kết quả, hoặc Lua script.</details>

---

## 11. Trả lời client, chọn khóa, và load shedding

### 11.1. Phản hồi khi bị chặn

```http
HTTP/1.1 429 Too Many Requests
Retry-After: 2
Content-Type: application/problem+json

{"type": "https://tickethub.example/errors/rate-limited",
 "title": "Bạn thao tác quá nhanh",
 "detail": "Vui lòng thử lại sau 2 giây."}
```

- **429**, không phải 503: 429 nói "**bạn** gửi quá nhiều", 503 nói "**tôi** đang quá tải". Client xử lý hai mã này khác nhau.
- `Retry-After` tính như mục 7.3. Client tử tế (kể cả frontend của bạn) dựa vào nó để chờ.
- Nhiều API công khai còn trả các header báo hạn mức còn lại, thường đặt tên kiểu `X-RateLimit-Limit`, `X-RateLimit-Remaining`. IETF đang chuẩn hóa nhóm header `RateLimit` nhưng vẫn ở dạng bản nháp, nên hãy chọn một quy ước và ghi vào tài liệu API ([G4.01](../gd4-backend/01-rest-api.md)).

### 11.2. Chọn khóa

| Khóa | Ưu | Nhược |
|---|---|---|
| IP | Có ngay, chặn được cả khách chưa đăng nhập | Nhiều người chung một IP (mạng công ty, NAT của nhà mạng di động) bị chặn oan; kẻ tấn công đổi IP dễ dàng |
| `customerId` | Đúng người, công bằng | Chỉ có sau khi đăng nhập |
| API key | Hợp cho đối tác tích hợp | Không áp dụng cho khách lẻ |

TicketHub kết hợp: IP cho endpoint chưa đăng nhập (`POST /login`, `GET /events`), `customerId` cho endpoint đã đăng nhập (`POST /holds`). Và **hạn mức khác nhau cho endpoint khác nhau**: đọc rộng rãi, ghi chặt, đăng nhập rất chặt.

### 11.3. Load shedding: khi chính hệ thống quá tải

Rate limit bảo vệ khỏi **một khách** gửi quá nhiều. Nhưng nếu 500.000 khách **mỗi người đều gửi hợp lệ**, tổng tải vẫn vượt sức hệ thống. Lúc đó cần **load shedding** (bỏ bớt tải): hệ thống tự đo tình trạng của mình (độ dài hàng đợi, CPU, số request đang xử lý) và chủ động từ chối nhanh một phần request bằng **503**, để phần còn lại vẫn được phục vụ tốt.

Vì sao từ chối nhanh lại tốt hơn cố phục vụ hết? Vì một request chờ 30 giây rồi timeout vẫn tốn tài nguyên suốt 30 giây đó, và khách đằng nào cũng thấy lỗi. Từ chối trong 1 ms thì tài nguyên được dành cho request có cơ hội thành công.

Load shedding nên **ưu tiên**: giữ luồng xác nhận booking (tiền sắp về), bỏ trước luồng tìm kiếm, gợi ý. **Waiting room** (phòng chờ ảo) cho sự kiện hot là dạng load shedding thân thiện nhất: thay vì từ chối, xếp khách vào hàng và cho vào với tốc độ hệ thống chịu được. [G9.06](06-uoc-luong-luyen-de.md) tính tốc độ đó bằng số.

---

# PHẦN B — RESILIENCE

**Resilience** (khả năng chống chịu) là khả năng của hệ thống tiếp tục phục vụ, có thể ở mức giảm bớt, khi một phần của nó hoặc một phụ thuộc bên ngoài bị lỗi.

## 12. Lỗi dây chuyền, tính bằng số

### 12.1. Định luật Little

Có một công thức đơn giản giúp bạn tính chính xác chuyện thread cạn:

```
số việc đang xử lý đồng thời  =  tốc độ việc đến  ×  thời gian mỗi việc nằm trong hệ thống
              L               =         λ         ×               W
```

Đây là **định luật Little** (Little's law). Ví dụ đời thường: một quán phở mỗi phút có 2 khách vào, mỗi khách ngồi 15 phút. Trung bình trong quán có 2 × 15 = 30 khách. Quán có 20 ghế thì chắc chắn sẽ có người đứng chờ.

### 12.2. Đêm Rock Night, cổng thanh toán treo

Giả định một instance API của TicketHub:

- Thread pool web 200 thread (Spring Boot dùng Tomcat có mặc định `server.tomcat.threads.max = 200`).
- 550 request/giây "thường" (xem sự kiện, xem ghế, giữ ghế), mỗi cái mất 0,1 giây.
- 50 request/giây xác nhận booking, mỗi cái gọi cổng thanh toán, bình thường mất 0,5 giây.

**Lúc bình thường**, theo định luật Little:

```
thread cho request thường   = 550 × 0,1 = 55
thread cho xác nhận booking =  50 × 0,5 = 25
tổng                        = 80 / 200      ← thoải mái
```

**20:03, cổng thanh toán treo 30 giây mỗi lời gọi, và không có timeout:**

```
thread cần cho xác nhận = 50 × 30 = 1.500   ← vượt xa 200
```

Thread bị chiếm thêm với tốc độ 50 thread mỗi giây. Phần dư sau khi trừ request thường là 200 − 55 = 145 thread, nên sau khoảng **145 / 50 ≈ 2,9 giây**, pool cạn. Từ đó, `GET /events` cũng phải xếp hàng chờ thread, rồi timeout. **Cả hệ thống sập trong 3 giây**, vì một phụ thuộc mà chỉ 1/12 số request dùng tới.

```
thread đang dùng
 200 ┤                    ███████████████  ← cạn: mọi endpoint đều chết
 150 ┤              ██████
 100 ┤        ██████
  80 ┤████████
     └──┬─────┬─────┬─────┬─────►  giây kể từ lúc cổng treo
        0     1     2     3
```

Phần còn lại của Phần B là các công cụ để không rơi vào tình huống này. Mỗi công cụ sẽ được kiểm tra lại bằng chính phép tính trên.

---

## 13. Timeout: luôn luôn có

### 13.1. Vì sao "không timeout" là lỗi

Nhiều thư viện mạng mặc định **chờ vô hạn**. Không đặt timeout nghĩa là bạn đồng ý để một thread bị giữ mãi mãi nếu bên kia không trả lời. Mục 12 cho thấy hậu quả.

Với timeout 2 giây, tính lại:

```
thread cho xác nhận = 50 × 2 = 100
tổng                = 55 + 100 = 155 / 200     ← vẫn sống, dù chật
```

Khách xác nhận booking nhận lỗi sau 2 giây, nhưng khách xem sự kiện vẫn được phục vụ. Timeout biến "sập toàn bộ" thành "một tính năng lỗi".

### 13.2. Hai loại timeout

| Loại | Đo cái gì | Giá trị điển hình |
|---|---|---|
| **Connect timeout** | Thời gian mở kết nối TCP (bắt tay 3 bước, [G0.16](../gd0-nen-tang/16-mang-may-tinh.md)) | Ngắn: 0,5–1 giây. Mở kết nối lâu thường nghĩa là máy kia không tồn tại hoặc mạng hỏng |
| **Read timeout** (hay request timeout) | Thời gian chờ phản hồi sau khi đã gửi | Dựa theo độ trễ thật của phụ thuộc |

Trong Java chuẩn (`java.net.http.HttpClient`), trích đoạn (`holdId`, `body` là biến của adapter):

```java
HttpClient client = HttpClient.newBuilder()
    .connectTimeout(Duration.ofMillis(500))    // mở kết nối
    .build();

HttpRequest request = HttpRequest.newBuilder(URI.create("https://pay.example/charges"))
    .timeout(Duration.ofSeconds(2))            // chờ phản hồi; quá hạn thì ném HttpTimeoutException
    .header("Idempotency-Key", holdId)
    .POST(HttpRequest.BodyPublishers.ofString(body))
    .build();
```

Đừng quên các phụ thuộc khác: database, Redis client, và cả **thời gian chờ lấy kết nối từ pool** (HikariCP có `connectionTimeout` cho việc này), vì pool cạn cũng là một kiểu treo.

### 13.3. Chọn con số: p99 và ngân sách thời gian

**Bước 1, đo phụ thuộc.** Giả sử cổng thanh toán lúc khỏe có p50 = 300 ms, p99 = 800 ms (p99 nghĩa là 99% lời gọi xong trong 800 ms, xem [G7.04](../gd7-giam-sat/04-slo.md)). Timeout nên lớn hơn p99 một chút để không cắt nhầm lời gọi bình thường, ví dụ **1,2 giây**. Đặt 300 ms thì khoảng một nửa lời gọi bình thường bị cắt (vì p50 = 300 ms); đặt 30 giây thì quay về mục 12.

**Bước 2, ngân sách của cả request.** Khách bấm "Thanh toán" và frontend chờ tối đa 3 giây. Trong 3 giây đó còn có: đọc hold từ DB, ghi booking, mạng tới client. Lời gọi con **không thể** có timeout lớn hơn ngân sách của request cha. Đặt timeout 10 giây cho lời gọi con trong một request cha 3 giây là vô nghĩa: client đã bỏ đi từ lâu, còn server vẫn chờ.

**Bước 3, truyền hạn chót xuống (deadline propagation).** Hệ thống nhiều tầng nên truyền "còn lại bao nhiêu thời gian" xuống tầng dưới. gRPC có sẵn cơ chế deadline cho việc này. Với HTTP, bạn tự truyền qua header và mỗi tầng tính `timeout = min(timeout_riêng, deadline − now)`.

---

## 14. Retry: thử lại có kỷ luật

Phần kỹ thuật chi tiết (lỗi nào nên thử lại, công thức backoff, mô phỏng jitter) đã có ở [G4.12](../gd4-backend/12-idempotency-retry.md). Ở đây ta xem retry ở **tầm hệ thống**, nơi nó có thể cứu bạn hoặc giết bạn.

### 14.1. Bốn luật nhắc lại

1. Chỉ thử lại lỗi **tạm thời**: timeout, mất kết nối, 503, 429 (theo `Retry-After`). Không thử lại 400, 401, 409: thử bao nhiêu lần cũng ra lỗi đó.
2. Chỉ thử lại thao tác **idempotent**, hoặc có **idempotency key**. Thanh toán thuộc loại hai.
3. **Exponential backoff + jitter**: chờ tăng dần (100 ms, 200 ms, 400 ms...), cộng ngẫu nhiên để các client không thử lại cùng lúc.
4. **Giới hạn** số lần thử, và mọi lần thử phải nằm trong ngân sách thời gian.

### 14.2. Khuếch đại retry qua nhiều tầng

```
 Client ──► API ──► Payment service ──► cổng thanh toán (đang hỏng)
  3 lần     3 lần       3 lần
```

Nếu mỗi tầng thử tối đa 3 lần (1 lần đầu + 2 lần thử lại), một cú bấm của khách sinh ra tới **3 × 3 × 3 = 27** lời gọi tới cổng thanh toán đang hấp hối. 1.000 khách thành 27.000 lời gọi. Bạn tự tay biến sự cố nhỏ thành sự cố lớn.

Cách sửa: **chỉ retry ở một tầng** (thường là tầng gần phụ thuộc nhất, ở đây là Payment service); các tầng trên không retry. Và dùng **retry budget**: thử lại tối đa, ví dụ, 10% tổng số request trong mỗi khoảng thời gian; vượt ngân sách thì thôi thử lại. Khi phụ thuộc chết hẳn, retry budget giữ tải ở mức tối đa 1,1 lần thay vì 3 lần.

### 14.3. Retry cộng timeout giữa lúc sự cố: tính lại mục 12

Cấu hình trông có vẻ hợp lý: timeout 2 giây, thử lại 2 lần (tổng 3 lần thử), backoff 200 ms rồi 400 ms. Lúc cổng treo, mỗi request xác nhận giữ thread tới:

```
2 + 0,2 + 2 + 0,4 + 2 = 6,6 giây
thread cho xác nhận = 50 × 6,6 = 330
tổng                = 55 + 330 = 385 / 200    ← SẬP lại
```

Retry làm mất tác dụng của timeout. Khi phụ thuộc **chết hẳn** (không phải chập chờn), thử lại chỉ có hại. Ta cần một cơ chế nhận ra "nó chết hẳn rồi" và **ngừng gọi**. Đó là circuit breaker.

### 14.4. Riêng với thanh toán: timeout không có nghĩa là thất bại

Khi lời gọi `charge` bị timeout, bạn **không biết** tiền đã bị trừ hay chưa: có thể cổng đã trừ xong, chỉ là phản hồi bị mất trên đường về. Hai sai lầm đối xứng:

- Coi là thất bại rồi nhả ghế: khách mất tiền mà không có vé.
- Thử lại không có idempotency key: khách bị trừ tiền hai lần.

Cách đúng: gửi **idempotency key** (ví dụ `holdId`) với mọi lần gọi; timeout thì **hỏi lại trạng thái** bằng chính key đó, hoặc thử lại với cùng key (cổng thấy key đã xử lý thì trả kết quả cũ, không trừ lần nữa). [G9.05](05-pattern-phan-tan.md) đưa kịch bản này vào saga.

---

## 15. Circuit breaker (cầu dao)

### 15.1. Trực giác: aptomat trong nhà

Nhà bạn có aptomat (cầu dao tự động). Khi một thiết bị chập điện, aptomat **ngắt** ngay, để dây điện không cháy. Sau khi sửa, bạn **bật lại thử**: nếu vẫn chập thì nó lại ngắt, nếu ổn thì điện chạy bình thường.

Circuit breaker trong phần mềm làm y hệt với một phụ thuộc:

- Phụ thuộc lỗi nhiều → **ngắt**: mọi lời gọi bị từ chối **ngay lập tức**, không tốn thread, không tốn thời gian chờ timeout, và phụ thuộc được nghỉ để hồi phục.
- Sau một khoảng chờ → **thử** vài lời gọi.
- Thử ổn → **đóng** lại, hoạt động bình thường. Thử vẫn lỗi → ngắt tiếp.

(Tên gọi theo nghĩa mạch điện: mạch **đóng** (closed) là điện chạy qua, tức lời gọi được đi; mạch **mở** (open) là ngắt.)

### 15.2. Máy trạng thái

```
                 tỉ lệ lỗi trong cửa sổ ≥ ngưỡng
   ┌────────┐ ─────────────────────────────────────► ┌────────┐
   │ CLOSED │                                         │  OPEN  │ từ chối ngay mọi lời gọi
   │ gọi    │ ◄──────────┐                            └────────┘
   │ bình   │            │ các lời gọi thử                │  ▲
   │ thường │            │ đạt (lỗi < ngưỡng)             │  │ lời gọi thử vẫn lỗi
   └────────┘            │                     hết thời   │  │ (≥ ngưỡng)
                         │                     gian chờ   ▼  │
                         │                          ┌───────────┐
                         └──────────────────────────│ HALF_OPEN │ cho đúng N lời gọi thử
                                                    └───────────┘
```

Đây là **State pattern** ([G3.05](../gd3-thiet-ke/05-pattern-behavioral.md)): cùng lời gọi `call()`, hành vi khác nhau tùy trạng thái. Giống máy trạng thái của ghế (`AVAILABLE → HELD → BOOKED`), mọi chuyển trạng thái đều có điều kiện rõ ràng.

### 15.3. Mô phỏng từng bước

Cấu hình (nhỏ cho dễ theo dõi):

- Cửa sổ trượt: **4 lời gọi gần nhất**. Chỉ đánh giá khi cửa sổ đã đủ 4.
- Ngưỡng lỗi: **≥ 50%**.
- Thời gian chờ ở OPEN: **10 giây**.
- Số lời gọi thử ở HALF_OPEN: **2**.

Cửa sổ ghi `OK` hoặc `F` (lỗi).

| # | t (s) | Trạng thái trước | Chuyện gì xảy ra | Cửa sổ sau | Trạng thái sau |
|---|---|---|---|---|---|
| 1 | 0 | CLOSED | Gọi cổng: OK | [OK] | CLOSED (chưa đủ 4, chưa đánh giá) |
| 2 | 1 | CLOSED | Gọi cổng: **lỗi** (timeout) | [OK, F] | CLOSED |
| 3 | 2 | CLOSED | Gọi cổng: OK | [OK, F, OK] | CLOSED |
| 4 | 3 | CLOSED | Gọi cổng: OK | [OK, F, OK, OK] | CLOSED (1/4 = 25% < 50%) |
| 5 | 4 | CLOSED | Gọi cổng: **lỗi**. Cửa sổ trượt, bỏ #1 | [F, OK, OK, F] | **OPEN** (2/4 = 50% ≥ 50%), mở tới t = 14 |
| 6 | 5 | OPEN | **Từ chối ngay**, không gọi cổng (chưa tới 14) | — | OPEN |
| 7 | 9 | OPEN | Từ chối ngay | — | OPEN |
| 8 | 15 | OPEN → **HALF_OPEN** | Đã qua t = 14 nên chuyển HALF_OPEN; đây là lời gọi thử 1/2: **lỗi** | thử: 1 lỗi | HALF_OPEN |
| 9 | 16 | HALF_OPEN | Lời gọi thử 2/2: OK. Đủ 2 lời gọi thử, tỉ lệ lỗi 1/2 = 50% ≥ 50% | — | **OPEN** lại, tới t = 26 |
| 10 | 20 | OPEN | Từ chối ngay | — | OPEN |
| 11 | 27 | OPEN → HALF_OPEN | Lời gọi thử 1/2: OK | thử: 0 lỗi | HALF_OPEN |
| 12 | 28 | HALF_OPEN | Lời gọi thử 2/2: OK. Tỉ lệ lỗi 0% | — | **CLOSED**, cửa sổ làm mới |
| 13 | 29 | CLOSED | Gọi cổng: OK | [OK] | CLOSED |

(Bảng này là kết quả chạy thật của lớp `CircuitBreaker` trong lời giải Bài 3, mục 19.)

Nhìn lại tác dụng: trong khoảng 4–27 giây, cổng thanh toán chỉ nhận **2** lời gọi (#8, #9) thay vì mọi lời gọi. Các lời gọi bị từ chối trả lỗi gần như tức thì, nên thread được giải phóng ngay. Áp vào mục 12: lúc OPEN, thread cho xác nhận ≈ 0, tổng ≈ 55 / 200.

Ba chi tiết hay bị bỏ qua:

- **Chuyển sang HALF_OPEN là "lười"** trong bản cài đặt này: chỉ xảy ra khi có lời gọi đến sau thời gian chờ (#8 lúc 15, không phải đúng lúc 14). Resilience4j mặc định cũng chuyển theo cách này, và có tùy chọn bật chuyển tự động theo giờ.
- **Ở HALF_OPEN, lời gọi vượt quá số suất thử bị từ chối**: nếu 100 request đến cùng lúc sau khi hết thời gian chờ, chỉ 2 cái được thử, 98 cái bị từ chối. Không thì HALF_OPEN chẳng khác gì CLOSED, và cổng vừa hồi phục lại bị đập sập.
- **Cần số lời gọi tối thiểu** trước khi đánh giá. Nếu không, 1 lời gọi lỗi đầu tiên (1/1 = 100%) đã mở cầu dao.

### 15.4. "Lỗi" gồm những gì?

- Exception và timeout: có.
- Phản hồi **chậm**: nên tính. Resilience4j có ngưỡng "slow call" riêng: lời gọi lâu hơn X giây bị tính là chậm, tỉ lệ chậm vượt ngưỡng thì mở cầu dao, kể cả khi các lời gọi đó vẫn thành công. Cổng thanh toán trả lời đúng nhưng sau 1,9 giây (timeout 2 giây) vẫn đang làm hại bạn.
- **Lỗi nghiệp vụ** (thẻ bị từ chối, 402, 400): **không** tính. Khách nhập sai số thẻ không có nghĩa là cổng hỏng. Nếu tính, vài khách hết tiền liên tiếp sẽ ngắt thanh toán của tất cả mọi người.

> ✅ **Tự kiểm tra 15:** cũng cấu hình trên. Bắt đầu CLOSED, cửa sổ rỗng. Chuỗi kết quả: F, F, OK, OK, F. Cầu dao mở ở lời gọi thứ mấy?
> <details><summary>Đáp án</summary>Sau lời gọi 4: [F, F, OK, OK], 2/4 = 50% ≥ 50%, <b>mở ngay ở lời gọi thứ 4</b>, dù lời gọi 3 và 4 đều thành công. Lời gọi 5 bị từ chối, không tới cổng. Bài học: đánh giá dựa trên cả cửa sổ, không phải lời gọi gần nhất.</details>

---

## 16. Bulkhead (vách ngăn)

### 16.1. Trực giác

Thân tàu thủy được chia thành nhiều **khoang kín** bằng vách ngăn (bulkhead). Thủng một khoang thì nước chỉ tràn vào khoang đó, tàu vẫn nổi.

Trong phần mềm: **chia tài nguyên** (thread, connection) thành các khoang riêng cho từng phụ thuộc. Phụ thuộc nào treo thì chỉ ăn hết khoang của nó.

### 16.2. Tính lại với bulkhead

Cho lời gọi thanh toán một khoang tối đa **30 lời gọi đồng thời**. Lời gọi thứ 31 bị từ chối ngay.

```
Lúc cổng treo, có timeout 2 giây, có bulkhead 30:
thread cho xác nhận  ≤ 30            (bulkhead chặn trần)
tổng                 ≤ 55 + 30 = 85 / 200   ← endpoint khác gần như không bị ảnh hưởng
```

So sánh các phương án ở mục 12–16:

| Phương án | Thread dùng lúc cổng treo | Hệ thống |
|---|---|---|
| Không gì cả | cần 55 + 1.500 | Sập sau ~2,9 giây |
| Timeout 2s | 155 | Sống, chật |
| Timeout 2s + retry 2 lần | 385 | **Sập** |
| Timeout 2s + bulkhead 30 | ≤ 85 | Sống khỏe |
| + circuit breaker đã OPEN | ≈ 55 | Sống khỏe, cổng được nghỉ |

### 16.3. Hai kiểu cài đặt

- **Semaphore bulkhead**: một `Semaphore` đếm số lời gọi đang chạy, gọi trên chính thread của request. Rẻ, đơn giản.

  ```java
  private final Semaphore paymentSlots = new Semaphore(30);

  PaymentResult charge(ChargeRequest req) {
    if (!paymentSlots.tryAcquire()) {       // không chờ: hết suất thì từ chối ngay
      throw new PaymentUnavailableException("bulkhead full");
    }
    try {
      return gateway.charge(req);
    } finally {
      paymentSlots.release();               // LUÔN trả suất, kể cả khi lỗi
    }
  }
  ```

  (Trích đoạn: `ChargeRequest`, `PaymentResult`, `PaymentUnavailableException`, `gateway` là các kiểu giả định của Payment service.)

- **Thread pool bulkhead**: lời gọi chạy trên một thread pool riêng có kích thước giới hạn và hàng đợi giới hạn. Cách ly mạnh hơn (thread của request có thể bỏ đi khi hết thời gian chờ), nhưng tốn thêm thread và chi phí chuyển ngữ cảnh.

Resilience4j có cả hai (`Bulkhead` và `ThreadPoolBulkhead`). Một connection pool riêng cho từng database cũng là một dạng bulkhead.

---

## 17. Fallback và backpressure

### 17.1. Fallback: kế hoạch B, và giới hạn của nó

**Fallback** (phương án dự phòng) là thứ trả về khi lời gọi chính thất bại hoặc bị circuit breaker / bulkhead từ chối. Nói thật: fallback hay cho **đọc**, nhưng rất hạn chế cho **ghi tiền**.

| Tính năng | Fallback hợp lý |
|---|---|
| Gợi ý ghế đẹp (dịch vụ gợi ý lỗi) | Bỏ phần gợi ý, để khách tự chọn trên sơ đồ |
| Danh sách sự kiện (DB đọc chậm) | Trả bản cache cũ vài phút, ghi chú "cập nhật lúc 20:01" |
| Số ghế còn trống trên trang chủ | Hiển thị "còn vé" thay vì con số chính xác |
| **Thanh toán** | **Không thể giả** "thanh toán thành công". Ba lựa chọn thật: (1) cổng dự phòng nếu có hợp đồng với cổng thứ hai; (2) báo lỗi rõ ràng "cổng thanh toán đang bận, ghế của bạn vẫn được giữ đến 20:13, vui lòng thử lại" và **không** nhả ghế; (3) nhận yêu cầu vào hàng đợi, xử lý sau, báo "đang xử lý" (lúc đó phải lo hold có thể hết hạn trong lúc chờ) |

Fallback cũng có thể hỏng. Fallback gọi sang một dịch vụ khác cũng cần timeout. Và fallback ít khi được chạy, nên hay có lỗi không ai biết: phải **test** nó, ví dụ bằng game day ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)).

### 17.2. Backpressure

**Backpressure** (áp lực ngược) là người anh em của bulkhead ở luồng bất đồng bộ: hàng đợi phải có **giới hạn**. Hàng đợi không giới hạn chỉ dời lỗi đi chỗ khác: thay vì từ chối request, bạn nhét chúng vào RAM tới khi hết bộ nhớ (`OutOfMemoryError`), và request ở cuối hàng đã quá hạn từ lâu khi tới lượt. Hàng đầy thì từ chối, hoặc bảo bên gửi chậm lại (prefetch của RabbitMQ ở [G4.11](../gd4-backend/11-message-queue.md) là một dạng như vậy: consumer chỉ nhận thêm message khi còn sức xử lý).

---

## 18. Ghép lại cho cổng thanh toán

### 18.1. Thứ tự các lớp bảo vệ

```
 request xác nhận
   │
   ▼
 Retry (ngoài cùng, tối đa 2 lần thử, chỉ lỗi tạm thời, cùng idempotency key)
   │
   ▼
 Circuit breaker (OPEN thì từ chối ngay; retry thấy lỗi "không được phép" thì KHÔNG thử lại)
   │
   ▼
 Bulkhead (tối đa 30 lời gọi đồng thời)
   │
   ▼
 Timeout (1,2 giây)
   │
   ▼
 cổng thanh toán
```

Vì sao thứ tự này:

- **Timeout trong cùng**: mỗi lần thử đều bị giới hạn thời gian.
- **Circuit breaker ngoài bulkhead**: lúc cầu dao mở thì từ chối trước khi chiếm suất bulkhead.
- **Retry ngoài circuit breaker**: mỗi lần thử lại đều đi qua cầu dao, nên được tính vào thống kê, và lúc cầu dao mở thì lần thử lại bị chặn ngay. Phải cấu hình retry **không thử lại** khi lỗi là "cầu dao đang mở", nếu không retry chỉ đang lãng phí.

Resilience4j khi dùng annotation trên Spring Boot có thứ tự mặc định `Retry ( CircuitBreaker ( RateLimiter ( TimeLimiter ( Bulkhead ( hàm của bạn ) ) ) ) )`: Retry ngoài cùng, Bulkhead trong cùng, khớp với tinh thần trên.

### 18.2. Ngân sách thời gian, kiểm tra bằng số

Request xác nhận có ngân sách **3 giây**. Cổng có p99 = 800 ms.

```
lần thử 1: timeout 1,2s
backoff:   200 ms + jitter (≤ 200 ms)                 → tệ nhất 0,4s
lần thử 2: timeout 1,2s
tổng tệ nhất cho thanh toán = 1,2 + 0,4 + 1,2 = 2,8 giây
```

2,8 giây chỉ còn 0,2 giây cho phần việc còn lại (đọc hold, ghi booking). Chật. Hai lựa chọn: giảm timeout xuống 1 giây (tổng 2,4 giây, còn 0,6 giây, nhưng sát p99 hơn), hoặc **không retry đồng bộ** mà trả "đang xử lý" và để job nền hỏi lại trạng thái. Không có đáp án đúng duy nhất; quan trọng là bạn **cộng được** và ghi lý do vào ADR.

### 18.3. Cấu hình Resilience4j minh họa

```yaml
resilience4j:
  circuitbreaker:
    instances:
      payment:
        sliding-window-type: COUNT_BASED
        sliding-window-size: 20
        minimum-number-of-calls: 10
        failure-rate-threshold: 50
        slow-call-duration-threshold: 1s
        slow-call-rate-threshold: 50
        wait-duration-in-open-state: 30s
        permitted-number-of-calls-in-half-open-state: 3
  retry:
    instances:
      payment:
        max-attempts: 2            # tính cả lần gọi đầu
        wait-duration: 200ms
  bulkhead:
    instances:
      payment:
        max-concurrent-calls: 30
        max-wait-duration: 0       # hết suất thì từ chối ngay
```

```java
@Retry(name = "payment")
@CircuitBreaker(name = "payment", fallbackMethod = "paymentUnavailable")
@Bulkhead(name = "payment")
public PaymentResult charge(HoldId holdId, Money amount) { ... }
```

Tên thuộc tính theo tài liệu Resilience4j cho Spring Boot. Khi làm thật, đối chiếu lại với đúng phiên bản bạn dùng, và theo dõi trạng thái cầu dao trên dashboard qua Micrometer ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)).

---

## 19. Luyện tập

Viết code vào thư mục nháp ngoài repo, chạy bằng `java TenFile.java` (không cần Maven).

### Bài 1: mô phỏng tay bốn thuật toán

Hạn mức **3 request / 6 giây**. Request đến lúc: **0, 1, 2, 5, 6, 7, 11, 12**. Với mỗi thuật toán, ghi ✅/❌ cho từng request:

(a) Fixed window, khung [0,6), [6,12), [12,18).
(b) Sliding log (chỉ ghi request được qua; xóa mốc ≤ t − 6).
(c) Sliding window counter.
(d) Token bucket, B = 3, r = 0,5 token/giây, xô đầy lúc t = 0.

<details>
<summary>Đáp án Bài 1</summary>

| t | (a) Fixed | (b) Log | (c) Counter | (d) Token (token sau) |
|---|---|---|---|---|
| 0 | ✅ | ✅ | ✅ | ✅ (2,0) |
| 1 | ✅ | ✅ | ✅ | ✅ (1,5) |
| 2 | ✅ | ✅ | ✅ | ✅ (1,0) |
| 5 | ❌ khung 0 đã đủ 3 | ❌ [0, 1, 2] đủ 3 | ❌ ước lượng 3, cộng 1 = 4 > 3 | ✅ (1,0 + 1,5 = 2,5 → 1,5) |
| 6 | ✅ khung mới | ✅ mốc 0 trượt ra (0 ≤ 6 − 6) | ❌ khung 1: 3 × 1,0 + 0 = 3, cộng 1 = 4 > 3 | ✅ (1,0) |
| 7 | ✅ | ✅ mốc 1 trượt ra | ❌ 3 × 5/6 = 2,5, cộng 1 = 3,5 > 3 | ✅ (0,5) |
| 11 | ✅ | ✅ log [6, 7, 11] | ✅ 3 × 1/6 = 0,5, cộng 1 = 1,5 | ✅ (0,5 + 2 = 2,5 → 1,5) |
| 12 | ✅ khung mới | ✅ log [7, 11, 12] | ✅ khung 2: prev = 1, ước lượng 1, cộng 1 = 2 | ✅ (1,0) |

Nhận xét: token bucket cho qua hết vì nhịp trung bình (8 request / 12 giây ≈ 0,67/giây) chỉ nhỉnh hơn r = 0,5 một chút và B = 3 hấp thụ được phần chênh. Sliding counter khắt khe nhất ở t = 6 và 7, vì nó giả định 3 request của khung 0 rải đều, trong khi thực tế chúng dồn ở đầu khung (0, 1, 2) và đã trượt ra gần hết. (Bảng đã được kiểm tra bằng chương trình mô phỏng.)

</details>

### Bài 2: test cho `TokenBucket`

Dùng lớp ở mục 7.4. Viết `main` (hoặc test JUnit) kiểm tra:

| Tình huống | Mong đợi |
|---|---|
| B = 3, r = 1/giây; gọi `tryAcquire(0)` 4 lần | `true, true, true, false` |
| Gọi tiếp `tryAcquire(1 giây)` | `true` |
| Gọi tiếp `tryAcquire(1 giây)` lần nữa | `false` (cùng thời điểm, không nạp thêm) |
| Gọi `tryAcquire(100 giây)` | `true`, và `availableTokens` còn `2.0` (chạm trần 3 rồi trừ 1) |
| Timeline mục 3 với B = 4, r = 0,4 | Đúng cột kết quả bảng 7.2; `timeUntilNextToken` lúc 10.1 là 1.400 ms |

<details>
<summary>🔑 Lời giải Bài 2</summary>

```java
import java.util.ArrayList;
import java.util.List;

public class TokenBucketCheck {
  static long sec(double s) {
    return Math.round(s * 1_000_000_000L);
  }

  static void check(boolean cond, String msg) {
    if (!cond) {
      throw new AssertionError(msg);
    }
    System.out.println("PASS " + msg);
  }

  public static void main(String[] args) {
    TokenBucket bucket = new TokenBucket(3, 1.0, 0);
    List<Boolean> results = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      results.add(bucket.tryAcquire(0));
    }
    check(results.equals(List.of(true, true, true, false)), "burst 3 rồi chặn");
    check(bucket.tryAcquire(sec(1)), "sau 1 giây có 1 token");
    check(!bucket.tryAcquire(sec(1)), "cùng thời điểm không nạp thêm");
    check(bucket.tryAcquire(sec(100)), "nghỉ lâu thì có token");
    check(bucket.availableTokens(sec(100)) == 2.0, "không vượt trần");

    TokenBucket b = new TokenBucket(4, 0.4, 0);
    for (double t : new double[] {1, 9.0, 9.3, 9.6, 9.9}) {
      check(b.tryAcquire(sec(t)), "qua lúc " + t);
    }
    check(!b.tryAcquire(sec(10.1)), "chặn lúc 10.1");
    check(b.timeUntilNextToken(sec(10.1)).toMillis() == 1400, "Retry-After 1,4 giây");
  }
}
```

Đặt lớp này **lên đầu** file `TokenBucketCheck.java`, dán lớp `TokenBucket` (mục 7.4) xuống dưới, gom các dòng `import` lên trên cùng, rồi chạy `java TokenBucketCheck.java`. Khi chạy một file nguồn đơn lẻ, Java lấy `main` của lớp **đầu tiên** trong file. Mọi dòng phải in `PASS`.

</details>

### Bài 3: tự cài circuit breaker và tái hiện bảng 15.3

Viết lớp `CircuitBreaker` với constructor `(int windowSize, double failureRateThreshold, Duration waitInOpen, int permittedInHalfOpen)` và method `<T> T call(Supplier<T> action, Instant now)`. Lúc OPEN và chưa hết thời gian chờ thì ném `CallNotPermittedException`. Chạy chuỗi 13 lời gọi của bảng 15.3 và in trạng thái sau mỗi lời gọi. Kết quả phải khớp từng dòng.

<details>
<summary>💡 Gợi ý</summary>

- Cửa sổ là một `ArrayDeque<Boolean>` (true = lỗi): thêm vào cuối, quá `windowSize` thì bỏ đầu.
- Chỉ đánh giá tỉ lệ lỗi khi cửa sổ **đủ** `windowSize` phần tử.
- Ở HALF_OPEN dùng hai bộ đếm riêng (số lời gọi thử, số lỗi); đủ `permittedInHalfOpen` thì quyết định.
- Khi chuyển trạng thái, nhớ xóa cửa sổ.

</details>

<details>
<summary>🔑 Lời giải Bài 3 (chỉ mở sau khi tự làm)</summary>

```java
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;

enum State { CLOSED, OPEN, HALF_OPEN }

final class CallNotPermittedException extends RuntimeException {
  CallNotPermittedException() {
    super("circuit đang mở, từ chối ngay");
  }
}

/** Circuit breaker đếm theo số lời gọi gần nhất. Bản rút gọn để học, KHÔNG thread-safe. */
final class CircuitBreaker {
  private final int windowSize;
  private final double failureRateThreshold; // 0.5 = 50%
  private final Duration waitInOpen;
  private final int permittedInHalfOpen;

  private State state = State.CLOSED;
  private final Deque<Boolean> window = new ArrayDeque<>(); // true = lỗi
  private Instant openedAt;
  private int halfOpenCalls;
  private int halfOpenFailures;

  CircuitBreaker(int windowSize, double failureRateThreshold, Duration waitInOpen,
      int permittedInHalfOpen) {
    this.windowSize = windowSize;
    this.failureRateThreshold = failureRateThreshold;
    this.waitInOpen = waitInOpen;
    this.permittedInHalfOpen = permittedInHalfOpen;
  }

  State state() {
    return state;
  }

  <T> T call(Supplier<T> action, Instant now) {
    if (state == State.OPEN) {
      if (now.isBefore(openedAt.plus(waitInOpen))) {
        throw new CallNotPermittedException();
      }
      state = State.HALF_OPEN; // hết thời gian chờ: cho vài lời gọi thử
      halfOpenCalls = 0;
      halfOpenFailures = 0;
    }
    if (state == State.HALF_OPEN && halfOpenCalls >= permittedInHalfOpen) {
      throw new CallNotPermittedException(); // đủ suất thử rồi
    }
    try {
      T result = action.get();
      record(false, now);
      return result;
    } catch (RuntimeException e) {
      record(true, now);
      throw e;
    }
  }

  private void record(boolean failed, Instant now) {
    if (state == State.HALF_OPEN) {
      halfOpenCalls++;
      if (failed) {
        halfOpenFailures++;
      }
      if (halfOpenCalls == permittedInHalfOpen) {
        double rate = (double) halfOpenFailures / halfOpenCalls;
        if (rate >= failureRateThreshold) {
          open(now);
        } else {
          state = State.CLOSED;
          window.clear();
        }
      }
      return;
    }
    window.addLast(failed);
    if (window.size() > windowSize) {
      window.removeFirst();
    }
    if (window.size() == windowSize) {
      long failures = window.stream().filter(f -> f).count();
      if ((double) failures / windowSize >= failureRateThreshold) {
        open(now);
      }
    }
  }

  private void open(Instant now) {
    state = State.OPEN;
    openedAt = now;
    window.clear();
  }
}
```

Chạy với `new CircuitBreaker(4, 0.5, Duration.ofSeconds(10), 2)` và chuỗi `{giây, lỗi?}` = `{0,OK} {1,F} {2,OK} {3,OK} {4,F} {5,OK} {9,OK} {15,F} {16,OK} {20,OK} {27,OK} {28,OK} {29,OK}` (kết quả của #6, #7, #10 không quan trọng vì chúng bị từ chối trước khi gọi). Lớp chứa `main` để chạy chuỗi này phải đặt đầu file. Trạng thái sau mỗi lời gọi: CLOSED ×4, OPEN, OPEN, OPEN, HALF_OPEN, OPEN, OPEN, HALF_OPEN, CLOSED, CLOSED.

**Chỗ còn thiếu so với thư viện thật:** không thread-safe (cần khóa hoặc `AtomicReference` cho trạng thái), không phân biệt loại exception (lỗi nghiệp vụ không được tính), không có slow call, không có metrics. Đó là lý do ở M8 bạn dùng Resilience4j thay vì tự viết, nhưng giờ bạn đọc hiểu được cấu hình của nó.

</details>

### Bài 4: định luật Little

Một instance có thread pool 100. Lưu lượng: 300 req/giây tìm kiếm (0,05 giây mỗi cái) và 20 req/giây gửi email xác nhận qua SMTP (bình thường 0,5 giây). SMTP treo 60 giây, không có timeout.

(a) Lúc bình thường dùng bao nhiêu thread? (b) Sau bao lâu thì pool cạn? (c) Đặt timeout 3 giây thì sao? (d) Thêm bulkhead 10 cho SMTP thì tìm kiếm còn bao nhiêu thread?

<details>
<summary>Đáp án Bài 4</summary>

(a) 300 × 0,05 = 15 và 20 × 0,5 = 10, tổng **25 / 100**.
(b) Dư 100 − 15 = 85 thread, bị chiếm với tốc độ 20/giây, nên cạn sau 85 / 20 ≈ **4,25 giây**.
(c) 20 × 3 = 60, tổng 15 + 60 = **75 / 100**: sống, nhưng chỉ còn 25 thread dư cho đột biến.
(d) SMTP chiếm tối đa 10, tìm kiếm có 90 thread khả dụng trong khi chỉ cần 15. Bài học phụ: gửi email **không nên** chạy đồng bộ trong request; đưa nó qua hàng đợi ([G4.11](../gd4-backend/11-message-queue.md)) là cách cách ly tự nhiên nhất.

</details>

### Bài 5: ngân sách thời gian

Request "xem sơ đồ ghế" có ngân sách 500 ms. Nó gọi Redis (p99 = 5 ms) để lấy trạng thái ghế; nếu Redis lỗi thì đọc PostgreSQL (p99 = 40 ms). Đặt timeout cho từng lời gọi, có retry không, fallback là gì?

<details>
<summary>Đáp án Bài 5</summary>

Một phương án hợp lý: Redis timeout **50 ms** (gấp 10 lần p99, vẫn rất nhỏ so với 500 ms), không retry (Redis lỗi thì đi thẳng fallback, nhanh hơn thử lại). Fallback PostgreSQL timeout **200 ms**, không retry. Tệ nhất 50 + 200 = 250 ms, còn dư cho phần serialize và mạng. Nếu cả hai lỗi: trả 503 nhanh, hoặc trả sơ đồ cache cũ kèm cảnh báo. Thêm circuit breaker quanh Redis: khi Redis chết hẳn thì mọi request đi thẳng PostgreSQL, khỏi mất 50 ms chờ mỗi lần. Nhưng **cẩn thận**: dồn toàn bộ tải đọc vào PostgreSQL lúc flash sale có thể làm sập nó. Đây là lý do cần cân nhắc fallback "trả lỗi nhanh" thay vì "dồn tải sang chỗ khác".

</details>

---

## 20. Áp dụng vào TicketHub (M7, M8)

Roadmap ghi M7 có "rate limit", M8 có "tách Payment service, Saga + Outbox, cache, load test flash sale" ([SWE Roadmap](../../SWE-Roadmap.md), mục 4.3). Phần này đi qua các **quyết định thiết kế**, không đưa code hoàn chỉnh.

### 20.1. Quyết định 1: rate limit đặt ở đâu?

| Phương án | Ưu | Nhược |
|---|---|---|
| Chỉ ở API gateway / nginx | Không đụng code, chặn sớm nhất | Chỉ biết IP và header; khó giới hạn theo `customerId` |
| Chỉ trong app (filter Spring + Redis) | Hiểu nghiệp vụ, theo khách hàng | Request rác vẫn tới app |
| **Cả hai** | Gateway chặn thô theo IP (chống flood), app chặn tinh theo khách | Hai chỗ cấu hình |

Gợi ý: **cả hai**. Gateway giới hạn rộng theo IP để chặn tấn công số lượng lớn; app giới hạn theo `customerId` cho các endpoint ghi.

### 20.2. Quyết định 2: khóa, hạn mức, thuật toán

| Endpoint | Khóa | Hạn mức gợi ý | Thuật toán | Lý do |
|---|---|---|---|---|
| `POST /login` | IP + tên đăng nhập | 5 lần sai / 15 phút | Sliding log | Bảo mật, cần chính xác ([G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)) |
| `POST /holds` | `customerId` | B = 5, r = 1 token / 6 giây (10/phút) | Token bucket | Người thật bấm theo chùm |
| `GET /events/{id}/seats` | IP | Rộng, ví dụ 60/phút | Token bucket | Chủ yếu chặn bot quét |
| Gọi ra cổng thanh toán | toàn hệ thống | Theo hợp đồng, ví dụ 100/giây | Leaky bucket (hàng đợi) | Tôn trọng giới hạn bên thứ ba |

Các con số trên là **điểm xuất phát**, phải chỉnh theo load test M8 ([G5.04](../gd5-kiem-thu/04-e2e-contract-load.md)). Ghi rõ điều này trong PR.

### 20.3. Quyết định 3: Redis lỗi thì sao?

`POST /login`: **fail-closed** (an toàn quan trọng hơn). `POST /holds`: **fail-open** với giới hạn cục bộ dự phòng (khách mua được vé quan trọng hơn; database vẫn có ràng buộc chống bán trùng làm hàng rào cuối). Ghi ADR "Chính sách khi rate limiter không khả dụng".

### 20.4. Quyết định 4: adapter cổng thanh toán trong Payment service

| Lớp bảo vệ | Giá trị gợi ý | Lý do |
|---|---|---|
| Connect timeout | 500 ms | Mở kết nối lâu = có vấn đề mạng |
| Read timeout | 1,2 s | p99 của cổng 800 ms (đo trên sandbox, chỉnh sau load test) |
| Retry | Tối đa 2 lần thử, backoff 200 ms + jitter, **cùng idempotency key**; chỉ cho timeout/5xx | Ngân sách 3 s (mục 18.2) |
| Circuit breaker | Cửa sổ 20, tối thiểu 10, ngưỡng 50%, chờ 30 s, 3 lời gọi thử; lỗi thẻ (402) **không** tính | Mục 15.4 |
| Bulkhead | 30 lời gọi đồng thời | Little: 50 req/s × 0,5 s = 25 lúc bình thường, dư một ít |
| Fallback | Báo "cổng bận, ghế vẫn được giữ đến ...", **không** nhả ghế | Mục 17.1 |
| Timeout không rõ kết quả | Hỏi lại trạng thái bằng idempotency key, không tự coi là thất bại | Mục 14.4, saga ở [G9.05](05-pattern-phan-tan.md) |

### 20.5. Test cần viết

| # | Kịch bản (giả lập cổng bằng WireMock hoặc Toxiproxy) | Mong đợi |
|---|---|---|
| 1 | Khách gửi 6 `POST /holds` liền nhau (B = 5) | 5 cái được xử lý, cái thứ 6 nhận 429 có `Retry-After` |
| 2 | 3 instance, 1 khách, 15 request round-robin | Tổng số request qua không vượt hạn mức của **một** khách |
| 3 | Redis của rate limiter tắt | `/login` trả lỗi, `/holds` vẫn chạy (theo ADR) |
| 4 | Cổng trả lời sau 5 s | Request xác nhận lỗi sau khoảng 1,2 s × 2 + backoff, không treo |
| 5 | Cổng lỗi liên tục 20 lời gọi | Cầu dao OPEN; lời gọi kế tiếp lỗi trong < 10 ms, cổng không nhận thêm request |
| 6 | Cổng hồi phục sau 30 s | HALF_OPEN, rồi CLOSED, thanh toán chạy lại |
| 7 | Cổng timeout nhưng thật ra đã trừ tiền | Hỏi lại bằng idempotency key, booking được xác nhận, **không** trừ tiền lần hai |
| 8 | Game day: cổng chậm 10 s trong lúc load test | `GET /events` vẫn giữ p99 trong SLO |

### 20.6. Ghi chú cho PR / ADR

```markdown
### Resilience cho cổng thanh toán
- Timeout: connect 500 ms, read 1,2 s (p99 sandbox = 800 ms, đo ngày ...).
- Retry: tối đa 2 lần thử, chỉ timeout/5xx, cùng Idempotency-Key = holdId. Tệ nhất 2,8 s < ngân sách 3 s.
- Circuit breaker: COUNT_BASED 20, min 10, 50%, open 30 s, half-open 3. Lỗi 402 không tính.
- Bulkhead: 30 (Little: 50 req/s × 0,5 s = 25).
- Đã cân nhắc: retry 3 lần (vượt ngân sách), không bulkhead (load test cho thấy GET /events
  tăng p99 rất mạnh khi cổng chậm; ghi số đo thật vào đây).
```

---

## 21. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Rate limit trong RAM mỗi instance | Hạn mức thật = hạn mức × số instance (mục 10.1) | Redis dùng chung hoặc gateway |
| `GET` rồi `INCR` trên Redis | Check-then-act qua mạng, cho qua vượt hạn mức | `INCR` rồi so, hoặc Lua script |
| `INCR` và `EXPIRE` là hai lệnh rời | Chết giữa chừng thì khóa không bao giờ hết hạn | Lua script nguyên khối |
| Fixed window để chống dò mật khẩu | Gấp đôi số lần thử ở biên khung | Sliding log |
| Trả 503 khi khách vượt hạn mức | 503 nghĩa là server quá tải, client hiểu sai | 429 + `Retry-After` |
| Không đặt timeout | Một phụ thuộc treo làm cạn thread pool (mục 12) | Mọi lời gọi mạng có connect + read timeout |
| Timeout lớn hơn ngân sách request cha | Server vẫn chờ khi client đã bỏ đi | Timeout con < ngân sách cha, truyền deadline |
| Retry ở mọi tầng | 3 × 3 × 3 = 27 lời gọi mỗi cú bấm | Retry ở một tầng, có retry budget |
| Retry thanh toán không idempotency key | Trừ tiền hai lần | Cùng key cho mọi lần thử |
| Coi timeout thanh toán là thất bại | Khách mất tiền mà không có vé | Hỏi lại trạng thái bằng key |
| Tính lỗi nghiệp vụ (thẻ hết tiền) vào circuit breaker | Vài khách hết tiền làm ngắt thanh toán của mọi người | Chỉ tính lỗi hạ tầng và chậm |
| Hàng đợi không giới hạn | Dời lỗi thành `OutOfMemoryError`; request quá hạn khi tới lượt | Hàng đợi giới hạn + backpressure |
| Fallback không bao giờ được test | Lúc cần thì chính nó hỏng | Test fallback, game day |

---

## 22. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Thiết kế rate limiter cho một API chạy trên 20 instance.</summary>

Làm rõ: giới hạn theo gì (user, IP, API key), hạn mức bao nhiêu, cần chính xác tới đâu, Redis lỗi thì sao. Thuật toán: token bucket cho API hướng người dùng (cho bùng nổ ngắn, 2 số mỗi khóa), hoặc sliding window counter nếu cần rẻ với hàng triệu khóa. Lưu trạng thái ở Redis, cập nhật bằng Lua script để nguyên khối; khóa có TTL để tự dọn. Trả 429 + `Retry-After`. Chi phí: +1 vòng mạng tới Redis; giảm bằng cách đặt Redis gần app, hoặc đếm cục bộ rồi đồng bộ với Redis định kỳ (kém chính xác hơn). Redis chết: chọn fail-open hay fail-closed theo mức nhạy cảm, có giới hạn cục bộ dự phòng. Nhiều region: mỗi region một hạn mức riêng (chia tổng hạn mức) thay vì đồng bộ toàn cầu, vì độ trễ giữa các region quá lớn.

</details>

<details>
<summary><b>Q2.</b> Token bucket và leaky bucket khác nhau thế nào?</summary>

Token bucket giới hạn **tốc độ trung bình** r nhưng cho phép **bùng nổ** tới B request liền nhau; request không bị trì hoãn (qua ngay hoặc bị từ chối ngay). Leaky bucket dạng hàng đợi làm **đầu ra đều tuyệt đối**: request vào hàng và được xử lý với nhịp cố định, nên bị **trì hoãn**; hàng đầy thì từ chối. Dùng token bucket cho API hướng người dùng, leaky bucket khi cần gọi ra bên thứ ba với nhịp đều. (Leaky bucket dạng "đồng hồ đo", không hàng đợi, thì tương đương token bucket.)

</details>

<details>
<summary><b>Q3.</b> Giải thích circuit breaker. Vì sao cần trạng thái HALF_OPEN?</summary>

Ba trạng thái: CLOSED (gọi bình thường, đếm lỗi trong cửa sổ trượt), OPEN (tỉ lệ lỗi vượt ngưỡng, từ chối ngay mọi lời gọi trong một khoảng chờ), HALF_OPEN (hết thời gian chờ, cho một số ít lời gọi thử). Không có HALF_OPEN thì chỉ còn hai lựa chọn tệ: mở mãi (không tự hồi phục) hoặc đóng lại ngay sau thời gian chờ (toàn bộ lưu lượng dồn vào phụ thuộc vừa mới hồi phục, dễ làm nó sập lại). HALF_OPEN là bước "dò đường" với lưu lượng nhỏ. Kèm theo: fallback khi bị từ chối, không tính lỗi nghiệp vụ, có ngưỡng slow call.

</details>

<details>
<summary><b>Q4.</b> Cổng thanh toán chậm làm sập cả API, kể cả endpoint không liên quan. Giải thích và sửa.</summary>

Định luật Little: thread cần = tốc độ × thời gian. Cổng chậm làm thời gian mỗi request thanh toán tăng vọt, số thread bị chiếm vượt pool, các endpoint khác hết thread (lỗi dây chuyền). Sửa theo lớp: timeout (giới hạn thời gian giữ thread), bulkhead (giới hạn số thread phụ thuộc này được chiếm), circuit breaker (ngừng gọi khi phụ thuộc chết hẳn, thread được trả ngay), retry có kiểm soát (không để retry nhân tải), đưa phần không cần đồng bộ (email) ra hàng đợi. Kiểm chứng bằng game day: tiêm độ trễ vào cổng giả và đo p99 của endpoint khác.

</details>

<details>
<summary><b>Q5.</b> Retry có thể làm sự cố tệ hơn như thế nào? Bạn giới hạn nó ra sao?</summary>

Ba cách: (1) **khuếch đại** theo tầng, 3 tầng × 3 lần thử = 27 lời gọi; (2) **đồng bộ hóa**: không jitter thì mọi client thử lại cùng lúc, tạo đợt sóng đập vào service vừa hồi phục; (3) **giữ tài nguyên lâu hơn**: timeout × số lần thử làm thread bị chiếm lâu hơn (mục 14.3). Giới hạn: retry ở một tầng, exponential backoff + full jitter, giới hạn số lần, retry budget (ví dụ ≤ 10% số request), không retry khi circuit breaker mở, chỉ retry lỗi tạm thời và thao tác idempotent.

</details>

---

## 23. Ôn tập

### 23.1. Tóm tắt

- Hai kiểu sập: tải từ ngoài (rate limiting, load shedding) và phụ thuộc hỏng (timeout, retry, circuit breaker, bulkhead, fallback).
- Fixed window rẻ nhưng cho qua tới 2× ở biên. Sliding log chính xác nhưng tốn bộ nhớ. Sliding counter xấp xỉ rẻ. Token bucket cho bùng nổ tới B, giới hạn trung bình r, là mặc định cho API. Leaky bucket làm đầu ra đều, hợp cho gọi ra bên thứ ba.
- Nhiều instance thì bộ đếm phải dùng chung (Redis + Lua script nguyên khối); quyết định fail-open hay fail-closed và ghi ADR.
- Định luật Little: thread = tốc độ × thời gian. Phụ thuộc chậm làm cạn pool trong vài giây.
- Timeout cho mọi lời gọi mạng, nhỏ hơn ngân sách cha. Retry ở một tầng, có backoff + jitter, có idempotency key; timeout thanh toán không có nghĩa là thất bại.
- Circuit breaker: CLOSED → OPEN (từ chối ngay) → HALF_OPEN (thử ít) → CLOSED. Bulkhead chặn trần tài nguyên mỗi phụ thuộc. Fallback hay cho đọc, hạn chế cho ghi tiền.

### 23.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Lỗ hổng của fixed window? | Cho qua tới 2 × hạn mức quanh biên khung |
| Công thức sliding window counter? | `prev × (1 − elapsed/window) + cur`, cộng 1 rồi so với hạn mức |
| Token bucket cho qua tối đa bao nhiêu trong T giây? | B + r × T |
| Mã HTTP khi khách vượt hạn mức? | 429, kèm `Retry-After` |
| Vì sao cần Lua script cho rate limit trên Redis? | Để đọc, tính, ghi nguyên khối, không bị request khác chen giữa |
| Định luật Little? | L = λ × W |
| 3 tầng, mỗi tầng 3 lần thử, tạo bao nhiêu lời gọi? | 27 |
| Ba trạng thái circuit breaker? | CLOSED, OPEN, HALF_OPEN |
| Lỗi thẻ hết tiền có tính vào circuit breaker? | Không, chỉ lỗi hạ tầng và chậm |
| Bulkhead là gì? | Giới hạn tài nguyên riêng cho từng phụ thuộc, như khoang tàu |

### 23.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người không làm phần mềm: **"Vì sao khi cổng thanh toán bị chậm, cả trang xem sự kiện cũng không vào được, và người ta sửa chuyện đó thế nào?"** Nếu bạn dùng được ví dụ quán phở (định luật Little) và aptomat trong nhà (circuit breaker) mà không cần thuật ngữ, bạn đã hiểu.

### 23.4. Luyện thêm

- Tự viết `SlidingWindowCounter` và chạy lại dòng thời gian mục 3, đối chiếu bảng 6.2.
- Đọc mã nguồn circuit breaker của Resilience4j trên GitHub (repo `resilience4j/resilience4j`, module `resilience4j-circuitbreaker`) sau khi làm Bài 3, so với bản của bạn.
- Đề system design "Thiết kế rate limiter" trong [G9.06](06-uoc-luong-luyen-de.md).

## Đọc thêm

- Michael T. Nygard, *Release It!* (tái bản lần 2): chương 4 "Stability Antipatterns" (lỗi dây chuyền, tích hợp chậm) và chương 5 "Stability Patterns" (timeout, circuit breaker, bulkhead, fail fast, load shedding).
- Google, *Site Reliability Engineering*: chương 21 "Handling Overload" và chương 22 "Addressing Cascading Failures" (đọc miễn phí tại sre.google/books).
- Alex Xu, *System Design Interview – An Insider's Guide* (tập 1): chương "Design a Rate Limiter".
- AWS Builders' Library: "Timeouts, retries, and backoff with jitter" (Marc Brooker).
- Stripe Engineering Blog: "Scaling your API with rate limiters".
- Tài liệu nginx, module `ngx_http_limit_req_module` (`burst`, `nodelay`).
- Tài liệu Resilience4j (resilience4j.readme.io): CircuitBreaker, Retry, Bulkhead, thứ tự aspect trên Spring Boot.
- Martin Fowler, bài "CircuitBreaker" trên martinfowler.com.
