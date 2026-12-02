# G2.01 — SDLC: Waterfall, V-Model, Agile

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 45–60 phút · Luyện tập 1 giờ |
| **Cần biết trước** | [0.1 Bức tranh tổng](../00-bat-dau/01-buc-tranh-tong.md) (các hoạt động yêu cầu → thiết kế → code → test → triển khai → vận hành) |
| **Dùng cho** | Hiểu vì sao M0 chạy theo sprint · CONC-01 (phát hiện rủi ro sớm) · M1 (pha yêu cầu nhưng không "đóng băng") |
| **Roadmap** | GĐ2 — SDLC và các mô hình: Waterfall, V-Model, Agile |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Kể lại** cùng một dự án TicketHub chạy theo Waterfall và theo Agile, chỉ ra **thời điểm** mỗi cách phát hiện lỗi bán trùng ghế, và vì sao chênh lệch đó tốn tiền.
2. **Giải thích** mọi mô hình SDLC bằng ba "núm vặn": kích thước lô việc, độ dài vòng phản hồi, thời điểm chốt quyết định.
3. **Vẽ** V-Model và **ghép** từng mức test với hoạt động thật trong TicketHub (unit test, test lệnh CLI, demo cuối sprint).
4. **Phân biệt** iterative với incremental, và nói được Spiral thêm gì so với Waterfall.
5. **Chọn** mô hình phù hợp cho một dự án cho trước và **bảo vệ** lựa chọn bằng đặc điểm của dự án, không bằng "Agile là hiện đại".
6. **Phát hiện** các hiểu lầm phổ biến về Agile ("không cần tài liệu", "không cần kế hoạch").

## Bản đồ bài học

```
 1. Bài toán: TicketHub chạy Waterfall ──► 2. SDLC là gì ──► 3. Waterfall ──► 4. V-Model
                                                                              │
 8. DevOps ◄── 7. Bên trong: 3 núm vặn ◄── 6. Agile ◄── 5. Lặp, tăng dần, Spiral
     │
     ▼
 9. Chọn mô hình ──► 10. Luyện tập ──► 11. Áp dụng TicketHub ──► 12–14. Sai lầm, phỏng vấn, ôn tập
```

---

## 1. Bài toán: một TicketHub chạy theo Waterfall

### 1.1. Tình huống (kịch bản giả định)

Hãy tưởng tượng một công ty nhận hợp đồng làm **web bán vé** cho ban tổ chức Rock Night. Hợp đồng ký tháng 1, ngày mở bán là **01/08**. Công ty chọn cách làm "chắc chắn": làm xong từng pha rồi mới sang pha sau.

| Tháng | Pha | Việc làm | Đầu ra |
|---|---|---|---|
| 1–2 | Yêu cầu | Phỏng vấn ban tổ chức, viết SRS 60 trang, ký duyệt | SRS v1.0 (đã ký) |
| 3 | Thiết kế | Kiến trúc, schema database, luồng đặt vé | Tài liệu thiết kế (đã ký) |
| 4–6 | Lập trình | 4 người, mỗi người một module: Event, Seat, Booking, Payment. Cuối tháng 6 mới ghép lại | Code chạy được trên máy dev |
| 7 | Kiểm thử | Tester chạy kịch bản test theo SRS | Báo cáo lỗi |
| 8 | Triển khai | Mở bán | Hệ thống thật |

Tuần thứ hai của tháng 7, tester chạy một kịch bản mà chưa ai chạy trước đó: **100 người cùng bấm mua ghế A1 trong cùng một giây**. Kết quả: hệ thống tạo **3 booking** cho cùng ghế A1.

Lần ngược lại nguyên nhân, nhóm tìm thấy đoạn luồng đặt vé đã được ký duyệt từ tháng 3 (mã giả):

```
// Mã giả trong tài liệu thiết kế tháng 3
nếu ghế A1 đang AVAILABLE:          ← bước KIỂM TRA (check)
    trừ tiền khách
    lưu booking, đặt A1 = BOOKED     ← bước HÀNH ĐỘNG (act)
```

Ba request chạy song song cùng đi qua bước kiểm tra **trước khi** request nào kịp ghi `BOOKED`. Đây là lỗi **check-then-act**, một dạng race condition ([G0.15](../gd0-nen-tang/15-concurrency.md)).

### 1.2. Sửa thì tốn bao nhiêu?

Lỗi này không nằm ở một dòng code. Nó nằm trong **thiết kế**:

- Module Seat cần khóa hoặc ràng buộc duy nhất trong database. Schema đổi.
- Module Payment đang **trừ tiền trước** khi lưu booking. Giờ phải có luồng hoàn tiền cho người thua cuộc, hoặc đổi thứ tự thành "giữ ghế trước, trừ tiền sau". Module Booking đổi theo.
- Mọi test đã chạy ở tháng 7 phải chạy lại, vì luồng chính đã đổi.
- SRS và tài liệu thiết kế đã ký phải sửa, ký lại.

Ước tính: 6 tuần. Ngày mở bán 01/08 không giữ được.

> 💬 **Nói thật:** người trong nhóm không kém. Có thể ở tháng 3 đã có người hỏi "nếu hai người mua cùng lúc thì sao?". Vấn đề là ở Waterfall, **câu trả lời được kiểm chứng bằng code chạy thật lần đầu tiên ở tháng 7**. Trước đó chỉ có tài liệu, và tài liệu thì không chạy song song được.

### 1.3. Cùng bài toán, cách TicketHub đang đi

