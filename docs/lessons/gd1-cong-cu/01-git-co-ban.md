# G1.01 — Git cơ bản: commit, branch, remote

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–1,5 giờ (gõ lệnh trên repo thử) |
| **Cần biết trước** | Mở được terminal (Git Bash trên Windows), biết `cd`, `ls` · [0.1 Bức tranh tổng](../00-bat-dau/01-buc-tranh-tong.md) |
| **Dùng cho** | **INF-01** (repo, `.gitignore`, bảo vệ `main`) · mọi story về sau (mỗi story một nhánh, một PR) |
| **Roadmap** | GĐ1 — Git: commit, branch, remote |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Giải thích **ba khu vực** của Git (working tree, index, repository) và **dự đoán đúng** `git status` sẽ in gì sau mỗi lệnh `add`, `commit`, sửa file.
2. Mở thư mục `.git` ra và **chỉ được** blob, tree, commit nằm ở đâu, bằng `git cat-file`. Giải thích vì sao Git lưu "ảnh chụp toàn bộ" mà repo vẫn nhỏ.
3. Giải thích branch và `HEAD` là gì **ở mức file trên đĩa**, và vì sao tạo nhánh gần như không tốn gì.
4. Phân biệt `main`, `origin/main` và `main` trên GitHub; dùng đúng `fetch`, `pull`, `push`; đọc hiểu "ahead/behind".
5. Viết `.gitignore` đúng, và gỡ một file lỡ commit ra khỏi Git mà không xóa nó trên đĩa.
6. Tự sửa các lỗi thường gặp **trước khi push**: bỏ thay đổi, bỏ stage, sửa commit cuối, cứu commit ở trạng thái "detached HEAD".

## Bản đồ bài học

```
 1. Bài toán ──► 2. Trực giác ──► 3. Ba khu vực ──► 4. Bên trong .git (blob/tree/commit)
                                                              │
 8. CRLF trên Windows ◄── 7. .gitignore ◄── 6. Remote ◄── 5. Branch và HEAD
       │
       ▼
 9. Sửa sai cơ bản ──► 10. Luyện tập ──► 11. Áp dụng TicketHub
                                                │
              14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm hay gặp
```

> 🛠️ **Cách học bài này:** mọi lệnh trong bài đã được chạy thật trên Git 2.54 (Windows, Git Bash) để lấy kết quả in ra. Bạn hãy **gõ lại** trên một repo thử nằm **ngoài** thư mục TicketHub (ví dụ `~/git-lab/demo`). Đọc mà không gõ thì chỉ nhớ được vài ngày.

---

## 1. Bài toán: "bản nào mới là bản đúng?"

### 1.1. Tình huống

Tối thứ Sáu, bạn đang làm **SEAT-03** (giữ ghế có thời hạn). Bạn đã sửa 4 file: `Hold.java`, `Event.java`, `EventTest.java` và `README.md`. Đến 23 giờ, test đỏ khắp nơi và bạn không nhớ đã đổi những gì. Bạn muốn **quay về bản lúc 18 giờ**, khi mọi thứ còn chạy.

Cùng lúc đó, bạn phát hiện lệnh `seat map` in sai chữ hàng (cần sửa gấp). Nhưng code SEAT-03 đang dở, chưa biên dịch được. Bạn muốn **sửa lỗi kia trên bản sạch**, xong quay lại việc dở mà không mất gì.

### 1.2. Cách ngây thơ: sao chép thư mục

```
TicketHub/
TicketHub_backup_thu6/
TicketHub_final/
TicketHub_final_v2/
TicketHub_final_THAT_SU/
```

Cách này hỏng ở bốn chỗ:

1. **Không biết bản nào khác bản nào, và vì sao.** Muốn biết `final_v2` khác `final` ở đâu, bạn phải so từng file bằng mắt. Không có dòng nào ghi "bản này sửa lỗi in chữ hàng".
2. **Không có điểm lưu "nguyên vẹn".** Nếu bạn sao chép lúc đang sửa dở `Event.java`, bản sao đó không biên dịch được. Bạn không biết bản sao nào là bản "chạy được".
3. **Không làm song song được.** Muốn sửa lỗi chữ hàng trên bản sạch, bạn phải sao thêm một thư mục, sửa ở đó, rồi **tự tay chép lại** thay đổi sang thư mục đang làm SEAT-03. Chép sót một dòng là có bug.
4. **Không cộng tác được.** Hai người cùng sửa `Event.java` trên hai bản sao. Gộp lại bằng cách nào? Ai thắng?

### 1.3. Git giải quyết từng chỗ thế nào

| Nhu cầu | Cơ chế Git (học trong bài) |
|---|---|
| Lưu "điểm chạy được", kèm lý do | **Commit**: ảnh chụp toàn bộ project + thông điệp + tác giả + thời gian (mục 3, 4) |
| Biết hai bản khác nhau ở đâu | `git diff`, `git log` (mục 3) |
| Chỉ lưu đúng những thay đổi đã chọn | **Index** (staging area) (mục 3) |
| Làm song song nhiều việc | **Branch**: rẻ đến mức tạo một cái cho mỗi story (mục 5) |
| Chia sẻ và sao lưu | **Remote** (GitHub) (mục 6) |
| Gộp hai dòng thay đổi | Merge, rebase (bài [G1.02](02-git-nang-cao.md)) |

---

## 2. Trực giác: chụp ảnh lưu niệm

Hình dung bạn là thợ chụp ảnh ở một buổi tiệc.

```
  SÂN KHẤU                    KHUNG NGẮM                  ALBUM
  (mọi người đứng             (những người bạn            (ảnh đã chụp,
   lung tung, đang             đã gọi vào khung)           dán vĩnh viễn,
   thay đổi liên tục)                                       có ghi chú dưới ảnh)

  Working tree  ──git add──►  Index (staging)  ──git commit──►  Repository (.git)
```

- Trên **sân khấu**, mọi thứ thay đổi liên tục. Đó là các file bạn đang sửa trên ổ đĩa.
- Bạn **gọi** từng người vào **khung ngắm**. Bạn có thể gọi 2 người trong 5 người đang đứng. Đó là `git add`.
- Bấm máy thì **cả khung ngắm** được chụp lại, dán vào album kèm ghi chú. Đó là `git commit`.
- Ảnh trong album **không bao giờ sửa được**. Muốn "sửa", bạn chụp ảnh mới.

Vì sao cần khung ngắm ở giữa, sao không chụp thẳng sân khấu? Vì bạn thường sửa nhiều thứ cùng lúc (code tính năng, một lỗi chính tả trong README, một dòng log để debug), nhưng mỗi **commit nên là một ý**. Khung ngắm cho phép bạn chọn.

---

## 3. Ba khu vực: theo dõi từng bước

### 3.1. Định nghĩa

| Khu vực | Tên khác | Nằm ở đâu | Là gì |
|---|---|---|---|
| **Working tree** | working directory | Các file bạn thấy trong thư mục | Bản bạn đang sửa |
| **Index** | staging area, cache | File nhị phân `.git/index` | **Bản nháp của commit tiếp theo**: danh sách đầy đủ "đường dẫn → nội dung" |
| **Repository** | repo, object database | Thư mục `.git/objects` | Mọi commit đã chụp |

Câu quan trọng nhất của mục này: **index không phải "danh sách file đã thay đổi"**. Nó là **ảnh chụp đầy đủ** của commit sắp tới. Ngay sau khi commit, index giống hệt commit vừa tạo. Bạn sẽ thấy điều này ở bước 6 dưới đây.

### 3.2. Từng bước trên repo thử

Tạo repo thử (Git Bash):

```bash
mkdir -p ~/git-lab && cd ~/git-lab
git init -b main demo        # -b main: đặt tên nhánh đầu tiên là main
cd demo
git config core.autocrlf false   # chỉ cho repo thử này; lý do ở mục 8
```

Mỗi bước dưới đây có một bảng trạng thái: cột **HEAD** là commit hiện tại, **Index** là bản nháp, **Working** là đĩa.

**Bước 1: repo rỗng.**

```bash
git status
```
```
On branch main

No commits yet

nothing to commit (create/copy files and use "git add" to track)
```

**Bước 2: tạo hai file.**

```bash
mkdir -p src
printf 'Rock Night\n' > event.txt
printf 'A1 AVAILABLE\nA2 AVAILABLE\n' > src/seats.txt
git status --short
```
```
?? event.txt
?? src/
```

| File | HEAD | Index | Working | Git gọi là |
|---|---|---|---|---|
| `event.txt` | (chưa có) | (chưa có) | `Rock Night` | **untracked** (`??`) |
| `src/seats.txt` | (chưa có) | (chưa có) | `A1 AVAILABLE…` | untracked |

"Untracked" nghĩa là Git **thấy** file nhưng **chưa theo dõi**. Commit lúc này sẽ không có gì.

**Bước 3: `git add event.txt`, rồi `git status`.**

