# G10.02 — Giao tiếp và đàm phán phạm vi

| | |
|---|---|
| **Mức** | ⚪ Bổ trợ (nhưng dùng mỗi ngày từ khi đi làm) |
| **Thời lượng** | Đọc 50–60 phút · Luyện tập 1–1,5 giờ (viết tin nhắn, đóng vai) |
| **Cần biết trước** | [G2.02 Scrum và Kanban](../gd2-quy-trinh/02-scrum-kanban.md) · [G2.05 Ước lượng](../gd2-quy-trinh/05-uoc-luong.md) · [G10.01 Viết tài liệu](01-viet-tai-lieu.md) |
| **Dùng cho** | Cập nhật tiến độ mỗi sprint · Retro DOC-04 · Làm việc với "PM" từ M1 · Đợt flash sale ở M8 · Hỏi đáp khi kẹt ở mọi story |
| **Roadmap** | GĐ10 — "Giao tiếp với PM, designer, QA; đàm phán phạm vi và deadline" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Hỏi ra mục đích** thật sự đằng sau một yêu cầu trước khi bàn đến cách làm.
2. **Đàm phán phạm vi** khi deadline bị dời sớm: tính lại năng lực, phân loại việc, đưa ra 2–3 phương án có cái giá rõ ràng, và ghi lại thỏa thuận.
3. **Viết cập nhật tiến độ** mà người quản lý đọc 30 giây là biết: đúng hạn không, rủi ro gì, cần họ làm gì.
4. **Nói "không" hoặc "chưa"** mà vẫn giữ được quan hệ, và biết những gì không bao giờ được âm thầm đánh đổi.
5. **Đặt câu hỏi kỹ thuật** tự đủ nghĩa, để người được hỏi trả lời được ngay trong một lượt.
6. **Bất đồng kỹ thuật** dựa trên dữ liệu và tiêu chí, rồi "disagree and commit".

## Bản đồ bài học

```
 1. Bài toán: flash sale bị dời sớm ──► 2. Mô hình: tam giác phạm vi
                                                   │
 5. Cập nhật tiến độ ◄── 4. Đàm phán phạm vi ◄── 3. Hiểu đúng yêu cầu
       │
       ▼
 6. Nói "không" ──► 7. Đặt câu hỏi tốt ──► 8. Bất đồng kỹ thuật ──► 9. Giao tiếp bất đồng bộ
                                                                          │
 13. Phỏng vấn ◄── 12. Sai lầm ◄── 11. Áp dụng TicketHub ◄── 10. Luyện tập
       │
       ▼
 14. Ôn tập
```

> 💬 **Nói thật:** TicketHub hiện do một người làm, nên bạn vừa là PM vừa là kỹ sư. Các đoạn hội thoại trong bài là **tình huống mô phỏng** ở mốc M8 khi TicketHub có người dùng thật. Bạn luyện bằng cách **viết ra** những tin nhắn đó, và áp dụng ngay với chính backlog của mình (mục 11).

---

## 1. Bài toán: flash sale bị dời sớm một tuần

### 1.1. Tình huống

Mốc M8. TicketHub chuẩn bị đợt flash sale cho Rock Night. Nhóm có hai kỹ sư: bạn và Nam. Hôm nay là thứ Hai. Kế hoạch: flash sale mở vào thứ Hai **sau hai tuần**, tức còn **10 ngày làm việc**.

Chiều thứ Hai, chị Mai (PM) nhắn:

> **Mai:** Em ơi, bên marketing chốt dời flash sale lên **thứ Hai tuần sau** vì đối thủ mở bán cùng ngày cũ. Bên em kịp chứ?

Bây giờ chỉ còn **5 ngày làm việc**, một nửa so với kế hoạch.

### 1.2. Ba cách trả lời "ngây thơ"

**Cách A: "Dạ kịp ạ."** Bạn muốn tỏ ra đáng tin. Rồi hai người làm đến khuya cả tuần, và việc đầu tiên bị cắt một cách lặng lẽ là **load test**, vì "chắc không sao". Đêm flash sale, 1.000 yêu cầu mỗi giây đổ vào, một lỗi đồng thời chưa ai thấy làm **bán trùng 40 ghế**. Hoàn tiền, xin lỗi, mất uy tín. Chị Mai không hề biết bạn đã bỏ load test, nên chị cũng không có cơ hội chọn khác.

**Cách B: "Không kịp đâu chị."** Thành thật, nhưng là ngõ cụt. Marketing đã chốt ngày; câu trả lời này không cho chị Mai thông tin gì để quyết định. Chị sẽ hỏi lại "vậy làm sao?", hoặc tệ hơn, đi hỏi người khác và nghĩ bạn khó hợp tác.

**Cách C: im lặng làm, thứ Năm mới báo "chắc không kịp".** Đến thứ Năm thì không còn lựa chọn nào: không kịp cắt phạm vi có kế hoạch, không kịp mượn người, không kịp báo marketing.

### 1.3. Vì sao cả ba hỏng

Cả ba có chung một lỗi: **giấu đánh đổi khỏi người có quyền quyết định**. Chị Mai biết giá trị nghiệp vụ (bán được bao nhiêu vé, mất uy tín bao nhiêu). Bạn biết chi phí kỹ thuật (việc nào mất bao lâu, bỏ việc nào thì rủi ro gì). Một quyết định tốt cần **cả hai** loại thông tin gặp nhau.

Hình dung bạn thuê thợ sửa nhà, và muốn xong trước Tết sớm hơn một tuần. Người thợ tồi nói "được" rồi sơn một lớp thay vì hai mà không báo. Người thợ cứng nhắc nói "không được". Người thợ giỏi nói: *"Được, nếu anh chọn một trong ba: phòng khách xong trước Tết còn phòng ngủ làm sau Tết; hoặc thêm hai thợ, tốn thêm chừng này tiền; hoặc sơn một lớp, ra Giêng sơn lớp hai."* Người thợ giỏi không quyết định thay bạn. Họ cho bạn **các lựa chọn có giá**.

