# G10.01 — Viết tài liệu kỹ thuật

> Mức: 🟢 · Đọc trong: 30 phút · Học trước: ngay bây giờ · Roadmap: GĐ10 "Viết tài liệu kỹ thuật (README, ADR, design doc, RFC)"

## Vì sao cần?

Code cho máy biết **làm gì**. Tài liệu cho con người biết **vì sao**, **dùng thế nào**, **đã cân nhắc những gì**. Sáu tháng sau, người đọc tài liệu của bạn nhiều nhất chính là **bạn**. Ở các công ty lớn, kỹ sư senior dành rất nhiều thời gian **viết**: design doc, RFC, postmortem, review. Viết rõ là nghĩ rõ.

## 1. Bốn loại tài liệu (Diátaxis)

| Loại | Mục đích | Người đọc đang... | Ví dụ TicketHub |
|---|---|---|---|
| **Tutorial** | Dạy qua thực hành | Học | "Chạy TicketHub lần đầu và đặt vé đầu tiên" |
| **How-to guide** | Giải quyết một việc cụ thể | Làm việc | "Thêm một migration", "Rollback một bản deploy" |
| **Reference** | Tra cứu chính xác | Làm việc | Danh sách lệnh CLI, OpenAPI, biến môi trường |
| **Explanation** | Hiểu vì sao | Học | ADR, glossary, `docs/architecture/` |

Trộn lẫn các loại (một README vừa dạy, vừa tra cứu, vừa giải thích lịch sử) là lý do tài liệu khó đọc. Bộ bài học này (`docs/lessons/`) là kiểu **explanation + tutorial**.

## 2. Các tài liệu TicketHub đang có và sẽ có

| Tài liệu | Có gì | Story |
|---|---|---|
| `README.md` | Dự án là gì, cách chạy trong 5 phút, lệnh chính, link sâu hơn | DOC-01 |
| `CONTRIBUTING.md` | Quy trình nhánh, commit, PR, DoD, cách chạy kiểm tra | DOC-02 |
| `docs/adr/` | Quyết định kiến trúc: ADR-0001 branching, ADR-0002 tách lớp (DOM-05), ADR-0003 khóa (CONC-02) | Nhiều story |
| `docs/glossary.md` | Ngôn ngữ chung (ubiquitous language) | DOM-01 |
| `docs/architecture/` | Sơ đồ C4, class diagram | — |
| `CHANGELOG.md` | Thay đổi theo phiên bản | DOC-04 |
| Runbook, postmortem, SLO | Vận hành | M6–M9 |

## 3. README tốt

````markdown
# TicketHub
Hệ thống bán vé sự kiện: giữ ghế có thời hạn, đặt vé, chống bán trùng khi nhiều người mua cùng lúc.

## Chạy nhanh
```bash
./mvnw verify
java -jar target/tickethub-0.1.0.jar event create --name "Rock Night" --date 2027-03-01 --rows 10 --cols 20
```

## Lệnh
| Lệnh | Mô tả |
...

## Kiến trúc
Một đoạn + link tới docs/architecture/ và docs/adr/.

## Đóng góp
Xem CONTRIBUTING.md.
````

Kiểm tra: một người **chưa từng thấy dự án** có chạy được trong 5 phút không? Nhờ bạn bè thử, hoặc tự thử trên máy sạch.

## 4. Design doc / RFC

Trước một thay đổi **lớn** (M3 chuyển sang PostgreSQL, M6 thêm queue), viết design doc 1–3 trang **trước khi code** và nhờ người khác review:

```markdown
# Design: Hết hạn hold trên PostgreSQL (M3)

## Bối cảnh và vấn đề
## Mục tiêu / Không phải mục tiêu
## Thiết kế đề xuất          (sơ đồ, schema, luồng)
## Các phương án đã cân nhắc  (ít nhất 2, ưu/nhược)
## Rủi ro, câu hỏi còn mở
## Kế hoạch triển khai và kiểm thử
```

Phần **"Không phải mục tiêu"** và **"Phương án đã cân nhắc"** là phần giá trị nhất; chúng ngăn tranh cãi lặp lại và cho thấy bạn đã suy nghĩ. ADR là bản ghi ngắn của **quyết định** cuối cùng ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)).

## 5. Viết rõ

