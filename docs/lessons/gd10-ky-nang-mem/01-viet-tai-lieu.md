# G10.01 — Viết tài liệu kỹ thuật

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 2 giờ · Áp dụng DOC-01/DOC-02: 1 buổi mỗi story |
| **Cần biết trước** | [G1.03 Branching, commit](../gd1-cong-cu/03-branching-commit.md) (Conventional Commits) · [G1.10 Code review](../gd1-cong-cu/10-code-review.md) · [G3.10 ADR, design doc](../gd3-thiet-ke/10-adr-design-doc.md) |
| **Dùng cho** | **Mọi PR** (mô tả PR, INF-05) · **DOC-01** README · **DOC-02** CONTRIBUTING · ADR-0002 (DOM-05), ADR-0003 (CONC-02) · runbook (M6) · postmortem (M9) |
| **Roadmap** | GĐ10 — "Viết tài liệu kỹ thuật: README, design doc, RFC, ADR, runbook, postmortem" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. Trả lời **bốn câu hỏi về người đọc** (ai, đã biết gì, đến để làm gì, đọc trong hoàn cảnh nào) trước khi viết bất kỳ tài liệu nào.
2. **Chọn đúng loại tài liệu** cho một nhu cầu: README, CONTRIBUTING, mô tả PR, ADR, design doc, runbook, postmortem. Nói được loại nào "sống" (phải cập nhật) và loại nào "đóng băng" (chỉ ghi thêm).
3. **Viết lại** một đoạn README kém thành đoạn mà người mới clone repo làm theo được ngay, không phải hỏi ai.
4. **Viết mô tả PR** giúp reviewer hiểu thay đổi trong 2 phút, và giúp người đọc `git log` sáu tháng sau hiểu *vì sao*.
5. **Phác thảo** ADR, design doc, runbook và postmortem đúng cấu trúc, có phần "phương án đã cân nhắc" và "không phải mục tiêu".
6. **Giữ tài liệu sống**: biết khi nào phải sửa tài liệu cùng PR với code, và tự kiểm tra tài liệu bằng "phép thử clone sạch".

## Bản đồ bài học

```
 1. Bài toán ──► 2. Người đọc ──► 3. Bản đồ các loại tài liệu ──► 4. Viết rõ
                                                                       │
 8. Runbook, postmortem ◄── 7. ADR, design doc ◄── 6. Mô tả PR ◄── 5. README
       │
       ▼
 9. Giữ tài liệu sống ──► 10. Luyện tập ──► 11. Áp dụng DOC-01, DOC-02
                                                       │
            14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm hay gặp
```

---

## 1. Bài toán: code không tự kể được "vì sao"

### 1.1. Tình huống

Sáu tháng nữa, một người bạn muốn học cùng bạn và clone TicketHub về. Giả sử README chỉ có một dòng: *"Build bằng Maven rồi chạy."*

- Người đó gõ `mvn install`. Máy họ chưa cài Maven nên báo `command not found`. Họ không biết repo đã có sẵn Maven Wrapper (`./mvnw`).
- Họ cài Maven, chạy lại. Build dừng ngay, vì máy họ có JDK 21 còn `pom.xml` yêu cầu JDK 25 trở lên (Maven Enforcer kiểm tra khoảng `[25,)`).
- Họ cài JDK 25, build xong, gõ `java -jar target/...jar`. Chương trình báo thiếu class, vì jar hiện **chưa đóng gói kèm** thư viện picocli (comment trong `pom.xml` có ghi điều này).

Ba lỗi, ba lần nhắn hỏi bạn. Nếu bạn đang bận, họ bỏ cuộc. Không có dòng code nào sai. Thứ sai là **tài liệu**.

Tình huống thứ hai: chính bạn, sáu tháng sau, đọc `Seat.java` và thắc mắc *"sao không có setter `setStatus` cho gọn?"*. Code cho bạn biết nó **làm gì**. Nó không nói **vì sao** người viết (là bạn) chọn như vậy và đã loại phương án nào.

### 1.2. Ba cách "ngây thơ"

**Cách A: "code tốt thì tự giải thích".** Code tốt giải thích được *cái gì* và *thế nào*. Nhưng các câu hỏi như *vì sao chọn trunk-based thay vì GitFlow*, *vì sao không dùng commitlint*, *cài đặt thế nào trên máy mới* thì không nằm trong file `.java` nào cả.

**Cách B: viết tất cả vào một README thật dài.** Hướng dẫn cài đặt, lịch sử dự án, tranh luận kiến trúc, danh sách lệnh, quy trình PR... trộn trong 800 dòng. Người mới chỉ cần 5 lệnh đầu tiên thì phải lội qua cả bức tường chữ. Người cần tra một lệnh thì không tìm được.

**Cách C: viết tài liệu ở một wiki riêng, xa code.** Lúc đầu rất đầy đủ. Ba tháng sau code đổi, không ai nhớ mở wiki ra sửa. Tài liệu **sai** còn tệ hơn không có, vì người đọc tin nó.

### 1.3. Ý tưởng then chốt

Tài liệu tốt không phải là tài liệu **nhiều**. Nó là tài liệu **trả lời đúng câu hỏi của đúng người đọc, ở đúng chỗ họ sẽ tìm, và còn đúng với code hiện tại**.

Hình dung bạn chỉ đường cho người lạ. Bạn sẽ hỏi lại trước: *"Anh đi xe máy hay đi bộ? Anh đang đứng ở đâu?"*. Cùng một điểm đến, câu chỉ đường cho người đi bộ khác hẳn câu cho người đi ô tô (đường một chiều!). Viết tài liệu cũng vậy: **bắt đầu từ người đọc, không phải từ những gì bạn biết**.

---

## 2. Người đọc: bốn câu hỏi trước khi viết

Trước khi gõ dòng đầu tiên, trả lời bốn câu:

| Câu hỏi | Vì sao quan trọng | Ví dụ |
|---|---|---|
| **Ai** đọc? | Quyết định từ vựng và độ chi tiết | Người mới clone repo; reviewer PR; người trực sự cố |
| Họ **đã biết gì**? | Quyết định bạn được bỏ qua bước nào | Biết Java nhưng chưa biết Maven Wrapper |
| Họ đến để **làm gì**? | Quyết định cấu trúc | Chạy thử lần đầu / tra một lệnh / hiểu một quyết định |
| Họ đọc trong **hoàn cảnh nào**? | Quyết định độ dài và cách trình bày | Thong thả buổi tối / 2 giờ sáng khi khách không mua được vé |

