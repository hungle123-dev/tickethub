# G2.04 — Viết PRD và SRS

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M1) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 2 giờ · Viết PRD thật cho M1: 2–3 buổi |
| **Cần biết trước** | [G2.03 Yêu cầu](03-yeu-cau.md) (stakeholder, user story, Given–When–Then, NFR có số đo) |
| **Dùng cho** | **M1**: `docs/prd.md` cho TicketHub web · đầu vào cho thiết kế M2 ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)) và test plan M4 ([G5.06](../gd5-kiem-thu/06-test-plan.md)) |
| **Roadmap** | GĐ2 — Viết SRS/PRD ngắn gọn · Đầu ra: một bản PRD và backlog hoàn chỉnh cho TicketHub |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Phân biệt** PRD, SRS, design doc, ADR, backlog: mỗi loại trả lời câu hỏi gì, ai đọc, sống bao lâu.
2. **Viết** một PRD ngắn cho TicketHub web theo khung có sẵn, có mục tiêu đo được, phần "không làm", yêu cầu đánh số.
3. **Viết** câu yêu cầu kiểu SRS bằng các mẫu EARS, và **kiểm tra** một câu yêu cầu theo các tiêu chí chất lượng.
4. **Lập** ma trận truy vết yêu cầu ↔ story ↔ test ↔ code, và **tự động** tìm yêu cầu chưa có test.
5. **Review** một PRD người khác viết và chỉ ra ít nhất 8 vấn đề.
6. **Quản lý** PRD như tài liệu sống trong repo: trạng thái, phiên bản, sửa qua PR.

## Bản đồ bài học

```
 1. Bài toán: 3 nguồn, 3 câu trả lời ──► 2. Tài liệu nào trả lời câu gì ──► 3. PRD từng mục
                                                                                │
 6. Bên trong: truy vết ◄── 5. SRS và mẫu câu EARS ◄── 4. Mini-PRD TicketHub web ◄┘
        │
        ▼
 7. Tài liệu sống ──► 8. Viết cho người đọc ──► 9. Luyện tập ──► 10. Áp dụng M1 ──► 11–13
```

---

## 1. Bài toán: ba nguồn, ba câu trả lời

### 1.1. Tình huống

Giả sử bạn làm xong phần phân tích ở [G2.03](03-yeu-cau.md), nhưng **không gom lại một chỗ**. Ba tuần sau, ở M3, bạn bắt đầu code tính năng giữ ghế và cần biết: **giữ ghế bao lâu?**

| Nguồn | Nói gì | Ngày |
|---|---|---|
| Issue US-02 trên GitHub | "Giữ ghế 10 phút" | Tuần 1 |
| Ghi chú cuộc gọi với chị Mai (file nháp trên máy) | "Chị bảo 15 phút, vì khách thanh toán bằng ví điện tử hay phải chuyển app" | Tuần 2 |
| Tin nhắn chị Mai gửi bạn của bạn (người làm giao diện) | "Đồng hồ đếm ngược 10 phút cho gấp gáp" | Tuần 3 |

Ai đúng? Không ai biết. Bạn code 10 phút. Người làm giao diện hiện đồng hồ 10 phút. Ở buổi demo, chị Mai hỏi "sao không phải 15 phút như chị nói?". Mất một vòng sửa, và tệ hơn, mất niềm tin.

### 1.2. Cách "ngây thơ": gom hết vào một file Word 60 trang

Phản xạ tự nhiên là viết **thật đầy đủ**: một tài liệu 60 trang, mục lục ba cấp, ký duyệt. Cách này hỏng theo ba kiểu:

- **Không ai đọc hết.** Người code chỉ tìm đúng đoạn mình cần, bỏ qua phần "câu hỏi mở" ở trang 54.
- **Lỗi thời sau hai tuần.** Sửa file Word phải xin duyệt lại, nên người ta ghi thay đổi vào chat. Lại về tình huống 1.1.
- **Trộn lẫn mọi thứ:** nhu cầu, thiết kế database, lịch họp, lẫn trong nhau.

### 1.3. Ý tưởng then chốt

Thứ bạn cần là **một nguồn sự thật duy nhất** (single source of truth) cho câu hỏi "làm **gì** và **vì sao**", với ba tính chất:

1. **Ngắn**, đọc trong 15 phút; chi tiết để phụ lục hoặc link.
2. **Sống**: sửa dễ, có lịch sử, ai cũng thấy thay đổi. Với TicketHub: Markdown trong repo, sửa qua PR.
3. **Đúng phạm vi**: chỉ trả lời "gì" và "vì sao". "Làm thế nào" thuộc về tài liệu khác (mục 2).

Khi có nguồn đó, câu trả lời cho "giữ ghế bao lâu?" nằm ở **một dòng** trong PRD, có lịch sử thay đổi: *"v0.3: đổi TTL từ 10 lên 15 phút theo yêu cầu ban tổ chức (thanh toán ví điện tử), xem câu hỏi Q2"*.

---

## 2. Tài liệu nào trả lời câu hỏi gì?

### 2.1. Ví dụ đời thường: xây nhà

| Khi xây nhà | Trả lời | Tương ứng phần mềm |
|---|---|---|
| Bản yêu cầu của chủ nhà: "4 người ở, 3 phòng ngủ, có chỗ để 2 xe máy, ngân sách 2 tỷ" | Cần **gì**, **vì sao** | **PRD** |
| Hồ sơ kỹ thuật cho nhà thầu: "phòng ngủ 1 rộng 3,6 m × 4,2 m, cửa sổ hướng Đông" | Cần gì, **chính xác tới từng con số** | **SRS** |
| Bản vẽ kết cấu: móng cọc, dầm, cột | Làm **thế nào** | **Design doc** |
| Biên bản "đổi mái tôn sang mái ngói vì chống nóng tốt hơn, chi phí thêm 80 triệu" | Một quyết định và lý do | **ADR** |
| Lịch thi công từng tuần | Làm **theo thứ tự nào** | **Backlog**, kế hoạch sprint |

### 2.2. Bảng so sánh

| Tài liệu | Câu hỏi chính | Ai viết | Ai đọc | Độ chi tiết | TicketHub |
|---|---|---|---|---|---|
| **PRD** (Product Requirements Document) | Vấn đề gì, cho ai, vì sao, thành công đo thế nào, làm gì và **không** làm gì | Product manager (ở TicketHub: bạn, đội mũ Product Owner) | Cả team, stakeholder | Vừa phải | `docs/prd.md` (M1) |
| **SRS** (Software Requirements Specification) | Hệ thống **phải** làm chính xác những gì | Business analyst, kỹ sư | Người code, tester, bên ký hợp đồng | Rất chi tiết, mỗi yêu cầu một câu đánh số | Không viết riêng; mượn cách viết câu cho phần yêu cầu của PRD |
| **Design doc / RFC** | Làm **thế nào**, các phương án, trade-off | Kỹ sư | Kỹ sư, reviewer | Theo độ phức tạp | M2, [G3.10](../gd3-thiet-ke/10-adr-design-doc.md) |
| **ADR** | Một quyết định kiến trúc, bối cảnh, hệ quả | Kỹ sư | Người sau này hỏi "sao lại làm thế này?" | Một quyết định | `docs/adr/` |
| **Backlog** | Làm gì **trước**, ai làm, bao nhiêu điểm | Product Owner + team | Team | Từng story | Backlog M0, GitHub Projects |
| **Test plan** | Kiểm chứng thế nào, rủi ro còn lại | Kỹ sư, QA | Team | Theo bản phát hành | M4, [G5.06](../gd5-kiem-thu/06-test-plan.md) |

