# G1.02 — Git nâng cao: merge, rebase, squash, conflict, stash, cherry-pick, bisect

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (trước story đầu tiên tự làm) |
| **Thời lượng** | Đọc 80–100 phút · Luyện tập 2 giờ (dựng conflict và "cứu hộ" trên repo thử) |
| **Cần biết trước** | [G1.01 Git cơ bản](01-git-co-ban.md): ba khu vực, blob/tree/commit, branch là file chứa mã commit, `HEAD`, `origin/main` |
| **Dùng cho** | Mọi story: cập nhật nhánh khi `main` đi tiếp, PR + squash merge (ADR-0001), sửa lỗi gấp giữa chừng, cứu dữ liệu khi lỡ tay |
| **Roadmap** | GĐ1 — Git nâng cao: merge vs rebase, cherry-pick, stash, resolve conflict |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Tìm **merge base** của hai nhánh và giải thích merge ba chiều quyết định từng đoạn code thế nào; vẽ đúng đồ thị commit **trước và sau** merge, rebase, squash.
2. **Giải quyết conflict** theo quy trình 6 bước, đọc được cả ba phiên bản (base, ours, theirs), và biết `ours`/`theirs` **đảo nghĩa** khi rebase.
3. Cập nhật nhánh story bằng `git rebase origin/main`, push lại an toàn bằng `--force-with-lease`, và biết khi nào ngay cả lệnh đó cũng không đủ an toàn.
4. Dọn lịch sử nhánh bằng rebase tương tác (`fixup`, `reword`, `--autosquash`).
5. Chọn đúng công cụ: `stash`, `cherry-pick`, `reset` (soft/mixed/hard), `revert`, theo **khu vực nào bị đổi** và **đã push hay chưa**.
6. **Cứu** commit, nhánh, stash "đã mất" bằng `reflog` và `fsck`; tìm commit gây lỗi bằng `git bisect run`.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Merge ba chiều ──► 3. Conflict ──► 4. Rebase ──► 5. Rebase tương tác
                                                                          │
 9. Reset ◄── 8. Stash ◄── 7. Cherry-pick ◄── 6. Squash merge ◄──────────┘
    │
    ▼
 10. Revert ──► 11. Reflog và cứu hộ ──► 12. Bisect ──► 13. Luyện tập ──► 14. Áp dụng TicketHub
                                                                                │
                              17. Ôn tập ◄── 16. Phỏng vấn ◄── 15. Sai lầm hay gặp
```

> 🛠️ Mọi đồ thị và kết quả in ra trong bài được lấy từ lần chạy thật trên Git 2.54 (Git Bash, Windows). Mã commit của bạn sẽ khác (vì tên và giờ khác), nhưng **hình dạng** đồ thị và thông báo phải giống. Làm trên repo thử ở `~/git-lab`, không làm trên TicketHub. Nhớ `git config core.autocrlf false` trong mỗi repo thử ([G1.01](01-git-co-ban.md), mục 8).

---

## 1. Bài toán: hai dòng lịch sử phải gặp nhau

### 1.1. Ba tình huống trong một tuần

**Thứ Hai.** Bạn tạo nhánh `feat/SEAT-02-render-seat-map` từ `main` và làm hai ngày. Trong lúc đó, PR của SEAT-01 được merge vào `main`, đổi hằng số `MAX_ROWS` trong `SeatMap.java`, đúng dòng bạn cũng sửa. Mở PR, GitHub báo nhánh của bạn **out-of-date** với `main`, và ruleset `protect-main` (bật "strict up-to-date") không cho merge.

**Thứ Tư.** Đang làm dở SEAT-03 (code chưa biên dịch), bạn phát hiện lệnh `seat map` in sai chữ hàng. Phải sửa ngay trên một nhánh sạch, xong quay lại việc dở.

**Thứ Sáu.** Muốn "bỏ commit cuối", bạn gõ `git reset --hard HEAD~3` thay vì `HEAD~1`. Ba commit biến mất khỏi `git log`.

### 1.2. Cách ngây thơ

- **Thứ Hai:** tạo nhánh mới từ `main`, **chép tay** các file mình đã sửa sang. Bạn sẽ ghi đè mất thay đổi `MAX_ROWS` của SEAT-01 mà không hề biết. Lịch sử hai ngày làm việc cũng mất.
- **Thứ Tư:** copy thư mục project ra chỗ khác để sửa lỗi. Quay lại TicketHub và chép bản sửa vào... và cả hai vấn đề của [G1.01](01-git-co-ban.md) mục 1.2 quay lại.
- **Thứ Sáu:** hoảng, clone lại repo từ GitHub. Ba commit chưa push mất thật.

Bài này cho bạn công cụ đúng cho cả ba: **rebase + giải conflict** (thứ Hai), **stash** (thứ Tư), **reflog** (thứ Sáu). Nhưng để dùng chúng không sợ, bạn cần hiểu Git gộp hai dòng lịch sử thế nào.

---

## 2. Merge ba chiều

### 2.1. Trực giác: hai biên tập viên và bản gốc

Một bản hợp đồng được photo làm hai. Chị An sửa điều 3, anh Bình sửa điều 7. Bạn cần gộp lại. Nếu chỉ đặt **hai bản đã sửa** cạnh nhau, bạn thấy điều 3 khác nhau và điều 7 khác nhau, nhưng **không biết ai sửa, bản nào là gốc**. Có **bản gốc** trong tay thì dễ: điều 3 ở bản An khác gốc, ở bản Bình giống gốc, vậy An đã sửa, lấy bản An.

Git làm đúng như vậy. "Bản gốc" là **merge base**: commit chung gần nhất của hai nhánh. Vì so **ba** phiên bản (gốc, bên này, bên kia), nó gọi là **merge ba chiều** (three-way merge).

### 2.2. Luật cho từng đoạn

Với mỗi đoạn code, Git so ba phiên bản:

| Base (gốc) | Ours (nhánh đang đứng) | Theirs (nhánh gộp vào) | Kết quả |
|---|---|---|---|
| X | X | X | X |
| X | **Y** | X | **Y** (chỉ bên ta sửa) |
| X | X | **Z** | **Z** (chỉ bên kia sửa) |
| X | **Y** | **Y** | **Y** (cả hai sửa giống nhau) |
| X | **Y** | **Z** | ❗ **CONFLICT**: Git không đoán được ý ai đúng |

Chú ý: Git không hiểu Java. Nó chỉ so **dòng chữ**. Hai thay đổi không đụng dòng nhau vẫn có thể gộp ra code **sai logic** (ví dụ một bên đổi tên method, bên kia thêm lời gọi method tên cũ). Vì vậy **sau mọi lần gộp phải chạy test**.

### 2.3. Thực hành: merge không conflict

Dựng repo thử (chạy nguyên khối trong Git Bash):

```bash
cd ~/git-lab && git init -b main m1 && cd m1 && git config core.autocrlf false
mkdir src && cat > src/SeatMap.java <<'EOF'
final class SeatMap {
  static final int MAX_ROWS = 26;

  static final int MAX_COLS = 50;
}
EOF
git add . && git commit -qm "feat(seat): add seat map limits"                   # A
echo "# TicketHub" > README.md && git add . && git commit -qm "docs: add readme"  # B
git switch -qc feat/SEAT-01-event-seat-map
sed -i 's/MAX_COLS = 50/MAX_COLS = 40/' src/SeatMap.java
git commit -qam "fix(seat): limit columns to 40"                                 # D
echo "TODO: seat map" > src/Notes.txt && git add . && git commit -qm "docs(seat): add notes"  # E
git switch -q main
echo "Run: ./mvnw verify" >> README.md && git commit -qam "docs: add run command"  # C
git log --oneline --graph --all
```

**Trước:**

```
* 14e61a8 docs: add run command                  ← main (C)
| * 871b108 docs(seat): add notes                ← feat/SEAT-01-event-seat-map (E)
| * a6cfcb1 fix(seat): limit columns to 40       (D)
|/
* dd2f64f docs: add readme                       (B)  ← merge base
* 4827d98 feat(seat): add seat map limits        (A)
```

Hỏi Git merge base là ai:

```bash
git merge-base main feat/SEAT-01-event-seat-map
# dd2f64f5c41665e906353ca9d7b67669065c8836   (B)
```

Gộp:

```bash
git merge --no-edit feat/SEAT-01-event-seat-map
```
```
Merge made by the 'ort' strategy.
 src/Notes.txt    | 1 +
 src/SeatMap.java | 2 +-
 2 files changed, 2 insertions(+), 1 deletion(-)
 create mode 100644 src/Notes.txt
```

(`ort` là tên thuật toán gộp mặc định của Git từ bản 2.34.)

**Sau:**

```
*   bd66d6e Merge branch 'feat/SEAT-01-event-seat-map'   ← main (M)
|\
| * 871b108 docs(seat): add notes
| * a6cfcb1 fix(seat): limit columns to 40
* | 14e61a8 docs: add run command
|/
* dd2f64f docs: add readme
* 4827d98 feat(seat): add seat map limits
```

```bash
git cat-file -p HEAD | head -3
```
```
tree c4a1984c1d0dbf36c227f80b8e6878b7a92e3129
parent 14e61a8b9d813a8b1ab4c53696b4841edee8825d
parent 871b108d0db51690418bf9d74357a55e10b50107
```

Merge commit là commit bình thường, chỉ khác là có **hai dòng `parent`**. Đó là toàn bộ "phép màu". Ghi nhớ mã tree `c4a1984`: mục 6 sẽ dùng lại.

### 2.4. Fast-forward hay merge commit?

| Tình huống | Git làm gì | Có commit mới? |
|---|---|---|
| `main` **không** có commit mới từ lúc tách nhánh | Dời `main` lên đầu nhánh feat (fast-forward, [G1.01](01-git-co-ban.md) mục 5.5) | Không |
| Cả hai bên có commit mới | Merge ba chiều, tạo merge commit hai cha | Có |
| `git merge --no-ff` | Luôn tạo merge commit, kể cả khi tua nhanh được | Có |

Merge commit giữ **đúng sự thật** lịch sử (hai việc diễn ra song song), nhưng khi nhiều nhánh cùng gộp, đồ thị thành "đường ray xe lửa" khó đọc. `git log --first-parent main` chỉ đi theo cha thứ nhất, cho bạn nhìn `main` như một đường thẳng.

**TicketHub không dùng merge commit:** repo tắt nút "Create a merge commit" và ruleset bắt lịch sử thẳng ([ADR-0001](../../adr/0001-branching-strategy.md)). Nhưng bạn vẫn phải hiểu merge ba chiều, vì **rebase, squash, cherry-pick, stash pop, revert** đều dùng chính cơ chế này bên dưới, và conflict của chúng đọc theo cùng một cách.

---

## 3. Conflict: khi cả hai bên sửa cùng một chỗ

### 3.1. Khi nào xảy ra?

- Hai bên sửa **cùng dòng** với nội dung khác nhau.
- Hai bên sửa **hai dòng sát nhau** (không có dòng nào không đổi ở giữa). Đã thử: bên này đổi `MAX_ROWS = 26` thành `30`, bên kia đổi dòng ngay dưới `MAX_COLS = 50` thành `40`. Git **báo conflict** cả khối hai dòng, dù không ai sửa cùng dòng.
- Một bên **sửa** file, bên kia **xóa** file (modify/delete conflict).

### 3.2. Dựng conflict

```bash
cd ~/git-lab && git init -b main c1 && cd c1 && git config core.autocrlf false
mkdir src && cat > src/SeatMap.java <<'EOF'
final class SeatMap {
  static final int MAX_ROWS = 26;

