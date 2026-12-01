# G1.03 — Chiến lược nhánh, Conventional Commits, Semantic Versioning

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: đọc lại ADR-0001 · Roadmap: GĐ1 "Branching strategy (GitFlow, trunk-based), Conventional Commits, SemVer"

## Vì sao cần?

Git cho bạn công cụ; **quy ước** cho bạn cách dùng chung. Không có quy ước, mỗi người đặt tên nhánh một kiểu, commit "fix", "update", "aaa", và không ai biết bản phát hành tiếp theo có làm hỏng gì không.

## 1. Chiến lược nhánh

### GitFlow
```
main     ─●────────────●─────────── (chỉ bản phát hành)
develop  ─●──●──●──●───●──●──●───── (tích hợp)
feature/x   └──●──┘
release/1.2          └──●──┘
hotfix/1.1.1  (từ main, gộp về cả main và develop)
```
- Hợp với phần mềm **phát hành theo đợt** và phải duy trì nhiều phiên bản (app desktop, thư viện).
- Nặng: nhiều nhánh sống lâu, merge hai chiều, dễ conflict.

### Trunk-based development
```
main  ─●──●──●──●──●──●──●──  (luôn ở trạng thái phát hành được)
        └●┘  └●●┘  └●┘         (nhánh ngắn: vài giờ tới 2–3 ngày)
```
- Mọi người tích hợp vào `main` **thường xuyên**.
- Tính năng chưa xong thì giấu sau **feature flag** ([G6.06](../gd6-devops/06-chien-luoc-deploy.md)).
- Đi cùng CI/CD: mỗi commit lên `main` đều có thể deploy.

| | GitFlow | Trunk-based |
|---|---|---|
| Nhánh sống lâu | `main`, `develop` (+ release) | Chỉ `main` |
| Tần suất tích hợp | Theo tính năng/đợt | Hằng ngày |
| Hợp với | Phát hành theo phiên bản | Web/SaaS, deploy liên tục |

**TicketHub chọn trunk-based với nhánh ngắn + PR + squash merge** (GitHub Flow). Lý do đầy đủ trong [ADR-0001](../../adr/0001-branching-strategy.md). Đọc ADR này như một bài tập: nó là ví dụ thật của việc **so sánh lựa chọn và ghi lại quyết định** ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)).

### Quy ước tên nhánh TicketHub
```
<type>/<STORY-ID>-<mô-tả-ngắn>
feat/SEAT-03-hold-seat-ttl
fix/SEAT-04-double-confirm
docs/LEARN-01-lesson-pack
```
Hook `.githooks/pre-push` chặn push nhánh sai tên.

## 2. Conventional Commits

```
<type>(<scope>): <mô tả>

[thân: VÌ SAO thay đổi]

[footer: Refs #12, BREAKING CHANGE: ...]
```

| type | Khi nào | Ảnh hưởng phiên bản |
|---|---|---|
| `feat` | Thêm tính năng cho người dùng | MINOR |
| `fix` | Sửa lỗi | PATCH |
| `perf` | Tăng hiệu năng | PATCH |
| `refactor` | Đổi cấu trúc code, không đổi hành vi | — |
| `test` | Thêm/sửa test | — |
| `docs` | Tài liệu | — |
| `build` | Maven, dependency | — |
| `ci` | Workflow CI | — |
| `style` | Format, không đổi logic | — |
| `chore` | Việc vặt khác | — |
| `revert` | Hoàn tác commit trước | tùy |
| `!` hoặc `BREAKING CHANGE:` | Phá vỡ tương thích | MAJOR |

Ví dụ tốt và chưa tốt:

| ❌ | ✅ |
|---|---|
| `update code` | `feat(seat): add seat hold with TTL` |
| `Fixed bug.` | `fix(booking): reject confirm on expired hold` |
| `feat: Added the new pricing policy for early bird customers and also refactored` | `feat(pricing): add early bird pricing policy` (refactor để commit riêng) |

