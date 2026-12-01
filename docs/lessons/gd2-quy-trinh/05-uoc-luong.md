# G2.05 — Ước lượng: story point, planning poker, chia nhỏ việc

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: lập kế hoạch Sprint 3 · Roadmap: GĐ2 "Ước lượng, chia nhỏ task, công cụ (Jira, GitHub Projects)"

## Vì sao cần?

"Bao giờ xong?" là câu hỏi bạn nghe mỗi tuần. Ước lượng không phải để đoán **chính xác**, mà để:
- lập kế hoạch đủ việc cho một sprint (không quá ít, không quá nhiều);
- phát hiện sớm việc **quá lớn** hoặc **chưa rõ**;
- trao đổi về rủi ro với người hỏi.

## 1. Vì sao ước lượng bằng giờ thường sai?

Con người ước lượng **giá trị tuyệt đối** rất kém (cái cây này cao bao nhiêu mét?) nhưng so sánh **tương đối** khá tốt (cây này cao gấp đôi cây kia). Giờ làm việc còn phụ thuộc người làm, số cuộc họp, bị gián đoạn...

## 2. Story point

**Story point (SP)** = đơn vị **tương đối** đo "độ lớn" của story, gộp ba yếu tố:
- **khối lượng** công việc;
- **độ phức tạp**;
- **độ không chắc chắn / rủi ro**.

Dùng dãy gần Fibonacci: **1, 2, 3, 5, 8, 13**. Khoảng cách tăng dần vì việc càng lớn càng khó ước lượng chính xác (không có ý nghĩa gì khi tranh luận 6 hay 7).

| SP | Ví dụ TicketHub |
|---|---|
| 1 | Sửa thông điệp lỗi, thêm một test |
| 2 | SEAT-02 in sơ đồ ghế (rõ ràng, ít rủi ro) |
| 3 | SEAT-01 tạo sự kiện + sơ đồ ghế |
| 5 | SEAT-03 giữ ghế có TTL (heap, Clock, all-or-nothing) |
| 8 | Việc lớn, nhiều ẩn số → **cân nhắc chia nhỏ** |
| 13+ | Quá lớn để làm trong sprint → **bắt buộc chia** |

Lưu ý: SEAT-09 trong backlog đang ghi **6 SP**, không thuộc dãy → nên ước lượng lại thành 5 hoặc 8 (và nếu là 8, cân nhắc chia "BFS" và "Dijkstra" thành hai story).

## 3. Planning poker

1. PO đọc story, team hỏi cho rõ.
2. Mỗi người **bí mật** chọn một lá số.
3. **Cùng lật**. (Tránh "hiệu ứng mỏ neo": nghe người đầu tiên nói 3 thì ai cũng nghiêng về 3.)
4. Chênh lệch lớn (2 và 8) → người thấp nhất và cao nhất **giải thích**. Thường là một người biết rủi ro mà người kia không biết, hoặc hiểu phạm vi khác nhau.
5. Ước lượng lại tới khi gần thống nhất.

Giá trị thật của planning poker là **cuộc thảo luận**, không phải con số.

## 4. Velocity và lập kế hoạch sprint

**Velocity** = tổng SP của story **thật sự Done** trong một sprint. Lấy trung bình 3 sprint gần nhất để lập kế hoạch sprint tiếp.

TicketHub: Sprint 1 hoàn thành 8 story, **17 SP** → Sprint 2 lên kế hoạch khoảng 17 SP.

⚠️ Velocity dùng để **team tự lập kế hoạch**, không dùng để so sánh team, đánh giá cá nhân. Làm vậy thì người ta sẽ "lạm phát" điểm.

## 5. Chia nhỏ việc

Story nhỏ → ước lượng chính xác hơn, PR nhỏ hơn, review nhanh hơn, phản hồi sớm hơn.

Các cách chia (theo **lát cắt dọc**, mỗi phần vẫn có giá trị dùng được):