---

## 2. Mô hình: tam giác phạm vi – thời gian – nguồn lực

```
                 Phạm vi
                (làm gì)
                   /\
                  /  \
                 /    \
                / Chất \
               /  lượng \
              /__________\
       Thời gian        Nguồn lực
     (bao giờ xong)     (bao nhiêu người)
```

Ba cạnh ràng buộc nhau: **giữ hai cạnh cố định thì cạnh thứ ba phải đổi**. Deadline sớm hơn (thời gian giảm) thì phải giảm phạm vi hoặc tăng nguồn lực.

**Chất lượng nằm ở giữa** vì nó không phải một cạnh được đem ra mặc cả ngầm. Cắt test, bỏ load test, bỏ review là cắt chất lượng. Nếu buộc phải chấp nhận rủi ro chất lượng, đó phải là **quyết định công khai**, có người có thẩm quyền đồng ý và được ghi lại, không phải điều kỹ sư lặng lẽ làm lúc 2 giờ sáng.

**Thêm người có miễn phí không?** Không. Fred Brooks (*The Mythical Man-Month*, 1975) nêu ra điều sau này gọi là **định luật Brooks**: *thêm người vào một dự án phần mềm đang trễ sẽ làm nó trễ hơn*. Người mới cần thời gian làm quen, và người cũ phải dừng việc để hướng dẫn. Với 5 ngày còn lại, mượn thêm một người gần như chắc chắn không giúp được nhiều.

---

## 3. Hiểu đúng yêu cầu trước khi đàm phán

Trước khi tính toán gì, hỏi để biết **cái gì thật sự cần có vào thứ Hai**.

### 3.1. Phiên bản tệ

> **Bạn:** Dạ, vậy là làm hết như cũ nhưng xong trước thứ Hai đúng không chị?
> **Mai:** Ừ, cố giúp chị nhé.

Câu hỏi đóng ("đúng không?") chỉ nhận lại "ừ". Bạn không học được gì mới.

### 3.2. Phiên bản tốt

> **Bạn:** Em hiểu rồi chị. Để em tính lại và gửi chị phương án trước 4 giờ chiều nay. Trước đó em hỏi chị ba câu cho chắc:
> 1. Với đợt này, điều **tối thiểu** để chị coi là thành công là gì?
> 2. Nếu phải bỏ bớt thì tính năng nào khách **ít để ý nhất**?
> 3. Có ràng buộc nào khác em chưa biết không, ví dụ marketing đã quảng cáo mã giảm giá chưa?
>
> **Mai:** (1) Không bán trùng ghế, trang không sập. (2) Email xác nhận đẹp thì để sau được, khách chỉ cần nhận được vé. (3) Mã giảm giá thì marketing **đã** in lên poster rồi.

Ba câu hỏi mở cho ra ba thông tin mà bạn không thể tự đoán: tiêu chí thành công, việc có thể bỏ, và một ràng buộc ẩn (mã giảm giá trở thành bắt buộc!). Để ý thêm hai chi tiết:
- **Không trả lời ngay** "kịp" hay "không kịp", nhưng **hẹn giờ cụ thể** sẽ trả lời. Chị Mai biết khi nào có thông tin.
- Hỏi **"để làm gì"** và **"thành công trông thế nào"** trước khi hỏi **"làm thế nào"**.

### 3.3. Nhắc lại bằng lời của mình

Sau khi hỏi, tóm lại để chắc hai bên hiểu giống nhau:

> **Bạn:** Em tóm lại: thứ Hai bắt buộc phải có (a) không bán trùng dưới tải, (b) trang không sập, (c) mã giảm giá đã in trên poster. Email đẹp để sau. Em hiểu đúng chưa chị?

Câu "em hiểu đúng chưa" mời người kia **sửa** bạn, nên nó an toàn hơn câu "đúng không" (mời người kia **gật đầu**).

---

## 4. Đàm phán phạm vi: từng bước, có số

### 4.1. Bước 1: liệt kê việc còn lại kèm ước lượng

| # | Việc | Ước lượng (ngày công) | Trạng thái |
|---|---|---|---|
| 1 | Hoàn thiện giữ ghế chịu tải, không bán trùng | 3 | Đang làm |
| 2 | Load test kịch bản flash sale, sửa nút thắt | 3 | Chưa làm |
| 3 | Alert cơ bản (lỗi 5xx, phát hiện ghế bán trùng) | 1 | Chưa làm |
| 4 | Hàng chờ ảo (virtual waiting room) | 5 | Chưa làm |
| 5 | Mã giảm giá early bird | 3 | Chưa làm |
| 6 | Email xác nhận dạng HTML đẹp | 2 | Chưa làm (đang có email chữ thường) |
| 7 | Dashboard giám sát đầy đủ | 2 | Chưa làm |
| | **Tổng** | **19** | |

### 4.2. Bước 2: tính năng lực

- Kế hoạch cũ: 2 người × 10 ngày = **20 ngày công**, đủ cho 19 (rất sát, gần như không có dự phòng).
- Kế hoạch mới: 2 người × 5 ngày = **10 ngày công**.
- Thiếu: 19 − 10 = **9 ngày công**, gần một nửa khối lượng.

Phép tính này đơn giản, nhưng nó biến câu cảm tính "chắc không kịp" thành **một con số** mà PM nhìn vào là hiểu ngay.

### 4.3. Bước 3: phân loại theo mục đích nghiệp vụ (MoSCoW)

**MoSCoW** chia việc thành Must (bắt buộc), Should (nên có), Could (có thì tốt), Won't (lần này không làm). Phân loại dựa trên câu trả lời của chị Mai ở mục 3.2, không dựa trên việc nào kỹ sư thấy thú vị:

| # | Việc | Ngày công | Loại | Lý do |
|---|---|---|---|---|
| 1 | Giữ ghế chịu tải | 3 | **Must** | "Không bán trùng" |
| 2 | Load test | 3 | **Must** | Cách duy nhất biết (1) có đúng không dưới tải |
| 3 | Alert cơ bản | 1 | **Must** | Nếu có sự cố, phải biết trong vài phút chứ không phải qua khách phàn nàn |
| 5 | Mã giảm giá | 3 | **Must** | Đã in trên poster |
| 4 | Hàng chờ ảo | 5 | Should | Giúp "trang không sập", nhưng có cách rẻ hơn (xem dưới) |
| 7 | Dashboard đầy đủ | 2 | Could | Alert cơ bản đã đủ để phát hiện sự cố |
| 6 | Email HTML | 2 | Won't (lần này) | "Khách chỉ cần nhận được vé" |

Must = 3 + 3 + 1 + 3 = **10 ngày công**, bằng đúng năng lực. Không còn dự phòng nào, và hàng chờ ảo chưa nằm trong đó.

### 4.4. Bước 4: dựng 2–3 phương án, mỗi cái có giá

| Phương án | Làm gì | Ngày công | Cái giá |
|---|---|---|---|
| **A. Giữ ngày mới, cắt phạm vi** | Must (10), thay hàng chờ ảo bằng **giới hạn tốc độ đơn giản** (1 ngày), bỏ phần đánh bóng của mã giảm giá (chỉ hỗ trợ đúng một loại mã đã in, tiết kiệm 1 ngày) | 10 | Không có dự phòng. Khi quá tải, khách nhận thông báo "thử lại sau" thay vì xếp hàng có thứ tự. Email chữ thường |
| **B. Lùi ngày 3 ngày làm việc** | Must (10) + hàng chờ ảo (5) + 1 ngày dự phòng; năng lực thành 2 người × 8 ngày | 16 | Lệch ngày đối thủ ít hơn kế hoạch cũ, nhưng marketing phải sửa thông báo |
| **C. Giữ ngày mới, giữ nguyên phạm vi** | Tất cả 19 ngày công trong 10 | — | **Không khả thi** nếu không cắt chất lượng. Không đề xuất |

Để ý phương án C được **ghi ra** và **gạch đi có lý do**. Nếu không ghi, sẽ có người hỏi "sao không làm hết?", và bạn phải giải thích lại từ đầu.

### 4.5. Bước 5: gửi khuyến nghị bằng văn bản

Phiên bản **tệ**:

> **Bạn:** Chị ơi không kịp đâu, nhiều việc lắm, phải bỏ bớt thôi.

Phiên bản **tốt** (gửi trước 4 giờ như đã hẹn):

> **Bạn:** Chị Mai, em gửi phương án cho flash sale thứ Hai tuần sau.
>
> **Tóm tắt:** kịp nếu cắt phạm vi theo phương án A. Em khuyến nghị A.
>
> **Con số:** việc còn lại 19 ngày công, nhóm có 10 ngày công đến thứ Hai.
>
> **Phương án A (khuyến nghị):** giữ ngày. Làm đủ: không bán trùng, load test, alert, mã giảm giá đã in trên poster. Thay hàng chờ ảo bằng giới hạn tốc độ: lúc quá tải, khách thấy "đông quá, vui lòng thử lại sau vài giây" thay vì xếp hàng. Email xác nhận giữ dạng chữ thường, bản đẹp làm tuần sau.
> *Rủi ro:* không còn ngày dự phòng. Nếu load test phát hiện lỗi lớn, em báo chị ngay trong ngày để quyết định tiếp.
>
> **Phương án B:** lùi 3 ngày làm việc, có thêm hàng chờ ảo và 1 ngày dự phòng.
>
> **Em không đề xuất** giữ ngày mà làm hết: chỉ làm được nếu bỏ load test, mà bỏ load test thì không biết trước được chuyện bán trùng.
>
> Chị chọn giúp em trước 10 giờ sáng mai để bọn em bắt đầu nhé.

Cấu trúc của tin nhắn này: **kết luận trước** (BLUF, xem [G10.01](01-viet-tai-lieu.md)) → con số → phương án có giá → điều không đề xuất kèm lý do → **hạn chót cho quyết định**.

### 4.6. Bước 6: ghi lại thỏa thuận

> **Mai:** Chị chọn A. Chị báo marketing về thông báo "thử lại sau".
> **Bạn:** Dạ em ghi vào issue flash sale: chốt phương án A, hàng chờ ảo và email HTML dời sang sprint sau.

Ghi lại ở chỗ **lưu được và tìm lại được** (issue, PR, email), không chỉ trong cuộc gọi. Ba tuần sau, khi có người hỏi "sao không có hàng chờ ảo?", câu trả lời có sẵn kèm ngày và người quyết định.

### 4.7. Nếu PM vẫn muốn cắt chất lượng?

> **Mai:** Hay bỏ load test đi em, chị thấy hệ thống đang chạy ổn mà.
>
> ❌ **Bạn:** Dạ vâng. *(rồi lo lắng cả tuần)*
>
> ✅ **Bạn:** Em hiểu chị muốn có thêm thời gian. Nhưng "đang chạy ổn" là với vài chục người mỗi phút; flash sale dự kiến 1.000 yêu cầu mỗi giây. Lỗi bán trùng chỉ lộ ra khi nhiều người tranh cùng một ghế, và load test là cách duy nhất thấy nó trước khi khách thấy. Nếu bán trùng thì mỗi ghế là một lần hoàn tiền và một khách giận. Nếu chị vẫn muốn bỏ, em cần chị xác nhận bằng văn bản là mình chấp nhận rủi ro này, và em sẽ báo anh Tuấn (tech lead) biết.

Bạn không từ chối thẳng; bạn **dịch rủi ro kỹ thuật sang hậu quả nghiệp vụ**, và đưa quyết định chấp nhận rủi ro về đúng người có thẩm quyền, công khai. Trong thực tế, khi phải viết rủi ro ra giấy, hầu hết mọi người sẽ đổi ý.

