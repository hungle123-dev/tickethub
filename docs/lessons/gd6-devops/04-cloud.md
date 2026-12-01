# G6.04 — Cloud cơ bản: compute, storage, network, IAM

> Mức: 🟡 · Đọc trong: 40 phút · Học trước: M5 · Roadmap: GĐ6 "Cloud (AWS/GCP/Azure): compute, storage, network, IAM"

## Vì sao cần?

Trước cloud, muốn chạy hệ thống phải mua máy chủ, chờ vài tuần, tự lo điện, mạng, thay ổ cứng hỏng. Cloud cho bạn **thuê tài nguyên theo phút qua API**: tạo database trong 5 phút, thêm 10 máy lúc mở bán, tắt đi khi xong. Cái giá phải trả: hóa đơn và độ phức tạp, nếu không hiểu khái niệm nền.

Bài này dùng tên AWS làm ví dụ; GCP và Azure có dịch vụ tương đương.

## 1. Mô hình dịch vụ

| Mô hình | Bạn quản lý | Nhà cung cấp quản lý | Ví dụ |
|---|---|---|---|
| **IaaS** | OS, runtime, app | Phần cứng, ảo hóa | EC2, Compute Engine |
| **PaaS** | App + cấu hình | OS, runtime, scale | Elastic Beanstalk, Cloud Run, Render, Fly.io |
| **Managed service** | Dữ liệu, cấu hình | Cài đặt, backup, vá lỗi | RDS (PostgreSQL), ElastiCache (Redis) |
| **Serverless (FaaS)** | Chỉ hàm | Mọi thứ còn lại, trả theo lần gọi | Lambda, Cloud Functions |

Quy tắc chung cho dự án nhỏ: dùng **managed service** cho phần không phải lợi thế cạnh tranh của bạn. Tự vận hành PostgreSQL (backup, failover, vá lỗi) tốn công hơn nhiều so với tiền thuê RDS.

**Mô hình trách nhiệm chung (shared responsibility)**: nhà cung cấp bảo mật **cloud** (trung tâm dữ liệu, phần cứng); bạn bảo mật những gì **trong cloud** (cấu hình, quyền, dữ liệu, mã).

## 2. Region và Availability Zone

- **Region**: một khu vực địa lý (Singapore `ap-southeast-1`). Chọn gần người dùng (độ trễ) và theo yêu cầu pháp lý về nơi lưu dữ liệu.
- **Availability Zone (AZ)**: các trung tâm dữ liệu độc lập (điện, mạng riêng) trong một region. Chạy trên **≥ 2 AZ** để một AZ sập không làm sập hệ thống.

## 3. Bốn khối cơ bản

### Compute
- **Máy ảo** (EC2): linh hoạt nhất, tự lo mọi thứ.
- **Container** (ECS/Fargate, Cloud Run, Kubernetes – EKS/GKE): chạy image Docker ([G6.01](01-docker.md)).
- **Autoscaling group**: tự thêm/bớt máy theo CPU hoặc số request.

### Storage
| Loại | Ví dụ | Dùng cho |
|---|---|---|
| **Object storage** | S3, GCS | File, ảnh, backup, vé PDF; rẻ, gần như vô hạn, truy cập qua HTTP |
| **Block storage** | EBS | Ổ đĩa gắn vào máy ảo |
| **Database managed** | RDS, Cloud SQL | PostgreSQL có backup tự động, bản sao, failover |

### Network
```
Internet
   │
[Load balancer]  ← subnet công khai (public)
   │
[App instances]  ← subnet riêng (private), không có IP công khai
   │
[RDS PostgreSQL] ← subnet riêng; chỉ nhận kết nối từ app
```
- **VPC**: mạng riêng ảo của bạn trong cloud.
- **Subnet public/private**: chỉ load balancer ra Internet; database **không bao giờ** có IP công khai.
- **Security group**: tường lửa ở mức instance ("RDS chỉ nhận cổng 5432 từ security group của app").
- **Load balancer**: phân phối request, kiểm tra health, kết thúc TLS ([G0.16](../gd0-nen-tang/16-mang-may-tinh.md)).
- **CDN** (CloudFront): cache nội dung tĩnh gần người dùng.

