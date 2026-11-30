import { useEffect, useState } from 'react';
import adminCategoryApi from '../../api/adminCategoryApi';
import ErrorState from '../../components/ErrorState';
import Loading from '../../components/Loading';
import { getFeatureErrorMessage } from '../../utils/apiError';
import formatVND from '../../utils/formatVND';

const PERCENT = new Intl.NumberFormat('vi-VN', { style: 'percent', maximumFractionDigits: 1 });
const COMPACT_NUMBER = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 });
const CATEGORY_COLORS = ['var(--color-primary)', '#397ceb', '#07845c', '#b96502', '#7744b7', '#087c91'];
const CHART = { left: 58, right: 544, top: 20, bottom: 182 };
const PLOT_INSET = 18;

function formatDayMonth(isoDate) {
  const date = new Date(isoDate);
  const day = String(date.getUTCDate()).padStart(2, '0');
  const month = String(date.getUTCMonth() + 1).padStart(2, '0');
  return `${day}/${month}`;
}

function formatWeekTick(point) {
  if (!point.endDate || point.endDate === point.date) {
    return formatDayMonth(point.date);
  }
  const start = new Date(point.date);
  const end = new Date(point.endDate);
  const sDay = String(start.getUTCDate()).padStart(2, '0');
  const sMonth = String(start.getUTCMonth() + 1).padStart(2, '0');
  const eDay = String(end.getUTCDate()).padStart(2, '0');
  const eMonth = String(end.getUTCMonth() + 1).padStart(2, '0');
  return sMonth === eMonth ? `${sDay}–${eDay}/${eMonth}` : `${sDay}/${sMonth}–${eDay}/${eMonth}`;
}

function formatCompactVND(value) {
  const num = Number(value) || 0;
  if (num === 0) return '0';
  if (num >= 1_000_000_000) return `${COMPACT_NUMBER.format(num / 1_000_000_000)} tỷ`;
  if (num >= 1_000_000) return `${COMPACT_NUMBER.format(num / 1_000_000)} tr`;
  if (num >= 1_000) return `${Math.round(num / 1_000).toLocaleString('vi-VN')}k`;
  return String(Math.round(num));
}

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

function EmptyChartBox({ icon, message }) {
  return (
    <div className="km-admin-reports__empty-box">
      <div className="km-admin-reports__empty-icon" aria-hidden="true">
        {icon}
      </div>
      <p className="km-panel-meta km-admin-reports__empty">{message}</p>
    </div>
  );
}

