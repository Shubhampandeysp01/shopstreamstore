import type { Category } from '../types';

export const money = (amount: number) => new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' }).format(amount);

export const date = (value: string) => new Intl.DateTimeFormat('en-US', {
  year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit',
}).format(new Date(value));

export const categories: { value: Category; label: string }[] = [
  { value: 'ELECTRONICS', label: 'Electronics' },
  { value: 'APPAREL', label: 'Apparel' },
  { value: 'HOME', label: 'Home & living' },
];

export const categoryLabel = (category: Category) => categories.find((item) => item.value === category)?.label ?? category;

export const errorMessage = (error: unknown) => error instanceof Error ? error.message : 'Something went wrong. Please try again.';
