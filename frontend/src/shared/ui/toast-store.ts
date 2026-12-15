import { create } from 'zustand';

export type ToastMessage = {
  id: string;
  tone: 'info' | 'error';
  title: string;
  lines: string[];
};

type ToastState = {
  toasts: ToastMessage[];
  add: (toast: ToastMessage) => void;
  remove: (id: string) => void;
};

export const useToastStore = create<ToastState>()((set) => ({
  toasts: [],
  add: (toast) => set((state) => ({ toasts: [...state.toasts, toast] })),
  remove: (id) => set((state) => ({ toasts: state.toasts.filter((toast) => toast.id !== id) })),
}));

/**
 * Shows a message in the corner of any page, for things without a place of their own on it. Takes
 * finished texts (i18n), and can be called outside React.
 */
export function showToast({
  tone = 'info',
  title,
  lines = [],
}: Pick<ToastMessage, 'title'> & Partial<Omit<ToastMessage, 'id' | 'title'>>): void {
  useToastStore.getState().add({ id: crypto.randomUUID(), tone, title, lines });
}
