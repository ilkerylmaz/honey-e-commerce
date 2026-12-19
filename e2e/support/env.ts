import { fileURLToPath } from 'node:url';

/*
 * Where the tests run (spec F6 §4). The ports are not those of a developer's own servers; only Postgres and Mailpit
 * (docker-compose.yml) are shared, with a database of its own.
 */

export const BACKEND_URL = 'http://localhost:8090';
export const FRONTEND_URL = 'http://localhost:5190';
export const MAILPIT_URL = 'http://localhost:8025';

/** The throwaway credentials of the compose database. */
export const DATABASE = {
  host: '127.0.0.1',
  port: 5432,
  user: 'kovan',
  password: 'kovan',
  /** Dropped and created again by every run. */
  name: 'kovan_e2e',
} as const;

/** Exists in the test database only, created by the backend when it starts. */
export const ADMIN = {
  email: 'admin@e2e.kovan.example',
  password: 'yalnizca-e2e-yoneticisi',
} as const;

const path = (relative: string) => fileURLToPath(new URL(relative, import.meta.url));

/** Everything a run writes besides the report; git-ignored. */
export const WORK_DIR = path('../work');
export const BACKEND_DIR = path('../../backend');
export const FRONTEND_DIR = path('../../frontend');
