# G3.10 — ADR, design doc, RFC

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (Sprint 2) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1,5 giờ · Áp dụng: viết ADR-0002 cho DOM-05, 1 buổi |
| **Cần biết trước** | [G3.07 Kiến trúc phân tầng](07-kien-truc-phan-tang.md) (nội dung của ADR-0002) · [G1.03 Branching, commit](../gd1-cong-cu/03-branching-commit.md) (bối cảnh của ADR-0001) |
| **Dùng cho** | **DOM-05** ADR-0002 (chính) · CONC-02 ADR-0003 · checklist nghiệm thu M0 ("ít nhất 3 ADR") · M2 (3–5 ADR) · M8 design doc "Scaling TicketHub cho flash sale" |
| **Roadmap** | GĐ3 — ADR, design doc / RFC; GĐ10 — viết tài liệu kỹ thuật, ra quyết định theo trade-off |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** ADR giải quyết vấn đề gì mà comment trong code, wiki hay tin nhắn chat không giải quyết được.
2. **Quyết định** một lựa chọn có cần ADR hay không, bằng bốn câu hỏi cụ thể.
3. **Mổ xẻ** ADR-0001 của repo: chỉ ra phần nào làm tốt, vì sao, và chỗ nào có thể làm tốt hơn.
4. **Viết** ADR-0002 (tách lớp cho DOM-05) theo sáu bước, gồm cả ma trận tiêu chí và **kiểm tra độ nhạy** của nó.
5. **Phân biệt** ADR, design doc, RFC và mô tả PR; **lập dàn ý** design doc "Scaling TicketHub cho flash sale" kèm ước lượng nhanh.
6. **Đánh giá** trade-off một cách trung thực: phân biệt quyết định dễ đảo ngược và khó đảo ngược, biết khi nào cần số liệu thật thay vì tranh luận.

## Bản đồ bài học

```
 1. Bài toán: "sao lại làm thế này?" ──► 2. ADR là gì ──► 3. Khi nào cần ADR
                                                                  │
 6. Design doc ◄── 5. Viết ADR-0002 từng bước ◄── 4. Mổ xẻ ADR-0001
       │
       ▼
 7. RFC ──► 8. Đánh giá trade-off ──► 9. Luyện tập ──► 10. Áp dụng
                                                          │
                     13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm
```

---

## 1. Bài toán: "Sao lại làm thế này?"

### 1.1. Tình huống

Tháng 6/2027, M3. Bạn (hoặc một người mới vào dự án) mở repo TicketHub và thấy:

- `main` chỉ cho squash merge. "Merge commit giữ được lịch sử chi tiết hơn, sao lại cấm?"
- Có hook `commit-msg` viết bằng shell. "Sao không dùng commitlint + husky như mọi dự án khác?"
- Năm package `domain`, `application`, `application.port`, `infrastructure`, `cli`, cùng một interface `EventRepository` mà chỉ có **một** cài đặt. "Sao không gộp lại cho gọn?"

Có ba khả năng:

1. **Không ai nhớ lý do.** Team sợ đụng vào, giữ nguyên mọi thứ, kể cả những thứ đã hết lý do tồn tại.
2. **Có người đổi.** Họ gộp package, dùng husky... rồi gặp lại đúng vấn đề mà quyết định cũ đã tránh (husky cần Node.js trong một dự án Java/Maven; domain bị trói vào CLI).
3. **Có người mở ra một tài liệu ngắn** trả lời đúng câu hỏi của họ trong 3 phút, kèm điều kiện "khi nào nên xem lại". Họ đổi hoặc giữ, nhưng có cơ sở.

Khả năng 3 là lý do ADR tồn tại. Với câu hỏi thứ hai, ADR-0001 đã trả lời sẵn: "Không dùng commitlint + husky như backlog gợi ý ban đầu: cả hai cần Node.js, trong khi project là Java/Maven."

### 1.2. Các cách "ngây thơ" để lưu lý do, và vì sao chúng hỏng

| Cách | Vì sao không đủ |
|---|---|
| Không ghi gì, "code là tài liệu" | Code cho biết **cái gì**, không cho biết **vì sao**, càng không cho biết **đã loại phương án nào** |
| Comment trong code | Một quyết định kiến trúc trải trên hàng chục file; comment ở file nào? Comment cũng không có ngày, không có trạng thái |
| Wiki, Notion, tin nhắn chat | Nằm ngoài repo, không đi cùng phiên bản code, không qua review, trôi mất hoặc lỗi thời mà không ai biết |
| Một file "kiến trúc" lớn, sửa đè mỗi khi đổi | Thấy trạng thái **hiện tại**, nhưng mất **lịch sử**: không biết trước đây từng chọn gì, vì sao đổi |

### 1.3. Ví dụ đời thường: nhật ký hải trình

Thuyền trưởng ghi **nhật ký hải trình**: "14:00, đổi hướng 20° về phía đông để tránh vùng bão báo trên radio". Ba đặc điểm:
- Ghi **tại thời điểm** quyết định, kèm **lý do** và **thông tin lúc đó**.
- **Không sửa lùi.** Nếu 16:00 đổi hướng lại, ghi một dòng mới, không xóa dòng 14:00.
- Người đọc sau (thuyền trưởng ca sau, người điều tra tai nạn) hiểu được **chuỗi quyết định**, kể cả những quyết định nay đã không còn đúng.

ADR là nhật ký hải trình của kiến trúc phần mềm.

---

## 2. ADR là gì

### 2.1. Định nghĩa

**ADR (Architecture Decision Record)** là một file văn bản ngắn ghi lại **một** quyết định kiến trúc quan trọng: bối cảnh lúc quyết định, các lựa chọn đã cân nhắc, lựa chọn được chọn, và hệ quả.

Michael Nygard phổ biến cách làm này trong bài blog "Documenting Architecture Decisions" (2011), với năm phần: Title, Status, Context, Decision, Consequences. Các mẫu sau này (như MADR) thêm phần liệt kê lựa chọn và tiêu chí.

### 2.2. Mẫu của TicketHub

Repo đã có [`docs/adr/0000-template.md`](../../adr/0000-template.md):

```markdown
# ADR-XXXX: <Tiêu đề quyết định>

- **Trạng thái:** Đề xuất | Chấp nhận | Thay thế bởi ADR-YYYY | Bãi bỏ
- **Ngày:** YYYY-MM-DD
- **Story:** <ví dụ INF-02>

## Bối cảnh
Vấn đề cần quyết định là gì? Có những ràng buộc nào (thời gian, quy mô, kỹ năng, yêu cầu phi chức năng)?

## Các lựa chọn đã cân nhắc
1. **Lựa chọn A:** ưu điểm / nhược điểm
2. **Lựa chọn B:** ưu điểm / nhược điểm

## Quyết định
Chọn ... vì ...

## Hệ quả
- (+) Điều tốt có được
- (−) Cái giá phải trả, nợ kỹ thuật chấp nhận
- Khi nào nên xem lại quyết định này
```

Mỗi phần trả lời một câu hỏi người đọc tương lai sẽ hỏi:

| Phần | Câu hỏi người đọc | Thiếu phần này thì |
|---|---|---|
| Tiêu đề | "Quyết định về chuyện gì?" | Không tìm được ADR cần đọc |
| Trạng thái, Ngày | "Còn hiệu lực không? Quyết từ bao giờ?" | Làm theo một quyết định đã bị thay thế |
| Story | "Phát sinh từ việc gì?" | Không lần ra PR, issue, code liên quan |
| Bối cảnh | "Lúc đó có ràng buộc gì?" | Không biết lý do còn đúng hay đã hết |
| Các lựa chọn | "Có nghĩ tới X chưa?" | Tranh luận lại từ đầu mỗi lần có người đề xuất X |
| Quyết định | "Chốt cái gì, chính xác?" | Mỗi người hiểu một kiểu |
| Hệ quả | "Ta đang trả giá gì? Khi nào xem lại?" | Không biết lúc nào nên đổi; nợ kỹ thuật bị quên |

Phần **"Các lựa chọn đã cân nhắc"** và **"Khi nào nên xem lại"** là hai phần giá trị nhất, và cũng hay bị bỏ nhất.

### 2.3. Vòng đời của một ADR

