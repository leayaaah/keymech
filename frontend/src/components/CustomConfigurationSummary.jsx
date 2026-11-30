import formatVND from '../utils/formatVND';
import kitsImage from '../assets/shop-kits.webp';
import switchesImage from '../assets/shop-switches.webp';
import keycapsImage from '../assets/shop-keycaps.webp';
import toolsImage from '../assets/shop-tools.webp';

const SLOT_LABELS = { KIT: 'Kit', SWITCH: 'Switch', KEYCAP: 'Keycap', STABILIZER: 'Stabilizer' };
const SLOT_FALLBACKS = {
  KIT: kitsImage,
  SWITCH: switchesImage,
  KEYCAP: keycapsImage,
  STABILIZER: toolsImage,
};

export default function CustomConfigurationSummary({ request }) {
  const parts = request.components ?? [];
  const subtotal = parts.reduce((sum, part) => sum + part.unitPrice * part.quantity, 0);

  return (
    <div className="km-spec-sheet">
      <div className="km-spec-tags">
        <span className="km-spec-tag">
          Layout: <strong>{request.layout}</strong>
        </span>
        <span className="km-spec-tag">
          Hot-swap: <strong>{request.hotSwap ? 'Có' : 'Không'}</strong>
        </span>
        {request.budget != null && (
          <span className="km-spec-tag">
            Ngân sách dự kiến: <strong className="km-tabular">{formatVND(request.budget)}</strong>
          </span>
        )}
      </div>

      {parts.length > 0 ? (
        <>
          <ul className="km-spec-list">
            {parts.map((part) => {
              const fallback = SLOT_FALLBACKS[part.slot] || kitsImage;
              return (
                <li key={part.slot} className="km-spec-line">
                  <div className="km-spec-line-main">
                    <img
                      src={part.imageUrl || fallback}
                      alt={part.name}
                      className="km-spec-thumb"
                      loading="lazy"
                      onError={(e) => {
                        if (fallback && !e.currentTarget.dataset.fallbackApplied) {
                          e.currentTarget.dataset.fallbackApplied = '1';
                          e.currentTarget.src = fallback;
                        }
                      }}
                    />
                    <div style={{ minWidth: 0, display: 'flex', flexDirection: 'column', gap: '3px' }}>
                      <span className="km-spec-slot">{SLOT_LABELS[part.slot] || part.slot}</span>
                      <div className="km-spec-name">{part.name}</div>
                      <div className="km-spec-meta km-tabular">
                        {formatVND(part.unitPrice)} × {part.quantity}
                      </div>
                    </div>
                  </div>
                  <strong className="km-spec-line-total km-tabular">
                    {formatVND(part.unitPrice * part.quantity)}
                  </strong>
                </li>
              );
            })}
          </ul>

          <div className="km-spec-subtotal">
            <span>Tạm tính linh kiện lúc gửi</span>
            <strong className="km-tabular">{formatVND(subtotal)}</strong>
          </div>
        </>
      ) : (
        <ul className="km-spec-list">
          <li className="km-spec-line">
            <span className="km-spec-slot">Switch</span>
            <span className="km-spec-name">
              {[request.switchType, request.switchName].filter(Boolean).join(' • ')}
            </span>
          </li>
          {request.caseMaterial && (
            <li className="km-spec-line">
              <span className="km-spec-slot">Case</span>
              <span className="km-spec-name">{request.caseMaterial}</span>
            </li>
          )}
          {request.keycapSet && (
            <li className="km-spec-line">
              <span className="km-spec-slot">Keycap</span>
              <span className="km-spec-name">{request.keycapSet}</span>
            </li>
          )}
          <li className="km-spec-line">
            <span className="km-spec-slot">Lube switch</span>
            <span className="km-spec-name">{request.lubeSwitch ? 'Có' : 'Không'}</span>
          </li>
          {request.ledType && (
            <li className="km-spec-line">
              <span className="km-spec-slot">Đèn LED</span>
              <span className="km-spec-name">{request.ledType}</span>
            </li>
          )}
        </ul>
      )}
    </div>
  );
}
