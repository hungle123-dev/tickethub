## Story

<!-- ID story trong backlog M0, ví dụ: SEAT-03. Thêm "Closes #<số issue>" để tự đóng issue khi merge. -->
Story: 
Closes #

## Thay đổi gì và vì sao

<!-- Tóm tắt ngắn: vấn đề, cách giải quyết, các lựa chọn đã cân nhắc. Quyết định lớn thì viết ADR và link ở đây. -->

## Cách kiểm tra

<!-- Lệnh để người review tự chạy lại, kèm kết quả mong đợi. -->
```
./mvnw verify
```

## Thuật toán & độ phức tạp

<!-- Bắt buộc với story thuộc epic SEAT. Xóa mục này nếu không áp dụng. -->
| Thao tác | CTDL / thuật toán | Thời gian | Bộ nhớ |
|---|---|---|---|
|  |  | O( ) | O( ) |

Phương án khác đã cân nhắc:

## Checklist tự review

**Code**
- [ ] Tên biến, hàm, class rõ nghĩa
- [ ] Hàm ngắn, mỗi hàm làm một việc
- [ ] Không còn code chết, code comment-out hoặc comment thừa
- [ ] `domain` không import từ `application`, `infrastructure`, `cli`
- [ ] Lỗi nghiệp vụ dùng exception riêng, không nuốt exception

**Test**
- [ ] Có unit test cho trường hợp thành công
- [ ] Có test cho trường hợp lỗi và trường hợp biên
- [ ] `./mvnw verify` chạy thành công trên máy

**Tài liệu & quy trình**
- [ ] Commit theo Conventional Commits
- [ ] Cập nhật README / CHANGELOG nếu người dùng thấy thay đổi
- [ ] Viết ADR nếu có quyết định thiết kế đáng ghi lại
- [ ] Đã ghi Big-O ở mục trên (nếu là thuật toán)
