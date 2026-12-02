# G1.04 — Maven: build tool, lifecycle, dependency, plugin

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 1,5–2 giờ |
| **Cần biết trước** | [G1.01 Git cơ bản](01-git-co-ban.md) · biết chạy lệnh trong terminal (phần file, pipe của [G1.06](06-linux-cli.md) là đủ) |
| **Dùng cho** | **INF-03** (chính) · mọi story sau đó, vì Definition of Done yêu cầu `./mvnw verify` xanh · nền cho [G1.05 CI](05-ci.md) |
| **Roadmap** | GĐ1 — Build tool và package manager |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Đọc hiểu từng dòng** `pom.xml` của TicketHub và nói được mỗi phần tồn tại để giải quyết vấn đề gì.
2. **Dự đoán chính xác** lệnh `./mvnw verify` (hoặc `test`, `package`) sẽ chạy những goal nào, theo thứ tự nào, và đối chiếu được với log thật.
3. **Giải thích** Maven Wrapper làm gì từ lúc bạn gõ `./mvnw` đến lúc Maven thật chạy, và vì sao repo không cần bạn cài Maven.
4. **Mô tả** Maven tìm và tải một thư viện thế nào (`~/.m2`, Maven Central, checksum), và **chọn đúng scope** cho một dependency mới.
5. **Dự đoán** Maven chọn phiên bản nào khi hai đường dependency kéo về hai phiên bản khác nhau, và **sửa** xung đột bằng `dependencyManagement` hoặc BOM.
6. **Đọc log lỗi** của build, biết plugin nào báo lỗi và cách tái hiện, sửa ở máy.

## Bản đồ bài học

```
 1. Bài toán: build bằng tay ──► 2. pom.xml từng phần ──► 3. Lifecycle, phase, goal
                                                                    │
 6. ~/.m2 và tải thư viện ◄── 5. Maven Wrapper ◄── 4. ./mvnw verify chạy gì
          │
          ▼
 7. Cây dependency và xung đột ──► 8. Đọc lỗi build ──► 9. Luyện tập ──► 10. Áp dụng INF-03
                                                                                │
                                         13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm
```

---

## 1. Bài toán: build TicketHub bằng tay thì sao?

### 1.1. Tình huống

Sáng thứ Hai, bạn mua laptop mới và clone TicketHub về. Bạn muốn làm đúng một việc: **chạy toàn bộ test để chắc code trên `main` vẫn xanh**. Giả sử trên đời chưa có Maven. Bạn sẽ phải làm gì?

**Bước 1: biên dịch code chính.** `TicketHubApp` import `picocli.CommandLine`, nên `javac` cần file `picocli-4.7.7.jar`. Bạn lên mạng tìm, tải về, rồi:

```bash
javac --release 25 -Xlint:all -Werror -d out/classes \
      -cp lib/picocli-4.7.7.jar $(find src/main/java -name '*.java')
```

**Bước 2: biên dịch test.** Test dùng JUnit và AssertJ. Bạn tải `junit-jupiter-6.1.3.jar`, `assertj-core-3.27.7.jar`... rồi phát hiện ra chúng **lại cần thư viện khác**. Đọc các file `.pom` đi kèm, bạn sẽ thấy cả chuỗi:

```
junit-jupiter 6.1.3
├── junit-jupiter-api 6.1.3
│   ├── opentest4j 1.3.0
│   ├── junit-platform-commons 6.1.3
│   ├── apiguardian-api 1.1.2
│   └── jspecify 1.0.0
├── junit-jupiter-params 6.1.3
└── junit-jupiter-engine 6.1.3
    └── junit-platform-engine 6.1.3
assertj-core 3.27.7
└── byte-buddy 1.18.3
```

Cộng cả picocli, bạn cần **12 file jar, đúng phiên bản**, chỉ để biên dịch và chạy test. (Danh sách này được dựng bằng cách đọc từng file `.pom` trong `~/.m2`; mục 7 sẽ chỉ cách để Maven tự in ra.)

**Bước 3: chạy test** bằng JUnit Console Launcher (thêm một jar nữa). **Bước 4: kiểm tra format** bằng google-java-format (thêm jar). **Bước 5: kiểm tra luật code** bằng Checkstyle (thêm jar). **Bước 6: đo coverage** bằng JaCoCo agent (thêm jar, thêm cờ `-javaagent` lúc chạy test). **Bước 7: đóng gói** bằng lệnh `jar` với file manifest ghi `Main-Class`.

### 1.2. Vì sao cách "tự viết script" hỏng

Bạn có thể gom 7 bước trên vào một file `build.sh`. Nó chạy được trên máy bạn. Rồi những chuyện sau xảy ra:

| Chuyện xảy ra | Hậu quả |
|---|---|
| Máy CI không có thư mục `lib/` vì bạn không commit jar (jar nặng, và commit jar vào Git là thói quen xấu) | CI không build được |
| Bạn nâng JUnit lên bản mới, quên rằng `junit-platform-commons` cũng phải lên theo | Lỗi `NoSuchMethodError` lúc chạy test, rất khó hiểu |
| Bạn quên bước 4 khi vội | Code sai format lọt vào `main` |
| Người khác clone về dùng JDK 21 | Lỗi biên dịch khó hiểu ở bước 1, thay vì một thông báo rõ ràng "cần JDK 25" |
| Script chạy Bash, máy Windows không có Bash | Phải viết thêm `build.bat` và giữ hai script khớp nhau |

Gốc của mọi vấn đề: **cách build nằm trong đầu bạn và trong một script tự chế**, không phải trong một bản mô tả mà máy nào cũng hiểu giống nhau.

### 1.3. Ví dụ đời thường: công thức nấu ăn

Hình dung bạn muốn mọi chi nhánh của một quán phở nấu ra cùng một vị.

- Bạn không gửi cho mỗi chi nhánh một đầu bếp. Bạn gửi một **công thức**: nguyên liệu nào, nhãn hiệu gì, bao nhiêu gram, làm theo thứ tự nào.
- Mỗi chi nhánh có **tủ lạnh** riêng. Thiếu gì thì ra **siêu thị** mua đúng loại ghi trong công thức, rồi cất vào tủ cho lần sau.
- Đầu bếp ở chi nhánh nào cũng làm **cùng một trình tự cố định**: sơ chế, ninh xương, chần bánh, bày bát. Ai muốn thêm bước "nếm thử" thì gắn vào sau bước "ninh xương", không đổi trình tự chung.

| Quán phở | Maven |
|---|---|
| Công thức | `pom.xml` |
| Nhãn hiệu và khối lượng nguyên liệu | `groupId:artifactId:version` của dependency |
| Tủ lạnh của chi nhánh | Local repository `~/.m2/repository` |
| Siêu thị | Remote repository, mặc định là Maven Central |
| Trình tự nấu cố định | Lifecycle và các phase |
| Đầu bếp làm từng việc cụ thể | Plugin và goal |
| Gắn bước "nếm thử" sau "ninh xương" | Gắn goal của plugin vào một phase |

### 1.4. Định nghĩa

**Build tool** là chương trình đọc một **bản mô tả project** (khai báo: project cần gì, cần kiểm tra gì) rồi tự làm mọi bước để biến mã nguồn thành sản phẩm: tải thư viện, biên dịch, chạy test, kiểm tra chất lượng, đóng gói. **Maven** là build tool phổ biến nhất trong thế giới Java, cùng với Gradle.

Điểm khác cốt lõi so với script tự viết: Maven là **khai báo** (declarative). Bạn nói "tôi cần picocli 4.7.7 và muốn kiểm tra format ở bước verify", chứ không viết lệnh "tải file này, chạy lệnh kia". Cách làm cụ thể do Maven và plugin lo.

> 💬 **Nói thật:** Maven không miễn phí. Nó có đường cong học tập (XML dài, khái niệm lifecycle lạ lúc đầu), và khi cần làm việc gì "lệch chuẩn" thì phải tìm hoặc viết plugin. Đổi lại, một người lạ clone repo về chỉ cần một lệnh, và CI chạy đúng lệnh đó. Với project học như TicketHub, cái giá này rất đáng.

---

## 2. Đọc `pom.xml` của TicketHub, từng phần

**POM** là viết tắt của *Project Object Model*: mô hình đối tượng của project. File `pom.xml` của TicketHub dài 224 dòng, chia thành 5 khối. Mở file đó bên cạnh khi đọc mục này.

```
pom.xml
├── (1) modelVersion, tọa độ (groupId, artifactId, version, packaging)
├── (2) <properties>            biến dùng chung và cấu hình cho plugin
├── (3) <dependencyManagement>  "bảng giá chuẩn" phiên bản, ở đây là JUnit BOM
├── (4) <dependencies>          thư viện project thật sự dùng
└── (5) <build><plugins>        ai làm việc gì ở bước nào
```

### 2.1. Tọa độ: mỗi sản phẩm có một "địa chỉ" duy nhất

```xml
<modelVersion>4.0.0</modelVersion>

<groupId>io.tickethub</groupId>
<artifactId>tickethub</artifactId>
<version>0.1.0-SNAPSHOT</version>
<packaging>jar</packaging>
```

- `modelVersion` là phiên bản của **định dạng POM**, không phải của project. Với Maven 3, giá trị luôn là `4.0.0`.
- **`groupId`**: ai làm ra. Quy ước là tên miền viết ngược, giống tên package Java (`io.tickethub`).
- **`artifactId`**: tên sản phẩm trong nhóm đó (`tickethub`).
- **`version`**: phiên bản, theo Semantic Versioning ([G1.03](03-branching-commit.md)).
- **`packaging`**: loại sản phẩm. `jar` nghĩa là kết quả cuối là một file `.jar`. Giá trị này còn quyết định **bộ plugin mặc định** được gắn vào lifecycle (mục 3.3), nên nó quan trọng hơn vẻ ngoài.

Ba trường đầu ghép lại gọi là **tọa độ GAV**, viết gọn `io.tickethub:tickethub:0.1.0-SNAPSHOT`. Mọi thư viện trên Maven Central đều có GAV riêng, ví dụ `info.picocli:picocli:4.7.7`. GAV giống địa chỉ nhà: biết nó là tìm được đúng một file.

**Hậu tố `-SNAPSHOT`** nghĩa là "bản đang phát triển, nội dung còn thay đổi". Một bản phát hành như `0.1.0` thì **bất biến**: đã đưa lên Maven Central là không bao giờ được sửa nội dung. Bản SNAPSHOT thì Maven hiểu là có thể đổi, nên sẽ định kỳ kiểm tra bản mới hơn (mục 6.4). TicketHub giữ `0.1.0-SNAPSHOT` cho tới khi phát hành `v0.1.0` ở cuối M0, đúng như [ADR-0001](../../adr/0001-branching-strategy.md) mô tả.

Tên file kết quả được ghép từ tọa độ: `target/<artifactId>-<version>.jar`, tức `target/tickethub-0.1.0-SNAPSHOT.jar`. Log CI thật in đúng dòng này (mục 4.2).

### 2.2. `<properties>`: biến dùng chung, và "núm chỉnh" cho plugin