- **Người đọc là ai, cần gì?** Viết cho họ, không cho bạn.
- **Điều quan trọng nhất ở đầu** (kiểu kim tự tháp ngược): kết luận trước, chi tiết sau.
- Câu ngắn. Một đoạn một ý. Dùng danh sách và bảng cho thứ song song.
- **Cụ thể**: "p99 giảm từ 800ms xuống 120ms" thay vì "nhanh hơn nhiều".
- Dùng **đúng thuật ngữ trong glossary**, nhất quán (đừng lúc "hold", lúc "reservation", lúc "giữ chỗ" cho cùng một thứ).
- Ví dụ chạy được (lệnh copy-paste được).
- Ghi **ngày** và **trạng thái** (Draft / Accepted / Superseded) cho tài liệu quyết định.

## 6. Giữ tài liệu sống

- Tài liệu **cạnh code** (trong repo), sửa **cùng PR** với code → DoD có dòng "cập nhật tài liệu" ([G5.06](../gd5-kiem-thu/06-test-plan.md)).
- Tài liệu sinh từ code khi được: OpenAPI từ controller, `--help` của picocli, Javadoc.
- Xóa tài liệu sai. Tài liệu sai còn tệ hơn không có tài liệu.

## 7. Comment và Javadoc trong code

- Comment giải thích **vì sao**, không lặp lại **cái gì** ([G1.08](../gd1-cong-cu/08-clean-code.md)).
- Javadoc cho API công khai: hợp đồng, ngoại lệ, độ phức tạp (Big-O cho story DSA).

```java
/**
 * Giữ tất cả các ghế, hoặc không giữ ghế nào (all-or-nothing).
 *
 * <p>Độ phức tạp: O(k log h) với k = số ghế, h = số hold đang hoạt động (chèn vào min-heap).
 *
 * @throws SeatNotAvailableException nếu bất kỳ ghế nào không ở trạng thái AVAILABLE
 */
```

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| README chỉ có tên dự án | Cách chạy trong 5 phút + lệnh chính |
| Tài liệu ở wiki xa code, lỗi thời | Trong repo, sửa cùng PR |
| Design doc viết sau khi code xong | Viết trước, để nhận phản hồi sớm |
| Bức tường chữ | Tiêu đề, danh sách, bảng, sơ đồ |
| Thuật ngữ không nhất quán | Glossary |

## Tóm tắt

- Bốn loại: tutorial, how-to, reference, explanation — đừng trộn.
- README: chạy được trong 5 phút. CONTRIBUTING: cách làm việc. ADR: quyết định. Design doc: trước thay đổi lớn.
- Viết cho người đọc; điều quan trọng trước; cụ thể; thuật ngữ nhất quán.
- Tài liệu sống cạnh code, sửa cùng PR.

## Bài tập

1. Đọc README hiện tại của TicketHub. Viết 3 điểm cần cải thiện theo bài này (chuẩn bị cho DOC-01).
2. Viết ADR-0002 cho DOM-05 (tách `domain` / `application` / `cli`), dùng `docs/adr/0000-template.md`.
3. Viết lại cho rõ: "Hệ thống sử dụng cơ chế để xử lý việc các hold quá hạn một cách hiệu quả."

<details>
<summary>Xem đáp án</summary>

1. Tùy hiện trạng; thường thiếu: ví dụ lệnh copy-paste được, yêu cầu môi trường (JDK 25), link tới ADR/glossary, badge CI, phần "đóng góp".
2. Gợi ý nội dung: **Bối cảnh** — logic nghiệp vụ đang trộn với đọc lệnh/in kết quả, khó test và sẽ phải viết lại khi thêm REST (M3). **Quyết định** — 3 package, phụ thuộc chỉ hướng vào trong (`cli → application → domain`); DI bằng tay trong `TicketHubApp.main`. **Hệ quả** — test use case không cần CLI; thêm REST chỉ thêm adapter; tốn thêm vài lớp/interface. **Phương án khác** — một package (đơn giản nhưng khó test), hexagonal đầy đủ với port cho mọi thứ (quá sớm ở M0).
3. "Một min-heap sắp xếp các hold theo thời điểm hết hạn. Mỗi lần chạy, `expireHolds(now)` lấy ra các hold đã hết hạn ở đầu heap trong O(log h) mỗi hold, không cần quét toàn bộ."

</details>

## Đọc thêm

- diataxis.fr
- Google Technical Writing courses (developers.google.com/tech-writing) — miễn phí
- *Docs for Developers* (Bhatti et al.)
