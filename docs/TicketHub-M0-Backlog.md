# 🎟️ TicketHub — Backlog Mốc M0

> **Mốc:** M0 — Nền móng (gắn với Giai đoạn 0 + 1 của SWE Roadmap)
> **Thời lượng:** 8 tuần = 4 sprint × 2 tuần (học DSA/CS song song)
> **Sản phẩm cuối:** `tickethub-cli` — ứng dụng dòng lệnh mô phỏng sơ đồ ghế và đặt vé, chạy trong bộ nhớ (chưa có DB, chưa có API), nhưng repo đã chuẩn như dự án thật.
> **Ngôn ngữ:** Java 25 (LTS). Spring Boot bắt đầu dùng từ **M3** (xem mục 0).

---

## Mục lục

0. [Stack Java cho M0](#0-stack-java-cho-m0)
1. [Mục tiêu M0](#1-mục-tiêu-m0)
2. [Phạm vi](#2-phạm-vi)
3. [Definition of Ready / Definition of Done](#3-definition-of-ready--definition-of-done)
4. [Quy ước backlog](#4-quy-ước-backlog)
5. [Epic & Story chi tiết](#5-epic--story-chi-tiết)
6. [Kế hoạch sprint](#6-kế-hoạch-sprint)
7. [Bản đồ kiến thức ↔ story](#7-bản-đồ-kiến-thức--story)
8. [Rủi ro](#8-rủi-ro)
9. [Checklist nghiệm thu M0](#9-checklist-nghiệm-thu-m0)

---

## 0. Stack Java cho M0

### Vì sao M0 chưa dùng Spring Boot?
M0 là app CLI chạy trong bộ nhớ, chưa có API hay DB nên chưa cần đến Spring. Viết **Java thuần** ở M0 có lợi:
- Bạn tự làm dependency injection bằng tay (DOM-05). Đến M3, khi dùng Spring, bạn sẽ hiểu `@Component`, `@Autowired` đang làm hộ mình việc gì.
- Domain viết bằng Java thuần (không annotation Spring) sẽ **dùng lại nguyên vẹn** ở M3. Đây chính là tinh thần Clean Architecture.

### Công cụ

| Mục đích | Công cụ |
|---|---|
| JDK | Java 25 LTS (Temurin). Máy đã có Java 26 vẫn build được nhờ `maven.compiler.release=25`, nhưng nên chốt 25 LTS |
| Build | Maven 3.10 + Maven Wrapper (`mvnw`), không cần cài Maven |
| CLI | [picocli](https://picocli.info/) (parse lệnh) + vòng lặp REPL tự viết |
| JSON | Jackson (DOC-03) |
| Test | JUnit 5 + AssertJ; (P2) jqwik cho property-based test |
| Format | Spotless + google-java-format |
| Lint | Checkstyle (cấu hình Google style, nới vài luật) |
| Coverage | JaCoCo |
| CI | GitHub Actions: `actions/setup-java` (bật `cache: maven`) |

### Cấu trúc package

```
src/main/java/io/tickethub/
├── domain/            # Event, Venue, Zone, Seat, SeatCode, Money, Booking, Hold...
│   ├── pricing/       # PricingPolicy, FixedZonePricing, EarlyBirdPricing
│   └── error/         # SeatNotAvailableException, HoldExpiredException...
├── application/       # Use case: CreateEvent, HoldSeats, ConfirmBooking, SuggestSeats...
│   └── port/driven/   # Interface use case cần: EventRepository... (ADR-0002)
├── infrastructure/    # InMemoryEventRepository, JsonFileStore
├── cli/               # picocli commands, REPL, in sơ đồ ghế
└── TicketHubApp.java  # main(): tự "nối dây" các đối tượng (DI bằng tay)

src/test/java/io/tickethub/...   # cùng cấu trúc với main
```

> Quy tắc phụ thuộc: `cli → application → domain`. `domain` **không import** gì từ các package còn lại.

### Tính năng Java hiện đại nên dùng
- `record` cho value object: `SeatCode`, `Money` (bên trong dùng `BigDecimal`), `HoldId`
- `sealed interface` + `switch` pattern matching cho kết quả lệnh và lỗi nghiệp vụ
- `enum` cho `SeatStatus`, đặt luôn logic chuyển trạng thái trong enum hoặc trong `Seat`
- `java.time.Clock` để inject thời gian (SEAT-03)
- Collections: `HashMap`, `PriorityQueue`, `ArrayDeque` (stack và queue), `HashSet`
- Concurrency (CONC): `ExecutorService`, virtual threads, `CountDownLatch`, `ReentrantLock`, `AtomicReference`

---

## 1. Mục tiêu M0

| # | Mục tiêu | Đo bằng |
|---|---|---|
| G1 | Có repo chuẩn: Git workflow, quy ước commit, CI chạy test tự động | PR nào cũng qua CI mới được merge |
| G2 | Áp dụng OOP vào mô hình nghiệp vụ đầu tiên của TicketHub | Domain model có test, không phụ thuộc vào CLI |
| G3 | Áp dụng cấu trúc dữ liệu và giải thuật vào bài toán thật | Mỗi tính năng ghi rõ CTDL đã chọn và Big-O |
| G4 | Thấy tận mắt race condition và cách xử lý | Demo bán trùng ghế, rồi sửa |
| G5 | Tập thói quen tài liệu hóa | README, CONTRIBUTING, 2 ADR, retro |

---

## 2. Phạm vi

**Trong phạm vi**
- CLI tương tác (REPL) hoặc dạng lệnh: `tickethub <command> [args]`
- Dữ liệu lưu trong bộ nhớ; có thể lưu/tải ra file JSON
- Tính năng: sự kiện, sơ đồ ghế, giữ ghế có hạn, đặt/hủy vé, gợi ý ghế liền nhau, tìm sự kiện, hàng chờ, undo, đường đi đến ghế

**Ngoài phạm vi (để các mốc sau)**
- Database, REST API, giao diện web (M3)
- Đăng nhập, phân quyền (M7)
- Thanh toán thật (M3, M8)
- Docker, deploy (M5)

---

## 3. Definition of Ready / Definition of Done

### Definition of Ready (story được phép kéo vào sprint khi)
- [ ] Có mô tả dạng user story hoặc task rõ ràng
- [ ] Có acceptance criteria kiểm tra được
- [ ] Đã ước lượng story point
- [ ] Không bị chặn bởi story chưa xong

### Definition of Done (story chỉ được đóng khi)
- [ ] Code nằm trên branch riêng, merge qua PR (kể cả làm một mình)
- [ ] Tự review PR theo checklist (mục 5, story INF-05)
- [ ] Có unit test; toàn bộ test pass trên CI
- [ ] Lint/format sạch
- [ ] Ghi Big-O cho thao tác chính (với story thuộc Epic DSA)
- [ ] Cập nhật README/CHANGELOG nếu có thay đổi với người dùng
- [ ] Commit theo Conventional Commits

---

## 4. Quy ước backlog

- **ID:** `<EPIC>-<số>`, ví dụ `SEAT-03`
- **Story point (SP):** thang Fibonacci 1, 2, 3, 5, 8. 1 SP ≈ 1 buổi học 2–3 giờ (chỉ để tham khảo khi làm một mình)
- **Ưu tiên:** `P0` bắt buộc · `P1` nên có · `P2` làm nếu còn thời gian
- **Ghi chú kiến thức:** phần 📚 cho biết cần học gì trước khi làm (theo nhịp "lý thuyết vừa đủ → làm → đào sâu")

### Tổng quan epic

| Epic | Tên | Số story | Tổng SP |
|---|---|---|---|
| INF | Hạ tầng repo & quy ước làm việc | 7 | 15 |
| DOM | Mô hình nghiệp vụ (OOP) | 5 | 14 |
| SEAT | Sơ đồ ghế & đặt vé (DSA) | 9 | 33 |
| CONC | Concurrency | 3 | 10 |
| DOC | Tài liệu & tổng kết | 4 | 7 |
| **Tổng** | | **28** | **79** |

---

## 5. Epic & Story chi tiết

### 🧱 Epic INF — Hạ tầng repo & quy ước làm việc

#### INF-01 · Khởi tạo repository · `P0` · 1 SP
**Task:** Tạo repo `tickethub` trên GitHub, chọn license, `.gitignore`, `.editorconfig`, cấu trúc thư mục ban đầu.

**Acceptance criteria**
- [ ] Repo có cấu trúc:
  ```
  tickethub/
  ├── docs/adr/
  ├── src/
  ├── tests/
  ├── .github/
  ├── README.md
  └── .gitignore
  ```
- [ ] Nhánh `main` được bảo vệ: không push thẳng, bắt buộc qua PR

📚 Git cơ bản, GitHub branch protection

---

#### INF-02 · Chọn branching strategy & quy ước commit · `P0` · 2 SP
**Task:** Viết ADR-0001 chọn trunk-based (khuyên dùng khi làm một mình) hoặc GitFlow. Áp dụng Conventional Commits.

**Acceptance criteria**
- [ ] File `docs/adr/0001-branching-strategy.md` có đủ: bối cảnh, lựa chọn đã cân nhắc, quyết định, hệ quả
- [ ] Quy ước đặt tên nhánh: `feat/SEAT-03-hold-seat`, `fix/...`, `chore/...`
- [ ] Commit theo dạng `feat(seat): add seat hold with TTL`
- [ ] (P1) Cài commitlint + husky/pre-commit để chặn commit sai định dạng

📚 Trunk-based vs GitFlow, Conventional Commits, Semantic Versioning

---

#### INF-03 · Thiết lập build, lint, format, test · `P0` · 3 SP
**Task:** Khởi tạo project Maven (`pom.xml`) với `maven.compiler.release=25`, cài các plugin ở mục 0.

**Acceptance criteria**
- [ ] Có Maven Wrapper (`mvnw`, `mvnw.cmd`, `.mvn/`) được commit; người khác clone về chạy được ngay
- [ ] `./mvnw verify` = enforcer + compile + test + JaCoCo report + Spotless check + Checkstyle
- [ ] `./mvnw spotless:apply` tự format code
- [ ] `./mvnw -q compile exec:java -Dexec.args="--help"` in danh sách lệnh (exec-maven-plugin)
- [ ] Có 1 test mẫu chạy pass

📚 Maven cơ bản: POM, lifecycle và phase (validate → compile → test → package → verify), plugin, dependency scope, BOM

---

#### INF-04 · CI với GitHub Actions · `P0` · 3 SP
**Task:** Workflow chạy khi có PR và khi push lên `main`.

**Acceptance criteria**
- [ ] Workflow chạy tuần tự: checkout → cài dependency → lint → test
- [ ] Có cache dependency
- [ ] PR fail lint hoặc test thì không merge được (bật required status check)
- [ ] README có badge trạng thái CI

📚 GitHub Actions: workflow, job, step, cache

---

#### INF-05 · Template PR, issue & checklist tự review · `P0` · 2 SP
**Acceptance criteria**
- [ ] `.github/pull_request_template.md` gồm: mô tả, story ID, cách test, checklist
- [ ] Checklist tự review tối thiểu:
  - [ ] Tên biến/hàm rõ nghĩa
  - [ ] Hàm ngắn, làm một việc
  - [ ] Không còn code chết hoặc comment thừa
  - [ ] Có test cho cả trường hợp lỗi và biên
  - [ ] Đã ghi Big-O (nếu là thuật toán)
- [ ] Template issue cho `story` và `bug`

📚 Code review best practices (Google Engineering Practices)

---

#### INF-06 · Quản lý backlog bằng GitHub Projects · `P1` · 1 SP
**Acceptance criteria**
- [ ] Board Kanban: `Backlog → Ready → In Progress → Review → Done`
- [ ] Mỗi story trong file này là một issue, gắn label epic và priority
- [ ] Có milestone `M0`

---

#### INF-07 · Logging & xử lý lỗi thống nhất · `P1` · 3 SP
**Acceptance criteria**
- [ ] Định nghĩa các loại lỗi nghiệp vụ: `SeatNotAvailable`, `HoldExpired`, `EventNotFound`, `InvalidInput`…
- [ ] CLI in lỗi thân thiện với người dùng; chế độ `--debug` in stack trace
- [ ] Không dùng exception chung chung kiểu `catch (Exception e)` rồi bỏ qua

📚 Exception vs error value, thiết kế error hierarchy

---

### 🧩 Epic DOM — Mô hình nghiệp vụ (OOP)

#### DOM-01 · Xác định khái niệm nghiệp vụ · `P0` · 2 SP
**Task:** Viết bảng thuật ngữ và vẽ class diagram đầu tiên.

**Acceptance criteria**
- [ ] `docs/glossary.md` định nghĩa: Event, Venue, Zone, Seat, Hold, Booking, Ticket, Waitlist
- [ ] `docs/architecture/class-diagram-m0.md` (Mermaid hoặc PlantUML)

```mermaid
classDiagram
    Venue "1" --> "*" Zone
    Zone "1" --> "*" Seat
    Event "*" --> "1" Venue
    Event "1" --> "*" Booking
    Booking "1" --> "1..*" Seat
    Seat : +String code
    Seat : +SeatStatus status
    Zone : +String name
    Zone : +Money price
```

📚 UML class diagram, ubiquitous language (giới thiệu DDD)

---

#### DOM-02 · Cài đặt entity & value object · `P0` · 3 SP
**Acceptance criteria**
- [ ] `SeatCode` là value object bất biến, validate định dạng (`A1`..`Z99`)
- [ ] `Money` là value object (không dùng `float`/`double` cho tiền)
- [ ] `Seat` có trạng thái `AVAILABLE → HELD → BOOKED`, có thể quay về `AVAILABLE`
- [ ] Constructor không cho tạo đối tượng ở trạng thái sai
- [ ] Unit test cho validate và bất biến

📚 Encapsulation, immutability, entity vs value object

---

#### DOM-03 · Máy trạng thái của ghế · `P0` · 3 SP
**Acceptance criteria**
- [ ] Chỉ cho phép các chuyển trạng thái hợp lệ:

  | Từ | Sang | Hành động |
  |---|---|---|
  | AVAILABLE | HELD | `hold()` |
  | HELD | BOOKED | `confirm()` |
  | HELD | AVAILABLE | `release()` / hết hạn |
  | BOOKED | AVAILABLE | `cancel()` |

- [ ] Chuyển sai (vd BOOKED → HELD) ném lỗi nghiệp vụ rõ ràng
- [ ] Test phủ hết các ô trong bảng, kể cả chuyển trạng thái không hợp lệ

📚 State pattern / state machine, UML state diagram

---

#### DOM-04 · Chính sách giá theo khu (Strategy) · `P1` · 3 SP
**Acceptance criteria**
- [ ] Interface `PricingPolicy` với ít nhất 2 cài đặt: `FixedZonePricing`, `EarlyBirdPricing` (giảm X% trước ngày Y)
- [ ] Thêm chính sách mới không phải sửa code cũ (Open/Closed)
- [ ] Unit test cho từng chính sách

📚 Strategy pattern, đa hình, Open/Closed principle

---

#### DOM-05 · Tách domain khỏi CLI · `P0` · 3 SP
**Acceptance criteria**
- [ ] Code chia ít nhất 3 lớp: `domain` (không import gì từ CLI hay I/O), `application` (use case: `HoldSeat`, `BookSeats`…), `cli` (đọc lệnh, in kết quả)
- [ ] Có thể test toàn bộ use case mà không cần chạy CLI
- [ ] Ghi lại ở ADR-0002: lý do tách lớp

📚 Separation of concerns, dependency injection, chuẩn bị cho Clean Architecture

---

### 🪑 Epic SEAT — Sơ đồ ghế & đặt vé (DSA)

> Với mỗi story: ghi trong PR **CTDL đã chọn, Big-O, và phương án thay thế đã cân nhắc**.

#### SEAT-01 · Tạo sự kiện & sơ đồ ghế · `P0` · 3 SP
**Lệnh:** `event create --name "Rock Night" --date 2027-03-01 --rows 10 --cols 20`

**Acceptance criteria**
- [ ] Sơ đồ ghế lưu bằng **mảng 2 chiều**; tra ghế theo mã trong O(1)
- [ ] Danh sách sự kiện lưu trong **hash map** `eventId → Event`
- [ ] Validate: ngày trong tương lai, số hàng/cột trong giới hạn

📚 Array 2D, hash map

---

#### SEAT-02 · Hiển thị sơ đồ ghế · `P0` · 2 SP
**Lệnh:** `seat map <eventId>`

**Acceptance criteria**
- [ ] In lưới ghế, phân biệt trạng thái: `.` trống, `H` đang giữ, `X` đã đặt
- [ ] Có số cột và chữ hàng ở viền
  ```
      1 2 3 4 5 6
  A   . . X X . .
  B   . H H . . .
  ```

---

#### SEAT-03 · Giữ ghế có thời hạn (TTL) · `P0` · 5 SP
**Lệnh:** `seat hold <eventId> A1 A2 --ttl 600`

**Acceptance criteria**
- [ ] Giữ nhiều ghế là **all-or-nothing**: một ghế không trống thì không giữ ghế nào
- [ ] Các hold được lưu trong **min-heap theo thời điểm hết hạn**
- [ ] Hàm `expireHolds(now)` giải phóng mọi hold đã hết hạn trong O(k log n)
- [ ] Inject `Clock` để test được mà không phải chờ thật
- [ ] Test: hold hết hạn thì ghế quay về AVAILABLE

📚 Heap / priority queue, inject thời gian để test

---

#### SEAT-04 · Xác nhận đặt vé & hủy vé · `P0` · 3 SP
**Lệnh:** `booking confirm <holdId>`, `booking cancel <bookingId>`

**Acceptance criteria**
- [ ] Confirm hold đã hết hạn thì báo lỗi `HoldExpired`
- [ ] Confirm hai lần cùng một hold không tạo hai booking (**idempotent**)
- [ ] Hủy booking trả ghế về AVAILABLE

📚 Idempotency (khái niệm sẽ dùng lại ở M3)

---

#### SEAT-05 · Gợi ý N ghế liền nhau tốt nhất · `P0` · 5 SP
**Lệnh:** `seat suggest <eventId> --count 4`

**Acceptance criteria**
- [ ] Tìm N ghế trống **liền nhau trên cùng hàng** bằng **sliding window**, O(rows × cols)
- [ ] "Tốt nhất" = gần trung tâm sân khấu nhất (hàng gần đầu, ở giữa); có hàm tính điểm rõ ràng
- [ ] Không có kết quả thì trả danh sách rỗng và thông báo
- [ ] Test biên: N = 1, N = số cột, hàng kín, ghế trống nằm rải rác

📚 Sliding window, hàm mục tiêu

---

#### SEAT-06 · Tìm sự kiện theo tiền tố tên · `P1` · 3 SP
**Lệnh:** `event search "ro"` → "Rock Night", "Romance Show"

**Acceptance criteria**
- [ ] Dùng **trie** (không phân biệt hoa thường, bỏ dấu tiếng Việt)
- [ ] Kết quả sắp xếp theo ngày diễn ra
- [ ] Ghi Big-O của insert và search; so sánh với cách duyệt tuyến tính

📚 Trie, chuẩn hóa chuỗi Unicode

---

#### SEAT-07 · Hàng chờ khi hết vé · `P1` · 3 SP
**Lệnh:** `waitlist join <eventId> --user u1 --count 2`

**Acceptance criteria**
- [ ] Hàng chờ là **queue FIFO** riêng cho mỗi sự kiện
- [ ] Khi ghế được trả lại, người đứng đầu hàng chờ được tự động giữ ghế
- [ ] Một user không vào hàng chờ hai lần (dùng thêm **set** để kiểm tra O(1))

📚 Queue, set, kết hợp nhiều CTDL

---

#### SEAT-08 · Hoàn tác thao tác cuối (Undo) · `P2` · 3 SP
**Lệnh:** `undo`

**Acceptance criteria**
- [ ] Mỗi thao tác thay đổi trạng thái là một **Command** có `execute()` và `undo()`
- [ ] Lịch sử lưu trong **stack**, giới hạn 50 thao tác
- [ ] Undo khi stack rỗng thì báo "Không có gì để hoàn tác"

📚 Stack, Command pattern

---

#### SEAT-09 · Chỉ đường từ cửa vào đến ghế · `P2` · 6 SP
**Lệnh:** `seat path <eventId> B5`

**Acceptance criteria**
- [ ] Sân là lưới gồm ghế, lối đi và vật cản; nhập từ file text
- [ ] Tìm đường ngắn nhất bằng **BFS**, chỉ đi qua lối đi
- [ ] In đường đi lên sơ đồ
- [ ] (Mở rộng) lối đi có trọng số khác nhau thì dùng **Dijkstra**; so sánh hai thuật toán

📚 Graph, BFS, Dijkstra

---

### ⚙️ Epic CONC — Concurrency

#### CONC-01 · Tái hiện race condition · `P0` · 3 SP
**Task:** Viết chương trình mô phỏng 100 thread cùng giữ ghế `A1`. Dùng `ExecutorService` (thử cả `Executors.newVirtualThreadPerTaskExecutor()`) và `CountDownLatch` để mọi thread xuất phát cùng lúc.

**Acceptance criteria**
- [ ] Bản chưa xử lý cho thấy **nhiều hơn 1** lần giữ thành công (chạy lặp vài lần để thấy)
- [ ] Giải thích trong `docs/notes/race-condition.md`: đoạn check-then-act nào gây lỗi

📚 Thread, race condition, critical section

---

#### CONC-02 · Sửa bằng cơ chế đồng bộ · `P0` · 5 SP
**Acceptance criteria**
- [ ] Cách 1: khóa thô (một mutex cho cả sự kiện)
- [ ] Cách 2: khóa mịn (lock theo từng ghế), khóa theo **thứ tự cố định** khi giữ nhiều ghế để tránh deadlock
- [ ] Test chạy 100 lần, lần nào cũng đúng 1 người giữ được
- [ ] Đo và so sánh thông lượng của 2 cách; ghi kết quả vào ADR-0003

📚 Mutex, lock granularity, deadlock (4 điều kiện Coffman)

---

#### CONC-03 · Optimistic locking (thử nghiệm) · `P1` · 2 SP
**Acceptance criteria**
- [ ] Seat có trường `version`; cập nhật bằng compare-and-swap, thất bại thì retry
- [ ] So sánh với cách khóa ở CONC-02 (đây là tiền đề cho M3 khi dùng PostgreSQL)

📚 Optimistic vs pessimistic locking, CAS / atomic

---

### 📝 Epic DOC — Tài liệu & tổng kết

#### DOC-01 · README hoàn chỉnh · `P0` · 2 SP
- [ ] Giới thiệu, tính năng, cách cài và chạy, danh sách lệnh kèm ví dụ, cách chạy test, badge CI

#### DOC-02 · CONTRIBUTING.md · `P1` · 1 SP
- [ ] Quy ước nhánh, commit, PR, Definition of Done

#### DOC-03 · Lưu/tải dữ liệu ra file JSON · `P1` · 2 SP
- [ ] `save data.json` và `load data.json`; validate khi tải, file hỏng thì báo lỗi rõ ràng

#### DOC-04 · Retro & release v0.1.0 · `P0` · 2 SP
- [ ] Tag `v0.1.0`, GitHub Release, `CHANGELOG.md`
- [ ] `docs/retro/m0.md` trả lời: điều gì tốt? điều gì chưa tốt? thay đổi gì cho M1?
- [ ] Ghi lại số SP thực tế đã làm mỗi sprint (velocity) để ước lượng M1

---

## 6. Kế hoạch sprint

| Sprint | Tuần | Mục tiêu sprint | Story | SP |
|---|---|---|---|---|
| **S1** | 1–2 | Repo chuẩn, CI xanh, domain đầu tiên | INF-01, INF-02, INF-03, INF-04, INF-05, DOM-01, DOM-02 | 16 |
| **S2** | 3–4 | Đặt vé chạy được từ đầu đến cuối qua CLI | DOM-03, DOM-05, SEAT-01, SEAT-02, SEAT-03, SEAT-04 | 19 |
| **S3** | 5–6 | Tính năng DSA & concurrency | SEAT-05, CONC-01, CONC-02, SEAT-06, SEAT-07, INF-07 | 22 |
| **S4** | 7–8 | Hoàn thiện, tài liệu, release | DOM-04, CONC-03, DOC-01, DOC-02, DOC-03, DOC-04, INF-06, (SEAT-08, SEAT-09 nếu còn thời gian) | 13 + 9 |

**Nhịp mỗi sprint**
- **Ngày 1:** sprint planning: chọn story, viết mục tiêu sprint
- **Hằng ngày:** 5 phút tự hỏi: hôm qua làm gì, hôm nay làm gì, đang vướng gì
- **Ngày cuối:** demo cho chính mình (quay màn hình) và viết retro ngắn

---

## 7. Bản đồ kiến thức ↔ story

| Kiến thức (Giai đoạn 0–1) | Story áp dụng |
|---|---|
| Array 2D, hash map | SEAT-01, SEAT-02 |
| Heap / priority queue | SEAT-03 |
| Sliding window | SEAT-05 |
| Trie | SEAT-06 |
| Queue, set | SEAT-07 |
| Stack | SEAT-08 |
| Graph, BFS, Dijkstra | SEAT-09 |
| Big-O | Tất cả story SEAT |
| OOP, encapsulation, value object | DOM-02 |
| State machine | DOM-03 |
| Đa hình, Strategy, Open/Closed | DOM-04 |
| Command pattern | SEAT-08 |
| Separation of concerns, DI | DOM-05 |
| Thread, race condition, mutex, deadlock | CONC-01, CONC-02 |
| Atomic / CAS | CONC-03 |
| Git, branching, Conventional Commits | INF-01, INF-02 |
| Build tool, lint, test | INF-03 |
| CI | INF-04 |
| Code review | INF-05 |
| Agile, Kanban, retro | INF-06, DOC-04 |

---

## 8. Rủi ro

| Rủi ro | Khả năng | Ảnh hưởng | Cách giảm |
|---|---|---|---|
| Sa đà học lý thuyết, chậm code | Cao | Trễ mốc | Theo nhịp 30/70; mỗi tuần phải merge ít nhất 2 PR |
| Làm quá kỹ (over-engineering) | Trung bình | Trễ, khó sửa | Chỉ làm đủ acceptance criteria; ý tưởng thêm ghi vào backlog |
| Không tái hiện được race condition | Trung bình | Không thấy rõ vấn đề | Thêm `sleep` nhỏ giữa check và act; chạy lặp nhiều lần |
| Bỏ qua test vì làm một mình | Cao | Nợ kỹ thuật | CI bắt buộc test pass; DoD có test |
| Chọn ngôn ngữ chưa quen | Thấp | Chậm sprint 1 | Sprint 1 chủ yếu là setup, để dư thời gian làm quen |

---

## 9. Checklist nghiệm thu M0

- [ ] `main` được bảo vệ, toàn bộ thay đổi đi qua PR
- [ ] CI xanh; badge hiển thị trên README
- [ ] Đã xong toàn bộ story `P0` (18 story)
- [ ] Domain tách khỏi CLI, có unit test
- [ ] Mỗi tính năng DSA có ghi Big-O trong PR hoặc docs
- [ ] Demo được race condition và bản đã sửa
- [ ] Có ít nhất 3 ADR: branching, tách lớp, cơ chế khóa
- [ ] Đã release `v0.1.0`, có CHANGELOG
- [ ] Đã viết retro M0 và ghi velocity

> ✅ Xong M0 thì chuyển sang **M1 — Phân tích nghiệp vụ (PRD/SRS)** cho phiên bản web của TicketHub.
