# G7.04 — SLI, SLO, SLA và error budget

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M6) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1 giờ · Áp dụng M6: 1 buổi (viết `docs/slo.md` + cảnh báo) |
| **Cần biết trước** | [G7.02 Metrics](02-metrics-tracing.md) (histogram, PromQL, `rate`) · [G7.03 Alerting](03-health-alerting.md) (triệu chứng, `for`, page/ticket) · [G2.03 Yêu cầu](../gd2-quy-trinh/03-yeu-cau.md) (yêu cầu phi chức năng) |
| **Dùng cho** | **M6** SLO cho API đặt vé (đầu ra bắt buộc của GĐ7) · [G7.05](05-su-co-postmortem.md) đo mức nghiêm trọng của sự cố · M8 so kết quả load test với SLO |
| **Roadmap** | GĐ7 — SLI / SLO / SLA, error budget |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Phân biệt** SLI, SLO, SLA và giải thích vì sao SLA luôn lỏng hơn SLO.
2. **Định nghĩa** một SLI tốt cho TicketHub dưới dạng "sự kiện tốt / sự kiện hợp lệ", chỉ rõ đo ở đâu và loại trừ gì.
3. **Tính** thời gian hỏng cho phép và error budget bằng số thật, cả theo thời gian lẫn theo số request.
4. **Giải thích** vì sao một đợt flash sale hỏng 10 phút có thể đốt hết budget cả tháng.
5. **Tính** burn rate, ngưỡng tỉ lệ lỗi tương ứng, và **viết** cảnh báo burn rate nhiều cửa sổ.
6. **Viết** một error budget policy để cả đội biết làm gì khi budget cạn.

## Bản đồ bài học

```
 1. Bài toán: "phải chạy 100%" ──► 2. SLI ──► 3. SLO ──► 4. SLA
                                                           │
 7. Burn rate & cảnh báo ◄── 6. Error budget policy ◄── 5. Error budget
       │
       ▼
 8. Công cụ ──► 9. Luyện tập ──► 10. Áp dụng M6 ──► 11. Sai lầm ──► 12. Phỏng vấn ──► 13. Ôn tập
```

---

## 1. Bài toán: "hệ thống phải chạy 100%"

### 1.1. Tình huống

Sau lần Rock Night bị chậm ([G7.02](02-metrics-tracing.md)), người tổ chức sự kiện nói: *"Từ giờ TicketHub phải chạy 100%, không được lỗi lần nào."* Đồng thời họ muốn thêm tính năng chọn ghế bằng sơ đồ 3D trước đợt mở bán tháng sau.

Hai yêu cầu đó giằng co nhau. Mỗi lần deploy tính năng mới là một lần có thể làm hỏng thứ gì đó. Câu hỏi thực tế của đội: **"Tuần này có được deploy không?"** Không có con số nào để trả lời, nên mọi cuộc họp thành tranh luận cảm tính: người muốn làm nhanh, người muốn an toàn.

### 1.2. Vì sao "100%" là mục tiêu sai

- **Không đạt được.** Mạng của khách chập chờn, nhà mạng có sự cố, cổng thanh toán bảo trì. Dù TicketHub hoàn hảo, khách vẫn có lúc nhận lỗi.
- **Không ai cảm nhận được sự khác biệt** giữa 99,99% và 100%: điện thoại và Wi-Fi của khách còn kém tin cậy hơn thế nhiều.
- **Mỗi số 9 thêm vào đắt hơn rất nhiều.** Từ 99% lên 99,9%: cần nhiều instance, deploy không gián đoạn, cảnh báo tốt. Lên 99,99%: nhiều vùng địa lý, trực 24/7, gần như không được deploy vội. Chi phí tăng gấp bội trong khi giá trị cho khách tăng rất ít.
- **Tê liệt việc thay đổi.** Nếu mục tiêu là không bao giờ lỗi, cách an toàn nhất là **không bao giờ deploy**. Sản phẩm ngừng phát triển.

### 1.3. Ý tưởng then chốt

Thay vì hỏi "có lỗi không", hãy hỏi **"đáng tin cậy bao nhiêu là đủ để khách hài lòng"**, viết nó thành **một con số đo được**, rồi coi phần còn lại (giữa con số đó và 100%) là **ngân sách được phép tiêu** cho việc thay đổi. Ba khái niệm SLI, SLO và error budget làm đúng việc đó.

---

## 2. SLI: thước đo

### 2.1. Ví dụ đời thường: xe buýt đúng giờ

Công ty xe buýt muốn biết dịch vụ "tốt" không. Họ không đo "động cơ có nóng không" (đó là nguyên nhân). Họ đo điều **hành khách cảm nhận**: *tỉ lệ chuyến xe đến trạm trễ không quá 3 phút*. Tháng này 9.420 / 10.000 chuyến đạt, tức **94,2%**. Con số đó là một SLI.

### 2.2. Định nghĩa

**SLI** (Service Level Indicator) là một **tỉ lệ**:

```
          số sự kiện TỐT
SLI  =  ───────────────────  × 100%
         số sự kiện HỢP LỆ
```

Viết dưới dạng tỉ lệ (thay vì "độ trễ trung bình", "số lỗi") có ba lợi ích: luôn nằm trong 0–100%, so sánh được giữa các dịch vụ, và dẫn thẳng tới error budget ở mục 5.

Một SLI đầy đủ phải nói rõ bốn điều:

| Thành phần | Câu hỏi |
|---|---|
| **Sự kiện hợp lệ** | Đếm cái gì? Loại trừ cái gì? |
| **Sự kiện tốt** | Thế nào là tốt? |
| **Đo ở đâu** | Ở load balancer, trong ứng dụng, hay từ phía khách? |
| **Khoảng thời gian** | Trong bao lâu? (thuộc về SLO, mục 3) |

