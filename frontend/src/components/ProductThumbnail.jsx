import { useState } from 'react';

export default function ProductThumbnail({ src, name, className = '' }) {
  const [failedSource, setFailedSource] = useState(null);

  return (
    <span className={`km-product-thumbnail ${className}`}>
      {src && src !== failedSource ? (
        <img src={src} alt={name} loading="lazy" onError={() => setFailedSource(src)} />
      ) : (
        <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor"
          strokeWidth="1.5" aria-hidden="true">
          <rect x="2" y="6" width="20" height="12" rx="2" />
          <path d="M6 10h.01M10 10h.01M14 10h.01M18 10h.01M8 14h8" strokeLinecap="round" />
        </svg>
      )}
    </span>
  );
}
