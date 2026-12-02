# G6.01 — Docker và Docker Compose

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M5) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 2–3 giờ (cần Docker Desktop hoặc Docker Engine) · Áp dụng M5: 1–2 buổi |
| **Cần biết trước** | [G0.14 Hệ điều hành](../gd0-nen-tang/14-he-dieu-hanh.md) (process, bộ nhớ, tín hiệu) · [G1.04 Maven](../gd1-cong-cu/04-maven.md) (`./mvnw package`, thư mục `~/.m2`) · [G1.06 Linux/CLI](../gd1-cong-cu/06-linux-cli.md) (quyền file, user) |
| **Dùng cho** | **M5** Docker hóa TicketHub (chính) · M3 chạy PostgreSQL/Redis ở máy dev · M4 Testcontainers · [G6.02 CI/CD](02-ci-cd.md) build image trong pipeline |
| **Roadmap** | GĐ6 — Docker: image, layer, multi-stage build, Docker Compose |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** container thực chất là gì (một process Linux bị "bịt mắt" bằng namespaces và bị "giới hạn khẩu phần" bằng cgroups), và vì sao nó nhẹ hơn máy ảo nhưng cô lập yếu hơn.
2. **Mô tả** image được xếp từ các layer thế nào, union filesystem ghép chúng ra sao, và vì sao "xóa file ở layer sau" không làm image nhỏ đi.
3. **Viết và đọc từng dòng** một Dockerfile multi-stage cho ứng dụng Spring Boot của TicketHub: build bằng JDK, chạy bằng JRE, không chạy bằng root.
4. **Sắp xếp** các lệnh trong Dockerfile để tận dụng cache, và **dự đoán** được layer nào bị build lại khi bạn sửa một file.
5. **Viết** `compose.yaml` chạy app + PostgreSQL + Redis bằng một lệnh, có healthcheck, volume và mạng nội bộ.
6. **Chẩn đoán** các lỗi hay gặp: gọi `localhost` từ trong container, mất dữ liệu, container bị kill với mã 137, `docker stop` mất 10 giây, secret lộ trong image.

## Bản đồ bài học

```
 1. Bài toán: "máy em chạy được" ──► 2. Container là gì (namespaces, cgroups)
                                                  │
 4. Lệnh cơ bản ◄── 3. Image, layer, union filesystem
       │
       ▼
 5. Dockerfile TicketHub từng dòng ──► 6. Cache theo layer ──► 7. Kích thước & bảo mật
                                                                       │
 10. Luyện tập ◄── 9. Docker Compose ◄── 8. Dữ liệu (volume) và mạng ◄─┘
       │
       ▼
 11. Áp dụng M5 ──► 12. Sai lầm hay gặp ──► 13. Phỏng vấn ──► 14. Ôn tập
```

> 💬 **Về các con số trong bài:** những gì ghi "đã chạy thử" là kết quả thật khi build Dockerfile ở mục 5 trên Docker Desktop 29.8 (Windows, WSL2), với một ứng dụng Spring Boot 4.1 tối giản đóng vai TicketHub M5. Máy của bạn sẽ ra số khác (mạng, CPU), nhưng **tỉ lệ** giữa các bước thì tương tự.

---

## 1. Bài toán: "máy em chạy được mà"

### 1.1. Tình huống

M5, TicketHub đã thành REST API (Spring Boot, PostgreSQL, Redis). Bạn cần đưa nó lên một máy chủ staging để nhóm test thử trước buổi mở bán **Rock Night**.

Bạn copy file `tickethub.jar` lên máy chủ, chạy `java -jar tickethub.jar`, và nhận được:

```
Error: LinkageError occurred while loading main class io.tickethub.TicketHubApplication
	java.lang.UnsupportedClassVersionError: ... has been compiled by a more recent version
	of the Java Runtime (class file version 69.0), this version of the Java Runtime only
	recognizes class file versions up to 65.0
```

(Đã chạy thử thông báo này: class file có major version 69 là Java 25, chạy bằng JDK 21 vốn chỉ hiểu tới 65.)

Máy chủ cài JDK 21. `pom.xml` của TicketHub đặt `<maven.compiler.release>25</maven.compiler.release>`, nên bytecode chỉ chạy được trên Java 25 trở lên. Bạn cài JDK 25. Lần này app khởi động, nhưng không kết nối được Redis vì máy chủ chưa có Redis. Cài Redis xong, một tuần sau người khác vào nhóm, máy họ có PostgreSQL 15 trong khi bạn viết migration dùng tính năng của PostgreSQL 17...

Vấn đề gốc: **ứng dụng không chỉ là file jar**. Nó là jar **cộng** đúng phiên bản JVM, **cộng** thư viện hệ thống, **cộng** biến môi trường, **cộng** các dịch vụ đi kèm. Phần "cộng" đó nằm rải rác trên từng máy và trôi dần theo thời gian.

### 1.2. Thử hai cách "ngây thơ"

**Cách A: viết tài liệu cài đặt thật kỹ.** "Cài Temurin 25, PostgreSQL 17, Redis 7, đặt biến `DB_URL`..." Tài liệu đúng vào ngày viết, rồi lệch dần: ai đó nâng JDK ở máy mình, quên sửa tài liệu. Không có gì **kiểm tra** tài liệu khớp với thực tế. Người mới mất một buổi chiều để dựng môi trường.

**Cách B: đóng gói nguyên một máy ảo (VM).** Cài sẵn mọi thứ vào một VM rồi copy file ảnh đĩa đi. Chạy giống nhau thật, nhưng file ảnh nặng vài GB (cả một hệ điều hành), khởi động mất cả phút, và mỗi VM giữ riêng một phần RAM cho nhân hệ điều hành của nó. Muốn chạy 3 bản TicketHub trên một máy là 3 hệ điều hành.

### 1.3. Ví dụ đời thường: container vận tải

Trước những năm 1950, hàng hóa lên tàu được xếp từng thùng, từng bao, mỗi loại một cách. Bốc dỡ mất nhiều ngày. Rồi người ta chuẩn hóa **container vận tải**: một cái hộp thép kích thước cố định. Cần cẩu, tàu, xe tải chỉ cần biết **cái hộp**, không cần biết bên trong là gạo hay xe máy.

Docker làm điều tương tự cho phần mềm. Bạn đóng ứng dụng **cùng mọi thứ nó cần** (JRE đúng phiên bản, thư viện, cấu hình mặc định, lệnh khởi động) vào một "hộp" chuẩn. Máy nào có Docker cũng chạy được hộp đó theo cùng một cách: `docker run`.

### 1.4. Định nghĩa

- **Image**: gói đóng sẵn, chỉ đọc, chứa hệ thống file của ứng dụng cùng siêu dữ liệu (lệnh khởi động, biến môi trường, user chạy...). Giống **class**.
- **Container**: một lần **chạy** của image. Giống **object** tạo từ class: một image có thể chạy thành nhiều container.
- **Registry**: kho lưu image, như Maven Central cho jar. Ví dụ Docker Hub, GitHub Container Registry (`ghcr.io`).

---

## 2. Container thật ra là gì?

### 2.1. Một process bình thường, bị "bịt mắt"

Đây là điều quan trọng nhất của bài: **container không phải máy ảo nhỏ. Container là một process Linux bình thường**, chạy trên nhân (kernel) của máy chủ, nhưng được kernel cho "nhìn thấy" một thế giới riêng.

Ví dụ đời thường: **chung cư**. Các căn hộ dùng chung móng, chung đường điện tổng, chung thang máy (kernel). Nhưng mỗi căn có cửa riêng, số nhà riêng, nhìn ra không thấy đồ đạc nhà bên (namespaces). Mỗi căn có công tơ điện riêng, dùng quá hạn mức thì bị cắt (cgroups).

Hai tính năng kernel làm nên container:

**Namespaces: giới hạn cái process *nhìn thấy*.** Mỗi loại namespace "ảo hóa" một loại tài nguyên:

| Namespace | Process trong container thấy gì | Hệ quả bạn sẽ gặp |
|---|---|---|
| `pid` | Cây process riêng; process đầu tiên có PID **1** | App của bạn là PID 1, phải tự xử lý tín hiệu (mục 7.4) |
| `net` | Card mạng, địa chỉ IP, bảng cổng riêng | `localhost` trong container là **chính container đó**, không phải máy bạn (mục 8.2) |
| `mnt` | Cây thư mục riêng, gốc `/` là hệ thống file của image | Không thấy file của máy chủ, trừ khi bạn mount vào |
| `uts` | Hostname riêng | `hostname` in ra mã container |
| `ipc` | Bộ nhớ chia sẻ, hàng đợi thông điệp riêng | Hiếm khi để ý |
| `user` | Bảng ánh xạ user riêng (tùy cấu hình) | root trong container có thể ánh xạ tới user thường bên ngoài |

**cgroups (control groups): giới hạn cái process *được dùng*.** Kernel đếm và chặn CPU, RAM, số process, I/O cho một nhóm process. `docker run --memory=512m` nghĩa là: cả nhóm process của container này dùng quá 512 MB RAM thì kernel **giết** process (OOM kill, mục 7.3).

Thử ngay khi có Docker:

```bash
docker run --rm alpine ps
```

Kết quả mong đợi (image alpine dùng BusyBox nên định dạng ngắn gọn):

```
PID   USER     TIME  COMMAND
    1 root      0:00 ps
```

Chỉ **một** process, và nó là PID 1. Máy bạn đang chạy hàng trăm process, nhưng namespace `pid` giấu hết chúng đi.

