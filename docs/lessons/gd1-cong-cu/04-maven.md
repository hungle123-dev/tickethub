# G1.04 — Maven: build tool, lifecycle, dependency, plugin

> Mức: 🟢 · Đọc trong: 45 phút · Học trước: ngay · Roadmap: GĐ1 "Build tool & package manager"

## Vì sao cần?

Biến code Java thành chương trình chạy được cần nhiều bước: tải thư viện, biên dịch, chạy test, kiểm tra format, đóng gói `.jar`. Làm tay thì mỗi máy một kiểu và chắc chắn quên bước. **Build tool** tự động hóa toàn bộ, để **mọi máy (của bạn, của CI) build ra cùng một kết quả**.

## 1. `pom.xml`: bản mô tả project

POM = Project Object Model. Ba thông tin định danh (gọi là **GAV**):
```xml
<groupId>io.tickethub</groupId>        <!-- tổ chức -->
<artifactId>tickethub</artifactId>     <!-- tên project -->
<version>0.1.0-SNAPSHOT</version>      <!-- phiên bản (SemVer, G1.03) -->
```

Maven theo nguyên tắc **"quy ước hơn cấu hình"** (convention over configuration): không cần khai báo thư mục code nếu theo cấu trúc chuẩn.
```
src/main/java/        code chính
src/main/resources/   file cấu hình đi kèm
src/test/java/        test
target/               kết quả build (không commit)
```

## 2. Dependency: thư viện bên ngoài

```xml
<dependency>
  <groupId>info.picocli</groupId>
  <artifactId>picocli</artifactId>
  <version>${picocli.version}</version>    <!-- lấy từ <properties> -->
</dependency>
<dependency>
  <groupId>org.assertj</groupId>
  <artifactId>assertj-core</artifactId>
  <version>${assertj.version}</version>
  <scope>test</scope>                       <!-- chỉ dùng khi test -->
</dependency>
```

Maven tải thư viện từ **Maven Central** về `~/.m2/repository` (cache trên máy).

| scope | Có lúc biên dịch | Có lúc test | Đóng gói vào app |
|---|---|---|---|
| `compile` (mặc định) | ✅ | ✅ | ✅ |
| `test` | ❌ (code chính) | ✅ | ❌ |
| `provided` | ✅ | ✅ | ❌ (môi trường có sẵn) |
| `runtime` | ❌ | ✅ | ✅ |

**Dependency bắc cầu (transitive):** A cần B, B cần C → Maven tự tải C. Xem cây: `./mvnw dependency:tree`.

**BOM** (Bill of Materials): một POM chỉ để **thống nhất phiên bản** của một nhóm thư viện. TicketHub import `junit-bom` nên các module JUnit không cần ghi version riêng.

**Ghim phiên bản**: TicketHub ghi mọi version trong `<properties>`, không dùng khoảng hay `LATEST` → build **lặp lại được** (reproducible).

## 3. Lifecycle và phase

Maven có chuỗi **phase** cố định. Gọi một phase thì **mọi phase trước nó cũng chạy**:

```
validate → compile → test → package → verify → install → deploy
```

| Lệnh | Làm gì |
|---|---|
| `./mvnw compile` | Biên dịch code chính |
| `./mvnw test` | Biên dịch + chạy unit test |
| `./mvnw package` | ... + đóng gói `target/tickethub-0.1.0-SNAPSHOT.jar` |
| `./mvnw verify` | ... + **mọi kiểm tra chất lượng** (TicketHub: coverage, format, lint) |
| `./mvnw install` | ... + cài jar vào `~/.m2` cho project khác dùng |
| `./mvnw clean` | Xóa `target/` |

## 4. Plugin và goal: ai làm việc thật

Phase chỉ là "mốc"; **plugin** làm việc thật bằng các **goal** gắn vào phase.

Các plugin trong TicketHub:

