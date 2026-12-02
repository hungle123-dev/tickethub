# G1.06 — Linux và dòng lệnh

| | |
|---|---|
| **Mức** | ⚪ Bổ trợ (nhưng phần 7 nên đọc sớm, vì hook của repo là shell script) |
| **Thời lượng** | Đọc 70–90 phút · Luyện tập 1,5–2 giờ |
| **Cần biết trước** | Không bắt buộc. Biết [G1.01 Git cơ bản](01-git-co-ban.md) thì ví dụ dễ theo hơn. Phần process liên quan [G0.14 Hệ điều hành](../gd0-nen-tang/14-he-dieu-hanh.md) |
| **Dùng cho** | INF-02 (hook `commit-msg`, `pre-push` và `scripts/check-commit-msg.sh`) · đọc log CI ở [G1.05](05-ci.md) · M5 (Docker, server, SSH) |
| **Roadmap** | GĐ1 — Linux/CLI: file, quyền, process, pipe, grep/awk/sed, shell script |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Đọc** một dòng `ls -l` như `-rwxr-xr-x ... mvnw`, đổi quyền bằng `chmod`, và giải thích vì sao Git lưu `mvnw` với mode `100755`.
2. **Giải thích** ba luồng stdin/stdout/stderr, dự đoán kết quả của `cmd > f 2>&1` so với `cmd 2>&1 > f`, và nối lệnh bằng pipe.
3. **Trả lời câu hỏi thật về repo** bằng `find`, `grep`, `xargs`, `sort`, `uniq`, `awk`, `sed`: có bao nhiêu test, file nào dài nhất, còn TODO nào không, plugin nào phiên bản mấy.
4. **Quản lý process**: tìm, dừng êm, dừng cưỡng bức; đọc được mã thoát 0, 1, 2, 126, 127, 130, 137, 143.
5. **Đọc hiểu từng dòng** `scripts/check-commit-msg.sh` và dự đoán đúng script chấp nhận hay từ chối một commit message.
6. **Viết** một script Bash nhỏ an toàn: `set -euo pipefail`, biến trong nháy kép, mã thoát có ý nghĩa.

## Bản đồ bài học

```
 1. Vì sao dòng lệnh ──► 2. File, đường dẫn ──► 3. Quyền ──► 4. Ba luồng và pipe
                                                                   │
 7. Đọc script thật của repo ◄── 6. Process, signal, biến môi trường ◄── 5. find/grep/xargs/awk/sed
          │
          ▼
 8. SSH ──► 9. Luyện tập ──► 10. Áp dụng vào TicketHub ──► 11. Sai lầm ──► 12. Phỏng vấn ──► 13. Ôn tập
```

> **Dùng Windows?** Cài Git là có **Git Bash**, đủ để làm gần hết bài này. Muốn có Linux thật (đúng như máy CI và server), dùng **WSL**. Bài sẽ ghi chú chỗ nào Git Bash khác Linux. Trong Git Bash, ổ `F:\tickethub` hiện ra là `/f/tickethub`.

---

## 1. Vì sao cần dòng lệnh?

### 1.1. Tình huống

Cuối Sprint 2, trước buổi tự review, bạn muốn trả lời ba câu hỏi về TicketHub:

1. Có bao nhiêu method test? File test nào nhiều nhất?
2. File code chính nào dài nhất (để xem có cần tách không)?
3. Còn comment `TODO` hay `FIXME` nào bị bỏ quên không?

**Cách ngây thơ:** mở IDE, bấm vào từng file, đếm bằng mắt, ghi ra giấy. Với 20 file hiện tại thì mất 15 phút. Đến M3 có vài trăm file thì không ai làm nổi, và lần sau muốn đếm lại thì phải làm lại từ đầu.

Thêm nữa, có những chỗ **không có IDE**: máy CI (runner Ubuntu, [G1.05](05-ci.md)) chỉ có dòng lệnh; server ở M5 bạn chỉ vào được qua SSH; container Docker thường còn không có cả trình soạn thảo.

**Với dòng lệnh**, câu hỏi 1 là một dòng (chạy thật trên repo, mục 5.2):

```bash
$ grep -rc '@Test' src/test --include='*.java' | sort -t: -k2 -nr
src/test/java/io/tickethub/domain/SeatTest.java:12
src/test/java/io/tickethub/domain/MoneyTest.java:12
src/test/java/io/tickethub/TicketHubAppTest.java:4
src/test/java/io/tickethub/domain/SeatCodeTest.java:3
src/test/java/io/tickethub/domain/SeatTransitionTest.java:2
```

Chạy lại lúc nào cũng được, cho repo bao nhiêu file cũng được, và có thể dán vào một script để CI chạy.

### 1.2. Ví dụ đời thường: bàn phân loại thư ở bưu điện

Một bưu cục có dãy bàn nối nhau. Bàn 1 chỉ làm một việc: bỏ thư ngoại tỉnh ra. Bàn 2: xếp thư theo phường. Bàn 3: đếm mỗi phường bao nhiêu thư. Không bàn nào biết cả quy trình; mỗi bàn nhận một chồng thư, làm đúng một việc, đẩy chồng thư sang bàn sau.

Muốn đổi quy trình (ví dụ chỉ đếm thư bảo đảm)? Không phải đào tạo lại ai: chèn thêm một bàn "lọc thư bảo đảm" vào giữa.

Đó là **triết lý Unix**: mỗi chương trình làm **một việc nhỏ** và làm tốt; chương trình nhận **văn bản** vào và đưa **văn bản** ra; nối chúng lại bằng **pipe** (`|`) để làm việc lớn. Lệnh ở mục 1.1 là ba bàn: `grep` (đếm trong từng file), `sort` (sắp xếp), và terminal (in ra).

> 💬 **Nói thật:** dòng lệnh có cú pháp khó nhớ và ít "tha thứ" (`rm` không có thùng rác). Bạn không cần thuộc hết; cần hiểu **mô hình** (luồng văn bản, mã thoát, quyền) để tự tra được phần còn lại. Bài này ưu tiên mô hình, và mọi ví dụ đều chạy trên chính repo TicketHub.

---

## 2. File và đường dẫn

### 2.1. Cây thư mục

Linux có **một gốc duy nhất** là `/`. Mọi thứ, kể cả ổ đĩa khác, đều được gắn vào đâu đó dưới gốc này.

```
/
├── home/an/              thư mục nhà của người dùng "an", viết tắt là ~
│   ├── .m2/              ~/.m2: kho thư viện của Maven (G1.04)
│   └── tickethub/        repo của bạn
├── etc/                  cấu hình hệ thống
├── var/log/              log của hệ thống và dịch vụ
├── tmp/                  file tạm, có thể bị xóa khi khởi động lại
└── usr/bin/              chương trình (bash, grep, git...)
```

- **Đường dẫn tuyệt đối** bắt đầu từ `/`: `/home/an/tickethub/pom.xml`.
- **Đường dẫn tương đối** tính từ thư mục hiện tại: đang ở `~/tickethub` thì `pom.xml` là đủ.
- `.` là thư mục hiện tại, `..` là thư mục cha, `~` là thư mục nhà.
- **File ẩn** là file có tên bắt đầu bằng dấu chấm. TicketHub có nhiều: `.gitignore`, `.gitattributes`, `.editorconfig`, `.githooks/`, `.mvn/`, `.github/`. `ls` thường không hiện chúng; `ls -a` mới hiện.

### 2.2. Các lệnh hằng ngày

| Lệnh | Làm gì | Ví dụ trên TicketHub |
|---|---|---|
| `pwd` | In thư mục hiện tại | |
| `ls -la` | Liệt kê cả file ẩn, kèm quyền, chủ sở hữu, kích thước | `ls -la .githooks` |
| `cd <dir>`, `cd ..`, `cd ~`, `cd -` | Di chuyển; `cd -` quay lại thư mục vừa ở | `cd src/main/java/io/tickethub` |
| `mkdir -p a/b/c` | Tạo thư mục, tạo luôn các cấp cha còn thiếu | |
| `cp -r`, `mv`, `rm`, `rm -r` | Chép, di chuyển hoặc đổi tên, xóa. **Không có thùng rác** | |
| `cat`, `less` | In cả file; xem từng trang (`q` để thoát, `/từ` để tìm) | `less pom.xml` |
| `head -n 20`, `tail -n 20` | 20 dòng đầu, cuối | `head -n 12 scripts/check-commit-msg.sh` |
| `tail -f <file>` | Theo dõi file đang được ghi thêm (log) | Dùng nhiều từ M3 khi app ghi log ra file |
| `wc -l` | Đếm dòng | `wc -l pom.xml` → `224 pom.xml` |

### 2.3. Ví dụ: đọc `ls -la` ở gốc repo

```
$ ls -la
drwxr-xr-x 1 admin 197121     0 Dec  2 08:38 .githooks
drwxr-xr-x 1 admin 197121     0 Dec  2 08:38 .github
drwxr-xr-x 1 admin 197121     0 Dec  2 08:38 .mvn
-rwxr-xr-x 1 admin 197121 11790 Dec  2 08:38 mvnw
-rw-r--r-- 1 admin 197121  8481 Dec  2 08:38 mvnw.cmd
-rw-r--r-- 1 admin 197121  7603 Dec  2 08:38 pom.xml
drwxr-xr-x 1 admin 197121     0 Dec  2 08:38 scripts
...
```

Cột đầu là **loại và quyền**, rồi số liên kết, chủ sở hữu, nhóm (ở Git Bash là một con số), kích thước tính bằng byte, thời điểm sửa, tên. Mục 3 giải mã cột đầu.

---

## 3. Quyền truy cập

### 3.1. Bài toán

Trên một server có nhiều người dùng và nhiều dịch vụ, không phải ai cũng được đọc file khóa bí mật, không phải file nào cũng được phép **chạy như một chương trình**. Linux giải quyết bằng một bộ quyền rất gọn gắn vào mỗi file.

