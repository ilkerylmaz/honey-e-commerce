package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.AdminAction;
import com.kovan.shop.identity.domain.Role;
import com.kovan.shop.identity.domain.User;
import java.util.Map;
import java.util.UUID;

/** An admin changed an account (spec F5 §5.5). Names nobody and does not hold the reason of a ban. */
record UserAdminAction(
        UUID actorUserId, Action action, UUID entityId, Map<String, Object> before, Map<String, Object> after)
        implements AdminAction {

    enum Action {
        USER_BANNED,
        USER_UNBANNED,
        ADMIN_ROLE_GRANTED,
        ADMIN_ROLE_REVOKED
    }

    enum EntityType {
        USER
    }

    /** What an admin can change about an account. */
    static Map<String, Object> state(User user) {
        return Map.of(
                "status",
                user.getStatus().name(),
                "roles",
                user.getRoles().stream().map(Role::getCode).sorted().toList());
    }

    @Override
    public EntityType entityType() {
        return EntityType.USER;
    }

    @Override
    public String entityLabel() {
        return null;
    }
}
