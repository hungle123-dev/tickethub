# G1.10 — Code review

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–1,5 giờ |
| **Cần biết trước** | [G1.01 Git cơ bản](01-git-co-ban.md) (branch, diff) · [G1.08 Clean code](08-clean-code.md) · [G5.01 Unit test](../gd5-kiem-thu/01-unit-test.md) · [Bài 0.1](../00-bat-dau/01-buc-tranh-tong.md), mục 4 (hành trình một thay đổi) |
| **Dùng cho** | **PR đầu tiên tự làm** (DOM-05) và mọi PR sau đó · checklist trong PR template (INF-05) |
| **Roadmap** | GĐ1 — Code review: checklist review, cách góp ý và nhận góp ý |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** code review dùng để làm gì, không dùng để làm gì, và vì sao CI xanh chưa đủ.
2. **Chuẩn bị** một PR dễ review: nhỏ, một mục đích, mô tả theo PR template của TicketHub, đã tự review bằng `git diff main...HEAD`.
3. **Review** một diff theo thứ tự ưu tiên *đúng → thiết kế → test → an toàn → dễ đọc*, và **tìm ra** lỗi thật mà test không bắt được.
4. **Viết** comment review có nhãn mức độ, nêu vấn đề, lý do, đề xuất; **phân loại** được comment tốt và comment tệ.
5. **Nhận** review: trả lời từng comment, phản biện bằng dữ liệu, tách việc ngoài phạm vi thành issue mới.
6. **Dùng** các công cụ Git và GitHub cho review: diff ba chấm, suggestion, Request changes, resolve conversation.

## Bản đồ bài học

```
 1. CI xanh mà vẫn sai ──► 2. Review để làm gì ──► 3. Bên trong: diff của một PR
                                                          │
 6. Comment tốt, comment tệ ◄── 5. Vai người review ◄── 4. Vai người viết
       │
       ▼
 7. Review mẫu: một PR SEAT-01 có lỗi ──► 8. Nhận review ──► 9. Review khi làm một mình
                                                                   │
        13. Ôn tập ◄── 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Luyện tập
```

---

## 1. Bài toán: CI xanh mà vẫn sai

### 1.1. Tình huống

Một giờ sáng, bạn xong SEAT-01: `SeatMap` lưu ghế trong mảng 2 chiều, `Event` tạo sơ đồ ghế. Có test, `./mvnw verify` xanh, CI xanh. Ruleset của TicketHub không yêu cầu ai duyệt (0 approval), nên bạn bấm squash merge rồi đi ngủ.

Hôm sau làm SEAT-02 (in sơ đồ ghế), bạn giữ ghế `A1` rồi in sơ đồ. Chữ `H` lại hiện ở vị trí `A2`. Giữ ghế `J20` thì chương trình văng `NullPointerException` ở tận tầng CLI.

Test của SEAT-01 vẫn xanh. Chúng chỉ kiểm tra `map.seat(A1)` **khác null**, không kiểm tra nó **là ghế A1**. Bạn sẽ thấy chính xác lỗi này ở mục 7.

### 1.2. Ba cách "ngây thơ"

**Cách A: CI xanh là đủ, không cần review.** CI chỉ kiểm tra những gì test kiểm tra. Test yếu thì CI xanh vô nghĩa. CI cũng không biết code có đúng **yêu cầu** không, có đặt đúng **tầng** không, có dễ đọc không.

**Cách B: review lướt rồi viết "LGTM".** (*Looks Good To Me*, "trông ổn đấy".) Đây là review hình thức, gọi là *rubber stamp* (đóng dấu cho có). PR càng lớn thì càng dễ bị đóng dấu: không ai đủ sức đọc kỹ 2.000 dòng.

**Cách C: soi từng dấu cách, từng tên biến.** Review dài, nhiều comment, nhưng toàn chuyện vặt. Lỗi thật chìm giữa 30 comment về format. Người viết mệt và bắt đầu sửa máy móc mà không đọc.

### 1.3. Giải pháp và cái giá

Code review là việc **một người khác (hoặc chính bạn ở một thời điểm khác) đọc thay đổi trước khi nó vào `main`**, theo một thứ tự ưu tiên rõ ràng, và để máy lo những gì máy làm được.

Cái giá có thật: thời gian của người review, và thời gian chờ của người viết. Một PR chờ review ba ngày làm nhánh lệch xa `main`, dễ xung đột. Vì vậy các team làm review tốt luôn đi kèm hai quy ước: **PR nhỏ** và **review nhanh**. Hướng dẫn review của Google (Google Engineering Practices) đặt mức tối đa là **một ngày làm việc** để phản hồi một yêu cầu review.

> 💬 **Nói thật:** TicketHub do một người làm, nên "người khác" chính là bạn của 15 phút sau, hoặc của sáng hôm sau. Nghe có vẻ hình thức, nhưng mục 9 sẽ cho thấy tự review có quy trình bắt được rất nhiều lỗi. Và kỹ năng review là thứ nhà tuyển dụng hỏi ngay từ vòng đầu.

---

## 2. Review để làm gì, và không để làm gì

### 2.1. Ba mục tiêu

Ví dụ đời thường: một bài báo trước khi in phải qua **biên tập viên**. Biên tập viên không viết lại bài. Họ hỏi: thông tin có đúng không? Bài có trả lời đúng câu hỏi tòa soạn đặt ra không? Người đọc bình thường có hiểu không? Lỗi chính tả thì đã có phần mềm kiểm tra.

Code review cũng vậy, với ba mục tiêu:

1. **Bắt lỗi và rủi ro sớm.** Sửa một lỗi khi nó còn nằm trong PR rẻ hơn nhiều so với khi nó đã lên `main`, đã có code khác dựa vào, hoặc đã tới tay người dùng.
2. **Giữ codebase nhất quán, dễ bảo trì.** Cùng một loại lỗi thì cùng một kiểu exception, cùng một khái niệm thì cùng một tên (theo `glossary.md`).
3. **Chia sẻ kiến thức.** Sau mỗi review, ít nhất hai người hiểu phần code đó. Người review học được cách làm mới; người viết học được điều mình chưa biết.

### 2.2. Review không phải là...

- **Không phải tìm người có lỗi.** Comment nói về **code**, không nói về **người**.
- **Không phải chỗ thiết kế lại từ đầu.** Nếu hướng tiếp cận sai hoàn toàn, lẽ ra phải phát hiện trước khi code (trao đổi trên issue, hoặc viết ADR). Review mà đòi đập đi làm lại là dấu hiệu quy trình hỏng ở bước trước.
- **Không thay thế test và công cụ tự động.** Format, import thừa, tên biến sai quy ước, bắt `Exception` chung chung: **để máy lo**.

TicketHub đã giao cho máy những gì? Đọc `pom.xml` và [`config/checkstyle/checkstyle.xml`](../../../config/checkstyle/checkstyle.xml):

| Máy kiểm tra | Công cụ | Ví dụ lỗi bị chặn |
|---|---|---|
| Format | Spotless + google-java-format | Thụt lề sai, dòng quá dài |
| Biên dịch, cảnh báo | `javac -Xlint:all`, `failOnWarning` | Ép kiểu thừa, generic thô |
| Đặt tên, import | Checkstyle (`MethodName`, `UnusedImports`...) | Method tên `Hold()`, import không dùng |
| Lỗi dễ mắc | Checkstyle (`IllegalCatch`, `EmptyCatchBlock`, `EqualsHashCode`...) | `catch (Exception e)`, khối `catch` rỗng |
| Kích thước | Checkstyle (`MethodLength` 40, `CyclomaticComplexity` 10, `NestedIfDepth` 2) | Method 80 dòng, `if` lồng 3 tầng |
| Hành vi | JUnit + AssertJ | Những gì test kiểm tra, **và chỉ những gì đó** |

Ví dụ: nếu bạn viết `catch (Exception e)`, Checkstyle chặn ngay với thông báo `Catching 'Exception' is not allowed. [IllegalCatch]`. Người review không cần nhắc chuyện này. Nhưng nếu bạn viết `catch (ArrayIndexOutOfBoundsException e) { return null; }`, máy không chặn, và đó là việc của người review (mục 7).

