package com.sportive.coupon;

import com.sportive.audit.AuditLogService;
import com.sportive.audit.AuditLogService.TargetType;
import com.sportive.common.ApiException;
import com.sportive.common.PageResponse;
import com.sportive.common.Rules;
import com.sportive.coupon.CouponDtos.CouponDto;
import com.sportive.coupon.CouponDtos.CouponOption;
import com.sportive.coupon.CouponDtos.CreateCouponRequest;
import com.sportive.coupon.CouponDtos.IssueRequest;
import com.sportive.coupon.CouponDtos.IssueResult;
import com.sportive.coupon.CouponDtos.MemberCouponDto;
import com.sportive.coupon.CouponDtos.UpdateCouponRequest;
import com.sportive.member.Member;
import com.sportive.member.MemberRepository;
import com.sportive.order.Order;
import com.sportive.security.AuthMember;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 쿠폰 (docs/design/coupon_point.md CPN-001 ~ CPN-010, BR-011 ~ BR-019) */
@Service
@Transactional
public class CouponService {

	private static final Pattern CODE = Pattern.compile("^[A-Z0-9]{4,20}$");
	private static final int MAX_ISSUE_IDS = 1_000;

	private final CouponRepository couponRepository;
	private final MemberCouponRepository memberCouponRepository;
	private final MemberRepository memberRepository;
	private final NamedParameterJdbcTemplate jdbc;
	private final EntityManager em;
	private final AuditLogService audit;

	public CouponService(CouponRepository couponRepository, MemberCouponRepository memberCouponRepository, MemberRepository memberRepository,
			NamedParameterJdbcTemplate jdbc, EntityManager em, AuditLogService audit) {
		this.couponRepository = couponRepository;
		this.memberCouponRepository = memberCouponRepository;
		this.memberRepository = memberRepository;
		this.jdbc = jdbc;
		this.em = em;
		this.audit = audit;
	}

	// ───────────────────────── 관리자 ─────────────────────────

