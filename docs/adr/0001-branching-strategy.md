# ADR-0001: Trunk-based development với nhánh ngắn hạn, PR và squash merge

- **Trạng thái:** Chấp nhận
- **Ngày:** 2026-12-01
- **Story:** INF-02 (#4)

## Bối cảnh

TicketHub hiện do **một người** phát triển, theo sprint 2 tuần, nhưng mục tiêu là luyện quy trình như một team thật. Các ràng buộc:

- Nhánh `main` đã được bảo vệ bằng ruleset `protect-main`: bắt buộc PR, bắt buộc CI `Build & verify (JDK 25)` pass, lịch sử thẳng (linear history), chặn force-push và xóa nhánh.
- Repo chỉ cho phép **squash merge** và rebase merge, không cho merge commit.
- Mỗi story trong backlog nhỏ (1–8 SP, tức vài buổi làm), mỗi story là một issue trên Project board.
- Chưa có môi trường deploy và chưa có nhu cầu duy trì nhiều phiên bản phát hành song song. Release đầu tiên (`v0.1.0`) chỉ có ở cuối M0.
- Cần lịch sử commit dễ đọc để sau này tự sinh CHANGELOG và đánh số phiên bản theo Semantic Versioning.

## Các lựa chọn đã cân nhắc

### 1. GitFlow

Nhánh `main` + `develop` dài hạn, cộng thêm `feature/*`, `release/*`, `hotfix/*`.

- (+) Phù hợp khi phải duy trì nhiều phiên bản đã phát hành và có chu kỳ release cố định.
- (−) Nhiều nhánh dài hạn, merge hai chiều (`release` → `main` và `develop`), dễ xung đột.
- (−) Quá nặng cho một người và cho sản phẩm chưa phát hành. Chính tác giả GitFlow cũng khuyên không dùng cho phần mềm phát hành liên tục.
- (−) Mâu thuẫn với "linear history" đang bật trên `main`.

### 2. Trunk-based thuần (commit thẳng lên `main`)

- (+) Đơn giản nhất, không có nhánh.
- (−) Không có PR nên không có bước tự review, CI chỉ chạy **sau khi** code đã vào `main`.
- (−) Không thể áp dụng: ruleset đang chặn push thẳng lên `main`.

### 3. Trunk-based với nhánh ngắn hạn + PR + squash merge (GitHub Flow)

`main` là nhánh duy nhất tồn tại lâu dài. Mỗi story làm trên một nhánh ngắn hạn, mở PR, CI xanh thì squash merge rồi xóa nhánh.

- (+) Mọi thay đổi đều qua CI và checklist tự review trong PR template.
- (+) Squash merge: mỗi story là **đúng một commit** trên `main`, lịch sử thẳng, dễ `git revert` nguyên một story.
- (+) Khớp với ruleset hiện có và với workflow của Project board (PR mở → Review, PR merge → Done).
- (−) Commit trung gian trên nhánh bị gộp lại, mất chi tiết từng bước (vẫn xem được trong PR).
- (−) Cần kỷ luật giữ nhánh ngắn: nhánh sống lâu sẽ lệch xa `main`.

## Quyết định

Chọn **lựa chọn 3: trunk-based với nhánh ngắn hạn, PR và squash merge**, kèm các quy ước sau.

### Quy ước nhánh

```
<type>/<STORY-ID>-<mô-tả-ngắn>
```

| Thành phần | Quy tắc | Ví dụ |
|---|---|---|
| `type` | Một trong: `feat`, `fix`, `docs`, `refactor`, `test`, `perf`, `build`, `ci`, `chore` | `feat` |
| `STORY-ID` | ID story trong backlog, viết hoa | `SEAT-03` |
| mô tả | chữ thường, nối bằng `-`, tối đa ~5 từ | `hold-seat-ttl` |

Ví dụ: `feat/SEAT-03-hold-seat-ttl`, `fix/SEAT-04-double-confirm`, `docs/INF-02-branching-adr`.

Quy tắc đi kèm:
- Mỗi nhánh chỉ phục vụ **một story**, sống tối đa **3 ngày**. Story lớn hơn thì chia nhỏ.
- Tạo nhánh từ `main` mới nhất. Cập nhật nhánh bằng `git rebase main` (không merge `main` vào nhánh).
- Nhánh tự xóa sau khi merge (đã bật trong cài đặt repo).

### Quy ước commit: Conventional Commits 1.0

```
<type>(<scope>): <mô tả>

[thân: vì sao thay đổi, không phải thay đổi gì]

[footer: Refs #<issue>, BREAKING CHANGE: ...]
```

| Thành phần | Quy tắc |
|---|---|
| `type` | `feat` (tính năng), `fix` (sửa lỗi), `docs`, `style` (format), `refactor`, `perf`, `test`, `build` (Maven, dependency), `ci`, `chore`, `revert` |
| `scope` | Tùy chọn, chữ thường, theo module: `seat`, `booking`, `event`, `domain`, `cli`, `deps`… |
| `!` | Đặt sau type/scope khi có thay đổi phá vỡ tương thích: `feat(cli)!: rename hold command` |
| mô tả | Tiếng Anh, thể mệnh lệnh, không viết hoa chữ đầu, không có dấu chấm cuối. Cả dòng đầu tối đa **72 ký tự** |

Ví dụ hợp lệ:
```
feat(seat): add seat hold with TTL
fix(booking): reject confirm on expired hold
test(seat): cover concurrent hold on same seat
docs: add ADR-0001 branching strategy
build(deps): bump picocli to 4.7.8
```

### Squash merge và tiêu đề PR

Vì `main` dùng squash merge với tiêu đề lấy từ **tiêu đề PR**, nên tiêu đề PR chính là commit cuối cùng trên `main`. Do đó:
- Tiêu đề PR **bắt buộc** theo Conventional Commits, kèm số PR do GitHub tự thêm: `feat(seat): add seat hold with TTL (#12)`.
- Thân PR có dòng `Closes #<issue>` để issue tự đóng và thẻ trên board tự chuyển sang Done.

### Cách thực thi tự động

| Ở đâu | Công cụ | Kiểm tra |
|---|---|---|
| Máy cá nhân | Git hook `.githooks/commit-msg` (bật bằng `git config core.hooksPath .githooks`) | Commit message đúng Conventional Commits |
| Máy cá nhân | Git hook `.githooks/pre-push` | Tên nhánh đúng quy ước |
| GitHub | Workflow `.github/workflows/pr-title.yml` | Tiêu đề PR đúng Conventional Commits |

Không dùng commitlint + husky như backlog gợi ý ban đầu: cả hai cần Node.js, trong khi project là Java/Maven. Một script shell dùng chung cho hook và CI là đủ, không thêm dependency.

### Phiên bản (Semantic Versioning)

`MAJOR.MINOR.PATCH`, tính từ commit kể từ lần release trước: có `!`/`BREAKING CHANGE` → tăng MAJOR (sau khi đạt 1.0.0), có `feat` → tăng MINOR, chỉ có `fix`/`perf` → tăng PATCH. Release được đánh tag `vX.Y.Z` trên `main`.

## Hệ quả

- (+) Lịch sử `main` thẳng, mỗi dòng là một story, đọc được như changelog.
- (+) Đường sẵn có để tự sinh CHANGELOG và số phiên bản ở DOC-04.
- (+) Quy trình giống phần lớn team dùng GitHub hiện nay, chuyển sang làm việc nhóm không phải đổi thói quen.
- (−) Hook nằm ở máy cá nhân, người clone repo phải tự chạy `git config core.hooksPath .githooks` một lần. CI bắt tiêu đề PR là lớp bảo vệ cuối.
- (−) Không có nhánh để chuẩn bị release dài ngày. Nếu sau này cần (ví dụ sửa lỗi cho bản cũ đã phát hành), sẽ dùng nhánh `release/x.y` tạm thời và viết ADR mới.

**Xem lại quyết định này khi:** có từ 3 người trở lên cùng làm, hoặc phải duy trì song song nhiều phiên bản đã phát hành.

## Tham khảo

- Conventional Commits 1.0.0: https://www.conventionalcommits.org/
- Semantic Versioning 2.0.0: https://semver.org/
- Trunk Based Development: https://trunkbaseddevelopment.com/