### 2.3. Các loại SLI hay dùng

| Loại hệ thống | SLI | "Tốt" nghĩa là |
|---|---|---|
| API phục vụ request | **Availability** (khả dụng) | Request không trả lỗi phía server (5xx) |
| | **Latency** (độ trễ) | Request hoàn thành dưới ngưỡng, ví dụ 300 ms |
| Xử lý nền (worker, queue) | **Freshness** (độ tươi) | Việc được xử lý xong trong X phút |
| | **Correctness** (đúng đắn) | Kết quả đúng |
| Lưu trữ | **Durability** (bền) | Dữ liệu không bị mất |

### 2.4. SLI cho TicketHub

**`hold-availability`**: khách có giữ được ghế không.

- Hợp lệ: mọi request `POST /events/{id}/holds` tới API.
- Tốt: phản hồi **không phải 5xx**.
- **409 (ghế đã có người giữ) là tốt.** Hệ thống đã trả lời **đúng**: ghế không còn. Tương tự 400 (mã ghế sai). Nếu tính 409 là lỗi, đợt mở bán càng đông khách (càng nhiều người tranh ghế), SLI càng "tệ", dù hệ thống chạy hoàn hảo.
- Đo ở: metric HTTP của API ([G7.02](02-metrics-tracing.md)). Đo ở load balancer sẽ chính xác hơn vì bắt được cả lúc **mọi** instance chết (khi đó ứng dụng không còn ai để tự đếm lỗi), nhưng ở M6 chạy Docker Compose thì metric của API là thứ bạn có.

**`hold-latency`**: giữ ghế có nhanh không.

- Hợp lệ: request `POST /events/{id}/holds` không phải 5xx (request lỗi đã được tính ở SLI availability).
- Tốt: hoàn thành trong **≤ 300 ms**.
- Đo bằng bucket `le="0.3"` của histogram: **chính xác**, không nội suy, vì 0,3 giây là một cận bucket (G7.02 mục 5.5). Đây là lý do bucket phải được đặt **theo SLO**.

**`email-freshness`**: email xác nhận có đến kịp không.

- Hợp lệ: booking đã xác nhận được **ít nhất 5 phút** (booking vừa xác nhận 30 giây chưa thể đánh giá).
- Tốt: email đã gửi thành công trong vòng 5 phút sau xác nhận.

**Không phải SLO: "không ghế nào bị bán hai lần".** Đây là **bất biến** của nghiệp vụ. Mục tiêu không phải "99,9% ghế không bị bán trùng": **mọi** vi phạm là một sự cố nghiêm trọng ([G7.05](05-su-co-postmortem.md)), cần cảnh báo ngay khi xảy ra một lần.

> ✅ **Tự kiểm tra 2:** (a) Vì sao latency SLI loại request 5xx khỏi mẫu số? (b) Đề xuất "SLI = CPU trung bình < 70%" có vấn đề gì?
> <details><summary>Đáp án</summary>
>
> (a) Một request lỗi nhanh (ví dụ trả 503 trong 2 ms vì DB sập) mà được tính vào mẫu số latency thì sẽ làm SLI latency **đẹp lên** đúng lúc hệ thống hỏng. Lỗi đã được SLI availability phạt rồi; latency chỉ nên trả lời "trong các request thành công, bao nhiêu cái nhanh".
> (b) CPU là nguyên nhân, không phải trải nghiệm của khách (G7.03 mục 7). CPU 90% mà khách vẫn giữ ghế nhanh thì không có gì sai; CPU 30% mà mọi request chờ khóa DB thì khách khổ mà SLI vẫn "đạt".
> </details>

---

## 3. SLO: mục tiêu

### 3.1. Định nghĩa

**SLO** (Service Level Objective) là **mục tiêu nội bộ** cho một SLI, trong một **khoảng thời gian**:

> **99,5%** request giữ ghế không trả 5xx, tính trên **30 ngày gần nhất**.

Hai lựa chọn cho khoảng thời gian:

| | Cửa sổ trượt (rolling), ví dụ 30 hay 28 ngày gần nhất | Theo lịch (calendar), ví dụ tháng 12 |
|---|---|---|
| Ưu | Luôn phản ánh trải nghiệm gần đây; không "reset" đột ngột | Khớp với báo cáo, hợp đồng |
| Nhược | Một sự cố lớn "đi theo" bạn suốt 30 ngày | Đầu tháng budget đầy, cuối tháng có thể cạn; ngày 1 mọi thứ được xóa sạch dù khách vẫn nhớ |

Nhiều đội dùng cửa sổ trượt **28 ngày** để cửa sổ luôn có đúng 4 tuần (cùng số thứ Bảy, Chủ nhật). Bài này dùng **30 ngày** cho số tròn; mục 3.2 có cả hai.

### 3.2. Bao nhiêu số 9: thời gian hỏng cho phép

Nếu SLO tính theo thời gian (phần trăm số phút "khỏe"), mỗi mức cho phép bấy nhiêu thời gian hỏng:

| SLO | Cho phép hỏng / 30 ngày | Cho phép hỏng / 28 ngày | Cảm giác |
|---|---|---|---|
| 99% | 7 giờ 12 phút | 6 giờ 43 phút 12 giây | Một buổi tối hỏng mỗi tháng |
| 99,5% | 3 giờ 36 phút | 3 giờ 21 phút 36 giây | |
| 99,9% | 43 phút 12 giây | 40 phút 19 giây | Một lần rollback chậm là hết |
| 99,95% | 21 phút 36 giây | 20 phút 9 giây | |
| 99,99% | 4 phút 19 giây | 4 phút 1 giây | Không kịp để con người phản ứng: phải tự động hóa |

