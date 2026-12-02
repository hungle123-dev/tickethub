# G7.05 — Xử lý sự cố, postmortem, runbook

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M6 runbook, M9 postmortem) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–1,5 giờ · Áp dụng: M6 viết runbook (1 buổi), M9 game day + postmortem (1–2 buổi) |
| **Cần biết trước** | [G7.03 Health check và alerting](03-health-alerting.md) · [G7.04 SLO](04-slo.md) (error budget, burn rate) · [G6.06 Chiến lược deploy](../gd6-devops/06-chien-luoc-deploy.md) (rollback, feature flag) |
| **Dùng cho** | **M6** `docs/runbooks/` cho mỗi cảnh báo · **M9** gây lỗi có chủ đích và viết postmortem (đầu ra bắt buộc) |
| **Roadmap** | GĐ7 — Quy trình xử lý sự cố, on-call, postmortem không đổ lỗi, runbook |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Mô tả** vòng đời một sự cố và **tính** các mốc thời gian (MTTD, MTTA, thời gian giảm thiểu) từ một dòng thời gian thật.
2. **Phân loại** mức nghiêm trọng (SEV1–SEV3) cho các tình huống TicketHub.
3. **Giải thích** vì sao ưu tiên **giảm thiểu** trước **tìm nguyên nhân**, và chọn được "cần gạt" giảm thiểu phù hợp.
4. **Phân vai** trong một sự cố lớn (Incident Commander, Ops, Comms, Scribe) và viết cập nhật trạng thái cho khách.
5. **Viết** một runbook mà người chưa từng gặp lỗi vẫn làm theo được lúc 3 giờ sáng.
6. **Viết** một postmortem không đổ lỗi đầy đủ: dòng thời gian, nguyên nhân, yếu tố góp phần, hành động khắc phục đo được.

## Bản đồ bài học

```
 1. Bài toán: đêm Rock Night ──► 2. Vòng đời & các mốc thời gian ──► 3. Mức nghiêm trọng
                                                                           │
 6. Mô phỏng trọn vẹn một sự cố ◄── 5. Trong lúc sự cố ◄── 4. Vai trò ◄────┘
       │
       ▼
 7. Runbook ──► 8. Postmortem không đổ lỗi ──► 9. Postmortem mẫu ──► 10. Chủ động: game day
                                                                          │
     15. Ôn tập ◄── 14. Phỏng vấn ◄── 13. Sai lầm ◄── 12. Áp dụng ◄── 11. Luyện tập
```

---

## 1. Bài toán: đêm Rock Night, phiên bản hỗn loạn

### 1.1. Chuyện gì xảy ra khi không có quy trình

20:00, Rock Night mở bán. 20:05, cảnh báo burn rate ([G7.04](04-slo.md)) kêu: khách không giữ được ghế. Đội TicketHub có 4 người. Đây là những gì xảy ra khi **không ai biết phải làm gì**:

- Cả 4 người nhảy vào nhóm chat chung, mỗi người một giả thuyết: "Redis à?", "Hay DB?", "Để mình xem log".
- Bạn A khởi động lại Redis. Bạn B cùng lúc tăng số instance API từ 3 lên 10. Không ai biết thay đổi nào có tác dụng, hay đang làm tệ thêm.
- Bạn C viết vội một bản sửa, đẩy thẳng lên production lúc 20:20 mà không qua CI. Bản sửa có lỗi cú pháp cấu hình; API không khởi động được.
- Không ai trả lời khách. Mạng xã hội đầy bài "TicketHub lừa đảo, trừ tiền không có vé".
- 21:10 mọi thứ chạy lại, không ai chắc vì sao.
- Sáng hôm sau, cuộc họp bắt đầu bằng câu: *"Ai deploy chiều qua?"*. Bạn đã deploy im lặng suốt buổi họp. Tuần sau, không ai dám deploy trước đợt mở bán nữa, nhưng cũng không ai sửa gì.

### 1.2. Vì sao hỗn loạn

| Triệu chứng | Gốc |
|---|---|
| Ai cũng sửa, không ai điều phối | Không có **vai trò** rõ ràng |
| Tìm nguyên nhân trong khi khách vẫn đang lỗi | Không có **ưu tiên**: giảm thiểu trước |
| Thao tác chồng chéo, không ai ghi lại | Không có **dòng thời gian** |
| Khách không được thông báo | Không có người lo **giao tiếp** |
| Người chưa từng gặp lỗi không biết bắt đầu từ đâu | Không có **runbook** |
| Họp để tìm người có lỗi; không ai học được gì | Không có **văn hóa postmortem không đổ lỗi** |

### 1.3. Ý tưởng then chốt

Sự cố **chắc chắn sẽ xảy ra**. Đội giỏi và đội kém không khác nhau ở chỗ có sự cố hay không, mà ở ba điều: **khôi phục nhanh thế nào, phối hợp có trật tự không, và có học được gì để sự cố đó không lặp lại**. Cả ba đều là kỹ năng luyện được, và đều chuẩn bị **trước** khi có sự cố.

---

## 2. Vòng đời một sự cố và các mốc thời gian

### 2.1. Các giai đoạn

```
 bắt đầu      phát hiện     xác nhận     giảm thiểu      khôi phục       postmortem   hành động
 ảnh hưởng    (cảnh báo,    (có người    (khách hết      (hệ thống về    (học)        khắc phục
              khách báo)    nhận việc)   bị ảnh hưởng)   trạng thái bình              (sửa gốc)
                                                         thường)
    │─── MTTD ───│── MTTA ───│                │
    │──────────── thời gian giảm thiểu ───────│
    │─────────────────── thời gian khôi phục ────────────│
```

| Chỉ số | Đo từ … đến … | Cải thiện bằng |
|---|---|---|
| **MTTD** (time to detect) | Bắt đầu ảnh hưởng → phát hiện | Cảnh báo theo triệu chứng, burn rate ([G7.03](03-health-alerting.md), [G7.04](04-slo.md)) |
| **MTTA** (time to acknowledge) | Phát hiện → có người nhận xử lý | Lịch trực rõ ràng, chuyển cấp tự động |
| **Thời gian giảm thiểu** | Bắt đầu ảnh hưởng → khách hết bị ảnh hưởng | Runbook, cần gạt giảm thiểu chuẩn bị sẵn |
| **MTTR** | Thường hiểu là thời gian khôi phục | Như trên, cộng tự động hóa |

Chữ "M" là *mean* (trung bình qua nhiều sự cố). Chữ "R" trong MTTR được dùng với nhiều nghĩa (restore, recover, repair, resolve), nên khi báo cáo, hãy **ghi rõ** bạn đo từ mốc nào đến mốc nào. Chỉ số DORA "time to restore service" ([G6.02](../gd6-devops/02-ci-cd.md)) đo đúng thời gian khôi phục.

Một quan sát quan trọng: phần lớn **thiệt hại** xảy ra trong khoảng từ lúc bắt đầu đến lúc giảm thiểu. Vì vậy mọi kỹ thuật trong bài này nhắm vào việc **rút ngắn khoảng đó**, không phải vào việc tìm ra nguyên nhân nhanh hơn.

---

## 3. Mức độ nghiêm trọng

Phân loại sớm để quyết định **bao nhiêu người** và **khẩn cấp thế nào**. Định nghĩa phải viết sẵn, không đoán lúc đang hoảng.

