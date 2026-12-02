# G6.02 — CI/CD: từ `ci.yml` tới pipeline lint → test → image → scan → deploy

| | |
|---|---|
| **Mức** | 🟡 Cần ở mốc sau (M5) |
| **Thời lượng** | Đọc 75–90 phút · Luyện tập 1,5–2 giờ (chủ yếu trên giấy và đọc YAML) · Áp dụng M5: 2 buổi |
| **Cần biết trước** | [G1.05 CI với GitHub Actions](../gd1-cong-cu/05-ci.md) (**bắt buộc**: workflow, job, runner, check, ruleset) · [G6.01 Docker](01-docker.md) (image, tag, digest) · [G1.03 Branching và SemVer](../gd1-cong-cu/03-branching-commit.md) |
| **Dùng cho** | **M5** "mỗi lần merge vào `main` là TicketHub tự động lên staging" (chính) · M7 quét bảo mật · M9 rollback khi có sự cố |
| **Roadmap** | GĐ6 — CI/CD với GitHub Actions: lint → test → build → scan → deploy |

## Mục tiêu bài học

Học xong bài này, bạn **làm được**:

1. **Phân biệt** Continuous Integration, Continuous Delivery và Continuous Deployment bằng một câu hỏi duy nhất: "ai bấm nút lên production?".
2. **Thiết kế** pipeline cho TicketHub M5 (lint → test → build image → smoke test → scan → staging → production), giải thích vì sao các cổng xếp theo thứ tự đó.
3. **Đọc và viết từng khối** của workflow GitHub Actions mở rộng từ `ci.yml` thật: `needs`, `if`, `outputs`, `services`, `environment`, `concurrency`, `permissions` theo job.
4. **Giải thích** nguyên tắc "build một lần, promote nhiều nơi", và vì sao deploy theo **digest** chứ không theo tag.
5. **Cấu hình** environments, secrets và variables sao cho secret production chỉ lọt vào đúng job deploy production, sau khi có người duyệt.
6. **Phát hiện** các bẫy hay gặp: đổi tên check bắt buộc, job bị skip vẫn báo xanh, hủy giữa chừng một lần deploy, chèn secret thẳng vào script, rollback bằng cách build lại.

## Bản đồ bài học

```
 1. Bài toán: deploy tay ──► 2. CI / Delivery / Deployment ──► 3. ci.yml hiện tại thiếu gì
                                                                        │
 6. Bên trong: dữ liệu đi giữa job ◄── 5. Workflow M5 từng khối ◄── 4. Thiết kế pipeline
       │
       ▼
 7. Build một lần, promote theo digest ──► 8. Migration, rollback, phiên bản ──► 9. An toàn pipeline
                                                                                       │
 14. Ôn tập ◄── 13. Phỏng vấn ◄── 12. Sai lầm ◄── 11. Áp dụng M5 ◄── 10. Luyện tập ◄──┘
```

> 💬 **Về độ chắc chắn:** workflow trong bài đã được kiểm tra cú pháp YAML và cú pháp shell, tên input của các action (`docker/build-push-action@v7`, `docker/login-action@v4`, `docker/setup-buildx-action@v4`, `aquasecurity/trivy-action@v0.36.0`) đã đối chiếu với file `action.yml` của đúng phiên bản đó. Nhưng nó **chưa chạy** trên GitHub, vì TicketHub chưa tới M5 (chưa có Spring Boot, chưa có máy staging). Khi làm M5, lần chạy đầu tiên của bạn chính là bài kiểm tra cuối cùng.

---

## 1. Bài toán: đường từ `main` tới người dùng

### 1.1. Tình huống

M5, ba tuần trước buổi mở bán **Rock Night**. CI ([G1.05](../gd1-cong-cu/05-ci.md)) đang làm tốt việc của nó: mỗi PR đều chạy `./mvnw verify`, đỏ thì không merge được. Nhưng code đã merge vào `main` thì **chưa ai dùng được**. Để lên staging, quy trình hiện tại là:

1. Ở máy mình, `./mvnw package`, rồi `docker build -t tickethub .`
2. `docker save` ra file, `scp` lên máy staging, `docker load`, sửa tay biến môi trường, `docker run`.
3. Nhắn nhóm: "lên staging rồi nhé".

Thứ Sáu, bạn làm lại các bước trên cho **production**. Hai giờ sau, khách báo lỗi xác nhận booking. Điều tra thì thấy:

- Bạn build image production từ máy mình, lúc đó đang có **một file sửa dở chưa commit**. Staging chạy bản sạch; production thì không.
- Không ai biết chắc production đang chạy commit nào. `docker images` trên máy chủ chỉ ghi `tickethub:latest`.
- Muốn quay lại bản hôm qua thì phải build lại từ commit cũ, mà máy bạn đã cập nhật image nền `eclipse-temurin:25-jre` lên bản mới. "Bản hôm qua" build hôm nay **không còn là** bản hôm qua.

### 1.2. Vì sao cách tay hỏng

Không phải vì bạn cẩu thả. Quy trình tay hỏng vì ba lý do có hệ thống:

| Vấn đề | Hậu quả trong tình huống trên |
|---|---|
| **Không lặp lại được**: mỗi lần là một chuỗi thao tác khác nhau một chút | File sửa dở lọt vào production |
| **Không truy vết được**: không có bản ghi "ai deploy cái gì, lúc nào" | Không biết production chạy commit nào |
| **Build lại ở mỗi bước**: staging và production là hai lần build khác nhau | Thứ đã kiểm tra ở staging không phải thứ chạy ở production |

Và một hệ quả về tâm lý: deploy tay thì đáng sợ, nên người ta deploy **ít đi**, gom nhiều thay đổi vào một lần. Lần deploy càng to thì càng dễ hỏng, và khi hỏng càng khó tìm thủ phạm. Vòng luẩn quẩn.

### 1.3. Ví dụ đời thường: container hàng được kẹp chì

Hàng xuất khẩu được kiểm định ở kho, rồi container được **kẹp chì niêm phong** có số seri. Ở cảng đến, hải quan không mở ra kiểm lại từng món; họ chỉ đối chiếu **số kẹp chì**. Số khớp nghĩa là đúng cái container đã kiểm định, không ai tráo được.

Pipeline CD làm đúng như vậy:
- **Kiểm định ở kho** = build, test, quét bảo mật.
- **Kẹp chì có số** = image được đánh dấu bằng **digest** `sha256:...` (mã băm nội dung, [G6.01](01-docker.md)). Đổi một byte là digest khác.
- **Đối chiếu ở cảng** = staging và production chạy image **theo digest**, không bao giờ "đóng gói lại".

---

## 2. CI, Continuous Delivery, Continuous Deployment

### 2.1. Ba định nghĩa, một câu hỏi phân biệt

| | Nghĩa | "Ai bấm nút lên production?" | TicketHub |
|---|---|---|---|
| **Continuous Integration** (CI) | Mọi thay đổi được tích hợp vào nhánh chính thường xuyên, mỗi lần đều build và test tự động | Không liên quan tới production | Có từ INF-04 (M0) |
| **Continuous Delivery** | Nhánh chính **luôn ở trạng thái deploy được**; mỗi commit trên `main` tự đi tới staging, production chỉ cần **một người bấm duyệt** | Một người, bằng một cú bấm | **Mục tiêu M5** |
| **Continuous Deployment** | Như trên, nhưng qua hết các cổng là **tự động** lên production | Không ai cả | Tùy chọn sau M6, khi có giám sát tốt |

Chữ "CD" mơ hồ, có thể là Delivery hoặc Deployment. Khi đọc tài liệu hoặc nói chuyện, hỏi lại bằng câu ở cột giữa là rõ ngay.

Vì sao TicketHub dừng ở Continuous **Delivery** tại M5? Vì Continuous Deployment chỉ an toàn khi bạn **phát hiện lỗi production nhanh hơn người dùng** (metrics, alert: GĐ7, mốc M6) và có cách **giới hạn thiệt hại** (canary, feature flag: [G6.06](06-chien-luoc-deploy.md)). Chưa có hai thứ đó mà tự động lên production là đánh cược.

### 2.2. Từ vựng của pipeline

| Từ | Nghĩa | Trong GitHub Actions |
|---|---|---|
| **Pipeline** | Chuỗi các bước đưa một commit từ mã nguồn tới production | Một (hoặc vài) workflow |
| **Stage / cổng (gate)** | Một bước kiểm tra; không qua thì dừng | Một job; job sau khai báo `needs:` job trước |
| **Artifact** | Sản phẩm của build, thứ được đẩy đi qua các stage | Ở đây là **Docker image** trong registry |
| **Environment** | Một nơi chạy ứng dụng: staging, production | `environment:` của job, cấu hình trong Settings → Environments |
| **Promotion** | Đưa **cùng một artifact** từ environment này sang environment sau | Job deploy sau dùng lại digest của job build |

---

## 3. `ci.yml` hiện tại có gì, thiếu gì

[G1.05](../gd1-cong-cu/05-ci.md) đã đọc từng dòng `.github/workflows/ci.yml`. Tóm lại nó có một job `verify` (tên hiển thị `Build & verify (JDK 25)`): checkout, cài JDK 25 có cache Maven, chạy `./mvnw verify` (compile, test, JaCoCo, Spotless, Checkstyle), và luôn tải báo cáo lên làm artifact. Nó chạy cho mọi PR, mọi push lên `main`, và khi bấm tay.