### 2.2. So với máy ảo

```
        Máy ảo (VM)                              Container
┌──────────┐ ┌──────────┐              ┌──────────┐ ┌──────────┐
│  App A   │ │  App B   │              │  App A   │ │  App B   │
│  JRE 25  │ │ Postgres │              │  JRE 25  │ │ Postgres │
│ Guest OS │ │ Guest OS │  ← mỗi VM    └──────────┘ └──────────┘
│ (kernel) │ │ (kernel) │    một kernel   process     process
└──────────┘ └──────────┘              ┌──────────────────────────┐
┌────────────────────────┐             │ Container runtime        │
│ Hypervisor             │             │ (Docker, containerd)     │
├────────────────────────┤             ├──────────────────────────┤
│ Phần cứng              │             │ Kernel Linux (DÙNG CHUNG)│
└────────────────────────┘             └──────────────────────────┘
```

| | Máy ảo | Container |
|---|---|---|
| Thứ được ảo hóa | Phần cứng (CPU, đĩa, card mạng ảo) | Góc nhìn của process (namespaces) |
| Kernel | Mỗi VM một kernel riêng | Dùng chung kernel máy chủ |
| Khởi động | Khởi động cả hệ điều hành | Chỉ khởi động process của bạn |
| Kích thước | Cả hệ điều hành | Chỉ file ứng dụng cần, thường vài chục tới vài trăm MB |
| Cô lập | Mạnh: lỗi kernel trong VM không lan ra ngoài | **Yếu hơn**: một lỗ hổng kernel có thể cho process thoát ra khỏi container |
| Chạy được | Hệ điều hành bất kỳ | Chương trình cho **cùng loại kernel** (Linux container cần kernel Linux) |

> 💬 **Nói thật về Windows/macOS:** container Linux cần kernel Linux. Docker Desktop trên Windows chạy một **VM Linux nhỏ** (qua WSL2 hoặc Hyper-V), và mọi container của bạn chạy bên trong VM đó. Vì vậy `ps` trên Windows không thấy process của container, còn trên máy Linux thật thì `ps aux` ở máy chủ **thấy** process Java của container như mọi process khác.

> ✅ **Tự kiểm tra 2:** (a) Vì sao trong container, PID của app thường là 1? (b) Bạn chạy `docker run --memory=256m` một app cần 400 MB. Ai giết nó: Docker, JVM hay kernel?
> <details><summary>Đáp án</summary>(a) Namespace <code>pid</code> tạo một cây process mới, và process đầu tiên được khởi chạy trong cây đó (lệnh <code>ENTRYPOINT</code>) nhận PID 1. (b) Kernel. Docker chỉ cấu hình cgroup; khi nhóm process vượt giới hạn bộ nhớ, bộ OOM killer của kernel giết process. Docker chỉ ghi nhận lại (<code>OOMKilled: true</code>, mã thoát 137). Nếu heap Java đầy trước khi chạm giới hạn cgroup thì JVM ném <code>OutOfMemoryError</code>, đó là chuyện khác.</details>

---

## 3. Image, layer và union filesystem

### 3.1. Image là một chồng layer

Image không phải một file khổng lồ. Nó là một **chồng các layer**, mỗi layer là một tập **thay đổi** trên hệ thống file (thêm file, sửa file, xóa file), cộng một file cấu hình nói "chạy lệnh gì, với user nào, biến môi trường gì".

Ví dụ đời thường: **các tấm phim trong suốt xếp chồng** trên máy chiếu. Tấm dưới vẽ khung bản đồ, tấm giữa vẽ đường phố, tấm trên vẽ vị trí nhà hát. Nhìn từ trên xuống bạn thấy một bức hình hoàn chỉnh. Muốn sửa, bạn chỉ vẽ lên tấm trên cùng; các tấm dưới giữ nguyên và có thể dùng chung cho bộ phim khác.

Mỗi lệnh `RUN`, `COPY`, `ADD` trong Dockerfile tạo ra **một layer** có nội dung. Lệnh như `ENV`, `USER`, `EXPOSE`, `ENTRYPOINT` chỉ sửa cấu hình (0 byte).

`docker history` cho bạn thấy chồng layer. Đây là kết quả **đã chạy thử** với image TicketHub ở mục 5 (cắt bớt; dòng trên cùng là layer mới nhất):

```
ENTRYPOINT ["java" "-XX:MaxRAMPercentage=75"…   0B       ← chỉ là cấu hình
EXPOSE 8080/tcp                                  0B
USER app                                         0B
COPY /workspace/app.jar app.jar # buildkit       22.1MB   ← jar của TicketHub
WORKDIR /app                                     8.19kB
RUN /bin/sh -c groupadd --system app && user…    41kB     ← tạo user không phải root
...                                                       ← từ đây xuống là của image eclipse-temurin:25-jre
RUN /bin/sh -c set -eux;     ARCH="$(dpkg --…    201MB    ← cài JRE 25
RUN /bin/sh -c set -eux;     apt-get update;…    56.2MB   ← gói hệ thống
...                                                       ← dưới cùng là Ubuntu
```

Để ý: phần **của bạn** chỉ khoảng 22 MB. Phần còn lại là Ubuntu và JRE, dùng chung với mọi image khác xây trên `eclipse-temurin:25-jre`.

### 3.2. Định danh bằng nội dung (content-addressable)

Mỗi layer được đặt tên bằng **mã băm SHA-256 của nội dung**. Hệ quả:

- **Dùng chung:** 10 image cùng xây trên `eclipse-temurin:25-jre` thì máy chỉ lưu và tải layer JRE **một lần**. Lần `docker pull` sau báo `Already exists` cho những layer đó.
- **Không tráo được:** nội dung đổi thì mã băm đổi.
- **Tag và digest:** `eclipse-temurin:25-jre` là **tag**, một cái nhãn có thể bị dời sang image mới (khi có bản vá). `eclipse-temurin:25-jre@sha256:4ed132f6...` là **digest**, trỏ cố định tới đúng một image. Log build cho thấy Docker phân giải tag ra digest lúc build: `FROM docker.io/library/eclipse-temurin:25-jre@sha256:4ed132f6...`. Bạn sẽ dùng digest để triển khai ở [G6.02](02-ci-cd.md).

### 3.3. Union filesystem: ghép các layer thành một cây thư mục

Khi chạy container, Docker dùng một **union filesystem** (trên Linux thường là **overlayfs**) để ghép các layer chỉ đọc, cộng thêm **một layer ghi được** trên cùng dành riêng cho container đó:

```
   Container nhìn thấy (merged):   /app/app.jar  /opt/java/...  /tmp/log.txt  /etc/...
                                        ▲              ▲             ▲
 ┌─────────────────────────────────────────────────────────────────────────────┐
 │ Layer ghi được của container (upperdir)                       /tmp/log.txt   │ ← mất khi xóa container
 ├─────────────────────────────────────────────────────────────────────────────┤
 │ Layer: COPY app.jar                    /app/app.jar                          │ ┐
 │ Layer: cài JRE                                       /opt/java/...           │ │ chỉ đọc (lowerdir),
 │ Layer: Ubuntu                                                      /etc/...  │ ┘ dùng chung giữa các container
 └─────────────────────────────────────────────────────────────────────────────┘
```

Ba quy tắc bên trong mà bạn cần nhớ:

1. **Đọc:** tìm file từ layer trên xuống, gặp ở đâu dùng ở đó.
2. **Sửa file của layer dưới (copy-on-write):** overlayfs **chép nguyên file** lên layer ghi được rồi mới sửa. Layer gốc không đổi, nên 10 container chạy từ cùng image không ảnh hưởng nhau.
3. **Xóa file của layer dưới:** không xóa được thật, vì layer dưới chỉ đọc. Overlayfs đặt một file đánh dấu "đã xóa" (gọi là **whiteout**) ở layer trên để **che** file đó đi.

Quy tắc 3 có hệ quả rất thực tế khi viết Dockerfile:

```dockerfile
COPY big-dump.sql /tmp/            # layer A: +500 MB
RUN psql < /tmp/big-dump.sql       # layer B
RUN rm /tmp/big-dump.sql           # layer C: chỉ thêm whiteout, image VẪN nặng thêm 500 MB
```

Và nghiêm trọng hơn với secret:

```dockerfile
COPY id_rsa /root/.ssh/id_rsa      # layer A chứa khóa SSH
RUN git clone git@github.com:...   # layer B
RUN rm /root/.ssh/id_rsa           # layer C che file đi, nhưng layer A vẫn nằm trong image
```

Ai có image cũng giải nén được layer A (`docker save` ra file tar rồi mở) và lấy khóa. **Muốn file không nằm trong image thì nó không được xuất hiện ở bất kỳ layer nào**: dùng multi-stage (mục 5) hoặc `RUN --mount=type=secret` (mục 7.5).

> ✅ **Tự kiểm tra 3:** Hai container chạy từ cùng image TicketHub. Container 1 ghi file `/tmp/a.txt`. Container 2 có thấy file đó không? Xóa container 1 thì file đi đâu?
> <details><summary>Đáp án</summary>Không thấy. Mỗi container có layer ghi được riêng; <code>/tmp/a.txt</code> chỉ nằm ở layer ghi được của container 1. Xóa container 1 (<code>docker rm</code>) là xóa luôn layer đó, file mất. Muốn dữ liệu sống lâu hơn container thì dùng volume (mục 8).</details>

---

## 4. Bộ lệnh cơ bản, đọc từng cờ

