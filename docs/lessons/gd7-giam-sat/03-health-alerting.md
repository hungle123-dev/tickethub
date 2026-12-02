# G7.03 — Health check và alerting

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M6) |
| **Thời lượng** | Đọc 60–75 phút · Luyện tập 1–1,5 giờ · Áp dụng M6: 1–2 buổi |
| **Cần biết trước** | [G7.02 Metrics](02-metrics-tracing.md) (RED, USE, PromQL) · [G6.01 Docker](../gd6-devops/01-docker.md) · [G6.05 Kubernetes](../gd6-devops/05-kubernetes-terraform.md) (Pod, Service) |
| **Dùng cho** | **M6** probe cho API và worker, 3–5 cảnh báo có runbook · [G7.04](04-slo.md) cảnh báo theo burn rate · [G7.05](05-su-co-postmortem.md) runbook |
| **Roadmap** | GĐ7 — Health check, readiness/liveness probe; alerting hợp lý (tránh alert fatigue) |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Phân biệt** liveness, readiness và startup probe: mỗi loại trả lời câu hỏi gì, ai đọc, thất bại thì chuyện gì xảy ra.
2. **Dự đoán** hành vi của hệ thống trong các kịch bản hỏng (DB sập, deadlock, khởi động chậm, đang tắt) và chọn probe nào nên đỏ.
3. **Giải thích** vì sao liveness kiểm tra DB có thể biến 40 giây DB gián đoạn thành nhiều phút sập toàn bộ.
4. **Thiết kế** cảnh báo theo **triệu chứng** thay vì nguyên nhân, và phân loại page / ticket / chỉ dashboard.
5. **Mô phỏng** vòng đời một cảnh báo Prometheus (inactive → pending → firing) và đường đi qua Alertmanager.
6. **Nhận ra** và **sửa** alert fatigue bằng các kỹ thuật cụ thể.

## Bản đồ bài học

```
 1. Bài toán ──► 2. Health check là gì ──► 3. Liveness / readiness / startup
                                                     │
 6. Kiểm tra từ bên ngoài ◄── 5. Trong thực tế ◄── 4. Kịch bản hỏng
       │
       ▼
 7. Cảnh báo cái gì ──► 8. Một cảnh báo chạy thế nào ──► 9. Mức độ & nội dung
                                                              │
 14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Áp dụng M6 ◄── 11. Luyện tập ◄── 10. Alert fatigue
```

---

## 1. Bài toán: hai đêm tồi tệ

### 1.1. Đêm thứ nhất: "kiểm tra sức khỏe" làm sập hệ thống

TicketHub M6 chạy 3 instance API trên Kubernetes. Một bạn trong nhóm viết health check rất "cẩn thận": endpoint `/health` kiểm tra **mọi thứ**: Postgres, Redis, RabbitMQ, dịch vụ email. Kubernetes được cấu hình gọi endpoint đó làm **liveness probe**: nếu không khỏe thì **khởi động lại** instance.

20:00 Rock Night mở bán. 20:03, Postgres chuyển sang bản dự phòng (failover), mất **40 giây** để bản mới nhận kết nối. Chuyện gì xảy ra?

| Thời điểm | Sự kiện |
|---|---|
| 20:03:00 | Postgres bắt đầu failover. Cả 3 instance API kiểm tra DB thất bại |
| 20:03:30 | Sau 3 lần kiểm tra liên tiếp thất bại (mỗi 10 giây), Kubernetes **khởi động lại cả 3 instance** |
| 20:03:40 | Postgres sẵn sàng. Nhưng không còn instance nào chạy: cả 3 đang khởi động JVM |
| 20:04:05 | Các instance khởi động xong, cùng lúc mở kết nối DB, cache trống, hàng nghìn khách đang bấm F5 dồn vào |

DB chỉ gián đoạn 40 giây, nhưng **API sập gần 70 giây**, và sau đó còn chậm thêm một lúc vì cache nguội. Nếu tệ hơn, lúc khởi động lại cũng kiểm tra DB và thất bại, Kubernetes sẽ chờ lâu dần giữa các lần thử (trạng thái `CrashLoopBackOff`), và sự cố kéo dài hàng phút.

Khởi động lại API **không sửa được** DB. Health check đã biến một sự cố nhỏ ở một chỗ thành sự cố lớn ở mọi chỗ.

### 1.2. Đêm thứ hai: 50 cảnh báo, không ai đọc

Nhóm rút kinh nghiệm, thêm thật nhiều cảnh báo: CPU > 80%, heap > 70%, một Pod khởi động lại, ổ đĩa > 75%, độ trễ > 200 ms... Mỗi cảnh báo gửi vào nhóm chat và gọi điện người trực.

Tuần đầu, người trực nhận **khoảng 50 cảnh báo mỗi ngày**. Kiểm tra từng cái thì 48 cái là "không có gì": CPU cao vì GC, một Pod khởi động lại nhưng khách không ai bị ảnh hưởng. Tuần thứ hai, mọi người tắt thông báo nhóm chat. Tuần thứ ba, khi lỗi thanh toán thật xảy ra và cảnh báo vang lên, nó nằm lẫn giữa 30 cảnh báo khác và **không ai mở ra xem trong 40 phút**.

### 1.3. Ý tưởng then chốt

Cả hai đêm có chung một gốc: **hỏi sai câu hỏi**.

- Health check phải hỏi **đúng câu cho đúng người nghe**. "Tiến trình này có cần khởi động lại không?" khác hẳn "có nên gửi traffic cho tiến trình này không?".
- Cảnh báo phải hỏi **"khách có đang bị ảnh hưởng không?"**, không phải "có con số nào bất thường không?".

---

## 2. Health check là gì

### 2.1. Ví dụ đời thường: hai câu hỏi của trưởng ca

Trưởng ca của một quầy bán vé ở rạp phim có hai câu hỏi khác nhau về mỗi nhân viên:

1. **"Bạn ấy có còn tỉnh táo không?"** Nếu một nhân viên ngất xỉu, phải đưa đi cấp cứu và thay người. Nhưng nếu nhân viên vẫn tỉnh, chỉ là **máy in vé của quầy bị kẹt**, đưa nhân viên đi cấp cứu là vô lý.
2. **"Quầy của bạn ấy có nhận khách được không?"** Máy in kẹt, nhân viên đang đếm tiền giao ca, hay vừa mới đến chưa mở máy: tạm **không xếp khách vào quầy đó**, nhưng không cần thay người.

Hệ thống phần mềm cũng có hai câu hỏi đó, và người nghe khác nhau.

### 2.2. Định nghĩa

**Health check** là một endpoint (thường là HTTP `GET`) mà ứng dụng tự trả lời về tình trạng của chính nó. Quy ước phổ biến: **HTTP 200** là khỏe, **HTTP 503** (Service Unavailable) là không khỏe. Thân phản hồi có thể chứa chi tiết, ví dụ `{"status":"UP"}`.