```xml
<properties>
  <maven.compiler.release>25</maven.compiler.release>
  <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  <project.reporting.outputEncoding>UTF-8</project.reporting.outputEncoding>
  <main.class>io.tickethub.TicketHubApp</main.class>

  <picocli.version>4.7.7</picocli.version>
  <junit.version>6.1.3</junit.version>
  ...
  <exec-maven-plugin.version>3.8.0</exec-maven-plugin.version>
</properties>
```

Mỗi property là một biến. Ở chỗ khác trong POM, `${tên}` sẽ được thay bằng giá trị. Có **hai loại** property, và phân biệt được chúng giúp bạn đọc POM của bất kỳ project nào:

**Loại 1: property mà plugin tự đọc.** Plugin khai báo rằng một tham số của nó có thể lấy từ một property có tên cố định.

| Property | Ai đọc | Tác dụng |
|---|---|---|
| `maven.compiler.release` | maven-compiler-plugin, tham số `release` | Gọi `javac --release 25`. Log CI in ra `javac [debug release 25]` |
| `project.build.sourceEncoding` | compiler, resources, checkstyle... | Đọc file nguồn theo UTF-8. Thiếu dòng này, chuỗi tiếng Việt trong code có thể bị đọc sai trên máy có bảng mã mặc định khác |
| `project.reporting.outputEncoding` | các plugin sinh báo cáo | Báo cáo HTML ghi bằng UTF-8 |

**Vì sao `--release 25` mà không phải `-source 25 -target 25`?** `-source/-target` chỉ quy định cú pháp và định dạng bytecode. Nếu bạn biên dịch bằng JDK 26 với `-target 25` mà lỡ gọi một API chỉ có ở JDK 26, `javac` vẫn cho qua, đến lúc chạy trên JDK 25 mới nổ `NoSuchMethodError`. `--release 25` thì kiểm tra cả **danh sách API của đúng JDK 25**, nên lỗi lộ ra ngay lúc biên dịch.

**Loại 2: property tự đặt**, chỉ để tránh lặp và gom số phiên bản về một chỗ: `picocli.version`, `junit.version`, `main.class` (dùng ở cả jar plugin lẫn exec plugin)...

**Vì sao ghim mọi phiên bản?** Không có property nào dùng khoảng (`[4.7,)`) hay `LATEST`. Nhờ vậy, build hôm nay và build sáu tháng sau dùng **đúng cùng các thư viện**, gọi là build **lặp lại được** (reproducible). Nâng phiên bản là một quyết định có chủ đích, nằm trong một commit riêng (`build(deps): bump picocli to 4.7.8`), có CI kiểm tra.

### 2.3. `<dependencyManagement>` và BOM: "bảng giá chuẩn"

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>org.junit</groupId>
      <artifactId>junit-bom</artifactId>
      <version>${junit.version}</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
```

**Vấn đề nó giải quyết.** JUnit không phải một jar mà là cả một họ: `junit-jupiter-api`, `junit-jupiter-engine`, `junit-platform-commons`, `junit-platform-engine`... Các thành phần này **phải cùng phiên bản** mới chạy đúng với nhau. Nếu mỗi chỗ tự ghi một số, sớm muộn sẽ lệch.

**Ví dụ đời thường.** Một chuỗi cửa hàng có **bảng giá chuẩn** dán ở quầy. Bảng giá không làm bạn mua thêm món nào. Nó chỉ nói: "nếu ai mua món này, giá là bao nhiêu".

`<dependencyManagement>` đúng là bảng giá đó:

- Nó **không thêm** thư viện nào vào project.
- Nó quy định: "**nếu** project dùng thư viện X, ở bất kỳ đâu trong cây dependency, thì dùng phiên bản Y".

**BOM** (*Bill of Materials*, "bảng kê vật tư") là một file POM chỉ chứa một khối `dependencyManagement` lớn. File `junit-bom-6.1.3.pom` liệt kê 16 thư viện của họ JUnit, tất cả đều phiên bản `6.1.3`. Hai dòng `<type>pom</type>` và `<scope>import</scope>` nghĩa là: "**chép nguyên bảng giá** trong BOM đó vào bảng giá của tôi". Scope `import` chỉ hợp lệ ở chỗ này.

Kết quả thấy ngay ở mục 2.4: dependency `junit-jupiter` **không ghi `<version>`** mà Maven vẫn biết dùng `6.1.3`.

Tác dụng thứ hai, quan trọng hơn: bảng giá áp dụng cả cho **dependency bắc cầu**. Giả sử sau này bạn thêm một thư viện test kéo theo `junit-platform-commons` bản cũ. BOM sẽ ép nó về `6.1.3`. Mục 7.3 có ví dụ cụ thể.

### 2.4. `<dependencies>` và scope

```xml
<dependencies>
  <dependency>
    <groupId>info.picocli</groupId>
    <artifactId>picocli</artifactId>
    <version>${picocli.version}</version>
  </dependency>

  <dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <scope>test</scope>                      <!-- version lấy từ BOM -->
  </dependency>
  <dependency>
    <groupId>org.assertj</groupId>
    <artifactId>assertj-core</artifactId>
    <version>${assertj.version}</version>
    <scope>test</scope>
  </dependency>
</dependencies>
```

Ba thư viện, mỗi cái một lý do:

| Thư viện | Dùng ở đâu | Scope |
|---|---|---|
| **picocli** | `TicketHubApp` (code chính), phân tích tham số dòng lệnh | `compile` (mặc định, không ghi) |
| **junit-jupiter** | Viết và chạy test (`@Test`, `@ParameterizedTest`, `@Nested`) | `test` |
| **assertj-core** | Câu kiểm tra dễ đọc trong test (`assertThat(...).isEqualTo(...)`) | `test` |

#### Scope là gì?

Maven không dùng một classpath duy nhất. Nó dựng **ba classpath khác nhau** cho ba lúc khác nhau. (**Classpath** là danh sách thư mục và file jar mà `javac` hoặc `java` được phép tìm class trong đó.)

```
                    Biên dịch code chính   Biên dịch + chạy test   Chạy app (runtime)
compile (mặc định)          ✅                      ✅                     ✅
provided                    ✅                      ✅                     ❌ môi trường chạy tự có
runtime                     ❌                      ✅                     ✅
test                        ❌                      ✅                     ❌
```

**Scope** của một dependency quyết định nó nằm trong classpath nào. Ví dụ cho từng loại:

- **`compile`**: picocli. Code chính import nó, lúc chạy cũng cần nó.
- **`test`**: JUnit, AssertJ. Chỉ code trong `src/test/java` dùng.
- **`provided`**: "lúc chạy sẽ có người khác cung cấp". Ví dụ kinh điển là Servlet API khi deploy lên Tomcat: Tomcat có sẵn jar đó, nên đóng gói thêm vào app sẽ gây trùng. TicketHub M0 chưa có trường hợp này.
- **`runtime`**: "code không gọi trực tiếp, nhưng lúc chạy phải có". Ví dụ: driver JDBC của PostgreSQL ở M3. Code chỉ dùng interface `java.sql.Connection`, còn driver được nạp lúc chạy. Để scope `runtime` thì code chính **không thể** lỡ import class nội bộ của driver.

**Scope là hàng rào bảo vệ, không chỉ là tối ưu kích thước.** Thử tưởng tượng ai đó viết `import static org.assertj.core.api.Assertions.assertThat;` trong `Seat.java`. Vì AssertJ có scope `test`, nó không có trong classpath biên dịch code chính, nên build đỏ ngay:

```
Seat.java:<dòng>: error: package org.assertj.core.api does not exist
```

Nếu AssertJ để scope `compile`, dòng import đó sẽ lọt qua, và thư viện test bị đóng gói vào sản phẩm.

> ✅ **Tự kiểm tra 2.4:** (a) Vì sao `junit-jupiter` không có `<version>` mà vẫn chạy? (b) Ở M3 bạn thêm driver PostgreSQL. Code chính chỉ dùng `java.sql.*`. Chọn scope nào, vì sao?
> <details><summary>Đáp án</summary>(a) Phiên bản lấy từ <code>junit-bom</code> được import trong <code>dependencyManagement</code> (mục 2.3). (b) <code>runtime</code>: lúc chạy cần driver, nhưng code chính không được phụ thuộc trực tiếp vào class của driver. Scope <code>runtime</code> biến cam kết đó thành lỗi biên dịch nếu ai đó vi phạm.</details>

### 2.5. `<build><plugins>`: ai làm việc gì

Phần cuối và dài nhất. TicketHub khai báo **8 plugin**. Mỗi plugin là một chương trình Java nhỏ, được Maven tải về như một thư viện, và cung cấp một hoặc nhiều **goal** (việc cụ thể, ví dụ `compile`, `test`, `check`). Bảng dưới đây tóm tắt, rồi các mục nhỏ đi vào từng plugin.

| # | Plugin | Goal chạy trong `verify` | Gắn vào phase | Vì sao có trong TicketHub |
|---|---|---|---|---|
| 1 | maven-enforcer-plugin 3.7.0 | `enforce` | `validate` | Dừng sớm nếu JDK < 25 hoặc Maven < 3.9 |
| 2 | maven-compiler-plugin 3.16.0 | `compile`, `testCompile` | `compile`, `test-compile` | Biên dịch, **mọi warning là lỗi** |
| 3 | maven-surefire-plugin 3.6.1 | `test` | `test` | Chạy JUnit |
| 4 | maven-jar-plugin 3.5.1 | `jar` | `package` | Đóng jar, ghi `Main-Class` vào manifest |
| 5 | jacoco-maven-plugin 0.8.16 | `prepare-agent`, `report` | `initialize`, `verify` | Đo coverage |
| 6 | spotless-maven-plugin 3.12.0 | `check` | `verify` | Kiểm tra format theo google-java-format |
| 7 | maven-checkstyle-plugin 3.6.0 | `check` | `verify` | Kiểm tra luật đặt tên, độ phức tạp, lỗi dễ mắc |
| 8 | exec-maven-plugin 3.8.0 | (không có) | (gọi tay) | Chạy CLI: `exec:java` |

Cột "Gắn vào phase" là thông tin quan trọng nhất của bài, nên mục 3 sẽ giải thích nó từ gốc. Còn bây giờ, đi qua từng plugin.

#### (1) Enforcer: cửa bảo vệ ở ngay bước đầu

```xml
<execution>
  <id>enforce-versions</id>
  <goals><goal>enforce</goal></goals>
  <configuration>
    <rules>
      <requireJavaVersion><version>[25,)</version></requireJavaVersion>
      <requireMavenVersion><version>[3.9,)</version></requireMavenVersion>
    </rules>
  </configuration>