Bây giờ nhìn [backlog M0](../../TicketHub-M0-Backlog.md#6-kế-hoạch-sprint) của chính bạn:

| Tuần | Việc | Bạn biết được gì |
|---|---|---|
| 1–2 (Sprint 1) | Repo, CI, `SeatCode`, `Money`, `Seat` | Mô hình ghế có trạng thái `AVAILABLE → HELD → BOOKED` |
| 3–4 (Sprint 2) | Tạo sự kiện, giữ ghế, xác nhận | Luồng đặt vé chạy được qua CLI |
| **5–6 (Sprint 3)** | **CONC-01:** 100 thread cùng giữ ghế `A1`; **CONC-02:** sửa bằng khóa | **Thấy tận mắt** race condition và cách sửa, khi hệ thống mới vài nghìn dòng, chưa có database, chưa có thanh toán |
| M3 | REST API, PostgreSQL, Redis | Thiết kế khóa **từ đầu**, không phải vá sau |
| M4 | Test "100 người mua cùng 1 ghế" | Kiểm chứng lại ở quy mô thật |

Cùng một rủi ro, nhưng được **phát hiện ở tuần 5 với chi phí vài buổi làm**, thay vì ở tháng 7 với chi phí 6 tuần. Đó chính là lý do backlog có cả một epic CONC ở M0, khi TicketHub còn là CLI.

### 1.4. Ý tưởng then chốt

Hai cách làm ở trên **có cùng các hoạt động**: đều có yêu cầu, thiết kế, code, test. Khác nhau ở chỗ:

- **Lô việc đi qua mỗi pha to hay nhỏ?** Waterfall: cả dự án một lô. TicketHub: từng story.
- **Bao lâu mới có phản hồi từ thực tế?** Waterfall: 6 tháng mới có code chạy để test. TicketHub: vài ngày.
- **Quyết định bị chốt lúc nào?** Waterfall: chốt thiết kế ở tháng 3, trước khi có bằng chứng. TicketHub: chốt cơ chế khóa ở CONC-02, **sau khi** đã thấy lỗi.

Cả bài này xoay quanh ba câu hỏi đó. Mục 7 sẽ quay lại chúng một cách đầy đủ.

---

## 2. SDLC là gì: hoạt động khác mô hình

**SDLC** (Software Development Life Cycle, vòng đời phát triển phần mềm) là toàn bộ chặng đường của một phần mềm, từ ý tưởng tới lúc vận hành và ngừng dùng.

Cần tách hai thứ hay bị trộn:

- **Hoạt động** (activity): yêu cầu, thiết kế, lập trình, kiểm thử, triển khai, vận hành. Phần mềm nào cũng có đủ, kể cả project một người.
- **Mô hình** (model): cách **sắp xếp** các hoạt động đó theo thứ tự và nhịp độ. Waterfall, V-Model, Spiral, Agile là các mô hình.

Ví dụ đời thường: **nấu cỗ cưới** và **nấu cơm nhà**. Cả hai đều có chọn món, đi chợ, sơ chế, nấu, nếm, dọn. Cỗ cưới 500 khách thì chốt thực đơn trước một tháng, đặt hàng một lần, nấu một mạch, vì không thể cho 500 khách nếm thử rồi nấu lại. Cơm nhà thì nấu xong món đầu, cả nhà nếm, tối mai chỉnh. Cùng hoạt động, khác cách sắp xếp, và **mỗi cách hợp với một hoàn cảnh**.

---

## 3. Waterfall (thác nước)

### 3.1. Hình dạng

```
Yêu cầu ──► Thiết kế ──► Lập trình ──► Kiểm thử ──► Triển khai ──► Vận hành
   │            │            │             │
 [ký duyệt]  [ký duyệt]  [bàn giao]    [nghiệm thu]
```

Mỗi pha có một **cổng** (gate): tài liệu đầu ra phải được duyệt thì pha sau mới bắt đầu. Nước chảy xuống, khó chảy ngược. Muốn đổi yêu cầu khi đang ở pha lập trình thì phải mở **yêu cầu thay đổi** (change request): ước tính chi phí, ký lại hợp đồng, sửa tài liệu các pha trước.

### 3.2. Royce thật ra đã nói gì?

Waterfall hay được gắn với bài báo của Winston Royce năm 1970, *"Managing the Development of Large Software Systems"*. Điều thú vị: Royce vẽ mô hình tuần tự đó ra **để chỉ ra rủi ro của nó**. Ông viết rằng ông tin vào ý tưởng, nhưng cách làm một mạch như vậy là rủi ro và dễ thất bại. Lý do ông nêu gần như đúng với câu chuyện ở mục 1: pha kiểm thử là **lần đầu tiên** những thứ như thời gian chạy, bộ nhớ, vào/ra được trải nghiệm thật thay vì chỉ phân tích trên giấy, và nếu chúng không đạt thì phải thiết kế lại lớn.

Trong cùng bài báo, Royce đề xuất thêm các bước như làm một bản thử nghiệm trước ("làm hai lần"), cho khách hàng tham gia, lập kế hoạch test sớm. Bài báo cũng **không dùng chữ "waterfall"**. Cái tên đến sau, và phiên bản "một mạch, không quay lại" được nhiều tổ chức áp dụng theo cách đơn giản hơn những gì Royce khuyên.

### 3.3. Waterfall mạnh ở đâu?

Đừng coi Waterfall là "cách cũ, sai". Nó có lý do tồn tại:

| Điểm mạnh | Vì sao | Ví dụ hợp |
|---|---|---|
| Dễ lập hợp đồng giá cố định | Phạm vi chốt trước, giá và lịch tính được | Dự án nhà nước, đấu thầu |
| Tài liệu đầy đủ, truy vết được | Mỗi pha có tài liệu đã ký | Ngành cần kiểm định: hàng không, y tế |
| Hợp khi yêu cầu thật sự ổn định | Không có gì để "học thêm" từ người dùng | Chuyển hệ thống cũ sang nền tảng mới, cùng chức năng |
| Hợp khi phần cứng đi kèm | Không thể "sửa tuần sau" một con chip đã sản xuất | Firmware thiết bị |

### 3.4. Waterfall yếu ở đâu?

| Điểm yếu | Hệ quả trong câu chuyện mục 1 |
|---|---|
| Phản hồi từ code chạy thật đến **muộn** | Lỗi bán trùng lộ ra ở tháng 7 |
| Giả định "yêu cầu biết đủ từ đầu" | Ban tổ chức chỉ nghĩ ra mã giảm giá cho fan club khi xem bản chạy thử ở tháng 7 |
| Người dùng thấy sản phẩm ở **cuối** | Nếu hướng sai, cả 6 tháng là công cốc |
| Tích hợp "big bang" một lần | 4 module ghép ở cuối tháng 6, lỗi giao tiếp giữa module dồn một lúc |
| Tiến độ đo bằng tài liệu | "Đã xong 80%" nghĩa là đã viết 80% tài liệu, chưa phải 80% phần mềm chạy được |

> ✅ **Tự kiểm tra 3:** trong câu chuyện mục 1, giả sử người thiết kế ở tháng 3 rất giỏi và đã viết đúng "phải khóa ghế khi đặt". Waterfall còn rủi ro gì?
> <details><summary>Đáp án</summary>Thiết kế đúng trên giấy chưa chắc được code đúng. Không có cách nào kiểm chứng "4 người code 4 module, ghép lại, có khóa đúng không" trước tháng 7. Rủi ro không chỉ nằm ở chỗ "có nghĩ tới không" mà ở chỗ "nghĩ tới rồi thì <b>lúc nào biết chắc</b> nó chạy đúng".</details>

---

## 4. V-Model: lên kế hoạch kiểm thử ngay khi thiết kế

### 4.1. Hình dạng

V-Model giữ thứ tự của Waterfall, nhưng **bẻ đôi** nó thành chữ V. Nhánh trái là các bước đặc tả, từ rộng tới hẹp. Nhánh phải là các mức kiểm thử, từ hẹp tới rộng. Mỗi bước bên trái **sinh ra** kế hoạch test cho mức tương ứng bên phải.

```
 Yêu cầu người dùng ─────────── kế hoạch ───────────► Acceptance test
     Đặc tả hệ thống ─────────── kế hoạch ─────────► System test
         Thiết kế kiến trúc ─────── kế hoạch ─────► Integration test
             Thiết kế module ─────── kế hoạch ──► Unit test
                          \                     /
                           ────► Lập trình ────
```

Đọc sơ đồ theo cách này: khi viết dòng yêu cầu "không bao giờ bán một ghế cho hai người", bạn **viết luôn** kịch bản acceptance test "100 người cùng mua A1, chỉ 1 người thành công". Test được **thiết kế** sớm. Nó vẫn chỉ được **chạy** khi đã có code.

### 4.2. Ghép V-Model với TicketHub

| Mức bên trái | Trong TicketHub | Mức test tương ứng | Trong TicketHub |
|---|---|---|---|
| Yêu cầu người dùng | User story + acceptance criteria trong backlog (SEAT-03: "hold hết hạn thì ghế quay về AVAILABLE") | Acceptance test | Demo cuối sprint: tự chạy lệnh và đối chiếu từng ô acceptance criteria |
| Đặc tả hệ thống | Danh sách lệnh CLI (`seat hold <eventId> A1 A2 --ttl 600`) | System test | Chạy chương trình thật qua CLI, kiểm tra output |
| Thiết kế kiến trúc | Ba tầng `cli → application → domain` (DOM-05) | Integration test | Test use case ở tầng `application` với repository in-memory thật |
| Thiết kế module | `Seat` có máy trạng thái (DOM-03) | Unit test | `SeatTest`, `SeatTransitionTest` |

### 4.3. V-Model giải quyết được gì, chưa giải quyết được gì?

- **Được:** buộc người viết yêu cầu nghĩ "kiểm chứng điều này thế nào?". Yêu cầu mơ hồ ("hệ thống phải ổn định") không viết được test, nên bị phát hiện ngay từ nhánh trái. Ý tưởng này sống mãi: **acceptance criteria** của mỗi story TicketHub chính là tinh thần V-Model ([G2.03](03-yeu-cau.md)).
- **Chưa được:** vẫn là một lô lớn. Ở câu chuyện mục 1, V-Model giúp kịch bản "100 người mua A1" **có sẵn** từ tháng 1, nhưng vẫn chỉ **chạy** được ở tháng 7.

V-Model phổ biến ở ngành có quy định chặt và cần chứng minh mỗi yêu cầu đã được kiểm thử, ví dụ phần mềm ô tô (tiêu chuẩn ISO 26262 dùng hình chữ V làm mô hình tham chiếu).

> ✅ **Tự kiểm tra 4:** test nào trong TicketHub là **unit test**, test nào gần với **system test**: (a) test `Seat.hold()` ném lỗi khi ghế đang `BOOKED`; (b) chạy `./mvnw -q compile exec:java -Dexec.args="--help"` và kiểm tra danh sách lệnh in ra.
> <details><summary>Đáp án</summary>(a) Unit test: một class, không I/O. (b) Gần system test: chạy cả chương trình qua giao diện thật (CLI) như người dùng.</details>

---

## 5. Lặp, tăng dần và Spiral: cầu nối sang Agile

### 5.1. Iterative và incremental khác nhau thế nào?

Hai từ này hay đi cặp nhưng nghĩa khác nhau. Jeff Patton có một ví dụ rất dễ nhớ bằng bức tranh Mona Lisa:

```
 INCREMENTAL (tăng dần): vẽ xong hẳn từng mảnh
 ┌────┬────┬────┐   ┌────┬────┬────┐   ┌────┬────┬────┐
 │████│    │    │   │████│████│    │   │████│████│████│
 │████│    │    │ ► │████│████│    │ ► │████│████│████│
 └────┴────┴────┘   └────┴────┴────┘   └────┴────┴────┘
 Phải biết trước cả bức tranh trông thế nào.

 ITERATIVE (lặp): phác cả bức, rồi tinh chỉnh dần
 ┌──────────────┐   ┌──────────────┐   ┌──────────────┐
 │  phác chì    │ ► │  tô màu thô  │ ► │  hoàn thiện  │
 └──────────────┘   └──────────────┘   └──────────────┘
 Mỗi vòng đều có "cả bức", chỉ khác độ chi tiết.
```

- **Incremental:** giao từng phần chạy được. TicketHub M0 thêm dần: sơ đồ ghế, rồi giữ ghế, rồi đặt vé, rồi gợi ý ghế.
- **Iterative:** làm lại cùng một thứ cho tốt hơn. `Seat` ở M0 là Java trong bộ nhớ; ở M3 cùng khái niệm đó được lưu trong PostgreSQL, có thêm cơ chế khóa để chống bán trùng.

Agile dùng **cả hai**: mỗi sprint thêm một lát cắt (incremental) và sẵn sàng làm lại phần cũ khi học được điều mới (iterative).

### 5.2. Spiral: đi theo rủi ro

Mô hình Spiral (Barry Boehm, cuối thập niên 1980) đi theo vòng xoắn. Mỗi vòng có bốn bước: đặt mục tiêu → **xác định và xử lý rủi ro lớn nhất** (thường bằng một bản thử nghiệm) → phát triển và kiểm chứng → lập kế hoạch vòng sau.

Điểm đáng học: **thứ tự làm việc do rủi ro quyết định**, không do thứ tự pha. Nếu áp vào câu chuyện mục 1, vòng đầu tiên của Spiral sẽ là: "rủi ro lớn nhất của web bán vé là bán trùng ghế, vậy làm ngay một bản thử 100 request cùng lúc". CONC-01 ở M0 chính là cách làm đó.

---

## 6. Agile

### 6.1. Tuyên ngôn Agile (2001)

Năm 2001, 17 người làm phần mềm gặp nhau và viết **Agile Manifesto**. Bốn giá trị (diễn đạt lại):

- **Con người và sự tương tác** hơn quy trình và công cụ.
- **Phần mềm chạy được** hơn tài liệu đầy đủ.
- **Cộng tác với khách hàng** hơn đàm phán hợp đồng.
- **Phản hồi với thay đổi** hơn bám theo kế hoạch.

Câu cuối của tuyên ngôn mới là chỗ hay bị bỏ qua: **vế bên phải vẫn có giá trị**, chỉ là vế bên trái được coi trọng hơn. Agile không nói "bỏ tài liệu", "bỏ kế hoạch".

Kèm theo là 12 nguyên tắc. Vài nguyên tắc liên quan trực tiếp tới bài này:

| Nguyên tắc (diễn đạt lại) | Trong TicketHub |
|---|---|
| Giao phần mềm chạy được thường xuyên, từ vài tuần tới vài tháng, càng ngắn càng tốt | Sprint 2 tuần, cuối sprint có bản chạy được |
| Phần mềm chạy được là **thước đo chính** của tiến độ | Story chỉ "Done" khi merge và CI xanh, không phải khi "code gần xong" |
| Chào đón thay đổi yêu cầu, kể cả khi đã muộn | Ý tưởng mới ghi vào backlog, xếp ưu tiên ở sprint sau |
| Đơn giản, tức là tối đa hóa lượng việc **không cần làm** | Rủi ro "over-engineering" trong backlog: chỉ làm đủ acceptance criteria |
| Định kỳ nhìn lại cách làm và điều chỉnh | Retro cuối mỗi sprint |

### 6.2. Agile là triết lý, không phải quy trình

Agile không quy định họp gì, board có cột nào. Những thứ đó thuộc về các **khung làm việc** (framework) cụ thể:

- **Scrum:** sprint cố định, ba trách nhiệm, các sự kiện (planning, daily, review, retro). Xem [G2.02](02-scrum-kanban.md).
- **Kanban:** luồng liên tục, giới hạn việc đang làm. Cũng ở [G2.02](02-scrum-kanban.md).
- **XP (Extreme Programming):** tập trung vào kỹ thuật: TDD, pair programming, tích hợp liên tục, refactor. Bạn sẽ gặp TDD ở [G5.02](../gd5-kiem-thu/02-tdd.md).

### 6.3. Bốn hiểu lầm hay gặp

| Hiểu lầm | Thực tế |
|---|---|
| "Agile thì không cần tài liệu" | Cần tài liệu **có người đọc**: README, ADR, glossary. TicketHub có đủ cả ba ngay ở M0 |
| "Agile thì không cần thiết kế trước" | Thiết kế **vừa đủ** trước (class diagram M0 có trước code), rồi tiếp tục thiết kế khi học thêm |
| "Agile thì không cam kết được ngày" | Cam kết được ngày **hoặc** phạm vi; cố định cả hai cùng lúc thì mô hình nào cũng khó ([G2.05](05-uoc-luong.md)) |
| "Có daily standup là Agile" | Họp không làm nên Agile. Thiếu vòng phản hồi ngắn với phần mềm chạy được thì vẫn là Waterfall đội lốt |

---

## 7. Bên trong: ba núm vặn của mọi mô hình

Mọi mô hình SDLC có thể mô tả bằng ba "núm vặn". Hiểu chúng thì bạn tự suy ra được ưu nhược của bất kỳ mô hình nào, kể cả mô hình chưa có tên.

### 7.1. Núm 1: kích thước lô việc (batch size)

Bao nhiêu việc đi qua một pha **cùng một lúc**?

```
Waterfall:  [ 28 story ] ─► thiết kế ─► code ─► test        (1 lô)
Agile:      [1] ─► thiết kế ─► code ─► test
                [1] ─► thiết kế ─► code ─► test              (28 lô nhỏ)
                    [1] ─► ...
```

Lô lớn có hai cái giá:

- **Chờ đợi:** tính năng làm xong ở tháng 4 phải nằm chờ cả các tính năng khác qua pha test ở tháng 7.
- **Lỗi bị chôn:** một sai lầm thiết kế ảnh hưởng tới cả lô. Lô càng lớn, càng nhiều code xây trên sai lầm đó trước khi nó bị phát hiện.

Ở TicketHub, [ADR-0001](../../adr/0001-branching-strategy.md) quy định mỗi nhánh chỉ phục vụ **một story** và sống tối đa **3 ngày**. Đó là quyết định về kích thước lô.

### 7.2. Núm 2: độ dài vòng phản hồi (feedback loop)

Mất bao lâu từ lúc ra một quyết định tới lúc **thực tế** cho biết quyết định đó đúng hay sai? TicketHub có nhiều vòng lồng nhau:

| Vòng phản hồi | Câu hỏi được trả lời | Độ dài |
|---|---|---|
| IDE báo lỗi biên dịch | Code có đúng cú pháp, đúng kiểu không? | Vài giây |
| `./mvnw test` trên máy | Logic có đúng như test mô tả không? | Vài giây đến vài chục giây |
| Git hook khi commit | Commit message, tên nhánh có đúng quy ước không? | Tức thì |
| CI trên PR | Trên máy sạch, mọi kiểm tra có qua không? | Vài phút |
| Tự review PR theo checklist | Có quên test lỗi, quên ghi Big-O không? | Vài giờ |
| Demo cuối sprint | Tính năng có đúng thứ người dùng cần không? | 2 tuần |
| Retro cuối mốc | Cách làm có hiệu quả không? | 8 tuần (M0) |

Waterfall ở mục 1 có vòng "code có chạy đúng dưới tải không?" dài **6 tháng**. TicketHub có vòng đó dài **vài ngày** (CONC-01). Một quy luật đơn giản: **quyết định nào rủi ro thì cần vòng phản hồi ngắn**.

### 7.3. Núm 3: lúc nào chốt quyết định

Chốt sớm thì dễ lập kế hoạch, nhưng chốt khi **ít thông tin nhất**. Chốt muộn thì có thêm thông tin, nhưng có thể làm việc khác bị chờ. Giới Agile hay nói "chốt vào **thời điểm có trách nhiệm cuối cùng**" (last responsible moment): muộn nhất có thể mà chưa gây hại.

Ví dụ trong TicketHub:
- Chọn khóa thô hay khóa mịn: chốt ở CONC-02, **sau khi** đã đo thông lượng, ghi vào ADR-0003. Chốt sớm hơn là đoán.
- Chọn trunk-based: chốt ngay ở INF-02 (ADR-0001), vì mọi story sau đều phụ thuộc vào nó. Chốt muộn hơn sẽ gây hại.

### 7.4. Đặt các mô hình lên cùng một bảng

| Mô hình | Kích thước lô | Vòng phản hồi từ code chạy thật | Chốt yêu cầu và thiết kế |
|---|---|---|---|
| Waterfall | Cả dự án | Rất dài (tới pha test) | Đầu dự án |
| V-Model | Cả dự án | Rất dài, nhưng test đã được thiết kế sớm | Đầu dự án |
| Spiral | Mỗi vòng | Vừa (mỗi vòng có bản thử nghiệm) | Theo rủi ro, từng vòng |
| Agile (Scrum) | Một sprint, nhiều story nhỏ | 1–4 tuần | Từng sprint |
| Kanban / DevOps | Một story | Vài ngày, tới cả production | Liên tục |

> 💬 **Về "chi phí sửa lỗi tăng theo thời gian":** bạn sẽ hay gặp câu "lỗi phát hiện ở production đắt gấp 100 lần lỗi phát hiện lúc viết yêu cầu". Hướng thì đúng (mục 1 là ví dụ), nhưng **con số chính xác** thì đáng ngờ: nhiều người đã truy lại nguồn gốc và thấy dữ liệu gốc mỏng, lấy từ các dự án thập niên 1970–1980. Hãy dùng lập luận cơ chế ("lỗi càng muộn, càng nhiều thứ xây trên nó") thay vì trích một hệ số cụ thể.

---

## 8. DevOps: kéo vòng lặp tới tận vận hành

Agile rút ngắn vòng **"làm → người dùng phản hồi"**. Nhưng nhiều công ty làm Agile vẫn giữ một bức tường: đội phát triển "ném" code sang đội vận hành vài tháng một lần. Lỗi chỉ xuất hiện trên production thì đội phát triển biết rất muộn.

**DevOps** phá bức tường đó: người viết code cũng chịu trách nhiệm code chạy ổn trên production. Muốn vậy cần tự động hóa: CI/CD, hạ tầng dạng code, giám sát.

```
  Agile:    Kế hoạch ─► Code ─► Test ─► Demo ─┐
               ▲                              │
               └──────── phản hồi ◄───────────┘

  DevOps:   Kế hoạch ─► Code ─► Build ─► Test ─► Release ─► Deploy ─► Vận hành ─► Giám sát
               ▲                                                                      │
               └────────────────────────── phản hồi ◄─────────────────────────────────┘
```

TicketHub đã có phần đầu từ M0: CI chạy `./mvnw verify` cho mọi PR (INF-04, [G1.05](../gd1-cong-cu/05-ci.md)). Phần sau đến dần: deploy tự động lên staging ở M5, log, metrics và SLO ở M6.

---

## 9. Chọn mô hình nào?

### 9.1. Bộ câu hỏi

| Câu hỏi | Nếu "có" thì nghiêng về |
|---|---|
| Yêu cầu đã rõ và gần như không đổi? | Waterfall / V-Model |
| Sai sót có thể gây hại cho người, hoặc cần cơ quan kiểm định? | V-Model, tài liệu đầy đủ (có thể vẫn làm lặp bên trong) |
| Có phần cứng hoặc thứ không sửa được sau khi giao? | Thiết kế trước nhiều hơn |
| Chưa biết chắc người dùng cần gì? | Agile |
| Có rủi ro kỹ thuật lớn chưa ai thử? | Spiral / spike sớm |
| Khách hàng tham gia thường xuyên được? | Agile |
| Việc đến liên tục, khó gom thành kế hoạch 2 tuần (hỗ trợ, vận hành)? | Kanban |
| Hợp đồng giá cố định, phạm vi cố định? | Waterfall, hoặc Agile với hợp đồng theo từng giai đoạn |

### 9.2. Thực tế: hầu như ai cũng lai

Rất ít công ty theo đúng sách một mô hình. Dạng hay gặp:

- **Kế hoạch theo quý hoặc theo mốc** (giống pha), bên trong chạy sprint.
- **Thiết kế vừa đủ trước:** design doc, ADR cho quyết định lớn ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)), rồi chi tiết làm dần.
- Một kiểu lai hay bị chê là **"Water-Scrum-Fall"**: yêu cầu chốt kiểu Waterfall, giữa thì chạy sprint, cuối thì release và test tích hợp kiểu Waterfall. Sprint ở giữa không đem lại phản hồi thật, vì người dùng vẫn chỉ thấy sản phẩm ở cuối.