Áp vào TicketHub:

| Người đọc | Họ cần | Tài liệu phục vụ |
|---|---|---|
| Người mới clone repo | Chạy được trong 5 phút | `README.md` |
| Người muốn đóng góp (hoặc bạn của 3 tháng sau) | Quy trình nhánh, commit, PR, DoD | `CONTRIBUTING.md` (DOC-02), ADR-0001 |
| Reviewer của một PR | Thay đổi gì, vì sao, kiểm tra thế nào | Mô tả PR |
| Người đọc `git log` / `git blame` | Vì sao dòng này tồn tại | Commit message (tiêu đề PR khi squash merge) |
| Người sắp sửa phần khóa ghế | Vì sao chọn cách khóa này, đã loại gì | ADR-0003 (CONC-02) |
| Người trực sự cố lúc 2 giờ sáng (M6+) | Làm gì **ngay bây giờ** | Runbook |
| Nhà tuyển dụng | Bạn nghĩ thế nào, làm việc ra sao | README, ADR, PR, postmortem |

Để ý dòng cuối: cùng một repo, nhà tuyển dụng đọc với mục đích hoàn toàn khác người mới clone. Một README tốt phục vụ được cả hai bằng cách đặt **thông tin cho người vội** lên trên, và **link** cho người muốn đào sâu.

> ✅ **Tự kiểm tra 2:** bạn viết hướng dẫn "Cách xử lý khi lượt giữ ghế không tự hết hạn". Người đọc là ai, trong hoàn cảnh nào? Điều đó buộc bạn viết khác gì so với một bài blog về heap?
> <details><summary>Đáp án</summary>Người đọc là người trực vận hành, đang có sự cố thật (khách phàn nàn ghế bị kẹt ở trạng thái H), có thể đang căng thẳng và không phải người viết code. Vì vậy: bước đầu tiên phải ở ngay đầu, mỗi bước là một lệnh chép-dán được kèm kết quả mong đợi, không giải thích lý thuyết heap (link sang chỗ khác nếu cần), và có mục "khi nào gọi người khác". Bài blog thì ngược lại: người đọc thong thả, muốn hiểu "vì sao", nên dẫn dắt bằng câu chuyện và lý giải.</details>

---

## 3. Bản đồ các loại tài liệu

### 3.1. Diátaxis: bốn nhu cầu của người đọc

Khung **Diátaxis** (diataxis.fr) chia tài liệu theo **nhu cầu** của người đọc:

| Loại | Người đọc đang... | Câu hỏi | Ví dụ TicketHub |
|---|---|---|---|
| **Tutorial** (bài hướng dẫn) | Học, chưa biết gì | "Dẫn tôi đi từ đầu" | "Chạy TicketHub lần đầu và giữ ghế đầu tiên" |
| **How-to guide** | Làm một việc cụ thể | "Làm X thế nào?" | "Thêm một lệnh CLI mới", "Rollback bản deploy" |
| **Reference** (tra cứu) | Làm việc, cần chính xác | "Tham số của lệnh này là gì?" | Bảng lệnh, `--help`, Javadoc, biến môi trường |
| **Explanation** (giải thích) | Muốn hiểu | "Vì sao lại thế?" | ADR, `glossary.md`, class diagram, bộ bài học này |

Lý do tài liệu khó đọc thường là **trộn loại**: đang hướng dẫn cài đặt thì chen vào ba đoạn kể lịch sử chọn Maven. Người đang cần làm thì bị cắt mạch; người muốn hiểu thì không tìm thấy phần giải thích vì nó nằm lẫn trong hướng dẫn.

### 3.2. Các loại tài liệu của một kỹ sư

| Tài liệu | Trả lời câu hỏi | Viết khi nào | Vòng đời |
|---|---|---|---|
| `README.md` | Đây là gì? Chạy thế nào? Đọc thêm ở đâu? | Từ ngày đầu | **Sống**: sửa mỗi khi cách chạy đổi |
| `CONTRIBUTING.md` | Tôi đóng góp thế nào? | Khi có người thứ hai (hoặc bạn của tương lai) | Sống |
| Commit message | Commit này đổi gì, vì sao? | Mỗi commit | **Đóng băng** |
| Mô tả PR | Reviewer cần biết gì để duyệt? | Mỗi PR | Đóng băng sau khi merge |
| Design doc / RFC | Ta định làm thay đổi lớn này thế nào? | **Trước** khi code thay đổi lớn | Đóng băng sau khi chốt (ghi thêm "đã làm khác ở điểm nào" nếu cần) |
| ADR | Ta đã quyết định gì, vì sao, đã loại gì? | Khi chốt một quyết định khó đảo ngược | **Đóng băng**: không sửa, chỉ thay thế bằng ADR mới |
| Runbook | Sự cố X xảy ra thì làm gì, từng bước? | Khi có cảnh báo (alert) đầu tiên (M6) | Sống, kiểm tra định kỳ |
| Postmortem | Sự cố đã xảy ra thế nào, ta học được gì? | Sau sự cố | Đóng băng, trừ phần theo dõi action item |
| `CHANGELOG.md` | Phiên bản này khác gì phiên bản trước? | Mỗi release (DOC-04) | Chỉ ghi thêm |
| Javadoc, comment | Hàm này hứa gì? Vì sao code viết thế này? | Cùng lúc với code | Sống cùng code |

**"Đóng băng" nghĩa là gì?** ADR-0001 ghi quyết định ngày 2026-12-01 với bối cảnh lúc đó (một người làm). Nếu sau này có bốn người và bạn đổi sang quy trình khác, bạn **không sửa** ADR-0001 cho khớp. Bạn viết ADR mới, rồi đổi trạng thái ADR-0001 thành "Thay thế bởi ADR-00xx" (template `docs/adr/0000-template.md` có sẵn trạng thái này). Lý do: giá trị của ADR là **lịch sử tư duy**. Sửa ADR cũ giống như sửa nhật ký: người đọc mất khả năng hiểu vì sao hồi đó làm vậy.

---

## 4. Viết rõ: sáu nguyên tắc có ví dụ

### 4.1. Điều quan trọng nhất lên đầu

