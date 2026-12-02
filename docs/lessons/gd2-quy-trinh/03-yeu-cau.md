# G2.03 — Yêu cầu: stakeholder, user story, use case, chức năng và phi chức năng

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M1) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2 giờ |
| **Cần biết trước** | [G2.01 SDLC](01-sdlc.md) (V-Model: yêu cầu sinh ra test) · [G2.02 Scrum và Kanban](02-scrum-kanban.md) (backlog, Definition of Ready) |
| **Dùng cho** | **M1**: user story, NFR có số đo cho TicketHub web · viết AC cho mọi story từ nay · đầu vào cho [G2.04 PRD](04-prd-srs.md) |
| **Roadmap** | GĐ2 — Thu thập yêu cầu, user story, use case, yêu cầu chức năng và phi chức năng, acceptance criteria (Given–When–Then) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Lập** danh sách stakeholder của một tính năng, xếp theo mức ảnh hưởng và mức quan tâm, và **phát hiện** người bị bỏ sót.
2. **Phỏng vấn** một stakeholder: hỏi câu mở, dùng "5 lần tại sao" để **tách nhu cầu khỏi giải pháp** họ tự nghĩ ra.
3. **Viết** user story đạt tiêu chí INVEST, và **tách** một story quá lớn.
4. **Viết** acceptance criteria dạng Given–When–Then có cả luồng lỗi và trường hợp biên, rồi **biến** chúng thành danh sách test.
5. **Viết** yêu cầu phi chức năng đo được, **suy ra** con số bằng ước lượng nhanh thay vì đoán.
6. **Viết** use case có luồng thay thế, và chọn được khi nào dùng use case thay cho user story.
7. **Phát hiện** các "mùi" của yêu cầu xấu: từ mơ hồ, giải pháp trá hình, gộp nhiều ý.

## Bản đồ bài học

```
 1. Bài toán: tin nhắn của ban tổ chức ──► 2. Yêu cầu có mấy tầng ──► 3. Stakeholder
                                                                          │
 6. Acceptance criteria ◄── 5. User story, INVEST ◄── 4. Thu thập: phỏng vấn, 5 lần tại sao
        │
        ▼
 7. Phi chức năng có số đo ──► 8. Use case ──► 9. Mùi yêu cầu xấu ──► 10. Luyện tập
                                                                          │
                                    13. Ôn tập ◄── 12. Sai lầm, phỏng vấn ◄── 11. Áp dụng M1
```

---

## 1. Bài toán: một tin nhắn, ba cách hiểu sai

### 1.1. Tình huống

Xong M0, TicketHub chuẩn bị lên web. Chị Mai, trưởng ban tổ chức Rock Night (nhân vật giả định để luyện tập), gửi tin nhắn:

> "Em ơi, đợt trước bán vé bằng Google Form loạn quá, có ghế bán cho 2 người, khách thì kêu chậm. Lần này chị muốn web bán vé xịn: mở bán là khách vào chọn ghế mua luôn, **không trùng**, **nhanh**, chị **theo dõi được doanh thu**. Có cả **mã giảm giá cho fan club** nha. Tháng 2 mở bán."

Nếu bạn đọc xong rồi mở IDE code luôn, đây là ba thứ có thể xảy ra.

### 1.2. Ba cách hiểu sai

| Chị Mai viết | Lập trình viên hiểu và làm | Chị Mai thật ra cần |
|---|---|---|
| "không trùng" | Không cho một email đặt hai lần | Không bao giờ có **một ghế** thuộc **hai booking** |
| "theo dõi được doanh thu" | Nút xuất Excel danh sách booking cuối ngày | Xem **số ghế đã bán theo từng khu, gần thời gian thực**, để quyết định có mở thêm khu đứng hay chạy quảng cáo cho khu ế |
| "mã giảm giá cho fan club" | Một mã chung `FANCLUB` giảm 10% | Mỗi thành viên một mã, **dùng một lần**, chỉ cho khu Standard. Mã chung sẽ bị chia sẻ lên mạng trong 5 phút |

Không ai trong bảng trên lười hay kém. Họ đọc **cùng một câu** và điền vào chỗ trống bằng giả định của mình. Sai ở tầng yêu cầu là loại sai đắt nhất: code chạy hoàn hảo, test xanh hết, nhưng **làm đúng một thứ sai**. Như [G2.01](01-sdlc.md) đã nói, càng phát hiện muộn, càng nhiều thứ xây trên nó.

### 1.3. Ý tưởng then chốt

Tin nhắn của chị Mai không phải yêu cầu. Nó là **điểm bắt đầu của một cuộc trò chuyện**. Công việc của bài này là biến cuộc trò chuyện đó thành những câu:

- **cụ thể** (ai, làm gì, trong điều kiện nào),
- **kiểm chứng được** (viết được test, đo được),
- **có lý do** (để làm gì),

trước khi viết dòng code đầu tiên.

---

## 2. Yêu cầu có mấy tầng?

Ví dụ đời thường: **đặt may áo dài cưới**.

- "Tôi muốn đẹp trong ngày cưới, chụp ảnh lên hình rõ" là **mục tiêu**.
- "Tôi muốn mặc vừa, ngồi xuống được, giơ tay chào khách được" là việc **người mặc làm được**.
- Số đo vòng eo 64 cm, tà dài chạm mắt cá là **đặc tả** cho thợ may.
- "Vải không nhăn sau 8 tiếng mặc" là **chất lượng**.
- "Phải xong trước ngày 15 tháng Chạp, ngân sách 5 triệu" là **ràng buộc**.

Phần mềm cũng vậy. Karl Wiegers (*Software Requirements*) chia yêu cầu thành các tầng:

| Tầng | Trả lời | TicketHub web |
|---|---|---|
| **Yêu cầu kinh doanh** (business requirement) | Vì sao làm dự án này? | Bán hết 5.000 vé Rock Night mà không có sự cố bán trùng |
| **Yêu cầu người dùng** (user requirement) | Người dùng làm được gì? | Khách chọn ghế trên sơ đồ và thanh toán online |
| **Yêu cầu chức năng** (functional requirement) | Hệ thống phải **làm gì**? | Hệ thống giữ ghế đã chọn trong 10 phút |
| **Yêu cầu phi chức năng** (non-functional requirement, NFR) | Hệ thống làm **tốt tới mức nào**? | 99% lượt giữ ghế phản hồi dưới 800 ms khi có 1.000 request/giây |
| **Ràng buộc** (constraint) | Điều gì không được chọn khác? | Mở bán tháng 2; thanh toán qua cổng có sẵn, không tự xử lý thẻ |

Đi từ trên xuống: mỗi tầng dưới phải **phục vụ** tầng trên. Một yêu cầu chức năng không truy về được mục tiêu nào là ứng viên để cắt.

---

## 3. Stakeholder: ai quan tâm, ai bị ảnh hưởng?

### 3.1. Định nghĩa

**Stakeholder** (bên liên quan) là **mọi người hoặc tổ chức bị ảnh hưởng bởi hệ thống, hoặc có thể ảnh hưởng tới nó**. Không chỉ người dùng.

Bỏ sót một stakeholder là bỏ sót **cả một nhóm yêu cầu**. Ví dụ: quên nhân viên soát vé thì không ai nghĩ tới tính năng quét QR, và đến tối diễn, 5.000 người xếp hàng ở cửa để người soát dò tên trong file Excel.