> ✅ **Tự kiểm tra 4:** vì sao phương án C (giữ ngày, giữ phạm vi) vẫn được ghi trong tin nhắn dù bạn không đề xuất nó?
> <details><summary>Đáp án</summary>Vì đó là điều người đọc sẽ nghĩ tới đầu tiên ("sao không làm hết?"). Ghi nó ra kèm lý do loại (phải bỏ load test) trả lời trước câu hỏi đó, cho thấy bạn đã cân nhắc, và làm rõ cái giá thật sự của nó là rủi ro chất lượng. Nếu không ghi, PM có thể tự chọn nó mà không biết giá.</details>

---

## 5. Cập nhật tiến độ: 30 giây để biết tình hình

### 5.1. Người đọc cập nhật tiến độ cần gì?

Người quản lý không cần biết bạn đã đổi mấy dòng code. Họ cần ba câu trả lời: **Có đúng hạn không? Có rủi ro gì? Cần tôi làm gì không?**

### 5.2. Phiên bản tệ

> Hôm nay em fix mấy cái bug liên quan tới heap, refactor lại class Hold, đọc thêm tài liệu về PriorityQueue, chiều họp, mai làm tiếp ạ.

Đọc xong, người quản lý vẫn không biết: SEAT-03 có kịp không?

### 5.3. Phiên bản tốt

```
SEAT-03 (giữ ghế có TTL) — 🟡 Có rủi ro

Xong:     min-heap theo expiresAt + expireHolds, 8 test xanh.
Tiếp:     all-or-nothing khi giữ nhiều ghế (dự kiến xong thứ Tư).
Rủi ro:   chưa chốt "hold hết hạn đúng lúc đang xác nhận" thì xử lý sao.
Cần:      quyết định nghiệp vụ cho câu hỏi trên, trước thứ Ba.
Dự kiến:  xong thứ Năm nếu có quyết định trước thứ Ba; trễ 1 ngày nếu không.
```

Dòng đầu tiên có **màu trạng thái** (🟢 đúng hạn / 🟡 có rủi ro / 🔴 trễ). Người bận chỉ cần đọc một dòng đó.

### 5.4. "Dưa hấu": xanh ngoài, đỏ trong

Báo cáo "dưa hấu" (watermelon status) là báo cáo 🟢 tuần này qua tuần khác, rồi đột nhiên 🔴 ngay trước hạn. Nó xảy ra khi người báo cáo ngại báo tin xấu, hoặc tự tin "mai sẽ đuổi kịp".

So sánh hai cách báo cùng một sự trễ:

| | Báo thứ Hai: "có thể trễ 2 ngày vì X" | Báo thứ Sáu: "trễ rồi" |
|---|---|---|
| Lựa chọn còn lại | Cắt phạm vi, đổi thứ tự việc, nhờ người hỗ trợ, báo khách | Không còn gì, chỉ còn chấp nhận |
| Cảm nhận của người nhận | "Bạn này kiểm soát được việc" | "Sao giờ mới nói?" |

**Quy tắc:** ngay khi xác suất trễ đáng kể, hãy báo, kèm nguyên nhân và phương án. Báo sớm một rủi ro mà cuối cùng không xảy ra gần như không tốn gì. Báo muộn một sự trễ có thật thì rất tốn.

### 5.5. "Xong" nghĩa là gì?

"Xong" phải có nghĩa là **đạt Definition of Done** (đã merge qua PR, CI xanh, có test, đã cập nhật tài liệu nếu cần; xem backlog mục 3), không phải "code chạy trên máy em". Nói "xong 90%" là một tín hiệu nguy hiểm: 10% cuối (test biên, review, sửa theo review) thường tốn thời gian không kém 90% đầu.

---

## 6. Nói "không" (và "chưa")

### 6.1. Ba mẫu câu

| Mẫu | Dùng khi | Ví dụ |
|---|---|---|
| **"Có, nếu..."** | Làm được với điều kiện | "Có, nếu dời SEAT-05 sang sprint sau." |
| **"Chưa phải bây giờ, nhưng..."** | Việc đúng nhưng sai thời điểm | "Chưa ở M0, nhưng hợp với M7, em ghi vào backlog." |
| **"Không, vì..."** | Vi phạm nguyên tắc không đánh đổi | "Không tắt kiểm tra idempotency, vì sẽ tạo booking trùng." |

### 6.2. Tình huống 1: yêu cầu sai thời điểm

> **PO:** Thêm đăng nhập bằng Google vào bản CLI M0 được không em?
>
> ❌ **Bạn:** Không được đâu anh, CLI làm sao đăng nhập Google.
>
> ✅ **Bạn:** Đăng nhập Google dùng OAuth, cần chuyển hướng qua trình duyệt, nên hợp với bản web có REST API hơn. Em đề xuất đưa vào M7 cùng phần bảo mật. Nếu anh cần phân biệt khách hàng ngay ở M0 thì CLI chỉ cần nhận mã khách hàng qua tham số (như `--user u1` trong lệnh hàng chờ của SEAT-07), đủ cho mục đích thử nghiệm. Anh thấy vậy được không?

Câu trả lời tốt: giải thích **vì sao** ngắn gọn, đưa **thời điểm phù hợp**, và đưa **giải pháp tạm** cho nhu cầu thật đằng sau yêu cầu.

### 6.3. Tình huống 2: bị yêu cầu cắt test

> **Tech lead:** Mai demo rồi, PR này bỏ test cho nhanh đi em.
>
> ❌ **Bạn:** Dạ. *(xóa test, merge)*
>
> ✅ **Bạn:** Em hiểu là demo gấp. Phần test của PR này còn khoảng 1 tiếng. Em đề xuất: em merge phần code demo cần trước, có test cho đường chính (happy path), còn test biên em mở issue và làm ngay sau demo. Như vậy CI vẫn xanh mà demo vẫn kịp. Anh thấy ổn không?

