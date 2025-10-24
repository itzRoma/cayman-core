package com.itzroma.cayman.security;

import com.itzroma.cayman.domain.entity.UserEntity;
import com.itzroma.cayman.repository.UserRepository;
import com.itzroma.cayman.service.JwtProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class OAuth2SuccessHandler implements AuthenticationSuccessHandler {
    private final JwtProvider jwtProvider;
    private final UserRepository userRepository;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        OAuth2User oauthUser = (OAuth2User) authentication.getPrincipal();
        String email = oauthUser.getAttribute("email");
        String name = oauthUser.getAttribute("name");

        userRepository.findByEmail(email)
                .orElseGet(() -> userRepository.save(new UserEntity(email, name)));

        String token = jwtProvider.generateToken(email);

        String redirectParam = request.getParameter("redirect_uri");
        String safeRedirect = (redirectParam != null && redirectParam.startsWith("/")) ? redirectParam : "/";

        response.sendRedirect("http://localhost:5173/oauth2/callback?token=" + token + "&redirect=" + safeRedirect);
    }
}
