# G6.05 — Kubernetes và Infrastructure as Code (Terraform)

> Mức: 🔴 · Đọc trong: 45 phút · Học trước: G6.01, G6.04 · Roadmap: GĐ6 "Kubernetes; Infrastructure as Code (Terraform)"

## Vì sao cần?

Có 3 instance app, 2 worker, chạy trên 4 máy. Một máy chết lúc 3 giờ sáng: ai khởi động lại container ở máy khác? Deploy phiên bản mới: ai thay từng instance mà không làm gián đoạn? **Kubernetes** tự động hóa những việc đó.

Còn hạ tầng (VPC, database, load balancer) nếu tạo bằng cách bấm trên console thì không ai nhớ đã cấu hình gì, không review được, không tạo lại được. **Infrastructure as Code** biến hạ tầng thành code.

> ⚠️ Kubernetes rất mạnh nhưng phức tạp. Với TicketHub, nó là **tùy chọn ở M9**. Hiểu khái niệm là đủ ở mức junior; đừng dùng nó chỉ vì nó "hot".

## 1. Kubernetes: ý tưởng cốt lõi

Bạn **khai báo trạng thái mong muốn** ("luôn có 3 bản app phiên bản sha-abc"); Kubernetes liên tục **so sánh với thực tế và điều chỉnh** (reconciliation loop). Container chết → tạo lại. Máy chết → chuyển sang máy khác.

| Đối tượng | Vai trò |
|---|---|
| **Pod** | Đơn vị nhỏ nhất: một (hoặc vài) container chạy cùng nhau |
| **Deployment** | Quản lý N bản sao của Pod, rolling update, rollback |
| **Service** | Địa chỉ ổn định + cân bằng tải tới các Pod (Pod đến rồi đi, IP thay đổi) |
| **Ingress** | Cổng HTTP từ bên ngoài vào các Service (đường dẫn, domain, TLS) |
| **ConfigMap / Secret** | Cấu hình / dữ liệu nhạy cảm, đưa vào Pod qua biến môi trường hoặc file |
| **HorizontalPodAutoscaler** | Tăng/giảm số Pod theo CPU hoặc metric khác |
| **Namespace** | Chia cụm thành vùng riêng (staging, production) |

```yaml
apiVersion: apps/v1
kind: Deployment
metadata: { name: tickethub-api }
spec:
  replicas: 3
  selector: { matchLabels: { app: tickethub-api } }
  template:
    metadata: { labels: { app: tickethub-api } }
    spec:
      containers:
        - name: api
          image: ghcr.io/<owner>/tickethub:sha-5b45b3b
          ports: [{ containerPort: 8080 }]
          envFrom: [{ secretRef: { name: tickethub-db } }]
          resources:
            requests: { cpu: "250m", memory: "512Mi" }
            limits:   { memory: "768Mi" }
          readinessProbe: { httpGet: { path: /actuator/health/readiness, port: 8080 } }
          livenessProbe:  { httpGet: { path: /actuator/health/liveness,  port: 8080 } }
---
apiVersion: v1
kind: Service
metadata: { name: tickethub-api }
spec:
  selector: { app: tickethub-api }
  ports: [{ port: 80, targetPort: 8080 }]
```

- **Readiness probe**: Pod sẵn sàng nhận request chưa? (chưa → không gửi traffic). **Liveness probe**: Pod còn sống không? (không → khởi động lại). Nhầm hai cái này gây khởi động lại dây chuyền ([G7.03](../gd7-giam-sat/03-health-alerting.md)).
- `requests`/`limits`: giúp scheduler xếp Pod và chống một Pod ăn hết RAM.
- Đóng gói nhiều manifest: **Helm** (template) hoặc **Kustomize** (lớp phủ theo môi trường).
- **GitOps** (Argo CD, Flux): trạng thái mong muốn nằm trong git; công cụ tự đồng bộ cụm theo git.

Lệnh hay dùng:
```bash
kubectl get pods
kubectl describe pod <tên>       # xem sự kiện: vì sao Pod không chạy
kubectl logs -f <tên>
kubectl rollout status deployment/tickethub-api
kubectl rollout undo deployment/tickethub-api
```

Chạy thử ở máy: **kind**, **minikube**, hoặc Kubernetes trong Docker Desktop.

## 2. Infrastructure as Code (IaC)

| Lợi ích | Vì sao |
|---|---|
| Review được | Thay đổi hạ tầng đi qua PR như code |
| Tạo lại được | Dựng staging giống production bằng một lệnh |
| Có lịch sử | Ai đổi gì, khi nào: `git log` |
| Ít sai sót tay | Không còn "quên tích ô đó trên console" |

