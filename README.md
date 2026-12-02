# KeyMech – Web TMĐT bàn phím cơ

## Yêu cầu

- JDK 21 trở lên.
- Docker đang chạy và có lệnh `docker compose`.
- Maven trên PATH.
- Node.js 22.12 trở lên nếu chạy Vite hoặc chạy lệnh npm trực tiếp.

## Chuẩn bị từ bản clone sạch

### 1. Tạo cấu hình và khởi động cơ sở dữ liệu

Chạy từ thư mục gốc của repo. Nếu chưa có `.env`, tạo từ [`.env.example`](.env.example).

```powershell
if (-not (Test-Path -LiteralPath .env)) {
    Copy-Item -LiteralPath .env.example -Destination .env
}
```

Trong Bash hoặc Git Bash, dùng `[ -e .env ] || cp .env.example .env`. Trong Command Prompt, dùng `if not exist .env copy .env.example .env`.

- Dùng tài khoản ứng dụng `shop` theo mẫu khi tạo volume mới. Với volume đã có dữ liệu, dùng thông tin đăng nhập của volume đó. Nếu đã đặt mật khẩu root riêng, điền `MARIADB_ROOT_PASSWORD` tương ứng để `db-setup` chạy được.
- Nếu cổng `3306` đã được sử dụng, thêm `DB_PORT=13306` và đổi `DB_URL=jdbc:mariadb://127.0.0.1:13306/keymech` trong `.env` trước khi chạy Compose.

Sau khi clone hoặc pull, khởi động MariaDB và MailHog, rồi chờ `db-setup` thoát với mã `0` trước khi chạy backend.

```shell
docker compose up -d
docker compose wait db-setup
```

Compose dùng MariaDB 11.8. Với DB mới, `db-setup` nạp schema và dữ liệu ban đầu. Với volume đã có schema và dữ liệu, bước này tiếp tục từ các migration. Nếu setup lỗi, xem `docker compose ps -a` và `docker compose logs db-setup`.

Khi tự chuẩn bị database `keymech` trên MariaDB ngoài Compose, dùng thứ tự trong [Docker Compose](docker-compose.yml).

1. DB mới nạp `01-schema.sql`, rồi nạp `02-data.sql` để có catalog và Admin mẫu.
2. Chạy lần lượt `04-custom-request-components.sql`, `05-bank-transaction.sql`, `06-order-payment-expiry.sql` và `07-custom-order-delivery.sql`.
3. Nếu cần linh kiện Custom mẫu, nạp `03-custom-components-dev.sql`. Compose nạp file này mặc định. Đặt `KEYMECH_SEED_DEMO=0` trong `.env` để bỏ qua ở lần setup tiếp theo.
4. Chạy lần lượt `08-catalog-normalize.sql`, `09-product-stats.sql` và `10-product-affinities.sql`.

Các file SQL nằm trong [`database/`](database/).

### 2. Giải nén ảnh sản phẩm mẫu

Gói [`uploads.zip`](uploads.zip) trong repo chứa 68 ảnh sản phẩm mẫu. Từ thư mục gốc, giải nén gói này để khôi phục các file vào `uploads/products/`.

```powershell
# Windows
tar.exe -xf uploads.zip
Test-Path -LiteralPath uploads/products/keychron-k2.jpg
```

Trên macOS hoặc Linux, dùng `unzip uploads.zip`.

### 3. Nạp biến vào terminal chạy backend

Compose đọc `.env` khi khởi động. Maven và Java nhận biến từ terminal, nên chạy đoạn lệnh tương ứng dưới đây khi đổi `.env` hoặc mở terminal mới. Giữ định dạng `KEY=VALUE` như file mẫu.

`spring-boot:run` chạy từ thư mục `backend/`. Đặt `APP_UPLOAD_DIR` thành đường dẫn tuyệt đối để cả Maven và JAR cùng tìm đúng ảnh. Sửa đường dẫn trong lệnh nếu bạn lưu ảnh ở thư mục khác.