### 3.2. Danh sách cho TicketHub web

| Stakeholder | Quan tâm điều gì | Hay bị quên? |
|---|---|---|
| Khách mua vé | Mua nhanh, chọn được ghế ưng ý, không mất tiền oan | Không |
| Thành viên fan club | Được ưu đãi, được mua trước | Có (là nhóm con của khách) |
| Ban tổ chức (organizer) | Tạo sự kiện, đặt giá, bán hết vé, xem tình hình bán | Không |
| Nhân viên soát vé | Kiểm tra vé nhanh ở cửa, kể cả khi mạng yếu | **Có** |
| Chủ địa điểm (venue) | Sơ đồ ghế đúng với thực tế, không bán quá sức chứa | **Có** |
| Kế toán của ban tổ chức | Đối soát tiền về với số vé bán | **Có** |
| Cổng thanh toán (đối tác) | Tích hợp đúng chuẩn, xử lý webhook | Có |
| Đội vận hành | Hệ thống không sập lúc mở bán, có cảnh báo | Có |
| Pháp chế | Lưu dữ liệu cá nhân đúng quy định về bảo vệ dữ liệu cá nhân | **Có** |
| Kẻ đầu cơ vé (bot) | Muốn mua hàng loạt để bán lại | Có. Đây là stakeholder **tiêu cực**: yêu cầu của bạn là chặn họ |

### 3.3. Xếp theo ảnh hưởng và quan tâm

Không thể dành thời gian như nhau cho mọi người. Lưới **ảnh hưởng × quan tâm** giúp chọn:

```
 Ảnh hưởng
 (quyết định được
  dự án)
    cao │  GIỮ HÀI LÒNG              QUẢN LÝ CHẶT
        │  chủ địa điểm,             ban tổ chức (chị Mai)
        │  pháp chế                  
        │                            
    thấp│  THEO DÕI                  GIỮ THÔNG TIN
        │  kế toán                   khách mua vé, fan club,
        │                            nhân viên soát vé
        └──────────────────────────────────────────────
              thấp                         cao      Mức quan tâm
```

- **Quản lý chặt:** gặp thường xuyên, mời xem demo mỗi sprint.
- **Giữ hài lòng:** hỏi đúng lúc về điều họ quyết định (chủ địa điểm: sức chứa từng khu; pháp chế: được lưu những gì).
- **Giữ thông tin:** khách hàng không ngồi họp với bạn, nhưng bạn phải **đại diện** cho họ: khảo sát, thử nghiệm với vài người thật.

> ✅ **Tự kiểm tra 3:** vì sao "kẻ đầu cơ vé" là stakeholder, và nó sinh ra yêu cầu gì?
> <details><summary>Đáp án</summary>Họ có thể ảnh hưởng mạnh tới hệ thống (gom hết vé đẹp, gây tải lớn bằng bot). Yêu cầu sinh ra để chống họ: giới hạn số ghế mỗi khách giữ, giới hạn tốc độ request (rate limit), xác minh người thật. Nghĩ tới stakeholder tiêu cực là cách tìm ra yêu cầu bảo mật.</details>

---

## 4. Thu thập yêu cầu: hỏi gì, hỏi thế nào

### 4.1. Các kỹ thuật

| Kỹ thuật | Hợp khi | TicketHub |
|---|---|---|
| **Phỏng vấn** | Cần hiểu sâu lý do, quy trình hiện tại | Gặp chị Mai 45 phút |
| **Quan sát** (đi theo người dùng làm việc thật) | Người dùng làm theo thói quen, không tự kể ra được | Đứng ở cửa soát vé một buổi diễn |
| **Workshop** | Nhiều stakeholder phải thống nhất | Ban tổ chức + chủ địa điểm chốt sơ đồ khu |
| **Prototype / mockup** | Người dùng khó hình dung, cần "thấy" mới góp ý được | Vẽ sơ đồ ghế bằng giấy cho 3 bạn fan thử chọn ghế |
| **Phân tích tài liệu, hệ thống cũ** | Đã có quy trình đang chạy | Xem lại Google Form và file Excel đợt trước |
| **Xem đối thủ** | Thị trường có sẵn sản phẩm tương tự | Thử mua vé trên vài trang bán vé đang hoạt động |

### 4.2. Phỏng vấn: bốn nguyên tắc

1. **Hỏi câu mở, không hỏi câu có/không.** "Chị muốn có báo cáo không?" luôn được trả lời "có". "Lần mở bán trước, chị theo dõi tình hình bán thế nào?" mới ra thông tin.
2. **Hỏi về quá khứ cụ thể, không hỏi về tương lai giả định.** "Kể lại lần gần nhất có ghế bị bán trùng" cho dữ liệu thật. "Chị nghĩ khách sẽ thích tính năng gì?" cho đoán mò.
3. **Hỏi "để làm gì" trước "làm thế nào".** Stakeholder hay đưa sẵn giải pháp ("chị cần nút xuất Excel"). Việc của bạn là đào xuống nhu cầu.
4. **Nhắc lại bằng lời của mình** cuối mỗi chủ đề: "Em hiểu là... đúng không chị?".

### 4.3. "5 lần tại sao" trên một yêu cầu thật

Kỹ thuật này đến từ hệ thống sản xuất của Toyota: hỏi "tại sao" liên tiếp tới khi chạm tới nguyên nhân gốc. Con số 5 chỉ là ước chừng; dừng khi câu trả lời đã là **mục tiêu kinh doanh**.

```
Chị Mai:  "Chị cần xuất Excel doanh thu."
Bạn:      "Chị dùng file Excel đó để làm gì ạ?"                    (tại sao 1)
Chị Mai:  "Để xem bán được bao nhiêu."
Bạn:      "Chị xem con số đó lúc nào, rồi quyết định gì?"          (tại sao 2)
Chị Mai:  "Tối mở bán, cứ 15 phút chị xem một lần."
Bạn:      "Lần trước, xem xong chị đã làm gì?"                     (tại sao 3)
Chị Mai:  "Thấy khu VIP hết sau 10 phút mà khu Standard còn nhiều,
           chị cho chạy quảng cáo khu Standard. Nhưng lúc có file
           thì đã 11 giờ đêm, trễ rồi."
Bạn:      "Vậy điều chị cần là biết khu nào bán chậm, càng sớm càng
           tốt, để kịp quyết định quảng cáo, đúng không ạ?"         (nhắc lại)
Chị Mai:  "Đúng rồi. Và nếu khu Standard hết nhanh thì chị mở thêm
           khu đứng."
```

Kết quả: nhu cầu thật **không phải** "nút xuất Excel", mà là **"xem số ghế đã bán theo từng khu, cập nhật trong vòng 1 phút, trong suốt buổi mở bán"**. Nút Excel vẫn có thể cần cho kế toán, nhưng đó là một nhu cầu khác của một stakeholder khác.

### 4.4. Ghi chép sau phỏng vấn

Sau mỗi buổi, viết ngay (trong ngày) bốn mục:

