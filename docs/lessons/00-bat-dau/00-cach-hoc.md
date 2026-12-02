# Bài 0.0 — Cách học với bộ bài này

| | |
|---|---|
| **Mức** | 🟢 Cần ngay |
| **Thời lượng** | Đọc 30–40 phút · Luyện tập 30–45 phút (dựng sổ tay, lập lịch ôn) |
| **Cần biết trước** | Không cần gì |
| **Dùng cho** | Mọi bài và mọi story của TicketHub |
| **Roadmap** | [SWE Roadmap](../../SWE-Roadmap.md), mục 6 "Cách học và theo dõi tiến độ" |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Kể tên** các phần của một bài học trong bộ này, nói được mỗi phần dùng để làm gì và nên đọc theo thứ tự nào.
2. **Chọn đúng** những bài cần đọc trước một story, dựa vào cột "Học trước" trong [mục lục](../README.md).
3. **Áp dụng** vòng lặp 4 bước *đọc → luyện tập → code story → ghi chú* cho một story thật.
4. **Lập lịch ôn** cách quãng bằng flashcard, và **mô phỏng** được hệ thống hộp Leitner qua từng ngày.
5. **Tự kiểm tra** mức hiểu của mình bằng kỹ thuật Feynman, thay vì dựa vào cảm giác "đọc thấy quen rồi".
6. **Dùng AI tool** theo quy tắc: tự làm trước, hỏi để hiểu, kiểm chứng mọi câu trả lời.

## Bản đồ bài học

```
 1. Vì sao đọc xong vẫn quên ──► 2. Một bài học gồm những gì ──► 3. Học đúng lúc
                                                                       │
 6. Ôn cách quãng ◄── 5. Luyện tập đúng cách ◄── 4. Vòng lặp 4 bước ◄───┘
       │
       ▼
 7. Feynman ──► 8. Dùng AI có trách nhiệm ──► 9. Thế nào là "học xong"
                                                       │
  14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄── 10–11. Luyện tập, áp dụng
```

---

## 1. Bài toán: vì sao đọc xong vẫn quên

### 1.1. Tình huống

Tuần đầu, bạn hăng hái đọc liền 10 bài: Big-O, mảng, hash map, heap, trie, graph... Đọc đến đâu hiểu đến đó, thấy rất vui.

Bốn tuần sau, bạn bắt đầu SEAT-03 (giữ ghế có thời hạn). Backlog ghi: *"các hold được lưu trong min-heap theo thời điểm hết hạn"*. Bạn mở `PriorityQueue` ra và nhận ra mình **không nhớ** `poll` hoạt động thế nào, cũng không nhớ vì sao heap lại hợp với bài toán này. Bạn phải đọc lại bài heap gần như từ đầu.

Bốn tuần đọc trước đó gần như không để lại gì dùng được.

### 1.2. Ba cách học "ngây thơ"

**Cách A: đọc hết roadmap từ đầu đến cuối rồi mới làm.** Roadmap có hơn 100 mục, bộ bài học có hơn 90 bài. Đọc xong bài cuối thì bài đầu đã phai. Thêm nữa, bạn đọc mà không có câu hỏi nào trong đầu, nên không biết chỗ nào quan trọng.

**Cách B: chỉ code, gặp đâu tra đó.** Nhanh lúc đầu. Nhưng bạn chỉ học được đúng mẩu kiến thức đủ để code chạy, không hiểu *vì sao*. Đến khi phỏng vấn hỏi "vì sao dùng min-heap mà không dùng `TreeSet`?", bạn không trả lời được.

**Cách C: đọc đi đọc lại cho thuộc.** Đọc lại lần hai thấy mọi thứ quen thuộc, nên tưởng là đã hiểu. Đây là cái bẫy nguy hiểm nhất, vì cảm giác "quen" khác với khả năng "tự nhớ ra được".

### 1.3. Vì sao chúng hỏng: hai sự thật về trí nhớ

**Sự thật 1: quên diễn ra rất nhanh lúc đầu.** Hermann Ebbinghaus (1885) tự học thuộc các dãy âm tiết vô nghĩa rồi đo xem mình còn nhớ bao nhiêu sau những khoảng thời gian khác nhau. Kết quả, ngày nay gọi là **đường cong quên lãng** (forgetting curve): phần lớn những gì mất đi là mất trong vài giờ đến một ngày đầu, sau đó mới chậm dần. Mỗi lần ôn lại đúng lúc sắp quên, đường cong thoải hơn và lần quên sau chậm hơn.

**Sự thật 2: tự nhớ lại hiệu quả hơn đọc lại.** Roediger và Karpicke (2006) cho sinh viên đọc một đoạn văn, rồi chia hai nhóm: một nhóm **đọc lại**, một nhóm **làm bài kiểm tra** (tự viết ra những gì nhớ được, không nhìn bài). Kiểm tra ngay sau 5 phút thì nhóm đọc lại nhỉnh hơn. Nhưng kiểm tra **sau một tuần** thì nhóm tự kiểm tra nhớ nhiều hơn hẳn. Hiện tượng này gọi là **retrieval practice** (luyện truy xuất): mỗi lần bạn cố *lôi* kiến thức ra khỏi đầu, đường dẫn tới nó được củng cố.

Ví dụ đời thường: học lái xe. Đọc kỹ sách luật giao thông ba lần không giúp bạn lái được. Mười buổi ra sân tập, mỗi buổi tự làm lại các thao tác (kể cả làm sai), mới giúp được.

### 1.4. Giải pháp và cái giá của nó

Bộ bài này được thiết kế quanh ba nguyên tắc rút ra từ hai sự thật trên:

| Nguyên tắc | Chống lại | Trong bộ bài |
|---|---|---|
| **Học đúng lúc cần** (just-in-time) | Quên vì đọc quá sớm | Cột "Học trước" trong mục lục (mục 3) |
| **Tự truy xuất** thay vì đọc lại | Ảo giác "đọc thấy quen" | ✅ Tự kiểm tra, bài tập có đáp án ẩn, flashcard, câu hỏi Feynman |
| **Ôn cách quãng** (spaced repetition) | Đường cong quên lãng | Lịch ôn 1 ngày, 1 tuần, 1 tháng (mục 6) |

> 💬 **Nói thật:** cách học này **khó chịu hơn** đọc lại. Tự kiểm tra mà sai thì thấy mình kém; ôn đúng lúc sắp quên thì phải vật lộn mới nhớ ra. Nhà tâm lý học Robert Bjork gọi đây là **desirable difficulties** (khó khăn có ích): chính sự vật lộn đó làm trí nhớ bền. Nếu học mà thấy quá trơn tru, nhiều khả năng bạn đang đọc lại chứ không phải đang học.

