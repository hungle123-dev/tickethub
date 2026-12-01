# G2.03 — Yêu cầu: stakeholder, user story, use case, chức năng và phi chức năng

> Mức: 🟡 · Đọc trong: 45 phút · Học trước: M1 · Roadmap: GĐ2 "Thu thập yêu cầu, user story, use case, NFR, acceptance criteria"

## Vì sao cần?

Lỗi đắt nhất không phải bug trong code, mà là **làm đúng một thứ sai**: xây xong tính năng thì người dùng nói "tôi không cần cái này". Sửa một yêu cầu sai ở giai đoạn yêu cầu tốn vài phút; sửa sau khi đã lên production có thể tốn hàng tháng.

## 1. Stakeholder: ai quan tâm?

Stakeholder = **mọi người bị ảnh hưởng hoặc có ảnh hưởng** tới hệ thống.

| Stakeholder TicketHub | Quan tâm |
|---|---|
| Khách mua vé | Mua nhanh, không bị bán trùng, thanh toán an toàn |
| Ban tổ chức (organizer) | Tạo sự kiện, đặt giá, xem doanh thu |
| Nhân viên soát vé | Kiểm tra vé hợp lệ nhanh ở cửa |
| Đội vận hành | Hệ thống không sập lúc flash sale |
| Bộ phận pháp chế | Lưu dữ liệu cá nhân đúng luật |

Bỏ sót stakeholder = bỏ sót yêu cầu. Ví dụ quên nhân viên soát vé → không có tính năng quét QR.

## 2. Thu thập yêu cầu

| Kỹ thuật | Khi nào |
|---|---|
| Phỏng vấn | Hiểu sâu nhu cầu, lý do |
| Quan sát (đi theo người dùng làm việc thật) | Phát hiện điều họ không nghĩ tới để nói |
| Workshop | Nhiều stakeholder cùng thống nhất |
| Prototype / mockup | Người dùng "thấy" để góp ý |
| Phân tích hệ thống cũ, đối thủ | Có sẵn thứ để so sánh |

Kỹ thuật **"5 lần tại sao"**: "Tôi cần xuất Excel" → tại sao? → "để gửi kế toán" → tại sao? → "để đối soát doanh thu" → có thể thứ họ thật sự cần là **báo cáo đối soát tự động**, không phải nút Excel.

## 3. Chức năng và phi chức năng

| | Chức năng (functional) | Phi chức năng (NFR) |
|---|---|---|
| Trả lời | Hệ thống **làm gì** | Hệ thống làm **tốt tới mức nào** |
| Ví dụ | "Khách giữ được tối đa 8 ghế trong 10 phút" | "99% yêu cầu giữ ghế phản hồi dưới 300ms khi có 10.000 người dùng đồng thời" |

Các nhóm NFR quan trọng (thường gọi là "-ilities"):

| NFR | Câu hỏi | TicketHub |
|---|---|---|
| Hiệu năng | Nhanh tới đâu? | p99 < 300ms |
| Khả năng mở rộng | Chịu bao nhiêu tải? | 10.000 người cùng lúc lúc mở bán |
| Sẵn sàng (availability) | Chạy bao nhiêu % thời gian? | 99,9% ([G7.04](../gd7-giam-sat/04-slo.md)) |
| Nhất quán / đúng đắn | Có bán trùng không? | **Không bao giờ** |
| Bảo mật | Ai được làm gì? | Chỉ organizer sửa sự kiện của mình |
| Khả năng bảo trì | Sửa dễ không? | Coverage, kiến trúc phân tầng |
| Khả năng quan sát | Biết hệ thống đang ra sao? | Log, metrics, tracing |

**NFR phải đo được.** "Hệ thống phải nhanh" là vô dụng; "p99 < 300ms với 10.000 người dùng đồng thời" mới kiểm chứng được. NFR là thứ **quyết định kiến trúc** ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)).

## 4. User story

```
Là <vai trò>, tôi muốn <làm gì>, để <đạt giá trị gì>.
```

> Là **khách mua vé**, tôi muốn **giữ ghế trong 10 phút**, để **có thời gian thanh toán mà không bị người khác lấy mất ghế**.

Phần "để..." quan trọng nhất: nó cho team **lý do**, từ đó có thể đề xuất giải pháp tốt hơn.

### Tiêu chí INVEST cho story tốt
| | Ý nghĩa |
|---|---|
| **I**ndependent | Làm độc lập được |
| **N**egotiable | Chi tiết còn thảo luận được |
| **V**aluable | Có giá trị cho người dùng |
| **E**stimable | Ước lượng được |
| **S**mall | Xong trong một sprint |
| **T**estable | Kiểm chứng được |

## 5. Acceptance criteria

Điều kiện cụ thể để story được coi là **đạt**. Dạng **Given–When–Then** (Gherkin):

