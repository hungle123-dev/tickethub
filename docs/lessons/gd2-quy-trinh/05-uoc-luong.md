# G2.05 — Ước lượng: story point, planning poker, chia nhỏ việc

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (trước khi lập kế hoạch Sprint 3) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–2 giờ · Lập kế hoạch Sprint 3: 1 buổi |
| **Cần biết trước** | [G2.02 Scrum và Kanban](02-scrum-kanban.md) (velocity, sprint planning, burndown) · [G2.03 Yêu cầu](03-yeu-cau.md) (INVEST, lát cắt dọc) |
| **Dùng cho** | Planning Sprint 3, Sprint 4 · **DOC-04** ghi velocity để ước lượng M1 · ước lượng backlog TicketHub web ở M1 |
| **Roadmap** | GĐ2 — Ước lượng: story point, planning poker; chia nhỏ task; quản lý công việc với Jira / GitHub Projects / Linear |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** vì sao ước lượng tương đối đáng tin hơn ước lượng bằng giờ, và story point gộp ba thứ gì.
2. **Ước lượng** một story mới bằng cách so với các story tham chiếu có thật trong backlog M0.
3. **Chạy** planning poker (có người cùng chơi hoặc một mình), và **xử lý** khi các lá bài chênh nhau lớn.
4. **Tính** velocity, năng lực sprint, và **kiểm tra** kế hoạch phần còn lại của M0 có khả thi không; nếu không, **đề xuất** cắt phạm vi theo ưu tiên.
5. **Tách** story lớn theo lát cắt dọc (SPIDR), ví dụ SEAT-09 đang ghi 6 SP.
6. **Trả lời** câu "bao giờ xong?" bằng **khoảng và xác suất**, dùng mô phỏng Monte Carlo trên velocity thật.
7. **Nhận ra** các thiên kiến làm ước lượng lệch (hiệu ứng mỏ neo, ảo tưởng kế hoạch) và cách giảm chúng.

## Bản đồ bài học

```
 1. Bài toán: "M0 bao giờ xong?" ──► 2. Ước lượng để làm gì ──► 3. Tương đối thắng tuyệt đối
                                                                       │
 6. Velocity và kế hoạch ◄── 5. Planning poker ◄── 4. Story point, story tham chiếu
        │
        ▼
 7. Chia nhỏ việc ──► 8. Bên trong: vì sao ước lượng lệch, Monte Carlo ──► 9. Trả lời "bao giờ xong"
                                                                               │
                 12–14. Sai lầm, phỏng vấn, ôn tập ◄── 11. Áp dụng: Sprint 3 ◄── 10. Luyện tập
```

---

## 1. Bài toán: "M0 bao giờ xong?"

### 1.1. Tình huống

Hết Sprint 2. Một người bạn đang theo dõi tiến độ học của bạn (hoặc chính bạn, khi viết kế hoạch M1) hỏi: **"M0 bao giờ xong?"**