---

## 2. Một bài học trong bộ này gồm những gì

### 2.1. Cấu trúc chung

Mọi bài đều đi theo cùng một khung. Bài kỹ năng mềm có thể bớt vài mục, nhưng thứ tự giữ nguyên. Bài [G0.09 Heap](../gd0-nen-tang/09-heap.md) là ví dụ đầy đủ nhất, nên bảng dưới lấy nó làm minh họa.

| # | Phần | Dùng để làm gì | Ví dụ trong bài Heap |
|---|---|---|---|
| 1 | **Bảng thông tin đầu bài** | Biết bài này gấp hay chưa (mức 🟢/🟡/⚪), tốn bao lâu, cần đọc bài nào trước, phục vụ story nào | Mức 🟢, dùng cho SEAT-03 |
| 2 | **Mục tiêu bài học** | Danh sách việc bạn **làm được** sau bài. Đây cũng là bài kiểm tra cuối cùng của bạn | "Mô phỏng bằng tay từng bước `offer` và `poll`" |
| 3 | **Bản đồ bài học** | Thấy các phần nối với nhau thế nào trước khi đi vào chi tiết | Sơ đồ 14 phần |
| 4 | **Bài toán / vì sao cần** | Một tình huống TicketHub cụ thể, thử cách ngây thơ và thấy nó hỏng ở đâu | Rock Night, 3.000 lượt giữ ghế trong 10 phút |
| 5 | **Các phần khái niệm** | Ví dụ đời thường → định nghĩa chính xác → từng bước có trạng thái → vì sao đúng | Sơ đồ tổ chức công ty, rồi mới tới hai bất biến của heap |
| 6 | **✅ Tự kiểm tra** | Câu hỏi ngắn xen giữa bài, ngay sau phần khó, đáp án giấu trong `<details>` | "Heap có 10 phần tử, cha của nút 9 là ai?" |
| 7 | **Bên trong** | Đi xuống một tầng dưới API: thư viện, công cụ thật chạy thế nào | Mã nguồn `java.util.PriorityQueue`, 7 cái bẫy |
| 8 | **Luyện tập** | Bài tập tay có **kết quả mong đợi** để tự đối chiếu, 💡 gợi ý và 🔑 lời giải giấu riêng | Tự cài `MinHeap<T>`, 6 bài |
| 9 | **Áp dụng vào TicketHub** | Các **quyết định thiết kế** cho story, có lý do và phương án thay thế, danh sách test cần viết. Không có lời giải sẵn để chép | 6 quyết định cho SEAT-03 |
| 10 | **Sai lầm hay gặp** | Bảng *Sai lầm, Vì sao sai, Cách đúng* | "Đổi khóa sau khi `offer`" |
| 11 | **Câu hỏi phỏng vấn** | 3–6 câu hay gặp, đáp án mẫu giấu trong `<details>` | "Vì sao dựng heap là O(n)?" |
| 12 | **Ôn tập** | Tóm tắt (ôn sau 1 ngày), flashcard (sau 1 tuần), câu hỏi Feynman (sau 1 tháng), bài luyện thêm | 9 flashcard, 7 bài LeetCode |
| 13 | **Đọc thêm** | Sách và tài liệu gốc, ghi rõ chương khi có | CLRS chương 6 |

### 2.2. Các ký hiệu

| Ký hiệu | Nghĩa |
|---|---|
| 🟢 / 🟡 / ⚪ | Cần ngay ở M0 / cần ở mốc sau (M1–M9) / bổ trợ, đọc khi rảnh |
| ✅ **Tự kiểm tra** | Dừng lại, tự trả lời **trước** khi mở đáp án |
| 💡 **Gợi ý** | Mở khi đã kẹt khoảng 20 phút |
| 🔑 **Lời giải** | Mở khi vẫn kẹt sau gợi ý, hoặc khi đã làm xong và muốn so sánh |
| 💬 **Nói thật** | Chỗ đánh đổi, hoặc chỗ "ở M0 chưa cần nhưng vẫn học vì..." |

### 2.3. Cách dùng phần giấu đáp án

Đáp án nằm trong thẻ `<details>`. Trên GitHub hoặc trong IDE xem Markdown, bạn **bấm vào dòng tiêu đề** để mở ra. Thử ngay:

<details>
<summary>Bấm vào đây</summary>

Đúng rồi, đáp án nằm ở đây. Quy tắc duy nhất: **viết câu trả lời của bạn ra giấy hoặc ra sổ tay trước**, rồi mới bấm. Câu trả lời "trong đầu" không tính, vì trong đầu ai cũng thấy mình đúng.

</details>

### 2.4. Nên đọc một bài theo thứ tự nào?

Không phải đọc thẳng từ trên xuống. Thứ tự gợi ý:

```
Bảng thông tin ─► Mục tiêu ─► Bản đồ        (2 phút: biết mình sắp học gì)
      │
      ▼
Phần 1 ─► các phần khái niệm, dừng ở mỗi ✅   (phần chính, đọc chậm)
      │
      ▼
Luyện tập ─► Áp dụng vào TicketHub           (làm thật, không chỉ đọc)
      │
      ▼
Sai lầm hay gặp ─► Phỏng vấn ─► Ôn tập       (đọc lướt hôm nay, dùng lại khi ôn)
```

Đọc xong, quay lại **Mục tiêu bài học** và tự hỏi từng dòng: "mình làm được chưa?". Dòng nào chưa thì quay lại phần tương ứng.

> ✅ **Tự kiểm tra 2:** (a) Phần nào của bài là bài kiểm tra cuối cùng của bạn? (b) Phần "Áp dụng vào TicketHub" có code hoàn chỉnh để chép không? (c) Kẹt một bài tập 5 phút thì nên mở gì?
> <details><summary>Đáp án</summary>(a) Mục tiêu bài học: làm được hết các dòng trong đó là xong bài. (b) Không. Phần này đi qua các quyết định thiết kế và danh sách test; nếu có code tham khảo thì nằm trong <code>&lt;details&gt;</code> cuối phần, ghi rõ "chỉ mở sau khi tự làm". (c) Chưa mở gì cả. 5 phút là quá sớm; cứ vật lộn tới khoảng 20 phút rồi mới mở 💡 gợi ý.</details>

---

## 3. Học đúng lúc cần (just-in-time)

### 3.1. Ý tưởng

Không học "phòng khi cần". Học khi **sắp dùng**, tốt nhất là trong vòng vài ngày trước khi code. Khi đó bạn đọc với một câu hỏi cụ thể trong đầu ("SEAT-03 cần gì?"), và kiến thức được dùng ngay, nên nó có chỗ bám.

