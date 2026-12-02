# G6.06 — Chiến lược deploy: rolling, blue-green, canary

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M5) |
| **Thời lượng** | Đọc 80–100 phút · Luyện tập 2–3 giờ · Áp dụng M5–M6: 1–2 buổi |
| **Cần biết trước** | [G6.02 CI/CD](02-ci-cd.md) (pipeline, image tag theo SHA) · [G6.04 Cloud](04-cloud.md) (load balancer, health check) · [G6.05 Kubernetes](05-kubernetes-terraform.md) (Deployment, probe, tắt Pod êm) · [G4.08 Migration](../gd4-backend/08-migration.md) |
| **Dùng cho** | **M5** deploy staging không gián đoạn, quy trình rollback · M6 feature flag cho hàng chờ tự động mời · M9 (tùy chọn) canary tự động |
| **Roadmap** | GĐ6 — Chiến lược deploy: rolling, blue-green, canary; feature flag; rollback |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Vẽ timeline** của recreate, rolling update, blue-green và canary cho TicketHub, chỉ ra lúc nào có downtime, lúc nào **hai phiên bản chạy song song**.
2. **Chọn** chiến lược cho một thay đổi cụ thể và bảo vệ lựa chọn bằng đánh đổi: thời gian chết, chi phí, tốc độ rollback, phạm vi thiệt hại.
3. **Đánh giá** kết quả canary bằng số liệu, và nhận ra khi nào mẫu quá nhỏ để kết luận.
4. **Viết** một feature flag bật theo phần trăm khách hàng, ổn định theo từng khách, có kill switch.
5. **Lập kế hoạch expand–contract** cho một thay đổi schema để không lần deploy nào làm hỏng phiên bản đang chạy.
6. **Quyết định** rollback, roll forward hay tắt flag khi có sự cố sau deploy, và biết thứ gì không rollback được.

## Bản đồ bài học

```
 1. Bài toán: deploy lúc mở bán ──► 2. Recreate ──► 3. Rolling update
                                                        │
 6. Feature flag ◄── 5. Canary ◄── 4. Blue-green ◄──────┘
      │
      ▼
 7. Migration khi deploy (expand–contract) ──► 8. Rollback hay roll forward?
                                                        │
 12. Phỏng vấn ◄── 11. Sai lầm ◄── 10. Áp dụng ◄── 9. Luyện tập (+ bảng so sánh ở 8.5)
      │
      ▼
 13. Ôn tập
```

---

## 1. Bài toán: deploy lúc Rock Night sắp mở bán

### 1.1. Tình huống

19:45, tối 01/03/2027. Rock Night mở bán lúc 20:00. Bạn phát hiện lỗi: khách giữ ghế xong, trang xác nhận hiển thị sai tổng tiền. Bản sửa đã qua CI. Có deploy không, và deploy **thế nào**?

Yêu cầu phi chức năng của TicketHub (M1) đặt mục tiêu khoảng **1.000 request/giây** khi mở bán. Ta có hai nỗi sợ:

1. **Gián đoạn (downtime):** trong lúc deploy, request bị lỗi.
2. **Bản mới có bug khác:** nếu bản mới làm hỏng chức năng giữ ghế, **mọi** khách cùng gặp lỗi ngay lập tức.

Mọi chiến lược trong bài là cách trả lời hai nỗi sợ đó, với cái giá khác nhau.

### 1.2. Cách ngây thơ: dừng hết, chạy bản mới

Script deploy đơn giản nhất: dừng 3 bản v1, chạy 3 bản v2.

```
19:50:00  dừng v1 ×3           ← từ đây, mọi request lỗi (502/503)
19:50:05  khởi động v2 ×3      ← JVM khởi động, Spring nạp context, Flyway chạy migration
19:50:40  v2 sẵn sàng          ← request chạy lại
```

Khoảng 40 giây chết. Nếu xảy ra lúc 20:00 với 1.000 request/giây: khoảng **40.000 request lỗi**, khách đang giữ ghế bị văng ra, mạng xã hội đầy ảnh chụp màn hình lỗi. Và nếu v2 có bug, cách duy nhất để quay lại là lặp lại đúng quy trình đó với v1, thêm 40 giây chết nữa.

### 1.3. Ba câu hỏi để so mọi chiến lược

Với mỗi chiến lược ở dưới, hãy hỏi:

| Câu hỏi | Vì sao quan trọng |
|---|---|
| Có thời gian chết không? | Khách mất request |
| Có lúc nào **v1 và v2 chạy song song** không? | Nếu có, API, dữ liệu và schema phải tương thích cả hai chiều (mục 7) |
| Nếu v2 hỏng, **bao nhiêu khách** bị ảnh hưởng và **mất bao lâu** để quay lại? | Phạm vi thiệt hại (blast radius) và thời gian khôi phục |

---

## 2. Recreate: dừng hết rồi chạy lại

```
thời gian ──────────────────────────────────────────────►
v1 v1 v1 │ (không có gì) │ v2 v2 v2
         dừng            sẵn sàng
         └── downtime ───┘
```

- ✅ Đơn giản nhất. **Không bao giờ** có hai phiên bản chạy cùng lúc, nên không phải lo tương thích giữa v1 và v2.
- ❌ Có downtime. Rollback cũng có downtime.
- Dùng khi: công cụ nội bộ chấp nhận bảo trì; hoặc khi **bắt buộc** không được có hai phiên bản song song (ví dụ thay đổi định dạng dữ liệu không thể tương thích, đã thông báo lịch bảo trì).

Trong Kubernetes: `strategy.type: Recreate`. Đó cũng là cách "deploy" của Docker Compose trên một VM.

---

## 3. Rolling update: thay từng bản một

### 3.1. Ví dụ đời thường

Thay lốp xe buýt khi xe vẫn chạy là không được. Nhưng một đội 3 xe buýt chạy một tuyến thì làm được: rút **một** xe về xưởng, đưa một xe mới ra thay, rồi rút xe tiếp theo. Tuyến không lúc nào thiếu xe. Nhưng trong lúc thay, trên tuyến có **cả xe cũ lẫn xe mới**.

### 3.2. Timeline cho TicketHub

Deployment ở [G6.05](05-kubernetes-terraform.md): 3 replica, `maxSurge: 1`, `maxUnavailable: 0`. Giả sử v2 mất khoảng 30 giây từ lúc tạo tới lúc Ready.

| Thời điểm | v1 sẵn sàng | v2 sẵn sàng | Đang khởi động / đang tắt | Tỷ lệ request tới v2 |
|---|---|---|---|---|
| t = 0 | 3 | 0 | v2-a đang khởi động | 0% |
| t ≈ 30s | 2 | 1 | v1-a đang tắt; v2-b đang khởi động | ~33% |
| t ≈ 60s | 1 | 2 | v1-b đang tắt; v2-c đang khởi động | ~67% |
| t ≈ 90s | 0 | 3 | v1-c đang tắt | 100% |
| t ≈ 130s | 0 | 3 | xong (v1-c tắt êm sau preStop + graceful shutdown) | 100% |

Ba điều đọc ra từ bảng:

1. **Không lúc nào dưới 3 bản sẵn sàng** (do `maxUnavailable: 0`). Không có downtime.
2. Tổng thời gian ≈ (số replica / `maxSurge`) × thời gian khởi động. 10 replica với `maxSurge: 1` là khoảng 5 phút.
3. **Trong khoảng 90 giây, v1 và v2 cùng phục vụ.** Một khách có thể giữ ghế ở v2 rồi xác nhận ở v1, vì load balancer không quan tâm phiên bản. Đây là điều kiện bắt buộc: **v1 và v2 phải hiểu dữ liệu của nhau** (mục 7).

### 3.3. Request đang chạy dở thì sao?

Khi một Pod v1 bị tắt, request đang xử lý trên nó phải được làm xong. Ba lớp phối hợp (chi tiết ở [G6.05](05-kubernetes-terraform.md)):

1. Pod bị loại khỏi Service/target group, ngừng nhận request **mới**.
2. `preStop` chờ vài giây cho mọi node và load balancer cập nhật xong.
3. SIGTERM → Spring Boot **graceful shutdown**: chờ request dở xong rồi mới thoát.

Thiếu một lớp, mỗi lần deploy sẽ rơi vài request. Không ai thấy trên staging (ít traffic), nhưng ở 1.000 request/giây thì có người thấy.

### 3.4. Chỉnh hai núm vặn

| Cấu hình (3 replica) | Đặc điểm |
|---|---|
| `maxSurge: 1`, `maxUnavailable: 0` | An toàn nhất: luôn đủ năng lực phục vụ, cần chỗ cho 1 Pod thừa. Chậm |
| `maxSurge: 0`, `maxUnavailable: 1` | Không cần tài nguyên thừa, nhưng có lúc chỉ còn 2/3 năng lực. Hợp khi cụm chật |
| `maxSurge: 3`, `maxUnavailable: 0` | Nhanh: tạo cả 3 Pod mới cùng lúc. Cần gấp đôi tài nguyên trong lúc deploy |