> ✅ **Tự kiểm tra 2:** Với mỗi vấn đề sau, ai nên phát hiện: máy hay người? (a) Method `holdSeats` dài 55 dòng. (b) `confirm` dùng `now > expiresAt` còn `expireHolds` dùng `now >= expiresAt`. (c) Tên biến `tmp2`. (d) Một use case ở tầng `application` gọi thẳng `seat.hold()`, bỏ qua `Event`.
> <details><summary>Đáp án</summary>(a) Máy: Checkstyle <code>MethodLength</code> tối đa 40. (b) Người: hai định nghĩa "hết hạn" lệch nhau ở biên là lỗi logic, máy không biết ý định của bạn. (c) Người: Checkstyle <code>LocalVariableName</code> chỉ kiểm tra dạng camelCase, <code>tmp2</code> hợp lệ về cú pháp nhưng vô nghĩa. (d) Người: vi phạm quyết định "Event là aggregate root" trong class diagram (mục 3.2); không công cụ nào trong repo kiểm tra điều này.</details>

---

## 3. Bên trong: GitHub tính diff của một PR thế nào

Trước khi review, phải hiểu mình đang nhìn cái gì. Tab **Files changed** của một PR không phải là "khác nhau giữa nhánh của bạn và `main` hiện tại".

### 3.1. Tình huống

Bạn tạo nhánh `feat/SEAT-01-seat-map` từ `main`, thêm `SeatMap.java`. Trong lúc đó, một PR khác được merge vào `main`, thêm `Money.java`.

```
          (feat/SEAT-01-seat-map)
                12c3102  feat(event): add seat map
               /
    cb821ba ──┤
  feat: seat   \
                d9843bc  feat: money
                (main)
```

### 3.2. Hai chấm và ba chấm

Chạy thử trên một repo nháp với đúng lịch sử như trên:

```
$ git diff --stat main..feat/SEAT-01-seat-map
 Money.java   | 1 -
 SeatMap.java | 1 +

$ git diff --stat main...feat/SEAT-01-seat-map
 SeatMap.java | 1 +

$ git merge-base main feat/SEAT-01-seat-map
cb821ba
```

- **Hai chấm** `A..B` so **đầu mút** của hai nhánh. Vì nhánh của bạn chưa có `Money.java`, diff báo như thể bạn **xóa** `Money.java`. Sai hoàn toàn về ý nghĩa.
- **Ba chấm** `A...B` tìm **merge base** (commit chung gần nhất, ở đây là `cb821ba`), rồi so merge base với `B`. Kết quả là **đúng những gì nhánh của bạn thêm vào**. GitHub dùng cách này cho tab Files changed.

Hệ quả thực tế:

- Tự review trước khi mở PR thì dùng `git diff main...HEAD` (ba chấm), để thấy đúng những gì người review sẽ thấy.
- Ruleset của TicketHub bật `strict` cho status check: nhánh phải **cập nhật với `main` mới nhất** trước khi merge. ADR-0001 quy định cập nhật bằng `git rebase main`. Sau khi rebase, merge base đổi, nên diff của PR có thể thay đổi; hãy xem lại.

### 3.3. Vài lựa chọn hữu ích của `git diff` khi review

| Lệnh | Dùng khi |
|---|---|
| `git diff --stat main...HEAD` | Xem tổng quan: file nào đổi, bao nhiêu dòng. Luôn chạy đầu tiên |
| `git diff -w main...HEAD` | Bỏ qua thay đổi khoảng trắng, khi diff bị nhiễu vì thụt lề |
| `git diff --color-moved main...HEAD` | Tô màu riêng những đoạn code chỉ **di chuyển** chỗ, không đổi nội dung. Rất có ích với PR refactor |
| `git log --oneline main..HEAD` | Liệt kê các commit trên nhánh (ở đây hai chấm là đúng: commit có trong `HEAD` mà không có trong `main`) |

> ✅ **Tự kiểm tra 3:** Nhánh của bạn tạo từ `main` lúc `main` có 7 commit. Sau đó `main` thêm 2 commit sửa `README.md`. Bạn chưa rebase. `git diff main..HEAD` sẽ hiển thị gì về `README.md`? `git diff main...HEAD` thì sao?
> <details><summary>Đáp án</summary>Hai chấm: hiển thị như thể nhánh của bạn <b>hoàn tác</b> hai thay đổi trên <code>README.md</code> (vì đầu nhánh của bạn còn bản cũ). Ba chấm: không hiển thị gì về <code>README.md</code>, vì từ merge base tới <code>HEAD</code> bạn không đụng vào file đó.</details>

---

## 4. Vai người viết: chuẩn bị một PR dễ review

### 4.1. Nhỏ và một mục đích

Hướng dẫn của Google về kích thước thay đổi viết: khoảng 100 dòng thường là hợp lý, 1.000 dòng thường là quá lớn. Có một lý do định lượng: một nghiên cứu nổi tiếng về review tại Cisco (công bố trong cuốn *Best Kept Secrets of Peer Code Review* của SmartBear) thấy người review phát hiện lỗi hiệu quả nhất khi mỗi lần đọc không quá vài trăm dòng; vượt quá đó, khả năng phát hiện lỗi giảm rõ.

Ở TicketHub, ADR-0001 đã ép sẵn điều này: **một nhánh, một story, sống tối đa 3 ngày**. Vài quy tắc thêm:

- **Refactor tách PR riêng** (`refactor:`). Diff refactor lẫn với tính năng thì người review không biết dòng nào đổi hành vi, dòng nào chỉ dời chỗ.
- **Nâng thư viện tách PR riêng** (`build(deps):`).
- Story lớn (5–8 SP) có thể chia nhiều PR liên tiếp, mỗi PR vẫn xanh và có giá trị riêng. Ví dụ SEAT-03: PR 1 thêm `Hold` và `isExpired`; PR 2 thêm heap và `expireHolds`; PR 3 nối vào CLI.

### 4.2. Mô tả theo PR template

[PR template](../../../.github/pull_request_template.md) của TicketHub có năm phần: **Story**, **Thay đổi gì và vì sao**, **Cách kiểm tra**, **Thuật toán & độ phức tạp** (bắt buộc với story SEAT), **Checklist tự review**. Mô tả tốt trả lời trước những câu người review sẽ hỏi.

Ví dụ thật: mô tả của PR #34 (DOM-03) trên GitHub, rút gọn:

```markdown
## Story
Story: DOM-03 — Máy trạng thái của ghế
Closes #12

## Thay đổi gì và vì sao
Thêm `SeatTransitionTest`: kiểm tra mọi tổ hợp trạng thái × hành động của `Seat`.
- Bảng `MATRIX` có 12 ô (3 trạng thái × 4 hành động) ... 4 ô thành công,
  2 ô `SeatNotAvailableException`, 6 ô `InvalidSeatTransitionException`.
- `matrixCoversEveryStatusAndAction`: nếu sau này thêm trạng thái hoặc hành động
  mà quên khai báo kết quả, test fail.

**Quyết định:** không đưa bảng chuyển trạng thái vào `SeatStatus`. ... tách thêm một
bảng sẽ có hai nơi phải giữ đồng bộ mà không lợi gì. Sẽ xem lại nếu số trạng thái tăng.

## Cách kiểm tra
./mvnw verify
75 test pass (14 test mới), 0 vi phạm Checkstyle.
Đã thử phá `Seat.cancel()` (cho hủy từ mọi trạng thái): test bắt được 2 ô
`AVAILABLE + CANCEL` và `HELD + CANCEL`, rồi khôi phục code.
```

Vì sao đây là mô tả tốt:

- Có **vì sao**, không chỉ có **cái gì**. Câu "Quyết định: không đưa bảng vào `SeatStatus`" trả lời trước câu hỏi mà người review chắc chắn sẽ hỏi.
- Có **con số kiểm chứng được** (75 test, 14 test mới).
- Có bằng chứng **test bắt được lỗi thật**: tác giả cố tình làm hỏng `cancel()` và thấy test đỏ. Đây là một dạng *mutation testing* làm bằng tay ([G5.05](../gd5-kiem-thu/05-chat-luong-code.md)). Một test chưa từng đỏ thì chưa chắc đã kiểm tra được gì.

### 4.3. Tự review trước khi nhờ người khác

Quy trình 5 bước, làm trước khi bấm "Create pull request":

