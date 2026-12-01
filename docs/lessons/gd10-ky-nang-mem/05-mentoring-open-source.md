# G10.05 — Mentoring, chia sẻ kiến thức, đóng góp open source

> Mức: ⚪ · Đọc trong: 25 phút · Học trước: — · Roadmap: GĐ10 "Mentoring, chia sẻ kiến thức, đóng góp open source, xây dựng portfolio"

## Vì sao cần?

Từ junior lên senior, thước đo thay đổi: không chỉ "bạn làm được gì" mà "**bạn giúp đội làm được gì**". Dạy lại người khác là cách học sâu nhất (bạn phát hiện chỗ mình chưa hiểu thật). Đóng góp open source cho bạn kinh nghiệm làm việc với codebase lớn, review khắt khe, người lạ — và một hồ sơ công khai mà nhà tuyển dụng xem được.

## 1. Học bằng cách dạy

- **Kỹ thuật Feynman**: giải thích khái niệm bằng lời đơn giản như cho người mới; chỗ nào bạn vấp là chỗ bạn chưa hiểu.
- Viết blog/ghi chú sau mỗi story khó: "Tôi đã làm hold có TTL bằng min-heap thế nào, và sai ở đâu".
- Trình bày ngắn (10 phút) cho bạn bè/câu lạc bộ: "Race condition trong bán vé và 3 cách chống".
- Trả lời câu hỏi trên diễn đàn, Stack Overflow, nhóm học.

## 2. Mentoring

### Khi được mentor
- Đến buổi gặp với **câu hỏi cụ thể** và những gì đã thử.
- Hỏi về **cách suy nghĩ**, không chỉ đáp án: "Anh nhìn vào đâu đầu tiên khi debug lỗi này?"
- Nhận phản hồi không phòng thủ; ghi lại và hành động.
- Mentor không chỉ là người hơn nhiều tuổi nghề: bạn cùng lớp giỏi hơn bạn ở một mảng cũng là mentor.

### Khi mentor người khác
- **Hỏi trước khi chỉ**: "Em nghĩ vấn đề nằm ở đâu?" Dẫn dắt để họ tự tìm ra.
- Để họ **tự gõ phím**; đừng giành bàn phím.
- Chia việc vừa sức, tăng dần độ khó; khen cụ thể ("cách em tách `transition()` làm test gọn hẳn").
- Review code có tính dạy: giải thích **vì sao**, chỉ tài liệu để đọc thêm ([G1.10](../gd1-cong-cu/10-code-review.md)).
- Tạo **tài liệu onboarding** để người sau không hỏi lại cùng câu hỏi ([G10.01](01-viet-tai-lieu.md)).

## 3. Đóng góp open source

### Bắt đầu từ đâu?
1. **Dự án bạn đang dùng**: JUnit, AssertJ, picocli, Spring, thư viện nhỏ hơn càng dễ bắt đầu.
2. Đọc `README`, `CONTRIBUTING.md`, quy tắc ứng xử (Code of Conduct).
3. Tìm issue nhãn `good first issue`, `help wanted`, `documentation`.
4. Đóng góp nhỏ trước: sửa tài liệu, thêm ví dụ, thêm test, tái hiện bug.

### Quy trình
```bash
# Fork trên GitHub, rồi:
git clone https://github.com/<bạn>/<dự-án>.git
git remote add upstream https://github.com/<chủ>/<dự-án>.git
git switch -c fix/typo-in-readme
# sửa, chạy build + test của dự án theo CONTRIBUTING
git commit -m "docs: fix typo in README"
git push -u origin fix/typo-in-readme
# mở PR từ fork vào upstream
```

- **Bình luận trên issue trước** khi làm việc lớn ("Tôi muốn làm issue này, hướng tiếp cận là X, được không?") — tránh làm uổng công.
- Tuân thủ phong cách code, quy ước commit của dự án (không phải của bạn).
- PR nhỏ, mô tả rõ, có test ([G1.03](../gd1-cong-cu/03-branching-commit.md)).
- **Kiên nhẫn và lịch sự**: maintainer thường là tình nguyện viên. Phản hồi review nhanh, không tranh cãi gay gắt.
- Đóng góp không chỉ là code: báo bug tốt (có bước tái hiện — [G5.06](../gd5-kiem-thu/06-test-plan.md)), trả lời câu hỏi, dịch tài liệu, review PR khác.