Ví dụ đời thường: bạn không học thuộc bản đồ cả thành phố trước khi chuyển nhà. Bạn tra đường tới chỗ làm vào tuần đầu, đi vài lần là nhớ. Đường tới bệnh viện thì tra khi cần.

### 3.2. Dùng cột "Học trước" trong mục lục

Mỗi dòng trong [mục lục](../README.md) có cột **Học trước**, cho biết bài đó phục vụ story nào. Đi từng bước với ví dụ: bạn sắp làm **SEAT-01** (tạo sự kiện và sơ đồ ghế).

| Bước | Việc làm | Kết quả sau bước này |
|---|---|---|
| 1 | Mở [mục lục](../README.md), tìm (Ctrl+F) chữ `SEAT-01` | 6 dòng khớp ở cột "Học trước": G0.04 Big-O, G0.05 Mảng, G0.07 Hash map, G1.07 IDE và debugger, G3.09 DDD, G5.02 TDD |
| 2 | Mở từng bài, xem ô **Cần biết trước** | Ví dụ G0.07 Hash map ghi cần G0.04 và G0.05 trước. Bạn có thứ tự đọc |
| 3 | Bỏ những bài đã đọc và còn nhớ (thử bằng flashcard của bài đó, không đọc lại) | Danh sách rút gọn, ví dụ còn 4 bài |
| 4 | Xếp vào lịch: mỗi buổi 1 bài, buổi cuối bắt đầu code | Kế hoạch 4–5 buổi cho một story 3 SP |

Cuối mục lục có sẵn phần **"Lộ trình đọc gợi ý cho Sprint 2"**. Đó là kết quả của đúng quy trình trên, làm sẵn cho các story của sprint đang chạy.

### 3.3. Còn những bài 🟡 và ⚪ thì sao?

- 🟡 **Cần ở mốc sau:** chưa đọc. Ví dụ bài REST API chỉ cần khi tới M3. Đọc bây giờ là rơi đúng vào cách A ở mục 1.2.
- ⚪ **Bổ trợ:** đọc khi rảnh, hoặc khi tò mò. Ví dụ [G1.11 Đọc hiểu codebase](../gd1-cong-cu/11-doc-codebase.md) rất có ích, nhưng không chặn story nào.
- Bài ghi **"Ngay"** (Git cơ bản, Maven, Unit test, SDLC, Viết tài liệu, Dùng AI tool): đọc trong tuần đầu, vì ngày nào bạn cũng dùng.

> 💬 **Nói thật:** just-in-time có một rủi ro: bạn chỉ thấy từng mảnh mà không thấy bức tranh chung. Bài [0.1 Bức tranh tổng](01-buc-tranh-tong.md) tồn tại để bù chỗ đó. Đọc nó một lần bây giờ, và đọc lại ở đầu mỗi mốc.

---

## 4. Vòng lặp 4 bước cho mỗi story

### 4.1. Vòng lặp

```
   ① Đọc bài (lý thuyết vừa đủ)  ──►  ② Luyện tập trong bài
              ▲                                │
              │                                ▼
   ④ Ghi chú điều học được  ◄──  ③ Code story trong TicketHub
```

1. **Đọc** bài liên quan. Chưa cần hiểu 100%. Mục tiêu là đủ để bắt tay vào làm.
2. **Luyện tập**: làm phần Luyện tập của bài, trên file nháp ngoài repo. Đây là lần đầu bạn tự truy xuất kiến thức.
3. **Code story** theo TDD, mở PR theo template. Gặp chỗ không hiểu thì quay lại đúng phần đó của bài, không đọc lại cả bài.
4. **Ghi chú** 5–10 dòng vào sổ tay (mẫu ở mục 4.3).

Tỷ lệ thời gian gợi ý: **30% đọc, 70% làm**. Con số này lấy từ bảng rủi ro của [backlog M0](../../TicketHub-M0-Backlog.md) (mục 8): rủi ro số một là *"Sa đà học lý thuyết, chậm code"*, cách giảm là *"Theo nhịp 30/70; mỗi tuần phải merge ít nhất 2 PR"*.

### 4.2. Đi qua một story thật: SEAT-03

SEAT-03 là 5 SP. Backlog quy ước 1 SP xấp xỉ một buổi 2–3 giờ, nên tổng khoảng 5 buổi.

| Buổi | Bước | Việc cụ thể | Bạn có gì trong tay sau buổi này |
|---|---|---|---|
| 1 | ① Đọc | [G0.09 Heap](../gd0-nen-tang/09-heap.md), mục 1–9, dừng ở mọi ✅ | Giải thích được hai bất biến; mô phỏng được `offer`/`poll` trên giấy |
| 2 | ② Luyện tập | Mục 10, bài 1–4: tự cài `MinHeap<T>`, đối chiếu với kết quả mong đợi | File `HeapPractice.java` chạy đúng; biết mình sai ở đâu |
| 3 | ② rồi ③ | Bài 5–6, rồi đọc mục 11 (6 quyết định thiết kế). Viết các test đầu tiên của SEAT-03 (đỏ) | Nhánh `feat/SEAT-03-hold-seat-ttl` với test đỏ |
| 4 | ③ Code | Cho test xanh, refactor, `./mvnw verify` | Code chạy, CI xanh |
| 5 | ③ rồi ④ | Viết mô tả PR (có mục Big-O), tự review theo checklist, merge. Ghi chú | PR đã merge, 10 dòng ghi chú, 3–5 flashcard mới |

Để ý: buổi 2 và nửa đầu buổi 3 không đụng vào repo. Bạn luyện trên bài tập nhỏ trước, rồi mới mang kiến thức vào code thật. Bài tập nhỏ cho phép sai thoải mái; code thật thì không.

### 4.3. Sổ tay học tập

Tạo một thư mục **ngoài repo**, ví dụ `~/tickethub-notes/`. Mỗi story một file. Mẫu:

```markdown
# SEAT-03 — Giữ ghế có thời hạn (2027-01-12)

## Đã học
- Heap chỉ giữ thứ tự lỏng: cha ≤ con. Đủ để biết phần tử nhỏ nhất, không đủ để duyệt theo thứ tự.
- Xóa lười: confirm chỉ đổi status, để rác trong heap, poll bỏ khi nó nổi lên gốc.

## Sai ở đâu, vì sao
- siftDown quên kiểm tra right < size → ArrayIndexOutOfBounds với heap 2 phần tử.
  Vì sao: chỉ test với heap đầy. Lần sau: luôn có test cho nút chỉ có 1 con.

## Còn chưa hiểu
- Vì sao Floyd là O(n)? Đọc lại mục 7.3 vào cuối tuần.

## Flashcard mới
- Hỏi: Vì sao siftDown đổi với con nhỏ hơn? | Đáp: con được đưa lên sẽ làm cha của con còn lại.
```

