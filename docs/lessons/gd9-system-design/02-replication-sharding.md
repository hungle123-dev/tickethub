# G9.02 — Replication và sharding

> Mức: 🔴 · Đọc trong: 40 phút · Học trước: G4.04–G4.07, M8 · Roadmap: GĐ9 "Replication, sharding/partitioning"

## Vì sao cần?

App đã scale ngang ([G9.01](01-scale.md)), giờ **database** thành nút cổ chai. Hai hướng:
- **Replication**: sao chép **cùng dữ liệu** ra nhiều máy → đọc nhiều hơn, chịu lỗi.
- **Sharding**: chia dữ liệu thành **phần khác nhau** trên nhiều máy → ghi nhiều hơn, lưu nhiều hơn.

## 1. Replication: leader–follower

```
            ghi ──► [Leader] ──(sao chép log)──► [Follower 1]  ◄── đọc
                                └────────────► [Follower 2]  ◄── đọc
```
- Mọi thao tác **ghi** vào leader; leader gửi thay đổi (WAL ở PostgreSQL) cho follower.
- **Đọc** từ follower (read replica) → giảm tải cho leader.
- Leader chết → **failover**: nâng một follower lên làm leader (RDS Multi-AZ tự làm).

### Đồng bộ hay bất đồng bộ?
| | Đồng bộ | Bất đồng bộ |
|---|---|---|
| Ghi xong khi | Leader **và** follower xác nhận | Chỉ leader xác nhận |
| ✅ | Follower luôn có dữ liệu mới nhất; failover không mất dữ liệu | Ghi nhanh; follower chậm không ảnh hưởng |
| ❌ | Ghi chậm hơn; follower chết thì leader kẹt | **Replication lag**; failover có thể mất vài giây dữ liệu |

Thường dùng: một follower đồng bộ (cho failover an toàn) + các follower bất đồng bộ (cho đọc).

### Replication lag và hậu quả
Follower có thể chậm vài ms đến vài giây:
- **Read-your-writes**: khách vừa xác nhận booking, trang "Vé của tôi" đọc từ replica → không thấy vé → hoảng loạn. Cách xử lý: đọc dữ liệu **của chính người dùng vừa ghi** từ leader (trong vài giây sau khi ghi), hoặc theo vị trí log.
- **Đọc lùi thời gian**: hai lần đọc vào hai replica khác nhau, lần sau thấy dữ liệu cũ hơn → gắn người dùng vào một replica.

**Quy tắc cho TicketHub**: mọi thao tác **quyết định** (kiểm tra ghế trống để giữ) phải dùng **leader**. Replica chỉ cho dữ liệu chấp nhận được cũ: danh sách sự kiện, báo cáo, tìm kiếm.

### Multi-leader và leaderless
- **Multi-leader**: nhiều nơi nhận ghi (nhiều region) → phải giải quyết **xung đột** khi hai nơi sửa cùng dữ liệu.
- **Leaderless** (Cassandra, DynamoDB): ghi/đọc nhiều node, dùng **quorum** (W + R > N).
- Với bán vé (cần một nguồn sự thật cho mỗi ghế), leader–follower là lựa chọn tự nhiên.

## 2. Sharding (partitioning)

Một leader không chịu nổi lượng ghi hoặc dữ liệu → chia dữ liệu thành **shard**, mỗi shard trên một máy (có replication riêng).

### Chọn shard key
| Cách | Ví dụ | ✅ | ❌ |
|---|---|---|---|
| **Theo khoảng** (range) | Sự kiện 1–1000 ở shard A, 1001–2000 ở shard B | Truy vấn theo khoảng hiệu quả | **Hot spot**: sự kiện mới nhất (đang bán) đều nằm ở shard cuối |
| **Theo hash** | `hash(event_id) % N` | Phân phối đều | Truy vấn theo khoảng phải hỏi mọi shard |
| **Consistent hashing** | Vòng hash, mỗi node giữ một đoạn | Thêm/bớt node chỉ di chuyển ít dữ liệu | Phức tạp hơn |
| **Theo thư mục** (directory) | Bảng tra `event_id → shard` | Linh hoạt, di chuyển được từng key | Bảng tra là thành phần thêm phải quản lý |

Shard key tốt cho TicketHub: **`event_id`**. Mọi thứ của một sự kiện (ghế, hold, booking) nằm **cùng một shard** → giao dịch giữ ghế vẫn là **giao dịch cục bộ** trên một DB, không cần giao dịch phân tán.

