import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import customRequestApi from '../../api/customRequestApi';
import Loading from '../../components/Loading';
import EmptyState from '../../components/EmptyState';
import ErrorState from '../../components/ErrorState';
import PageNavigation from '../../components/PageNavigation';
import formatVND from '../../utils/formatVND';
import { formatDate } from '../../utils/formatDate';
import { customStatusLabels } from '../../utils/orderLabels';
import { getFeatureErrorMessage } from '../../utils/apiError';
import { toast } from '../../utils/toast';
import { draftNote, draftParts, MIN_CUSTOM_BUDGET, readCustomDraft } from '../../utils/chatCustomDraft';
import kitsImage from '../../assets/shop-kits.webp';
import switchesImage from '../../assets/shop-switches.webp';
import keycapsImage from '../../assets/shop-keycaps.webp';
import toolsImage from '../../assets/shop-tools.webp';
import '../../styles/auth.css';
import '../../styles/customer.css';

const MAX_NOTE_LENGTH = 1000;

function PartThumbImage({ src, fallback, alt, className }) {
  return (
    <img
      src={src || fallback}
      alt={alt}
      className={className}
      loading="lazy"
      onError={(e) => {
        if (fallback && !e.currentTarget.dataset.fallbackApplied) {
          e.currentTarget.dataset.fallbackApplied = '1';
          e.currentTarget.src = fallback;
        }
      }}
    />
  );
}

const LIST_STATUS_FILTERS = [
  { value: 'ALL', label: 'Tất cả' },
  { value: 'PENDING', label: 'Chờ tiếp nhận' },
  { value: 'QUOTED', label: 'Đã báo giá' },
  { value: 'ACCEPTED', label: 'Đã đồng ý' },
  { value: 'IN_PROGRESS', label: 'Đang lắp ráp' },
  { value: 'COMPLETED', label: 'Hoàn thành' },
  { value: 'CLOSED', label: 'Từ chối / Hủy' },
];

function matchesCustomFilter(req, filter) {
  if (filter === 'ALL') return true;
  if (filter === 'CLOSED') return req.status === 'REJECTED' || req.status === 'CANCELLED';
  return req.status === filter;
}

function PartPickerGrid({
  id,
  label,
  required = true,
  options,
  value,
  onChange,
  error,
  disabled,
  renderBadges,
  fallbackImage,
}) {
  return (
    <div className="km-field">
      <div className="km-label">
        {label} {required && <span className="km-required">*</span>}
      </div>
      <div
        id={id}
        className="km-part-grid"
        role="group"
        aria-label={label}
        aria-describedby={error ? `${id}-error` : undefined}
      >
        {options.map((part) => {
          const selected = String(part.productId) === String(value);
          const qty = part.quantity || 1;
          return (
            <button
              key={part.productId}
              type="button"
              className={`km-part-card ${selected ? 'km-part-card--active' : ''}`}
              aria-pressed={selected}
              disabled={disabled}
              onClick={() => onChange(String(part.productId))}
            >
              <div className="km-part-card-thumb">
                <PartThumbImage
                  src={part.imageUrl}
                  fallback={fallbackImage}
                  alt={part.name}
                />
                <span className="km-part-card-check" aria-hidden="true">
                  <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3">
                    <path d="M20 6 9 17l-5-5" strokeLinecap="round" strokeLinejoin="round" />
                  </svg>
                </span>
              </div>
              {renderBadges && (
                <div className="km-part-card-top">
                  <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                    {renderBadges(part)}
                  </div>
                </div>
              )}
              <div className="km-part-card-title">{part.name}</div>
              {qty > 1 && (
                <div className="km-part-card-meta km-tabular">
                  {formatVND(part.unitPrice)} × {qty}
                </div>
              )}
              <div className="km-part-card-price">{formatVND(part.unitPrice * qty)}</div>
            </button>
          );
        })}
      </div>
      {error && <p id={`${id}-error`} className="km-field-error">{error}</p>}
    </div>
  );
}

function customBadgeClass(status) {
  if (status === 'COMPLETED' || status === 'ACCEPTED') return 'km-badge km-badge--success';
  if (status === 'CANCELLED' || status === 'REJECTED') return 'km-badge km-badge--danger';
  if (status === 'QUOTED' || status === 'IN_PROGRESS') return 'km-badge km-badge--info';
  return 'km-badge km-badge--warning';
}