```mermaid
stateDiagram-v2
    state "Đề xuất" as DeXuat
    state "Chấp nhận" as ChapNhan
    state "Thay thế bởi ADR-YYYY" as ThayThe
    state "Bãi bỏ" as BaiBo
    [*] --> DeXuat : mở PR chứa ADR
    DeXuat --> ChapNhan : review xong, merge
    ChapNhan --> ThayThe : ADR mới đè lên quyết định này
    ChapNhan --> BaiBo : vấn đề không còn tồn tại
    ThayThe --> [*]
    BaiBo --> [*]
```

Luật quan trọng nhất: **ADR đã chấp nhận thì không sửa nội dung.** Đổi ý thì viết ADR mới (ví dụ ADR-0007), trong đó ghi "Thay thế ADR-0001", và chỉ sửa **dòng trạng thái** của ADR-0001 thành "Thay thế bởi ADR-0007". Giống nhật ký hải trình: thêm dòng mới, không xóa dòng cũ. (Sửa lỗi chính tả hay link hỏng thì được; sửa **nội dung quyết định** thì không.)

Các quy ước khác:
- Đánh số tăng dần, 4 chữ số, không dùng lại số: `0001`, `0002`...
- Tên file: `NNNN-tieu-de-ngan.md`, ví dụ `0001-branching-strategy.md`.
- Nằm trong repo (`docs/adr/`), đi qua PR như code, nên được review và có lịch sử Git.

### 2.4. Một dạng siêu ngắn: Y-statement

Olaf Zimmermann đề xuất gói một quyết định trong **một câu** dạng chữ Y:

> Trong bối cảnh **‹tình huống›**, đối mặt với **‹vấn đề›**, ta chọn **‹phương án›** và không chọn **‹các phương án khác›**, để đạt **‹chất lượng mong muốn›**, chấp nhận **‹cái giá›**.

Viết được câu này là dấu hiệu bạn đã nghĩ rõ. Nhiều người viết Y-statement trước, rồi mới mở rộng thành ADR đầy đủ.

---

## 3. Khi nào cần ADR?

### 3.1. Bốn câu hỏi

Viết ADR khi câu trả lời là "có" cho **ít nhất một** câu dưới đây:

1. **Khó đảo ngược?** Đổi lại sẽ tốn nhiều ngày, phải di chuyển dữ liệu, hay làm vỡ hợp đồng với người khác.
2. **Ảnh hưởng nhiều người hoặc nhiều nơi?** Quy ước mọi người phải theo, hay một mẫu lặp lại khắp codebase.
3. **Có nhiều lựa chọn hợp lý và bạn đã thật sự cân nhắc?** Nếu chỉ có một cách hợp lý thì không có gì để ghi.
4. **Sẽ gây ngạc nhiên?** Người mới nhìn vào sẽ hỏi "sao không làm theo cách thông thường?" (như "sao không dùng husky?").

### 3.2. Áp dụng cho các quyết định của TicketHub

| Quyết định | 1 | 2 | 3 | 4 | Cần ADR? | Ghi ở đâu |
|---|---|---|---|---|---|---|
| Trunk-based + squash merge | | ✅ | ✅ | ✅ | **Có** | ADR-0001 (đã có) |
| Tách domain/application/infrastructure/cli | ✅ | ✅ | ✅ | ✅ | **Có** | ADR-0002 (DOM-05) |
| Khóa thô hay khóa mịn cho giữ ghế | ✅ | | ✅ | | **Có** (backlog yêu cầu, kèm số đo) | ADR-0003 (CONC-02) |
| Heap + xóa lười cho hold hết hạn | | | ✅ | | Không cần ADR | Mô tả PR (DoD yêu cầu ghi CTDL, Big-O, phương án thay thế) |
| Dùng Jackson cho JSON (DOC-03) | | | | | Không | Mô tả PR là đủ |
| `ArrayList` hay `LinkedList` | | | | | Không | Không cần ghi |
| PostgreSQL + Redis; modular monolith | ✅ | ✅ | ✅ | | **Có** | ADR ở M2–M3 |
| TTL mặc định 10 phút | | | | | Không phải quyết định kiến trúc | Backlog, glossary (đây là luật sản phẩm) |

Để ý dòng heap: đó là một **quyết định kỹ thuật** có trade-off rõ, nhưng nó nằm gọn trong một class, đổi lại dễ. Nơi đúng cho nó là mô tả PR. Không phải cái gì có trade-off cũng cần ADR; quá nhiều ADR thì không ai đọc.

### 3.3. Cửa một chiều và cửa hai chiều

Trong thư gửi cổ đông năm 2015, Jeff Bezos chia quyết định thành hai loại: **cửa một chiều** (đi qua rồi khó quay lại, Type 1) và **cửa hai chiều** (đi qua, không thích thì quay lại, Type 2). Cửa một chiều cần cân nhắc kỹ; cửa hai chiều nên quyết nhanh, vì cái giá của sự chậm trễ lớn hơn cái giá của một lựa chọn chưa tối ưu.

| Quyết định TicketHub | Loại cửa | Vì sao |
|---|---|---|
| Tách 5 package trong một Maven module | Hai chiều | Gộp hay tách package là refactor trong IDE, vài giờ |
| Chuyển sang nhiều Maven module | Gần hai chiều | Đổi cấu trúc build, nhưng code không đổi |
| Chọn database ở M3 | Một chiều | Dữ liệu thật nằm trong đó; đổi là một dự án di chuyển dữ liệu |
| Định dạng API REST công khai | Một chiều | Client bên ngoài phụ thuộc vào nó |

ADR hữu ích cho cả hai loại, nhưng **độ dày** khác nhau: cửa hai chiều thì một trang là đủ, cửa một chiều thì đáng có số liệu, prototype, thậm chí cả design doc.

---

## 4. Mổ xẻ ADR-0001

Mở [`docs/adr/0001-branching-strategy.md`](../../adr/0001-branching-strategy.md) và đọc song song với phần này.

### 4.1. Phần đầu: trạng thái, ngày, story

```
- **Trạng thái:** Chấp nhận
- **Ngày:** 2026-12-01
- **Story:** INF-02 (#4)
```

Đủ ba thông tin để người đọc biết nó còn hiệu lực, có từ khi nào, và lần ra được issue #4.

### 4.2. Bối cảnh: toàn **sự thật**, không có ý kiến

Bối cảnh liệt kê năm ràng buộc, mỗi cái là một sự thật kiểm chứng được:

| Câu trong ADR-0001 | Loại ràng buộc | Vì sao quan trọng cho quyết định |
|---|---|---|
| "TicketHub hiện do **một người** phát triển... nhưng mục tiêu là luyện quy trình như một team thật" | Quy mô team, mục tiêu | Loại GitFlow (quá nặng), nhưng vẫn muốn PR |
| "Nhánh `main` đã được bảo vệ bằng ruleset `protect-main`: bắt buộc PR, bắt buộc CI..., lịch sử thẳng..." | Ràng buộc kỹ thuật có sẵn | Loại trunk-based thuần (không push thẳng được) và loại merge commit |
| "Repo chỉ cho phép squash merge và rebase merge" | Cài đặt repo | Thu hẹp cách merge |
| "Chưa có môi trường deploy... Release đầu tiên chỉ có ở cuối M0" | Giai đoạn sản phẩm | Không cần nhánh release |
| "Cần lịch sử commit dễ đọc để sau này tự sinh CHANGELOG..." | Mục tiêu tương lai | Dẫn tới Conventional Commits và squash |

Đây là điểm mạnh lớn nhất của ADR-0001. Sáu tháng sau, chỉ cần so từng dòng bối cảnh với hiện tại ("còn một người không?", "ruleset còn không?") là biết quyết định còn đứng vững hay không.

### 4.3. Các lựa chọn: ghi cả cái bị loại, và loại **vì sao**

Ba lựa chọn, mỗi cái có (+) và (−). Hai chi tiết đáng học:

- Lựa chọn 2 bị loại bằng một lý do **dứt khoát**: "Không thể áp dụng: ruleset đang chặn push thẳng lên `main`." Khi có lý do dứt khoát, không cần cân đo thêm.
- Lựa chọn 3 (được chọn) cũng có **(−)**: "Commit trung gian trên nhánh bị gộp lại...", "Cần kỷ luật giữ nhánh ngắn". Một ADR mà phương án được chọn không có nhược điểm nào là dấu hiệu người viết chưa nghĩ kỹ, hoặc đang "bán" quyết định thay vì ghi lại.