Hai biến thể bạn sẽ gặp ngoài đời:
- **Amazon "PR/FAQ"** (Working Backwards): viết **thông cáo báo chí** giả định cho ngày ra mắt, kèm phần hỏi đáp, **trước khi** làm. Ép người viết bắt đầu từ góc nhìn khách hàng.
- **Shape Up "pitch"** (Basecamp): một trang mô tả vấn đề, **ngân sách thời gian** (appetite), phác thảo giải pháp, các "lỗ hổng" cần tránh. Ngắn hơn PRD, nhấn mạnh giới hạn thời gian.

Tên khác nhau, nhưng phần lõi giống nhau: **vấn đề, đối tượng, giá trị, phạm vi, ranh giới**.

> ✅ **Tự kiểm tra 2:** câu "Lượt giữ ghế được lưu trong Redis với TTL 900 giây" nên nằm trong tài liệu nào? Còn câu "Ghế được giữ 15 phút kể từ lúc khách bấm Giữ"?
> <details><summary>Đáp án</summary>Câu đầu là <b>cách làm</b>: design doc hoặc ADR. Câu sau là <b>nhu cầu</b>: PRD (hoặc SRS). Nếu sau này đổi Redis sang PostgreSQL, câu sau không đổi; đó là dấu hiệu nó đúng là yêu cầu.</details>

---

## 3. PRD: từng mục, và vì sao có mục đó

Không có mẫu PRD "chuẩn quốc tế". Khung dưới đây gom các mục mà hầu hết mẫu tốt đều có. Cột "Nếu thiếu" cho bạn biết vì sao mục đó tồn tại.

| # | Mục | Trả lời | Nếu thiếu thì |
|---|---|---|---|
| 0 | Đầu trang: trạng thái, phiên bản, người viết, người duyệt, ngày cập nhật | Tài liệu này đáng tin tới đâu? | Không biết đang đọc bản nháp hay bản đã chốt |
| 1 | Tóm tắt (TL;DR) | Đọc 30 giây thì nắm được gì? | Người bận không đọc tiếp |
| 2 | Bối cảnh và vấn đề | Ai đang gặp vấn đề gì? Bằng chứng? | Làm giải pháp cho vấn đề không có thật |
| 3 | Mục tiêu và chỉ số thành công | Làm sao biết đã thành công? | Ra mắt xong không biết nên tiếp tục hay bỏ |
| 4 | **Ngoài phạm vi** (non-goals) | Rõ ràng **không** làm gì? | Phạm vi phình dần (scope creep), tranh luận lặp lại |
| 5 | Người dùng, persona | Làm cho ai, họ khác nhau thế nào? | Thiết kế cho "người dùng chung chung", không hợp ai |
| 6 | Hành trình, phạm vi bản này | Người dùng đi qua những bước nào? Bản này phủ bước nào? | Bỏ quên một bước (ví dụ quên vào cửa) |
| 7 | Yêu cầu chức năng (đánh số) | Hệ thống làm gì? | Không có gì để test, truy vết |
| 8 | Yêu cầu phi chức năng (đánh số, có số đo) | Tốt tới mức nào? | Chọn sai kiến trúc |
| 9 | Ràng buộc, phụ thuộc | Điều gì không được chọn khác? Phụ thuộc ai? | Thiết kế ra thứ không được phép dùng |
| 10 | Giả định | Ta đang tin điều gì mà chưa kiểm chứng? | Giả định sai lộ ra muộn |
| 11 | **Câu hỏi mở** | Ta chưa biết gì? Ai trả lời, hạn khi nào? | Người code tự đoán |
| 12 | Rủi ro | Điều gì có thể làm hỏng? Giảm thế nào? | Bất ngờ |
| 13 | Kế hoạch phát hành | Ra mắt theo mấy bước? | Không ai biết bản 1 gồm gì |
| 14 | Lịch sử thay đổi | Đổi gì, khi nào, vì sao? | Lặp lại tình huống ở mục 1.1 |

### 3.1. Ba mục hay bị bỏ mà giá trị nhất

**Chỉ số thành công.** Chia làm hai loại:
- **Chỉ số mục tiêu**: thứ bạn muốn tăng hoặc giảm. Ví dụ: tỉ lệ lượt giữ ghế dẫn tới thanh toán thành công.
- **Chỉ số rào chắn** (guardrail): thứ **không được xấu đi** trong lúc theo đuổi mục tiêu. Ví dụ: số ghế bán trùng phải luôn bằng 0; số khiếu nại "bị trừ tiền mà không có vé" không tăng.

Thiếu rào chắn, người ta có thể "đạt mục tiêu" bằng cách làm hỏng thứ khác: tăng TTL lên 60 phút sẽ tăng tỉ lệ thanh toán thành công, nhưng ghế bị giữ lâu, khách khác không mua được.

**Ngoài phạm vi.** Viết rõ "không làm X ở bản này" và **lý do**. Khi ai đó hỏi "sao không có vé đứng?", câu trả lời có sẵn, kèm lý do, không cần họp lại. Non-goals cũng nhắc chính bạn khi muốn "tiện tay làm thêm".

**Câu hỏi mở.** Mỗi câu có **người trả lời** và **hạn**. Một câu hỏi mở không có người chịu trách nhiệm sẽ tồn tại mãi, và người code sẽ tự đoán.

---

## 4. Mini-PRD mẫu: TicketHub web, bản 1

Dưới đây là một PRD hoàn chỉnh ở mức "đủ dùng", gom kết quả của [G2.03](03-yeu-cau.md). Các số liệu về đợt bán trước là **giả định cho bài học**. Khi viết PRD thật cho M1, bạn thay bằng dữ liệu và giả định của mình, và nên tự viết trước rồi mới so với bản này.

