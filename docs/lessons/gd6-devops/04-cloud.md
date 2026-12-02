# G6.04 — Cloud cơ bản: compute, storage, network, IAM

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M5) |
| **Thời lượng** | Đọc 80–100 phút · Luyện tập 2–3 giờ (phần lớn trên giấy) · Áp dụng M5: 2–3 buổi |
| **Cần biết trước** | [G6.01 Docker](01-docker.md) (image, container) · [G6.03 Môi trường, 12-Factor](03-moi-truong-12factor.md) (cấu hình qua biến môi trường) · [G0.16 Mạng](../gd0-nen-tang/16-mang-may-tinh.md) (IP, cổng, TCP, TLS, DNS) |
| **Dùng cho** | **M5** deploy staging lên cloud (chính) · M7 quyền và secret · M8 scale khi flash sale |
| **Roadmap** | GĐ6 — Cloud cơ bản (AWS hoặc GCP): VM, managed DB, object storage, VPC, IAM |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Giải thích** khác biệt giữa IaaS, PaaS, managed service, serverless bằng câu hỏi "ai vá hệ điều hành, ai backup database", và chỉ ra trách nhiệm bảo mật nào thuộc về bạn (shared responsibility).
2. **Chia mạng** cho một VPC: chọn CIDR, chia subnet public/private trên 2 Availability Zone, tính được số địa chỉ dùng được.
3. **Lần theo** một request từ trình duyệt tới database qua DNS, load balancer, security group, và chỉ ra chỗ nào chặn khi request bị treo.
4. **Viết** một IAM policy quyền tối thiểu cho TicketHub, và giải thích app lấy được quyền đó **mà không cần access key** như thế nào.
5. **Vẽ** kiến trúc staging của TicketHub trên AWS và đối chiếu sang GCP.
6. **Ước lượng** chi phí staging theo cỡ độ lớn, nhận ra các khoản "ẩn" (NAT gateway, IP công khai, data transfer), và đặt được hàng rào chống hóa đơn bất ngờ.

## Bản đồ bài học

```
 1. Bài toán: lên staging ──► 2. Mô hình dịch vụ ──► 3. Region, AZ
                                                          │
 6. Network (VPC) ◄── 5. Storage ◄── 4. Compute ◄─────────┘
      │
      ▼
 7. IAM ──► 8. Load balancer ──► 9. Ghép lại: kiến trúc staging TicketHub
                                                          │
 12. Áp dụng M5 ◄── 11. Luyện tập ◄── 10. Chi phí ◄───────┘
      │
      ▼
 13. Sai lầm ──► 14. Phỏng vấn ──► 15. Ôn tập
```

> 💡 Bài dùng **AWS** làm ví dụ chính vì tài liệu và tin tuyển dụng dùng nó nhiều. Mục 9.3 có bảng đối chiếu sang **GCP**. Khái niệm giống nhau, chỉ khác tên.

---

## 1. Bài toán: đưa TicketHub lên staging

### 1.1. Tình huống

Đến M5, TicketHub đã là một ứng dụng Spring Boot chạy trong container ([G6.01](01-docker.md)), cần PostgreSQL (M3), Redis để giữ ghế có TTL (M3), và một chỗ lưu vé PDF. Đầu ra của GĐ6 trong roadmap: **mỗi lần merge vào `main` là TicketHub tự động lên staging**. Staging phải truy cập được từ Internet để bạn (và người xem portfolio) bấm thử.

### 1.2. Cách ngây thơ: một máy, mở hết cổng

Cách nhanh nhất ai cũng nghĩ tới:

1. Thuê một máy ảo (VPS) có IP công khai.
2. Cài Docker, chạy `docker compose up` với file Compose ở máy dev.
3. Mở cổng 8080 (app) và 5432 (PostgreSQL, "để tiện kết nối từ laptop").
4. Mật khẩu DB để trong file `.env` trên máy. Script deploy trong CI dùng một access key quyền admin.

Chạy được ngay trong một buổi. Giờ hãy xem nó hỏng thế nào:

| Chuyện gì xảy ra | Hậu quả |
|---|---|
| Cổng 5432 mở ra Internet | Các bot quét toàn bộ dải IPv4 liên tục. Cổng PostgreSQL mở sẽ bị thử mật khẩu hàng loạt. Mật khẩu yếu là mất dữ liệu |
| Ổ đĩa của máy hỏng, hoặc bạn lỡ `docker compose down -v` | Mất toàn bộ booking, vì không có backup tự động |
| Máy khởi động lại để vá kernel | Staging chết cho tới khi ai đó SSH vào bật lại |
| Deploy bản mới = dừng container cũ rồi chạy cái mới | Mỗi lần deploy chết vài chục giây (JVM khởi động, chạy migration) |
| Access key admin bị lộ qua log CI | Người khác dùng tài khoản của bạn để đào tiền ảo. Hóa đơn tính cho **bạn** |

Không cái nào ở trên là lỗi của Docker hay của Spring. Chúng là lỗi **hạ tầng**: mạng, quyền, dữ liệu, độ sẵn sàng. Bài này dạy bộ khái niệm để tránh chúng.

### 1.3. Cloud cho bạn cái gì?

Trước cloud, muốn có máy chủ phải mua phần cứng, chờ giao hàng, đặt vào trung tâm dữ liệu, tự lo điện, mạng, thay ổ hỏng. **Cloud là thuê tài nguyên tính toán theo giờ (hoặc theo giây), tạo và xóa bằng API.** Một database PostgreSQL có backup tự động tạo trong vài phút; thêm 10 máy lúc Rock Night mở bán, tắt đi khi xong.

Đánh đổi:
- **Tiền:** trả theo mức dùng, nên quên tắt là mất tiền thật.
- **Độ phức tạp:** hàng trăm dịch vụ, mỗi cái hàng chục tùy chọn. Không hiểu khái niệm nền thì rất dễ cấu hình sai, và cấu hình sai trên cloud thường là **lỗ hổng bảo mật** chứ không chỉ là bug.
- **Phụ thuộc nhà cung cấp (lock-in):** dùng càng nhiều dịch vụ riêng của một hãng thì chuyển hãng càng khó.

---

## 2. Mô hình dịch vụ và trách nhiệm chung

### 2.1. Ví dụ đời thường: chỗ ở

| Lựa chọn chỗ ở | Bạn tự lo | Tương ứng |
|---|---|---|
| Tự xây nhà | Đất, móng, điện nước, sửa mái | **On-premises**: tự mua máy chủ |
| Thuê căn hộ trống | Nội thất, dọn dẹp, sửa đồ trong nhà | **IaaS**: thuê máy ảo, tự cài OS và phần mềm |
| Thuê căn hộ dịch vụ | Chỉ đồ cá nhân | **Container service / PaaS**: đưa image, nền tảng lo phần còn lại |
| Ở khách sạn, trả theo đêm | Gần như không gì | **Serverless**: đưa một hàm, trả theo số lần gọi |

Càng xuống dưới bảng càng ít việc vặt, nhưng càng ít quyền tùy chỉnh và đơn giá thường cao hơn.

### 2.2. Định nghĩa chính xác

| Mô hình | Bạn quản lý | Nhà cung cấp quản lý | Ví dụ AWS | Ví dụ GCP |
|---|---|---|---|---|
| **IaaS** (Infrastructure as a Service) | OS, vá lỗi OS, runtime, app | Phần cứng, ảo hóa, mạng vật lý | EC2 | Compute Engine |
| **Container service / PaaS** | Image, cấu hình, số bản chạy | Máy chủ, OS, việc xếp container lên máy | ECS trên Fargate | Cloud Run |
| **Managed service** | Dữ liệu, cấu hình, ai được truy cập | Cài đặt, vá lỗi phần mềm, backup, failover | RDS (PostgreSQL), ElastiCache (Redis) | Cloud SQL, Memorystore |
| **Serverless (FaaS)** | Mã của từng hàm | Mọi thứ còn lại, tự scale cả về 0 | Lambda | Cloud Run functions |

**Quy tắc cho dự án nhỏ:** dùng managed service cho thứ **không phải** lợi thế của bạn. Lợi thế của TicketHub là logic giữ ghế, chống bán trùng; không phải tài vận hành PostgreSQL. Tự chạy PostgreSQL nghĩa là tự viết script backup, tự thử khôi phục, tự vá lỗi bảo mật, tự xử lý khi ổ đầy lúc 2 giờ sáng.

> 💬 **Nói thật:** managed service không xóa công vận hành, chỉ **giảm** nó. Bạn vẫn phải chọn cỡ máy, đặt số ngày giữ backup, theo dõi dung lượng, nâng phiên bản chính. Và nó đắt hơn tự chạy trên một VM cùng cỡ.

### 2.3. Shared responsibility: ai chịu trách nhiệm phần nào

AWS tóm gọn: **nhà cung cấp chịu trách nhiệm bảo mật *của* cloud** (tòa nhà, phần cứng, hypervisor, mạng lõi); **bạn chịu trách nhiệm bảo mật *trong* cloud** (cấu hình, quyền, dữ liệu, mã của bạn).

Ranh giới dịch chuyển theo mô hình dịch vụ. Áp vào từng thành phần của TicketHub:

| Việc | EC2 (app trên VM) | ECS Fargate | RDS PostgreSQL | S3 |
|---|---|---|---|---|
| Vá kernel, OS | **Bạn** | AWS | AWS | AWS |
| Vá phần mềm (JDK trong image, PostgreSQL) | **Bạn** | **Bạn** (JDK nằm trong image của bạn) | AWS (bạn chọn cửa sổ bảo trì) | AWS |
| Mở cổng mạng nào, cho ai | **Bạn** | **Bạn** | **Bạn** | — |
| Ai được đọc/ghi dữ liệu (IAM, mật khẩu DB) | **Bạn** | **Bạn** | **Bạn** | **Bạn** |
| Mã hóa dữ liệu khi lưu | **Bạn** bật | **Bạn** bật | **Bạn** bật (một tùy chọn) | Mặc định bật cho object mới từ 01/2023 |
| Backup | **Bạn** | (app không lưu trạng thái) | AWS chạy; **bạn** đặt số ngày giữ và thử khôi phục | **Bạn** bật versioning nếu cần |

