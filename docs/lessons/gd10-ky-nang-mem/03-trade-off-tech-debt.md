# G10.03 — Ra quyết định theo trade-off, quản lý nợ kỹ thuật

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: DOM-05 · Roadmap: GĐ10 "Tư duy trade-off, quản lý nợ kỹ thuật, đọc hiểu nghiệp vụ"

## Vì sao cần?

Câu trả lời của kỹ sư senior cho hầu hết câu hỏi thiết kế là: **"Tùy."** Nhưng "tùy" chỉ có giá trị khi đi kèm: **tùy vào cái gì, và với bối cảnh này thì chọn gì, vì sao**. Không có giải pháp "tốt nhất" — chỉ có giải pháp **phù hợp nhất với ràng buộc hiện tại**, và cái giá bạn chấp nhận trả.

## 1. Mọi lựa chọn đều có giá

| Lựa chọn trong TicketHub | Được | Mất |
|---|---|---|
| Tách 3 lớp (DOM-05) | Test dễ, thêm REST không sửa domain | Thêm lớp, thêm interface, nhiều file hơn |
| Khóa thô (một lock cho cả sự kiện) | Đơn giản, chắc chắn đúng | Thông lượng thấp |
| Khóa mịn (lock theo ghế) | Thông lượng cao | Phức tạp, nguy cơ deadlock |
| Optimistic CAS | Không chặn, nhanh khi ít tranh chấp | Nhiều lần thử lại khi tranh chấp cao |
| Redis cache sơ đồ ghế | Đọc nhanh | Dữ liệu có thể cũ; thêm hạ tầng |
| Microservices | Scale và deploy độc lập | Phức tạp vận hành, giao dịch phân tán |

Đây là lý do CONC-01/02/03 yêu cầu **đo** và **viết ADR-0003** so sánh: trade-off được quyết định bằng **số liệu và bối cảnh**, không bằng sở thích.

## 2. Khung ra quyết định

1. **Vấn đề thật là gì?** (và có cần giải quyết **bây giờ** không?)
2. **Tiêu chí** quan trọng, theo thứ tự: tính đúng, độ phức tạp, hiệu năng, chi phí, thời gian, khả năng thay đổi sau này...
3. **Ít nhất 2–3 phương án**, gồm cả "không làm gì".
4. Đánh giá theo tiêu chí — **đo** khi có thể (benchmark, prototype nhỏ).
5. Chọn, **ghi ADR** (bối cảnh, quyết định, hệ quả, phương án loại bỏ).
6. Đặt **điều kiện xem lại**: "Nếu p99 > 300ms ở 1.000 req/s thì xem lại quyết định này."

### Quyết định một chiều và hai chiều
- **Cửa hai chiều** (dễ đảo ngược): tên biến, thư viện log, cấu trúc package nội bộ → quyết nhanh, đừng họp lâu.
- **Cửa một chiều** (khó đảo ngược): schema DB công khai, API công khai, ngôn ngữ chính, chia service → cân nhắc kỹ, viết design doc.

