# KeyMech – Web TMĐT bàn phím cơ

## Yêu cầu

- JDK 21+
- Docker & Docker Compose
- Maven trên PATH
- Node.js 22.12+ nếu chạy Vite riêng

## Cấu hình môi trường

Từ thư mục gốc, sao chép `.env.example` thành `.env` và điền thông tin kết nối. Dùng tài khoản ứng dụng `shop` theo mẫu khi tạo volume mới. Chạy các lệnh sau để khởi động MariaDB, MailHog và chờ Compose nạp dữ liệu trước khi chạy backend.

```shell
docker compose up -d
docker compose wait db-setup
```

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

## Khởi chạy khi phát triển

Backend dùng cổng 8080.

```shell
mvn -f backend/pom.xml spring-boot:run
```

Mở terminal khác, vào `frontend/` rồi chạy `npm ci` và `npm run dev`. Trên PowerShell có thể dùng `npm.cmd`. Vite ở cổng 5173 và chuyển tiếp `/api` cùng `/uploads` về backend.

## Đóng gói và chạy JAR

Chạy hai lệnh sau từ thư mục gốc trong terminal đã nạp biến môi trường. MariaDB phải sẵn sàng để Maven chạy các test tích hợp.

```shell
mvn -f backend/pom.xml clean package
java -jar backend/target/keymech-0.0.1-SNAPSHOT.jar
```

Maven tự tải Node và npm, chạy `npm ci`, `npm run build` và đóng gói frontend vào JAR. Lần build đầu cần Internet để tải phụ thuộc. Sau khi khởi động, mở `http://localhost:8080`.

## Điều chỉnh tồn kho

Staff và Admin đặt số lượng qua `PATCH /api/staff/products/{id}/stock` với JSON dạng `{"stockQuantity": 5}`. API `PUT /api/staff/products/{id}` dùng để lưu thông tin sản phẩm và giữ nguyên tồn kho hiện tại.

## Chatbot G-04

