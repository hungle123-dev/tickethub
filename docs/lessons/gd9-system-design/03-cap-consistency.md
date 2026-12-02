# G9.03 — CAP, PACELC và các mức nhất quán

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M8) |
| **Thời lượng** | Đọc 100–120 phút · Luyện tập 1,5–2 giờ (giấy bút và một file Java nhỏ) |
| **Cần biết trước** | [G9.02 Replication và sharding](02-replication-sharding.md) (leader–follower, lag, read-your-writes, failover) · [G9.01 Scale](01-scale.md) · [G0.17 Lý thuyết CSDL](../gd0-nen-tang/17-ly-thuyet-csdl.md) (ACID) · [G4.06 Transaction](../gd4-backend/06-transaction.md) (isolation level) |
| **Dùng cho** | **M8**: mục "nhất quán và hành vi khi có sự cố" của design doc flash sale · M9: thí nghiệm chaos (cắt mạng có chủ đích) |
| **Roadmap** | GĐ9 — Định lý CAP, PACELC; strong vs eventual consistency |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** phân vùng mạng thực sự là gì, vì sao một node không phân biệt được "bên kia chết" với "bên kia chậm", và vì sao phân vùng không phải thứ ta được chọn có hay không.
2. **Phát biểu chính xác** định lý CAP (C là gì, A là gì), **chứng minh** nó bằng một ví dụ hai node, và **chỉ ra** ít nhất 5 hiểu lầm phổ biến về CAP.
3. **Chọn** hành vi CP hoặc AP cho **từng thao tác** của TicketHub (giữ ghế, xác nhận, xem sự kiện, xem sơ đồ), và mô tả khách thấy gì khi mạng đứt.
4. **Dùng** PACELC để giải thích cái giá về độ trễ của nhất quán ngay cả khi mạng bình thường.
5. **Phân biệt** linearizable, causal, read-your-writes, monotonic reads, eventual bằng timeline TicketHub, và **kiểm tra** một lịch sử thao tác có linearizable hay không.
6. **Viết** ma trận nhất quán cho design doc M8 và các test cắt mạng để chứng minh nó.

## Bản đồ bài học

```
 1. Bài toán: mạng đứt lúc 20:00:05 ──► 2. Trực giác: hai quầy vé, điện thoại đứt
                                                   │
 5. CP hay AP cho từng thao tác ◄── 4. CAP chính xác + hiểu lầm ◄── 3. Phân vùng là gì
        │
        ▼
 6. PACELC ──► 7. Các mức nhất quán, mỗi mức một timeline ──► 8. Bên trong: đa số và đồng thuận
                                                                    │
 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Áp dụng M8 ◄── 9. Luyện tập ◄┘
        │
        ▼
 13. Ôn tập
```

---

## 1. Bài toán: mạng đứt lúc 20:00:05

### 1.1. Tình huống

Ở M8, TicketHub chạy trên hai **vùng khả dụng** (availability zone, viết tắt AZ: các trung tâm dữ liệu tách biệt về điện và mạng trong cùng một khu vực của nhà cung cấp cloud), theo thiết kế ở [G9.01](01-scale.md) và [G9.02](02-replication-sharding.md):

```
          AZ-1                                     AZ-2
  ┌───────────────────────┐               ┌───────────────────────┐
  │ app × 10              │               │ app × 10              │
  │ PostgreSQL leader     │═══ mạng ══════│ PostgreSQL s1 (đồng bộ)│
  │ Redis primary         │   giữa AZ     │ PostgreSQL r1 (đọc)    │
  │                       │               │ Redis replica          │
  └───────────────────────┘               └───────────────────────┘
               ▲                                       ▲
               └──────────── load balancer ────────────┘
```

20:00:05, Rock Night vừa mở bán (200.000 người, 2.574 ghế). Đường mạng giữa AZ-1 và AZ-2 **đứt**. Mỗi bên vẫn chạy bình thường, vẫn nhận request từ load balancer, chỉ là **không nói chuyện được với bên kia**.

Một khách được LB đưa vào app ở AZ-2 và bấm "Giữ A1". App ở AZ-2 không gọi được Redis primary hay PostgreSQL leader (cả hai ở AZ-1). Nó phải chọn:

- **(a) Từ chối:** trả `503 Hệ thống đang bận, vui lòng thử lại`.
- **(b) Vẫn phục vụ:** ghi lượt giữ vào Redis replica ngay bên cạnh, rồi "đồng bộ sau khi mạng nối lại".

### 1.2. Cách ngây thơ thứ nhất: "cứ phục vụ, đồng bộ sau"

Đi từng bước với lựa chọn (b):

| Thời điểm | AZ-1 | AZ-2 |
|---|---|---|
| 20:00:06 | u1 giữ A1 → OK (Redis primary) | u2 giữ A1 → OK (Redis replica, nay được ghi) |
| 20:00:40 | u1 xác nhận → booking b-1 cho A1 | u2 xác nhận → booking b-2 cho A1 (ghi vào đâu? s1 được tạm cho nhận ghi) |
| 20:01:30 | Mạng nối lại. Hai bên trao đổi dữ liệu. **A1 có hai booking.** | |

Không có cách "đồng bộ" nào làm cả u1 và u2 cùng ngồi ghế A1. Một người sẽ nhận email xin lỗi. Với TicketHub, đây là lỗi nghiêm trọng nhất có thể xảy ra.

### 1.3. Cách ngây thơ thứ hai: "từ chối mọi thứ khi mạng có vấn đề"

App ở AZ-2 từ chối **mọi** request, kể cả `GET /events` (danh sách sự kiện) và trang thông tin Rock Night. Nhưng những thứ đó có sẵn trong replica r1 và cache ngay ở AZ-2, chỉ cũ vài giây. Từ chối chúng làm một nửa số khách thấy trang lỗi **mà không bảo vệ được gì**.

### 1.4. Ý tưởng then chốt

Câu trả lời đúng không phải "luôn từ chối" hay "luôn phục vụ", mà là **chọn riêng cho từng thao tác**, dựa trên hậu quả nghiệp vụ khi dữ liệu sai:

| Thao tác | Dữ liệu sai thì sao? | Khi mạng đứt nên |
|---|---|---|
| Giữ ghế, xác nhận | Bán trùng: sự cố | **Từ chối** ở phía không với tới nguồn sự thật |
| Xem danh sách sự kiện, thông tin sự kiện | Cũ vài giây: không ai để ý | **Phục vụ** từ bản sao tại chỗ |

Định lý CAP là cách nói chính xác của lựa chọn này. Bài này dạy bạn nói nó cho đúng, vì đây là chủ đề bị hiểu sai nhiều nhất trong system design.

> 💬 **Nói thật:** ở M0, TicketHub chạy trong một tiến trình trên một máy. Không có mạng giữa các node, nên không có phân vùng, không có CAP. Từ M3 trở đi thì khác: chỉ riêng app nói chuyện với PostgreSQL và Redis qua mạng là đã có các thành phần có thể mất liên lạc với nhau. Bài này cho bạn từ vựng và cách nghĩ để viết mục "hành vi khi có sự cố" trong design doc M8, và để không nói sai trong phỏng vấn.

---

## 2. Trực giác: hai quầy vé, điện thoại đứt

Sân vận động có hai cổng, mỗi cổng một quầy bán vé. Hai quầy dùng chung một danh sách ghế, liên lạc bằng điện thoại: quầy nào bán ghế nào thì gọi báo quầy kia ngay.

Một hôm **dây điện thoại đứt**. Khách đứng ở quầy B hỏi mua ghế A1. Nhân viên quầy B **không biết** quầy A vừa bán A1 hay chưa. Chỉ có hai lựa chọn:

- **Từ chối bán**, mời khách sang quầy A (hoặc quay lại sau). Khách quầy B bực mình, nhưng **không bao giờ** có hai người cùng giữ vé A1. Đó là chọn **C** (nhất quán).
- **Vẫn bán** theo danh sách quầy B đang có. Khách vui, nhưng có thể A1 vừa được quầy A bán. Đó là chọn **A** (khả dụng).

Không có lựa chọn thứ ba, vì nhân viên **không thể biết** điều đang xảy ra ở quầy A. Đó là toàn bộ nội dung của định lý CAP.

Nhưng để ý: kể cả khi quyết định "không bán", quầy B vẫn **cho khách xem bảng giá và sơ đồ** (có thể hơi cũ). Lựa chọn C hay A là **cho từng loại việc**, không phải cho cả quầy.

---

## 3. Phân vùng mạng thực sự là gì

### 3.1. Định nghĩa

**Phân vùng mạng** (network partition) là tình huống các node **vẫn đang chạy**, nhưng một số node **không gửi được thông điệp** cho một số node khác: thông điệp bị mất, hoặc bị trễ lâu tùy ý. Các node bị chia thành những nhóm không liên lạc được với nhau.

Phân vùng **không** chỉ là "đứt cáp". Từ góc nhìn của các node, những chuyện sau đều trông như phân vùng:

| Nguyên nhân | Ví dụ |
|---|---|
| Thiết bị mạng hỏng | Một switch, router chết hoặc mất gói hàng loạt |
| Cấu hình sai | Ai đó sửa firewall, security group, bảng định tuyến |
| Mạng quá tải | Lúc 20:00, đường truyền giữa AZ nghẽn, gói tin tới trễ vài giây |
| Node bị "đóng băng" | Garbage collection dừng cả JVM 10 giây; máy ảo bị tạm dừng để di chuyển. Node tự thấy mình ổn, các node khác thấy nó im lặng |
| Phân vùng **một chiều** | A gửi được cho B, nhưng phản hồi của B không về được A |