```markdown
# PRD: TicketHub Web, bản 1

| Trạng thái | Phiên bản | Người viết | Người duyệt | Cập nhật |
|---|---|---|---|---|
| Đang review | 0.3 | <bạn> | Chị Mai (ban tổ chức) | <ngày> |

## 0. Tóm tắt
Ban tổ chức đang bán vé bằng form và bảng tính: có ghế bán trùng, khách chờ lâu,
ban tổ chức không biết khu nào bán chậm. Bản 1 cho khách chọn ghế trên sơ đồ, giữ ghế
15 phút, thanh toán online và nhận vé QR; ban tổ chức xem số ghế bán theo khu gần thời
gian thực. Thành công = 0 ghế bán trùng và ≥ 60% lượt giữ ghế dẫn tới thanh toán.

## 1. Bối cảnh và vấn đề
- Đợt bán trước (3.000 vé, bán qua form): 12 ghế bị bán cho 2 người, ban tổ chức
  phải gọi điện xin lỗi và hoàn tiền. (Nguồn: bảng tính đối soát của ban tổ chức.)
- Khoảng 40% tin nhắn khiếu nại trong tối mở bán là về "chờ lâu, không biết đã mua
  được chưa".
- Ban tổ chức chỉ có số liệu bán hàng vào cuối ngày, không kịp chạy quảng cáo cho
  khu bán chậm.

## 2. Mục tiêu và chỉ số
| Loại | Chỉ số | Hiện tại | Mục tiêu bản 1 |
|---|---|---|---|
| Mục tiêu | Tỉ lệ lượt giữ ghế dẫn tới thanh toán thành công | không đo được | ≥ 60% |
| Mục tiêu | Thời gian từ lúc vào trang tới khi nhận vé (trung vị) | không đo được | ≤ 4 phút |
| Mục tiêu | Độ trễ số liệu bán theo khu cho ban tổ chức | ~1 ngày | ≤ 1 phút |
| Rào chắn | Số ghế có hơn 1 booking hợp lệ | 12 / 3.000 | 0 |
| Rào chắn | Khiếu nại "bị trừ tiền mà không có vé" | chưa ghi nhận | 0 trường hợp không tự xử lý được trong 24 giờ |

## 3. Ngoài phạm vi bản 1
- Vé đứng (không số ghế): sơ đồ và luật giữ ghế khác hẳn; xét ở bản 2.
- App di động native: web trên điện thoại đủ cho bản 1.
- Tự xử lý thẻ thanh toán: dùng cổng thanh toán có sẵn, không lưu số thẻ.
- Chuyển nhượng, bán lại vé: rủi ro gian lận cao, cần nghiên cứu riêng.
- Nhiều đơn vị tiền tệ: chỉ VND.

## 4. Người dùng
- **Lan** (khách, 22 tuổi): mua trên điện thoại, 4G, lúc 20:00 cùng hàng chục nghìn
  người; sợ nhất là "trả tiền rồi mà không có vé".
- **Chị Mai** (ban tổ chức): tạo sự kiện, đặt giá theo khu, theo dõi bán hàng trên
  laptop tối mở bán.
- **Anh Tùng** (nhân viên soát vé): đứng ở cửa, một tay cầm điện thoại, cần biết
  "vé hợp lệ hay không" trong 1 giây.

## 5. Hành trình và phạm vi bản 1
Tìm sự kiện → Chọn ghế → Giữ ghế → Thanh toán → Nhận vé → Vào cửa.
Bản 1 phủ đủ 6 bước ở mức tối thiểu (xem story map trong phụ lục A).

## 6. Yêu cầu chức năng
| ID | User story | Ưu tiên | Ghi chú AC |
|---|---|---|---|
| US-01 | Là khách, tôi muốn xem sơ đồ ghế với trạng thái từng ghế, để chọn chỗ mình thích | P0 | Trạng thái AVAILABLE / HELD / BOOKED; giá theo khu |
| US-02 | Là khách, tôi muốn giữ các ghế đã chọn trong 15 phút, để có thời gian thanh toán | P0 | All-or-nothing; tối đa 8 ghế; đúng thời điểm hết hạn là hết hạn |
| US-03 | Là khách, tôi muốn thanh toán online cho lượt giữ ghế, để nhận vé ngay | P0 | Use case UC-03 (phụ lục B): thất bại, timeout, xác nhận lặp |
| US-04 | Là khách, tôi muốn nhận vé có mã QR qua email, để mang tới cửa | P0 | Mỗi ghế một vé |
| US-05 | Là ban tổ chức, tôi muốn xem số ghế đã bán theo khu, cập nhật trong 1 phút, để kịp quyết định quảng cáo | P0 | |
| US-06 | Là nhân viên soát vé, tôi muốn quét QR để biết vé hợp lệ, để cho khách vào nhanh | P0 | Một vé chỉ vào được một lần |
| US-07 | Là thành viên fan club, tôi muốn dùng mã giảm giá cá nhân, để được ưu đãi | P1 | Không cộng dồn mua sớm; lấy mức lợi hơn (bảng ví dụ, phụ lục C) |
| US-08 | Là khách, tôi muốn hủy vé trước giờ diễn ít nhất 48 giờ, để được hoàn tiền | P1 | Chờ Q3 |

## 7. Yêu cầu phi chức năng
| ID | Yêu cầu | Kiểm chứng |
|---|---|---|
| NFR-01 | API giữ ghế: p95 ≤ 300 ms, p99 ≤ 800 ms khi tải 1.000 request/giây trong 10 phút | Load test trên staging (M8) |
| NFR-02 | Không bao giờ có một ghế thuộc hai booking hợp lệ | Test 100 người cùng giữ 1 ghế × 100 lần (M4); truy vấn kiểm tra hằng ngày |
| NFR-03 | Chịu đỉnh 3.000 request/giây trong 5 phút đầu mở bán, tỉ lệ lỗi 5xx < 0,1% | Load test (M8) |
| NFR-04 | API đặt vé sẵn sàng 99,9% mỗi tháng | Health check mỗi phút, SLO (M6) |
| NFR-05 | Không lưu số thẻ thanh toán; dữ liệu cá nhân chỉ gồm họ tên, email, số điện thoại | Review thiết kế, kiểm tra schema |
| NFR-06 | Kết quả quét vé ≤ 1 giây (p95) khi có mạng | Thử tại địa điểm |
| NFR-07 | Domain logic coverage ≥ 70%; quyết định kiến trúc lớn có ADR | Báo cáo JaCoCo trên CI |

Chuỗi suy luận con số tải: phụ lục D (50.000 người × 6 request / 300 giây).

## 8. Ràng buộc và phụ thuộc
- Backend Java, tái dùng domain của M0 (TicketHub CLI).
- Phụ thuộc cổng thanh toán có môi trường sandbox và webhook.
- Phụ thuộc chủ địa điểm cung cấp sơ đồ ghế chính thức.

## 9. Giả định
- A1. Người truy cập lúc mở bán ≈ 10 lần sức chứa. (Kiểm chứng: số liệu đợt trước.)
- A2. Đa số khách mua trên điện thoại.
- A3. Mỗi khách giữ tối đa 8 ghế một lần là đủ cho nhóm bạn.

## 10. Câu hỏi mở
| # | Câu hỏi | Người trả lời | Hạn | Trạng thái |
|---|---|---|---|---|
| Q1 | Ngày mở bán chính thức? | Chị Mai | <ngày> | Mở |
| Q2 | Giữ ghế 10 hay 15 phút? | Chị Mai | — | **Đã chốt 15 phút** (v0.3) |
| Q3 | Hủy vé hoàn bao nhiêu phần trăm? Có phí không? | Chị Mai + kế toán | <ngày> | Mở |
| Q4 | Có cần chống bot ngay bản 1 không? | Bạn (đề xuất), chị Mai (quyết) | <ngày> | Mở |

## 11. Rủi ro
| Rủi ro | Khả năng | Ảnh hưởng | Cách giảm |
|---|---|---|---|
| Bán trùng ghế dưới tải | Trung bình | Rất cao | Thiết kế khóa từ M2; test M4 (NFR-02) |
| Cổng thanh toán báo kết quả trễ hoặc trùng | Cao | Cao | Xử lý webhook idempotent; truy vấn trạng thái giao dịch |
| Bot gom vé | Trung bình | Cao | Giới hạn 8 ghế (A3); rate limit (M7) |

## 12. Kế hoạch phát hành
- M2: thiết kế (C4, ERD, ADR) dựa trên PRD này.
- M3: API cho US-01 → US-04; M4: kiểm thử, gồm NFR-02.
- M5: staging. US-05 → US-08 theo thứ tự ưu tiên ở các mốc sau.

## 13. Lịch sử thay đổi
| Phiên bản | Thay đổi | Lý do |
|---|---|---|
| 0.1 | Bản nháp đầu | Sau buổi phỏng vấn ban tổ chức |
| 0.2 | Thêm US-06 (soát vé), NFR-06 | Phát hiện stakeholder bị quên |
| 0.3 | TTL 10 → 15 phút | Q2: khách thanh toán ví điện tử cần thêm thời gian |

## Phụ lục
A. Story map · B. Use case UC-03 · C. Bảng ví dụ giá fan club · D. Ước lượng tải
```

