import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { renderWithProviders } from '@/test/render';
import { server } from '@/test/server';
import { HealthPage } from './HealthPage';

const HEALTH_URL = 'http://localhost:8080/actuator/health';

describe('HealthPage', () => {
  it('shows a loading message while the request is in flight', () => {
    server.use(http.get(HEALTH_URL, () => delay('infinite')));

    renderWithProviders(<HealthPage />);

    expect(screen.getByRole('status')).toHaveTextContent(tr.health.loading);
  });

  it('shows UP when the backend is healthy', async () => {
    server.use(http.get(HEALTH_URL, () => HttpResponse.json({ status: 'UP' })));

    renderWithProviders(<HealthPage />);

    expect(await screen.findByText(tr.health.up)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: tr.common.retry })).not.toBeInTheDocument();
  });

  it('distinguishes an unhealthy backend (503 DOWN) from an unreachable one', async () => {
    server.use(http.get(HEALTH_URL, () => HttpResponse.json({ status: 'DOWN' }, { status: 503 })));

    renderWithProviders(<HealthPage />);

    expect(await screen.findByText(tr.health.down)).toBeInTheDocument();
  });

  it('shows unreachable on a network error and recovers on retry', async () => {
    server.use(http.get(HEALTH_URL, () => HttpResponse.error()));
    renderWithProviders(<HealthPage />);
    expect(await screen.findByText(tr.health.unreachable)).toBeInTheDocument();

    server.use(http.get(HEALTH_URL, () => HttpResponse.json({ status: 'UP' })));
    await userEvent.click(screen.getByRole('button', { name: tr.common.retry }));

    expect(await screen.findByText(tr.health.up)).toBeInTheDocument();
  });

  it('shows unreachable when something else answers on the address', async () => {
    server.use(
      http.get(HEALTH_URL, () => HttpResponse.html('<h1>Not found</h1>', { status: 404 })),
    );

    renderWithProviders(<HealthPage />);

    expect(await screen.findByText(tr.health.unreachable)).toBeInTheDocument();
  });
});
