# G5.05 — Phân tích tĩnh, coverage, mutation testing

| | |
|---|---|
| **Mức** | 🟢 Cần ngay (đã chạy trong mọi lần `./mvnw verify`) |
| **Thời lượng** | Đọc 80–100 phút · Luyện tập 2–3 giờ · Áp dụng: một story nhỏ ở Sprint 3–4 |
| **Cần biết trước** | [G1.04 Maven](../gd1-cong-cu/04-maven.md) (lifecycle, plugin) · [G1.05 CI](../gd1-cong-cu/05-ci.md) · [G5.01 Unit test](01-unit-test.md) · [G5.02 TDD](02-tdd.md) |
| **Dùng cho** | Đọc lại DOM-03 (máy trạng thái `Seat`, ma trận `SeatTransitionTest`) · DoD "Lint/format sạch" · M4 (coverage report, quality gate) |
| **Roadmap** | GĐ5 — Phân tích tĩnh (linter, SonarQube, quality gate); coverage: ý nghĩa và giới hạn; mutation testing |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Kể lại** chính xác `./mvnw verify` của TicketHub chạy những công cụ nào, theo thứ tự nào, và **mỗi công cụ làm build đỏ khi nào**.
2. **Đọc** thông báo lỗi của compiler, Spotless, Checkstyle, JaCoCo và sửa đúng chỗ, không tắt luật cho xong.
3. **Giải thích** JaCoCo đo coverage thế nào bên trong, và **chứng minh** bằng ví dụ rằng 100% coverage vẫn có thể sai.
4. **Mô phỏng** mutation testing bằng tay trên `Seat`, rồi **chạy PIT** và đọc được KILLED / SURVIVED / NO_COVERAGE.
5. **Tính** cyclomatic complexity của một method và **phân biệt** nó với cognitive complexity.
6. **Thiết kế** một cổng chất lượng (quality gate) cho TicketHub: ngưỡng nào, đo ở đâu, chạy lúc nào, và vì sao.

## Bản đồ bài học

```
 1. Bài toán: test xanh, review xong, vẫn có bug
        │
        ▼
 2. Bốn câu hỏi, bốn loại công cụ ──► 3. Bên trong ./mvnw verify của TicketHub
                                              │
          ┌───────────────┬───────────────────┼─────────────────┐
          ▼               ▼                   ▼                 ▼
   4. Compiler     5. Spotless        6. Checkstyle       7. JaCoCo (cách đo)
                                              │
                                              ▼
                   8. Coverage nói gì, không nói gì (ví dụ 100% mà sai)
                                              │
                                              ▼
                   9. Mutation testing từng bước trên Seat ──► 10. PIT trên domain thật
                                              │
                                              ▼
                  11. Độ phức tạp ──► 12. SonarQube và quality gate
                                              │
       13. Luyện tập ─► 14. Áp dụng ─► 15. Sai lầm ─► 16. Phỏng vấn ─► 17. Ôn tập
```

---

## 1. Bài toán: test xanh, review xong, vẫn có bug

Hình dung PR cho DOM-03 (máy trạng thái của `Seat`). Bạn viết code, viết test, CI xanh, tự review theo checklist. Một tuần sau, ở CONC-01, bạn phát hiện: trong một lần sửa vội, ai đó đã xóa dòng kiểm tra `if (status != AVAILABLE)` ở `hold()`. Ghế đang `HELD` bị giữ thêm lần nữa mà không báo lỗi. Bộ test vẫn xanh. Vì sao?

Vì bộ test lúc đó chỉ có các test kiểu này:

```java
@Test
void holdThenConfirm() {
  Seat seat = new Seat(SeatCode.parse("A1"));
  seat.hold();
  seat.confirm();
  assertThat(seat.status()).isEqualTo(BOOKED);
}
```

Test chỉ đi **đường vui**: giữ một ghế đang trống. Không test nào giữ một ghế **đang bị giữ**. Có hay không có đoạn kiểm tra, test vẫn xanh.

### 1.1. Ba cách "ngây thơ" để bảo đảm chất lượng

| Cách | Vì sao chưa đủ |
|---|---|
| "Có người review là đủ" | Người review mệt, mỗi người một chuẩn, và rất khó nhìn ra **cái không có** (một test còn thiếu). Review đáng giá nhất khi người review dồn sức vào thiết kế và logic, không phải dấu cách hay ngoặc nhọn ([G1.10](../gd1-cong-cu/10-code-review.md)). |
| "Test xanh là đủ" | Test xanh chỉ nói "những gì test kiểm tra thì đúng". Nó không nói test kiểm tra **đủ**. |
| "Coverage 90% là đủ" | Coverage chỉ nói dòng nào **đã chạy qua**, không nói dòng đó **đã được kiểm tra**. Mục 8 cho một ví dụ coverage 100% mà code sai. |

Bài này đi qua bộ công cụ tự động trả lời từng mảnh của câu hỏi "code có tốt không", và chỉ rõ mảnh nào **mỗi công cụ không trả lời được**.

---

## 2. Bốn câu hỏi, bốn loại công cụ

Ví dụ đời thường: bạn nộp luận văn.

| Ở trường | Câu hỏi | Trong phần mềm | Công cụ ở TicketHub |
|---|---|---|---|
| Phòng đào tạo kiểm tra lề, cỡ chữ, mục lục | **Trình bày** có đúng chuẩn không? | Formatter | Spotless + google-java-format |
| Giảng viên chấm theo checklist: có trích dẫn, chương không quá dài | Có vi phạm **luật viết** đã biết không? | Linter, phân tích tĩnh | Compiler `-Xlint:all`, Checkstyle |
| Hội đồng hỏi "em đã đọc hết các chương chưa?" | Test đã **chạy qua** bao nhiêu code? | Coverage | JaCoCo |
| Giám khảo cố ý cài một lỗi vào số liệu, xem bạn có phát hiện không | Test có **bắt được bug** không? | Mutation testing | PIT (chưa có trong repo, mục 10) |

Bốn câu hỏi **độc lập** với nhau. Code định dạng đẹp vẫn có thể sai. Coverage 100% vẫn có thể không kiểm tra gì. Vì vậy cần cả bốn.

**Phân tích tĩnh** (static analysis) là đọc code **mà không chạy nó** để tìm vấn đề: formatter, linter, compiler warning đều thuộc loại này. **Phân tích động** (dynamic analysis) thì phải **chạy** code: coverage và mutation testing thuộc loại này, vì chúng cần chạy test.

---

## 3. Bên trong `./mvnw verify` của TicketHub

Mở [`pom.xml`](../../../pom.xml): mỗi plugin được **gắn** vào một phase của Maven lifecycle ([G1.04](../gd1-cong-cu/04-maven.md)). Gõ `./mvnw verify` nghĩa là chạy **mọi phase từ đầu tới `verify`**, và ở mỗi phase chạy các goal đã gắn vào.

Đây là thứ tự thật, lấy từ log của một lần chạy (đã lược bớt):

```
[INFO] --- enforcer:3.7.0:enforce (enforce-versions) ---         ← validate
[INFO] --- jacoco:0.8.16:prepare-agent (prepare-agent) ---        ← initialize
[INFO] --- compiler:3.16.0:compile (default-compile) ---          ← compile
[INFO] --- compiler:3.16.0:testCompile (default-testCompile) ---  ← test-compile
[INFO] --- surefire:3.6.1:test (default-test) ---                 ← test
[INFO] Tests run: 75, Failures: 0, Errors: 0, Skipped: 0
[INFO] --- jar:3.5.1:jar (default-jar) ---                        ← package
[INFO] --- jacoco:0.8.16:report (report) ---                      ← verify
[INFO] --- spotless:3.12.0:check (spotless-check) ---             ← verify
[INFO] --- checkstyle:3.6.0:check (checkstyle-check) ---          ← verify
[INFO] You have 0 Checkstyle violations.
[INFO] BUILD SUCCESS
```

Bảng tổng hợp: ai làm gì, và **khi nào làm build đỏ**:

| Bước | Phase | Làm gì | Build đỏ khi |
|---|---|---|---|
| Enforcer | validate | Kiểm tra JDK ≥ 25, Maven ≥ 3.9 | Sai phiên bản công cụ |
| JaCoCo `prepare-agent` | initialize | Chuẩn bị tham số để JVM chạy test có gắn "máy đếm" (mục 7) | Hầu như không bao giờ |
| Compiler | compile, test-compile | Biên dịch với `-Xlint:all`, `failOnWarning=true` | Có **bất kỳ** warning nào |
| Surefire | test | Chạy unit test | Có test đỏ |
| JaCoCo `report` | verify | Sinh báo cáo `target/site/jacoco/` | **Không bao giờ** (chỉ báo cáo, chưa có ngưỡng) |
| Spotless `check` | verify | So code với định dạng chuẩn | Có file sai định dạng |
| Checkstyle `check` | verify | Kiểm tra luật trong `config/checkstyle/checkstyle.xml`, cả code `main` lẫn `test` | Có vi phạm từ mức warning trở lên |

Hai hệ quả thực tế, suy ra từ thứ tự trên:

1. **Trong cùng phase `verify`, các goal chạy theo thứ tự khai báo trong `pom.xml`.** Spotless và Checkstyle khai báo sau JaCoCo và chạy **sau toàn bộ test**. Một lỗi thụt lề chỉ được báo sau khi 75 test chạy xong. Muốn biết nhanh, chạy riêng: `./mvnw spotless:check checkstyle:check`.
2. **Spotless đỏ thì build dừng, Checkstyle không chạy.** Sửa xong định dạng, chạy lại, có thể mới thấy lỗi Checkstyle. Thói quen tốt: `./mvnw spotless:apply` trước khi commit.

CI ([`.github/workflows/ci.yml`](../../../.github/workflows/ci.yml)) chạy đúng lệnh `./mvnw --batch-mode --no-transfer-progress verify`, và **luôn** tải lên `target/surefire-reports/`, `target/site/jacoco/`, `target/checkstyle-result.xml` (kể cả khi build đỏ), để bạn tải báo cáo về xem test nào hỏng, coverage bao nhiêu.

---

## 4. Compiler: `-Xlint:all` và `failOnWarning`

`javac` biết nhiều điều đáng ngờ nhưng mặc định chỉ "nhắc khẽ". `-Xlint:all` bật **mọi** nhóm cảnh báo; `failOnWarning=true` biến cảnh báo thành lỗi.

Ví dụ thật (chạy `javac -Xlint:all -Werror` trên một file nháp):

```java
List seats = new ArrayList();   // raw type: List không có <String>
seats.add("A1");
```

```
Raw.java:6: warning: [rawtypes] found raw type: List
    List seats = new ArrayList();
    ^
  missing type arguments for generic class List<E>
Raw.java:7: warning: [unchecked] unchecked call to add(E) as a member of the raw type List
error: warnings found and -Werror specified
```

Vì sao đáng chặn: raw type tắt kiểm tra kiểu của generics. Bạn có thể `add(42)` vào danh sách mã ghế mà trình biên dịch im lặng, rồi `ClassCastException` nổ lúc chạy, ở chỗ khác hẳn.

Nguyên tắc: **cảnh báo bị bỏ qua sẽ nhân lên**. Một cảnh báo thì ai cũng đọc; 500 cảnh báo thì không ai đọc, và cảnh báo thứ 501 (cái quan trọng) chìm mất. `failOnWarning` giữ con số ở 0.

---

## 5. Spotless: định dạng là việc của máy

### 5.1. Vì sao tự động hóa định dạng?

Tranh luận "ngoặc nhọn xuống dòng hay không", "thụt 2 hay 4 dấu cách" không làm phần mềm tốt hơn, nhưng làm diff PR rối: đổi một dòng logic mà diff hiện 40 dòng vì IDE tự định dạng lại. Giải pháp: **một** chuẩn (google-java-format), **một** công cụ áp chuẩn, và không ai phải nghĩ về nó nữa.

### 5.2. Spotless làm gì, từng bước

Cấu hình trong `pom.xml` có bốn bước cho file Java: `googleJavaFormat`, `removeUnusedImports`, `trimTrailingWhitespace`, `endWithNewline`. Khi chạy `spotless:check`:

1. Với mỗi file `.java`, đọc nội dung vào bộ nhớ.
2. Cho nội dung đi qua lần lượt từng bước định dạng, được một "bản chuẩn".
3. So bản chuẩn với file trên đĩa. Giống nhau thì bỏ qua (và ghi vào chỉ mục cache để lần sau khỏi kiểm tra lại file không đổi).
4. Khác nhau thì in **diff** và đánh đỏ build.

`spotless:apply` làm bước 1–2 rồi **ghi đè** file bằng bản chuẩn.

### 5.3. Đọc lỗi Spotless thật

Một file nháp viết ẩu:

```java
import java.util.List;           // không dùng

final class Lint {
  private Lint() {}
  static int twice(int x){
      return x*2;
  }
}
```

`./mvnw spotless:check` (output thật, rút gọn):

```
[ERROR] The following files had format violations:
[ERROR]     src\main\java\io\tickethub\domain\Lint.java
[ERROR]         @@ -1,12 +1,10 @@
[ERROR]         -import·java.util.List;
[ERROR]         -
[ERROR]         -··static·int·twice(int·x){
[ERROR]         -······return·x*2;
[ERROR]         +··static·int·twice(int·x)·{
[ERROR]         +····return·x·*·2;
[ERROR] Run 'mvn spotless:apply' to fix these violations.
```

Cách đọc: dòng `-` là **file hiện tại**, dòng `+` là **bản chuẩn**. Dấu `·` là dấu cách (Spotless hiện ra để bạn thấy được khoảng trắng; console Windows có thể hiện thành ký tự lạ). Ở đây: import thừa bị xóa, thêm dấu cách trước `{` và quanh `*`, thân method thụt 2 dấu cách mỗi cấp theo chuẩn Google.

### 5.4. Cái bẫy xuống dòng (CRLF/LF)

Repo có `.gitattributes` với `* text=auto eol=lf`: mọi file văn bản dùng ký tự xuống dòng kiểu Unix (LF). Spotless mặc định lấy quy tắc xuống dòng từ thiết lập Git. Khi thử chạy `verify` trên một **bản sao thư mục không có `.git` và `.gitattributes`** trên Windows, Spotless báo **mọi** file sai định dạng, diff hiện `\n` đổi thành `\r\n`: nó không còn biết repo quy định LF, nên dùng mặc định của Windows. Bài học: nếu một ngày `spotless:check` báo hàng loạt file mà nội dung trông giống hệt, hãy nghĩ ngay tới xuống dòng, không phải tới code.

---

## 6. Checkstyle: luật về tên, thiết kế, lỗi dễ mắc

### 6.1. Bên trong Checkstyle chạy thế nào?

1. **Phân tích cú pháp** từng file thành cây cú pháp trừu tượng (AST): mỗi `if`, mỗi `catch`, mỗi tên biến là một nút có **loại token** (ví dụ `LITERAL_IF`, `LITERAL_CATCH`, `LAND` cho `&&`).
2. Module `TreeWalker` **duyệt cây**. Mỗi luật (check) đã đăng ký trước các loại token nó quan tâm. Gặp nút đúng loại, TreeWalker gọi luật đó.
3. Luật xem nút và các nút xung quanh, vi phạm thì ghi một **sự kiện** kèm dòng, cột, thông báo.
4. Plugin Maven đếm sự kiện từ mức `violationSeverity` trở lên (`warning` ở TicketHub). Có ít nhất một và `failOnViolation=true` thì build đỏ.

Ví dụ: `NeedBraces` đăng ký `LITERAL_IF`, `LITERAL_FOR`, `LITERAL_WHILE`...; với mỗi nút như vậy, nó kiểm tra phần thân có phải một khối `{ }` không.

Hệ quả quan trọng: Checkstyle chỉ thấy **cú pháp của từng file**, không biết kiểu dữ liệu thật của biến, không chạy code. Mục 6.4 cho thấy giới hạn này.

### 6.2. Bộ luật của TicketHub, và vì sao có từng luật

Đọc [`config/checkstyle/checkstyle.xml`](../../../config/checkstyle/checkstyle.xml). Định dạng đã giao cho Spotless, nên file này chỉ giữ luật về tên, thiết kế, lỗi dễ mắc.

| Nhóm | Luật | Bắt cái gì | Vì sao đáng bắt |
|---|---|---|---|
| Kích thước | `FileLength` ≤ 500, `MethodLength` ≤ 40, `ParameterNumber` ≤ 5 | File, method, danh sách tham số quá dài | Method dài thường làm nhiều việc; nhiều tham số thường là dấu hiệu thiếu một value object |
| Độ phức tạp | `CyclomaticComplexity` ≤ 10, `NestedIfDepth` ≤ 2 | Quá nhiều nhánh, `if` lồng quá sâu | Mỗi nhánh cần ít nhất một test; lồng sâu khó đọc (mục 11) |
| Lỗi dễ mắc | `IllegalCatch` | `catch (Exception e)`, `catch (Throwable t)`, `catch (RuntimeException e)` | Nuốt cả lỗi lập trình (NPE) lẫn lỗi nghiệp vụ; bắt đúng loại cần bắt |
| | `EmptyCatchBlock` | `catch` rỗng | Lỗi biến mất không dấu vết |
| | `EqualsHashCode` | Ghi đè `equals` mà quên `hashCode` | Hỏng `HashMap`/`HashSet` ([G0.07](../gd0-nen-tang/07-hash-map-set.md)) |
| | `StringLiteralEquality` | `s == "A1"` | `==` so địa chỉ, không so nội dung |
| | `MissingSwitchDefault`, `FallThrough` | `switch` thiếu `default`, `case` rơi xuống case sau | Nhánh bị bỏ quên |
| | `NeedBraces` | `if (x) return;` không có `{ }` | Thêm dòng thứ hai vào "khối" mà quên ngoặc (lỗi kinh điển kiểu "goto fail") |
| Thiết kế | `FinalClass`, `HideUtilityClassConstructor`, `VisibilityModifier` | Class chỉ có constructor private mà không `final`; class tiện ích có constructor public; field không private | Đóng gói ([G0.02](../gd0-nen-tang/02-oop.md)) |
| Tên, import | `TypeName`, `MethodName`..., `AvoidStarImport`, `UnusedImports` | Tên sai quy ước, `import java.util.*` | Đọc code nhanh, biết rõ class đến từ đâu |