| Mức | Định nghĩa | Ví dụ TicketHub | Phản ứng |
|---|---|---|---|
| **SEV1** | Chức năng cốt lõi hỏng với nhiều khách, **hoặc** mất/sai dữ liệu, **hoặc** sự cố bảo mật | Không ai giữ được ghế giữa đợt mở bán; **một ghế bị bán cho hai người**; rò rỉ dữ liệu khách | Gọi ngay đủ vai trò; cập nhật khách định kỳ; bắt buộc postmortem |
| **SEV2** | Chức năng quan trọng suy giảm, có cách tạm tránh, hoặc ảnh hưởng một nhóm nhỏ | Email xác nhận trễ 1 giờ; xác nhận booking chậm 5 giây nhưng vẫn được | Người trực xử lý ngay; gọi thêm người nếu cần; nên có postmortem |
| **SEV3** | Lỗi nhỏ, ảnh hưởng ít, có cách tránh | Sơ đồ ghế hiển thị sai màu ở một trình duyệt cũ | Xử lý trong giờ làm việc |

Hai nguyên tắc:

- **Khi nghi ngờ, chọn mức cao hơn.** Hạ cấp một sự cố sau 10 phút không tốn gì; nâng cấp muộn 30 phút thì đắt.
- **Sai dữ liệu luôn nghiêm trọng**, dù ít khách: một ghế bán cho hai người là hai khách đến cửa với cùng một vé.

---

## 4. Vai trò trong sự cố lớn

### 4.1. Ví dụ đời thường: đội cứu hỏa

Ở một đám cháy lớn, không phải lính cứu hỏa nào cũng cầm vòi. Có một **chỉ huy hiện trường**: không tự dập lửa, mà đứng ở chỗ nhìn được toàn cảnh, giao việc, quyết định khi nào rút. Có người lo liên lạc với cảnh sát, bệnh viện, báo chí. Mô hình **Incident Command System** này xuất phát từ ngành cứu hỏa Mỹ những năm 1970, và các công ty phần mềm (Google, PagerDuty...) mượn lại cho sự cố kỹ thuật.

### 4.2. Các vai trò

| Vai trò | Việc | **Không** làm |
|---|---|---|
| **Incident Commander (IC)** | Điều phối, giao việc, ra quyết định (rollback hay chưa, nâng/hạ mức), giữ nhịp cập nhật | **Không tự tay sửa.** Người đang gõ lệnh thì không nhìn được toàn cảnh |
| **Operations lead (Ops)** | Thực hiện thao tác kỹ thuật: điều tra, rollback, scale | Không tự ý làm thay đổi lớn khi IC chưa đồng ý |
| **Communications (Comms)** | Cập nhật trạng thái cho khách (status page, mạng xã hội) và cho nội bộ, **đều đặn** | Không hứa thời gian khắc phục khi chưa chắc |
| **Scribe** | Ghi dòng thời gian: ai làm gì, lúc mấy giờ, quyết định gì, vì sao | |
| **Chuyên gia (SME)** | Được IC gọi vào khi cần (người hiểu DB, người hiểu cổng thanh toán) | |

Với sự cố nhỏ, một người có thể kiêm nhiều vai. Nhưng khi đã là SEV1, **IC và Ops phải là hai người khác nhau**.

**Nói thật về TicketHub:** bạn làm một mình. Bạn không thể chia vai. Bạn vẫn làm được ba việc của các vai đó: **ghi dòng thời gian** khi xử lý (vai Scribe), **dừng lại mỗi 15 phút để tự hỏi** "mình có đang đi đúng hướng không, có nên rollback chưa?" (vai IC), và **viết một dòng cập nhật** dù chỉ cho chính mình (vai Comms). Ở M9 bạn có thể nhờ một người bạn đóng vai khách hàng hoặc IC trong game day.

---

## 5. Trong lúc sự cố

### 5.1. Ưu tiên số 1: giảm thiểu, không phải tìm nguyên nhân

Ví dụ đời thường: ống nước trong nhà bị vỡ. Việc đầu tiên là **khóa van tổng**, không phải ngồi tìm hiểu vì sao ống vỡ. Hiểu nguyên nhân để sửa tận gốc là việc **sau khi** sàn nhà đã hết ngập.

**Giảm thiểu** (mitigation) là làm cho khách **hết bị ảnh hưởng**, kể cả khi bạn chưa hiểu vì sao hỏng. Các "cần gạt" nên **chuẩn bị sẵn và tập dượt** trước:

| Cần gạt | Khi nào dùng | Chuẩn bị trước |
|---|---|---|
| **Rollback** về phiên bản trước | Sự cố bắt đầu sau một lần deploy | Quy trình rollback một lệnh, đã thử ([G6.06](../gd6-devops/06-chien-luoc-deploy.md)) |
| **Tắt feature flag** | Sự cố nằm trong một tính năng có flag | Tính năng mới đều có flag |
| **Scale** thêm instance | Thiếu năng lực xử lý **và** nút cổ chai không phải ở chỗ dùng chung (DB) | Biết giới hạn của DB trước khi scale API |
| **Giới hạn tải / waiting room** | Lưu lượng vượt khả năng | Waiting room bật được bằng cấu hình ([G9.04](../gd9-system-design/04-rate-limiting-resilience.md)) |
| **Chuyển** sang bản sao DB, vùng khác | Hạ tầng một nơi hỏng | Có bản dự phòng, đã diễn tập |
| **Tắt tính năng phụ** | Tính năng phụ tranh tài nguyên với luồng chính | Biết tính năng nào được phép tắt |

Câu hỏi đầu tiên luôn là: **"Có gì vừa thay đổi không?"** Deploy, cấu hình, lưu lượng, phụ thuộc bên ngoài, chứng chỉ, dữ liệu. Phần lớn sự cố bắt nguồn từ một thay đổi, nên đảo ngược thay đổi gần nhất thường là cần gạt nhanh nhất, **kể cả khi chưa chắc nó là nguyên nhân**. Rollback một bản deploy vô tội tốn vài phút; ngồi chứng minh nó vô tội trong khi khách đang lỗi tốn nhiều hơn thế.

### 5.2. Giao tiếp

Khách không cần biết chi tiết kỹ thuật. Khách cần biết: **có người đang xử lý**, **ai bị ảnh hưởng**, **khi nào có tin tiếp**. Mẫu cập nhật:

```
[20:14] Chúng tôi đang gặp sự cố khiến nhiều khách không giữ được ghế cho Rock Night.
Đội kỹ thuật đang xử lý. Các ghế bạn đã thanh toán thành công vẫn được giữ nguyên.
Cập nhật tiếp theo lúc 20:30.
```

Quy tắc: hẹn giờ cập nhật tiếp theo **và giữ đúng hẹn**, kể cả khi chưa có gì mới ("vẫn đang xử lý" vẫn là một cập nhật). Không hứa giờ khắc phục khi chưa chắc.

### 5.3. Một kênh, một dòng thời gian

Mở **một kênh chat riêng** cho sự cố. Mọi thao tác, quyết định, quan sát đều viết vào đó **kèm giờ**. Ba lợi ích: người mới vào đọc lại là nắm tình hình; tránh hai người làm hai việc mâu thuẫn; và cuối cùng, kênh đó **chính là nguyên liệu** cho dòng thời gian của postmortem.

---

## 6. Mô phỏng trọn vẹn một sự cố: Rock Night, 01/03/2027

Phần này là một sự cố **giả lập** nhưng chi tiết, để bạn thấy mọi thứ ở trên vận hành cùng nhau. Hệ thống là TicketHub ở khoảng M8: 3 instance API, Postgres, Redis, RabbitMQ, mỗi instance API có connection pool HikariCP **10 kết nối** (giá trị mặc định), thời gian chờ lấy kết nối mặc định **30 giây**.