Báo chí gọi là **kim tự tháp ngược**; giới kỹ sư hay gọi **BLUF** (Bottom Line Up Front, kết luận trước). Người đọc có thể dừng ở bất kỳ dòng nào; dòng đầu phải đủ dùng.

❌ *"Hôm qua mình thử chạy với 50 luồng, rồi tăng lên 100, thấy log có vài chỗ lạ, sau đó mình xem kỹ thì... cuối cùng phát hiện khóa mịn nhanh hơn khóa thô khoảng 3 lần."*

✅ *"Ở 100 luồng, khóa mịn cho thông lượng gấp khoảng 3 lần khóa thô (bảng bên dưới). Đề xuất vẫn giữ khóa thô cho M0 vì lý do X. Chi tiết cách đo ở cuối."*

(Con số "3 lần" ở đây chỉ là ví dụ minh họa cách viết, không phải kết quả đo của TicketHub.)

### 4.2. Cụ thể thay cho chung chung

| Chung chung | Cụ thể |
|---|---|
| "Nhanh hơn nhiều" | "p99 giảm từ 800 ms xuống 120 ms ở 1.000 yêu cầu/giây" |
| "Hỗ trợ Java mới" | "Cần JDK 25 trở lên" |
| "Nếu lỗi thì kiểm tra cấu hình" | "Nếu Maven Enforcer báo sai phiên bản Java, chạy `java -version`; cần 25 trở lên" |
| "Đã test kỹ" | "Thêm 12 test; `./mvnw verify` xanh; coverage `Seat` 100% nhánh" |

### 4.3. Một khái niệm, một từ

`docs/glossary.md` có mục "Từ cần tránh": dùng **hold** chứ không dùng reserve/lock, dùng **booking** chứ không dùng order. Nếu tài liệu lúc gọi "hold", lúc gọi "reservation", lúc gọi "giữ chỗ", người đọc sẽ tự hỏi đó là ba thứ khác nhau hay một. Riêng "lock" là từ kỹ thuật của concurrency (CONC-02): dùng nó cho nghiệp vụ giữ ghế sẽ gây nhầm thật sự.

### 4.4. Lệnh chép-dán được, kèm kết quả mong đợi

❌ *"Chạy test bằng Maven."*

✅
```
./mvnw test
```
*"Kết quả mong đợi: cuối đầu ra có `BUILD SUCCESS`. Báo cáo test nằm ở `target/surefire-reports/`."*

Kết quả mong đợi quan trọng ngang với lệnh: nó cho người đọc biết **mình đã làm đúng chưa**.

### 4.5. Cấu trúc để quét mắt

Người đọc tài liệu kỹ thuật hiếm khi đọc từ đầu đến cuối. Họ **quét**: đọc tiêu đề, nhìn bảng, tìm khối code. Vì vậy:
- Tiêu đề nói đúng nội dung bên dưới ("Chạy test", không phải "Phần 3").
- Thứ có nhiều mục song song thì dùng danh sách hoặc bảng.
- Một đoạn một ý. Đoạn dài hơn 5–6 dòng thường đang chứa hai ý.

### 4.6. Viết "vì sao", không chỉ "cái gì"

Javadoc của `Seat` trong repo là ví dụ tốt:

```java
/**
 * ...
 * <p>Entity: hai đối tượng {@code Seat} khác nhau là hai ghế khác nhau, kể cả khi cùng mã (ghế
 * {@code A1} của hai sự kiện). Vì vậy class này không ghi đè {@code equals}/{@code hashCode}.
 */
```

Nó không nói "class này không có equals" (cái đó nhìn code là thấy). Nó nói **vì sao** không có, nên người sau sẽ không "tiện tay" thêm `equals` vào. Comment tốt trả lời câu hỏi mà người đọc code **sẽ** thắc mắc.

> ✅ **Tự kiểm tra 4:** viết lại câu sau cho rõ: *"Hệ thống sử dụng cơ chế để xử lý việc các hold quá hạn một cách hiệu quả."*
> <details><summary>Đáp án</summary>Câu gốc có ba từ rỗng: "cơ chế" (cơ chế nào?), "xử lý" (làm gì?), "hiệu quả" (so với gì, bao nhiêu?). Viết lại: "Mỗi sự kiện lưu các lượt giữ ghế trong một min-heap theo thời điểm hết hạn. Đầu mỗi lệnh, `expireHolds(now)` lấy ra những lượt đã hết hạn ở gốc heap và trả ghế về AVAILABLE, tốn O(log n) cho mỗi lượt, không phải quét toàn bộ n lượt giữ." Câu mới dài hơn nhưng từ nào cũng mang thông tin.</details>

---

## 5. README: viết lại một đoạn kém

### 5.1. README trả lời năm câu hỏi, theo đúng thứ tự người đọc hỏi

1. **Đây là gì?** Một hai câu, kèm trạng thái (mốc hiện tại).
2. **Tôi cần gì để chạy?** Yêu cầu môi trường, có số phiên bản.
3. **Chạy thế nào?** Lệnh chép-dán được.
4. **Dùng / làm việc thế nào?** Lệnh thường dùng, quy trình.
5. **Đọc sâu hơn ở đâu?** Link tới ADR, glossary, kiến trúc, CONTRIBUTING.

### 5.2. Trước: một phần "Cài đặt" kém (viết giả định)

```markdown
## Cài đặt

Cài Java và Maven rồi build project bằng mvn install. Sau đó chạy file jar trong
thư mục target. Nếu có lỗi thì kiểm tra lại cấu hình máy. Nhớ cài hook nữa.
```

Đọc với con mắt người mới, từng câu một:

| Câu | Người mới sẽ vấp thế nào | Sửa |
|---|---|---|
| "Cài Java" | Java bản nào? Máy đang có JDK 21 → build bị Enforcer chặn | Ghi rõ **JDK 25 trở lên** |
| "và Maven" | Không cần! Repo có Maven Wrapper; Maven cài sẵn trên máy có thể khác phiên bản | "Không cần cài Maven, dùng `./mvnw`" |
| "build bằng mvn install" | `install` còn chép artifact vào kho Maven cục bộ, không cần cho việc chạy thử. Lệnh build và kiểm tra của repo là `./mvnw verify` | Ghi lệnh chính xác, kèm việc nó làm |
| "chạy file jar trong target" | File nào? Và jar hiện chưa đóng gói kèm picocli nên `java -jar` báo thiếu class | Dùng lệnh `exec:java` mà repo đang hỗ trợ |
| "Nếu có lỗi thì kiểm tra lại cấu hình" | Không chỉ ra lỗi nào, kiểm tra gì | Bỏ, hoặc thay bằng mục "Lỗi thường gặp" cụ thể |
| "Nhớ cài hook nữa" | Hook gì? Cài bằng lệnh nào? Để làm gì? | Lệnh cụ thể + một câu giải thích |
| (thiếu Windows) | Người dùng Windows không biết gõ gì thay cho `./mvnw` | Thêm một dòng cho Windows |

