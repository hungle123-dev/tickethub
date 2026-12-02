# G9.02 — Replication và sharding

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M8) |
| **Thời lượng** | Đọc 100–120 phút · Luyện tập 2 giờ (giấy bút và hai file Java nhỏ) |
| **Cần biết trước** | [G9.01 Scale](01-scale.md) (stateless, trạng thái đẩy xuống DB) · [G0.07 Hash map](../gd0-nen-tang/07-hash-map-set.md) (hàm băm, `mod N`) · [G4.06 Transaction](../gd4-backend/06-transaction.md) · [G4.10 Caching với Redis](../gd4-backend/10-caching-redis.md) (key `hold:{evt42}:A1`) |
| **Dùng cho** | **M8**: phần database của design doc "Scaling TicketHub cho flash sale", ADR "khi nào shard" · nền cho [G9.03](03-cap-consistency.md) |
| **Roadmap** | GĐ9 — Replication (leader–follower), sharding/partitioning |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Mô phỏng** từng bước một lần ghi đi từ leader sang follower qua WAL, và chỉ ra lúc nào dữ liệu "có" ở follower.
2. **So sánh** replication đồng bộ và bất đồng bộ bằng timeline, và chọn mức `synchronous_commit` hợp lý cho TicketHub.
3. **Tái hiện** bug "khách đặt vé xong không thấy vé" (read-your-writes), giải thích bằng replication lag, và **sửa** nó bằng ít nhất ba cách.
4. **Mô tả** các bước failover và hai rủi ro lớn của nó: mất lần ghi đã xác nhận, và split brain.
5. **Chọn** shard key cho dữ liệu TicketHub và chứng minh lựa chọn bằng các truy vấn chính; **giải thích** vì sao một sự kiện hot vẫn dồn vào một shard.
6. **Mô phỏng** consistent hashing trên vòng băm khi thêm và bớt node, và **tự cài** nó bằng `TreeMap`.

## Bản đồ bài học

```
 1. Bài toán: DB nghẹt lúc 20:00 ──► 2. Trực giác: sổ cái và bản photo
                                              │
 5. Replication lag, read-your-writes ◄── 4. Đồng bộ / bất đồng bộ ◄── 3. Leader–follower, WAL
        │
        ▼
 6. Failover ──► 7. Multi-leader, leaderless (lướt) ──► 8. Sharding, chọn shard key
                                                              │
 11. Cái giá của sharding ◄── 10. Resharding, consistent hashing ◄── 9. Hot partition
        │
        ▼
 12. Luyện tập ──► 13. Áp dụng M8 ──► 14. Sai lầm ──► 15. Phỏng vấn ──► 16. Ôn tập
```

---

## 1. Bài toán: PostgreSQL nghẹt lúc 20:00

### 1.1. Tình huống

Bài [G9.01](01-scale.md) đã đưa app về dạng **stateless**: 20 instance giống hệt nhau, lượt giữ ghế ở Redis, booking ở **một** PostgreSQL. Load test Rock Night (200.000 người, 2.574 ghế) cho kết quả:

```
20:00:00  App: CPU 40%. Redis: ổn.
20:00:05  PostgreSQL: CPU 95%, độ trễ truy vấn p99 từ 5 ms lên 800 ms.
20:00:10  App bắt đầu timeout chờ kết nối DB. Khách thấy lỗi 503.
```

Mở thống kê truy vấn, bạn thấy phần lớn là **đọc**:

| Truy vấn | Tỉ lệ ước lượng | Loại |
|---|---|---|
| Cache sơ đồ ghế bị miss, đọc ghế `BOOKED` | 35% | Đọc |
| "Vé của tôi" (khách tải lại liên tục để xem đã có vé chưa) | 30% | Đọc |
| Danh sách sự kiện, tìm kiếm | 15% | Đọc |
| Báo cáo doanh thu của ban tổ chức (họ mở dashboard cũng lúc 20:00) | 10% | Đọc, rất nặng |
| Tạo booking (xác nhận) | 10% | **Ghi** |

(Tỉ lệ là giả định để minh họa; ở M8 bạn lấy số thật từ `pg_stat_statements`.)

Và một nỗi lo khác: **đây là một máy duy nhất**. 20:01 máy này chết thì không ai mua được vé, và mọi booking chưa sao lưu có thể mất.

### 1.2. Hai câu hỏi, hai kỹ thuật

| Câu hỏi | Kỹ thuật | Ý tưởng |
|---|---|---|
| Làm sao **đọc** nhiều hơn và **sống sót** khi một máy chết? | **Replication** (nhân bản) | Chép **cùng dữ liệu** ra nhiều máy |
| Làm sao **ghi** nhiều hơn và **lưu** nhiều hơn sức một máy? | **Sharding** (phân mảnh) | Chia dữ liệu thành **các phần khác nhau**, mỗi phần một máy |

Hai kỹ thuật thường đi cùng nhau: mỗi shard lại có replication của riêng nó.

> 💬 **Nói thật:** với Rock Night, **replication là đủ** và là việc của M8. Sharding thì TicketHub gần như chắc chắn chưa cần, kể cả ở M8: 2.574 ghế và vài chục nghìn booking một đêm vừa vặn trong một PostgreSQL. Ta vẫn học sharding kỹ vì (1) design doc M8 cần một mục "khi nào thì shard và shard thế nào", (2) đây là câu hỏi phỏng vấn kinh điển, và (3) nó dạy một điều quan trọng: **sự kiện hot không chia nhỏ được**.

---

## 2. Trực giác: sổ cái và bản photo

Một hãng bán vé thời chưa có máy tính, có **một cuốn sổ cái** ở trụ sở ghi mọi vé đã bán.

**Replication:** trụ sở photo sổ cái gửi cho các chi nhánh để khách đến **tra cứu**. Muốn **bán** vé (ghi) thì vẫn phải gọi điện về trụ sở. Bản photo gửi đi sau, nên chi nhánh có thể thấy sổ **cũ** vài phút. Khách vừa mua ở trụ sở, chạy sang chi nhánh tra thì chưa thấy tên mình. Đó là **replication lag**.

Trụ sở cháy? Chi nhánh có bản photo mới nhất được nâng lên làm trụ sở mới. Đó là **failover**. Nhưng những vé bán sau lần photo cuối cùng thì **mất**.

**Sharding:** cuốn sổ quá dày, một người ghi không kịp. Hãng chia thành nhiều cuốn: sổ 1 cho các sự kiện mã chẵn, sổ 2 cho mã lẻ, mỗi cuốn một người ghi. Ghi nhanh gấp đôi. Nhưng muốn biết "khách Nguyễn Văn A đã mua những vé nào" thì phải lật **cả hai** cuốn. Và nếu một sự kiện cực hot, người giữ cuốn sổ của sự kiện đó vẫn ngập việc, người kia ngồi chơi. Đó là **hot partition**.

---

## 3. Replication leader–follower

### 3.1. Định nghĩa

Trong mô hình **leader–follower** (còn gọi primary–standby, hay master–replica):

- **Một** node là **leader**. Mọi lần **ghi** đi vào leader.
- Các node còn lại là **follower** (replica). Chúng nhận dòng thay đổi từ leader và áp dụng theo **đúng thứ tự**.
- Đọc có thể đi vào leader hoặc follower. Follower phục vụ đọc gọi là **read replica**.

```
                ghi                        sao chép thay đổi
  app ─────────────────► [ Leader ] ──────────────────┬──► [ Follower 1 ] ◄── đọc
                              ▲                       └──► [ Follower 2 ] ◄── đọc
                              └── đọc cần dữ liệu mới nhất
```

### 3.2. Bên trong PostgreSQL: WAL đi từ leader sang follower

Mọi thay đổi trong PostgreSQL được ghi trước vào **WAL** (Write-Ahead Log, nhật ký ghi trước): một file nối đuôi, mỗi bản ghi mô tả một thay đổi ở mức trang dữ liệu. Mỗi vị trí trong WAL có một số tăng dần gọi là **LSN** (Log Sequence Number), viết dạng `0/3000060`. WAL vốn để phục hồi sau khi sập máy: chạy lại WAL là dựng lại được dữ liệu. Replication tận dụng đúng ý đó: **gửi WAL cho máy khác chạy lại**.

Các tiến trình tham gia (tên thật trong PostgreSQL):

- Trên leader: **walsender**, gửi WAL cho từng follower.
- Trên follower: **walreceiver**, nhận WAL và ghi xuống đĩa; tiến trình **startup** đọc WAL đó và **áp dụng** (replay) vào dữ liệu.
- Follower nhận truy vấn chỉ đọc trong lúc replay gọi là **hot standby** (`hot_standby = on`, mặc định từ PostgreSQL 10).

Theo dõi một lần u1 xác nhận booking Rock Night. Để dễ đọc, viết LSN là số nguyên nhỏ:

| Bước | Sự việc | Leader: WAL đã ghi đĩa | Follower: đã nhận | Follower: đã replay | Booking b-3 thấy được ở follower? |
|---|---|---|---|---|---|
| 0 | Trước khi xác nhận | 100 | 100 | 100 | Chưa có |
| 1 | Leader chạy `INSERT INTO bookings ...`, ghi bản ghi WAL ở LSN 101 | 101 (chưa commit) | 100 | 100 | Không |
| 2 | Leader ghi bản ghi `COMMIT` ở LSN 102, flush xuống đĩa, trả "OK" cho app | **102** | 100 | 100 | Không |
| 3 | walsender gửi LSN 101–102, walreceiver ghi xuống đĩa follower | 102 | **102** | 100 | Không |
| 4 | Tiến trình startup replay tới 102 | 102 | 102 | **102** | **Có** |

Điểm mấu chốt: ở **bước 2** app đã nhận "OK" và chuyển khách sang trang "Vé của tôi", nhưng tới **bước 4** follower mới thấy b-3. Khoảng giữa bước 2 và bước 4 chính là **replication lag**. Bình thường nó cỡ vài mili-giây; khi follower bận (đang chạy báo cáo nặng, đĩa chậm, mạng nghẽn) nó có thể lên vài giây hoặc hơn.

### 3.3. Read replica giúp gì cho Rock Night

Chuyển các truy vấn chịu được dữ liệu hơi cũ sang follower:

| Truy vấn | Đi đâu | Lý do |
|---|---|---|
| Danh sách sự kiện, tìm kiếm | Replica | Cũ vài giây không sao |
| Báo cáo doanh thu | Replica riêng cho báo cáo | Truy vấn nặng không được làm chậm luồng bán vé |
| Cache sơ đồ ghế bị miss | Replica (chấp nhận được, xem bên dưới) | Chỉ để **xem**; quyết định giữ ghế nằm ở Redis và ràng buộc trên leader |
| "Vé của tôi" | **Cẩn thận**: mục 5 | Khách vừa ghi xong |
| Tạo booking | **Leader** | Ghi |

Với bảng giả định ở mục 1.1, khoảng 60% tải đọc rời khỏi leader. Leader chỉ còn ghi và vài truy vấn cần dữ liệu mới nhất.

---

## 4. Đồng bộ hay bất đồng bộ

### 4.1. Hai timeline

**Bất đồng bộ (asynchronous):** leader commit xong là trả lời app ngay, không chờ follower.

```
app        leader                  follower
 │ COMMIT ──►│ ghi WAL, flush
 │◄── OK ────│
 │           │── gửi WAL ─────────►│ (có thể tới sau 2 ms, hoặc 2 giây, hoặc không bao giờ nếu leader chết)
```

**Đồng bộ (synchronous):** leader chờ ít nhất một follower xác nhận đã nhận WAL rồi mới trả lời app.

```
app        leader                  follower
 │ COMMIT ──►│ ghi WAL, flush
 │           │── gửi WAL ─────────►│ ghi xuống đĩa
 │           │◄──── đã nhận ───────│
 │◄── OK ────│
```

### 4.2. Đánh đổi

| | Bất đồng bộ | Đồng bộ |
|---|---|---|
| Độ trễ commit | Chỉ của leader | Cộng thêm ít nhất một vòng mạng tới follower (cùng vùng: cỡ dưới 1 ms đến vài ms; khác vùng địa lý: vài chục ms trở lên) |
| Leader chết ngay sau "OK" | Lần ghi đó **có thể mất** khi failover | Lần ghi đó **đã có** trên follower đồng bộ |
| Follower đồng bộ chết hoặc chậm | Không ảnh hưởng | **Mọi commit bị treo** chờ, cho tới khi có follower đồng bộ khác hoặc bạn đổi cấu hình |
| Follower có dữ liệu mới nhất? | Không đảm bảo | Đã **nhận**; đã replay hay chưa còn tùy mức (4.3) |

Cách phổ biến là **bán đồng bộ** (semi-synchronous): **một** follower đồng bộ (ứng viên failover, không mất dữ liệu), các follower còn lại bất đồng bộ (phục vụ đọc, không làm chậm commit). Nếu follower đồng bộ chết, một follower khác được chỉ định thay.

Đây chính là chữ "E" trong PACELC ở [G9.03](03-cap-consistency.md): ngay cả khi mạng bình thường, muốn nhất quán hơn thì phải trả bằng độ trễ.

### 4.3. Các mức `synchronous_commit` trong PostgreSQL

Khi đã khai báo follower đồng bộ bằng `synchronous_standby_names` (ví dụ `FIRST 1 (s1, s2)`: s1 là follower đồng bộ, s1 chết thì s2 thay; hoặc `ANY 1 (s1, s2)`: chỉ cần một trong hai xác nhận), tham số `synchronous_commit` quyết định leader **chờ tới đâu**:

| Giá trị | Leader trả "OK" khi | Ghi chú |
|---|---|---|
| `off` | Chưa cần flush WAL của chính leader | Nhanh nhất; leader sập có thể mất vài giao dịch vừa "OK" (dữ liệu không hỏng, chỉ mất phần cuối) |
| `local` | WAL đã flush trên leader | Không chờ follower |
| `remote_write` | Follower đã **ghi** WAL (vào bộ nhớ hệ điều hành, chưa chắc xuống đĩa) | |
| `on` (mặc định) | Follower đã **flush** WAL xuống đĩa | Nếu không khai báo follower đồng bộ nào thì `on` chỉ chờ flush trên leader |
| `remote_apply` | Follower đã **replay**, tức truy vấn trên follower đã thấy dữ liệu | Chậm nhất; là mức duy nhất trong bảng đảm bảo đọc follower đồng bộ thấy ngay |

Một chi tiết hay: `synchronous_commit` đặt được **cho từng giao dịch** (`SET LOCAL synchronous_commit = ...`). TicketHub có thể dùng mức mạnh cho giao dịch tạo booking và mức nhẹ cho việc ghi log thống kê.

> ✅ **Tự kiểm tra 4:** (a) Với `synchronous_commit = on` và một follower đồng bộ, sau khi app nhận "OK", truy vấn trên follower đó có chắc thấy booking không? (b) Vì sao không đặt **mọi** follower là đồng bộ?
> <details><summary>Đáp án</summary>(a) Không chắc. <code>on</code> chỉ đảm bảo follower đã flush WAL xuống đĩa (không mất khi failover), chưa đảm bảo đã replay. Muốn chắc thấy ngay thì cần <code>remote_apply</code>. (b) Commit phải chờ follower chậm nhất trong nhóm phải chờ, và bất kỳ follower nào chết cũng có thể làm treo mọi commit. Càng nhiều follower đồng bộ, độ trễ và rủi ro treo càng tăng.</details>

---

## 5. Replication lag và bug "đặt vé xong không thấy vé"

### 5.1. Tái hiện bug, từng bước

App định tuyến mọi `GET` sang replica, mọi `POST` sang leader. Replication bất đồng bộ, lúc 20:00 replica đang chậm **800 ms** vì phải chạy báo cáo doanh thu.

| Thời điểm | Sự việc | Leader | Replica |
|---|---|---|---|
| 20:00:12.000 | u1 `POST /bookings {h-7}` | Commit b-3 | Chưa có b-3 |
| 20:00:12.030 | App trả `201`, trình duyệt chuyển sang "Vé của tôi" | | |
| 20:00:12.060 | `GET /me/bookings` → **replica** | | **Không có b-3** → trả `[]` |
| 20:00:12.061 | u1 thấy "Bạn chưa có vé nào" | | |
| 20:00:12.800 | Replica replay tới b-3 | | Có b-3 |
| 20:00:12.900 | u1 hoảng, bấm "Mua lại" cho ghế khác, hoặc gọi tổng đài | | |

Không có dữ liệu nào sai. Booking vẫn nằm an toàn trên leader. Nhưng với u1, hệ thống **nói dối**. Đảm bảo bị vi phạm ở đây có tên: **read-your-writes** (đọc thấy được chính lần ghi của mình): sau khi một người ghi thành công, mọi lần đọc **của chính người đó** phải thấy lần ghi ấy. (Người khác thấy chậm hơn một chút thì không sao.) Định nghĩa chính xác các mức nhất quán ở [G9.03](03-cap-consistency.md).

### 5.2. Ba cách sửa

**Cách 1: đọc leader trong một khoảng sau khi ghi.** Khi khách ghi gì đó, lưu thời điểm ghi cuối (trong cookie, hoặc trong Redis theo `customerId`). Trong **N giây** sau đó, mọi đọc dữ liệu **của chính khách đó** đi vào leader.

- Ưu: đơn giản.
- Nhược: N chọn bao nhiêu? Lag thường 10 ms nhưng lúc cao điểm 3 giây. Chọn N quá nhỏ thì bug vẫn còn lúc cao điểm, đúng lúc nhiều người mua nhất. Chọn N lớn thì nhiều đọc dồn về leader.

**Cách 2: so vị trí WAL (LSN).** Sau khi commit, app lấy LSN hiện tại của leader (`SELECT pg_current_wal_lsn()`) và trả cho client (cookie hoặc header). Lần đọc sau, app hỏi replica đã replay tới đâu (`SELECT pg_last_wal_replay_lsn()`):

```
replica đã replay ≥ LSN của khách  →  đọc replica, chắc chắn thấy lần ghi của khách
ngược lại                          →  đọc leader (hoặc chờ một chút rồi hỏi lại)
```

- Ưu: chính xác. Replica nhanh thì vẫn dùng replica; chậm thì mới về leader.
- Nhược: phải mang LSN theo qua các request, code định tuyến phức tạp hơn.

**Cách 3: không đọc lại.** Response của `POST /bookings` trả về **đầy đủ booking** vừa tạo. Trang "Vé của tôi" hiển thị booking đó ngay từ dữ liệu đã có, gộp với danh sách tải từ replica.

- Ưu: không tốn truy vấn nào.
- Nhược: chỉ chữa cho đúng một màn hình ngay sau khi ghi. Khách bấm F5 thì lại đọc replica.

Trong thực tế thường **kết hợp**: cách 3 cho trải nghiệm tức thì, cách 1 hoặc 2 cho các lần tải lại.

### 5.3. Bug thứ hai: thời gian chạy lùi (monotonic reads)

Có **hai** replica, R1 chậm 50 ms, R2 chậm 2 giây. LB chia đọc lần lượt.

| Thời điểm | Sự việc | Kết quả |
|---|---|---|
| 20:00:20.0 | Ghế A1 được bán (leader) | |
| 20:00:20.1 | u5 xem sơ đồ → R1 (đã có) | A1 = `BOOKED` |
| 20:00:20.5 | u5 tải lại → R2 (chưa có) | A1 = **`AVAILABLE`** |

u5 thấy ghế "được trả lại", bấm giữ, nhận 409. Đảm bảo bị vi phạm là **monotonic reads** (đọc đơn điệu): đã thấy dữ liệu mới thì không bao giờ thấy lại dữ liệu cũ hơn. Cách sửa: mỗi khách luôn đọc từ **cùng một** replica, ví dụ chọn replica theo `hash(customerId) mod số_replica`. (Replica đó chết thì phải chuyển sang replica khác, và lúc đó vẫn có thể thấy lùi một lần.)

### 5.4. Quy tắc vàng: quyết định không đọc từ replica

Đọc replica để **xem** thì được. Đọc replica để **quyết định** thì không:

```
✗  SELECT status FROM seats WHERE ... (replica)  →  "AVAILABLE"  →  INSERT booking
   Replica có thể cũ: ghế đã bán từ 500 ms trước.
✓  Quyết định bằng một thao tác nguyên tử ở nguồn sự thật:
   Redis SET NX (giữ ghế), và ràng buộc duy nhất trên leader (xác nhận).
```

### 5.5. Đo replication lag

| Ở đâu | Truy vấn | Ý nghĩa |
|---|---|---|
| Leader | `SELECT application_name, write_lag, flush_lag, replay_lag FROM pg_stat_replication;` | Từ PostgreSQL 10: thời gian từ lúc leader ghi WAL tới lúc follower ghi, flush, replay |
| Follower | `SELECT now() - pg_last_xact_replay_timestamp();` | Bao lâu kể từ giao dịch cuối cùng được replay |
| Follower | `SELECT pg_last_wal_receive_lsn(), pg_last_wal_replay_lsn();` | Đã nhận tới đâu, đã replay tới đâu |

Bẫy của truy vấn thứ hai: khi leader **không có ghi nào** (2 giờ sáng), con số này tăng dần dù follower không hề chậm, vì "giao dịch cuối cùng" đã cũ. Alert dựa trên nó cần tính tới điều đó.

Đưa replication lag vào dashboard và alert của M6 ([G7.03](../gd7-giam-sat/03-health-alerting.md)): lag vượt ngưỡng thì router nên tạm thời đưa mọi đọc quan trọng về leader.

---

## 6. Failover: khi leader chết

### 6.1. Các bước

**Failover** là nâng một follower lên làm leader mới khi leader cũ chết.

```
Bước 1. Phát hiện: leader không trả lời heartbeat trong T giây (ví dụ 30 giây).
Bước 2. Chọn leader mới: follower có dữ liệu mới nhất (LSN lớn nhất),
        lý tưởng là follower đồng bộ.
Bước 3. Nâng cấp (promote): follower đó ngừng replay, bắt đầu nhận ghi.
Bước 4. Đổi hướng: app và các follower khác chuyển sang leader mới
        (qua địa chỉ IP ảo, DNS, hoặc proxy/pooler biết ai là leader).
Bước 5. Rào chắn (fencing): bảo đảm leader cũ, nếu sống lại, KHÔNG nhận ghi nữa.
```

Công cụ phổ biến: **Patroni** (dùng một kho cấu hình phân tán như etcd để bầu leader và giữ "khóa leader" có thời hạn), hoặc dịch vụ quản lý của cloud (AWS RDS Multi-AZ, Google Cloud SQL HA) làm thay bạn các bước trên.

### 6.2. Rủi ro 1: mất lần ghi đã xác nhận

Replication **bất đồng bộ**, timeline lúc 20:03:

| Thời điểm | Sự việc |
|---|---|
| 20:03:00.000 | u1 xác nhận, leader commit b-91 (A7), trả `201`. Outbox đẩy email "Vé của bạn: A7" ([G9.05](05-pattern-phan-tan.md)) |
| 20:03:00.002 | Leader **chết** trước khi gửi WAL chứa b-91 cho follower |
| 20:03:30 | Failover: follower F1 lên làm leader. **F1 không có b-91** |
| 20:03:40 | Trên leader mới, A7 đang trống. u2 giữ và mua A7 thành công: b-92 |
| 20:00 ngày diễn | u1 và u2 cùng cầm vé A7 tới cổng |

Đây là lý do TicketHub cần **ít nhất một follower đồng bộ** làm ứng viên failover: lần ghi nào đã trả "OK" thì chắc chắn nằm trên ứng viên đó.

### 6.3. Rủi ro 2: split brain (hai bộ não)

Leader cũ không chết, chỉ bị **cô lập** khỏi mạng một lúc (hoặc tạm đứng hình vì một đợt garbage collection dài, hay máy ảo bị tạm dừng). Hệ thống tưởng nó chết, nâng F1 lên. Rồi leader cũ quay lại và **vẫn tin mình là leader**. Một số instance app còn trỏ vào nó. Giờ có **hai** leader cùng nhận ghi, mỗi bên một phiên bản sự thật, và không có cách tự động gộp chúng mà không mất dữ liệu.

Cách chặn là **fencing**: leader mới chỉ hoạt động khi leader cũ **chắc chắn** không ghi được nữa. Ví dụ Patroni: leader phải gia hạn "khóa leader" trong etcd định kỳ; không gia hạn được (vì bị cô lập) thì **tự hạ cấp** thành follower, trước khi khóa hết hạn và node khác được bầu. Cách mạnh tay hơn có tên STONITH ("Shoot The Other Node In The Head"): tắt hẳn nguồn máy cũ.

### 6.4. Chọn thời gian chờ T

| T ngắn (ví dụ 5 giây) | T dài (ví dụ 60 giây) |
|---|---|
| Leader chết thật thì hệ thống hồi phục nhanh | Leader chết thật thì 60 giây không bán được vé |
| Nhưng **lúc 20:00**, leader bận tới mức trả lời heartbeat chậm → bị coi là chết → failover **đúng lúc tải cao nhất** → leader mới nhận cả đống tải cộng thêm chi phí chuyển đổi → có thể chết tiếp | Ít failover nhầm |

Không có con số đúng cho mọi hệ thống. Quan trọng là **biết** đánh đổi này và **thử** failover trong load test trước ngày mở bán (mục 13.5). M9 (chaos) sẽ làm đúng việc này.

---

## 7. Multi-leader và leaderless (lướt qua)

Leader–follower có một điểm yếu: **mọi** lần ghi phải qua một leader. Hai mô hình khác:

**Multi-leader:** nhiều node cùng nhận ghi, thường là một leader ở mỗi trung tâm dữ liệu. Ghi nhanh ở mọi vùng. Nhưng hai vùng có thể **cùng sửa một dữ liệu**: Hà Nội bán A1 cho u1, TP.HCM bán A1 cho u2 trong cùng một giây. Phải có luật **giải quyết xung đột**, và với ghế thì không có luật nào làm cả hai khách vui.

**Leaderless (không có leader):** client ghi vào nhiều node và đọc từ nhiều node, dùng **quorum** (đa số). Với N bản sao, ghi thành công khi W node xác nhận, đọc hỏi R node. Nếu **W + R > N** thì tập node được ghi và tập node được đọc **luôn giao nhau** ít nhất một node, nên lần đọc có cơ hội thấy giá trị mới nhất.

Ví dụ N = 3, W = 2, R = 2:

```
Ghi A1=u1:   node1 ✓   node2 ✓   node3 ✗ (chưa nhận)
Đọc R=2, hỏi node2 và node3:
             node2: u1 (mới)   node3: trống (cũ)   → chọn giá trị có phiên bản mới hơn: u1
Hỏi node1 và node3, hay node1 và node2: cũng luôn có ít nhất một node có u1.
```

Cassandra và Amazon DynamoDB thuộc họ này (bắt nguồn từ bài báo Dynamo của Amazon, 2007). Lưu ý: quorum **chưa** tự động cho nhất quán mạnh trong mọi trường hợp (ví dụ khi hai lần ghi đồng thời, hoặc khi hệ thống dùng "sloppy quorum" ghi tạm vào node khác). Chi tiết ở *DDIA* chương 5.

**Với TicketHub:** mỗi ghế cần **một** nguồn sự thật và một quyết định duy nhất "ai giữ A1". Leader–follower là lựa chọn tự nhiên. Multi-leader và leaderless hợp với dữ liệu chịu được xung đột hoặc gộp được (giỏ hàng, bộ đếm lượt xem).

---

## 8. Sharding: chia dữ liệu ra nhiều máy

### 8.1. Khi nào replication không đủ

Replication nhân **đọc**, không nhân **ghi**: mọi follower phải chạy lại **mọi** lần ghi của leader. Nếu leader không kịp ghi, thêm follower không giúp gì. Hai tín hiệu cần sharding:

- Lượng **ghi** vượt sức một leader, dù đã tối ưu và scale dọc.
- Lượng **dữ liệu** (hoặc phần dữ liệu "nóng" cần nằm trong RAM) vượt sức một máy.

Ví dụ giả định: năm 2032, TicketHub bán vé cho cả nước, mỗi tối có hàng trăm sự kiện mở bán cùng lúc, tổng lượng ghi vượt khả năng một PostgreSQL. Lúc đó mới nói chuyện shard.

### 8.2. Định nghĩa

**Sharding** (hay **partitioning**; hai từ thường dùng thay nhau) là chia dữ liệu thành các phần **không chồng nhau** gọi là **shard** (hay partition), mỗi shard nằm trên một node (và có replication riêng). Mỗi dòng dữ liệu thuộc đúng một shard, xác định bằng **shard key**.

```
                      app (biết luật: shard = f(event_id))
               ┌─────────────┼─────────────┬─────────────┐
               ▼             ▼             ▼             ▼
          [shard 0]     [shard 1]     [shard 2]     [shard 3]
         leader + 2    leader + 2    leader + 2    leader + 2
          follower      follower      follower      follower
```

### 8.3. Ba cách chia

**Theo khoảng (range):** `event_id` 1–1000 ở shard 0, 1001–2000 ở shard 1... Truy vấn theo khoảng ("các sự kiện từ 1500 đến 1600") chỉ đụng một shard. Nhưng `event_id` tăng dần theo thời gian, nên **mọi sự kiện mới, tức là các sự kiện đang mở bán, dồn vào shard cuối cùng**. Shard cũ chứa sự kiện đã diễn ra thì gần như không ai đụng tới.

**Theo hash:** `shard = hash(event_id) mod N`. Hàm băm trộn đều, nên sự kiện mới rải đều ra mọi shard. Đổi lại, truy vấn theo khoảng phải hỏi **mọi** shard. Và đổi N là rắc rối lớn (mục 10).

**Theo bảng tra (directory):** một bảng nhỏ ghi `event_id → shard`. Linh hoạt nhất: chuyển được từng sự kiện riêng lẻ (ví dụ đưa Rock Night sang một shard riêng). Nhưng bảng tra là thêm một thành phần phải luôn sẵn sàng và nhanh, thường được cache trong app.

Mô phỏng `hash mod 4`, để dễ theo dõi coi `hash(id) = id`:

| event_id | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 42 |
|---|---|---|---|---|---|---|---|---|---|
| shard = id mod 4 | 1 | 2 | 3 | 0 | 1 | 2 | 3 | 0 | 2 |

Rock Night (`event_id = 42`) nằm ở shard 2. Mọi request giữ ghế, xác nhận, xem sơ đồ của Rock Night đều về shard 2.

### 8.4. Chọn shard key cho TicketHub

Câu hỏi đúng không phải "key nào chia đều nhất", mà là **"các thao tác quan trọng nhất có nằm gọn trong một shard không?"**. Thao tác quan trọng nhất của TicketHub là giữ và xác nhận nhiều ghế **của một sự kiện** theo kiểu tất cả hoặc không, trong một transaction.

| Shard key | Giữ/xác nhận ghế (nhiều ghế, một sự kiện) | "Vé của tôi" | Báo cáo một sự kiện | Phân tải | Kết luận |
|---|---|---|---|---|---|
| **`event_id`** | **Một shard**, transaction cục bộ | Phải hỏi mọi shard | Một shard | Đều, **trừ sự kiện hot** | **Chọn** |
| `customer_id` | Ghế A1 bị nhiều khách tranh → dữ liệu một ghế nằm rải nhiều shard → không còn một chỗ duy nhất kiểm tra "A1 còn trống" | Một shard | Mọi shard | Đều | Loại: phá đảm bảo không bán trùng |
| `booking_id` | Các booking của cùng một sự kiện rải rác → ràng buộc "mỗi ghế một booking" không kiểm tra được trong một shard | Mọi shard | Mọi shard | Rất đều | Loại |
| `created_at` (range) | Một shard | Mọi shard | Một shard | **Mọi ghi mới dồn vào shard mới nhất** | Loại |
| Thành phố của địa điểm | Một shard | Mọi shard | Một shard | Lệch nặng: Hà Nội và TP.HCM chiếm phần lớn | Loại |

Hệ quả của việc chọn `event_id`: mọi bảng của một sự kiện (`seats`, `holds`, `bookings`, `booking_seats`) phải **cùng shard key**, để một transaction xác nhận chỉ đụng một shard. Đây cũng chính là ranh giới aggregate trong [class diagram](../../architecture/class-diagram-m0.md): `Event` là aggregate root của ghế và lượt giữ. **Ranh giới aggregate tốt thường gợi ý shard key tốt.**

### 8.5. Truy vấn theo khóa khác: secondary index

"Vé của tôi" tìm theo `customer_id`, mà dữ liệu chia theo `event_id`. Hai cách:

- **Scatter-gather (rải rồi gom):** hỏi mọi shard rồi gộp kết quả. Đơn giản, nhưng mỗi lần xem "Vé của tôi" tốn N truy vấn, và shard chậm nhất quyết định độ trễ.
- **Bảng chỉ mục toàn cục:** thêm bảng `customer_bookings(customer_id, event_id, booking_id)` **chia theo `customer_id`**. Xác nhận booking ghi vào shard của sự kiện, rồi ghi thêm một dòng vào shard của khách. Hai shard khác nhau, nên thường cập nhật **bất đồng bộ** (qua outbox, [G9.05](05-pattern-phan-tan.md)), tức bảng chỉ mục có thể trễ một chút. Lại là bài toán read-your-writes ở mục 5, áp dụng đúng các cách sửa ở 5.2.

> ✅ **Tự kiểm tra 8:** (a) Vì sao chia theo `customer_id` phá đảm bảo "không bán trùng"? (b) Với key `event_id`, truy vấn "doanh thu toàn hệ thống tháng 3" chạy thế nào?
> <details><summary>Đáp án</summary>(a) Đảm bảo "không bán trùng" cần <b>một chỗ duy nhất</b> kiểm tra và ghi "A1 đã có chủ" một cách nguyên tử (ràng buộc duy nhất, khóa dòng). Chia theo khách thì booking của u1 cho A1 nằm ở shard của u1, booking của u2 cho A1 nằm ở shard của u2. Mỗi shard chỉ thấy một booking, ràng buộc duy nhất ở mỗi shard đều thỏa, và cả hai cùng thành công. (b) Phải hỏi mọi shard rồi cộng lại. Thực tế không chạy báo cáo kiểu này trên DB giao dịch, mà đẩy dữ liệu sang một kho riêng cho phân tích (data warehouse) và chạy ở đó.</details>

---

## 9. Hot partition: Rock Night nằm trọn trong một shard

### 9.1. Tình huống

Giả sử TicketHub đã shard 4 phần theo `event_id`. Tối 01/03/2027 có 4 sự kiện mở bán: Rock Night (id 42, shard 2), và ba sự kiện nhỏ ở shard 0, 1, 3. Phân bố request giữ ghế lúc 20:00:

| Shard | Sự kiện | Request giữ ghế/giây |
|---|---|---|
| 0 | Hội thảo AI (200 ghế) | 30 |
| 1 | Kịch nói (500 ghế) | 50 |
| **2** | **Rock Night (2.574 ghế, 200.000 người)** | **10.000** |
| 3 | Hòa nhạc thính phòng (300 ghế) | 20 |

Shard 2 nhận **99%** tải. Ba shard còn lại gần như rảnh. Có thêm 100 shard nữa cũng vậy: **một sự kiện luôn nằm trọn trong một shard**, vì đó chính là điều ta muốn ở mục 8.4 (transaction cục bộ). Đây gọi là **hot partition** (phân vùng nóng), hay **hot key** khi nói về một khóa cụ thể.

Sharding chia tải **giữa các sự kiện**. Nó không chia được tải **bên trong một sự kiện**.

### 9.2. Nó cũng xảy ra trong Redis

Thiết kế ở [G4.10](../gd4-backend/10-caching-redis.md) dùng key `hold:{evt42}:A1`. Phần trong ngoặc nhọn `{evt42}` là **hash tag** của Redis Cluster: Redis chỉ băm phần đó, nên mọi key của sự kiện 42 rơi vào **cùng một slot**, tức cùng một node. Điều này là **bắt buộc**: Redis Cluster chỉ cho một script Lua đụng nhiều key khi chúng cùng slot, và ta cần script Lua để giữ nhiều ghế theo kiểu tất cả hoặc không.

Hệ quả: dù Redis Cluster có 10 node, mọi lệnh giữ ghế Rock Night vẫn dồn vào **một** node. Vẫn là hot partition, chỉ chuyển từ PostgreSQL sang Redis.

### 9.3. Vậy làm gì?

| Cách | Ý tưởng | Cái giá |
|---|---|---|
| **Đặt việc nóng vào nơi chịu nóng tốt** | Giữ ghế ở Redis (thao tác trong RAM, rất nhẹ) thay vì transaction PostgreSQL có khóa dòng. Một node Redis xử lý được cỡ hàng chục nghìn tới khoảng trăm nghìn lệnh đơn giản mỗi giây, tùy phần cứng | Hai nơi lưu (đã phân tích ở G4.10) |
| **Giảm tải vào cửa** | Waiting room ([G9.01](01-scale.md)), rate limit ([G9.04](04-rate-limiting-resilience.md)) | Khách phải chờ |
| **Từ chối sớm, rẻ** | Cache "ghế này đã có chủ" 1 giây ở app; khách bấm ghế đã bán thì trả 409 ngay, không đụng Redis | Có thể từ chối nhầm một ghế vừa được trả lại trong giây đó |
| **Chia nhỏ key hơn** | Shard theo `(event_id, zone)`: khu VIP một shard, khu Standard một shard | Giữ ghế **khác khu** trong một lần không còn là một transaction. Phải đổi luật nghiệp vụ ("mỗi lần giữ chỉ trong một khu") hoặc chấp nhận transaction phân tán |
| **Shard riêng cho sự kiện hot** (directory) | Đưa Rock Night lên một node mạnh nhất, một mình | Vẫn là một node; chỉ bớt "hàng xóm ồn ào" |

Bài học then chốt: **2.574 ghế thì tối đa chỉ có 2.574 lượt giữ thành công**. Gần như toàn bộ 10.000 request/giây là request **sẽ thất bại**. Thiết kế tốt làm cho request thất bại **rẻ nhất có thể**, chứ không cố scale để xử lý chúng như request thành công.

---

## 10. Resharding và consistent hashing

### 10.1. Vấn đề của `hash mod N`

TicketHub tăng từ 4 lên 5 shard. Với `shard = hash mod N`, một key giữ nguyên chỗ chỉ khi `h mod 4 = h mod 5`. Thử với `hash(id) = id`:

| event_id | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 |
|---|---|---|---|---|---|---|---|---|---|---|
| mod 4 | 1 | 2 | 3 | 0 | 1 | 2 | 3 | 0 | 1 | 2 |
| mod 5 | 1 | 2 | 3 | 4 | 0 | 1 | 2 | 3 | 4 | 0 |
| Phải chuyển? | | | | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |

Trong mỗi chu kỳ 20 số (bội chung nhỏ nhất của 4 và 5), chỉ 4 số (0, 1, 2, 3) giữ nguyên chỗ, nên **khoảng 80% dữ liệu phải di chuyển**. Chạy thử với 100.000 key băm bằng MD5 (Bài 3, mục 12): **79,8%**. Di chuyển 80% dữ liệu giữa các máy, trong khi hệ thống vẫn đang bán vé, là một chiến dịch kéo dài và rủi ro.

Mà lý tưởng thì sao? Shard mới cần nhận 1/5 dữ liệu, tức **chỉ 20%** cần di chuyển. Có ba cách tiến gần tới con số đó.

### 10.2. Cách 1: nhiều partition cố định

Chia sẵn dữ liệu thành **nhiều partition hơn hẳn số node**, ví dụ 256 partition logic, và mỗi node giữ một nhóm partition:

```
partition = hash(event_id) mod 256         ← KHÔNG BAO GIỜ đổi
node      = bảng tra partition → node      ← đổi khi thêm node

4 node: mỗi node giữ 64 partition
Thêm node thứ 5: lấy khoảng 12–13 partition từ MỖI node cũ chuyển sang node mới
                 → node mới giữ khoảng 51 partition, mỗi node cũ còn khoảng 51
```