```powershell
# PowerShell, từ thư mục gốc
Get-Content -LiteralPath .env -Encoding utf8 | ForEach-Object {
    if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
$env:APP_UPLOAD_DIR = Join-Path (Get-Location).Path 'uploads'
```

```bash
# Bash hoặc Git Bash, từ thư mục gốc
while IFS= read -r line || [[ -n "$line" ]]; do
    line=${line%$'\r'}
    if [[ "$line" =~ ^([A-Za-z_][A-Za-z0-9_]*)=(.*)$ ]]; then
        export "${BASH_REMATCH[1]}=${BASH_REMATCH[2]}"
    fi
done < .env
export APP_UPLOAD_DIR="$PWD/uploads"
# Git Bash trên Windows dùng đường dẫn Windows cho Java
if command -v cygpath >/dev/null 2>&1; then
    export APP_UPLOAD_DIR="$(cygpath -m "$PWD/uploads")"
fi
```

```bat
REM Command Prompt, từ thư mục gốc
for /f "usebackq eol=# tokens=1,* delims==" %A in (".env") do set "%A=%B"
set "APP_UPLOAD_DIR=%CD%\uploads"
```

## Khởi chạy khi phát triển

Backend dùng cổng `8080`. Khi chạy Vite, giữ `APP_CORS_ORIGIN=http://localhost:5173` như trong `.env.example`.

```shell
mvn -f backend/pom.xml spring-boot:run
```

Mở terminal khác ở thư mục gốc để chạy frontend.

```shell
cd frontend
npm ci
npm run dev
```