[Kế hoạch sprint](../../TicketHub-M0-Backlog.md#6-kế-hoạch-sprint) ghi 4 sprint, 8 tuần. Câu trả lời dễ nhất là "đúng 8 tuần, như kế hoạch". Thử kiểm tra bằng số, dùng kịch bản Sprint 2 ở [G2.02](02-scrum-kanban.md) (velocity S1 = 16, S2 = 16; SEAT-04 chưa xong, phần còn lại ước lượng lại là 2 SP):

| Nhóm | Story còn lại | SP |
|---|---|---|
| P0 | SEAT-04 (phần còn lại), SEAT-05, CONC-01, CONC-02, DOC-01, DOC-04 | 2 + 5 + 3 + 5 + 2 + 2 = **19** |
| P1 | SEAT-06, SEAT-07, INF-07, DOM-04, CONC-03, DOC-02, DOC-03, INF-06 | 3 + 3 + 3 + 3 + 2 + 1 + 2 + 1 = **18** |
| P2 | SEAT-08, SEAT-09 | 3 + 6 = **9** |

P0 + P1 = **37 SP**, còn **2 sprint**, velocity **16**. Hai sprint làm được khoảng 32 SP. **Thiếu 5 SP**, chưa tính P2.

"Đúng 8 tuần như kế hoạch" là câu trả lời sai. Nhưng "không bao giờ xong" cũng sai. Bài này dạy bạn đi từ những con số trên tới một câu trả lời **trung thực và hữu ích**.

### 1.2. Cách ngây thơ: ước lượng bằng giờ

Thử ước lượng từng story bằng giờ: "SEAT-05 sliding window, thuật toán O(rows × cols), chắc 4 giờ". Thực tế:

- Hàm tính điểm "gần trung tâm" mất một buổi để nghĩ cho đúng.
- Test biên (N = 1, N = số cột, hàng kín, ghế rải rác) mất thêm một buổi.
- Lệnh CLI, thông báo khi không có kết quả, ghi Big-O vào PR, sửa Checkstyle.

Hết 3 buổi, khoảng 8 giờ. Gấp đôi ước lượng. Và đó không phải do bạn kém: **con người ước lượng thời gian tuyệt đối rất tệ**, nhất là với việc chưa làm bao giờ. Mục 3 và mục 8 giải thích vì sao.

### 1.3. Ý tưởng then chốt

- Ước lượng **độ lớn tương đối** (story này to gấp đôi story kia) đáng tin hơn ước lượng giờ.
- **Đo** tốc độ thật (velocity) thay vì đoán tốc độ.
- Trả lời bằng **khoảng và độ tin cậy**, kèm giả định, và cập nhật sớm khi dữ liệu đổi.

---

## 2. Ước lượng để làm gì?

### 2.1. Ba mục đích

1. **Lập kế hoạch:** chọn đủ việc cho một sprint, không quá ít, không quá nhiều.
2. **Phát hiện sớm** story quá lớn hoặc quá mơ hồ. Một story nhận ước lượng 13 hay "?" là tín hiệu cần tách hoặc tìm hiểu thêm.
3. **Trò chuyện về rủi ro:** khi hai người ước lượng chênh nhau 3 lần, một trong hai biết điều người kia không biết.

### 2.2. Ước lượng, mục tiêu, cam kết: ba thứ khác nhau

Steve McConnell (*Software Estimation*) tách ba khái niệm hay bị trộn:

| | Là gì | Ví dụ |
|---|---|---|
| **Ước lượng** (estimate) | Dự đoán dựa trên dữ liệu | "Với velocity 16, phần còn lại cần khoảng 2,3 sprint" |
| **Mục tiêu** (target) | Điều mong muốn | "M0 xong trong 8 tuần" |
| **Cam kết** (commitment) | Lời hứa giao một thứ vào một ngày | "Tôi cam kết xong toàn bộ P0 vào cuối Sprint 4" |

Khi ai đó hỏi "bao giờ xong?", họ thường muốn một **cam kết**. Việc của bạn là đưa ra **ước lượng** trung thực, so với **mục tiêu**, rồi cùng chọn một **cam kết** khả thi (thường bằng cách điều chỉnh phạm vi). Đừng để ước lượng bị "sửa" cho khớp mục tiêu.

---

## 3. Vì sao ước lượng tương đối thắng ước lượng tuyệt đối?

### 3.1. Trực giác: hai tòa nhà

Đứng dưới một tòa nhà, đoán nó cao **bao nhiêu mét**: câu trả lời của mười người sẽ dao động rất rộng. Nhưng chỉ hai tòa nhà đứng cạnh nhau và hỏi "**tòa nào cao hơn, cao gấp mấy lần?**": gần như ai cũng trả lời giống nhau.

Tương tự với dưa hấu ở chợ: đoán quả này nặng bao nhiêu ký thì hay sai; nhấc hai quả lên và nói quả nào nặng hơn thì hiếm khi sai.

### 3.2. Áp vào phần mềm

| Câu hỏi | Phụ thuộc vào | Độ tin cậy |
|---|---|---|
| "SEAT-05 mất bao nhiêu giờ?" | Bạn quen sliding window chưa, hôm đó có bị gián đoạn không, Checkstyle có bắt lỗi lạ không... | Thấp |
| "SEAT-05 lớn hơn SEAT-02 khoảng mấy lần?" | Chỉ cần so hai việc với nhau | Cao hơn nhiều |

Ước lượng tương đối còn một lợi thế: **những thứ làm chậm bạn đều đặn** (họp, chờ CI, sửa format, ngày mệt) ảnh hưởng tới mọi story gần như như nhau, nên chúng **tự triệt tiêu** khi so sánh, và được đo gộp vào velocity.

---

## 4. Story point

### 4.1. Định nghĩa

**Story point** (SP) là đơn vị **tương đối** đo "độ lớn" của một story, gộp ba yếu tố:

- **Khối lượng:** bao nhiêu thứ phải làm (số class, số lệnh, số test).
- **Độ phức tạp:** khó tới đâu (thuật toán, concurrency, nhiều nhánh).
- **Độ không chắc chắn:** biết rõ tới đâu (đã làm việc tương tự chưa, yêu cầu có còn mơ hồ không).

Story point **không có đơn vị thời gian**. 5 SP không có nghĩa là 5 giờ hay 5 ngày. Nó có nghĩa là "lớn hơn story 3 SP, nhỏ hơn story 8 SP".

### 4.2. Vì sao dùng dãy 1, 2, 3, 5, 8, 13?

Dãy gần Fibonacci có khoảng cách **tăng dần**. Lý do: việc càng lớn, ta càng không phân biệt được chênh lệch nhỏ. Bạn phân biệt được story 1 SP với story 2 SP; nhưng tranh luận story đó 11 hay 12 SP là vô nghĩa, vì độ sai của ước lượng ở mức đó còn lớn hơn 1. (Hiện tượng "khác biệt nhận thấy được tỉ lệ với độ lớn" trong tâm lý học gọi là định luật Weber.)

Backlog TicketHub dùng thang **1, 2, 3, 5, 8** (form Story chỉ cho chọn các số này). Một story vượt 8 thì phải tách.

> 💬 **Nói thật:** SEAT-09 trong backlog ghi **6 SP**, không thuộc dãy. Có thể đó là hai phần (BFS và Dijkstra) mỗi phần 3 SP được cộng lại. Đúng quy ước thì nên **tách thành hai story** hoặc ước lượng lại thành 5 hoặc 8. Mục 7 làm việc này.

### 4.3. Story tham chiếu: thước đo của riêng bạn

Story point chỉ có nghĩa khi có **mốc so sánh chung**. Lấy vài story **đã xong** trong backlog M0 làm tham chiếu:

| SP | Story tham chiếu | Vì sao lớn chừng đó |
|---|---|---|
| 1 | INF-01 khởi tạo repo; DOC-02 CONTRIBUTING | Ít việc, rõ ràng, không rủi ro |
| 2 | SEAT-02 hiển thị sơ đồ ghế | Một lệnh, định dạng rõ, logic đơn giản |
| 3 | SEAT-01 tạo sự kiện và sơ đồ ghế; DOM-03 máy trạng thái | Vài class, validate, test ma trận chuyển trạng thái |
| 5 | SEAT-03 giữ ghế có TTL; CONC-02 khóa thô + khóa mịn + đo | Thuật toán (heap), thời gian (`Clock`), all-or-nothing; hoặc concurrency + đo thông lượng |
| 8 | (chưa có trong M0) | Nhiều phần mới, nhiều ẩn số; nên tách |

Khi gặp story mới, **tam giác hóa**: so nó với một story nhỏ hơn và một story lớn hơn. "Story này lớn hơn SEAT-01 (3), nhỏ hơn SEAT-03 (5) hoặc tương đương? Nó có thuật toán mới không? Có chuyện thời gian, concurrency không?" Hai phép so sánh cho kết quả vững hơn một.

### 4.4. Còn câu "1 SP ≈ 1 buổi học 2–3 giờ" trong backlog?

Backlog có ghi quy đổi này, kèm chữ "**chỉ để tham khảo khi làm một mình**". Dùng nó để làm gì, và không làm gì?

- **Dùng để kiểm tra kế hoạch có vô lý không.** Roadmap giả định khoảng 2–3 giờ mỗi ngày. Một sprint 2 tuần có tối đa 14 buổi nếu ngày nào cũng học. Kế hoạch S2 là 19 SP, S3 là 22 SP. Theo quy đổi, kế hoạch **vượt** thời gian có. Hai khả năng: quy đổi quá bi quan (bạn làm nhanh hơn 1 SP/buổi), **hoặc** kế hoạch quá lạc quan. Chỉ velocity thật trả lời được.
- **Không dùng để lập kế hoạch.** Đổi SP ra giờ rồi cộng giờ là quay lại đúng cái bẫy ở mục 1.2. Lập kế hoạch bằng **velocity đo được**.

> ✅ **Tự kiểm tra 4:** story mới "Lưu/tải dữ liệu ra file JSON, validate khi tải" (DOC-03). So với tham chiếu, bạn cho bao nhiêu SP?
> <details><summary>Đáp án</summary>Backlog ghi 2. Lập luận: lớn hơn INF-01 (có logic, có test file hỏng), nhỏ hơn SEAT-01 (không có thuật toán, Jackson làm phần lớn việc). Nếu bạn ra 3 vì chưa từng dùng Jackson, đó là lý do hợp lệ: độ không chắc chắn của <b>bạn</b> cao hơn. Ghi lý do lại để retro so với thực tế.</details>

---

## 5. Planning poker

### 5.1. Cách chơi

Planning poker được James Grenning mô tả năm 2002 và Mike Cohn phổ biến. Mỗi người có một bộ bài, thường là: `0, ½, 1, 2, 3, 5, 8, 13, 20, 40, 100, ?, ☕`. Lá `?` nghĩa là "chưa đủ thông tin để ước lượng"; lá `☕` nghĩa là "cần nghỉ".

1. Product Owner đọc story và acceptance criteria. Team hỏi cho rõ.
2. Mỗi người **chọn bí mật** một lá.
3. **Cùng lật** một lúc.
4. Nếu chênh lệch lớn, người có lá **thấp nhất** và **cao nhất** giải thích.
5. Bàn ngắn, rồi chơi lại. Thường 2–3 vòng là hội tụ.

### 5.2. Vì sao phải lật cùng lúc? Hiệu ứng mỏ neo

Tversky và Kahneman (1974) cho thấy con người bị kéo về phía **con số nghe đầu tiên**, kể cả khi con số đó chẳng liên quan. Nếu người có kinh nghiệm nhất nói "tôi nghĩ 3" trước, cả bàn sẽ nghiêng về 3, và thông tin mà người thứ tư biết (story này có bẫy) không bao giờ được nói ra. Lật cùng lúc giữ cho mỗi ước lượng **độc lập**.

### 5.3. Một phiên mẫu: SEAT-05 (gợi ý N ghế liền nhau)

Giả sử bạn ước lượng cùng hai người bạn học chung (kịch bản minh họa).

**Vòng 1:**

| Người | Lá | Lý do (khi được hỏi) |
|---|---|---|
| Bạn | 3 | "Sliding window trên từng hàng, O(rows × cols), giống bài LeetCode đã làm" |
| Minh | 5 | "Có thêm hàm tính điểm và lệnh CLI" |
| Hà | **8** | "'Tốt nhất = gần trung tâm sân khấu' chưa định nghĩa rõ: hàng đầu nhưng lệch góc có tốt hơn hàng 3 chính giữa không? Còn 4 loại test biên trong AC." |

Chênh 3 với 8. Không lấy trung bình. Người thấp nhất (bạn) và cao nhất (Hà) giải thích. Kết quả cuộc bàn:

- Hà đúng: **hàm tính điểm** là phần chưa rõ. Cả bàn thống nhất một định nghĩa tạm: điểm = khoảng cách hàng tới hàng A + độ lệch của tâm cụm ghế so với cột giữa; điểm thấp hơn là tốt hơn. Ghi vào AC.
- Bạn đúng: phần thuật toán quen thuộc, không có rủi ro lớn.

**Vòng 2:** 5, 5, 5. Chốt **5 SP** (khớp backlog).

Giá trị thật của phiên này **không phải con số 5**. Nó là việc phát hiện "tốt nhất" chưa định nghĩa, **trước khi** code. Nếu không có phiên poker, bạn sẽ phát hiện điều đó ở giữa sprint.

### 5.4. Planning poker khi làm một mình

Không có ai để cùng lật bài, nhưng các **mục đích** vẫn đạt được bằng cách khác:

| Mục đích của poker | Cách làm khi một mình |
|---|---|
| Ước lượng độc lập, tránh mỏ neo | Ước lượng **trước** khi nhìn số SP đã ghi trong backlog. Che cột SP lại |
| Nghe góc nhìn khác | Nhờ một người bạn, mentor, hoặc công cụ AI ước lượng **trước khi** bạn nói con số của mình; hỏi họ "phần nào khó nhất?" |
| Tìm chỗ mơ hồ | Ước lượng hai lần: một lần theo cảm giác, một lần sau khi chia story thành task. Hai số chênh lớn nghĩa là có phần bạn chưa hiểu |
| Học từ sai số | Ghi SP và cycle time thật vào issue; ở retro, tìm story lệch nhiều nhất và hỏi vì sao |

---

## 6. Velocity, năng lực và kế hoạch

### 6.1. Velocity

**Velocity** = tổng SP của các story **đạt Definition of Done** trong một sprint. Không tính story dở dang ([G2.02](02-scrum-kanban.md)).

Để lập kế hoạch sprint tới, dùng **trung bình 3 sprint gần nhất** (hoặc tất cả, nếu chưa có đủ 3). Có người gọi đây là "thời tiết hôm qua" (yesterday's weather): ngày mai rất có thể giống hôm nay.

### 6.2. Năng lực sprint (capacity)

Velocity đo được trong điều kiện **bình thường**. Nếu sprint tới khác thường, điều chỉnh:

```
Năng lực ≈ velocity trung bình × (số ngày làm được sprint này / số ngày làm được bình thường)
```

Ví dụ: velocity 16, sprint bình thường bạn học được 10 ngày, Sprint 3 có 3 ngày bận thi. Năng lực ≈ 16 × 7/10 ≈ **11 SP**.

### 6.3. Kiểm tra kế hoạch phần còn lại của M0

Quay lại bài toán mục 1.1: còn 37 SP (P0 + P1), còn 2 sprint, velocity 16.

```
Năng lực 2 sprint     = 16 × 2       = 32 SP
P0 (bắt buộc)         = 19 SP        → vừa, còn dư 32 − 19 = 13 SP
P1 (nên có)           = 18 SP        → chỉ chứa được 13 SP, thiếu 5 SP
P2 (nếu còn thời gian) = 9 SP        → không có chỗ
```

Có ba "cần gạt" khi kế hoạch không vừa: **phạm vi, thời gian, chất lượng**. Chất lượng (Definition of Done) **không thương lượng**: bỏ test để kịp là vay nợ kỹ thuật với lãi cao ([G10.03](../gd10-ky-nang-mem/03-trade-off-tech-debt.md)). Còn lại hai lựa chọn:

| Lựa chọn | Ưu | Nhược |
|---|---|---|
| **A. Giữ 8 tuần, cắt 5 SP của P1** | Đúng mốc; luyện kỹ năng cắt phạm vi | Mất một số bài thực hành |
| **B. Giữ phạm vi P1, thêm 1 sprint** | Học đủ | M1 lùi 2 tuần |

Nếu chọn A, cắt **cái gì**? Hỏi mục tiêu M0 ([backlog mục 1](../../TicketHub-M0-Backlog.md#1-mục-tiêu-m0)) và mốc kế tiếp:

| Story P1 | Giữ hay dời | Lý do |
|---|---|---|
| CONC-03 optimistic locking (2) | Giữ | Tiền đề trực tiếp cho locking ở M3 |
| INF-07 xử lý lỗi thống nhất (3) | Giữ | Mọi lệnh CLI đều dùng; càng để muộn càng phải sửa nhiều chỗ |
| DOM-04 Strategy cho giá (3) | Giữ | Mục tiêu G2 (OOP), là bài thực hành pattern |
| SEAT-07 hàng chờ (3) | Giữ | Mục tiêu G3 (CTDL: queue + set) |
| INF-06 board (1) | Giữ | Board đã chạy; còn rất ít việc |
| DOC-02 CONTRIBUTING (1) | Giữ | Nhỏ, cần cho repo "chuẩn như dự án thật" |
| SEAT-06 trie (3) | **Dời** sang đầu M1 hoặc làm như bài luyện riêng | Trie luyện được ngoài project; ít liên quan tới M3 |
| DOC-03 lưu/tải JSON (2) | **Dời** | M3 có database, file JSON sẽ bị thay |

Giữ 13 SP, dời 5 SP. Đây là **một** cách hợp lý; cách khác cũng đúng nếu có lý do dựa trên mục tiêu. Điều quan trọng: quyết định được **viết ra** (trong retro hoặc ghi chú planning), không phải âm thầm bỏ việc.

> ✅ **Tự kiểm tra 6:** nếu Sprint 3 có 3 ngày bận (năng lực ≈ 11), kế hoạch ở bảng trên còn đứng vững không?
> <details><summary>Đáp án</summary>Không. Năng lực 2 sprint ≈ 11 + 16 = 27 SP. P0 19 vẫn vừa, nhưng P1 chỉ còn chỗ cho 8 SP. Phải dời thêm 5 SP nữa, hoặc chọn lựa chọn B. Đây là lý do nên tính năng lực <b>trước</b> mỗi planning, không chỉ một lần đầu mốc.</details>

---

## 7. Chia nhỏ việc

### 7.1. Vì sao story nhỏ tốt hơn

- **Ước lượng chính xác hơn:** sai số của ước lượng tăng nhanh theo độ lớn.
- **Burndown mượt hơn, rủi ro lộ sớm hơn:** ở [G2.02](02-scrum-kanban.md), SEAT-03 (5 SP) làm burndown đi ngang 3 ngày.
- **PR nhỏ, review kỹ hơn, nhánh sống ngắn** (ADR-0001: tối đa 3 ngày).
- **Có giá trị sớm hơn:** một nửa tính năng chạy được tốt hơn cả tính năng đang dở.

### 7.2. Lát cắt dọc, không lát cắt ngang

```
 Lát cắt NGANG (sai): chia theo tầng            Lát cắt DỌC (đúng): chia theo hành vi
 ┌─────────────────────────────┐                ┌───────┬───────┬───────┐
 │ cli: lệnh seat path         │  story 3       │       │       │       │
 ├─────────────────────────────┤                │ BFS   │ trọng │ in    │
 │ application: use case       │  story 2       │ cơ    │ số +  │ đẹp,  │
 ├─────────────────────────────┤                │ bản   │ Dijk- │ màu   │
 │ domain: Graph, BFS          │  story 1       │       │ stra  │       │
 └─────────────────────────────┘                └───────┴───────┴───────┘
  Story 1 xong: chưa ai dùng được gì.            Mỗi lát xuyên qua cả 3 tầng,
                                                 xong là chạy được.
```

### 7.3. Năm cách tách: SPIDR

Mike Cohn gom các cách tách story thành năm nhóm, viết tắt **SPIDR**:

| Cách | Tách theo | Ví dụ TicketHub |
|---|---|---|
| **S**pike | Một nghiên cứu ngắn có giới hạn thời gian để giảm ẩn số, rồi mới ước lượng phần còn lại | "Thử Redis TTL trong 4 giờ, viết ghi chú" (trước M3) |
| **P**aths | Các luồng: thành công trước, lỗi và nhánh phụ sau | Giữ ghế thành công → all-or-nothing → hết hạn |
| **I**nterfaces | Các giao diện, kênh, nền tảng | Lệnh CLI trước; định dạng màu cho terminal sau |
| **D**ata | Dữ liệu: đơn giản trước, phức tạp sau | Một ghế → nhiều ghế; lưới không trọng số → có trọng số |
| **R**ules | Quy tắc nghiệp vụ: bỏ bớt quy tắc ở bản đầu, thêm dần | Giá cố định → giảm giá mua sớm → mã fan club |

**Task** bên trong một story (viết test, sửa CLI, cập nhật README) **không** cần SP. Ước lượng task bằng giờ là được, vì task nhỏ và rõ.

### 7.4. Ví dụ: tách SEAT-09 (6 SP)

SEAT-09 có bốn acceptance criteria: lưới đọc từ file, BFS chỉ đi qua lối đi, in đường đi lên sơ đồ, và phần mở rộng Dijkstra kèm so sánh. Dùng **D** (dữ liệu không trọng số → có trọng số) và **P** (luồng chính → mở rộng):

| Story mới | Nội dung | AC chuyển sang | SP (ước lượng lại) |
|---|---|---|---|
| SEAT-09a | Đọc lưới từ file, BFS tìm đường ngắn nhất qua lối đi, in đường đi lên sơ đồ; không có đường thì báo rõ | 3 AC đầu | 3 (so với SEAT-05: thuật toán quen, ít quy tắc hơn) |
| SEAT-09b | Lối đi có trọng số, Dijkstra, so sánh kết quả và Big-O với BFS | AC mở rộng | 3 |

Tổng vẫn là 6, nhưng giờ mỗi phần **làm xong độc lập được**, và SEAT-09b có thể bị bỏ mà SEAT-09a vẫn có giá trị. Tổng sau khi tách **không bắt buộc** bằng tổng cũ: ước lượng lại từng phần thường lộ ra phần việc trước đó bị bỏ sót.

---

## 8. Bên trong: vì sao ước lượng hay lệch, và cách dự báo trung thực

### 8.1. Phân phối lệch phải

Một việc ước lượng 2 ngày **không thể** xong trong âm 2 ngày, nhưng **có thể** mất 6 ngày. Thời gian thực tế có phân phối **lệch phải**: dồn ở gần ước lượng, nhưng có "đuôi dài" về phía chậm.

```
 Số lần
   │      ▄▄
   │    ▄████▄
   │   ████████▄▄
   │  ███████████▄▄▄▄
   │ ████████████████▄▄▄▄▄▄▄▄▄▄▄▄ ▄  ▄      ← đuôi dài: kẹt bug lạ, hiểu sai yêu cầu
   └───────────────────────────────────────► Thời gian thực tế
         ▲ ước lượng
```

Hệ quả: **cộng các ước lượng "khả năng cao nhất"** của nhiều story sẽ cho tổng **thấp hơn** thực tế, vì mỗi story có xác suất trễ nhiều hơn xác suất sớm.

### 8.2. Các thiên kiến

| Thiên kiến | Hiện tượng | Cách giảm |
|---|---|---|
| **Hiệu ứng mỏ neo** (anchoring) | Bị kéo về con số nghe đầu tiên | Lật bài cùng lúc; che số cũ trước khi ước lượng |
| **Ảo tưởng kế hoạch** (planning fallacy, Kahneman & Tversky) | Tưởng tượng kịch bản suôn sẻ, quên kinh nghiệm các lần trễ trước | Dùng dữ liệu quá khứ (velocity), không dùng cảm giác |
| **Định luật Parkinson** | Công việc phình ra cho vừa thời gian được giao | Story nhỏ, mục tiêu sprint rõ |
| **Hội chứng sinh viên** | Có thời gian dư thì để tới sát hạn mới làm | WIP = 1, nhịp daily |
| **Định luật Hofstadter** | "Mọi việc luôn lâu hơn bạn nghĩ, kể cả khi đã tính tới định luật Hofstadter" | Đừng chỉ "nhân hệ số an toàn"; đo và dự báo bằng phân phối |

### 8.3. Hình nón bất định

Ở đầu dự án, ước lượng sai rất nhiều; càng đi, càng biết thêm, sai số thu hẹp. McConnell (dựa trên số liệu của Barry Boehm) gọi đó là **hình nón bất định** (cone of uncertainty). Theo ông, ở giai đoạn mới có ý tưởng, thời gian thật có thể từ **0,25 tới 4 lần** ước lượng; khi đã chốt định nghĩa sản phẩm, còn khoảng **0,5 tới 2 lần**; khi yêu cầu đã đầy đủ, khoảng **0,67 tới 1,5 lần**.

```
 4x ┤╲
    │  ╲
 2x ┤    ╲___
    │        ╲____
 1x ┤─────────────────────────────  (thực tế)
    │        ╱‾‾‾‾
0,5x┤    ╱‾‾‾
    │  ╱
0,25x┤╱
    └──┬──────┬──────────┬──────────►
     Ý tưởng  Định nghĩa  Yêu cầu
              sản phẩm    đầy đủ
```

Hai bài học: (1) đừng cam kết một con số chính xác ở đầu M1, khi mới có ý tưởng web; (2) hình nón **không tự thu hẹp**: nó chỉ hẹp lại khi bạn thật sự **làm giảm** ẩn số (phỏng vấn, spike, làm xong story đầu).

### 8.4. Dự báo bằng Monte Carlo

Chia tổng SP cho velocity trung bình cho **một** con số. Nhưng velocity dao động từ sprint này sang sprint khác. **Mô phỏng Monte Carlo** dùng chính sự dao động đó: giả lập tương lai hàng nghìn lần, mỗi lần "bốc thăm" velocity từ các sprint đã qua, rồi đếm xem bao nhiêu phần trăm số lần xong trong N sprint.

Giả sử cuối M0 bạn có 4 velocity: **16, 11, 19, 13** (trung bình 14,75), và backlog cho mốc tiếp theo ước lượng **70 SP**. Chia thẳng: 70 / 14,75 ≈ 4,75 → "5 sprint". Nhưng 5 sprint chắc tới đâu?

Viết ra file nháp ngoài repo, chạy bằng `java SprintForecast.java`:

```java
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/** Dự báo số sprint cần để làm xong backlog, bằng mô phỏng Monte Carlo trên velocity quá khứ. */
public class SprintForecast {

  public static void main(String[] args) {
    int[] history = {16, 11, 19, 13}; // velocity 4 sprint đã qua
    int backlog = 70; // số SP còn lại
    int trials = 10_000; // số lần mô phỏng
    Random random = new Random(42); // seed cố định: chạy lại ra đúng kết quả cũ

    Map<Integer, Integer> counts = new TreeMap<>(); // số sprint -> số lần mô phỏng
    for (int t = 0; t < trials; t++) {
      int remaining = backlog;
      int sprints = 0;
      while (remaining > 0) {
        remaining -= history[random.nextInt(history.length)]; // "bốc thăm" một sprint quá khứ
        sprints++;
      }
      counts.merge(sprints, 1, Integer::sum);
    }

    int cumulative = 0;
    for (var entry : counts.entrySet()) {
      cumulative += entry.getValue();
      System.out.printf(
          "%d sprint: %5.1f%%   xong trong <= %d sprint: %5.1f%%%n",
          entry.getKey(),
          100.0 * entry.getValue() / trials,
          entry.getKey(),
          100.0 * cumulative / trials);
    }
  }
}
```

Kết quả (đã chạy thật):

```
4 sprint:   5.8%   xong trong <= 4 sprint:   5.8%
5 sprint:  67.1%   xong trong <= 5 sprint:  73.0%
6 sprint:  26.9%   xong trong <= 6 sprint:  99.9%
7 sprint:   0.1%   xong trong <= 7 sprint: 100.0%
```

**Đọc kết quả:**

- "5 sprint" từ phép chia chỉ đúng khoảng **73%** số lần. Cứ 4 lần thì hơn 1 lần trễ.
- Muốn chắc **85%** (mức hay dùng khi cam kết), phải nói **6 sprint**.
- Cách nói trung thực: *"Khả năng cao là 5 sprint, nhưng để chắc chắn khoảng 85% thì tính 6 sprint."*

**Giả định của mô hình** (luôn phải nói kèm): tương lai giống quá khứ (cùng thời gian học mỗi tuần, cùng cách ước lượng), các sprint độc lập với nhau, backlog 70 SP không phình thêm. Nếu backlog phình 20% (thường xảy ra khi làm mới phát hiện thêm việc), phải chạy lại.

> 💬 **Nói thật:** với 4 điểm dữ liệu, mô phỏng này thô. Nó không chính xác hơn dữ liệu bạn đưa vào. Giá trị của nó là **buộc bạn nói bằng xác suất** thay vì một ngày duy nhất, và cho thấy phép chia trung bình lạc quan tới đâu.

### 8.5. Đếm story thay vì cộng điểm

Một số team bỏ hẳn story point, chỉ **đếm số story** xong mỗi tuần (thông lượng, [G2.02](02-scrum-kanban.md)) rồi dự báo bằng đúng cách Monte Carlo ở trên. Cách này (thường được gắn với phong trào #NoEstimates) chạy tốt khi story được tách **đều cỡ** nhau. Nó bỏ được thời gian ước lượng, nhưng mất đi cuộc trò chuyện "vì sao bạn nghĩ nó lớn?" của planning poker. Với TicketHub, giữ story point ở M0 để luyện kỹ năng; ở các mốc sau có thể thử cả hai rồi so.

---

## 9. Trả lời câu "bao giờ xong?"

Một câu trả lời tốt có bốn phần:

1. **Khoảng**, không phải một điểm: "4–6 tuần".
2. **Độ tin cậy**: "khoảng 85%".
3. **Giả định**: "nếu mỗi tuần vẫn học được 5 ngày, và không thêm tính năng mới".
4. **Lúc cập nhật tiếp theo**: "cuối Sprint 3 em báo lại với số liệu mới".

Ví dụ trả lời câu hỏi ở mục 1.1:

> "Phần **bắt buộc** (P0) của M0 xong cuối Sprint 4, đúng 8 tuần. Em khá chắc, vì P0 còn 19 SP, hai sprint qua em làm được 16 SP mỗi sprint. Phần **nên có** (P1) thì không vừa hết: em sẽ dời trie (SEAT-06) và lưu file JSON (DOC-03) sang sau, vì M3 có database rồi. Nếu muốn giữ đủ P1 thì cần thêm 1 sprint. Cuối Sprint 3 em sẽ báo lại."

Để ý: câu trả lời **không hứa** "xong hết trong 8 tuần", nhưng cũng **không né**. Nó đưa ra lựa chọn và để người hỏi (hoặc chính bạn trong vai Product Owner) quyết định. Kỹ năng đàm phán phạm vi được bàn thêm ở [G10.02](../gd10-ky-nang-mem/02-giao-tiep.md).

Khi phát hiện trễ: **báo sớm**. Báo "có thể trễ" ở ngày 4 của sprint cho người nghe thời gian xoay xở; báo ở ngày 10 chỉ cho họ một bất ngờ.

---

## 10. Luyện tập

### Bài 1: ước lượng backlog TicketHub web bằng so sánh

Dùng bảng story tham chiếu (mục 4.3), ước lượng SP cho các story của PRD mẫu ([G2.04](04-prd-srs.md)), giả sử backend đã có domain của M0. Ghi **story tham chiếu nhỏ hơn và lớn hơn** cho mỗi ước lượng. Dùng `?` nếu thấy chưa đủ thông tin, và ghi cần biết thêm gì.

1. US-01 xem sơ đồ ghế (API trả trạng thái từng ghế)
2. US-02 giữ ghế 15 phút qua API
3. US-03 thanh toán online qua cổng thanh toán
4. US-05 ban tổ chức xem số ghế bán theo khu, cập nhật trong 1 phút
5. US-07 mã fan club

<details>
<summary>Đáp án mẫu</summary>

| Story | SP | So sánh | Ghi chú |
|---|---|---|---|
| US-01 | 2–3 | ≈ SEAT-02 (2) cộng thêm phần API | Domain có sẵn; phần mới là endpoint và định dạng dữ liệu |
| US-02 | 5 | ≈ SEAT-03 (5) | Logic có sẵn, nhưng lưu trữ thật và khóa là phần mới, rủi ro |
| US-03 | **?** → spike trước | lớn hơn SEAT-03 | Chưa biết cổng thanh toán nào, webhook ra sao. Làm spike có giới hạn thời gian, rồi tách (thanh toán thành công / thất bại / webhook trễ, trùng) và ước lượng từng phần |
| US-05 | 3 | ≈ SEAT-01 (3) | Một truy vấn gom theo khu; câu hỏi mở: "1 phút" làm bằng cách hỏi lại định kỳ có đủ không |
| US-07 | 3 | > SEAT-02, ≈ DOM-04 (3, Strategy giá) | Đã có bảng ví dụ ở G2.03; phần mới là mã dùng một lần |

Tiêu chí đạt: mỗi ước lượng có lý do dựa trên so sánh; US-03 **không** nhận một con số tự tin.

</details>

### Bài 2: tách story

Tách mỗi story sau thành 3–4 story theo lát cắt dọc, ghi chữ cái SPIDR đã dùng:

(a) US-03 "Là khách, tôi muốn thanh toán online cho lượt giữ ghế, để nhận vé ngay."
(b) SEAT-07 hàng chờ khi hết vé (3 SP), giả sử khi ước lượng lại bạn thấy nó là 8.

<details>
<summary>Đáp án mẫu</summary>

(a)
1. **S**: spike 1 buổi: đọc tài liệu cổng thanh toán, chạy thử sandbox, ghi chú.
2. **P**: thanh toán thành công bằng thẻ test → booking được tạo, ghế BOOKED.
3. **P**: thanh toán thất bại → hold giữ nguyên tới hết hạn, khách thử lại được.
4. **P/R**: webhook đến trễ hoặc đến hai lần → xử lý idempotent, không tạo hai booking.

(b)
1. **D**: hàng chờ FIFO cho một sự kiện, `waitlist join`, một khách chỉ vào một lần (queue + set).
2. **P**: khi ghế được trả lại, người đứng đầu được tự động giữ **một** ghế.
3. **D/R**: người đứng đầu cần **N** ghế liền nhau (dùng lại SEAT-05); không đủ thì xét người kế tiếp hay giữ chỗ? (Quy tắc cần hỏi.)

Tiêu chí đạt: mỗi story mới chạy được và kiểm chứng được một mình; không có story kiểu "làm tầng domain".

</details>

### Bài 3: kế hoạch phần còn lại của M0 với số liệu khác

Giả sử velocity thật của bạn là S1 = 16, S2 = **12** (không phải 16). Dùng bảng mục 1.1 (P0 = 19, P1 = 18, P2 = 9; SEAT-04 còn 2 SP):
(a) Năng lực 2 sprint còn lại? (b) P0 có vừa không? (c) Đề xuất phạm vi cho S3 và S4. (d) Viết câu trả lời cho câu hỏi "M0 bao giờ xong?" theo bốn phần ở mục 9.

<details>
<summary>Đáp án mẫu</summary>

(a) Velocity trung bình = (16 + 12) / 2 = 14. Năng lực 2 sprint ≈ 28 SP.
(b) P0 = 19 → vừa, còn 9 SP cho P1.
(c) S3 (năng lực 14): SEAT-04 (2), CONC-01 (3), CONC-02 (5), SEAT-05 (5) = 15, vượt 1 SP; để SEAT-05 làm cuối, chấp nhận có thể tràn sang S4. S4 (năng lực 14): DOC-01 (2), DOC-04 (2) + P1 9 SP: CONC-03 (2), INF-07 (3), DOM-04 (3), INF-06 (1) = 13. Tổng 15 + 13 = 28, vừa năng lực. Dời SEAT-06, SEAT-07, DOC-02, DOC-03 (9 SP) và toàn bộ P2.
(d) "P0 xong cuối Sprint 4 (khá chắc: cần 19 SP, năng lực khoảng 28). P1 chỉ làm được một nửa; em đề xuất dời hàng chờ, trie, CONTRIBUTING, lưu JSON. Giả định: thời gian học mỗi tuần như hai sprint vừa rồi. Velocity S2 giảm so với S1, nên cuối S3 em sẽ xem lại; nếu S3 lại thấp, em sẽ dời thêm DOM-04."

</details>

### Bài 4: chạy dự báo Monte Carlo

Dùng chương trình ở mục 8.4.
(a) Đổi `history` thành `{16, 16}` và `backlog` thành `37`. Kết quả là gì, và vì sao nó **vô dụng**?
(b) Đổi `history` về `{16, 11, 19, 13}`, `backlog` = `37`. Xác suất xong trong 2 sprint là bao nhiêu?
(c) Sửa chương trình để dự báo theo **số story** thay vì SP: lịch sử `{6, 4, 7, 5}` story mỗi sprint, backlog 25 story. Cần mấy sprint để chắc 85%?

<details>
<summary>Đáp án (đã chạy thật với seed 42)</summary>

(a) In ra `3 sprint: 100.0%`. Vô dụng vì hai sprint quá khứ **giống hệt nhau**: mô phỏng không có dao động để học, kết quả chỉ là phép chia 37 / 16 làm tròn lên. Monte Carlo chỉ có ý nghĩa khi có đủ dữ liệu **khác nhau**, thường từ 4–5 sprint trở lên.

(b)
```
2 sprint:   6.1%   xong trong <= 2 sprint:   6.1%
3 sprint:  87.7%   xong trong <= 3 sprint:  93.7%
4 sprint:   6.3%   xong trong <= 4 sprint: 100.0%
```
Chỉ khoảng **6%** khả năng xong 37 SP trong 2 sprint. Đây là bằng chứng bằng số cho việc phải cắt phạm vi ở mục 6.3.

(c) Không cần sửa logic, chỉ đổi dữ liệu: `history = {6, 4, 7, 5}`, `backlog = 25` (đơn vị giờ là story). Kết quả:
```
4 sprint:  13.5%   xong trong <= 4 sprint:  13.5%
5 sprint:  74.5%   xong trong <= 5 sprint:  88.0%
6 sprint:  12.0%   xong trong <= 6 sprint: 100.0%
7 sprint:   0.0%   xong trong <= 7 sprint: 100.0%
```
**5 sprint** đã đạt 88% ≥ 85%. (Dòng `7 sprint: 0.0%` là vì có vài lần hiếm hoi, dưới 0,05%, khi làm tròn thành 0,0.)

</details>

### Bài 5: hiệu chỉnh ước lượng sau sprint

Từ bảng retro Sprint 2 ở [G2.02](02-scrum-kanban.md) (mục 3.6), tính **số ngày mỗi SP** của từng story (cycle time / SP). Story nào lệch nhiều nhất so với các story khác? Bạn rút ra điều gì cho lần ước lượng sau?

<details>
<summary>Đáp án mẫu</summary>

| Story | SP | Cycle time | Ngày / SP |
|---|---|---|---|
| DOM-03 | 3 | 2 | 0,67 |
| SEAT-01 | 3 | 3 | 1,00 |
| SEAT-02 | 2 | 2 | 1,00 |
| SEAT-03 | 5 | 4 | 0,80 |
| DOM-05 | 3 | 2 | 0,67 |

Không story nào lệch quá xa (0,67–1,00 ngày/SP). SEAT-01 chậm hơn nhóm 3 SP khác vì vướng chuyện "now" (độ không chắc chắn chưa được tính). Bài học: khi story có yếu tố thời gian hoặc phụ thuộc thiết kế chưa chốt, cộng phần "không chắc chắn" vào ước lượng. Lưu ý: cycle time tính theo ngày lịch, gồm cả thời gian chờ, nên đây chỉ là tín hiệu thô. **Không** dùng tỉ lệ này để đổi SP ra ngày khi lập kế hoạch; dùng velocity.

</details>

---

## 11. Áp dụng vào TicketHub: planning Sprint 3

### 11.1. Quy trình planning có ước lượng

| Bước | Việc | Đầu ra |
|---|---|---|
| 1 | Tính velocity (trung bình các sprint đã có) và năng lực Sprint 3 (trừ ngày bận) | Một con số SP |
| 2 | Xem lại các story ứng viên: còn đúng SP cũ không? Che số cũ, ước lượng lại nhanh bằng so sánh với tham chiếu | Ước lượng mới, ghi lý do nếu đổi |
| 3 | Story dở từ S2 (SEAT-04): ước lượng **phần còn lại**, không phải phần đã làm | SEAT-04: 2 SP |
| 4 | Story > 5 SP hoặc nhận `?`: tách (SPIDR) hoặc spike | Story nhỏ hơn |
| 5 | Chọn theo ưu tiên và phụ thuộc tới khi đủ năng lực; phần thêm là stretch | Sprint backlog, sprint goal ([G2.02](02-scrum-kanban.md)) |
| 6 | Viết ghi chú planning: năng lực, đã cam kết bao nhiêu, story nào bị dời và vì sao | Một đoạn trong retro/ghi chú |

### 11.2. Quyết định

| Quyết định | Lý do | Phương án đã cân nhắc |
|---|---|---|
| Thang 1, 2, 3, 5, 8 như form Story; > 8 bắt buộc tách | Khớp backlog và issue template | Thêm 13: loại, M0 không có story nào cần cỡ đó |
| Tách SEAT-09 thành 09a, 09b (3 + 3) khi tới lượt | Đưa về thang chuẩn; mỗi phần có giá trị riêng | Giữ 6: loại, lệch thang và không tách được giá trị |
| Lưu danh sách story tham chiếu (mục 4.3) vào ghi chú cá nhân hoặc CONTRIBUTING (DOC-02) | Giữ "thước đo" ổn định qua các mốc | Không lưu: mỗi lần ước lượng một kiểu |
| Thêm trường số **SP** và trường **Iteration** trên GitHub Projects; ghi ngày bắt đầu, ngày Done | Cộng velocity, tính cycle time cho retro và Monte Carlo | Tính tay từ backlog: dễ sai |
| Velocity chỉ dùng để **tự lập kế hoạch**, không dùng để "chấm điểm" bản thân | Biến velocity thành chỉ tiêu sẽ dẫn tới thổi phồng SP | Đặt mục tiêu "velocity tăng mỗi sprint": loại |
| DOC-04: ghi velocity từng sprint của M0 vào `docs/retro/m0.md` | Dữ liệu đầu vào cho ước lượng M1 (mục 8.4) | Chỉ ghi tổng: mất thông tin dao động |

### 11.3. Ghi chú planning mẫu (đưa vào `docs/retro/m0.md`)

```markdown
### Sprint 3: planning
- Velocity: S1 = 16, S2 = 16 → trung bình 16. Sprint 3 không có ngày bận → năng lực 16.
- Cam kết (15 SP): SEAT-04 (2, phần còn lại), CONC-01 (3), CONC-02 (5), SEAT-05 (5).
- Stretch: INF-07 (3).
- Dời khỏi M0: SEAT-06 (trie), DOC-03 (JSON), lý do ở mục "kế hoạch phần còn lại".
- Rủi ro: CONC-02 là story 5 SP có concurrency → làm sớm, ngay sau CONC-01.
```

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Quy đổi cố định 1 SP = N giờ để lập kế hoạch | Quay lại ước lượng tuyệt đối (mục 3) | Lập kế hoạch bằng velocity; quy đổi chỉ để phát hiện kế hoạch vô lý |
| Một người ước lượng cho cả team | Mất thông tin của người khác; người làm không cam kết với con số | Cả team ước lượng, lật cùng lúc |
| Lấy trung bình khi lá bài chênh 3 và 8 | Che mất lý do của sự chênh lệch | Người thấp nhất và cao nhất giải thích, chơi lại |
| Đưa story 13 SP vào sprint | Burndown đi ngang dài, dễ dở dang cuối sprint | Tách theo SPIDR |
| Tách theo tầng (domain / application / CLI) | Không phần nào dùng được một mình | Lát cắt dọc |
| Cộng điểm một phần cho story dở | Velocity ảo | Chỉ story đạt DoD mới tính |
| Ép velocity tăng | Người ta sẽ thổi phồng SP; con số mất nghĩa | Velocity là công cụ lập kế hoạch, không phải chỉ tiêu |
| So velocity giữa hai team | Mỗi team có thước đo riêng | Chỉ so một team với chính nó |
| Trả lời "bao giờ xong" bằng một ngày cụ thể | Bỏ qua phân phối lệch phải và hình nón bất định | Khoảng + độ tin cậy + giả định + lúc cập nhật |
| Cắt test để kịp hạn | Vay nợ kỹ thuật; DoD bị phá | Cắt phạm vi, không cắt chất lượng |

---

## 13. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Story point là gì? Vì sao không ước lượng bằng giờ?</summary>

Story point là đơn vị tương đối đo độ lớn của story, gộp khối lượng, độ phức tạp và độ không chắc chắn. Con người so sánh tương đối tốt hơn nhiều so với đoán giá trị tuyệt đối, và những yếu tố làm chậm đều đặn (họp, chờ review) ảnh hưởng mọi story như nhau nên tự triệt tiêu khi so sánh. Tốc độ thật được đo bằng velocity thay vì đoán.

</details>

<details>
<summary><b>Q2.</b> Mô tả planning poker. Vì sao phải lật bài cùng lúc?</summary>

Mỗi người chọn bí mật một lá theo dãy gần Fibonacci, rồi cùng lật. Nếu chênh nhau lớn, người thấp nhất và cao nhất giải thích, bàn ngắn rồi chơi lại. Lật cùng lúc để tránh hiệu ứng mỏ neo: ai nói số trước sẽ kéo cả bàn về phía mình. Giá trị chính của poker là cuộc thảo luận làm lộ ra rủi ro và chỗ mơ hồ, không phải con số.

</details>

<details>
<summary><b>Q3.</b> Velocity là gì? Dùng sai thế nào?</summary>

Velocity là tổng story point của các story đạt Definition of Done trong một sprint, dùng để team tự lập kế hoạch sprint sau. Dùng sai khi biến nó thành chỉ tiêu (ép tăng), so giữa các team, hoặc đánh giá cá nhân: người ta sẽ thổi phồng điểm và con số mất ý nghĩa.

</details>

<details>
<summary><b>Q4.</b> Một story quá lớn để làm trong một sprint. Bạn tách thế nào?</summary>

Tách theo lát cắt dọc để mỗi phần vẫn chạy được và có giá trị. Các cách: spike để giảm ẩn số, tách theo luồng (thành công trước, lỗi sau), theo giao diện, theo dữ liệu (đơn giản trước), theo quy tắc nghiệp vụ (bớt quy tắc ở bản đầu). Tránh tách theo tầng kỹ thuật, vì không phần nào dùng được một mình.

</details>

<details>
<summary><b>Q5.</b> Sếp hỏi "bao giờ xong?" khi bạn chưa chắc. Bạn trả lời thế nào?</summary>

Đưa ra khoảng và độ tin cậy, nêu giả định, hẹn lúc cập nhật. Ví dụ: "Khoảng 4 đến 6 tuần, chắc khoảng 85% là trong 6 tuần, giả định phạm vi không đổi; sau khi làm xong phần tích hợp thanh toán em sẽ báo lại với con số hẹp hơn." Nếu mục tiêu cứng hơn ước lượng, đề xuất cắt phạm vi theo ưu tiên thay vì hứa một con số không có cơ sở.

</details>

<details>
<summary><b>Q6.</b> Bạn có nghĩ team nên bỏ story point không?</summary>

Tùy. Nếu story được tách đều cỡ, đếm thông lượng (số story mỗi tuần) và dự báo bằng Monte Carlo cho kết quả tương đương mà tốn ít thời gian hơn. Nếu story chênh nhau nhiều, hoặc team đang cần thảo luận để hiểu chung về độ khó, planning poker vẫn có giá trị. Điều quan trọng là dự báo dựa trên dữ liệu thật, nói bằng khoảng và xác suất.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt

- Ước lượng để lập kế hoạch, phát hiện story lớn hoặc mơ hồ, và trò chuyện về rủi ro. Ước lượng khác mục tiêu và cam kết.
- Tương đối thắng tuyệt đối. Story point gộp khối lượng, độ phức tạp, độ không chắc chắn; thang 1, 2, 3, 5, 8; trên 8 thì tách.
- Ước lượng bằng so sánh với story tham chiếu đã xong. Quy đổi SP ra giờ chỉ để phát hiện kế hoạch vô lý.
- Planning poker: lật cùng lúc để tránh mỏ neo; chênh lớn thì người thấp nhất, cao nhất giải thích.
- Velocity đo được, năng lực điều chỉnh theo ngày bận. Kế hoạch không vừa thì cắt phạm vi hoặc thêm thời gian, không cắt chất lượng.
- Tách story theo lát cắt dọc (SPIDR).
- Thời gian thực tế lệch phải; hình nón bất định thu hẹp khi giảm ẩn số. Dự báo bằng Monte Carlo, trả lời bằng khoảng + độ tin cậy + giả định.

### 14.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Story point gộp ba yếu tố nào? | Khối lượng, độ phức tạp, độ không chắc chắn |
| Vì sao thang gần Fibonacci? | Việc càng lớn càng không phân biệt được chênh lệch nhỏ |
| Velocity tính story nào? | Chỉ story đạt Definition of Done |
| Hiệu ứng mỏ neo là gì? | Bị kéo về con số nghe đầu tiên |
| SPIDR là gì? | Spike, Paths, Interfaces, Data, Rules |
| Lát cắt dọc khác lát cắt ngang? | Dọc: xuyên mọi tầng, chạy được; ngang: theo tầng, không dùng được một mình |
| Ba cần gạt khi kế hoạch không vừa? | Phạm vi, thời gian, chất lượng (chất lượng không thương lượng) |
| Monte Carlo dự báo bằng cách nào? | Giả lập nhiều lần, mỗi lần bốc velocity từ quá khứ, đếm tỉ lệ xong trong N sprint |
| Câu trả lời "bao giờ xong" tốt có mấy phần? | Khoảng, độ tin cậy, giả định, lúc cập nhật |

### 14.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn: **"Vì sao em nói 'khả năng cao là 5 sprint, nhưng để chắc thì tính 6', thay vì chỉ nói '5 sprint'?"** Nếu bạn giải thích được cả hai ý "velocity dao động" và "thời gian thực tế lệch về phía chậm", là bạn đã hiểu bài.

## Đọc thêm

- Mike Cohn, *Agile Estimating and Planning*: story point, planning poker, velocity, lập kế hoạch phát hành.
- Steve McConnell, *Software Estimation: Demystifying the Black Art*: ước lượng, mục tiêu, cam kết; hình nón bất định.
- Daniel Vacanti, *When Will It Be Done?*: dự báo bằng Monte Carlo trên dữ liệu luồng.
- Mike Cohn, bài viết về SPIDR trên mountaingoatsoftware.com: năm cách tách user story.
- Daniel Kahneman, *Thinking, Fast and Slow*: các chương về hiệu ứng mỏ neo và ảo tưởng kế hoạch.
- Tài liệu GitHub Projects: trường Iteration, trường số tùy chỉnh, biểu đồ Insights.
