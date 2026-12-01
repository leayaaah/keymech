import { useEffect, useState } from 'react';
import adminCategoryApi from '../../api/adminCategoryApi';
import Loading from '../../components/Loading';
import EmptyState from '../../components/EmptyState';
import ErrorState from '../../components/ErrorState';
import { getFeatureErrorMessage } from '../../utils/apiError';
import { toast } from '../../utils/toast';
import '../../styles/auth.css';
import '../../styles/customer.css';
import '../../styles/portal.css';

function toSlug(str) {
  return str
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'd')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/(^-|-$)/g, '');
}

const STATUS_FILTERS = [
  { value: 'ALL', label: 'Tất cả' },
  { value: 'ACTIVE', label: 'Đang hiện' },
  { value: 'HIDDEN', label: 'Đã ẩn' },
];

/**
 * Trang Quản lý danh mục Admin (căn chỉnh theo Stitch).
 * - Tên và slug không trùng.
 * - Không thể ẩn danh mục khi còn sản phẩm ACTIVE (409 CATEGORY_NOT_EMPTY -> Modal "Không thể ẩn danh mục").
 */
export function AdminCategoriesPage() {
  const [categories, setCategories] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  const [searchTerm, setSearchTerm] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [editor, setEditor] = useState(null); // null | { name, slug }
  const [saving, setSaving] = useState(false);
  const [blockedModal, setBlockedModal] = useState(null); // string message on 409

  useEffect(() => {
    let active = true;
    adminCategoryApi
      .list()
      .then((res) => {
        if (active) {
          setCategories(Array.isArray(res) ? res : res?.content ?? []);
          setError('');
        }
      })
      .catch((err) => {
        if (active) {
          setError(getFeatureErrorMessage(err, 'Không thể tải danh sách danh mục.'));
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [reloadKey]);

  const activeCount = categories.filter((c) => c.status === 'ACTIVE').length;
  const hiddenCount = categories.length - activeCount;

  const filteredCategories = categories.filter((cat) => {
    const matchesStatus = statusFilter === 'ALL' || cat.status === statusFilter;
    const q = searchTerm.trim().toLowerCase();
    const matchesQuery =
      !q ||
      (cat.name || '').toLowerCase().includes(q) ||
      (cat.slug || '').toLowerCase().includes(q);
    return matchesStatus && matchesQuery;
  });

  const handleCreate = async (e) => {
    e.preventDefault();
    const name = editor.name.trim();
    const slug = (editor.slug.trim() || toSlug(name)).toLowerCase();
    if (!name || !slug) {
      toast.error('Vui lòng nhập đầy đủ tên và slug danh mục.');
      return;
    }

    setSaving(true);
    try {
      await adminCategoryApi.create({ name, slug });
      toast.success('Đã thêm danh mục mới.');
      setEditor(null);
      setLoading(true);
      setReloadKey((k) => k + 1);
    } catch (err) {
      toast.error(getFeatureErrorMessage(err, 'Không thể lưu danh mục (tên hoặc slug có thể bị trùng).'));
    } finally {
      setSaving(false);
    }
  };

  const handleToggle = async (cat) => {
    const nextStatus = cat.status === 'ACTIVE' ? 'HIDDEN' : 'ACTIVE';
    setSaving(true);
    try {
      const updated = await adminCategoryApi.toggleVisibility(cat.id, nextStatus);
      setCategories((prev) =>
        prev.map((c) => (c.id === cat.id ? { ...c, status: updated?.status || nextStatus } : c))
      );
      toast.success(
        nextStatus === 'HIDDEN'
          ? `Đã ẩn danh mục "${cat.name}".`
          : `Đã hiển thị lại danh mục "${cat.name}".`
      );
    } catch (err) {
      const errCode = err?.response?.data?.error;
      if (err?.response?.status === 409 && (errCode === 'CATEGORY_NOT_EMPTY' || !errCode)) {
        setBlockedModal(
          err?.response?.data?.message ||
            `Không thể ẩn danh mục "${cat.name}" vì vẫn còn sản phẩm đang hiển thị.`
        );
      } else {
        toast.error(getFeatureErrorMessage(err, 'Không thể cập nhật trạng thái danh mục.'));
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <div className="km-portal-top">
        <div>
          <h1 className="km-portal-title">Quản lý danh mục sản phẩm</h1>
          <p className="km-portal-subtitle">
            Thêm mới và kiểm soát trạng thái hiển thị danh mục trên cửa hàng (không xóa vật lý).
          </p>
        </div>
        <button
          type="button"
          className="km-btn km-btn-primary"
          onClick={() => setEditor({ name: '', slug: '' })}
        >
          + Thêm danh mục mới
        </button>
      </div>

      {!loading && !error && categories.length > 0 && (
        <>
          <div className="km-stat-grid">
            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">Tổng danh mục</span>
                <span className="km-stat-icon km-stat-icon--primary" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M4 6h16M4 12h16M4 18h10" strokeLinecap="round" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{categories.length}</strong>
              <span className="km-stat-sub">Nhóm sản phẩm đang lưu trữ</span>
            </article>

            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">Đang hiển thị</span>
                <span className="km-stat-icon km-stat-icon--success" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7Z" />
                    <circle cx="12" cy="12" r="3" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{activeCount}</strong>
              <span className="km-stat-sub">Khả dụng cho cửa hàng &amp; Staff thêm sản phẩm</span>
            </article>

            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">Đã ẩn</span>
                <span className="km-stat-icon km-stat-icon--neutral" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M9.88 9.88a3 3 0 1 0 4.24 4.24" />
                    <path d="M2 2l20 20" strokeLinecap="round" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{hiddenCount}</strong>
              <span className="km-stat-sub">Ẩn khỏi bộ lọc cửa hàng công khai</span>
            </article>
          </div>

          <div className="km-filter-bar" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
            <div className="km-filter-pills" role="group" aria-label="Lọc trạng thái danh mục">
              {STATUS_FILTERS.map((item) => (
                <button
                  key={item.value}
                  type="button"
                  className={`km-pill-btn ${statusFilter === item.value ? 'active' : ''}`}
                  onClick={() => setStatusFilter(item.value)}
                >
                  {item.label}
                </button>
              ))}
            </div>

            <div style={{ flex: '1 1 220px', maxWidth: '340px', width: '100%', minWidth: 0 }}>
              <input
                type="search"
                aria-label="Tìm nhanh theo tên hoặc slug"
                className="km-input"
                placeholder="Tìm theo tên hoặc slug..."
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
              />
            </div>
          </div>
        </>
      )}

      {loading ? (
        <Loading message="Đang tải danh mục..." />
      ) : error ? (
        <ErrorState
          title="Lỗi tải danh mục"
          message={error}
          onRetry={() => {
            setLoading(true);
            setError('');
            setReloadKey((k) => k + 1);
          }}
        />
      ) : filteredCategories.length === 0 ? (
        <EmptyState title={categories.length === 0 ? 'Chưa có danh mục nào' : 'Không có danh mục phù hợp'} />
      ) : (
        <div className="km-table-wrap">
          <table className="km-table" role="table">
            <thead role="rowgroup">
              <tr role="row">
                <th scope="col" role="columnheader">Tên danh mục</th>
                <th scope="col" role="columnheader">Slug đường dẫn</th>
                <th scope="col" role="columnheader">Trạng thái</th>
                <th scope="col" role="columnheader">Thao tác</th>
              </tr>
            </thead>
            <tbody role="rowgroup">
              {filteredCategories.map((cat) => (
                <tr role="row" key={cat.id}>
                  <td role="cell" data-label="Tên danh mục">
                    <strong>{cat.name}</strong>
                  </td>
                  <td role="cell" data-label="Slug đường dẫn">
                    <span className="km-slug-chip">{cat.slug}</span>
                  </td>
                  <td role="cell" data-label="Trạng thái">
                    <span className={cat.status === 'ACTIVE' ? 'km-badge km-badge--success' : 'km-badge km-badge--neutral'}>
                      <span className="km-badge-dot" aria-hidden="true" />
                      {cat.status === 'ACTIVE' ? 'Đang hiện' : 'Đã ẩn'}
                    </span>
                  </td>
                  <td role="cell" data-label="Thao tác">
                    <button
                      type="button"
                      className={`km-btn km-btn-sm ${cat.status === 'ACTIVE' ? 'km-btn-danger-soft' : 'km-btn-primary'}`}
                      disabled={saving}
                      onClick={() => handleToggle(cat)}
                    >
                      {cat.status === 'ACTIVE' ? 'Ẩn danh mục' : 'Hiện danh mục'}
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Modal Thêm danh mục mới */}
      {editor && (
        <div className="km-modal-backdrop" role="dialog" aria-modal="true">
          <form className="km-modal" onSubmit={handleCreate}>
            <h2>Thêm danh mục mới</h2>
            <div className="km-field">
              <label htmlFor="cat-name" className="km-label">
                Tên danh mục <span className="km-required">*</span>
              </label>
              <input
                id="cat-name"
                className="km-input"
                required
                value={editor.name}
                onChange={(e) => {
                  const val = e.target.value;
                  setEditor({
                    name: val,
                    slug: toSlug(val),
                  });
                }}
                placeholder="Bàn phím cơ"
              />
            </div>

            <div className="km-field">
              <label htmlFor="cat-slug" className="km-label">
                Slug (duy nhất) <span className="km-required">*</span>
              </label>
              <input
                id="cat-slug"
                className="km-input"
                required
                value={editor.slug}
                onChange={(e) => setEditor((prev) => ({ ...prev, slug: e.target.value }))}
                placeholder="ban-phim-co"
              />
            </div>

            <div className="km-modal-actions">
              <button type="button" className="km-btn km-btn-soft" disabled={saving} onClick={() => setEditor(null)}>
                Hủy
              </button>
              <button type="submit" className="km-btn km-btn-primary" disabled={saving}>
                {saving ? 'Đang lưu...' : 'Lưu danh mục'}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Modal 409 Không thể ẩn danh mục */}
      {blockedModal && (
        <div className="km-modal-backdrop" role="alertdialog" aria-modal="true">
          <div className="km-modal">
            <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)' }}>
              <span className="km-modal-alert-icon" aria-hidden="true">
                <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M10.29 3.86 1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0Z" />
                  <path d="M12 9v4M12 17h.01" strokeLinecap="round" />
                </svg>
              </span>
              <h2 style={{ margin: 0 }}>Không thể ẩn danh mục</h2>
            </div>
            <p className="km-auth-subtitle">{blockedModal}</p>
            <div className="km-modal-actions">
              <button type="button" className="km-btn km-btn-primary" onClick={() => setBlockedModal(null)}>
                Đã hiểu
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}

export default AdminCategoriesPage;