Hàng "ai được đọc/ghi" mới là bài học thật: **các vụ lộ dữ liệu trên cloud phần lớn đến từ cấu hình của khách hàng**, ví dụ bucket để công khai, database mở ra Internet, key bị lộ. Không phải do nhà cung cấp bị hack.

> ✅ **Tự kiểm tra 2:** TicketHub chạy trên Fargate. Một lỗ hổng mới được công bố trong JDK 25. Ai phải vá?
> <details><summary>Đáp án</summary><b>Bạn.</b> JDK nằm trong image do bạn build (<code>FROM eclipse-temurin:25-jre</code>). Fargate lo OS của máy chủ chạy container, không đụng vào bên trong image. Cách vá: đổi base image sang bản đã vá, build lại, deploy lại. Đây là lý do CI nên quét image định kỳ (<a href="../gd8-bao-mat/05-bao-mat-api-supply-chain.md">G8.05</a>).</details>

---

## 3. Region và Availability Zone

### 3.1. Ví dụ đời thường

Một ngân hàng có chi nhánh ở nhiều **thành phố** (region). Trong một thành phố, nó có vài **tòa nhà** cách nhau một quãng, mỗi tòa có nguồn điện, máy phát và đường mạng riêng (Availability Zone). Một tòa mất điện, khách sang tòa bên cạnh. Cả thành phố gặp thiên tai lớn thì mới cần sang thành phố khác.

### 3.2. Định nghĩa

- **Region**: một vùng địa lý, ví dụ `ap-southeast-1` (Singapore). Mỗi region độc lập: tài nguyên tạo ở Singapore không tự xuất hiện ở Tokyo.
- **Availability Zone (AZ)**: một hoặc nhiều trung tâm dữ liệu trong region, có điện, làm mát, mạng riêng. Tên dạng `ap-southeast-1a`, `ap-southeast-1b`. Các AZ trong một region nối nhau bằng mạng độ trễ thấp.

**Chọn region theo:** (1) gần người dùng (từ Việt Nam tới Singapore thường vài chục mili giây), (2) yêu cầu pháp lý về nơi lưu dữ liệu, (3) giá (cùng dịch vụ nhưng mỗi region một giá), (4) dịch vụ cần dùng có ở region đó không.

### 3.3. Vì sao "chạy trên ít nhất 2 AZ"?

AZ là **đơn vị hỏng hóc**. Thiết kế đúng: mọi thành phần quan trọng có bản sao ở AZ khác.

```
              Region ap-southeast-1
   ┌─────────────────────┐   ┌─────────────────────┐
   │ AZ a                │   │ AZ b                │
   │  app task #1        │   │  app task #2        │
   │  RDS primary  ──────┼───┼─► RDS standby       │  ← sao chép đồng bộ (Multi-AZ)
   └─────────────────────┘   └─────────────────────┘
          AZ a mất điện  ──►  load balancer chỉ gửi tới task #2;
                              RDS tự chuyển standby lên làm primary
```

Với RDS Multi-AZ, khi primary hỏng, AWS trỏ bản ghi DNS của endpoint sang standby. Tài liệu AWS ghi thời gian chuyển đổi thường **60–120 giây**. Ứng dụng phải biết **kết nối lại** (connection pool của Spring Boot làm việc này, nhưng các request đang chạy lúc đó vẫn lỗi).

> 💬 **Nói thật:** Multi-AZ cho database tốn khoảng **gấp đôi** tiền DB. Ở staging của M5 thì **không cần**: staging chết nửa tiếng chẳng ai mất tiền. Production thì cần. Ghi rõ lựa chọn này trong ADR, kèm lý do, thay vì bật/tắt theo cảm tính.

---

## 4. Compute: chạy container TicketHub ở đâu?

### 4.1. Ba lựa chọn

| | Máy ảo (EC2) + Docker Compose | Container service (ECS Fargate / Cloud Run) | Kubernetes (EKS / GKE) |
|---|---|---|---|
| Bạn đưa lên | Cả máy: OS, Docker, file Compose | Image + định nghĩa task (CPU, RAM, biến môi trường) | Image + manifest Kubernetes |
| Ai giữ đủ số bản chạy | Bạn (systemd, script) | Dịch vụ tự làm | Kubernetes tự làm |
| Deploy không downtime | Tự làm | Có sẵn (rolling) | Có sẵn |
| Chi phí cố định | Thấp nhất | Trung bình | Cao (riêng control plane của EKS đã tính tiền theo giờ) |
| Phù hợp TicketHub | Học, demo rẻ | **M5 staging** | M9 tùy chọn ([G6.05](05-kubernetes-terraform.md)) |

### 4.2. Bên trong: ECS Fargate chạy image của bạn thế nào

Hãy so với Docker Compose mà bạn đã quen. Trong Compose, một **service** mô tả "chạy image X, cổng Y, biến môi trường Z". ECS tách thành hai khái niệm:

- **Task definition**: bản mô tả bất biến, có số phiên bản (revision): image nào, bao nhiêu CPU/RAM, biến môi trường, secret nào, log đi đâu. Giống khối `services.app` trong Compose.
- **Service**: "luôn giữ **N** task chạy theo task definition revision **R**, và đăng ký chúng vào load balancer". Đây là một **vòng lặp điều chỉnh** (reconciliation loop): ECS liên tục so số task đang chạy với N, thiếu thì tạo, thừa thì dừng. Bạn sẽ gặp lại ý tưởng này ở Kubernetes.

Trích đoạn task definition (JSON thật của ECS, đã lược bớt):

```json
{
  "family": "tickethub-staging",
  "requiresCompatibilities": ["FARGATE"],
  "networkMode": "awsvpc",
  "cpu": "512",
  "memory": "1024",
  "executionRoleArn": "arn:aws:iam::123456789012:role/tickethub-staging-exec",
  "taskRoleArn": "arn:aws:iam::123456789012:role/tickethub-staging-app",
  "containerDefinitions": [
    {
      "name": "app",
      "image": "ghcr.io/<owner>/tickethub:sha-5b45b3b",
      "portMappings": [{ "containerPort": 8080 }],
      "environment": [
        { "name": "SPRING_PROFILES_ACTIVE", "value": "staging" },
        { "name": "JAVA_TOOL_OPTIONS", "value": "-XX:MaxRAMPercentage=75" }
      ],
      "secrets": [
        { "name": "DB_PASSWORD", "valueFrom": "arn:aws:secretsmanager:ap-southeast-1:123456789012:secret:tickethub-staging-db" }
      ],
      "logConfiguration": {
        "logDriver": "awslogs",
        "options": {
          "awslogs-group": "/tickethub/staging",
          "awslogs-region": "ap-southeast-1",
          "awslogs-stream-prefix": "app"
        }
      }
    }
  ]
}
```

Đọc từng phần:

- `"cpu": "512"` là **512 đơn vị CPU = 0,5 vCPU** (1024 đơn vị = 1 vCPU). `"memory": "1024"` là 1024 MiB. Fargate chỉ chấp nhận một số cặp CPU/RAM nhất định (với 0,5 vCPU, RAM từ 1 đến 4 GB).
- `"networkMode": "awsvpc"`: **mỗi task có một network interface riêng, một IP riêng trong subnet của bạn**, và được gắn security group riêng. Chi tiết này quan trọng ở mục 6: với Fargate, security group áp lên **từng task**.
- `executionRoleArn` và `taskRoleArn` là **hai role khác nhau**, rất hay bị nhầm:
  - **Execution role**: quyền của *ECS* để chuẩn bị chạy task: kéo image (từ ECR), ghi log vào CloudWatch, đọc secret để bơm vào biến môi trường.
  - **Task role**: quyền của *chính app TicketHub* khi chạy, ví dụ ghi vé PDF vào S3. Mục 7.4 giải thích app nhận quyền này thế nào.
- `secrets`: ECS đọc giá trị từ Secrets Manager **lúc khởi động task** rồi đặt vào biến môi trường `DB_PASSWORD`. Mật khẩu không nằm trong task definition, không nằm trong image, không nằm trong git. Hệ quả: đổi mật khẩu thì phải **khởi động lại task** mới nhận giá trị mới.
- `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75`: JVM hiện đại tự nhận biết giới hạn RAM của container, nhưng mặc định heap tối đa chỉ bằng **25%** RAM đó. Với task 1 GB, heap tối đa mặc định khoảng 256 MB. Đặt 75% để heap khoảng 768 MB, chừa phần còn lại cho metaspace, stack của thread, bộ nhớ ngoài heap.

> ✅ **Tự kiểm tra 4:** App TicketHub trên Fargate báo `AccessDenied` khi ghi vé vào S3, nhưng task vẫn khởi động bình thường và log vẫn lên CloudWatch. Role nào thiếu quyền?
> <details><summary>Đáp án</summary><b>Task role.</b> Task khởi động và ghi log được nghĩa là execution role ổn. Ghi S3 là việc của app, dùng task role. Thêm <code>s3:PutObject</code> trên bucket vé vào policy của task role (mục 7).</details>

---

## 5. Storage: ba kiểu lưu trữ

### 5.1. Phân biệt

| Kiểu | Hình dung | Ví dụ | TicketHub dùng cho |
|---|---|---|---|
| **Block storage** | Một ổ cứng ảo gắn vào một máy | EBS (AWS), Persistent Disk (GCP) | Ổ đĩa của VM nếu chạy EC2 |
| **Object storage** | Quầy gửi đồ: đưa vào một gói, nhận lại bằng số thẻ, qua HTTP | S3, Cloud Storage | Vé PDF, ảnh sự kiện, file backup xuất ra |
| **Managed database** | Thuê một thủ kho chuyên nghiệp lo cả kho | RDS, Cloud SQL | Booking, hold, seat (PostgreSQL) |

### 5.2. Object storage bên trong: không có thư mục

