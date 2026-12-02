# G10.03 — Ra quyết định theo trade-off, quản lý nợ kỹ thuật

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1,5–2 giờ · Áp dụng: mỗi ADR và mỗi retro |
| **Cần biết trước** | [G3.01 Nguyên lý thiết kế](../gd3-thiet-ke/01-nguyen-ly.md) (YAGNI) · [G3.10 ADR, design doc](../gd3-thiet-ke/10-adr-design-doc.md) · [G10.01 Viết tài liệu](01-viet-tai-lieu.md) |
| **Dùng cho** | **DOM-05** (ADR-0002) · **CONC-02** (ADR-0003, so sánh khóa thô và khóa mịn) · CONC-03 · mục "Phương án đã cân nhắc" trong mọi PR · retro DOC-04 |
| **Roadmap** | GĐ10 — "Ra quyết định theo trade-off, trình bày được lý do" · "Quản lý technical debt" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Liệt kê được và mất** của một lựa chọn kỹ thuật, và trả lời câu "tùy" bằng "tùy vào cái gì".
2. **Áp dụng khung 6 bước** để ra quyết định, gồm một **ma trận quyết định có trọng số**, và nói được giới hạn của ma trận đó.
3. **Phân biệt** quyết định "cửa một chiều" và "cửa hai chiều" để chọn tốc độ quyết định phù hợp.
4. **Phân loại** nợ kỹ thuật theo góc phần tư của Fowler, và tách được "nợ" khỏi "code bẩn".
5. **Ghi nợ thành issue** có lãi, gốc, điều kiện kích hoạt, và **tính được** khi nào trả nợ thì có lời.
6. **Giải thích** một khoản nợ bằng ngôn ngữ nghiệp vụ cho người không làm kỹ thuật.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Mọi lựa chọn đều có giá ──► 3. Khung 6 bước + ma trận
                                                          │
 6. Nợ kỹ thuật là gì ◄── 5. YAGNI và giữ cửa mở ◄── 4. Cửa một chiều / hai chiều
       │
       ▼
 7. Góc phần tư nợ ──► 8. Ghi nợ, tính lãi, trả nợ ──► 9. Những thứ không được vay
                                                          │
 13. Phỏng vấn ◄── 12. Sai lầm ◄── 11. Áp dụng TicketHub ◄── 10. Luyện tập
       │
       ▼
 14. Ôn tập
