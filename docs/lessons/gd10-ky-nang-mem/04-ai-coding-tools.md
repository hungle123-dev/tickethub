# G10.04 — Dùng AI coding tool có kiểm soát

> Mức: 🟢 · Đọc trong: 25 phút · Học trước: ngay bây giờ · Roadmap: GĐ10 "Sử dụng AI coding tools hiệu quả và có trách nhiệm"

## Vì sao cần?

AI coding tool (Claude Code, Copilot, Cursor...) viết code nhanh hơn bạn. Đó vừa là cơ hội, vừa là **cái bẫy lớn nhất cho người đang học**: nếu AI viết hết, bạn có một repo đẹp nhưng **không có kỹ năng**. Phỏng vấn hỏi "vì sao chỗ này dùng min-heap?", "điều gì xảy ra nếu hai luồng giữ cùng ghế?" — bạn không trả lời được, và repo trở thành bằng chứng chống lại bạn.

Mục tiêu bài này: dùng AI để **học nhanh hơn và làm tốt hơn**, không phải để **khỏi phải học**.

## 1. Nguyên tắc cốt lõi

> **Bạn chịu trách nhiệm cho mọi dòng code bạn commit, bất kể ai (hay cái gì) viết ra nó.**

Nếu không giải thích được một dòng, đừng commit nó.

## 2. Hai chế độ: học và làm

| | **Chế độ học** (story DSA, khái niệm mới) | **Chế độ làm** (việc đã thành thạo) |
|---|---|---|
| Ai viết code? | **Bạn** | AI có thể viết nháp |
| AI dùng để | Giải thích khái niệm, gợi ý hướng, review code bạn viết, đặt câu hỏi cho bạn | Sinh boilerplate, test case thêm, refactor cơ học, tra cứu API |
| Ví dụ TicketHub | SEAT-03 min-heap, CONC-01..03, SEAT-05 sliding window | Config Maven, DTO, YAML CI, template tài liệu |

Với TicketHub ở giai đoạn này: phần lớn là **chế độ học**. Đó là lý do bộ bài học này dạy khái niệm và đưa bài tập, thay vì viết sẵn code story.

## 3. Cách hỏi AI để học (không để chép)

✅ Hỏi tốt:
- "Giải thích vì sao min-heap phù hợp cho hold có thời hạn hơn là sắp xếp lại danh sách. Đừng viết code."
- "Đây là code SEAT-03 của tôi. Review: có race condition không? Có trường hợp biên nào tôi bỏ sót? Chỉ ra vấn đề, đừng sửa giúp."
- "Đặt cho tôi 5 câu hỏi kiểm tra xem tôi đã hiểu optimistic locking chưa."
- "Tôi nghĩ bug nằm ở `compareTo`. Lập luận của tôi đúng không?"

❌ Hỏi kiểu bỏ qua việc học:
- "Viết SEAT-03 cho tôi."
- Dán lỗi và chép đáp án mà không hiểu vì sao.

**Quy tắc 20 phút**: tự vật lộn với vấn đề ít nhất 20 phút (đọc lỗi, debug, đọc tài liệu — [G1.07](../gd1-cong-cu/07-ide-debugger.md)) trước khi hỏi. Sự vật lộn đó chính là lúc bạn học.

## 4. Kiểm chứng mọi thứ AI nói

AI có thể **tự tin mà sai**:
- Bịa API, method, tham số cấu hình không tồn tại.
- Phiên bản cũ (cú pháp Spring Boot 2 cho dự án Boot 3; Java 8 cho dự án Java 25).
- Code "chạy được" nhưng có race condition, lỗ hổng bảo mật (SQL nối chuỗi), xử lý lỗi sai.
- Test **luôn xanh** (assert yếu, mock mọi thứ) — tạo cảm giác an toàn giả.

Cách kiểm chứng:
- **Chạy** `./mvnw verify` — compiler, Checkstyle, test là người kiểm tra đầu tiên.
- Đọc **tài liệu chính thức** cho API lạ.
- **Viết test trước** (TDD — [G5.02](../gd5-kiem-thu/02-tdd.md)) rồi mới để AI (hoặc bạn) viết code cho xanh; test do bạn viết là đặc tả do bạn kiểm soát.
- Với đồng thời và bảo mật: **nghi ngờ gấp đôi**; viết test nhiều luồng.
- Review code AI như review PR của người lạ ([G1.10](../gd1-cong-cu/10-code-review.md)).