### 6.1. Bối cảnh

- 17:30: deploy `v1.7.0`, thêm tính năng "hiện giá theo khu trên sơ đồ ghế". Endpoint `GET /events/{id}/seats` giờ chạy thêm **một truy vấn cho mỗi khu** (Rock Night có 6 khu), giữ kết nối DB lâu hơn trước khoảng 6 lần. Ở staging với 20 request/giây, mọi thứ ổn.
- 20:00: mở bán. Khoảng 450–500 request/giây, phần lớn là xem sơ đồ ghế và giữ ghế.

### 6.2. Dòng thời gian (giờ Việt Nam)

| Giờ | Sự kiện | Ai | Ghi chú |
|---|---|---|---|
| 20:00 | Mở bán. Lưu lượng tăng từ 5 lên ~480 request/giây | | |
| 20:01 | p95 `GET /seats` tăng từ 80 ms lên 2 s. Kết nối DB của cả 3 instance dùng 30/30 | | **Bắt đầu ảnh hưởng** |
| 20:02 | `POST /holds` bắt đầu chờ kết nối; sau 30 s thì thất bại 500. Khách bấm F5 liên tục, lưu lượng tăng thêm | | Vòng xoáy thử lại (retry storm) |
| 20:05 | Cảnh báo `HoldAvailabilityFastBurn` (burn rate > 14,4 ở cả 1h và 5m) tới điện thoại người trực | Hệ thống | **Phát hiện**. Tỉ lệ lỗi tăng dần từ 20:02; cộng độ trễ của `rate`, chu kỳ đánh giá rule và `group_wait` của Alertmanager |
| 20:07 | Minh (người trực) xác nhận cảnh báo, mở dashboard: 5xx giữ ghế 25% | Minh | **Xác nhận** |
| 20:09 | Minh tuyên bố **SEV1**, mở kênh `#incident-2027-03-01-rock-night`, gọi Lan làm IC | Minh | Minh chuyển sang vai Ops |
| 20:10 | Lan (IC) giao: Minh điều tra; Hà lo giao tiếp; Lan tự ghi dòng thời gian (kiêm Scribe) | Lan | |
| 20:12 | Minh: "Dashboard USE: `hikaricp_connections_pending` mỗi instance ~200. CPU DB chỉ 35%. DB không quá tải; app đang **xếp hàng chờ kết nối**" | Minh | Nguyên nhân gần: pool bão hòa |
| 20:14 | Hà đăng cập nhật đầu tiên lên status page và mạng xã hội (mẫu mục 5.2) | Hà | |
| 20:15 | Lan hỏi "có gì vừa thay đổi?". Minh: "Deploy v1.7.0 lúc 17:30, chạm vào `GET /seats`". Trace một request `GET /seats` chậm: 6 span `SELECT ... FROM zones` nối tiếp | Lan, Minh | |
| 20:16 | Đề xuất của Minh: tăng pool lên 50 kết nối mỗi instance. Lan **từ chối**: Postgres cho tối đa 100 kết nối, 3 × 50 = 150 sẽ làm DB từ chối kết nối và hỏng tệ hơn | Lan | Quyết định quan trọng, ghi lý do |
| 20:18 | Lan quyết định hai việc song song: (1) **bật waiting room** giới hạn 150 khách/phút vào trang chọn ghế; (2) **rollback** về `v1.6.3` | Lan | Giảm thiểu |
| 20:19 | Waiting room bật. Lưu lượng vào API giảm còn ~200 request/giây | Minh | |
| 20:22 | Bắt đầu rollback. Kubernetes thay lần lượt từng instance | Minh | |
| 20:26 | Rollback xong cả 3 instance | Minh | |
| 20:27 | 5xx giữ ghế < 0,5%. p95 `GET /seats` về 90 ms | | **Giảm thiểu xong**, khách hết bị ảnh hưởng |
| 20:30 | Hà cập nhật: "Hệ thống đã hoạt động lại. Chúng tôi đang giới hạn lượt vào để đảm bảo ổn định" | Hà | Đúng hẹn |
| 20:35 | Lan nới waiting room lên 600 khách/phút, theo dõi 10 phút | Lan, Minh | Mở lại từng bước, không mở toang |
| 20:45 | Tắt waiting room. Hệ thống ổn định ở ~450 request/giây | Minh | |
| 20:48 | Minh chạy truy vấn kiểm tra bất biến: **không ghế nào có hai booking**. 312 lượt giữ được tạo trong sự cố đã hết hạn và nhả ghế bình thường | Minh | Kiểm tra dữ liệu: bắt buộc với SEV1 |
| 20:50 | Lan tuyên bố sự cố **đã khôi phục**. Giao Minh viết postmortem trong 3 ngày | Lan | **Khôi phục** |
| 20:52 | Hà cập nhật cuối: đã khôi phục, xin lỗi, hướng dẫn khách nào bị trừ tiền mà không có vé liên hệ hỗ trợ | Hà | |

### 6.3. Các con số

| Chỉ số | Tính | Giá trị |
|---|---|---|
| MTTD | 20:01 → 20:05 | **4 phút** |
| MTTA | 20:05 → 20:07 | **2 phút** |
| Thời gian giảm thiểu | 20:01 → 20:27 | **26 phút** |
| Thời gian khôi phục | 20:01 → 20:50 | **49 phút** |
| Request giữ ghế bị ảnh hưởng | ~450 req/s × 26 phút × tỉ lệ lỗi trung bình ~22% | khoảng **154.000** request lỗi |
| Error budget `hold-availability` (15.000 request/30 ngày, [G7.04](04-slo.md)) | 154.000 / 15.000 | khoảng **10 lần** budget cả tháng |

Hãy để ý: từ lúc phát hiện (20:05) đến lúc quyết định giảm thiểu (20:18) mất 13 phút, trong đó 3 phút là đề xuất tăng pool. Đó là chỗ một **runbook** tốt (mục 7) có thể rút ngắn: runbook nói sẵn "pool bão hòa sau deploy → rollback trước, điều tra sau".

### 6.4. Những gì đã làm tốt

- Tuyên bố SEV1 sớm, phân vai rõ.
- IC từ chối một thay đổi nguy hiểm (tăng pool) bằng lý do cụ thể.
- Giảm thiểu bằng hai cần gạt có sẵn (waiting room, rollback) thay vì vá vội.
- Mở lại lưu lượng từng bước.
- Kiểm tra bất biến dữ liệu trước khi tuyên bố khôi phục.
- Cập nhật khách đúng hẹn.

---

## 7. Runbook

### 7.1. Là gì

**Runbook** là tài liệu **từng bước** cho **một tình huống cụ thể**, thường gắn với **một cảnh báo**. Người đọc nó là người trực lúc 3 giờ sáng: đang buồn ngủ, đang căng thẳng, và có thể **chưa từng gặp** lỗi này. Ví dụ đời thường: tờ hướng dẫn "khi có cháy" dán cạnh thang máy. Không ai đọc nó lúc bình thường, nhưng khi cần thì mọi câu phải rõ ràng, không cần suy luận.

Một runbook tốt:

- Bắt đầu bằng **ý nghĩa** và **ảnh hưởng** của cảnh báo.
- Có **lệnh/truy vấn cụ thể** để kiểm tra, sao chép chạy được ngay.
- Có **cây quyết định**: thấy X thì làm Y.
- Ưu tiên **giảm thiểu** trước điều tra.
- Nói rõ **khi nào chuyển cấp** và gọi ai.
- Có ngày cập nhật cuối và người chịu trách nhiệm.