  static final int MAX_COLS = 50;
}
EOF
git add . && git commit -qm "feat(seat): add seat map limits"
git switch -qc feat/SEAT-02-render-seat-map
sed -i 's/MAX_ROWS = 26/MAX_ROWS = 20/' src/SeatMap.java
git commit -qam "fix(seat): cap rows at 20 for small venues"
git switch -q main
sed -i 's/MAX_ROWS = 26/MAX_ROWS = 30/' src/SeatMap.java
git commit -qam "feat(seat): allow up to 30 rows"
git log --oneline --graph --all
```
```
* b92a7c4 feat(seat): allow up to 30 rows              ← main
| * afb096a fix(seat): cap rows at 20 for small venues ← feat/SEAT-02-render-seat-map
|/
* 4827d98 feat(seat): add seat map limits              ← merge base (MAX_ROWS = 26)
```

Base `26`, bên `main` thành `30`, bên feat thành `20`: đúng dòng cuối của bảng 2.2.

```bash
git merge feat/SEAT-02-render-seat-map
```
```
Auto-merging src/SeatMap.java
CONFLICT (content): Merge conflict in src/SeatMap.java
Automatic merge failed; fix conflicts and then commit the result.
```

### 3.3. Đọc trạng thái conflict

```bash
git status
```
```
On branch main
You have unmerged paths.
  (fix conflicts and run "git commit")
  (use "git merge --abort" to abort the merge)

Unmerged paths:
  (use "git add <file>..." to mark resolution)
	both modified:   src/SeatMap.java
```

Nội dung file trên đĩa:

```java
final class SeatMap {
<<<<<<< HEAD
  static final int MAX_ROWS = 30;
=======
  static final int MAX_ROWS = 20;
>>>>>>> feat/SEAT-02-render-seat-map

  static final int MAX_COLS = 50;
}
```

- Từ `<<<<<<< HEAD` tới `=======`: phiên bản **ours** (nhánh đang đứng, ở đây là `main`).
- Từ `=======` tới `>>>>>>>`: phiên bản **theirs** (nhánh đang gộp vào).
- Phần ngoài các dấu (dòng `MAX_COLS`) đã gộp xong, không cần đụng.

**Bên trong index lúc này.** Ở [G1.01](01-git-co-ban.md) bạn biết index giữ "đường dẫn → blob". Khi conflict, index giữ **ba** blob cho cùng một đường dẫn, đánh số **stage**:

```bash
git ls-files --stage
```
```
100644 6a1061df928b68b2e2dfa86e02cd409b540c39d8 1	src/SeatMap.java
100644 d5c2a7bfedaab3b2b877c66ff62855eb50237bc6 2	src/SeatMap.java
100644 625f948c9d22b9e5b48ab3dbf03753011156e30f 3	src/SeatMap.java
```
```bash
git show :1:src/SeatMap.java | sed -n 2p   #   static final int MAX_ROWS = 26;   ← base
git show :2:src/SeatMap.java | sed -n 2p   #   static final int MAX_ROWS = 30;   ← ours
git show :3:src/SeatMap.java | sed -n 2p   #   static final int MAX_ROWS = 20;   ← theirs
```

Stage 1 là base, 2 là ours, 3 là theirs. Khi bạn `git add` file đã sửa, ba stage này được thay bằng **một** stage 0 (bình thường). Đó là ý nghĩa thật của "`git add` để đánh dấu đã giải quyết".

### 3.4. Bật kiểu hiển thị có cả bản gốc (zdiff3)

Kiểu mặc định không cho thấy **bản gốc**, nên bạn không biết bên nào đã đổi gì. Bật một lần cho mọi repo:

```bash
git config --global merge.conflictStyle zdiff3
```

Cùng conflict đó, giờ hiện ra:

```java
final class SeatMap {
<<<<<<< HEAD
  static final int MAX_ROWS = 30;
||||||| 4827d98
  static final int MAX_ROWS = 26;
=======
  static final int MAX_ROWS = 20;
>>>>>>> feat/SEAT-02-render-seat-map
```

Giờ đọc được ngay: gốc là `26`; `main` **tăng** lên 30, nhánh feat **giảm** xuống 20. Hai ý định ngược chiều, nên không thể chọn bừa một bên. (Đang ở giữa conflict mà muốn xem kiểu này, chạy `git checkout --conflict=zdiff3 src/SeatMap.java` để Git vẽ lại các dấu.)

### 3.5. Quy trình giải conflict 6 bước

1. **Liệt kê:** `git status`, xem mục "Unmerged paths".
2. **Hiểu ý định của từng bên, không chỉ nhìn chữ.** Đọc message và diff của commit gây ra mỗi bên:
   ```bash
   git log --oneline -1 main -- src/SeatMap.java                              # feat(seat): allow up to 30 rows
   git log --oneline -1 feat/SEAT-02-render-seat-map -- src/SeatMap.java      # fix(seat): cap rows at 20 for small venues
   ```
   Một bên muốn sơ đồ ghế **lớn hơn** (hàng AA–AD cho sân vận động); bên kia muốn **giới hạn** cho rạp nhỏ.
3. **Viết phiên bản đúng**, có thể khác cả hai bên. Ở đây cả hai ý đều hợp lý, nên giữ cả hai dưới dạng hai hằng số:
   ```java
   final class SeatMap {
     static final int MAX_ROWS = 30;
     static final int SMALL_VENUE_ROWS = 20;