Lưu ý `includeTestSourceDirectory=true`: **code test cũng bị kiểm tra**. Test dài 60 dòng hay `catch (Exception e)` trong test cũng làm build đỏ.

### 6.3. Đọc lỗi Checkstyle thật

File nháp:

```java
static int parseOrZero(String text) {
  try {
    return Integer.parseInt(text);
  } catch (Exception e) {      // dòng 10
    return 0;
  }
}

static boolean same(String a, String b) {
  if (a == b) return true;     // dòng 16
  return false;
}
```

`./mvnw checkstyle:check` (output thật, rút gọn đường dẫn):

```
[ERROR] src\main\java\io\tickethub\domain\Lint.java:[10,7] (coding) IllegalCatch: Catching 'Exception' is not allowed.
[ERROR] src\main\java\io\tickethub\domain\Lint.java:[16,5] (blocks) NeedBraces: 'if' construct must use '{}'s.
[ERROR] Failed to execute goal ...maven-checkstyle-plugin:3.6.0:check ... You have 2 Checkstyle violations.
```

`[10,7]` là dòng 10, cột 7. `(coding)` là nhóm luật, `IllegalCatch` là tên luật: muốn hiểu sâu, tra đúng tên đó trên checkstyle.org.

Sửa đúng: `catch (NumberFormatException e)`, và thêm ngoặc nhọn. **Không** sửa bằng cách tắt luật.

### 6.4. Giới hạn: cái Checkstyle **không** thấy

Để ý dòng 16: `a == b` so hai `String` bằng `==` (so địa chỉ), một bug thật. Checkstyle **không** báo. Luật `StringLiteralEquality` chỉ bắt so sánh với **chuỗi hằng** (`a == "A1"`), vì Checkstyle không biết kiểu của `a` và `b`: nó chỉ thấy hai tên biến. Công cụ phân tích sâu hơn, biết kiểu dữ liệu (SpotBugs đọc bytecode; Error Prone chạy bên trong trình biên dịch), mới bắt được loại lỗi này.

Cũng để ý: `SimplifyBooleanReturn` không báo `if (...) return true; return false;`, vì luật đó tìm dạng có `else`: `if (...) return true; else return false;`. Mỗi luật có phạm vi cụ thể; "không báo" không có nghĩa là "code tốt".

| Công cụ | Đọc gì | Mạnh ở |
|---|---|---|
| Checkstyle | Mã nguồn, từng file | Quy ước, kích thước, độ phức tạp, mẫu cú pháp |
| Error Prone (Google) | Chạy cùng `javac`, biết kiểu | Lỗi phổ biến lúc biên dịch: bỏ qua giá trị trả về, `equals` sai kiểu... |
| SpotBugs | Bytecode | Mẫu bug: so `String` bằng `==`, null dereference, tài nguyên không đóng |
| PMD | Mã nguồn | Code thừa, quy tắc thiết kế |
| ArchUnit | Bytecode, chạy như unit test | Luật kiến trúc: `domain` không được import `infrastructure` ([G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)) |
| CodeQL, Semgrep | Mã nguồn, luồng dữ liệu | Lỗ hổng bảo mật ([G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)) |

> ✅ **Tự kiểm tra 6:** Bạn thêm vào `SeatTransitionTest` một helper `catch (Throwable t) { return t; }` để bắt lỗi rồi kiểm tra. Build có đỏ không? Vì sao?
> <details><summary>Đáp án</summary>Có. <code>IllegalCatch</code> cấm bắt <code>Throwable</code>, và Checkstyle kiểm tra cả code test (<code>includeTestSourceDirectory=true</code>). Cách đúng: dùng <code>assertThatThrownBy</code> (AssertJ) hoặc <code>assertThrows</code> (JUnit), như các test hiện có.</details>

---

## 7. JaCoCo: coverage được đo thế nào bên trong

### 7.1. Ý tưởng: gắn "máy đếm" vào bytecode

JaCoCo không sửa mã nguồn của bạn. Nó làm việc với **bytecode** lúc class được nạp:

```
 ./mvnw verify
   │
   ├─ jacoco:prepare-agent ─► đặt biến argLine = "-javaagent:.../org.jacoco.agent-...-runtime.jar=destfile=target/jacoco.exec"
   │
   ├─ surefire:test ─► JVM chạy test với -javaagent
   │        │
   │        │  mỗi khi JVM nạp một class (vd. Seat):
   │        └─► agent chèn thêm "probe" vào bytecode: tại các điểm rẽ nhánh,
   │            một lệnh đánh dấu ô tương ứng trong mảng boolean[] của class là true
   │
   │        JVM tắt ─► agent ghi toàn bộ các mảng boolean ra target/jacoco.exec
   │
   └─ jacoco:report ─► đọc jacoco.exec + file .class gốc
                       ─► suy ra lệnh nào, nhánh nào, dòng nào đã chạy
                       ─► sinh HTML / XML / CSV trong target/site/jacoco/
```

Probe rất rẻ (ghi một giá trị `true` vào mảng), nên test có JaCoCo chỉ chậm hơn một chút.

### 7.2. Các bộ đếm

| Bộ đếm | Đếm cái gì | Ghi chú |
|---|---|---|
| Instruction | Lệnh bytecode | Chi tiết nhất, không phụ thuộc cách xuống dòng |
| **Branch** | Nhánh của `if`/`switch`/`&&`/`||`/`?:` | Mỗi điều kiện có 2 nhánh: đúng và sai |
| Line | Dòng mã nguồn có ít nhất một lệnh | Đỏ: không lệnh nào chạy; vàng: chạy một phần; xanh: chạy hết |
| Complexity | Cyclomatic complexity đã/chưa phủ | |
| Method, Class | Method/class có ít nhất một lệnh chạy | |

Trong báo cáo HTML, cạnh mỗi dòng có nhánh sẽ có một **hình thoi**: xanh (đủ cả hai nhánh), vàng (thiếu một nhánh), đỏ (không nhánh nào).

### 7.3. Coverage thật của TicketHub hôm nay

Từ `target/site/jacoco/jacoco.csv` của một lần chạy `verify` trên code hiện tại:

| Class | Branch (đã phủ / tổng) | Dòng chưa chạy |
|---|---|---|
| `SeatCode` | 12 / 12 | 0 |
| `Seat` | 8 / 8 | 1 (`toString`) |
| `Money` | **14 / 16** | 0 |
| `TicketHubApp` | 0 / 0 | 2 (`main`) |
| **Package `domain` (gộp)** | **34 / 36 ≈ 94%** | |

Hai nhánh thiếu ở `Money` nằm đâu? Mở báo cáo, tìm hai hình thoi vàng:

- **Dòng 47**, `if (amount == null || currencyCode == null)` trong `Money.of`: chưa test nào gọi `Money.of("100", null)`, nên nhánh "`currencyCode == null` đúng" chưa chạy.
- **Dòng 108**, `return amount.signum() == 0;` trong `isZero`: test chỉ hỏi `isZero()` với số tiền **bằng 0**, chưa hỏi với số tiền khác 0.

Nhớ dòng 108. Ở mục 10, mutation testing sẽ chỉ ra **cùng chỗ yếu** này theo một cách thuyết phục hơn.

---

## 8. Coverage nói gì, không nói gì

### 8.1. Line coverage và branch coverage

```java
if (number < 1 || number > MAX_NUMBER) {
  throw new InvalidInputException(...);
}
```

Một test duy nhất `new SeatCode('A', 0)` chạy qua **mọi dòng** ở trên: line coverage 100%. Nhưng branch coverage mới 1/4: `number < 1` mới đúng, chưa sai; `number > MAX_NUMBER` chưa từng được xét (vì `||` dừng sớm). Branch coverage khắt khe hơn line coverage, nên là thước đo nên dùng.

### 8.2. Ví dụ: 100% coverage mà code sai

Thí nghiệm đã chạy thật trên một bản sao repo. Ai đó gõ nhầm một ký tự trong `SeatCode`:

```java
if (number < 1 || number >= MAX_NUMBER) {   // BUG: đúng ra là > ; giờ ghế số 99 bị từ chối
```

Và bộ test `SeatCodeTest` bị thay bằng bộ test sau (mọi test đều có assert, trông rất "nghiêm túc"):

```java
class SeatCodeCoverageTest {

  @Test
  void parsesValidCode() {
    assertThat(SeatCode.parse("B12")).isEqualTo(new SeatCode('B', 12));
    assertThat(SeatCode.parse("B12")).hasToString("B12");
  }

  @Test
  void rejectsBadInput() {
    assertThatThrownBy(() -> SeatCode.parse(null)).isInstanceOf(InvalidInputException.class);
    assertThatThrownBy(() -> SeatCode.parse("1A")).isInstanceOf(InvalidInputException.class);
    assertThatThrownBy(() -> new SeatCode('@', 5)).isInstanceOf(InvalidInputException.class);
    assertThatThrownBy(() -> new SeatCode('[', 5)).isInstanceOf(InvalidInputException.class);
    assertThatThrownBy(() -> new SeatCode('C', 0)).isInstanceOf(InvalidInputException.class);
    assertThatThrownBy(() -> new SeatCode('C', 100)).isInstanceOf(InvalidInputException.class);
  }

  @Test
  void ordersByRowThenNumber() {
    assertThat(new SeatCode('A', 2)).isLessThan(new SeatCode('A', 10));
  }
}
```