S3 lưu **object** trong **bucket**. Mỗi object có một **key** (một chuỗi) và nội dung (tới 5 TB). Key `tickets/rock-night/BK-1042/A1.pdf` trông như đường dẫn, nhưng S3 **không có thư mục thật**: đó chỉ là một chuỗi có dấu `/`. Bảng điều khiển hiển thị "thư mục" bằng cách nhóm theo **tiền tố** (prefix).

Hệ quả thực tế:
- "Đổi tên thư mục" nghĩa là chép từng object sang key mới rồi xóa key cũ. Không có thao tác đổi tên.
- Bạn ghi và đọc **cả object**; không sửa được 10 byte ở giữa file như với ổ đĩa.
- Từ tháng 12/2020, S3 **nhất quán mạnh** khi đọc sau khi ghi: ghi xong một object thì lần đọc ngay sau thấy bản mới.
- Tên bucket là **duy nhất trên toàn AWS**, nên hay thêm số tài khoản hoặc hậu tố: `tickethub-staging-tickets-123456789012`.

### 5.3. Trao vé PDF cho khách: presigned URL

Khách đặt vé xong cần tải vé. Cách ngây thơ: để bucket **công khai**. Khi đó ai đoán được key (`BK-1042` → `BK-1043`) là tải được vé của người khác, kèm tên và ghế.

Cách đúng: bucket **riêng tư** (Block Public Access bật sẵn cho bucket mới từ 04/2023), app tạo **presigned URL**: một URL có chữ ký, chỉ dùng cho **đúng một object**, **hết hạn** sau vài phút.

```
 Khách                  TicketHub app                  S3
   │  GET /bookings/BK-1042/ticket                      │
   ├──────────────────────►│                            │
   │                       │ 1. kiểm tra khách có sở hữu BK-1042 không
   │                       │ 2. ký URL bằng credential của task role
   │                       │    (chỉ tính chữ ký, không gọi mạng)
   │  302 → https://...s3...A1.pdf?X-Amz-Expires=300&X-Amz-Signature=...
   │◄──────────────────────┤                            │
   │  GET URL đã ký ──────────────────────────────────► │ 3. S3 kiểm tra chữ ký,
   │                                                    │    hạn, và quyền của người ký
   │◄──────────────────────────────── nội dung PDF ─────┤
```

Chi tiết đáng nhớ: S3 kiểm tra quyền của **người ký** tại **lúc URL được dùng**. Nếu task role không có `s3:GetObject`, URL ký ra vẫn trông hợp lệ nhưng khách nhận `403 AccessDenied`. Và vì task role dùng credential tạm thời, URL cũng hết hiệu lực khi credential dùng để ký hết hạn, dù `X-Amz-Expires` còn.

### 5.4. Managed database: RDS làm gì cho bạn

- **Backup tự động hằng ngày + lưu log giao dịch**, cho phép **khôi phục về một thời điểm** (point-in-time recovery) trong khoảng số ngày bạn đặt (tối đa 35 ngày). Khôi phục luôn tạo **một instance mới**, không ghi đè instance cũ.
- **Vá phiên bản nhỏ** trong cửa sổ bảo trì bạn chọn.
- **Multi-AZ** (mục 3.3), **read replica** để chia tải đọc (M8, [G9.02](../gd9-system-design/02-replication-sharding.md)).
- Theo dõi CPU, số kết nối, dung lượng.

Bạn vẫn phải: chọn cỡ instance, để ý `max_connections` so với số task × kích thước connection pool, và **thử khôi phục** ít nhất một lần. Backup chưa từng được thử khôi phục là backup chưa chắc dùng được.

Redis cho giữ ghế có TTL (M3, [G4.10](../gd4-backend/10-caching-redis.md)) cũng có bản managed: **ElastiCache** (AWS) hay **Memorystore** (GCP).

---

## 6. Network: VPC, subnet, security group

Đây là phần người mới hay "bấm cho chạy được" nhất, và cũng là nơi sinh ra lỗ hổng nhiều nhất. Ta đi chậm.

### 6.1. Ví dụ đời thường: tòa nhà văn phòng

- **VPC** là cả tòa nhà của công ty bạn, có tường bao riêng.
- **Subnet** là các tầng. Tầng trệt có **cửa ra đường** (public subnet). Các tầng trên **không có cửa ra đường** (private subnet).
- **Route table** là bảng chỉ đường dán ở mỗi tầng: "muốn ra phố thì đi lối nào".
- **Security group** là bảo vệ đứng ở cửa **từng phòng**, cầm danh sách ai được vào.

### 6.2. VPC và CIDR

**VPC (Virtual Private Cloud)** là một mạng riêng ảo trong một region. Khi tạo, bạn chọn một dải địa chỉ IP riêng theo ký hiệu **CIDR**, ví dụ `10.0.0.0/16`.

CIDR `a.b.c.d/n` nghĩa là: **n bit đầu cố định**, các bit còn lại tự do. IPv4 có 32 bit, nên dải có 2^(32−n) địa chỉ.

| CIDR | Bit tự do | Số địa chỉ | Dùng cho |
|---|---|---|---|
| `10.0.0.0/16` | 16 | 65.536 | Cả VPC |
| `10.0.1.0/24` | 8 | 256 | Một subnet |
| `10.0.1.0/28` | 4 | 16 | Subnet nhỏ nhất AWS cho phép |

**AWS giữ lại 5 địa chỉ trong mỗi subnet**: địa chỉ mạng (`.0`), router của VPC (`.1`), DNS (`.2`), một địa chỉ dự phòng cho tương lai (`.3`), và địa chỉ cuối cùng (`.255` với /24). Vậy subnet `/24` dùng được **251** địa chỉ.

> 💡 Chọn dải `10.x.x.x` riêng cho mỗi môi trường (staging `10.0.0.0/16`, production `10.1.0.0/16`). Nếu sau này cần nối hai VPC với nhau, hai dải trùng nhau sẽ **không nối được**.

### 6.3. Subnet public và private khác nhau ở đâu?

Một điều nhiều người không biết: **"public" không phải một ô tích của subnet**. Subnet là public **chỉ vì route table của nó** có tuyến đi ra **Internet Gateway (IGW)**:

```
Route table của subnet PUBLIC          Route table của subnet PRIVATE
 Đích           Đi qua                  Đích           Đi qua
 10.0.0.0/16    local                   10.0.0.0/16    local
 0.0.0.0/0      igw-0abc  ← có lối ra   0.0.0.0/0      nat-0123  (hoặc không có dòng này)
```

- `local`: mọi địa chỉ trong VPC đi thẳng tới nhau. Tuyến này luôn có, không xóa được.
- `0.0.0.0/0` nghĩa là "mọi địa chỉ khác", tức Internet. Router chọn tuyến **cụ thể nhất** khớp với đích (prefix dài nhất), nên `10.0.22.15` đi `local`, còn `140.82.112.3` đi `0.0.0.0/0`.

Tài nguyên trong subnet public còn cần **IP công khai** mới nói chuyện được với Internet. Tài nguyên trong subnet private **không thể** bị gọi từ Internet, dù có lỡ mở cổng trong security group.

**Private subnet muốn ra Internet (một chiều) thì sao?** Ví dụ task cần kéo image từ `ghcr.io`, hoặc gọi API cổng thanh toán. Dùng **NAT gateway** đặt ở subnet public: nó cho kết nối **đi ra** và nhận phản hồi về, nhưng không cho ai từ ngoài **mở kết nối vào**. Giống tổng đài công ty: nhân viên gọi ra ngoài được, người ngoài không gọi thẳng vào máy lẻ được.

NAT gateway có giá đáng kể (mục 10). Với S3 có cách miễn phí: **gateway VPC endpoint** cho S3 thêm một tuyến vào route table để đi tới S3 mà không qua NAT.

### 6.4. Security group: tường lửa có trạng thái

**Security group (SG)** gắn vào từng network interface (từng task Fargate, từng instance RDS, load balancer). Ba tính chất quan trọng:

1. **Chỉ có luật cho phép (allow).** Không có luật chặn. Mặc định mọi kết nối **vào** bị chặn; SG mới tạo cho phép mọi kết nối **ra**.
2. **Có trạng thái (stateful).** Cho phép một kết nối đi vào thì phản hồi của kết nối đó tự được đi ra, không cần luật riêng.
3. **Nguồn có thể là một security group khác**, không chỉ dải IP. "Cho phép 5432 từ SG `app`" nghĩa là: mọi thứ đang gắn SG `app` được vào, bất kể IP của nó là gì. Task Fargate khởi động lại, đổi IP, thì luật vẫn đúng.

Tính chất 3 là chìa khóa để làm "chuỗi tin cậy":

| Security group | Cho phép vào | Từ nguồn |
|---|---|---|
| `alb` | TCP 443 (và 80 để chuyển hướng sang 443) | `0.0.0.0/0` (cả Internet) |
| `app` | TCP 8080 | SG `alb` |
| `db` | TCP 5432 | SG `app` |
| `redis` | TCP 6379 | SG `app` |

Đọc bảng: Internet chỉ chạm được load balancer. Chỉ load balancer chạm được app. Chỉ app chạm được database và Redis. Laptop của bạn **không** kết nối thẳng vào database được, và đó là điều tốt (cần thì dùng máy trung gian hoặc SSM Session Manager, xem Bài 2 ở mục 11).

AWS còn có **Network ACL**: luật ở mức subnet, **không có trạng thái** (phải mở cả chiều về), có cả luật chặn. Hầu hết đội nhỏ để NACL mặc định (cho phép tất cả) và chỉ dùng security group.

### 6.5. Lần theo một gói tin

Task app (IP `10.0.21.37`, SG `app`) mở kết nối tới RDS (`10.0.22.15:5432`, SG `db`):

| Bước | Ai kiểm tra | Kết quả |
|---|---|---|
| 1 | SG `app`, chiều **ra** | Cho phép mọi kết nối ra → đi tiếp |
| 2 | Route table subnet của app: `10.0.22.15` thuộc `10.0.0.0/16` → `local` | Đi thẳng trong VPC |
| 3 | SG `db`, chiều **vào**: có luật TCP 5432 từ SG `app` không? | Có → cho vào |
| 4 | PostgreSQL trả lời | SG có trạng thái → phản hồi tự được về |

