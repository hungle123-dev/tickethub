# G2.02 — Scrum và Kanban

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: đọc lại board đang dùng · Roadmap: GĐ2 "Scrum (sprint, ceremonies, vai trò), Kanban (WIP limit)"

## Vì sao cần?

Hầu hết công ty phần mềm làm theo Scrum, Kanban, hoặc lai giữa hai. Ngày đầu đi làm bạn sẽ dự **daily standup**, **sprint planning**, kéo thẻ trên board. Hiểu **mục đích** của từng nghi thức giúp bạn tham gia có giá trị thay vì "họp cho có".

## 1. Scrum

### Vai trò
| Vai trò | Trách nhiệm |
|---|---|
| **Product Owner (PO)** | Quyết định **làm gì** và **thứ tự ưu tiên**; giữ product backlog |
| **Scrum Master** | Giữ quy trình trơn tru, gỡ vướng mắc cho team |
| **Developers** | Quyết định **làm thế nào**; cam kết sprint goal |

### Artifact
| Artifact | Là gì |
|---|---|
| **Product backlog** | Danh sách mọi việc có thể làm, sắp theo ưu tiên |
| **Sprint backlog** | Việc chọn cho sprint này + kế hoạch làm |
| **Increment** | Phần mềm chạy được, đạt **Definition of Done**, sau mỗi sprint |

### Sự kiện (ceremony)
```
Sprint (1–4 tuần, TicketHub: 2 tuần)
├─ Sprint Planning      đầu sprint: chọn việc, đặt sprint goal
├─ Daily Scrum          15 phút mỗi ngày
├─ (làm việc)
├─ Sprint Review        cuối sprint: demo cho stakeholder, lấy phản hồi
└─ Sprint Retrospective cuối sprint: cải tiến CÁCH LÀM
```

**Daily Scrum** không phải báo cáo cho sếp. Mục đích: **phát hiện vướng mắc** và **phối hợp**. Ba câu hỏi gợi ý: hôm qua làm gì cho sprint goal, hôm nay làm gì, có gì cản trở.

**Retrospective** quan trọng bậc nhất mà hay bị bỏ: cái gì tốt (giữ), cái gì chưa tốt (đổi), thử gì sprint sau. Một cải tiến nhỏ mỗi sprint → sau một năm là khác biệt lớn.

### Sprint goal
Một câu nói **vì sao** sprint này có giá trị. Ví dụ Sprint 2 TicketHub: *"Tạo được sự kiện, xem sơ đồ ghế và giữ ghế có thời hạn qua CLI."*

## 2. Kanban

Hình dung: **bếp nhà hàng**. Phiếu gọi món đi qua các trạm: chờ → đang nấu → chờ ra món → đã ra. Mỗi trạm chỉ xử lý được một số món cùng lúc.

```
| Backlog | Ready | In progress (≤2) | Review (≤2) | Done |
|   ...   |  ...  |  SEAT-01         |             | DOM-03 |
```

Nguyên tắc:
1. **Trực quan hóa** luồng công việc trên board.
2. **Giới hạn WIP** (work in progress): mỗi cột tối đa N thẻ. Đầy thì **không kéo thêm**, mà giúp đẩy thẻ đang dở đi tiếp.
3. **Quản lý luồng**: đo **lead time** (từ lúc tạo tới Done) và **cycle time** (từ lúc bắt đầu làm tới Done), tìm chỗ tắc.
4. Không có sprint cố định; kéo việc liên tục.

**Vì sao giới hạn WIP?** Làm 5 việc cùng lúc thì việc nào cũng dở, chuyển đổi liên tục tốn sức (context switch, [G0.14](../gd0-nen-tang/14-he-dieu-hanh.md)). "**Ngừng bắt đầu, bắt đầu hoàn thành.**"

## 3. So sánh

| | Scrum | Kanban |
|---|---|---|
| Nhịp | Sprint cố định | Liên tục |
| Cam kết | Sprint backlog | Giới hạn WIP |
| Vai trò | PO, SM, Dev | Không bắt buộc |
| Thay đổi giữa chừng | Hạn chế trong sprint | Bất cứ lúc nào |
| Hợp với | Phát triển tính năng có kế hoạch | Vận hành, hỗ trợ, việc tới liên tục |

**Scrumban**: sprint + board có giới hạn WIP. Rất phổ biến.

## 4. Definition of Ready / Definition of Done

- **DoR**: story đủ rõ để bắt đầu: có acceptance criteria, đã ước lượng, không còn phụ thuộc chưa giải quyết.
- **DoD**: thế nào là "xong thật": code + test + CI xanh + review + tài liệu + merge.

"Xong code nhưng chưa test" **không phải** Done. Xem DoD chi tiết ở [G5.06](../gd5-kiem-thu/06-test-plan.md).

## Trong TicketHub

Project board #3 "TicketHub" là **Scrumban**:
- Cột: Backlog → Ready → In progress → Review → Done.
- Tự động hóa: thêm issue → Backlog; PR liên kết → Review; PR merge/issue đóng → Done.
- Sprint 2 tuần, mỗi sprint có goal và tổng story point ([G2.05](05-uoc-luong.md)).
- Một người làm → giữ **WIP = 1** ở In progress: làm xong một story rồi mới bắt đầu story khác.

Gợi ý retro cuối Sprint 2 (tự làm, 15 phút): 3 điều tốt, 3 điều chưa tốt, 1 thử nghiệm cho Sprint 3.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Daily thành buổi báo cáo 45 phút | 15 phút, chỉ nêu vướng mắc; thảo luận sâu thì tách riêng |
| Bỏ retro vì "bận" | Retro là cách duy nhất để cải tiến quy trình |
| Cột In progress có 6 thẻ | Giới hạn WIP |
| Kéo thêm việc giữa sprint liên tục | Đổi sprint goal có chủ đích, hoặc dùng Kanban |
| "Done" nhưng chưa merge | Theo DoD |

## Tóm tắt

- Scrum: sprint cố định, 3 vai trò, 3 artifact, 4 sự kiện; retro để cải tiến.
- Kanban: trực quan hóa, giới hạn WIP, đo luồng; ngừng bắt đầu, bắt đầu hoàn thành.
- DoR/DoD làm rõ "sẵn sàng" và "xong".

## Bài tập

1. Viết sprint goal cho Sprint 3 của TicketHub dựa trên backlog M0.
2. Board có 4 thẻ ở In progress, 0 ở Review, WIP limit của In progress là 2. Bạn nên làm gì?
3. Viết retro ngắn cho Sprint 1 (8 story, 17 SP) của TicketHub theo mẫu: tốt / chưa tốt / thử.

<details>
<summary>Xem đáp án</summary>

1. Ví dụ: *"Khách đặt và hủy được vé, được gợi ý N ghế liền nhau tốt nhất; hệ thống không bao giờ bán trùng ghế khi nhiều người giữ cùng lúc."*
2. Không bắt đầu việc mới. Hoàn thành hoặc dồn sức đẩy 2 thẻ đang dở sang Review (có thể tạm đưa thẻ ít ưu tiên về Ready).
3. Ví dụ: Tốt: CI và bảo vệ nhánh có từ đầu; Conventional Commits tự kiểm tra. Chưa tốt: nhiều việc hạ tầng do AI làm, người học chưa hiểu sâu. Thử: mỗi story đọc bài học trước, tự code, AI chỉ review.

</details>

## Đọc thêm

- scrumguides.org: The Scrum Guide (ngắn, ~14 trang)
- *Kanban* (David J. Anderson)
- Atlassian Agile Coach: atlassian.com/agile