---

## 10. Luyện tập

Làm ra giấy hoặc một file nháp ngoài repo. Mắc quá 20 phút thì mở gợi ý.

### Bài 1: chọn mô hình

Chọn mô hình (hoặc lai) cho từng dự án, **nêu 2 đặc điểm** của dự án dẫn tới lựa chọn:

(a) Phần mềm điều khiển máy thở trong bệnh viện.
(b) App đặt vé của một startup chưa chắc khách cần gì.
(c) Hệ thống tính thuế theo luật mới, luật đã ban hành, hạn áp dụng cố định.
(d) Đội 3 người chuyên sửa lỗi và hỗ trợ khách hàng cho TicketHub sau khi ra mắt.

<details>
<summary>Đáp án mẫu</summary>

| | Lựa chọn | Đặc điểm quyết định |
|---|---|---|
| (a) | V-Model, tài liệu và truy vết đầy đủ; bên trong vẫn có thể làm lặp và test tự động | Sai sót gây hại tính mạng; cần kiểm định, chứng minh từng yêu cầu đã được test |
| (b) | Agile (Scrum) | Chưa biết người dùng muốn gì, cần học nhanh; sản phẩm sửa được mỗi tuần |
| (c) | Lai: phạm vi do luật cố định (gần Waterfall), nhưng làm theo vòng lặp và tích hợp sớm để lộ lỗi sớm | Yêu cầu ổn định và có hạn chót cứng, nhưng tích hợp với hệ thống cũ là rủi ro lớn |
| (d) | Kanban | Việc đến liên tục, không đoán trước, ưu tiên thay đổi theo ngày |