| Khâu | Hiện có? | Ghi chú |
|---|---|---|
| Lint (format, checkstyle) | ✅ nằm trong `verify` | Phase `verify` của Maven chạy Spotless và Checkstyle |
| Test, coverage | ✅ | |
| Build artifact để deploy | ❌ | Jar M0 thậm chí chưa chạy độc lập được (chưa kèm thư viện) |
| Image Docker, registry | ❌ | Cần [G6.01](01-docker.md) |
| Quét bảo mật image | ❌ | |
| Môi trường staging, production | ❌ | |
| Deploy, smoke test sau deploy | ❌ | |
| Quyền ghi (đẩy image) | ❌ cố ý | `permissions: contents: read`, đúng cho M0 |

Hai ràng buộc từ G1.05 mà bản mở rộng **phải giữ**:

1. Ruleset `protect-main` yêu cầu check tên **đúng chuỗi** `Build & verify (JDK 25)`. Đổi `name:` của job là mọi PR kẹt.
2. Quyền mặc định của workflow là chỉ đọc. Job nào cần ghi thì xin thêm **cho riêng job đó**.

---

## 4. Thiết kế pipeline M5

### 4.1. Hình dạng

```
                         PR                              push lên main
                         │                                     │
            ┌────────────┴───────────┐            ┌────────────┴───────────┐
            ▼                        ▼            ▼                        ▼
       ┌─────────┐            ┌────────────┐  ┌─────────┐            ┌────────────┐
       │  lint   │            │  verify    │  │  lint   │            │  verify    │
       │ ~1 phút │            │ (test) ✱   │  └────┬────┘            └─────┬──────┘
       └─────────┘            └────────────┘       └──────────┬────────────┘
         dừng ở đây với PR                                    ▼
                                                     ┌──────────────────┐
                                                     │ image            │ build MỘT lần, push,
                                                     │ (build & push)   │ xuất ra DIGEST
                                                     └────────┬─────────┘
                                                   ┌──────────┴──────────┐
                                                   ▼                     ▼
                                            ┌────────────┐        ┌────────────┐
                                            │ smoke      │        │ scan       │
                                            │ chạy image │        │ Trivy      │
                                            └─────┬──────┘        └─────┬──────┘
                                                  └──────────┬──────────┘
                                                             ▼
                                                   ┌──────────────────┐
                                                   │ deploy-staging   │ environment: staging
                                                   │ + smoke staging  │
                                                   └────────┬─────────┘
                                                            ▼  ⏸ chờ người duyệt
                                                   ┌──────────────────┐
                                                   │ deploy-production│ environment: production
                                                   │ + smoke prod     │ CÙNG digest
                                                   └──────────────────┘
 ✱ = check bắt buộc của ruleset
```

### 4.2. Vì sao xếp như vậy

**Rẻ và nhanh đi trước, đắt và chậm đi sau.** Lint mất khoảng một phút và bắt được lỗi định dạng; không có lý do gì để build image 5 phút rồi mới phát hiện thiếu dấu cách. Nguyên tắc này gọi là **fail fast**: cổng nào hay hỏng nhất và rẻ nhất thì đặt sớm nhất.

**Song song khi không phụ thuộc nhau.** `lint` và `verify` không cần kết quả của nhau, nên chạy cùng lúc trên hai runner. `smoke` và `scan` cũng vậy: cả hai chỉ cần digest.

**PR dừng sau test.** PR là để **kiểm tra** thay đổi. Build và đẩy image cho mỗi PR sẽ làm đầy registry bằng hàng trăm image không bao giờ được deploy, và PR từ fork thì không có quyền đẩy (mục 9). Ta chỉ build image khi thay đổi **đã vào `main`**.

**Quét sau khi build image, không chỉ quét mã nguồn.** Image chứa Ubuntu, JRE, hàng trăm thư viện. Lỗ hổng trong gói `openssl` của Ubuntu không nằm trong `pom.xml`, chỉ quét image mới thấy. (Quét dependency của mã nguồn sớm hơn, ngay ở PR, là việc của [G8.05](../gd8-bao-mat/05-bao-mat-api-supply-chain.md); hai việc bổ sung cho nhau.)

**Staging trước production, cùng một digest.** Staging là "buổi tổng duyệt" với cấu hình gần production nhất ([G6.03](03-moi-truong-12factor.md)). Production chỉ chạy thứ đã qua tổng duyệt.

**Người duyệt đứng trước production.** Đây là ranh giới giữa Continuous Delivery và Continuous Deployment (mục 2.1).

### 4.3. Một chi tiết dễ bỏ sót: có nên cho `verify` chờ `lint`?

Cách "tự nhiên" là xếp hàng dọc: `verify` khai báo `needs: lint`. Hãy xem chuyện gì xảy ra khi lint đỏ:

```
lint ✗  →  verify bị SKIP (vì needs thất bại)
```

Theo tài liệu GitHub: **job bị skip báo trạng thái "Success", và không chặn PR merge kể cả khi nó là required check**. Check bắt buộc `Build & verify (JDK 25)` sẽ hiện xanh, trong khi chưa test gì cả, và `lint` lại không phải check bắt buộc. PR lỗi lọt vào `main`.

Vì vậy trong thiết kế trên, `lint` và `verify` chạy **song song, độc lập**. Thêm nữa, `verify` vẫn chạy Spotless và Checkstyle ở phase `verify` của Maven, nên lỗi định dạng vẫn làm check bắt buộc đỏ. Job `lint` riêng chỉ để **báo lỗi sớm hơn** (sau 1 phút thay vì đợi cả bộ test).

> 💬 **Nói thật:** ở quy mô TicketHub, `./mvnw verify` chỉ mất vài phút, nên job `lint` riêng tiết kiệm không nhiều và còn chạy trùng Spotless/Checkstyle. Ta vẫn tách để pipeline có đủ hình dạng của Roadmap (lint → test → build → scan → deploy) và để bạn gặp cái bẫy ở trên khi còn nhỏ. Dự án của bạn có thể gộp lại nếu thấy thừa.

> ✅ **Tự kiểm tra 4:** Một PR có lỗi format. Với thiết kế song song ở trên, những job nào chạy, kết quả mỗi job ra sao, PR có merge được không?
> <details><summary>Đáp án</summary>Chạy <code>lint</code> và <code>verify</code>. <code>lint</code> đỏ sau khoảng 1 phút. <code>verify</code> cũng đỏ, vì <code>spotless:check</code> gắn vào phase <code>verify</code>. Các job <code>image</code> trở đi không chạy vì điều kiện <code>if</code> chỉ đúng với push lên <code>main</code>. PR không merge được vì check bắt buộc <code>Build &amp; verify (JDK 25)</code> đỏ.</details>

---

## 5. Workflow M5, từng khối

Đây là `ci.yml` mở rộng. Đọc lướt một lượt cho có hình dung, rồi đi từng khối ở các mục con.

