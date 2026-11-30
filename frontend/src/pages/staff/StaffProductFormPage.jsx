import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import staffProductApi from '../../api/staffProductApi';
import { productApi } from '../../api/productApi';
import Loading from '../../components/Loading';
import ErrorState from '../../components/ErrorState';
import ProductThumbnail from '../../components/ProductThumbnail';
import { getFeatureErrorMessage } from '../../utils/apiError';
import { toast } from '../../utils/toast';
import '../../styles/auth.css';
import '../../styles/portal.css';
import './staffWorkspace.css';

const ALLOWED_IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const MAX_IMAGE_SIZE_BYTES = 2 * 1024 * 1024;

function validateImageFile(file) {
  if (!file) return '';
  if (!ALLOWED_IMAGE_TYPES.includes(file.type)) {
    return 'Ảnh sản phẩm chỉ chấp nhận định dạng JPG, PNG hoặc WebP.';
  }
  if (file.size > MAX_IMAGE_SIZE_BYTES) {
    return 'Dung lượng ảnh tối đa là 2 MB.';
  }
  return '';
}

/**
 * Trang Thêm / Chỉnh sửa sản phẩm (Figma frame 3:106).
 * Quy tắc: giá > 0, tồn kho ≥ 0, hỗ trợ upload ảnh vào uploads/.
 */
export function StaffProductFormPage() {
  const { id } = useParams();
  return <StaffProductForm key={id ?? 'new'} id={id} />;
}