Mấy điều đáng để ý khi đọc bản mẫu:

- **Tóm tắt** có cả vấn đề, giải pháp và cách đo thành công trong 4 câu.
- **Mỗi non-goal có lý do**. "Vé đứng: xét ở bản 2" trả lời trước câu hỏi "sao không làm?".
- **Q2 đã chốt** và lịch sử thay đổi ghi lại vì sao. Đó là lời giải cho tình huống ở mục 1.1.
- PRD **không** nói Redis, PostgreSQL, Spring. Chữ "khóa" chỉ xuất hiện ở cột "Cách giảm" của rủi ro, như một hướng để M2 thiết kế.
- NFR có cột **Kiểm chứng**, và cột đó chỉ sang **mốc** sẽ kiểm chứng. PRD vì thế nối thẳng vào roadmap.

---

## 5. SRS: khi cần chính xác tới từng câu

### 5.1. Khi nào cần SRS thật sự?

SRS là tài liệu đặc tả **đầy đủ, chính xác**, mỗi yêu cầu một câu, đánh số. Chuẩn cũ hay được nhắc là IEEE 830 (1998); chuẩn hiện hành thay thế nó là **ISO/IEC/IEEE 29148**. Bạn sẽ gặp SRS ở:

- Dự án **outsource, hợp đồng giá cố định**: SRS là phụ lục hợp đồng, định nghĩa "làm xong" nghĩa là gì.
- Ngành **có kiểm định**: y tế, hàng không, ô tô. Phải chứng minh từng yêu cầu đã được test (V-Model, [G2.01](01-sdlc.md)).
- Hệ thống **tích hợp** với bên thứ ba: hai bên cần cùng một đặc tả.

Với TicketHub, bạn **không** viết SRS riêng. Nhưng bạn **mượn cách viết câu** của SRS cho những quy tắc cần chính xác tuyệt đối, ví dụ luật giữ ghế và hoàn tiền.

### 5.2. Một câu yêu cầu tốt có những tính chất gì?

ISO/IEC/IEEE 29148 liệt kê các tính chất của một yêu cầu tốt. Các tính chất quan trọng nhất, kèm câu hỏi để tự kiểm tra:

| Tính chất | Câu hỏi tự kiểm tra | Vi phạm |
|---|---|---|
| **Cần thiết** | Bỏ câu này đi thì có ai thiệt không? | "Hệ thống phải hỗ trợ giao diện tối" khi không ai yêu cầu |
| **Rõ nghĩa** (một cách hiểu duy nhất) | Hai người đọc có hiểu giống nhau không? | "Giữ ghế trong thời gian hợp lý" |
| **Đơn nhất** (một yêu cầu một câu) | Có chữ "và" nối hai hành vi không? | "Hệ thống phải giữ ghế và gửi email" |
| **Khả thi** | Làm được với ràng buộc hiện có không? | "Độ trễ 0 ms" |
| **Kiểm chứng được** | Viết được test cho nó không? | "Giao diện phải thân thiện" |
| **Đầy đủ** | Có thiếu điều kiện, đơn vị, trường hợp lỗi không? | "Giữ ghế 15" (15 gì?) |
| **Nhất quán** | Có mâu thuẫn với câu khác không? | Câu này 10 phút, câu kia 15 phút |

### 5.3. Từ khóa mức độ: phải, nên, có thể

SRS và nhiều đặc tả kỹ thuật dùng từ khóa cố định để chỉ mức bắt buộc, giống MUST / SHOULD / MAY trong RFC 2119 của IETF:

| Từ khóa | Nghĩa | Ví dụ |
|---|---|---|
| **phải** | Bắt buộc; không đạt thì không nghiệm thu | Hệ thống **phải** trả ghế về AVAILABLE khi hold hết hạn |
| **nên** | Khuyến nghị mạnh; bỏ qua phải có lý do | Hệ thống **nên** gửi email nhắc khi hold còn 2 phút |
| **có thể** | Tùy chọn | Khách **có thể** chọn nhận vé qua SMS |

Quy ước này phải được **ghi ở đầu tài liệu**, và dùng nhất quán. Viết "nên" khi ý mình là "phải" là cách nhanh nhất để một yêu cầu bị bỏ qua.

### 5.4. Mẫu câu EARS

**EARS** (Easy Approach to Requirements Syntax) do Alistair Mavin và đồng nghiệp ở Rolls-Royce đề xuất (2009). Ý tưởng: mọi yêu cầu chức năng có thể viết theo vài mẫu câu cố định. Mẫu câu buộc bạn trả lời "khi nào?" và "trong trạng thái nào?", hai chỗ hay bị bỏ trống nhất.

| Mẫu | Cấu trúc | TicketHub |
|---|---|---|
| **Luôn đúng** (ubiquitous) | Hệ thống phải `<phản hồi>` | Hệ thống phải lưu mọi số tiền bằng kiểu số thập phân chính xác, kèm đơn vị tiền tệ. |
| **Theo sự kiện** (event-driven) | **Khi** `<sự kiện>`, hệ thống phải `<phản hồi>` | **Khi** một hold hết hạn, hệ thống phải trả mọi ghế của hold đó về AVAILABLE. |
| **Theo trạng thái** (state-driven) | **Trong khi** `<trạng thái>`, hệ thống phải `<phản hồi>` | **Trong khi** sự kiện đang mở bán, hệ thống phải từ chối mọi thay đổi sơ đồ ghế. |
| **Hành vi không mong muốn** (unwanted behaviour) | **Nếu** `<điều kiện>`, **thì** hệ thống phải `<phản hồi>` | **Nếu** cổng thanh toán không phản hồi trong 30 giây, **thì** hệ thống phải truy vấn trạng thái giao dịch trước khi cho khách thử lại. |
| **Tính năng tùy chọn** (optional feature) | **Ở nơi** `<tính năng được bật>`, hệ thống phải `<phản hồi>` | **Ở nơi** sự kiện bật bán cho fan club, hệ thống phải chỉ chấp nhận mỗi mã fan club một lần. |
| **Kết hợp** (complex) | Ghép các mẫu trên | **Trong khi** sự kiện đang mở bán, **khi** khách gửi yêu cầu giữ ghế, **nếu** có ghế không AVAILABLE, **thì** hệ thống phải từ chối toàn bộ yêu cầu và giữ nguyên mọi ghế. |

