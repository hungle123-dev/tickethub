# G5.06 — Test plan, test case, Definition of Done

> Mức: 🟡 · Đọc trong: 30 phút · Học trước: M4 · Roadmap: GĐ5 "Test plan, test case, Definition of Done, regression"

## Vì sao cần?

Viết test từng chỗ một là cần, nhưng chưa đủ để trả lời câu hỏi của cả team trước khi phát hành: "**Chúng ta đã kiểm tra đủ chưa? Cái gì chưa kiểm tra? Rủi ro còn lại là gì?**" Test plan và Definition of Done trả lời câu đó.

## 1. Test plan

Tài liệu ngắn mô tả **chiến lược kiểm thử** cho một bản phát hành hoặc tính năng lớn.

```markdown
# Test plan — TicketHub v1.0 (M4)

## Phạm vi
Trong: giữ ghế, xác nhận, hủy, hết hạn hold, hàng chờ, API công khai.
Ngoài: thanh toán thật (dùng sandbox), app mobile.

## Rủi ro và mức ưu tiên
| Rủi ro | Ảnh hưởng | Khả năng | Cách kiểm thử |
| Bán trùng ghế | Rất cao | Trung bình | Unit + integration 100 luồng + load test kiểm tra bất biến |
| Hold không hết hạn | Cao | Thấp | Unit với Clock giả + integration với job |
| Đổi API làm hỏng frontend | Cao | Trung bình | Contract test |

## Các mức kiểm thử
Unit (domain) · Integration (PostgreSQL, Redis) · Contract (OpenAPI) · E2E (3 luồng) · Load (M8)

## Môi trường và dữ liệu
CI (Testcontainers), staging (dữ liệu giả 100 sự kiện × 2.000 ghế)

## Tiêu chí vào / ra
Vào: story đạt DoR, build xanh.
Ra: 0 lỗi mức nghiêm trọng mở, mọi E2E xanh, p99 đạt NFR.
```

Nguyên tắc cốt lõi: **kiểm thử theo rủi ro** (risk-based testing). Không thể test mọi thứ như nhau; dồn công sức vào chỗ **hỏng thì đau nhất** và **dễ hỏng nhất**.

## 2. Thiết kế test case

Một số kỹ thuật cho test đầu vào hiệu quả, không phải thử mọi giá trị:

### Phân lớp tương đương (equivalence partitioning)
Chia đầu vào thành nhóm mà hệ thống **xử lý như nhau**, mỗi nhóm thử một giá trị.
Số ghế trong một hold (cho phép 1–8): nhóm `< 1`, nhóm `1–8`, nhóm `> 8` → thử 0, 4, 12.

### Giá trị biên (boundary value analysis)
Lỗi hay nằm ở **biên**: thử 0, **1**, **8**, 9. Đây là chỗ hay sai `<` với `<=`, và cũng là chỗ mutation testing hay bắt được ([G5.05](05-chat-luong-code.md)).

### Bảng quyết định (decision table)
Khi kết quả phụ thuộc **tổ hợp** điều kiện:

| Hold còn hạn? | Đã confirm? | Đúng chủ? | Kết quả |
|---|---|---|---|
| Có | Không | Có | Tạo booking |
| Có | Có | Có | Trả booking cũ (idempotent) |
| Không | Không | Có | `HoldExpired` |
| — | — | Không | `Forbidden` |

### Chuyển trạng thái (state transition)
Mọi trạng thái × mọi hành động: đúng như `SeatTransitionTest` với ma trận 12 ô.

### Kiểm thử khám phá (exploratory testing)
Người dùng thử tự do có mục tiêu ("cố phá luồng hủy vé trong 30 phút"), ghi lại phát hiện. Bắt được thứ mà test viết sẵn không nghĩ tới.

## 3. Regression testing

**Hồi quy** = thứ đã chạy đúng bị hỏng sau một thay đổi. Bộ test tự động chạy trong CI mỗi PR chính là **bộ test hồi quy**. Mỗi bug sửa xong để lại một test ([G5.02](02-tdd.md)) → bộ hồi quy lớn dần đúng theo những chỗ từng hỏng.