### 7.2. Runbook mẫu (rút ra từ sự cố mục 6)

````markdown
# Runbook: HoldAvailabilityFastBurn

Chủ sở hữu: <tên> · Cập nhật: 2027-03-04 · Liên quan: docs/slo.md (hold-availability)

## Ý nghĩa
Error budget giữ ghế đang bị đốt nhanh hơn 14,4 lần mức cho phép (2% budget/giờ).
Khách **đang** không giữ được ghế. Mặc định coi là **SEV1** nếu đang trong giờ mở bán.

## 0. Trong 2 phút đầu
1. Xác nhận cảnh báo (để hệ thống không gọi người dự phòng).
2. Mở dashboard "TicketHub overview", chọn 1 giờ gần nhất.
3. Nếu đang mở bán: tuyên bố SEV1, mở kênh #incident-<ngày>-<sự kiện>, gọi một người làm IC.

## 1. Có gì vừa thay đổi? (5 phút)
- Lịch sử deploy: tab Actions › workflow "Deploy" của repo. Có deploy trong 24 giờ qua không?
- Feature flag nào vừa bật?
- Lưu lượng có tăng đột biến không (đợt mở bán)?

## 2. Xác định hình dạng sự cố
| Thấy trên dashboard | Nhiều khả năng là | Đi tới |
|---|---|---|
| `hikaricp_connections_pending` > 0 kéo dài, CPU DB thấp | App xếp hàng chờ kết nối (truy vấn giữ kết nối quá lâu) | 3A |
| CPU/IO của Postgres > 90% | DB quá tải | 3B |
| `up{job="tickethub-api"}` = 0 | Instance API chết | 3C |
| Lỗi tập trung ở một instance | Một instance hỏng | Rút instance đó (xóa Pod), theo dõi |
| Không khớp mục nào | | Chuyển cấp (mục 4) |

## 3A. Pool bão hòa
1. Có deploy trong 24 giờ qua chạm luồng ghế? → **Rollback ngay**, điều tra sau:
   chạy workflow "Deploy" với tag phiên bản trước.
2. Đang mở bán và lưu lượng rất cao? → Bật waiting room:
   đặt `TICKETHUB_WAITING_ROOM_RATE=150` (khách/phút) và áp dụng cấu hình.
3. **KHÔNG** tăng `maximumPoolSize` khi chưa tính tổng:
   số instance × pool phải < `max_connections` của Postgres (hiện 100) trừ phần dự phòng.
4. Mở một trace chậm (exemplar trên biểu đồ p95) để tìm truy vấn giữ kết nối lâu.

## 3B. DB quá tải
Xem runbook postgres-overload.md.

## 3C. Instance API chết
Xem runbook api-down.md.

## 4. Chuyển cấp
Không cải thiện sau 15 phút, hoặc nghi ngờ **sai dữ liệu** (ghế bán trùng):
gọi người dự phòng <tên> và người hiểu DB <tên>.

## 5. Trước khi tuyên bố khôi phục
- 5xx giữ ghế < 0,5% trong 10 phút liên tục.
- Nới waiting room từng bước (150 → 600 → tắt), mỗi bước theo dõi 5–10 phút.
- Chạy truy vấn kiểm tra bất biến "mỗi ghế tối đa một booking" (scripts/check-double-booking.sql).
````

(Tên biến cấu hình, tên script và tên workflow ở trên là minh họa; dùng tên thật của dự án bạn.)

### 7.3. Runbook sống

Runbook lỗi thời nguy hiểm hơn không có runbook: người trực làm theo các bước sai một cách tự tin. Quy tắc:

- **Sau mỗi lần dùng**, người trực sửa ngay chỗ sai, chỗ thiếu.
- Bước nào lặp lại nhiều lần và luôn giống nhau, **tự động hóa** nó (ví dụ một lệnh bật waiting room). Runbook tốt nhất là runbook dần biến thành script.
- Mỗi cảnh báo trong Alertmanager có link tới runbook của nó ([G7.03](03-health-alerting.md)).

---

## 8. Postmortem không đổ lỗi (blameless)

### 8.1. Postmortem là gì

**Postmortem** (hay *incident review*) là tài liệu viết **sau** sự cố, trả lời: chuyện gì đã xảy ra, ảnh hưởng thế nào, vì sao xảy ra, vì sao không bị chặn sớm hơn, và **ta sẽ thay đổi gì** để nó không lặp lại hoặc đỡ tệ hơn lần sau.

### 8.2. "Không đổ lỗi" nghĩa là gì, và vì sao

**Blameless** nghĩa là: giả định mọi người đã hành động **hợp lý với thông tin họ có lúc đó**, rồi tìm hiểu **hệ thống** (công cụ, quy trình, thiết kế) đã cho phép lỗi xảy ra thế nào. Không tìm **người** để phạt.

Vì sao? Không phải vì dễ dãi, mà vì **thực dụng**:

- Nếu người ta sợ bị phạt, họ sẽ **giấu thông tin**: "tôi không nhớ đã chạy lệnh gì". Tổ chức mất đúng dữ liệu cần để học.
- "Người làm sai" gần như luôn **có thể là bất kỳ ai** trong cùng hoàn cảnh. Phạt người đó không thay đổi hoàn cảnh; người tiếp theo sẽ mắc đúng lỗi đó.
- Con người **sẽ luôn** mắc lỗi. Hệ thống tốt là hệ thống mà một lỗi của con người không gây ra thảm họa.

Ví dụ: "Bạn A chạy nhầm lệnh xóa bảng trên production". Câu hỏi không đổ lỗi: *"Vì sao một lệnh xóa bảng production chạy được mà không cần xác nhận? Vì sao quyền của A cho phép điều đó? Vì sao bản sao lưu gần nhất cách 3 ngày? Vì sao terminal staging và production trông giống hệt nhau?"* Mỗi câu hỏi dẫn tới một thay đổi hệ thống.

Blameless **không** có nghĩa là không ai chịu trách nhiệm: mỗi hành động khắc phục vẫn có người phụ trách và hạn chót.

### 8.3. Viết lại câu đổ lỗi

| ❌ Đổ lỗi | ✅ Không đổ lỗi |
|---|---|
| "Minh deploy code lỗi lúc 17:30" | "Bản `v1.7.0` được deploy lúc 17:30. Thay đổi đã qua review và test, nhưng test không có kịch bản tải giống đợt mở bán" |
| "Reviewer không phát hiện N+1 query" | "Quy trình review không có bước kiểm tra số truy vấn mỗi request; không có công cụ tự động phát hiện" |
| "Lẽ ra người trực phải rollback ngay" | "Runbook chưa có hướng dẫn 'rollback trước khi điều tra' cho tình huống pool bão hòa, nên người trực mất 13 phút để đi tới quyết định" |
| "Do lỗi con người" | Không bao giờ là kết luận; là **điểm bắt đầu** để hỏi tiếp "vì sao hệ thống để lỗi đó gây hậu quả" |

### 8.4. Tìm nguyên nhân: 5 Whys và giới hạn của nó

**5 Whys**: hỏi "vì sao?" liên tục cho tới khi chạm vào thứ có thể sửa ở mức hệ thống. Với sự cố mục 6:

