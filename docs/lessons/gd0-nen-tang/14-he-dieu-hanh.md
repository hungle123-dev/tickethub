# G0.14 — Hệ điều hành: process, thread, bộ nhớ, I/O

> Mức: 🟢 · Đọc trong: 40 phút · Học trước: CONC-01 · Roadmap: GĐ0 "Hệ điều hành: process vs thread, memory, scheduling, I/O"

## Vì sao cần?

Code của bạn không chạy "trong không khí": nó chạy trong một **process** do hệ điều hành quản lý, dùng **bộ nhớ** và **CPU** được chia cho nó. Khi app chậm, treo, hết bộ nhớ, hay hai người cùng mua một ghế, nguyên nhân thường nằm ở tầng này.

## 1. Process và thread

Hình dung: **nhà hàng**.
- **Process** = một nhà hàng: có bếp, kho, tiền riêng. Nhà hàng này không lấy được nguyên liệu của nhà hàng khác.
- **Thread** = một đầu bếp trong nhà hàng: nhiều đầu bếp **dùng chung bếp và kho**.

| | Process | Thread |
|---|---|---|
| Bộ nhớ | Riêng, cách ly | **Chia sẻ** heap với các thread khác cùng process |
| Tạo mới | Tốn kém | Rẻ hơn |
| Một cái chết | Không ảnh hưởng process khác | Có thể kéo cả process |
| Giao tiếp | Qua mạng, file, pipe | Qua biến chung (nhanh nhưng **nguy hiểm**) |

Chạy `./mvnw exec:java` → một process Java (JVM), bên trong có nhiều thread (thread `main`, thread dọn rác GC...).

**Chia sẻ bộ nhớ** là lý do thread nhanh, và cũng là nguồn gốc của **race condition** ([G0.15](15-concurrency.md)).

## 2. Bộ nhớ của một chương trình Java

```
┌──────────────────────────┐
│ Stack (mỗi thread một cái) │  biến cục bộ, tham số, khung gọi hàm
├──────────────────────────┤
│ Heap (chung)               │  mọi đối tượng tạo bằng new
├──────────────────────────┤
│ Metaspace                  │  thông tin class
└──────────────────────────┘
```

```java
void hold(SeatCode code) {           // khung của hold() đẩy lên stack
  Seat seat = seatMap.seat(code);    // biến 'seat' (tham chiếu) nằm trên stack
                                     // đối tượng Seat nằm trên heap
}                                    // hàm xong: khung bị bỏ khỏi stack
```

- **Stack**: nhỏ (mặc định ~512KB–1MB mỗi thread), nhanh, tự dọn khi hàm trả về. Đệ quy quá sâu → **`StackOverflowError`**.
- **Heap**: lớn, chia sẻ giữa các thread. Đối tượng không còn ai tham chiếu sẽ được **Garbage Collector (GC)** dọn. Giữ tham chiếu mãi (ví dụ thêm vào một `static List` không bao giờ xóa) → **memory leak** → **`OutOfMemoryError`**.

Kích thước heap chỉnh bằng `-Xmx` (ví dụ `-Xmx512m`). Quan trọng khi chạy trong container ([G6.01](../gd6-devops/01-docker.md)).

## 3. Lập lịch (scheduling) và context switch

Máy có 8 lõi CPU nhưng hàng nghìn thread. Hệ điều hành **luân phiên** cho mỗi thread chạy một lát thời gian rất ngắn (vài mili giây), rồi **tạm dừng** nó để thread khác chạy. Việc đổi này gọi là **context switch**: lưu trạng thái thread cũ, nạp thread mới, tốn thời gian.

Hệ quả quan trọng cho concurrency: **thread có thể bị dừng ở bất kỳ dòng nào**, kể cả giữa "kiểm tra ghế trống" và "đánh dấu đã giữ". Bạn **không kiểm soát được** thứ tự chạy.

## 4. I/O: vì sao chương trình "chờ"

So sánh thời gian (con số làm tròn, để cảm nhận độ lớn):

| Thao tác | Thời gian | Nếu 1 lần đọc RAM = 1 giây |
|---|---|---|
| Đọc cache CPU | ~1 ns | 0,01 giây |
| Đọc RAM | ~100 ns | 1 giây |
| Đọc SSD | ~100 µs | ~17 phút |
| Gọi qua mạng trong cùng data center | ~0,5 ms | ~1,4 giờ |
| Gọi qua mạng sang lục địa khác | ~150 ms | ~17 ngày |

