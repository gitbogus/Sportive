import { Link } from 'react-router-dom';
import type { ProductSummary } from '../types';
import { ProductArt, type ProductArtProps } from './ProductArt';
import { won } from '../utils/format';

/** 상품 이미지 — 품목·색상에 맞춘 상품별 일러스트 (ProductArt 참고) */
export function ProductImage({ name, ...art }: ProductArtProps & { name: string }) {
  return (
    <div className="pimg" role="img" aria-label={`${name} 상품 이미지`} data-testid="product-image">
      <ProductArt {...art} />
    </div>
  );
}

export function ProductCard({ product, rank }: { product: ProductSummary; rank?: number }) {
  return (
    <Link to={`/products/${product.productId}`} className="product-card" data-testid="product-card" data-product-id={product.productId}>
      <div className="product-card__media">
        <ProductImage productId={product.productId} categoryId={product.categoryId} color={product.mainColor} artIndex={product.artIndex} brand={product.brand} name={product.name} />
        {rank != null && <span className="product-card__rank">{rank}</span>}
        {product.soldOut && (
          <span className="badge badge--soldout" data-testid="product-card-soldout-badge">
            품절
          </span>
        )}
      </div>
      <div className="product-card__body">
        <p className="product-card__brand">{product.brand}</p>
        <p className="product-card__name" data-testid="product-card-name">
          {product.name}
        </p>
        <p className={`product-card__price ${product.soldOut ? 'is-soldout' : ''}`} data-testid="product-card-price">
          {won(product.price)}
        </p>
        {product.reviewCount > 0 && (
          <p className="product-card__meta">
            ★ {product.avgRating.toFixed(1)} <span>({product.reviewCount.toLocaleString()})</span>
          </p>
        )}
      </div>
    </Link>
  );
}