(Mình tính lại bảng này bằng code: ví dụ 99,9% của 30 ngày = 0,001 × 30 × 24 × 60 = 43,2 phút.)

Hàng cuối đáng suy nghĩ: với 99,99%, khi cảnh báo kêu, người trực mở máy, đăng nhập, đọc runbook, budget **cả tháng** đã hết. Mức đó đòi hỏi tự phát hiện và tự khắc phục, không phải con người.

### 3.3. Phụ thuộc giới hạn SLO của bạn

Luồng xác nhận booking của TicketHub phụ thuộc **tuần tự** vào API, Postgres và cổng thanh toán. Nếu mỗi thành phần hỏng **độc lập**, xác suất cả chuỗi chạy được là tích:

```
0,999 (API) × 0,9995 (Postgres) × 0,999 (cổng thanh toán) ≈ 0,9975 → 99,75%
```

Bạn không thể hứa 99,9% cho luồng thanh toán khi chỉ riêng cổng thanh toán đã là 99,9%. Muốn vượt giới hạn đó phải **thiết kế** (thử lại có idempotency, cổng thanh toán dự phòng, xác nhận bất đồng bộ), không phải "cố gắng hơn". (Phép nhân trên giả định các thành phần hỏng độc lập; thực tế chúng hay hỏng cùng lúc, ví dụ do cùng mạng, nên đây là ước lượng.)

### 3.4. Chọn SLO thế nào

1. **Bắt đầu từ mức đang đạt được.** Đo SLI vài tuần. Nếu thực tế 99,7% thì SLO 99,5% là hợp lý: đủ chặt để phát hiện xuống cấp, đủ lỏng để còn chỗ thay đổi.
2. **Hỏi người dùng cần gì.** Khách giữ ghế chờ 300 ms không thấy chậm; chờ 3 giây thì bắt đầu bấm lại.
3. **Cân với chi phí.** Mỗi số 9 thêm vào kéo theo bao nhiêu máy, bao nhiêu công sức?
4. **Ít thôi.** 2–3 SLO cho những hành trình quan trọng nhất (giữ ghế, xác nhận booking), không phải 30 SLO cho mọi endpoint.
5. **Xem lại định kỳ.** SLO không phải khắc lên đá.

---

## 4. SLA: hợp đồng

**SLA** (Service Level Agreement) là **cam kết với khách hàng** có **hậu quả** khi vi phạm, thường là hoàn tiền hoặc giảm phí. Ví dụ, TicketHub ký với một nhà tổ chức sự kiện:

> Khả dụng ≥ 99% mỗi tháng. Dưới 99%: giảm 10% phí dịch vụ tháng đó. Dưới 95%: giảm 25%.

| | SLI | SLO | SLA |
|---|---|---|---|
| Là gì | Thước đo | Mục tiêu nội bộ | Hợp đồng |
| Ai đặt | Kỹ sư | Kỹ sư + sản phẩm | Kinh doanh + pháp lý |
| Vi phạm thì | | Đội đổi ưu tiên (mục 6) | Mất tiền, mất uy tín |
| Ví dụ | 99,72% request giữ ghế không 5xx | ≥ 99,5% | ≥ 99% |

**SLA luôn lỏng hơn SLO.** SLO là hàng rào cảnh báo sớm: khi SLI tụt dưới 99,5%, đội đã hành động, nên còn khoảng đệm trước khi chạm 99% của hợp đồng. Nếu SLO bằng SLA, lần đầu tiên bạn biết có vấn đề cũng là lúc đã phải bồi thường.

TicketHub là dự án cá nhân, không có SLA thật. Bạn vẫn nên hiểu nó vì phỏng vấn hay hỏi, và vì ở công ty, SLA quyết định ngân sách cho độ tin cậy.

---

## 5. Error budget: ngân sách được phép hỏng

### 5.1. Định nghĩa

```
Error budget = 100% − SLO
```

SLO 99,5% thì error budget là **0,5%**: trong 30 ngày, được phép có 0,5% sự kiện hợp lệ là xấu. Budget có thể đếm theo **thời gian** (3 giờ 36 phút, bảng mục 3.2) hoặc theo **số request**.

Ví dụ đời thường: **hạn mức thẻ tín dụng**. Bạn được tiêu tới hạn mức; tiêu vào gì là quyền của bạn (deploy tính năng mới, nâng cấp DB, thử nghiệm). Tiêu hết thì phải dừng, trả nợ (sửa độ tin cậy) trước khi tiêu tiếp.

### 5.2. Tính bằng số thật

Giả sử trong 30 ngày, `POST /events/{id}/holds` của TicketHub nhận **3.000.000** request hợp lệ. SLO `hold-availability` = 99,5%.

```
Error budget = 0,5% × 3.000.000 = 15.000 request được phép trả 5xx trong 30 ngày
```

Từng sự cố tiêu budget thế nào:

| Ngày | Sự kiện | Request 5xx | Budget đã dùng | Còn lại |
|---|---|---|---|---|
| 3 | Deploy lỗi, rollback sau 4 phút, lúc ít khách (20 req/s, lỗi 50%) | 2.400 | 2.400 (16%) | 12.600 |
| 9 | Redis khởi động lại, lỗi lẻ tẻ 1 giờ (5 req/s, lỗi 10%) | 1.800 | 4.200 (28%) | 10.800 |
| 15 | Rock Night mở bán: **10 phút** ở 500 req/s, lỗi **8%** | **24.000** | 28.200 (**188%**) | **hết, âm 13.200** |