Chỉ những partition được chuyển mới di chuyển, khoảng 20% dữ liệu. Elasticsearch (số primary shard cố định khi tạo index) và **Redis Cluster** (16.384 hash slot cố định, `slot = CRC16(key) mod 16384`) dùng cách này. Nhược điểm: phải chọn số partition từ đầu; quá ít thì sau này không chia được, quá nhiều thì tốn chi phí quản lý.

### 10.3. Cách 2: consistent hashing, từng bước

**Ý tưởng:** đặt **cả node lẫn key** lên cùng một vòng tròn số. Mỗi key thuộc về **node đầu tiên gặp được khi đi theo chiều kim đồng hồ** từ vị trí của key.

Để dễ theo dõi, giả sử hàm băm cho ra số từ 0 đến 99, và cho ra các vị trí sau:

| Node | Vị trí | | Key | Vị trí |
|---|---|---|---|---|
| db-0 | 10 | | evt-7 | 5 |
| db-1 | 40 | | evt-12 | 23 |
| db-2 | 75 | | evt-42 | 38 |
| | | | evt-50 | 52 |
| | | | evt-61 | 70 |
| | | | evt-88 | 90 |

**Bước 1: vẽ vòng.**

```
                         0
                  evt-88(90)   db-0(10)
                 ·                    ·  evt-7(5) nằm giữa 0 và 10
           db-2(75)                      ·
                                          evt-12(23)
          evt-61(70)                     ·
                 ·               evt-42(38)
                  evt-50(52)   db-1(40)
                         50
     (chiều kim đồng hồ: 0 → 10 → 23 → 38 → 40 → 52 → 70 → 75 → 90 → về 0)
```

**Bước 2: gán key.** Từ mỗi key, đi theo chiều tăng dần, gặp node nào trước thì thuộc node đó. Quá 99 thì vòng về 0.

| Key | Vị trí | Đi tới | Thuộc |
|---|---|---|---|
| evt-7 | 5 | 10 | db-0 |
| evt-12 | 23 | 40 | db-1 |
| evt-42 | 38 | 40 | db-1 |
| evt-50 | 52 | 75 | db-2 |
| evt-61 | 70 | 75 | db-2 |
| evt-88 | 90 | quá 99, vòng về, gặp 10 | db-0 |

Mỗi node phụ trách **đoạn cung** từ node đứng trước nó (không tính) tới chính nó: db-0 giữ (75, 99] ∪ [0, 10], db-1 giữ (10, 40], db-2 giữ (40, 75].

**Bước 3: thêm node db-3 ở vị trí 60.** db-3 chen vào giữa db-1 (40) và db-2 (75). Nó lấy đoạn (40, 60] **từ db-2**, và chỉ từ db-2.

| Key | Trước | Sau | Chuyển? |
|---|---|---|---|
| evt-7 | db-0 | db-0 | |
| evt-12 | db-1 | db-1 | |
| evt-42 | db-1 | db-1 | |
| evt-50 (52) | db-2 | **db-3** | ✓ |
| evt-61 (70) | db-2 | db-2 | |
| evt-88 | db-0 | db-0 | |

Chỉ **1 trong 6** key di chuyển, và nó chỉ đi từ **một** node cũ sang node mới. Không có key nào chuyển giữa hai node cũ.

**Bước 4: bỏ node db-1 (40).** Đoạn (10, 40] của db-1 được giao cho node kế tiếp theo chiều kim đồng hồ, giờ là db-3 (60). evt-12 và evt-42 chuyển sang db-3. Mọi key khác đứng yên.

### 10.4. Vấn đề: chia không đều, và node ảo

Nhìn lại độ dài các đoạn sau bước 3: db-0 giữ 35 vị trí (76–99 và 0–10), db-1 giữ 30, db-3 giữ 20, db-2 chỉ còn 15. Với vài node đặt ngẫu nhiên, các đoạn **dài ngắn rất khác nhau**. Và khi thêm một node, nó chỉ lấy tải từ **đúng một** hàng xóm, chứ không san đều từ mọi node.

Cách sửa: mỗi node thật được đặt lên vòng ở **nhiều vị trí**, gọi là **node ảo** (virtual node, vnode): `hash("db-0#0")`, `hash("db-0#1")`, ..., `hash("db-0#99")`. Mỗi node thật giờ giữ hàng trăm đoạn nhỏ rải khắp vòng. Theo luật số lớn, tổng độ dài các đoạn của mỗi node gần bằng nhau. Thêm node mới thì nó lấy một ít từ **mọi** node cũ.

Kết quả chạy thật (Bài 3) với 100.000 key, 4 node rồi thêm db-4:

| Số node ảo mỗi node | Tải node nặng nhất / trung bình (4 node) | Phần trăm key chuyển khi thêm db-4 (lý tưởng 20%) | Key chuyển giữa hai node cũ |
|---|---|---|---|
| 1 | 1,45 | 6,6% | 0 |
| 10 | 1,21 | 5,7% | 0 |
| 100 | 1,21 | 20,5% | 0 |
| 1.000 | 1,04 | 21,1% | 0 |
| (so sánh) `hash mod N` | đều | **79,8%** | rất nhiều |

Đọc bảng:

- Cột cuối luôn là 0: đó là tính chất cốt lõi của consistent hashing. Thêm node chỉ chuyển key **sang node mới**, không xáo trộn giữa các node cũ.
- Với ít node ảo, node mới nhận phần **ngẫu nhiên**, có khi chỉ 6,6% thay vì 20%: nó "chen" vào một đoạn ngắn. Tức là thêm máy mà gần như không giảm tải được.
- Càng nhiều node ảo, tải càng đều và phần chuyển càng gần 20%. Đổi lại, bảng vị trí trên vòng lớn hơn (4 node × 1.000 vnode = 4.000 mục), vẫn rất nhỏ.

### 10.5. Cài đặt: chỉ cần một `TreeMap`

Vòng băm chính là một **bảng có thứ tự** từ vị trí sang node. "Đi theo chiều kim đồng hồ tới node đầu tiên" là "tìm khóa nhỏ nhất ≥ vị trí của key", tức `TreeMap.ceilingEntry` (cây đỏ–đen, O(log n), xem [G0.08](../gd0-nen-tang/08-cay-bst.md)). Không có thì vòng về `firstEntry()`. Code đầy đủ ở lời giải Bài 3.

Consistent hashing được giới thiệu trong bài báo của Karger và cộng sự (1997), và được dùng trong Amazon Dynamo, Apache Cassandra, và chế độ `hash ... consistent` của Nginx khi chia tải theo khóa ([G9.01](01-scale.md)). Lưu ý: Redis Cluster **không** dùng consistent hashing mà dùng 16.384 slot cố định (cách 1).

### 10.6. Cách 3: chia động theo khoảng

Một số hệ thống chia theo khoảng và **tự tách** một partition thành hai khi nó quá lớn (HBase, MongoDB khi dùng shard key theo khoảng). Số partition tăng theo dữ liệu. Không cần chọn trước số partition, nhưng vẫn có thể có hot partition nếu khóa tăng dần.

> ✅ **Tự kiểm tra 10:** Trên vòng ở mục 10.3 (trước bước 3), thêm db-5 ở vị trí 95. Key nào chuyển, từ node nào sang node nào?
> <details><summary>Đáp án</summary>db-5 (95) chen vào giữa db-2 (75) và db-0 (10, vòng qua 0). Nó lấy đoạn (75, 95] từ <b>db-0</b>. Chỉ evt-88 (90) chuyển từ db-0 sang db-5. evt-7 (5) vẫn thuộc db-0 vì từ 5 đi tới gặp 10 trước.</details>

---

## 11. Cái giá của sharding

| Cái giá | Cụ thể ở TicketHub |
|---|---|
| **Truy vấn xuyên shard** | "Vé của tôi", báo cáo toàn hệ thống: scatter-gather, hoặc thêm bảng chỉ mục cập nhật trễ |
| **Transaction xuyên shard** | Thao tác đụng hai sự kiện (đổi vé từ sự kiện này sang sự kiện khác) không còn là một transaction: cần saga ([G9.05](05-pattern-phan-tan.md)) |
| **Ràng buộc duy nhất toàn cục** | Ví dụ "email khách là duy nhất": PostgreSQL chỉ kiểm tra được trong một shard |
| **Join** | Join giữa dữ liệu ở hai shard phải làm trong app |
| **Resharding** | Di chuyển dữ liệu khi đang chạy (mục 10) |
| **Vận hành** | N cụm leader–follower thay vì một: N lần backup, N lần nâng cấp, N lần failover |
| **Không chữa hot partition** | Mục 9 |

Vì vậy **sharding là biện pháp cuối cùng**. Thứ tự nên thử trước:

1. Tối ưu truy vấn và index ([G4.05](../gd4-backend/05-index.md)).
2. Cache ([G4.10](../gd4-backend/10-caching-redis.md)).
3. Read replica (bài này, mục 3).
4. Scale dọc leader.
5. **Partitioning trong một PostgreSQL** (declarative partitioning, có từ PostgreSQL 10): chia bảng `bookings` thành bảng con theo tháng. Vẫn một máy, vẫn transaction và ràng buộc như thường, nhưng bảng nhỏ hơn, xóa dữ liệu cũ nhanh hơn (bỏ cả một bảng con). Đây **không** phải sharding: nó không tăng sức ghi của máy.
6. Tách DB theo chức năng: Payment service ở M8 có DB riêng.
7. Lúc đó mới shard, hoặc dùng hệ thống làm sẵn việc này (Citus cho PostgreSQL, Vitess cho MySQL, CockroachDB, Google Spanner). Kể cả khi dùng chúng, bạn vẫn phải tự chọn shard key.

---

## 12. Luyện tập

Code viết vào file nháp **ngoài repo**, chạy bằng `java TenFile.java` (nếu terminal hiện sai dấu: `java -Dstdout.encoding=UTF-8 TenFile.java`).

### Bài 1: timeline trên giấy

Replica chậm 300 ms. Vẽ timeline (bảng như mục 5.1) cho tình huống: u3 **hủy** booking b-17 (ghế C5), trang chuyển về "Vé của tôi" sau 50 ms. Khách thấy gì? Sau đó u4, đang xem sơ đồ đọc từ replica, thấy C5 thế nào trong 300 ms đó? Cái nào là bug, cái nào chấp nhận được?

<details>
<summary>🔑 Đáp án</summary>

