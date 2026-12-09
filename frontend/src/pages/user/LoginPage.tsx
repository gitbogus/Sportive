// U-007 로그인
import { type FormEvent, useState } from 'react';
import { Link, Navigate, type Location, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import { Field } from '../../components/ui';
import { errorMessage } from '../../api/client';

export default function LoginPage() {
  const { login, member } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: Location } | null)?.from;
  const [loginId, setLoginId] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<{ loginId?: string; password?: string }>({});
  const [formError, setFormError] = useState('');
  const [pending, setPending] = useState(false);

  if (member && !pending) return <Navigate to="/" replace />;

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const errs = { loginId: loginId ? '' : '아이디를 입력해 주세요.', password: password ? '' : '비밀번호를 입력해 주세요.' };
    setErrors(errs);
    if (errs.loginId || errs.password) return;
    setPending(true);
    setFormError('');
    try {
      const m = await login(loginId.trim(), password);
      const fallback = m.role === 'ADMIN' ? '/admin' : '/';
      navigate(from ? `${from.pathname}${from.search ?? ''}` : fallback, { replace: true, state: from?.state });
    } catch (err) {
      setFormError(errorMessage(err));
      setPending(false);
    }
  };

  return (
    <div className="container">
      <div className="auth-wrap">
        <h1>로그인</h1>
        <p>SPORTIVE에 오신 것을 환영합니다.</p>
        <form onSubmit={onSubmit} noValidate>
          <Field label="아이디" autoComplete="username" value={loginId} onChange={(e) => setLoginId(e.target.value)} error={errors.loginId} testId="login-id-input" />
          <Field label="비밀번호" type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} error={errors.password} testId="login-password-input" />
          {formError && (
            <p className="notice-box notice-box--error" role="alert" data-testid="login-error-message">
              {formError}
            </p>
          )}
          <button type="submit" className="btn btn--primary btn--block" disabled={pending} data-testid="login-submit-btn">
            {pending ? '로그인 중…' : '로그인'}
          </button>
        </form>
        <p className="auth-alt">
          아직 회원이 아니신가요? <Link to="/signup">회원가입</Link>
        </p>
        {import.meta.env.DEV && (
          <p className="auth-test-hint">
            개발 모드입니다. 시드 테스트 계정(관리자 <code>admin</code>, 회원 <code>user1</code>·<code>user2</code>)과 비밀번호는 <code>backend/README.md</code>를 참고하세요.
          </p>
        )}
      </div>
    </div>
  );
}