```

---

## 1. Bài toán: chọn cách khóa ở CONC-02

### 1.1. Tình huống

CONC-01 đã cho bạn thấy tận mắt: 100 thread cùng giữ ghế A1, và **nhiều hơn một** thread thành công. CONC-02 yêu cầu sửa bằng cơ chế đồng bộ, làm hai cách (khóa thô một mutex cho cả sự kiện, và khóa mịn theo từng ghế), đo thông lượng, rồi ghi kết quả vào **ADR-0003**.

Câu hỏi: dùng cách nào làm mặc định cho TicketHub?

### 1.2. Ba cách quyết định "ngây thơ"

**Cách A: theo sở thích hoặc một bài blog.** "Khóa mịn nhanh hơn, ai cũng biết." Có thể đúng, có thể sai: khóa mịn nhanh hơn **khi nhiều khách giữ các ghế khác nhau cùng lúc**. Ở M0, CLI chỉ có một người gõ lệnh. Và khóa mịn mang theo nguy cơ deadlock khi giữ nhiều ghế (backlog phải ghi rõ "khóa theo thứ tự cố định"). Chọn theo cảm tính là trả giá mà không biết mình đang trả.

**Cách B: phân tích mãi không dừng.** Đọc thêm về lock striping, `StampedLock`, CAS, rồi lại thêm một benchmark... Hai tuần sau vẫn chưa có code. Trong khi đây là quyết định **dễ đảo ngược** ở M0: cả hai cách đều nằm sau cùng một method `Event.hold(...)`.

**Cách C: làm nhanh một cách, không ghi lại.** Ba tháng sau, sang M3, không ai nhớ vì sao chọn khóa thô, đã đo gì, có định xem lại không. Quyết định trở thành "vì code nó vậy".

### 1.3. Ý tưởng then chốt

Hình dung bạn chọn cách đi làm: xe máy, xe buýt, hay gọi xe. Không có cách nào "tốt nhất". Trời mưa to và đang gấp thì gọi xe. Tiết kiệm tiền và không vội thì xe buýt. Câu trả lời đúng phụ thuộc vào **tiêu chí hôm nay** và **cái giá bạn chấp nhận**.

Kỹ sư cũng vậy. Câu trả lời của kỹ sư nhiều kinh nghiệm cho hầu hết câu hỏi thiết kế là **"tùy"**. Nhưng "tùy" chỉ có giá trị khi đi kèm ba thứ: **tùy vào tiêu chí nào**, **với bối cảnh này thì chọn gì**, và **khi nào thì xem lại**.

---

## 2. Mọi lựa chọn đều có giá

| Lựa chọn trong TicketHub | Được | Mất |
|---|---|---|
| Tách 3 lớp (DOM-05) | Test use case không cần CLI; thêm REST ở M3 không sửa domain | Thêm interface, thêm file, code nối dây trong `TicketHubApp` |
| Khóa thô (một khóa cho cả sự kiện) | Đơn giản, dễ chứng minh đúng, không deadlock | Mọi lượt giữ ghế trong một sự kiện phải xếp hàng |
| Khóa mịn (khóa theo ghế) | Khách giữ ghế khác nhau không chặn nhau | Phải khóa theo thứ tự cố định để tránh deadlock; khó review hơn |
| Optimistic CAS (CONC-03) | Không chặn thread, nhanh khi ít tranh chấp | Khi nhiều người tranh **cùng một ghế**, thử lại liên tục |
| Min-heap cho lượt giữ (SEAT-03) | Xem lượt sớm nhất O(1), thêm O(log n) | Không xóa ở giữa được, phải xóa lười (rác tồn tại một lúc) |
| Lưu trong bộ nhớ ở M0 | Không cần DB, chạy ngay | Mất dữ liệu khi tắt (DOC-03 lưu ra file JSON để bù một phần) |
| Squash merge (ADR-0001) | Mỗi story một commit, dễ revert | Mất chi tiết từng commit trên nhánh |

Bài tập nhỏ khi đọc bảng: với mỗi dòng, hỏi *"trong bối cảnh nào thì cột Mất trở nên quan trọng hơn cột Được?"*. Ví dụ, khóa thô trở nên tệ khi một sự kiện có hàng nghìn khách giữ ghế khác nhau cùng lúc, tức là đợt flash sale ở M8, chưa phải ở M0.

---

## 3. Khung 6 bước, với một ví dụ tính đầy đủ

### 3.1. Sáu bước

1. **Vấn đề thật là gì?** Và có cần giải quyết **bây giờ** không?
2. **Tiêu chí**, theo thứ tự quan trọng. Tách riêng **tiêu chí bắt buộc** (không đạt thì loại ngay) khỏi **tiêu chí so sánh**.
3. **Ít nhất 2–3 phương án**, kể cả "không làm gì" nếu hợp lý.
4. **Đánh giá** theo tiêu chí. **Đo** khi có thể (benchmark, thử nghiệm nhỏ).
5. **Chọn và ghi lại** (ADR hoặc mô tả PR): bối cảnh, quyết định, hệ quả, phương án bị loại.
6. **Điều kiện xem lại**: điều quan sát được mà nếu xảy ra thì quyết định cần xem lại.

### 3.2. Ví dụ: chọn cách khóa mặc định ở M0

**Bước 1, vấn đề:** nhiều thread cùng giữ một ghế có thể cùng thành công (CONC-01). Cần sửa **bây giờ**, vì đây là tính đúng.

**Bước 2, tiêu chí:**
- **Bắt buộc:** đúng (100 lần chạy, lần nào cũng chỉ một người giữ được ghế). Phương án nào không đạt thì loại, không chấm điểm.
- **So sánh**, kèm trọng số (1 = ít quan trọng, 3 = rất quan trọng, đặt theo bối cảnh M0):

| Tiêu chí | Trọng số | Vì sao trọng số này |
|---|---|---|
| Đơn giản, dễ review | 3 | Làm một mình, code phải tự đọc lại được; M0 là giai đoạn học |
| Thông lượng khi nhiều khách giữ **ghế khác nhau** cùng lúc | 2 | Quan trọng về sau, nhưng M0 là CLI một người dùng |
| Rủi ro deadlock thấp | 2 | Deadlock rất khó tái hiện và debug |
| Ít công làm | 1 | Có thời gian, nhưng không vô hạn |

**Bước 3, phương án:** A khóa thô theo sự kiện; B khóa mịn theo ghế (khóa theo thứ tự cố định); C optimistic CAS với trường `version`.

**Bước 4, đánh giá.** Điểm 1–5, **5 là tốt nhất** với tiêu chí đó (rủi ro deadlock thấp thì điểm cao):

| Tiêu chí (trọng số) | A. Khóa thô | B. Khóa mịn | C. CAS |
|---|---|---|---|
| Đơn giản (×3) | 5 → 15 | 2 → 6 | 3 → 9 |
| Thông lượng ghế khác nhau (×2) | 2 → 4 | 5 → 10 | 4 → 8 |
| Rủi ro deadlock thấp (×2) | 5 → 10 | 2 → 4 | 5 → 10 |
| Ít công làm (×1) | 5 → 5 | 2 → 2 | 3 → 3 |
| **Tổng** | **34** | **22** | **30** |

Với bối cảnh M0, A thắng.

> 💬 **Nói thật về các con số này:** điểm "thông lượng" ở trên là **đoán**, chưa đo. CONC-02 yêu cầu bạn đo thật ở 100 luồng; khi có số đo, thay điểm đoán bằng điểm dựa trên số đo. Ma trận không thay bạn suy nghĩ. Nó buộc bạn **viết các giả định ra giấy**, để người khác (và bạn của sau này) thấy và cãi được.

### 3.3. Bối cảnh đổi thì đáp án đổi

Sang M8, flash sale có hàng nghìn khách cùng lúc. Thông lượng trở thành tiêu chí quan trọng nhất. Đổi trọng số thông lượng từ 2 lên 5, giữ nguyên điểm:

| | A. Khóa thô | B. Khóa mịn | C. CAS |
|---|---|---|---|
| Đơn giản (×3) | 15 | 6 | 9 |
| Thông lượng (×**5**) | 2 × 5 = 10 | 5 × 5 = 25 | 4 × 5 = 20 |
| Deadlock (×2) | 10 | 4 | 10 |
| Công làm (×1) | 5 | 2 | 3 |
| **Tổng** | **40** | **37** | **42** |

Lần này C thắng, A về nhì. Không có phương án nào "tốt nhất" mãi mãi. Đây chính là lý do ADR phải ghi **bối cảnh** và **điều kiện xem lại**: khi bối cảnh đổi, ta biết cần chấm lại.

Còn một giới hạn nữa: ma trận chỉ tốt bằng **danh sách tiêu chí**. Nếu thêm tiêu chí "nhiều người tranh **cùng một ghế**" (đúng hình dạng flash sale: ai cũng muốn ghế hàng đầu), CAS sẽ bị điểm thấp vì phải thử lại liên tục. Thiếu một tiêu chí quan trọng thì ma trận cho ra đáp án sai một cách rất tự tin.

**Bước 5, ghi lại** trong ADR-0003: bối cảnh M0, bảng trên (có số đo thật), quyết định, hệ quả (+) và (−).

**Bước 6, điều kiện xem lại**, ví dụ: *"Xem lại khi load test ở M8 cho thấy thông lượng giữ ghế dưới mục tiêu NFR, hoặc khi chuyển việc khóa xuống PostgreSQL ở M3."*

> ✅ **Tự kiểm tra 3:** vì sao "đúng" được đặt làm tiêu chí bắt buộc chứ không phải một tiêu chí có trọng số rất cao?
> <details><summary>Đáp án</summary>Vì nếu cho "đúng" một trọng số, một phương án sai nhưng rất nhanh và rất đơn giản vẫn có thể có tổng điểm cao hơn một phương án đúng. Tính đúng (không bán trùng) không đánh đổi được với tốc độ ở bất kỳ tỷ lệ nào, nên nó phải là cửa lọc: không đạt thì loại, không vào bảng.</details>

---

## 4. Cửa một chiều và cửa hai chiều

Trong thư gửi cổ đông năm 2015, Jeff Bezos (Amazon) chia quyết định thành hai loại: **cửa một chiều** (khó hoặc không thể quay lại) và **cửa hai chiều** (đi qua rồi thấy không ổn thì quay lại được). Hai loại cần **tốc độ quyết định khác nhau**:

| | Cửa hai chiều | Cửa một chiều |
|---|---|---|
| Đảo ngược | Rẻ | Đắt hoặc không thể |
| Nên quyết | Nhanh, một người, có thể thử rồi sửa | Chậm, viết design doc, xin review |
| Sai lầm thường gặp | Họp hai giờ cho một quyết định đổi được trong 10 phút | Quyết vội như thể đổi được |

Áp vào TicketHub:

| Quyết định | Loại | Vì sao |
|---|---|---|
| Tên biến, cấu trúc package nội bộ | Hai chiều | IDE đổi tên trong vài giây; chỉ code của bạn dùng |
| Khóa thô hay khóa mịn bên trong `Event` | Hai chiều (ở M0) | Ẩn sau method `hold`; đổi không ảnh hưởng ai bên ngoài |
| Tên và tham số lệnh CLI **sau khi** phát hành `v0.1.0` | Gần một chiều | Người dùng đã viết script dùng lệnh cũ; đổi là breaking change (`!` trong Conventional Commits, xem ADR-0001) |
| Định dạng file JSON ở DOC-03 | Gần một chiều | Khi đã có file người dùng lưu, đổi định dạng phải viết chuyển đổi cho file cũ |
| Schema cơ sở dữ liệu ở M3 | Một chiều | Dữ liệu thật đã nằm theo schema cũ; đổi cần migration |
| Ngôn ngữ chính của dự án | Một chiều | Viết lại toàn bộ |

Để ý quy luật: **một quyết định trở nên khó đảo ngược khi có người hoặc dữ liệu phụ thuộc vào nó.** Lệnh CLI trước `v0.1.0` là cửa hai chiều; sau khi phát hành, nó dần thành cửa một chiều. Vì vậy, những gì "công khai ra ngoài" (lệnh, API, định dạng file, schema) đáng được nghĩ kỹ hơn những gì nằm bên trong.

---

## 5. YAGNI và "giữ cửa mở"

**YAGNI** (You Aren't Gonna Need It, "bạn sẽ không cần đến nó"): đừng xây cho nhu cầu tưởng tượng. M0 không cần Kafka, không cần microservices, không cần PostgreSQL.

Nhưng YAGNI không có nghĩa là "không nghĩ đến tương lai". So sánh hai cách chuẩn bị cho M3 (có cơ sở dữ liệu):

| | Dựng PostgreSQL ngay ở M0 | Interface `EventRepository` + bản cài đặt trong bộ nhớ |
|---|---|---|
| Chi phí bây giờ | Lớn: Docker, schema, migration, test chậm hơn | Nhỏ: một interface, một class dùng `HashMap` |
| Lợi ích ở M0 | Gần như không có (CLI một người dùng) | Test use case bằng bản cài đặt trong bộ nhớ, nhanh |
| Chi phí khi tới M3 | Đã trả rồi, nhưng có thể sai vì lúc đó mới hiểu yêu cầu | Viết thêm một cài đặt PostgreSQL; domain và use case không đổi |

Cách thứ hai là **giữ cửa mở với chi phí thấp**. Bạn không xây cho tương lai; bạn chỉ tránh **đóng cửa** tương lai. Ý tưởng liên quan là "**thời điểm có trách nhiệm cuối cùng**" (last responsible moment, từ *Lean Software Development* của Mary và Tom Poppendieck): hoãn quyết định khó đảo ngược đến lúc có nhiều thông tin nhất, nhưng không muộn đến mức mất lựa chọn.

---

## 6. Nợ kỹ thuật là gì?

### 6.1. Phép so sánh gốc

Ward Cunningham dùng phép so sánh này năm 1992 (báo cáo kinh nghiệm về hệ thống WyCash tại hội nghị OOPSLA): giao code chưa hoàn thiện giống như **vay nợ**. Vay một ít giúp đi nhanh hơn, **miễn là trả sớm** bằng cách viết lại. Nguy hiểm là khi nợ không được trả: mỗi phút làm việc trên code "chưa đúng lắm" là **tiền lãi**.

Dịch sang ngôn ngữ hằng ngày:

| Tài chính | Phần mềm | Ví dụ TicketHub (giả định) |
|---|---|---|
| Khoản vay | Lối tắt so với cách làm đúng | Mỗi lệnh CLI tự parse ngày từ chuỗi, chép-dán giữa các lệnh |
| Tiền lãi | Chi phí **thêm** mỗi lần chạm vào vùng code đó | Mỗi lệnh mới có tham số ngày tốn thêm ~1 giờ chép, sửa, test; đã có 2 bug định dạng ngày |
| Tiền gốc | Công để sửa cho đúng | ~3 giờ: chuyển sang converter của picocli và value object `EventDate` |
| Vỡ nợ | Code đến mức không ai dám sửa | Mọi thay đổi gây lỗi ở chỗ khác; người ta bắt đầu nói "viết lại từ đầu thôi" |

### 6.2. Khi nào trả nợ thì có lời? Tính thử

Lãi của nợ kỹ thuật chỉ phải trả **khi bạn chạm vào vùng code đó**. Vì vậy câu hỏi đúng không phải "code này có xấu không?", mà là **"trong thời gian tới, ta sẽ chạm vào nó bao nhiêu lần?"**.

Ví dụ parse ngày ở trên. Sprint 3 dự kiến thêm 3 lệnh có tham số ngày:
- **Không trả:** lãi ≈ 3 lệnh × 1 giờ = **3 giờ**, cộng rủi ro thêm bug định dạng ngày (mỗi bug trước đó mất khoảng 2 giờ để tìm và sửa).
- **Trả ngay:** gốc **3 giờ**, sau đó mỗi lệnh mới gần như không tốn thêm.
- Chỉ tính phần chắc chắn, hai bên đã hòa (3 giờ so với 3 giờ). Cộng thêm rủi ro bug, trả nợ **trước** Sprint 3 là có lời.

Ngược lại, giả sử có một đoạn code in sơ đồ ghế viết hơi rối, nhưng các sprint tới **không ai cần sửa** nó. Lãi gần bằng 0. Trả nợ ở đó là tiêu thời gian vào chỗ không sinh lời. Cứ để đó, và áp dụng "quy tắc hướng đạo sinh" (mục 8.3) nếu một ngày nào đó phải sửa.

> ✅ **Tự kiểm tra 6:** một module rất rối, nhưng đã 6 tháng không ai sửa và sắp tới cũng không có kế hoạch sửa. Có nên dành một sprint dọn nó không?
> <details><summary>Đáp án</summary>Thường là không. Lãi của nợ kỹ thuật chỉ phát sinh khi chạm vào code. Không chạm thì lãi gần bằng 0, trả gốc là lỗ. Ngoại lệ: nếu module đó chứa rủi ro về tính đúng hay bảo mật (mục 9), hoặc nó chặn một việc sắp tới, thì lãi không còn bằng 0. Còn lại, ghi nhận nó vào sổ nợ và để đó.</details>

### 6.3. Không phải code xấu nào cũng là "nợ"

Martin Fowler phân biệt: nợ kỹ thuật là thứ có **lãi** (làm chậm thay đổi sau này). Code xấu do thiếu hiểu biết cũng tạo lãi, nhưng gọi tất cả là "nợ" dễ biến từ này thành cái cớ ("đó là nợ kỹ thuật thôi"). Góc phần tư ở mục 7 giúp nói chính xác hơn: khoản nợ này **cố ý hay vô ý**, **thận trọng hay liều lĩnh**.

---

## 7. Góc phần tư nợ kỹ thuật (Fowler, 2009)

```
                     CỐ Ý                              VÔ Ý
            ┌────────────────────────────────┬──────────────────────────────────┐
  LIỀU      │ "Không có thời gian thiết kế." │ "Phân lớp là gì?"                │
  LĨNH      │                                │                                  │
            ├────────────────────────────────┼──────────────────────────────────┤
  THẬN      │ "Phải ra mắt bây giờ, và chịu  │ "Giờ thì ta mới biết lẽ ra       │
  TRỌNG     │  hậu quả sau."                 │  nên làm thế nào."               │
            └────────────────────────────────┴──────────────────────────────────┘