Chấm: nếu bạn chọn khác nhưng lý do dựa trên **đặc điểm dự án** (không phải "Agile tốt hơn"), bạn đã đúng tinh thần bài.

</details>

### Bài 2: ghép V-Model

Với mỗi hoạt động, ghi mức test tương ứng của V-Model và mức đặc tả bên trái sinh ra nó:

1. `SeatTransitionTest` kiểm tra đủ 4 chuyển trạng thái hợp lệ và các chuyển sai.
2. Chạy lệnh `seat hold <eventId> A1 A2 --ttl 600` rồi `seat map <eventId>`, kiểm tra A1, A2 hiện `H`.
3. Demo cuối Sprint 2: đi qua từng acceptance criteria của SEAT-03, đánh dấu đạt/không đạt.
4. Test use case `HoldSeats` ở tầng `application` với `InMemoryEventRepository` thật và `Clock` cố định.

<details>
<summary>Đáp án</summary>

| # | Mức test | Đặc tả sinh ra nó |
|---|---|---|
| 1 | Unit test | Thiết kế module: máy trạng thái của `Seat` (DOM-03) |
| 2 | System test | Đặc tả hệ thống: danh sách lệnh CLI và định dạng sơ đồ (SEAT-02, SEAT-03) |
| 3 | Acceptance test | Yêu cầu người dùng: acceptance criteria của story |
| 4 | Integration test | Thiết kế kiến trúc: tầng `application` gọi `domain` qua port (DOM-05) |

