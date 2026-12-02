# G6.03 — Môi trường dev/staging/production và The Twelve-Factor App

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M5) · phần cấu hình qua biến môi trường dùng được ngay từ M0 |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–1,5 giờ · Áp dụng M5: 1 buổi |
| **Cần biết trước** | [G6.01 Docker](01-docker.md) (image, container, Compose) · [G6.02 CI/CD](02-ci-cd.md) (environment, build một lần) · [G3.02 Dependency injection](../gd3-thiet-ke/02-dependency-injection.md) (composition root) |
| **Dùng cho** | **M5** cấu hình staging/production (chính) · SEAT-03 giá trị TTL mặc định · M3 Spring Boot `application.yaml` · M7 quản lý secret · M8 chạy nhiều instance |
| **Roadmap** | GĐ6 — Quản lý môi trường: dev / staging / production; 12-Factor App |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** vì sao cùng một image phải chạy được ở mọi môi trường, và phân biệt cái gì là **cấu hình** (khác nhau giữa các lần deploy) với cái gì là **code**.
2. **Nêu và áp dụng** 12 yếu tố của The Twelve-Factor App, mỗi yếu tố bằng một ví dụ TicketHub và một ví dụ vi phạm.
3. **Viết** lớp cấu hình có kiểu, đọc từ biến môi trường, **fail fast** khi sai, và test được mà không đụng tới biến môi trường thật.
4. **Dự đoán** giá trị cuối cùng của một thuộc tính Spring Boot khi nó được đặt ở nhiều nơi (file, biến môi trường, tham số dòng lệnh).
5. **Đánh giá** độ giống nhau giữa dev, staging và production (dev/prod parity), và chỉ ra khác biệt nào chấp nhận được, khác biệt nào nguy hiểm.
6. **Phân loại** cấu hình thường và secret, và chọn nơi lưu phù hợp cho từng môi trường.

## Bản đồ bài học

```
 1. Bài toán: cấu hình viết cứng ──► 2. Bốn môi trường ──► 3. 12 yếu tố, từng cái một
                                                                   │
 6. Secret: cấu hình đặc biệt ◄── 5. Cấu hình có kiểu, fail fast ◄── 4. Bên trong: Spring Boot đọc cấu hình
       │
       ▼
 7. Dev/prod parity ──► 8. Feature flag ──► 9. Luyện tập ──► 10. Áp dụng M5
                                                                  │
                      13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm ◄┘
```

> 💬 **Về độ chắc chắn:** các đoạn Java thuần trong bài đã chạy thật (JDK 21). Hành vi Spring Boot ở mục 4 và 5 (ánh xạ tên biến môi trường, thứ tự ưu tiên, thông báo lỗi khi cấu hình sai) đã kiểm chứng bằng một ứng dụng Spring Boot 4.1.3 tối giản. Thông báo lỗi chép nguyên văn từ lần chạy đó.

---

## 1. Bài toán: một dòng cấu hình viết cứng

### 1.1. Tình huống

M3, TicketHub vừa thành REST API. File `src/main/resources/application.yaml` trông như sau:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/tickethub
    username: tickethub
    password: tickethub123
tickethub:
  hold-ttl: 10m
```

Và đâu đó trong code:

```java
if (System.getenv("APP_ENV").equals("prod")) {
  paymentUrl = "https://api.payment.example/v2";
} else {
  paymentUrl = "https://sandbox.payment.example/v2";
}
```

Tới M5 cần chạy ở staging và production. Lần lượt chuyện xảy ra:

1. **Muốn đổi DB thì phải build lại.** URL nằm trong file đóng gói **bên trong** jar. Image staging và image production phải là hai lần build khác nhau, vi phạm ngay nguyên tắc "build một lần" của [G6.02](02-ci-cd.md).
2. **Mật khẩu nằm trong git.** `tickethub123` có trong lịch sử commit. Xóa ở commit sau cũng vô ích: ai clone repo cũng xem lại được commit cũ. Nếu repo public, coi như mật khẩu đã lộ.
3. **Buổi mở bán Rock Night muốn giảm TTL giữ ghế xuống 5 phút** để ghế quay vòng nhanh hơn. Phải sửa code, mở PR, chờ CI, deploy. Mất nửa ngày cho một con số.
4. **Một người thêm môi trường `staging`**, quên sửa câu `if`: `APP_ENV=staging` rơi vào nhánh `else`, staging gọi sandbox. Đúng ý. Nhưng một ngày ai đó đặt `APP_ENV=production` (thay vì `prod`): production cũng gọi sandbox, khách thanh toán mà tiền không đi đâu cả.
5. **Ở máy dev, chưa ai đặt `APP_ENV`**: `System.getenv` trả `null`, gọi `.equals` ném `NullPointerException` lúc khởi động.

### 1.2. Ví dụ đời thường: điện thoại và SIM

Một nhà máy sản xuất hàng triệu chiếc điện thoại **giống hệt nhau**. Không ai khắc số điện thoại lên vỏ máy. Số thuê bao, nhà mạng, gói cước nằm trong **SIM**, thứ cắm vào **lúc dùng**. Đổi nhà mạng thì đổi SIM, không phải mua máy mới.

- **Điện thoại** = image (code đã build): giống hệt nhau ở mọi môi trường.
- **SIM** = cấu hình: URL database, mật khẩu, TTL, mức log. Cắm vào lúc chạy.
- **Khắc số lên vỏ** = viết cứng cấu hình vào code hoặc vào file trong jar.

### 1.3. Định nghĩa

**Cấu hình (config)** là mọi thứ **có thể khác nhau giữa các lần deploy** của cùng một ứng dụng: địa chỉ và mật khẩu của các dịch vụ đi kèm, thông tin đăng nhập dịch vụ bên ngoài, giá trị tinh chỉnh theo từng nơi (TTL, mức log, số kết nối tối đa).

Những thứ **không** phải cấu hình theo nghĩa này, dù có thể nằm trong file `.yaml`: cách nối các bean với nhau, đường dẫn URL của API, quy tắc nghiệp vụ không đổi theo môi trường. Chúng giống nhau ở mọi nơi, nên chúng là **code**.

Phép thử của 12-Factor: **"Có thể công khai mã nguồn ngay bây giờ mà không lộ thông tin đăng nhập nào không?"** Nếu không, cấu hình đang lẫn trong code.

---

## 2. Bốn môi trường

| Môi trường | Ai dùng | Mục đích | Dữ liệu | TicketHub chạy thế nào |
|---|---|---|---|---|
| **local / dev** | Từng lập trình viên | Viết code, chạy thử, debug | Giả, tạo bằng script | IDE + Compose (PostgreSQL, Redis) ([G6.01](01-docker.md)) |
| **CI** | Pipeline | Test tự động, smoke test image | Tạo mới rồi bỏ mỗi lần chạy | Testcontainers, `services:` của GitHub Actions ([G6.02](02-ci-cd.md)) |
| **staging** | Nhóm, người kiểm thử | Tổng duyệt trước production: smoke test, kiểm thử tay, đo tải | Giả hoặc đã ẩn danh, quy mô gần thật | VM + Compose, image theo digest |
| **production** | Khách hàng thật | Phục vụ người dùng | Thật, được bảo vệ | Như staging, cấu hình khác |

Ba nguyên tắc chạy xuyên suốt:

1. **Cùng một artifact** đi qua CI → staging → production ([G6.02](02-ci-cd.md)). Khác biệt chỉ nằm ở cấu hình.
2. **Càng gần production càng giống production**: cùng phiên bản PostgreSQL, cùng cách chạy (container), cấu hình chỉ khác giá trị (mục 7).
3. **Không dùng dữ liệu cá nhân thật ở dev và staging.** Email, số điện thoại, lịch sử mua vé của khách thật không được chép xuống môi trường mà nhiều người truy cập và ít được bảo vệ hơn. Cần dữ liệu giống thật thì tạo dữ liệu giả hoặc ẩn danh hóa ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

---

## 3. Mười hai yếu tố, từng cái một

**The Twelve-Factor App** là bộ nguyên tắc do các kỹ sư Heroku viết (khoảng năm 2011, tại 12factor.net), đúc kết từ việc vận hành rất nhiều ứng dụng trên cloud. Hơn mười năm sau, phần lớn vẫn là cách mặc định để xây ứng dụng chạy trong container. Mình chia 12 yếu tố thành 4 nhóm cho dễ nhớ.

```
 Mã nguồn và build          Cấu hình và dịch vụ      Lúc chạy                      Vận hành
 I    Codebase               III Config               VI   Processes                X   Dev/prod parity
 II   Dependencies           IV  Backing services     VII  Port binding             XI  Logs
 V    Build, release, run                             VIII Concurrency              XII Admin processes
                                                      IX   Disposability