Nếu thiếu luật ở bước 3, gói tin bị **bỏ đi lặng lẽ**: không có gói "bị từ chối" nào gửi về. App chờ tới khi hết thời gian và báo **connection timeout**. Hãy nhớ triệu chứng này:

- **Timeout** khi kết nối trong cloud → nghĩ ngay tới **security group hoặc route table**.
- **Connection refused** → gói tin tới nơi, nhưng không có tiến trình nào nghe ở cổng đó (sai cổng, dịch vụ chưa chạy).

> ✅ **Tự kiểm tra 6:** Subnet có CIDR `10.0.21.0/24`, route table có `10.0.0.0/16 → local` và `0.0.0.0/0 → nat-0123`. Đây là subnet public hay private? Một máy ngoài Internet có mở kết nối vào task trong subnet này được không?
> <details><summary>Đáp án</summary><b>Private.</b> Lối ra Internet đi qua NAT gateway chứ không phải Internet Gateway. Task ra Internet được (kéo image, gọi API ngoài), nhưng không ai ngoài Internet mở kết nối vào được, vì NAT chỉ cho kết nối khởi tạo từ bên trong.</details>

---

## 7. IAM: ai được làm gì

### 7.1. Tình huống

CI cần quyền deploy bản mới lên ECS. App cần quyền ghi vé vào S3. Bạn cần quyền xem log. **Không ai** trong ba người đó cần quyền xóa database. Nếu tất cả dùng chung một access key quyền admin, một sự cố ở bất kỳ đâu (log CI bị lộ, thư viện độc hại trong app) đều thành sự cố mất cả tài khoản.

Ví dụ đời thường: thẻ từ ở công ty. Nhân viên kế toán quẹt được cửa phòng kế toán, không quẹt được phòng máy chủ. Khách đến họp nhận thẻ khách, **hết hạn cuối ngày**.

### 7.2. Định nghĩa

**IAM (Identity and Access Management)** trả lời câu hỏi: **principal** (ai) được thực hiện **action** (hành động gì) trên **resource** (tài nguyên nào), với **condition** (điều kiện nào).

- **Principal**: người dùng IAM, **role** (một danh tính không có mật khẩu cố định; ai "đóng vai" thì nhận credential tạm thời), hoặc một dịch vụ AWS.
- **Action**: dạng `dịch-vụ:Thao-tác`, ví dụ `s3:PutObject`, `ecs:UpdateService`.
- **Resource**: định danh bằng **ARN** (Amazon Resource Name), ví dụ `arn:aws:s3:::tickethub-staging-tickets-123456789012/*` (mọi object trong bucket).