```
On branch main

No commits yet

Changes to be committed:
  (use "git rm --cached <file>..." to unstage)
	new file:   event.txt

Untracked files:
  (use "git add <file>..." to include in what will be committed)
	src/
```

| File | HEAD | Index | Working |
|---|---|---|---|
| `event.txt` | (chưa có) | `Rock Night` | `Rock Night` |
| `src/seats.txt` | (chưa có) | (chưa có) | `A1 AVAILABLE…` |

Điều bất ngờ: ngay lúc `git add`, Git đã **ghi nội dung file vào kho object**, chưa cần đợi commit. Kiểm tra:

```bash
find .git/objects -type f
```
```
.git/objects/0c/73bd8e3239f911fb28a1d60119bebb23d4fa55
```

Mục 4 sẽ giải thích cái tên dài này.

**Bước 4: `git add src` rồi `git commit`.**

```bash
git add src
git commit -m "chore: add event and seat list"
```
```
[main (root-commit) 61fa154] chore: add event and seat list
 2 files changed, 3 insertions(+)
 create mode 100644 event.txt
 create mode 100644 src/seats.txt
```

`61fa154` là 7 ký tự đầu của mã định danh commit. **Mã của bạn sẽ khác** (vì nó phụ thuộc tên bạn và giờ bạn chạy, xem 4.3). `root-commit` nghĩa là commit đầu tiên, không có cha.

| File | HEAD (`61fa154`) | Index | Working |
|---|---|---|---|
| `event.txt` | `Rock Night` | `Rock Night` | `Rock Night` |
| `src/seats.txt` | `A1 AVAILABLE…` | `A1 AVAILABLE…` | `A1 AVAILABLE…` |

Ba cột giống hệt nhau, nên `git status` báo `nothing to commit, working tree clean`. Đây chính là định nghĩa của "sạch".

**Bước 5: sửa `seats.txt` (giữ ghế A1).**

```bash
printf 'A1 HELD\nA2 AVAILABLE\n' > src/seats.txt
git status --short      # " M src/seats.txt"
git diff
```
```
diff --git a/src/seats.txt b/src/seats.txt
index 3c1c1f5..ca91d6f 100644
--- a/src/seats.txt
+++ b/src/seats.txt
@@ -1,2 +1,2 @@
-A1 AVAILABLE
+A1 HELD
 A2 AVAILABLE
```

| File | HEAD | Index | Working |
|---|---|---|---|
| `src/seats.txt` | `A1 AVAILABLE` | `A1 AVAILABLE` | **`A1 HELD`** |

`git diff` (không tham số) so sánh **Working với Index**. Dòng `-` là bản cũ, `+` là bản mới. Dòng `@@ -1,2 +1,2 @@` nghĩa là "đoạn từ dòng 1, dài 2 dòng, ở cả hai bản". Dòng `index 3c1c1f5..ca91d6f` là mã blob của bản cũ và bản mới (mục 4).

**Bước 6: `git add`, rồi sửa tiếp trước khi commit.** Đây là bước làm rõ "index là ảnh chụp".

```bash
git add src/seats.txt
git diff              # (không in gì: Working = Index)
git diff --staged     # in ra A1 AVAILABLE → A1 HELD: Index khác HEAD
printf 'A1 BOOKED\nA2 AVAILABLE\n' > src/seats.txt
git status --short
```
```
MM src/seats.txt
```

| File | HEAD | Index | Working |
|---|---|---|---|
| `src/seats.txt` | `A1 AVAILABLE` | **`A1 HELD`** | **`A1 BOOKED`** |

Hai chữ `M`: chữ thứ nhất là "Index khác HEAD" (đã stage), chữ thứ hai là "Working khác Index" (chưa stage). Ba khu vực đang giữ **ba nội dung khác nhau** của cùng một file.

**Bước 7: commit. Câu hỏi: commit chứa `HELD` hay `BOOKED`?**

```bash
git commit -m "feat(seat): hold seat A1"
git show HEAD:src/seats.txt
```
```
A1 HELD
A2 AVAILABLE
```

Commit chứa **`HELD`**, tức nội dung **lúc bạn `add`**, không phải nội dung trên đĩa lúc commit. `BOOKED` vẫn nằm trên đĩa, `git status -s` vẫn báo ` M`. Bạn chụp ảnh khung ngắm, không chụp sân khấu.

### 3.3. Bảng mã của `git status --short`

| Mã | Nghĩa |
|---|---|
| `??` | Untracked |
| `A ` | File mới, đã stage |
| `M ` | Đã sửa, đã stage hết |
| ` M` | Đã sửa, chưa stage |
| `MM` | Đã stage một phần, sau đó sửa tiếp |
| `D ` / ` D` | Đã xóa (đã stage / chưa stage) |
| `UU` | Đang conflict (bài G1.02) |

Cột trái là **Index so với HEAD**, cột phải là **Working so với Index**.

### 3.4. Ba lệnh `diff` cần thuộc

```
   HEAD  ◄──── git diff --staged ────►  Index  ◄──── git diff ────►  Working
     ▲                                                                  ▲
     └──────────────────────── git diff HEAD ──────────────────────────┘
```

> ✅ **Tự kiểm tra 3.** Repo sạch. Bạn sửa `A.java`, `git add A.java`, sửa `A.java` lần nữa, tạo file mới `B.java`. (a) `git status -s` in gì? (b) `git commit -m ...` lúc này lưu gì? (c) Lệnh nào cho thấy thay đổi **sẽ** vào commit?
> <details><summary>Đáp án</summary>(a) <code>MM A.java</code> và <code>?? B.java</code>. (b) <code>A.java</code> ở phiên bản lúc <code>add</code>; lần sửa thứ hai và <code>B.java</code> không vào commit. (c) <code>git diff --staged</code>.</details>

---

## 4. Bên trong `.git`: Git lưu commit thế nào

Phần này đi xuống một tầng dưới các lệnh hằng ngày. Hiểu nó, bạn sẽ tự suy ra được vì sao "sửa commit cũ thì mã commit đổi", vì sao "tạo nhánh tốn 41 byte", vì sao "commit rồi thì gần như không mất được".

### 4.1. Kho "định địa chỉ theo nội dung"

Hình dung một tủ gửi đồ kỳ lạ: **số ngăn tủ được tính từ chính món đồ**. Cùng một món đồ thì luôn vào cùng một ngăn. Hai món khác nhau gần như chắc chắn vào hai ngăn khác nhau. Muốn lấy đồ, chỉ cần nhớ số ngăn.

Git làm đúng như vậy. Mỗi nội dung được băm bằng **SHA-1** thành 40 ký tự hex. Mã băm đó vừa là **tên**, vừa là **địa chỉ** của nội dung trong `.git/objects`. Kiểu lưu trữ này gọi là **content-addressable storage** (lưu trữ định địa chỉ theo nội dung).

Tự tính mã băm của `event.txt`:

```bash
git hash-object event.txt
```
```
0c73bd8e3239f911fb28a1d60119bebb23d4fa55
```

Git không băm mỗi nội dung file. Nó băm chuỗi `blob <số byte>\0<nội dung>`. Bạn có thể kiểm tra bằng công cụ `sha1sum` thông thường:

```bash
printf 'blob 11\0Rock Night\n' | sha1sum
```
```
0c73bd8e3239f911fb28a1d60119bebb23d4fa55 *-
```

Khớp từng ký tự. (`Rock Night\n` dài 11 byte.) Hệ quả:

- **Trên máy bạn, mã này cũng là `0c73bd8…`.** Nó chỉ phụ thuộc nội dung, không phụ thuộc tên file, tên bạn hay giờ chạy.
- File nằm ở `.git/objects/0c/73bd8e…`: 2 ký tự đầu làm tên thư mục con, 38 ký tự còn lại làm tên file (để một thư mục không chứa quá nhiều file).
- Nội dung bên trong được nén bằng zlib, nên mở bằng Notepad sẽ thấy ký tự lạ. Đọc bằng `git cat-file`.

### 4.2. Ba loại object

```bash
git cat-file -t 0c73bd8     # loại object
git cat-file -p 0c73bd8     # in nội dung "đẹp"
```
```
blob
Rock Night
```

Xem commit đầu tiên (`61fa154`). Lúc này HEAD đang ở commit thứ hai, nên commit đầu là `HEAD~1` (cha của HEAD):

```bash
git cat-file -p HEAD~1
```
```
tree 19c326b52d755481f8dae610bbc8e041e701402d
author Hoc Vien <hocvien@example.com> 1796177201 +0700
committer Hoc Vien <hocvien@example.com> 1796177201 +0700

chore: add event and seat list
```
```bash
git cat-file -p 19c326b          # cây gốc
git cat-file -p 295cfdb          # cây thư mục src
```
```
100644 blob 0c73bd8e3239f911fb28a1d60119bebb23d4fa55	event.txt
040000 tree 295cfdba5b6a35bf7a1ef9fdbe30be4c3d9fa1ca	src

100644 blob 3c1c1f53712be6c465533ea781ec4ad61567910b	seats.txt
```