### Terraform

Khai báo tài nguyên bằng HCL; Terraform tính **chênh lệch** giữa khai báo và thực tế rồi áp dụng.

```hcl
resource "aws_db_instance" "tickethub" {
  identifier             = "tickethub-${var.env}"
  engine                 = "postgres"
  engine_version         = "17"
  instance_class         = "db.t4g.micro"
  allocated_storage      = 20
  username               = "tickethub"
  manage_master_user_password = true          # mật khẩu do Secrets Manager quản lý
  vpc_security_group_ids = [aws_security_group.db.id]
  db_subnet_group_name   = aws_db_subnet_group.private.name
  publicly_accessible    = false
  backup_retention_period = 7
  tags = { project = "tickethub", env = var.env }
}
```

Vòng làm việc:
```bash
terraform init       # tải provider
terraform plan       # xem sẽ thay đổi gì (đính kèm vào PR để review)
terraform apply      # áp dụng
```

- **State**: Terraform ghi nhớ tài nguyên nó quản lý trong file state. Lưu state ở **backend từ xa** có khóa (S3 + khóa, Terraform Cloud), **không** commit vào git (có thể chứa secret).
- **Module**: tái sử dụng (một module "môi trường" dùng cho staging và production với biến khác nhau).
- **Drift**: ai đó sửa tay trên console → `plan` sẽ lộ ra khác biệt.
- Công cụ tương tự: OpenTofu (nhánh mã nguồn mở của Terraform), Pulumi (viết bằng ngôn ngữ lập trình), CloudFormation (AWS), Ansible (cấu hình máy hơn là tạo tài nguyên).

## Trong TicketHub

| Mốc | Việc |
|---|---|
| M5 | (Tùy chọn) Terraform cho DB + bucket + app trên PaaS |
| M9 | (Tùy chọn) Manifest Kubernetes/Helm, chạy trên kind ở máy; HPA theo CPU; ADR "Vì sao (không) dùng Kubernetes" |

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Dùng Kubernetes cho app 1 instance | PaaS/VM đủ dùng; ghi ADR |
| Không đặt readiness probe → traffic tới Pod chưa sẵn sàng | Readiness riêng, liveness riêng |
| Liveness kiểm tra cả DB → DB chậm làm mọi Pod bị khởi động lại | Liveness chỉ kiểm tra chính tiến trình |
| Không đặt `resources` | Đặt requests/limits |
| Commit `terraform.tfstate` | Backend từ xa |
| Sửa tay trên console sau khi đã dùng IaC | Mọi thay đổi qua code |

## Tóm tắt

- Kubernetes: khai báo trạng thái mong muốn, hệ thống tự điều chỉnh. Pod, Deployment, Service, Ingress, ConfigMap/Secret, HPA.
- Readiness ≠ liveness.
- IaC (Terraform): hạ tầng thành code, review được, tạo lại được; plan → apply; state ở backend từ xa.
- Chỉ dùng Kubernetes khi lợi ích lớn hơn độ phức tạp.

## Bài tập

1. Một Pod liên tục ở trạng thái `CrashLoopBackOff`. Bạn dùng những lệnh nào để điều tra?
2. Vì sao liveness probe không nên kiểm tra kết nối database?
3. Liệt kê tài nguyên Terraform cần cho TicketHub M5 trên AWS.

<details>
<summary>Xem đáp án</summary>

1. `kubectl describe pod <tên>` (sự kiện, exit code, OOMKilled?), `kubectl logs <tên> --previous` (log của lần chạy vừa chết), kiểm tra Secret/ConfigMap có đủ biến không, `resources.limits.memory` có quá thấp không.
2. Database chậm/sập là sự cố **bên ngoài**; khởi động lại app không sửa được nó, mà còn làm mọi Pod khởi động lại cùng lúc, tăng tải lên DB khi nó hồi phục. Kiểm tra DB thuộc về **readiness** (tạm ngừng nhận traffic).
3. VPC, subnet public/private, security group (LB, app, DB), RDS PostgreSQL + subnet group, S3 bucket (chặn public), IAM role cho app, load balancer + target group + listener (TLS cert ACM), dịch vụ chạy container (ECS service/task definition), CloudWatch log group, budget alert.

</details>

## Đọc thêm

- kubernetes.io/docs/concepts; *Kubernetes Up & Running* (Burns, Beda, Hightower)
- developer.hashicorp.com/terraform/tutorials
- *Terraform: Up & Running* (Yevgeniy Brikman)
