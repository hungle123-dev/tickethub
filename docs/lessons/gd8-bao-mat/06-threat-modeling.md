# G8.06 — Threat modeling với STRIDE

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: M7 · Roadmap: GĐ8 "Threat modeling (STRIDE)"

## Vì sao cần?

Công cụ quét tự động tìm được lỗi phổ biến trong code. Chúng **không** tìm được lỗi **thiết kế**: "bot có thể giữ hết ghế rồi để hết hạn mãi mãi", "webhook thanh toán không xác minh nguồn gửi". **Threat modeling** là cách có hệ thống để tự hỏi "cái gì có thể sai?" **trước khi** viết code, khi sửa còn rẻ.

## 1. Bốn câu hỏi (Adam Shostack)

1. **Chúng ta đang xây gì?** → vẽ sơ đồ.
2. **Cái gì có thể sai?** → liệt kê mối đe dọa (STRIDE).
3. **Chúng ta sẽ làm gì với nó?** → giảm thiểu, chấp nhận, chuyển giao, loại bỏ.
4. **Chúng ta làm có tốt không?** → kiểm tra lại.

## 2. Vẽ sơ đồ luồng dữ liệu (DFD)

```
                    ┆ ranh giới tin cậy: Internet
[Khách hàng] ──HTTPS──┼──► (API TicketHub) ──SQL──► ║PostgreSQL║
[Bot]       ──HTTPS──┘        │   ▲                  
                              │   │ webhook
                              ▼   │                  
                       (Cổng thanh toán) ◄─┼─ bên thứ ba
                              │
                      (RabbitMQ) ──► (Worker email) ──► [Nhà cung cấp email]
```

Ký hiệu: `[ ]` thực thể bên ngoài, `( )` tiến trình, `║ ║` kho dữ liệu, mũi tên là luồng dữ liệu, `┆` **ranh giới tin cậy** (trust boundary): chỗ dữ liệu đi từ vùng kém tin cậy sang vùng tin cậy hơn. **Mối đe dọa tập trung ở các ranh giới.**

Có thể dùng sơ đồ C4 mức container ([G3.06](../gd3-thiet-ke/06-uml-c4-erd.md)) làm nền.

## 3. STRIDE

| Chữ | Mối đe dọa | Vi phạm | Câu hỏi | Ví dụ TicketHub | Giảm thiểu |
|---|---|---|---|---|---|
| **S** | Spoofing (giả mạo danh tính) | Xác thực | Ai đó giả làm người khác được không? | Webhook giả "thanh toán thành công" | Xác minh chữ ký HMAC của webhook ([G4.12](../gd4-backend/12-idempotency-retry.md)) |
| **T** | Tampering (sửa đổi dữ liệu) | Toàn vẹn | Dữ liệu bị sửa trên đường đi / khi lưu? | Sửa giá vé trong request | Giá tính ở server từ DB, không lấy từ client |
| **R** | Repudiation (chối bỏ) | Không chối bỏ được | Ai đó có thể nói "tôi không làm"? | Khách nói không hề hủy vé | Audit log: ai, làm gì, lúc nào, từ đâu |
| **I** | Information disclosure (lộ thông tin) | Bảo mật | Thông tin lọt ra cho người không được xem? | Xem booking người khác; stack trace | Kiểm tra sở hữu; lỗi chung chung |
| **D** | Denial of service (từ chối dịch vụ) | Khả dụng | Làm hệ thống không phục vụ được? | Bot giữ hết ghế; spam request lúc mở bán | Giới hạn ghế/người, rate limit, waiting room |
| **E** | Elevation of privilege (leo thang quyền) | Phân quyền | Làm được việc vượt quyền? | Khách gọi API tạo sự kiện | Mặc định từ chối, test ma trận quyền ([G8.03](03-authorization.md)) |

Cách làm: đi qua **từng phần tử** và **từng luồng qua ranh giới** trên sơ đồ, hỏi 6 câu STRIDE.

## 4. Đánh giá và xử lý

Không thể sửa mọi thứ. Xếp hạng theo **khả năng × ảnh hưởng** (đơn giản là Cao/Trung bình/Thấp):