```yaml
# CI/CD cho TicketHub (M5)
# PR:          lint + test
# Push main:   lint + test → build & push image → smoke + scan → deploy staging → (duyệt) → production
name: CI

on:
  pull_request:
  push:
    branches: [main]
  workflow_dispatch:

permissions:
  contents: read

concurrency:
  group: ci-${{ github.ref }}
  # PR: hủy lần chạy cũ. main: KHÔNG hủy giữa chừng một lần deploy, chỉ xếp hàng.
  cancel-in-progress: ${{ github.ref != 'refs/heads/main' }}

jobs:
  lint:
    name: Lint (format + checkstyle)
    runs-on: ubuntu-latest
    timeout-minutes: 10
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: "25"
          cache: maven
      - name: Format & lint
        run: ./mvnw --batch-mode --no-transfer-progress spotless:check checkstyle:check

  verify:
    name: Build & verify (JDK 25)        # tên check bắt buộc trong ruleset, KHÔNG đổi
    runs-on: ubuntu-latest
    timeout-minutes: 15
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: "25"
          cache: maven
      - name: Verify (compile, test, coverage, format, lint)
        run: ./mvnw --batch-mode --no-transfer-progress verify
      - name: Upload test & coverage reports
        if: always()
        uses: actions/upload-artifact@v7
        with:
          name: reports
          path: |
            target/surefire-reports/
            target/site/jacoco/
            target/checkstyle-result.xml
          retention-days: 14
          if-no-files-found: ignore

  image:
    name: Build & push image
    needs: [lint, verify]
    if: github.event_name == 'push' && github.ref == 'refs/heads/main'
    runs-on: ubuntu-latest
    timeout-minutes: 20
    permissions:
      contents: read
      packages: write                    # để đẩy image lên ghcr.io
    outputs:
      image: ${{ steps.name.outputs.image }}
      digest: ${{ steps.build.outputs.digest }}
    steps:
      - uses: actions/checkout@v7

      - name: Image name (ghcr.io bắt buộc chữ thường)
        id: name
        run: echo "image=ghcr.io/${GITHUB_REPOSITORY,,}" >> "$GITHUB_OUTPUT"

      - uses: docker/setup-buildx-action@v4

      - uses: docker/login-action@v4
        with:
          registry: ghcr.io
          username: ${{ github.actor }}
          password: ${{ secrets.GITHUB_TOKEN }}

      - name: Build & push (MỘT lần duy nhất)
        id: build
        uses: docker/build-push-action@v7
        with:
          context: .
          push: true
          tags: ${{ steps.name.outputs.image }}:sha-${{ github.sha }}
          cache-from: type=gha
          cache-to: type=gha,mode=max

  smoke:
    name: Smoke test image
    needs: image
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: read
      packages: read
    services:                            # DB và Redis tạm, sống đúng bằng job này
      postgres:
        image: postgres:17-alpine
        env:
          POSTGRES_DB: tickethub
          POSTGRES_USER: tickethub
          POSTGRES_PASSWORD: ci-only
        ports: ["5432:5432"]
        options: >-
          --health-cmd "pg_isready -U tickethub"
          --health-interval 5s --health-timeout 3s --health-retries 10
      redis:
        image: redis:7-alpine
        ports: ["6379:6379"]
    env:
      IMAGE_REF: ${{ needs.image.outputs.image }}@${{ needs.image.outputs.digest }}
    steps:
      - uses: docker/login-action@v4
        with:
          registry: ghcr.io
          username: ${{ github.actor }}
          password: ${{ secrets.GITHUB_TOKEN }}
      - name: Chạy đúng image theo digest và gọi health
        run: |
          docker run -d --name app --network host \
            -e SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/tickethub \
            -e SPRING_DATASOURCE_USERNAME=tickethub \
            -e SPRING_DATASOURCE_PASSWORD=ci-only \
            -e SPRING_DATA_REDIS_HOST=localhost \
            "$IMAGE_REF"
          for i in $(seq 1 30); do
            if curl -fsS http://localhost:8080/actuator/health; then exit 0; fi
            sleep 2
          done
          docker logs app
          exit 1

  scan:
    name: Scan image (Trivy)
    needs: image
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: read
      packages: read
    steps:
      - name: Trivy
        uses: aquasecurity/trivy-action@v0.36.0
        with:
          image-ref: ${{ needs.image.outputs.image }}@${{ needs.image.outputs.digest }}
          severity: CRITICAL,HIGH
          ignore-unfixed: true
          exit-code: "1"
        env:
          TRIVY_USERNAME: ${{ github.actor }}
          TRIVY_PASSWORD: ${{ secrets.GITHUB_TOKEN }}

  deploy-staging:
    name: Deploy staging
    needs: [image, smoke, scan]
    runs-on: ubuntu-latest
    timeout-minutes: 15
    environment:
      name: staging
      url: https://staging.tickethub.example
    concurrency:
      group: deploy-staging
      cancel-in-progress: false
    env:
      IMAGE_REF: ${{ needs.image.outputs.image }}@${{ needs.image.outputs.digest }}
    steps:
      - name: Cấu hình SSH
        env:                             # secret đi qua env, không chèn thẳng vào script
          SSH_KEY: ${{ secrets.DEPLOY_SSH_KEY }}
          KNOWN_HOSTS: ${{ secrets.DEPLOY_KNOWN_HOSTS }}
        run: |
          install -m 700 -d ~/.ssh
          printf '%s\n' "$SSH_KEY" > ~/.ssh/id_ed25519
          chmod 600 ~/.ssh/id_ed25519
          printf '%s\n' "$KNOWN_HOSTS" > ~/.ssh/known_hosts
      - name: Kéo và chạy đúng image theo digest
        run: |
          ssh "deploy@${{ vars.DEPLOY_HOST }}" \
            "cd /opt/tickethub && TICKETHUB_IMAGE='$IMAGE_REF' docker compose pull app && TICKETHUB_IMAGE='$IMAGE_REF' docker compose up -d app"
      - name: Smoke test staging
        run: curl -fsS --retry 10 --retry-delay 6 --retry-all-errors https://staging.tickethub.example/actuator/health

  deploy-production:
    name: Deploy production
    needs: [image, deploy-staging]
    runs-on: ubuntu-latest
    timeout-minutes: 15
    environment:
      name: production                  # có required reviewers → dừng chờ người duyệt
      url: https://tickethub.example
    concurrency:
      group: deploy-production
      cancel-in-progress: false
    env:
      IMAGE_REF: ${{ needs.image.outputs.image }}@${{ needs.image.outputs.digest }}
    steps:
      - name: Cấu hình SSH
        env:                             # secret đi qua env, không chèn thẳng vào script
          SSH_KEY: ${{ secrets.DEPLOY_SSH_KEY }}
          KNOWN_HOSTS: ${{ secrets.DEPLOY_KNOWN_HOSTS }}
        run: |
          install -m 700 -d ~/.ssh
          printf '%s\n' "$SSH_KEY" > ~/.ssh/id_ed25519
          chmod 600 ~/.ssh/id_ed25519
          printf '%s\n' "$KNOWN_HOSTS" > ~/.ssh/known_hosts
      - name: Kéo và chạy CÙNG image đã qua staging
        run: |
          ssh "deploy@${{ vars.DEPLOY_HOST }}" \
            "cd /opt/tickethub && TICKETHUB_IMAGE='$IMAGE_REF' docker compose pull app && TICKETHUB_IMAGE='$IMAGE_REF' docker compose up -d app"
      - name: Smoke test production
        run: curl -fsS --retry 10 --retry-delay 6 --retry-all-errors https://tickethub.example/actuator/health
```

Các domain `*.tickethub.example` là tên giả (đuôi `.example` được dành riêng cho tài liệu). Khi làm thật, thay bằng địa chỉ của bạn, tốt nhất là đưa vào `vars`.

### 5.1. Đầu file: `concurrency` có điều kiện

Bản M0 có `cancel-in-progress: true`: push liên tục lên cùng một nhánh thì hủy lần chạy cũ. Đúng cho PR, vì chỉ commit mới nhất mới đáng kiểm tra.

Nhưng với `main` ở M5, lần chạy cũ có thể **đang deploy**. Hủy nó giữa chừng nghĩa là: máy staging đã kéo image mới nhưng chưa khởi động xong, hoặc production đang thay container. Vì vậy:

```yaml
cancel-in-progress: ${{ github.ref != 'refs/heads/main' }}
```

`cancel-in-progress` nhận được **biểu thức**: ra `true` với mọi nhánh khác `main`, `false` với `main`. Khi là `false`, lần chạy mới **chờ** lần cũ xong. Lưu ý hành vi mặc định của GitHub: trong một nhóm concurrency chỉ có **một** lần chạy được ở trạng thái chờ; nếu lần thứ ba tới, lần đang chờ bị hủy để nhường chỗ. Với deploy thì đó lại là điều ta muốn: image mới hơn thay thế image đang chờ.

### 5.2. `lint` và `verify`

`lint` gọi thẳng hai goal: `./mvnw spotless:check checkstyle:check`. Gọi được trực tiếp vì cấu hình của hai plugin trong `pom.xml` nằm ở cấp `<plugin><configuration>` (áp dụng cho mọi lần gọi), không chỉ trong một `<execution>`. Hai goal này đọc mã nguồn, không cần biên dịch, nên rất nhanh.

`verify` giữ **nguyên** như M0, kể cả dòng `name: Build & verify (JDK 25)`. Đó là hợp đồng với ruleset (G1.05, mục "Tên check là hợp đồng").

### 5.3. `image`: build một lần và xuất ra digest

```yaml
needs: [lint, verify]
if: github.event_name == 'push' && github.ref == 'refs/heads/main'
```

`needs` nghĩa là "chỉ chạy khi cả hai job kia **thành công**". `if` thu hẹp thêm: chỉ với push lên `main`. Với PR, điều kiện sai, job bị skip (và vì nó không phải check bắt buộc, skip không gây hại gì).

```yaml
permissions:
  contents: read
  packages: write
```

Khai báo `permissions` ở cấp job **thay thế hoàn toàn** khai báo cấp workflow cho job đó. Vì vậy phải ghi lại `contents: read` (để checkout), cộng `packages: write` (để đẩy lên GitHub Container Registry). Các job khác vẫn chỉ đọc.

```yaml
outputs:
  image: ${{ steps.name.outputs.image }}
  digest: ${{ steps.build.outputs.digest }}
```

**Đây là sợi dây nối cả pipeline.** Job `image` công bố hai giá trị; các job sau đọc bằng `needs.image.outputs.digest`. Cơ chế bên trong ở mục 6.

```bash
echo "image=ghcr.io/${GITHUB_REPOSITORY,,}" >> "$GITHUB_OUTPUT"
```

`GITHUB_REPOSITORY` có dạng `Owner/TicketHub`. Tên image trên registry **bắt buộc chữ thường**, nên dùng `${VAR,,}` của bash để hạ chữ thường. Ghi `key=value` vào file mà biến `$GITHUB_OUTPUT` trỏ tới là cách một step công bố output.

**`docker/setup-buildx-action`** tạo một builder BuildKit chạy trong container. Cần nó để dùng cache kiểu `gha` (builder mặc định của Docker trên runner không xuất được loại cache này).

