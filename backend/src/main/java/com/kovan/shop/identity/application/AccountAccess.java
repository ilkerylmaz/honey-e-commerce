package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.domain.User;
import com.kovan.shop.identity.infrastructure.UserRepository;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * The account behind an access token, for the {@code /me} endpoints. An access token stays valid for up to 15 minutes
 * after its account was deleted or banned (ADR-0003); the account endpoints check the stored status, like
 * resend-verification: a deleted (or vanished) account gets 401 AUTH_UNAUTHENTICATED, a banned one 403
 * AUTH_ACCOUNT_DISABLED.
 */
@Component
class AccountAccess {

    private final UserRepository users;

    AccountAccess(UserRepository users) {
        this.users = users;
    }

    /** Reads the account with its roles and permissions. */
    User live(UUID userId) {
        User user = users.findWithRolesById(userId).orElseThrow(AccountAccess::unauthenticated);
        switch (user.getStatus()) {
            case DELETED -> throw unauthenticated();
            case BANNED -> throw new DomainException(ErrorCodes.AUTH_ACCOUNT_DISABLED, HttpStatus.FORBIDDEN);
            case ACTIVE, PENDING_VERIFICATION -> {}
        }
        return user;
    }

    /**
     * Locks the user row (see {@link UserRepository#lockById}), then reads the account as committed. Call before the
     * account is loaded in this transaction, otherwise the persistence context returns the copy read before the lock.
     */
    User lockLive(UUID userId) {
        if (users.lockById(userId).isEmpty()) {
            throw unauthenticated();
        }
        return live(userId);
    }

    /**
     * Like {@link #lockLive}, but with a shared lock ({@link UserRepository#shareById}): for a caller that only needs the
     * account to stay as it is.
     */
    User shareLive(UUID userId) {
        if (users.shareById(userId).isEmpty()) {
            throw unauthenticated();
        }
        return live(userId);
    }

    private static DomainException unauthenticated() {
        return new DomainException(ErrorCodes.AUTH_UNAUTHENTICATED, HttpStatus.UNAUTHORIZED);
    }
}
