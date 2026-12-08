package kz.techshop.security;

import kz.techshop.common.BusinessException;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.regex.Pattern;

/** Fills controller parameters of type Owner from the token or from the X-Guest-Id header. */
public class OwnerResolver implements HandlerMethodArgumentResolver {
    public static final String GUEST_HEADER = "X-Guest-Id";
    private static final Pattern GUEST_ID = Pattern.compile("^[a-zA-Z0-9-]{16,64}$");

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == Owner.class;
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer container,
                                  NativeWebRequest request, WebDataBinderFactory binders) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthUser user) return Owner.ofUser(user);
        String guest = request.getHeader(GUEST_HEADER);
        if (guest == null || !GUEST_ID.matcher(guest).matches()) throw new BusinessException("loginRequired");
        return Owner.ofGuest(guest);
    }
}