| Thời điểm | Sự việc | Leader | Replica |
|---|---|---|---|
| t | u3 hủy b-17 | b-17 = CANCELLED, C5 trống | b-17 = CONFIRMED, C5 đã bán |
| t + 50 ms | u3 xem "Vé của tôi" (replica) | | Vẫn thấy b-17 còn hiệu lực |
| t + 0..300 ms | u4 xem sơ đồ (replica) | | C5 vẫn `BOOKED` |
| t + 300 ms | Replica bắt kịp | | C5 trống |

- u3 thấy vé **vẫn còn** sau khi đã hủy: vi phạm read-your-writes. **Là bug**, khách có thể bấm hủy lần nữa (cần idempotency) hoặc khiếu nại. Sửa bằng các cách ở 5.2.
- u4 thấy C5 đã bán thêm 300 ms: dữ liệu cũ nhưng **chấp nhận được**, vì đây là dữ liệu của người khác và chỉ để xem; vài trăm mili-giây sau sơ đồ sẽ đúng.

</details>

### Bài 2: định tuyến theo LSN

Viết `ReplicaLab.java` mô phỏng cách sửa thứ 2 ở mục 5.2:

- `record WalRecord(long lsn, String customer, String bookingId)`.
- `Leader`: `confirm(customer, bookingId)` nối một bản ghi vào WAL (LSN tăng từ 1), cập nhật `Map<String, List<String>> bookings`, trả về LSN.
- `Follower`: `appliedLsn`, `catchUpTo(leader, lsn)` áp dụng lần lượt các bản ghi WAL tới `lsn`.
- `myBookings(customer, minLsn, leader, replica)`: nếu `replica.appliedLsn >= minLsn` thì đọc replica, ngược lại đọc leader. In ra đã đọc ở đâu.

Kịch bản: u9 đặt b-1, u5 đặt b-2, replica bắt kịp tới LSN 2. Rồi u1 đặt b-3. Đọc "Vé của tôi" của u1 theo ba cách: đọc thẳng replica, đọc có kiểm tra LSN, rồi đọc có kiểm tra LSN sau khi replica bắt kịp.

**Kết quả mong đợi:**

```
u1 confirm → LSN 3
Cách ngây thơ, đọc replica: []
Có kiểm tra LSN:
  replica mới ở LSN 2 < 3 → đọc leader
  kết quả: [b-3]
Sau khi replica bắt kịp:
  đọc từ replica (appliedLsn=3 >= 3)
  kết quả: [b-3]
```

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
import java.util.*;

public class ReplicaLab {

  /** Một bản ghi trong WAL: số thứ tự (LSN) và nội dung thay đổi. */
  record WalRecord(long lsn, String customer, String bookingId) {}

  /** Leader: ghi xong là có ngay, đánh số LSN tăng dần. */
  static final class Leader {
    final List<WalRecord> wal = new ArrayList<>();
    final Map<String, List<String>> bookings = new HashMap<>();

    long confirm(String customer, String bookingId) {
      long lsn = wal.size() + 1;
      wal.add(new WalRecord(lsn, customer, bookingId));
      bookings.computeIfAbsent(customer, k -> new ArrayList<>()).add(bookingId);
      return lsn;
    }
  }

  /** Follower: áp dụng WAL chậm hơn leader, tới đâu biết tới đó. */
  static final class Follower {
    long appliedLsn = 0;
    final Map<String, List<String>> bookings = new HashMap<>();

    void catchUpTo(Leader leader, long lsn) {
      while (appliedLsn < lsn && appliedLsn < leader.wal.size()) {
        WalRecord r = leader.wal.get((int) appliedLsn);   // bản ghi kế tiếp
        bookings.computeIfAbsent(r.customer(), k -> new ArrayList<>()).add(r.bookingId());
        appliedLsn = r.lsn();
      }
    }
  }

  /** Router: nếu replica chưa áp dụng tới LSN khách đã ghi thì đọc leader. */
  static List<String> myBookings(String customer, long minLsn, Leader leader, Follower replica) {
    if (replica.appliedLsn >= minLsn) {
      System.out.println("  đọc từ replica (appliedLsn=" + replica.appliedLsn + " >= " + minLsn + ")");
      return replica.bookings.getOrDefault(customer, List.of());
    }
    System.out.println("  replica mới ở LSN " + replica.appliedLsn + " < " + minLsn + " → đọc leader");
    return leader.bookings.getOrDefault(customer, List.of());
  }

  public static void main(String[] args) {
    Leader leader = new Leader();
    Follower replica = new Follower();

    leader.confirm("u9", "b-1");
    leader.confirm("u5", "b-2");
    replica.catchUpTo(leader, 2);

    long myLsn = leader.confirm("u1", "b-3");      // u1 vừa xác nhận Rock Night
    System.out.println("u1 confirm → LSN " + myLsn);

    System.out.println("Cách ngây thơ, đọc replica: " + replica.bookings.getOrDefault("u1", List.of()));
    System.out.println("Có kiểm tra LSN:");
    System.out.println("  kết quả: " + myBookings("u1", myLsn, leader, replica));

    replica.catchUpTo(leader, 3);
    System.out.println("Sau khi replica bắt kịp:");
    System.out.println("  kết quả: " + myBookings("u1", myLsn, leader, replica));
  }
}
```

**Đối chiếu với PostgreSQL thật:** `confirm` trả LSN tương ứng `SELECT pg_current_wal_lsn()` sau commit; `replica.appliedLsn` tương ứng `SELECT pg_last_wal_replay_lsn()` trên follower. LSN thật có dạng `0/3000060` và so sánh được bằng toán tử `>=` trên kiểu `pg_lsn`.

</details>

### Bài 3: tự cài consistent hashing và đo

Viết `HashRingLab.java`:

1. `static long hash(String s)`: 8 byte đầu của MD5 (`MessageDigest.getInstance("MD5")`), bỏ bit dấu. (Không dùng `String.hashCode()`: các chuỗi giống nhau như `evt-1`, `evt-2` cho mã băm sát nhau, phân bố kém.)
2. Lớp `Ring(int vnodes)` dùng `TreeMap<Long, String>`, có `addNode`, `removeNode`, `nodeFor(key)`.
3. Với 100.000 key `evt-1` … `evt-100000`: đo phần trăm key phải chuyển khi `hash mod 4` thành `hash mod 5`; rồi với vòng băm 1, 10, 100, 1.000 node ảo: tải nặng nhất/trung bình với 4 node, phần trăm key chuyển khi thêm `db-4`, và số key chuyển giữa hai node cũ.

**Kết quả mong đợi** (MD5 cho kết quả giống nhau trên mọi máy):

```
hash % N, 4 -> 5 shard: 79.8% key phải chuyển
vòng băm,    1 node ảo: 4 node tải min=13667 max=36325 (max/trung bình=1.45); thêm db-4: 6.6% key chuyển, 0 key chuyển giữa node cũ
vòng băm,   10 node ảo: 4 node tải min=19546 max=30205 (max/trung bình=1.21); thêm db-4: 5.7% key chuyển, 0 key chuyển giữa node cũ
vòng băm,  100 node ảo: 4 node tải min=22866 max=30279 (max/trung bình=1.21); thêm db-4: 20.5% key chuyển, 0 key chuyển giữa node cũ
vòng băm, 1000 node ảo: 4 node tải min=24166 max=26031 (max/trung bình=1.04); thêm db-4: 21.1% key chuyển, 0 key chuyển giữa node cũ
```

Nếu số của bạn khác, kiểm tra: tên node ảo có đúng dạng `db-0#0` không, có bỏ bit dấu không, và `nodeFor` có vòng về `firstEntry()` khi `ceilingEntry` trả `null` không.

<details>
<summary>💡 Gợi ý</summary>

- `ceilingEntry(h)` trả mục có khóa nhỏ nhất ≥ h, hoặc `null` nếu h lớn hơn mọi khóa. `null` nghĩa là "đi quá 12 giờ", vòng về mục đầu tiên.
- Để đếm "key chuyển giữa node cũ": key nào có node trước khác node sau, mà node sau **không phải** `db-4`.

</details>

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

public class HashRingLab {

  /** Băm ổn định (giống nhau ở mọi lần chạy, mọi máy): 8 byte đầu của MD5, bỏ bit dấu. */
  static long hash(String s) {
    try {
      byte[] d = MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8));
      long h = 0;
      for (int i = 0; i < 8; i++) h = (h << 8) | (d[i] & 0xFF);
      return h & Long.MAX_VALUE;
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** Vòng băm: vị trí trên vòng → tên node. */
  static final class Ring {
    private final TreeMap<Long, String> ring = new TreeMap<>();
    private final int vnodes;

    Ring(int vnodes) { this.vnodes = vnodes; }

    void addNode(String node) {
      for (int v = 0; v < vnodes; v++) ring.put(hash(node + "#" + v), node);
    }

    void removeNode(String node) {
      for (int v = 0; v < vnodes; v++) ring.remove(hash(node + "#" + v));
    }

    /** Đi theo chiều kim đồng hồ từ vị trí của key, gặp node nào trước thì key thuộc node đó. */
    String nodeFor(String key) {
      Map.Entry<Long, String> e = ring.ceilingEntry(hash(key));
      return (e != null ? e : ring.firstEntry()).getValue();
    }
  }

  static String modN(String key, int n) { return "db-" + (hash(key) % n); }

