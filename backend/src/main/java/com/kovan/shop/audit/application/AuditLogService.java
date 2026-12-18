package com.kovan.shop.audit.application;

import com.kovan.shop.audit.domain.AuditLog;
import com.kovan.shop.audit.domain.AuditLogFilter;
import com.kovan.shop.audit.infrastructure.AuditLogQueries;
import com.kovan.shop.identity.CustomerAccount;
import com.kovan.shop.identity.IdentityApi;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who changed what, for admins (spec F5 §5.5). The log itself names nobody: the admins' addresses come from identity
 * when it is read.
 */
@Service
public class AuditLogService {

    private final AuditLogQueries logs;
    private final IdentityApi identity;

    AuditLogService(AuditLogQueries logs, IdentityApi identity) {
        this.logs = logs;
        this.identity = identity;
    }

    @Transactional(readOnly = true)
    public Page<AuditLogView> list(AuditLogFilter filter, int page, int size) {
        Page<AuditLog> found = logs.find(filter, PageRequest.of(page, size));
        Set<UUID> admins = found.stream().map(AuditLog::actorUserId).collect(Collectors.toSet());
        Map<UUID, String> emails = admins.isEmpty()
                ? Map.of()
                : identity.findCustomers(admins).stream()
                        .collect(Collectors.toMap(CustomerAccount::id, CustomerAccount::email));
        return found.map(log -> new AuditLogView(log, emails.get(log.actorUserId())));
    }
}