Trên **ECS** ý tưởng giống hệt, tên khác: `minimumHealthyPercent` (ví dụ 100) và `maximumPercent` (ví dụ 200). ECS còn có **deployment circuit breaker**: nếu task mới liên tục không khởi động được, ECS dừng deploy và (nếu bật `rollback`) tự quay về bản trước.

### 3.5. Rollback trong rolling update

Rollback chỉ là **một rolling update nữa**, theo chiều ngược lại (`kubectl rollout undo`, hoặc deploy lại image cũ). Nó cũng mất vài phút, và trong lúc đó lại có hai phiên bản song song. Nếu v2 đang làm hỏng dữ liệu, mỗi phút đó đều có thêm dữ liệu hỏng.

> ✅ **Tự kiểm tra 3:** Deployment 3 replica, `maxSurge: 1`, `maxUnavailable: 0`. Image v2 có tag sai (không tồn tại). Khách có bị ảnh hưởng không? Deployment sẽ ở trạng thái nào?
> <details><summary>Đáp án</summary>Khách <b>không</b> bị ảnh hưởng. Pod v2 đầu tiên kẹt ở <code>ImagePullBackOff</code>, không bao giờ Ready, nên controller không được tắt Pod v1 nào (<code>maxUnavailable: 0</code>). 3 Pod v1 vẫn phục vụ. Deployment đứng yên cho tới khi quá <code>progressDeadlineSeconds</code> (mặc định 600 giây) thì báo <code>ProgressDeadlineExceeded</code>; nó không tự rollback. Đây chính là lợi ích của readiness + <code>maxUnavailable: 0</code>: bản hỏng tới mức không khởi động được thì không bao giờ nhận traffic.</details>

---

## 4. Blue-green: hai môi trường, một công tắc

### 4.1. Ví dụ đời thường

Nhà hát có **hai sân khấu** quay được. Vở đang diễn trên sân khấu xanh dương (blue). Phía sau, đoàn dựng xong cảnh mới trên sân khấu xanh lá (green), diễn thử, chỉnh đèn. Đến giờ, **xoay** sân khấu: khán giả thấy cảnh mới ngay lập tức. Cảnh mới có vấn đề? Xoay lại.

### 4.2. Timeline

```
19:00  BLUE (v1) ×3  ◄── 100% traffic
       GREEN trống
19:05  Dựng GREEN (v2) ×3 đầy đủ. Chưa nhận traffic thật.
19:10  Kiểm tra GREEN qua đường riêng (smoke test, tester bấm thử).
19:20  CHUYỂN: load balancer trỏ sang GREEN trong một bước.
       BLUE (v1) ×3  — giữ nguyên, không nhận request mới
       GREEN (v2) ×3 ◄── 100% traffic
19:20–19:50  Theo dõi. Lỗi? Trỏ lại BLUE: vài giây.
19:50  Ổn định: tắt BLUE (hoặc giữ làm nơi dựng bản kế tiếp).
```

### 4.3. "Công tắc" thật nằm ở đâu?

| Nền tảng | Cách chuyển | Ghi chú |
|---|---|---|
| Kubernetes | Hai Deployment (nhãn `slot: blue` và `slot: green`); đổi `selector` của Service | Một lệnh `kubectl patch` (xem dưới) |
| AWS ALB | Đổi target group mà listener chuyển tới | ECS hỗ trợ blue-green có sẵn (qua CodeDeploy hoặc tính năng blue/green của ECS) |
| DNS | Đổi bản ghi trỏ sang môi trường mới | **Chậm và không chắc**: trình duyệt, resolver còn giữ bản ghi cũ theo TTL. Tránh làm công tắc chính |

Trong Kubernetes, Service ban đầu:

```yaml
apiVersion: v1
kind: Service
metadata:
  name: tickethub-api
spec:
  selector:
    app: tickethub-api
    slot: blue          # chỉ chọn Pod của Deployment "blue"
  ports:
    - port: 80
      targetPort: http
```

Chuyển sang green:

```bash
kubectl patch service tickethub-api -p '{"spec":{"selector":{"app":"tickethub-api","slot":"green"}}}'
```

Ngay sau lệnh, EndpointSlice của Service đổi sang IP các Pod green; kết nối **mới** đi tới green. Kết nối HTTP keep-alive đang mở tới blue có thể còn dùng thêm một lúc, nên vẫn cần blue tắt êm, không tắt phụt.

### 4.4. Cái giá của blue-green

- **Gấp đôi tài nguyên** trong lúc deploy (hai bộ đầy đủ).
- **Database thường dùng chung.** Blue và green cùng đọc ghi một PostgreSQL. Nếu v2 cần migration, migration chạy **trước khi** chuyển, lúc blue (v1) vẫn phục vụ 100% traffic. Vậy blue-green **không** miễn cho bạn khỏi bài toán tương thích schema (mục 7). Rollback "trong vài giây" chỉ đúng khi schema vẫn hợp với v1.
- **Worker nền chạy cả hai màu.** Từ M6, TicketHub có worker đọc hàng đợi để gửi email. Nếu green có worker chạy ngay khi dựng, v2 bắt đầu xử lý message **thật** trước khi bạn "chuyển". Phải giữ worker của green ở 0 bản cho tới lúc chuyển, hoặc tách worker thành deploy riêng.
- **Chuyển 100% một lần:** nếu v2 có bug mà smoke test không bắt được, **mọi** khách gặp bug cho tới khi bạn phát hiện và chuyển lại. Blue-green làm rollback **nhanh**, nhưng không làm phạm vi thiệt hại **nhỏ**.
- **Bộ nhớ đệm lạnh:** green vừa khởi động, cache trong JVM trống, JIT chưa tối ưu. Nhận 1.000 request/giây đột ngột có thể chậm vài giây đầu. Có thể "làm nóng" bằng cách gửi traffic giả trước.

---

## 5. Canary: thử trên một nhóm nhỏ trước

### 5.1. Ví dụ đời thường

Thợ mỏ ngày xưa mang theo **chim hoàng yến** (canary) xuống hầm. Chim nhạy với khí độc hơn người; chim có dấu hiệu lạ thì mọi người rút lên trước khi ai bị ngộ độc. Trong deploy, một nhóm nhỏ request đi tới v2; nếu nhóm đó có dấu hiệu xấu, dừng trước khi mọi khách bị ảnh hưởng.

### 5.2. Timeline

```
20:30  v2 nhận 5% request   ── chờ 10 phút, so chỉ số v2 với v1 ──┐
20:40  v2 nhận 25%           ── chờ 10 phút ──                     │ chỉ số xấu ở BẤT KỲ bước nào
20:50  v2 nhận 50%           ── chờ 10 phút ──                     │ → đưa v2 về 0% (tự động)
21:00  v2 nhận 100%, tắt v1                                        ┘
```

Nếu v2 hỏng ở bước đầu, chỉ khoảng **5%** request bị ảnh hưởng trong khoảng **10 phút**, thay vì 100% như blue-green hay rolling.

### 5.3. Chia traffic bằng cách nào?

| Cách | Độ mịn | Ghi chú |
|---|---|---|
| **Theo số replica**: 1 Pod v2 + 9 Pod v1 sau cùng một Service | ~10%, thô | Không cần gì thêm. Nhưng muốn 1% thì cần 100 Pod |
| **Load balancer có trọng số**: ALB chuyển tới 2 target group với trọng số 95/5 | Mịn, theo % | Có sẵn trên ALB |
| **Gateway API / service mesh**: `HTTPRoute` với `backendRefs` có `weight`; Istio, Linkerd | Mịn; chia được theo header, cookie | Thêm hạ tầng |
| **Argo Rollouts**, Flagger: điều khiển cả quy trình | Theo bước, có phân tích tự động | Xem 5.6 |

**Dính khách (sticky):** nếu chia ngẫu nhiên từng request, một khách có thể giữ ghế ở v2, xem lại sơ đồ ở v1, xác nhận ở v2. Với thay đổi giao diện hay luồng nhiều bước, nên chia **theo khách** (cookie, header, hoặc băm mã khách) để mỗi khách thấy nhất quán một phiên bản.

### 5.4. So sánh chỉ số gì, so với ai?

- **Chỉ số kỹ thuật:** tỷ lệ lỗi 5xx, độ trễ p99 ([G7.02](../gd7-giam-sat/02-metrics-tracing.md)).
- **Chỉ số nghiệp vụ:** tỷ lệ giữ ghế thành công, tỷ lệ hold → booking. Một bug tính sai tổng tiền không tạo lỗi 5xx nào, nhưng làm tỷ lệ xác nhận giảm.
- **So với v1 cùng thời điểm**, không so với hôm qua. Lúc 20:00 mở bán thì độ trễ của **cả hai** đều tăng; so v2 với hôm qua sẽ đổ oan cho v2.