```bash
git fetch origin
git diff --stat origin/main...HEAD      # 1. Phạm vi: có file nào lạ không?
git diff origin/main...HEAD             # 2. Đọc từng dòng như người lạ
./mvnw verify                           # 3. Xanh trên máy
```

4. Đi qua **Checklist tự review** trong template, tick **thật**, không tick cho đủ.
5. Mở PR, rồi đọc lại diff **trên giao diện GitHub**. Thay đổi môi trường đọc (từ IDE sang trình duyệt) giúp bạn thấy những thứ đã quen mắt đến mức không còn thấy.

Ở bước 1, những thứ hay lọt vào mà không ai muốn: file cấu hình IDE, file nháp, `System.out.println` để debug, code bị comment lại.

---

## 5. Vai người review: đọc theo thứ tự nào

### 5.1. Thứ tự ưu tiên

| Ưu tiên | Câu hỏi | Ví dụ ở TicketHub |
|---|---|---|
| 1. **Đúng** | Có làm đúng acceptance criteria không? Trường hợp biên: rỗng, null, trùng, giá trị lớn nhất, đúng thời điểm hết hạn? | SEAT-03: "giữ nhiều ghế là all-or-nothing" có test chưa? |
| 2. **Thiết kế** | Đặt đúng tầng không? Đúng aggregate không? Có cách đơn giản hơn? | `domain` không import `cli`; không gọi `seat.hold()` từ ngoài `Event` |
| 3. **Test** | Test có kiểm tra điều đáng kiểm tra, hay chỉ chạy qua cho có coverage? Test có đỏ khi code sai không? | `isNotNull()` so với `isEqualTo(expected)` |
| 4. **An toàn** | Race condition? Dữ liệu từ người dùng được kiểm tra chưa? Có lộ bí mật? Có phụ thuộc giờ hệ thống? | `Instant.now()` trong domain; hai thread cùng giữ A1 (CONC) |
| 5. **Dễ đọc** | Tên có đúng thuật ngữ trong glossary? Hàm làm một việc? Comment giải thích *vì sao*? | `reserve()` thay vì `hold()` |
| 6. Phong cách | Format, thứ tự import | **Để máy lo** |

Thứ tự này quan trọng vì thời gian và sự chú ý có hạn. Một comment về tên biến trong một method sai logic là lãng phí: method đó đằng nào cũng phải viết lại.

### 5.2. Quy trình 6 bước

1. **Đọc story và acceptance criteria** trên issue, rồi đọc mô tả PR. Bạn cần biết code *phải* làm gì trước khi xem nó *đang* làm gì.
2. **Xem tổng quan** (`--stat` hoặc danh sách file trên GitHub). Thay đổi có khớp phạm vi story không? Có file lạ không?
3. **Đọc test trước code.** Test cho biết tác giả nghĩ code phải làm gì. Đối chiếu với acceptance criteria: tiêu chí nào chưa có test?
4. **Đọc code từ trong ra ngoài:** `domain` → `application` → `cli`. Tầng trong chứa luật; tầng ngoài chỉ nối dây.
5. **Chạy thử khi nghi ngờ.** Checkout nhánh, chạy `./mvnw verify`, viết thêm một test thăm dò, hoặc cố tình làm hỏng một dòng xem test có đỏ không. Một lần chạy thay cho mười câu "mình nghĩ là...".
6. **Kết luận** bằng một trong ba trạng thái review của GitHub, kèm một comment tổng kết:

| Trạng thái | Khi nào |
|---|---|
| **Approve** | Thay đổi làm codebase tốt hơn, dù chưa hoàn hảo. Các góp ý còn lại là tùy chọn |
| **Comment** | Có câu hỏi cần trả lời trước khi bạn kết luận |
| **Request changes** | Có ít nhất một vấn đề phải sửa trước khi merge |

Tiêu chuẩn mà hướng dẫn của Google đặt ra: **duyệt khi thay đổi chắc chắn làm sức khỏe tổng thể của code tốt lên, kể cả khi nó chưa hoàn hảo.** Không có code hoàn hảo; đòi hoàn hảo chỉ làm PR chờ mãi.

> ✅ **Tự kiểm tra 5:** Vì sao nên đọc test trước code?
> <details><summary>Đáp án</summary>Vì test là bản mô tả hành vi mà tác giả <b>tin là đúng</b>. Đọc test trước, bạn so được hai thứ độc lập: acceptance criteria (yêu cầu) và test (cách tác giả hiểu yêu cầu). Chỗ lệch giữa hai thứ đó là nơi lỗi hay nằm. Nếu đọc code trước, đầu bạn bị "mồi" bởi cách tác giả nghĩ, và dễ bỏ qua đúng những trường hợp tác giả cũng bỏ qua.</details>

---

## 6. Viết comment review: tốt và tệ

### 6.1. Cấu trúc một comment tốt

Một comment tốt có bốn phần, có thể rất ngắn:

```
<nhãn> (<mức độ>): <vấn đề cụ thể, chỉ vào dòng nào>
<vì sao nó là vấn đề: hậu quả, ví dụ, hoặc tài liệu dẫn chứng>
<đề xuất, hoặc câu hỏi mở>
```

Nhãn lấy theo quy ước **Conventional Comments** (conventionalcomments.org), dễ đọc lướt:

| Nhãn | Nghĩa |
|---|---|
| `praise:` | Khen một điểm cụ thể |
| `issue:` | Một vấn đề cần xử lý |
| `suggestion:` | Đề xuất cải thiện |
| `question:` | Hỏi vì chưa hiểu, chưa chắc |
| `nitpick:` | Chuyện vặt, tùy người viết |
| `thought:` | Ý tưởng, không đòi hỏi gì |

Thêm **mức độ** trong ngoặc: `(blocking)` phải sửa trước khi merge, `(non-blocking)` không chặn merge. Ví dụ: `issue (blocking):`, `suggestion (non-blocking):`.

### 6.2. Năm cặp comment: chấm điểm

Tất cả dựa trên lỗi thật sẽ gặp ở mục 7.

**Cặp 1: chỉ ra lỗi logic**

| | Comment | Đánh giá |
|---|---|---|
| ❌ | "Sai rồi." | Không nói sai ở đâu, vì sao. Người viết phải đoán |
| ⚠️ | "Index sai." | Đúng vấn đề nhưng không có bằng chứng; người viết có thể cãi "mình chạy thử rồi mà" |
| ✅ | "issue (blocking): `seat()` dòng 19 dùng `code.number()` làm chỉ số, nhưng số ghế bắt đầu từ 1 còn chỉ số mảng bắt đầu từ 0. Mình thử: `map.seat(A1)` trả về ghế `A2`, còn `map.seat(J20)` trả về `null`. Test hiện tại không bắt được vì chỉ kiểm tra `isNotNull()` (xem comment ở `SeatMapTest`)." | Chỉ đúng dòng, giải thích cơ chế, có bằng chứng chạy được |

**Cặp 2: góp ý thiết kế**

| | Comment | Đánh giá |
|---|---|---|
| ❌ | "Sao không làm theo class diagram?" | Nghe như buộc tội; không nói lệch chỗ nào |
| ✅ | "issue (blocking): `LocalDate.now()` ở dòng 15 làm `Event` phụ thuộc giờ hệ thống. Class diagram mục 3.4 quyết định domain nhận `now` từ ngoài. Hệ quả cụ thể: `test3` dùng ngày 01/03/2027 sẽ tự đỏ từ ngày 02/03/2027 mà không ai sửa gì. Đề xuất: constructor nhận thêm `Instant now`, tầng application lấy từ `Clock`." | Dẫn quyết định đã có, chỉ ra hậu quả cụ thể và đề xuất |

**Cặp 3: hiệu năng**

| | Comment | Đánh giá |
|---|---|---|
| ❌ | "Đoạn này chậm, sửa đi." | Ra lệnh, không có số liệu |
| ✅ | "suggestion (non-blocking): `findAvailable` gọi `seats.contains` trong vòng lặp nên là O(n²). Với 200 ghế ở M0 thì không đáng kể; với sân 50.000 ghế ở M8 thì có thể tới cỡ 2,5 tỷ phép so sánh (50.000²). Dùng `HashSet` sẽ còn O(n). Không gấp, có thể để story sau." | Có Big-O, có ngữ cảnh quy mô, nói rõ không chặn |

**Cặp 4: chưa hiểu ý tác giả**