(Kiểm tra dòng cuối: 500 × 600 giây = 300.000 request; 8% là 24.000.)

### 5.3. Bài học từ dòng cuối: lưu lượng không đều

Nếu tính theo **thời gian**, 10 phút chỉ là 10 / 216 phút ≈ **4,6%** budget của SLO 99,5% (30 ngày). Tính theo **request**, cùng 10 phút đó tiêu **160%** budget (24.000 / 15.000). Hai cách cho hai câu chuyện rất khác nhau.

Cách nào đúng với TicketHub? Với một hệ bán vé, **đợt mở bán chính là lúc quan trọng nhất**: 300.000 lượt bấm trong 10 phút đó là 300.000 lần khách cố mua. Tính theo request phản ánh đúng **nỗi đau của khách**. Cái giá là budget có thể cạn chỉ sau một đợt mở bán tệ. Đó không phải lỗi của phương pháp: nó đang nói thật rằng tối hôm đó rất nhiều khách không mua được vé.

Một số đội tách riêng SLO cho "khung giờ mở bán" với mục tiêu chặt hơn và cảnh báo nhạy hơn. Với TicketHub M6, một SLO theo request là đủ; hãy ghi đánh đổi này vào `docs/slo.md`.

### 5.4. Vì sao error budget là ý tưởng quan trọng nhất của bài

Budget biến câu hỏi cảm tính "có nên deploy không" thành câu hỏi có số:

- **Còn nhiều budget** → được phép mạo hiểm: deploy nhanh hơn, thử nghiệm, nâng cấp hạ tầng. Một hệ thống vượt SLO quá xa (99,99% trong khi SLO 99,5%) thậm chí là dấu hiệu đội đang **quá thận trọng**, có thể đi nhanh hơn.
- **Hết budget** → ưu tiên độ tin cậy: tạm dừng tính năng không khẩn cấp, sửa nguyên nhân gốc.

Quan trọng nhất: quy tắc này được **thống nhất trước** khi có chuyện, nên lúc budget cạn không ai phải tranh cãi.

---

## 6. Error budget policy

**Error budget policy** là văn bản ngắn mà cả người làm sản phẩm lẫn kỹ sư đã đồng ý, nói rõ **làm gì** ở từng mức budget. Ví dụ cho TicketHub:

```markdown
# Error budget policy — TicketHub API

Áp dụng cho các SLO trong docs/slo.md, cửa sổ trượt 30 ngày.

| Budget còn lại | Hành động |
|---|---|
| > 50% | Bình thường. Deploy theo quy trình thường. |
| 25–50% | Mọi deploy chạm luồng giữ ghế/xác nhận phải có người thứ hai review và có kế hoạch rollback. |
| 0–25% | Chỉ deploy bản sửa lỗi và cải thiện độ tin cậy. Ưu tiên các action item từ postmortem. |
| Hết (< 0%) | Đóng băng tính năng cho tới khi budget dương trở lại. Không deploy trong 2 giờ trước một đợt mở bán lớn. |

Ngoại lệ: bản vá bảo mật luôn được deploy.
Một sự cố tiêu > 20% budget trong một lần → bắt buộc viết postmortem (G7.05).
Người quyết định khi có tranh cãi: <tên>.
```

Policy không có **hành động cụ thể** chỉ là trang trí. Policy mà không ai tuân thủ cũng vậy: lần đầu budget cạn mà vẫn deploy tính năng như thường là lần cuối policy còn ý nghĩa.

---

## 7. Burn rate và cảnh báo theo SLO

### 7.1. Vấn đề của cảnh báo ngưỡng thô

[G7.03](03-health-alerting.md) dùng "5xx > 1% trong 5 phút". Ngưỡng đó tùy tiện:

- Lỗi **0,8%** kéo dài cả tuần: không bao giờ vượt 1%, không ai được báo, nhưng SLO 99,5% bị vi phạm âm thầm (0,8% > 0,5%).
- Lỗi **1,2%** trong đúng 6 phút lúc 3 giờ sáng (rất ít khách): đánh thức người, trong khi chỉ tiêu một mẩu budget nhỏ.

Câu hỏi đúng không phải "tỉ lệ lỗi có cao không" mà là **"với tốc độ này, budget có cạn trước cuối kỳ không?"**

### 7.2. Định nghĩa burn rate

**Burn rate** (tốc độ đốt) là tỉ lệ lỗi thực tế so với tỉ lệ lỗi **được phép**:

```
              tỉ lệ lỗi quan sát được
burn rate = ──────────────────────────
                1 − SLO
```

Với SLO 99,5% (tỉ lệ lỗi được phép 0,5%):

| Tỉ lệ lỗi | Burn rate | Nếu giữ nguyên tốc độ (lưu lượng đều), budget 30 ngày cạn sau |
|---|---|---|
| 0,5% | 1 | đúng 30 ngày: vừa khít |
| 1% | 2 | 15 ngày |
| 8% | 16 | 30 / 16 ≈ 1,9 ngày |
| 100% (sập hẳn) | 200 | 3,6 giờ |

Ví dụ đời thường: xe còn nửa bình xăng, cần đi 300 km tới trạm kế. Đèn "sắp hết xăng" không nên dựa vào "kim xăng thấp" mà dựa vào "**với mức hao hiện tại, có tới được trạm kế không**". Burn rate chính là mức hao.

### 7.3. Chọn ngưỡng: theo phần budget bị đốt

Ý tưởng của *The Site Reliability Workbook* (chương 5): **page khi một phần budget đáng kể bị đốt trong thời gian ngắn**. Với cửa sổ SLO 30 ngày (720 giờ):

