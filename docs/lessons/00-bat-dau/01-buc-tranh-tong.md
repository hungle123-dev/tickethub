# Bài 0.1 — Bức tranh tổng: phần mềm được làm ra thế nào

> Mức: 🟢 · Đọc trong: 20 phút · Học trước: ngay bây giờ

## Vì sao cần bài này?

Trước khi học từng mảnh, cần thấy **cả bức tranh**: một phần mềm đi từ ý tưởng tới tay người dùng qua những bước nào, và mỗi kiến thức trong roadmap nằm ở bước nào. Nếu không, các bài học sẽ giống những mảnh ghép rời rạc.

## 1. Developer và Software Engineer khác nhau thế nào?

Ví dụ đời thường: **thợ xây** và **kỹ sư xây dựng**.

- Thợ xây giỏi xây được bức tường đẹp.
- Kỹ sư xây dựng phải nghĩ: móng chịu được mấy tầng? Động đất thì sao? 10 năm sau sửa ống nước có phải đục tường không? Có bản vẽ để người khác đọc hiểu không?

Tương tự:

| Developer | Software Engineer |
|---|---|
| "Làm sao cho tính năng chạy?" | "Làm sao cho hệ thống chạy **đúng, bền, sửa được, mở rộng được** trong nhiều năm, với nhiều người cùng làm?" |
| Sản phẩm là code | Sản phẩm là code **cộng** yêu cầu, thiết kế, test, quy trình, tài liệu, vận hành |

Một câu dễ nhớ (từ sách *Software Engineering at Google*): **Software engineering là lập trình được tích lũy theo thời gian.** Code viết hôm nay phải còn sửa được sau 5 năm, bởi người khác.

## 2. Vòng đời phát triển phần mềm (SDLC)

Mọi phần mềm, dù làm theo cách nào, đều đi qua các hoạt động này:

```
Yêu cầu → Thiết kế → Lập trình → Kiểm thử → Triển khai → Vận hành & bảo trì
   ↑                                                              │
   └──────────────── phản hồi từ người dùng ──────────────────────┘
```

| Hoạt động | Câu hỏi chính | Giai đoạn roadmap |
|---|---|---|
| Yêu cầu | Làm **cái gì**? Cho ai? Để làm gì? | GĐ2 |
| Thiết kế | Làm **thế nào** cho đúng và bền? | GĐ3 |
| Lập trình | Viết code đúng thiết kế, dễ đọc | GĐ0, GĐ1, GĐ4 |
| Kiểm thử | Làm sao **biết chắc** nó đúng? | GĐ5 |
| Triển khai | Đưa lên máy chủ thế nào cho an toàn? | GĐ6 |
| Vận hành | Đang chạy có ổn không? Hỏng thì sao? | GĐ7 |
| Xuyên suốt | Bảo mật, khả năng mở rộng, làm việc nhóm | GĐ8, GĐ9, GĐ10 |

Chi tiết các cách tổ chức vòng đời này (Waterfall, Agile...) ở bài [G2.01](../gd2-quy-trinh/01-sdlc.md).

## 3. Một phần mềm "thật" gồm những gì?

Lấy TicketHub khi đã hoàn chỉnh (mốc M9) làm ví dụ:

```
 Người dùng (trình duyệt / app)
        │  HTTPS
        ▼
 ┌──────────────┐      ┌──────────────┐
 │ Load balancer│ ───► │ TicketHub API│ ──► PostgreSQL (lưu sự kiện, vé)
 └──────────────┘      │ (Spring Boot)│ ──► Redis (giữ ghế tạm thời)
                       └──────┬───────┘ ──► Hàng đợi tin nhắn ──► Gửi email
                              │
                     Log, metrics, tracing ──► Grafana (theo dõi)
```

Hiện tại (mốc M0) bạn mới xây **phần lõi nghiệp vụ** dưới dạng ứng dụng dòng lệnh (CLI). Lý do: phần lõi (ghế, giữ ghế, đặt vé) là phần **quan trọng nhất và khó nhất**. Database, web, cloud chỉ là "vỏ" bọc bên ngoài, sẽ thêm dần ở các mốc sau.

## 4. TicketHub đang ở đâu?