Bạn không đối đầu "test là bắt buộc!". Bạn tìm phương án **giữ được cả hai mục tiêu**, và biến phần nợ thành một issue có tên (xem [G10.03](03-trade-off-tech-debt.md)).

### 6.4. Tình huống 3: bị gián đoạn khi đang tập trung

> **Đồng nghiệp:** Rảnh không, xem giúp mình cái lỗi này với?
>
> ❌ **Bạn:** *(bỏ dở việc, xem 45 phút, quên mất mình đang làm gì)*
>
> ✅ **Bạn:** Mình đang dở một đoạn khó, 3 giờ chiều mình qua được không? Nếu gấp thì gửi trước log lỗi và bạn đã thử những gì, mình xem nhanh.

"Không" ở đây là "không phải bây giờ", kèm **một thời điểm cụ thể**.

---

## 7. Đặt câu hỏi tốt

### 7.1. Câu hỏi tệ

> Code em bị lỗi, anh xem giúp với.

Người được hỏi phải hỏi lại ít nhất ba lượt: lỗi gì? ở đâu? đã thử gì? Mỗi lượt có thể mất vài giờ nếu hai người khác múi giờ hoặc đang bận.

Một biến thể khác: tin nhắn chỉ có "Anh ơi" rồi chờ. Người nhận phải trả lời "ừ?" rồi lại chờ bạn gõ câu hỏi. Trang nohello.net giải thích rõ vì sao điều này tốn thời gian cả hai bên.

### 7.2. Câu hỏi tốt: năm phần

```
[Bối cảnh]    Em đang làm SEAT-03, nhánh feat/SEAT-03-hold-seat-ttl.
[Mục tiêu]    Test expireHolds_returnsInExpiryOrder phải trả về hold hết hạn sớm trước.
[Thực tế]     Nó trả về ngược thứ tự (log đính kèm bên dưới).
[Đã thử]      In heap sau mỗi lần offer: thứ tự trong mảng đúng là min-heap.
              Đọc lại Comparator: đang so sánh theo createdAt.
[Câu hỏi]     Em nghi Comparator dùng nhầm trường. Anh xem giúp hướng nghi ngờ
              này có đúng không, hay còn chỗ nào khác em nên xem?
```

Câu hỏi tốt **tự đủ nghĩa**: người nhận trả lời được trong một lượt. Thêm một lợi ích bất ngờ: rất nhiều khi, đang viết đến mục "Đã thử" thì bạn tự nhận ra lỗi. Đó là hiệu ứng "con vịt cao su" (rubber duck debugging): giải thích vấn đề cho người khác (kể cả một con vịt đồ chơi) buộc bạn nhìn lại từng bước.

### 7.3. Bẫy "vấn đề XY"

**Vấn đề XY** (xyproblem.info): bạn muốn giải quyết X, tự nghĩ ra giải pháp Y, kẹt ở Y, rồi đi hỏi về Y mà không nhắc X.

> ❌ "Làm sao để `PriorityQueue` sắp xếp lại khi mình đổi `expiresAt` của một phần tử?"
>
> (X thật sự: muốn **gia hạn** một lượt giữ ghế. Y: sửa khóa của phần tử đang ở trong heap, việc mà heap không hỗ trợ.)
>
> ✅ "Em cần gia hạn một lượt giữ ghế thêm 5 phút. Em định sửa `expiresAt` trực tiếp nhưng heap không tự sắp lại. Có cách nào tốt hơn không?"

Câu thứ hai cho phép người trả lời gợi ý một hướng khác hẳn (đánh dấu lượt cũ là rác rồi thêm mục mới, như bài [G0.09](../gd0-nen-tang/09-heap.md) mô tả), thay vì giúp bạn đào sâu hơn vào một hướng sai.

### 7.4. Khi nào nên hỏi?

Quy tắc thường dùng: **tự tìm hiểu có giới hạn thời gian** (ví dụ 30–60 phút cho một lỗi), ghi lại những gì đã thử, hết thời gian thì hỏi. Hỏi quá sớm thì bạn mất cơ hội học. Hỏi quá muộn thì bạn mất cả ngày cho một việc người khác chỉ cần 5 phút để chỉ ra. Người mới hay mắc lỗi thứ hai hơn, vì ngại làm phiền.

---

## 8. Bất đồng kỹ thuật

### 8.1. Phiên bản tệ

> **Nam:** Mình nghĩ CONC-02 nên dùng khóa mịn theo ghế.
> **Bạn:** Khóa mịn phức tạp lắm, mình thấy khóa thô là đủ rồi.
> **Nam:** Nhưng khóa thô chậm.
> **Bạn:** Chậm gì đâu.

Hai bên trao đổi **ý kiến**, không trao đổi **bằng chứng**. Cuộc nói chuyện có thể kéo dài mãi.

### 8.2. Phiên bản tốt

> **Bạn:** Mình thống nhất tiêu chí trước nhé: (1) phải đúng, không bán trùng; (2) M0 là CLI, mục tiêu thông lượng chưa có con số cụ thể; (3) dễ review. Theo ba tiêu chí đó mình nghiêng về khóa thô. Bạn thấy tiêu chí nào mình đang bỏ sót?
> **Nam:** Tiêu chí (2): M8 sẽ có 1.000 yêu cầu mỗi giây, mình không muốn viết lại.
> **Bạn:** Hợp lý. Vậy mình đo cả hai ở 100 luồng như CONC-02 yêu cầu, ghi vào ADR-0003, và ghi điều kiện xem lại: "khi đo ở M8 không đạt mục tiêu thông lượng thì chuyển sang khóa mịn". Được không?

Ba điều làm cuộc trao đổi này tốt: thống nhất **tiêu chí** trước khi so phương án; **mời phản biện** ("tiêu chí nào mình bỏ sót?"); chốt bằng **dữ liệu sẽ đo** và **điều kiện xem lại**.

### 8.3. Disagree and commit