Kết quả JaCoCo cho `SeatCode`: **0 lệnh bị bỏ sót, 12/12 nhánh, 20/20 dòng. 100% mọi bộ đếm.** Mọi test xanh. Và ghế `Z99`, ghế hợp lệ theo [glossary](../../glossary.md), bị từ chối.

Vì sao coverage không thấy? Nhìn từng nhánh của điều kiện lỗi:

| Điều kiện | Nhánh đúng được phủ bởi | Nhánh sai được phủ bởi |
|---|---|---|
| `number < 1` | `('C', 0)` | `('B', 12)`, `('C', 100)`... |
| `number >= MAX_NUMBER` | `('C', 100)` | `('B', 12)` |

Mọi nhánh đều đã **đi qua**. Nhưng không test nào dùng giá trị **ở ngay biên** (99). Coverage đo "đã đi qua đường này chưa", không đo "đã đi qua với **dữ liệu đủ khó** chưa".

Còn bộ test thật của repo? `SeatCodeTest` có case `"Z99, Z, 99"` trong `acceptsValidCodes`. Chạy nó với code có bug: **đỏ** ngay ở case thứ 2 với thông báo "Số ghế 99 không hợp lệ, phải từ 1 đến 99". Đó là sức mạnh của **giá trị biên** ([G5.06](06-test-plan.md)).

### 8.3. Ba điều coverage không đo được

1. **Có assert hay không.** Test gọi `seat.hold()` rồi không kiểm tra gì vẫn tăng coverage.
2. **Dữ liệu có đủ khó không** (ví dụ trên).
3. **Code còn thiếu.** Nếu bạn quên viết luôn đoạn kiểm tra "ghế thuộc sơ đồ", không có dòng nào để coverage báo đỏ. Coverage chỉ đo code **đang có**.

### 8.4. Vậy dùng coverage thế nào cho đúng?

- **Coverage thấp là tín hiệu chắc chắn**: dòng đỏ là dòng chắc chắn chưa có test nào. Dùng báo cáo để **tìm chỗ chưa test**, không phải để khoe con số.
- **Coverage cao là điều kiện cần, không đủ.** Cần thêm mutation testing (mục 9) để biết test có thật sự kiểm tra không.
- **Định luật Goodhart**: "khi một thước đo trở thành mục tiêu, nó không còn là thước đo tốt". Ép 100% coverage dẫn tới test cho getter, test không assert, chỉ để đẩy số.
- **Đặt ngưỡng theo vùng**: `domain` (logic nghiệp vụ, rẻ để test) đặt cao; code "keo dán" (`main`, cấu hình) thấp hơn. Roadmap GĐ5 đặt đầu ra: **coverage ≥ 70% cho domain logic**. TicketHub đang ở 94% branch, nên ngưỡng hợp lý là "không được tụt", ví dụ 90%.

### 8.5. Biến coverage thành cổng: `jacoco:check`

Hiện tại JaCoCo chỉ báo cáo, không bao giờ làm build đỏ. Thêm một execution `check` vào plugin JaCoCo (đã thử trên bản sao repo):

```xml
<execution>
  <id>check-domain</id>
  <phase>verify</phase>
  <goals>
    <goal>check</goal>
  </goals>
  <configuration>
    <rules>
      <rule>
        <element>PACKAGE</element>
        <includes>
          <include>io.tickethub.domain</include>
        </includes>
        <limits>
          <limit>
            <counter>BRANCH</counter>
            <value>COVEREDRATIO</value>
            <minimum>0.90</minimum>
          </limit>
        </limits>
      </rule>
    </rules>
  </configuration>
</execution>
```

Đặt `minimum` là `0.95` thì build đỏ với thông báo thật:

```
[WARNING] Rule violated for package io.tickethub.domain: branches covered ratio is 0.94, but expected minimum is 0.95
[ERROR] Failed to execute goal org.jacoco:jacoco-maven-plugin:0.8.16:check (check-domain) on project tickethub: Coverage checks have not been met.
```

Đặt `0.90` thì xanh. Để ý `<element>PACKAGE</element>` + `<include>io.tickethub.domain</include>`: chỉ package `domain` bị đo; package con `domain.error` là một package khác, không bị tính.

> ✅ **Tự kiểm tra 8:** Một bạn đề xuất ngưỡng 100% branch cho `domain` "để chắc ăn". Bạn phản biện thế nào?
> <details><summary>Đáp án</summary>(1) Mục 8.2 cho thấy 100% vẫn có thể sai, nên 100% không "chắc ăn" hơn. (2) Có những nhánh rất khó hoặc vô nghĩa để phủ (ví dụ nhánh phòng thủ không thể xảy ra); người viết sẽ bị ép viết test vô nghĩa hoặc xóa code phòng thủ. (3) Mọi thay đổi nhỏ đều có thể làm build đỏ vì một nhánh vặt, làm chậm team. Ngưỡng hợp lý: "không thấp hơn mức hiện tại", kết hợp mutation testing để đo chất lượng test.</details>

---

## 9. Mutation testing: kiểm tra chính bộ test

### 9.1. Ý tưởng

Câu hỏi coverage không trả lời được: "**nếu code có bug, test có phát hiện không?**" Cách trả lời thẳng nhất: **cố ý tạo bug**, rồi xem test có đỏ không.

Ví dụ đời thường: đội an ninh sân bay cho người giấu một con dao **giả** trong hành lý để kiểm tra nhân viên soi chiếu. Nhân viên phát hiện thì hệ thống tốt. Dao giả lọt qua thì phải huấn luyện lại, dù hôm đó chưa có con dao thật nào.

Thuật ngữ:

| Thuật ngữ | Nghĩa |
|---|---|
| **Mutant** | Một bản sao code bị sửa **đúng một** chỗ nhỏ, ví dụ `>` thành `>=` |
| **Mutator** (toán tử đột biến) | Quy tắc tạo mutant, ví dụ "đảo điều kiện", "đổi biên", "xóa lời gọi method" |
| **Killed** (bị giết) | Có ít nhất một test đỏ khi chạy với mutant. Tốt: test phát hiện được bug giả |
| **Survived** (sống sót) | Mọi test vẫn xanh với mutant. Có một hành vi mà **không test nào kiểm tra** |
| **No coverage** | Không test nào chạy qua dòng bị sửa. Mutant sống "mặc định" |
| **Mutation score** | Số mutant bị giết / tổng số mutant |
| **Test strength** (PIT) | Số mutant bị giết / số mutant **có test chạy qua** (bỏ phần no coverage) |

### 9.2. Mô phỏng bằng tay trên `Seat`

Đây là phần cốt lõi của `Seat` (xem [`Seat.java`](../../../src/main/java/io/tickethub/domain/Seat.java); số dòng ghi trong chú thích):

```java
public void hold() {
  if (status != AVAILABLE) {                         // dòng 68
    throw new SeatNotAvailableException(code, status);
  }
  status = HELD;
}

public void confirm() { transition(HELD, BOOKED); }      // dòng 80
public void release() { transition(HELD, AVAILABLE); }   // dòng 89
public void cancel()  { transition(BOOKED, AVAILABLE); } // dòng 98

private void transition(SeatStatus expected, SeatStatus target) {
  if (status != expected) {                          // dòng 107
    throw new InvalidSeatTransitionException(code, status, target);
  }
  status = target;
}
```

Và bộ test "đường vui" ở mục 1, viết đầy đủ thành hai test:

```java
class SeatHappyPathTest {

  @Test
  void holdConfirmCancel() {
    Seat seat = new Seat(SeatCode.parse("A1"));

    seat.hold();
    assertThat(seat.status()).isEqualTo(HELD);
    seat.confirm();
    assertThat(seat.status()).isEqualTo(BOOKED);
    seat.cancel();
    assertThat(seat.status()).isEqualTo(AVAILABLE);
  }

  @Test
  void holdThenRelease() {
    Seat seat = new Seat(SeatCode.parse("A1"));

    seat.hold();
    seat.release();

    assertThat(seat.status()).isEqualTo(AVAILABLE);
  }
}
```

Bạn đóng vai công cụ mutation testing. Lấy từng mutant, chạy hai test trong đầu, ghi kết quả.

**Mutant 1: đảo điều kiện ở `hold`** (dòng 68: `status != AVAILABLE` → `status == AVAILABLE`).

| Bước | Trạng thái ghế | Chuyện xảy ra |
|---|---|---|
| `new Seat(A1)` | `AVAILABLE` | |
| `seat.hold()` | `AVAILABLE` | Điều kiện mới `status == AVAILABLE` là **đúng** → ném `SeatNotAvailableException` |
| | | Test `holdConfirmCancel` đỏ (exception không mong đợi) |