| | Comment | Đánh giá |
|---|---|---|
| ❌ | "Chỗ này vô lý." | Có thể chính người review chưa hiểu |
| ✅ | "question: vì sao `id` là `String` mà không phải `EventId` như class diagram mục 3.5? Có lý do gì để tạm dùng `String` không, hay mình bỏ sót?" | Hỏi thật, chừa chỗ cho việc tác giả có lý do |

**Cặp 5: chuyện vặt**

| | Comment | Đánh giá |
|---|---|---|
| ❌ | "Tên biến tệ quá." | Nói về chất lượng chung chung, giọng chê |
| ✅ | "nitpick (non-blocking): `arr` → `grid` hoặc `seats` sẽ nói rõ hơn đây là lưới ghế. Tùy bạn." | Nhỏ, cụ thể, có đề xuất, rõ là tùy chọn |

### 6.3. Vài nguyên tắc nữa

- **Nói về code, không nói về người.** "Hàm này trả `null`..." thay vì "Bạn lại trả `null`...".
- **Khen cụ thể.** "Ma trận `MATRIX` đọc được như một bảng đặc tả 👍" có giá trị hơn "Code đẹp". Khen cụ thể cũng là cách chỉ ra điều nên được giữ lại.
- **Đề xuất code bằng suggestion.** Trên GitHub, trong ô comment, bọc đoạn code đề xuất bằng khối ` ```suggestion `. Người viết bấm **Commit suggestion** là áp dụng ngay, không phải gõ lại.
- **Gom comment thành một lượt review.** Bấm **Start a review** thay vì **Add single comment**. GitHub gửi tất cả trong một thông báo, kèm trạng thái kết luận.

---

## 7. Review mẫu: một PR SEAT-01 có lỗi

> ⚠️ PR dưới đây là **giả định**, được viết có chủ ý với nhiều lỗi để luyện review. **Không phải lời giải SEAT-01** và đừng chép nó. Mọi kết quả chạy trong mục này (CI xanh, test thăm dò đỏ) đã được kiểm tra thật trên một bản sao của repo.

### 7.1. PR

**Tiêu đề:** `feat(event): create event with seat map`

**Mô tả:**

```markdown
## Story
Story: SEAT-01

## Thay đổi gì và vì sao
Thêm SeatMap và Event.

## Cách kiểm tra
./mvnw verify

## Thuật toán & độ phức tạp
| Thao tác | CTDL / thuật toán | Thời gian | Bộ nhớ |
|---|---|---|---|
|  |  | O( ) | O( ) |
```

**CI:** ✅ Build & verify (JDK 25): 78 test pass, 0 vi phạm Checkstyle. ✅ PR title.

**Files changed:** 3 file, khoảng 100 dòng thêm.

```diff
+++ b/src/main/java/io/tickethub/domain/SeatMap.java
@@ -0,0 +1,40 @@
+package io.tickethub.domain;
+
+/** Sơ đồ ghế của một sự kiện. */
+public final class SeatMap {
+
+  private Seat[][] arr;
+
+  public SeatMap(int rows, int cols) {
+    arr = new Seat[rows][cols];
+    for (int r = 0; r < rows; r++) {
+      for (int c = 0; c < cols; c++) {
+        arr[r][c] = new Seat(new SeatCode((char) ('A' + r), c + 1));
+      }
+    }
+  }
+
+  public Seat seat(SeatCode code) {
+    try {
+      return arr[code.row() - 'A'][code.number()];
+    } catch (ArrayIndexOutOfBoundsException e) {
+      return null;
+    }
+  }
+
+  public Seat[][] getSeats() {
+    return arr;
+  }
+
+  public int availableCount() {
+    int count = 0;
+    for (Seat[] row : arr) {
+      for (Seat s : row) {
+        if (s.status() == SeatStatus.AVAILABLE) {
+          count++;
+        }
+      }
+    }
+    return count;
+  }
+}
```

```diff
+++ b/src/main/java/io/tickethub/domain/Event.java
@@ -0,0 +1,31 @@
+package io.tickethub.domain;
+
+import java.time.LocalDate;
+import java.util.UUID;
+
+/** Một sự kiện. */
+public final class Event {
+
+  private final String id;
+  private final String name;
+  private final LocalDate date;
+  private final SeatMap seatMap;
+
+  public Event(String name, LocalDate date, int rows, int cols) {
+    if (date.isBefore(LocalDate.now())) {
+      throw new IllegalArgumentException("date must not be in the past");
+    }
+    this.id = UUID.randomUUID().toString();
+    this.name = name;
+    this.date = date;
+    this.seatMap = new SeatMap(rows, cols);
+  }
+
+  public String id() {
+    return id;
+  }
+
+  public SeatMap seatMap() {
+    return seatMap;
+  }
+}
```

```diff
+++ b/src/test/java/io/tickethub/domain/SeatMapTest.java
@@ -0,0 +1,31 @@
+package io.tickethub.domain;
+
+import static org.assertj.core.api.Assertions.assertThat;
+import static org.assertj.core.api.Assertions.assertThatThrownBy;
+
+import java.time.LocalDate;
+import org.junit.jupiter.api.Test;
+
+class SeatMapTest {
+
+  @Test
+  void test1() {
+    SeatMap map = new SeatMap(10, 20);
+
+    assertThat(map.seat(SeatCode.parse("A1"))).isNotNull();
+    assertThat(map.availableCount()).isEqualTo(200);
+  }
+
+  @Test
+  void test2() {
+    assertThatThrownBy(() -> new Event("Rock Night", LocalDate.of(2020, 1, 1), 10, 20))
+        .isInstanceOf(IllegalArgumentException.class);
+  }
+
+  @Test
+  void test3() {
+    Event event = new Event("Rock Night", LocalDate.of(2027, 3, 1), 10, 20);
+
+    assertThat(event.seatMap().availableCount()).isEqualTo(200);
+  }
+}
```

Trước khi đọc tiếp, **hãy tự review PR này** trong 20 phút. Viết ra mọi vấn đề bạn thấy, gắn nhãn và mức độ. Rồi so với mục 7.2.

### 7.2. Đi qua 6 bước

**Bước 1: story và mô tả.** Acceptance criteria của [SEAT-01](../../TicketHub-M0-Backlog.md): sơ đồ ghế lưu bằng **mảng 2 chiều**, tra ghế theo mã trong **O(1)**; danh sách sự kiện trong **hash map** `eventId → Event`; validate **ngày trong tương lai, số hàng/cột trong giới hạn**.

Đã thấy ba điều từ mô tả: không có `Closes #15` (issue sẽ không tự đóng); mục Big-O trống dù template ghi "bắt buộc với story thuộc epic SEAT"; và PR không nhắc gì tới hash map sự kiện. Có thể tác giả định làm ở PR sau, nhưng mô tả phải nói rõ.

**Bước 2: tổng quan.** 3 file, đều trong `domain`, khoảng 100 dòng. Kích thước tốt, phạm vi khớp một phần story.

**Bước 3: đọc test trước.** So test với acceptance criteria:

| Tiêu chí | Có test? |
|---|---|
| Tra ghế theo mã trả về **đúng** ghế | Không. `test1` chỉ kiểm tra khác `null` |
| Tra mã ngoài sơ đồ | Không |
| Ngày ở quá khứ bị từ chối | Có (`test2`) |
| Ngày trong tương lai được chấp nhận | Có (`test3`), nhưng phụ thuộc ngày chạy test |
| Số hàng/cột ngoài giới hạn | Không |

Ghi chú để comment sau: assertion yếu, tên test `test1`, `test2`, `test3` không nói gì về hành vi.

**Bước 4: đọc code.** Đọc `SeatMap.seat` với một ví dụ cụ thể trong đầu: `A1` có `row() = 'A'`, `number() = 1`. Chỉ số hàng là `'A' - 'A' = 0`, đúng. Chỉ số cột là `1`, nhưng ghế số 1 nằm ở `arr[0][0]` (vòng lặp tạo ghế dùng `c + 1`). Vậy `seat(A1)` trả về `arr[0][1]`, tức ghế `A2`. Còn `J20` cho chỉ số cột 20 với mảng 20 cột (chỉ số 0..19), nên ném `ArrayIndexOutOfBoundsException`, bị `catch` nuốt và trả `null`.