Phân vùng xảy ra thật, thường xuyên hơn người mới nghĩ. Bài khảo sát "The Network is Reliable" (Bailis và Kingsbury, ACM Queue 2014) gom rất nhiều sự cố phân vùng có thật ở các công ty lớn. Một ví dụ có báo cáo công khai: tháng 10/2018, GitHub mất kết nối khoảng **43 giây** giữa hai trung tâm dữ liệu; hệ thống failover tự động đã nâng database ở trung tâm kia lên làm leader, và khi mạng hồi phục, mỗi bên có những lần ghi mà bên kia không có. GitHub mất khoảng một ngày để khôi phục và đối soát dữ liệu.

### 3.2. Từ bên trong, không phân biệt được "chết" và "chậm"

Đây là sự thật khó chịu nhất của hệ phân tán. App ở AZ-2 gửi lệnh cho Redis primary ở AZ-1 và chờ:

```
App (AZ-2)                                   Redis primary (AZ-1)
    │── SET hold:{evt42}:A1 NX ──────────►   ?
    │                                        Có thể:
    │   ... chờ 1 giây ...                   (1) lệnh mất trên đường, Redis chưa từng thấy nó
    │   ... chờ 2 giây ...                   (2) Redis đã chạy lệnh, phản hồi mất trên đường về
    │                                        (3) Redis đang bận, sẽ trả lời sau 5 giây
    │   timeout!                             (4) máy Redis đã chết
    ▼
App chỉ biết: "không nhận được trả lời". Không biết là (1), (2), (3) hay (4).
```

Hệ quả quan trọng: sau timeout, app **không biết lượt giữ đã thành công hay chưa** (trường hợp 2). Đây là lý do idempotency key ([G4.12](../gd4-backend/12-idempotency-retry.md)) quan trọng: client thử lại an toàn mà không cần biết lần trước ra sao.

### 3.3. Phân vùng không phải là thứ được chọn

Bạn có thể chọn mua thiết bị mạng tốt hơn, chạy hai đường truyền dự phòng. Điều đó làm phân vùng **hiếm hơn**, không làm nó **không thể xảy ra**. Nếu hệ thống của bạn có hơn một node nói chuyện qua mạng, nó **sẽ** gặp phân vùng. Câu hỏi duy nhất là: **khi đó nó làm gì?**

---

## 4. CAP: phát biểu chính xác

### 4.1. Lịch sử ngắn

Eric Brewer đưa ra **giả thuyết** CAP năm 2000. Năm 2002, Seth Gilbert và Nancy Lynch **chứng minh** nó với định nghĩa chặt chẽ. Khi nói "định lý CAP", người ta nói về phiên bản đã chứng minh đó, với ba định nghĩa sau.

### 4.2. Ba chữ cái, định nghĩa chặt

**C — Consistency**, ở đây nghĩa là **linearizability** (tuyến tính hóa): hệ thống hành xử **như thể chỉ có một bản dữ liệu duy nhất**, và mỗi thao tác có hiệu lực tức thời tại một thời điểm nào đó giữa lúc gửi và lúc nhận trả lời. Hệ quả dễ nhớ: một lần ghi đã **hoàn thành** thì mọi lần đọc **bắt đầu sau đó** đều thấy nó. (Mục 7.1 đi kỹ hơn.)

**A — Availability**: **mọi** request tới **một node không bị hỏng** đều **nhận được phản hồi không phải lỗi** (sớm hay muộn). Lưu ý chữ "mọi" và "node không bị hỏng": kể cả node nằm ở phía thiểu số của phân vùng cũng phải trả lời.

**P — Partition tolerance**: hệ thống vẫn tiếp tục hoạt động (theo định nghĩa của nó) khi mạng làm mất thông điệp giữa các node một cách tùy ý.

**Định lý:** khi có phân vùng mạng, không hệ thống nào đảm bảo được **cả** C **lẫn** A.

### 4.3. Chứng minh bằng hai node

Hai node N1, N2, mỗi node một bản sao của ghế A1. Ban đầu cả hai ghi `A1 = AVAILABLE`.

```
Bước 1. Mạng giữa N1 và N2 đứt.

Bước 2. u1 gửi "giữ A1" tới N1.
        Nếu hệ thống chọn A: N1 phải trả lời không lỗi → N1 ghi A1 = HELD(u1), trả OK.
        N1 không báo được cho N2 (mạng đứt).

        N1: A1 = HELD(u1)          N2: A1 = AVAILABLE
                     ╳ (không liên lạc được)

Bước 3. Sau khi u1 nhận OK, u2 đọc A1 từ N2.
        Nếu hệ thống chọn A: N2 phải trả lời không lỗi.
           N2 chỉ biết A1 = AVAILABLE → trả AVAILABLE.
           Nhưng lần ghi của u1 đã hoàn thành TRƯỚC khi u2 đọc → vi phạm C.
        Nếu hệ thống chọn C: N2 không được trả AVAILABLE (có thể sai),
           cũng không biết giá trị đúng → phải chờ mãi hoặc trả lỗi → vi phạm A.
```

Không có cách thứ ba, vì N2 **không có thông tin** để trả lời đúng. Định lý chỉ đơn giản vậy. Ý nghĩa của nó nằm ở chỗ: **không có công nghệ nào, cơ sở dữ liệu nào lách được điều này**.

### 4.4. CP và AP

Vì phân vùng không tránh được (mục 3.3), CAP thực chất là một câu hỏi: **khi mạng đứt, bạn bỏ C hay bỏ A?**

| | **CP** (giữ C, bỏ A khi phân vùng) | **AP** (giữ A, bỏ C khi phân vùng) |
|---|---|---|
| Phía không với tới được đủ node | Trả lỗi hoặc chờ (timeout) | Vẫn trả lời bằng dữ liệu mình có |
| Dữ liệu | Không bao giờ thấy giá trị sai hay cũ | Có thể cũ; các bên có thể **lệch nhau**, phải hòa giải sau |
| Ví dụ thao tác | Giữ ghế, trừ tiền, cấp khóa phân tán | Xem sự kiện, đếm lượt xem, giỏ hàng |
| Ví dụ hệ thống (ở cấu hình phổ biến) | etcd, ZooKeeper (đồng thuận theo đa số) | Cassandra, Riak, DNS |

### 4.5. Bảy hiểu lầm về CAP

**Hiểu lầm 1: "Chọn 2 trong 3, như thực đơn."** Người ta hay vẽ tam giác và nói "hệ này chọn CA". Nhưng P không phải tính năng bạn chọn bật hay tắt; phân vùng là thứ **xảy ra với bạn**. "Chọn CA" nghĩa là "giả sử mạng không bao giờ đứt", và khi nó đứt, hệ thống "CA" sẽ hành xử theo một cách nào đó không được thiết kế trước. Cách nói đúng: **khi có phân vùng, chọn C hay A**.

**Hiểu lầm 2: "C trong CAP là C trong ACID."** Khác hẳn. C trong ACID ([G0.17](../gd0-nen-tang/17-ly-thuyet-csdl.md)) là "transaction đưa dữ liệu từ trạng thái hợp lệ sang trạng thái hợp lệ" (thỏa các ràng buộc như số ghế không âm). C trong CAP là linearizability, nói về **độ mới** và **thứ tự** khi có nhiều bản sao. Cùng một chữ, hai khái niệm.

**Hiểu lầm 3: "A trong CAP là high availability 99,99%."** A trong CAP rất **khắt khe**: **mọi** node còn sống, kể cả node ở phía thiểu số, phải trả lời không lỗi. Một hệ CP vẫn có thể có tính sẵn sàng **thực tế** rất cao: khi phân vùng, phía đa số vẫn phục vụ, và load balancer chuyển khách sang phía đó. Ngược lại, hệ "AP" vẫn có thể sập vì lý do khác (hết đĩa, bug). CAP-availability và uptime là hai thước đo khác nhau.

**Hiểu lầm 4: "Database X là CP, database Y là AP."** Phần lớn hệ thống thật **không** thỏa trọn định nghĩa nào. Ví dụ PostgreSQL một leader với replica bất đồng bộ: đọc từ replica không linearizable (không C), và phía không với tới leader thì không ghi được (không A). Nó không phải CP cũng không phải AP. Hơn nữa, hành vi phụ thuộc **cấu hình** và **từng thao tác** (đọc leader hay replica, mức nhất quán của truy vấn). Martin Kleppmann có bài viết nổi tiếng "Please stop calling databases CP or AP" (2015) về điểm này. Cách nói hữu ích hơn: **thao tác này, với cấu hình này, khi phân vùng thì làm gì**.

**Hiểu lầm 5: "Không có phân vùng thì không phải đánh đổi gì."** CAP chỉ nói về lúc phân vùng. Lúc bình thường vẫn có đánh đổi giữa **độ trễ** và **nhất quán**: muốn mọi bản sao luôn đồng nhất thì phải chờ chúng xác nhận. Đó là lý do có PACELC (mục 6).

**Hiểu lầm 6: "AP nghĩa là dữ liệu lộn xộn, không có đảm bảo gì."** Bỏ linearizability không có nghĩa là bỏ hết. Hệ AP vẫn có thể đảm bảo read-your-writes, monotonic reads, thậm chí causal consistency (mục 7), và hội tụ khi mạng nối lại.

**Hiểu lầm 7: "CP nghĩa là cả hệ thống ngừng khi phân vùng."** Chỉ phía **không đủ điều kiện** (không với tới leader, hoặc không có đa số) mới từ chối. Phía còn lại phục vụ bình thường. Với TicketHub ở mục 1.1, khi mạng đứt, app ở AZ-1 vẫn bán vé; chỉ app ở AZ-2 từ chối thao tác giữ ghế, và health check readiness ([G9.01](01-scale.md)) sẽ rút chúng khỏi load balancer.

