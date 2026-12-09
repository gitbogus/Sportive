// U-007 회원가입 — 입력 검증 규칙(2-2), 아이디 중복 확인(MEM-002)
import { type FormEvent, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { authApi } from '../../api';
import { useAuth } from '../../hooks/useAuth';
import { useToast } from '../../hooks/useToast';
import { Field } from '../../components/ui';
import { errorMessage, isApiError } from '../../api/client';
import { validators } from '../../utils/rules';

type Form = { loginId: string; password: string; passwordConfirm: string; name: string; email: string; phone: string };

export default function SignupPage() {
  const [form, setForm] = useState<Form>({ loginId: '', password: '', passwordConfirm: '', name: '', email: '', phone: '' });
  const [errors, setErrors] = useState<Partial<Record<keyof Form, string>>>({});
  const [idChecked, setIdChecked] = useState<string | null>(null);
  const [idMessage, setIdMessage] = useState('');
  const [pending, setPending] = useState(false);
  const { login } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();

  const set = (k: keyof Form) => (e: { target: { value: string } }) => {
    let v = e.target.value;
    if (k === 'phone') {
      const d = v.replace(/\D/g, '').slice(0, 11);
      v = d.length > 7 ? `${d.slice(0, 3)}-${d.slice(3, 7)}-${d.slice(7)}` : d.length > 3 ? `${d.slice(0, 3)}-${d.slice(3)}` : d;
    }
    if (k === 'loginId') {
      setIdChecked(null);
      setIdMessage('');
    }
    setForm((f) => ({ ...f, [k]: v }));
  };

  const checkId = async () => {
    const err = validators.loginId(form.loginId);
    if (err) return setErrors((e) => ({ ...e, loginId: err }));
    const { available } = await authApi.checkLoginId(form.loginId);
    if (available) {
      setIdChecked(form.loginId);
      setIdMessage('사용 가능한 아이디입니다.');
      setErrors((e) => ({ ...e, loginId: '' }));
    } else {
      setIdChecked(null);
      setErrors((e) => ({ ...e, loginId: '이미 사용 중인 아이디입니다.' }));
    }
  };

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const errs: Partial<Record<keyof Form, string>> = {
      loginId: validators.loginId(form.loginId) || (idChecked !== form.loginId ? '아이디 중복 확인을 해 주세요.' : ''),
      password: validators.password(form.password),
      passwordConfirm: form.password === form.passwordConfirm ? '' : '비밀번호가 일치하지 않습니다.',
      name: validators.name(form.name),
      email: validators.email(form.email),
      phone: validators.phone(form.phone),
    };
    setErrors(errs);
    if (Object.values(errs).some(Boolean)) return;
    setPending(true);
    try {
      await authApi.signup({ loginId: form.loginId, password: form.password, name: form.name.trim(), email: form.email, phone: form.phone });
      await login(form.loginId, form.password);
      toast('회원가입이 완료되었습니다.');
      navigate('/', { replace: true });
    } catch (err) {
      if (isApiError(err) && err.errors) setErrors(Object.fromEntries(err.errors.map((x) => [x.field, x.reason])));
      else toast(errorMessage(err), 'error');
      setPending(false);
    }
  };

  return (
    <div className="container">
      <div className="auth-wrap">
        <h1>회원가입</h1>
        <p>가입 후 장바구니·주문·리뷰를 이용할 수 있습니다.</p>
        <form onSubmit={onSubmit} noValidate>
          <div className="field-inline">
            <Field label="아이디" autoComplete="username" value={form.loginId} onChange={set('loginId')} error={errors.loginId} hint={idMessage || '영문 소문자·숫자 4~20자'} testId="signup-id-input" />
            <button type="button" className="btn btn--secondary btn--sm" onClick={checkId} data-testid="signup-check-id-btn">
              중복 확인
            </button>
          </div>
          <Field label="비밀번호" type="password" autoComplete="new-password" value={form.password} onChange={set('password')} error={errors.password} hint="8~20자, 영문·숫자·특수문자 각 1개 이상" testId="signup-password-input" />
          <Field label="비밀번호 확인" type="password" autoComplete="new-password" value={form.passwordConfirm} onChange={set('passwordConfirm')} error={errors.passwordConfirm} testId="signup-password-confirm-input" />
          <Field label="이름" autoComplete="name" value={form.name} onChange={set('name')} error={errors.name} testId="signup-name-input" />
          <Field label="이메일" type="email" autoComplete="email" value={form.email} onChange={set('email')} error={errors.email} testId="signup-email-input" />
          <Field label="연락처" type="tel" autoComplete="tel" placeholder="010-0000-0000" value={form.phone} onChange={set('phone')} error={errors.phone} testId="signup-phone-input" />
          <button type="submit" className="btn btn--primary btn--block" disabled={pending} data-testid="signup-submit-btn">
            {pending ? '가입 중…' : '가입하기'}
          </button>
        </form>
        <p className="auth-alt">
          이미 회원이신가요? <Link to="/login">로그인</Link>
        </p>
      </div>
    </div>
  );
}
