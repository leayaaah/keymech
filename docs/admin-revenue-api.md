# API biểu đồ doanh thu Admin

`GET /api/admin/reports/revenue?period=MONTH` dùng phiên `ADMIN`. Guest nhận `401`, Customer và Staff nhận `403`. `period` nhận `TODAY` hoặc `MONTH` (mặc định).

- `startDate` và `endDate` là ngày đầu và ngày cuối kỳ, tính theo ngày máy chủ như dashboard hiện tại. `MONTH` tính từ đầu tháng đến hôm nay.
- `daily` có một phần tử cho mỗi ngày trong kỳ, theo thứ tự tăng dần, với `date`, `revenue` (VND) và `orderCount`. Ngày không có dữ liệu nhận giá trị 0. `orderCount` đếm đơn phát sinh, cùng quy tắc với KPI dashboard. `revenue` dùng tổng đơn `PAID` chưa hủy theo ngày đặt hàng.
- `categories` có `categoryId`, `categoryName` và `revenue` (VND). Doanh thu tính theo `quantity × unitPrice` trên dòng đơn `PAID` chưa hủy. Danh mục lấy theo sản phẩm hiện tại. Nếu dữ liệu cũ thiếu dòng đơn, số tiền đó chỉ xuất hiện trong chuỗi tổng đơn. Tổng ở giữa biểu đồ vòng là tổng tiền các dòng đơn đã phân theo danh mục.
- Giao diện cộng các ngày từ thứ Hai đến Chủ Nhật để hiển thị theo tuần, giới hạn trong kỳ đang chọn.

Collection `docs/admin-revenue.postman_collection.json` dùng `baseUrl`, `adminEmail` và `adminPassword` từ môi trường thử nghiệm và cookie phiên trả về sau đăng nhập.