> ✅ **Tự kiểm tra 4:** Đúng hay sai, giải thích: (a) "MongoDB là CP nên không bao giờ trả dữ liệu cũ." (b) "Hệ thống một máy chủ duy nhất là CA." (c) "Hệ CP có availability kém hơn hệ AP."
> <details><summary>Đáp án</summary>(a) <b>Sai</b> theo kiểu hiểu lầm 4: dữ liệu cũ hay không phụ thuộc cấu hình đọc (đọc từ node chính hay node phụ, mức "read concern"), không phải nhãn của sản phẩm. (b) <b>Gây hiểu lầm</b>: một máy không có mạng giữa các node nên CAP không áp dụng; nhưng client nói chuyện với nó qua mạng, và nếu máy đó chết thì không có A theo nghĩa nào cả. Gọi nó là "CA" không nói lên điều gì hữu ích. (c) <b>Sai</b> theo hiểu lầm 3: CAP-availability khác uptime thực tế; hệ CP có phía đa số phục vụ và client được chuyển hướng vẫn có uptime rất cao.</details>

---

## 5. CP hay AP cho từng thao tác của TicketHub

### 5.1. Giữ ghế và xác nhận: CP

Quay lại mạng đứt lúc 20:00:05. Thiết kế đúng:

| Thời điểm | AZ-1 (có Redis primary, PostgreSQL leader) | AZ-2 (bị cô lập) | Load balancer |
|---|---|---|---|
| 20:00:05 | Bình thường | App không gọi được Redis primary | |
| 20:00:06 | u1 giữ A1 → OK | u2 giữ A1 → app chờ timeout (ví dụ 500 ms) → trả **503 "thử lại"** | |
| 20:00:10 | | Readiness check của app AZ-2 thất bại (không với tới Redis primary, PostgreSQL leader) | **Rút app AZ-2 khỏi danh sách** |
| 20:00:11 | u2 bấm thử lại, LB đưa vào AZ-1 → A1 đã HELD → **409** | | Mọi request vào AZ-1 |
| 20:01:30 | Mạng nối lại | Readiness OK | Đưa app AZ-2 vào lại |

Kết quả: u2 bị một lần 503 và vài giây bất tiện. **Không có bán trùng.** Đây là lựa chọn CP cho thao tác giữ ghế: phía không với tới nguồn sự thật thì **từ chối**, không đoán.

Hai chi tiết quan trọng:

- **Không cho Redis replica hay PostgreSQL ở AZ-2 tự nhận ghi** trong lúc phân vùng. Nếu có cơ chế failover tự động, nó phải dựa trên **đa số** (mục 8) để không bao giờ có hai leader cùng nhận ghi. Đó chính là bài học từ sự cố GitHub ở mục 3.1 và split brain ở [G9.02](02-replication-sharding.md).
- **Redis không phải hệ CP.** Redis replication là bất đồng bộ; khi Redis failover (Sentinel hoặc Cluster), một vài lần ghi đã trả OK có thể mất (đã phân tích ở [G4.10](../gd4-backend/10-caching-redis.md)). Vì vậy **lưới an toàn cuối cùng** là ràng buộc duy nhất trong PostgreSQL leader khi xác nhận. Redis làm giữ ghế nhanh; PostgreSQL làm bán vé đúng.

### 5.2. Xem sự kiện, xem sơ đồ: AP

| Thao tác | Khi phân vùng, app AZ-2 làm gì | Khách thấy |
|---|---|---|
| `GET /events` | Đọc replica r1 hoặc cache tại AZ-2 | Danh sách sự kiện, có thể cũ vài giây |
| `GET /events/42` | Cache tại AZ-2 | Trang Rock Night bình thường |
| `GET /events/42/seats` | Cache sơ đồ trong RAM / Redis replica tại AZ-2 | Sơ đồ có thể cũ; nên hiển thị "cập nhật lúc 20:00:04" |

Nhưng nhớ lại: readiness của app AZ-2 đang thất bại, nên LB đã rút nó khỏi danh sách. Nếu muốn AZ-2 vẫn phục vụ đọc trong lúc phân vùng, phải có **hai loại readiness** (hoặc hai nhóm instance): một cho đường đọc (chỉ cần replica và cache), một cho đường ghi (cần leader). Đây là quyết định thiết kế cần ghi vào design doc. Ở M8, giữ đơn giản cũng hợp lý: rút cả AZ-2, AZ-1 gánh hết, chấp nhận rằng AP cho đường đọc chỉ có ý nghĩa **bên trong** một AZ (ví dụ khi replica r1 chậm, đọc cache cũ vẫn được).

### 5.3. Thử nghiệm: CP, AP và last-write-wins

Hệ AP phải **hòa giải** khi mạng nối lại: hai bên có giá trị khác nhau, chọn cái nào? Cách phổ biến nhất và nguy hiểm nhất là **last-write-wins** (LWW, lần ghi sau cùng thắng): mỗi lần ghi gắn dấu thời gian, khi gộp thì giữ giá trị có dấu thời gian lớn hơn.

Chương trình ở Bài 2 (mục 9) mô phỏng 3 node A, B, C, phân vùng `{A} | {B, C}`. u1 giữ A1 qua node A lúc giây 1000, u2 giữ A1 qua node B lúc giây 1002. Kết quả chạy thật:

```
== CP: phía thiểu số từ chối ==
u1 @A: TỪ CHỐI (chỉ thấy 1/3 node, không đủ đa số)
u2 @B: OK (ghi vào 2 node, ts=1002)
Trong phân vùng: A=null  B=Versioned[owner=u2, ts=1002]  C=Versioned[owner=u2, ts=1002]
Sau khi nối lại:  A=Versioned[owner=u2, ts=1002]  B=Versioned[owner=u2, ts=1002]  C=Versioned[owner=u2, ts=1002]

== AP + last-write-wins, đồng hồ đúng ==
u1 @A: OK (ghi vào 1 node, ts=1000)
u2 @B: OK (ghi vào 2 node, ts=1002)
Trong phân vùng: A=Versioned[owner=u1, ts=1000]  B=Versioned[owner=u2, ts=1002]  C=Versioned[owner=u2, ts=1002]
Sau khi nối lại:  A=Versioned[owner=u2, ts=1002]  B=Versioned[owner=u2, ts=1002]  C=Versioned[owner=u2, ts=1002]

== AP + last-write-wins, đồng hồ A nhanh 5 giây ==
u1 @A: OK (ghi vào 1 node, ts=1005)
u2 @B: OK (ghi vào 2 node, ts=1002)
Trong phân vùng: A=Versioned[owner=u1, ts=1005]  B=Versioned[owner=u2, ts=1002]  C=Versioned[owner=u2, ts=1002]
Sau khi nối lại:  A=Versioned[owner=u1, ts=1005]  B=Versioned[owner=u1, ts=1005]  C=Versioned[owner=u1, ts=1005]
```

Đọc kết quả:

- **CP:** u1 bị từ chối ngay, biết rõ mình không có ghế. u2 có ghế. Sau khi nối lại, mọi node đồng nhất. Không ai bị lừa.
- **AP + LWW, đồng hồ đúng:** **cả hai** nhận OK. Khi nối lại, LWW giữ u2 và **âm thầm xóa** lượt giữ của u1. u1 vẫn tin mình đang giữ A1, cho tới khi xác nhận thì thất bại (hoặc tệ hơn, nếu xác nhận cũng chạy ở chế độ AP, u1 đã có booking).
- **AP + LWW, đồng hồ lệch 5 giây:** u1 thao tác **trước** u2 hai giây theo giờ thật, nhưng đồng hồ node A chạy nhanh, nên u1 "thắng". LWW không chọn "người đến trước", nó chọn **người có đồng hồ chạy nhanh hơn**. Đồng hồ các máy luôn lệch nhau một chút (NTP chỉ giảm độ lệch chứ không xóa được), nên LWW về bản chất là một cách **bỏ đi dữ liệu một cách tùy ý**.

Chương trình này là mô hình **đơn giản hóa** để thấy ý tưởng (ví dụ "CP" ở đây chỉ kiểm tra có đa số hay không). Hệ CP thật dùng thuật toán đồng thuận như Raft (mục 8).

### 5.4. Bù trừ thay vì ngăn chặn

Một số ngành **cố ý** chọn AP rồi sửa sai bằng nghiệp vụ. Hãng hàng không bán vượt số ghế (overbooking) vì biết một tỉ lệ khách không đến, và khi thừa khách thì đền bù cho người bị đẩy chuyến. Đó là **quyết định kinh doanh**, có tính toán chi phí, không phải lỗi kỹ thuật.

TicketHub có thể chọn như vậy không? Có thể, nếu chủ sản phẩm chấp nhận. Nhưng glossary đã ghi luật "**không bao giờ bán một ghế hai lần**" ([class diagram](../../architecture/class-diagram-m0.md), mục 3.2). Với luật đó, giữ ghế và xác nhận **phải** là CP. Đây là ví dụ điển hình: lựa chọn CAP đến từ **yêu cầu nghiệp vụ**, không phải sở thích công nghệ.

---

## 6. PACELC: cái giá khi mạng bình thường

### 6.1. Phát biểu

Daniel Abadi (2010, bài báo trên IEEE Computer năm 2012) bổ sung phần CAP bỏ ngỏ:

> Nếu có **P**hân vùng, chọn **A** hoặc **C**; **E**lse (ngược lại, khi bình thường), chọn **L**atency (độ trễ) hoặc **C**onsistency (nhất quán).

Vì sao lúc bình thường cũng phải chọn? Vì muốn mọi bản sao đồng nhất thì một lần ghi phải **chờ** các bản sao xác nhận, và chờ thì tốn thời gian. Muốn nhanh thì trả lời trước, sao chép sau, và chấp nhận có lúc bản sao cũ.

### 6.2. Ví dụ ngay trong TicketHub