</details>

### Bài 3: viết lại câu chuyện Waterfall theo Spiral

Lấy dự án ở mục 1.1. Viết kế hoạch cho **3 vòng đầu tiên** của Spiral: mỗi vòng ghi (1) rủi ro lớn nhất đang xử lý, (2) bản thử nghiệm hoặc việc làm để giảm rủi ro, (3) cách biết rủi ro đã được xử lý.

<details>
<summary>💡 Gợi ý</summary>

Liệt kê rủi ro của web bán vé trước: bán trùng ghế, chịu tải lúc mở bán, tích hợp cổng thanh toán, ban tổ chức đổi ý về tính năng. Xếp theo "khả năng xảy ra × thiệt hại".

</details>

<details>
<summary>Đáp án mẫu</summary>

| Vòng | Rủi ro | Việc làm | Biết đã xử lý khi |
|---|---|---|---|
| 1 | Bán trùng ghế khi nhiều người mua cùng lúc | Bản thử: chỉ có bảng ghế và một API giữ ghế; bắn 100 request cùng lúc vào A1 | 100 lần chạy, lần nào cũng đúng 1 request thành công |
| 2 | Không chịu được tải lúc mở bán | Đo bản thử ở vòng 1 với 1.000 request/giây | Độ trễ p99 dưới ngưỡng đã thống nhất (xem [G2.03](03-yeu-cau.md)) |
| 3 | Tích hợp thanh toán: trừ tiền rồi mà không có vé | Bản thử với môi trường sandbox của cổng thanh toán; thử gửi webhook trễ, gửi trùng | Không có kịch bản nào để khách mất tiền mà không có booking hoặc hoàn tiền |

