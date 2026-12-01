# G6.06 — Chiến lược deploy: rolling, blue-green, canary

> Mức: 🟡 · Đọc trong: 30 phút · Học trước: G6.02 · Roadmap: GĐ6 "Chiến lược deploy: blue-green, canary, rolling, feature flag"

## Vì sao cần?

Cách deploy đơn giản nhất: dừng bản cũ, chạy bản mới. Trong khoảng giữa, người dùng thấy lỗi. Nếu bản mới có bug, **mọi** người dùng gặp bug ngay lập tức. Với một hệ thống bán vé, deploy giữa đợt mở bán theo cách đó là thảm họa. Các chiến lược dưới đây giúp deploy **không gián đoạn** và **giới hạn thiệt hại** khi có lỗi.

## 1. Recreate (dừng hết rồi chạy lại)

```
v1 v1 v1  →  (dừng) ─ ─ ─  →  v2 v2 v2
```
- ✅ Đơn giản; không bao giờ có hai phiên bản chạy cùng lúc.
- ❌ Có thời gian chết (downtime).
- Dùng khi: hệ thống nội bộ, chấp nhận bảo trì.

## 2. Rolling update

Thay từng instance một:
```
v1 v1 v1 → v2 v1 v1 → v2 v2 v1 → v2 v2 v2
```
- ✅ Không downtime, không cần thêm tài nguyên nhiều. Mặc định của Kubernetes Deployment.
- ❌ Trong lúc deploy, **v1 và v2 chạy cùng lúc** → API và schema DB phải tương thích với cả hai ([G4.08](../gd4-backend/08-migration.md)). Rollback cũng phải "roll" lại từ từ.
- Yêu cầu: readiness probe (chỉ gửi traffic khi v2 sẵn sàng), graceful shutdown (v1 xử lý xong request đang chạy).

## 3. Blue-green

Hai môi trường giống hệt nhau; chỉ một môi trường nhận traffic:
```
         ┌──► BLUE (v1)  ← đang phục vụ
LB ──────┤
         └─ ─ GREEN (v2) ← đã deploy, đang kiểm tra
Chuyển: LB trỏ sang GREEN trong một bước. Lỗi? Trỏ lại BLUE ngay.
```
- ✅ Chuyển đổi và **rollback tức thì**; kiểm tra v2 trên môi trường thật trước khi chuyển.
- ❌ Gấp đôi tài nguyên trong lúc deploy; database thường **dùng chung** nên migration vẫn phải tương thích ngược.

## 4. Canary

Đưa v2 cho **một phần nhỏ** người dùng trước, theo dõi chỉ số, rồi tăng dần:
```
1% → v2 (theo dõi 10 phút: tỉ lệ lỗi, p99)
10% → v2
50% → v2
100% → v2
Chỉ số xấu ở bất kỳ bước nào → đưa về 0% tự động
```
- ✅ Lỗi chỉ ảnh hưởng ít người; dữ liệu thật quyết định.
- ❌ Cần **observability tốt** ([GĐ7](../gd7-giam-sat/02-metrics-tracing.md)) và hạ tầng định tuyến theo tỉ lệ (service mesh, Argo Rollouts, load balancer có trọng số).
- **Canary tự động**: so sánh chỉ số của nhóm canary với nhóm cũ; tự rollback khi vượt ngưỡng (gắn với SLO ở [G7.04](../gd7-giam-sat/04-slo.md)).

## 5. Feature flag: tách deploy khỏi release

Code của tính năng mới đã lên production nhưng **tắt** ([G6.03](03-moi-truong-12factor.md)):
- Bật cho nhân viên nội bộ → 5% người dùng → 100%.
- Có sự cố: **tắt flag** trong vài giây, không cần deploy lại.
- Cho phép merge code chưa xong vào `main` (trunk-based, [G1.03](../gd1-cong-cu/03-branching-commit.md)) mà không lộ ra người dùng.

## 6. So sánh