Phần **"Sai ở đâu, vì sao"** là phần đáng giá nhất. Sau vài tháng nó thành danh sách lỗi của riêng bạn, và bạn sẽ thấy mình hay lặp lại những lỗi nào.

> ✅ **Tự kiểm tra 4:** Vì sao bước ② (luyện tập trong bài) làm trên file nháp ngoài repo, mà không làm thẳng vào code story?
> <details><summary>Đáp án</summary>Vì bài tập nhỏ tách riêng từng kỹ năng (ví dụ chỉ <code>siftDown</code>), có kết quả mong đợi để đối chiếu ngay, và sai thì không ảnh hưởng gì. Code story trộn nhiều thứ cùng lúc (domain, test, CLI, quy trình PR), nên khi sai rất khó biết sai vì chưa hiểu heap hay vì lý do khác. Thêm nữa, repo chỉ nên chứa code bạn định giữ lại.</details>

---

## 5. Luyện tập đúng cách

### 5.1. File nháp chạy bằng một lệnh

Hầu hết bài tập Java trong bộ này viết thành **một file duy nhất** và chạy không cần Maven:

```bash
mkdir -p ~/tickethub-practice && cd ~/tickethub-practice
# tạo file MoneyWhy.java với nội dung bên dưới, rồi:
java MoneyWhy.java
```

```java
import java.math.BigDecimal;

public class MoneyWhy {
  public static void main(String[] args) {
    System.out.println(0.1 + 0.2);
    System.out.println(0.1 + 0.2 == 0.3);
    System.out.println(new BigDecimal("0.1").add(new BigDecimal("0.2")));
  }
}
```

Kết quả mong đợi:

```
0.30000000000000004
false
0.3
```

Lệnh `java MoneyWhy.java` (có đuôi `.java`) là chế độ **chạy thẳng file nguồn**, có từ Java 11: JDK biên dịch file trong bộ nhớ rồi chạy luôn, không sinh file `.class`. Rất hợp cho bài tập, nhưng không dùng cho project nhiều file và có thư viện như TicketHub (đó là việc của Maven, xem [G1.04](../gd1-cong-cu/04-maven.md)).

Vì sao để **ngoài repo**? Vì repo chỉ chứa code bạn định giữ, và vì Maven, Spotless, Checkstyle sẽ quét mọi file Java trong `src/`. Một file nháp lạc vào đó có thể làm `./mvnw verify` đỏ.

### 5.2. Quy tắc khi làm bài tập

1. **Đọc đề, đoán kết quả trước khi chạy.** Đoán sai là tín hiệu quý: chỗ đó bạn chưa hiểu.
2. **So với "kết quả mong đợi"** trong bài. Lệch dù một ký tự cũng phải tìm ra vì sao.
3. **Kẹt khoảng 20 phút thì mở 💡 gợi ý.** Vẫn kẹt thì mới mở 🔑 lời giải.
4. **Đã mở lời giải thì xóa code của mình, đợi 10 phút, tự viết lại từ đầu.** Đọc hiểu lời giải chưa phải là làm được.
5. **Mở lời giải cả khi đã làm đúng**, để so cách làm. Lời giải trong bài thường có giải thích vì sao, và đôi khi có cách gọn hơn.

> 💬 **Nói thật:** quy tắc 4 nghe có vẻ lãng phí. Nhưng chép lại lời giải ngay khi vừa đọc chỉ là chép từ trí nhớ ngắn hạn. Đợi 10 phút buộc bạn phải *tái tạo* lời giải từ hiểu biết, và đó mới là luyện truy xuất (mục 1.3).

---

## 6. Ôn cách quãng (spaced repetition)

### 6.1. Lịch ôn

| Khi nào | Làm gì | Mất bao lâu |
|---|---|---|
| Ngay sau khi học | Làm phần Luyện tập và các ✅ | Theo bài |
| Sau 1 ngày | Đọc lại **Tóm tắt** của bài, rồi gấp lại và tự nói lại từng ý | 5 phút |
| Sau 1 tuần | Che cột Đáp của bảng **flashcard**, tự trả lời | 10 phút |
| Sau 1 tháng | Trả lời câu hỏi **Feynman** của bài, không mở bài | 10 phút |
| Trước phỏng vấn | Câu hỏi phỏng vấn của các bài 🟢 | Tùy |

### 6.2. Hộp Leitner: ôn ít thẻ dễ, ôn nhiều thẻ khó

Lịch ở trên áp dụng cho cả bài. Với từng flashcard, có một cách tinh hơn do Sebastian Leitner đề xuất: chia thẻ vào các **hộp**, hộp càng cao thì ôn càng thưa.

Một phiên bản đơn giản với 3 hộp:

| Hộp | Ôn khi nào |
|---|---|
| 1 | Mỗi ngày |
| 2 | Mỗi 3 ngày (ngày 3, 6, 9...) |
| 3 | Mỗi 7 ngày (ngày 7, 14...) |

Luật: trả lời **đúng** thì thẻ lên một hộp (đang ở hộp 3 thì ở lại hộp 3). Trả lời **sai** thì thẻ về hộp 1, dù đang ở đâu.

**Mô phỏng từng ngày** với 5 flashcard của bài Heap:

- C1: Hai bất biến của heap? · C2: Cha của nút i? · C3: Vì sao `siftDown` chọn con nhỏ hơn? · C4: Floyd dựng heap tốn bao nhiêu? · C5: Top-k lớn nhất dùng heap gì?

```
Ngày 1  ôn hộp 1: C1 ✓  C2 ✓  C3 ✗  C4 ✓  C5 ✗
        Hộp 1: [C3, C5]        Hộp 2: [C1, C2, C4]        Hộp 3: []

Ngày 2  ôn hộp 1: C3 ✓  C5 ✗
        Hộp 1: [C5]            Hộp 2: [C1, C2, C4, C3]    Hộp 3: []

Ngày 3  ôn hộp 1: C5 ✓    ôn hộp 2: C1 ✓  C2 ✗  C4 ✓  C3 ✓
        Hộp 1: [C2]            Hộp 2: [C5]                Hộp 3: [C1, C4, C3]

Ngày 4  ôn hộp 1: C2 ✓
        Hộp 1: []              Hộp 2: [C5, C2]            Hộp 3: [C1, C4, C3]

Ngày 5  hộp 1 rỗng, ngày 5 không phải ngày ôn hộp 2 → nghỉ

Ngày 6  ôn hộp 2: C5 ✓  C2 ✓
        Hộp 1: []              Hộp 2: []                  Hộp 3: [C1, C4, C3, C5, C2]

Ngày 7  ôn hộp 3: cả 5 thẻ
```

