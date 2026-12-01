# G7.05 — Xử lý sự cố, postmortem, runbook

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: M6, M9 · Roadmap: GĐ7 "Incident management, postmortem không đổ lỗi, runbook"

## Vì sao cần?

Sự cố **chắc chắn sẽ xảy ra**. Khác biệt giữa đội giỏi và đội kém không phải là có sự cố hay không, mà là: khôi phục nhanh thế nào, phối hợp có rối loạn không, và **có học được gì để sự cố đó không lặp lại** không.

## 1. Vòng đời sự cố

```
Phát hiện → Phân loại → Giảm thiểu → Khôi phục → Postmortem → Hành động khắc phục
(cảnh báo,   (mức độ,     (rollback,    (xác nhận      (học)       (sửa nguyên nhân gốc)
 người dùng)  ai xử lý)    tắt flag)     đã ổn)
```

Thời gian quan trọng: **MTTD** (phát hiện), **MTTR** (khôi phục). Chỉ số DORA "time to restore" ([G6.02](../gd6-devops/02-ci-cd.md)).

## 2. Mức độ nghiêm trọng

| Mức | Ví dụ TicketHub | Phản ứng |
|---|---|---|
| **SEV1** | Không ai mua được vé giữa đợt mở bán; ghế bị bán hai lần; rò rỉ dữ liệu | Mọi người liên quan vào ngay; thông báo khách hàng |
| **SEV2** | Email xác nhận chậm 1 giờ; một tính năng phụ hỏng | Người trực xử lý ngay |
| **SEV3** | Lỗi nhỏ, có cách tránh | Xử lý trong giờ làm việc |

## 3. Trong lúc sự cố

**Ưu tiên số 1: giảm thiểu ảnh hưởng, không phải tìm nguyên nhân gốc.**

Các "nút" giảm thiểu nhanh, nên chuẩn bị sẵn:
- **Rollback** về phiên bản trước ([G6.06](../gd6-devops/06-chien-luoc-deploy.md)).
- **Tắt feature flag**.
- **Scale** thêm instance.
- **Rate limit** / bật hàng đợi vào cửa (waiting room) ([G9.04](../gd9-system-design/04-rate-limiting-resilience.md)).
- **Chuyển** sang bản sao DB / region khác.

Câu hỏi đầu tiên: "**Có gì vừa thay đổi không?**" (deploy, cấu hình, lưu lượng, phụ thuộc bên ngoài). Phần lớn sự cố đến từ thay đổi.

### Vai trò (cho sự cố lớn)
| Vai trò | Việc |
|---|---|
| **Incident Commander** | Điều phối, ra quyết định, **không tự tay sửa** |
| **Operations lead** | Thực hiện thao tác kỹ thuật |
| **Communications** | Cập nhật cho người liên quan, khách hàng (status page) đều đặn |
| **Scribe** | Ghi lại dòng thời gian: ai làm gì lúc mấy giờ |

Một kênh chat riêng cho sự cố; ghi lại mọi quyết định và thao tác. Người làm một mình (dự án cá nhân) vẫn nên ghi dòng thời gian.

## 4. Runbook

Tài liệu từng bước cho một tình huống cụ thể, để người trực lúc 3 giờ sáng (đang buồn ngủ, chưa từng gặp lỗi này) xử lý được.

```markdown
# Runbook: Tỉ lệ lỗi giữ ghế cao (HoldApiHighErrorRate)

## Ý nghĩa
> 1% request POST /holds trả 5xx trong 5 phút. Khách không giữ được ghế.

## Kiểm tra nhanh (5 phút)
1. Dashboard API: lỗi tăng từ lúc nào? Trùng với deploy? (xem lịch sử deploy trên GitHub Actions)
2. Dashboard DB: connection pool đang chờ? Khóa? CPU?
3. Log: `level=ERROR uri=/events/{id}/holds` trong 15 phút — lỗi gì nhiều nhất?

## Giảm thiểu
- Vừa deploy → rollback: chạy workflow "Deploy" với tag phiên bản trước.
- Connection pool cạn → scale API giảm / tăng pool tạm thời (xem mục X); kiểm tra truy vấn chậm.
- DB không phản hồi → xem runbook "postgres-down".

## Chuyển cấp
Không cải thiện sau 15 phút → gọi người dự phòng.
```

Runbook tốt được **dùng và cập nhật** sau mỗi sự cố. Bước nào lặp lại nhiều → tự động hóa nó.

## 5. Postmortem không đổ lỗi (blameless)

Sau sự cố, viết postmortem. **Blameless** nghĩa là: tìm hiểu **hệ thống** đã cho phép lỗi xảy ra thế nào, không tìm **người** để phạt. Nếu người ta sợ bị phạt, họ sẽ giấu thông tin, và tổ chức không học được gì.

"Bạn A chạy nhầm lệnh xóa bảng" → câu hỏi đúng: "Vì sao một lệnh xóa bảng production chạy được mà không có xác nhận, không có backup gần, và quyền của A cho phép điều đó?"

