import { defineConfig } from 'orval';

export default defineConfig({
  shop: {
    input: {
      target: 'http://localhost:8080/v3/api-docs',
    },
    output: {
      mode: 'tags-split',
      target: './src/shared/api/generated/endpoints',
      schemas: './src/shared/api/generated/model',
      client: 'react-query',
      httpClient: 'fetch',
      // Removes files of endpoints that no longer exist, so the CI diff sees deletions.
      clean: true,
      formatter: 'prettier',
      override: {
        mutator: {
          path: './src/shared/api/http-client.ts',
          name: 'httpClient',
        },
        // Hooks resolve with the body; failures are thrown as ApiError.
        fetch: { includeHttpResponseReturnType: false },
      },
    },
  },
});