```

Giải thích từng ô với ví dụ TicketHub:

**Cố ý, thận trọng.** *"M0 lưu sự kiện trong `HashMap`, M3 sẽ chuyển sang PostgreSQL; ranh giới `EventRepository` giúp việc đổi rẻ."* Biết mình đang vay, biết lãi bao nhiêu, có kế hoạch trả. Đây là **công cụ kinh doanh hợp lý**.

**Cố ý, liều lĩnh.** *"Sắp demo, bỏ test đi."* Biết là sai nhưng vẫn làm, không có kế hoạch trả. Lãi thường cao hơn nhiều so với thời gian tiết kiệm được.

**Vô ý, liều lĩnh.** *"Phân lớp là gì?"* Không biết rằng mình đang tạo nợ. Ví dụ: đặt logic giữ ghế ngay trong class lệnh CLI, vì chưa từng nghe về tách lớp. Cách chữa là **học** (đó là lý do có DOM-05 và bài [G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)).

**Vô ý, thận trọng.** *"Giờ mới biết lẽ ra nên làm thế nào."* Bạn làm hết sức với hiểu biết lúc đó; làm xong mới hiểu bài toán đủ để thấy thiết kế tốt hơn. Ô này **không tránh được**, kể cả với kỹ sư rất giỏi, vì hiểu biết đến từ chính việc làm. Retro (DOC-04) là lúc thu hoạch loại nợ này.

| Ô | Thái độ đúng |
|---|---|
| Cố ý, thận trọng | Vay có ghi chép: issue, `TODO(#id)`, điều kiện trả |
| Cố ý, liều lĩnh | Tránh. Nếu buộc phải làm, biến nó thành cố ý-thận trọng: ghi issue, hẹn trả, báo người quyết định ([G10.02](02-giao-tiep.md)) |
| Vô ý, liều lĩnh | Học; code review là lưới bắt loại này |
| Vô ý, thận trọng | Bình thường; ghi nhận ở retro, trả khi có lời |

---

## 8. Ghi nợ, ưu tiên và trả nợ trong backlog

### 8.1. Ghi nợ thành issue

Nợ không được ghi thì không ai trả, và không ai biết nó tồn tại cho tới khi lãi đã rất cao. Một issue nợ tốt trả lời được năm câu:

```markdown
Tiêu đề: [tech-debt] CLI tự parse tham số ngày bằng chuỗi ở từng lệnh

**Ở đâu:** các lệnh có tham số ngày trong package `cli` (hiện 2 lệnh).
**Lãi đang trả:** mỗi lệnh mới có ngày phải chép logic parse (~1 giờ);
  đã có 2 bug định dạng ngày (link issue).
**Gốc:** ~3 giờ: converter của picocli + value object `EventDate` trong domain.
**Rủi ro nếu để:** Sprint 3 thêm 3 lệnh có ngày → lãi ~3 giờ + rủi ro bug.
**Điều kiện trả:** trước khi bắt đầu lệnh có ngày đầu tiên của Sprint 3.
```

Gắn nhãn `tech-debt`. Trong code, nếu cần đánh dấu chỗ nợ, dùng `// TODO(#42): ...` **trỏ về issue**, không để `// TODO: sửa sau` trôi nổi: TODO không có issue là lời hứa không ai theo dõi.

### 8.2. Sổ nợ và thứ tự ưu tiên

Một cách ưu tiên đơn giản: so **lãi dự kiến trong một khoảng thời gian** (ví dụ 2 sprint tới) với **gốc**. Ví dụ một sổ nợ giả định ở cuối Sprint 2:

| # | Khoản nợ | Lãi dự kiến trong 2 sprint tới | Gốc | Lãi/gốc | Quyết định |
|---|---|---|---|---|---|
| 1 | Parse ngày chép-dán | 3 giờ + rủi ro bug | 3 giờ | ≥ 1 | **Trả ngay** trước Sprint 3 |
| 2 | Test đồng thời dùng `Thread.sleep`, mỗi lần CI chậm thêm 40 giây | 40 s × 10 lần/ngày × 20 ngày ≈ 133 phút | 2 giờ = 120 phút | ≈ 1,1 | Trả trong Sprint 3 |
| 3 | Lưu trong `HashMap` (cố ý, M3 sẽ đổi) | ~0 ở M0 | Lớn (dựng DB) | ≈ 0 | **Để**; điều kiện kích hoạt: bắt đầu M3 |
| 4 | Code in sơ đồ ghế hơi rối | ~0 (không ai sửa) | 1 giờ | ≈ 0 | Để; sửa khi chạm vào (quy tắc hướng đạo sinh) |

Kiểm tra phép tính dòng 2: 40 × 10 × 20 = 8.000 giây ≈ 133 phút.

Bảng này không cần chính xác đến từng phút. Giá trị của nó là buộc bạn **so sánh bằng cùng một đơn vị** (giờ công), thay vì "khoản này nghe ghê hơn".

### 8.3. Bốn cách trả nợ

| Cách | Khi nào hợp | Ví dụ |
|---|---|---|
| **Quy tắc hướng đạo sinh**: để code sạch hơn một chút so với lúc bạn đến | Nợ nhỏ, nằm đúng chỗ bạn đang sửa | Đang sửa lệnh `seat map`, tiện đổi tên biến khó hiểu ngay bên cạnh |
| **Trả khi chạm vào**: trước khi thêm tính năng vào vùng nợ, dọn vùng đó trước | Lãi sắp phát sinh | Khoản #1: dọn parse ngày trước khi thêm lệnh mới |
| **Dành một phần năng lực mỗi sprint** (nhiều nhóm dùng khoảng 10–20%, đây là kinh nghiệm, không phải định luật) | Nợ đều đặn, nhiều khoản nhỏ | Mỗi sprint chọn ít nhất một issue `tech-debt` |
| **Story riêng, có lý do nghiệp vụ** | Nợ lớn, cần nhiều ngày | "3 ngày refactor module giá để mỗi chương trình giảm giá mới từ 3 ngày còn 1 ngày" |

Một quy tắc nữa: refactor **an toàn** cần test bao quanh trước ([G1.09](../gd1-cong-cu/09-refactoring.md)). Trả nợ mà không có test là đổi một khoản nợ lấy một khoản rủi ro.

### 8.4. Nói về nợ với người không làm kỹ thuật

❌ *"Code module này bẩn lắm, cho em một sprint refactor."* Người nghe chỉ thấy: một sprint không có tính năng mới.

✅ *"Hiện mỗi chương trình giảm giá mới tốn 3 ngày, vì logic giá nằm rải rác ở 4 chỗ. Em cần 3 ngày gom lại. Sau đó mỗi chương trình mới còn khoảng 1 ngày. Quý này marketing dự kiến 5 chương trình, nên ta tiết kiệm khoảng 10 ngày trừ 3 ngày bỏ ra, lời 7 ngày."*

Câu thứ hai nói bằng **đơn vị người nghe quan tâm** (ngày, số chương trình giảm giá), và có phép tính lời lỗ. (Các con số là ví dụ; khi nói thật, dùng số bạn ước lượng hoặc đo được.)

---

## 9. Những thứ không được vay

Có những chỗ mà "lãi" không phải là chậm hơn một chút, mà là **sự cố không đảo ngược được**:

| Vùng | Vì sao không vay | TicketHub |
|---|---|---|
| **Tính đúng của dữ liệu** | Bán trùng một ghế = hoàn tiền, khách giận, mất uy tín; không "trả dần" được | Khóa khi giữ ghế (CONC-02), idempotent khi xác nhận (SEAT-04) |
| **Bảo mật** | Lộ dữ liệu một lần là lộ vĩnh viễn | Không lưu mật khẩu dạng gốc (M7), không commit secret |
| **Khả năng quay lui** | Không rollback được thì mỗi lỗi deploy thành sự cố dài | Migration có đường lui (M3), deploy có rollback (M5) |
| **Test ở đường quan trọng** | Không test thì không biết mình đã phá gì | Test đồng thời cho đường giữ ghế và xác nhận |

Đây là chỗ hiểu **nghiệp vụ** quyết định chất lượng của quyết định kỹ thuật. Hỏi: *"Nếu chỗ này sai thì thiệt hại là gì, và có sửa lại được không?"* Trang "giới thiệu" chậm 2 giây: thiệt hại nhỏ, sửa được. Bán trùng ghế đêm flash sale: thiệt hại lớn, không sửa lại được. Hai câu trả lời này dẫn tới hai mức đầu tư hoàn toàn khác nhau ([G9.03](../gd9-system-design/03-cap-consistency.md) sẽ quay lại câu hỏi này ở quy mô lớn).

---

## 10. Luyện tập

Viết vào file nháp ngoài repo.

### Bài 1: Ma trận quyết định cho SEAT-03 (40 phút)

Chọn cấu trúc lưu lượt giữ ghế giữa ba phương án: **quét danh sách**, **min-heap + xóa lười**, **`TreeSet` theo (`expiresAt`, `id`)**. Tự đặt 3–4 tiêu chí có trọng số cho bối cảnh M0, chấm điểm, tính tổng. Sau đó đổi bối cảnh: *"lượt giữ thường bị hủy giữa chừng (khách bấm hủy), không chỉ hết hạn"* và chấm lại.

**Kết quả mong đợi:** bối cảnh M0 nghiêng về heap; bối cảnh "hủy giữa chừng thường xuyên" làm `TreeSet` tăng điểm (xóa ở giữa O(log n), không có rác). Bạn giải thích được **vì sao** đáp án đổi.

<details>
<summary>🔑 Lời giải mẫu</summary>

Tiêu chí bắt buộc: đúng (nhả đúng các lượt hết hạn, theo thứ tự). Tiêu chí so sánh và trọng số cho M0: chi phí mỗi lần kiểm tra (×3, vì gọi ở đầu mọi lệnh), độ đơn giản (×2), chi phí xóa ở giữa (×1, vì M0 chỉ xác nhận, xử lý bằng xóa lười được), bộ nhớ (×1).

| Tiêu chí (trọng số) | Quét danh sách | Heap + xóa lười | TreeSet |
|---|---|---|---|
| Chi phí kiểm tra (×3) | 1 → 3 | 5 → 15 | 4 → 12 |
| Đơn giản (×2) | 5 → 10 | 4 → 8 | 3 → 6 |
| Xóa ở giữa (×1) | 3 → 3 | 2 → 2 | 5 → 5 |
| Bộ nhớ (×1) | 5 → 5 | 4 → 4 | 3 → 3 |
| **Tổng** | **21** | **29** | **26** |

Bối cảnh "hủy giữa chừng thường xuyên": tăng trọng số "xóa ở giữa" lên 3. Tổng thành: quét 27, heap 33, TreeSet 36. `TreeSet` thắng, vì xóa lười để lại quá nhiều rác và xóa thật trong heap là O(n). Đây khớp với bảng "Phương án đã cân nhắc" của bài [G0.09](../gd0-nen-tang/09-heap.md), nơi `TreeSet` là phương án dự phòng "nếu sau này cần xóa ở giữa thường xuyên".

Điểm của bạn có thể khác; quan trọng là bạn **viết ra** được vì sao chấm như vậy.

</details>

### Bài 2: Phân loại nợ (15 phút)

Xếp mỗi tình huống vào một ô của góc phần tư, và nêu việc nên làm tiếp theo:

1. "Lưu sự kiện trong `HashMap` ở M0, M3 sẽ chuyển sang DB."
2. "Bỏ test vì sắp demo."
3. "Đặt `synchronized` ở mọi method cho chắc."
4. "Làm xong SEAT-03 mới hiểu: lẽ ra `Hold` nên tự biết mình hết hạn, thay vì để `Event` so sánh thời gian."
5. "Biết `Thread.sleep` trong test làm CI chậm, nhưng chưa có thời gian thay bằng `CountDownLatch`; đã mở issue."

<details>
<summary>🔑 Đáp án</summary>

1. **Cố ý, thận trọng.** Có kế hoạch, có ranh giới `EventRepository`. Việc tiếp: ghi điều kiện kích hoạt (bắt đầu M3).
2. **Cố ý, liều lĩnh.** Việc tiếp: tìm phương án giữ test đường chính và mở issue cho test biên (xem [G10.02](02-giao-tiep.md), mục 6.3).
3. **Vô ý, liều lĩnh** (thường là vậy). Người viết chưa hiểu chi phí của đồng bộ hóa và tưởng `synchronized` từng method là đủ, trong khi thao tác ghép nhiều bước (kiểm tra rồi giữ nhiều ghế) vẫn có thể sai. Việc tiếp: học [G0.15](../gd0-nen-tang/15-concurrency.md), review lại.
4. **Vô ý, thận trọng.** Bình thường. Việc tiếp: ghi vào retro; trả khi có lời (ví dụ trước SEAT-04, vì `confirm` cũng cần biết hết hạn).
5. **Cố ý, thận trọng.** Đã ghi issue. Việc tiếp: tính lãi/gốc như sổ nợ mục 8.2.

</details>

### Bài 3: Viết một issue nợ (20 phút)

Chọn một khoản nợ có thật trong code bạn đã viết cho TicketHub (hoặc dùng khoản #2 ở mục 8.2). Viết issue đủ năm phần: ở đâu, lãi đang trả, gốc, rủi ro nếu để, điều kiện trả.

**Checklist:** lãi có số (giờ, số bug, số lần); gốc có ước lượng; điều kiện trả là sự kiện **quan sát được** ("trước khi bắt đầu X", "khi Y vượt Z"), không phải "khi rảnh".

### Bài 4: Tính hòa vốn (15 phút)

Một khoản nợ có gốc 6 giờ. Mỗi lần chạm vào vùng code đó tốn thêm 45 phút. Dự kiến chạm 2 lần mỗi sprint.
1. Sau bao nhiêu sprint thì trả nợ bắt đầu có lời?
2. Nếu dự án sẽ bỏ module này sau 2 sprint, có nên trả không?

<details>
<summary>🔑 Đáp án</summary>

1. Lãi mỗi sprint = 2 × 45 phút = 90 phút = 1,5 giờ. Hòa vốn khi 1,5 × số sprint = 6, tức **4 sprint**. Từ sprint thứ 5 trở đi là có lời.
2. Trong 2 sprint, lãi tổng cộng chỉ 3 giờ, nhỏ hơn gốc 6 giờ. **Không nên trả**, trừ khi khoản nợ chứa rủi ro về tính đúng hoặc bảo mật.

</details>

### Bài 5: Một chiều hay hai chiều? (10 phút)

Phân loại và nêu lý do: (a) đổi tên class `SeatMapPrinter`; (b) đổi định dạng file `data.json` sau khi đã phát hành `v0.1.0`; (c) chọn thư viện JSON (Jackson) cho DOC-03; (d) đổi tên lệnh `seat hold` thành `seat reserve` sau khi phát hành.

<details>
<summary>🔑 Đáp án</summary>

(a) Hai chiều: chỉ dùng nội bộ, IDE đổi tên trong vài giây. (b) Gần một chiều: file người dùng đã lưu theo định dạng cũ, phải đọc được cả hai hoặc viết chuyển đổi. (c) Hai chiều nếu Jackson chỉ được dùng **bên trong** một class lưu/tải (đổi thư viện chỉ sửa một chỗ); trở nên khó hơn nếu annotation Jackson rải khắp domain, nên giữ nó ở `infrastructure`. (d) Gần một chiều (breaking change với script của người dùng), **và** sai thuật ngữ: glossary yêu cầu dùng "hold", không dùng "reserve".

</details>

---

## 11. Áp dụng vào TicketHub

### 11.1. ADR-0002 (DOM-05) và ADR-0003 (CONC-02)

Dùng khung 6 bước làm dàn ý ADR:

| Bước | Vào mục nào của template ADR |
|---|---|
| 1. Vấn đề | Bối cảnh |
| 2. Tiêu chí (bắt buộc + có trọng số) | Bối cảnh (ràng buộc) |
| 3. Phương án | Các lựa chọn đã cân nhắc |
| 4. Đánh giá (ma trận, **số đo thật**) | Các lựa chọn đã cân nhắc |
| 5. Chọn | Quyết định |
| 6. Điều kiện xem lại | Hệ quả |

Với ADR-0003: CONC-02 bắt buộc "đo và so sánh thông lượng của 2 cách". Ghi rõ **điều kiện đo** (số luồng, số lần lặp, JDK, số nhân CPU) để người khác lặp lại được. Ma trận ở mục 3.2 chỉ là khung; điểm thông lượng phải đến từ số đo của bạn.

### 11.2. Sổ nợ của M0

- Tạo nhãn `tech-debt` trên GitHub Issues.
- Mỗi khi chọn lối tắt có ý thức (cố ý, thận trọng), mở issue ngay trong lúc làm, không để đến cuối sprint.
- Mỗi lần lập kế hoạch sprint: xem sổ nợ, tính lãi/gốc cho các khoản nằm trong vùng code sắp chạm tới.

### 11.3. Retro DOC-04

`docs/retro/m0.md` trả lời "điều gì chưa tốt? thay đổi gì cho M1?". Thêm hai câu hỏi:
- "Khoản nợ nào đang làm ta chậm nhất?" (thu hoạch nợ vô ý-thận trọng).
- "Quyết định nào trong các ADR cần xem lại khi sang M1–M3?" (kiểm tra điều kiện xem lại).

### 11.4. Trong mỗi PR

Template PR có dòng "Phương án khác đã cân nhắc". Viết ít nhất một phương án và **một câu** vì sao không chọn. Một câu như vậy là phiên bản nhỏ nhất của khung 6 bước.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| "Công nghệ X là tốt nhất" | Không có tốt nhất, chỉ có phù hợp với tiêu chí và bối cảnh | Nói rõ tiêu chí, bối cảnh, cái giá |
| Chỉ xem một phương án | Không biết mình chọn hay chỉ chưa nghĩ ra cách khác | Ít nhất 2–3 phương án |
| Cho "tính đúng" một trọng số | Phương án sai nhưng nhanh có thể thắng | Tính đúng là tiêu chí bắt buộc |
| Tin tuyệt đối vào tổng điểm ma trận | Điểm là đoán; thiếu tiêu chí thì đáp án sai | Ghi giả định, đo khi được, rà lại danh sách tiêu chí |
| Họp lâu cho quyết định cửa hai chiều | Phí thời gian | Quyết nhanh, sửa nếu sai |
| Quyết vội cửa một chiều (API, schema, định dạng file) | Đổi sau rất đắt | Design doc, xin review |
| Xây trước cho tương lai tưởng tượng | Trả chi phí cho thứ có thể không cần | YAGNI, nhưng giữ ranh giới rẻ (interface) |
| Nợ không ghi lại, `// TODO` trôi nổi | Không ai trả, không ai biết lãi | Issue `tech-debt` + `TODO(#id)` |
| Trả nợ ở vùng code không ai chạm | Lãi bằng 0, trả gốc là lỗ | Ưu tiên theo lãi/gốc |
| Đòi "sprint refactor" bằng lý do "code bẩn" | Người nghe không thấy lợi ích | Nói bằng thời gian, số lỗi, tiền |
| Vay ở tính đúng hoặc bảo mật | Lãi là sự cố không đảo ngược | Không vay ở đó |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Bạn ra quyết định kỹ thuật khi có nhiều phương án thế nào?</summary>

Nêu khung: xác định vấn đề và có cần làm bây giờ không; đặt tiêu chí, tách tiêu chí bắt buộc; liệt kê ít nhất 2–3 phương án; đánh giá, đo khi có thể; ghi lại trong ADR kèm phương án bị loại; đặt điều kiện xem lại. Rồi kể một ví dụ cụ thể (CONC-02: khóa thô hay khóa mịn, đã đo thế nào, chọn gì, khi nào xem lại). Phân loại cửa một chiều/hai chiều để chọn tốc độ quyết định.

</details>

<details>
<summary><b>Q2.</b> Nợ kỹ thuật là gì? Có phải lúc nào cũng xấu?</summary>

Là lối tắt so với cách làm đúng, khiến mỗi thay đổi sau này tốn thêm (lãi) cho đến khi sửa (trả gốc). Không phải lúc nào cũng xấu: nợ **cố ý và thận trọng** (biết mình vay, có kế hoạch trả, như lưu trong bộ nhớ ở M0 rồi chuyển DB ở M3) là công cụ hợp lý để ra mắt sớm. Xấu là nợ liều lĩnh, nợ không được ghi lại, và nợ ở tính đúng hay bảo mật.

</details>

<details>
<summary><b>Q3.</b> Làm sao thuyết phục PM dành thời gian trả nợ kỹ thuật?</summary>

Nói bằng đơn vị PM quan tâm: thời gian ra tính năng, số lỗi, tiền. Đưa phép tính: gốc bao nhiêu ngày, lãi mỗi lần bao nhiêu, dự kiến chạm bao nhiêu lần, hòa vốn khi nào. Đề xuất trả khi chạm vào (gắn với tính năng sắp làm) thay vì một sprint "chỉ refactor". Và có dữ liệu: thời gian thực tế các story gần đây ở module đó, số bug.

</details>

<details>
<summary><b>Q4.</b> YAGNI có mâu thuẫn với "thiết kế cho thay đổi" không?</summary>

Không, nếu hiểu đúng. YAGNI chống việc **xây trước** tính năng hay hạ tầng cho nhu cầu tưởng tượng. "Thiết kế cho thay đổi" là giữ **khả năng thay đổi rẻ**: ranh giới rõ, test tốt. Ví dụ: không dựng PostgreSQL ở M0 (YAGNI), nhưng có interface `EventRepository` (giữ cửa mở, chi phí gần như bằng 0). Tiêu chí: chi phí của sự chuẩn bị bây giờ so với chi phí thay đổi sau này.

</details>

<details>
<summary><b>Q5.</b> Kể về một quyết định kỹ thuật bạn từng đưa ra mà sau đó thấy sai.</summary>

Người phỏng vấn tìm: bạn có nhận sai không, bạn học được gì, và quy trình của bạn có giúp phát hiện sai sớm không. Câu trả lời tốt nói rõ bối cảnh lúc quyết định (hợp lý với thông tin khi đó), tín hiệu cho thấy sai, cách xử lý (ADR mới thay thế, migration), và điều bạn làm khác từ đó (ví dụ: thêm điều kiện xem lại vào mọi ADR). Đây là nợ "vô ý, thận trọng": không đáng xấu hổ, miễn là bạn học từ nó.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt

- Mọi lựa chọn đều có giá. "Tùy" phải đi kèm: tùy tiêu chí nào, bối cảnh này chọn gì, khi nào xem lại.
- Khung 6 bước: vấn đề → tiêu chí (bắt buộc + trọng số) → phương án → đánh giá, đo → ghi ADR → điều kiện xem lại.
- Ma trận có trọng số giúp viết giả định ra giấy; bối cảnh đổi thì đáp án đổi; thiếu tiêu chí thì đáp án sai.
- Cửa hai chiều quyết nhanh; cửa một chiều (API, schema, định dạng file) cân nhắc kỹ. Thứ gì có người hoặc dữ liệu phụ thuộc thì khó đảo ngược.
- Nợ kỹ thuật: lãi chỉ trả khi chạm vào code. Trả khi lãi dự kiến lớn hơn gốc.
- Góc phần tư Fowler: cố ý/vô ý × thận trọng/liều lĩnh.
- Ghi nợ bằng issue có lãi, gốc, điều kiện trả; không vay ở tính đúng, bảo mật, khả năng quay lui.

### 14.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Sáu bước ra quyết định? | Vấn đề, tiêu chí, phương án, đánh giá/đo, ghi lại, điều kiện xem lại |
| Vì sao "đúng" là tiêu chí bắt buộc? | Để phương án sai nhưng nhanh không thể thắng bằng điểm |
| Cửa một chiều là gì? Ví dụ? | Quyết định khó đảo ngược: schema DB, API công khai, định dạng file đã phát hành |
| Ai đưa ra phép so sánh nợ kỹ thuật, năm nào? | Ward Cunningham, 1992 |
| Bốn ô của góc phần tư Fowler? | Cố ý/vô ý × thận trọng/liều lĩnh |
| Khi nào trả nợ có lời? | Khi lãi dự kiến (số lần chạm × chi phí thêm) lớn hơn gốc |
| Một issue nợ cần năm phần nào? | Ở đâu, lãi, gốc, rủi ro nếu để, điều kiện trả |
| Ba vùng không được vay nợ? | Tính đúng của dữ liệu, bảo mật, khả năng quay lui |

### 14.3. Tự giải thích (Feynman)

Giải thích cho một người làm kinh doanh: **"Vì sao để code xấu ở một module ít ai đụng tới lại là quyết định đúng?"** Nếu bạn dùng được ý "lãi chỉ phải trả khi chạm vào" và tính được một ví dụ hòa vốn, bạn đã hiểu.

## Đọc thêm

- Martin Fowler, "TechnicalDebtQuadrant" (martinfowler.com/bliki, 2009) và "TechnicalDebt" (cùng trang): nguồn của góc phần tư.
- Ward Cunningham, "The WyCash Portfolio Management System", báo cáo kinh nghiệm OOPSLA 1992: nguồn gốc phép so sánh nợ kỹ thuật.
- Mark Richards và Neal Ford, *Fundamentals of Software Architecture* (O'Reilly 2020), chương 1: "mọi thứ trong kiến trúc phần mềm đều là đánh đổi".
- John Ousterhout, *A Philosophy of Software Design*, chương 3 "Working Code Isn't Enough": lập trình chiến thuật và lập trình chiến lược.
- Jeff Bezos, thư gửi cổ đông Amazon năm 2015: quyết định loại 1 (cửa một chiều) và loại 2 (cửa hai chiều).
- Mary và Tom Poppendieck, *Lean Software Development* (2003): khái niệm "last responsible moment".
