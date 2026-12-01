# G1.01 — Git cơ bản: commit, branch, remote

> Mức: 🟢 · Đọc trong: 45 phút · Học trước: ngay · Roadmap: GĐ1 "Git: commit, branch, remote"

## Vì sao cần?

Không có Git, bạn sẽ có các thư mục `TicketHub_final`, `TicketHub_final_v2`, `TicketHub_final_THAT_SU`... và không ai biết bản nào đúng, ai sửa gì, lúc nào. Git giải quyết ba việc:
1. **Lịch sử**: mọi thay đổi đều được ghi lại, quay về được.
2. **Làm song song**: nhiều người (hoặc nhiều tính năng) cùng làm không đè lên nhau.
3. **Đồng bộ**: chia sẻ code qua GitHub.

## 1. Ba khu vực của Git

Hình dung: **chụp ảnh lưu niệm**.

```
Working directory  ──git add──►  Staging area  ──git commit──►  Repository (.git)
(sân khấu: mọi người      (những người được gọi      (bức ảnh đã chụp,
 đang đứng lung tung)       vào khung hình)            lưu vào album)
```

| Khu vực | Là gì |
|---|---|
| **Working directory** | File bạn đang sửa trên ổ đĩa |
| **Staging area** (index) | Những thay đổi **đã chọn** cho commit tiếp theo |
| **Repository** | Lịch sử các commit, nằm trong thư mục `.git` |

Nhờ staging, bạn có thể sửa 5 file nhưng chỉ commit 2 file liên quan tới một ý.

## 2. Commit: một bức ảnh

Mỗi commit lưu **toàn bộ trạng thái** project tại thời điểm đó, kèm:
- mã băm SHA (ví dụ `e0c5868`): định danh duy nhất;
- tác giả, thời gian, thông điệp;
- con trỏ tới **commit cha** → tạo thành chuỗi lịch sử.

```bash
git status                      # đang có gì thay đổi?
git diff                        # thay đổi chưa stage
git add src/main/java/io/tickethub/domain/Seat.java
git diff --staged               # thay đổi đã stage
git commit -m "feat(domain): add seat hold"
git log --oneline               # xem lịch sử gọn
```

Một commit tốt = **một ý thay đổi**, build được, test xanh.

## 3. Branch: một dòng phát triển

Branch chỉ là **một nhãn dán** trỏ vào một commit. Commit mới thì nhãn tự dịch lên.

```
main:            A ── B ── C
                            \
feat/SEAT-01:                D ── E     ← HEAD (bạn đang ở đây)
```

```bash
git switch main
git pull                                   # lấy main mới nhất
git switch -c feat/SEAT-01-event-seat-map  # tạo nhánh mới và chuyển sang
# ... sửa code, commit ...
git switch main                            # quay lại main: file trên đĩa đổi theo
```

**HEAD** = "tôi đang đứng ở đâu" (thường trỏ vào một branch).

Vì branch rất rẻ (chỉ là một con trỏ 41 byte), hãy tạo nhánh cho **mỗi story**.

## 4. Remote: bản sao trên GitHub

```
Máy bạn (local)                       GitHub (remote "origin")
main, feat/SEAT-01  ── git push ──►   main, feat/SEAT-01
                    ◄── git pull ──
```

```bash
git remote -v                          # xem remote
git push -u origin feat/SEAT-01-event-seat-map   # đẩy nhánh lần đầu (-u: ghi nhớ liên kết)
git push                               # lần sau chỉ cần thế này
git fetch                              # tải thông tin mới, CHƯA đổi code của bạn
git pull                               # fetch + gộp vào nhánh hiện tại
```

`origin/main` là **bản ghi nhớ** của Git về `main` trên GitHub ở lần `fetch` gần nhất.

## 5. `.gitignore`: những gì không đưa vào Git

