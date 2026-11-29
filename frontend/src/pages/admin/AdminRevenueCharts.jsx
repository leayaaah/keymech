import { useEffect, useState } from 'react';
import adminCategoryApi from '../../api/adminCategoryApi';
import ErrorState from '../../components/ErrorState';
import Loading from '../../components/Loading';
import { getFeatureErrorMessage } from '../../utils/apiError';
import formatVND from '../../utils/formatVND';

const DATE_LABEL = new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit', timeZone: 'UTC' });
const PERCENT = new Intl.NumberFormat('vi-VN', { style: 'percent', maximumFractionDigits: 1 });
const CATEGORY_COLORS = ['var(--color-primary)', '#397ceb', '#07845c', '#b96502', '#7744b7', '#087c91'];
const CHART = { left: 20, right: 580, top: 18, bottom: 178 };

function weekTotals(daily) {
  const weeks = [];
  for (const day of daily) {
    if (!weeks.length || new Date(day.date).getUTCDay() === 1) {
      weeks.push({ date: day.date, endDate: day.date, revenue: 0, orderCount: 0 });
    }
    const week = weeks.at(-1);
    week.endDate = day.date;
    week.revenue += Number(day.revenue);
    week.orderCount += day.orderCount;
  }
  return weeks;
}

function TrendChart({ daily, weekly, setWeekly }) {
  const [activeIndex, setActiveIndex] = useState(null);
  const series = weekly ? weekTotals(daily) : daily;
  const maxRevenue = Math.max(1, ...series.map((point) => Number(point.revenue)));
  const maxOrders = Math.max(1, ...series.map((point) => point.orderCount));
  const height = CHART.bottom - CHART.top;
  const points = series.map((point, index) => ({
    ...point,
    x: series.length === 1 ? (CHART.left + CHART.right) / 2
      : CHART.left + (CHART.right - CHART.left) * index / (series.length - 1),
    revenueY: CHART.bottom - height * Number(point.revenue) / maxRevenue,
    ordersY: CHART.bottom - height * point.orderCount / maxOrders,
  }));
  const active = points[activeIndex];
  const revenueLine = points.map((point) => `${point.x},${point.revenueY}`).join(' ');
  const orderLine = points.map((point) => `${point.x},${point.ordersY}`).join(' ');
  const labelStep = Math.ceil(points.length / 6);
  const lastIndex = points.length - 1;
  const label = (point) => {
    const first = DATE_LABEL.format(new Date(point.date));
    return point.endDate && point.endDate !== point.date
      ? `${first} – ${DATE_LABEL.format(new Date(point.endDate))}` : first;
  };

  return (
    <section className="km-panel" aria-labelledby="report-trend">
      <div className="km-panel-header">
        <div>
          <h2 id="report-trend" className="km-panel-title">Biểu đồ xu hướng Doanh thu &amp; Đơn hàng</h2>
          <p className="km-panel-meta km-admin-reports__chart-caption">Doanh thu PAID và số đơn phát sinh theo ngày đặt hàng</p>
        </div>
        {daily.length > 1 && (
          <div className="km-filter-pills" role="group" aria-label="Độ chi tiết biểu đồ">
            <button type="button" className={`km-pill-btn ${!weekly ? 'active' : ''}`} aria-pressed={!weekly}
              onClick={() => { setActiveIndex(null); setWeekly(false); }}>Ngày</button>
            <button type="button" className={`km-pill-btn ${weekly ? 'active' : ''}`} aria-pressed={weekly}
              onClick={() => { setActiveIndex(null); setWeekly(true); }}>Tuần</button>
          </div>
        )}
      </div>
      {points.some((point) => Number(point.revenue) || point.orderCount) ? (
        <>
          <div className="km-admin-reports__chart-legend">
            <span><i aria-hidden="true" />Doanh thu (₫)</span>
            <span><i aria-hidden="true" />Số đơn</span>
          </div>
          <svg className="km-admin-reports__trend" viewBox="0 0 600 208" role="group" aria-label="Doanh thu và số đơn theo kỳ">
            {[18, 58, 98, 138, 178].map((y) => (
              <line key={y} x1={CHART.left} x2={CHART.right} y1={y} y2={y} className="km-admin-reports__gridline" />
            ))}
            <polygon points={`${points[0].x},${CHART.bottom} ${revenueLine} ${points.at(-1).x},${CHART.bottom}`}
              className="km-admin-reports__revenue-area" />
            <polyline points={orderLine} className="km-admin-reports__orders-line" />
            <polyline points={revenueLine} className="km-admin-reports__revenue-line" />
            {points.map((point, index) => (
              <g key={point.date}>
                <circle cx={point.x} cy={point.ordersY} r="3" className="km-admin-reports__orders-dot" aria-hidden="true" />
                <circle cx={point.x} cy={point.revenueY} r="4" className="km-admin-reports__revenue-dot"
                  tabIndex={0} role="img" aria-label={`${label(point)}: ${formatVND(point.revenue)}, ${point.orderCount} đơn`}
                  onFocus={() => setActiveIndex(index)} onBlur={() => setActiveIndex(null)}
                  onPointerEnter={() => setActiveIndex(index)} onPointerLeave={() => setActiveIndex(null)}>
                  <title>{`${label(point)} · ${formatVND(point.revenue)} · ${point.orderCount} đơn`}</title>
                </circle>
                {(index === lastIndex || (index % labelStep === 0 && lastIndex - index >= labelStep / 2)) && (
                  <text x={point.x} y="201" textAnchor={index === lastIndex && lastIndex > 0 ? 'end' : 'middle'}>
                    {DATE_LABEL.format(new Date(point.date))}
                  </text>
                )}
              </g>
            ))}
          </svg>
          <p className="km-admin-reports__chart-detail km-panel-meta" aria-live="polite">
            {active ? `${label(active)} · ${formatVND(active.revenue)} · ${active.orderCount} đơn` : 'Chọn một điểm để xem số liệu.'}
          </p>
        </>
      ) : <p className="km-panel-meta km-admin-reports__empty">Chưa có đơn hàng trong kỳ.</p>}
    </section>
  );
}