Ban tổ chức đổi ý cũng là rủi ro lớn, nhưng xử lý bằng cách **cho họ xem sớm** (demo mỗi vòng), không bằng bản thử kỹ thuật.

</details>

### Bài 4: đo vòng phản hồi của chính bạn

Trên repo TicketHub, đo thật (bấm giờ) hai vòng: (a) sửa một dòng trong `SeatCode` (ví dụ thêm một dấu cách), chạy `./mvnw test`, xem kết quả, rồi hoàn tác thay đổi; (b) mở tab **Actions** trên GitHub, chọn workflow **CI**, bấm **Run workflow** (workflow có bật `workflow_dispatch` nên chạy tay được), chờ tới khi có kết quả. Rồi trả lời: nếu vòng (b) dài 20 phút, bạn sẽ thay đổi thói quen làm việc thế nào?

<details>
<summary>Đáp án mẫu</summary>

Con số cụ thể tùy máy và tùy lúc GitHub bận hay rảnh. Thường (a) cỡ vài chục giây, (b) cỡ vài phút. Nếu (b) dài 20 phút: luôn chạy `./mvnw verify` trên máy trước khi đẩy để CI ít khi đỏ; gom nhiều sửa nhỏ trước khi đẩy; và xem lại vì sao CI chậm (cache Maven có bật không, có bước nào thừa không). Ý chính: **vòng phản hồi dài làm người ta né nó**, và khi né thì lỗi được phát hiện muộn hơn.