Bạn đã gặp đánh đổi này ở [G9.02](02-replication-sharding.md) mà chưa gọi tên:

| Quyết định | Chọn | Cái giá |
|---|---|---|
| Follower đồng bộ s1 cho giao dịch tạo booking | **EC** | Mỗi commit thêm một vòng mạng tới AZ-2 (thường cỡ 1–2 ms hoặc ít hơn giữa hai AZ cùng khu vực) |
| Đọc danh sách sự kiện từ replica bất đồng bộ r1 | **EL** | Có thể cũ vài mili-giây tới vài giây |
| Nếu đặt s1 ở **khu vực khác** (ví dụ Singapore, khi app ở Hà Nội) | EC | Mỗi commit thêm khoảng 40 ms (xem bảng độ trễ ở [G9.06](06-uoc-luong-luyen-de.md)); 3 giao dịch tuần tự là thêm 120 ms |

Vậy TicketHub, xét theo từng thao tác:

- Giữ ghế, xác nhận: **PC/EC** (khi phân vùng thì từ chối; khi bình thường thì chấp nhận chậm hơn để không mất booking).
- Xem sự kiện, sơ đồ: **PA/EL** (khi phân vùng vẫn phục vụ bản cũ; khi bình thường ưu tiên nhanh, đọc replica và cache).

### 6.3. Các hệ thống được xếp thế nào

Abadi xếp các hệ thống theo **cấu hình mặc định** của chúng, ví dụ:

- Các hệ kiểu Dynamo (Amazon Dynamo, Cassandra, Riak): **PA/EL**. Ưu tiên khả dụng và độ trễ; nhiều hệ cho chỉnh mức nhất quán theo từng truy vấn.
- Các hệ đảm bảo ACID đầy đủ trên nhiều node (ví dụ VoltDB): **PC/EC**.

Google Spanner là ví dụ thú vị: nó chọn C trong cả hai trường hợp và trả giá bằng độ trễ khi commit (chờ để chắc chắn về thứ tự thời gian). Năm 2017 chính Brewer viết rằng Spanner về kỹ thuật là CP, nhưng vì mạng riêng của Google hiếm khi phân vùng, người dùng **cảm thấy** nó vừa C vừa A. Điều đó **không** phá định lý CAP: khi phân vùng thật sự xảy ra, Spanner vẫn chọn C.

Nhắc lại hiểu lầm 4: các nhãn này là **tóm tắt cho cấu hình mặc định**, không phải sự thật bất biến. Luôn hỏi "với cấu hình nào, cho thao tác nào".

---

## 7. Các mức nhất quán, mỗi mức một timeline

"Nhất quán" không phải công tắc bật/tắt mà là một **thang** các đảm bảo. Mỗi mức trả lời câu hỏi: **một lần đọc được phép trả về những giá trị nào?**

Quy ước vẽ: mỗi thao tác là một đoạn `|-----|` từ lúc client **gửi** đến lúc **nhận trả lời**. Thời gian tính bằng mili-giây sau 20:00:00.

### 7.1. Linearizable (tuyến tính hóa)

**Định nghĩa:** mỗi thao tác có vẻ như xảy ra **tức thời** tại **một điểm** nằm đâu đó trong đoạn của nó, và mọi client thấy các thao tác theo **cùng một thứ tự**, thứ tự đó khớp với thời gian thật.

Hệ quả dễ dùng:

1. Một thao tác **kết thúc trước** khi thao tác khác **bắt đầu** thì phải đứng trước trong thứ tự.
2. Hai thao tác **chồng lấn** thì thứ tự nào cũng được, nhưng một khi có ai đã thấy giá trị mới thì mọi lần đọc bắt đầu sau đó **không được** thấy lại giá trị cũ.

**Timeline hợp lệ:**

```
u1  giữ A1      |──────────────|            ghi: A1 = HELD(u1)
               100            140
u2  đọc A1                         |────|   → HELD     (bắt đầu 150 > 140: BẮT BUỘC thấy HELD)
                                  150  160
u3  đọc A1          |──────|                → AVAILABLE (chồng lấn với lần ghi: được phép,
                   110    130                  coi như đọc xảy ra trước điểm ghi)
```

**Timeline vi phạm** (đây chính là đọc từ replica chậm, [G9.02](02-replication-sharding.md)):

```
u1  giữ A1      |──────────────|
               100            140
u2  đọc A1 (replica)               |────|   → AVAILABLE  ✗  bắt đầu sau khi ghi đã xong
                                  150  160
```

**Khi nào TicketHub cần:** quyết định "A1 còn trống không" ngay trước khi giữ hoặc xác nhận. Cách đạt: mọi quyết định đi qua **một** nơi duy nhất (một key Redis trên primary với `SET NX`; một dòng hoặc ràng buộc duy nhất trên PostgreSQL leader).

**Linearizable khác serializable.** Hai từ này hay bị lẫn:

| | Linearizability | Serializability ([G4.06](../gd4-backend/06-transaction.md)) |
|---|---|---|
| Nói về | Từng thao tác trên **một** đối tượng (một ghế, một key) | **Transaction** đụng nhiều đối tượng |
| Đảm bảo | Độ mới: khớp thời gian thật | Kết quả như thể các transaction chạy **lần lượt** theo **một thứ tự nào đó**, không nhất thiết khớp thời gian thật |
| Kết hợp cả hai | Gọi là **strict serializability** (Spanner gọi là *external consistency*) | |

**"Strong consistency"** là từ không có định nghĩa chuẩn. Đa số người dùng nó để chỉ linearizability; một số dùng cho serializability hoặc cả hai. Khi viết design doc, dùng từ chính xác, hoặc định nghĩa rõ bạn muốn nói gì.

### 7.2. Sequential consistency (nhất quán tuần tự), lướt qua

Mọi client thấy các thao tác theo **cùng một thứ tự**, và thứ tự đó tôn trọng thứ tự thao tác **của từng client**, nhưng **không** buộc khớp thời gian thật giữa các client khác nhau. Yếu hơn linearizable một bậc. Ít gặp trong thiết kế ứng dụng web; biết tên là đủ.

### 7.3. Causal consistency (nhất quán nhân quả)

**Định nghĩa:** nếu thao tác X **có thể đã gây ra** thao tác Y (ví dụ Y được thực hiện sau khi đã đọc kết quả của X, hoặc cùng một client làm X rồi làm Y), thì không ai được thấy Y mà **không** thấy X. Các thao tác không liên quan nhân quả (đồng thời) thì các client có thể thấy theo thứ tự khác nhau.

**Timeline TicketHub:** u1 hủy booking A1; hệ thống thấy A1 trống, tự động giữ A1 cho u7 đứng đầu hàng chờ (SEAT-07).

```
Leader:   (1) hủy b-1, A1 = AVAILABLE   →   (2) giữ A1 cho u7 (đọc thấy (1) rồi mới làm)

Replica X nhận cả (1) và (2):        A1: u1 đã hủy, u7 đang giữ          ✓
Replica Y mới nhận (1):              A1: u1 đã hủy, A1 trống              ✓ (cũ, nhưng hợp lý)
Replica Z nhận (2) trước (1):        A1: u1 VẪN CÓ VÉ, u7 CŨNG đang giữ   ✗ vi phạm nhân quả
```

Trên replica Z, người tổ chức xem báo cáo sẽ thấy một tình huống "không thể xảy ra": một ghế vừa có vé vừa đang được giữ cho người khác. (Replication của PostgreSQL áp dụng WAL theo **đúng thứ tự**, nên không bao giờ rơi vào trường hợp Z. Nguy cơ này xuất hiện khi dữ liệu đi qua nhiều đường khác nhau, ví dụ qua các message queue song song ở M6.)

Causal consistency đáng chú ý vì nó là một trong những mức **mạnh nhất** còn giữ được khả dụng khi có phân vùng (với điều kiện mỗi client gắn bó với một node). Linearizable thì không.

### 7.4. Read-your-writes (đọc thấy chính lần ghi của mình)

**Định nghĩa:** sau khi một client ghi thành công, mọi lần đọc **của chính client đó** đều thấy lần ghi ấy (hoặc mới hơn). Không hứa gì với client khác.

```
u1  xác nhận b-3   |────────|
                   0        30
u1  đọc "Vé của tôi"            |──|  → phải có b-3       (cùng client: bắt buộc)
                               60  70
u9  đọc danh sách booking           |──|  → có hay không có b-3 đều được (client khác)
                                   65  75
```

Bug vi phạm và ba cách sửa đã đi kỹ ở [G9.02](02-replication-sharding.md), mục 5.

### 7.5. Monotonic reads (đọc đơn điệu)

**Định nghĩa:** nếu một client đã đọc thấy một giá trị, các lần đọc **sau đó của chính client ấy** không bao giờ thấy giá trị **cũ hơn**.

```
u5 đọc A1 (replica R1, nhanh)   → BOOKED
u5 đọc A1 (replica R2, chậm)    → AVAILABLE   ✗ "thời gian chạy lùi"
```

Cách sửa: gắn mỗi client với một replica ([G9.02](02-replication-sharding.md), mục 5.3).

Read-your-writes và monotonic reads (cùng hai đảm bảo khác ít gặp hơn là *monotonic writes* và *writes-follow-reads*) được gọi chung là **session guarantees** (đảm bảo theo phiên): chúng chỉ hứa với **từng client**, nên rẻ hơn nhiều so với linearizable.

### 7.6. Eventual consistency (nhất quán cuối cùng)

**Định nghĩa:** nếu **ngừng ghi**, thì **cuối cùng** mọi bản sao sẽ có cùng giá trị.

Đọc kỹ những gì nó **không** hứa:

- Không hứa **bao lâu**: "cuối cùng" có thể là 5 ms hoặc 5 phút.
- Không hứa gì về những gì bạn đọc **trong lúc chờ**: có thể cũ, có thể lùi (vi phạm monotonic reads), có thể không thấy chính lần ghi của mình.
- Không nói hai lần ghi xung đột được **hòa giải ra sao**: nếu bằng LWW thì một lần ghi bị mất (mục 5.3).

**Timeline TicketHub:** số "Khu Standard còn ... ghế" hiển thị trên trang sự kiện, lấy từ cache ở hai AZ.

```
Thời điểm      Thật sự còn   Cache AZ-1   Cache AZ-2
20:00:00.0        340           340          340
20:00:00.5        331           331          340      ← lệch nhau
20:00:01.0        325           325          331
20:00:01.5        325           325          325      ← (giả sử ngừng bán vài giây) hội tụ
```

Khách ở AZ-2 thấy "340" trong khi thật ra chỉ còn 331. **Chấp nhận được**, vì con số này chỉ để xem; quyết định giữ ghế đi qua nguồn sự thật. Đây là chỗ đúng cho eventual consistency.

### 7.7. Bản đồ các mức

```
                 Linearizable          ← không giữ được A khi phân vùng (CP)
                      │
                 Sequential            ← không giữ được A khi phân vùng
                      │
                   Causal              ← giữ được A nếu client gắn với một node
                      │
     ┌────────────────┼──────────────────┐
 Read-your-writes  Monotonic reads   Monotonic writes ...   (session guarantees)
     └────────────────┼──────────────────┘
                      │
                  Eventual             ← luôn giữ được A
```

Mũi tên đi xuống nghĩa là "mạnh hơn bao hàm yếu hơn": một hệ linearizable thì tự động thỏa mọi mức bên dưới. (Bản đồ đã đơn giản hóa; bản đầy đủ ở jepsen.io/consistency.)

### 7.8. Áp vào TicketHub

| Dữ liệu / thao tác | Mức cần | Vì sao | Cách đạt |
|---|---|---|---|
| Giữ ghế (quyết định A1 có trống) | **Linearizable** | Bán trùng là lỗi nghiêm trọng nhất | Redis primary `SET NX` (Lua all-or-nothing) |
| Xác nhận booking | **Linearizable** + transaction | Tiền và vé | PostgreSQL leader, ràng buộc duy nhất, follower đồng bộ |
| Thanh toán | Linearizable + idempotent | Tiền | Transaction + idempotency key ([G4.12](../gd4-backend/12-idempotency-retry.md)) |
| Cấp ghế cho người đầu hàng chờ | **Linearizable** khi cấp | Không cấp một ghế cho hai người | Cùng đường với giữ ghế |
| "Vé của tôi" | **Read-your-writes** | Khách phải thấy vé vừa mua | Định tuyến theo LSN ([G9.02](02-replication-sharding.md)) |
| Sơ đồ ghế để xem | Eventual, nên có monotonic reads | Cũ ~1 giây chấp nhận được | Cache nhiều tầng, gắn khách với replica |
| Số ghế còn lại, lượt xem | **Eventual** | Chỉ để xem | Cache, replica |
| Email xác nhận | Eventual (nhưng **chắc chắn tới**) | Tới sau vài giây không sao | Outbox + queue ([G9.05](05-pattern-phan-tan.md)) |
| Báo cáo doanh thu | Eventual | Trễ một phút không sao | Replica riêng / kho phân tích |

> ✅ **Tự kiểm tra 7:** Mỗi tình huống vi phạm mức nào? (a) Khách đổi mật khẩu, đăng nhập lại ngay thì mật khẩu mới bị báo sai. (b) Hai người cùng xem trang, một người thấy giá vé mới, người kia vẫn thấy giá cũ thêm 3 giây. (c) Bình luận "Mình cũng vậy!" hiện ra trước bình luận nó trả lời.
> <details><summary>Đáp án</summary>(a) Read-your-writes (chính người ghi không thấy lần ghi của mình). Với mật khẩu còn là vấn đề bảo mật: phiên cũ phải bị vô hiệu hóa ngay. (b) Không vi phạm read-your-writes hay monotonic reads (hai người khác nhau); đây là hành vi bình thường của eventual consistency. Chỉ vi phạm linearizable. Chấp nhận được với việc xem giá, miễn giá tính tiền lúc xác nhận đọc từ nguồn sự thật. (c) Causal consistency: câu trả lời phụ thuộc nhân quả vào câu hỏi.</details>

---

## 8. Bên trong: hệ CP làm thế nào để không có hai sự thật

### 8.1. Vì sao cần đa số

Để chọn C khi phân vùng, hệ thống phải bảo đảm **không bao giờ có hai nhóm node cùng chấp nhận ghi** cho cùng một dữ liệu. Cách phổ biến nhất: chỉ chấp nhận ghi khi được **đa số** (quá nửa) số node xác nhận.

Lý do toán học rất đơn giản: **hai nhóm đa số bất kỳ luôn có ít nhất một node chung**. Với 5 node, đa số là 3; hai nhóm 3 node trong 5 node chắc chắn trùng nhau ít nhất 1 node. Vì vậy không thể có hai nhóm tách rời cùng đạt đa số.

### 8.2. Từng bước: cụm 5 node, phân vùng 3 | 2

Thuật toán đồng thuận **Raft** (dùng trong etcd, mà Patroni dùng để bầu leader PostgreSQL) hoạt động đại ý như sau:

```
Bước 0. Cụm 5 node: n1 là leader (nhiệm kỳ 1). Mọi ghi đi qua n1,
        n1 chỉ coi một lần ghi là "đã commit" khi ≥ 3 node (kể cả n1) đã lưu nó.

Bước 1. Phân vùng: {n1, n2} | {n3, n4, n5}

Bước 2. Phía {n1, n2}:
        n1 vẫn tưởng mình là leader, nhận ghi mới, gửi cho n2.
        Chỉ được 2/5 xác nhận < 3 → KHÔNG commit được → client chờ rồi lỗi.  (phía thiểu số: mất A)

Bước 3. Phía {n3, n4, n5}:
        Không nghe thấy leader trong một khoảng thời gian → n3 ứng cử nhiệm kỳ 2.
        Được n4, n5 bầu → 3/5 phiếu → n3 thành leader nhiệm kỳ 2.
        Ghi mới được 3/5 xác nhận → commit.                                    (phía đa số: vẫn phục vụ)

Bước 4. Mạng nối lại:
        n1 thấy nhiệm kỳ 2 > nhiệm kỳ 1 → tự xuống làm follower.
        Các ghi chưa commit của n1 (từ bước 2) bị bỏ; n1, n2 chép lại log từ n3.
        Kết quả: một lịch sử duy nhất, không ghi nào đã báo thành công bị mất.
```

Để ý bước 2: client của n1 **không** nhận được "OK" cho những lần ghi bị bỏ ở bước 4, vì chúng chưa bao giờ đạt đa số. Đó là cái giá CP: chờ và lỗi, đổi lấy không bao giờ nói dối.

### 8.3. Áp vào TicketHub

PostgreSQL **tự nó** không chạy đồng thuận giữa các node. Ở M8, cụm PostgreSQL đạt hành vi "CP cho việc ghi" nhờ ghép:

- **Một leader duy nhất** nhận ghi (không có multi-leader).
- **Bầu leader bằng đa số** qua Patroni + etcd (etcd chạy Raft trên 3 hoặc 5 node, đặt ở **ít nhất 3 AZ** để mất một AZ vẫn còn đa số).
- **Fencing:** leader không gia hạn được khóa trong etcd thì tự hạ cấp ([G9.02](02-replication-sharding.md), mục 6.3).
- **Follower đồng bộ** để leader mới có mọi booking đã báo thành công.

Một chi tiết hay bị bỏ qua: với **hai** AZ như mục 1.1, nếu đặt etcd 2 node ở AZ-1 và 1 node ở AZ-2, thì mất AZ-1 đồng nghĩa mất đa số, AZ-2 không tự lên làm leader được. Muốn chịu được mất trọn một AZ thì cần ít nhất **3** AZ cho thành phần bầu leader.

### 8.4. Kiểm thử hành vi khi phân vùng

Không thể tin một hệ thống "CP" chỉ vì tài liệu nói vậy. Dự án **Jepsen** của Kyle Kingsbury chuyên cắt mạng có chủ đích các database thật và kiểm tra lịch sử thao tác có linearizable hay không; nhiều hệ thống đã bị phát hiện mất dữ liệu đã xác nhận. Ở quy mô TicketHub, bạn có thể dùng **Toxiproxy** (công cụ mã nguồn mở của Shopify) đặt giữa app và Redis/PostgreSQL để thêm độ trễ hoặc cắt kết nối trong integration test, hoặc ngắt mạng container trong Docker Compose ở M9.

---

## 9. Luyện tập

### Bài 1: lịch sử nào linearizable? (trên giấy)

Ghế A1 ban đầu `AVAILABLE`. Mỗi lịch sử có một lần ghi `W` (u1 giữ A1, thành công) và vài lần đọc. Số là mili-giây `[bắt đầu, kết thúc]`. Với mỗi lịch sử, trả lời **linearizable hay không**, và nếu có thì chỉ ra một thứ tự hợp lệ.

| Lịch sử | W: u1 giữ A1 | Các lần đọc |
|---|---|---|
| H1 | [100, 140] | u2 [150, 160] → `AVAILABLE` |
| H2 | [100, 140] | u2 [120, 130] → `AVAILABLE` |
| H3 | [100, 140] | u2 [110, 130] → `HELD`; u3 [132, 138] → `AVAILABLE` |
| H4 | [100, 140] | u2 [110, 130] → `AVAILABLE`; u3 [120, 138] → `HELD` |

