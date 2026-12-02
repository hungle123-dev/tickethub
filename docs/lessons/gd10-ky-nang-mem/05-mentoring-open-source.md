# G10.05 — Mentoring, chia sẻ kiến thức, đóng góp open source

| | |
|---|---|
| **Mức** | ⚪ Bổ trợ |
| **Thời lượng** | Đọc 50–60 phút · Luyện tập: mô phỏng PR 45 phút, tìm issue 1 giờ, dàn ý blog 1 buổi |
| **Cần biết trước** | [G1.01 Git cơ bản](../gd1-cong-cu/01-git-co-ban.md) · [G1.02 Git nâng cao](../gd1-cong-cu/02-git-nang-cao.md) (rebase) · [G1.10 Code review](../gd1-cong-cu/10-code-review.md) · [G1.11 Đọc hiểu codebase lớn](../gd1-cong-cu/11-doc-codebase.md) · [G10.01 Viết tài liệu](01-viet-tai-lieu.md) |
| **Dùng cho** | DOC-02 (CONTRIBUTING thân thiện với người mới) · M9 (blog/slide, portfolio) · sau M0: PR đầu tiên vào một dự án thật |
| **Roadmap** | GĐ10 — "Mentoring, chia sẻ kiến thức (blog, tech talk)" · "Đóng góp open source" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Tìm và đánh giá** một issue phù hợp cho PR đầu tiên, dựa trên các tín hiệu cho biết dự án còn sống và issue thật sự sẵn sàng.
2. **Đọc CONTRIBUTING** (và Code of Conduct, CLA/DCO) để rút ra đúng những gì dự án yêu cầu trước khi viết dòng code nào.
3. **Thực hiện quy trình fork → nhánh → PR → sửa theo review**, giữ nhánh đồng bộ với upstream bằng rebase và `--force-with-lease`, và **mô phỏng** toàn bộ quy trình trên máy.
4. **Giao tiếp đúng etiquette** với maintainer: xin nhận issue, báo bug, phản hồi review, kiên nhẫn đúng mức.
5. **Viết một bài blog kỹ thuật** từ một bài học thật trong TicketHub: chọn đề, dựng cấu trúc, dùng ví dụ chạy được và số liệu trung thực.
6. **Mentor và được mentor** hiệu quả: hỏi trước khi chỉ, để người học tự gõ, đến buổi gặp với câu hỏi cụ thể.

## Bản đồ bài học

```
 1. Bài toán: PR đầu tiên bị đóng ──► 2. Open source vận hành thế nào
                                                │
 5. Quy trình PR từng bước ◄── 4. Đọc CONTRIBUTING ◄── 3. Tìm và đánh giá issue
       │
       ▼
 6. Etiquette ──► 7. Viết blog từ TicketHub ──► 8. Mentoring ──► 9. Portfolio
                                                                     │
 13. Phỏng vấn ◄── 12. Sai lầm ◄── 11. Áp dụng TicketHub ◄── 10. Luyện tập
       │
       ▼
 14. Ôn tập
```

---

## 1. Bài toán: PR đầu tiên bị đóng không một lời cảm ơn

### 1.1. Tình huống

Xong M0, bạn muốn có một đóng góp open source đầu tiên. Bạn chọn một thư viện Java nổi tiếng mà bạn đang dùng. Đọc code một buổi tối, bạn thấy một class "viết hơi rối", liền refactor lại 40 file cho gọn, đổi luôn định dạng theo thói quen của mình, rồi mở PR với tiêu đề "Refactor code for readability".

Ba tuần sau, maintainer đóng PR với một dòng: *"Thanks, but we can't accept large unsolicited refactorings. Please open an issue first."* (Cảm ơn, nhưng chúng tôi không nhận các thay đổi lớn không được đề nghị trước. Hãy mở issue trước.)

### 1.2. Ba cách "ngây thơ"

**Cách A: PR lớn, không hỏi trước** (như trên). Maintainer phải đọc 40 file, đánh giá rủi ro, trong khi không ai yêu cầu thay đổi này. Với họ, review một PR là **chi phí thời gian**, thường là thời gian tình nguyện.

**Cách B: rải hàng loạt PR sửa lỗi chính tả vô nghĩa** để có "contribution" trên hồ sơ. Năm 2020, sự kiện Hacktoberfest (tặng áo cho ai mở đủ số PR) đã gây ra làn sóng PR rác như vậy, nhiều đến mức ban tổ chức phải đổi luật để các repo phải tự đăng ký tham gia. Maintainer nhận ra loại PR này ngay, và tên bạn gắn với nó.

**Cách C: sợ, không dám làm gì.** "Mình còn non, code của mình không đủ tốt cho dự án thật." Kết quả: không bao giờ bắt đầu.

### 1.3. Ý tưởng then chốt

Hình dung bạn được mời đến góp tay ở một bếp ăn từ thiện. Bạn không vào là đổi ngay công thức nấu của cả bếp. Bạn **đọc nội quy dán trên tường**, **hỏi người phụ trách** nên làm gì, **nhận một việc nhỏ** (nhặt rau, rửa bát), làm cẩn thận, rồi dần dần được giao việc lớn hơn. Và bạn rửa dụng cụ sau khi dùng.

Đóng góp open source cũng vậy: **giảm chi phí cho maintainer** là chìa khóa. PR được nhận là PR **nhỏ, đúng thứ dự án cần, theo đúng quy ước của dự án, dễ review**.

---

## 2. Open source vận hành thế nào?

### 2.1. Các vai

