package com.codelens.support;

import com.codelens.auth.token.JwtService;
import com.codelens.user.User;
import com.codelens.user.UserRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Creates users directly in the database and hands back a valid access token. */
@Component
public class TestUsers {

    private final UserRepository userRepository;
    private final JwtService jwtService;

    public TestUsers(UserRepository userRepository, JwtService jwtService) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
    }

    public String register() {
        return jwtService.issueAccessToken(create());
    }

    public User create() {
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        return userRepository.save(new User("user-" + suffix + "@example.com", "u" + suffix, "not-a-real-hash"));
    }
}
