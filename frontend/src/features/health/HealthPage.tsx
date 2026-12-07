import { useQuery } from '@tanstack/react-query';
import { CircleAlert, CircleCheck, LoaderCircle, TriangleAlert } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Button } from '@/shared/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/shared/ui/card';
import { fetchBackendStatus } from './fetch-backend-status';

const REFRESH_MS = 10_000;

const STATES = {
  loading: { Icon: LoaderCircle, className: 'animate-spin text-muted-foreground' },
  up: { Icon: CircleCheck, className: 'text-primary' },
  down: { Icon: TriangleAlert, className: 'text-destructive' },
  unreachable: { Icon: CircleAlert, className: 'text-destructive' },
} as const;

export function HealthPage() {
  const { t } = useTranslation();
  const { data, isPending, isError, refetch } = useQuery({
    queryKey: ['health'],
    queryFn: ({ signal }) => fetchBackendStatus(signal),
    refetchInterval: REFRESH_MS,
    // A failure is the answer here, and a local backend is reachable without internet access.
    retry: false,
    networkMode: 'always',
  });

  const state = isPending ? 'loading' : isError ? 'unreachable' : data;
  const { Icon, className } = STATES[state];

  return (
    <>
      <title>{`${t('health.title')} · ${t('app.name')}`}</title>
      <h1 className="mb-4 text-2xl font-semibold">{t('health.title')}</h1>
      <Card className="max-w-md">
        <CardHeader>
          <CardTitle>
            <h2>{t('health.service')}</h2>
          </CardTitle>
        </CardHeader>
        <CardContent className="flex flex-col items-start gap-4">
          <p role="status" className="flex items-center gap-2">
            <Icon aria-hidden="true" className={`size-5 ${className}`} />
            {t(`health.${state}`)}
          </p>
          {(state === 'down' || state === 'unreachable') && (
            <Button variant="outline" onClick={() => void refetch()}>
              {t('common.retry')}
            </Button>
          )}
        </CardContent>
      </Card>
    </>
  );
}