| Object | Chứa gì | Tương ứng |
|---|---|---|
| **blob** | Chỉ **nội dung** một file. Không có tên, không có quyền | Nội dung file |
| **tree** | Danh sách các dòng `quyền loại mã tên` | Một thư mục |
| **commit** | Mã tree gốc, mã commit cha (0, 1 hoặc nhiều), tác giả, người commit, thời gian, thông điệp | Một ảnh chụp có ghi chú |
| tag (có chú thích) | Trỏ tới một commit, kèm người tạo và lời nhắn | Nhãn phát hành, gặp ở [G1.03](03-branching-commit.md) |

Vẽ ra:

```
commit 61fa154 ──► tree 19c326b (thư mục gốc)
  "chore: add…"        ├── event.txt ──► blob 0c73bd8  "Rock Night"
                       └── src/      ──► tree 295cfdb
                                          └── seats.txt ──► blob 3c1c1f5  "A1 AVAILABLE…"
```

Vài chi tiết đáng để ý:

- **Tên file nằm trong tree, không nằm trong blob.** Đổi tên file mà không đổi nội dung thì blob giữ nguyên, chỉ tree đổi. Git không ghi lại "đổi tên"; khi bạn xem log, Git **đoán** đổi tên bằng cách so độ giống nhau của nội dung.
- `100644` là file thường, `100755` là file chạy được (như `mvnw` của TicketHub), `040000` là thư mục con.
- Git **không lưu thư mục rỗng**, vì tree chỉ được tạo từ các file. Đó là lý do nhiều repo có file `.gitkeep` trong thư mục rỗng.
- `author` là người **viết** thay đổi, `committer` là người **tạo ra commit** này. Thường là một người, nhưng sẽ khác nhau khi rebase, cherry-pick, hoặc khi GitHub squash merge (mục 11.3).

### 4.3. Commit thứ hai: ảnh chụp toàn bộ, nhưng không tốn gấp đôi

Commit `feat(seat): hold seat A1` ở bước 7 chỉ đổi `src/seats.txt`. Những object mới xuất hiện:

```
blob ca91d6f…   "A1 HELD…"        ← tạo lúc git add (bước 6)
tree 89c90e7…   (src mới)          ← tạo lúc commit
tree 642a73a…   (gốc mới)          ← tạo lúc commit
commit 5828c9e… (commit mới)       ← tạo lúc commit
```

```bash
git cat-file -p HEAD
```
```
tree 642a73a0077b805983ada9015b7fea060630282c
parent 61fa1548dd80c1e385880cba5356ade00cfa8ceb
author Hoc Vien <hocvien@example.com> 1796177232 +0700
committer Hoc Vien <hocvien@example.com> 1796177232 +0700

feat(seat): hold seat A1
```

```
commit 5828c9e ──parent──► commit 61fa154
   │                          │
   ▼                          ▼
tree 642a73a                 tree 19c326b
 ├── event.txt ─────┐         ├── event.txt ──┐
 │                  └─────────┼───────────────┴──► blob 0c73bd8 "Rock Night"   ← DÙNG CHUNG
 └── src ► tree 89c90e7       └── src ► tree 295cfdb
            └► blob ca91d6f              └► blob 3c1c1f5
               "A1 HELD"                    "A1 AVAILABLE"
```

Mỗi commit **về logic** là ảnh chụp toàn bộ project. Nhưng **về lưu trữ**, file không đổi thì dùng lại đúng blob cũ (cùng nội dung thì cùng mã băm, nên cùng một object). Commit thứ hai chỉ tốn 3 object mới cộng 1 blob.

**Vì sao mã commit của bạn khác của tôi?** Commit chứa `author` và thời gian. Tên bạn khác, giờ chạy khác, nên mã khác. Ngược lại, blob và tree (`0c73bd8`, `3c1c1f5`, `295cfdb`, `19c326b`, `ca91d6f`…) **giống hệt** trên máy bạn nếu nội dung file giống.

**Vì sao không sửa được commit cũ?** Mã commit con được tính từ nội dung có dòng `parent <mã cha>`. Sửa một chữ trong commit cha thì mã cha đổi, kéo theo mã con đổi, rồi mã cháu đổi... cho tới tận đầu nhánh. Lịch sử là một **chuỗi móc xích bằng mã băm**. Vì thế mọi lệnh "sửa lịch sử" (`commit --amend`, `rebase`) thực ra **tạo commit mới**, còn commit cũ vẫn nằm đó một thời gian (mục 9 và bài G1.02 sẽ dùng điều này để cứu dữ liệu).

> 📝 **Về SHA-1:** năm 2017 đã có người tạo được hai file PDF khác nhau cùng mã SHA-1 (vụ "SHAttered"). Git từ bản 2.13 dùng phiên bản SHA-1 có **phát hiện va chạm** kiểu tấn công đó, và Git đang dần hỗ trợ SHA-256 (`git init --object-format=sha256`). Với việc học, bạn cứ coi mã băm là duy nhất.

### 4.4. Nén và packfile

Mỗi object ban đầu là một file riêng ("loose object"). Khi số object nhiều lên, Git gom chúng vào **packfile**, lưu những phiên bản gần giống nhau dưới dạng **delta** (chỉ phần khác nhau). Thử trên repo thử (sau khi làm thêm vài commit):

```bash
git count-objects -v     # count: 23 (object rời)   in-pack: 0
git gc -q
git count-objects -v     # count: 0                 in-pack: 23   packs: 1
```

Cả lịch sử TicketHub hiện tại (219 object) chỉ chiếm khoảng 395 KiB. Vậy nên câu "mỗi commit lưu toàn bộ project" đúng **về mặt mô hình**, còn **trên đĩa** Git nén rất kỹ.

> ✅ **Tự kiểm tra 4.** (a) Bạn tạo file `b.txt` có nội dung y hệt `event.txt`, rồi `git add b.txt`. Có blob mới không? (b) Bạn đổi tên `event.txt` thành `concert.txt` rồi commit. Commit đó tạo những object mới nào?
> <details><summary>Đáp án</summary>(a) Không. Cùng nội dung thì cùng mã <code>0c73bd8</code>, object đó đã có. Index chỉ thêm một dòng "b.txt → 0c73bd8". (b) Không có blob mới. Có một tree gốc mới (vì tên trong danh sách đổi) và một commit mới. Cây <code>src</code> không đổi nên dùng lại.</details>

---

## 5. Branch và `HEAD`: hai cái file nhỏ xíu

### 5.1. Vấn đề

Nhớ `5828c9e445035aa62b9cd428a20b61e2bd68fbcb` là bất khả thi. Ta cần **tên** cho các commit quan trọng, và tên đó phải **tự dời** khi có commit mới. Giống như một chiếc **kẹp đánh dấu sách**: bạn đọc tới đâu thì dời kẹp tới đó.

### 5.2. Branch là gì, ở mức đĩa

```bash
git branch feat/SEAT-03-hold-seat-ttl     # tạo nhánh (chưa chuyển sang)
cat .git/refs/heads/feat/SEAT-03-hold-seat-ttl
```
```
5828c9e445035aa62b9cd428a20b61e2bd68fbcb
```

Một branch là **một file văn bản chứa mã băm của một commit**: 40 ký tự cộng ký tự xuống dòng, tức **41 byte**. Không có bản sao code nào được tạo ra. Đó là lý do tạo nhánh trong Git tốn gần như bằng 0, và ta có thể tạo một nhánh cho **mỗi story**. (Ở hệ thống cũ như SVN, "nhánh" là một bản sao thư mục trên server, nên người ta ngại tạo.)

Tên nhánh có dấu `/` thì Git tạo thư mục con (`refs/heads/feat/`). Mọi thứ trong `.git/refs/` gọi chung là **ref** (tham chiếu): `refs/heads/*` là nhánh, `refs/tags/*` là tag, `refs/remotes/*` là bản ghi nhớ nhánh trên remote (mục 6). Khi repo có nhiều ref, Git có thể gom chúng vào file `.git/packed-refs`, nên đừng ngạc nhiên nếu thiếu file trong `refs/heads`.

### 5.3. `HEAD`: "bạn đang đứng ở đâu"

```bash
cat .git/HEAD
```
```
ref: refs/heads/main
```

`HEAD` thường **không** chứa mã commit, mà chứa **tên nhánh** đang đứng. Khi bạn commit, Git làm đúng ba việc:

1. Tạo commit mới, với `parent` = commit mà nhánh hiện tại đang trỏ tới.
2. Ghi mã commit mới vào file của **nhánh mà HEAD trỏ tới**.
3. Không đụng tới nhánh nào khác.

Theo dõi từng bước:

```
Sau git branch feat/SEAT-03-hold-seat-ttl:

  61fa154 ◄── 5828c9e  ◄── main ◄── HEAD
                       ◄── feat/SEAT-03-hold-seat-ttl

Sau git switch feat/SEAT-03-hold-seat-ttl   (.git/HEAD = ref: refs/heads/feat/SEAT-03-hold-seat-ttl)

  61fa154 ◄── 5828c9e  ◄── main
                       ◄── feat/SEAT-03-hold-seat-ttl ◄── HEAD

Sau khi tạo src/hold.txt, add, commit "feat(seat): add hold ttl":

  61fa154 ◄── 5828c9e ◄── 466f07a ◄── feat/SEAT-03-hold-seat-ttl ◄── HEAD
                  ▲
                  └── main            (main đứng yên)
```

Git vẽ giúp bạn:

```bash
git log --oneline --decorate --graph --all
```
```
* 466f07a (HEAD -> feat/SEAT-03-hold-seat-ttl) feat(seat): add hold ttl
* 5828c9e (main) feat(seat): hold seat A1
* 61fa154 chore: add event and seat list
```

Lệnh này dài, nhưng bạn sẽ dùng nó hằng ngày. Có thể tạo alias: `git config --global alias.lg "log --oneline --decorate --graph --all"`, rồi gõ `git lg`.

### 5.4. `git switch` làm gì với ba khu vực?

`git switch main` không chỉ đổi dòng trong `.git/HEAD`. Nó làm ba việc:

1. Ghi `ref: refs/heads/main` vào `.git/HEAD`.
2. Chép tree của commit mà `main` trỏ tới vào **index**.
3. Cập nhật **working tree** cho khớp: file `src/hold.txt` (chỉ có ở nhánh feat) **biến mất** khỏi đĩa. Chuyển lại nhánh feat thì nó xuất hiện lại.

Còn những thay đổi bạn chưa commit thì sao? Đã chạy thử ba trường hợp:

| Tình huống khi `switch` | Kết quả thật |
|---|---|
| File **untracked** (`notes.txt`) | Đi theo bạn sang nhánh mới, vì Git không quản lý nó |
| Sửa một file mà **hai nhánh có nội dung giống nhau** | Thay đổi đi theo bạn, `switch` thành công, in `M	event.txt` |
| Sửa một file mà **hai nhánh có nội dung khác nhau** | Git **từ chối**, không mất gì |

Thông báo từ chối thật:

```
error: Your local changes to the following files would be overwritten by checkout:
	src/hold.txt
Please commit your changes or stash them before you switch branches.
Aborting
```

Git chọn an toàn: thà từ chối còn hơn ghi đè việc của bạn. Cách xử lý: commit, hoặc cất tạm bằng `git stash` (bài [G1.02](02-git-nang-cao.md)).

> 📝 `git switch` (từ Git 2.23) là lệnh mới, chỉ lo chuyển nhánh. Lệnh cũ `git checkout` làm cả chuyển nhánh lẫn khôi phục file, dễ gõ nhầm. Bài này dùng `switch` và `restore`. Bạn vẫn sẽ gặp `checkout` trong tài liệu cũ: `git checkout -b x` tương đương `git switch -c x`.

### 5.5. Gộp kiểu "tua nhanh" (fast-forward)

Nhánh feat đã xong. Gộp vào `main`:

```bash
git switch main
git merge feat/SEAT-03-hold-seat-ttl
```
```
Updating 5828c9e..466f07a
Fast-forward
 src/hold.txt | 1 +
 1 file changed, 1 insertion(+)
 create mode 100644 src/hold.txt
```

Vì `main` không có commit nào mới kể từ lúc tách nhánh, Git chỉ việc **dời kẹp `main`** lên `466f07a`. Không có commit mới nào được tạo. Đây là trường hợp dễ nhất. Khi cả hai nhánh cùng có commit mới, Git phải gộp ba chiều, có thể conflict: đó là nội dung của [G1.02](02-git-nang-cao.md).

Nhánh đã gộp xong thì xóa nhãn (commit vẫn còn, vì `main` đang trỏ tới):

```bash
git branch -d feat/SEAT-03-hold-seat-ttl
# Deleted branch feat/SEAT-03-hold-seat-ttl (was 466f07a).
```

### 5.6. Detached HEAD: đứng trên commit, không đứng trên nhánh

Muốn xem lại project ở commit đầu tiên:

```bash
git switch --detach 61fa154
cat .git/HEAD
```
```
61fa1548dd80c1e385880cba5356ade00cfa8ceb
```

Lúc này `HEAD` chứa **mã commit**, không chứa tên nhánh. Gọi là **detached HEAD** (HEAD "tách rời"). Xem code cũ thì không sao. Vấn đề xảy ra khi bạn **commit** ở trạng thái này:

```
              ┌── b2f36a3 ◄── HEAD        (commit mới, KHÔNG nhánh nào trỏ tới)
              │
  61fa154 ◄───┴── 5828c9e ◄── 466f07a ◄── main
```

Chuyển về `main`, Git cảnh báo đúng như thế:

```
Warning: you are leaving 1 commit behind, not connected to
any of your branches:

  b2f36a3 chore: try something

If you want to keep it by creating a new branch, this may be a good time
to do so with:

 git branch <new-branch-name> b2f36a3
```

Commit `b2f36a3` **chưa mất**: object vẫn nằm trong `.git/objects`. Nhưng không còn nhãn nào trỏ tới, nên `git log --all` không hiện nữa. Cách cứu: làm đúng như gợi ý (`git branch rescue b2f36a3`). Nếu đã lỡ đóng terminal và quên mã, dùng **reflog**, cuốn nhật ký ghi mọi lần HEAD di chuyển:

```bash
git reflog
```
```
466f07a HEAD@{0}: checkout: moving from b2f36a32becb86b76eb6adf6ad1ca10a11ce21fc to main
b2f36a3 HEAD@{1}: commit: chore: try something
61fa154 HEAD@{2}: checkout: moving from main to 61fa154
...
```

Reflog chỉ có trên máy bạn và được giữ có thời hạn (mặc định vài tuần tới vài tháng). Bài G1.02 dùng nó nhiều để cứu dữ liệu.

> ✅ **Tự kiểm tra 5.** (a) `main` và `feat/x` cùng trỏ vào `C`. Bạn đứng ở `feat/x`, commit `D`. Mỗi nhánh trỏ vào đâu? (b) Xóa nhánh bằng `git branch -D feat/x` có xóa commit `D` khỏi ổ đĩa ngay không?
> <details><summary>Đáp án</summary>(a) <code>feat/x → D</code>, <code>main → C</code>. Chỉ nhánh mà HEAD trỏ tới mới dời. (b) Không. Chỉ file 41 byte bị xóa. Commit <code>D</code> vẫn trong kho object, tìm lại được bằng reflog, cho tới khi Git dọn rác (<code>git gc</code>) các object không còn ai trỏ tới và đã hết hạn giữ.</details>

---

## 6. Remote: GitHub chỉ là một repo khác

### 6.1. Trực giác: thư viện trung tâm và cuốn sổ ghi chép

- **GitHub** là thư viện trung tâm, giữ bản chính.
- **Repo trên máy bạn** là một bản sao **đầy đủ**: mọi commit, mọi lịch sử. Bạn làm việc offline được hoàn toàn.
- **`origin/main`** là dòng ghi trong sổ tay của bạn: "**lần cuối ghé thư viện**, mình thấy `main` ở commit X". Thư viện có thể đã đổi từ đó, sổ tay không tự cập nhật.

Phân biệt ba thứ dễ nhầm:

| Tên | Nằm ở đâu | Ai dời nó |
|---|---|---|
| `main` (nhánh local) | `.git/refs/heads/main` trên máy bạn | Bạn: `commit`, `merge`, `pull` |
| `origin/main` (remote-tracking branch) | `.git/refs/remotes/origin/main` trên máy bạn | Chỉ `fetch`, `pull`, `push` |
| `main` trên GitHub | Server GitHub | `push` của bạn hoặc người khác, nút Merge trên GitHub |

### 6.2. Thử nghiệm: hai máy, một "GitHub"

Không cần tài khoản GitHub để hiểu cơ chế. Một **bare repo** (repo không có working tree, chỉ có phần `.git`) đóng vai GitHub:

```bash
cd ~/git-lab
git init --bare -b main github.git        # "GitHub"
cd demo
git remote add origin ../github.git        # đặt tên "origin" cho địa chỉ đó
git push -u origin main
```
```
To ../github.git
 * [new branch]      main -> main
branch 'main' set up to track 'origin/main'.
```

`-u` (viết tắt của `--set-upstream`) ghi nhớ "nhánh `main` ở đây **đi cặp** với `origin/main`". Từ giờ `git push`, `git pull` không cần ghi tên, và `git status` biết so sánh với ai:

```bash
git branch -vv
# * main 466f07a [origin/main] feat(seat): add hold ttl
```

Giả lập máy thứ hai (laptop) bằng `git clone`:

```bash
cd ~/git-lab
git clone github.git laptop
cd laptop
git config core.autocrlf false     # như repo demo (mục 8)
git branch -a
```
```
* main
  remotes/origin/HEAD -> origin/main
  remotes/origin/main
```

`git clone` làm bốn việc: tải toàn bộ object, tạo remote tên `origin`, tạo các remote-tracking branch `origin/*`, rồi tạo nhánh local `main` đi cặp với `origin/main` và checkout nó.

> ⚠️ Trên Windows, nếu máy bạn có `core.autocrlf=true`, hãy clone bằng `git clone -c core.autocrlf=false github.git laptop` để file được checkout ra với LF ngay từ đầu. Đặt `false` **sau** khi đã clone sẽ gây đúng tai nạn ở mục 8.1.

### 6.3. Push, fetch, pull: theo dõi từng bước

**Bước 1: laptop commit một thay đổi.**

```bash
# trong laptop
printf 'Rock Night 2027-03-01\n' > event.txt
git commit -am "docs: add event date"
git status
```
```
On branch main
Your branch is ahead of 'origin/main' by 1 commit.
  (use "git push" to publish your local commits)
```

```
laptop:   466f07a ◄── 678a02a ◄── main
                 ▲
                 └── origin/main
GitHub:   466f07a ◄── main
```

"Ahead by 1" nghĩa là: local có 1 commit mà **sổ tay** chưa thấy trên GitHub. (`commit -am` = tự `add` mọi file **đã được theo dõi** rồi commit; file untracked thì không.)

**Bước 2: laptop `git push`.** GitHub nhận commit `678a02a`, dời `main` của GitHub lên đó. Sổ tay `origin/main` của laptop cũng dời theo.

**Bước 3: quay lại máy `demo`, hỏi `git status`.**

```
On branch main
Your branch is up to date with 'origin/main'.
```

**Sai mà nghe như đúng!** `demo` chưa liên lạc với GitHub, nên sổ tay `origin/main` vẫn ghi `466f07a`. "Up to date" chỉ có nghĩa là "bằng với **sổ tay**".

**Bước 4: `git fetch`.** Tải object mới và cập nhật sổ tay. **Không** đụng vào nhánh `main` local hay file của bạn.

```
From ../github
   466f07a..678a02a  main       -> origin/main
```
```bash
git status
```
```
On branch main
Your branch is behind 'origin/main' by 1 commit, and can be fast-forwarded.
  (use "git pull" to update your local branch)
```

```
demo:   466f07a ◄── 678a02a ◄── origin/main
              ▲
              └── main ◄── HEAD
```

Lúc này bạn có thể xem trước sẽ nhận gì: `git log main..origin/main` (các commit có ở `origin/main` mà `main` chưa có), `git diff main origin/main`.

**Bước 5: `git pull`.** Bằng `git fetch` cộng `git merge origin/main` (ở đây là fast-forward):

```
Updating 466f07a..678a02a
Fast-forward
```

Tóm tắt:

| Lệnh | Tải object mới | Dời `origin/main` | Dời `main` local | Đổi file trên đĩa |
|---|---|---|---|---|
| `git fetch` | ✔ | ✔ | ✘ | ✘ |
| `git pull` | ✔ | ✔ | ✔ | ✔ |
| `git push` | (gửi đi) | ✔ | ✘ | ✘ |

**Thói quen tốt:** `git fetch` thường xuyên (an toàn tuyệt đối), chỉ `pull` khi bạn sẵn sàng nhận thay đổi.

### 6.4. Khi `pull` không tua nhanh được

Nếu cả local lẫn GitHub đều có commit mới, lịch sử **rẽ đôi**:

```
On branch main
Your branch and 'origin/main' have diverged,
and have 1 and 1 different commits each, respectively.
```

`pull` không thể chỉ dời kẹp. Tùy cấu hình, nó sẽ tạo merge commit, rebase, hoặc từ chối. Trên máy Windows dùng để viết bài này, bộ cài Git for Windows đặt sẵn `pull.rebase=false` ở cấu hình hệ thống, nên `pull` **lặng lẽ tạo merge commit** `Merge branch 'main' of ...`.

Với TicketHub, bạn **không bao giờ commit thẳng lên `main` local** (mọi thay đổi đi qua nhánh và PR), nên `pull` trên `main` luôn phải tua nhanh được. Hãy bắt Git báo lỗi nếu điều đó bị vi phạm:

```bash
git config --global pull.ff only
```

Khi đó lỡ commit lên `main` rồi `pull`, bạn nhận được lỗi thật này thay vì một merge commit lạ:

```
fatal: Not possible to fast-forward, aborting.
```

Cách xử lý lỗi đó (dời commit sang nhánh mới) có trong [G1.02](02-git-nang-cao.md).

### 6.5. Khi `push` bị từ chối

Nếu GitHub có commit mà bạn chưa có, `push` bị từ chối để không xóa mất commit của người khác:

```
 ! [rejected]        feat/SEAT-03-hold-seat-ttl -> feat/SEAT-03-hold-seat-ttl (fetch first)
hint: Updates were rejected because the remote contains work that you do not
hint: have locally.
```

Cách đúng là `fetch`, gộp lại (merge hoặc rebase), rồi push. **Không** phải `git push --force`. Chi tiết và cách dùng `--force-with-lease` an toàn có trong [G1.02](02-git-nang-cao.md).

> ✅ **Tự kiểm tra 6.** Sáng nay bạn chưa chạy lệnh gì. Đồng nghiệp đã merge 3 PR vào `main` trên GitHub. (a) `git status` trên `main` của bạn in gì? (b) Lệnh nào giúp bạn **xem** 3 commit đó mà không đổi file của bạn?
> <details><summary>Đáp án</summary>(a) "Your branch is up to date with 'origin/main'", vì sổ tay chưa được cập nhật. (b) <code>git fetch</code> rồi <code>git log --oneline main..origin/main</code>.</details>

---

## 7. `.gitignore`: những gì không đưa vào Git

### 7.1. Nguyên tắc

Chỉ commit những thứ **người khác cần để build lại project** và **không tự sinh ra được**. Không commit:

- **Kết quả build:** `target/` (Maven sinh lại được bằng `./mvnw verify`).
- **Cấu hình máy cá nhân:** `.idea/`, `.vscode/`.
- **Dữ liệu chạy thử, bí mật:** mật khẩu, API key ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

### 7.2. `.gitignore` của TicketHub, đọc từng dòng

```gitignore
# Maven
target/                          # thư mục build, ở mọi cấp
.mvn/wrapper/maven-wrapper.jar   # wrapper tự tải về khi chạy ./mvnw

# IDE
.idea/
*.iml
.vscode/
.classpath
.project
.settings/
bin/
out/

# OS
.DS_Store
Thumbs.db

# Dữ liệu chạy thử của CLI
*.local.json                     # file lưu/tải của DOC-03 trên máy bạn
```

Cú pháp cần biết: `#` là chú thích (chỉ khi đứng **đầu dòng**; các chú thích cuối dòng ở khung trên là để giải thích cho bạn, file thật không có, đừng chép vào), `dir/` chỉ khớp thư mục, `*.json` khớp theo đuôi, `/x` chỉ khớp ở thư mục gốc, `!x` là ngoại lệ (không bỏ qua `x`).

Muốn biết **vì sao** một file bị bỏ qua:

```bash
git check-ignore -v target/classes/App.class
# .gitignore:1:target/	target/classes/App.class
```

### 7.3. Bẫy: file đã được theo dõi thì `.gitignore` vô tác dụng

Bạn lỡ commit `data.local.json` (chứa mật khẩu thử), **sau đó** mới thêm `*.local.json` vào `.gitignore`. Sửa file đó tiếp, rồi `git status -s`:

```
 M data.local.json
?? .gitignore
```

Git **vẫn theo dõi** nó. `.gitignore` chỉ áp dụng cho file **chưa được theo dõi**. Cách gỡ:

```bash
git rm --cached data.local.json     # bỏ khỏi index, GIỮ file trên đĩa
git add .gitignore
git commit -m "chore: stop tracking local data"
```

Sau commit này, file vẫn nằm trên đĩa, Git không theo dõi nữa. **Nhưng** commit cũ vẫn chứa nó: `git log --oneline --all -- data.local.json` vẫn liệt kê commit đã thêm file. Nếu file đó chứa **bí mật thật** và đã push, coi như bí mật đã lộ: phải **đổi mật khẩu/khóa ngay**, rồi mới tính chuyện xóa khỏi lịch sử (công cụ `git filter-repo`, và mọi bản clone khác vẫn còn giữ).

---

## 8. Xuống dòng trên Windows: CRLF và LF

Phần này dành riêng cho người dùng Windows, và nó giải thích một cảnh báo bạn sẽ gặp ngay buổi đầu:

```
warning: in the working copy of 'event.txt', LF will be replaced by CRLF the next time Git touches it
```

### 8.1. Vấn đề