Ai gọi health check?

| Người gọi | Hỏi để làm gì | Hành động khi "không khỏe" |
|---|---|---|
| Kubernetes (liveness probe) | Có cần khởi động lại container? | Khởi động lại container |
| Kubernetes (readiness probe), load balancer | Có nên gửi traffic tới instance này? | Tạm rút khỏi danh sách nhận traffic |
| Docker Compose (`healthcheck`) | Container đã sẵn sàng để service khác phụ thuộc vào chưa? | Đánh dấu `unhealthy`; service phụ thuộc chờ |
| Người vận hành, dashboard | Thành phần nào đang hỏng? | Con người quyết định |

---

## 3. Liveness, readiness, startup

### 3.1. Ba câu hỏi

| Probe | Câu hỏi | Thất bại thì (Kubernetes) |
|---|---|---|
| **Liveness** | "Tiến trình này có bị **hỏng không tự hồi phục được** không?" (treo, deadlock, rơi vào trạng thái lỗi vĩnh viễn) | **Khởi động lại** container |
| **Readiness** | "Ngay lúc này, có nên gửi request cho nó không?" | **Rút khỏi** danh sách endpoint của Service; không khởi động lại. Khỏe lại thì tự được thêm vào |
| **Startup** | "Đã khởi động xong chưa?" | Trong lúc startup probe chưa thành công, Kubernetes **tạm không chạy** liveness và readiness. Quá số lần cho phép thì khởi động lại |

Câu then chốt để nhớ: **liveness đỏ = "giết tôi đi, khởi động lại sẽ khỏi"**. Chỉ được đỏ khi điều đó **đúng**.

### 3.2. Bên trong: Kubernetes chạy probe thế nào

Kubelet (tiến trình của Kubernetes trên mỗi máy) gọi probe theo chu kỳ. Các tham số và giá trị mặc định:

| Tham số | Ý nghĩa | Mặc định |
|---|---|---|
| `initialDelaySeconds` | Chờ bao lâu sau khi container chạy mới bắt đầu probe | 0 |
| `periodSeconds` | Bao lâu probe một lần | 10 |
| `timeoutSeconds` | Chờ trả lời tối đa bao lâu (quá là tính thất bại) | 1 |
| `failureThreshold` | Bao nhiêu lần thất bại **liên tiếp** mới coi là hỏng | 3 |
| `successThreshold` | Bao nhiêu lần thành công liên tiếp mới coi là khỏe lại | 1 |

Từng bước, với liveness mặc định, khi API bị **deadlock** lúc t = 0:

| t (giây) | Probe | Kết quả | Đếm thất bại liên tiếp | Kubernetes làm gì |
|---|---|---|---|---|
| 5 | liveness | timeout sau 1 s | 1 | chờ |
| 15 | liveness | timeout | 2 | chờ |
| 25 | liveness | timeout | 3 = ngưỡng | **khởi động lại** container |

Mất khoảng **30 giây** để phát hiện và xử lý. Muốn nhanh hơn thì giảm `periodSeconds`, nhưng probe dày hơn thì tốn tài nguyên hơn và dễ "báo nhầm" khi instance chỉ chậm thoáng qua (ví dụ một lần GC dài). Đây là đánh đổi bạn phải chọn.

### 3.3. Readiness cũng dùng khi tắt máy

Khi Kubernetes muốn dừng một Pod (deploy phiên bản mới, thu nhỏ quy mô), ứng dụng nhận tín hiệu SIGTERM. Một ứng dụng lịch sự sẽ: (1) chuyển readiness sang **đỏ** để không nhận request mới, (2) xử lý nốt các request đang dở, (3) rồi mới thoát. Đây là **graceful shutdown** ([G6.06](../gd6-devops/06-chien-luoc-deploy.md)). Không làm vậy thì mỗi lần deploy, vài khách đang xác nhận booking sẽ nhận lỗi kết nối.

### 3.4. Chạy thử: một health server tí hon

Để thấy rõ liveness và readiness độc lập nhau, mình viết một server chỉ dùng JDK (`com.sun.net.httpserver.HttpServer`), với liveness **không** hỏi DB, còn readiness phụ thuộc ba cờ: đã khởi động xong, DB kết nối được, chưa bắt đầu tắt. Chạy qua 5 bước:

```
vừa khởi động    live=200 ready=503
khởi động xong   live=200 ready=200
DB mất kết nối   live=200 ready=503
DB trở lại       live=200 ready=200
bắt đầu tắt      live=200 ready=503
```

Liveness luôn 200: tiến trình vẫn ổn, khởi động lại không giúp gì. Readiness đỏ khi instance **tạm thời** không phục vụ tốt được. Mã đầy đủ ở Bài 4, mục 11.

---

## 4. Các kịch bản hỏng

Đây là phần quan trọng nhất của nửa đầu bài. Với mỗi kịch bản, hỏi: **khởi động lại có sửa được không?** (liveness) và **instance này có phục vụ được request không?** (readiness).

| Kịch bản | Khởi động lại có sửa được? | Liveness | Readiness | Giải thích |
|---|---|---|---|---|
| Deadlock: mọi thread xử lý request bị kẹt | **Có** | 🔴 | 🔴 (probe cũng không trả lời được) | Đúng trường hợp liveness sinh ra để xử lý |
| JVM hết bộ nhớ, `OutOfMemoryError` liên tục | **Có** (tạm thời) | 🔴 | 🔴 | Khởi động lại cho hệ thống thở; vẫn phải tìm nguyên nhân rò rỉ |
| Postgres sập hoặc failover | **Không** | 🟢 | 🔴 | Đêm thứ nhất ở mục 1.1. Readiness đỏ để load balancer không gửi request vô ích |
| Postgres sập, **mọi** instance cùng đỏ readiness | Không | 🟢 | 🔴 | Không còn instance nào nhận traffic: khách nhận lỗi từ load balancer. Vẫn tốt hơn là khởi động lại hàng loạt; xem 4.1 |
| Dịch vụ email sập | Không | 🟢 | **🟢** | Email không bắt buộc cho việc bán vé; message chờ trong queue. Readiness đỏ vì email sẽ tắt **cả** việc bán vé |
| Redis (cache) sập | Không | 🟢 | Tùy | Nếu có đường dự phòng đọc thẳng DB (chậm hơn) thì giữ 🟢, chạy ở chế độ suy giảm. Nếu Redis giữ lượt giữ ghế (M3) và không có nó thì không bán được, thì 🔴 |
| Đang khởi động, chưa nạp xong cấu hình, chưa làm nóng | Không cần | (startup probe lo) | 🔴 | Gửi request vào lúc này chỉ nhận lỗi |
| Connection pool cạn, request xếp hàng | Không | 🟢 | Cân nhắc | Đỏ readiness có thể giảm tải cho instance này, nhưng nếu mọi instance cùng cạn thì đỏ hết. Thường xử lý bằng timeout và giới hạn tải, không bằng probe |
| Đang tắt (graceful shutdown) | Không cần | 🟢 | 🔴 | Mục 3.3 |
| Một request chậm vì truy vấn nặng | Không | 🟢 | 🟢 | Probe không phải công cụ đo hiệu năng; đó là việc của metric |