Đếm lại xem mỗi thẻ được ôn bao nhiêu lần trong 6 ngày đầu: C1 và C4 chỉ 2 lần (ngày 1, 3), còn C5 là thẻ khó nên được ôn 4 lần (ngày 1, 2, 3, 6). Hệ thống **tự dồn công sức vào chỗ bạn yếu**.

Bạn có thể làm bằng giấy (3 phong bì) hoặc dùng phần mềm. Anki là ứng dụng flashcard miễn phí phổ biến, tự tính lịch ôn cho từng thẻ theo cùng ý tưởng nhưng với khoảng cách linh hoạt hơn.

> ✅ **Tự kiểm tra 6:** Tiếp mô phỏng trên. Ngày 7, bạn trả lời C3 sai, 4 thẻ kia đúng. Sau ngày 7, các hộp trông thế nào? Ngày 8 bạn ôn thẻ nào?
> <details><summary>Đáp án</summary>Hộp 1: [C3]; Hộp 2: []; Hộp 3: [C1, C4, C5, C2]. Ngày 8 chỉ ôn hộp 1, tức chỉ C3. (8 không chia hết cho 3 hay 7, nên hộp 2 và 3 không ôn.)</details>

---

## 7. Kỹ thuật Feynman: tự đo mức hiểu

### 7.1. Bốn bước

Kỹ thuật này mang tên nhà vật lý Richard Feynman, người nổi tiếng vì giải thích những ý khó bằng lời rất đơn giản.

1. **Chọn một khái niệm**, viết tên nó lên đầu trang giấy.
2. **Giải thích** nó bằng lời của bạn, như đang dạy một người chưa học lập trình. Viết ra hoặc nói to. Không dùng thuật ngữ mà bạn không giải thích được.
3. **Tìm chỗ vấp**: chỗ bạn ngập ngừng, chỗ phải dùng thuật ngữ để "lấp", chỗ không cho được ví dụ. Đó là lỗ hổng. Quay lại **đúng phần đó** của bài.
4. **Viết lại** gọn hơn, kèm một ví dụ đời thường.

### 7.2. Làm mẫu: "Vì sao `Money` dùng `BigDecimal`?"

**Lần 1:**

> "Vì `double` không chính xác. `BigDecimal` thì chính xác. Nên tiền phải dùng `BigDecimal`."

Đọc lại và tìm chỗ vấp: "không chính xác" là sao? Không chính xác *ở đâu*, *vì sao*? Câu này chỉ lặp lại kết luận, không giải thích được gì. Đây là dấu hiệu chưa hiểu, chỉ đang nhớ.

Quay lại tìm hiểu: `double` lưu số ở hệ nhị phân. Số 0,1 trong hệ nhị phân là một phân số vô hạn tuần hoàn (giống 1/3 = 0,333... trong hệ thập phân), nên máy phải cắt bớt và lưu một số **rất gần** 0,1 chứ không đúng bằng 0,1. Chạy `System.out.println(new BigDecimal(0.1))` sẽ thấy giá trị thật đang được lưu: `0.1000000000000000055511151231257827021181583404541015625`.

**Lần 2:**

> "Máy tính lưu `double` bằng hệ nhị phân. Có những số rất bình thường như 0,1 mà hệ nhị phân không viết chính xác được, giống như hệ thập phân không viết chính xác được 1/3. Nên máy lưu một số gần đúng. Cộng hai số gần đúng thì sai số cộng dồn: `0.1 + 0.2` ra `0.30000000000000004`. Với tiền thì sai một đồng cũng không chấp nhận được. `BigDecimal` lưu số theo kiểu thập phân (một số nguyên kèm vị trí dấu phẩy), nên 0,1 là đúng 0,1. TicketHub còn chặn luôn số lẻ không hợp lệ: VND không có số lẻ, nên `Money.of("1000.5", "VND")` bị từ chối chứ không làm tròn âm thầm."

Lần 2 có cơ chế (vì sao), có ví dụ đời thường (1/3), có số liệu chạy được, và gắn với code thật ([`Money.java`](../../../src/main/java/io/tickethub/domain/Money.java), test `rejectsInvalidInput` trong `MoneyTest`). Đó là dấu hiệu đã hiểu.

---

## 8. Dùng AI tool có trách nhiệm

AI coding tool (Claude, Copilot, Cursor...) viết code nhanh hơn bạn. Với người đang học, đó vừa là trợ giảng tốt, vừa là cách nhanh nhất để có một repo đẹp mà **không có kỹ năng**. Bài [G10.04](../gd10-ky-nang-mem/04-ai-coding-tools.md) nói kỹ; ở đây là phần áp dụng riêng cho bộ bài học.

### 8.1. Nguyên tắc gốc

> **Mọi dòng code vào repo, bạn phải giải thích được.** Nếu không giải thích được một dòng, đừng commit nó, bất kể ai viết ra.

### 8.2. Ba thời điểm, ba cách dùng

| Thời điểm | Nên | Không nên |
|---|---|---|
| **Trước khi tự làm** | Hỏi giải thích một khái niệm trong bài mà bạn đọc không hiểu, nhờ cho thêm ví dụ khác | Dán đề bài tập hoặc story vào và xin lời giải |
| **Khi đang kẹt** | Mô tả bạn đã thử gì, sai ở đâu, xin **gợi ý hướng** chứ không xin code | Xin code hoàn chỉnh "cho nhanh" |
| **Sau khi tự làm xong** | Nhờ review code của bạn, hỏi "có trường hợp biên nào mình bỏ sót?", "vì sao cách A tốt hơn cách B?" | Nhận nguyên đoạn code AI viết lại mà không đọc từng dòng |

### 8.3. Câu hỏi tốt và câu hỏi tệ

| ❌ Tệ | ✅ Tốt |
|---|---|
| "Viết giúp mình class `SeatMap` cho SEAT-01." | "Mình định lưu sơ đồ ghế bằng `Seat[][]` và tra theo `SeatCode`. Đừng viết code. Hãy hỏi mình 3 câu để mình tự phát hiện trường hợp biên." |
| "Giải bài 2 trong bài Heap." | "`siftDown` của mình chạy đúng với `[9, 3, 8, 5, 4]` nhưng sai với `[5, 2]`. Mình đoán do nút chỉ có một con. Gợi ý cho mình chỗ cần nhìn, chưa cần sửa." |
| "Code này đúng chưa?" (dán 200 dòng) | "Đây là `expireHolds` của mình (20 dòng) và 8 test đang xanh. Có tình huống nào test chưa phủ không?" |

