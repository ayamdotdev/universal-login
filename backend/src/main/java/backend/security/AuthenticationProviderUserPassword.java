package backend.security;

import backend.repository.UserRepository;
import io.micronaut.http.HttpRequest;
import io.micronaut.security.authentication.AuthenticationFailureReason;
import io.micronaut.security.authentication.AuthenticationRequest;
import io.micronaut.security.authentication.AuthenticationResponse;
import io.micronaut.security.authentication.provider.HttpRequestAuthenticationProvider;
import jakarta.inject.Singleton;

@Singleton
public class AuthenticationProviderUserPassword<T> implements HttpRequestAuthenticationProvider<T> {

    private final UserRepository userRepository;

    public AuthenticationProviderUserPassword(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public AuthenticationResponse authenticate(HttpRequest<T> requestContext,
            AuthenticationRequest<String, String> authenticationRequest) {
        String username = authenticationRequest.getIdentity().toString();
        String password = authenticationRequest.getSecret().toString();

        return userRepository.findByUsername(username)
                .map(user -> user.getPassword().equals(password)
                        ? AuthenticationResponse.success(username)
                        : AuthenticationResponse.failure(AuthenticationFailureReason.CREDENTIALS_DO_NOT_MATCH))
                .orElse(AuthenticationResponse.failure(AuthenticationFailureReason.USER_NOT_FOUND));
    }
}
