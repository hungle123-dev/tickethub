# G8.06 — Threat modeling với STRIDE

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M7) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 2 giờ · Áp dụng M7: 1 buổi làm threat model + cập nhật mỗi khi thêm tính năng |
| **Cần biết trước** | [G8.01 OWASP Top 10](01-owasp.md) · [G8.02 Xác thực](02-authentication.md) · [G8.03 Phân quyền](03-authorization.md) · [G8.04 Mã hóa và secret](04-ma-hoa-secret.md) · [G8.05 Bảo mật API](05-bao-mat-api-supply-chain.md) · [G3.06 UML, C4](../gd3-thiet-ke/06-uml-c4-erd.md) (sơ đồ container) |
| **Dùng cho** | **M7**: sản phẩm bắt buộc "Threat model" (cùng checklist OWASP) · mọi tính năng mới có ranh giới tin cậy mới (chuyển nhượng vé, check-in QR, M8 tách Payment service) |
| **Roadmap** | GĐ8 — Threat modeling (STRIDE). Đầu ra: threat model và checklist OWASP cho TicketHub |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Vẽ** sơ đồ luồng dữ liệu (DFD) cho TicketHub M7 với đúng bốn loại phần tử và các **ranh giới tin cậy**, và giải thích vì sao mối đe dọa tập trung ở ranh giới.
2. **Áp dụng STRIDE theo từng phần tử** (STRIDE-per-element) một cách có hệ thống, không liệt kê theo cảm hứng.
3. **Viết** một dòng mối đe dọa đầy đủ: phần tử, loại STRIDE, kịch bản cụ thể, khả năng, ảnh hưởng, cách xử lý, cách kiểm chứng.
4. **Xếp hạng** rủi ro và **chọn** cách xử lý (giảm thiểu, loại bỏ, chuyển giao, chấp nhận) có lý do.
5. **Biến** threat model thành story và test trong backlog, và biết khi nào phải làm lại.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Bốn câu hỏi ──► 3. DFD và ranh giới tin cậy ──► 4. STRIDE
                                                                      │
 7. Xếp hạng và xử lý ◄── 6. Cây tấn công ◄── 5. Đi từng bước trên DFD M7
       │
       ▼
 8. Bảng threat model TicketHub M7 ──► 9. Khi nào làm, làm bao lâu
                                            │
 13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Luyện tập