Khi nhóm đã quyết (hoặc người có thẩm quyền đã quyết), dù bạn không đồng ý, hãy **làm hết sức theo quyết định đó**. Bạn đã nói rõ ý kiến, và ý kiến đó được ghi trong ADR ở mục "phương án đã cân nhắc". Nếu sau này dữ liệu chứng minh bạn đúng, ADR cho phép xem lại một cách bình tĩnh, có căn cứ. Điều tệ nhất là đồng ý ngoài miệng rồi làm nửa vời để chứng minh mình đúng.

---

## 9. Giao tiếp bất đồng bộ và cuộc họp

- **Tin nhắn tự đủ nghĩa:** người đọc hiểu mà không phải hỏi lại (mục 7.2).
- **Quyết định ở nơi lưu được:** issue, PR, ADR, không chỉ trong cuộc gọi.
- **Tóm tắt sau mỗi cuộc họp**, gửi trong vòng một giờ:

```
Họp chuẩn bị flash sale — thứ Hai
Quyết định:
  - Chốt phương án A (giữ ngày, cắt phạm vi). Người quyết: chị Mai.
Việc cần làm:
  - Load test kịch bản flash sale — Nam — xong thứ Tư.
  - Giới hạn tốc độ thay hàng chờ ảo — Bạn — xong thứ Ba.
  - Báo marketing về thông báo "thử lại sau" — chị Mai — hôm nay.
Câu hỏi còn mở:
  - Ngưỡng giới hạn tốc độ: cần số liệu từ load test (Nam báo thứ Tư).
```

Mỗi việc có **người làm** và **hạn**. Việc không có tên người là việc không ai làm.

### 9.1. Nói với người không làm kỹ thuật

Nói theo **tác động**, không theo **cơ chế**:

| Nói theo cơ chế | Nói theo tác động |
|---|---|
| "Cần thêm index cho bảng events" | "Trang tìm sự kiện đang mất 4 giây; sửa xong còn dưới nửa giây" |
| "Có race condition ở check-then-act" | "Hai khách bấm mua cùng lúc có thể cùng mua được một ghế" |
| "Cần refactor module pricing" | "Mỗi chương trình giảm giá mới đang tốn 3 ngày; sửa xong còn 1 ngày" |

Các con số trong bảng là ví dụ; khi nói thật, dùng số bạn đo được.

---

## 10. Luyện tập

Viết câu trả lời vào file nháp ngoài repo. Không có đáp án "duy nhất đúng"; hãy đối chiếu với **checklist** của từng bài.

### Bài 1: Viết lại cập nhật tiến độ (15 phút)

Viết lại theo mẫu mục 5.3:

> "Tuần này em làm SEAT-05, viết sliding window rồi, đang sửa mấy chỗ, chắc tuần sau xong, có một số trường hợp chưa rõ."

**Checklist:** có màu trạng thái ở dòng đầu; "xong" ghi rõ đã đạt tới đâu; "rủi ro" chỉ ra trường hợp nào chưa rõ; "cần" chỉ ra ai phải làm gì; dự kiến có điều kiện.

<details>
<summary>🔑 Lời giải mẫu</summary>

```
SEAT-05 (gợi ý N ghế liền nhau) — 🟡 Có rủi ro

Xong:     sliding window trên từng hàng, O(rows × cols); test N = 1 và hàng kín xanh.
Tiếp:     hàm tính điểm "gần trung tâm"; test N = số cột, ghế trống rải rác.
Rủi ro:   chưa rõ "gần trung tâm" ưu tiên hàng đầu hay ưu tiên giữa hàng khi xung đột.
Cần:      chốt định nghĩa "tốt nhất" (tự quyết và ghi vào PR vì đang làm một mình).
Dự kiến:  thứ Tư tuần sau nếu chốt định nghĩa trong hôm nay.
```

</details>

### Bài 2: Đàm phán khi deadline dời (40 phút)

Dùng dữ liệu mục 4.1, nhưng giả sử chị Mai trả lời câu hỏi (3) ở mục 3.2 là: *"Mã giảm giá chưa quảng cáo, bỏ được."* Tính lại Must, dựng 2 phương án, viết tin nhắn khuyến nghị.

**Checklist:** có phép tính năng lực; Must được tính lại đúng; mỗi phương án có cái giá; có dòng "không đề xuất" kèm lý do; có hạn chót cho quyết định.

<details>
<summary>🔑 Lời giải mẫu</summary>

Must mới = giữ ghế (3) + load test (3) + alert (1) = **7 ngày công**. Năng lực 10, còn **3 ngày công**.

- **Phương án A:** Must (7) + giới hạn tốc độ thay hàng chờ ảo (1) + **2 ngày dự phòng** = 10. Giá: khách thấy "thử lại sau" khi quá tải; email chữ thường; không có mã giảm giá.
- **Phương án B:** Must (7) + hàng chờ ảo **bản tối thiểu**. Hàng chờ ảo ước lượng 5 ngày; bản tối thiểu chỉ có thể làm được nếu ước lượng lại được xuống 3 ngày, khi đó không còn dự phòng. Giá: rủi ro trễ cao, vì hàng chờ ảo là việc chưa từng làm, ước lượng kém chắc chắn nhất.
- **Khuyến nghị A**, vì 2 ngày dự phòng quan trọng khi load test có thể phát hiện lỗi.
- **Không đề xuất** làm đủ hàng chờ ảo (5 ngày) trong 3 ngày còn lại: chỉ làm được nếu bỏ load test.

Tin nhắn mở đầu: "Chị Mai, tóm tắt: kịp, có 2 ngày dự phòng nếu theo phương án A. Em khuyến nghị A..." rồi đi theo cấu trúc mục 4.5.

</details>

### Bài 3: Nói không (20 phút)

Viết câu trả lời cho ba yêu cầu, mỗi câu dùng một mẫu khác nhau ở mục 6.1:

1. "Em thêm luôn tính năng xuất vé ra PDF vào M0 nhé."
2. "Tắt Checkstyle trong CI đi, nó báo lỗi format phiền quá."
3. "Em làm giúp anh story này cuối tuần được không?" (bạn đã có kế hoạch cá nhân)