### 5.3. Sau: README thật của TicketHub

So sánh với các phần tương ứng trong `README.md` hiện tại của repo:

````markdown
## Yêu cầu

- JDK 25 trở lên (code biên dịch ra bytecode Java 25)
- Không cần cài Maven: dùng Maven Wrapper có sẵn trong repo (`mvnw`, Windows dùng
  `mvnw.cmd` hoặc `.\mvnw`)

## Bắt đầu

Sau khi clone, bật Git hook một lần để kiểm tra commit message và tên nhánh:

```
git config core.hooksPath .githooks
```

## Lệnh thường dùng

| Việc | Lệnh |
|---|---|
| Build đầy đủ: compile, test, coverage, kiểm tra format, lint | `./mvnw verify` |
| Chỉ chạy test | `./mvnw test` |
| Chạy CLI | `./mvnw -q compile exec:java -Dexec.args="--help"` |
````

Những gì làm phần này tốt:
- **Có số phiên bản** và lý do ("biên dịch ra bytecode Java 25").
- **Chặn trước** một lỗi phổ biến ("không cần cài Maven").
- Lệnh hook kèm **mục đích** ("để kiểm tra commit message và tên nhánh").
- Bảng lệnh đi từ **việc** (cột trái) sang **lệnh** (cột phải): người đọc đến với một nhu cầu, không đến với một lệnh.

### 5.4. README hiện tại còn thiếu gì cho DOC-01?

README tốt không có nghĩa là README đã xong. Đối chiếu với acceptance criteria của DOC-01 ("giới thiệu, tính năng, cách cài và chạy, danh sách lệnh kèm ví dụ, cách chạy test, badge CI"):

- **Danh sách lệnh nghiệp vụ kèm ví dụ** (`event create`, `seat hold`...) chưa có, vì các lệnh đó chưa được code. Khi làm SEAT-01, SEAT-03... phải thêm vào cùng PR.
- **Ví dụ một phiên làm việc** (tạo sự kiện → xem sơ đồ → giữ ghế → xác nhận) kèm đầu ra mong đợi: đây là phần "tutorial" giúp người mới thấy sản phẩm hoạt động.
- **Lỗi thường gặp**: "JDK cũ → Enforcer chặn build", "quên bật hook → commit sai định dạng vẫn lọt tới CI".

---

## 6. Mô tả PR: viết cho reviewer và cho người đọc lịch sử

### 6.1. Ai đọc mô tả PR?

1. **Reviewer**, ngay bây giờ: cần biết thay đổi gì, vì sao, và kiểm tra thế nào, để không phải đoán ý bạn từ diff.
2. **Người đọc lịch sử**, sáu tháng sau: theo ADR-0001, `main` dùng squash merge, nên **tiêu đề PR trở thành commit duy nhất** của story trên `main`. Ai chạy `git log` hay `git blame` sẽ thấy tiêu đề đó, rồi mở PR (số PR nằm trong tiêu đề) để đọc "vì sao".
3. **Chính bạn khi viết**: viết mô tả buộc bạn tự review. Nhiều lỗi bị phát hiện ngay lúc gõ mục "Cách kiểm tra".

### 6.2. Trước: một mô tả PR kém

```
Tiêu đề: update code

Fix bug + thêm vài thứ. Đã test.
```

| Vấn đề | Hậu quả |
|---|---|
| Tiêu đề không theo Conventional Commits | Workflow `pr-title.yml` chặn PR; nếu lọt thì `git log` có một dòng vô nghĩa |
| "Fix bug": bug nào? | Reviewer không biết phải kiểm tra hành vi nào |
| "Thêm vài thứ" | Một PR làm nhiều việc: khó review, khó `git revert` riêng từng việc |
| "Đã test" | Test gì? Chạy lệnh gì? Reviewer không lặp lại được |
| Không có `Closes #...` | Issue không tự đóng, thẻ trên board không tự sang Done |

### 6.3. Sau: một mô tả PR tốt

Giả sử bạn sửa lỗi xác nhận một lượt giữ đúng lúc hết hạn (SEAT-04):

```markdown
Tiêu đề: fix(booking): reject confirm on expired hold

## Story
Story: SEAT-04
Closes #<số issue>

## Thay đổi gì và vì sao
`confirm` đang kiểm tra hết hạn bằng `now.isAfter(expiresAt)`, còn `expireHolds`
dùng `!now.isBefore(expiresAt)`. Đúng thời điểm `expiresAt`, lượt giữ vừa "còn hạn"
để xác nhận, vừa "hết hạn" để nhả.

Sửa: cả hai gọi chung `Hold.isExpired(now)`, định nghĩa duy nhất
("đúng thời điểm expiresAt là đã hết hạn").

Phương án đã cân nhắc: đổi `expireHolds` sang `isAfter`. Loại vì SEAT-03 đã chốt
"đúng hạn là hết hạn" và có test biên cho điều đó.

## Cách kiểm tra
./mvnw verify
Test mới: `confirmAtExactExpiry_throwsHoldExpired` (đỏ trước khi sửa, xanh sau khi sửa).

## Checklist tự review
- [x] Có test cho trường hợp biên
- [x] `./mvnw verify` chạy thành công trên máy
```

Mỗi phần trả lời một câu hỏi của reviewer: *thay đổi gì* (đoạn đầu), *vì sao* (lỗi ở biên), *có cách nào khác không* (phương án đã cân nhắc), *làm sao tôi tin nó đúng* (test đỏ trước, xanh sau).

### 6.4. Một PR thật trong repo

