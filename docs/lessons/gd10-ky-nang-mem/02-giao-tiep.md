# G10.02 — Giao tiếp và đàm phán phạm vi

> Mức: ⚪ · Đọc trong: 25 phút · Học trước: — · Roadmap: GĐ10 "Giao tiếp với PM/stakeholder, đàm phán phạm vi, báo cáo tiến độ"

## Vì sao cần?

Kỹ sư giỏi kỹ thuật nhưng giao tiếp kém thường gặp: làm đúng cái **không ai cần**, báo "sắp xong" suốt hai tuần rồi trễ, bị giao việc không thể làm mà không dám nói. Phần lớn dự án thất bại vì **hiểu sai và kỳ vọng lệch**, không phải vì thuật toán. Giao tiếp là kỹ năng kỹ thuật.

## 1. Hiểu đúng yêu cầu

- Hỏi **"để làm gì?"** trước **"làm thế nào?"**. "Thêm nút xuất Excel" → để làm gì? → "để kế toán đối chiếu doanh thu" → có thể một báo cáo có sẵn đối chiếu tốt hơn.
- **Nhắc lại bằng lời của mình**: "Mình hiểu là... đúng không?"
- Viết **acceptance criteria** cụ thể và xác nhận trước khi làm ([G2.03](../gd2-quy-trinh/03-yeu-cau.md)).
- Hỏi về **trường hợp biên** sớm: "Nếu khách hủy lúc còn 47 giờ thì sao?"

## 2. Báo cáo tiến độ

Người quản lý không cần chi tiết kỹ thuật; họ cần biết: **đúng hạn không? có rủi ro gì? cần họ làm gì?**

```
Cập nhật SEAT-03 (giữ ghế có TTL):
✅ Xong: min-heap hold + expireHolds, test đơn luồng.
🔄 Đang làm: all-or-nothing khi giữ nhiều ghế.
⚠️ Rủi ro: chưa rõ hold hết hạn đúng lúc đang xác nhận thì xử lý sao → cần quyết định nghiệp vụ.
📅 Dự kiến: xong thứ Năm nếu chốt được câu hỏi trên trước thứ Ba.
```

- **Báo tin xấu sớm.** "Có thể trễ 2 ngày vì X" vào thứ Hai tốt hơn nhiều so với "trễ rồi" vào thứ Sáu. Không ai thích bất ngờ.
- "Xong" nghĩa là đạt **DoD** (đã merge, có test), không phải "code chạy trên máy em" ([G5.06](../gd5-kiem-thu/06-test-plan.md)).
- Với dự án cá nhân: viết cập nhật ngắn trong issue/Project board mỗi tuần — vừa luyện kỹ năng, vừa thành nhật ký học tập.

## 3. Đàm phán phạm vi

**Tam giác dự án**: phạm vi – thời gian – nguồn lực (chất lượng thì **không** được đem ra đánh đổi một cách ngầm định). Khi bị yêu cầu thêm việc mà không thêm thời gian:

❌ "Không được." / ❌ Im lặng nhận rồi làm đêm, cắt test.

✅ Đưa ra **lựa chọn**:
> "Thêm tính năng hàng chờ vào sprint này thì có 3 cách: (1) dời SEAT-05 sang sprint sau; (2) làm hàng chờ bản đơn giản (không tự động mời, chỉ thông báo); (3) giữ nguyên phạm vi và lùi phát hành 1 tuần. Anh/chị muốn chọn cách nào?"

- Nói **"có, nếu..."** thay vì **"không"**.
- Chia nhỏ: làm phần giá trị nhất trước (MVP), phần còn lại sau ([G2.05](../gd2-quy-trinh/05-uoc-luong.md)).
- Ước lượng là **khoảng** có độ tin cậy ("3–5 ngày"), không phải lời hứa.
- Ghi lại thỏa thuận (issue, email) để tránh "tôi tưởng là...".

## 4. Nói "tôi không biết"

"Tôi chưa biết, để tôi tìm hiểu và trả lời trước 3 giờ chiều" là câu trả lời **chuyên nghiệp**. Đoán bừa rồi sai làm mất niềm tin nhiều hơn.

Khi **bị kẹt**: quy tắc 30–60 phút. Tự tìm hiểu có giới hạn thời gian, rồi hỏi, kèm: bạn đang làm gì, mong đợi gì, đã thử gì, lỗi cụ thể. Câu hỏi tốt được trả lời nhanh.