<details>
<summary>🔑 Gợi ý hướng trả lời</summary>

1. **"Chưa phải bây giờ, nhưng..."**: M0 ngoài phạm vi có giao diện, xuất PDF hợp với M3+ khi có web; nhu cầu thật (khách có bằng chứng vé) ở M0 có thể thỏa bằng in mã vé ra màn hình. Ghi vào backlog.
2. **"Không, vì..." kèm phương án**: Checkstyle là một lớp của Definition of Done; tắt nó thì lỗi format tràn vào `main`. Phương án: chạy `./mvnw spotless:apply` trước khi commit để tự sửa format; nếu có luật Checkstyle thật sự vô lý thì mở issue đề xuất nới luật đó, có lý do.
3. **"Không phải lúc này" + phương án**: "Cuối tuần này em có việc riêng rồi. Sáng thứ Hai em ưu tiên story này đầu tiên được không ạ? Nếu thật sự gấp, mình xem có phần nào tách nhỏ để em làm trước trong chiều nay."

</details>

### Bài 4: Viết lại câu hỏi (15 phút)

Viết lại theo năm phần ở mục 7.2:

> "Sao `./mvnw verify` của em fail vậy anh?"

Giả sử: bạn đang làm DOM-03, lỗi do Spotless báo format sai ở `SeatTransitionTest.java`, bạn đã thử chạy lại hai lần.

<details>
<summary>🔑 Lời giải mẫu</summary>

```
Bối cảnh:  Em đang làm DOM-03, nhánh test/DOM-03-transition-matrix.
Mục tiêu:  ./mvnw verify xanh trước khi mở PR.
Thực tế:   Build dừng ở bước kiểm tra format, Spotless báo SeatTransitionTest.java
           sai định dạng (đoạn lỗi đính kèm).
Đã thử:    Chạy lại verify hai lần, vẫn lỗi.
Câu hỏi:   Em nên tự sửa tay theo google-java-format, hay có lệnh tự format?
```

Viết đến đây, bạn có thể tự tìm ra câu trả lời trong bảng "Lệnh thường dùng" của README: `./mvnw spotless:apply`. Đây chính là hiệu ứng con vịt cao su.

</details>

---

## 11. Áp dụng vào TicketHub (khi làm một mình)

Bạn không có PM, nhưng vẫn có **các tình huống y hệt**, chỉ là người đối diện chính là bạn.

**Cập nhật tiến độ:** mỗi cuối tuần, viết một comment theo mẫu mục 5.3 vào issue đang làm, hoặc vào một issue "nhật ký sprint". Sau 8 tuần M0, bạn có một nhật ký thật để viết retro ở DOC-04 và để kể trong phỏng vấn.

**Đàm phán phạm vi với chính mình:** backlog M0 đã có sẵn công cụ:
- Ưu tiên `P0`/`P1`/`P2` chính là MoSCoW thu gọn.
- Sprint 4 ghi "(SEAT-08, SEAT-09 nếu còn thời gian)": đó là phạm vi "Could" đã được thỏa thuận trước.
- Mục 8 "Rủi ro" của backlog có dòng "Làm quá kỹ (over-engineering)", cách giảm: "chỉ làm đủ acceptance criteria; ý tưởng thêm ghi vào backlog". Đây chính là "nói chưa với chính mình".

Khi một sprint có nguy cơ trễ, làm đúng các bước ở mục 4: liệt kê việc còn lại với ước lượng, tính năng lực còn lại, phân loại, chọn phương án, và **ghi quyết định vào issue** (ví dụ: "dời SEAT-06 sang Sprint 4 vì CONC-02 vượt ước lượng 3 SP").

**Đặt câu hỏi:** khi hỏi trên diễn đàn, nhóm học, hay hỏi AI ([G10.04](04-ai-coding-tools.md)), dùng cấu trúc năm phần. Câu hỏi có bối cảnh nhận được câu trả lời tốt hơn hẳn, từ người lẫn từ máy.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Trả lời "kịp" ngay khi deadline đổi | Hứa khi chưa tính; thường phải cắt chất lượng ngầm | Hẹn giờ trả lời, tính lại, đưa phương án |
| Trả lời "không kịp" rồi dừng | Không cho người quyết định thông tin gì | "Có, nếu...", kèm 2–3 phương án có giá |
| Cắt test hay load test mà không báo | Giấu rủi ro khỏi người có quyền quyết định | Đưa rủi ro ra công khai, xin quyết định bằng văn bản |
| Cập nhật tiến độ kể lể việc đã làm | Người đọc không biết có đúng hạn không | Màu trạng thái, xong/tiếp/rủi ro/cần/dự kiến |
| Báo cáo dưa hấu, xanh đến phút cuối | Mất hết lựa chọn khi phát hiện | Báo rủi ro ngay khi xác suất trễ đáng kể |
| "Anh ơi" rồi chờ; "code lỗi, xem giúp" | Tốn nhiều lượt hỏi lại | Câu hỏi năm phần, tự đủ nghĩa |
| Hỏi về giải pháp Y, giấu mục tiêu X | Người trả lời giúp bạn đào sâu vào hướng sai | Nêu cả mục tiêu thật |
| Tranh luận bằng ý kiến | Không hội tụ | Thống nhất tiêu chí, đưa dữ liệu, ghi điều kiện xem lại |
| Quyết định trong cuộc gọi, không ghi lại | "Tôi tưởng là..." ba tuần sau | Tóm tắt có người làm, có hạn; ghi vào issue |

---

## 13. Câu hỏi phỏng vấn (hành vi)

Câu hỏi về giao tiếp thường là **câu hỏi hành vi** ("Hãy kể về một lần..."). Trả lời theo cấu trúc **STAR**: **S**ituation (tình huống), **T**ask (nhiệm vụ của bạn), **A**ction (bạn đã làm gì, cụ thể), **R**esult (kết quả, có số nếu được). Phần Action nên chiếm nhiều nhất, và dùng "tôi" thay vì "chúng tôi" để người phỏng vấn biết phần đóng góp của bạn.

