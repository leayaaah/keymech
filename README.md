# KeyMech – Web TMĐT bàn phím cơ

## Yêu cầu

- JDK 21+
- Docker & Docker Compose
- Maven trên PATH
- Node.js 22.12+ nếu chạy Vite riêng

## Cấu hình môi trường

Từ thư mục gốc, sao chép `.env.example` thành `.env` nếu chưa có và kiểm tra thông tin kết nối. Dùng tài khoản ứng dụng `shop` theo mẫu khi tạo volume mới. Sau khi clone hoặc pull, chạy các lệnh sau để khởi động MariaDB, MailHog và chờ `db-setup` hoàn tất trước khi chạy backend.

```shell
docker compose up -d
docker compose wait db-setup
```

Compose khởi tạo schema và dữ liệu cho DB mới. Với volume đã có dữ liệu, `db-setup` chạy các migration `04`, `05`, `06` và `07` trên volume đó. Các migration chạy lại an toàn. Nếu setup báo lỗi, xem `docker compose logs db-setup` trước khi khởi động backend.

Nạp biến từ `.env` vào terminal sẽ chạy Maven và Java. Nếu chạy backend từ một thư mục khác, đặt `APP_UPLOAD_DIR` thành đường dẫn tuyệt đối đến thư mục lưu ảnh.

Nếu cổng `3306` đang được MySQL trên máy sử dụng, đặt `DB_PORT=13306` và `DB_URL=jdbc:mariadb://127.0.0.1:13306/keymech` trong `.env` trước khi chạy Compose.

```bash
# Bash hoặc Git Bash, từ thư mục gốc
set -a
. ./.env
set +a
```

```powershell
# PowerShell, từ thư mục gốc
Get-Content -LiteralPath .env | ForEach-Object {
    if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
```

```bat
REM Command Prompt, từ thư mục gốc
for /f "usebackq eol=# tokens=1,* delims==" %A in (".env") do set "%A=%B"
mvn.cmd -f backend\pom.xml spring-boot:run
```

## Khởi chạy khi phát triển

Backend dùng cổng 8080.

```shell
mvn -f backend/pom.xml spring-boot:run
```

Mở terminal khác, vào `frontend/` rồi chạy `npm ci` và `npm run dev`. Trên PowerShell có thể dùng `npm.cmd`. Vite ở cổng 5173 và chuyển tiếp `/api` cùng `/uploads` về backend.

Client gọi trực tiếp API cần giữ cookie phiên `JSESSIONID` và gọi `GET /api/auth/csrf` để lấy `headerName` và `token`. Gửi token qua header được trả về (`X-CSRF-TOKEN`) trong mọi request thay đổi dữ liệu, kể cả đăng nhập và thao tác giỏ của Guest. Lấy token mới sau đăng nhập, đăng xuất hoặc khi hết phiên. Frontend và các collection Postman trong `docs/` tự lấy token.

## Đóng gói và chạy JAR

Chạy hai lệnh sau từ thư mục gốc trong terminal đã nạp biến môi trường. MariaDB phải sẵn sàng để Maven chạy các test tích hợp.

```shell
mvn -f backend/pom.xml clean package
java -jar backend/target/keymech-0.0.1-SNAPSHOT.jar
```

Maven tự tải Node và npm, chạy `npm ci`, `npm run build` và đóng gói frontend vào JAR. Lần build đầu cần Internet để tải phụ thuộc. Sau khi khởi động, mở `http://localhost:8080`.

## VietQR C-02

VietQR thử nghiệm hiển thị trên trang đặt hàng thành công và chi tiết đơn chuyển khoản đang chờ thanh toán. Mã chứa tài khoản mẫu, số tiền và mã đơn. Chỉ dùng để trình diễn.

- Trong `.env` ở thư mục gốc, đặt `VIETQR_BANK_BIN=970436` và `VIETQR_ACCOUNT_NUMBER=0000000000` hoặc điền thông tin tài khoản mẫu muốn dùng. Giữ nguyên các chữ số 0 ở đầu nếu có. Nạp lại `.env` và khởi động lại backend sau khi đổi.

- Cấu hình chung đặt `PAYMENT_DEMO_ENABLED=false`. Để có nút mô phỏng, trỏ `DB_URL` vào MariaDB demo riêng, đặt `PAYMENT_DEMO_ENABLED=true` trong môi trường backend rồi khởi động lại. Ứng dụng ghi cảnh báo lúc khởi động khi bật. Xem [hợp đồng API đơn hàng](docs/order-api-contract.md).
- Chạy `postman collection run docs/payment-demo.postman_collection.json` để kiểm tra cờ demo mặc định và quyền Guest. Khi kiểm tra bản bật demo, đặt biến collection `expectedDemoEnabled=true`.