  public static void main(String[] args) {
    int keys = 100_000;
    List<String> ids = new ArrayList<>();
    for (int i = 1; i <= keys; i++) ids.add("evt-" + i);

    // 1. hash % N: 4 → 5 shard
    int moved = 0;
    for (String k : ids) if (!modN(k, 4).equals(modN(k, 5))) moved++;
    System.out.printf("hash %% N, 4 -> 5 shard: %.1f%% key phải chuyển%n", 100.0 * moved / keys);

    // 2. Vòng băm với số node ảo khác nhau
    for (int v : new int[] {1, 10, 100, 1000}) {
      Ring before = new Ring(v);
      for (int i = 0; i < 4; i++) before.addNode("db-" + i);
      Map<String, Integer> load = new TreeMap<>();
      for (String k : ids) load.merge(before.nodeFor(k), 1, Integer::sum);

      Ring after = new Ring(v);
      for (int i = 0; i < 5; i++) after.addNode("db-" + i);
      int m = 0, wrong = 0;
      for (String k : ids) {
        String a = before.nodeFor(k), b = after.nodeFor(k);
        if (!a.equals(b)) {
          m++;
          if (!b.equals("db-4")) wrong++;   // chuyển giữa hai node CŨ: không được xảy ra
        }
      }
      int min = Collections.min(load.values()), max = Collections.max(load.values());
      System.out.printf(
          "vòng băm, %4d node ảo: 4 node tải min=%d max=%d (max/trung bình=%.2f); thêm db-4: %.1f%% key chuyển, %d key chuyển giữa node cũ%n",
          v, min, max, max / (keys / 4.0), 100.0 * m / keys, wrong);
    }
  }
}
```

**Tự hỏi lại:** vì sao cột "key chuyển giữa node cũ" **luôn** bằng 0, bất kể số node ảo? (Vì thêm điểm mới lên vòng chỉ làm thay đổi "node gặp đầu tiên" của những key nằm ngay trước các điểm mới; với những key đó, node gặp đầu tiên **chính là** node mới. Mọi key khác vẫn gặp đúng điểm cũ.)

</details>

### Bài 4: chọn shard key cho một hệ thống khác

Một ứng dụng đặt bàn nhà hàng: bảng `restaurants`, `tables`, `reservations(restaurant_id, table_id, time_slot, customer_id)`. Luật: một bàn trong một khung giờ chỉ có một đặt chỗ. Truy vấn chính: (1) đặt bàn, (2) xem bàn trống của một nhà hàng tối nay, (3) "đặt chỗ của tôi". Chọn shard key, giải thích, và chỉ ra truy vấn nào phải xuyên shard.

<details>
<summary>🔑 Đáp án</summary>

Chọn **`restaurant_id`**. Luật "một bàn một khung giờ một đặt chỗ" kiểm tra được bằng ràng buộc duy nhất `(restaurant_id, table_id, time_slot)` trong **một** shard; (1) và (2) đều là truy vấn một shard. (3) phải xuyên shard: scatter-gather, hoặc bảng chỉ mục theo `customer_id` cập nhật bất đồng bộ (mục 8.5), chấp nhận trễ và xử lý read-your-writes. Rủi ro: nhà hàng cực đông khách đêm giao thừa là hot partition, giống Rock Night. Chọn `customer_id` là sai vì luật duy nhất không còn kiểm tra được ở một chỗ.

</details>

### Bài 5: failover mất dữ liệu (trên giấy)

Cụm có leader L, follower đồng bộ S (`synchronous_commit = on`), follower bất đồng bộ A. Lúc L chết, S đã nhận tới LSN 500, A mới tới LSN 470. (a) Nên nâng ai? (b) Nếu S cũng chết cùng lúc với L và bắt buộc phải nâng A, những gì có thể mất? (c) Khách nào bị ảnh hưởng và hệ thống nên làm gì?

<details>
<summary>🔑 Đáp án</summary>

(a) Nâng **S**: nó có mọi giao dịch đã được trả "OK" (vì `on` chờ S flush trước khi trả "OK"). (b) Mọi giao dịch có LSN trong khoảng 471–500 (và những gì sau 500 mà L đã ghi nhưng chưa ai nhận) bị mất, kể cả các booking **đã báo thành công** cho khách. (c) Khách đã nhận "201" và có thể đã nhận email. Phải có quy trình đối soát: so outbox/email đã gửi, log thanh toán của cổng thanh toán, với dữ liệu trên leader mới, rồi liên hệ khách. Đây là lý do cần **runbook** ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)) và vì sao không nên để chỉ một follower giữ "dữ liệu không được mất".

</details>

---

## 13. Áp dụng vào TicketHub: phần database của design doc M8

Phần này đi qua **các quyết định**. Bạn viết design doc và ADR của mình bằng số liệu đo được.

### 13.1. Quyết định 1: cấu trúc cụm PostgreSQL

```
                 ┌──────────────── ghi, đọc cần mới nhất
app ─────────────┤
                 │          đồng bộ (synchronous_commit = on, FIRST 1 (s1))
                 ▼        ┌──────────► [s1]  ứng viên failover, không phục vụ đọc
             [leader] ────┤
                          ├──────────► [r1]  bất đồng bộ: đọc của app (sự kiện, sơ đồ khi cache miss)
                          └──────────► [r2]  bất đồng bộ: báo cáo, dashboard ban tổ chức