Cuối mỗi dòng văn bản có ký tự xuống dòng. Linux và macOS dùng **LF** (`\n`). Windows truyền thống dùng **CRLF** (`\r\n`). Nếu người A (Windows) lưu file với CRLF và người B (Linux) lưu với LF, Git thấy **mọi dòng đều khác**, dù không ai sửa chữ nào.

Tôi đã vô tình tái hiện đúng tai nạn này khi chuẩn bị bài: clone một repo khi máy đang có `core.autocrlf=true` (mặc định của bộ cài Git for Windows), sau đó đổi sang `false`, rồi `git commit -a`. Commit "chỉ đổi ngày sự kiện" lại thay đổi **cả 3 file**:

```
 event.txt     | 2 +-
 src/hold.txt  | 2 +-
 src/seats.txt | 4 ++--
```

`git diff` cho thấy thủ phạm: `+TTL 10m^M` (`^M` chính là `\r`). Lúc clone, `autocrlf=true` đã ghi file ra đĩa với CRLF; đổi thành `false` thì Git không còn tự bỏ `\r` khi `add`, nên `\r` lọt vào commit.

### 8.2. Hai cơ chế xử lý

| Cơ chế | Đặt ở đâu | Ảnh hưởng |
|---|---|---|
| `core.autocrlf` | Cấu hình **máy cá nhân** | Mỗi người một kiểu, dễ lệch nhau |
| **`.gitattributes`** | File **trong repo**, commit cùng code | Ai clone cũng theo cùng luật |

TicketHub dùng `.gitattributes`:

```gitattributes
# Chuẩn hóa xuống dòng trong repo
* text=auto eol=lf

# Script Windows phải giữ CRLF
*.bat text eol=crlf
*.cmd text eol=crlf

# File nhị phân
*.jar binary
```

- `* text=auto eol=lf`: Git tự nhận diện file văn bản; trong repo lưu LF, ra đĩa cũng LF.
- `*.cmd text eol=crlf`: riêng `mvnw.cmd` phải giữ CRLF thì `cmd.exe` mới chạy đúng.
- `*.jar binary`: file nhị phân, không bao giờ đụng vào ký tự xuống dòng.

Đã thử: trong một repo có dòng `* text=auto eol=lf`, tạo file `seats.txt` với CRLF rồi `git add`. Git in `CRLF will be replaced by LF`, và blob trong repo chứa đúng `A1\nA2\n`. Dù máy bạn có `core.autocrlf` thế nào, nội dung vào repo vẫn thống nhất.

**Nên làm gì?** Trong TicketHub, `.gitattributes` đã lo phần này. Trong repo thử của bài, bạn đặt `git config core.autocrlf false` (mục 3.2) để kết quả in ra giống bài. Đừng đổi `core.autocrlf` **giữa chừng** trên một bản clone đang làm việc.

---

## 9. Sửa sai cơ bản (khi chưa push)

Mỗi lệnh dưới đây được mô tả bằng **khu vực nào bị đổi**. Nhìn bảng là biết lệnh nào nguy hiểm.

| Tình huống | Lệnh | HEAD/nhánh | Index | Working | Mất dữ liệu? |
|---|---|---|---|---|---|
| Bỏ thay đổi **chưa stage** của một file | `git restore <file>` | – | – | ← lấy từ Index | ⚠️ **Có**: thay đổi chưa add mất hẳn |
| Bỏ stage (giữ thay đổi trên đĩa) | `git restore --staged <file>` | – | ← lấy từ HEAD | – | Không |
| Lấy lại một file như ở commit cũ | `git restore --source=<commit> <file>` | – | – | ← lấy từ commit đó | ⚠️ Ghi đè bản trên đĩa |
| Sửa commit **cuối cùng** (thêm file quên, sửa message) | `git add …` rồi `git commit --amend` | ← commit **mới** | – | – | Không (commit cũ còn trong reflog) |

### 9.1. `restore` từng bước

Sau bước 7 ở mục 3, đĩa đang có `A1 BOOKED`, HEAD có `A1 HELD`:

```bash
git restore src/seats.txt
cat src/seats.txt      # A1 HELD
git status -s          # (trống)
```

`restore` chép **từ index ra đĩa**. Thay đổi `BOOKED` chưa từng được `add` nên **không có bản sao nào trong Git**: nó mất hẳn. Đây là lệnh duy nhất trong bảng có thể làm bạn mất việc thật. Trước khi gõ, nhìn `git diff <file>` một lần.

### 9.2. `commit --amend` tạo commit mới

```bash
git commit -m "feat: add more"           # tạo 89e7b75
git add AppTest.java                      # quên file test
git commit --amend --no-edit              # --no-edit: giữ nguyên message
git reflog -3
```
```
57efb38 HEAD@{0}: commit (amend): feat: add more
89e7b75 HEAD@{1}: commit: feat: add more
65c665a HEAD@{2}: commit: chore: stop tracking local data
```

Mã đổi từ `89e7b75` thành `57efb38`, đúng như mục 4.3 dự đoán: nội dung khác thì mã khác. `--amend` **không sửa** commit cũ mà **thay thế** nó bằng commit mới cùng cha. Nếu commit cũ **đã push** lên nhánh mà người khác dùng, bạn vừa tạo ra hai lịch sử khác nhau. Vì vậy: chỉ `--amend` commit **chưa push**, hoặc đã push lên nhánh story **của riêng bạn** (khi đó phải push bằng `--force-with-lease`, xem G1.02).

### 9.3. Những việc lớn hơn

Hủy hẳn vài commit (`reset`), đảo ngược một commit đã push (`revert`), cứu commit "đã mất" (`reflog`): bài [G1.02](02-git-nang-cao.md) đi từng bước với sơ đồ trước và sau.

---

## 10. Luyện tập

Làm trên repo thử ở `~/git-lab`, **không** làm trên TicketHub. Trước mỗi lệnh, **viết ra giấy** bạn đoán Git sẽ in gì, rồi mới chạy. Sai ở đâu là chỗ bạn chưa hiểu.

**Quy tắc tự học:** kẹt quá 20 phút thì mở gợi ý; vẫn kẹt mới mở lời giải. Đã mở lời giải thì làm lại bài đó từ đầu trên một repo mới.

### Bài 1: dự đoán `git status -s`

Trên repo sạch có file `a.txt` (nội dung `1`, đã commit), chạy lần lượt và dự đoán:

| # | Lệnh | Bạn đoán `git status -s` |
|---|---|---|
| 1 | `echo 2 > a.txt` | |
| 2 | `git add a.txt` | |
| 3 | `echo 3 > a.txt` | |
| 4 | `echo x > b.txt` | |
| 5 | `git restore --staged a.txt` | |
| 6 | `git add .` rồi `git commit -m "chore: practice"` | |

<details>
<summary>Đáp án</summary>

| # | Kết quả | Vì sao |
|---|---|---|
| 1 | ` M a.txt` | Working khác Index |
| 2 | `M  a.txt` | Index = `2` khác HEAD = `1`; Working = Index |
| 3 | `MM a.txt` | Index `2`, Working `3` |
| 4 | `MM a.txt` và `?? b.txt` | `b.txt` chưa theo dõi |
| 5 | ` M a.txt` và `?? b.txt` | Index quay về như HEAD (`1`); đĩa vẫn `3` |
| 6 | (trống) | Commit chứa `a.txt = 3` và `b.txt` |

</details>

### Bài 2: tự tính mã blob

Không dùng Git, tính mã băm blob của một file chứa đúng `Hello\n`. Sau đó dùng `git hash-object` để kiểm tra.

<details>
<summary>💡 Gợi ý</summary>

`Hello\n` dài 6 byte. Chuỗi cần băm là `blob 6\0Hello\n`.

</details>

<details>
<summary>🔑 Lời giải</summary>

```bash
printf 'blob 6\0Hello\n' | sha1sum              # e965047ad7c57865823c7d992b1d046ea66edf78 *-
printf 'Hello\n' > h.txt && git hash-object h.txt  # e965047ad7c57865823c7d992b1d046ea66edf78
```

Hai mã phải trùng nhau (và trùng với dòng trên, vì mã blob không phụ thuộc máy). Nếu lệch, kiểm tra lại số byte (đếm cả `\n`) và chắc rằng file không có `\r`. Đây cũng là cách nhanh để thấy hậu quả của CRLF: `Hello\r\n` dài 7 byte và cho mã khác hẳn.

</details>

### Bài 3: đếm object

Làm lại mục 3.2 từ đầu trên một repo mới, **dừng sau bước 7**. Trước khi chạy `find .git/objects -type f | wc -l`, hãy tính xem có bao nhiêu object.

<details>
<summary>🔑 Lời giải</summary>

**9 object.** Commit đầu: blob `event.txt`, blob `seats.txt` (AVAILABLE), tree `src`, tree gốc, commit = 5. Bước 6 `add` tạo blob `A1 HELD` = 6. Commit thứ hai tạo tree `src` mới, tree gốc mới, commit mới = 9. Blob `A1 BOOKED` **không** có, vì nó chưa từng được `add`.

