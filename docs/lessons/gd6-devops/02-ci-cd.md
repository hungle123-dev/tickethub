# G6.02 — CI/CD pipeline hoàn chỉnh

> Mức: 🟡 · Đọc trong: 35 phút · Học trước: G1.05, M5 · Roadmap: GĐ6 "CI/CD pipeline (GitHub Actions, GitLab CI, Jenkins)"

## Vì sao cần?

[G1.05](../gd1-cong-cu/05-ci.md) đã có **CI**: mỗi PR được build và test. Nhưng code nằm trong `main` chưa mang lại giá trị gì cho người dùng. **CD** đưa code từ `main` tới production **tự động, lặp lại được, an toàn**. Nhóm triển khai thủ công mỗi tháng một lần thì sợ deploy; nhóm deploy nhiều lần mỗi ngày thì mỗi lần deploy đều nhỏ và nhàm chán. Nhàm chán là tốt.

## 1. Continuous Delivery khác Continuous Deployment

| | Ý nghĩa |
|---|---|
| **Continuous Integration** | Mọi thay đổi được tích hợp vào `main` thường xuyên, mỗi lần đều build + test |
| **Continuous Delivery** | `main` **luôn ở trạng thái deploy được**; deploy production bằng **một nút bấm** (có người duyệt) |
| **Continuous Deployment** | Mọi commit qua hết kiểm tra thì **tự động** lên production, không cần người bấm |

## 2. Pipeline của TicketHub (mục tiêu M5)

```
PR ──► [Build & verify] ─► [Integration test] ─► [Security scan] ─► review ─► merge
                                                                              │
main ─► [Build & verify] ─► [Build image, tag sha] ─► [Push ghcr.io] ─────────┘
              │
              ▼
        [Deploy staging] ─► [Migration] ─► [Smoke test] ─► (duyệt) ─► [Deploy production] ─► [Smoke test]
```

Nguyên tắc **"build một lần, deploy nhiều nơi"**: image `tickethub:sha-abc123` được build **một lần**, chính image đó đi qua staging rồi production. Không build lại cho từng môi trường (build lại có thể ra thứ khác). Khác biệt giữa môi trường nằm ở **cấu hình** ([G6.03](03-moi-truong-12factor.md)).

## 3. GitHub Actions cho CD

```yaml
# .github/workflows/deliver.yml
name: Deliver
on:
  push:
    branches: [main]

permissions:
  contents: read
  packages: write

jobs:
  image:
    runs-on: ubuntu-latest
    outputs:
      tag: ${{ steps.meta.outputs.tag }}
    steps:
      - uses: actions/checkout@v4
      - id: meta
        run: echo "tag=ghcr.io/${{ github.repository }}:sha-${GITHUB_SHA::7}" >> "$GITHUB_OUTPUT"
      - uses: docker/login-action@v3
        with:
          registry: ghcr.io
          username: ${{ github.actor }}
          password: ${{ secrets.GITHUB_TOKEN }}
      - run: docker build -t "${{ steps.meta.outputs.tag }}" . && docker push "${{ steps.meta.outputs.tag }}"

  staging:
    needs: image
    runs-on: ubuntu-latest
    environment: staging
    steps:
      - run: ./deploy.sh staging "${{ needs.image.outputs.tag }}"
      - run: ./smoke-test.sh https://staging.tickethub.example

  production:
    needs: [image, staging]
    runs-on: ubuntu-latest
    environment: production          # environment có "required reviewers" → chờ người duyệt
    steps:
      - run: ./deploy.sh production "${{ needs.image.outputs.tag }}"
      - run: ./smoke-test.sh https://tickethub.example
```

- **Environments** của GitHub: mỗi môi trường có secret riêng, có thể bắt buộc người duyệt, giới hạn nhánh được deploy.
- `permissions` tối thiểu cho token ([G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md)).
- `deploy.sh` cụ thể ra sao tùy nơi chạy (VM, PaaS, Kubernetes) ([G6.04](04-cloud.md), [G6.05](05-kubernetes-terraform.md)).

