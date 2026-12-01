# API gợi ý sản phẩm

Hai endpoint đọc công khai cho Guest, Customer, Staff và Admin. Kết quả mặc định gồm `{"products":[]}`, với từng sản phẩm cùng cấu trúc thẻ của `GET /api/products`. `limit` là số nguyên từ 1 đến 12, mặc định 4. Giá trị sai trả HTTP 400. Sản phẩm và danh mục phải ở trạng thái ACTIVE.

## GET /api/products/featured

Điểm phổ biến trong 30 ngày lấy từ lượt xem (1), thêm giỏ (3) và mỗi sản phẩm trong một đơn COMPLETED (10). Đơn thường và đơn Custom đều đi qua `order_items`. Tín hiệu mua dùng ngày đặt đơn do schema hiện chưa lưu mốc hoàn tất. Điểm giảm một nửa sau mỗi 7 ngày và chuẩn hóa theo điểm cao nhất trong tập sản phẩm đang hiển thị. Job làm mới `product_stats` mỗi 5 phút.

Với Customer có embedding lịch sử, cộng cosine giữa embedding trung bình của tối đa 30 sản phẩm đã xem hoặc đã mua trong 30 ngày và embedding của ứng viên. Công thức là 0,70 × phổ biến chuẩn hóa + 0,30 × cosine dương. Guest, Staff, Admin và Customer chưa có embedding lịch sử dùng 1,00 × phổ biến chuẩn hóa. Phản hồi featured đặt `Cache-Control: no-store, private`.

Ưu tiên sản phẩm còn hàng. Khi có tín hiệu xếp hạng, hiển thị tối đa hai sản phẩm mỗi danh mục. Khi chưa có tín hiệu, lấy theo ID tăng dần trong từng nhóm tồn kho. Có thể trả ít thẻ hơn giới hạn.

## GET /api/products/{id}/related

Trả HTTP 404 khi sản phẩm nguồn hoặc danh mục của nó đã ẩn, hoặc sản phẩm không tồn tại. Tính cosine trực tiếp từ embedding lưu sẵn và lấy tối đa 20 ứng viên, loại sản phẩm nguồn. Kết quả truy xuất lưu tối đa 5 phút theo sản phẩm. Mỗi lượt trả thẻ dùng trạng thái, giá và tồn kho hiện tại.

Điểm cộng thủ công gồm cùng layout (0,15), cùng loại switch (0,10), cùng danh mục (0,20) và tương thích kit (1,50). Sản phẩm hết hàng xuống cuối với điểm trừ 4. Với kit, có thể bổ sung linh kiện tương thích theo luật của Custom, đồng thời giữ các kit cùng danh mục làm ứng viên. Khi thiếu ứng viên, dùng các sản phẩm cùng layout và ưu tiên cùng switch, hoặc cùng switch nếu nguồn thiếu layout.

Với ứng viên vector hoặc linh kiện phù hợp, điểm co-view cộng tối đa 0,12 và co-purchase tối đa 0,18. Co-view đếm số phiên xem hai sản phẩm cách nhau không quá 30 phút. Co-purchase đếm số đơn COMPLETED chứa cả hai sản phẩm. Mỗi điểm đạt tối đa ở ba phiên hoặc ba đơn trong vòng 30 ngày. Job cập nhật `product_affinities` cùng nhịp với điểm phổ biến.

## Giải thích điểm và lập lại chỉ mục

Ở profile `dev`, thêm `explain=true` để nhận `explanation` theo cùng thứ tự với `products`. Các trường gồm `productId`, `cosine` (null nếu không dùng vector cho ứng viên), `layout`, `switchType`, `sameCategory`, `compatibility`, `popularity`, `personalization`, `coView`, `coPurchase`, `stockPenalty` và `total`. Các trọng số được đặt thủ công. Profile khác bỏ trường `explanation`.

Endpoint related chỉ đọc vector đã lưu. Để cập nhật vector khi chatbot chạy Rule, bật `APP_RECOMMENDATIONS_INDEX_ENABLED=true` và cấu hình `GEMINI_API_KEY`. Sau khi thay đổi specs bằng SQL, gọi `POST /api/admin/chatbot/reindex` bằng phiên Admin. Khởi động lại backend sau khi đổi biến môi trường. Khi không bật cập nhật chỉ mục, endpoint vẫn dùng được vector đã lưu và tự chuyển sang quy tắc layout/switch khi thiếu vector.

## Dữ liệu demo

Có thể nạp `database/recommendation-demo-dev.sql` vào DB dev có danh mục mẫu. File thêm lượt xem và thêm giỏ từ các phiên giả lập, cùng tín hiệu xem hai mẫu Akko 75%. Điểm xuất hiện sau lần làm mới tiếp theo của job. Dùng `explain=true` để đối chiếu điểm. Điểm mua chỉ đến từ đơn COMPLETED. Để trình diễn cá nhân hóa, đăng nhập Customer thử nghiệm và xem sản phẩm đã có embedding.