```gherkin
Given ghế A1 và A2 đang trống
When khách giữ A1 và A2 với TTL 600 giây
Then cả hai ghế chuyển sang HELD
And một hold được tạo, hết hạn sau 600 giây

Given ghế A1 trống và A2 đã có người giữ
When khách giữ A1 và A2
Then yêu cầu bị từ chối
And ghế A1 vẫn trống          # all-or-nothing
```

Mỗi kịch bản → một (hoặc vài) test ([G5.01](../gd5-kiem-thu/01-unit-test.md)). Đây là tinh thần V-Model ([G2.01](01-sdlc.md)).

## 6. Use case

Mô tả chi tiết hơn user story: **luồng chính** và **luồng thay thế/lỗi**.

```
Use case: Đặt vé
Tác nhân: Khách mua vé
Tiền điều kiện: Khách đã giữ ghế (có hold còn hạn)
Luồng chính:
  1. Khách xác nhận hold.
  2. Hệ thống kiểm tra hold còn hạn.
  3. Hệ thống tính tổng tiền theo chính sách giá.
  4. Hệ thống tạo booking, ghế chuyển BOOKED.
  5. Hệ thống gửi email xác nhận.
Luồng thay thế:
  2a. Hold đã hết hạn → báo lỗi HoldExpired, ghế đã được trả lại.
  4a. Khách xác nhận lần hai cùng hold → trả lại booking đã tạo (idempotent).
Hậu điều kiện: Có booking; ghế BOOKED.
```

Use case dùng khi luồng phức tạp, nhiều nhánh. User story dùng để lập kế hoạch; use case/acceptance criteria làm rõ chi tiết.

## 7. Yêu cầu ẩn và giả định

Ghi rõ những gì **đang giả định**: "Một khách chỉ mua tối đa 8 ghế mỗi lần" (ai quyết định? có ngoại lệ cho đoàn không?). Giả định sai là nguồn lỗi lớn.

## Trong TicketHub: M1

M1 sẽ biến ý tưởng thành yêu cầu chính thức:
- danh sách stakeholder;
- user story + acceptance criteria cho các tính năng lớn (đặt vé, hủy, hoàn tiền, soát vé);
- NFR **có số đo** (độ trễ, tải, sẵn sàng);
- tất cả gom vào PRD ([G2.04](04-prd-srs.md)).

Backlog M0 đã có sẵn dạng này: xem SEAT-03 với 5 acceptance criteria.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Story không có "để..." | Hỏi vì sao; giá trị định hướng giải pháp |
| NFR mơ hồ ("nhanh", "an toàn") | Gắn số đo và điều kiện |
| Chỉ viết luồng thành công | Viết cả luồng lỗi, biên |
| Story quá lớn ("Làm hệ thống thanh toán") | Chia theo luồng, theo quy tắc nghiệp vụ |
| Viết giải pháp thay vì nhu cầu ("dùng Redis để...") | Story mô tả nhu cầu; giải pháp để team quyết |

## Tóm tắt

- Xác định đủ stakeholder; hỏi "tại sao" để tìm nhu cầu thật.
- Chức năng = làm gì; phi chức năng = tốt tới mức nào, phải **đo được**.
- User story: vai trò – muốn – để; INVEST. Acceptance criteria: Given–When–Then.
- Use case cho luồng phức tạp có nhánh lỗi.

## Bài tập

1. Viết user story + 3 acceptance criteria (Given–When–Then) cho "khách hủy booking".
2. Viết lại NFR cho đo được: "Trang sơ đồ ghế phải tải nhanh và chịu được nhiều người."
3. Liệt kê thêm 2 stakeholder của TicketHub chưa có trong bảng ở phần 1.
4. Story "Là hệ thống, tôi muốn có cache Redis" có vấn đề gì?

<details>
<summary>Xem đáp án</summary>

1. *Là khách đã đặt vé, tôi muốn hủy booking, để nhận lại tiền khi không thể tham dự.*
   - Given booking B1 với ghế A1, sự kiện còn > 48 giờ; When khách hủy B1; Then B1 chuyển CANCELLED và A1 trở về AVAILABLE.
   - Given sự kiện còn < 48 giờ; When khách hủy; Then bị từ chối với thông báo về chính sách hoàn tiền.
   - Given B1 đã hủy; When khách hủy lại; Then không có gì thay đổi và không báo lỗi (idempotent).
2. "Với 5.000 người dùng đồng thời, API trả sơ đồ ghế của một sự kiện 2.000 ghế có p95 < 200ms và p99 < 500ms."
3. Ví dụ: cổng thanh toán (đối tác), đội chăm sóc khách hàng, chủ địa điểm (venue), cơ quan thuế.
4. "Hệ thống" không phải người dùng; không có giá trị cho người dùng; mô tả **giải pháp** thay vì **nhu cầu**. Viết lại theo nhu cầu: "Là khách, tôi muốn xem sơ đồ ghế trong dưới 1 giây kể cả lúc mở bán." Cache là một cách đáp ứng.

</details>

## Đọc thêm

- *User Stories Applied* (Mike Cohn)
- *Software Requirements* (Karl Wiegers), 3rd ed.
- cucumber.io/docs/gherkin
