# G1.07 — IDE và debugger

> Mức: 🟢 · Đọc trong: 35 phút · Học trước: SEAT-01 · Roadmap: GĐ1 "IDE & debugger: breakpoint, step, watch"

## Vì sao cần?

Người mới tìm lỗi bằng cách rải `System.out.println` khắp nơi, chạy lại, đoán, rồi lại thêm `println`. **Debugger** cho phép **dừng chương trình ở bất kỳ dòng nào** và nhìn mọi biến lúc đó, đi từng bước. Một lỗi mất 1 giờ đoán có thể chỉ mất 5 phút với debugger.

## 1. IDE

TicketHub dùng được với **IntelliJ IDEA** (Community miễn phí, phổ biến nhất cho Java) hoặc **VS Code** + "Extension Pack for Java".

Mở project: **Open** thư mục chứa `pom.xml` → IDE tự nhận là project Maven.

Phím tắt đáng học đầu tiên (IntelliJ, Windows):

| Việc | Phím |
|---|---|
| Tìm mọi thứ | `Shift` `Shift` |
| Đi tới định nghĩa | `Ctrl+B` hoặc `Ctrl+Click` |
| Ai đang gọi method này? | `Alt+F7` |
| Đổi tên an toàn (mọi nơi) | `Shift+F6` |
| Gợi ý sửa nhanh | `Alt+Enter` |
| Format | `Ctrl+Alt+L` |
| Chạy test tại con trỏ | `Ctrl+Shift+F10` |

**Đổi tên bằng IDE** (refactor) thay vì tìm-thay thủ công: IDE hiểu code, không đổi nhầm chuỗi trùng tên ([G1.09](09-refactoring.md)).

## 2. Debugger: các khái niệm

| Khái niệm | Ý nghĩa |
|---|---|
| **Breakpoint** | Điểm dừng: chương trình chạy tới dòng này thì đứng lại |
| **Step Over** (F8) | Chạy dòng hiện tại, sang dòng tiếp (không đi vào method được gọi) |
| **Step Into** (F7) | Đi **vào trong** method được gọi |
| **Step Out** (Shift+F8) | Chạy hết method hiện tại, quay về nơi gọi |
| **Resume** (F9) | Chạy tiếp tới breakpoint sau |
| **Variables** | Xem mọi biến cục bộ, trường của đối tượng |
| **Watch** | Theo dõi một biểu thức bạn tự viết (`seat.status() == HELD`) |
| **Evaluate** (Alt+F8) | Chạy thử một biểu thức ngay lúc đang dừng |
| **Call stack / Frames** | Chuỗi các method đã gọi tới chỗ này ([G0.14](../gd0-nen-tang/14-he-dieu-hanh.md)) |

## 3. Quy trình gỡ lỗi

1. **Tái hiện** lỗi bằng một **test** (cách tốt nhất) hoặc lệnh CLI cụ thể.
2. **Đặt giả thuyết**: "Mình nghĩ `seat(C7)` trả nhầm ghế C6."
3. **Đặt breakpoint** ở chỗ kiểm chứng giả thuyết.
4. **Debug test** (nút con bọ cạnh tên test).
5. Khi dừng: xem biến. Đúng như nghĩ? Sai ở đâu?
6. Step Into/Over để đi theo luồng.
7. Tìm ra nguyên nhân → **giữ lại test** làm test hồi quy → sửa → test xanh.

### Ví dụ: lỗi lệch một trong SEAT-01

Test `seat("C7")` trả về ghế có mã C8. Đặt breakpoint ở:
```java
int n = code.number();      // ← breakpoint
return grid[r][n];
```
Dừng lại thấy `n = 7`. Mảng bắt đầu từ 0 nên ghế số 7 phải là chỉ số 6 → thiếu `- 1` ([G0.05](../gd0-nen-tang/05-mang-danh-sach.md)).

## 4. Breakpoint nâng cao

- **Conditional breakpoint**: chỉ dừng khi điều kiện đúng (chuột phải vào breakpoint → Condition: `code.row() == 'Z'`). Cứu tinh khi lỗi chỉ xảy ra ở lần lặp thứ 9.999.
- **Exception breakpoint**: dừng ngay khi một loại lỗi bị ném (`Run → View Breakpoints → + → Java Exception Breakpoints → SeatNotAvailableException`).
- **Logpoint** (non-suspending): in ra một biểu thức mà không dừng, không phải sửa code.

## 5. Debug app chạy bằng Maven

```bash
./mvnw -q compile exec:java -Dexec.args="seat map e1"   # chạy bình thường
```
Cách đơn giản hơn: chạy class `TicketHubApp` trực tiếp từ IDE, cấu hình **Program arguments** = `seat map e1`, rồi bấm Debug.

Debug từ xa (máy chủ, container): chạy JVM với `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005` rồi IDE **Attach** vào cổng 5005. Không bật trên production.

## 6. Debug concurrency: cẩn thận

Breakpoint **làm thay đổi thời điểm** chạy giữa các thread → race condition có thể **biến mất** khi debug (gọi là "Heisenbug"). Với CONC-01:
- Đặt breakpoint chế độ **Suspend: Thread** (chỉ dừng thread chạm tới) thay vì All.
- Ưu tiên log có tên thread + test chạy lặp nhiều lần ([G0.15](../gd0-nen-tang/15-concurrency.md)).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Đoán và sửa lung tung khi chưa tái hiện được lỗi | Tái hiện bằng test trước |
| Để lại `System.out.println` debug trong code | Xóa trước khi commit (Checkstyle có thể bắt) |
| Step Into vào code thư viện và lạc | Step Out; cấu hình bỏ qua package thư viện |
| Sửa xong không giữ test | Lỗi quay lại lúc nào không hay |

## Tóm tắt

- IDE: điều hướng code, refactor an toàn, chạy test nhanh.
- Debugger: breakpoint → xem biến → step từng bước → tìm nguyên nhân.
- Quy trình: tái hiện bằng test → giả thuyết → kiểm chứng bằng debugger → sửa → giữ test.

## Bài tập

1. Đặt breakpoint trong `Seat.transition`, debug một test trong `SeatTransitionTest`. Xem giá trị `expected`, `target`, `status` lúc dừng.
2. Đặt conditional breakpoint trong vòng lặp của `SeatTransitionTest.MATRIX` để chỉ dừng ở trường hợp `from == BOOKED`.
3. Bật exception breakpoint cho `InvalidSeatTransitionException` và chạy toàn bộ `SeatTransitionTest`. Nó dừng bao nhiêu lần?

<details>
<summary>Xem đáp án</summary>

1. Ví dụ với `confirm()` trên ghế HELD: `expected = HELD`, `target = BOOKED`, `status = HELD`.
2. Condition: `testCase.from() == SeatStatus.BOOKED` (tên biến tùy cách viết test).
3. **6 lần** (nếu mỗi ô ma trận chạy một lần). Ma trận có 12 ô, 4 ô hợp lệ, còn 8 ô lỗi. Trong 8 ô đó, 2 ô `HOLD` trên ghế HELD/BOOKED ném `SeatNotAvailableException`. 6 ô còn lại (CONFIRM, RELEASE, CANCEL sai trạng thái) ném `InvalidSeatTransitionException`.

</details>

## Đọc thêm

- jetbrains.com/help/idea/debugging-code.html
- *Debugging* (David Agans): 9 quy tắc gỡ lỗi