```

Mỗi yếu tố dưới đây có: **nghĩa**, **TicketHub làm thế nào**, **một vi phạm** điển hình, và **cách kiểm tra nhanh**.

### 3.1. Nhóm mã nguồn và build

**I. Codebase: một codebase, theo dõi bằng git, nhiều lần deploy.**
- *TicketHub:* một repo `tickethub`; staging và production là hai lần deploy của **cùng** repo, khác commit (tạm thời) và khác cấu hình.
- *Vi phạm:* tách nhánh `production` sống lâu, sửa trực tiếp trên đó, dần dần khác hẳn `main`; hoặc copy thư mục code sang một repo "tickethub-prod".
- *Kiểm tra:* hỏi "production đang chạy commit nào của `main`?" và trả lời được ngay (nhờ tag `sha-...` ở G6.02).

**II. Dependencies: khai báo rõ ràng và cô lập.**
- *TicketHub:* mọi thư viện nằm trong `pom.xml` với phiên bản cụ thể; Maven Wrapper (`mvnw`, ghim Maven qua `.mvn/wrapper/maven-wrapper.properties`); `maven-enforcer-plugin` đòi JDK 25 và Maven 3.9 trở lên; image Docker mang theo đúng JRE.
- *Vi phạm:* app gọi `Runtime.exec("curl ...")` và ngầm cho rằng máy chạy có `curl`; hoặc README ghi "cài Maven bản nào cũng được".
- *Kiểm tra:* clone repo về một máy sạch chỉ có JDK (hoặc chỉ có Docker), một lệnh là build được.

**V. Build, release, run: tách bạch ba giai đoạn.**

```
 Build (CI)                 Release                              Run (máy chủ)
 commit 9f2c1e7 ──► image @sha256:ab12   +   cấu hình staging  ──► container chạy
                         (một lần)       +   cấu hình production ──► container chạy