### 4.4. Quyết định: cụ thể đến mức kiểm tra được

Phần Quyết định không dừng ở "dùng trunk-based". Nó chốt **quy ước đo được**: mẫu tên nhánh `<type>/<STORY-ID>-<mô-tả-ngắn>`, nhánh sống tối đa 3 ngày, Conventional Commits với dòng đầu tối đa 72 ký tự. Và quan trọng hơn: **cách thực thi tự động**:

| Ở đâu | Công cụ | Kiểm tra |
|---|---|---|
| Máy cá nhân | `.githooks/commit-msg` | Commit message đúng Conventional Commits |
| Máy cá nhân | `.githooks/pre-push` | Tên nhánh đúng quy ước |
| GitHub | `.github/workflows/pr-title.yml` | Tiêu đề PR đúng Conventional Commits |

Bạn có thể tự kiểm chứng rằng quyết định đang được thực thi thật. Chạy trong repo:

```bash
echo "docs: add ADR-0002 layer separation" > /tmp/msg.txt
scripts/check-commit-msg.sh /tmp/msg.txt; echo "exit=$?"     # exit=0
echo "Added ADR." > /tmp/msg.txt
scripts/check-commit-msg.sh /tmp/msg.txt; echo "exit=$?"     # báo lỗi, exit=1
```

Một quyết định không có cách thực thi sẽ dần bị quên. ADR-0001 tránh được điều đó.

Thêm một điểm tốt: ADR **giải thích chỗ lệch so với backlog** (backlog INF-02 gợi ý commitlint + husky). Lệch khỏi kế hoạch ban đầu là chuyện bình thường; lệch mà không ghi lại mới là vấn đề.

### 4.5. Hệ quả: có cả (−) và có điều kiện xem lại

```
(−) Hook nằm ở máy cá nhân, người clone repo phải tự chạy `git config core.hooksPath .githooks`...
**Xem lại quyết định này khi:** có từ 3 người trở lên cùng làm, hoặc phải duy trì song song nhiều phiên bản đã phát hành.
```

Điều kiện xem lại **cụ thể, đo được** ("3 người", "nhiều phiên bản song song"), không mơ hồ kiểu "khi dự án lớn lên".

### 4.6. Chỗ có thể làm tốt hơn (nhận xét để học, không phải để sửa ADR-0001)

Không có tài liệu nào hoàn hảo. Nhìn với con mắt người review:

1. **Phần Quyết định chứa nhiều quy ước chi tiết** (bảng type, scope, ví dụ commit, SemVer). Quy ước chi tiết thay đổi thường xuyên hơn bản thân quyết định "trunk-based + squash". Theo luật "không sửa ADR đã chấp nhận", thêm một `type` mới vào danh sách sẽ đòi một ADR mới, khá nặng. Một cách khác: ADR giữ quyết định và nguyên tắc, còn quy ước chi tiết nằm ở `CONTRIBUTING.md` (story DOC-02) và ADR chỉ link sang. Đánh đổi: với một người làm ở M0, để tất cả một chỗ lại tiện hơn. Cả hai cách đều chấp nhận được, miễn là có chủ đích.
2. **Không có danh sách tiêu chí tách riêng** (MADR gọi là "decision drivers"). Ở ADR-0001, tiêu chí nằm ngầm trong phần bối cảnh nên vẫn đọc được. Với quyết định có nhiều phương án sát nhau, tách tiêu chí ra trước sẽ giúp so sánh công bằng hơn (xem mục 5).
3. **Có thể thêm Y-statement một dòng ở đầu** để người đọc vội nắm ngay, ví dụ: "Trong bối cảnh một người làm nhưng luyện quy trình team, đối mặt với ruleset bắt buộc PR và lịch sử thẳng, ta chọn trunk-based với nhánh ngắn hạn, PR và squash merge, không chọn GitFlow hay commit thẳng lên `main`, để mọi thay đổi qua CI và lịch sử đọc như changelog, chấp nhận mất các commit trung gian và phải giữ kỷ luật nhánh ngắn."

### 4.7. Checklist "ADR tốt" rút ra

- [ ] Một ADR, một quyết định. Tiêu đề nói rõ quyết định (không phải chủ đề chung chung).
- [ ] Bối cảnh là sự thật kiểm chứng được, có ràng buộc cụ thể.
- [ ] Ít nhất hai lựa chọn thật, mỗi cái có (+) và (−), kể cả lựa chọn được chọn.
- [ ] Quyết định đủ cụ thể để kiểm tra được, kèm cách thực thi (công cụ, test, review).
- [ ] Hệ quả có cả (+) và (−), và điều kiện xem lại đo được.
- [ ] Nếu lệch khỏi kế hoạch hay thói quen phổ biến, có giải thích.
- [ ] Ngắn: đọc hết trong 5–10 phút.

---

## 5. Viết ADR-0002 từng bước: tách lớp cho DOM-05

DOM-05 có tiêu chí: "Ghi lại ở ADR-0002: lý do tách lớp". Phần này đi qua **quy trình**; bản ADR mẫu nằm trong `<details>` cuối mục, chỉ mở sau khi bạn tự viết.

### Bước 1: viết vấn đề trong một câu

Nếu không viết được một câu, bạn chưa hiểu mình đang quyết định cái gì.

> Code của TicketHub nên được chia thành những phần nào, và phần nào được phép phụ thuộc vào phần nào, để luật nghiệp vụ test được độc lập và dùng lại được khi M3 thêm REST và PostgreSQL?

### Bước 2: gom sự thật cho phần Bối cảnh

Chỉ ghi điều kiểm chứng được, mỗi dòng có nguồn:

| Sự thật | Nguồn |
|---|---|
| Một người phát triển, M0 là CLI chạy trong bộ nhớ | Backlog, mục 0 và 2 |
| M3 thêm REST API, PostgreSQL, Redis; Spring Boot bắt đầu từ M3 | Roadmap mục 4.3; backlog mục 0 |
| "Domain viết bằng Java thuần (không annotation Spring) sẽ dùng lại nguyên vẹn ở M3" | Backlog mục 0 |
| DOM-05 yêu cầu: ít nhất 3 lớp, test use case không cần CLI | Backlog DOM-05 |
| Khung package và `package-info.java` đã có, ghi luật từng package | Mã nguồn |
| SEAT-03 cần inject `Clock` để test hết hạn mà không chờ thật | Backlog SEAT-03 |

### Bước 3: viết tiêu chí **trước** khi chấm điểm

Tiêu chí (decision drivers) phải có trước, nếu không bạn sẽ vô thức chọn tiêu chí làm phương án mình thích thắng.

| Tiêu chí | Trọng số | Lý do có trọng số này |
|---|---|---|
| T1. Test use case không cần CLI | 3 | Tiêu chí bắt buộc của DOM-05 |
| T2. Dùng lại domain, use case ở M3 | 3 | Mục tiêu đã ghi trong backlog |
| T3. Đơn giản cho một người ở M0 | 2 | Rủi ro "over-engineering" trong backlog mục 8 |
| T4. Giữ ranh giới được bằng công cụ | 2 | Quy ước không có công cụ sẽ bị phá |

### Bước 4: liệt kê lựa chọn thật

1. **Một tầng**: lệnh picocli chứa cả luật, lưu trữ, in ấn (như mục 1 của [G3.07](07-kien-truc-phan-tang.md)).
2. **Phân tầng truyền thống**: `cli → service → data`, service gọi thẳng lớp lưu trữ cụ thể.
3. **Ports & adapters, 5 package trong một Maven module, kiểm tra bằng ArchUnit.**
4. **Ports & adapters, nhiều Maven module** (`tickethub-domain`, `tickethub-application`...).

Ghi (+) và (−) cho từng cái. Ví dụ với lựa chọn 4: (+) vi phạm ranh giới là lỗi biên dịch; (−) 4–5 file `pom.xml`, cấu hình plugin (Spotless, Checkstyle, JaCoCo) phải chia sẻ giữa các module, chậm việc ở M0.

### Bước 5: chấm điểm, rồi **kiểm tra độ nhạy**

Thang 1–5, nhân trọng số:

| Lựa chọn | T1 (×3) | T2 (×3) | T3 (×2) | T4 (×2) | **Tổng** |
|---|---|---|---|---|---|
| 1. Một tầng | 1 | 1 | 5 | 1 | **18** |
| 2. Phân tầng truyền thống | 3 | 2 | 4 | 1 | **25** |
| 3. Ports & adapters, 1 module | 5 | 5 | 3 | 4 | **44** |
| 4. Ports & adapters, đa module | 5 | 5 | 1 | 5 | **42** |

Lựa chọn 3 thắng, nhưng chỉ hơn lựa chọn 4 **2 điểm**. Trước khi tin con số, hãy thử đổi trọng số một chút. Mình đã tính lại bằng một chương trình nhỏ (Bài 4, mục 9):

```
Trọng số 3-3-2-2:
  3. Ports & adapters, 1 module     44
  4. Ports & adapters, đa module    42
Trọng số 3-3-1-2 (bớt coi trọng 'đơn giản'):
  3. Ports & adapters, 1 module     41
  4. Ports & adapters, đa module    41
Trọng số 3-3-1-3:
  3. Ports & adapters, 1 module     45
  4. Ports & adapters, đa module    46
```

Chỉ cần nhích một trọng số là thứ hạng đảo. Kết luận trung thực: **ma trận loại được lựa chọn 1 và 2 một cách chắc chắn, nhưng không phân xử được 3 và 4.** Cần một lập luận khác.

Lập luận đó là **tính đảo ngược** (mục 3.3): đi từ 3 sang 4 sau này là "cửa hai chiều", vì ranh giới package đã có sẵn, chỉ cần chuyển thư mục vào module. Đi ngược từ 4 về 3 cũng dễ. Vậy chọn cái **rẻ hơn bây giờ** (3), và ghi điều kiện để chuyển sang 4. Đây là cách dùng ma trận đúng: nó **cấu trúc hóa** suy nghĩ, không **thay thế** suy nghĩ.

### Bước 6: hệ quả và điều kiện xem lại

- (+) Test use case bằng `InMemoryEventRepository` và `Clock.fixed`, không cần CLI.
- (+) M3 thêm `web` và `JdbcEventRepository` mà không sửa domain.
- (−) Nhiều file hơn; có code chuyển đổi (chuỗi → value object ở CLI, sau này DTO ở REST, bảng ↔ domain ở JDBC).
- (−) Ranh giới phụ thuộc vào ArchUnit; ai tắt test là mất bảo vệ.
- **Xem lại khi:** chia module nghiệp vụ ở M2; hoặc có từ 3 người cùng làm; hoặc ArchUnit liên tục phải "nới luật" để code qua được (dấu hiệu ranh giới vẽ sai).

### Bản ADR-0002 mẫu

<details>
<summary>📄 ADR-0002 tham khảo (chỉ mở sau khi tự viết bản của mình)</summary>

```markdown
# ADR-0002: Tách domain khỏi CLI theo kiến trúc ports and adapters

- **Trạng thái:** Chấp nhận
- **Ngày:** YYYY-MM-DD
- **Story:** DOM-05 (#<số issue>)

> Trong bối cảnh CLI M0 sẽ được bổ sung REST và PostgreSQL ở M3, đối mặt với yêu cầu test use case
> không cần CLI, ta chọn ports and adapters với 5 package trong một Maven module, kiểm tra bằng
> ArchUnit, không chọn một tầng, phân tầng truyền thống hay nhiều Maven module, để domain test được
> độc lập và dùng lại nguyên vẹn ở M3, chấp nhận thêm file, thêm code chuyển đổi, và phụ thuộc vào
> test kiến trúc để giữ ranh giới.

## Bối cảnh

- TicketHub M0 là CLI chạy trong bộ nhớ, một người phát triển.
- M3 thêm REST API (Spring Boot), PostgreSQL và Redis. Backlog đặt mục tiêu domain viết bằng Java
  thuần để dùng lại nguyên vẹn ở M3.
- DOM-05 yêu cầu ít nhất 3 lớp và test được toàn bộ use case mà không chạy CLI.
- SEAT-03 cần thay đồng hồ thật bằng đồng hồ giả khi test.
- Repo đã có khung package (`domain`, `application`, `application.port`, `infrastructure`, `cli`)
  với `package-info.java` ghi luật của từng package.

Tiêu chí (trọng số): test không cần CLI (3), dùng lại ở M3 (3), đơn giản cho một người (2),
giữ ranh giới bằng công cụ (2).

## Các lựa chọn đã cân nhắc

### 1. Một tầng (lệnh picocli chứa luật, lưu trữ, in ấn)
- (+) Ít file nhất, viết nhanh nhất.
- (−) Luật nghiệp vụ trói vào picocli và `System.out`; REST ở M3 phải chép luật.
- (−) Test luật phải dựng CLI và bắt output.

### 2. Phân tầng truyền thống (cli → service → data)
- (+) Quen thuộc, tách được giao diện.
- (−) Service phụ thuộc lớp lưu trữ cụ thể; đổi sang PostgreSQL phải sửa service; test cần lưu trữ thật.

### 3. Ports and adapters, 5 package trong một Maven module, ArchUnit
- (+) Use case chỉ biết interface `EventRepository` và `java.time.Clock`; test dùng bản in-memory
  và `Clock.fixed`.
- (+) M3 thêm adapter mới (`web`, `JdbcEventRepository`) mà không sửa domain và use case.
- (−) Thêm interface, thêm file; có code chuyển đổi ở adapter.
- (−) Ranh giới chỉ được bảo vệ bằng test kiến trúc, không bằng trình biên dịch.

### 4. Ports and adapters, mỗi tầng một Maven module
- (+) Vi phạm ranh giới là lỗi biên dịch.
- (−) 4–5 file `pom.xml`, cấu hình plugin chất lượng phải chia sẻ giữa module; nặng cho M0.

Chấm điểm theo tiêu chí: 18 / 25 / 44 / 42. Lựa chọn 3 và 4 sát nhau và đổi thứ hạng khi đổi nhẹ
trọng số, nên quyết định giữa hai lựa chọn này dựa trên tính đảo ngược: chuyển từ 3 sang 4 về sau
chỉ là chuyển thư mục vào module.

## Quyết định

Chọn **lựa chọn 3**.

| Package | Chứa | Được phụ thuộc vào |
|---|---|---|
| `domain` (+ `domain.error`, `domain.pricing`) | Entity, value object, luật nghiệp vụ | Chỉ JDK |
| `application` | Use case, mỗi class một hành động | `domain`, `application.port` |
| `application.port` | Interface use case cần (`EventRepository`...) | `domain` |
| `infrastructure` | Cài đặt port | `application.port`, `domain` |
| `cli` | Lệnh picocli, in kết quả | `application`, `domain` |
| `io.tickethub` (`TicketHubApp`) | Composition root | Tất cả |

Quy ước:
- Use case nhận phụ thuộc qua constructor; thời gian lấy từ `java.time.Clock`; domain nhận `Instant now`.
- Lỗi nghiệp vụ kế thừa `DomainException`; use case không bắt; CLI bắt và trả exit code 1.

Cách thực thi: `ArchitectureTest` (ArchUnit, scope test) kiểm tra domain không phụ thuộc vòng ngoài và
ma trận phụ thuộc ở bảng trên; chạy trong `./mvnw verify` trên CI.

## Hệ quả

- (+) Test use case bằng repository in-memory và `Clock.fixed`, không cần CLI.
- (+) M3 thêm REST và JDBC mà không sửa domain và use case.
- (−) Nhiều file hơn; code chuyển đổi ở adapter.
- (−) Ai tắt `ArchitectureTest` là mất bảo vệ ranh giới.

**Xem lại quyết định này khi:** chia module nghiệp vụ ở M2; có từ 3 người cùng làm; hoặc test kiến
trúc liên tục phải nới luật.
```

File: `docs/adr/0002-layer-separation.md`. Commit kiểu `docs: add ADR-0002 layer separation` (mình đã chạy `scripts/check-commit-msg.sh` với dòng này: qua). Cũng có thể đưa ADR vào chung PR của DOM-05 để người review thấy quyết định và code cùng lúc.

</details>

---

## 6. Design doc

### 6.1. Khi một quyết định là không đủ