**`docker/login-action`** đăng nhập `ghcr.io` bằng `GITHUB_TOKEN`: token tự động, sống đúng bằng lần chạy workflow, quyền đúng bằng khối `permissions`. Không cần tạo mật khẩu nào.

**`docker/build-push-action`**:
- `context: .` dùng thư mục đã checkout làm build context, nên `.dockerignore` được áp dụng như ở máy bạn. (Nếu bỏ `context`, action v7 mặc định build từ **Git context**, tức tự lấy mã từ GitHub theo commit, và README của action cảnh báo rằng mọi thay đổi file ở các step trước sẽ bị bỏ qua.)
- `push: true` đẩy lên registry ngay sau khi build.
- `tags: ...:sha-${{ github.sha }}` gắn tag bằng **SHA đầy đủ** của commit. Nhìn tag là biết image build từ commit nào.
- `cache-from: type=gha` / `cache-to: type=gha,mode=max`: lưu và đọc cache layer qua dịch vụ cache của GitHub Actions. Runner mới tinh mỗi lần ([G1.05](../gd1-cong-cu/05-ci.md)), không có cache này thì lần nào cũng tải lại toàn bộ dependency trong bước `go-offline` (khoảng 2 phút khi đo ở [G6.01](01-docker.md)). `mode=max` lưu cache của **mọi** layer, kể cả layer của giai đoạn build trong Dockerfile multi-stage; mặc định (`min`) chỉ lưu layer của image cuối, vô dụng với giai đoạn build.

Action trả về output `digest` (dạng `sha256:...`). Đó là "số kẹp chì".

### 5.4. `smoke`: chạy thử đúng image vừa đẩy

Test của `verify` chạy trên **mã nguồn**. Chúng không bắt được lỗi chỉ xuất hiện khi **đóng gói**: Dockerfile quên copy file, `ENTRYPOINT` sai, user `app` không đọc được thư mục, thiếu biến môi trường bắt buộc. **Smoke test** là kiểm tra tối thiểu "khởi động được và trả lời được" trên chính artifact sẽ deploy. (Tên gọi từ ngành điện tử: cắm điện thiết bị mới, không thấy khói bốc lên là qua bước đầu.)

```yaml
services:
  postgres:
    image: postgres:17-alpine
    ...
    ports: ["5432:5432"]
    options: >-
      --health-cmd "pg_isready -U tickethub"
      ...
```

`services:` bật các container phụ, sống đúng bằng job. Job chạy trực tiếp trên máy runner (không chạy trong container), nên `ports` ánh xạ cổng của service ra máy runner, và các step gọi được qua `localhost:5432`. `options` truyền cờ cho `docker create`; GitHub **đợi healthcheck báo khỏe** rồi mới chạy step đầu tiên, giống `depends_on: condition: service_healthy` của Compose.

```bash
docker run -d --name app --network host ... "$IMAGE_REF"
```

`--network host` cho container app dùng chung mạng của runner, nên bên trong app, `localhost:5432` chính là PostgreSQL vừa bật. (Ở [G6.01](01-docker.md) bạn học rằng `localhost` trong container là chính container; `--network host` là ngoại lệ có chủ đích: bỏ namespace mạng riêng.) Vòng lặp gọi `/actuator/health` tối đa 30 lần, cách 2 giây. Không lên thì in log container rồi `exit 1` để job đỏ, kèm manh mối.

Để ý `IMAGE_REF` là `ghcr.io/owner/tickethub@sha256:...`: job này **kéo về đúng image theo digest**, không build lại.

### 5.5. `scan`: quét lỗ hổng bằng Trivy

Trivy là công cụ mã nguồn mở quét image: đọc danh sách gói hệ điều hành (từ cơ sở dữ liệu gói của Ubuntu) và các jar Java bên trong, đối chiếu với cơ sở dữ liệu lỗ hổng công khai (CVE).

| Input | Nghĩa | Vì sao chọn vậy |
|---|---|---|
| `image-ref` | Image cần quét, theo digest | Quét đúng thứ sẽ deploy |
| `severity: CRITICAL,HIGH` | Chỉ tính hai mức cao nhất | Bắt đầu từ thứ quan trọng; quét cả `MEDIUM` sẽ ra rất nhiều cảnh báo mà nhóm nhỏ không xử lý kịp, và người ta sẽ quen lờ đi |
| `ignore-unfixed: true` | Bỏ qua lỗ hổng **chưa có bản vá** | Không có bản vá thì bạn không sửa được bằng cách nâng phiên bản; để chúng chặn pipeline chỉ làm kẹt mọi deploy |
| `exit-code: "1"` | Có phát hiện thì step thất bại | Biến máy quét thành **cổng chặn**, không chỉ là báo cáo |
| `TRIVY_USERNAME`/`TRIVY_PASSWORD` | Thông tin đăng nhập registry | Image trên ghcr.io của repo private cũng là private |

> 💬 **Nói thật về máy quét:** (1) Cơ sở dữ liệu CVE cập nhật hằng ngày, nên **cùng một image** hôm nay xanh, tuần sau có thể đỏ. Đó là đặc tính, không phải lỗi: image cũ đang chạy production cũng nên được quét lại định kỳ (việc của M7). (2) Sẽ có lúc máy quét báo một lỗ hổng không ảnh hưởng tới bạn (thư viện có lỗ hổng nhưng code không gọi tới hàm đó). Cách đúng là ghi ngoại lệ có lý do và ngày hết hạn vào file `.trivyignore`, không phải tắt cổng.

### 5.6. `deploy-staging`: environment, secret, variable

```yaml
environment:
  name: staging
  url: https://staging.tickethub.example
```

Gắn job vào **environment** `staging` (tạo trong Settings → Environments). Ba tác dụng:

1. **Secret và variable theo môi trường.** `secrets.DEPLOY_SSH_KEY` và `vars.DEPLOY_HOST` được đọc từ environment `staging`. Job `deploy-production` dùng **cùng tên** nhưng nhận giá trị của environment `production`. YAML của hai job giống nhau, khác nhau ở chỗ cấu hình nằm ngoài code (đúng tinh thần 12-Factor, [G6.03](03-moi-truong-12factor.md)).
2. **Luật bảo vệ.** Mỗi environment có thể đặt: **required reviewers** (job dừng chờ người được chỉ định duyệt), **wait timer** (chờ N phút), **deployment branches** (chỉ nhánh `main` mới được deploy vào đây). Secret của environment chỉ được đưa vào job **sau khi** qua hết các luật này. Lưu ý: với repo private, một số luật (như required reviewers) cần gói GitHub trả phí; repo public thì dùng được.
3. **Lịch sử deploy.** Trang repo hiện mục Deployments: commit nào đang ở staging, lúc nào, và đường link `url`.

```yaml
concurrency:
  group: deploy-staging
  cancel-in-progress: false
```

Concurrency **cấp job**, khác với cấp workflow ở 5.1: dù có hai lần chạy workflow khác nhau (ví dụ một lần từ push, một lần bấm tay), không bao giờ có hai job cùng deploy vào staging một lúc.

```yaml
- name: Cấu hình SSH
  env:
    SSH_KEY: ${{ secrets.DEPLOY_SSH_KEY }}
  run: |
    printf '%s\n' "$SSH_KEY" > ~/.ssh/id_ed25519
```

Secret đi vào script qua **biến môi trường**, không qua `${{ }}` chèn thẳng vào dòng lệnh. `${{ }}` được thay bằng văn bản **trước khi** shell chạy; nếu giá trị chứa dấu nháy hoặc ký tự đặc biệt, nó phá cú pháp script (và với dữ liệu do người ngoài kiểm soát, đó là lỗ hổng script injection, [G1.05](../gd1-cong-cu/05-ci.md)). Qua `env`, shell nhận nó như một chuỗi dữ liệu. GitHub vẫn tự che giá trị secret thành `***` trong log. `KNOWN_HOSTS` là dấu vân tay của máy chủ: có nó, `ssh` từ chối kết nối nếu ai đó giả mạo máy staging.

```bash
ssh "deploy@${{ vars.DEPLOY_HOST }}" \
  "cd /opt/tickethub && TICKETHUB_IMAGE='$IMAGE_REF' docker compose pull app && TICKETHUB_IMAGE='$IMAGE_REF' docker compose up -d app"
```

Ở M5, staging là **một VM** chạy Docker Compose (cách đơn giản nhất; cloud ở [G6.04](04-cloud.md), Kubernetes ở [G6.05](05-kubernetes-terraform.md)). Trên VM có sẵn `/opt/tickethub/compose.yaml`:

```yaml
# /opt/tickethub/compose.yaml trên máy staging (KHÔNG phải file compose.yaml của máy dev)
services:
  app:
    image: ${TICKETHUB_IMAGE:?TICKETHUB_IMAGE chưa được đặt}
    env_file: /opt/tickethub/app.env       # cấu hình và secret của staging, chỉ nằm trên máy này
    ports: ["8080:8080"]
    restart: unless-stopped
```

`${TICKETHUB_IMAGE:?...}` là cú pháp nội suy của Compose: thiếu biến thì **dừng ngay với thông báo lỗi**, thay vì chạy với tên image rỗng. `docker compose pull app` kéo image theo digest; `up -d app` thay container cũ bằng container mới. Máy staging cũng phải đăng nhập được `ghcr.io` để kéo image private (một lần, bằng token chỉ có quyền đọc package).