| Cảnh báo | Đốt bao nhiêu budget | Trong cửa sổ | Burn rate tương ứng | Ngưỡng tỉ lệ lỗi @ SLO 99,5% | @ SLO 99,9% |
|---|---|---|---|---|---|
| Page nhanh | 2% | 1 giờ | 0,02 × 720 / 1 = **14,4** | 7,2% | 1,44% |
| Page chậm | 5% | 6 giờ | 0,05 × 720 / 6 = **6** | 3% | 0,6% |
| Ticket | 10% | 3 ngày | 0,10 × 720 / 72 = **1** | 0,5% | 0,1% |

Công thức chung: `burn rate = phần budget × số giờ của cửa sổ SLO / số giờ của cửa sổ cảnh báo`. Với cửa sổ SLO 28 ngày (672 giờ) thì số đầu tiên là 13,44 thay vì 14,4.

Bảng này giải quyết cả hai vấn đề ở mục 7.1: lỗi 0,8% kéo dài (burn rate 1,6) sẽ kích hoạt **ticket** trong vòng vài ngày; lỗi 1,2% sáu phút (burn rate 2,4) không page ai.

### 7.4. Vì sao cần hai cửa sổ cho mỗi cảnh báo

Chỉ dùng cửa sổ 1 giờ có hai nhược điểm:

1. **Hết lỗi rồi vẫn còn kêu.** Sự cố 10 phút đã được sửa, nhưng tỉ lệ lỗi tính trên 1 giờ còn cao thêm gần 50 phút nữa. Người trực bị làm phiền dù không còn gì để làm.
2. **Có thể chậm phát hiện** nếu tỉ lệ lỗi không quá cao.

Cách chữa: mỗi cảnh báo xét **hai** cửa sổ, một dài và một ngắn (thường bằng 1/12 cửa sổ dài): 1 giờ **và** 5 phút; 6 giờ **và** 30 phút; 3 ngày **và** 6 giờ. Cảnh báo chỉ kêu khi **cả hai** vượt ngưỡng. Cửa sổ dài chứng minh "đốt đáng kể", cửa sổ ngắn chứng minh "**vẫn đang** đốt". Khi sự cố hết, cửa sổ 5 phút tụt xuống ngay và cảnh báo tắt.

### 7.5. Từng bước: cảnh báo kêu lúc nào trong đợt Rock Night

Trước 20:00, `POST /holds` nhận khoảng 5 request/giây (300 mỗi phút), không lỗi. 20:00 mở bán: 500 request/giây (30.000 mỗi phút), lỗi 8%. Cảnh báo page nhanh: tỉ lệ lỗi **1 giờ** > 7,2% **và** tỉ lệ lỗi **5 phút** > 7,2%.

Tỉ lệ lỗi trên cửa sổ 1 giờ **tính theo request**, nên phút mở bán nặng gấp 100 lần phút bình thường:

| Phút thứ m của sự cố | Request trong 1 giờ qua | Request lỗi | Tỉ lệ 1 giờ | Tỉ lệ 5 phút | Kêu? |
|---|---|---|---|---|---|
| 1 | 300 × 59 + 30.000 × 1 = 47.700 | 2.400 | 5,0% | 8% | Không |
| 3 | 300 × 57 + 30.000 × 3 = 107.100 | 7.200 | 6,7% | 8% | Không |
| 5 | 300 × 55 + 30.000 × 5 = 166.500 | 12.000 | **7,2%** | 8% | **Có** (vừa chạm) |

Cảnh báo kêu sau khoảng **5 phút**. Lúc đó đã có 12.000 request lỗi: **80% budget tháng** (15.000), đúng như mục 5.3 dự báo. Đây là mặt trái của lưu lượng dồn cục: dù cảnh báo hoạt động đúng thiết kế, lúc con người kịp phản ứng, phần lớn budget đã mất. Bài học cho TicketHub: với đợt mở bán, **phòng ngừa** (load test trước ở M8, đóng băng deploy, waiting room) quan trọng hơn **phát hiện**.

So sánh: nếu lưu lượng **đều**, cảnh báo này luôn kêu đúng lúc 2% budget bị đốt. Ví dụ sập hẳn (100% lỗi) thì kêu sau 0,072 giờ ≈ **4,3 phút**; lỗi 10% thì sau **43 phút**. Mình kiểm tra các số này bằng một chương trình nhỏ.

### 7.6. Viết bằng PromQL

```yaml
# Minh họa: page nhanh cho SLO hold-availability 99,5% (burn rate 14,4)
- alert: HoldAvailabilityFastBurn
  expr: |
    (
        sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds", status=~"5.."}[1h]))
      / sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds"}[1h]))
    ) > (14.4 * 0.005)
    and
    (
        sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds", status=~"5.."}[5m]))
      / sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds"}[5m]))
    ) > (14.4 * 0.005)
  labels:
    severity: page
  annotations:
    summary: "Đang đốt error budget giữ ghế nhanh gấp 14,4 lần (2% budget/giờ)"
    runbook: "docs/runbooks/hold-errors.md"
```

Viết tay 3 cảnh báo × 2 cửa sổ × mỗi SLO khá dài và dễ sai. Trong thực tế người ta tạo **recording rule** (Prometheus tính sẵn tỉ lệ lỗi cho từng cửa sổ và lưu thành metric mới), hoặc dùng công cụ sinh rule (mục 8).

---

## 8. Công cụ

Hai công cụ mã nguồn mở phổ biến sinh sẵn recording rule và cảnh báo burn rate từ một file khai báo SLO ngắn: **Sloth** và **Pyrra**. Ví dụ khai báo Sloth (minh họa, kiểm tra cú pháp theo phiên bản bạn dùng):