### 4.1. Ba quy tắc rút ra

1. **Liveness không kiểm tra phụ thuộc bên ngoài.** Chỉ kiểm tra thứ mà khởi động lại **chính tiến trình này** sửa được. Trong đa số ứng dụng web, "endpoint liveness trả lời được" đã là đủ. Tài liệu Spring Boot cũng khuyên như vậy.
2. **Readiness chỉ kiểm tra phụ thuộc bắt buộc**, và nên **cẩn thận** cả với phụ thuộc bắt buộc. Nếu một phụ thuộc dùng chung (Postgres) sập, mọi instance đỏ cùng lúc. Kết quả vẫn là sập, nhưng **không tệ thêm**: khi DB trở lại, các instance khỏe lại trong vài giây mà không phải khởi động lại. Một số đội chọn **không** đưa DB vào readiness và để từng request tự thất bại nhanh với thông báo rõ ràng; cả hai cách đều có người dùng, quan trọng là chọn có lý do.
3. **Probe phải rẻ và nhanh.** Kubelet gọi mỗi 10 giây cho mỗi container. Đừng chạy truy vấn nặng trong probe. Kiểm tra DB bằng câu đơn giản nhất (kiểu `SELECT 1` hoặc kiểm tra kết nối của pool), có timeout ngắn hơn `timeoutSeconds`.

> ✅ **Tự kiểm tra 4:** (a) Một bạn đề xuất: "liveness kiểm tra luôn DB cho chắc, vì không có DB thì app cũng vô dụng". Phản biện bằng một câu. (b) Worker gửi email (M6) không nhận HTTP request nào. Nó có cần readiness probe không? Liveness thì sao?
> <details><summary>Đáp án</summary>
>
> (a) "Vô dụng" không có nghĩa là "khởi động lại sẽ khỏi": khởi động lại không sửa được DB, chỉ thêm thời gian khởi động và làm mọi instance cùng sập (mục 1.1).
> (b) Readiness quyết định **có gửi traffic HTTP** hay không; worker không nhận traffic qua Service nên readiness gần như không có tác dụng. Liveness thì **có**: một worker bị kẹt (ví dụ thread tiêu thụ chết lặng lẽ) vẫn là tiến trình "đang chạy" nhưng không xử lý message nào; liveness nên phản ánh "vòng lặp tiêu thụ còn chạy không" (ví dụ thời điểm xử lý message gần nhất, hoặc thread tiêu thụ còn sống). Đồng thời cần **metric** tuổi message cũ nhất trong queue ([G7.02](02-metrics-tracing.md)) để biết khi worker sống nhưng không theo kịp.
> </details>

---

## 5. Trong thực tế

### 5.1. Spring Boot Actuator (M3 trở đi)

Spring Boot Actuator có sẵn trạng thái liveness và readiness của ứng dụng:

| Endpoint | Nhóm | Mặc định gồm |
|---|---|---|
| `/actuator/health/liveness` | liveness | Trạng thái nội bộ `LivenessState` (`CORRECT` / `BROKEN`) |
| `/actuator/health/readiness` | readiness | Trạng thái nội bộ `ReadinessState` (`ACCEPTING_TRAFFIC` / `REFUSING_TRAFFIC`) |
| `/actuator/health` | tổng | Mọi health indicator: DB, Redis, ổ đĩa... |

Hai nhóm probe tự bật khi ứng dụng chạy trên Kubernetes; ở nơi khác bật bằng `management.endpoint.health.probes.enabled=true`. Khi ứng dụng bắt đầu tắt, Spring tự chuyển readiness sang `REFUSING_TRAFFIC`.

Mặc định, readiness **không** gồm kiểm tra DB. Muốn thêm thì khai báo rõ:

```properties
management.endpoint.health.group.readiness.include=readinessState,db
```

Endpoint `/actuator/health` đầy đủ có thể lộ tên máy chủ DB, phiên bản, dung lượng đĩa. **Không công khai** nó ra Internet ([G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)): đặt Actuator ở cổng quản trị riêng, hoặc chỉ hiện chi tiết cho người đã xác thực.

### 5.2. Kubernetes

```yaml
# Trích đoạn Deployment của tickethub-api (minh họa)
startupProbe:
  httpGet: { path: /actuator/health/liveness, port: 8080 }
  periodSeconds: 5
  failureThreshold: 24        # cho phép tới 2 phút để khởi động
livenessProbe:
  httpGet: { path: /actuator/health/liveness, port: 8080 }
  periodSeconds: 10
  failureThreshold: 3
readinessProbe:
  httpGet: { path: /actuator/health/readiness, port: 8080 }
  periodSeconds: 5
  failureThreshold: 2
```

Vì sao cần startup probe? Không có nó, nếu JVM mất 60 giây để khởi động, liveness sẽ thất bại 3 lần trong 30 giây đầu và Kubernetes khởi động lại **trước khi** app kịp chạy xong: vòng lặp vô tận. Cách cũ là đặt `initialDelaySeconds` thật lớn, nhưng như thế thì một deadlock xảy ra **sau** khi khởi động cũng phải chờ lâu mới bị phát hiện. Startup probe tách hai nhu cầu đó ra.

### 5.3. Docker Compose (M5, M6)

```yaml
services:
  api:
    healthcheck:
      test: ["CMD", "curl", "-f", "http://localhost:8080/actuator/health/readiness"]
      interval: 10s
      timeout: 3s
      retries: 3
      start_period: 40s
  worker:
    depends_on:
      api:
        condition: service_healthy
```

Chú ý một chỗ hay hiểu nhầm: Docker Compose **không** tự khởi động lại container `unhealthy`. Healthcheck chỉ đánh dấu trạng thái và cho `depends_on` biết khi nào được khởi động service phụ thuộc. Lệnh `curl` cũng phải **có sẵn** trong image; image JRE tối giản thường không có.

---

## 6. Kiểm tra từ bên ngoài (black-box)

Mọi health check ở trên là **từ bên trong** (white-box): ứng dụng tự báo về mình. Có những hỏng hóc mà ứng dụng không thể thấy:

- Chứng chỉ TLS hết hạn: app vẫn chạy ngon, khách mở web thì trình duyệt chặn.
- DNS trỏ sai, load balancer cấu hình sai, tường lửa chặn.
- Cả cụm máy mất mạng: không còn ai để gửi cảnh báo.

**Synthetic monitoring** (kiểm tra tổng hợp) là một chương trình **ở ngoài hệ thống** đóng vai khách hàng: mỗi phút gọi `GET https://tickethub.example/events`, kiểm tra mã 200, thời gian dưới 1 giây, nội dung có chữ "Rock Night". Prometheus có **blackbox exporter** cho việc này; nhiều dịch vụ uptime miễn phí cũng làm được.

