import formatVND from '../utils/formatVND';

const SLOT_LABELS = { KIT: 'Kit', SWITCH: 'Switch', KEYCAP: 'Keycap', STABILIZER: 'Stabilizer' };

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
            {parts.map((part) => (
              <li key={part.slot} className="km-spec-line">
                <div className="km-spec-line-main">
                  <span className="km-spec-slot">{SLOT_LABELS[part.slot] || part.slot}</span>
                  <div>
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
            ))}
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