</execution>
```

- `[25,)` là cú pháp **khoảng phiên bản** của Maven: ngoặc vuông là "bao gồm", ngoặc tròn là "không bao gồm", bỏ trống vế phải là "không giới hạn trên". Vậy `[25,)` = "từ 25 trở lên".
- Execution này **không ghi `<phase>`**. Vậy nó chạy ở đâu? Ở **phase mặc định** mà tác giả plugin khai báo cho goal `enforce`, là `validate` (mục 3.3 chỉ cách tự kiểm tra).

**Vì sao cần?** Không có enforcer, chạy bằng JDK 21 sẽ nhận lỗi kiểu `release version 25 not supported` ở giữa bước biên dịch. Có enforcer, bạn nhận ngay ở bước đầu một câu rõ nghĩa, đại ý "Detected JDK ... is version 21.0.x which is not in the allowed range [25,)." Máy đang dùng để viết bài này có JDK 21, nên `./mvnw verify` dừng đúng ở đây.

#### (2) Compiler: warning cũng là lỗi

```xml
<configuration>
  <compilerArgs><arg>-Xlint:all</arg></compilerArgs>
  <failOnWarning>true</failOnWarning>
</configuration>
```

- `-Xlint:all` bật **mọi loại cảnh báo** của `javac`: kiểu thô (raw type), ép kiểu không kiểm tra (unchecked), dùng API deprecated, `switch` rơi xuống case sau...
- `failOnWarning` khiến `javac` chạy với `-Werror`: có cảnh báo là build đỏ.
- `<configuration>` đặt ở **cấp plugin** (không nằm trong một `<execution>`) nên áp dụng cho **cả hai** goal `compile` và `testCompile`. Test cũng phải sạch cảnh báo.

Ví dụ một dòng vô tình dùng kiểu thô (đã chạy thử với `javac -Xlint:all -Werror`):

```
Raw.java:5: warning: [rawtypes] found raw type: List
  List seats = new ArrayList();
  ^