**Bước 5: chạy thử để có bằng chứng.** Checkout nhánh, thêm tạm một test thăm dò (không commit):

```java
@ParameterizedTest
@ValueSource(strings = {"A1", "A20", "J1", "J20"})
void seatReturnsTheSeatWithThatCode(String text) {
  SeatMap map = new SeatMap(10, 20);
  SeatCode code = SeatCode.parse(text);

  assertThat(map.seat(code)).isNotNull().extracting(Seat::code).isEqualTo(code);
}
```

Kết quả thật, cả 4 lượt đều đỏ:

```
[1] A1   expected: A1  but was: A2
[2] A20  Expecting actual not to be null
[3] J1   expected: J1  but was: J2
[4] J20  Expecting actual not to be null
```

Để ý cách chọn dữ liệu: **bốn góc** của sơ đồ. Lỗi lệch một (off-by-one) gần như luôn lộ ra ở góc hoặc ở biên.

**Bước 6: viết comment và kết luận.**

### 7.3. Các comment

**Trên mô tả PR:**

> issue (blocking): thiếu `Closes #15` nên issue SEAT-01 sẽ không tự đóng khi merge. Mục "Thuật toán & độ phức tạp" đang trống; template ghi là bắt buộc với story SEAT. Ít nhất cần dòng cho `seat(code)` và `availableCount()`.
>
> question: acceptance criteria có "danh sách sự kiện lưu trong hash map `eventId → Event`". PR này chưa có phần đó. Bạn định làm ở PR sau à? Nếu vậy ghi rõ trong mô tả để người đọc không nghĩ là bị quên.

**`SeatMap.java` dòng 19:**

> issue (blocking): chỉ số cột lệch một. Số ghế bắt đầu từ 1, chỉ số mảng bắt đầu từ 0 (vòng lặp ở dòng 12 tạo ghế bằng `c + 1`). Mình chạy thử với 4 góc sơ đồ 10×20: `seat(A1)` trả về `A2`, `seat(J1)` trả về `J2`, còn `seat(A20)` và `seat(J20)` trả về `null`. Test thăm dò mình dùng nằm ở comment trong `SeatMapTest`.

**`SeatMap.java` dòng 20–21:**

> issue (blocking): trả `null` khi mã ghế nằm ngoài sơ đồ sẽ đẩy lỗi đi xa: người gọi nhận `null`, và `NullPointerException` sẽ nổ ở chỗ khác, thường là ở CLI, rất khó lần ra. Glossary mục 4 đã có lỗi nghiệp vụ dành riêng cho trường hợp này: `SeatNotFoundException` ("mã ghế nằm ngoài sơ đồ"). Thêm nữa, dùng exception để điều khiển luồng (bắt `ArrayIndexOutOfBoundsException`) che mất ý định; kiểm tra biên một cách tường minh sẽ dễ đọc hơn.

**`SeatMapTest.java` dòng 15:**

> issue (blocking): `isNotNull()` quá yếu, đó là lý do lỗi ở `seat()` lọt qua. Đề xuất kiểm tra **mã của ghế trả về** và thử ở các góc. Test thăm dò mình đã chạy (cả 4 lượt đều đỏ với code hiện tại):
> ````
> ```suggestion
>   @ParameterizedTest
>   @ValueSource(strings = {"A1", "A20", "J1", "J20"})
>   void seatReturnsTheSeatWithThatCode(String text) { ... }
> ```
> ````
> Thêm một test cho mã ngoài sơ đồ (`K1`, `A21` với sơ đồ 10×20).
>
> nitpick (non-blocking): `test1`, `test2`, `test3` → đặt tên theo hành vi như các test hiện có trong repo, ví dụ `rejectsEventInThePast`.

**`Event.java` dòng 15:**

> issue (blocking): `LocalDate.now()` làm domain phụ thuộc giờ hệ thống, ngược với quyết định ở class diagram mục 3.4 ("thời gian được truyền vào, không tự lấy"). Hệ quả cụ thể: `test3` tạo sự kiện ngày 01/03/2027, sẽ **tự đỏ từ ngày 02/03/2027** mà không ai sửa dòng nào. Kiểu test này gọi là "bom hẹn giờ". Đề xuất: nhận `Instant now` làm tham số, test truyền vào một thời điểm cố định.
>
> question: glossary nói sự kiện có một **thời điểm** ("01/03/2027 20:00") và class diagram dùng `Instant startsAt`. Ở đây là `LocalDate`, và `isBefore` cho phép tạo sự kiện **trong ngày hôm nay** kể cả khi giờ diễn đã qua. Đây là chủ ý hay mình hiểu sai yêu cầu?

**`Event.java` dòng 16:**

> issue (blocking): `IllegalArgumentException` không phải `DomainException`. Javadoc của `DomainException` ghi: "Tầng CLI chỉ cần bắt `DomainException` để in thông báo thân thiện". Với code này, người dùng nhập ngày quá khứ sẽ thấy stack trace. Dùng `InvalidInputException`, và thông báo bằng tiếng Việt như các exception khác trong domain.

**`Event.java` dòng 9 và 18:**

> question: class diagram mục 3.5 chọn ID là value object (`EventId`) để trình biên dịch chặn việc truyền nhầm ID. Có lý do để tạm dùng `String` không? Ngoài ra `UUID.randomUUID()` trong constructor khiến test không biết trước ID; có thể cân nhắc để bên ngoài truyền ID vào.

**`SeatMap.java` dòng 25:**

> suggestion (non-blocking): `getSeats()` trả về chính mảng bên trong. Code bên ngoài có thể gọi thẳng `getSeats()[0][0].hold()` hoặc gán đè một ô, bỏ qua `Event`, trong khi class diagram mục 3.2 muốn mọi thay đổi trạng thái ghế đi qua `Event`. Hiện chưa ai dùng method này; đề xuất bỏ đi, đến SEAT-02 cần in sơ đồ thì thêm một cách đọc chỉ-đọc.

**`SeatMap.java` dòng 8:**

> question: với `rows = 27`, constructor ném `InvalidInputException` với thông báo `Hàng ghế '[' không hợp lệ, phải từ A đến Z`, vì `'A' + 26` là ký tự `[`. Người dùng gõ `--rows 27` sẽ khá bối rối. Acceptance criteria có "số hàng/cột trong giới hạn"; kiểm tra sớm ở đầu constructor với thông báo nói về số hàng thì sao?

**`SeatMap.java` dòng 6, `Event.java` dòng 10–11:**

> nitpick (non-blocking): `arr` → `grid` sẽ rõ hơn. `name` và `date` được gán nhưng chưa có ai đọc; SEAT-06 (tìm theo tên) và hiển thị sẽ cần, nhưng nếu chưa dùng thì có thể thêm accessor sau.

**`SeatMap.java` dòng 12:**

> praise: tạo ghế qua `new SeatCode(...)` nên mọi luật về mã ghế được kiểm tra ở đúng một chỗ, không lặp lại trong `SeatMap`. 👍

**Comment tổng kết, trạng thái Request changes:**

> Cảm ơn bạn, cấu trúc mảng 2 chiều đúng hướng của story và PR nhỏ, dễ đọc. Có 3 việc cần sửa trước khi merge: (1) lệch một ở `seat()`, kèm test kiểm tra đúng mã ghế ở các góc; (2) mã ngoài sơ đồ nên ném `SeatNotFoundException` thay vì trả `null`; (3) bỏ `LocalDate.now()` và `IllegalArgumentException` khỏi domain. Mô tả PR cần thêm `Closes #15` và bảng Big-O. Các comment còn lại không chặn merge.

### 7.4. Nhìn lại

- **Bốn lỗi chặn merge, CI vẫn xanh.** Máy chỉ biết những gì được dạy để kiểm tra.
- Lỗi nghiêm trọng nhất (lệch một) được tìm ra nhờ **thử bằng một ví dụ cụ thể trong đầu**, rồi **chạy để có bằng chứng**. Không phải nhờ đọc thật kỹ từng ký tự.
- Comment dựa vào **tài liệu đã có** (glossary, class diagram, Javadoc của `DomainException`). Nhờ vậy góp ý không phải ý kiến cá nhân của người review mà là quy ước của dự án.
- Tỷ lệ: 4 blocking, 3 question, 1 suggestion, 2 nitpick (một ở test, một ở tên biến), 1 praise. Người viết nhìn nhãn là biết bắt đầu từ đâu.