1. Vì sao khách không giữ được ghế? Vì `POST /holds` chờ kết nối DB quá 30 giây rồi lỗi.
2. Vì sao phải chờ kết nối? Vì mọi kết nối bị `GET /seats` chiếm.
3. Vì sao `GET /seats` chiếm lâu? Vì `v1.7.0` chạy 6 truy vấn nối tiếp cho mỗi request (N+1).
4. Vì sao N+1 lọt lên production? Vì không có test tải với lưu lượng giống đợt mở bán, và review không đếm số truy vấn.
5. Vì sao deploy một thay đổi chưa test tải 2,5 giờ trước đợt mở bán lớn nhất tháng? Vì không có quy định đóng băng deploy trước sự kiện lớn.

**Giới hạn:** 5 Whys đi theo **một chuỗi**, dễ tạo ảo giác rằng có **một** "nguyên nhân gốc". Thực tế sự cố hầu như luôn là **nhiều yếu tố cùng lúc**: thiếu bất kỳ yếu tố nào thì có thể đã không có sự cố, hoặc nhỏ hơn nhiều. Vì vậy postmortem tốt có cả mục **yếu tố góp phần** (contributing factors), không chỉ một dòng "nguyên nhân gốc".

### 8.5. Hành động khắc phục phải đo được

Một hành động khắc phục tốt là **cụ thể, có người phụ trách, có hạn, có issue**, và được phân loại để đảm bảo có đủ các tầng phòng thủ:

| Loại | Câu hỏi | Ví dụ |
|---|---|---|
| **Phòng ngừa** | Làm sao để không xảy ra nữa? | Sửa N+1 bằng một truy vấn có JOIN |
| **Phát hiện** | Làm sao biết sớm hơn? | Cảnh báo khi `hikaricp_connections_pending` > 0 kéo dài 2 phút (ticket) |
| **Giảm thiểu** | Lần sau làm sao giảm ảnh hưởng nhanh hơn? | Bổ sung runbook; một lệnh bật waiting room |
| **Quy trình** | Thay đổi cách làm việc | Đóng băng deploy 24 giờ trước sự kiện lớn; test tải bắt buộc cho thay đổi luồng ghế |

❌ "Cẩn thận hơn khi review." Không đo được, không ai làm được, không thay đổi gì.
✅ "Thêm test đếm số truy vấn cho `GET /seats` (≤ 2 truy vấn mỗi request), chạy trong CI. Phụ trách: Minh. Hạn: 2027-03-08. Issue #142."

Postmortem không có hành động được **làm thật** chỉ là một bài văn.

---

## 9. Postmortem mẫu hoàn chỉnh

Dưới đây là postmortem đầy đủ của sự cố mục 6. Ở M9, bạn sẽ viết một tài liệu như vậy vào `docs/postmortems/`.

````markdown
# Postmortem: Khách không giữ được ghế trong đợt mở bán Rock Night

| | |
|---|---|
| Ngày sự cố | 2027-03-01 |
| Mức | SEV1 |
| Thời gian ảnh hưởng | 20:01–20:27 (26 phút), giờ Việt Nam |
| Trạng thái | Hoàn tất, action item đang thực hiện |
| Tác giả | Minh · Review: Lan, Hà |
| Kênh sự cố | #incident-2027-03-01-rock-night |

## Tóm tắt
Trong 26 phút đầu đợt mở bán Rock Night, khoảng 22% request giữ ghế thất bại với lỗi 500.
Nguyên nhân gần là connection pool DB của API bão hòa, do bản v1.7.0 (deploy cùng ngày)
khiến trang sơ đồ ghế chạy 6 truy vấn nối tiếp mỗi request. Sự cố được giảm thiểu bằng
waiting room và rollback về v1.6.3. Không có mất mát hay sai lệch dữ liệu.

## Ảnh hưởng
- Khoảng 154.000 request giữ ghế lỗi (ước lượng từ metric), ảnh hưởng ước tính vài nghìn khách.
- Tiêu khoảng 10 lần error budget 30 ngày của SLO hold-availability (99,5%).
- 27 yêu cầu hỗ trợ; 2 khách bị trừ tiền nhưng chưa có vé, đã xử lý xong lúc 21:30.
- Không có ghế nào bị bán trùng (đã kiểm tra lúc 20:48).

## Phát hiện
Cảnh báo HoldAvailabilityFastBurn lúc 20:05, 4 phút sau khi bắt đầu ảnh hưởng.
Cảnh báo hoạt động đúng thiết kế. Tuy nhiên vì lưu lượng mở bán cao gấp ~100 lần bình thường,
khi cảnh báo kêu thì budget cả tháng (15.000 request) đã bị tiêu hết.

## Dòng thời gian
(Bảng đầy đủ như mục 6.2 của bài G7.05: từ 17:30 deploy v1.7.0 đến 20:52 cập nhật cuối.)

## Nguyên nhân
1. v1.7.0 thêm giá theo khu vào GET /events/{id}/seats bằng cách gọi repository một lần cho
   mỗi khu (6 truy vấn nối tiếp), giữ một kết nối DB lâu hơn ~6 lần so với trước.
2. Ở ~480 request/giây, 3 instance × 10 kết nối không đủ; POST /holds phải xếp hàng chờ
   kết nối, quá 30 giây (connectionTimeout mặc định của HikariCP) thì thất bại.
3. Khách tải lại trang khi gặp lỗi, làm lưu lượng tăng thêm (vòng xoáy thử lại).

## Yếu tố góp phần
- Test hiệu năng của v1.7.0 chạy ở 20 request/giây; không có bài test tải mô phỏng đợt mở bán.
- Review không có bước hoặc công cụ kiểm tra số truy vấn mỗi request.
- Không có quy định đóng băng deploy trước sự kiện lớn; deploy 2,5 giờ trước giờ mở bán.
- Xem sơ đồ ghế và giữ ghế dùng chung một pool kết nối: tính năng phụ có thể bóp nghẹt luồng chính.
- Runbook chưa có nhánh "pool bão hòa"; mất 13 phút từ phát hiện tới quyết định giảm thiểu.

## Điều đã làm tốt
- Tuyên bố SEV1 và phân vai trong 5 phút sau khi xác nhận.
- IC từ chối tăng pool lên 50 vì sẽ vượt max_connections của Postgres.
- Waiting room và rollback đều hoạt động như thiết kế; mở lại lưu lượng từng bước.
- Kiểm tra bất biến dữ liệu trước khi tuyên bố khôi phục.
- Cập nhật cho khách đúng hẹn (20:14, 20:30, 20:52).

## Điều chưa tốt / gặp may
- Gặp may: Postgres còn dư CPU. Nếu DB cũng quá tải, rollback có thể chưa đủ.
- Status page cập nhật thủ công, mất 4 phút để đăng.

## Hành động khắc phục
| # | Hành động | Loại | Phụ trách | Hạn | Issue |
|---|---|---|---|---|---|
| 1 | Viết lại truy vấn sơ đồ ghế thành 1 truy vấn có JOIN | Phòng ngừa | Minh | 03-05 | #140 |
| 2 | Test đếm truy vấn: GET /seats ≤ 2 truy vấn/request, chạy trong CI | Phòng ngừa | Minh | 03-08 | #142 |
| 3 | Kịch bản k6 mô phỏng đợt mở bán (500 req/s), bắt buộc trước release chạm luồng ghế | Phòng ngừa | Lan | 03-15 | #143 |
| 4 | Tách pool kết nối cho đọc sơ đồ ghế và cho giữ/xác nhận | Giảm thiểu | Lan | 03-22 | #144 |
| 5 | Cảnh báo ticket: hikaricp_connections_pending > 0 liên tục 2 phút | Phát hiện | Hà | 03-08 | #145 |
| 6 | Bổ sung nhánh "pool bão hòa → rollback trước" vào runbook | Giảm thiểu | Minh | 03-04 | #146 |
| 7 | Quy định đóng băng deploy 24 giờ trước sự kiện có > 10.000 khách đăng ký | Quy trình | Lan | 03-10 | #147 |
| 8 | Giảm connectionTimeout của luồng giữ ghế xuống 3 giây để thất bại nhanh, kèm thông báo "thử lại sau" | Giảm thiểu | Hà | 03-15 | #148 |

