import { createCn } from 'cn/config';

/**
 * Joins class names and resolves Tailwind conflicts. The design's own text sizes and radii
 * (src/index.css) are registered so that, for example, `text-label` is not mistaken for a colour
 * and dropped next to `text-ink`.
 */
export const cn = createCn({
  extend: {
    theme: {
      text: ['display', 'page', 'section', 'body', 'control', 'label'],
      radius: ['control', 'card', 'showcase'],
    },
  },
});