```

---

## 1. Bài toán: lỗi không nằm ở dòng code nào

Ba lỗi dưới đây có chung một đặc điểm:

1. Webhook thanh toán được cài đặt rất cẩn thận: code sạch, test đầy đủ, không có SQL injection. Nhưng **không ai kiểm chữ ký**, vì lúc thiết kế không ai hỏi "ai khác có thể gọi URL này?".
2. Mỗi khách được giữ tối đa 8 ghế trong 10 phút. Một người tạo 200 tài khoản, mỗi 10 phút giữ lại 1.600 ghế đẹp nhất, không bao giờ trả tiền. Mọi dòng code đều **đúng như thiết kế**. Thiết kế mới là chỗ sai.
3. Worker email đọc message "gửi vé cho booking B-124" từ RabbitMQ rồi gửi file vé tới địa chỉ email **trong message**. Ai ghi được vào queue là nhận được vé của người khác.

Không công cụ SAST, DAST hay Dependabot nào ở [G8.05](05-bao-mat-api-supply-chain.md) bắt được ba lỗi này, vì chúng không có khuôn mẫu trong mã nguồn. Chúng là **lỗi thiết kế**: lỗi trong câu trả lời cho câu hỏi "hệ thống này nên tin ai, tin cái gì".

**Threat modeling** là cách có hệ thống để tự đặt câu hỏi "cái gì có thể sai?" **lúc thiết kế**, khi sửa chỉ tốn một dòng trên bảng trắng thay vì một sự cố trên production.

Hình ảnh đời thường: trước khi khai trương một cửa hàng, chủ cửa hàng đi một vòng với sơ đồ mặt bằng và hỏi ở mỗi cửa ra vào, mỗi quầy tiền, mỗi kho hàng: "ai có thể vào đây, lấy gì, giả làm ai?". Họ không đợi bị trộm rồi mới lắp camera.

---

## 2. Bốn câu hỏi

Adam Shostack, người có nhiều đóng góp cho threat modeling ở Microsoft, tóm gọn mọi phương pháp thành bốn câu hỏi. Cả bài này là cách trả lời bốn câu đó cho TicketHub:

| # | Câu hỏi | Cách trả lời | Sản phẩm |
|---|---|---|---|
| 1 | **Chúng ta đang xây gì?** | Vẽ sơ đồ luồng dữ liệu | DFD có ranh giới tin cậy (mục 3) |
| 2 | **Cái gì có thể sai?** | Đi qua sơ đồ với STRIDE | Danh sách mối đe dọa (mục 4, 5, 6) |
| 3 | **Chúng ta sẽ làm gì với nó?** | Xếp hạng, chọn cách xử lý | Bảng threat model, story, test (mục 7, 8) |
| 4 | **Chúng ta làm có tốt không?** | Kiểm lại: test đã chứng minh chưa, sơ đồ còn đúng không | Review, cập nhật định kỳ (mục 9) |

Câu 4 hay bị bỏ quên nhất. Một threat model không ai kiểm lại là tài liệu đẹp, không phải biện pháp bảo mật.

---

## 3. Chúng ta đang xây gì: sơ đồ luồng dữ liệu (DFD)

### 3.1. Bốn loại phần tử

DFD (data flow diagram) chỉ có bốn loại phần tử. Ít loại là cố ý: sơ đồ phải đơn giản để mọi người cùng đọc được.

| Ký hiệu trong bài | Loại | Nghĩa | Ví dụ TicketHub |
|---|---|---|---|
| `[ Tên ]` | **Thực thể bên ngoài** (external entity) | Người hoặc hệ thống ta **không kiểm soát** | Khách hàng, người tổ chức, cổng thanh toán, nhà cung cấp email |
| `( Tên )` | **Tiến trình** (process) | Code **của ta** đang chạy, nhận và xử lý dữ liệu | API TicketHub, worker email |
| `║ Tên ║` | **Kho dữ liệu** (data store) | Nơi dữ liệu nằm yên | PostgreSQL, Redis, RabbitMQ |
| `──►` | **Luồng dữ liệu** (data flow) | Dữ liệu đi từ phần tử này sang phần tử khác | Request HTTPS, câu SQL, message |
| `┄┄┄` | **Ranh giới tin cậy** (trust boundary) | Chỗ mức độ tin cậy thay đổi | Internet ↔ hệ thống của ta |

Lưu ý: DFD vẽ **dữ liệu đi đâu**, không vẽ class hay thứ tự gọi hàm. Nó gần với sơ đồ C4 mức container ([G3.06](../gd3-thiet-ke/06-uml-c4-erd.md)) hơn là class diagram.

### 3.2. Ranh giới tin cậy: nơi mối đe dọa tập trung

**Ranh giới tin cậy** là đường mà khi dữ liệu đi qua, mức độ tin cậy thay đổi. Hình ảnh: cửa kiểm soát an ninh ở sân bay. Bên ngoài cửa, ai cũng có thể đứng. Qua cửa rồi, mọi người đã được soi chiếu. Kẻ xấu muốn làm gì cũng phải **qua cửa**, nên cửa là chỗ đặt máy soi.

Trong phần mềm cũng vậy: dữ liệu bên trong vùng tin cậy đã được kiểm tra; dữ liệu từ bên ngoài chưa. Mọi kiểm tra ở [G8.05](05-bao-mat-api-supply-chain.md) (validate, xác thực, kiểm chữ ký webhook) đều là "máy soi" đặt ở một ranh giới. Vì vậy khi tìm mối đe dọa, ta bắt đầu từ **những luồng dữ liệu cắt qua ranh giới**.

Một ranh giới không nhất thiết là "Internet với bên trong". Nó có thể là:

- Giữa trình duyệt (code chạy trên máy khách, khách sửa được) và server.
- Giữa app và database (app chỉ nên có quyền tối thiểu trên DB).
- Giữa hệ thống của ta và bên thứ ba (cổng thanh toán, email).
- Giữa hai mức quyền trong cùng hệ thống (khách và người tổ chức).

### 3.3. DFD của TicketHub M7

Đến M7, TicketHub có REST API (M3), Redis giữ ghế (M3), queue gửi email (M6), đăng nhập qua Keycloak và webhook thanh toán (M7). Đây là sơ đồ:

```
                   ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄ TB1: Internet │ hệ thống TicketHub ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                                                    ┆
 [Khách hàng]  ──F1: HTTPS + JWT (giữ ghế, booking)─┼──►  ( P1: API TicketHub )  ──F5: SQL────────► ║ D1: PostgreSQL ║
 (trình duyệt)                                      ┆        │   ▲      │   │        ┄┄TB2┄┄          (users, events,
      │                                             ┆        │   │      │   └─F6: lệnh Redis──────► ║ D2: Redis ║  bookings,
      │                                             ┆        │   │      │                            (holds TTL,   tickets)
 [Người tổ chức] ──F2: HTTPS + JWT (tạo sự kiện)────┼──►     │   │      └─F10: "booking confirmed"──► ║ D3: RabbitMQ ║
      │                                             ┆        │   │                                       │
      │                                             ┆   F4: JWKS │                                  F11: message
      └──F3: đăng nhập (OIDC)──────────────────────┼──► ( P3: Keycloak )                                  ▼
                                                    ┆                                             ( P2: Worker email )
 [Nhân viên check-in] ──F13: HTTPS (quét QR)────────┼──► P1                                               │
                                                    ┆                                                     │
                   ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄ TB3: TicketHub │ bên thứ ba ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                                                    ┆                                                     │
 [Cổng thanh toán] ──F8: webhook (HMAC)─────────────┼──► P1                                  F12: API gửi email
       ▲     ◄──F9: API (tạo payment, hỏi trạng thái)── P1                                               ▼
       │                                            ┆                                      [Nhà cung cấp email]
 [Khách hàng] ──F7: nhập thẻ trên trang của cổng ───┘  (dữ liệu thẻ KHÔNG đi qua TicketHub)
```

Danh sách phần tử để làm việc (bảng này dễ dùng hơn sơ đồ khi đi từng bước):

| ID | Phần tử | Loại | Ghi chú |
|---|---|---|---|
| E1 | Khách hàng (trình duyệt) | Thực thể ngoài | Gồm cả bot và kẻ tấn công: ai cũng có thể là "khách" |
| E2 | Người tổ chức | Thực thể ngoài | Quyền cao hơn khách |
| E3 | Nhân viên check-in | Thực thể ngoài | Dùng thiết bị quét QR |
| E4 | Cổng thanh toán | Thực thể ngoài | Bên thứ ba, giữ dữ liệu thẻ |
| E5 | Nhà cung cấp email | Thực thể ngoài | Bên thứ ba |
| P1 | API TicketHub | Tiến trình | Spring Boot, nhiều instance |
| P2 | Worker email | Tiến trình | Đọc queue, gửi vé |
| P3 | Keycloak | Tiến trình | Phát JWT (RS256) |
| D1 | PostgreSQL | Kho dữ liệu | Dữ liệu cá nhân, booking |
| D2 | Redis | Kho dữ liệu | Lượt giữ ghế (TTL), bộ đếm rate limit |
| D3 | RabbitMQ | Kho dữ liệu | Message chờ gửi email |
| F1–F13 | Các luồng | Luồng dữ liệu | Xem sơ đồ |

Ranh giới:

| ID | Ranh giới | Luồng cắt qua |
|---|---|---|
| TB1 | Internet ↔ hệ thống TicketHub | F1, F2, F3, F13 (và F8 vào từ bên thứ ba) |
| TB2 | Tầng ứng dụng ↔ tầng dữ liệu | F5, F6, F10, F11 |
| TB3 | TicketHub ↔ bên thứ ba | F8, F9, F12 |

> ✅ **Tự kiểm tra 3:** (a) Vì sao "bot" không được vẽ thành một thực thể riêng? (b) Vì sao F7 (khách nhập thẻ) không đi qua P1? (c) TB2 là ranh giới "bên trong" hệ thống. Vì sao vẫn cần nó?
> <details><summary>Đáp án</summary>(a) Vì từ phía server, bot và khách thật đi qua cùng một luồng F1 với cùng dạng request; server không phân biệt được bằng sơ đồ. Mọi mối đe dọa từ bot được tìm thấy khi phân tích E1 và F1. (b) Đây là quyết định thiết kế ở G8.04: thẻ nhập trực tiếp trên trang của cổng, TicketHub không bao giờ chạm vào số thẻ. Vẽ ra để thấy rõ điều đó, và để nhận ra nếu sau này ai đó đổi thiết kế. (c) Vì nếu P1 bị chiếm (ví dụ lỗ hổng thư viện), ranh giới TB2 quyết định kẻ tấn công lấy được bao nhiêu: user DB chỉ có quyền tối thiểu, dữ liệu nhạy cảm đã mã hóa tầng ứng dụng. Phòng thủ nhiều lớp (defense in depth).</details>

---

## 4. Cái gì có thể sai: STRIDE

### 4.1. Sáu loại mối đe dọa

STRIDE (do Microsoft đưa ra) là sáu chữ cái đầu của sáu loại mối đe dọa. Mỗi loại là **mặt trái** của một tính chất bảo mật mà ta muốn có:

| Chữ | Mối đe dọa | Vi phạm tính chất | Câu hỏi để tự hỏi | Hình ảnh đời thường |
|---|---|---|---|---|
| **S** | **Spoofing** (giả mạo danh tính) | Xác thực (authentication) | Ai đó giả làm người/hệ thống khác được không? | Cầm thẻ nhân viên của người khác qua cửa |
| **T** | **Tampering** (sửa đổi) | Toàn vẹn (integrity) | Dữ liệu bị sửa trên đường đi hoặc khi lưu được không? | Tẩy xóa số tiền trên tờ séc |
| **R** | **Repudiation** (chối bỏ) | Không thể chối bỏ (non-repudiation) | Ai đó làm rồi nói "tôi không làm" mà ta không chứng minh được? | Nhận hàng rồi nói chưa nhận, không có chữ ký giao hàng |
| **I** | **Information disclosure** (lộ thông tin) | Bảo mật (confidentiality) | Thông tin lọt tới người không được xem? | Bảng lương bỏ quên trên máy photocopy |
| **D** | **Denial of service** (từ chối dịch vụ) | Khả dụng (availability) | Ai đó làm hệ thống không phục vụ được người khác? | Một người chiếm hết chỗ đỗ xe bằng xe hỏng |
| **E** | **Elevation of privilege** (leo thang quyền) | Phân quyền (authorization) | Ai đó làm được việc vượt quyền của mình? | Khách vào được bếp nhà hàng và tự sửa hóa đơn |

### 4.2. STRIDE theo từng phần tử

Cách ngây thơ là ngồi nghĩ "có những mối đe dọa nào?" rồi liệt kê. Kết quả phụ thuộc vào tâm trạng và kinh nghiệm của người ngồi; những gì không ai nghĩ tới thì bị bỏ sót, và đó thường là thứ nguy hiểm nhất.

Cách có hệ thống là **STRIDE-per-element**: đi qua **từng phần tử** của DFD, với mỗi loại phần tử chỉ hỏi những chữ cái **áp dụng được** cho nó:

| Loại phần tử | S | T | R | I | D | E | Vì sao |
|---|:-:|:-:|:-:|:-:|:-:|:-:|---|
| Thực thể bên ngoài | ✓ | | ✓ | | | | Ta chỉ quan tâm nó có bị giả mạo, và nó có chối bỏ hành động được không. Nó không phải code của ta nên không "bị sửa" hay "bị leo quyền" theo nghĩa của ta |
| Tiến trình | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | Code của ta: mọi thứ đều có thể sai |
| Kho dữ liệu | | ✓ | ✓* | ✓ | ✓ | | Dữ liệu bị sửa, bị đọc, bị làm đầy; (*) R khi kho chứa log kiểm toán |
| Luồng dữ liệu | | ✓ | | ✓ | ✓ | | Bị sửa, bị nghe lén, bị chặn trên đường |

Bảng này biến một câu hỏi mơ hồ ("có gì nguy hiểm?") thành một **danh sách kiểm tra hữu hạn**: 5 thực thể × 2 + 3 tiến trình × 6 + 3 kho × 4 + 13 luồng × 3 = 10 + 18 + 12 + 39 = **79 câu hỏi**. Nghe nhiều, nhưng phần lớn có câu trả lời nhanh ("F5 bị nghe lén? Có TLS với `verify-full`, đã xử lý"). Sức mạnh của danh sách là **không bỏ sót**.

Ở quy mô một người làm TicketHub, bạn không cần trả lời đủ 79 câu bằng văn bản. Hãy ưu tiên: **luồng cắt qua ranh giới** và **các phần tử ở hai đầu luồng đó** trước, rồi mới tới phần còn lại.

---

## 5. Đi từng bước trên DFD M7

Phần này làm mẫu cho bốn vùng quan trọng nhất, đúng thứ tự ưu tiên: webhook (tiền), API công khai (cửa chính), tầng dữ liệu, worker email. Ở mỗi bước, ta hỏi các chữ STRIDE áp dụng được, ghi lại mối đe dọa **cụ thể** (ai, làm gì, qua đâu, hậu quả gì), và biện pháp đã có hoặc cần thêm.

### 5.1. Bước 1: luồng F8 (webhook) và hai đầu E4, P1

F8 cắt qua TB3, mang thông điệp quyết định **ai có vé**. Đây là luồng giá trị cao nhất.

| Phần tử | Chữ | Câu hỏi | Mối đe dọa cụ thể | Biện pháp |
|---|---|---|---|---|
| E4 Cổng thanh toán | **S** | Ai đó giả làm cổng được không? | Kẻ tấn công gửi `POST /webhooks/payment` với `payment.succeeded` cho booking của mình, nhận vé miễn phí | Chữ ký HMAC trên body gốc, so hằng định (G8.05) |
| F8 | **T** | Nội dung bị sửa trên đường? | Sửa `amount` từ 500000 thành 5000 | HMAC bao toàn bộ body; đối chiếu số tiền với booking |
| F8 | **T** (phát lại) | Gói cũ hợp lệ bị gửi lại? | Ghi lại webhook thật của mình, gửi lại cho booking khác? Không được vì bookingId nằm trong body đã ký. Nhưng gửi lại **đúng** gói đó để kích hoạt xử lý lần hai | Timestamp trong phần ký, cửa sổ 5 phút, bảng event id unique |
| F8 | **I** | Ai nghe được nội dung? | Thông tin booking, email khách lộ khi đi qua mạng | HTTPS; cổng chỉ gửi tới URL HTTPS |
| F8 | **D** | Chặn hoặc làm ngập luồng? | Gửi hàng triệu webhook giả làm P1 tốn CPU tính HMAC | Rate limit endpoint webhook; HMAC rẻ (micro giây), kiểm header trước khi đọc body lớn; giới hạn kích thước body |
| E4 | **R** | Cổng chối "chưa từng gửi"? | Tranh chấp: khách nói đã trả, cổng không có ghi nhận | Lưu webhook đã nhận (id, thời điểm, chữ ký hợp lệ) làm bằng chứng; hỏi lại API cổng (F9) |
| P1 (endpoint webhook) | **E** | Webhook làm được nhiều hơn cần? | Handler webhook có thể đổi **mọi** trạng thái booking, kể cả hủy booking của người khác | Handler chỉ cho phép đúng chuyển trạng thái `PENDING_PAYMENT → CONFIRMED`/`PAYMENT_FAILED`; domain từ chối chuyển trạng thái không hợp lệ (như `InvalidSeatTransitionException` ở M0) |

Để ý dòng cuối: mối đe dọa **E** ở đây không phải "hacker chiếm root" mà là "một đường vào hợp lệ làm được nhiều hơn mức cần". Đó là cách nghĩ đúng về leo thang quyền.

### 5.2. Bước 2: luồng F1, F2 (API công khai) và E1, E2, P1

| Phần tử | Chữ | Mối đe dọa cụ thể | Biện pháp |
|---|---|---|---|
| E1 Khách | **S** | Đánh cắp JWT của người khác (XSS, log, máy dùng chung) rồi dùng | Access token sống ngắn (vài phút), refresh token xoay vòng, CSP giảm XSS, không log header `Authorization` |
| E1 Khách | **S** | Dò mật khẩu (credential stuffing bằng danh sách mật khẩu đã lộ) | Keycloak: khóa tạm, rate limit đăng nhập, MFA cho người tổ chức |
| F1 | **T** | Sửa giá, trạng thái, `customerId` trong request | DTO riêng, giá tính ở server, danh tính từ token (G8.05 mục 2.5) |
| P1 | **I** | Đổi `/bookings/B-124` thành `B-125` xem booking người khác (BOLA) | Kiểm sở hữu ở mọi truy vấn, trả `404` (G8.03) |
| P1 | **I** | Lỗi trả stack trace, tên bảng | Xử lý lỗi tập trung, thông báo chung + trace ID |
| P1 | **D** | 2.000 request giữ ghế mỗi giây từ bot | Rate limit token bucket theo người dùng + gateway theo IP (G8.05 mục 3) |
| E1 + P1 | **D** (lạm dụng nghiệp vụ) | 200 tài khoản giữ hết ghế đẹp, liên tục giữ lại khi hết hạn (lỗi số 2 ở mục 1) | Giới hạn ghế đang giữ theo **người** (xác minh số điện thoại khi giữ), giới hạn số lần giữ lại cùng ghế, phòng chờ ảo khi mở bán, theo dõi tỷ lệ "giữ mà không trả" |
| E1 | **R** | Khách nói "tôi không hề hủy vé", đòi hoàn tiền lần hai | Audit log: ai, làm gì, lúc nào, từ IP nào, với request id; log không sửa được (ghi vào kho chỉ-thêm) |
| P1 | **E** | Khách gọi `POST /events` (chức năng của người tổ chức) | Mặc định từ chối, kiểm vai trò ở mọi endpoint, test ma trận quyền (G8.03) |
| E2 Người tổ chức | **E** | Người tổ chức A sửa sự kiện của người tổ chức B | Kiểm sở hữu sự kiện, không chỉ kiểm vai trò |

Dòng "lạm dụng nghiệp vụ" là ví dụ cho một sự thật khó chịu: **mọi dòng code đều đúng** mà hệ thống vẫn bị lợi dụng. STRIDE vẫn bắt được nó vì ta hỏi chữ **D** cho E1 và P1: "ai đó làm hệ thống không phục vụ được người khác?". Câu trả lời không nhất thiết là gửi thật nhiều request; giữ hết ghế cũng làm người khác không mua được.

### 5.3. Bước 3: tầng dữ liệu (TB2: F5, F6, F10 và D1, D2, D3)

Giả định xấu nhất: **P1 đã bị chiếm** (ví dụ một lỗ hổng thư viện như Log4Shell). Câu hỏi ở TB2 là "thiệt hại dừng ở đâu?".

| Phần tử | Chữ | Mối đe dọa cụ thể | Biện pháp |
|---|---|---|---|
| D1 PostgreSQL | **I** | Bản backup hoặc dump bị lộ, đọc được số điện thoại, hash mật khẩu | Mật khẩu ở Keycloak (hash chậm); số điện thoại mã hóa tầng ứng dụng, khóa trong KMS (G8.04); backup mã hóa, bucket không công khai |
| D1 | **T** | SQL injection sửa trạng thái booking | Câu lệnh có tham số; user DB của app không có quyền `DROP`, `ALTER` |
| D1 | **R** | Admin sửa thẳng DB, không ai biết | Audit ở mức DB cho thao tác thủ công; quy trình truy cập production có phê duyệt |
| F5 | **I/T** | Nghe lén hoặc sửa luồng app ↔ DB | TLS với `sslmode=verify-full` |
| D2 Redis | **T** | Ai đó ghi thẳng vào Redis, xóa lượt giữ của người khác hoặc tạo lượt giữ giả | Redis có mật khẩu/ACL, không mở ra Internet, chỉ app truy cập; PostgreSQL là nguồn sự thật cho booking, Redis chỉ giữ trạng thái tạm |
| D2 | **D** | Redis đầy bộ nhớ (bot tạo hàng triệu key rate limit) | Key có TTL, cấu hình chính sách thu hồi bộ nhớ, giám sát |
| D3 RabbitMQ | **T** | Ghi message giả vào queue: "gửi vé B-124 tới attacker@evil.example" (lỗi số 3 ở mục 1) | Message chỉ chứa **booking id**; worker tự tra email người nhận từ DB. Quyền ghi queue chỉ cho P1 |
| D3 | **I** | Message chứa dữ liệu cá nhân nằm trong queue, lộ qua giao diện quản trị | Message tối thiểu (chỉ id); giao diện quản trị RabbitMQ không mở ra ngoài |

Dòng D3 **T** cho thấy giá trị của việc vẽ sơ đồ: chỉ khi nhìn thấy mũi tên F10 → D3 → F11 → P2, ta mới hỏi "ai khác ghi được vào D3?" và nhận ra thiết kế message chứa email là nguy hiểm. Cách sửa là **thay đổi thiết kế** (message chỉ chứa id), không phải thêm kiểm tra.

### 5.4. Bước 4: worker email (P2, F11, F12, E5)

| Phần tử | Chữ | Mối đe dọa cụ thể | Biện pháp |
|---|---|---|---|
| P2 | **S** | Email giả mạo TicketHub (phishing "vé của bạn") gửi tới khách | Cấu hình SPF, DKIM, DMARC cho tên miền gửi; nội dung email không yêu cầu nhập mật khẩu |
| P2 | **I** | Gửi nhầm vé cho người khác do xử lý trùng hoặc sai id | Idempotency theo booking id (G4.12); test |
| F12 | **I** | API key của nhà cung cấp email lộ | Secret manager, xoay vòng (G8.04) |
| E5 | **D** | Nhà cung cấp email sập, vé không được gửi | Retry có backoff, dead letter queue; khách vẫn xem vé trên web (chuyển giao rủi ro sang thiết kế khác) |
| P2 | **E** | Worker có quyền DB rộng như P1 | User DB riêng cho worker, chỉ đọc bảng cần thiết |

### 5.5. Phần còn lại

Còn F3 (đăng nhập), F4 (JWKS), F9 (gọi cổng), F13 (check-in), P3 (Keycloak). Bạn sẽ làm chúng ở bài tập 2. Một gợi ý cho F4: nếu P1 lấy JWKS qua HTTP thường, kẻ đứng giữa thay khóa công khai bằng khóa của họ và tự ký token hợp lệ (chữ **S** và **T** trên F4).

---

## 6. Cây tấn công: nhìn từ phía kẻ tấn công

STRIDE đi từ **sơ đồ** ra mối đe dọa. Một cách bổ sung là đi từ **mục tiêu của kẻ tấn công** ngược xuống: **cây tấn công** (attack tree). Gốc là mục tiêu; mỗi nhánh con là một cách đạt được nó; nhánh `HOẶC` thì chỉ cần một, nhánh `VÀ` thì cần tất cả.

Mục tiêu: **"Có vé Rock Night mà không trả đủ tiền"**.

```
Có vé mà không trả đủ tiền (HOẶC)
├── 1. Làm TicketHub tin là đã trả tiền (HOẶC)
│   ├── 1.1 Gửi webhook giả ........................... chặn bởi: HMAC (T01)
│   ├── 1.2 Phát lại webhook thật của booking khác ...... chặn bởi: bookingId nằm trong body đã ký
│   ├── 1.3 Trả 5.000đ cho booking 500.000đ (VÀ)
│   │   ├── tạo payment với số tiền sai ở phía cổng ... (nếu TicketHub gửi số tiền do client đưa)
│   │   └── TicketHub không đối chiếu số tiền ......... chặn bởi: đối chiếu amount (T02)
│   └── 1.4 Lấy secret webhook (HOẶC)
│       ├── secret trong Git ............................ chặn bởi: gitleaks, secret manager (G8.04)
│       └── secret trong log ............................ chặn bởi: không log secret
├── 2. Sửa booking của chính mình thành CONFIRMED
│   ├── 2.1 Mass assignment "status" .................... chặn bởi: DTO (T05)
│   └── 2.2 Ghi thẳng vào DB/Redis ...................... chặn bởi: TB2 không mở ra ngoài
├── 3. Lấy vé của người khác
│   ├── 3.1 Xem booking của người khác (BOLA) ........... chặn bởi: kiểm sở hữu (T06)
│   ├── 3.2 Ghi message giả vào queue email ............. chặn bởi: message chỉ có id (T14)
│   └── 3.3 Đoán mã vé/QR ............................... chặn bởi: mã vé ngẫu nhiên đủ dài, QR có chữ ký
└── 4. Hoàn tiền nhưng giữ vé
    └── 4.1 Hủy booking sau khi đã check-in ............. chặn bởi: domain cấm hủy vé đã dùng
```

Cây này giúp thấy những đường mà STRIDE theo từng phần tử dễ bỏ qua, như nhánh 1.3 (cần **hai** điều kiện cùng lúc) và nhánh 4 (lạm dụng quy trình hoàn tiền). Hai cách bổ sung cho nhau: STRIDE cho **độ phủ**, cây tấn công cho **chiều sâu** theo mục tiêu.

---

## 7. Chúng ta sẽ làm gì: xếp hạng và xử lý

### 7.1. Xếp hạng đơn giản

Không thể sửa mọi thứ cùng lúc. Với một dự án như TicketHub, thang đơn giản 3 mức là đủ:

| | Ảnh hưởng thấp (1) | Ảnh hưởng trung bình (2) | Ảnh hưởng cao (3) |
|---|---|---|---|
| **Khả năng cao (3)** | 3 · Trung bình | 6 · **Cao** | 9 · **Rất cao** |
| **Khả năng trung bình (2)** | 2 · Thấp | 4 · Trung bình | 6 · **Cao** |
| **Khả năng thấp (1)** | 1 · Thấp | 2 · Thấp | 3 · Trung bình |

Cách chấm:

- **Khả năng**: kẻ tấn công cần gì? Chỉ cần một trình duyệt và đọc tài liệu công khai (cao)? Cần tài khoản hợp lệ (trung bình)? Cần quyền truy cập mạng nội bộ (thấp)?
- **Ảnh hưởng**: mất tiền, lộ dữ liệu cá nhân nhiều người, ngừng bán vé lúc mở bán (cao)? Ảnh hưởng một người, khắc phục được (trung bình)? Phiền toái (thấp)?

Có những thang chi tiết hơn (OWASP Risk Rating Methodology, CVSS cho lỗ hổng cụ thể). Nói thật: ở quy mô này, thảo luận để chấm "cao hay trung bình" có giá trị hơn con số chính xác. Điều quan trọng là **ghi lại lý do** chấm điểm.

### 7.2. Bốn cách xử lý

| Cách | Nghĩa | Ví dụ TicketHub |
|---|---|---|
| **Giảm thiểu** (mitigate) | Thêm biện pháp làm giảm khả năng hoặc ảnh hưởng | HMAC cho webhook, rate limit |
| **Loại bỏ** (eliminate) | Đổi thiết kế để mối đe dọa không còn | Không lưu số thẻ; message queue chỉ chứa id |
| **Chuyển giao** (transfer) | Để bên khác chịu, có hợp đồng hoặc chuyên môn | DDoS cỡ lớn giao cho CDN/WAF của nhà cung cấp cloud; dữ liệu thẻ giao cho cổng thanh toán (chuẩn PCI DSS) |
| **Chấp nhận** (accept) | Biết rủi ro, quyết định không làm gì, **ghi lại lý do và ai quyết định** | Nhân viên cổng thanh toán gian lận: khả năng rất thấp, ngoài tầm kiểm soát |

"Loại bỏ" là cách tốt nhất khi làm được: không có gì để tấn công thì không cần phòng thủ. Đó là lý do threat modeling nên làm **lúc thiết kế**, khi đổi thiết kế còn rẻ.

"Chấp nhận" không phải "lờ đi". Một rủi ro được chấp nhận có tên người quyết định, lý do, và ngày xem lại.

---

## 8. Bảng threat model TicketHub M7

Đây là phần lõi của tài liệu `docs/security/threat-model.md` mà M7 yêu cầu. Bảng gộp các bước ở mục 5 thành một danh sách có ID, để mỗi dòng trở thành một issue có thể theo dõi.

| ID | Phần tử | STRIDE | Mối đe dọa | K | A | Rủi ro | Xử lý | Biện pháp | Kiểm chứng |
|---|---|---|---|:-:|:-:|---|---|---|---|
| T01 | F8, E4 | S | Webhook giả "đã thanh toán" | 3 | 3 | Rất cao | Giảm thiểu | HMAC-SHA256 trên body gốc, so hằng định | Test: webhook ký sai bị từ chối, booking không đổi |
| T02 | F8 | T | Sửa số tiền, hoặc số tiền trả thiếu | 2 | 3 | Cao | Giảm thiểu | HMAC + đối chiếu `amount` với tổng booking | Test: chữ ký đúng nhưng thiếu tiền → không xác nhận |
| T03 | F8 | T | Phát lại webhook, cổng retry | 3 | 2 | Cao | Giảm thiểu | Timestamp đã ký (5 phút) + bảng event id unique | Test: cùng event id hai lần → xử lý một lần |
| T04 | E1, P1 | D | Bot giữ hết ghế bằng nhiều tài khoản | 3 | 3 | Rất cao | Giảm thiểu | Giới hạn ghế theo người đã xác minh, rate limit, phòng chờ ảo lúc mở bán, theo dõi tỷ lệ giữ-không-trả | Load test kịch bản bot (M8); metric cảnh báo |
| T05 | F1 | T | Mass assignment giá, trạng thái | 3 | 3 | Rất cao | Loại bỏ | DTO riêng; giá tính ở server | Test: gửi `status`, `price` bị bỏ qua |
| T06 | P1 | I | Xem booking người khác (BOLA) | 3 | 2 | Cao | Giảm thiểu | Kiểm sở hữu ở mọi truy vấn, trả `404` | Test ma trận quyền |
| T07 | P1 | E | Khách gọi API của người tổ chức | 2 | 3 | Cao | Giảm thiểu | Mặc định từ chối, kiểm vai trò + sở hữu | Test ma trận quyền |
| T08 | E1 | S | Credential stuffing | 3 | 2 | Cao | Giảm thiểu + chuyển giao | Keycloak: khóa tạm, rate limit, chặn mật khẩu đã lộ, MFA cho người tổ chức | Cấu hình realm được review; test đăng nhập sai 6 lần |
| T09 | E1 | R | Khách chối đã hủy vé | 2 | 2 | Trung bình | Giảm thiểu | Audit log chỉ-thêm: ai, gì, lúc nào, request id | Test: hủy vé sinh bản ghi audit |
| T10 | D1 | I | Backup/dump bị lộ | 1 | 3 | Trung bình | Giảm thiểu | Mã hóa số điện thoại tầng ứng dụng; backup mã hóa; mật khẩu ở Keycloak | Review cấu hình bucket; test giải mã sai AAD |
| T11 | P1 | I | Stack trace, chi tiết lỗi lộ ra ngoài | 2 | 1 | Thấp | Giảm thiểu | Xử lý lỗi tập trung | Test: lỗi 500 không có stack trace |
| T12 | F1 | D | Body khổng lồ, danh sách ghế khổng lồ | 3 | 2 | Cao | Giảm thiểu | Giới hạn body, `@Size` | Test: 9 ghế → `400` |
| T13 | P1 | E | Thư viện có lỗ hổng cho phép chạy code (kiểu Log4Shell) | 1 | 3 | Trung bình | Giảm thiểu | Dependabot, Trivy, cập nhật hằng tuần; quyền DB tối thiểu (TB2) | CI có bước quét, fail với CRITICAL |
| T14 | D3 | T | Message giả gửi vé tới email kẻ tấn công | 1 | 3 | Trung bình | Loại bỏ | Message chỉ chứa booking id; worker tra email từ DB | Test: worker bỏ qua trường email lạ trong message |
| T15 | F4 | S, T | JWKS bị thay, kẻ tấn công tự ký token | 1 | 3 | Trung bình | Giảm thiểu | JWKS qua HTTPS, cấu hình issuer cố định, chỉ chấp nhận RS256 | Test: token ký bằng khóa lạ bị từ chối |
| T16 | Toàn hệ thống | D | DDoS cỡ lớn lúc mở bán | 1 | 3 | Trung bình | Chuyển giao | CDN/WAF của nhà cung cấp | Có trong runbook mở bán |
| T17 | E4 | S | Nhân viên cổng thanh toán gian lận | 1 | 2 | Thấp | Chấp nhận | Ngoài tầm kiểm soát; đối soát giao dịch hằng ngày phát hiện sai lệch | Ghi lý do, người quyết định, xem lại mỗi năm |

(K = khả năng, A = ảnh hưởng, theo thang ở mục 7.1.)

Mỗi dòng "Rất cao" và "Cao" trở thành một **issue** có nhãn `security`, với acceptance criteria chính là cột "Kiểm chứng". Một mối đe dọa chỉ được coi là đã xử lý khi **có test chứng minh** (hoặc, với biện pháp không test được bằng code như cấu hình WAF, có bước kiểm tra trong runbook). Đây là câu hỏi 4 của Shostack: "làm có tốt không?".

Phần còn lại của tài liệu `threat-model.md`:

```markdown
# Threat model TicketHub (M7)

## Phạm vi và giả định
- Phạm vi: API công khai, đăng nhập (Keycloak), webhook thanh toán, worker email, check-in.
- Ngoài phạm vi: hạ tầng cloud (dựa vào nhà cung cấp), frontend (chỉ xét phần ảnh hưởng tới API).
- Giả định: TLS ở mọi luồng qua mạng; secret trong secret manager; P1 có thể bị chiếm (thiết kế TB2 theo giả định này).

## Sơ đồ luồng dữ liệu
(DFD, bảng phần tử, bảng ranh giới)

## Mối đe dọa
(bảng T01–T17)

## Rủi ro đã chấp nhận
| ID | Lý do | Người quyết định | Ngày xem lại |

## Lịch sử
| Ngày | Thay đổi | Người cập nhật |
```

---

## 9. Khi nào làm, làm bao lâu

**Khi nào:**

- Khi thiết kế tính năng có **ranh giới tin cậy mới**: webhook, upload file, API cho đối tác, tích hợp bên thứ ba, ứng dụng check-in chạy trên thiết bị ngoài.
- Khi thay đổi kiến trúc: M8 tách Payment service ra riêng tạo ra một ranh giới mới giữa hai service, và luồng F8 đổi đích.
- Khi có sự cố bảo mật: postmortem ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)) hỏi "vì sao threat model không thấy?".

**Bao lâu:** với một tính năng, 30–60 phút với bảng trắng (hoặc giấy) là đủ cho lần đầu: vẽ phần DFD liên quan, đi STRIDE trên các luồng cắt ranh giới, ghi các dòng mới vào bảng. Kết quả là một mục "Security considerations" trong design doc ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)) và vài issue.

**Ai:** lý tưởng là người thiết kế cùng một người khác (đồng đội, mentor), vì người thiết kế thường "tin" thiết kế của mình. Khi làm một mình, hãy đóng vai kẻ tấn công thật sự: "nếu tôi muốn có vé miễn phí, tôi sẽ thử gì đầu tiên?".

**Công cụ:** giấy và bút là đủ. Nếu muốn sơ đồ đẹp và lưu được: OWASP Threat Dragon (miễn phí), Microsoft Threat Modeling Tool, hoặc vẽ Mermaid/ASCII trong file Markdown để review qua PR như mọi tài liệu khác.

Threat model là tài liệu **sống**. Một threat model không cập nhật sau khi thêm tính năng chuyển nhượng vé sẽ cho cảm giác an toàn sai.

---

## 10. Luyện tập

### Bài 1 (giấy): phân loại STRIDE

Mỗi mối đe dọa thuộc chữ nào (có thể nhiều chữ)?

1. Kẻ tấn công lấy cookie phiên của người tổ chức qua XSS rồi sửa giá vé sự kiện.
2. Người tổ chức nói "tôi không hề đổi giờ diễn", sự kiện đã đổi giờ và khách đòi hoàn tiền.
3. Endpoint `/actuator/env` mở ra Internet.
4. Mã QR vé chỉ là `booking-124-seat-A1`, ai cũng tự in được.
5. Một khách gửi request hủy vé với `bookingId` của người khác và thành công.
6. Bot gửi 10.000 email đặt lại mật khẩu cho cùng một người.

<details>
<summary>🔑 Đáp án</summary>

1. **S** (giả làm người tổ chức bằng cookie đánh cắp) dẫn tới **T** (sửa dữ liệu sự kiện). Gốc là XSS; biện pháp: escape đầu ra, CSP, cookie `HttpOnly`.
2. **R**. Biện pháp: audit log có người thực hiện và thời điểm cho mọi thay đổi sự kiện.
3. **I** (lộ biến môi trường, có thể có secret); có thể dẫn tới **E** nếu secret lộ ra cho phép truy cập hệ thống khác.
4. **S** (giả mạo vé) và **T** (tự tạo nội dung vé). Biện pháp: QR chứa dữ liệu có chữ ký (Ed25519, G8.04) hoặc mã ngẫu nhiên đủ dài tra trên server.
5. **E** (làm được việc vượt quyền: hủy vé không phải của mình). Đây là BOLA trên thao tác ghi.
6. **D** đối với nạn nhân (hộp thư ngập, dịch vụ email của TicketHub có thể bị nhà cung cấp chặn vì spam). Biện pháp: rate limit theo email đích và theo IP.

</details>

### Bài 2: hoàn thiện phần còn lại của DFD M7

Áp dụng STRIDE-per-element cho F3, F4, F9, F13 và P3 (mục 5.5). Với mỗi phần tử, viết ít nhất một dòng theo định dạng bảng ở mục 8 (ID, phần tử, chữ, mối đe dọa, K, A, rủi ro, xử lý, biện pháp, kiểm chứng).

**Kết quả mong đợi:** khoảng 8–12 dòng mới. Tự kiểm tra: mỗi luồng có ít nhất một trong T/I/D; P3 có ít nhất S và E; không có dòng nào thiếu cột "Kiểm chứng".

<details>
<summary>🔑 Đáp án mẫu (không phải duy nhất)</summary>

| ID | Phần tử | STRIDE | Mối đe dọa | K | A | Xử lý | Biện pháp | Kiểm chứng |
|---|---|---|---|:-:|:-:|---|---|---|
| T18 | F3 | I | Authorization code hoặc token lộ qua URL, referrer | 2 | 3 | Giảm thiểu | Authorization Code + PKCE, không dùng implicit flow, `Referrer-Policy` | Review cấu hình client Keycloak |
| T19 | F3 | S | Trang đăng nhập giả (phishing) | 2 | 2 | Giảm thiểu | Một tên miền đăng nhập cố định, MFA cho người tổ chức | Hướng dẫn trong email gửi khách |
| T20 | P3 | S, E | Tài khoản admin Keycloak bị chiếm, tự cấp vai trò | 1 | 3 | Giảm thiểu | Console admin không mở ra Internet, MFA, ít người có quyền | Review định kỳ danh sách admin |
| T21 | P3 | D | Keycloak sập, không ai đăng nhập được lúc mở bán | 2 | 3 | Giảm thiểu | Chạy nhiều instance; API kiểm JWT bằng JWKS đã cache nên người đã đăng nhập vẫn mua được | Chaos test M9 |
| T22 | F4 | S, T | JWKS bị thay (T15 ở mục 8) | 1 | 3 | Giảm thiểu | HTTPS, issuer cố định | Test token ký khóa lạ |
| T23 | F9 | I | API key cổng thanh toán lộ qua log | 2 | 3 | Giảm thiểu | Không log header; secret manager | Test log không chứa key |
| T24 | F9 | D | Cổng thanh toán chậm làm cạn thread của P1 | 2 | 2 | Giảm thiểu | Timeout, circuit breaker (G9.04) | Test với cổng giả trả chậm |
| T25 | F13 | S | Thiết bị check-in bị mất, người lạ dùng để đánh dấu vé đã vào | 2 | 2 | Giảm thiểu | Tài khoản check-in riêng theo sự kiện, thu hồi được, chỉ hoạt động trong khung giờ sự kiện | Test token check-in hết hạn |
| T26 | F13 | T | Một QR dùng hai lần (chụp màn hình chia sẻ) | 3 | 2 | Giảm thiểu | Server đánh dấu vé đã dùng một cách nguyên tử; lần quét thứ hai báo "đã vào lúc ..." | Test quét hai lần đồng thời |

</details>

### Bài 3: tính năng mới "chuyển nhượng vé qua email"

Khách A chuyển vé cho bạn B bằng cách nhập email của B. B nhận email có link, bấm vào, đăng nhập, nhận vé. (1) Vẽ phần DFD thay đổi. (2) Áp dụng STRIDE. (3) Chọn 3 mối đe dọa rủi ro cao nhất và viết thành 3 issue có acceptance criteria.

<details>
<summary>🔑 Đáp án mẫu</summary>

(1) Thêm luồng: A → P1 (yêu cầu chuyển, email đích), P1 → D3 → P2 → E5 → B (email có link), B → P1 (bấm link, chấp nhận). Ranh giới mới: link trong email đi qua hệ thống bên ngoài (hộp thư của B) trước khi quay lại.

(2) STRIDE:
- **S**: người khác chặn hoặc chuyển tiếp email, bấm link trước B → link phải yêu cầu đăng nhập đúng tài khoản có email đó, token một lần, hết hạn ngắn.
- **T**: sửa ID vé trong link để nhận vé khác → token ngẫu nhiên tra trên server (hoặc có chữ ký), gắn với đúng một vé.
- **R**: A nói "tôi không chuyển" → audit log.
- **I**: link hoặc email lộ thông tin vé, tên A → nội dung email tối thiểu.
- **D**: spam lời mời chuyển nhượng tới email bất kỳ → giới hạn số lần chuyển mỗi vé, rate limit.
- **E**: B hủy vé để nhận tiền hoàn → tiền hoàn về người mua gốc; quyền của người nhận bị giới hạn. Hoặc A chuyển rồi vẫn dùng QR cũ → QR cũ bị vô hiệu ngay khi chuyển.

(3) Ví dụ issue:
- *SEC: token chuyển nhượng dùng một lần.* AC: token ngẫu nhiên ≥ 128 bit; hết hạn sau 48 giờ; dùng lần hai trả `410`; chỉ tài khoản có email đích mới chấp nhận được.
- *SEC: vô hiệu QR cũ khi chuyển nhượng.* AC: sau khi B chấp nhận, quét QR của A báo "vé đã chuyển"; test quét đồng thời.
- *SEC: giới hạn chuyển nhượng.* AC: tối đa 2 lần chuyển mỗi vé; tối đa 10 lời mời mỗi giờ mỗi tài khoản; vượt thì `429`.

</details>

### Bài 4 (giấy): xếp hạng và chọn cách xử lý

Với mỗi mối đe dọa, chấm K và A theo mục 7.1, rồi chọn cách xử lý, giải thích một câu.

1. Kẻ tấn công đọc được log ứng dụng chứa số điện thoại khách.
2. Thiên thạch rơi vào trung tâm dữ liệu.
3. Khách dùng 5 thẻ tín dụng khác nhau để mua 40 vé rồi bán lại giá cao.
4. Một PR của Dependabot nâng thư viện JSON lên bản có cửa hậu.

<details>
<summary>🔑 Đáp án mẫu</summary>

1. K 2, A 2 → Trung bình. **Loại bỏ**: không ghi số điện thoại vào log (che dữ liệu khi log, G7.01). Rẻ và triệt để.
2. K 1, A 3 → Trung bình theo bảng, nhưng thực tế xử lý bằng **chuyển giao**: nhà cung cấp cloud có nhiều vùng; backup ở vùng khác. Ví dụ này cho thấy bảng điểm chỉ là công cụ hỗ trợ, quyết định vẫn cần suy nghĩ.
3. K 3, A 2 → Cao. **Giảm thiểu** bằng giới hạn vé theo người đã xác minh (không theo thẻ), tên trên vé, chính sách chuyển nhượng có kiểm soát. Không loại bỏ hoàn toàn được; đây là vấn đề nghiệp vụ, cần người tổ chức quyết định mức chấp nhận.
4. K 1, A 3 → Trung bình. **Giảm thiểu**: review PR của Dependabot như mọi PR (xem changelog, phiên bản nhảy lớn bất thường), không bật tự động merge cho dependency chạy ở runtime; SBOM để biết bản nào đang chạy nếu cần thu hồi. Nói thật: rất khó phát hiện trước (vụ xz utils), nên phòng thủ nhiều lớp (quyền tối thiểu, TB2) quan trọng.

</details>

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Không vẽ sơ đồ, liệt kê mối đe dọa theo cảm hứng | Bỏ sót những gì không ai nghĩ tới, thường là nguy hiểm nhất | DFD + STRIDE-per-element (mục 4.2) |
| Vẽ class diagram thay vì DFD | Không thấy dữ liệu đi qua ranh giới nào | DFD: dữ liệu đi đâu, qua ranh giới nào |
| Quên ranh giới bên trong (app ↔ DB, app ↔ queue) | Khi app bị chiếm, không có lớp phòng thủ thứ hai | Giả định P1 bị chiếm, thiết kế TB2 (mục 5.3) |
| Mối đe dọa mơ hồ: "hacker tấn công API" | Không hành động được, không test được | Ai, làm gì, qua phần tử nào, hậu quả gì |
| Danh sách 200 mối đe dọa không ưu tiên | Không ai đọc, không ai sửa | Xếp hạng K × A, làm từ trên xuống |
| Tài liệu đẹp, không ra issue nào | Không có gì thay đổi trong hệ thống | Mỗi dòng Cao/Rất cao thành issue có test |
| "Chấp nhận" mà không ghi lý do | Thực chất là lờ đi | Ghi lý do, người quyết định, ngày xem lại |
| Chỉ nghĩ tới hacker kỹ thuật | Bỏ sót lạm dụng nghiệp vụ: bot, scalper, gian lận hoàn tiền | Hỏi chữ D và E với cả người dùng hợp lệ; cây tấn công theo mục tiêu |
| Làm một lần lúc đầu dự án | Thêm tính năng là thêm ranh giới | Làm lại khi có ranh giới mới hoặc đổi kiến trúc |
| Thêm kiểm tra khi có thể đổi thiết kế | Kiểm tra có thể bị quên ở một chỗ | Ưu tiên **loại bỏ** (message chỉ có id, không lưu thẻ) |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Threat modeling là gì, làm lúc nào?</summary>

Là hoạt động có hệ thống để trả lời bốn câu hỏi: đang xây gì, cái gì có thể sai, sẽ làm gì với nó, làm có tốt không. Làm lúc thiết kế (rẻ nhất để sửa), và làm lại khi thêm ranh giới tin cậy mới hoặc đổi kiến trúc. Nó tìm được lỗi thiết kế mà công cụ quét mã không tìm được, như webhook không xác minh nguồn hay lạm dụng nghiệp vụ.

</details>

<details>
<summary><b>Q2.</b> Giải thích STRIDE, cho mỗi chữ một ví dụ trong hệ thống đặt vé.</summary>

Spoofing: webhook giả "đã thanh toán". Tampering: sửa giá trong request. Repudiation: khách chối đã hủy vé, không có audit log. Information disclosure: xem booking người khác bằng cách đổi id. Denial of service: bot giữ hết ghế lúc mở bán. Elevation of privilege: khách gọi được API tạo sự kiện. Mỗi chữ là mặt trái của một tính chất: xác thực, toàn vẹn, không chối bỏ, bảo mật, khả dụng, phân quyền.

</details>

<details>
<summary><b>Q3.</b> Ranh giới tin cậy là gì, vì sao quan trọng?</summary>

Là chỗ dữ liệu đi từ vùng có mức tin cậy này sang vùng khác (Internet vào API, app vào DB, bên thứ ba vào hệ thống). Mọi kiểm tra (xác thực, validate, kiểm chữ ký) đều đặt ở ranh giới, và kẻ tấn công phải đi qua ranh giới, nên đó là nơi tập trung tìm mối đe dọa trước. Ranh giới bên trong (app ↔ DB) giới hạn thiệt hại khi một thành phần bị chiếm.

</details>

<details>
<summary><b>Q4.</b> Bạn có 50 mối đe dọa và thời gian cho 5. Chọn thế nào?</summary>

Xếp hạng theo khả năng × ảnh hưởng, ghi lý do. Ưu tiên những gì kẻ tấn công làm được dễ dàng mà gây mất tiền hoặc lộ dữ liệu nhiều người. Với mỗi mục, xem có **loại bỏ** được bằng đổi thiết kế không (thường rẻ nhất về lâu dài). Phần còn lại: chuyển giao nếu có bên chuyên môn, chấp nhận có ghi lại lý do và ngày xem lại. Mỗi mục được chọn thành issue có test.

</details>

<details>
<summary><b>Q5.</b> STRIDE và cây tấn công khác nhau thế nào?</summary>

STRIDE-per-element đi từ sơ đồ hệ thống, hỏi sáu câu cho mỗi phần tử: cho độ phủ, ít bỏ sót. Cây tấn công đi từ một mục tiêu của kẻ tấn công, chia nhỏ thành các cách đạt được (HOẶC/VÀ): cho chiều sâu, thấy được tấn công cần kết hợp nhiều điều kiện. Dùng cả hai: STRIDE để liệt kê, cây tấn công để kiểm tra các mục tiêu giá trị cao nhất (ví dụ "có vé không trả tiền").

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt

- Threat modeling tìm **lỗi thiết kế**, thứ mà công cụ quét mã không tìm được. Làm lúc thiết kế, làm lại khi có ranh giới mới.
- Bốn câu hỏi: xây gì, cái gì sai được, làm gì, làm có tốt không.
- DFD có bốn loại phần tử (thực thể ngoài, tiến trình, kho dữ liệu, luồng) và **ranh giới tin cậy**; mối đe dọa tập trung ở luồng cắt qua ranh giới.
- STRIDE: giả mạo, sửa đổi, chối bỏ, lộ thông tin, từ chối dịch vụ, leo thang quyền. Áp dụng **theo từng phần tử**, mỗi loại phần tử chỉ hỏi các chữ phù hợp.
- Giả định một thành phần bị chiếm để thiết kế ranh giới bên trong.
- Xếp hạng khả năng × ảnh hưởng; xử lý bằng giảm thiểu, loại bỏ, chuyển giao, chấp nhận (có ghi lại).
- Mỗi mối đe dọa quan trọng thành issue có test; threat model là tài liệu sống.

### 13.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Bốn câu hỏi của threat modeling? | Xây gì? Cái gì sai được? Làm gì? Làm có tốt không? |
| Bốn loại phần tử DFD? | Thực thể ngoài, tiến trình, kho dữ liệu, luồng dữ liệu |
| STRIDE áp dụng cho thực thể bên ngoài? | S, R |
| STRIDE áp dụng cho luồng dữ liệu? | T, I, D |
| Chữ nào áp dụng cho tiến trình? | Cả sáu |
| R trong STRIDE vi phạm tính chất nào? | Không chối bỏ được (non-repudiation) |
| Cách xử lý tốt nhất khi làm được? | Loại bỏ (đổi thiết kế) |
| "Chấp nhận" rủi ro cần ghi gì? | Lý do, người quyết định, ngày xem lại |
| Vì sao message queue chỉ nên chứa id? | Ai ghi được vào queue cũng không điều khiển được dữ liệu nhạy cảm (T14) |

### 13.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người không học lập trình: **"Trước khi mở bán vé, đội TicketHub làm gì để đoán trước kẻ gian sẽ thử những trò nào?"** Nói được ý sơ đồ có các "cửa kiểm soát", ý sáu câu hỏi ở mỗi cửa, và ý "mỗi lo ngại phải thành một việc cần làm có kiểm tra", là bạn đã hiểu.

### 13.4. Luyện thêm

- **Elevation of Privilege** (trò chơi bài của Microsoft, tải miễn phí): chơi với bạn bè trên DFD của TicketHub, mỗi lá bài là một mối đe dọa STRIDE cụ thể.
- **OWASP Threat Dragon**: vẽ lại DFD mục 3.3 bằng công cụ, xem nó gợi ý mối đe dọa gì so với bảng của bạn.

## Đọc thêm

- Adam Shostack, *Threat Modeling: Designing for Security* (Wiley, 2014): phần I về bốn câu hỏi và DFD, phần II về STRIDE và cây tấn công.
- Adam Shostack, *Threats: What Every Engineer Should Learn From Star Wars* (Wiley, 2023): cách nghĩ về từng loại STRIDE, dễ đọc.
- Threat Modeling Manifesto (threatmodelingmanifesto.org): giá trị và nguyên tắc, rất ngắn.
- OWASP Threat Modeling Cheat Sheet và OWASP Risk Rating Methodology.
- OWASP API Security Top 10 (2023): danh sách đối chiếu cho các mối đe dọa của API.
