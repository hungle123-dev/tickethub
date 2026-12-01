# G1.02 — Git nâng cao: merge, rebase, squash, conflict, stash, cherry-pick, bisect

> Mức: 🟢 · Đọc trong: 50 phút · Học trước: story đầu tiên tự làm · Roadmap: GĐ1 "merge vs rebase, cherry-pick, stash, resolve conflict"

## Vì sao cần?

Khi bạn làm trên nhánh, `main` vẫn tiến lên. Gộp hai dòng lịch sử lại, xử lý chỗ hai bên cùng sửa, tạm cất việc dở để sửa lỗi gấp... là việc **hằng ngày** của kỹ sư.

## 1. Pull Request (PR)

PR = **đề nghị gộp** nhánh của bạn vào `main`, kèm nơi để:
- CI chạy kiểm tra tự động;
- người khác (hoặc chính bạn) review;
- thảo luận, sửa, rồi mới gộp.

Quy trình TicketHub:
```bash
git switch main && git pull
git switch -c feat/SEAT-01-event-seat-map
# ... code, test, commit ...
git push -u origin feat/SEAT-01-event-seat-map
gh pr create --fill          # hoặc tạo PR trên web
# CI xanh, tự review theo template → squash merge
```

## 2. Ba cách gộp

Giả sử:
```
main:    A ── B ── C
               \
feat:           D ── E
```

### Merge commit
```
main:    A ── B ── C ──────── M
               \             /
feat:           D ── E ─────
```
Giữ nguyên mọi commit và tạo commit gộp `M`. Lịch sử đúng sự thật nhưng **rối** khi có nhiều nhánh.

### Rebase
```
main:    A ── B ── C
                    \
feat:                D' ── E'
```
"Nhấc" D, E lên và **đặt lại** phía sau C. Lịch sử **thẳng**. D', E' là **commit mới** (SHA khác).

### Squash merge
```
main:    A ── B ── C ── S      (S = D + E gộp thành một)
```
Gộp mọi commit của nhánh thành **một** commit trên `main`. **TicketHub dùng cách này** (ADR-0001): mỗi story là đúng một commit, dễ đọc, dễ `revert` nguyên story.

| | Merge commit | Rebase | Squash |
|---|---|---|---|
| Lịch sử | Rẽ nhánh, đầy đủ | Thẳng, đầy đủ | Thẳng, gọn |
| Viết lại SHA | Không | Có | Có (commit mới) |
| TicketHub | ❌ tắt | Dùng để **cập nhật nhánh** | Dùng để **gộp vào main** |

### Luật vàng của rebase
> **Không rebase nhánh người khác đang dùng chung.** Rebase tạo commit mới; ai đã dựa trên commit cũ sẽ bị rối.

Nhánh story của riêng bạn → rebase thoải mái, rồi `git push --force-with-lease` (an toàn hơn `--force`: từ chối nếu remote có commit bạn chưa thấy).

## 3. Cập nhật nhánh khi `main` đã tiến lên

```bash
git fetch
git rebase origin/main
# nếu có conflict → sửa (xem phần 4) → git add → git rebase --continue
git push --force-with-lease
```

Ruleset của TicketHub bật **"strict up-to-date"**: nhánh phải chứa `main` mới nhất thì mới merge được. Đây là lúc dùng lệnh trên.

## 4. Giải quyết conflict

Conflict xảy ra khi **hai bên cùng sửa một chỗ**. Git không đoán được nên hỏi bạn:

```java
<<<<<<< HEAD
  private static final int MAX_ROWS = 26;
=======
  private static final int MAX_ROWS = 30;
>>>>>>> feat/SEAT-01-event-seat-map
```

Các bước:
1. `git status` xem file nào conflict.
2. Mở file, **hiểu cả hai thay đổi**, viết lại phiên bản đúng, **xóa các dòng đánh dấu** `<<<<<<<`, `=======`, `>>>>>>>`.
3. Chạy test: `./mvnw verify`.
4. `git add <file>` rồi `git rebase --continue` (hoặc `git commit` nếu đang merge).

Bỏ cuộc giữa chừng: `git rebase --abort` (quay về như trước khi rebase).

👉 **Giảm conflict:** nhánh ngắn ngày (ADR-0001: tối đa 3 ngày), cập nhật `main` thường xuyên, commit nhỏ.

## 5. Stash: tạm cất việc dở

