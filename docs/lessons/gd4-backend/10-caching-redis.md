# G4.10 — Caching với Redis

> Mức: 🟡 · Đọc trong: 45 phút · Học trước: M3 · Roadmap: GĐ4 "Caching: Redis, cache-aside, write-through, invalidation, TTL"

## Vì sao cần?

Lúc mở bán, 50.000 người cùng mở trang sơ đồ ghế, mỗi giây tải lại vài lần. Nếu mỗi lần đều truy vấn PostgreSQL, database sẽ quá tải. **Cache** lưu kết quả ở chỗ đọc nhanh hơn (bộ nhớ) để không phải tính lại.

Nhớ bảng độ trễ ([G0.14](../gd0-nen-tang/14-he-dieu-hanh.md)): đọc RAM nhanh hơn gọi database qua mạng hàng nghìn lần.

## 1. Các tầng cache

```
Trình duyệt (Cache-Control) → CDN → Reverse proxy → Cache trong app (Caffeine)
  → Cache phân tán (Redis) → Database (buffer cache)
```

| Tầng | Ưu | Nhược |
|---|---|---|
| In-process (Caffeine, `ConcurrentHashMap`) | Nhanh nhất, không qua mạng | Mỗi instance một bản → lệch nhau; mất khi restart |
| Phân tán (Redis) | Mọi instance dùng chung | Qua mạng (~0,5ms) |
| HTTP/CDN | Không tới server | Chỉ cho dữ liệu công khai, khó xóa ngay |

## 2. Redis

Kho key-value **trong bộ nhớ**, đơn luồng xử lý lệnh (mỗi lệnh là nguyên tử), có nhiều cấu trúc dữ liệu:

| Kiểu | Lệnh | Dùng cho TicketHub |
|---|---|---|
| String | `SET`, `GET`, `INCR`, `SET k v NX EX 600` | Cache JSON, bộ đếm, **giữ ghế có TTL** |
| Hash | `HSET`, `HGETALL` | Trạng thái từng ghế của một sự kiện |
| List | `LPUSH`, `BRPOP` | Hàng đợi đơn giản |
| Set | `SADD`, `SISMEMBER` | Người đã vào hàng chờ |
| Sorted set | `ZADD`, `ZRANGEBYSCORE` | Hold theo thời điểm hết hạn (giống heap, [G0.09](../gd0-nen-tang/09-heap.md)), bảng xếp hạng |
| Pub/Sub, Stream | `PUBLISH`, `XADD` | Đẩy thay đổi sơ đồ ghế |

**TTL**: `EXPIRE key 600` → key tự biến mất sau 600 giây. Rất hợp với "giữ ghế 10 phút".

## 3. Các chiến lược cache

### Cache-aside (lazy loading): phổ biến nhất
```java
Optional<SeatMapView> get(EventId id) {
  String cached = redis.get("seatmap:" + id);
  if (cached != null) return Optional.of(parse(cached));        // cache hit
  SeatMapView view = db.loadSeatMap(id);                         // cache miss
  redis.setex("seatmap:" + id, 5, toJson(view));                 // TTL 5 giây
  return Optional.of(view);
}
```
App tự quản lý: đọc cache → miss thì đọc DB → ghi vào cache.

### Write-through
Ghi vào cache **và** DB cùng lúc. Cache luôn mới, nhưng ghi chậm hơn.

### Write-behind (write-back)
Ghi vào cache trước, đồng bộ xuống DB **sau**. Rất nhanh, nhưng **có thể mất dữ liệu** khi cache sập. Không dùng cho dữ liệu tiền bạc.

### Read-through
Thư viện cache tự gọi DB khi miss (app chỉ nói chuyện với cache).

## 4. Invalidation: phần khó nhất

> "There are only two hard things in Computer Science: cache invalidation and naming things." — Phil Karlton

Khi dữ liệu gốc đổi, cache thành **cũ (stale)**. Các cách:
| Cách | Mô tả |
|---|---|
| **TTL** | Tự hết hạn sau X giây. Đơn giản; chấp nhận cũ tối đa X giây |
| **Xóa khi ghi** | Cập nhật DB xong → `DEL key`. (Xóa thay vì ghi đè để tránh hai luồng ghi đè lẫn nhau sai thứ tự) |
| **Sự kiện** | Phát event khi đổi; các instance xóa cache cục bộ |
| **Version trong key** | `seatmap:42:v17`; đổi version là "xóa" toàn bộ |

Câu hỏi then chốt: **dữ liệu được phép cũ bao lâu?**
- Tên, mô tả sự kiện: vài phút → TTL dài.
- Sơ đồ ghế để **xem**: 1–5 giây là chấp nhận được.
- Trạng thái ghế lúc **giữ/đặt**: **không được cũ** → luôn kiểm tra ở nguồn sự thật (DB hoặc thao tác nguyên tử trong Redis).