```bash
docker pull postgres:17-alpine
docker run -d --name th-db \
  -e POSTGRES_PASSWORD=dev-only \
  -p 5432:5432 \
  postgres:17-alpine
```

| Phần | Nghĩa |
|---|---|
| `pull postgres:17-alpine` | Tải image `postgres`, tag `17-alpine`, từ Docker Hub (registry mặc định) |
| `run` | Tạo container mới từ image **và** chạy nó (nếu chưa có image thì tự pull) |
| `-d` | Detached: chạy nền, trả lại dấu nhắc lệnh |
| `--name th-db` | Đặt tên, để các lệnh sau gọi bằng tên thay vì mã ngẫu nhiên |
| `-e POSTGRES_PASSWORD=dev-only` | Đặt biến môi trường bên trong container |
| `-p 5432:5432` | **Publish** cổng: cổng 5432 **của máy bạn** chuyển tiếp vào cổng 5432 **của container**. Dạng `host:container` |

Các lệnh dùng hằng ngày:

```bash
docker ps                      # container đang chạy (thêm -a để thấy cả cái đã dừng)
docker logs -f th-db           # xem stdout/stderr, -f là bám theo liên tục
docker exec -it th-db psql -U postgres   # chạy THÊM một process trong container đang chạy
docker stop th-db              # gửi SIGTERM, đợi tối đa 10 giây, rồi SIGKILL
docker rm th-db                # xóa container (và layer ghi được của nó)
docker images                  # image đang có trên máy
docker history <image>         # chồng layer (mục 3.1)
docker inspect th-db           # mọi chi tiết dạng JSON: IP, mount, biến môi trường, trạng thái
docker run --rm -it alpine sh  # --rm: tự xóa container khi thoát; -it: gắn bàn phím và terminal
```

Phân biệt hai lệnh dễ nhầm: `docker run` **tạo container mới** mỗi lần gọi; `docker exec` **chạy thêm lệnh** trong container **đã có**.

---

## 5. Dockerfile cho TicketHub, từng dòng

### 5.1. Bối cảnh M5

Ở M0 TicketHub là CLI, `maven-jar-plugin` tạo jar **không** kèm thư viện (chú thích trong `pom.xml` đã nói: "sẽ cần đóng gói kèm dependency ở mốc sau"). Từ M3 TicketHub thành ứng dụng Spring Boot, và `spring-boot-maven-plugin` đóng gói một **fat jar** (jar chứa cả thư viện bên trong), chạy được bằng một lệnh `java -jar`. Dockerfile dưới đây giả định đã ở M5 như vậy.

### 5.2. Toàn văn

Đây là Dockerfile **đã build thử thành công**, đặt ở gốc repo:

```dockerfile
# syntax=docker/dockerfile:1

# ---------- Giai đoạn 1: build ----------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN ./mvnw --batch-mode --no-transfer-progress dependency:go-offline

COPY src/ src/
RUN ./mvnw --batch-mode --no-transfer-progress -DskipTests package \
 && cp target/*.jar app.jar

# ---------- Giai đoạn 2: chạy ----------
FROM eclipse-temurin:25-jre
RUN groupadd --system app && useradd --system --gid app --uid 10001 app
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
```

### 5.3. Đọc từng dòng

**`# syntax=docker/dockerfile:1`.** Dòng chú thích đặc biệt (parser directive), phải nằm **đầu file**. Nó bảo BuildKit (bộ build mặc định của Docker từ Engine 23) dùng phiên bản mới nhất của cú pháp Dockerfile 1.x, để các tính năng như `RUN --mount` (mục 6.4) chắc chắn có.

**`FROM eclipse-temurin:25-jdk AS build`.** Bắt đầu giai đoạn 1 từ image có **JDK** 25 (cần trình biên dịch `javac`). `AS build` đặt tên cho giai đoạn để giai đoạn sau tham chiếu. Vì sao Temurin? Đây là bản OpenJDK của Eclipse Adoptium, có image chính thức trên Docker Hub; Java 25 khớp với `maven.compiler.release=25` và luật `requireJavaVersion [25,)` của `maven-enforcer-plugin` trong `pom.xml`.

**`WORKDIR /workspace`.** Tạo (nếu chưa có) và chuyển vào thư mục làm việc. Mọi lệnh sau chạy ở đây. Đừng dùng `RUN cd ...`: mỗi `RUN` là một shell mới, `cd` không sống sang dòng sau.

**`COPY .mvn/ .mvn/` và `COPY mvnw pom.xml ./`.** Chỉ chép **những file quyết định dependency**: Maven Wrapper (`mvnw`, `.mvn/wrapper/maven-wrapper.properties`) và `pom.xml`. **Chưa** chép mã nguồn. Đây là mấu chốt của cache (mục 6).

Hai chi tiết nhỏ mà repo TicketHub đã lo sẵn:
- `mvnw` phải có quyền thực thi. Git lưu quyền này (`git ls-files -s mvnw` cho ra `100755`), và `COPY` giữ nguyên quyền. Nếu gặp `permission denied`, đổi thành `RUN sh ./mvnw ...` hoặc `COPY --chmod=755 mvnw ./`.
- `mvnw` phải dùng xuống dòng kiểu LF. Nếu file mang CRLF của Windows, shell trong container báo lỗi khó hiểu kiểu `/bin/sh^M: bad interpreter`. File `.gitattributes` của repo có `* text=auto eol=lf`, nên `mvnw` luôn là LF kể cả khi checkout trên Windows.

**`RUN ./mvnw ... dependency:go-offline`.** Tải trước mọi dependency và plugin vào `~/.m2` **bên trong layer này**. Lần đầu **đã chạy thử mất 121,6 giây** (tải Maven và cả trăm jar của Spring Boot). `--batch-mode` tắt màu và tương tác; `--no-transfer-progress` tắt hàng nghìn dòng "Downloading..." làm rối log.

> 💬 **Nói thật:** `dependency:go-offline` không hoàn hảo. Một số plugin chỉ được Maven phân giải khi thật sự chạy, nên bước `package` có thể vẫn tải thêm vài thứ. Nó vẫn đáng dùng vì tải được phần lớn. Cách triệt để hơn là cache mount (mục 6.4).

**`COPY src/ src/`.** Bây giờ mới chép mã nguồn.

**`RUN ./mvnw ... -DskipTests package && cp target/*.jar app.jar`.** Biên dịch và đóng fat jar (đã chạy thử: 17,7 giây, nhanh vì dependency đã có sẵn). `-DskipTests` vì **test đã chạy ở CI** trước khi build image ([G6.02](02-ci-cd.md)); chạy lại ở đây chỉ làm build chậm. Lệnh `cp` đổi tên jar (tên thật là `tickethub-<version>.jar`) thành `app.jar` cố định, để giai đoạn 2 không phụ thuộc số phiên bản. Spring Boot còn để lại file `*.jar.original` (jar trước khi đóng gói lại), nhưng mẫu `*.jar` không khớp với nó.

**`FROM eclipse-temurin:25-jre`.** Bắt đầu **giai đoạn 2 từ đầu**, trên image chỉ có **JRE** (đủ để chạy, không có `javac`, không có Maven). Mọi thứ của giai đoạn 1 (JDK, Maven, `~/.m2` vài trăm MB, mã nguồn, thư mục `target/`) **không** đi vào image cuối, trừ những gì bạn chủ động `COPY --from`. Đây là **multi-stage build**.

**`RUN groupadd --system app && useradd --system --gid app --uid 10001 app`.** Tạo group và user hệ thống tên `app`, uid 10001. Gộp hai lệnh bằng `&&` trong một `RUN` để chỉ tạo một layer. Đã chạy thử `docker run --rm --entrypoint id <image>`, kết quả: `uid=10001(app) gid=999(app) groups=999(app)`.

**`WORKDIR /app`** rồi **`COPY --from=build /workspace/app.jar app.jar`.** Lấy đúng một file từ giai đoạn `build`. Layer này 22,1 MB.

**`USER app`.** Từ đây, mọi lệnh **và cả process lúc chạy** dùng user `app`, không phải root (lý do ở mục 7.2). Đặt `USER` **sau** các lệnh cần quyền root (`groupadd`, `useradd`).

**`EXPOSE 8080`.** **Chỉ là tài liệu**: ghi vào siêu dữ liệu rằng app lắng nghe cổng 8080. Nó **không** mở cổng nào ra máy chủ. Muốn truy cập từ máy bạn vẫn phải `-p 8080:8080`. Đây là hiểu lầm rất phổ biến.

**`ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]`.** Lệnh chạy khi container khởi động. Hai điểm:
- Viết dạng **mảng JSON** (exec form), **không** viết `ENTRYPOINT java -jar app.jar` (shell form). Lý do ở mục 7.4: liên quan tới việc tắt êm.
- `-XX:MaxRAMPercentage=75`: cho heap tối đa 75% RAM **mà container được cấp**. Lý do ở mục 7.3.

### 5.4. `ENTRYPOINT` và `CMD` khác nhau thế nào?

| | Ý nghĩa | Bị thay khi |
|---|---|---|
| `ENTRYPOINT` | Chương trình chính của container | Phải dùng cờ `--entrypoint` (như lệnh `id` ở trên) |
| `CMD` | Tham số mặc định (nếu có `ENTRYPOINT`) hoặc lệnh mặc định (nếu không có) | Bất kỳ chữ nào bạn viết sau tên image: `docker run img --debug` |