Kết quả: **KILLED**. Để ý: test đỏ do **exception**, không phải do assert. Exception bất ngờ cũng giết mutant.

**Mutant 2: xóa lời gọi `transition` trong `confirm`** (dòng 80: thân method thành rỗng).

| Bước | Trạng thái | Chuyện xảy ra |
|---|---|---|
| `hold()` | `HELD` | |
| `confirm()` | `HELD` (không đổi!) | Không làm gì |
| `assertThat(status).isEqualTo(BOOKED)` | | Thực tế là `HELD` → đỏ |

Kết quả: **KILLED**, nhờ assert ngay sau `confirm()`. (Kể cả không có assert đó, bước `cancel()` từ `HELD` sẽ ném `InvalidSeatTransitionException`, test vẫn đỏ. Tự kiểm tra lại lập luận này.)

**Mutant 3: bỏ hẳn điều kiện ở `hold`** (dòng 68: `if (status != AVAILABLE)` → `if (false)`). Đây đúng là bug ở mục 1: "quên kiểm tra".

| Bước | Trạng thái | Chuyện xảy ra |
|---|---|---|
| `new Seat(A1)` | `AVAILABLE` | |
| `hold()` | `HELD` | Không kiểm tra gì, gán `HELD`. Kết quả **giống hệt** code gốc, vì ghế đang trống |
| `confirm()`, `cancel()`... | | Giống hệt code gốc |

Hai test **không bao giờ gọi `hold()` trên ghế đã bị giữ**, nên không thể phân biệt code có kiểm tra hay không. Kết quả: **SURVIVED**. Đây là thông điệp quý nhất của mutation testing: "**có một dòng code mà xóa đi cũng không test nào biết**".

**Mutant 4: bỏ điều kiện ở `transition`** (dòng 107 → `if (false)`): tương tự, cả hai test chỉ gọi `confirm/release/cancel` từ đúng trạng thái. **SURVIVED.**

**Mutant 5: `isAvailable()` luôn trả `true`.** Hai test không gọi `isAvailable()`. **NO_COVERAGE.**

### 9.3. Chạy thật bằng PIT, và so với mô phỏng

Chạy PIT (cách cài ở mục 10) cho class `Seat` với đúng bộ test trên, dùng nhóm mutator mặc định cộng thêm mutator "bỏ điều kiện" (`REMOVE_CONDITIONALS_EQUAL_ELSE`). Kết quả thật:

```
SURVIVED     <init>      L40   removed conditional - replaced equality check with false
SURVIVED     hold        L68   removed conditional - replaced equality check with false
SURVIVED     transition  L107  removed conditional - replaced equality check with false
KILLED       confirm     L80   removed call to io/tickethub/domain/Seat::transition
KILLED       release     L89   removed call to io/tickethub/domain/Seat::transition
KILLED       cancel      L98   removed call to io/tickethub/domain/Seat::transition
KILLED       status      L54   replaced return value with null for io/tickethub/domain/Seat::status
NO_COVERAGE  isAvailable L59   (2 mutant)
NO_COVERAGE  code        L49   replaced return value with null
NO_COVERAGE  toString    L103  replaced return value with ""
>> Generated 11 mutations Killed 4 (36%)
```

Khớp với mô phỏng, và PIT còn tìm thêm một mutant sống ta chưa nghĩ tới: **dòng 40**, kiểm tra `code == null` trong constructor. Không test nào tạo `Seat` với mã null.

Giờ chạy lại với **bộ test thật của repo** (`SeatTest` + `SeatTransitionTest`), cùng bộ mutator:

```
KILLED  <init>      L40   ...  bởi rejectsNullCode()
KILLED  hold        L68   ...  bởi holdingAHeldSeatFailsWithSeatNotAvailable()
KILLED  transition  L107  ...  bởi releasingAnAvailableSeatFails()
...
NO_COVERAGE toString L103
>> Generated 11 mutations Killed 10 (91%)
```

Ba mutant "quên kiểm tra" đều bị giết, và PIT chỉ đích danh **test nào** giết. Ma trận 12 ô của `SeatTransitionTest` (mọi trạng thái × mọi hành động) chính là thứ giết các mutant này: nó có các ô "hành động sai ở trạng thái sai phải ném lỗi".

> 💬 **Nói thật về mutator mặc định.** Chạy bộ test đường vui với **chỉ nhóm mặc định** của PIT, kết quả là 7/11 bị giết, 4 no coverage, **test strength 100%**: không mutant nào có test chạy qua mà sống. Nhóm mặc định *đảo* điều kiện (`!=` → `==`), mà đảo điều kiện ở `hold` thì ghế trống cũng bị từ chối, nên test đường vui vẫn giết được. Phải bật thêm mutator *bỏ* điều kiện mới lộ ra lỗ hổng "không test nào thử giữ ghế đã bị giữ". Bài học: con số của PIT phụ thuộc **bộ mutator**; hãy đọc **danh sách mutant sống**, đừng chỉ nhìn phần trăm.

### 9.4. Mutant tương đương

Có những mutant **không thể** bị giết, vì chúng không đổi hành vi:

```java
static int max(int a, int b) {
  return a >= b ? a : b;   // mutant đổi biên: a > b ? a : b
}
```

Khi `a == b`, bản gốc trả `a`, mutant trả `b`, mà `a == b` nên kết quả như nhau. Không test nào phân biệt được. Đây là **mutant tương đương** (equivalent mutant). Gặp mutant sống, hãy hỏi "có input nào làm hai bản khác nhau không?" Không có thì bỏ qua nó (đó cũng là lý do không đặt mục tiêu mutation score 100%).

---

## 10. PIT trên domain thật của TicketHub

### 10.1. PIT chạy thế nào bên trong

**PIT** (pitest) là công cụ mutation testing phổ biến nhất cho Java. Một lần chạy đi qua 5 bước:

```
 1. Chạy toàn bộ test MỘT lần, có đo coverage
       → biết: test nào chạy qua dòng nào
 2. Sinh mutant bằng cách sửa BYTECODE (không sửa mã nguồn)
       → mỗi mutant = 1 chỗ sửa, theo các mutator đã chọn
 3. Với mỗi mutant:
       nạp class đã sửa vào một JVM con ("minion")
       chỉ chạy các test có đi qua dòng bị sửa (nhờ bước 1)
       dừng ngay khi có test đỏ
 4. Phân loại: KILLED, SURVIVED, NO_COVERAGE, TIMED_OUT (mutant gây lặp vô hạn), ...
 5. Sinh báo cáo HTML trong target/pit-reports/
```

Bước 1 và 3 là mẹo giúp PIT dùng được trong thực tế: nếu với mỗi mutant đều chạy **toàn bộ** test, chi phí sẽ là (số mutant) × (thời gian toàn bộ test).

### 10.2. Thêm PIT vào TicketHub (profile riêng)

Mutation testing chậm hơn test thường nhiều lần, nên **không** gắn vào `verify`. Đặt trong một **profile** (chỉ chạy khi gọi `-Pmutation`). Đoạn này đã chạy thật với Java 25 và JUnit 6 của repo:

```xml
<profiles>
  <profile>
    <id>mutation</id>
    <build>
      <plugins>
        <plugin>
          <groupId>org.pitest</groupId>
          <artifactId>pitest-maven</artifactId>
          <version>1.30.2</version>
          <dependencies>
            <dependency>
              <groupId>org.pitest</groupId>
              <artifactId>pitest-junit5-plugin</artifactId>
              <version>1.2.3</version>
            </dependency>
          </dependencies>
          <configuration>
            <targetClasses>
              <param>io.tickethub.domain.*</param>
            </targetClasses>
            <targetTests>
              <param>io.tickethub.domain.*</param>
            </targetTests>
          </configuration>
        </plugin>
      </plugins>
    </build>
  </profile>
</profiles>
```

(Phiên bản là bản mới nhất lúc viết bài; khi làm thật, kiểm tra lại trên Maven Central và đưa vào `<properties>` như các plugin khác.)

Chạy:

```bash
./mvnw -Pmutation test-compile org.pitest:pitest-maven:mutationCoverage
```

`test-compile` bảo đảm code và test đã được biên dịch trước khi PIT bắt đầu. `pitest-junit5-plugin` là cầu nối để PIT chạy được test viết trên JUnit Platform.

### 10.3. Kết quả thật trên `io.tickethub.domain`

```
>> Line Coverage (for mutated classes only): 91/94 (97%)
>> Generated 48 mutations Killed 44 (92%)
>> Mutations with no coverage 3. Test strength 98%
> Total  : 22 seconds
```

48 mutant, 44 bị giết, 3 không có test chạy qua (`Seat.toString` và hai method `seat()` của hai exception), và **1 mutant sống**:

```
Money.isZero : replaced boolean return with true → SURVIVED
```

PIT thay `return amount.signum() == 0;` bằng `return true;`. Mọi test vẫn xanh. Lý do: test duy nhất gọi `isZero()` là với số tiền 0, nên "luôn trả true" cũng qua. Đây chính là **hình thoi vàng ở dòng 108** mà JaCoCo đã chỉ ở mục 7.3, nhưng lần này PIT nói rõ **hậu quả**: "hàm `isZero` có thể trả sai cho mọi số tiền khác 0 mà không ai biết".