Cuối cùng, smoke test **trên staging thật**, qua đúng đường người dùng đi (DNS, HTTPS, reverse proxy). `curl --retry 10 --retry-delay 6 --retry-all-errors` thử lại tối đa 10 lần, cách 6 giây, với mọi loại lỗi (kể cả kết nối bị từ chối trong lúc app đang khởi động). `-f` làm `curl` trả mã lỗi khi HTTP 4xx/5xx.

### 5.7. `deploy-production`: dừng chờ người duyệt

Giống hệt staging, khác ba điểm: `needs` có `deploy-staging` (chỉ tới lượt khi staging đã qua smoke test), `environment: production` (có **required reviewers**), và các giá trị `vars`/`secrets` là của production.

Khi workflow tới job này, GitHub hiện nút **Review deployments**. Người duyệt xem staging, bấm **Approve**, job mới bắt đầu, và chỉ lúc đó secret production mới được đưa vào runner. Đây là cú bấm "một người, một nút" của Continuous Delivery.

> ✅ **Tự kiểm tra 5:** (a) Nếu bỏ dòng `contents: read` trong `permissions` của job `image` thì sao? (b) Job `scan` đỏ. Những job nào còn chạy?
> <details><summary>Đáp án</summary>(a) <code>permissions</code> cấp job thay thế hoàn toàn cấp workflow; các quyền không liệt kê thành "không có". Không có <code>contents: read</code> thì <code>actions/checkout</code> không đọc được repo (với repo private) và job hỏng ngay bước đầu. (b) <code>smoke</code> vẫn chạy (nó chỉ cần <code>image</code>). <code>deploy-staging</code> cần cả <code>smoke</code> và <code>scan</code> nên bị skip; <code>deploy-production</code> cần <code>deploy-staging</code> nên cũng bị skip. Image đã nằm trên registry nhưng không bao giờ được deploy.</details>

---

## 6. Bên trong: dữ liệu đi giữa các job thế nào

### 6.1. Mỗi job là một máy mới

Nhắc lại từ [G1.05](../gd1-cong-cu/05-ci.md): mỗi job chạy trên **một runner riêng, mới tinh**. Job `smoke` không thấy file nào của job `image`, không thấy image trong Docker của nó. Vậy chúng trao đổi bằng gì?

| Cách | Mang được gì | Dùng ở đâu trong pipeline |
|---|---|---|
| **Job outputs** | Chuỗi ngắn (tên, digest, cờ) | `image` → mọi job sau: tên image và digest |
| **Artifact** (`upload-artifact` / `download-artifact`) | File, thư mục | `verify` tải báo cáo test lên để người xem |
| **Registry bên ngoài** | Image | `image` đẩy lên ghcr.io; `smoke`, `scan`, máy staging kéo về |
| **Cache** (`actions/cache`, `type=gha`) | Thứ **tái tạo được** để tăng tốc | `~/.m2`, layer BuildKit |

Phân biệt cache với artifact (đã gặp ở G1.05) quan trọng ở đây: cache có thể **mất bất cứ lúc nào** mà pipeline vẫn đúng, chỉ chậm hơn. Image cần deploy thì không được "có thể mất", nên nó nằm ở registry.

### 6.2. Dòng thời gian của một lần merge

Giả sử PR #57 (SEAT-12) được squash merge vào `main`, tạo commit `9f2c1e7...`:

| Thời điểm | Sự kiện | Trạng thái quan trọng |
|---|---|---|
| 0:00 | Event `push` lên `main` | Workflow bắt đầu; nhóm concurrency `ci-refs/heads/main` |
| 0:00–1:10 | `lint` ✓ (song song) | |
| 0:00–4:30 | `verify` ✓ (song song) | Báo check `Build & verify (JDK 25)` |
| 4:30–7:00 | `image` ✓ | Output `digest = sha256:ab12...`; tag `sha-9f2c1e7...` trên ghcr.io |
| 7:00–8:30 | `smoke` ✓ và `scan` ✓ (song song) | Cả hai đọc `sha256:ab12...` |
| 8:30–10:00 | `deploy-staging` ✓ | Staging chạy `...@sha256:ab12...` |
| 10:00 | `deploy-production` **chờ duyệt** | Workflow ở trạng thái "Waiting" |
| 14:20 | Bạn bấm Approve | Secret production được cấp cho job |
| 14:20–15:40 | `deploy-production` ✓ | Production chạy `...@sha256:ab12...`, **cùng** digest |

(Các mốc thời gian là ví dụ để minh họa thứ tự, không phải số đo.)

---

## 7. Build một lần, promote theo digest

### 7.1. Build lại thì có gì khác được?

"Cùng commit thì build ra giống nhau" nghe hợp lý nhưng không đúng. Những thứ thay đổi giữa hai lần build cùng một commit:

| Nguồn khác biệt | Ví dụ ở TicketHub |
|---|---|
| Tag image nền bị dời | `eclipse-temurin:25-jre` hôm nay trỏ tới bản vá mới hơn hôm qua |
| Dependency không cố định | Phụ thuộc `-SNAPSHOT`, hoặc khoảng phiên bản `[1.0,2.0)` trong `pom.xml` |
| Kho gói hệ điều hành | `RUN apt-get install curl` ra phiên bản mới hơn |
| Môi trường build | Máy dev có file sửa dở (tình huống 1.1), runner có công cụ khác |
| Thời điểm | Dấu thời gian trong file, trong manifest |

Mỗi dòng trên đều có thể làm "bản đã test ở staging" khác "bản chạy ở production". Cách loại trừ triệt để cả bảng là **không build lại**: build một lần, mọi môi trường sau dùng **chính kết quả đó**.

### 7.2. Tag hay digest?

| | Tag `sha-9f2c1e7...` | Digest `sha256:ab12...` |
|---|---|---|
| Đọc được bằng mắt | Có, biết ngay commit | Không |
| Có thể bị ghi đè | **Có**: ai có quyền push đều đẩy được image khác với cùng tag | **Không**: là mã băm nội dung |
| Dùng để | Con người tra cứu, giao diện registry | **Máy deploy** |

Tag theo SHA đã tốt hơn `latest` rất nhiều. Nhưng tag vẫn là một con trỏ dời được. Deploy theo digest thì máy staging, máy production và máy quét bảo mật chắc chắn cùng nói về **một** image.

Nếu muốn con người nhìn registry là biết "image nào đang ở production", thêm một bước **gắn thêm tag** sau khi deploy production thành công, không build, không tải về:

```bash
docker buildx imagetools create \
  --tag ghcr.io/owner/tickethub:production \
  ghcr.io/owner/tickethub@sha256:ab12...
```

`imagetools create` tạo tag mới trỏ tới manifest **có sẵn** ngay trên registry. Tag `production` là để người đọc; máy vẫn deploy theo digest.

### 7.3. Nếu không dùng Docker thì sao?

Nguyên tắc không phụ thuộc Docker. Với một ứng dụng deploy bằng jar, "build một lần" nghĩa là: job build tải jar lên (artifact của workflow hoặc một kho như GitHub Packages, Nexus), các job deploy tải **đúng file đó** về, và kiểm tra mã băm SHA-256 của file. Docker chỉ làm việc này tiện hơn vì digest có sẵn.

---

## 8. Migration, rollback, phiên bản, đo lường

### 8.1. Migration cơ sở dữ liệu trong pipeline

Từ M3, TicketHub có migration (Flyway). Hai câu hỏi:

**Chạy lúc nào?** Cách đơn giản ở M5: để Spring Boot chạy Flyway **khi app khởi động** (mặc định khi có Flyway trong classpath). Container mới lên, áp migration, rồi mới nhận request. Cách chặt hơn (từ M8, khi chạy nhiều instance): một job riêng chạy migration như **tiến trình quản trị chạy một lần** (yếu tố XII của 12-Factor, [G6.03](03-moi-truong-12factor.md)) trước khi đổi phiên bản app.

**Có an toàn khi app cũ và app mới chạy cùng lúc không?** Trong lúc deploy (và khi rollback), có khoảng thời gian **app cũ chạy trên schema mới**. Mọi migration phải **tương thích ngược**, theo mẫu **expand → migrate → contract**: thêm cột mới (cũ vẫn chạy), chuyển dữ liệu, và chỉ xóa cột cũ ở một lần deploy **sau**. Chi tiết ở [G4.08](../gd4-backend/08-migration.md).

### 8.2. Rollback: chạy lại digest cũ, không build lại

Production lỗi sau deploy. Câu hỏi đầu tiên không phải "lỗi ở đâu" mà là "**làm sao để người dùng hết bị ảnh hưởng nhanh nhất**". Với pipeline trên, câu trả lời: deploy lại **digest của lần deploy tốt trước đó**. Không build lại (mục 7.1: build lại không ra bản cũ).

Cách làm gọn nhất là một workflow riêng chạy tay, nhận digest làm tham số (xem lời giải ở mục 11). Digest cũ tìm ở đâu? Trang Deployments của repo, log của job `image` lần trước, hoặc tag `production` trước khi bị dời (nếu bạn ghi lại).