```yaml
version: "prometheus/v1"
service: "tickethub-api"
slos:
  - name: "hold-availability"
    objective: 99.5
    description: "Request giữ ghế không trả 5xx."
    sli:
      events:
        error_query: sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds",status=~"5.."}[{{.window}}]))
        total_query: sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds"}[{{.window}}]))
    alerting:
      name: HoldAvailability
      page_alert:
        labels: { severity: page }
      ticket_alert:
        labels: { severity: ticket }
```

`{{.window}}` là chỗ công cụ tự điền các cửa sổ (5m, 30m, 1h, 6h...). Trên Grafana, một dashboard SLO thường có ba ô: SLI hiện tại trên 30 ngày, **budget còn lại**, burn rate theo thời gian.

---

## 9. Luyện tập

### Bài 1: tính error budget

SLO 99,9% trên 30 ngày, 5.000.000 request. (a) Error budget bao nhiêu request? (b) Một sự cố làm 3.000 request lỗi tiêu bao nhiêu % budget? (c) Nếu tính theo thời gian, budget là bao nhiêu phút? Sự cố sập hẳn 12 phút tiêu bao nhiêu %?

<details>
<summary>Đáp án</summary>

(a) 0,1% × 5.000.000 = **5.000** request.
(b) 3.000 / 5.000 = **60%**.
(c) 0,001 × 43.200 phút = **43,2 phút**. 12 / 43,2 ≈ **27,8%**.

</details>

### Bài 2: burn rate

SLO 99,5% trên 30 ngày. Trong giờ qua, tỉ lệ 5xx là 2%. (a) Burn rate? (b) Nếu giữ nguyên (lưu lượng đều), budget cạn sau bao lâu? (c) Cảnh báo nào trong bảng mục 7.3 sẽ kêu (giả sử cửa sổ ngắn cũng 2%)?

<details>
<summary>Đáp án</summary>

(a) 2% / 0,5% = **4**.
(b) 30 / 4 = **7,5 ngày**.
(c) Không vượt 14,4 cũng không vượt 6, nên không page. Vượt 1, nên nếu kéo dài đủ (cửa sổ 3 ngày và 6 giờ đều > 0,5%) sẽ có **ticket**. Đúng ý đồ: đáng sửa trong giờ làm việc, không đáng đánh thức ai.

</details>

### Bài 3: định nghĩa SLI

Viết SLI (sự kiện hợp lệ, sự kiện tốt, đo ở đâu, loại trừ gì) cho: (a) xác nhận booking; (b) email xác nhận; (c) trang xem sơ đồ ghế `GET /events/{id}/seats`.

<details>
<summary>Đáp án</summary>

(a) Hợp lệ: `POST /bookings`. Tốt: không 5xx. 409 (lượt giữ đã hết hạn) và 400 là tốt: hệ thống trả lời đúng. Đo: metric HTTP của API. Cân nhắc thêm một SLI latency riêng với ngưỡng rộng hơn (ví dụ 2 giây) vì có gọi cổng thanh toán.
(b) Hợp lệ: booking đã xác nhận từ ≥ 5 phút trước. Tốt: email gửi thành công trong 5 phút. Đo: so thời điểm xác nhận với thời điểm worker gửi xong (counter hoặc histogram "độ trễ từ xác nhận tới gửi"). Loại trừ: email bị nhà cung cấp từ chối vì địa chỉ không tồn tại (lỗi của dữ liệu khách, không phải của hệ thống), nhưng phải theo dõi riêng.
(c) Hợp lệ: `GET /events/{id}/seats` không phải 5xx. Tốt: hoàn thành trong ≤ 500 ms (ví dụ). Kèm một SLI availability riêng.

</details>

### Bài 4: máy tính SLO

Viết một chương trình Java nhỏ (file nháp ngoài repo) nhận SLO và số ngày, in thời gian hỏng cho phép; và nhận SLO + tỉ lệ lỗi, in burn rate và số ngày đến khi cạn budget. Kiểm tra với bảng mục 3.2 và mục 7.2.

<details>
<summary>🔑 Lời giải</summary>

```java
import java.time.Duration;

public class SloCalc {

  static Duration allowedDowntime(double slo, int days) {
    return Duration.ofMillis(Math.round((1 - slo) * days * 24 * 3600 * 1000));
  }

  static double burnRate(double slo, double errorRatio) {
    return errorRatio / (1 - slo);
  }

  public static void main(String[] args) {
    System.out.println(allowedDowntime(0.999, 30));   // PT43M12S
    System.out.println(allowedDowntime(0.995, 28));   // PT3H21M36S
    double burn = burnRate(0.995, 0.08);
    System.out.printf("burn=%.1f, cạn sau %.2f ngày%n", burn, 30 / burn);   // burn=16.0, cạn sau 1.88 ngày
  }
}
```

</details>

### Bài 5: quyết định theo policy

Ngày 18 của cửa sổ, budget `hold-availability` còn **12%**. Có ba việc chờ deploy: (1) tính năng sơ đồ ghế 3D; (2) sửa lỗi gây 5xx khi hai khách xác nhận cùng lúc; (3) nâng cấp thư viện vá lỗ hổng bảo mật. Theo policy mục 6, deploy gì?

<details>
<summary>Đáp án</summary>

Mức 0–25%: chỉ bản sửa lỗi và cải thiện độ tin cậy. Deploy (2), vì nó trực tiếp giảm lỗi. Deploy (3), vì policy có ngoại lệ bảo mật. **Hoãn** (1) tới khi budget hồi phục (cửa sổ trượt: các lỗi cũ sẽ "rơi ra" khỏi cửa sổ 30 ngày dần dần). Ghi lại quyết định để người tổ chức sự kiện hiểu vì sao tính năng chậm: đây chính là cuộc trò chuyện mà policy giúp tránh tranh cãi.

