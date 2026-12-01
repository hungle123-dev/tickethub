# G1.06 — Linux và dòng lệnh

> Mức: ⚪ · Đọc trong: 50 phút · Học trước: trước M5 (Docker, server) · Roadmap: GĐ1 "Linux/CLI: file, quyền, process, pipe, grep/awk/sed, shell script"

## Vì sao cần?

Gần như mọi máy chủ chạy **Linux**. CI runner là Ubuntu, container Docker là Linux, khi production có sự cố bạn sẽ SSH vào một máy không có giao diện đồ họa. Dòng lệnh cũng là cách **tự động hóa** nhanh nhất: script hook `pre-push` của TicketHub là một script Bash.

> Trên Windows: dùng **Git Bash** (cài kèm Git) hoặc **WSL** (Linux thật chạy trong Windows).

## 1. Hệ thống file

```
/                 gốc
├── home/an/      thư mục người dùng (~)
├── etc/          cấu hình hệ thống
├── var/log/      log
├── tmp/          file tạm
└── usr/bin/      chương trình
```

| Lệnh | Làm gì |
|---|---|
| `pwd` | Đang ở đâu |
| `ls -la` | Liệt kê, kể cả file ẩn, kèm quyền |
| `cd dir`, `cd ..`, `cd ~` | Di chuyển |
| `mkdir -p a/b/c` | Tạo thư mục lồng nhau |
| `cp -r`, `mv`, `rm -r` | Chép, di chuyển/đổi tên, xóa (⚠️ không có thùng rác) |
| `cat`, `less`, `head -n 20`, `tail -f` | Xem file; `tail -f` theo dõi log đang ghi |
| `find . -name "*.java"` | Tìm file |

## 2. Quyền

```
-rwxr-xr-x  1 an dev  2.1K  mvnw
│└┬┘└┬┘└┬┘
│ │  │  └── người khác: r-x (đọc, chạy)
│ │  └───── nhóm:       r-x
│ └──────── chủ:        rwx (đọc, ghi, chạy)
└────────── loại: - file, d thư mục
```

Dạng số: r=4, w=2, x=1 → `rwxr-xr-x` = **755**.

```bash
chmod +x mvnw        # cho phép chạy
chmod 600 key.pem    # chỉ chủ đọc/ghi (file bí mật)
```

TicketHub lưu `mvnw` với mode `100755` trong Git để CI chạy được. Nếu thiếu: `Permission denied`.

`sudo` = chạy với quyền root. Dùng có chủ đích, không "sudo cho chắc".

## 3. Pipe và chuyển hướng: sức mạnh thật của CLI

Mỗi chương trình làm **một việc nhỏ**; nối chúng lại bằng `|` (pipe): đầu ra của lệnh trước là đầu vào lệnh sau.

```bash
cmd > out.txt        # ghi đè đầu ra vào file
cmd >> out.txt       # ghi thêm
cmd 2> err.txt       # luồng lỗi (stderr)
cmd > all.txt 2>&1   # cả hai
cmd1 | cmd2          # nối
```

Ví dụ: 5 lỗi xuất hiện nhiều nhất trong log:
```bash
grep "ERROR" app.log | cut -d' ' -f5- | sort | uniq -c | sort -rn | head -5
```

## 4. grep, sed, awk

```bash
grep -rn "SeatNotAvailable" src/        # tìm đệ quy, kèm số dòng
grep -v "DEBUG" app.log                 # dòng KHÔNG chứa
grep -E "HELD|BOOKED" app.log           # regex

sed 's/HELD/RESERVED/g' file            # thay thế (in ra, không sửa file)
sed -i 's/0.1.0/0.2.0/' VERSION         # sửa trực tiếp

awk '{print $1, $4}' access.log         # in cột 1 và 4
awk '$9 >= 500' access.log              # dòng có status ≥ 500
```

## 5. Process

```bash
ps aux | grep java       # tiến trình java nào đang chạy
top / htop               # CPU, RAM theo thời gian thực
kill <pid>               # gửi SIGTERM: xin tắt êm
kill -9 <pid>            # SIGKILL: giết ngay (chỉ khi bất đắc dĩ)
cmd &                    # chạy nền
lsof -i :8080            # ai đang chiếm port 8080?
```