## 4. Migration trong pipeline

Database thay đổi phải chạy **trước** hoặc **cùng** lúc deploy, và phải **tương thích ngược**: phiên bản cũ của app vẫn chạy được với schema mới trong lúc chuyển đổi. Kỹ thuật **expand → migrate → contract** ở [G4.08](../gd4-backend/08-migration.md).

## 5. Release và phiên bản

- **SemVer** + Conventional Commits ([G1.03](../gd1-cong-cu/03-branching-commit.md)) → công cụ như **release-please** tự đề xuất số phiên bản và viết CHANGELOG từ lịch sử commit.
- Tạo **git tag** `v1.2.0` và GitHub Release; image cũng được gắn tag `1.2.0`.

## 6. Chỉ số DORA

Bốn chỉ số đo hiệu quả giao hàng (nghiên cứu *Accelerate*):

| Chỉ số | Nhóm hàng đầu |
|---|---|
| **Deployment frequency** (tần suất deploy) | Nhiều lần mỗi ngày |
| **Lead time for changes** (commit → production) | < 1 ngày |
| **Change failure rate** (% deploy gây sự cố) | Thấp (0–15%) |
| **Time to restore service** (khôi phục sau sự cố) | < 1 giờ |

Điều đáng chú ý: tốc độ và độ ổn định **đi cùng nhau**, không đánh đổi. Deploy nhỏ, thường xuyên thì dễ tìm lỗi, dễ rollback.

## 7. Các công cụ khác

GitLab CI (`.gitlab-ci.yml`), Jenkins (tự host, linh hoạt, nhiều plugin, tốn công bảo trì), CircleCI, Azure Pipelines. Khái niệm giống nhau: trigger, job, step, artifact, secret, môi trường. Học kỹ một công cụ thì chuyển sang công cụ khác rất nhanh.

## Lỗi hay gặp

| Lỗi | Sửa |
|---|---|
| Build lại image cho từng môi trường | Build một lần, đẩy cùng image qua các môi trường |
| Deploy production bằng tay qua SSH | Pipeline, có lịch sử, có người duyệt |
| Không có smoke test sau deploy | Thêm kiểm tra tối thiểu: health + một luồng chính |
| Migration phá vỡ phiên bản cũ đang chạy | Expand/contract |
| Pipeline 40 phút | Chạy song song, cache dependency, đẩy test chậm sang job riêng |
| Token CI quyền quá rộng | `permissions` tối thiểu |

## Tóm tắt

- CI: tích hợp + kiểm tra; Continuous Delivery: luôn deploy được; Continuous Deployment: tự động lên production.
- Build image một lần, cấu hình khác nhau theo môi trường.
- Pipeline: build → image → staging → smoke → duyệt → production → smoke.
- DORA: tần suất, lead time, tỉ lệ lỗi, thời gian khôi phục.

## Bài tập

1. Vẽ pipeline hiện tại của TicketHub (`ci.yml`) và đánh dấu phần còn thiếu để thành CD.
2. Vì sao tag image bằng SHA commit tốt hơn `latest`?
3. Một deploy làm production lỗi. Nhờ pipeline trên, quy trình rollback nhanh nhất là gì?

<details>
<summary>Xem đáp án</summary>

1. Hiện có: checkout → JDK 25 → `./mvnw verify` cho PR và `main`. Thiếu: build/push image, môi trường staging/production, deploy, migration, smoke test, release.
2. SHA trỏ tới đúng một phiên bản code, không đổi theo thời gian → biết chính xác production đang chạy gì, so sánh được, rollback được. `latest` thay đổi mỗi lần push.
3. Chạy lại job deploy với **tag image của phiên bản trước** (không build lại). Nếu migration mới tương thích ngược (expand/contract) thì không cần rollback database. Sau đó `git revert` commit lỗi qua PR như bình thường.

</details>

## Đọc thêm

- *Continuous Delivery* (Humble & Farley)
- *Accelerate* (Forsgren, Humble, Kim); dora.dev
- docs.github.com: "Using environments for deployment"