| | White-box (bên trong) | Black-box (bên ngoài) |
|---|---|---|
| Thấy được | Nguyên nhân chi tiết: pool, heap, queue | Đúng trải nghiệm khách: DNS, TLS, mạng |
| Không thấy được | Lỗi nằm ngoài ứng dụng | Vì sao hỏng |
| Dùng để | Điều tra, dashboard | Cảnh báo "khách không vào được" |

---

## 7. Cảnh báo cái gì: triệu chứng, không phải nguyên nhân

### 7.1. Ví dụ đời thường

Bạn không gọi bác sĩ lúc 3 giờ sáng vì "nhịp tim lúc ngủ thấp hơn hôm qua 5 nhịp". Bạn gọi khi **có triệu chứng**: đau ngực, khó thở. Chỉ số nhịp tim vẫn hữu ích, nhưng là để **bác sĩ xem khi chẩn đoán**, không phải để đánh thức ai.

### 7.2. Định nghĩa

- **Triệu chứng** (symptom): điều người dùng **cảm nhận được**. Khách không giữ được ghế, trang chậm, email xác nhận không tới.
- **Nguyên nhân** (cause): điều bên trong **có thể** gây ra triệu chứng. CPU cao, heap đầy, một Pod khởi động lại, pool cạn.

**Nguyên tắc: cảnh báo (đánh thức người) theo triệu chứng. Nguyên nhân để trên dashboard, dùng khi điều tra.**

| ❌ Cảnh báo theo nguyên nhân | Vì sao tệ | ✅ Cảnh báo theo triệu chứng |
|---|---|---|
| CPU > 80% | CPU 90% trong flash sale là **bình thường** nếu khách vẫn mua được; có khi là dấu hiệu tận dụng tốt máy | Tỉ lệ 5xx của `POST /holds` > 1% trong 5 phút |
| Một Pod khởi động lại | Kubernetes đã tự xử lý; 2 Pod còn lại gánh tiếp | p95 xác nhận booking > 1 s trong 10 phút |
| Heap 70% | JVM thường để heap đầy rồi mới GC; đó là cách nó làm việc | Không có booking nào trong 10 phút **trong khi** vẫn có người đang giữ ghế |
| Có ERROR trong log | Một dòng ERROR đơn lẻ chưa chắc ảnh hưởng ai | Tuổi message cũ nhất trong queue email > 10 phút |

Hai lý do sâu hơn:

1. **Nguyên nhân thì vô số, triệu chứng thì ít.** Có hàng trăm cách làm khách không giữ được ghế (DB, Redis, bug, cấu hình, mạng...). Cảnh báo theo từng nguyên nhân thì vẫn sót nguyên nhân thứ 101. Cảnh báo theo triệu chứng bắt được **tất cả**, kể cả nguyên nhân chưa ai nghĩ tới.
2. **Nguyên nhân không đồng nghĩa với ảnh hưởng.** CPU cao mà khách vẫn ổn thì không có gì để sửa lúc 3 giờ sáng.

Đây chính là RED (triệu chứng, cảnh báo) và USE (nguyên nhân, điều tra) ở [G7.02](02-metrics-tracing.md).

### 7.3. Ngoại lệ: những thứ **chắc chắn sắp** gây hỏng

Một số nguyên nhân đáng cảnh báo vì **đoán trước được**, và khi triệu chứng xuất hiện thì đã muộn:

- Ổ đĩa DB **sẽ đầy** trong 4 giờ nữa theo xu hướng hiện tại. PromQL có hàm `predict_linear` cho việc này, ví dụ (minh họa): `predict_linear(node_filesystem_avail_bytes{mountpoint="/var/lib/postgresql"}[6h], 4 * 3600) < 0`.
- Chứng chỉ TLS hết hạn trong 7 ngày.

### 7.4. Cách tốt nhất: cảnh báo theo SLO

Ngưỡng "5xx > 1% trong 5 phút" vẫn còn tùy tiện: vì sao 1%, vì sao 5 phút? Bài [G7.04](04-slo.md) thay nó bằng **burn rate** của error budget: cảnh báo khi tốc độ hỏng đủ nhanh để đe dọa mục tiêu độ tin cậy đã cam kết. Hãy coi bài này là bước đệm.

---

## 8. Một cảnh báo chạy thế nào

### 8.1. Cấu tạo một rule

```yaml
# rules/tickethub.yml (minh họa)
groups:
  - name: tickethub-api
    rules:
      - alert: HoldApiHighErrorRate
        expr: |
            sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds", status=~"5.."}[5m]))
          /
            sum(rate(http_server_requests_seconds_count{uri="/events/{id}/holds"}[5m]))
          > 0.01
        for: 5m
        labels:
          severity: page
          service: tickethub-api
        annotations:
          summary: "Hơn 1% request giữ ghế trả 5xx trong 5 phút"
          impact: "Khách không giữ được ghế"
          runbook: "docs/runbooks/hold-errors.md"
          dashboard: "Grafana › TicketHub overview"
```

| Phần | Vai trò |
|---|---|
| `expr` | Truy vấn PromQL. Có kết quả (khác rỗng) nghĩa là điều kiện **đang đúng** |
| `for` | Điều kiện phải đúng **liên tục** bao lâu mới thật sự báo |
| `labels` | Dùng để **định tuyến** (gửi cho ai, kênh nào) |
| `annotations` | Nội dung cho **người đọc**: tóm tắt, ảnh hưởng, link runbook, dashboard |

### 8.2. Vòng đời: inactive → pending → firing

Prometheus đánh giá rule mỗi `evaluation_interval` (mặc định 1 phút; ở đây giả sử 1 phút). Tỉ lệ lỗi giữ ghế theo thời gian:

| Lần đánh giá | Tỉ lệ 5xx | Điều kiện | Trạng thái | Ghi chú |
|---|---|---|---|---|
| 20:00 | 0,2% | sai | inactive | |
| 20:01 | 3% | đúng | **pending** | Bắt đầu đếm `for` |
| 20:02 | 0,5% | sai | inactive | Một cú nhói ngắn: **không** ai bị làm phiền. Đây là tác dụng của `for` |
| 20:03 | 4% | đúng | pending | Đếm lại từ đầu |
| 20:04 … 20:07 | 4–6% | đúng | pending | Đã đúng 4 phút |
| 20:08 | 5% | đúng | **firing** | Đã đúng liên tục ≥ 5 phút: gửi tới Alertmanager |
| 20:20 | 0,3% | sai | inactive | Prometheus báo "đã hết" (resolved) |

`for` là đánh đổi: dài thì ít báo nhầm nhưng **chậm phát hiện** (ở đây khách đã chịu lỗi từ 20:03, mà 20:08 mới báo). Ngắn thì nhanh nhưng dễ bị dao động làm phiền. Cảnh báo theo burn rate ở [G7.04](04-slo.md) giải quyết đánh đổi này tốt hơn.