Trên PowerShell có thể dùng `npm.cmd` thay cho `npm`. Mở [giao diện Vite](http://localhost:5173). Vite chuyển tiếp `/api` và `/uploads` về backend ở cổng `8080`.

## Đóng gói và chạy JAR

Chạy hai lệnh sau từ thư mục gốc trong terminal đã nạp biến môi trường. Dùng MariaDB thử nghiệm riêng cho bước build vì Maven chạy các test tích hợp. Nếu backend dev đang dùng cổng `8080`, dừng backend đó trước khi chạy JAR.

```shell
mvn -f backend/pom.xml clean package
java -jar backend/target/keymech-0.0.1-SNAPSHOT.jar
```

Maven tự tải Node và npm, chạy `npm ci`, `npm run build` và đóng gói frontend vào JAR. Lần build đầu cần Internet để tải phụ thuộc. Khi dùng JAR cho demo, đặt `APP_CORS_ORIGIN=http://localhost:8080` rồi nạp lại biến trước khi chạy Java để liên kết trong email chào mừng trỏ đúng cổng. Mở [giao diện từ JAR](http://localhost:8080).

## Tài khoản demo

- **Guest** mở trang chủ hoặc danh mục sản phẩm khi chưa đăng nhập.
- **Admin** đăng nhập bằng tài khoản mẫu mô tả ở [đầu file seed](database/02-data.sql#L8-L13).
- **Staff** dùng tài khoản do Admin tạo tại **Quản lý người dùng & phân quyền → Tạo tài khoản nhân viên**.
- **Customer** dùng trang **Đăng ký** để tạo tài khoản và kiểm tra email chào mừng.

Nếu cần tài khoản Staff và Customer dựng sẵn trên DB dev/test, nạp [`dev-accounts.sql`](database/dev-accounts.sql) sau khi setup hoàn tất. File ghi thông tin đăng nhập mẫu ở phần đầu. Với DB chạy bằng Compose, có thể nạp từ thư mục gốc bằng PowerShell, Bash hoặc Git Bash.

```shell
docker compose cp database/dev-accounts.sql db:/tmp/keymech-dev-accounts.sql
docker compose exec -T db sh -ec 'MYSQL_PWD=$MARIADB_ROOT_PASSWORD mariadb --user=root --default-character-set=utf8mb4 keymech < /tmp/keymech-dev-accounts.sql'
```

## Kiểm tra sau khi cài đặt

1. Mở danh mục sản phẩm, kiểm tra ảnh và mở chi tiết một sản phẩm.
2. Đăng nhập Admin và Staff ở các phiên riêng. Đăng nhập Customer để thêm hàng vào giỏ, đặt một đơn COD, rồi mở đơn bằng tài khoản Staff.
3. Mở [MailHog](http://localhost:8025) để kiểm tra email đăng ký và xác nhận đơn. Profile `dev` mặc định gửi SMTP tới `localhost:1025`.
4. Hỏi chatbot một câu, chẳng hạn “Layout 75% là gì?”. Cấu hình mẫu dùng chế độ `rule`.

Chạy test backend từ thư mục gốc trong terminal đã nạp thông tin kết nối tới MariaDB thử nghiệm riêng.

```shell
mvn -f backend/pom.xml test
```

Chạy kiểm tra frontend ở một terminal khác.

```shell
cd frontend
npm ci
npm run lint
npm run build
```

Khi gọi API trực tiếp, giữ cookie phiên `JSESSIONID` và gọi `GET /api/auth/csrf` để lấy `headerName` và `token`. Gửi token qua header được trả về (`X-CSRF-TOKEN`) trong mọi request thay đổi dữ liệu, kể cả đăng nhập và thao tác giỏ của Guest. Lấy token mới sau đăng nhập, đăng xuất hoặc khi hết phiên. Frontend và các collection Postman trong `docs/` tự lấy token. Xem [OpenAPI](docs/openapi.yaml) và [ma trận phân quyền](docs/ma-tran-phan-quyen-tich-hop.md) để kiểm tra từng vai trò.

Khi chạy xong, dùng `docker compose down` từ thư mục gốc để dừng dịch vụ và giữ lại volume dữ liệu.

## VietQR C-02

VietQR thử nghiệm hiển thị trên trang đặt hàng thành công và chi tiết đơn chuyển khoản đang chờ thanh toán. Mã chứa tài khoản mẫu, số tiền và mã đơn. Chỉ dùng để trình diễn.

- Trong `.env` ở thư mục gốc, đặt `VIETQR_BANK_BIN=970436` và `VIETQR_ACCOUNT_NUMBER=0000000000` hoặc điền thông tin tài khoản mẫu muốn dùng. Giữ nguyên các chữ số 0 ở đầu nếu có. Nạp lại `.env` và khởi động lại backend sau khi đổi.

- Cấu hình chung đặt `PAYMENT_DEMO_ENABLED=false`. Để có nút mô phỏng, trỏ `DB_URL` vào MariaDB demo riêng, đặt `PAYMENT_DEMO_ENABLED=true` trong môi trường backend rồi khởi động lại. Ứng dụng ghi cảnh báo lúc khởi động khi bật. Xem [hợp đồng API đơn hàng](docs/order-api-contract.md).
- Chạy `postman collection run docs/payment-demo.postman_collection.json` để kiểm tra cờ demo mặc định và quyền Guest. Khi kiểm tra bản bật demo, đặt biến collection `expectedDemoEnabled=true`.

Đơn chuyển khoản mới giữ tồn 10 phút. Khi hết hạn, backend hủy đơn chưa thanh toán và hoàn tồn. Đơn cũ giữ thời hạn rỗng. Các migration `05` và `06` nằm trong thứ tự khởi tạo ở trên.

## Điều chỉnh tồn kho

Staff và Admin đặt số lượng qua `PATCH /api/staff/products/{id}/stock` với JSON dạng `{"stockQuantity": 5}`. API `PUT /api/staff/products/{id}` dùng để lưu thông tin sản phẩm và giữ nguyên tồn kho hiện tại.

## Gợi ý sản phẩm

Trang chủ và trang chi tiết dùng [API gợi ý sản phẩm](docs/product-recommendation-api.md). Các bảng phục vụ gợi ý được bổ sung qua migration `09` và `10`.

## Chatbot G-04

- Demo dùng `APP_CHATBOT_MODE=rule` mặc định. Để bật RAG, đặt `APP_CHATBOT_MODE=ai` và `GEMINI_API_KEY` trong môi trường của backend, rồi khởi động lại. Có thể đặt `GEMINI_CHAT_MODEL` theo quyền của khóa Gemini. RAG dùng MariaDB 11.8 và bảng `vector_store` trong `database/01-schema.sql`.
- Chỉ mục được khởi tạo bất đồng bộ khi backend sẵn sàng nếu chưa có tài liệu kiến thức. Các thao tác tạo, sửa, ẩn và hiện sản phẩm cập nhật chỉ mục sau khi giao dịch lưu sản phẩm thành công. Chatbot dùng câu trả lời `rule` khi RAG thiếu ngữ cảnh, gặp lỗi hoặc hết 8 giây.
- `POST /api/admin/chatbot/reindex` dựng lại chỉ mục sản phẩm công khai và tài liệu kiến thức sau khi nhập dữ liệu bằng SQL, đổi model embedding hoặc cập nhật danh mục trong chế độ `rule`. Gửi cookie phiên Admin, không cần body. Phản hồi `200` có dạng `{"indexedDocuments":35}`. Guest nhận `401`, Customer và Staff nhận `403`. Nếu có lượt cập nhật đang chạy, endpoint trả `409 CHATBOT_INDEX_BUSY`. Khi AI tắt, thiếu khóa hoặc không dựng được chỉ mục, endpoint trả `503` với `CHATBOT_AI_DISABLED` hoặc `CHATBOT_INDEX_FAILED`.
- Câu hỏi kiến thức dùng truy vấn tiếng Việt dựng từ chủ đề và dạng câu hỏi đã lọc. Nếu không tìm được bài phù hợp hoặc Gemini gặp lỗi, bot dùng FAQ khớp chủ đề hoặc hỏi lại. Câu hỏi gốc và lịch sử chỉ được xử lý trong ứng dụng.
- Với câu tìm mua, MariaDB lọc sản phẩm công khai, còn hàng và đúng layout, khoảng giá, hãng hoặc loại switch đã nhận diện. Vector hỗ trợ xếp hạng theo nhu cầu như gõ êm hoặc văn phòng. Backend kiểm tra lại giá và tồn kho trước khi trả thẻ.
- So sánh mẫu cụ thể dùng tên hoặc mã đã khớp với danh mục và thông số từ MariaDB. Mẫu công khai hết hàng vẫn xuất hiện trong phần đối chiếu. Bot nói rõ phần dữ liệu còn thiếu và hỏi lại nếu khách chưa nêu mẫu thứ hai. Gemini có thể bổ sung nhận xét về thông số đã xác minh.
- FAQ về mạch hàn, hot-swap, chân switch, các loại switch và keycap trả lời trực tiếp ở cả hai chế độ. Sau khi cập nhật `chatbot/knowledge/keymech.md`, hãy khởi động backend với bản mới và gọi reindex bằng phiên Admin nếu chỉ mục AI đã tồn tại.
- Khi chẩn đoán đường lùi, xem trường `mode` của phản hồi và đặt `LOGGING_LEVEL_VN_EDU_IUH_KEYMECH_AI=DEBUG` cho backend. DEBUG ghi điểm similarity của các kết quả vector trả về. Chatbot dùng ngưỡng 0,65 cho sản phẩm và 0,60 cho kiến thức.
- `POST /api/chat` nhận `{"message":"…","context":{…}}`. Widget gửi lại `context` tùy chọn từ lượt trước. Custom dùng `layout`, `budget` (VND), `quiet` và `switchName`. Khi đang chờ một mẫu để so sánh, context có thêm `comparisonProductId`, là ID mẫu công khai đã xác minh. Bot trả `intent=knowledge` cho câu hỏi kiến thức đã trả lời và `intent=compare` cho lượt so sánh.
- Custom giữ đúng tên switch, tính tổng theo số gói cần mua và nêu rõ dữ liệu tương thích còn thiếu. Khi tổng tạm tính vượt ngân sách, chatbot báo chênh lệch và gợi ý các bàn phím lắp sẵn cùng layout nếu có hàng phù hợp. `intent` có thể là `custom`, `customBuild`, `customAlternatives` hoặc `clarify`.
- Nút “Thêm tất cả vào giỏ hàng” thêm các món còn hàng theo `products[].quantity` trong kết quả chat. Nếu một món bị từ chối vì tồn kho thay đổi, có thể thử lại các món chưa thêm.
- Đặt `APP_CHATBOT_PERSONALIZATION=true` để bật gợi ý từ hoạt động 30 ngày gần nhất cho Guest và Customer khi hỏi chung, ví dụ “Gợi ý cho mình”. Gợi ý lấy tối đa 3 sản phẩm đang hiển thị và còn hàng, kèm lý do. Hồ sơ được xử lý trong backend.
- Để chạy riêng test RAG, đặt `RAG_TEST_DB_URL`, `RAG_TEST_DB_USERNAME` và `RAG_TEST_DB_PASSWORD` trỏ tới một DB MariaDB thử nghiệm riêng, rồi chạy `mvn -f backend/pom.xml -Dtest=ChatbotRagIntegrationTests test` từ thư mục gốc. Test dùng dữ liệu `01-schema.sql` và `02-data.sql`, có thể nạp thêm seed Custom `03-custom-components-dev.sql`. Khi thiếu `RAG_TEST_DB_URL`, Maven bỏ qua test này. Test dùng Gemini giả lập để chạy luồng Custom, ghi sản phẩm và dựng lại `vector_store`.
- Chạy `postman collection run docs/chatbot.postman_collection.json` từ thư mục gốc để kiểm tra lời chào và quyền Guest trên backend đang chạy ở cổng 8080.

- Chatbot đối chiếu tên sản phẩm và specs của shop để trả lời về tương thích switch, keycap hoặc stabilizer với bàn phím, kit hoặc PCB. Nút **Gửi yêu cầu Custom** mở bản nháp. Form kiểm tra lại lựa chọn theo danh mục trước khi khách gửi.
- `POST /api/chat/feedback` nhận `{"answerId":"…","correct":true}` và trả `204` cho câu trả lời thuộc phiên hiện tại. Mỗi câu nhận một phản hồi. Log chỉ ghi mã câu trả lời, chế độ, intent và kết quả đánh giá.
- Giới hạn mặc định là 10 câu/phút mỗi phiên, 40 câu/phút mỗi IP kết nối và 200 câu/giờ toàn ứng dụng. Khi chạy sau reverse proxy, hạn mức IP dùng địa chỉ mà servlet nhận được. Sau ba lỗi Gemini liên tiếp, chatbot dùng rule trong 30 giây rồi thử lại với một lượt AI.

## Custom từ danh mục

Compose tự áp dụng `database/04-custom-request-components.sql` cho CSDL đã có schema cũ. Form chỉ hiển thị kit và linh kiện có đủ thông số tương thích. Nút “Hỏi về tương thích” mở chatbot với câu hỏi soạn sẵn để khách xem lại trước khi gửi.

Khách chốt báo giá Custom và địa chỉ để tạo đơn COD. Giá chốt đã gồm phí giao. Staff đánh dấu hoàn tất lắp ráp trong yêu cầu, sau đó nhập mã vận đơn nếu có và cập nhật giao hàng tại màn hình đơn hàng. Luồng này dùng migration `07-custom-order-delivery.sql`.

Migration `08-catalog-normalize.sql` bổ sung danh mục và thông số tương thích cho catalog. Xem [hợp đồng API và thông số sản phẩm Custom](docs/custom-request-components.md).

## Cấu trúc

```
keymech/
├── backend/      Spring Boot (Maven)
├── frontend/     React + Vite
├── database/     SQL schema & seed data
├── uploads/      Ảnh sản phẩm
├── docs/         Tài liệu, hợp đồng API và Postman
└── docker-compose.yml
```

## Quy định

Xem [quy ước phát triển](docs/CODING_CONVENTIONS.md) và [khung dự án Spring](docs/KHUNG_DU_AN_SPRING.md).