```

| Phương án | Ưu | Nhược | Kết luận |
|---|---|---|---|
| Một PostgreSQL, không replica | Đơn giản | SPOF, đọc dồn hết vào một máy | Loại cho M8 |
| Leader + replica bất đồng bộ | Nhân đọc, failover được | Failover có thể **mất booking đã xác nhận** (mục 6.2) | Thiếu |
| **Leader + 1 đồng bộ + replica bất đồng bộ** | Không mất dữ liệu khi failover, đọc nhân lên | Commit chậm thêm một vòng mạng | **Chọn** |
| `remote_apply` cho mọi giao dịch | Đọc s1 luôn thấy mới nhất | Commit chậm hơn nữa | Không cần: ta không đọc từ s1 |
| Shard | Nhân ghi | Mục 11 | **Không** ở M8 |

### 13.2. Quyết định 2: bảng định tuyến truy vấn

| Truy vấn | Đi đâu | Đảm bảo cần |
|---|---|---|
| Tạo booking, hủy booking | Leader | Ghi |
| Kiểm tra trước khi xác nhận | Leader (và Redis) | Quyết định: không bao giờ replica |
| "Vé của tôi" | r1 nếu `replay_lsn ≥ LSN của khách`, ngược lại leader | Read-your-writes |
| Sơ đồ ghế khi cache miss | r1, mỗi khách cố định một replica nếu có nhiều | Monotonic reads (nên có), cũ vài trăm ms chấp nhận được |
| Danh sách sự kiện, tìm kiếm | r1 | Eventual |
| Báo cáo, dashboard | r2 | Eventual, cách ly tải nặng |

Trong Spring ở M3+, việc định tuyến này thường làm bằng hai `DataSource` (leader và replica) và `AbstractRoutingDataSource`, chọn theo `@Transactional(readOnly = true)` hoặc theo một annotation tự định nghĩa. Đây là gợi ý hướng làm; bạn tự thiết kế khi tới M8.

### 13.3. Quyết định 3: read-your-writes cho "Vé của tôi"

Chọn kết hợp: response của `POST /bookings` trả đủ booking (cách 3), cộng định tuyến theo LSN (cách 2) cho các lần tải lại. Ghi lại phương án đã cân nhắc: "đọc leader 5 giây sau khi ghi" (cách 1) đơn giản hơn nhưng hỏng đúng lúc lag cao, tức đúng lúc mở bán.

### 13.4. Quyết định 4: ADR "chưa shard"

Viết một ADR ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)) ghi lại:

- **Quyết định:** chưa shard ở M8.
- **Bối cảnh:** số liệu ghi đo được lúc load test so với sức leader.
- **Điều kiện kích hoạt xem lại** (đo được, cụ thể): ví dụ "lượng ghi lúc cao điểm vượt 50% sức leader đã đo", "dung lượng dữ liệu nóng vượt RAM của máy lớn nhất hợp lý".
- **Nếu shard thì:** key `event_id`, mọi bảng của sự kiện cùng key, 256 partition cố định hoặc consistent hashing có node ảo, "Vé của tôi" qua bảng chỉ mục theo `customer_id`.
- **Rủi ro đã biết:** sự kiện hot vẫn nằm trọn một shard; giải pháp nằm ở Redis, waiting room, từ chối sớm (mục 9.3), không ở sharding.

### 13.5. Test cần có

| # | Kịch bản | Cách tạo | Đạt khi |
|---|---|---|---|
| 1 | Replica chậm | Trên replica: `SELECT pg_wal_replay_pause();`, xác nhận booking, gọi "Vé của tôi", rồi `SELECT pg_wal_replay_resume();` | Khách **vẫn thấy** booking vừa tạo (router chuyển về leader) |
| 2 | Lag đo được | Chạy báo cáo nặng trên r1 trong lúc load test | Dashboard hiển thị `replay_lag`; alert bắn khi vượt ngưỡng |
| 3 | Failover giữa load test | Tắt leader lúc 30 giây | Không mất booking nào đã trả `201` (đối chiếu log của client k6 với DB); thời gian không ghi được nằm trong mục tiêu |
| 4 | Follower đồng bộ chết | Tắt s1 | Commit treo hoặc chuyển sang follower đồng bộ dự phòng, đúng như cấu hình đã ghi trong design doc |
| 5 | Không bán trùng | Truy vấn ở [G9.01](01-scale.md) mục 10.6 sau mọi kịch bản | 0 dòng |

---

## 14. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Kiểm tra ghế trống trên replica rồi ghi | Replica có thể cũ (mục 5.4) | Quyết định bằng thao tác nguyên tử ở nguồn sự thật |
| Mọi `GET` đều đi replica | Read-your-writes vỡ ở "Vé của tôi" (mục 5.1) | Định tuyến theo loại dữ liệu, theo LSN |
| Nghĩ `synchronous_commit = on` nghĩa là follower đã thấy dữ liệu | `on` là đã flush WAL, chưa chắc đã replay | `remote_apply` nếu cần đọc follower thấy ngay |
| Replication hoàn toàn bất đồng bộ cho dữ liệu tiền và vé | Failover mất booking đã xác nhận (mục 6.2) | Ít nhất một follower đồng bộ làm ứng viên failover |
| Không có fencing khi failover | Split brain, hai leader cùng ghi (mục 6.3) | Khóa leader có thời hạn, tự hạ cấp, STONITH |
| Đặt thời gian phát hiện failover quá ngắn | Failover nhầm đúng lúc tải cao nhất | Cân nhắc, thử failover trong load test |
| Shard quá sớm | Trả mọi cái giá ở mục 11 mà không cần | Index, cache, replica, scale dọc, partition trong một DB trước |
| Chọn shard key chỉ vì "chia đều" | Transaction quan trọng bị rải ra nhiều shard | Chọn key giữ thao tác quan trọng nhất trong một shard |
| Tin rằng shard thêm sẽ giải được sự kiện hot | Một sự kiện luôn nằm trọn một shard (mục 9) | Làm request thất bại rẻ đi; giảm tải vào cửa |
| `hash mod N` cho dữ liệu sẽ thêm node | ~80% dữ liệu di chuyển khi N đổi | Partition cố định, consistent hashing có node ảo |
| Consistent hashing không có node ảo | Tải lệch, node mới nhận phần ngẫu nhiên | Hàng trăm node ảo mỗi node |
| Nhầm partitioning trong một PostgreSQL với sharding | Partition trong một máy không tăng sức ghi | Dùng nó để quản lý bảng lớn, không để scale ghi |

---

## 15. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Replication đồng bộ và bất đồng bộ khác nhau thế nào? Bạn chọn gì cho hệ thống bán vé?</summary>

Bất đồng bộ: leader trả "OK" ngay sau khi tự ghi, follower nhận sau; nhanh, nhưng failover có thể mất các lần ghi đã báo thành công, và follower có lag. Đồng bộ: leader chờ follower xác nhận đã nhận; không mất dữ liệu khi failover, nhưng commit chậm thêm một vòng mạng và follower đồng bộ chết có thể làm treo commit. Cho bán vé: **bán đồng bộ**, một follower đồng bộ làm ứng viên failover (booking đã báo thành công không bao giờ mất), các replica khác bất đồng bộ để phục vụ đọc. Trong PostgreSQL: `synchronous_standby_names = 'FIRST 1 (s1, s2)'`, `synchronous_commit = on`.

</details>

<details>
<summary><b>Q2.</b> Khách vừa đặt vé xong, sang trang "Vé của tôi" thì không thấy. Vì sao và sửa thế nào?</summary>

Ghi vào leader, đọc từ replica bất đồng bộ chưa kịp replay: vi phạm read-your-writes. Sửa: (1) trả đủ dữ liệu trong response của lệnh ghi để hiển thị ngay; (2) đọc leader cho dữ liệu của chính người dùng trong một khoảng sau khi ghi; (3) chính xác hơn: lưu LSN sau commit (`pg_current_wal_lsn()`), chỉ đọc replica khi `pg_last_wal_replay_lsn()` của nó ≥ LSN đó, ngược lại đọc leader. Nêu thêm monotonic reads: gắn mỗi người dùng với một replica.

</details>

<details>
<summary><b>Q3.</b> Failover có thể gây ra những vấn đề gì?</summary>

(1) Mất lần ghi đã xác nhận nếu ứng viên được nâng là follower bất đồng bộ chưa nhận hết WAL. (2) Split brain: leader cũ chỉ bị cô lập, quay lại và vẫn nhận ghi; cần fencing (khóa leader có thời hạn, tự hạ cấp, STONITH). (3) Chọn timeout: ngắn thì failover nhầm lúc tải cao, dài thì mất khả dụng lâu. (4) Client phải tìm được leader mới (IP ảo, DNS có TTL, proxy). Luôn thử failover trước, trong load test, không phải lần đầu tiên lúc sự cố thật.

</details>

<details>
<summary><b>Q4.</b> Bạn chọn shard key nào cho hệ thống bán vé? Nhược điểm của nó?</summary>

`event_id`: mọi ghế, lượt giữ, booking của một sự kiện nằm cùng shard, nên giữ nhiều ghế tất cả hoặc không và ràng buộc "một ghế một booking" vẫn là transaction cục bộ. Nhược điểm: (1) "Vé của tôi" theo `customer_id` phải scatter-gather hoặc dùng chỉ mục toàn cục cập nhật trễ; (2) **sự kiện hot nằm trọn một shard**, sharding không chia được tải bên trong một sự kiện. Giải hot partition bằng cách khác: giữ ghế ở Redis, waiting room, từ chối sớm request chắc chắn thất bại, hoặc tách theo `(event_id, zone)` nếu nghiệp vụ cho phép.

</details>

<details>
<summary><b>Q5.</b> Giải thích consistent hashing. Vì sao cần node ảo?</summary>

Đặt cả node và key lên một vòng băm; key thuộc node đầu tiên gặp theo chiều kim đồng hồ. Thêm node chỉ lấy key của đoạn cung ngay trước nó, từ một node hàng xóm, nên chỉ khoảng 1/N dữ liệu di chuyển (N là số node sau khi thêm), so với ~80% khi đi từ 4 lên 5 node với `hash mod N`. Không có node ảo thì độ dài các đoạn ngẫu nhiên, tải lệch (đo được: node nặng nhất gấp 1,45 lần trung bình), và node mới chỉ lấy tải từ một hàng xóm. Mỗi node đặt hàng trăm điểm ảo trên vòng làm tải đều (1,04 lần với 1.000 node ảo) và node mới lấy một ít từ mọi node. Cài bằng `TreeMap.ceilingEntry`.

</details>

<details>
<summary><b>Q6.</b> Khi nào bạn shard database?</summary>

Khi đã làm hết các bước rẻ hơn mà sức **ghi** hoặc **dung lượng** vẫn vượt một máy: tối ưu truy vấn và index, cache, read replica, scale dọc, partition bảng lớn trong một DB, tách DB theo service. Sharding đánh mất transaction và join xuyên shard, ràng buộc duy nhất toàn cục, và làm vận hành nặng gấp N lần. Nếu shard, chọn key theo thao tác quan trọng nhất (thường trùng ranh giới aggregate), và chuẩn bị cách resharding (partition cố định hoặc consistent hashing) ngay từ đầu.

</details>

---

## 16. Ôn tập

### 16.1. Tóm tắt (đọc lại sau 1 ngày)

- Replication chép **cùng dữ liệu**: nhân đọc, chịu lỗi. Sharding chia **dữ liệu khác nhau**: nhân ghi và dung lượng.
- PostgreSQL replication = gửi WAL cho follower replay. "OK" ở leader xảy ra **trước** khi follower thấy dữ liệu: đó là replication lag.
- Đồng bộ: không mất khi failover, chậm hơn. Bất đồng bộ: nhanh, có lag, có thể mất. Thực tế: một follower đồng bộ + các replica bất đồng bộ.
- Lag gây bug read-your-writes ("đặt xong không thấy vé") và monotonic reads ("ghế đã bán lại hiện trống"). Sửa: trả dữ liệu trong response, đọc leader sau khi ghi, định tuyến theo LSN, gắn khách với một replica. **Quyết định không đọc từ replica.**
- Failover: phát hiện, chọn, nâng, đổi hướng, fencing. Rủi ro: mất ghi, split brain, failover nhầm lúc tải cao.
- Shard key tốt giữ thao tác quan trọng nhất trong một shard: `event_id` cho TicketHub. Sự kiện hot vẫn nằm trọn một shard.
- `hash mod N` làm ~80% dữ liệu di chuyển khi 4 → 5 node. Partition cố định hoặc consistent hashing có node ảo chỉ di chuyển ~1/N.

### 16.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Replication nhân được ghi không? | Không, mọi follower phải chạy lại mọi lần ghi |
| WAL là gì? | Nhật ký ghi trước; replication gửi nó cho follower replay |
| LSN là gì? | Vị trí trong WAL, tăng dần |
| `synchronous_commit = on` chờ tới đâu? | Follower đồng bộ đã flush WAL xuống đĩa (chưa chắc đã replay) |
| Mức nào đảm bảo đọc follower đồng bộ thấy ngay? | `remote_apply` |
| Read-your-writes là gì? | Người vừa ghi luôn đọc thấy lần ghi của chính mình |
| Monotonic reads là gì? | Đã thấy dữ liệu mới thì không thấy lại dữ liệu cũ hơn |
| Split brain là gì? | Hai node cùng tin mình là leader và cùng nhận ghi |
| Shard key cho TicketHub? | `event_id` |
| 4 → 5 node với `hash mod N`, bao nhiêu % dữ liệu di chuyển? | Khoảng 80% |
| Consistent hashing: key thuộc node nào? | Node đầu tiên gặp theo chiều kim đồng hồ trên vòng |
| Redis Cluster dùng consistent hashing không? | Không, dùng 16.384 slot cố định |

### 16.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không học lập trình: **"Vì sao có lúc tôi vừa mua vé xong mà ứng dụng bảo tôi chưa có vé, rồi tải lại vài giây sau thì lại thấy?"** Rồi giải thích tiếp: **"Vì sao chia dữ liệu ra 100 máy mà buổi diễn hot nhất vẫn nghẽn?"** Dùng hình ảnh sổ cái, bản photo, và cuốn sổ của sự kiện hot.

### 16.4. Luyện thêm

- Dựng thử PostgreSQL leader + một replica bằng Docker Compose ([G6.01](../gd6-devops/01-docker.md)) theo tài liệu "Log-Shipping Standby Servers" của PostgreSQL. Ghi một dòng ở leader, đọc ở replica; dùng `pg_wal_replay_pause()` để tự tạo lag và tái hiện mục 5.1.
- Đọc chương "Design Consistent Hashing" trong sách của Alex Xu (dưới đây) và so với Bài 3.

## Đọc thêm

- Martin Kleppmann, *Designing Data-Intensive Applications* (bản đầu, 2017): chương 5 "Replication" (leader–follower, lag, read-your-writes, monotonic reads, quorum) và chương 6 "Partitioning" (range, hash, secondary index, rebalancing, hot spot).
- Tài liệu PostgreSQL: chương "High Availability, Load Balancing, and Replication" (streaming replication, synchronous replication, hot standby) và mục "Table Partitioning"; tham số `synchronous_commit`, `synchronous_standby_names`; view `pg_stat_replication`.
- David Karger và cộng sự, "Consistent Hashing and Random Trees" (STOC 1997): bài báo gốc của consistent hashing.
- Giuseppe DeCandia và cộng sự, "Dynamo: Amazon's Highly Available Key-value Store" (SOSP 2007): vòng băm, node ảo, quorum trong thực tế.
- Alex Xu, *System Design Interview – An Insider's Guide* (tập 1), chương "Design Consistent Hashing".
- Tài liệu Redis: "Redis cluster specification" (hash slot, hash tag).
- Tài liệu Patroni: cơ chế khóa leader trong DCS và tự hạ cấp.