| Mục | Ví dụ từ buổi với chị Mai |
|---|---|
| **Nhu cầu** (đã xác nhận) | Xem ghế đã bán theo khu, trễ tối đa 1 phút |
| **Quy tắc nghiệp vụ** | Mã fan club: mỗi người một mã, dùng 1 lần, giảm 10%, chỉ khu Standard |
| **Giả định** (chưa xác nhận) | Mỗi khách giữ tối đa 8 ghế một lần |
| **Câu hỏi mở** | Mã fan club có cộng dồn với giảm giá mua sớm không? Hủy vé có hoàn tiền không, hoàn bao nhiêu? |

Giả định và câu hỏi mở phải được **viết ra**. Giả định ngầm là nguồn lỗi lớn nhất của tầng yêu cầu.

---

## 5. User story

### 5.1. Định dạng

```
Là <vai trò>, tôi muốn <làm gì>, để <đạt giá trị gì>.
```

Định dạng này phổ biến từ khoảng năm 2001 (công ty Connextra ở Anh). Ví dụ:

> **US-05.** Là **ban tổ chức**, tôi muốn **xem số ghế đã bán theo từng khu, cập nhật trong vòng 1 phút**, để **kịp quyết định chạy quảng cáo hoặc mở thêm khu trong lúc mở bán**.

Phần **"để..."** là phần quan trọng nhất. Nó cho team **lý do**, nhờ đó team có thể đề xuất giải pháp tốt hơn điều stakeholder nghĩ ra. Thiếu phần "để", câu chuyện ở mục 4.3 sẽ dừng lại ở nút Excel.

### 5.2. Story là lời hẹn một cuộc trò chuyện: 3C

Ron Jeffries mô tả user story bằng ba chữ C:

- **Card** (thẻ): một câu ngắn, đủ để nhớ. Không phải đặc tả đầy đủ.
- **Conversation** (trò chuyện): chi tiết nằm trong trao đổi giữa người cần và người làm.
- **Confirmation** (xác nhận): acceptance criteria, ghi lại kết quả trò chuyện thành điều kiện kiểm tra được.

Nghĩa là: một story chỉ có câu "Là... tôi muốn... để..." thì **chưa sẵn sàng** để làm. Definition of Ready của TicketHub yêu cầu phải có acceptance criteria chính vì lý do này.

### 5.3. INVEST: sáu tiêu chí của story tốt

Bill Wake đưa ra bộ tiêu chí INVEST (2003). Mỗi tiêu chí kèm một ví dụ vi phạm trong TicketHub:

| Tiêu chí | Nghĩa | Vi phạm | Sửa |
|---|---|---|---|
| **I**ndependent | Làm và giao độc lập được, ít phụ thuộc story khác | "Thiết kế bảng ghế" và "API giữ ghế" phải làm cùng nhau mới có giá trị | Gộp thành một lát cắt dọc: "giữ một ghế" (có cả bảng, API, test) |
| **N**egotiable | Chi tiết còn bàn được, không phải hợp đồng | Story ghi sẵn "dùng Redis `SETNX`" | Bỏ giải pháp, giữ nhu cầu; giải pháp để team quyết |
| **V**aluable | Có giá trị với người dùng hoặc người trả tiền | "Là hệ thống, tôi muốn có cache" | "Là khách, tôi muốn sơ đồ ghế hiện ra trong 1 giây kể cả lúc mở bán" |
| **E**stimable | Ước lượng được | "Tích hợp thanh toán" khi chưa biết cổng nào | Làm một **spike** có giới hạn thời gian để tìm hiểu trước |
| **S**mall | Xong trong một sprint, tốt nhất vài ngày | "Là khách, tôi muốn mua vé" | Tách theo bước: xem sơ đồ, giữ ghế, thanh toán, nhận vé (xem [G2.05](05-uoc-luong.md)) |
| **T**estable | Kiểm chứng được | "Trang mua vé phải thân thiện" | Thêm AC đo được: "5 người dùng thử, ít nhất 4 người mua xong trong 3 phút không cần hỏi" |

### 5.4. Story map: nhìn toàn cảnh trước khi xếp ưu tiên

Backlog là một danh sách **phẳng**, nên rất khó thấy "khách đi qua những bước nào". **Story map** (Jeff Patton) xếp story thành hai chiều: hàng ngang là **hành trình** của người dùng, hàng dọc là các story cho mỗi bước, story quan trọng ở trên.

```
Hành trình:  Tìm sự kiện │ Chọn ghế     │ Giữ ghế        │ Thanh toán      │ Nhận vé    │ Vào cửa
─────────────────────────┼──────────────┼────────────────┼─────────────────┼────────────┼──────────────
Bản 1 (M3)   Xem danh    │ Xem sơ đồ    │ Giữ 10 phút    │ Thanh toán thẻ  │ Email      │ Quét QR
             sách        │ trạng thái   │ all-or-nothing │ qua cổng        │ có QR      │ online
─────────────────────────┼──────────────┼────────────────┼─────────────────┼────────────┼──────────────
Bản 2        Tìm theo    │ Gợi ý N ghế  │ Hàng chờ khi   │ Mã fan club     │ Vé trong   │ Quét khi
             tên         │ liền nhau    │ hết vé         │                 │ tài khoản  │ mất mạng
─────────────────────────┼──────────────┼────────────────┼─────────────────┼────────────┼──────────────
Sau này      Gợi ý theo  │ Xem góc nhìn │                │ Ví điện tử,     │ Chuyển     │
             sở thích    │ từ ghế       │                │ trả góp         │ nhượng vé  │
```

Đọc theo hàng ngang: **Bản 1** là lát cắt mỏng nhất mà khách vẫn đi **trọn hành trình** từ tìm tới vào cửa. Đó là cách chọn phạm vi cho một bản phát hành mà không bỏ quên bước nào.

---

## 6. Acceptance criteria: điều kiện để nói "đạt"

### 6.1. Given–When–Then

Acceptance criteria (AC) là các điều kiện cụ thể mà story phải thỏa để được chấp nhận. Dạng hay dùng nhất là **Given–When–Then**, xuất phát từ BDD (Behaviour-Driven Development, Dan North), và được ngôn ngữ **Gherkin** của công cụ Cucumber chuẩn hóa:

- **Given** (cho trước): trạng thái ban đầu.
- **When** (khi): **một** hành động.
- **Then** (thì): kết quả quan sát được.

Mỗi kịch bản (scenario) mô tả **một hành vi**. Dùng **dữ liệu cụ thể** (A1, 600 giây, 500.000 VND), không dùng "một ghế nào đó".

### 6.2. Ví dụ đầy đủ: giữ ghế

Story: *Là khách mua vé, tôi muốn giữ các ghế đã chọn trong 10 phút, để có thời gian thanh toán mà không bị người khác lấy mất.*

```gherkin
Feature: Giữ ghế có thời hạn

  Scenario: giữ thành công nhiều ghế trống
    Given sự kiện E1 có ghế A1 và A2 đang AVAILABLE
    When khách u1 giữ A1, A2 với TTL 600 giây lúc 20:00:00
    Then A1 và A2 chuyển sang HELD
    And có một hold của u1, hết hạn lúc 20:10:00

  Scenario: tất cả hoặc không
    Given A1 đang AVAILABLE và A2 đang HELD bởi khách u2
    When khách u1 giữ A1, A2
    Then yêu cầu bị từ chối với lỗi SeatNotAvailable cho ghế A2
    And A1 vẫn AVAILABLE

  Scenario: đúng thời điểm hết hạn là đã hết hạn
    Given hold H1 của u1 giữ A1, hết hạn lúc 20:10:00
    When hệ thống kiểm tra hết hạn lúc 20:10:00
    Then A1 trở về AVAILABLE
    And H1 ở trạng thái EXPIRED

  Scenario: vượt giới hạn số ghế
    Given khách u1 chưa giữ ghế nào
    When u1 giữ 9 ghế cùng lúc
    Then yêu cầu bị từ chối với thông báo "Mỗi lần giữ tối đa 8 ghế"
```