So sánh EARS với Given–When–Then ([G2.03](03-yeu-cau.md)): EARS là **quy tắc chung** ("khi hold hết hạn thì..."), Given–When–Then là **ví dụ cụ thể** minh họa quy tắc đó ("hold H1 hết hạn lúc 20:10:00 thì A1 về AVAILABLE"). Một quy tắc EARS thường cần vài ví dụ Given–When–Then để kiểm chứng, nhất là ở biên.

> ✅ **Tự kiểm tra 5:** viết lại theo EARS và chỉ ra tính chất nào bị vi phạm: *"Khi khách thanh toán thì tạo booking và gửi email nhanh."*
> <details><summary>Đáp án</summary>Vi phạm "đơn nhất" (hai hành vi) và "rõ nghĩa" ("nhanh"). Viết lại thành hai câu: "Khi cổng thanh toán báo giao dịch thành công cho một hold còn hạn, hệ thống phải tạo đúng một booking cho các ghế của hold đó." và "Khi một booking được tạo, hệ thống phải gửi email xác nhận kèm vé trong vòng 2 phút."</details>

---

## 6. Bên trong: ma trận truy vết

### 6.1. Truy vết là gì, để làm gì?

**Truy vết** (traceability) là khả năng đi **hai chiều** giữa yêu cầu và những gì hiện thực nó:

```
   Yêu cầu  ◄──►  Story / issue  ◄──►  PR / commit  ◄──►  Test  ◄──►  Code
   US-02           #<số> SEAT-03        feat(seat):...      HoldTest     Event.hold
```

Nó trả lời hai câu hỏi mà bạn sẽ gặp mãi:

- **Đi xuôi:** "Yêu cầu US-02 đã được test chưa? Test nào?" (trước khi phát hành)
- **Đi ngược:** "Test này, đoạn code này tồn tại vì yêu cầu nào? Xóa đi có sao không?" (khi refactor)

### 6.2. TicketHub đã có sẵn một chuỗi truy vết

Bạn chưa viết PRD, nhưng quy trình M0 đã tạo ra chuỗi truy vết từ story tới code:

| Mắt xích | Ở đâu | Nối với mắt xích kế tiếp bằng |
|---|---|---|
| Story SEAT-03 | Backlog M0 | Story ID trong tiêu đề issue (form Story bắt buộc nhập) |
| Issue | GitHub | Tên nhánh `feat/SEAT-03-hold-seat-ttl` (ADR-0001) |
| PR | GitHub | `Closes #<issue>` trong thân PR (PR template) |
| Commit trên `main` | Git | Squash merge: một story = một commit, có số PR |
| Test | `src/test/...` | Tên test mô tả acceptance criteria |

Ở M1, bạn chỉ cần thêm **mắt xích đầu tiên**: mỗi story trong backlog M3 ghi rõ nó hiện thực yêu cầu nào trong PRD (ví dụ "Hiện thực: US-02, NFR-02").

### 6.3. Ma trận truy vết dạng bảng

| Yêu cầu | Story | Test (tên hoặc kịch bản) | Trạng thái |
|---|---|---|---|
| US-02 giữ ghế, all-or-nothing | SEAT-03 (M0), story M3 tương ứng | `holdIsAllOrNothing_whenOneSeatIsAlreadyHeld` | ✅ có test |
| US-02 đúng thời điểm hết hạn là hết hạn | SEAT-03 | `expireHolds` tại `t0 + 10m` (G0.09, test biên) | ✅ |
| US-03 xác nhận lặp không tạo booking thứ hai | SEAT-04 | `confirmTwice_returnsSameBooking` | ✅ |
| NFR-02 không bán trùng | CONC-01, CONC-02 | 100 thread × 100 lần, đúng 1 người giữ được | ✅ (mức CLI); ⬜ mức API (M4) |
| NFR-01 p95 ≤ 300 ms | — | — | ⬜ chưa có (load test M8) |

Dòng cuối mới là dòng có giá trị nhất: ma trận cho thấy **khoảng trống**. Một yêu cầu không có test là một lời hứa chưa ai kiểm chứng.

### 6.4. Tự động tìm yêu cầu chưa có test

Khi ID yêu cầu được nhắc trong test (trong `@DisplayName`, trong comment, hoặc trong tên file kịch bản), một vòng lặp shell nhỏ tìm được khoảng trống. Chạy bằng Git Bash trên Windows hoặc bất kỳ shell POSIX nào:

```bash
# Liệt kê mọi ID US-xx, NFR-xx trong PRD, báo những ID chưa xuất hiện trong thư mục test
grep -oE '(US|NFR)-[0-9]+' docs/prd.md | sort -u | while read -r id; do
  grep -rqw -- "$id" src/test || echo "$id: chưa có test nào nhắc tới"
done
```

Giải thích từng phần:
- `grep -oE '(US|NFR)-[0-9]+'`: chỉ in phần khớp (`-o`), dùng biểu thức chính quy mở rộng (`-E`).
- `sort -u`: sắp xếp và bỏ trùng, vì một ID có thể xuất hiện nhiều lần trong PRD.
- `grep -rqw`: tìm đệ quy (`-r`), im lặng chỉ trả mã thoát (`-q`), khớp **nguyên từ** (`-w`) để `US-1` không khớp nhầm với `US-10`.
- `|| echo`: chỉ in khi không tìm thấy.

Đã chạy thử trên một bộ file mẫu: PRD có US-01, US-02, US-03, NFR-01, NFR-02; thư mục test nhắc tới US-01, US-02, NFR-02. Kết quả in ra đúng hai dòng: `NFR-01: chưa có test nào nhắc tới` và `US-03: chưa có test nào nhắc tới`.

> 💬 **Nói thật:** công cụ này chỉ kiểm tra "có nhắc tới", không kiểm tra test có **đúng** không. Nó bắt được lỗi quên, không bắt được lỗi hiểu sai. Ở M0 với 28 story, ma trận bảng tay là đủ; vòng lặp này đáng dùng khi PRD có vài chục yêu cầu.

---

## 7. PRD là tài liệu sống

### 7.1. Vòng đời

```
 Nháp ──► Đang review ──► Đã duyệt ──► (sửa qua PR khi học thêm) ──► Thay thế bởi PRD bản 2
   │           │               │
 1 người   PR mở, stakeholder   Là nguồn sự thật
 viết      góp ý trong PR       cho backlog
```

Ghi trạng thái ở đầu tài liệu (mục 0 của PRD mẫu). Người đọc thấy "Nháp" thì biết không nên code theo nó.

### 7.2. Sửa PRD như sửa code