ADR ghi **một** quyết định. Nhưng có những việc gồm **nhiều** quyết định đan vào nhau, và sai một cái thì cả hệ thống sai. Ví dụ M8: "TicketHub phải chịu được đợt mở bán vé Rock Night với hàng trăm nghìn người truy cập cùng lúc". Câu trả lời gồm: hàng đợi ảo, cách giữ ghế, cache sơ đồ ghế, tách Payment service, Saga, Outbox, load test. Viết bảy ADR rời rạc thì không ai thấy bức tranh chung.

**Design doc** (tài liệu thiết kế) là tài liệu **dài hơn**, viết **trước khi** xây một tính năng hay hệ thống lớn, để mọi người góp ý **khi thay đổi còn rẻ**: sửa một đoạn văn tốn 5 phút, sửa một hệ thống đã chạy tốn vài tuần.

### 6.2. Cấu trúc phổ biến

Bài "Design Docs at Google" (Malte Ubl) mô tả các phần thường có: bối cảnh và phạm vi, mục tiêu và **không phải mục tiêu** (non-goals), thiết kế thực tế, các phương án đã cân nhắc, các mối quan tâm xuyên suốt (bảo mật, quyền riêng tư, khả năng quan sát...). Bài đó cũng nói rõ không có khuôn mẫu bắt buộc; nội dung quan trọng hơn hình thức.

**Non-goals** là phần người mới hay bỏ qua nhưng rất đáng giá: liệt kê những thứ **có vẻ hợp lý nhưng cố ý không làm**, để không ai mong đợi, và để phạm vi không phình ra.

### 6.3. Dàn ý mẫu: "Scaling TicketHub cho flash sale" (M8)

Roadmap ghi đầu ra của giai đoạn 9: "design doc 'Scaling TicketHub cho flash sale', kèm kết quả load test", và mốc M8: "Tách Payment service, Saga + Outbox, cache, load test flash sale". Dưới đây là **dàn ý**, không phải bản thiết kế hoàn chỉnh: bạn sẽ viết thật ở M8, khi đã học [GĐ9](../gd9-system-design/01-scale.md) và có số đo.

```markdown
# Design: Scaling TicketHub cho flash sale

Tác giả · Người review · Trạng thái: Nháp | Đang review | Đã duyệt · Ngày · ADR liên quan

## 1. Bối cảnh và phạm vi
- Hiện trạng (M3–M7): modular monolith, PostgreSQL, giữ ghế bằng Redis TTL, một khóa mỗi Event.
- Sự cố/rủi ro dẫn tới tài liệu này (số đo từ load test hiện tại).

## 2. Mục tiêu (đo được)
- Chịu được X request/giây trong 10 phút đầu mở bán, p99 thời gian giữ ghế < Y ms.
- KHÔNG BAO GIỜ bán trùng ghế (0 lần trong mọi load test).
- Công bằng: ai vào trước được xét trước.

## 3. Không phải mục tiêu
- Chạy nhiều region; giá động theo nhu cầu; ứng dụng mobile.

## 4. Ước lượng nhanh (back-of-the-envelope)
## 5. Thiết kế đề xuất
   5.1 Sơ đồ C4 container  5.2 Luồng giữ ghế  5.3 Tách Payment service: Saga + Outbox
   5.4 Cache sơ đồ ghế      5.5 Mô hình dữ liệu thay đổi
## 6. Các phương án đã cân nhắc
## 7. Mối quan tâm xuyên suốt
   Nhất quán dữ liệu · Bảo mật (bot mua vé, rate limit) · Khả năng quan sát (metric, trace) · Chi phí
## 8. Kế hoạch kiểm chứng: load test (k6), tiêu chí đạt
## 9. Triển khai và rollback: feature flag, chuyển dần lưu lượng
## 10. Câu hỏi mở
```

### 6.4. Mục 4 "ước lượng nhanh" trông thế nào

Đây là phần khiến design doc khác một bài văn: **con số**. Ví dụ với giả định (ghi rõ là giả định, sẽ thay bằng số thật):

| Giả định | Giá trị |
|---|---|
| Sức chứa địa điểm | 20.000 ghế |
| Người vào lúc mở bán | 200.000 |
| Request trung bình mỗi người trong 10 phút đầu | 5 (xem sơ đồ, giữ, thử lại, xác nhận, thanh toán) |
| Một nửa số người đến trong phút đầu, mỗi người 3 request trong phút đó | |

Tính:
- Trung bình 10 phút đầu: 200.000 × 5 / 600 giây ≈ **1.667 request/giây**.
- Phút đầu: 100.000 × 3 / 60 giây = **5.000 request/giây**. Đỉnh gấp 3 lần trung bình, và thiết kế phải chịu được **đỉnh**, không phải trung bình.
- Nếu mọi lần giữ ghế của một sự kiện đi qua **một khóa** (aggregate `Event`, [G3.09](09-ddd.md)) và mỗi lần giữ chiếm khóa 2 ms, thì tối đa 1.000 / 2 = **500 lần giữ/giây**. Nếu chỉ một phần năm số request ở phút đầu là lệnh giữ ghế, tức 1.000 lần/giây, thì hàng chờ trước khóa vẫn tăng thêm khoảng 500 lần mỗi giây. Đây là con số chứng minh vì sao M8 phải đổi cách giữ ghế, và nó dẫn thẳng tới mục 5.2 và mục 6.
- 200.000 người tranh 20.000 ghế: ít nhất **90%** lần thử sẽ thất bại. Thiết kế phải làm cho **thất bại nhanh và rẻ**, không để thất bại chiếm khóa.

Không cần chính xác tới hàng đơn vị. Cần đúng **bậc độ lớn** (500 hay 5.000 hay 50.000?), vì bậc độ lớn quyết định kiến trúc.

### 6.5. Vòng đời và quan hệ với ADR

```
Nháp ──► Đang review (comment, họp nếu cần) ──► Đã duyệt ──► Xây dựng
                                                   │
                                                   └──► sinh ra các ADR: tách Payment (ADR-00xx),
                                                        chiến lược giữ ghế (ADR-00yy), hàng đợi ảo...
```

| | ADR | Design doc |
|---|---|---|
| Phạm vi | Một quyết định | Một tính năng, một hệ thống |
| Độ dài | 1–2 trang | Vài trang đến vài chục trang |
| Thời điểm | Khi chốt quyết định | **Trước khi** xây |
| Sau khi xong | Không sửa nội dung, chỉ đổi trạng thái | Thường "đóng băng" sau khi xây; hệ thống thật sẽ lệch dần khỏi tài liệu, nên ghi rõ ngày |
| Kết quả | Một quyết định có lý do | Một kế hoạch đã được góp ý, và vài ADR |

### 6.6. Khi nào **không** cần design doc

Việc nhỏ (vài ngày), rõ ràng, chỉ có một cách làm hợp lý: viết design doc là tốn công vô ích. Ở M0, các story SEAT không cần design doc; mô tả PR có CTDL, Big-O, phương án thay thế (theo DoD) là đủ. Design doc đáng viết khi: việc kéo dài nhiều tuần, đụng nhiều thành phần, có rủi ro lớn (mất dữ liệu, bán trùng), hoặc cần nhiều người đồng ý.

---

## 7. RFC

### 7.1. Định nghĩa

**RFC (Request for Comments)** nghĩa đen là "xin ý kiến". Trong thực tế, chữ này có hai nghĩa:

1. **Tiêu chuẩn Internet của IETF.** Các giao thức bạn dùng hằng ngày được định nghĩa trong RFC có đánh số. Ví dụ ngữ nghĩa HTTP hiện hành là RFC 9110 (2022). Ở nghĩa này, RFC là **tài liệu đặc tả đã công bố**.
2. **Quy trình đề xuất công khai** trong dự án mã nguồn mở và nhiều công ty. Ai cũng có thể viết một đề xuất, đăng lên cho cộng đồng hoặc các team khác bình luận, rồi những người có thẩm quyền quyết định. Ví dụ: Rust có kho `rust-lang/rfcs` với giai đoạn "final comment period" trước khi chốt; Python dùng PEP (Python Enhancement Proposal); React cũng có kho RFC.

Ở nghĩa thứ hai, nội dung một RFC rất giống design doc. Khác biệt nằm ở **quy trình**: RFC nhấn mạnh **đối tượng góp ý rộng** (nhiều team, cả cộng đồng) và **cách đi tới đồng thuận** (thời hạn bình luận, ai có quyền chốt).

