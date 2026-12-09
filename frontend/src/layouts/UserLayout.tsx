import { type FormEvent, useEffect, useState } from 'react';
import { Link, Outlet, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import { useCart, useCategories } from '../hooks/queries';
import { useToast } from '../hooks/useToast';

export function Logo({ light }: { light?: boolean }) {
  return (
    <Link to="/" className={`logo ${light ? 'logo--light' : ''}`} aria-label="SPORTIVE 홈" data-testid="header-logo">
      SPORT<span className="logo__i">I</span>VE
    </Link>
  );
}

function Header() {
  const { member, logout } = useAuth();
  const { data: cart } = useCart();
  const { data: categories } = useCategories();
  const navigate = useNavigate();
  const location = useLocation();
  const [params] = useSearchParams();
  const toast = useToast();
  const [q, setQ] = useState(params.get('q') ?? '');
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    setMenuOpen(false);
  }, [location.pathname, location.search]);

  const onSearch = (e: FormEvent) => {
    e.preventDefault();
    const keyword = q.trim();
    if (keyword.length < 2) {
      toast('검색어는 2자 이상 입력해 주세요.', 'error');
      return;
    }
    navigate(`/products?q=${encodeURIComponent(keyword)}`);
  };

  const cartCount = cart?.length ?? 0;

  return (
    <header className="site-header">
      <div className="topbar">가상 쇼핑몰 · 실제 결제와 배송은 이루어지지 않습니다 · 50,000원 이상 무료배송</div>
      <div className="container header-main">
        <button type="button" className="icon-btn menu-toggle" aria-label="카테고리 메뉴" aria-expanded={menuOpen} onClick={() => setMenuOpen((v) => !v)}>
          ☰
        </button>
        <Logo />
        {/* 검색창과 카테고리 메뉴를 한 열에 쌓아 메뉴가 검색창 바로 아래 가운데에 오게 한다 */}
        <div className="header-center">
        <form className="search" role="search" onSubmit={onSearch}>
          <label htmlFor="header-search" className="sr-only">
            상품 검색
          </label>
          <input id="header-search" type="search" placeholder="상품명 또는 브랜드 검색" value={q} onChange={(e) => setQ(e.target.value)} data-testid="header-search-input" />
          <button type="submit" aria-label="검색" data-testid="header-search-btn">
            <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
              <circle cx="11" cy="11" r="7" fill="none" stroke="currentColor" strokeWidth="2" />
              <path d="M20 20l-4-4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
            </svg>
          </button>
        </form>
        <nav className={`category-nav ${menuOpen ? 'is-open' : ''}`} aria-label="상품 카테고리">
          <ul>
            <li>
              <Link to="/products?sort=popular" className="category-nav__top">
                BEST
              </Link>
            </li>
            <li>
              <Link to="/products?sort=latest" className="category-nav__top">
                NEW
              </Link>
            </li>
            {categories?.map((c) => (
              <li key={c.categoryId} className="category-nav__item">
                <Link to={`/products?category=${c.categoryId}`} className="category-nav__top" data-testid={`nav-category-${c.categoryId}`}>
                  {c.name}
                </Link>
                <ul className="category-nav__sub">
                  {c.children?.map((s) => (
                    <li key={s.categoryId}>
                      <Link to={`/products?category=${s.categoryId}`}>{s.name}</Link>
                    </li>
                  ))}
                </ul>
              </li>
            ))}
          </ul>
        </nav>
        </div>
        <nav className="header-actions" aria-label="회원 메뉴">
          {member ? (
            <>
              {member.role === 'ADMIN' && (
                <Link to="/admin" className="header-link" data-testid="header-admin-link">
                  관리자
                </Link>
              )}
              <Link to="/mypage" className="header-link" data-testid="header-member-name">
                {member.name}님
              </Link>
              <button
                type="button"
                className="header-link"
                onClick={async () => {
                  await logout();
                  navigate('/');
                }}
                data-testid="header-logout-btn"
              >
                로그아웃
              </button>
            </>
          ) : (
            <>
              <Link to="/login" state={{ from: location }} className="header-link" data-testid="header-login-link">
                로그인
              </Link>
              <Link to="/signup" className="header-link hide-sm">
                회원가입
              </Link>
            </>
          )}
          <Link to="/support" className="header-link" data-testid="header-support-link">
            고객센터
          </Link>
          <Link to="/cart" className="cart-link" aria-label={`장바구니 ${cartCount}개`} data-testid="header-cart-link">
            <svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true">
              <path d="M5 7h14l-1.5 12h-11z" fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" />
              <path d="M9 7a3 3 0 016 0" fill="none" stroke="currentColor" strokeWidth="2" />
            </svg>
            <span className="cart-badge" data-testid="header-cart-count">
              {cartCount}
            </span>
          </Link>
        </nav>
      </div>
    </header>
  );
}

function Footer() {
  return (
    <footer className="site-footer" data-testid="site-footer">
      <div className="container footer-grid">
        <div>
          <Logo light />
          <p className="footer-tagline">MOVE YOUR LIMITS</p>
          <p className="footer-notice" data-testid="footer-mock-notice">
            본 사이트는 웹 개발 및 자동화 테스트 실습을 위한 <strong>가상 쇼핑몰</strong>입니다. 표시되는 상품·브랜드·가격은 모두 가상 데이터이며 실제
            결제와 배송은 이루어지지 않습니다.
          </p>
        </div>
        <div>
          <h2 className="footer-title">고객센터</h2>
          <p className="footer-strong">1588-0000 (가상)</p>
          <p>평일 10:00 – 17:00 · 주말·공휴일 휴무</p>
          <Link to="/support">공지사항 · 1:1 문의</Link>
        </div>
        <div>
          <h2 className="footer-title">회사 정보</h2>
          <p>상호: SPORTIVE (가상) · 대표: 홍길동</p>
          <p>주소: 서울특별시 어딘가 (가상 주소)</p>
          <p>사업자등록번호: 000-00-00000 (가상)</p>
        </div>
      </div>
      <div className="container footer-bottom">© 2026 SPORTIVE. Test project — not a real store.</div>
    </footer>
  );
}

export default function UserLayout() {
  const { pathname } = useLocation();
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [pathname]);
  return (
    <div className="app-shell">
      <a href="#main" className="skip-link">
        본문 바로가기
      </a>
      <Header />
      <main id="main" className="site-main">
        <Outlet />
      </main>
      <Footer />
    </div>
  );
}