<details>
<summary>💡 Gợi ý</summary>

Với mỗi thao tác, chọn một **điểm** nằm trong đoạn của nó. Lịch sử linearizable nếu chọn được các điểm sao cho: xếp theo thứ tự các điểm, mỗi lần đọc trả về giá trị của lần ghi gần nhất đứng trước nó (hoặc `AVAILABLE` nếu chưa có ghi nào).

</details>

<details>
<summary>🔑 Đáp án</summary>

- **H1: không.** u2 bắt đầu lúc 150, sau khi W đã kết thúc lúc 140. Điểm của W ≤ 140 < 150 ≤ điểm của u2, nên u2 phải thấy `HELD`.
- **H2: có.** u2 chồng lấn với W. Chọn điểm u2 = 125, điểm W = 135: u2 đứng trước W, thấy `AVAILABLE`.
- **H3: không.** u2 thấy `HELD` nên điểm W < điểm u2 ≤ 130. u3 bắt đầu lúc 132 > 130, nên điểm u3 > điểm W, u3 phải thấy `HELD`. Nó thấy `AVAILABLE`: vi phạm. Đây là kiểu lỗi "một người đã thấy giá trị mới, người đến sau lại thấy giá trị cũ", điển hình khi hai lần đọc đi vào hai replica khác nhau.
- **H4: có.** Chọn u2 = 115 (trước W, thấy `AVAILABLE`), W = 125, u3 = 135 (sau W, thấy `HELD`). Mọi điểm nằm trong đoạn của mình.

</details>

### Bài 2: mô phỏng CP, AP và last-write-wins

Viết `PartitionLab.java`:

- `record Versioned(String owner, long ts)`.
- `Node` có tên, `Map<String, Versioned> data`, và `clockSkew` (đồng hồ node chạy nhanh bao nhiêu giây).
- `Cluster(boolean cpMode, Node... nodes)` lưu "node nào với tới node nào"; `partition(side1, side2)`, `heal()`.
- `hold(via, seat, customer, now)`: lấy các node `via` với tới được. Ở chế độ CP, nếu số node đó **không quá nửa** tổng số node thì từ chối. Nếu ghế đã có chủ trên `via` thì báo. Ngược lại ghi `Versioned(customer, now + via.clockSkew)` vào mọi node với tới được.
- `healAndMerge()`: nối lại mạng, gộp dữ liệu bằng last-write-wins (ts lớn hơn thắng), ghi kết quả vào mọi node.
- Ba kịch bản ở mục 5.3, phân vùng `{A} | {B, C}`, u1 qua A lúc 1000, u2 qua B lúc 1002.

**Kết quả mong đợi:** đúng như khối kết quả ở mục 5.3.

**Mở rộng:** (a) đổi phân vùng thành `{A, B} | {C}`, u1 qua A, u2 qua C, chế độ CP: ai thành công? (b) Với 4 node chia `{A, B} | {C, D}` ở chế độ CP, chuyện gì xảy ra, và rút ra gì về số node nên chọn?

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
import java.util.*;

public class PartitionLab {

  /** Giá trị kèm "dấu thời gian" theo đồng hồ của node đã nhận lần ghi. */
  record Versioned(String owner, long ts) {}

  static final class Node {
    final String name;
    final Map<String, Versioned> data = new HashMap<>();
    long clockSkew; // đồng hồ node này nhanh hơn giờ thật bao nhiêu

    Node(String name) { this.name = name; }
  }

  static final class Cluster {
    final List<Node> nodes;
    final Map<String, Set<String>> canReach = new HashMap<>();
    final boolean cpMode;

    Cluster(boolean cpMode, Node... nodes) {
      this.cpMode = cpMode;
      this.nodes = List.of(nodes);
      heal();
    }

    void partition(Set<String> side1, Set<String> side2) {
      for (String a : side1) canReach.put(a, side1);
      for (String b : side2) canReach.put(b, side2);
    }

    void heal() {
      Set<String> all = new HashSet<>();
      for (Node n : nodes) all.add(n.name);
      for (Node n : nodes) canReach.put(n.name, all);
    }

    /** Khách gửi "giữ ghế" tới node `via` lúc giờ thật `now`. */
    String hold(Node via, String seat, String customer, long now) {
      List<Node> reachable =
          nodes.stream().filter(n -> canReach.get(via.name).contains(n.name)).toList();
      if (cpMode && reachable.size() * 2 <= nodes.size()) {
        return customer + " @" + via.name + ": TỪ CHỐI (chỉ thấy " + reachable.size() + "/"
            + nodes.size() + " node, không đủ đa số)";
      }
      Versioned cur = via.data.get(seat);
      if (cur != null) return customer + " @" + via.name + ": ghế đã bị " + cur.owner() + " giữ";
      Versioned v = new Versioned(customer, now + via.clockSkew);
      for (Node n : reachable) n.data.put(seat, v); // ghi vào mọi node với tới được
      return customer + " @" + via.name + ": OK (ghi vào " + reachable.size() + " node, ts=" + v.ts() + ")";
    }

    /** Hết phân vùng: các node trao đổi dữ liệu, xung đột giải bằng last-write-wins. */
    void healAndMerge() {
      heal();
      Map<String, Versioned> merged = new HashMap<>();
      for (Node n : nodes)
        n.data.forEach((k, v) -> merged.merge(k, v, (a, b) -> a.ts() >= b.ts() ? a : b));
      for (Node n : nodes) n.data.putAll(merged);
    }

    String state(String seat) {
      StringBuilder sb = new StringBuilder();
      for (Node n : nodes) sb.append(n.name).append('=').append(n.data.get(seat)).append("  ");
      return sb.toString().trim();
    }
  }

  static void scenario(String title, boolean cp, long skewA) {
    Node a = new Node("A"), b = new Node("B"), c = new Node("C");
    a.clockSkew = skewA;
    Cluster cl = new Cluster(cp, a, b, c);
    System.out.println("== " + title + " ==");
    cl.partition(Set.of("A"), Set.of("B", "C"));
    System.out.println(cl.hold(a, "A1", "u1", 1000)); // u1 ở phía A, giây 1000
    System.out.println(cl.hold(b, "A1", "u2", 1002)); // u2 ở phía B, 2 giây sau
    System.out.println("Trong phân vùng: " + cl.state("A1"));
    cl.healAndMerge();
    System.out.println("Sau khi nối lại:  " + cl.state("A1"));
    System.out.println();
  }