</details>

---

## 11. Áp dụng vào TicketHub

TicketHub không theo đúng một mô hình nào. Nó **lai có chủ đích**, và bạn nên nói được vì sao từng phần được chọn.

### 11.1. Quy trình hiện tại, nhìn qua ba núm vặn

| Thành phần | Nguồn gốc | Núm vặn |
|---|---|---|
| Roadmap chia mốc M0 → M9, mỗi mốc gắn một giai đoạn học | Giống các pha, nhưng mỗi mốc ra một **phần mềm chạy được** (incremental) | Lô lớn ở mức mốc, có chủ đích: để học theo thứ tự |
| Sprint 2 tuần, có mục tiêu sprint, demo, retro | Scrum | Vòng phản hồi 2 tuần |
| Board `Backlog → Ready → In Progress → Review → Done` | Kanban | Thấy được việc đang dở |
| Mỗi story có acceptance criteria kiểm tra được | V-Model | Test được nghĩ ra cùng lúc với yêu cầu |
| Glossary, class diagram, ADR có trước code | Thiết kế vừa đủ trước | Chốt sớm những gì nhiều thứ phụ thuộc vào |
| CONC-01 ở M0, trước khi có database | Spiral (xử lý rủi ro sớm) | Rút ngắn vòng phản hồi cho rủi ro lớn nhất |
| CI trên mọi PR, nhánh sống tối đa 3 ngày | DevOps, trunk-based | Lô nhỏ, vòng phản hồi vài phút |

### 11.2. Quyết định cho M1: làm "pha yêu cầu" mà không thành Waterfall

M1 là mốc phân tích nghiệp vụ: viết PRD, user story, NFR cho bản web. Nghe rất giống pha "Yêu cầu" của Waterfall. Để không rơi vào bẫy ở mục 1:

| Quyết định | Lý do | Phương án đã loại |
|---|---|---|
| **Giới hạn thời gian** cho M1 (3–4 tuần theo roadmap) | Yêu cầu không bao giờ "đủ"; hết thời hạn thì chốt bản tốt nhất hiện có | Viết tới khi "đầy đủ", vì không bao giờ tới |
| PRD là **tài liệu sống**, sửa qua PR khi học thêm ([G2.04](04-prd-srs.md)) | Ở M3–M4 chắc chắn phát hiện điều M1 chưa nghĩ tới | Ký duyệt một lần rồi khóa |
| Mỗi rủi ro lớn ghi thành **câu hỏi mở**, kèm cách kiểm chứng sớm | Theo tinh thần Spiral | Giả định ngầm rồi để tới M4 mới biết |
| Chỉ viết chi tiết (acceptance criteria) cho phần sẽ làm ở M3; phần xa hơn để ở mức user story | Chi tiết viết quá sớm sẽ lỗi thời | Viết chi tiết mọi thứ cho tới M9 |

### 11.3. Ghi vào retro

