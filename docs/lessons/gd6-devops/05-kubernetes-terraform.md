# G6.05 — Kubernetes và Infrastructure as Code (Terraform)

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (Terraform cho M5; Kubernetes tùy chọn ở M9) |
| **Thời lượng** | Đọc 100–120 phút (chia 2 buổi: Kubernetes, Terraform) · Luyện tập 2–4 giờ · Áp dụng M5: 1–2 buổi |
| **Cần biết trước** | [G6.01 Docker](01-docker.md) (image, container) · [G6.03 Môi trường, 12-Factor](03-moi-truong-12factor.md) · [G6.04 Cloud](04-cloud.md) (VPC, subnet, security group, IAM) |
| **Dùng cho** | **M5** hạ tầng staging bằng Terraform · M9 (tùy chọn) chạy TicketHub trên Kubernetes · [G6.06](06-chien-luoc-deploy.md) rolling update, rollback |
| **Roadmap** | GĐ6 — Kubernetes cơ bản: Pod, Deployment, Service, Ingress, ConfigMap, Secret · Infrastructure as Code: Terraform |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** ý tưởng "khai báo trạng thái mong muốn + vòng lặp điều chỉnh", và chỉ ra nó xuất hiện ở đâu trong cả Kubernetes lẫn Terraform.
2. **Đọc và viết** manifest Kubernetes cho TicketHub (ConfigMap, Secret, Deployment, Service, Ingress), giải thích **từng dòng**, và tránh các bẫy cú pháp YAML hay gặp.
3. **Kể lại từng bước** chuyện gì xảy ra từ lúc gõ `kubectl apply` tới lúc Pod nhận request, và khi một Pod crash, hết RAM, hay cả máy chết.
4. **Chọn đúng** startup, readiness, liveness probe, và **gỡ lỗi** một Pod `CrashLoopBackOff` bằng `kubectl`.
5. **Viết** cấu hình Terraform nhỏ cho hạ tầng TicketHub, **đọc** kết quả `terraform plan`, và giải thích state, lock, module.
6. **Phát hiện và xử lý drift** (hạ tầng bị sửa tay), và nhận ra thay đổi nào sẽ **xóa rồi tạo lại** tài nguyên (nguy cơ mất dữ liệu).

## Bản đồ bài học

```
 PHẦN A — KUBERNETES
 1. Bài toán ──► 2. Trạng thái mong muốn ──► 3. Kiến trúc cụm ──► 4. YAML cho đúng
                                                                     │
 8. Probe ◄── 7. Khi Pod crash ◄── 6. kubectl apply từng bước ◄── 5. Manifest TicketHub
   │
   ▼
 9. Tắt Pod êm ──► 10. Bộ đồ nghề kubectl, HPA, Helm
 PHẦN B — TERRAFORM
 11. Bài toán ──► 12. Khái niệm ──► 13. plan/apply bên trong ──► 14. State
                                                                     │
 17. Replace nguy hiểm ◄── 16. Drift ◄── 15. Ví dụ TicketHub, module ◄┘
 PHẦN C — 18. Luyện tập · 19. Áp dụng · 20. Sai lầm · 21. Phỏng vấn · 22. Ôn tập
```

> 💬 **Nói thật trước khi bắt đầu:** với TicketHub, **Terraform dùng được ngay ở M5** (mô tả hạ tầng staging ở [G6.04](04-cloud.md)). **Kubernetes thì không cần ở M5**: ECS Fargate hay Cloud Run đã cho bạn những gì cốt lõi nhất. Ta vẫn học Kubernetes vì (1) roadmap yêu cầu, (2) nó có mặt ở hầu hết công ty vừa và lớn, và (3) ý tưởng "trạng thái mong muốn" của nó giúp bạn hiểu mọi nền tảng khác, kể cả ECS. Đừng dùng nó cho TicketHub chỉ vì nó "hot".

---

# PHẦN A — KUBERNETES

## 1. Bài toán: ai lo các container lúc 3 giờ sáng?

### 1.1. Tình huống

Đến M8, TicketHub chuẩn bị cho flash sale: 4 bản app, 2 worker gửi email, chạy trên 3 máy. Tối Rock Night mở bán:

- 03:12, máy số 2 hỏng ổ cứng. 2 bản app trên đó chết theo.
- Có người phải biết chuyện đó, chọn máy còn chỗ trống, chạy lại 2 container ở đó, và cập nhật load balancer để không gửi request tới máy hỏng.
- Sáng hôm sau, deploy phiên bản mới: thay từng container một, đợi cái mới khỏe rồi mới tắt cái cũ.

### 1.2. Cách ngây thơ: script

Bạn viết script: SSH vào từng máy, `docker run`. Thêm cron mỗi phút kiểm tra container còn sống không. Thêm script deploy chạy tuần tự trên từng máy. Nó chạy được, cho tới khi:

| Chuyện gì xảy ra | Script của bạn phải tự xử lý |
|---|---|
| Một máy chết | Biết máy nào còn đủ RAM để chạy bù, rồi sửa danh sách đích của load balancer |
| Deploy giữa chừng thì mạng chập | Script dừng ở máy 2/3: giờ có 2 phiên bản chạy lẫn lộn, không ai biết |
| Container rò bộ nhớ, ăn hết RAM của máy | Các container khác trên cùng máy chết theo |
| Cần thêm 6 bản lúc mở bán | Sửa script, chạy tay, nhớ tắt lại sau |

Mỗi dòng ở trên là một tính năng của **bộ điều phối container** (container orchestrator). Viết lại cho đúng là cả một sản phẩm. **Kubernetes** (viết tắt K8s) là sản phẩm đó, mã nguồn mở, ra đời từ kinh nghiệm vận hành nội bộ của Google.

---

## 2. Ý tưởng cốt lõi: khai báo trạng thái mong muốn

### 2.1. Ví dụ đời thường: máy lạnh

Bạn không bảo máy lạnh "chạy máy nén 7 phút rồi nghỉ 3 phút". Bạn đặt **26°C**. Máy lạnh liên tục **đo** nhiệt độ thực tế, **so** với 26°C, và **điều chỉnh**. Mở cửa sổ làm phòng nóng lên, nó tự chạy mạnh hơn. Bạn không cần biết ai mở cửa.

### 2.2. Áp vào Kubernetes

Bạn không ra lệnh "chạy 3 container". Bạn **khai báo**: "trạng thái mong muốn là luôn có **3** bản TicketHub, image `sha-5b45b3b`". Kubernetes ghi điều đó lại, rồi nhiều **controller** (bộ điều khiển) chạy vòng lặp:

```
while (true) {
  mongMuon = đọc spec đã khai báo        // ví dụ: 3 Pod
  thucTe   = quan sát cụm                 // ví dụ: 2 Pod đang chạy
  if (thucTe != mongMuon) {
    hànhĐộng để kéo thực tế về mong muốn  // tạo thêm 1 Pod
  }
}
```

Vòng lặp này gọi là **reconciliation loop** (vòng lặp điều chỉnh). Nó giải thích hầu hết hành vi của Kubernetes:

- Pod chết → thực tế 2, mong muốn 3 → tạo Pod mới.
- Bạn đổi image trong spec → thực tế "3 Pod image cũ", mong muốn "3 Pod image mới" → thay dần (rolling update).
- Bạn tự tay xóa một Pod → nó **quay lại** sau vài giây. Người mới hay ngạc nhiên chỗ này. Muốn bớt Pod thì sửa **mong muốn** (`replicas`), không xóa Pod.

**Mệnh lệnh (imperative)** là "làm X". **Khai báo (declarative)** là "tôi muốn trạng thái Y, tự tìm cách đạt và giữ nó". Terraform ở Phần B cũng theo đúng ý tưởng này, chỉ khác là vòng lặp chạy **khi bạn gõ lệnh** chứ không chạy liên tục.

> ✅ **Tự kiểm tra 2:** Deployment khai báo `replicas: 3`. Bạn chạy `kubectl delete pod tickethub-api-7d4b9c8f6-x2k9p`. Ba mươi giây sau, `kubectl get pods` cho thấy mấy Pod? Pod bị xóa có quay lại không?
> <details><summary>Đáp án</summary>Vẫn <b>3 Pod</b>. Pod bị xóa <b>không</b> quay lại; controller tạo một Pod <b>mới</b>, tên khác (hậu tố ngẫu nhiên khác), IP khác. Với Kubernetes, Pod là thứ dùng xong vứt; thứ bền vững là <i>mong muốn</i> "3 bản".</details>

---

## 3. Kiến trúc một cụm Kubernetes

### 3.1. Ví dụ đời thường: nhà hàng

- **Sổ đặt món** (etcd): ghi mọi yêu cầu và trạng thái. Không ai nấu theo trí nhớ, mọi người đọc sổ.
- **Quầy tiếp nhận** (API server): người duy nhất được ghi vào sổ. Kiểm tra yêu cầu có hợp lệ, có quyền không.
- **Bếp trưởng phân việc** (scheduler): nhìn món mới chưa ai nhận, chọn đầu bếp còn rảnh.
- **Các quản lý ca** (controller): mỗi người trông một loại việc, liên tục so sổ với thực tế.
- **Đầu bếp ở từng bếp** (kubelet trên mỗi node): đọc sổ xem món nào giao cho mình, nấu, báo lại tình trạng.

### 3.2. Sơ đồ

```
            ┌──────────────────────── CONTROL PLANE ─────────────────────────┐
 kubectl ──►│  kube-apiserver ◄──► etcd (lưu toàn bộ trạng thái, dạng key-value) │
            │       ▲   ▲                                                    │
            │       │   └── kube-scheduler        (chọn node cho Pod mới)     │
            │       └────── kube-controller-manager (Deployment, ReplicaSet, │
            │                                        Node, EndpointSlice…)   │
            └───────┬────────────────────────────────────────────────────────┘
                    │ mọi thành phần chỉ nói chuyện với apiserver (watch + cập nhật)
        ┌───────────┴───────────┐                 ┌───────────────────────┐
        │ NODE 1                │                 │ NODE 2                │
        │  kubelet              │                 │  kubelet              │
        │  container runtime    │                 │  container runtime    │
        │   (containerd)        │                 │   (containerd)        │
        │  kube-proxy           │                 │  kube-proxy           │
        │  [Pod] [Pod]          │                 │  [Pod]                │
        └───────────────────────┘                 └───────────────────────┘
```

Ba điều cần nhớ:

1. **API server là trung tâm.** Không thành phần nào nói chuyện trực tiếp với nhau. Scheduler không "gọi" kubelet; nó ghi quyết định vào API server, và kubelet **theo dõi (watch)** API server để thấy việc của mình.
2. **etcd là nguồn sự thật.** Mất etcd là mất trạng thái cụm. Với dịch vụ managed (EKS, GKE), nhà cung cấp lo control plane và etcd.
3. **Node là máy làm việc**, có `kubelet` (nhận việc, chạy container qua container runtime, chạy probe), và `kube-proxy` (cài luật mạng để Service hoạt động).

---

## 4. YAML cho đúng trước khi viết manifest

Manifest Kubernetes viết bằng **YAML**. Phần lớn lỗi của người mới không nằm ở Kubernetes mà ở YAML. Dành 10 phút ở đây tiết kiệm nhiều giờ sau này.

### 4.1. Bốn cấu trúc cơ bản

```yaml
# 1. Map (cặp khóa: giá trị). Bắt buộc có khoảng trắng sau dấu hai chấm.
name: tickethub-api

# 2. Map lồng nhau: thụt lề bằng DẤU CÁCH (không bao giờ dùng tab), thường 2 dấu cách.
metadata:
  name: tickethub-api
  namespace: tickethub-staging

# 3. Danh sách: mỗi phần tử bắt đầu bằng "- ".
ports:
  - name: http
    containerPort: 8080      # cùng phần tử với "name" vì thẳng cột với "name"
  - name: management
    containerPort: 8081      # phần tử thứ hai

# 4. Dạng "flow" (giống JSON) cũng hợp lệ, hay dùng cho danh sách ngắn:
command: ["sh", "-c", "sleep 10"]
```

Trong danh sách các map, **thụt lề quyết định nghĩa**:

```yaml
containers:
  - name: api
    image: tickethub:dev     # ✅ thuộc container "api"
  - name: sidecar
  image: busybox             # ❌ thụt lề sai: "image" giờ là khóa của map cha,
                             #    trùng cấp với "containers" — lỗi hoặc nghĩa khác hẳn
```

Một file chứa **nhiều tài liệu** (nhiều object) ngăn cách bằng dòng `---`.

### 4.2. Bẫy kiểu dữ liệu

YAML tự đoán kiểu của giá trị không đặt trong ngoặc kép. Thư viện YAML mà Kubernetes dùng theo quy tắc kiểu YAML 1.1, nên:

| Bạn viết | YAML hiểu là | Hậu quả |
|---|---|---|
| `value: true` | boolean `true` | Lỗi khi trường cần chuỗi (biến môi trường, `data` của ConfigMap) |
| `value: yes`, `value: on` | cũng là boolean `true` | Như trên, và càng khó nhận ra |
| `version: 1.10` | số thực `1.1` | Mất số 0, thành phiên bản khác |
| `value: "true"` | chuỗi `"true"` | ✅ Đúng khi cần chuỗi |

Ví dụ lỗi thật: ConfigMap viết `FEATURE_AUTO_INVITE: false` (không ngoặc kép) sẽ bị API server từ chối với thông báo dạng `cannot unmarshal bool into Go struct field ConfigMap.data of type string`. Quy tắc an toàn: **giá trị biến môi trường và `data` của ConfigMap luôn để trong ngoặc kép nếu trông giống số hay boolean.**