Với `ENTRYPOINT ["java", "-jar", "app.jar"]` và không có `CMD`, lệnh `docker run tickethub --server.port=9090` chạy `java -jar app.jar --server.port=9090`. Spring Boot hiểu tham số dạng `--key=value`, nên đây là cách tiện để thử nhanh.

### 5.5. `.dockerignore`: bớt hành lý trước khi gửi

Khi bạn gõ `docker build .`, Docker gửi **cả thư mục `.`** (gọi là **build context**) cho bộ build. Không lọc thì nó gửi luôn `target/` vài chục MB, `.git/` cả lịch sử, file `.env` có mật khẩu. Tệ hơn: `COPY src/ src/` vẫn đúng, nhưng nếu ai đó viết `COPY . .` thì mọi thứ đó vào image.

```gitignore
# .dockerignore của TicketHub
target/
.git/
.idea/
.vscode/
*.iml
docs/
*.local.json
.env
```

`*.local.json` là dữ liệu chạy thử của CLI (đã có trong `.gitignore`). `.env` là nơi hay chứa mật khẩu máy dev ([G6.03](03-moi-truong-12factor.md)).

---

## 6. Cache theo layer: vì sao thứ tự dòng lại quan trọng

### 6.1. Quy tắc cache

Trước khi chạy một lệnh, BuildKit hỏi: "đã từng chạy **đúng lệnh này**, trên **đúng layer cha này**, với **đúng đầu vào này** chưa?" Nếu rồi, nó dùng lại layer cũ (in ra `CACHED`), không chạy lại.

"Đúng đầu vào" nghĩa là:
- Với `COPY`/`ADD`: **mã băm nội dung** các file được chép. Sửa một ký tự trong file là trượt cache.
- Với `RUN`: **chuỗi lệnh**. Docker **không** biết lệnh đó tải gì từ mạng. `RUN apt-get update` giữ cache mãi dù kho gói đã có bản mới.

Và quy tắc quan trọng nhất: **một layer trượt cache thì mọi layer phía sau nó cũng phải build lại**, vì "layer cha" của chúng đã khác.

### 6.2. Mô phỏng: sửa một file Java

Bạn sửa `SeatController.java` rồi build lại. So sánh hai cách viết:

**Cách tệ:** chép tất cả ngay từ đầu.

```dockerfile
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY . .                                         # (1)
RUN ./mvnw -B dependency:go-offline              # (2)
RUN ./mvnw -B -DskipTests package                # (3)
```

| Bước | Đầu vào có đổi không? | Kết quả |
|---|---|---|
| (1) `COPY . .` | Có, vì `SeatController.java` nằm trong `.` | **Chạy lại** |
| (2) `go-offline` | Layer cha (1) đã đổi | **Chạy lại: tải lại toàn bộ dependency (~2 phút)** |
| (3) `package` | Layer cha đổi | Chạy lại |

**Cách tốt:** Dockerfile ở mục 5.

| Bước | Đầu vào có đổi không? | Kết quả |
|---|---|---|
| `COPY .mvn/`, `COPY mvnw pom.xml` | Không | `CACHED` |
| `go-offline` | Lệnh như cũ, cha như cũ | `CACHED` |
| `COPY src/ src/` | Có | Chạy lại (dưới 1 giây) |
| `package` | Cha đổi | Chạy lại (~18 giây) |
| Giai đoạn 2: `groupadd`, `WORKDIR` | Không | `CACHED` |
| `COPY --from=build ... app.jar` | Jar mới | Chạy lại |

Dựa trên thời gian đã đo ở lần build đầu (`go-offline` 121,6 giây, `package` 17,7 giây), cách tốt tiết kiệm khoảng **2 phút mỗi lần sửa code**. Chỉ khi bạn sửa `pom.xml` (thêm thư viện) thì mới trả lại 2 phút đó, và đó là lúc đáng trả.

Nguyên tắc tổng quát: **xếp từ thứ ít đổi nhất lên trên, thứ đổi nhiều nhất xuống dưới**. Image nền → công cụ hệ thống → khai báo dependency → tải dependency → mã nguồn → build.

### 6.3. Cache ở giai đoạn 2 cũng quan trọng

Ở giai đoạn chạy, các layer `groupadd`, `WORKDIR` nằm trước `COPY app.jar`, nên khi deploy phiên bản mới, máy chủ chỉ phải **tải layer jar (~22 MB)**, các layer dưới đã có sẵn. Nếu bạn đặt `RUN useradd` **sau** `COPY app.jar`, mỗi phiên bản sẽ tạo thêm một layer user mới, nhỏ nhưng vô ích.

Muốn đi xa hơn: fat jar ~22 MB thì phần lớn là **thư viện** (Spring, Tomcat, Jackson...), thứ gần như không đổi giữa hai phiên bản. Spring Boot hỗ trợ **tách jar thành nhiều layer** để mỗi lần deploy chỉ đẩy phần mã của bạn:

```dockerfile
# Trong một giai đoạn trung gian (đặt tên "extract"), sau khi đã có app.jar
RUN java -Djarmode=tools -jar app.jar extract --layers --destination extracted

# Giai đoạn chạy: thư viện trước (ít đổi), mã ứng dụng sau (đổi nhiều)
COPY --from=extract /workspace/extracted/dependencies/ ./
COPY --from=extract /workspace/extracted/spring-boot-loader/ ./
COPY --from=extract /workspace/extracted/snapshot-dependencies/ ./
COPY --from=extract /workspace/extracted/application/ ./
ENTRYPOINT ["java", "-jar", "app.jar"]
```

Cú pháp `-Djarmode=tools ... extract --layers` lấy theo tài liệu Spring Boot (mục "Dockerfiles", áp dụng từ Spring Boot 3.3; bản cũ hơn dùng `-Djarmode=layertools`). Sau khi tách, thư mục ứng dụng chứa một `app.jar` mỏng trỏ tới các jar thư viện bên cạnh, nên lệnh chạy vẫn là `java -jar`. Ở M5 chưa cần: 22 MB mỗi lần deploy vẫn ổn. Đây là tối ưu cho khi deploy nhiều lần mỗi ngày.

### 6.4. Cache mount: giữ `~/.m2` giữa các lần build

Cách ở mục 5 có một nhược điểm: sửa `pom.xml` (thêm **một** thư viện) là tải lại **tất cả**. BuildKit có cách khác:

```dockerfile
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -DskipTests package && cp target/*.jar app.jar
```

`--mount=type=cache` gắn một thư mục **nằm ngoài image**, được BuildKit giữ lại giữa các lần build. Maven thấy `~/.m2` vẫn đầy từ lần trước, chỉ tải thư viện mới. Thư mục này **không** thành layer, nên không làm image to ra.

Đánh đổi: cache mount nằm trên **máy build**. Trên runner CI mới tinh mỗi lần ([G1.05](../gd1-cong-cu/05-ci.md)), nó trống. Cache layer thì có thể lưu ra ngoài (cache của GitHub Actions, sẽ gặp ở [G6.02](02-ci-cd.md)), còn cache mount thì không đi theo cách đó. Vì vậy nhiều dự án dùng **cả hai**: thứ tự layer tốt (nhanh ở mọi nơi, kể cả CI) và cache mount (nhanh hơn nữa ở máy dev).

> ✅ **Tự kiểm tra 6:** Với Dockerfile mục 5, bạn chỉ sửa `README.md` rồi build lại. Layer nào chạy lại? Nếu dùng cách tệ `COPY . .` thì sao?
> <details><summary>Đáp án</summary>Dockerfile mục 5 không chép <code>README.md</code> vào đâu cả, nên mọi layer đều <code>CACHED</code>; build xong trong vài giây. Với <code>COPY . .</code>, <code>README.md</code> nằm trong context, nội dung đổi làm <code>COPY . .</code> trượt cache, kéo theo tải lại dependency và build lại toàn bộ. <code>.dockerignore</code> có <code>docs/</code> nhưng không có <code>README.md</code>, nên kể cả có <code>.dockerignore</code> thì cách tệ vẫn trượt.</details>

---

## 7. Kích thước và bảo mật

### 7.1. Vì sao image nhỏ là tốt (không chỉ để tiết kiệm đĩa)

- **Tải nhanh hơn** khi deploy và khi máy chủ mới khởi động: ảnh hưởng trực tiếp tới thời gian phục hồi sự cố.
- **Ít phần mềm hơn = ít lỗ hổng hơn.** Mỗi gói hệ điều hành trong image là thứ máy quét bảo mật ([G6.02](02-ci-cd.md)) phải kiểm tra và bạn phải vá. Image không có `javac`, Maven, `git` thì lỗ hổng của chúng không liên quan tới bạn.
- **Ít công cụ cho kẻ tấn công.** Nếu ai đó chiếm được process trong container, không có trình biên dịch, không có trình quản lý gói thì họ làm được ít hơn.

So sánh các lựa chọn image nền cho giai đoạn chạy:

| Image nền | Bên trong | Ưu | Nhược |
|---|---|---|---|
| `eclipse-temurin:25-jdk` | Ubuntu + JDK đầy đủ | Đủ mọi công cụ debug | To, nhiều thứ không cần khi chạy |
| **`eclipse-temurin:25-jre`** | Ubuntu + JRE | Đủ để chạy, quen thuộc, có shell để debug | Vẫn mang theo các gói của Ubuntu |
| `eclipse-temurin:25-jre-alpine` | Alpine Linux (dùng musl libc) + JRE | Nhỏ hơn đáng kể | musl khác glibc; một số thư viện native có thể khác hành vi |
| Distroless (của Google) | Chỉ JRE và vài file hệ thống, **không có shell** | Bề mặt tấn công rất nhỏ | Không `docker exec ... sh` để debug được; phải kiểm tra đã có bản cho Java 25 chưa |