Cuối mỗi mốc ([DOC-04](../../TicketHub-M0-Backlog.md#5-epic--story-chi-tiết)), thêm một mục vào `docs/retro/m0.md`: **"Rủi ro nào lộ ra muộn hơn mong muốn, và vòng phản hồi nào lẽ ra bắt được nó sớm hơn?"** Câu hỏi này biến bài học của mục 7 thành thói quen.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| "Agile nên không cần tài liệu" | Tuyên ngôn nói vế phải **vẫn có giá trị** (mục 6.1) | Tài liệu vừa đủ, có người đọc, luôn cập nhật: README, ADR, glossary |
| "Agile nên không cần thiết kế" | Thiếu thiết kế thì mỗi story kéo một hướng, kiến trúc nát dần | Thiết kế vừa đủ trước, quyết định lớn ghi ADR |
| Gọi là Agile nhưng 6 tháng mới cho người dùng xem một lần | Vòng phản hồi dài là bản chất Waterfall, dù có họp daily | Demo phần mềm chạy được mỗi sprint |
| Coi Waterfall là "sai" trong mọi trường hợp | Có dự án yêu cầu ổn định, cần kiểm định (mục 3.3) | Chọn theo đặc điểm dự án (mục 9) |
| Để rủi ro lớn nhất tới cuối vì "chưa tới pha đó" | Câu chuyện mục 1 | Làm bản thử cho rủi ro lớn sớm (Spiral, spike) |
| Trích "lỗi muộn đắt gấp 100 lần" như sự thật đo được | Số liệu gốc đáng ngờ (mục 7.4) | Giải thích bằng cơ chế: lỗi muộn có nhiều thứ xây trên nó |
| Nhầm iterative với incremental | Hai ý khác nhau (mục 5.1) | Incremental = thêm phần mới; iterative = làm lại phần cũ cho tốt hơn |

---

## 13. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> So sánh Waterfall và Agile. Khi nào bạn chọn Waterfall?</summary>

Waterfall làm cả dự án như một lô: chốt yêu cầu, thiết kế, rồi code, rồi test. Dễ lập hợp đồng và có tài liệu đầy đủ, nhưng phản hồi từ phần mềm chạy thật đến rất muộn. Agile chia thành vòng lặp ngắn, mỗi vòng có phần mềm chạy được để lấy phản hồi.

Tôi chọn Waterfall (hoặc V-Model) khi yêu cầu ổn định và đã biết rõ, có ràng buộc kiểm định hoặc an toàn, hoặc có phần cứng không sửa được sau khi giao. Kể cả khi đó, tôi vẫn muốn làm bản thử cho rủi ro kỹ thuật lớn nhất thật sớm.

</details>

<details>
<summary><b>Q2.</b> "Agile nghĩa là không cần tài liệu." Bạn nghĩ sao?</summary>

Sai. Tuyên ngôn Agile nói phần mềm chạy được được coi trọng **hơn** tài liệu đầy đủ, và nói rõ vế sau vẫn có giá trị. Tài liệu nên vừa đủ và có người đọc. Ví dụ trong project của tôi: README để người mới chạy được, ADR ghi lý do các quyết định lớn, glossary để code và tài liệu dùng chung từ ngữ.

</details>

<details>
<summary><b>Q3.</b> V-Model là gì? Nó còn giá trị gì trong team Agile?</summary>

V-Model ghép mỗi bước đặc tả với một mức test: yêu cầu người dùng với acceptance test, đặc tả hệ thống với system test, kiến trúc với integration test, thiết kế module với unit test. Test được thiết kế cùng lúc với đặc tả. Trong team Agile, ý tưởng đó sống trong acceptance criteria của mỗi story và trong test pyramid: mỗi tầng thiết kế có tầng test tương ứng.

</details>

<details>
<summary><b>Q4.</b> Iterative và incremental khác nhau thế nào?</summary>

Incremental là giao thêm từng phần mới chạy được. Iterative là làm lại cùng một phần cho tốt hơn qua nhiều vòng. Ví dụ: thêm tính năng giữ ghế sau tính năng sơ đồ ghế là incremental; viết lại cơ chế giữ ghế từ bộ nhớ sang Redis là iterative. Agile dùng cả hai.

</details>

<details>
<summary><b>Q5.</b> DevOps liên quan gì tới Agile?</summary>

Agile rút ngắn vòng phản hồi giữa đội phát triển và người dùng. DevOps kéo vòng đó tới tận triển khai và vận hành: đội phát triển chịu trách nhiệm code chạy ổn trên production, nhờ CI/CD, hạ tầng dạng code và giám sát. Không có DevOps, team Agile vẫn có thể bị chặn ở khâu "chờ đội vận hành deploy".

</details>

<details>
<summary><b>Q6.</b> Kể về quy trình trong project của bạn.</summary>

Trả lời theo khung: mô hình gì, vì sao, và một ví dụ nó giúp bạn. Ví dụ: "TicketHub chạy sprint 2 tuần với board Kanban, mỗi story có acceptance criteria và đi qua PR có CI. Tôi đưa phần concurrency vào ngay mốc đầu tiên, khi app còn là CLI, để thấy lỗi bán trùng ghế sớm. Nhờ vậy khi lên REST API và PostgreSQL, tôi thiết kế cơ chế khóa ngay từ đầu chứ không phải vá sau."

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt

- SDLC có các **hoạt động** cố định; **mô hình** là cách sắp xếp chúng.
- Waterfall: một lô lớn, chốt sớm, phản hồi từ code chạy thật đến muộn. Hợp khi yêu cầu ổn định, cần kiểm định.
- V-Model: mỗi bước đặc tả sinh ra một mức test, nên test được thiết kế sớm, nhưng vẫn chạy muộn.
- Spiral: thứ tự làm việc theo rủi ro. Agile: vòng lặp ngắn, vừa incremental vừa iterative.
- Ba núm vặn: **kích thước lô, độ dài vòng phản hồi, lúc chốt quyết định**. Rủi ro càng lớn càng cần vòng ngắn.
- DevOps kéo vòng phản hồi tới vận hành. Thực tế ai cũng lai; TicketHub lai có chủ đích.

### 14.2. Flashcard

| Hỏi | Đáp |
|---|---|
| SDLC là gì? | Vòng đời phần mềm: yêu cầu → thiết kế → code → test → triển khai → vận hành |
| Vì sao lỗi bán trùng ghế lộ muộn ở Waterfall? | Code chạy thật dưới tải lần đầu ở pha test |
| V-Model ghép yêu cầu người dùng với mức test nào? | Acceptance test |
| Spiral chọn việc làm trước theo tiêu chí gì? | Rủi ro lớn nhất |
| Incremental khác iterative? | Thêm phần mới / làm lại phần cũ cho tốt hơn |
| Bốn giá trị Agile? | Con người, phần mềm chạy được, cộng tác khách hàng, phản hồi thay đổi (hơn vế còn lại) |
| Ba núm vặn của mô hình SDLC? | Kích thước lô, độ dài vòng phản hồi, lúc chốt quyết định |
| Water-Scrum-Fall là gì? | Chạy sprint ở giữa nhưng đầu và cuối vẫn kiểu Waterfall |

### 14.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn không làm phần mềm: **"Vì sao một app bán vé nên cho thử 100 người mua cùng một ghế ngay từ tuần thứ 5, khi còn chưa có giao diện web?"** Nếu bạn nói được ý "lỗi càng phát hiện muộn, càng nhiều thứ đã xây trên nó", là bạn đã hiểu bài.

## Đọc thêm

- agilemanifesto.org: bốn giá trị và 12 nguyên tắc (có bản tiếng Việt).
- Winston Royce (1970), *Managing the Development of Large Software Systems*: đọc để thấy tác giả bị gắn với "Waterfall" thật ra đã cảnh báo gì.
- Ian Sommerville, *Software Engineering*: các chương về quy trình phần mềm và phát triển Agile.
- Jeff Patton, bài blog *"Don't Know What I Want, But I Know How to Get It"* (2008): ví dụ Mona Lisa về iterative và incremental.
- *The DevOps Handbook* (Kim, Humble, Debois, Willis): phần "The Three Ways" về luồng và phản hồi.