Một số trường lại cần **số**: `containerPort: 8080`, `replicas: 3`. Viết `"8080"` ở đó cũng sai kiểu.

### 4.3. Khung chung của mọi object Kubernetes

```yaml
apiVersion: apps/v1          # nhóm API và phiên bản: Deployment thuộc "apps/v1"; Pod, Service thuộc "v1"
kind: Deployment             # loại object
metadata:                    # danh tính: tên, namespace, nhãn
  name: tickethub-api
  namespace: tickethub-staging
spec:                        # TRẠNG THÁI MONG MUỐN — bạn viết
  ...
status:                      # TRẠNG THÁI THỰC TẾ — Kubernetes viết, bạn không viết
  ...
```

`spec` và `status` chính là "mong muốn" và "thực tế" của mục 2. Controller đọc `spec`, quan sát thế giới, cập nhật `status`.

---

## 5. Manifest của TicketHub, đọc từng dòng

Phần này dựng TicketHub trên một cụm Kubernetes (ví dụ cụm `kind` ở máy bạn, mục 18). Toàn bộ nằm trong một file `infra/k8s/tickethub.yaml`, gồm nhiều object ngăn bằng `---`.

### 5.1. Namespace

```yaml
apiVersion: v1
kind: Namespace
metadata:
  name: tickethub-staging
```

**Namespace** chia cụm thành các vùng tên riêng. Hai namespace có thể cùng có Deployment tên `tickethub-api`. Hay dùng để tách môi trường (`tickethub-staging`, `tickethub-prod`) hoặc tách đội. Namespace **không** cô lập mạng: mặc định Pod ở namespace này gọi được Pod ở namespace khác (muốn chặn thì dùng NetworkPolicy).

### 5.2. ConfigMap: cấu hình không bí mật

```yaml
apiVersion: v1
kind: ConfigMap
metadata:
  name: tickethub-config
  namespace: tickethub-staging
data:
  SPRING_PROFILES_ACTIVE: staging
  DB_URL: jdbc:postgresql://tickethub-db.internal:5432/tickethub
  REDIS_HOST: tickethub-redis
  HOLD_TTL: PT10M
  FEATURE_AUTO_INVITE: "false"      # ngoặc kép: data chỉ nhận chuỗi (mục 4.2)
```

- `data` là một map **chuỗi → chuỗi**. Mỗi khóa sẽ thành một biến môi trường (xem `envFrom` ở 5.4).
- Đây là cách làm của 12-Factor ([G6.03](03-moi-truong-12factor.md)): cùng một image, khác ConfigMap cho từng môi trường.
- `HOLD_TTL: PT10M` là định dạng ISO-8601 của `Duration` (10 phút), Spring Boot đọc được.

### 5.3. Secret: dữ liệu nhạy cảm

```yaml
apiVersion: v1
kind: Secret
metadata:
  name: tickethub-db
  namespace: tickethub-staging
type: Opaque
stringData:
  DB_USER: tickethub
  DB_PASSWORD: chi-de-thu-tren-kind
```

- `type: Opaque` là loại secret tùy ý (khóa/giá trị của bạn).
- `stringData` cho phép viết giá trị dạng chữ thường; API server chuyển nó sang trường `data` ở dạng **base64**. Bạn cũng có thể viết thẳng `data:` với giá trị đã base64.
- **Base64 không phải mã hóa.** Ai đọc được object Secret là giải ra ngay (`echo Y2hp... | base64 -d`). Mặc định Secret còn được lưu trong etcd **không mã hóa** trừ khi cụm bật mã hóa lúc lưu (encryption at rest).
- Vì vậy file Secret có mật khẩu thật **không bao giờ được commit vào git**. Trên cloud thật, dùng công cụ đồng bộ từ secret manager (ví dụ External Secrets Operator đọc từ AWS Secrets Manager) và giới hạn ai được đọc Secret bằng RBAC. Ví dụ trên chỉ dùng cho cụm thử ở máy.

### 5.4. Deployment: trái tim của manifest

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: tickethub-api
  namespace: tickethub-staging
  labels:
    app: tickethub-api
spec:
  replicas: 3                          # (1)
  revisionHistoryLimit: 5              # (2)
  selector:                            # (3)
    matchLabels:
      app: tickethub-api
  strategy:                            # (4)
    type: RollingUpdate
    rollingUpdate:
      maxSurge: 1
      maxUnavailable: 0
  template:                            # (5) khuôn để đúc ra Pod
    metadata:
      labels:
        app: tickethub-api             #     phải khớp selector ở (3)
    spec:
      terminationGracePeriodSeconds: 45     # (6)
      securityContext:                      # (7)
        runAsNonRoot: true
        runAsUser: 10001
      containers:
        - name: api
          image: "ghcr.io/<owner>/tickethub:sha-5b45b3b"   # (8)
          ports:
            - name: http
              containerPort: 8080
          envFrom:                          # (9)
            - configMapRef:
                name: tickethub-config
            - secretRef:
                name: tickethub-db
          resources:                        # (10)
            requests:
              cpu: 250m
              memory: 768Mi
            limits:
              memory: 768Mi
          startupProbe:                     # (11) mục 8
            httpGet:
              path: /actuator/health/liveness
              port: http
            periodSeconds: 5
            failureThreshold: 24
          readinessProbe:
            httpGet:
              path: /actuator/health/readiness
              port: http
            periodSeconds: 5
            failureThreshold: 3
          livenessProbe:
            httpGet:
              path: /actuator/health/liveness
              port: http
            periodSeconds: 10
            failureThreshold: 3
          lifecycle:                        # (12) mục 9
            preStop:
              exec:
                command: ["sh", "-c", "sleep 10"]
```

Giải thích theo số:

**(1) `replicas: 3`**: trạng thái mong muốn. Nếu có HorizontalPodAutoscaler (mục 10.3) quản lý Deployment này thì nên **bỏ** dòng `replicas` khỏi file, nếu không mỗi lần `apply` lại đặt về 3, giành quyền với autoscaler.

**(2) `revisionHistoryLimit: 5`**: giữ 5 ReplicaSet cũ để `kubectl rollout undo` quay lại được. Mặc định là 10.

**(3) `selector.matchLabels`**: Deployment nhận "con" là những Pod có nhãn `app: tickethub-api`. **Nhãn (label)** là cặp khóa/giá trị gắn vào object; **selector** là truy vấn trên nhãn. Đây là cơ chế "keo dán" của cả Kubernetes: Deployment tìm Pod bằng nhãn, Service tìm Pod bằng nhãn. Hai lưu ý:
- `selector` phải khớp `template.metadata.labels`, nếu không API server từ chối.
- Với `apps/v1`, `selector` **không đổi được** sau khi tạo. Muốn đổi phải xóa và tạo lại Deployment.

**(4) `strategy`**: cách thay Pod khi đổi phiên bản. `maxSurge: 1` cho phép tạm có **thêm 1** Pod (tối đa 4); `maxUnavailable: 0` nghĩa là **không bao giờ** dưới 3 Pod sẵn sàng. Kết hợp lại: tạo 1 Pod mới, đợi nó sẵn sàng, rồi mới tắt 1 Pod cũ. Mặc định là 25%/25%; với 3 replica, Kubernetes làm tròn `maxSurge` **lên** (1) và `maxUnavailable` **xuống** (0), nên kết quả giống trên. Viết rõ ra vẫn tốt hơn để người đọc khỏi phải tính. Chi tiết timeline ở [G6.06](06-chien-luoc-deploy.md).

**(5) `template`**: khuôn để tạo Pod. **Bất kỳ** thay đổi nào trong `template` (image, biến môi trường, nhãn, probe) đều tạo ra một **phiên bản mới** và kích hoạt rolling update. Đổi `replicas` thì không, vì nó nằm ngoài template.

**(6) `terminationGracePeriodSeconds: 45`**: khi tắt Pod, cho tối đa 45 giây (tính cả thời gian `preStop`) để tắt êm trước khi bị giết bằng SIGKILL. Mặc định 30. Mục 9.

**(7) `securityContext`**: chạy container bằng user không phải root. Dockerfile của TicketHub ([G6.01](01-docker.md)) tạo user `app` có uid `10001` và `USER app`. Nếu chỉ đặt `runAsNonRoot: true` mà không có `runAsUser`, kubelet thấy image khai báo user bằng **tên** (`app`) chứ không phải **số**, không kiểm chứng được đó không phải root, và từ chối chạy container với lỗi kiểu `image has non-numeric user (app), cannot verify user is non-root`. Đặt `runAsUser: 10001` giải quyết.

**(8) `image`**: dùng tag **bất biến** theo SHA commit (`sha-5b45b3b`), không dùng `latest`. Với `latest`, "image nào đang chạy" phụ thuộc lúc nào node kéo image, và `rollout undo` không quay lại được phiên bản cũ thật sự. Chuỗi có `<owner>` để trong ngoặc kép cho rõ là một chuỗi; khi dùng thật, thay bằng tên tài khoản GitHub.

**(9) `envFrom`**: nạp **mọi khóa** của ConfigMap và Secret thành biến môi trường. Muốn chọn từng khóa thì dùng `env` với `valueFrom.configMapKeyRef` / `secretKeyRef`. Lưu ý quan trọng: biến môi trường được đọc **một lần khi container khởi động**. Sửa ConfigMap **không** làm Pod đang chạy thấy giá trị mới; phải khởi động lại (`kubectl rollout restart deployment/tickethub-api`).

**(10) `resources`**:
- `requests`: **lượng tài nguyên đặt trước**. Scheduler chỉ xếp Pod vào node còn đủ phần chưa đặt. `cpu: 250m` là 250 millicore = 1/4 nhân. `memory: 768Mi` là 768 mebibyte (`Mi` = 1024×1024 byte; `M` = 1.000.000 byte, khác nhau).
- `limits`: **trần**. Vượt trần **RAM** thì container bị kernel giết (**OOMKilled**, mã thoát 137). Vượt trần **CPU** thì bị **bóp băng thông** (throttle), chạy chậm đi chứ không chết.
- Ở đây đặt RAM `requests = limits` (Pod không bao giờ chiếm RAM nhiều hơn phần đã đặt, nên không làm node hết RAM), và **không** đặt trần CPU (JVM khởi động cần nhiều CPU trong thời gian ngắn; trần CPU thấp làm khởi động rất chậm). Đây là một lựa chọn phổ biến, không phải luật; nhiều đội vẫn đặt trần CPU.
- Dockerfile đã có `-XX:MaxRAMPercentage=75`, nên heap tối đa khoảng 576 MiB trong giới hạn 768 MiB, chừa phần còn lại cho bộ nhớ ngoài heap.

**(11) Ba probe**: mục 8 giải thích riêng. `port: http` tham chiếu **tên** cổng khai báo ở `ports`, nên đổi số cổng chỉ phải sửa một chỗ.

**(12) `preStop`**: chạy `sleep 10` trước khi container nhận tín hiệu tắt. Nghe vô lý, nhưng nó chặn một kiểu rơi request khi deploy. Mục 9.

### 5.5. Service: địa chỉ ổn định cho một nhóm Pod

Pod đến rồi đi, mỗi Pod một IP mới. Ai muốn gọi TicketHub (Ingress, hay một service khác) cần **một địa chỉ không đổi**.

```yaml
apiVersion: v1
kind: Service
metadata:
  name: tickethub-api
  namespace: tickethub-staging
spec:
  type: ClusterIP
  selector:
    app: tickethub-api
  ports:
    - name: http
      port: 80           # cổng của Service
      targetPort: http   # cổng trên Pod (tên "http" → 8080)
```

- `selector`: Service gom mọi Pod có nhãn `app: tickethub-api` **và đang Ready**.
- `type: ClusterIP` (mặc định): Service có một **IP ảo** chỉ dùng được bên trong cụm, và một **tên DNS**: `tickethub-api.tickethub-staging.svc.cluster.local` (trong cùng namespace gọi tắt `tickethub-api` là đủ).
- Các loại khác: `NodePort` (mở một cổng trên mọi node), `LoadBalancer` (yêu cầu cloud tạo load balancer thật, như ALB/NLB ở [G6.04](04-cloud.md)).

**Bên trong:** IP ảo của Service không gắn vào máy nào cả. Một controller liên tục ghi danh sách IP của các Pod sẵn sàng vào object **EndpointSlice**. `kube-proxy` trên **mỗi node** đọc EndpointSlice và cài luật chuyển gói tin (iptables, IPVS hoặc nftables tùy cấu hình): "gói tin tới IP ảo này cổng 80 → đổi đích thành một trong các IP Pod này, cổng 8080". Vì vậy Pod nào bị loại khỏi EndpointSlice (không Ready) là ngừng nhận request.

### 5.6. Ingress: cửa vào HTTP từ bên ngoài

```yaml
apiVersion: networking.k8s.io/v1
kind: Ingress
metadata:
  name: tickethub-api
  namespace: tickethub-staging
spec:
  ingressClassName: nginx
  tls:
    - hosts:
        - staging.tickethub.example
      secretName: tickethub-tls        # Secret chứa chứng chỉ TLS
  rules:
    - host: staging.tickethub.example
      http:
        paths:
          - path: /
            pathType: Prefix           # khớp "/" và mọi đường dẫn bắt đầu bằng "/"
            backend:
              service:
                name: tickethub-api
                port:
                  name: http