```

- *Build* biến mã nguồn thành artifact. *Release* = artifact **+** cấu hình của một môi trường, có định danh (ví dụ "digest ab12 với cấu hình staging lúc 10:05"). *Run* chạy release đó.
- *TicketHub:* đúng hình trên với pipeline G6.02.
- *Vi phạm:* SSH vào production sửa một file `.class` hoặc sửa code nóng trong container. Thay đổi đó không đi qua build, không có trong git, mất khi container khởi động lại.
- *Kiểm tra:* mọi thay đổi trên production đều truy được về một digest và một phiên bản cấu hình.

### 3.2. Nhóm cấu hình và dịch vụ

**III. Config: lưu cấu hình trong môi trường.**
- *Nghĩa:* cấu hình (theo định nghĩa mục 1.3) tách hẳn khỏi code, đi vào ứng dụng qua **biến môi trường**. Biến môi trường dễ đổi giữa các lần deploy mà không đổi code, khó vô tình commit vào git, và mọi ngôn ngữ, mọi hệ điều hành đều đọc được.
- *TicketHub:* `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_PASSWORD`, `TICKETHUB_HOLD_TTL`... (mục 4, 5).
- *Vi phạm:* tình huống 1.1. Cả những biến thể "tinh vi" hơn: `application-prod.yaml` chứa mật khẩu production nằm trong repo, hoặc câu `if (env.equals("prod"))`.
- *Kiểm tra:* phép thử "công khai mã nguồn" ở mục 1.3.

Về câu `if (env.equals("prod"))`: 12-Factor khuyên **không** gom cấu hình thành các nhóm có tên ("dev", "staging", "prod") rồi để code hỏi "đang ở môi trường nào". Lý do: số môi trường sẽ tăng (staging-2, môi trường cho từng PR, môi trường demo cho khách...), và mỗi lần tăng lại phải sửa code. Hãy để mỗi giá trị là một biến độc lập: code không cần biết nó ở đâu, chỉ cần biết `payment.url` là gì.

> 💬 **Nói thật về Spring profile:** Spring Boot có cơ chế profile (`application-staging.yaml`, `spring.profiles.active=staging`). Dùng nó để **gom giá trị mặc định không bí mật** theo môi trường thì chấp nhận được và rất phổ biến. Đừng dùng nó để chứa secret, và đừng viết code rẽ nhánh theo tên profile. Ở TicketHub ta giữ đơn giản: một `application.yaml` với giá trị mặc định cho máy dev, mọi thứ khác qua biến môi trường.

**IV. Backing services: dịch vụ đi kèm là tài nguyên gắn vào.**
- *Nghĩa:* database, Redis, hàng đợi, dịch vụ gửi email, cổng thanh toán đều là "tài nguyên" được gắn vào qua một địa chỉ trong cấu hình. Code **không phân biệt** dịch vụ chạy trên máy bên cạnh hay dịch vụ thuê ngoài.
- *TicketHub:* đổi PostgreSQL trong Compose sang database được quản lý của cloud ([G6.04](04-cloud.md)) chỉ bằng cách đổi `SPRING_DATASOURCE_URL`. Không sửa một dòng code.
- *Vi phạm:* code gọi `new Jedis("localhost", 6379)`; hoặc có nhánh code riêng "nếu là Redis local thì...".
- *Kiểm tra:* thử trỏ app sang một bản DB khác (ví dụ khôi phục từ backup) chỉ bằng biến môi trường.

### 3.3. Nhóm lúc chạy

**VI. Processes: chạy như một hoặc nhiều tiến trình không trạng thái.**
- *Nghĩa:* tiến trình không giữ dữ liệu cần sống lâu trong RAM hoặc trên đĩa cục bộ. Mọi thứ cần giữ nằm ở backing service. RAM và đĩa cục bộ chỉ dùng làm bộ nhớ đệm cho **một** request.
- *TicketHub:* đây là điểm đổi lớn nhất giữa M0 và M3. Ở M0 (CLI, một tiến trình), heap các lượt giữ ghế nằm trong RAM là đúng ([G0.09](../gd0-nen-tang/09-heap.md)). Từ M3, lượt giữ chuyển vào **Redis có TTL**, booking vào PostgreSQL.
- *Vi phạm:* chạy 3 instance API sau load balancer, mỗi instance giữ hold trong `PriorityQueue` của riêng nó. Khách giữ ghế A1 trên instance 1; request xác nhận đi vào instance 2, nơi không biết hold đó tồn tại: xác nhận thất bại. Tệ hơn, khách khác giữ A1 trên instance 3 **cùng lúc**: ghế bị bán hai lần. Instance 1 khởi động lại: mất sạch mọi hold.
- *Kiểm tra:* tắt ngẫu nhiên một instance giữa chừng; người dùng không mất dữ liệu nào.

**VII. Port binding: ứng dụng tự mở cổng để phục vụ.**
- *Nghĩa:* ứng dụng tự chứa web server, tự lắng nghe trên một cổng, không cần ai "cài" nó vào một server bên ngoài.
- *TicketHub:* Spring Boot nhúng sẵn Tomcat trong fat jar, `java -jar app.jar` là lắng nghe cổng 8080 (đổi bằng `SERVER_PORT`). Ngược lại với cách cũ: đóng file `.war` rồi thả vào thư mục của một Tomcat cài sẵn trên máy chủ.
- *Vi phạm:* ứng dụng chỉ chạy được khi máy chủ có sẵn một web server đã cấu hình riêng.
- *Kiểm tra:* `docker run -p 8080:8080 image` là gọi được API.

**VIII. Concurrency: mở rộng bằng cách chạy thêm tiến trình.**
- *Nghĩa:* muốn chịu tải nhiều hơn thì chạy **thêm tiến trình** (scale ngang), không chỉ mua máy to hơn (scale dọc). Các loại việc khác nhau có thể là các loại tiến trình khác nhau: tiến trình web, tiến trình worker.
- *TicketHub:* M6 có worker gửi email qua hàng đợi; M8 chạy nhiều instance API cho flash sale ([G9.01](../gd9-system-design/01-scale.md)). Chỉ làm được nếu yếu tố VI đã đúng.
- *Vi phạm:* tiến trình tự sinh tiến trình con chạy nền và tự quản lý chúng; hoặc dùng `synchronized` trong JVM để chống bán trùng ghế (đúng với một tiến trình, vô dụng khi có hai).
- *Kiểm tra:* chạy 2 instance cùng lúc, mọi test chống bán trùng vẫn xanh.

**IX. Disposability: khởi động nhanh, tắt êm.**
- *Nghĩa:* tiến trình có thể bị bật hoặc tắt bất cứ lúc nào (deploy, scale, máy chết). Khởi động nhanh để thay thế được ngay; nhận SIGTERM thì ngừng nhận việc mới, làm xong việc dở, rồi thoát.
- *TicketHub:* ENTRYPOINT exec form để Java nhận SIGTERM, Spring Boot tắt êm mặc định ([G6.01](01-docker.md)). Việc dài (gửi email) đi qua hàng đợi, nên nếu worker chết giữa chừng thì tin nhắn được giao lại cho worker khác.
- *Vi phạm:* app mất 3 phút để khởi động vì nạp toàn bộ sơ đồ ghế của mọi sự kiện vào RAM; hoặc bị SIGKILL giữa lúc ghi booking.
- *Kiểm tra:* `docker stop` dừng dưới 10 giây, không có request nào bị cắt ngang.

### 3.4. Nhóm vận hành

**X. Dev/prod parity: giữ dev, staging, production giống nhau nhất có thể.** Quan trọng tới mức có mục riêng (mục 7).

**XI. Logs: coi log là dòng sự kiện.**
- *Nghĩa:* ứng dụng ghi log ra **stdout**, mỗi sự kiện một dòng, và không quan tâm log đi đâu. Việc thu gom, lưu trữ, tìm kiếm là của môi trường chạy (Docker, nền tảng cloud, hệ thống log tập trung).
- *TicketHub:* INF-07 thống nhất cách log; từ M6 log có cấu trúc dạng JSON ([G7.01](../gd7-giam-sat/01-logging.md)). Trong container, `docker logs` đọc chính stdout đó.
- *Vi phạm:* app tự ghi vào `/var/log/tickethub/app.log` và tự xoay vòng file. Trong container, file đó nằm ở layer ghi được (mất khi container bị xóa, [G6.01](01-docker.md)), làm đầy đĩa, và không ai thấy nếu không `exec` vào.
- *Kiểm tra:* `docker logs <container>` thấy đủ log.

**XII. Admin processes: tác vụ quản trị chạy như tiến trình một lần.**
- *Nghĩa:* migration database, script sửa dữ liệu, console điều tra... chạy **cùng code, cùng cấu hình, cùng image** với ứng dụng, như một tiến trình chạy xong thì thoát.
- *TicketHub:* migration Flyway đi cùng app (chạy lúc khởi động ở M5, hoặc job riêng dùng cùng image ở M8, [G6.02](02-ci-cd.md)). Script dọn hold rác: `docker run --rm <cùng image> <lệnh admin>` với cùng biến môi trường.
- *Vi phạm:* ai đó SSH vào máy DB production chạy tay một file `fix.sql` lưu trên laptop. Không có trong git, không review, không biết đã chạy ở môi trường nào.
- *Kiểm tra:* mọi thay đổi schema và dữ liệu đều nằm trong repo và có lịch sử chạy.

> ✅ **Tự kiểm tra 3:** Với mỗi tình huống, yếu tố nào bị vi phạm? (a) Ảnh đại diện khách hàng lưu ở thư mục `uploads/` trong container. (b) `pom.xml` dùng phiên bản `LATEST` cho một thư viện. (c) Script `cleanup-holds.py` chỉ có trên máy một thành viên. (d) Dev dùng H2, production dùng PostgreSQL.
> <details><summary>Đáp án</summary>(a) VI (Processes): dữ liệu cần sống lâu nằm trên đĩa cục bộ; mất khi container bị thay, và instance khác không thấy. Nên lưu vào object storage (G6.04). (b) II (Dependencies): phiên bản không cố định, hai lần build ra hai kết quả (cũng phá "build một lần" của G6.02). (c) XII (Admin processes) và I (Codebase): script không nằm trong repo, không chạy cùng image và cấu hình. (d) X (Dev/prod parity): khác loại backing service giữa dev và production.</details>

---

## 4. Bên trong: Spring Boot đọc cấu hình từ đâu

Từ M3, TicketHub dùng Spring Boot, nên bạn cần biết chính xác một thuộc tính như `tickethub.hold-ttl` lấy giá trị từ đâu khi nó được đặt ở nhiều chỗ.

### 4.1. Nhiều nguồn, một thứ tự ưu tiên

Spring Boot gom cấu hình từ nhiều **nguồn** (property source). Khi cùng một khóa xuất hiện ở nhiều nguồn, nguồn **ưu tiên cao hơn thắng**. Rút gọn những nguồn bạn hay gặp, từ cao xuống thấp:

| Ưu tiên | Nguồn | Ví dụ |
|---|---|---|
| Cao nhất | Tham số dòng lệnh | `java -jar app.jar --tickethub.hold-ttl=PT2M` |
| | Biến môi trường của hệ điều hành | `TICKETHUB_HOLD_TTL=3m` |
| | File cấu hình **bên ngoài** jar | `./config/application.yaml` cạnh file jar |
| Thấp nhất (trong nhóm này) | File cấu hình **bên trong** jar | `src/main/resources/application.yaml` |

(Danh sách đầy đủ dài hơn nhiều, xem mục "Externalized Configuration" của tài liệu Spring Boot.)

Đã chạy thử với `application.yaml` trong jar đặt `hold-ttl: 10m`:

| Lần chạy | Kết quả `holdTtl` | Vì sao |
|---|---|---|
| Không đặt gì thêm | `PT10M` | Lấy từ file trong jar |
| `TICKETHUB_HOLD_TTL=3m` | `PT3M` | Biến môi trường thắng file |
| `--tickethub.hold-ttl=PT2M` | `PT2M` | Tham số dòng lệnh thắng file |
| Cả `TICKETHUB_HOLD_TTL=3m` **và** `--tickethub.hold-ttl=PT2M` | `PT2M` | Tham số dòng lệnh thắng biến môi trường |

Hệ quả thiết kế: `application.yaml` trong jar giữ **giá trị mặc định an toàn cho máy dev**; môi trường nào cần khác thì **ghi đè** bằng biến môi trường. Không cần một file cho mỗi môi trường. (`PT3M` là cách `Duration` của Java in ra 3 phút theo chuẩn ISO-8601; Spring Boot nhận cả dạng ngắn `3m` lẫn dạng ISO `PT3M`.)

### 4.2. Tên biến môi trường ánh xạ thế nào

Biến môi trường trên Linux không chứa được dấu chấm một cách thuận tiện, và quy ước là viết hoa. Spring Boot dùng quy tắc "relaxed binding" để nối hai thế giới. Theo tài liệu: thay `.` bằng `_`, bỏ dấu `-`, viết hoa.

| Thuộc tính | Biến môi trường theo quy tắc | Dạng khác cũng chạy (đã thử) |
|---|---|---|
| `spring.datasource.url` | `SPRING_DATASOURCE_URL` | |
| `tickethub.hold-ttl` | `TICKETHUB_HOLDTTL` | `TICKETHUB_HOLD_TTL` |
| `tickethub.max-seats-per-hold` | `TICKETHUB_MAXSEATSPERHOLD` | `TICKETHUB_MAX_SEATS_PER_HOLD` |

Cả hai dạng ở cột phải đều được Spring Boot 4.1 nhận (đã chạy thử). TicketHub chọn **dạng có dấu gạch dưới** (`TICKETHUB_HOLD_TTL`) vì dễ đọc. Quan trọng hơn chọn dạng nào là **chọn một dạng và ghi vào tài liệu**, để không ai đặt cả hai với hai giá trị khác nhau.

### 4.3. Không phải Spring thì sao?

Ở M0, TicketHub là CLI thuần (picocli), không có Spring. Cơ chế vẫn y hệt, chỉ là bạn tự viết vài dòng: đọc `System.getenv()` **một lần** ở composition root (`TicketHubApp.main`), dựng đối tượng cấu hình, truyền vào các lớp cần qua constructor ([G3.02](../gd3-thiet-ke/02-dependency-injection.md)). Mục 5 viết đúng lớp đó.

Với SEAT-03, lệnh đã có tham số `--ttl 600`. Thứ tự ưu tiên hợp lý giống hệt Spring: **tham số dòng lệnh > biến môi trường `TICKETHUB_HOLD_TTL` > mặc định 10 phút**.

> ✅ **Tự kiểm tra 4:** Staging đặt `TICKETHUB_HOLD_TTL=5m`. Một đồng nghiệp debug bằng cách thêm `--tickethub.hold-ttl=PT30M` vào lệnh khởi động rồi quên xóa. Staging giữ ghế bao lâu? Làm sao phát hiện?
> <details><summary>Đáp án</summary>30 phút: tham số dòng lệnh thắng biến môi trường. Phát hiện bằng cách in ra cấu hình đang hiệu lực (không in secret) lúc khởi động, hoặc dùng endpoint <code>/actuator/configprops</code> của Spring Boot Actuator (cần bật và bảo vệ, vì nó lộ cấu hình). Bài học: mỗi môi trường nên chỉ có <b>một</b> chỗ đặt cấu hình, ghi lại trong tài liệu triển khai.</details>

---

## 5. Cấu hình có kiểu và fail fast

### 5.1. Vấn đề với `System.getenv` rải rác

```java
// Ở SeatService
Duration ttl = Duration.parse(System.getenv("TICKETHUB_HOLD_TTL"));
```

Ba vấn đề:
- **Lỗi nổ muộn.** Biến bị gõ sai thành `10` (thiếu `PT`): app khởi động bình thường, chạy êm cả buổi, rồi nổ `DateTimeParseException` ở **lượt giữ ghế đầu tiên** của buổi mở bán, lúc 20:00.
- **Không test được.** Test muốn thử TTL 3 phút thì phải đặt biến môi trường của cả tiến trình JVM, việc mà Java không cho làm một cách đàng hoàng.
- **Không biết app cần những gì.** Muốn biết danh sách cấu hình, phải grep `getenv` khắp code.

### 5.2. Cách đúng: một lớp cấu hình, đọc một lần, kiểm tra ngay

**Fail fast** nghĩa là: cấu hình sai thì **từ chối khởi động**, kèm thông báo chỉ rõ biến nào sai, giá trị gì, mong đợi gì. Container khởi động thất bại ngay trong pipeline (smoke test ở [G6.02](02-ci-cd.md) đỏ), thay vì âm thầm chạy rồi hỏng trước mặt khách.

Bản Java thuần cho M0 (đã chạy thật):

```java
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Cấu hình của TicketHub, đọc một lần ở composition root. */
record TicketHubConfig(Duration holdTtl, int maxSeatsPerHold) {