### Giấy phép
Mỗi dự án có **license** (MIT, Apache-2.0, GPL...) quy định người khác được dùng code thế nào. TicketHub cũng cần một file `LICENSE` nếu bạn muốn công khai và cho phép người khác dùng (xem issue #3 của dự án).

## 4. Portfolio: biến TicketHub thành câu chuyện

Nhà tuyển dụng có vài phút cho repo của bạn. Giúp họ thấy giá trị nhanh:
- **README** mạnh: vấn đề, kiến trúc (sơ đồ), cách chạy, **những gì đã học/đo được**.
- **Số liệu**: "p99 giữ ghế 85ms ở 2.000 req/s; 0 ghế bán trùng sau 1 triệu lượt giữ đồng thời trong load test".
- **ADR** cho thấy tư duy trade-off; **postmortem** cho thấy trưởng thành vận hành ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)).
- Lịch sử commit/PR sạch, CI xanh, issue và Project board có tổ chức → cho thấy **cách làm việc chuyên nghiệp**.
- Một bài viết/blog: "Xây hệ thống bán vé chống bán trùng: từ `synchronized` tới `SELECT ... FOR UPDATE SKIP LOCKED`".
- Chuẩn bị **kể** về dự án trong 2 phút và trả lời "vì sao" cho mọi quyết định — đây là lúc việc **tự viết code** (thay vì để AI viết) được đền đáp ([G10.04](04-ai-coding-tools.md)).

## 5. Học liên tục

- Đọc changelog/blog của công nghệ chính (Java, Spring, PostgreSQL) — vài phút mỗi tuần.
- Đọc **postmortem** công khai của các công ty; đọc code của dự án tốt.
- Một cuốn sách kỹ thuật mỗi quý (danh sách "Đọc thêm" của bộ bài này là điểm khởi đầu).
- Cộng đồng: meetup, hội thảo địa phương, nhóm học.
- Định kỳ xem lại [SWE-Roadmap](../../SWE-Roadmap.md): mình đang ở đâu, tiếp theo là gì.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| PR lớn cho dự án lạ mà không hỏi trước | Bình luận trên issue, đề xuất hướng |
| Bỏ qua CONTRIBUTING của dự án | Đọc kỹ, làm theo |
| Mentor bằng cách làm hộ | Hỏi, dẫn dắt, để họ tự làm |
| Portfolio chỉ có danh sách công nghệ | Câu chuyện + số liệu + quyết định |
| Học một mình, không chia sẻ | Viết, trình bày, trả lời câu hỏi |

## Tóm tắt

- Dạy lại là cách học sâu nhất (Feynman); viết và trình bày điều đã học.
- Được mentor: câu hỏi cụ thể, hỏi cách nghĩ. Mentor người khác: hỏi trước khi chỉ, để họ tự làm.
- Open source: bắt đầu nhỏ, đọc CONTRIBUTING, hỏi trước việc lớn, kiên nhẫn; chú ý license.
- Portfolio: câu chuyện, số liệu đo được, ADR, postmortem, quy trình chuyên nghiệp.

## Bài tập

1. Giải thích "race condition khi giữ ghế" trong 5 câu cho người không học lập trình.
2. Tìm một `good first issue` trong một thư viện TicketHub đang dùng (JUnit, AssertJ, picocli). Đọc CONTRIBUTING và viết kế hoạch đóng góp.
3. Viết phần "Điểm nổi bật" (5 gạch đầu dòng) cho README của TicketHub — những gì bạn **sẽ** đo và chứng minh được khi xong M4.

<details>
<summary>Xem đáp án</summary>

1. Gợi ý: "Hai người cùng bấm mua ghế A1 gần như cùng lúc. Hệ thống kiểm tra cho người thứ nhất: ghế trống. Trước khi kịp ghi 'đã bán', hệ thống kiểm tra cho người thứ hai: vẫn trống. Cả hai được báo mua thành công cho cùng một ghế. Cách sửa là làm cho bước 'kiểm tra và ghi' thành một bước không thể bị chen ngang."
2. Tự làm.
3. Ví dụ: chống bán trùng được chứng minh bằng test 100 luồng lặp lại; hold có TTL bằng min-heap, O(log n) mỗi thao tác; kiến trúc phân lớp, domain không phụ thuộc framework; CI với Checkstyle, Spotless, coverage; ADR cho mọi quyết định quan trọng.

</details>

## Đọc thêm

- opensource.guide (GitHub) — "How to Contribute to Open Source"
- *The Manager's Path* (Camille Fournier), chương về mentoring
- firstcontributions.github.io (luyện quy trình PR)
