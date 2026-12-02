# G2.02 — Scrum và Kanban

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–2 giờ · Áp dụng vào sprint đang chạy |
| **Cần biết trước** | [G2.01 SDLC](01-sdlc.md) (vòng phản hồi, kích thước lô) |
| **Dùng cho** | Mọi sprint của M0 · INF-06 board GitHub Projects · DOC-04 retro và velocity |
| **Roadmap** | GĐ2 — Scrum (sprint, backlog, ceremony) và Kanban |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** mỗi sự kiện của Scrum (planning, daily, review, retro) sinh ra để chữa **vấn đề cụ thể nào**, thay vì coi chúng là "họp cho có".
2. **Chạy trọn một sprint TicketHub**: chọn story theo velocity và phụ thuộc, viết sprint goal, ghi daily, demo, retro có hành động đo được.
3. **Vẽ và đọc** burndown chart: biết vì sao đường đi ngang, và lúc nào phải lên tiếng.
4. **Dùng định luật Little** để giải thích, bằng số, vì sao giới hạn WIP làm việc xong nhanh hơn.
5. **Thiết lập** board TicketHub với giới hạn WIP và chính sách rõ ràng cho từng cột.
6. **Chọn** Scrum, Kanban hay Scrumban cho một tình huống, và điều chỉnh Scrum cho người làm một mình.

## Bản đồ bài học

```
 1. Bài toán: 2 tuần, 5 việc dở ──► 2. Scrum: khung và lý do ──► 3. Một sprint TicketHub trọn vẹn
                                                                  (planning → daily → burndown
                                                                   → review → retro)
                                                                          │
 6. DoR / DoD ◄── 5. Scrum, Kanban hay lai? ◄── 4. Kanban: luồng, WIP, Little ◄┘
      │
      ▼
 7. Luyện tập ──► 8. Áp dụng: board TicketHub ──► 9–11. Sai lầm, phỏng vấn, ôn tập
```

---

## 1. Bài toán: hai tuần, năm việc dở, không việc nào xong

### 1.1. Tình huống

Hãy tưởng tượng bạn bắt đầu Sprint 2 của TicketHub mà **không có nhịp làm việc nào**. Chỉ có danh sách story và tinh thần "cứ code đi".

- Thứ Hai: mở SEAT-01 (tạo sự kiện). Viết được một nửa thì thấy SEAT-03 (giữ ghế, dùng heap) thú vị hơn.
- Thứ Tư: mở SEAT-03. Cần `Clock` nên nhảy sang DOM-05 (tách tầng).
- Thứ Sáu: DOM-05 đang dở thì nhớ ra chưa có máy trạng thái ghế, mở DOM-03.
- Tuần sau: thêm SEAT-02 vì "in sơ đồ chắc nhanh".

Cuối tuần thứ hai, board trông thế này:

```
| Backlog | Ready  | In Progress                          | Review | Done |
|---------|--------|--------------------------------------|--------|------|
|         | SEAT-04| SEAT-01 (80%)  SEAT-03 (60%)         |        |      |
|         |        | DOM-05 (50%)   DOM-03 (70%)          |        |      |
|         |        | SEAT-02 (90%)                        |        |      |
```

Năm việc, trung bình "70% xong". Số tính năng **chạy được cho người dùng**: 0. Không demo được gì. Năm nhánh Git sống quá 3 ngày, lệch xa `main` (vi phạm [ADR-0001](../../adr/0001-branching-strategy.md)).

### 1.2. Vì sao cách "cứ code đi" hỏng?

| Triệu chứng | Nguyên nhân gốc |
|---|---|
| Không biết sprint này "thành công" nghĩa là gì | Không có **mục tiêu** chung để quyết định ưu tiên |
| "80% xong" mãi không thành 100% | Không có định nghĩa **xong** rõ ràng; 20% cuối (test lỗi, review, merge) luôn bị đẩy lùi |
| Nhảy việc liên tục | Không có **giới hạn** số việc làm cùng lúc |
| Đến cuối mới biết trễ | Không có điểm **kiểm tra** giữa chừng |
| Sprint sau lặp lại y hệt | Không có lúc **nhìn lại** cách làm |

Scrum và Kanban, mỗi cái theo cách riêng, sinh ra để chữa đúng năm nguyên nhân này.

---

## 2. Scrum: khung làm việc và lý do của từng phần

### 2.1. Ý tưởng nền: thực nghiệm

Ví dụ đời thường: **lái xe ban đêm**. Đèn pha chỉ chiếu 50 mét. Bạn không cần thấy cả quãng đường 100 km mới dám đi. Bạn đi 50 mét, nhìn, chỉnh tay lái, đi tiếp.

Scrum dựa trên đúng ý đó, gọi là **thực nghiệm** (empiricism): quyết định dựa trên những gì **đã quan sát được**, không dựa trên dự đoán dài hạn. Ba trụ cột:

- **Minh bạch** (transparency): mọi người nhìn thấy cùng một sự thật. Board, sprint goal, Definition of Done.
- **Kiểm tra** (inspection): thường xuyên nhìn vào sự thật đó. Daily, review, retro.
- **Thích nghi** (adaptation): thấy lệch thì chỉnh ngay.

### 2.2. Ba trách nhiệm

Scrum Guide (bản 2020) gọi đây là **accountability** (trách nhiệm), không còn gọi là "vai trò". Một Scrum Team thường từ 10 người trở xuống.

| Trách nhiệm | Quyết định gì | Trong TicketHub (bạn đội cả ba "mũ") |
|---|---|---|
| **Product Owner** | **Làm gì** và **thứ tự** ưu tiên; giữ product backlog | Khi xếp backlog: "story nào mang giá trị nhất cho M0?" |
| **Scrum Master** | Giữ cho Scrum chạy đúng, gỡ vướng | Khi tự hỏi: "mình có đang vi phạm WIP, bỏ retro không?" |
| **Developers** | **Làm thế nào**; tự tổ chức để đạt sprint goal | Khi code, viết test, mở PR |

Lợi ích của việc tách mũ khi làm một mình: lúc đội mũ Developer mà muốn thêm tính năng "cho hay", bạn phải đổi sang mũ Product Owner và hỏi "cái này có phục vụ sprint goal không?".

### 2.3. Ba artifact, mỗi cái một cam kết