PR #33 (`feat(domain): add SeatCode, Money and Seat`) là ví dụ nên mở ra đọc trên GitHub. Vài điểm đáng học:
- Bảng **Class | Loại | Điểm chính**: reviewer nắm 5 nhóm class trong 30 giây.
- Mục **"Ghi chú phạm vi với DOM-03"**: nói rõ cái gì **cố ý chưa làm** trong PR này và sẽ làm ở story nào. Reviewer không phải hỏi "sao chưa có test ma trận chuyển trạng thái?".
- Phần kiểm tra có **số liệu**: "61 test pass (57 test mới), 0 vi phạm Checkstyle", coverage từng class.

---

## 7. ADR và design doc

### 7.1. ADR: ghi lại quyết định

Template `docs/adr/0000-template.md` có năm phần: trạng thái/ngày/story, bối cảnh, các lựa chọn đã cân nhắc, quyết định, hệ quả. Đọc lại ADR-0001 và để ý những gì làm nó **có giá trị sau này**:

| Điểm | Trong ADR-0001 | Vì sao quan trọng |
|---|---|---|
| Ràng buộc cụ thể | "ruleset `protect-main`", "chỉ cho phép squash merge và rebase merge", "một người" | Người đọc sau kiểm tra được: bối cảnh đó còn đúng không? |
| Phương án bị loại có lý do | GitFlow: "mâu thuẫn với linear history đang bật" | Chặn tranh luận lặp lại: "sao không dùng GitFlow?" |
| Ghi cả mặt xấu của lựa chọn | "(−) Commit trung gian trên nhánh bị gộp lại, mất chi tiết" | Cho thấy đây là đánh đổi có ý thức |
| Quyết định phụ có lý do | "Không dùng commitlint + husky: cả hai cần Node.js" | Đây là chỗ code **không** tự nói được |
| Điều kiện xem lại | "Khi có từ 3 người trở lên, hoặc phải duy trì nhiều phiên bản" | Biến quyết định thành giả thuyết kiểm chứng được |

Một ADR tốt thường chỉ 1–2 trang. Nếu bạn cần 10 trang để giải thích, có lẽ thứ bạn cần trước là một design doc.

### 7.2. Design doc (RFC): trước một thay đổi lớn

**Design doc** mô tả một thay đổi **trước khi** làm, để nhận phản hồi khi sửa còn rẻ (sửa trên giấy rẻ hơn sửa code đã merge). **RFC** (Request for Comments) là cùng ý tưởng, nhấn mạnh việc gửi đi xin ý kiến rộng. Ví dụ ở M3, chuyển việc giữ ghế sang Redis TTL:

```markdown
# Design: Giữ ghế bằng Redis TTL (M3)

- Trạng thái: Bản nháp · Tác giả: ... · Ngày: ...

## Bối cảnh và vấn đề
## Mục tiêu
## Không phải mục tiêu
## Thiết kế đề xuất           (sơ đồ, khóa Redis, luồng hold/confirm/expire)
## Các phương án đã cân nhắc   (ít nhất 2, mỗi cái có ưu/nhược)
## Rủi ro và câu hỏi còn mở
## Kế hoạch triển khai và kiểm thử
```

Hai phần hay bị bỏ qua nhưng giá trị nhất:

**"Không phải mục tiêu"** (non-goals). Ví dụ: *"Không xử lý trường hợp Redis mất dữ liệu khi khởi động lại; M3 chấp nhận rủi ro này, M8 sẽ xem lại."* Một dòng như vậy chặn trước cả buổi tranh luận, vì reviewer biết bạn **đã nghĩ tới** và **cố ý** chưa làm.

**"Các phương án đã cân nhắc"**. Nếu chỉ có một phương án, người đọc không biết bạn đã chọn, hay chỉ đơn giản là chưa nghĩ đến cách khác.

### 7.3. Khi nào viết cái gì?

| Tình huống | Viết |
|---|---|
| Đổi tên biến, thêm một test | Chỉ cần commit message |
| Một story bình thường | Mô tả PR (có "phương án đã cân nhắc" nếu có lựa chọn) |
| Quyết định khó đảo ngược, ảnh hưởng nhiều story (tách lớp, chiến lược khóa) | ADR |
| Thay đổi lớn, nhiều tuần, nhiều thành phần (chuyển sang DB, thêm queue) | Design doc trước, ADR sau khi chốt |

---

## 8. Runbook và postmortem

Hai loại này thuộc M6–M9, nhưng học cấu trúc từ bây giờ để đến lúc đó bạn không phải bắt đầu từ trang trắng.

### 8.1. Runbook: viết cho người đang căng thẳng

Runbook là hướng dẫn xử lý **một** tình huống vận hành cụ thể. Người đọc đang trong sự cố, nên mọi thứ phải **làm theo được mà không cần suy nghĩ nhiều**:

```markdown
# Runbook: Ghế bị kẹt ở trạng thái HELD quá TTL

## Triệu chứng
Alert `holds_overdue > 0` kéo dài 5 phút; khách báo ghế hiện "H" quá 10 phút.

## Ảnh hưởng
Ghế không bán được → mất doanh thu khi đang mở bán.

## Kiểm tra (theo thứ tự)
1. Tiến trình dọn hold còn chạy không? Lệnh: ... Kết quả mong đợi: ...
2. Đồng hồ server có lệch không? Lệnh: ... Kết quả mong đợi: ...

## Khắc phục
- Nếu (1) đã dừng: khởi động lại bằng ... Kiểm tra lại alert sau 2 phút.

## Khi nào gọi người khác
Sau 15 phút chưa hết, hoặc thấy ghế BOOKED bị trả về: gọi người phụ trách booking.
```

(Các lệnh để `...` vì M0 chưa có hạ tầng; tên alert cũng là giả định. Đến M6 bạn điền lệnh và metric thật.)

### 8.2. Postmortem: học từ sự cố, không đổ lỗi

Postmortem được viết sau sự cố. Nguyên tắc quan trọng nhất là **blameless** (không đổ lỗi cá nhân): hỏi *"hệ thống và quy trình đã cho phép lỗi này xảy ra thế nào?"* thay vì *"ai làm sai?"*. Lý do rất thực dụng: nếu mọi người sợ bị phạt, họ sẽ giấu thông tin, và lần sau sự cố lặp lại.

Cấu trúc thường gặp:

| Phần | Nội dung |
|---|---|
| Tóm tắt | 3–4 câu: chuyện gì, bao lâu, ảnh hưởng bao nhiêu |
| Ảnh hưởng | Số khách, số giao dịch, thời gian, có mất dữ liệu không |
| Dòng thời gian | Mốc giờ: phát hiện, chẩn đoán, khắc phục, kết thúc |
| Nguyên nhân gốc | Đi sâu bằng chuỗi "vì sao", tới chỗ **quy trình hoặc hệ thống** |
| Điều gì làm tốt | Giữ lại những gì đã giúp |
| Action item | Mỗi việc có **người làm** và **hạn**, gắn issue |

Ví dụ chuỗi "vì sao" cho một sự cố **giả định** ở M8:
- Vì sao bán trùng ghế A1? Vì hai yêu cầu cùng qua bước kiểm tra trước khi một trong hai kịp ghi.
- Vì sao không bị chặn? Vì bản deploy mới làm mất khóa ở đường xác nhận.
- Vì sao mất khóa mà không ai thấy? Vì chỉ có test đồng thời cho đường giữ ghế, không có cho đường xác nhận.
- → Action item hướng vào **thiếu test**, không phải vào "người deploy bất cẩn".

---

## 9. Giữ tài liệu sống

1. **Tài liệu ở cạnh code**, trong repo, đi qua PR như code. TicketHub đã làm vậy: `docs/`, `README.md`.
2. **Sửa tài liệu trong cùng PR với code.** DoD của backlog có dòng "Cập nhật README/CHANGELOG nếu có thay đổi với người dùng", và PR template có ô tương ứng. Reviewer nên hỏi: *"PR này đổi cách chạy, README đã sửa chưa?"*
3. **Sinh tài liệu từ code khi được.** `--help` của picocli lấy mô tả từ annotation `@Command`; Javadoc từ comment. Tài liệu sinh ra từ code khó lệch với code hơn tài liệu viết tay.
4. **Ghi ngày và trạng thái** cho tài liệu quyết định (ADR, design doc).
5. **Xóa hoặc đánh dấu tài liệu sai.** Tài liệu sai làm người đọc mất thời gian và mất niềm tin vào mọi tài liệu khác.
6. **Phép thử clone sạch**: định kỳ (ví dụ trước mỗi release), clone repo vào một thư mục mới, làm theo README từng chữ, **không dùng kiến thức trong đầu**. Chỗ nào phải "tự biết" là chỗ README thiếu. Tốt hơn nữa: nhờ một người bạn làm, quan sát họ vấp ở đâu, và không nhắc gì.

---

## 10. Luyện tập

Viết bài làm vào một file nháp **ngoài repo**. Đừng sửa file thật của repo trong lúc luyện tập; khi làm story thật thì mới sửa qua PR.

### Bài 1: Viết lại cho cụ thể (15 phút)

Viết lại ba câu sau. Mỗi câu mới phải có ít nhất một con số hoặc một tên cụ thể (lệnh, class, story).

1. "Đã tối ưu hiệu năng phần giữ ghế."
2. "Nên dùng phiên bản Java mới."
3. "Thêm một số test cho các trường hợp đặc biệt."

**Tự đối chiếu:** câu của bạn có trả lời được "bao nhiêu?", "cái nào?", "ở đâu?" không?

<details>
<summary>🔑 Lời giải mẫu</summary>

1. "Chuyển danh sách lượt giữ sang min-heap: kiểm tra hết hạn từ O(n) xuống O(1) khi không có lượt nào hết hạn (SEAT-03)." Nếu có đo thì thêm số đo và điều kiện đo.
2. "Cần JDK 25 trở lên; JDK cũ hơn bị Maven Enforcer chặn ở bước validate."
3. "Thêm 3 test biên cho `SeatCode.parse`: `A0`, `A100`, `Z99`."

Để ý: viết được câu cụ thể đòi hỏi bạn **biết** cụ thể. Nếu không viết được, đó là dấu hiệu bạn chưa nắm việc mình đã làm.

</details>

### Bài 2: Viết lại một phần README (30 phút)

Viết lại phần "Cài đặt" kém ở mục 5.2 **mà không nhìn** mục 5.3. Sau đó so sánh với README thật.

**Kết quả mong đợi:** bản của bạn có (a) phiên bản JDK, (b) câu "không cần cài Maven", (c) lệnh build chính xác, (d) lệnh chạy CLI không dùng `java -jar`, (e) lệnh bật hook kèm mục đích, (f) ghi chú cho Windows.

### Bài 3: Viết lại mô tả PR (20 phút)

PR sau thêm lệnh `seat map` (SEAT-02). Viết lại tiêu đề và thân PR theo template của repo.

```
Tiêu đề: Seat map
Thân: làm xong seat map, in ra màn hình được rồi, có test.
```

<details>
<summary>💡 Gợi ý</summary>

- Tiêu đề: Conventional Commits, scope phù hợp (`cli` hoặc `seat`), thể mệnh lệnh tiếng Anh, không viết hoa chữ đầu.
- Thân: Story + `Closes #`, thay đổi gì (lệnh, định dạng in), quyết định đáng nói (ký hiệu `.`/`H`/`X` lấy từ glossary; in ở tầng `cli`, không ở `domain`), cách kiểm tra kèm ví dụ đầu ra.

</details>

<details>
<summary>🔑 Lời giải mẫu (một trong nhiều cách đúng)</summary>

```markdown
Tiêu đề: feat(cli): add seat map command

## Story
Story: SEAT-02
Closes #<số issue>

## Thay đổi gì và vì sao
Thêm lệnh `seat map <eventId>` in lưới ghế, ký hiệu theo glossary:
`.` trống, `H` đang giữ, `X` đã bán; có số cột và chữ hàng ở viền.

Việc định dạng nằm ở `cli`; `domain` chỉ cung cấp trạng thái từng ghế,
đúng quy tắc phụ thuộc `cli → application → domain`.

## Cách kiểm tra
./mvnw verify
Ví dụ đầu ra với sự kiện 2 hàng × 6 cột, đã giữ B2–B3 và bán A3–A4:

        1 2 3 4 5 6
    A   . . X X . .
    B   . H H . . .

Test: sơ đồ toàn ghế trống, sơ đồ có đủ ba trạng thái, sơ đồ 26 hàng (tới hàng Z).
```

Điểm chính: reviewer biết **lệnh mới là gì**, **đầu ra trông thế nào**, **logic nằm ở lớp nào**, và **chạy gì để kiểm tra**.