### IAM (Identity and Access Management)
Ai (**principal**: người, service) được làm gì (**action**) trên tài nguyên nào (**resource**).

```json
{
  "Effect": "Allow",
  "Action": ["s3:PutObject", "s3:GetObject"],
  "Resource": "arn:aws:s3:::tickethub-tickets/*"
}
```

- **Least privilege** (quyền tối thiểu) ([G8.03](../gd8-bao-mat/03-authorization.md)).
- App dùng **role** gắn vào instance/container (quyền tạm thời, tự xoay vòng), **không** dùng access key dài hạn nhét trong biến môi trường.
- Tài khoản root: bật MFA, cất đi, không dùng hằng ngày.
- CI deploy lên cloud bằng **OIDC** (GitHub Actions xin quyền tạm thời), không lưu access key trong secret của repo.

## 4. Chi phí (FinOps)

- Đặt **budget alert** ngay ngày đầu tiên. Câu chuyện "quên tắt máy, hóa đơn 2.000 USD" là có thật.
- Chi phí ẩn: **data transfer** ra Internet và giữa các AZ, NAT gateway, log lưu quá lâu, snapshot cũ.
- Gắn **tag** (project, env, owner) cho mọi tài nguyên để biết tiền đi đâu.
- Staging có thể tắt ngoài giờ làm việc.

## Trong TicketHub (M5)

Với dự án học, lựa chọn hợp lý (rẻ, ít vận hành):
- App: một PaaS chạy container (Cloud Run, Fly.io, Render) **hoặc** một VM nhỏ + Docker Compose.
- DB: PostgreSQL managed (gói miễn phí/rẻ nhất).
- Vé PDF: object storage.
- Ghi lựa chọn và lý do vào **ADR** (chi phí, độ phức tạp, khả năng mở rộng) ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md)).

Kubernetes là tùy chọn ở M9, không cần cho M5 ([G6.05](05-kubernetes-terraform.md)).

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Database mở cổng ra Internet | Subnet riêng + security group |
| Access key admin trong code/CI | Role, OIDC, quyền tối thiểu |
| Bucket S3 công khai chứa dữ liệu người dùng | Chặn public access; URL ký trước (presigned) có hạn |
| Không đặt budget alert | Đặt ngay khi tạo tài khoản |
| Chỉ chạy một AZ cho production | ≥ 2 AZ |
| Tạo tài nguyên bằng cách bấm trên console | Infrastructure as Code ([G6.05](05-kubernetes-terraform.md)) |

## Tóm tắt

- IaaS / PaaS / managed / serverless: càng lên cao càng ít việc vận hành.
- Region, AZ: chạy nhiều AZ để chịu lỗi.
- Bốn khối: compute, storage, network (VPC, subnet, security group, LB), IAM.
- Quyền tối thiểu, dùng role thay key; đặt budget alert.

## Bài tập

1. Vẽ kiến trúc mạng cho TicketHub M5: Internet, load balancer, app, PostgreSQL, object storage. Đánh dấu cái nào ở subnet public/private.
2. App cần tải vé PDF lên bucket `tickethub-tickets`. Viết IAM policy tối thiểu.
3. So sánh chạy TicketHub trên một VM + Compose với Cloud Run + Cloud SQL: chi phí, công vận hành, khả năng scale.

<details>
<summary>Xem đáp án</summary>

1. Public: load balancer. Private: app, PostgreSQL. Object storage nằm ngoài VPC, app truy cập qua endpoint (hoặc VPC endpoint), quyền qua IAM role.
2. Chỉ `s3:PutObject` (và `s3:GetObject` nếu app cần đọc lại) trên `arn:aws:s3:::tickethub-tickets/*`; không `s3:*`, không `Resource: *`. Người dùng tải vé qua presigned URL có hạn.
3. VM + Compose: rẻ, đơn giản, hiểu rõ từng thứ; nhưng một máy là một điểm chết, tự lo vá OS, backup DB, scale thủ công. Cloud Run + Cloud SQL: đắt hơn một chút, ít vận hành, tự scale, backup tự động; phụ thuộc nhà cung cấp hơn.

</details>

## Đọc thêm

- AWS Well-Architected Framework (6 trụ cột)
- AWS/GCP free tier docs
- *Cloud FinOps* (Storment & Fuller)