Policy viết bằng JSON:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "WriteAndReadTicketPdfs",
      "Effect": "Allow",
      "Action": ["s3:PutObject", "s3:GetObject"],
      "Resource": "arn:aws:s3:::tickethub-staging-tickets-123456789012/tickets/*"
    }
  ]
}
```

- `"Version": "2012-10-17"` là **phiên bản ngôn ngữ policy**, không phải ngày bạn viết. Luôn ghi đúng chuỗi này; thiếu nó, policy bị hiểu theo phiên bản cũ và một số tính năng (như biến `${aws:username}` trong policy) không hoạt động.
- `Statement` là **mảng** các luật. `Sid` là tên mô tả, không bắt buộc nhưng giúp review.
- `Resource` kết thúc bằng `tickets/*`: app chỉ ghi được dưới tiền tố `tickets/`, không đụng tới phần khác của bucket.

### 7.3. AWS đánh giá policy thế nào

Mỗi lần gọi API, AWS chạy logic sau (đã đơn giản hóa):

```
1. Có statement "Deny" nào khớp với yêu cầu không?   ── có ──► TỪ CHỐI (deny tường minh luôn thắng)
            │ không
            ▼
2. Có statement "Allow" nào khớp không?               ── có ──► CHO PHÉP
            │ không
            ▼
3. TỪ CHỐI (từ chối ngầm định — implicit deny)
```

Hai hệ quả:
- Không viết gì = không có quyền. Bạn **cộng dần** quyền, không phải trừ dần.
- Một `Deny` tường minh ở bất kỳ đâu (ví dụ policy cấp tổ chức "cấm mọi thứ ngoài region Singapore") thắng mọi `Allow`.

**Least privilege (quyền tối thiểu):** chỉ cấp đúng action cần, trên đúng resource cần ([G8.03](../gd8-bao-mat/03-authorization.md)). Mỗi dấu `*` trong `Action` hay `Resource` là một câu hỏi bạn phải trả lời được "vì sao cần".

### 7.4. Bên trong: app lấy quyền mà không cần access key

Cách sai phổ biến: tạo một IAM user, lấy access key dài hạn, nhét vào biến môi trường `AWS_ACCESS_KEY_ID`. Key đó sống mãi cho tới khi ai đó nhớ xóa, và sẽ lọt vào log, ảnh chụp màn hình, file `.env` gửi nhầm.

Cách đúng là **role**. Một role có hai loại policy:

1. **Trust policy**: *ai được phép đóng vai này*. Với task role của ECS, đó là dịch vụ `ecs-tasks.amazonaws.com`.
2. **Permission policy**: *đóng vai rồi thì được làm gì* (policy S3 ở mục 7.2).

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Principal": { "Service": "ecs-tasks.amazonaws.com" },
      "Action": "sts:AssumeRole"
    }
  ]
}
```

Khi task chạy, chuyện xảy ra từng bước:

```
1. ECS khởi động container, đặt sẵn biến môi trường
   AWS_CONTAINER_CREDENTIALS_RELATIVE_URI=/v2/credentials/<id>
2. App gọi S3 qua AWS SDK. SDK đi theo "chuỗi tìm credential" mặc định:
   có AWS_ACCESS_KEY_ID không? → không
   ... → thấy AWS_CONTAINER_CREDENTIALS_RELATIVE_URI → gọi HTTP tới
   endpoint nội bộ 169.254.170.2 kèm URI đó
3. Endpoint trả về credential TẠM THỜI của task role
   (access key, secret key, session token, thời điểm hết hạn)
4. SDK ký request S3 bằng credential đó. Gần hết hạn thì tự lấy bộ mới.
```

Với EC2, cơ chế tương tự nhưng endpoint là **instance metadata** `169.254.169.254`. Nên bật **IMDSv2** (bắt buộc dùng token phiên) để chống kiểu tấn công SSRF lừa app gọi endpoint này và lấy trộm credential (xem [G8.01](../gd8-bao-mat/01-owasp.md)).

Kết quả: **trong code và cấu hình không có một secret AWS nào**. Credential có bị lộ cũng chỉ sống vài giờ.

### 7.5. CI deploy bằng OIDC, không lưu key trong GitHub

Cùng ý tưởng cho GitHub Actions ([G6.02](02-ci-cd.md)):

1. Trong AWS, khai báo GitHub (`token.actions.githubusercontent.com`) là một **OIDC identity provider** được tin cậy.
2. Tạo role `tickethub-deployer` với trust policy: "chỉ chấp nhận token OIDC có `aud` là `sts.amazonaws.com` và `sub` là `repo:<owner>/tickethub:ref:refs/heads/main`" (tức chỉ workflow chạy trên nhánh `main` của đúng repo này).
3. Workflow khai báo `permissions: id-token: write`, rồi dùng action `aws-actions/configure-aws-credentials` với `role-to-assume`. GitHub cấp một token ngắn hạn có chữ ký; AWS STS kiểm tra chữ ký và điều kiện (`sts:AssumeRoleWithWebIdentity`), rồi trả credential tạm thời.

Một PR từ fork, hay workflow chạy trên nhánh khác, có `sub` không khớp, nên không deploy được.

### 7.6. Tài khoản root

Tài khoản root (email đăng ký AWS) có toàn quyền và IAM không giới hạn được nó. Việc cần làm ngay ngày đầu: bật **MFA** cho root, không tạo access key cho root, cất đi và dùng một danh tính riêng cho việc hằng ngày.

> ✅ **Tự kiểm tra 7:** Policy dưới đây vi phạm nguyên tắc quyền tối thiểu ở đâu?
> ```json
> { "Version": "2012-10-17",
>   "Statement": [{ "Effect": "Allow", "Action": "s3:*", "Resource": "*" }] }
> ```
> <details><summary>Đáp án</summary><code>s3:*</code> cho mọi thao tác S3, kể cả <code>s3:DeleteBucket</code> và <code>s3:PutBucketPolicy</code> (tự làm bucket thành công khai). <code>"Resource": "*"</code> áp lên <b>mọi bucket</b> trong tài khoản, kể cả bucket chứa state Terraform hay backup. Sửa: liệt kê đúng action (<code>s3:PutObject</code>, <code>s3:GetObject</code>) trên đúng ARN của bucket vé (mục 7.2).</details>

---

## 8. Load balancer: cửa ngõ duy nhất

### 8.1. Vì sao cần?

Có 2 task app, mỗi task một IP riêng, đổi IP mỗi lần deploy. Người dùng không thể biết phải gõ IP nào. Cần một điểm vào **ổn định**, biết task nào đang khỏe, và chia đều request. Đó là **load balancer**.

AWS có **Application Load Balancer (ALB)**, làm việc ở tầng HTTP (tầng 7): đọc được đường dẫn, header, tên miền.

### 8.2. Các thành phần của ALB

```
 Internet ──► Listener :443 (TLS, chứng chỉ từ ACM)
                │  luật: path /*  →  forward
                ▼
            Target group "tickethub-app" (cổng 8080, health check GET /actuator/health/readiness)
                ├── 10.0.21.37:8080   healthy   ◄── nhận request
                └── 10.0.22.41:8080   unhealthy ◄── không nhận (đang khởi động)
 Listener :80 ──► chuyển hướng 301 sang https
```

- **Listener**: cổng mà ALB nghe. Listener 443 giữ **chứng chỉ TLS** (lấy miễn phí từ AWS Certificate Manager cho tên miền của bạn). ALB **kết thúc TLS** (giải mã) rồi chuyển HTTP vào trong VPC.
- **Target group**: danh sách đích (với Fargate là IP của task, kiểu target `ip`). ECS service tự đăng ký task mới và hủy đăng ký task cũ.
- **Health check**: ALB gọi định kỳ một đường dẫn trên từng target (mặc định mỗi 30 giây). Cần một số lần **liên tiếp** thành công mới coi là khỏe, và một số lần liên tiếp thất bại mới coi là hỏng; các ngưỡng này chỉnh được. Chỉ target khỏe mới nhận request. Spring Boot Actuator có sẵn `/actuator/health/readiness` ([G7.03](../gd7-giam-sat/03-health-alerting.md)).
- **Deregistration delay** (connection draining): khi một target bị gỡ (lúc deploy), ALB **ngừng gửi request mới** nhưng chờ các request đang chạy hoàn tất, mặc định tối đa 300 giây. Chi tiết này quyết định deploy có làm rơi request hay không ([G6.06](06-chien-luoc-deploy.md)).

Một chi tiết bất ngờ: nếu **mọi** target trong target group đều unhealthy, ALB **"fail open"**: nó gửi request tới tất cả target, bất kể health check. Lý do: thà thử còn hơn chắc chắn lỗi. Hệ quả: health check sai đường dẫn có thể không làm staging chết ngay, mà làm ECS liên tục thay task (vì ECS thấy task không khỏe).

ALB chạy trên nhiều AZ; bạn phải chỉ định **ít nhất 2 subnet ở 2 AZ** khi tạo.

### 8.3. Lần theo một request từ trình duyệt

Khách mở `https://staging.tickethub.example/events/rock-night/seats`:

| Bước | Chuyện gì xảy ra | Nếu hỏng ở đây thì thấy gì |
|---|---|---|
| 1 | DNS (Route 53) trả về IP của ALB (bản ghi alias) | Trình duyệt báo không phân giải được tên miền |
| 2 | Bắt tay TCP + TLS với ALB trên cổng 443; SG `alb` cho 443 từ `0.0.0.0/0` | Timeout (SG `alb` thiếu luật); lỗi chứng chỉ (sai tên miền trên cert) |
| 3 | Listener 443 khớp luật, chọn target group | Phản hồi của hành động mặc định (ví dụ `404`) nếu không luật nào khớp |
| 4 | ALB chọn một target, mở kết nối tới `10.0.21.37:8080`; SG `app` cho 8080 từ SG `alb` | **`503`**: target group không có target nào được đăng ký. **`504`**: ALB không kết nối được tới target trong thời gian chờ (thường do SG `app` chặn) hoặc target không trả lời kịp. **`502`**: target đóng kết nối hoặc trả phản hồi hỏng (app crash giữa chừng) |
| 5 | App truy vấn RDS `:5432` (SG `db` cho từ SG `app`) | App log "connection timeout"; người dùng thấy `500` từ app hoặc `504` nếu app treo quá lâu |
| 6 | Phản hồi đi ngược lại; ALB mã hóa TLS gửi về trình duyệt | |

Bảng này là "bản đồ gỡ lỗi" khi staging không vào được. **Đọc mã lỗi để biết hỏng ở tầng nào**, thay vì đổi bừa cấu hình.

---

## 9. Ghép lại: kiến trúc staging của TicketHub

### 9.1. Sơ đồ trên AWS

```
                           Người dùng (trình duyệt)
                                     │ https://staging.tickethub.example
                                     ▼
                              Route 53 (DNS)
 ┌───────────────────────── VPC 10.0.0.0/16 · region ap-southeast-1 ─────────────────────────┐
 │                                                                                            │
 │   AZ ap-southeast-1a                             AZ ap-southeast-1b                        │
 │  ┌─ public 10.0.1.0/24 ─────────────┐           ┌─ public 10.0.2.0/24 ─────────────┐      │
 │  │  ALB (node)          [SG alb]    │           │  ALB (node)          [SG alb]    │      │
 │  │  NAT gateway                     │           │                                  │      │
 │  └──────────────┬───────────────────┘           └──────────────┬───────────────────┘      │
 │                 │ :8080                                        │ :8080                    │
 │  ┌─ private 10.0.21.0/24 ───────────┐           ┌─ private 10.0.22.0/24 ───────────┐      │
 │  │  Fargate task #1     [SG app]    │           │  Fargate task #2     [SG app]    │      │
 │  │  RDS PostgreSQL      [SG db]     │           │  (subnet dự phòng cho RDS)       │      │
 │  │  ElastiCache Redis   [SG redis]  │           │                                  │      │
 │  └──────────────────────────────────┘           └──────────────────────────────────┘      │
 │        │ S3 gateway endpoint (miễn phí)                                                    │
 └────────┼───────────────────────────────────────────────────────────────────────────────────┘
          ▼
   S3: tickethub-staging-tickets-…   (riêng tư, Block Public Access)
   Secrets Manager: mật khẩu DB  ·  CloudWatch Logs: /tickethub/staging (retention 14 ngày)
   IAM: role exec, role app (task role), role deployer (OIDC cho GitHub Actions)
   Image: ghcr.io/<owner>/tickethub:sha-xxxxxxx  (kéo qua NAT gateway)
```

Các điểm cần đọc ra từ sơ đồ:
- Chỉ có **ALB** và NAT gateway nằm ở subnet public. App, database, Redis ở subnet private.
- RDS cần một **DB subnet group** gồm subnet ở **ít nhất 2 AZ**, kể cả khi chỉ chạy một instance (không Multi-AZ). Đó là lý do có "subnet dự phòng" ở AZ b.
- Task kéo image từ `ghcr.io` (ngoài Internet) nên **cần NAT gateway**. Nếu đẩy image vào ECR thì có thể dùng VPC endpoint thay NAT, nhưng endpoint dạng interface cũng tính tiền theo giờ.
- Chỉ một NAT gateway ở AZ a: rẻ hơn, nhưng AZ a sập thì task ở AZ b mất đường ra Internet. Production thường đặt mỗi AZ một NAT.
- 2 task ở 2 AZ: deploy rolling không gián đoạn được, và AZ a sập thì app vẫn sống (database thì không, vì không Multi-AZ; đây là đánh đổi có chủ ý cho staging).

### 9.2. Phương án rẻ hơn cho staging (và cái giá của nó)

NAT gateway là khoản cố định đáng kể (mục 10). Một phương án hay gặp cho môi trường không quan trọng: đặt task Fargate ở **subnet public, có IP công khai**, và **khóa bằng SG** (`app` chỉ nhận 8080 từ SG `alb`).

| | Task ở subnet private + NAT | Task ở subnet public + IP công khai |
|---|---|---|
| Chi phí cố định | Cao hơn (NAT tính theo giờ + theo GB) | Thấp hơn (chỉ phí IPv4 công khai theo giờ) |
| Lớp bảo vệ | Hai lớp: không có đường vào + SG | Một lớp: chỉ SG. Sai một dòng SG là app lộ ra Internet |
| Hợp với | Production, mọi thứ có dữ liệu thật | Staging, học tập; ghi rõ trong ADR |

Database và Redis thì **luôn** ở subnet private, không có ngoại lệ.

### 9.3. Đối chiếu AWS ↔ GCP

| Vai trò | AWS | GCP | Khác biệt đáng biết |
|---|---|---|---|
| Máy ảo | EC2 | Compute Engine | |
| Chạy container không quản lý máy | ECS trên Fargate | Cloud Run | Cloud Run scale được **về 0** khi không có request, có sẵn HTTPS và tên miền mặc định |
| Kubernetes được quản lý | EKS | GKE | |
| PostgreSQL managed | RDS | Cloud SQL | |
| Redis managed | ElastiCache | Memorystore | |
| Object storage | S3 | Cloud Storage | Presigned URL bên GCP gọi là **signed URL** |
| Mạng riêng | VPC thuộc một region; subnet thuộc một AZ | VPC **toàn cầu**; subnet thuộc một region | |
| Tường lửa | Security group (gắn vào network interface) | VPC firewall rules (áp theo **network tag** hoặc service account) | |
| Đi ra Internet từ mạng riêng | NAT gateway | Cloud NAT | |
| Load balancer HTTP | ALB | Cloud Load Balancing (Application Load Balancer) | |
| Quyền | IAM: policy JSON gắn vào user/role | IAM: gán **role** (tập quyền định sẵn) cho principal trên resource; app chạy bằng **service account** | |
| CI không dùng key | IAM OIDC provider + role | Workload Identity Federation | |
| Secret | Secrets Manager | Secret Manager | |
| Kho image | ECR | Artifact Registry | |
| Log | CloudWatch Logs | Cloud Logging | |
| Cảnh báo ngân sách | AWS Budgets | Cloud Billing budgets | |

> ✅ **Tự kiểm tra 9:** Trong sơ đồ 9.1, nếu xóa NAT gateway (và không thêm gì khác), lần deploy tiếp theo hỏng ở đâu? Các task đang chạy có chết không?
> <details><summary>Đáp án</summary>Task <b>mới</b> không kéo được image từ <code>ghcr.io</code> (không có đường ra Internet), nên ECS báo lỗi kéo image và task không khởi động. Task <b>đang chạy</b> vẫn phục vụ được, vì request từ ALB đi trong VPC, còn ghi S3 đi qua gateway endpoint. Nhưng nếu app gọi API bên ngoài (cổng thanh toán, email), các lời gọi đó sẽ timeout.</details>

---

## 10. Chi phí: hiểu hóa đơn trước khi nó tới

### 10.1. Tiền đi về đâu

Cloud tính tiền theo ba trục chính: **thời gian chạy** (giờ/giây máy, giờ load balancer), **dung lượng lưu** (GB-tháng), **dữ liệu truyền** (GB). Bảng dưới là **cỡ độ lớn** cho staging ở mục 9.1, chỉ để bạn biết khoản nào to, khoản nào nhỏ. Giá thật thay đổi theo region và theo thời gian: **luôn kiểm tra bằng AWS Pricing Calculator** (calculator.aws) trước khi tạo.

| Thành phần | Tính tiền theo | Cỡ độ lớn mỗi tháng (chạy 24/7) |
|---|---|---|
| 2 task Fargate 0,5 vCPU / 1 GB | vCPU-giờ + GB-giờ | Vài chục USD |
| RDS `db.t4g.micro`, 20 GB, một AZ | giờ instance + GB lưu | Cỡ 15–25 USD |
| ElastiCache node nhỏ nhất | giờ node | Cỡ 10–20 USD |
| ALB | giờ + đơn vị tải (LCU) | Cỡ 20 USD trở lên |
| **NAT gateway** | **giờ + mỗi GB đi qua** | **Cỡ 35–45 USD chỉ để tồn tại** |
| IPv4 công khai | giờ cho mỗi địa chỉ (AWS tính từ 02/2024) | Cỡ 3,6 USD mỗi địa chỉ |
| S3, CloudWatch Logs, Secrets Manager | GB lưu, GB log nạp vào, số secret | Vài USD nếu dọn log hợp lý |

Nhìn bảng sẽ thấy: một staging "nhỏ" chạy 24/7 vẫn dễ vượt **100 USD/tháng**, và phần lớn là **chi phí cố định** (NAT, ALB, DB) chứ không phải phần tính toán.

### 10.2. Các khoản "ẩn" hay gây sốc

- **Data transfer ra Internet** tính theo GB; dữ liệu đi **vào** thường miễn phí. Truyền **giữa các AZ** cũng tính phí.
- **NAT gateway** tính phí xử lý **mỗi GB** đi qua, cộng phí giờ. Kéo image 300 MB mỗi lần deploy, deploy 20 lần mỗi ngày cho 2 task là khoảng 12 GB/ngày qua NAT.
- **Log lưu vô thời hạn**: log group của CloudWatch mặc định **không bao giờ hết hạn**. Đặt retention (ví dụ 14 ngày cho staging).
- **Snapshot và volume mồ côi**: xóa máy nhưng ổ đĩa, snapshot vẫn còn và vẫn tính tiền.
- **Tài nguyên quên ở region khác**: làm thử ở `us-east-1` rồi quên. Bảng điều khiển chỉ hiện region đang chọn.

### 10.3. Hàng rào bảo vệ (làm ngay ngày đầu)

1. **Budget alert**: AWS Budgets, gửi email khi chi phí *thực tế* vượt 50%, 80%, 100% ngân sách, và khi chi phí *dự báo* vượt 100%. Lưu ý: budget **chỉ cảnh báo**, không tự tắt tài nguyên.
2. **Tag** mọi tài nguyên (`project=tickethub`, `env=staging`, `owner=...`) và kích hoạt các tag đó làm cost allocation tag để lọc hóa đơn theo tag. Terraform làm việc gắn tag tự động bằng `default_tags` ([G6.05](05-kubernetes-terraform.md)).
3. **Tắt staging ngoài giờ**: đặt số task của ECS service về 0; dừng RDS (RDS dừng quá **7 ngày** sẽ tự bật lại). Hoặc dùng IaC để **xóa hẳn và dựng lại** khi cần, rẻ nhất.
4. **Đọc trang free tier hiện hành** của nhà cung cấp. Chương trình này thay đổi theo thời gian (năm 2025 AWS chuyển tài khoản mới sang mô hình tín dụng có thời hạn), đừng tin bài viết cũ trên mạng.

> 💬 **Nói thật:** với dự án học, một VM nhỏ chạy Docker Compose, hoặc Cloud Run + Cloud SQL nhỏ nhất, rẻ hơn kiến trúc 9.1 nhiều. Kiến trúc 9.1 đáng học vì nó **giống production thật**. Chọn cái nào là một quyết định có đánh đổi: ghi vào ADR (mục 12).

---

## 11. Luyện tập

Phần lớn bài tập làm **trên giấy**, không cần tài khoản cloud. Bài 6 dùng tài khoản thật là tùy chọn.

### Bài 1: Chia mạng

Bạn có VPC `10.0.0.0/16`, 2 AZ. Cần: 2 subnet public, 2 subnet private cho app, 2 subnet private cho dữ liệu (DB, Redis). Mỗi subnet `/24`.

a) Viết CIDR cho 6 subnet theo một quy ước dễ nhớ.
b) Mỗi subnet dùng được bao nhiêu địa chỉ? Cả 6 subnet chiếm bao nhiêu phần trăm VPC?
c) Viết route table cho subnet public, private app và private dữ liệu.

**Kết quả mong đợi để đối chiếu (b):** 251 địa chỉ mỗi subnet; 6 × 256 = 1.536 trên 65.536, khoảng 2,3%.

### Bài 2: Viết security group

Từ kiến trúc 9.1, viết bảng luật **vào** cho 4 SG (`alb`, `app`, `db`, `redis`): cổng, giao thức, nguồn. Sau đó trả lời: bạn muốn chạy `psql` từ laptop vào RDS staging để xem dữ liệu. **Không** mở 5432 ra Internet thì làm cách nào?

### Bài 3: Bắt lỗi trong policy

Policy sau được gắn vào **task role** của TicketHub. Tìm **ít nhất 4** vấn đề.

```json
{
  "Statement": [
    {
      "Effect": "Allow",
      "Action": ["s3:*", "ecs:*"],
      "Resource": "*"
    },
    {
      "Effect": "Allow",
      "Action": "secretsmanager:GetSecretValue",
      "Resource": "*"
    }
  ]
}
```

### Bài 4: Gỡ lỗi theo triệu chứng

Với mỗi triệu chứng, chỉ ra tầng nghi ngờ đầu tiên (dùng bảng 8.3 và mục 6.5) và bước kiểm tra:

a) Trình duyệt chờ rất lâu rồi báo không kết nối được; `nslookup` ra đúng địa chỉ của ALB.
b) ALB trả `503 Service Temporarily Unavailable` ngay sau một lần deploy; tab Tasks của ECS service cho thấy task mới liên tục dừng.
c) Log app: `Connection to tickethub-staging.xxxx.rds.amazonaws.com:5432 refused`.
d) Log app: `SocketTimeoutException: Connect timed out` khi kết nối RDS.

### Bài 5: Ước lượng chi phí

Dùng AWS Pricing Calculator, region Singapore, ước lượng chi phí một tháng cho kiến trúc 9.1. Tính lại cho phương án 9.2 (không NAT) và phương án "staging chỉ bật 8 giờ/ngày, 5 ngày/tuần". Ghi ba con số và khoản nào chiếm nhiều nhất.

**Kết quả mong đợi:** không có con số "đúng" duy nhất vì giá thay đổi. Điều cần thấy: NAT, ALB, RDS là ba khoản cố định lớn; bật 40 trên 168 giờ mỗi tuần cắt phần tính theo giờ xuống còn khoảng một phần tư, nhưng **không** cắt được phần lưu trữ (dung lượng RDS, snapshot, S3).

### Bài 6 (tùy chọn, có tài khoản): presigned URL bằng tay

Chỉ làm sau khi đã đặt budget alert. Bài này chỉ dùng S3 (gần như miễn phí ở quy mô này); không tạo NAT, RDS hay ALB.

```bash
aws sts get-caller-identity           # bạn đang là ai? (account, ARN của principal)
aws s3 mb s3://tickethub-lab-<ten-ban>-<so-ngau-nhien> --region ap-southeast-1
echo "ve thu" > ve.txt
aws s3 cp ve.txt s3://tickethub-lab-.../tickets/BK-1/A1.txt
aws s3 presign s3://tickethub-lab-.../tickets/BK-1/A1.txt --expires-in 60
# Mở URL ngay: tải được. Chờ hơn 60 giây rồi mở lại: lỗi hết hạn (AccessDenied, "Request has expired").
aws s3 rb s3://tickethub-lab-... --force   # dọn sạch: xóa object rồi xóa bucket
```

**Kết quả mong đợi:** lần mở đầu thấy nội dung "ve thu"; lần sau nhận XML lỗi có chữ `Request has expired`. Thử thêm: mở URL object **không** có tham số ký → `AccessDenied`, chứng tỏ bucket riêng tư.

<details>
<summary>💡 Gợi ý</summary>

- **Bài 1:** dùng octet thứ ba để mã hóa vai trò và AZ: `1`, `2` cho public; `11`, `12` cho app; `21`, `22` cho dữ liệu.
- **Bài 2:** nghĩ tới "máy trung gian" bên trong VPC, hoặc một cách mở phiên được cấp quyền qua IAM thay vì qua cổng mạng.
- **Bài 3:** đọc lại mục 4.2 và 7.2–7.4. Có một lỗi không liên quan tới quyền mà tới cú pháp.
- **Bài 4:** timeout ≠ refused (mục 6.5). 503 nghĩa là không có target nào được đăng ký.

</details>

<details>
<summary>🔑 Lời giải Bài 1–2</summary>

**Bài 1.**

| Subnet | AZ a | AZ b |
|---|---|---|
| Public | `10.0.1.0/24` | `10.0.2.0/24` |
| Private app | `10.0.11.0/24` | `10.0.12.0/24` |
| Private dữ liệu | `10.0.21.0/24` | `10.0.22.0/24` |

Mỗi subnet: 256 − 5 = **251** địa chỉ. Tổng 1.536 / 65.536 ≈ 2,3%. Phần còn lại để dành mở rộng (AZ thứ ba, tầng mới). Không cần tiết kiệm địa chỉ trong dải riêng `10.x`.

Route table:

```
public:        10.0.0.0/16 → local      0.0.0.0/0 → igw-…
private app:   10.0.0.0/16 → local      0.0.0.0/0 → nat-…    (+ tuyến tới S3 qua gateway endpoint)
private data:  10.0.0.0/16 → local      (không có lối ra Internet; DB và Redis không cần)
```

Sơ đồ 9.1 gộp app và dữ liệu vào chung subnet private cho gọn. Tách riêng như bài này cho phép route table của tầng dữ liệu **không có đường ra Internet nào**, thêm một lớp phòng thủ: kể cả khi kẻ tấn công chiếm được DB, dữ liệu cũng không tự gửi ra ngoài được.

**Bài 2.**

| SG | Cổng | Nguồn |
|---|---|---|
| `alb` | TCP 443, TCP 80 | `0.0.0.0/0` (và `::/0` nếu dùng IPv6) |
| `app` | TCP 8080 | SG `alb` |
| `db` | TCP 5432 | SG `app` |
| `redis` | TCP 6379 | SG `app` |

Vào DB từ laptop mà không mở 5432 ra Internet: (1) dùng **SSM Session Manager** mở phiên chuyển tiếp cổng qua một instance nhỏ trong VPC (phiên được cấp quyền bằng IAM, có ghi log, không cần mở cổng SSH nào); hoặc (2) một **bastion host** ở subnet public chỉ nhận SSH từ IP nhà bạn, rồi mở SSH tunnel. Cả hai cách đều cần thêm vào SG `db` luật 5432 từ SG của máy trung gian. Cách 1 tốt hơn vì không có cổng nào mở ra Internet.

</details>

<details>
<summary>🔑 Lời giải Bài 3–4</summary>

**Bài 3.**
1. **Thiếu `"Version": "2012-10-17"`.** Policy bị hiểu theo phiên bản ngôn ngữ cũ.
2. **`s3:*` trên `Resource: "*"`**: app xóa được mọi bucket, sửa bucket policy để công khai bucket, đọc bucket chứa state Terraform. Chỉ cần `s3:PutObject`, `s3:GetObject` trên `arn:aws:s3:::<bucket-vé>/tickets/*`.
3. **`ecs:*`**: app không có lý do gì để điều khiển ECS. Một lỗ hổng thực thi mã từ xa trong app sẽ thành quyền tắt dịch vụ hoặc thay image của chính nó. Xóa hẳn.
4. **`secretsmanager:GetSecretValue` trên `*`**: đọc được **mọi** secret trong tài khoản. Hơn nữa, mật khẩu DB đã được ECS bơm qua mục `secrets` của task definition, mà việc đó dùng **execution role**. Task role không cần quyền này.
5. (Ghi chú) Không có `Sid`: không sai, nhưng có `Sid` mô tả mục đích thì review dễ hơn.

**Bài 4.**
- a) Treo lâu khi tới ALB → **SG `alb`** thiếu luật 443 từ Internet, hoặc ALB nằm trong subnet không có route ra IGW. Kiểm tra SG và route table của subnet ALB.
- b) 503 → target group **không còn target nào được đăng ký**: task mới chết trước khi kịp đăng ký, task cũ đã bị gỡ. Xem lý do dừng (stopped reason) của task trong ECS và log CloudWatch: thiếu biến môi trường, sai mật khẩu DB, không kéo được image, hết RAM. (Nếu task vẫn chạy nhưng health check sai, ALB sẽ "fail open" và ECS sẽ liên tục thay task, mục 8.2.)
- c) **Refused** → gói tin tới được nơi, nhưng không có gì nghe ở 5432. Sai cổng trong `DB_URL`? Instance RDS đang khởi động lại hay đang bảo trì?
- d) **Timeout** → gói tin bị bỏ: **SG `db`** thiếu luật 5432 từ SG `app`, hoặc task đang gắn nhầm SG.

</details>

---

## 12. Áp dụng vào TicketHub: deploy staging ở M5

Đầu ra của M5 trong roadmap: **workflow CI và môi trường staging**; mỗi lần merge vào `main` là TicketHub tự động lên staging. Phần này đi qua các **quyết định** bạn phải đưa ra. Mỗi quyết định nên thành một mục trong ADR ([G3.10](../gd3-thiet-ke/10-adr-design-doc.md), mẫu ở [`docs/adr/0000-template.md`](../../adr/0000-template.md)).

### 12.1. Quyết định 1: nhà cung cấp và mức trừu tượng

| Phương án | Ưu | Nhược |
|---|---|---|
| VM nhỏ + Docker Compose | Rẻ nhất, hiểu rõ từng thứ, dùng lại `compose.yaml` | Một máy = một điểm chết; tự vá OS, tự backup DB; deploy có downtime |
| **AWS: ECS Fargate + RDS + ALB** (mục 9.1) | Giống production thật, học đúng khái niệm VPC/IAM/LB | Đắt nhất (mục 10), nhiều thứ phải cấu hình |
| GCP: Cloud Run + Cloud SQL | Scale về 0, HTTPS có sẵn, ít cấu hình mạng | Cloud SQL vẫn tính tiền khi app ngủ; ít "thấy" tầng mạng hơn |
| PaaS (Render, Fly.io…) | Nhanh nhất | Học được ít nhất về hạ tầng; phụ thuộc giới hạn gói miễn phí |

Không có đáp án đúng duy nhất. Tiêu chí gợi ý: **ngân sách mỗi tháng**, **muốn học gì** (GĐ6 nhắm VPC, IAM, managed DB), và **thời gian** (M5 khoảng 6 tuần cho cả Docker, CI/CD, cloud).

### 12.2. Quyết định 2: mạng

- Dải VPC và cách chia subnet (Bài 1).
- App ở private + NAT, hay public + IP công khai + SG chặt (mục 9.2)? Ghi rõ đánh đổi.
- Database và Redis: **private, không ngoại lệ**.

### 12.3. Quyết định 3: danh tính và quyền

Liệt kê mọi principal và quyền của chúng. Bảng này nên có trong ADR:

| Principal | Được làm | Không được làm |
|---|---|---|
| Role exec (ECS) | Kéo image, ghi log vào `/tickethub/staging`, đọc đúng secret DB | Mọi thứ khác |
| Role app (task role) | `s3:PutObject`, `s3:GetObject` trên `…/tickets/*` | Đọc secret khác, đụng tới ECS, IAM |
| Role deployer (OIDC, chỉ nhánh `main`) | Đăng ký task definition mới, cập nhật ECS service staging, `iam:PassRole` cho đúng 2 role trên | Tạo IAM user, xóa DB |
| Bạn (người) | Đọc mọi thứ; sửa qua Terraform | Dùng root hằng ngày |

`iam:PassRole` là quyền ít người để ý: khi deployer đăng ký task definition có `taskRoleArn`, nó đang "trao" role đó cho ECS. Không giới hạn PassRole thì deployer có thể trao **bất kỳ** role nào, kể cả role admin, cho một task do chính nó tạo. Đó là đường leo thang đặc quyền kinh điển.

### 12.4. Quyết định 4: cấu hình và secret

Theo [G6.03](03-moi-truong-12factor.md): `DB_URL`, `REDIS_HOST`, `HOLD_TTL` vào `environment`; `DB_PASSWORD` vào `secrets` (Secrets Manager). Không secret nào nằm trong image, trong git, hay dạng chữ trong task definition ([G8.04](../gd8-bao-mat/04-ma-hoa-secret.md)).

### 12.5. Quyết định 5: tạo hạ tầng bằng gì

Bấm trên console để **học** thì được. Nhưng staging thật của M5 nên được mô tả bằng **Terraform** (bài kế tiếp, [G6.05](05-kubernetes-terraform.md)): review được qua PR, dựng lại được khi lỡ xóa, xóa sạch được để không tốn tiền.

### 12.6. Kiểm tra sau khi dựng (checklist cho PR)

Mỗi dòng là một "test" cho hạ tầng. Tự chạy và ghi kết quả vào PR:

| # | Kiểm tra | Cách làm | Mong đợi |
|---|---|---|---|
| 1 | Staging truy cập được qua HTTPS | `curl -I https://staging.../actuator/health` | `200`, chứng chỉ hợp lệ |
| 2 | HTTP chuyển sang HTTPS | `curl -I http://staging...` | `301`, `Location: https://...` |
| 3 | Database không lộ ra Internet | Từ laptop: `nslookup <rds-endpoint>` rồi `nc -vz -w 5 <rds-endpoint> 5432` | Endpoint phân giải ra IP **riêng** (`10.0.x.x`); `nc` không kết nối được |
| 4 | Bucket vé không công khai | Mở URL object không ký | `403 AccessDenied` |
| 5 | Presigned URL hết hạn đúng | Tạo URL 60 giây, thử lại sau 2 phút | Lần hai bị từ chối |
| 6 | Không có access key dài hạn | `aws iam list-users`, rồi `aws iam list-access-keys --user-name <tên>` cho từng user | Rỗng (trừ ngoại lệ đã ghi lý do) |
| 7 | Có budget alert | Bảng điều khiển Budgets | Có ngưỡng 50/80/100% |
| 8 | Một task chết thì sao | Dừng tay một task trong ECS | ECS tạo task mới; ALB không gửi request vào task đã dừng |

### 12.7. Ghi chú cho ADR (khung)

```markdown
# ADR-000X: Hạ tầng staging cho M5

## Bối cảnh
Cần staging truy cập được từ Internet, tự cập nhật khi merge main. Ngân sách ≤ … USD/tháng.

## Quyết định
AWS ap-southeast-1. ECS Fargate (2 task, 2 AZ) sau ALB. RDS PostgreSQL db.t4g.micro một AZ.
App ở subnet private + NAT gateway (hoặc: public + SG chặt) vì …
Mọi quyền qua role; CI dùng OIDC, chỉ nhánh main. Hạ tầng mô tả bằng Terraform.

## Phương án đã cân nhắc
VM + Compose (rẻ, nhưng …). Cloud Run + Cloud SQL (…). Kubernetes (thừa ở M5, xem G6.05).

## Hệ quả
+ Giống production, học đúng VPC/IAM/LB
- Chi phí cố định khoảng … USD/tháng; DB một AZ nên AZ a sập thì staging sập (chấp nhận được)
```

---

## 13. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Database có IP công khai, SG mở 5432 cho `0.0.0.0/0` "cho tiện" | Bot quét liên tục; chỉ còn mật khẩu đứng giữa dữ liệu và kẻ tấn công | Subnet private, SG chỉ nhận từ SG `app`; truy cập qua Session Manager |
| Access key dài hạn trong biến môi trường, trong secret của CI | Key sống mãi, dễ lộ qua log, ảnh chụp, máy cá nhân | Role cho app; OIDC cho CI |
| `"Action": "*"` hoặc `"Resource": "*"` để "cho chạy được trước" | "Trước" thường thành "mãi mãi"; sự cố nhỏ thành mất tài khoản | Bắt đầu từ quyền tối thiểu; lỗi `AccessDenied` sẽ chỉ đúng action còn thiếu |
| Nhầm execution role với task role | Thêm quyền vào nhầm role, lỗi vẫn còn | Exec = ECS chuẩn bị task; task role = app khi chạy (mục 4.2) |
| Bucket công khai để khách tải vé | Đoán được key là tải được vé người khác | Bucket riêng tư + presigned URL ngắn hạn |
| Chỉ chạy một AZ cho production | Một AZ sập là sập cả hệ thống | ≥ 2 AZ cho app; Multi-AZ cho DB production |
| Không đặt budget alert | Hóa đơn bất ngờ chỉ được phát hiện cuối tháng | Đặt ngay ngày đầu; nhớ budget không tự tắt tài nguyên |
| Quên NAT gateway, IPv4 công khai, log không retention khi tính chi phí | Đó là các khoản cố định lớn nhất của một staging nhỏ | Pricing Calculator; đặt retention cho log |
| Đặt `-Xmx` cố định lớn hơn RAM của task | Container bị giết vì vượt giới hạn RAM | `-XX:MaxRAMPercentage=75` theo RAM của task |
| Gặp timeout thì tăng timeout | Timeout trong VPC thường là gói tin bị SG/route bỏ, chờ lâu hơn cũng không tới | Kiểm tra SG và route table trước (mục 6.5) |
| Tạo hạ tầng bằng cách bấm console rồi quên đã bấm gì | Không review, không dựng lại được | IaC ([G6.05](05-kubernetes-terraform.md)) |

---

## 14. Câu hỏi phỏng vấn thường gặp

<details>
<summary><b>Q1.</b> Subnet public và private khác nhau thế nào? Một instance trong subnet private làm sao gọi được API bên ngoài?</summary>

Khác nhau ở **route table**: subnet public có tuyến `0.0.0.0/0` tới Internet Gateway; subnet private thì không. Instance trong subnet private ra Internet qua **NAT gateway** đặt ở subnet public: cho kết nối khởi tạo từ trong ra và nhận phản hồi, nhưng không cho ai từ ngoài mở kết nối vào. Với dịch vụ của chính AWS (S3, DynamoDB) có thể dùng **VPC endpoint** để không phải đi qua NAT.

</details>

<details>
<summary><b>Q2.</b> Security group khác Network ACL thế nào?</summary>

| | Security group | Network ACL |
|---|---|---|
| Gắn vào | Network interface (instance, task, RDS) | Subnet |
| Trạng thái | **Stateful**: phản hồi tự được phép | **Stateless**: phải mở cả chiều về (dải cổng tạm thời) |
| Loại luật | Chỉ allow | Allow và deny, đánh số, xét theo thứ tự |
| Nguồn | Dải IP hoặc **SG khác** | Chỉ dải IP |

Thực tế: dùng SG là chính, NACL để chặn thô một dải IP ở mức subnet khi cần.

</details>

<details>
<summary><b>Q3.</b> Làm sao để ứng dụng chạy trên AWS truy cập S3 mà không cần lưu access key?</summary>

Gắn một **IAM role** vào nơi app chạy (task role với ECS, instance profile với EC2, IRSA hoặc EKS Pod Identity với EKS). Role có trust policy cho dịch vụ đó đóng vai, và permission policy quyền tối thiểu. AWS SDK tự tìm credential theo chuỗi mặc định, lấy **credential tạm thời** từ endpoint nội bộ, tự làm mới trước khi hết hạn. Code không chứa secret nào; credential có bị lộ cũng chỉ sống ngắn.

</details>

<details>
<summary><b>Q4.</b> Giải thích mô hình trách nhiệm chung. Cho ví dụ một sự cố thuộc trách nhiệm khách hàng.</summary>

Nhà cung cấp bảo mật **của** cloud (cơ sở vật chất, phần cứng, hypervisor, phần mềm của dịch vụ managed); khách hàng bảo mật **trong** cloud (cấu hình mạng, IAM, dữ liệu, mã, vá phần mềm trong image/VM). Ranh giới dịch theo loại dịch vụ: với EC2 khách vá OS; với RDS thì AWS vá. Ví dụ sự cố thuộc khách hàng: bucket S3 để công khai làm lộ dữ liệu, database có SG mở ra Internet, access key bị commit lên GitHub.

</details>

<details>
<summary><b>Q5.</b> Chi phí cloud của team tăng gấp đôi trong một tháng. Bạn điều tra thế nào?</summary>

1. Mở Cost Explorer, nhóm theo **dịch vụ**, rồi theo **tag** (`env`, `project`) và **region**, so với tháng trước để tìm khoản tăng.
2. Nghi phạm thường gặp: data transfer (ra Internet, giữa AZ, qua NAT), tài nguyên quên tắt ở region khác, log không có retention, snapshot/volume mồ côi, autoscaling không thu nhỏ lại.
3. Sửa tận gốc: bắt buộc tag, budget alert theo dịch vụ, retention cho log, IaC để mọi tài nguyên đều có chủ.

</details>

<details>
<summary><b>Q6.</b> Khi nào chọn Fargate/Cloud Run thay vì Kubernetes?</summary>

Khi số dịch vụ ít, team nhỏ, không có người chuyên vận hành cụm. Fargate/Cloud Run cho sẵn những thứ cốt lõi Kubernetes cung cấp (giữ đủ số bản, rolling deploy, tự scale) mà không phải vận hành control plane, nâng cấp phiên bản cụm, quản lý add-on. Chọn Kubernetes khi có nhiều dịch vụ, cần chạy giống nhau trên nhiều cloud, cần hệ sinh thái (operator, service mesh), và có người đủ sức vận hành. Với TicketHub: Fargate/Cloud Run cho M5; Kubernetes là bài học tùy chọn ở M9.

</details>

---

## 15. Ôn tập

### 15.1. Tóm tắt (đọc lại sau 1 ngày)

- IaaS → container service → managed → serverless: càng lên cao càng ít việc vặt, càng ít quyền tùy chỉnh. Bảo mật **trong** cloud luôn là việc của bạn.
- Region là vùng địa lý; AZ là đơn vị hỏng hóc. App chạy trên ≥ 2 AZ; Multi-AZ cho DB production.
- Subnet "public" chỉ vì route table có `0.0.0.0/0 → IGW`. DB và Redis luôn ở private.
- Security group: chỉ allow, stateful, nguồn có thể là SG khác → chuỗi tin cậy ALB → app → DB. Timeout = nghi SG/route; refused = không ai nghe.
- IAM: mặc định từ chối, deny tường minh luôn thắng. App và CI dùng **role** với credential tạm thời, không dùng access key.
- ALB: listener (TLS) → target group → health check → chỉ target khỏe nhận request. 503 = không có target nào được đăng ký.
- Chi phí: NAT, ALB, DB là khoản cố định lớn; budget alert + tag + retention log từ ngày đầu.

### 15.2. Flashcard (ôn sau 1 tuần, che cột phải)

| Hỏi | Đáp |
|---|---|
| Subnet `/24` trên AWS dùng được bao nhiêu địa chỉ? | 251 (256 trừ 5 địa chỉ AWS giữ lại) |
| Điều gì làm một subnet thành "public"? | Route table có tuyến `0.0.0.0/0` tới Internet Gateway |
| SG stateful nghĩa là gì? | Cho phép một kết nối vào thì phản hồi tự được ra |
| Execution role khác task role? | Exec: ECS kéo image, ghi log, đọc secret. Task role: quyền của app khi chạy |
| `"Version": "2012-10-17"` là gì? | Phiên bản ngôn ngữ policy, không phải ngày viết |
| Implicit deny là gì? | Không có Allow nào khớp thì mặc định từ chối |
| ALB trả 503 thường nghĩa là? | Target group không có target nào được đăng ký |
| Vì sao không để bucket vé công khai? | Đoán được key là tải được vé người khác; dùng presigned URL |
| Khoản chi phí cố định hay bị quên? | NAT gateway (giờ + GB), IPv4 công khai, log không retention |

### 15.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người bạn không học IT: **"Vì sao hacker ngoài Internet không kết nối thẳng được vào database của TicketHub, trong khi app TicketHub thì kết nối được?"** Nếu bạn dùng được hình ảnh "tòa nhà, tầng trệt có cửa ra đường, bảo vệ ở cửa từng phòng cầm danh sách", là bạn đã hiểu VPC, subnet và security group.

### 15.4. Luyện thêm

- AWS Skill Builder: khóa miễn phí "AWS Cloud Practitioner Essentials" (nền tảng khái niệm, có phần shared responsibility và VPC).
- Google Cloud Skills Boost: các lab về VPC và Cloud Run.
- Vẽ lại sơ đồ 9.1 trên giấy, không nhìn bài, rồi đối chiếu.

## Đọc thêm

- AWS Well-Architected Framework, đặc biệt hai trụ cột **Security** và **Cost Optimization** (docs.aws.amazon.com/wellarchitected).
- Amazon VPC User Guide: phần "How Amazon VPC works" và "Subnet CIDR blocks" (5 địa chỉ bị giữ lại).
- IAM User Guide: "Policy evaluation logic".
- Amazon ECS Developer Guide: "Task IAM role" và "Amazon ECS task execution IAM role".
- Elastic Load Balancing, Application Load Balancers: "Health checks for your target groups" và "Troubleshoot your Application Load Balancers" (ý nghĩa các mã 502/503/504).
- GitHub Docs: "Configuring OpenID Connect in Amazon Web Services".
- *Cloud FinOps* (J. R. Storment, Mike Fuller), O'Reilly.