```

- Ingress là **luật định tuyến HTTP**: tên miền nào, đường dẫn nào → Service nào; có TLS hay không.
- **Bản thân object Ingress không làm gì cả.** Phải có một **Ingress controller** (một chương trình chạy trong cụm, ví dụ dựa trên NGINX, Traefik, hoặc controller của cloud như AWS Load Balancer Controller) đọc các Ingress và cấu hình proxy thật. `ingressClassName` chọn controller nào xử lý. Quên cài controller là lỗi kinh điển: tạo Ingress xong, không có gì xảy ra, không báo lỗi.
- `pathType` bắt buộc: `Prefix`, `Exact`, hoặc `ImplementationSpecific`.

> 💡 **Cập nhật hệ sinh thái:** API Ingress vẫn được hỗ trợ nhưng đã "đóng băng" (không thêm tính năng). Hướng mới của cộng đồng là **Gateway API** (các object `Gateway`, `HTTPRoute`), linh hoạt hơn cho canary theo trọng số ([G6.06](06-chien-luoc-deploy.md)). Dự án controller phổ biến **ingress-nginx** cũng đã được thông báo nghỉ hưu. Khi bắt đầu dự án mới, hãy kiểm tra tài liệu hiện hành trên kubernetes.io trước khi chọn controller.

> ✅ **Tự kiểm tra 5:** Bạn sửa nhãn trong `template.metadata.labels` thành `app: tickethub` nhưng giữ nguyên `selector` và Service. Chuyện gì xảy ra khi `apply`?
> <details><summary>Đáp án</summary>API server <b>từ chối</b> Deployment, vì selector <code>app: tickethub-api</code> không khớp nhãn của template. Nếu bạn sửa cả selector, lại bị từ chối vì selector của <code>apps/v1</code> không đổi được. Còn nếu sửa được, Service (vẫn chọn <code>app: tickethub-api</code>) sẽ không còn tìm thấy Pod nào: mọi request đều lỗi. Nhãn là "keo dán"; đổi nhãn phải đổi đồng bộ mọi chỗ chọn theo nó.</details>

---

## 6. Chuyện gì xảy ra khi bạn gõ `kubectl apply`

Đây là phần quan trọng nhất của Phần A. Hiểu nó thì bạn tự đoán được hầu hết lỗi.

```bash
kubectl apply -f infra/k8s/tickethub.yaml
```

Giả sử cụm có 2 node, chưa có gì của TicketHub. Ta theo **Deployment** (ConfigMap, Secret, Service được tạo cùng lúc, đơn giản hơn).

### Bước 1: kubectl gửi yêu cầu tới API server

`kubectl` đọc file, tách từng object, và với mỗi object gửi một yêu cầu HTTPS tới API server (tạo mới nếu chưa có, vá nếu đã có). Với cách apply mặc định, kubectl lưu nội dung bạn đã apply vào một annotation `kubectl.kubernetes.io/last-applied-configuration` để lần sau tính được bạn đã **bỏ** trường nào.

### Bước 2: API server kiểm tra rồi ghi vào etcd

```
yêu cầu ─► xác thực (bạn là ai?) ─► phân quyền RBAC (bạn được tạo Deployment trong namespace này?)
        ─► admission (bộ kiểm tra/bổ sung: điền giá trị mặc định, áp chính sách)
        ─► kiểm tra schema (selector khớp template? kiểu dữ liệu đúng?)
        ─► ghi vào etcd ─► trả "deployment.apps/tickethub-api created"
```

Lúc kubectl in `created`, **chưa có container nào chạy cả**. Mới chỉ có một bản ghi "mong muốn" trong etcd.

| Object | Trạng thái |
|---|---|
| Deployment `tickethub-api` | Có, `replicas: 3`, chưa có gì bên dưới |

### Bước 3: Deployment controller tạo ReplicaSet

Deployment controller (trong `kube-controller-manager`) đang **watch** các Deployment. Nó thấy Deployment mới chưa có **ReplicaSet** nào ứng với template hiện tại, nên tạo một ReplicaSet tên `tickethub-api-<hash>`, trong đó `<hash>` là băm của template (gọi là `pod-template-hash`, ví dụ `7d4b9c8f6`).

**ReplicaSet** có đúng một việc: giữ đúng N Pod khớp với template của nó. **Deployment** đứng trên một tầng: quản lý **nhiều** ReplicaSet (mỗi phiên bản template một cái) để làm rolling update và rollback. Bạn gần như không bao giờ tự tạo ReplicaSet.

```
Deployment tickethub-api (replicas 3)
   └── ReplicaSet tickethub-api-7d4b9c8f6 (desired 3, current 0)
```

### Bước 4: ReplicaSet controller tạo 3 Pod

ReplicaSet controller thấy "mong muốn 3, có 0", tạo **3 object Pod** từ template. Tên Pod = tên ReplicaSet + hậu tố ngẫu nhiên. Các Pod chưa được gán vào node nào (`spec.nodeName` trống).

```bash
$ kubectl get pods -n tickethub-staging
NAME                             READY   STATUS    RESTARTS   AGE
tickethub-api-7d4b9c8f6-2xkqp    0/1     Pending   0          1s
tickethub-api-7d4b9c8f6-9tjwm    0/1     Pending   0          1s
tickethub-api-7d4b9c8f6-x2k9p    0/1     Pending   0          1s
```

### Bước 5: Scheduler chọn node

Scheduler watch các Pod chưa có node. Với mỗi Pod:

1. **Lọc (filter):** loại node không đủ tài nguyên **chưa đặt trước** cho `requests` (250m CPU, 768Mi RAM), node có taint mà Pod không chịu, v.v.
2. **Chấm điểm (score):** ưu tiên node cân bằng tải hơn, rải các bản sao ra nhiều node.
3. **Gán (bind):** ghi `spec.nodeName: node-1` vào Pod qua API server.

Nếu **không node nào** qua được bước lọc, Pod nằm mãi ở `Pending`, và `kubectl describe pod` hiện sự kiện kiểu `FailedScheduling ... 0/2 nodes are available: 2 Insufficient memory`. Đó là lý do `requests` phải thực tế: đặt quá cao thì không xếp được, đặt quá thấp thì node bị nhồi quá tải.

### Bước 6: Kubelet chạy container

Kubelet trên `node-1` watch các Pod có `nodeName: node-1`, thấy Pod mới, và:

1. Gọi container runtime (containerd) qua giao diện **CRI** để **kéo image** (STATUS: `ContainerCreating`; nếu kéo lỗi: `ErrImagePull`, rồi `ImagePullBackOff`).
2. Tạo "vỏ" mạng cho Pod; plugin mạng (**CNI**) cấp cho Pod một **IP riêng**. Mọi container trong cùng Pod chia sẻ IP này và nói chuyện với nhau qua `localhost`.
3. Bơm biến môi trường từ ConfigMap/Secret. Nếu ConfigMap hay Secret **không tồn tại**, container không tạo được (`CreateContainerConfigError`).
4. Chạy container, báo trạng thái về API server.

```bash
NAME                             READY   STATUS    RESTARTS   AGE
tickethub-api-7d4b9c8f6-2xkqp    0/1     Running   0          8s
...
```

`Running` nhưng `READY 0/1`: tiến trình đã chạy, nhưng **chưa sẵn sàng nhận request**. Spring Boot còn đang khởi động.

### Bước 7: Probe, rồi mới có traffic

Kubelet chạy **startup probe** mỗi 5 giây. Khi nó thành công (app khởi động xong), kubelet bắt đầu chạy **readiness** và **liveness**. Readiness thành công → Pod có điều kiện `Ready=True` → controller EndpointSlice thêm IP của Pod vào EndpointSlice của Service → kube-proxy trên mọi node cập nhật luật → **request bắt đầu tới Pod**.

```bash
$ kubectl get deploy,rs,pods -n tickethub-staging
NAME                            READY   UP-TO-DATE   AVAILABLE   AGE
deployment.apps/tickethub-api   3/3     3            3           40s

NAME                                       DESIRED   CURRENT   READY   AGE
replicaset.apps/tickethub-api-7d4b9c8f6    3         3         3       40s

NAME                                 READY   STATUS    RESTARTS   AGE
pod/tickethub-api-7d4b9c8f6-2xkqp    1/1     Running   0          40s
pod/tickethub-api-7d4b9c8f6-9tjwm    1/1     Running   0          40s
pod/tickethub-api-7d4b9c8f6-x2k9p    1/1     Running   0          40s
```

### Tổng kết bảy bước

| Bước | Ai làm | Kết quả nhìn thấy |
|---|---|---|
| 1–2 | kubectl → API server → etcd | `deployment.apps/tickethub-api created` |
| 3 | Deployment controller | Có ReplicaSet `…-7d4b9c8f6` |
| 4 | ReplicaSet controller | 3 Pod `Pending` |
| 5 | Scheduler | Pod có `nodeName` (hoặc kẹt `Pending` + sự kiện `FailedScheduling`) |
| 6 | Kubelet + containerd + CNI | `ContainerCreating` → `Running`, `0/1` |
| 7 | Kubelet (probe) + EndpointSlice + kube-proxy | `1/1`, Service có endpoint, nhận request |

Mỗi thành phần chỉ làm **một việc nhỏ**, đọc và ghi qua API server. Không ai điều phối tổng. Đó là lý do hệ thống chịu lỗi tốt: scheduler khởi động lại thì chỉ cần đọc lại trạng thái từ API server và làm tiếp.

> ✅ **Tự kiểm tra 6:** Bạn apply và thấy cả 3 Pod ở `Pending` mãi. Đây là lỗi ở bước nào, và lệnh nào cho bạn biết lý do?
> <details><summary>Đáp án</summary>Bước 5: scheduler không tìm được node phù hợp (thường do <code>requests</code> quá lớn so với node, hoặc cụm chưa có node nào sẵn sàng). <code>kubectl describe pod &lt;tên&gt;</code> → phần <code>Events</code> cuối cùng có dòng <code>FailedScheduling</code> nói rõ lý do, ví dụ <code>Insufficient memory</code>. (Nếu Pod đã có node nhưng kẹt ở <code>ContainerCreating</code> thì là bước 6: xem sự kiện kéo image, gắn volume.)</details>

---

## 7. Khi Pod gặp sự cố: Kubernetes làm gì?

### 7.1. Phân biệt hai chuyện hay bị nhầm

- **Container khởi động lại (restart):** cùng một Pod, cùng tên, cùng IP, cột `RESTARTS` tăng lên. Do **kubelet** trên node làm.
- **Pod bị thay (replace):** Pod cũ biến mất, ReplicaSet tạo Pod **mới**, tên mới, IP mới, có thể ở node khác. Do **controller** làm.

### 7.2. Kịch bản A: app thoát vì lỗi cấu hình (CrashLoopBackOff)

Giả sử Secret thiếu `DB_PASSWORD`. Spring Boot không kết nối được DB, ném exception, tiến trình thoát với mã 1 sau khoảng 8 giây.

Pod có `restartPolicy: Always` (mặc định cho Pod của Deployment), nên kubelet khởi động lại container, nhưng **chờ lâu dần** giữa các lần (backoff theo cấp số nhân: 10 giây, 20 giây, 40 giây… tối đa 5 phút) để không đốt CPU vô ích:

| Thời điểm (xấp xỉ) | Chuyện gì xảy ra | `kubectl get pod` hiện |
|---|---|---|
| t = 0 | Container chạy | `Running`, RESTARTS 0 |
| t ≈ 8s | Thoát mã 1 | `Error` |
| ≈ +10s | Kubelet chạy lại | `Running`, RESTARTS 1 |
| ≈ +8s | Thoát | `CrashLoopBackOff` (đang chờ 20s) |
| ≈ +20s | Chạy lại | RESTARTS 2 |
| ... | chờ 40s, 80s, 160s, rồi mỗi lần tối đa 300s | `CrashLoopBackOff`, RESTARTS tăng dần |

`CrashLoopBackOff` **không phải nguyên nhân**, chỉ là triệu chứng "nó cứ chết, tôi đang chờ trước khi thử lại". Nguyên nhân nằm trong log của **lần chạy vừa chết**:

```bash
kubectl logs tickethub-api-7d4b9c8f6-2xkqp -n tickethub-staging --previous
kubectl describe pod tickethub-api-7d4b9c8f6-2xkqp -n tickethub-staging
#   Last State: Terminated   Reason: Error   Exit Code: 1
```

Nếu container chạy ổn định đủ lâu (10 phút), bộ đếm backoff được đặt lại.

### 7.3. Kịch bản B: hết RAM (OOMKilled)

Lúc Rock Night mở bán, một lỗi làm app giữ quá nhiều object trong bộ nhớ. Tổng bộ nhớ tiến trình vượt `limits.memory` (768Mi). Kernel giết tiến trình ngay lập tức.

```
Last State:  Terminated
  Reason:    OOMKilled
  Exit Code: 137          ← 128 + 9 (bị giết bằng tín hiệu SIGKILL)
