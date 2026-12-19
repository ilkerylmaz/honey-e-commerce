import { expect, it } from 'vitest';
import { bankOrigins, contentSecurityPolicy } from './content-security-policy';

const directives = (policy: string) =>
  Object.fromEntries(
    policy.split('; ').map((directive) => {
      const [name, ...values] = directive.split(' ');
      return [name, values];
    }),
  );

it('allows a production build its own files, the API, the images and iyzico’s sandbox', () => {
  const policy = contentSecurityPolicy({
    mode: 'production',
    apiUrl: 'https://api.kovan.example/',
    mediaUrl: 'https://project.supabase.co/storage/v1',
  });

  expect(directives(policy)).toEqual({
    'default-src': ["'none'"],
    'script-src': ["'self'"],
    'style-src': ["'self'", "'unsafe-inline'"],
    'font-src': ["'self'"],
    'img-src': ["'self'", 'data:', 'https://api.kovan.example', 'https://project.supabase.co'],
    'connect-src': ["'self'", 'https://api.kovan.example'],
    'form-action': ["'self'", 'https://sandbox-api.iyzipay.com'],
    'base-uri': ["'none'"],
    'object-src': ["'none'"],
  });
});

it('takes images from the API when no other address is given', () => {
  const policy = contentSecurityPolicy({
    mode: 'production',
    apiUrl: 'https://api.kovan.example',
  });
  expect(directives(policy)['img-src']).toEqual(["'self'", 'data:', 'https://api.kovan.example']);
});

it('knows the simulated bank outside production only', () => {
  expect(bankOrigins('e2e', 'http://localhost:8090/')).toEqual([
    'http://localhost:8090',
    'https://sandbox-api.iyzipay.com',
  ]);
  expect(bankOrigins('production', 'https://api.kovan.example')).toEqual([
    'https://sandbox-api.iyzipay.com',
  ]);
});