  static final Duration DEFAULT_HOLD_TTL = Duration.ofMinutes(10);
  static final int DEFAULT_MAX_SEATS = 6;

  /** Đọc từ biến môi trường; sai ở đâu thì gom hết lỗi rồi báo một lần. */
  static TicketHubConfig fromEnv(Map<String, String> env) {
    List<String> errors = new ArrayList<>();

    Duration ttl = DEFAULT_HOLD_TTL;
    String rawTtl = env.get("TICKETHUB_HOLD_TTL");
    if (rawTtl != null) {
      try {
        ttl = Duration.parse(rawTtl);
        if (ttl.isZero() || ttl.isNegative()) {
          errors.add("TICKETHUB_HOLD_TTL phải dương, nhận được: " + rawTtl);
        }
      } catch (DateTimeParseException e) {
        errors.add("TICKETHUB_HOLD_TTL phải theo ISO-8601 (ví dụ PT10M), nhận được: " + rawTtl);
      }
    }

    int maxSeats = DEFAULT_MAX_SEATS;
    String rawMax = env.get("TICKETHUB_MAX_SEATS_PER_HOLD");
    if (rawMax != null) {
      try {
        maxSeats = Integer.parseInt(rawMax.trim());
        if (maxSeats < 1 || maxSeats > 10) {
          errors.add("TICKETHUB_MAX_SEATS_PER_HOLD phải trong [1, 10], nhận được: " + rawMax);
        }
      } catch (NumberFormatException e) {
        errors.add("TICKETHUB_MAX_SEATS_PER_HOLD phải là số nguyên, nhận được: " + rawMax);
      }
    }

    if (!errors.isEmpty()) {
      throw new IllegalStateException(
          "Cấu hình không hợp lệ:\n  - " + String.join("\n  - ", errors));
    }
    return new TicketHubConfig(ttl, maxSeats);
  }
}
```

Bốn quyết định đáng để ý:

1. **Nhận `Map<String, String>`, không gọi `System.getenv()` bên trong.** Ở `main` gọi `TicketHubConfig.fromEnv(System.getenv())`; trong test truyền `Map.of("TICKETHUB_HOLD_TTL", "PT3M")`. Test không phụ thuộc máy chạy.
2. **Gom hết lỗi rồi báo một lần.** Nếu có ba biến sai, người vận hành sửa cả ba trong một lần, thay vì sửa một, khởi động, thấy lỗi thứ hai, sửa, khởi động...
3. **Có giá trị mặc định cho thứ không bí mật** (TTL, số ghế). **Không** có giá trị mặc định cho secret và địa chỉ production: thiếu là lỗi.
4. **Domain không biết lớp này tồn tại.** `Event` nhận `Duration ttl` hoặc `Instant expiresAt` như mọi tham số khác. Tầng domain không đọc biến môi trường, không biết có môi trường.

Kết quả chạy thật với năm bộ biến môi trường:

```
fromEnv(Map.of())
  → TicketHubConfig[holdTtl=PT10M, maxSeatsPerHold=6]
fromEnv(TICKETHUB_HOLD_TTL=PT3M)
  → TicketHubConfig[holdTtl=PT3M, maxSeatsPerHold=6]
fromEnv(TICKETHUB_HOLD_TTL=10)
  → Cấu hình không hợp lệ:
      - TICKETHUB_HOLD_TTL phải theo ISO-8601 (ví dụ PT10M), nhận được: 10
fromEnv(TICKETHUB_HOLD_TTL=PT0S, TICKETHUB_MAX_SEATS_PER_HOLD=abc)
  → Cấu hình không hợp lệ:
      - TICKETHUB_HOLD_TTL phải dương, nhận được: PT0S
      - TICKETHUB_MAX_SEATS_PER_HOLD phải là số nguyên, nhận được: abc
fromEnv(TICKETHUB_MAX_SEATS_PER_HOLD=" 4 ")
  → TicketHubConfig[holdTtl=PT10M, maxSeatsPerHold=4]
```

### 5.3. Bản Spring Boot cho M3–M5

Spring Boot làm sẵn phần đọc, chuyển kiểu và báo lỗi. Bạn chỉ khai báo:

```java
// Trích đoạn, cần Spring Boot + spring-boot-starter-validation
@Validated
@ConfigurationProperties(prefix = "tickethub")
record TicketHubProperties(
    @NotNull Duration holdTtl,
    @Min(1) @Max(10) int maxSeatsPerHold) {}
```

```yaml
# src/main/resources/application.yaml: mặc định cho máy dev, KHÔNG có secret
tickethub:
  hold-ttl: 10m
  max-seats-per-hold: 6
```

Và đăng ký bằng `@ConfigurationPropertiesScan` trên lớp `@SpringBootApplication`. Đã chạy thử với `TICKETHUB_MAX_SEATS_PER_HOLD=50`, ứng dụng từ chối khởi động (mã thoát 1) với thông báo:

```
***************************
APPLICATION FAILED TO START
***************************

Description:

Binding to target io.tickethub.TicketHubProperties failed:

    Property: tickethub.maxSeatsPerHold
    Value: "50"
    Origin: System Environment Property "TICKETHUB_MAX_SEATS_PER_HOLD"
    Reason: must be less than or equal to 10
```

Để ý dòng `Origin`: Spring cho biết giá trị sai **đến từ đâu** (biến môi trường nào). Với `TICKETHUB_HOLD_TTL=abc`, lý do là `'abc' is not a valid duration`. So với `@Value("${...}")` rải rác ở các lớp, `@ConfigurationProperties` cho bạn: một chỗ liệt kê mọi cấu hình, có kiểu, có kiểm tra, và test được bằng cách tạo record trực tiếp.

---

## 6. Secret: loại cấu hình cần bảo vệ

### 6.1. Phân loại

| Cấu hình thường | Secret |
|---|---|
| `TICKETHUB_HOLD_TTL`, `LOGGING_LEVEL_ROOT`, `SPRING_DATASOURCE_URL` (nếu không chứa mật khẩu), `SERVER_PORT` | `SPRING_DATASOURCE_PASSWORD`, `SPRING_DATA_REDIS_PASSWORD`, khóa ký JWT (M7), khóa API cổng thanh toán, khóa SSH deploy |
| Lộ ra không gây hại trực tiếp | Lộ ra là người khác **làm được việc nhân danh bạn** |
| Có thể có giá trị mặc định | **Không bao giờ** có giá trị mặc định thật trong code hay file đóng gói |
| In ra log lúc khởi động được (giúp debug) | Không bao giờ in ra |

Cẩn thận với giá trị "trộn": một URL dạng `amqp://user:matkhau@host` (M6, RabbitMQ) là **secret** vì chứa mật khẩu bên trong.

### 6.2. Secret đi từ đâu tới ứng dụng, theo môi trường

| Môi trường | Secret nằm ở | Đi vào app bằng |
|---|---|---|
| dev | File `.env` ở máy (đã có trong `.dockerignore`; **phải** nằm trong `.gitignore`), giá trị giả như `dev-only` | Compose đọc `.env` hoặc `environment:` |
| CI | Giá trị giả viết thẳng trong workflow (`ci-only`), vì DB chỉ sống vài phút | `env:` / `services:` của job |
| staging, production (M5) | File `app.env` chỉ nằm trên VM, quyền đọc chỉ cho user chạy Docker | `env_file:` trong Compose của máy chủ ([G6.02](02-ci-cd.md)) |
| production (M7 trở đi) | **Secret manager** của cloud | Nền tảng chạy container đưa vào lúc khởi động |

Hai quy ước giúp người mới không phải đoán:
- Commit một file **`.env.example`** liệt kê **tên** mọi biến cần có, với giá trị giả hoặc để trống, kèm chú thích. File `.env` thật thì không bao giờ commit.
- Pipeline ([G6.02](02-ci-cd.md)) chỉ giữ secret **của pipeline** (khóa SSH deploy, token registry). Secret **của ứng dụng** (mật khẩu DB) nằm ở nơi ứng dụng chạy, không đi qua GitHub. Như vậy người có quyền sửa workflow chưa chắc đọc được mật khẩu DB production.

### 6.3. Biến môi trường có an toàn tuyệt đối không?

Không. 12-Factor chọn biến môi trường vì nó **tốt hơn nhiều** so với secret trong code, nhưng biến môi trường vẫn có những đường rò: tiến trình con thừa hưởng toàn bộ biến môi trường của cha; `docker inspect` hiện biến môi trường của container cho ai có quyền với Docker; một trang lỗi hoặc endpoint debug in "toàn bộ cấu hình" có thể in cả mật khẩu. Vì vậy:

- Hạn chế ai có quyền vào máy chủ và vào Docker.
- Không bao giờ log toàn bộ `System.getenv()`.
- Endpoint cấu hình của Actuator (`/actuator/env`, `/actuator/configprops`) chỉ bật khi cần và phải được bảo vệ.
- Ở mức chặt hơn (M7), secret manager có thể đưa secret vào dưới dạng **file** chỉ đọc thay vì biến môi trường, có nhật ký ai đọc lúc nào, và có thể xoay vòng (đổi mật khẩu định kỳ) ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

---

## 7. Dev/prod parity: giống nhau tới đâu là đủ?

### 7.1. Ba khoảng cách

12-Factor chỉ ra ba khoảng cách giữa dev và production thường gặp ở các nhóm truyền thống:

| Khoảng cách | Truyền thống | 12-Factor | TicketHub |
|---|---|---|---|
| **Thời gian** | Code viết hôm nay, vài tuần sau mới lên production | Vài giờ, thậm chí vài phút | Merge là lên staging (G6.02); production sau một cú duyệt |
| **Con người** | Dev viết, đội vận hành deploy | Người viết code tham gia deploy và theo dõi production | Bạn viết, bạn deploy, bạn đọc log |
| **Công cụ** | Dev dùng SQLite/H2 trên Windows, production dùng PostgreSQL trên Linux | Dùng cùng loại công cụ ở mọi nơi | Dev, CI, staging, production đều PostgreSQL 17, Redis 7, chạy trong container Linux |

### 7.2. Vì sao "H2 ở dev cho nhẹ" là cái bẫy

H2 là database viết bằng Java, chạy trong bộ nhớ, rất tiện để thử nhanh. Nhưng nó **không phải** PostgreSQL: cú pháp SQL, kiểu dữ liệu, hàm, và đặc biệt **cách khóa và mức cô lập transaction** đều có thể khác. TicketHub M3 dựa vào khóa trong database để chống bán trùng ghế ([G4.07](../gd4-backend/07-locking-db.md)). Test chống bán trùng xanh trên H2 **không chứng minh** được gì về PostgreSQL. Lỗi sẽ lộ ra ở production, đúng lúc 100 người tranh ghế A1.

Trước đây người ta chấp nhận H2 vì chạy PostgreSQL ở máy dev rất phiền. Container xóa bỏ lý do đó: `docker compose up` có PostgreSQL thật trong vài giây, Testcontainers bật PostgreSQL thật cho từng lần test ([G5.03](../gd5-kiem-thu/03-integration-test.md)).

### 7.3. Khác biệt nào chấp nhận được?

Giống hệt nhau tuyệt đối thì đắt và không cần. Quy tắc: **khác về quy mô và giá trị thì được; khác về loại công nghệ và phiên bản thì không**.

| Khác biệt | Chấp nhận? | Lý do |
|---|---|---|
| Production 3 instance, staging 1 | ✅ | Quy mô. Nhưng phải test việc chạy nhiều instance ở **đâu đó** (M8) |
| DB staging nhỏ hơn, dữ liệu giả | ✅ | Quy mô, bảo vệ dữ liệu cá nhân |
| TTL giữ ghế staging 2 phút để test nhanh | ✅ | Giá trị cấu hình |
| PostgreSQL 15 ở staging, 17 ở production | ❌ | Phiên bản khác: tính năng, hiệu năng, cú pháp có thể khác |
| H2 ở dev | ❌ | Loại công nghệ khác (mục 7.2) |
| Production đặt sau reverse proxy HTTPS, staging gọi thẳng HTTP | ⚠️ | Lỗi liên quan header, cookie bảo mật, chuyển hướng chỉ lộ ở production. Nên cho staging đi qua proxy giống hệt |
| Dev chạy app bằng IDE, không trong container | ✅ có điều kiện | Tiện debug; bù lại bằng việc CI và staging luôn chạy image thật |

> ✅ **Tự kiểm tra 7:** Nhóm đề xuất staging dùng "Redis của máy dev" để tiết kiệm, còn production dùng Redis được quản lý của cloud, cùng phiên bản 7. Có vi phạm parity không?
> <details><summary>Đáp án</summary>Cùng loại, cùng phiên bản nên về mặt công nghệ chấp nhận được (yếu tố IV: đổi bằng cấu hình). Nhưng "Redis của máy dev" là chung đụng giữa hai môi trường: dữ liệu staging lẫn với dữ liệu dev, máy dev tắt là staging hỏng, và dịch vụ được quản lý thường có khác biệt vận hành (TLS, xác thực, giới hạn lệnh, cách failover). Tốt hơn: staging có Redis riêng, cấu hình (TLS, mật khẩu) giống production, chỉ nhỏ hơn.</details>

