# G3.10 — ADR, design doc, RFC

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: DOM-05 · Roadmap: GĐ3 "Viết ADR, design doc, RFC; đánh giá trade-off"

## Vì sao cần?

Sáu tháng nữa, ai đó (thường là chính bạn) nhìn code và hỏi: "**Sao lại làm thế này?** Dùng X có phải đơn giản hơn không?". Nếu lý do chỉ nằm trong đầu một người hoặc trong một đoạn chat đã trôi mất, team sẽ: hoặc sợ không dám đổi, hoặc đổi rồi gặp lại đúng vấn đề mà quyết định cũ đã tránh.

Tài liệu thiết kế ghi lại **vì sao**, không chỉ **cái gì**.

## 1. ADR: Architecture Decision Record

Một file Markdown **ngắn** (1–2 trang) cho **một** quyết định kiến trúc **quan trọng**.

Mẫu (`docs/adr/0000-template.md`):
```markdown
# ADR-NNNN: <Tiêu đề quyết định>
- Trạng thái: Đề xuất | Chấp nhận | Thay thế bởi ADR-XXXX
- Ngày:

## Bối cảnh
Vấn đề gì? Ràng buộc gì (thời gian, team, NFR)?

## Các lựa chọn đã cân nhắc
Mỗi lựa chọn: ưu (+), nhược (−)

## Quyết định
Chọn gì, kèm quy ước cụ thể

## Hệ quả
Tốt và xấu. Khi nào xem lại?
```

Ví dụ thật: [ADR-0001](../../adr/0001-branching-strategy.md) so sánh GitFlow, trunk-based thuần, trunk-based + PR; ghi quyết định, quy ước, hệ quả, và điều kiện xem lại.

### Khi nào viết ADR?
Khi quyết định:
- **khó đảo ngược** (chọn database, kiến trúc module, giao thức);
- **ảnh hưởng nhiều người** (quy ước nhánh, chuẩn API);
- có **nhiều lựa chọn hợp lý** và đã phải cân nhắc.

Không cần ADR cho: tên biến, chọn `ArrayList` hay `LinkedList`.

### Quy tắc
- **Bất biến**: không sửa ADR đã chấp nhận. Đổi ý → viết ADR mới, đánh dấu cái cũ "Thay thế bởi ADR-XXXX". Lịch sử quyết định được giữ nguyên.
- Đánh số tăng dần, lưu trong repo, review qua PR.
- Ghi cả lựa chọn **bị loại** và lý do: đây là phần giá trị nhất.

### ADR sắp tới của TicketHub
| ADR | Story |
|---|---|
| ADR-0002: Tách domain khỏi CLI (phân tầng) | DOM-05 |
| ADR-0003: Chiến lược khóa (thô vs mịn), kèm số đo | CONC-02 |
| ADR tiếp: chọn PostgreSQL + Redis, modular monolith... | M2–M3 |

## 2. Design doc

Tài liệu **dài hơn** ADR, viết **trước khi** xây một tính năng/hệ thống lớn, để team góp ý **khi thay đổi còn rẻ**. Phổ biến ở Google, Uber, nhiều công ty lớn.

```markdown
# Design: Giữ ghế phân tán bằng Redis (M8)

## Bối cảnh và mục tiêu
## Non-goals
## Thiết kế đề xuất
   Sơ đồ (C4 container, sequence), API, mô hình dữ liệu
## Các phương án khác đã cân nhắc
## Ảnh hưởng xuyên suốt
   Bảo mật, độ tin cậy, khả năng quan sát, chi phí, di chuyển dữ liệu
## Kế hoạch triển khai và rollback
## Câu hỏi mở
```

| | ADR | Design doc |
|---|---|---|
| Độ dài | 1–2 trang | 5–20 trang |
| Phạm vi | Một quyết định | Cả một tính năng/hệ thống |
| Thời điểm | Khi quyết định | Trước khi xây |
| Kết quả | Thường sinh ra một hoặc vài ADR | |

## 3. RFC (Request for Comments)