function StaffProductForm({ id }) {
  const isEdit = Boolean(id);
  const navigate = useNavigate();

  const [form, setForm] = useState({
    name: '',
    brand: '',
    categoryId: '',
    layout: '75%',
    switchType: 'Linear',
    price: '',
    stockQuantity: '0',
    description: '',
    specs: '',
    imageUrl: '',
  });
  const [selectedImage, setSelectedImage] = useState(null);
  const imageFile = selectedImage?.file ?? null;
  const previewUrl = selectedImage?.url;
  const imageUrl = previewUrl ?? form.imageUrl;
  const [categories, setCategories] = useState([]);
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  // A-01: panel chỉnh tồn kho riêng (chỉ khi sửa) — không nằm trong form thông tin
  // để tránh ghi đè tồn kho do khách checkout trong lúc form mở.
  const [stockValue, setStockValue] = useState('');
  const [savingStock, setSavingStock] = useState(false);

  useEffect(() => {
    let active = true;
    Promise.all([productApi.listCategories(), isEdit ? staffProductApi.detail(id) : null])
      .then(([available, data]) => {
        if (!active) return;
        setCategories(available);
        setLoadError('');
        if (!data) return;
        setForm({
          name: data?.name || '',
          brand: data?.brand || '',
          categoryId: available.some((category) => category.id === data.categoryId)
            ? String(data.categoryId)
            : '',
          layout: data?.layout || '',
          switchType: data?.switchType || '',
          price: data?.price != null ? String(data.price) : '',
          stockQuantity: data?.stockQuantity != null ? String(data.stockQuantity) : '0',
          description: data?.description || '',
          specs: data?.specs || '',
          imageUrl: data?.imageUrl || '',
        });
        setStockValue(data?.stockQuantity != null ? String(data.stockQuantity) : '0');
      })
      .catch((err) => {
        if (active) setLoadError(getFeatureErrorMessage(err, 'Không thể tải thông tin sản phẩm.'));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [id, isEdit, reloadKey]);

  useEffect(() => {
    return () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl);
    };
  }, [previewUrl]);

  function selectImage(file) {
    const imageError = validateImageFile(file);
    setErrors((previous) => ({ ...previous, image: imageError }));
    setSelectedImage(file && !imageError ? { file, url: URL.createObjectURL(file) } : null);
  }

  const validate = () => {
    const next = {};
    if (!form.name.trim()) next.name = 'Vui lòng nhập tên sản phẩm.';
    if (!form.brand.trim()) next.brand = 'Vui lòng nhập thương hiệu.';
    if (!form.categoryId) next.category = 'Vui lòng chọn danh mục đang hiển thị.';
    const priceNum = Number(form.price);
    if (!form.price || Number.isNaN(priceNum) || priceNum <= 0) {
      next.price = 'Giá bán phải lớn hơn 0.';
    }
    const stockNum = Number(form.stockQuantity);
    if (!isEdit && (form.stockQuantity === '' || !Number.isInteger(stockNum) || stockNum < 0)) {
      next.stockQuantity = 'Tồn kho phải là số nguyên ≥ 0.';
    }
    const imageError = validateImageFile(imageFile);
    if (imageError) {
      next.image = imageError;
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!validate()) return;

    setSubmitting(true);
    try {
      const payload = {
        name: form.name.trim(),
        brand: form.brand.trim(),
        categoryId: Number(form.categoryId),
        layout: form.layout.trim() || null,
        switchType: form.switchType.trim() || null,
        price: Number(form.price),
        stockQuantity: Number(form.stockQuantity),
        description: form.description.trim() || null,
        specs: form.specs.trim() || null,
      };

      if (isEdit) {
        await staffProductApi.update(id, payload, imageFile);
      } else {
        await staffProductApi.create(payload, imageFile);
      }

      toast.success(isEdit ? 'Đã cập nhật sản phẩm.' : 'Đã thêm sản phẩm mới.');
      navigate('/staff/products');
    } catch (err) {
      toast.error(getFeatureErrorMessage(err, 'Không thể lưu sản phẩm.'));
    } finally {
      setSubmitting(false);
    }
  };

  if (loading) return <Loading message="Đang tải sản phẩm..." />;
  if (loadError) return (
    <ErrorState title="Lỗi tải sản phẩm hoặc danh mục" message={loadError} onRetry={() => {
      setLoading(true);
      setReloadKey((key) => key + 1);
    }} />
  );

  return (
    <div className="km-staff-workspace">
      <header className="km-portal-top">
        <div>
          <nav className="km-portal-breadcrumb" aria-label="Đường dẫn">
            <Link to="/staff/products">Quản lý sản phẩm</Link>
            <span aria-hidden="true">/</span>
            <strong aria-current="page">{isEdit ? 'Chỉnh sửa' : 'Thêm sản phẩm'}</strong>
          </nav>
          <h1 className="km-portal-title">{isEdit ? 'Chỉnh sửa sản phẩm' : 'Thêm sản phẩm mới'}</h1>
          <p className="km-portal-subtitle">
            {isEdit ? form.name : 'Nhập thông tin sản phẩm mới cho cửa hàng.'}
          </p>
        </div>
        <Link to="/staff/products" className="km-btn km-btn-soft">Quay lại danh sách</Link>
      </header>

      <form
        className={`km-staff-product-form${isEdit ? '' : ' km-staff-product-form--new'}`}
        onSubmit={handleSubmit}
        noValidate
      >
        <section className="km-panel km-staff-section km-staff-product-basics" aria-labelledby="product-basics">
          <h2 id="product-basics" className="km-panel-title">Thông tin cơ bản</h2>
          <div className="km-field">
            <label htmlFor="prod-name" className="km-label">
              Tên sản phẩm <span className="km-required">*</span>
            </label>
            <input
              id="prod-name"
              className={`km-input ${errors.name ? 'km-input--error' : ''}`}
              value={form.name}
              onChange={(e) => setForm((p) => ({ ...p, name: e.target.value }))}
            />
            {errors.name && <p className="km-field-error">{errors.name}</p>}
          </div>
          <div className="km-staff-field-grid">
            <div className="km-field">
              <label htmlFor="prod-brand" className="km-label">
                Thương hiệu <span className="km-required">*</span>
              </label>
              <input
                id="prod-brand"
                className={`km-input ${errors.brand ? 'km-input--error' : ''}`}
                value={form.brand}
                onChange={(e) => setForm((p) => ({ ...p, brand: e.target.value }))}
              />
              {errors.brand && <p className="km-field-error">{errors.brand}</p>}
            </div>
            <div className="km-field">
              <label htmlFor="prod-cat" className="km-label">
                Danh mục
              </label>
              <select
                id="prod-cat"
                className="km-select"
                value={form.categoryId}
                onChange={(e) => setForm((p) => ({ ...p, categoryId: e.target.value }))}
              >
                <option value="">Chọn danh mục</option>
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
              {errors.category && <p className="km-field-error">{errors.category}</p>}
            </div>
          </div>
          <div className="km-staff-field-grid">
            <div className="km-field">
              <label htmlFor="prod-layout" className="km-label">
                Layout
              </label>
              <input
                id="prod-layout"
                className="km-input"
                placeholder="75%, TKL, 65%..."
                value={form.layout}
                onChange={(e) => setForm((p) => ({ ...p, layout: e.target.value }))}
              />
            </div>
            <div className="km-field">
              <label htmlFor="prod-switch" className="km-label">
                Loại switch
              </label>
              <input
                id="prod-switch"
                className="km-input"
                placeholder="Linear, Tactile, Clicky..."
                value={form.switchType}
                onChange={(e) => setForm((p) => ({ ...p, switchType: e.target.value }))}
              />
            </div>
          </div>
        </section>

        <section className="km-panel km-staff-section km-staff-product-pricing" aria-labelledby="product-pricing">
          <h2 id="product-pricing" className="km-panel-title">Giá và tồn kho</h2>
          <div className="km-field">
            <label htmlFor="prod-price" className="km-label">
              Giá bán (₫) <span className="km-required">*</span>
            </label>
            <input
              id="prod-price"
              type="number"
              min={1}
              className={`km-input ${errors.price ? 'km-input--error' : ''}`}
              value={form.price}
              onChange={(e) => setForm((p) => ({ ...p, price: e.target.value }))}
            />
            {errors.price && <p className="km-field-error">{errors.price}</p>}
          </div>
          <div className="km-field">
            <label htmlFor="prod-stock" className="km-label">
              Tồn kho <span className="km-required">*</span>
              {isEdit && <span className="km-field-hint"> hiện tại</span>}
            </label>
            <input
              id="prod-stock"
              type="number"
              min={0}
              step={1}
              className={`km-input ${errors.stockQuantity ? 'km-input--error' : ''}`}
              value={form.stockQuantity}
              onChange={(e) => setForm((p) => ({ ...p, stockQuantity: e.target.value }))}
              disabled={isEdit}
              title={isEdit ? 'Tồn kho được chỉnh riêng bằng bảng bên dưới, không gửi cùng form sửa thông tin.' : ''}
            />
            {errors.stockQuantity && <p className="km-field-error">{errors.stockQuantity}</p>}
          </div>
          {isEdit && (
            <div className="km-field km-staff-stock-adjust">
              <label htmlFor="prod-stock-adj" className="km-label">
                Điều chỉnh tồn kho (thao tác riêng, không phụ thuộc form trên)
              </label>
              <div className="km-staff-actions">
                <input
                  id="prod-stock-adj"
                  type="number"
                  min={0}
                  step={1}
                  className="km-input"
                  style={{ maxWidth: '140px' }}
                  value={stockValue}
                  onChange={(e) => setStockValue(e.target.value)}
                />
                <button
                  type="button"
                  className="km-btn km-btn-soft"
                  disabled={savingStock}
                  onClick={async () => {
                    const value = Number(stockValue);
                    if (stockValue === '' || !Number.isInteger(value) || value < 0) {
                      toast.error('Tồn kho phải là số nguyên ≥ 0.');
                      return;
                    }
                    setSavingStock(true);
                    try {
                      const updated = await staffProductApi.updateStock(id, value);
                      setStockValue(String(updated.stockQuantity));
                      setForm((p) => ({ ...p, stockQuantity: String(updated.stockQuantity) }));
                      toast.success('Đã điều chỉnh tồn kho.');
                    } catch (err) {
                      toast.error(getFeatureErrorMessage(err, 'Không thể điều chỉnh tồn kho.'));
                    } finally {
                      setSavingStock(false);
                    }
                  }}
                >
                  {savingStock ? 'Đang lưu...' : 'Lưu tồn kho'}
                </button>
              </div>
              <p className="km-field-hint">
                Chỉnh tồn kho riêng để không ghi đè giá trị khách đã checkout trong lúc form sửa đang mở.
              </p>
            </div>
          )}
        </section>

        <section className="km-panel km-staff-section km-staff-product-photo" aria-labelledby="product-photo">
          <h2 id="product-photo" className="km-panel-title">Ảnh sản phẩm</h2>
          {imageUrl && (
            <figure className="km-staff-image-preview">
              <ProductThumbnail src={imageUrl} name={form.name || 'Ảnh sản phẩm'} />
              <figcaption>{selectedImage ? 'Ảnh đã chọn' : 'Ảnh hiện tại'}</figcaption>
            </figure>
          )}
          <div className="km-field km-staff-image-picker">
            <label htmlFor="prod-image" className="km-label">
              {imageUrl ? 'Chọn ảnh thay thế' : 'Chọn ảnh từ thiết bị'}
            </label>
            <input
              id="prod-image"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              className={`km-input ${errors.image ? 'km-input--error' : ''}`}
              onChange={(event) => selectImage(event.target.files?.[0] ?? null)}
            />
            <p className="km-field-hint">Định dạng JPG, PNG hoặc WebP, tối đa 2 MB.</p>
            {errors.image && <p className="km-field-error">{errors.image}</p>}
          </div>
        </section>

        <section className="km-panel km-staff-section km-staff-product-details" aria-labelledby="product-details">
          <h2 id="product-details" className="km-panel-title">Mô tả và thông số</h2>
          <div className="km-field">
            <label htmlFor="prod-desc" className="km-label">
              Mô tả sản phẩm
            </label>
            <textarea
              id="prod-desc"
              rows={5}
              className="km-textarea"
              value={form.description}
              onChange={(e) => setForm((p) => ({ ...p, description: e.target.value }))}
            />
          </div>
          <div className="km-field">
            <label htmlFor="prod-specs" className="km-label">
              Thông số kỹ thuật
            </label>
            <textarea
              id="prod-specs"
              rows={5}
              className="km-textarea"
              value={form.specs}
              onChange={(e) => setForm((p) => ({ ...p, specs: e.target.value }))}
            />
          </div>
        </section>

        <div className="km-panel km-staff-actions km-staff-form-actions">
          <Link to="/staff/products" className="km-btn km-btn-soft">Hủy</Link>
          <button type="submit" className="km-btn km-btn-primary" disabled={submitting}>
            {submitting ? 'Đang lưu...' : isEdit ? 'Lưu thay đổi' : 'Tạo sản phẩm'}
          </button>
        </div>
      </form>
    </div>
  );
}

export default StaffProductFormPage;
