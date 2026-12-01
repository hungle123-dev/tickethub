# G1.10 — Code review

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: PR đầu tiên tự làm · Roadmap: GĐ1 "Code review: cho và nhận"

## Vì sao cần?

Code review là một trong những cách **rẻ nhất** để bắt lỗi trước khi lên production, và là cách **nhanh nhất** để học từ người khác. Ở các công ty lớn, mọi dòng code vào `main` đều phải có ít nhất một người khác duyệt.

Mục tiêu của review **không phải** tìm ra người có lỗi, mà là:
1. Bắt lỗi và rủi ro sớm.
2. Giữ code base nhất quán, dễ bảo trì.
3. **Chia sẻ kiến thức**: ít nhất hai người hiểu mỗi phần code.

## 1. Chuẩn bị PR để dễ review (vai người viết)

- **Nhỏ**: dưới ~400 dòng thay đổi. PR 2.000 dòng nhận về "LGTM" vì không ai đọc nổi.
- **Một mục đích**: một story; refactor tách riêng.
- **Mô tả rõ** (dùng PR template của TicketHub): làm gì, **vì sao**, cách kiểm tra, ảnh chụp/ví dụ output, link issue `Closes #15`.
- **Tự review trước**: đọc lại diff trên GitHub như người lạ đọc. Bạn sẽ tự bắt được 30% vấn đề.
- CI **xanh** trước khi nhờ người review.
- Với story DSA: ghi **CTDL đã chọn, Big-O, phương án đã cân nhắc** (yêu cầu của backlog M0).

## 2. Review cái gì? (vai người review)

Theo thứ tự quan trọng giảm dần:

| Mức | Câu hỏi |
|---|---|
| 1. **Đúng** | Có giải quyết đúng yêu cầu? Đủ acceptance criteria? Trường hợp biên (rỗng, null, trùng, hết hạn)? |
| 2. **Thiết kế** | Đặt đúng tầng không (domain không import CLI)? Có cách đơn giản hơn? |
| 3. **An toàn** | Race condition? Dữ liệu người dùng được validate? Có lộ bí mật? |
| 4. **Test** | Có test cho hành vi mới? Test có kiểm tra điều đáng kiểm tra, hay chỉ chạy qua cho có coverage? |
| 5. **Dễ đọc** | Tên, độ dài hàm, comment ([G1.08](08-clean-code.md)) |
| 6. Phong cách | Format → **để máy lo** (Spotless, Checkstyle) |

👉 Đừng dành thời gian tranh luận dấu cách khi chưa kiểm tra logic đúng chưa.

## 3. Viết comment review tốt

| ❌ | ✅ |
|---|---|
| "Sai rồi." | "Nếu `requested` rỗng thì `holdAll` tạo một hold không có ghế. Mình nghĩ nên ném `InvalidInputException`, bạn thấy sao?" |
| "Sao không dùng HashSet?" | "`list.contains` trong vòng lặp là O(n·m). Đổi sang `HashSet` sẽ là O(n). Không gấp nếu n luôn nhỏ." |
| "Code này tệ." | (Nói về **code**, không nói về **người**.) |

Kỹ thuật:
- **Hỏi thay vì ra lệnh** khi không chắc: "Có lý do gì để...?"
- **Gắn nhãn mức độ**: `blocker:` (phải sửa), `suggestion:`, `nit:` (vặt vãnh, tùy bạn), `question:`.
- **Khen** chỗ làm tốt: "Ma trận test này rất rõ 👍".
- Đưa **ví dụ cụ thể** hoặc đề xuất code.

## 4. Nhận review

- Review nhắm vào **code**, không nhắm vào **bạn**.
- Mỗi comment: sửa, hoặc trả lời **vì sao không sửa**. Đừng để im lặng.
- Không đồng ý → thảo luận bằng lý lẽ, dữ liệu; quá 2–3 lượt qua lại thì gọi điện/nói trực tiếp.
- Ruleset TicketHub bật **"conversation resolution"**: mọi thread phải resolve mới merge được.

## 5. Tự review khi làm một mình

TicketHub hiện do một người làm, ruleset đặt 0 approval. Vẫn review được:
1. Mở PR, **đợi một lúc** (nghỉ 15 phút) rồi đọc lại diff với mắt người lạ.
2. Đi qua checklist trong PR template.
3. Dùng AI để review **sau khi** bạn tự review, và **tự kiểm chứng** từng nhận xét ([G10.04](../gd10-ky-nang-mem/04-ai-coding-tools.md)).

## 6. Checklist nhanh cho TicketHub

- [ ] Đủ acceptance criteria của story
- [ ] Test cho cả trường hợp đúng và sai, có test biên
- [ ] `domain` không import gì từ `cli`/`infrastructure`
- [ ] Không gọi `Instant.now()`/`new Random()` trực tiếp trong domain (inject)
- [ ] Lỗi nghiệp vụ dùng exception cụ thể kế thừa `DomainException`
- [ ] Big-O ghi trong Javadoc (story DSA)
- [ ] Tiêu đề PR đúng Conventional Commits, mô tả có `Closes #...`
- [ ] Glossary/ADR được cập nhật nếu có khái niệm/quyết định mới

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| PR khổng lồ | Chia nhỏ theo story / bước |
| Review chỉ soi format | Để máy lo; tập trung đúng, thiết kế, an toàn |
| Approve vì nể hoặc vì vội | Review là trách nhiệm chung với code |
| Comment gay gắt, cá nhân | Nói về code, hỏi thay vì ra lệnh |
| Để PR chờ review nhiều ngày | Review trong vòng 1 ngày làm việc |

## Tóm tắt

- Review để bắt lỗi sớm, giữ nhất quán, chia sẻ kiến thức.
- Người viết: PR nhỏ, một mục đích, mô tả rõ, tự review, CI xanh.
- Người review: đúng → thiết kế → an toàn → test → dễ đọc; để máy lo format.
- Comment cụ thể, tôn trọng, gắn nhãn mức độ.

## Bài tập

1. Mở PR #34 (`test(domain): cover full seat transition matrix`) trên GitHub. Viết 3 comment review: 1 khen, 1 câu hỏi, 1 `nit`.
2. Viết lại cho tốt: "Đoạn này chậm, sửa đi."
3. Một PR thay đổi 1.800 dòng gồm tính năng mới + đổi tên package + nâng thư viện. Bạn đề nghị người viết làm gì?

<details>
<summary>Xem đáp án</summary>

1. Ví dụ: "👍 Ma trận `Case` làm bảng chuyển trạng thái đọc được như tài liệu." / "question: `onlyFourTransitionsAreAllowed` có trùng ý với ma trận không, hay để chống ai đó thêm nhầm ô hợp lệ?" / "nit: có thể đặt `MATRIX` gần đầu class cho dễ thấy."
2. "suggestion: `findAvailable` gọi `seats.contains` trong vòng lặp nên là O(n²). Với sân 50.000 ghế có thể chậm. Dùng `HashSet` sẽ là O(n). Bạn thấy sao?"
3. Tách thành 3 PR: (1) nâng thư viện (`build(deps)`), (2) đổi tên package (`refactor`), (3) tính năng mới (`feat`). Mỗi PR nhỏ, một mục đích, review nhanh và an toàn.

</details>

## Đọc thêm

- google.github.io/eng-practices/review: hướng dẫn code review của Google
- conventionalcomments.org: gắn nhãn comment
- *Software Engineering at Google*, chương 9