  public static void main(String[] args) {
    scenario("CP: phía thiểu số từ chối", true, 0);
    scenario("AP + last-write-wins, đồng hồ đúng", false, 0);
    scenario("AP + last-write-wins, đồng hồ A nhanh 5 giây", false, 5);
  }
}
```

**Mở rộng (a):** phía `{A, B}` có 2/3 node, là đa số: u1 thành công. Phía `{C}` có 1/3: u2 bị từ chối. Phía nào có đa số thì phía đó phục vụ, không phụ thuộc ai gửi trước.

**Mở rộng (b):** mỗi phía có 2/4 node, **không phía nào** quá nửa, nên **cả hai** phía từ chối: toàn bộ hệ thống không ghi được. Đó là lý do cụm đồng thuận dùng số node **lẻ** (3, 5): 4 node chịu được mất 1 node, y như 3 node, nhưng lại có thể bị chia đôi đều. Thêm node thứ 4 tốn tiền mà không tăng khả năng chịu lỗi.

</details>

### Bài 3: chọn CP/AP và mức nhất quán (trên giấy)

Với mỗi tính năng, chọn: hành vi khi phân vùng (CP/AP), mức nhất quán cần, và một câu lý do. (a) Hàng chờ: vị trí của tôi trong hàng; (b) hàng chờ: cấp ghế cho người đầu hàng; (c) bộ đếm "1.234 người đang xem Rock Night"; (d) đổi mật khẩu; (e) người tổ chức sửa giờ diễn; (f) mã giảm giá chỉ dùng được 100 lần.

<details>
<summary>🔑 Đáp án</summary>

| Tính năng | Khi phân vùng | Mức | Lý do |
|---|---|---|---|
| (a) Vị trí trong hàng chờ | AP | Eventual, nên có monotonic reads | Chỉ để xem; vị trí nhảy lùi làm khách hoang mang nên gắn khách với một replica |
| (b) Cấp ghế cho người đầu hàng | **CP** | Linearizable | Không được cấp một ghế cho hai người; cùng đường với giữ ghế |
| (c) Bộ đếm người xem | AP | Eventual | Sai vài trăm không ai biết; có thể đếm gần đúng |
| (d) Đổi mật khẩu | **CP** | Linearizable (ít nhất read-your-writes, và phiên cũ bị vô hiệu ngay) | Bảo mật: mật khẩu cũ không được tiếp tục dùng ở node nào |
| (e) Sửa giờ diễn | Ghi: CP. Hiển thị: AP | Ghi linearizable; đọc eventual nhưng phải causal với các thông báo liên quan | Giờ hiển thị cũ vài giây chấp nhận được; nhưng email "đổi giờ" phải gửi sau khi giờ mới đã được lưu |
| (f) Mã giảm giá 100 lần | **CP** | Linearizable cho bộ đếm lượt dùng | Giống bán ghế: tài nguyên có hạn, đếm sai là mất tiền. Hoặc chọn AP và chấp nhận vượt một chút, nếu kinh doanh đồng ý (bù trừ, mục 5.4) |

</details>

### Bài 4: tìm hiểu lầm

Mỗi câu sau sai ở đâu? Viết lại cho đúng.

1. "Hệ thống của chúng ta là CA vì chạy trong một datacenter tốt."
2. "Ta dùng PostgreSQL nên hệ thống là CP."
3. "Eventual consistency nghĩa là dữ liệu sẽ đúng sau vài giây."
4. "Chọn AP nên không cần quan tâm nhất quán nữa."
5. "Transaction SERIALIZABLE thì đọc từ replica cũng thấy dữ liệu mới nhất."

<details>
<summary>🔑 Đáp án</summary>

1. Datacenter tốt làm phân vùng **hiếm**, không làm nó **không thể**. Câu đúng: "khi phân vùng xảy ra, hệ thống của ta làm X cho thao tác ghi và Y cho thao tác đọc".
2. Nhãn phụ thuộc cấu hình và thao tác. Ghi qua một leader, quyết định trên leader: hành vi kiểu CP. Đọc từ replica bất đồng bộ: không linearizable. Phía không với tới leader: không khả dụng cho ghi. Mô tả từng đường đi thay vì dán nhãn.
3. Eventual consistency không hứa **thời gian** hội tụ, cũng không hứa gì về những gì đọc được trong lúc chờ, và chỉ hội tụ khi **ngừng ghi**. "Vài giây" là quan sát thực tế lúc bình thường, không phải đảm bảo.
4. AP chỉ bỏ linearizability khi phân vùng. Vẫn cần chọn và đảm bảo các mức yếu hơn (read-your-writes, monotonic reads, causal) và một chiến lược hòa giải xung đột không làm mất dữ liệu quan trọng.
5. Serializability nói về thứ tự **giữa các transaction**, không nói về **độ mới** so với thời gian thật. Replica bất đồng bộ chạy transaction SERIALIZABLE trên một bản chụp cũ vẫn trả dữ liệu cũ. (Trong PostgreSQL, hot standby thậm chí không hỗ trợ mức SERIALIZABLE cho truy vấn của nó.)

</details>

### Bài 5: tính giá của EC

Giao dịch xác nhận booking gồm 3 lệnh commit tuần tự (tạo booking, cập nhật outbox, cập nhật thống kê; giả sử viết chưa gộp). Vòng mạng giữa hai AZ là 1,5 ms; tới khu vực khác là 40 ms. Với `synchronous_commit = on` và follower đồng bộ ở (a) AZ khác, (b) khu vực khác: mỗi lần xác nhận chậm thêm bao nhiêu? Đề xuất hai cách giảm.

<details>
<summary>🔑 Đáp án</summary>

Mỗi commit chờ thêm một vòng mạng tới follower đồng bộ. (a) 3 × 1,5 = **4,5 ms**: không đáng kể so với tổng thời gian request. (b) 3 × 40 = **120 ms**: khách cảm nhận được, và theo Little's Law ([G9.01](01-scale.md)) số kết nối DB bị giữ cũng tăng tương ứng. Cách giảm: (1) **gộp** thành một transaction duy nhất (booking và outbox **phải** cùng transaction theo pattern outbox, xem [G9.05](05-pattern-phan-tan.md)), chỉ trả giá một vòng mạng; (2) chỉ dùng mức đồng bộ cho giao dịch quan trọng: `SET LOCAL synchronous_commit = local` cho phần cập nhật thống kê; (3) đặt follower đồng bộ ở AZ khác cùng khu vực, còn bản sao ở khu vực khác thì để bất đồng bộ cho mục đích phục hồi thảm họa.

</details>

---

## 10. Áp dụng vào TicketHub: mục "nhất quán và sự cố" trong design doc M8

Phần này đi qua **các quyết định**; bạn tự viết bằng số liệu và cấu hình thật ở M8.

### 10.1. Quyết định 1: ma trận nhất quán

Đưa bảng ở mục 7.8 vào design doc, thêm cột **"khi phân vùng"** và **"khách thấy gì"**:

| Endpoint | Mức | Khi không với tới nguồn sự thật | Khách thấy |
|---|---|---|---|
| `POST /events/{id}/holds` | Linearizable | Từ chối sau timeout | `503`, nút "Thử lại" (cùng `Idempotency-Key`) |
| `POST /bookings` | Linearizable + transaction | Từ chối | `503`, giữ nguyên lượt giữ để thử lại trước khi hết hạn |
| `GET /me/bookings` | Read-your-writes | Đọc leader; không có leader thì báo lỗi rõ ràng | "Không tải được, thử lại" (không hiển thị danh sách rỗng giả) |
| `GET /events/{id}/seats` | Eventual | Phục vụ cache | Sơ đồ kèm "cập nhật lúc ..." |
| `GET /events` | Eventual | Phục vụ replica/cache | Bình thường |

Dòng `GET /me/bookings` đáng chú ý: khi không chắc, **báo lỗi tốt hơn trả danh sách rỗng**. Danh sách rỗng là một câu trả lời **sai** trông như đúng; khách sẽ mua lại.

### 10.2. Quyết định 2: không có multi-leader, failover theo đa số

| Phương án | Ưu | Nhược | Kết luận |
|---|---|---|---|
| Mỗi AZ một leader, đồng bộ hai chiều | Ghi được ở cả hai phía khi phân vùng | Bán trùng (mục 1.2), xung đột không gộp được | Loại |
| Failover thủ công | Không có split brain do tự động | Đêm mở bán phải có người trực và quyết trong vài giây | Dự phòng |
| **Patroni + etcd 3 node ở 3 AZ, một leader, follower đồng bộ** | Tự failover, không split brain, không mất booking đã xác nhận | Thêm thành phần vận hành | **Chọn** |

### 10.3. Quyết định 3: lưới an toàn ở PostgreSQL

Ghi rõ trong design doc: "Redis có thể mất lượt giữ khi failover (replication bất đồng bộ). Tính đúng đắn của việc bán vé **không dựa vào Redis**: ràng buộc duy nhất trên `booking_seats` tại PostgreSQL leader là lưới an toàn cuối cùng." Đây là cách nói CAP trưởng thành: biết thành phần nào không CP, và đặt đảm bảo ở thành phần đúng.

### 10.4. Test cần có

| # | Kịch bản | Cách tạo | Đạt khi |
|---|---|---|---|
| 1 | App mất kết nối Redis primary | Toxiproxy cắt kết nối app ↔ Redis | `POST /holds` trả 503 trong thời gian timeout đã định, **không** ghi vào replica; `GET /events` vẫn 200 |
| 2 | App mất kết nối PostgreSQL leader | Toxiproxy cắt app ↔ leader | `POST /bookings` trả 503; `GET /me/bookings` trả lỗi rõ ràng, **không** trả `[]` |
| 3 | Độ trễ cao chứ không đứt | Toxiproxy thêm 3 giây trễ | Timeout ở app kích hoạt đúng; client thử lại với cùng idempotency key không tạo hai lượt giữ |
| 4 | Phân vùng giữa hai AZ trong load test (M9) | Ngắt mạng giữa hai nhóm container | Không bán trùng (truy vấn kiểm tra ở [G9.01](01-scale.md), mục 10.6), không mất booking đã trả `201` |
| 5 | Leader bị cô lập, không chết | Cắt mạng leader khỏi etcd và các node khác | Leader cũ tự hạ cấp; chỉ có một leader nhận ghi tại mọi thời điểm |

### 10.5. Ghi chú cho design doc

```markdown
### Nhất quán và hành vi khi phân vùng
- Giữ ghế, xác nhận, cấp ghế từ hàng chờ: linearizable. Khi không với tới Redis primary /
  PostgreSQL leader: từ chối (503), không ghi vào bản sao. (PC/EC)