<details>
<summary><b>Q1.</b> Kể về một lần deadline bị rút ngắn. Bạn đã làm gì?</summary>

Khung trả lời: **S** deadline rút từ 10 xuống 5 ngày làm việc. **T** tôi cần đề xuất cách vẫn ra mắt an toàn. **A** tôi hỏi PM tiêu chí thành công tối thiểu; tính lại năng lực (19 ngày công việc, 10 ngày công năng lực); phân loại MoSCoW; gửi 2 phương án có giá kèm khuyến nghị, và nói rõ không đề xuất bỏ load test vì sao; ghi quyết định vào issue. **R** ra mắt đúng ngày, không bán trùng ghế; hai tính năng dời sang sprint sau như đã thỏa thuận. Nếu chưa có kinh nghiệm đi làm, dùng tình huống thật từ việc quản lý backlog TicketHub của chính bạn.

</details>

<details>
<summary><b>Q2.</b> Bạn làm gì khi biết mình sẽ trễ hạn?</summary>

Báo ngay khi xác suất trễ đáng kể, không đợi đến hạn. Báo kèm: nguyên nhân, mức trễ ước tính, các phương án (cắt phạm vi, đổi thứ tự, nhờ hỗ trợ) và khuyến nghị của mình. Lý do: báo sớm giữ được lựa chọn cho người quyết định; báo muộn chỉ còn lại việc chấp nhận.

</details>

<details>
<summary><b>Q3.</b> Kể về một lần bạn bất đồng với đồng nghiệp hoặc cấp trên về kỹ thuật.</summary>

Điểm người phỏng vấn tìm: bạn tách **vấn đề** khỏi **con người**; bạn đề xuất **tiêu chí** và **dữ liệu** (đo, thử nghiệm nhỏ) thay vì tranh cãi; bạn **lắng nghe** và có thể đổi ý khi có bằng chứng; và khi quyết định đã chốt khác ý mình, bạn **disagree and commit**, có ghi lại để xem xét sau. Tránh câu chuyện mà kết thúc là "và cuối cùng tôi đúng".

</details>

<details>
<summary><b>Q4.</b> Bạn làm gì khi nhận một yêu cầu mơ hồ?</summary>

Hỏi mục đích ("để làm gì?", "thành công trông thế nào?"), hỏi trường hợp biên, nhắc lại bằng lời của mình ("em hiểu đúng chưa?"), rồi viết thành acceptance criteria và xác nhận trước khi làm ([G2.03](../gd2-quy-trinh/03-yeu-cau.md)). Nếu vẫn còn điểm chưa chắc, làm phần chắc chắn trước và nêu rõ giả định trong PR.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt

- Lỗi giao tiếp lớn nhất là **giấu đánh đổi** khỏi người có quyền quyết định.
- Tam giác phạm vi – thời gian – nguồn lực; chất lượng không bị cắt ngầm. Thêm người vào dự án trễ thường không giúp (định luật Brooks).
- Trước khi đàm phán: hỏi mục đích, tiêu chí thành công, ràng buộc ẩn; nhắc lại bằng lời của mình.
- Đàm phán: việc còn lại + ước lượng → năng lực → MoSCoW → 2–3 phương án có giá → khuyến nghị bằng văn bản → ghi thỏa thuận.
- Cập nhật tiến độ: màu trạng thái, xong, tiếp, rủi ro, cần gì, dự kiến. Báo tin xấu sớm.
- Nói không: "có, nếu", "chưa phải bây giờ, nhưng", "không, vì".
- Câu hỏi tốt: bối cảnh, mục tiêu, thực tế, đã thử, câu hỏi cụ thể. Cẩn thận vấn đề XY.

### 14.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Ba cạnh của tam giác dự án? | Phạm vi, thời gian, nguồn lực (chất lượng ở giữa) |
| Định luật Brooks? | Thêm người vào dự án phần mềm đang trễ làm nó trễ hơn |
| MoSCoW là gì? | Must, Should, Could, Won't |
| Ba câu người quản lý cần từ cập nhật tiến độ? | Đúng hạn không, rủi ro gì, cần tôi làm gì |
| Báo cáo "dưa hấu"? | Xanh bên ngoài, đỏ bên trong: báo đúng hạn đến phút chót rồi trễ |
| Năm phần của câu hỏi tốt? | Bối cảnh, mục tiêu, thực tế, đã thử, câu hỏi |
| Vấn đề XY? | Hỏi về giải pháp Y tự nghĩ ra, giấu mục tiêu thật X |
| STAR? | Situation, Task, Action, Result |

### 14.3. Tự giải thích (Feynman)

Giải thích cho một người bạn không làm phần mềm: **"Vì sao kỹ sư giỏi không trả lời 'kịp' ngay khi sếp hỏi?"** Nếu bạn dùng được ví dụ người thợ sửa nhà và nói được ý "đưa lựa chọn có giá cho người quyết định", bạn đã hiểu.

## Đọc thêm

- Frederick P. Brooks Jr., *The Mythical Man-Month* (1975, bản kỷ niệm 1995), chương 2 "The Mythical Man-Month": nguồn gốc định luật Brooks.
- Kerry Patterson và cộng sự, *Crucial Conversations*: cách nói chuyện khi bất đồng và rủi ro cao.
- Tanya Reilly, *The Staff Engineer's Path* (O'Reilly 2022): các chương về ảnh hưởng và giao tiếp của kỹ sư nhiều kinh nghiệm.
- Julia Evans, "How to ask good questions" (jvns.ca): cách đặt câu hỏi kỹ thuật.
- Eric S. Raymond, "How To Ask Questions The Smart Way" (catb.org): bài kinh điển, giọng văn gay gắt nhưng nhiều ý đúng.
- xyproblem.info và nohello.net: hai trang ngắn, đọc trong 5 phút.