### 7.2. So sánh bốn loại văn bản

| | Mô tả PR | ADR | Design doc | RFC (nghĩa quy trình) |
|---|---|---|---|---|
| Trả lời | "Thay đổi này làm gì, test thế nào?" | "Vì sao chọn X?" | "Sẽ xây hệ thống này thế nào?" | "Mọi người có đồng ý hướng này không?" |
| Người đọc | Người review PR | Người đọc tương lai | Team, người review kỹ thuật | Nhiều team, cộng đồng |
| Độ dài | Vài đoạn | 1–2 trang | Vài trang đến vài chục trang | Như design doc |
| Sống bao lâu | Gắn với PR | Lâu dài, bất biến | Đến khi xây xong | Đến khi chốt |
| TicketHub | Mọi story | ADR-0001, 0002, 0003... | M8 flash sale | Chưa cần (một người) |

Ở TicketHub M0, bạn làm một mình nên không có "cộng đồng" để xin ý kiến. Biết khái niệm RFC để khi vào công ty hoặc đóng góp mã nguồn mở ([G10.05](../gd10-ky-nang-mem/05-mentoring-open-source.md)), bạn hiểu quy trình đang diễn ra.

---

## 8. Đánh giá trade-off một cách trung thực

### 8.1. Ma trận tiêu chí có trọng số: dùng đúng cách

Bạn đã dùng ở mục 5. Quy tắc:

1. **Viết tiêu chí và trọng số trước** khi chấm. Ghi lý do của mỗi trọng số.
2. **Chấm theo bằng chứng** khi có thể (số đo, prototype), ghi nguồn bên cạnh điểm.
3. **Kiểm tra độ nhạy**: đổi mỗi trọng số ±1. Nếu người thắng đổi, ma trận **không** quyết định được; cần lập luận khác (đảo ngược được không, rủi ro, chi phí trễ).
4. **Không dùng ma trận để hợp thức hóa** một lựa chọn đã chọn sẵn. Dấu hiệu: tiêu chí xuất hiện sau khi đã biết đáp án, hoặc lựa chọn được chọn đạt điểm tối đa ở mọi tiêu chí.

### 8.2. Khi tranh luận bế tắc: đi lấy số liệu

Nhiều tranh luận kiến trúc thực ra là câu hỏi **thực nghiệm**: "khóa mịn có nhanh hơn khóa thô bao nhiêu với 100 luồng?". Đừng tranh luận; hãy **đo**. Backlog CONC-02 làm đúng điều này: "Đo và so sánh thông lượng của 2 cách; ghi kết quả vào ADR-0003." Một ADR có dòng "khóa thô: X thao tác/giây, khóa mịn: Y thao tác/giây, đo trên máy Z với N luồng" mạnh hơn mọi lập luận suông.

Khi chưa đo được hệ thống thật, làm một **spike**: một thử nghiệm nhỏ, có thời hạn (vài giờ đến một ngày), viết code bỏ đi, chỉ để trả lời đúng một câu hỏi.

### 8.3. Quyết định "đủ tốt" và chi phí chờ đợi

Với cửa hai chiều, chờ thêm thông tin thường đắt hơn chọn sai rồi sửa. Một ADR có thể ghi rõ: "Chọn X dù chưa chắc, vì đổi lại chỉ tốn ~1 ngày; sẽ xem lại sau khi có số đo ở CONC-02." Ghi rõ **mức độ chắc chắn** cũng là một phần của sự trung thực.

Xem thêm: [G10.03 Ra quyết định theo trade-off, nợ kỹ thuật](../gd10-ky-nang-mem/03-trade-off-tech-debt.md).

---

## 9. Luyện tập

### Bài 1: cần ADR, mô tả PR, hay không gì cả?

(a) Đổi JUnit 5 sang JUnit 6. (b) Lưu dữ liệu M0 bằng file JSON hay SQLite. (c) Đặt tên biến `seats` hay `seatList`. (d) Dùng `PriorityQueue` cho hold hết hạn. (e) Cho phép `cli` import kiểu domain thay vì dùng DTO. (f) Chọn RabbitMQ hay Kafka cho M6. (g) Đổi TTL mặc định từ 10 phút thành 15 phút.

<details>
<summary>Đáp án</summary>

- **(a)** Thường là **mô tả PR** (nâng cấp phiên bản, có ghi chú tương thích). Chỉ cần ADR nếu việc nâng cấp kéo theo thay đổi cách viết test trên toàn dự án hay có tranh cãi giữa nhiều lựa chọn. (Repo hiện dùng JUnit 6.1.3.)
- **(b)** **ADR**: lựa chọn lưu trữ, nhiều phương án hợp lý, ảnh hưởng định dạng dữ liệu người dùng lưu ra (khó đổi khi đã có file của người dùng).
- **(c)** Không gì cả.
- **(d)** **Mô tả PR** (DoD yêu cầu ghi CTDL, Big-O, phương án thay thế). Nằm gọn trong `Event`, đổi dễ.
- **(e)** Một **dòng trong ADR-0002** (phần quy ước), vì nó là một phần của quyết định phân tầng. Không cần ADR riêng.
- **(f)** **ADR** (cửa gần một chiều, ảnh hưởng hạ tầng và vận hành), nhiều khả năng đi kèm design doc nhỏ của M6.
- **(g)** Không phải quyết định kiến trúc. Đây là **luật sản phẩm**: cập nhật backlog/glossary, và đổi giá trị cấu hình.

</details>

### Bài 2: tìm lỗi trong một ADR tệ

```markdown
# ADR-0005: Database

- Trạng thái: Chấp nhận

## Bối cảnh
Chúng ta cần một database tốt và hiện đại.

## Quyết định
Dùng PostgreSQL vì nó là database tốt nhất, nhanh và được nhiều công ty lớn dùng.

## Hệ quả
- (+) Hiệu năng cao
- (+) Dễ dùng
```

Liệt kê ít nhất 6 vấn đề.

<details>
<summary>Đáp án</summary>

1. **Tiêu đề** không nói quyết định ("Database" là chủ đề). Nên là "Dùng PostgreSQL làm database chính từ M3".
2. **Thiếu ngày, story.** Không lần được nguồn gốc.
3. **Bối cảnh không có sự thật nào**: không có ràng buộc (cần transaction cho booking? cần khóa hàng? team đã quen gì? chi phí? quy mô dữ liệu?). "Tốt và hiện đại" không kiểm chứng được.
4. **Không có lựa chọn nào bị loại.** Đã cân nhắc MySQL, MongoDB, SQLite chưa? Người sau sẽ đề xuất lại từ đầu.
5. **Lý do là khẩu hiệu** ("tốt nhất", "nhiều công ty lớn dùng"), không gắn với nhu cầu của TicketHub (ví dụ: transaction ACID cho confirm booking, `SELECT ... FOR UPDATE` cho chống bán trùng, sẵn có trong Testcontainers cho M4).
6. **Hệ quả chỉ có (+).** Không có (−): vận hành một database server, di chuyển schema, chi phí, học SQL nâng cao.
7. **Không có điều kiện xem lại.**
8. Khẳng định "hiệu năng cao" không có số đo hay nguồn.

</details>

### Bài 3: chuyển ADR-0001 thành Y-statement, rồi tự viết cho ADR-0003

1. Viết Y-statement cho ADR-0001 (so với gợi ý ở mục 4.6).
2. CONC-02 chưa làm, nên chưa có số đo. Viết **khung** ADR-0003 "chiến lược khóa khi giữ ghế": bối cảnh (sự thật nào bạn đã có), các lựa chọn (khóa thô một mutex cho cả `Event`, khóa mịn theo ghế với thứ tự cố định), tiêu chí, và **những ô số liệu cần điền** sau khi đo.

<details>
<summary>Gợi ý cho phần 2</summary>

- Bối cảnh: aggregate `Event` là ranh giới nhất quán (class diagram 3.2); CONC-01 đã tái hiện race condition (ghi kết quả: bao nhiêu lần giữ thành công trên 100 luồng); M0 chạy một tiến trình.
- Tiêu chí: đúng đắn (đúng 1 người giữ được, 100/100 lần chạy), thông lượng, rủi ro deadlock, độ phức tạp code.
- Ô số liệu: "Khóa thô: ___ lần giữ/giây; khóa mịn: ___ lần giữ/giây; máy ___; JDK ___; số luồng ___; số lần chạy ___; virtual thread hay platform thread ___."
- Hệ quả cần nghĩ: khóa trong bộ nhớ không còn đúng khi có hai tiến trình (M3 dùng database/Redis), nên điều kiện xem lại là "khi chạy nhiều instance".

