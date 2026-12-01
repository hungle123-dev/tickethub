# G0.13 — Kỹ thuật giải thuật: two pointers, sliding window, đệ quy, quy hoạch động, tham lam

> Mức: 🟢 · Đọc trong: 50 phút · Học trước: SEAT-05 · Roadmap: GĐ0 "Two pointers, sliding window, recursion, DP, greedy"

## Vì sao cần?

Cấu trúc dữ liệu là "hộp đựng"; kỹ thuật giải thuật là "cách suy nghĩ". Cùng một bài toán, cách ngây thơ có thể O(n²) hoặc O(2ⁿ), cách đúng là O(n). Năm kỹ thuật dưới đây giải được phần lớn bài toán bạn gặp trong phỏng vấn và cả trong công việc.

## 1. Two pointers (hai con trỏ)

Hai chỉ số di chuyển trên mảng, thường từ **hai đầu** vào giữa, hoặc **cùng chiều** với tốc độ khác nhau.

Ví dụ: mảng giá **đã sắp xếp**, tìm hai vé có tổng đúng bằng ngân sách.
```java
int i = 0, j = prices.length - 1;
while (i < j) {
  long sum = prices[i] + prices[j];
  if (sum == budget) return new int[] {i, j};
  if (sum < budget) i++;   // cần lớn hơn → tăng đầu trái
  else j--;                // cần nhỏ hơn → giảm đầu phải
}
```
O(n) thay vì O(n²) thử mọi cặp.

## 2. Sliding window (cửa sổ trượt)

Hình dung: **khung cửa sổ tàu hỏa** trượt dọc dãy ghế; bạn chỉ nhìn thấy k ghế liên tiếp. Khi trượt sang phải 1 ô: **thêm** ghế mới vào bên phải, **bỏ** ghế cũ bên trái. Không phải đếm lại cả cửa sổ.

### SEAT-05: tìm N ghế trống liền nhau trên một hàng

```java
/** Trả chỉ số bắt đầu của mọi đoạn N ghế trống liền nhau. O(cols). */
static List<Integer> windows(boolean[] free, int n) {
  List<Integer> starts = new ArrayList<>();
  int freeInWindow = 0;
  for (int right = 0; right < free.length; right++) {
    if (free[right]) freeInWindow++;               // ghế mới vào cửa sổ
    int left = right - n + 1;
    if (left < 0) continue;                        // cửa sổ chưa đủ N
    if (freeInWindow == n) starts.add(left);       // toàn bộ N ghế đều trống
    if (free[left]) freeInWindow--;                // ghế cũ rời cửa sổ
  }
  return starts;
}
```

Chạy cho mọi hàng: **O(rows × cols)**, đúng yêu cầu của SEAT-05. Sau đó chấm điểm từng ứng viên bằng **hàm mục tiêu** (gần sân khấu, gần giữa) và chọn điểm tốt nhất.

```java
// Điểm càng nhỏ càng tốt: hàng gần đầu, tâm đoạn ghế gần tâm hàng
double score(int row, int start, int n, int cols) {
  double center = start + (n - 1) / 2.0;
  return row * 10 + Math.abs(center - (cols - 1) / 2.0);
}
```

Hai loại cửa sổ:
- **Cố định** (kích thước N): như trên.
- **Thay đổi**: mở rộng bên phải, co bên trái khi vi phạm điều kiện (ví dụ "đoạn dài nhất có tổng ≤ ngân sách").

## 3. Đệ quy (recursion)

Hàm **tự gọi lại chính nó** với bài toán nhỏ hơn. Hai phần bắt buộc:
1. **Điều kiện dừng** (base case).
2. **Bước thu nhỏ**: mỗi lần gọi phải tiến gần điều kiện dừng.

Hình dung: **búp bê Nga**: mở con to thấy con nhỏ hơn, tới con nhỏ nhất (base case) thì dừng.

```java
long factorial(int n) {
  if (n <= 1) return 1;            // dừng
  return n * factorial(n - 1);     // thu nhỏ
}
```

Mỗi lần gọi chiếm một **khung trên call stack**. Đệ quy quá sâu → `StackOverflowError` ([G0.14](14-he-dieu-hanh.md)).

### Backtracking (quay lui)
Thử một lựa chọn, đệ quy, rồi **hoàn tác** để thử lựa chọn khác. Dùng để liệt kê mọi tổ hợp (ví dụ mọi cách chọn 3 ghế từ 10 ghế). Thường O(2ⁿ) hoặc O(n!), chỉ hợp với n nhỏ.

## 4. Quy hoạch động (Dynamic Programming, DP)

Khi đệ quy **tính đi tính lại cùng một bài toán con**, hãy **nhớ kết quả**.

Ví dụ Fibonacci: `fib(5)` gọi `fib(3)` hai lần, `fib(2)` ba lần... → O(2ⁿ).