### 5.5. Mẫu đủ lớn chưa? Làm một phép tính

Lúc này TicketHub nhận 200 request/giây, tỷ lệ lỗi bình thường của v1 là **0,1%**.

**Tình huống A:** canary 1%, chạy 5 phút. v2 nhận 2 request/giây × 300 giây = **600 request**. Nếu v2 tốt như v1, kỳ vọng 600 × 0,1% = **0,6 lỗi**. Bạn thấy **2 lỗi**. v2 tệ hơn không?

Không kết luận được. Dùng phân phối Poisson với trung bình 0,6, xác suất thấy **từ 2 lỗi trở lên do ngẫu nhiên** là khoảng **12%**. Một trong tám lần, v2 hoàn toàn bình thường vẫn cho kết quả như vậy.

**Tình huống B:** canary 5%, chạy 10 phút. v2 nhận 10 request/giây × 600 giây = **6.000 request**. Kỳ vọng nếu v2 bình thường: **6 lỗi**.

| Số lỗi quan sát ở v2 | Xác suất thấy nhiều như vậy nếu v2 bình thường | Kết luận |
|---|---|---|
| 10 | khoảng 8% | Đáng để ý, chưa đủ để chắc |
| 12 | khoảng 2% | Khá chắc có vấn đề |
| 30 | gần như 0 (cỡ 10⁻¹²) | Chắc chắn v2 tệ hơn → rollback |

Bài học: **canary càng nhỏ và càng ngắn thì càng ít bằng chứng.** Canary 1% trong 5 phút chỉ bắt được lỗi nặng (ví dụ v2 lỗi 30% request). Muốn bắt lỗi nhẹ cần nhiều request hơn: tăng tỷ lệ hoặc chờ lâu hơn. Đây cũng là lý do canary hiệu quả nhất với hệ thống có nhiều traffic; staging ít traffic thì canary gần như không cho thông tin gì.

### 5.6. Canary tự động

Đứng nhìn dashboard 40 phút mỗi lần deploy thì không ai làm nổi. Công cụ như **Argo Rollouts** (trên Kubernetes) mô tả các bước và tự phân tích:

```yaml
apiVersion: argoproj.io/v1alpha1
kind: Rollout
metadata:
  name: tickethub-api
spec:
  replicas: 10
  strategy:
    canary:
      steps:
        - setWeight: 10
        - pause: {duration: 10m}
        - setWeight: 50
        - pause: {duration: 10m}
  # selector và template viết giống hệt Deployment (lược bớt ở đây)
```

Không cấu hình định tuyến riêng thì Argo Rollouts đạt trọng số bằng **tỷ lệ số Pod** (10% của 10 Pod là 1 Pod). Kết hợp thêm phần phân tích (truy vấn Prometheus tỷ lệ lỗi), nó tự **hủy** và đưa về bản ổn định khi chỉ số vượt ngưỡng. Ngưỡng nên lấy từ SLO ([G7.04](../gd7-giam-sat/04-slo.md)).

> ✅ **Tự kiểm tra 5:** Bạn chạy canary 10% trên **staging** có 2 request/phút (chỉ bạn bấm thử). Sau 20 phút không thấy lỗi nào. Kết luận gì?
> <details><summary>Đáp án</summary>Gần như không kết luận được gì. 10% của 2 request/phút × 20 phút = khoảng 4 request tới v2. Không thấy lỗi trong 4 request chỉ loại trừ được những lỗi xảy ra ở gần như mọi request. Trên staging, giá trị thật nằm ở smoke test và test tự động; canary có ý nghĩa ở production với nhiều traffic.</details>

---

## 6. Feature flag: tách "deploy" khỏi "release"

### 6.1. Hai việc khác nhau

- **Deploy:** đưa code mới lên máy chủ.
- **Release:** cho khách **dùng** tính năng mới.

Rolling, blue-green, canary đều gắn hai việc này với nhau: code lên là tính năng bật. **Feature flag** (cờ tính năng) tách chúng ra: code của tính năng mới lên production nhưng nằm sau một câu `if`, và bật/tắt bằng cấu hình.

Ví dụ đời thường: tòa nhà mới lắp sẵn hệ thống đèn ở tầng 5 (deploy), nhưng cầu dao tầng 5 vẫn tắt. Khi nào sẵn sàng thì bật cầu dao (release). Có chập điện? Gạt cầu dao xuống, không cần tháo dây.

### 6.2. Bốn loại cờ

| Loại | Ví dụ ở TicketHub | Sống bao lâu |
|---|---|---|
| **Release** | Hàng chờ tự động mời (M6): bật dần cho khách | Vài tuần, rồi **xóa** |
| **Ops / kill switch** | Tắt gửi email khi nhà cung cấp email lỗi | Lâu dài |
| **Thử nghiệm (experiment)** | Hai cách gợi ý ghế, so tỷ lệ đặt | Theo thời gian thử nghiệm |
| **Quyền (permission)** | Tính năng chỉ cho người tổ chức gói trả phí | Lâu dài (thực chất là phân quyền, [G8.03](../gd8-bao-mat/03-authorization.md)) |

### 6.3. Bật theo phần trăm, ổn định theo khách

Yêu cầu: bật "hàng chờ tự động mời" cho 5% khách, rồi 25%, rồi 100%. Hai đòi hỏi:

1. **Cùng một khách luôn nhận cùng một kết quả.** Không được lúc bật lúc tắt giữa hai lần tải trang.
2. **Khách đã bật ở 5% vẫn bật khi nâng lên 25%.** Không được "đá" họ ra rồi cho người khác vào.

Cách ngây thơ `Math.random() < 0.05` hỏng cả hai. Cách đúng: **băm** (hash) mã khách thành một "xô" từ 0 đến 99, bật nếu `xô < phần trăm`. Băm cho cùng đầu vào luôn ra cùng kết quả (đòi hỏi 1); và tăng ngưỡng từ 5 lên 25 chỉ **thêm** các xô 5–24 (đòi hỏi 2).

```java
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

public class FlagPractice {

  /** Cờ bật cho một phần trăm khách hàng; cùng một khách luôn rơi vào cùng một "xô". */
  record PercentageFlag(String name, int percent) {

    PercentageFlag {
      if (percent < 0 || percent > 100) {
        throw new IllegalArgumentException("percent phải trong 0..100: " + percent);
      }
    }

    /** Xô từ 0 đến 99, tính từ tên cờ và mã khách hàng. */
    int bucket(String customerId) {
      var crc = new CRC32();
      crc.update((name + ":" + customerId).getBytes(StandardCharsets.UTF_8));
      return (int) (crc.getValue() % 100);
    }

    boolean isEnabledFor(String customerId) {
      return bucket(customerId) < percent;
    }
  }

  public static void main(String[] args) {
    var at5 = new PercentageFlag("auto-waitlist-invite", 5);
    var at25 = new PercentageFlag("auto-waitlist-invite", 25);
    var other = new PercentageFlag("new-seat-suggestion", 5);

    for (String id : new String[] {"u1", "u2", "u3", "u4", "u5"}) {
      System.out.printf(
          "%s: xô %2d → 5%%:%-5b 25%%:%-5b | cờ khác: xô %2d%n",
          id, at5.bucket(id), at5.isEnabledFor(id), at25.isEnabledFor(id), other.bucket(id));
    }

    int n = 100_000;
    int on5 = 0;
    int on25 = 0;
    int lostWhenRaising = 0;
    for (int i = 0; i < n; i++) {
      String id = "u" + i;
      boolean a = at5.isEnabledFor(id);
      boolean b = at25.isEnabledFor(id);
      if (a) {
        on5++;
      }
      if (b) {
        on25++;
      }
      if (a && !b) {
        lostWhenRaising++;
      }
    }
    System.out.printf("5%%: %d/%d khách; 25%%: %d/%d khách%n", on5, n, on25, n);
    System.out.println("Khách đang bật ở 5% mà bị tắt khi nâng lên 25%: " + lostWhenRaising);
  }
}
```

Chạy bằng `java FlagPractice.java` (JDK 21 trở lên), kết quả:

```
u1: xô 88 → 5%:false 25%:false | cờ khác: xô 23
u2: xô 38 → 5%:false 25%:false | cờ khác: xô 57
u3: xô 84 → 5%:false 25%:false | cờ khác: xô 19
u4: xô 23 → 5%:false 25%:true  | cờ khác: xô 28
u5: xô 81 → 5%:false 25%:false | cờ khác: xô 42
5%: 5062/100000 khách; 25%: 25050/100000 khách
Khách đang bật ở 5% mà bị tắt khi nâng lên 25%: 0
```

(Nếu chữ tiếng Việt hiện lỗi trên Windows, thêm `-Dstdout.encoding=UTF-8`.)

