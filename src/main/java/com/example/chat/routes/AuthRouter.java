package com.example.chat.routes;

import com.example.chat.handlers.AuthHandler;
import com.example.chat.handlers.UserHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

@Configuration
public class AuthRouter {

    @Bean
    RouterFunction<ServerResponse> authRoute(AuthHandler auth, UserHandler users) {
        return RouterFunctions.route()
                .POST("/users/register", auth::register)
                .POST("/users/login", auth::login)
                .POST("/users/resend-verification", auth::resendVerification)
                .GET("/users/verify", auth::verify)
                .GET("/users/me", users::me)
                .GET("/users", users::search)
                .GET("/users/{userId}", users::getUser)
                .PUT("/users/{userId}", users::updateUser)
                .build();
    }
}