| Mối đe dọa | Khả năng | Ảnh hưởng | Xử lý |
|---|---|---|---|
| Webhook giả mạo | Trung bình | Rất cao (vé miễn phí) | **Giảm thiểu**: HMAC + đối chiếu qua API cổng thanh toán |
| Bot giữ hết ghế | Cao | Cao | **Giảm thiểu**: giới hạn + rate limit |
| DDoS cỡ lớn | Thấp | Cao | **Chuyển giao**: CDN/WAF của nhà cung cấp |
| Nhân viên cổng thanh toán gian lận | Rất thấp | Trung bình | **Chấp nhận** (ghi lại lý do) |

Mỗi biện pháp giảm thiểu → một **story/issue** trong backlog, có test.

## 5. Khi nào làm?

- Khi thiết kế tính năng mới có **ranh giới tin cậy mới** (webhook, upload file, API công khai, tích hợp bên thứ ba).
- Khi thay đổi kiến trúc.
- Nhẹ nhàng: 30–60 phút với bảng trắng; kết quả là một mục trong design doc ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)).

Threat modeling là hoạt động **liên tục**, không phải tài liệu viết một lần rồi bỏ.

## Trong TicketHub (M7)

- `docs/security/threat-model.md`: DFD, bảng STRIDE cho API công khai, webhook thanh toán, worker email.
- Mỗi rủi ro Cao → issue có nhãn `security`, có test chứng minh đã giảm thiểu.
- Cập nhật khi thêm tính năng mới (hàng chờ tự động mời, chuyển nhượng vé...).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Không vẽ sơ đồ, liệt kê mối đe dọa theo cảm tính | DFD + ranh giới tin cậy |
| Danh sách 200 mối đe dọa, không ưu tiên | Khả năng × ảnh hưởng |
| Tài liệu đẹp, không ra issue nào | Mỗi biện pháp thành story có test |
| Chỉ nghĩ tới hacker, quên lạm dụng nghiệp vụ | Bot, người bán lại vé, gian lận hoàn tiền |
| Làm một lần lúc đầu dự án | Làm lại khi có ranh giới mới |

## Tóm tắt

- Bốn câu hỏi: xây gì, cái gì sai được, làm gì, làm tốt không.
- DFD + ranh giới tin cậy; mối đe dọa tập trung ở ranh giới.
- STRIDE: giả mạo, sửa đổi, chối bỏ, lộ thông tin, từ chối dịch vụ, leo thang quyền.
- Xếp hạng, xử lý (giảm thiểu/chấp nhận/chuyển giao/loại bỏ), biến thành issue có test.

## Bài tập

1. Áp dụng STRIDE cho tính năng mới "chuyển nhượng vé cho bạn bè qua email".
2. Xác định ranh giới tin cậy trong luồng: trình duyệt → API → PostgreSQL; cổng thanh toán → webhook → API.
3. Vì sao "giá vé tính ở server" là biện pháp cho T (Tampering)?

<details>
<summary>Xem đáp án</summary>

1. S: người nhận giả mạo email → xác nhận qua link có token một lần, hết hạn. T: sửa ID vé trong link → token ký số, gắn với đúng vé. R: tranh chấp "tôi không chuyển" → audit log. I: link lộ thông tin vé/người gửi → hiển thị tối thiểu. D: spam gửi lời mời → giới hạn số lần chuyển. E: người nhận hủy vé để nhận tiền hoàn → chính sách hoàn tiền về người mua gốc, quyền của người nhận bị giới hạn.
2. Internet ↔ API (dữ liệu khách hàng không đáng tin); API ↔ PostgreSQL (vùng tin cậy nội bộ, nhưng vẫn quyền tối thiểu); cổng thanh toán ↔ API (bên thứ ba qua Internet: phải xác minh chữ ký webhook).
3. Nếu server tin giá trong request, khách sửa request là trả 1.000đ cho vé 1 triệu. Server tự tính giá từ dữ liệu của mình thì dữ liệu client gửi lên không thể làm sai lệch kết quả.

</details>

## Đọc thêm

- *Threat Modeling: Designing for Security* (Adam Shostack)
- OWASP Threat Modeling Cheat Sheet; threatmodelingmanifesto.org
- OWASP Threat Dragon (công cụ vẽ miễn phí)