👉 Cache dùng cho **đọc để hiển thị**. Quyết định nghiệp vụ quan trọng không dựa trên cache cũ.

## 5. Sự cố kinh điển

| Sự cố | Mô tả | Cách chống |
|---|---|---|
| **Cache stampede** (thundering herd) | Key hot hết hạn, 10.000 request cùng miss và cùng đập vào DB | Khóa (chỉ một request tải lại), làm mới trước khi hết hạn, TTL có jitter |
| **Cache penetration** | Truy vấn key **không tồn tại** liên tục (cố ý tấn công) → luôn miss | Cache cả kết quả "không có" (TTL ngắn), Bloom filter |
| **Cache avalanche** | Nhiều key hết hạn **cùng lúc** | TTL ngẫu nhiên ± vài giây |
| **Hot key** | Một key bị đọc quá nhiều, nghẽn một node Redis | Cache cục bộ thêm một tầng, nhân bản key |

## 6. Redis cho giữ ghế (M8)

Ý tưởng: giữ ghế bằng thao tác **nguyên tử** trong Redis thay vì khóa dòng DB, để chịu tải flash sale:
```
SET hold:evt42:A1 <holdId> NX EX 600    # chỉ thành công nếu chưa ai giữ; tự hết hạn sau 600s
```
Giữ **nhiều ghế all-or-nothing** cần **Lua script** (chạy nguyên tử trên server Redis): kiểm tra tất cả → nếu đều trống thì set tất cả.

Khi khách thanh toán, booking vẫn ghi vào **PostgreSQL** (nguồn sự thật). Thiết kế đầy đủ cần design doc ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)) vì phải xử lý: Redis sập, lệch giữa Redis và DB...

## 7. Spring

```java
@Cacheable(cacheNames = "events", key = "#id")
public EventView findEvent(EventId id) { ... }

@CacheEvict(cacheNames = "events", key = "#id")
public void updateEvent(EventId id, ...) { ... }
```
Cấu hình `spring-boot-starter-data-redis` + `spring-boot-starter-cache`. Hoạt động qua proxy ([G3.04](../gd3-thiet-ke/04-pattern-structural.md)).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Cache mọi thứ "cho nhanh" | Cache theo số đo: dữ liệu đọc nhiều, đổi ít |
| Không có TTL | Luôn có TTL làm lưới an toàn |
| Quyết định giữ ghế dựa trên cache | Kiểm tra ở nguồn sự thật / thao tác nguyên tử |
| `KEYS *` trên production | Chặn Redis (đơn luồng); dùng `SCAN` |
| Cache dữ liệu riêng tư dưới key chung | Key theo người dùng; không cache ở CDN |
| App sập khi Redis sập | Cache là tối ưu: Redis lỗi thì đọc thẳng DB (có giới hạn) |

## Tóm tắt

- Cache giảm tải và độ trễ; có nhiều tầng (in-process, Redis, HTTP/CDN).
- Cache-aside phổ biến nhất; write-through/write-behind cho nhu cầu khác.
- Invalidation: TTL, xóa khi ghi; hỏi "được phép cũ bao lâu?".
- Chống stampede, penetration, avalanche. Quyết định nghiệp vụ dựa trên nguồn sự thật.

## Bài tập

1. Viết cache-aside cho `findEvent(id)` với TTL 60 giây và cache cả trường hợp "không tìm thấy" trong 10 giây.
2. Sơ đồ ghế cache TTL 5 giây. Khách thấy A1 trống, bấm giữ, nhưng A1 đã bị giữ 2 giây trước. Hệ thống nên phản hồi thế nào? Có phải lỗi không?
3. Viết lệnh Redis giữ ghế A1 cho hold `h-1` trong 10 phút, chỉ khi chưa ai giữ.

<details>
<summary>Xem đáp án</summary>

1. ```java
   Optional<EventView> findEvent(EventId id) {
     String key = "event:" + id.value();
     String cached = redis.get(key);
     if ("NONE".equals(cached)) return Optional.empty();
     if (cached != null) return Optional.of(fromJson(cached));
     Optional<EventView> found = db.findEvent(id);
     if (found.isPresent()) redis.setex(key, 60, toJson(found.get()));
     else redis.setex(key, 10, "NONE");
     return found;
   }
   ```
2. Không phải lỗi: thao tác giữ kiểm tra ở nguồn sự thật nên từ chối đúng → trả `409` với thông điệp rõ ("Ghế vừa có người giữ") và giao diện tải lại sơ đồ. Cache cũ chỉ ảnh hưởng **hiển thị**, không ảnh hưởng **tính đúng**.
3. `SET hold:evt42:A1 h-1 NX EX 600`

</details>

## Đọc thêm

- redis.io/docs: Data types, "Distributed locks with Redis", Lua scripting
- AWS: "Caching Best Practices"
- *Designing Data-Intensive Applications*, chương 5 (về tính nhất quán của bản sao)