Quy trình **đề xuất công khai** để xin ý kiến rộng (nhiều team, cả cộng đồng open source). Nội dung giống design doc; nhấn mạnh vào **thảo luận và đồng thuận**. Ví dụ: RFC của Rust, React, các RFC của IETF định nghĩa giao thức Internet (HTTP là RFC 9110).

## 4. Đánh giá trade-off

Mọi quyết định kiến trúc đều là **đánh đổi**. Kỹ thuật:

**Bảng tiêu chí có trọng số:**
| Tiêu chí (trọng số) | Khóa thô | Khóa mịn |
|---|---|---|
| Đơn giản, ít lỗi (3) | 5 | 3 |
| Thông lượng khi tải cao (2) | 2 | 5 |
| Rủi ro deadlock (2) | 5 | 3 |
| **Tổng** | **29** | **25** |

Con số giúp cấu trúc hóa thảo luận, **không thay thế** phán đoán. Nếu đo thực tế (CONC-02) cho thấy khóa thô không đạt NFR, khóa mịn thắng dù điểm thấp hơn.

**Dựa trên dữ liệu**: benchmark, prototype nhỏ (spike), số liệu production. Đừng tranh luận cảm tính.

**Tính khả đảo ngược**: quyết định dễ đảo ngược (two-way door) → quyết nhanh; khó đảo ngược (one-way door) → cân nhắc kỹ, viết tài liệu.

Xem thêm [G10.03](../gd10-ky-nang-mem/03-trade-off-tech-debt.md).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| ADR chỉ có "Quyết định", không có lựa chọn bị loại | Ghi rõ đã cân nhắc gì và vì sao loại |
| Sửa ADR cũ khi đổi ý | Viết ADR mới, đánh dấu thay thế |
| Design doc viết **sau khi** đã code xong | Viết trước, khi thay đổi còn rẻ |
| Tài liệu nằm ở wiki rời rạc, không ai tìm thấy | Lưu trong repo, link từ README |
| Bảng điểm "cho có" để hợp thức hóa quyết định đã chọn sẵn | Viết tiêu chí trước khi chấm |

## Tóm tắt

- ADR: ngắn, một quyết định quan trọng, ghi cả lựa chọn bị loại; bất biến, thay thế bằng ADR mới.
- Design doc: viết trước khi xây hệ thống lớn, gồm phương án khác, rủi ro, rollback.
- RFC: đề xuất công khai xin ý kiến rộng.
- Trade-off: tiêu chí rõ, dữ liệu thật, phân biệt quyết định dễ/khó đảo ngược.

## Bài tập

1. Viết nháp ADR-0002 "Tách domain khỏi CLI" (DOM-05): bối cảnh, ít nhất 2 lựa chọn, quyết định, hệ quả.
2. Câu nào cần ADR? (a) Đổi từ JUnit 5 sang JUnit 6; (b) chọn lưu sự kiện bằng file JSON hay SQLite cho M0; (c) đặt tên biến `seats` hay `seatList`.
3. ADR-0001 nói sẽ xem lại khi nào?

<details>
<summary>Xem đáp án</summary>

1. Gợi ý: Bối cảnh: domain đang lẫn với picocli, khó test, M3 sẽ đổi sang REST. Lựa chọn: (1) giữ nguyên một tầng; (2) phân tầng cổ điển (UI → logic → data); (3) ports & adapters (domain/application/infrastructure/cli). Quyết định: (3). Hệ quả: (+) test use case không cần CLI, đổi vỏ dễ; (−) nhiều package/class hơn, cần kỷ luật giữ ranh giới (đề xuất ArchUnit).
2. (a) Có thể có (thay đổi công cụ ảnh hưởng mọi test), nhưng nếu nâng cấp đơn giản thì ghi trong PR là đủ. (b) **Có**: lựa chọn lưu trữ, có nhiều phương án hợp lý. (c) Không.
3. Khi có từ 3 người trở lên cùng làm, hoặc phải duy trì song song nhiều phiên bản đã phát hành.

</details>

## Đọc thêm

- adr.github.io; Michael Nygard: "Documenting Architecture Decisions"
- *Software Engineering at Google*, chương 10 (Documentation)
- "Design Docs at Google" (industrialempathy.com)