</details>

### Bài 4: Dàn ý ADR-0002 cho DOM-05 (45 phút)

DOM-05 yêu cầu "ghi lại ở ADR-0002: lý do tách lớp". Viết **dàn ý** (chưa cần câu văn hoàn chỉnh) theo template `docs/adr/0000-template.md`: bối cảnh có ít nhất 2 ràng buộc cụ thể, ít nhất 3 phương án mỗi cái có ưu/nhược, quyết định, hệ quả có cả (+) và (−), điều kiện xem lại.

**Tự đối chiếu bằng checklist:**
- [ ] Bối cảnh nhắc tới điều có thật trong repo (M3 sẽ thêm REST, `domain` hiện không import gì).
- [ ] Có phương án "không tách" (một package) với ưu điểm thật của nó.
- [ ] Hệ quả (−) nêu được cái giá cụ thể (thêm interface, thêm file, code nối dây ở `TicketHubApp`).
- [ ] Điều kiện xem lại là điều **quan sát được**.

<details>
<summary>🔑 Dàn ý tham khảo (chỉ mở sau khi tự làm)</summary>

- **Bối cảnh:** logic nghiệp vụ (giữ ghế, xác nhận) không nên phụ thuộc vào cách nhập lệnh và in kết quả; M3 sẽ thêm REST API và muốn dùng lại nguyên domain; test use case không nên phải dựng CLI; M0 chưa dùng framework DI.
- **Phương án:** (1) một package chung: ít file nhất, nhưng logic và I/O trộn lẫn, khó test, M3 phải tách lại. (2) ba lớp `cli → application → domain`, DI bằng tay: test use case không cần CLI, thêm REST chỉ thêm adapter; tốn thêm vài interface. (3) hexagonal đầy đủ với port cho mọi thứ: linh hoạt nhất nhưng quá nhiều lớp trừu tượng cho một CLI chạy trong bộ nhớ.
- **Quyết định:** (2); port chỉ tạo khi có nhu cầu thật (repository, clock).
- **Hệ quả:** (+) domain thuần Java dùng lại ở M3; (+) test nhanh; (−) thêm interface và code nối dây trong `TicketHubApp`; (−) phải giữ kỷ luật không import ngược.
- **Xem lại khi:** sang M3 dùng Spring (DI bằng container thay cho tay), hoặc thấy một port chỉ có đúng một cài đặt mà không test nào dùng bản giả.

</details>

### Bài 5: Phép thử clone sạch (30 phút)

Clone TicketHub vào một thư mục mới. Làm theo `README.md` **từng chữ**, ghi lại mỗi chỗ bạn phải dùng kiến thức ngoài README. Viết kết quả thành danh sách "đề xuất cho DOC-01".

**Kết quả mong đợi:** ít nhất 2 đề xuất cụ thể, mỗi đề xuất có dạng *"Ở mục X, người mới sẽ vấp Y; đề xuất thêm Z"*.

---

## 11. Áp dụng vào TicketHub

### 11.1. DOC-01: README hoàn chỉnh

**Quyết định 1: README phục vụ ai trước?** Người mới clone (chạy được trong 5 phút) và người lướt qua (nhà tuyển dụng). Vì vậy thứ tự: giới thiệu và trạng thái → yêu cầu → bắt đầu → ví dụ một phiên làm việc → lệnh → cấu trúc → link sâu hơn.

**Quyết định 2: cái gì ở README, cái gì tách ra?** README hiện có mục "Quy trình làm việc" (5 bước). Khi làm DOC-02, có hai lựa chọn:

| Phương án | Ưu | Nhược |
|---|---|---|
| Giữ trong README | Một chỗ để đọc | README dài dần; người chỉ muốn chạy thử phải lướt qua |
| Chuyển sang CONTRIBUTING, README chỉ giữ một câu + link | Mỗi tài liệu một người đọc; GitHub hiện link tới CONTRIBUTING khi người khác mở issue hoặc PR | Thêm một file phải giữ đồng bộ |

Gợi ý: chuyển chi tiết sang CONTRIBUTING, giữ ở README một dòng "Muốn đóng góp? Đọc CONTRIBUTING.md". Ghi lựa chọn của bạn và lý do vào mô tả PR.

**Quyết định 3: ví dụ trong README lấy từ đâu?** Chạy thật rồi dán đầu ra thật, không gõ tay. Đầu ra gõ tay rất dễ lệch với chương trình.

**Kiểm tra trước khi mở PR DOC-01:** làm phép thử clone sạch (Bài 5) trên chính nhánh của bạn.

### 11.2. DOC-02: CONTRIBUTING.md

Acceptance criteria: quy ước nhánh, commit, PR, Definition of Done. Đừng chép nguyên ADR-0001: CONTRIBUTING là **how-to** (làm thế nào), ADR là **explanation** (vì sao). CONTRIBUTING nên ngắn, theo thứ tự công việc (chọn story → tạo nhánh → commit → verify → mở PR → merge), và link sang ADR cho ai muốn biết lý do.

### 11.3. Checklist áp dụng cho mọi PR từ nay

- [ ] Tiêu đề theo Conventional Commits, đọc như một dòng changelog.
- [ ] "Thay đổi gì và vì sao" có ít nhất một câu "vì sao".
- [ ] "Cách kiểm tra" có lệnh và kết quả mong đợi.
- [ ] Nếu đổi cách chạy hoặc lệnh: README đã sửa trong cùng PR.
- [ ] Nếu có quyết định khó đảo ngược: link ADR.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| README chỉ có tên dự án | Người mới không chạy được, bỏ đi | Năm câu hỏi ở mục 5.1 |
| Viết cho chính mình ("chạy như bình thường") | Người đọc không có ngữ cảnh trong đầu bạn | Bốn câu hỏi về người đọc (mục 2) |
| Trộn hướng dẫn, tra cứu và giải thích trong một trang | Ai đọc cũng phải lội qua phần không cần | Tách theo Diátaxis, link qua lại |
| Tài liệu ở wiki xa code | Lệch với code sau vài tháng | Trong repo, sửa cùng PR |
| Sửa nội dung ADR cũ cho khớp hiện tại | Mất lịch sử tư duy | Viết ADR mới, đánh dấu ADR cũ "Thay thế bởi" |
| Design doc viết sau khi code xong | Mất cơ hội nhận phản hồi khi còn rẻ | Viết trước, xin review |
| Mô tả PR "fix bug, đã test" | Reviewer không biết kiểm tra gì | Thay đổi gì, vì sao, cách kiểm tra, phương án khác |
| Postmortem đi tìm người có lỗi | Mọi người giấu thông tin, sự cố lặp lại | Blameless: tìm lỗ hổng của quy trình |
| Lệnh trong tài liệu không chạy được (gõ tay, sai cờ) | Người đọc mất niềm tin | Chạy thật rồi mới dán |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> ADR khác design doc thế nào? Khi nào viết cái nào?</summary>

