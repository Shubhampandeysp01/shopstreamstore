import { AlertCircle, PackageSearch } from 'lucide-react';
import type { ReactNode } from 'react';

export function ErrorMessage({ children, retry }: { children: ReactNode; retry?: () => void }) {
  return <div className="error-box" role="alert">
    <AlertCircle size={19} /><span>{children}</span>
    {retry && <button className="text-button" onClick={retry}>Try again</button>}
  </div>;
}

export function EmptyState({ title, text, children }: { title: string; text: string; children?: ReactNode }) {
  return <div className="empty-state">
    <PackageSearch size={38} strokeWidth={1.35} />
    <h2>{title}</h2><p>{text}</p>{children}
  </div>;
}