function CategoryChart({ categories }) {
  const withRevenue = categories.filter((category) => Number(category.revenue) > 0);
  const total = withRevenue.reduce((sum, category) => sum + Number(category.revenue), 0);
  const segments = [];
  let percent = 0;
  for (const [index, category] of withRevenue.entries()) {
    const start = percent;
    const share = Number(category.revenue) / total;
    percent += share * 100;
    segments.push({ ...category, share, start, end: percent, color: CATEGORY_COLORS[index % CATEGORY_COLORS.length] });
  }

  return (
    <section className="km-panel" aria-labelledby="report-categories">
      <div className="km-panel-header">
        <div>
          <h2 id="report-categories" className="km-panel-title">Cơ cấu doanh thu</h2>
          <p className="km-panel-meta km-admin-reports__chart-caption">Doanh thu sản phẩm theo danh mục</p>
        </div>
      </div>
      {total > 0 ? (
        <>
          <div className="km-admin-reports__donut" style={{
            backgroundImage: `conic-gradient(${segments.map(({ color, start, end }) => `${color} ${start}% ${end}%`).join(', ')})`,
          }}>
            <div><span>Tổng thu</span><strong>{formatVND(total)}</strong></div>
          </div>
          <ul className="km-admin-reports__segments">
            {segments.map(({ categoryId, categoryName, revenue, share, color }) => (
              <li key={categoryId}>
                <span><i aria-hidden="true" style={{ backgroundColor: color }} />{categoryName}</span>
                <span><strong>{formatVND(revenue)}</strong> <small>({PERCENT.format(share)})</small></span>
              </li>
            ))}
          </ul>
        </>
      ) : <p className="km-panel-meta km-admin-reports__empty">Chưa có doanh thu theo danh mục trong kỳ.</p>}
    </section>
  );
}

export default function AdminRevenueCharts({ period }) {
  const [report, setReport] = useState(null);
  const [error, setError] = useState('');
  const [retry, setRetry] = useState(0);
  const [weekly, setWeekly] = useState(false);

  useEffect(() => {
    let active = true;
    adminCategoryApi.getRevenueReport(period)
      .then((data) => { if (active) setReport(data); })
      .catch((err) => {
        if (active) setError(getFeatureErrorMessage(err, 'Không thể tải biểu đồ doanh thu.'));
      });
    return () => { active = false; };
  }, [period, retry]);

  if (error) {
    return <ErrorState title="Chưa thể tải biểu đồ doanh thu" message={error}
      onRetry={() => { setError(''); setRetry((key) => key + 1); }} />;
  }
  if (!report) return <Loading message="Đang tải biểu đồ doanh thu..." />;

  return (
    <div className="km-dashboard-split km-admin-reports__charts">
      <TrendChart daily={report.daily} weekly={weekly} setWeekly={setWeekly} />
      <CategoryChart categories={report.categories} />
    </div>
  );
}