**Ví dụ đời thường:** chìa khóa căn hộ chung cư. Chủ căn hộ có chìa mở cửa, sửa nhà. Người trong gia đình (nhóm) vào được, nhưng không được đập tường. Hàng xóm (người khác) chỉ được nhìn biển số nhà.

### 3.2. Giải mã `-rwxr-xr-x`

```
 -  rwx  r-x  r-x      mvnw
 │   │    │    │
 │   │    │    └── người khác (others): r-x  đọc, chạy; không ghi
 │   │    └─────── nhóm (group):         r-x  đọc, chạy; không ghi
 │   └──────────── chủ (user):           rwx  đọc, ghi, chạy
 └──────────────── loại: - file thường, d thư mục, l liên kết tượng trưng
```

| Quyền | Với file | Với thư mục |
|---|---|---|
| `r` (read) | Đọc nội dung | Liệt kê tên các file bên trong |
| `w` (write) | Sửa nội dung | Tạo, xóa, đổi tên file bên trong |
| `x` (execute) | **Chạy như chương trình** | **Đi vào** (`cd`) và truy cập file bên trong |

**Dạng số (bát phân):** `r = 4`, `w = 2`, `x = 1`, cộng lại cho mỗi nhóm.

```
rwx r-x r-x  =  (4+2+1) (4+0+1) (4+0+1)  =  755
rw- r-- r--  =  (4+2+0) (4+0+0) (4+0+0)  =  644
rw- --- ---  =  (4+2+0) (0)     (0)      =  600
```

```bash
chmod +x mvnw          # thêm quyền chạy cho cả ba nhóm
chmod 755 deploy.sh    # đặt đúng rwxr-xr-x
chmod 600 ~/.ssh/id_ed25519   # khóa bí mật: chỉ chủ đọc/ghi (SSH từ chối khóa có quyền rộng hơn)
```

### 3.3. Vì sao `mvnw` cần `x`, và Git lưu quyền thế nào

Khi bạn gõ `./mvnw verify`, hệ điều hành kiểm tra quyền `x` của file. Không có thì báo `Permission denied` (mã thoát 126, mục 6.4). Vì vậy `mvnw` phải có quyền chạy trên **mọi máy clone về**, kể cả máy CI.

Git không lưu đầy đủ chuỗi quyền. Với file thường, nó chỉ lưu **một trong hai** mode: `100644` (file thường) hoặc `100755` (file chạy được). Xem bằng:

```
$ git ls-files -s mvnw mvnw.cmd scripts/check-commit-msg.sh .githooks/*
100755 21934c2... 0	.githooks/commit-msg
100755 f46fd6a... 0	.githooks/pre-push
100755 bd8896b... 0	mvnw
100644 92450f9... 0	mvnw.cmd
100755 a4e395a... 0	scripts/check-commit-msg.sh
```

`mvnw.cmd` là `100644` vì Windows không dùng bit `x`; nó chạy theo đuôi `.cmd`.

**Bẫy trên Windows:** hệ thống file NTFS không có bit `x`, nên Git for Windows thường đặt `core.fileMode=false` (repo TicketHub trên máy viết bài cũng vậy) và **không** tự nhận ra thay đổi quyền. Git Bash còn "đoán" quyền `x` dựa vào dòng `#!` ở đầu file, nên `ls -l` có thể hiện `rwx` mà Git vẫn lưu `100644`. Muốn chắc một script mới tạo sẽ chạy được trên Linux, đặt quyền trực tiếp trong Git:

```bash
git update-index --chmod=+x scripts/new-script.sh
git ls-files -s scripts/new-script.sh     # phải thấy 100755
```

Quên bước này, script chạy được trên máy Windows của bạn nhưng CI báo `Permission denied`.

### 3.4. `root` và `sudo`

`root` là tài khoản có mọi quyền. `sudo <lệnh>` chạy một lệnh với quyền root. Dùng có chủ đích (cài phần mềm, sửa cấu hình hệ thống), không "sudo cho chắc": một lệnh sai chạy với quyền root có thể phá cả máy. Ứng dụng như TicketHub ở M5 cũng sẽ chạy bằng tài khoản thường trong container, không chạy bằng root ([G6.01](../gd6-devops/01-docker.md)).

> ✅ **Tự kiểm tra 3:** (a) `chmod 640 secret.txt` nghĩa là gì? (b) Một thư mục có quyền `r--` (không có `x`). Bạn có `cd` vào được không? (c) Bạn tạo `scripts/count-tests.sh` trên Windows, commit, push. CI chạy `./scripts/count-tests.sh` và báo `Permission denied`. Sửa thế nào?
> <details><summary>Đáp án</summary>(a) Chủ: đọc và ghi (6). Nhóm: chỉ đọc (4). Người khác: không có quyền gì (0). (b) Không: <code>cd</code> vào thư mục cần quyền <code>x</code>. Với <code>r</code> bạn chỉ liệt kê được tên file. (c) <code>git update-index --chmod=+x scripts/count-tests.sh</code>, commit, push. Hoặc gọi <code>bash scripts/count-tests.sh</code>: khi đó bash là chương trình được chạy, script chỉ cần quyền đọc. Đó là lý do <code>pr-title.yml</code> gọi <code>bash scripts/check-commit-msg.sh</code>.</details>

---

## 4. Ba luồng dữ liệu, chuyển hướng và pipe

### 4.1. Mỗi process có ba "ống" mặc định

```
                 ┌──────────────┐
  stdin  (0) ──► │              │ ──► stdout (1)   kết quả bình thường
  bàn phím       │   chương     │
                 │    trình     │ ──► stderr (2)   thông báo lỗi, cảnh báo
                 └──────────────┘
                       │
                       └──► mã thoát (exit code): 0 = thành công, khác 0 = thất bại
```

Số 0, 1, 2 là **file descriptor**: số hiệu mà hệ điều hành dùng để chỉ các luồng đã mở. Tách stdout và stderr là thiết kế có chủ đích: bạn có thể ghi kết quả vào file mà vẫn thấy lỗi trên màn hình. Script `check-commit-msg.sh` in mọi thông báo lỗi ra stderr (`>&2`), đúng theo quy ước này.

### 4.2. Chuyển hướng

| Cú pháp | Nghĩa |
|---|---|
| `cmd > out.txt` | stdout ghi đè vào file |
| `cmd >> out.txt` | stdout ghi nối vào cuối file |
| `cmd 2> err.txt` | stderr vào file |
| `cmd > all.txt 2>&1` | stdout vào file, rồi stderr "đi theo" stdout: cả hai vào file |
| `cmd < in.txt` | stdin đọc từ file |
| `cmd > /dev/null` | Vứt bỏ stdout (`/dev/null` là "hố đen": ghi vào là mất) |
| `cmd <<EOF ... EOF` | **Heredoc**: đưa một khối văn bản nhiều dòng vào stdin. Hai script hook dùng cách này để in thông báo lỗi |

**Thứ tự có ý nghĩa.** Shell xử lý chuyển hướng **từ trái sang phải**, và `2>&1` nghĩa là "cho stderr trỏ tới **nơi stdout đang trỏ tới, ngay lúc này**". Mô phỏng hai cách viết với lệnh `ls /nonexist` (chỉ sinh ra lỗi):

```
ls /nonexist > /dev/null 2>&1
  bước 1: stdout → /dev/null
  bước 2: stderr → (nơi stdout đang trỏ) = /dev/null       ⇒ không thấy gì cả

ls /nonexist 2>&1 > /dev/null
  bước 1: stderr → (nơi stdout đang trỏ) = màn hình/pipe
  bước 2: stdout → /dev/null                               ⇒ vẫn thấy lỗi
```

Kiểm chứng bằng cách đếm số dòng đi qua pipe:

```
$ ls /nonexist 2>&1 >/dev/null | wc -l
1
$ ls /nonexist >/dev/null 2>&1 | wc -l
0
```

### 4.3. Pipe

`cmd1 | cmd2` nối **stdout** của `cmd1` vào **stdin** của `cmd2`. Chỉ stdout chảy qua ống; stderr vẫn ra màn hình (trừ khi bạn `2>&1` trước ống). Hai lệnh chạy **đồng thời**: `cmd2` xử lý dần dần dữ liệu `cmd1` đang đẩy ra, không phải đợi `cmd1` xong.

`tee` là "chữ T" trên đường ống: vừa cho dữ liệu chảy tiếp, vừa ghi một bản vào file. Ví dụ `./mvnw verify | tee build.log`: vừa xem trên màn hình, vừa lưu log để phân tích sau ([G1.04](04-maven.md)).

### 4.4. Mã thoát của một pipeline, và `pipefail`

Mặc định, mã thoát của cả pipeline là **mã của lệnh cuối cùng**. Lệnh giữa hỏng cũng bị che:

```
$ bash -c 'false | true; echo "không pipefail: $?"'
không pipefail: 0
$ bash -c 'set -o pipefail; false | true; echo "có pipefail: $?"'
có pipefail: 1
```

(`false` là lệnh luôn thất bại, `true` luôn thành công, `$?` là mã thoát của lệnh vừa chạy.) Với `pipefail`, pipeline thất bại nếu **bất kỳ** lệnh nào trong đó thất bại. Mục 7 sẽ thấy tùy chọn này vừa có ích vừa có thể gây bất ngờ.

---

## 5. Hộp công cụ xử lý văn bản, trên repo thật

Mọi lệnh dưới đây chạy ở **thư mục gốc của repo TicketHub**, kết quả là kết quả thật ở thời điểm viết bài (repo có 20 file `.java`). Repo lớn dần thì số của bạn sẽ khác, nhưng cách đọc không đổi.

### 5.1. `find`: tìm file theo tên, loại, kích thước, thời gian