## 5. Bối cảnh tốt → kết quả tốt

AI làm tốt hơn nhiều khi biết bối cảnh dự án:
- File hướng dẫn dự án (ví dụ `CLAUDE.md`): quy ước code, lệnh build, kiến trúc lớp, "domain không import CLI", "inject `Clock`, không gọi `Instant.now()`".
- Chỉ đúng file, đúng story, đúng acceptance criteria.
- Yêu cầu nhỏ, cụ thể, từng bước — giống PR nhỏ.

## 6. Trách nhiệm và an toàn

- **Không dán secret** (API key, mật khẩu, dữ liệu khách hàng) vào công cụ AI ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).
- Tuân thủ chính sách công ty: được dùng công cụ nào, với code nào.
- Bản quyền/giấy phép: cẩn thận với đoạn code dài trông như chép từ dự án khác.
- Ghi chú trong PR khi phần đáng kể do AI tạo (nếu nhóm/dự án yêu cầu) — minh bạch giúp reviewer biết nên soi kỹ chỗ nào.
- Commit dưới tên bạn = bạn bảo chứng cho nó.

## 7. Tự kiểm tra: tôi có đang học không?

Sau mỗi story, tự hỏi (hoặc nhờ AI hỏi bạn):
- Tôi có viết lại được phần lõi mà **không cần trợ giúp** không?
- Tôi giải thích được **vì sao** chọn CTDL/thiết kế này, và **phương án khác** là gì không?
- Nếu yêu cầu đổi một chút (TTL theo từng sự kiện), tôi biết sửa ở đâu không?

Nếu câu trả lời là "không": quay lại chế độ học cho phần đó.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| AI viết hết story DSA | Bạn viết; AI giải thích và review |
| Commit code không giải thích được | Không hiểu thì không commit |
| Tin API AI gợi ý mà không kiểm tra | Tài liệu chính thức + chạy thử |
| Để AI viết cả test lẫn code | Bạn viết test (đặc tả), kiểm tra test có đỏ khi code sai |
| Dán secret/dữ liệu thật vào prompt | Không bao giờ |
| Hỏi ngay khi gặp lỗi | Tự vật lộn 20 phút trước |

## Tóm tắt

- Bạn chịu trách nhiệm cho mọi dòng commit.
- Chế độ học: bạn viết, AI giải thích/review/đặt câu hỏi. Chế độ làm: AI viết nháp việc đã thành thạo.
- Kiểm chứng: build, test, tài liệu chính thức; nghi ngờ gấp đôi với đồng thời và bảo mật.
- Không đưa secret vào AI; minh bạch khi cần.
- Thước đo: tự viết lại và giải thích được.

## Bài tập

1. Viết một file hướng dẫn ngắn (10–15 dòng) cho AI về TicketHub: lệnh build, quy ước lớp, quy tắc "đừng viết code story DSA cho tôi, chỉ review".
2. Nhờ AI review code `Seat.java` hiện tại. Liệt kê nhận xét của nó, và đánh dấu nhận xét nào **sai** hoặc không phù hợp với dự án. Vì sao?
3. Sau khi xong SEAT-03, đóng mọi công cụ và viết lại `expireHolds(now)` trên giấy trong 15 phút.

<details>
<summary>Xem đáp án</summary>

1. Gợi ý: Java 25, `./mvnw verify` phải xanh; package `domain` không import `cli`/I/O; inject `Clock`/`Instant now`, không gọi `Instant.now()` trong domain; exception trong `domain.error`; Conventional Commits; PR nhỏ; với story SEAT/CONC: "Tôi đang học — chỉ giải thích, đặt câu hỏi và review, không viết lời giải".
2. Tự làm. Các nhận xét hay sai/không hợp: đề nghị dùng Lombok (dự án dùng record/Java thuần), đề nghị bỏ `transition(expected, target)` vì "thừa" (nó tập trung quy tắc chuyển trạng thái), đề nghị `Instant.now()` trực tiếp (vi phạm quy ước inject thời gian).
3. Tự làm. Nếu không viết được: đọc lại [G0.09](../gd0-nen-tang/09-heap.md) và làm lại phần lõi không có trợ giúp.

</details>

## Đọc thêm

- Tài liệu chính thức của công cụ bạn dùng (phần best practices, file hướng dẫn dự án)
- Addy Osmani: "The 70% problem: Hard truths about AI-assisted coding"
- [0.0 Cách học](../00-bat-dau/00-cach-hoc.md) của bộ bài này
