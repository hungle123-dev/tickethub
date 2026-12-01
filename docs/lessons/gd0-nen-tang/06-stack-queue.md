# G0.06 — Stack và Queue

> Mức: 🟢 · Đọc trong: 25 phút · Học trước: SEAT-07 (hàng chờ), SEAT-08 (undo) · Roadmap: GĐ0 "Stack, queue"

## Vì sao cần?

Hai cấu trúc này mô tả **thứ tự xử lý**: cái vào sau ra trước (hoàn tác thao tác), hay ai đến trước được phục vụ trước (hàng chờ mua vé). Dùng sai thứ tự là người xếp hàng đầu tiên lại mua vé cuối cùng.

## 1. Stack: vào sau, ra trước (LIFO)

Hình dung: **chồng đĩa**. Đặt đĩa lên trên cùng, lấy cũng lấy đĩa trên cùng.

| Thao tác | Ý nghĩa | Big-O |
|---|---|---|
| `push(x)` | đặt lên đỉnh | O(1) |
| `pop()` | lấy ra từ đỉnh | O(1) |
| `peek()` | xem đỉnh, không lấy | O(1) |

Ứng dụng: **undo** (Ctrl+Z), nút Back của trình duyệt, kiểm tra ngoặc cân bằng, **call stack** khi gọi hàm (xem [G0.14](14-he-dieu-hanh.md)).

## 2. Queue: vào trước, ra trước (FIFO)

Hình dung: **hàng chờ mua vé**. Người đến trước đứng đầu, được phục vụ trước.

| Thao tác | Ý nghĩa | Big-O |
|---|---|---|
| `offer(x)` | vào cuối hàng | O(1) |
| `poll()` | người đầu hàng ra | O(1) |
| `peek()` | xem ai đứng đầu | O(1) |

Ứng dụng: hàng chờ (waitlist), xử lý công việc theo lượt, duyệt đồ thị theo chiều rộng (BFS, [G0.11](11-graph.md)), message queue ([G4.11](../gd4-backend/11-message-queue.md)).

## 3. Dùng gì trong Java?

```java
Deque<Command> undo = new ArrayDeque<>();   // làm stack
undo.push(cmd);
Command last = undo.pop();

Queue<CustomerId> waitlist = new ArrayDeque<>();   // làm queue
waitlist.offer(customer);
CustomerId next = waitlist.poll();   // null nếu rỗng
```

- **`ArrayDeque`** dùng được cho cả hai, nhanh hơn `Stack` và `LinkedList`.
- **Không dùng** class `Stack` cũ (đồng bộ không cần thiết, kế thừa `Vector`).
- `poll()`/`peek()` trả `null` khi rỗng; `remove()`/`element()` ném lỗi. Chọn có chủ đích.

## 4. Deque: hàng đợi hai đầu

`Deque` (đọc là "deck") thêm/bớt được ở **cả hai đầu** trong O(1). Dùng cho thuật toán cửa sổ trượt (sliding window) nâng cao.

## Trong TicketHub

### SEAT-07: hàng chờ khi hết vé
Mỗi sự kiện có một `Queue` riêng. Có ghế trả lại → người **đầu hàng** được tự động giữ ghế. Đây là công bằng kiểu FIFO. Kèm một `Set` để một user không vào hàng hai lần (bài tập 4).

### SEAT-08: hoàn tác thao tác
Mỗi lệnh thay đổi trạng thái (giữ ghế, nhả ghế) được đẩy vào stack, giới hạn 50 lệnh gần nhất. Lệnh `undo` lấy lệnh **gần nhất** ra và làm ngược lại. Mẫu này gọi là **Command pattern** ([G3.05](../gd3-thiet-ke/05-pattern-behavioral.md)).

```java
interface Command {
  void execute();
  void undo();
}
```

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| `poll()` trả `null` rồi dùng luôn | Kiểm tra rỗng trước, hoặc dùng `Optional.ofNullable` |
| Dùng `ArrayList.remove(0)` làm queue | O(n) mỗi lần; dùng `ArrayDeque` |
| Nhầm `push` (đầu) với `offer` (cuối) trên cùng một `Deque` | Mỗi `Deque` chỉ dùng một vai trò, đặt tên biến rõ |
| Một khách vào hàng chờ hai lần | Kèm thêm một `Set` để kiểm tra trùng |

## Tóm tắt

- Stack: LIFO (chồng đĩa), dùng cho undo, ngoặc, call stack.
- Queue: FIFO (xếp hàng), dùng cho hàng chờ, BFS, xử lý theo lượt.
- Java: dùng `ArrayDeque` cho cả hai.

## Bài tập

1. Thứ tự lấy ra khi `push` 1, 2, 3 vào stack rồi `pop` ba lần? Còn với queue?
2. Viết `boolean balanced(String s)` kiểm tra ngoặc `()[]{}` cân bằng.
3. Hàng chờ: Lan, Minh, Hoa đăng ký theo thứ tự. Có 1 ghế trả lại, ai được mời? Viết code.
4. Làm sao để một khách không vào hàng chờ hai lần mà vẫn giữ O(1)?

<details>
<summary>Xem đáp án</summary>

1. Stack: 3, 2, 1. Queue: 1, 2, 3.
2. ```java
   static boolean balanced(String s) {
     Deque<Character> stack = new ArrayDeque<>();
     for (char c : s.toCharArray()) {
       switch (c) {
         case '(', '[', '{' -> stack.push(c);
         case ')', ']', '}' -> {
           if (stack.isEmpty()) return false;
           char open = stack.pop();
           if ((c == ')' && open != '(') || (c == ']' && open != '[')
               || (c == '}' && open != '{')) return false;
         }
         default -> { }
       }
     }
     return stack.isEmpty();
   }
   ```
3. Lan.
   ```java
   Queue<String> q = new ArrayDeque<>(List.of("Lan", "Minh", "Hoa"));
   String invited = q.poll();   // "Lan"
   ```
4. Kèm một `Set<CustomerId> inQueue`. Vào hàng: nếu `inQueue.add(id)` trả `false` thì đã có. Ra hàng: `inQueue.remove(id)`. Lưu ý `LinkedHashSet` cũng làm được cả hai việc (giữ thứ tự chèn + không trùng).

</details>

## Đọc thêm

- LeetCode: 20 Valid Parentheses, 232 Implement Queue using Stacks, 155 Min Stack
- Javadoc của `java.util.Deque`
