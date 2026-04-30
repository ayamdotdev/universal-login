package dev.ayam.universal_login.repository;

import dev.ayam.universal_login.domain.UserCredential;
import java.util.UUID;
import org.springframework.data.repository.CrudRepository;

public interface UserCredentialRepository extends CrudRepository<UserCredential, UUID> {
}