| Cách | Ví dụ |
|---|---|
| Theo luồng: thành công trước, lỗi sau | Giữ ghế (luồng chính) → hết hạn → all-or-nothing |
| Theo quy tắc nghiệp vụ | Giá cố định → giá mua sớm → giá sinh viên |
| Theo dữ liệu | Một ghế → nhiều ghế |
| Theo thao tác | Tạo → xem → sửa → xóa |
| Theo mức chất lượng | Chạy đúng → chạy nhanh |
| Spike (nghiên cứu có giới hạn thời gian) | "Thử Redis TTL trong 4 giờ, viết ghi chú" |

❌ **Lát cắt ngang** (chia theo tầng: "làm database", "làm API", "làm UI") → không phần nào dùng được một mình.

**Task** bên trong story (viết test, sửa CLI, cập nhật README) thì không cần ước lượng SP.

## 6. Khi bị hỏi "bao giờ xong?"

- Trả lời bằng **khoảng** và **độ tin cậy**: "khoảng 3–5 ngày, chắc chắn hơn sau khi thử xong phần heap."
- Nêu **giả định**: "nếu không phải hỗ trợ giữ ghế cho nhiều sự kiện cùng lúc."
- Cập nhật **sớm** khi phát hiện trễ, đừng đợi đến hạn.

## 7. Công cụ

GitHub Projects (TicketHub đang dùng), Jira, Linear, Trello: cùng ý tưởng (backlog, board, trường SP, sprint/iteration). Học khái niệm, công cụ nào cũng dùng được.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Quy đổi 1 SP = 4 giờ | SP là tương đối; quy đổi làm mất ý nghĩa |
| Một người ước lượng cho cả team | Cả team ước lượng (người làm biết rõ nhất) |
| Story 13 SP vẫn đưa vào sprint | Chia nhỏ |
| Ép team tăng velocity | Velocity là công cụ lập kế hoạch, không phải KPI |
| Không tính thời gian review, sửa lỗi, họp | Velocity thực tế đã tính sẵn những thứ này |

## Tóm tắt

- Ước lượng tương đối bằng story point (1, 2, 3, 5, 8, 13), gộp khối lượng + độ phức tạp + rủi ro.
- Planning poker: cùng lật, bàn về chênh lệch.
- Velocity để lập kế hoạch; story lớn thì chia theo lát cắt dọc.

## Bài tập

1. Ước lượng SP (so với SEAT-02 = 2) cho: SEAT-06 (trie), SEAT-07 (hàng chờ), CONC-02 (khóa thô + khóa mịn + đo).
2. Chia "Thanh toán online cho booking" thành ít nhất 3 story theo lát cắt dọc.
3. Sprint 2 lên kế hoạch 17 SP nhưng chỉ xong 11 SP. Retro nên hỏi những gì?

<details>
<summary>Xem đáp án</summary>

1. Gợi ý (khớp backlog): SEAT-06 = 3, SEAT-07 = 3, CONC-02 = 5. Nếu bạn ra số khác, ghi lại lý do: đó chính là giá trị của ước lượng.
2. (a) Thanh toán thành công bằng thẻ test → booking CONFIRMED; (b) thanh toán thất bại → hold được giữ nguyên tới hết hạn; (c) webhook từ cổng thanh toán đến trễ hoặc trùng lặp được xử lý idempotent; (d) hoàn tiền khi hủy.
3. Story nào chưa xong, vì sao (ước lượng thiếu, phát sinh việc ngoài kế hoạch, bị chặn)? Story có quá lớn? Có kéo thêm việc giữa sprint? Sprint sau lên kế hoạch ít hơn hay chia nhỏ hơn?

</details>

## Đọc thêm

- *Agile Estimating and Planning* (Mike Cohn)
- Humanizing Work: "The Humanizing Work Guide to Splitting User Stories"
- docs.github.com: "About Projects" (iterations, custom fields)