Sửa: thêm một test.

```java
@Test
void nonZeroAmountIsNotZero() {
  assertThat(Money.vnd(1).isZero()).isFalse();
}
```

Chạy lại: **45/48 bị giết**, mutant `isZero` bị giết, và JaCoCo báo `Money` 16/16 nhánh.

### 10.4. Chi phí, và lúc nào chạy

- 22 giây cho domain M0 (9 class, 75 test). Domain ở M8 có thể lớn gấp hàng chục lần.
- Giữ chi phí trong tầm tay: giới hạn `targetClasses` vào `domain`; bật `<withHistory>true</withHistory>` để lần sau chỉ phân tích lại phần đã đổi; chạy hằng đêm thay vì mỗi PR.
- Muốn biến thành cổng: tham số `<mutationThreshold>` làm build đỏ khi mutation score dưới ngưỡng.

---

## 11. Độ phức tạp: cyclomatic và cognitive

### 11.1. Cyclomatic complexity

**Cyclomatic complexity** (độ phức tạp vòng, Thomas McCabe, 1976) đếm số **đường đi độc lập** qua một method. Cách đếm Checkstyle dùng: bắt đầu từ **1**, cộng 1 cho mỗi `if`, `while`, `for`, `case`, `catch`, `?:`, `&&`, `||`.

Vì sao quan tâm: mỗi đường đi độc lập cần ít nhất một test đi qua. Complexity 10 nghĩa là cần tối thiểu 10 test để phủ hết nhánh.

Tính cho constructor của `SeatCode`:

```java
public SeatCode {
  if (row < FIRST_ROW || row > LAST_ROW) { ... }        // if: +1, ||: +1
  if (number < 1 || number > MAX_NUMBER) { ... }        // if: +1, ||: +1
}
```

1 + 2 + 2 = **5**. Checkstyle (chạy thật với ngưỡng tạm hạ xuống 1 để nó in số đo của mọi method) báo đúng: `SeatCode.java:[36,3] CyclomaticComplexity: Cyclomatic Complexity is 5`.

### 11.2. Cognitive complexity

Cyclomatic đếm **nhánh**, không quan tâm code **dễ đọc** hay không. Hai method dưới đây (số cyclomatic đã kiểm bằng Checkstyle):

```java
static String label(SeatStatus status) {        // cyclomatic = 4 (1 + 3 case)
  switch (status) {
    case AVAILABLE:
      return ".";
    case HELD:
      return "H";
    case BOOKED:
      return "X";
    default:
      return "?";
  }
}

static int score(Seat seat, int row, int col) {  // cyclomatic = 5
  if (seat.isAvailable()) {
    for (int c = 0; c < col; c++) {
      if (c == col / 2 && row < 3) {
        return 10;
      }
    }
  } else {
    return 0;
  }
  return 1;
}
```

Cyclomatic gần bằng nhau (4 và 5), nhưng ai cũng thấy `label` dễ đọc hơn nhiều. **Cognitive complexity** (do SonarSource đề xuất, dùng trong SonarQube) cố đo đúng cảm giác đó. Quy tắc chính: +1 cho mỗi cấu trúc ngắt dòng chảy (`if`, `else`, `switch`, vòng lặp, `catch`, chuỗi `&&`/`||`), **cộng thêm điểm theo độ lồng** cho cấu trúc nằm bên trong cấu trúc khác; còn `switch` chỉ tính +1 cho cả khối dù có bao nhiêu `case`.

| Cấu trúc trong `score` | Điểm | Lý do |
|---|---|---|
| `if (seat.isAvailable())` | +1 | Lồng mức 0 |
| `for` | +2 | +1, cộng 1 vì lồng mức 1 |
| `if (c == ...)` | +3 | +1, cộng 2 vì lồng mức 2 |
| `&&` | +1 | Chuỗi toán tử logic |
| `else` | +1 | |
| **Tổng** | **8** | |

`label`: chỉ có `switch` → **1**. Cognitive phạt **lồng nhau** nặng, đúng với trải nghiệm đọc code.

Dùng các chỉ số này như **tín hiệu** chỉ chỗ cần xem lại (tách method, đảo điều kiện để thoát sớm), không phải mục tiêu tự thân.

---

## 12. SonarQube và quality gate

### 12.1. SonarQube là gì

**SonarQube** là nền tảng tổng hợp chất lượng code: một **server** lưu kết quả và hiển thị dashboard, và một **scanner** chạy trong CI phân tích code, đọc thêm báo cáo coverage (file `jacoco.xml` mà `jacoco:report` đã sinh), rồi gửi kết quả lên server. Bản dịch vụ đám mây là SonarQube Cloud (trước đây gọi là SonarCloud), miễn phí cho dự án mã nguồn mở công khai.

Sonar phân loại vấn đề thành: **bug** (độ tin cậy), **vulnerability** và **security hotspot** (bảo mật; hotspot là chỗ cần người xem xét), **code smell** (khả năng bảo trì), cộng với độ trùng lặp và coverage.

### 12.2. Quality gate và "code mới"

**Quality gate** là tập điều kiện mà dự án (hoặc PR) phải đạt; không đạt thì Sonar báo đỏ, và CI có thể chặn merge.

Quality gate mặc định "Sonar way" **chỉ xét code mới**, với 4 điều kiện:

1. Không có vấn đề mới (và các xếp hạng tin cậy, bảo mật, bảo trì phải là A).
2. 100% security hotspot mới đã được xem xét.
3. Coverage trên code mới ≥ 80%.
4. Trùng lặp trên code mới ≤ 3%.

(Với PR, "code mới" là phần thay đổi so với nhánh đích. Điều kiện coverage và trùng lặp chỉ bắt đầu áp dụng khi có từ 20 dòng mới trở lên.)

Vì sao "chỉ code mới"? Bật Sonar trên một dự án 5 năm tuổi thường ra hàng nghìn vấn đề. Đòi sửa hết trước khi merge bất cứ thứ gì thì team bỏ cuộc. Đòi **code mới phải sạch** thì chất lượng tăng dần theo thời gian, và chỗ nào hay bị sửa sẽ được dọn trước.

### 12.3. TicketHub có cần SonarQube không?

> 💬 **Nói thật:** ở M0, Checkstyle + Spotless + compiler nghiêm + JaCoCo đã phủ phần lớn những gì Sonar làm cho một dự án nhỏ. Sonar đáng giá khi: nhiều người cùng làm (dashboard chung), dự án lớn (theo dõi xu hướng), hoặc cần phân tích bảo mật. Roadmap đặt "quality gate" là sản phẩm của **M4**: lúc đó dùng SonarQube Cloud cho repo công khai là hợp lý, và đó cũng là kỹ năng nhà tuyển dụng hay hỏi.

---

## 13. Luyện tập

Làm trên repo TicketHub, ở một nhánh thử nghiệm (ví dụ `test/QA-00-thu-cong-cu`), và **không merge** những thay đổi chỉ để thử.

### Bài 1: Đọc báo cáo JaCoCo và lấp hai nhánh thiếu

1. Chạy `./mvnw verify`, mở `target/site/jacoco/index.html`.
2. Đi vào `io.tickethub.domain` → `Money` → `Money.java`. Tìm hai hình thoi vàng.
3. Viết test để cả hai thành xanh.

**Kết quả mong đợi:** `Money` đạt 16/16 nhánh; package `domain` 36/36.

<details>
<summary>🔑 Lời giải</summary>

Hai hình thoi vàng ở dòng 47 (`currencyCode == null` chưa đúng lần nào) và dòng 108 (`isZero` chưa trả `false` lần nào). Thêm vào `MoneyTest` (lớp `Creation` và `Arithmetic`, hoặc chỗ phù hợp):

```java
@Test
void ofRejectsNullCurrencyCode() {
  assertThatThrownBy(() -> Money.of("100", null)).isInstanceOf(InvalidInputException.class);
}

@Test
void nonZeroAmountIsNotZero() {
  assertThat(Money.vnd(1).isZero()).isFalse();
}
```

Đã chạy thật: sau khi thêm, JaCoCo báo `Money` 16/16 nhánh, và `verify` (gồm Spotless, Checkstyle) vẫn xanh.

</details>

### Bài 2: Tính cyclomatic complexity bằng tay

Tính cho: (a) `SeatCode.parse`; (b) `Money.of`; (c) `Seat.transition`. Rồi kiểm tra: tạm sửa `CyclomaticComplexity` trong `config/checkstyle/checkstyle.xml` thành `max = 1`, chạy `./mvnw checkstyle:check`, đọc số đo, và **trả lại** cấu hình cũ.

<details>
<summary>🔑 Đáp án</summary>

- (a) `parse`: 1 + `if (text == null)` + `if (!matcher.matches())` = **3**.
- (b) `Money.of`: 1 + `if` + `||` + `catch (NumberFormatException)` + `catch (IllegalArgumentException)` = **5**.
- (c) `transition`: 1 + `if` = **2**.