→ Phần lớn thời gian của một web server là **chờ I/O** (database, mạng), không phải tính toán. Đây là lý do cần cache ([G4.10](../gd4-backend/10-caching-redis.md)) và xử lý bất đồng bộ.

**Blocking I/O**: thread đứng chờ tới khi có dữ liệu, không làm gì khác.

## 5. Virtual thread (Java 21+)

Thread thường (platform thread) gắn 1-1 với thread của hệ điều hành → tốn bộ nhớ (~1MB stack), chỉ tạo được vài nghìn cái.

**Virtual thread** do JVM quản lý: rất nhẹ, tạo được **hàng triệu** cái. Khi một virtual thread chờ I/O, JVM cho thread khác dùng lõi CPU đó.

```java
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
  for (int i = 0; i < 100; i++) {
    executor.submit(() -> service.hold(eventId, A1));
  }
}
```

CONC-01 dùng đúng đoạn này để mô phỏng 100 người cùng giữ ghế A1.

⚠️ Virtual thread **không** sửa được race condition. Nó chỉ làm cho việc có nhiều thread trở nên rẻ hơn.

## 6. Khác: file descriptor, signal

- Mỗi file, socket mở ra chiếm một **file descriptor**; hệ điều hành giới hạn số lượng. Quên đóng → "Too many open files". Java: dùng `try-with-resources`.
- Bấm Ctrl+C gửi **signal** SIGINT; `docker stop` gửi SIGTERM. App nên **tắt êm (graceful shutdown)**: xử lý nốt request đang dở ([G6.03](../gd6-devops/03-moi-truong-12factor.md)).

## Trong TicketHub

- CONC-01: 100 thread (hoặc virtual thread) cùng giữ A1 trên **cùng một đối tượng `Seat` trong heap** → race condition.
- SEAT-09: BFS dùng queue thay vì đệ quy sâu, tránh `StackOverflowError` với sân lớn.
- M5: chỉnh `-Xmx` khi chạy trong Docker.

## Lỗi hay gặp

| Lỗi | Hậu quả |
|---|---|
| Nghĩ code chạy tuần tự từng dòng khi có nhiều thread | Race condition |
| `static` collection chỉ thêm không xóa | Memory leak |
| Không đóng file/socket | Hết file descriptor |
| Đệ quy sâu theo kích thước dữ liệu | `StackOverflowError` |
| Gọi I/O trong vòng lặp lớn | Chậm gấp nghìn lần tính toán |

## Tóm tắt

- Process có bộ nhớ riêng; các thread trong process **chia sẻ heap**.
- Stack: biến cục bộ, mỗi thread một cái. Heap: đối tượng, chung, GC dọn.
- Thread có thể bị dừng ở bất kỳ đâu → cần đồng bộ hóa.
- I/O chậm hơn tính toán hàng nghìn tới hàng triệu lần.

## Bài tập

1. Biến cục bộ `int count` trong một method có bị race condition khi nhiều thread gọi method đó không? Còn một trường `int count` của đối tượng dùng chung?
2. Vì sao đệ quy DFS trên lưới 2000×2000 có thể gây `StackOverflowError`, còn BFS với `ArrayDeque` thì không?
3. Một request tới TicketHub cần 3 truy vấn database (mỗi cái 2ms) và 0,1ms tính toán. Phần lớn thời gian ở đâu? Tối ưu chỗ nào trước?

<details>
<summary>Xem đáp án</summary>

1. Biến cục bộ: **không**, vì mỗi thread có stack riêng. Trường của đối tượng dùng chung: **có**, vì đối tượng nằm trên heap chung.
2. Đệ quy có thể sâu tới 4 triệu tầng, mỗi tầng một khung trên stack nhỏ. BFS lưu các ô chờ trong `ArrayDeque` nằm trên **heap** (lớn hơn nhiều).
3. Database: 6ms so với 0,1ms tính toán. Tối ưu I/O trước: gộp truy vấn, thêm index, cache.

</details>

## Đọc thêm

- *Operating Systems: Three Easy Pieces* (miễn phí tại ostep.org), phần Virtualization và Concurrency
- "Latency Numbers Every Programmer Should Know" (Jeff Dean)
- JEP 444: Virtual Threads