</details>

---

## 10. Áp dụng vào TicketHub (M6)

Roadmap đặt đầu ra của GĐ7 là **"SLO cho API đặt vé"**. Phần này là các quyết định; bạn viết `docs/slo.md` thật ở M6.

### 10.1. Quyết định 1: SLO nào

| SLO | SLI | Mục tiêu | Cửa sổ |
|---|---|---|---|
| `hold-availability` | `POST /events/{id}/holds` không 5xx | 99,5% | 30 ngày trượt |
| `hold-latency` | Trong các request không 5xx, tỉ lệ ≤ 300 ms | 99% | 30 ngày trượt |
| `email-freshness` | Email gửi trong 5 phút sau xác nhận | 99% | 30 ngày trượt |

**Vì sao chưa đặt 99,9%?** Bạn chưa có số liệu thực tế. Đo vài tuần ở staging với lưu lượng giả lập, rồi điều chỉnh. **Nói thật:** TicketHub M6 chạy trên máy cá nhân hoặc staging, không có khách thật; SLO ở đây là bài tập đo đạc và thiết kế cảnh báo, không phải cam kết. Nhưng kỹ năng thì giống hệt khi đi làm.

### 10.2. Quyết định 2: đo thế nào

- Histogram HTTP có bucket tại 0,1 / 0,3 / 1 / 3 giây (G7.02 mục 13.2), để SLI latency 300 ms chính xác.
- `email-freshness` cần một metric mới, ví dụ histogram `tickethub_email_delivery_delay_seconds` (từ lúc booking được xác nhận tới lúc gửi xong), bucket có 300 giây.

### 10.3. Quyết định 3: cảnh báo

Thay `HoldApiHighErrorRate` và `BookingSlow` của [G7.03](03-health-alerting.md) bằng cảnh báo burn rate (page nhanh 14,4, page chậm 6, ticket 1) cho `hold-availability` và `hold-latency`. Sinh bằng Sloth/Pyrra, hoặc tự viết recording rule nếu muốn hiểu sâu.

### 10.4. Nội dung `docs/slo.md`

```markdown
# SLO — TicketHub API

## hold-availability
- SLI: tỉ lệ request POST /events/{id}/holds không trả 5xx. 4xx (gồm 409) tính là tốt.
- Đo: http_server_requests_seconds_count của API (Prometheus). Hạn chế: không thấy lỗi khi mọi instance chết.
- Mục tiêu: 99,5%, cửa sổ trượt 30 ngày. Tính theo số request (đợt mở bán có trọng số lớn, xem mục 5.3 G7.04).
- Cảnh báo: burn rate 14,4 (1h & 5m) page; 6 (6h & 30m) page; 1 (3d & 6h) ticket.

## hold-latency ...
## email-freshness ...

## Error budget policy
(bảng như G7.04 mục 6)

## Lịch sử thay đổi
- 2027-xx-xx: khởi tạo, mục tiêu dựa trên 3 tuần đo ở staging (SLI thực tế 99,8%).
```

### 10.5. Kiểm thử

| # | Làm gì | Mong đợi |
|---|---|---|
| 1 | Chạy công cụ tạo tải (k6, [G5.04](../gd5-kiem-thu/04-e2e-contract-load.md)) bình thường 30 phút | Dashboard SLO hiển thị SLI gần 100%, budget còn gần đủ |
| 2 | Bật lỗi giả (ví dụ một feature flag làm 20% request giữ ghế trả 500) | Page nhanh kêu sau vài phút; dashboard thấy budget tụt |
| 3 | Tắt lỗi giả | Cảnh báo tắt nhanh nhờ cửa sổ 5 phút |
| 4 | Lỗi giả 1% kéo dài | Không page; ticket sau khi đủ cửa sổ |

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| SLO 100% | Không đạt được; không còn budget cho mọi thay đổi | Mục tiêu dựa trên đo đạc và nhu cầu thật |
| SLI đo CPU, RAM, uptime của máy | Không phản ánh trải nghiệm khách | Tỉ lệ sự kiện tốt / hợp lệ ở phía khách |
| Tính 409 (ghế đã giữ) là lỗi | Đợt mở bán đông khách bị coi là hỏng | 4xx đúng nghiệp vụ là sự kiện tốt |
| Latency SLI tính cả request 5xx | SLI đẹp lên đúng lúc hệ thống sập | Loại 5xx khỏi mẫu số latency |
| Bucket histogram không trùng ngưỡng SLO | SLI latency phải nội suy, sai số | Đặt cận bucket tại ngưỡng |
| SLA bằng SLO | Không có vùng đệm trước khi phải bồi thường | SLA lỏng hơn SLO |
| SLO không có policy, hoặc có mà không làm theo | Con số không đổi được hành vi | Policy cụ thể, được thống nhất trước |
| Cảnh báo một cửa sổ | Kêu dai sau khi hết sự cố hoặc chậm phát hiện | Hai cửa sổ dài + ngắn |
| Quá nhiều SLO | Không ai theo dõi nổi | 2–3 SLO cho hành trình quan trọng nhất |
| Coi bất biến (không bán trùng) là SLO | Cho phép "0,1% ghế bị bán trùng" là vô lý | Bất biến: một lần vi phạm là sự cố |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Phân biệt SLI, SLO, SLA.</summary>

SLI là thước đo, thường là tỉ lệ sự kiện tốt trên sự kiện hợp lệ (ví dụ % request không lỗi). SLO là mục tiêu nội bộ cho SLI trong một khoảng thời gian (99,5% trong 30 ngày). SLA là hợp đồng với khách hàng, có hậu quả tài chính khi vi phạm, và luôn lỏng hơn SLO để đội có thời gian phản ứng trước khi vi phạm hợp đồng.