	/** CPN-001 */
	public CouponDto create(AuthMember admin, CreateCouponRequest req) {
		String name = Rules.trim(req.name());
		String code = Rules.trim(req.code()).toUpperCase();
		Coupon.DiscountType type = req.discountType();
		Coupon.IssueType issueType = req.issueType();
		int value = req.discountValue() == null ? 0 : req.discountValue();
		int minOrder = req.minOrderAmount() == null ? 0 : req.minOrderAmount();
		boolean fixed = type == Coupon.DiscountType.FIXED;

		var errors = Rules.errors()
				.require(!name.isEmpty() && name.length() <= 50, "name", "쿠폰 이름은 1~50자입니다.")
				.require(type != null, "discountType", "할인 방식(FIXED/PERCENT)을 선택해 주세요.")
				.require(issueType != null, "issueType", "발급 방식(ADMIN/CODE/SIGNUP)을 선택해 주세요.")
				.require(minOrder >= 0 && minOrder <= 10_000_000, "minOrderAmount", "최소 주문 금액은 0~10,000,000원입니다.")
				.require(req.validFrom() != null, "validFrom", "사용 시작일을 입력해 주세요.")
				.require(req.validTo() != null, "validTo", "사용 종료일을 입력해 주세요.")
				.require(req.validDays() == null || (req.validDays() >= 1 && req.validDays() <= 365), "validDays", "발급 후 사용 가능 일수는 1~365일입니다.")
				.require(req.totalQuantity() == null || (req.totalQuantity() >= 1 && req.totalQuantity() <= 1_000_000), "totalQuantity",
						"발급 수량은 1~1,000,000장입니다.");
		if (type != null) {
			errors.require(fixed ? value >= 100 && value <= 1_000_000 : value >= 1 && value <= 90, "discountValue",
					fixed ? "정액 할인은 100~1,000,000원입니다." : "정률 할인은 1~90%입니다.");
			errors.require(fixed ? req.maxDiscount() == null : req.maxDiscount() == null || (req.maxDiscount() >= 100 && req.maxDiscount() <= 1_000_000),
					"maxDiscount", fixed ? "정액 쿠폰에는 최대 할인 금액을 쓰지 않습니다." : "최대 할인 금액은 100~1,000,000원입니다.");
			// 정액 쿠폰은 할인 후 결제 금액이 남도록 최소 주문 금액이 할인액보다 커야 한다
			errors.require(!fixed || value < 100 || minOrder > value, "minOrderAmount", "정액 쿠폰의 최소 주문 금액은 할인 금액보다 커야 합니다.");
		}
		if (req.validFrom() != null && req.validTo() != null) {
			errors.require(!req.validFrom().isAfter(req.validTo()), "validTo", "종료일은 시작일 이후여야 합니다.");
			errors.require(!req.validTo().isBefore(Rules.today()), "validTo", "종료일은 오늘 이후여야 합니다.");
		}
		if (issueType == Coupon.IssueType.CODE) {
			errors.require(CODE.matcher(code).matches(), "code", "쿠폰 코드는 영문 대문자·숫자 4~20자입니다.");
		} else if (issueType != null) {
			errors.require(code.isEmpty(), "code", "쿠폰 코드는 코드 등록(CODE) 쿠폰에만 씁니다.");
		}
		errors.throwIfAny();

		if (issueType == Coupon.IssueType.CODE && couponRepository.existsByCode(code)) {
			throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_COUPON_CODE", "이미 사용 중인 쿠폰 코드입니다.",
					List.of(new ApiException.FieldError("code", "이미 사용 중인 쿠폰 코드입니다.")));
		}
		Coupon c = new Coupon(name, issueType == Coupon.IssueType.CODE ? code : null, type, value, fixed ? null : req.maxDiscount(), minOrder,
				req.validFrom(), req.validTo(), req.validDays(), issueType, req.totalQuantity(), admin.loginId());
		CouponDto created = CouponDto.from(couponRepository.save(c), 0, 0);
		audit.record(admin, "COUPON_CREATE", TargetType.COUPON, created.couponId(), "쿠폰 생성: " + name, null, created);
		return created;
	}

	/** 이름·상태 변경 (CPN-009 중지) */
	public CouponDto update(AuthMember admin, Long couponId, UpdateCouponRequest req) {
		Coupon c = couponRepository.findById(couponId).orElseThrow(CouponService::couponNotFound);
		Map<String, Object> before = new java.util.LinkedHashMap<>();
		Map<String, Object> after = new java.util.LinkedHashMap<>();
		if (req.name() == null && req.status() == null) {
			throw ApiException.validation("변경할 항목(name, status)이 없습니다.");
		}
		if (req.name() != null) {
			String name = req.name().trim();
			Rules.errors().require(!name.isEmpty() && name.length() <= 50, "name", "쿠폰 이름은 1~50자입니다.").throwIfAny();
			if (!name.equals(c.getName())) {
				before.put("name", c.getName());
				after.put("name", name);
			}
			c.setName(name);
		}
		if (req.status() != null) {
			if (req.status() != c.getStatus()) {
				before.put("status", c.getStatus());
				after.put("status", req.status());
			}
			c.setStatus(req.status());
		}
		if (!after.isEmpty()) {
			audit.record(admin, "COUPON_UPDATE", TargetType.COUPON, c.getId(), "쿠폰 변경: " + c.getName(), before, after);
		}
		return withStats(List.of(c)).get(0);
	}

	@Transactional(readOnly = true)
	public PageResponse<CouponDto> list(Coupon.Status status, Integer page, Integer size) {
		var slice = PageResponse.Slice.of(page, size, 20, couponRepository.search(status, PageRequest.of(0, 1)).getTotalElements());
		List<Coupon> coupons = couponRepository.search(status, PageRequest.of(slice.number(), slice.size())).getContent();
		return slice.wrap(withStats(coupons));
	}

	@Transactional(readOnly = true)
	public CouponDto get(Long couponId) {
		return withStats(List.of(couponRepository.findById(couponId).orElseThrow(CouponService::couponNotFound))).get(0);
	}

	/** CPN-010: 사용 수, 할인 총액 (현재 사용 완료 상태인 쿠폰 기준: 환불되면 빠진다) */
	private List<CouponDto> withStats(List<Coupon> coupons) {
		if (coupons.isEmpty()) {
			return List.of();
		}
		Map<Long, long[]> stats = new HashMap<>();
		jdbc.query("""
				SELECT mc.coupon_id, COUNT(*) AS used, COALESCE(SUM(o.coupon_discount), 0) AS discount
				FROM member_coupon mc JOIN orders o ON o.order_id = mc.used_order_id
				WHERE mc.status = 'USED' AND mc.coupon_id IN (:ids)
				GROUP BY mc.coupon_id
				""", new MapSqlParameterSource("ids", coupons.stream().map(Coupon::getId).toList()),
				rs -> {
					stats.put(rs.getLong("coupon_id"), new long[] { rs.getLong("used"), rs.getLong("discount") });
				});
		return coupons.stream().map(c -> {
			long[] s = stats.getOrDefault(c.getId(), new long[2]);
			return CouponDto.from(c, s[0], s[1]);
		}).toList();
	}

	/** CPN-002: 특정 회원 또는 전체 회원(정상 상태 일반 회원)에게 지급. 이미 받은 회원은 건너뛴다. */
	public IssueResult issue(AuthMember admin, Long couponId, IssueRequest req) {
		boolean all = Boolean.TRUE.equals(req.all());
		Set<Long> ids = req.memberIds() == null ? Set.of() : new LinkedHashSet<>(req.memberIds().stream().filter(Objects::nonNull).toList());
		if (all == !ids.isEmpty()) {
			throw ApiException.validation("지급 대상(memberIds)과 전체 지급(all) 중 하나만 지정해 주세요.", "memberIds", "대상 지정");
		}
		if (ids.size() > MAX_ISSUE_IDS) {
			throw ApiException.validation("한 번에 최대 " + MAX_ISSUE_IDS + "명까지 지정할 수 있습니다.", "memberIds", "최대 1,000명");
		}
		Coupon c = couponRepository.lockById(couponId).orElseThrow(CouponService::couponNotFound);
		Instant now = Instant.now();
		if (!c.isActive() || now.isAfter(c.getValidTo())) {
			throw ApiException.conflict("COUPON_UNAVAILABLE", "중지되었거나 사용 기간이 끝난 쿠폰은 지급할 수 없습니다.");
		}

		String target = "FROM member m WHERE m.role = 'USER' AND m.status = 'ACTIVE'" + (all ? "" : " AND m.member_id IN (:ids)");
		var params = new MapSqlParameterSource("couponId", c.getId()).addValue("ids", ids.isEmpty() ? List.of(-1L) : ids)
				.addValue("expiresAt", Timestamp.from(c.expiresAtFor(now))).addValue("now", Timestamp.from(now));
		int fresh = count("SELECT COUNT(*) " + target
				+ " AND NOT EXISTS (SELECT 1 FROM member_coupon mc WHERE mc.member_id = m.member_id AND mc.coupon_id = :couponId)", params);
		if (c.getTotalQuantity() != null && fresh > c.remaining()) {
			throw ApiException.conflict("COUPON_SOLD_OUT", "남은 발급 수량(" + c.remaining() + "장)보다 지급 대상(" + fresh + "명)이 많습니다.");
		}
		int requested = all ? count("SELECT COUNT(*) " + target, params) : ids.size();
		int inserted = jdbc.update("INSERT INTO member_coupon (member_id, coupon_id, expires_at, issued_at) SELECT m.member_id, :couponId, :expiresAt, :now "
				+ target + " ON CONFLICT (member_id, coupon_id) DO NOTHING", params);
		int beforeCount = c.getIssuedCount();
		c.setIssuedCount(beforeCount + inserted);
		Map<String, Object> issuedTo = new java.util.LinkedHashMap<>();
		issuedTo.put("all", all);
		if (!all) {
			issuedTo.put("memberIds", ids);
		}
		issuedTo.put("issued", inserted);
		issuedTo.put("skipped", requested - inserted);
		audit.record(admin, "COUPON_ISSUE", TargetType.COUPON, c.getId(),
				"쿠폰 지급: " + c.getName() + " — " + (all ? "전체 회원 " : "") + inserted + "명", Map.of("issuedCount", beforeCount),
				Map.of("issuedCount", c.getIssuedCount(), "target", issuedTo));
		return new IssueResult(inserted, requested - inserted);
	}

	private int count(String sql, MapSqlParameterSource params) {
		Integer n = jdbc.queryForObject(sql, params, Integer.class);
		return n == null ? 0 : n;
	}

	// ───────────────────────── 회원 ─────────────────────────

	/** CPN-003: 쿠폰 코드 등록. 쿠폰 행을 잠가 발급 수량을 넘지 않게 한다. */
	public MemberCouponDto claim(Long memberId, String rawCode) {
		String code = Rules.trim(rawCode).toUpperCase();
		if (code.isEmpty()) {
			throw ApiException.validation("쿠폰 코드를 입력해 주세요.", "code", "필수");
		}
		Coupon c = couponRepository.lockByCode(code).filter(x -> x.getIssueType() == Coupon.IssueType.CODE)
				.orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "COUPON_CODE_INVALID", "존재하지 않는 쿠폰 코드입니다.",
						List.of(new ApiException.FieldError("code", "존재하지 않는 쿠폰 코드입니다."))));
		Instant now = Instant.now();
		if (!c.isActive() || now.isBefore(c.getValidFrom()) || now.isAfter(c.getValidTo())) {
			throw ApiException.conflict("COUPON_UNAVAILABLE", "지금은 등록할 수 없는 쿠폰입니다. (중지 또는 등록 기간 아님)");
		}
		if (memberCouponRepository.existsByMemberIdAndCouponId(memberId, c.getId())) {
			throw ApiException.conflict("COUPON_ALREADY_ISSUED", "이미 받은 쿠폰입니다.");
		}
		if (c.soldOut()) {
			throw ApiException.conflict("COUPON_SOLD_OUT", "준비된 쿠폰이 모두 소진되었습니다.");
		}
		MemberCoupon mc = memberCouponRepository.save(new MemberCoupon(memberRepository.getReferenceById(memberId), c, now));
		c.setIssuedCount(c.getIssuedCount() + 1);
		return MemberCouponDto.from(mc, now, null);
	}

	/** CPN-004: 회원가입 시 가입 축하 쿠폰 지급 */
	public void issueSignupCoupons(Member member) {
		Instant now = Instant.now();
		for (Coupon found : couponRepository.findSignupCoupons(now)) {
			Coupon c = couponRepository.lockById(found.getId()).orElseThrow();
			if (c.soldOut() || memberCouponRepository.existsByMemberIdAndCouponId(member.getId(), c.getId())) {
				continue;
			}
			memberCouponRepository.save(new MemberCoupon(member, c, now));
			c.setIssuedCount(c.getIssuedCount() + 1);
		}
	}

	/** CPN-005: 내 쿠폰함. status 가 있으면 그 상태만 */
	@Transactional(readOnly = true)
	public List<MemberCouponDto> mine(Long memberId, MemberCoupon.View status) {
		Instant now = Instant.now();
		List<MemberCoupon> list = memberCouponRepository.findMine(memberId).stream()
				.filter(mc -> status == null || mc.view(now) == status).toList();
		List<Long> orderIds = list.stream().map(MemberCoupon::getUsedOrderId).filter(Objects::nonNull).toList();
		Map<Long, String> orderNos = new HashMap<>();
		if (!orderIds.isEmpty()) {
			em.createQuery("select o.id, o.orderNo from Order o where o.id in :ids", Object[].class).setParameter("ids", orderIds)
					.getResultList().forEach(r -> orderNos.put((Long) r[0], (String) r[1]));
		}
		return list.stream().map(mc -> MemberCouponDto.from(mc, now, orderNos.get(mc.getUsedOrderId()))).toList();
	}

	// ───────────────────────── 주문·결제 연동 ─────────────────────────

	/**
	 * CPN-006: 주문서 쿠폰 목록 — 기간 만료·사용 완료는 빼고, 쓸 수 있는 쿠폰부터 할인액 큰 순, 같으면 만료가 빠른 순.
	 * 첫 번째 쿠폰이 쓸 수 있으면 주문서가 자동으로 고르는 추천 쿠폰이다 (UX-004).
	 */
	@Transactional(readOnly = true)
	public List<CouponOption> options(Long memberId, int itemsAmount) {
		Instant now = Instant.now();
		return memberCouponRepository.findMine(memberId).stream()
				.filter(mc -> mc.view(now) == MemberCoupon.View.AVAILABLE)
				.map(mc -> {
					Coupon c = mc.getCoupon();
					MemberCoupon.Unusable reason = mc.unusableReason(itemsAmount, now);
					return new CouponOption(mc.getId(), c.getName(), c.getDiscountType(), c.getDiscountValue(), c.getMaxDiscount(),
							c.getMinOrderAmount(), mc.getExpiresAt(), reason == null ? c.discountFor(itemsAmount) : 0, reason == null, reason);
				})
				.sorted(Comparator.comparing(CouponOption::usable).reversed().thenComparing(Comparator.comparingInt(CouponOption::discount).reversed())
						.thenComparing(CouponOption::expiresAt).thenComparing(CouponOption::memberCouponId))
				.toList();
	}

	public record Applied(MemberCoupon memberCoupon, int discount) {
	}

	/** 주문 생성 시 검증 (BR-016: 검증만 하고 사용 처리는 결제 성공 시) */
	@Transactional(readOnly = true)
	public Applied validateForOrder(Long memberId, Long memberCouponId, int itemsAmount) {
		MemberCoupon mc = memberCouponRepository.findWithCoupon(memberCouponId)
				.filter(x -> x.getMember().getId().equals(memberId))
				.orElseThrow(CouponService::memberCouponNotFound);
		MemberCoupon.Unusable reason = mc.unusableReason(itemsAmount, Instant.now());
		if (reason == MemberCoupon.Unusable.MIN_ORDER_AMOUNT) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "COUPON_MIN_ORDER",
					"최소 주문 금액(" + String.format("%,d", mc.getCoupon().getMinOrderAmount()) + "원) 이상 주문해야 쓸 수 있는 쿠폰입니다.",
					List.of(new ApiException.FieldError("memberCouponId", "최소 주문 금액 미달")));
		}
		if (reason != null) {
			throw unavailable(reason);
		}
		return new Applied(mc, mc.getCoupon().discountFor(itemsAmount));
	}

	/**
	 * CPN-007, BR-017, BR-018: 결제 트랜잭션 안에서 회원 쿠폰 행을 잠그고 다시 검증한 뒤 사용 처리한다.
	 * 쓸 수 없으면 사용 처리하지 않고 이유를 돌려준다.
	 */
	public MemberCoupon.Unusable checkForPayment(Order order) {
		if (order.getMemberCouponId() == null) {
			return null;
		}
		MemberCoupon mc = memberCouponRepository.lockById(order.getMemberCouponId()).orElseThrow(CouponService::memberCouponNotFound);
		if (mc.getStatus() == MemberCoupon.Status.USED && order.getId().equals(mc.getUsedOrderId())) {
			return null; // 이미 이 주문에 사용됨 (재처리)
		}
		return mc.unusableReason(order.getItemsAmount(), Instant.now());
	}

	public void useForPayment(Order order, Instant at) {
		if (order.getMemberCouponId() == null) {
			return;
		}
		MemberCoupon mc = memberCouponRepository.lockById(order.getMemberCouponId()).orElseThrow(CouponService::memberCouponNotFound);
		mc.use(order.getId(), at);
	}

	/** CPN-008: 결제된 주문의 취소·환불 시 복구 */
	public void restoreForRefund(Order order) {
		if (order.getMemberCouponId() == null) {
			return;
		}
		memberCouponRepository.lockById(order.getMemberCouponId())
				.filter(mc -> mc.getStatus() == MemberCoupon.Status.USED && order.getId().equals(mc.getUsedOrderId()))
				.ifPresent(MemberCoupon::restore);
	}

	// ───────────────────────── 오류 ─────────────────────────

	static ApiException couponNotFound() {
		return ApiException.notFound("COUPON_NOT_FOUND", "쿠폰을 찾을 수 없습니다.");
	}

	static ApiException memberCouponNotFound() {
		return ApiException.notFound("COUPON_NOT_FOUND", "보유한 쿠폰이 아닙니다.");
	}

	public static ApiException unavailable(MemberCoupon.Unusable reason) {
		String message = switch (reason) {
			case USED -> "이미 사용한 쿠폰입니다.";
			case EXPIRED -> "사용 기간이 지난 쿠폰입니다.";
			case NOT_STARTED -> "아직 사용 기간이 시작되지 않은 쿠폰입니다.";
			case STOPPED -> "사용이 중지된 쿠폰입니다.";
			case MIN_ORDER_AMOUNT -> "최소 주문 금액에 미달하는 쿠폰입니다.";
		};
		return new ApiException(HttpStatus.CONFLICT, "COUPON_UNAVAILABLE", message);
	}
}