Đọc kết quả:
- Tỷ lệ thật (5,06%, 25,05%) sát với mục tiêu: CRC32 rải đều đủ dùng cho việc này.
- `u4` ở xô 23: tắt ở 5%, bật ở 25%. Không ai bị "đá ra" khi nâng tỷ lệ (dòng cuối là 0).
- **Vì sao băm cả tên cờ?** Cột "cờ khác" cho thấy `u1` ở xô 88 với cờ này nhưng xô 23 với cờ kia. Nếu chỉ băm mã khách, **cùng một nhóm 5% khách** luôn là người thử mọi tính năng mới, và nếu tính năng lỗi thì họ là người chịu mọi lỗi.

Vì sao không dùng `String.hashCode()`? Nó cũng ổn định, nhưng với các mã khách gần giống nhau (`u1`, `u2`, ...) giá trị băm cũng gần nhau, phân bố theo `% 100` kém đều hơn. CRC32 là một lựa chọn đơn giản có sẵn trong JDK; các thư viện feature flag thật thường dùng hàm băm khác (MurmurHash, SHA) theo cùng ý tưởng.

### 6.4. Cờ lấy giá trị từ đâu?

| Nguồn | Đổi cờ cần gì | Phù hợp |
|---|---|---|
| Biến môi trường / ConfigMap | Khởi động lại app (deploy cấu hình) | M5–M6, cờ release đơn giản |
| Bảng trong database, cache vài giây | Sửa một dòng | Kill switch cần nhanh |
| Dịch vụ chuyên dụng (Unleash, Flagsmith, LaunchDarkly…) hoặc chuẩn OpenFeature | Bấm trên giao diện, có lịch sử, phân quyền | Nhiều cờ, nhiều người |

**Kill switch** phải đổi được **trong vài giây mà không cần deploy**. Một kill switch nằm trong ConfigMap mà phải `rollout restart` 3 phút mới có tác dụng thì không còn là kill switch.

### 6.5. Nợ cờ và một câu chuyện có thật

Mỗi cờ là một nhánh `if` trong code: hai đường đi phải được test, và số tổ hợp tăng theo cấp số nhân khi cờ chồng lên nhau. Cờ release không được xóa sau khi bật 100% sẽ thành **nợ kỹ thuật** ([G10.03](../gd10-ky-nang-mem/03-trade-off-tech-debt.md)).

Câu chuyện thường được kể: ngày 01/08/2012, công ty giao dịch chứng khoán **Knight Capital** deploy code mới lên 8 máy chủ, nhưng sót **một** máy. Code mới **tái sử dụng một cờ cũ**; trên máy bị sót, cờ đó kích hoạt một đoạn code cũ đã bỏ đi từ nhiều năm. Trong khoảng 45 phút, máy đó gửi hàng triệu lệnh ngoài ý muốn; công ty lỗ hơn 400 triệu USD (theo báo cáo của Ủy ban Chứng khoán Mỹ SEC, 2013). Ba bài học áp vào TicketHub: **xóa cờ và code chết khi xong việc**, **không tái sử dụng tên cờ cũ**, **deploy phải tự động và kiểm tra được đã lên đủ mọi máy**.

Quy tắc thực hành: mỗi cờ release có **chủ** và **ngày hết hạn**; tạo sẵn issue "xóa cờ X" ngay khi tạo cờ.

---

## 7. Database migration khi deploy: expand–contract

### 7.1. Vì sao đây là phần khó nhất

Mọi chiến lược không có downtime ở trên đều có một khoảng thời gian **v1 và v2 cùng chạy trên một database**. Code thì rollback được trong vài phút. Database thì không: dữ liệu đã ghi theo cấu trúc mới không tự quay về.

Giả sử bảng `seats` (M3) có cột `seat_code`, và bạn muốn đổi tên thành `code`. Cách ngây thơ: một migration `ALTER TABLE seats RENAME COLUMN seat_code TO code;` chạy cùng lần deploy v2.

```
Migration chạy xong (trước khi rolling update bắt đầu)
  ├─ 3 Pod v1 vẫn đang phục vụ, câu SQL của chúng có "seat_code"
  │    → ERROR: column "seat_code" does not exist   ← mọi request đụng tới ghế đều lỗi
  └─ Pod v2 đang khởi động...
Rollback code về v1?  → v1 vẫn tìm "seat_code" → vẫn lỗi. Rollback không cứu được.
```

### 7.2. Quy tắc vàng

> **Mỗi migration phải tương thích với cả phiên bản code đang chạy và phiên bản code sắp chạy.**

Và vì migration thường chạy **trước** khi code mới lên (bước riêng trong pipeline, hoặc Flyway chạy khi Pod mới đầu tiên khởi động), schema mới luôn phải chạy được với code **cũ**.

### 7.3. Expand–contract từng bước

Ý tưởng: **mở rộng** (expand) schema để cả cũ lẫn mới cùng sống, chuyển dữ liệu và code dần dần, rồi mới **thu hẹp** (contract) bỏ phần cũ. Còn gọi là "parallel change".

| Lần deploy | Migration (chạy trước) | Code mới | Code cũ còn chạy song song | Vì sao an toàn |
|---|---|---|---|---|
| **A — expand** | `ALTER TABLE seats ADD COLUMN code VARCHAR(3);` (cho phép NULL) | **v2**: ghi **cả hai** cột, vẫn **đọc** `seat_code` | v1: chỉ biết `seat_code` | v1 không biết cột mới, không sao; v2 đọc cột cũ vốn luôn đầy đủ |
| **Backfill** (sau khi 100% là v2) | Chép theo lô: `UPDATE seats SET code = seat_code WHERE code IS NULL AND id BETWEEN … AND …;` | | (không còn v1) | Phải chờ hết v1, vì v1 vẫn tạo dòng mới có `code` = NULL |
| **B** | `ALTER TABLE seats ALTER COLUMN code SET NOT NULL;` và `ALTER TABLE seats ALTER COLUMN seat_code DROP NOT NULL;` | **v3**: **đọc** `code`, vẫn ghi cả hai | v2: đọc `seat_code`, ghi cả hai | Cả hai đều ghi đủ hai cột, nên đọc cột nào cũng đúng |
| **C — contract (code)** | (không có) | **v4**: chỉ đọc/ghi `code` | v3: đọc `code`, ghi cả hai | `seat_code` đã cho phép NULL ở bước B, nên v4 thêm dòng mà bỏ trống `seat_code` không lỗi |
| **D — contract (schema)** | `ALTER TABLE seats DROP COLUMN seat_code;` | (không đổi) | v4 không dùng `seat_code` | Không còn code nào đọc cột cũ |

Chi tiết dễ sót:
- Bỏ dòng `seat_code DROP NOT NULL` ở bước B thì v4 ở bước C sẽ lỗi khi tạo ghế mới. Phải tự hỏi ở **mỗi** bước: "code cũ và code mới, mỗi bên **ghi** gì, **đọc** gì?".
- **Backfill theo lô** (vài nghìn dòng mỗi lần), không một câu `UPDATE` cho cả bảng: một câu lớn giữ khóa dòng lâu và tạo transaction khổng lồ ([G4.06](../gd4-backend/06-transaction.md)).
- **`SET NOT NULL` trên PostgreSQL** quét toàn bảng để kiểm tra, trong lúc giữ khóa chặn mọi đọc ghi. Bảng nhỏ thì không đáng lo; bảng lớn có kỹ thuật riêng (tạo ràng buộc `CHECK (code IS NOT NULL) NOT VALID`, rồi `VALIDATE CONSTRAINT`, sau đó `SET NOT NULL` không phải quét lại; xem tài liệu PostgreSQL về `ALTER TABLE`).
- Thêm cột cho phép NULL (hoặc có giá trị mặc định là hằng số) trên PostgreSQL 11 trở lên rất nhanh, không viết lại bảng.

### 7.4. Rollback được tới đâu?

| Đang ở bước | Rollback code một bước có an toàn? |
|---|---|
| Sau A, B, C | Có: schema lúc đó vẫn chứa mọi cột mà phiên bản trước cần |
| Sau D | **Không** về được v3 trở xuống (chúng cần `seat_code`) |

Vì vậy giữa C và D nên có một khoảng chờ (vài ngày, hoặc qua vài lần deploy) để chắc không cần quay lại. Đổi tên một cột mất **4–5 lần deploy**. Nghe tốn công, nhưng mỗi lần deploy đều nhỏ, an toàn, và rollback được. Ở M0–M3 khi chưa có người dùng thật, bạn có thể làm gộp; hãy ghi rõ trong PR "gộp vì chưa có production".

> ✅ **Tự kiểm tra 7:** Bạn cần thêm cột `holds.channel` (giá trị `WEB`, `MOBILE`) **bắt buộc có giá trị**. Vì sao không viết ngay `ADD COLUMN channel VARCHAR(10) NOT NULL` trong lần deploy v2?
> <details><summary>Đáp án</summary>Hai lý do. (1) Bảng đã có dòng cũ, chúng không có giá trị → lệnh lỗi (trừ khi có <code>DEFAULT</code>). (2) Kể cả có <code>DEFAULT 'WEB'</code>: trong lúc rolling update, v1 vẫn chạy và tạo hold mà không biết cột <code>channel</code> → mọi hold của v1 nhận <code>WEB</code>, kể cả từ app di động, dữ liệu sai âm thầm. Cách đúng: thêm cột cho phép NULL → v2 ghi giá trị → backfill dòng cũ (với giá trị suy ra được, hoặc một giá trị <code>UNKNOWN</code> đã thống nhất) → khi không còn v1, thêm <code>NOT NULL</code>.</details>

