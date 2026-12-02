# Bài 0.1 — Bức tranh tổng: phần mềm được làm ra thế nào

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 45–60 phút · Luyện tập 45 phút (chạy lệnh trên repo) |
| **Cần biết trước** | [Bài 0.0 Cách học](00-cach-hoc.md) |
| **Dùng cho** | Định hướng cho cả M0; đọc lại ở đầu mỗi mốc M1–M9 |
| **Roadmap** | [SWE Roadmap](../../SWE-Roadmap.md), mục 1 "SWE khác Dev ở đâu?" và mục 4 "Project xuyên suốt: TicketHub" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** khác biệt giữa developer và software engineer bằng ba trục *thời gian, quy mô, con người*, mỗi trục có một ví dụ trong TicketHub.
2. **Kể tên** sáu hoạt động của vòng đời phần mềm (SDLC) và **chỉ ra** mỗi hoạt động đã để lại file nào trong repo.
3. **Lần theo** một thay đổi đi từ thẻ trên board tới commit trên `main`, nói được ở mỗi bước công cụ nào kiểm tra điều gì.
4. **Tự kiểm chứng** TicketHub đang ở đâu bằng `git log`, danh sách issue và số test, thay vì đoán.
5. **Giải thích** vì sao M0 làm ứng dụng dòng lệnh chạy trong bộ nhớ, và mỗi mốc M1–M9 thêm "lớp" gì.
6. **Định vị** một chủ đề bất kỳ trong roadmap vào đúng hoạt động SDLC và đúng mốc.

## Bản đồ bài học

```
 1. Một tính năng nhỏ, cả một hệ thống ──► 2. Developer và SWE ──► 3. Vòng đời SDLC
                                                                        │
 6. TicketHub đang ở đâu ◄── 5. Từ M0 đến M9 ◄── 4. Hành trình một thay đổi ◄┘
       │
       ▼
 7. Bản đồ kiến thức ──► 8. Luyện tập ──► 9. Áp dụng ──► 10–12. Sai lầm, phỏng vấn, ôn tập
```

---

## 1. Bài toán: một tính năng nhỏ, cả một hệ thống

### 1.1. Tình huống

Yêu cầu: *"Khách giữ được ghế A1 của Rock Night."*

Cách ngây thơ: viết một method. Thật ra method đó **đã có** trong repo, ở [`Seat.java`](../../../src/main/java/io/tickethub/domain/Seat.java):

```java
public void hold() {
  if (status != AVAILABLE) {
    throw new SeatNotAvailableException(code, status);
  }
  status = HELD;
}
```

Bốn dòng logic. Vậy là xong?

### 1.2. Vì sao chưa xong

Hãy hỏi tiếp vài câu mà bốn dòng trên chưa trả lời:

- **Ai quyết định** giữ bao lâu? 10 phút hay 15 phút? Quá hạn thì sao? (yêu cầu)
- Giữ **ba ghế cùng lúc** mà một ghế đã bán thì giữ hai ghế còn lại hay không giữ ghế nào? (yêu cầu, thiết kế)
- **100 người** bấm giữ A1 trong cùng một mili giây thì có bao nhiêu người thành công? (thiết kế, concurrency)
- Làm sao **chắc** nó đúng, và vẫn đúng sau khi ai đó sửa code tháng sau? (kiểm thử)
- Code nằm trên máy bạn. Làm sao nó tới tay **khách thật**? (triển khai)
- Tối mở bán, hệ thống chậm. Bạn **biết** bằng cách nào, trước khi khách phàn nàn? (vận hành)

Đếm thử trong repo hiện tại (commit `e0c5868` trên `main`) xem quanh bốn dòng đó có những gì:

```
                         Logic giữ ghế: 4 dòng
         ─────────────────────────────────────────────────  ← mặt nước
          Code Java chính (src/main):         534 dòng
          Test (src/test):                    513 dòng
          Tài liệu, template (docs/, README,
            .github/):                      1.760 dòng
          Build, lint, hook, script
            (pom.xml, checkstyle, hook):     ~380 dòng
```

Lượng test gần bằng lượng code. Lượng tài liệu nhiều gấp ba lượng code. Đó **không** phải làm màu: mỗi dòng trong đó trả lời một trong các câu hỏi ở trên. Tài liệu nhiều như vậy một phần vì đây là project học (backlog, roadmap), nhưng ngay cả ở công ty, phần "dưới mặt nước" luôn lớn hơn phần code tính năng.

> 💬 **Nói thật:** với một bài tập lập trình, bốn dòng là đủ. Với phần mềm có người dùng thật, chạy nhiều năm, nhiều người cùng sửa, thì không. Khoảng cách giữa hai thứ đó chính là thứ bộ bài học này dạy.

---

## 2. Developer và Software Engineer

### 2.1. Ví dụ đời thường

**Thợ xây** giỏi xây được bức tường thẳng, đẹp. **Kỹ sư xây dựng** phải nghĩ thêm: móng chịu được mấy tầng? Động đất thì sao? Mười năm sau sửa ống nước có phải đục tường không? Bản vẽ có đủ rõ để đội khác thi công tiếp không?

Cả hai đều cần tay nghề. Khác nhau ở **phạm vi câu hỏi**.

### 2.2. Định nghĩa

Cuốn *Software Engineering at Google* (chương 1) có một câu rất gọn: **software engineering là lập trình được tích lũy theo thời gian** (*programming integrated over time*). Roadmap của bạn viết theo cách khác: **SWE = lập trình + thời gian + quy mô + con người**.

| | Developer | Software Engineer |
|---|---|---|
| Câu hỏi chính | "Làm sao cho nó chạy?" | "Vì sao chọn cách này? Đánh đổi là gì? Một năm nữa ai sửa được?" |
| Sản phẩm | Code | Code + yêu cầu + thiết kế + test + quy trình + tài liệu + vận hành |
| Phạm vi | Một tính năng | Cả vòng đời phần mềm |