TicketHub đã có sẵn quy trình cho mọi thay đổi trong repo: nhánh ngắn, PR, review, squash merge. Dùng **đúng quy trình đó** cho PRD:

| Việc | Cách làm |
|---|---|
| Tạo PRD | Nhánh `docs/<STORY-ID>-prd`, PR có mô tả "vì sao", người duyệt đọc diff |
| Đổi một yêu cầu | PR nhỏ, sửa **một** chỗ, thêm một dòng vào "Lịch sử thay đổi", tăng phiên bản |
| Trả lời câu hỏi mở | Cập nhật bảng câu hỏi mở + sửa yêu cầu liên quan trong cùng PR |
| Xem ai đổi gì, khi nào | `git log -p docs/prd.md`, hoặc `git blame docs/prd.md` cho từng dòng |

Lợi ích lớn nhất so với file Word: **diff**. Người duyệt chỉ đọc phần thay đổi, không phải đọc lại 15 trang.

### 7.3. Thay đổi yêu cầu giữa chừng

Trong Waterfall, đổi yêu cầu là một **change request** chính thức. Trong cách làm của TicketHub, đổi yêu cầu là việc bình thường, nhưng có kỷ luật:

1. Sửa PRD qua PR, ghi lý do.
2. Tìm theo ID trong backlog và test (`grep -rn "US-02"`) để biết những gì bị ảnh hưởng.
3. Story đã xong mà yêu cầu đổi thì tạo **story mới**, không mở lại story cũ. Lịch sử vẫn đúng: story cũ làm đúng yêu cầu **lúc đó**.

---

## 8. Viết cho người đọc

| Nguyên tắc | Vì sao | Ví dụ |
|---|---|---|
| Tóm tắt ở đầu | Người bận đọc 30 giây rồi quyết định có đọc tiếp | Mục 0 của PRD mẫu |
| Bảng thay vì đoạn văn cho dữ liệu có cấu trúc | Dễ quét, dễ so | Bảng yêu cầu, bảng câu hỏi mở |
| Mỗi yêu cầu một dòng, có ID | Tham chiếu được từ issue, test, PR | US-02, NFR-02 |
| Không từ mơ hồ | Xem bảng mùi ở [G2.03](03-yeu-cau.md) | "nhanh" → "p95 ≤ 300 ms" |
| Không mô tả giải pháp | Giữ lựa chọn mở cho thiết kế | Không viết "dùng Redis" |
| Dùng đúng thuật ngữ trong [glossary](../../glossary.md) | Một khái niệm, một từ | "hold", không lẫn "reserve"; "booking", không lẫn "order" |
| Dài vừa đủ | Đọc được trong 15 phút | Chi tiết đưa vào phụ lục |

---

## 9. Luyện tập

### Bài 1: mở đầu PRD cho tính năng soát vé

Viết mục 0 (tóm tắt), 2 (mục tiêu và chỉ số, có **ít nhất một chỉ số rào chắn**), 3 (ngoài phạm vi, có lý do) cho tính năng *"Soát vé bằng QR tại cửa"*. Mỗi mục 3–6 dòng.

<details>
<summary>Đáp án mẫu</summary>

**Tóm tắt.** Nhân viên soát vé đang dò tên trong danh sách in giấy, mỗi khách mất khoảng 30 giây, hàng chờ ở cửa kéo dài. Tính năng cho nhân viên quét QR trên vé bằng điện thoại và biết ngay vé hợp lệ hay không. Thành công = thời gian soát mỗi khách ≤ 5 giây và không vé nào vào được hai lần.

**Mục tiêu và chỉ số.**

| Loại | Chỉ số | Mục tiêu |
|---|---|---|
| Mục tiêu | Thời gian soát mỗi khách (trung vị) | ≤ 5 giây |
| Mục tiêu | Thời gian chờ ở cửa lúc đông nhất | ≤ 10 phút |
| Rào chắn | Số vé vào được hai lần | 0 |
| Rào chắn | Số khách có vé hợp lệ bị từ chối nhầm | 0 |

**Ngoài phạm vi.** Soát bằng nhận diện khuôn mặt (rủi ro riêng tư, chi phí cao). Ứng dụng soát vé trên máy chuyên dụng (điện thoại của nhân viên là đủ). Bán vé tại cửa (luồng khác, xét sau).

Tiêu chí đạt: có rào chắn "không vào hai lần" hoặc "không từ chối nhầm"; mỗi non-goal có lý do.

</details>

### Bài 2: review một PRD

Đọc đoạn PRD dưới đây (của một người khác viết). Tìm **ít nhất 8 vấn đề**, ghi mục nào, vì sao, sửa thế nào.

```markdown
# PRD bán vé

## Mục tiêu
Tăng doanh thu và làm khách hài lòng.

## Yêu cầu
1. Khách chọn ghế, giữ ghế 10 phút, thanh toán và nhận email.
2. Hệ thống phải nhanh và ổn định.
3. Dùng Redis Cluster để giữ ghế.
4. Hỗ trợ mã giảm giá, vé nhóm, vé VIP, v.v.
5. Giao diện thân thiện với người dùng.
6. Ghế được giữ trong 15 phút để khách kịp thanh toán.
7. Nếu có thể thì có chức năng hủy vé.
```

<details>
<summary>💡 Gợi ý</summary>

Soi theo ba nguồn: bảng các mục PRD (mục 3: thiếu mục nào?), bảng tính chất câu yêu cầu (mục 5.2), bảng mùi ở G2.03.

</details>

<details>
<summary>Đáp án mẫu</summary>

| # | Chỗ | Vấn đề | Sửa |
|---|---|---|---|
| 1 | Đầu tài liệu | Không có trạng thái, phiên bản, người viết, người duyệt | Thêm bảng đầu trang |
| 2 | Toàn bộ | Thiếu bối cảnh và vấn đề: không biết vì sao làm | Thêm mục bối cảnh có bằng chứng |
| 3 | Mục tiêu | Không đo được ("tăng doanh thu", "hài lòng"); không có rào chắn | Chỉ số cụ thể: tỉ lệ giữ ghế → thanh toán ≥ 60%; rào chắn 0 ghế bán trùng |
| 4 | Yêu cầu 1 | Gộp nhiều hành vi | Tách thành US riêng: chọn ghế, giữ ghế, thanh toán, nhận vé |
| 5 | Yêu cầu 1 và 6 | **Mâu thuẫn**: 10 phút và 15 phút | Chốt một con số, ghi lịch sử thay đổi |
| 6 | Yêu cầu 2 | Mơ hồ, không kiểm chứng được | NFR có số đo, điều kiện tải, cách kiểm chứng |
| 7 | Yêu cầu 3 | Giải pháp trá hình | Chuyển sang design doc/ADR; PRD chỉ giữ nhu cầu |
| 8 | Yêu cầu 4 | "v.v." làm phạm vi vô hạn; gộp ba tính năng | Liệt kê đủ, mỗi cái một yêu cầu có ưu tiên |
| 9 | Yêu cầu 5 | Không kiểm chứng được | Ví dụ: "4/5 người dùng thử mua xong trong 3 phút không cần hỏi" |
| 10 | Yêu cầu 7 | "Nếu có thể" không rõ bắt buộc hay không | Gán ưu tiên P0/P1/P2, hoặc đưa vào non-goals |
| 11 | Toàn bộ | Không có ID cho yêu cầu, không có ưu tiên | Đánh số US-xx, NFR-xx; cột ưu tiên |
| 12 | Toàn bộ | Thiếu non-goals, giả định, câu hỏi mở | Thêm ba mục; ví dụ câu hỏi mở "vé nhóm là gì?" |