---

## 8. Có sự cố sau deploy: rollback, roll forward, hay tắt cờ?

### 8.1. Ba lựa chọn

| Lựa chọn | Tốc độ | Khi nào dùng |
|---|---|---|
| **Tắt feature flag** | Giây | Lỗi nằm trong phần có cờ bọc |
| **Rollback** (quay về bản trước) | Phút | Bản trước tương thích với schema và dữ liệu hiện tại |
| **Roll forward** (sửa nhanh, deploy bản mới) | Chục phút trở lên | Rollback không an toàn (migration đã thu hẹp, dữ liệu đã ghi theo định dạng mới) |

### 8.2. Cây quyết định

```
Có sự cố, người dùng bị ảnh hưởng?
 │
 ├─ Sự cố bắt đầu ngay sau một lần deploy, hoặc nằm ở phần vừa đổi?
 │    │
 │    ├─ Phần lỗi có cờ bọc?  ── có ──► TẮT CỜ. Xong, điều tra sau.
 │    │
 │    ├─ Bản trước chạy được với schema/dữ liệu hiện tại? ── có ──► ROLLBACK.
 │    │
 │    └─ Không ──► ROLL FORWARD: bản sửa nhỏ nhất có thể, vẫn qua CI.
 │                 Trong lúc chờ: giảm thiệt hại (tắt tính năng, chặn endpoint, hàng chờ).
 │
 └─ Không rõ có liên quan deploy?
      └─ Rollback vẫn rẻ và an toàn? → nghiêng về rollback để loại trừ, điều tra song song.
```

Nguyên tắc trong sự cố: **khôi phục dịch vụ trước, tìm nguyên nhân sau** ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)). Một thói quen tốt là đặt sẵn **hạn giờ**: "nếu sau 10–15 phút vẫn chưa hiểu nguyên nhân, rollback". Không nên để cả đội debug trên production trong khi khách vẫn lỗi.

### 8.3. Những thứ không rollback được

Rollback code **không** hoàn tác:
- Email, thông báo đã gửi cho khách (M6).
- Tiền đã trừ qua cổng thanh toán (M7–M8).
- Dữ liệu đã ghi theo định dạng mới mà bản cũ không đọc được.
- Message đã đẩy vào hàng đợi, đã được service khác xử lý.

Với các thay đổi đụng tới những thứ này, ưu tiên **feature flag + bật dần** và **idempotency** ([G4.12](../gd4-backend/12-idempotency-retry.md)), vì rollback sẽ không cứu bạn.

### 8.4. Rollback phải được diễn tập

Lần đầu bạn chạy rollback **không nên** là lúc đang có sự cố. Trên staging, định kỳ:

1. Deploy một bản, rồi rollback về bản trước. Đo mất bao lâu.
2. Kiểm tra image cũ **còn** trong registry (chính sách dọn image có thể đã xóa nó).
3. Ghi các bước vào runbook ([G7.05](../gd7-giam-sat/05-su-co-postmortem.md)).

Và đặt **đóng băng deploy (deploy freeze)**: không deploy trong khung giờ mở bán lớn, trừ bản sửa khẩn cấp đã được duyệt. Câu hỏi ở mục 1.1 ("19:45 có deploy không?") có câu trả lời mặc định là **không**, trừ khi lỗi nghiêm trọng hơn rủi ro của chính lần deploy đó (sai tổng tiền là nghiêm trọng; khi đó: deploy kiểu an toàn nhất có thể, và có sẵn người theo dõi).

### 8.5. Bảng so sánh tổng hợp

| Chiến lược | Downtime | Tài nguyên thêm | Hai phiên bản song song | Rollback | Phạm vi thiệt hại khi v2 lỗi | Độ phức tạp |
|---|---|---|---|---|---|---|
| Recreate | **Có** | Không | Không | Chậm, có downtime | 100% | Thấp |
| Rolling | Không | Ít (`maxSurge`) | **Có**, vài phút | Vài phút (rolling ngược) | Tăng dần tới 100% | Thấp |
| Blue-green | Không | **Gấp đôi** | Có (cùng DB; traffic chuyển một lần) | **Vài giây** | 100% sau khi chuyển | Trung bình |
| Canary | Không | Ít | **Có**, lâu (hàng chục phút) | Nhanh, có thể tự động | **Nhỏ** (vd. 5%) | Cao (cần định tuyến và số liệu) |
| Feature flag | Không áp dụng | Không | Hai đường code trong cùng bản | **Vài giây**, theo từng tính năng | Tùy % bật | Trung bình (nợ cờ) |

Các cột này kết hợp được với nhau: rolling update + feature flag là bộ đôi phổ biến nhất cho đội nhỏ; canary + feature flag cho hệ thống lớn.

---

## 9. Luyện tập

### Bài 1: Vẽ timeline (trên giấy)

TicketHub có **4** replica, mỗi Pod mất **40 giây** để Ready, `preStop` 10 giây, graceful shutdown tối đa 30 giây.

a) Với `maxSurge: 1`, `maxUnavailable: 0`: vẽ bảng như mục 3.2. Rolling update mất khoảng bao lâu (tới khi Pod v2 cuối cùng Ready)? Tối đa có bao nhiêu Pod cùng tồn tại?
b) Với `maxSurge: 2`, `maxUnavailable: 0`: thời gian và số Pod tối đa?
c) Với `maxSurge: 0`, `maxUnavailable: 1`: lúc ít nhất còn bao nhiêu Pod sẵn sàng? Nếu mỗi Pod chịu được 300 request/giây và tải là 1.000 request/giây, chuyện gì xảy ra?

### Bài 2: Chọn chiến lược

Với mỗi thay đổi, chọn chiến lược (có thể kết hợp) và nêu lý do trong 2–3 câu:

a) Sửa lỗi chính tả trong thông báo lỗi.
b) Thuật toán mới gợi ý ghế liền nhau ("tìm 4 ghế cạnh nhau tốt nhất").
c) Đổi cách tính giá vé (early bird).
d) Nâng Spring Boot lên phiên bản chính mới.
e) Đổi định dạng message gửi vào hàng đợi email (M6) từ `{"bookingId": ...}` sang `{"booking": {"id": ...}}`.

### Bài 3: Expand–contract

Ở M7, bảng `customers` có cột `full_name`. Yêu cầu mới: tách thành `first_name` và `last_name`. Viết kế hoạch các lần deploy theo mẫu bảng mục 7.3 (migration, code mới, code cũ chạy song song, vì sao an toàn). Chỉ rõ từ bước nào thì không rollback được nữa.

### Bài 4: Đọc số liệu canary

Hệ thống nhận 500 request/giây. Tỷ lệ lỗi bình thường 0,2%. Canary nhận 2% traffic trong 10 phút.

a) v2 nhận bao nhiêu request? Nếu v2 bình thường, kỳ vọng bao nhiêu lỗi?
b) v2 có 15 lỗi. Bạn có cho canary đi tiếp không? (Gợi ý: với trung bình 12, xác suất thấy từ 15 lỗi trở lên do ngẫu nhiên vào khoảng 23%.)
c) Đồng thời, tỷ lệ hold → booking của v2 là 31%, của v1 là 58%, không có lỗi 5xx nào khác thường. Kết luận?

### Bài 5: Code feature flag có kill switch và danh sách nội bộ

Mở rộng `PercentageFlag` ở mục 6.3 thành `FlagRule(String name, boolean killed, Set<String> allowlist, int percent)` và một lớp `FeatureFlags` giữ `Map<String, FlagRule>`, với luật:

1. `killed = true` → luôn **tắt**, kể cả với khách trong allowlist.
2. Khách trong `allowlist` → luôn **bật**.
3. Còn lại: theo phần trăm như mục 6.3.
4. Hỏi một cờ **không có trong cấu hình** → **tắt** (an toàn mặc định).
5. `percent` ngoài 0..100 → ném `IllegalArgumentException`.

Viết `main` tự kiểm tra với cờ `auto-waitlist-invite`, allowlist `{"staff-1"}`, 25%:

| Gọi | Mong đợi |
|---|---|
| `isEnabled("auto-waitlist-invite", "staff-1")` | `true` |
| `isEnabled("auto-waitlist-invite", "u4")` | `true` (xô 23 < 25, xem 6.3) |
| `isEnabled("auto-waitlist-invite", "u1")` | `false` (xô 88) |
| `isEnabled("khong-ton-tai", "u4")` | `false` |
| Cùng cờ nhưng `killed = true`, 100%: `isEnabled(..., "staff-1")` | `false` |
| `new FlagRule("x", false, Set.of(), 101)` | ném lỗi `percent phải trong 0..100: 101` |