Đang làm SEAT-03 thì phát hiện lỗi gấp cần sửa trên nhánh khác:
```bash
git stash push -m "SEAT-03 dở dang"   # cất thay đổi, working directory sạch
git switch -c fix/SEAT-01-bad-index main
# ... sửa, commit, push ...
git switch feat/SEAT-03-hold-seat-ttl
git stash pop                          # lấy lại
git stash list                         # xem các bản đang cất
```

## 6. Cherry-pick: nhặt một commit

Chép **một commit cụ thể** từ nhánh khác sang nhánh hiện tại:
```bash
git cherry-pick 5b45b3b
```
Dùng khi cần đưa một bản sửa lỗi sang nhánh release cũ. Không nên dùng thường xuyên thay cho merge.

## 7. Bisect: tìm commit gây lỗi

Test đang đỏ, 3 tuần trước còn xanh, có 200 commit ở giữa:
```bash
git bisect start
git bisect bad                 # commit hiện tại lỗi
git bisect good v0.1.0         # bản này còn tốt
# Git checkout commit ở giữa → bạn test → báo good/bad → lặp lại
git bisect run ./mvnw -q test  # hoặc tự động hoàn toàn
git bisect reset
```
Tìm nhị phân ([G0.12](../gd0-nen-tang/12-sap-xep-tim-kiem.md)): 200 commit chỉ cần ~8 lần test. Đây là lý do mỗi commit trên `main` phải **build được**.

## 8. Rebase tương tác: dọn commit trước khi mở PR

```bash
git rebase -i origin/main
```
Cho phép gộp (`squash`/`fixup`), sửa thông điệp (`reword`), đổi thứ tự, bỏ commit. Với squash merge thì ít cần, nhưng rất hữu ích ở team giữ nguyên commit.

## Lỗi hay gặp

| Lỗi | Hậu quả | Sửa |
|---|---|---|
| `push --force` lên nhánh chung | Xóa commit của người khác | Chỉ force nhánh của mình, dùng `--force-with-lease` |
| Giải conflict bằng cách giữ một bên mà không hiểu | Mất thay đổi của người kia | Đọc cả hai bên, chạy test |
| Quên xóa dấu `<<<<<<<` | Code không biên dịch | Tìm `<<<<<<<` trước khi commit |
| Nhánh sống 2 tuần | Conflict khổng lồ | Chia story nhỏ, rebase thường xuyên |
| `stash` rồi quên | Mất việc | `git stash list` định kỳ |

## Tóm tắt

- PR = nơi CI + review trước khi gộp.
- Merge giữ lịch sử rẽ nhánh; rebase làm thẳng; squash gộp thành một commit (TicketHub).
- Rebase nhánh của mình để cập nhật `main`; không rebase nhánh dùng chung.
- Conflict: hiểu cả hai bên → sửa → test → `add` → `continue`.

## Bài tập

1. Vẽ lịch sử sau khi rebase `feat` (commit D, E) lên `main` (A–B–C, nhánh tách từ B). Commit nào có SHA mới?
2. Tạo tình huống conflict trên một repo thử nghiệm (hai nhánh cùng sửa một dòng), rồi giải quyết bằng rebase.
3. Vì sao TicketHub chọn squash merge thay vì merge commit?
4. Khi nào dùng `git revert` thay vì `git reset`?

<details>
<summary>Xem đáp án</summary>

1. `A ── B ── C ── D' ── E'`. D' và E' có SHA mới vì commit cha đã khác.
2. ```bash
   git init demo && cd demo
   echo "x" > f && git add f && git commit -m "init"
   git switch -c a && echo "từ a" > f && git commit -am "a"
   git switch main && echo "từ main" > f && git commit -am "main"
   git switch a && git rebase main      # conflict ở f
   # sửa f → git add f → git rebase --continue
   ```
3. Mỗi story là một commit → lịch sử thẳng, đọc như changelog, `revert` nguyên story dễ; khớp với ruleset "linear history" (xem ADR-0001).
4. `revert` khi commit **đã push** lên nhánh chung (tạo commit mới đảo ngược, không viết lại lịch sử). `reset` chỉ cho commit **chưa chia sẻ** trên máy mình.

</details>

## Đọc thêm

- *Pro Git*, chương 3.6 (Rebasing), 7.1 (Revision Selection), 7.10 (Debugging with Git)
- learngitbranching.js.org, phần "Moving Work Around"
- Atlassian: "Merging vs. Rebasing"