| Vai | Làm gì |
|---|---|
| **Maintainer** | Quyết định hướng đi, review và merge PR, phát hành phiên bản. Thường rất ít người, nhiều khi tình nguyện |
| **Contributor** | Bất kỳ ai đóng góp: code, tài liệu, báo bug, trả lời câu hỏi, review |
| **Người dùng** | Dùng thư viện; báo bug và đặt câu hỏi |
| **Triage** | Phân loại issue: gắn nhãn, hỏi thêm thông tin, đóng issue trùng |

Một sự thật quan trọng: ở nhiều dự án, **số người mở issue và PR lớn hơn rất nhiều so với số người review**. Thời gian của maintainer là thứ khan hiếm nhất. Mọi lời khuyên trong bài này đều xuất phát từ đó.

### 2.2. Giấy phép, CLA và DCO

**Giấy phép** (license) quyết định người khác được làm gì với code:

| Loại | Ví dụ | Ý chính |
|---|---|---|
| Dễ dãi (permissive) | MIT, Apache-2.0 | Dùng, sửa, bán đều được; giữ thông báo bản quyền. Apache-2.0 có thêm điều khoản về bằng sáng chế |
| Copyleft | GPL | Phân phối phần mềm dựa trên code GPL thì phần đó cũng phải mở theo GPL |

Khi đóng góp, code của bạn sẽ được phát hành theo giấy phép của dự án. Một số dự án yêu cầu thêm:
- **CLA** (Contributor License Agreement): bạn ký một thỏa thuận (thường qua một bot trên PR) cho phép dự án dùng đóng góp của bạn.
- **DCO** (Developer Certificate of Origin): bạn xác nhận mình có quyền gửi code đó, bằng cách thêm dòng `Signed-off-by:` vào mỗi commit. `git commit -s` tự thêm dòng này.

Không ký CLA hoặc thiếu `Signed-off-by` thì PR sẽ bị bot chặn, dù code đúng.

---

## 3. Tìm và đánh giá một issue

### 3.1. Tìm ở đâu

1. **Thư viện bạn đang dùng.** Với TicketHub: picocli, JUnit, AssertJ, Spotless, google-java-format, Checkstyle, Maven plugin. Bạn đã có ngữ cảnh: biết thư viện làm gì, có thể đã gặp chỗ khó hiểu trong tài liệu của nó.
2. **Nhãn dành cho người mới.** GitHub có sẵn hai nhãn mặc định `good first issue` và `help wanted`. Nhiều dự án dùng thêm `documentation`, `beginner`... Tìm trên GitHub, ví dụ:
   ```
   is:issue is:open label:"good first issue" language:Java
   ```
   Nhiều repo còn có trang `https://github.com/<chủ>/<dự-án>/contribute` liệt kê các issue cho người mới.
3. **Chính trải nghiệm của bạn.** Khi dùng một thư viện mà tài liệu sai, ví dụ không chạy được, hay thông báo lỗi khó hiểu: đó là đóng góp đầu tiên tốt nhất, vì bạn **là người dùng thật vừa vấp phải nó**.

### 3.2. Dự án có còn sống không?

Trước khi đầu tư thời gian, kiểm tra năm tín hiệu:

| Tín hiệu | Xem ở đâu | Tốt | Đáng lo |
|---|---|---|---|
| Commit gần đây | Tab commits của nhánh chính | Trong vài tuần gần đây | Không có gì trong 1 năm |
| PR được phản hồi | Tab pull requests, PR đã đóng | Maintainer trả lời trong vài ngày đến vài tuần | Hàng chục PR mở không ai trả lời |
| Issue được phân loại | Tab issues | Có nhãn, có người hỏi thêm thông tin | Issue mới không ai đụng tới |
| Có CONTRIBUTING | Gốc repo hoặc `.github/` | Có, rõ ràng | Không có (không phải lúc nào cũng xấu, nhưng khó hơn) |
| PR của người lạ được merge | PR đã merge | Có người ngoài nhóm lõi được merge | Chỉ thành viên lõi |

### 3.3. Issue này có sẵn sàng không?

Một issue `good first issue` vẫn có thể là bẫy. Đọc **toàn bộ** cuộc thảo luận và kiểm tra:

- [ ] **Đã có người nhận chưa?** Có ai viết "I'll work on this" gần đây không? Có PR liên kết không?
- [ ] **Hướng giải quyết đã thống nhất chưa?** Maintainer đã nói muốn sửa thế nào, hay vẫn đang tranh luận?
- [ ] **Tái hiện được không?** Với bug: bạn chạy được và thấy lỗi trên máy mình chưa?
- [ ] **Phạm vi có vừa sức không?** Đọc code liên quan 30 phút; nếu vẫn không biết bắt đầu từ đâu, chọn issue khác.
- [ ] **Có cũ quá không?** Issue mở từ 3 năm trước, code đã thay đổi nhiều, có thể không còn đúng.

Nếu có người nhận từ lâu mà không có tiến triển, hỏi lịch sự: *"Is anyone still working on this? If not, I'd be happy to take it."* (Có ai còn làm issue này không? Nếu không, tôi xin nhận.)

---

## 4. Đọc CONTRIBUTING trước khi code

`CONTRIBUTING.md` là hợp đồng của dự án với người đóng góp. Đọc và ghi ra những điều sau **trước khi** tạo nhánh:

| Cần tìm | Vì sao | Ở TicketHub tương ứng là |
|---|---|---|
| Lệnh build và test | Bạn phải chạy được trước khi sửa | `./mvnw verify` |
| Định dạng code (formatter) | PR sai format bị CI chặn hoặc bị nhắc | Spotless + google-java-format: `./mvnw spotless:apply` |
| Quy ước commit, tiêu đề PR | Nhiều dự án dùng để sinh changelog | Conventional Commits (ADR-0001) |
| Nhánh đích | `main` hay `develop`? | `main` |
| Có phải mở issue trước không | Nhiều dự án bắt buộc với thay đổi lớn | Mỗi story là một issue |
| CLA hay DCO | Bot sẽ chặn nếu thiếu | (chưa có) |
| Có cần cập nhật CHANGELOG, tài liệu, test | Thiếu là bị yêu cầu sửa | DoD trong backlog |
| Code of Conduct | Quy tắc ứng xử, cách báo cáo vi phạm | (chưa có) |