### Bài 6: Quyết định trong sự cố

Với mỗi tình huống, chọn: tắt cờ, rollback, hay roll forward. Giải thích.

a) 10 phút sau deploy v2, tỷ lệ lỗi 5xx của endpoint xem sơ đồ ghế tăng từ 0,1% lên 8%. Lần deploy này chỉ có code, không có migration.
b) Sau deploy v4 ở bước C của mục 7.3 (đã chạy migration B), phát hiện v4 hiển thị sai mã ghế.
c) Sau deploy v5 có migration D (`DROP COLUMN seat_code`), phát hiện một báo cáo cũ vẫn đọc `seat_code` và lỗi.
d) Tính năng hàng chờ tự động mời (bọc cờ, đang bật 25%) gửi email mời **hai lần** cho một số khách.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** mỗi "vòng" tạo `maxSurge` Pod mới, chờ chúng Ready, rồi tắt bấy nhiêu Pod cũ. Đếm số vòng.
- **Bài 2:** hỏi: "nếu sai thì ai chịu, bao nhiêu người, có hoàn tác được không?". Mục (e) là về hai phiên bản song song nhưng không phải trên database.
- **Bài 3:** mỗi bước, viết ra mỗi phiên bản **ghi** cột nào và **đọc** cột nào.
- **Bài 4c:** lỗi nghiệp vụ không hiện ra ở 5xx.
- **Bài 6:** hỏi "bản trước có chạy được với schema hiện tại không?".

</details>

<details>
<summary>🔑 Lời giải Bài 1–2</summary>

**Bài 1.**

a) `maxSurge: 1`: mỗi vòng thay 1 Pod, 4 vòng × 40 giây ≈ **160 giây** tới khi Pod v2 cuối cùng Ready (Pod v1 cuối cùng tắt xong sau đó tối đa 40 giây nữa). Tối đa **5 Pod** tồn tại cùng lúc (4 sẵn sàng + 1 đang khởi động), chưa kể Pod đang trong quá trình tắt.

| Thời điểm | v1 sẵn sàng | v2 sẵn sàng | Đang khởi động |
|---|---|---|---|
| 0 | 4 | 0 | 1 |
| 40s | 3 | 1 | 1 |
| 80s | 2 | 2 | 1 |
| 120s | 1 | 3 | 1 |
| 160s | 0 | 4 | 0 |

b) `maxSurge: 2`: 2 vòng × 40 giây ≈ **80 giây**; tối đa **6 Pod**.

c) `maxSurge: 0`, `maxUnavailable: 1`: luôn có lúc chỉ còn **3 Pod** sẵn sàng. 3 × 300 = 900 < 1.000 request/giây → quá tải trong lúc deploy: độ trễ tăng, có thể lỗi. Bài học: `maxUnavailable` phải tính theo **tải đỉnh**, không phải tải trung bình. Đây thêm một lý do cho deploy freeze giờ mở bán.

**Bài 2.**
- a) **Rolling update.** Rủi ro thấp, không đổi dữ liệu; không đáng tốn công canary.
- b) **Feature flag + bật dần theo khách** (5% → 25% → 100%), đo tỷ lệ chọn ghế gợi ý và tỷ lệ đặt vé. Code lên bằng rolling. Lỗi thì tắt cờ trong vài giây.
- c) **Feature flag** + kiểm tra kỹ trên staging. Vì đụng tới **tiền** (không hoàn tác được bằng rollback), cân nhắc chạy "song song im lặng" (shadow): tính giá theo cả hai cách, chỉ áp dụng cách cũ, ghi lại chênh lệch để so; khi khớp kỳ vọng mới bật thật.
- d) **Canary** nếu có traffic đủ lớn, nếu không thì rolling + theo dõi sát. Không bọc cờ được (thay đổi toàn bộ khung), nên chiến lược deploy phải gánh việc giới hạn thiệt hại.
- e) Đây là bài toán **hai phiên bản song song trên hàng đợi**: trong lúc rolling, producer v2 gửi định dạng mới, consumer v1 chưa hiểu. Dùng expand–contract cho message: (1) deploy consumer hiểu **cả hai** định dạng; (2) deploy producer gửi định dạng mới; (3) khi hàng đợi không còn message cũ, bỏ phần đọc định dạng cũ.

</details>

<details>
<summary>🔑 Lời giải Bài 3–4</summary>

**Bài 3.**

| Lần deploy | Migration | Code mới | Code cũ chạy song song | Vì sao an toàn |
|---|---|---|---|---|
| A — expand | Thêm `first_name`, `last_name` cho phép NULL | v2: ghi cả `full_name` lẫn hai cột mới (tách tên theo quy tắc đã thống nhất), đọc `full_name` | v1: chỉ biết `full_name` | v1 không biết cột mới; v2 đọc cột cũ luôn đủ |
| Backfill | Tách `full_name` cho các dòng cũ, theo lô | | (không còn v1) | Chờ hết v1 vì v1 tạo dòng mới thiếu hai cột |
| B | `first_name`, `last_name` `SET NOT NULL` (nếu yêu cầu); `full_name` `DROP NOT NULL` | v3: đọc hai cột mới, vẫn ghi cả ba | v2: đọc `full_name`, ghi cả ba | Cả hai ghi đủ ba cột |
| C — contract code | | v4: chỉ dùng hai cột mới | v3 | `full_name` đã cho phép NULL |
| D — contract schema | `DROP COLUMN full_name` | | v4 | Không ai đọc `full_name` |

Sau D không rollback được về v3 trở xuống. Lưu ý riêng của bài này: tách họ tên **không** đảo ngược hoàn hảo (tên người Việt có nhiều phần; "Nguyễn Thị Minh Khai" tách thế nào?). Hãy thống nhất quy tắc tách và ghi vào PR; đây là quyết định nghiệp vụ chứ không chỉ kỹ thuật.

**Bài 4.**
a) 500 × 2% = 10 request/giây × 600 giây = **6.000 request**. Kỳ vọng 6.000 × 0,2% = **12 lỗi**.
b) 15 lỗi, trong khi khoảng 23% khả năng thấy từ 15 lỗi trở lên chỉ do ngẫu nhiên → **chưa có bằng chứng** v2 tệ hơn về lỗi kỹ thuật. Có thể đi tiếp (nếu các chỉ số khác ổn), hoặc chờ thêm để có nhiều dữ liệu hơn.
c) Tỷ lệ hold → booking giảm gần một nửa là tín hiệu **rất mạnh** về lỗi nghiệp vụ (ví dụ trang xác nhận hỏng, nút thanh toán không hoạt động), dù không có lỗi 5xx nào. **Dừng canary, đưa về 0%.** Đây là lý do phải đưa chỉ số nghiệp vụ vào phân tích canary (mục 5.4).

</details>

<details>
<summary>🔑 Lời giải Bài 5</summary>

```java
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;

public class FlagRules {

  /** Luật của một cờ: tắt khẩn cấp, danh sách bật sẵn, phần trăm còn lại. */
  record FlagRule(String name, boolean killed, Set<String> allowlist, int percent) {

    FlagRule {
      if (percent < 0 || percent > 100) {
        throw new IllegalArgumentException("percent phải trong 0..100: " + percent);
      }
      allowlist = Set.copyOf(allowlist);
    }

    int bucket(String customerId) {
      var crc = new CRC32();
      crc.update((name + ":" + customerId).getBytes(StandardCharsets.UTF_8));
      return (int) (crc.getValue() % 100);
    }

    boolean isEnabledFor(String customerId) {
      if (killed) {
        return false; // kill switch thắng mọi luật khác
      }
      if (allowlist.contains(customerId)) {
        return true; // nhân viên nội bộ, khách thử nghiệm
      }
      return bucket(customerId) < percent;
    }
  }

  static final class FeatureFlags {
    private final Map<String, FlagRule> rules;

    FeatureFlags(Map<String, FlagRule> rules) {
      this.rules = Map.copyOf(rules);
    }

    /** Cờ không có trong cấu hình thì coi như TẮT (an toàn mặc định). */
    boolean isEnabled(String flag, String customerId) {
      FlagRule rule = rules.get(flag);
      return rule != null && rule.isEnabledFor(customerId);
    }
  }

  public static void main(String[] args) {
    var invite = new FlagRule("auto-waitlist-invite", false, Set.of("staff-1"), 25);
    var flags = new FeatureFlags(Map.of(invite.name(), invite));

    System.out.println(flags.isEnabled("auto-waitlist-invite", "staff-1")); // true (allowlist)
    System.out.println(flags.isEnabled("auto-waitlist-invite", "u4"));      // xô 23 < 25 → true
    System.out.println(flags.isEnabled("auto-waitlist-invite", "u1"));      // xô 88 → false
    System.out.println(flags.isEnabled("khong-ton-tai", "u4"));             // false

    var killed = new FlagRule("auto-waitlist-invite", true, Set.of("staff-1"), 100);
    var flags2 = new FeatureFlags(Map.of(killed.name(), killed));
    System.out.println(flags2.isEnabled("auto-waitlist-invite", "staff-1")); // false (kill switch)

    try {
      new FlagRule("x", false, Set.of(), 101);
    } catch (IllegalArgumentException e) {
      System.out.println("Lỗi: " + e.getMessage());
    }
  }
}
```

