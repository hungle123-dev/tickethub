# G5.05 — Phân tích tĩnh, coverage, mutation testing

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: đọc lại DOM-03 · Roadmap: GĐ5 "Static analysis (SonarQube), coverage, mutation testing"

## Vì sao cần?

Con người review code thì mệt mỏi, bỏ sót, và mỗi người một tiêu chuẩn. **Công cụ tự động** kiểm tra hàng nghìn quy tắc trong vài giây, lần nào cũng như nhau, để người review tập trung vào logic và thiết kế ([G1.10](../gd1-cong-cu/10-code-review.md)).

## 1. Ba lớp kiểm tra tự động của TicketHub

`./mvnw verify` đang chạy:

| Công cụ | Kiểm tra | Ví dụ bắt được |
|---|---|---|
| **Compiler** `-Xlint:all` + `failOnWarning` | Cảnh báo của trình biên dịch | Kiểu raw, `serialVersionUID` thiếu, cast không kiểm tra |
| **Spotless** (google-java-format) | Định dạng | Thụt lề, khoảng trắng, thứ tự import |
| **Checkstyle** | Quy tắc code và độ phức tạp | Hàm > 40 dòng, > 5 tham số, cyclomatic > 10, `if` lồng > 2, bắt `Exception` chung chung, thiếu ngoặc nhọn |
| **JaCoCo** | Coverage | (chỉ báo cáo, chưa đặt ngưỡng) |

Nguyên tắc: **cảnh báo = lỗi**. Một cảnh báo bị bỏ qua sẽ thành 500 cảnh báo, và không ai còn đọc nữa.

## 2. Phân tích tĩnh (static analysis)

Đọc code **mà không chạy** để tìm lỗi tiềm ẩn.

| Công cụ | Tập trung |
|---|---|
| Checkstyle | Phong cách, độ phức tạp |
| **Error Prone** (Google) | Lỗi phổ biến lúc biên dịch: so sánh `String` bằng `==`, `equals` sai kiểu, bỏ qua giá trị trả về |
| **SpotBugs** | Bug pattern trong bytecode: null dereference, tài nguyên không đóng, đồng bộ hóa sai |
| PMD | Code thừa, quy tắc thiết kế |
| **SonarQube / SonarCloud** | Tổng hợp: bug, lỗ hổng, code smell, trùng lặp, coverage; có **quality gate** |
| NullAway | Kiểm tra null |
| ArchUnit | Quy tắc kiến trúc ([G3.07](../gd3-thiet-ke/07-kien-truc-phan-tang.md)) |
| **SAST** (Semgrep, CodeQL) | Lỗ hổng bảo mật ([G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)) |

**Quality gate**: điều kiện bắt buộc để PR được merge, ví dụ "code **mới** không có bug nghiêm trọng, coverage code mới ≥ 80%, trùng lặp < 3%". Áp lên **code mới** để không bị chặn bởi nợ cũ.

## 3. Coverage: đo được gì, không đo được gì

**Coverage** = phần code được test **chạy qua**.

| Loại | Đo |
|---|---|
| Line coverage | % dòng được chạy |
| **Branch coverage** | % nhánh `if`/`switch` được đi qua (cả đúng lẫn sai) |

Xem báo cáo: `target/site/jacoco/index.html` (dòng xanh: đã chạy; đỏ: chưa; vàng: chỉ đi một nhánh).

⚠️ **Coverage cao ≠ test tốt.**
```java
@Test
void holdRuns() {
  seat.hold();      // chạy qua 100% method hold()... nhưng không assert gì cả!
}
```
Coverage cho biết **code nào chưa được test** (rất hữu ích), nhưng **không** cho biết test có kiểm tra đúng không.

Thực tế:
- Coverage **thấp** là tín hiệu đáng lo.
- Coverage cao là **điều kiện cần**, không phải điều kiện đủ.
- Đặt mục tiêu theo vùng: domain ~90%+, code "keo dán" thấp hơn cũng được. Đừng viết test vô nghĩa chỉ để đẩy con số.

Thêm ngưỡng tối thiểu trong JaCoCo (goal `check`) để coverage không âm thầm giảm.

## 4. Mutation testing: kiểm tra chính bộ test

Câu hỏi: "Nếu code có bug, test có phát hiện không?"

**Mutation testing** cố ý **tạo bug nhỏ** (mutant) rồi chạy test:

| Mutant | Ví dụ |
|---|---|
| Đổi điều kiện | `status != AVAILABLE` → `status == AVAILABLE` |
| Đổi biên | `number > 99` → `number >= 99` |
| Xóa lời gọi | bỏ dòng `status = HELD;` |
| Đổi giá trị trả về | `return true` → `return false` |