## 5. Bất đồng kỹ thuật

- Tranh luận về **ý tưởng**, không về **con người**.
- Dựa vào **dữ liệu và tiêu chí** đã thống nhất ("mục tiêu là p99 < 300ms; phương án A đo được 150ms, B 400ms").
- **Disagree and commit**: nói rõ ý kiến; khi nhóm đã quyết, làm hết sức theo quyết định đó. Ghi ADR để sau này xem lại có cơ sở.
- Review code: góp ý về code, có lý do, đề xuất cụ thể; phân biệt "bắt buộc" và "gợi ý" ([G1.10](../gd1-cong-cu/10-code-review.md)).

## 6. Giao tiếp bất đồng bộ (làm việc từ xa)

- Tin nhắn **tự đủ nghĩa**: không gửi "chào anh" rồi chờ. Gửi luôn câu hỏi kèm ngữ cảnh.
- Thảo luận quyết định ở nơi **lưu lại được** (issue, PR), không chỉ trong cuộc gọi.
- Tóm tắt cuộc họp: quyết định gì, ai làm gì, hạn khi nào.

## 7. Với người không làm kỹ thuật

- Nói theo **tác động nghiệp vụ**: không phải "cần thêm index", mà "trang tìm sự kiện sẽ nhanh gấp 10 lần, giảm khách bỏ đi".
- Dùng phép so sánh: "Nợ kỹ thuật giống như lãi thẻ tín dụng" ([G10.03](03-trade-off-tech-debt.md)).
- Tránh từ viết tắt; nếu phải dùng, giải thích một lần.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Làm ngay khi chưa hiểu "để làm gì" | Hỏi mục đích, nhắc lại, chốt acceptance criteria |
| "Sắp xong" kéo dài | Cập nhật có cấu trúc, báo rủi ro sớm |
| Nhận thêm việc, cắt test để kịp | Đưa lựa chọn về phạm vi/thời gian |
| Kẹt cả ngày không hỏi | Giới hạn thời gian, hỏi kèm ngữ cảnh |
| Quyết định trong cuộc gọi, không ghi lại | Issue/ADR/tóm tắt |

## Tóm tắt

- Hiểu "để làm gì" trước "làm thế nào"; nhắc lại; chốt tiêu chí.
- Báo cáo: tiến độ, rủi ro, cần gì; báo tin xấu sớm.
- Đàm phán bằng lựa chọn: phạm vi – thời gian – nguồn lực; chất lượng không là thứ bị cắt ngầm.
- "Không biết" + hạn trả lời là chuyên nghiệp; hỏi đúng cách khi kẹt.
- Bất đồng dựa trên dữ liệu; disagree and commit.

## Bài tập

1. Viết cập nhật tiến độ Sprint 2 hiện tại của bạn theo mẫu mục 2.
2. PO yêu cầu thêm "đăng nhập bằng Google" vào M0 (CLI). Viết câu trả lời đàm phán.
3. Viết lại câu hỏi này cho tốt: "Code em bị lỗi, anh xem giúp với."

<details>
<summary>Xem đáp án</summary>

1. Tự làm, dựa trên Project board thật.
2. "Đăng nhập bằng Google cần ứng dụng web và luồng OAuth (redirect về trình duyệt) — M0 là CLI nên chưa phù hợp. Đề xuất: đưa vào M7 cùng phần bảo mật, khi đã có REST API. Nếu cần nhận diện khách hàng sớm hơn, M0 có thể dùng tham số `--customer` đơn giản. Anh/chị thấy được không?"
3. "Em đang làm SEAT-03 (nhánh `feat/SEAT-03-hold-ttl`). Test `expiresHoldsInOrder` lỗi: mong đợi A1 được nhả trước A2, nhưng thực tế ngược lại (log đính kèm). Em đã kiểm tra `compareTo` của `Hold` và thử in heap sau mỗi lần thêm. Em nghi `Comparator` đang so sánh theo `createdAt` thay vì `expiresAt`. Anh xem giúp hướng nghi ngờ này đúng không ạ?"

</details>

## Đọc thêm

- *The Staff Engineer's Path* (Tanya Reilly), các chương về giao tiếp
- *Crucial Conversations* (Patterson et al.)
- Julia Evans: "Asking good questions" (jvns.ca)