```bash
$ find src -name '*.java' | wc -l
20
$ find src/main -name '*.java' ! -name 'package-info.java' | wc -l
9
```

- `find <nơi bắt đầu> <điều kiện>...`: đi đệ quy qua mọi thư mục con.
- `-name '*.java'`: tên khớp mẫu. **Nhớ đặt mẫu trong nháy đơn**, để shell không tự mở rộng `*.java` trước khi `find` nhìn thấy.
- `!` là "không": loại 6 file `package-info.java` ra, còn 9 file code thật. Đây cũng là con số "9 classes" JaCoCo báo trong log CI ([G1.04](04-maven.md)).
- Điều kiện khác hay dùng: `-type f` (chỉ file), `-type d` (chỉ thư mục), `-newer pom.xml` (sửa sau `pom.xml`), `-size +1M`.

### 5.2. `grep`: tìm dòng khớp mẫu

**Câu hỏi: có bao nhiêu `@Test`?**

```bash
$ grep -rh '@Test' src/test | wc -l
33
$ grep -rhE '@(Test|ParameterizedTest)\b' src/test | wc -l
39
```

| Cờ | Nghĩa |
|---|---|
| `-r` | Đệ quy trong thư mục |
| `-n` | In số dòng |
| `-c` | Chỉ in **số dòng khớp** (mỗi file một số) |
| `-h` / `-H` | Không in / in tên file trước mỗi dòng |
| `-l` | Chỉ in tên file có khớp |
| `-o` | Chỉ in **phần khớp**, không in cả dòng |
| `-v` | Đảo ngược: dòng **không** khớp |
| `-i` | Không phân biệt hoa thường |
| `-w` | Khớp nguyên từ |
| `-E` | Regex mở rộng (`|`, `+`, `?`, `()` không cần `\`) |
| `--include='*.java'` | Chỉ xét file khớp mẫu |

Vì sao 33 mà log CI báo 75 test? Vì `@ParameterizedTest` chạy nhiều lần, mỗi bộ dữ liệu một lần ([G1.04](04-maven.md)). `grep` đếm **dòng chữ**, Surefire đếm **lần chạy**. Biết công cụ đang đếm cái gì là nửa đầu của việc đọc số liệu đúng.

**Câu hỏi: test dùng những annotation nào, bao nhiêu lần?**

```bash
$ grep -rhoE '@[A-Z][A-Za-z]+' src/test | sort | uniq -c | sort -rn
     33 @Test
      7 @Nested
      6 @ParameterizedTest
      3 @ValueSource
      2 @CsvSource
      1 @Override
      1 @NullAndEmptySource
      1 @MethodSource
```

Đi từng bàn trong "bưu cục":

```
grep -rhoE '@[A-Z][A-Za-z]+' src/test   →  @Test, @Nested, @Test, @ParameterizedTest, ...   (mỗi annotation một dòng)
| sort                                  →  @CsvSource, @CsvSource, @MethodSource, @Nested, ... (dòng giống nhau nằm cạnh nhau)
| uniq -c                               →     2 @CsvSource,  1 @MethodSource,  7 @Nested, ... (gộp dòng LIỀN KỀ, đếm)
| sort -rn                              →    33 @Test,  7 @Nested,  6 @ParameterizedTest, ...  (theo số, giảm dần)
```

`uniq` chỉ gộp các dòng **liền kề**, nên phải `sort` trước. Quên `sort` là lỗi kinh điển.

**Câu hỏi: còn TODO nào không?**

```bash
$ grep -rnE 'TODO|FIXME' src
$ echo $?
1
```

Không in gì, và mã thoát là **1**. Với `grep`, mã thoát mang nghĩa riêng: **0 = có dòng khớp, 1 = không có dòng nào khớp, 2 = lỗi** (ví dụ file không tồn tại). "Không tìm thấy" không phải lỗi, nhưng mã khác 0. Điều này sẽ quay lại "cắn" ta ở mục 7.5.

**Regex tối thiểu cần biết:**

| Ký hiệu | Nghĩa | Ví dụ |
|---|---|---|
| `^`, `$` | Đầu dòng, cuối dòng | `'^#'` dòng bắt đầu bằng `#` |
| `.` | Một ký tự bất kỳ | |
| `*`, `+`, `?` | Lặp 0+ lần, 1+ lần, 0–1 lần (`+`, `?` cần `-E`) | |
| `[abc]`, `[^abc]`, `[a-z]` | Một ký tự trong tập, ngoài tập, trong khoảng | |
| `[[:space:]]` | Khoảng trắng bất kỳ (cách, tab, xuống dòng...) | |
| `a|b`, `( )` | Hoặc, nhóm (cần `-E`) | `'TODO|FIXME'` |
| `\b` | Ranh giới từ | `'@Test\b'` không khớp `@TestFactory` |

### 5.3. `xargs`: biến dòng thành tham số

Một số lệnh đọc **stdin** (`grep`, `sort`, `wc` khi không có tên file). Một số khác chỉ nhận **tham số** (`rm`, `wc -l file1 file2`). `xargs` là cầu nối: đọc các dòng từ stdin, rồi gọi lệnh với chúng làm tham số.

**Câu hỏi: file code chính nào dài nhất?**

```bash
$ find src/main -name '*.java' ! -name 'package-info.java' -print0 | xargs -0 wc -l | sort -n
   16 src/main/java/io/tickethub/domain/SeatStatus.java
   16 src/main/java/io/tickethub/domain/error/InvalidInputException.java
   22 src/main/java/io/tickethub/domain/error/DomainException.java
   35 src/main/java/io/tickethub/domain/error/SeatNotAvailableException.java
   43 src/main/java/io/tickethub/domain/error/InvalidSeatTransitionException.java
   46 src/main/java/io/tickethub/TicketHubApp.java
   76 src/main/java/io/tickethub/domain/SeatCode.java
  112 src/main/java/io/tickethub/domain/Seat.java
  135 src/main/java/io/tickethub/domain/Money.java
  501 total
```

`-print0` và `xargs -0` dùng ký tự rỗng (byte 0) để ngăn cách tên file thay vì xuống dòng. Tên file có dấu cách (`My File.java`) sẽ không bị tách đôi. Thói quen tốt: hễ nối `find` với `xargs` là dùng cặp này.

Liên hệ: Checkstyle của TicketHub giới hạn **cả file** tối đa 500 dòng (`FileLength`) và **mỗi method** tối đa 40 dòng. `Money.java` 135 dòng là còn rất xa giới hạn.

### 5.4. `awk`: mỗi dòng là một hàng, mỗi từ là một cột

`awk` đọc từng dòng, **tách thành các trường** (mặc định theo khoảng trắng), đặt tên `$1`, `$2`, ..., `$NF` (trường cuối; `NF` là số trường). Chương trình awk là các cặp `mẫu { hành động }`: dòng nào khớp mẫu thì làm hành động. Khối `BEGIN {...}` chạy trước dòng đầu, `END {...}` chạy sau dòng cuối.

**Câu hỏi: file nào dài hơn 50 dòng? Trung bình mỗi file bao nhiêu dòng?**

```bash
$ find src/main -name '*.java' ! -name 'package-info.java' -print0 | xargs -0 wc -l \
    | awk '$2 != "total" && $1 > 50 {print $1, $2}'
135 src/main/java/io/tickethub/domain/Money.java
112 src/main/java/io/tickethub/domain/Seat.java
76 src/main/java/io/tickethub/domain/SeatCode.java

$ find src/main -name '*.java' ! -name 'package-info.java' -print0 | xargs -0 wc -l \
    | awk '$2 != "total" {n++; s += $1} END {printf "%d file, trung bình %.1f dòng\n", n, s/n}'
9 file, trung bình 55.7 dòng
```

Với dòng `  135 src/.../Money.java`, `$1` là `135`, `$2` là đường dẫn. Mẫu `$2 != "total"` bỏ dòng tổng do `wc` in thêm. (Thứ tự file in ra là thứ tự `find` gặp chúng, không nhất thiết theo bảng chữ cái.)

**Tách theo ký tự khác bằng `-F`.** Thống kê loại commit theo Conventional Commits:

```bash
$ git log --format=%s | awk -F'[(:]' '{print $1}' | sort | uniq -c | sort -rn
      3 docs
      2 chore
      1 test
      1 feat
      1 ci
```

`--format=%s` in mỗi commit một dòng tiêu đề, ví dụ `feat(domain): add SeatCode, Money and Seat (#33)`. `-F'[(:]'` tách tại `(` hoặc `:`, nên `$1` là `feat`. (Đây là 8 commit lúc viết bài; repo của bạn sẽ có nhiều hơn.)

**Đọc log CI.** Dòng kết quả test của Surefire trông như sau. Tách theo "dấu cách hoặc dấu phẩy, một hay nhiều":

```
[INFO] Tests run: 28, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.228 s -- in io.tickethub.domain.SeatCodeTest
  $1    $2   $3  $4    $5     $6   $7    $8    $9    $10  $11   $12    $13  $14 $15 $16  $17 (= $NF)
```

```bash
$ grep -- '-- in ' ci.log | awk -F'[ ,]+' '{print $4, $NF}' | sort -rn
28 io.tickethub.domain.SeatCodeTest
17 io.tickethub.domain.MoneyTest
14 io.tickethub.domain.SeatTransitionTest
12 io.tickethub.domain.SeatTest
4 io.tickethub.TicketHubAppTest
```

(`ci.log` lấy từ GitHub bằng lệnh ở [G1.05](05-ci.md). `grep --` báo cho grep biết hết phần cờ, để mẫu `-- in ` bắt đầu bằng dấu gạch không bị hiểu nhầm là cờ.)

### 5.5. `sed`: sửa dòng trên đường ống

`sed` (stream editor) đọc từng dòng, áp lệnh sửa, in ra. Hai lệnh dùng nhiều nhất:

- `s/cũ/mới/` thay thế lần khớp đầu tiên trên mỗi dòng; thêm `g` ở cuối để thay mọi lần khớp.
- `/mẫu/d` xóa các dòng khớp mẫu.

**Câu hỏi: picocli đang ở phiên bản nào? Liệt kê mọi phiên bản ghim trong POM.**

```bash
$ sed -n 's/.*<picocli.version>\(.*\)<\/picocli.version>.*/\1/p' pom.xml
4.7.7

$ grep -oE '<[a-z.-]+\.version>[^<]+' pom.xml | sed -E 's/<([^>]+)>/\1 = /'
picocli.version = 4.7.7
junit.version = 6.1.3
assertj.version = 3.27.7
google-java-format.version = 2.0.0
checkstyle.version = 14.5.0
maven-enforcer-plugin.version = 3.7.0
maven-compiler-plugin.version = 3.16.0
maven-surefire-plugin.version = 3.6.1
maven-jar-plugin.version = 3.5.1
maven-checkstyle-plugin.version = 3.6.0
spotless-maven-plugin.version = 3.12.0
jacoco-maven-plugin.version = 0.8.16
exec-maven-plugin.version = 3.8.0
```

- `-n` tắt việc tự in mọi dòng; cờ `p` sau lệnh `s` chỉ in dòng **đã thay thế thành công**. Kết hợp lại: "chỉ in phần trích ra".
- `\(...\)` (hoặc `(...)` khi có `-E`) bắt một nhóm; `\1` là nội dung nhóm đó.
- `sed -i` **sửa thẳng vào file**. Cẩn thận: không có hoàn tác (trừ khi file nằm trong Git), và cú pháp khác nhau giữa GNU sed (Linux) và BSD sed (macOS cần `sed -i ''`).

> 💬 **Nói thật:** dùng `grep`/`sed` để đọc XML chỉ ổn cho câu hỏi nhanh với file có định dạng quen thuộc như `pom.xml` của TicketHub. Với việc nghiêm túc, dùng công cụ hiểu XML (`./mvnw help:evaluate`, hoặc `xmllint`). Regex không hiểu cấu trúc lồng nhau.

### 5.6. Vài lệnh nhỏ khác

| Lệnh | Làm gì | Ví dụ |
|---|---|---|
| `sort -n`, `-r`, `-k2`, `-t:` | Sắp theo số, giảm dần, theo cột 2, tách cột bằng `:` | `sort -t: -k2 -nr` ở mục 1.1 |
| `uniq -c` | Gộp dòng liền kề giống nhau, kèm số lần | Mục 5.2 |
| `cut -d' ' -f2-`, `cut -f3-` | Lấy cột theo ký tự ngăn cách (mặc định là tab) | Làm sạch log CI ở [G1.05](05-ci.md) |
| `tr -d '\r'` | Xóa ký tự | Bỏ ký tự CR của file kiểu Windows (mục 7) |
| `head -n 1` | Lấy dòng đầu | Mục 7 |
| `nl` | Đánh số dòng | |

> ✅ **Tự kiểm tra 5:** (a) Vì sao `grep -rc '@Test' src/test | sort | uniq -c` không cho ra điều bạn muốn? (b) Lệnh nào in các file test **không** có `@Nested`?
> <details><summary>Đáp án</summary>(a) <code>grep -c</code> đã cho mỗi file một dòng dạng <code>đường-dẫn:số</code>, các dòng đều khác nhau, nên <code>uniq -c</code> chỉ gắn số 1 vào từng dòng. Muốn sắp theo số thì dùng <code>sort -t: -k2 -nr</code>. (b) <code>grep -rL '@Nested' src/test</code>: <code>-L</code> là ngược của <code>-l</code>, in file <b>không</b> có dòng khớp. Hoặc <code>grep -rc '@Nested' src/test | grep ':0$'</code>.</details>

---

## 6. Process, signal và biến môi trường

### 6.1. Process là gì

Một **process** (tiến trình) là một chương trình **đang chạy**, có số hiệu riêng (**PID**), bộ nhớ riêng, ba luồng stdin/stdout/stderr riêng, và một **process cha** đã khởi động nó ([G0.14](../gd0-nen-tang/14-he-dieu-hanh.md)). Gõ `./mvnw verify` trong bash: bash (cha) tạo process con chạy `mvnw`; `mvnw` dùng `exec` để **thay chính nó** bằng process `java` chạy Maven; Surefire lại tạo thêm một process `java` con để chạy test.

| Lệnh | Làm gì |
|---|---|
| `ps aux` | Mọi process trên máy (Linux). `ps aux | grep java` để lọc |
| `pgrep -f tickethub` | In PID của process có dòng lệnh chứa "tickethub" |
| `jps -l` | Công cụ của JDK: liệt kê các JVM đang chạy kèm tên class chính |
| `top`, `htop` | CPU, RAM theo thời gian thực |
| `cmd &` | Chạy nền, trả lại dấu nhắc ngay |
| `jobs`, `fg`, `Ctrl+Z` | Xem việc chạy nền, đưa về tiền cảnh, tạm dừng việc đang chạy |
| `lsof -i :8080` hoặc `ss -ltnp` | Ai đang giữ cổng 8080 (cần từ M3 khi có server HTTP) |

### 6.2. Signal: cách nói chuyện với process

**Signal** là thông điệp ngắn mà hệ điều hành gửi tới process.

| Signal | Số | Gửi bằng | Ý nghĩa | Process có thể xử lý? |
|---|---|---|---|---|
| `SIGINT` | 2 | `Ctrl+C` | "Người dùng muốn dừng" | Có |
| `SIGTERM` | 15 | `kill <pid>` (mặc định) | "Hãy dừng **êm**: dọn dẹp rồi thoát" | Có |
| `SIGKILL` | 9 | `kill -9 <pid>` | "Chết ngay" | **Không**, hệ điều hành giết luôn |

**Ví dụ đời thường:** `SIGTERM` là nhắc khách "quán sắp đóng cửa, anh chị thanh toán giúp"; `SIGKILL` là cúp điện.

Vì sao quan trọng với TicketHub? Ở M3 trở đi, app sẽ giữ kết nối database và có thể đang ghi dở một booking. Java chạy các **shutdown hook** khi nhận `SIGTERM`/`SIGINT`, cho phép đóng kết nối, ghi nốt dữ liệu. `SIGKILL` thì không hook nào chạy được. Docker khi dừng container gửi `SIGTERM` trước, chờ một khoảng (mặc định 10 giây), rồi mới `SIGKILL`. Nên luôn thử `kill` thường trước `kill -9`.

### 6.3. Biến môi trường

Mỗi process mang theo một bộ cặp `TÊN=giá trị`, được **chép từ process cha** khi khởi động.

```bash
echo "$HOME"                    # đọc
export JAVA_HOME=/opt/jdk-25    # đặt, và truyền xuống mọi process con sau này
env | grep JAVA                 # liệt kê
MVNW_VERBOSE=true ./mvnw -v     # đặt CHỈ cho một lệnh này
```

Những biến bạn đã gặp trong repo:

- `PATH`: danh sách thư mục mà shell tìm chương trình khi bạn gõ tên lệnh. Gõ `git` mà shell báo `command not found` (mã 127) nghĩa là không thư mục nào trong `PATH` có `git`.
- `JAVA_HOME`: `mvnw` đọc biến này để tìm `java`; không có thì tìm `java` trong `PATH` ([G1.04](04-maven.md)).
- `MVNW_VERBOSE`: bật log chi tiết của wrapper.
- `RUNNER_TEMP`, `PR_TITLE` trong `pr-title.yml` ([G1.05](05-ci.md)). Đưa dữ liệu không tin cậy vào **biến môi trường** thay vì dán thẳng vào script là cách chống script injection.

Từ M5, cấu hình của TicketHub (địa chỉ database, mật khẩu) sẽ đọc từ biến môi trường, theo 12-Factor App ([G6.03](../gd6-devops/03-moi-truong-12factor.md)).

### 6.4. Mã thoát: ngôn ngữ chung của mọi công cụ

| Mã | Ý nghĩa thường gặp | Ví dụ |
|---|---|---|
| 0 | Thành công | `./mvnw verify` xanh |
| 1 | Thất bại chung | Maven `BUILD FAILURE`; `grep` không tìm thấy; `check-commit-msg.sh` từ chối message |
| 2 | Dùng sai cách (sai tham số) | `check-commit-msg.sh` gọi thiếu tham số; `grep` gặp lỗi đọc file |
| 126 | Tìm thấy nhưng không chạy được | Thiếu quyền `x` |
| 127 | Không tìm thấy lệnh | Gõ sai tên, hoặc lệnh không có trong `PATH` |
| 128 + n | Bị giết bởi signal số n | 130 = `Ctrl+C` (2), 137 = `kill -9` (9), 143 = `kill` (15) |

Kiểm chứng ba mã cuối:

```
$ bash -c 'kill -INT $$';  echo $?     # $$ là PID của chính shell đó
130
$ bash -c 'kill -KILL $$'; echo $?
137
$ bash -c 'kill -TERM $$'; echo $?
143
```

Thấy job CI hoặc container chết với mã **137** là nghi ngay "bị giết cưỡng bức", rất hay do **hết bộ nhớ** (hệ điều hành giết process ngốn RAM).

Mọi thứ trong hệ sinh thái dựa vào mã thoát: `&&` chỉ chạy lệnh sau nếu lệnh trước trả 0 (`./mvnw verify && git push`), `||` chạy lệnh sau nếu lệnh trước khác 0, `if lệnh; then` rẽ nhánh theo mã thoát, Git hủy commit khi hook trả khác 0, GitHub Actions tô đỏ step khi lệnh trả khác 0.

---

## 7. Shell script: đọc `scripts/check-commit-msg.sh` từng dòng

### 7.1. Script này làm gì, ai gọi nó

Script kiểm tra **dòng đầu** của một commit message (hoặc tiêu đề PR) có đúng Conventional Commits không ([G1.03](03-branching-commit.md), [ADR-0001](../../adr/0001-branching-strategy.md)). Hai nơi gọi nó:

```
git commit ──► Git gọi .githooks/commit-msg  <đường dẫn tới .git/COMMIT_EDITMSG>
                    └──► exec scripts/check-commit-msg.sh "$1"

PR mở/sửa ──► .github/workflows/pr-title.yml ghi tiêu đề ra file
                    └──► bash scripts/check-commit-msg.sh "$RUNNER_TEMP/pr-title.txt"
```

Mã thoát 0 thì Git cho commit, CI tô xanh. Khác 0 thì Git hủy commit, CI tô đỏ. Một script, hai chỗ dùng: sửa luật một lần, cả máy lẫn CI cùng đổi.

### 7.2. Phần mở đầu (dòng 1–12)

```bash
#!/usr/bin/env bash
# Kiểm tra dòng đầu của commit message (hoặc tiêu đề PR) theo Conventional Commits.
# ...
set -euo pipefail

if [[ $# -ne 1 || ! -f "$1" ]]; then
  echo "Dùng: $0 <file-chứa-message>" >&2
  exit 2
fi
```

- **`#!/usr/bin/env bash`** (gọi là *shebang*): khi file được chạy trực tiếp (`./script.sh`), hệ điều hành đọc dòng này để biết dùng chương trình nào thông dịch. `/usr/bin/env bash` nghĩa là "tìm `bash` trong `PATH`", chạy được cả trên máy cài bash ở chỗ lạ. (`mvnw` dùng `#!/bin/sh` vì nó chỉ dùng cú pháp POSIX, chạy được cả khi máy không có bash.)
- **`set -euo pipefail`**, ba "dây an toàn":
  - `-e`: lệnh nào trả mã khác 0 thì **dừng script ngay** (trừ khi lệnh đó nằm trong `if`, hoặc bên trái `&&`/`||`).
  - `-u`: dùng biến chưa đặt là **lỗi** thay vì lặng lẽ thành chuỗi rỗng. Không có `-u`, gõ nhầm `$DIRR` trong `rm -rf "$DIRR/"` sẽ thành `rm -rf "/"`.
  - `-o pipefail`: pipeline hỏng nếu **bất kỳ** lệnh nào trong đó hỏng (mục 4.4).
- **`[[ ... ]]`** là lệnh kiểm tra điều kiện của bash. `$#` là **số tham số**. `-ne` là "không bằng" (so sánh số). `-f "$1"` là "`$1` là một file tồn tại". `||` là "hoặc", `!` là "không".
- **`"$1"` luôn trong nháy kép.** Không có nháy, đường dẫn có dấu cách bị tách thành nhiều tham số.
- `$0` là tên script. `>&2` đưa thông báo ra **stderr**. **`exit 2`**: theo quy ước, 2 là "dùng sai cách", khác với 1 là "message sai". Gọi sai thì nhận mã 2:

```
$ bash scripts/check-commit-msg.sh; echo "exit=$?"
Dùng: scripts/check-commit-msg.sh <file-chứa-message>
exit=2
```

### 7.3. Lấy dòng đầu: một pipeline bốn bàn (dòng 14–15)

```bash
# Dòng đầu tiên không rỗng và không phải comment của git
header=$(grep -v '^#' "$1" | sed '/^[[:space:]]*$/d' | head -n 1 | tr -d '\r')
```

`$( ... )` là **command substitution**: chạy lệnh bên trong, lấy stdout gán vào biến. Hãy theo dõi một file message thật khi đi qua từng bàn. Giả sử file có nội dung (`␍` là ký tự CR của Windows, `␤` là xuống dòng):

```
␤
# comment do git chèn vào␤
feat(seat): add seat hold with TTL␍␤
␤
Giữ ghế 10 phút.␤
# Please enter the commit message...␤
```

| Sau bàn | Lệnh | Còn lại |
|---|---|---|
| 1 | `grep -v '^#'` bỏ dòng bắt đầu bằng `#` | `␤` · `feat(seat): add seat hold with TTL␍␤` · `␤` · `Giữ ghế 10 phút.␤` |
| 2 | `sed '/^[[:space:]]*$/d'` xóa dòng rỗng hoặc chỉ có khoảng trắng | `feat(seat): add seat hold with TTL␍␤` · `Giữ ghế 10 phút.␤` |
| 3 | `head -n 1` lấy dòng đầu | `feat(seat): add seat hold with TTL␍␤` |
| 4 | `tr -d '\r'` xóa ký tự CR | `feat(seat): add seat hold with TTL␤` |

`$( )` tự bỏ ký tự xuống dòng ở cuối, nên `header` = `feat(seat): add seat hold with TTL`.

Bàn 4 tồn tại vì message soạn bằng trình soạn thảo trên Windows có thể kết thúc dòng bằng CR LF. Không xóa CR thì ký tự cuối của `header` là CR, và luật "không kết thúc bằng khoảng trắng" ở mục 7.4 sẽ từ chối một message nhìn hoàn toàn đúng. (Trên một số bản Git Bash, `grep` và `sed` tự bỏ CR nên bạn có thể không thấy khác biệt khi thử; trên Linux, CR còn nguyên cho tới bàn 4.)

### 7.4. Các luật (dòng 17–50)

```bash
if [[ "$header" =~ ^(Merge\ |Revert\ \"|fixup!\ |squash!\ |amend!\ ) ]]; then
  exit 0
fi
```

`=~` so khớp **regex** (cú pháp mở rộng, như `grep -E`). Message bắt đầu bằng `Merge `, `Revert "`, `fixup! `... là message do Git tự sinh, cho qua luôn. `\ ` là dấu cách được escape, vì trong `[[ ]]` dấu cách trần sẽ tách regex.

```bash
types='feat|fix|docs|style|refactor|perf|test|build|ci|chore|revert'
pattern="^(${types})(\([a-z0-9][a-z0-9-]*\))?!?: [^A-Z[:space:]].*[^.[:space:]]$"
max_length=72
```

Giải mã `pattern` từng mảnh, với ví dụ `feat(seat)!: rename hold command`:

| Mảnh | Nghĩa | Khớp với |
|---|---|---|
| `^(feat\|fix\|...)` | Bắt đầu bằng một type hợp lệ | `feat` |
| `(\([a-z0-9][a-z0-9-]*\))?` | Tùy chọn: scope trong ngoặc, chữ thường/số/gạch nối, không bắt đầu bằng gạch | `(seat)` |
| `!?` | Tùy chọn: dấu `!` báo thay đổi phá vỡ tương thích | `!` |
| `: ` | Dấu hai chấm **và một dấu cách** | `: ` |
| `[^A-Z[:space:]]` | Ký tự đầu của mô tả: không phải chữ hoa A–Z, không phải khoảng trắng | `r` |
| `.*` | Bất kỳ | `ename hold comman` |
| `[^.[:space:]]$` | Ký tự cuối: không phải dấu chấm, không phải khoảng trắng | `d` |

Hệ quả ít ai để ý: mảnh đầu và mảnh cuối của mô tả là **hai ký tự khác nhau**, nên mô tả phải dài **ít nhất 2 ký tự**. `feat(seat): a` bị từ chối.

```bash
fail() {
  cat >&2 <<EOF
✗ Commit message không đúng Conventional Commits: $1

  Nhận được: "$header"
  ...
    type : ${types//|/, }
  ...
EOF
  exit 1
}
```

- Một **hàm**. Bên trong hàm, `$1` là **tham số của hàm** (lý do lỗi), không phải tham số của script.
- `cat >&2 <<EOF ... EOF` là **heredoc** in ra stderr. Biến bên trong vẫn được thay (`$header`).
- `${types//|/, }` là **thay chuỗi** của bash: thay **mọi** `|` bằng `, `. Kết quả: `feat, fix, docs, style, ...`. (Một dấu `/` là thay lần đầu, hai dấu `//` là thay tất cả.)

```bash
[[ -n "$header" ]] || fail "message rỗng"
[[ ${#header} -le $max_length ]] || fail "dòng đầu dài ${#header} ký tự (tối đa ${max_length})"
[[ "$header" =~ $pattern ]] || fail "sai định dạng"

exit 0
```

- Mẫu `điều-kiện || hành-động`: điều kiện đúng (mã 0) thì `||` không chạy vế phải. Gọn hơn `if ... then ... fi`.
- `-n` là "chuỗi không rỗng". `${#header}` là **độ dài** chuỗi. `-le` là "nhỏ hơn hoặc bằng".
- **`$pattern` KHÔNG có nháy** bên phải `=~`. Có nháy, bash hiểu là **so khớp chuỗi y hệt**, không phải regex:

```
$ p='^a+$'; [[ "aaa" =~ $p ]] && echo "khớp regex"
khớp regex
$ [[ "aaa" =~ "$p" ]] || echo "không khớp: đang so chuỗi '^a+\$' y hệt"
không khớp: đang so chuỗi '^a+$' y hệt
```

Đây là ngoại lệ hiếm hoi của quy tắc "luôn đặt biến trong nháy kép".

### 7.5. Script phản ứng thế nào: bảng kiểm chứng

Mỗi dòng dưới đây đã được chạy thật (`printf '%s\n' "<message>" > msg.txt; bash scripts/check-commit-msg.sh msg.txt`):

| Message | Mã thoát | Lý do |
|---|---|---|
| `feat(seat): add seat hold with TTL` | 0 | Đúng mọi luật |
| `feat: add` | 0 | Scope là tùy chọn |
| `feat(seat)!: rename hold command` | 0 | `!` hợp lệ |
| `Merge branch 'main' into feat/x` | 0 | Message do Git sinh, bỏ qua |
| `fixup! feat(seat): add hold` | 0 | Như trên |
| `Feat(seat): add seat hold` | 1 | Type viết hoa |
| `feat(seat): Add seat hold` | 1 | Mô tả viết hoa chữ đầu |
| `feat(seat): add seat hold.` | 1 | Dấu chấm cuối |
| `feat(Seat): add hold` | 1 | Scope viết hoa |
| `feat(seat):add hold` | 1 | Thiếu dấu cách sau `:` |
| `feat(seat): a` | 1 | Mô tả chỉ 1 ký tự (mục 7.4) |
| `update code` | 1 | Không có type |
| Dòng đầu dài 79 ký tự | 1 | `dòng đầu dài 79 ký tự (tối đa 72)` |
| (không truyền file) | 2 | Dùng sai cách |

Muốn xem script chạy từng bước, dùng `bash -x` (in mỗi lệnh trước khi chạy, với biến đã được thay):

```
$ bash -x scripts/check-commit-msg.sh ok.txt
+ set -euo pipefail
+ [[ 1 -ne 1 ]]
+ [[ ! -f ok.txt ]]
++ grep -v '^#' ok.txt
++ sed '/^[[:space:]]*$/d'
++ head -n 1
++ tr -d '\r'
+ header='feat(seat): add seat hold with TTL'
+ [[ feat(seat): add seat hold with TTL =~ ^(Merge |Revert "|fixup! |squash! |amend! ) ]]
+ types='feat|fix|docs|style|refactor|perf|test|build|ci|chore|revert'
+ pattern='^(feat|fix|docs|style|refactor|perf|test|build|ci|chore|revert)(\([a-z0-9][a-z0-9-]*\))?!?: [^A-Z[:space:]].*[^.[:space:]]$'
+ max_length=72
+ [[ -n feat(seat): add seat hold with TTL ]]
+ [[ 34 -le 72 ]]
+ [[ feat(seat): add seat hold with TTL =~ ^(feat|...)...$ ]]
+ exit 0
```

(Dòng cuối được rút gọn.) Dấu `++` đánh dấu lệnh chạy bên trong `$( )`.

> ✅ **Tự kiểm tra 7 (câu khó):** file message **chỉ có các dòng comment** (bắt đầu bằng `#`). Script in ra gì, thoát mã mấy? Gợi ý: xem lại mã thoát của `grep` (mục 5.2) và `set -e` + `pipefail`.
> <details><summary>Đáp án</summary>Script thoát mã <b>1 mà không in gì cả</b> (đã chạy thử). <code>grep -v '^#'</code> không còn dòng nào để in, nên trả mã 1. Có <code>pipefail</code>, cả pipeline trả mã 1. Phép gán <code>header=$(...)</code> mang mã thoát của lệnh bên trong, và <code>set -e</code> dừng script ngay tại đó, trước khi tới dòng <code>fail "message rỗng"</code>. So sánh: file chỉ có dòng trống thì <code>grep</code> vẫn in ra các dòng trống (mã 0), <code>sed</code> xóa chúng, <code>header</code> rỗng, và script in đúng thông báo "message rỗng". Kết quả cuối (từ chối) vẫn đúng, chỉ thiếu lời giải thích. Cách sửa nếu muốn: <code>header=$({ grep -v '^#' "$1" || true; } | sed ...)</code>. Đây là bài học chung: với <code>set -e</code> và <code>pipefail</code>, mọi lệnh "không tìm thấy là bình thường" (<code>grep</code>, <code>diff</code>...) cần được xử lý mã thoát một cách có chủ đích.</details>

### 7.6. Hai hook gọi nó

**`.githooks/commit-msg`** (4 dòng):

```bash
#!/usr/bin/env bash
# Bật hook (một lần cho mỗi bản clone):  git config core.hooksPath .githooks
exec "$(git rev-parse --show-toplevel)/scripts/check-commit-msg.sh" "$1"
```

- Git gọi hook `commit-msg` với **một tham số**: đường dẫn tới file chứa message đang soạn (`.git/COMMIT_EDITMSG`).
- `git rev-parse --show-toplevel` in đường dẫn tuyệt đối tới gốc repo, nên hook chạy đúng dù bạn commit từ thư mục con.
- `exec` **thay** process của hook bằng process của script. Mã thoát của script trở thành mã thoát của hook, không cần thêm dòng nào.
- Mặc định Git tìm hook trong `.git/hooks/`, thư mục **không** được commit. `git config core.hooksPath .githooks` bảo Git dùng thư mục `.githooks/` có trong repo. Phải chạy một lần cho mỗi bản clone (README ghi rõ).

**`.githooks/pre-push`** kiểm tra tên nhánh. Ba kỹ thuật mới đáng học:

```bash
while read -r _local_ref local_sha remote_ref _remote_sha; do
  [[ "$local_sha" == "$zero" ]] && continue          # đang xóa nhánh trên remote
  [[ "$remote_ref" == refs/heads/* ]] || continue    # bỏ qua tag
  branch=${remote_ref#refs/heads/}
  ...
done
```

- Git đưa thông tin qua **stdin**, mỗi ref được push một dòng gồm 4 cột. `while read -r a b c d` đọc từng dòng và tách thành 4 biến. Biến bắt đầu bằng `_` là quy ước "nhận nhưng không dùng".
- `==` trong `[[ ]]` với vế phải **không có nháy** là so khớp **mẫu glob** (kiểu tên file: `*` là chuỗi bất kỳ), khác `=~` là regex.
- `${remote_ref#refs/heads/}` **cắt tiền tố** ngắn nhất khớp mẫu: `refs/heads/feat/SEAT-03-hold-seat-ttl` thành `feat/SEAT-03-hold-seat-ttl`. (`##` cắt tiền tố dài nhất, `%` và `%%` cắt hậu tố.)

Kiểm chứng bằng cách tự đưa dữ liệu vào stdin, giả làm Git:

```
$ printf 'refs/heads/x %s refs/heads/my-branch %s\n' 1111...1111 0000...0000 | bash .githooks/pre-push
✗ Tên nhánh "my-branch" sai quy ước.
  Định dạng: <type>/<STORY-ID>-<mô-tả-ngắn>
  ...
$ echo $?
1
```

Cùng cách đó, push lên `refs/heads/feat/SEAT-03-hold-seat-ttl` trả 0; push `main`, push tag, xóa nhánh đều trả 0 (được bỏ qua có chủ đích).

### 7.7. Bộ quy tắc viết script an toàn

1. Dòng đầu: `#!/usr/bin/env bash`, dòng tiếp: `set -euo pipefail`.
2. **Mọi biến trong nháy kép**: `"$file"`, `"$@"`. Ngoại lệ có chủ đích: regex bên phải `=~`, mẫu glob bên phải `==`.
3. Kiểm tra tham số đầu vào; dùng sai thì in hướng dẫn ra stderr và `exit 2`.
4. Thông báo lỗi ra **stderr**, kết quả ra **stdout**.
5. Mã thoát có nghĩa: 0 thành công, 1 thất bại, 2 dùng sai.
6. Lệnh mà "không tìm thấy" là bình thường (`grep`) thì xử lý mã thoát rõ ràng: `|| true`, hoặc đặt trong `if`.
7. Tên file có thể chứa dấu cách: `find -print0 | xargs -0`, hoặc `while IFS= read -r -d '' f`.
8. Không chắc thì chạy `bash -x` để xem từng bước, và kiểm tra bằng ShellCheck (công cụ phân tích tĩnh cho shell script, có bản web tại shellcheck.net).

---

## 8. SSH: làm việc với máy ở xa

Từ M5, bạn sẽ đăng nhập vào server không có màn hình. **SSH** (Secure Shell) mở một phiên dòng lệnh mã hóa tới máy ở xa.

```bash
ssh-keygen -t ed25519 -C "may-laptop"    # tạo cặp khóa: ~/.ssh/id_ed25519 (bí mật) và id_ed25519.pub (công khai)
ssh user@server.example                  # đăng nhập
scp build.log user@server.example:/tmp/  # chép file sang máy kia
ssh -T git@github.com                    # thử kết nối SSH tới GitHub
```

- **Khóa công khai** (`.pub`) đưa cho server hoặc GitHub. **Khóa bí mật** không bao giờ rời khỏi máy bạn, không gửi qua chat, không commit.
- File khóa bí mật phải có quyền `600`. Quyền rộng hơn thì `ssh` từ chối dùng khóa, kèm cảnh báo khóa không được bảo vệ (mục 3.2).
- Hôm nay bạn đã dùng SSH gián tiếp nếu clone repo bằng địa chỉ dạng `git@github.com:...`.

---

## 9. Luyện tập

Chạy ở thư mục gốc repo TicketHub (Git Bash, WSL hoặc Linux). Chỗ nào cần tạo file thì tạo trong một thư mục nháp ngoài repo. Kết quả mong đợi là ở thời điểm viết bài; repo đổi thì số đổi, hãy kiểm tra lại bằng cách khác (ví dụ đếm tay một file).

### Bài 1: khởi động

1. Đếm số file `.java` trong `src/`, và số file code chính không tính `package-info.java`.
2. In tên các file test **có** dùng `@ParameterizedTest`.
3. Tìm mọi chỗ **ném** `InvalidInputException` trong code chính, kèm số dòng.

<details>
<summary>Đáp án</summary>

1. `find src -name '*.java' | wc -l` → `20`; `find src/main -name '*.java' ! -name 'package-info.java' | wc -l` → `9`.
2. `grep -rl '@ParameterizedTest' src/test`. Ba file: `MoneyTest.java`, `SeatCodeTest.java`, `SeatTransitionTest.java` (đếm số annotation trong từng file ở Bài 4).
3. `grep -rn 'throw new InvalidInputException' src/main`. Nếu muốn bắt cả trường hợp xuống dòng giữa `throw` và `new`, tìm rộng hơn: `grep -rn 'new InvalidInputException' src/main`.

</details>

### Bài 2: ba luồng

Dự đoán, rồi chạy để kiểm tra, mỗi lệnh in ra bao nhiêu dòng:

```bash
ls pom.xml /nonexist 2>/dev/null | wc -l
ls pom.xml /nonexist 2>&1 | wc -l
ls pom.xml /nonexist 2>&1 >/dev/null | wc -l
```

<details>
<summary>Đáp án</summary>

`1`, `2`, `1`. Lệnh `ls` in `pom.xml` ra stdout và lỗi về `/nonexist` ra stderr. (1) stderr bị vứt, còn dòng stdout. (2) stderr gộp vào stdout, cả hai qua ống. (3) stderr trỏ vào ống (nơi stdout đang trỏ lúc đó), rồi stdout bị đổi sang `/dev/null`: chỉ dòng lỗi qua ống.

</details>

### Bài 3: phiên bản trong POM

In ra **chỉ các plugin** (property có chữ `plugin`) và phiên bản của chúng, dạng `tên = phiên bản`, sắp theo tên.

<details>
<summary>Đáp án</summary>

```bash
grep -oE '<[a-z.-]+\.version>[^<]+' pom.xml | sed -E 's/<([^>]+)>/\1 = /' | grep plugin | sort
```

Kết quả: 8 dòng, từ `exec-maven-plugin.version = 3.8.0` tới `spotless-maven-plugin.version = 3.12.0`.

</details>

### Bài 4: viết script `count-tests.sh`

Viết (trong thư mục nháp) một script nhận một thư mục (mặc định `src/test/java`), in số annotation `@Test` cộng `@ParameterizedTest` của từng file test có ít nhất một annotation như vậy, rồi in tổng. Yêu cầu: `set -euo pipefail`; thư mục không tồn tại thì báo lỗi ra stderr và thoát mã 2; tên file có dấu cách vẫn chạy đúng.

**Kết quả mong đợi** (chạy từ gốc repo, đường dẫn tính từ thư mục được đưa vào; thứ tự dòng có thể khác tùy cài đặt ngôn ngữ của máy):

```
   4  io/tickethub/TicketHubAppTest.java
  13  io/tickethub/domain/MoneyTest.java
   7  io/tickethub/domain/SeatCodeTest.java
  12  io/tickethub/domain/SeatTest.java
   3  io/tickethub/domain/SeatTransitionTest.java
  39  TỔNG
```

`count-tests.sh khong-co` phải in `Không thấy thư mục: khong-co` và thoát mã 2.

<details>
<summary>💡 Gợi ý</summary>

- Giá trị mặc định cho tham số: `dir=${1:-src/test/java}`.
- `grep -c` trả mã **1** khi file không có dòng nào khớp. Với `set -e`, script sẽ chết âm thầm. Xử lý bằng `|| true`.
- Đọc danh sách file an toàn: `while IFS= read -r -d '' file; do ...; done < <(find "$dir" -name '*Test.java' -print0)`.
- Cộng số: `total=$((total + n))`. So sánh số: `(( n > 0 ))`.

</details>

<details>
<summary>🔑 Lời giải (đã chạy trên repo)</summary>

```bash
#!/usr/bin/env bash
# Đếm số method test (@Test và @ParameterizedTest) trong từng file test.
# Dùng: count-tests.sh [thư-mục-test]   (mặc định: src/test/java)
set -euo pipefail

dir=${1:-src/test/java}

if [[ ! -d "$dir" ]]; then
  echo "Không thấy thư mục: $dir" >&2
  exit 2
fi

total=0
while IFS= read -r -d '' file; do
  n=$(grep -cE '@(Test|ParameterizedTest)\b' "$file" || true)
  if (( n > 0 )); then
    printf '%4d  %s\n' "$n" "${file#"$dir"/}"
    total=$((total + n))
  fi
done < <(find "$dir" -name '*Test.java' -print0 | sort -z)

printf '%4d  TỔNG\n' "$total"
```

Giải thích các chỗ đáng chú ý:

- `|| true` sau `grep -c`: file không có test (ví dụ chạy với `src/main/java`) vẫn được đếm là 0 thay vì làm script dừng. Chạy `count-tests.sh src/main/java` cho ra đúng một dòng `0  TỔNG`.
- `< <(...)` là **process substitution**: cho vòng `while` đọc output của `find` như đọc một file. Không dùng `find ... | while ...` vì khi đó vòng lặp chạy trong một shell con, và biến `total` cộng dồn bên trong sẽ **mất** khi vòng lặp kết thúc.
- `sort -z` sắp các tên ngăn cách bằng byte 0, để thứ tự ổn định giữa các lần chạy.
- `${file#"$dir"/}` cắt tiền tố thư mục cho gọn. Đặt `$dir` trong nháy bên trong để ký tự đặc biệt trong tên thư mục không bị hiểu như mẫu glob.

</details>

### Bài 5: dự đoán `check-commit-msg.sh`

Không chạy, đoán mã thoát (0, 1 hay 2) cho từng trường hợp, rồi chạy để kiểm tra:

1. `docs: add ADR-0002 testing strategy`
2. `test(seat-map): cover best seats`
3. `fix(booking):  reject confirm on expired hold` (hai dấu cách sau `:`)
4. `chore(deps): bump picocli to 4.7.8 `(có dấu cách ở cuối)
5. `revert: feat(seat): add seat hold with TTL`
6. Một file chỉ có hai dòng: `# Please enter the commit message` và `# Lines starting with '#' will be ignored`

<details>
<summary>Đáp án</summary>

1. **0**.
2. **0**: scope cho phép gạch nối (`[a-z0-9-]*`).
3. **1**: sau `: ` ký tự đầu của mô tả là dấu cách, vi phạm `[^A-Z[:space:]]`.
4. **1**: ký tự cuối là dấu cách, vi phạm `[^.[:space:]]$`. Lưu ý: `printf '%s\n'` giữ nguyên dấu cách cuối; trình soạn thảo của Git có thể tự cắt khoảng trắng cuối dòng trước khi gọi hook hoặc không, tùy cấu hình.
5. **0**: type `revert` hợp lệ, phần sau `: ` bắt đầu bằng chữ thường và không kết thúc bằng dấu chấm.
6. **1**, và **không in gì** (Tự kiểm tra 7).

</details>

### Bài 6: quyền (làm trên WSL hoặc Linux)

Trong thư mục nháp:

```bash
printf '#!/usr/bin/env bash\necho "xin chào"\n' > hello.sh
ls -l hello.sh
./hello.sh;  echo "exit=$?"
chmod +x hello.sh
ls -l hello.sh
./hello.sh;  echo "exit=$?"
bash hello.sh
```

**Kết quả mong đợi:** lần đầu `ls -l` hiện `-rw-r--r--` (hoặc tương tự, tùy `umask`), `./hello.sh` báo `Permission denied` và `exit=126`. Sau `chmod +x`: `-rwxr-xr-x`, in `xin chào`, `exit=0`. `bash hello.sh` chạy được cả khi chưa có quyền `x`, vì khi đó chương trình được chạy là `bash`, nó chỉ cần **đọc** file.

Trên Git Bash, kết quả khác: hệ thống file Windows không có bit `x`, Git Bash suy ra quyền từ dòng `#!`, và `chmod` gần như không có tác dụng. Đó là lý do mục 3.3 khuyên dùng `git update-index --chmod=+x`.

### Bài 7: process và signal (WSL hoặc Linux)

```bash
sleep 300 &
echo "PID: $!"          # $! là PID của việc vừa đưa ra nền
kill $!
wait $!; echo "exit=$?"
```

Đoán mã thoát. Làm lại với `kill -9`. Rồi với `kill -INT`.

<details>
<summary>Đáp án</summary>

`143` (128 + 15, SIGTERM), `137` (128 + 9, SIGKILL), `130` (128 + 2, SIGINT). Bảng ở mục 6.4.

</details>

---

## 10. Áp dụng vào TicketHub

### 10.1. Hook của INF-02

Story INF-02 yêu cầu chặn commit sai Conventional Commits. [ADR-0001](../../adr/0001-branching-strategy.md) chọn **shell script dùng chung** thay vì commitlint + husky, với lý do: hai công cụ kia cần Node.js, trong khi project là Java/Maven. Giờ bạn đọc hiểu được trọn vẹn phương án đó:

| Thành phần | Kỹ thuật shell đã học |
|---|---|
| `scripts/check-commit-msg.sh` | `set -euo pipefail`, pipeline lọc văn bản, regex `=~`, hàm, heredoc, mã thoát 0/1/2 |
| `.githooks/commit-msg` | `exec`, `$(git rev-parse --show-toplevel)`, `core.hooksPath` |
| `.githooks/pre-push` | `while read` từ stdin, glob `==`, cắt tiền tố `${var#...}` |
| `pr-title.yml` | Dữ liệu không tin cậy qua biến môi trường, `$RUNNER_TEMP`, `bash script` thay vì `./script` |

**Đánh đổi của phương án shell:** không cần cài gì thêm, chạy được trên Linux, macOS, Git Bash; nhưng Windows thuần (cmd, PowerShell) không chạy được, và regex của bash phụ thuộc cài đặt ngôn ngữ của máy (ví dụ khoảng `A-Z`). Người dùng Windows dùng Git Bash, nơi Git chạy hook bằng bash có sẵn.

### 10.2. Khi muốn thêm script vào repo

Giả sử bạn muốn đưa `count-tests.sh` (Bài 4) vào `scripts/` để dùng khi viết báo cáo sprint:

1. **Có thật cần không?** Nếu chỉ chạy một lần, giữ ngoài repo. Đưa vào repo nghĩa là phải bảo trì.
2. **Đặt quyền trong Git:** `git update-index --chmod=+x scripts/count-tests.sh`, kiểm tra thấy `100755`.
3. **Line ending:** `.gitattributes` của repo đã ép `eol=lf`; đừng tắt nó.
4. **Theo bộ quy tắc 7.7**, và chạy ShellCheck nếu có.
5. **Commit:** type `chore` hoặc `build`, ví dụ `chore: add script to count test methods`. Ghi trong PR: script giải quyết việc gì, đã thử trên hệ điều hành nào.

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| `rm -rf $DIR/` với `DIR` rỗng hoặc gõ nhầm tên | Thành `rm -rf /` | `set -u`; `"${DIR:?}"` để báo lỗi khi biến rỗng; kiểm tra trước khi xóa |
| Biến không có nháy: `cat $FILE` | Tên có dấu cách bị tách, ký tự `*` bị mở rộng | `cat "$FILE"` |
| Script không có `set -e` | Lỗi giữa chừng vẫn chạy tiếp, kết quả sai mà mã thoát 0 | `set -euo pipefail` |
| Có `set -e` nhưng quên `grep` trả 1 khi không khớp | Script chết âm thầm (Tự kiểm tra 7, Bài 4) | `|| true` hoặc đặt trong `if` có chủ đích |
| `uniq -c` không `sort` trước | Chỉ gộp dòng liền kề, đếm sai | `sort | uniq -c` |
| `cmd 2>&1 > file` mà nghĩ cả hai vào file | Chuyển hướng xử lý từ trái sang phải | `cmd > file 2>&1` |
| Đặt `$pattern` trong nháy bên phải `=~` | Thành so chuỗi y hệt, không phải regex | `[[ "$s" =~ $pattern ]]` |
| `kill -9` ngay lập tức | Không cho app dọn dẹp, có thể hỏng dữ liệu | `kill` (SIGTERM) trước, chờ, rồi mới `-9` |
| Tạo script trên Windows rồi tin `ls -l` của Git Bash | Git có thể vẫn lưu `100644`, CI báo `Permission denied` | `git update-index --chmod=+x`, kiểm tra bằng `git ls-files -s` |
| Script lưu với CRLF | Bash trên Linux báo lỗi khó hiểu (`$'\r': command not found`) | `.gitattributes` `eol=lf`; `tr -d '\r'` khi đọc file người dùng |
| `find ... | xargs rm` với tên file có dấu cách | Tên bị tách, xóa nhầm file | `find ... -print0 | xargs -0 rm`, hoặc `find ... -delete` |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> stdout và stderr khác nhau thế nào? <code>cmd > f 2>&1</code> và <code>cmd 2>&1 > f</code> khác nhau ra sao?</summary>

Hai luồng ra riêng biệt (file descriptor 1 và 2): stdout cho kết quả, stderr cho lỗi và chẩn đoán, để có thể tách kết quả khỏi lỗi. Chuyển hướng xử lý từ trái sang phải, `2>&1` sao chép đích hiện tại của stdout cho stderr. Cách đầu: stdout vào `f`, rồi stderr theo vào `f`. Cách sau: stderr trỏ tới đích cũ của stdout (màn hình hoặc pipe), rồi stdout mới đổi sang `f`, nên lỗi vẫn ra màn hình.

</details>

<details>
<summary><b>Q2.</b> <code>set -euo pipefail</code> làm gì? Có cạm bẫy nào không?</summary>

`-e` dừng script khi một lệnh trả khác 0; `-u` coi biến chưa đặt là lỗi; `pipefail` làm pipeline thất bại khi bất kỳ lệnh nào trong đó thất bại. Cạm bẫy: lệnh mà mã khác 0 là bình thường (`grep` không tìm thấy, `diff` thấy khác biệt) sẽ làm script dừng âm thầm, cần `|| true` hoặc `if`; `-e` không có tác dụng với lệnh nằm trong điều kiện `if`, vế trái của `&&`/`||`, hoặc trong một số ngữ cảnh hàm, nên không thay được việc kiểm tra lỗi có chủ đích.

</details>

<details>
<summary><b>Q3.</b> Một process bị dừng với mã 137. Bạn nghĩ tới gì?</summary>

137 = 128 + 9: process bị SIGKILL. Thường do bị hệ điều hành giết vì hết bộ nhớ (OOM killer), do container vượt giới hạn RAM, hoặc do ai đó/hệ thống điều phối chạy `kill -9` sau khi SIGTERM không có tác dụng trong thời gian chờ. Kiểm tra log của kernel hoặc sự kiện của container, giới hạn bộ nhớ, và xem app có xử lý SIGTERM để tắt êm không.

</details>

<details>
<summary><b>Q4.</b> Tìm 5 lỗi xuất hiện nhiều nhất trong một file log lớn, chỉ bằng dòng lệnh.</summary>

Lọc dòng lỗi, bỏ phần thay đổi theo từng dòng (thời gian, ID), đếm, sắp xếp: `grep 'ERROR' app.log | cut -d' ' -f4- | sort | uniq -c | sort -rn | head -5`. Cột cần `cut` phụ thuộc định dạng log; với log có cấu trúc (JSON) thì dùng `jq` thay vì cắt theo cột. Lưu ý `sort` trước `uniq -c`.

</details>

<details>
<summary><b>Q5.</b> Quyền 755 và 644 nghĩa là gì? Vì sao script trong repo phải là 755?</summary>

755 là `rwxr-xr-x`: chủ đọc/ghi/chạy, nhóm và người khác đọc/chạy. 644 là `rw-r--r--`: chủ đọc/ghi, còn lại chỉ đọc. Script gọi trực tiếp bằng `./script` cần quyền chạy. Git chỉ lưu hai mode 100644 và 100755 cho file thường, nên phải commit đúng mode 100755 thì máy khác (và CI) clone về mới chạy được; trên Windows dùng `git update-index --chmod=+x`.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt

- Triết lý Unix: chương trình nhỏ, làm một việc, nói chuyện bằng văn bản, nối bằng pipe.
- Quyền `rwx` cho chủ/nhóm/người khác, dạng số 755/644/600. Git chỉ lưu 100644 hoặc 100755; trên Windows đặt bằng `git update-index --chmod=+x`.
- Ba luồng 0/1/2; chuyển hướng xử lý trái sang phải; pipe chỉ chuyển stdout; `pipefail` để lệnh giữa hỏng không bị che.
- `find` tìm file, `grep` tìm dòng (mã 1 khi không tìm thấy), `xargs` biến dòng thành tham số (`-print0`/`-0`), `sort | uniq -c` đếm, `awk` xử lý theo cột, `sed` thay thế/xóa dòng.
- Process có PID, nhận signal: SIGINT (Ctrl+C), SIGTERM (`kill`, dừng êm), SIGKILL (`kill -9`, không xử lý được). Mã thoát 0/1/2/126/127/128+n.
- `check-commit-msg.sh`: lấy dòng đầu bằng pipeline 4 bước, so regex bằng `=~` (biến regex không nháy), báo lỗi ra stderr qua heredoc, thoát 0/1/2. Hook dùng `exec` và `core.hooksPath`.

### 13.2. Flashcard

| Hỏi | Đáp |
|---|---|
| `rwxr-x---` dạng số là gì? | 750 |
| Quyền `x` trên thư mục nghĩa là gì? | Được đi vào (`cd`) và truy cập file bên trong |
| `grep` trả mã mấy khi không tìm thấy? | 1 (lỗi thật là 2) |
| Vì sao `sort` trước `uniq -c`? | `uniq` chỉ gộp dòng liền kề |
| `$NF` trong awk là gì? | Trường cuối cùng của dòng |
| `sed -n 's/a/b/p'` in gì? | Chỉ các dòng đã thay thế thành công |
| Mã 130, 137, 143? | Ctrl+C (SIGINT), `kill -9` (SIGKILL), `kill` (SIGTERM) |
| `${x#refs/heads/}` làm gì? | Cắt tiền tố `refs/heads/` khỏi `x` |
| `${types//|/, }` làm gì? | Thay mọi `|` bằng `, ` |
| Vì sao `[[ $s =~ $p ]]` không đặt `$p` trong nháy? | Có nháy thì thành so chuỗi y hệt |
| `exec` trong hook để làm gì? | Thay process hook bằng script, mã thoát truyền thẳng |

### 13.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Khi mình gõ `git commit` với message `Update code`, máy làm những gì để từ chối nó, và vì sao nó biết là sai?"** Nếu bạn kể được hook được gọi với đường dẫn tới file message, pipeline lấy dòng đầu, regex, và mã thoát 1 khiến Git hủy commit, là bạn đã hiểu bài.

### 13.4. Luyện thêm

- *OverTheWire: Bandit* (overthewire.org/wargames/bandit): trò chơi luyện dòng lệnh Linux qua SSH, từ rất dễ đến khó.
- explainshell.com: dán một lệnh dài vào để xem giải thích từng phần.
- shellcheck.net: dán script để tìm lỗi phổ biến; thử với `count-tests.sh` của bạn.

## Đọc thêm

- William Shotts, *The Linux Command Line* (miễn phí tại linuxcommand.org): phần 1 (file, quyền, chuyển hướng) và phần 4 (viết shell script).
- MIT, *The Missing Semester of Your CS Education* (missing.csail.mit.edu): các bài "Shell Tools and Scripting" và "Data Wrangling" (grep, sed, awk, sort, uniq).
- *GNU Bash Reference Manual* (gnu.org/software/bash/manual): mục "Shell Parameter Expansion" (`${x#...}`, `${x//a/b}`), "Redirections", "The Set Builtin" (`set -e`, `pipefail`).
- `man grep`, `man find`, `man awk`, `man sed`, `man 7 signal` trên Linux: tài liệu chính thống ngay trong máy.
- Pro Git (git-scm.com/book), chương 8.3 "Git Hooks".