### 8.4. Luôn kiểm chứng

AI có thể trả lời rất tự tin mà vẫn sai: bịa tên method không tồn tại, nhầm phiên bản thư viện, nói sai độ phức tạp. Cách kiểm chứng:

- **API, tên method:** mở Javadoc chính thức hoặc Ctrl+Click vào mã nguồn trong IDE ([G1.07](../gd1-cong-cu/07-ide-debugger.md)).
- **Hành vi:** viết một file nháp nhỏ và chạy (mục 5.1). Một lần chạy đáng tin hơn mười câu khẳng định.
- **Độ phức tạp, thuật toán:** đối chiếu với bài học hoặc sách trong phần Đọc thêm.

Khi PR có đoạn code mà AI góp phần lớn, ghi một dòng trong mô tả PR. Người review (kể cả bạn của sau này) sẽ biết đoạn đó cần soi kỹ hơn.

> ✅ **Tự kiểm tra 8:** Bạn hỏi AI "PriorityQueue có method `decreaseKey` không?" và nó trả lời "Có, `pq.decreaseKey(element, newKey)`". Bạn làm gì tiếp?
> <details><summary>Đáp án</summary>Không tin ngay. Mở Javadoc của <code>java.util.PriorityQueue</code> hoặc mã nguồn trong IDE để kiểm tra. Thực tế <code>PriorityQueue</code> không có method này; muốn "đổi khóa" phải xóa rồi thêm lại, hoặc dùng xóa lười (bài Heap, mục 11.4). Đây đúng là kiểu câu trả lời bịa mà nghe rất hợp lý.</details>

---

## 9. Thế nào là "học xong" một bài?

Cảm giác "đã hiểu" không đáng tin (mục 1.3). Dùng tiêu chí đo được:

| Mức | Tiêu chí | Kiểm tra bằng |
|---|---|---|
| 1. Đã đọc | Đọc hết các phần chính | Chưa tính là học xong |
| 2. Đã hiểu | Trả lời đúng mọi ✅ **mà không mở đáp án** | Ghi kết quả vào sổ tay |
| 3. Làm được | Làm xong phần Luyện tập, kết quả khớp "kết quả mong đợi" | File nháp chạy đúng |
| 4. Dùng được | Story liên quan đã merge, PR có phần giải thích quyết định | PR trên GitHub |
| 5. Giữ được | Sau 1 tháng, trả lời được câu Feynman và phần lớn flashcard | Lịch ôn |

Một bài 🟢 chỉ coi là xong khi đạt **mức 4**. Một bài ⚪ đạt mức 2–3 là đủ.

Để theo dõi tiến độ cả lộ trình, dùng bảng ở mục 6 của [SWE Roadmap](../../SWE-Roadmap.md) (cột Bắt đầu, Kết thúc, Trạng thái theo từng giai đoạn).

---

## 10. Luyện tập

### Bài 1: lập danh sách đọc cho SEAT-01

Không mở đáp án, dùng [mục lục](../README.md) để: (a) liệt kê mọi bài có `SEAT-01` ở cột "Học trước"; (b) xếp chúng theo thứ tự hợp lý dựa vào ô "Cần biết trước" của từng bài.

**Kết quả mong đợi:** (a) có đúng 6 bài.

<details>
<summary>🔑 Lời giải</summary>

(a) G0.04 Big-O, G0.05 Mảng, G0.07 Hash map, G1.07 IDE và debugger, G3.09 DDD, G5.02 TDD.

(b) Một thứ tự hợp lý: **G0.04 → G0.05 → G0.07** (ô "Cần biết trước" của G0.07 ghi rõ cần G0.04 và G0.05; Big-O là ngôn ngữ để nói về mảng và hash map, và backlog yêu cầu ghi Big-O trong PR), rồi **G3.09** (SEAT-01 tạo `Event` và `SeatMap`, aggregate đầu tiên), rồi **G5.02** (viết test trước), và **G1.07** đọc song song khi bắt đầu code. Lộ trình gợi ý cuối mục lục chỉ liệt kê 4 bài đầu vì G1.07 và G5.02 không chặn việc hiểu thiết kế; bạn có thể đã đọc chúng trước đó.

Nếu bạn xếp khác nhưng giải thích được lý do theo "Cần biết trước", vẫn tính là đúng.

</details>

### Bài 2: dựng sổ tay và thư mục nháp

1. Tạo thư mục `~/tickethub-notes/` và `~/tickethub-practice/` (ngoài repo).
2. Chép mẫu sổ tay ở mục 4.3 thành file `_template.md`.
3. Tạo `MoneyWhy.java` ở mục 5.1 trong thư mục practice và chạy.

**Kết quả mong đợi:** ba dòng `0.30000000000000004`, `false`, `0.3`. Chạy `git status` trong repo TicketHub vẫn sạch (không có file lạ).

<details>
<summary>💡 Gợi ý khi lệnh <code>java</code> báo lỗi</summary>

- `java: command not found` (hoặc "is not recognized" trên Windows): JDK chưa có trong `PATH`. Kiểm tra bằng `java -version`.
- `java -version` báo phiên bản 8: chế độ chạy thẳng file nguồn chỉ có từ Java 11. TicketHub cần JDK 25 (xem README), nên cài bản đó và đưa lên đầu `PATH`.
- Lỗi biên dịch: đọc dòng đầu tiên của thông báo, nó ghi rõ số dòng. Thường là thiếu dấu `;` hoặc thiếu `import`.

</details>

### Bài 3: mô phỏng hộp Leitner

Bạn có 4 thẻ D1–D4, tất cả bắt đầu ở hộp 1, dùng đúng luật ở mục 6.2. Kết quả trả lời:

- Ngày 1: D1 ✓, D2 ✗, D3 ✓, D4 ✓
- Ngày 2: D2 ✓
- Ngày 3: ôn những thẻ cần ôn hôm đó, kết quả: D1 ✗, các thẻ khác ✓

Hãy viết trạng thái ba hộp sau mỗi ngày.

<details>
<summary>🔑 Lời giải</summary>

```
Ngày 1  Hộp 1: [D2]        Hộp 2: [D1, D3, D4]      Hộp 3: []
Ngày 2  Hộp 1: []          Hộp 2: [D1, D3, D4, D2]  Hộp 3: []
Ngày 3  hộp 1 rỗng; ôn hộp 2: D1 ✗, D3 ✓, D4 ✓, D2 ✓
        Hộp 1: [D1]        Hộp 2: []                Hộp 3: [D3, D4, D2]
```

Để ý D1: đúng ở ngày 1 nhưng sai ở ngày 3, nên về lại hộp 1. Luật "sai thì về hộp 1" giữ cho hệ thống trung thực: một thẻ chỉ ở hộp cao khi bạn nhớ được nó **nhiều lần liên tiếp**.