</details>

### Bài 4: cứu commit ở detached HEAD

1. `git switch --detach HEAD~1`
2. Tạo file `rescue.txt`, add, commit.
3. `git switch main` (đọc kỹ cảnh báo).
4. **Không** cuộn lên xem lại cảnh báo. Tạo nhánh `rescue` trỏ vào commit vừa làm.

Kết quả mong đợi: `git log --oneline --graph --all` hiện nhánh `rescue` rẽ ra từ commit cha của `main`, chứa `rescue.txt`.

<details>
<summary>🔑 Lời giải</summary>

```bash
git reflog            # tìm dòng "commit: ..." ngay trước dòng "checkout: moving from ... to main"
git branch rescue HEAD@{1}
git log --oneline --graph --all
```

`HEAD@{1}` là "HEAD ở một bước trước", đúng là commit vừa tạo (vì bước gần nhất là chuyển về `main`). Nếu bạn đã làm thêm việc khác, số trong ngoặc sẽ lớn hơn; đọc reflog để chọn đúng dòng.

</details>

### Bài 5: hai máy, một remote

Dùng `github.git`, `demo`, `laptop` như mục 6.2. Làm theo thứ tự, và **dự đoán dòng thứ hai** của `git status` ở mỗi dấu ❓:

1. Ở `laptop`: sửa file, commit. ❓
2. Ở `laptop`: `git push`. ❓
3. Ở `demo`: ❓ (chưa chạy gì khác)
4. Ở `demo`: `git fetch`. ❓
5. Ở `demo`: **không** pull, commit một thay đổi ở file khác. ❓

<details>
<summary>🔑 Đáp án</summary>

1. `Your branch is ahead of 'origin/main' by 1 commit.`
2. `Your branch is up to date with 'origin/main'.`
3. `Your branch is up to date with 'origin/main'.` (sổ tay cũ)
4. `Your branch is behind 'origin/main' by 1 commit, and can be fast-forwarded.`
5. `Your branch and 'origin/main' have diverged,` và dòng sau: `and have 1 and 1 different commits each, respectively.` Hai lịch sử đã rẽ đôi; `pull` không còn tua nhanh được (mục 6.4). Cách gộp: bài G1.02.

</details>

### Bài 6: gỡ file lỡ commit

Trong repo thử: tạo `secret.local.json`, commit nó. Sau đó làm sao để (a) Git thôi theo dõi file này, (b) file vẫn còn trên đĩa, (c) sau này tạo `other.local.json` thì Git không hiện nó trong `git status`.

<details>
<summary>🔑 Lời giải</summary>

```bash
echo '*.local.json' >> .gitignore
git rm --cached secret.local.json
git add .gitignore
git commit -m "chore: ignore local json files"
echo '{}' > other.local.json
git status -s          # trống: other.local.json bị bỏ qua, secret.local.json không còn được theo dõi
ls                     # secret.local.json vẫn còn trên đĩa
```

Nhắc lại: commit cũ vẫn chứa `secret.local.json`. Với bí mật thật, đổi bí mật trước.

</details>

---

## 11. Áp dụng vào TicketHub

### 11.1. Cài đặt một lần trên máy

```bash
git config --global user.name  "Tên của bạn"
git config --global user.email "email-dùng-cho-GitHub@example.com"
git config --global init.defaultBranch main   # repo mới tạo ra có nhánh main thay vì master
git config --global pull.ff only              # mục 6.4
git config --global core.editor "code --wait" # hoặc giữ nano/vim nếu quen
```

**Vì sao cần `user.email` đúng?** GitHub gắn commit với tài khoản qua email. Sai email thì commit hiện tên lạ, không có ảnh đại diện. Nếu không muốn lộ email thật, GitHub cấp địa chỉ dạng `...@users.noreply.github.com` (xem mục Email trong cài đặt tài khoản GitHub).

### 11.2. Clone và bật hook

```bash
git clone https://github.com/<tài-khoản>/tickethub.git
cd tickethub
git config core.hooksPath .githooks     # MỘT LẦN cho mỗi bản clone
git config core.hooksPath               # kiểm tra: in ra .githooks
```

Hook là script Git tự chạy ở một số thời điểm. TicketHub có hai hook (đọc kỹ ở [G1.03](03-branching-commit.md)):

| Hook | Chạy khi | Chặn gì |
|---|---|---|
| `.githooks/commit-msg` | Mỗi lần `git commit` | Commit message sai Conventional Commits |
| `.githooks/pre-push` | Mỗi lần `git push` | Tên nhánh sai quy ước `<type>/<STORY-ID>-<mô-tả>` |

Vì sao phải tự bật? Vì Git **không bao giờ** tự chạy script đi kèm repo tải về (thư mục `.git/hooks` không được clone, và cấu hình `core.hooksPath` cũng không). Nếu có, chỉ cần clone một repo là bị chạy code lạ. `core.hooksPath` là bạn chủ động nói "tôi tin các hook trong thư mục này".

### 11.3. Đọc lịch sử thật

```bash
git log --oneline --graph main
```
```
* e0c5868 test(domain): cover full seat transition matrix (#34)
* 5b45b3b feat(domain): add SeatCode, Money and Seat (#33)
* 0207d2c docs: add domain glossary and M0 domain model (#32)
* 0d5fcaf docs: add ADR-0001 branching strategy and commit checks (#31)
* f5bde59 chore: add PR and issue templates (INF-05) (#2)
* 6a76a6a ci: run ./mvnw verify on GitHub Actions (INF-04) (#1)
* 98a46f6 chore: scaffold Maven project for TicketHub CLI (INF-01, INF-03)
```

Ba điều đọc ra được ngay:

1. **Lịch sử thẳng, không có đường rẽ.** Ruleset `protect-main` bật "linear history" và repo chỉ cho squash/rebase merge ([ADR-0001](../../adr/0001-branching-strategy.md)).
2. **Mỗi dòng là một story/PR**, đuôi `(#34)` là số PR. Đó là kết quả của squash merge ([G1.02](02-git-nang-cao.md)).
3. **Mỗi dòng bắt đầu bằng `feat`, `test`, `docs`...** Đó là Conventional Commits ([G1.03](03-branching-commit.md)).

Mở một commit thật ra xem bằng kiến thức mục 4:

```bash
git cat-file -p e0c5868
```
```
tree d9df8ac673b104e580aa6c14a6efaa008699d360
parent 5b45b3bf8e173cd9fb8717e6ee7730315ce81138
author <tên tác giả> <email> 1796136150 +0700
committer GitHub <noreply@github.com> 1796136150 +0700
gpgsig -----BEGIN PGP SIGNATURE-----
 ...

test(domain): cover full seat transition matrix (#34)
```

Hai điều thú vị: **author** là người viết code, nhưng **committer** là GitHub (bên tạo commit squash trên server), và GitHub **ký số** commit đó (`gpgsig`), nên trên web nó có nhãn "Verified". Chạy `git cat-file -p 'e0c5868^{tree}'` bạn sẽ thấy dòng `100755 blob … mvnw`: bit "chạy được" của `mvnw` được lưu ngay trong tree, nên trên máy Linux của CI, `./mvnw` chạy được mà không cần `chmod`.

### 11.4. INF-01: `main` được bảo vệ, vậy làm việc ở đâu?

Acceptance criteria của INF-01 trong [backlog](../../TicketHub-M0-Backlog.md) yêu cầu "không push thẳng, bắt buộc qua PR". Hệ quả hằng ngày:

```bash
git switch main
git pull                                  # lấy main mới nhất (luôn tua nhanh nhờ pull.ff only)
git switch -c feat/SEAT-01-event-seat-map # mỗi story một nhánh, tạo từ main mới nhất
# ... sửa code, git add, git commit (hook kiểm tra message) ...
git push -u origin feat/SEAT-01-event-seat-map   # hook kiểm tra tên nhánh
```

Lỡ `git push` từ `main` thì GitHub từ chối (ruleset). Quy trình đầy đủ từ issue tới squash merge nằm ở [G1.03](03-branching-commit.md); cách cập nhật nhánh khi `main` đã đi tiếp nằm ở [G1.02](02-git-nang-cao.md).

### 11.5. Một commit tốt trông thế nào

Trước khi bấm commit, tự hỏi bốn câu:

1. **Một ý thôi?** "Thêm `SeatCode`" và "sửa chính tả README" là hai commit.
2. **Build được không?** Chạy `./mvnw verify`. Một commit không build được sẽ làm khó `git bisect` sau này ([G1.02](02-git-nang-cao.md)).
3. **Có lẫn file rác không?** Đọc `git status` và `git diff --staged` trước khi commit. Đừng `git add .` mù.
4. **Message có nói vì sao không?** Quy tắc viết ở [G1.03](03-branching-commit.md).