Tìm được 8 trở lên là đạt. Hai lỗi đáng tìm nhất: **mâu thuẫn 10/15 phút** (lỗi nhất quán, chính là tình huống mục 1.1) và **mục tiêu không đo được**.

</details>

### Bài 3: viết lại theo EARS

Viết lại mỗi quy tắc sau thành một câu EARS, ghi tên mẫu đã dùng:

1. Hủy booking thì ghế trống lại.
2. Lúc sự kiện đã diễn ra rồi thì không ai đặt vé được nữa.
3. Lỡ email gửi không được thì thử lại.
4. Mọi thông báo lỗi cho khách đều bằng tiếng Việt.
5. Sự kiện nào bật hàng chờ thì khách được vào hàng chờ khi hết vé.

<details>
<summary>Đáp án mẫu</summary>

1. **Theo sự kiện:** Khi một booking bị hủy, hệ thống phải trả mọi ghế của booking đó về AVAILABLE.
2. **Theo trạng thái:** Trong khi sự kiện ở trạng thái đã diễn ra, hệ thống phải từ chối mọi yêu cầu giữ ghế cho sự kiện đó.
3. **Hành vi không mong muốn:** Nếu gửi email xác nhận thất bại, thì hệ thống phải thử gửi lại tối đa 5 lần, khoảng cách giữa các lần tăng dần, bắt đầu từ 1 phút. (Câu gốc thiếu "bao nhiêu lần", "cách nhau bao lâu"; EARS buộc bạn điền.)
4. **Luôn đúng:** Hệ thống phải hiển thị mọi thông báo lỗi cho khách bằng tiếng Việt có dấu.
5. **Tính năng tùy chọn kết hợp sự kiện:** Ở nơi sự kiện bật hàng chờ, khi khách yêu cầu giữ ghế mà sự kiện không còn ghế AVAILABLE, hệ thống phải cho khách vào hàng chờ của sự kiện.

</details>

### Bài 4: ma trận truy vết cho SEAT-03 và SEAT-04