---

## 8. Nhận review

### 8.1. Thái độ

Review nhắm vào **code**, không nhắm vào **bạn**. Một PR có 10 comment không có nghĩa bạn kém; nó có nghĩa có người đã đọc kỹ code của bạn. Comment khó chịu nhất thường là comment dạy bạn nhiều nhất.

### 8.2. Trả lời từng comment

Mỗi comment cần một trong bốn phản hồi. Không bao giờ im lặng:

| Tình huống | Cách trả lời |
|---|---|
| Đồng ý, đã sửa | "Đã sửa ở `a1b2c3d`: thêm test 4 góc, giờ đỏ trước khi sửa và xanh sau khi sửa." Rồi **Resolve conversation** |
| Đồng ý nhưng ngoài phạm vi | "Đồng ý, nhưng ngoài phạm vi SEAT-01. Đã tạo issue #40 để làm sau." |
| Chưa đồng ý | Đưa lý do và dữ liệu: "Mình giữ `LocalDate` vì... Đây là đoạn trong backlog..." |
| Chưa hiểu | Hỏi lại cụ thể: "Ý bạn là kiểm tra trong `SeatMap` hay trong `Event`?" |

Ruleset `protect-main` của TicketHub bật `required_review_thread_resolution`: **mọi luồng comment phải được Resolve** thì mới merge được. Máy ép bạn không bỏ sót comment nào.

### 8.3. Khi không đồng ý

1. Giả định người review có lý do. Hỏi lý do trước khi phản bác.
2. Tranh luận bằng **dữ liệu, tài liệu, thử nghiệm**: số đo, đoạn trong ADR, một test chứng minh.
3. Quá 2–3 lượt qua lại mà chưa xong thì chuyển sang nói chuyện trực tiếp. Văn bản làm hiểu lầm leo thang.
4. Kết luận quan trọng thì ghi lại: một dòng trong mô tả PR, hoặc một ADR nếu là quyết định thiết kế đáng nhớ.

### 8.4. Đẩy bản sửa thế nào

- Trong lúc đang review, **đẩy commit mới** lên nhánh thay vì sửa lại commit cũ. Người review xem được riêng phần thay đổi kể từ lần đọc trước.
- TicketHub dùng squash merge, nên các commit "sửa theo review" trên nhánh không làm bẩn `main`: tất cả gộp thành một commit.
- Khi cần cập nhật với `main` (ruleset `strict`), ADR-0001 quy định `git rebase main`. Rebase viết lại lịch sử nhánh, nên phải đẩy bằng `git push --force-with-lease`. Lựa chọn này an toàn hơn `--force`: nó từ chối ghi đè nếu trên remote có commit mà bạn chưa thấy. Ruleset chỉ cấm force-push lên `main`, không cấm trên nhánh tính năng.

---

## 9. Review khi làm một mình

TicketHub hiện chỉ có một người. Ruleset đặt 0 approval, vì GitHub không cho tác giả tự duyệt PR của mình. Nhưng bạn vẫn review được, và nên review:

1. **Tạo khoảng cách.** Mở PR, rồi nghỉ ít nhất 15 phút, tốt nhất là đọc lại vào sáng hôm sau. Mắt "mới" thấy những gì mắt "quen" bỏ qua.
2. **Đổi vai thật sự.** Đi đúng 6 bước ở mục 5.2 như thể code của người khác. Đặc biệt bước 3 (đọc test trước, đối chiếu acceptance criteria) và bước 5 (thử một ví dụ cụ thể, cố tình làm hỏng một dòng).
3. **Viết comment cho chính mình** trên PR, với nhãn như mục 6. Comment `question:` mà bạn không trả lời được là dấu hiệu cần thêm test hoặc thêm một dòng giải thích trong mô tả.
4. **Đi qua checklist** trong PR template, tick thật.
5. **Dùng AI sau khi tự review xong**, như một người review thứ hai. Kiểm chứng từng nhận xét của nó bằng cách chạy thử ([G10.04](../gd10-ky-nang-mem/04-ai-coding-tools.md)). AI hay đưa ra nhận xét nghe hợp lý nhưng sai, hoặc toàn chuyện vặt.

Một mẹo nữa là **giải thích to** đoạn code cho một vật vô tri (kỹ thuật "rubber duck debugging" trong *The Pragmatic Programmer*). Lúc phải nói thành lời từng bước, bạn sẽ vấp đúng chỗ logic chưa ổn.

---

## 10. Luyện tập

### Bài 1: review một PR thật của repo

PR #34 (`test(domain): cover full seat transition matrix`) đã merge vào `main`. Xem lại diff trên máy:

```bash
git show e0c5868 --stat
git show e0c5868
```

Viết 3 comment cho PR này: một `praise:`, một `question:`, một `nitpick:`. Mỗi comment phải chỉ vào một dòng hoặc một khối cụ thể.

<details>
<summary>🔑 Bài giải mẫu (có nhiều đáp án đúng)</summary>

- **praise:** "`MATRIX` là `List<Case>` với các hàm `ok(...)`, `fails(...)` nên đọc được như bảng chuyển trạng thái trong glossary mục 3. Ai muốn biết luật thì chỉ cần đọc 12 dòng này. 👍"
- **question:** "`onlyFourTransitionsAreAllowed` kiểm tra số ô thành công là 4. Khi nào test này đỏ mà `transition` không đỏ? Nếu ai đó sửa cả `Seat` lẫn `MATRIX` cho một bước chuyển mới hợp lệ, test này sẽ nhắc họ rằng đây là thay đổi luật nghiệp vụ, cần cập nhật glossary. Mình hiểu đúng ý đồ chứ?"
- **nitpick (non-blocking):** "`seatIn(SeatStatus)` có `assertThat(...).as("chuẩn bị ghế")` ngay trong hàm chuẩn bị dữ liệu. Ý hay (báo lỗi sớm nếu bước chuẩn bị sai), có thể thêm một dòng Javadoc giải thích vì sao có assert ở đây."

Tiêu chí tự chấm: mỗi comment có nhãn, chỉ vào chỗ cụ thể, và người viết đọc xong biết phải làm gì (hoặc biết là không cần làm gì).

</details>

### Bài 2: viết lại comment

Viết lại 5 comment sau cho tốt (có nhãn, mức độ, lý do, đề xuất):

1. "Sao lại dùng `double`??"
2. "Chưa có test."
3. "Đổi tên đi."
4. "Không hiểu đoạn này."
5. "LGTM" (trên một PR 1.500 dòng)

<details>
<summary>🔑 Bài giải mẫu</summary>

1. "issue (blocking): `price` là `double` nên `0.1 + 0.2` ra `0.30000000000000004`; với tiền thì không chấp nhận được sai số. Repo đã có `Money` (dùng `BigDecimal`, chuẩn hóa số chữ số thập phân theo đơn vị tiền). Dùng `Money` ở đây được không?"
2. "issue (blocking): acceptance criteria của SEAT-04 có 'confirm hai lần không tạo hai booking', nhưng mình chưa thấy test cho trường hợp này. Bạn thêm một test gọi `confirm` hai lần và kiểm tra chỉ có một booking được không?"
3. "nitpick (non-blocking): `reserve()` → `hold()`? Glossary mục 5 liệt kê 'reserve' trong danh sách từ cần tránh, để code và tài liệu dùng chung một từ."
4. "question: mình chưa hiểu vì sao vòng lặp ở dòng 42 đi ngược từ cuối mảng. Có phải để xóa phần tử trong lúc duyệt mà không làm lệch chỉ số? Nếu đúng, một dòng comment ở đây sẽ giúp người đọc sau."
5. Không viết "LGTM" cho PR 1.500 dòng. Thay vào đó: "Mình chưa thể review kỹ 1.500 dòng trong một lần. Bạn tách được thành các PR nhỏ hơn không? Ví dụ (1) nâng thư viện, (2) đổi tên package, (3) tính năng mới. Mình sẽ review từng cái trong ngày."

</details>

### Bài 3: phân loại mức độ

Gắn nhãn và mức độ (blocking hay không) cho 8 phát hiện sau:

1. Use case gọi `Instant.now()` trực tiếp thay vì dùng `Clock` được inject.
2. Thứ tự các method trong class không theo thứ tự bạn thích.
3. `expireHolds` không có test cho đúng thời điểm `expiresAt`.
4. Javadoc của một method public viết "Trả về danh sách" nhưng method trả `Optional`.
5. Bạn nghĩ có thể dùng `EnumMap` thay `HashMap` cho đẹp hơn, hiệu năng như nhau ở M0.
6. Domain import `io.tickethub.cli.ConsoleColors`.
7. PR có thêm một file `notes.txt` của tác giả.
8. Một đoạn code rất gọn và khéo mà bạn học được.

<details>
<summary>🔑 Lời giải</summary>

| # | Nhãn | Vì sao |
|---|---|---|
| 1 | `issue (blocking)` | Không test được bằng thời gian giả; ngược quyết định của dự án ([G0.09](../gd0-nen-tang/09-heap.md) mục 11.5) |
| 2 | Không comment | Sở thích cá nhân, không có quy ước của dự án; comment chỉ thêm nhiễu |
| 3 | `issue (blocking)` | Biên thời gian là chỗ lỗi hay nằm; thiếu test biên là thiếu kiểm tra yêu cầu |
| 4 | `issue (non-blocking)` hoặc `(blocking)` tùy dự án | Tài liệu sai gây hiểu nhầm cho người gọi; nên sửa ngay vì rẻ |
| 5 | `thought:` hoặc `suggestion (non-blocking)` | Không chặn; nói rõ là tùy chọn |
| 6 | `issue (blocking)` | Vi phạm quy tắc phụ thuộc `cli → application → domain` (README, `domain/package-info.java`) |
| 7 | `issue (blocking)` | File không liên quan lọt vào; bước 1 của tự review (`--stat`) lẽ ra bắt được |
| 8 | `praise:` | Khen cụ thể chỗ nào, vì sao hay |

</details>

### Bài 4: review bản sửa

Sau review ở mục 7, tác giả đẩy commit sửa `seat()` như sau (đã thêm `SeatNotFoundException` kế thừa `DomainException` vào `domain.error`):

```java
public Seat seat(SeatCode code) {
  int r = code.row() - 'A';
  int c = code.number() - 1;
  if (r >= grid.length || c >= grid[0].length) {
    throw new SeatNotFoundException(code);
  }
  return grid[r][c];
}
```

Review đoạn này. Gợi ý: có hai điều đáng nói, một điều đáng khen.

<details>
<summary>💡 Gợi ý</summary>

- Điều gì xảy ra nếu ai đó tạo `SeatMap` với `rows = 0`?
- Vì sao code không kiểm tra `r < 0` hay `c < 0`? Đó là thiếu sót hay có lý do?
- Đâu là test cần có để bản sửa này không bị lỗi lại?

</details>

<details>
<summary>🔑 Lời giải</summary>

- **issue (blocking):** nếu `rows = 0` thì `grid[0]` ném `ArrayIndexOutOfBoundsException` ngay trong điều kiện kiểm tra. Cách sửa gọn nhất là chặn từ gốc: constructor từ chối `rows` hoặc `cols` nhỏ hơn 1 (đúng tinh thần acceptance criteria "số hàng/cột trong giới hạn"). Khi đó mảng luôn có ít nhất một hàng.
- **praise:** không kiểm tra `r < 0`, `c < 0` là **đúng**, vì `SeatCode` đã đảm bảo hàng trong `A`–`Z` và số trong `1`–`99`, nên `r ≥ 0` và `c ≥ 0` luôn đúng. Đây là lợi ích của value object có bất biến ([G0.03](../gd0-nen-tang/03-value-object-entity.md)): code dùng nó không phải kiểm tra lại. Có thể ghi một dòng comment nói rõ điều này.
- **issue (blocking):** cần test cho mã ngoài sơ đồ ở cả hai chiều (`K1` vượt hàng, `A21` vượt cột với sơ đồ 10×20), kiểm tra đúng loại exception `SeatNotFoundException`. Và test 4 góc ở mục 7.3 phải chuyển từ đỏ sang xanh.

</details>

### Bài 5: tách một PR khổng lồ

Một PR 1.800 dòng gồm: tính năng SEAT-05 (gợi ý ghế liền nhau), đổi tên package `domain.pricing` thành `domain.price`, và nâng picocli từ 4.7.7 lên bản mới. Bạn đề nghị tách thế nào, theo thứ tự nào, mỗi PR tiêu đề gì?

<details>
<summary>🔑 Lời giải</summary>

Ba PR, theo thứ tự **ít rủi ro trước**:

1. `build(deps): bump picocli to <phiên bản mới>`: chỉ đổi `pom.xml`. CI xanh là bằng chứng chính. Review vài phút.
2. `refactor(domain): rename pricing package to price`: chỉ đổi tên, không đổi hành vi. Review bằng `git diff --color-moved` hoặc `-M` (phát hiện đổi tên). Mọi test cũ phải xanh mà không cần sửa test.
3. `feat(seat): suggest best adjacent seats`: phần thật sự cần đọc kỹ, giờ không bị lẫn với hàng trăm dòng đổi tên.

Lý do thứ tự: hai PR đầu nhỏ, merge nhanh, làm nền ổn định cho PR tính năng. Nếu nâng thư viện gây lỗi, `git revert` một commit là xong, không kéo theo tính năng. Và mỗi dòng trên `main` vẫn là một thay đổi có một mục đích (ADR-0001).

</details>

### Bài 6: trả lời review

Bạn là tác giả PR ở mục 7. Viết phản hồi cho ba comment: (a) comment lệch một ở `seat()`; (b) comment `getSeats()` (giả sử bạn muốn giữ lại vì SEAT-02 sẽ cần ngay tuần sau); (c) comment hỏi về `LocalDate` so với `Instant`.

<details>
<summary>🔑 Bài giải mẫu</summary>

(a) "Cảm ơn, đúng là lệch một. Đã sửa ở `<sha>`, thêm test 4 góc và test mã ngoài sơ đồ. Mình đã chạy test mới với code cũ để chắc nó đỏ trước khi sửa." → Resolve.

(b) "Mình hiểu rủi ro. SEAT-02 cần duyệt toàn bộ ghế để in sơ đồ ngay tuần sau, nên mình muốn giữ một cách đọc. Mình đổi thành `rows()` trả `List<List<Seat>>` không sửa được (`List.copyOf`), để bên ngoài không gán đè được ô nào. Còn việc bên ngoài gọi `seat.hold()` trực tiếp thì sẽ xử lý ở DOM-05 khi `Event` thành cửa duy nhất; mình đã ghi chú vào issue DOM-05. Bạn thấy ổn không?" (Không đồng ý hoàn toàn, nhưng đưa lý do, đưa phương án trung gian, và chuyển phần ngoài phạm vi thành việc có theo dõi.)

(c) "Câu hỏi hay, mình đã đọc lại glossary: sự kiện có thời điểm cụ thể, nên `Instant startsAt` mới đúng. Với `LocalDate`, sự kiện 20:00 hôm nay vẫn tạo được lúc 21:00. Đã đổi sang `Instant` và nhận `now` từ ngoài, thêm test cho đúng thời điểm `startsAt == now`."

</details>

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Coi CI xanh là đủ | CI chỉ biết những gì test kiểm tra; test yếu thì xanh vô nghĩa | Review đúng, thiết kế, test (mục 5.1) |
| PR khổng lồ, trộn nhiều mục đích | Không ai review kỹ nổi; nhận về "LGTM" | Một story, một mục đích; refactor và nâng thư viện tách riêng |
| Mô tả PR chỉ nói "cái gì" | Người review phải đoán "vì sao", hỏi lại, mất một vòng | Theo template: vì sao, phương án đã cân nhắc, cách kiểm tra |
| Review soi format | Lãng phí sự chú ý; lỗi thật chìm | Để Spotless, Checkstyle lo |
| Đọc code trước, test sau | Bị "mồi" theo cách nghĩ của tác giả | Đọc acceptance criteria → test → code |
| Comment không có bằng chứng | Dễ thành tranh cãi ý kiến | Chạy thử, dẫn tài liệu dự án, đưa ví dụ cụ thể |
| Comment về người ("bạn lại...") | Làm người viết phòng thủ, không tiếp thu | Nói về code |
| Không gắn mức độ | Người viết không biết cái nào phải sửa | `issue (blocking)`, `nitpick (non-blocking)` |
| Im lặng trước comment | Người review không biết đã xử lý chưa; ruleset chặn merge | Trả lời từng comment, Resolve khi xong |
| Dùng `git diff main..HEAD` để tự review | Thấy cả thay đổi của `main` như thể mình hoàn tác | Ba chấm: `git diff main...HEAD` |
| Merge ngay khi CI xanh lúc nửa đêm | Không có khoảng cách để thấy lỗi | Nghỉ ít nhất 15 phút, đọc lại như người lạ |