```java
// Top-down: đệ quy + ghi nhớ (memoization)
long fib(int n, Map<Integer, Long> memo) {
  if (n <= 1) return n;
  Long cached = memo.get(n);
  if (cached != null) return cached;
  long v = fib(n - 1, memo) + fib(n - 2, memo);
  memo.put(n, v);
  return v;
}

// Bottom-up: điền bảng từ nhỏ tới lớn
long fib(int n) {
  long a = 0, b = 1;
  for (int i = 0; i < n; i++) { long t = a + b; a = b; b = t; }
  return a;
}
```
O(n) thay vì O(2ⁿ).

**Dấu hiệu dùng DP:** bài toán hỏi "số cách", "nhỏ nhất/lớn nhất", và có **bài toán con chồng lấn**.

Ví dụ trong miền vé: "có bao nhiêu cách chọn combo vé (giá 100k, 250k, 500k) để tổng đúng 1 triệu?" (bài *Coin Change*).

## 5. Tham lam (greedy)

Mỗi bước chọn cái **tốt nhất ngay lúc đó**, không quay lại.

Ví dụ: xếp lịch nhiều sự kiện vào **một** hội trường sao cho được nhiều sự kiện nhất → luôn chọn sự kiện **kết thúc sớm nhất** còn khớp. Chứng minh được là tối ưu.

⚠️ Tham lam **không phải lúc nào cũng đúng**. Trả tiền thừa 6 bằng mệnh giá {1, 3, 4}: tham lam chọn 4+1+1 (3 tờ), tối ưu là 3+3 (2 tờ) → phải dùng DP.

## Chọn kỹ thuật nào?

| Dấu hiệu trong đề | Thử |
|---|---|
| Mảng đã sắp, tìm cặp | Two pointers |
| "Đoạn liên tiếp", "k phần tử liền nhau" | Sliding window |
| Cấu trúc tự lặp lại (cây, thư mục) | Đệ quy |
| Liệt kê mọi tổ hợp | Backtracking |
| "Số cách", "tối ưu", bài toán con lặp lại | DP |
| Có lựa chọn cục bộ rõ ràng và chứng minh được | Greedy |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Sliding window lệch một (off-by-one) ở biên | Test N = 1, N = số cột, hàng kín |
| Đệ quy thiếu điều kiện dừng | Viết base case trước tiên |
| Dùng tham lam mà không kiểm chứng | Tìm phản ví dụ nhỏ; nếu có thì dùng DP |
| DP top-down quá sâu | Chuyển sang bottom-up |

## Tóm tắt

- Two pointers, sliding window: biến O(n²) thành O(n) trên mảng.
- Đệ quy: base case + bước thu nhỏ; backtracking để liệt kê.
- DP: nhớ kết quả bài toán con; greedy: chọn cục bộ, phải chứng minh.
- SEAT-05 = sliding window cố định + hàm chấm điểm.

## Bài tập

1. Hàng ghế `[T, T, F, T, T, T, F, T]` (T = trống). Liệt kê chỉ số bắt đầu của mọi đoạn 3 ghế trống liền nhau.
2. Viết sliding window thay đổi: độ dài **đoạn dài nhất** các ghế trống liền nhau trong một hàng.
3. Coin Change: ít tờ nhất để trả đúng `amount` với mệnh giá `coins`. Viết DP bottom-up.
4. Cho ví dụ để thấy tham lam "chọn hàng gần sân khấu nhất trước" có thể cho kết quả kém nếu hàm mục tiêu phức tạp hơn.

<details>
<summary>Xem đáp án</summary>

1. Chỉ số **3** (ghế 3, 4, 5). Đoạn 0–1 chỉ có 2 ghế; ghế 7 đứng riêng.
2. ```java
   static int longestFree(boolean[] free) {
     int best = 0, run = 0;
     for (boolean f : free) {
       run = f ? run + 1 : 0;
       best = Math.max(best, run);
     }
     return best;
   }
   ```
   (Đây là dạng đặc biệt: cửa sổ "co" về 0 ngay khi gặp ghế bận.)
3. ```java
   static int minCoins(int[] coins, int amount) {
     int[] dp = new int[amount + 1];
     Arrays.fill(dp, Integer.MAX_VALUE);
     dp[0] = 0;
     for (int x = 1; x <= amount; x++)
       for (int c : coins)
         if (c <= x && dp[x - c] != Integer.MAX_VALUE)
           dp[x] = Math.min(dp[x], dp[x - c] + 1);
     return dp[amount] == Integer.MAX_VALUE ? -1 : dp[amount];
   }
   ```
4. Ví dụ hàm mục tiêu có thêm "ghế ở mép bị trừ điểm nặng": hàng 1 chỉ còn đoạn sát mép, hàng 2 có đoạn ngay giữa. Chọn hàng gần nhất trước sẽ bỏ lỡ đoạn tốt hơn. Vì vậy SEAT-05 **chấm điểm mọi ứng viên** rồi mới chọn.

</details>

## Đọc thêm

- NeetCode roadmap: Two Pointers, Sliding Window, Backtracking, 1-D DP
- LeetCode: 167 Two Sum II, 3 Longest Substring Without Repeating, 322 Coin Change, 435 Non-overlapping Intervals
- *Grokking Algorithms*, chương 3 (đệ quy), 8 (greedy), 9 (DP)