Checkstyle báo đúng các số này (`SeatCode.java:[54,3] ... is 3`, `Money.java:[46,3] ... is 5`, `Seat.java:[106,3] ... is 2`). Để ý: mỗi `catch` cũng là một nhánh.

</details>

### Bài 3: Mutant bằng tay cho `SeatCode`

Cho dòng `if (number < 1 || number > MAX_NUMBER)`. Liệt kê 3 mutant, và với mỗi mutant, chỉ ra **test nào trong `SeatCodeTest` hiện có** giết nó.

<details>
<summary>🔑 Đáp án</summary>

| Mutant | Input phân biệt được | Test giết nó |
|---|---|---|
| `number < 1` → `number <= 1` | Ghế số 1 (bản gốc nhận, mutant từ chối) | `acceptsValidCodes` với `"A1"` |
| `number > 99` → `number >= 99` | Ghế số 99 | `acceptsValidCodes` với `"Z99"` (đã chạy thử: đỏ ở case thứ 2) |
| `||` → `&&` | Số 0 hoặc 100 (bản gốc từ chối; mutant nhận, vì không số nào vừa < 1 vừa > 99) | `rejectsNumberOutside1To99` với 0 hoặc 100 |

Cả ba mutant chỉ bị giết vì bộ test có giá trị **ở đúng biên**. Đây là cầu nối sang [G5.06](06-test-plan.md).

</details>

### Bài 4: Chạy PIT, đọc báo cáo, giết mutant sống

1. Thêm profile `mutation` (mục 10.2) vào `pom.xml` trên nhánh thử.
2. Chạy `./mvnw -Pmutation test-compile org.pitest:pitest-maven:mutationCoverage`.
3. Mở `target/pit-reports/index.html` (nếu thư mục con có tên theo ngày giờ, vào thư mục mới nhất).

**Kết quả mong đợi:** khoảng 48 mutant, 44 bị giết, 1 sống ở `Money.isZero`, 3 không có coverage. (Số có thể lệch nhẹ nếu phiên bản PIT khác.)

4. Nếu đã làm bài 1, chạy lại: mutant `isZero` phải chuyển sang KILLED (45/48).
5. Câu hỏi: 3 mutant NO_COVERAGE còn lại có đáng viết test không?

<details>
<summary>🔑 Đáp án câu 5</summary>

- `Seat.toString` → `""`: `toString` dùng cho log và thông báo lỗi. Một test `hasToString("A1(AVAILABLE)")` rẻ và có ích khi gỡ lỗi sau này, nên có thể viết.
- `SeatNotAvailableException.seat()` và `InvalidSeatTransitionException.seat()` trả `null`: tầng CLI (các story SEAT) sẽ dùng các getter này để in thông báo. Hợp lý nhất là thêm assert `e.seat()` vào các test lỗi sẵn có (ví dụ trong `isInstanceOfSatisfying` của `SeatTest`), không cần test riêng.

Đây là quyết định theo **giá trị**, không theo con số: không phải mutant nào cũng đáng một test riêng.

</details>

### Bài 5: Tái hiện "100% coverage mà sai"

Trên nhánh thử: đổi `>` thành `>=` trong điều kiện số ghế của `SeatCode`; xóa tạm `SeatCodeTest.java`; thêm `SeatCodeCoverageTest` ở mục 8.2. Chạy `./mvnw test jacoco:report`.

**Kết quả mong đợi:** mọi test xanh; báo cáo JaCoCo của `SeatCode`: 100% lệnh, 12/12 nhánh, 20/20 dòng. Sau đó khôi phục `SeatCodeTest.java` (`git checkout -- src/test`) và chạy lại: case `Z99` đỏ.

Câu hỏi thêm: nếu chạy PIT với `SeatCodeCoverageTest` trên code **có bug**, mutant nào sống, và nó gợi ý gì?

<details>
<summary>🔑 Đáp án</summary>

Đã chạy thật: 13 mutant, 10 bị giết, **3 mutant "đổi biên" sống**: một ở dòng 37 (`row > LAST_ROW` → `>=`, vì không test nào dùng hàng `Z`) và hai ở dòng 41 (`number < 1` → `<= 1` vì không test nào dùng số 1; `number >= MAX_NUMBER` → `> MAX_NUMBER` vì không test nào dùng số 99).

Mutant cuối rất đáng chú ý: PIT nói "đổi `>=` thành `>` mà không test nào biết". Mà `>` chính là **code đúng**! Mutant sống ngay chỗ có bug, vì không test nào chốt hành vi ở số 99. Viết test cho biên 99 theo đặc tả glossary ("số ghế từ 1 đến 99") sẽ đỏ ngay và lộ bug. Mutant sống không chỉ nói "thiếu test", nó thường chỉ **đúng chỗ** cần nhìn.

</details>

### Bài 6: Thử ngưỡng JaCoCo

Thêm execution `check-domain` (mục 8.5) với `minimum` = `0.95`. Chạy `./mvnw verify`, đọc thông báo. Đổi thành `0.90`, chạy lại.

**Kết quả mong đợi:** lần đầu đỏ với "branches covered ratio is 0.94, but expected minimum is 0.95"; lần hai xanh. Nếu đã làm bài 1 trước, lần đầu cũng xanh (36/36 = 1,00).

---

## 14. Áp dụng vào TicketHub

Đề xuất một story nhỏ cho Sprint 3–4, ví dụ **QA-01 · Cổng chất lượng cho domain · 2 SP**. Phần này đi qua các quyết định; bạn tự viết cấu hình.

### 14.1. Quyết định 1: đo coverage bằng bộ đếm nào, ngưỡng bao nhiêu?

| Phương án | Ưu | Nhược |
|---|---|---|
| LINE ≥ 80% toàn project | Dễ hiểu | Dòng `main` của CLI kéo số xuống; line coverage dễ dãi hơn branch (mục 8.1) |
| **BRANCH ≥ 90% chỉ cho package `domain`** | Đo đúng chỗ có logic; khắt khe hơn | Phải cập nhật `include` khi có package domain mới |
| 100% | "Tuyệt đối" | Mục 8.2: vẫn có thể sai; ép viết test vô nghĩa |

Gợi ý: phương án 2, với ngưỡng bằng hoặc thấp hơn một chút so với mức hiện tại, để ngưỡng có tác dụng **chặn tụt**. Roadmap chỉ đòi ≥ 70% cho domain; đặt 90% vì bạn đang ở 94% và muốn giữ.

### 14.2. Quyết định 2: mutation testing chạy lúc nào?

| Phương án | Ưu | Nhược |
|---|---|---|
| Trong `verify`, mỗi PR | Phản hồi sớm nhất | CI chậm dần khi domain lớn |
| **Profile riêng + workflow hằng đêm, có `mutationThreshold`** | CI của PR vẫn nhanh; vẫn có cảnh báo hằng ngày | Phản hồi chậm một ngày |
| Chạy tay khi nhớ | Không tốn gì | Sẽ không ai nhớ |

Gợi ý: phương án 2. Workflow riêng, ví dụ `.github/workflows/mutation.yml`, với `on: schedule: - cron: '0 19 * * *'` (19:00 UTC là 02:00 giờ Việt Nam) cộng `workflow_dispatch` để bấm chạy tay; tải `target/pit-reports/` lên làm artifact như `ci.yml` đang làm với báo cáo JaCoCo.

### 14.3. Quyết định 3: khi một luật Checkstyle "vướng"

Thứ tự ưu tiên: (1) **sửa code** cho đúng luật; (2) nếu luật sai **trong đúng trường hợp đó**, tắt cục bộ và ghi lý do (Checkstyle hỗ trợ module `SuppressWarningsHolder` kết hợp `SuppressWarningsFilter` để dùng `@SuppressWarnings("checkstyle:...")`, hoặc file suppression; cả hai cần cấu hình thêm); (3) chỉ đổi ngưỡng toàn cục khi có lý do chung, ghi vào PR. Không bao giờ hạ ngưỡng chỉ để PR của mình qua.

### 14.4. Test case của story QA-01

| # | Kiểm tra | Mong đợi |
|---|---|---|
| 1 | Thêm một method domain có nhánh chưa test | `verify` đỏ ở `jacoco:check` với thông báo về package `domain` |
| 2 | Thêm method chưa test ở `TicketHubApp` | `verify` vẫn xanh (ngoài phạm vi ngưỡng) |
| 3 | Chạy `-Pmutation` | Báo cáo sinh ra; mutation score ≥ ngưỡng đã chọn |
| 4 | Xóa điều kiện ở `Seat.hold` trên nhánh thử | Test đỏ (bộ test bảo vệ) |

### 14.5. Ghi chú cho PR

```markdown
### Cổng chất lượng
- Thêm `jacoco:check`: BRANCH ≥ 0.90 cho package `io.tickethub.domain` (hiện tại 0.94 → 1.00 sau test mới).
- Thêm profile `mutation` (PIT 1.30.2 + pitest-junit5-plugin 1.2.3), chạy hằng đêm.
  Kết quả hiện tại: 48 mutant, 45 killed, 3 no coverage, 0 survived.
- Đã cân nhắc: ngưỡng LINE toàn project (bị `main` kéo xuống), PIT trong mỗi PR (chậm dần khi domain lớn).
```