### Template
```markdown
# Postmortem: Ghế bị giữ trùng trong đợt mở bán 2026-11-20

**Mức độ:** SEV1 · **Thời gian ảnh hưởng:** 10:00–10:23 (23 phút) · **Tác giả:** ... · **Trạng thái:** Hoàn tất

## Tóm tắt
37 ghế bị giữ bởi hai khách cùng lúc; 12 khách đã thanh toán cho ghế không còn.

## Ảnh hưởng
37 ghế, 12 khách bị hoàn tiền, 1 bài đăng phàn nàn trên mạng xã hội.

## Dòng thời gian (UTC+7)
- 09:45 Deploy v1.4.0 (đổi cache sơ đồ ghế sang Redis)
- 10:00 Mở bán
- 10:07 Khách đầu tiên báo lỗi qua hỗ trợ
- 10:15 Người trực xác nhận; bắt đầu điều tra
- 10:21 Rollback về v1.3.2
- 10:23 Không còn giữ trùng mới

## Nguyên nhân gốc
Kiểm tra "ghế còn trống" đọc từ cache Redis (có thể cũ), rồi mới ghi xuống DB mà không có khóa hay điều kiện phiên bản.

## Yếu tố góp phần
- Không có test đồng thời cho đường đi mới.
- Không có cảnh báo cho bất biến "một ghế – một người giữ".
- Deploy 15 phút trước đợt mở bán lớn.

## Điều làm tốt
Rollback trong 2 phút sau khi xác định.

## Hành động khắc phục
| Hành động | Loại | Người phụ trách | Issue |
| Kiểm tra tình trạng ghế bằng câu UPDATE có điều kiện trong DB | Phòng ngừa | ... | #… |
| Test 100 luồng cho mọi đường đi giữ ghế | Phát hiện | ... | #… |
| Metric + cảnh báo "ghế bị giữ trùng" | Phát hiện | ... | #… |
| Đóng băng deploy 2 giờ trước đợt mở bán lớn | Quy trình | ... | #… |
```

- Phân tích nguyên nhân: kỹ thuật **5 Whys** (hỏi "vì sao" liên tục), nhưng nhớ rằng sự cố thường có **nhiều** yếu tố góp phần, không chỉ một "nguyên nhân gốc".
- Hành động khắc phục phải **cụ thể, có người phụ trách, có issue**, và được làm thật. Postmortem không có hành động = bài văn.
- Chia sẻ rộng rãi: người khác học được từ sự cố của bạn.

## 6. Chủ động: game day và chaos engineering

- **Game day**: diễn tập sự cố có kế hoạch ("hôm nay ta tắt Redis trên staging, xem hệ thống và đội phản ứng thế nào").
- **Chaos engineering**: cố ý gây lỗi có kiểm soát (giết instance, thêm độ trễ mạng) để tìm điểm yếu trước khi chúng tự lộ ra.

## Trong TicketHub

| Mốc | Việc |
|---|---|
| M6 | `docs/runbooks/` cho mỗi cảnh báo |
| M9 | Game day trên staging: tắt Redis, làm chậm PostgreSQL, giết worker; viết **postmortem** thật cho một sự cố (diễn tập hoặc thật) — đây là tài liệu rất giá trị trong portfolio |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Tìm nguyên nhân gốc trong khi người dùng vẫn đang lỗi | Giảm thiểu trước |
| Mọi người cùng sửa, không ai điều phối | Incident Commander |
| Postmortem đổ lỗi cá nhân | Blameless, tập trung vào hệ thống |
| Hành động khắc phục không ai làm | Có người phụ trách, có issue, theo dõi |
| Runbook lỗi thời | Cập nhật sau mỗi lần dùng |

## Tóm tắt

- Phát hiện → phân loại → giảm thiểu → khôi phục → postmortem → khắc phục.
- Giảm thiểu trước; câu hỏi đầu tiên: "có gì vừa thay đổi?".
- Runbook cho từng cảnh báo; tự động hóa bước lặp lại.
- Postmortem blameless, có dòng thời gian, yếu tố góp phần, hành động cụ thể.

## Bài tập

1. Dùng 5 Whys cho: "Email xác nhận không được gửi trong 2 giờ".
2. Viết runbook ngắn cho cảnh báo "hàng chờ email > 10.000 message".
3. Vì sao Incident Commander không nên tự tay sửa lỗi?

<details>
<summary>Xem đáp án</summary>

1. Vì sao không gửi? Worker không xử lý message. → Vì sao? Worker crash liên tục khi khởi động. → Vì sao? Thiếu biến `SMTP_PASSWORD`. → Vì sao? Secret bị đổi tên trong lần deploy trước mà không cập nhật cấu hình worker. → Vì sao? Không có kiểm tra cấu hình lúc khởi động (fail fast) hiển thị rõ, và không có cảnh báo cho "worker không tiêu thụ message". Hành động: fail fast + thông báo rõ; cảnh báo độ dài hàng chờ / tuổi message cũ nhất; checklist khi đổi secret.
2. Ý nghĩa (email bị chậm, không mất); kiểm tra: worker có chạy không, log lỗi worker, dịch vụ SMTP có lỗi/giới hạn tốc độ không; giảm thiểu: khởi động lại / scale worker, chuyển nhà cung cấp email dự phòng; message nằm trong DLQ thì xử lý lại sau khi sửa ([G4.11](../gd4-backend/11-message-queue.md)).
3. Người đang tập trung sửa lỗi sẽ mất bức tranh tổng thể: không ai điều phối, không ai thông báo, không ai quyết định khi nào rollback. IC giữ góc nhìn toàn cục.

</details>

## Đọc thêm

- *Site Reliability Engineering* (Google), chương 14 (Managing Incidents), 15 (Postmortem Culture)
- PagerDuty Incident Response docs (response.pagerduty.com)
- danluu/post-mortems trên GitHub (tuyển tập postmortem thật)