| Plugin | Gắn vào | Làm gì |
|---|---|---|
| `maven-enforcer-plugin` | validate | Bắt buộc Java ≥ 25, Maven ≥ 3.9 |
| `maven-compiler-plugin` | compile | Biên dịch với `release 25`, `-Xlint:all`, **cảnh báo = lỗi** |
| `maven-surefire-plugin` | test | Chạy JUnit |
| `jacoco-maven-plugin` | test / verify | Đo **coverage** (bao nhiêu dòng code được test chạy qua) |
| `spotless-maven-plugin` | verify | Kiểm tra **format** theo google-java-format |
| `maven-checkstyle-plugin` | verify | Kiểm tra **luật code** (`config/checkstyle/checkstyle.xml`) |
| `exec-maven-plugin` | (gọi tay) | Chạy `TicketHubApp` |

Gọi trực tiếp một goal: `./mvnw spotless:apply` (tự sửa format), `./mvnw checkstyle:check`.

## 5. Maven Wrapper (`mvnw`)

`mvnw` / `mvnw.cmd` + `.mvn/wrapper/maven-wrapper.properties` → **tự tải đúng phiên bản Maven** (3.10.2) cho project. Người mới clone không cần cài Maven, CI cũng dùng đúng phiên bản đó.

👉 Luôn dùng `./mvnw` (Windows PowerShell: `.\mvnw.cmd`), không dùng `mvn` cài trên máy.

## 6. Các lệnh hằng ngày trong TicketHub

```bash
./mvnw verify                                   # cổng chất lượng đầy đủ, giống CI
./mvnw spotless:apply                           # sửa format trước khi commit
./mvnw test -Dtest=SeatTest                     # chạy một class test
./mvnw -q compile exec:java -Dexec.args="--help"   # chạy app
./mvnw dependency:tree                          # xem thư viện
```

Xem báo cáo coverage: `target/site/jacoco/index.html`.

## 7. Maven và Gradle

| | Maven | Gradle |
|---|---|---|
| Cấu hình | XML khai báo | Kotlin/Groovy script |
| Linh hoạt | Ít, nhưng dễ đoán | Rất cao |
| Tốc độ | Bình thường | Nhanh hơn (build cache, incremental) |
| Phổ biến ở | Doanh nghiệp, Spring | Android, project lớn |

TicketHub ban đầu dùng Gradle rồi chuyển sang Maven vì cấu hình khai báo dễ đọc cho người học. Hai công cụ cùng ý tưởng: dependency, lifecycle, plugin.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Push code chưa chạy `verify` → CI đỏ | Chạy `./mvnw verify` trước khi push |
| Spotless báo lỗi format | `./mvnw spotless:apply` |
| Thêm dependency không ghim version | Thêm vào `<properties>` |
| Thư viện test để scope `compile` | `<scope>test</scope>` |
| Hai thư viện kéo hai phiên bản khác nhau của một thư viện thứ ba | `dependency:tree` → `<dependencyManagement>` |

## Tóm tắt

- `pom.xml`: GAV, dependency, plugin. Cấu trúc thư mục theo quy ước.
- Lifecycle: `compile → test → package → verify → install`; gọi phase sau thì chạy cả các phase trước.
- Plugin + goal làm việc thật; TicketHub gắn coverage, format, lint vào `verify`.
- Luôn dùng `./mvnw`.

## Bài tập

1. Chạy `./mvnw verify`. Mở `target/site/jacoco/index.html`: coverage của package `domain` là bao nhiêu?
2. Cố ý thêm 2 dấu cách thừa vào `Seat.java`, chạy `./mvnw verify`. Plugin nào báo lỗi? Sửa thế nào?
3. Vì sao AssertJ có `<scope>test</scope>`? Nếu bỏ đi thì sao?
4. `./mvnw package` có chạy test không? Vì sao?

<details>
<summary>Xem đáp án</summary>

1. Tùy thời điểm; domain hiện được test rất kỹ (gần 100%).
2. Spotless (`spotless:check` ở phase verify). Sửa: `./mvnw spotless:apply`.
3. Vì chỉ test dùng AssertJ. Bỏ scope thì AssertJ bị đóng gói vào app, làm app nặng hơn và code chính có thể vô tình import nó.
4. Có. `package` đứng sau `test` trong lifecycle nên `test` chạy trước. (Bỏ qua test: `-DskipTests`, không nên dùng thường xuyên.)

</details>

## Đọc thêm

- maven.apache.org: "Introduction to the Build Lifecycle", "Introduction to the POM"
- *Maven: The Complete Reference* (Sonatype, miễn phí)