TicketHub M5 chọn `25-jre`: đủ nhỏ, có shell để bạn học cách debug, và cùng họ Ubuntu với image build nên ít bất ngờ. Đổi sang alpine hoặc distroless là một quyết định nên ghi vào ADR khi có lý do (ví dụ máy quét báo nhiều lỗ hổng từ gói Ubuntu).

### 7.2. Không chạy bằng root

Mặc định process trong container chạy với **uid 0 (root)**. Nhờ namespaces, root này bị giới hạn, nhưng vẫn là root **của cùng một kernel**. Nếu app có lỗ hổng cho phép chạy lệnh tùy ý, cộng thêm một lỗ hổng kernel hoặc một cấu hình mount ẩu (ví dụ mount cả `/var/run/docker.sock` vào), root trong container có thể leo ra thành root của máy chủ.

`USER app` (uid 10001) là lớp phòng thủ rẻ nhất bạn có: chỉ hai dòng. Uid lớn (10001) được chọn để không trùng user có sẵn trên máy chủ. Hệ quả cần nhớ: user `app` **không ghi được** vào thư mục thuộc root. Nếu app cần ghi file tạm, ghi vào `/tmp`, hoặc tạo thư mục rồi `chown` trước dòng `USER`.

### 7.3. JVM trong container: bộ nhớ

Hồi trước, JVM đọc RAM của **cả máy chủ** để chọn kích thước heap. Trong container bị giới hạn 512 MB trên máy 16 GB, JVM tưởng có 16 GB, cấp heap lớn, vượt cgroup và bị kernel giết. Từ JDK 10, JVM **nhận biết container**: đọc giới hạn từ cgroup. Nhưng mặc định nó chỉ dùng **25%** giới hạn đó cho heap.

Đã chạy thử (mô phỏng giới hạn RAM bằng cờ `-XX:MaxRAM`, đọc `MaxHeapSize` từ `-XX:+PrintFlagsFinal`):

| RAM được cấp | `MaxRAMPercentage` mặc định (25) | `MaxRAMPercentage=75` |
|---|---|---|
| 512 MB | heap tối đa 128 MB | 384 MB |
| 2 GB | 512 MB | 1.536 MB |

Container chỉ chạy **một** process Java, nên để 75% RAM nằm không là phí. Nhưng không đặt 100%: JVM còn cần bộ nhớ **ngoài heap** (metaspace chứa class, stack của mỗi thread, bộ đệm mạng, code đã biên dịch JIT). 75% là điểm khởi đầu phổ biến; đo thực tế ở M6 rồi chỉnh.

Khi vượt giới hạn, kernel giết process bằng SIGKILL. `docker ps -a` hiện `Exited (137)`, vì 137 = 128 + 9 (số của SIGKILL). `docker inspect` có `"OOMKilled": true`. App **không kịp** ghi log gì, nên nếu thấy container chết "không lời trăng trối" với mã 137, nghĩ ngay tới bộ nhớ.

### 7.4. PID 1 và tắt êm (graceful shutdown)

Khi bạn `docker stop` (hoặc nền tảng deploy thay phiên bản mới), Docker gửi **SIGTERM** tới **PID 1** của container, đợi tối đa **10 giây**, rồi gửi **SIGKILL**.

Spring Boot (từ 3.4) **mặc định tắt êm**: nhận SIGTERM thì ngừng nhận request mới, đợi các request đang chạy xong (ví dụ một lượt `confirm` booking đang ghi DB), rồi mới thoát. Nhưng nó chỉ làm được nếu **nhận được** SIGTERM.

So sánh hai cách viết:

```dockerfile
ENTRYPOINT ["java", "-jar", "app.jar"]     # exec form
ENTRYPOINT java -jar app.jar               # shell form
```

```
Exec form:                         Shell form:
PID 1: java -jar app.jar           PID 1: /bin/sh -c "java -jar app.jar"
                                     └── PID 7: java -jar app.jar

docker stop                        docker stop
  └─ SIGTERM → java                  └─ SIGTERM → sh   (sh KHÔNG chuyển tiếp cho java)
     java tắt êm rồi thoát              ... đợi 10 giây ...
                                     └─ SIGKILL → mọi process. Request đang chạy bị cắt ngang
```

Ở shell form, `/bin/sh` là PID 1 và không chuyển tín hiệu cho process con. Kết quả: mỗi lần deploy chậm thêm 10 giây, và tệ hơn, request đang xử lý bị giết giữa chừng. Đây là lý do **luôn dùng exec form**. Nếu thật sự cần script khởi động (ví dụ để tính toán tham số), dòng cuối script phải là `exec java ...` để `java` **thay thế** shell và trở thành PID 1.

### 7.5. Secret không bao giờ nằm trong image

```dockerfile
ENV DB_PASSWORD=S3cret!          # ✗ nằm trong cấu hình image, `docker inspect` thấy ngay
ARG NPM_TOKEN                    # ✗ giá trị build arg có thể lộ trong lịch sử/metadata build
COPY .env /app/.env              # ✗ nằm trong một layer (mục 3.3)
```

Đúng:
- **Lúc chạy:** truyền qua biến môi trường khi `docker run -e` / Compose / nền tảng deploy, lấy từ secret manager ([G6.03](03-moi-truong-12factor.md), [G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)). Image giống hệt nhau cho mọi môi trường.
- **Lúc build** (hiếm, ví dụ cần token để tải thư viện từ kho riêng): `RUN --mount=type=secret,id=maven_settings,target=/root/.m2/settings.xml ./mvnw ...` và build bằng `docker build --secret id=maven_settings,src=$HOME/.m2/settings.xml .`. File chỉ xuất hiện **trong lúc** lệnh `RUN` đó chạy, không vào layer nào.

> ✅ **Tự kiểm tra 7:** Container TicketHub trên staging cứ vài giờ lại chết, `docker ps -a` hiện `Exited (137)`, log không có exception nào. Hai nghi phạm hàng đầu là gì và kiểm tra thế nào?
> <details><summary>Đáp án</summary>137 = bị SIGKILL. (1) OOM kill: <code>docker inspect --format '{{.State.OOMKilled}}' &lt;container&gt;</code> ra <code>true</code>; xem giới hạn <code>--memory</code> và <code>MaxRAMPercentage</code>, đo bộ nhớ ngoài heap. (2) Bị dừng từ bên ngoài mà không tắt kịp trong thời gian chờ (ví dụ nền tảng deploy restart), thường kèm shell form ENTRYPOINT; kiểm tra <code>docker events</code> và cách viết ENTRYPOINT.</details>

---

## 8. Dữ liệu và mạng

### 8.1. Volume: dữ liệu sống lâu hơn container

Layer ghi được của container mất khi container bị xóa (mục 3.3). Với ứng dụng **không trạng thái** như TicketHub API thì không sao (yếu tố VI của 12-Factor, [G6.03](03-moi-truong-12factor.md)). Nhưng PostgreSQL thì phải giữ dữ liệu.

| Loại | Cú pháp | Dữ liệu nằm ở đâu | Dùng khi |
|---|---|---|---|
| **Named volume** | `-v pgdata:/var/lib/postgresql/data` | Vùng Docker quản lý | Dữ liệu của DB, Redis ở máy dev |
| **Bind mount** | `-v ./init.sql:/docker-entrypoint-initdb.d/init.sql:ro` | Một đường dẫn cụ thể trên máy bạn | Đưa file cấu hình, script vào container; `:ro` là chỉ đọc |

Một chi tiết đã kiểm chứng bằng `docker image inspect`: image `postgres` **từ bản 18** đổi chỗ lưu dữ liệu (`PGDATA=/var/lib/postgresql/18/docker`, volume khai báo ở `/var/lib/postgresql`). Bài này dùng `postgres:17` nên mount `/var/lib/postgresql/data`. Khi nâng lên 18, đọc ghi chú trên trang image `postgres` của Docker Hub, đừng giữ nguyên đường dẫn cũ.

### 8.2. Mạng: vì sao `localhost` không chạy

Ở máy dev không có Docker, TicketHub nối DB bằng `jdbc:postgresql://localhost:5432/tickethub`. Cho TicketHub vào container, giữ nguyên URL, và nó báo `Connection refused`.

Lý do là namespace `net` (mục 2.1): **mỗi container có `localhost` riêng**. `localhost` bên trong container TicketHub là chính container TicketHub, nơi không có PostgreSQL nào.

```
┌──────────────── mạng "tickethub_default" (Compose tạo) ───────────────┐
│                                                                        │
│  ┌───────────────┐        db:5432         ┌───────────────┐            │
│  │ app           │ ─────────────────────► │ db            │            │
│  │ localhost =   │   tên service được     │ (postgres)    │            │
│  │ chính app     │   Docker DNS phân giải └───────────────┘            │
│  └───────┬───────┘   ra IP của container                               │
│          │                                                             │
└──────────┼─────────────────────────────────────────────────────────────┘
           │ -p 8080:8080 (chỉ cổng được publish mới ra ngoài)
     máy của bạn: http://localhost:8080
```

Các container nằm trong **cùng một mạng do người dùng tạo** (Compose tự tạo cho bạn) gọi nhau bằng **tên** (`db`, `redis`). Docker có một DNS nội bộ phân giải tên đó ra IP của container. Vì vậy URL đúng là `jdbc:postgresql://db:5432/tickethub`. Và để ý: hai container nói chuyện **trong mạng nội bộ** thì không cần `-p`; `-p` chỉ để **máy bạn** gọi vào.