### 8.3. Alertmanager: từ "firing" đến điện thoại của bạn

Prometheus chỉ **quyết định** cảnh báo nào đang firing. Việc gửi cho ai, gộp thế nào, nhắc lại bao lâu thuộc về **Alertmanager**:

```
Prometheus ──firing──► Alertmanager
                          │ 1. Gom nhóm (grouping)
                          │ 2. Ức chế (inhibition)
                          │ 3. Tắt tạm (silence)
                          │ 4. Định tuyến (routing) theo labels
                          ▼
                 email / webhook / chat / dịch vụ gọi điện
```

| Cơ chế | Làm gì | Ví dụ TicketHub |
|---|---|---|
| **Grouping** | Gộp các cảnh báo cùng nhóm (theo `group_by`) thành **một** thông báo | Postgres sập làm 4 cảnh báo về 4 endpoint cùng firing; người trực nhận **một** tin nhắn liệt kê cả 4 |
| `group_wait` (mặc định 30 s) | Chờ bao lâu trước khi gửi thông báo đầu tiên của một nhóm, để gom thêm | |
| `group_interval` (mặc định 5 m) | Chờ bao lâu trước khi báo **thay đổi** trong nhóm (thêm cảnh báo mới) | |
| `repeat_interval` (mặc định 4 h) | Nhắc lại nếu vẫn chưa hết | |
| **Inhibition** | Khi cảnh báo A đang firing thì **chặn** cảnh báo B liên quan | "Toàn bộ API không scrape được" đang báo thì chặn các cảnh báo độ trễ từng endpoint |
| **Silence** | Tắt tạm theo nhãn, có thời hạn | Đang bảo trì DB 21:00–21:30 |
| **Routing** | Gửi theo nhãn | `severity="page"` → kênh gọi điện; `severity="ticket"` → tạo issue |

---

## 9. Mức độ cảnh báo và nội dung

### 9.1. Ba mức

| Mức | Khi nào | Kênh |
|---|---|---|
| **Page** (gọi ngay) | Khách **đang** bị ảnh hưởng, hoặc **sắp** bị trong vài giờ, và cần **con người** hành động **ngay** | Gọi điện / thông báo đẩy, kể cả 3 giờ sáng |
| **Ticket** | Cần xử lý, nhưng chờ đến giờ làm việc được | Tạo issue, tin nhắn vào kênh không ồn |
| **Không cảnh báo** | Chỉ để xem khi điều tra | Dashboard |

Một cảnh báo chỉ được làm **page** khi trả lời "có" cho cả ba câu:

1. **Khẩn cấp?** Chờ đến sáng có làm khách thiệt hại thêm không?
2. **Cần hành động?** Có việc cụ thể con người phải làm không, hay hệ thống tự hồi phục?
3. **Có người biết làm gì?** Có runbook không?

Không đủ ba "có" thì hạ xuống ticket, hoặc xóa.

### 9.2. Một thông báo tốt chứa gì

Người trực lúc 3 giờ sáng đang buồn ngủ và có thể chưa từng thấy cảnh báo này. Thông báo phải trả lời được ngay:

| Câu hỏi | Ví dụ |
|---|---|
| Chuyện gì? | "Hơn 1% request giữ ghế trả 5xx trong 5 phút (hiện 4,8%)" |
| Ai bị ảnh hưởng, bao nhiêu? | "Khách không giữ được ghế; khoảng 30 request lỗi mỗi giây" |
| Từ lúc nào? | "Từ 20:03" |
| Làm gì trước tiên? | Link **runbook** ([G7.05](05-su-co-postmortem.md)) |
| Xem ở đâu? | Link **dashboard** đúng khoảng thời gian |

Tên cảnh báo nói **triệu chứng** (`HoldApiHighErrorRate`), không nói nguyên nhân phỏng đoán (`PostgresProblem`).

---

## 10. Alert fatigue (mệt mỏi vì cảnh báo)

### 10.1. Cơ chế

Quay lại đêm thứ hai: 50 cảnh báo mỗi ngày, 2 cái thật. **Độ chính xác** của hệ thống cảnh báo (tỉ lệ cảnh báo đáng xử lý) là 2/50 = **4%**. Con người học rất nhanh: nếu 96% lần chuông reo là vô ích, phản xạ hợp lý là **phớt lờ chuông**. Không phải vì người trực lười, mà vì hệ thống đã **dạy** họ như vậy. Đây là alert fatigue, và nó là lý do cảnh báo thật bị bỏ qua.

Sách *Site Reliability Engineering* của Google (chương 11 "Being On-Call") lấy mốc: một ca trực 12 giờ nên có **tối đa khoảng 2 sự cố**, vì xử lý tử tế một sự cố (kể cả điều tra và viết lại) mất nhiều giờ. Nhiều hơn thế thì người trực không thể làm kỹ từng cái.

### 10.2. Cách chữa

| Kỹ thuật | Làm gì |
|---|---|
| **Xóa hoặc hạ cấp** | Mỗi lần bị page mà không cần làm gì: sửa ngưỡng, hạ xuống ticket, hoặc xóa cảnh báo đó. Ngay trong tuần |
| **Cảnh báo theo triệu chứng** | Mục 7: thay 10 cảnh báo nguyên nhân bằng 2 cảnh báo triệu chứng |
| **`for` và cửa sổ thời gian** | Bỏ qua dao động ngắn (mục 8.2) |
| **Grouping, inhibition** | Một sự cố = một thông báo (mục 8.3) |
| **Mỗi cảnh báo có chủ** | Ai chịu trách nhiệm sửa khi nó báo nhầm |
| **Đo chính cảnh báo** | Hằng tuần đếm: bao nhiêu page, bao nhiêu cái cần hành động thật. Theo dõi tỉ lệ này như một metric |
| **Ưu tiên sửa gốc** | Cảnh báo lặp lại vì cùng một nguyên nhân: sửa nguyên nhân, đừng "quen" với nó |

### 10.3. On-call (trực)

- Lịch trực luân phiên; có người trực chính và người dự phòng; nếu người chính không xác nhận sau N phút thì tự chuyển cấp (escalation).
- Người trực phải có **quyền và công cụ** để hành động: rollback, tắt feature flag, scale.
- Sau mỗi ca, xem lại các page: cái nào đáng, cái nào cần sửa. Số page cao kéo dài là tín hiệu cần đầu tư vào độ tin cậy, không phải tín hiệu cần người trực "cố chịu".

**Nói thật về TicketHub:** đây là dự án một người. Bạn không có lịch trực, và gửi cảnh báo tới email hoặc một kênh chat cá nhân là đủ. Mục tiêu học ở đây là **thiết kế cảnh báo đúng**: sau này đi làm, đó là kỹ năng giúp cả đội ngủ ngon.

---

## 11. Luyện tập

### Bài 1: probe nào nên đỏ?