| Artifact | Là gì | Cam kết đi kèm | Trong TicketHub |
|---|---|---|---|
| **Product Backlog** | Danh sách mọi việc có thể làm, sắp theo ưu tiên | **Product Goal**: mục tiêu dài hạn | [Backlog M0](../../TicketHub-M0-Backlog.md), mục tiêu M0 (G1–G5) |
| **Sprint Backlog** | Story chọn cho sprint + kế hoạch làm | **Sprint Goal**: vì sao sprint này có giá trị | Cột Ready/In Progress của sprint, kèm mục tiêu sprint |
| **Increment** | Phần mềm chạy được, cộng dồn | **Definition of Done** | Mọi story đã merge vào `main`, CI xanh |

Một luật quan trọng: việc **chưa đạt Definition of Done thì không thuộc Increment**. Không có "xong 80%". Story chưa xong quay về Product Backlog.

### 2.4. Năm sự kiện, mỗi cái chữa một bệnh

```
 ┌──────────────────────── Sprint (≤ 1 tháng; TicketHub: 2 tuần) ────────────────────────┐
 │ Planning ─► [ làm việc + Daily mỗi ngày ] ─────────────────────► Review ─► Retro       │
 │ "làm gì,      "đang đi đúng hướng             "sản phẩm đúng      "cách làm           │
 │  vì sao"       tới goal không?"                 chưa?"              tốt chưa?"        │
 └────────────────────────────────────────────────────────────────────────────────────────┘
```

| Sự kiện | Chữa bệnh nào ở mục 1.2 | Giới hạn thời gian (Scrum Guide, cho sprint 1 tháng) | Gợi ý cho TicketHub làm một mình |
|---|---|---|---|
| **Sprint** | Không có nhịp, không có điểm dừng | Tối đa 1 tháng | 2 tuần |
| **Sprint Planning** | Không có mục tiêu | Tối đa 8 giờ | 30–45 phút |
| **Daily Scrum** | Đến cuối mới biết trễ | 15 phút | 5 phút, ghi 3 dòng |
| **Sprint Review** | Làm xong mà không đúng thứ cần | Tối đa 4 giờ | 20–30 phút, quay màn hình demo |
| **Sprint Retrospective** | Lặp lại sai lầm cũ | Tối đa 3 giờ | 15–20 phút, viết ra file |

Sprint ngắn hơn thì các sự kiện thường ngắn theo. Lưu ý thêm: **story point, planning poker, velocity, burndown không có trong Scrum Guide**. Chúng là các thực hành hay dùng kèm Scrum (bạn học ở [G2.05](05-uoc-luong.md) và mục 3.4).

> ✅ **Tự kiểm tra 2:** đang giữa sprint, bạn nghĩ ra một tính năng hay (`seat map` có màu). Theo Scrum, làm gì với ý tưởng này?
> <details><summary>Đáp án</summary>Ghi vào Product Backlog (mũ Product Owner sẽ xếp ưu tiên ở lần refinement hoặc planning sau). Không thêm vào sprint đang chạy nếu nó không phục vụ sprint goal. Scrum Guide nói trong sprint không thay đổi điều gì làm nguy hại tới sprint goal.</details>

---

## 3. Một sprint TicketHub trọn vẹn (kịch bản mẫu Sprint 2)

Phần này chạy thử một sprint từ đầu tới cuối với **backlog thật** của M0. Số ngày, chỗ vướng là kịch bản giả định, để bạn thấy từng sự kiện vận hành ra sao. Khi chạy sprint thật, bạn thay bằng số liệu của mình.

### 3.1. Trước planning: kiểm tra "đã sẵn sàng chưa"