Đơn chuyển khoản mới giữ tồn 10 phút. Khi hết hạn, backend hủy đơn chưa thanh toán và hoàn tồn. `db-setup` tự áp dụng migration `05` và `06` cho DB Compose. Đơn cũ giữ thời hạn rỗng. Với MariaDB chạy ngoài Compose, áp dụng `database/05-bank-transaction.sql` và `database/06-order-payment-expiry.sql` theo thứ tự trước khi khởi động backend mới.

## Điều chỉnh tồn kho

Staff và Admin đặt số lượng qua `PATCH /api/staff/products/{id}/stock` với JSON dạng `{"stockQuantity": 5}`. API `PUT /api/staff/products/{id}` dùng để lưu thông tin sản phẩm và giữ nguyên tồn kho hiện tại.

## Gợi ý sản phẩm

Trang chủ và trang chi tiết dùng [API gợi ý sản phẩm](docs/product-recommendation-api.md). Docker Compose áp dụng `database/09-product-stats.sql` và `database/10-product-affinities.sql`. Với MariaDB ngoài Compose, chạy hai migration theo thứ tự trước khi khởi động backend mới.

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
- Để chạy `ChatbotRagIntegrationTests`, đặt `RAG_TEST_DB_URL`, `RAG_TEST_DB_USERNAME` và `RAG_TEST_DB_PASSWORD` trỏ tới MariaDB thử nghiệm riêng đã nạp `01-schema.sql` và `02-data.sql`. Có thể nạp thêm seed Custom `03-custom-components-dev.sql`. Test chạy chuỗi tư vấn Custom, ghi sản phẩm và dựng lại `vector_store` bằng Gemini giả lập trên máy.
- Chạy `postman collection run docs/chatbot.postman_collection.json` từ thư mục gốc để kiểm tra lời chào và quyền Guest trên backend đang chạy ở cổng 8080.

- Chatbot đối chiếu tên sản phẩm và specs của shop để trả lời về tương thích switch, keycap hoặc stabilizer với bàn phím, kit hoặc PCB. Nút **Gửi yêu cầu Custom** mở bản nháp. Form kiểm tra lại lựa chọn theo danh mục trước khi khách gửi.
- `POST /api/chat/feedback` nhận `{"answerId":"…","correct":true}` và trả `204` cho câu trả lời thuộc phiên hiện tại. Mỗi câu nhận một phản hồi. Log chỉ ghi mã câu trả lời, chế độ, intent và kết quả đánh giá.
- Giới hạn mặc định là 10 câu/phút mỗi phiên, 40 câu/phút mỗi IP kết nối và 200 câu/giờ toàn ứng dụng. Khi chạy sau reverse proxy, hạn mức IP dùng địa chỉ mà servlet nhận được. Sau ba lỗi Gemini liên tiếp, chatbot dùng rule trong 30 giây rồi thử lại với một lượt AI.

## Custom từ danh mục

Compose tự áp dụng `database/04-custom-request-components.sql` cho CSDL đã có schema cũ. Form chỉ hiển thị kit và linh kiện có đủ thông số tương thích. Nút “Hỏi về tương thích” mở chatbot với câu hỏi soạn sẵn để khách xem lại trước khi gửi.

Khách chốt báo giá Custom và địa chỉ để tạo đơn COD. Giá chốt đã gồm phí giao. Staff đánh dấu hoàn tất lắp ráp trong yêu cầu, sau đó nhập mã vận đơn nếu có và cập nhật giao hàng tại màn hình đơn hàng. Compose tự áp dụng `database/07-custom-order-delivery.sql`; nếu chạy MariaDB ngoài Compose, áp dụng file này trước khi khởi động backend mới.

Compose chạy `database/08-catalog-normalize.sql` để bổ sung danh mục và thông số tương thích cho catalog. Seed demo `database/03-custom-components-dev.sql` được nạp mặc định. Đặt `KEYMECH_SEED_DEMO=0` trong `.env` để bỏ qua seed demo trên lần setup tiếp theo. Xem [hợp đồng API, thông số sản phẩm và cách khởi tạo DB bằng Docker](docs/custom-request-components.md).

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

Xem `CODING_CONVENTIONS.md` và `KHUNG_DU_AN_SPRING.md`.
