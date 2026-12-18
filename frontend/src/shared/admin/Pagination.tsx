import { useTranslation } from 'react-i18next';
import { Button } from '@/shared/ui/button';

type PaginationProps = {
  /** Counts from 1. */
  page: number;
  totalPages: number;
  onPage: (page: number) => void;
};

/** Previous and next below an admin list; nothing if everything fits on one page. */
export function Pagination({ page, totalPages, onPage }: PaginationProps) {
  const { t } = useTranslation();
  if (totalPages <= 1) {
    return null;
  }
  return (
    <nav
      aria-label={t('admin.pagination.label')}
      className="flex flex-wrap items-center justify-between gap-3"
    >
      <Button variant="outline" disabled={page <= 1} onClick={() => onPage(page - 1)}>
        {t('admin.pagination.previous')}
      </Button>
      <span className="text-sm text-muted-foreground">
        {t('admin.pagination.pageOf', { page, total: totalPages })}
      </span>
      <Button variant="outline" disabled={page >= totalPages} onClick={() => onPage(page + 1)}>
        {t('admin.pagination.next')}
      </Button>
    </nav>
  );
}