```

Kubelet khởi động lại container như kịch bản A. Không có log "lỗi" nào của Java, vì tiến trình bị giết từ bên ngoài, không kịp in gì. Cách điều tra: theo dõi bộ nhớ theo thời gian (M6, [G7.02](../gd7-giam-sat/02-metrics-tracing.md)), kiểm tra heap có vừa trong giới hạn không. Nếu thấy `java.lang.OutOfMemoryError` trong log thay vì `OOMKilled`, nghĩa là **heap** đầy (JVM tự báo) chứ không phải cả container vượt giới hạn: hai vấn đề khác nhau.

### 7.4. Kịch bản C: app treo, liveness thất bại

Một deadlock ([G0.15](../gd0-nen-tang/15-concurrency.md)) làm mọi thread xử lý request bị kẹt. Tiến trình vẫn sống, nhưng `/actuator/health/liveness` không trả lời.

- Liveness: mỗi 10 giây, thất bại 3 lần liên tiếp → kubelet **giết container và chạy lại** (cùng Pod). Mất khoảng 30 giây để phát hiện.
- Readiness (mỗi 5 giây, 3 lần) phát hiện sớm hơn: Pod bị **loại khỏi Service** sau khoảng 15 giây, ngừng nhận request mới.

### 7.5. Kịch bản D: readiness thất bại, liveness vẫn ổn

Redis tạm mất kết nối. Nếu readiness của TicketHub có kiểm tra Redis (thông qua health group của Actuator), Pod chuyển `READY 0/1` → bị loại khỏi Service → **không bị khởi động lại**. Khi Redis trở lại, readiness thành công, Pod nhận request tiếp. Đây đúng là hành vi mong muốn: khởi động lại app không chữa được Redis.

### 7.6. Kịch bản E: cả một node chết

```
03:12:00  node-2 mất điện. Kubelet ngừng gửi "nhịp tim" (heartbeat) về API server.
03:12:4x  Node controller không nhận nhịp tim quá thời hạn → đánh dấu node-2 NotReady.
          Pod trên node-2 bị đánh dấu không Ready → bị loại khỏi Service ngay.
03:17:xx  Sau thời gian chịu đựng mặc định khoảng 5 phút, Pod trên node-2 bị đuổi (evict).
          ReplicaSet thấy thiếu Pod → tạo Pod mới → scheduler đặt vào node-1.
```

Hai bài học: (1) **có nhiều replica trên nhiều node** thì người dùng gần như không thấy gì, vì các Pod còn lại vẫn phục vụ; (2) nếu chỉ có 1 replica, phải chờ vài phút mới có Pod thay thế. Đó là lý do `replicas` ≥ 2 cho mọi thứ quan trọng.

### 7.7. Bảng tra triệu chứng

| `STATUS` / dấu hiệu | Nghĩa là | Xem ở đâu |
|---|---|---|
| `Pending` lâu | Không xếp được lên node | `describe pod` → `FailedScheduling` |
| `ErrImagePull` / `ImagePullBackOff` | Kéo image lỗi: sai tên/tag, registry riêng chưa có quyền | `describe pod` → Events |
| `CreateContainerConfigError` | Thiếu ConfigMap/Secret được tham chiếu | `describe pod` |
| `CrashLoopBackOff` | Container cứ chết rồi chạy lại | `logs --previous`, `Exit Code` |
| `OOMKilled`, exit 137 | Vượt giới hạn RAM | `describe pod`, đồ thị bộ nhớ |
| `Running` nhưng `0/1` mãi | Readiness không bao giờ thành công | `describe pod` → `Readiness probe failed`, log app |
| `RESTARTS` tăng đều dù không crash | Liveness thất bại → bị giết | `describe pod` → `Liveness probe failed` |

---

## 8. Ba loại probe: chọn đúng, đặt đúng

### 8.1. Ví dụ đời thường: nhân viên ca mới

- **Startup:** "Bạn đã thay đồng phục, vào vị trí chưa?" Chưa xong thì chưa hỏi gì khác, và **cho đủ thời gian** để thay.
- **Readiness:** "Bạn có đang nhận khách được không?" Đang bận kiểm kho thì treo biển "tạm nghỉ", khách đi quầy khác. Không ai bị đuổi việc.
- **Liveness:** "Bạn còn tỉnh không?" Gọi mãi không trả lời thì gọi người thay ca.

### 8.2. Định nghĩa và hệ quả

| Probe | Câu hỏi | Thất bại thì | Chạy khi nào |
|---|---|---|---|
| **startupProbe** | Đã khởi động xong chưa? | Hết `failureThreshold` lần → giết container, chạy lại | Đầu tiên; **tắt** hai probe kia cho tới khi thành công |
| **readinessProbe** | Có nhận request được không? | Loại khỏi Service (không giết) | Suốt đời container |
| **livenessProbe** | Tiến trình còn hoạt động không? | Giết container, chạy lại | Suốt đời container |

### 8.3. Tính thời gian trong manifest của TicketHub

- Startup: `periodSeconds: 5` × `failureThreshold: 24` = **120 giây** tối đa để Spring Boot khởi động. Đủ rộng cho cả lúc node chậm.
- Liveness: 10 giây × 3 = khoảng **30 giây** treo mới bị giết.
- Readiness: 5 giây × 3 = khoảng **15 giây** lỗi mới bị loại khỏi Service.

Vì sao cần startup probe? Trước khi có nó, người ta đặt `initialDelaySeconds: 60` cho liveness. Hôm nào khởi động mất 70 giây (node bận, cache lạnh), liveness giết app ở giây 60–90, app khởi động lại từ đầu, lại bị giết... một vòng lặp chết. Startup probe tách "đang khởi động" khỏi "bị treo".

### 8.4. Sai lầm kinh điển: liveness kiểm tra database

Giả sử liveness gọi `/actuator/health` (mặc định gồm **cả** kiểm tra DB). Rock Night mở bán, PostgreSQL chậm vì quá tải trong 40 giây:

```
t=0     DB chậm. Health check của mọi Pod báo DOWN.
t≈30s   Liveness thất bại 3 lần ở CẢ 10 Pod → kubelet giết CẢ 10 Pod.
t≈30s+  10 JVM khởi động lại cùng lúc: không Pod nào phục vụ được → sập toàn bộ.
        Khi DB hồi phục, 10 Pod cùng mở connection pool mới → dồn tải vào DB → DB lại chậm.
```

Một sự cố **bên ngoài** (DB chậm) bị khuếch đại thành sập toàn hệ thống. Nguyên tắc:
- **Liveness chỉ kiểm tra chính tiến trình** (`/actuator/health/liveness` của Spring Boot mặc định không gồm DB).
- Phụ thuộc bên ngoài (DB, Redis) nếu kiểm tra thì đặt ở **readiness**, và cân nhắc kỹ: nếu DB chết thì mọi Pod đều không Ready, Service không còn endpoint nào. Có khi trả lỗi nhanh có kiểm soát còn tốt hơn ([G7.03](../gd7-giam-sat/03-health-alerting.md)).

Spring Boot tự bật hai nhóm `liveness`/`readiness` khi phát hiện đang chạy trên Kubernetes; chạy nơi khác thì bật bằng `management.endpoint.health.probes.enabled=true`.

---

## 9. Tắt Pod êm: preStop và graceful shutdown

Khi Pod bị tắt (deploy, scale xuống, node bị rút), Kubernetes làm **hai việc song song**:

```
            Pod được đánh dấu "Terminating"
                 │
   ┌─────────────┴──────────────────────────┐
   ▼                                        ▼
 Nhánh mạng:                              Nhánh container (kubelet):
 EndpointSlice bỏ IP của Pod              1. chạy preStop (sleep 10)
 → kube-proxy ở MỌI node cập nhật luật    2. gửi SIGTERM cho tiến trình
 → Ingress controller cập nhật upstream   3. đợi; quá terminationGracePeriodSeconds
   (mất từ vài trăm ms tới vài giây)         (45s, tính từ đầu bước 1) → SIGKILL
```

Vấn đề: nếu không có `preStop`, SIGTERM có thể tới **trước khi** mọi node và Ingress controller kịp bỏ Pod khỏi danh sách. App đã ngừng nhận kết nối mới, nhưng vẫn có request được gửi tới → khách thấy lỗi kết nối **trong lúc deploy**. `sleep 10` cho nhánh mạng 10 giây để cập nhật xong rồi mới bắt đầu tắt app.

Sau đó, SIGTERM tới Spring Boot. Với **graceful shutdown** (mặc định bật từ Spring Boot 3.4; bản cũ hơn đặt `server.shutdown=graceful`), app ngừng nhận request mới, chờ request đang xử lý xong trong tối đa `spring.lifecycle.timeout-per-shutdown-phase` (mặc định 30 giây), rồi thoát.

Kiểm tra ngân sách thời gian: `10 (preStop) + 30 (shutdown) = 40 < 45 (grace period)`. Nếu tổng vượt grace period, Pod bị SIGKILL giữa chừng và request đang chạy bị cắt.

> 💡 `command: ["sh", "-c", "sleep 10"]` cần image có `sh`. Image `eclipse-temurin` dựa trên Ubuntu nên có. Image tối giản kiểu distroless không có shell; các bản Kubernetes mới có action `sleep` riêng cho `preStop`, xem tài liệu "Container Lifecycle Hooks" của phiên bản cụm bạn dùng.

---

## 10. Bộ đồ nghề còn lại

### 10.1. Lệnh `kubectl` dùng hằng ngày

```bash
kubectl get pods -n tickethub-staging -o wide          # thêm cột IP, node
kubectl describe pod <tên> -n tickethub-staging        # cấu hình + Events: đọc phần này ĐẦU TIÊN khi có lỗi
kubectl logs -f deploy/tickethub-api -n tickethub-staging           # log của một Pod thuộc Deployment
kubectl logs <tên> --previous -n tickethub-staging     # log của lần chạy vừa chết
kubectl get events -n tickethub-staging --sort-by=.metadata.creationTimestamp
kubectl port-forward svc/tickethub-api 8080:80 -n tickethub-staging # gọi thử từ máy bạn: localhost:8080
kubectl exec -it <tên> -n tickethub-staging -- sh      # vào trong container (nếu image có shell)
kubectl rollout status deployment/tickethub-api -n tickethub-staging
kubectl rollout history deployment/tickethub-api -n tickethub-staging
kubectl rollout undo deployment/tickethub-api -n tickethub-staging  # về ReplicaSet trước
kubectl rollout restart deployment/tickethub-api -n tickethub-staging # nạp lại ConfigMap/Secret
```

Gõ `-n tickethub-staging` mãi thì mệt; đặt namespace mặc định: `kubectl config set-context --current --namespace=tickethub-staging`.

### 10.2. `kubectl rollout undo` làm gì bên trong?

Mỗi phiên bản template có một ReplicaSet riêng, và các ReplicaSet cũ được giữ lại với `replicas: 0` (tối đa `revisionHistoryLimit`). `undo` chỉ đơn giản là chép template của ReplicaSet trước vào Deployment. Deployment controller thấy template đổi → rolling update về ReplicaSet cũ. Không build lại gì; image cũ phải **còn** trong registry.

### 10.3. HorizontalPodAutoscaler (HPA)

```yaml
apiVersion: autoscaling/v2
kind: HorizontalPodAutoscaler
metadata:
  name: tickethub-api
  namespace: tickethub-staging
spec:
  scaleTargetRef:
    apiVersion: apps/v1
    kind: Deployment
    name: tickethub-api
  minReplicas: 3
  maxReplicas: 10
  metrics:
    - type: Resource
      resource:
        name: cpu
        target:
          type: Utilization
          averageUtilization: 70     # 70% của requests.cpu (250m) ≈ 175m mỗi Pod
```

HPA định kỳ đọc mức dùng CPU (cần cài **metrics-server**), so với mục tiêu, rồi sửa `replicas` của Deployment. "Utilization" tính theo **requests**, nên không có `requests.cpu` thì HPA theo CPU không hoạt động. Lưu ý thực tế cho flash sale: HPA phản ứng sau khi tải đã tăng, và Pod Java cần vài chục giây mới sẵn sàng. Với giờ mở bán biết trước, **scale sẵn** trước giờ G thường hiệu quả hơn chờ HPA (M8, [G9.01](../gd9-system-design/01-scale.md)).

### 10.4. Đóng gói và đồng bộ manifest

- **Kustomize** (có sẵn trong `kubectl apply -k`): một bộ manifest gốc + các lớp phủ theo môi trường (staging đổi `replicas`, production đổi image tag).
- **Helm**: đóng gói manifest thành "chart" có template và biến; tiện để cài phần mềm của người khác (PostgreSQL, ingress controller).
- **GitOps** (Argo CD, Flux): một controller trong cụm liên tục so cụm với manifest trong git và đồng bộ. Lại là vòng lặp điều chỉnh, lần này "mong muốn" nằm trong git.

### 10.5. Chạy thử ở máy

**kind** (Kubernetes in Docker) dựng một cụm trong vài container Docker; **minikube** tương tự; Docker Desktop cũng có tùy chọn bật Kubernetes. Mục 18 có bài thực hành với kind.

---

# PHẦN B — TERRAFORM

## 11. Bài toán: hạ tầng tạo bằng tay

### 11.1. Tình huống

Bạn dựng staging của [G6.04](04-cloud.md) bằng cách bấm trên console: VPC, 4 subnet, route table, 4 security group, RDS, S3, ALB, ECS, 3 role IAM. Mất hai buổi tối. Ba tuần sau:

- Hôm debug, bạn mở tạm SG `db` cho IP nhà mình. Quên đóng.
- Cần dựng production "giống staging". Không ai nhớ đã tích những ô nào.
- Lỡ xóa nhầm route table. Staging chết, phải dò lại từng màn hình.
- Người review hỏi "staging cấu hình gì?". Câu trả lời duy nhất là ảnh chụp màn hình.

Hạ tầng kiểu này gọi là **snowflake**: mỗi cái một kiểu, không tái tạo được.

### 11.2. Infrastructure as Code (IaC)

**IaC** là mô tả hạ tầng bằng file văn bản, lưu trong git, và dùng công cụ để biến mô tả đó thành tài nguyên thật.

| Lợi ích | Vì sao |
|---|---|
| Review được | Thay đổi hạ tầng đi qua PR như code; người review đọc được "SG db mở 5432 cho ai" |
| Tái tạo được | Dựng staging mới, hay production giống staging, bằng một lệnh |
| Có lịch sử | Ai đổi gì, khi nào, vì sao: `git log` |
| Xóa sạch được | `terraform destroy` khi không dùng → không còn tài nguyên mồ côi tốn tiền |

**Terraform** (của HashiCorp) là công cụ IaC phổ biến nhất, dùng được với hầu hết cloud. Năm 2023 Terraform đổi giấy phép sang BSL (không còn là mã nguồn mở theo định nghĩa OSI); cộng đồng tách ra **OpenTofu** (thuộc Linux Foundation), cú pháp gần như tương thích. Các lựa chọn khác: **Pulumi** (viết hạ tầng bằng ngôn ngữ lập trình như TypeScript, Java), **CloudFormation**/**CDK** (riêng AWS), **Ansible** (thiên về cấu hình bên trong máy hơn là tạo tài nguyên cloud).

---

## 12. Khái niệm cốt lõi của Terraform

Terraform dùng ngôn ngữ **HCL** (HashiCorp Configuration Language), lưu trong các file `.tf`. Mọi file `.tf` trong **một thư mục** được gộp lại thành một cấu hình (gọi là một **module**; thư mục bạn chạy lệnh là **root module**).

### 12.1. Các khối chính

```hcl
terraform {                              # cấu hình cho chính Terraform
  required_version = ">= 1.11"
  required_providers {
    aws = {
      source  = "hashicorp/aws"          # lấy từ Terraform Registry
      version = "~> 6.0"                 # mọi bản 6.x, không lên 7.0
    }
  }
}