## Bài học
- Đợt mở bán là bài kiểm tra tải thật; mọi thay đổi luồng ghế phải qua bài kiểm tra tải giống vậy trước.
- Với lưu lượng dồn cục, phòng ngừa quan trọng hơn phát hiện (xem G7.04 mục 7.5).
- "Rollback trước, điều tra sau" khi sự cố bắt đầu sau một lần deploy.
````

Vài điều để ý trong mẫu này:

- **Không có tên người** trong phần nguyên nhân. Tên chỉ xuất hiện ở dòng thời gian (ai làm gì) và cột phụ trách.
- Có mục **"gặp may"**: những chỗ suýt tệ hơn. Đây thường là nơi tìm ra sự cố **tiếp theo**.
- Hành động #8 đáng suy nghĩ: chờ 30 giây rồi mới lỗi làm khách đợi lâu và giữ thread lâu. **Thất bại nhanh** (fail fast) với thông báo rõ ràng tốt hơn cho cả khách lẫn hệ thống ([G4.12](../gd4-backend/12-idempotency-retry.md)).

### 9.1. Họp review postmortem

Sau khi viết, tổ chức một buổi review ngắn (30–60 phút) với những người liên quan. Mục đích: kiểm tra dòng thời gian có đúng không, bổ sung yếu tố góp phần, thống nhất hành động. Người dẫn buổi họp chặn ngay mọi câu đổ lỗi bằng câu hỏi "hệ thống nào đã cho phép điều đó?". Sau đó **chia sẻ rộng**: người khác học được từ sự cố của bạn mà không phải tự trải qua.

---

## 10. Chủ động: game day và chaos engineering

Đợi sự cố thật để học thì đắt. Hai cách học **trước**:

- **Game day**: một buổi diễn tập sự cố có kế hoạch. Ví dụ: "Chiều thứ Sáu, trên staging, ta sẽ tắt Redis 10 phút, xem hệ thống và người trực phản ứng thế nào." Kiểm tra cả **hệ thống** (có chạy ở chế độ suy giảm không) lẫn **con người và tài liệu** (cảnh báo có kêu không, runbook có đúng không).
- **Chaos engineering**: cố ý gây lỗi có kiểm soát (giết instance, thêm độ trễ mạng, làm đầy ổ đĩa) để tìm điểm yếu trước khi chúng tự lộ ra. Netflix nổi tiếng với công cụ Chaos Monkey, ngẫu nhiên tắt máy chủ production trong giờ làm việc.

Một game day tốt có:

| Phần | Ví dụ cho TicketHub M9 |
|---|---|
| **Giả thuyết** | "Khi Redis tắt, giữ ghế vẫn chạy (chậm hơn) nhờ đọc thẳng Postgres; cảnh báo latency kêu trong 10 phút" |
| **Phạm vi** (blast radius) | Chỉ staging; chỉ Redis; tối đa 15 phút |
| **Điều kiện dừng** | Nếu Postgres CPU > 90% hoặc dữ liệu có dấu hiệu sai: dừng ngay, bật lại Redis |
| **Quan sát** | Dashboard, cảnh báo nào kêu, lúc nào, runbook có dẫn đúng không |
| **Kết quả** | So với giả thuyết. Sai chỗ nào → một postmortem (diễn tập) + hành động khắc phục |

---

## 11. Luyện tập

### Bài 1: phân loại mức nghiêm trọng

| # | Tình huống |
|---|---|
| a | 3 khách báo bị trừ tiền nhưng không có booking |
| b | Email xác nhận trễ 40 phút, booking vẫn đúng |
| c | Trang quản trị của người tổ chức không xuất được báo cáo CSV |
| d | Một ghế VIP có hai booking hợp lệ |
| e | 15% request giữ ghế lỗi trong đợt mở bán |
| f | Log chứa số điện thoại khách ở dạng đầy đủ, phát hiện khi đang review |

<details>
<summary>Đáp án</summary>

- (a) **SEV1** hoặc ít nhất SEV2 nghiêng về SEV1: tiền của khách bị lệch so với dữ liệu, có thể nhiều hơn 3 người chưa báo. Khi nghi ngờ, chọn cao.
- (b) SEV2 (hoặc SEV3 nếu đã có hướng xử lý và không lan rộng).
- (c) SEV3.
- (d) **SEV1**: vi phạm bất biến, sai dữ liệu. Có thể còn ghế khác.
- (e) **SEV1**.
- (f) Sự cố **bảo mật/quyền riêng tư**: thường xử lý theo quy trình riêng; mức phụ thuộc phạm vi (log có ra ngoài hệ thống không, ai đọc được). Ít nhất SEV2, dừng việc ghi ngay và xóa/che dữ liệu đã ghi ([G7.01](01-logging.md)).

</details>

### Bài 2: tính các mốc thời gian

Dòng thời gian một sự cố email: 09:10 worker bắt đầu crash khi khởi động (sau một lần đổi secret lúc 09:05). 09:40 cảnh báo `EmailBacklogOld` kêu (ticket). 10:15 có người mở ticket ra xem. 10:25 phát hiện thiếu biến `SMTP_PASSWORD`, sửa cấu hình. 10:28 worker chạy lại, bắt đầu gửi bù. 10:52 hàng đợi về 0. Tính MTTD, MTTA, thời gian giảm thiểu, thời gian khôi phục. Chỗ nào cải thiện được nhiều nhất?

<details>
<summary>Đáp án</summary>

- MTTD: 09:10 → 09:40 = **30 phút** (cảnh báo cần message cũ hơn 10 phút, cộng thời gian đánh giá).
- MTTA: 09:40 → 10:15 = **35 phút** (ticket, không gọi ai).
- Giảm thiểu: 09:10 → 10:28 = **78 phút** (worker chạy lại, email mới bắt đầu đi).
- Khôi phục: 09:10 → 10:52 = **102 phút**.

Cải thiện lớn nhất: **phát hiện ngay lúc 09:10**. Worker crash khi khởi động là tín hiệu rõ ràng (container khởi động lại liên tục), và nguyên nhân là một thay đổi (đổi secret) lúc 09:05. Hành động: ứng dụng kiểm tra cấu hình bắt buộc lúc khởi động và in lỗi rõ ràng (fail fast); quy trình đổi secret có bước kiểm tra worker sau khi đổi. MTTA dài vì là ticket: hợp lý với SLO email-freshness 99%, nhưng đáng xem lại nếu email trễ hơn 1 giờ.

</details>

### Bài 3: viết lại cho không đổ lỗi

1. "Hà quên cập nhật cấu hình worker khi đổi tên secret."
2. "Đội QA không test kịch bản này."
3. "Lan quyết định rollback quá muộn."

<details>
<summary>Đáp án gợi ý</summary>