Với mỗi kịch bản, nói liveness và readiness của **API** nên xanh hay đỏ, và giải thích:

| # | Kịch bản |
|---|---|
| a | Thread pool xử lý HTTP bị một bug làm kẹt vĩnh viễn |
| b | RabbitMQ sập (API cần publish `booking.confirmed` sau khi xác nhận) |
| c | Ứng dụng vừa nhận SIGTERM |
| d | Postgres chậm, mỗi truy vấn mất 2 giây |
| e | File cấu hình thiếu khóa bắt buộc ngay lúc khởi động |

<details>
<summary>Đáp án</summary>

- (a) Liveness đỏ (thường là tự nhiên: probe cũng không được phục vụ), readiness đỏ. Khởi động lại sửa được.
- (b) Liveness xanh. Readiness: **nên xanh** nếu bạn dùng Outbox ([G9.05](../gd9-system-design/05-pattern-phan-tan.md)) hoặc có cơ chế gửi lại sau; booking vẫn được ghi, message gửi khi RabbitMQ trở lại. Nếu không có cơ chế đó thì đây là lúc thiết kế cần sửa, không phải lúc để probe gánh.
- (c) Liveness xanh, readiness đỏ (graceful shutdown).
- (d) Cả hai xanh. Đây là vấn đề hiệu năng: metric độ trễ và cảnh báo triệu chứng sẽ bắt. Nếu readiness kiểm tra DB với timeout 1 giây, nó sẽ **dao động** đỏ/xanh, làm load balancer liên tục thêm/bớt instance: còn tệ hơn.
- (e) Ứng dụng nên **thoát ngay với thông báo rõ ràng** (fail fast). Container sẽ khởi động lại liên tục (`CrashLoopBackOff`), và đó là tín hiệu đúng: cấu hình sai, khởi động lại không sửa được, người phải sửa.

</details>

### Bài 2: phân loại cảnh báo

Page, ticket, hay chỉ dashboard?

| # | Tình huống |
|---|---|
| a | Chứng chỉ TLS hết hạn sau 10 ngày |
| b | Tỉ lệ lỗi thanh toán 20% trong 5 phút |
| c | Một Pod bị khởi động lại |
| d | Theo xu hướng, ổ đĩa DB đầy sau 3 giờ |
| e | CPU DB 85% trong giờ mở bán |
| f | Tuổi message cũ nhất trong queue email là 25 phút |

<details>
<summary>Đáp án</summary>

- (a) Ticket. Còn 10 ngày, xử lý trong giờ làm việc. (Nên có thêm một mức page khi còn 2 ngày mà chưa ai xử lý.)
- (b) Page: khách đang mất tiền và vé.
- (c) Chỉ dashboard. Nếu lặp lại liên tục **và** gây triệu chứng thì cảnh báo triệu chứng sẽ báo.
- (d) Page: sắp hỏng, cần hành động trong vài giờ, đêm nay.
- (e) Chỉ dashboard (nguyên nhân). Nếu nó làm khách chậm, cảnh báo độ trễ sẽ báo.
- (f) Thường là ticket hoặc page tùy cam kết: email xác nhận trễ 25 phút làm khách lo lắng nhưng vé vẫn an toàn. Nếu bạn có SLO "email trong 5 phút" ([G7.04](04-slo.md)) thì để SLO quyết định.

</details>

### Bài 3: mô phỏng vòng đời cảnh báo

Rule `expr: tỉ lệ 5xx > 0.02`, `for: 3m`, đánh giá mỗi phút. Alertmanager `group_wait: 30s`. Tỉ lệ 5xx lần lượt từ 21:00 đến 21:08: 1%, 3%, 4%, 1%, 3%, 5%, 6%, 4%, 1%. Ghi trạng thái từng phút, thời điểm người trực nhận thông báo đầu tiên, và thời điểm cảnh báo được báo hết.

<details>
<summary>Đáp án</summary>

| Phút | Tỉ lệ | Trạng thái |
|---|---|---|
| 21:00 | 1% | inactive |
| 21:01 | 3% | pending (bắt đầu) |
| 21:02 | 4% | pending (1 phút) |
| 21:03 | 1% | inactive (đứt mạch) |
| 21:04 | 3% | pending (bắt đầu lại) |
| 21:05 | 5% | pending (1 phút) |
| 21:06 | 6% | pending (2 phút) |
| 21:07 | 4% | **firing** (3 phút) |
| 21:08 | 1% | inactive, gửi "resolved" |

Thông báo đầu tiên tới người trực khoảng **21:07:30** (sau `group_wait`). Khách đã bị ảnh hưởng từng đợt từ 21:01. Hãy để ý cú đứt mạch lúc 21:03 làm việc phát hiện trễ thêm 3 phút: một điểm yếu của `for` với lỗi chập chờn.

</details>

### Bài 4: tự viết health server

Viết `HealthDemo.java` (file nháp ngoài repo) dùng `com.sun.net.httpserver.HttpServer` với hai endpoint `/health/live` và `/health/ready`, trả 200 `{"status":"UP"}` hoặc 503 `{"status":"DOWN"}`. Readiness phụ thuộc ba `AtomicBoolean`: `startupDone`, `dbReachable`, `shuttingDown`. Trong `main`, đổi lần lượt các cờ theo 5 bước ở mục 3.4, mỗi bước dùng `java.net.http.HttpClient` gọi cả hai endpoint và in mã trạng thái. Kết quả mong đợi: đúng 5 dòng như mục 3.4.

<details>
<summary>🔑 Lời giải (chỉ mở sau khi tự làm)</summary>

```java
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

public class HealthDemo {

  static final AtomicBoolean startupDone = new AtomicBoolean(false);
  static final AtomicBoolean dbReachable = new AtomicBoolean(true);
  static final AtomicBoolean shuttingDown = new AtomicBoolean(false);

  /** Liveness: tiến trình còn tự phục vụ được không. KHÔNG hỏi DB. */
  static boolean live() {
    return true; // handler chạy được tới đây nghĩa là tiến trình còn phục vụ được
  }

  /** Readiness: có nên nhận traffic không. */
  static boolean ready() {
    return startupDone.get() && dbReachable.get() && !shuttingDown.get();
  }

  static void reply(HttpExchange ex, boolean ok) throws IOException {
    byte[] body =
        (ok ? "{\"status\":\"UP\"}" : "{\"status\":\"DOWN\"}").getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().add("Content-Type", "application/json");
    ex.sendResponseHeaders(ok ? 200 : 503, body.length);
    try (OutputStream out = ex.getResponseBody()) {
      out.write(body);
    }
  }

  public static void main(String[] args) throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0); // cổng 0: hệ điều hành tự chọn
    server.createContext("/health/live", ex -> reply(ex, live()));
    server.createContext("/health/ready", ex -> reply(ex, ready()));
    server.start();
    int port = server.getAddress().getPort();

    HttpClient client = HttpClient.newHttpClient();
    String[] steps = {"vừa khởi động", "khởi động xong", "DB mất kết nối", "DB trở lại", "bắt đầu tắt"};
    for (String step : steps) {
      switch (step) {
        case "khởi động xong" -> startupDone.set(true);
        case "DB mất kết nối" -> dbReachable.set(false);
        case "DB trở lại" -> dbReachable.set(true);
        case "bắt đầu tắt" -> shuttingDown.set(true);
        default -> {}
      }
      int live = status(client, port, "/health/live");
      int ready = status(client, port, "/health/ready");
      System.out.printf("%-16s live=%d ready=%d%n", step, live, ready);
    }
    server.stop(0);
  }

  static int status(HttpClient client, int port, String path) throws Exception {
    HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).build();
    return client.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
  }
}
```