> 💬 **Nói thật:** vì TicketHub squash merge, các commit trên nhánh story sẽ được gộp thành một commit trên `main`. Vậy commit nhỏ trên nhánh có còn đáng không? Có: chúng là **điểm lưu** của bạn trong lúc làm (quay lại được khi hỏng), và người review đọc PR theo từng commit dễ hơn đọc một khối diff lớn.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Làm thẳng trên `main` local | Không push được (ruleset); `pull` sau đó không tua nhanh được | Luôn `git switch -c <nhánh>` trước khi sửa |
| `git add .` rồi commit không xem | Lẫn file build, file cá nhân, bí mật | `git status`, `git diff --staged` trước mỗi commit |
| Nghĩ `git status` "up to date" là đã mới nhất | Nó chỉ so với **sổ tay** `origin/main` | `git fetch` trước |
| Thêm vào `.gitignore` một file đã commit rồi tưởng xong | Ignore không áp dụng cho file đã theo dõi | `git rm --cached <file>` |
| Commit bí mật, sau đó xóa trong commit mới | Lịch sử vẫn còn | Đổi bí mật ngay; ngăn từ đầu bằng `.gitignore` |
| `git restore <file>` khi chưa xem diff | Mất hẳn thay đổi chưa add | `git diff <file>` trước; không chắc thì `git stash` |
| `--amend` commit đã push lên nhánh dùng chung | Lịch sử hai nơi lệch nhau | Chỉ amend commit chưa push, hoặc nhánh của riêng mình |
| Commit ở detached HEAD rồi bỏ đi | Không nhánh nào trỏ tới, khó tìm lại | Tạo nhánh trước khi commit, hoặc cứu bằng reflog |
| Đổi `core.autocrlf` giữa chừng | Commit "đổi" mọi dòng vì `\r` | Dùng `.gitattributes` như TicketHub |
| Quên bật `core.hooksPath` sau khi clone | Hook không chạy, commit sai quy ước lọt qua tới PR | Chạy `git config core.hooksPath .githooks` ngay sau clone |
| Message "update", "fix", "aaa" | Không ai (kể cả bạn sau 1 tháng) hiểu commit làm gì | Conventional Commits ([G1.03](03-branching-commit.md)) |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Bên trong Git, một commit là gì?</summary>

Một object chứa: mã của **tree** gốc (ảnh chụp toàn bộ thư mục), mã của **commit cha** (0 với commit đầu, 2 trở lên với merge commit), author, committer kèm thời gian, và thông điệp. Mã của commit là SHA-1 của toàn bộ nội dung đó. Tree trỏ tới các blob (nội dung file) và tree con (thư mục). Vì commit chứa mã của cha, sửa bất kỳ commit cũ nào cũng làm đổi mã mọi commit con cháu, nên lịch sử chống sửa lén.

</details>

<details>
<summary><b>Q2.</b> Git lưu snapshot hay diff? Nếu snapshot thì sao repo không phình to?</summary>

Về mô hình là **snapshot**: mỗi commit trỏ tới một tree đầy đủ. Nhưng file không đổi thì dùng lại đúng blob cũ (cùng nội dung, cùng mã băm). Thêm nữa, khi đóng gói (`git gc`, hoặc khi push/fetch), Git gom object vào packfile và lưu các phiên bản gần giống nhau dưới dạng **delta**, rồi nén zlib. Diff bạn thấy trong `git diff`/`git log -p` là **tính ra lúc xem**, không phải thứ được lưu.

</details>

<details>
<summary><b>Q3.</b> Vì sao tạo branch trong Git rẻ?</summary>

Branch chỉ là một ref: file chứa mã băm 40 ký tự (41 byte kể cả xuống dòng) trong `.git/refs/heads/` (hoặc một dòng trong `packed-refs`). Tạo branch không sao chép file nào. Commit mới chỉ dời ref đó. Điều này cho phép quy trình "mỗi story một nhánh ngắn hạn".

</details>

<details>
<summary><b>Q4.</b> Phân biệt <code>git fetch</code> và <code>git pull</code>. Khi nào dùng cái nào?</summary>

`fetch` tải object mới và cập nhật remote-tracking branch (`origin/main`), không đụng nhánh local hay working tree, nên luôn an toàn. `pull` = `fetch` + gộp `origin/<nhánh>` vào nhánh hiện tại (merge hoặc rebase tùy cấu hình), nên đổi file của bạn và có thể conflict. Dùng `fetch` khi muốn xem trước (`git log main..origin/main`), dùng `pull` khi sẵn sàng nhận thay đổi. Cấu hình `pull.ff only` để `pull` không bao giờ tự tạo merge commit ngoài ý muốn.

</details>

<details>
<summary><b>Q5.</b> Detached HEAD là gì? Có nguy hiểm không?</summary>

Là khi `.git/HEAD` chứa mã commit thay vì tên nhánh (sau `git switch --detach <commit>`, `git checkout <tag>`, hoặc giữa lúc rebase). Xem code thì không sao. Commit ở trạng thái này thì commit mới không được nhánh nào trỏ tới; chuyển đi chỗ khác là "mất dấu". Cứu bằng `git branch <tên> <mã>`; nếu quên mã thì tìm trong `git reflog`.

</details>

<details>
<summary><b>Q6.</b> Git có ghi lại việc đổi tên file không?</summary>

Không. Tree chỉ lưu "tên → blob". Khi hiển thị (`git log --follow`, `git diff -M`, `git status`), Git **phát hiện** đổi tên bằng cách so độ giống nhau giữa file bị xóa và file được thêm (mặc định ngưỡng 50%). Vì thế nên tách "đổi tên" và "sửa nhiều nội dung" thành hai commit để Git nhận ra đổi tên tốt hơn.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- Ba khu vực: **Working** (đĩa) → `add` → **Index** (bản nháp đầy đủ của commit tới) → `commit` → **Repository**. Commit chụp **index**, không chụp đĩa.
- Kho object định địa chỉ theo nội dung: **blob** (nội dung file), **tree** (thư mục), **commit** (tree + cha + người + giờ + lời nhắn). Cùng nội dung thì cùng mã, nên snapshot mà vẫn gọn.
- Đổi bất kỳ thứ gì trong commit thì mã đổi, kéo theo mọi commit con. "Sửa lịch sử" = tạo commit mới.
- **Branch** = file 41 byte chứa mã commit. **HEAD** = file ghi "đang đứng ở nhánh nào". Commit chỉ dời nhánh mà HEAD trỏ tới.
- `origin/main` là sổ tay ghi lần cuối thấy GitHub. `fetch` cập nhật sổ tay; `pull` = fetch + gộp; `push` gửi đi.
- `.gitignore` không áp dụng cho file đã theo dõi; dùng `git rm --cached`. Bí mật đã push là đã lộ.
- Windows: `.gitattributes` của TicketHub giữ LF thống nhất.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| `MM` trong `git status -s` nghĩa là gì? | Đã stage một bản, sau đó sửa tiếp trên đĩa |
| `git diff` không tham số so sánh gì với gì? | Working với Index |
| Blob có chứa tên file không? | Không, tên nằm trong tree |
| Branch nằm ở đâu trên đĩa? | `.git/refs/heads/<tên>` (hoặc `packed-refs`) |
| Nội dung `.git/HEAD` bình thường? | `ref: refs/heads/<nhánh>` |
| Vì sao `commit --amend` đổi mã commit? | Nội dung commit đổi thì mã băm đổi; thực chất là commit mới |
| `git fetch` có đổi file trên đĩa không? | Không |
| "Ahead by 1" nghĩa là gì? | Local có 1 commit mà `origin/<nhánh>` chưa có |
| Cách gỡ file đã commit khỏi Git nhưng giữ trên đĩa? | `git rm --cached <file>` + `.gitignore` |
| Vì sao phải tự bật `core.hooksPath`? | Git không tự chạy script đi kèm repo tải về, vì lý do bảo mật |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao Git có thể giữ 1.000 phiên bản của project mà ổ đĩa không đầy, và vì sao không ai sửa lén được một phiên bản cũ?"** Nếu bạn nói được ý "tủ đồ đánh số theo chính món đồ" và "móc xích mã băm", bạn đã hiểu bài.

### 14.4. Luyện thêm

- learngitbranching.js.org: phần "Introduction Sequence" (commit, branch, merge, rebase trực quan).
- Làm lại mục 3–5 nhưng xem `.git` bằng `git cat-file` sau **mỗi** lệnh.

## Đọc thêm

- *Pro Git* (Scott Chacon, Ben Straub, bản 2, miễn phí tại git-scm.com/book): chương 1 "Getting Started", chương 2 "Git Basics", mục 3.1 "Branches in a Nutshell", mục 3.5 "Remote Branches", chương 10 "Git Internals" (10.2 Git Objects, 10.3 Git References, 10.4 Packfiles).
- Tài liệu `git help gitignore` và `git help gitattributes` (cú pháp đầy đủ).
- GitHub Docs: "Configuring Git to handle line endings".
- ohshitgit.com: các tình huống cứu nguy, viết vui và ngắn.