Để ý ba loại kịch bản: **luồng chính** (giữ thành công), **luồng lỗi** (ghế không trống, vượt giới hạn), **biên** (đúng 20:10:00). Phần lớn bug nằm ở hai loại sau, và đó cũng là phần hay bị quên nhất khi viết yêu cầu.

### 6.3. Khi có nhiều trường hợp giống nhau: bảng ví dụ

Quy tắc mã fan club (giả định chị Mai đã trả lời câu hỏi mở: không cộng dồn với giảm giá mua sớm, lấy mức có lợi hơn cho khách). Thay vì viết 5 kịch bản gần giống nhau, dùng **Scenario Outline** với bảng:

```gherkin
  Scenario Outline: áp dụng mã fan club
    Given ghế <ghế> thuộc khu <khu>, giá gốc <giá gốc>
    And đang có giảm giá mua sớm <mua sớm>
    When khách nhập mã fan club <trạng thái mã>
    Then giá phải trả là <giá phải trả>

    Examples:
      | ghế | khu      | giá gốc     | mua sớm | trạng thái mã  | giá phải trả |
      | C5  | Standard | 500.000 VND | 0%      | hợp lệ         | 450.000 VND  |
      | A1  | VIP      | 900.000 VND | 0%      | hợp lệ         | 900.000 VND  |
      | C5  | Standard | 500.000 VND | 15%     | hợp lệ         | 425.000 VND  |
      | C5  | Standard | 500.000 VND | 0%      | đã dùng        | 500.000 VND  |
      | C5  | Standard | 500.000 VND | 0%      | không tồn tại  | 500.000 VND  |
```

Bảng này đồng thời là **bảng quyết định** để chị Mai soát lại: dòng thứ ba (mua sớm 15% thắng mã fan club 10%) có đúng ý chị không? Hỏi lại trước khi code rẻ hơn nhiều so với sửa sau.

### 6.4. Từ AC tới test

Mỗi kịch bản trở thành ít nhất một test. Đây chính là ý tưởng V-Model ([G2.01](01-sdlc.md)) ở mức một story. Ví dụ ánh xạ sang tên test JUnit (trích đoạn minh họa, không phải code hoàn chỉnh):

```java
@Test
void holdIsAllOrNothing_whenOneSeatIsAlreadyHeld() {
  // Given: A1 AVAILABLE, A2 HELD bởi u2
  // When:  u1 giữ A1, A2
  // Then:  ném SeatNotAvailableException cho A2; A1 vẫn AVAILABLE
}
```

Tên test đọc lên giống câu nghiệp vụ, nên khi test đỏ, bạn biết ngay **quy tắc nào** bị phá. Viết test trước khi code theo đúng danh sách này là TDD ([G5.02](../gd5-kiem-thu/02-tdd.md)).

### 6.5. Dạng danh sách quy tắc

Không phải AC nào cũng cần Given–When–Then. Với ràng buộc đơn giản, **danh sách kiểm tra** gọn hơn. Backlog M0 dùng dạng này:

```
- [ ] Giữ nhiều ghế là all-or-nothing
- [ ] Các hold được lưu trong min-heap theo thời điểm hết hạn
- [ ] Inject Clock để test được mà không phải chờ thật
```

Quy tắc chọn: hành vi có **trạng thái trước và sau** (giữ, hủy, hết hạn) thì dùng Given–When–Then. Ràng buộc kỹ thuật hoặc định dạng thì dùng danh sách.

> ✅ **Tự kiểm tra 6:** kịch bản sau có vấn đề gì? *"Given có vài ghế trống, When khách giữ ghế và thanh toán, Then mọi thứ hoạt động bình thường."*
> <details><summary>Đáp án</summary>Ba vấn đề: (1) "vài ghế" không cụ thể, không viết được test; (2) When có <b>hai</b> hành động (giữ và thanh toán), nên khi hỏng không biết hỏng ở đâu, phải tách hai kịch bản; (3) "hoạt động bình thường" không quan sát được. Sửa: ghế cụ thể, một hành động, kết quả là trạng thái cụ thể (A1 chuyển HELD, có hold hết hạn lúc 20:10:00).</details>

---

## 7. Yêu cầu phi chức năng: phải có con số

### 7.1. Vì sao NFR quyết định kiến trúc

Hai hệ thống có **cùng** yêu cầu chức năng "khách giữ được ghế" có thể có kiến trúc khác hẳn nhau:

- Bán vé hội thảo 50 chỗ, mở bán cả tuần: một máy chủ, một database, khóa đơn giản là đủ.
- Bán vé concert 5.000 chỗ, 50.000 người vào cùng lúc 20:00: cần cache, khóa phân tán hoặc hàng đợi, load test, nhiều máy chủ.

Điểm khác nhau **chỉ nằm ở NFR**. Vì vậy NFR mơ hồ ("hệ thống phải nhanh") nguy hiểm hơn yêu cầu chức năng mơ hồ: nó làm bạn chọn sai kiến trúc ngay từ M2.

### 7.2. Các nhóm NFR

Chuẩn chất lượng sản phẩm **ISO/IEC 25010** (bản 2011) chia thành 8 nhóm: phù hợp chức năng, hiệu năng, tương thích, khả dụng (usability), độ tin cậy, bảo mật, khả năng bảo trì, khả năng chuyển đổi môi trường (portability). Bản sửa đổi 2023 đổi tên vài nhóm và thêm nhóm an toàn (safety). Bạn không cần thuộc chuẩn; dùng nó như **danh sách kiểm tra** để không bỏ sót.

Với TicketHub, các nhóm quan trọng nhất:

| Nhóm | Câu hỏi |
|---|---|
| Hiệu năng | Phản hồi nhanh tới đâu, dưới tải bao nhiêu? |
| Khả năng chịu tải / mở rộng | Bao nhiêu người, bao nhiêu request cùng lúc? |
| Độ tin cậy, tính sẵn sàng | Chạy được bao nhiêu phần trăm thời gian? |
| Tính đúng đắn của dữ liệu | Có bao giờ bán trùng ghế không? |
| Bảo mật, riêng tư | Ai được làm gì? Lưu dữ liệu cá nhân nào? |
| Khả năng bảo trì | Người khác sửa có dễ không? |
| Khả năng quan sát | Khi có sự cố, biết được hệ thống đang ra sao không? |
| Khả dụng | Người dùng mới có mua được vé mà không cần hướng dẫn không? |

### 7.3. Công thức một NFR đo được

```
<số đo> <ngưỡng> khi <điều kiện tải / môi trường>, kiểm chứng bằng <cách đo>
```