Liên hệ [G0.14](../gd0-nen-tang/14-he-dieu-hanh.md): SIGTERM cho app cơ hội tắt êm; SIGKILL thì không.

## 6. Biến môi trường

```bash
echo $HOME
export TICKETHUB_DB_URL=jdbc:postgresql://localhost:5432/tickethub
env | grep TICKETHUB
```
Từ M5, cấu hình app đọc từ biến môi trường ([G6.03](../gd6-devops/03-moi-truong-12factor.md)).

## 7. Shell script

Đọc lại hook `.githooks/pre-push` của TicketHub, các ý quan trọng:
```bash
#!/usr/bin/env bash
set -euo pipefail          # -e: lỗi là dừng; -u: biến chưa định nghĩa là lỗi;
                           # pipefail: lỗi giữa pipe cũng tính
pattern='^(feat|fix|...)/[A-Z]+-[0-9]+-[a-z0-9]+(-[a-z0-9]+)*$'
while read -r _local_ref local_sha remote_ref _remote_sha; do   # đọc từng dòng stdin
  [[ "$remote_ref" == refs/heads/* ]] || continue
  branch=${remote_ref#refs/heads/}                               # cắt tiền tố
  if [[ ! "$branch" =~ $pattern ]]; then
    echo "✗ Tên nhánh sai" >&2                                   # in ra stderr
    status=1
  fi
done
exit $status               # 0 = thành công, khác 0 = thất bại → git chặn push
```

**Mã thoát (exit code)**: 0 là thành công. CI, hook, `&&` đều dựa vào nó: `./mvnw verify && git push`.

## 8. SSH

```bash
ssh-keygen -t ed25519                 # tạo cặp khóa
ssh user@server                       # đăng nhập máy chủ
scp file user@server:/tmp/            # chép file
```
Khóa riêng (`~/.ssh/id_ed25519`) **không bao giờ** chia sẻ.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| `rm -rf` với biến rỗng (`rm -rf $DIR/`) | `set -u`; kiểm tra biến; cẩn thận tuyệt đối |
| Script thiếu `set -e`, lỗi giữa chừng vẫn chạy tiếp | `set -euo pipefail` |
| Không đặt biến trong dấu nháy: `$FILE` có dấu cách | `"$FILE"` |
| `kill -9` ngay lập tức | Thử `kill` (SIGTERM) trước |
| Script viết trên Windows có CRLF | `.gitattributes` với `eol=lf` |

## Tóm tắt

- File, quyền (`rwx`, 755), process (`ps`, `kill`), biến môi trường.
- Pipe `|` nối các lệnh nhỏ thành công cụ mạnh; `grep`/`sed`/`awk` xử lý văn bản.
- Script: `set -euo pipefail`, đặt biến trong nháy, exit code 0 = thành công.

## Bài tập

1. Đếm số file `.java` trong `src/` bằng một dòng lệnh.
2. Tìm mọi chỗ ném `InvalidInputException` trong code chính, kèm số dòng.
3. Viết script `check.sh` chạy `./mvnw verify` và in "OK" nếu thành công, "FAIL" nếu thất bại.
4. `chmod 640 secret.txt` nghĩa là gì?

<details>
<summary>Xem đáp án</summary>

1. `find src -name "*.java" | wc -l`
2. `grep -rn "new InvalidInputException" src/main/`
3. ```bash
   #!/usr/bin/env bash
   set -uo pipefail
   if ./mvnw -q verify; then echo "OK"; else echo "FAIL"; exit 1; fi
   ```
4. Chủ: đọc + ghi (6); nhóm: chỉ đọc (4); người khác: không gì (0).

</details>

## Đọc thêm

- *The Linux Command Line* (William Shotts, miễn phí tại linuxcommand.org)
- missing.csail.mit.edu: "The Missing Semester of Your CS Education" (MIT)
- explainshell.com: dán lệnh để xem giải thích từng phần