---

## 12. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Khi review code, bạn tìm kiếm những gì?</summary>

Trả lời theo **thứ tự ưu tiên**, không liệt kê lộn xộn: (1) đúng yêu cầu và trường hợp biên; (2) thiết kế: đúng tầng, đúng trách nhiệm, có cách đơn giản hơn không; (3) test có kiểm tra đúng điều cần kiểm tra không, có đỏ khi code sai không; (4) an toàn: concurrency, dữ liệu đầu vào, bí mật; (5) dễ đọc. Format thì để công cụ lo. Kết bằng một ví dụ: "Có lần mình thấy test chỉ kiểm tra kết quả khác null, mình viết thêm một test thăm dò ở các góc của mảng và lộ ra lỗi lệch một."

</details>

<details>
<summary><b>Q2.</b> Một PR nên lớn cỡ nào? Vì sao?</summary>

Nhỏ đủ để đọc kỹ trong một lần ngồi, thường dưới vài trăm dòng; hướng dẫn của Google nói khoảng 100 dòng là hợp lý, 1.000 dòng thường quá lớn. Lý do: khả năng phát hiện lỗi giảm khi lượng code mỗi lần đọc tăng; PR nhỏ review nhanh nên ít chờ, ít xung đột; và dễ revert khi có sự cố. Quan trọng không kém là **một mục đích**: tính năng, refactor, nâng thư viện tách riêng.

</details>

<details>
<summary><b>Q3.</b> Bạn và người review không đồng ý về một comment. Bạn làm gì?</summary>

Trước hết hỏi để hiểu lý do của họ. Sau đó trao đổi bằng dữ liệu: đo đạc, tài liệu, quyết định đã ghi trong ADR, một test minh họa. Tìm phương án trung gian nếu có. Nếu quá vài lượt qua lại thì nói chuyện trực tiếp thay vì comment tiếp. Việc ngoài phạm vi thì tách thành issue riêng. Kết luận quan trọng thì ghi lại (mô tả PR hoặc ADR). Mục tiêu là code tốt hơn, không phải thắng cuộc tranh luận.

</details>

<details>
<summary><b>Q4.</b> CI đã chạy test và lint rồi, vì sao còn cần người review?</summary>

Vì máy chỉ kiểm tra những gì được dạy để kiểm tra. Máy không biết code có đúng **yêu cầu** không, test có **đủ mạnh** không, code có đặt đúng **tầng** và đúng **aggregate** không, tên có khớp **ngôn ngữ nghiệp vụ** không. Review còn có mục tiêu mà máy không làm được: chia sẻ kiến thức, để ít nhất hai người hiểu mỗi phần code. Ngược lại, những gì máy làm được (format, lint) thì không nên tốn công người.

</details>

<details>
<summary><b>Q5.</b> Kể về một góp ý review đã thay đổi cách bạn viết code.</summary>

Câu hỏi hành vi, kiểm tra khả năng tiếp thu. Cấu trúc: tình huống → góp ý → bạn phản ứng thế nào → thay đổi lâu dài. Ví dụ: "Mình từng viết test chỉ kiểm tra kết quả khác null. Người review chỉ ra lỗi lệch một mà test không bắt được, kèm một test thăm dò ở bốn góc. Từ đó mình luôn kiểm tra **giá trị cụ thể** và thử ở biên, và trước khi mở PR mình cố tình làm hỏng code một lần để chắc test đỏ."

</details>

<details>
<summary><b>Q6.</b> Bạn làm một mình. Bạn review code của chính mình thế nào?</summary>

Tạo khoảng cách thời gian (đọc lại sau ít nhất 15 phút hoặc sáng hôm sau), đọc diff trên giao diện khác với lúc viết (GitHub thay vì IDE), đi theo đúng quy trình như review người khác: acceptance criteria → test → code, thử ví dụ cụ thể, cố tình làm hỏng một dòng xem test có đỏ. Dùng checklist trong PR template. Có thể dùng AI làm người review thứ hai sau khi tự review xong, nhưng kiểm chứng từng nhận xét. Project có ruleset bắt buộc CI xanh và mọi luồng comment phải được giải quyết.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- Review để bắt lỗi sớm, giữ nhất quán, chia sẻ kiến thức. Không để tìm người có lỗi, không thay test và công cụ tự động.
- CI xanh chỉ có nghĩa là những gì test kiểm tra đều đúng. Test yếu thì CI xanh vô nghĩa.
- PR diff là diff **ba chấm**: từ merge base tới đầu nhánh. Tự review bằng `git diff main...HEAD`.
- Người viết: PR nhỏ, một mục đích, mô tả có "vì sao", tự review, CI xanh.
- Người review: story → tổng quan → test → code (trong ra ngoài) → chạy thử → kết luận. Ưu tiên đúng → thiết kế → test → an toàn → dễ đọc.
- Comment: nhãn + mức độ + vấn đề + lý do + đề xuất. Nói về code, có bằng chứng, dẫn tài liệu dự án.
- Nhận review: trả lời mọi comment, phản biện bằng dữ liệu, việc ngoài phạm vi thành issue, Resolve khi xong.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Ba mục tiêu của code review? | Bắt lỗi sớm; giữ nhất quán; chia sẻ kiến thức |
| Thứ tự ưu tiên khi review? | Đúng → thiết kế → test → an toàn → dễ đọc → (phong cách: để máy) |
| `git diff main..B` khác `main...B` thế nào? | Hai chấm so hai đầu mút; ba chấm so merge base với B (cái GitHub hiển thị) |
| Vì sao đọc test trước code? | So được acceptance criteria với cách tác giả hiểu yêu cầu, không bị mồi theo code |
| Cấu trúc một comment tốt? | Nhãn (mức độ): vấn đề cụ thể, lý do, đề xuất |
| `nitpick (non-blocking)` nghĩa là gì? | Chuyện vặt, tùy tác giả, không chặn merge |
| Tiêu chuẩn duyệt theo Google? | Duyệt khi thay đổi chắc chắn làm code tốt lên, dù chưa hoàn hảo |
| Ruleset TicketHub ép gì liên quan review? | Mọi luồng comment phải Resolve; CI xanh; nhánh cập nhật với `main` |
| `--force-with-lease` hơn `--force` ở đâu? | Từ chối ghi đè nếu remote có commit bạn chưa thấy |
| Lỗi lệch một hay lộ ở đâu? | Ở góc và ở biên: thử phần tử đầu, cuối |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người bạn mới học lập trình: **"Vì sao một đoạn code đã có test và CI xanh vẫn cần người khác đọc trước khi đưa vào nhánh chính?"** Câu trả lời tốt phải có ví dụ cụ thể về một lỗi mà test không bắt được.

### 13.4. Luyện thêm

- Mở một PR đã merge của một dự án open source bạn dùng (picocli hoặc AssertJ trên GitHub), đọc toàn bộ luồng review. Ghi lại 3 comment bạn thấy hay và vì sao.
- Với mỗi PR của bạn trong sprint này, ghi vào sổ tay: số comment tự review theo từng nhãn. Sau 5 PR, xem bạn hay mắc loại lỗi nào nhất.

## Đọc thêm

- Google Engineering Practices, phần "How to do a code review" và "The CL author's guide" (google.github.io/eng-practices): tiêu chuẩn duyệt, review cái gì, kích thước thay đổi, tốc độ review.
- Conventional Comments (conventionalcomments.org): danh sách nhãn và mức độ đầy đủ.
- *Software Engineering at Google* (Winters, Manshreck, Wright), chương 9 "Code Review".
- *The Pragmatic Programmer* (Hunt & Thomas): rubber duck debugging.
- Tài liệu GitHub về pull request review: "Reviewing proposed changes in a pull request", "Incorporating feedback in your pull request" (suggested changes).
