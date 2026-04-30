package dev.ayam.universal_login.domain;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Table;

@Table("users")
public class User implements Persistable<UUID> {
    @Id
    private UUID id;
    private String username;
    private String email;
    private Instant createdAt;
    @org.springframework.data.annotation.Transient
    private boolean isNew = true;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    @Override
    public boolean isNew() { return isNew; }
    public void markNew(boolean isNew) { this.isNew = isNew; }
}