| Chiến lược | Downtime | Tài nguyên thêm | Rollback | Giới hạn thiệt hại | Độ phức tạp |
|---|---|---|---|---|---|
| Recreate | Có | Không | Chậm (deploy lại) | Không | Thấp |
| Rolling | Không | Ít | Trung bình | Một phần | Thấp |
| Blue-green | Không | Gấp đôi | **Tức thì** | Không (chuyển 100% cùng lúc) | Trung bình |
| Canary | Không | Ít | Nhanh | **Có** | Cao |
| Feature flag | — | — | **Tức thì** (theo tính năng) | Có | Trung bình (nợ flag) |

## 7. Rollback hay roll forward?

- **Rollback**: quay về phiên bản trước. Nhanh nếu image cũ còn và DB tương thích.
- **Roll forward**: sửa nhanh rồi deploy bản mới. Dùng khi rollback không an toàn (migration đã phá vỡ dữ liệu cũ).
- Nguyên tắc trong sự cố: **khôi phục dịch vụ trước, tìm nguyên nhân sau** ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)). Chuẩn bị sẵn và **diễn tập** rollback, đừng để lần đầu tiên rollback là lúc đang có sự cố.

## Trong TicketHub

| Mốc | Việc |
|---|---|
| M5 | Rolling update (hoặc blue-green trên PaaS); graceful shutdown; migration expand/contract; quy trình rollback được ghi lại và diễn tập |
| M6 | Feature flag cho hàng chờ tự động mời |
| M9 | (Tùy chọn) Canary với Argo Rollouts trên kind, tự rollback khi tỉ lệ lỗi > ngưỡng |

**Đóng băng deploy**: không deploy trong khung giờ mở bán lớn; ghi vào quy trình vận hành.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Migration xóa cột trong cùng lần deploy code ngừng dùng cột đó | Expand → deploy → contract ở lần deploy sau |
| Tắt instance cũ khi đang xử lý request | Graceful shutdown + readiness |
| Canary mà không ai theo dõi chỉ số | Tự động phân tích + tự rollback |
| Feature flag không bao giờ được xóa | Đặt hạn, tạo issue dọn flag |
| Chưa từng thử rollback | Diễn tập định kỳ |

## Tóm tắt

- Recreate (có downtime) → rolling (mặc định) → blue-green (rollback tức thì) → canary (giới hạn thiệt hại).
- Mọi chiến lược không downtime đều cần **hai phiên bản tương thích** cùng lúc, kể cả schema DB.
- Feature flag tách deploy khỏi release.
- Khôi phục trước, điều tra sau; diễn tập rollback.

## Bài tập

1. TicketHub muốn đổi tên cột `seat_code` thành `code`. Viết kế hoạch qua 3 lần deploy để rolling update không lỗi.
2. Chọn chiến lược cho: (a) sửa lỗi chính tả thông báo; (b) thuật toán gợi ý ghế mới; (c) đổi cách tính giá vé.
3. Graceful shutdown cho app Spring Boot cần cấu hình gì?

<details>
<summary>Xem đáp án</summary>

1. Deploy 1 (expand): thêm cột `code`, code ghi **cả hai** cột, đọc cột cũ; chạy script sao chép dữ liệu. Deploy 2: code đọc cột mới, vẫn ghi cả hai. Deploy 3 (contract): ngừng ghi cột cũ; migration sau đó xóa `seat_code`.
2. (a) Rolling. (b) Feature flag + canary theo % người dùng, đo tỉ lệ đặt vé. (c) Feature flag (ảnh hưởng tiền) + kiểm tra kỹ ở staging; bật dần, so sánh kết quả, có thể chạy "shadow" tính song song mà chưa áp dụng.
3. `server.shutdown=graceful` + `spring.lifecycle.timeout-per-shutdown-phase=30s`; readiness chuyển sang "không sẵn sàng" khi nhận SIGTERM; nền tảng (Kubernetes) có `terminationGracePeriodSeconds` lớn hơn thời gian đó.

</details>

## Đọc thêm

- martinfowler.com: "BlueGreenDeployment", "CanaryRelease"
- *Site Reliability Engineering* (Google), chương 8 (Release Engineering)
- argoproj.github.io/rollouts
