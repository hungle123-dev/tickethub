# G2.04 — Viết PRD và SRS

> Mức: 🟡 · Đọc trong: 30 phút · Học trước: M1 · Roadmap: GĐ2 "Viết PRD/SRS"

## Vì sao cần?

Yêu cầu nằm rải rác trong chat, họp, email thì mỗi người nhớ một kiểu. **PRD/SRS** gom tất cả vào **một nguồn sự thật**: team đọc để hiểu làm gì và vì sao, QA đọc để viết test, sếp đọc để duyệt phạm vi.

## 1. PRD và SRS khác gì?

| | PRD (Product Requirements Document) | SRS (Software Requirements Specification) |
|---|---|---|
| Ai viết | Product Manager | Business Analyst / kỹ sư |
| Trả lời | **Vì sao** và **cái gì** (góc nhìn sản phẩm, người dùng) | **Cái gì**, chi tiết, chính xác (góc nhìn hệ thống) |
| Độ chi tiết | Vừa phải, tập trung vấn đề và giá trị | Rất chi tiết, đánh số từng yêu cầu |
| Hay gặp ở | Công ty sản phẩm, Agile | Dự án outsource, hợp đồng, ngành quy định chặt (theo chuẩn IEEE 830 / ISO 29148) |

Trong project cá nhân, bạn viết **một tài liệu lai**: phần đầu giống PRD, phần yêu cầu đủ chi tiết như SRS.

## 2. Cấu trúc gợi ý

```markdown
# TicketHub — PRD v1

## 1. Bối cảnh và vấn đề
Ai đang gặp vấn đề gì? Bằng chứng (số liệu, phản hồi)?

## 2. Mục tiêu và chỉ số thành công
- Mục tiêu: không bán trùng ghế khi mở bán
- Chỉ số: 0 sự cố bán trùng; tỉ lệ giữ ghế → thanh toán ≥ 60%

## 3. Không nằm trong phạm vi (non-goals)
- Bán vé đứng (không có số ghế)
- App di động native

## 4. Người dùng và stakeholder
Persona: Lan, 22 tuổi, săn vé concert trên điện thoại...

## 5. Yêu cầu chức năng
| ID | User story | Acceptance criteria | Ưu tiên |
| FR-01 | Là khách, tôi muốn giữ ghế 10 phút... | Given... When... Then... | P0 |

## 6. Yêu cầu phi chức năng
| ID | Yêu cầu | Số đo |
| NFR-01 | Độ trễ giữ ghế | p99 < 300ms với 10.000 người dùng đồng thời |

## 7. Luồng người dùng / mockup
## 8. Rủi ro, giả định, câu hỏi mở
## 9. Lịch / mốc phát hành
```

## 3. Những phần hay bị bỏ mà quan trọng nhất

### Non-goals
Ghi rõ **không làm gì** giúp chặn "phạm vi phình to" (scope creep) và tranh luận về sau. "Chúng ta có làm vé đứng không?" → xem non-goals.

### Chỉ số thành công
Làm sao biết tính năng thành công **sau khi** ra mắt? Không có chỉ số thì không biết nên tiếp tục hay bỏ.

### Câu hỏi mở
Ghi lại những gì chưa biết: "Hoàn tiền khi hủy: 100% hay trừ phí? → chờ ban tổ chức trả lời". Tốt hơn nhiều so với giả định ngầm.

## 4. Viết sao cho tốt

- **Đánh số** yêu cầu (FR-01, NFR-03) để test, ticket, PR tham chiếu tới.
- Mỗi yêu cầu **một câu, kiểm chứng được**. Dùng "phải" cho bắt buộc, "nên" cho mong muốn.
- **Không mô tả giải pháp kỹ thuật** trong PRD ("dùng Redis"); để cho design doc ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)).
- Tránh từ mơ hồ: "nhanh", "thân thiện", "nhiều", "v.v.".
- Có **lịch sử phiên bản** và người duyệt. Lưu trong repo (Markdown) để review như code.

## 5. Ma trận truy vết (traceability)

Liên kết hai chiều: **yêu cầu ↔ story ↔ test ↔ code**.

| Yêu cầu | Story | Test |
|---|---|---|
| FR-03 Giữ ghế có TTL | SEAT-03 (#16) | `HoldTest.expiredHoldReleasesSeats` |

Trả lời được: "yêu cầu này đã được test chưa?" và "test này tồn tại vì yêu cầu nào?".

## Trong TicketHub: M1

Tạo `docs/requirements/prd.md` theo cấu trúc trên, dựa trên kết quả [G2.03](03-yeu-cau.md). Review bằng PR như code. Từ PRD sinh ra backlog cho M2–M3.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| PRD 50 trang không ai đọc | Ngắn, có tóm tắt đầu trang; chi tiết để phụ lục |
| Không có non-goals | Thêm; cập nhật khi có tranh luận phạm vi |
| Viết xong để đó, không cập nhật | Tài liệu sống: đổi yêu cầu thì đổi PRD |
| Trộn yêu cầu và thiết kế | PRD: cái gì, vì sao. Design doc: làm thế nào |

## Tóm tắt

- PRD: vì sao + cái gì từ góc nhìn sản phẩm; SRS: chi tiết, chính xác.
- Phần quan trọng: vấn đề, chỉ số thành công, non-goals, FR/NFR đánh số, câu hỏi mở.
- Yêu cầu kiểm chứng được, truy vết được tới test.

## Bài tập

1. Viết phần "Bối cảnh", "Mục tiêu và chỉ số", "Non-goals" (mỗi phần 3–5 dòng) cho TicketHub.
2. Tìm và sửa từ mơ hồ: "Hệ thống phải xử lý nhiều đơn hàng một cách nhanh chóng và ổn định."
3. Viết 3 yêu cầu NFR đánh số cho TicketHub.

<details>
<summary>Xem đáp án</summary>

1. Ví dụ Non-goals: không bán vé đứng; không có app native ở v1; không tự xử lý thanh toán thẻ (dùng cổng thanh toán).
2. "Hệ thống **phải** xử lý ít nhất **500 booking/giây** với p99 < 500ms, và tỉ lệ lỗi 5xx < 0,1% trong 1 giờ cao điểm."
3. NFR-01: Giữ ghế p99 < 300ms với 10.000 người dùng đồng thời. NFR-02: Không bao giờ có hai booking hợp lệ cho cùng một ghế của cùng sự kiện. NFR-03: Sẵn sàng 99,9% mỗi tháng.

</details>

## Đọc thêm

- Atlassian: "How to create a product requirements document"
- ISO/IEC/IEEE 29148 (đọc mục lục để biết một SRS đầy đủ có gì)
- Lenny's Newsletter: các mẫu PRD của công ty công nghệ
