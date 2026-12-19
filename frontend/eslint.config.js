import { readdirSync } from 'node:fs';
import js from '@eslint/js';
import prettier from 'eslint-config-prettier/flat';
import { createTypeScriptImportResolver } from 'eslint-import-resolver-typescript';
import { importX } from 'eslint-plugin-import-x';
import jsxA11y from 'eslint-plugin-jsx-a11y';
import reactHooks from 'eslint-plugin-react-hooks';
import { defineConfig, globalIgnores } from 'eslint/config';
import globals from 'globals';
import tseslint from 'typescript-eslint';

const features = readdirSync(new URL('./src/features', import.meta.url), { withFileTypes: true })
  .filter((entry) => entry.isDirectory())
  .map((entry) => entry.name);

const boundaryZones = [
  // A feature never imports another feature. One zone per folder, so new features are covered.
  ...features.map((feature) => ({
    target: `./src/features/${feature}`,
    from: './src/features',
    except: [`./${feature}`],
    message: 'A feature must not import another feature. Move shared code to src/shared.',
  })),
  {
    target: './src/features',
    from: './src/app',
    message: 'Features must not import from src/app.',
  },
  {
    target: './src/shared',
    from: ['./src/features', './src/app'],
    message: 'src/shared must not depend on features or app.',
  },
];

const packageCn = {
  name: 'cn',
  message: "Import cn from '@/shared/lib/utils': it knows the design's text sizes and radii.",
};

const packageZod = {
  name: 'zod',
  message: "Import z from '@/shared/forms/zod': it keeps to the Content Security Policy.",
};

/** Forbids the keys and the file of texts that only some pages load: they would show as bare keys elsewhere. */
function lazyTexts(name, keys, message) {
  return {
    imports: { group: [`**/i18n/${name}`, `**/tr-${name}.json`], message },
    syntax: ['Literal[value', 'TemplateElement[value.raw'].map((node) => ({
      selector: `${node}=/^${keys}[.]/]`,
      message,
    })),
  };
}

const adminTexts = lazyTexts(
  'admin',
  'admin([A-Z][A-Za-z]*)?',
  'Only the admin panel loads the texts of tr-admin.json (src/i18n/admin.ts).',
);
const infoTexts = lazyTexts(
  'info',
  'info',
  'Only src/features/info loads the texts of tr-info.json (src/i18n/info.ts).',
);

const forbidTexts = (...texts) => ({
  'no-restricted-imports': [
    'error',
    { paths: [packageCn, packageZod], patterns: texts.map(({ imports }) => imports) },
  ],
  'no-restricted-syntax': ['error', ...texts.flatMap(({ syntax }) => syntax)],
});

export default defineConfig([
  // Generated (by orval and by the cn plugin in vite.config.ts) and never edited by hand.
  globalIgnores(['dist', 'coverage', 'src/shared/api/generated', 'src/shared/lib/cn-tables.ts']),
  {
    files: ['**/*.{js,ts,tsx}'],
    extends: [js.configs.recommended, tseslint.configs.recommended],
    languageOptions: { globals: globals.node },
  },
  {
    files: ['src/**/*.{ts,tsx}'],
    extends: [reactHooks.configs.flat.recommended, jsxA11y.flatConfigs.recommended],
    languageOptions: { globals: globals.browser },
    // Registered as `import` so the rule keeps its usual name; import-x supports ESLint 10.
    plugins: { import: importX },
    settings: {
      'import-x/resolver-next': [createTypeScriptImportResolver({ project: 'tsconfig.app.json' })],
    },
    rules: {
      'import/no-restricted-paths': ['error', { zones: boundaryZones }],
      'no-restricted-imports': ['error', { paths: [packageCn, packageZod] }],
    },
  },
  {
    files: ['src/**/*.{ts,tsx}'],
    ignores: ['src/i18n/**', 'src/**/*.test.{ts,tsx}'],
    rules: forbidTexts(adminTexts, infoTexts),
  },
  {
    files: [
      'src/features/admin-*/**/*.{ts,tsx}',
      'src/shared/admin/**/*.{ts,tsx}',
      'src/app/layouts/AdminLayout.tsx',
    ],
    ignores: ['src/**/*.test.{ts,tsx}'],
    rules: forbidTexts(infoTexts),
  },
  {
    files: ['src/features/info/**/*.{ts,tsx}'],
    ignores: ['src/**/*.test.{ts,tsx}'],
    rules: forbidTexts(adminTexts),
  },
  {
    files: ['src/shared/forms/zod.ts'],
    rules: { 'no-restricted-imports': 'off' },
  },
  prettier,
]);