---

## 9. Docker Compose: cả hệ thống bằng một lệnh

### 9.1. Vấn đề

Để chạy TicketHub M5 ở máy dev, bạn cần: tạo mạng, chạy PostgreSQL với 3 biến môi trường và một volume, chạy Redis, đợi PostgreSQL sẵn sàng, build image app, chạy app với 5 biến môi trường. Gõ tay 6 lệnh `docker` dài mỗi sáng là không thực tế, và mỗi người sẽ gõ hơi khác nhau.

**Docker Compose** cho bạn mô tả cả hệ thống trong một file YAML, rồi `docker compose up`. File này nằm trong git, nên **mọi người chạy cùng một cấu hình**: đó là yếu tố "dev/prod parity" ([G6.03](03-moi-truong-12factor.md)).

### 9.2. `compose.yaml` của TicketHub, từng khối

```yaml
# compose.yaml — CHỈ dành cho máy dev. Mật khẩu ở đây là giả, không dùng ở nơi khác.
services:
  app:
    build: .                                  # build từ Dockerfile ở thư mục hiện tại
    ports:
      - "8080:8080"                           # máy bạn:container
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://db:5432/tickethub
      SPRING_DATASOURCE_USERNAME: tickethub
      SPRING_DATASOURCE_PASSWORD: dev-only
      SPRING_DATA_REDIS_HOST: redis
      TICKETHUB_HOLD_TTL: PT10M
    depends_on:
      db:
        condition: service_healthy            # đợi healthcheck của db xanh
      redis:
        condition: service_started

  db:
    image: postgres:17-alpine
    environment:
      POSTGRES_DB: tickethub
      POSTGRES_USER: tickethub
      POSTGRES_PASSWORD: dev-only
    ports:
      - "5432:5432"                           # để bạn mở DB bằng DBeaver/psql từ máy mình
    volumes:
      - pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U tickethub -d tickethub"]
      interval: 5s
      timeout: 3s
      retries: 10

  redis:
    image: redis:7-alpine

volumes:
  pgdata:                                     # named volume, Compose tự tạo
```

Đọc từng phần:

- **Không có dòng `version:`.** File Compose kiểu cũ bắt đầu bằng `version: "3.8"`. Compose hiện nay (Compose Specification, lệnh `docker compose` có dấu cách) bỏ qua dòng đó và in cảnh báo rằng nó đã lỗi thời. Tên file khuyến nghị là `compose.yaml`; `docker-compose.yml` vẫn được nhận.
- **`services`**: mỗi service thành một (hoặc nhiều) container, tên service là tên DNS trong mạng (mục 8.2).
- **`build: .` và `image:`**: service `app` build từ mã của bạn; `db`, `redis` dùng image có sẵn.
- **`environment` của `app`**: Spring Boot tự ánh xạ biến môi trường vào thuộc tính theo quy tắc "relaxed binding": `SPRING_DATASOURCE_URL` thành `spring.datasource.url` (chữ hoa, `_` thay cho `.`). Bạn không phải sửa `application.yaml` cho từng môi trường. `TICKETHUB_HOLD_TTL` là cấu hình riêng của TicketHub (xem [G6.03](03-moi-truong-12factor.md)).
- **`depends_on` với `condition: service_healthy`**: chỉ khởi động `app` khi healthcheck của `db` báo khỏe. Không có điều kiện này, Compose chỉ đợi container `db` **được khởi động**, chứ không đợi PostgreSQL **sẵn sàng nhận kết nối** (lần đầu mất vài giây để khởi tạo). App lên trước, kết nối thất bại, và thoát.
- **`healthcheck`**: `pg_isready` là công cụ đi kèm PostgreSQL, trả mã 0 khi server nhận kết nối. `CMD-SHELL` nghĩa là chạy qua shell. Docker chạy nó mỗi 5 giây; 10 lần liên tiếp thất bại thì đánh dấu `unhealthy`.
- **`volumes: pgdata`**: dữ liệu DB sống qua `docker compose down` và `up`.

> 💬 **Nói thật về `depends_on`:** nó chỉ giúp lúc **khởi động cùng lúc**. Nếu DB khởi động lại giữa chừng, app vẫn phải tự kết nối lại (connection pool như HikariCP làm việc này). Ở production không có Compose; nền tảng chạy app ([G6.04](04-cloud.md), [G6.05](05-kubernetes-terraform.md)) dùng readiness probe ([G7.03](../gd7-giam-sat/03-health-alerting.md)). Đừng coi `depends_on` là cơ chế chịu lỗi.

### 9.3. Vòng đời

```bash
docker compose up -d --build      # build image app (nếu cần), tạo mạng, volume, chạy cả 3 service
docker compose ps                 # trạng thái, có cột health
docker compose logs -f app        # log của app
docker compose exec db psql -U tickethub   # vào DB
docker compose down               # dừng và XÓA container, mạng; GIỮ volume
docker compose down -v            # ...và xóa luôn volume: MẤT DỮ LIỆU DB
```

Trải nghiệm cho người mới vào nhóm: `git clone`, `docker compose up -d`, mở `http://localhost:8080/actuator/health`. Hết.

### 9.4. Compose ở đâu trong lộ trình

| Mốc | Dùng Compose để |
|---|---|
| M3 | Chạy PostgreSQL và Redis ở máy dev; app vẫn chạy bằng IDE (`./mvnw spring-boot:run`) để debug dễ |
| M4 | Không dùng cho test: integration test dùng **Testcontainers**, tự bật container trong code test ([G5.03](../gd5-kiem-thu/03-integration-test.md)) |
| M5 | Chạy cả app trong container ở máy dev; có thể dùng Compose để chạy staging trên **một** VM ([G6.02](02-ci-cd.md)) |
| M6 | Thêm RabbitMQ, Prometheus, Grafana vào Compose |

Compose **không** phải công cụ cho production nhiều máy: nó không tự dời container khi máy chết, không cân bằng tải giữa nhiều máy. Đó là việc của Kubernetes hoặc dịch vụ container của cloud ([G6.05](05-kubernetes-terraform.md)).

---

## 10. Luyện tập

Cần Docker Desktop (Windows/macOS) hoặc Docker Engine (Linux). Làm trong một thư mục nháp, **không** trong repo TicketHub (trừ Bài 6, chỉ đọc).

### Bài 1: nhìn thấy namespace và cgroup

```bash
docker run --rm alpine ps
docker run --rm alpine hostname
docker run --rm --memory=64m alpine cat /sys/fs/cgroup/memory.max
```

Kết quả mong đợi: `ps` chỉ có một dòng PID 1; `hostname` là một chuỗi hex ngắn (mã container); dòng cuối in `67108864` (64 × 1024 × 1024) nếu máy dùng cgroup v2 (Docker Desktop hiện nay dùng v2). Nếu file không tồn tại, máy bạn đang ở cgroup v1, giới hạn nằm ở `/sys/fs/cgroup/memory/memory.limit_in_bytes`.

### Bài 2: JVM đọc giới hạn bộ nhớ

```bash
docker run --rm --memory=512m eclipse-temurin:25-jre \
  java -XX:+PrintFlagsFinal -version | grep -w MaxHeapSize
docker run --rm --memory=512m eclipse-temurin:25-jre \
  java -XX:MaxRAMPercentage=75 -XX:+PrintFlagsFinal -version | grep -w MaxHeapSize
```

Kết quả mong đợi: `134217728` (128 MB) rồi `402653184` (384 MB), khớp bảng mục 7.3.

### Bài 3: layer cache

Tạo một project Spring Boot nhỏ (start.spring.io, Java 25, Maven, dependency "Spring Web"), chép Dockerfile mục 5 và `.dockerignore` mục 5.5 vào. Rồi:

1. `docker build --progress=plain -t th-lab:1 .` và ghi lại thời gian của bước `dependency:go-offline`.
2. Sửa một chuỗi trong file Java, build lại. Đếm các dòng `CACHED`.
3. Thêm dependency "Actuator" vào `pom.xml`, build lại.
4. Đổi Dockerfile thành "cách tệ" ở mục 6.2, lặp lại bước 2.

Kết quả mong đợi: bước 2 thấy `go-offline` là `CACHED` và build xong trong khoảng thời gian của riêng bước `package`. Bước 3 thấy `go-offline` chạy lại. Bước 4 thấy `go-offline` chạy lại dù chỉ sửa code.

### Bài 4: volume

```bash
docker run -d --name lab-db -e POSTGRES_PASSWORD=x postgres:17-alpine
docker exec lab-db psql -U postgres -c "CREATE TABLE seat(code text); INSERT INTO seat VALUES ('A1');"
docker rm -f lab-db
docker run -d --name lab-db -e POSTGRES_PASSWORD=x postgres:17-alpine
docker exec lab-db psql -U postgres -c "SELECT * FROM seat;"
```

Dự đoán trước khi chạy: lệnh cuối ra gì? Rồi sửa để bảng sống sót qua `docker rm -f`.

> Gợi ý: nếu `psql` báo lỗi kết nối, PostgreSQL chưa khởi tạo xong; đợi vài giây rồi chạy lại. Chính vì chuyện này mà Compose cần `healthcheck`.

### Bài 5: tắt êm

Với image ở Bài 3, chạy `docker run -d --name g th-lab:1`, rồi đo `time docker stop g`. Sau đó đổi `ENTRYPOINT` sang shell form, build lại, đo lại.