**Mở rộng để suy nghĩ:** trong ứng dụng thật, `dbReachable` lấy từ đâu? Nếu probe tự mở kết nối DB mỗi lần gọi, nó tốn tài nguyên và có thể treo lâu hơn `timeoutSeconds`. Cách hay hơn: một tác vụ nền kiểm tra DB mỗi vài giây (có timeout ngắn) và cập nhật cờ; probe chỉ đọc cờ.

</details>

### Bài 5: viết lại cảnh báo tệ

Viết lại thành cảnh báo theo triệu chứng (hoặc đề xuất xóa):

1. `HighCpu`: `avg(rate(process_cpu_seconds_total[1m])) > 0.8`, `for: 0m`, `severity: page`.
2. `PodRestarted`: một container khởi động lại, `severity: page`.
3. `ErrorLogged`: có ít nhất một dòng ERROR trong log, `severity: page`.

<details>
<summary>Đáp án</summary>

1. Xóa page. Để CPU trên dashboard. Thay bằng cảnh báo độ trễ: p95 `POST /holds` > 1 s trong 10 phút (page), hoặc theo SLO. Nếu thật sự lo CPU bão hòa, thêm cảnh báo **ticket** khi CPU > 90% liên tục 1 giờ ngoài giờ mở bán (dấu hiệu cần thêm tài nguyên).
2. Hạ xuống dashboard. Nếu muốn bắt Pod khởi động lại **liên tục** (crash loop), làm cảnh báo ticket với `increase(...[1h]) > 5`. Ảnh hưởng tới khách sẽ được cảnh báo tỉ lệ lỗi bắt.
3. Xóa. Một dòng ERROR không nói gì về ảnh hưởng. Thay bằng tỉ lệ 5xx, hoặc counter lỗi nghiệp vụ quan trọng (ví dụ "thanh toán thành công nhưng không tạo được booking" > 0, page: đây là triệu chứng nghiêm trọng dù hiếm).

</details>

---

## 12. Áp dụng vào TicketHub (M6)

### 12.1. Quyết định 1: probe cho từng thành phần

| Thành phần | Liveness | Readiness | Startup |
|---|---|---|---|
| API | `/actuator/health/liveness` (chỉ trạng thái nội bộ) | `readinessState` + `db` | Có, cho phép ~2 phút |
| Email worker | Vòng lặp tiêu thụ còn chạy | Không cần (không nhận HTTP) | Có |
| Postgres, RabbitMQ, Redis | Dùng healthcheck có sẵn của image trong Compose | | |

**Phương án đã cân nhắc:** đưa Redis vào readiness của API. Quyết định phụ thuộc M3: nếu lượt giữ ghế nằm trong Redis thì thiếu Redis là không bán được, nên đưa vào; nếu Redis chỉ là cache thì không. Ghi lý do vào ADR.

### 12.2. Quyết định 2: 3–5 cảnh báo

| Cảnh báo | Loại | Mức |
|---|---|---|
| `HoldApiHighErrorRate`: 5xx của `POST /holds` > 1% trong 5 phút | Triệu chứng | page |
| `BookingSlow`: p95 `POST /bookings` > 1 s trong 10 phút | Triệu chứng | page |
| `NoBookingsDuringSale`: không có booking trong 10 phút **và** vẫn có lượt giữ ghế | Triệu chứng nghiệp vụ | page |
| `EmailBacklogOld`: message cũ nhất trong queue email > 10 phút | Triệu chứng (khách chờ email) | ticket |
| `ApiDown`: `up{job="tickethub-api"} == 0` cho mọi instance trong 2 phút | Triệu chứng (khách không vào được) | page |

Ở [G7.04](04-slo.md) bạn sẽ thay hai cảnh báo đầu bằng cảnh báo burn rate.

Mỗi cảnh báo có: `summary`, `impact`, link runbook trong `docs/runbooks/` ([G7.05](05-su-co-postmortem.md)), link dashboard.

### 12.3. Quyết định 3: kênh nhận

Alertmanager gửi `severity="page"` và `severity="ticket"` về hai nơi khác nhau (ví dụ email riêng và một kênh chat riêng). Bật grouping theo `alertname` và `service`.

### 12.4. Kiểm thử cảnh báo

Cảnh báo chưa từng kêu là cảnh báo chưa được kiểm tra. Trên staging:

| # | Gây lỗi | Mong đợi |
|---|---|---|
| 1 | Dừng container Postgres 2 phút | Readiness API đỏ, **liveness xanh, không Pod/container nào bị khởi động lại**; `HoldApiHighErrorRate` firing sau khoảng `for` |
| 2 | Bật lại Postgres | Readiness xanh trong vài giây; cảnh báo resolved |
| 3 | Dừng worker 15 phút trong khi có booking | `EmailBacklogOld` firing (ticket); khi bật lại, email được gửi bù |
| 4 | `docker compose stop api` | `ApiDown` firing |
| 5 | Gửi SIGTERM cho API trong lúc chạy một vòng lặp gọi `POST /holds` | Không request nào nhận lỗi kết nối (graceful shutdown) |

Prometheus cũng có công cụ `promtool test rules` để viết unit test cho rule cảnh báo với dữ liệu giả. Đáng thử khi số rule tăng lên.

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Liveness kiểm tra DB, Redis, dịch vụ ngoài | Khởi động lại không sửa được chúng; gây sập dây chuyền (mục 1.1) | Liveness chỉ kiểm tra tiến trình |
| Dùng chung một endpoint cho liveness và readiness | Mất khả năng phân biệt "khởi động lại" với "tạm ngừng traffic" | Hai endpoint, hai nhóm kiểm tra |
| Readiness đỏ vì phụ thuộc không bắt buộc (email) | Tắt cả việc bán vé vì một tính năng phụ | Chạy ở chế độ suy giảm |
| Không có startup probe cho app khởi động chậm | Liveness giết app trước khi chạy xong | Startup probe |
| Probe chạy truy vấn nặng | Tốn tài nguyên; timeout gây dao động | Kiểm tra rẻ, có timeout, hoặc đọc cờ cập nhật nền |
| Công khai `/actuator/health` đầy đủ | Lộ thông tin hạ tầng | Cổng quản trị riêng, ẩn chi tiết |
| Cảnh báo CPU, RAM, Pod restart ở mức page | Alert fatigue | Triệu chứng để page; nguyên nhân để dashboard |
| Cảnh báo không có runbook, không có link | Người trực mất thời gian đoán | `annotations` đủ thông tin |
| `for: 0m` cho mọi thứ | Dao động ngắn đánh thức người | `for` phù hợp hoặc burn rate |
| Không bao giờ thử cho cảnh báo kêu | Không biết nó có hoạt động không | Gây lỗi có chủ đích trên staging |