### YAGNI và "thiết kế cho thay đổi"
- **YAGNI** (You Aren't Gonna Need It): đừng xây cho nhu cầu tưởng tượng. M0 không cần Kafka.
- Nhưng: giữ **khả năng thay đổi** rẻ — ranh giới rõ (port/adapter), test tốt. Tách lớp ở DOM-05 không phải "xây cho tương lai", mà là giữ **cửa mở** với chi phí thấp.

## 3. Nợ kỹ thuật (technical debt)

Phép so sánh của Ward Cunningham: đi tắt bây giờ giống **vay tiền** — được nhanh trước, nhưng phải trả **lãi** (mỗi thay đổi sau đó chậm hơn, dễ lỗi hơn) cho tới khi trả **gốc** (refactor).

### Góc phần tư nợ kỹ thuật (Martin Fowler)
| | **Cố ý** | **Vô ý** |
|---|---|---|
| **Thận trọng** | "Phải ra mắt trước đợt mở bán; ta lưu tạm trong RAM và ghi lại nợ" ✅ chấp nhận được | "Giờ mới hiểu lẽ ra nên thiết kế thế này" (học được qua làm) |
| **Liều lĩnh** | "Không có thời gian viết test" ❌ | "Layer là gì?" ❌ |

Nợ **cố ý và thận trọng** là công cụ kinh doanh hợp lý. Nợ **liều lĩnh** là vấn đề.

### Quản lý nợ
- **Ghi lại**: issue có nhãn `tech-debt`, mô tả **lãi** đang trả ("mỗi lần thêm lệnh CLI phải sửa 4 chỗ") và **gốc** (ước lượng công sửa). Comment `// TODO(#42): ...` trỏ về issue, không để TODO trôi nổi.
- **Ưu tiên theo lãi**: nợ ở vùng code **hay thay đổi** đắt hơn nhiều nợ ở vùng không ai chạm.
- **Trả đều**: dành ~10–20% mỗi sprint, hoặc áp dụng **quy tắc hướng đạo sinh** (để lại code sạch hơn lúc bạn đến) trong mỗi PR ([G1.09](../gd1-cong-cu/09-refactoring.md)).
- **Nói bằng ngôn ngữ nghiệp vụ** với PO ([G10.02](02-giao-tiep.md)): "Tính năng mới ở module này mất gấp đôi thời gian vì X; 3 ngày refactor sẽ giảm lại."
- Thước đo: thời gian làm tính năng, tỉ lệ lỗi ở module, độ phức tạp (Checkstyle, Sonar — [G5.05](../gd5-kiem-thu/05-chat-luong-code.md)).

### Những thứ không nên vay
Tính đúng của dữ liệu (bán trùng ghế), bảo mật (lưu mật khẩu gốc), khả năng rollback. "Lãi" ở đây là sự cố, mất dữ liệu, mất niềm tin — không trả dần được.

## 4. Hiểu nghiệp vụ

Quyết định kỹ thuật tốt cần hiểu **giá trị nghiệp vụ**:
- Bán trùng một ghế → hoàn tiền + khách giận + mất uy tín → đáng đầu tư strong consistency ([G9.03](../gd9-system-design/03-cap-consistency.md)).
- Trang "giới thiệu" chậm 2 giây → ít ảnh hưởng → không đáng thêm cache phức tạp.
- Đọc glossary, nói chuyện với "người dùng", hỏi "nếu cái này sai thì thiệt hại là gì?".

## Trong TicketHub

- ADR cho mọi quyết định có trade-off: 0001 (branching), 0002 (tách lớp — DOM-05), 0003 (chiến lược khóa — CONC-02), và nhiều nữa ở M3+.
- Nhãn `tech-debt` trên GitHub Issues; mỗi sprint chọn ít nhất một issue nợ.
- Retro (DOC-04): "Nợ nào đang làm chậm chúng ta nhất?"

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| "Công nghệ X là tốt nhất" | Tốt nhất **cho bối cảnh nào**, theo tiêu chí nào |
| Chỉ xem một phương án | Ít nhất 2–3, kể cả "không làm gì" |
| Họp 2 giờ cho quyết định dễ đảo ngược | Cửa hai chiều: quyết nhanh |
| Nợ kỹ thuật không ghi lại | Issue + `TODO(#id)` |
| Đòi "sprint refactor" mà không nói được lợi ích | Nói bằng lãi suất nghiệp vụ |
| Vay nợ ở tính đúng/bảo mật | Không vay ở đó |

## Tóm tắt

- Không có giải pháp tốt nhất, chỉ có phù hợp nhất với bối cảnh; mọi lựa chọn đều có giá.
- Khung: vấn đề → tiêu chí → phương án → đo → chọn → ADR → điều kiện xem lại.
- Cửa một chiều cân nhắc kỹ; cửa hai chiều quyết nhanh; YAGNI nhưng giữ khả năng thay đổi.
- Nợ kỹ thuật: cố ý + thận trọng là công cụ; ghi lại, ưu tiên theo lãi, trả đều; không vay ở tính đúng và bảo mật.

## Bài tập

1. Viết bảng trade-off (tiêu chí × phương án) cho CONC-02: khóa thô vs khóa mịn vs CAS. Chọn và nêu điều kiện xem lại.
2. Phân loại vào góc phần tư: (a) "Lưu sự kiện trong HashMap ở M0, M3 sẽ chuyển sang DB"; (b) "Bỏ test vì sắp demo"; (c) "Dùng `synchronized` ở mọi method cho chắc".
3. Viết một issue `tech-debt` mẫu cho TicketHub, gồm "lãi" và "gốc".

<details>
<summary>Xem đáp án</summary>

1. Tiêu chí: tính đúng (cả ba đúng nếu làm cẩn thận), độ phức tạp (thô < CAS < mịn), thông lượng khi tranh chấp thấp (CAS ≥ mịn > thô), khi tranh chấp cao (mịn ≥ thô > CAS vì retry nhiều), rủi ro deadlock (mịn cao, phải sắp xếp thứ tự khóa). Gợi ý chọn cho M0: khóa thô theo sự kiện (đơn giản, đủ nhanh cho CLI); xem lại khi benchmark cho thấy thông lượng < mục tiêu. Kết quả phải dựa trên **số đo thật** của bạn.
2. (a) Cố ý + thận trọng (có kế hoạch, ranh giới repository giúp đổi rẻ). (b) Cố ý + liều lĩnh. (c) Vô ý (thường là liều lĩnh): chưa hiểu chi phí của đồng bộ hóa và vẫn có thể sai với thao tác ghép nhiều bước.
3. "**[tech-debt] CLI tự parse tham số ngày bằng chuỗi** — *Lãi*: mỗi lệnh mới có ngày phải copy logic parse; đã có 2 bug định dạng ngày (#51, #58). *Gốc*: ~2 giờ để chuyển sang converter của picocli và value object `EventDate`. *Ưu tiên*: trung bình (sẽ thêm 3 lệnh có ngày trong Sprint 3)."

</details>

## Đọc thêm

- martinfowler.com: "TechnicalDebtQuadrant"
- *Fundamentals of Software Architecture* (Richards & Ford), chương 1–2 (trade-off)
- *A Philosophy of Software Design* (John Ousterhout)
