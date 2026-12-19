import { spawn } from 'node:child_process';
import { globSync, mkdirSync, openSync, rmSync, statSync } from 'node:fs';
import { join } from 'node:path';
import pg from 'pg';
import {
  ADMIN,
  BACKEND_DIR,
  BACKEND_URL,
  DATABASE,
  FRONTEND_URL,
  WORK_DIR,
} from '../support/env.ts';

/*
 * Starts the backend for the tests on an empty database (spec F6 §4). Playwright runs this as a web server and stops it
 * together with the Java process.
 */

/**
 * The backend's working directory, emptied by every run. The local profile reads ../.env: from here that is e2e/work/.env,
 * which nobody writes, and not the developer's.
 */
const OWN_DIR = join(WORK_DIR, 'backend');

/** The packaged backend. A jar older than the sources would test yesterday's code, so it is refused. */
function findJar(): string {
  const [jar] = globSync('target/shop-*.jar', { cwd: BACKEND_DIR });
  const hint = 'Build it first: cd backend && ./mvnw package -DskipTests';
  if (!jar) {
    throw new Error(`There is no backend jar. ${hint}`);
  }
  const path = join(BACKEND_DIR, jar);
  const sources = globSync(['pom.xml', 'src/main/**/*.*'], { cwd: BACKEND_DIR });
  const changed = Math.max(...sources.map((file) => statSync(join(BACKEND_DIR, file)).mtimeMs));
  // Not mtime: the build is reproducible and gives every jar the same one.
  if (statSync(path).ctimeMs < changed) {
    throw new Error(`The backend jar is older than its sources. ${hint}`);
  }
  return path;
}

async function recreateDatabase(): Promise<void> {
  const { host, port, user, password, name } = DATABASE;
  const client = new pg.Client({ host, port, user, password, database: 'postgres' });
  await client.connect().catch((cause: unknown) => {
    throw new Error('Postgres is not reachable. Start it: docker compose up -d', { cause });
  });
  try {
    // FORCE: a backend that outlived an aborted run may still be connected.
    await client.query(`DROP DATABASE IF EXISTS ${name} WITH (FORCE)`);
    await client.query(`CREATE DATABASE ${name}`);
  } finally {
    await client.end();
  }
}

/**
 * Command line arguments win over environment variables and files, so nothing in the developer's environment can point a
 * run at another database, a real payment provider, a mail server or Supabase.
 */
function settings(): string[] {
  const { host, port, user, password, name } = DATABASE;
  const perIp = [
    'login',
    'register',
    'forgot-password',
    'refresh',
    'verify-email',
    'reset-password',
  ];
  return Object.entries({
    'spring.profiles.active': 'local',
    'server.port': new URL(BACKEND_URL).port,
    'spring.datasource.url': `jdbc:postgresql://${host}:${port}/${name}`,
    'spring.datasource.username': user,
    'spring.datasource.password': password,
    'spring.mail.host': '127.0.0.1',
    'spring.mail.port': '1025',
    'app.backend.url': BACKEND_URL,
    'app.frontend.url': FRONTEND_URL,
    'app.cors.allowed-origins': FRONTEND_URL,
    'management.endpoints.web.cors.allowed-origins': FRONTEND_URL,
    'app.payment.provider': 'mock',
    'app.storage.provider': 'local',
    'app.storage.local.root': join(OWN_DIR, 'uploads'),
    'app.storage.local.public-base-url': `${BACKEND_URL}/media`,
    'app.identity.bootstrap-admin.email': ADMIN.email,
    'app.identity.bootstrap-admin.password': ADMIN.password,
    // Off for the tests, whatever the developer's environment says; on for the screenshots.
    'app.seed.orders': String(process.env.E2E_SAMPLE_ORDERS === 'true'),
    // All tests come from one address.
    ...Object.fromEntries(
      perIp.map((limit) => [`app.identity.rate-limits.${limit}-per-ip.capacity`, '1000']),
    ),
  }).map(([key, value]) => `--${key}=${value}`);
}

const jar = findJar();
await recreateDatabase();

rmSync(OWN_DIR, { recursive: true, force: true, maxRetries: 5 });
mkdirSync(OWN_DIR, { recursive: true });
const log = openSync(join(OWN_DIR, 'backend.log'), 'w');

const java = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, 'bin', 'java') : 'java';
const backend = spawn(java, ['-jar', jar, ...settings()], {
  cwd: OWN_DIR,
  stdio: ['ignore', log, log],
});
backend.on('error', (error) => {
  console.error('Java could not be started:', error.message);
  process.exit(1);
});
backend.on('exit', (code) => {
  console.error(`The backend has stopped (${code}). Its log: e2e/work/backend/backend.log`);
  process.exit(code ?? 1);
});