---

## 8. Feature flag: cấu hình bật tắt tính năng

Một loại cấu hình đặc biệt: **công tắc bật/tắt một tính năng** mà không cần deploy lại.

```java
if (flags.isEnabled("waitlist-auto-offer")) {
  waitlist.offerReleasedSeats(event);
}
```

- **Tách deploy khỏi release.** Code của tính năng hàng chờ (SEAT-07) có thể lên production từ tuần trước nhưng **tắt**. Bật lên đúng lúc mở bán, cho một phần người dùng trước. Có sự cố thì tắt ngay, không cần rollback.
- **Khác biến môi trường thế nào?** Biến môi trường chỉ đọc lúc khởi động, đổi là phải khởi động lại. Feature flag thường đọc lúc chạy từ một dịch vụ hoặc bảng trong DB, đổi có hiệu lực ngay, và có thể bật theo từng nhóm người dùng.
- **Có giá:** mỗi flag là một nhánh `if` phải test cả hai phía; flag cũ không ai xóa thành nợ kỹ thuật. Đặt hạn xóa ngay khi tạo flag.

Chi tiết cách bật dần và rollback bằng flag ở [G6.06](06-chien-luoc-deploy.md).

---

## 9. Luyện tập

### Bài 1: cấu hình hay code? Secret hay không?

Phân loại từng mục: (C) cấu hình thường, (S) secret, (K) không phải cấu hình mà là code.

1. URL của PostgreSQL production
2. Mật khẩu Redis
3. Đường dẫn API `/api/events/{id}/seats`
4. TTL giữ ghế mặc định
5. Khóa riêng để ký JWT (M7)
6. Số ghế tối đa mỗi lượt giữ
7. Quy tắc "giữ nhiều ghế là tất cả hoặc không"
8. URL webhook của cổng thanh toán (sandbox ở staging, thật ở production)
9. `amqp://tickethub:Xy9!@rabbit:5672`
10. Mức log (`INFO` ở production, `DEBUG` ở dev)

### Bài 2: tìm vi phạm 12-Factor

Đọc đoạn mô tả M5 dưới đây và chỉ ra **ít nhất 6** vi phạm, kèm số yếu tố:

> "Image TicketHub được build riêng cho staging và production bằng `mvn package -Pprod`. Mật khẩu DB nằm trong `application-prod.yaml`. App ghi log vào `/app/logs/tickethub.log`. Ảnh sơ đồ chỗ ngồi do ban tổ chức tải lên được lưu trong `/app/uploads`. Khi khởi động, app nạp toàn bộ sự kiện của năm vào RAM, mất 4 phút. Để chạy migration, anh Nam SSH vào máy DB và chạy file `V7__fix.sql` trên laptop của mình. Dev chạy test với H2."

### Bài 3: viết và test `TicketHubConfig`

Chép lớp `TicketHubConfig` ở mục 5.2 vào một file nháp ngoài repo (ví dụ `ConfigPractice.java`, đặt record bên trong một lớp `public class ConfigPractice` có `main`), rồi:

1. Thêm cấu hình `TICKETHUB_DATA_FILE` (đường dẫn file lưu dữ liệu của CLI, kiểu `Path`, mặc định `tickethub.local.json`; khớp với mẫu `*.local.json` trong `.gitignore`). Từ chối chuỗi rỗng hoặc chỉ có khoảng trắng.
2. Trong `main`, gọi `fromEnv` với các `Map` sau và in kết quả. So với **kết quả mong đợi**:

| Đầu vào | Mong đợi |
|---|---|
| `Map.of()` | `TicketHubConfig[holdTtl=PT10M, maxSeatsPerHold=6, dataFile=tickethub.local.json]` |
| `Map.of("TICKETHUB_DATA_FILE", "data/rock-night.local.json")` | `...dataFile=data/rock-night.local.json]` (trên Windows dấu phân cách in ra là `\`) |
| `Map.of("TICKETHUB_DATA_FILE", "   ", "TICKETHUB_HOLD_TTL", "-PT1M")` | Lỗi gồm **hai** dòng: TTL phải dương; data file không được rỗng |

3. Viết `main` thật cho CLI: `var config = TicketHubConfig.fromEnv(System.getenv());` và nếu có `IllegalStateException` thì in thông báo ra stderr, thoát với mã khác 0.

### Bài 4: kiểm tra parity

Lập bảng so sánh dev / CI / staging / production cho TicketHub M5 với các hàng: phiên bản Java, phiên bản PostgreSQL, phiên bản Redis, cách chạy app (IDE, container), HTTPS, số instance, nguồn secret, dữ liệu. Đánh dấu ô nào là khác biệt nguy hiểm theo quy tắc mục 7.3.

<details>
<summary>💡 Gợi ý</summary>

- Bài 1: hỏi hai câu cho mỗi mục: "có khác nhau giữa staging và production không?" (không → code), "lộ ra thì người khác làm được gì?" (làm được việc nhân danh mình → secret).
- Bài 3: `Path.of(raw)`; kiểm tra `raw.isBlank()` trước. Thứ tự thành phần của record quyết định thứ tự in trong `toString`.

</details>

<details>
<summary>🔑 Lời giải</summary>

**Bài 1.** 1 C (nếu URL chứa mật khẩu thì S). 2 S. 3 K: giống nhau ở mọi môi trường. 4 C. 5 S. 6 C, hoặc K nếu đây là quy tắc nghiệp vụ không bao giờ khác giữa các môi trường; nếu muốn đổi nhanh cho từng sự kiện thì đó là dữ liệu nghiệp vụ, nên nằm trong DB chứ không phải biến môi trường. 7 K: quy tắc nghiệp vụ. 8 C. 9 S: URL chứa mật khẩu. 10 C.

**Bài 2.**

| Vi phạm | Yếu tố |
|---|---|
| Build riêng cho từng môi trường (`-Pprod`) | V (build, release, run), III |
| Mật khẩu trong `application-prod.yaml` trong repo | III (config) |
| Log vào file trong container | XI (logs) |
| Upload lưu trên đĩa cục bộ của container | VI (processes), IV (nên là object storage, một backing service) |
| Khởi động 4 phút | IX (disposability) |
| Migration chạy tay từ laptop | XII (admin processes), I (file không nằm trong codebase) |
| Test với H2 | X (dev/prod parity) |

**Bài 3.**

```java
record TicketHubConfig(Duration holdTtl, int maxSeatsPerHold, Path dataFile) {

  static final Path DEFAULT_DATA_FILE = Path.of("tickethub.local.json");

  static TicketHubConfig fromEnv(Map<String, String> env) {
    List<String> errors = new ArrayList<>();
    // ... đọc holdTtl và maxSeatsPerHold như mục 5.2 ...

    Path dataFile = DEFAULT_DATA_FILE;
    String rawFile = env.get("TICKETHUB_DATA_FILE");
    if (rawFile != null) {
      if (rawFile.isBlank()) {
        errors.add("TICKETHUB_DATA_FILE không được rỗng");
      } else {
        dataFile = Path.of(rawFile.trim());
      }
    }

    if (!errors.isEmpty()) {
      throw new IllegalStateException(
          "Cấu hình không hợp lệ:\n  - " + String.join("\n  - ", errors));
    }
    return new TicketHubConfig(ttl, maxSeats, dataFile);
  }
}
```

(Nhớ thêm `import java.nio.file.Path;`.) `Path.of` có thể ném `InvalidPathException` với ký tự không hợp lệ trên Windows; muốn chặt hơn thì bắt nó và thêm vào `errors`.

Với `main` của CLI:

```java
public static void main(String[] args) {
  TicketHubConfig config;
  try {
    config = TicketHubConfig.fromEnv(System.getenv());
  } catch (IllegalStateException e) {
    System.err.println(e.getMessage());
    System.exit(78);   // EX_CONFIG trong sysexits.h: lỗi cấu hình
    return;
  }
  System.exit(newCommandLine(config).execute(args));
}
```

Ở đây `newCommandLine(config)` là phiên bản mở rộng của `TicketHubApp.newCommandLine()` hiện tại, nhận cấu hình để truyền xuống các lệnh con. Mã thoát 78 (`EX_CONFIG`, quy ước "lỗi cấu hình" của `sysexits.h` trên Unix) phân biệt "cấu hình sai" với lỗi lệnh thông thường: picocli đã dùng 1 cho lỗi trong lúc chạy lệnh và 2 cho dùng sai cú pháp lệnh. Chọn quy ước nào thì ghi vào README.

**Bài 4 (một đáp án hợp lý).**

| | dev | CI | staging | production |
|---|---|---|---|---|
| Java | 25 (máy dev) | 25 (setup-java, image) | 25 (image) | 25 (image) |
| PostgreSQL | 17 (Compose) | 17 (services/Testcontainers) | 17 | 17 |
| Redis | 7 | 7 | 7 | 7 |
| Chạy app | IDE hoặc container | container (smoke) | container | container |
| HTTPS | Không | Không | Có, qua proxy giống production | Có |
| Instance | 1 | 1 | 1 | 1 ở M5 (nhiều từ M8) |
| Secret | `.env` giả | Viết thẳng, giả | `app.env` trên VM | `app.env` trên VM → secret manager ở M7 |
| Dữ liệu | Giả | Tạo mới mỗi lần | Giả | Thật |

Không có ô nguy hiểm nếu staging đi qua proxy HTTPS. Ô cần theo dõi: Java ở máy dev (ai đó dùng 26 thì sao? `maven-enforcer-plugin` cho phép `[25,)`, nên vẫn build được; CI và image ghim 25).

</details>

---

## 10. Áp dụng vào TicketHub (M5)

Mốc **M5**: "Docker hóa, CI/CD, deploy staging lên cloud". Bài này lo câu hỏi: **cùng một image, làm sao chạy đúng ở dev, CI, staging, production?** Phần này đi qua các quyết định; bạn tự viết.

### 10.1. Quyết định 1: quy ước đặt tên

- Cấu hình của Spring và thư viện: dùng tên chuẩn theo relaxed binding (`SPRING_DATASOURCE_URL`, `SERVER_PORT`, `LOGGING_LEVEL_ROOT`).
- Cấu hình riêng của TicketHub: tiền tố **`TICKETHUB_`**, dạng có gạch dưới giữa các từ (`TICKETHUB_HOLD_TTL`). Tiền tố giúp nhìn danh sách biến là biết biến nào của mình, và tránh đụng tên với biến của hệ thống.
- Thời lượng theo ISO-8601 (`PT10M`) trong tài liệu, vì cả bản M0 (Java thuần, `Duration.parse`) lẫn Spring Boot đều hiểu; dạng ngắn `10m` chỉ Spring hiểu.

### 10.2. Quyết định 2: mỗi cấu hình nằm ở đâu

| Cấu hình | Mặc định trong `application.yaml` | dev | staging | production |
|---|---|---|---|---|
| `tickethub.hold-ttl` | `10m` | mặc định | `TICKETHUB_HOLD_TTL=PT2M` (test nhanh) | mặc định, hoặc đổi cho từng buổi mở bán |
| `spring.datasource.url` | trỏ tới Compose (`localhost:5432`) | mặc định | `app.env` | `app.env` |
| `spring.datasource.password` | **không có** | `.env` (`dev-only`) | `app.env` | `app.env` → secret manager (M7) |
| `logging.level.root` | `INFO` | `DEBUG` qua `.env` nếu cần | `INFO` | `INFO` |

Giá trị mặc định chỉ được phép là thứ **an toàn và vô hại** nếu lỡ lọt vào production. Một URL trỏ `localhost` lọt lên production sẽ làm app không kết nối được và **fail fast**: đó là cách hỏng an toàn. Một mật khẩu mặc định lọt lên production thì không an toàn.

### 10.3. Quyết định 3: lớp cấu hình và nơi đọc

- M0: `TicketHubConfig.fromEnv(System.getenv())` trong `TicketHubApp.main` (composition root), truyền xuống qua constructor. Tham số `--ttl` của SEAT-03 ghi đè giá trị này.
- M3–M5: `@ConfigurationProperties` + `@Validated` (mục 5.3).
- Domain không đọc biến môi trường, không biết có `TicketHubConfig`.

### 10.4. Quyết định 4: tài liệu hóa

- Commit `.env.example` liệt kê mọi biến, đánh dấu biến nào là secret, giá trị mẫu là giả.
- Thêm mục "Cấu hình" vào README: bảng tên biến, ý nghĩa, mặc định, bắt buộc hay không.
- Ghi quy tắc "cấu hình ứng dụng không nằm ở GitHub, chỉ nằm nơi app chạy" vào một ADR (cùng ADR với quyết định deploy ở [G6.02](02-ci-cd.md) cũng được).

### 10.5. Test case cần viết

| # | Given | When | Then |
|---|---|---|---|
| 1 | Không có biến nào | `fromEnv(Map.of())` | Mặc định: TTL 10 phút, 6 ghế |
| 2 | `TICKETHUB_HOLD_TTL=PT3M` | `fromEnv` | TTL 3 phút |
| 3 | `TICKETHUB_HOLD_TTL=10` | `fromEnv` | `IllegalStateException`, thông báo có tên biến và giá trị `10` |
| 4 | TTL `PT0S` và `-PT1M` | `fromEnv` | Bị từ chối (biên: 0 không hợp lệ) |
| 5 | Hai biến cùng sai | `fromEnv` | Thông báo liệt kê **cả hai** |
| 6 | `TICKETHUB_MAX_SEATS_PER_HOLD` = `1` và `10` | `fromEnv` | Chấp nhận (biên đúng) |
| 7 | `TICKETHUB_MAX_SEATS_PER_HOLD` = `0` và `11` | `fromEnv` | Từ chối |
| 8 | Lệnh có `--ttl 600` và biến `TICKETHUB_HOLD_TTL=PT3M` | chạy `seat hold` | TTL là 600 giây (tham số dòng lệnh thắng) |
| 9 (M5) | Container thiếu `SPRING_DATASOURCE_PASSWORD` | khởi động | Thoát với mã khác 0, smoke test của pipeline đỏ |

### 10.6. Ghi chú cho PR

```markdown
### Cấu hình theo 12-Factor (M5)
- Mọi cấu hình qua biến môi trường; application.yaml chỉ giữ mặc định an toàn cho máy dev, không có secret.
- TicketHubProperties (@ConfigurationProperties + @Validated): app từ chối khởi động khi cấu hình sai.
- .env.example liệt kê biến; .env thật nằm trong .gitignore.
- Cùng một image chạy dev/CI/staging/production; chỉ khác app.env trên từng máy.
- Parity: PostgreSQL 17 và Redis 7 ở mọi môi trường; không dùng H2.
- Test: bảng 10.5, ca 1–9.
```

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| `if (env.equals("prod"))` trong code | Thêm môi trường là sửa code; gõ sai tên là rẽ nhầm nhánh | Mỗi giá trị một biến cấu hình riêng |
| Mật khẩu trong `application*.yaml` commit vào git | Lộ vĩnh viễn trong lịch sử | Biến môi trường / secret manager; nếu đã lộ thì **đổi mật khẩu**, xóa commit là không đủ |
| Build image riêng cho từng môi trường | Thứ chạy production không phải thứ đã test | Một image, cấu hình lúc chạy |
| `System.getenv` rải khắp code | Lỗi nổ muộn, không test được, không biết app cần gì | Một lớp cấu hình, đọc một lần ở composition root |
| Không kiểm tra cấu hình lúc khởi động | App chạy rồi hỏng giữa giờ cao điểm | Fail fast với thông báo rõ biến nào sai |
| Giá trị mặc định cho mật khẩu | Lọt lên production mà không ai biết | Secret không có mặc định; thiếu là lỗi |
| Giữ trạng thái người dùng trong RAM khi chạy nhiều instance | Mất dữ liệu, bán trùng ghế | Trạng thái ở PostgreSQL/Redis |
| Ghi log ra file trong container | Mất log, đầy đĩa | Ghi ra stdout |
| H2 ở dev, PostgreSQL ở production | Test xanh không chứng minh gì | PostgreSQL thật bằng Compose/Testcontainers |
| In toàn bộ cấu hình ra log để debug | Lộ secret | Chỉ in cấu hình thường; che secret |
| Cùng một biến đặt ở hai chỗ với hai giá trị | Không biết giá trị nào thắng | Một chỗ đặt cấu hình cho mỗi môi trường; hiểu thứ tự ưu tiên |
| Feature flag không bao giờ xóa | Nợ kỹ thuật, nhánh `if` chết | Đặt hạn xóa khi tạo flag |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> 12-Factor App là gì? Kể vài yếu tố bạn thấy quan trọng nhất và vì sao.</summary>

Bộ 12 nguyên tắc để xây ứng dụng chạy tốt trên cloud: codebase, dependencies, config, backing services, build/release/run, processes, port binding, concurrency, disposability, dev/prod parity, logs, admin processes. Quan trọng nhất trong thực tế: **III Config** (cùng một artifact chạy mọi nơi, secret không nằm trong code), **VI Processes** (không trạng thái thì mới scale ngang và thay instance thoải mái được), **IX Disposability** (khởi động nhanh, tắt êm, điều kiện cho deploy không gián đoạn và tự phục hồi), **V Build/release/run** (build một lần, nền của CD). Nên nói kèm ví dụ cụ thể, như việc chuyển hold từ RAM sang Redis khi TicketHub chạy nhiều instance.

</details>

<details>
<summary><b>Q2.</b> Vì sao lưu cấu hình trong biến môi trường mà không trong file cấu hình theo môi trường?</summary>

File theo môi trường (`application-prod.yaml`) dễ bị commit vào repo, kéo theo secret; nó gom cấu hình thành các nhóm có tên, nên thêm môi trường là thêm file và dễ lệch nhau. Biến môi trường gắn với nơi chạy, không đi theo code, mọi ngôn ngữ và hệ điều hành đều hỗ trợ, và đổi giữa các lần deploy mà không đổi artifact. Đánh đổi: biến môi trường không có cấu trúc, không có kiểu, và có những đường rò riêng (tiến trình con, `docker inspect`), nên cần lớp cấu hình có kiểu, fail fast, và secret manager cho secret ở mức chặt.

</details>

<details>
<summary><b>Q3.</b> Ứng dụng của bạn đang chạy một instance, giờ cần chạy năm instance sau load balancer. Bạn kiểm tra những gì?</summary>

Trạng thái: session, giỏ hàng, lượt giữ chỗ, cache cục bộ có nằm trong RAM không (đưa ra Redis/DB); file tải lên có nằm trên đĩa cục bộ không (đưa ra object storage). Đồng bộ: khóa trong JVM (`synchronized`) không còn tác dụng giữa các instance, cần khóa ở DB hoặc Redis. Việc chạy định kỳ: năm instance cùng chạy một job định kỳ thì job chạy năm lần, cần cơ chế chỉ một instance chạy hoặc chuyển ra worker riêng. Migration: không để năm instance cùng chạy migration lúc khởi động mà không có khóa (Flyway có khóa, nhưng nên kiểm tra). Log và metrics: có định danh instance để phân biệt. Tắt êm và health check cho load balancer.

</details>

<details>
<summary><b>Q4.</b> Dev/prod parity là gì? Có nên làm staging giống production 100% không?</summary>

Giữ ba khoảng cách nhỏ: thời gian (code lên production nhanh), con người (người viết cũng deploy), công cụ (cùng loại và phiên bản backing service). Không cần giống 100%: khác về quy mô (ít instance hơn, DB nhỏ hơn, dữ liệu giả) và giá trị cấu hình là chấp nhận được và tiết kiệm. Không chấp nhận khác về loại công nghệ (H2 thay PostgreSQL) hay phiên bản, và nên giữ giống những thứ hay gây lỗi chỉ ở production: proxy HTTPS, cách xác thực với dịch vụ, giới hạn tài nguyên của container.

</details>

<details>
<summary><b>Q5.</b> Một mật khẩu database production vô tình bị commit lên GitHub. Bạn làm gì?</summary>

Coi như đã lộ, kể cả khi repo private hoặc đã xóa ngay. (1) **Đổi mật khẩu** ngay (xoay vòng secret), cập nhật nơi lưu secret và khởi động lại app. Đây là bước quan trọng nhất; xóa commit không thu hồi được bản đã bị đọc hoặc clone. (2) Kiểm tra nhật ký truy cập DB trong khoảng thời gian bị lộ. (3) Xóa secret khỏi lịch sử git nếu cần (công cụ viết lại lịch sử), biết rằng đây chỉ là dọn dẹp. (4) Ngăn tái diễn: secret scanning trên repo, hook trước khi commit, đưa cấu hình ra biến môi trường. (5) Viết postmortem không đổ lỗi.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- Cấu hình = thứ **khác nhau giữa các lần deploy**. Phép thử: công khai mã nguồn ngay bây giờ có lộ gì không?
- Một image cho mọi môi trường; khác biệt đi vào lúc chạy qua **biến môi trường** (điện thoại và SIM).
- 12 yếu tố, bốn nhóm: mã và build (I, II, V), cấu hình và dịch vụ (III, IV), lúc chạy (VI, VII, VIII, IX), vận hành (X, XI, XII).
- Spring Boot: tham số dòng lệnh > biến môi trường > file trong jar. `tickethub.hold-ttl` ↔ `TICKETHUB_HOLD_TTL` (hoặc `TICKETHUB_HOLDTTL`).
- Một lớp cấu hình có kiểu, đọc một lần ở composition root, **fail fast** gom đủ lỗi; domain không đọc biến môi trường.
- Secret: không mặc định, không log, không qua GitHub nếu là secret của ứng dụng; `.env.example` commit, `.env` thì không.
- Parity: khác quy mô và giá trị thì được; khác loại công nghệ và phiên bản thì không. Không H2 ở dev.

### 13.2. Flashcard (che cột phải)

| Hỏi | Đáp |
|---|---|
| Phép thử "cấu hình đã tách khỏi code chưa"? | Công khai mã nguồn ngay có lộ thông tin đăng nhập không |
| Yếu tố VI nói gì? | Tiến trình không trạng thái; dữ liệu cần giữ nằm ở backing service |
| Yếu tố XI: log đi đâu? | Ra stdout, hạ tầng thu gom |
| Yếu tố XII: migration chạy thế nào? | Tiến trình một lần, cùng code, cùng cấu hình, cùng image |
| Ba khoảng cách của dev/prod parity? | Thời gian, con người, công cụ |
| Nguồn nào thắng: biến môi trường hay `application.yaml` trong jar? | Biến môi trường |
| Nguồn nào thắng: tham số dòng lệnh hay biến môi trường? | Tham số dòng lệnh |
| Biến môi trường cho `tickethub.max-seats-per-hold`? | `TICKETHUB_MAXSEATSPERHOLD` (theo quy tắc), `TICKETHUB_MAX_SEATS_PER_HOLD` cũng được |
| Fail fast với cấu hình nghĩa là? | Sai thì từ chối khởi động, báo rõ biến nào sai |
| Mật khẩu đã lộ lên git thì việc đầu tiên? | Đổi mật khẩu |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không làm phần mềm: **"Vì sao cùng một bản TicketHub mà ở staging thì giữ ghế 2 phút, còn ở production thì 10 phút, mà không ai phải sửa code?"** Nếu bạn kể được chuyện điện thoại và SIM, rồi giải thích vì sao không được "khắc số lên vỏ máy", bạn đã hiểu yếu tố III.

## Đọc thêm

- *The Twelve-Factor App*, 12factor.net: ngắn, đọc hết trong khoảng 30 phút; đọc kỹ các mục III, VI, IX, X.
- Tài liệu Spring Boot, mục "Externalized Configuration": thứ tự đầy đủ các nguồn cấu hình, relaxed binding, `@ConfigurationProperties` và validation.
- *Beyond the Twelve-Factor App* (Kevin Hoffman, O'Reilly, 2016): bổ sung các yếu tố như API first, telemetry, bảo mật.
- Martin Fowler, "Feature Toggles (aka Feature Flags)" trên martinfowler.com (bài viết của Pete Hodgson): các loại flag và cách quản lý vòng đời.
