package com.skybook.blackbox;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skybook.authentication.application.AuthResult;
import com.skybook.authentication.application.AuthenticateUserUseCase;
import com.skybook.authentication.application.RegisterUserUseCase;
import com.skybook.authentication.presentation.AuthController;
import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.exception.GlobalExceptionHandler;
import com.skybook.shared.security.AuthenticatedUser;
import com.skybook.users.application.UserProfileService;
import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRole;
import com.skybook.users.presentation.UserController;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

class AuthAndUserApiBlackBoxTest {

    private final UUID userId = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private RegisterUserUseCase registerUserUseCase;
    private AuthenticateUserUseCase authenticateUserUseCase;
    private UserProfileService userProfileService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        registerUserUseCase = mock(RegisterUserUseCase.class);
        authenticateUserUseCase = mock(AuthenticateUserUseCase.class);
        userProfileService = mock(UserProfileService.class);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        AuthenticatedUser principal = new AuthenticatedUser(userId, "claire@skybook.io", "CUSTOMER");
        HandlerMethodArgumentResolver authPrincipalResolver = new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.hasParameterAnnotation(AuthenticationPrincipal.class)
                        && parameter.getParameterType().equals(AuthenticatedUser.class);
            }

            @Override
            public Object resolveArgument(
                    MethodParameter parameter,
                    ModelAndViewContainer mavContainer,
                    NativeWebRequest webRequest,
                    WebDataBinderFactory binderFactory
            ) {
                return principal;
            }
        };

        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AuthController(registerUserUseCase, authenticateUserUseCase),
                        new UserController(userProfileService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .setCustomArgumentResolvers(authPrincipalResolver)
                .build();
    }

    @Test
    void registerReturnsCreatedContractAndRejectsInvalidOrDuplicateEmail() throws Exception {
        UserAccount account = new UserAccount(
                userId, "claire@skybook.io", "hash", "Claire Laurent", "+33102030405",
                UserRole.CUSTOMER, true, Instant.now(), Instant.now()
        );
        when(registerUserUseCase.execute("claire@skybook.io", "StrongPass123!", "Claire Laurent", "+33102030405"))
                .thenReturn(new AuthResult(account, "jwt-token-01", 3600L));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "claire@skybook.io",
                                  "password": "StrongPass123!",
                                  "fullName": "Claire Laurent",
                                  "phone": "+33102030405"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("jwt-token-01"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("claire@skybook.io"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "not-an-email",
                                  "password": "123",
                                  "fullName": "A"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        when(registerUserUseCase.execute(anyString(), anyString(), anyString(), isNull()))
                .thenThrow(new ConflictException("EMAIL_EXISTS", "Email already registered"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "dup@skybook.io",
                                  "password": "StrongPass123!",
                                  "fullName": "Duplicate User"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_EXISTS"));
    }

    @Test
    void loginReturns200OrUnauthorizedOnInvalidCredentials() throws Exception {
        UserAccount account = new UserAccount(
                userId, "claire@skybook.io", "hash", "Claire Laurent", null,
                UserRole.CUSTOMER, true, Instant.now(), Instant.now()
        );
        when(authenticateUserUseCase.execute("claire@skybook.io", "StrongPass123!"))
                .thenReturn(new AuthResult(account, "jwt-login-ok", 3600L));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "claire@skybook.io",
                                  "password": "StrongPass123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-login-ok"));

        when(authenticateUserUseCase.execute("claire@skybook.io", "WrongPass"))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "claire@skybook.io",
                                  "password": "WrongPass"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void profileGetAndPutValidateAndReturnProfileContract() throws Exception {
        UserAccount updated = new UserAccount(
                userId, "claire@skybook.io", "hash", "Claire Laurent-VIP", "+5511999990000",
                UserRole.CUSTOMER, true, Instant.now(), Instant.now()
        );
        when(userProfileService.getProfile(userId)).thenReturn(updated);
        when(userProfileService.updateProfile(userId, "Claire Laurent-VIP", "+5511999990000"))
                .thenReturn(updated);

        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Claire Laurent-VIP"))
                .andExpect(jsonPath("$.email").value("claire@skybook.io"));

        mockMvc.perform(put("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Claire Laurent-VIP",
                                  "phone": "+5511999990000"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("+5511999990000"));

        mockMvc.perform(put("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "A"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.fullName").exists());
    }
}