error: warnings found and -Werror specified
```

**Đánh đổi:** cảnh báo là nơi bug hay trốn. Bắt sửa từ đầu thì rẻ; để dồn tới 200 cảnh báo thì không ai đọc nữa. Cái giá là đôi khi phải thêm `@SuppressWarnings("unchecked")` có chủ đích, đặt ở phạm vi **hẹp nhất** có thể, kèm comment giải thích.

#### (3) Surefire: chạy test

Chỉ ghim phiên bản, không cấu hình gì thêm. Surefire tự tìm class test theo quy ước tên (mặc định gồm `**/Test*.java`, `**/*Test.java`, `**/*Tests.java`, `**/*TestCase.java`), tự nhận ra JUnit Platform qua classpath (log CI in: `Using auto detected provider ...JUnitPlatformProvider`), chạy test, rồi ghi báo cáo vào `target/surefire-reports/`: mỗi class test một file `TEST-<tên class>.xml` và một file `.txt`.

#### (4) Jar: đóng gói, và một cái bẫy đã được ghi chú sẵn

```xml
<archive>
  <manifest><mainClass>${main.class}</mainClass></manifest>
</archive>
```

Dòng này ghi `Main-Class: io.tickethub.TicketHubApp` vào `META-INF/MANIFEST.MF` trong jar, để `java -jar target/tickethub-0.1.0-SNAPSHOT.jar` biết bắt đầu từ class nào.

Nhưng comment trong POM có ghi: *"sẽ cần đóng gói kèm dependency ở mốc sau"*. Vì sao? Jar này chỉ chứa **class của TicketHub**, không chứa picocli. Mà `java -jar` **bỏ qua** cờ `-cp`, chỉ tìm class trong jar và trong `Class-Path` của manifest. Kết quả (đã tái hiện bằng một jar dựng tay từ đúng `TicketHubApp.java`, xem Bài 4):

```
Exception in thread "main" java.lang.NoClassDefFoundError: picocli/CommandLine
	at io.tickethub.TicketHubApp.newCommandLine(TicketHubApp.java:37)
	at io.tickethub.TicketHubApp.main(TicketHubApp.java:32)
Caused by: java.lang.ClassNotFoundException: picocli.CommandLine
```

Ở M0, bạn chạy CLI bằng `exec:java` (plugin 8), nên chưa vướng. Khi cần phát hành một file chạy được, bạn sẽ chọn giữa "fat jar" (maven-shade-plugin hoặc maven-assembly-plugin gộp mọi dependency vào một jar) và "jar + thư mục lib". Đó là quyết định của mốc sau, không phải bây giờ.

#### (5) JaCoCo: đo coverage bằng một "điệp viên" trong JVM

JaCoCo có hai execution:

1. **`prepare-agent`** (phase mặc định `initialize`): không đo gì cả. Nó chỉ đặt property `argLine` thành `-javaagent:.../org.jacoco.agent-0.8.16-runtime.jar=destfile=.../target/jacoco.exec`. Surefire đọc `argLine` khi khởi động JVM chạy test. Một **Java agent** là thư viện được nạp trước `main`, có quyền sửa bytecode của mọi class lúc nạp. JaCoCo chèn bộ đếm vào từng nhánh code. Khi JVM test tắt, kết quả được ghi vào `target/jacoco.exec`.
2. **`report`** (ghi rõ phase `verify`): đọc `jacoco.exec`, so với class đã biên dịch, sinh báo cáo HTML ở `target/site/jacoco/index.html`.

> 💬 **Nói thật:** POM hiện **không có** goal `jacoco:check`. Coverage chỉ là **báo cáo**, không phải cổng chặn: coverage có thấp đến đâu, build vẫn xanh. Đặt ngưỡng (ví dụ 80% cho package `domain`) là việc có thể làm sau; bàn ở [G5.05](../gd5-kiem-thu/05-chat-luong-code.md).

#### (6) Spotless: format là việc của máy

```xml
<java>
  <googleJavaFormat><version>${google-java-format.version}</version></googleJavaFormat>
  <removeUnusedImports/>
  <trimTrailingWhitespace/>
  <endWithNewline/>
</java>
```

- Goal `check` (gắn vào `verify`) chỉ **kiểm tra**: file nào sai format thì in ra đoạn khác biệt và báo lỗi.
- Goal `apply` (bạn gọi tay: `./mvnw spotless:apply`) thì **sửa luôn** file.
- Mặc định Spotless xét cả `src/main/java` lẫn `src/test/java`. Log CI: `Spotless.Java is keeping 20 files clean`, đúng bằng số file `.java` trong `src/`.

Vì sao để máy làm? Tranh luận "dấu ngoặc xuống dòng hay không" trong code review là phí thời gian. Khi format do máy quyết, review chỉ còn bàn về nội dung.

#### (7) Checkstyle: luật về thiết kế và lỗi dễ mắc

```xml
<configLocation>config/checkstyle/checkstyle.xml</configLocation>
<includeTestSourceDirectory>true</includeTestSourceDirectory>
<consoleOutput>true</consoleOutput>
<failOnViolation>true</failOnViolation>
<violationSeverity>warning</violationSeverity>
```

- Bộ luật nằm trong `config/checkstyle/checkstyle.xml`. Comment đầu file nói rõ: format đã do Spotless lo, nên Checkstyle **chỉ giữ luật về đặt tên, thiết kế và lỗi dễ mắc**, ví dụ: `MethodLength` tối đa 40 dòng, `CyclomaticComplexity` tối đa 10, `NestedIfDepth` tối đa 2, `NeedBraces`, `IllegalCatch` (cấm `catch (Exception e)`), `FinalClass`, `VisibilityModifier`.
- `includeTestSourceDirectory`: test cũng phải theo luật.
- `violationSeverity=warning` + `failOnViolation=true`: vi phạm từ mức warning trở lên là build đỏ. Trong file luật, `severity` được đặt là `error`, nên mọi vi phạm đều tính.
- Ngoài việc in ra console, plugin ghi kết quả vào `target/checkstyle-result.xml`. CI tải file này lên làm artifact ([G1.05](05-ci.md)).

Spotless và Checkstyle **không trùng việc**: Spotless lo hình thức (khoảng trắng, xuống dòng, thứ tự import), Checkstyle lo cấu trúc (method quá dài, `if` lồng quá sâu, thiếu ngoặc nhọn).

#### (8) Exec: chạy CLI mà không cần đóng gói

Không có `<executions>`, nên plugin này **không bao giờ tự chạy** trong lifecycle. Bạn gọi tay:

```bash
./mvnw -q compile exec:java -Dexec.args="--help"
```

`exec:java` chạy `main` của `${main.class}` **ngay trong JVM của Maven**, với classpath gồm `target/classes` và các dependency. Vì vậy nó không vướng lỗi thiếu picocli như `java -jar`.

---

## 3. Lifecycle, phase, goal: Maven chạy thế nào bên trong

### 3.1. Ví dụ đời thường: tiệm rửa xe tự động

Một tiệm rửa xe có **một băng chuyền cố định** đi qua các trạm theo thứ tự: *xịt nước → xà phòng → chải → xả → sấy*. Xe vào là đi lần lượt qua các trạm, không đổi thứ tự.

Bản thân các trạm chỉ là **cái mốc**. Ở mỗi trạm có **nhân viên** đứng làm việc thật. Tiệm có thể thêm một nhân viên "đánh bóng vành" và đặt anh ta ở trạm *chải*. Băng chuyền không đổi, chỉ trạm đó có thêm người.

Khách có thể nói: "rửa tới trạm *xả* thôi, không cần sấy". Xe vẫn đi qua mọi trạm từ đầu tới *xả*.

| Tiệm rửa xe | Maven |
|---|---|
| Băng chuyền | **Lifecycle** |
| Trạm (cái mốc) | **Phase** |
| Nhân viên làm việc thật | **Goal** của một plugin (còn gọi là **mojo**) |
| Đặt nhân viên ở một trạm | **Binding**: gắn goal vào phase |
| "Rửa tới trạm xả" | `./mvnw <phase>`: chạy mọi phase từ đầu tới phase đó |

### 3.2. Ba lifecycle, và 23 phase của lifecycle `default`

Maven có **ba** lifecycle độc lập:

- **`clean`**: dọn dẹp. Phase chính là `clean`, xóa thư mục `target/`.
- **`default`**: build thật sự. Đây là lifecycle bạn dùng hằng ngày.
- **`site`**: sinh trang web tài liệu cho project. TicketHub không dùng.

Lifecycle `default` có **23 phase** theo thứ tự cố định (lấy từ mã nguồn Maven 3.10.2, lớp `DefaultLifecycleProvider`):

```
 1 validate                 9 generate-test-sources   17 package
 2 initialize              10 process-test-sources    18 pre-integration-test
 3 generate-sources        11 generate-test-resources 19 integration-test
 4 process-sources         12 process-test-resources  20 post-integration-test
 5 generate-resources      13 test-compile            21 verify
 6 process-resources       14 process-test-classes    22 install
 7 compile                 15 test                    23 deploy
 8 process-classes         16 prepare-package
```

Bạn không cần thuộc cả 23. Các phase hay gọi tay là `validate`, `compile`, `test`, `package`, `verify`, `install`, `deploy`. Các phase còn lại tồn tại để plugin có chỗ "đứng chen" vào đúng lúc, ví dụ một plugin sinh code Java từ file đặc tả sẽ gắn vào `generate-sources`, trước `compile`.

**Luật quan trọng nhất:** gọi một phase là chạy **mọi phase đứng trước nó** trong cùng lifecycle. `./mvnw verify` chạy phase 1 tới 21. `./mvnw test` chạy phase 1 tới 15.

Có thể gọi nhiều thứ một lúc: `./mvnw clean verify` chạy lifecycle `clean` tới phase `clean`, rồi lifecycle `default` tới `verify`.

### 3.3. Goal được gắn vào phase bằng ba cách

Phase chỉ là cái mốc. **Một phase không có goal nào gắn vào thì không làm gì cả.** Goal được gắn theo ba nguồn:

**Nguồn 1: binding mặc định theo `packaging`.** Với `packaging=jar`, Maven 3.10.2 tự gắn sẵn (đọc từ lớp `JarLifecycleMappingProvider` và file `plugin-versions.properties` trong `maven-core-3.10.2.jar`):

| Phase | Goal mặc định | Phiên bản plugin mặc định của Maven 3.10.2 |
|---|---|---|
| `process-resources` | `resources:resources` | 3.5.0 |
| `compile` | `compiler:compile` | 3.16.0 |
| `process-test-resources` | `resources:testResources` | 3.5.0 |
| `test-compile` | `compiler:testCompile` | 3.16.0 |
| `test` | `surefire:test` | 3.6.1 |
| `package` | `jar:jar` | 3.5.1 |
| `install` | `install:install` | 3.2.0 |
| `deploy` | `deploy:deploy` | 3.2.0 |

Vì vậy POM của TicketHub chỉ cần **khai báo** compiler, surefire, jar (để ghim phiên bản và thêm cấu hình), không cần viết `<executions>` cho chúng. Chúng đã có chỗ trên băng chuyền.

Để ý: POM **không** ghim `maven-resources-plugin`. Phiên bản 3.5.0 đến từ chính Maven 3.10.2. Build vẫn lặp lại được, vì wrapper ghim phiên bản Maven (mục 5). Nhưng nếu một ngày bạn nâng Maven, phiên bản resources-plugin có thể đổi theo mà không ai để ý. Muốn chặt hơn thì ghim nó trong POM.

**Nguồn 2: `<phase>` ghi rõ trong `<execution>`.** Ví dụ `jacoco:report`, `spotless:check`, `checkstyle:check` đều ghi `<phase>verify</phase>`.

**Nguồn 3: phase mặc định do tác giả plugin khai báo.** Execution không ghi `<phase>` thì Maven tra **mô tả plugin** (plugin descriptor), file `META-INF/maven/plugin.xml` nằm trong jar của plugin. Đây là đoạn thật trong `maven-enforcer-plugin-3.7.0.jar`:

```xml
<mojo>
  <goal>enforce</goal>
  ...
  <phase>validate</phase>
```

Tương tự, `jacoco:prepare-agent` có phase mặc định `initialize`. Bạn có thể tự kiểm tra bằng help plugin:

```bash
./mvnw help:describe -Dplugin=enforcer -Ddetail
```

Nếu một execution không ghi `<phase>` **và** goal cũng không có phase mặc định, execution đó sẽ không bao giờ chạy trong lifecycle. Một lỗi cấu hình âm thầm.

### 3.4. Nhiều goal cùng một phase thì chạy theo thứ tự nào?

Phase `verify` của TicketHub có **ba** goal. Luật: các execution cùng phase chạy **theo thứ tự xuất hiện trong POM**. Trong `pom.xml`, JaCoCo (dòng 136) đứng trước Spotless (dòng 158), Spotless đứng trước Checkstyle (dòng 184). Vậy `verify` chạy `jacoco:report → spotless:check → checkstyle:check`. Log CI thật ở mục 4.2 xác nhận đúng thứ tự này.

### 3.5. Gọi thẳng một goal

Ngoài phase, bạn có thể gọi trực tiếp một goal theo dạng `<tiền tố>:<goal>`:

```bash
./mvnw spotless:apply      # chỉ chạy đúng goal này, không chạy phase nào
./mvnw checkstyle:check
./mvnw dependency:tree
```

Gọi goal trực tiếp thì **không** kéo theo các phase trước. Đó là lý do lệnh chạy CLI phải có `compile` đứng trước: `./mvnw -q compile exec:java`. Thiếu `compile`, `exec:java` có thể chạy với class cũ trong `target/`, hoặc báo không tìm thấy class.

**Tiền tố** (`spotless`, `exec`, `dependency`) được Maven dịch ra plugin thật bằng cách tra các plugin khai báo trong POM, rồi tới các nhóm plugin mặc định (`org.apache.maven.plugins`, `org.codehaus.mojo`). `dependency` và `help` không có trong POM của TicketHub nhưng vẫn gọi được, vì chúng thuộc nhóm `org.apache.maven.plugins`.

> ✅ **Tự kiểm tra 3:** (a) `./mvnw package` có chạy test không? (b) `./mvnw spotless:check` có biên dịch code không? (c) Nếu bạn xóa dòng `<phase>verify</phase>` của execution `spotless-check`, nó còn chạy trong `verify` không?
> <details><summary>Đáp án</summary>(a) Có. <code>package</code> (phase 17) đứng sau <code>test</code> (phase 15). Muốn bỏ chạy test thì thêm <code>-DskipTests</code> (vẫn biên dịch test) hoặc <code>-Dmaven.test.skip=true</code> (bỏ cả biên dịch test). Đừng biến chúng thành thói quen. (b) Không. Gọi goal trực tiếp không kéo theo phase nào. Spotless chỉ đọc file nguồn nên vẫn chạy được. (c) Vẫn chạy: phase mặc định của <code>spotless:check</code> trong plugin descriptor là <code>verify</code>. Dòng <code>&lt;phase&gt;</code> trong POM chỉ làm ý định rõ ràng hơn.</details>

---

## 4. `./mvnw verify` thật sự chạy gì?

### 4.1. Dự đoán từ POM

Ghép ba nguồn binding ở mục 3.3 lại, theo thứ tự phase, ta dự đoán được **11 execution**:

| # | Phase | Goal (execution id) | Nguồn binding | Làm gì |
|---|---|---|---|---|
| 1 | `validate` | `enforcer:enforce` (`enforce-versions`) | Phase mặc định của goal | JDK ≥ 25, Maven ≥ 3.9 |
| 2 | `initialize` | `jacoco:prepare-agent` (`prepare-agent`) | Phase mặc định của goal | Đặt `argLine` chứa `-javaagent` |
| 3 | `process-resources` | `resources:resources` (`default-resources`) | packaging `jar` | Chép `src/main/resources` vào `target/classes`. Repo chưa có thư mục này nên bỏ qua |
| 4 | `compile` | `compiler:compile` (`default-compile`) | packaging `jar` | `src/main/java` → `target/classes` |
| 5 | `process-test-resources` | `resources:testResources` (`default-testResources`) | packaging `jar` | Tương tự cho test |
| 6 | `test-compile` | `compiler:testCompile` (`default-testCompile`) | packaging `jar` | `src/test/java` → `target/test-classes` |
| 7 | `test` | `surefire:test` (`default-test`) | packaging `jar` | Chạy test có JaCoCo agent, ghi `target/surefire-reports/` và `target/jacoco.exec` |
| 8 | `package` | `jar:jar` (`default-jar`) | packaging `jar` | `target/tickethub-0.1.0-SNAPSHOT.jar` |
| 9 | `verify` | `jacoco:report` (`report`) | `<phase>` trong POM | `target/site/jacoco/` |
| 10 | `verify` | `spotless:check` (`spotless-check`) | `<phase>` trong POM | Kiểm tra format |
| 11 | `verify` | `checkstyle:check` (`checkstyle-check`) | `<phase>` trong POM | Kiểm tra luật, ghi `target/checkstyle-result.xml` |

Các execution do packaging gắn mặc định có id dạng `default-<goal>`. Execution bạn tự khai báo thì mang `<id>` bạn đặt.

Nếu một goal thất bại, Maven **dừng ngay**, các goal sau không chạy. Vì thế enforcer đứng đầu là có chủ đích: sai JDK thì không tốn thời gian biên dịch.

### 4.2. Đối chiếu với log thật

Đây là log rút gọn của lần chạy CI cho commit `test(domain): cover full seat transition matrix (#34)` trên `main` (lấy bằng `gh run view 46670494264 --log`; cách đọc log CI ở [G1.05](05-ci.md)):

```
[INFO] Building TicketHub 0.1.0-SNAPSHOT
[INFO] --------------------------------[ jar ]---------------------------------
[INFO] --- enforcer:3.7.0:enforce (enforce-versions) @ tickethub ---
[INFO] Rule 0: org.apache.maven.enforcer.rules.version.RequireJavaVersion passed
[INFO] Rule 1: org.apache.maven.enforcer.rules.version.RequireMavenVersion passed
[INFO] --- jacoco:0.8.16:prepare-agent (prepare-agent) @ tickethub ---
[INFO] argLine set to -javaagent:/home/runner/.m2/repository/org/jacoco/org.jacoco.agent/0.8.16/org.jacoco.agent-0.8.16-runtime.jar=destfile=/home/runner/work/tickethub/tickethub/target/jacoco.exec
[INFO] --- resources:3.5.0:resources (default-resources) @ tickethub ---
[INFO] skip non existing resourceDirectory /home/runner/work/tickethub/tickethub/src/main/resources
[INFO] --- compiler:3.16.0:compile (default-compile) @ tickethub ---
[INFO] Compiling 15 source files with javac [debug release 25] to target/classes
[INFO] --- resources:3.5.0:testResources (default-testResources) @ tickethub ---
[INFO] --- compiler:3.16.0:testCompile (default-testCompile) @ tickethub ---
[INFO] Compiling 5 source files with javac [debug release 25] to target/test-classes
[INFO] --- surefire:3.6.1:test (default-test) @ tickethub ---
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, ... -- in io.tickethub.TicketHubAppTest
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, ... -- in io.tickethub.domain.SeatTest
[INFO] Tests run: 28, Failures: 0, Errors: 0, Skipped: 0, ... -- in io.tickethub.domain.SeatCodeTest
[INFO] Tests run: 14, Failures: 0, Errors: 0, Skipped: 0, ... -- in io.tickethub.domain.SeatTransitionTest
[INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0, ... -- in io.tickethub.domain.MoneyTest
[INFO] Tests run: 75, Failures: 0, Errors: 0, Skipped: 0
[INFO] --- jar:3.5.1:jar (default-jar) @ tickethub ---
[INFO] Building jar: /home/runner/work/tickethub/tickethub/target/tickethub-0.1.0-SNAPSHOT.jar
[INFO] --- jacoco:0.8.16:report (report) @ tickethub ---
[INFO] Analyzed bundle 'TicketHub' with 9 classes
[INFO] --- spotless:3.12.0:check (spotless-check) @ tickethub ---
[INFO] Spotless.Java is keeping 20 files clean - 0 needs changes to be clean, ...
[INFO] --- checkstyle:3.6.0:check (checkstyle-check) @ tickethub ---
[INFO] You have 0 Checkstyle violations.
[INFO] BUILD SUCCESS
[INFO] Total time:  13.113 s
```

Đối chiếu từng dòng `--- tiền-tố:phiên-bản:goal (execution id) @ artifactId ---` với bảng 4.1: **khớp đủ 11 dòng, đúng thứ tự**. Đây là cách đọc log Maven: mỗi dòng `---` là một execution bắt đầu.

Vài con số đáng giải thích:

- **15 file nguồn, 9 class được JaCoCo phân tích.** `src/main/java` có 15 file `.java`, nhưng 6 file là `package-info.java` (chỉ chứa javadoc cho package, không sinh class có code). Còn lại 9 class thật.
- **75 test, trong khi chỉ có 33 dòng `@Test`.** Đếm bằng `grep` ([G1.06](06-linux-cli.md)) thấy 33 `@Test` và 6 `@ParameterizedTest`. Mỗi `@ParameterizedTest` chạy **một lần cho mỗi bộ dữ liệu**. Ví dụ `rejectsInvalidCodes` trong `SeatCodeTest` có 2 giá trị từ `@NullAndEmptySource` và 11 giá trị từ `@ValueSource`, tức 13 lần chạy. Surefire đếm **số lần chạy**, không đếm số method.

### 4.3. Hệ quả của thứ tự này (và đánh đổi)

1. **Spotless và Checkstyle chạy sau test.** Code sai format thì vẫn phải đợi biên dịch và chạy hết test mới biết. Ở M0, test chạy vài giây nên chấp nhận được. Khi bộ test chậm đi (M4 có integration test), có thể cân nhắc gắn `spotless:check` sớm hơn (ví dụ `validate`) để lỗi rẻ lộ ra trước. Đổi lại, nó sẽ chạy cả khi bạn chỉ gõ `./mvnw compile`.
2. **`./mvnw test` không kiểm tra format và lint.** Muốn chắc CI xanh thì phải chạy đúng lệnh CI: `./mvnw verify`.
3. **`verify` không đụng tới `~/.m2`.** Phase `install` (22) mới chép jar của TicketHub vào local repository. TicketHub là một project đứng một mình, chưa project nào khác cần dùng nó, nên `install` là việc thừa.

### 4.4. Các cờ dòng lệnh hay dùng

| Cờ | Ý nghĩa | Khi nào dùng |
|---|---|---|
| `-q` | Chỉ in lỗi | Chạy CLI qua `exec:java` cho gọn |
| `-B` / `--batch-mode` | Không hỏi tương tác, không in màu | CI |
| `-ntp` / `--no-transfer-progress` | Không in tiến độ tải từng file | CI, cho log gọn |
| `-o` / `--offline` | Không lên mạng, chỉ dùng `~/.m2` | Đi máy bay, mạng chập chờn |
| `-U` | Ép kiểm tra lại bản SNAPSHOT trên remote | Nghi bản SNAPSHOT cũ |
| `-e` / `-X` | In stack trace / in log debug rất chi tiết | Lỗi khó hiểu |
| `-Dtest=SeatTest` | Surefire chỉ chạy class này (`-Dtest=SeatTest#newSeatIsAvailable` cho một method) | Đang sửa một test |
| `-DskipTests` | Biên dịch test nhưng không chạy | Hiếm khi; không dùng để "cho xanh" |
| `-D<property>=<giá trị>` | Đặt property, ghi đè giá trị trong POM | `-Dexec.args="--help"` |

---

## 5. Maven Wrapper: "tôi không cài Maven mà vẫn chạy được"

### 5.1. Bài toán

Không có wrapper, README phải ghi "cài Maven 3.9 trở lên". Người A cài 3.9.11, người B cài 3.10.2, máy CI có bản gì dùng bản đó. Mỗi bản Maven lại mang theo phiên bản plugin mặc định khác nhau (mục 3.3), nên cùng một POM có thể build ra kết quả khác nhau.

**Maven Wrapper** giải quyết bằng cách commit vào repo **một script nhỏ** biết tự tải đúng phiên bản Maven mà project cần.

### 5.2. Ba file trong repo

```
mvnw                                   script cho Linux/macOS/Git Bash (mode 100755 trong Git)
mvnw.cmd                               script cho Windows cmd/PowerShell
.mvn/wrapper/maven-wrapper.properties  cấu hình
```

```properties
wrapperVersion=3.3.4
distributionType=only-script
distributionUrl=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.10.2/apache-maven-3.10.2-bin.zip
```

- `distributionUrl`: tải Maven **3.10.2** từ Maven Central.
- `distributionType=only-script`: không cần file `maven-wrapper.jar`, script tự lo tải. (Kiểu cũ cần một file jar nhỏ trong `.mvn/wrapper/`, và `.gitignore` của TicketHub vẫn chặn file đó để không ai lỡ commit.)

### 5.3. Từ lúc gõ `./mvnw verify` tới lúc Maven chạy

Đọc file `mvnw` (295 dòng), luồng chính như sau:

```
./mvnw verify
   │
   ▼
① Đọc .mvn/wrapper/maven-wrapper.properties → lấy distributionUrl
   │
   ▼
② Tính thư mục cài: ~/.m2/wrapper/dists/apache-maven-3.10.2/<băm của URL>
   │      (hàm hash_string trong script, cùng công thức với String.hashCode của Java)
   ▼
③ Thư mục đó đã tồn tại?
   ├── Có  ──► exec ~/.m2/wrapper/dists/.../bin/mvn verify      (lần thứ hai trở đi: tức thì)
   └── Chưa
         ▼
④ Tải file zip bằng wget, nếu không có thì curl, nếu không có nữa thì
   tự biên dịch một Downloader.java nhỏ và tải bằng Java
         ▼
⑤ Nếu properties có distributionSha256Sum thì kiểm tra SHA-256 (TicketHub chưa đặt)
         ▼
⑥ Giải nén vào thư mục tạm, rồi chuyển vào thư mục ở bước ②
         ▼
⑦ exec bin/mvn verify
```

Kiểm chứng trên máy viết bài: thư mục `~/.m2/wrapper/dists/apache-maven-3.10.2/` có đúng một thư mục con tên `56124771`. Chạy lại hàm `hash_string` của `mvnw` với URL trong properties cũng ra `56124771`. Băm URL (thay vì chỉ dùng số phiên bản) để hai project dùng hai nguồn tải khác nhau cho cùng phiên bản không giẫm lên nhau.

`exec` ở bước ⑦ nghĩa là **thay** tiến trình shell bằng tiến trình Maven ([G1.06](06-linux-cli.md)), nên mã thoát của `./mvnw` chính là mã thoát của Maven. CI dựa vào đó để biết build xanh hay đỏ.

Muốn nhìn tận mắt các bước: `MVNW_VERBOSE=true ./mvnw -v`.

### 5.4. Wrapper ghim Maven, không ghim JDK

Wrapper tìm Java qua biến `JAVA_HOME`, nếu không có thì qua `java` trong `PATH`. Nó **không** tải JDK. Vì vậy mới cần enforcer: wrapper đảm bảo đúng Maven, enforcer đảm bảo đúng JDK. Trên CI, bước `setup-java` cài JDK 25 trước khi gọi `./mvnw` ([G1.05](05-ci.md)).

> 💬 **Nói thật về an toàn:** không có `distributionSha256Sum` thì wrapper tin bất cứ thứ gì server trả về qua HTTPS. Rủi ro thấp (Maven Central dùng HTTPS), nhưng thêm dòng checksum là cách rẻ để chống trường hợp file bị tráo. Đây là ý tưởng "chuỗi cung ứng phần mềm" ở [G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md).

---

## 6. Local repository `~/.m2` và cách Maven tải thư viện

### 6.1. Bố cục: GAV thành đường dẫn

Mọi thứ Maven tải về nằm trong **local repository**, mặc định là `~/.m2/repository` (trên Windows: `C:\Users\<tên>\.m2\repository`). Đường dẫn được ghép từ GAV: dấu `.` trong groupId thành `/`.

```
info.picocli:picocli:4.7.7
        ▼
~/.m2/repository/info/picocli/picocli/4.7.7/
├── picocli-4.7.7.jar          ← code
├── picocli-4.7.7.jar.sha1     ← checksum của jar
├── picocli-4.7.7.pom          ← "công thức" của chính picocli: nó cần gì
├── picocli-4.7.7.pom.sha1
└── _remote.repositories       ← ghi chú nội bộ: tải từ repository nào
```

Plugin cũng là thư viện, nên cũng nằm ở đây: `~/.m2/repository/org/apache/maven/plugins/maven-enforcer-plugin/3.7.0/`. Bản Maven do wrapper tải thì nằm riêng ở `~/.m2/wrapper/dists/`.

### 6.2. Thuật toán tải một dependency

Khi cần `info.picocli:picocli:4.7.7`:

1. Tìm trong `~/.m2/repository/info/picocli/picocli/4.7.7/`. **Có rồi thì dùng luôn**, không lên mạng. Bản phát hành không bao giờ đổi nội dung, nên không cần kiểm tra lại.
2. Chưa có thì hỏi lần lượt các **remote repository**. Mặc định chỉ có Maven Central, địa chỉ `https://repo.maven.apache.org/maven2/`, và đường dẫn trên server ghép từ GAV giống hệt ở máy bạn.
3. Tải file **`.pom` trước**. Đọc nó để biết picocli cần thư viện gì nữa, rồi lặp lại thuật toán cho từng thư viện đó (mục 7).
4. Tải file `.jar`, tải `.sha1`, tính SHA-1 của jar vừa tải và so sánh. Lệch thì Maven cảnh báo hoặc báo lỗi (tùy cấu hình), vì file có thể hỏng giữa đường.
5. Cất vào `~/.m2` cho lần sau.

Kiểm chứng bước 4 bằng tay trên máy viết bài:

```bash
$ cat ~/.m2/repository/info/picocli/picocli/4.7.7/picocli-4.7.7.jar.sha1
82bcae3dc45ddeb08b4954e2f596772a42219715
$ sha1sum ~/.m2/repository/info/picocli/picocli/4.7.7/picocli-4.7.7.jar
82bcae3dc45ddeb08b4954e2f596772a42219715 *picocli-4.7.7.jar
```

### 6.3. Hệ quả thực tế

- **Lần build đầu tiên chậm** (tải hàng chục MB plugin và thư viện), các lần sau nhanh. CI không có `~/.m2` sẵn, nên phải **cache** thư mục này giữa các lần chạy ([G1.05](05-ci.md)). Log CI cho thấy cache Maven của TicketHub nặng khoảng 69 MB.
- **`~/.m2` dùng chung cho mọi project trên máy.** Project A tải JUnit 6.1.3 rồi thì project B không phải tải lại.
- **Cache hỏng thì xóa đúng thư mục đó.** Mất điện giữa lúc tải có thể để lại jar dở dang. Triệu chứng: lỗi kiểu `invalid LOC header` hoặc `zip END header not found`. Cách sửa: xóa thư mục phiên bản đó (ví dụ `~/.m2/repository/info/picocli/picocli/4.7.7/`) rồi build lại. Xóa cả `~/.m2/repository` cũng được nhưng sẽ phải tải lại mọi thứ.

### 6.4. SNAPSHOT và `settings.xml`

- Với **SNAPSHOT** của người khác (ví dụ `foo:bar:2.0-SNAPSHOT`), Maven mặc định kiểm tra bản mới trên remote **mỗi ngày một lần**. Cờ `-U` ép kiểm tra ngay.
- File `~/.m2/settings.xml` (không bắt buộc, TicketHub không cần) dùng để cấu hình theo **máy** chứ không theo project: mirror (công ty dùng Nexus/Artifactory nội bộ thay cho Central), tài khoản đăng nhập repository riêng, proxy. Mật khẩu để trong `settings.xml` của máy, **không bao giờ** trong `pom.xml` (vì `pom.xml` được commit).

---

## 7. Cây dependency và xung đột phiên bản

### 7.1. Dependency bắc cầu và cách scope lan truyền

Bạn khai báo 3 dependency, nhưng classpath test có 12 jar. 9 jar còn lại là **dependency bắc cầu** (transitive): thư viện của thư viện.

Dựng từ các file `.pom` trong `~/.m2` (định dạng giống output của `./mvnw dependency:tree`):

```
io.tickethub:tickethub:jar:0.1.0-SNAPSHOT
+- info.picocli:picocli:jar:4.7.7:compile
+- org.junit.jupiter:junit-jupiter:jar:6.1.3:test
|  +- org.junit.jupiter:junit-jupiter-api:jar:6.1.3:test
|  |  +- org.opentest4j:opentest4j:jar:1.3.0:test
|  |  +- org.junit.platform:junit-platform-commons:jar:6.1.3:test
|  |  +- org.apiguardian:apiguardian-api:jar:1.1.2:test
|  |  \- org.jspecify:jspecify:jar:1.0.0:test
|  +- org.junit.jupiter:junit-jupiter-params:jar:6.1.3:test
|  \- org.junit.jupiter:junit-jupiter-engine:jar:6.1.3:test
|     \- org.junit.platform:junit-platform-engine:jar:6.1.3:test
\- org.assertj:assertj-core:jar:3.27.7:test
   \- net.bytebuddy:byte-buddy:jar:1.18.3:test
```

Hãy chạy `./mvnw dependency:tree` trên máy có JDK 25 để đối chiếu. `dependency:tree` chỉ in mỗi thư viện **một lần**: `opentest4j` cũng là dependency của `junit-platform-engine`, nhưng đã in dưới `junit-jupiter-api` nên không in lại.

Để ý cột scope cuối mỗi dòng. Trong file `junit-jupiter-6.1.3.pom`, `junit-jupiter-engine` có scope `runtime`, nhưng trong cây của TicketHub nó thành `test`. Vì sao? Scope **lan truyền** theo bảng sau (hàng: scope bạn khai báo; cột: scope trong POM của thư viện đó):

| Bạn khai báo ↓ / thư viện khai báo → | `compile` | `runtime` | `provided` | `test` |
|---|---|---|---|---|
| `compile` | compile | runtime | (bỏ) | (bỏ) |
| `runtime` | runtime | runtime | (bỏ) | (bỏ) |
| `test` | test | test | (bỏ) | (bỏ) |
| `provided` | provided | provided | (bỏ) | (bỏ) |

Hai hệ quả:

- Mọi thứ đi qua một dependency `test` đều thành `test`. Thư viện test không bao giờ rò sang code chính.
- Dependency `provided` và `test` của thư viện khác **không** được kéo theo. Ví dụ: `assertj-core-3.27.7.pom` có khai báo `junit-jupiter-api` **5.14.1**, nhưng với scope `provided` và `optional`. Vì vậy nó không xuất hiện trong cây của TicketHub, và không xung đột với bản 6.1.3.

### 7.2. Xung đột: hai đường, hai phiên bản

Khi cùng một thư viện xuất hiện ở hai chỗ trong cây với hai phiên bản khác nhau, Maven **phải chọn đúng một**, vì classpath không thể có hai class `picocli.CommandLine`. Luật chọn gọi là **dependency mediation**:

1. **Gần nhất thắng** (nearest wins): bản nằm ở độ sâu nhỏ hơn trong cây được chọn.
2. **Cùng độ sâu thì khai báo trước thắng**: theo thứ tự trong `<dependencies>`.

Chú ý: Maven **không** chọn bản mới nhất. Đây là điều người mới hay đoán sai.

**Ví dụ A** (thư viện giả định để minh họa). Bạn thêm `com.example:table-printer:1.0` để in sơ đồ ghế đẹp hơn, và nó cần `picocli:4.6.2`:

```
tickethub
├── picocli:4.7.7                  độ sâu 1  ✅ được chọn
└── table-printer:1.0
    └── picocli:4.6.2              độ sâu 2  ✗ bị bỏ ("omitted for conflict")
```

May mắn: bản được chọn là bản mới. Nếu `table-printer` gọi một method đã bị xóa ở 4.7.x thì sẽ hỏng lúc chạy, nhưng với thay đổi phiên bản nhỏ thì thường ổn.

**Ví dụ B**, nguy hiểm hơn. Hai thư viện giả định cùng độ sâu cần hai bản khác nhau của `jackson-databind`:

```
tickethub
├── report-lib:1.0          (khai báo trước)
│   └── jackson-databind:2.15.0     độ sâu 2  ✅ được chọn vì khai báo trước
└── json-file-store:1.0
    └── jackson-databind:2.18.0     độ sâu 2  ✗ bị bỏ
```

`json-file-store` được viết và test với 2.18.0, giờ lại chạy với 2.15.0. Nếu nó gọi một method chỉ có từ 2.16, **biên dịch vẫn xanh** (vì code của TicketHub không gọi method đó), nhưng lúc chạy nổ:

```
java.lang.NoSuchMethodError: 'void com.fasterxml.jackson.databind....'
```

Đây là kiểu lỗi đáng sợ nhất: chỉ lộ ra khi đúng đoạn code đó được chạy.

### 7.3. Sửa xung đột

| Cách | Làm thế nào | Khi nào dùng |
|---|---|---|
| **Ghim trong `dependencyManagement`** | Thêm `jackson-databind` với `<version>2.18.0</version>` vào `<dependencyManagement>` | Cách chuẩn: một chỗ quyết định phiên bản cho cả cây |
| **Import BOM** | Nếu thư viện có BOM (Jackson có `jackson-bom`), import như JUnit | Họ thư viện nhiều module phải đồng bộ |
| **Khai báo trực tiếp** | Thêm `jackson-databind:2.18.0` vào `<dependencies>`, nó thành độ sâu 1 và thắng | Nhanh, nhưng khai báo một thứ code của bạn không dùng trực tiếp là gây hiểu nhầm |
| **`<exclusions>`** | Trong dependency `report-lib`, loại `jackson-databind` ra | Khi chắc chắn một nhánh không cần nó |

Đây chính là việc `junit-bom` đang làm âm thầm cho TicketHub: dù sau này có thư viện test nào kéo `junit-platform-commons` bản khác về, `dependencyManagement` vẫn ép về `6.1.3`.

**Công cụ phát hiện:**

```bash
./mvnw dependency:tree                                          # xem cả cây
./mvnw dependency:tree -Dincludes=com.fasterxml.jackson.core    # chỉ nhánh có Jackson
./mvnw help:effective-pom                                       # POM sau khi Maven ghép mọi thứ
```

Enforcer cũng có luật `dependencyConvergence`: build đỏ nếu cây có hai phiên bản khác nhau của cùng một thư viện mà chưa được ghim. TicketHub chưa bật, vì cây hiện tại không có xung đột nào.

> ✅ **Tự kiểm tra 7:** Cây sau, Maven chọn bản nào của `X`?
> ```
> app
> ├── A:1.0 → B:1.0 → X:3.0
> ├── C:1.0 → X:1.0
> └── D:1.0 → X:2.0
> ```
> <details><summary>Đáp án</summary><code>X:1.0</code>. <code>X:3.0</code> ở độ sâu 3. <code>X:1.0</code> và <code>X:2.0</code> cùng độ sâu 2, <code>C</code> khai báo trước <code>D</code>, nên <code>X:1.0</code> thắng. Bản cũ nhất lại được chọn: đúng kiểu bất ngờ khiến người ta phải ghim phiên bản bằng <code>dependencyManagement</code>.</details>

---

## 8. Đọc lỗi build

Mọi lần build đỏ đều kết thúc bằng một khối giống nhau:

```
[INFO] BUILD FAILURE
[ERROR] Failed to execute goal <groupId>:<artifactId>:<phiên bản>:<goal> (<execution id>) on project tickethub: <lý do>
```

Phần `<artifactId>:<goal>` cho biết **ai** báo lỗi, từ đó biết **loại** lỗi. Đừng đọc từ dưới lên rồi hoảng: hãy tìm dòng `[ERROR]` **đầu tiên**, các dòng sau thường là hệ quả.

| Plugin báo lỗi | Nghĩa là | Dấu hiệu trong log | Tái hiện và sửa |
|---|---|---|---|
| `maven-enforcer-plugin` | Sai JDK hoặc Maven | `Detected JDK ... which is not in the allowed range [25,)` | `java -version`; cài JDK 25, đặt `JAVA_HOME` |
| `maven-compiler-plugin` | Lỗi biên dịch, hoặc có warning | `error: ...`, hoặc `warnings found and -Werror specified` | `./mvnw compile`; đọc dòng `warning:` phía trên |
| `maven-surefire-plugin` | Test hỏng | `Tests run: ..., Failures: 1` và `There are test failures` | Mở `target/surefire-reports/<Class>.txt`; `./mvnw test -Dtest=<Class>` |
| `spotless-maven-plugin` | Sai format | `The following files had format violations:` kèm diff, cuối là `Run 'mvn spotless:apply' to fix these violations.` | `./mvnw spotless:apply` rồi commit |
| `maven-checkstyle-plugin` | Vi phạm luật | Mỗi vi phạm một dòng có tên file, số dòng, tên luật và thông báo; cuối là `You have N Checkstyle violations.` | Sửa code theo luật (không có lệnh tự sửa) |

Hai ví dụ thông báo của Checkstyle (mẫu câu lấy từ file `messages.properties` trong jar Checkstyle; tên method `hold` chỉ để minh họa):

```
MethodLength: Method hold length is 45 lines (max allowed is 40).
NeedBraces: 'if' construct must use '{}'s.
```

`[WARNING]` thì **không** làm build đỏ. Ví dụ log CI của TicketHub có một dòng `[WARNING] Could not transfer metadata ... jvnet-nexus-releases ...`: Maven thử hỏi một repository cũ (được khai báo trong POM của một thư viện nào đó) và thất bại, nhưng không cần gì ở đó nên build vẫn xanh. Biết phân biệt cảnh báo vô hại với lỗi thật giúp bạn không mất buổi tối đuổi theo cái bóng.

---

## 9. Luyện tập

Làm trong một thư mục nháp ngoài repo khi cần tạo file. Các bài cần JDK 25 có ghi rõ; nếu máy bạn chỉ có JDK 21 thì làm các bài còn lại, vì chúng không cần Maven chạy.

### Bài 1: dự đoán kế hoạch chạy (giấy và bút)

Không chạy gì cả. Dựa vào mục 3–4, viết ra danh sách goal (theo thứ tự) mà mỗi lệnh sau sẽ chạy:

1. `./mvnw validate`
2. `./mvnw test`
3. `./mvnw package -DskipTests`
4. `./mvnw clean spotless:apply`

<details>
<summary>Đáp án</summary>

1. `enforcer:enforce`. Chỉ một goal, vì `validate` là phase đầu tiên.
2. 7 goal: `enforcer:enforce`, `jacoco:prepare-agent`, `resources:resources`, `compiler:compile`, `resources:testResources`, `compiler:testCompile`, `surefire:test`.
3. 8 goal như bảng 4.1 từ #1 đến #8. `surefire:test` **vẫn được gọi**, chỉ là nó thấy `skipTests` nên in "Tests are skipped" rồi thoát. Biên dịch test vẫn chạy.
4. `clean:clean` (lifecycle `clean`), rồi `spotless:apply`. Không biên dịch gì, vì `spotless:apply` là goal gọi trực tiếp.

</details>

### Bài 2: đối chiếu với log thật (cần JDK 25)

Chạy `./mvnw verify | tee build.log`, rồi đếm số execution:

```bash
grep -c '^\[INFO\] --- ' build.log
```

**Kết quả mong đợi:** `11`. Liệt kê chúng bằng `grep '^\[INFO\] --- ' build.log | awk '{print $3}'` và so với bảng 4.1. Nếu không có JDK 25: làm bài này trên log của một lần chạy CI, theo cách lấy log trong [G1.05](05-ci.md).

### Bài 3: làm đỏ build theo ba cách (cần JDK 25, làm trên nhánh nháp rồi bỏ đi)

1. Trong `Seat.java`, thêm hai dấu cách vào đầu một dòng. Chạy `./mvnw verify`.
2. Hoàn tác. Trong một method `void`, thêm một câu `if` một dòng không có ngoặc nhọn, ví dụ `if (status == SeatStatus.BOOKED) return;`. Chạy `./mvnw spotless:apply verify`.
3. Hoàn tác. Thêm một field `java.util.List rawSeats = new java.util.ArrayList();`. Chạy `./mvnw verify`.

Với mỗi lần: plugin nào báo lỗi? Ở goal thứ mấy trong 11? Test có kịp chạy không?

<details>
<summary>Đáp án</summary>

1. `spotless:check` (goal #10). Test **đã chạy xong** và xanh trước đó. Sửa: `./mvnw spotless:apply`.
2. `spotless:apply` chỉ sửa khoảng trắng và xuống dòng; nó không thêm ngoặc nhọn. Build đỏ ở `checkstyle:check` (goal #11), luật `NeedBraces`. Phải tự sửa code. Đây là ví dụ rõ nhất về việc Spotless và Checkstyle làm hai việc khác nhau.
3. `compiler:compile` (goal #4) với `warning: [rawtypes] found raw type` rồi `warnings found and -Werror specified`. Test **không** chạy, vì build dừng ở #4.

Cuối bài: `git restore .` hoặc xóa nhánh nháp.

</details>

### Bài 4: tái hiện lỗi "jar thiếu dependency" (chạy được với JDK 21)

Trong thư mục nháp (ví dụ `~/maven-lab`), dùng đúng file `TicketHubApp.java` của repo và jar picocli trong `~/.m2`:

```bash
REPO=/đường/dẫn/tới/tickethub
PC=~/.m2/repository/info/picocli/picocli/4.7.7/picocli-4.7.7.jar   # cần đã có trong ~/.m2
javac -d classes -cp "$PC" "$REPO/src/main/java/io/tickethub/TicketHubApp.java"
printf 'Main-Class: io.tickethub.TicketHubApp\n' > manifest.txt
jar cfm app.jar manifest.txt -C classes .
java -jar app.jar --version
java -cp "app.jar:$PC" io.tickethub.TicketHubApp --version     # Windows: dùng ; thay cho :
```

(Không có `--release 25` vì JDK 21 không biên dịch được ra bytecode 25. Lệnh `javac` mặc định dùng phiên bản của chính JDK đang chạy.)

**Kết quả mong đợi:** lệnh `java -jar` in `NoClassDefFoundError: picocli/CommandLine` và thoát mã 1. Lệnh `java -cp` in `tickethub 0.1.0-SNAPSHOT`. Nếu `~/.m2` chưa có picocli, tải file jar từ `https://repo.maven.apache.org/maven2/info/picocli/picocli/4.7.7/` (đường dẫn ghép từ GAV, đúng như mục 6.2).

Câu hỏi: vì sao `exec:java` không gặp lỗi này?

<details>
<summary>Đáp án</summary>

`exec:java` dựng classpath từ `target/classes` **cộng mọi dependency** mà Maven đã phân giải, giống lệnh `java -cp` thứ hai. Còn `java -jar` chỉ nhìn vào jar và dòng `Class-Path` trong manifest, mà manifest của TicketHub chỉ có `Main-Class`.

</details>

### Bài 5: khám phá `~/.m2` (không cần JDK 25)

1. Liệt kê các phiên bản Maven mà wrapper từng tải: `ls ~/.m2/wrapper/dists/`.
2. Tìm jar JUnit Jupiter API mà TicketHub dùng và kiểm tra checksum bằng `sha1sum`, so với file `.sha1` cạnh nó.
3. Đọc POM của `assertj-core` 3.27.7 và tìm dòng `junit-jupiter-api`. Scope của nó là gì? Vì sao nó không vào cây của TicketHub?

<details>
<summary>Đáp án</summary>

1. Ít nhất có `apache-maven-3.10.2` nếu bạn đã từng chạy `./mvnw` trong TicketHub.
2. `~/.m2/repository/org/junit/jupiter/junit-jupiter-api/6.1.3/junit-jupiter-api-6.1.3.jar`. Hai chuỗi SHA-1 phải trùng nhau.
3. Scope `provided` kèm `<optional>true</optional>`, phiên bản 5.14.1. Dependency `provided` (và `optional`) của thư viện khác không được kéo theo (bảng 7.1), nên TicketHub chỉ có bản 6.1.3 từ BOM.

</details>

### Bài 6: chọn scope (giấy và bút)

Chọn scope cho từng dependency giả định và giải thích một câu:

1. `org.postgresql:postgresql` (driver JDBC) ở M3, code chỉ dùng `java.sql.*`.
2. `org.testcontainers:postgresql` để chạy PostgreSQL thật trong integration test ở M4.
3. `com.fasterxml.jackson.core:jackson-databind` để đọc file JSON trong tầng `infrastructure`.
4. `org.mockito:mockito-core`.

<details>
<summary>Đáp án</summary>

1. `runtime`: lúc chạy cần, code không được gọi trực tiếp.
2. `test`: chỉ test dùng.
3. `compile`: code chính import và lúc chạy cần.
4. `test`.

</details>

### Tự hỏi lại sau khi làm

1. Vì sao `maven-resources-plugin` có chạy dù POM không nhắc tới nó?
2. Nếu xóa `<maven.compiler.release>` khỏi POM thì `javac` sẽ biên dịch ra phiên bản bytecode nào?
3. Nếu bạn xóa toàn bộ `~/.m2`, lần `./mvnw verify` kế tiếp sẽ làm thêm những việc gì?

<details>
<summary>Đáp án</summary>

1. Packaging `jar` gắn sẵn `resources:resources` và `resources:testResources` vào lifecycle; phiên bản 3.5.0 đến từ Maven 3.10.2 (mục 3.3).
2. Phụ thuộc vào giá trị mặc định của maven-compiler-plugin bản đang dùng, không phải điều bạn muốn để mặc định. Chính vì kết quả "tùy phiên bản plugin" như vậy nên POM ghi rõ `release`. Đừng đoán: chạy `./mvnw help:effective-pom` để xem giá trị thật.
3. Wrapper tải lại Maven 3.10.2 vào `~/.m2/wrapper/dists/`, rồi Maven tải lại mọi plugin, thư viện và dependency của chúng (vài chục MB). Build vẫn ra cùng kết quả, chỉ chậm hơn.

</details>

---

## 10. Áp dụng vào TicketHub: INF-03 và những story sau

### 10.1. Đọc lại INF-03 bằng con mắt mới

Acceptance criteria của INF-03 trong [backlog M0](../../TicketHub-M0-Backlog.md) và phần nào của repo đáp ứng nó:

| Acceptance criteria | Được đáp ứng bởi |
|---|---|
| Có Maven Wrapper được commit; clone về chạy được ngay | `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` (mục 5) |
| `./mvnw verify` = enforcer + compile + test + JaCoCo report + Spotless check + Checkstyle | 11 execution ở bảng 4.1 |
| `./mvnw spotless:apply` tự format | Goal `apply` của Spotless, gọi trực tiếp |
| `./mvnw -q compile exec:java -Dexec.args="--help"` in danh sách lệnh | exec-maven-plugin + `main.class` |
| Có 1 test mẫu chạy pass | `TicketHubAppTest` (và hiện đã có 75 lần chạy test) |

### 10.2. Khi một story cần thêm dependency

Sớm hay muộn, một story sẽ cần thư viện mới (ví dụ đọc/ghi file JSON ở tầng `infrastructure`). Trước khi thêm, đi qua các câu hỏi sau và **ghi câu trả lời vào mô tả PR**:

1. **Có thật cần không?** JDK có sẵn thứ tương đương không? Mỗi dependency là thêm code của người lạ chạy trong app của bạn, thêm thứ phải cập nhật, thêm rủi ro bảo mật.
2. **Scope nào?** Theo mục 2.4. Nghi ngờ thì chọn scope hẹp hơn.
3. **Phiên bản nào, ghim ở đâu?** Thêm property `<xxx.version>` vào `<properties>`. Thư viện nhiều module có BOM thì import BOM.
4. **Cây có đổi bất ngờ không?** Chạy `./mvnw dependency:tree` trước và sau, so sánh. Có xung đột thì xử lý theo mục 7.3.
5. **Ảnh hưởng tới kiến trúc?** `domain` không được phụ thuộc thư viện ngoài (README: "`domain` không import package nào khác"). Thư viện I/O nằm ở `infrastructure`.
6. **Commit thế nào?** Tách thành commit riêng: `build(deps): add jackson-databind for JSON file store`.

### 10.3. Các quyết định đã có trong POM, và phương án khác

| Quyết định | Phương án khác | Vì sao chọn như hiện tại |
|---|---|---|
| Maven | Gradle (cấu hình bằng Kotlin/Groovy, build cache, thường nhanh hơn ở project lớn) | XML khai báo dễ đọc cho người học; cùng ý tưởng dependency, lifecycle, plugin nên học Gradle sau không khó |
| Wrapper ghim Maven 3.10.2 | Yêu cầu mọi người tự cài Maven | Một lệnh cho mọi máy, kể cả CI |
| Warning = lỗi | Chỉ in warning | Bug hay trốn trong warning; sửa sớm thì rẻ |
| Format/lint ở `verify` | Gắn sớm hơn để lỗi rẻ lộ ra trước | Test M0 chạy vài giây, chưa đáng đổi |
| Coverage chỉ báo cáo | `jacoco:check` với ngưỡng | Chưa có số liệu nền để đặt ngưỡng hợp lý; xem [G5.05](../gd5-kiem-thu/05-chat-luong-code.md) |
| Jar mỏng + `exec:java` | Fat jar (shade/assembly) | M0 chưa phát hành file chạy độc lập; quyết định ở mốc phát hành |

### 10.4. Thói quen hằng ngày

```bash
./mvnw spotless:apply          # trước khi commit: để máy format
./mvnw verify                  # trước khi push: đúng lệnh CI chạy
./mvnw test -Dtest=SeatTest    # khi đang sửa một class
./mvnw -q compile exec:java -Dexec.args="--help"   # chạy thử CLI
```

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Chỉ chạy `./mvnw test` rồi push | `test` không chạy Spotless, Checkstyle (chúng ở `verify`) | Chạy `./mvnw verify`, đúng lệnh CI |
| Dùng `mvn` cài sẵn trên máy | Phiên bản Maven khác, plugin mặc định khác | Luôn dùng `./mvnw` (PowerShell: `.\mvnw.cmd`) |
| Thấy lỗi enforcer thì tìm cách tắt enforcer | Lỗi nằm ở JDK, tắt enforcer chỉ dời lỗi sang chỗ khó hiểu hơn | Cài JDK 25, kiểm tra `java -version` và `JAVA_HOME` |
| Thêm dependency không ghi version, hoặc dùng `LATEST`/khoảng | Build hôm nay khác build tháng sau | Ghim qua `<properties>`, hoặc BOM |
| Thư viện test để scope mặc định | Rò sang code chính và vào sản phẩm | `<scope>test</scope>` |
| Tin rằng Maven chọn phiên bản mới nhất khi xung đột | Maven chọn **gần nhất**, rồi **khai báo trước** | `dependency:tree`, ghim bằng `dependencyManagement` |
| Thêm `@SuppressWarnings` cả class cho xong | Che luôn các cảnh báo đúng trong tương lai | Đặt ở phạm vi hẹp nhất, có comment lý do |
| `java -jar target/*.jar` rồi ngạc nhiên vì `NoClassDefFoundError` | Jar không chứa picocli | `exec:java` ở M0; fat jar ở mốc sau |
| Build lạ thì xóa cả `~/.m2` | Tốn thời gian tải lại mọi thứ | Thử `./mvnw clean verify` trước; jar hỏng thì xóa đúng thư mục phiên bản đó |
| Đọc log từ dưới lên, sửa dòng lỗi cuối cùng | Dòng cuối thường là hệ quả | Tìm `[ERROR]` đầu tiên và dòng `Failed to execute goal` |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Phase và goal khác nhau thế nào? Cho ví dụ.</summary>

Phase là một bước có tên trong lifecycle (`compile`, `test`, `verify`). Bản thân phase không làm gì. Goal là một việc cụ thể do plugin cung cấp (`compiler:compile`, `surefire:test`). Goal được gắn vào phase qua packaging (mặc định), qua `<phase>` trong POM, hoặc qua phase mặc định trong plugin descriptor. Gọi một phase thì mọi phase trước nó chạy, cùng mọi goal gắn vào chúng. Gọi một goal trực tiếp thì chỉ goal đó chạy. Ví dụ ở TicketHub: phase `verify` có ba goal `jacoco:report`, `spotless:check`, `checkstyle:check`, chạy theo thứ tự khai báo trong POM.

</details>

<details>
<summary><b>Q2.</b> <code>dependencies</code> và <code>dependencyManagement</code> khác nhau thế nào? BOM là gì?</summary>

`dependencies` thêm thư viện vào project. `dependencyManagement` không thêm gì, chỉ quy định phiên bản (và có thể scope) **nếu** thư viện đó xuất hiện, kể cả khi nó đến qua đường bắc cầu. BOM là một POM chỉ chứa `dependencyManagement`, được import bằng `<type>pom</type><scope>import</scope>` để đồng bộ phiên bản cho cả một họ thư viện. Ví dụ: `junit-bom` giữ mọi module JUnit cùng bản 6.1.3; trong Spring Boot, `spring-boot-dependencies` làm việc tương tự cho rất nhiều thư viện.

</details>

<details>
<summary><b>Q3.</b> Hai thư viện cần hai phiên bản khác nhau của cùng một dependency. Maven xử lý ra sao, và bạn xử lý ra sao?</summary>

Maven chọn một bản theo luật "gần nhất thắng", cùng độ sâu thì "khai báo trước thắng"; không phải bản mới nhất. Bản bị bỏ có thể khiến thư viện kia lỗi lúc chạy (`NoSuchMethodError`, `NoClassDefFoundError`), dù biên dịch xanh. Cách xử lý: dùng `dependency:tree` (có thể lọc bằng `-Dincludes`) để thấy xung đột, chọn bản tương thích với cả hai (thường là bản mới hơn nếu tương thích ngược), ghim nó trong `dependencyManagement` hoặc import BOM, rồi chạy lại toàn bộ test. Có thể bật luật `dependencyConvergence` của enforcer để build đỏ khi xung đột mới xuất hiện.

</details>

<details>
<summary><b>Q4.</b> Maven Wrapper giải quyết vấn đề gì? Nó có ghim JDK không?</summary>

Nó ghim **phiên bản Maven** cho project: script `mvnw` đọc `distributionUrl`, tải đúng bản Maven vào `~/.m2/wrapper/dists/`, rồi chạy bản đó. Người mới không cần cài Maven, CI và mọi máy dùng cùng bản, nên cùng plugin mặc định. Nó **không** ghim JDK; muốn chặn JDK sai thì dùng enforcer `requireJavaVersion` (như TicketHub), hoặc Maven Toolchains.

</details>

<details>
<summary><b>Q5.</b> Vì sao nên dùng <code>--release</code> thay vì <code>-source</code>/<code>-target</code>?</summary>

`-source/-target` chỉ quy định cú pháp và phiên bản bytecode, không ngăn bạn gọi API mới hơn phiên bản đích, nên lỗi chỉ lộ ra lúc chạy trên JDK cũ. `--release N` biên dịch với đúng danh sách API của JDK N, nên gọi nhầm API là lỗi biên dịch. Trong Maven, đặt `maven.compiler.release`.

</details>

<details>
<summary><b>Q6.</b> Build CI đỏ với dòng "Failed to execute goal com.diffplug.spotless:spotless-maven-plugin:3.12.0:check". Bạn làm gì?</summary>

Đây là lỗi format, không phải lỗi logic. Đọc danh sách file và diff trong log để hiểu chuyện gì xảy ra (thường là quên chạy formatter, hoặc IDE format khác google-java-format). Ở máy: `./mvnw spotless:apply`, xem lại diff, commit, push lại. Phòng ngừa: chạy `spotless:apply` trước mỗi commit, hoặc cấu hình IDE dùng google-java-format.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt

- Maven là build tool **khai báo**: `pom.xml` mô tả project cần gì, Maven và plugin lo cách làm. Mục tiêu là mọi máy build ra cùng kết quả.
- Tọa độ GAV định danh mọi thứ; `-SNAPSHOT` là bản đang phát triển, bản phát hành thì bất biến.
- Lifecycle `default` có 23 phase; gọi một phase là chạy mọi phase trước nó. Goal của plugin mới làm việc thật, gắn vào phase qua packaging, qua `<phase>`, hoặc qua phase mặc định của goal; cùng phase thì theo thứ tự trong POM.
- `./mvnw verify` của TicketHub chạy 11 execution: enforcer → JaCoCo agent → resources → compile → testResources → testCompile → test → jar → JaCoCo report → Spotless → Checkstyle.
- Wrapper ghim Maven 3.10.2 (tải vào `~/.m2/wrapper/dists/`); enforcer chặn JDK dưới 25.
- Thư viện được tải từ Maven Central vào `~/.m2/repository` theo đường dẫn ghép từ GAV, có kiểm tra checksum, dùng chung cho mọi project.
- Scope quyết định classpath nào có thư viện; scope lan truyền theo bảng 7.1. Xung đột: gần nhất thắng, rồi khai báo trước thắng; sửa bằng `dependencyManagement`/BOM.

### 13.2. Flashcard

| Hỏi | Đáp |
|---|---|
| GAV là gì? | `groupId:artifactId:version`, tọa độ duy nhất của một artifact |
| Gọi `./mvnw package` có chạy test không? | Có, `test` đứng trước `package` |
| Goal không ghi `<phase>` thì chạy ở đâu? | Phase mặc định trong plugin descriptor (`META-INF/maven/plugin.xml`) |
| Ba goal ở phase `verify` của TicketHub, theo thứ tự? | `jacoco:report`, `spotless:check`, `checkstyle:check` |
| Vì sao `junit-jupiter` không cần `<version>`? | Phiên bản đến từ `junit-bom` import trong `dependencyManagement` |
| Scope nào cho driver JDBC? | `runtime` |
| Hai đường dependency, hai phiên bản: Maven chọn bản nào? | Gần nhất; cùng độ sâu thì khai báo trước |
| Wrapper cất Maven ở đâu? | `~/.m2/wrapper/dists/apache-maven-<phiên bản>/<băm URL>/` |
| Vì sao `java -jar` của TicketHub báo `NoClassDefFoundError`? | Jar không chứa picocli, và `java -jar` bỏ qua `-cp` |
| Có 33 `@Test` mà Surefire báo 75 test, vì sao? | `@ParameterizedTest` chạy một lần cho mỗi bộ dữ liệu |

### 13.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn chưa học lập trình: **"Vì sao bạn mình clone project về, gõ đúng một lệnh, mà máy bạn ấy tự biết phải tải những gì, chạy những bước nào, theo thứ tự nào?"** Nếu bạn dùng được hình ảnh *công thức nấu ăn, tủ lạnh, siêu thị, băng chuyền rửa xe* và nói đúng vai trò của `pom.xml`, `~/.m2`, Maven Central, lifecycle, plugin, là bạn đã hiểu bài.

---

## Đọc thêm

- maven.apache.org, mục Guides: *Introduction to the Build Lifecycle*, *Introduction to the POM*, *Introduction to the Dependency Mechanism* (luật mediation và bảng lan truyền scope ở mục 7 của bài này).
- maven.apache.org/wrapper: tài liệu Maven Wrapper, các kiểu `distributionType` và `distributionSha256Sum`.
- maven.apache.org/plugins: trang của từng plugin (enforcer, compiler, surefire, jar, checkstyle, dependency, help), mỗi trang có danh sách goal và tham số.
- jacoco.org/jacoco/trunk/doc: tài liệu JaCoCo, mục Maven plug-in và cách agent hoạt động.
- github.com/diffplug/spotless, thư mục `plugin-maven`: README của Spotless cho Maven.
- *Maven: The Complete Reference* (Sonatype, miễn phí trên mạng): đọc chương về lifecycle và dependency nếu muốn đi sâu.