## 4. Definition of Done (DoD)

Danh sách điều kiện **chung cho mọi story** để được gọi là "xong" ([G2.02](../gd2-quy-trinh/02-scrum-kanban.md)). Đề xuất cho TicketHub (gợi ý ghi vào `CONTRIBUTING.md` ở story DOC-02):

- [ ] Đạt mọi acceptance criteria của story
- [ ] Có unit test cho hành vi mới, gồm trường hợp biên và lỗi
- [ ] Integration test nếu chạm DB/hạ tầng (từ M3)
- [ ] `./mvnw verify` xanh ở máy và CI
- [ ] Không giảm coverage của `domain`
- [ ] PR nhỏ, tiêu đề Conventional Commits, mô tả có `Closes #...`
- [ ] Tự review theo checklist; mọi comment đã resolve
- [ ] Cập nhật tài liệu: README (lệnh mới), glossary (khái niệm mới), ADR (quyết định lớn)
- [ ] Story DSA: ghi CTDL, Big-O, phương án đã cân nhắc
- [ ] Đã merge vào `main`

**DoD khác acceptance criteria:** acceptance criteria riêng cho **từng story** ("giữ nhiều ghế all-or-nothing"); DoD áp dụng cho **mọi story** ("có test, CI xanh, đã review").

## 5. Báo cáo bug tốt

Template issue `bug.yml` của TicketHub. Một báo cáo bug tốt có:
- **Các bước tái hiện** chính xác (lệnh, dữ liệu).
- **Kết quả mong đợi** và **kết quả thực tế**.
- Môi trường (phiên bản, OS, JDK).
- Log, ảnh chụp.
- Mức độ nghiêm trọng (severity) và mức độ ưu tiên (priority): bán trùng ghế là nghiêm trọng nhất; lỗi chính tả thông báo là thấp.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Test mọi thứ đồng đều | Ưu tiên theo rủi ro |
| Chỉ thử giá trị "đẹp" ở giữa khoảng | Giá trị biên |
| "Xong" nhưng chưa có test, chưa merge | DoD rõ ràng, dùng thật |
| Sửa bug mà không để lại test | Test hồi quy |
| Bug report "không chạy được" | Bước tái hiện + mong đợi/thực tế |

## Tóm tắt

- Test plan: phạm vi, rủi ro, các mức kiểm thử, tiêu chí ra; kiểm thử theo rủi ro.
- Kỹ thuật: phân lớp tương đương, giá trị biên, bảng quyết định, chuyển trạng thái, khám phá.
- Bộ test tự động trong CI là bộ hồi quy; mỗi bug để lại một test.
- DoD áp dụng cho mọi story; acceptance criteria cho từng story.

## Bài tập

1. Thiết kế test case (phân lớp + biên) cho TTL hold, cho phép 60–900 giây.
2. Lập bảng quyết định cho "hủy booking": còn > 48 giờ hay không; booking đã hủy chưa; người hủy có phải chủ booking không.
3. Viết DoD cho riêng bạn (tối đa 8 dòng) và dán vào mô tả Project board.

<details>
<summary>Xem đáp án</summary>

1. Nhóm: < 60, 60–900, > 900. Giá trị: 59, 60, 61, 500, 899, 900, 901; thêm 0, số âm, null/thiếu (dùng mặc định 600).
2. | Không phải chủ | — | — | 403 |
   | Chủ | Đã hủy | — | trả kết quả cũ (idempotent) |
   | Chủ | Chưa hủy | > 48h | hủy, hoàn tiền |
   | Chủ | Chưa hủy | ≤ 48h | từ chối theo chính sách |
3. Tự làm; tham khảo danh sách ở phần 4.

</details>

## Đọc thêm

- ISTQB Foundation Level Syllabus (miễn phí): chương 4 (kỹ thuật thiết kế test)
- *Lessons Learned in Software Testing* (Kaner, Bach, Pettichord)
- *Explore It!* (Elisabeth Hendrickson)
