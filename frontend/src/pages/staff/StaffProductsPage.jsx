import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import staffProductApi from '../../api/staffProductApi';
import { useAuth } from '../../hooks/useAuth';
import Loading from '../../components/Loading';
import EmptyState from '../../components/EmptyState';
import ErrorState from '../../components/ErrorState';
import PageNavigation from '../../components/PageNavigation';
import formatVND from '../../utils/formatVND';
import { getFeatureErrorMessage } from '../../utils/apiError';
import { toast } from '../../utils/toast';
import '../../styles/auth.css';
import '../../styles/portal.css';

/**
 * Trang Quản lý sản phẩm (Figma frames 3:105 Staff, 3:3832 & 3:6352 Admin).
 * Quy tắc: Chỉ ADMIN mới có quyền Ẩn/Hiện sản phẩm; Staff chỉ thêm & chỉnh sửa.
 */
export function StaffProductsPage() {
  const { isAdmin } = useAuth();
  const [keyword, setKeyword] = useState('');
  const [appliedKw, setAppliedKw] = useState('');
  const [products, setProducts] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [togglingId, setTogglingId] = useState(null);

  useEffect(() => {
    let active = true;
    staffProductApi
      .list({ keyword: appliedKw || undefined, page, size: 20 })
      .then((res) => {
        if (active) {
          setProducts(res?.content ?? []);
          setTotalPages(res?.totalPages ?? 0);
          setError('');
        }
      })
      .catch((err) => {
        if (active) {
          setError(getFeatureErrorMessage(err, 'Không thể tải danh sách sản phẩm.'));
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [appliedKw, page, reloadKey]);

  const handleToggleVisibility = async (product) => {
    if (!isAdmin || togglingId) return;
    const nextStatus = product.status === 'ACTIVE' ? 'HIDDEN' : 'ACTIVE';
    setTogglingId(product.id);
    try {
      const updated = await staffProductApi.toggleVisibility(product.id, nextStatus);
      setProducts((prev) =>
        prev.map((p) => (p.id === product.id ? { ...p, status: updated?.status || nextStatus } : p))
      );
      toast.success(
        nextStatus === 'HIDDEN'
          ? `Đã ẩn sản phẩm "${product.name}".`
          : `Đã hiển thị lại sản phẩm "${product.name}".`
      );
    } catch (err) {
      toast.error(getFeatureErrorMessage(err, 'Không thể đổi trạng thái hiển thị.'));
    } finally {
      setTogglingId(null);
    }
  };

  return (
    <>
      <div className="km-portal-top">
        <div>
          <h1 className="km-portal-title">
            {isAdmin ? 'Quản lý sản phẩm · Quản trị viên' : 'Quản lý sản phẩm'}
          </h1>
          <p className="km-portal-subtitle">
            Xem toàn bộ sản phẩm (kể cả đã ẩn), cập nhật thông tin và tồn kho.
          </p>
        </div>
        <Link to="/staff/products/new" className="km-btn km-btn-primary">
          + Thêm sản phẩm
        </Link>
      </div>

      <div className="km-filter-bar" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (page === 0 && appliedKw === keyword.trim()) return;
            setLoading(true);
            setPage(0);
            setAppliedKw(keyword.trim());
          }}
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 'var(--space-2)',
            flex: '1 1 240px',
            maxWidth: '480px',
            width: '100%',
            minWidth: 0,
            flexWrap: 'wrap',
          }}
        >
          <input
            id="staff-prod-kw"
            type="search"
            aria-label="Tìm kiếm sản phẩm"
            className="km-input"
            style={{ minWidth: 0, flex: '1 1 200px' }}
            placeholder="Tên sản phẩm hoặc thương hiệu..."
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
          <button type="submit" className="km-btn km-btn-primary">
            Tìm kiếm
          </button>
          {appliedKw && (
            <button
              type="button"
              className="km-btn km-btn-soft"
              onClick={() => {
                setKeyword('');
                setLoading(true);
                setPage(0);
                setAppliedKw('');
              }}
            >
              Xóa lọc
            </button>
          )}
        </form>
        <span className="km-panel-meta">
          {loading ? 'Đang tải...' : `Hiển thị ${products.length} sản phẩm`}
        </span>
      </div>

      {loading ? (
        <Loading message="Đang tải danh sách sản phẩm..." />
      ) : error ? (
        <ErrorState
          title="Lỗi tải sản phẩm"
          message={error}
          onRetry={() => {
            setLoading(true);
            setError('');
            setReloadKey((k) => k + 1);
          }}
        />
      ) : products.length === 0 ? (
        <EmptyState title="Không tìm thấy sản phẩm" />
      ) : (
        <div className="km-table-wrap">
          <table className="km-table" role="table">
            <thead role="rowgroup">
              <tr role="row">
                <th scope="col" role="columnheader">Sản phẩm</th>
                <th scope="col" role="columnheader">Thương hiệu</th>
                <th scope="col" role="columnheader">Giá bán</th>
                <th scope="col" role="columnheader">Tồn kho</th>
                <th scope="col" role="columnheader">Trạng thái</th>
                <th scope="col" role="columnheader">Thao tác</th>
              </tr>
            </thead>
            <tbody role="rowgroup">
              {products.map((p) => (
                <tr role="row" key={p.id}>
                  <td role="cell" data-label="Sản phẩm">
                    <strong>{p.name}</strong>
                    <div className="km-field-hint">
                      {[p.categoryName, p.layout, p.switchType].filter(Boolean).join(' • ')}
                    </div>
                  </td>
                  <td role="cell" data-label="Thương hiệu">{p.brand}</td>
                  <td role="cell" data-label="Giá bán">{formatVND(p.price)}</td>
                  <td role="cell" data-label="Tồn kho">{p.stockQuantity}</td>
                  <td role="cell" data-label="Trạng thái">
                    <span className={p.status === 'ACTIVE' ? 'km-badge km-badge--success' : 'km-badge km-badge--neutral'}>
                      <span className="km-badge-dot" aria-hidden="true" />
                      {p.status === 'ACTIVE' ? 'Đang hiện' : 'Đã ẩn'}
                    </span>
                  </td>
                  <td role="cell" data-label="Thao tác">
                    <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                      <Link to={`/staff/products/${p.id}/edit`} className="km-btn km-btn-soft km-btn-sm">
                        Sửa
                      </Link>
                      {isAdmin && (
                        <button
                          type="button"
                          className={`km-btn km-btn-sm ${p.status === 'ACTIVE' ? 'km-btn-danger-soft' : 'km-btn-primary'}`}
                          disabled={togglingId === p.id}
                          onClick={() => handleToggleVisibility(p)}
                        >
                          {p.status === 'ACTIVE' ? 'Ẩn' : 'Hiện'}
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {!loading && !error && (
        <PageNavigation page={page} totalPages={totalPages} label="Phân trang sản phẩm"
          onChange={(next) => {
            setLoading(true);
            setPage(next);
          }}
        />
      )}
    </>
  );
}

export default StaffProductsPage;