- Demo dùng `APP_CHATBOT_MODE=rule` mặc định. Để bật RAG, đặt `APP_CHATBOT_MODE=ai` và `GEMINI_API_KEY` trong môi trường của backend, rồi khởi động lại. Có thể đặt `GEMINI_CHAT_MODEL` theo quyền của khóa Gemini. RAG dùng MariaDB 11.8 và bảng `vector_store` trong `database/01-schema.sql`.
- Chỉ mục được khởi tạo bất đồng bộ khi backend sẵn sàng nếu chưa có tài liệu kiến thức. Các thao tác tạo, sửa, ẩn và hiện sản phẩm cập nhật chỉ mục sau khi giao dịch lưu sản phẩm thành công. Chatbot dùng câu trả lời `rule` khi RAG thiếu ngữ cảnh, gặp lỗi hoặc hết 8 giây.
- `POST /api/admin/chatbot/reindex` dựng lại chỉ mục sản phẩm công khai và tài liệu kiến thức sau khi nhập dữ liệu bằng SQL, đổi model embedding hoặc cập nhật danh mục trong chế độ `rule`. Gửi cookie phiên Admin, không cần body. Phản hồi `200` có dạng `{"indexedDocuments":35}`. Guest nhận `401`, Customer và Staff nhận `403`. Nếu có lượt cập nhật đang chạy, endpoint trả `409 CHATBOT_INDEX_BUSY`. Khi AI tắt, thiếu khóa hoặc không dựng được chỉ mục, endpoint trả `503` với `CHATBOT_AI_DISABLED` hoặc `CHATBOT_INDEX_FAILED`.
- Gemini tạo lời tư vấn chung từ từ vựng đã lọc và tài liệu kiến thức. Tìm kiếm vector sản phẩm dùng từ khóa công khai, lọc theo danh mục, layout và giá. Backend kiểm tra lại giá và tồn kho trong MariaDB trước khi trả thẻ. Nội dung gốc và lịch sử không được đưa vào yêu cầu Gemini.
- FAQ về mạch hàn, hot-swap, chân switch, các loại switch và keycap trả lời trực tiếp ở cả hai chế độ. Sau khi cập nhật `chatbot/knowledge/keymech.md`, hãy khởi động backend với bản mới và gọi reindex bằng phiên Admin nếu chỉ mục AI đã tồn tại.
- Khi chẩn đoán đường lùi, xem trường `mode` của phản hồi và đặt `LOGGING_LEVEL_VN_EDU_IUH_KEYMECH_AI=DEBUG` cho backend. DEBUG ghi điểm similarity của các kết quả vector trả về. Chatbot dùng ngưỡng 0,65 cho sản phẩm và 0,60 cho kiến thức.
- `POST /api/chat` nhận `{"message":"…","context":{…}}`. `context` là tùy chọn. Widget gửi lại `context` mà API trả ở lượt trước để cập nhật Custom. Context gồm `layout`, `budget` (VND), `quiet` và `switchName`. Phản hồi `context: null` kết thúc ngữ cảnh Custom.
- Custom giữ đúng tên switch, tính tổng theo số gói cần mua và nêu rõ dữ liệu tương thích còn thiếu. Khi tổng tạm tính vượt ngân sách, chatbot báo chênh lệch và gợi ý các bàn phím lắp sẵn cùng layout nếu có hàng phù hợp. `intent` có thể là `custom`, `customBuild`, `customAlternatives` hoặc `clarify`.
- Nút “Thêm tất cả vào giỏ hàng” thêm các món còn hàng theo `products[].quantity` trong kết quả chat. Nếu một món bị từ chối vì tồn kho thay đổi, có thể thử lại các món chưa thêm.
- Để chạy `ChatbotRagIntegrationTests`, đặt `RAG_TEST_DB_URL`, `RAG_TEST_DB_USERNAME` và `RAG_TEST_DB_PASSWORD` trỏ tới MariaDB thử nghiệm riêng đã nạp `01-schema.sql` và `02-data.sql`. Test chạy chuỗi tư vấn Custom, ghi sản phẩm và dựng lại `vector_store` bằng Gemini giả lập trên máy.
- Chạy `postman collection run docs/chatbot.postman_collection.json` từ thư mục gốc để kiểm tra lời chào và quyền Guest trên backend đang chạy ở cổng 8080.

- Chatbot đối chiếu tên sản phẩm và specs của shop để trả lời về tương thích switch, keycap hoặc stabilizer với bàn phím, kit hoặc PCB. Nút **Gửi yêu cầu Custom** mở bản nháp. Form kiểm tra lại lựa chọn theo danh mục trước khi khách gửi.
- `POST /api/chat/feedback` nhận `{"answerId":"…","correct":true}` và trả `204` cho câu trả lời thuộc phiên hiện tại. Mỗi câu nhận một phản hồi. Log chỉ ghi mã câu trả lời, chế độ, intent và kết quả đánh giá.
- Giới hạn mặc định là 10 câu/phút mỗi phiên, 40 câu/phút mỗi IP kết nối và 200 câu/giờ toàn ứng dụng. Khi chạy sau reverse proxy, hạn mức IP dùng địa chỉ mà servlet nhận được. Sau ba lỗi Gemini liên tiếp, chatbot dùng rule trong 30 giây rồi thử lại với một lượt AI.

## Custom từ danh mục

Compose tự áp dụng `database/04-custom-request-components.sql` cho CSDL đã có schema cũ. Form chỉ hiển thị kit và linh kiện có đủ thông số tương thích. Nút “Hỏi về tương thích” mở chatbot với câu hỏi soạn sẵn để khách xem lại trước khi gửi.

Compose mặc định nạp seed demo `database/03-custom-components-dev.sql` cho môi trường local. Đặt `KEYMECH_SEED_DEMO=0` trong `.env` để bỏ qua seed. Xem [hợp đồng API, thông số sản phẩm và cách khởi tạo DB bằng Docker](docs/custom-request-components.md).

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