Kết quả mong đợi: exec form dừng trong vài giây hoặc ít hơn, log có dòng của Spring Boot báo đang tắt êm (graceful shutdown). Shell form mất khoảng **10 giây** (hết thời gian chờ rồi bị SIGKILL), `docker ps -a` hiện mã thoát 137.

### Bài 6: bắt lỗi Dockerfile

Tìm **ít nhất 7** vấn đề trong Dockerfile sau (đề bài viết cho TicketHub M5):

```dockerfile
FROM eclipse-temurin:latest
COPY . /app
WORKDIR /app
RUN ./mvnw package
ENV SPRING_DATASOURCE_PASSWORD=Prod#2027
RUN rm -rf ~/.m2
EXPOSE 8080
ENTRYPOINT java -jar target/tickethub-0.5.0-SNAPSHOT.jar
```

<details>
<summary>💡 Gợi ý</summary>

Đi qua theo các mục: tag (3.2), thứ tự cache (6), multi-stage (5), test trong build (5.3), secret (7.5), xóa file ở layer sau (3.3), user (7.2), ENTRYPOINT (7.4), tên file jar cứng, bộ nhớ JVM (7.3).

</details>

<details>
<summary>🔑 Lời giải Bài 4 và Bài 6</summary>

**Bài 4.** Lệnh cuối báo `relation "seat" does not exist`: bảng nằm trong layer ghi được của container cũ, đã bị xóa cùng container. Sửa bằng named volume ở **cả hai** lệnh `run`:

```bash
docker run -d --name lab-db -e POSTGRES_PASSWORD=x \
  -v lab-pgdata:/var/lib/postgresql/data postgres:17-alpine
```

Dọn dẹp: `docker rm -f lab-db && docker volume rm lab-pgdata`.

**Bài 6.**

| # | Vấn đề | Hậu quả | Sửa |
|---|---|---|---|
| 1 | `eclipse-temurin:latest` | Không biết là Java bao nhiêu; một ngày `latest` nhảy sang bản Java mới và build đổi hành vi | Tag rõ phiên bản: `25-jdk` / `25-jre` |
| 2 | Một giai đoạn, image JDK | Image cuối chứa JDK, Maven, mã nguồn, `target/` | Multi-stage, chạy bằng JRE |
| 3 | `COPY . /app` đầu tiên | Sửa bất kỳ file nào là tải lại toàn bộ dependency | Chép `mvnw`, `.mvn/`, `pom.xml` trước, `go-offline`, rồi mới `src/` |
| 4 | `./mvnw package` chạy cả test | Build image chậm; test đã chạy ở CI | `-DskipTests` (test là việc của CI) |
| 5 | `ENV ...PASSWORD=Prod#2027` | Mật khẩu production nằm trong image, ai pull được cũng đọc được | Truyền lúc chạy từ secret manager |
| 6 | `RUN rm -rf ~/.m2` ở layer riêng | Không làm image nhỏ đi (whiteout) | Multi-stage, giai đoạn chạy không bao giờ có `~/.m2` |
| 7 | Không có `USER` | Chạy bằng root | `useradd` + `USER app` |
| 8 | ENTRYPOINT shell form | Không nhận SIGTERM, không tắt êm, `docker stop` mất 10 giây | Exec form `["java", ...]` |
| 9 | Tên jar có số phiên bản cứng | Đổi version trong `pom.xml` là Dockerfile hỏng | `cp target/*.jar app.jar` ở giai đoạn build |
| 10 | Không có `.dockerignore` (ngầm hiểu) | `COPY .` kéo theo `.git`, `.env`, `target/` | Thêm `.dockerignore` |
| 11 | Không có `-XX:MaxRAMPercentage` | Heap chỉ được 25% RAM của container | Thêm cờ, khởi đầu với 75 |

</details>

---

## 11. Áp dụng vào TicketHub (M5)

Mốc **M5** trong [SWE Roadmap](../../SWE-Roadmap.md): "Docker hóa, CI/CD, deploy staging lên cloud"; đầu ra của GĐ6: "mỗi lần merge vào `main` là TicketHub tự động lên staging". Bài này lo phần **Docker hóa**; [G6.02](02-ci-cd.md) lo pipeline; [G6.03](03-moi-truong-12factor.md) lo cấu hình theo môi trường.

Mình đi qua các **quyết định thiết kế**. Bạn tự viết `Dockerfile`, `.dockerignore`, `compose.yaml` theo các quyết định đó.

### 11.1. Quyết định 1: build jar ở đâu?

| Phương án | Ưu | Nhược |
|---|---|---|
| **A. Multi-stage: Dockerfile tự build jar** (mục 5) | Một lệnh `docker build` từ mã nguồn là ra image, ở máy ai cũng như nhau; không cần JDK trên máy build | Build trong Docker chậm hơn nếu không cấu hình cache; jar trong image là jar build **lại**, không phải đúng jar mà job test của CI vừa test |
| B. CI chạy `./mvnw package`, Dockerfile chỉ `COPY target/*.jar` | Jar trong image **chính là** jar đã test | Image phụ thuộc vào việc build jar trước ở ngoài; ở máy dev phải nhớ chạy Maven trước |

Chọn **A** cho M5, vì nó giữ máy dev và CI dùng **cùng một** công thức build. Nhược điểm "jar build lại" được giảm nhẹ vì cùng mã nguồn, cùng phiên bản dependency đã ghim trong `pom.xml`, và vì pipeline sẽ **chạy smoke test trên chính image** trước khi đẩy đi ([G6.02](02-ci-cd.md)). Điều kiện chung cho cả hai phương án: image được build **một lần** rồi dùng lại ở mọi môi trường. Ghi quyết định này vào một ADR (dùng mẫu `docs/adr/0000-template.md`).

### 11.2. Quyết định 2: image nền và phiên bản

- Build: `eclipse-temurin:25-jdk`; chạy: `eclipse-temurin:25-jre` (mục 7.1).
- Ghi **tag rõ ràng**, không dùng `latest`. Khi đã ổn định, cân nhắc ghim cả digest (`eclipse-temurin:25-jre@sha256:...`) và để Dependabot mở PR khi có bản vá. Đánh đổi: ghim digest thì build lặp lại được tuyệt đối, nhưng bạn phải chủ động cập nhật để nhận bản vá bảo mật.

### 11.3. Quyết định 3: image không chứa cấu hình môi trường

Image không biết nó đang ở dev, staging hay production. Mọi khác biệt đi vào qua biến môi trường lúc chạy. Trong `compose.yaml`, mật khẩu là `dev-only` và **chỉ** dùng ở máy dev. Lý do và cách làm chi tiết ở [G6.03](03-moi-truong-12factor.md).

### 11.4. Quyết định 4: chuẩn tối thiểu cho image (đưa vào Definition of Done của M5)

| # | Kiểm tra | Cách kiểm tra | Mong đợi |
|---|---|---|---|
| 1 | Không chạy bằng root | `docker run --rm --entrypoint id tickethub:dev` | `uid=10001(app)` |
| 2 | Không có JDK, Maven, mã nguồn trong image cuối | `docker run --rm --entrypoint sh tickethub:dev -c 'command -v javac mvn; ls /app'` | Không in ra đường dẫn `javac`/`mvn`; `/app` chỉ có `app.jar` |
| 3 | Khởi động chỉ bằng biến môi trường | `docker compose up -d`, gọi `/actuator/health` | `{"status":"UP"}` |
| 4 | Tắt êm | `time docker stop` | Dưới 10 giây, log có dòng graceful shutdown, mã thoát không phải 137 |
| 5 | Sửa code không tải lại dependency | Build lại với `--progress=plain` | `go-offline` là `CACHED` |
| 6 | Không có secret | `docker history --no-trunc` và `docker inspect` | Không thấy mật khẩu, token |
| 7 | Build context gọn | Dòng `transferring context` trong log build | Vài trăm KB, không phải hàng chục MB |

### 11.5. Ghi chú cho PR

```markdown
### Docker hóa TicketHub (M5)
- Dockerfile multi-stage: build bằng eclipse-temurin:25-jdk, chạy bằng 25-jre, user app (uid 10001).
- Thứ tự layer: pom/mvnw → go-offline → src → package; sửa code không tải lại dependency.
- ENTRYPOINT exec form để nhận SIGTERM (Spring Boot tắt êm); MaxRAMPercentage=75.
- compose.yaml chỉ cho máy dev: app + postgres:17 + redis:7, healthcheck cho db.
- Đã kiểm tra: bảng 11.4 mục 1–7.
- Đã cân nhắc: COPY jar từ CI (phương án B) → ADR-000x.
```

### 11.6. Lời giải tham khảo

Chỉ mở khi đã tự viết xong và đã chạy được bảng 11.4.

<details>
<summary>🔑 Dockerfile có cache mount, dành cho bản "nâng cao"</summary>

```dockerfile
# syntax=docker/dockerfile:1

FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw --batch-mode --no-transfer-progress dependency:go-offline
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw --batch-mode --no-transfer-progress -DskipTests package \
 && cp target/*.jar app.jar

FROM eclipse-temurin:25-jre
RUN groupadd --system app && useradd --system --gid app --uid 10001 app
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
```

Khác với mục 5: `~/.m2` không nằm trong layer nào, nên khi sửa `pom.xml` chỉ thư viện mới được tải. Với cache mount, layer `go-offline` gần như rỗng; giữ nó chủ yếu để "làm nóng" cache khi chỉ `pom.xml` đổi. Bạn có thể bỏ dòng đó nếu thấy thừa.