Rollback chỉ an toàn khi migration tuân thủ expand/contract (8.1). Nếu phiên bản lỗi đã **xóa một cột** mà phiên bản cũ cần, quay lại image cũ cũng không cứu được. Sau khi đã ổn, sửa lỗi thật bằng một PR bình thường (thường là `git revert`), đi qua đủ pipeline. Chiến lược sâu hơn (blue-green, canary, roll forward) ở [G6.06](06-chien-luoc-deploy.md).

### 8.3. Phiên bản và release

Tag theo SHA là đủ để deploy. Cho **con người** (ghi chú phát hành, khách hàng, báo lỗi), dùng **Semantic Versioning** ([G1.03](../gd1-cong-cu/03-branching-commit.md)): `v1.4.0`. Vì TicketHub đã dùng Conventional Commits cho tiêu đề PR, các công cụ như release-please đọc lịch sử `main` để đề xuất số phiên bản tiếp theo (`feat` tăng MINOR, `fix` tăng PATCH, `!` tăng MAJOR) và viết CHANGELOG. Khi có release, gắn thêm tag `1.4.0` cho **cùng digest** (mục 7.2), không build lại.

### 8.4. Đo xem pipeline có tốt không: bốn chỉ số DORA

Nhóm nghiên cứu DORA (sách *Accelerate*) dùng bốn chỉ số để đo hiệu quả giao phần mềm:

| Chỉ số | Câu hỏi | Pipeline trên tác động thế nào |
|---|---|---|
| **Deployment frequency** | Bao lâu deploy production một lần? | Deploy là một cú bấm, nên có thể nhiều lần mỗi ngày |
| **Lead time for changes** | Từ commit tới production mất bao lâu? | Khoảng 15 phút cộng thời gian chờ duyệt |
| **Change failure rate** | Bao nhiêu phần trăm deploy gây sự cố? | Cổng smoke, scan, staging chặn lỗi trước production |
| **Time to restore service** | Sự cố thì bao lâu khôi phục? | Rollback theo digest, vài phút |

Phát hiện quan trọng của nghiên cứu này: các nhóm làm tốt thì tốt ở **cả bốn** chỉ số cùng lúc. Tốc độ và ổn định **không** đánh đổi nhau; deploy nhỏ và thường xuyên làm cả hai cùng tốt lên. Ở M5 bạn chưa cần đo; ghi lại để nhìn lại ở M9.

---

## 9. An toàn cho pipeline

Pipeline M5 cầm chìa khóa vào staging và production. Kẻ chiếm được pipeline là chiếm được production. Năm thói quen:

1. **Quyền tối thiểu theo job.** Mặc định `contents: read`; chỉ job `image` có `packages: write`. Job deploy không cần quyền ghi gì trên GitHub.
2. **Secret theo environment, không để ở cấp repo.** `DEPLOY_SSH_KEY` của production chỉ tồn tại trong environment `production`, chỉ vào runner sau khi có người duyệt, và chỉ khi chạy từ nhánh `main` (luật deployment branches).
3. **PR từ fork không có secret.** Với event `pull_request` từ fork, GitHub không đưa secret vào và token chỉ đọc. Thiết kế ở mục 4 vốn đã không làm gì cần secret với PR. Đừng chuyển sang `pull_request_target` để "có quyền" (G1.05 đã giải thích vì sao).
4. **Ghim action của bên thứ ba bằng SHA đầy đủ.** `aquasecurity/trivy-action@v0.36.0` là một tag, mà tag có thể bị dời (do chủ repo, hoặc do kẻ chiếm được tài khoản của họ). Action của bên thứ ba chạy **với secret của bạn trong cùng runner**. Ghim dạng `uses: aquasecurity/trivy-action@<sha-40-ký-tự> # v0.36.0` và để Dependabot mở PR khi có bản mới. Bài này dùng tag cho dễ đọc; khi làm thật ở M5, hãy ghim SHA cho các action không thuộc `actions/*`.
5. **Ưu tiên danh tính tạm thời hơn khóa dài hạn.** Khóa SSH trong secret sống mãi cho tới khi bạn thay. Khi deploy lên cloud ([G6.04](04-cloud.md)), dùng **OIDC**: workflow xin cloud một token ngắn hạn dựa trên danh tính "repo X, environment production", không lưu khóa nào ở GitHub.

---

## 10. Luyện tập

Phần lớn bài tập làm trên giấy với workflow ở mục 5. Đó là kỹ năng thật: người review PR sửa pipeline phải "chạy" được YAML trong đầu.

### Bài 1: job nào chạy?

Với mỗi sự kiện, liệt kê job nào **chạy**, job nào **bị skip**, và workflow có deploy không:

| # | Sự kiện |
|---|---|
| a | Mở PR từ nhánh `feat/SEAT-12-waitlist`, mọi thứ xanh |
| b | Merge PR đó vào `main`, mọi thứ xanh, chưa ai duyệt production |
| c | Push lên `main`, `scan` tìm thấy một lỗ hổng HIGH đã có bản vá |
| d | Bấm "Run workflow" (workflow_dispatch) trên nhánh `feat/SEAT-12-waitlist` |

### Bài 2: hai lần merge liên tiếp

Commit A được merge lúc 10:00, workflow của A đang ở `deploy-staging` thì commit B được merge lúc 10:05, rồi commit C lúc 10:06. Mô tả số phận của ba lần chạy. Nếu workflow vẫn để `cancel-in-progress: true` như M0 thì sao?

### Bài 3: bắt lỗi workflow

Tìm **ít nhất 6** vấn đề:

```yaml
name: CI
on: [push, pull_request]
permissions: write-all
jobs:
  verify:
    name: Build & verify (JDK 26)
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - run: ./mvnw verify
  deploy:
    needs: verify
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - run: docker build -t ghcr.io/owner/tickethub:latest .
      - run: docker push ghcr.io/owner/tickethub:latest
      - run: ssh deploy@prod.tickethub.example "docker pull ghcr.io/owner/tickethub:latest && docker compose up -d"
        env:
          KEY: ${{ secrets.PROD_SSH_KEY }}
      - run: echo "Deploying with key ${{ secrets.PROD_SSH_KEY }}"
```

### Bài 4: đọc lại YAML bằng công cụ

Nếu bạn cài được **actionlint** (công cụ mã nguồn mở kiểm tra workflow GitHub Actions: cú pháp, biểu thức `${{ }}`, chạy shellcheck trên các khối `run`), lưu workflow mục 5 ra file nháp và chạy `actionlint <file>`. Ghi lại cảnh báo nào nó đưa ra và vì sao. Không cài được thì bỏ qua bài này.

<details>
<summary>💡 Gợi ý</summary>

- Bài 1: đọc `if` của job `image` từng chữ; nhớ `needs` lan truyền skip theo chuỗi.
- Bài 2: có hai lớp concurrency: cấp workflow (5.1) và cấp job (5.6). Trong một nhóm chỉ có một lần chạy được **chờ**.
- Bài 3: đi qua các mục 4.3, 5.1, 5.3, 5.6, 7.2, 9.

</details>

<details>
<summary>🔑 Lời giải Bài 1–3</summary>

**Bài 1.**

| # | Chạy | Skip | Deploy? |
|---|---|---|---|
| a | `lint`, `verify` | `image` (vì `if` sai), kéo theo `smoke`, `scan`, `deploy-staging`, `deploy-production` | Không |
| b | `lint`, `verify`, `image`, `smoke`, `scan`, `deploy-staging` | Không có | Staging có. Production **đang chờ duyệt** (chưa chạy, chưa skip) |
| c | `lint`, `verify`, `image`, `smoke`, `scan` (đỏ) | `deploy-staging`, `deploy-production` | Không. Image đã lên registry nhưng không được deploy |
| d | `lint`, `verify` | `image` trở đi (event là `workflow_dispatch`, không phải `push`) | Không |

**Bài 2.** A, B, C cùng nhóm `ci-refs/heads/main`, `cancel-in-progress` là `false`. A tiếp tục chạy. B vào trạng thái chờ. Khi C tới, nhóm đã có một lần chạy đang chờ (B), nên **B bị hủy**, C thế chỗ. A xong thì C chạy. Kết quả: staging đi từ A thẳng lên C, bỏ qua B, mà vẫn đúng vì C chứa mọi thay đổi của B. (A đang dừng chờ duyệt production thì sao? A vẫn chiếm nhóm concurrency cấp workflow tới khi ai đó duyệt hoặc từ chối; nên quy ước duyệt hoặc từ chối nhanh.)

Với `cancel-in-progress: true`: B tới thì **A bị hủy giữa lúc deploy staging**, có thể để staging ở trạng thái nửa vời (đã kéo image, chưa khởi động xong, smoke test chưa chạy).

**Bài 3.**

