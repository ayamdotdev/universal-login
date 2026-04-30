package dev.ayam.universal_login.domain;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Table;

@Table("user_credentials")
public class UserCredential implements Persistable<UUID> {
    @Id
    private UUID userId;
    private String passwordHash;
    private String mfaSecretEnc;
    private int failedLoginCount;
    private Instant lockoutUntil;
    @org.springframework.data.annotation.Transient
    private boolean isNew = true;

    public UUID getId() { return userId; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getMfaSecretEnc() { return mfaSecretEnc; }
    public void setMfaSecretEnc(String mfaSecretEnc) { this.mfaSecretEnc = mfaSecretEnc; }
    public int getFailedLoginCount() { return failedLoginCount; }
    public void setFailedLoginCount(int failedLoginCount) { this.failedLoginCount = failedLoginCount; }
    public Instant getLockoutUntil() { return lockoutUntil; }
    public void setLockoutUntil(Instant lockoutUntil) { this.lockoutUntil = lockoutUntil; }
    public boolean isMfaEnabled() { return mfaSecretEnc != null && !mfaSecretEnc.isBlank(); }
    @Override
    public boolean isNew() { return isNew; }
    public void markNew(boolean isNew) { this.isNew = isNew; }
}