</details>

### Bài 4: tự kiểm tra độ nhạy của ma trận

Viết `DecisionMatrix.java` in tổng điểm của bốn lựa chọn ở mục 5 với ba bộ trọng số `3-3-2-2`, `3-3-1-2`, `3-3-1-3`. Đối chiếu với output ở mục 5, bước 5. Sau đó thử thêm: bộ trọng số nào làm lựa chọn 2 (phân tầng truyền thống) thắng? Có hợp lý không?

**Kết quả mong đợi:**

```
Trọng số 3-3-2-2:
  1. Một tầng                       18
  2. Phân tầng truyền thống         25
  3. Ports & adapters, 1 module     44
  4. Ports & adapters, đa module    42
Trọng số 3-3-1-2 (bớt coi trọng 'đơn giản'):
  1. Một tầng                       13
  2. Phân tầng truyền thống         21
  3. Ports & adapters, 1 module     41
  4. Ports & adapters, đa module    41
Trọng số 3-3-1-3:
  1. Một tầng                       14
  2. Phân tầng truyền thống         22
  3. Ports & adapters, 1 module     45
  4. Ports & adapters, đa module    46
```

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
public class DecisionMatrix {

  record Option(String name, int[] scores) {}

  static void print(String title, int[] weights, Option... options) {
    System.out.println(title);
    for (Option o : options) {
      int total = 0;
      for (int i = 0; i < weights.length; i++) {
        total += weights[i] * o.scores()[i];
      }
      System.out.printf("  %-32s %3d%n", o.name(), total);
    }
  }