1. "Secret được đổi tên lúc 09:05. Cấu hình worker tham chiếu tên cũ. Quy trình đổi secret không có danh sách các nơi đang dùng secret, và worker không báo lỗi cấu hình rõ ràng khi khởi động."
2. "Bộ test không có kịch bản [X]. Không có tiêu chí nào yêu cầu test kịch bản này cho loại thay đổi đó."
3. "Quyết định rollback được đưa ra lúc 20:18, 13 phút sau cảnh báo. Lúc đó chưa có thông tin rằng sự cố bắt đầu sau deploy cho tới 20:15, và runbook chưa có hướng dẫn 'rollback trước' cho tình huống này."

</details>

### Bài 4: viết một runbook

Viết runbook ngắn cho cảnh báo `EmailBacklogOld` (tuổi message cũ nhất trong queue email > 10 phút), theo cấu trúc mục 7.2: ý nghĩa, ảnh hưởng, kiểm tra nhanh, cây quyết định, giảm thiểu, chuyển cấp, điều kiện khôi phục.

<details>
<summary>Đáp án gợi ý</summary>

- **Ý nghĩa:** email xác nhận đang trễ hơn 10 phút. Booking **vẫn đúng**, khách chỉ chưa nhận email. Thường là SEV2.
- **Kiểm tra nhanh:** worker có chạy không (container đang `Up` hay khởi động lại liên tục)? Log lỗi của worker 15 phút gần nhất (lọc theo `service=email-worker level=ERROR`)? Nhà cung cấp SMTP có trang trạng thái báo lỗi, hay đang giới hạn tốc độ (lỗi 4xx từ SMTP)? Có thay đổi cấu hình/secret gần đây không?
- **Cây quyết định:** worker crash khi khởi động → xem lỗi cấu hình, sửa, khởi động lại. Worker chạy nhưng SMTP lỗi → chuyển sang nhà cung cấp dự phòng nếu có; nếu không, chờ và theo dõi (message không mất). Worker chạy, SMTP ổn nhưng chậm → tăng số worker.
- **Không làm:** xóa message khỏi queue để "hết cảnh báo".
- **Dead letter queue** ([G4.11](../gd4-backend/11-message-queue.md)): sau khi sửa, xử lý lại message trong DLQ.
- **Chuyển cấp:** sau 30 phút không cải thiện, hoặc backlog > 1 giờ.
- **Khôi phục khi:** tuổi message cũ nhất < 1 phút, DLQ trống hoặc đã xử lý.

</details>

### Bài 5: chấm một postmortem tệ

```markdown
# Postmortem: sự cố tối qua
Tối qua web bị lỗi khoảng 1 tiếng. Nguyên nhân là do Tuấn deploy code có bug.
Đã rollback. Bài học: mọi người cần cẩn thận hơn khi deploy.
Hành động: Tuấn sẽ test kỹ hơn.
```

Liệt kê ít nhất 6 vấn đề.

<details>
<summary>Đáp án</summary>

1. Không có thời gian cụ thể (bắt đầu, phát hiện, giảm thiểu, khôi phục), không có dòng thời gian.
2. Không định lượng ảnh hưởng: bao nhiêu khách, chức năng nào, budget tiêu bao nhiêu, dữ liệu có sai không.
3. **Đổ lỗi cá nhân** ("do Tuấn"), không hỏi vì sao hệ thống cho phép bug lên production.
4. Không có yếu tố góp phần (test, review, quy trình deploy, cảnh báo).
5. Không nói phát hiện thế nào, mất bao lâu.
6. "Cẩn thận hơn" không phải hành động đo được.
7. Hành động duy nhất giao cho một cá nhân, không có hạn, không có issue, không có loại (phòng ngừa/phát hiện/giảm thiểu).
8. Không có "điều đã làm tốt" (rollback hoạt động là điều nên ghi nhận và giữ).
9. Không có mức nghiêm trọng, tác giả, người review.

</details>

---

## 12. Áp dụng vào TicketHub

### 12.1. M6: runbook cho mỗi cảnh báo

Theo [roadmap](../../SWE-Roadmap.md), M6 có đầu ra "runbook". Cấu trúc gợi ý:

```
docs/runbooks/
├── README.md                     ← danh sách cảnh báo ↔ runbook, định nghĩa SEV1–SEV3
├── hold-availability-burn.md     ← như mục 7.2
├── booking-latency-burn.md
├── email-backlog-old.md          ← Bài 4
└── api-down.md
```

Quyết định cần ghi lại:

| Quyết định | Gợi ý | Phương án khác |
|---|---|---|
| Runbook ở đâu | Trong repo (`docs/runbooks/`), review qua PR như code | Wiki riêng: dễ sửa hơn nhưng dễ lỗi thời, không có lịch sử review |
| Link từ cảnh báo | `annotations.runbook` trỏ tới file trong repo | |
| Định nghĩa mức | Bảng mục 3 trong `docs/runbooks/README.md` | |

**Kiểm tra runbook** bằng cách gây đúng lỗi đó trên staging (như G7.03 mục 12.4) và làm theo runbook **từng chữ**, không dùng hiểu biết riêng. Chỗ nào phải "tự hiểu ngầm" là chỗ cần viết thêm.

### 12.2. M9: game day và postmortem

M9 có đầu ra **postmortem**. Kế hoạch gợi ý:

1. Chọn 2–3 kịch bản cho game day trên staging: tắt Redis; làm chậm Postgres (ví dụ thêm độ trễ mạng); giết worker giữa lúc có booking; deploy một bản cố ý có N+1 rồi chạy k6 mô phỏng mở bán.
2. Với mỗi kịch bản: viết giả thuyết, phạm vi, điều kiện dừng (mục 10) **trước** khi chạy.
3. Chạy, ghi dòng thời gian **có giờ** (vai Scribe).
4. Viết postmortem vào `docs/postmortems/YYYY-MM-DD-<tên>.md` theo mẫu mục 9, ghi rõ là **diễn tập**.
5. Tạo issue cho mọi hành động khắc phục; làm ít nhất các hành động phòng ngừa quan trọng nhất.

Một postmortem tốt, trung thực về những gì chưa tốt, là tài liệu rất giá trị trong portfolio: nó cho nhà tuyển dụng thấy bạn suy nghĩ như một kỹ sư vận hành hệ thống thật.

### 12.3. Kiểm tra trước khi coi là xong

| # | Kiểm tra |
|---|---|
| 1 | Mỗi cảnh báo trong Alertmanager có link runbook tồn tại thật |
| 2 | Mỗi runbook đã được làm theo ít nhất một lần trong game day |
| 3 | Postmortem có đủ: tóm tắt, ảnh hưởng định lượng, dòng thời gian có giờ, nguyên nhân, yếu tố góp phần, điều làm tốt, hành động có loại/phụ trách/hạn/issue |
| 4 | Không có câu đổ lỗi cá nhân trong phần nguyên nhân |
| 5 | Ít nhất một hành động khắc phục đã được làm và merge |

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Tìm nguyên nhân gốc trong khi khách vẫn đang lỗi | Kéo dài thiệt hại | Giảm thiểu trước (mục 5.1) |
| Mọi người cùng sửa, không ai điều phối | Thao tác chồng chéo, không biết cái gì có tác dụng | IC điều phối, Ops thực hiện |
| IC tự tay sửa | Mất góc nhìn toàn cảnh | IC chỉ điều phối |
| Vá vội lên production không qua CI | Thêm một sự cố chồng lên sự cố | Rollback hoặc tắt flag; bản sửa đi qua quy trình bình thường |
| Mở lại toàn bộ lưu lượng ngay khi thấy ổn | Hệ thống đang yếu có thể sập lại | Mở từng bước, theo dõi |
| Tuyên bố khôi phục khi chưa kiểm tra dữ liệu | Sai dữ liệu âm thầm | Kiểm tra bất biến trước |
| Không cập nhật khách, hoặc hứa giờ khắc phục | Mất niềm tin | Cập nhật đều, hẹn giờ cập nhật tiếp, không hứa giờ sửa |
| Postmortem đổ lỗi cá nhân | Người ta giấu thông tin, tổ chức không học được | Blameless, hỏi về hệ thống |
| Một "nguyên nhân gốc" duy nhất | Bỏ sót các yếu tố khác | Thêm mục yếu tố góp phần |
| Hành động kiểu "cẩn thận hơn" | Không đo được, không thay đổi gì | Cụ thể, có người, có hạn, có issue |
| Runbook lỗi thời | Người trực làm sai một cách tự tin | Cập nhật sau mỗi lần dùng; kiểm tra trong game day |