Nhưng: một concert siêu hot = **một shard bị dồn tải** (hot partition). Sharding theo sự kiện không giúp được khi tải dồn vào **một** sự kiện. Lúc đó cần: waiting room, Redis làm lớp kiểm tra nhanh, chia sơ đồ ghế theo khu (khu A, khu B) thành đơn vị nhỏ hơn.

### Cái giá của sharding
- Truy vấn **xuyên shard** (báo cáo doanh thu toàn hệ thống) phải gom từ mọi shard → thường dùng kho dữ liệu riêng cho phân tích.
- Giao dịch xuyên shard → saga ([G9.05](05-pattern-phan-tan.md)).
- **Resharding** (thêm shard) khó và rủi ro.
- Độ phức tạp vận hành tăng mạnh.

→ **Sharding là biện pháp cuối cùng.** Trước đó: tối ưu truy vấn + index ([G4.05](../gd4-backend/05-index.md)), cache ([G4.10](../gd4-backend/10-caching-redis.md)), read replica, scale dọc, **partitioning trong một DB** (PostgreSQL declarative partitioning theo thời gian cho bảng lớn như `bookings`), tách dữ liệu theo chức năng (DB riêng cho từng service).

Dịch vụ như Citus (PostgreSQL phân tán), Vitess (MySQL), CockroachDB, Spanner làm sharding "trong suốt" hơn, nhưng vẫn cần hiểu shard key.

## Trong TicketHub (M8)

- Read replica cho `GET /events`, tìm kiếm, báo cáo; ghi và kiểm tra ghế luôn trên leader.
- Đọc-sau-ghi: trang "Vé của tôi" đọc leader.
- **Không** shard; viết **ADR** phân tích: khi nào cần shard, shard key `event_id`, vấn đề hot partition và cách xử lý. Đây là bài tập tư duy giá trị cho phỏng vấn.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Kiểm tra ghế trống trên replica | Thao tác quyết định dùng leader |
| Quên replication lag → người dùng không thấy dữ liệu vừa ghi | Read-your-writes |
| Shard quá sớm | Tối ưu, cache, replica, scale dọc trước |
| Shard key làm dữ liệu một giao dịch nằm rải rác | Key giữ dữ liệu liên quan cùng shard |
| Shard theo thời gian → shard mới nhất nóng | Hash hoặc key khác |

## Tóm tắt

- Replication: leader nhận ghi, follower phục vụ đọc + failover; đồng bộ vs bất đồng bộ; replication lag.
- Thao tác quyết định đọc leader; read-your-writes.
- Sharding: chia dữ liệu theo key (range, hash, consistent hashing, directory); key giữ giao dịch trong một shard.
- Hot partition; truy vấn/giao dịch xuyên shard; sharding là biện pháp cuối.

## Bài tập

1. Khách xác nhận booking rồi bị chuyển ngay sang trang "Vé của tôi" và thấy trống. Giải thích và đưa 2 cách sửa.
2. Vì sao `customer_id` là shard key kém cho bảng ghế/hold?
3. Với `hash(event_id) % 4`, thêm shard thứ 5 thì khoảng bao nhiêu % dữ liệu phải di chuyển? Consistent hashing thì sao?

<details>
<summary>Xem đáp án</summary>

1. Booking ghi vào leader, trang "Vé của tôi" đọc replica chưa kịp nhận. Sửa: (a) đọc từ leader cho dữ liệu của chính người dùng trong N giây sau khi ghi (đánh dấu bằng cookie/thời điểm ghi cuối); (b) trả luôn booking trong response xác nhận, frontend hiển thị ngay mà không đọc lại.
2. Ghế và hold thuộc về **sự kiện**; nhiều khách cùng tranh một ghế → dữ liệu một ghế liên quan tới nhiều shard → kiểm tra "ghế còn trống" không còn là giao dịch cục bộ, mất đảm bảo không bán trùng.
3. Từ `% 4` sang `% 5`, một key giữ nguyên shard khi `h % 4 == h % 5`, xác suất khoảng 1/5 → **~80%** dữ liệu phải di chuyển. Consistent hashing: chỉ ~1/5 (**~20%**) — phần mà node mới nhận.

</details>

## Đọc thêm

- *Designing Data-Intensive Applications* (Kleppmann), chương 5 (Replication), 6 (Partitioning)
- PostgreSQL docs: "High Availability, Load Balancing, and Replication"; "Table Partitioning"