| # | Vấn đề | Sửa |
|---|---|---|
| 1 | `permissions: write-all` cho mọi job | `contents: read` cấp workflow, xin thêm theo job |
| 2 | `name: Build & verify (JDK 26)` lệch tên check bắt buộc | Giữ đúng tên trong ruleset, hoặc sửa ruleset cùng lúc |
| 3 | Không cài JDK 25 (`setup-java`), không cache Maven | Thêm như `ci.yml` hiện tại |
| 4 | Job `deploy` chạy cả với `pull_request` | `if: github.event_name == 'push' && github.ref == 'refs/heads/main'` |
| 5 | Tag `latest`, deploy theo tag | Tag theo SHA, deploy theo digest |
| 6 | Không quét, không smoke test, không staging | Thêm các cổng ở mục 4 |
| 7 | Không có `environment` | Secret production ở cấp repo, không có người duyệt |
| 8 | `docker push` mà không đăng nhập registry, thiếu `packages: write` | `docker/login-action` + quyền theo job |
| 9 | `KEY` được đưa vào env nhưng `ssh` không dùng tới (không ghi ra file khóa, không có known_hosts) | Ghi khóa ra file, kiểm tra known_hosts (mục 5.6) |
| 10 | `echo` secret qua `${{ }}` | Không in secret; GitHub che `***` nhưng biến đổi chuỗi (base64, cắt chuỗi) có thể lọt |
| 11 | Không có `concurrency` cho deploy | Hai lần deploy chồng lên nhau |

</details>

---

## 11. Áp dụng vào TicketHub (M5)

Đầu ra GĐ6 trong [SWE Roadmap](../../SWE-Roadmap.md): **"mỗi lần merge vào `main` là TicketHub tự động lên staging"**. Mốc M5: "Docker hóa, CI/CD, deploy staging lên cloud", sản phẩm "workflow CI, môi trường staging". Phần này đi qua các **quyết định**; bạn tự viết workflow.

### 11.1. Quyết định 1: một workflow hay nhiều workflow?

| Phương án | Ưu | Nhược |
|---|---|---|
| **Một `ci.yml` mở rộng** (mục 5) | Một chỗ nhìn toàn cảnh; `needs` nối thẳng từ test tới deploy; digest truyền qua job outputs | File dài |
| `ci.yml` + `deliver.yml` kích hoạt bởi `workflow_run` khi CI xong | Tách trách nhiệm | Truyền digest giữa hai workflow phức tạp hơn; khó theo dõi trên giao diện |

Chọn **một workflow** ở M5. Tách ra khi file trở nên khó review.

### 11.2. Quyết định 2: staging chạy ở đâu?

Một VM nhỏ trên cloud, có Docker và Compose, deploy qua SSH (mục 5.6). Đơn giản, rẻ, dùng lại đúng kiến thức [G6.01](01-docker.md). Phương án khác (PaaS chạy container, Kubernetes) để [G6.04](04-cloud.md) và [G6.05](05-kubernetes-terraform.md) cân nhắc. Ghi lựa chọn vào ADR.

### 11.3. Quyết định 3: cấu hình GitHub cần tạo

| Ở đâu | Tên | Loại | Ghi chú |
|---|---|---|---|
| Environment `staging` | `DEPLOY_HOST` | variable | Địa chỉ VM staging |
| Environment `staging` | `DEPLOY_SSH_KEY`, `DEPLOY_KNOWN_HOSTS` | secret | Khóa riêng cho staging |
| Environment `production` | cùng ba tên trên | variable/secret | Giá trị của production |
| Environment `production` | Required reviewers | luật | Bạn (hoặc người được chỉ định) |
| Cả hai environment | Deployment branches: `main` | luật | Nhánh khác không deploy được |
| Ruleset `protect-main` | `Build & verify (JDK 25)` | check bắt buộc | **Không đổi** |

Cấu hình của **ứng dụng** (URL DB, mật khẩu DB, TTL giữ ghế) **không** nằm ở GitHub mà nằm trên máy chạy (`app.env`) hoặc secret manager. GitHub chỉ giữ thứ **pipeline** cần để deploy. Ranh giới này giải thích ở [G6.03](03-moi-truong-12factor.md).

### 11.4. Quyết định 4: Definition of Done cho pipeline M5

| # | Kiểm tra | Cách thử |
|---|---|---|
| 1 | PR không build image, không deploy | Mở PR thử, xem danh sách job |
| 2 | Merge vào `main` thì staging chạy đúng digest mới | So `docker inspect` trên VM với output `digest` của job `image` |
| 3 | Image lỗi khởi động không lên staging | PR cố ý xóa một biến bắt buộc, merge vào nhánh thử, thấy `smoke` đỏ |
| 4 | Lỗ hổng HIGH chặn deploy | Tạm hạ image nền xuống một bản cũ có lỗ hổng đã biết trên nhánh thử |
| 5 | Production chờ duyệt | Thấy trạng thái "Waiting", nút Review deployments |
| 6 | Rollback được trong 5 phút | Chạy workflow rollback với digest trước đó |
| 7 | Không có secret trong log | Đọc log các job deploy |

### 11.5. Quyết định 5: test case cho pipeline là gì?

Pipeline cũng là code, nhưng khó viết unit test. Thay vào đó: (1) kiểm tra tĩnh bằng actionlint ở PR sửa workflow; (2) bảng DoD ở trên, chạy lại mỗi khi sửa pipeline; (3) giữ các script dài (deploy, smoke) trong file `scripts/*.sh` có thể chạy thử ở máy, thay vì nhét hết vào YAML.

### 11.6. Ghi chú cho PR

```markdown
### CI/CD M5
- ci.yml: thêm lint (song song với verify), image (build & push 1 lần, output digest),
  smoke (chạy image với Postgres/Redis tạm), scan (Trivy, CRITICAL/HIGH, bỏ qua lỗ hổng chưa có bản vá),
  deploy-staging, deploy-production (environment có required reviewers).
- Giữ nguyên tên check "Build & verify (JDK 25)" (ruleset protect-main).
- concurrency: PR hủy lần cũ; main xếp hàng, không hủy giữa lúc deploy.
- Deploy theo digest; không build lại giữa staging và production.
- Đã kiểm tra: DoD 1–7.
- Đã cân nhắc: tách deliver.yml (workflow_run) → chưa cần.
```

### 11.7. Lời giải tham khảo: workflow rollback

Chỉ mở khi đã tự viết.

<details>
<summary>🔑 <code>.github/workflows/rollback.yml</code></summary>

```yaml
name: Rollback

on:
  workflow_dispatch:
    inputs:
      environment:
        description: "staging hoặc production"
        required: true
        type: choice
        options: [staging, production]
      digest:
        description: "Digest cần chạy lại, dạng sha256:..."
        required: true
        type: string

permissions:
  contents: read

jobs:
  rollback:
    runs-on: ubuntu-latest
    timeout-minutes: 10
    environment: ${{ inputs.environment }}     # vẫn qua luật bảo vệ của environment
    concurrency:
      group: deploy-${{ inputs.environment }}  # cùng nhóm với job deploy thường
      cancel-in-progress: false
    env:
      DIGEST: ${{ inputs.digest }}             # input đi qua env, không chèn vào script
    steps:
      - name: Kiểm tra định dạng digest
        run: |
          [[ "$DIGEST" =~ ^sha256:[0-9a-f]{64}$ ]] || { echo "Digest sai định dạng: $DIGEST"; exit 1; }
          echo "IMAGE_REF=ghcr.io/${GITHUB_REPOSITORY,,}@$DIGEST" >> "$GITHUB_ENV"
      - name: Cấu hình SSH
        env:
          SSH_KEY: ${{ secrets.DEPLOY_SSH_KEY }}
          KNOWN_HOSTS: ${{ secrets.DEPLOY_KNOWN_HOSTS }}
        run: |
          install -m 700 -d ~/.ssh
          printf '%s\n' "$SSH_KEY" > ~/.ssh/id_ed25519
          chmod 600 ~/.ssh/id_ed25519
          printf '%s\n' "$KNOWN_HOSTS" > ~/.ssh/known_hosts
      - name: Chạy lại digest cũ
        run: |
          ssh "deploy@${{ vars.DEPLOY_HOST }}" \
            "cd /opt/tickethub && TICKETHUB_IMAGE='$IMAGE_REF' docker compose pull app && TICKETHUB_IMAGE='$IMAGE_REF' docker compose up -d app"
```

Ba điểm đáng chú ý:
- **Cùng nhóm concurrency** với job deploy thường, nên rollback không chạy chồng lên một lần deploy đang dở.
- **Kiểm tra định dạng digest** trước khi dùng. Input do người gõ tay, và giá trị đó sẽ được đưa vào một lệnh chạy trên máy chủ qua SSH. Chỉ chấp nhận đúng `sha256:` cộng 64 ký tự hex thì không thể chèn lệnh nào.
- **Ghi vào `$GITHUB_ENV`** để các step sau có biến `IMAGE_REF`, tương tự `$GITHUB_OUTPUT` nhưng cho biến môi trường trong cùng job.

</details>

---

## 12. Sai lầm hay gặp

