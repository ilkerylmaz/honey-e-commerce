import { z } from 'zod';

/*
 * Import z from here, not from the package: zod otherwise compiles its checks with `new Function`, which the Content
 * Security Policy of the built shop forbids and reports (spec F6 §6.2). Must run before the first schema is made.
 */
z.config({ jitless: true });

export { z };