### 2.3. Ba trục, ba ví dụ có thật trong TicketHub

**Thời gian.** `Money` chuẩn hóa số chữ số thập phân theo đơn vị tiền, để `10.5 USD` và `10.50 USD` bằng nhau ([`Money.java`](../../../src/main/java/io/tickethub/domain/Money.java)). Nếu không, `BigDecimal.equals` coi chúng là khác nhau. Lỗi kiểu này không lộ ra hôm nay; nó lộ ra sáu tháng sau, khi một người khác so sánh hai tổng tiền và không hiểu vì sao "bằng nhau mà lại khác". Javadoc của `Money` ghi lại lý do, để người đó khỏi phải đoán.

**Quy mô.** Ở M0, sơ đồ ghế có vài trăm ghế và một người dùng. Ở M8 (flash sale), hàng nghìn người tranh cùng một sân. Story CONC-01 tồn tại để bạn tận mắt thấy `hold()` ở trên **bán trùng ghế** khi nhiều thread chạy cùng lúc, dù từng dòng của nó đều "đúng".

**Con người.** [`glossary.md`](../../glossary.md) quy định dùng từ **hold** chứ không dùng *lock* hay *reserve*, vì "lock" là khái niệm kỹ thuật của concurrency, dễ nhầm. Đây là quy ước để nhiều người (và chính bạn sau này) nói cùng một ngôn ngữ. PR template, Conventional Commits, ADR cũng phục vụ trục này.

> ✅ **Tự kiểm tra 2:** Xếp mỗi thứ sau vào một trục (thời gian, quy mô, con người): (a) ADR-0001; (b) CONC-02 khóa theo từng ghế; (c) test `matrixCoversEveryStatusAndAction`.
> <details><summary>Đáp án</summary>(a) Con người và thời gian: ghi lại <b>vì sao</b> chọn trunk-based để người sau (hoặc bạn sau này) khỏi tranh luận lại. (b) Quy mô: chỉ cần khi nhiều người dùng đồng thời. (c) Thời gian: nếu sau này ai thêm trạng thái hoặc hành động mới mà quên khai báo kết quả, test sẽ đỏ. Nó bảo vệ code khỏi những thay đổi trong tương lai.</details>

---

## 3. Vòng đời phát triển phần mềm (SDLC)

### 3.1. Sáu hoạt động

Mọi phần mềm, dù làm theo quy trình nào, đều đi qua sáu hoạt động sau. **SDLC** là viết tắt của *Software Development Life Cycle*.

```
 Yêu cầu ──► Thiết kế ──► Lập trình ──► Kiểm thử ──► Triển khai ──► Vận hành, bảo trì
    ▲                                                                      │
    └──────────────────── phản hồi từ người dùng, sự cố ───────────────────┘
```

| Hoạt động | Câu hỏi chính | Trong TicketHub đã có | Sẽ có | Giai đoạn roadmap |
|---|---|---|---|---|
| **Yêu cầu** | Làm **cái gì**, cho ai, để làm gì? | Backlog M0 với acceptance criteria; `glossary.md` | PRD/SRS (M1) | GĐ2 |
| **Thiết kế** | Làm **thế nào** cho đúng và bền? | `class-diagram-m0.md`, ADR-0001 | C4, ERD, ADR-0002, 0003 (M2) | GĐ3 |
| **Lập trình** | Viết code đúng thiết kế, dễ đọc | `SeatCode`, `Money`, `Seat`, các exception | Mọi story SEAT | GĐ0, GĐ1, GĐ4 |
| **Kiểm thử** | Làm sao **biết chắc** nó đúng? | 75 test, JaCoCo coverage, CI | Integration test, load test (M4, M8) | GĐ5 |
| **Triển khai** | Đưa tới người dùng thế nào cho an toàn? | Chưa có (M0 chỉ chạy trên máy) | Docker, CD, staging (M5) | GĐ6 |
| **Vận hành** | Đang chạy có ổn không? Hỏng thì sao? | Chưa có | Log, metrics, SLO, runbook (M6) | GĐ7 |
| *Xuyên suốt* | Bảo mật, mở rộng, làm việc nhóm | Ruleset, PR template | M7, M8, M9 | GĐ8, GĐ9, GĐ10 |

### 3.2. Hoạt động khác với quy trình

Đây là chỗ hay nhầm. Sáu hoạt động trên là **việc phải làm**. **Quy trình** (process model) là cách **sắp xếp** các việc đó theo thời gian:

```
Waterfall (làm từng hoạt động một lần cho cả hệ thống):

  Yêu cầu ████████
  Thiết kế         ████████
  Lập trình                ████████████
  Kiểm thử                             ██████
  Triển khai                                 ██     ← người dùng thấy sản phẩm ở đây

Lặp (Agile/Scrum: mỗi sprint làm đủ sáu hoạt động cho một lát nhỏ):

  Sprint 1  [Y|T|L|K]  Sprint 2  [Y|T|L|K]  Sprint 3  [Y|T|L|K]  ...
            ↑ có thứ chạy được     ↑ chạy được thêm        ↑ thêm nữa
```

TicketHub làm theo kiểu lặp: M0 chia thành 4 sprint 2 tuần, mỗi story có acceptance criteria (yêu cầu), được thiết kế trong PR hoặc ADR, có code, có test, có CI. Chỉ có "triển khai" và "vận hành" là chưa làm ở M0, vì chưa có nơi nào để triển khai. Chi tiết các mô hình (Waterfall, V-Model, Agile) ở [G2.01](../gd2-quy-trinh/01-sdlc.md).

> 💬 **Nói thật:** Waterfall không phải là "sai". Nó hợp khi yêu cầu cố định và đổi rất đắt (phần mềm cho thiết bị y tế, hệ thống điều khiển). Phần mềm bán vé thì yêu cầu thay đổi liên tục theo phản hồi, nên làm lặp rẻ hơn.

---

## 4. Bên trong: hành trình của một thay đổi trong TicketHub