Design doc viết **trước** một thay đổi lớn, để thảo luận và nhận phản hồi: thiết kế đề xuất, các phương án, rủi ro, kế hoạch. ADR ghi **một quyết định đã chốt**, ngắn (1–2 trang), và đóng băng: muốn đổi thì viết ADR mới thay thế. Một design doc lớn có thể sinh ra vài ADR. Ví dụ ở TicketHub: chuyển giữ ghế sang Redis ở M3 cần design doc; chọn chiến lược khóa ở CONC-02 là một ADR.

</details>

<details>
<summary><b>Q2.</b> Làm sao giữ tài liệu không bị lỗi thời?</summary>

Bốn việc: (1) để tài liệu trong repo, đi qua PR như code; (2) đưa "cập nhật tài liệu" vào Definition of Done và checklist PR, để reviewer hỏi; (3) sinh tài liệu từ code khi được (`--help`, Javadoc, OpenAPI); (4) định kỳ làm phép thử clone sạch, hoặc nhờ người mới onboard theo tài liệu và ghi lại chỗ vấp. Và xóa tài liệu sai thay vì để đó.

</details>

<details>
<summary><b>Q3.</b> "Blameless postmortem" là gì? Không đổ lỗi thì ai chịu trách nhiệm?</summary>

Blameless nghĩa là phân tích sự cố tập trung vào **hệ thống và quy trình** đã cho phép lỗi xảy ra, không quy lỗi cá nhân. Lý do: con người luôn mắc lỗi; nếu một lỗi của một người đủ để gây sự cố thì hệ thống đang thiếu lớp bảo vệ (test, review, cảnh báo). Trách nhiệm vẫn có, ở dạng **action item có người làm và có hạn**, nhằm vá lỗ hổng đó. Nếu mọi người sợ bị phạt, họ sẽ giấu thông tin và tổ chức không học được gì.

</details>

<details>
<summary><b>Q4.</b> Kể về một tài liệu bạn đã viết giúp ích cho người khác.</summary>

Trả lời theo cấu trúc STAR (Situation, Task, Action, Result; xem [G10.02](02-giao-tiep.md)). Ví dụ từ TicketHub: "Repo cần quy ước nhánh và commit (tình huống). Tôi phải chọn và ghi lại quy trình (nhiệm vụ). Tôi viết ADR-0001 so sánh GitFlow, trunk-based thuần và GitHub Flow, ghi ràng buộc thật của repo và điều kiện xem lại, rồi tự động hóa bằng Git hook và workflow kiểm tra tiêu đề PR (hành động). Kết quả: tiêu đề PR, tức commit trên `main`, được kiểm tra tự động, đủ để tự sinh CHANGELOG ở DOC-04." Điểm mấu chốt là có **kết quả kiểm chứng được**.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt

- Tài liệu tốt trả lời **đúng câu hỏi** của **đúng người đọc**, ở **đúng chỗ** họ tìm, và **còn đúng** với code.
- Trước khi viết: ai đọc, đã biết gì, đến để làm gì, đọc trong hoàn cảnh nào.
- Diátaxis: tutorial, how-to, reference, explanation. Đừng trộn.
- README, CONTRIBUTING, runbook là tài liệu **sống**; ADR, postmortem, commit message **đóng băng**.
- Viết rõ: kết luận trước, cụ thể, một khái niệm một từ, lệnh chép-dán được kèm kết quả mong đợi, viết "vì sao".
- Mô tả PR phục vụ reviewer hôm nay và người đọc `git log` sáu tháng sau.
- Design doc **trước** thay đổi lớn; phần giá trị nhất là "không phải mục tiêu" và "phương án đã cân nhắc".

### 14.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Bốn câu hỏi về người đọc? | Ai, đã biết gì, đến để làm gì, đọc trong hoàn cảnh nào |
| Bốn loại tài liệu của Diátaxis? | Tutorial, how-to, reference, explanation |
| Muốn đổi một quyết định trong ADR cũ thì làm gì? | Viết ADR mới, đánh dấu ADR cũ "Thay thế bởi" |
| Vì sao tiêu đề PR quan trọng ở TicketHub? | Squash merge: tiêu đề PR thành commit trên `main` |
| BLUF là gì? | Kết luận lên đầu |
| Phần giá trị nhất của design doc? | Không phải mục tiêu; phương án đã cân nhắc |
| Blameless postmortem hỏi câu gì? | Hệ thống, quy trình đã cho phép lỗi xảy ra thế nào |
| Phép thử clone sạch? | Làm theo README từng chữ trên bản clone mới, ghi lại chỗ phải "tự biết" |

### 14.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn mới học lập trình: **"Vì sao code đã sạch rồi mà vẫn cần ADR?"** Nếu bạn nêu được ít nhất một điều cụ thể trong ADR-0001 mà không file code nào nói được, bạn đã hiểu.

## Đọc thêm

- diataxis.fr: khung Diátaxis, đọc phần giới thiệu bốn loại tài liệu.
- Google, *Technical Writing One* và *Technical Writing Two* (developers.google.com/tech-writing): khóa học miễn phí, ngắn, nhiều bài tập.
- Google Engineering Practices, "Writing good CL descriptions" (google.github.io/eng-practices): cách viết mô tả thay đổi.
- Michael Nygard, "Documenting Architecture Decisions" (2011): bài viết gốc giới thiệu ADR.
- *Site Reliability Engineering* (Google, O'Reilly 2016), chương 15 "Postmortem Culture: Learning from Failure" (đọc miễn phí tại sre.google/books).
- *Docs for Developers* (Bhatti và cộng sự, Apress 2021): quy trình viết tài liệu cho lập trình viên từ đầu đến cuối.