| Mốc | Nội dung | Trạng thái |
|---|---|---|
| **M0** | CLI chạy trong bộ nhớ, repo chuẩn, DSA | 🟨 Đang làm (Sprint 2/4) |
| M1 | Phân tích yêu cầu, PRD | ⬜ |
| M2 | Thiết kế kiến trúc (C4, ADR) | ⬜ |
| M3 | REST API, PostgreSQL, Redis | ⬜ |
| M4 | Test đầy đủ | ⬜ |
| M5 | Docker, CI/CD, deploy | ⬜ |
| M6 | Hàng đợi, giám sát | ⬜ |
| M7 | Bảo mật | ⬜ |
| M8 | Scale cho flash sale | ⬜ |
| M9 | Chaos, postmortem, portfolio | ⬜ |

## 5. Những gì đã có trong repo (giải thích bằng lời thường)

Tưởng tượng TicketHub là một **quán bán vé**:

| Trong repo | Ngoài đời | Bài học liên quan |
|---|---|---|
| Git repository trên GitHub | Kho lưu trữ mọi phiên bản hồ sơ của quán | [G1.01](../gd1-cong-cu/01-git-co-ban.md) |
| `pom.xml`, `mvnw` (Maven) | Bộ máy tự động "đóng gói" sản phẩm | [G1.04](../gd1-cong-cu/04-maven.md) |
| CI (GitHub Actions) | Nhân viên kiểm tra tự động mọi thay đổi | [G1.05](../gd1-cong-cu/05-ci.md) |
| Bảo vệ nhánh `main`, Pull Request | Mọi thay đổi phải nộp đơn và qua kiểm tra | [G1.02](../gd1-cong-cu/02-git-nang-cao.md) |
| ADR-0001, hook commit | Quy định nội bộ về cách ghi sổ | [G1.03](../gd1-cong-cu/03-branching-commit.md) |
| Project board | Bảng công việc dán tường | [G2.02](../gd2-quy-trinh/02-scrum-kanban.md) |
| `glossary.md` | Từ điển chung của quán | [G3.09](../gd3-thiet-ke/09-ddd.md) |
| `SeatCode`, `Money`, `Seat` | Những "đồ vật" đầu tiên: mã ghế, tiền, cái ghế | [G0.03](../gd0-nen-tang/03-value-object-entity.md) |
| 75 test | Danh sách kiểm tra tự động: ghế đã bán không được bán lại... | [G5.01](../gd5-kiem-thu/01-unit-test.md) |

Nghĩa là: **chưa có tính năng bán vé nào chạy được.** Mới có mặt bằng, quy trình và vài món đồ cơ bản. Tính năng thật bắt đầu từ story SEAT-01.

## Tóm tắt

- SWE khác developer ở chỗ nghĩ cho **thời gian, quy mô, con người**, không chỉ "chạy được".
- Mọi phần mềm đi qua: yêu cầu → thiết kế → lập trình → kiểm thử → triển khai → vận hành.
- TicketHub đang ở mốc M0: xây phần lõi nghiệp vụ trước, "vỏ" (web, DB, cloud) thêm sau.

## Bài tập

1. Theo bạn, vì sao TicketHub làm CLI trước, chưa làm web ngay?
2. Một tính năng "gửi email xác nhận khi đặt vé" sẽ chạm tới những hoạt động nào trong SDLC?
3. Nhìn sơ đồ phần 3: nếu Redis bị tắt, phần nào của hệ thống bị ảnh hưởng?

<details>
<summary>Xem đáp án</summary>

1. Để tập trung vào phần lõi nghiệp vụ (luật giữ ghế, đặt vé, chống bán trùng) mà không bị phân tâm bởi web, database, deploy. Phần lõi viết đúng thì gắn vỏ nào vào cũng được (xem [G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)).
2. Tất cả: yêu cầu (email gồm gì, gửi khi nào), thiết kế (gửi đồng bộ hay qua hàng đợi), lập trình, kiểm thử (email có gửi đúng không), triển khai (cấu hình máy chủ mail), vận hành (email gửi lỗi thì sao).
3. Việc giữ ghế tạm thời. Đây là lý do cần thiết kế cho trường hợp hỏng hóc (xem [G9.04](../gd9-system-design/04-rate-limiting-resilience.md)).

</details>