provider "aws" {                         # cấu hình provider: region nào, tag mặc định gì
  region = "ap-southeast-1"
}

variable "env" {                         # tham số đầu vào
  type    = string
  default = "staging"
}

resource "aws_s3_bucket" "tickets" {     # một tài nguyên cần tồn tại
  bucket = "tickethub-${var.env}-tickets-123456789012"
}

data "aws_caller_identity" "current" {}  # ĐỌC thông tin có sẵn, không tạo gì

output "tickets_bucket" {                # giá trị in ra sau khi apply
  value = aws_s3_bucket.tickets.bucket
}
```

Đọc kỹ cú pháp:

- Khối có dạng `loại "nhãn1" "nhãn2" { ... }`. Với `resource`, nhãn 1 là **kiểu tài nguyên** (`aws_s3_bucket`, tiền tố `aws_` cho biết provider), nhãn 2 là **tên cục bộ** do bạn đặt (`tickets`). Tên cục bộ chỉ dùng trong Terraform, không phải tên trên AWS.
- **Địa chỉ** của tài nguyên là `kiểu.tên`: `aws_s3_bucket.tickets`. Thuộc tính: `aws_s3_bucket.tickets.bucket`, `aws_s3_bucket.tickets.arn`.
- Bên trong khối: `tên = giá_trị` (dấu bằng, **không** phải dấu hai chấm như YAML). Chuỗi dùng **ngoặc kép**. `${...}` chèn biểu thức vào chuỗi.
- Map viết `{ khóa = giá_trị }`, danh sách viết `["a", "b"]`.
- `~> 6.0` là ràng buộc phiên bản "cho phép tăng số cuối cùng được ghi": `>= 6.0, < 7.0`.

### 12.2. Provider: cầu nối tới API thật

Terraform lõi không biết gì về AWS. **Provider** là plugin (một chương trình riêng) biết cách gọi API của một nền tảng: tạo bucket thì gọi API nào, đọc trạng thái bucket ra sao. Có provider cho AWS, GCP, Azure, Kubernetes, GitHub, Cloudflare...

`terraform init` tải provider về thư mục `.terraform/` và ghi phiên bản chính xác cùng mã băm vào **`.terraform.lock.hcl`**. **Commit file lock này** (giống lock file của npm): mọi người và CI dùng đúng cùng một bản provider. Còn thư mục `.terraform/` thì đưa vào `.gitignore`.

### 12.3. Tham chiếu tạo ra đồ thị phụ thuộc

```hcl
resource "aws_vpc_security_group_ingress_rule" "db_from_app" {
  security_group_id            = aws_security_group.db.id    # cần SG db tồn tại trước
  referenced_security_group_id = aws_security_group.app.id   # cần SG app tồn tại trước
  ...
}
```

Bạn **không** viết thứ tự tạo. Terraform đọc các tham chiếu (`aws_security_group.db.id`) và dựng một **đồ thị có hướng không chu trình** (DAG): luật SG phụ thuộc hai SG, hai SG phụ thuộc VPC. Nó tạo theo thứ tự tô-pô của đồ thị, và chạy **song song** những gì không phụ thuộc nhau (mặc định tối đa 10 thao tác cùng lúc). Khi xóa thì đi theo thứ tự ngược lại. (Đây là ứng dụng thật của đồ thị và sắp xếp tô-pô trong [G0.11](../gd0-nen-tang/11-graph.md).)

---

## 13. Vòng làm việc: init → plan → apply, và bên trong

```bash
terraform init                  # tải provider, cấu hình backend lưu state
terraform fmt                   # định dạng code chuẩn
terraform validate              # kiểm tra cú pháp và kiểu, không gọi cloud
terraform plan -out=tfplan      # tính kế hoạch, lưu ra file
terraform apply tfplan          # thực hiện ĐÚNG kế hoạch đã lưu
terraform destroy               # xóa mọi thứ cấu hình này quản lý
```

### 13.1. `plan` làm gì từng bước

1. **Đọc cấu hình** (`.tf`) → trạng thái **mong muốn**.
2. **Đọc state** (mục 14) → danh sách tài nguyên Terraform đang quản lý, kèm ID thật trên cloud.
3. **Làm mới (refresh):** với từng tài nguyên trong state, gọi API qua provider để đọc trạng thái **thực tế** hiện giờ.
4. **So sánh** mong muốn với thực tế, sinh ra danh sách hành động.
5. In kế hoạch. **Chưa thay đổi gì cả.**

`apply` làm lại các bước đó (hoặc dùng file `tfplan` đã lưu), hỏi xác nhận, rồi thực hiện theo đồ thị, cập nhật state sau mỗi tài nguyên.

### 13.2. Đọc kết quả `plan`

Lần đầu chạy với cấu hình ở mục 15 (minh họa, đã rút gọn):

```
Terraform will perform the following actions:

  # aws_s3_bucket.tickets will be created
  + resource "aws_s3_bucket" "tickets" {
      + arn    = (known after apply)
      + bucket = "tickethub-staging-tickets-123456789012"
      + id     = (known after apply)
      ...
    }

  # aws_db_instance.main will be created
  + resource "aws_db_instance" "main" {
      + identifier          = "tickethub-staging"
      + instance_class      = "db.t4g.micro"
      + publicly_accessible = false
      ...
    }

Plan: 14 to add, 0 to change, 0 to destroy.
```

Bảng ký hiệu (học thuộc, vì dòng tóm tắt cuối không nói tài nguyên nào bị **thay thế**):

| Ký hiệu | Nghĩa | Mức nguy hiểm |
|---|---|---|
| `+` | tạo mới | Thấp (tốn tiền) |
| `~` | sửa tại chỗ (update in-place) | Trung bình: có thuộc tính sửa tại chỗ vẫn gây khởi động lại (đổi cỡ RDS) |
| `-/+` | **xóa rồi tạo lại** (replace) | **Cao**: với database là mất dữ liệu |
| `+/-` | tạo bản mới trước, xóa bản cũ sau (`create_before_destroy`) | Trung bình |
| `-` | xóa | Cao |
| `<=` | đọc data source | Không |

`(known after apply)` nghĩa là giá trị chỉ biết sau khi tạo (ARN, ID do AWS sinh ra).

**Thói quen bắt buộc:** đính kèm kết quả `plan` vào PR, và người review đọc **từng dòng `-/+` và `-`**.

---

## 14. State: Terraform nhớ gì, và vì sao phải bảo vệ nó

### 14.1. State là gì

Sau `apply`, Terraform ghi một file JSON gọi là **state** (`terraform.tfstate`). Nó là **bảng đối chiếu** giữa địa chỉ trong code và tài nguyên thật:

```
aws_s3_bucket.tickets  ──►  bucket "tickethub-staging-tickets-123456789012" + mọi thuộc tính đã biết
aws_db_instance.main   ──►  instance RDS có ID "db-…" + endpoint, cổng, ...
```

Vì sao cần? Vì code chỉ nói "cần một bucket tên `tickets`". Lần chạy sau, Terraform phải biết bucket đó **đã tạo rồi, ID là gì** để không tạo thêm cái nữa, và để biết khi bạn **xóa** khối `resource` khỏi code thì phải xóa tài nguyên nào trên cloud. Cloud không lưu "tài nguyên này thuộc cấu hình Terraform nào"; state lưu.

```bash
terraform state list                         # liệt kê địa chỉ đang quản lý
terraform state show aws_db_instance.main    # xem thuộc tính đã lưu
```

### 14.2. Ba vấn đề của state, và cách giải

| Vấn đề | Ví dụ | Giải pháp |
|---|---|---|
| **Chứa dữ liệu nhạy cảm dạng chữ** | Mật khẩu sinh ra, chuỗi kết nối, khóa | **Không bao giờ commit `*.tfstate` vào git.** Lưu ở backend có mã hóa, giới hạn quyền đọc |
| **Nhiều người dùng chung** | Bạn và CI cùng `apply` một lúc → hai bên ghi đè state của nhau → state hỏng | **Khóa (lock)** khi đang chạy |
| **Mất file** | State chỉ nằm trên laptop, laptop hỏng | **Backend từ xa** có versioning |

Backend từ xa phổ biến trên AWS là S3. Từ Terraform 1.10, backend S3 tự khóa bằng một file `.tflock` trong bucket (`use_lockfile = true`); cách cũ dùng thêm bảng DynamoDB để khóa đã bị đánh dấu lỗi thời.

```hcl
terraform {
  backend "s3" {
    bucket       = "tickethub-tfstate-123456789012"   # bucket riêng, bật versioning, chặn public
    key          = "staging/terraform.tfstate"        # đường dẫn state của môi trường này
    region       = "ap-southeast-1"
    encrypt      = true
    use_lockfile = true
  }
}
```

Bucket chứa state phải tạo **trước** (bằng tay hoặc bằng một cấu hình Terraform nhỏ riêng): bài toán "con gà và quả trứng" quen thuộc.

> ✅ **Tự kiểm tra 14:** Bạn chạy `terraform apply` trên laptop. Giữa chừng, CI cũng chạy `apply` trên cùng state. Với `use_lockfile = true`, chuyện gì xảy ra?
> <details><summary>Đáp án</summary>Bên tới sau không lấy được khóa và dừng với lỗi kiểu <code>Error acquiring the state lock</code>, kèm thông tin ai đang giữ khóa. Không bên nào ghi đè state của bên kia. Nếu một lần chạy bị ngắt đột ngột để lại khóa "mồ côi", dùng <code>terraform force-unlock &lt;ID&gt;</code>, nhưng chỉ khi chắc chắn không còn ai đang chạy.</details>

---

## 15. Ví dụ TicketHub: hạ tầng staging nhỏ

Mục tiêu: dựng phần **mạng + database + bucket vé** của sơ đồ [G6.04](04-cloud.md) mục 9.1 (ALB, ECS, NAT để làm bài tập). Cấu trúc thư mục (theo gợi ý `infra/` của roadmap):

```
infra/terraform/
├── modules/
│   └── network/
│       └── main.tf        # VPC, subnet, IGW, route table (tái sử dụng cho mọi môi trường)
└── staging/
    ├── main.tf            # gọi module network, tạo SG, RDS, S3
    └── .terraform.lock.hcl
```

### 15.1. Module `network`

```hcl
variable "name" {
  type = string
}

variable "cidr" {
  type    = string
  default = "10.0.0.0/16"
}

variable "azs" {
  type = list(string)
}

resource "aws_vpc" "this" {
  cidr_block           = var.cidr
  enable_dns_support   = true
  enable_dns_hostnames = true
  tags                 = { Name = var.name }
}

resource "aws_internet_gateway" "this" {
  vpc_id = aws_vpc.this.id
}

resource "aws_subnet" "public" {
  count             = length(var.azs)
  vpc_id            = aws_vpc.this.id
  availability_zone = var.azs[count.index]
  cidr_block        = cidrsubnet(var.cidr, 8, count.index + 1)
  tags              = { Name = "${var.name}-public-${count.index}" }
}

resource "aws_subnet" "private" {
  count             = length(var.azs)
  vpc_id            = aws_vpc.this.id
  availability_zone = var.azs[count.index]
  cidr_block        = cidrsubnet(var.cidr, 8, count.index + 21)
  tags              = { Name = "${var.name}-private-${count.index}" }
}

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.this.id

  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.this.id
  }
}

resource "aws_route_table_association" "public" {
  count          = length(var.azs)
  subnet_id      = aws_subnet.public[count.index].id
  route_table_id = aws_route_table.public.id
}

output "vpc_id" {
  value = aws_vpc.this.id
}

output "public_subnet_ids" {
  value = aws_subnet.public[*].id
}