- Test **đỏ** → mutant bị **giết** ✅ (test tốt).
- Test vẫn **xanh** → mutant **sống sót** ❌ → có hành vi mà không test nào kiểm tra.

**Mutation score** = % mutant bị giết. Đây là thước đo **chất lượng test** đáng tin hơn coverage.

Công cụ Java: **PIT (pitest)**:
```bash
./mvnw org.pitest:pitest-maven:mutationCoverage
```
Chậm (chạy test nhiều lần) → chạy cho package `domain` hoặc chạy hằng đêm, không chạy mỗi lần commit.

Ví dụ: `SeatCodeTest` có test cho số 99 (hợp lệ) và 100 (không hợp lệ) → mutant `> 99` → `>= 99` bị giết. Thiếu test biên → mutant sống.

## 5. Chỉ số chất lượng khác

| Chỉ số | Ý nghĩa |
|---|---|
| Cyclomatic complexity | Số đường đi độc lập; cao → khó test, khó hiểu |
| Cognitive complexity (Sonar) | Độ khó **đọc hiểu** (lồng nhau bị phạt nặng hơn) |
| Trùng lặp | % code copy-paste |
| Coupling | Số phụ thuộc vào/ra của module |

Dùng chúng như **tín hiệu** để chỉ ra chỗ cần xem, không phải mục tiêu tự thân (định luật Goodhart: khi một thước đo trở thành mục tiêu, nó không còn là thước đo tốt).

## Trong TicketHub

- Đã có: compiler nghiêm, Spotless, Checkstyle, JaCoCo (báo cáo) trong `verify` và CI.
- Nên thêm (một story nhỏ, gợi ý cho Sprint 3–4): ngưỡng JaCoCo cho `domain`, PIT cho `domain` chạy trong CI hằng đêm, Error Prone.
- M7: CodeQL/Semgrep cho bảo mật; SonarCloud (miễn phí cho repo công khai) để có dashboard và quality gate.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Tắt quy tắc khi bị báo lỗi | Sửa code; chỉ tắt có lý do, ghi chú cục bộ |
| Test không có assert để tăng coverage | Mutation testing sẽ lộ ra |
| Ép 100% coverage mọi nơi | Mục tiêu theo vùng |
| Bật công cụ mới trên code cũ → 2.000 lỗi → bỏ cuộc | Quality gate chỉ cho code mới; sửa dần |

## Tóm tắt

- Tự động hóa kiểm tra: compiler, format, lint, phân tích tĩnh, bảo mật; cảnh báo = lỗi.
- Coverage cho biết code **chưa** được test; không chứng minh test tốt.
- Mutation testing đo chất lượng test bằng cách tạo bug giả.
- Chỉ số là tín hiệu, không phải mục tiêu.

## Bài tập

1. Chạy `./mvnw verify`, mở báo cáo JaCoCo. Tìm một nhánh vàng (chỉ đi một chiều) và viết test phủ nốt.
2. Cho `if (number < 1 || number > MAX_NUMBER)`. Liệt kê 3 mutant và test nào giết được từng mutant.
3. Thêm PIT vào `pom.xml` (profile riêng), chạy cho `io.tickethub.domain.*`. Mutation score là bao nhiêu? Mutant nào sống?

<details>
<summary>Xem đáp án</summary>

1. Tùy thời điểm. Nếu domain đã phủ hết, hãy thử với `TicketHubApp`.
2. (a) `number < 1` → `number <= 1`: test `parse("A1")` hợp lệ giết. (b) `number > 99` → `number >= 99`: test `"A99"` hợp lệ giết. (c) `||` → `&&`: test `"A0"` hoặc `"A100"` không hợp lệ giết.
3. ```xml
   <profile>
     <id>mutation</id>
     <build><plugins><plugin>
       <groupId>org.pitest</groupId>
       <artifactId>pitest-maven</artifactId>
       <version><!-- ghim bản mới nhất --></version>
       <dependencies><dependency>
         <groupId>org.pitest</groupId><artifactId>pitest-junit5-plugin</artifactId>
         <version><!-- ghim --></version>
       </dependency></dependencies>
       <configuration><targetClasses><param>io.tickethub.domain.*</param></targetClasses></configuration>
     </plugin></plugins></build>
   </profile>
   ```
   Chạy `./mvnw -Pmutation test org.pitest:pitest-maven:mutationCoverage`; báo cáo nằm ở `target/pit-reports/`.

</details>

## Đọc thêm

- pitest.org; jacoco.org
- errorprone.info; spotbugs.github.io
- *Software Engineering at Google*, chương 20 (Static Analysis)