Theo [kế hoạch sprint](../../TicketHub-M0-Backlog.md#6-kế-hoạch-sprint), Sprint 2 dự kiến gồm 6 story, 19 SP:

| Story | Nội dung | SP | Ưu tiên |
|---|---|---|---|
| DOM-03 | Máy trạng thái của ghế | 3 | P0 |
| DOM-05 | Tách domain khỏi CLI, ADR-0002 | 3 | P0 |
| SEAT-01 | Tạo sự kiện và sơ đồ ghế | 3 | P0 |
| SEAT-02 | Hiển thị sơ đồ ghế | 2 | P0 |
| SEAT-03 | Giữ ghế có thời hạn (TTL) | 5 | P0 |
| SEAT-04 | Xác nhận đặt vé và hủy vé | 3 | P0 |

Trước khi kéo vào sprint, mỗi story phải qua **Definition of Ready** của backlog (mục 3): có mô tả, có acceptance criteria kiểm tra được, đã ước lượng, không bị chặn. Cả 6 story đều đã có AC và SP trong backlog. Điều kiện "không bị chặn" cần nhìn **phụ thuộc**:

```
DOM-02 (đã xong ở S1)
   │
   ├──► DOM-03 ──► SEAT-01 ──┬──► SEAT-02
   │                         │
   │                         └──► SEAT-03 ──► SEAT-04
   │
   └──► DOM-05 (cần có use case thật để tách, nên làm sau khi có SEAT-01, SEAT-03)
```

Chuỗi dài nhất (đường găng, critical path): DOM-03 → SEAT-01 → SEAT-03 → SEAT-04 = 3 + 3 + 5 + 3 = **14 SP**. Nếu chuỗi này trễ, cả sprint trễ.

### 3.2. Sprint Planning (ngày 1, 40 phút)

Scrum Guide chia planning thành ba câu hỏi. Đi lần lượt.

**Câu 1: Vì sao sprint này có giá trị?** Nhìn mục tiêu sprint trong backlog: *"Đặt vé chạy được từ đầu đến cuối qua CLI"*. Viết lại thành sprint goal cụ thể, kiểm chứng được:

> **Sprint goal S2:** Tạo được sự kiện Rock Night, xem sơ đồ ghế, giữ ghế có thời hạn qua CLI; ghế quá hạn tự trả về trống.

Sprint goal tốt có ba đặc điểm: nói về **giá trị** (không phải danh sách story), **kiểm chứng được** bằng demo, và đủ hẹp để **giúp chọn** khi phải bỏ bớt việc.

**Câu 2: Làm được gì trong sprint này?** So với năng lực đã chứng minh. Sprint 1 có 7 story, 16 SP. Nếu cả 7 story đều xong trong sprint, **velocity** (số SP thật sự Done trong một sprint) của S1 là 16.

Kế hoạch S2 là 19 SP, **cao hơn 3 SP** so với velocity duy nhất đang có. Hai lựa chọn:

| Lựa chọn | Ưu | Nhược |
|---|---|---|
| Cam kết cả 19 SP | Theo đúng kế hoạch backlog | Dễ trễ; cuối sprint có story dở |
| **Cam kết 16 SP, để 1 story làm "stretch"** (làm nếu còn thời gian) | Khớp năng lực đã chứng minh | Có thể phải đẩy 1 story sang S3 |

Chọn cách 2. Story nào làm stretch? Hỏi sprint goal: SEAT-04 (xác nhận, hủy) **không cần** cho goal "tạo, xem, giữ ghế, tự trả ghế". DOM-05 cũng không nằm trong goal, nhưng nó là P0 và cần ADR-0002 trước khi code nhiều thêm. Vậy:

- **Cam kết (16 SP):** DOM-03, SEAT-01, SEAT-02, SEAT-03, DOM-05
- **Stretch (3 SP):** SEAT-04

**Câu 3: Làm thế nào?** Chia story lớn nhất thành task (task không cần SP, chỉ cần đủ nhỏ để làm trong một buổi). Ví dụ SEAT-03:

```
SEAT-03 · Giữ ghế có thời hạn (5 SP)
 [ ] Viết danh sách test Given–When–Then (trước khi code)
 [ ] Hold: id, customer, seats, expiresAt, status
 [ ] Event.hold(): all-or-nothing
 [ ] PriorityQueue theo (expiresAt, id) + expireHolds(now)
 [ ] Use case HoldSeats nhận Clock
 [ ] Lệnh CLI: seat hold <eventId> A1 A2 --ttl 600
 [ ] Ghi Big-O vào PR
```

Thứ tự làm theo phụ thuộc: DOM-03 → SEAT-01 → SEAT-02 → SEAT-03 → DOM-05 → (SEAT-04).

### 3.3. Daily Scrum: 5 phút, 3 dòng

Daily **không phải báo cáo** cho ai. Mục đích theo Scrum Guide là xem tiến độ hướng tới sprint goal và chỉnh kế hoạch. Khi làm một mình, ghi 3 dòng vào một file nhật ký (ví dụ `docs/retro/s2-daily.md` trên nhánh riêng, hoặc ghi chú ngoài repo):

```
Ngày 3
- Hôm qua: SEAT-01 xong phần SeatMap (mảng 2 chiều), test tra ghế O(1).
- Hôm nay: validate "ngày diễn ra ở tương lai", rồi mở PR.
- Vướng: domain cần biết "bây giờ" để so sánh. Gọi LocalDate.now() trong Event thì test
  phụ thuộc ngày chạy.
  → Quyết định: theo class diagram M0 (mục "thời gian"), domain nhận tham số `now`,
    tầng application lấy từ Clock. Không cần chờ DOM-05.
```

```
Ngày 7
- Hôm qua: SEAT-03 có heap và expireHolds, nhưng test all-or-nothing đỏ.
- Hôm nay: sửa all-or-nothing.
- Vướng: đã kẹt gần 1 ngày. Muốn mở DOM-05 làm song song cho "đỡ chán".
  → Không mở (WIP In Progress = 1). Đặt giới hạn: thêm 2 giờ; vẫn kẹt thì đọc lại
    G0.09 mục 11 và nhờ review bản nháp.
  → Burndown đang đi ngang 3 ngày: SEAT-04 (stretch) gần như chắc không kịp.
```

Ba dòng này tạo **dữ liệu** cho retro: bạn sẽ biết chính xác story nào kẹt, bao lâu, vì sao.

### 3.4. Theo dõi: board và burndown

Bảng trạng thái cuối mỗi ngày (SP "còn lại" chỉ tính story cam kết chưa Done):

| Ngày | In Progress | Review | Done trong ngày | SP còn lại | Lý tưởng |
|---|---|---|---|---|---|
| 0 | — | — | — | 16 | 16 |
| 1 | DOM-03 | — | — | 16 | 14,4 |
| 2 | SEAT-01 | — | DOM-03 | 13 | 12,8 |
| 3 | SEAT-01 | — | — | 13 | 11,2 |
| 4 | SEAT-02 | — | SEAT-01 | 10 | 9,6 |
| 5 | SEAT-03 | — | SEAT-02 | 8 | 8,0 |
| 6 | SEAT-03 | — | — | 8 | 6,4 |
| 7 | SEAT-03 | — | — | 8 | 4,8 |
| 8 | DOM-05 | — | SEAT-03 | 3 | 3,2 |
| 9 | SEAT-04 (stretch) | — | DOM-05 | 0 | 1,6 |
| 10 | — | — | (SEAT-04 chưa Done) | 0 | 0 |

Đường lý tưởng giảm đều 16 / 10 = 1,6 SP mỗi ngày. Vẽ thành **burndown chart** (mỗi `█` là 1 SP còn lại, `|` là vị trí đường lý tưởng):

```
Ngày  SP còn lại
  0   ████████████████|             16
  1   ██████████████|██             16   ← trên đường lý tưởng: chưa xong gì
  2   ████████████|█                13
  3   ███████████|██                13
  4   █████████|█                   10
  5   ████████|                      8   ← chạm đường lý tưởng
  6   ██████|██                      8
  7   ████|████                      8   ← đi ngang 3 ngày: SEAT-03 (5 SP) đang dở
  8   ███|                           3
  9    |                             0   ← về 0 sớm hơn đường lý tưởng (1,6)
 10   |                              0
```

**Đọc burndown:**

- Đường thực tế đi theo **bậc thang**, vì SP chỉ giảm khi story **Done**. Story càng lớn, bậc càng dài. Ba ngày đi ngang (ngày 5–7) chính là SEAT-03, story 5 SP.
- Ngày 7 là lúc cần lên tiếng: còn 8 SP mà chỉ còn 3 ngày. Daily ngày 7 đã nhìn ra và quyết định: bảo vệ phần cam kết, chấp nhận SEAT-04 không kịp.
- Burndown **không đo chất lượng**. Đường đẹp mà cắt bớt test thì vẫn hỏng. DoD giữ phần đó.

### 3.5. Sprint Review (ngày 10, 25 phút)

Review là lúc **kiểm tra sản phẩm**, không phải kiểm tra người. Với TicketHub, "stakeholder" là chính bạn trong vai người dùng, cộng với bất kỳ ai bạn nhờ xem (bạn bè, mentor). Quay màn hình lại để so với sprint sau.

**Kịch bản demo** (minh họa; lệnh viết gọn là `tickethub ...`, thực tế chạy qua `./mvnw -q compile exec:java -Dexec.args="..."`). Dữ liệu nằm trong bộ nhớ, nên demo phải chạy **trong cùng một phiên REPL**, nếu không sự kiện vừa tạo sẽ mất khi chương trình thoát:

```
> event create --name "Rock Night" --date 2027-03-01 --rows 10 --cols 20
  Đã tạo sự kiện E1
> seat hold E1 A1 A2 --ttl 5
  Đã giữ A1, A2 (hết hạn sau 5 giây)
> seat map E1
      1 2 3 4 5 ...
  A   H H . . . ...
> (chờ 6 giây)
> seat map E1
      1 2 3 4 5 ...
  A   . . . . . ...          ← ghế quá hạn tự trả về trống: đạt sprint goal
```

Dùng `--ttl 5` thay cho 600 để không phải chờ 10 phút trong demo. Sau đó đi qua **từng acceptance criteria** của từng story, đánh dấu đạt hay không.

**Phản hồi thu được** (ghi vào Product Backlog, không sửa ngay trong sprint):
- "`--ttl 600` khó đọc, muốn gõ `--ttl 10m`" → story mới, P2.
- "Giữ ghế không trống thì thông báo nên nói rõ ghế nào bị chiếm" → story mới hoặc bổ sung AC cho INF-07.

**SEAT-04 chưa xong** (xác nhận chạy được, nhưng chưa có tính idempotent). Theo luật ở mục 2.3: **không tính điểm một phần**. SEAT-04 quay về Product Backlog, sẽ được ước lượng lại phần còn lại ở planning Sprint 3. Velocity S2 = **16 SP**.

### 3.6. Sprint Retrospective (ngày 10, 20 phút)

Review hỏi "sản phẩm đúng chưa?". Retro hỏi "**cách làm** tốt chưa?". Đây là sự kiện hay bị bỏ nhất, và cũng là cách duy nhất để sprint sau tốt hơn sprint này.

**Bước 1: gom dữ liệu** (từ board và nhật ký daily, không dựa vào cảm giác):

| Story | SP | Bắt đầu → Done | Cycle time | Ghi chú |
|---|---|---|---|---|
| DOM-03 | 3 | ngày 1 → 2 | 2 ngày | |
| SEAT-01 | 3 | ngày 2 → 4 | 3 ngày | Vướng "now" ngày 3, gỡ trong ngày |
| SEAT-02 | 2 | ngày 4 → 5 | 2 ngày | |
| SEAT-03 | 5 | ngày 5 → 8 | 4 ngày | Kẹt test all-or-nothing gần 1 ngày |
| DOM-05 | 3 | ngày 8 → 9 | 2 ngày | |
| SEAT-04 | 3 | ngày 9 → (chưa) | — | Stretch, chưa xong idempotent |

(Cycle time tính cả ngày bắt đầu và ngày xong.)

**Bước 2: tìm ý** theo ba cột:

| Giữ (làm tốt) | Bỏ / sửa (chưa tốt) | Thử (sprint sau) |
|---|---|---|
| WIP = 1 gần như suốt sprint; không nhánh nào sống quá 3 ngày | SEAT-03 viết code trước rồi mới nghĩ test biên, nên kẹt ở all-or-nothing | Viết danh sách test Given–When–Then vào issue **trước** khi chuyển sang In Progress |
| Daily ghi ra file giúp thấy sớm SEAT-04 không kịp | Planning không xét SEAT-03 là story lớn nhất nằm giữa đường găng | Story ≥ 5 SP làm **sớm** trong sprint, khi còn thời gian xoay xở |

**Bước 3: chọn 1–2 hành động**, viết sao cho **đo được** ở retro sau:

> **Hành động S3:** Mỗi story, trước khi vào In Progress, có danh sách test Given–When–Then trong issue (tối đa 15 phút viết). **Đo:** cuối S3, đếm số story có danh sách test trước khi code / tổng số story.

Một hành động mơ hồ như "cẩn thận hơn" hay "code nhanh hơn" không đo được, nên retro sau không biết nó có tác dụng không.

**Bước 4: ghi lại.** Backlog yêu cầu `docs/retro/m0.md` ở DOC-04. Bạn có thể ghi mỗi sprint một mục trong file đó, gồm: sprint goal, đạt hay không, velocity, bảng giữ/bỏ/thử, hành động và kết quả đo của hành động sprint trước.

> ✅ **Tự kiểm tra 3:** cuối sprint, SEAT-04 "xong 90%". Có cộng 3 × 90% = 2,7 SP vào velocity không? Vì sao?
> <details><summary>Đáp án</summary>Không. Chỉ story đạt Definition of Done mới tính. "90%" là con số ước đoán, phần còn lại thường là phần khó (test biên, idempotent). Tính điểm một phần làm velocity đẹp giả, và sprint sau lập kế hoạch sai.</details>

---

## 4. Kanban: quản lý luồng thay vì quản lý lịch

### 4.1. Trực giác: quầy phở buổi sáng

Một quán phở có ba trạm: **nhận order → trụng bánh, chan nước → bưng ra**. Bếp chỉ có 4 nồi trụng. Nếu nhân viên nhận order cứ nhận vô tội vạ, 20 tô xếp hàng ở trạm trụng, khách chờ 30 phút, tô nào cũng nguội dần. Nếu quy định "trạm trụng tối đa 4 tô; đầy thì thu ngân ngừng nhận order mới, sang phụ bưng", thì mỗi tô ra nhanh và nóng.

Đó là toàn bộ ý tưởng của Kanban. Chữ "kanban" trong tiếng Nhật nghĩa là thẻ hoặc bảng hiệu, xuất phát từ hệ thống sản xuất của Toyota: trạm sau "kéo" việc từ trạm trước khi có chỗ, thay vì trạm trước "đẩy" việc xuống.

### 4.2. Các thực hành cốt lõi

1. **Trực quan hóa luồng việc:** mỗi việc là một thẻ, mỗi bước là một cột.
2. **Giới hạn WIP** (work in progress, số việc đang làm dở): mỗi cột tối đa N thẻ. Đầy thì **không kéo thêm**, mà giúp đẩy thẻ đang dở đi tiếp.
3. **Quản lý luồng:** đo và cải thiện thời gian một việc đi hết board.
4. **Chính sách rõ ràng:** mỗi cột có điều kiện vào, điều kiện ra, ghi ngay trên board.
5. **Cải tiến liên tục** dựa trên số đo, không có sprint cố định.

Khẩu hiệu hay dùng: **"Ngừng bắt đầu, bắt đầu hoàn thành"** (stop starting, start finishing).

### 4.3. Vì sao giới hạn WIP làm việc xong nhanh hơn? Mô phỏng

Ba story A, B, C, mỗi cái cần đúng **2 ngày làm tập trung**. So hai cách:

**WIP = 1:** làm xong A rồi mới tới B.

```
Ngày:      1    2    3    4    5    6
A        [██] [██]                          xong cuối ngày 2
B                  [██] [██]                xong cuối ngày 4
C                            [██] [██]      xong cuối ngày 6
```

**WIP = 3:** làm xen kẽ, mỗi ngày chia đều 1/3 cho mỗi story.

```
Ngày:      1    2    3    4    5    6
A        [▒ ] [▒ ] [▒ ] [▒ ] [▒ ] [▒ ]      xong cuối ngày 6
B        [▒ ] [▒ ] [▒ ] [▒ ] [▒ ] [▒ ]      xong cuối ngày 6
C        [▒ ] [▒ ] [▒ ] [▒ ] [▒ ] [▒ ]      xong cuối ngày 6
```

| | WIP = 1 | WIP = 3 |
|---|---|---|
| Story đầu tiên xong | Ngày 2 | Ngày 6 |
| Cycle time trung bình | (2 + 2 + 2) / 3 = **2 ngày** | (6 + 6 + 6) / 3 = **6 ngày** |
| Thông lượng | 3 story / 6 ngày = 0,5 story/ngày | 0,5 story/ngày |

Cùng tổng công sức, cùng thông lượng, nhưng WIP = 3 làm mỗi story **chờ gấp 3 lần**, và không có gì để demo cho tới ngày 6. Đó là **trường hợp tốt nhất**. Thực tế còn tệ hơn vì mỗi lần chuyển việc phải "nạp lại" ngữ cảnh vào đầu (giống chi phí context switch của CPU ở [G0.14](../gd0-nen-tang/14-he-dieu-hanh.md)), và ba nhánh Git sống 6 ngày thì dễ xung đột.

### 4.4. Bên trong: định luật Little

Con số ở trên không phải trùng hợp. Định luật Little (John Little chứng minh năm 1961, ban đầu cho hàng đợi) nói rằng, với một hệ thống ổn định:

```
                         WIP trung bình
Cycle time trung bình = ─────────────────────
                        Thông lượng trung bình
```

Kiểm tra với mô phỏng: WIP = 1, thông lượng 0,5 story/ngày → cycle time = 1 / 0,5 = **2 ngày**. WIP = 3 → 3 / 0,5 = **6 ngày**. Khớp.

Ý nghĩa: khi thông lượng không tăng được (bạn chỉ có ngần ấy giờ mỗi ngày), **cách duy nhất để rút ngắn thời gian chờ là giảm WIP**. Làm nhiều việc cùng lúc không làm bạn nhanh hơn; nó chỉ làm mọi việc chờ lâu hơn.

Điều kiện để công thức đúng: hệ thống tương đối ổn định, tức số việc vào và ra xấp xỉ nhau, việc vào board thì cuối cùng sẽ ra (không bị bỏ dở mãi). Dùng nó để **suy luận về xu hướng**, không phải để tính chính xác từng ngày.

### 4.5. Bốn số đo luồng

| Số đo | Định nghĩa | Cách đo trên board TicketHub |
|---|---|---|
| **WIP** | Số thẻ đã bắt đầu nhưng chưa Done | Đếm thẻ ở In Progress + Review |
| **Thông lượng** (throughput) | Số thẻ Done trong một khoảng thời gian | Đếm issue đóng mỗi tuần |
| **Cycle time** | Từ lúc bắt đầu làm (vào In Progress) tới Done | Ngày đóng issue − ngày chuyển sang In Progress |
| **Tuổi của việc** (work item age) | Thẻ đang dở đã nằm bao lâu kể từ khi bắt đầu | Nhìn thẻ In Progress lâu nhất mỗi sáng |

**Lead time** thường tính từ lúc yêu cầu được **tạo** (vào Backlog) tới Done, nên luôn dài hơn hoặc bằng cycle time. Các công ty định nghĩa hai từ này hơi khác nhau; khi làm việc với team mới, hãy hỏi họ tính từ cột nào.

**Tuổi của việc** là số đo đáng nhìn nhất hằng ngày: nó cảnh báo **trước khi** việc trễ. Ở sprint mẫu, SEAT-03 đến ngày 7 đã 3 ngày tuổi mà chưa có dấu hiệu xong, trong khi các story khác đều xong trong 2–3 ngày. Đó là tín hiệu để hành động, và daily ngày 7 đã hành động.

> ✅ **Tự kiểm tra 4:** trong một tháng, bạn đóng 8 story; trung bình lúc nào cũng có 2 story đang dở (In Progress + Review). Cycle time trung bình khoảng bao nhiêu?
> <details><summary>Đáp án</summary>Thông lượng ≈ 8 story / 30 ngày ≈ 0,27 story/ngày. Cycle time ≈ 2 / 0,27 ≈ 7,5 ngày. Nếu giảm WIP xuống 1 mà thông lượng giữ nguyên, cycle time còn khoảng 3,75 ngày.</details>

---

## 5. Scrum, Kanban, hay lai?

### 5.1. So sánh

| | Scrum | Kanban |
|---|---|---|
| Nhịp | Sprint độ dài cố định | Liên tục, không có sprint |
| Cam kết | Sprint goal cho mỗi sprint | Giới hạn WIP, cam kết theo từng việc |
| Trách nhiệm | Product Owner, Scrum Master, Developers | Không quy định; dùng vai trò sẵn có |
| Thay đổi giữa chừng | Không làm hỏng sprint goal; việc mới chờ sprint sau | Bất cứ lúc nào có chỗ trống trong cột |
| Số đo chính | Velocity, burndown, sprint goal đạt hay không | WIP, cycle time, thông lượng, tuổi của việc |
| Hợp với | Phát triển tính năng có thể lên kế hoạch 1–4 tuần | Hỗ trợ, vận hành, sửa lỗi; việc đến không đoán trước |

### 5.2. Scrumban

Rất nhiều team dùng **Scrumban**: giữ sprint, planning, review, retro của Scrum, **cộng** board có giới hạn WIP và số đo luồng của Kanban. TicketHub chính là dạng này: sprint 2 tuần, có sprint goal, nhưng board có WIP limit.

### 5.3. Scrum cho người làm một mình: giữ gì, bỏ gì?

| Thành phần | Giữ hay bỏ | Lý do |
|---|---|---|
| Sprint 2 tuần + sprint goal | Giữ | Tạo nhịp và tiêu chí chọn việc |
| Planning | Giữ, rút ngắn | Vẫn cần chọn việc theo velocity và phụ thuộc |
| Daily | Giữ dạng 3 dòng viết | Không ai hỏi bạn, nên phải tự viết ra mới thấy mình kẹt |
| Review | Giữ, quay video | So sánh qua các sprint; tập trình bày cho phỏng vấn |
| Retro | **Bắt buộc giữ** | Không có đồng nghiệp góp ý, retro là kênh cải tiến duy nhất |
| Planning poker | Biến đổi | Không có ai để cùng lật bài; xem cách ước lượng một mình ở [G2.05](05-uoc-luong.md) |

---

## 6. Definition of Ready và Definition of Done

### 6.1. Definition of Done: thanh chất lượng chung

DoD trả lời "thế nào là **xong thật**". Nó áp dụng cho **mọi** story, khác với acceptance criteria chỉ áp dụng cho một story. DoD của TicketHub ([backlog mục 3](../../TicketHub-M0-Backlog.md#3-definition-of-ready--definition-of-done)):

- Code trên nhánh riêng, merge qua PR (kể cả làm một mình)
- Tự review PR theo checklist
- Có unit test; toàn bộ test pass trên CI
- Lint/format sạch
- Ghi Big-O cho thao tác chính (story thuộc epic SEAT)
- Cập nhật README/CHANGELOG nếu người dùng thấy thay đổi
- Commit theo Conventional Commits

| | Acceptance criteria | Definition of Done |
|---|---|---|
| Phạm vi | Một story | Mọi story |
| Trả lời | Story này làm **đúng thứ cần** chưa? | Story này đạt **chất lượng chung** chưa? |
| Ví dụ | "Hold hết hạn thì ghế về AVAILABLE" | "CI xanh, có test lỗi và biên" |

Nhiều mục DoD của TicketHub được **tự động hóa**: CI chạy test, Spotless, Checkstyle; Git hook kiểm tra commit message; PR template nhắc checklist. Tự động hóa DoD là cách tốt nhất để không "quên" nó lúc vội.

### 6.2. Definition of Ready: hữu ích nhưng đừng thành cổng

DoR không có trong Scrum Guide; nó là thực hành bổ sung. Nó giúp tránh kéo vào sprint một story còn mơ hồ. Nhưng nếu DoR quá dài ("phải có thiết kế chi tiết, mockup, đặc tả API..."), nó biến thành một **cổng duyệt kiểu Waterfall** trước mỗi story. DoR của TicketHub chỉ có 4 dòng, đó là mức vừa phải. Form **Story** trong `.github/ISSUE_TEMPLATE/story.yml` có sẵn 4 ô DoR để tích.

---

## 7. Luyện tập

### Bài 1: lập kế hoạch Sprint 3

Dữ liệu: velocity S1 = 16, S2 = 16 (theo kịch bản mục 3). SEAT-04 quay về backlog, phần còn lại ước lượng lại là 2 SP. Kế hoạch backlog cho S3: SEAT-05 (5, P0), CONC-01 (3, P0), CONC-02 (5, P0), SEAT-06 (3, P1), SEAT-07 (3, P1), INF-07 (3, P1).

Hãy viết: (a) sprint goal; (b) danh sách cam kết và stretch, tổng SP; (c) thứ tự làm, có lý do.

<details>
<summary>💡 Gợi ý</summary>

Tổng kế hoạch backlog S3 là 22 SP, cộng SEAT-04 là 24, trong khi velocity là 16. Ưu tiên P0. Nhìn phụ thuộc: CONC-02 cần CONC-01; SEAT-04 nằm trên luồng đặt vé mà CONC sẽ thử tải. Story lớn nên làm sớm (bài học retro S2).

</details>

<details>
<summary>Đáp án mẫu</summary>

(a) **Sprint goal S3:** *"Hoàn tất luồng đặt vé (xác nhận, hủy, idempotent) và chứng minh 100 người cùng giữ A1 thì đúng 1 người thành công; khách được gợi ý N ghế liền nhau."*

(b) Cam kết: SEAT-04 (2) + CONC-01 (3) + CONC-02 (5) + SEAT-05 (5) = **15 SP**. Stretch: INF-07 (3). SEAT-06, SEAT-07 dời sang S4 hoặc xét lại ở planning S4.

(c) Thứ tự: SEAT-04 trước (nhỏ, đang nóng, hoàn tất luồng đặt vé) → CONC-01 (tái hiện race) → CONC-02 (sửa, 5 SP, làm sớm khi còn thời gian) → SEAT-05 (5 SP, độc lập, làm sau cũng được) → INF-07 nếu còn thời gian.

Lựa chọn khác vẫn đúng nếu có lý do. Ví dụ: đưa SEAT-05 lên trước CONC vì nó độc lập và bạn đang "nóng" phần thuật toán. Điều không đúng là cam kết cả 24 SP khi velocity là 16 mà không nói rõ rủi ro.

</details>

### Bài 2: đọc board

Giới hạn WIP: In Progress ≤ 1, Review ≤ 1. Sáng nay board như sau. Bạn làm gì đầu tiên, và vì sao?

```
| Ready              | In Progress | Review            | Done   |
| SEAT-05, INF-07    | CONC-02     | CONC-01 (CI đỏ)   | SEAT-04|
```

<details>
<summary>Đáp án</summary>

Sửa CI cho CONC-01 trước. Kanban đọc board **từ phải sang trái**: thẻ gần Done nhất được ưu tiên, vì đẩy nó qua là có giá trị ngay và giải phóng cột Review. Hơn nữa CONC-02 phụ thuộc CONC-01: nếu CONC-01 còn đỏ, code CONC-02 đang xây trên nền chưa chắc chắn. Không kéo SEAT-05 vào, vì In Progress đã đủ 1.

</details>

### Bài 3: định luật Little

Dữ liệu 4 tuần của bạn: đóng 6 story; WIP trung bình 3. (a) Cycle time trung bình? (b) Nếu giữ WIP = 1 và thông lượng không đổi, cycle time còn bao nhiêu? (c) Vì sao thực tế thông lượng thường **tăng nhẹ** khi giảm WIP?

<details>
<summary>Đáp án</summary>

(a) Thông lượng = 6 / 28 ngày ≈ 0,21 story/ngày. Cycle time ≈ 3 / 0,21 ≈ 14 ngày.
(b) 1 / 0,21 ≈ 4,7 ngày.
(c) Bớt chi phí chuyển ngữ cảnh, bớt xung đột Git do nhánh sống ngắn, phát hiện vướng sớm hơn vì chỉ có một việc để nhìn. Công sức dành cho "nạp lại ngữ cảnh" được dùng để làm việc thật.

</details>

### Bài 4: retro Sprint 1

Viết retro cho Sprint 1 thật của bạn (7 story, 16 SP: INF-01 → INF-05, DOM-01, DOM-02) theo khung mục 3.6: bảng dữ liệu, giữ/bỏ/thử, **một** hành động đo được.

<details>
<summary>Đáp án mẫu</summary>

| Giữ | Bỏ / sửa | Thử |
|---|---|---|
| CI và bảo vệ nhánh có từ story đầu tiên; mọi thay đổi đi qua PR | Nhiều phần hạ tầng (Maven plugin, workflow CI) làm theo hướng dẫn mà chưa hiểu sâu từng dòng | Mỗi story: đọc bài học ở cột "Học trước" **trước** khi code |
| Glossary có trước code, nên tên class khớp nghiệp vụ | Không ghi thời gian từng story, nên không tính được cycle time | Ghi ngày chuyển In Progress và ngày Done cho mỗi story |

**Hành động S2:** mỗi story ghi ngày bắt đầu và ngày Done vào issue. **Đo:** cuối S2, tính được cycle time cho 100% story đã Done.

Retro của bạn sẽ khác. Kiểm tra lại: hành động có **đo được** không? Có **đúng một hai** hành động, không phải mười?

</details>

### Bài 5: chính sách cho từng cột

Viết điều kiện **ra** (exit criteria) cho mỗi cột của board TicketHub, sao cho người khác nhìn board là biết một thẻ được phép đi tiếp khi nào.

<details>
<summary>Đáp án mẫu</summary>

| Cột | Được chuyển sang cột sau khi |
|---|---|
| Backlog | Đạt Definition of Ready: có mô tả, AC kiểm tra được, có SP, không bị chặn |
| Ready | Có chỗ trống ở In Progress (WIP < 1); đã tạo nhánh `<type>/<STORY-ID>-<mô-tả>` |
| In Progress | Code và test xong trên máy, `./mvnw verify` xanh, đã mở PR theo template |
| Review | CI xanh, tự review đủ checklist, squash merge (issue tự đóng) |
| Done | (cột cuối) |

</details>

---

## 8. Áp dụng vào TicketHub: board và nhịp sprint (INF-06)

Story INF-06 yêu cầu: board Kanban `Backlog → Ready → In Progress → Review → Done`, mỗi story là một issue có label epic và priority, có milestone `M0`. README đã mô tả luồng: chọn thẻ ở Ready, chuyển sang In Progress, tạo nhánh, mở PR, CI xanh thì squash merge, issue tự đóng và thẻ tự sang Done.

### 8.1. Quyết định thiết kế

| Quyết định | Lý do | Phương án đã cân nhắc |
|---|---|---|
| Năm cột như backlog, **không thêm** cột "Testing" | Test nằm trong In Progress (TDD) và CI; cột riêng sẽ khuyến khích "code xong rồi mới test" | Thêm cột Testing: loại |
| WIP: In Progress ≤ 1, Review ≤ 1 | Một người làm; định luật Little (mục 4.4) | WIP = 2 để "có việc làm khi chờ CI": loại, vì CI chỉ mất vài phút |
| Dùng **giới hạn cột** của board view trong GitHub Projects | Hiển thị số thẻ trên giới hạn ở đầu cột; GitHub **không chặn** khi vượt, nên vẫn cần kỷ luật | Không đặt giới hạn: loại, vì vượt WIP sẽ không ai thấy |
| Thêm trường **Iteration** (2 tuần) và trường số **SP** | Lọc theo sprint, cộng SP để tính velocity | Ghi sprint trong tiêu đề: loại, không lọc được |
| Tự động hóa: issue đóng / PR merge → Done; PR mở → Review (như ADR-0001 mô tả) | Board luôn phản ánh sự thật mà không phải kéo tay | Kéo tay: dễ quên, board sai thì mất "minh bạch" |
| Ghi chính sách cột (bài 5) vào mô tả project hoặc README | Chính sách phải **nhìn thấy được** mới là chính sách | Để trong đầu: loại |

### 8.2. Checklist làm INF-06

- [ ] Tạo issue cho mọi story còn lại của backlog bằng form **Story** (Story ID, epic, ưu tiên, SP, AC, DoR)
- [ ] Gắn label epic (`INF`, `DOM`, `SEAT`, `CONC`, `DOC`) và priority (`P0`, `P1`, `P2`)
- [ ] Tạo milestone `M0`, gán cho mọi issue
- [ ] Board view có 5 cột theo trường Status, đặt giới hạn cột cho In Progress và Review
- [ ] Trường Iteration 2 tuần; gán story của sprint hiện tại
- [ ] Kiểm tra tự động hóa: mở PR có `Closes #<issue>`, merge, xem thẻ có tự sang Done không

### 8.3. Nhịp sprint đề xuất cho phần còn lại của M0

| Thời điểm | Việc | Đầu ra |
|---|---|---|
| Ngày 1, đầu buổi | Planning (30–45 phút) | Sprint goal; Iteration gán cho story cam kết và stretch |
| Mỗi buổi làm | Daily 3 dòng (5 phút) | Nhật ký; quyết định khi vướng |
| Mỗi sáng | Nhìn **tuổi** thẻ In Progress | Hành động nếu một thẻ quá 1,5 lần cycle time thường lệ |
| Ngày cuối | Review (quay màn hình) + retro | Video demo; mục retro trong `docs/retro/m0.md`; velocity |

---

## 9. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Daily thành buổi báo cáo 45 phút | Mục đích là chỉnh kế hoạch hướng tới sprint goal, không phải báo cáo | 15 phút; vấn đề cần bàn sâu thì tách riêng sau daily |
| Bỏ retro vì "bận" | Mất kênh cải tiến duy nhất; sprint sau lặp lỗi cũ | Retro ngắn còn hơn không retro; luôn có 1 hành động đo được |
| Sprint goal là danh sách story | Không giúp chọn khi phải bỏ bớt việc | Một câu về giá trị, kiểm chứng được bằng demo |
| Cộng điểm cho story "xong 90%" | Velocity ảo, kế hoạch sprint sau sai | Chưa đạt DoD thì về backlog, ước lượng lại phần còn lại |
| Cột In Progress có 5 thẻ | Little: cycle time tăng tỉ lệ với WIP | Giới hạn WIP; đọc board từ phải sang trái |
| Thêm việc vào sprint liên tục | Phá sprint goal, burndown mất nghĩa | Việc mới vào Product Backlog; việc khẩn thật sự thì Product Owner xét đổi goal |
| Cam kết vượt xa velocity "cho có động lực" | Trễ thành thói quen; mất niềm tin vào kế hoạch | Cam kết theo velocity, phần thêm để stretch |
| Coi burndown đẹp là sprint tốt | Burndown không đo chất lượng | DoD và CI giữ chất lượng |
| Bê nguyên Scrum của team 7 người cho người làm một mình | Nhiều nghi thức không còn ý nghĩa | Giữ mục đích của từng sự kiện, đổi hình thức (mục 5.3) |

---

## 10. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Kể các sự kiện của Scrum và mục đích của từng sự kiện.</summary>

Sprint là vòng chứa mọi sự kiện, tối đa một tháng. Sprint Planning trả lời vì sao sprint có giá trị (sprint goal), làm gì và làm thế nào. Daily Scrum 15 phút để kiểm tra tiến độ hướng tới sprint goal và chỉnh kế hoạch. Sprint Review để kiểm tra Increment với stakeholder và cập nhật Product Backlog. Retrospective để cải tiến cách làm việc. Mỗi sự kiện là một điểm "kiểm tra và thích nghi" theo tinh thần thực nghiệm.

</details>

<details>
<summary><b>Q2.</b> Khác nhau giữa Sprint Review và Retrospective?</summary>

Review nhìn vào **sản phẩm**: đã làm được gì, có đúng thứ người dùng cần không, backlog cần đổi gì. Retro nhìn vào **cách làm**: quy trình, công cụ, phối hợp; chọn vài cải tiến cho sprint sau.

</details>

<details>
<summary><b>Q3.</b> Vì sao phải giới hạn WIP? Giải thích bằng số.</summary>

Theo định luật Little, cycle time trung bình bằng WIP trung bình chia thông lượng. Thông lượng của team bị giới hạn bởi năng lực, nên tăng WIP chỉ làm cycle time tăng theo. Ví dụ ba việc mỗi việc 2 ngày: làm lần lượt thì cycle time trung bình 2 ngày, làm xen kẽ thì 6 ngày, cùng thông lượng. Thực tế xen kẽ còn tệ hơn vì chi phí chuyển ngữ cảnh.

</details>

<details>
<summary><b>Q4.</b> Khi nào chọn Kanban thay vì Scrum?</summary>

Khi việc đến liên tục và khó đoán, ưu tiên đổi theo ngày: hỗ trợ khách hàng, vận hành, sửa lỗi production. Khi đó cam kết một sprint goal 2 tuần không có ý nghĩa. Scrum hợp khi phát triển tính năng có thể lên kế hoạch vài tuần và cần nhịp demo đều đặn. Nhiều team dùng Scrumban: sprint và retro của Scrum, cộng WIP limit và số đo luồng của Kanban.

</details>

<details>
<summary><b>Q5.</b> Cuối sprint còn một story chưa xong. Bạn xử lý thế nào?</summary>

Không tính điểm một phần. Story quay về Product Backlog; ở planning sau, ước lượng lại phần còn lại và Product Owner quyết định có đưa vào sprint tới không. Ở retro, tìm nguyên nhân: story quá lớn, ước lượng thiếu, bị chặn, hay cam kết vượt velocity. Rồi chọn một hành động cụ thể cho sprint sau.

</details>

---

## 11. Ôn tập

### 11.1. Tóm tắt

- Scrum dựa trên thực nghiệm: minh bạch, kiểm tra, thích nghi. Ba trách nhiệm, ba artifact (mỗi cái một cam kết), năm sự kiện.
- Mỗi sự kiện chữa một bệnh: planning (thiếu mục tiêu), daily (biết trễ quá muộn), review (làm sai thứ cần), retro (lặp lỗi cũ).
- Chỉ việc đạt DoD mới thuộc Increment; không tính điểm một phần.
- Burndown đi bậc thang; đoạn đi ngang dài là dấu hiệu story quá lớn hoặc đang kẹt.
- Kanban: trực quan hóa, giới hạn WIP, quản lý luồng, chính sách rõ ràng. Định luật Little: cycle time = WIP / thông lượng.
- TicketHub dùng Scrumban: sprint 2 tuần + board 5 cột có WIP limit = 1.

### 11.2. Flashcard

| Hỏi | Đáp |
|---|---|
| Ba trụ cột của Scrum? | Minh bạch, kiểm tra, thích nghi |
| Cam kết đi kèm Sprint Backlog? | Sprint Goal |
| Cam kết đi kèm Increment? | Definition of Done |
| Daily Scrum kéo dài bao lâu? | 15 phút |
| Story point có trong Scrum Guide không? | Không, là thực hành bổ sung |
| Định luật Little? | Cycle time trung bình = WIP trung bình / thông lượng trung bình |
| Đọc board Kanban theo chiều nào? | Từ phải sang trái: ưu tiên thẻ gần Done |
| Cycle time khác lead time? | Cycle time tính từ lúc bắt đầu làm; lead time từ lúc yêu cầu được tạo |
| DoD khác acceptance criteria? | DoD cho mọi story; AC cho một story |

### 11.3. Tự giải thích (Feynman)

Không nhìn bài, giải thích cho một người bạn: **"Vì sao làm ba việc cùng lúc lại khiến mỗi việc xong chậm hơn, dù tổng công sức như nhau?"** Dùng ví dụ quán phở hoặc mô phỏng A, B, C. Nếu bạn tự viết ra được công thức Little từ ví dụ, là bạn đã hiểu bài.

## Đọc thêm

- *The Scrum Guide* (Schwaber & Sutherland, bản 2020), scrumguides.org: dưới 15 trang, đọc trọn một lần.
- *The Kanban Guide* (Vacanti & Coleman), kanbanguides.org: ngắn, định nghĩa các số đo luồng.
- David J. Anderson, *Kanban: Successful Evolutionary Change for Your Technology Business*.
- Dominica DeGrandis, *Making Work Visible*: vì sao WIP cao là "kẻ trộm thời gian".
- Tài liệu GitHub: "Planning and tracking with Projects" (trường Iteration, board layout, giới hạn cột, built-in workflows).