Kết quả khi chạy:

```
true
true
false
false
false
Lỗi: percent phải trong 0..100: 101
```

Vài điểm đáng chú ý:
- **Thứ tự luật** là một quyết định thiết kế: kill switch phải đứng **đầu**, vì lúc sự cố bạn muốn một công tắc tắt **tất cả**, không có ngoại lệ.
- `Set.copyOf` trong compact constructor: record giữ một bản sao bất biến, người gọi sửa set gốc sau đó cũng không ảnh hưởng ([G0.03](../gd0-nen-tang/03-value-object-entity.md)).
- "Không có cờ thì tắt": gõ sai tên cờ sẽ làm tính năng **không bật**, thay vì bật nhầm cho mọi người. Đổi lại, lỗi gõ tên khó phát hiện; nên khai báo tên cờ thành hằng số hoặc enum.

</details>

<details>
<summary>🔑 Lời giải Bài 6</summary>

- a) **Rollback.** Lỗi bắt đầu ngay sau deploy, đúng phần vừa đổi, không có migration nên bản trước chắc chắn tương thích. Rollback trước, điều tra sau.
- b) **Rollback về v3** được: schema sau bước B vẫn có cả `seat_code` lẫn `code`, và v3 ghi cả hai, đọc `code`. Đây chính là lợi ích của việc chia nhỏ expand–contract.
- c) **Roll forward.** Cột đã bị xóa; rollback code không mang cột trở lại. Sửa báo cáo để đọc `code` và deploy. (Bài học cho lần sau: trước bước D, tìm **mọi** nơi đọc cột cũ, kể cả truy vấn báo cáo, script, công cụ BI, không chỉ code của app.)
- d) **Tắt cờ** ngay (vài giây), không cần deploy. Rồi tìm lỗi (thường là thiếu idempotency khi xử lý message lặp lại, [G4.12](../gd4-backend/12-idempotency-retry.md)), sửa, test, bật lại từ 5%. Email đã gửi hai lần thì không thu hồi được: cân nhắc gửi thư xin lỗi, và ghi vào postmortem.

</details>

---

## 10. Áp dụng vào TicketHub

### 10.1. M5: deploy staging không gián đoạn

Đầu ra GĐ6: mỗi lần merge vào `main` là staging tự cập nhật. Quyết định cho M5:

| Quyết định | Gợi ý | Lý do / phương án khác |
|---|---|---|
| Chiến lược | **Rolling update** (ECS: `minimumHealthyPercent: 100`, `maximumPercent: 200`; hoặc Kubernetes `maxSurge: 1`, `maxUnavailable: 0`) | Blue-green: gấp đôi tiền, lợi ích nhỏ ở staging. Canary: staging không đủ traffic để có ý nghĩa (mục 5.5) |
| Tự dừng khi bản mới hỏng | ECS deployment circuit breaker có `rollback`; hoặc readiness + `maxUnavailable: 0` | Bản không khởi động được thì không bao giờ nhận traffic |
| Tắt êm | `preStop` / deregistration delay + Spring Boot graceful shutdown; tổng thời gian < grace period | Mục 3.3 |
| Migration | Chạy bằng bước riêng trong pipeline **trước** khi deploy code; mọi migration theo expand–contract | Mục 7 |
| Rollback | Deploy lại image SHA trước đó; **có runbook và đã diễn tập** | Mục 8.4 |

**Danh sách test cho PR M5** (chạy trên staging, ghi kết quả vào PR):

| # | Kiểm tra | Cách làm | Mong đợi |
|---|---|---|---|
| 1 | Deploy không rơi request | Chạy một vòng lặp gọi `/actuator/health` (hoặc một endpoint đọc) liên tục bằng `curl` trong lúc deploy, đếm mã khác 200 | 0 request lỗi |
| 2 | Bản hỏng không nhận traffic | Deploy một image cố tình không khởi động được (thiếu biến môi trường) | Bản cũ vẫn phục vụ; deploy dừng/rollback |
| 3 | Rollback hoạt động | Deploy bản mới rồi rollback về SHA trước | Xong trong thời gian ghi trong runbook |
| 4 | Migration tương thích ngược | Chạy migration mới, rồi chạy test của **bản code trước** trên schema mới | Test xanh |

Test số 4 có thể tự động trong CI: checkout commit trước, chạy test tích hợp ([G5.03](../gd5-kiem-thu/03-integration-test.md)) với schema đã áp migration mới.

### 10.2. M6: feature flag cho hàng chờ tự động mời

Tính năng "khách đứng đầu hàng chờ được tự động giữ ghế" (glossary: Waitlist) thay đổi luồng nghiệp vụ và gửi email. Đề xuất:

- Bọc bằng cờ `auto-waitlist-invite`, mặc định **tắt**.
- Bật cho allowlist nội bộ trước, rồi 5% → 25% → 100% khách, theo dõi tỷ lệ chấp nhận lời mời và số email gửi.
- Kill switch riêng cho việc gửi email, đổi được trong vài giây (bảng DB hoặc dịch vụ cờ, không phải ConfigMap).
- Tạo sẵn issue "xóa cờ `auto-waitlist-invite`" với hạn 2 tuần sau khi bật 100%.

### 10.3. M9 (tùy chọn): canary tự động

Nếu đã chạy TicketHub trên `kind` ([G6.05](05-kubernetes-terraform.md)): dùng Argo Rollouts với bước 10% → 50% → 100%, phân tích tỷ lệ lỗi từ Prometheus (M6), tự hủy khi vượt ngưỡng SLO. Dùng k6 ([G5.04](../gd5-kiem-thu/04-e2e-contract-load.md)) tạo traffic giả đủ lớn để canary có ý nghĩa, rồi cố ý deploy một bản lỗi và quay video/ghi lại cảnh nó tự rollback: một mục rất đẹp cho portfolio và cho bài postmortem của M9.

### 10.4. Ghi chú cho ADR

```markdown
# ADR-000X: Chiến lược deploy cho TicketHub

## Bối cảnh
Staging (M5) cập nhật tự động khi merge main. Tải mục tiêu khi mở bán ~1.000 req/s (NFR M1).

## Quyết định
Rolling update (maxSurge 1, maxUnavailable 0) + graceful shutdown.
Migration chạy trước deploy, bắt buộc expand–contract; test tương thích ngược trong CI.
Tính năng rủi ro cao (giá, hàng chờ, thanh toán) bọc feature flag, bật dần theo khách.
Deploy freeze trong khung giờ mở bán đã công bố.

## Phương án đã cân nhắc
Blue-green (rollback tức thì nhưng gấp đôi chi phí; không giảm phạm vi thiệt hại).
Canary (cần định tuyến có trọng số và đủ traffic; để dành cho M9).

## Hệ quả
+ Không downtime, chi phí thấp
- Luôn có khoảng hai phiên bản song song → kỷ luật tương thích API và schema
- Đổi tên/xóa cột mất nhiều lần deploy
```

---

## 11. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Migration xóa/đổi tên cột cùng lần deploy code mới | Bản cũ đang chạy lỗi ngay; rollback cũng không cứu | Expand → chuyển code → contract ở các lần deploy sau |
| Nghĩ blue-green miễn bài toán tương thích schema | Blue và green dùng chung DB; migration chạy khi blue còn phục vụ | Vẫn expand–contract |
| Tắt Pod/instance cũ khi đang xử lý request | Rơi request mỗi lần deploy | Readiness + preStop/deregistration delay + graceful shutdown |
| `maxUnavailable` tính theo tải trung bình | Giờ cao điểm thiếu năng lực trong lúc deploy | Tính theo tải đỉnh; deploy freeze giờ mở bán |
| Canary mà không ai xem số liệu, hoặc chỉ xem 5xx | Lỗi nghiệp vụ lọt qua | Phân tích tự động, có chỉ số nghiệp vụ |
| Kết luận canary từ vài trăm request | Mẫu quá nhỏ, nhiễu ngẫu nhiên | Tính kỳ vọng; tăng tỷ lệ hoặc thời gian |
| Chia canary ngẫu nhiên theo request cho luồng nhiều bước | Một khách nhảy qua lại giữa hai phiên bản | Chia theo khách (cookie/hash) |
| Bật flag bằng `Math.random()` | Khách lúc bật lúc tắt | Băm (tên cờ + mã khách) vào xô |
| Kill switch phải deploy mới đổi được | Mất nhiều phút lúc cần vài giây | Nguồn cấu hình đổi được lúc chạy |
| Cờ không bao giờ được xóa; tái sử dụng tên cờ cũ | Nợ kỹ thuật; có thể kích hoạt code chết (Knight Capital) | Mỗi cờ có chủ và hạn; xóa cờ và code chết |
| Chưa từng thử rollback; registry đã xóa image cũ | Lần đầu rollback là giữa sự cố, và thất bại | Diễn tập định kỳ; giữ image của N bản gần nhất |
| Deploy ngay trước giờ mở bán vì "chỉ là sửa nhỏ" | Rủi ro của chính lần deploy | Deploy freeze; ngoại lệ phải được duyệt và có người theo dõi |