</details>

### Bài 4: Feynman với một khái niệm trong repo

Không mở code, viết ra 5–8 câu giải thích: **"Vì sao trong TicketHub, ghế `A10` đứng sau ghế `A2` khi sắp xếp, trong khi nếu sắp xếp chuỗi thì `"A10"` lại đứng trước `"A2"`?"** Sau đó tìm chỗ vấp, rồi mở [`SeatCode.java`](../../../src/main/java/io/tickethub/domain/SeatCode.java) để kiểm tra.

<details>
<summary>🔑 Bài giải mẫu</summary>

"Sắp xếp chuỗi so từng ký tự từ trái sang phải, giống tra từ điển. `"A10"` và `"A2"` giống nhau ở ký tự đầu là `A`, đến ký tự thứ hai thì so `'1'` với `'2'`, mà `'1'` đứng trước `'2'`, nên `"A10"` đứng trước. Máy không biết `10` là một con số. Với người đi xem thì thứ tự đó sai: ghế 10 phải ở sau ghế 2. Vì vậy `SeatCode` không lưu mã ghế như một chuỗi, mà tách thành hai phần: chữ hàng và **số** ghế. Khi so sánh, nó so hàng trước, cùng hàng thì so số như so số nguyên, nên 2 < 10. Test `ordersByRowThenNumberNotAlphabetically` kiểm tra đúng điều này với `B1`, `A10`, `A2`, mong đợi ra `A2, A10, B1`."

Chỗ hay vấp: nói được "so theo số" nhưng không nói được **vì sao** so chuỗi lại sai (so từng ký tự). Nếu bạn vấp ở đó, đọc lại phần `Comparable` trong [G0.01](../gd0-nen-tang/01-java-hien-dai.md).

</details>

### Bài 5: viết lại câu hỏi cho AI

Viết lại ba câu hỏi sau theo đúng tinh thần mục 8:

1. "Code giúp mình SEAT-05 bằng sliding window."
2. "Test của mình fail, sửa giúp." (kèm cả file test 300 dòng)
3. "Giải thích heap."

<details>
<summary>🔑 Bài giải mẫu</summary>

1. "Mình đang làm SEAT-05: tìm N ghế trống liền nhau trên một hàng. Mình hiểu sliding window là giữ một cửa sổ độ dài N và trượt sang phải. Đừng viết code. Hãy cho mình một ví dụ hàng ghế có ghế đã bán xen giữa, để mình tự mô phỏng cửa sổ trượt trên giấy."
2. "Test `expiredHoldReleasesAllSeats` fail: mong đợi A1 về `AVAILABLE` nhưng vẫn là `HELD`. Mình đã kiểm tra `expireHolds` có được gọi, và hold có nằm trong heap. Đây là 25 dòng liên quan. Bạn nghĩ mình nên đặt breakpoint ở đâu?" (Thu hẹp vấn đề trước khi hỏi thường giúp bạn tự tìm ra lỗi luôn.)
3. "Mình vừa đọc bài heap. Mình hiểu là gốc luôn nhỏ nhất, nhưng chưa hiểu vì sao luật chỉ nói về cha và con mà lại suy ra được điều đó cho cả cây. Giải thích bằng một ví dụ khác với ví dụ sơ đồ công ty."

</details>

---

## 11. Áp dụng vào TicketHub: kế hoạch học cho phần còn lại của Sprint 2

Theo [backlog M0](../../TicketHub-M0-Backlog.md) mục 6, Sprint 2 gồm DOM-03, DOM-05, SEAT-01, SEAT-02, SEAT-03, SEAT-04. DOM-03 đã xong (xem [bài 0.1](01-buc-tranh-tong.md)). Áp dụng mục 3 cho các story còn lại:

| Story | SP | Bài cần đọc trước (theo cột "Học trước") | Ghi chú |
|---|---|---|---|
| DOM-05 Tách domain khỏi CLI | 3 | G0.01, G0.02, G1.08, G3.01, G3.02, G3.07, G3.10, G10.03 | Nhiều bài nhất. Đọc G3.07 và G3.02 trước; các bài còn lại đọc lướt rồi quay lại khi viết ADR-0002 |
| SEAT-01 Tạo sự kiện và sơ đồ ghế | 3 | G0.04, G0.05, G0.07, G1.07, G3.09, G5.02 | Bài 1 ở mục 10 |
| SEAT-02 Hiển thị sơ đồ ghế | 2 | G0.05 | Đã đọc ở SEAT-01, chỉ cần ôn flashcard |
| SEAT-03 Giữ ghế có thời hạn | 5 | G0.09 | Kế hoạch 5 buổi ở mục 4.2 |
| SEAT-04 Xác nhận và hủy vé | 3 | G4.12 | Idempotency |
| PR đầu tiên tự làm | | G1.10 | Đọc trước khi mở PR của DOM-05 |

Ba quyết định để bạn tự đưa ra (không có đáp án đúng duy nhất):

1. **Đọc gộp hay đọc rải?** DOM-05 cần 8 bài. Đọc hết trong 2 ngày rồi code, hay đọc 2 bài, code một phần, rồi đọc tiếp? Gợi ý: G3.07 và G3.02 trả lời câu hỏi chính của DOM-05 ("tách thế nào, nối lại thế nào"); các bài khác bổ trợ.
2. **Ôn khi nào?** Đặt lịch ôn 1 ngày / 1 tuần / 1 tháng vào lịch cá nhân ngay khi đọc xong mỗi bài, đừng để "khi nào rảnh".
3. **Đo bằng gì?** Mỗi cuối sprint, đếm số bài đạt mức 4 (mục 9) so với số story đã merge. Ghi vào retro của sprint.

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Đọc hết các bài trước rồi mới code | Quên phần lớn trước khi dùng tới (mục 1.3) | Học theo cột "Học trước", đọc trong vài ngày trước story |
| Đọc lại bài thay vì tự kiểm tra | Cảm giác "quen" không phải là nhớ được | Gấp bài lại, trả lời ✅ và flashcard |
| Mở đáp án ngay khi gặp khó | Mất phần vật lộn, là phần tạo ra trí nhớ | Quy tắc 20 phút; mở 💡 trước 🔑 |
| Bỏ qua phần Luyện tập, code story luôn | Sai ở story thì không biết do thiếu kiến thức hay do lý do khác | Luyện trên file nháp trước (mục 4) |
| Ghi chú bằng cách chép lại bài | Chép không phải truy xuất; sổ tay thành bản sao kém của bài | Ghi bằng lời của mình, tập trung vào "sai ở đâu, vì sao" |
| Không ôn lại sau khi story xong | Đường cong quên lãng vẫn chạy | Lịch 1 ngày, 1 tuần, 1 tháng; hộp Leitner |
| Nhờ AI viết code story | Có repo đẹp, không có kỹ năng; phỏng vấn lộ ngay | Tự làm trước; AI dùng để giải thích, gợi ý, review (mục 8) |
| Tin câu trả lời của AI không kiểm chứng | AI có thể bịa API, sai độ phức tạp | Javadoc, mã nguồn, chạy file nháp |
| Để file nháp vào trong repo | Có thể làm `./mvnw verify` đỏ, làm bẩn lịch sử | Thư mục practice riêng, ngoài repo |

