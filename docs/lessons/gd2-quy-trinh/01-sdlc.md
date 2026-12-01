# G2.01 — SDLC: Waterfall, V-Model, Agile

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: ngay · Roadmap: GĐ2 "SDLC: Waterfall, V-Model, Agile"

## Vì sao cần?

[Bài 0.1](../00-bat-dau/01-buc-tranh-tong.md) đã giới thiệu các **hoạt động** của phần mềm: yêu cầu → thiết kế → code → test → triển khai → vận hành. Bài này trả lời: **sắp xếp các hoạt động đó theo thứ tự và nhịp độ nào?** Mỗi cách sắp xếp (gọi là **mô hình SDLC**) hợp với một loại dự án.

## 1. Waterfall (thác nước)

```
Yêu cầu ─► Thiết kế ─► Lập trình ─► Kiểm thử ─► Triển khai ─► Bảo trì
 (xong hẳn mới sang bước sau, khó quay ngược)
```

Hình dung: **xây cầu**. Phải có bản vẽ hoàn chỉnh trước khi đổ móng; đổ bê tông rồi thì sửa thiết kế cực kỳ tốn kém.

| Ưu | Nhược |
|---|---|
| Rõ ràng, dễ lập kế hoạch và hợp đồng | Người dùng chỉ thấy sản phẩm ở **cuối** |
| Tài liệu đầy đủ | Yêu cầu đổi giữa chừng → rất tốn |
| Hợp với yêu cầu ổn định, quy định chặt | Lỗi thiết kế phát hiện muộn |

Phù hợp: thiết bị y tế, hàng không, hệ thống có hợp đồng phạm vi cố định.

## 2. V-Model

Waterfall bổ sung: **mỗi bước thiết kế có một mức test tương ứng**, được lên kế hoạch ngay từ lúc thiết kế.

```
Yêu cầu người dùng ─────────────────── Acceptance test
   Thiết kế hệ thống ─────────────── System test
      Thiết kế kiến trúc ────────── Integration test
         Thiết kế module ──────── Unit test
                       \  Lập trình  /
```

Ý tưởng còn giá trị đến nay: **nghĩ về cách kiểm chứng ngay khi đặt ra yêu cầu.** Acceptance criteria của mỗi story TicketHub chính là tinh thần này ([G2.03](03-yeu-cau.md)).

## 3. Agile

**Agile Manifesto** (2001) ưu tiên:
- **Con người và tương tác** hơn quy trình và công cụ;
- **Phần mềm chạy được** hơn tài liệu toàn diện;
- **Cộng tác với khách hàng** hơn đàm phán hợp đồng;
- **Đáp ứng thay đổi** hơn bám theo kế hoạch.

(Vế sau vẫn có giá trị, nhưng vế trước được coi trọng hơn.)

```
┌──────────── Vòng lặp 1–4 tuần ────────────┐
│ Lập kế hoạch → Thiết kế → Code → Test → Demo│ ──► phản hồi ──► vòng lặp tiếp
└────────────────────────────────────────────┘
```

Hình dung: **nấu ăn cho khách quen**: nấu một món, cho nếm, điều chỉnh, nấu món tiếp.

| Ưu | Nhược |
|---|---|
| Người dùng thấy sản phẩm sớm, góp ý sớm | Khó cam kết ngày hoàn thành toàn bộ phạm vi |
| Đón nhận thay đổi | Cần khách hàng/PO tham gia liên tục |
| Rủi ro được lộ ra sớm | Dễ bị hiểu sai thành "không cần tài liệu, không cần kế hoạch" |

Agile là **triết lý**; Scrum, Kanban, XP là các **khung làm việc** cụ thể ([G2.02](02-scrum-kanban.md)).

## 4. So sánh và chọn

| Câu hỏi | Waterfall / V | Agile |
|---|---|---|
| Yêu cầu có rõ và ổn định không? | Có | Chưa rõ, sẽ thay đổi |
| Sai sót có hậu quả nghiêm trọng, cần chứng nhận? | Có | Không quá |
| Khách hàng tham gia thường xuyên được? | Không | Có |
| Cần ra thị trường sớm để học? | Không | Có |

Thực tế đa số công ty phần mềm làm **Agile có pha trộn**: vẫn có thiết kế trước ở mức vừa đủ (design doc, ADR), vẫn có kế hoạch theo quý.

## 5. DevOps: kéo dài vòng lặp tới vận hành

Agile rút ngắn vòng **làm → nhận phản hồi**. DevOps kéo vòng lặp sang **triển khai và vận hành**: người viết code cũng chịu trách nhiệm code chạy trên production, với CI/CD và giám sát tự động (GĐ6, GĐ7).

## Trong TicketHub

TicketHub làm **Agile (Scrum nhẹ)**: sprint 2 tuần, backlog, board, demo cuối sprint. Nhưng cũng mượn ý tưởng tốt của mô hình khác:
- **V-Model**: mỗi story có acceptance criteria → thành test.
- **Thiết kế vừa đủ trước**: glossary, class diagram M0, ADR trước khi code lớn.
- **DevOps** từ đầu: CI chạy mọi PR.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| "Agile nên không cần tài liệu" | Tài liệu **vừa đủ**, luôn cập nhật |
| "Agile nên không cần thiết kế" | Thiết kế liên tục, quyết định lớn ghi ADR |
| Gọi là Agile nhưng 6 tháng mới demo một lần | Vòng lặp ngắn là cốt lõi |
| Dùng Waterfall cho sản phẩm chưa rõ người dùng muốn gì | Làm nhỏ, thử, học |

## Tóm tắt

- Waterfall: tuần tự, rõ ràng, khó đổi. V-Model: mỗi bước thiết kế gắn một mức test.
- Agile: vòng lặp ngắn, phản hồi sớm, đón nhận thay đổi.
- DevOps kéo vòng lặp tới vận hành. TicketHub: Agile + thiết kế vừa đủ + CI.

## Bài tập

1. Chọn mô hình cho: (a) phần mềm điều khiển máy thở; (b) app đặt vé cho startup chưa biết khách hàng cần gì; (c) hệ thống thuế theo luật mới, hạn chót cố định.
2. Ghép mức test của V-Model với các hoạt động trong TicketHub: unit test `SeatTest`, test end-to-end lệnh CLI, demo cuối sprint.
3. Câu "phần mềm chạy được hơn tài liệu toàn diện" có nghĩa là không viết tài liệu không? Giải thích.

<details>
<summary>Xem đáp án</summary>

1. (a) V-Model/Waterfall: an toàn tính mạng, cần chứng nhận, yêu cầu ổn định. (b) Agile: cần học nhanh từ người dùng. (c) Lai: phạm vi do luật cố định (nghiêng Waterfall), nhưng vẫn có thể làm theo vòng lặp để phát hiện vấn đề sớm.
2. `SeatTest` → unit test (thiết kế module). Test lệnh CLI → system test. Demo cuối sprint + kiểm acceptance criteria → acceptance test.
3. Không. Nghĩa là khi phải chọn, ưu tiên phần mềm chạy được; tài liệu vẫn cần nhưng vừa đủ và có ích (README, ADR, glossary của TicketHub).

</details>

## Đọc thêm

- agilemanifesto.org (đọc cả 12 nguyên tắc)
- *Software Engineering* (Ian Sommerville), chương 2–3