function TrendChart({ daily, weekly, setWeekly }) {
  const [hoveredIndex, setHoveredIndex] = useState(null);
  const [pinnedIndex, setPinnedIndex] = useState(null);

  const series = weekly ? weekTotals(daily) : daily;
  const hasData = series.some((point) => Number(point.revenue) > 0 || point.orderCount > 0);
  const rawMaxRevenue = Math.max(0, ...series.map((point) => Number(point.revenue) || 0));
  const maxRevenue = rawMaxRevenue > 0 ? rawMaxRevenue : 1;
  const maxOrders = Math.max(1, ...series.map((point) => point.orderCount || 0));

  const plotLeft = CHART.left + PLOT_INSET;
  const plotRight = CHART.right - PLOT_INSET;
  const height = CHART.bottom - CHART.top;

  const points = series.map((point, index) => ({
    ...point,
    x: series.length === 1
      ? (plotLeft + plotRight) / 2
      : plotLeft + ((plotRight - plotLeft) * index) / (series.length - 1),
    revenueY: CHART.bottom - (height * (Number(point.revenue) || 0)) / maxRevenue,
    ordersY: CHART.bottom - (height * (point.orderCount || 0)) / maxOrders,
  }));

  const activeIndex = hoveredIndex ?? pinnedIndex;
  const active = activeIndex !== null ? points[activeIndex] : null;
  const revenueLine = points.map((point) => `${point.x},${point.revenueY}`).join(' ');

  const slotWidth = series.length > 1 ? (plotRight - plotLeft) / (series.length - 1) : 64;
  const barWidth = Math.max(8, Math.min(28, slotWidth * 0.48));
  const lastIndex = points.length - 1;
  const labelStep = series.length <= 7 ? 1 : Math.ceil(points.length / 5);

  const pointRangeLabel = (point) => {
    const first = formatDayMonth(point.date);
    return point.endDate && point.endDate !== point.date
      ? `${first} – ${formatDayMonth(point.endDate)}`
      : first;
  };

  const yTicks = [0, 0.25, 0.5, 0.75, 1];

  return (
    <section className="km-panel" aria-labelledby="report-trend">
      <div className="km-panel-header">
        <div>
          <h2 id="report-trend" className="km-panel-title">
            Biểu đồ xu hướng Doanh thu &amp; Đơn hàng
          </h2>
          <p className="km-panel-meta km-admin-reports__chart-caption">
            Doanh thu PAID và số đơn phát sinh theo {weekly ? 'tuần' : 'ngày'} đặt hàng
          </p>
        </div>
        {daily.length > 1 && (
          <div className="km-filter-pills" role="group" aria-label="Độ chi tiết biểu đồ">
            <button
              type="button"
              className={`km-pill-btn ${!weekly ? 'active' : ''}`}
              aria-pressed={!weekly}
              onClick={() => {
                setHoveredIndex(null);
                setPinnedIndex(null);
                setWeekly(false);
              }}
            >
              Ngày
            </button>
            <button
              type="button"
              className={`km-pill-btn ${weekly ? 'active' : ''}`}
              aria-pressed={weekly}
              onClick={() => {
                setHoveredIndex(null);
                setPinnedIndex(null);
                setWeekly(true);
              }}
            >
              Tuần
            </button>
          </div>
        )}
      </div>

      {hasData ? (
        <>
          <div className="km-admin-reports__chart-legend">
            <span>
              <i className="km-admin-reports__legend-line" aria-hidden="true" />
              Doanh thu (₫)
            </span>
            <span>
              <i className="km-admin-reports__legend-bar" aria-hidden="true" />
              Số đơn
            </span>
          </div>

          <svg
            className="km-admin-reports__trend"
            viewBox="0 0 560 214"
            role="group"
            aria-label="Doanh thu và số đơn theo kỳ"
            onPointerLeave={() => setHoveredIndex(null)}
          >
            {yTicks.map((ratio) => {
              const y = CHART.bottom - height * ratio;
              const labelText = rawMaxRevenue > 0 ? formatCompactVND(rawMaxRevenue * ratio) : (ratio === 0 ? '0' : '');
              return (
                <g key={ratio}>
                  <line
                    x1={CHART.left}
                    x2={CHART.right}
                    y1={y}
                    y2={y}
                    className={`km-admin-reports__gridline ${ratio === 0 ? 'is-baseline' : ''}`}
                  />
                  {labelText && (
                    <text
                      x={CHART.left - 8}
                      y={y + 4}
                      textAnchor="end"
                      className="km-admin-reports__y-label"
                    >
                      {labelText}
                    </text>
                  )}
                </g>
              );
            })}

            {points.map((point, index) => {
              if (!point.orderCount) return null;
              const barHeight = Math.max(4, CHART.bottom - point.ordersY);
              return (
                <rect
                  key={`bar-${point.date}`}
                  x={point.x - barWidth / 2}
                  y={CHART.bottom - barHeight}
                  width={barWidth}
                  height={barHeight}
                  rx={Math.min(4, barWidth / 2)}
                  className={`km-admin-reports__orders-bar ${index === activeIndex ? 'is-active' : ''}`}
                  aria-hidden="true"
                />
              );
            })}

            {points.length > 1 && (
              <polygon
                points={`${points[0].x},${CHART.bottom} ${revenueLine} ${points.at(-1).x},${CHART.bottom}`}
                className="km-admin-reports__revenue-area"
              />
            )}

            {points.length > 1 && (
              <polyline points={revenueLine} className="km-admin-reports__revenue-line" />
            )}

            {active && (
              <line
                x1={active.x}
                x2={active.x}
                y1={CHART.top}
                y2={CHART.bottom}
                className="km-admin-reports__crosshair"
                aria-hidden="true"
              />
            )}

            {points.map((point, index) => {
              const hasValue = Number(point.revenue) > 0 || point.orderCount > 0;
              const isActive = index === activeIndex;
              const showTick =
                series.length <= 7
                || index === 0
                || index === lastIndex
                || (index % labelStep === 0 && lastIndex - index >= Math.ceil(labelStep / 2));

              const prevX = index === 0 ? CHART.left : (points[index - 1].x + point.x) / 2;
              const nextX = index === lastIndex ? CHART.right : (point.x + points[index + 1].x) / 2;

              return (
                <g key={point.date}>
                  {(hasValue || isActive) && (
                    <>
                      {isActive && (
                        <circle
                          cx={point.x}
                          cy={point.revenueY}
                          r="9"
                          className="km-admin-reports__revenue-halo"
                          aria-hidden="true"
                        />
                      )}
                      <circle
                        cx={point.x}
                        cy={point.revenueY}
                        r={isActive ? '5' : '4'}
                        className={`km-admin-reports__revenue-dot ${isActive ? 'is-active' : ''}`}
                        aria-hidden="true"
                      />
                    </>
                  )}

                  {showTick && (
                    <text
                      x={point.x}
                      y="204"
                      textAnchor="middle"
                      className={`km-admin-reports__x-label ${isActive ? 'is-active' : ''}`}
                    >
                      {weekly ? formatWeekTick(point) : formatDayMonth(point.date)}
                    </text>
                  )}

                  <rect
                    x={prevX}
                    y={CHART.top}
                    width={Math.max(12, nextX - prevX)}
                    height={height + 24}
                    className="km-admin-reports__hit-zone"
                    tabIndex={0}
                    role="button"
                    aria-pressed={pinnedIndex === index}
                    aria-label={`${pointRangeLabel(point)}: ${formatVND(point.revenue)}, ${point.orderCount} đơn`}
                    onPointerEnter={() => setHoveredIndex(index)}
                    onMouseEnter={() => setHoveredIndex(index)}
                    onClick={() => setPinnedIndex((prev) => (prev === index ? null : index))}
                    onFocus={() => setHoveredIndex(index)}
                    onBlur={() => setHoveredIndex(null)}
                  >
                    <title>{`${pointRangeLabel(point)} · ${formatVND(point.revenue)} · ${point.orderCount} đơn`}</title>
                  </rect>
                </g>
              );
            })}
          </svg>

          <div className="km-admin-reports__chart-detail" aria-live="polite">
            {active ? (
              <>
                <span className="km-admin-reports__detail-date">{pointRangeLabel(active)}</span>
                <span className="km-admin-reports__detail-metrics">
                  <strong>{formatVND(active.revenue)}</strong>
                  <span aria-hidden="true">·</span>
                  <span>{active.orderCount} đơn</span>
                </span>
              </>
            ) : (
              <span className="km-panel-meta">Di chuột hoặc chạm vào biểu đồ để xem chi tiết từng mốc.</span>
            )}
          </div>
        </>
      ) : (
        <EmptyChartBox
          message="Chưa có đơn hàng trong kỳ."
          icon={(
            <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75">
              <path d="M3 3v18h18" strokeLinecap="round" />
              <path d="M7 15l4-4 4 3 5-6" strokeLinecap="round" strokeLinejoin="round" />
            </svg>
          )}
        />
      )}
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
        <div className="km-admin-reports__category-body">
          <div
            className="km-admin-reports__donut"
            style={{
              backgroundImage: `conic-gradient(${segments.map(({ color, start, end }) => `${color} ${start}% ${end}%`).join(', ')})`,
            }}
          >
            <div>
              <span>Tổng thu</span>
              <strong className="km-admin-reports__donut-total">{formatVND(total)}</strong>
            </div>
          </div>
          <ul className="km-admin-reports__segments">
            {segments.map(({ categoryId, categoryName, revenue, share, color }) => (
              <li key={categoryId}>
                <span><i aria-hidden="true" style={{ backgroundColor: color }} />{categoryName}</span>
                <span><strong>{formatVND(revenue)}</strong> <small>({PERCENT.format(share)})</small></span>
              </li>
            ))}
          </ul>
        </div>
      ) : (
        <EmptyChartBox
          message="Chưa có doanh thu theo danh mục trong kỳ."
          icon={(
            <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75">
              <path d="M21.21 15.89A10 10 0 1 1 8 2.83" strokeLinecap="round" />
              <path d="M22 12A10 10 0 0 0 12 2v10z" strokeLinecap="round" strokeLinejoin="round" />
            </svg>
          )}
        />
      )}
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
    return (
      <ErrorState
        title="Chưa thể tải biểu đồ doanh thu"
        message={error}
        onRetry={() => { setError(''); setRetry((key) => key + 1); }}
      />
    );
  }
  if (!report) return <Loading message="Đang tải biểu đồ doanh thu..." />;

  return (
    <div className="km-dashboard-split km-admin-reports__charts">
      <TrendChart daily={report.daily} weekly={weekly} setWeekly={setWeekly} />
      <CategoryChart categories={report.categories} />
    </div>
  );
}