Quy tắc dòng đầu trong TicketHub (script `scripts/check-commit-msg.sh` kiểm tra):
- tiếng Anh, **thể mệnh lệnh** ("add", không phải "added"),
- chữ đầu viết thường, **không dấu chấm cuối**,
- tối đa **72 ký tự**.

**Thân commit** trả lời "**vì sao**", vì "thay đổi gì" đã có trong diff.

### Vì sao quy ước này đáng giá?
- Đọc lịch sử như **changelog**.
- Máy **tự sinh CHANGELOG** và **tự tính số phiên bản** (DOC-04).
- Lọc nhanh: `git log --oneline --grep "^fix"`.

## 3. Semantic Versioning (SemVer)

```
MAJOR.MINOR.PATCH     ví dụ 2.4.1
```

| Tăng | Khi | Người dùng hiểu |
|---|---|---|
| **MAJOR** | Thay đổi **phá vỡ** tương thích | "Nâng cấp phải sửa code của tôi" |
| **MINOR** | Thêm tính năng, **tương thích ngược** | "Nâng cấp an toàn, có thêm đồ mới" |
| **PATCH** | Sửa lỗi, tương thích ngược | "Nâng cấp ngay" |

- `0.y.z`: giai đoạn đầu, API **chưa ổn định**, mọi thứ có thể đổi. TicketHub đang ở `0.1.0-SNAPSHOT`.
- `-SNAPSHOT` (quy ước Maven): bản đang phát triển, chưa phát hành.
- Tiền phát hành: `1.0.0-rc.1`.
- Phát hành = đánh **tag** `v0.1.0` trên `main`.

Từ commit đến phiên bản:
```
v0.1.0 → fix(...) + fix(...)            → v0.1.1
v0.1.1 → feat(...) + fix(...)           → v0.2.0
v1.4.2 → feat(api)!: remove v1 holds    → v2.0.0
```

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Một commit vừa `feat` vừa `refactor` | Tách hai commit |
| Dùng `feat` cho thay đổi chỉ trong test | `test` |
| Thay đổi phá vỡ mà không đánh dấu `!` | Người dùng nâng cấp và bị hỏng bất ngờ |
| Nhánh sống quá lâu "cho xong hẳn" | Chia story, dùng feature flag |

## Tóm tắt

- GitFlow cho phát hành theo đợt; trunk-based cho tích hợp liên tục. TicketHub: trunk-based + PR + squash.
- Conventional Commits: `type(scope): mô tả` → lịch sử đọc được, tự sinh changelog.
- SemVer: MAJOR phá vỡ, MINOR thêm, PATCH sửa.

## Bài tập

1. Viết commit message cho: (a) thêm lệnh `seat map`; (b) sửa lỗi in sai chữ hàng; (c) nâng picocli lên 4.7.8; (d) đổi tên lệnh `hold` thành `reserve`, làm script cũ hỏng.
2. Bản hiện tại `v0.3.2`. Từ đó có các commit `fix`, `feat`, `docs`. Phiên bản tiếp theo?
3. Đọc ADR-0001. Liệt kê 2 lý do loại GitFlow và 1 điểm trừ của lựa chọn đã chọn.

<details>
<summary>Xem đáp án</summary>

1. (a) `feat(cli): add seat map command`; (b) `fix(cli): print correct row letters`; (c) `build(deps): bump picocli to 4.7.8`; (d) `feat(cli)!: rename hold command to reserve` (kèm footer `BREAKING CHANGE: ...`).
2. `v0.4.0` (có `feat` → MINOR, PATCH về 0).
3. Loại GitFlow: quá nặng cho một người và sản phẩm chưa phát hành; mâu thuẫn với "linear history" trên `main`. Điểm trừ: commit trung gian trên nhánh bị gộp, mất chi tiết từng bước (vẫn xem được trong PR); cần kỷ luật giữ nhánh ngắn.

</details>

## Đọc thêm

- conventionalcommits.org, semver.org
- trunkbaseddevelopment.com
- Vincent Driessen, "A successful Git branching model" (bài gốc GitFlow, đọc cả ghi chú năm 2020 của tác giả)
