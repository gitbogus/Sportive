import { useMemo } from 'react';
import { useQuery } from '@tanstack/react-query';
import { cartApi, productApi } from '../api';
import type { Category } from '../types';
import { useAuth } from './useAuth';

export const qk = {
  categories: ['categories'] as const,
  brands: ['brands'] as const,
  cart: ['cart'] as const,
  products: (params: object) => ['products', params] as const,
  product: (id: number) => ['product', id] as const,
  reviews: (id: number, sort: string) => ['reviews', id, sort] as const,
  orders: ['orders'] as const,
  order: (no: string) => ['order', no] as const,
};

export const useCategories = () => useQuery({ queryKey: qk.categories, queryFn: productApi.categories, staleTime: Infinity });
export const useBrands = () => useQuery({ queryKey: qk.brands, queryFn: productApi.brands, staleTime: Infinity });

/** 카테고리 ID → 카테고리 / 대분류 ID 조회 (GET /categories 결과 기반) */
export function useCategoryLookup() {
  const { data } = useCategories();
  return useMemo(() => {
    const byId = new Map<number, Category>();
    (data ?? []).forEach((c) => {
      byId.set(c.categoryId, c);
      c.children?.forEach((child) => byId.set(child.categoryId, child));
    });
    const find = (id?: number | null) => (id == null ? undefined : byId.get(id));
    const rootId = (id: number) => {
      const c = byId.get(id);
      return c?.parentId ?? c?.categoryId ?? 0;
    };
    return { find, rootId };
  }, [data]);
}

export function useCart() {
  const { member } = useAuth();
  return useQuery({ queryKey: qk.cart, queryFn: cartApi.list, enabled: !!member });
}