/**
 * Trang Custom phím của Customer (căn chỉnh theo thiết kế Stitch e5eda0cd & b33ce142).
 * Quy tắc: Ngân sách KHÔNG bắt buộc (≥ 500.000 ₫ nếu nhập), ghi chú ≤ 1000 ký tự,
 * tên/email/SĐT chỉ đọc từ tài khoản.
 */
export function CustomerCustomRequestsPage() {
  const location = useLocation();
  const reorderParts = location.state?.reorderParts;
  return (
    <CustomRequestsContent
      key={location.key}
      draft={reorderParts ? null : readCustomDraft(location.search)}
      reorderParts={reorderParts}
    />
  );
}

function CustomRequestsContent({ draft, reorderParts }) {
  const { user } = useAuth();
  const navigate = useNavigate();

  const [tab, setTab] = useState(draft || reorderParts ? 'create' : 'list');
  const [listStatusFilter, setListStatusFilter] = useState('ALL');
  const [requests, setRequests] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [catalog, setCatalog] = useState({ options: null, error: '' });
  const [catalogRevision, setCatalogRevision] = useState(0);
  const pendingDraft = useRef(draft);
  const pendingReorder = useRef(reorderParts);

  // Form state
  const [form, setForm] = useState({
    kitProductId: '',
    switchProductId: '',
    keycapProductId: '',
    stabilizerProductId: '',
    budget: draft?.budget ?? '',
    note: draftNote(draft),
  });
  const [formErrors, setFormErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);

  const kits = catalog.options ?? [];
  const kitOption = kits.find((option) => option.kit.productId === Number(form.kitProductId));
  const switchOption = kitOption?.switches.find((part) => part.productId === Number(form.switchProductId));
  const keycapOption = kitOption?.keycaps.find((part) => part.productId === Number(form.keycapProductId));
  const stabilizerOption = kitOption?.stabilizers.find((part) => part.productId === Number(form.stabilizerProductId));
  const subtotal = [kitOption?.kit, switchOption, keycapOption, stabilizerOption]
    .reduce((sum, part) => sum + (part ? part.unitPrice * part.quantity : 0), 0);
  const selectedParts = [
    { key: 'Kit', part: kitOption?.kit, fallback: kitsImage },
    { key: 'Switch', part: switchOption, fallback: switchesImage },
    { key: 'Keycap', part: keycapOption, fallback: keycapsImage },
    ...(!kitOption || !kitOption.stabilizersIncluded
      ? [{ key: 'Stabilizer', part: stabilizerOption, fallback: toolsImage }]
      : []),
  ];
  const selectedCount = selectedParts.filter((item) => Boolean(item.part)).length;
  const filteredRequests = requests.filter((req) => matchesCustomFilter(req, listStatusFilter));

  useEffect(() => {
    if (tab !== 'create') return;
    let active = true;
    customRequestApi.listComponents().then((options) => {
      if (!active) return;
      setCatalog({ options, error: '' });
      if (pendingDraft.current) {
        const parts = draftParts(pendingDraft.current, options);
        pendingDraft.current = null;
        setForm((current) => ({ ...current, ...parts }));
      }
      if (pendingReorder.current) {
        const oldParts = pendingReorder.current;
        pendingReorder.current = null;
        const kit = options.find((option) => option.kit.productId === oldParts.KIT);
        const match = (choices, id) => String(choices?.find((part) => part.productId === id)?.productId ?? '');
        setForm((current) => ({
          ...current,
          kitProductId: String(kit?.kit.productId ?? ''),
          switchProductId: match(kit?.switches, oldParts.SWITCH),
          keycapProductId: match(kit?.keycaps, oldParts.KEYCAP),
          stabilizerProductId: match(kit?.stabilizers, oldParts.STABILIZER),
        }));
      }
    }).catch((err) => {
      if (active) setCatalog({ options: null, error: getFeatureErrorMessage(err, 'Không thể tải linh kiện.') });
    });
    return () => { active = false; };
  }, [tab, catalogRevision]);

  const reloadCatalog = () => {
    setCatalog({ options: null, error: '' });
    setCatalogRevision((current) => current + 1);
  };

  const updatePart = (field, value) => {
    setForm((current) => ({ ...current, [field]: value }));
    setFormErrors((current) => ({ ...current, [field]: '' }));
  };

  const updateKit = (kitProductId) => {
    setForm((current) => ({ ...current, kitProductId, switchProductId: '', keycapProductId: '', stabilizerProductId: '' }));
    setFormErrors((current) => ({ ...current, kitProductId: '', switchProductId: '', keycapProductId: '', stabilizerProductId: '' }));
  };

  useEffect(() => {
    if (tab !== 'list') return;
    let active = true;
    customRequestApi
      .listMine(page)
      .then((res) => {
        if (active) {
          setRequests(res?.content ?? []);
          setTotalPages(res?.totalPages ?? 0);
          setError('');
        }
      })
      .catch((err) => {
        if (active) {
          setError(getFeatureErrorMessage(err, 'Không thể tải danh sách yêu cầu Custom.'));
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [tab, page, reloadKey]);

  const validateForm = () => {
    const next = {};
    if (!kitOption) next.kitProductId = 'Vui lòng chọn kit còn hàng.';
    if (kitOption && !switchOption) next.switchProductId = 'Vui lòng chọn switch tương thích.';
    if (kitOption && !keycapOption) next.keycapProductId = 'Vui lòng chọn bộ keycap tương thích.';
    if (kitOption && !kitOption.stabilizersIncluded && !stabilizerOption) {
      next.stabilizerProductId = 'Vui lòng chọn stabilizer tương thích.';
    }

    if (form.budget !== '') {
      const budgetNum = Number(form.budget);
      if (Number.isNaN(budgetNum) || budgetNum < MIN_CUSTOM_BUDGET) {
        next.budget = 'Ngân sách dự kiến phải từ 500.000 ₫ trở lên (hoặc để trống).';
      }
    }

    if (form.note.length > MAX_NOTE_LENGTH) {
      next.note = `Ghi chú không được vượt quá ${MAX_NOTE_LENGTH} ký tự.`;
    }

    setFormErrors(next);
    return Object.keys(next).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!validateForm()) return;

    setSubmitting(true);
    try {
      const created = await customRequestApi.create({
        kitProductId: kitOption.kit.productId,
        switchProductId: switchOption.productId,
        keycapProductId: keycapOption.productId,
        stabilizerProductId: stabilizerOption?.productId ?? null,
        budget: form.budget !== '' ? Number(form.budget) : null,
        note: form.note.trim() || null,
      });
      toast.success('Đã gửi yêu cầu Custom thành công!');
      if (created?.id) {
        navigate(`/customer/custom-requests/${created.id}`);
      } else {
        setTab('list');
        setLoading(true);
        setReloadKey((k) => k + 1);
      }
    } catch (err) {
      toast.error(getFeatureErrorMessage(err, 'Không thể gửi yêu cầu Custom.'));
      if ([400, 409].includes(err?.response?.status)) reloadCatalog();
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-end', flexWrap: 'wrap', gap: 'var(--space-4)' }}>
        <div>
          <h1 className="km-page-title">Custom phím</h1>
          <p className="km-auth-subtitle">
            Cùng KeyMech tạo nên bộ bàn phím mang dấu ấn riêng của bạn.
          </p>
        </div>

        <div className="km-order-filter-pills" role="tablist" aria-label="Chuyển mục Custom phím">
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'create'}
            className={`km-order-pill-btn ${tab === 'create' ? 'active' : ''}`}
            onClick={() => setTab('create')}
          >
            Gửi yêu cầu mới
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'list'}
            className={`km-order-pill-btn ${tab === 'list' ? 'active' : ''}`}
            onClick={() => {
              setTab('list');
              setListStatusFilter('ALL');
              setLoading(true);
              setReloadKey((k) => k + 1);
            }}
          >
            Yêu cầu của tôi
          </button>
        </div>
      </div>

      {tab === 'create' ? (
        <>
          <div className="km-account-readonly-bar">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" style={{ color: 'var(--color-primary)', flexShrink: 0 }} aria-hidden="true">
              <rect x="3" y="11" width="18" height="11" rx="2" />
              <path d="M7 11V7a5 5 0 0 1 10 0v4" />
            </svg>
            <strong style={{ fontSize: 'var(--text-xs)', textTransform: 'uppercase', letterSpacing: '0.03em', color: 'var(--color-text-muted)' }}>
              Thông tin tài khoản • Chỉ đọc:
            </strong>
            <span>{[user?.fullName, user?.email, user?.phone].filter(Boolean).join('  •  ')}</span>
          </div>

          <form className="km-custom-builder-grid" onSubmit={handleSubmit} noValidate>
            <div className="km-account-card">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 'var(--space-3)' }}>
                <div>
                  <h2>Cấu hình mong muốn</h2>
                  <p className="km-field-hint">Các trường có dấu * là bắt buộc.</p>
                </div>
                <button
                  type="button"
                  className="km-btn km-btn-soft km-btn-sm"
                  onClick={() => window.dispatchEvent(new Event('keymech:chat-compatibility'))}
                >
                  Hỏi về tương thích
                </button>
              </div>

              {reorderParts && (
                <p className="km-alert-info">
                  Kiểm tra cấu hình mua lại, chọn các linh kiện còn thiếu và gửi yêu cầu báo giá mới.
                </p>
              )}
              {catalog.error ? (
                <ErrorState title="Lỗi tải linh kiện" message={catalog.error} onRetry={reloadCatalog} />
              ) : catalog.options === null ? (
                <Loading message="Đang tải linh kiện..." />
              ) : kits.length === 0 ? (
                <p className="km-field-hint" role="status">Shop hiện chưa có bộ linh kiện tương thích và đủ hàng để gửi yêu cầu.</p>
              ) : (
                <>
                  <section className="km-step-section">
                    <div className="km-step-section-head">
                      <div className="km-step-title-group">
                        <span className="km-step-num" aria-hidden="true">1</span>
                        <strong>Chọn Kit bàn phím</strong>
                      </div>
                      <span className="km-field-hint">{kits.length} lựa chọn khả dụng</span>
                    </div>
                    <PartPickerGrid
                      id="custom-kit"
                      label="Kit bàn phím"
                      fallbackImage={kitsImage}
                      options={kits.map((option) => ({
                        ...option.kit,
                        layout: option.layout,
                        hotSwap: option.hotSwap,
                      }))}
                      value={kitOption ? form.kitProductId : ''}
                      onChange={updateKit}
                      error={formErrors.kitProductId}
                      disabled={submitting}
                      renderBadges={(part) => (
                        <>
                          {part.layout && <span className="km-badge km-badge--info">{part.layout}</span>}
                          {part.hotSwap && <span className="km-badge km-badge--neutral">Hot-swap</span>}
                        </>
                      )}
                    />
                  </section>

                  {kitOption && (
                    <>
                      <div className="km-alert-info">
                        <strong>Thông số Kit {kitOption.layout}:</strong> Vỏ, plate và PCB đi kèm kit.
                        {kitOption.hotSwap && ' PCB hot-swap cho phép thay switch tương thích mà không cần hàn.'}
                        {kitOption.stabilizersIncluded && ' Kit đã có sẵn stabilizer.'}
                      </div>

                      <section className="km-step-section">
                        <div className="km-step-section-head">
                          <div className="km-step-title-group">
                            <span className="km-step-num" aria-hidden="true">2</span>
                            <strong>Chọn Switch cơ học</strong>
                          </div>
                          <span className="km-field-hint">{kitOption.switches.length} lựa chọn</span>
                        </div>
                        <PartPickerGrid
                          id="custom-switch"
                          label="Switch"
                          fallbackImage={switchesImage}
                          options={kitOption.switches}
                          value={switchOption ? form.switchProductId : ''}
                          onChange={(value) => updatePart('switchProductId', value)}
                          error={formErrors.switchProductId}
                          disabled={submitting}
                        />
                      </section>

                      <section className="km-step-section">
                        <div className="km-step-section-head">
                          <div className="km-step-title-group">
                            <span className="km-step-num" aria-hidden="true">3</span>
                            <strong>Chọn Bộ keycap{!kitOption.stabilizersIncluded ? ' & Stabilizer' : ''}</strong>
                          </div>
                        </div>
                        <PartPickerGrid
                          id="custom-keycap"
                          label="Bộ keycap"
                          fallbackImage={keycapsImage}
                          options={kitOption.keycaps}
                          value={keycapOption ? form.keycapProductId : ''}
                          onChange={(value) => updatePart('keycapProductId', value)}
                          error={formErrors.keycapProductId}
                          disabled={submitting}
                        />
                        {!kitOption.stabilizersIncluded && (
                          <PartPickerGrid
                            id="custom-stabilizer"
                            label="Stabilizer"
                            fallbackImage={toolsImage}
                            options={kitOption.stabilizers}
                            value={stabilizerOption ? form.stabilizerProductId : ''}
                            onChange={(value) => updatePart('stabilizerProductId', value)}
                            error={formErrors.stabilizerProductId}
                            disabled={submitting}
                          />
                        )}
                      </section>
                    </>
                  )}

                  <section className="km-step-section">
                    <div className="km-step-section-head">
                      <div className="km-step-title-group">
                        <span className="km-step-num" aria-hidden="true">{kitOption ? 4 : 2}</span>
                        <strong>Ngân sách &amp; Ghi chú (tùy chọn)</strong>
                      </div>
                    </div>

                    <div className="km-field">
                      <label htmlFor="custom-budget" className="km-label">
                        Ngân sách dự kiến (₫) — tùy chọn
                      </label>
                      <input
                        id="custom-budget"
                        type="number"
                        min={MIN_CUSTOM_BUDGET}
                        step={50000}
                        className={`km-input ${formErrors.budget ? 'km-input--error' : ''}`}
                        placeholder="Từ 500.000 ₫ (không bắt buộc)"
                        value={form.budget}
                        onChange={(e) => {
                          setForm((p) => ({ ...p, budget: e.target.value }));
                          if (formErrors.budget) setFormErrors((p) => ({ ...p, budget: '' }));
                        }}
                      />
                      {formErrors.budget && <p className="km-field-error">{formErrors.budget}</p>}
                    </div>

                    <div className="km-field">
                      <label htmlFor="custom-note" className="km-label">
                        Ghi chú thêm ({form.note.length}/{MAX_NOTE_LENGTH})
                      </label>
                      <textarea
                        id="custom-note"
                        rows={4}
                        maxLength={MAX_NOTE_LENGTH}
                        className={`km-textarea ${formErrors.note ? 'km-input--error' : ''}`}
                        aria-describedby="custom-note-hint"
                        placeholder="Ví dụ: Muốn gõ êm và dễ thay switch."
                        value={form.note}
                        onChange={(e) => setForm((p) => ({ ...p, note: e.target.value }))}
                      />
                      <p id="custom-note-hint" className="km-field-hint">
                        Ghi thêm nhu cầu về âm thanh hoặc cách lắp để nhân viên xem khi báo giá.
                      </p>
                      {formErrors.note && <p className="km-field-error">{formErrors.note}</p>}
                    </div>
                  </section>
                </>
              )}
            </div>

            <aside className="km-custom-summary-sticky" aria-label="Tóm tắt cấu hình của bạn">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
                <h2 style={{ fontSize: 'var(--text-lg)', fontWeight: 700, margin: 0 }}>
                  Cấu hình của bạn
                </h2>
                <span className="km-badge km-badge--info">
                  {selectedCount}/{selectedParts.length} mục
                </span>
              </div>

              <ul className="km-spec-list">
                {selectedParts.map(({ key, part, fallback }) => (
                  <li key={key} className="km-spec-line" style={{ padding: '8px 10px' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px', minWidth: 0, flex: 1 }}>
                      {part && (
                        <PartThumbImage
                          src={part.imageUrl}
                          fallback={fallback}
                          alt=""
                          className="km-summary-mini-thumb"
                        />
                      )}
                      <div style={{ minWidth: 0 }}>
                        <div className="km-spec-meta">{key}</div>
                        <div className="km-spec-name" style={{ fontSize: 'var(--text-xs)' }}>
                          {part ? part.name : 'Chưa chọn'}
                        </div>
                      </div>
                    </div>
                    <strong className="km-spec-line-total km-tabular" style={{ fontSize: 'var(--text-xs)' }}>
                      {part ? formatVND(part.unitPrice * (part.quantity || 1)) : '—'}
                    </strong>
                  </li>
                ))}
              </ul>

              <div className="km-spec-subtotal" aria-live="polite">
                <span>Tạm tính linh kiện</span>
                <strong className="km-tabular">{formatVND(subtotal)}</strong>
              </div>

              <button
                type="submit"
                className="km-btn km-btn-primary km-btn-full"
                style={{ height: '46px' }}
                disabled={submitting || kits.length === 0}
              >
                {submitting ? 'Đang gửi yêu cầu...' : 'Gửi yêu cầu Custom →'}
              </button>

              <p className="km-field-hint">
                Nhân viên KeyMech sẽ kiểm tra độ tương thích và gửi báo giá chi tiết trước khi lắp ráp.
              </p>
            </aside>
          </form>
        </>
      ) : loading ? (
        <Loading message="Đang tải yêu cầu Custom..." />
      ) : error ? (
        <ErrorState
          title="Lỗi tải yêu cầu Custom"
          message={error}
          onRetry={() => {
            setLoading(true);
            setError('');
            setReloadKey((k) => k + 1);
          }}
        />
      ) : requests.length === 0 ? (
        <EmptyState
          title="Chưa có yêu cầu Custom nào"
          description="Bạn có thể gửi yêu cầu cấu hình bàn phím riêng để nhận báo giá từ đội ngũ KeyMech."
          actionText="Gửi yêu cầu mới"
          onAction={() => setTab('create')}
        />
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-4)' }}>
          <div>
            <div className="km-order-filter-pills" role="group" aria-label="Lọc trạng thái yêu cầu Custom">
              {LIST_STATUS_FILTERS.map((item) => {
                const count = requests.filter((r) => matchesCustomFilter(r, item.value)).length;
                const isActive = listStatusFilter === item.value;
                return (
                  <button
                    key={item.value}
                    type="button"
                    aria-pressed={isActive}
                    className={`km-order-pill-btn ${isActive ? 'active' : ''}`}
                    onClick={() => setListStatusFilter(item.value)}
                  >
                    {item.label} ({count})
                  </button>
                );
              })}
            </div>
            {totalPages > 1 && listStatusFilter !== 'ALL' && (
              <p className="km-field-hint" style={{ marginTop: '6px' }}>
                Đang lọc trên trang hiện tại.
              </p>
            )}
          </div>

          {filteredRequests.length === 0 ? (
            <EmptyState
              title="Không có yêu cầu nào ở trạng thái này"
              description="Thử chọn trạng thái khác hoặc xem tất cả yêu cầu của bạn."
              actionText="Xem tất cả yêu cầu"
              onAction={() => setListStatusFilter('ALL')}
            />
          ) : (
            filteredRequests.map((req) => (
              <article key={req.id} className="km-account-card">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 'var(--text-lg)' }}>
                      {req.requestCode || `CUS-${req.id}`}
                    </div>
                    <div className="km-field-hint">
                      Ngày gửi: {formatDate(req.createdAt)}
                      {[req.layout, req.switchType, req.switchName].filter(Boolean).length > 0 &&
                        ` • ${[req.layout, req.switchType, req.switchName].filter(Boolean).join(' • ')}`}
                    </div>
                  </div>
                  <span className={customBadgeClass(req.status)}>
                    <span className="km-badge-dot" aria-hidden="true" />
                    {customStatusLabels[req.status] || req.status}
                  </span>
                </div>

                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px', paddingTop: '10px', borderTop: '1px solid var(--color-border-subtle)' }}>
                  <div style={{ fontWeight: 600 }} className="km-tabular">
                    {req.quotedPrice
                      ? `Báo giá: ${formatVND(req.quotedPrice)}`
                      : req.budget
                        ? `Ngân sách: ${formatVND(req.budget)}`
                        : 'Chưa có báo giá'}
                  </div>
                  <Link to={`/customer/custom-requests/${req.id}`} className="km-btn km-btn-soft km-btn-sm">
                    Xem chi tiết
                  </Link>
                </div>
              </article>
            ))
          )}

          <PageNavigation
            page={page}
            totalPages={totalPages}
            label="Phân trang yêu cầu của tôi"
            onChange={(next) => {
              setListStatusFilter('ALL');
              setLoading(true);
              setPage(next);
            }}
          />
        </div>
      )}
    </>
  );
}

export default CustomerCustomRequestsPage;