---

## 13. Câu hỏi phỏng vấn

Ba câu này rất hay gặp ở vòng phỏng vấn hành vi, nhất là với người tự học.

<details>
<summary><b>Q1.</b> Bạn học một công nghệ mới như thế nào?</summary>

Trả lời bằng **một quy trình cụ thể và một ví dụ thật**, không trả lời chung chung "mình đọc tài liệu rồi làm thử".

Mẫu: "Mình học theo dự án. Ví dụ khi làm tính năng giữ ghế có thời hạn cho TicketHub, mình cần heap. Mình đọc lý thuyết vừa đủ, tự cài một min-heap nhỏ và so kết quả với `PriorityQueue` của Java bằng hàng chục nghìn thao tác ngẫu nhiên, rồi mới đưa vào code thật. Sau đó mình ghi lại những lỗi đã mắc, như quên kiểm tra nút chỉ có một con, và ôn lại bằng flashcard. Một tháng sau mình vẫn giải thích được vì sao chọn heap mà không chọn `TreeSet`."

</details>

<details>
<summary><b>Q2.</b> Bạn có dùng AI coding tool không? Bạn kiểm soát chất lượng thế nào?</summary>

Nói thật là có dùng, và cho thấy bạn có **nguyên tắc**: "Mình chịu trách nhiệm cho mọi dòng mình commit. Với phần mình đang học, mình tự viết, dùng AI để hỏi giải thích hoặc nhờ review sau khi viết xong. Với phần lặp lại như cấu hình, mình để AI viết nháp nhưng đọc từng dòng. Mình luôn kiểm chứng: API thì tra Javadoc, hành vi thì chạy thử, và mọi thứ phải qua test và CI."

Một ví dụ cụ thể về lần bạn bắt được AI sai sẽ làm câu trả lời đáng tin hơn nhiều.

</details>

<details>
<summary><b>Q3.</b> Kể về một lần bạn hiểu sai một khái niệm và cách bạn phát hiện ra.</summary>

Câu này kiểm tra khả năng tự đánh giá. Cấu trúc gợi ý: **hiểu sai gì → phát hiện nhờ đâu → sửa thế nào → thay đổi cách học ra sao**.

Ví dụ: "Mình từng nghĩ `PriorityQueue` lưu phần tử theo thứ tự tăng dần, vì `peek` luôn ra số nhỏ nhất. Mình phát hiện sai khi in cả hàng đợi ra và thấy các số không theo thứ tự. Mình quay lại học thì hiểu heap chỉ giữ thứ tự giữa cha và con. Từ đó mình có thói quen đoán kết quả trước khi chạy, vì đoán sai là cách nhanh nhất để thấy mình hiểu sai."

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- Quên diễn ra nhanh nhất ở những giờ đầu; tự nhớ lại hiệu quả hơn đọc lại. Học hơi khó chịu là dấu hiệu tốt.
- Mỗi bài có cùng khung: mục tiêu, bài toán, khái niệm có ✅, bên trong, luyện tập có đáp án ẩn, áp dụng vào TicketHub, sai lầm, phỏng vấn, ôn tập.
- Học đúng lúc: đọc theo cột "Học trước", trong vài ngày trước story.
- Mỗi story: đọc → luyện tập trên file nháp → code story → ghi chú. 30% đọc, 70% làm.
- Ôn cách quãng: 1 ngày (tóm tắt), 1 tuần (flashcard), 1 tháng (Feynman). Hộp Leitner dồn công vào thẻ khó.
- AI: tự làm trước, hỏi để hiểu, kiểm chứng mọi thứ. Không giải thích được dòng nào thì không commit dòng đó.
- "Học xong" một bài 🟢 nghĩa là story liên quan đã merge, không phải là đã đọc hết.

### 14.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Vì sao đọc lại kém hơn tự kiểm tra? | Đọc lại tạo cảm giác quen; tự kiểm tra buộc phải truy xuất, làm trí nhớ bền (Roediger & Karpicke 2006) |
| Cột nào trong mục lục cho biết nên đọc bài nào trước story? | "Học trước" |
| Bốn bước của vòng lặp cho mỗi story? | Đọc → luyện tập → code story → ghi chú |
| Tỷ lệ đọc/làm gợi ý? | 30/70 |
| Kẹt bài tập bao lâu thì mở gợi ý? | Khoảng 20 phút |
| Đã mở lời giải thì làm gì? | Xóa code, đợi 10 phút, tự viết lại |
| Hộp Leitner: trả lời sai thì thẻ đi đâu? | Về hộp 1 |
| Bốn bước Feynman? | Chọn khái niệm → giải thích cho người không biết → tìm chỗ vấp, quay lại học → viết lại gọn, có ví dụ |
| Quy tắc gốc khi dùng AI? | Mọi dòng vào repo phải giải thích được |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người bạn cũng đang tự học: **"Vì sao mình không đọc hết các bài rồi mới làm project, mà lại đọc từng bài ngay trước khi cần?"** Câu trả lời tốt phải có cả hai ý: đường cong quên lãng, và việc dùng kiến thức ngay giúp nó có chỗ bám.

## Đọc thêm

- *Make It Stick: The Science of Successful Learning* (Brown, Roediger, McDaniel, 2014): luyện truy xuất, ôn cách quãng, khó khăn có ích; viết cho người không chuyên.
- Roediger, H. L. & Karpicke, J. D. (2006), "Test-Enhanced Learning: Taking Memory Tests Improves Long-Term Retention", *Psychological Science*: thí nghiệm ở mục 1.3.
- *A Mind for Numbers* (Barbara Oakley, 2014) và khóa học miễn phí "Learning How to Learn" trên Coursera của cùng tác giả.
- *The Pragmatic Programmer* (Hunt & Thomas), phần "Your Knowledge Portfolio": coi việc học như đầu tư đều đặn.
- [G10.04 Dùng AI coding tool có kiểm soát](../gd10-ky-nang-mem/04-ai-coding-tools.md).
