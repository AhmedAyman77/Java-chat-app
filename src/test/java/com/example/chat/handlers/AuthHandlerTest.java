package com.example.chat.handlers;

import com.example.chat.dtos.LoginRequest;
import com.example.chat.dtos.LoginResponse;
import com.example.chat.dtos.RegisterRequest;
import com.example.chat.dtos.UserResponse;
import com.example.chat.models.Users;
import com.example.chat.services.AuthService;
import com.example.chat.utils.CustomException;
import com.example.chat.utils.ErrorWriter;
import com.example.chat.utils.GlobalExceptionHandler;
import com.example.chat.utils.RequestValidator;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.HandlerStrategies;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthHandlerTest {
    @Mock
    private AuthService authService;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        Validator validator = Validation.byDefaultProvider()
                .configure()
                .messageInterpolator(new ParameterMessageInterpolator())
                .buildValidatorFactory()
                .getValidator();

        AuthHandler handler = new AuthHandler(authService, new RequestValidator(validator));

        RouterFunction<ServerResponse> routes = RouterFunctions.route()
                .POST("/users/register", handler::register)
                .POST("/users/login", handler::login)
                .GET("/users/verify", handler::verify)
                .build();

        GlobalExceptionHandler exceptionHandler =
                new GlobalExceptionHandler(new ErrorWriter(JsonMapper.builder().build()));

        client = WebTestClient.bindToRouterFunction(routes)
                .handlerStrategies(HandlerStrategies.builder().exceptionHandler(exceptionHandler).build())
                .build();
    }

    @Test
    void registerReturnsCreatedUser() {
        UserResponse created = new UserResponse("u1", "alice", "alice@example.com", null,
                Users.UserStatus.offline, false);
        when(authService.register(any(RegisterRequest.class))).thenReturn(Mono.just(created));

        client.post().uri("/users/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"username\":\"alice\",\"email\":\"alice@example.com\",\"password\":\"password123\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.status").isEqualTo("success")
                .jsonPath("$.data.id").isEqualTo("u1")
                .jsonPath("$.data.emailVerified").isEqualTo(false);
    }

    @Test
    void registerRejectsInvalidPayload() {
        client.post().uri("/users/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"username\":\"a\",\"email\":\"not-an-email\",\"password\":\"1\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.status").isEqualTo("error")
                .jsonPath("$.errors[0].message").isNotEmpty();

        verifyNoInteractions(authService);
    }

    @Test
    void registerRejectsEmptyBody() {
        client.post().uri("/users/register")
                .contentType(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].message").isEqualTo("Request body is required");
    }

    @Test
    void registerRejectsMalformedJson() {
        client.post().uri("/users/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{not json")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void loginMapsServiceErrorsToStatusCodes() {
        when(authService.login(any(LoginRequest.class))).thenReturn(Mono.error(CustomException.badCredentials()));

        client.post().uri("/users/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"alice@example.com\",\"password\":\"password123\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].message").isEqualTo("Bad credentials");
    }

    @Test
    void loginReturnsToken() {
        UserResponse user = new UserResponse("u1", "alice", "alice@example.com", null,
                Users.UserStatus.offline, true);
        when(authService.login(any(LoginRequest.class))).thenReturn(Mono.just(new LoginResponse("jwt-token", user)));

        client.post().uri("/users/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"alice@example.com\",\"password\":\"password123\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.data.token").isEqualTo("jwt-token");
    }

    @Test
    void verifyRequiresToken() {
        when(authService.verifyEmail(null)).thenReturn(Mono.error(CustomException.badRequest("Verification token is required")));

        client.get().uri("/users/verify")
                .exchange()
                .expectStatus().isBadRequest();
    }
}