| Mơ hồ | Đo được |
|---|---|
| "Giữ ghế phải nhanh" | "Thời gian phản hồi API giữ ghế: p95 ≤ 300 ms, p99 ≤ 800 ms, khi tải 1.000 request/giây liên tục 10 phút, đo bằng load test trên staging" |
| "Hệ thống ổn định" | "API đặt vé sẵn sàng 99,9% mỗi tháng (tối đa khoảng 43 phút gián đoạn), đo bằng health check mỗi phút" |
| "Không bán trùng" | "Số ghế có hơn một booking hợp lệ luôn bằng 0; kiểm chứng bằng test 100 người cùng giữ một ghế chạy 100 lần, và truy vấn kiểm tra hằng ngày trên production" |

### 7.4. Vì sao dùng p95, p99 thay vì trung bình?

**p95** (percentile 95) là ngưỡng mà 95% request nhanh hơn. Trung bình che giấu những người chờ lâu.

Ví dụ 100 request giữ ghế: 95 request mất 100 ms, 5 request mất 5.000 ms (5 giây).

- Trung bình = (95 × 100 + 5 × 5.000) / 100 = (9.500 + 25.000) / 100 = **345 ms**. Nghe ổn.
- p95: xếp tăng dần, giá trị thứ 95 là **100 ms**.
- p99: giá trị thứ 99 là **5.000 ms**.

Trung bình 345 ms không cho bạn biết có **5 khách** phải nhìn màn hình quay 5 giây, đúng lúc tranh ghế. p99 cho biết. Lúc mở bán, 5% của 50.000 người là 2.500 người.

### 7.5. Con số lấy từ đâu? Ước lượng nhanh

Đừng đoán "1.000 request/giây" vì nghe tròn. **Suy ra** từ thông tin của stakeholder, và ghi rõ giả định:

```
Giả định (hỏi chị Mai, xem số liệu đợt trước):
  Sức chứa:                       5.000 ghế
  Người truy cập lúc mở bán:      ≈ 10 × sức chứa = 50.000 người
  Thời gian cao điểm:             5 phút đầu = 300 giây
  Request mỗi người trong 5 phút: xem sơ đồ ~3 lần, giữ ghế ~2 lần
                                  (lần đầu có thể trượt), thanh toán 1 lần
                                  ≈ 6 request

Tính:
  Tổng request  = 50.000 × 6        = 300.000
  Trung bình    = 300.000 / 300 s   = 1.000 request/giây
  Đỉnh          ≈ 3 × trung bình    = 3.000 request/giây  (hệ số 3 là giả định,
                                                            kiểm chứng sau bằng dữ liệu thật)
```

Con số 1.000 request/giây khớp với ví dụ NFR của M1 trong [roadmap](../../SWE-Roadmap.md). Quan trọng hơn con số là **chuỗi suy luận**: khi chị Mai nói "đợt này dự kiến 100.000 người", bạn sửa một dòng giả định và tính lại được ngay. Kỹ thuật này được luyện sâu ở [G9.06](../gd9-system-design/06-uoc-luong-luyen-de.md).

**Sẵn sàng 99,9% nghĩa là gì?** Một tháng 30 ngày có 30 × 24 × 60 = 43.200 phút. 0,1% của nó là **43,2 phút** được phép gián đoạn. 99,99% thì chỉ còn 4,32 phút. Mỗi số 9 thêm vào làm chi phí vận hành tăng rõ rệt, nên đừng viết "99,99%" chỉ vì nghe chuyên nghiệp. SLO được học kỹ ở [G7.04](../gd7-giam-sat/04-slo.md).

> ✅ **Tự kiểm tra 7:** chị Mai nói đợt sau là sân vận động 20.000 chỗ, tỉ lệ người truy cập/sức chứa vẫn là 10, các giả định khác giữ nguyên. Tải trung bình 5 phút đầu là bao nhiêu?
> <details><summary>Đáp án</summary>200.000 người × 6 request = 1.200.000 request / 300 giây = 4.000 request/giây trung bình, đỉnh khoảng 12.000 request/giây với hệ số 3. Gấp 4 lần, có thể làm thay đổi kiến trúc (cache sơ đồ ghế, hàng đợi vào cửa ảo).</details>

---

## 8. Use case: khi luồng có nhiều nhánh

### 8.1. Định dạng

User story ngắn, hợp để **lập kế hoạch**. Khi một tương tác có nhiều bước và nhiều nhánh lỗi, **use case** mô tả đầy đủ hơn: tác nhân, điều kiện trước, luồng chính, các luồng thay thế, điều kiện sau.

```
Use case UC-03: Xác nhận đặt vé
Tác nhân chính:  Khách mua vé
Tiền điều kiện:  Khách có hold H1 còn hạn cho ghế A1, A2
Đảm bảo khi thành công: Có booking B1 cho A1, A2; hai ghế ở trạng thái BOOKED

Luồng chính:
  1. Khách chọn "Thanh toán" cho hold H1.
  2. Hệ thống kiểm tra H1 còn hạn.
  3. Hệ thống tính tổng tiền theo chính sách giá tại thời điểm xác nhận.
  4. Khách thanh toán qua cổng thanh toán.
  5. Cổng thanh toán báo thành công.
  6. Hệ thống tạo booking B1; A1, A2 chuyển BOOKED.
  7. Hệ thống gửi email xác nhận kèm vé.

Luồng thay thế:
  2a. H1 đã hết hạn:
      2a1. Hệ thống báo lỗi HoldExpired; ghế đã được trả lại. Kết thúc.
  5a. Cổng thanh toán báo thất bại:
      5a1. Hệ thống giữ nguyên H1 tới khi hết hạn; khách có thể thử lại từ bước 4.
  5b. Cổng thanh toán không phản hồi trong 30 giây:
      5b1. Hệ thống hỏi lại trạng thái giao dịch trước khi cho thử lại (tránh trừ tiền hai lần).
  6a. Khách xác nhận lần hai cùng hold H1:
      6a1. Hệ thống trả lại booking B1 đã tạo, không tạo booking mới (idempotent).
```

### 8.2. Use case hay user story?

| | User story | Use case |
|---|---|---|
| Độ dài | Một câu + AC | Nửa trang tới vài trang |
| Mạnh ở | Lập kế hoạch, ưu tiên, ước lượng | Thấy hết các nhánh của một tương tác phức tạp |
| Hợp khi | Hầu hết tính năng | Thanh toán, hoàn tiền, đồng bộ với hệ thống ngoài |

Không phải chọn một. Cách hay dùng: backlog gồm user story; với story phức tạp như "thanh toán", viết thêm use case trong PRD hoặc trong issue, và mỗi luồng thay thế trở thành một kịch bản Given–When–Then. Để ý: luồng 5b và 6a ở trên chính là bài toán idempotency mà SEAT-04 đã tập ở M0 ([G4.12](../gd4-backend/12-idempotency-retry.md)).

---

## 9. Mùi của yêu cầu xấu

"Mùi" (smell) là dấu hiệu bề mặt cho thấy có thể có vấn đề, giống code smell. Khi đọc một yêu cầu, dò các mùi sau:

| Mùi | Ví dụ | Vì sao xấu | Sửa |
|---|---|---|---|
| Từ mơ hồ | nhanh, dễ dùng, thân thiện, nhiều, ổn định, tối ưu, hiện đại | Mỗi người hiểu một kiểu, không viết được test | Thay bằng số đo và điều kiện (mục 7.3) |
| Từ "lỏng" | nếu có thể, nên, hỗ trợ, v.v., ... | Không biết bắt buộc hay không, phạm vi tới đâu | Dùng "phải" / "nên" có chủ đích; liệt kê đủ, bỏ "v.v." |
| Giải pháp trá hình | "Dùng Redis để giữ ghế" | Khóa chặt cách làm trước khi phân tích | Viết nhu cầu: "Ghế được giữ đúng 10 phút, kể cả khi máy chủ khởi động lại" |
| Gộp nhiều ý | "Khách giữ ghế, thanh toán và nhận email" | Không test, ước lượng, ưu tiên riêng được | Tách thành nhiều yêu cầu |
| Chỉ có luồng thành công | Không nói gì khi ghế đã bị giữ | Lập trình viên tự quyết, mỗi người một kiểu | Thêm kịch bản lỗi và biên |
| Phủ định không kiểm chứng được | "Hệ thống không được chậm" | Không có ngưỡng | Chuyển thành ngưỡng dương: "p95 ≤ 300 ms" |
| Thiếu chủ thể | "Vé phải được kiểm tra" | Ai kiểm tra? Khi nào? | "Nhân viên soát vé quét QR tại cửa; hệ thống trả kết quả hợp lệ hay không trong 1 giây" |

---

## 10. Luyện tập

Làm ra một file nháp ngoài repo. Mỗi bài có đáp án mẫu; đáp án của bạn có thể khác mà vẫn đúng, miễn **qua được các tiêu chí** ghi trong đáp án.

### Bài 1: stakeholder của tính năng soát vé

Tính năng: *nhân viên dùng điện thoại quét mã QR trên vé ở cửa vào*. Liệt kê ít nhất 5 stakeholder, mỗi người một mối quan tâm, và đặt họ vào lưới ảnh hưởng × quan tâm.

<details>
<summary>Đáp án mẫu</summary>

| Stakeholder | Quan tâm | Ô trong lưới |
|---|---|---|
| Nhân viên soát vé | Quét nhanh, rõ kết quả, chạy được khi mạng yếu | Quan tâm cao, ảnh hưởng thấp → giữ thông tin (nhưng phải thử với họ) |
| Khách | Vào cửa nhanh; vé chụp màn hình vẫn dùng được | Quan tâm cao, ảnh hưởng thấp |
| Ban tổ chức | Không lọt vé giả, không cho một vé vào hai lần | Cao, cao → quản lý chặt |
| Chủ địa điểm | Số người vào không vượt sức chứa; cửa nào đông | Ảnh hưởng cao → giữ hài lòng |
| Đội vận hành | Hệ thống quét không sập lúc 19:30 khi cả nghìn người cùng vào | Theo dõi / giữ thông tin |
| Người làm vé giả | Muốn vé chụp lại hoặc sửa mã QR vẫn qua cửa | Stakeholder tiêu cực → sinh yêu cầu bảo mật (QR có chữ ký, mỗi vé chỉ vào được một lần) |

Tiêu chí đạt: có ít nhất một stakeholder "hay bị quên" (chủ địa điểm, vận hành, hoặc stakeholder tiêu cực).

</details>

### Bài 2: từ tin nhắn tới story

Viết **4 user story** đạt INVEST từ tin nhắn của chị Mai (mục 1.1). Với mỗi story, ghi một câu hỏi mở cần hỏi lại chị Mai.

<details>
<summary>Đáp án mẫu</summary>

| ID | Story | Câu hỏi mở |
|---|---|---|
| US-01 | Là khách, tôi muốn xem sơ đồ ghế với trạng thái từng ghế, để chọn được chỗ mình thích | Có hiện giá trên từng ghế không, hay chỉ màu theo khu? |
| US-02 | Là khách, tôi muốn giữ các ghế đã chọn trong 10 phút, để có thời gian thanh toán mà không mất ghế | 10 phút có đủ cho khách thanh toán qua ví điện tử không? Tối đa bao nhiêu ghế mỗi lần? |
| US-04 | Là thành viên fan club, tôi muốn dùng mã giảm giá cá nhân, để được ưu đãi dành cho fan | Mã có cộng dồn với giảm giá mua sớm không? Áp dụng cho khu nào? |
| US-05 | Là ban tổ chức, tôi muốn xem số ghế đã bán theo từng khu, cập nhật trong vòng 1 phút, để kịp quyết định quảng cáo hoặc mở thêm khu | Ngoài chị Mai còn ai cần xem? Có cần xem trên điện thoại không? |

Tiêu chí đạt: mỗi story có đủ ba phần; phần "để" nói giá trị cho người dùng, không phải mô tả kỹ thuật; không story nào ghi tên công nghệ.

</details>

### Bài 3: acceptance criteria cho hủy booking

Story: *Là khách đã đặt vé, tôi muốn hủy booking, để lấy lại tiền khi không thể đi.* Quy tắc (giả định đã hỏi): hủy trước giờ diễn **từ 48 giờ trở lên** thì hoàn 100%; dưới 48 giờ thì không cho hủy. Viết ít nhất 4 kịch bản Given–When–Then, trong đó có **biên đúng 48 giờ** và **hủy hai lần**.

<details>
<summary>💡 Gợi ý</summary>

"Từ 48 giờ trở lên" nghĩa là đúng 48:00:00 thì vẫn được hủy. Hãy viết một kịch bản ở đúng 48 giờ và một kịch bản ở 47 giờ 59 phút 59 giây. Nhớ rằng hủy thì ghế quay về AVAILABLE (glossary), và người đứng đầu hàng chờ (nếu có) được giữ ghế.

</details>

<details>
<summary>Đáp án mẫu</summary>

```gherkin
Scenario: hủy sớm được hoàn tiền đầy đủ
  Given booking B1 của u1 cho ghế A1, đã trả 500.000 VND
  And sự kiện diễn ra lúc 01/03/2027 20:00
  When u1 hủy B1 lúc 25/02/2027 10:00
  Then B1 ở trạng thái CANCELLED
  And A1 trở về AVAILABLE
  And u1 được hoàn 500.000 VND

Scenario: đúng 48 giờ trước giờ diễn vẫn được hủy
  Given booking B1 như trên
  When u1 hủy B1 lúc 27/02/2027 20:00:00
  Then B1 ở trạng thái CANCELLED

Scenario: dưới 48 giờ thì không cho hủy
  Given booking B1 như trên
  When u1 hủy B1 lúc 27/02/2027 20:00:01
  Then yêu cầu bị từ chối với thông báo "Chỉ hủy được trước giờ diễn ít nhất 48 giờ"
  And B1 vẫn ở trạng thái CONFIRMED

Scenario: hủy hai lần không hoàn tiền hai lần
  Given B1 đã ở trạng thái CANCELLED và đã hoàn 500.000 VND
  When u1 hủy B1 lần nữa
  Then không có khoản hoàn tiền mới
  And hệ thống trả về trạng thái CANCELLED hiện tại

Scenario: ghế được hủy chuyển cho người đầu hàng chờ
  Given u3 đang đứng đầu hàng chờ của sự kiện, cần 1 ghế
  When u1 hủy B1 (ghế A1) lúc 25/02/2027 10:00
  Then u3 có một hold mới cho A1
```