- Xem sự kiện, sơ đồ, số ghế còn: eventual, phục vụ từ cache/replica khi phân vùng. (PA/EL)
- "Vé của tôi": read-your-writes qua định tuyến LSN; khi không chắc thì báo lỗi, không trả rỗng.
- Một leader PostgreSQL, Patroni + etcd (3 node, 3 AZ), follower đồng bộ trong khu vực.
- Redis không phải CP: ràng buộc duy nhất ở PostgreSQL là lưới an toàn cuối cùng.
- Kiểm chứng: test Toxiproxy 1–3 (CI), test phân vùng 4–5 (M9 chaos).
```

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Nói "hệ thống chọn CA" | Phân vùng không phải thứ được chọn (hiểu lầm 1) | Mô tả hành vi khi phân vùng, cho từng thao tác |
| Nhầm C của ACID với C của CAP | Ràng buộc hợp lệ khác với linearizability (hiểu lầm 2) | Gọi đúng tên: "consistency (ACID)" hoặc "linearizability" |
| Dán nhãn "CP" hay "AP" cho cả database | Hành vi phụ thuộc cấu hình và thao tác (hiểu lầm 4) | "Thao tác X, cấu hình Y, khi phân vùng thì Z" |
| Một mức nhất quán cho cả hệ thống | Hoặc quá đắt (strong mọi nơi), hoặc quá nguy hiểm (eventual cho ghế) | Ma trận nhất quán theo từng luồng (mục 10.1) |
| Quyết định giữ ghế bằng dữ liệu eventual (cache, replica) | Bán trùng | Quyết định ở nguồn linearizable |
| Cho bản sao tự nhận ghi khi mất liên lạc với leader | Hai sự thật, bán trùng khi nối lại (mục 1.2) | Từ chối; failover chỉ theo đa số |
| Hòa giải xung đột bằng last-write-wins cho dữ liệu quan trọng | Âm thầm mất lần ghi; "thắng" theo đồng hồ, không theo thứ tự thật (mục 5.3) | Tránh xung đột (CP), hoặc dùng cấu trúc gộp được cho dữ liệu phù hợp |
| Trả danh sách rỗng khi không đọc được nguồn đáng tin | Câu trả lời sai trông như đúng | Báo lỗi rõ ràng |
| Cụm bầu leader với số node chẵn, hoặc chỉ 2 AZ | Chia đôi là mất đa số cả hai phía (Bài 2) | 3 hoặc 5 node, ở 3 AZ |
| Tin "CP" trên giấy mà không thử | Nhiều hệ thống từng mất dữ liệu khi bị Jepsen thử | Test cắt mạng (mục 10.4) |
| Dùng từ "strong consistency" không định nghĩa | Mỗi người hiểu một kiểu | Nói linearizable, serializable, hay strict serializable |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Giải thích định lý CAP.</summary>

Trong hệ dữ liệu có nhiều bản sao, khi xảy ra phân vùng mạng (các node còn chạy nhưng không liên lạc được với nhau), hệ thống không thể đồng thời đảm bảo **C** (linearizability: hành xử như một bản duy nhất, đọc sau khi ghi xong luôn thấy lần ghi) và **A** (mọi node còn sống đều trả lời không lỗi). Chứng minh: ghi vào N1, đọc từ N2 trong lúc phân vùng; N2 hoặc trả giá trị cũ (mất C) hoặc chờ/lỗi (mất A). Vì phân vùng không tránh được, câu hỏi thực tế là "khi phân vùng, bỏ C hay bỏ A", và nên trả lời **cho từng thao tác**. Nêu thêm: "chọn 2 trong 3" là cách nói sai; C trong CAP khác C trong ACID.

</details>

<details>
<summary><b>Q2.</b> Hệ thống bán vé nên CP hay AP?</summary>

Không chọn một cho cả hệ thống. Giữ ghế, xác nhận, cấp ghế từ hàng chờ, thanh toán: **CP**, vì bán trùng là lỗi nghiêm trọng nhất và luật nghiệp vụ là "không bao giờ bán một ghế hai lần"; phía không với tới nguồn sự thật trả 503, LB chuyển khách sang phía còn lại. Xem sự kiện, sơ đồ, số ghế còn: **AP**, phục vụ bản cũ vài giây. Nếu kinh doanh chấp nhận bán vượt rồi đền bù (như hãng bay) thì có thể AP cho cả việc bán, nhưng đó là quyết định kinh doanh.

</details>

<details>
<summary><b>Q3.</b> PACELC bổ sung gì cho CAP?</summary>

CAP chỉ nói về lúc phân vùng. PACELC: khi có phân vùng chọn A hoặc C; **khi bình thường** chọn độ trễ (L) hoặc nhất quán (C). Muốn các bản sao luôn đồng nhất thì mỗi lần ghi phải chờ chúng xác nhận, tốn thêm vòng mạng. Ví dụ TicketHub: follower đồng bộ cho giao dịch booking là EC (thêm 1–2 ms giữa hai AZ, hoặc ~40 ms nếu ở khu vực khác); đọc danh sách sự kiện từ replica bất đồng bộ là EL. Các hệ kiểu Dynamo (Cassandra, Riak) mặc định PA/EL; hệ ACID phân tán kiểu VoltDB là PC/EC.

</details>

<details>
<summary><b>Q4.</b> Linearizability khác serializability thế nào?</summary>

Linearizability: đảm bảo về **độ mới** trên **từng đối tượng**: mỗi thao tác có hiệu lực tức thời trong khoảng thời gian của nó, thứ tự khớp thời gian thật. Serializability: đảm bảo về **transaction nhiều đối tượng**: kết quả tương đương chạy lần lượt theo **một thứ tự nào đó**, không cần khớp thời gian thật (có thể trả bản chụp cũ). Có cả hai gọi là strict serializability (Spanner gọi là external consistency). Ví dụ: replica chạy transaction serializable trên dữ liệu cũ 2 giây vẫn serializable nhưng không linearizable.

</details>

<details>
<summary><b>Q5.</b> Eventual consistency là gì? Khi nào dùng được?</summary>

Nếu ngừng ghi, cuối cùng mọi bản sao có cùng giá trị. Không hứa bao lâu, không hứa gì về những gì đọc được trong lúc chờ (có thể cũ, có thể lùi), và cần một chiến lược hòa giải xung đột (last-write-wins thì mất dữ liệu). Dùng được khi dữ liệu chỉ để **xem** hoặc sai một chút không gây hậu quả: số lượt xem, số ghế còn hiển thị, kết quả tìm kiếm, báo cáo. Thường kết hợp với session guarantees (read-your-writes, monotonic reads) để trải nghiệm không kỳ quặc. Không dùng cho quyết định trên tài nguyên có hạn (ghế, tiền, mã giảm giá).

</details>

<details>
<summary><b>Q6.</b> Vì sao cụm etcd/ZooKeeper thường có 3 hoặc 5 node chứ không phải 4?</summary>

Ghi cần đa số (quá nửa) xác nhận, vì hai nhóm đa số luôn giao nhau nên không thể có hai leader cùng commit. 3 node: đa số 2, chịu mất 1. 4 node: đa số 3, vẫn chỉ chịu mất 1, và nếu bị chia đôi 2|2 thì không phía nào có đa số, cả cụm không ghi được. 5 node: đa số 3, chịu mất 2. Node thứ 4 tốn tiền mà không tăng khả năng chịu lỗi. Đặt các node ở ít nhất 3 AZ để mất trọn một AZ vẫn còn đa số.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- Phân vùng = node vẫn chạy nhưng không liên lạc được. Từ bên trong không phân biệt được chết, chậm, hay mất gói. Phân vùng sẽ xảy ra; chỉ chọn được hành vi khi nó xảy ra.
- CAP (Gilbert & Lynch 2002): khi phân vùng, không thể vừa **linearizable** vừa **mọi node còn sống đều trả lời**. "Chọn 2 trong 3" là cách nói sai.
- Bảy hiểu lầm: chọn CA; C của ACID; A là uptime; nhãn CP/AP cho cả database; không phân vùng thì không đánh đổi; AP là không có đảm bảo; CP là cả hệ thống ngừng.
- PACELC: lúc bình thường vẫn đổi độ trễ lấy nhất quán (follower đồng bộ, đọc leader).
- Thang nhất quán: linearizable → sequential → causal → session guarantees (read-your-writes, monotonic reads) → eventual. Linearizable khác serializable.
- TicketHub: CP và linearizable cho giữ ghế, xác nhận, cấp ghế, tiền; AP và eventual cho xem; read-your-writes cho "Vé của tôi". Redis không CP, nên ràng buộc ở PostgreSQL là lưới an toàn.
- Hệ CP dựa vào đa số (Raft); cụm bầu leader 3 hoặc 5 node ở 3 AZ. Phải thử bằng cắt mạng thật.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| C trong CAP là gì? | Linearizability |
| A trong CAP là gì? | Mọi request tới node còn sống đều nhận phản hồi không lỗi |
| Vì sao không "chọn CA"? | Phân vùng không phải tùy chọn; nó xảy ra |
| PACELC: chữ E-L-C nghĩa là gì? | Else (bình thường): chọn Latency hay Consistency |
| Linearizable: đọc bắt đầu sau khi ghi xong thì sao? | Bắt buộc thấy lần ghi đó |
| Linearizable khác serializable? | Độ mới trên một đối tượng, khớp thời gian thật / thứ tự giữa transaction, không cần khớp thời gian thật |
| Causal consistency cấm điều gì? | Thấy hệ quả mà không thấy nguyên nhân |
| Eventual consistency hứa gì? | Ngừng ghi thì cuối cùng các bản sao giống nhau, không hứa thời gian |
| Last-write-wins nguy hiểm vì sao? | Âm thầm bỏ lần ghi; "sau cùng" theo đồng hồ có thể lệch |
| Vì sao cụm đồng thuận dùng số node lẻ? | Node chẵn thêm vào không tăng khả năng chịu lỗi, còn có thể bị chia đôi |
| TicketHub giữ ghế: CP hay AP? | CP |
| TicketHub danh sách sự kiện: CP hay AP? | AP |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Khi đường dây giữa hai quầy vé bị đứt, vì sao quầy bán vé phải chọn giữa 'đóng cửa' và 'có thể bán trùng', và vì sao vẫn cho khách xem bảng giá được?"** Rồi giải thích thêm vì sao "ai đến trước thì được" lại khó đến vậy khi đồng hồ hai quầy lệch nhau 5 giây.

### 13.4. Luyện thêm

- Đọc bản đồ các mô hình nhất quán ở jepsen.io/consistency; với mỗi mô hình đã học trong bài, đọc trang định nghĩa của nó và đối chiếu với timeline ở mục 7.
- Đọc một báo cáo phân tích của Jepsen (jepsen.io/analyses) về một database bạn biết, chú ý phần "what they claim" và "what we found".

## Đọc thêm

- Seth Gilbert, Nancy Lynch, "Brewer's Conjecture and the Feasibility of Consistent, Available, Partition-Tolerant Web Services" (ACM SIGACT News, 2002): chứng minh gốc của CAP.
- Eric Brewer, "CAP Twelve Years Later: How the 'Rules' Have Changed" (IEEE Computer, 2012): chính tác giả giải thích lại, bác bỏ cách hiểu "chọn 2 trong 3".
- Daniel Abadi, "Consistency Tradeoffs in Modern Distributed Database System Design" (IEEE Computer, 2012): PACELC.
- Martin Kleppmann, "Please stop calling databases CP or AP" (blog, 2015).
- Martin Kleppmann, *Designing Data-Intensive Applications* (bản đầu, 2017), chương 9 "Consistency and Consensus": linearizability, CAP, thứ tự nhân quả, đồng thuận; chương 5 cho read-your-writes và monotonic reads.
- Peter Bailis, Kyle Kingsbury, "The Network is Reliable" (ACM Queue, 2014): khảo sát các sự cố phân vùng có thật.
- Diego Ongaro, John Ousterhout, "In Search of an Understandable Consensus Algorithm" (USENIX ATC 2014): bài báo Raft.
- jepsen.io/consistency: bản đồ các mô hình nhất quán và mức khả dụng tương ứng.