Phần này đi từng bước, xem một thay đổi đi qua những "cổng" nào trước khi vào `main`. Ví dụ: bạn làm SEAT-03. Mọi chi tiết dưới đây đều lấy từ cấu hình thật của repo ([README](../../../README.md), [ADR-0001](../../adr/0001-branching-strategy.md), `.githooks/`, `.github/workflows/`, ruleset `protect-main` trên GitHub).

### 4.1. Bảy bước

**Bước 1: chọn việc.** Trên [Project board](https://github.com/users/hungle123-dev/projects/3), kéo thẻ SEAT-03 (issue #17) từ *Ready* sang *In Progress*.

**Bước 2: tạo nhánh.**

```bash
git switch main && git pull
git switch -c feat/SEAT-03-hold-seat-ttl
```

**Bước 3: commit.** Bạn gõ `git commit -m "Added hold feature."`. Hook `.githooks/commit-msg` chạy `scripts/check-commit-msg.sh` và **chặn** commit:

```
✗ Commit message không đúng Conventional Commits: sai định dạng
```

Script kiểm tra dòng đầu bằng một biểu thức chính quy: phải có `type` hợp lệ, `scope` (nếu có) chữ thường, mô tả không viết hoa chữ đầu, không có dấu chấm cuối, tối đa 72 ký tự. Bạn sửa thành `feat(seat): add seat hold with TTL` và commit thành công.

**Bước 4: push.** Hook `.githooks/pre-push` kiểm tra tên nhánh theo mẫu `<type>/<STORY-ID>-<mô-tả>`. Nhánh `feat/SEAT-03-hold-seat-ttl` qua; nhánh tên `feature/seat-hold` sẽ bị chặn.

**Bước 5: mở PR.** GitHub điền sẵn [PR template](../../../.github/pull_request_template.md). Bạn ghi `Story: SEAT-03`, `Closes #17`, mục "Thuật toán & độ phức tạp" (bắt buộc với story SEAT), và tick checklist tự review. Ngay khi PR mở, hai workflow chạy:

- `ci.yml`, job **"Build & verify (JDK 25)"**: chạy `./mvnw verify`.
- `pr-title.yml`: kiểm tra tiêu đề PR bằng chính script ở bước 3.

**Bước 6: cổng của ruleset.** Ruleset `protect-main` trên GitHub chỉ cho merge khi đủ điều kiện. Cấu hình thật (đọc bằng `gh api`):

| Luật | Ý nghĩa |
|---|---|
| `pull_request`, `required_approving_review_count: 0` | Bắt buộc qua PR. Không cần ai duyệt, vì project một người (GitHub không cho tự duyệt PR của mình) |
| `required_review_thread_resolution: true` | Mọi luồng bình luận review phải được đánh dấu đã giải quyết |
| `required_status_checks`: "Build & verify (JDK 25)", `strict: true` | CI phải xanh, **và** nhánh phải cập nhật với `main` mới nhất |
| `required_linear_history`, `non_fast_forward`, `deletion` | Lịch sử thẳng; cấm force-push và xóa `main` |

**Bước 7: squash merge.** Repo chỉ bật squash và rebase merge, tiêu đề commit lấy từ tiêu đề PR. Toàn bộ commit trên nhánh gộp thành **một** commit trên `main`: `feat(seat): add seat hold with TTL (#NN)`. Nhờ dòng `Closes #17`, issue tự đóng, thẻ tự sang *Done*, và nhánh tự bị xóa.

### 4.2. Trạng thái sau mỗi bước

| Sau bước | Code đang ở đâu | Đã được kiểm tra gì | Ai/cái gì kiểm tra |
|---|---|---|---|
| 2 | Nhánh trên máy bạn | Chưa gì | |
| 3 | Commit trên máy bạn | Định dạng commit message | Hook `commit-msg` |
| 4 | Nhánh trên GitHub | Tên nhánh | Hook `pre-push` |
| 5 | PR mở | Compile, 75+ test, coverage, format, lint, tiêu đề PR | GitHub Actions |
| 6 | PR sẵn sàng merge | CI xanh, nhánh mới nhất, mọi luồng review đã giải quyết | Ruleset `protect-main` |
| 7 | Một commit trên `main` | Không còn cổng nào nữa | |

Để ý cách các lớp bảo vệ chồng lên nhau: hook ở máy cá nhân có thể bị bỏ qua (người clone chưa chạy `git config core.hooksPath .githooks`), nên CI kiểm tra lại tiêu đề PR. Đây là ý "phòng thủ nhiều lớp" mà ADR-0001 ghi trong phần Hệ quả.

> 💬 **Nói thật:** đọc kỹ bảng ruleset sẽ thấy chỉ có job "Build & verify" là **bắt buộc**. Workflow `pr-title.yml` chạy nhưng không nằm trong danh sách status check bắt buộc, nên tiêu đề PR sai vẫn bấm merge được nếu bạn không để ý dấu ✗. Đây là chỗ có thể siết thêm (thêm check đó vào ruleset). Biết hệ thống của mình hở ở đâu cũng là một phần của nghề.

### 4.3. Bên trong `./mvnw verify`

Bước 5 chạy `./mvnw verify`. Maven đi qua các **phase** của lifecycle theo thứ tự, và mỗi plugin gắn vào một phase. Đây là thứ tự thật khi chạy trên repo:

```
enforcer:enforce        kiểm tra JDK ≥ 25, Maven ≥ 3.9           (validate)
jacoco:prepare-agent    gắn agent đo coverage vào JVM chạy test   (initialize)
compiler:compile        biên dịch src/main, warning = lỗi         (compile)
compiler:testCompile    biên dịch src/test                        (test-compile)
surefire:test           chạy test: "Tests run: 75, Failures: 0"   (test)
jar:jar                 đóng gói target/tickethub-0.1.0-SNAPSHOT.jar (package)
jacoco:report           sinh target/site/jacoco/index.html        (verify)
spotless:check          code đúng google-java-format chưa         (verify)
checkstyle:check        lint theo config/checkstyle/checkstyle.xml (verify)
```

Bất kỳ bước nào đỏ thì Maven dừng ngay và các bước sau không chạy. Vì vậy một lỗi format chỉ được báo **sau khi** toàn bộ test đã xanh. Chi tiết về lifecycle ở [G1.04 Maven](../gd1-cong-cu/04-maven.md), về CI ở [G1.05](../gd1-cong-cu/05-ci.md).

> ✅ **Tự kiểm tra 4:** (a) Commit message `feat(Seat): add hold` có qua hook không? (b) Bạn quên chạy `git config core.hooksPath .githooks` và đặt tiêu đề PR là `Add hold.` Cái gì sẽ bắt lỗi? Có chặn được merge không?
> <details><summary>Đáp án</summary>(a) Không. Scope phải là chữ thường (<code>seat</code>), script báo "sai định dạng". (b) Workflow <code>pr-title.yml</code> sẽ đỏ. Nhưng như mục 4.2 đã nói, check này không bắt buộc trong ruleset hiện tại, nên về kỹ thuật vẫn merge được; khi squash, tiêu đề sai đó sẽ thành commit trên <code>main</code>. Đó là lý do phải đọc kết quả CI chứ không chỉ nhìn nút Merge có sáng hay không.</details>

---

## 5. Từ M0 đến M9: mỗi mốc thêm một lớp

### 5.1. TicketHub khi hoàn chỉnh (M9)

```
 Người dùng (trình duyệt / app)
        │  HTTPS
        ▼
 ┌──────────────┐      ┌───────────────┐
 │ Load balancer│ ───► │ TicketHub API │ ──► PostgreSQL (sự kiện, booking)
 └──────────────┘      │ (Spring Boot) │ ──► Redis (giữ ghế có TTL)
                       └───────┬───────┘ ──► Hàng đợi ──► gửi email
                               │          ──► Payment service (tách ở M8)
                    log, metrics, tracing ──► Grafana
```

### 5.2. Hiện tại (M0)

```
 Bạn gõ lệnh trong terminal
        │
        ▼
 ┌────────────────────────────────────────────┐
 │ tickethub (một tiến trình Java)            │
 │   cli ──► application ──► domain           │
 │   dữ liệu nằm trong bộ nhớ, tắt là mất     │
 └────────────────────────────────────────────┘
```

### 5.3. Vì sao bắt đầu bằng CLI chạy trong bộ nhớ?

**Vấn đề:** phần khó nhất và dễ sai nhất của TicketHub là **luật nghiệp vụ**: giữ ghế tất cả hoặc không, không bao giờ bán một ghế hai lần, hết hạn thì trả ghế, xác nhận hai lần không tạo hai booking.

**Cách ngây thơ:** dựng ngay Spring Boot + PostgreSQL + giao diện web. Kết quả: tuần đầu bạn vật lộn với cấu hình database, CORS, Docker, và luật nghiệp vụ bị viết rải rác trong controller và câu SQL. Khi có lỗi bán trùng ghế, bạn không biết lỗi do luật sai, do transaction, hay do giao diện gửi hai lần.

**Giải pháp:** viết luật nghiệp vụ trước, bằng Java thuần, test kỹ, chạy qua một giao diện đơn giản nhất (dòng lệnh). [Backlog M0](../../TicketHub-M0-Backlog.md) (mục 0) ghi rõ: domain viết bằng Java thuần, không annotation Spring, sẽ **dùng lại nguyên vẹn** ở M3. Quy tắc phụ thuộc `cli → application → domain` đảm bảo điều đó: domain không biết gì về giao diện hay nơi lưu trữ.

**Cái giá:** chưa có người dùng thật, chưa có giao diện để khoe. Và có rủi ro thiết kế domain phải sửa khi gặp database thật (ví dụ chuyện khóa ở CONC-03 sẽ thành optimistic locking trong PostgreSQL ở M3). Rủi ro này chấp nhận được, vì sửa một domain có test kỹ rẻ hơn nhiều so với gỡ luật nghiệp vụ ra khỏi controller.

### 5.4. Bảng các mốc

| Mốc | Giai đoạn | Lớp thêm vào | Phần M0 còn dùng lại |
|---|---|---|---|
| **M0** | 0–1 | Lõi nghiệp vụ, CLI, repo chuẩn, DSA | |
| M1 | 2 | Yêu cầu bản web: PRD/SRS, NFR (ví dụ 1.000 request/giây khi mở bán) | Glossary, backlog |
| M2 | 3 | Kiến trúc modular monolith: C4, ERD, 3–5 ADR | Domain model, ADR-0001 |
| M3 | 4 | REST API, PostgreSQL, Redis TTL cho giữ ghế, locking | **Toàn bộ `domain`** |
| M4 | 5 | Integration test, test 100 người mua cùng một ghế | Unit test |
| M5 | 6 | Docker, CI/CD, staging trên cloud | `ci.yml` |
| M6 | 4 + 7 | Hàng đợi gửi email, log, metrics, tracing, SLO | |
| M7 | 8 | JWT/OAuth2, phân quyền, rate limit, webhook thanh toán | |
| M8 | 9 | Tách Payment service, Saga + Outbox, cache, load test flash sale | Luật giữ ghế, heap (so với Redis) |
| M9 | 10 | Gây lỗi có chủ đích, postmortem, portfolio | Mọi thứ |

---

## 6. TicketHub đang ở đâu (kiểm chứng, không đoán)

Một thói quen của kỹ sư: **trạng thái dự án lấy từ nguồn sự thật**, không lấy từ trí nhớ hay cảm giác. Dưới đây là số liệu tại thời điểm viết bài, kèm lệnh để bạn tự kiểm lại. Khi bạn đọc bài này, các con số có thể đã tăng.

### 6.1. Lịch sử `main`

```bash
git log --oneline main
```

```
e0c5868 test(domain): cover full seat transition matrix (#34)
5b45b3b feat(domain): add SeatCode, Money and Seat (#33)
0207d2c docs: add domain glossary and M0 domain model (#32)
0d5fcaf docs: add ADR-0001 branching strategy and commit checks (#31)
f5bde59 chore: add PR and issue templates (INF-05) (#2)
6a76a6a ci: run ./mvnw verify on GitHub Actions (INF-04) (#1)
98a46f6 chore: scaffold Maven project for TicketHub CLI (INF-01, INF-03)
```

Bảy commit, mỗi commit là một story (hoặc hai), đúng như ADR-0001 hứa: *"lịch sử `main` thẳng, mỗi dòng là một story"*. Vài chi tiết đáng để ý:

- Commit đầu tiên **không có** số PR ở cuối, nên nó không đi qua squash merge của một PR. Mọi commit sau đều có.
- Số PR nhảy từ `#2` lên `#31`. GitHub dùng **chung một dãy số** cho issue và PR; các số #3 đến #30 là 28 issue, mỗi story trong backlog một issue.
- Story ID không nằm trong mọi tiêu đề; muốn biết `#33` là story nào thì mở PR đó. Thân PR #33 ghi `Story: DOM-02`, `Closes #11`.

### 6.2. Story đã xong

```bash
gh issue list --state closed
```

| Story | SP | Commit trên `main` |
|---|---|---|
| INF-01 Khởi tạo repository | 1 | `98a46f6` |
| INF-02 Branching strategy, quy ước commit | 2 | `0d5fcaf` (#31) |
| INF-03 Build, lint, format, test | 3 | `98a46f6` |
| INF-04 CI với GitHub Actions | 3 | `6a76a6a` (#1) |
| INF-05 Template PR, issue | 2 | `f5bde59` (#2) |
| INF-06 Board GitHub Projects | 1 | Không có commit; làm trên giao diện GitHub |
| DOM-01 Thuật ngữ, class diagram | 2 | `0207d2c` (#32) |
| DOM-02 Entity và value object | 3 | `5b45b3b` (#33) |
| DOM-03 Máy trạng thái của ghế | 3 | `e0c5868` (#34) |

**9 trên 28 story, 20 trên 79 SP.** Toàn bộ mục tiêu Sprint 1 (INF-01..05, DOM-01, DOM-02) đã xong, cộng thêm INF-06 (kế hoạch ở Sprint 4) và DOM-03 (Sprint 2). Sprint 2 còn DOM-05, SEAT-01, SEAT-02, SEAT-03, SEAT-04, tổng 16 SP.

### 6.3. Code và test

```bash
./mvnw test
```

```
Tests run: 75, Failures: 0, Errors: 0, Skipped: 0
```

75 là số **lượt chạy** test, không phải số method. Đếm trong `src/test`: có **33** method `@Test` và **6** method `@ParameterizedTest`. Mỗi method parameterized chạy một lần cho mỗi bộ dữ liệu, tổng cộng 42 lượt (ví dụ `SeatTransitionTest.transition` chạy 12 lần, một lần cho mỗi ô của ma trận 3 trạng thái × 4 hành động). 33 + 42 = 75.

Có gì trong `src/main`:

| Package | Nội dung hiện tại |
|---|---|
| `domain` | `SeatCode`, `Money` (record), `Seat` (entity), `SeatStatus` (enum) |
| `domain.error` | `DomainException` và 3 lớp con: `InvalidInputException`, `SeatNotAvailableException`, `InvalidSeatTransitionException` |
| `application`, `application.port`, `infrastructure`, `cli` | Chỉ có `package-info.java`, chưa có code |
| gốc | `TicketHubApp`: điểm vào, chỉ có `--help`, `--version` |

Chạy CLI hôm nay (lệnh lấy từ README):

```
$ ./mvnw -q compile exec:java -Dexec.args="--help"
Usage: tickethub [-hV]
Mô phỏng sơ đồ ghế và đặt vé sự kiện.
  -h, --help      Show this help message and exit.
  -V, --version   Print version information and exit.
```

Kết luận thẳng thắn: **chưa có tính năng bán vé nào chạy được từ dòng lệnh.** Đã có mặt bằng (repo, quy trình, CI), ngôn ngữ chung (glossary) và những viên gạch đầu tiên của domain, có test kỹ. Tính năng đầu tiên người dùng thấy được sẽ đến từ SEAT-01 và SEAT-02, sau khi DOM-05 dựng xong khung `cli → application → domain`.

---

## 7. Bản đồ kiến thức: một chủ đề nằm ở đâu?

Khi gặp một chủ đề mới (trong roadmap, trong tin tuyển dụng, trong buổi phỏng vấn), hỏi ba câu: nó thuộc **hoạt động SDLC** nào? Thuộc **giai đoạn** nào của roadmap? TicketHub dùng nó ở **mốc** nào?

| Chủ đề | Hoạt động SDLC | Giai đoạn | Mốc | Bài |
|---|---|---|---|---|
| Heap | Lập trình | GĐ0 | M0 (SEAT-03) | [G0.09](../gd0-nen-tang/09-heap.md) |
| Acceptance criteria | Yêu cầu | GĐ2 | M0, M1 | [G2.03](../gd2-quy-trinh/03-yeu-cau.md) |
| ADR | Thiết kế | GĐ3 | M0 (đã có ADR-0001), M2 | [G3.10](../gd3-thiet-ke/10-adr-design-doc.md) |
| Redis TTL | Thiết kế, lập trình | GĐ4 | M3 | [G4.10](../gd4-backend/10-caching-redis.md) |
| Testcontainers | Kiểm thử | GĐ5 | M4 | [G5.03](../gd5-kiem-thu/03-integration-test.md) |
| Rollback, feature flag | Triển khai | GĐ6 | M5 | [G6.06](../gd6-devops/06-chien-luoc-deploy.md) |
| SLO, error budget | Vận hành | GĐ7 | M6 | [G7.04](../gd7-giam-sat/04-slo.md) |
| Threat modeling | Xuyên suốt (bảo mật) | GĐ8 | M7 | [G8.06](../gd8-bao-mat/06-threat-modeling.md) |

> ✅ **Tự kiểm tra 7:** Định vị "postmortem" và "Conventional Commits" theo ba câu hỏi trên.
> <details><summary>Đáp án</summary><b>Postmortem:</b> vận hành (sau sự cố), GĐ7 và GĐ10, mốc M6 và M9, bài G7.05. <b>Conventional Commits:</b> lập trình và làm việc nhóm (xuyên suốt), GĐ1, mốc M0 (đã áp dụng từ INF-02, có hook và CI kiểm tra), bài G1.03.</details>

---

## 8. Luyện tập

Các bài dưới đây chạy trên repo thật. Không sửa file nào; chỉ đọc và chạy lệnh.

### Bài 1: tự kiểm chứng trạng thái

Chạy các lệnh sau trong thư mục repo và ghi kết quả:

```bash
git log --oneline main | wc -l                  # số commit trên main
git grep -c "@Test" -- src/test                  # @Test theo từng file
./mvnw -q test                                   # hoặc ./mvnw test để thấy "Tests run"
```

**Kết quả mong đợi (tại commit `e0c5868`):** 7 commit; tổng `@Test` qua các file là 33 (4 + 12 + 3 + 12 + 2); `Tests run: 75`. Nếu số của bạn lớn hơn, nghĩa là đã có story mới merge. Hãy giải thích phần chênh lệch đến từ commit nào.

<details>
<summary>💡 Gợi ý</summary>

- `git grep -c "@Test"` đếm cả dòng `import org.junit.jupiter.api.Test`? Không: chuỗi `@Test` có ký tự `@`, còn dòng import thì không. Nhưng nó **có** đếm nhầm nếu trong comment có chữ `@Test`. Luôn nghi ngờ con số đầu tiên.
- Muốn biết commit nào thêm test: `git log --oneline --stat -- src/test`.

</details>

<details>
<summary>🔑 Lời giải và giải thích</summary>

Kết quả `git grep -c "@Test" -- src/test` tại `e0c5868`:

```
src/test/java/io/tickethub/TicketHubAppTest.java:4
src/test/java/io/tickethub/domain/MoneyTest.java:12
src/test/java/io/tickethub/domain/SeatCodeTest.java:3
src/test/java/io/tickethub/domain/SeatTest.java:12
src/test/java/io/tickethub/domain/SeatTransitionTest.java:2
```

Tổng 33. Phần còn lại (42 lượt) đến từ 6 method `@ParameterizedTest`: `MoneyTest.rejectsInvalidInput` (5 bộ dữ liệu), `SeatCodeTest.acceptsValidCodes` (5), `rejectsInvalidCodes` (13: `null`, chuỗi rỗng và 11 giá trị), `rejectsRowOutsideAtoZ` (4), `rejectsNumberOutside1To99` (3), `SeatTransitionTest.transition` (12). 5 + 5 + 13 + 4 + 3 + 12 = 42.

Bài học: "số test" là một con số mơ hồ. Khi viết trong PR hay CV, nói rõ bạn đếm cái gì.

</details>

### Bài 2: thử các cổng kiểm tra (không commit gì)

Script kiểm tra commit message nhận vào **một file**, nên bạn thử được mà không cần commit:

```bash
printf 'Added hold feature.\n' > /tmp/msg.txt
bash scripts/check-commit-msg.sh /tmp/msg.txt; echo "exit=$?"
```

Đoán trước kết quả (qua hay bị chặn, vì sao) cho từng message sau, rồi chạy để đối chiếu:

1. `Added hold feature.`
2. `feat(seat): add seat hold with TTL`
3. `feat(seat): Add seat hold`
4. `feat: add hold.`
5. `feat(Seat): add hold`

<details>
<summary>🔑 Lời giải</summary>

| # | Kết quả | Vì sao |
|---|---|---|
| 1 | Chặn (exit 1) | Không có `type:` ở đầu; còn viết hoa chữ đầu và có dấu chấm cuối |
| 2 | Qua (exit 0) | Đúng mẫu |
| 3 | Chặn | Mô tả viết hoa chữ đầu (`Add`) |
| 4 | Chặn | Có dấu chấm cuối |
| 5 | Chặn | Scope viết hoa (`Seat`) |

Cả 4 trường hợp bị chặn đều in cùng một dòng `✗ Commit message không đúng Conventional Commits: sai định dạng`, vì script chỉ có một biểu thức chính quy cho phần định dạng. Thông báo lỗi chung chung là một điểm có thể cải thiện; ghi nó vào backlog nếu bạn thấy phiền.

</details>

### Bài 3: một tính năng chạm vào những hoạt động nào?

Tính năng: **"Gửi email xác nhận khi đặt vé thành công."** Với mỗi hoạt động trong sáu hoạt động SDLC, viết một câu hỏi cụ thể mà tính năng này đặt ra, và mốc TicketHub sẽ trả lời câu hỏi đó.

<details>
<summary>🔑 Bài giải mẫu</summary>

| Hoạt động | Câu hỏi | Mốc |
|---|---|---|
| Yêu cầu | Email gồm những gì (mã vé, QR, giờ diễn)? Gửi trong bao lâu sau khi đặt? Hủy vé có gửi email không? | M1 |
| Thiết kế | Gửi ngay trong request đặt vé, hay đẩy vào hàng đợi rồi gửi sau? Nếu dịch vụ email chậm 10 giây thì khách có phải chờ không? | M2, M6 |
| Lập trình | Template email, gọi API của nhà cung cấp email, retry khi lỗi | M6 |
| Kiểm thử | Làm sao test mà không gửi email thật? Test thế nào để chắc mỗi booking chỉ gửi đúng một email? | M4, M6 |
| Triển khai | API key của dịch vụ email để ở đâu (không commit vào repo)? Môi trường staging gửi email tới đâu? | M5, M7 |
| Vận hành | Bao nhiêu email gửi lỗi mỗi giờ? Lỗi quá ngưỡng thì ai được báo? | M6 |

Để ý câu "chỉ gửi đúng một email": đây là bài toán **idempotency**, cùng họ với SEAT-04 (xác nhận hai lần không tạo hai booking). Một khái niệm học ở M0 quay lại ở M6 trong hình dạng khác.

</details>

### Bài 4: nếu Redis tắt

Nhìn sơ đồ ở mục 5.1. Giả sử ở M3, các lượt giữ ghế lưu trong Redis với TTL, và Redis đột ngột tắt. (a) Chức năng nào hỏng? (b) Có hai lựa chọn: *từ chối mọi lượt giữ mới* hoặc *vẫn cho giữ nhưng không có TTL*. Mỗi lựa chọn rủi ro gì?

<details>
<summary>🔑 Bài giải mẫu</summary>

(a) Giữ ghế mới và nhả ghế hết hạn. Xem sơ đồ, đặt vé đã xác nhận nằm ở PostgreSQL nên vẫn xem được.

(b) **Từ chối** (gọi là *fail closed*): an toàn về dữ liệu, không bao giờ bán trùng, nhưng không ai mua được vé trong lúc Redis tắt, mất doanh thu. **Vẫn cho giữ không TTL** (*fail open*): bán tiếp được, nhưng ghế giữ mà không xác nhận sẽ bị kẹt mãi, và nếu logic chống trùng cũng nằm ở Redis thì có thể bán trùng. Với hệ thống bán vé, bán trùng ghế tệ hơn nhiều so với vài phút không bán được, nên thường chọn fail closed. Không có câu trả lời đúng tuyệt đối; điều quan trọng là **quyết định có chủ đích và ghi vào ADR**, thay vì để hệ thống tự "chọn" bằng một exception không ai bắt. Chủ đề này ở [G9.04](../gd9-system-design/04-rate-limiting-resilience.md).

</details>

### Bài 5: định vị chủ đề

Định vị 4 chủ đề sau theo bảng ở mục 7 (hoạt động SDLC, giai đoạn, mốc): (a) sliding window; (b) story point; (c) JaCoCo; (d) JWT.

<details>
<summary>🔑 Lời giải</summary>

| Chủ đề | Hoạt động | Giai đoạn | Mốc |
|---|---|---|---|
| Sliding window | Lập trình | GĐ0 | M0 (SEAT-05) |
| Story point | Yêu cầu, lập kế hoạch (quy trình) | GĐ2 | M0 (mọi story đã có SP) |
| JaCoCo | Kiểm thử | GĐ5 | M0 (đã chạy trong `./mvnw verify`), M4 |
| JWT | Xuyên suốt (bảo mật) | GĐ8 | M7 |

</details>

---

## 9. Áp dụng vào TicketHub

Bài này không gắn với một story code, mà gắn với **thói quen**. Ba việc cụ thể:

1. **Đầu mỗi sprint**, làm lại mục 6 trong 10 phút: `git log --oneline main`, `gh issue list --state closed`, `./mvnw test`. So với kế hoạch sprint trong backlog. Lệch nhiều thì đó là đầu vào cho buổi sprint planning, không phải lý do để tự trách.
2. **Mỗi PR**, tự hỏi: PR này chạm vào những hoạt động SDLC nào? Một PR `feat` tốt thường chạm ít nhất ba: yêu cầu (acceptance criteria trong `Closes #`), lập trình, kiểm thử. Nếu có quyết định thiết kế đáng nhớ, thêm hoạt động thứ tư: ADR.
3. **Đầu mỗi mốc**, đọc lại mục 5 và cập nhật bảng theo dõi trong [SWE Roadmap](../../SWE-Roadmap.md) mục 6 (cột Bắt đầu, Kết thúc, Trạng thái). Việc này là một PR `docs:` nhỏ, đi qua đúng quy trình ở mục 4.

---

## 10. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Nghĩ "code chạy là xong" | Bỏ qua yêu cầu, test, vận hành; lỗi lộ ra sau, sửa đắt hơn | Kiểm tra theo sáu hoạt động SDLC |
| Nhầm hoạt động SDLC với quy trình (Waterfall, Scrum) | Agile vẫn có thiết kế và kiểm thử, chỉ làm theo lát nhỏ | Hoạt động là *việc*, quy trình là *cách sắp xếp việc* |
| Nhảy ngay vào Spring Boot, database ở tuần đầu | Luật nghiệp vụ bị trộn với hạ tầng, khó test, khó tìm lỗi | Domain thuần trước, hạ tầng sau (mục 5.3) |
| Báo cáo tiến độ theo cảm giác ("gần xong rồi") | Không kiểm chứng được | Lấy từ git log, issue, kết quả test (mục 6) |
| Viết "có 75 test" mà không nói đếm gì | 33 method hay 75 lượt chạy là hai con số khác nhau | Ghi rõ đơn vị đếm |
| Chỉ nhìn nút Merge sáng là merge | Check không bắt buộc (như tiêu đề PR) đỏ vẫn merge được | Đọc kết quả mọi check trước khi merge |
| Tắt hook vì "phiền" | Mất lớp bảo vệ sớm nhất, lỗi chỉ bị bắt ở CI | Sửa message cho đúng; hook chạy dưới 1 giây |

---

## 11. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> SDLC là gì? Các giai đoạn chính?</summary>

SDLC (Software Development Life Cycle) là tập các hoạt động để đưa phần mềm từ ý tưởng tới người dùng và duy trì nó: yêu cầu, thiết kế, lập trình, kiểm thử, triển khai, vận hành và bảo trì. Điểm ăn điểm là phân biệt **hoạt động** với **mô hình quy trình**: Waterfall làm mỗi hoạt động một lần theo thứ tự; Agile làm cả sáu hoạt động trong mỗi vòng lặp ngắn cho một lát tính năng nhỏ. Kết bằng ví dụ thật: "Trong project của mình, mỗi story có acceptance criteria, đi qua PR có mục thiết kế, có test, và CI chạy `./mvnw verify` trước khi merge."

</details>

<details>
<summary><b>Q2.</b> Theo bạn, developer và software engineer khác nhau ở đâu?</summary>

Tránh trả lời kiểu "SWE giỏi hơn". Trả lời theo **phạm vi câu hỏi**: developer tập trung làm tính năng chạy được; software engineer còn lo tính năng đó đúng, test được, sửa được sau nhiều năm, chạy được khi tải tăng, và người khác hiểu được. Dẫn câu "programming integrated over time" của *Software Engineering at Google*, rồi cho một ví dụ của bạn: ADR ghi lại lý do chọn branching strategy, hay test ma trận chuyển trạng thái tự đỏ khi ai đó thêm trạng thái mà quên khai báo.

</details>

<details>
<summary><b>Q3.</b> Kể từ lúc bạn commit tới lúc code vào nhánh chính, chuyện gì xảy ra trong project của bạn?</summary>

Đây là câu kiểm tra bạn có thật sự hiểu quy trình mình dùng không. Trả lời theo mục 4: hook kiểm tra commit message và tên nhánh ở máy cá nhân, CI chạy `./mvnw verify` (compile, test, coverage, format, lint) và kiểm tra tiêu đề PR, ruleset yêu cầu CI xanh, nhánh cập nhật với `main`, mọi luồng review đã giải quyết, rồi squash merge thành một commit theo Conventional Commits và tự đóng issue. Điểm cộng lớn: chỉ ra **chỗ hở** (tiêu đề PR không phải check bắt buộc) và cách bạn sẽ sửa.

</details>

<details>
<summary><b>Q4.</b> Vì sao project của bạn bắt đầu bằng ứng dụng dòng lệnh mà không làm web ngay?</summary>

Để tách luật nghiệp vụ (phần khó và dễ sai nhất) khỏi hạ tầng. Domain viết bằng Java thuần, không phụ thuộc framework, test nhanh và kỹ; sau đó ở mốc có REST API và database, domain được dùng lại nguyên vẹn và chỉ thêm lớp ngoài. Nói luôn cái giá: chưa có giao diện, và có thể phải chỉnh domain khi gặp ràng buộc của database thật. Kết bằng nguyên tắc: quy tắc phụ thuộc `cli → application → domain`.

</details>

---

## 12. Ôn tập

### 12.1. Tóm tắt (đọc lại sau 1 ngày)

- SWE = lập trình + thời gian + quy mô + con người. Phần "dưới mặt nước" (test, tài liệu, quy trình) lớn hơn phần code tính năng.
- Sáu hoạt động SDLC: yêu cầu, thiết kế, lập trình, kiểm thử, triển khai, vận hành. Quy trình (Waterfall, Agile) chỉ là cách sắp xếp chúng.
- Một thay đổi trong TicketHub đi qua: hook commit-msg → hook pre-push → CI `./mvnw verify` + kiểm tra tiêu đề PR → ruleset (CI xanh, nhánh mới nhất, luồng review đã giải quyết) → squash merge.
- M0 xây lõi nghiệp vụ bằng Java thuần qua CLI; M3 dùng lại nguyên vẹn domain đó.
- Tại `e0c5868`: 9/28 story, 20/79 SP, 75 lượt test (33 `@Test` + 42 lượt parameterized), chưa có lệnh bán vé nào.
- Trạng thái dự án lấy từ git, issue và test, không lấy từ cảm giác.

### 12.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Câu định nghĩa SWE trong *Software Engineering at Google*? | Lập trình được tích lũy theo thời gian (programming integrated over time) |
| Sáu hoạt động SDLC? | Yêu cầu, thiết kế, lập trình, kiểm thử, triển khai, vận hành |
| Hoạt động SDLC khác mô hình quy trình thế nào? | Hoạt động là việc phải làm; quy trình là cách sắp xếp các việc đó theo thời gian |
| Hook nào kiểm tra tên nhánh? | `.githooks/pre-push` |
| Check nào là bắt buộc trong ruleset `protect-main`? | Chỉ "Build & verify (JDK 25)" |
| `strict: true` trong required status checks nghĩa là gì? | Nhánh phải cập nhật với `main` mới nhất trước khi merge |
| Vì sao M0 dùng CLI chạy trong bộ nhớ? | Tách luật nghiệp vụ khỏi hạ tầng; domain thuần dùng lại ở M3 |
| 75 test gồm những gì? | 33 method `@Test` + 42 lượt chạy từ 6 method `@ParameterizedTest` |

### 12.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người bạn không làm phần mềm: **"Vì sao viết bốn dòng code giữ ghế thì nhanh, mà làm một tính năng giữ ghế dùng được thật lại mất cả tuần?"** Câu trả lời tốt nhắc được ít nhất bốn trong sáu hoạt động SDLC, mỗi cái kèm một câu hỏi cụ thể.

## Đọc thêm

- *Software Engineering at Google* (Winters, Manshreck, Wright), chương 1 "What Is Software Engineering?": thời gian, quy mô, đánh đổi.
- SWEBOK v4 (IEEE Computer Society): bản đồ chính thức các mảng kiến thức của nghề.
- [G2.01 SDLC: Waterfall, V-Model, Agile](../gd2-quy-trinh/01-sdlc.md) và [G2.02 Scrum và Kanban](../gd2-quy-trinh/02-scrum-kanban.md).
- [ADR-0001](../../adr/0001-branching-strategy.md): đọc kỹ phần "Các lựa chọn đã cân nhắc" và "Hệ quả".
- [Backlog M0](../../TicketHub-M0-Backlog.md), mục 0 (stack), mục 6 (kế hoạch sprint), mục 9 (checklist nghiệm thu M0).