</details>

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Nghĩ container là "máy ảo nhẹ" | Container là process chung kernel; cô lập yếu hơn VM (mục 2) | Coi container là ranh giới đóng gói, không phải ranh giới bảo mật tuyệt đối |
| `COPY . .` ở đầu Dockerfile | Mọi thay đổi làm trượt cache, tải lại dependency (mục 6.2) | Chép file khai báo dependency trước, mã nguồn sau |
| Image một giai đoạn dùng JDK | Image to, chứa công cụ không cần khi chạy | Multi-stage, chạy bằng JRE |
| `RUN rm` để giảm kích thước | Chỉ tạo whiteout, layer cũ vẫn còn (mục 3.3) | Đừng đưa file vào; multi-stage; hoặc tạo và xóa trong **cùng một** `RUN` |
| Secret trong `ENV`, `ARG`, `COPY` | Nằm vĩnh viễn trong image | Biến môi trường lúc chạy; `--mount=type=secret` lúc build |
| Dùng tag `latest` | Không biết đang chạy gì, không rollback được | Tag theo phiên bản hoặc SHA commit; digest khi deploy |
| Gọi `localhost:5432` từ container app | `localhost` là chính container (mục 8.2) | Gọi bằng tên service: `db:5432` |
| Nghĩ `EXPOSE` mở cổng | `EXPOSE` chỉ là tài liệu | `-p host:container` hoặc `ports:` trong Compose |
| ENTRYPOINT shell form | Shell là PID 1, không chuyển SIGTERM (mục 7.4) | Exec form; script thì `exec java ...` |
| Chạy bằng root | Một lỗ hổng là kẻ tấn công có root trong container | `USER` không phải root |
| Không đặt `MaxRAMPercentage` | Heap chỉ 25% RAM được cấp | `-XX:MaxRAMPercentage=75`, đo rồi chỉnh |
| `docker compose down -v` "cho sạch" | Xóa luôn volume, mất dữ liệu DB dev | `down` không có `-v`, trừ khi cố ý làm lại từ đầu |
| `depends_on` không có `condition` | Chỉ đợi container khởi động, không đợi DB sẵn sàng | `condition: service_healthy` + `healthcheck`; app vẫn phải tự kết nối lại |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Container khác máy ảo thế nào? Khi nào bạn vẫn chọn máy ảo?</summary>

Máy ảo ảo hóa phần cứng, mỗi VM có kernel riêng. Container là process trên kernel chung, được cô lập bằng namespaces (cái nó thấy) và giới hạn bằng cgroups (cái nó dùng). Container nhẹ và khởi động nhanh hơn nhiều, nhưng cô lập yếu hơn vì chung kernel. Chọn VM khi cần ranh giới bảo mật mạnh (chạy mã không tin cậy, nhiều tổ chức dùng chung máy), cần kernel khác hoặc hệ điều hành khác. Thực tế hai thứ thường đi cùng nhau: container chạy **bên trong** VM của cloud.

</details>

<details>
<summary><b>Q2.</b> Layer của image là gì? Vì sao `RUN rm -rf /tmp/big` ở dòng riêng không làm image nhỏ đi?</summary>

Mỗi lệnh `RUN`/`COPY`/`ADD` tạo một layer chỉ đọc, là tập thay đổi trên hệ thống file, định danh bằng mã băm nội dung. Union filesystem (overlayfs) ghép các layer thành một cây thư mục. Xóa một file thuộc layer dưới chỉ tạo một whiteout ở layer trên để che đi; dữ liệu của layer dưới vẫn nằm trong image. Muốn image nhỏ thì tạo và xóa trong cùng một `RUN`, hoặc dùng multi-stage build để giai đoạn cuối không bao giờ chứa file đó.

</details>

<details>
<summary><b>Q3.</b> Bạn tối ưu thời gian build image cho một ứng dụng Java thế nào?</summary>

(1) Sắp xếp layer: chép `pom.xml` và wrapper, tải dependency, rồi mới chép `src/`. (2) `.dockerignore` để context nhỏ và không trượt cache vì file không liên quan. (3) BuildKit cache mount cho `~/.m2`. (4) Trong CI, lưu cache layer của BuildKit ra ngoài (registry hoặc cache của GitHub Actions). (5) Không chạy test trong `docker build` nếu CI đã chạy. (6) Với Spring Boot, tách jar thành layer (`-Djarmode=tools extract --layers`) để layer thư viện ít đổi được dùng lại khi đẩy và kéo image.

</details>

<details>
<summary><b>Q4.</b> Container của bạn bị dừng với mã 137. Nghĩa là gì?</summary>

137 = 128 + 9, process bị SIGKILL. Hai nguyên nhân phổ biến: bị OOM killer của kernel giết vì vượt giới hạn bộ nhớ của cgroup (`docker inspect` cho thấy `OOMKilled: true`), hoặc không tự thoát trong thời gian chờ sau SIGTERM nên bị kill (thường do ENTRYPOINT shell form làm app không nhận SIGTERM, hoặc tắt quá chậm). Với JVM: kiểm tra `MaxRAMPercentage`, bộ nhớ ngoài heap, và giới hạn `--memory`.

</details>

<details>
<summary><b>Q5.</b> Vì sao không nên chạy container bằng root? Đã có namespace rồi mà?</summary>

Namespace giảm rủi ro nhưng root trong container vẫn là uid 0 trên cùng kernel (trừ khi bật user namespace remapping, mặc định không bật). Kết hợp với lỗ hổng kernel, capability thừa, hoặc mount nhạy cảm (như `docker.sock`), kẻ chiếm được app có thể leo ra máy chủ. User không phải root là lớp phòng thủ chiều sâu rẻ nhất: hai dòng trong Dockerfile. Nhiều nền tảng (Kubernetes với `runAsNonRoot`) còn có thể cấu hình để từ chối chạy image bằng root.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- Container = **process** Linux bình thường + **namespaces** (thấy gì) + **cgroups** (dùng bao nhiêu). Chung kernel nên nhẹ, nhưng cô lập yếu hơn VM.
- Image = chồng **layer** chỉ đọc định danh bằng mã băm, ghép bằng **union filesystem**; container thêm một layer ghi được, mất khi xóa container.
- Xóa file ở layer sau **không** làm image nhỏ đi và **không** xóa được secret khỏi image.
- Dockerfile tốt: **multi-stage** (JDK để build, JRE để chạy), **thứ tự layer** từ ít đổi đến nhiều đổi, `USER` không phải root, ENTRYPOINT **exec form**, `MaxRAMPercentage`, `.dockerignore`.
- Cache: một layer trượt thì mọi layer sau cũng build lại; `RUN` được cache theo **chuỗi lệnh**, `COPY` theo **nội dung file**.
- Mạng: trong container `localhost` là chính nó; gọi nhau bằng **tên service**. Dữ liệu cần giữ thì dùng **volume**.
- Compose: cả hệ thống dev trong một file, `healthcheck` + `depends_on: condition: service_healthy`. Không phải công cụ production nhiều máy.

### 14.2. Flashcard (che cột phải)

| Hỏi | Đáp |
|---|---|
| Hai tính năng kernel làm nên container? | Namespaces và cgroups |
| `EXPOSE 8080` có mở cổng ra máy chủ không? | Không, chỉ là tài liệu; cần `-p` |
| Lệnh nào trong Dockerfile tạo layer có nội dung? | `RUN`, `COPY`, `ADD` |
| `RUN apt-get update` được cache theo gì? | Theo chuỗi lệnh, không theo nội dung kho gói |
| Mã thoát 137 nghĩa là? | Bị SIGKILL (128 + 9), thường là OOM |
| `MaxRAMPercentage` mặc định? | 25% |
| `docker stop` đợi bao lâu trước SIGKILL? | 10 giây (mặc định) |
| Tag khác digest thế nào? | Tag là nhãn dời được; digest là mã băm cố định của một image |
| `docker compose down -v` làm gì thêm? | Xóa volume, mất dữ liệu |
| Vì sao exec form? | Để app là PID 1 và nhận SIGTERM, tắt êm |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người chưa học lập trình: **"Vì sao sửa một dòng code thì build image chỉ mất 20 giây, còn sửa `pom.xml` thì mất 2 phút?"** Nếu bạn kể được chuyện "chồng tấm phim trong suốt" và "tấm nào đổi thì mọi tấm phía trên phải vẽ lại", bạn đã hiểu cache theo layer.

### 14.4. Luyện thêm

- Play with Docker (labs.play-with-docker.com): môi trường Docker miễn phí trên trình duyệt, khi máy bạn chưa cài được Docker.
- Đọc Dockerfile của image `eclipse-temurin` và `postgres` (link từ trang Docker Hub của chúng): xem người viết image chính thức xử lý user, entrypoint, volume thế nào.

## Đọc thêm

- Tài liệu Docker, mục "Dockerfile reference" và "Building best practices" (docs.docker.com): tra cứu chính xác từng lệnh, cache, multi-stage.
- Tài liệu Docker, mục "Compose file reference": `depends_on`, `healthcheck`, `volumes`.
- Spring Boot Reference, mục "Container Images" (Efficient Container Images, Dockerfiles): tách layer cho fat jar.
- Spring Boot Reference, mục "Graceful Shutdown".
- *Docker Deep Dive* (Nigel Poulton): giải thích image, layer, container dễ đọc cho người mới.
- Trang `man` của Linux: `namespaces(7)`, `cgroups(7)`: cho ai muốn biết bên dưới Docker thật sự gọi gì.