| Sai lầm | Vì sao sai | Cách đúng |
|---|---|---|
| Build lại image cho từng môi trường | Bản ở production không phải bản đã kiểm tra (mục 7.1) | Build một lần, promote theo digest |
| Deploy theo tag `latest` (hoặc bất kỳ tag nào) | Tag dời được; không biết chắc đang chạy gì | Deploy theo digest; tag chỉ để người đọc |
| Đổi `name:` của job bắt buộc | PR kẹt "Expected — Waiting for status" | Giữ tên, hoặc sửa ruleset cùng lúc |
| Cho job bắt buộc `needs` một job không bắt buộc | Job bị skip báo Success, PR lỗi lọt qua (mục 4.3) | Chạy song song, hoặc đưa cả hai vào ruleset |
| `cancel-in-progress: true` trên `main` khi có deploy | Hủy deploy giữa chừng | Biểu thức theo nhánh; concurrency cấp job cho deploy |
| Secret ở cấp repo dùng cho production | Mọi workflow, mọi job đều đọc được | Secret theo environment, có người duyệt, giới hạn nhánh |
| Chèn `${{ secrets.X }}` thẳng vào `run` | Ký tự đặc biệt phá script; dễ lộ | Đưa qua `env:` |
| `permissions` cấp job quên `contents: read` | Khối cấp job thay thế hoàn toàn cấp workflow | Liệt kê đủ quyền job cần |
| Máy quét chỉ báo cáo, không chặn | Không ai đọc báo cáo | `exit-code: "1"` với mức nghiêm trọng phù hợp |
| Tắt máy quét khi nó đỏ | Mất cổng an ninh | `.trivyignore` có lý do và ngày hết hạn |
| Không smoke test sau deploy | "Deploy xanh" nhưng app không trả lời | Gọi health endpoint qua đúng đường người dùng đi |
| Rollback bằng cách build lại commit cũ | Không ra đúng bản cũ | Deploy lại digest cũ |
| Migration xóa cột cùng lần deploy dùng cột mới | Không rollback được | Expand → migrate → contract |
| Dùng action bên thứ ba theo tag | Tag bị dời là mã lạ chạy cùng secret của bạn | Ghim SHA, Dependabot cập nhật |

---

## 13. Câu hỏi phỏng vấn

<details>
<summary><b>Q1.</b> Continuous Delivery khác Continuous Deployment thế nào? Khi nào bạn chọn cái nào?</summary>

Cả hai đều có pipeline tự động đưa mọi commit trên nhánh chính tới trạng thái sẵn sàng deploy. Delivery dừng trước production chờ một quyết định của con người (một cú bấm); Deployment tự động lên production khi qua hết các cổng. Chọn Deployment khi có đủ lưới an toàn: test tự động đáng tin, giám sát và alert phát hiện lỗi nhanh, cơ chế giới hạn thiệt hại (canary, feature flag), rollback tự động hoặc rất nhanh. Thiếu những thứ đó thì Delivery an toàn hơn. Ràng buộc nghiệp vụ (cửa sổ deploy, phê duyệt theo quy định) cũng có thể buộc phải dùng Delivery.

</details>

<details>
<summary><b>Q2.</b> "Build once, deploy many" là gì, vì sao quan trọng?</summary>

Artifact (image, jar) chỉ được build một lần ở đầu pipeline; mọi môi trường sau dùng chính artifact đó, chỉ khác cấu hình. Build lại ở mỗi môi trường có thể ra kết quả khác: image nền bị cập nhật, dependency không cố định, môi trường build khác, nên thứ đã kiểm tra ở staging không phải thứ chạy production. Với container, dùng digest để đảm bảo cùng một image ở mọi nơi; tag chỉ để con người đọc. Nó cũng làm rollback đơn giản: chạy lại digest cũ.

</details>

<details>
<summary><b>Q3.</b> Bạn bảo vệ secret deploy production trong GitHub Actions thế nào?</summary>

Đặt secret trong environment `production` chứ không ở cấp repo; environment có required reviewers và chỉ cho phép nhánh `main`. Secret chỉ được đưa vào job tham chiếu environment đó, sau khi được duyệt. Token `GITHUB_TOKEN` có quyền tối thiểu theo từng job. Không chạy workflow có secret cho PR từ fork; không dùng `pull_request_target` với code chưa tin cậy. Đưa secret vào script qua `env`, không in ra log. Ghim action bên thứ ba bằng SHA. Tốt nhất là tránh khóa dài hạn: dùng OIDC để xin token ngắn hạn từ cloud.

</details>

<details>
<summary><b>Q4.</b> Pipeline của bạn chạy 40 phút. Bạn rút ngắn thế nào?</summary>

Đo trước: job nào, step nào chiếm thời gian (giao diện Actions có thời gian từng step). Rồi: chạy song song các job không phụ thuộc nhau; cache dependency (Maven) và cache layer Docker (`type=gha`, `mode=max`); sắp xếp Dockerfile để không tải lại dependency; tách test chậm (integration, E2E) sang job riêng chạy song song hoặc chia nhỏ (sharding); fail fast: lint và unit test trước; không chạy test hai lần (ví dụ trong `docker build`); chỉ chạy những gì cần cho PR, phần nặng để cho `main` hoặc chạy theo lịch. Cuối cùng xem runner: runner lớn hơn đôi khi rẻ hơn thời gian của kỹ sư.

</details>

<details>
<summary><b>Q5.</b> Deploy vừa làm production lỗi. Bạn làm gì, theo thứ tự nào?</summary>

Ưu tiên khôi phục dịch vụ trước, tìm nguyên nhân sau. (1) Xác nhận phạm vi ảnh hưởng qua giám sát. (2) Nếu có feature flag cho thay đổi đó, tắt flag. Nếu không, rollback: deploy lại digest của lần deploy tốt gần nhất; không build lại. Điều kiện để rollback an toàn là migration tương thích ngược (expand/contract). (3) Xác nhận đã khôi phục bằng smoke test và metrics. (4) Sửa lỗi bằng PR bình thường (thường là revert), đi qua đủ pipeline. (5) Viết postmortem không đổ lỗi: vì sao các cổng của pipeline không bắt được lỗi này, và thêm cổng nào.

</details>

---

## 14. Ôn tập

### 14.1. Tóm tắt (đọc lại sau 1 ngày)

- CI = tích hợp và kiểm tra mỗi thay đổi. Continuous **Delivery** = `main` luôn deploy được, production cần một cú bấm. Continuous **Deployment** = không ai bấm.
- Pipeline M5: lint ∥ verify → image (build & push **một lần**, output **digest**) → smoke ∥ scan → staging → ⏸ duyệt → production.
- Rẻ và hay hỏng đi trước (fail fast); không phụ thuộc thì chạy song song; PR dừng sau test.
- Job bị skip báo **Success** cho required check: đừng để check bắt buộc `needs` một job không bắt buộc.
- Dữ liệu giữa các job: **outputs** cho chuỗi ngắn, **artifact** cho file, **registry** cho image, **cache** cho thứ tái tạo được.
- **Environment** giữ secret và variable riêng, có người duyệt, giới hạn nhánh; secret chỉ vào job sau khi qua luật.
- Deploy và rollback **theo digest**, không build lại; migration phải expand/contract để rollback được.
- An toàn: quyền tối thiểu theo job, secret qua `env`, ghim action bên thứ ba bằng SHA, OIDC thay khóa dài hạn.

### 14.2. Flashcard (che cột phải)

| Hỏi | Đáp |
|---|---|
| Câu hỏi phân biệt Delivery và Deployment? | Ai bấm nút lên production |
| Vì sao deploy theo digest chứ không theo tag? | Tag dời được, digest là mã băm nội dung cố định |
| Job bị skip báo trạng thái gì với required check? | Success, không chặn merge |
| `permissions` cấp job có cộng thêm vào cấp workflow không? | Không, thay thế hoàn toàn |
| Hai job trao đổi digest bằng gì? | `outputs` của job + `needs.<job>.outputs.<tên>` |
| `cache-to: type=gha,mode=max` để làm gì? | Lưu cache mọi layer, kể cả giai đoạn build của multi-stage |
| Secret của environment vào job lúc nào? | Sau khi qua luật bảo vệ (duyệt, nhánh, wait timer) |
| `ignore-unfixed: true` trong Trivy? | Bỏ qua lỗ hổng chưa có bản vá |
| Rollback đúng cách? | Deploy lại digest tốt trước đó |
| Bốn chỉ số DORA? | Tần suất deploy, lead time, tỉ lệ deploy lỗi, thời gian khôi phục |

### 14.3. Tự giải thích (Feynman, sau 1 tháng)

Không nhìn bài, giải thích cho một người không làm phần mềm: **"Làm sao chắc chắn thứ chạy cho khách hàng chính là thứ đã được kiểm tra?"** Nếu bạn kể được chuyện container kẹp chì và vì sao "đóng gói lại" ở cảng đến là phá hết công kiểm định, bạn đã hiểu "build một lần, promote theo digest".

## Đọc thêm

- Tài liệu GitHub Actions: "Workflow syntax" (`jobs.<id>.needs`, `outputs`, `concurrency`, `permissions`, `services`), "Managing environments for deployment", "Using secrets in GitHub Actions", "Security hardening for GitHub Actions".
- README của `docker/build-push-action` (mục Git context, Path context) và tài liệu Docker "Cache management with GitHub Actions".
- README của `aquasecurity/trivy-action`: các input, `.trivyignore`, quét registry private.
- *Continuous Delivery* (Jez Humble, David Farley): sách gốc của các khái niệm deployment pipeline, "build your binaries only once".
- *Accelerate* (Nicole Forsgren, Jez Humble, Gene Kim) và dora.dev: bốn chỉ số DORA.