```gitignore
target/          # kết quả build, tạo lại được
.idea/           # cấu hình IDE cá nhân
*.local.json     # cấu hình máy riêng, có thể chứa bí mật
```

Nguyên tắc: **không commit** file sinh ra từ build, file cấu hình cá nhân, và **tuyệt đối không commit mật khẩu/API key** ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

## 6. Sửa sai thường gặp

| Tình huống | Lệnh |
|---|---|
| Bỏ thay đổi chưa stage của một file | `git restore <file>` |
| Bỏ một file khỏi staging (giữ thay đổi) | `git restore --staged <file>` |
| Sửa thông điệp commit **cuối cùng, chưa push** | `git commit --amend` |
| Hoàn tác một commit **đã push** | `git revert <sha>` (tạo commit đảo ngược, an toàn) |
| Quay lại commit cũ, bỏ commit sau (chưa push) | `git reset --hard <sha>` ⚠️ mất thay đổi |
| Lỡ tay, cần tìm lại commit đã "mất" | `git reflog` |

⚠️ **Không viết lại lịch sử đã push** lên nhánh người khác dùng chung (`main`). Ruleset của TicketHub chặn force-push lên `main` vì lý do này.

## Trong TicketHub

```bash
git log --oneline -5
# e0c5868 test(domain): cover full seat transition matrix (#34)
# 5b45b3b feat(domain): add SeatCode, Money and Seat (#33)
# ...
```

Mỗi dòng là một story, nhờ **squash merge** ([G1.02](02-git-nang-cao.md)) và **Conventional Commits** ([G1.03](03-branching-commit.md)). Bật hook kiểm tra commit message một lần sau khi clone:

```bash
git config core.hooksPath .githooks
```

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Làm thẳng trên `main` | Luôn tạo nhánh trước khi sửa |
| `git add .` rồi commit cả file rác | Xem `git status` trước; cập nhật `.gitignore` |
| Commit "update", "fix" không rõ nghĩa | Viết theo Conventional Commits |
| Commit khổng lồ gồm nhiều ý | Chia thành nhiều commit nhỏ |
| Quên `git pull` trước khi tạo nhánh | Nhánh bắt đầu từ `main` cũ → conflict |

## Tóm tắt

- Ba khu vực: working → staging (`add`) → repository (`commit`).
- Branch = con trỏ rẻ tiền; mỗi story một nhánh.
- Remote: `push` để đẩy, `fetch`/`pull` để lấy về.
- Đã push thì dùng `revert`, đừng viết lại lịch sử chung.

## Bài tập

1. Clone repo TicketHub về một thư mục khác, chạy `git log --oneline --graph` và mô tả lịch sử.
2. Tạo nhánh `docs/LEARN-99-practice`, sửa một file, commit, rồi xem `git log`. Sau đó xóa nhánh này (không push).
3. Bạn sửa `Seat.java` và `README.md`, nhưng chỉ muốn commit `Seat.java`. Viết các lệnh.
4. Bạn vừa commit nhưng quên thêm một file (chưa push). Làm sao gộp file đó vào commit vừa rồi?

<details>
<summary>Xem đáp án</summary>

1. Lịch sử thẳng, mỗi commit có tiền tố `feat`/`test`/`docs`... và số PR `(#xx)` ở cuối.
2. ```bash
   git switch -c docs/LEARN-99-practice
   # sửa file
   git add <file>
   git commit -m "docs: practice commit"
   git switch main
   git branch -D docs/LEARN-99-practice   # -D vì nhánh chưa merge
   ```
3. ```bash
   git add src/main/java/io/tickethub/domain/Seat.java
   git commit -m "..."
   ```
4. ```bash
   git add <file-quên>
   git commit --amend --no-edit
   ```

</details>

## Đọc thêm

- *Pro Git* (miễn phí tại git-scm.com/book), chương 1–3
- learngitbranching.js.org: luyện branch trực quan
- ohshitgit.com: cứu nguy khi làm hỏng