---

## 14. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Bạn là người trực, cảnh báo kêu giữa đợt cao điểm. Bạn làm gì trong 15 phút đầu?</summary>

Xác nhận cảnh báo để không bị chuyển cấp. Xem dashboard để đánh giá ảnh hưởng và phân loại mức; nếu nghiêm trọng thì tuyên bố sự cố, mở kênh riêng, gọi người làm IC. Hỏi "có gì vừa thay đổi?" (deploy, cấu hình, lưu lượng, phụ thuộc). Mở runbook của cảnh báo. Ưu tiên giảm thiểu: nếu sự cố bắt đầu sau một lần deploy thì rollback trước, điều tra sau; nếu do lưu lượng thì giới hạn tải. Ghi dòng thời gian, đảm bảo có người cập nhật cho khách.

</details>

<details>
<summary><b>Q2.</b> Vì sao Incident Commander không nên tự tay sửa lỗi?</summary>

Người đang tập trung gõ lệnh và đọc log sẽ mất bức tranh tổng thể: không ai điều phối việc của những người khác, không ai nhắc cập nhật khách, không ai đặt câu hỏi "đã 15 phút rồi, có nên rollback chưa?". IC giữ góc nhìn toàn cục, ra quyết định và có thể từ chối những thay đổi nguy hiểm mà người đang căng thẳng xử lý dễ đề xuất.

</details>

<details>
<summary><b>Q3.</b> Postmortem không đổ lỗi là gì? Có phải là không ai chịu trách nhiệm?</summary>

Là phân tích sự cố với giả định mọi người đã hành động hợp lý với thông tin họ có, và tập trung vào việc hệ thống (công cụ, quy trình, thiết kế) đã cho phép lỗi gây hậu quả thế nào. Lý do là thực dụng: đổ lỗi khiến người ta giấu thông tin và không thay đổi hoàn cảnh đã gây lỗi. Vẫn có trách nhiệm: mỗi hành động khắc phục có người phụ trách và hạn chót; chỉ là trách nhiệm hướng tới sửa hệ thống, không phải phạt người.

</details>

<details>
<summary><b>Q4.</b> Một postmortem tốt có những phần nào?</summary>

Tóm tắt; ảnh hưởng định lượng (bao nhiêu người dùng, bao lâu, error budget, dữ liệu); cách phát hiện; dòng thời gian có giờ; nguyên nhân; các yếu tố góp phần; điều đã làm tốt và chỗ gặp may; hành động khắc phục cụ thể có loại (phòng ngừa, phát hiện, giảm thiểu, quy trình), người phụ trách, hạn và issue; bài học. Sau đó có buổi review và được chia sẻ rộng.

</details>

<details>
<summary><b>Q5.</b> Kỹ thuật 5 Whys có hạn chế gì?</summary>

Nó đi theo một chuỗi nhân quả duy nhất, nên dễ dừng ở một "nguyên nhân gốc" và bỏ qua các yếu tố khác cùng góp phần; chuỗi cũng phụ thuộc người hỏi và có thể dừng ở "lỗi con người". Nên dùng nó như một công cụ khởi đầu, bổ sung bằng danh sách yếu tố góp phần, và mỗi khi câu trả lời là một con người thì hỏi tiếp về hệ thống quanh người đó.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- Vòng đời: bắt đầu → phát hiện → xác nhận → giảm thiểu → khôi phục → postmortem → khắc phục. Ghi rõ mốc khi báo MTTD, MTTA, MTTR.
- Mức nghiêm trọng định nghĩa sẵn; nghi ngờ thì chọn cao; sai dữ liệu luôn nghiêm trọng.
- Vai trò: IC điều phối (không tự sửa), Ops thực hiện, Comms cập nhật đều, Scribe ghi dòng thời gian.
- Giảm thiểu trước, tìm nguyên nhân sau. Câu hỏi đầu tiên: "có gì vừa thay đổi?". Rollback một thay đổi vô tội rẻ hơn ngồi chứng minh nó vô tội.
- Runbook: cho một cảnh báo, từng bước, có lệnh cụ thể, cây quyết định, chuyển cấp; cập nhật sau mỗi lần dùng.
- Postmortem blameless: hỏi về hệ thống, không về người; có yếu tố góp phần; hành động đo được có người, hạn, issue.
- Game day: giả thuyết, phạm vi, điều kiện dừng; học trước khi sự cố thật dạy bạn.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Ưu tiên số 1 trong sự cố? | Giảm thiểu ảnh hưởng tới khách |
| Câu hỏi đầu tiên khi điều tra? | "Có gì vừa thay đổi?" |
| IC có tự tay sửa không? | Không |
| MTTD đo từ đâu đến đâu? | Bắt đầu ảnh hưởng → phát hiện |
| Bốn loại hành động khắc phục? | Phòng ngừa, phát hiện, giảm thiểu, quy trình |
| Vì sao blameless? | Đổ lỗi khiến người ta giấu thông tin; không thay đổi hoàn cảnh gây lỗi |
| Hạn chế của 5 Whys? | Chỉ một chuỗi; bỏ sót yếu tố góp phần |
| Runbook lỗi thời nguy hiểm thế nào? | Người trực làm sai một cách tự tin |
| Ba thành phần bắt buộc của một game day? | Giả thuyết, phạm vi (blast radius), điều kiện dừng |
| Trước khi tuyên bố khôi phục một SEV1 liên quan ghế? | Kiểm tra bất biến dữ liệu (không ghế nào bán trùng) |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người quản lý: **"Vì sao sau sự cố Rock Night, chúng ta không kỷ luật ai, mà lại đặt ra quy định đóng băng deploy và thêm bài test tải?"**

## Đọc thêm

- *Site Reliability Engineering* (Google, đọc miễn phí tại sre.google/books), chương 14 "Managing Incidents" và chương 15 "Postmortem Culture: Learning from Failure".
- *The Site Reliability Workbook* (Google), chương 9 "Incident Response" và chương 10 "Postmortem Culture".
- PagerDuty Incident Response Documentation (response.pagerduty.com): vai trò, mẫu thông báo, mẫu postmortem.
- Tuyển tập postmortem công khai: repo `danluu/post-mortems` trên GitHub.
- Sidney Dekker, *The Field Guide to Understanding 'Human Error'*: nền tảng của tư duy không đổ lỗi.
- *Chaos Engineering* (Casey Rosenthal, Nora Jones, O'Reilly, 2020).