Lưu ý: tháng 2/2027 có 28 ngày, nên 48 giờ trước 01/03/2027 20:00 là **27/02/2027 20:00**. Biên theo lịch là chỗ dễ tính sai; khi viết test, dùng `Instant`/`Duration` thay vì tự cộng ngày tay.

Tiêu chí đạt: có kịch bản biên đúng 48 giờ và ngay sau 48 giờ; có kịch bản hủy lặp; mỗi kịch bản chỉ một hành động ở When.

</details>

### Bài 4: viết lại NFR cho đo được

Viết lại 5 câu sau theo công thức ở mục 7.3:
1. "Trang sơ đồ ghế phải tải nhanh."
2. "Hệ thống phải chịu được nhiều người mua cùng lúc."
3. "Dữ liệu khách hàng phải được bảo mật."
4. "Code phải dễ bảo trì."
5. "Quét vé ở cửa phải nhanh, kể cả khi mạng kém."

<details>
<summary>Đáp án mẫu</summary>

1. "Sơ đồ ghế của sự kiện 5.000 ghế hiển thị đầy đủ trên điện thoại tầm trung qua mạng 4G trong ≤ 2 giây (p95), khi có 50.000 người đang xem; đo bằng load test và công cụ đo hiệu năng trang trên staging."
2. "Hệ thống xử lý 1.000 request/giây trung bình và 3.000 request/giây đỉnh trong 5 phút, với tỉ lệ lỗi 5xx < 0,1%; đo bằng load test."
3. Tách thành nhiều yêu cầu, ví dụ: "Không lưu số thẻ thanh toán trong hệ thống TicketHub"; "Mật khẩu lưu bằng thuật toán băm chuyên dụng (bcrypt hoặc argon2)"; "Chỉ tài khoản có vai trò organizer của sự kiện xem được danh sách khách của sự kiện đó; kiểm chứng bằng test phân quyền".
4. "Domain logic có coverage ≥ 70%; `./mvnw verify` không có cảnh báo Checkstyle; mọi quyết định kiến trúc lớn có ADR." (Bảo trì khó đo trực tiếp, nên đo bằng các chỉ số đại diện.)
5. "Ứng dụng soát vé trả kết quả hợp lệ/không hợp lệ trong ≤ 1 giây (p95) khi có mạng; khi mất mạng, vẫn kiểm tra được vé bằng dữ liệu tải trước; một vé đã quét ở cửa này bị cửa khác từ chối chậm nhất sau một chu kỳ đồng bộ (ví dụ 30 giây)."

Tiêu chí đạt: mỗi câu có số đo, ngưỡng, điều kiện và cách kiểm chứng; câu 3 được tách nhỏ.

</details>

### Bài 5: soi lỗi story

Mỗi story sau vi phạm điều gì (INVEST hoặc mùi ở mục 9)? Viết lại.

1. "Là developer, tôi muốn dùng PostgreSQL."
2. "Là khách, tôi muốn mua vé."
3. "Là khách, tôi muốn giữ ghế, thanh toán và nhận vé qua email nhanh chóng."
4. "Là ban tổ chức, tôi muốn có báo cáo."

<details>
<summary>Đáp án mẫu</summary>

1. Không có giá trị cho người dùng (V), và là giải pháp trá hình. Nhu cầu đằng sau có thể là: "Là khách, tôi muốn vé đã mua không bao giờ bị mất, kể cả khi hệ thống khởi động lại." PostgreSQL là một cách đáp ứng, quyết định ở ADR.
2. Quá lớn (S), không ước lượng được (E). Tách theo hành trình: xem sơ đồ, giữ ghế, thanh toán, nhận vé (story map mục 5.4).
3. Gộp nhiều ý; "nhanh chóng" mơ hồ. Tách ba story; đưa "nhanh" thành NFR có số.
4. Thiếu phần "để" và mơ hồ. Áp "5 lần tại sao" (mục 4.3) để ra US-05.

</details>

---

## 11. Áp dụng vào TicketHub

### 11.1. Ngay bây giờ (M0): soi lại backlog

Backlog M0 đã có AC cho mọi story, nhưng ở dạng danh sách. Hãy thử chuyển AC của **SEAT-04** sang Given–When–Then trước khi làm story đó:

| AC trong backlog | Kịch bản Given–When–Then cần viết |
|---|---|
| Confirm hold đã hết hạn thì báo lỗi `HoldExpired` | Given hold H1 hết hạn lúc t, When confirm lúc t (đúng biên) và lúc t + 1 giây, Then ném `HoldExpiredException` |
| Confirm hai lần cùng một hold không tạo hai booking | Given H1 đã confirm thành booking B1, When confirm H1 lần nữa, Then trả về B1, số booking vẫn là 1 |
| Hủy booking trả ghế về AVAILABLE | Given B1 cho A1, A2, When hủy B1, Then **cả** A1 và A2 về AVAILABLE |

Bạn sẽ thấy ngay câu hỏi mà danh sách không trả lời: **"hết hạn" ở đúng thời điểm t thì sao?** Đó chính là quyết định "một định nghĩa `isExpired` duy nhất" ở [G0.09](../gd0-nen-tang/09-heap.md).

### 11.2. Ở M1: các quyết định

| Quyết định | Lý do | Phương án đã cân nhắc |
|---|---|---|
| Stakeholder "thật" cho project một người: tự đóng vai theo persona, **cộng** nhờ 2–3 người bạn thử mockup giấy | Không có khách thật, nhưng vẫn cần góc nhìn ngoài mình | Chỉ tự nghĩ: loại, vì không phát hiện được giả định của chính mình |
| Story đánh số `US-xx`, NFR đánh số `NFR-xx`, ghi trong PRD (`docs/prd.md`) | Để issue, test, PR tham chiếu tới ([G2.04](04-prd-srs.md)) | Chỉ để trong issue: khó thấy toàn cảnh, khó review cả bộ |
| AC Given–When–Then cho story của **bản 1** (M3); story xa hơn chỉ ở mức một câu | Chi tiết viết quá sớm sẽ lỗi thời | Viết AC cho mọi story tới M9: tốn công, đằng nào cũng sửa |
| Mọi NFR có **chuỗi suy luận** con số (mục 7.5), không chỉ có con số | Khi giả định đổi, tính lại được | Ghi con số trần: không ai biết nó từ đâu ra |
| Giả định và câu hỏi mở có mục riêng | Theo tinh thần Spiral: rủi ro phải nhìn thấy được | Giấu trong ghi chú: dễ quên |

### 11.3. Đầu ra M1 từ bài này

- [ ] Bảng stakeholder và lưới ảnh hưởng × quan tâm
- [ ] Story map của TicketHub web, đánh dấu lát cắt bản 1
- [ ] 8–15 user story đạt INVEST, có AC Given–When–Then cho story bản 1
- [ ] 6–10 NFR có số đo, điều kiện, cách kiểm chứng, chuỗi suy luận
- [ ] 1–2 use case cho luồng phức tạp nhất (xác nhận và thanh toán)
- [ ] Danh sách giả định và câu hỏi mở

