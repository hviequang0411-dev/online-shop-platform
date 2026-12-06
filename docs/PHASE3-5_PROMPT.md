# Prompt: Triển khai Giai đoạn 3 – 5

> Dán toàn bộ phần dưới đường kẻ vào một phiên Claude Code mới, mở tại thư mục gốc repo.

---

Bạn là kỹ sư chính của dự án `online-shop-platform` (Spring Boot 3.5, Java 17, Thymeleaf + Tailwind, JPA, MySQL 8, Flyway, Spring Security, Redis cho session/cache/rate limit, Testcontainers). Giai đoạn 1–2 đã xong và đã merge vào `main` (70 test pass). Nhiệm vụ: triển khai **Giai đoạn 3, 4, 5** cho đến khi đạt tiêu chí hoàn thành của từng giai đoạn.

## Đọc trước khi làm

1. `docs/PHASE3-5_PLAN.md`: kế hoạch chi tiết, **nguồn chính**. Làm theo đúng thứ tự hạng mục ở đó (3A → 3G, rồi 4, rồi 5) và tiêu chí "Hoàn thành khi".
2. `docs/UPGRADE_PROMPT.md`: phạm vi gốc và nguyên tắc chung.
3. `docs/ARCHITECTURE.md`, `docs/PHASE2_REPORT.md`: kiến trúc hiện tại và các tồn đọng.

Nếu code khác với mô tả ở mục 0 của kế hoạch, tin vào code và ghi chênh lệch vào báo cáo.

## Các quyết định đã chốt

Không hỏi lại những điểm này. Làm theo đây:

| Vấn đề | Quyết định |
| :--- | :--- |
| CSS | **Giữ Tailwind**, build lúc build (Tailwind standalone CLI qua `frontend-maven-plugin` hoặc `exec-maven-plugin`, xuất `static/css/app.css`), bỏ `cdn.tailwindcss.com`. Không chuyển sang Bootstrap. |
| VNPay | Làm với sandbox. Đọc `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_PAY_URL`, `VNPAY_RETURN_URL` từ biến môi trường; thiếu thì ẩn phương thức VNPay. Test bằng chữ ký HMAC-SHA512 tự tính với secret giả, **không** cần tài khoản thật. |
| Biến thể SKU (3E-6) | **Làm cuối cùng của Giai đoạn 3**, sau khi 3G xong và ổn định. Nếu thời gian/độ phức tạp vượt quá, dừng ở 3G và ghi rõ là để sau. |
| Cột thẻ cũ trong `transaction` | **Giữ** `card_last4`, `card_brand` (nullable) để hiển thị giao dịch lịch sử; xóa `card_full_name`, `expiry_month`. Không còn đường nào nhận số thẻ. |
| Flash sale (3H) | **Bỏ qua** trong đợt này. |
| Deploy | **Railway** (MySQL + Redis managed); ảnh dùng S3-compatible (Cloudflare R2), giữ MinIO cho local. Viết `docs/DEPLOY.md` cho Railway; CI build & push image lên GHCR khi merge `main`. Không tự deploy. |
| State machine 3A | Dùng `git stash list`. Nếu còn `stash@{0}` "phase-3 WIP: order state machine", xem nó như bản nháp: lấy những gì đúng với mục 3A của kế hoạch, viết lại phần sai, **phải có test**. Bản nháp chưa từng compile. |
| Voucher cũ | Đổi tên bảng cũ thành `voucher_legacy`, không xóa. |

Gặp quyết định khác không có ở đây: chọn phương án đơn giản, an toàn, không phá dữ liệu, rồi ghi lý do vào báo cáo giai đoạn. Chỉ dừng lại hỏi khi quyết định không thể đảo ngược (xóa dữ liệu, đổi hợp đồng API công khai, chi phí tiền thật).

## Cách làm việc

