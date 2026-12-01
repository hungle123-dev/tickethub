# G9.03 — CAP, PACELC và các mức nhất quán

> Mức: 🔴 · Đọc trong: 35 phút · Học trước: G9.02 · Roadmap: GĐ9 "CAP, PACELC, consistency models (strong, eventual)"

## Vì sao cần?

Khi dữ liệu nằm trên nhiều máy ([G9.02](02-replication-sharding.md)), mạng giữa chúng **có thể đứt**. Lúc đó hệ thống phải chọn: **từ chối phục vụ** để không trả dữ liệu sai, hay **vẫn phục vụ** với dữ liệu có thể cũ? Với vé concert, chọn sai nghĩa là bán một ghế cho hai người. Hiểu các mức nhất quán giúp bạn chọn **đúng mức cho từng phần** của hệ thống.

## 1. CAP

Trong hệ phân tán, khi xảy ra **phân vùng mạng** (Partition — các node không liên lạc được với nhau), bạn chỉ có thể giữ một trong hai:
- **C — Consistency** (ở đây nghĩa là *linearizability*): mọi lần đọc thấy lần ghi mới nhất, như thể chỉ có một bản dữ liệu.
- **A — Availability**: mọi node còn sống đều trả lời (không lỗi).

Phân vùng mạng **không phải tùy chọn**: nó sẽ xảy ra. Nên CAP thực chất là: **khi mạng đứt, chọn C hay A?**

| Lựa chọn | Hành vi khi mạng đứt | Ví dụ |
|---|---|---|
| **CP** | Phía không liên lạc được với đa số → **từ chối** (lỗi/timeout) | PostgreSQL leader đơn, etcd, ZooKeeper, Spanner |
| **AP** | Mọi phía vẫn nhận đọc/ghi → dữ liệu có thể **lệch nhau**, hòa giải sau | Cassandra, DynamoDB (mặc định), DNS |

Hiểu lầm hay gặp: "chọn 2 trong 3" như một thực đơn. Không thể "chọn CA" trong hệ phân tán thật.

## 2. PACELC

CAP chỉ nói về lúc mạng đứt. **PACELC** bổ sung lúc bình thường:
> Nếu có **P**artition: chọn **A** hoặc **C**; **E**lse (bình thường): chọn **L**atency hoặc **C**onsistency.

Ngay cả khi mạng ổn, nhất quán mạnh **tốn độ trễ** (phải chờ đồng bộ với node khác). Ví dụ: replication đồng bộ (C) chậm hơn bất đồng bộ (L).

## 3. Các mức nhất quán (từ mạnh tới yếu)

| Mức | Đảm bảo | Ví dụ dùng |
|---|---|---|
| **Linearizable** (strong) | Như một bản duy nhất; đọc luôn thấy ghi mới nhất | **Trạng thái ghế**, số dư tài khoản, khóa phân tán |
| **Sequential / Causal** | Các thao tác có quan hệ nhân quả được thấy đúng thứ tự (trả lời luôn sau câu hỏi) | Bình luận, chat |
| **Read-your-writes** | Bạn luôn thấy dữ liệu chính bạn vừa ghi | "Vé của tôi" sau khi mua |
| **Monotonic reads** | Không bao giờ thấy dữ liệu cũ hơn lần đọc trước | Danh sách đơn hàng |
| **Eventual** | Nếu ngừng ghi, cuối cùng mọi bản sao giống nhau | Số lượt xem, số ghế còn lại hiển thị, kết quả tìm kiếm |

Lưu ý: chữ "C" trong **ACID** (ràng buộc dữ liệu hợp lệ — [G0.17](../gd0-nen-tang/17-ly-thuyet-csdl.md)) **khác** chữ "C" trong CAP (linearizability). Cùng chữ, khác nghĩa.

## 4. Áp dụng cho TicketHub

Không phải mọi dữ liệu cần cùng một mức:

| Dữ liệu | Mức cần | Lý do | Cách đạt |
|---|---|---|---|
| Giữ/xác nhận ghế | **Strong** | Bán trùng là lỗi nghiêm trọng nhất | Một nguồn sự thật: PostgreSQL leader + khóa/điều kiện ([G4.07](../gd4-backend/07-locking-db.md)) |
| Thanh toán | **Strong** + idempotent | Tiền | Giao dịch DB + idempotency key ([G4.12](../gd4-backend/12-idempotency-retry.md)) |
| "Vé của tôi" | Read-your-writes | Người dùng phải thấy vé vừa mua | Đọc leader sau khi ghi |
| Số ghế còn lại trên trang sự kiện | **Eventual** | Lệch vài giây chấp nhận được; kiểm tra chính xác lúc giữ | Redis/cache/replica |
| Email xác nhận | Eventual | Đến sau vài giây không sao | Queue + outbox ([G9.05](05-pattern-phan-tan.md)) |
| Báo cáo doanh thu | Eventual | Dashboard trễ 1 phút không sao | Replica / kho phân tích |

Khi mạng đứt giữa app và DB leader: TicketHub chọn **CP cho việc giữ ghế** (trả lỗi "thử lại sau" tốt hơn bán trùng), nhưng **AP cho xem sự kiện** (phục vụ từ cache dù hơi cũ).

Đây là cách tư duy system design trưởng thành: **chọn mức nhất quán theo từng luồng nghiệp vụ**, dựa trên hậu quả nghiệp vụ của dữ liệu sai.

## 5. Bù trừ thay vì ngăn chặn

Một số hệ thống chọn AP và **sửa sai sau** (compensation): hãng bay bán quá số ghế (overbooking) rồi bồi thường cho người bị đẩy chuyến. Đó là **quyết định nghiệp vụ**, không chỉ kỹ thuật. Với TicketHub, chính sách "không bao giờ bán trùng" là yêu cầu → strong consistency cho ghế.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| "Chọn CA" | Phân vùng mạng luôn có thể xảy ra |
| Dùng một mức nhất quán cho cả hệ thống | Chọn theo từng luồng |
| Kiểm tra ghế trống bằng dữ liệu eventual (cache, replica) rồi ghi | Quyết định trên nguồn strong |
| Nhầm C của ACID với C của CAP | Hai khái niệm khác |
| Strong ở mọi nơi "cho chắc" | Tốn độ trễ và khả dụng; dùng eventual khi chấp nhận được |

## Tóm tắt

- CAP: khi mạng đứt, chọn nhất quán (từ chối) hoặc khả dụng (có thể sai).
- PACELC: lúc bình thường, chọn độ trễ hoặc nhất quán.
- Các mức: linearizable → causal → read-your-writes → monotonic → eventual.
- TicketHub: strong cho ghế và tiền; eventual cho hiển thị, email, báo cáo.

## Bài tập

1. Chọn mức nhất quán cho: (a) hàng chờ (waitlist) khi ghế được trả lại; (b) bộ đếm "1.234 người đang xem sự kiện này"; (c) đổi mật khẩu.
2. Redis lưu "ghế trống" để từ chối nhanh. Khi Redis nói "trống" nhưng DB nói "đã giữ", hệ thống nên làm gì?
3. Giải thích bằng ví dụ vì sao replication đồng bộ là lựa chọn "C" trong phần "E" của PACELC.

<details>
<summary>Xem đáp án</summary>

1. (a) Strong khi **cấp** ghế cho người đầu hàng chờ (không được cấp một ghế cho hai người); vị trí trong hàng hiển thị có thể eventual. (b) Eventual. (c) Strong (hoặc ít nhất mọi phiên cũ phải bị vô hiệu hóa ngay) — liên quan bảo mật.
2. Tin DB (nguồn sự thật): trả 409, và cập nhật lại Redis. Redis chỉ là bộ lọc nhanh để **từ chối sớm**, không bao giờ là căn cứ để **chấp nhận**.
3. Mỗi lần ghi phải chờ follower xác nhận qua mạng (thêm vài ms đến vài chục ms) để mọi bản sao luôn giống nhau → đổi độ trễ lấy nhất quán. Bất đồng bộ thì nhanh hơn nhưng follower có thể cũ.

</details>

## Đọc thêm

- *Designing Data-Intensive Applications* (Kleppmann), chương 9 (Consistency and Consensus)
- Martin Kleppmann: "Please stop calling databases CP or AP"
- jepsen.io/consistency (bản đồ các mô hình nhất quán)
