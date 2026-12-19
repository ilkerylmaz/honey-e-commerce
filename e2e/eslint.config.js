import js from '@eslint/js';
import prettier from 'eslint-config-prettier/flat';
import playwright from 'eslint-plugin-playwright';
import { defineConfig, globalIgnores } from 'eslint/config';
import tseslint from 'typescript-eslint';

export default defineConfig([
  globalIgnores(['work', 'test-results', 'playwright-report']),
  {
    files: ['**/*.ts'],
    extends: [js.configs.recommended, tseslint.configs.recommended],
    languageOptions: { parserOptions: { projectService: true } },
    rules: {
      // A step without `await` runs whenever it likes: the usual cause of a flaky test.
      '@typescript-eslint/no-floating-promises': 'error',
    },
  },
  {
    files: ['tests/**/*.ts', 'support/**/*.ts'],
    extends: [playwright.configs['flat/recommended']],
    rules: {
      // Spec F6 §4: no fixed waits, and every warning of the plugin counts.
      'playwright/no-wait-for-timeout': 'error',
      'playwright/no-raw-locators': 'error',
      'playwright/expect-expect': ['error', { assertFunctionPatterns: ['^expect'] }],
    },
  },
  prettier,
]);