Từ acceptance criteria của SEAT-03 và SEAT-04 trong [backlog M0](../../TicketHub-M0-Backlog.md#5-epic--story-chi-tiết), lập ma trận: mỗi AC một dòng, cột "test sẽ viết" (tên test mô tả hành vi). Đánh dấu AC nào cần **hơn một** test, và vì sao.

<details>
<summary>Đáp án mẫu</summary>

| Story | AC | Test sẽ viết | Hơn một test? |
|---|---|---|---|
| SEAT-03 | All-or-nothing | `hold_succeeds_whenAllSeatsAvailable`, `hold_rejectsAll_whenOneSeatHeld`, `hold_rejectsAll_whenOneSeatBooked` | Có: phải thử cả luồng thành công và từng loại ghế không trống |
| SEAT-03 | Min-heap theo thời điểm hết hạn | `expireHolds_returnsHoldsInExpiryOrder` | Không |
| SEAT-03 | `expireHolds(now)` nhả mọi hold hết hạn | `expireHolds_releasesNothing_justBeforeExpiry`, `expireHolds_releases_exactlyAtExpiry` | Có: biên trước và đúng thời điểm hết hạn |
| SEAT-03 | Inject `Clock` | (không phải test hành vi; kiểm qua việc mọi test trên dùng `Instant` cố định) | — |
| SEAT-03 | Hold hết hạn thì ghế về AVAILABLE | `expiredHold_releasesAllItsSeats` | Không |
| SEAT-04 | Confirm hold hết hạn báo `HoldExpired` | `confirm_throwsHoldExpired_whenHoldExpiredButNotYetSwept` | Có thể: cả trường hợp đã quét và chưa quét |
| SEAT-04 | Confirm hai lần không tạo hai booking | `confirmTwice_returnsSameBooking` | Không |
| SEAT-04 | Hủy booking trả ghế về AVAILABLE | `cancel_releasesAllSeatsOfBooking` | Không |

Nhận xét: AC "Inject `Clock`" là ràng buộc kỹ thuật, không phải hành vi. Đó là dấu hiệu nó thuộc về thiết kế hơn là yêu cầu; trong PRD nó sẽ không xuất hiện.

</details>

---

## 10. Áp dụng vào TicketHub: viết `docs/prd.md` ở M1

### 10.1. Quyết định

| Quyết định | Lý do | Phương án đã cân nhắc |
|---|---|---|
| Đặt ở `docs/prd.md`, đúng cấu trúc repo gợi ý trong [roadmap](../../SWE-Roadmap.md) | Một chỗ, ai cũng đoán ra | `docs/requirements/prd.md`: cũng được, nhưng thêm một tầng thư mục cho một file |
| **Một** tài liệu lai: khung PRD, phần quy tắc quan trọng viết theo EARS | Một người làm, không cần hai tài liệu | PRD và SRS riêng: trùng lặp, dễ lệch nhau |
| Story `US-xx`, NFR `NFR-xx`, câu hỏi `Qx`, giả định `Ax` | Tham chiếu từ issue, test, PR; tìm được bằng `grep` | Không đánh số: không truy vết được |
| Chỉ viết AC chi tiết cho phạm vi bản 1 | AC viết sớm cho bản 2 sẽ lỗi thời | Viết hết: tốn công |
| Tạo và sửa PRD qua PR, ghi "Lịch sử thay đổi" | Diff, lịch sử, lý do (mục 7) | Sửa thẳng trên `main`: bị ruleset chặn, và cũng mất lý do |
| Backlog M3 sinh ra **từ** PRD; mỗi issue ghi "Hiện thực: US-xx" | Nối mắt xích đầu tiên của chuỗi truy vết (mục 6.2) | Viết backlog độc lập với PRD: hai nguồn sự thật |

### 10.2. Checklist trước khi chuyển trạng thái sang "Đã duyệt"

- [ ] Tóm tắt đọc trong 30 giây, có cách đo thành công
- [ ] Mọi mục tiêu có số; có ít nhất một chỉ số rào chắn
- [ ] Mỗi non-goal có lý do
- [ ] Mọi yêu cầu có ID và ưu tiên; không có "và" nối hai hành vi; không có "v.v.", "nhanh", "thân thiện"
- [ ] Mọi NFR có số đo, ngưỡng, điều kiện, cách kiểm chứng; con số tải có chuỗi suy luận
- [ ] Không có tên công nghệ trong phần yêu cầu
- [ ] Không có hai yêu cầu mâu thuẫn (đọc lại riêng các con số: thời gian, giới hạn, phần trăm)
- [ ] Câu hỏi mở nào chặn bản 1 đều đã có câu trả lời, hoặc có giả định được ghi rõ
- [ ] Thuật ngữ khớp glossary
- [ ] Ma trận truy vết sơ bộ: mỗi US/NFR của bản 1 có ít nhất một kịch bản kiểm chứng dự kiến

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| PRD 50 trang | Không ai đọc hết; phần quan trọng bị chìm | Tóm tắt đầu trang, bảng, phụ lục cho chi tiết |
| Viết xong rồi không cập nhật | Yêu cầu thật nằm lại trong chat; tình huống mục 1.1 | Tài liệu sống, sửa qua PR, có lịch sử thay đổi |
| Trộn yêu cầu với thiết kế ("dùng Redis") | Khóa cách làm quá sớm; PRD phải sửa khi đổi công nghệ | PRD: gì và vì sao; design doc, ADR: làm thế nào |
| Không có non-goals | Phạm vi phình, tranh luận lặp lại | Ghi rõ không làm gì, kèm lý do |
| Mục tiêu không đo được | Không biết đã thành công chưa | Chỉ số mục tiêu + rào chắn |
| Câu hỏi mở không có người trả lời và hạn | Tồn tại mãi; người code tự đoán | Bảng câu hỏi mở có người và hạn |
| Hai yêu cầu mâu thuẫn | Người code chọn đại một bên | Đọc lại riêng các con số; một yêu cầu, một chỗ |
| Dùng "nên" khi ý là "phải" | Yêu cầu bắt buộc bị bỏ qua | Quy ước từ khóa ở đầu tài liệu |
| Yêu cầu không có ID | Không truy vết được tới test | US-xx, NFR-xx |

---

## 12. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> PRD và SRS khác nhau thế nào?</summary>

PRD nhìn từ góc độ sản phẩm: vấn đề gì, cho ai, vì sao, thành công đo thế nào, phạm vi và những gì không làm. SRS nhìn từ góc độ hệ thống: đặc tả chính xác từng yêu cầu, đánh số, dùng từ khóa "phải/nên", thường dùng trong hợp đồng hoặc ngành cần kiểm định. Nhiều team sản phẩm chỉ viết PRD, và dùng cách viết câu của SRS cho những quy tắc cần chính xác.

</details>

<details>
<summary><b>Q2.</b> Phần nào của PRD bạn cho là quan trọng nhất?</summary>

Hai phần hay bị bỏ: chỉ số thành công (có cả chỉ số rào chắn để không đạt mục tiêu bằng cách làm hỏng thứ khác) và non-goals (chặn phạm vi phình). Thêm câu hỏi mở có người trả lời và hạn, để không ai phải tự đoán.

</details>

<details>
<summary><b>Q3.</b> PRD có nên ghi công nghệ sẽ dùng không?</summary>

Không, trừ khi đó là **ràng buộc** thật (ví dụ hợp đồng bắt buộc dùng một nền tảng). PRD mô tả nhu cầu; cách làm để design doc và ADR. Dấu hiệu một câu là yêu cầu đúng nghĩa: đổi công nghệ thì câu đó không phải sửa.

</details>

<details>
<summary><b>Q4.</b> Truy vết yêu cầu là gì, có cần trong team Agile không?</summary>

Là khả năng đi hai chiều giữa yêu cầu, story, test và code. Đi xuôi để biết yêu cầu đã được kiểm chứng chưa; đi ngược để biết đoạn code hay test tồn tại vì đâu. Team Agile vẫn cần, nhưng làm nhẹ: ID yêu cầu trong issue, story ID trong tên nhánh, `Closes #issue` trong PR, tên test mô tả hành vi. Ngành có kiểm định thì cần ma trận đầy đủ.

</details>

<details>
<summary><b>Q5.</b> Yêu cầu đổi giữa chừng thì bạn xử lý thế nào?</summary>

Sửa PRD qua PR, ghi lý do vào lịch sử thay đổi. Tìm theo ID những story và test bị ảnh hưởng. Story đã xong thì tạo story mới thay vì mở lại, để lịch sử đúng. Báo cho người liên quan nếu thay đổi ảnh hưởng tới kế hoạch sprint, và để Product Owner xếp lại ưu tiên.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt

- Cần **một nguồn sự thật** cho "làm gì, vì sao": ngắn, sống, đúng phạm vi.
- PRD: vấn đề, mục tiêu đo được (cả rào chắn), non-goals, người dùng, yêu cầu đánh số, giả định, câu hỏi mở, lịch sử thay đổi.
- SRS: chính xác từng câu; tính chất yêu cầu tốt (cần thiết, rõ nghĩa, đơn nhất, khả thi, kiểm chứng được, đầy đủ, nhất quán); từ khóa phải/nên/có thể.
- EARS: luôn đúng, theo sự kiện (Khi), theo trạng thái (Trong khi), không mong muốn (Nếu... thì), tùy chọn (Ở nơi).
- Truy vết: yêu cầu ↔ story ↔ PR ↔ test ↔ code; ma trận cho thấy khoảng trống.
- PRD sống trong repo, sửa qua PR như code.

### 13.2. Flashcard

| Hỏi | Đáp |
|---|---|
| PRD trả lời câu hỏi gì? | Vấn đề gì, cho ai, vì sao, làm gì và không làm gì, đo thành công thế nào |
| Chỉ số rào chắn là gì? | Chỉ số không được xấu đi khi theo đuổi mục tiêu |
| Chuẩn hiện hành thay IEEE 830? | ISO/IEC/IEEE 29148 |
| Mẫu EARS cho lỗi bắt đầu bằng gì? | Nếu ... thì hệ thống phải ... |
| "Dùng Redis" nên nằm ở tài liệu nào? | Design doc hoặc ADR |
| Ma trận truy vết có giá trị nhất ở đâu? | Ở các dòng trống: yêu cầu chưa có test |
| Vì sao `grep -w` khi tìm `US-1`? | Để không khớp nhầm `US-10` |
| Story xong rồi mà yêu cầu đổi? | Tạo story mới, không mở lại story cũ |

### 13.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn: **"Vì sao một tài liệu yêu cầu 5 trang, sửa qua PR, lại tốt hơn một tài liệu 60 trang đã ký duyệt?"** Dùng tình huống "10 phút hay 15 phút" ở mục 1.1. Nếu bạn nói được cả ba ý "ngắn, sống, đúng phạm vi", là bạn đã hiểu bài.

## Đọc thêm

- Karl Wiegers & Joy Beatty, *Software Requirements* (3rd ed.): mẫu tài liệu yêu cầu, cách viết câu yêu cầu tốt.
- ISO/IEC/IEEE 29148: đọc mục lục và phần tính chất của yêu cầu tốt để biết một SRS đầy đủ có gì.
- Alistair Mavin và cộng sự, *Easy Approach to Requirements Syntax (EARS)*, hội nghị IEEE Requirements Engineering 2009.
- Colin Bryar & Bill Carr, *Working Backwards*: cách Amazon viết PR/FAQ.
- Ryan Singer, *Shape Up* (Basecamp, đọc miễn phí tại basecamp.com/shapeup): cách viết "pitch" có giới hạn thời gian.
- RFC 2119: định nghĩa MUST, SHOULD, MAY.