---

## 14. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Liveness và readiness probe khác nhau thế nào? Cho một ví dụ cấu hình sai và hậu quả.</summary>

Liveness hỏi "tiến trình có hỏng tới mức khởi động lại sẽ khỏi không"; thất bại thì Kubernetes khởi động lại container. Readiness hỏi "có nên gửi traffic tới đây lúc này không"; thất bại thì instance bị rút khỏi Service nhưng không bị khởi động lại. Sai kinh điển: liveness kiểm tra DB. Khi DB gián đoạn, mọi instance bị khởi động lại cùng lúc, kéo dài sự cố thêm thời gian khởi động, có thể vào crash loop, trong khi khởi động lại không sửa được DB.

</details>

<details>
<summary><b>Q2.</b> Startup probe giải quyết vấn đề gì?</summary>

Ứng dụng khởi động chậm (JVM, nạp dữ liệu, làm nóng) sẽ bị liveness giết trước khi kịp chạy xong. Trước đây người ta đặt `initialDelaySeconds` lớn, nhưng như vậy làm chậm phát hiện deadlock sau khởi động. Startup probe tạm vô hiệu liveness/readiness cho tới khi khởi động xong, sau đó liveness chạy với chu kỳ ngắn bình thường.

</details>

<details>
<summary><b>Q3.</b> "Alert on symptoms, not causes" nghĩa là gì? Có ngoại lệ không?</summary>

Đánh thức người khi người dùng đang bị ảnh hưởng (tỉ lệ lỗi, độ trễ, không hoàn thành được nghiệp vụ), không phải khi một chỉ số nội bộ bất thường (CPU, RAM, restart). Lý do: nguyên nhân thì vô số và không phải lúc nào cũng gây ảnh hưởng; triệu chứng thì ít và bắt được cả nguyên nhân chưa biết. Nguyên nhân để trên dashboard phục vụ điều tra. Ngoại lệ là các nguyên nhân dự đoán được sẽ gây hỏng sắp tới: ổ đĩa sắp đầy, chứng chỉ sắp hết hạn.

</details>

<details>
<summary><b>Q4.</b> Đội bạn nhận 60 cảnh báo mỗi ngày. Bạn làm gì?</summary>

Đo trước: liệt kê cảnh báo theo số lần kêu và tỉ lệ cần hành động thật. Xóa hoặc hạ xuống ticket những cảnh báo không cần hành động khẩn cấp. Thay các cảnh báo nguyên nhân bằng vài cảnh báo triệu chứng (hoặc theo SLO burn rate). Thêm `for`, grouping, inhibition để một sự cố là một thông báo. Gán chủ cho mỗi cảnh báo, xem lại sau mỗi ca trực. Sửa nguyên nhân gốc của những cảnh báo lặp lại. Theo dõi số page mỗi tuần như một chỉ số của đội.

</details>

<details>
<summary><b>Q5.</b> Health check nội bộ và synthetic monitoring khác nhau thế nào? Cần cả hai không?</summary>

Health check nội bộ là ứng dụng tự báo về mình, thấy chi tiết nhưng mù với lỗi nằm ngoài nó (DNS, TLS, load balancer, mạng). Synthetic monitoring đóng vai khách hàng từ bên ngoài, thấy đúng trải nghiệm nhưng không biết vì sao hỏng. Cần cả hai: synthetic để cảnh báo "khách không vào được", nội bộ để điều phối traffic và điều tra.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- Liveness: "khởi động lại có sửa được không?". Thất bại → khởi động lại. **Không** kiểm tra phụ thuộc ngoài.
- Readiness: "có nên gửi traffic không?". Thất bại → rút khỏi danh sách, không khởi động lại. Dùng cả khi khởi động và khi tắt.
- Startup: bảo vệ ứng dụng khởi động chậm khỏi bị liveness giết sớm.
- Probe rẻ, nhanh, có timeout; phụ thuộc không bắt buộc không làm readiness đỏ.
- Health check bên trong + kiểm tra từ bên ngoài (synthetic) bổ sung cho nhau.
- Cảnh báo theo triệu chứng (RED), nguyên nhân (USE) để trên dashboard; ngoại lệ là thứ đoán trước được sẽ hỏng.
- Rule: `expr` + `for` → inactive/pending/firing; Alertmanager gom nhóm, ức chế, tắt tạm, định tuyến.
- Page chỉ khi khẩn cấp + cần hành động + có runbook. Alert fatigue là do hệ thống dạy người ta phớt lờ chuông.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Liveness thất bại thì Kubernetes làm gì? | Khởi động lại container |
| Readiness thất bại thì sao? | Rút khỏi endpoint của Service, không khởi động lại |
| Mặc định `periodSeconds`, `failureThreshold`? | 10 giây, 3 lần |
| Docker Compose có tự khởi động lại container `unhealthy`? | Không |
| Vì sao không cảnh báo CPU cao? | Là nguyên nhân, chưa chắc gây ảnh hưởng; để dashboard |
| `for: 5m` để làm gì? | Điều kiện phải đúng liên tục 5 phút mới firing; bỏ qua dao động |
| Ba trạng thái của một alert rule? | inactive, pending, firing |
| Grouping trong Alertmanager? | Gộp nhiều cảnh báo liên quan thành một thông báo |
| Inhibition? | Cảnh báo A đang firing thì chặn cảnh báo B liên quan |
| Ba câu hỏi trước khi cho một cảnh báo làm page? | Khẩn cấp? Cần người hành động? Có runbook? |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người quản lý không làm kỹ thuật: **"Vì sao chúng ta nên xóa bớt cảnh báo để hệ thống an toàn hơn?"** Dùng ví dụ chuông báo cháy kêu 48 lần sai trong 50 lần.

## Đọc thêm

- *Site Reliability Engineering* (Google, đọc miễn phí tại sre.google/books), chương 6 "Monitoring Distributed Systems" và chương 11 "Being On-Call".
- Rob Ewaschuk, "My Philosophy on Alerting" (tài liệu gốc của ý tưởng cảnh báo theo triệu chứng).
- Kubernetes docs: "Configure Liveness, Readiness and Startup Probes".
- Spring Boot reference: "Kubernetes Probes" và "Application Availability" trong phần Actuator.
- Prometheus docs: "Alerting rules", và Alertmanager docs: "Configuration" (grouping, inhibition, silences).
- Docker docs: tham chiếu `healthcheck` trong Compose file.
