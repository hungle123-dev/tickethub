# G1.11 — Đọc hiểu codebase lớn

> Mức: ⚪ · Đọc trong: 30 phút · Học trước: khi vào team mới hoặc đóng góp open source · Roadmap: GĐ1 "Đọc hiểu codebase lớn"

## Vì sao cần?

Ở công việc thật, bạn **hiếm khi** viết project từ đầu. Ngày đầu đi làm, bạn nhận một repo 500.000 dòng do 50 người viết trong 8 năm. Kỹ năng đọc code nhanh và đúng quan trọng không kém kỹ năng viết.

## 1. Tư duy: đừng đọc hết

Không ai đọc hết 500.000 dòng. Đọc code giống **đọc bản đồ thành phố**: nắm các trục đường chính trước, rồi chỉ đi sâu vào khu phố bạn cần tới.

Mục tiêu: trả lời được **"để làm task X, tôi cần sửa ở đâu và việc đó ảnh hưởng gì?"**

## 2. Từ ngoài vào trong

| Bước | Xem gì | Trong TicketHub |
|---|---|---|
| 1. Mục đích | README, tài liệu sản phẩm | `README.md`, `docs/SWE-Roadmap.md` |
| 2. Chạy được | Hướng dẫn build, chạy test | `./mvnw verify`, chạy `--help` |
| 3. Ngôn ngữ nghiệp vụ | Glossary, tài liệu domain | `docs/glossary.md` |
| 4. Bức tranh kiến trúc | Sơ đồ, ADR | `docs/architecture/`, `docs/adr/` |
| 5. Cấu trúc thư mục | Các package/module chính | `domain`, `application`, `infrastructure`, `cli` |
| 6. Điểm vào | `main`, controller, consumer | `TicketHubApp.main` |
| 7. Một luồng cụ thể | Đi theo một request từ đầu tới cuối | `seat hold` → use case → domain |

## 3. Kỹ thuật

### Lần theo một luồng (trace)
Chọn **một** tính năng, đi từ điểm vào xuống tận database/domain. Dùng "Go to definition" và "Find usages" của IDE ([G1.07](07-ide-debugger.md)). Vẽ nhanh trên giấy: ai gọi ai.

### Đọc test trước
Test là **tài liệu sống** về hành vi mong đợi. `SeatTransitionTest` cho bạn bảng chuyển trạng thái đầy đủ chỉ trong một màn hình, nhanh hơn đọc `Seat.java` rồi tự suy ra.

### Dùng debugger để "xem" code chạy
Đặt breakpoint ở điểm vào, chạy, step từng bước. Code tĩnh khó hiểu thường trở nên rõ ràng khi thấy giá trị thật.

### Khảo cổ bằng Git
```bash
git log --oneline -- src/main/java/io/tickethub/domain/Seat.java   # lịch sử file
git blame Seat.java                                               # dòng này ai viết, commit nào
git show 5b45b3b                                                  # xem commit đó thay đổi gì, vì sao
git log -S "transition(" --oneline                                # commit nào thêm/xóa chuỗi này
```
Commit message tốt + link PR trả lời được câu "**vì sao** code lại viết thế này?". Đây là lý do Conventional Commits và thân commit giải thích "vì sao" quan trọng ([G1.03](03-branching-commit.md)).

### Tìm kiếm thông minh
```bash
grep -rn "class .*Exception" src/main     # danh sách lỗi nghiệp vụ
grep -rln "implements PricingPolicy" src  # mọi cài đặt của một interface
```

### Thử nghiệm an toàn
Sửa thử một dòng, chạy test xem cái gì đỏ → biết ngay phạm vi ảnh hưởng. Sau đó `git restore .`.

## 4. Ghi chú khi đọc

Viết lại những gì học được: sơ đồ luồng, danh sách thuật ngữ, câu hỏi chưa trả lời. Những ghi chú này thường trở thành **tài liệu onboarding** cho người sau. Đóng góp lại cho team là cách ghi điểm tốt nhất của người mới.

## 5. Hỏi đúng cách

Sau khi đã tự tìm 15–30 phút:
> "Mình đang tìm chỗ xử lý hết hạn hold. Mình đã xem `HoldService` và `ExpiryScheduler`, thấy `expireHolds` được gọi ở X nhưng không rõ ai gọi X. Bạn chỉ giúp được không?"

Câu hỏi cho thấy bạn đã tự tìm, giúp người kia trả lời nhanh.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Đọc từ file đầu tới file cuối | Bắt đầu từ mục tiêu cụ thể, lần theo một luồng |
| Chỉ đọc, không chạy | Chạy app, chạy test, debug |
| Sửa ngay khi chưa hiểu vì sao code viết như vậy | `git blame` + đọc PR gốc trước |
| Ngại hỏi cả tuần | Tự tìm có giới hạn thời gian, rồi hỏi có chuẩn bị |

## Tóm tắt

- Không đọc hết; đọc theo mục tiêu, từ ngoài vào trong.
- Đọc test, lần theo một luồng, dùng debugger và `git log`/`git blame`.
- Ghi chú lại và hỏi có chuẩn bị.

## Bài tập

1. Giả sử bạn mới vào team TicketHub. Trong 30 phút, vẽ sơ đồ: lệnh `tickethub --help` đi qua những class nào.
2. Dùng `git blame` trên `Money.java`: dòng `setScale(..., UNNECESSARY)` được thêm ở commit nào? Commit đó giải thích gì?
3. Chọn một thư viện open source nhỏ bạn từng dùng (ví dụ picocli). Tìm class xử lý `mixinStandardHelpOptions` trong 20 phút.

<details>
<summary>Xem đáp án</summary>

1. `TicketHubApp.main` → `newCommandLine()` tạo `CommandLine` của picocli → `execute(args)` → picocli thấy `--help` (nhờ `mixinStandardHelpOptions = true`) và tự in usage → trả mã thoát → `System.exit`.
2. Thuộc commit `feat(domain): add SeatCode, Money and Seat (#33)`. Mở PR #33 để đọc lý do (tiền VND không có số lẻ; số lẻ là lỗi nhập liệu nên ném lỗi thay vì làm tròn âm thầm).
3. Gợi ý: tìm chuỗi `mixinStandardHelpOptions` trong repo picocli; lần theo tới phần xử lý option `--help`/`--version`.

</details>

## Đọc thêm

- *Code Reading: The Open Source Perspective* (Diomidis Spinellis)
- *Software Engineering at Google*, chương 3 (Knowledge Sharing)
- "How to read code" của các dự án open source lớn trong CONTRIBUTING.md (ví dụ Spring Framework)