---

## 15. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Tắt luật Checkstyle khi bị báo | Mất lưới an toàn cho cả team | Sửa code; chỉ tắt cục bộ có lý do |
| Sửa lỗi định dạng bằng tay từng dòng | Tốn thời gian, dễ sót | `./mvnw spotless:apply` |
| Spotless báo mọi file sai mà nội dung giống hệt | Thường là xuống dòng CRLF/LF | Kiểm tra `.gitattributes`, thiết lập `core.autocrlf` |
| Đẩy coverage bằng test không assert | Coverage tăng, chất lượng không tăng (mục 8.3) | Mutation testing sẽ lộ ra; viết assert thật |
| Ép 100% coverage mọi nơi | Goodhart; test vô nghĩa | Ngưỡng theo vùng, chống tụt |
| Coi coverage cao là "đã test đủ" | 100% vẫn sai được (mục 8.2) | Thêm giá trị biên, mutation testing |
| Chỉ nhìn phần trăm của PIT | Con số phụ thuộc bộ mutator (mục 9.3) | Đọc danh sách mutant sống |
| Cố giết mọi mutant | Có mutant tương đương, không thể giết | Hỏi "có input nào phân biệt không?" |
| Chạy PIT trên toàn project mỗi PR | Chậm, team sẽ tắt nó đi | Giới hạn `domain`, chạy hằng đêm, `withHistory` |
| Bật công cụ mới trên code cũ → hàng nghìn lỗi → bỏ cuộc | Không ai sửa nổi một lúc | Quality gate chỉ cho code mới |
| Nghĩ "Checkstyle không báo" là "code không có bug" | Checkstyle không biết kiểu, không chạy code (mục 6.4) | Kết hợp nhiều tầng: test, SpotBugs/Error Prone, review |

---

## 16. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Coverage 90% có nghĩa là code được test tốt không?</summary>

Không. Coverage chỉ nói 90% code **đã chạy** khi test chạy. Nó không nói test có assert, có dùng dữ liệu biên, hay có code nào còn thiếu. Ví dụ: `SeatCode` với bug `>=` thay `>` vẫn đạt 100% lệnh, nhánh và dòng với một bộ test không thử số 99. Coverage hữu ích theo chiều ngược lại: dòng **chưa** phủ chắc chắn chưa được test. Muốn đo chất lượng test, dùng mutation testing, giá trị biên, và review test.

</details>

<details>
<summary><b>Q2.</b> Mutation testing là gì? Khác coverage thế nào?</summary>

Tạo nhiều bản code bị sửa một chỗ nhỏ (mutant: đảo điều kiện, đổi biên, xóa lời gọi, đổi giá trị trả về), chạy test với từng bản. Test đỏ là mutant bị giết (test tốt); test vẫn xanh là mutant sống, tức có hành vi không test nào kiểm tra. Coverage hỏi "test có **đi qua** không", mutation hỏi "test có **phát hiện thay đổi** không". Ví dụ thật ở TicketHub: `Money.isZero` có 100% dòng được phủ, nhưng mutant "luôn trả true" sống vì không test nào hỏi số tiền khác 0. Chi phí cao hơn nhiều, nên thường giới hạn vào domain và chạy định kỳ.

</details>

<details>
<summary><b>Q3.</b> Formatter, linter, static analyzer khác nhau thế nào? Kể ví dụ.</summary>

Formatter đổi **trình bày** mà không đổi ý nghĩa (google-java-format qua Spotless). Linter kiểm tra **luật** về quy ước và mẫu cú pháp trên mã nguồn (Checkstyle: tên, độ dài, `catch (Exception)`). Static analyzer sâu hơn, hiểu kiểu dữ liệu và luồng dữ liệu để tìm **bug** (SpotBugs đọc bytecode, Error Prone chạy trong `javac`, CodeQL cho bảo mật). Ví dụ phân biệt: `a == b` với hai biến `String`: Checkstyle không thấy (không biết kiểu), SpotBugs thấy.

</details>

<details>
<summary><b>Q4.</b> Quality gate là gì? Vì sao chỉ áp lên code mới?</summary>

Tập điều kiện bắt buộc trước khi merge/phát hành, ví dụ "Sonar way": không có vấn đề mới, mọi security hotspot mới đã xem, coverage code mới ≥ 80%, trùng lặp code mới ≤ 3%. Áp lên code mới vì dự án cũ thường có hàng nghìn vấn đề tồn đọng; đòi sửa hết trước sẽ làm team tê liệt hoặc bỏ công cụ. Đòi code mới sạch thì chất lượng tăng dần, và vùng code hay sửa được dọn trước.

</details>

<details>
<summary><b>Q5.</b> Cyclomatic complexity và cognitive complexity khác nhau ra sao?</summary>

Cyclomatic đếm số đường đi độc lập (1 + số điểm rẽ nhánh), liên quan trực tiếp đến số test tối thiểu để phủ nhánh. Cognitive đo độ khó **đọc hiểu**: phạt cấu trúc lồng nhau nặng hơn, và tính cả `switch` chỉ +1. Một `switch` 3 case có cyclomatic 4 nhưng cognitive 1; một `if` trong `for` trong `if` (kèm `&&` và `else`) có cyclomatic 5 nhưng cognitive 8. Cả hai là tín hiệu để xem lại code, không phải mục tiêu.

</details>

---

## 17. Ôn tập

### 17.1. Tóm tắt

- `./mvnw verify` của TicketHub: enforcer → JaCoCo agent → compile (`-Xlint:all`, warning = lỗi) → test → jar → JaCoCo report (không bao giờ đỏ) → Spotless check → Checkstyle check (cả code test).
- Spotless lo trình bày (`spotless:apply` để sửa); Checkstyle lo luật cú pháp, không biết kiểu, không chạy code.
- JaCoCo chèn probe vào bytecode, ghi `jacoco.exec`, báo cáo theo lệnh, nhánh, dòng. Dùng branch coverage; dùng ngưỡng để **chống tụt**.
- Coverage 100% vẫn có thể sai: nó đo "đã đi qua", không đo "đã kiểm tra với dữ liệu đủ khó".
- Mutation testing (PIT) tạo bug giả; mutant sống chỉ đích danh hành vi chưa được kiểm tra. Đọc danh sách mutant sống, không chỉ phần trăm.
- Cyclomatic đếm nhánh; cognitive đo độ khó đọc. Quality gate của Sonar áp lên code mới.

### 17.2. Flashcard

| Hỏi | Đáp |
|---|---|
| JaCoCo `report` có làm build đỏ không? | Không; cần goal `check` có ngưỡng |
| Trong phase `verify`, thứ tự goal do đâu quyết định? | Thứ tự khai báo plugin trong `pom.xml` |
| Spotless diff: dòng `-` và `+` là gì? | `-` là file hiện tại, `+` là bản chuẩn |
| Vì sao Checkstyle không bắt `a == b` với hai String? | Nó không biết kiểu của biến |
| Coverage branch của `domain` hiện tại? | 34/36 ≈ 94% |
| Mutant sống trên domain hiện tại? | `Money.isZero` → luôn `true` |
| Killed, survived, no coverage? | Test đỏ; test vẫn xanh; không test nào chạy qua |
| Mutant tương đương là gì? | Mutant không đổi hành vi, không thể bị giết |
| Cyclomatic của constructor `SeatCode`? | 5 |
| 4 điều kiện của "Sonar way"? | Không vấn đề mới; hotspot mới đã xem 100%; coverage mới ≥ 80%; trùng lặp mới ≤ 3% |

### 17.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn: **"Vì sao bộ test chạy qua 100% code mà vẫn để lọt bug, và làm sao biết bộ test của mình có thật sự tốt?"** Nếu bạn kể được ví dụ ghế Z99 và ví dụ "con dao giả ở sân bay", bạn đã nắm bài.

### 17.4. Luyện thêm

- Chạy PIT trên một project nhỏ của riêng bạn, tìm và giết mọi mutant sống không tương đương.
- Đọc danh sách mutator trên [pitest.org](https://pitest.org/quickstart/mutators/) và tự nghĩ một ví dụ TicketHub cho mỗi mutator mặc định.

## Đọc thêm

- Tài liệu PIT: [pitest.org](https://pitest.org/) — các trang "Quickstart" (Maven) và "Mutators".
- Tài liệu JaCoCo: [jacoco.org/jacoco/trunk/doc](https://www.jacoco.org/jacoco/trunk/doc/) — "Coverage Counters", "Maven Plug-in" (goal `check`).
- Tài liệu Checkstyle: [checkstyle.org](https://checkstyle.org/) — tra từng luật theo tên (ví dụ `IllegalCatch`, `CyclomaticComplexity`).
- Tài liệu SonarQube trên docs.sonarsource.com — phần "Quality gates" và "Quality standards and new code".
- G. Ann Campbell, "Cognitive Complexity: A new way of measuring understandability" (white paper của SonarSource).
- *Software Engineering at Google* (Winters, Manshreck, Wright), chương "Static Analysis" và các chương về testing.
- errorprone.info; spotbugs.github.io.