output "private_subnet_ids" {
  value = aws_subnet.private[*].id
}
```

Những điểm cần hiểu:

- **`count = length(var.azs)`**: tạo **một tài nguyên cho mỗi AZ**. Với 2 AZ, có `aws_subnet.public[0]` và `aws_subnet.public[1]`; `count.index` là 0 rồi 1.
- **`cidrsubnet(var.cidr, 8, n)`**: lấy `10.0.0.0/16`, **thêm 8 bit** vào phần mạng (thành `/24`), chọn subnet thứ `n`. Tính từng bước:

  | Biểu thức | Kết quả |
  |---|---|
  | `cidrsubnet("10.0.0.0/16", 8, 1)` | `10.0.1.0/24` (public, AZ a) |
  | `cidrsubnet("10.0.0.0/16", 8, 2)` | `10.0.2.0/24` (public, AZ b) |
  | `cidrsubnet("10.0.0.0/16", 8, 21)` | `10.0.21.0/24` (private, AZ a) |
  | `cidrsubnet("10.0.0.0/16", 8, 22)` | `10.0.22.0/24` (private, AZ b) |

  Khớp đúng sơ đồ của G6.04. Bạn có thể tự thử trong `terraform console`.
- **Subnet public chỉ "public" nhờ** `aws_route_table.public` có tuyến `0.0.0.0/0` tới IGW và được gắn vào subnet bằng `aws_route_table_association` (đúng điều G6.04 mục 6.3 nói). Subnet private không gắn route table nào nên dùng route table chính của VPC, chỉ có tuyến `local`.
- **`aws_subnet.public[*].id`**: cú pháp "splat", trả về danh sách ID của mọi phần tử.
- `output` là **giao diện** của module: bên ngoài chỉ thấy `vpc_id`, `public_subnet_ids`, `private_subnet_ids`.

> 💬 **Nói thật:** module này cố ý thiếu NAT gateway (đắt, để Bài 6 tự thêm). Với dự án thật, nhiều đội dùng module cộng đồng đã kiểm chứng (ví dụ `terraform-aws-modules/vpc/aws` trên Registry) thay vì tự viết. Tự viết một lần để hiểu, sau đó cân nhắc dùng module có sẵn.

### 15.2. Root module `staging`

```hcl
terraform {
  required_version = ">= 1.11"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }

  backend "s3" {
    bucket       = "tickethub-tfstate-123456789012"
    key          = "staging/terraform.tfstate"
    region       = "ap-southeast-1"
    encrypt      = true
    use_lockfile = true
  }
}

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      project    = "tickethub"
      env        = var.env
      managed_by = "terraform"
    }
  }
}

variable "region" {
  type    = string
  default = "ap-southeast-1"
}

variable "env" {
  type    = string
  default = "staging"
}

data "aws_caller_identity" "current" {}

module "network" {
  source = "../modules/network"
  name   = "tickethub-${var.env}"
  azs    = ["ap-southeast-1a", "ap-southeast-1b"]
}

resource "aws_security_group" "app" {
  name   = "tickethub-${var.env}-app"
  vpc_id = module.network.vpc_id
}