Để ý cột cuối: khi làm DOC-02, bạn đang viết đúng loại tài liệu này cho TicketHub. Đọc CONTRIBUTING của vài dự án lớn là cách học viết DOC-02 tốt nhất.

---

## 5. Quy trình PR từng bước

### 5.1. Hai remote: `origin` và `upstream`

Bạn không có quyền push vào repo gốc. Vì vậy bạn **fork** (tạo bản sao repo dưới tài khoản của mình trên GitHub), push lên fork, rồi mở PR từ fork vào repo gốc.

```
   GitHub                                        Máy bạn
  ┌──────────────────────┐   PR        ┌──────────────────────┐
  │ upstream (repo gốc)  │ ◄────────── │ origin (fork của bạn) │
  │  chủ/dự-án           │             │  bạn/dự-án           │
  └──────────┬───────────┘             └──────────▲───────────┘
             │ git fetch upstream                 │ git push origin
             ▼                                    │
          ┌───────────────────────────────────────┴──┐
          │ bản clone trên máy: remote origin + upstream │
          └──────────────────────────────────────────┘
```

### 5.2. Các bước, kèm trạng thái sau mỗi bước

**Bước 1: fork trên GitHub, clone fork về, thêm remote `upstream`.**

```bash
git clone https://github.com/<bạn>/<dự-án>.git
cd <dự-án>
git remote add upstream https://github.com/<chủ>/<dự-án>.git
git fetch upstream
git remote -v
```

Sau bước này: `git remote -v` liệt kê hai remote, `origin` (fork của bạn) và `upstream` (repo gốc), mỗi cái có một dòng `(fetch)` và một dòng `(push)`.

**Bước 2: chạy build và test của dự án trước khi sửa gì.** Nếu build hỏng ngay từ đầu, bạn cần biết điều đó trước, nếu không bạn sẽ tưởng mình làm hỏng.

**Bước 3: tạo nhánh từ code mới nhất của upstream.**

```bash
git switch -c docs/fix-readme-typo upstream/main --no-track
```

Tạo nhánh từ `upstream/main` (không phải từ `main` trên fork, vì fork có thể đã cũ). `--no-track` để nhánh không tự theo dõi `upstream/main`; ở bước 5 ta sẽ cho nó theo dõi nhánh trên fork.

```
upstream/main:  A ── B
                      \
docs/fix-readme-typo:  (chưa có commit mới, đang đứng ở B)
```

**Bước 4: sửa, chạy lại build và test, commit theo quy ước của dự án.**

```bash
git commit -am "docs: fix typo in README"
```

```
upstream/main:  A ── B
                      \
docs/fix-readme-typo:  C      ← commit của bạn
```

**Bước 5: push lên fork, mở PR.**

```bash
git push -u origin docs/fix-readme-typo
```

Trên GitHub, mở PR từ `bạn/dự-án:docs/fix-readme-typo` vào `chủ/dự-án:main`. Viết mô tả theo [G10.01](01-viet-tai-lieu.md): thay đổi gì, vì sao, cách kiểm tra, link issue (`Fixes #123` nếu dự án dùng cú pháp đó).

**Bước 6: upstream đi tiếp trong lúc chờ review.** Maintainer merge PR của người khác, upstream có commit D:

```
upstream/main:  A ── B ── D
                      \
docs/fix-readme-typo:  C
```

Nếu dự án yêu cầu nhánh cập nhật, rebase lên upstream mới nhất:

```bash
git fetch upstream
git rebase upstream/main
git push --force-with-lease
```

```
upstream/main:  A ── B ── D
                           \
docs/fix-readme-typo:       C'    ← C được "chép" lên trên D
```