Tất cả gom vào PRD ở bài tiếp theo.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Code ngay từ tin nhắn của stakeholder | Mỗi người điền chỗ trống bằng giả định riêng (mục 1.2) | Phỏng vấn, nhắc lại, ghi giả định và câu hỏi mở |
| Story không có phần "để..." | Mất lý do, không đề xuất được giải pháp tốt hơn | Hỏi "để làm gì" tới khi chạm mục tiêu kinh doanh |
| Ghi nguyên giải pháp stakeholder đề xuất ("nút Excel") | Giải pháp của họ có thể không giải quyết nhu cầu thật | "5 lần tại sao" (mục 4.3) |
| Chỉ viết luồng thành công | Bug nằm ở luồng lỗi và biên | Mỗi story có kịch bản lỗi và biên |
| NFR mơ hồ ("nhanh", "ổn định") | Không chọn được kiến trúc, không kiểm chứng được | Số đo + ngưỡng + điều kiện + cách đo |
| Dùng trung bình cho độ trễ | Che giấu người chờ lâu (mục 7.4) | p95, p99 |
| Con số NFR không có nguồn | Giả định đổi thì không biết sửa gì | Ghi chuỗi suy luận |
| Quên stakeholder "phụ" (soát vé, kế toán, pháp chế) | Mất cả một nhóm yêu cầu | Dùng danh sách mục 3.2 làm điểm xuất phát |
| Story quá lớn ("mua vé") | Không ước lượng được, không xong trong sprint | Tách theo hành trình (story map) hoặc theo quy tắc ([G2.05](05-uoc-luong.md)) |

---

## 13. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Yêu cầu chức năng và phi chức năng khác nhau thế nào? Cho ví dụ.</summary>

Chức năng nói hệ thống **làm gì**: "khách giữ được tối đa 8 ghế trong 10 phút". Phi chức năng nói hệ thống làm **tốt tới mức nào**: "p99 thời gian giữ ghế ≤ 800 ms khi tải 1.000 request/giây". NFR thường quyết định kiến trúc: cùng chức năng, tải 50 người và tải 50.000 người cần kiến trúc khác nhau.

</details>

<details>
<summary><b>Q2.</b> Một user story tốt trông thế nào?</summary>

Có vai trò, hành động, giá trị ("Là... tôi muốn... để..."), đạt INVEST, và có acceptance criteria kiểm tra được, gồm cả luồng lỗi và biên. Story là lời hẹn một cuộc trò chuyện (3C: card, conversation, confirmation), không phải đặc tả đầy đủ.

</details>

<details>
<summary><b>Q3.</b> Stakeholder yêu cầu "thêm nút xuất Excel". Bạn làm gì?</summary>

Hỏi để làm gì, lặp lại vài lần tới khi chạm nhu cầu thật. Ví dụ đào xuống thì thấy họ cần biết khu nào bán chậm để kịp chạy quảng cáo, nên một màn hình cập nhật mỗi phút có giá trị hơn file Excel cuối ngày. Sau đó nhắc lại bằng lời của mình để xác nhận, rồi mới viết story.

</details>

<details>
<summary><b>Q4.</b> Làm sao viết một NFR về hiệu năng cho đúng?</summary>

Gồm số đo (thời gian phản hồi API giữ ghế), ngưỡng theo percentile (p95 ≤ 300 ms, p99 ≤ 800 ms), điều kiện tải (1.000 request/giây trong 10 phút, trên môi trường giống production) và cách kiểm chứng (load test). Con số tải nên suy ra từ dữ liệu kinh doanh (số người, số request mỗi người, thời gian cao điểm), có ghi giả định.

</details>

<details>
<summary><b>Q5.</b> Khi nào dùng use case thay vì user story?</summary>

User story hợp để lập kế hoạch và ưu tiên. Use case hợp khi một tương tác có nhiều bước và nhiều nhánh lỗi cần thấy hết, như thanh toán: thất bại, timeout, xác nhận lặp. Thường dùng cả hai: story trong backlog, use case trong tài liệu yêu cầu cho story phức tạp, mỗi luồng thay thế thành một kịch bản test.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt

- Tin nhắn của stakeholder là điểm bắt đầu cuộc trò chuyện, không phải yêu cầu. Sai ở tầng yêu cầu là "làm đúng một thứ sai".
- Yêu cầu có tầng: kinh doanh → người dùng → chức năng; cộng phi chức năng và ràng buộc.
- Stakeholder là mọi người bị ảnh hưởng hoặc có ảnh hưởng, kể cả người hay bị quên và stakeholder tiêu cực.
- Phỏng vấn bằng câu mở, hỏi về quá khứ cụ thể, "5 lần tại sao" để tách nhu cầu khỏi giải pháp.
- User story: vai trò, hành động, giá trị; INVEST; 3C. Story map giúp chọn lát cắt đi trọn hành trình.
- Acceptance criteria Given–When–Then: dữ liệu cụ thể, một hành động, có luồng lỗi và biên; mỗi kịch bản thành test.
- NFR phải có số đo, ngưỡng (dùng percentile), điều kiện, cách kiểm chứng, và chuỗi suy luận ra con số.

### 14.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Stakeholder là ai? | Mọi người/tổ chức bị ảnh hưởng bởi hệ thống hoặc ảnh hưởng tới nó |
| INVEST là gì? | Independent, Negotiable, Valuable, Estimable, Small, Testable |
| 3C của user story? | Card, Conversation, Confirmation |
| Given–When–Then: When chứa mấy hành động? | Một |
| Vì sao dùng p99 thay vì trung bình? | Trung bình che giấu những request chậm |
| 99,9% sẵn sàng một tháng 30 ngày cho phép gián đoạn bao lâu? | Khoảng 43 phút |
| Công thức NFR đo được? | Số đo + ngưỡng + điều kiện + cách kiểm chứng |
| "Dùng Redis để giữ ghế" là mùi gì? | Giải pháp trá hình |
| Story map sắp xếp theo hai chiều nào? | Ngang: hành trình người dùng; dọc: mức ưu tiên |

### 14.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho chị Mai (người không làm phần mềm): **"Vì sao em cần hỏi chị nhiều câu như vậy trước khi làm, thay vì làm luôn theo tin nhắn?"** Dùng ví dụ mã fan club hoặc nút Excel. Nếu chị Mai trong tưởng tượng của bạn gật đầu, là bạn đã hiểu bài.

### 14.4. Luyện thêm

Chọn một ứng dụng bạn dùng hằng ngày (app gọi xe, app ngân hàng). Viết 3 user story, 6 kịch bản Given–When–Then (có lỗi và biên), 3 NFR có số đo cho một tính năng của nó. So với hành vi thật của app để xem họ đã chọn ngưỡng nào.

## Đọc thêm

- Karl Wiegers & Joy Beatty, *Software Requirements* (3rd ed.): các tầng yêu cầu, kỹ thuật thu thập, mẫu tài liệu.
- Mike Cohn, *User Stories Applied*: user story, INVEST, cách tách story.
- Jeff Patton, *User Story Mapping*: story map và cách chọn lát cắt phát hành.
- Tài liệu Gherkin tại cucumber.io/docs/gherkin: cú pháp Given–When–Then, Scenario Outline, Examples.
- ISO/IEC 25010: mô hình chất lượng sản phẩm, dùng làm danh sách kiểm tra NFR.