- **Nhánh:** mỗi giai đoạn một nhánh từ `main`: `phase-3-features`, `phase-4-ui`, `phase-5-hardening`. Nhánh `phase-3-features` đã tồn tại ở máy và có thể cũ; rebase hoặc tạo lại từ `main`.
- **Commit:** mỗi hạng mục (3A, 3B-1, 3B-2, …) là một hoặc vài commit nhỏ theo Conventional Commits (`feat(order): …`, `fix(…)`, `test(…)`, `docs(…)`). Kết thúc message bằng dòng `Co-Authored-By` theo quy ước của repo.
- **Mỗi hạng mục phải có:**
  - migration Flyway mới (`V7__…`, `V8__…`); không sửa migration đã có;
  - test (integration với Testcontainers cho luồng nghiệp vụ, unit cho logic thuần);
  - giao diện (nếu hạng mục có phần người dùng thấy);
  - seed mẫu trong `db/seed/R__seed_sample_data.sql` nếu cần (voucher, đánh giá…).
- **Cổng chất lượng trước khi sang hạng mục kế:** `./mvnw -B -ntp spotless:apply verify` pass. Không bỏ qua hoặc `@Disabled` test để cho qua.
- **Kết thúc mỗi giai đoạn:**
  1. Review lại toàn bộ diff của giai đoạn như một reviewer khó tính (đúng sai nghiệp vụ, tiền, kho, phân quyền, IDOR, race condition) và sửa những gì tìm được, kèm test.
  2. Chạy `docker compose up -d --build` và smoke test các trang chính.
  3. Viết `docs/PHASE{N}_REPORT.md` theo mẫu `docs/PHASE2_REPORT.md`: đã làm, kiểm chứng, lỗi tìm thấy khi review, tồn đọng, quyết định đã tự chọn.
  4. Cập nhật `ARCHITECTURE.md` và README.
  5. Merge `--no-ff` vào `main` ở máy.
- **Không push** lên GitHub trừ khi người dùng yêu cầu trong lượt đó.

## Nguyên tắc nghiệp vụ không được vi phạm

- Tiền tính ở **một chỗ** (`PricingService`, giá hiệu lực `Product#getEffectivePrice`); tổng ở giỏ, checkout, chi tiết đơn, email, VNPay, dashboard phải khớp nhau. Có test chứng minh.
- Kho và lượt voucher thay đổi trong cùng transaction với đơn, dùng khóa dòng hoặc `UPDATE … WHERE` có điều kiện; hoàn kho/hoàn lượt **đúng một lần** khi hủy hoặc trả hàng. Có test song song.
- IPN VNPay là nguồn sự thật, kiểm tra chữ ký + số tiền + mã đơn, xử lý idempotent. Trang return chỉ hiển thị.
- Mọi endpoint mới đều có kiểm tra phân quyền và chủ sở hữu (khách chỉ thấy/sửa đơn, địa chỉ, đánh giá của mình); thêm test MockMvc vào nhóm test phân quyền hiện có.
- Không bao giờ nhận, lưu hay log số thẻ, CVV, mật khẩu, secret.
- Validate mọi tham số từ request: dùng `PageParams` cho phân trang/sắp xếp, Bean Validation cho form.

## Lưu ý môi trường (Windows)

- Testcontainers cần Docker Desktop đang chạy. Nếu không, mở `"$env:LOCALAPPDATA\Programs\DockerDesktop\Docker Desktop.exe"` rồi chờ `docker info` thành công.
- **Không** chạy `mvnw clean`: dễ xung đột với VS Code Java extension đang biên dịch. Cứ chạy `verify` trực tiếp.
- Sửa nhiều file template: dùng công cụ Edit hoặc `sed` trong Git Bash. Tránh thay chuỗi hàng loạt bằng PowerShell, nhất là chuỗi có ký tự `₫`/tiếng Việt.
- App local có thể phải chạy ở `APP_PORT=8081` nếu cổng 8080 đã bị chiếm.

## Báo cáo khi xong mỗi giai đoạn

Trả lời ngắn gọn bằng tiếng Việt, gồm:
- giai đoạn nào đã xong và số test pass;
- link tới file báo cáo;
- những quyết định đã tự chọn;
- những gì còn tồn đọng hoặc phải để sau (nói thẳng, không làm đẹp).

Sau đó tiếp tục sang giai đoạn kế, trừ khi gặp điểm cần người dùng quyết định.