</details>

<details>
<summary><b>Q2.</b> Error budget là gì và dùng để làm gì?</summary>

Là 100% − SLO: lượng "hỏng" được phép trong kỳ. Nó biến tranh luận giữa tốc độ và độ ổn định thành quyết định có số liệu: còn budget thì được mạo hiểm (deploy, thử nghiệm), hết budget thì ưu tiên độ tin cậy theo một policy đã thống nhất trước. Nó cũng cho thấy khi nào đội đang quá thận trọng (vượt SLO quá xa).

</details>

<details>
<summary><b>Q3.</b> Burn rate là gì? Vì sao cảnh báo theo burn rate tốt hơn ngưỡng tỉ lệ lỗi cố định?</summary>

Burn rate là tỉ lệ lỗi quan sát chia cho tỉ lệ lỗi được phép (1 − SLO); burn rate 1 nghĩa là tiêu vừa khít budget trong kỳ. Ngưỡng cố định thì tùy tiện: bỏ sót lỗi nhỏ kéo dài và báo động cho cú nhói ngắn vô hại. Cảnh báo burn rate gắn trực tiếp với cam kết: page khi một phần đáng kể budget bị đốt nhanh (ví dụ 2% trong 1 giờ, burn rate 14,4 với cửa sổ 30 ngày), ticket khi đốt chậm nhưng đều. Thêm cửa sổ ngắn để cảnh báo tắt ngay khi sự cố hết.

</details>

<details>
<summary><b>Q4.</b> Bạn chọn SLO cho một dịch vụ mới thế nào?</summary>

Chọn vài hành trình quan trọng nhất của người dùng. Định nghĩa SLI cho mỗi hành trình, đo gần người dùng nhất có thể. Đo vài tuần để biết mức hiện tại. Đặt SLO hơi thấp hơn mức đang đạt, cân với nhu cầu thật của người dùng và chi phí, và giới hạn bởi các phụ thuộc. Viết error budget policy và cảnh báo burn rate. Xem lại định kỳ.

</details>

<details>
<summary><b>Q5.</b> Dịch vụ của bạn có lưu lượng dồn cục (flash sale). SLO tính theo request hay theo thời gian?</summary>

Theo request phản ánh đúng số khách bị ảnh hưởng: 10 phút hỏng lúc mở bán có thể tương đương vài ngày hỏng lúc vắng. Cái giá là budget có thể cạn trong một sự cố ngắn, và cảnh báo dù đúng vẫn kêu khi phần lớn budget đã mất. Vì vậy với hệ như vậy cần thêm phòng ngừa (load test, đóng băng deploy trước đợt bán, giới hạn tải) và có thể tách SLO riêng cho khung giờ cao điểm.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- SLI = sự kiện tốt / sự kiện hợp lệ, đo gần khách hàng. 4xx đúng nghiệp vụ là tốt; bất biến không phải SLO.
- SLO = mục tiêu cho SLI trong một cửa sổ (thường 28 hoặc 30 ngày trượt). SLA = hợp đồng, lỏng hơn SLO.
- Mỗi số 9 thêm vào đắt hơn nhiều; phụ thuộc tuần tự nhân với nhau, giới hạn SLO của bạn.
- Error budget = 100% − SLO. Theo request, một đợt flash sale hỏng có thể đốt hết budget cả tháng.
- Error budget policy: hành động cụ thể ở từng mức budget, thống nhất trước.
- Burn rate = tỉ lệ lỗi / (1 − SLO). Page 14,4 (1h & 5m), page 6 (6h & 30m), ticket 1 (3d & 6h) với cửa sổ 30 ngày.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Công thức SLI? | Sự kiện tốt / sự kiện hợp lệ |
| 99,9% trong 30 ngày cho phép hỏng bao lâu? | 43 phút 12 giây |
| Error budget của SLO 99,5% với 3 triệu request? | 15.000 request |
| SLA chặt hay lỏng hơn SLO? | Lỏng hơn |
| Burn rate 1 nghĩa là gì? | Tiêu vừa khít budget trong cả kỳ |
| Burn rate 14,4 trong 1 giờ đốt bao nhiêu budget 30 ngày? | 2% |
| Ngưỡng tỉ lệ lỗi cho burn rate 14,4 ở SLO 99,5%? | 7,2% |
| Vì sao thêm cửa sổ ngắn 5 phút? | Để cảnh báo tắt ngay khi sự cố hết, và xác nhận vẫn đang đốt |
| 409 "ghế đã có người giữ" là tốt hay xấu? | Tốt: hệ thống trả lời đúng |
| Hai công cụ sinh cảnh báo SLO? | Sloth, Pyrra |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho người tổ chức sự kiện: **"Vì sao chúng tôi không hứa 100%, và vì sao tháng này chúng tôi tạm dừng tính năng mới sau đêm Rock Night?"** Dùng hình ảnh hạn mức thẻ tín dụng.

## Đọc thêm

- *Site Reliability Engineering* (Google, đọc miễn phí tại sre.google/books), chương 3 "Embracing Risk" và chương 4 "Service Level Objectives".
- *The Site Reliability Workbook* (Google), chương 2 "Implementing SLOs" và chương 5 "Alerting on SLOs" (nguồn của bảng burn rate nhiều cửa sổ). Có phụ lục mẫu error budget policy.
- Alex Hidalgo, *Implementing Service Level Objectives* (O'Reilly, 2020).
- Tài liệu Sloth (sloth.dev) và Pyrra (github.com/pyrra-dev/pyrra).