resource "aws_security_group" "db" {
  name   = "tickethub-${var.env}-db"
  vpc_id = module.network.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "db_from_app" {
  security_group_id            = aws_security_group.db.id
  referenced_security_group_id = aws_security_group.app.id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
  description                  = "PostgreSQL chi tu app"
}

resource "aws_db_subnet_group" "db" {
  name       = "tickethub-${var.env}"
  subnet_ids = module.network.private_subnet_ids
}

resource "aws_db_instance" "main" {
  identifier                  = "tickethub-${var.env}"
  engine                      = "postgres"
  engine_version              = "17"
  instance_class              = "db.t4g.micro"
  allocated_storage           = 20
  db_name                     = "tickethub"
  username                    = "tickethub"
  manage_master_user_password = true
  db_subnet_group_name        = aws_db_subnet_group.db.name
  vpc_security_group_ids      = [aws_security_group.db.id]
  publicly_accessible         = false
  multi_az                    = false
  backup_retention_period     = 7
  skip_final_snapshot         = true
  deletion_protection         = false
}

resource "aws_s3_bucket" "tickets" {
  bucket = "tickethub-${var.env}-tickets-${data.aws_caller_identity.current.account_id}"
}

resource "aws_s3_bucket_public_access_block" "tickets" {
  bucket                  = aws_s3_bucket.tickets.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

output "db_endpoint" {
  value = aws_db_instance.main.address
}

output "tickets_bucket" {
  value = aws_s3_bucket.tickets.bucket
}
```

Đọc theo nhóm:

- **`default_tags`**: mọi tài nguyên do provider này tạo đều tự có 3 tag. Chính là hàng rào chi phí ở G6.04 mục 10.3, khỏi phải nhớ gắn tay.
- **`module "network"`**: `source` trỏ tới thư mục module; các dòng còn lại truyền giá trị cho `variable` của module. Dùng output bằng `module.network.vpc_id`.
- **Security group**: SG `app` tạo trống (luật vào từ ALB thêm sau). Luật `db_from_app` dùng **`referenced_security_group_id`**: nguồn là SG `app`, đúng "chuỗi tin cậy" của G6.04 mục 6.4. Mỗi luật là một tài nguyên riêng (`aws_vpc_security_group_ingress_rule`), cách được tài liệu provider AWS khuyến nghị thay cho khối `ingress` viết lồng trong `aws_security_group`. Một bất ngờ: khác với tạo trên console, SG tạo bằng Terraform **không có** luật "cho phép mọi kết nối ra" mặc định (provider xóa nó đi). Muốn task app gọi được DB hay ra Internet phải thêm luật ra (`aws_vpc_security_group_egress_rule`); Bài 6 nhắc lại điểm này.
- **`aws_db_subnet_group`**: gồm 2 subnet private ở 2 AZ, đúng yêu cầu của RDS.
- **`aws_db_instance`**:
  - `manage_master_user_password = true`: RDS tự sinh mật khẩu và cất trong **Secrets Manager**. Mật khẩu không nằm trong code, và cũng không nằm trong state (khác với khi bạn truyền `password = ...`).
  - `publicly_accessible = false`: endpoint chỉ phân giải ra IP riêng.
  - `skip_final_snapshot = true` và `deletion_protection = false`: cho phép `terraform destroy` xóa sạch staging mà không tạo snapshot cuối. **Production làm ngược lại**: `deletion_protection = true`, `skip_final_snapshot = false` kèm `final_snapshot_identifier`.
- **S3**: tên bucket gắn số tài khoản (đọc từ data source) cho duy nhất toàn cầu; `aws_s3_bucket_public_access_block` chặn công khai rõ ràng trong code, kể cả khi mặc định của AWS sau này thay đổi.

### 15.3. Nhiều môi trường

Cách đơn giản và rõ ràng nhất: **mỗi môi trường một root module** (`staging/`, `prod/`), cùng gọi module `network` với tham số khác nhau, và mỗi cái một `key` state riêng. Staging hỏng state không ảnh hưởng production; quyền apply production có thể giới hạn riêng. Terraform còn có tính năng **workspace** (nhiều state cho cùng một thư mục), nhưng dễ nhầm đang ở workspace nào; nhiều đội tránh dùng nó để tách staging/production.

---

## 16. Drift: khi thực tế lệch khỏi code

### 16.1. Kịch bản từng bước

**Thứ Hai:** `terraform apply` xong, state và thực tế khớp code: `publicly_accessible = false`.

**Thứ Tư:** bạn muốn xem dữ liệu staging từ laptop. Lên console, sửa instance RDS thành **Publicly accessible = Yes**, rồi thêm tay một luật SG cho IP nhà. Xong việc, quên trả lại.

**Thứ Sáu:** đồng đội mở PR thêm bucket mới và chạy `terraform plan`:

```
Note: Objects have changed outside of Terraform

Terraform detected the following changes made outside of Terraform since the
last "terraform apply" which may have affected this plan:

  # aws_db_instance.main has changed
  ~ resource "aws_db_instance" "main" {
      ~ publicly_accessible = false -> true
        # (các thuộc tính không đổi được ẩn)
    }

Terraform will perform the following actions:

  # aws_db_instance.main will be updated in-place
  ~ resource "aws_db_instance" "main" {
      ~ publicly_accessible = true -> false
        # (các thuộc tính không đổi được ẩn)
    }

  # aws_s3_bucket.exports will be created
  + resource "aws_s3_bucket" "exports" { ... }

Plan: 1 to add, 1 to change, 0 to destroy.
```

(Minh họa, đã rút gọn; câu chú thích về thuộc tính ẩn trong bản thật là tiếng Anh.)

Bước refresh (mục 13.1) đọc trạng thái thật và phát hiện lệch. Kế hoạch muốn **kéo thực tế về đúng code**.

### 16.2. Ba cách xử lý

| Cách | Khi nào | Lệnh |
|---|---|---|
| **Áp lại code** (ghi đè thay đổi tay) | Thay đổi tay là sai hoặc tạm thời | `terraform apply` |
| **Sửa code cho khớp** thực tế | Thay đổi tay là đúng, cần giữ | Sửa `.tf`, `plan` phải ra "No changes" |
| **Chấp nhận vào state**, không đổi hạ tầng | Hiếm; khi chỉ muốn state cập nhật giá trị mới (thuộc tính do hệ thống tự đổi) | `terraform apply -refresh-only` |

### 16.3. Giới hạn: Terraform chỉ thấy những gì nó quản lý

Luật SG thêm tay hôm thứ Tư thì sao? Nó là một **tài nguyên mới** không có trong state. Vì cấu hình của ta quản lý luật SG bằng các tài nguyên `aws_vpc_security_group_ingress_rule` riêng lẻ, Terraform **không biết** luật lạ này tồn tại, và `plan` **không** báo gì. Lỗ hổng vẫn nằm đó.

Hệ quả thực tế:
- Drift detection của Terraform **không phải** công cụ kiểm toán bảo mật đầy đủ. Cần thêm kiểm tra khác (AWS Config, các công cụ quét cấu hình).
- Cách phòng tốt nhất là **không cho sửa tay**: người dùng chỉ có quyền đọc trên console; mọi thay đổi đi qua PR + CI apply.
- Chạy `terraform plan` định kỳ (ví dụ mỗi đêm trong CI) để phát hiện sớm những drift nó thấy được.

---

## 17. Thay đổi nào sẽ xóa dữ liệu của bạn?

Một số thuộc tính **không sửa tại chỗ được**: muốn đổi, AWS buộc phải tạo tài nguyên mới. Ví dụ đổi `identifier` của RDS từ `tickethub-staging` thành `tickethub-stg`:

```
  # aws_db_instance.main must be replaced
-/+ resource "aws_db_instance" "main" {
      ~ identifier = "tickethub-staging" -> "tickethub-stg" # forces replacement
        ...
    }

Plan: 1 to add, 0 to change, 1 to destroy.
```

`-/+` và chú thích `# forces replacement` nghĩa là: **xóa database cũ, tạo database mới rỗng**. Với `skip_final_snapshot = true` ở staging, dữ liệu cũ mất hẳn. Dòng tóm tắt cuối chỉ ghi "1 to add, 1 to destroy", rất dễ đọc lướt qua.

Công cụ phòng vệ trong Terraform là khối `lifecycle`:

```hcl
resource "aws_db_instance" "main" {
  # ...
  lifecycle {
    prevent_destroy = true      # plan nào muốn xóa tài nguyên này sẽ báo LỖI và dừng
  }
}
```

Các tùy chọn khác của `lifecycle`:
- `create_before_destroy = true`: khi phải thay, tạo cái mới trước rồi mới xóa cái cũ (hợp với tài nguyên không có dữ liệu, như launch template, chứng chỉ).
- `ignore_changes = [...]`: bỏ qua thay đổi ở một số thuộc tính (ví dụ `desired_count` của ECS service mà autoscaling tự chỉnh). Dùng tiết kiệm: mỗi thuộc tính bị bỏ qua là một chỗ code không còn mô tả đúng thực tế.

Còn khi bạn chỉ muốn **đổi tên địa chỉ trong code** (ví dụ `aws_db_instance.main` thành `aws_db_instance.primary`) mà không đụng tài nguyên thật, dùng khối `moved`:

```hcl
moved {
  from = aws_db_instance.main
  to   = aws_db_instance.primary
}
```

Không có khối này, Terraform hiểu là "xóa `main`, tạo `primary`", tức lại là xóa database.

> ✅ **Tự kiểm tra 17:** Plan của một PR có dòng `Plan: 3 to add, 0 to change, 3 to destroy.` Người viết PR nói "chỉ đổi tên vài resource cho đẹp". Bạn review thế nào?
> <details><summary>Đáp án</summary>Đây là dấu hiệu đổi địa chỉ mà thiếu <code>moved</code>: Terraform sẽ xóa 3 tài nguyên thật và tạo lại. Yêu cầu thêm 3 khối <code>moved { from = ..., to = ... }</code>; plan đúng sau đó phải ra <code>0 to add, 0 to change, 0 to destroy</code> (kèm thông báo các tài nguyên đã "moved"). Nếu trong 3 cái có database hay bucket, đây là lỗi chặn merge.</details>

---

# PHẦN C — LUYỆN TẬP VÀ ÁP DỤNG

## 18. Luyện tập

### Bài 1: Sửa YAML (trên giấy)

Manifest dưới đây có **5 lỗi**. Tìm và sửa.

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: tickethub-api
spec:
  replicas: "3"
  selector:
    matchLabels:
      app: tickethub-api
  template:
    metadata:
      labels:
        app: tickethub
    spec:
      containers:
      - name: api
        image: ghcr.io/<owner>/tickethub:latest
        env:
          - name: FEATURE_AUTO_INVITE
            value: false
        livenessProbe:
          httpGet:
            path: /actuator/health
            port: 8080
```

### Bài 2: Mô phỏng `kubectl apply` (trên giấy)

Cụm có 2 node, mỗi node còn trống **1 GiB** RAM chưa đặt trước. Bạn apply Deployment TicketHub ở mục 5.4 (`replicas: 3`, `requests.memory: 768Mi`).

a) Sau khi mọi thứ ổn định, `kubectl get pods` cho thấy gì? Vì sao?
b) Bạn đổi `requests.memory` thành `512Mi` và apply. Viết lại trạng thái các Pod qua từng bước của rolling update (`maxSurge: 1`, `maxUnavailable: 0`). Lưu ý: Pod `Pending` cũ thuộc ReplicaSet cũ.

### Bài 3: Gỡ lỗi CrashLoopBackOff

Cho output:

```
$ kubectl get pods
NAME                             READY   STATUS             RESTARTS      AGE
tickethub-api-5f7c9d8b4-hq2mz    0/1     CrashLoopBackOff   4 (31s ago)   3m

$ kubectl describe pod tickethub-api-5f7c9d8b4-hq2mz
...
    Last State:     Terminated
      Reason:       OOMKilled
      Exit Code:    137
...
    Limits:
      memory:  256Mi
    Requests:
      cpu:     250m
      memory:  256Mi
```

a) Nguyên nhân trực tiếp là gì? b) Vì sao `kubectl logs --previous` có thể không cho thấy lỗi Java nào? c) Đề xuất sửa, kèm lý do cho từng con số.

### Bài 4: Thực hành với kind (tùy chọn, cần Docker)

Cài `kind` và `kubectl` theo tài liệu chính thức, rồi:

```bash
kind create cluster --name tickethub
docker build -t tickethub:dev .                       # trong repo TicketHub có Dockerfile (M5)
kind load docker-image tickethub:dev --name tickethub # nạp image vào node của kind
# Sửa image trong manifest thành "tickethub:dev", bỏ Ingress nếu chưa cài controller.
kubectl apply -f infra/k8s/tickethub.yaml
kubectl get pods -n tickethub-staging -w              # -w: theo dõi thay đổi
```

Nếu chưa có Dockerfile của TicketHub (trước M5), dùng tạm image `nginxdemos/hello` cổng 80 và sửa probe thành `path: /`, cổng 80, bỏ `securityContext`.

Thí nghiệm và ghi lại quan sát:
1. Xóa một Pod. Đếm giây tới khi có Pod mới `1/1`.
2. Sửa ConfigMap (đổi `HOLD_TTL`), apply. Vào container (`kubectl exec ... -- env`) xem biến đã đổi chưa. Rồi `rollout restart` và xem lại.
3. Đổi image sang tag không tồn tại, apply, xem `STATUS`. Rồi `rollout undo`.
4. Dọn: `kind delete cluster --name tickethub`.

**Kết quả mong đợi:** (1) Pod mới xuất hiện ngay, `1/1` sau thời gian khởi động app. (2) Biến **không** đổi cho tới khi restart. (3) Pod mới kẹt ở `ErrImagePull`/`ImagePullBackOff`, nhưng 3 Pod cũ **vẫn chạy** nhờ `maxUnavailable: 0`; `undo` đưa mọi thứ về như cũ.

### Bài 5: Đọc plan

Với mỗi đoạn plan, nói Terraform sẽ làm gì và mức rủi ro:

```
a)  ~ resource "aws_db_instance" "main" {
      ~ instance_class = "db.t4g.micro" -> "db.t4g.small"

b)  -/+ resource "aws_db_instance" "main" {
      ~ db_name = "tickethub" -> "tickethub_app" # forces replacement

c)  - resource "aws_s3_bucket" "tickets" {

d)  ~ resource "aws_db_instance" "main" {
      ~ publicly_accessible = true -> false
```

### Bài 6: Viết thêm Terraform

Mở rộng ví dụ mục 15:
a) Thêm vào module `network`: một NAT gateway (cần Elastic IP) ở subnet public đầu tiên, một route table private có tuyến `0.0.0.0/0` qua NAT, gắn vào các subnet private. Thêm biến `enable_nat` (mặc định `false`) để tắt NAT cho đỡ tốn tiền.
b) Thêm vào `staging`: SG `alb` nhận 443 từ Internet; luật cho SG `app` nhận 8080 từ SG `alb`.
c) Thêm `lifecycle { prevent_destroy = true }` cho RDS, chạy `terraform plan -destroy` và quan sát thông báo.

Kiểm tra bằng `terraform fmt -check` và `terraform validate` (không cần tài khoản AWS cho hai lệnh này, chỉ cần `terraform init -backend=false` để tải provider).

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** kiểm tra kiểu dữ liệu (mục 4.2), selector khớp nhãn, tag image, và probe nào đang gọi endpoint gồm cả DB.
- **Bài 2:** scheduler chỉ quan tâm `requests`, không quan tâm mức dùng thật. Tính tổng RAM đặt trước trên mỗi node.
- **Bài 3:** 137 = 128 + 9. Heap mặc định với `MaxRAMPercentage=75` là bao nhiêu khi giới hạn 256Mi?
- **Bài 6a:** dùng `count = var.enable_nat ? 1 : 0` cho NAT và Elastic IP; tham chiếu bằng `aws_nat_gateway.this[0].id`.

</details>

<details>
<summary>🔑 Lời giải Bài 1–3</summary>

**Bài 1.**
1. `replicas: "3"` là chuỗi; trường này cần **số**: `replicas: 3`.
2. Nhãn template `app: tickethub` không khớp selector `app: tickethub-api` → API server từ chối. Sửa nhãn thành `app: tickethub-api`.
3. `value: false` là boolean; biến môi trường cần chuỗi: `value: "false"`.
4. Tag `latest`: không biết đang chạy phiên bản nào, `rollout undo` vô nghĩa. Dùng tag SHA.
5. Liveness gọi `/actuator/health` (gồm cả DB) → DB chậm là mọi Pod bị giết (mục 8.4). Dùng `/actuator/health/liveness`, thêm `startupProbe` và `readinessProbe`.

(Ngoài ra: thiếu `resources`, thiếu `namespace` sẽ rơi vào namespace `default`. Danh sách `containers` viết `- name` thẳng cột với `containers` là **hợp lệ** trong YAML; đó không phải lỗi.)

**Bài 2.**
a) Mỗi node còn 1024Mi; mỗi Pod đặt 768Mi → **mỗi node chỉ chứa được 1 Pod** (2 × 768 = 1536 > 1024). Kết quả: 2 Pod `Running 1/1`, 1 Pod `Pending` mãi với sự kiện `FailedScheduling ... Insufficient memory`. Deployment hiện `READY 2/3`.

b) Template đổi → ReplicaSet mới (RS-new). Trạng thái khởi đầu: RS-old có 2 Pod chạy (A trên node-1, B trên node-2) và 1 Pod `Pending` (C). Mỗi node còn trống 1024 − 768 = 256Mi.

| Bước | Diễn biến | Node-1 (RAM đã đặt) | Node-2 (RAM đã đặt) |
|---|---|---|---|
| 0 | A, B chạy; C `Pending` | A 768 | B 768 |
| 1 | `maxSurge: 1` cho phép tổng 4 Pod → tạo N1 (512Mi) của RS-new | A 768 (N1 không vừa: 768 + 512 > 1024) | B 768 (N1 không vừa) |
| 2 | N1 `Pending`. Controller muốn giảm RS-old, nhưng `maxUnavailable: 0` đòi luôn có ≥ 3 Pod sẵn sàng, mà hiện chỉ có 2 (A, B) và Pod mới chưa sẵn sàng → **không được giảm gì** | A 768 | B 768 |

Rollout **kẹt**: muốn tắt A hay B thì cần Pod mới sẵn sàng trước, mà Pod mới không có chỗ vì A và B đang giữ RAM. `kubectl get pods` lúc này: A, B `Running`; C và N1 `Pending`. `kubectl rollout status` sẽ chờ mãi, rồi Deployment báo `ProgressDeadlineExceeded` sau `progressDeadlineSeconds` (mặc định 600 giây). Bài học: với cụm sát nút tài nguyên, `maxUnavailable: 0` có thể làm rollout không bao giờ xong. Cách gỡ: tạm đặt `maxUnavailable: 1`, hoặc thêm node.

**Bài 3.**
a) Container vượt giới hạn RAM **256Mi** → kernel giết (OOMKilled, 137 = 128 + SIGKILL 9).
b) Tiến trình bị giết từ bên ngoài bằng SIGKILL, JVM không kịp in exception. Log chỉ dừng đột ngột giữa chừng (thường là giữa lúc Spring Boot khởi động).
c) 256Mi quá ít cho một app Spring Boot: heap 75% ≈ 192Mi, phần còn lại 64Mi không đủ cho metaspace, code cache, stack của các thread. Đặt `requests.memory = limits.memory = 768Mi` (như mục 5.4), giữ `MaxRAMPercentage=75` (heap ≈ 576Mi). Sau đó đo mức dùng thật (M6) để chỉnh, thay vì đoán.

</details>

<details>
<summary>🔑 Lời giải Bài 5–6</summary>

**Bài 5.**
- a) Sửa tại chỗ cỡ instance. Không mất dữ liệu nhưng RDS **khởi động lại** (vài phút downtime nếu không Multi-AZ). Mặc định thay đổi chờ cửa sổ bảo trì trừ khi đặt `apply_immediately = true`. Rủi ro trung bình: làm ngoài giờ.
- b) **Xóa và tạo lại database**: mất toàn bộ dữ liệu. Rủi ro cao nhất. Nếu thật sự cần đổi tên DB bên trong PostgreSQL, làm bằng SQL, không bằng thuộc tính này.
- c) Xóa bucket vé (Terraform sẽ lỗi nếu bucket còn object, trừ khi đặt `force_destroy = true`). Rủi ro cao: kiểm tra vì sao khối resource biến mất khỏi code (xóa nhầm? đổi địa chỉ mà thiếu `moved`?).
- d) Sửa drift (mục 16): trả RDS về không công khai. Đây là thay đổi **đúng** cần làm.

**Bài 6.**

```hcl
# Thêm vào modules/network/main.tf
variable "enable_nat" {
  type    = bool
  default = false
}

resource "aws_eip" "nat" {
  count  = var.enable_nat ? 1 : 0
  domain = "vpc"
}

resource "aws_nat_gateway" "this" {
  count         = var.enable_nat ? 1 : 0
  allocation_id = aws_eip.nat[0].id
  subnet_id     = aws_subnet.public[0].id
  depends_on    = [aws_internet_gateway.this]
}

resource "aws_route_table" "private" {
  vpc_id = aws_vpc.this.id
}

resource "aws_route" "private_nat" {
  count                  = var.enable_nat ? 1 : 0
  route_table_id         = aws_route_table.private.id
  destination_cidr_block = "0.0.0.0/0"
  nat_gateway_id         = aws_nat_gateway.this[0].id
}

resource "aws_route_table_association" "private" {
  count          = length(var.azs)
  subnet_id      = aws_subnet.private[count.index].id
  route_table_id = aws_route_table.private.id
}
```

```hcl
# Thêm vào staging/main.tf
resource "aws_security_group" "alb" {
  name   = "tickethub-${var.env}-alb"
  vpc_id = module.network.vpc_id
}

resource "aws_vpc_security_group_ingress_rule" "alb_https" {
  security_group_id = aws_security_group.alb.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}

resource "aws_vpc_security_group_ingress_rule" "app_from_alb" {
  security_group_id            = aws_security_group.app.id
  referenced_security_group_id = aws_security_group.alb.id
  ip_protocol                  = "tcp"
  from_port                    = 8080
  to_port                      = 8080
}
```

Giải thích:
- `count = var.enable_nat ? 1 : 0`: kỹ thuật bật/tắt tài nguyên bằng biến. Vì có `count`, phải tham chiếu bằng chỉ số `[0]`.
- `depends_on`: NAT gateway cần IGW tồn tại để hoạt động, nhưng không có thuộc tính nào tham chiếu tới IGW, nên phải khai báo phụ thuộc **tường minh**.
- Route `0.0.0.0/0` tách thành tài nguyên `aws_route` riêng để có thể bật/tắt bằng `count`; route table private vẫn tồn tại (chỉ có tuyến `local`) khi tắt NAT.
- Lưu ý: SG mới tạo bằng Terraform **không có luật ra mặc định** như khi tạo trên console (provider AWS xóa luật "cho phép mọi kết nối ra" mặc định). Muốn app gọi được DB, ra Internet... cần thêm `aws_vpc_security_group_egress_rule`. Đây là chi tiết hay làm người mới mất cả buổi.

c) `plan -destroy` báo lỗi kiểu `Instance cannot be destroyed` vì `lifecycle.prevent_destroy` đang bật, và dừng. Muốn xóa thật phải sửa code bỏ dòng đó trước: một bước cố ý chậm lại.

</details>

---

## 19. Áp dụng vào TicketHub

### 19.1. M5: Terraform cho staging (khuyến nghị)

Quyết định cần đưa vào ADR ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)):

| Quyết định | Phương án chọn gợi ý | Phương án khác và lý do không chọn |
|---|---|---|
| Công cụ IaC | Terraform (hoặc OpenTofu) | CloudFormation: chỉ AWS. Pulumi: hay nhưng ít tài liệu tiếng Việt, khó hơn cho người mới. Console: không review được |
| Nơi lưu state | S3 + `use_lockfile`, bucket riêng có versioning | Local: mất khi hỏng máy, không khóa được. Terraform Cloud: thêm một dịch vụ |
| Cấu trúc | `infra/terraform/modules/*` + `infra/terraform/staging` | Workspace: dễ nhầm môi trường |
| Ai được `apply` | CI (role OIDC riêng cho Terraform), sau khi PR được duyệt; người chỉ có quyền đọc trên console | Ai cũng apply từ laptop: không có dấu vết, drift |
| Bảo vệ dữ liệu | `prevent_destroy` cho RDS và bucket vé ở production | |

**Quy trình PR cho hạ tầng:**
1. Sửa `.tf` trên nhánh, `terraform fmt`, `terraform validate`.
2. CI chạy `terraform plan` và đăng kết quả vào PR.
3. Người review đọc **từng dòng `-/+` và `-`**.
4. Merge → CI chạy `terraform apply` đúng kế hoạch đã duyệt.

**Checklist "test" cho hạ tầng** (ghi kết quả vào PR):

| # | Kiểm tra | Mong đợi |
|---|---|---|
| 1 | `terraform plan` ngay sau `apply` | `No changes.` (cấu hình ổn định, không tự lệch) |
| 2 | `terraform destroy` rồi `apply` lại trên staging | Dựng lại được hoàn toàn từ code |
| 3 | `git ls-files` không có `*.tfstate`, `.terraform/` | Rỗng |
| 4 | `.terraform.lock.hcl` có trong git | Có |
| 5 | Mọi tài nguyên có tag `project`, `env`, `managed_by` | Lọc được trong Cost Explorer |

### 19.2. M9 (tùy chọn): TicketHub trên Kubernetes

Nếu muốn chứng minh kỹ năng Kubernetes trong portfolio: chạy TicketHub + PostgreSQL + Redis trên cụm `kind` ở máy, với manifest ở mục 5 (Kustomize cho hai lớp `local` và `staging`), HPA theo CPU, và viết **ADR "Vì sao (không) dùng Kubernetes cho TicketHub"**. Những ý nên có trong ADR:

- Fargate/Cloud Run đã cho: giữ đủ số bản, rolling deploy, autoscaling, health check.
- Kubernetes thêm: chạy giống nhau trên mọi cloud và ở máy, hệ sinh thái (Argo Rollouts cho canary ở [G6.06](06-chien-luoc-deploy.md)), nhưng phải vận hành cụm (nâng cấp phiên bản, add-on, RBAC, mạng).
- Với một người, một modular monolith: chi phí vận hành lớn hơn lợi ích. Kết luận hợp lý là "không dùng ở production; dùng kind để học và để chạy thử chaos test ở M9".

---

## 20. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Dùng Kubernetes cho app 1 instance, team 1 người | Chi phí vận hành cụm lớn hơn lợi ích | Fargate/Cloud Run/VM; ghi ADR |
| Thụt lề bằng tab, `value: true` không ngoặc kép | YAML lỗi hoặc sai kiểu, API server từ chối | Dấu cách; ngoặc kép cho chuỗi trông như số/boolean |
| Image tag `latest` | Không biết đang chạy gì; rollback vô nghĩa | Tag theo SHA commit |
| Không đặt `requests` | Scheduler nhồi quá nhiều Pod vào một node; HPA theo CPU không chạy | Đặt `requests` theo số đo thật |
| Liveness kiểm tra DB | DB chậm → mọi Pod bị giết cùng lúc | Liveness chỉ kiểm tra tiến trình; phụ thuộc ngoài ở readiness |
| Không có startup probe, `initialDelaySeconds` cố định | Khởi động chậm một hôm là bị giết vòng lặp | `startupProbe` với ngân sách thời gian rộng |
| Sửa ConfigMap rồi chờ app tự thấy | Biến môi trường chỉ đọc lúc khởi động | `kubectl rollout restart` |
| Commit Secret có mật khẩu thật, nghĩ base64 là mã hóa | Ai đọc repo là có mật khẩu | Secret manager + công cụ đồng bộ; RBAC |
| Tạo Ingress mà chưa cài Ingress controller | Không có gì xảy ra, không báo lỗi | Cài controller, đặt `ingressClassName` |
| Commit `terraform.tfstate` | State chứa dữ liệu nhạy cảm; hai người ghi đè nhau | Backend từ xa, mã hóa, có khóa |
| Không commit `.terraform.lock.hcl` | Mỗi máy một bản provider, plan khác nhau | Commit file lock |
| Đọc lướt dòng tóm tắt của `plan` | `-/+` trên database bị bỏ qua → mất dữ liệu | Đọc từng dòng `-/+`, `-`; `prevent_destroy` |
| Đổi tên resource trong code mà không có `moved` | Terraform xóa và tạo lại tài nguyên thật | Khối `moved` |
| Sửa tay trên console sau khi đã dùng IaC | Drift; có thứ Terraform không thấy (mục 16.3) | Console chỉ đọc; mọi thay đổi qua PR |

---

## 21. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Kể chuyện gì xảy ra khi bạn chạy <code>kubectl apply</code> với một Deployment mới.</summary>

kubectl gửi object tới API server → xác thực, phân quyền RBAC, admission, kiểm tra schema → ghi vào etcd. Deployment controller thấy Deployment mới, tạo ReplicaSet theo `pod-template-hash`. ReplicaSet controller tạo N Pod (Pending). Scheduler lọc và chấm điểm node theo `requests`, taint/toleration, rồi gán `nodeName`. Kubelet trên node đó gọi container runtime qua CRI kéo image và chạy container, CNI cấp IP. Startup probe thành công → readiness thành công → Pod Ready → được thêm vào EndpointSlice của Service → kube-proxy cập nhật luật → nhận traffic. Ý chính: mọi thành phần chỉ watch và cập nhật qua API server, mỗi cái một vòng lặp điều chỉnh nhỏ.

</details>

<details>
<summary><b>Q2.</b> Readiness probe và liveness probe khác nhau thế nào? Cho ví dụ cấu hình sai gây sự cố.</summary>

Readiness thất bại → Pod bị loại khỏi Service, **không** bị khởi động lại. Liveness thất bại → container bị giết và chạy lại. Startup probe tắt hai cái kia cho tới khi app khởi động xong. Sự cố kinh điển: liveness kiểm tra DB; DB chậm vài chục giây → liveness của mọi Pod thất bại → tất cả bị khởi động lại cùng lúc → sập toàn bộ, và khi DB hồi phục thì bị dồn tải bởi hàng loạt kết nối mới. Liveness chỉ nên kiểm tra chính tiến trình.

</details>

<details>
<summary><b>Q3.</b> Pod của bạn ở trạng thái CrashLoopBackOff. Bạn làm gì?</summary>

1. `kubectl describe pod`: xem `Last State` (Reason, Exit Code), Events. Exit 137 + OOMKilled → thiếu RAM; exit 1 → app tự thoát vì lỗi.
2. `kubectl logs <pod> --previous`: log của lần chạy vừa chết.
3. Kiểm tra cấu hình: ConfigMap/Secret có đủ khóa không, image đúng tag chưa, `limits.memory` có quá thấp không, probe có quá gắt (liveness giết app trước khi kịp khởi động) không.
4. Nếu vừa deploy: `kubectl rollout undo` để khôi phục dịch vụ trước, điều tra sau.

</details>

<details>
<summary><b>Q4.</b> Terraform state là gì? Vì sao không commit nó vào git?</summary>

State là file JSON ánh xạ địa chỉ tài nguyên trong code tới tài nguyên thật (ID và thuộc tính), giúp Terraform biết cái gì đã tạo, cái gì cần sửa hay xóa. Không commit vì: (1) nó có thể chứa dữ liệu nhạy cảm dạng chữ; (2) git không có cơ chế khóa: hai người apply cùng lúc sẽ ghi đè state của nhau; (3) dễ dùng nhầm bản cũ. Dùng backend từ xa (S3 có mã hóa, versioning, khóa bằng `use_lockfile`; hoặc Terraform Cloud), giới hạn quyền đọc.

</details>

<details>
<summary><b>Q5.</b> Drift là gì và bạn xử lý thế nào?</summary>

Drift là khi hạ tầng thật lệch khỏi những gì code mô tả, thường do sửa tay trên console. `terraform plan` (bước refresh) phát hiện drift trên các tài nguyên Terraform quản lý và đề xuất kéo về đúng code. Xử lý: nếu thay đổi tay là sai → `apply` để ghi đè; nếu đúng → sửa code cho khớp; hiếm khi → `apply -refresh-only`. Lưu ý Terraform không thấy tài nguyên tạo ngoài nó (ví dụ một luật SG thêm tay). Phòng ngừa: chỉ cho quyền đọc trên console, mọi thay đổi qua PR, chạy plan định kỳ để phát hiện sớm.

</details>

<details>
<summary><b>Q6.</b> Một PR Terraform có plan "1 to add, 1 to destroy" trên <code>aws_db_instance</code>. Bạn làm gì?</summary>

Đó là **replace**: database cũ bị xóa, tạo database mới rỗng. Tìm thuộc tính có chú thích `# forces replacement` để biết nguyên nhân (đổi `identifier`, `db_name`, engine...). Nếu là đổi tên địa chỉ trong code → thêm khối `moved`. Nếu thật sự cần đổi thuộc tính đó → lên kế hoạch di chuyển dữ liệu (snapshot, khôi phục sang instance mới, chuyển kết nối). Dù thế nào, không merge khi chưa hiểu, và bật `prevent_destroy` cho database production để chặn từ gốc.

</details>

---

## 22. Ôn tập

### 22.1. Tóm tắt (đọc lại sau 1 ngày)

- Kubernetes và Terraform cùng một ý tưởng: **khai báo trạng thái mong muốn**, công cụ so với thực tế và điều chỉnh. Kubernetes chạy vòng lặp liên tục; Terraform chạy khi bạn gõ `plan`/`apply`.
- Kubernetes: API server là trung tâm, etcd lưu trạng thái; Deployment → ReplicaSet → Pod; scheduler xếp theo `requests`; kubelet chạy container và probe.
- Nhãn và selector là keo dán: Deployment và Service tìm Pod bằng nhãn. Service cho IP/DNS ổn định; Ingress cần controller.
- Probe: startup (cho thời gian khởi động), readiness (loại khỏi Service), liveness (giết và chạy lại; chỉ kiểm tra tiến trình). Tắt Pod êm cần `preStop` + graceful shutdown trong `terminationGracePeriodSeconds`.
- YAML: dấu cách không tab; `true`, `yes`, `1.10` không ngoặc kép sẽ thành boolean/số.
- Terraform: provider gọi API thật; tham chiếu tạo đồ thị phụ thuộc; `plan` = refresh + so sánh; state ở backend từ xa có khóa; commit `.terraform.lock.hcl`, không commit state.
- Đọc từng dòng `-/+` và `-` của plan; `prevent_destroy` cho dữ liệu; `moved` khi đổi tên. Drift: plan phát hiện được trên tài nguyên nó quản lý, không thấy tài nguyên tạo ngoài.

### 22.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Deployment khác ReplicaSet? | RS giữ đúng N Pod của một template; Deployment quản lý nhiều RS để rolling update và rollback |
| Scheduler dựa vào `requests` hay mức dùng thật? | `requests` |
| Vượt limit RAM thì? Vượt limit CPU thì? | RAM: OOMKilled (137). CPU: bị bóp, chạy chậm |
| Readiness thất bại thì? | Loại khỏi Service, không khởi động lại |
| `CrashLoopBackOff` có phải nguyên nhân? | Không; là triệu chứng. Xem `logs --previous`, `Exit Code` |
| Sửa ConfigMap, Pod có thấy biến mới không? | Không, cho tới khi restart |
| Base64 trong Secret có phải mã hóa? | Không |
| `-/+` trong plan nghĩa là? | Xóa rồi tạo lại (replace) |
| File nào commit, file nào không? | Commit `.terraform.lock.hcl`; không commit `*.tfstate`, `.terraform/` |
| Đổi tên resource trong code mà giữ tài nguyên thật? | Khối `moved` |

### 22.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người bạn: **"Vì sao khi một máy chủ của TicketHub chết lúc 3 giờ sáng, không ai phải thức dậy mà hệ thống vẫn chạy?"** Nếu bạn nói được ý "máy lạnh đặt 26°C" và kể được ai phát hiện, ai tạo Pod mới, ai chọn máy, ai cập nhật đường đi của request, là bạn đã hiểu Phần A. Rồi giải thích tiếp: **"Vì sao không nên sửa staging bằng tay khi đã có Terraform?"**

### 22.4. Luyện thêm

- Kubernetes Tutorials chính thức: "Learn Kubernetes Basics" trên kubernetes.io (có môi trường thực hành).
- HashiCorp Developer: bộ tutorial "Get Started — AWS" của Terraform.
- Bài thực hành mục 18, Bài 4 với kind: làm lại cho tới khi bạn đoán trước được output của mỗi lệnh.

## Đọc thêm

- Tài liệu Kubernetes (kubernetes.io/docs/concepts): các trang "Pods", "Deployments", "Service", "Ingress", "Configure Liveness, Readiness and Startup Probes", "Pod Lifecycle" (restart backoff, termination), "Resource Management for Pods and Containers".
- *Kubernetes Up & Running* (Brendan Burns, Joe Beda, Kelsey Hightower, Lachlan Evenson), O'Reilly.
- Tài liệu Spring Boot, mục "Kubernetes Probes" và "Graceful Shutdown".
- Terraform documentation (developer.hashicorp.com/terraform): "State", "Backend Type: s3", "Resource Behavior / lifecycle", "Refactoring (moved blocks)".
- *Terraform: Up & Running* (Yevgeniy Brikman), O'Reilly: chương về state và module rất đáng đọc.
- Tài liệu provider AWS trên Terraform Registry: `aws_db_instance`, `aws_vpc_security_group_ingress_rule`.