  public static void main(String[] args) {
    // Tiêu chí: test không cần CLI, dùng lại ở M3, đơn giản cho 1 người, giữ ranh giới tự động
    Option[] options = {
      new Option("1. Một tầng", new int[] {1, 1, 5, 1}),
      new Option("2. Phân tầng truyền thống", new int[] {3, 2, 4, 1}),
      new Option("3. Ports & adapters, 1 module", new int[] {5, 5, 3, 4}),
      new Option("4. Ports & adapters, đa module", new int[] {5, 5, 1, 5}),
    };
    print("Trọng số 3-3-2-2:", new int[] {3, 3, 2, 2}, options);
    print("Trọng số 3-3-1-2 (bớt coi trọng 'đơn giản'):", new int[] {3, 3, 1, 2}, options);
    print("Trọng số 3-3-1-3:", new int[] {3, 3, 1, 3}, options);
  }
}
```

Câu hỏi thêm có một đáp án bất ngờ: **không có bộ trọng số không âm nào** làm lựa chọn 2 thắng cả ba lựa chọn còn lại. Thử trọng số `1-1-10-0` (coi "đơn giản" là tất cả): lựa chọn 2 được 3 + 2 + 40 + 0 = 45, hơn lựa chọn 3 (40), nhưng lựa chọn 1 được 1 + 1 + 50 + 0 = **52**. Chứng minh ngắn: muốn 2 hơn 3 thì cần `w3 > 2·w1 + 3·w2 + 3·w4`; muốn 2 hơn 1 thì cần `w3 < 2·w1 + w2`. Hai điều kiện chỉ cùng đúng khi `2·w2 + 3·w4 < 0`, không thể xảy ra với trọng số không âm. Mình cũng đã cho máy thử hết 14.640 bộ trọng số nguyên từ 0 đến 10: lựa chọn 2 thắng 0 lần.

Ý nghĩa: phân tầng truyền thống bị "kẹt giữa": nếu coi trọng sự đơn giản thì một tầng còn đơn giản hơn, nếu coi trọng khả năng test và dùng lại thì ports and adapters mạnh hơn. Đây là cách dùng ma trận để **lộ ra cấu trúc** của bài toán, chứ không chỉ để ra một con số.

</details>

### Bài 5: ước lượng nhanh cho design doc

Làm lại mục 6.4 với giả định khác: địa điểm 5.000 ghế, 50.000 người, 70% đến trong 30 giây đầu, mỗi người 4 request trong 30 giây đó. (a) Request/giây ở 30 giây đầu? (b) Nếu 25% số request là lệnh giữ ghế và mỗi lệnh giữ khóa 2 ms trên một `Event`, khóa có chịu nổi không? (c) Tỷ lệ lần thử giữ ghế thất bại tối thiểu?

<details>
<summary>Đáp án</summary>

(a) 50.000 × 0,7 × 4 / 30 = 140.000 / 30 ≈ **4.667 request/giây**.
(b) Lệnh giữ ghế: 4.667 × 0,25 ≈ **1.167 lần/giây**. Một khóa với 2 ms mỗi lần chịu tối đa 500 lần/giây. **Không chịu nổi**: hàng chờ tăng khoảng 667 lần mỗi giây.
(c) 50.000 người, 5.000 ghế: nếu mỗi người giữ tối thiểu 1 ghế thì tối đa 5.000 người thành công, tức ít nhất **90%** người không có ghế (tỷ lệ lần thử thất bại còn cao hơn vì có thử lại). Ý nghĩa: thiết kế phải từ chối nhanh, ví dụ báo "hết vé" từ một bộ đếm số ghế còn lại mà không cần chạm vào khóa.

</details>

---

## 10. Áp dụng vào TicketHub

### 10.1. ADR-0002 cho DOM-05

- Viết theo sáu bước ở mục 5. Tiêu đề nói rõ quyết định.
- Đặt tại `docs/adr/0002-<tieu-de-ngan>.md`, dùng đúng mẫu `0000-template.md`.
- Nội dung kỹ thuật lấy từ [G3.07](07-kien-truc-phan-tang.md), mục 11 (các quyết định của DOM-05).
- Có phần **cách thực thi** (ArchUnit), học theo bảng "Cách thực thi tự động" của ADR-0001.
- Đưa vào PR của DOM-05, hoặc một PR `docs` riêng ngay trước đó. Commit theo Conventional Commits, ví dụ `docs: add ADR-0002 layer separation`.

### 10.2. Kế hoạch ADR của M0 và sau đó

Checklist nghiệm thu M0 ghi: "Có ít nhất 3 ADR: branching, tách lớp, cơ chế khóa".

| ADR | Story | Trạng thái | Ghi chú |
|---|---|---|---|
| ADR-0001 Trunk-based, PR, squash merge | INF-02 | Đã có | Mẫu để học (mục 4) |
| ADR-0002 Tách lớp ports and adapters | DOM-05 | Sprint 2 | Mục 5 |
| ADR-0003 Chiến lược khóa khi giữ ghế | CONC-02 | Sprint 3 | **Phải có số đo** |
| ADR về modular monolith, PostgreSQL, Redis | M2–M3 | Sau | Roadmap M2: "3–5 ADR" |
| Design doc flash sale + ADR tách Payment | M8 | Sau | Mục 6.3 |

Lưu ý: roadmap mục 4.5 có một **mẫu** ADR tên "ADR-0001: Chọn Modular Monolith thay vì Microservices". Đó chỉ là ví dụ minh họa trong roadmap; trong repo, số 0001 đã dùng cho chiến lược nhánh. ADR về modular monolith ở M2 sẽ nhận số tiếp theo còn trống. Số ADR không bao giờ dùng lại.

### 10.3. Ghi chú về quy trình khi làm một mình

- Vẫn mở PR cho ADR và **tự review** theo checklist mục 4.7. Đợi một ngày rồi đọc lại: đọc lúc đầu óc "nguội" giúp thấy chỗ mơ hồ.
- Trạng thái: khi PR mở thì "Đề xuất"; trước khi merge đổi thành "Chấp nhận". Với một người, có thể viết thẳng "Chấp nhận" trong PR, miễn là PR có bước review.

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| ADR chỉ có "Quyết định", không có lựa chọn bị loại | Người sau đề xuất lại đúng phương án đã bị loại, tranh luận lại từ đầu | Ghi mọi lựa chọn thật và lý do loại |
| Phương án được chọn không có nhược điểm nào | Đang "bán" quyết định, không phải ghi lại | Luôn có (−), kể cả cho phương án thắng |
| Sửa nội dung ADR cũ khi đổi ý | Mất lịch sử "vì sao trước đây chọn khác" | Viết ADR mới, đổi trạng thái ADR cũ thành "Thay thế bởi" |
| Bối cảnh toàn ý kiến ("cần thứ tốt, hiện đại") | Không kiểm chứng được, không biết khi nào lý do hết hiệu lực | Ghi sự thật, ràng buộc, số liệu |
| Không có điều kiện xem lại, hoặc mơ hồ ("khi lớn lên") | Quyết định sống mãi dù hoàn cảnh đã đổi | Điều kiện đo được: "≥ 3 người", "khi chạy nhiều instance" |
| Viết ADR cho mọi thứ | Không ai đọc nổi, cái quan trọng bị chìm | Bốn câu hỏi ở mục 3.1; còn lại để mô tả PR |
| Design doc viết **sau khi** code xong | Mất mục đích chính: góp ý khi thay đổi còn rẻ | Viết trước, ngắn cũng được |
| Ma trận điểm để hợp thức hóa lựa chọn đã chọn sẵn | Trông khách quan nhưng không phải | Tiêu chí trước, chấm sau, kiểm tra độ nhạy |
| Tài liệu ở wiki, tin nhắn | Trôi, lỗi thời, không qua review | Lưu trong repo, đi qua PR |

---

## 12. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Bạn ghi lại các quyết định kiến trúc như thế nào?</summary>

Dùng ADR: mỗi quyết định quan trọng một file Markdown ngắn trong repo, có bối cảnh, các lựa chọn đã cân nhắc kèm ưu nhược, quyết định, hệ quả và điều kiện xem lại. ADR đi qua PR như code, không sửa sau khi chấp nhận, đổi ý thì viết ADR mới thay thế. Nên kể một ví dụ thật: "ADR về chiến lược nhánh của tôi ghi rõ vì sao không dùng husky (dự án Java, không muốn kéo Node.js vào), và điều kiện xem lại là khi có từ 3 người".

</details>

<details>
<summary><b>Q2.</b> Kể về một quyết định kỹ thuật có trade-off mà bạn đã đưa ra.</summary>

Dùng khung: bối cảnh → các lựa chọn → tiêu chí → quyết định → cái giá → kết quả sau đó. Ví dụ: tách domain khỏi CLI theo ports and adapters thay vì một tầng. Cái giá là thêm file và code chuyển đổi; lợi ích là test use case không cần CLI và thêm REST mà không sửa domain. Điểm cộng nếu nói được chỗ mình **không chắc** và cách xử lý (ma trận không phân xử được giữa một module và nhiều module, nên chọn phương án rẻ hơn vì dễ đảo ngược).

</details>

<details>
<summary><b>Q3.</b> Một design doc tốt có những phần gì?</summary>

Bối cảnh và phạm vi; mục tiêu đo được và **không phải mục tiêu**; ước lượng nhanh (lưu lượng, dữ liệu); thiết kế đề xuất với sơ đồ và luồng chính; các phương án đã cân nhắc; mối quan tâm xuyên suốt (nhất quán, bảo mật, khả năng quan sát, chi phí); kế hoạch kiểm chứng; triển khai và rollback; câu hỏi mở. Viết trước khi xây để nhận góp ý khi còn rẻ.

</details>

<details>
<summary><b>Q4.</b> ADR khác design doc và RFC thế nào?</summary>

ADR ghi một quyết định, ngắn, bất biến, sống lâu. Design doc mô tả cách xây một hệ thống, dài hơn, viết trước khi xây, thường sinh ra vài ADR. RFC (theo nghĩa quy trình) là một đề xuất công khai xin góp ý rộng, nội dung giống design doc nhưng nhấn mạnh quy trình đồng thuận; còn RFC của IETF là tài liệu tiêu chuẩn Internet như RFC 9110 cho HTTP.

</details>

<details>
<summary><b>Q5.</b> Khi team tranh luận mãi giữa hai phương án, bạn làm gì?</summary>

Đầu tiên xác định đó là cửa một chiều hay hai chiều; nếu hai chiều, chọn nhanh phương án rẻ hơn và ghi điều kiện xem lại. Nếu là câu hỏi thực nghiệm (cái nào nhanh hơn), làm spike hoặc benchmark có thời hạn thay vì tranh luận. Viết tiêu chí và trọng số ra giấy để mọi người tranh luận về **tiêu chí** thay vì về phương án. Cuối cùng phải có một người chốt, và ghi lại trong ADR kể cả ý kiến không được chọn.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- ADR ghi **vì sao**, không chỉ **cái gì**: bối cảnh (sự thật), các lựa chọn (kể cả bị loại), quyết định (cụ thể, có cách thực thi), hệ quả (có (−)) và điều kiện xem lại.
- ADR bất biến: đổi ý thì viết ADR mới và đánh dấu "Thay thế bởi".
- Viết ADR khi quyết định khó đảo ngược, ảnh hưởng rộng, có nhiều lựa chọn hợp lý, hoặc gây ngạc nhiên. Còn lại để mô tả PR.
- ADR-0001 là mẫu tốt: bối cảnh toàn sự thật, có lý do loại dứt khoát, quy ước kiểm tra được bằng hook và CI, điều kiện xem lại đo được.
- Ma trận tiêu chí: tiêu chí trước, chấm sau, **kiểm tra độ nhạy**. Khi ma trận không phân xử được, dùng tính đảo ngược.
- Design doc: viết trước khi xây hệ thống lớn, có mục tiêu đo được, non-goals, ước lượng nhanh, phương án khác, kế hoạch kiểm chứng và rollback.
- RFC: tiêu chuẩn của IETF, hoặc quy trình đề xuất công khai xin góp ý rộng.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Năm phần gốc của ADR theo Nygard? | Title, Status, Context, Decision, Consequences |
| Đổi ý về một ADR đã chấp nhận thì làm gì? | Viết ADR mới; ADR cũ đổi trạng thái thành "Thay thế bởi ADR-xxxx" |
| Hai phần giá trị nhất, hay bị bỏ nhất của ADR? | Các lựa chọn đã cân nhắc; điều kiện xem lại |
| Bốn câu hỏi "có cần ADR"? | Khó đảo ngược? Ảnh hưởng rộng? Nhiều lựa chọn hợp lý? Gây ngạc nhiên? |
| Cửa hai chiều nên quyết thế nào? | Nhanh, chọn phương án rẻ, ghi điều kiện xem lại |
| "Non-goals" trong design doc để làm gì? | Chặn phạm vi phình ra, nói rõ điều cố ý không làm |
| Kiểm tra độ nhạy ma trận là gì? | Đổi trọng số một chút xem người thắng có đổi không |
| RFC 9110 là gì? | Đặc tả ngữ nghĩa HTTP của IETF |
| ADR-0001 thực thi quy ước bằng gì? | Hook `commit-msg`, `pre-push`, workflow `pr-title.yml` |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không làm phần mềm: **"Vì sao nhóm kỹ sư phải ghi lại cả những phương án họ KHÔNG chọn?"** Nếu bạn dùng được hình ảnh nhật ký hải trình và kể được chuyện "husky bị đề xuất lại", là bạn đã hiểu.

### 13.4. Luyện thêm

- Đọc vài ADR thật trong các dự án mã nguồn mở có thư mục `docs/adr` hoặc `doc/adr` (tìm trên GitHub theo tên thư mục), so với checklist ở mục 4.7.
- Đọc một RFC đã được chấp nhận trong kho `rust-lang/rfcs` và chú ý phần "Drawbacks", "Rationale and alternatives": đó chính là phần "(−)" và "các lựa chọn" của ADR.

## Đọc thêm

- Michael Nygard, "Documenting Architecture Decisions" (2011), bài blog gốc về ADR.
- adr.github.io: tổng hợp mẫu ADR (MADR, Y-statement) và công cụ.
- Malte Ubl, "Design Docs at Google" (industrialempathy.com).
- *Software Engineering at Google* (Winters, Manshreck, Wright), chương 10 "Documentation".
- Jeff Bezos, thư gửi cổ đông Amazon năm 2015: phần về quyết định Type 1 và Type 2.
- RFC 9110 "HTTP Semantics" (rfc-editor.org): để thấy một RFC theo nghĩa tiêu chuẩn trông thế nào.