Vì rebase **viết lại** lịch sử nhánh (C thành C', một commit mới), push thường sẽ bị từ chối; phải force push. Dùng `--force-with-lease` thay cho `--force`: nó chỉ ghi đè nếu nhánh trên fork **vẫn đúng như lần cuối bạn thấy**, nên không vô tình xóa commit ai đó (hoặc chính bạn từ máy khác) vừa đẩy lên. Một số dự án lại **không muốn** force push trong lúc review vì làm mất dấu các bình luận; CONTRIBUTING thường nói rõ điều này.

**Bước 7: sửa theo review.** Thêm commit mới (hoặc amend, tùy dự án), push, trả lời từng bình luận ("Done, thanks!" hoặc giải thích nếu bạn có lý do làm khác). Đừng tự bấm "Resolve conversation" cho bình luận của người khác nếu dự án không có thói quen đó; để người hỏi xác nhận.

**Bước 8: sau khi merge**, xóa nhánh, cập nhật `main` trên máy từ upstream.

> ✅ **Tự kiểm tra 5:** vì sao tạo nhánh từ `upstream/main` thay vì từ `main` của fork? Vì sao `--force-with-lease` an toàn hơn `--force`?
> <details><summary>Đáp án</summary>(1) `main` của fork chỉ cập nhật khi bạn tự đồng bộ, nên thường cũ hơn upstream; tạo nhánh từ đó thì PR có thể xung đột hoặc dựa trên code đã thay đổi. `upstream/main` sau `git fetch upstream` là bản mới nhất. (2) `--force` ghi đè nhánh trên remote bất kể trên đó đang có gì. `--force-with-lease` kiểm tra nhánh trên remote vẫn trỏ đúng commit mà máy bạn biết lần cuối; nếu ai đó đã đẩy thêm commit, lệnh bị từ chối thay vì xóa mất commit đó.</details>

---

## 6. Etiquette: giao tiếp với maintainer

Open source chủ yếu dùng tiếng Anh. Không cần văn hoa; cần **rõ và lịch sự**. Mỗi mẫu dưới đây có bản tệ và bản tốt.

### 6.1. Xin nhận issue

❌ *"Assign me."* (rồi biến mất ba tháng)

✅ *"Hi! I'd like to work on this. My plan is to add a null check in `parseOption` and a test for the empty-string case. Does that sound right? I expect to open a PR within a week."*

(Chào, tôi muốn làm issue này. Dự định của tôi là thêm kiểm tra null ở `parseOption` và một test cho chuỗi rỗng. Hướng đó có ổn không? Tôi dự kiến mở PR trong một tuần.)

Bản tốt nêu **hướng làm** (để maintainer sửa sớm nếu sai) và **mốc thời gian**. Nếu không làm được nữa, quay lại nói một câu để người khác nhận.

### 6.2. Báo bug

Một báo cáo bug tốt có: phiên bản, môi trường, **ví dụ tối thiểu tái hiện được** (minimal reproducible example: đoạn code ngắn nhất vẫn gây lỗi), kết quả mong đợi, kết quả thực tế.

❌ *"Your library doesn't work with Java 25. Please fix."*

✅
````markdown
**Version:** 4.x.y, Java 25 (Temurin), Maven 3.9
**Steps to reproduce:**
```java
// 10 dòng code tối thiểu gây lỗi
```
**Expected:** prints `Hello`
**Actual:** `NullPointerException` at `Foo.bar(Foo.java:42)` (full stack trace below)
**Notes:** works on Java 21 with the same code.
````

Bước "rút gọn thành ví dụ tối thiểu" thường giúp bạn tự tìm ra nguyên nhân, hoặc phát hiện lỗi nằm ở code của mình.

### 6.3. Phản hồi review

❌ *"It works on my machine, I don't see why I should change it."*

✅ *"Good point, I hadn't considered the empty list case. Fixed in the latest commit and added a test."*

✅ (khi bạn có lý do khác) *"I kept `ArrayList` here because the list is built once and then only read by index. Happy to change it if you prefer consistency with the rest of the codebase."*

Bất đồng là bình thường; lý do kỹ thuật kèm thái độ mở là đủ. Cuối cùng, maintainer là người chịu trách nhiệm lâu dài cho code đó, nên ý họ thường là quyết định cuối.

### 6.4. Kiên nhẫn đúng mức

- Maintainer có thể mất vài ngày đến vài tuần mới review. Đợi ít nhất **một đến hai tuần** rồi mới nhắc nhẹ: *"Friendly ping: is there anything I can do to help move this forward?"*
- Không bình luận "+1" hay "any update?" lên issue: nó gửi thông báo cho mọi người theo dõi mà không thêm thông tin. Dùng nút cảm xúc (reaction) để bày tỏ quan tâm.
- PR bị từ chối là chuyện bình thường. Đọc lý do, cảm ơn, rút kinh nghiệm.

### 6.5. Đóng góp không chỉ là code

Với người đang học, nhiều đóng góp **giá trị hơn** code:
- Sửa tài liệu sai, thêm ví dụ chạy được cho chỗ bạn từng vấp.
- Tái hiện một bug cũ trên phiên bản mới và báo kết quả ("still reproducible on 4.x.y" hoặc "can no longer reproduce").
- Rút gọn một báo cáo bug của người khác thành ví dụ tối thiểu.
- Trả lời câu hỏi của người dùng khác mà bạn biết câu trả lời.

---

## 7. Viết blog kỹ thuật từ TicketHub

### 7.1. Vì sao viết?

- **Học sâu hơn** (kỹ thuật Feynman): khi phải giải thích bằng chữ cho người lạ, mọi chỗ bạn hiểu mơ hồ sẽ lộ ra.
- **Bằng chứng công khai**: nhà tuyển dụng đọc một bài viết tốt sẽ thấy cách bạn suy nghĩ, rõ hơn danh sách công nghệ trong CV.
- **Giúp người khác**: bài viết về đúng lỗi bạn từng mất một ngày để sửa có thể tiết kiệm cho ai đó một ngày.

### 7.2. Chọn đề: một bài học cụ thể, không phải một chủ đề rộng

| Đề rộng (khó viết hay) | Đề cụ thể (dễ viết hay) |
|---|---|
| "Concurrency trong Java" | "Tái hiện bán trùng ghế bằng 100 thread, và vì sao `ConcurrentHashMap` không cứu được" |
| "Heap là gì" | "Vì sao hệ thống bán vé dùng min-heap để trả ghế hết hạn, và cái bẫy khi xóa ở giữa" |
| "Git workflow" | "Một người làm mà vẫn dùng PR và squash merge: được gì, mất gì" |

Đề cụ thể có sẵn **câu chuyện** (vấn đề thật trong TicketHub), **ví dụ** (code của bạn), và **kết luận** (điều bạn học được).

### 7.3. Cấu trúc một bài

```
1. Mở bài: vấn đề, trong 3–4 câu         ← người đọc quyết định đọc tiếp hay không ở đây
2. Bối cảnh: hệ thống của bạn, vừa đủ để hiểu
3. Cách ngây thơ và vì sao nó hỏng       ← có code và kết quả chạy thật
4. Giải pháp, từng bước
5. Số đo: trước và sau, kèm điều kiện đo
6. Đánh đổi và giới hạn: khi nào giải pháp này không hợp
7. Kết: 2–3 điều mang về
```

Đây chính là khung "vấn đề → cách ngây thơ → vì sao hỏng → giải pháp → cái giá" mà bộ bài học này dùng. Bạn đã đọc hàng chục bài theo khung đó; giờ đến lượt bạn viết.

### 7.4. Viết lại đoạn mở bài

❌
> *Hôm nay mình sẽ viết về concurrency trong Java. Concurrency là một chủ đề rất quan trọng và cũng rất khó. Có nhiều khái niệm như thread, lock, race condition... Trong bài này mình sẽ giới thiệu một số khái niệm đó.*

Bốn câu, không có thông tin nào mà người đọc chưa biết, không có lý do để đọc tiếp.

✅
> *100 khách cùng bấm giữ ghế A1 trong cùng một khoảnh khắc. Hệ thống phải cho đúng một người thành công. Bản đầu tiên của mình dùng `ConcurrentHashMap` và mình tưởng thế là an toàn. Chạy thử 200 lần, có lần **3 người** cùng giữ được A1. Bài này kể lại vì sao, và hai dòng code đã sửa nó.*

Câu đầu là tình huống cụ thể; câu thứ ba là niềm tin sai mà nhiều người cũng có; câu thứ tư là **con số thật** gây bất ngờ; câu cuối hứa hẹn điều người đọc sẽ nhận được.

### 7.5. Quy tắc trung thực

- **Code chạy được**: ví dụ tối thiểu, chép ra là chạy, đã chạy thử đúng như trong bài.
- **Số liệu có điều kiện đo**: phiên bản JDK, số nhân CPU, số luồng, số lần lặp. Không có điều kiện đo thì con số vô nghĩa. Với kết quả không tất định (race condition), nói rõ đó là kết quả của các lần bạn chạy, không phải hằng số.
- **Không phóng đại**: "nhanh hơn 3 lần trên máy mình với 100 luồng" chứ không phải "nhanh hơn 3 lần".
- **Ghi nguồn** cho ý tưởng, hình, đoạn trích.
- **Không lộ** secret, dữ liệu thật, hay thông tin nội bộ của nơi làm việc.

### 7.6. Checklist trước khi đăng

- [ ] Đọc to đoạn mở bài: một người lạ có muốn đọc tiếp không?
- [ ] Mọi đoạn code đã chạy lại từ một thư mục sạch.
- [ ] Mọi thuật ngữ được giải thích ở lần đầu xuất hiện.
- [ ] Có ít nhất một sơ đồ hoặc bảng cho phần khó nhất.
- [ ] Có phần "giới hạn": khi nào cách này không hợp.
- [ ] Nhờ một người đọc thử và hỏi họ: "Đoạn nào bạn phải đọc lại hai lần?"

Nơi đăng: blog cá nhân (ví dụ GitHub Pages), dev.to, Viblo (cộng đồng kỹ thuật tiếng Việt), Medium. Chọn nơi bạn thấy người đọc mục tiêu của mình đang đọc.

---

## 8. Mentoring: dạy và được dạy

### 8.1. Khi được mentor

- **Đến với câu hỏi cụ thể** và những gì đã thử (cấu trúc năm phần trong [G10.02](02-giao-tiep.md)).
- **Hỏi cách nghĩ, không chỉ đáp án**: *"Khi gặp lỗi này, anh nhìn vào đâu đầu tiên?"* Đáp án giải quyết một lỗi; cách nghĩ giải quyết cả loại lỗi.
- **Nhận phản hồi không phòng thủ**: ghi lại, hỏi để hiểu, rồi hành động. Buổi sau báo lại đã làm gì với phản hồi lần trước.
- Mentor không nhất thiết lâu năm hơn bạn nhiều: một người bạn giỏi Git hơn bạn là mentor về Git.

### 8.2. Khi mentor người khác: hỏi trước khi chỉ

Một người bạn đang làm SEAT-03 nhờ bạn xem vì sao `expireHolds` trả về sai thứ tự.

❌ **Phiên bản tệ:**
> **Bạn:** Đưa máy đây. *(gõ 2 phút)* Đấy, comparator so sai trường, mình sửa rồi.

Lỗi được sửa trong 2 phút. Người bạn học được: "khi kẹt thì đưa máy cho người khác".

✅ **Phiên bản tốt:**
> **Bạn:** Bạn mong đợi thứ tự nào, và thực tế ra thứ tự nào?
> **Người học:** Mong h2 (hết hạn phút 5) ra trước h1 (phút 10), nhưng h1 ra trước.
> **Bạn:** Heap quyết định "ai ra trước" dựa vào cái gì?
> **Người học:** Dựa vào comparator... À, để mình xem comparator. *(đọc)* Mình đang so theo `createdAt`!
> **Bạn:** Vậy test nào sẽ bắt được lỗi này nếu nó quay lại?

Mất 10 phút thay vì 2, nhưng người học **tự tìm ra**, và câu hỏi cuối biến lỗi thành một test. Ba nguyên tắc:
- **Hỏi trước khi chỉ.** Dẫn dắt bằng câu hỏi để người học tự đi đến chỗ lỗi.
- **Để người học tự gõ phím.** Bạn chỉ nói, họ làm.
- **Khen cụ thể**: *"Cách bạn tách `isExpired` ra một method làm test biên gọn hẳn"* có ích hơn *"code tốt đấy"*.

### 8.3. Học bằng cách dạy

Kỹ thuật **Feynman**: giải thích một khái niệm bằng lời đơn giản cho một người mới. Chỗ nào bạn phải nói "ờ thì nó cứ thế" là chỗ bạn chưa hiểu. Quay lại tài liệu, học lại đúng chỗ đó, rồi giải thích lại. Mỗi bài trong bộ này đều kết thúc bằng một câu hỏi Feynman vì lý do này.

---

## 9. Portfolio: biến TicketHub thành câu chuyện

Nhà tuyển dụng thường chỉ dành vài phút cho repo của bạn. Giúp họ thấy giá trị nhanh:

| Thứ họ nhìn | Điều nó cho thấy |
|---|---|
| README: vấn đề, kiến trúc, cách chạy, **điều đã đo được** | Bạn biết mình làm gì và vì sao |
| ADR với phương án bị loại | Bạn cân nhắc đánh đổi ([G10.03](03-trade-off-tech-debt.md)) |
| Lịch sử PR: mô tả rõ, CI xanh, PR nhỏ | Bạn làm việc như một kỹ sư trong nhóm |
| Số liệu có điều kiện đo | Bạn không thổi phồng |
| Postmortem (M9) | Bạn học từ sự cố một cách trưởng thành |
| Một bài blog | Bạn giải thích được cho người khác |

Và chuẩn bị **kể** về dự án trong 2 phút, rồi trả lời "vì sao" cho từng quyết định. Đây là lúc việc tự viết phần lõi (thay vì để AI viết, [G10.04](04-ai-coding-tools.md)) được đền đáp.

---

## 10. Luyện tập

### Bài 1: Mô phỏng toàn bộ quy trình PR trên máy (45 phút)

Bạn không cần GitHub để luyện quy trình fork/PR. Dùng các repo "bare" (repo không có thư mục làm việc, giống repo trên server) trong một thư mục nháp **ngoài repo TicketHub**:

```bash
mkdir oss-practice && cd oss-practice

# "Server": repo gốc, và maintainer tạo commit đầu tiên
git init --bare -b main upstream.git
git clone upstream.git maintainer
cd maintainer
printf "# MiniLib\nSmall libary for seat codes.\n" > README.md
git add README.md
git commit -m "chore: init"
git push origin main
cd ..

# "Fork": bản sao repo gốc dưới tên bạn
git clone --bare upstream.git fork.git

# Máy bạn: clone fork, thêm upstream
git clone fork.git me
cd me
git remote add upstream ../upstream.git
git fetch upstream
git switch -c docs/fix-readme-typo upstream/main --no-track
```

Tiếp tục tự làm:
1. Sửa lỗi chính tả `libary` → `library` trong `README.md`, commit với message `docs: fix typo in README`, push lên `origin` với `-u`.
2. Đóng vai maintainer: trong thư mục `maintainer`, thêm một file `LICENSE` bất kỳ, commit, push lên `origin main` (tức `upstream.git`).
3. Quay lại `me`: cập nhật nhánh của bạn lên upstream mới nhất bằng rebase, rồi push lên fork.

**Kết quả mong đợi:**
- Bước 1: `git status -sb` hiện `## docs/fix-readme-typo...origin/docs/fix-readme-typo`.
- Bước 3: `git push` thường **bị từ chối** (non-fast-forward); `git push --force-with-lease` thành công và in dòng có `(forced update)`.
- `git log --oneline --graph --all` cho thấy commit của bạn nằm **trên** commit LICENSE của maintainer, lịch sử thẳng.

<details>
<summary>🔑 Lời giải</summary>

```bash
# 1. Trong thư mục me
sed -i 's/libary/library/' README.md        # hoặc sửa bằng editor
git commit -am "docs: fix typo in README"
git push -u origin docs/fix-readme-typo

# 2. Trong thư mục maintainer
cd ../maintainer
echo "MIT License" > LICENSE
git add LICENSE
git commit -m "chore: add license"
git push origin main

# 3. Quay lại me
cd ../me
git fetch upstream
git rebase upstream/main
git push                       # bị từ chối: lịch sử nhánh đã bị viết lại
git push --force-with-lease    # thành công
git log --oneline --graph --all
```

Vì sao `git push` thường bị từ chối ở bước 3? Sau rebase, commit của bạn có mã băm mới (C'), và nhánh trên `origin` vẫn trỏ commit cũ C. Đẩy C' lên mà không xóa C là không thể (C' không phải "con cháu" của C), nên Git đòi force.

Lời từ chối kèm gợi ý (hint) "use 'git pull' before pushing again". **Đừng làm theo gợi ý đó ở đây**: `git pull` sẽ gộp commit cũ C vào lại nhánh, và PR của bạn chứa cả C lẫn C'. Gợi ý này dành cho trường hợp người khác đẩy commit mới, không phải trường hợp chính bạn vừa rebase.

Thử thêm: clone `fork.git` ra một thư mục khác (ví dụ `other`), chuyển sang nhánh `docs/fix-readme-typo`, commit thêm và push. Sau đó, ở `me` (đừng `git fetch origin`), cho maintainer đẩy thêm một commit, rebase lại rồi `git push --force-with-lease`. Lệnh bị từ chối với dòng `! [rejected] ... (stale info)`, bảo vệ commit vừa đẩy từ `other`. Còn `--force` sẽ xóa mất nó mà không báo gì. Đó là lý do dùng `--force-with-lease`.

</details>

### Bài 2: Tìm và đánh giá ba issue (1 giờ)

Chọn một thư viện TicketHub đang dùng (picocli, JUnit, AssertJ, Spotless, Checkstyle). Tìm ba issue có nhãn dành cho người mới. Với mỗi issue, điền bảng:

| Issue | Dự án còn sống? (5 tín hiệu ở 3.2) | Đã có người nhận? | Hướng đã thống nhất? | Tái hiện được? | Quyết định |
|---|---|---|---|---|---|

**Kết quả mong đợi:** ít nhất một issue bạn **loại** và nói được lý do (đã có người nhận, issue quá cũ, chưa thống nhất hướng...). Biết loại issue cũng quan trọng như biết chọn.

### Bài 3: Viết lại bình luận và báo cáo bug (20 phút)

Viết lại hai đoạn sau bằng tiếng Anh, theo mẫu ở mục 6:

1. Bình luận trên issue: *"me"*
2. Báo bug: *"Spotless crashes when I run it, please fix asap!!!"*

<details>
<summary>🔑 Lời giải mẫu</summary>

1. *"Hi, I'd like to work on this. I'm thinking of updating the example in the README so it matches the current API, and adding a short note about the default value. Does that sound good? I can open a PR this week."*
2. Một khung tốt (điền thông tin thật của bạn):
   ```
   **Versions:** spotless-maven-plugin x.y.z, google-java-format a.b.c, JDK 25, OS ...
   **Steps to reproduce:** minimal project (link or files below), run `./mvnw spotless:check`
   **Expected:** check passes / reports formatting violations
   **Actual:** build fails with <exception name> (full stack trace attached)
   **What I tried:** same project on JDK 21 works; removing file X makes the error disappear
   ```
   Bỏ "asap" và dấu chấm than: maintainer không nợ bạn thời hạn nào. Thông tin đầy đủ mới là thứ làm bug được sửa nhanh.

</details>

### Bài 4: Dàn ý và đoạn mở bài cho một bài blog (1 buổi)

Chọn **một** story bạn đã làm xong (ví dụ SEAT-03 hoặc CONC-01). Viết:
1. Ba tiêu đề ứng viên, chọn một.
2. Dàn ý theo bảy phần ở mục 7.3, mỗi phần 1–2 dòng.
3. Đoạn mở bài hoàn chỉnh (3–5 câu) có một con số hoặc kết quả thật.

**Checklist tự đối chiếu:** đề cụ thể (có tên tình huống TicketHub); phần 3 có code và kết quả **chạy thật**; phần 5 ghi điều kiện đo; phần 6 có ít nhất một giới hạn.

### Bài 5: Feynman (15 phút)

Giải thích "race condition khi giữ ghế" trong đúng **5 câu** cho một người không học lập trình. Ghi âm hoặc viết ra. Nếu phải dùng từ "thread" hay "lock", bạn chưa đơn giản hóa đủ.

<details>
<summary>🔑 Lời giải mẫu</summary>

"Hai người cùng bấm mua ghế A1 gần như cùng một lúc. Hệ thống kiểm tra cho người thứ nhất: ghế còn trống. Trước khi kịp ghi 'đã có người giữ', hệ thống kiểm tra cho người thứ hai: vẫn còn trống. Thế là cả hai đều được báo giữ ghế thành công cho cùng một chỗ ngồi. Cách sửa là gộp bước 'kiểm tra' và bước 'ghi' thành một bước duy nhất mà không ai chen vào giữa được."

</details>

---

## 11. Áp dụng vào TicketHub

### 11.1. DOC-02: làm TicketHub thân thiện với người đóng góp

Bạn vừa đọc CONTRIBUTING của người khác với con mắt người mới. Áp ngược lại cho DOC-02:
- Bảng ở mục 4 chính là danh sách những gì CONTRIBUTING của TicketHub nên trả lời.
- Thêm một đoạn "Lần đầu đóng góp": clone, bật hook (`git config core.hooksPath .githooks`), chạy `./mvnw verify`, chọn issue có nhãn `good first issue`.
- Template issue `bug.yml` đã có sẵn; kiểm tra xem nó có hỏi đủ thông tin như mục 6.2 không.

### 11.2. Nhãn cho người mới

Khi tạo issue cho các việc nhỏ, rõ phạm vi (sửa tài liệu, thêm test biên, thêm ví dụ vào README), gắn nhãn `good first issue`. Viết mô tả đủ để một người lạ làm được: file nào, kết quả mong đợi, cách kiểm tra. Đây cũng là bài luyện viết issue tốt.

### 11.3. Giấy phép

Backlog INF-01 có ghi "chọn license". Nếu repo của bạn chưa có file `LICENSE` và bạn muốn người khác được dùng hoặc đóng góp, chọn một giấy phép (MIT là lựa chọn phổ biến cho dự án học tập) và ghi lý do trong PR. Không có giấy phép thì về mặt pháp lý, người khác không có quyền dùng code của bạn, dù repo công khai.

### 11.4. M9: blog, slide, portfolio

Mốc M9 yêu cầu "postmortem, blog/slide, portfolio". Đừng đợi đến M9 mới bắt đầu: sau mỗi story khó, ghi **ba dòng** vào một file ghi chú cá nhân: vấn đề, điều bất ngờ, con số đo được. Đến M9, bạn có sẵn nguyên liệu cho cả chục bài viết.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| PR lớn cho dự án lạ, không hỏi trước | Tốn thời gian review mà không ai yêu cầu | Mở hoặc bình luận issue trước, nêu hướng làm |
| Bỏ qua CONTRIBUTING | PR sai format, sai quy ước, thiếu CLA/DCO bị chặn | Đọc và ghi ra yêu cầu trước khi code |
| Nhận issue rồi biến mất | Chặn người khác làm | Nêu mốc thời gian; không làm nữa thì báo |
| PR rác để lấy thành tích | Maintainer nhận ra, uy tín của bạn giảm | Đóng góp nhỏ nhưng có giá trị thật |
| Tạo nhánh từ `main` cũ của fork | Xung đột, dựa trên code đã thay đổi | `git fetch upstream`, tạo nhánh từ `upstream/main` |
| `git push --force` sau rebase | Có thể xóa commit người khác vừa đẩy | `--force-with-lease`, và chỉ khi dự án chấp nhận |
| Bình luận "+1", "any update?" | Gây nhiễu cho mọi người theo dõi | Reaction; nhắc nhẹ sau 1–2 tuần |
| Báo bug không có ví dụ tái hiện | Maintainer không tái hiện được, issue bị bỏ | Ví dụ tối thiểu, phiên bản, mong đợi và thực tế |
| Blog đề rộng, mở bài chung chung | Không ai đọc quá đoạn đầu | Đề cụ thể, mở bằng tình huống và con số thật |
| Mentor bằng cách làm hộ | Người học không học được gì | Hỏi trước khi chỉ, để họ tự gõ |

---

## 13. Câu hỏi phỏng vấn (hành vi)

<details>
<summary><b>Q1.</b> Bạn đã từng đóng góp cho open source chưa? Kể về đóng góp đó.</summary>

Dùng STAR ([G10.02](02-giao-tiep.md)). Điều người phỏng vấn tìm không phải độ lớn của đóng góp, mà là **quy trình**: bạn tìm issue thế nào, đọc CONTRIBUTING và làm theo, giao tiếp với maintainer, xử lý review ra sao. Một PR sửa tài liệu được merge, kể rõ ràng, tốt hơn một PR lớn bị đóng. Nếu chưa có, nói thật và kể quy trình bạn đã chuẩn bị (Bài 1, Bài 2), kèm kế hoạch cụ thể.

</details>

<details>
<summary><b>Q2.</b> Bạn sẽ hướng dẫn một thành viên mới vào nhóm như thế nào?</summary>

Chuẩn bị trước: tài liệu onboarding chạy được (README, CONTRIBUTING), một issue nhỏ để có PR đầu tiên trong tuần đầu. Khi làm cùng: hỏi trước khi chỉ, để họ tự gõ, review có giải thích vì sao và chỉ tài liệu đọc thêm. Thu phản hồi: mọi chỗ họ vấp là chỗ tài liệu cần sửa, và nhờ họ sửa luôn (đó là PR đầu tiên tốt nhất).

</details>

<details>
<summary><b>Q3.</b> Kể về một lần bạn giải thích một khái niệm kỹ thuật khó cho người khác.</summary>

Cấu trúc tốt: người nghe là ai và đã biết gì; bạn chọn ví dụ đời thường nào (ví dụ "sếp về hưu trước nhân viên" cho heap); bạn kiểm tra họ hiểu bằng cách nào (nhờ họ giải thích lại hoặc giải một ví dụ); và bạn học được gì về chính khái niệm đó khi giải thích.

</details>

<details>
<summary><b>Q4.</b> <code>git push --force</code> và <code>git push --force-with-lease</code> khác nhau thế nào?</summary>

Cả hai ghi đè nhánh trên remote khi lịch sử không còn nối tiếp (ví dụ sau rebase). `--force` ghi đè bất kể remote đang có gì. `--force-with-lease` chỉ ghi đè nếu nhánh trên remote vẫn trỏ đúng commit mà máy bạn biết lần cuối (theo remote-tracking branch); nếu có ai đó đã đẩy thêm, lệnh bị từ chối. Vì vậy nó an toàn hơn khi cập nhật nhánh PR sau rebase.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt

- Thời gian của maintainer là thứ khan hiếm nhất; PR tốt là PR **giảm chi phí** cho họ: nhỏ, đúng nhu cầu, đúng quy ước, dễ review.
- Chọn dự án còn sống (5 tín hiệu) và issue sẵn sàng (chưa ai nhận, hướng đã rõ, tái hiện được).
- Đọc CONTRIBUTING trước: lệnh build, format, quy ước commit, nhánh đích, CLA/DCO.
- Quy trình: fork, clone, thêm `upstream`, nhánh từ `upstream/main`, commit, push lên fork, PR; cập nhật bằng rebase và `--force-with-lease`.
- Etiquette: xin nhận kèm hướng và mốc thời gian; báo bug có ví dụ tối thiểu; phản hồi review có lý do; kiên nhẫn 1–2 tuần.
- Blog: đề cụ thể, mở bằng tình huống và con số thật, code chạy được, số liệu có điều kiện đo, có phần giới hạn.
- Mentoring: hỏi trước khi chỉ, để người học tự gõ, khen cụ thể. Dạy lại là cách học sâu nhất.

### 14.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Hai nhãn mặc định của GitHub cho người mới? | `good first issue`, `help wanted` |
| `origin` và `upstream` khác nhau thế nào? | `origin`: fork của bạn (push được); `upstream`: repo gốc (chỉ fetch) |
| Tạo nhánh PR từ đâu? | `upstream/main` sau `git fetch upstream` |
| DCO yêu cầu gì? Lệnh nào? | Dòng `Signed-off-by:` trong commit; `git commit -s` |
| Vì sao `--force-with-lease`? | Không ghi đè commit người khác vừa đẩy |
| Báo bug cần những gì? | Phiên bản, ví dụ tối thiểu, mong đợi, thực tế |
| Bảy phần của một bài blog kỹ thuật? | Mở bài, bối cảnh, cách ngây thơ, giải pháp, số đo, đánh đổi, kết |
| Nguyên tắc đầu tiên khi mentor? | Hỏi trước khi chỉ |

### 14.3. Tự giải thích (Feynman)

Giải thích cho một người bạn sắp mở PR open source đầu tiên: **"Vì sao PR refactor 40 file của tôi bị đóng, trong khi PR sửa một ví dụ trong README lại được merge ngay?"** Nếu bạn nói được ý "chi phí review của maintainer", bạn đã hiểu.

## Đọc thêm

- GitHub, *Open Source Guides*: "How to Contribute to Open Source" (opensource.guide).
- GitHub Docs: "Contributing to a project" và "About forks" (docs.github.com).
- firstcontributions trên GitHub: repo để luyện quy trình fork và PR với người thật.
- Developer Certificate of Origin (developercertificate.org): toàn văn DCO.
- Contributor Covenant (contributor-covenant.org): mẫu Code of Conduct phổ biến.
- Camille Fournier, *The Manager's Path* (O'Reilly 2017), chương 2 "Mentoring".
