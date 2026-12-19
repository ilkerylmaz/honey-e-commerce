import { createCn } from 'cn/engine';
import tables from './cn-tables';

/**
 * Joins class names and resolves Tailwind conflicts. Use this one, not the package's own `cn`: only
 * cn-tables.ts knows the design's text sizes and radii, so that, for example, `text-label` is not
 * mistaken for a colour and dropped next to `text-ink`. vite.config.ts generates the file from
 * src/index.css; compiling the same rules in the browser would cost every visitor 5 kB (spec F6 §5.3).
 */
export const cn = createCn(tables);