---

## 12. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> So sánh rolling update, blue-green và canary.</summary>

Rolling thay dần từng instance: không downtime, ít tài nguyên thêm, nhưng có vài phút hai phiên bản song song và rollback cũng là một rolling ngược. Blue-green dựng cả môi trường mới rồi chuyển traffic một lần: rollback tức thì, kiểm tra được trước khi chuyển, nhưng gấp đôi tài nguyên và chuyển 100% một lúc nên không giới hạn thiệt hại. Canary cho một phần nhỏ traffic tới bản mới, so chỉ số với bản cũ rồi tăng dần: giới hạn thiệt hại tốt nhất, nhưng cần định tuyến theo trọng số, observability tốt và đủ traffic. Cả ba đều cần tương thích schema giữa hai phiên bản vì dùng chung database.

</details>

<details>
<summary><b>Q2.</b> Làm sao đổi tên một cột trong database mà không downtime?</summary>

Expand–contract qua nhiều lần deploy: (1) thêm cột mới cho phép NULL, code ghi cả hai cột và đọc cột cũ; (2) khi không còn bản cũ, backfill dữ liệu theo lô; (3) code đọc cột mới, vẫn ghi cả hai; thêm ràng buộc cho cột mới, bỏ ràng buộc NOT NULL của cột cũ; (4) code chỉ dùng cột mới; (5) xóa cột cũ. Mỗi migration phải tương thích với cả bản code đang chạy lẫn bản sắp chạy. Rollback code an toàn cho tới trước bước xóa cột.

</details>

<details>
<summary><b>Q3.</b> Feature flag khác chiến lược deploy thế nào? Rủi ro của feature flag là gì?</summary>

Chiến lược deploy quyết định **code** lên máy chủ thế nào; feature flag quyết định **tính năng** bật cho ai, tách deploy khỏi release. Flag cho phép tắt một tính năng trong vài giây không cần deploy, bật dần theo khách, merge code chưa xong vào main (trunk-based). Rủi ro: số đường đi của code tăng (phải test cả hai nhánh), nợ cờ nếu không xóa, cấu hình cờ sai cũng là một sự cố (Knight Capital 2012), và cờ cấu hình lúc chạy cần được bảo vệ, kiểm toán như code.

</details>

<details>
<summary><b>Q4.</b> Khi nào rollback, khi nào roll forward?</summary>

Rollback khi sự cố gắn với lần deploy và bản trước tương thích với schema, dữ liệu hiện tại: nhanh, đã biết chạy được. Roll forward khi rollback không an toàn (migration đã xóa cột, dữ liệu đã ghi theo định dạng mới) hoặc bản sửa rất nhỏ và pipeline nhanh. Nếu tính năng có cờ, tắt cờ là nhanh nhất. Nguyên tắc: khôi phục dịch vụ trước, điều tra sau; đặt hạn giờ cho việc debug trên production. Và nhớ những thứ không rollback được: email đã gửi, tiền đã trừ, message đã xử lý.

</details>

<details>
<summary><b>Q5.</b> Canary 1% trong 5 phút không thấy lỗi. Có đủ để lên 100% không?</summary>

Tùy lượng traffic. Phải tính số request thực tế tới canary và số lỗi kỳ vọng. Ví dụ 200 req/s × 1% × 300 s = 600 request; với tỷ lệ lỗi nền 0,1% thì kỳ vọng chỉ 0,6 lỗi, nên "không thấy lỗi" hầu như không chứng minh gì, chỉ loại trừ được lỗi rất nặng. Cần tăng tỷ lệ hoặc thời gian, so với bản cũ cùng thời điểm, và đưa cả chỉ số nghiệp vụ vào. Tốt nhất là phân tích tự động với ngưỡng lấy từ SLO.

</details>

---

## 13. Ôn tập

### 13.1. Tóm tắt (đọc lại sau 1 ngày)

- Hai nỗi sợ khi deploy: **downtime** và **bản mới lỗi ảnh hưởng mọi người**. Mỗi chiến lược trả lời chúng với giá khác nhau.
- Recreate: đơn giản, có downtime. Rolling: không downtime, có vài phút hai phiên bản song song. Blue-green: rollback vài giây, gấp đôi tài nguyên, chuyển 100% một lần. Canary: giới hạn thiệt hại, cần định tuyến, số liệu và đủ traffic.
- Tắt êm = loại khỏi load balancer + chờ cập nhật (preStop) + graceful shutdown, tổng < grace period.
- Canary phải đủ mẫu: tính kỳ vọng số lỗi; thêm chỉ số nghiệp vụ; so với bản cũ cùng thời điểm.
- Feature flag tách deploy khỏi release; bật theo phần trăm bằng băm (tên cờ + mã khách); kill switch đổi được trong vài giây; xóa cờ khi xong.
- Migration: mỗi bước tương thích với cả code cũ và mới → expand–contract. Rollback an toàn tới trước bước xóa.
- Sự cố: tắt cờ (giây) → rollback (phút) → roll forward. Khôi phục trước, điều tra sau. Diễn tập rollback; deploy freeze giờ mở bán.

### 13.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Chiến lược nào không bao giờ có hai phiên bản song song? | Recreate |
| `maxSurge: 1`, `maxUnavailable: 0` nghĩa là? | Thêm tối đa 1 Pod; không bao giờ dưới số replica sẵn sàng |
| Điểm yếu lớn nhất của blue-green? | Gấp đôi tài nguyên; chuyển 100% một lần; DB dùng chung |
| Vì sao canary trên staging gần như vô nghĩa? | Quá ít traffic, không đủ mẫu để kết luận |
| Deploy khác release thế nào? | Deploy: code lên máy chủ. Release: tính năng bật cho khách |
| Vì sao băm cả tên cờ khi bật theo %? | Để không phải cùng một nhóm khách thử mọi tính năng |
| Quy tắc vàng của migration khi deploy? | Tương thích với cả code đang chạy và code sắp chạy |
| Sau bước nào của expand–contract thì không rollback được? | Sau khi xóa cột cũ (contract schema) |
| Ba thứ rollback không hoàn tác được? | Email đã gửi, tiền đã trừ, dữ liệu/message đã ghi theo định dạng mới |

### 13.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người bạn: **"Vì sao đổi tên một cột trong database của TicketHub lại cần tới bốn, năm lần deploy, trong khi gõ lệnh đổi tên chỉ mất một giây?"** Nếu bạn nói được ý "lúc deploy luôn có cả bản cũ lẫn bản mới cùng chạy, và rollback code không mang cột cũ trở lại", là bạn đã hiểu phần khó nhất của bài.

### 13.4. Luyện thêm

- Làm lại Bài 3 với một thay đổi khác: tách bảng `bookings` thành `bookings` và `booking_items`.
- Đọc một postmortem công khai có liên quan tới deploy hoặc cấu hình (nhiều công ty đăng trên blog kỹ thuật của họ), và chỉ ra chiến lược nào ở bài này có thể đã giảm thiệt hại.

## Đọc thêm

- Martin Fowler, martinfowler.com: "BlueGreenDeployment", "CanaryRelease", "ParallelChange" (expand–contract), và bài "Feature Toggles (aka Feature Flags)" của Pete Hodgson.
- *Site Reliability Engineering* (Google, O'Reilly), chương 8 "Release Engineering"; *The Site Reliability Workbook*, chương "Canarying Releases".
- *Continuous Delivery* (Jez Humble, David Farley), Addison-Wesley: phần về chiến lược triển khai và quản lý database.
- *Refactoring Databases* (Scott Ambler, Pramod Sadalage): danh mục các thay đổi schema theo kiểu chuyển tiếp.
- Tài liệu Kubernetes: "Deployments" (rolling update, `maxSurge`, `maxUnavailable`, `progressDeadlineSeconds`, rollback).
- Tài liệu Amazon ECS: "Deployment circuit breaker" và các kiểu deploy (rolling, blue/green).
- Argo Rollouts (argoproj.github.io/rollouts): canary, phân tích tự động.
- SEC, "In the Matter of Knight Capital Americas LLC" (2013): báo cáo chính thức về sự cố 01/08/2012.
- Tài liệu PostgreSQL: `ALTER TABLE` (ghi chú về khóa và `NOT VALID`).