     static final int MAX_COLS = 50;
   }
   ```
   Không chắc ý định thì **hỏi** tác giả bên kia (với TicketHub làm một mình: đọc lại story và acceptance criteria).
4. **Xóa sạch dấu** `<<<<<<<`, `|||||||`, `=======`, `>>>>>>>`.
5. **Kiểm tra:** biên dịch và chạy test (`./mvnw verify` với TicketHub). Rồi `git add src/SeatMap.java`, và soát lần cuối bằng `git diff --cached --check`.
6. **Hoàn tất:** `git commit` (nếu đang merge) hoặc `git rebase --continue` (nếu đang rebase, mục 4.4).

Bỏ cuộc giữa chừng, quay về y như trước khi gõ lệnh: `git merge --abort` (hoặc `git rebase --abort`, `git cherry-pick --abort`, `git revert --abort`).

### 3.6. Bẫy: `git add` không kiểm tra giùm bạn

Đã thử: để nguyên các dấu conflict trong file rồi `git add`. Git **chấp nhận** và coi như đã giải quyết (`M  src/SeatMap.java`). Chỉ có lệnh kiểm tra mới bắt được:

```bash
git diff --cached --check
```
```
src/SeatMap.java:2: leftover conflict marker
src/SeatMap.java:4: leftover conflict marker
src/SeatMap.java:6: leftover conflict marker
```

Với TicketHub, nếu dấu lọt vào file `.java` thì `./mvnw verify` sẽ đỏ vì lỗi biên dịch. Nhưng nếu lọt vào `README.md` hay file cấu hình thì không có gì chặn. Tập thói quen chạy `--check` trước mỗi lần hoàn tất.

> ✅ **Tự kiểm tra 3.** Base: `price = 100`. Ours: `price = 120`. Theirs: `price = 100` (không đổi) nhưng thêm dòng `currency = VND` ngay bên dưới. (a) Có conflict không? (b) Nếu theirs thêm dòng đó cách xa 5 dòng thì sao?
> <details><summary>Đáp án</summary>(a) Có thể có. Hai thay đổi chạm vào hai dòng <b>sát nhau</b> nên Git gộp chúng thành một khối và báo conflict (như thử nghiệm ở 3.1). (b) Không conflict: hai thay đổi ở hai vùng tách biệt, Git lấy cả hai, kết quả <code>price = 120</code> và có <code>currency = VND</code>.</details>

---

## 4. Rebase: "làm như thể tôi bắt đầu từ main mới nhất"

### 4.1. Ý tưởng

Merge giữ nguyên hai đường rồi nối lại bằng một commit hai cha. Rebase làm khác: **chép lại** từng commit của nhánh bạn lên **đầu** `main` mới, như thể bạn bắt đầu làm sau khi `main` đã có thay đổi mới.

Ví dụ đời thường: bạn viết 2 trang ghi chú dựa trên giáo trình bản 1. Giáo trình ra bản 2. Thay vì kẹp ghi chú cũ vào sau giáo trình mới kèm một tờ "đối chiếu" (merge), bạn **chép lại** 2 trang ghi chú, điều chỉnh cho khớp bản 2, rồi bỏ bản cũ (rebase). Ghi chú mới là **bản chép**, không phải tờ giấy cũ.

### 4.2. Từng bước bên trong

Quay lại repo `m1` ở trạng thái **trước** merge (mục 2.3; nếu đã merge, dựng lại hoặc `git reset --hard 14e61a8` trên `main`, xem mục 9). Đứng ở nhánh feat và rebase lên `main`:

```bash
git switch feat/SEAT-01-event-seat-map
git rebase main
```
```
Successfully rebased and updated refs/heads/feat/SEAT-01-event-seat-map.
```

Git làm bốn bước. Theo dõi đồ thị sau từng bước:

```
Bước 0 (trước):         A ── B ── C          ← main
                              \
                               D ── E        ← feat ◄── HEAD

Bước 1: tìm các commit có ở feat mà main chưa có: D, E (tính từ merge base B).
        Lưu mã E vào ORIG_HEAD (để quay lại nếu cần).

Bước 2: tách HEAD, đặt nó ở đầu main (detached HEAD).
                        A ── B ── C          ← main, HEAD
                              \
                               D ── E        ← feat

Bước 3: chép D lên C thành D', rồi chép E lên D' thành E'.
        (Mỗi lần chép là một merge ba chiều nhỏ, giống cherry-pick ở mục 7.)
                        A ── B ── C ── D' ── E'   ← HEAD
                              \
                               D ── E        ← feat

Bước 4: dời nhãn feat sang E', gắn HEAD lại vào feat.
                        A ── B ── C ── D' ── E'   ← feat ◄── HEAD
                                    ▲
                                    └── main
                        (D, E không còn nhánh nào trỏ tới, nhưng vẫn còn trong kho object)
```

Reflog ghi lại đúng bốn bước đó:

```bash
git reflog -5
```
```
9178e0b HEAD@{0}: rebase (finish): returning to refs/heads/feat/SEAT-01-event-seat-map
9178e0b HEAD@{1}: rebase (pick): docs(seat): add notes
954ca44 HEAD@{2}: rebase (pick): fix(seat): limit columns to 40
14e61a8 HEAD@{3}: rebase (start): checkout main
871b108 HEAD@{4}: checkout: moving from main to feat/SEAT-01-event-seat-map
```

Đồ thị thật sau rebase:

```
* 9178e0b docs(seat): add notes             ← feat (E')
* 954ca44 fix(seat): limit columns to 40     (D')
* 14e61a8 docs: add run command              ← main (C)
* dd2f64f docs: add readme
* 4827d98 feat(seat): add seat map limits
```

Lịch sử thẳng. Giờ `git switch main && git merge feat/...` sẽ là **fast-forward**.

### 4.3. Commit sau rebase là commit mới

So `D` (cũ) và `D'` (mới):

```
D  a6cfcb1   parent dd2f64f (B)   author …1798700180   committer …1798700180
D' 954ca44   parent 14e61a8 (C)   author …1798700180   committer …1798700460
```

- **Cha khác** (B thành C), nên mã băm khác. Đúng như [G1.01](01-git-co-ban.md) mục 4.3: đổi bất cứ thứ gì trong commit là thành commit mới.
- **Author date giữ nguyên** (lúc bạn viết code), **committer date là lúc rebase**. `git log` mặc định hiện author date, nên commit rebase trông như "không đổi gì", dù mã đã khác.
- `D`, `E` cũ vẫn nằm trong kho. Hỏng gì thì `git reset --hard ORIG_HEAD` (ngay sau rebase) hoặc tìm trong reflog để quay lại (mục 11).

### 4.4. Conflict khi rebase: `ours` và `theirs` bị đảo

Dùng lại repo `c1` ở trạng thái trước merge (mục 3.2; nếu đã merge rồi thì `git merge --abort` hoặc dựng lại). Lần này **rebase** nhánh feat lên `main` thay vì merge:

```bash
git switch feat/SEAT-02-render-seat-map
git rebase main
```
```
Auto-merging src/SeatMap.java
CONFLICT (content): Merge conflict in src/SeatMap.java
error: could not apply afb096a... fix(seat): cap rows at 20 for small venues
hint: Resolve all conflicts manually, mark them as resolved with
hint: "git add/rm <conflicted_files>", then run "git rebase --continue".
hint: You can instead skip this commit: run "git rebase --skip".
hint: To abort and get back to the state before "git rebase", run "git rebase --abort".
```

```java
final class SeatMap {
<<<<<<< HEAD
  static final int MAX_ROWS = 30;
=======
  static final int MAX_ROWS = 20;
>>>>>>> afb096a (fix(seat): cap rows at 20 for small venues)
```

Để ý: **`HEAD` bây giờ là phía `main` (30)**, còn commit **của bạn** (20) nằm ở phía dưới. Lý do nằm ở bước 2–3 của mục 4.2: khi rebase, HEAD đứng trên đầu `main` và **chép commit của bạn vào**. Vậy "ours" là `main`, "theirs" là commit của bạn. Ngược với khi merge.

Đã kiểm chứng bằng lệnh lấy nguyên một bên:

```bash
git checkout --ours   src/SeatMap.java   # MAX_ROWS = 30  ← của main!
git checkout --theirs src/SeatMap.java   # MAX_ROWS = 20  ← của bạn!
git checkout -m       src/SeatMap.java   # vẽ lại dấu conflict như ban đầu
```

| Đang làm | `ours` / `HEAD` là | `theirs` là |
|---|---|---|
| `git merge feat` (đứng ở `main`) | `main` | `feat` |
| `git rebase main` (đứng ở `feat`) | **`main`** (đầu mới) | **commit của bạn** đang được chép |

Giải conflict như mục 3.5 (viết bản có cả `MAX_ROWS = 30` và `SMALL_VENUE_ROWS = 20`), rồi:

```bash
git add src/SeatMap.java
git rebase --continue          # Git mở editor để bạn xác nhận message; lưu và đóng
```
```
[detached HEAD 03eb646] fix(seat): cap rows at 20 for small venues
 1 file changed, 1 insertion(+)
Successfully rebased and updated refs/heads/feat/SEAT-02-render-seat-map.
```
```
* 03eb646 fix(seat): cap rows at 20 for small venues   ← feat
* b92a7c4 feat(seat): allow up to 30 rows              ← main
* 4827d98 feat(seat): add seat map limits
```

Commit của bạn giờ chỉ còn thay đổi `+ SMALL_VENUE_ROWS = 20` (1 dòng thêm), vì nó được viết lại trên nền `main` mới.

Nhánh có 5 commit thì conflict có thể xảy ra **ở từng commit một**, mỗi lần bạn giải rồi `--continue`. Đây là chi phí của rebase so với merge (merge chỉ giải **một lần** cho toàn bộ). Một lý do nữa để giữ nhánh ngắn và ít commit.

### 4.5. Luật vàng, và push sau khi rebase

> **Không rebase những commit mà người khác đã dựa vào.** Rebase thay commit cũ bằng commit mới. Ai đã có commit cũ (đã pull nhánh đó) sẽ thấy lịch sử hai bên lệch nhau.

Trong TicketHub, nhánh story là **của riêng bạn**, nên rebase thoải mái. Nhưng nếu đã push nhánh lên GitHub trước đó, `git push` thường sẽ bị từ chối (GitHub đang giữ `D`, `E`, bạn đang có `D'`, `E'`), và bạn cần **ghi đè**. Có ba cách, an toàn tăng dần:

| Lệnh | Ghi đè khi nào |
|---|---|
| `git push --force` | **Luôn luôn.** Xóa mất mọi commit trên GitHub mà bạn không có |
| `git push --force-with-lease` | Chỉ khi nhánh trên GitHub **vẫn ở đúng chỗ mà `origin/<nhánh>` của bạn ghi** |
| `git push --force-with-lease --force-if-includes` | Như trên, **và** bạn phải đã thực sự đưa đầu nhánh remote đó vào lịch sử local của mình |

Thử nghiệm với hai bản clone (`me`, `laptop`) cùng push lên một nhánh. `laptop` push thêm commit `test(seat): cover hold`. `me` không biết, sửa commit cũ bằng `--amend` rồi push:

```
$ git push
 ! [rejected]        feat/SEAT-03-hold-seat-ttl -> feat/SEAT-03-hold-seat-ttl (fetch first)

$ git push --force-with-lease
 ! [rejected]        feat/SEAT-03-hold-seat-ttl -> feat/SEAT-03-hold-seat-ttl (stale info)
```

`--force-with-lease` đã cứu commit của `laptop`: sổ tay `origin/...` của `me` ghi một chỗ, GitHub đang ở chỗ khác, nên từ chối.

**Nhưng có một cái bẫy.** Nếu `me` chạy `git fetch` **trước**, sổ tay được cập nhật, và:

```
$ git fetch
$ git push --force-with-lease
 + a04355a...8b232ae feat/SEAT-03-hold-seat-ttl -> feat/SEAT-03-hold-seat-ttl (forced update)
```

Commit `test(seat): cover hold` của `laptop` **mất khỏi GitHub**. `--force-with-lease` chỉ kiểm "sổ tay khớp GitHub", không kiểm "bạn đã xem và gộp commit đó chưa". Nhiều công cụ (IDE, trình quản lý Git) tự `fetch` ngầm, nên bẫy này rất dễ gặp. Thêm `--force-if-includes` (có từ Git 2.30) thì bị chặn đúng:

```
$ git fetch
$ git push --force-with-lease --force-if-includes
 ! [rejected]        feat/SEAT-03-hold-seat-ttl -> feat/SEAT-03-hold-seat-ttl (remote ref updated since checkout)
```

Thói quen cho TicketHub: tạo alias một lần.

```bash
git config --global alias.pushf "push --force-with-lease --force-if-includes"
```

Làm một mình trên một máy thì hiếm khi gặp bẫy này. Nhưng chỉ cần bạn có hai máy (máy bàn và laptop), hoặc sửa vội trên giao diện web GitHub, là gặp.

### 4.6. Merge hay rebase để cập nhật nhánh?

| | `git merge origin/main` vào nhánh | `git rebase origin/main` |
|---|---|---|
| Lịch sử nhánh | Có thêm merge commit "Merge branch 'main' into ..." | Thẳng, như mới bắt đầu từ `main` hiện tại |
| Conflict | Giải **một lần** | Có thể giải **nhiều lần**, mỗi commit một lần |
| Đổi mã commit cũ | Không | Có, phải `pushf` |
| An toàn cho nhánh dùng chung | Có | Không (luật vàng) |
| ADR-0001 của TicketHub | Không dùng | **Dùng**: "Cập nhật nhánh bằng `git rebase main` (không merge `main` vào nhánh)" |

> 💬 **Nói thật:** vì TicketHub squash merge, một merge commit trong nhánh story cuối cùng cũng bị gộp mất, nên về kết quả cuối trên `main` hai cách gần như như nhau. ADR chọn rebase vì nhánh thẳng dễ review từng commit trong PR, và vì nó tập cho bạn thói quen mà các team giữ lịch sử thẳng đòi hỏi. Với nhánh dùng chung nhiều người, lựa chọn đúng lại là merge.

> ✅ **Tự kiểm tra 4.** Nhánh feat có 3 commit, `main` có 2 commit mới. (a) Sau `git rebase main`, có bao nhiêu commit mới được tạo? (b) Commit nào trên `main` bị đổi mã? (c) Đang rebase thì gặp conflict, bạn muốn giữ **bản của mình** cho file đó. Lệnh nào?
> <details><summary>Đáp án</summary>(a) 3 (mỗi commit của feat được chép lại; nếu một commit trở nên rỗng vì <code>main</code> đã có y hệt thay đổi đó thì Git bỏ nó). (b) Không commit nào; rebase chỉ viết lại commit của nhánh feat. (c) <code>git checkout --theirs &lt;file&gt;</code>, vì khi rebase "theirs" là commit của bạn. Rồi <code>git add</code> và <code>git rebase --continue</code>.</details>

---

## 5. Rebase tương tác: dọn nhánh trước khi mở PR

### 5.1. Tình huống

Nhánh SEAT-03 của bạn:

```
7e4c178 fix typo                          ← sửa lỗi gõ cho commit đầu
e5e8b82 test(seat): cover hold expiry
f04294e feat(seat): add hold entity
a9acb9f docs: add readme                  ← main
```

Commit "fix typo" vừa không đúng quy ước, vừa là một **mảnh vá** cho commit `f04294e`. Người review đọc từng commit sẽ thấy một thứ sai rồi một thứ sửa. Ta muốn gộp nó vào `f04294e`.

### 5.2. Danh sách việc (todo list)

```bash
git rebase -i main
```

Git mở editor với nội dung (lấy từ lần chạy thật, đã lược phần chú thích dài):

```
pick f04294e # feat(seat): add hold entity
pick e5e8b82 # test(seat): cover hold expiry
pick 7e4c178 # fix typo

# Rebase a9acb9f..7e4c178 onto a9acb9f (3 commands)
#
# Commands:
# p, pick <commit> = use commit
# r, reword <commit> = use commit, but edit the commit message
# e, edit <commit> = use commit, but stop for amending
# s, squash <commit> = use commit, but meld into previous commit
# f, fixup [-C | -c] <commit> = like "squash" but keep only the previous
#                    commit's log message, unless -C is used, ...
# x, exec <command> = run command (the rest of the line) using shell
# b, break = stop here (continue rebase later with 'git rebase --continue')
# d, drop <commit> = remove commit
# ...
# If you remove a line here THAT COMMIT WILL BE LOST.
```

Đây là **kịch bản** Git sẽ chạy từ trên xuống (ngược thứ tự `git log`: cũ nhất ở trên). Bạn sửa kịch bản, lưu, đóng editor. Sửa thành:

```
pick f04294e # feat(seat): add hold entity
fixup 7e4c178 # fix typo
pick e5e8b82 # test(seat): cover hold expiry
```

(Di chuyển dòng "fix typo" lên ngay dưới commit cần vá, đổi `pick` thành `fixup`.) Kết quả:

```
35c5457 test(seat): cover hold expiry
404e344 feat(seat): add hold entity       ← đã chứa luôn bản vá
a9acb9f docs: add readme
```

| Lệnh | Dùng khi |
|---|---|
| `pick` | Giữ nguyên |
| `reword` | Sửa message (ví dụ message sai quy ước) |
| `edit` | Dừng lại để sửa nội dung commit (`git commit --amend`, rồi `git rebase --continue`) |
| `squash` | Gộp vào commit phía trên, **ghép cả hai message** |
| `fixup` | Gộp vào commit phía trên, **bỏ message** của commit này |
| `drop` | Bỏ commit |
| `exec ./mvnw -q test` | Chạy lệnh sau mỗi commit; lệnh lỗi thì rebase dừng lại. Cách hay để chắc **mọi** commit đều build được |

### 5.3. Cách nhanh: `--fixup` và `--autosquash`

Khi biết trước một thay đổi là bản vá cho commit nào, đánh dấu ngay lúc commit:

```bash
git commit -a --fixup=f04294e
git log --oneline
```
```
cc09b31 fixup! feat(seat): add hold entity
e5e8b82 test(seat): cover hold expiry
f04294e feat(seat): add hold entity
```
```bash
git rebase -i --autosquash main     # Git tự xếp và đổi thành fixup; bạn chỉ việc lưu, đóng
```
```
e659679 test(seat): cover hold expiry
056f3ed feat(seat): add hold entity
```

Chi tiết TicketHub: script `scripts/check-commit-msg.sh` **cố ý cho qua** message bắt đầu bằng `fixup! `, `squash! `, `amend! ` (và `Merge `, `Revert "`) để quy trình này không bị hook chặn.

> 💬 **Nói thật:** TicketHub squash merge nên mọi commit trên nhánh cuối cùng gộp thành một. Dọn nhánh bằng rebase tương tác vì vậy **không bắt buộc**. Nó đáng làm khi PR có nhiều commit và bạn muốn người review (kể cả chính bạn sau một tuần) đọc PR theo từng bước sạch sẽ.

---

## 6. Squash merge: cách TicketHub gộp vào `main`

### 6.1. Từng bước

Trên GitHub, nút "Squash and merge" làm điều tương đương các lệnh sau (thử lại trên repo `m1` ở trạng thái trước merge):

```bash
git switch main
git merge --squash feat/SEAT-01-event-seat-map
```
```
Automatic merge went well; stopped before committing as requested
Squash commit -- not updating HEAD
```
```bash
git status -s
```
```
A  src/Notes.txt
M  src/SeatMap.java
```

Git đã gộp ba chiều **vào index và working tree**, nhưng **không tạo commit** và **không ghi cha thứ hai**. Bạn tự commit:

```bash
git commit -m "feat(seat): add event seat map (#12)"
git log --oneline --graph --all
```
```
* 576ea37 feat(seat): add event seat map (#12)     ← main (S)
* 14e61a8 docs: add run command
| * 871b108 docs(seat): add notes                  ← feat (vẫn còn đó, không liên quan gì tới S)
| * a6cfcb1 fix(seat): limit columns to 40
|/
* dd2f64f docs: add readme
* 4827d98 feat(seat): add seat map limits
```

So sánh với merge ở mục 2.3:

```bash
git cat-file -p HEAD | head -3
```
```
tree c4a1984c1d0dbf36c227f80b8e6878b7a92e3129      ← CÙNG tree với merge commit bd66d6e!
parent 14e61a8b9d813a8b1ab4c53696b4841edee8825d     ← chỉ MỘT cha
author Hoc Vien <hocvien@example.com> 1798700460 +0700
```

Đây là điểm mấu chốt để hiểu ba cách gộp:

| | Merge commit | Rebase rồi fast-forward | Squash merge |
|---|---|---|---|
| Ảnh chụp cuối cùng (tree) | `c4a1984` | `c4a1984` | `c4a1984` |
| Số commit mới trên `main` | Các commit của nhánh + 1 merge commit | Bản chép của mọi commit nhánh | **Đúng 1** |
| Số cha của commit cuối | 2 | 1 | 1 |
| Lịch sử `main` | Rẽ nhánh rồi nối | Thẳng, chi tiết từng bước | Thẳng, mỗi story một dòng |
| Revert nguyên story | `git revert -m 1 <merge>` | Phải revert từng commit | `git revert <S>` |
| Chi tiết từng bước | Còn trên `main` | Còn trên `main` | Chỉ còn trong PR trên GitHub |
| TicketHub | ❌ tắt | ✅ cho phép (rebase merge) | ✅ **dùng mặc định** (ADR-0001) |

**Cả ba ra cùng một ảnh chụp code.** Chúng chỉ khác nhau ở **lịch sử** ghi lại cách đi tới ảnh chụp đó.

### 6.2. Hệ quả 1: Git không biết nhánh đã được gộp

```bash
git branch -d feat/SEAT-01-event-seat-map
```
```
error: the branch 'feat/SEAT-01-event-seat-map' is not fully merged
hint: If you are sure you want to delete it, run 'git branch -D feat/SEAT-01-event-seat-map'
```

`-d` chỉ xóa nếu đầu nhánh **nằm trong lịch sử** của nhánh hiện tại. Commit squash `S` có nội dung tương đương nhưng **không có quan hệ cha con** với `871b108`, nên Git cho rằng chưa gộp. Sau squash merge, xóa nhánh local bằng `-D`. Muốn chắc trước khi xóa: nếu nhánh đã được rebase lên `main` mới nhất trước khi squash (như ruleset "strict up-to-date" của TicketHub bắt buộc), thì `git diff main feat/...` sẽ **rỗng**.

### 6.3. Hệ quả 2: nhánh "chồng" lên nhánh đã squash

Bạn làm SEAT-04 (xác nhận đặt vé) trên nhánh tách ra **từ nhánh SEAT-03** (vì cần code của SEAT-03), trong lúc PR SEAT-03 chờ duyệt. Rồi SEAT-03 được squash merge:

```
* 416c297 feat(seat): add seat hold with TTL (#36)   ← main (chứa nội dung 6bbf0be + b64970f)
| * 8c1ffba feat(booking): add booking               ← feat/SEAT-04-confirm-booking
| * b64970f refactor(seat): rename ttl               ← feat/SEAT-03-hold-seat-ttl
| * 6bbf0be feat(seat): add ttl
|/
* 976b8f6 chore: init
```

`git rebase main` trên SEAT-04 sẽ chép **cả ba** commit, kể cả hai commit SEAT-03 mà `main` đã có (dưới dạng squash). Đã thử: conflict ngay commit đầu tiên.

```
CONFLICT (content): Merge conflict in Hold.java
error: could not apply 6bbf0be... feat(seat): add ttl
```

Cách đúng là chỉ chép **những commit của riêng SEAT-04**:

```bash
git rebase --abort
git rebase --onto main feat/SEAT-03-hold-seat-ttl feat/SEAT-04-confirm-booking
```
```
* 8a38bb9 feat(booking): add booking                 ← feat/SEAT-04-confirm-booking
* 416c297 feat(seat): add seat hold with TTL (#36)   ← main
```

Đọc lệnh: "lấy các commit **sau** `feat/SEAT-03-hold-seat-ttl` cho tới `feat/SEAT-04-confirm-booking`, đặt **lên** `main`". Vì vậy **đừng xóa nhánh SEAT-03 local** cho tới khi đã rebase xong nhánh chồng lên nó (hoặc ghi lại mã commit đầu nhánh SEAT-03).

---

## 7. Cherry-pick: nhặt đúng một commit

### 7.1. Tình huống

TicketHub đã phát hành `v0.1.0`. Trên `main` có thêm tính năng tìm kiếm (chưa muốn phát hành) và một bản sửa lỗi in hàng cuối (muốn phát hành ngay dưới dạng `v0.1.1`). Ta có nhánh `release/0.1` tạo từ tag `v0.1.0` (ADR-0001 nói sẽ dùng nhánh `release/x.y` tạm thời nếu cần sửa bản cũ).

```
* 7427952 (main) fix(seat): print last row
* 820ef4e feat(event): add event search
* cd9e6f0 (tag: v0.1.0, release/0.1) feat(seat): add seat map
```

### 7.2. Thực hiện

```bash
git switch release/0.1
git cherry-pick -x main          # main đang trỏ đúng vào commit sửa lỗi; thường bạn ghi mã commit
```
```
[release/0.1 2594e33] fix(seat): print last row
 1 file changed, 1 insertion(+)
```
```
* 2594e33 (HEAD -> release/0.1) fix(seat): print last row
| * 7427952 (main) fix(seat): print last row
| * 820ef4e feat(event): add event search
|/
* cd9e6f0 (tag: v0.1.0) feat(seat): add seat map
```

Cherry-pick lấy **thay đổi** mà commit đó tạo ra (so với cha của nó), áp vào chỗ bạn đứng, và tạo **commit mới** (`2594e33` khác `7427952`). Bên trong là merge ba chiều với base = cha của commit được nhặt, nên có thể conflict và giải như mục 3. Tùy chọn `-x` thêm vào message dòng truy vết:

```
fix(seat): print last row

(cherry picked from commit 742795292f7accbd3567825670018ccfb419eb58)
```

### 7.3. Khi nào không nên

Cherry-pick tạo **hai commit cùng nội dung, khác mã**. Dùng nhiều thì lịch sử đầy bản sao, và sau này gộp hai nhánh có thể conflict với chính mình. Dùng cho: đưa bản sửa sang nhánh release, cứu một commit từ nhánh hỏng. Không dùng thay cho merge/rebase thường ngày.

---

## 8. Stash: cất tạm việc dở

### 8.1. Từng bước

Tình huống thứ Tư ở mục 1. Trên nhánh SEAT-03 bạn có: `Hold.java` sửa chưa stage, `Seat.java` sửa đã stage, `HoldQueue.java` mới (untracked).

```bash
git status -s
```
```
 M Hold.java
M  Seat.java
?? HoldQueue.java
```
```bash
git stash push -m "SEAT-03 dang do"
git status -s
```
```
Saved working directory and index state On feat/SEAT-03-hold-seat-ttl: SEAT-03 dang do
?? HoldQueue.java
```

**Bẫy 1:** file **untracked** không được cất. `HoldQueue.java` vẫn nằm đó và sẽ đi theo bạn sang nhánh khác. Dùng `git stash push -u` (`--include-untracked`) để cất cả file mới.

```bash
git stash list
# stash@{0}: On feat/SEAT-03-hold-seat-ttl: SEAT-03 dang do
```

Giờ working tree sạch (trừ file untracked nếu không dùng `-u`). Bạn chuyển sang nhánh `fix/...`, sửa lỗi, commit, push, quay lại, rồi:

```bash
git stash pop
git status -s
```
```
 M Hold.java
 M Seat.java
?? HoldQueue.java
```

**Bẫy 2:** `Seat.java` lúc cất là **đã stage** (`M `), lấy ra thành **chưa stage** (` M`). Muốn khôi phục cả trạng thái index, dùng `git stash pop --index`.

### 8.2. Bên trong: stash là commit

```bash
git log --oneline --graph stash@{0} -3
```
```
*   da70047 On feat/SEAT-03-hold-seat-ttl: SEAT-03 dang do
|\
| * 0af4946 index on feat/SEAT-03-hold-seat-ttl: d26f4f0 feat(seat): add hold and seat
|/
* d26f4f0 feat(seat): add hold and seat
```

Mỗi lần stash, Git tạo một commit cho **index** và một commit cho **working tree** (có hai cha: HEAD lúc đó và commit index), rồi lưu vào ref đặc biệt `refs/stash`. Với `-u`, có thêm commit thứ ba chứa file untracked (commit working tree khi đó có **ba** cha). Vì là commit, stash cũng cứu được khi lỡ tay (mục 11).

### 8.3. `stash pop` bị conflict

Nếu trong lúc cất, nhánh đã có commit mới đụng cùng chỗ, `pop` sẽ conflict:

```
CONFLICT (content): Merge conflict in Hold.java
...
The stash entry is kept in case you need it again.
```

Git **không xóa** stash khi pop thất bại. Giải conflict như mục 3, rồi tự `git stash drop`.

### 8.4. Các cách thay thế

- **Commit tạm:** `git commit -am "wip"` trên nhánh story, sau này sửa bằng `--amend` hoặc gộp bằng rebase tương tác. Rõ ràng hơn stash vì nó nằm ngay trên nhánh, không bị quên trong `stash list`. Hook commit-msg của TicketHub sẽ chặn message `wip`, nên viết đúng quy ước (ví dụ `feat(seat): add hold queue skeleton`), hoặc dùng `--no-verify` cho commit tạm mà bạn **chắc chắn** sẽ gộp lại trước khi push.
- **`git worktree add ../tickethub-fix main`:** tạo thêm một thư mục làm việc thứ hai dùng chung kho `.git`, để sửa lỗi gấp ở thư mục kia mà không cần đụng vào việc dở.

---

## 9. Reset: dời nhãn nhánh, và tùy chọn ghi đè hai khu vực còn lại

### 9.1. Khác `switch` thế nào?

- `git switch X`: dời **HEAD** sang nhánh khác. Các nhánh đứng yên.
- `git reset <commit>`: giữ HEAD ở nhánh hiện tại, **dời chính nhãn nhánh** sang commit khác. Tùy chế độ, chép thêm commit đó vào index và working tree.

### 9.2. Ba chế độ, thử trên cùng một trạng thái

Repo có 3 commit: `v1`, `v2`, `v3` (file `Seat.java` chứa đúng chữ đó). Chạy `git reset --<chế độ> HEAD~1` trên ba bản sao:

```
Trước:   v1 ── v2 ── v3 ◄── main ◄── HEAD        Index: v3   Working: v3
```

| Chế độ | Nhánh trỏ về | Index | Working | `git status -s` sau đó | Dùng khi |
|---|---|---|---|---|---|
| `--soft` | `v2` | **v3** (giữ) | **v3** (giữ) | `M  Seat.java` | Gộp vài commit cuối thành một: `reset --soft HEAD~3` rồi commit lại |
| `--mixed` (mặc định) | `v2` | v2 | **v3** (giữ) | ` M Seat.java` | Bỏ commit, giữ thay đổi để chọn lại xem stage gì |
| `--hard` | `v2` | v2 | v2 | (trống) | Bỏ hẳn commit **và** mọi thay đổi chưa commit |

```
Sau (cả ba):  v1 ── v2 ◄── main ◄── HEAD
                     └── v3   (không nhánh nào trỏ tới, vẫn còn trong kho)
```

### 9.3. `--hard` mất gì, giữ gì?

- **Commit** `v3`: **chưa mất**. Ngay sau reset, `git reflog` có dòng `0c88498 HEAD@{1}: commit: feat(seat): v3`, và `git reset --hard HEAD@{1}` đưa mọi thứ về như cũ (đã thử).
- **Thay đổi đã `add` nhưng chưa commit:** blob đã nằm trong kho từ lúc `add`, nên **vẫn tìm lại được**, dù khó hơn (mục 11, kịch bản 6).
- **Thay đổi chưa từng `add`:** **mất hẳn**. Git chưa bao giờ có bản sao của nó.

Vì vậy `--hard` là lệnh duy nhất trong mục này phải dừng lại suy nghĩ: chạy `git status` và `git stash` trước nếu còn việc chưa commit.

---

## 10. Revert: đảo ngược bằng một commit mới

### 10.1. Tình huống

Story SEAT-01 đã squash merge vào `main` (commit `#35`), rồi SEAT-03 merge tiếp (`#36`). Phát hiện `#35` gây lỗi nghiêm trọng. `main` đã ở trên GitHub, được bảo vệ, chặn force-push: **không thể** `reset`. Cách đúng là tạo một commit **làm ngược lại** `#35`.

```bash
git log --oneline
```
```
f86ef19 feat(seat): add seat hold with TTL (#36)
e9526c2 feat(seat): add event seat map (#35)
09e00cb feat(domain): add SeatCode, Money and Seat (#33)
```
```bash
git revert --no-edit e9526c2
```
```
[main 6a1d6c9] Revert "feat(seat): add event seat map (#35)"
 1 file changed, 1 deletion(-)
 delete mode 100644 SeatMap.java
```
```
6a1d6c9 Revert "feat(seat): add event seat map (#35)"
f86ef19 feat(seat): add seat hold with TTL (#36)
e9526c2 feat(seat): add event seat map (#35)
09e00cb feat(domain): add SeatCode, Money and Seat (#33)
```

Message mặc định:

```
Revert "feat(seat): add event seat map (#35)"

This reverts commit e9526c2f6cd27ca7c8e0231f051c0703608f8115.
```

Lịch sử **không bị viết lại**: `#35` vẫn đó, có thêm một commit đảo ngược nó. Ai đã pull `main` cứ pull tiếp bình thường. Nhờ squash merge, **revert một story = revert đúng một commit**. Đây là một trong những lý do ADR-0001 chọn squash. (Trong TicketHub, việc revert cũng phải đi qua nhánh và PR như mọi thay đổi khác. Script kiểm tra commit message cho qua prefix `Revert "` mà Git tự sinh.)

### 10.2. Những điều cần biết

- **Revert cũng là merge ba chiều** (base = commit bị revert, "theirs" = cha của nó), nên **có thể conflict** nếu các commit sau đã sửa cùng chỗ. Đã thử: revert `v2` khi `v3` đã đổi cùng dòng thì conflict, Git hướng dẫn `git revert --continue` sau khi giải xong.
- **Revert một merge commit** phải nói rõ giữ bên nào làm "dòng chính":
  ```
  error: commit bd66d6e... is a merge but no -m option was given.
  ```
  `git revert -m 1 <merge>` nghĩa là "coi cha thứ nhất (`main`) là dòng chính, bỏ những gì nhánh kia mang vào". TicketHub không có merge commit nên ít gặp.

### 10.3. Reset hay revert?

| | `reset` | `revert` |
|---|---|---|
| Cách làm | Dời nhãn nhánh lùi lại, commit sau "biến mất" | Thêm commit mới làm ngược lại |
| Viết lại lịch sử | Có | Không |
| Dùng cho commit đã push lên nhánh chung | ❌ Không (và `main` của TicketHub chặn force-push) | ✅ Có |
| Dùng cho commit chưa push / nhánh riêng | ✅ Có | Được, nhưng để lại dấu vết thừa |

---

## 11. Reflog và cứu hộ

### 11.1. Vì sao gần như không mất được gì đã commit?

Ba lý do, đều từ [G1.01](01-git-co-ban.md):

1. Commit, tree, blob là object **bất biến**. Không lệnh thường ngày nào **xóa** object; chúng chỉ dời nhãn.
2. **Reflog** ghi lại mọi lần HEAD và mỗi nhánh di chuyển, kèm mã commit trước đó.
3. Object không ai trỏ tới chỉ bị dọn khi `git gc` chạy **và** đã quá hạn. Mặc định: mục reflog được giữ 90 ngày, mục reflog trỏ tới commit không còn thuộc nhánh nào được giữ 30 ngày, object "mồ côi" phải cũ hơn 2 tuần mới bị xóa.

Reflog là **cục bộ**: chỉ máy bạn có, không push lên GitHub, không có trong bản clone mới. Clone lại repo để "sửa lỗi" chính là vứt bỏ cuốn nhật ký cứu hộ của bạn.

### 11.2. Sổ tay cứu hộ (mọi kịch bản đã thử thật)

**Kịch bản 1: `reset --hard` lùi quá tay.**

```bash
git reflog -3
```
```
fa02024 HEAD@{0}: reset: moving to HEAD~1
0c88498 HEAD@{1}: commit: feat(seat): v3
fa02024 HEAD@{2}: commit: feat(seat): v2
```
```bash
git reset --hard HEAD@{1}        # HEAD is now at 0c88498 feat(seat): v3
```

**Kịch bản 2: xóa nhầm nhánh chưa merge.** Git in sẵn mã commit khi xóa (`Deleted branch feat/SEAT-03-hold-seat-ttl (was e127eeb).`). Nếu đã trôi mất dòng đó, reflog của HEAD còn ghi lần cuối bạn đứng trên nhánh:

```
a9acb9f HEAD@{0}: checkout: moving from feat/SEAT-03-hold-seat-ttl to main
e127eeb HEAD@{1}: checkout: moving from main to feat/SEAT-03-hold-seat-ttl
```
```bash
git branch feat/SEAT-03-hold-seat-ttl e127eeb
```

**Kịch bản 3: commit nhầm lên `main` local (chưa push).** `git status` báo `ahead of 'origin/main' by 1 commit`.

```bash
git branch feat/SEAT-03-hold-seat-ttl     # 1. đặt nhãn mới vào commit vừa làm
git reset --hard origin/main              # 2. kéo main về đúng như GitHub
git switch feat/SEAT-03-hold-seat-ttl     # 3. làm tiếp trên nhánh đúng
```
```
Trước:  a9acb9f ── e127eeb ◄── main ◄── HEAD        origin/main → a9acb9f
Sau:    a9acb9f ◄── main, origin/main
             └── e127eeb ◄── feat/SEAT-03-hold-seat-ttl ◄── HEAD
```

Nhớ đã commit lúc `main` đã có thay đổi chưa commit khác thì dùng `reset --hard` cẩn thận (kiểm tra `git status` trước).

**Kịch bản 4: commit đúng nhưng lên nhầm nhánh story khác.** Ở nhánh đúng: `git cherry-pick <mã>`. Quay lại nhánh nhầm: `git reset --hard HEAD~1` (nếu đó là commit cuối và chưa push).

**Kịch bản 5: rebase xong thấy hỏng, muốn quay lại như trước rebase.**

```bash
git reset --hard ORIG_HEAD        # ngay sau rebase; nếu đã làm thêm lệnh khác, tìm trong reflog
```

Trong reflog, tìm dòng **ngay trước** `rebase (start)`, đó là đầu nhánh cũ.

**Kịch bản 6: đã `git add` rồi lỡ `reset --hard` (chưa commit).** Blob đã vào kho lúc `add`, nhưng không commit nào trỏ tới:

```bash
git fsck --lost-found
```
```
dangling blob 39dbf21551fd4d7cd58b21dbf1ae15c89d000046
```
```bash
git cat-file -p 39dbf21     # v5-added  ← nội dung tìm lại được
```

Không có tên file, nên với nhiều file bạn phải mở từng blob ra nhận diện. Mệt, nhưng vẫn hơn mất.

**Kịch bản 7: `git stash drop` nhầm.** Git in mã khi drop:

```
Dropped refs/stash@{0} (2c69a82a63a0f7568ce1bd61308727400112126f)
```
```bash
git stash apply 2c69a82
```

Trôi mất dòng đó thì tìm commit "mồ côi" của stash: `git fsck --no-reflog | grep "dangling commit"`, rồi `git log -1 <mã>` từng cái để tìm dòng `On <nhánh>: <tên stash>`.

**Kịch bản 8: thay đổi chưa từng `add`, rồi `restore`/`reset --hard`.** Không cứu được bằng Git. (IDE như IntelliJ có "Local History" riêng, đôi khi cứu được.)

**Kịch bản 9: push nhầm bí mật lên GitHub.** Không phải chuyện của reflog. Coi bí mật đã lộ: **thu hồi và đổi ngay**. Sau đó mới tính xóa khỏi lịch sử (`git filter-repo`), và vì `main` của TicketHub chặn force-push, việc đó cần tạm gỡ ruleset. Phòng hơn chữa: [G1.01](01-git-co-ban.md) mục 7.

> ✅ **Tự kiểm tra 11.** Xếp các tình huống sau theo **khả năng cứu** (dễ → không cứu được): (a) thay đổi chưa add rồi `git restore`; (b) xóa nhánh đã có 5 commit; (c) `reset --hard` sau khi đã `git add`; (d) `rebase` hỏng.
> <details><summary>Đáp án</summary>(b) và (d) dễ nhất: commit còn nguyên, chỉ cần reflog (hoặc <code>ORIG_HEAD</code> với rebase). (c) cứu được bằng <code>git fsck --lost-found</code>, nhưng mất tên file. (a) không cứu được bằng Git.</details>

---

## 12. Bisect: tìm commit gây lỗi bằng tìm kiếm nhị phân

### 12.1. Tình huống

Test về số hàng ghế đang đỏ. Ở `v0.1.0` còn xanh. Giữa hai mốc có 15 commit. Thử từng commit thì tệ nhất 15 lần. **Tìm kiếm nhị phân** ([G0.12](../gd0-nen-tang/12-sap-xep-tim-kiem.md)) chỉ cần khoảng log₂ 15 ≈ 4 lần.

### 12.2. Tự động hoàn toàn với `bisect run`

Repo thử: 16 commit, lỗi (`MAX_ROWS=26` bị đổi thành `0`) được đưa vào ở commit "change 11". Script kiểm tra trả **0 nếu tốt**, **khác 0 nếu hỏng**:

```sh
#!/bin/sh
# check.sh: thoát 0 nếu tốt, 1 nếu hỏng
grep -q 'MAX_ROWS=26' config.txt
```

```bash
git bisect start
git bisect bad                  # commit hiện tại hỏng
git bisect good v0.1.0          # bản này còn tốt
git bisect run ../check.sh
```
```
Bisecting: 7 revisions left to test after this (roughly 3 steps)
[d57da3e…] chore: change 7
running '../check.sh'
Bisecting: 3 revisions left to test after this (roughly 2 steps)
[8294bcc…] chore: change 11
running '../check.sh'
Bisecting: 1 revision left to test after this (roughly 1 step)
[3383982…] chore: change 9
running '../check.sh'
Bisecting: 0 revisions left to test after this (roughly 0 steps)
[641e24e…] chore: change 10
running '../check.sh'
8294bcccb67511126a489f27e9e4869d65837f29 is the first bad commit
```
```bash
git bisect reset                # quay về nhánh ban đầu
```

Theo dõi khoảng tìm kiếm:

| Lần | Thử | Kết quả | Khoảng còn lại chứa commit lỗi |
|---|---|---|---|
| 1 | change 7 | tốt | change 8 … 15 |
| 2 | change 11 | hỏng | change 8 … 11 |
| 3 | change 9 | tốt | change 10 … 11 |
| 4 | change 10 | tốt | **change 11** |

4 lần chạy script cho 15 commit. Với TicketHub, script là `./mvnw -q test` (hoặc chỉ chạy một test cụ thể cho nhanh). Mã thoát `125` nghĩa là "commit này không kiểm tra được, bỏ qua".

### 12.3. Vì sao "mỗi commit trên `main` phải build được"

Nếu một commit ở giữa không biên dịch được, `bisect run` sẽ coi nó là "hỏng" và chỉ sai thủ phạm. Squash merge giúp ở đây: mỗi commit trên `main` là một PR đã qua CI `./mvnw verify`, nên mọi điểm `bisect` dừng lại đều build được.

---

## 13. Luyện tập

Mỗi bài có **kết quả mong đợi** để tự đối chiếu. **Quy tắc tự học:** kẹt quá 20 phút thì mở gợi ý, vẫn kẹt mới mở lời giải; đã mở lời giải thì xóa repo thử, làm lại từ đầu.

### Bài 1: vẽ đồ thị trước khi chạy

Từ đồ thị "trước" của mục 2.3 (A–B–C trên `main`, D–E trên feat tách từ B), **vẽ ra giấy** đồ thị sau mỗi thao tác (làm độc lập, mỗi lần bắt đầu lại từ trạng thái "trước"):

1. Đứng ở `main`: `git merge feat`
2. Đứng ở `feat`: `git rebase main`
3. Đứng ở `main`: `git merge --squash feat` rồi `git commit`
4. Đứng ở `feat`: `git reset --soft B` rồi `git commit -m "feat: combined"`

Rồi chạy thật trên bản sao của repo `m1` (`cp -r m1 m1-thu`) để kiểm tra.

<details>
<summary>🔑 Đáp án</summary>

```
1. A ── B ── C ─────── M ◄── main          (M có 2 cha: C và E)
          \           /
           D ── E ───┘ ◄── feat

2. A ── B ── C ◄── main
              \
               D' ── E' ◄── feat

3. A ── B ── C ── S ◄── main               (S có 1 cha: C; tree giống M ở câu 1)
          \
           D ── E ◄── feat

4. A ── B ── C ◄── main
          \
           F ◄── feat                      (F chứa D + E; D, E chỉ còn trong reflog)
```

Câu 4 là cách "tự squash" trên nhánh của mình mà không cần rebase tương tác.

</details>

### Bài 2: conflict và đảo ours/theirs

Dựng repo `c1` như mục 3.2. Làm **hai lần** (lần hai bắt đầu từ bản sao mới):

- Lần 1: đứng ở `main`, `git merge feat/SEAT-02-render-seat-map`, giải bằng cách **giữ bản của nhánh feat** (20) chỉ bằng một lệnh `checkout`.
- Lần 2: đứng ở feat, `git rebase main`, giải bằng cách **giữ bản của nhánh feat** (20) chỉ bằng một lệnh `checkout`.

Kết quả mong đợi: cả hai lần, `git show HEAD:src/SeatMap.java | sed -n 2p` in `  static final int MAX_ROWS = 20;`.

<details>
<summary>💡 Gợi ý</summary>

Bảng ở mục 4.4. Bên nào là "ours" phụ thuộc lệnh đang chạy, không phụ thuộc nhánh nào "của bạn".

</details>

<details>
<summary>🔑 Lời giải</summary>

```bash
# Lần 1 (merge, đứng ở main): feat là theirs
git checkout --theirs src/SeatMap.java
git add src/SeatMap.java
git commit --no-edit

# Lần 2 (rebase, đứng ở feat): commit của feat đang được chép là theirs
git checkout --theirs src/SeatMap.java
git add src/SeatMap.java
git rebase --continue
```

Trùng hợp thú vị: **cả hai lần đều là `--theirs`**, nhưng vì hai lý do khác nhau. Lần 1, theirs là nhánh được gộp vào. Lần 2, theirs là commit đang được chép lại. Nếu lần 2 bạn nghĩ "giữ bản của mình = `--ours`", bạn sẽ lấy nhầm bản `main` (30). Tệ hơn: khi đó commit của bạn không còn thay đổi gì so với `main`, và (đã thử trên Git 2.54) `git rebase --continue` **lặng lẽ bỏ commit rỗng đó**, vẫn in `Successfully rebased`. Nhánh feat trỏ đúng vào `main`, commit `fix(seat): cap rows at 20…` biến mất khỏi nhánh (chỉ còn trong reflog). Không có cảnh báo nào, nên sau mỗi lần rebase hãy nhìn lại `git log --oneline main..HEAD`.

</details>

### Bài 3: dọn nhánh bằng rebase tương tác

Tạo nhánh có 4 commit theo thứ tự: `feat(seat): add hold entity`, `wip`, `test(seat): cover hold expiry`, `fix typo in hold`. (Repo thử không có hook nên message nào cũng commit được.) Dùng **một** lần `git rebase -i` để còn đúng 2 commit: `feat(seat): add hold entity` (đã gồm `wip` và `fix typo in hold`) và `test(seat): cover hold expiry`.

Kết quả mong đợi: `git log --oneline main..HEAD` có đúng 2 dòng, và `git diff <đầu nhánh trước khi rebase> HEAD` **rỗng** (nội dung cuối không đổi).

<details>
<summary>🔑 Lời giải</summary>

Todo list:

```
pick <a> feat(seat): add hold entity
fixup <b> wip
fixup <d> fix typo in hold
pick <c> test(seat): cover hold expiry
```

Kiểm tra nội dung không đổi: `git diff ORIG_HEAD HEAD` (rỗng). Nếu `fix typo in hold` sửa đúng dòng mà commit test cũng sửa, việc dời nó lên trước có thể gây conflict; khi đó giải như mục 3 hoặc để nó `fixup` vào commit gần nhất phía dưới thay vì dời lên.

</details>

### Bài 4: diễn tập cứu hộ

Trên một repo thử có ít nhất 4 commit, làm lần lượt và **tự cứu** sau mỗi bước, không clone lại:

1. `git reset --hard HEAD~3`
2. Tạo nhánh `x` có 1 commit, về `main`, `git branch -D x`.
3. Sửa một file, `git add`, rồi `git reset --hard`.
4. `git stash`, rồi `git stash drop`.

Kết quả mong đợi: sau mỗi bước, bạn lấy lại được đúng commit/nhánh/nội dung/stash vừa mất.

<details>
<summary>🔑 Lời giải</summary>

1. `git reflog`, rồi `git reset --hard HEAD@{1}`.
2. Đọc mã trong dòng `Deleted branch x (was …)`, hoặc tìm trong `git reflog`; `git branch x <mã>`.
3. `git fsck --lost-found`, rồi `git cat-file -p <mã blob>` và chép nội dung ra file.
4. Đọc mã trong dòng `Dropped refs/stash@{0} (…)`; `git stash apply <mã>`.

</details>

### Bài 5: bisect

Dựng repo theo mục 12.2 nhưng đặt lỗi ở commit "change 4" thay vì 11. **Dự đoán** trước dãy commit mà `bisect run` sẽ thử, rồi chạy để kiểm tra.

<details>
<summary>🔑 Lời giải</summary>

Lần chạy thật cho dãy sau:

| Lần | Thử | Kết quả | Khoảng còn lại chứa commit lỗi |
|---|---|---|---|
| 1 | change 7 | hỏng | change 1 … 7 |
| 2 | change 3 | tốt | change 4 … 7 |
| 3 | change 5 | hỏng | change 4 … 5 |
| 4 | change 4 | hỏng | **change 4** |

Kết luận `… is the first bad commit` trỏ vào change 4 sau 4 lần thử (≈ log₂ 15). Nếu dự đoán của bạn lệch một bậc ở bước 2 hoặc 3 thì không sao: Git chọn điểm giữa theo số commit còn lại, cách làm tròn có thể khác cách bạn chia. Điều cần kiểm là số lần thử và kết luận. Nhớ `git bisect reset` khi xong.

</details>

---

## 14. Áp dụng vào TicketHub

### 14.1. Cập nhật nhánh khi `main` đã đi tiếp

Ruleset `protect-main` yêu cầu nhánh chứa `main` mới nhất mới được merge. Quy trình theo ADR-0001 ("cập nhật nhánh bằng rebase, không merge `main` vào nhánh"):

```bash
git fetch                                  # cập nhật sổ tay origin/main
git rebase origin/main                     # chép commit của bạn lên main mới nhất
# conflict? → giải theo mục 3.5 (nhớ: ours = main, theirs = commit của bạn) → git add → git rebase --continue
./mvnw verify                              # gộp xong phải chạy lại toàn bộ kiểm tra
git push --force-with-lease --force-if-includes   # hoặc alias git pushf (mục 4.5)
```

**Vì sao `origin/main` mà không phải `main`?** Vì bạn không làm việc trên `main` local, nó có thể đã cũ. `origin/main` sau `fetch` mới phản ánh GitHub. (Nút "Update branch" trên trang PR của GitHub cũng làm được việc này, có lựa chọn cập nhật bằng rebase; nhưng tự làm trên máy cho phép bạn chạy `./mvnw verify` trước khi push.)

### 14.2. Quyết định: tần suất cập nhật

| Phương án | Ưu | Nhược |
|---|---|---|
| Chỉ rebase một lần lúc sắp merge | Ít thao tác | Conflict dồn lại, khó giải |
| **Rebase mỗi sáng và ngay khi có PR khác vừa merge** | Conflict nhỏ, giải khi còn nhớ ngữ cảnh | Thêm vài lệnh mỗi ngày |
| Merge `main` vào nhánh | Giải conflict một lần | Trái ADR-0001; nhánh có merge commit lạ trong PR |

Chọn phương án giữa, đi cùng quy tắc "nhánh sống tối đa 3 ngày" của ADR-0001. Nhánh càng ngắn, conflict càng ít; đó là lý do thật của quy tắc 3 ngày.

### 14.3. Sau khi PR được squash merge

```bash
git switch main
git pull                                    # tua nhanh: nhận commit squash "feat(...): ... (#NN)"
git fetch --prune                           # bỏ các origin/<nhánh> mà GitHub đã xóa
git branch -vv                              # nhánh vừa merge hiện [origin/...: gone]
git branch -D feat/SEAT-03-hold-seat-ttl    # -D, vì Git không nhận ra squash là "đã gộp" (mục 6.2)
```

Đã chạy thử: sau `fetch --prune`, `git branch -vv` hiện `[origin/feat/SEAT-03-hold-seat-ttl: gone]`, và `git branch -d` báo `not fully merged` dù nội dung đã ở trên `main`. Repo TicketHub bật "tự xóa nhánh sau khi merge" trên GitHub, nên bạn chỉ cần dọn ở máy mình.

Nếu bạn đang có nhánh chồng lên nhánh vừa merge: `git rebase --onto origin/main <nhánh-cũ> <nhánh-mới>` **trước** khi xóa nhánh cũ (mục 6.3).

### 14.4. Sửa lỗi gấp giữa chừng (tình huống thứ Tư)

```bash
git stash push -u -m "SEAT-03 dang do"       # -u: cất cả file mới
git switch main && git pull
git switch -c fix/SEAT-02-wrong-row-letter
# ... sửa, test, commit, push, mở PR ...
git switch feat/SEAT-03-hold-seat-ttl
git stash pop --index                        # --index: khôi phục cả phần đã stage
```

Khi PR sửa lỗi được merge, nhớ `git fetch && git rebase origin/main` trên nhánh SEAT-03 để nhận bản sửa.

### 14.5. Ghi chú cho PR

Khi PR của bạn phải giải conflict không hiển nhiên (như `MAX_ROWS` ở mục 3), ghi một dòng trong phần "Thay đổi gì và vì sao" của PR template: giải thế nào và vì sao. Người đọc lịch sử sau này sẽ không thấy conflict (squash xóa dấu vết), chỉ PR còn lưu lại lý do.

---

## 15. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| `git push --force` sau rebase | Xóa commit người khác (hoặc của chính bạn từ máy khác) trên remote | `--force-with-lease --force-if-includes` |
| Tin rằng `--force-with-lease` luôn an toàn | `fetch` ngầm làm "lease" khớp, commit lạ vẫn bị ghi đè (mục 4.5) | Thêm `--force-if-includes` |
| Rebase nhánh người khác đang dùng | Lịch sử hai bên lệch, commit trùng lặp | Chỉ rebase nhánh của riêng mình |
| Giải conflict bằng "giữ bên mình" mà không đọc bên kia | Mất thay đổi của người kia, bug âm thầm | Đọc cả ba bản (zdiff3), hiểu ý định, chạy test |
| Dùng `--ours` khi rebase để "giữ bản của mình" | Khi rebase, ours là `main` | Nhớ bảng đảo nghĩa ở mục 4.4 |
| Để sót dấu `<<<<<<<` | `git add` không chặn | `git diff --cached --check` |
| Nghĩ hai thay đổi khác dòng thì không bao giờ conflict | Dòng sát nhau vẫn conflict; khác xa nhau vẫn có thể sai logic | Luôn chạy test sau khi gộp |
| `git branch -d` sau squash merge rồi hoang mang | Squash không ghi quan hệ cha con | `-D`, sau khi chắc `git diff main <nhánh>` rỗng |
| `git rebase main` cho nhánh chồng lên nhánh đã squash | Chép lại cả commit đã có trên `main`, conflict vô lý | `git rebase --onto main <nhánh-cũ> <nhánh-mới>` |
| `stash` rồi quên; hoặc tưởng `stash` cất cả file mới | Untracked không được cất nếu thiếu `-u` | `stash push -u -m "..."`, xem `stash list` định kỳ |
| `reset --hard` khi còn việc chưa add | Mất hẳn, không cứu được | `git status` trước; `git stash -u` nếu cần |
| `reset` commit đã push lên `main` | Không push được (chặn force-push), và sai về nguyên tắc | `git revert` qua một PR |
| Clone lại repo khi "lỡ tay" | Vứt bỏ reflog, thứ có thể cứu bạn | `git reflog` trước tiên |
| Nhánh sống 2 tuần | Conflict khổng lồ, rebase giải từng commit một | Nhánh ≤ 3 ngày, rebase hằng ngày |

---

## 16. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Merge và rebase khác nhau thế nào? Khi nào dùng cái nào?</summary>

Cả hai đều gộp thay đổi của hai nhánh, bên dưới đều dùng merge ba chiều. **Merge** tạo commit có hai cha, giữ nguyên các commit cũ và lịch sử thật (song song). **Rebase** chép lại các commit của nhánh lên đầu nhánh kia, tạo commit mới (mã mới), lịch sử thẳng như thể làm tuần tự. Dùng rebase để cập nhật nhánh **riêng** trước khi gộp (lịch sử sạch, dễ review); dùng merge khi nhánh được **chia sẻ** (không được viết lại lịch sử), hoặc khi team muốn giữ dấu vết điểm gộp. Ví dụ dự án của tôi: rebase nhánh story lên `origin/main`, gộp vào `main` bằng squash merge, ruleset bắt lịch sử thẳng.

</details>

<details>
<summary><b>Q2.</b> Merge base là gì và vì sao merge cần nó?</summary>

Là commit chung gần nhất của hai nhánh (`git merge-base A B`). Merge so **ba** phiên bản: base, bên A, bên B. Nhờ có base, Git biết **bên nào đã sửa** một đoạn: chỉ một bên khác base thì lấy bên đó; cả hai khác base theo hai cách khác nhau thì conflict. Chỉ có hai phiên bản thì Git không phân biệt được "A thêm dòng" với "B xóa dòng".

</details>

<details>
<summary><b>Q3.</b> Khi rebase gặp conflict, "ours" và "theirs" là gì?</summary>

Đảo so với merge. Rebase đặt HEAD lên đầu nhánh đích (ví dụ `main`), rồi chép từng commit của bạn vào. Vì vậy `ours`/`HEAD` là nhánh đích đã cộng các commit đã chép xong, còn `theirs` là commit của bạn đang được chép. Muốn giữ bản của mình khi rebase: `git checkout --theirs <file>`.

</details>

<details>
<summary><b>Q4.</b> <code>git reset --soft</code>, <code>--mixed</code>, <code>--hard</code> khác nhau ra sao? <code>reset</code> khác <code>revert</code> ra sao?</summary>

Cả ba dời nhãn nhánh hiện tại về commit chỉ định. `--soft` giữ index và working tree (thay đổi vẫn đã stage); `--mixed` (mặc định) chép commit đó vào index, giữ working tree (thay đổi thành chưa stage); `--hard` chép vào cả index và working tree (thay đổi chưa commit bị ghi đè). `reset` viết lại lịch sử nên chỉ dùng cho commit chưa chia sẻ; `revert` tạo commit mới đảo ngược, không viết lại lịch sử, dùng cho commit đã push lên nhánh chung.

</details>

<details>
<summary><b>Q5.</b> Bạn lỡ <code>git reset --hard</code> mất 3 commit chưa push. Cứu thế nào?</summary>

`git reflog` để xem HEAD trước khi reset (dòng ngay dưới `reset: moving to ...`), rồi `git reset --hard HEAD@{n}` hoặc `git branch rescue <mã>`. Commit chưa bị xóa vì object bất biến; Git chỉ dọn object không ai trỏ tới sau khi hết hạn (mặc định reflog của commit không còn thuộc nhánh nào giữ 30 ngày). Nếu thứ bị mất là thay đổi đã `add` nhưng chưa commit, dùng `git fsck --lost-found` để tìm blob "mồ côi".

</details>

<details>
<summary><b>Q6.</b> <code>--force-with-lease</code> bảo vệ được gì và không bảo vệ được gì?</summary>

Nó chỉ ghi đè nếu nhánh trên remote vẫn ở đúng vị trí mà remote-tracking branch local đang ghi, nên chặn được trường hợp ai đó push thêm mà bạn chưa `fetch`. Nhưng nếu bạn (hoặc IDE) đã `fetch` mà chưa gộp commit mới vào nhánh mình, "lease" khớp và commit đó vẫn bị ghi đè. `--force-if-includes` (Git 2.30+) bổ sung kiểm tra rằng đầu nhánh remote thực sự đã nằm trong lịch sử local (qua reflog), chặn được trường hợp này.

</details>

---

## 17. Ôn tập

### 17.1. Tóm tắt (đọc lại sau 1 ngày)

- Merge ba chiều so **base / ours / theirs** từng đoạn; chỉ conflict khi cả hai bên sửa cùng (hoặc sát) chỗ theo hai cách khác nhau. Gộp xong luôn chạy test.
- Conflict: index giữ 3 stage (1 base, 2 ours, 3 theirs); bật `merge.conflictStyle zdiff3`; giải theo 6 bước; `git diff --cached --check` trước khi hoàn tất.
- Rebase = chép từng commit lên base mới, tạo commit mới. Khi rebase, **ours là `main`, theirs là commit của bạn**. Push lại bằng `--force-with-lease --force-if-includes`.
- Squash merge cho ra **cùng tree** với merge commit nhưng chỉ một cha: `main` thẳng, mỗi story một commit, revert một story là revert một commit; đổi lại `branch -d` không nhận ra, nhánh chồng phải `rebase --onto`.
- Cherry-pick chép một thay đổi thành commit mới (`-x` để truy vết). Stash là commit đặc biệt; nhớ `-u` và `--index`.
- Reset dời nhãn nhánh (`--soft`/`--mixed`/`--hard` quyết định có ghi đè index, working không); revert thêm commit đảo ngược, dùng cho thứ đã push.
- Commit gần như không mất: `reflog`, `ORIG_HEAD`, `fsck`. Thứ chưa từng `add` thì mất thật.
- `bisect run` tìm commit lỗi trong ~log₂ n lần thử; cần mọi commit trên `main` build được.

### 17.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Merge commit khác commit thường ở đâu? | Có từ 2 dòng `parent` trở lên |
| Stage 1, 2, 3 trong index lúc conflict là gì? | Base, ours, theirs |
| Khi rebase, `git checkout --ours` lấy bản nào? | Bản của nhánh đích (`main`) |
| Lệnh bắt dấu conflict còn sót sau khi `add`? | `git diff --cached --check` |
| Squash merge và merge commit có cùng tree không? | Có (cùng kết quả gộp), chỉ khác số cha |
| Vì sao `git branch -d` từ chối sau squash merge? | Đầu nhánh không nằm trong lịch sử `main` |
| `git rebase --onto X Y Z` nghĩa là gì? | Chép các commit sau Y tới Z, đặt lên X |
| `stash` có cất file untracked không? | Không, trừ khi dùng `-u` |
| `reset --mixed HEAD~1` để lại gì? | Nhánh lùi 1, index như commit đó, thay đổi còn trên đĩa (chưa stage) |
| Commit đã lên `main` của TicketHub bị lỗi, làm gì? | `git revert <mã>` trên một nhánh, mở PR |
| `--force-if-includes` thêm gì cho `--force-with-lease`? | Bắt buộc đầu nhánh remote đã nằm trong lịch sử local |
| Mã thoát nào của script bảo `bisect run` bỏ qua commit? | 125 |

### 17.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người bạn mới học Git: **"Vì sao rebase thì phải force push, còn merge thì không? Và vì sao khi rebase, 'ours' lại là nhánh của người khác?"** Nếu bạn trả lời được bằng hình "chép lại bài lên giáo trình bản mới" và "HEAD đứng ở đâu khi đang chép", bạn đã hiểu phần khó nhất của bài.

### 17.4. Luyện thêm

- learngitbranching.js.org: phần "Moving Work Around" (cherry-pick, rebase tương tác) và "A Mixed Bag".
- Diễn tập lại Bài 4 (cứu hộ) mỗi tháng một lần. Lúc thật sự lỡ tay, bạn sẽ bình tĩnh hơn nhiều.

## Đọc thêm

- *Pro Git* (bản 2, git-scm.com/book): mục 3.2 "Basic Branching and Merging", 3.6 "Rebasing" (đặc biệt phần "The Perils of Rebasing"), 7.3 "Stashing and Cleaning", 7.6 "Rewriting History", 7.7 "Reset Demystified", 7.8 "Advanced Merging", 7.10 "Debugging with Git" (bisect).
- Tài liệu chính thức: `git help rebase` (mục "RECOVERING FROM UPSTREAM REBASE"), `git help push` (mô tả `--force-with-lease` và `--force-if-includes`), `git help bisect`.
- learngitbranching.js.org: luyện trực quan.
- ohshitgit.com: sổ tay cứu nguy ngắn gọn.
